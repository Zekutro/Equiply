package equiply.model;

/**
 * Represents a single type of campus equipment tracked by Equiply
 * (e.g. a projector, a laptop, or a sound system).
 *
 * "quantity" is the TOTAL number of units the campus owns. How many of
 * those units are currently available, reserved, or borrowed is NOT
 * stored here as editable data - AvailabilityService calculates it from
 * the real reservation and borrowing records and writes the results into
 * the "computed" fields below. This keeps the numbers from ever drifting
 * out of sync with the records they are derived from.
 */
public class Equipment {

    private String equipmentId;
    private String name;
    private String category;
    private int quantity;           // total units owned
    private String location;
    private String condition;       // Good, Fair, Poor, Under Maintenance
    private String status;          // admin-set flag: "Available" or "Unavailable"
    private String description = ""; // short free-text description (model, specs, accessories)
    private String qrCode;          // unique QR identifier, e.g. "EQUIPLY:EQ001" (see QrService)

    // ---- Computed by AvailabilityService.refreshAll() - not edited directly ----
    private int availableCount;     // units free to reserve/borrow right now
    private int reservedCount;      // units promised to approved, not-yet-picked-up reservations
    private int borrowedCount;      // units currently checked out
    // Ready, Reserved, Borrowed, Under Maintenance (or Unavailable when an admin switched it off)
    private String availabilityStatus = STATUS_READY;

    public static final String STATUS_READY = "Ready";
    public static final String STATUS_RESERVED = "Reserved";
    public static final String STATUS_BORROWED = "Borrowed";
    public static final String STATUS_MAINTENANCE = "Under Maintenance";
    public static final String STATUS_UNAVAILABLE = "Unavailable";

    public Equipment(String equipmentId, String name, String category, int quantity,
                      String location, String condition, String status) {
        this.equipmentId = equipmentId;
        this.name = name;
        this.category = category;
        this.quantity = quantity;
        this.location = location;
        this.condition = condition;
        this.status = status;
        this.availableCount = quantity; // sensible default until the first refresh
    }

    public Equipment(String equipmentId, String name, String category, int quantity,
                      String location, String condition, String status, String description) {
        this(equipmentId, name, category, quantity, location, condition, status);
        setDescription(description);
    }

    public String getEquipmentId() { return equipmentId; }
    public void setEquipmentId(String equipmentId) { this.equipmentId = equipmentId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public String getCondition() { return condition; }
    public void setCondition(String condition) { this.condition = condition; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description == null ? "" : description; }

    public String getQrCode() { return qrCode; }
    public void setQrCode(String qrCode) { this.qrCode = qrCode; }

    public int getAvailableCount() { return availableCount; }
    public void setAvailableCount(int availableCount) { this.availableCount = availableCount; }

    public int getReservedCount() { return reservedCount; }
    public void setReservedCount(int reservedCount) { this.reservedCount = reservedCount; }

    public int getBorrowedCount() { return borrowedCount; }
    public void setBorrowedCount(int borrowedCount) { this.borrowedCount = borrowedCount; }

    public String getAvailabilityStatus() { return availabilityStatus; }
    public void setAvailabilityStatus(String availabilityStatus) { this.availabilityStatus = availabilityStatus; }

    // Equipment an administrator flagged Unavailable, or that is under
    // maintenance, can be neither reserved nor borrowed.
    public boolean isOutOfService() {
        return "Unavailable".equals(status)
                || "Under Maintenance".equals(condition)
                || STATUS_MAINTENANCE.equals(availabilityStatus);
    }

    // Eligible for a NEW reservation: not switched off, not under maintenance
    // and it owns at least one unit. (Equipment that is currently Reserved or
    // Borrowed may still be reserved for a LATER time - the system has no
    // overlap checking by design.)
    public boolean isReservable() {
        return !isOutOfService() && quantity > 0;
    }

    // "2 ready / 0 reserved / 1 borrowed" - shows the unit breakdown that a single
    // status word cannot (valid after a refresh).
    public String getUnitSummary() {
        return availableCount + " ready / " + reservedCount + " reserved / " + borrowedCount + " borrowed";
    }

    // True when at least one unit is free right now (valid after a refresh).
    public boolean isAvailable() {
        return availableCount > 0;
    }

    @Override
    public String toString() {
        return equipmentId + ": " + name + " (" + category + ") total=" + quantity
                + " available=" + availableCount + " reserved=" + reservedCount
                + " borrowed=" + borrowedCount + " [" + availabilityStatus + "]";
    }
}
