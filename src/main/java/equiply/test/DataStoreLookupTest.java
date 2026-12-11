package equiply.test;

import equiply.model.Equipment;
import equiply.model.Reservation;
import equiply.model.User;

import static equiply.test.TestFixture.*;
import static equiply.test.TestSupport.check;
import static equiply.test.TestSupport.section;

/** Tests the HashMap indexes in DataStore (users by email, equipment by ID, reservations by ID). */
public class DataStoreLookupTest {

    public static void main(String[] args) {
        TestSupport.reset();
        run();
        System.exit(TestSupport.summary() == 0 ? 0 : 1);
    }

    public static void run() {
        section("HashMap lookups");
        fresh();
        User u = ds.findUserByEmail("student1@cit.edu");
        check("user found by exact email", u != null && u.getName().equals("Matt Ramos"));
        check("email lookup ignores letter case", ds.findUserByEmail("STUDENT1@CIT.EDU") == u);
        check("email lookup ignores surrounding spaces", ds.findUserByEmail("  student1@cit.edu ") == u);
        check("unknown email returns null", ds.findUserByEmail("nobody@cit.edu") == null);
        check("null email returns null", ds.findUserByEmail(null) == null);
        check("all three demo accounts are indexed",
                ds.findUserByEmail("faculty1@cit.edu") != null && ds.findUserByEmail("admin1@cit.edu") != null);

        check("seeded equipment found by ID", ds.findEquipmentById("EQ001").getName().equals("Projector"));
        check("unknown equipment ID returns null", ds.findEquipmentById("EQ999") == null);
        check("null equipment ID returns null", ds.findEquipmentById(null) == null);
        check("equipment found by name (linear search)", ds.findEquipmentByName("PC - 12") == ds.findEquipmentById("EQ002"));

        Equipment added = new Equipment(null, "Tripod", "Accessories", 2, "Store", "Good", "Available");
        ds.addEquipment(added);
        check("newly added equipment is immediately findable by ID", ds.findEquipmentById(added.getEquipmentId()) == added);
        ds.removeEquipment(added);
        check("removed equipment is no longer in the index", ds.findEquipmentById(added.getEquipmentId()) == null);
        check("removed equipment is no longer in the array either", ds.findEquipmentByName("Tripod") == null);

        Reservation r = reserve(student, "Projector", 5, "9:00 AM", "10:00 AM");
        check("reservation found by ID", ds.findReservationById(r.getReservationId()) == r);
        check("unknown reservation ID returns null", ds.findReservationById("RS999") == null);
        check("null reservation ID returns null", ds.findReservationById(null) == null);

        check("each user's notifications are kept separately",
                notifications.getNotificationsFor("U001").size() == 1 && notifications.getNotificationsFor("U002").isEmpty());
        check("a user with no notifications gets an empty list, not null", ds.getNotificationsRaw("U999").isEmpty());

        section("Data reset helper");
        ds.addEquipment(new Equipment(null, "Temp", "Temp", 1, "x", "Good", "Available"));
        fresh();
        check("fresh() restores the original 3 seeded equipment items", ds.getEquipmentRaw().size() == 3);
    }
}
