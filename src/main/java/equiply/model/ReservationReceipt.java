package equiply.model;

import equiply.service.UrgencyLevel;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * A traceable receipt for a reservation. It is a plain snapshot of the
 * saved Reservation record: every field comes straight from the record
 * (see buildFrom), and ReservationService.getReceiptText() rebuilds it
 * from the CURRENT record each time, so what the user sees always matches
 * what is stored in the database (including the current status, and the
 * urgency level if an administrator corrected it).
 *
 * Contents (Phase 2, Part 4): reservation ID, equipment ID and name,
 * requester name and user ID, purpose and comments, reservation date,
 * start/end time, expected return date and time, urgency level,
 * submission date/time and current status.
 */
public class ReservationReceipt {

    private static final DateTimeFormatter SUBMITTED_FORMAT =
            DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a");

    private final String reservationId;
    private final String equipmentId;
    private final String equipmentName;
    private final String requesterUserId;
    private final String requesterName;
    private final String purpose;
    private final String purposeCategory;
    private final String comments;
    private final String reservationDate;
    private final String startTime;
    private final String returnDate;
    private final String endTime;
    private final int urgencyRank;
    private final String urgencyLabel;
    private final String statusAtSubmission;
    private final LocalDateTime submittedAt;
    private final String decidedByName;
    private final LocalDateTime decidedAt;

    public ReservationReceipt(String reservationId, String equipmentId, String equipmentName,
                               String requesterUserId, String requesterName, String purpose,
                               String purposeCategory, String comments,
                               String reservationDate, String startTime, String returnDate, String endTime,
                               int urgencyRank, String urgencyLabel, String statusAtSubmission,
                               LocalDateTime submittedAt, String decidedByName, LocalDateTime decidedAt) {
        this.reservationId = reservationId;
        this.equipmentId = equipmentId;
        this.equipmentName = equipmentName;
        this.requesterUserId = requesterUserId;
        this.requesterName = requesterName;
        this.purpose = purpose;
        this.purposeCategory = purposeCategory;
        this.comments = comments == null ? "" : comments;
        this.reservationDate = reservationDate;
        this.startTime = startTime;
        this.returnDate = returnDate;
        this.endTime = endTime;
        this.urgencyRank = urgencyRank;
        this.urgencyLabel = urgencyLabel;
        this.statusAtSubmission = statusAtSubmission;
        this.submittedAt = submittedAt;
        this.decidedByName = decidedByName;
        this.decidedAt = decidedAt;
    }

    // Older constructor (no category/comments/decision) kept so existing
    // code and tests keep working.
    public ReservationReceipt(String reservationId, String equipmentId, String equipmentName,
                               String requesterUserId, String requesterName, String purpose,
                               String reservationDate, String startTime, String returnDate, String endTime,
                               int urgencyRank, String urgencyLabel, String statusAtSubmission,
                               LocalDateTime submittedAt) {
        this(reservationId, equipmentId, equipmentName, requesterUserId, requesterName, purpose,
                null, "", reservationDate, startTime, returnDate, endTime, urgencyRank, urgencyLabel,
                statusAtSubmission, submittedAt, null, null);
    }

    // Builds a receipt from a Reservation (a fresh one, or one loaded from MySQL).
    public static ReservationReceipt buildFrom(Reservation r) {
        return new ReservationReceipt(
                r.getReservationId(),
                r.getEquipmentId(),
                r.getEquipmentName(),
                r.getRequesterId(),
                r.getRequesterName(),
                r.getPurpose(),
                r.getPurposeCategory(),
                r.getComments(),
                r.getReservationDate(),
                r.getStartTime(),
                r.getReturnDate(),
                r.getEndTime(),
                r.getPriorityRank(),
                r.getUrgencyLabel(),
                r.getStatus(),
                r.getSubmittedAt(),
                r.getDecidedByName(),
                r.getDecidedAt()
        );
    }

    public String getReservationId() { return reservationId; }
    public String getEquipmentId() { return equipmentId; }
    public String getEquipmentName() { return equipmentName; }
    public String getRequesterUserId() { return requesterUserId; }
    public String getRequesterName() { return requesterName; }
    public String getPurpose() { return purpose; }
    public String getPurposeCategory() { return purposeCategory; }
    public String getComments() { return comments; }
    public String getReservationDate() { return reservationDate; }
    public String getStartTime() { return startTime; }
    public String getReturnDate() { return returnDate; }
    public String getEndTime() { return endTime; }
    public int getUrgencyRank() { return urgencyRank; }
    public String getUrgencyLabel() { return urgencyLabel; }
    public String getUrgencyDisplay() { return UrgencyLevel.fromRank(urgencyRank).getDisplayName(); }
    public String getStatusAtSubmission() { return statusAtSubmission; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public String getDecidedByName() { return decidedByName; }
    public LocalDateTime getDecidedAt() { return decidedAt; }

    // Expected return = the reservation's return date and end time.
    public String getExpectedReturn() { return returnDate + " " + endTime; }

    // Plain-text receipt for a dialog, a text file or a printout. The
    // CURRENT status is passed in separately so the receipt shows what
    // the status is NOW.
    public String toFormattedText(String currentStatus) {
        String submittedText = submittedAt == null ? "unknown" : submittedAt.format(SUBMITTED_FORMAT);
        StringBuilder sb = new StringBuilder();
        sb.append("========================================\n");
        sb.append("        EQUIPLY RESERVATION RECEIPT\n");
        sb.append("========================================\n");
        sb.append("Reservation ID  : ").append(reservationId).append('\n');
        sb.append("Equipment       : ").append(equipmentName).append(" (").append(equipmentId).append(")\n");
        sb.append("Requested by    : ").append(requesterName).append(" (").append(requesterUserId).append(")\n");
        sb.append("Purpose         : ").append(purposeCategory == null ? purpose : purposeCategory).append('\n');
        sb.append("Comments        : ").append(comments.isEmpty() ? "-" : comments).append('\n');
        sb.append("Reservation date: ").append(reservationDate).append('\n');
        sb.append("Start time      : ").append(startTime).append('\n');
        sb.append("End time        : ").append(endTime).append('\n');
        sb.append("Expected return : ").append(getExpectedReturn()).append('\n');
        sb.append("Urgency level   : ").append(getUrgencyDisplay()).append('\n');
        sb.append("Submitted on    : ").append(submittedText).append('\n');
        sb.append("Status          : ").append(currentStatus).append('\n');
        if (decidedByName != null && decidedAt != null) {
            sb.append("Decided by      : ").append(decidedByName).append(" on ")
                    .append(decidedAt.format(SUBMITTED_FORMAT)).append('\n');
        }
        sb.append("========================================");
        return sb.toString();
    }

    @Override
    public String toString() {
        return toFormattedText(statusAtSubmission);
    }
}
