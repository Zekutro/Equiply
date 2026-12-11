package equiply.service;

import equiply.data.DataStore;
import equiply.model.BorrowingRecord;
import equiply.model.Equipment;
import equiply.model.EquipmentUnit;
import equiply.model.Reservation;

import java.time.LocalDateTime;
import java.util.HashMap;

/**
 * Equipment availability assessment.
 *
 * For every equipment record:
 *   total     = Equipment.quantity (units owned)
 *   borrowed  = open loans (BorrowingRecord status "Borrowed") for it
 *   reserved  = Approved reservations for it that have not ended yet
 *               and have not been checked out (units promised to someone)
 *   available = total - borrowed - reserved   (never below 0)
 *
 * Equipment that is flagged Unavailable or Under Maintenance has 0
 * available units no matter what.
 *
 * Derived availability status (shown in the GUI):
 *   Under Maintenance - the equipment's condition is "Under Maintenance"
 *   Unavailable       - an administrator switched the equipment off
 *   Ready             - at least one unit free
 *   Borrowed          - nothing free and at least one unit is out on loan
 *   Reserved          - nothing free and the rest are promised to reservations
 */
public class AvailabilityService {

    private final DataStore dataStore;

    public AvailabilityService() {
        this.dataStore = DataStore.getInstance();
    }

    public void refreshAll() {
        refreshAll(LocalDateTime.now());
    }

    // HashMap usage: instead of re-scanning every loan and reservation
    // once PER equipment (O(E * (B + R))), we scan the loans once and the
    // reservations once, tallying counts in HashMaps keyed by equipmentId.
    // Each equipment then gets its counts with an O(1) lookup.
    //   Time:  O(E + B + R)   E = equipment, B = loans, R = reservations
    //   Space: O(E)           two small HashMaps
    public void refreshAll(LocalDateTime now) {
        HashMap<String, Integer> borrowedById = new HashMap<>();
        for (BorrowingRecord b : dataStore.getBorrowingHistoryRaw()) {
            if ("Borrowed".equals(b.getStatus()) && b.getEquipmentId() != null) {
                borrowedById.merge(b.getEquipmentId(), 1, Integer::sum);
            }
        }

        HashMap<String, Integer> reservedById = new HashMap<>();
        for (Reservation r : dataStore.getReservationsRaw()) {
            if ("Approved".equals(r.getStatus()) && r.getEquipmentId() != null) {
                LocalDateTime end = r.getEndDateTime();
                if (end == null || end.isAfter(now)) {
                    reservedById.merge(r.getEquipmentId(), 1, Integer::sum);
                }
            }
        }

        for (Equipment e : dataStore.getEquipmentRaw()) {
            int borrowed = borrowedById.getOrDefault(e.getEquipmentId(), 0);
            int reserved = reservedById.getOrDefault(e.getEquipmentId(), 0);

            // Count individual physical units currently under maintenance or unavailable
            int unitOutOfService = 0;
            for (EquipmentUnit u : dataStore.getUnitsForEquipment(e.getEquipmentId())) {
                if (EquipmentUnit.STATUS_MAINTENANCE.equals(u.getStatus())
                        || EquipmentUnit.STATUS_UNAVAILABLE.equals(u.getStatus())
                        || "Under Maintenance".equals(u.getCondition())) {
                    unitOutOfService++;
                }
            }
            int usableCapacity = Math.max(0, e.getQuantity() - unitOutOfService);
            boolean catalogOutOfService = "Unavailable".equals(e.getStatus())
                    || "Under Maintenance".equals(e.getCondition());
            int available = catalogOutOfService ? 0 : Math.max(0, usableCapacity - borrowed - reserved);

            e.setBorrowedCount(borrowed);
            e.setReservedCount(reserved);
            e.setAvailableCount(available);
            boolean allUnitsUnderMaint = e.getQuantity() > 0 && unitOutOfService >= e.getQuantity();
            e.setAvailabilityStatus(allUnitsUnderMaint
                    ? Equipment.STATUS_MAINTENANCE : statusFor(e, available, borrowed));
        }
    }

    private String statusFor(Equipment e, int available, int borrowed) {
        if ("Under Maintenance".equals(e.getCondition())) {
            return Equipment.STATUS_MAINTENANCE;
        }
        if ("Unavailable".equals(e.getStatus())) {
            return Equipment.STATUS_UNAVAILABLE;
        }
        if (available > 0) {
            return Equipment.STATUS_READY;
        }
        return borrowed > 0 ? Equipment.STATUS_BORROWED : Equipment.STATUS_RESERVED;
    }
}
