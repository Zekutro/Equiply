package equiply.service;

import equiply.data.DataStore;
import equiply.model.BorrowingRecord;
import equiply.model.Equipment;
import equiply.model.EquipmentUnit;
import equiply.model.MaintenanceRequest;
import equiply.model.User;
import equiply.util.ValidationResult;

import java.time.LocalDateTime;
import java.util.ArrayList;

/**
 * Maintenance workflow:
 *   report damage  ->  Pending  ->  start work (In Progress)  ->  complete
 *   (repair details + condition after)  ->  clear for use (Cleared).
 *
 * The equipment is set to "Under Maintenance" the moment damage is reported
 * and goes back to Ready ONLY when its last open request is Cleared - so
 * equipment under maintenance can never be treated as Ready. Every request is
 * kept (never deleted) as maintenance history.
 *
 * Who may do what: any logged-in user can REPORT damage; only Maintenance
 * staff and Administrators can assign, work on, complete or clear requests.
 * Limitation: maintenance applies to the equipment RECORD as a whole, not to
 * one physical unit of a multi-unit record.
 */
public class MaintenanceService {

    public static final String[] CONDITIONS_AFTER = {"Good", "Fair", "Poor"};

    private final DataStore dataStore;
    private final NotificationService notifications;

    public MaintenanceService() {
        this.dataStore = DataStore.getInstance();
        this.notifications = new NotificationService();
    }

    public static boolean isStaff(User u) {
        return u != null && ("Maintenance".equals(u.getRole()) || "Administrator".equals(u.getRole()));
    }

    // ---------------------- Report ----------------------

    public ValidationResult reportDamage(User reporter, String equipmentId, String issue, String description) {
        return reportDamage(reporter, equipmentId, null, issue, description);
    }

    /**
     * Reports damage for either a specific physical Unit Asset (assetId != null, e.g. "EQ004-03")
     * — keeping other identical units available — or the entire catalog record (assetId == null).
     */
    public ValidationResult reportDamage(User reporter, String equipmentId, String assetId,
                                         String issue, String description) {
        if (reporter == null) {
            return ValidationResult.error("You must be logged in to report equipment.");
        }
        EquipmentUnit targetUnit = null;
        if (assetId != null && !assetId.trim().isEmpty()) {
            targetUnit = dataStore.findUnitByAssetId(assetId.trim());
            if (targetUnit == null) {
                return ValidationResult.error("Unit asset " + assetId + " could not be found.");
            }
            if (equipmentId == null || equipmentId.trim().isEmpty()) {
                equipmentId = targetUnit.getEquipmentId();
            }
        }
        Equipment equipment = dataStore.findEquipmentById(equipmentId);
        if (equipment == null) {
            return ValidationResult.error("Please select the equipment that needs maintenance.");
        }
        if (issue == null || issue.trim().length() < 3) {
            return ValidationResult.error("Please state the issue (for example \"Cracked lens\").");
        }
        MaintenanceRequest request = create(equipment, targetUnit, reporter, issue.trim(), description);
        new AvailabilityService().refreshAll();
        String targetLabel = targetUnit != null
                ? equipment.getName() + " (Unit " + targetUnit.getAssetId() + ")"
                : equipment.getName();
        return ValidationResult.ok("Maintenance request " + request.getRequestId() + " was created for "
                + targetLabel + ". Marked Under Maintenance.");
    }

    // Used by BorrowingService when an admin records "Needs Maintenance" at return time.
    // Creates a request unless one is already open for that equipment/unit.
    public MaintenanceRequest reportDamageOnReturn(Equipment equipment, BorrowingRecord record, User admin) {
        EquipmentUnit unit = record.getAssetId() == null ? null : dataStore.findUnitByAssetId(record.getAssetId());
        ArrayList<MaintenanceRequest> open = getOpenFor(equipment.getEquipmentId());
        if (unit == null && !open.isEmpty()) {
            equipment.setCondition("Under Maintenance");
            dataStore.persistEquipmentUpdate(equipment);
            new AvailabilityService().refreshAll();
            return open.get(0);
        }
        User reporter = admin;
        if (reporter == null) {
            reporter = dataStore.getUsersRaw().get(0);
        }
        MaintenanceRequest created = create(equipment, unit, reporter, "Reported damaged on return",
                "Returned by " + record.getBorrowerName() + " (" + record.getBorrowingId()
                        + (unit == null ? "" : ", Asset " + unit.getAssetId())
                        + ") and recorded as needing maintenance.");
        new AvailabilityService().refreshAll();
        return created;
    }

    private MaintenanceRequest create(Equipment equipment, EquipmentUnit unit, User reporter,
                                      String issue, String description) {
        MaintenanceRequest request = new MaintenanceRequest(equipment.getEquipmentId(), equipment.getName(),
                reporter.getUserId(), reporter.getName(), issue, description, LocalDateTime.now());
        if (unit != null) {
            request.setAssetId(unit.getAssetId());
        }
        dataStore.executeInTransaction(() -> {
            dataStore.addMaintenanceRequest(request);
            if (unit != null) {
                // Per-unit maintenance: mark ONLY the affected physical unit Under Maintenance
                // so remaining identical units stay Ready.
                unit.setCondition("Under Maintenance");
                unit.setStatus(EquipmentUnit.STATUS_MAINTENANCE);
                dataStore.persistUnitUpdate(unit);
            } else {
                equipment.setCondition("Under Maintenance");
                dataStore.persistEquipmentUpdate(equipment);
            }
            String assetText = unit == null ? equipment.getEquipmentId() : unit.getAssetId();
            String text = "Maintenance request " + request.getRequestId() + ": " + equipment.getName()
                    + " (" + assetText + ") - " + issue + ". Reported by " + reporter.getName() + ".";
            String key = "MAINT-NEW:" + request.getRequestId();
            notifications.notifyRole("Maintenance", NotificationService.TYPE_MAINTENANCE, text, key);
            notifications.notifyAdminsOnce(NotificationService.TYPE_MAINTENANCE, text, key);
            notifications.notifyUserOnce(reporter.getUserId(), NotificationService.TYPE_MAINTENANCE,
                    "Your maintenance report " + request.getRequestId() + " for " + equipment.getName()
                            + " was received.", key);
        });
        return request;
    }

    // ---------------------- Staff actions ----------------------

    // An administrator assigns a request to a maintenance staff member.
    public ValidationResult assign(MaintenanceRequest request, User technician, User admin) {
        if (admin == null || !"Administrator".equals(admin.getRole())) {
            return ValidationResult.error("Only an administrator can assign maintenance requests.");
        }
        if (technician == null || !"Maintenance".equals(technician.getRole())) {
            return ValidationResult.error("Please choose a maintenance staff member.");
        }
        if (request == null || !request.isOpen() || MaintenanceRequest.COMPLETED.equals(request.getStatus())) {
            return ValidationResult.error("Only pending or in-progress requests can be assigned.");
        }
        request.setAssignedToId(technician.getUserId());
        request.setAssignedToName(technician.getName());
        dataStore.persistMaintenanceUpdate(request);
        notifications.notifyUserOnce(technician.getUserId(), NotificationService.TYPE_MAINTENANCE,
                "Maintenance request " + request.getRequestId() + " (" + request.getEquipmentName()
                        + ") was assigned to you.", "MAINT-ASSIGN:" + request.getRequestId() + "@" + technician.getUserId());
        return ValidationResult.ok(request.getRequestId() + " assigned to " + technician.getName() + ".");
    }

    // Pending -> In Progress. The staff member who starts it becomes its assignee if nobody was.
    public ValidationResult startWork(MaintenanceRequest request, User staff) {
        ValidationResult auth = requireStaff(staff);
        if (!auth.isValid()) {
            return auth;
        }
        if (request == null || !MaintenanceRequest.PENDING.equals(request.getStatus())) {
            return ValidationResult.error("Only a pending request can be started.");
        }
        if (request.getAssignedToId() != null && !request.getAssignedToId().equals(staff.getUserId())
                && !"Administrator".equals(staff.getRole())) {
            return ValidationResult.error("This request is assigned to " + request.getAssignedToName() + ".");
        }
        if (request.getAssignedToId() == null && "Maintenance".equals(staff.getRole())) {
            request.setAssignedToId(staff.getUserId());
            request.setAssignedToName(staff.getName());
        }
        request.setStatus(MaintenanceRequest.IN_PROGRESS);
        appendNote(request, staff, "Work started.");
        dataStore.persistMaintenanceUpdate(request);
        notifyReporter(request, "Maintenance on " + request.getEquipmentName() + " has started ("
                + request.getRequestId() + ").", "MAINT-START:" + request.getRequestId());
        return ValidationResult.ok(request.getRequestId() + " is now In Progress.");
    }

    // Adds a progress note to an In Progress request.
    public ValidationResult addProgress(MaintenanceRequest request, User staff, String note) {
        ValidationResult auth = requireStaff(staff);
        if (!auth.isValid()) {
            return auth;
        }
        if (request == null || !MaintenanceRequest.IN_PROGRESS.equals(request.getStatus())) {
            return ValidationResult.error("Progress can only be added to a request that is In Progress.");
        }
        if (note == null || note.trim().isEmpty()) {
            return ValidationResult.error("Please enter a progress note.");
        }
        appendNote(request, staff, note.trim());
        dataStore.persistMaintenanceUpdate(request);
        notifyReporter(request, "Update on " + request.getRequestId() + " (" + request.getEquipmentName() + "): "
                + note.trim(), "MAINT-NOTE:" + request.getRequestId() + "@" + LocalDateTime.now());
        return ValidationResult.ok("Progress recorded.");
    }

    // In Progress -> Completed: the repair is finished; repair details and the condition
    // after maintenance are recorded. The equipment is STILL Under Maintenance until cleared.
    public ValidationResult complete(MaintenanceRequest request, User staff, String repairDetails, String conditionAfter) {
        ValidationResult auth = requireStaff(staff);
        if (!auth.isValid()) {
            return auth;
        }
        if (request == null || !MaintenanceRequest.IN_PROGRESS.equals(request.getStatus())) {
            return ValidationResult.error("Only a request that is In Progress can be completed.");
        }
        if (repairDetails == null || repairDetails.trim().isEmpty()) {
            return ValidationResult.error("Please describe the repair that was done.");
        }
        if (!isAllowedCondition(conditionAfter)) {
            return ValidationResult.error("Please choose the equipment condition after maintenance (Good, Fair or Poor).");
        }
        request.setRepairDetails(repairDetails.trim());
        request.setConditionAfter(conditionAfter);
        request.setCompletedAt(LocalDateTime.now());
        request.setStatus(MaintenanceRequest.COMPLETED);
        appendNote(request, staff, "Repair completed. Condition after: " + conditionAfter + ".");
        dataStore.persistMaintenanceUpdate(request);
        String text = "Repair of " + request.getEquipmentName() + " (" + request.getRequestId()
                + ") is completed and awaiting clearance for use.";
        notifyReporter(request, text, "MAINT-DONE:" + request.getRequestId());
        notifications.notifyAdminsOnce(NotificationService.TYPE_MAINTENANCE, text, "MAINT-DONE:" + request.getRequestId());
        return ValidationResult.ok(request.getRequestId() + " completed. Clear it for use to return the equipment to service.");
    }

    // Completed -> Cleared: the equipment is cleared for use. Its condition becomes the recorded
    // "condition after", and it is Ready again - unless another request for it is still open.
    public ValidationResult clearForUse(MaintenanceRequest request, User staff) {
        ValidationResult auth = requireStaff(staff);
        if (!auth.isValid()) {
            return auth;
        }
        if (request == null || !MaintenanceRequest.COMPLETED.equals(request.getStatus())) {
            return ValidationResult.error("Only a completed repair can be cleared for use.");
        }
        Equipment equipment = dataStore.findEquipmentById(request.getEquipmentId());
        dataStore.executeInTransaction(() -> {
            request.setStatus(MaintenanceRequest.CLEARED);
            request.setClearedById(staff.getUserId());
            request.setClearedByName(staff.getName());
            request.setClearedAt(LocalDateTime.now());
            dataStore.persistMaintenanceUpdate(request);
            if (request.getAssetId() != null) {
                EquipmentUnit unit = dataStore.findUnitByAssetId(request.getAssetId());
                if (unit != null && getOpenForUnit(unit.getAssetId()).isEmpty()) {
                    unit.setCondition(request.getConditionAfter());
                    unit.setStatus(EquipmentUnit.STATUS_READY);
                    dataStore.persistUnitUpdate(unit);
                }
            } else if (equipment != null && getOpenFor(equipment.getEquipmentId()).isEmpty()) {
                equipment.setCondition(request.getConditionAfter());
                dataStore.persistEquipmentUpdate(equipment);
            }
            String text = request.getEquipmentName()
                    + (request.getAssetId() == null ? "" : " (" + request.getAssetId() + ")")
                    + " was cleared for use (" + request.getRequestId() + ").";
            notifyReporter(request, text, "MAINT-CLEAR:" + request.getRequestId());
            notifications.notifyAdminsOnce(NotificationService.TYPE_MAINTENANCE, text, "MAINT-CLEAR:" + request.getRequestId());
        });
        new AvailabilityService().refreshAll();
        return ValidationResult.ok(request.getEquipmentName() + " is cleared for use.");
    }

    public ArrayList<MaintenanceRequest> getOpenForUnit(String assetId) {
        ArrayList<MaintenanceRequest> open = new ArrayList<>();
        if (assetId == null) return open;
        for (MaintenanceRequest m : dataStore.getMaintenanceRaw()) {
            if (assetId.equalsIgnoreCase(m.getAssetId()) && m.isOpen()) {
                open.add(m);
            }
        }
        return open;
    }

    public ValidationResult cancel(MaintenanceRequest request, User staff) {
        ValidationResult auth = requireStaff(staff);
        if (!auth.isValid()) {
            return auth;
        }
        if (request == null || !(MaintenanceRequest.PENDING.equals(request.getStatus())
                || MaintenanceRequest.IN_PROGRESS.equals(request.getStatus()))) {
            return ValidationResult.error("Only a pending or in-progress request can be cancelled.");
        }
        Equipment equipment = dataStore.findEquipmentById(request.getEquipmentId());
        dataStore.executeInTransaction(() -> {
            request.setStatus(MaintenanceRequest.CANCELLED);
            dataStore.persistMaintenanceUpdate(request);
            // Cancelling does NOT release the equipment: only clearance (or an administrator
            // editing the condition) does, so a mistaken cancel can never put damaged gear back in service.
        });
        return ValidationResult.ok(request.getRequestId() + " cancelled. " + (equipment == null ? ""
                : equipment.getName() + " stays Under Maintenance until an administrator edits its condition."));
    }

    // ---------------------- Views ----------------------

    public ArrayList<MaintenanceRequest> getAll() {
        return dataStore.getMaintenanceList();
    }

    // What a maintenance staff member sees: requests assigned to them plus unassigned pending ones.
    public ArrayList<MaintenanceRequest> getAssignedOrPendingFor(User staff) {
        ArrayList<MaintenanceRequest> mine = new ArrayList<>();
        for (MaintenanceRequest m : dataStore.getMaintenanceRaw()) {
            if (!m.isOpen()) {
                continue;
            }
            boolean assignedToMe = staff != null && staff.getUserId().equals(m.getAssignedToId());
            boolean unassignedPending = m.getAssignedToId() == null && MaintenanceRequest.PENDING.equals(m.getStatus());
            if (assignedToMe || unassignedPending || (staff != null && "Administrator".equals(staff.getRole()))) {
                mine.add(m);
            }
        }
        return mine;
    }

    public ArrayList<MaintenanceRequest> getOpenFor(String equipmentId) {
        ArrayList<MaintenanceRequest> open = new ArrayList<>();
        for (MaintenanceRequest m : dataStore.getMaintenanceRaw()) {
            if (m.isOpen() && m.getEquipmentId().equals(equipmentId)) {
                open.add(m);
            }
        }
        return open;
    }

    // Complete history of one equipment item (all statuses), oldest first.
    public ArrayList<MaintenanceRequest> getHistoryFor(String equipmentId) {
        ArrayList<MaintenanceRequest> history = new ArrayList<>();
        for (MaintenanceRequest m : dataStore.getMaintenanceRaw()) {
            if (m.getEquipmentId().equals(equipmentId)) {
                history.add(m);
            }
        }
        return history;
    }

    // ---------------------- helpers ----------------------

    private ValidationResult requireStaff(User staff) {
        return isStaff(staff) ? ValidationResult.ok()
                : ValidationResult.error("Only maintenance staff or an administrator can do this.");
    }

    private boolean isAllowedCondition(String c) {
        for (String allowed : CONDITIONS_AFTER) {
            if (allowed.equals(c)) {
                return true;
            }
        }
        return false;
    }

    private void appendNote(MaintenanceRequest request, User by, String note) {
        String line = "[" + LocalDateTime.now().withNano(0).toString().replace('T', ' ') + "] " + by.getName() + ": " + note;
        String old = request.getProgressNotes();
        request.setProgressNotes(old == null || old.isEmpty() ? line : old + "\n" + line);
    }

    private void notifyReporter(MaintenanceRequest request, String text, String key) {
        notifications.notifyUserOnce(request.getReportedById(), NotificationService.TYPE_MAINTENANCE, text, key);
    }
}
