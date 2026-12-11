package equiply.test;

import equiply.model.BorrowingRecord;
import equiply.model.Equipment;
import equiply.model.Notification;
import equiply.model.Reservation;
import equiply.service.NotificationService;
import equiply.util.ValidationResult;

import java.time.LocalDate;
import java.util.ArrayList;

import static equiply.test.TestFixture.*;
import static equiply.test.TestSupport.check;
import static equiply.test.TestSupport.section;

/**
 * End-to-end scenario that follows the demo script: request -> priority queue
 * -> approval -> checkout -> return -> overdue, checking availability counts
 * and notifications at each step. Calls the same service methods the screens call.
 */
public class WorkflowTest {

    public static void main(String[] args) {
        TestSupport.reset();
        run();
        System.exit(TestSupport.summary() == 0 ? 0 : 1);
    }

    public static void run() {
        section("End-to-end workflow");
        fresh();
        Equipment sound = ds.findEquipmentByName("Sound System");
        Equipment projector = ds.findEquipmentByName("Projector");

        // 1. Student submits first (low-urgency practice session), faculty
        // second (a CRITICAL, thesis-defense-level request). Under the
        // Phase 1 urgency-based scheduler, priority now comes from the
        // stated ACADEMIC PURPOSE, not from the requester's role.
        LocalDate d = day(3);
        ValidationResult v1 = reservations.validate("Projector", d, "9:00 AM", d, "11:00 AM", "Practice session");
        check("student's request passes validation", v1.isValid());
        Reservation studentReq = reservations.createReservation(student, "Projector", d, "9:00 AM", d, "11:00 AM", "Practice session");
        Reservation facultyReq = reservations.createReservation(faculty, "Sound System", d, "9:00 AM", d, "11:00 AM", "Thesis Defense");
        check("both requests start Pending", studentReq.getStatus().equals("Pending") && facultyReq.getStatus().equals("Pending"));
        check("the student's practice session classifies as U4 (lowest urgency)", studentReq.getPriorityRank() == 4);
        check("the faculty's thesis defense classifies as U1 (highest urgency)", facultyReq.getPriorityRank() == 1);

        // 2. Overlapping requests are now ALLOWED (conflict detection was
        // removed in the Phase 1 system-logic update - see ReservationService).
        // The priority scheduler, not a conflict rule, decides who gets
        // served first when two requests compete for the same equipment.
        ValidationResult overlapping = reservations.validate("Projector", d, "10:00 AM", d, "12:00 PM", "Another class");
        check("an overlapping request for the same projector now validates successfully (no conflict rule)",
                overlapping.isValid());

        // 3. Admin queue order - driven by URGENCY, not submission order or role
        ArrayList<Reservation> queue = ds.getPendingInPriorityOrder();
        check("admin queue lists the higher-urgency (thesis defense) request first",
                queue.get(0) == facultyReq && queue.get(1) == studentReq);

        // 4. Process next -> the most urgent (thesis defense) request is approved first
        check("Process Next approves the most urgent request", reservations.processNextRequest().isValid() && facultyReq.getStatus().equals("Approved"));
        availability.refreshAll();
        check("Sound System now shows 1 reserved / 1 available / 0 borrowed",
                sound.getReservedCount() == 1 && sound.getAvailableCount() == 1 && sound.getBorrowedCount() == 0);
        check("faculty member was told it was approved", hasNotification("U002", NotificationService.TYPE_APPROVED));

        // 5. Admin rejects student's request, then undoes it, then approves
        reservations.reject(studentReq);
        check("student was told it was rejected", hasNotification("U001", NotificationService.TYPE_REJECTED));
        reservations.undoLastAction();
        check("undo puts the student's request back to Pending", studentReq.getStatus().equals("Pending"));
        check("admin approves it from the table", reservations.approve(studentReq).isValid());

        // 6. Checkout and return
        check("admin checks out the faculty reservation", borrowing.checkoutReservation(facultyReq).isValid());
        availability.refreshAll();
        check("Sound System now shows 0 reserved / 1 available / 1 borrowed",
                sound.getReservedCount() == 0 && sound.getAvailableCount() == 1 && sound.getBorrowedCount() == 1);
        BorrowingRecord loan = ds.getBorrowingHistoryRaw().get(0);
        check("the loan is due on the reservation's return date", loan.getExpectedReturn().equals(d.toString()));
        check("faculty cannot cancel a checked-out reservation", !reservations.cancelReservation(facultyReq).isValid());

        check("admin records the return", borrowing.returnEquipment(loan).isValid());
        availability.refreshAll();
        check("Sound System is back to 2 available", sound.getAvailableCount() == 2 && sound.getBorrowedCount() == 0);
        check("the reservation is Completed", facultyReq.getStatus().equals("Completed"));
        check("the Sound System slot can be booked again", reservations.validate("Sound System", d, "9:00 AM", d, "11:00 AM", "x").isValid());

        // 7. Overdue loan raises alerts
        BorrowingRecord late = addLoan(projector.getEquipmentId(), "Projector", student, -2, "Borrowed");
        notifications.generateDueNotifications();
        check("overdue loan shows as Overdue", late.getDisplayStatus().equals("Overdue"));
        check("student and administrator were both alerted", hasNotification("U001", NotificationService.TYPE_OVERDUE)
                && hasNotification("U003", NotificationService.TYPE_OVERDUE));
        check("the monitoring summary counts the overdue loan", borrowing.countByStatus().getOrDefault("Overdue", 0) == 1);
        borrowing.returnEquipment(late);
        check("returning it clears the Overdue status", late.getDisplayStatus().equals("Returned"));
    }

    private static boolean hasNotification(String userId, String type) {
        for (Notification n : notifications.getNotificationsFor(userId)) {
            if (n.getType().equals(type)) {
                return true;
            }
        }
        return false;
    }
}
