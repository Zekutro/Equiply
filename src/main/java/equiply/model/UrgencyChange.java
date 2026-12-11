package equiply.model;

import java.time.LocalDateTime;

/**
 * One recorded correction of a reservation's urgency level by an
 * administrator (the audit trail required by Phase 2, Part 2).
 */
public class UrgencyChange {

    private final String reservationId;
    private final int oldRank;
    private final int newRank;
    private final String changedById;
    private final String changedByName;
    private final String reason;
    private final LocalDateTime changedAt;

    public UrgencyChange(String reservationId, int oldRank, int newRank, String changedById,
                          String changedByName, String reason, LocalDateTime changedAt) {
        this.reservationId = reservationId;
        this.oldRank = oldRank;
        this.newRank = newRank;
        this.changedById = changedById;
        this.changedByName = changedByName;
        this.reason = reason;
        this.changedAt = changedAt;
    }

    public String getReservationId() { return reservationId; }
    public int getOldRank() { return oldRank; }
    public int getNewRank() { return newRank; }
    public String getChangedById() { return changedById; }
    public String getChangedByName() { return changedByName; }
    public String getReason() { return reason; }
    public LocalDateTime getChangedAt() { return changedAt; }

    @Override
    public String toString() {
        return reservationId + ": P" + oldRank + " -> P" + newRank + " by " + changedByName + " (" + reason + ")";
    }
}
