package equiply.data;

import equiply.db.BorrowingRecordDao;
import equiply.db.ConnectionManager;
import equiply.db.DatabaseException;
import equiply.db.DbConfig;
import equiply.db.EquipmentDao;
import equiply.db.EquipmentUnitDao;
import equiply.db.MaintenanceDao;
import equiply.db.NotificationDao;
import equiply.db.ReservationDao;
import equiply.db.UserDao;
import equiply.model.BorrowingRecord;
import equiply.model.Equipment;
import equiply.model.EquipmentUnit;
import equiply.model.MaintenanceRequest;
import equiply.model.Notification;
import equiply.model.UrgencyChange;
import equiply.model.Reservation;
import equiply.model.ReservationReceipt;
import equiply.model.User;
import equiply.service.AdminAction;
import equiply.service.ReservationPriority;
import equiply.structures.DynamicArray;
import equiply.structures.SimpleQueue;
import equiply.structures.SimpleStack;
import equiply.structures.SinglyLinkedList;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Central in-memory "database" for the Equiply prototype (a Singleton, so
 * every controller and service reads and writes the SAME collections).
 *
 * MAIN COLLECTIONS (our own structures from equiply.structures):
 *   users            DynamicArray<User>
 *   equipmentList    DynamicArray<Equipment>
 *   reservationList  DynamicArray<Reservation>
 *   borrowingHistory SinglyLinkedList<BorrowingRecord>
 *   actionHistory    SimpleStack<AdminAction>      (powers Admin "Undo Last")
 *
 * JAVA COLLECTIONS USED ON PURPOSE:
 *   pendingRequests       PriorityQueue<Reservation>  - OVERALL priority queue, the
 *                         authoritative order pending requests are served in, by the
 *                         rules in ReservationPriority (urgency level, then timestamp)
 *   pendingByLevel[1..4]  SimpleQueue<Reservation>   - one FIFO queue PER URGENCY LEVEL
 *                         (1 = most urgent .. 4 = least). Every pending request sits in
 *                         exactly one of these four queues at a time, in the order it was
 *                         submitted. They exist alongside the overall PriorityQueue so the
 *                         four-level structure is visible/demonstrable on its own (e.g. "how
 *                         many Level 1 requests are waiting") in addition to driving the
 *                         single combined serving order above.
 *   usersByEmail          HashMap - O(1) login lookup instead of scanning every user
 *   equipmentById         HashMap - O(1) equipment lookup by ID
 *   reservationById       HashMap - O(1) reservation lookup by ID
 *   notificationsByUser   HashMap - each user's notifications found in O(1)
 *   sentNotificationKeys  HashSet - remembers which "due soon"/"overdue" alerts were
 *                         already sent so nobody is notified twice
 *
 * The HashMaps are INDEXES: the DynamicArray / linked list stay the
 * primary storage, and every add/remove below updates the matching index.
 *
 * JavaFX TableViews need a List, so getXxxList() methods return an
 * ArrayList snapshot purely for display.
 */
public class DataStore {

    private static DataStore instance;

    // ---- MySQL data-access objects (Phase 1, Part 3) ----
    private final UserDao userDao = new UserDao();
    private final EquipmentDao equipmentDao = new EquipmentDao();
    private final EquipmentUnitDao equipmentUnitDao = new EquipmentUnitDao();
    private final ReservationDao reservationDao = new ReservationDao();
    private final BorrowingRecordDao borrowingRecordDao = new BorrowingRecordDao();
    private final NotificationDao notificationDao = new NotificationDao();
    private final MaintenanceDao maintenanceDao = new MaintenanceDao();

    // Which sample equipment a fresh in-memory store starts with. The real
    // application uses the full 24-item catalog; the automated tests ask for
    // the minimal 3-item seed (resetForTesting()) so their numbers stay small.
    private static boolean fullCatalog = true;

    // True once MySQL has been confirmed reachable at startup AND the
    // initial load from it succeeded. Every mutator below only writes
    // through to the database when this is true; otherwise the
    // application runs on in-memory data only, exactly as before (this
    // is also what keeps the automated test suite deterministic and fast,
    // since it never depends on a MySQL server being reachable).
    private boolean persistent = false;

    // ---- Primary storage (custom data structures) ----
    private final DynamicArray<User> users = new DynamicArray<>();
    private final DynamicArray<Equipment> equipmentList = new DynamicArray<>();
    private final DynamicArray<EquipmentUnit> equipmentUnits = new DynamicArray<>();
    private final DynamicArray<Reservation> reservationList = new DynamicArray<>();
    private final SinglyLinkedList<BorrowingRecord> borrowingHistory = new SinglyLinkedList<>();
    private final SimpleStack<AdminAction> actionHistory = new SimpleStack<>();
    private final DynamicArray<MaintenanceRequest> maintenanceList = new DynamicArray<>();
    private final DynamicArray<UrgencyChange> urgencyChanges = new DynamicArray<>();

    // ---- Pending requests: the OVERALL PriorityQueue, ordered by ReservationPriority ----
    private final PriorityQueue<Reservation> pendingRequests =
            new PriorityQueue<>(11, new ReservationPriority());

    // ---- The four per-urgency-level FIFO queues that back the PriorityQueue above.
    // Index 0 unused; levels are 1 (most urgent) through 4 (least urgent). ----
    @SuppressWarnings("unchecked")
    private final SimpleQueue<Reservation>[] pendingByLevel = new SimpleQueue[5];
    {
        for (int level = 1; level <= 4; level++) {
            pendingByLevel[level] = new SimpleQueue<>();
        }
    }

    // ---- HashMap / HashSet indexes ----
    private final HashMap<String, User> usersByEmail = new HashMap<>();
    private final HashMap<String, Equipment> equipmentById = new HashMap<>();
    private final HashMap<String, EquipmentUnit> unitByAssetId = new HashMap<>();
    private final HashMap<String, DynamicArray<EquipmentUnit>> unitsByEquipmentId = new HashMap<>();
    private final HashMap<String, Reservation> reservationById = new HashMap<>();
    private final HashMap<String, DynamicArray<Notification>> notificationsByUser = new HashMap<>();
    private final HashMap<String, MaintenanceRequest> maintenanceById = new HashMap<>();
    // "recipientId|eventKey" of every keyed notification already created (loaded from MySQL too).
    private final HashSet<String> sentNotificationKeys = new HashSet<>();

    // Counters used to generate readable, unique IDs.
    private int userCounter = 1;
    private int equipmentCounter = 1;
    private int reservationCounter = 1;
    private int borrowingCounter = 1;
    private int notificationCounter = 1;
    private int maintenanceCounter = 1;

    private DataStore() {
        // MySQL is used when it is both NOT explicitly disabled
        // (EQUIPLY_OFFLINE / -Dequiply.offline) and actually reachable.
        // ConnectionManager.isReachable() never throws - it just returns
        // false for any connection problem (missing driver jar, MySQL not
        // running, wrong credentials, etc.), so a prototype with no MySQL
        // server set up still runs perfectly well in-memory.
        if (!DbConfig.isOfflineMode() && ConnectionManager.isReachable()) {
            try {
                loadFromDatabase();
                persistent = true;
                installSampleCatalogIfNeeded();
                ensureQrCodes();
                ensureUnitsForAllEquipment();
            } catch (DatabaseException ex) {
                // Reachable but something about the load failed (e.g. the
                // schema was never created from schema.sql). Report it and
                // fall back to in-memory sample data rather than starting
                // with a half-loaded, inconsistent state.
                System.err.println("[Equiply] MySQL is reachable but loading failed, "
                        + "falling back to in-memory sample data: " + ex.getMessage());
                clearAllCollections();
                seedData();
            }
        } else {
            seedData();
        }
    }

    public static DataStore getInstance() {
        if (instance == null) {
            instance = new DataStore();
        }
        return instance;
    }

    // Used only by the test classes: throws the current data away so the
    // next getInstance() call starts again from the seeded sample data.
    // Services must be created AFTER calling this.
    public static void resetForTesting() {
        resetForTesting(false);
    }

    // withFullCatalog = true starts from the full 24-item sample catalog.
    public static void resetForTesting(boolean withFullCatalog) {
        fullCatalog = withFullCatalog;
        instance = null;
    }

    // Throws the in-memory state away and reloads it from MySQL. Used (a) when a
    // multi-step database transaction fails and has been rolled back, so the
    // caches and HashMaps match the database again, and (b) by the Reports
    // screen so reports are built from the stored records. Does nothing
    // when running without MySQL.
    public void refreshFromDatabase() {
        if (!persistent) {
            return;
        }
        clearAllCollections();
        loadFromDatabase();
    }

    // True once MySQL was confirmed reachable and the initial load
    // succeeded - every mutator writes through to the database only when
    // this is true. Exposed so the GUI/tests can show which mode is active.
    public boolean isPersistent() {
        return persistent;
    }

    // Sample records so the prototype is not empty when demonstrated (used
    // whenever MySQL is offline, unreachable, or disabled for testing).
    private void seedData() {
        addUser(new User("U001", "Matt Ramos", "student1@cit.edu", "pass123", "Student"));
        addUser(new User("U002", "Stefan Salvatore", "faculty1@cit.edu", "pass123", "Faculty"));
        addUser(new User("U003", "Admin User", "admin1@cit.edu", "pass123", "Administrator"));
        addUser(new User("U004", "Mario Technician", "maintenance1@cit.edu", "pass123", "Maintenance"));

        for (Equipment e : (fullCatalog ? SampleCatalog.full() : SampleCatalog.minimal())) {
            addSeedEquipment(e);
        }
        equipmentCounter = nextEquipmentNumber();
        ensureQrCodes();
    }

    // One past the highest EQ number currently registered.
    private int nextEquipmentNumber() {
        int max = 0;
        for (Equipment e : equipmentList) {
            max = Math.max(max, idNumber(e.getEquipmentId()));
        }
        return max + 1;
    }

    // Sample equipment is inserted ONLY when necessary: when the equipment
    // table is empty or still holds nothing beyond the original three seed
    // records. Each item is also skipped if its ID or name already exists,
    // so running this repeatedly never creates duplicates.
    private void installSampleCatalogIfNeeded() {
        if (equipmentList.size() > 3) {
            return;
        }
        for (Equipment e : (fullCatalog ? SampleCatalog.full() : SampleCatalog.minimal())) {
            if (equipmentById.containsKey(e.getEquipmentId()) || findEquipmentByName(e.getName()) != null) {
                continue;
            }
            e.setQrCode(equiply.service.QrService.payloadFor(e.getEquipmentId()));
            equipmentList.add(e);
            equipmentById.put(e.getEquipmentId(), e);
            if (persistent) {
                try { equipmentDao.insert(e); } catch (DatabaseException ex) { reportDbError(ex); }
            }
        }
        equipmentCounter = nextEquipmentNumber();
    }

    // Every equipment record must have a unique QR identifier; records that
    // were created before QR codes existed get one now.
    private void ensureQrCodes() {
        for (Equipment e : equipmentList) {
            if (e.getQrCode() == null || e.getQrCode().isEmpty()) {
                e.setQrCode(equiply.service.QrService.payloadFor(e.getEquipmentId()));
                persistEquipmentUpdate(e);
            }
        }
    }

    // ---------- MySQL load (Phase 1, Part 3) ----------
    //
    // Populates every in-memory collection/index from the database,
    // exactly once at startup, and restarts the ID counters and the
    // pending-request priority queues from what was actually loaded so
    // a restarted application never reuses an ID or loses track of a
    // still-pending request.
    private void loadFromDatabase() {
        int maxUserNumber = 0;
        for (User u : userDao.findAll()) {
            addUser(u);
            maxUserNumber = Math.max(maxUserNumber, idNumber(u.getUserId()));
        }
        userCounter = Math.max(userCounter, maxUserNumber + 1);

        int maxEquipmentNumber = 0;
        for (Equipment e : equipmentDao.findAll()) {
            equipmentList.add(e);
            equipmentById.put(e.getEquipmentId(), e);
            maxEquipmentNumber = Math.max(maxEquipmentNumber, idNumber(e.getEquipmentId()));
        }
        equipmentCounter = maxEquipmentNumber + 1;

        try {
            for (EquipmentUnit unit : equipmentUnitDao.findAll()) {
                storeUnitInMemory(unit);
            }
        } catch (DatabaseException ignored) {
            // Table may not exist yet on an older database; ensureUnitsForAllEquipment fills in memory.
        }

        int maxReservationNumber = 0;
        List<Reservation> loadedReservations = reservationDao.findAll(); // already ordered by submission_order
        for (Reservation r : loadedReservations) {
            reservationList.add(r);
            reservationById.put(r.getReservationId(), r);
            r.setReceipt(ReservationReceipt.buildFrom(r));
            if ("Pending".equals(r.getStatus())) {
                pendingRequests.add(r);
                levelQueueFor(r).enqueue(r);
            }
            maxReservationNumber = Math.max(maxReservationNumber, idNumber(r.getReservationId()));
        }
        reservationCounter = maxReservationNumber + 1;

        int maxBorrowingNumber = 0;
        for (BorrowingRecord b : borrowingRecordDao.findAll()) {
            borrowingHistory.addLast(b);
            maxBorrowingNumber = Math.max(maxBorrowingNumber, idNumber(b.getBorrowingId()));
        }
        borrowingCounter = maxBorrowingNumber + 1;

        for (UrgencyChange c : reservationDao.findAllUrgencyChanges()) {
            urgencyChanges.add(c);
        }

        int maxMaintenance = 0;
        for (MaintenanceRequest m : maintenanceDao.findAll()) {
            maintenanceList.add(m);
            maintenanceById.put(m.getRequestId(), m);
            maxMaintenance = Math.max(maxMaintenance, idNumber(m.getRequestId()));
        }
        maintenanceCounter = maxMaintenance + 1;

        int maxNotification = 0;
        for (Notification n : notificationDao.findAll()) {
            storeNotificationInMemory(n);
            maxNotification = Math.max(maxNotification, idNumber(n.getNotificationId()));
        }
        notificationCounter = maxNotification + 1;
    }

    // Pulls the trailing digits off an ID like "EQ007" / "RS012" / "BR003"
    // so the matching counter can resume one past the highest ID actually
    // stored in the database, instead of colliding with it after a restart.
    private int idNumber(String id) {
        if (id == null) {
            return 0;
        }
        String digits = id.replaceAll("\\D+", "");
        if (digits.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    // Used only when a MySQL load fails partway through, so the
    // in-memory sample data that follows starts from a clean slate.
    private void clearAllCollections() {
        users.clear();
        equipmentList.clear();
        equipmentUnits.clear();
        reservationList.clear();
        borrowingHistory.clear();
        usersByEmail.clear();
        equipmentById.clear();
        unitByAssetId.clear();
        unitsByEquipmentId.clear();
        reservationById.clear();
        maintenanceList.clear();
        maintenanceById.clear();
        urgencyChanges.clear();
        notificationsByUser.clear();
        sentNotificationKeys.clear();
        actionHistory.clear();
        pendingRequests.clear();
        for (int level = 1; level <= 4; level++) {
            pendingByLevel[level] = new SimpleQueue<>();
        }
    }

    private void addUser(User u) {
        if (u.getPassword() != null && !equiply.util.PasswordUtil.isHashed(u.getPassword())) {
            u.setPassword(equiply.util.PasswordUtil.hash(u.getPassword()));
        }
        users.add(u);
        usersByEmail.put(u.getEmail().toLowerCase(), u);
        userCounter = Math.max(userCounter, idNumber(u.getUserId()) + 1);
    }

    public void addNewUser(User u) {
        if (u.getUserId() == null || u.getUserId().trim().isEmpty()) {
            u.setUserId("U" + String.format("%03d", userCounter++));
        }
        if (u.getPassword() != null && !equiply.util.PasswordUtil.isHashed(u.getPassword())) {
            u.setPassword(equiply.util.PasswordUtil.hash(u.getPassword()));
        }
        users.add(u);
        usersByEmail.put(u.getEmail().toLowerCase(), u);
        write(() -> userDao.insert(u));
    }

    public void persistUserUpdate(User u, String oldEmail) {
        if (u == null) return;
        if (oldEmail != null && !oldEmail.equalsIgnoreCase(u.getEmail())) {
            usersByEmail.remove(oldEmail.trim().toLowerCase());
        }
        usersByEmail.put(u.getEmail().trim().toLowerCase(), u);
        write(() -> userDao.update(u));
    }

    private void addSeedEquipment(Equipment e) {
        equipmentList.add(e);
        equipmentById.put(e.getEquipmentId(), e);
        syncUnitsFor(e);
    }

    // ---------- Raw structure access (used by services for algorithms) ----------
    public DynamicArray<User> getUsersRaw() { return users; }
    public DynamicArray<Equipment> getEquipmentRaw() { return equipmentList; }
    public DynamicArray<Reservation> getReservationsRaw() { return reservationList; }
    public SinglyLinkedList<BorrowingRecord> getBorrowingHistoryRaw() { return borrowingHistory; }
    public SimpleStack<AdminAction> getActionHistoryRaw() { return actionHistory; }

    // ---------- GUI-facing snapshots (ArrayList for TableView) ----------
    public ArrayList<User> getUsers() { return users.toArrayList(); }
    public ArrayList<Equipment> getEquipmentList() { return equipmentList.toArrayList(); }
    public ArrayList<Reservation> getReservationList() { return reservationList.toArrayList(); }
    public ArrayList<BorrowingRecord> getBorrowingList() { return borrowingHistory.toArrayList(); }

    // ---------- HashMap lookups ----------

    // O(1) average: looks the (lower-cased) email up in the HashMap.
    public User findUserByEmail(String email) {
        if (email == null) {
            return null;
        }
        return usersByEmail.get(email.trim().toLowerCase());
    }

    // O(1) average.
    public Equipment findEquipmentById(String equipmentId) {
        if (equipmentId == null) {
            return null;
        }
        return equipmentById.get(equipmentId);
    }

    // O(1) average.
    public Reservation findReservationById(String reservationId) {
        if (reservationId == null) {
            return null;
        }
        return reservationById.get(reservationId);
    }

    // Names are not unique keys (an admin can rename equipment), so this
    // stays a plain linear search, O(n), over the DynamicArray.
    public Equipment findEquipmentByName(String name) {
        if (name == null) {
            return null;
        }
        for (Equipment e : equipmentList) {
            if (name.equals(e.getName())) {
                return e;
            }
        }
        return null;
    }

    // ---------- Equipment operations ----------

    public void addEquipment(Equipment e) {
        e.setEquipmentId("EQ" + String.format("%03d", equipmentCounter++));
        e.setQrCode(equiply.service.QrService.payloadFor(e.getEquipmentId())); // every item gets its own QR identifier
        equipmentList.add(e);
        equipmentById.put(e.getEquipmentId(), e); // keep the index in sync
        write(() -> equipmentDao.insert(e));
        syncUnitsFor(e);
    }

    public void removeEquipment(Equipment e) {
        equipmentList.removeValue(e);
        equipmentById.remove(e.getEquipmentId()); // keep the index in sync
        DynamicArray<EquipmentUnit> units = unitsByEquipmentId.remove(e.getEquipmentId());
        if (units != null) {
            for (EquipmentUnit u : units) {
                equipmentUnits.removeValue(u);
                unitByAssetId.remove(u.getAssetId().toUpperCase());
            }
        }
        write(() -> equipmentUnitDao.deleteByEquipmentId(e.getEquipmentId()));
        write(() -> equipmentDao.delete(e.getEquipmentId()));
    }

    // Called by EquipmentService after it edits an Equipment object in place.
    public void persistEquipmentUpdate(Equipment e) {
        if (e != null) {
            write(() -> equipmentDao.update(e));
            syncUnitsFor(e);
        }
    }

    // ---------- Individual Equipment Unit Assets (EQ004-01, EQ004-02, ...) ----------

    private void storeUnitInMemory(EquipmentUnit unit) {
        equipmentUnits.add(unit);
        unitByAssetId.put(unit.getAssetId().toUpperCase(), unit);
        unitsByEquipmentId.computeIfAbsent(unit.getEquipmentId(), k -> new DynamicArray<>()).add(unit);
    }

    private void ensureUnitsForAllEquipment() {
        for (Equipment e : equipmentList) {
            syncUnitsFor(e);
        }
    }

    /** Ensures the physical unit records match the equipment's total quantity. */
    public void syncUnitsFor(Equipment e) {
        if (e == null || e.getEquipmentId() == null) {
            return;
        }
        DynamicArray<EquipmentUnit> list = unitsByEquipmentId.computeIfAbsent(e.getEquipmentId(), k -> new DynamicArray<>());
        int target = Math.max(0, e.getQuantity());

        // Add missing unit assets (e.g., EQ004-01 .. EQ004-10)
        int nextNum = 1;
        for (EquipmentUnit u : list) {
            nextNum = Math.max(nextNum, u.getUnitNumber() + 1);
        }
        while (list.size() < target) {
            String assetId = EquipmentUnit.formatAssetId(e.getEquipmentId(), nextNum);
            String qr = equiply.service.QrService.payloadFor(assetId);
            String initialStatus = "Unavailable".equals(e.getStatus())
                    ? EquipmentUnit.STATUS_UNAVAILABLE
                    : ("Under Maintenance".equals(e.getCondition())
                        ? EquipmentUnit.STATUS_MAINTENANCE : EquipmentUnit.STATUS_READY);
            EquipmentUnit unit = new EquipmentUnit(assetId, e.getEquipmentId(), nextNum,
                    e.getCondition(), initialStatus, qr);
            storeUnitInMemory(unit);
            write(() -> equipmentUnitDao.insert(unit));
            nextNum++;
        }

        // Remove excess trailing Ready units if admin reduced quantity
        for (int i = list.size() - 1; i >= 0 && list.size() > target; i--) {
            EquipmentUnit candidate = list.get(i);
            if (!EquipmentUnit.STATUS_BORROWED.equals(candidate.getStatus())) {
                list.removeValue(candidate);
                equipmentUnits.removeValue(candidate);
                unitByAssetId.remove(candidate.getAssetId().toUpperCase());
                write(() -> equipmentUnitDao.delete(candidate.getAssetId()));
            }
        }
    }

    // O(1) average lookup by individual unit asset ID (e.g. "EQ004-01").
    public EquipmentUnit findUnitByAssetId(String assetId) {
        if (assetId == null) {
            return null;
        }
        return unitByAssetId.get(assetId.trim().toUpperCase());
    }

    public ArrayList<EquipmentUnit> getUnitsForEquipment(String equipmentId) {
        ArrayList<EquipmentUnit> out = new ArrayList<>();
        if (equipmentId == null) return out;
        DynamicArray<EquipmentUnit> list = unitsByEquipmentId.get(equipmentId);
        if (list != null) {
            for (EquipmentUnit u : list) {
                out.add(u);
            }
        }
        out.sort(Comparator.comparingInt(EquipmentUnit::getUnitNumber));
        return out;
    }

    public ArrayList<EquipmentUnit> getAllEquipmentUnits() {
        ArrayList<EquipmentUnit> out = new ArrayList<>();
        for (EquipmentUnit u : equipmentUnits) {
            out.add(u);
        }
        return out;
    }

    public EquipmentUnit findFirstReadyUnit(String equipmentId) {
        for (EquipmentUnit u : getUnitsForEquipment(equipmentId)) {
            if (u.isReady()) {
                return u;
            }
        }
        return null;
    }

    public void persistUnitUpdate(EquipmentUnit unit) {
        if (unit != null) {
            write(() -> equipmentUnitDao.update(unit));
        }
    }

    // Called by services whenever they change a reservation's status directly
    // (cancel, checkout, complete). approve/reject/undo persist on their own.
    public void persistReservationStatus(Reservation r) {
        if (r != null) {
            write(() -> reservationDao.updateStatus(r));
        }
    }

    // Called by BorrowingService after a loan is returned.
    public void persistBorrowingReturn(BorrowingRecord b) {
        if (b != null) {
            write(() -> borrowingRecordDao.updateReturn(b));
        }
    }

    // ---------- Database write helpers and transactions ----------

    // Runs one database write when MySQL is active. Outside a transaction a failed write
    // is reported and the application keeps running (it must never crash the GUI). INSIDE
    // a transaction the failure is re-thrown so executeInTransaction can roll everything back.
    private void write(Runnable databaseCall) {
        if (!persistent) {
            return;
        }
        try {
            databaseCall.run();
        } catch (DatabaseException ex) {
            if (ConnectionManager.inTransaction()) {
                throw ex;
            }
            reportDbError(ex);
        }
    }

    // Runs several changes as ONE all-or-nothing database transaction.
    // Without MySQL it simply runs the work. If any write fails: the database
    // transaction is rolled back, the in-memory caches/HashMaps are reloaded from
    // MySQL so they match it again, and the DatabaseException is re-thrown.
    public void executeInTransaction(Runnable work) {
        if (!persistent || ConnectionManager.inTransaction()) {
            work.run(); // no MySQL, or already inside the caller's transaction
            return;
        }
        try {
            ConnectionManager.beginTransaction();
        } catch (java.sql.SQLException ex) {
            throw new DatabaseException("Could not start a database transaction.", ex);
        }
        try {
            work.run();
            ConnectionManager.commitTransaction();
        } catch (RuntimeException ex) {
            ConnectionManager.rollbackTransaction();
            try {
                refreshFromDatabase();
            } catch (DatabaseException reloadFailure) {
                reportDbError(reloadFailure);
            }
            throw ex;
        } catch (java.sql.SQLException ex) {
            ConnectionManager.rollbackTransaction();
            refreshFromDatabase();
            throw new DatabaseException("Database commit failed; the change was rolled back.", ex);
        }
    }

    // A failed write must never crash the GUI: report it and keep running.
    private void reportDbError(DatabaseException ex) {
        System.err.println("[Equiply] Database write failed: " + ex.getMessage()
                + (ex.getCause() != null ? " (" + ex.getCause().getMessage() + ")" : ""));
    }

    // ---------- Reservation operations ----------

    // Stores a new request in the DynamicArray, indexes it by ID, and adds
    // it to BOTH the overall PriorityQueue (add = O(log n)) AND the
    // matching per-urgency-level FIFO queue (enqueue = O(1)), keeping the
    // two in sync.
    public void addReservation(Reservation r) {
        int number = reservationCounter++;
        r.setReservationId("RS" + String.format("%03d", number));
        r.setSubmissionOrder(number);
        reservationList.add(r);
        reservationById.put(r.getReservationId(), r);
        pendingRequests.add(r);
        levelQueueFor(r).enqueue(r);
        write(() -> reservationDao.insert(r));
    }

    // Looks up the per-urgency-level FIFO queue that matches a
    // reservation's priority rank (1-4), defaulting to level 4 (the
    // lowest urgency bucket) if an out-of-range rank is ever stored.
    private SimpleQueue<Reservation> levelQueueFor(Reservation r) {
        int level = r.getPriorityRank();
        if (level < 1 || level > 4) {
            level = 4;
        }
        return pendingByLevel[level];
    }

    // How many PENDING requests are currently waiting at a given urgency
    // level (1-4). Demonstrates the four separate queues directly.
    public int getPendingCountAtLevel(int level) {
        if (level < 1 || level > 4) {
            return 0;
        }
        return pendingByLevel[level].size();
    }

    // Returns the highest-priority request that is still Pending WITHOUT
    // removing it (peek = O(1)). Entries that are no longer Pending are
    // discarded while looking.
    public Reservation peekNextPendingRequest() {
        while (!pendingRequests.isEmpty()) {
            Reservation head = pendingRequests.peek();
            if ("Pending".equals(head.getStatus())) {
                return head;
            }
            pendingRequests.poll();
        }
        return null;
    }

    // Pending requests in the exact order they would be served. Copies
    // the queue and polls the copy, so the real queue is left untouched.
    //   Time: O(n log n)   Space: O(n)
    public ArrayList<Reservation> getPendingInPriorityOrder() {
        PriorityQueue<Reservation> copy = new PriorityQueue<>(pendingRequests);
        ArrayList<Reservation> ordered = new ArrayList<>();
        while (!copy.isEmpty()) {
            Reservation r = copy.poll();
            if ("Pending".equals(r.getStatus())) {
                ordered.add(r);
            }
        }
        return ordered;
    }

    // A request that is no longer Pending must leave BOTH the overall
    // PriorityQueue and its per-urgency-level FIFO queue. O(n) either way.
    public void removeFromPendingQueue(Reservation r) {
        pendingRequests.remove(r);
        levelQueueFor(r).removeValue(r);
    }

    public void approveReservation(Reservation r) {
        approveReservation(r, null);
    }

    public void rejectReservation(Reservation r) {
        rejectReservation(r, null);
    }

    // The administrator who decides, and the moment, are stored on the reservation.
    public void approveReservation(Reservation r, User admin) {
        recordDecision(r, admin);
        changeStatusWithUndo(r, "Approved");
    }

    public void rejectReservation(Reservation r, User admin) {
        recordDecision(r, admin);
        changeStatusWithUndo(r, "Rejected");
    }

    private void recordDecision(Reservation r, User admin) {
        r.setDecidedById(admin == null ? null : admin.getUserId());
        r.setDecidedByName(admin == null ? null : admin.getName());
        r.setDecidedAt(LocalDateTime.now());
    }

    // ---------- Administrator urgency correction ----------

    // Moves a PENDING request to another urgency level. It leaves both pending
    // structures, gets its new rank, and re-enters them; the destination level's
    // FIFO queue is rebuilt in submission order so "earliest first" still holds
    // even though this request may have been submitted before others already
    // waiting at that level. The correction is stored as an UrgencyChange audit row.
    public void reclassifyReservation(Reservation r, equiply.service.UrgencyLevel newLevel, UrgencyChange change) {
        pendingRequests.remove(r);
        levelQueueFor(r).removeValue(r);
        r.setPriorityRank(newLevel.getRank());
        r.setUrgencyLabel(newLevel.getLabel());
        pendingRequests.add(r);
        SimpleQueue<Reservation> queue = levelQueueFor(r);
        ArrayList<Reservation> members = queue.toArrayList();
        members.add(r);
        members.sort(Comparator.comparing(Reservation::getSubmittedAt,
                Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingLong(Reservation::getSubmissionOrder));
        queue.clear();
        for (Reservation m : members) {
            queue.enqueue(m);
        }
        urgencyChanges.add(change);
        write(() -> reservationDao.updateUrgency(r, change));
    }

    public ArrayList<UrgencyChange> getUrgencyChanges() { return urgencyChanges.toArrayList(); }

    // Pushes the old/new status on the undo stack, changes the status, and
    // takes the request out of both pending queues.
    private void changeStatusWithUndo(Reservation r, String newStatus) {
        actionHistory.push(new AdminAction(r, r.getStatus(), newStatus));
        r.setStatus(newStatus);
        pendingRequests.remove(r);
        levelQueueFor(r).removeValue(r);
        persistReservationStatus(r);
    }

    // Pops the most recent decision and restores the previous status. A
    // request restored to Pending goes back into BOTH the overall
    // PriorityQueue and its per-urgency-level FIFO queue.
    // Returns null if there is nothing to undo.
    public AdminAction undoLastAction() {
        if (actionHistory.isEmpty()) {
            return null;
        }
        AdminAction action = actionHistory.pop();
        Reservation r = action.getReservation();
        r.setStatus(action.getPreviousStatus());
        if ("Pending".equals(action.getPreviousStatus())) {
            r.setDecidedById(null);   // an undone decision no longer has a deciding administrator
            r.setDecidedByName(null);
            r.setDecidedAt(null);
        }
        if ("Pending".equals(action.getPreviousStatus()) && !pendingRequests.contains(r)) {
            pendingRequests.add(r);
            levelQueueFor(r).enqueue(r);
        }
        persistReservationStatus(r);
        return action;
    }

    // ---------- Borrowing operations ----------

    public void addBorrowingRecord(BorrowingRecord b) {
        b.setBorrowingId("BR" + String.format("%03d", borrowingCounter++));
        borrowingHistory.addLast(b);
        write(() -> borrowingRecordDao.insert(b));
    }

    // ---------- Notification storage (persisted in MySQL) ----------

    public void addNotification(Notification n) {
        n.setNotificationId("N" + String.format("%03d", notificationCounter++));
        storeNotificationInMemory(n);
        write(() -> notificationDao.insert(n));
    }

    private void storeNotificationInMemory(Notification n) {
        DynamicArray<Notification> mine = notificationsByUser.get(n.getRecipientId());
        if (mine == null) {
            mine = new DynamicArray<>();
            notificationsByUser.put(n.getRecipientId(), mine);
        }
        mine.add(n);
        if (n.getEventKey() != null) {
            sentNotificationKeys.add(n.getRecipientId() + "|" + n.getEventKey());
        }
    }

    // True if this user was already notified about this event.
    public boolean hasNotificationFor(String userId, String eventKey) {
        return sentNotificationKeys.contains(userId + "|" + eventKey);
    }

    // Saves a changed read/unread flag.
    public void persistNotificationRead(Notification n) {
        if (n != null) {
            write(() -> notificationDao.updateRead(n));
        }
    }

    // The user's notifications in the order they were created (oldest first),
    // or an empty array if they have none. HashMap lookup = O(1).
    public DynamicArray<Notification> getNotificationsRaw(String userId) {
        DynamicArray<Notification> mine = notificationsByUser.get(userId);
        return mine == null ? new DynamicArray<>() : mine;
    }

    // HashSet.add returns false if the key was already there, so this is
    // true only the FIRST time a given alert key is used.
    public boolean markAlertKeyUsed(String key) {
        return sentNotificationKeys.add(key);
    }

    // ---------- Maintenance storage ----------

    public void addMaintenanceRequest(MaintenanceRequest m) {
        m.setRequestId("MT" + String.format("%03d", maintenanceCounter++));
        maintenanceList.add(m);
        maintenanceById.put(m.getRequestId(), m);
        write(() -> maintenanceDao.insert(m));
    }

    public void persistMaintenanceUpdate(MaintenanceRequest m) {
        if (m != null) {
            write(() -> maintenanceDao.update(m));
        }
    }

    public MaintenanceRequest findMaintenanceById(String id) {
        return id == null ? null : maintenanceById.get(id);
    }

    public DynamicArray<MaintenanceRequest> getMaintenanceRaw() { return maintenanceList; }
    public ArrayList<MaintenanceRequest> getMaintenanceList() { return maintenanceList.toArrayList(); }
}
