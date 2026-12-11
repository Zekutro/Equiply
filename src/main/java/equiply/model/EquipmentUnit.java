package equiply.model;

/**
 * Represents one individual physical unit (asset) belonging to a parent
 * Equipment catalog/type record.
 *
 * Two-level ID structure:
 *   - Catalog / Equipment Type ID : EQ004 (e.g. "Laptop - Dell Latitude 3420")
 *   - Unit Asset ID               : EQ004-01, EQ004-02, ..., EQ004-10
 *
 * Each physical unit has its own unique assetId, QR payload ("EQUIPLY:EQ004-01"),
 * physical condition, and live unit status ("Ready", "Borrowed", "Under Maintenance",
 * or "Unavailable").
 */
public class EquipmentUnit {

    public static final String STATUS_READY = "Ready";
    public static final String STATUS_BORROWED = "Borrowed";
    public static final String STATUS_MAINTENANCE = "Under Maintenance";
    public static final String STATUS_UNAVAILABLE = "Unavailable";

    private String assetId;       // e.g. "EQ004-01" (unique per physical unit)
    private String equipmentId;   // FK to Equipment.equipmentId, e.g. "EQ004"
    private int unitNumber;       // 1, 2, ..., N within the equipment type
    private String condition;     // Good, Fair, Poor, Under Maintenance
    private String status;        // Ready, Borrowed, Under Maintenance, Unavailable
    private String qrCode;        // "EQUIPLY:EQ004-01"

    public EquipmentUnit(String assetId, String equipmentId, int unitNumber,
                         String condition, String status, String qrCode) {
        this.assetId = assetId;
        this.equipmentId = equipmentId;
        this.unitNumber = unitNumber;
        this.condition = condition == null || condition.trim().isEmpty() ? "Good" : condition;
        this.status = status == null || status.trim().isEmpty() ? STATUS_READY : status;
        this.qrCode = qrCode;
    }

    public static String formatAssetId(String equipmentId, int unitNumber) {
        return equipmentId + "-" + String.format("%02d", unitNumber);
    }

    public String getAssetId() { return assetId; }
    public void setAssetId(String assetId) { this.assetId = assetId; }

    public String getEquipmentId() { return equipmentId; }
    public void setEquipmentId(String equipmentId) { this.equipmentId = equipmentId; }

    public int getUnitNumber() { return unitNumber; }
    public void setUnitNumber(int unitNumber) { this.unitNumber = unitNumber; }

    public String getCondition() { return condition; }
    public void setCondition(String condition) { this.condition = condition; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getQrCode() { return qrCode; }
    public void setQrCode(String qrCode) { this.qrCode = qrCode; }

    public boolean isReady() {
        return STATUS_READY.equals(status) && !"Under Maintenance".equals(condition);
    }

    @Override
    public String toString() {
        return assetId + " (" + status + " - " + condition + ")";
    }
}
