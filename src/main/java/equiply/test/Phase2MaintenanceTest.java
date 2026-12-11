package equiply.test;

import equiply.model.Equipment;
import equiply.model.MaintenanceRequest;
import equiply.util.ValidationResult;

import java.util.ArrayList;

import static equiply.test.TestFixture.*;
import static equiply.test.TestSupport.check;
import static equiply.test.TestSupport.section;

/** Phase 2, Part 7: maintenance reporting, progress, completion, clearance, history. */
public class Phase2MaintenanceTest {

    public static void run() {
        section("Phase 2 - maintenance workflow");
        fresh(true);
        Equipment cam = ds.findEquipmentById("EQ007");
        check("reporting needs an issue", !maintenance.reportDamage(student, "EQ007", " ", "x").isValid());
        check("reporting needs real equipment", !maintenance.reportDamage(student, "EQ999", "Broken", "x").isValid());
        check("reporting needs a logged-in user", !maintenance.reportDamage(null, "EQ007", "Broken", "x").isValid());

        ValidationResult rep = maintenance.reportDamage(student, "EQ007", "Cracked lens", "Dropped during a shoot");
        check("an authorized user can report damaged equipment", rep.isValid());
        MaintenanceRequest m = maintenance.getAll().get(0);
        check("the request records equipment, issue, description, date and reporter", m.getEquipmentId().equals("EQ007")
                && m.getIssue().equals("Cracked lens") && m.getDescription().contains("Dropped")
                && m.getReportedAt() != null && m.getReportedById().equals("U001"));
        check("it starts Pending and the equipment is Under Maintenance (not Ready)", m.getStatus().equals("Pending")
                && cam.getCondition().equals("Under Maintenance") && equipment.getById("EQ007").getAvailabilityStatus().equals("Under Maintenance"));
        check("maintenance staff, administrators and the reporter were notified",
                notifications.getNotificationsFor(technician.getUserId()).size() == 1
                        && notifications.getNotificationsFor(admin.getUserId()).size() == 1
                        && notifications.getNotificationsFor(student.getUserId()).size() == 1);
        check("maintenance staff see the pending request", maintenance.getAssignedOrPendingFor(technician).size() == 1);

        check("a student cannot start maintenance work", !maintenance.startWork(m, student).isValid() && m.getStatus().equals("Pending"));
        check("only an administrator can assign", !maintenance.assign(m, technician, student).isValid());
        check("an administrator can assign it to the technician", maintenance.assign(m, technician, admin).isValid()
                && technician.getUserId().equals(m.getAssignedToId()));
        check("a progress note cannot be added before work starts", !maintenance.addProgress(m, technician, "x").isValid());
        check("the technician starts work", maintenance.startWork(m, technician).isValid() && m.getStatus().equals("In Progress"));
        check("progress updates are recorded", maintenance.addProgress(m, technician, "Ordered a replacement lens").isValid()
                && m.getProgressNotes().contains("Ordered a replacement lens"));
        check("an empty progress note is refused", !maintenance.addProgress(m, technician, " ").isValid());
        check("completion needs repair details", !maintenance.complete(m, technician, "", "Good").isValid());
        check("completion needs a valid condition after maintenance", !maintenance.complete(m, technician, "Replaced lens", "Awesome").isValid());
        check("a student cannot complete it", !maintenance.complete(m, student, "Replaced lens", "Good").isValid());
        check("the technician completes it with repair details and the condition after",
                maintenance.complete(m, technician, "Replaced the front lens element", "Good").isValid()
                        && m.getStatus().equals("Completed") && m.getRepairDetails().contains("front lens")
                        && "Good".equals(m.getConditionAfter()) && m.getCompletedAt() != null);
        check("after COMPLETION the equipment is STILL Under Maintenance (not cleared yet)",
                equipment.getById("EQ007").getAvailabilityStatus().equals("Under Maintenance"));
        check("a student cannot clear equipment for use", !maintenance.clearForUse(m, student).isValid()
                && equipment.getById("EQ007").getAvailabilityStatus().equals("Under Maintenance"));
        check("the technician clears it for use", maintenance.clearForUse(m, technician).isValid() && m.getStatus().equals("Cleared")
                && technician.getUserId().equals(m.getClearedById()) && m.getClearedAt() != null);
        check("ONLY now is the equipment Ready again, with the recorded condition",
                equipment.getById("EQ007").getAvailabilityStatus().equals("Ready") && cam.getCondition().equals("Good"));
        check("the reporter was notified of the maintenance updates",
                notifications.getNotificationsFor(student.getUserId()).stream().filter(n -> n.getType().equals("Maintenance")).count() >= 4);
        check("the completed request leaves the staff's open list", maintenance.getAssignedOrPendingFor(technician).isEmpty());
        check("maintenance history is kept", maintenance.getHistoryFor("EQ007").size() == 1 && maintenance.getAll().size() == 1);

        // two open requests: equipment returns to Ready only when the last one is cleared
        maintenance.reportDamage(faculty, "EQ007", "Sticky zoom ring", "");
        maintenance.reportDamage(student, "EQ007", "Dead battery door", "");
        ArrayList<MaintenanceRequest> open = maintenance.getOpenFor("EQ007");
        check("two open requests exist", open.size() == 2);
        for (MaintenanceRequest req : open) {
            maintenance.startWork(req, technician);
            maintenance.complete(req, technician, "Fixed", "Fair");
        }
        maintenance.clearForUse(open.get(0), technician);
        check("clearing one of two requests does NOT make the equipment Ready", equipment.getById("EQ007").getAvailabilityStatus().equals("Under Maintenance"));
        maintenance.clearForUse(open.get(1), technician);
        check("clearing the last one does", equipment.getById("EQ007").getAvailabilityStatus().equals("Ready")
                && cam.getCondition().equals("Fair"));
        check("history now has 3 requests for the item", maintenance.getHistoryFor("EQ007").size() == 3);
        check("equipment with maintenance history cannot be deleted", !equipment.deleteEquipment(cam).isValid());

        maintenance.reportDamage(student, "EQ008", "Won't power on", "");
        MaintenanceRequest c = maintenance.getOpenFor("EQ008").get(0);
        check("a pending request can be cancelled", maintenance.cancel(c, admin).isValid() && c.getStatus().equals("Cancelled"));
        check("cancelling does not silently release the equipment",
                equipment.getById("EQ008").getAvailabilityStatus().equals("Under Maintenance"));
    }
}
