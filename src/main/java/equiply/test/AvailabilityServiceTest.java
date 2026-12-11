package equiply.test;

import equiply.model.Equipment;
import equiply.model.Reservation;

import java.time.LocalDateTime;

import static equiply.test.TestFixture.*;
import static equiply.test.TestSupport.check;
import static equiply.test.TestSupport.section;

/** Tests the available / reserved / borrowed counts and derived status. */
public class AvailabilityServiceTest {

    public static void main(String[] args) {
        TestSupport.reset();
        run();
        System.exit(TestSupport.summary() == 0 ? 0 : 1);
    }

    private static boolean counts(Equipment e, int available, int reserved, int borrowed) {
        return e.getAvailableCount() == available && e.getReservedCount() == reserved && e.getBorrowedCount() == borrowed;
    }

    public static void run() {
        section("Equipment availability assessment");

        fresh();
        availability.refreshAll();
        Equipment projector = ds.findEquipmentByName("Projector");
        check("initially all 3 projectors are available", counts(projector, 3, 0, 0));
        check("initial status is Ready", projector.getAvailabilityStatus().equals("Ready"));

        fresh();
        projector = ds.findEquipmentByName("Projector");
        Reservation pending = reserve(student, "Projector", 5, "9:00 AM", "10:00 AM");
        availability.refreshAll();
        check("a PENDING reservation does not reduce availability", counts(projector, 3, 0, 0));

        reservations.approve(pending);
        availability.refreshAll();
        check("an APPROVED reservation counts as reserved (2 available, 1 reserved)", counts(projector, 2, 1, 0));

        availability.refreshAll(LocalDateTime.now().plusDays(400));
        check("an approved reservation whose window has ended no longer counts as reserved", counts(projector, 3, 0, 0));

        borrowing.checkoutReservation(pending);
        availability.refreshAll();
        check("checkout moves the unit from reserved to borrowed (2 available, 0 reserved, 1 borrowed)", counts(projector, 2, 0, 1));
        check("total quantity is unchanged by borrowing", projector.getQuantity() == 3);

        borrowing.returnEquipment(ds.getBorrowingHistoryRaw().get(0));
        availability.refreshAll();
        check("returning restores availability (3 available)", counts(projector, 3, 0, 0));

        // single-unit equipment shows the derived status clearly
        fresh();
        Equipment pc = ds.findEquipmentByName("PC - 12");
        borrowing.borrowEquipment(student, "PC - 12");
        availability.refreshAll();
        check("fully borrowed single-unit item: 0 available, 1 borrowed", counts(pc, 0, 0, 1));
        check("its status is Borrowed", pc.getAvailabilityStatus().equals("Borrowed"));
        borrowing.returnEquipment(ds.getBorrowingHistoryRaw().get(0));
        availability.refreshAll();
        check("after return it is Ready again", pc.getAvailabilityStatus().equals("Ready") && pc.getAvailableCount() == 1);

        fresh();
        pc = ds.findEquipmentByName("PC - 12");
        approved(student, "PC - 12", 5, "9:00 AM", "10:00 AM");
        availability.refreshAll();
        check("single-unit item with an approved reservation: status Reserved, 0 available", counts(pc, 0, 1, 0) && pc.getAvailabilityStatus().equals("Reserved"));

        fresh();
        pc = ds.findEquipmentByName("PC - 12");
        pc.setStatus("Unavailable");
        availability.refreshAll();
        check("equipment flagged Unavailable has 0 available units", pc.getAvailableCount() == 0 && pc.getAvailabilityStatus().equals("Unavailable"));
        pc.setStatus("Available");
        pc.setCondition("Under Maintenance");
        availability.refreshAll();
        check("equipment Under Maintenance has 0 available units and is NOT Ready", pc.getAvailableCount() == 0 && pc.getAvailabilityStatus().equals("Under Maintenance"));
        pc.setCondition("Good");
        availability.refreshAll();
        check("clearing the flag makes it available again (status is not stuck)", pc.getAvailableCount() == 1 && pc.getAvailabilityStatus().equals("Ready"));
    }
}
