package equiply.test;

import equiply.model.Equipment;
import equiply.model.Reservation;
import equiply.util.DateTimeUtil;
import equiply.util.ValidationResult;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static equiply.test.TestFixture.*;
import static equiply.test.TestSupport.check;
import static equiply.test.TestSupport.section;

/**
 * Tests reservation validation and request management.
 *
 * NOTE: reservation CONFLICT DETECTION was intentionally REMOVED from
 * ReservationService (Phase 1, Part 1 of the system-logic update), so
 * this class no longer has a "conflicts" section. Two reservations for
 * the same equipment on overlapping dates are now both accepted; see
 * {@link #overlapsAreNoLongerBlocked()} below, which exists specifically
 * to prove that removal rather than to test a conflict rule.
 */
public class ReservationServiceTest {

    public static void main(String[] args) {
        TestSupport.reset();
        run();
        System.exit(TestSupport.summary() == 0 ? 0 : 1);
    }

    public static void run() {
        section("Reservation validation");
        validation();
        section("Time parsing");
        timeParsing();
        section("Overlapping reservations are no longer blocked (conflict detection removed)");
        overlapsAreNoLongerBlocked();
        section("Approve / reject / cancel");
        decisions();
        section("Undo (stack)");
        undo();
        section("Reservation receipt (Phase 1, Part 5)");
        receipt();
    }

    private static ValidationResult slot(String equipmentName, int dayOffset, String start, String end) {
        return reservations.validate(equipmentName, day(dayOffset), start, day(dayOffset), end, "Class demo");
    }

    private static void validation() {
        fresh();
        LocalDate d = day(5);
        check("missing equipment is rejected", !reservations.validate(null, d, "9:00 AM", d, "10:00 AM", "x").isValid());
        check("missing dates are rejected", !reservations.validate("Projector", null, "9:00 AM", null, "10:00 AM", "x").isValid());
        check("missing times are rejected", !reservations.validate("Projector", d, "", d, "", "x").isValid());
        check("unparseable times are rejected", !reservations.validate("Projector", d, "whenever", d, "later", "x").isValid());
        check("missing purpose is rejected", !reservations.validate("Projector", d, "9:00 AM", d, "10:00 AM", "  ").isValid());
        check("end before start is rejected", !reservations.validate("Projector", d, "5:00 PM", d, "1:00 PM", "x").isValid());
        check("end equal to start is rejected", !reservations.validate("Projector", d, "9:00 AM", d, "9:00 AM", "x").isValid());
        check("drop-off date before pick-up date is rejected", !reservations.validate("Projector", day(6), "9:00 AM", day(5), "10:00 AM", "x").isValid());
        check("unknown equipment is rejected", !reservations.validate("No Such Gadget", d, "9:00 AM", d, "10:00 AM", "x").isValid());
        check("a pick-up in the past is rejected", !reservations.validate("Projector", day(-1), "9:00 AM", day(-1), "10:00 AM", "x").isValid());
        check("a well-formed future request passes", reservations.validate("Projector", d, "9:00 AM", d, "10:00 AM", "x").isValid());
        check("multi-day request passes", reservations.validate("Projector", day(5), "9:00 AM", day(7), "9:00 AM", "x").isValid());

        LocalDateTime fixedNow = LocalDateTime.of(2030, 1, 10, 12, 0);
        check("with a fixed clock, a pick-up just after 'now' passes",
                reservations.validate("Projector", LocalDate.of(2030, 1, 10), "1:00 PM", LocalDate.of(2030, 1, 10), "2:00 PM", "x", fixedNow).isValid());
        check("with a fixed clock, a pick-up just before 'now' is rejected",
                !reservations.validate("Projector", LocalDate.of(2030, 1, 10), "11:00 AM", LocalDate.of(2030, 1, 10), "2:00 PM", "x", fixedNow).isValid());

        Equipment pc = ds.findEquipmentByName("PC - 12");
        pc.setStatus("Unavailable");
        check("equipment flagged Unavailable cannot be reserved", !slot("PC - 12", 5, "9:00 AM", "10:00 AM").isValid());
    }

    private static void timeParsing() {
        check("\"9:00 AM\" parses", DateTimeUtil.parseTime("9:00 AM") != null);
        check("\"09:30 pm\" (lower case) parses", DateTimeUtil.parseTime("09:30 pm") != null);
        check("\"14:30\" parses", DateTimeUtil.parseTime("14:30") != null);
        check("\"2:30 PM\" and \"14:30\" are the same time", DateTimeUtil.parseTime("2:30 PM").equals(DateTimeUtil.parseTime("14:30")));
        check("garbage fails to parse", DateTimeUtil.parseTime("not-a-time") == null);
        check("null fails to parse", DateTimeUtil.parseTime(null) == null);
        check("toDateTime with a bad date returns null", DateTimeUtil.toDateTime("2026-99-99", "9:00 AM") == null);
    }

    // Proves the Phase 1 removal: two (or more) reservations for the SAME
    // equipment on fully overlapping, identical date/time windows are now
    // all accepted. Equipment quantity/out-of-service checks still apply
    // (AvailabilityService / Equipment.isOutOfService) - only the
    // overlap-with-another-reservation rule was removed.
    private static void overlapsAreNoLongerBlocked() {
        fresh();
        reserve(student, "Projector", 60, "9:00 AM", "11:00 AM");
        check("an overlapping window on the same equipment now validates successfully",
                slot("Projector", 60, "10:00 AM", "12:00 PM").isValid());
        check("an identical window on the same equipment now validates successfully",
                slot("Projector", 60, "9:00 AM", "11:00 AM").isValid());

        Reservation second = reservations.createReservation(student, "Projector", day(60), "9:00 AM", day(60), "11:00 AM", "Another class");
        check("the second, fully overlapping reservation is actually created (Pending)",
                second != null && second.getStatus().equals("Pending"));
        check("both overlapping requests for the same equipment can be approved",
                reservations.approve(second).isValid());

        // The only thing that still blocks a reservation is the equipment
        // itself being out of service (AvailabilityService), never another request.
        Equipment pc = ds.findEquipmentByName("PC - 12");
        pc.setStatus("Unavailable");
        check("out-of-service equipment is still refused (this check was NOT removed)",
                !slot("PC - 12", 60, "9:00 AM", "10:00 AM").isValid());
    }

    private static void decisions() {
        fresh();
        Reservation r = reserve(student, "Projector", 5, "9:00 AM", "10:00 AM");
        check("a new reservation is Pending", r.getStatus().equals("Pending"));
        check("it received an ID", r.getReservationId().equals("RS001"));
        check("it records the requester's ID and role", "U001".equals(r.getRequesterId()) && "Student".equals(r.getRequesterRole()));
        check("it is linked to the equipment ID", "EQ001".equals(r.getEquipmentId()));
        check("it can be found by ID (HashMap index)", ds.findReservationById("RS001") == r);

        check("approving null is rejected", !reservations.approve(null).isValid());
        check("approve succeeds on a Pending request", reservations.approve(r).isValid());
        check("status becomes Approved", r.getStatus().equals("Approved"));
        check("approving an already Approved request is rejected", !reservations.approve(r).isValid());
        check("rejecting an Approved request is rejected", !reservations.reject(r).isValid());

        Reservation r2 = reserve(student, "Sound System", 5, "9:00 AM", "10:00 AM");
        check("reject succeeds on a Pending request", reservations.reject(r2).isValid());
        check("status becomes Rejected", r2.getStatus().equals("Rejected"));
        check("cancelling a Rejected request is rejected", !reservations.cancelReservation(r2).isValid());

        check("cancelling an Approved request succeeds", reservations.cancelReservation(r).isValid());
        check("status becomes Cancelled", r.getStatus().equals("Cancelled"));
        check("cancelling twice is rejected", !reservations.cancelReservation(r).isValid());
        check("cancelling null is rejected", !reservations.cancelReservation(null).isValid());

        // approval safety net: out-of-service equipment
        fresh();
        Reservation r3 = reserve(student, "PC - 12", 5, "9:00 AM", "10:00 AM");
        ds.findEquipmentByName("PC - 12").setStatus("Unavailable");
        check("approving a request for equipment now out of service is rejected", !reservations.approve(r3).isValid());
    }

    private static void undo() {
        fresh();
        check("undo with nothing to undo is rejected", !reservations.undoLastAction().isValid());

        Reservation a = reserve(student, "Projector", 5, "9:00 AM", "10:00 AM");
        Reservation b = reserve(student, "Sound System", 5, "9:00 AM", "10:00 AM");
        reservations.approve(a);
        reservations.reject(b);

        ValidationResult first = reservations.undoLastAction();
        check("undo succeeds", first.isValid());
        check("the MOST RECENT decision is undone first (b: Rejected -> Pending)", b.getStatus().equals("Pending") && a.getStatus().equals("Approved"));
        check("second undo reverts the earlier decision (a: Approved -> Pending)", reservations.undoLastAction().isValid() && a.getStatus().equals("Pending"));
        check("undo is empty again afterwards", !reservations.undoLastAction().isValid());

        // stale entry: approved, then checked out -> cannot be undone
        fresh();
        Reservation c = reserve(student, "Projector", 5, "9:00 AM", "10:00 AM");
        reservations.approve(c);
        borrowing.checkoutReservation(c);
        ValidationResult stale = reservations.undoLastAction();
        check("undoing a decision on a Checked Out reservation is refused", !stale.isValid());
        check("the reservation stays Checked Out", c.getStatus().equals("Checked Out"));

        // Undo of a rejection: since conflict detection was removed (Phase 1,
        // Part 1), undoing a rejection no longer needs to worry about
        // "taking back" a slot that was given to someone else in the
        // meantime - there is no slot to protect. It simply succeeds and
        // restores Pending, even if another reservation for the same
        // equipment/time was approved afterwards.
        fresh();
        Reservation first1 = reserve(student, "Projector", 5, "9:00 AM", "10:00 AM");
        reservations.reject(first1);
        Reservation second = reserve(faculty, "Projector", 5, "9:00 AM", "10:00 AM");
        reservations.approve(second);
        // stack top is the approval of 'second'; remove it from the stack to expose the rejection
        ds.getActionHistoryRaw().pop();
        ValidationResult restored = reservations.undoLastAction();
        check("undoing a rejection succeeds even though another reservation now holds an overlapping slot",
                restored.isValid());
        check("the previously rejected reservation is back to Pending", first1.getStatus().equals("Pending"));
        check("the other (approved) reservation is unaffected", second.getStatus().equals("Approved"));
    }

    // A ReservationReceipt is generated and attached the moment a
    // reservation is created (ReservationService.buildReceipt), traceable
    // by its unique reservationId, and always reflects the equipment's
    // actual saved record and the reservation's CURRENT status.
    private static void receipt() {
        fresh();
        Reservation r = reservations.createReservation(student, "Projector", day(5), "9:00 AM", day(5), "10:00 AM", "Thesis Defense");

        check("a receipt is attached at creation time", r.getReceipt() != null);
        check("the receipt's reservation ID matches the saved record", r.getReceipt().getReservationId().equals(r.getReservationId()));
        check("the receipt's reservation ID is unique and traceable back to the saved record",
                ds.findReservationById(r.getReceipt().getReservationId()) == r);
        check("the receipt records the equipment ID and name", r.getReceipt().getEquipmentId().equals("EQ001")
                && r.getReceipt().getEquipmentName().equals("Projector"));
        check("the receipt records the requester's user ID and name",
                r.getReceipt().getRequesterUserId().equals("U001") && r.getReceipt().getRequesterName().equals(student.getName()));
        check("the receipt records the purpose and the pick-up/return date and time",
                r.getReceipt().getPurpose().equals("Thesis Defense")
                        && r.getReceipt().getReservationDate().equals(day(5).toString())
                        && r.getReceipt().getStartTime().equals("9:00 AM")
                        && r.getReceipt().getReturnDate().equals(day(5).toString())
                        && r.getReceipt().getEndTime().equals("10:00 AM"));
        check("the receipt records the assigned urgency level", r.getReceipt().getUrgencyRank() == 1
                && r.getReceipt().getUrgencyLabel().equals("Critical"));
        check("the receipt records the exact submission timestamp", r.getReceipt().getSubmittedAt() != null);
        check("the receipt's status-at-submission is Pending", r.getReceipt().getStatusAtSubmission().equals("Pending"));

        String textAtSubmission = reservations.getReceiptText(r);
        check("the formatted receipt text includes the reservation ID and equipment name",
                textAtSubmission.contains(r.getReservationId()) && textAtSubmission.contains("Projector"));
        check("the formatted receipt text shows the CURRENT status (Pending)", textAtSubmission.contains("Status          : Pending"));

        reservations.approve(r);
        String textAfterApproval = reservations.getReceiptText(r);
        check("the receipt's displayed status updates to match the reservation's CURRENT status (Approved), "
                        + "even though the receipt itself was generated back when it was Pending",
                textAfterApproval.contains("Status          : Approved"));
        check("the receipt's urgency level never changes after the fact", r.getReceipt().getUrgencyRank() == 1);

        check("a missing reservation reports a clear message instead of crashing",
                reservations.getReceiptText(null).equals("No reservation selected."));
    }
}
