package equiply.test;

import equiply.model.BorrowingRecord;
import equiply.model.Notification;
import equiply.model.Reservation;
import equiply.service.PurposeCategory;
import equiply.service.ReportService;
import equiply.service.ReportService.Filter;
import equiply.service.ReportService.ReportTable;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.ArrayList;

import static equiply.test.TestFixture.*;
import static equiply.test.TestSupport.check;
import static equiply.test.TestSupport.section;

/** Phase 2, Parts 8-9: notification events, read/unread, no duplicates; reports and CSV export. */
public class Phase2NotificationReportTest {

    public static void run() {
        notificationsTest();
        reportsTest();
    }

    private static void notificationsTest() {
        section("Phase 2 - notifications: right user, read/unread, no duplicates");
        fresh();
        Reservation r = reservations.createReservation(student, "Projector", day(4), "9:00 AM", day(4), "10:00 AM",
                PurposeCategory.ACADEMIC_PROJECT, "");
        check("submission notifies the requester", notifications.getNotificationsFor("U001").size() == 1
                && notifications.getNotificationsFor("U001").get(0).getType().equals("Submitted"));
        check("submission notifies the administrator (and only the right users)", notifications.getNotificationsFor("U003").size() == 1
                && notifications.getNotificationsFor("U002").isEmpty() && notifications.getNotificationsFor("U004").isEmpty());
        check("notifications start unread", notifications.countUnread("U001") == 1
                && notifications.getNotificationsFor("U001").get(0).getReadLabel().equals("Unread"));
        check("each stored notification has an ID", notifications.getNotificationsFor("U001").get(0).getNotificationId() != null);

        check("the same event key never notifies the same user twice",
                !notifications.notifyUserOnce("U001", "Submitted", "dup", "SUBMITTED:" + r.getReservationId()));
        check("...but another user can get the same event", notifications.notifyUserOnce("U002", "Update", "hello", "SUBMITTED:" + r.getReservationId()));
        check("a different event is created", notifications.notifyUserOnce("U001", "Update", "other", "OTHER:1"));
        check("a null recipient is ignored", !notifications.notifyUserOnce(null, "Update", "x", "k"));

        reservations.approve(r, admin);
        reservations.approve(r, admin); // second click is refused by validation: no extra notification
        check("approval creates exactly ONE 'Approved' notification (a repeated click adds none)",
                notifications.getNotificationsFor("U001").stream().filter(n -> n.getType().equals("Approved")).count() == 1);
        Reservation r2 = reservations.createReservation(student, "Projector", day(4), "9:00 AM", day(4), "10:00 AM",
                PurposeCategory.PRACTICE, "");
        reservations.reject(r2, admin);
        check("rejection creates a 'Rejected' notification", notifications.getNotificationsFor("U001").stream().anyMatch(n -> n.getType().equals("Rejected")));
        reservations.cancelReservation(r);
        check("cancellation notifies the administrators", notifications.getNotificationsFor("U003").stream().anyMatch(n -> n.getMessage().contains("cancelled")));

        Notification first = notifications.getNotificationsFor("U001").get(0);
        int unread = notifications.countUnread("U001");
        notifications.markRead(first);
        check("mark as read lowers the unread count", first.isRead() && notifications.countUnread("U001") == unread - 1);
        notifications.markUnread(first);
        check("mark as unread restores it", !first.isRead() && notifications.countUnread("U001") == unread);
        notifications.markAllRead("U001");
        check("mark all read clears the unread count", notifications.countUnread("U001") == 0);
        check("another user's unread count is not affected", notifications.countUnread("U003") > 0);
        check("the button label shows the unread count", notifications.buttonLabelFor("U003").startsWith("Notifications ("));
        check("newest notifications come first", notifications.getNotificationsFor("U001").get(0).getCreatedAt()
                .compareTo(notifications.getNotificationsFor("U001").get(1).getCreatedAt()) >= 0);
        check("DataStore remembers keyed events per user", ds.hasNotificationFor("U001", "OTHER:1") && !ds.hasNotificationFor("U002", "OTHER:1"));
    }

    private static void reportsTest() {
        section("Phase 2 - reports built from the actual records");
        fresh(true);
        LocalDateTime now = LocalDateTime.now();
        Reservation a = reservations.createReservation(student, "Projector", day(2), "9:00 AM", day(2), "10:00 AM",
                PurposeCategory.LAB_ACTIVITY, "");
        Reservation b = reservations.createReservation(faculty, "PC - 12", day(3), "9:00 AM", day(3), "11:00 AM",
                PurposeCategory.PRACTICE, "");
        Reservation c = reservations.createReservation(student, "Sound System", day(9), "9:00 AM", day(9), "11:00 AM",
                PurposeCategory.HOMEWORK, "");
        reservations.approve(a, admin);
        reservations.approve(b, admin);
        reservations.reject(c, admin);
        borrowing.checkoutReservation(b, admin);
        maintenance.reportDamage(student, "EQ007", "Cracked lens", "");
        BorrowingRecord overdueLoan = addLoan("EQ023", "HDMI Cable 10 m", student, -2, "Borrowed");

        Filter all = new Filter();
        ReportTable inv = reports.inventorySummary(all);
        check("inventory summary has one row per equipment item (24)", inv.size() == 24);
        check("inventory columns include name, ID, category, quantity, condition, location, status",
                inv.getHeaders().containsAll(java.util.Arrays.asList("ID", "Name", "Category", "Quantity", "Condition", "Location", "Status")));
        check("inventory shows the damaged camera as Under Maintenance", inv.getRows().stream()
                .anyMatch(row -> row.get(0).equals("EQ007") && row.get(6).equals("Under Maintenance")));
        check("inventory category filter works", reports.inventorySummary(new Filter(null, null, null, null, "Cameras & Photography")).size() == 3);
        check("inventory status filter works", reports.inventorySummary(new Filter(null, null, null, "Borrowed", null)).size() >= 1);
        check("inventory equipment filter works", reports.inventorySummary(new Filter(null, null, "EQ001", null, null)).size() == 1);

        ReportTable avail = reports.availableVsBorrowed(all);
        int totalUnits = 0, borrowedUnits = 0;
        for (var row : avail.getRows()) {
            if (row.get(0).equals("TOTAL")) {
                totalUnits = Integer.parseInt(row.get(3));
                borrowedUnits = Integer.parseInt(row.get(6));
            }
        }
        int expectedUnits = 0;
        for (var e : ds.getEquipmentList()) expectedUnits += e.getQuantity();
        check("available-vs-borrowed TOTAL row matches the sum of the records", totalUnits == expectedUnits && borrowedUnits == 2);

        ReportTable res = reports.reservations(all);
        check("reservation report lists all 3 reservations", res.size() == 3);
        check("filter Approved -> 1 (the other approved one is now Checked Out)", reports.reservations(new Filter(null, null, null, "Approved", null)).size() == 1);
        check("filter Pending -> 0 (a is approved, b checked out, c rejected)", reports.reservations(new Filter(null, null, null, "Pending", null)).size() == 0);
        check("filter Rejected -> 1", reports.reservations(new Filter(null, null, null, "Rejected", null)).size() == 1);
        check("filter by equipment ID", reports.reservations(new Filter(null, null, "EQ002", null, null)).size() == 1);
        check("filter by date range", reports.reservations(new Filter(day(2), day(3), null, null, null)).size() == 2);
        check("filter by category (Speakers & Sound Systems)", reports.reservations(new Filter(null, null, null, null, "Speakers & Sound Systems")).size() == 1);
        check("the report shows the deciding administrator", res.getRows().stream().anyMatch(row -> row.contains(admin.getName())));
        ReportTable summary = reports.requestStatusSummary(all);
        check("status summary counts: Approved 1, Rejected 1, Checked Out 1, Pending 0", count(summary, "Approved") == 1
                && count(summary, "Rejected") == 1 && count(summary, "Checked Out") == 1 && count(summary, "Pending") == 0);

        ReportTable tx = reports.transactions(all, now);
        check("transactions list both loans", tx.size() == 2);
        check("transaction status filter Overdue finds the late loan", reports.transactions(new Filter(null, null, null, "Overdue", null), now).size() == 1);
        check("transaction filter by equipment", reports.transactions(new Filter(null, null, "EQ002", null, null), now).size() == 1);

        check("overdue report lists exactly the overdue loan", reports.overdue(all, now).size() == 1
                && reports.overdue(all, now).getRows().get(0).get(0).equals(overdueLoan.getBorrowingId()));
        borrowing.returnEquipment(overdueLoan, admin, "Good", now);
        check("after it is returned the overdue report is empty and the transaction history keeps it",
                reports.overdue(all, now).size() == 0 && reports.transactions(all, now).size() == 2);

        ReportTable mt = reports.maintenanceHistory(all);
        check("maintenance history lists the request", mt.size() == 1 && mt.getRows().get(0).get(3).equals("Cracked lens"));
        check("maintenance status filter", reports.maintenanceHistory(new Filter(null, null, null, "Cleared", null)).size() == 0
                && reports.maintenanceHistory(new Filter(null, null, null, "Pending", null)).size() == 1);

        ReportTable usage = reports.usageSummary(all, now);
        check("usage summary counts reservations and borrowings per item", usageCell(usage, "EQ002", 3).equals("1")
                && usageCell(usage, "EQ002", 4).equals("1") && usageCell(usage, "EQ001", 3).equals("1")
                && usageCell(usage, "EQ001", 4).equals("0"));
        check("usage summary lists the most-borrowed items first", usage.getRows().get(0).get(4).equals("1"));

        ReportTable csvSource = reports.reservations(all);
        String csv = csvSource.toCsv();
        check("CSV has a header line and one line per row", csv.split("\r\n").length == csvSource.size() + 1);
        check("CSV quotes every cell", csv.startsWith("\"ID\",\"Equipment ID\""));
        ReportTable tricky = new ReportTable("t", "A", "B");
        try {
            var add = ReportTable.class.getDeclaredMethod("add", String[].class);
            add.setAccessible(true);
            add.invoke(tricky, (Object) new String[] {"say \"hi\"", "a,b"});
            check("CSV escapes quotes and commas", tricky.toCsv().contains("\"say \"\"hi\"\"\",\"a,b\""));
        } catch (Exception ex) {
            check("CSV escaping test setup failed: " + ex, false);
        }
        try {
            File f = File.createTempFile("equiply-report", ".csv");
            reports.exportCsv(csvSource, f);
            String back = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            check("an exported CSV file contains the report", back.contains(a.getReservationId()) && back.startsWith("\uFEFF\"ID\""));
            f.delete();
        } catch (Exception ex) {
            check("CSV export threw: " + ex, false);
        }
        check("the text/print form lists the title, headers and a row count", csvSource.toText().contains("Reservation Records")
                && csvSource.toText().contains("3 row(s)"));
    }

    private static int count(ReportTable t, String status) {
        for (var row : t.getRows()) {
            if (row.get(0).equals(status)) return Integer.parseInt(row.get(1));
        }
        return -1;
    }

    private static String usageCell(ReportTable t, String id, int col) {
        for (var row : t.getRows()) {
            if (row.get(0).equals(id)) return row.get(col);
        }
        return "?";
    }
}
