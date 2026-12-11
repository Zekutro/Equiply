package equiply.test;

import equiply.data.SampleCatalog;
import equiply.model.Equipment;
import equiply.service.EquipmentService;
import equiply.service.PurposeCategory;
import equiply.util.ValidationResult;

import java.util.ArrayList;
import java.util.HashSet;

import static equiply.test.TestFixture.*;
import static equiply.test.TestSupport.check;
import static equiply.test.TestSupport.section;

/** Phase 2, Part 1: inventory, sample catalog, display-all, search, filters, statuses. */
public class Phase2EquipmentTest {

    public static void run() {
        catalog();
        displayAllSearchAndFilters();
        statuses();
        crud();
    }

    private static void catalog() {
        section("Phase 2 - sample equipment catalog");
        fresh(true);
        ArrayList<Equipment> all = ds.getEquipmentList();
        check("the full catalog registers 24 equipment items", all.size() == 24);
        HashSet<String> ids = new HashSet<>();
        HashSet<String> names = new HashSet<>();
        HashSet<String> qrs = new HashSet<>();
        HashSet<String> categories = new HashSet<>();
        boolean complete = true;
        for (Equipment e : all) {
            ids.add(e.getEquipmentId());
            names.add(e.getName());
            qrs.add(e.getQrCode());
            categories.add(e.getCategory());
            complete &= e.getQuantity() > 0 && !e.getDescription().isEmpty() && !e.getLocation().isEmpty()
                    && e.getQrCode() != null && e.getQrCode().equals("EQUIPLY:" + e.getEquipmentId());
        }
        check("no duplicate IDs", ids.size() == 24);
        check("no duplicate names", names.size() == 24);
        check("every item has a unique QR identifier", qrs.size() == 24);
        check("every item has a quantity, location, description and QR identifier", complete);
        check("all 8 required categories are present", categories.size() == 8
                && categories.containsAll(java.util.Arrays.asList(SampleCatalog.CATEGORIES)));
        check("every category has at least 2 items", allCategoriesHaveTwo(all));
        check("the HashMap index finds every catalog item by ID", allFoundById(all));
        check("the next new equipment ID continues after the catalog (EQ025)", nextId().equals("EQ025"));

        fresh(false);
        check("the test seed stays minimal (3 items)", ds.getEquipmentList().size() == 3);
    }

    private static boolean allCategoriesHaveTwo(ArrayList<Equipment> all) {
        for (String c : SampleCatalog.CATEGORIES) {
            int n = 0;
            for (Equipment e : all) {
                if (e.getCategory().equals(c)) n++;
            }
            if (n < 2) return false;
        }
        return true;
    }

    private static boolean allFoundById(ArrayList<Equipment> all) {
        for (Equipment e : all) {
            if (ds.findEquipmentById(e.getEquipmentId()) != e) return false;
        }
        return true;
    }

    private static String nextId() {
        Equipment e = new Equipment(null, "Probe", "Laboratory Equipment", 1, "Lab", "Good", "Available");
        equipment.addEquipment(e);
        String id = e.getEquipmentId();
        equipment.deleteEquipment(e);
        return id;
    }

    private static void displayAllSearchAndFilters() {
        section("Phase 2 - Browse/Search shows everything; search and filters");
        fresh(true);
        check("empty search + All/All filters lists ALL 24 items (what the screen shows when opened)",
                equipment.filterEquipment("", "All", "All").size() == 24);
        check("null filters list all 24 too", equipment.filterEquipment(null, null, null).size() == 24);
        check("search by exact ID EQ007 returns the Canon camera",
                equipment.searchEquipment("EQ007").size() == 1 && equipment.searchEquipment("eq007").get(0).getName().contains("Canon"));
        check("search by name 'tripod' finds the tripod", equipment.searchEquipment("tripod").size() >= 1);
        check("search by keyword 'wireless' matches names/descriptions", equipment.searchEquipment("wireless").size() >= 3);
        check("search by category keyword 'laboratory' finds the lab equipment", equipment.searchEquipment("laboratory").size() >= 2);
        check("category filter 'Cameras & Photography' returns exactly its items",
                equipment.filterEquipment("", SampleCatalog.CAMERAS, "All").size() == 3);
        check("category + keyword filter narrows further",
                equipment.filterEquipment("sony", SampleCatalog.CAMERAS, "All").size() == 1);
        check("an unknown keyword returns nothing", equipment.filterEquipment("zzzz", "All", "All").isEmpty());
        check("the category list has 8 entries", equipment.getCategories().size() == 8);

        check("status filter Ready lists all 24 at the start", equipment.filterEquipment("", "All", "Ready").size() == 24);
        check("status filter Borrowed lists none at the start", equipment.filterEquipment("", "All", "Borrowed").isEmpty());
    }

    private static void statuses() {
        section("Phase 2 - Ready / Reserved / Borrowed / Under Maintenance are distinguished");
        fresh(true);
        Equipment pc = ds.findEquipmentById("EQ002");           // 1 unit
        check("initially Ready", equipment.getById("EQ002").getAvailabilityStatus().equals("Ready"));

        var res = approved(student, pc.getName(), 3, "9:00 AM", "10:00 AM");
        check("a single-unit item with an approved reservation is Reserved",
                equipment.getById("EQ002").getAvailabilityStatus().equals("Reserved"));
        check("status filter Reserved finds it", equipment.filterEquipment("", "All", "Reserved").size() == 1);

        borrowing.checkoutReservation(res, admin);
        check("after checkout it is Borrowed", equipment.getById("EQ002").getAvailabilityStatus().equals("Borrowed"));
        check("status filter Borrowed finds it", equipment.filterEquipment("", "All", "Borrowed").size() == 1);

        Equipment lens = ds.findEquipmentById("EQ007");
        maintenance.reportDamage(student, "EQ007", "Cracked lens", "Dropped");
        check("damaged equipment is Under Maintenance (not Ready)",
                equipment.getById("EQ007").getAvailabilityStatus().equals("Under Maintenance") && lens.getAvailableCount() == 0);
        check("status filter Under Maintenance finds it", equipment.filterEquipment("", "All", "Under Maintenance").size() == 1);

        ArrayList<Equipment> reservable = equipment.getReservableEquipment();
        boolean maintenanceListed = false;
        for (Equipment e : reservable) {
            maintenanceListed |= e.getEquipmentId().equals("EQ007");
        }
        check("equipment under maintenance is NOT offered for reservation", !maintenanceListed && reservable.size() == 23);
        ValidationResult v = reservations.validateRequest("Canon", day(2), "9:00 AM", day(2), "10:00 AM",
                PurposeCategory.ACADEMIC_PROJECT, "", java.time.LocalDateTime.now());
        check("...and a reservation for it is refused", !v.isValid());
        ValidationResult v2 = reservations.validateRequest(lens.getName(), day(2), "9:00 AM", day(2), "10:00 AM",
                PurposeCategory.ACADEMIC_PROJECT, "", java.time.LocalDateTime.now());
        check("...with an out-of-service message", !v2.isValid() && v2.getMessage().contains("unavailable"));
        check("Reserved/Borrowed equipment is still reservable for a later time (no overlap checking by design)",
                pc.isReservable());
    }

    private static void crud() {
        section("Phase 2 - register / edit / retrieve / delete with description and QR");
        fresh(false);
        Equipment e = new Equipment(null, "Webcam - Logitech C920", "Cameras & Photography", 5, "Media Room",
                "Good", "Available", "1080p USB webcam");
        equipment.addEquipment(e);
        check("a new item gets the next ID", e.getEquipmentId().equals("EQ004"));
        check("a new item gets its unique QR identifier", "EQUIPLY:EQ004".equals(e.getQrCode()));
        check("it is retrievable by ID through the HashMap", ds.findEquipmentById("EQ004") == e);
        check("it appears in the full list", equipment.filterEquipment("", "All", "All").size() == 4);
        ValidationResult u = equipment.updateEquipment(e, "Webcam - Logitech C922", "Cameras & Photography", 6,
                "Media Room 2", "Fair", "Available", "1080p USB webcam with tripod");
        check("editing succeeds", u.isValid());
        check("edited fields are stored", e.getName().endsWith("C922") && e.getQuantity() == 6
                && e.getLocation().equals("Media Room 2") && e.getDescription().contains("tripod"));
        check("the QR identifier stays the same after editing", "EQUIPLY:EQ004".equals(e.getQrCode()));
        check("an unused item can be deleted", equipment.deleteEquipment(e).isValid());
        check("and is gone from the HashMap", ds.findEquipmentById("EQ004") == null);
    }
}
