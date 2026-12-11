package equiply.service;

import equiply.data.DataStore;
import equiply.model.BorrowingRecord;
import equiply.model.Equipment;
import equiply.model.EquipmentUnit;
import equiply.model.Reservation;
import equiply.model.ReservationReceipt;
import equiply.model.UrgencyChange;
import equiply.model.User;
import equiply.structures.SimpleStack;
import equiply.util.DateTimeUtil;
import equiply.util.ValidationResult;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Application-logic layer for reservations: validation, creation (with
 * urgency-level classification and receipt generation), and the
 * administrator's decisions (approve, reject, process-next-by-priority,
 * undo, cancel). Notifications for each update are sent from here so
 * every screen behaves the same way.
 *
 * NOTE: Reservation CONFLICT DETECTION (overlap checking between two
 * reservations for the same equipment) has been intentionally REMOVED
 * per the Phase 1 system-logic update. Equipment quantity/availability
 * checking (AvailabilityService) still applies - a reservation still
 * requires the equipment to not be out of service - but two reservations
 * for the same equipment are no longer rejected for overlapping dates.
 */
public class ReservationService {

    private final DataStore dataStore;
    private final NotificationService notifications;

    public ReservationService() {
        this.dataStore = DataStore.getInstance();
        this.notifications = new NotificationService();
    }

    // ---------------------- Validation ----------------------

    public ValidationResult validate(String equipmentName, LocalDate pickupDate, String startTimeText,
                                      LocalDate dropoffDate, String endTimeText, String purpose) {
        return validate(equipmentName, pickupDate, startTimeText, dropoffDate, endTimeText, purpose,
                LocalDateTime.now());
    }

    // "now" is a parameter only so tests can use a fixed clock.
    public ValidationResult validate(String equipmentName, LocalDate pickupDate, String startTimeText,
                                      LocalDate dropoffDate, String endTimeText, String purpose,
                                      LocalDateTime now) {
        if (equipmentName == null || equipmentName.trim().isEmpty()) {
            return ValidationResult.error("Please select equipment to reserve.");
        }
        if (pickupDate == null || dropoffDate == null) {
            return ValidationResult.error("Please choose both a pick-up date and a drop-off date.");
        }
        if (startTimeText == null || startTimeText.trim().isEmpty()
                || endTimeText == null || endTimeText.trim().isEmpty()) {
            return ValidationResult.error("Please provide both a start time and an end time.");
        }

        LocalTime startTime = DateTimeUtil.parseTime(startTimeText);
        LocalTime endTime = DateTimeUtil.parseTime(endTimeText);
        if (startTime == null || endTime == null) {
            return ValidationResult.error("Times must look like \"9:00 AM\" or \"14:30\".");
        }
        if (purpose == null || purpose.trim().isEmpty()) {
            return ValidationResult.error("Please state the purpose of the reservation.");
        }

        LocalDateTime start = LocalDateTime.of(pickupDate, startTime);
        LocalDateTime end = LocalDateTime.of(dropoffDate, endTime);
        if (start.isBefore(now)) {
            return ValidationResult.error("The pick-up date/time cannot be in the past.");
        }
        if (!end.isAfter(start)) {
            return ValidationResult.error("The drop-off date/time must be after the pick-up date/time.");
        }

        Equipment equipment = dataStore.findEquipmentByName(equipmentName);
        if (equipment == null) {
            return ValidationResult.error("Selected equipment could not be found.");
        }
        if (equipment.isOutOfService()) {
            return ValidationResult.error("This equipment is currently unavailable (out of service).");
        }
        // NOTE: overlap/conflict checking against other active reservations
        // for this equipment has been removed (see class comment above).
        return ValidationResult.ok();
    }

    // Phase 2 form validation: purpose category, comments and schedule in one call.
    public ValidationResult validateRequest(String equipmentName, LocalDate pickupDate, String startTimeText,
                                             LocalDate dropoffDate, String endTimeText,
                                             PurposeCategory category, String comments, LocalDateTime now) {
        if (category == null) {
            return ValidationResult.error("Please choose the purpose of the reservation.");
        }
        if (category.requiresComments() && (comments == null || comments.trim().length() < 10)) {
            return ValidationResult.error("Please explain the reservation in the comments field (at least 10 characters) - "
                    + "required for \"" + category.getLabel() + "\".");
        }
        if (comments != null && comments.length() > 1000) {
            return ValidationResult.error("Comments are limited to 1000 characters.");
        }
        return validate(equipmentName, pickupDate, startTimeText, dropoffDate, endTimeText,
                category.getLabel(), now);
    }

    public ValidationResult validateRequest(String equipmentName, LocalDate pickupDate, String startTimeText,
                                             LocalDate dropoffDate, String endTimeText,
                                             PurposeCategory category, String comments) {
        return validateRequest(equipmentName, pickupDate, startTimeText, dropoffDate, endTimeText,
                category, comments, LocalDateTime.now());
    }

    // Kept so existing callers/tests can still parse times through the service.
    public LocalTime parseTime(String text) {
        return DateTimeUtil.parseTime(text);
    }

    // ---------------------- Create ----------------------

    // Creates a Pending reservation, classifies its URGENCY LEVEL from the
    // stated academic purpose (see UrgencyClassifier - rule table is
    // centralized there), records the requester's ID/role, puts the
    // request into the four-level priority scheduler (inside
    // DataStore.addReservation), generates its receipt, and sends
    // notifications.
    // Older entry point (free-text purpose). If the text is one of the
    // PurposeCategory labels that category is used, otherwise the old keyword
    // classifier decides the urgency.
    public Reservation createReservation(User requester, String equipmentName,
                                          LocalDate pickupDate, String startTimeText,
                                          LocalDate dropoffDate, String endTimeText, String purpose) {
        PurposeCategory category = PurposeCategory.fromLabel(purpose);
        UrgencyLevel urgency = category != null ? category.getDefaultUrgency()
                : UrgencyClassifier.classify(purpose);
        return create(requester, equipmentName, pickupDate, startTimeText, dropoffDate, endTimeText,
                purpose.trim(), category, "", urgency);
    }

    // Phase 2 entry point: the purpose CATEGORY decides the default urgency;
    // the user cannot choose the urgency directly.
    public Reservation createReservation(User requester, String equipmentName,
                                          LocalDate pickupDate, String startTimeText,
                                          LocalDate dropoffDate, String endTimeText,
                                          PurposeCategory category, String comments) {
        return create(requester, equipmentName, pickupDate, startTimeText, dropoffDate, endTimeText,
                category.getLabel(), category, comments == null ? "" : comments.trim(),
                category.getDefaultUrgency());
    }

    private Reservation create(User requester, String equipmentName, LocalDate pickupDate, String startTimeText,
                                LocalDate dropoffDate, String endTimeText, String purpose,
                                PurposeCategory category, String comments, UrgencyLevel urgency) {
        Reservation reservation = new Reservation(
                requester.getName(),
                equipmentName,
                pickupDate.toString(),
                DateTimeUtil.normalizeTime(startTimeText.trim()),   // stored as "9:00 AM" everywhere
                dropoffDate.toString(),
                DateTimeUtil.normalizeTime(endTimeText.trim()),
                purpose,
                "Pending"
        );
        reservation.setRequesterId(requester.getUserId());
        reservation.setRequesterRole(requester.getRole());
        reservation.setSubmittedAt(LocalDateTime.now());
        reservation.setPurposeCategory(category == null ? null : category.getLabel());
        reservation.setComments(comments);

        // Urgency level = the PRIMARY comparator of the four-level priority scheduler.
        reservation.setPriorityRank(urgency.getRank());
        reservation.setUrgencyLabel(urgency.getLabel());

        Equipment equipment = dataStore.findEquipmentByName(equipmentName);
        if (equipment != null) {
            reservation.setEquipmentId(equipment.getEquipmentId());
        }
        dataStore.addReservation(reservation);

        // Receipt generated from the saved record.
        reservation.setReceipt(ReservationReceipt.buildFrom(reservation));

        String key = "SUBMITTED:" + reservation.getReservationId();
        notifications.notifyUserOnce(requester.getUserId(), NotificationService.TYPE_SUBMITTED,
                "Your reservation " + reservation.getReservationId() + " for " + equipmentName
                        + " was submitted and is Pending approval. (" + reservation.getPriorityLabel() + ")", key);
        notifications.notifyAdminsOnce(NotificationService.TYPE_SUBMITTED,
                "New request " + reservation.getReservationId() + ": " + equipmentName + " for "
                        + requester.getName() + " (" + reservation.getPriorityLabel() + ").", key);
        return reservation;
    }

    // ---------------------- Receipt ----------------------

    // The receipt for a reservation, rebuilt from the CURRENT saved record every
    // time (status, urgency level and decision details are always up to date and
    // identical to what is stored in the database).
    public ReservationReceipt getReceipt(Reservation r) {
        return r == null ? null : ReservationReceipt.buildFrom(r);
    }

    public String getReceiptText(Reservation r) {
        if (r == null) {
            return "No reservation selected.";
        }
        ReservationReceipt receipt = getReceipt(r);
        r.setReceipt(receipt);
        return receipt.toFormattedText(r.getStatus());
    }

    // ---------------------- Administrator decisions ----------------------

    public ValidationResult approve(Reservation r) {
        return approve(r, null);
    }

    public ValidationResult reject(Reservation r) {
        return reject(r, null);
    }

    // The administrator who decides is recorded on the reservation together
    // with the date/time. Synchronized so simultaneous approval attempts cannot
    // exceed available equipment capacity for overlapping time windows.
    public synchronized ValidationResult approve(Reservation r, User admin) {
        ValidationResult authorized = requireAdmin(admin);
        if (!authorized.isValid()) {
            return authorized;
        }
        if (r == null) {
            return ValidationResult.error("Please select a request first.");
        }
        if (!"Pending".equals(r.getStatus())) {
            return ValidationResult.error("Only pending requests can be approved (this one is "
                    + r.getStatus() + ").");
        }
        Equipment equipment = dataStore.findEquipmentById(r.getEquipmentId());
        if (equipment != null) {
            if (equipment.isOutOfService()) {
                return ValidationResult.error("Cannot approve: the equipment is currently out of service.");
            }
            ValidationResult capacityCheck = validateApprovalCapacity(equipment, r);
            if (!capacityCheck.isValid()) {
                return capacityCheck;
            }
        }

        dataStore.approveReservation(r, admin);
        new AvailabilityService().refreshAll();
        notifications.notifyUserOnce(r.getRequesterId(), NotificationService.TYPE_APPROVED,
                "Your reservation " + r.getReservationId() + " for " + r.getEquipmentName() + " was APPROVED"
                        + (admin == null ? "." : " by " + admin.getName() + "."),
                "APPROVED:" + r.getReservationId() + "@" + r.getDecidedAt());
        return ValidationResult.ok("Approved " + r.getReservationId() + ".");
    }

    /**
     * Capacity-aware overlap validation: verifies that approving this reservation
     * will not exceed usable physical units during its [start, end) window,
     * counting existing Approved reservations and active BorrowingRecords that overlap.
     */
    private ValidationResult validateApprovalCapacity(Equipment equipment, Reservation candidate) {
        int unitOutOfService = 0;
        for (EquipmentUnit u : dataStore.getUnitsForEquipment(equipment.getEquipmentId())) {
            if (EquipmentUnit.STATUS_MAINTENANCE.equals(u.getStatus())
                    || EquipmentUnit.STATUS_UNAVAILABLE.equals(u.getStatus())
                    || "Under Maintenance".equals(u.getCondition())) {
                unitOutOfService++;
            }
        }
        int usableCapacity = Math.max(0, equipment.getQuantity() - unitOutOfService);
        if (usableCapacity <= 0) {
            return ValidationResult.error("Cannot approve: all units of " + equipment.getName()
                    + " are currently under maintenance or unavailable.");
        }

        LocalDateTime candStart = candidate.getStartDateTime();
        LocalDateTime candEnd = candidate.getEndDateTime();

        int overlappingApproved = 0;
        for (Reservation existing : dataStore.getReservationsRaw()) {
            if (existing == candidate || !"Approved".equals(existing.getStatus())) {
                continue;
            }
            if (!equipment.getEquipmentId().equals(existing.getEquipmentId())) {
                continue;
            }
            if (windowsOverlap(candStart, candEnd, existing.getStartDateTime(), existing.getEndDateTime())) {
                overlappingApproved++;
            }
        }

        int overlappingLoans = 0;
        for (BorrowingRecord loan : dataStore.getBorrowingHistoryRaw()) {
            if (!"Borrowed".equals(loan.getStatus()) || !equipment.getEquipmentId().equals(loan.getEquipmentId())) {
                continue;
            }
            LocalDateTime loanStart = loan.getCheckedOutAt() != null
                    ? loan.getCheckedOutAt()
                    : LocalDate.parse(loan.getDateBorrowed()).atStartOfDay();
            LocalDateTime loanEnd = loan.getExpectedReturnDateTime();
            if (windowsOverlap(candStart, candEnd, loanStart, loanEnd)) {
                overlappingLoans++;
            }
        }

        if (overlappingApproved + overlappingLoans >= usableCapacity) {
            return ValidationResult.error("Cannot approve: capacity conflict for " + equipment.getName()
                    + " (" + overlappingApproved + " approved reservation(s) and " + overlappingLoans
                    + " active loan(s) already occupy all " + usableCapacity
                    + " usable unit(s) during this time window).");
        }
        return ValidationResult.ok();
    }

    private boolean windowsOverlap(LocalDateTime startA, LocalDateTime endA,
                                   LocalDateTime startB, LocalDateTime endB) {
        if (startA == null || endA == null || startB == null || endB == null) {
            return true; // conservative when timestamps are missing
        }
        return startA.isBefore(endB) && startB.isBefore(endA);
    }

    public ValidationResult reject(Reservation r, User admin) {
        ValidationResult authorized = requireAdmin(admin);
        if (!authorized.isValid()) {
            return authorized;
        }
        if (r == null) {
            return ValidationResult.error("Please select a request first.");
        }
        if (!"Pending".equals(r.getStatus())) {
            return ValidationResult.error("Only pending requests can be rejected (this one is "
                    + r.getStatus() + ").");
        }
        dataStore.rejectReservation(r, admin);
        notifications.notifyUserOnce(r.getRequesterId(), NotificationService.TYPE_REJECTED,
                "Your reservation " + r.getReservationId() + " for " + r.getEquipmentName() + " was REJECTED"
                        + (admin == null ? "." : " by " + admin.getName() + "."),
                "REJECTED:" + r.getReservationId() + "@" + r.getDecidedAt());
        return ValidationResult.ok("Rejected " + r.getReservationId() + ".");
    }

    // A null admin is accepted (legacy callers); a NON-null user must be an Administrator.
    private ValidationResult requireAdmin(User admin) {
        if (admin != null && !"Administrator".equals(admin.getRole())) {
            return ValidationResult.error("Only an administrator can approve or reject reservations.");
        }
        return ValidationResult.ok();
    }

    // ---------------------- Urgency correction (administrator) ----------------------

    // An administrator may correct the urgency level of a PENDING request when
    // justified (e.g. raise a school presentation to P1 because it is a major
    // academic presentation). A reason is required and the change is recorded
    // (UrgencyChange audit row). Priority decides processing ORDER only - this
    // does not approve anything.
    public ValidationResult overrideUrgency(Reservation r, int newRank, User admin, String reason) {
        if (admin == null || !"Administrator".equals(admin.getRole())) {
            return ValidationResult.error("Only an administrator can change a request's urgency level.");
        }
        if (r == null) {
            return ValidationResult.error("Please select a request first.");
        }
        if (!"Pending".equals(r.getStatus())) {
            return ValidationResult.error("Only pending requests can be reclassified (this one is "
                    + r.getStatus() + ").");
        }
        if (newRank < 1 || newRank > 4) {
            return ValidationResult.error("The urgency level must be between P1 and P4.");
        }
        if (newRank == r.getPriorityRank()) {
            return ValidationResult.error("The request is already " + r.getPriorityLabel() + ".");
        }
        if (reason == null || reason.trim().length() < 5) {
            return ValidationResult.error("Please give a reason for the change (at least 5 characters).");
        }
        UrgencyLevel level = UrgencyLevel.fromRank(newRank);
        UrgencyChange change = new UrgencyChange(r.getReservationId(), r.getPriorityRank(), newRank,
                admin.getUserId(), admin.getName(), reason.trim(), LocalDateTime.now());
        dataStore.executeInTransaction(() -> dataStore.reclassifyReservation(r, level, change));
        notifications.notifyUserOnce(r.getRequesterId(), NotificationService.TYPE_UPDATE,
                "An administrator changed the urgency of your reservation " + r.getReservationId() + " from P"
                        + change.getOldRank() + " to " + level.getDisplayName() + " (" + change.getReason() + ").",
                "URGENCY:" + r.getReservationId() + "@" + change.getChangedAt());
        return ValidationResult.ok(r.getReservationId() + " is now " + level.getDisplayName() + ".");
    }

    // Takes the HIGHEST-URGENCY pending request from the four-level
    // priority scheduler (see ReservationPriority / UrgencyClassifier for
    // the rules) and approves it.
    public ValidationResult processNextRequest() {
        return processNextRequest(null);
    }

    public ValidationResult processNextRequest(User admin) {
        Reservation next = dataStore.peekNextPendingRequest();
        if (next == null) {
            return ValidationResult.error("There are no pending requests in the queue.");
        }
        ValidationResult result = approve(next, admin);
        if (!result.isValid()) {
            return ValidationResult.error("Next in line is " + next.getReservationId() + ", but: "
                    + result.getMessage() + " Reject it manually to continue.");
        }
        return ValidationResult.ok("Processed " + next.getReservationId() + " (" + next.getEquipmentName()
                + ", " + next.getPriorityLabel() + ") for " + next.getRequesterName() + " -> Approved.");
    }

    // Reverses the most recent approve/reject (LIFO, via the SimpleStack).
    public ValidationResult undoLastAction() {
        SimpleStack<AdminAction> history = dataStore.getActionHistoryRaw();
        if (history.isEmpty()) {
            return ValidationResult.error("There is nothing left to undo.");
        }
        AdminAction last = history.peek();
        Reservation r = last.getReservation();

        // Stale entry: the reservation changed again after this decision
        // (e.g. approved, then checked out), so it can no longer be undone.
        if (!last.getNewStatus().equals(r.getStatus())) {
            history.pop(); // discard it so earlier decisions can still be undone
            return ValidationResult.error("Cannot undo " + r.getReservationId() + ": it is now \""
                    + r.getStatus() + "\". That entry was discarded.");
        }

        dataStore.undoLastAction();
        notifications.notifyUserOnce(r.getRequesterId(), NotificationService.TYPE_UPDATE,
                "An administrator changed your reservation " + r.getReservationId() + " back to \""
                        + last.getPreviousStatus() + "\".", "UNDO:" + r.getReservationId() + "@" + LocalDateTime.now());
        return ValidationResult.ok("Reverted " + r.getReservationId() + " back to \""
                + last.getPreviousStatus() + "\".");
    }

    // ---------------------- Cancel ----------------------

    // Only an active, not-yet-picked-up reservation can be cancelled.
    public ValidationResult cancelReservation(Reservation reservation) {
        if (reservation == null) {
            return ValidationResult.error("Please select a reservation first.");
        }
        if (!"Pending".equals(reservation.getStatus()) && !"Approved".equals(reservation.getStatus())) {
            return ValidationResult.error("Only pending or approved reservations can be cancelled.");
        }
        reservation.setStatus("Cancelled");
        dataStore.removeFromPendingQueue(reservation);
        dataStore.persistReservationStatus(reservation);
        notifications.notifyAdminsOnce(NotificationService.TYPE_UPDATE,
                "Reservation " + reservation.getReservationId() + " (" + reservation.getEquipmentName()
                        + ") was cancelled by " + reservation.getRequesterName() + ".",
                "CANCELLED:" + reservation.getReservationId());
        return ValidationResult.ok("Reservation " + reservation.getReservationId() + " cancelled.");
    }
}
