package equiply.test;

import equiply.model.Reservation;
import equiply.model.ReservationReceipt;
import equiply.service.PurposeCategory;
import equiply.service.UrgencyLevel;
import equiply.util.ValidationResult;

import java.time.LocalDateTime;
import java.util.ArrayList;

import static equiply.test.TestFixture.*;
import static equiply.test.TestSupport.check;
import static equiply.test.TestSupport.section;

/** Phase 2, Parts 2-4: purposes, P1-P4, admin override, scheduling input, decision audit, receipt. */
public class Phase2ReservationTest {

    public static void run() {
        purposes();
        validation();
        priorityAndFifo();
        override();
        decisions();
        receipt();
    }

    private static Reservation make(String equipmentName, int dayOffset, PurposeCategory c, String comments) {
        return reservations.createReservation(student, equipmentName, day(dayOffset), "9:00 AM",
                day(dayOffset), "10:00 AM", c, comments);
    }

    private static void purposes() {
        section("Phase 2 - purpose categories decide the default urgency (P1-P4)");
        fresh();
        check("10 purpose options are offered", PurposeCategory.values().length == 10 && PurposeCategory.labels().length == 10);
        check("Thesis/Capstone Defense = P1", PurposeCategory.THESIS_DEFENSE.getDefaultUrgency() == UrgencyLevel.CRITICAL);
        check("Major Examination = P1", PurposeCategory.MAJOR_EXAM.getDefaultUrgency() == UrgencyLevel.CRITICAL);
        check("Major School Event = P1", PurposeCategory.MAJOR_EVENT.getDefaultUrgency() == UrgencyLevel.CRITICAL);
        check("School Presentation = P2 (an admin can raise a major one to P1)", PurposeCategory.SCHOOL_PRESENTATION.getDefaultUrgency() == UrgencyLevel.HIGH);
        check("Laboratory Activity = P2", PurposeCategory.LAB_ACTIVITY.getDefaultUrgency() == UrgencyLevel.HIGH);
        check("Academic Project = P3", PurposeCategory.ACADEMIC_PROJECT.getDefaultUrgency() == UrgencyLevel.MODERATE);
        check("Homework/Assignment = P3", PurposeCategory.HOMEWORK.getDefaultUrgency() == UrgencyLevel.MODERATE);
        check("Organization Activity = P3", PurposeCategory.ORGANIZATION_ACTIVITY.getDefaultUrgency() == UrgencyLevel.MODERATE);
        check("Practice/Rehearsal = P4", PurposeCategory.PRACTICE.getDefaultUrgency() == UrgencyLevel.LOW);
        check("Other = P4", PurposeCategory.OTHER.getDefaultUrgency() == UrgencyLevel.LOW);
        check("labels map back to categories", PurposeCategory.fromLabel("major examination") == PurposeCategory.MAJOR_EXAM
                && PurposeCategory.fromLabel("nonsense") == null);
        check("level codes/labels are P1 - Critical ... P4 - Low", UrgencyLevel.CRITICAL.getDisplayName().equals("P1 - Critical")
                && UrgencyLevel.HIGH.getDisplayName().equals("P2 - High")
                && UrgencyLevel.MODERATE.getDisplayName().equals("P3 - Moderate")
                && UrgencyLevel.LOW.getDisplayName().equals("P4 - Low"));

        Reservation r = make("Projector", 5, PurposeCategory.THESIS_DEFENSE, "Final defense of group 4 in Room 301.");
        check("a submitted Thesis Defense reservation is classified P1 by its purpose", r.getPriorityRank() == 1
                && r.getPriorityLabel().equals("P1 - Critical"));
        check("the purpose category and comments are stored", "Thesis/Capstone Defense".equals(r.getPurposeCategory())
                && r.getComments().startsWith("Final defense"));
        check("the reservation starts Pending (priority is not approval)", r.getStatus().equals("Pending"));
        Reservation p = make("Projector", 5, PurposeCategory.PRACTICE, "");
        check("Practice/Rehearsal is classified P4", p.getPriorityRank() == 4);
        check("a free-text legacy purpose that matches a label uses that category",
                reservations.createReservation(student, "Projector", day(6), "9:00 AM", day(6), "10:00 AM",
                        "Homework/Assignment").getPriorityRank() == 3);
    }

    private static void validation() {
        section("Phase 2 - scheduling inputs and form validation");
        fresh();
        LocalDateTime now = LocalDateTime.now();
        ValidationResult ok = reservations.validateRequest("Projector", day(3), "9:00 AM", day(3), "10:30 AM",
                PurposeCategory.ACADEMIC_PROJECT, "", now);
        check("a complete valid request passes", ok.isValid());
        check("no purpose is rejected", !reservations.validateRequest("Projector", day(3), "9:00 AM", day(3), "10:30 AM",
                null, "", now).isValid());
        check("end time equal to start time is rejected", !reservations.validateRequest("Projector", day(3), "9:00 AM", day(3), "9:00 AM",
                PurposeCategory.ACADEMIC_PROJECT, "", now).isValid());
        check("end time earlier than start time is rejected", !reservations.validateRequest("Projector", day(3), "11:00 AM", day(3), "10:00 AM",
                PurposeCategory.ACADEMIC_PROJECT, "", now).isValid());
        check("return date before pick-up date is rejected", !reservations.validateRequest("Projector", day(4), "9:00 AM", day(3), "10:00 AM",
                PurposeCategory.ACADEMIC_PROJECT, "", now).isValid());
        check("a later end DATE makes an earlier end TIME valid (multi-day loan)", reservations.validateRequest("Projector", day(3), "11:00 AM", day(4), "10:00 AM",
                PurposeCategory.ACADEMIC_PROJECT, "", now).isValid());
        check("missing date is rejected", !reservations.validateRequest("Projector", null, "9:00 AM", day(3), "10:00 AM",
                PurposeCategory.ACADEMIC_PROJECT, "", now).isValid());
        check("missing equipment is rejected", !reservations.validateRequest("", day(3), "9:00 AM", day(3), "10:00 AM",
                PurposeCategory.ACADEMIC_PROJECT, "", now).isValid());
        check("a start in the past is rejected", !reservations.validateRequest("Projector", day(-1), "9:00 AM", day(-1), "10:00 AM",
                PurposeCategory.ACADEMIC_PROJECT, "", now).isValid());
        check("a P1 purpose needs an explanation in the comments", !reservations.validateRequest("Projector", day(3), "9:00 AM", day(3), "10:00 AM",
                PurposeCategory.THESIS_DEFENSE, "", now).isValid());
        check("...and passes once explained", reservations.validateRequest("Projector", day(3), "9:00 AM", day(3), "10:00 AM",
                PurposeCategory.THESIS_DEFENSE, "Thesis defense, panel of 5, room 301", now).isValid());
        check("'Other' also needs comments", !reservations.validateRequest("Projector", day(3), "9:00 AM", day(3), "10:00 AM",
                PurposeCategory.OTHER, "x", now).isValid());
        Reservation r = reservations.createReservation(student, "Projector", day(3), "14:30", day(3), "5:05 pm",
                PurposeCategory.HOMEWORK, "");
        check("times chosen in any accepted format are stored as 'h:mm a'", r.getStartTime().equals("2:30 PM") && r.getEndTime().equals("5:05 PM"));
        check("start/end DateTime objects match the chosen schedule",
                r.getStartDateTime().toLocalTime().getHour() == 14 && r.getEndDateTime().toLocalTime().getMinute() == 5);
    }

    private static void priorityAndFifo() {
        section("Phase 2 - four-level nested PriorityQueue: higher level first, FIFO inside a level");
        fresh();
        Reservation p4a = make("Projector", 10, PurposeCategory.PRACTICE, "");
        Reservation p3a = make("Projector", 10, PurposeCategory.ACADEMIC_PROJECT, "");
        Reservation p1a = make("Projector", 10, PurposeCategory.MAJOR_EXAM, "Midterm exam for 120 students");
        Reservation p3b = make("Projector", 10, PurposeCategory.HOMEWORK, "");
        Reservation p2a = make("Projector", 10, PurposeCategory.LAB_ACTIVITY, "");
        Reservation p1b = make("Projector", 10, PurposeCategory.THESIS_DEFENSE, "Capstone defense, group 2");
        ArrayList<Reservation> order = ds.getPendingInPriorityOrder();
        check("processing order is P1(first submitted), P1, P2, P3(first), P3, P4",
                order.get(0) == p1a && order.get(1) == p1b && order.get(2) == p2a
                        && order.get(3) == p3a && order.get(4) == p3b && order.get(5) == p4a);
        check("the four FIFO queues hold 2 / 1 / 2 / 1 requests",
                ds.getPendingCountAtLevel(1) == 2 && ds.getPendingCountAtLevel(2) == 1
                        && ds.getPendingCountAtLevel(3) == 2 && ds.getPendingCountAtLevel(4) == 1);
        check("processNext picks the earliest P1 and APPROVES it (a decision, not automatic)",
                reservations.processNextRequest(admin).isValid() && p1a.getStatus().equals("Approved")
                        && p1b.getStatus().equals("Pending"));
        check("the next one is the other P1", ds.peekNextPendingRequest() == p1b);
        reservations.reject(p1b, admin);
        check("a rejected P1 leaves the queue; the P2 is next", ds.peekNextPendingRequest() == p2a);
        check("rejection and approval workflows are preserved", p1b.getStatus().equals("Rejected"));
    }

    private static void override() {
        section("Phase 2 - administrator urgency correction (recorded)");
        fresh();
        Reservation early = make("Projector", 8, PurposeCategory.SCHOOL_PRESENTATION, "");  // P2, submitted first
        Reservation lateP1 = make("Projector", 8, PurposeCategory.MAJOR_EVENT, "University Day opening program");
        Reservation p3 = make("Projector", 8, PurposeCategory.HOMEWORK, "");
        check("there is no way for a requester to choose an urgency level in the service API",
                early.getPriorityRank() == 2 && p3.getPriorityRank() == 3);

        check("a student cannot change urgency", !reservations.overrideUrgency(early, 1, student, "please").isValid());
        check("faculty cannot change urgency", !reservations.overrideUrgency(early, 1, faculty, "please").isValid());
        check("anonymous cannot change urgency", !reservations.overrideUrgency(early, 1, null, "please").isValid());
        check("urgency is unchanged after the refused attempts", early.getPriorityRank() == 2);
        check("an admin must give a reason", !reservations.overrideUrgency(early, 1, admin, " ").isValid());
        check("the level must be P1-P4", !reservations.overrideUrgency(early, 5, admin, "valid reason").isValid());
        check("the same level is refused", !reservations.overrideUrgency(early, 2, admin, "valid reason").isValid());

        ValidationResult r = reservations.overrideUrgency(early, 1, admin, "Major academic presentation (university-wide)");
        check("an administrator can raise the presentation to P1", r.isValid() && early.getPriorityRank() == 1
                && early.getPriorityLabel().equals("P1 - Critical"));
        check("the request is still Pending: priority is not approval", early.getStatus().equals("Pending"));
        check("the change is recorded (old level, new level, admin, reason)", ds.getUrgencyChanges().size() == 1
                && ds.getUrgencyChanges().get(0).getOldRank() == 2 && ds.getUrgencyChanges().get(0).getNewRank() == 1
                && ds.getUrgencyChanges().get(0).getChangedById().equals(admin.getUserId())
                && ds.getUrgencyChanges().get(0).getReason().contains("university-wide"));
        check("the requester is notified of the change", notifications.getNotificationsFor(student.getUserId()).stream()
                .anyMatch(n -> n.getMessage().contains("changed the urgency")));
        ArrayList<Reservation> order = ds.getPendingInPriorityOrder();
        check("FIFO still holds inside P1: the earlier-submitted request is served BEFORE the later P1",
                order.get(0) == early && order.get(1) == lateP1);
        check("the four queues were re-balanced (P1=2, P2=0, P3=1)", ds.getPendingCountAtLevel(1) == 2
                && ds.getPendingCountAtLevel(2) == 0 && ds.getPendingCountAtLevel(3) == 1);
        reservations.approve(early, admin);
        check("only pending requests can be reclassified", !reservations.overrideUrgency(early, 3, admin, "too late").isValid());
        reservations.overrideUrgency(p3, 4, admin, "Not needed this week");
        check("an admin can also lower a level", p3.getPriorityRank() == 4 && ds.getPendingCountAtLevel(4) == 1);
    }

    private static void decisions() {
        section("Phase 2 - approve/reject record the responsible administrator and time");
        fresh();
        Reservation a = make("Projector", 4, PurposeCategory.ACADEMIC_PROJECT, "");
        Reservation b = make("Projector", 4, PurposeCategory.ACADEMIC_PROJECT, "");
        check("a student cannot approve", !reservations.approve(a, student).isValid() && a.getStatus().equals("Pending"));
        check("faculty cannot reject", !reservations.reject(a, faculty).isValid() && a.getStatus().equals("Pending"));
        LocalDateTime before = LocalDateTime.now().minusSeconds(1);
        check("an administrator approves", reservations.approve(a, admin).isValid());
        check("the approving administrator and time are recorded", admin.getUserId().equals(a.getDecidedById())
                && admin.getName().equals(a.getDecidedByName()) && a.getDecidedAt() != null && a.getDecidedAt().isAfter(before));
        check("an administrator rejects", reservations.reject(b, admin).isValid() && b.getStatus().equals("Rejected")
                && admin.getUserId().equals(b.getDecidedById()) && b.getDecidedAt() != null);
        check("the requester is notified of the approval and the rejection",
                notifications.getNotificationsFor(student.getUserId()).stream().filter(n -> n.getType().equals("Approved")).count() == 1
                        && notifications.getNotificationsFor(student.getUserId()).stream().filter(n -> n.getType().equals("Rejected")).count() == 1);
        check("an approved request cannot be approved again", !reservations.approve(a, admin).isValid());
        reservations.undoLastAction();
        check("undo of the rejection clears the decision details", b.getStatus().equals("Pending") && b.getDecidedById() == null
                && b.getDecidedAt() == null);
        check("overlapping reservations are still NOT blocked (conflict detection stays removed)",
                make("Projector", 4, PurposeCategory.ACADEMIC_PROJECT, "").getStatus().equals("Pending")
                        && make("PC - 12", 4, PurposeCategory.PRACTICE, "").getStatus().equals("Pending")
                        && make("PC - 12", 4, PurposeCategory.PRACTICE, "").getStatus().equals("Pending"));
    }

    private static void receipt() {
        section("Phase 2 - reservation receipt matches the saved record");
        fresh();
        Reservation r = reservations.createReservation(student, "Projector", day(6), "9:00 AM", day(7), "3:30 PM",
                PurposeCategory.THESIS_DEFENSE, "Capstone defense of Group 7");
        String text = reservations.getReceiptText(r);
        check("receipt has the reservation ID", text.contains(r.getReservationId()));
        check("receipt has equipment ID and name", text.contains("Projector (EQ001)"));
        check("receipt has requester name and user ID", text.contains(student.getName() + " (U001)"));
        check("receipt has purpose and comments", text.contains("Thesis/Capstone Defense") && text.contains("Capstone defense of Group 7"));
        check("receipt has reservation date, start and end time", text.contains(day(6).toString()) && text.contains("9:00 AM") && text.contains("3:30 PM"));
        check("receipt has the expected return date AND time", text.contains("Expected return : " + day(7) + " 3:30 PM"));
        check("receipt has the urgency level", text.contains("P1 - Critical"));
        check("receipt has the submission date/time", text.contains("Submitted on") && !text.contains("unknown"));
        check("receipt has the current status", text.contains("Status          : Pending"));

        reservations.overrideUrgency(r, 2, admin, "Panel moved to a smaller room");
        reservations.approve(r, admin);
        String after = reservations.getReceiptText(r);
        check("after an override and approval the receipt shows P2 and Approved and the deciding admin",
                after.contains("P2 - High") && after.contains("Status          : Approved") && after.contains("Decided by      : " + admin.getName()));
        ReservationReceipt fromRecord = ReservationReceipt.buildFrom(r);
        check("a receipt rebuilt from the record (as after a reload from MySQL) is identical",
                fromRecord.toFormattedText(r.getStatus()).equals(after));
        check("a null reservation gives a safe message", reservations.getReceiptText(null).contains("No reservation"));
    }
}
