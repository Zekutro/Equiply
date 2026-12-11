package equiply.service;

import equiply.data.DataStore;
import equiply.model.Equipment;
import equiply.model.EquipmentUnit;
import equiply.qr.QrImage;
import equiply.util.ValidationResult;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * Equipment QR codes. The text inside every QR code is
 * "EQUIPLY:" + the equipment ID (e.g. "EQUIPLY:EQ007"), which is also the
 * unique identifier stored in equipment.qr_code in MySQL. Scanning (or
 * typing) that text resolves back to the equipment through the
 * equipmentById HashMap.
 */
public class QrService {

    public static final String PREFIX = "EQUIPLY:";

    private final DataStore dataStore;

    public QrService() {
        this.dataStore = DataStore.getInstance();
    }

    // The unique QR text for an equipment ID.
    public static String payloadFor(String equipmentId) {
        return PREFIX + equipmentId;
    }

    // Extracts the equipment ID from scanned/typed text. Accepts the full
    // payload ("EQUIPLY:EQ007") and, for the manual fallback, a bare ID
    // ("eq007"). Returns null for blank text or a different QR format.
    public static String parseEquipmentId(String scanned) {
        if (scanned == null) {
            return null;
        }
        String text = scanned.trim();
        if (text.isEmpty()) {
            return null;
        }
        if (text.regionMatches(true, 0, PREFIX, 0, PREFIX.length())) {
            text = text.substring(PREFIX.length()).trim();
        } else if (text.contains(":") || text.contains("/") || text.contains(" ")) {
            return null; // some other kind of QR code
        }
        return text.isEmpty() ? null : text.toUpperCase();
    }

    // Looks the scanned text up: accepts EITHER a Catalog ID ("EQUIPLY:EQ004" / "EQ004")
    // OR an individual Unit Asset ID ("EQUIPLY:EQ004-01" / "EQ004-01").
    public Equipment findByScan(String scanned) {
        String id = parseEquipmentId(scanned);
        if (id == null) {
            return null;
        }
        Equipment direct = dataStore.findEquipmentById(id);
        if (direct != null) {
            return direct;
        }
        EquipmentUnit unit = dataStore.findUnitByAssetId(id);
        return unit == null ? null : dataStore.findEquipmentById(unit.getEquipmentId());
    }

    // Resolves a scanned/typed QR code to a specific physical unit asset (e.g. "EQ004-01"),
    // or null if the code was a catalog-level ID or unknown.
    public EquipmentUnit findUnitByScan(String scanned) {
        String id = parseEquipmentId(scanned);
        return id == null ? null : dataStore.findUnitByAssetId(id);
    }

    // QR picture for a specific physical unit asset (e.g. "EQUIPLY:EQ004-01").
    public BufferedImage imageFor(EquipmentUnit unit, int pixelsPerModule) {
        String payload = (unit.getQrCode() == null || unit.getQrCode().isEmpty())
                ? payloadFor(unit.getAssetId()) : unit.getQrCode();
        return QrImage.render(payload, pixelsPerModule);
    }

    public ValidationResult savePng(EquipmentUnit unit, File file) {
        if (unit == null) {
            return ValidationResult.error("Please select a unit asset first.");
        }
        String payload = (unit.getQrCode() == null || unit.getQrCode().isEmpty())
                ? payloadFor(unit.getAssetId()) : unit.getQrCode();
        try {
            QrImage.writePng(payload, 10, file);
            return ValidationResult.ok("Saved " + file.getName());
        } catch (IOException ex) {
            return ValidationResult.error("Could not save the QR image: " + ex.getMessage());
        }
    }

    // Makes sure the equipment has a QR identifier saved (admin "Generate").
    public ValidationResult generate(Equipment equipment) {
        if (equipment == null) {
            return ValidationResult.error("Please select an equipment item first.");
        }
        if (equipment.getQrCode() == null || equipment.getQrCode().isEmpty()) {
            equipment.setQrCode(payloadFor(equipment.getEquipmentId()));
            dataStore.persistEquipmentUpdate(equipment);
        }
        return ValidationResult.ok("QR code ready: " + equipment.getQrCode());
    }

    // The QR picture for an equipment item (generating its identifier if needed).
    public BufferedImage imageFor(Equipment equipment, int pixelsPerModule) {
        generate(equipment);
        return QrImage.render(equipment.getQrCode(), pixelsPerModule);
    }

    // Saves the QR picture as a PNG file (for printing / labels).
    public ValidationResult savePng(Equipment equipment, File file) {
        if (equipment == null) {
            return ValidationResult.error("Please select an equipment item first.");
        }
        generate(equipment);
        try {
            QrImage.writePng(equipment.getQrCode(), 10, file);
            return ValidationResult.ok("Saved " + file.getName());
        } catch (IOException ex) {
            return ValidationResult.error("Could not save the QR image: " + ex.getMessage());
        }
    }
}
