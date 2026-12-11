package equiply.service;

import equiply.data.DataStore;
import equiply.model.BorrowingRecord;
import equiply.model.Equipment;
import equiply.model.EquipmentUnit;
import equiply.model.Reservation;
import equiply.structures.DynamicArray;
import equiply.util.ValidationResult;

import java.util.ArrayList;

/**
 * Application-logic layer for Equipment records: validation, CRUD,
 * availability, searching, and sorting. Controllers call this class and
 * only handle input/output.
 */
public class EquipmentService {

    private final DataStore dataStore;
    private final AvailabilityService availabilityService;

    public EquipmentService() {
        this.dataStore = DataStore.getInstance();
        this.availabilityService = new AvailabilityService();
    }

    // ---------------------- Availability ----------------------

    // Every equipment screen loads its rows through this method so the
    // available / reserved / borrowed counts are always freshly computed.
    public ArrayList<Equipment> getAllEquipment() {
        availabilityService.refreshAll();
        return dataStore.getEquipmentList();
    }

    /** Returns all individual physical unit assets belonging to an equipment catalog ID. */
    public ArrayList<EquipmentUnit> getUnitsFor(String equipmentId) {
        return dataStore.getUnitsForEquipment(equipmentId);
    }

    /** O(1) HashMap lookup of a single physical unit by its unique Asset ID (e.g. "EQ004-01"). */
    public EquipmentUnit findUnitByAssetId(String assetId) {
        return dataStore.findUnitByAssetId(assetId);
    }

    /** Short readable summary of unit asset IDs, e.g. "EQ004-01 – EQ004-10" or "EQ002-01". */
    public String getAssetRangeLabel(Equipment equipment) {
        if (equipment == null) return "-";
        ArrayList<EquipmentUnit> units = dataStore.getUnitsForEquipment(equipment.getEquipmentId());
        if (units.isEmpty()) return "-";
        if (units.size() == 1) return units.get(0).getAssetId();
        return units.get(0).getAssetId() + " – " + units.get(units.size() - 1).getAssetId();
    }

    // Equipment that is eligible for a NEW reservation (not out of service, owns units).
    public ArrayList<Equipment> getReservableEquipment() {
        availabilityService.refreshAll();
        ArrayList<Equipment> list = new ArrayList<>();
        for (Equipment e : dataStore.getEquipmentRaw()) {
            if (e.isReservable()) {
                list.add(e);
            }
        }
        return list;
    }

    // ---------------------- Filters ----------------------

    public static final String ALL = "All";
    public static final String[] STATUS_FILTERS = {ALL, Equipment.STATUS_READY, Equipment.STATUS_RESERVED,
            Equipment.STATUS_BORROWED, Equipment.STATUS_MAINTENANCE, Equipment.STATUS_UNAVAILABLE};

    // The distinct categories currently in use, alphabetically (for the category filter).
    public ArrayList<String> getCategories() {
        ArrayList<String> categories = new ArrayList<>();
        for (Equipment e : dataStore.getEquipmentRaw()) {
            if (!categories.contains(e.getCategory())) {
                categories.add(e.getCategory());
            }
        }
        categories.sort(String.CASE_INSENSITIVE_ORDER);
        return categories;
    }

    // Keyword search (see searchEquipment) narrowed by category and derived status.
    // Pass null or "All" to skip a filter. An empty keyword lists EVERYTHING, so the
    // Browse/Search screen can show all registered equipment as soon as it opens.
    //   Time: O(n) - one pass over the search results.
    public ArrayList<Equipment> filterEquipment(String keyword, String category, String status) {
        ArrayList<Equipment> results = new ArrayList<>();
        for (Equipment e : searchEquipment(keyword)) {
            boolean categoryOk = category == null || ALL.equals(category) || category.isEmpty()
                    || category.equalsIgnoreCase(e.getCategory());
            boolean statusOk = status == null || ALL.equals(status) || status.isEmpty()
                    || status.equalsIgnoreCase(e.getAvailabilityStatus());
            if (categoryOk && statusOk) {
                results.add(e);
            }
        }
        return results;
    }

    // ---------------------- Validation ----------------------

    public ValidationResult validate(String name, String category, String quantityText,
                                      String location, String condition, String status) {
        if (name == null || name.trim().isEmpty()) {
            return ValidationResult.error("Equipment name is required.");
        }
        if (category == null || category.trim().isEmpty()) {
            return ValidationResult.error("Category is required.");
        }
        if (quantityText == null || quantityText.trim().isEmpty()) {
            return ValidationResult.error("Quantity is required.");
        }
        int quantity;
        try {
            quantity = Integer.parseInt(quantityText.trim());
        } catch (NumberFormatException ex) {
            return ValidationResult.error("Quantity must be a whole number.");
        }
        if (quantity <= 0) {
            return ValidationResult.error("Quantity must be greater than zero.");
        }
        if (location == null || location.trim().isEmpty()) {
            return ValidationResult.error("Location is required.");
        }
        if (condition == null || condition.trim().isEmpty()) {
            return ValidationResult.error("Condition is required.");
        }
        if (status == null || status.trim().isEmpty()) {
            return ValidationResult.error("Availability status is required.");
        }
        return ValidationResult.ok();
    }

    // ---------------------- CRUD ----------------------

    public void addEquipment(Equipment equipment) {
        dataStore.addEquipment(equipment);
    }

    // Quantity is the TOTAL number of units, so it may not be lowered below
    // the number of units that are currently out on loan.
    public ValidationResult updateEquipment(Equipment existing, String name, String category, int quantity,
                                             String location, String condition, String status) {
        return updateEquipment(existing, name, category, quantity, location, condition, status,
                existing.getDescription());
    }

    public ValidationResult updateEquipment(Equipment existing, String name, String category, int quantity,
                                             String location, String condition, String status, String description) {
        availabilityService.refreshAll();
        if (quantity < existing.getBorrowedCount()) {
            return ValidationResult.error("Quantity cannot be lower than the " + existing.getBorrowedCount()
                    + " unit(s) currently borrowed.");
        }
        existing.setName(name);
        existing.setCategory(category);
        existing.setQuantity(quantity);
        existing.setLocation(location);
        existing.setCondition(condition);
        existing.setStatus(status);
        existing.setDescription(description);
        dataStore.persistEquipmentUpdate(existing); // write-through to MySQL when active
        return ValidationResult.ok();
    }

    // Equipment that appears in ANY reservation, loan or maintenance record cannot be deleted
    // (the database foreign keys forbid it too), so history never points at missing equipment.
    // Only equipment that was never used can be deleted; otherwise mark it Unavailable.
    public ValidationResult deleteEquipment(Equipment equipment) {
        if (equipment == null) {
            return ValidationResult.error("Please select an equipment item first.");
        }
        for (BorrowingRecord b : dataStore.getBorrowingHistoryRaw()) {
            if (equipment.getEquipmentId().equals(b.getEquipmentId())) {
                return ValidationResult.error("Cannot delete: this equipment has borrowing history ("
                        + b.getBorrowingId() + "). Mark it Unavailable instead so the history is kept.");
            }
        }
        for (Reservation r : dataStore.getReservationsRaw()) {
            if (equipment.getEquipmentId().equals(r.getEquipmentId())) {
                return ValidationResult.error("Cannot delete: this equipment has reservation records ("
                        + r.getReservationId() + "). Mark it Unavailable instead so the history is kept.");
            }
        }
        for (equiply.model.MaintenanceRequest m : dataStore.getMaintenanceRaw()) {
            if (equipment.getEquipmentId().equals(m.getEquipmentId())) {
                return ValidationResult.error("Cannot delete: this equipment has maintenance history ("
                        + m.getRequestId() + ").");
            }
        }
        dataStore.removeEquipment(equipment);
        return ValidationResult.ok();
    }

    // ---------------------- Searching / Retrieval ----------------------

    // Direct retrieval by ID: O(1) average, a straight HashMap key lookup
    // (DataStore.equipmentById) rather than scanning any collection.
    // ALL registered equipment is reachable this way regardless of its
    // current availability status - the HashMap is never filtered.
    public Equipment getById(String equipmentId) {
        availabilityService.refreshAll();
        return dataStore.findEquipmentById(equipmentId);
    }

    // Combined keyword search over equipment ID, name, category, and
    // availability status.
    //
    // Retrieval strategy (per the requirement that lookup supports BOTH a
    // direct HashMap key hit and a general search mechanism):
    //   1. FAST PATH: if the keyword is an exact equipment ID, resolve it
    //      with a single O(1) HashMap.get() (DataStore.findEquipmentById)
    //      instead of scanning anything.
    //   2. GENERAL PATH: otherwise, fall back to a Linear Search that
    //      walks every record ONCE (including equipment that is currently
    //      Reserved/Borrowed/Unavailable - status never excludes a record
    //      from being found) and compares the keyword (case-insensitive)
    //      against its ID, name, category, availability status, description and location.
    //      Time: O(n)   Auxiliary space: O(k), k = number of matches
    public ArrayList<Equipment> searchEquipment(String keyword) {
        availabilityService.refreshAll(); // so searching "reserved" or "borrowed" is accurate
        if (keyword == null || keyword.trim().isEmpty()) {
            return dataStore.getEquipmentList();
        }
        String trimmed = keyword.trim();

        // Fast path 1: exact catalog equipment-ID hit via the HashMap index (O(1)).
        Equipment exact = dataStore.findEquipmentById(trimmed.toUpperCase());
        if (exact != null) {
            ArrayList<Equipment> single = new ArrayList<>();
            single.add(exact);
            return single;
        }

        // Fast path 2: exact individual Unit Asset ID hit via unitByAssetId HashMap (O(1)), e.g. "EQ004-03".
        EquipmentUnit matchedUnit = dataStore.findUnitByAssetId(trimmed);
        if (matchedUnit != null) {
            Equipment parent = dataStore.findEquipmentById(matchedUnit.getEquipmentId());
            if (parent != null) {
                ArrayList<Equipment> single = new ArrayList<>();
                single.add(parent);
                return single;
            }
        }

        // General path: linear scan over every registered equipment record.
        ArrayList<Equipment> results = new ArrayList<>();
        String lower = trimmed.toLowerCase();
        for (Equipment e : dataStore.getEquipmentRaw()) {
            if (e.getEquipmentId().toLowerCase().contains(lower)
                    || e.getName().toLowerCase().contains(lower)
                    || e.getCategory().toLowerCase().contains(lower)
                    || e.getAvailabilityStatus().toLowerCase().contains(lower)
                    || e.getDescription().toLowerCase().contains(lower)
                    || e.getLocation().toLowerCase().contains(lower)) {
                results.add(e);
            }
        }
        return results;
    }

    // ---------------------- Sorting ----------------------

    public enum SortField { NAME, CATEGORY, STATUS }

    // Bubble Sort (in place, on the equipment DynamicArray): repeatedly
    // compares neighbours and swaps them when out of order; after each pass
    // the largest remaining element is in its final place. A pass with no
    // swaps means the data is sorted, so we stop early.
    //   Time: O(n^2) worst/average, O(n) best   Space: O(1)
    public ArrayList<Equipment> sortEquipment(SortField field) {
        availabilityService.refreshAll();
        DynamicArray<Equipment> data = dataStore.getEquipmentRaw();
        int n = data.size();

        for (int pass = 0; pass < n - 1; pass++) {
            boolean swapped = false;
            for (int i = 0; i < n - 1 - pass; i++) {
                Equipment a = data.get(i);
                Equipment b = data.get(i + 1);
                if (compare(a, b, field) > 0) {
                    data.set(i, b);
                    data.set(i + 1, a);
                    swapped = true;
                }
            }
            if (!swapped) {
                break;
            }
        }
        return data.toArrayList();
    }

    private int compare(Equipment a, Equipment b, SortField field) {
        switch (field) {
            case CATEGORY:
                return a.getCategory().compareToIgnoreCase(b.getCategory());
            case STATUS:
                return a.getAvailabilityStatus().compareToIgnoreCase(b.getAvailabilityStatus());
            case NAME:
            default:
                return a.getName().compareToIgnoreCase(b.getName());
        }
    }
}
