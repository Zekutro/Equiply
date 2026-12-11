package equiply.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Dedicated Borrowing Transaction Receipt (distinct from ReservationReceipt).
 *
 * Derived 1:1 from a persisted BorrowingRecord (receiptId = "RCPT-" + borrowingId),
 * guaranteeing:
 *   - Generated only after a successful checkout transaction
 *   - No duplicate receipts for the same borrowing transaction
 *   - Always retrievable after application restarts from the stored record
 */
public class BorrowingReceipt {

    private static final DateTimeFormatter DT_FORMAT =
            DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a");

    private final String receiptId;
    private final String borrowingId;
    private final String reservationId;
    private final String borrowerId;
    private final String borrowerName;
    private final String equipmentId;
    private final String assetId;
    private final String equipmentName;
    private final int quantityBorrowed;
    private final String checkoutDateTimeText;
    private final String expectedReturnText;
    private final String processedByAdmin;
    private final String returnedDateTimeText;
    private final String returnCondition;
    private final String status;

    private BorrowingReceipt(BorrowingRecord b) {
        this.borrowingId = b.getBorrowingId() == null ? "PENDING" : b.getBorrowingId();
        this.receiptId = "RCPT-" + this.borrowingId;
        this.reservationId = b.getReservationId();
        this.borrowerId = b.getBorrowerId() == null ? "-" : b.getBorrowerId();
        this.borrowerName = b.getBorrowerName() == null ? "-" : b.getBorrowerName();
        this.equipmentId = b.getEquipmentId() == null ? "-" : b.getEquipmentId();
        this.assetId = b.getAssetId() == null ? "-" : b.getAssetId();
        this.equipmentName = b.getEquipmentName() == null ? "-" : b.getEquipmentName();
        this.quantityBorrowed = 1;
        LocalDateTime outAt = b.getCheckedOutAt();
        this.checkoutDateTimeText = outAt != null ? outAt.format(DT_FORMAT)
                : (b.getDateBorrowed() == null ? "-" : b.getDateBorrowed());
        this.expectedReturnText = (b.getExpectedReturn() == null ? "-" : b.getExpectedReturn())
                + " " + (b.getExpectedReturnTime() == null ? "" : b.getExpectedReturnTime());
        this.processedByAdmin = b.getCheckedOutByName() == null || b.getCheckedOutByName().trim().isEmpty()
                ? "Self / Walk-in" : b.getCheckedOutByName();
        this.returnedDateTimeText = b.getReturnedAt() != null
                ? b.getReturnedAt().format(DT_FORMAT)
                : (b.getDateReturned() == null ? null : b.getDateReturned());
        this.returnCondition = b.getReturnCondition();
        this.status = b.getDisplayStatus();
    }

    public static BorrowingReceipt buildFrom(BorrowingRecord record) {
        if (record == null) {
            return null;
        }
        return new BorrowingReceipt(record);
    }

    public String getReceiptId() { return receiptId; }
    public String getBorrowingId() { return borrowingId; }
    public String getReservationId() { return reservationId; }
    public String getBorrowerId() { return borrowerId; }
    public String getBorrowerName() { return borrowerName; }
    public String getEquipmentId() { return equipmentId; }
    public String getAssetId() { return assetId; }
    public String getEquipmentName() { return equipmentName; }
    public int getQuantityBorrowed() { return quantityBorrowed; }
    public String getCheckoutDateTimeText() { return checkoutDateTimeText; }
    public String getExpectedReturnText() { return expectedReturnText; }
    public String getProcessedByAdmin() { return processedByAdmin; }
    public String getReturnedDateTimeText() { return returnedDateTimeText; }
    public String getReturnCondition() { return returnCondition; }
    public String getStatus() { return status; }

    public String toFormattedText() {
        StringBuilder sb = new StringBuilder();
        sb.append("============================================\n");
        sb.append("      EQUIPLY BORROWING TRANSACTION RECEIPT\n");
        sb.append("============================================\n");
        sb.append("Receipt ID        : ").append(receiptId).append('\n');
        sb.append("Transaction ID    : ").append(borrowingId).append('\n');
        sb.append("Reservation Ref   : ").append(reservationId == null ? "Walk-in Loan" : reservationId).append('\n');
        sb.append("--------------------------------------------\n");
        sb.append("Borrower          : ").append(borrowerName).append(" (").append(borrowerId).append(")\n");
        sb.append("Equipment         : ").append(equipmentName).append('\n');
        sb.append("Catalog ID        : ").append(equipmentId).append('\n');
        sb.append("Unit Asset ID     : ").append(assetId).append('\n');
        sb.append("Quantity Borrowed : ").append(quantityBorrowed).append(" unit\n");
        sb.append("--------------------------------------------\n");
        sb.append("Checked Out       : ").append(checkoutDateTimeText).append('\n');
        sb.append("Expected Return   : ").append(expectedReturnText).append('\n');
        sb.append("Processed By      : ").append(processedByAdmin).append('\n');
        sb.append("Transaction Status: ").append(status).append('\n');
        if (returnedDateTimeText != null) {
            sb.append("Returned On       : ").append(returnedDateTimeText).append('\n');
            sb.append("Return Condition  : ").append(returnCondition == null ? "-" : returnCondition).append('\n');
        }
        sb.append("============================================");
        return sb.toString();
    }
}
