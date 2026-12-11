package equiply.test;

import equiply.model.BorrowingRecord;
import equiply.model.Equipment;
import equiply.model.Reservation;
import equiply.qr.QrCodeEncoder;
import equiply.qr.QrImage;
import equiply.service.QrTransactionService;
import equiply.service.QrTransactionService.Preview;
import equiply.service.PurposeCategory;
import equiply.util.ValidationResult;

import java.io.File;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.ArrayList;

import static equiply.test.TestFixture.*;
import static equiply.test.TestSupport.check;
import static equiply.test.TestSupport.section;

/** Phase 2, Parts 5-6: QR generation, QR checkout/return confirmation, overdue monitoring. */
public class Phase2QrTest {

    public static void run() {
        generation();
        checkoutFlow();
        returnFlow();
        maintenanceReturn();
        overdue();
    }

    private static void generation() {
        section("Phase 2 - QR code generation");
        fresh(true);
        boolean[][] grid = QrCodeEncoder.encode("EQUIPLY:EQ001");
        check("a short payload makes a version-1 (21x21) QR grid", grid.length == 21 && grid[0].length == 21);
        check("the top-left finder pattern is in place", grid[0][0] && grid[0][6] && grid[6][0] && grid[3][3] && !grid[1][1]);
        check("longer payloads get bigger grids", QrCodeEncoder.encode("EQUIPLY:" + "X".repeat(100)).length > 40);
        boolean tooLong = false;
        try {
            QrCodeEncoder.encode("X".repeat(400));
        } catch (IllegalArgumentException ex) {
            tooLong = true;
        }
        check("text that is too long is refused cleanly", tooLong);

        check("payload format is EQUIPLY:<equipment id>", qr.findByScan("EQUIPLY:EQ005").getEquipmentId().equals("EQ005"));
        check("every equipment item's stored QR text resolves back to ITSELF",
                allResolve());
        check("the manual fallback accepts a bare ID in any case", qr.findByScan(" eq010 ").getEquipmentId().equals("EQ010"));
        check("an unknown ID resolves to nothing", qr.findByScan("EQUIPLY:EQ999") == null);
        check("a foreign QR (URL) is rejected", qr.findByScan("https://example.com/x") == null
                && qr.findByScan("") == null && qr.findByScan(null) == null);

        try {
            File dir = Files.createTempDirectory("equiply-qr").toFile();
            File png = new File(dir, "EQ007.png");
            ValidationResult saved = qr.savePng(ds.findEquipmentById("EQ007"), png);
            check("a QR PNG file can be generated for printing", saved.isValid() && png.length() > 100);
            check("the QR image is a square picture", QrImage.render("EQUIPLY:EQ007", 6).getWidth()
                    == QrImage.render("EQUIPLY:EQ007", 6).getHeight());
            decodeWithIndependentReader(png);
        } catch (Exception ex) {
            check("QR PNG generation threw: " + ex, false);
        }
    }

    private static boolean allResolve() {
        for (Equipment e : ds.getEquipmentList()) {
            if (qr.findByScan(e.getQrCode()) != e) return false;
        }
        return true;
    }

    // Decodes the generated PNG with OpenCV's QR reader (a completely independent decoder), via
    // python3, when that is installed. It is skipped (and says so) when it is not.
    private static void decodeWithIndependentReader(File png) {
        try {
            Process p = new ProcessBuilder("python3", "-c",
                    "import cv2,sys\nv,_,_=cv2.QRCodeDetector().detectAndDecode(cv2.imread(sys.argv[1]))\nprint(v)",
                    png.getAbsolutePath()).redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes()).trim();
            int code = p.waitFor();
            if (code != 0 || out.contains("Traceback") || out.contains("No module")) {
                System.out.println("SKIPPED - independent QR decode (python3 + OpenCV not available)");
                return;
            }
            String decoded = out.substring(out.lastIndexOf('\n') + 1);
            check("an independent QR reader (OpenCV) decodes the generated PNG to EQUIPLY:EQ007", decoded.equals("EQUIPLY:EQ007"));
        } catch (Exception ex) {
            System.out.println("SKIPPED - independent QR decode (python3 not available)");
        }
    }

    private static Reservation approvedPc(int dayOffset) {
        Reservation r = reservations.createReservation(student, "PC - 12", day(dayOffset), "9:00 AM", day(dayOffset + 1),
                "10:00 AM", PurposeCategory.ACADEMIC_PROJECT, "Group project demo");
        reservations.approve(r, admin);
        return r;
    }

    private static void checkoutFlow() {
        section("Phase 2 - QR checkout: scan -> confirmation -> APPROVE / CANCEL");
        fresh();
        Reservation r = approvedPc(2);
        String code = "EQUIPLY:EQ002";

        Preview unknown = qrTx.preview("EQUIPLY:EQ999", admin);
        check("an unknown QR shows an error and cannot be approved", unknown.getError() != null && !unknown.canApprove()
                && unknown.getEquipment() == null);
        Preview invalid = qrTx.preview("hello world", admin);
        check("an invalid QR shows an error and cannot be approved", invalid.getError() != null && !invalid.canApprove());
        check("approving an unknown/invalid scan is refused", !qrTx.approve(unknown, admin, null).isValid());

        Preview asStudent = qrTx.preview(code, student);
        check("a student can look at the equipment status but cannot approve", asStudent.getEquipment() != null
                && !asStudent.canApprove() && asStudent.getError().contains("administrator"));
        check("approve by a student is refused and changes nothing", !qrTx.approve(asStudent, student, null).isValid()
                && ds.getBorrowingList().isEmpty() && r.getStatus().equals("Approved"));
        check("approve with no user is refused", !qrTx.approve(qrTx.preview(code, null), null, null).isValid());

        Preview p = qrTx.preview(code, admin);
        check("an administrator's scan opens a CHECKOUT confirmation", p.getType().equals(QrTransactionService.CHECKOUT) && p.canApprove());
        check("it shows equipment ID, name, category and status", p.getEquipment().getEquipmentId().equals("EQ002")
                && p.toText().contains("PC - 12") && p.toText().contains("Computers & Laptops") && p.toText().contains("Reserved"));
        check("it shows the borrower name/ID and the reservation details", p.getBorrowerName().equals(student.getName())
                && p.getBorrowerId().equals("U001") && p.getReservation() == r && p.toText().contains(r.getReservationId()));
        check("SCANNING ALONE changes NOTHING (no loan, reservation still Approved, equipment not Borrowed)",
                ds.getBorrowingList().isEmpty() && r.getStatus().equals("Approved")
                        && !equipment.getById("EQ002").getAvailabilityStatus().equals("Borrowed"));

        Preview toCancel = qrTx.preview(code, admin);
        qrTx.cancel(toCancel);
        check("CANCEL changes nothing", ds.getBorrowingList().isEmpty() && r.getStatus().equals("Approved"));
        check("a cancelled confirmation can no longer be approved", !qrTx.approve(toCancel, admin, null).isValid()
                && ds.getBorrowingList().isEmpty());

        LocalDateTime before = LocalDateTime.now().minusSeconds(1);
        ValidationResult ok = qrTx.approve(p, admin, null);
        check("APPROVE executes the checkout", ok.isValid());
        check("a borrowing record exists for the borrower and equipment", ds.getBorrowingList().size() == 1);
        BorrowingRecord b = ds.getBorrowingList().get(0);
        check("it stores the borrower, equipment and reservation", b.getBorrowerId().equals("U001") && b.getEquipmentId().equals("EQ002")
                && r.getReservationId().equals(b.getReservationId()));
        check("it records the checkout date/time and the administrator", b.getCheckedOutAt() != null && b.getCheckedOutAt().isAfter(before)
                && admin.getUserId().equals(b.getCheckedOutById()));
        check("expected return = the reservation's return date and end time", b.getExpectedReturn().equals(day(3).toString())
                && b.getExpectedReturnTime().equals("10:00 AM"));
        check("the reservation becomes Checked Out", r.getStatus().equals("Checked Out"));
        check("the equipment status becomes Borrowed", equipment.getById("EQ002").getAvailabilityStatus().equals("Borrowed"));
        check("the borrower is notified of the checkout", notifications.getNotificationsFor("U001").stream().anyMatch(n -> n.getType().equals("Checkout")));

        check("a second APPROVE click on the same panel is refused (no duplicate transaction)",
                !qrTx.approve(p, admin, null).isValid() && ds.getBorrowingList().size() == 1);
        Preview repeat = qrTx.preview(code, admin, QrTransactionService.CHECKOUT, null, LocalDateTime.now());
        check("a repeated scan forced to CHECKOUT is refused: the equipment is already borrowed", !repeat.canApprove()
                && repeat.getError() != null);
        check("...and approving it creates nothing", !qrTx.approve(repeat, admin, null).isValid() && ds.getBorrowingList().size() == 1);
        check("a repeated scan automatically becomes a RETURN confirmation", qrTx.preview(code, admin).getType().equals(QrTransactionService.RETURN));

        fresh();
        check("equipment with no approved reservation cannot be checked out",
                !qrTx.preview("EQUIPLY:EQ001", admin).canApprove() && qrTx.preview("EQUIPLY:EQ001", admin).getError().contains("no approved reservation"));
        Reservation pending = reservations.createReservation(student, "PC - 12", day(2), "9:00 AM", day(2), "10:00 AM",
                PurposeCategory.PRACTICE, "");
        check("a Pending reservation is not enough for checkout", !qrTx.preview("EQUIPLY:EQ002", admin).canApprove()
                && pending.getStatus().equals("Pending"));
        reservations.approve(pending, admin);
        equipmentOutOfService();
    }

    private static void equipmentOutOfService() {
        Equipment pc = ds.findEquipmentById("EQ002");
        pc.setCondition("Under Maintenance");
        Preview p = qrTx.preview("EQUIPLY:EQ002", admin);
        check("equipment Under Maintenance cannot be checked out", !p.canApprove() && p.getError().contains("Under Maintenance"));
        check("approve is refused for it", !qrTx.approve(p, admin, null).isValid() && ds.getBorrowingList().isEmpty());
        pc.setCondition("Fair");
    }

    private static void returnFlow() {
        section("Phase 2 - QR return: inspect condition, confirm, record");
        fresh();
        Reservation r = approvedPc(2);
        qrTx.approve(qrTx.preview("EQUIPLY:EQ002", admin), admin, null);
        BorrowingRecord b = ds.getBorrowingList().get(0);
        check("currently borrowed list shows it", borrowing.getCurrentlyBorrowed().size() == 1);

        Preview p = qrTx.preview("EQUIPLY:EQ002", admin);
        check("the scan opens a RETURN confirmation", p.getType().equals(QrTransactionService.RETURN) && p.canApprove());
        check("it shows the borrower and the expected return", p.toText().contains(student.getName())
                && p.toText().contains(b.getExpectedReturn()) && p.toText().contains(b.getBorrowingId()));
        check("scanning does not return it", b.getStatus().equals("Borrowed"));

        check("approving a return WITHOUT a recorded condition is refused", !qrTx.approve(p, admin, null).isValid()
                && b.getStatus().equals("Borrowed"));
        check("an invalid condition is refused", !qrTx.approve(p, admin, "Shiny").isValid() && b.getStatus().equals("Borrowed"));
        check("a student cannot approve the return", !qrTx.approve(p, student, "Good").isValid() && b.getStatus().equals("Borrowed"));
        qrTx.cancel(qrTx.preview("EQUIPLY:EQ002", admin));
        check("cancel leaves the loan open", b.getStatus().equals("Borrowed") && b.getReturnedAt() == null);

        LocalDateTime before = LocalDateTime.now().minusSeconds(1);
        Preview fresh = qrTx.preview("EQUIPLY:EQ002", admin);
        ValidationResult ok = qrTx.approve(fresh, admin, "Good");
        check("APPROVE with condition 'Good' executes the return", ok.isValid());
        check("the borrowing record is Returned with the actual return date/time", b.getStatus().equals("Returned")
                && b.getReturnedAt() != null && b.getReturnedAt().isAfter(before) && b.getDateReturned().equals(LocalDateTime.now().toLocalDate().toString()));
        check("the returning administrator and the condition are recorded", admin.getUserId().equals(b.getReturnedById())
                && "Good".equals(b.getReturnCondition()));
        check("the reservation is Completed", r.getStatus().equals("Completed"));
        check("the equipment is Ready again", equipment.getById("EQ002").getAvailabilityStatus().equals("Ready"));
        check("returned equipment is no longer listed as currently borrowed", borrowing.getCurrentlyBorrowed().isEmpty());
        check("the transaction history keeps the record", borrowing.getHistory().size() == 1);
        check("the borrower is notified of the completed return", notifications.getNotificationsFor("U001").stream().anyMatch(n -> n.getType().equals("Return")));
        check("a second APPROVE click is refused", !qrTx.approve(fresh, admin, "Good").isValid() && borrowing.getHistory().size() == 1);
        Preview notBorrowed = qrTx.preview("EQUIPLY:EQ002", admin, QrTransactionService.RETURN, null, LocalDateTime.now());
        check("a RETURN for equipment that is not borrowed is refused", !notBorrowed.canApprove()
                && notBorrowed.getError().contains("not currently borrowed"));
        check("approving it changes nothing", !qrTx.approve(notBorrowed, admin, "Good").isValid() && borrowing.getHistory().size() == 1);
    }

    private static void maintenanceReturn() {
        section("Phase 2 - return condition decides Ready or Under Maintenance");
        fresh();
        approvedPc(2);
        qrTx.approve(qrTx.preview("EQUIPLY:EQ002", admin), admin, null);
        ValidationResult ok = qrTx.approve(qrTx.preview("EQUIPLY:EQ002", admin), admin, "Needs Maintenance");
        Equipment pc = equipment.getById("EQ002");
        check("returning with 'Needs Maintenance' succeeds", ok.isValid() && ds.getBorrowingList().get(0).getStatus().equals("Returned"));
        check("the equipment is Under Maintenance, NOT Ready", pc.getAvailabilityStatus().equals("Under Maintenance") && !pc.isAvailable());
        check("a maintenance request was opened automatically", maintenance.getOpenFor("EQ002").size() == 1);
        check("maintenance staff and admins were notified", notifications.getNotificationsFor(technician.getUserId()).size() == 1
                && !notifications.getNotificationsFor(admin.getUserId()).isEmpty());
        check("it cannot be reserved", !reservations.validateRequest("PC - 12", day(5), "9:00 AM", day(5), "10:00 AM",
                PurposeCategory.PRACTICE, "").isValid());

        fresh();
        approvedPc(2);
        qrTx.approve(qrTx.preview("EQUIPLY:EQ002", admin), admin, null);
        qrTx.approve(qrTx.preview("EQUIPLY:EQ002", admin), admin, "Fair");
        check("returning with 'Fair' makes it Ready with condition Fair", equipment.getById("EQ002").getAvailabilityStatus().equals("Ready")
                && ds.findEquipmentById("EQ002").getCondition().equals("Fair"));
    }

    private static void overdue() {
        section("Phase 2 - overdue monitoring by date AND time");
        fresh();
        LocalDateTime now = LocalDateTime.of(2030, 6, 15, 14, 0);
        BorrowingRecord late = addLoan("EQ001", "Projector", student, 0, "Borrowed");
        late.setExpectedReturn("2030-06-15");
        late.setExpectedReturnTime("1:00 PM");
        BorrowingRecord notYet = addLoan("EQ003", "Sound System", student, 0, "Borrowed");
        notYet.setExpectedReturn("2030-06-15");
        notYet.setExpectedReturnTime("5:00 PM");
        BorrowingRecord returned = addLoan("EQ002", "PC - 12", student, -5, "Returned");
        check("due today 1:00 PM is overdue at 2:00 PM the same day", late.isOverdueAt(now));
        check("due today 5:00 PM is NOT overdue at 2:00 PM", !notYet.isOverdueAt(now));
        check("...but is overdue at 5:01 PM", notYet.isOverdueAt(now.withHour(17).withMinute(1)));
        check("a returned item is never overdue", !returned.isOverdueAt(now));
        check("getOverdue lists only the late open loan", borrowing.getOverdue(now).size() == 1 && borrowing.getOverdue(now).get(0) == late);
        check("expected return datetime combines date and time", late.getExpectedReturnDateTime().equals(LocalDateTime.of(2030, 6, 15, 13, 0)));
        notifications.generateDueNotifications(now);
        notifications.generateDueNotifications(now);
        long overdueForStudent = notifications.getNotificationsFor("U001").stream().filter(n -> n.getType().equals("Overdue")).count();
        check("the overdue alert is sent once to the borrower even if generated twice", overdueForStudent == 1);
        check("administrators got the overdue alert once", notifications.getNotificationsFor("U003").stream().filter(n -> n.getType().equals("Overdue")).count() == 1);
        check("the not-yet-late loan got a 'due soon' alert instead", notifications.getNotificationsFor("U001").stream().anyMatch(n -> n.getType().equals("Due Soon")));
        late.setStatus("Returned");
        check("after it is returned it leaves the overdue list", borrowing.getOverdue(now).isEmpty());
        check("the display status of an old open loan is Overdue", addLoan("EQ001", "Projector", student, -2, "Borrowed").getDisplayStatus().equals("Overdue"));
    }
}
