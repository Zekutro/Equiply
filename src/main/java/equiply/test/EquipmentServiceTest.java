package equiply.test;

import equiply.model.Equipment;
import equiply.model.Reservation;
import equiply.service.EquipmentService;
import equiply.util.ValidationResult;

import java.util.ArrayList;

import static equiply.test.TestFixture.*;
import static equiply.test.TestSupport.check;
import static equiply.test.TestSupport.section;

/** Tests EquipmentService: validation, CRUD, linear search, and Bubble Sort. */
public class EquipmentServiceTest {

    public static void main(String[] args) {
        TestSupport.reset();
        run();
        System.exit(TestSupport.summary() == 0 ? 0 : 1);
    }

    public static void run() {
        section("Equipment validation");
        validation();
        section("Equipment CRUD");
        crud();
        section("Equipment search");
        search();
        section("Equipment sorting");
        sorting();
    }

    private static void validation() {
        fresh();
        check("empty name is rejected", !equipment.validate("", "Audio", "3", "Room A", "Good", "Available").isValid());
        check("empty category is rejected", !equipment.validate("Mic", " ", "3", "Room A", "Good", "Available").isValid());
        check("quantity 0 is rejected", !equipment.validate("Mic", "Audio", "0", "Room A", "Good", "Available").isValid());
        check("negative quantity is rejected", !equipment.validate("Mic", "Audio", "-2", "Room A", "Good", "Available").isValid());
        check("non-numeric quantity is rejected", !equipment.validate("Mic", "Audio", "abc", "Room A", "Good", "Available").isValid());
        check("empty location is rejected", !equipment.validate("Mic", "Audio", "3", "", "Good", "Available").isValid());
        check("missing condition is rejected", !equipment.validate("Mic", "Audio", "3", "Room A", null, "Available").isValid());
        check("missing status is rejected", !equipment.validate("Mic", "Audio", "3", "Room A", "Good", null).isValid());
        check("well-formed input passes", equipment.validate("Mic", "Audio", "3", "Room A", "Good", "Available").isValid());
    }

    private static void crud() {
        fresh();
        int before = equipment.getAllEquipment().size();
        Equipment item = new Equipment(null, "Whiteboard", "Classroom Tools", 5, "Room 101", "Good", "Available");
        equipment.addEquipment(item);
        check("count increases by 1 after add", equipment.getAllEquipment().size() == before + 1);
        check("a new ID was generated", item.getEquipmentId() != null && item.getEquipmentId().startsWith("EQ"));
        check("added item can be found by its ID (HashMap index)", ds.findEquipmentById(item.getEquipmentId()) == item);

        ValidationResult updated = equipment.updateEquipment(item, "Whiteboard XL", "Classroom Tools", 8, "Room 102", "Fair", "Available");
        check("update succeeds", updated.isValid());
        check("name and quantity changed", item.getName().equals("Whiteboard XL") && item.getQuantity() == 8);

        // quantity may not drop below units that are out on loan
        addLoan(item.getEquipmentId(), item.getName(), student, 3, "Borrowed");
        addLoan(item.getEquipmentId(), item.getName(), faculty, 3, "Borrowed");
        check("quantity below the borrowed count is rejected",
                !equipment.updateEquipment(item, "Whiteboard XL", "Classroom Tools", 1, "Room 102", "Fair", "Available").isValid());
        check("quantity equal to the borrowed count is allowed",
                equipment.updateEquipment(item, "Whiteboard XL", "Classroom Tools", 2, "Room 102", "Fair", "Available").isValid());

        check("deleting equipment that is on loan is rejected", !equipment.deleteEquipment(item).isValid());

        Equipment spare = new Equipment(null, "Spare Cable", "Accessories", 4, "Store", "Good", "Available");
        equipment.addEquipment(spare);
        int countBeforeDelete = equipment.getAllEquipment().size();
        check("deleting unused equipment succeeds", equipment.deleteEquipment(spare).isValid());
        check("count decreases by 1 after delete", equipment.getAllEquipment().size() == countBeforeDelete - 1);
        check("deleted item is gone from the ID index", ds.findEquipmentById(spare.getEquipmentId()) == null);

        Reservation r = reserve(student, "Sound System", 10, "9:00 AM", "10:00 AM");
        Equipment sound = ds.findEquipmentByName("Sound System");
        check("deleting equipment with an active reservation is rejected", !equipment.deleteEquipment(sound).isValid());
        reservations.cancelReservation(r);
        check("after cancelling, the equipment still cannot be deleted (its reservation history is kept)", !equipment.deleteEquipment(sound).isValid());
        check("deleting null is rejected", !equipment.deleteEquipment(null).isValid());
    }

    private static void search() {
        fresh();
        check("existing item is found", !equipment.searchEquipment("Projector").isEmpty());
        check("nonexistent item returns nothing", equipment.searchEquipment("ZzNoSuchThingZz").isEmpty());
        check("empty keyword returns everything", equipment.searchEquipment("").size() == 3);
        check("blank keyword returns everything", equipment.searchEquipment("   ").size() == 3);
        check("null keyword returns everything", equipment.searchEquipment(null).size() == 3);
        check("search is case-insensitive", equipment.searchEquipment("pRoJeCtOr").size() == 1);
        check("search matches category", equipment.searchEquipment("speakers").size() == 1);
        check("search matches availability status", equipment.searchEquipment("ready").size() == 3);

        borrowing.borrowEquipment(student, "PC - 12"); // its only unit
        ArrayList<Equipment> borrowed = equipment.searchEquipment("borrowed");
        check("searching 'borrowed' finds the fully borrowed item", borrowed.size() == 1 && borrowed.get(0).getName().equals("PC - 12"));
    }

    private static void sorting() {
        fresh();
        ArrayList<Equipment> byName = equipment.sortEquipment(EquipmentService.SortField.NAME);
        boolean nameOrder = true;
        for (int i = 0; i < byName.size() - 1; i++) {
            if (byName.get(i).getName().compareToIgnoreCase(byName.get(i + 1).getName()) > 0) {
                nameOrder = false;
            }
        }
        check("sort by NAME gives alphabetical order", nameOrder);
        check("sort by NAME starts with 'PC - 12' (P < Pr < S)", byName.get(0).getName().equals("PC - 12"));

        ArrayList<Equipment> byCategory = equipment.sortEquipment(EquipmentService.SortField.CATEGORY);
        check("sort by CATEGORY starts with Computers & Laptops", byCategory.get(0).getCategory().equals("Computers & Laptops"));

        borrowing.borrowEquipment(student, "PC - 12");
        ArrayList<Equipment> byStatus = equipment.sortEquipment(EquipmentService.SortField.STATUS);
        boolean statusOrder = true;
        for (int i = 0; i < byStatus.size() - 1; i++) {
            if (byStatus.get(i).getAvailabilityStatus().compareToIgnoreCase(byStatus.get(i + 1).getAvailabilityStatus()) > 0) {
                statusOrder = false;
            }
        }
        check("sort by STATUS orders by availability status", statusOrder);
        check("sorted by status: 'Borrowed' sorts before 'Ready' (alphabetical), 'Ready' items last",
                byStatus.get(0).getAvailabilityStatus().equals("Borrowed")
                        && byStatus.get(byStatus.size() - 1).getAvailabilityStatus().equals("Ready"));
    }
}
