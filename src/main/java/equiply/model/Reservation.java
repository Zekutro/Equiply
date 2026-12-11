package equiply.model;

import equiply.util.DateTimeUtil;

import java.time.LocalDateTime;

/**
 * A request to use a piece of equipment during a time window.
 *
 * Status life cycle:
 *   Pending -> Approved -> Checked Out -> Completed
 *   Pending -> Rejected
 *   Pending/Approved -> Cancelled
 */
public class Reservation {

    private String reservationId;
    private String requesterId;     // User.userId of the requester
    private String requesterName;
    private String requesterRole;   // Student, Faculty, Administrator - used for request priority
    // Links back to Equipment.equipmentId. Kept alongside equipmentName
    // because tables show the name, while conflict detection and lookups
    // use the stable ID.
    private String equipmentId;
    private String equipmentName;
    private String reservationDate; // pick-up date, ISO text e.g. 2026-10-25
    private String startTime;
    private String returnDate;
    private String endTime;
    private String purpose;
    private String status;

    // ---- Used by the four-level priority scheduler (see ReservationPriority / UrgencyClassifier) ----
    private int priorityRank = 4;       // urgency rank: 1 = most urgent (e.g. thesis defense/exam) ... 4 = least urgent
    private String urgencyLabel = "Low"; // human-readable name of that urgency level (Critical/High/Moderate/Low)
    private LocalDateTime submittedAt;  // exact moment the request was submitted; the priority queue's secondary comparator
    private long submissionOrder;       // increases with every new request; final, guaranteed-unique tie-break

    // ---- Phase 2: purpose, comments and the administrator's decision ----
    private String purposeCategory;     // one of PurposeCategory's labels (null for old records)
    private String comments = "";       // the requester's additional comments
    private String decidedById;         // administrator who approved/rejected
    private String decidedByName;
    private LocalDateTime decidedAt;    // when the decision was made

    // The receipt generated at the moment this reservation was created.
    private ReservationReceipt receipt;

    public Reservation(String requesterName, String equipmentName, String reservationDate,
                        String startTime, String returnDate, String endTime,
                        String purpose, String status) {
        this.requesterName = requesterName;
        this.equipmentName = equipmentName;
        this.reservationDate = reservationDate;
        this.startTime = startTime;
        this.returnDate = returnDate;
        this.endTime = endTime;
        this.purpose = purpose;
        this.status = status;
    }

    public String getReservationId() { return reservationId; }
    public void setReservationId(String reservationId) { this.reservationId = reservationId; }

    public String getRequesterId() { return requesterId; }
    public void setRequesterId(String requesterId) { this.requesterId = requesterId; }

    public String getRequesterName() { return requesterName; }
    public void setRequesterName(String requesterName) { this.requesterName = requesterName; }

    public String getRequesterRole() { return requesterRole; }
    public void setRequesterRole(String requesterRole) { this.requesterRole = requesterRole; }

    public String getEquipmentId() { return equipmentId; }
    public void setEquipmentId(String equipmentId) { this.equipmentId = equipmentId; }

    public String getEquipmentName() { return equipmentName; }
    public void setEquipmentName(String equipmentName) { this.equipmentName = equipmentName; }

    public String getReservationDate() { return reservationDate; }
    public void setReservationDate(String reservationDate) { this.reservationDate = reservationDate; }

    public String getStartTime() { return startTime; }
    public void setStartTime(String startTime) { this.startTime = startTime; }

    public String getReturnDate() { return returnDate; }
    public void setReturnDate(String returnDate) { this.returnDate = returnDate; }

    public String getEndTime() { return endTime; }
    public void setEndTime(String endTime) { this.endTime = endTime; }

    public String getPurpose() { return purpose; }
    public void setPurpose(String purpose) { this.purpose = purpose; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public int getPriorityRank() { return priorityRank; }
    public void setPriorityRank(int priorityRank) { this.priorityRank = priorityRank; }

    public String getUrgencyLabel() { return urgencyLabel; }
    public void setUrgencyLabel(String urgencyLabel) { this.urgencyLabel = urgencyLabel; }

    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(LocalDateTime submittedAt) { this.submittedAt = submittedAt; }

    public long getSubmissionOrder() { return submissionOrder; }
    public void setSubmissionOrder(long submissionOrder) { this.submissionOrder = submissionOrder; }

    public ReservationReceipt getReceipt() { return receipt; }
    public void setReceipt(ReservationReceipt receipt) { this.receipt = receipt; }

    public String getPurposeCategory() { return purposeCategory; }
    public void setPurposeCategory(String purposeCategory) { this.purposeCategory = purposeCategory; }

    public String getComments() { return comments; }
    public void setComments(String comments) { this.comments = comments == null ? "" : comments; }

    public String getDecidedById() { return decidedById; }
    public void setDecidedById(String decidedById) { this.decidedById = decidedById; }

    public String getDecidedByName() { return decidedByName; }
    public void setDecidedByName(String decidedByName) { this.decidedByName = decidedByName; }

    public LocalDateTime getDecidedAt() { return decidedAt; }
    public void setDecidedAt(LocalDateTime decidedAt) { this.decidedAt = decidedAt; }

    // Text shown in the Admin requests table, e.g. "P1 - Critical". Built
    // from the rank so older records stored with a different label text
    // still display correctly.
    public String getPriorityLabel() {
        return equiply.service.UrgencyLevel.fromRank(priorityRank).getDisplayName();
    }

    // Parsed pick-up / drop-off moments (null if the stored text is invalid).
    public LocalDateTime getStartDateTime() {
        return DateTimeUtil.toDateTime(reservationDate, startTime);
    }

    public LocalDateTime getEndDateTime() {
        return DateTimeUtil.toDateTime(returnDate, endTime);
    }

    // A reservation "holds" its equipment for conflict-checking purposes
    // while it is Pending, Approved, or Checked Out.
    public boolean isActive() {
        return "Pending".equals(status) || "Approved".equals(status) || "Checked Out".equals(status);
    }

    @Override
    public String toString() {
        return reservationId + ": " + equipmentName + " for " + requesterName + " [" + status + "]";
    }
}
