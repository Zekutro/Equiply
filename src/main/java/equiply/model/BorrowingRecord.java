package equiply.model;

import equiply.util.DateTimeUtil;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Represents a checkout/loan of equipment: who borrowed it, when it was
 * borrowed, when it is expected back, and its current loan status.
 */
public class BorrowingRecord {

    private String borrowingId;
    // Links back to Equipment.equipmentId so returns and availability
    // counts use the exact equipment record rather than matching names.
    private String equipmentId;
    private String assetId;         // specific physical unit asset ID, e.g. "EQ004-01"
    private String equipmentName;
    private String borrowerId;      // User.userId of the borrower (used for notifications)
    private String borrowerName;
    private String reservationId;   // set when the loan came from an approved reservation; null for walk-in loans
    private String dateBorrowed;
    private String expectedReturn;  // ISO date text, e.g. "2026-10-25"
    private String dateReturned;    // ISO date text, or null while still out
    private String status;          // stored as "Borrowed" or "Returned" - see getDisplayStatus()

    // ---- Phase 2: exact times and who processed the transaction ----
    private String expectedReturnTime = "11:59 PM"; // time of day the item is due back (reservation end time)
    private LocalDateTime checkedOutAt;   // exact checkout moment
    private String checkedOutById;        // administrator who approved the checkout
    private String checkedOutByName;
    private LocalDateTime returnedAt;     // exact return moment (null while out)
    private String returnedById;          // administrator who approved the return
    private String returnedByName;
    private String returnCondition;       // condition recorded at return: Good, Fair or Needs Maintenance

    public BorrowingRecord(String equipmentName, String borrowerName, String dateBorrowed,
                            String expectedReturn, String status) {
        this.equipmentName = equipmentName;
        this.borrowerName = borrowerName;
        this.dateBorrowed = dateBorrowed;
        this.expectedReturn = expectedReturn;
        this.status = status;
    }

    public String getBorrowingId() { return borrowingId; }
    public void setBorrowingId(String borrowingId) { this.borrowingId = borrowingId; }

    public String getEquipmentId() { return equipmentId; }
    public void setEquipmentId(String equipmentId) { this.equipmentId = equipmentId; }

    public String getAssetId() { return assetId; }
    public void setAssetId(String assetId) { this.assetId = assetId; }

    public String getEquipmentName() { return equipmentName; }
    public void setEquipmentName(String equipmentName) { this.equipmentName = equipmentName; }

    public String getBorrowerId() { return borrowerId; }
    public void setBorrowerId(String borrowerId) { this.borrowerId = borrowerId; }

    public String getBorrowerName() { return borrowerName; }
    public void setBorrowerName(String borrowerName) { this.borrowerName = borrowerName; }

    public String getReservationId() { return reservationId; }
    public void setReservationId(String reservationId) { this.reservationId = reservationId; }

    public String getDateBorrowed() { return dateBorrowed; }
    public void setDateBorrowed(String dateBorrowed) { this.dateBorrowed = dateBorrowed; }

    public String getExpectedReturn() { return expectedReturn; }
    public void setExpectedReturn(String expectedReturn) { this.expectedReturn = expectedReturn; }

    public String getDateReturned() { return dateReturned; }
    public void setDateReturned(String dateReturned) { this.dateReturned = dateReturned; }

    // The "raw" stored status: only ever "Borrowed" or "Returned".
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getExpectedReturnTime() { return expectedReturnTime; }
    public void setExpectedReturnTime(String t) {
        this.expectedReturnTime = (t == null || t.trim().isEmpty()) ? "11:59 PM" : DateTimeUtil.normalizeTime(t);
    }

    public LocalDateTime getCheckedOutAt() { return checkedOutAt; }
    public void setCheckedOutAt(LocalDateTime v) { this.checkedOutAt = v; }

    public String getCheckedOutById() { return checkedOutById; }
    public void setCheckedOutById(String v) { this.checkedOutById = v; }

    public String getCheckedOutByName() { return checkedOutByName; }
    public void setCheckedOutByName(String v) { this.checkedOutByName = v; }

    public LocalDateTime getReturnedAt() { return returnedAt; }
    public void setReturnedAt(LocalDateTime v) { this.returnedAt = v; }

    public String getReturnedById() { return returnedById; }
    public void setReturnedById(String v) { this.returnedById = v; }

    public String getReturnedByName() { return returnedByName; }
    public void setReturnedByName(String v) { this.returnedByName = v; }

    public String getReturnCondition() { return returnCondition; }
    public void setReturnCondition(String v) { this.returnCondition = v; }

    // The exact moment this item is due back: expected return DATE + expected return TIME
    // (null if the stored text is unreadable).
    public LocalDateTime getExpectedReturnDateTime() {
        try {
            LocalTime time = DateTimeUtil.parseTime(expectedReturnTime);
            if (time == null) {
                time = LocalTime.of(23, 59);
            }
            return LocalDateTime.of(LocalDate.parse(expectedReturn), time);
        } catch (Exception ex) {
            return null;
        }
    }

    // Overdue Detection by date AND time: still "Borrowed" and the given
    // moment is after the expected return date/time. O(1).
    public boolean isOverdueAt(LocalDateTime now) {
        if (!"Borrowed".equals(status)) {
            return false;
        }
        LocalDateTime due = getExpectedReturnDateTime();
        return due != null && now.isAfter(due);
    }

    // Overdue Detection (date only):
    //   A record is overdue when it is still "Borrowed" (not returned)
    //   AND the given day is after its expected return date. Computed on
    //   demand instead of stored, so it can never fall out of sync with
    //   the calendar. Time complexity: O(1) - one date comparison.
    public boolean isOverdueOn(LocalDate today) {
        if (!"Borrowed".equals(status)) {
            return false;
        }
        try {
            return today.isAfter(LocalDate.parse(expectedReturn));
        } catch (Exception ex) {
            return false; // unreadable date text: don't crash the table
        }
    }

    // "Upcoming return": still borrowed and due today or tomorrow (but not yet overdue).
    public boolean isDueSoonOn(LocalDate today) {
        if (!"Borrowed".equals(status)) {
            return false;
        }
        try {
            LocalDate due = LocalDate.parse(expectedReturn);
            return !today.isAfter(due) && !due.isAfter(today.plusDays(1));
        } catch (Exception ex) {
            return false;
        }
    }

    // Status shown in the GUI: "Overdue" once a borrowed item is late,
    // otherwise the plain stored status.
    public String getDisplayStatus() {
        return isOverdueAt(LocalDateTime.now()) ? "Overdue" : status;
    }

    @Override
    public String toString() {
        return borrowingId + ": " + equipmentName + " -> " + borrowerName + " [" + getDisplayStatus() + "]";
    }
}
