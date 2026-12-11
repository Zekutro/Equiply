package equiply.test;

import equiply.model.BorrowingRecord;
import equiply.model.Equipment;
import equiply.model.Reservation;
import equiply.util.ValidationResult;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;

import static equiply.test.TestFixture.*;
import static equiply.test.TestSupport.check;
import static equiply.test.TestSupport.section;

/** Tests checkout, walk-in borrowing, returns, and overdue monitoring. */
public class BorrowingServiceTest {

    public static void main(String[] args) {
        TestSupport.reset();
        run();
        System.exit(TestSupport.summary() == 0 ? 0 : 1);
    }

    public static void run() {
        section("Walk-in borrowing");
        walkIn();
        section("Checkout of approved reservations");
        checkout();
        section("Returning");
        returns();
        section("Overdue monitoring");
        overdue();
    }

    private static void walkIn() {
        fresh();
        ValidationResult ok = borrowing.borrowEquipment(student, "Projector");
        check("borrowing an available item succeeds", ok.isValid());
        BorrowingRecord rec = ds.getBorrowingHistoryRaw().get(0);
        check("a record was created with status Borrowed", rec.getStatus().equals("Borrowed"));
        check("the record is linked to the equipment and borrower IDs", "EQ001".equals(rec.getEquipmentId()) && "U001".equals(rec.getBorrowerId()));
        check("walk-in loans are due in 7 days", rec.getExpectedReturn().equals(LocalDate.now().plusDays(7).toString()));
        check("walk-in loans have no reservation ID", rec.getReservationId() == null);
        check("total quantity is not changed by borrowing", ds.findEquipmentByName("Projector").getQuantity() == 3);

        check("unknown equipment is rejected", !borrowing.borrowEquipment(student, "Nonexistent Gadget").isValid());
        check("empty selection is rejected", !borrowing.borrowEquipment(student, "").isValid());
        check("no logged-in user is rejected", !borrowing.borrowEquipment(null, "Projector").isValid());

        check("borrowing the only PC succeeds", borrowing.borrowEquipment(student, "PC - 12").isValid());
        check("borrowing it again while it is out is rejected", !borrowing.borrowEquipment(faculty, "PC - 12").isValid());

        fresh();
        approved(student, "PC - 12", 5, "9:00 AM", "10:00 AM");
        ValidationResult blocked = borrowing.borrowEquipment(faculty, "PC - 12");
        check("a walk-in loan cannot take a unit promised to an approved reservation", !blocked.isValid());

        fresh();
        ds.findEquipmentByName("Sound System").setStatus("Unavailable");
        check("equipment out of service cannot be borrowed", !borrowing.borrowEquipment(student, "Sound System").isValid());
    }

    private static void checkout() {
        fresh();
        Reservation pending = reserve(student, "Projector", 5, "9:00 AM", "10:00 AM");
        check("a Pending reservation cannot be checked out", !borrowing.checkoutReservation(pending).isValid());
        check("checking out null is rejected", !borrowing.checkoutReservation(null).isValid());

        reservations.approve(pending);
        ValidationResult ok = borrowing.checkoutReservation(pending);
        check("an Approved reservation can be checked out", ok.isValid());
        check("the reservation becomes Checked Out", pending.getStatus().equals("Checked Out"));
        BorrowingRecord rec = ds.getBorrowingHistoryRaw().get(0);
        check("the loan is linked to the reservation", pending.getReservationId().equals(rec.getReservationId()));
        check("the loan is due on the reservation's return date", rec.getExpectedReturn().equals(pending.getReturnDate()));
        check("the loan belongs to the requester", "U001".equals(rec.getBorrowerId()) && rec.getBorrowerName().equals("Matt Ramos"));
        check("checking out the same reservation twice is rejected", !borrowing.checkoutReservation(pending).isValid());

        fresh();
        Reservation old = approved(student, "Projector", 5, "9:00 AM", "10:00 AM");
        LocalDateTime farFuture = LocalDateTime.now().plusDays(400);
        check("checking out after the reservation window has ended is rejected", !borrowing.checkoutReservation(old, farFuture).isValid());

        fresh();
        borrowing.borrowEquipment(faculty, "PC - 12"); // takes the only PC
        Reservation pcRes = approved(student, "PC - 12", 5, "9:00 AM", "10:00 AM");
        check("checkout is refused while every unit is physically out", !borrowing.checkoutReservation(pcRes).isValid());

        fresh();
        Reservation res = approved(student, "Projector", 5, "9:00 AM", "10:00 AM");
        ds.findEquipmentByName("Projector").setCondition("Under Maintenance");
        check("checkout is refused if the equipment went out of service", !borrowing.checkoutReservation(res).isValid());
    }

    private static void returns() {
        fresh();
        Reservation res = approved(student, "Projector", 5, "9:00 AM", "10:00 AM");
        borrowing.checkoutReservation(res);
        BorrowingRecord rec = ds.getBorrowingHistoryRaw().get(0);

        check("returning null is rejected", !borrowing.returnEquipment(null).isValid());
        check("returning succeeds", borrowing.returnEquipment(rec).isValid());
        check("the record becomes Returned", rec.getStatus().equals("Returned"));
        check("the return date is recorded", LocalDate.now().toString().equals(rec.getDateReturned()));
        check("the linked reservation becomes Completed", res.getStatus().equals("Completed"));
        check("returning twice is rejected", !borrowing.returnEquipment(rec).isValid());

        fresh();
        borrowing.borrowEquipment(student, "Projector");
        BorrowingRecord walkIn = ds.getBorrowingHistoryRaw().get(0);
        check("a walk-in loan can be returned too", borrowing.returnEquipment(walkIn).isValid());

        fresh();
        BorrowingRecord late = addLoan("EQ001", "Projector", student, -3, "Borrowed");
        ValidationResult lateResult = borrowing.returnEquipment(late);
        check("returning an overdue item succeeds and says it was late", lateResult.isValid() && lateResult.getMessage().contains("late"));
        check("once returned it is no longer Overdue", late.getDisplayStatus().equals("Returned"));
    }

    private static void overdue() {
        fresh();
        BorrowingRecord future = addLoan("EQ001", "Projector", student, 7, "Borrowed");
        BorrowingRecord dueToday = addLoan("EQ001", "Projector", student, 0, "Borrowed");
        BorrowingRecord late = addLoan("EQ003", "Sound System", faculty, -3, "Borrowed");
        BorrowingRecord returnedLate = addLoan("EQ003", "Sound System", faculty, -3, "Returned");

        check("a loan due in the future is not overdue", !borrowing.isOverdue(future) && future.getDisplayStatus().equals("Borrowed"));
        check("a loan due TODAY is not yet overdue", !borrowing.isOverdue(dueToday));
        check("a loan past its due date is Overdue", borrowing.isOverdue(late) && late.getDisplayStatus().equals("Overdue"));
        check("a returned loan is never Overdue", !borrowing.isOverdue(returnedLate) && returnedLate.getDisplayStatus().equals("Returned"));

        check("isOverdueOn uses the date given (tomorrow makes today's loan overdue)", dueToday.isOverdueOn(LocalDate.now().plusDays(1)));
        check("isDueSoonOn is true for a loan due tomorrow", addLoan("EQ001", "Projector", student, 1, "Borrowed").isDueSoonOn(LocalDate.now()));
        check("isDueSoonOn is false for a loan due in 3 days", !addLoan("EQ001", "Projector", student, 3, "Borrowed").isDueSoonOn(LocalDate.now()));
        check("isDueSoonOn is false for an overdue loan", !late.isDueSoonOn(LocalDate.now()));

        BorrowingRecord garbage = new BorrowingRecord("x", "y", "2026-01-01", "not-a-date", "Borrowed");
        check("an unreadable due date does not crash and is not overdue", !garbage.isOverdueOn(LocalDate.now()));

        HashMap<String, Integer> counts = borrowing.countByStatus();
        check("status counts (HashMap): 2 Borrowed, 1 Overdue, 1 Returned (+2 more borrowed from the checks above)",
                counts.getOrDefault("Overdue", 0) == 1 && counts.getOrDefault("Returned", 0) == 1
                        && counts.getOrDefault("Borrowed", 0) == 4);
        Equipment projector = ds.findEquipmentByName("Projector");
        availability.refreshAll();
        check("open loans are reflected in the equipment's borrowed count", projector.getBorrowedCount() == 4);
    }
}
