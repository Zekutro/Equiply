package equiply.service;

import equiply.data.DataStore;
import equiply.model.BorrowingReceipt;
import equiply.model.BorrowingRecord;
import equiply.model.Equipment;
import equiply.model.EquipmentUnit;
import equiply.model.Reservation;
import equiply.model.User;
import equiply.util.ValidationResult;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;

/**
 * Checkout and return processing plus overdue monitoring. Two ways to start a loan:
 *   1. checkoutReservation - an administrator hands out equipment for an
 *      APPROVED reservation (the loan is due on the reservation's return
 *      date and end time).
 *   2. borrowEquipment     - a walk-in loan, allowed only when a unit is
 *      free right now (not borrowed and not promised to a reservation).
 * Returning closes the loan, records the inspected condition and completes
 * the reservation. Equipment counts are never edited here - AvailabilityService
 * derives them from these records.
 *
 * Each checkout/return changes several records (borrowing record, reservation,
 * equipment condition, maintenance request, notifications), so it runs inside
 * DataStore.executeInTransaction: with MySQL, all of it is saved or none of it.
 */
public class BorrowingService {

    public static final String CONDITION_GOOD = "Good";
    public static final String CONDITION_FAIR = "Fair";
    public static final String CONDITION_NEEDS_MAINTENANCE = "Needs Maintenance";
    public static final String[] RETURN_CONDITIONS = {CONDITION_GOOD, CONDITION_FAIR, CONDITION_NEEDS_MAINTENANCE};

    private final DataStore dataStore;
    private final AvailabilityService availabilityService;
    private final NotificationService notifications;
    private final MaintenanceService maintenance;

    public BorrowingService() {
        this.dataStore = DataStore.getInstance();
        this.availabilityService = new AvailabilityService();
        this.notifications = new NotificationService();
        this.maintenance = new MaintenanceService();
    }

    // ---------------------- Walk-in borrow ----------------------

    public ValidationResult borrowEquipment(User borrower, String equipmentName) {
        if (borrower == null) {
            return ValidationResult.error("You must be logged in to borrow equipment.");
        }
        if (equipmentName == null || equipmentName.trim().isEmpty()) {
            return ValidationResult.error("Please select equipment to borrow.");
        }
        Equipment equipment = dataStore.findEquipmentByName(equipmentName);
        if (equipment == null) {
            return ValidationResult.error("Selected equipment could not be found.");
        }
        availabilityService.refreshAll();
        if (equipment.isOutOfService()) {
            return ValidationResult.error("This equipment is currently out of service.");
        }
        if (!equipment.isAvailable()) {
            return ValidationResult.error("No unit is free right now (" + equipment.getReservedCount()
                    + " reserved, " + equipment.getBorrowedCount() + " borrowed).");
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        BorrowingRecord record = new BorrowingRecord(equipment.getName(), borrower.getName(),
                today.toString(), today.plusDays(7).toString(), "Borrowed");
        record.setEquipmentId(equipment.getEquipmentId());
        record.setBorrowerId(borrower.getUserId());
        record.setCheckedOutAt(now);
        EquipmentUnit assignedUnit = dataStore.findFirstReadyUnit(equipment.getEquipmentId());
        if (assignedUnit != null) {
            record.setAssetId(assignedUnit.getAssetId());
            assignedUnit.setStatus(EquipmentUnit.STATUS_BORROWED);
            dataStore.persistUnitUpdate(assignedUnit);
        }
        dataStore.addBorrowingRecord(record);

        notifications.notifyUserOnce(borrower.getUserId(), NotificationService.TYPE_CHECKOUT,
                "You borrowed " + equipment.getName() + ". Return it by " + record.getExpectedReturn() + ".",
                "CHECKOUT:" + record.getBorrowingId());
        return ValidationResult.ok("Borrowed " + equipment.getName() + ". Due " + record.getExpectedReturn() + ".");
    }

    // ---------------------- Checkout of an approved reservation ----------------------

    public ValidationResult checkoutReservation(Reservation r) {
        return checkoutReservation(r, null, LocalDateTime.now());
    }

    public ValidationResult checkoutReservation(Reservation r, LocalDateTime now) {
        return checkoutReservation(r, null, now);
    }

    public ValidationResult checkoutReservation(Reservation r, User admin) {
        return checkoutReservation(r, admin, LocalDateTime.now());
    }

    // Validates, then (inside one transaction) creates the borrowing record, marks the
    // reservation "Checked Out" and notifies the borrower. "admin" is the administrator
    // approving the checkout (recorded on the record); "now" is a parameter only so tests
    // can use a fixed clock.
    public ValidationResult checkoutReservation(Reservation r, User admin, LocalDateTime now) {
        return checkoutReservation(r, admin, now, null);
    }

    public ValidationResult checkoutReservation(Reservation r, User admin, LocalDateTime now, String preferredAssetId) {
        ValidationResult check = validateCheckout(r, admin, now);
        if (!check.isValid()) {
            return check;
        }
        Equipment equipment = dataStore.findEquipmentById(r.getEquipmentId());

        EquipmentUnit assignedUnit = null;
        if (preferredAssetId != null) {
            EquipmentUnit candidate = dataStore.findUnitByAssetId(preferredAssetId);
            if (candidate != null && equipment.getEquipmentId().equals(candidate.getEquipmentId())) {
                if (!candidate.isReady()) {
                    return ValidationResult.error("Unit asset " + candidate.getAssetId()
                            + " is currently " + candidate.getStatus() + " and cannot be checked out.");
                }
                assignedUnit = candidate;
            }
        }
        if (assignedUnit == null) {
            assignedUnit = dataStore.findFirstReadyUnit(equipment.getEquipmentId());
        }

        BorrowingRecord record = new BorrowingRecord(equipment.getName(), r.getRequesterName(),
                now.toLocalDate().toString(), r.getReturnDate(), "Borrowed");
        record.setEquipmentId(equipment.getEquipmentId());
        if (assignedUnit != null) {
            record.setAssetId(assignedUnit.getAssetId());
        }
        record.setBorrowerId(r.getRequesterId());
        record.setReservationId(r.getReservationId());
        record.setExpectedReturnTime(r.getEndTime());
        record.setCheckedOutAt(now);
        if (admin != null) {
            record.setCheckedOutById(admin.getUserId());
            record.setCheckedOutByName(admin.getName());
        }

        final EquipmentUnit unitToLock = assignedUnit;
        dataStore.executeInTransaction(() -> {
            dataStore.addBorrowingRecord(record);
            if (unitToLock != null) {
                unitToLock.setStatus(EquipmentUnit.STATUS_BORROWED);
                dataStore.persistUnitUpdate(unitToLock);
            }
            r.setStatus("Checked Out");
            dataStore.persistReservationStatus(r);
            String unitText = unitToLock == null ? "" : " [Asset " + unitToLock.getAssetId() + "]";
            notifications.notifyUserOnce(r.getRequesterId(), NotificationService.TYPE_CHECKOUT,
                    "You checked out " + equipment.getName() + unitText + " (reservation " + r.getReservationId()
                            + "). Return it by " + r.getReturnDate() + " " + r.getEndTime() + ".",
                    "CHECKOUT:" + record.getBorrowingId());
        });
        String assetNote = assignedUnit == null ? "" : " (Asset " + assignedUnit.getAssetId() + ")";
        return ValidationResult.ok("Checked out " + equipment.getName() + assetNote + " to " + r.getRequesterName() + ".");
    }

    // Every rule a checkout must satisfy. Also used by the QR confirmation panel to
    // RE-validate right before approving.
    public ValidationResult validateCheckout(Reservation r, User admin, LocalDateTime now) {
        if (admin != null && !"Administrator".equals(admin.getRole())) {
            return ValidationResult.error("Only an administrator can process a checkout.");
        }
        if (r == null) {
            return ValidationResult.error("Please select a reservation first.");
        }
        if (!"Approved".equals(r.getStatus())) {
            return ValidationResult.error("Only approved reservations can be checked out (this one is "
                    + r.getStatus() + ").");
        }
        Equipment equipment = dataStore.findEquipmentById(r.getEquipmentId());
        if (equipment == null) {
            return ValidationResult.error("The reserved equipment no longer exists.");
        }
        if (equipment.isOutOfService()) {
            return ValidationResult.error("This equipment is currently out of service ("
                    + equipment.getAvailabilityStatus() + ") and cannot be borrowed.");
        }
        LocalDateTime end = r.getEndDateTime();
        if (end != null && !end.isAfter(now)) {
            return ValidationResult.error("This reservation's time window has already ended.");
        }
        availabilityService.refreshAll(now); // makes equipment.getBorrowedCount() current
        if (equipment.getBorrowedCount() >= equipment.getQuantity()) {
            return ValidationResult.error("All units of " + equipment.getName() + " are already borrowed.");
        }
        return ValidationResult.ok();
    }

    // ---------------------- Return ----------------------

    public ValidationResult returnEquipment(BorrowingRecord record) {
        return returnEquipment(record, null, null, LocalDateTime.now());
    }

    // Validates, then (inside one transaction): closes the loan with the actual return
    // date/time and the administrator, records the inspected condition, completes the
    // reservation, updates the equipment (Ready, or Under Maintenance when the condition
    // is "Needs Maintenance" - which also opens a maintenance request) and notifies the borrower.
    // condition == null leaves the equipment's condition untouched (legacy callers).
    public ValidationResult returnEquipment(BorrowingRecord record, User admin, String condition, LocalDateTime now) {
        ValidationResult check = validateReturn(record, admin, condition);
        if (!check.isValid()) {
            return check;
        }
        boolean wasLate = record.isOverdueAt(now);
        Equipment equipment = dataStore.findEquipmentById(record.getEquipmentId());

        dataStore.executeInTransaction(() -> {
            record.setStatus("Returned");
            record.setDateReturned(now.toLocalDate().toString());
            record.setReturnedAt(now);
            record.setReturnCondition(condition);
            if (admin != null) {
                record.setReturnedById(admin.getUserId());
                record.setReturnedByName(admin.getName());
            }
            Reservation reservation = dataStore.findReservationById(record.getReservationId());
            if (reservation != null && "Checked Out".equals(reservation.getStatus())) {
                reservation.setStatus("Completed");
                dataStore.persistReservationStatus(reservation);
            }
            dataStore.persistBorrowingReturn(record);

            if (record.getAssetId() != null) {
                EquipmentUnit unit = dataStore.findUnitByAssetId(record.getAssetId());
                if (unit != null) {
                    if (CONDITION_NEEDS_MAINTENANCE.equals(condition)) {
                        unit.setCondition("Under Maintenance");
                        unit.setStatus(EquipmentUnit.STATUS_MAINTENANCE);
                    } else {
                        if (condition != null) {
                            unit.setCondition(condition);
                        }
                        unit.setStatus(EquipmentUnit.STATUS_READY);
                    }
                    dataStore.persistUnitUpdate(unit);
                }
            }

            if (equipment != null && condition != null) {
                applyReturnedCondition(equipment, record, admin, condition);
            }
            notifications.notifyUserOnce(record.getBorrowerId(), NotificationService.TYPE_RETURN,
                    record.getEquipmentName() + " was returned" + (wasLate ? " (late)." : ". Thank you!"),
                    "RETURN:" + record.getBorrowingId());
            notifications.notifyAdminsOnce(NotificationService.TYPE_RETURN,
                    record.getEquipmentName() + " (" + record.getBorrowingId() + ") was returned by "
                            + record.getBorrowerName() + " - condition: " + (condition == null ? "not recorded" : condition)
                            + (wasLate ? " - LATE." : "."),
                    "RETURN:" + record.getBorrowingId());
        });
        return ValidationResult.ok("Returned " + record.getEquipmentName() + (wasLate ? " (late)." : "."));
    }

    public ValidationResult validateReturn(BorrowingRecord record, User admin, String condition) {
        if (admin != null && !"Administrator".equals(admin.getRole())) {
            return ValidationResult.error("Only an administrator can process a return.");
        }
        if (record == null) {
            return ValidationResult.error("Please select a borrowing record first.");
        }
        if ("Returned".equals(record.getStatus())) {
            return ValidationResult.error("This item has already been returned.");
        }
        if (condition != null) {
            boolean known = false;
            for (String c : RETURN_CONDITIONS) {
                known |= c.equals(condition);
            }
            if (!known) {
                return ValidationResult.error("Please choose the returned condition (Good, Fair or Needs Maintenance).");
            }
        }
        return ValidationResult.ok();
    }

    // Equipment status after a return:
    //  - "Needs Maintenance": condition becomes Under Maintenance and a maintenance request
    //    is opened, so the item can NOT be treated as Ready until it is cleared.
    //  - Good / Fair: the item is Ready again - unless it is still under maintenance
    //    (an open request, or an admin-set "Under Maintenance" condition), which stays.
    private void applyReturnedCondition(Equipment equipment, BorrowingRecord record, User admin, String condition) {
        if (CONDITION_NEEDS_MAINTENANCE.equals(condition)) {
            maintenance.reportDamageOnReturn(equipment, record, admin);
        } else if (!"Under Maintenance".equals(equipment.getCondition())) {
            equipment.setCondition(condition);
            dataStore.persistEquipmentUpdate(equipment);
        }
    }

    // ---------------------- Overdue monitoring / lists ----------------------

    public boolean isOverdue(BorrowingRecord record) {
        return record.isOverdueAt(LocalDateTime.now());
    }

    // Builds the 1:1 traceable Borrowing Transaction Receipt from a saved BorrowingRecord.
    public BorrowingReceipt getReceipt(BorrowingRecord record) {
        return BorrowingReceipt.buildFrom(record);
    }

    public String getReceiptText(BorrowingRecord record) {
        BorrowingReceipt receipt = getReceipt(record);
        return receipt == null ? "" : receipt.toFormattedText();
    }

    // Loans that are currently out (not yet returned). Returned items are not listed.
    public ArrayList<BorrowingRecord> getCurrentlyBorrowed() {
        ArrayList<BorrowingRecord> out = new ArrayList<>();
        for (BorrowingRecord b : dataStore.getBorrowingHistoryRaw()) {
            if ("Borrowed".equals(b.getStatus())) {
                out.add(b);
            }
        }
        return out;
    }

    // Loans still out whose expected return date/time has passed.
    public ArrayList<BorrowingRecord> getOverdue(LocalDateTime now) {
        ArrayList<BorrowingRecord> late = new ArrayList<>();
        for (BorrowingRecord b : dataStore.getBorrowingHistoryRaw()) {
            if (b.isOverdueAt(now)) {
                late.add(b);
            }
        }
        return late;
    }

    // The full transaction history (borrowed and returned), oldest first.
    public ArrayList<BorrowingRecord> getHistory() {
        return dataStore.getBorrowingList();
    }

    // The still-open loan(s) of one equipment item, oldest checkout first.
    public ArrayList<BorrowingRecord> getOpenLoansFor(String equipmentId) {
        ArrayList<BorrowingRecord> open = new ArrayList<>();
        for (BorrowingRecord b : dataStore.getBorrowingHistoryRaw()) {
            if ("Borrowed".equals(b.getStatus()) && equipmentId != null && equipmentId.equals(b.getEquipmentId())) {
                open.add(b);
            }
        }
        return open;
    }

    // Counts loans by displayed status ("Borrowed", "Overdue", "Returned")
    // with one pass over the loan history, using a HashMap as the tally.
    //   Time: O(B)   Space: O(1) - at most three keys
    public HashMap<String, Integer> countByStatus() {
        HashMap<String, Integer> counts = new HashMap<>();
        for (BorrowingRecord b : dataStore.getBorrowingHistoryRaw()) {
            counts.merge(b.getDisplayStatus(), 1, Integer::sum);
        }
        return counts;
    }
}
