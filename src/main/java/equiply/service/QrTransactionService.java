package equiply.service;

import equiply.data.DataStore;
import equiply.model.BorrowingRecord;
import equiply.model.Equipment;
import equiply.model.EquipmentUnit;
import equiply.model.Reservation;
import equiply.model.User;
import equiply.util.ValidationResult;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.UUID;

/**
 * The logic behind the QR "Transaction Confirmation" panel.
 *
 *   1. preview(...)  - a scan (or a manually typed ID) is turned into a Preview: which
 *                      equipment, which transaction type (CHECKOUT or RETURN), which
 *                      reservation/loan, and whether it may be approved. NOTHING is
 *                      changed by a preview - scanning alone never approves anything.
 *   2. approve(...)  - the administrator presses APPROVE: everything is validated AGAIN
 *                      against the current data, then the checkout/return is executed
 *                      (one database transaction), recording the administrator and time.
 *   3. cancel(...)   - the administrator presses CANCEL: nothing is changed.
 *
 * Duplicate protection: every Preview is single-use. Once it has been approved (or cancelled),
 * further approve() calls with it are refused, so a double click or a repeated scan of the
 * same panel cannot create two transactions. A NEW scan builds a NEW preview from the current
 * data (e.g. after a checkout, the same item previews as a RETURN, and a second checkout of the
 * same reservation is refused because the reservation is no longer Approved).
 */
public class QrTransactionService {

    public static final String CHECKOUT = "CHECKOUT";
    public static final String RETURN = "RETURN";

    /** Everything the confirmation panel shows. */
    public static class Preview {
        private final String token = UUID.randomUUID().toString();
        private String scannedText;
        private String error;            // non-null = cannot be approved (shown to the admin)
        private boolean canApprove;
        private String type;             // CHECKOUT or RETURN (null if the code was not recognised)
        private Equipment equipment;
        private EquipmentUnit unit;      // non-null when a specific unit asset QR (e.g. EQ004-01) was scanned
        private Reservation reservation; // chosen reservation (checkout) or the loan's reservation (return)
        private BorrowingRecord borrowing;
        private ArrayList<Reservation> approvedReservations = new ArrayList<>();
        private ArrayList<BorrowingRecord> openLoans = new ArrayList<>();
        private boolean finished;        // approved or cancelled: no further approval allowed

        public String getToken() { return token; }
        public String getScannedText() { return scannedText; }
        public String getError() { return error; }
        public boolean canApprove() { return canApprove && !finished; }
        public String getType() { return type; }
        public Equipment getEquipment() { return equipment; }
        public EquipmentUnit getUnit() { return unit; }
        public Reservation getReservation() { return reservation; }
        public BorrowingRecord getBorrowing() { return borrowing; }
        public ArrayList<Reservation> getApprovedReservations() { return approvedReservations; }
        public ArrayList<BorrowingRecord> getOpenLoans() { return openLoans; }
        public boolean isFinished() { return finished; }

        public String getBorrowerName() {
            if (type == null) return null;
            if (RETURN.equals(type)) return borrowing == null ? null : borrowing.getBorrowerName();
            return reservation == null ? null : reservation.getRequesterName();
        }

        public String getBorrowerId() {
            if (type == null) return null;
            if (RETURN.equals(type)) return borrowing == null ? null : borrowing.getBorrowerId();
            return reservation == null ? null : reservation.getRequesterId();
        }

        // Plain-text summary for the panel / tests.
        public String toText() {
            StringBuilder sb = new StringBuilder();
            if (equipment == null) {
                return "Unknown or invalid QR code: " + scannedText;
            }
            sb.append("Transaction type : ").append(type).append('\n');
            sb.append("Catalog ID       : ").append(equipment.getEquipmentId()).append(" - ").append(equipment.getName()).append('\n');
            if (unit != null) {
                sb.append("Unit Asset ID    : ").append(unit.getAssetId())
                        .append(" (").append(unit.getStatus()).append(", ").append(unit.getCondition()).append(")\n");
            } else if (borrowing != null && borrowing.getAssetId() != null) {
                sb.append("Unit Asset ID    : ").append(borrowing.getAssetId()).append('\n');
            }
            sb.append("Category         : ").append(equipment.getCategory()).append('\n');
            sb.append("Current status   : ").append(equipment.getAvailabilityStatus())
                    .append(" (").append(equipment.getUnitSummary()).append(")\n");
            if (getBorrowerName() != null) {
                sb.append("Borrower         : ").append(getBorrowerName()).append(" (").append(getBorrowerId()).append(")\n");
            }
            if (reservation != null) {
                sb.append("Reservation      : ").append(reservation.getReservationId()).append(", ")
                        .append(reservation.getReservationDate()).append(' ').append(reservation.getStartTime())
                        .append(" to ").append(reservation.getReturnDate()).append(' ').append(reservation.getEndTime()).append('\n');
            }
            if (borrowing != null) {
                sb.append("Borrowing record : ").append(borrowing.getBorrowingId()).append(", checked out ")
                        .append(borrowing.getCheckedOutAt() == null ? borrowing.getDateBorrowed() : borrowing.getCheckedOutAt().toString().replace('T', ' '))
                        .append(", expected return ").append(borrowing.getExpectedReturn()).append(' ')
                        .append(borrowing.getExpectedReturnTime()).append('\n');
            }
            if (error != null) {
                sb.append("PROBLEM          : ").append(error).append('\n');
            }
            return sb.toString();
        }
    }

    private final DataStore dataStore;
    private final QrService qrService;
    private final AvailabilityService availability;
    private final BorrowingService borrowing;

    public QrTransactionService() {
        this.dataStore = DataStore.getInstance();
        this.qrService = new QrService();
        this.availability = new AvailabilityService();
        this.borrowing = new BorrowingService();
    }

    public Preview preview(String scannedText, User operator) {
        return preview(scannedText, operator, null, null, LocalDateTime.now());
    }

    // forcedType: null = automatic (RETURN if the item is out on loan, otherwise CHECKOUT),
    // or CHECKOUT / RETURN to choose when both are possible (e.g. a multi-unit item).
    // chosenId: a reservation ID (checkout) or borrowing ID (return); null = the first candidate.
    public Preview preview(String scannedText, User operator, String forcedType, String chosenId, LocalDateTime now) {
        Preview p = new Preview();
        p.scannedText = scannedText;

        Equipment equipment = qrService.findByScan(scannedText);
        if (equipment == null) {
            p.error = QrService.parseEquipmentId(scannedText) == null
                    ? "Invalid QR code: this is not an Equiply equipment code."
                    : "Unknown QR code: no registered equipment matches it.";
            return p;
        }
        p.equipment = equipment;
        p.unit = qrService.findUnitByScan(scannedText);
        availability.refreshAll(now);

        p.openLoans = borrowing.getOpenLoansFor(equipment.getEquipmentId());
        for (Reservation r : dataStore.getReservationsRaw()) {
            if ("Approved".equals(r.getStatus()) && equipment.getEquipmentId().equals(r.getEquipmentId())) {
                p.approvedReservations.add(r);
            }
        }
        p.approvedReservations.sort(Comparator.comparing(Reservation::getStartDateTime,
                Comparator.nullsLast(Comparator.naturalOrder())));

        // If a specific physical unit asset was scanned, match its loan first.
        BorrowingRecord loanForScannedUnit = null;
        if (p.unit != null) {
            for (BorrowingRecord b : p.openLoans) {
                if (p.unit.getAssetId().equalsIgnoreCase(b.getAssetId())) {
                    loanForScannedUnit = b;
                    break;
                }
            }
        }

        if (forcedType != null) {
            p.type = forcedType;
        } else if (p.unit != null) {
            p.type = loanForScannedUnit != null ? RETURN : CHECKOUT;
        } else {
            p.type = p.openLoans.isEmpty() ? CHECKOUT : RETURN;
        }

        String effectiveChosenId = chosenId;
        if (effectiveChosenId == null && RETURN.equals(p.type) && loanForScannedUnit != null) {
            effectiveChosenId = loanForScannedUnit.getBorrowingId();
        }

        if (CHECKOUT.equals(p.type)) {
            prepareCheckout(p, operator, effectiveChosenId, now);
        } else {
            prepareReturn(p, operator, effectiveChosenId);
        }
        p.canApprove = p.error == null;
        if (operator == null || !"Administrator".equals(operator.getRole())) {
            p.canApprove = false;
            if (p.error == null) {
                p.error = "Only an administrator can approve borrowing or returns.";
            }
        }
        return p;
    }

    private void prepareCheckout(Preview p, User operator, String chosenId, LocalDateTime now) {
        Equipment equipment = p.equipment;
        if (equipment.isOutOfService()) {
            p.error = "This equipment is " + equipment.getAvailabilityStatus() + " and cannot be checked out.";
            return;
        }
        if (p.approvedReservations.isEmpty()) {
            p.error = p.openLoans.isEmpty()
                    ? "There is no approved reservation for this equipment, so it cannot be checked out."
                    : "This equipment is already borrowed and has no other approved reservation.";
            return;
        }
        Reservation chosen = p.approvedReservations.get(0);
        if (chosenId != null) {
            chosen = null;
            for (Reservation r : p.approvedReservations) {
                if (r.getReservationId().equals(chosenId)) {
                    chosen = r;
                }
            }
            if (chosen == null) {
                p.error = "The selected reservation is no longer approved for this equipment.";
                return;
            }
        }
        p.reservation = chosen;
        ValidationResult check = borrowing.validateCheckout(chosen, operator != null && "Administrator".equals(operator.getRole()) ? operator : null, now);
        if (!check.isValid()) {
            p.error = check.getMessage();
        }
    }

    private void prepareReturn(Preview p, User operator, String chosenId) {
        if (p.openLoans.isEmpty()) {
            p.error = "This equipment is not currently borrowed, so there is nothing to return.";
            return;
        }
        BorrowingRecord chosen = p.openLoans.get(0);
        if (chosenId != null) {
            chosen = null;
            for (BorrowingRecord b : p.openLoans) {
                if (b.getBorrowingId().equals(chosenId)) {
                    chosen = b;
                }
            }
            if (chosen == null) {
                p.error = "The selected borrowing record is not open any more.";
                return;
            }
        }
        p.borrowing = chosen;
        p.reservation = dataStore.findReservationById(chosen.getReservationId());
    }

    // APPROVE. returnCondition is required for a RETURN (Good / Fair / Needs Maintenance) and ignored for a CHECKOUT.
    public synchronized ValidationResult approve(Preview p, User operator, String returnCondition) {
        return approve(p, operator, returnCondition, LocalDateTime.now());
    }

    public synchronized ValidationResult approve(Preview p, User operator, String returnCondition, LocalDateTime now) {
        if (p == null || p.equipment == null) {
            return ValidationResult.error("There is no valid transaction to approve.");
        }
        if (p.finished) {
            return ValidationResult.error("This transaction was already processed or cancelled. Scan the equipment again to start a new one.");
        }
        if (operator == null || !"Administrator".equals(operator.getRole())) {
            return ValidationResult.error("Only an administrator can approve borrowing or returns.");
        }
        if (RETURN.equals(p.type) && (returnCondition == null || returnCondition.trim().isEmpty())) {
            return ValidationResult.error("Please inspect the equipment and record its returned condition (Good, Fair or Needs Maintenance).");
        }
        // Re-validate against the CURRENT data (things may have changed since the scan).
        String chosenId = RETURN.equals(p.type)
                ? (p.borrowing == null ? null : p.borrowing.getBorrowingId())
                : (p.reservation == null ? null : p.reservation.getReservationId());
        Preview fresh = preview(p.scannedText, operator, p.type, chosenId, now);
        if (!fresh.canApprove()) {
            return ValidationResult.error(fresh.getError() == null ? "The transaction is no longer valid." : fresh.getError());
        }

        p.finished = true; // claim it BEFORE executing so a second click/thread cannot run it again
        ValidationResult result;
        try {
            if (CHECKOUT.equals(fresh.type)) {
                String preferredAssetId = fresh.unit == null ? null : fresh.unit.getAssetId();
                result = borrowing.checkoutReservation(fresh.reservation, operator, now, preferredAssetId);
            } else {
                result = borrowing.returnEquipment(fresh.borrowing, operator, returnCondition, now);
            }
        } catch (RuntimeException ex) { // e.g. DatabaseException: rolled back, nothing was saved
            p.finished = false;
            return ValidationResult.error("The transaction could not be saved and was rolled back: " + ex.getMessage());
        }
        if (!result.isValid()) {
            p.finished = false; // nothing changed, the admin may fix the problem and retry
        }
        return result;
    }

    // CANCEL: closes the preview; nothing is created or changed.
    public synchronized void cancel(Preview p) {
        if (p != null) {
            p.finished = true;
        }
    }
}
