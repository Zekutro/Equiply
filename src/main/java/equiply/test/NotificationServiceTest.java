package equiply.test;

import equiply.model.BorrowingRecord;
import equiply.model.Notification;
import equiply.model.Reservation;
import equiply.service.NotificationService;

import java.time.LocalDate;
import java.util.ArrayList;

import static equiply.test.TestFixture.*;
import static equiply.test.TestSupport.check;
import static equiply.test.TestSupport.section;

/** Tests in-app notifications for reservation updates, approvals/rejections, due-soon and overdue loans. */
public class NotificationServiceTest {

    public static void main(String[] args) {
        TestSupport.reset();
        run();
        System.exit(TestSupport.summary() == 0 ? 0 : 1);
    }

    private static int countOfType(String userId, String type) {
        int n = 0;
        for (Notification x : notifications.getNotificationsFor(userId)) {
            if (x.getType().equals(type)) {
                n++;
            }
        }
        return n;
    }

    public static void run() {
        section("Reservation notifications");
        fresh();
        check("a new user has no notifications", notifications.getNotificationsFor("U001").isEmpty());
        Reservation r = reserve(student, "Projector", 5, "9:00 AM", "10:00 AM");
        check("submitting notifies the requester", countOfType("U001", NotificationService.TYPE_SUBMITTED) == 1);
        check("submitting notifies the administrator", countOfType("U003", NotificationService.TYPE_SUBMITTED) == 1);
        check("the faculty account is not notified about someone else's request", notifications.getNotificationsFor("U002").isEmpty());
        check("the requester has 1 unread notification", notifications.countUnread("U001") == 1);

        reservations.approve(r);
        check("approval notifies the requester", countOfType("U001", NotificationService.TYPE_APPROVED) == 1);

        Reservation r2 = reserve(student, "Sound System", 5, "9:00 AM", "10:00 AM");
        reservations.reject(r2);
        check("rejection notifies the requester", countOfType("U001", NotificationService.TYPE_REJECTED) == 1);

        reservations.undoLastAction();
        check("undo notifies the requester of the change", countOfType("U001", NotificationService.TYPE_UPDATE) == 1);

        reservations.cancelReservation(r);
        check("cancelling notifies the administrator", countOfType("U003", NotificationService.TYPE_UPDATE) == 1);

        section("Read / unread handling");
        ArrayList<Notification> mine = notifications.getNotificationsFor("U001");
        check("notifications are listed newest first", mine.get(0).getNotificationId().compareTo(mine.get(mine.size() - 1).getNotificationId()) > 0);
        int unreadBefore = notifications.countUnread("U001");
        notifications.markRead(mine.get(0));
        check("markRead reduces the unread count by 1", notifications.countUnread("U001") == unreadBefore - 1);
        check("a read notification is labelled Read", mine.get(0).getReadLabel().equals("Read"));
        notifications.markAllRead("U001");
        check("markAllRead clears the unread count", notifications.countUnread("U001") == 0);
        check("markAllRead for one user does not touch another user's unread count", notifications.countUnread("U003") > 0);
        notifications.markRead(null); // must not crash
        check("markRead(null) is safe", true);

        section("Checkout / return notifications");
        fresh();
        Reservation approvedRes = approved(student, "Projector", 5, "9:00 AM", "10:00 AM");
        borrowing.checkoutReservation(approvedRes);
        check("checkout notifies the borrower", countOfType("U001", NotificationService.TYPE_CHECKOUT) == 1);
        borrowing.returnEquipment(ds.getBorrowingHistoryRaw().get(0));
        check("return notifies the borrower", countOfType("U001", NotificationService.TYPE_RETURN) == 1);

        section("Upcoming-return and overdue notifications");
        fresh();
        LocalDate today = LocalDate.now();
        BorrowingRecord dueTomorrow = addLoan("EQ001", "Projector", student, 1, "Borrowed");
        BorrowingRecord dueToday = addLoan("EQ003", "Sound System", faculty, 0, "Borrowed");
        BorrowingRecord farFuture = addLoan("EQ001", "Projector", student, 5, "Borrowed");
        notifications.generateDueNotifications(today);
        check("a loan due tomorrow triggers a Due Soon alert for its borrower", countOfType("U001", NotificationService.TYPE_DUE_SOON) == 1);
        check("a loan due today triggers a Due Soon alert for its borrower", countOfType("U002", NotificationService.TYPE_DUE_SOON) == 1);
        check("a loan due in 5 days triggers nothing yet", countOfType("U001", NotificationService.TYPE_DUE_SOON) == 1);
        check("Due Soon alerts are not sent to administrators", countOfType("U003", NotificationService.TYPE_DUE_SOON) == 0);
        notifications.generateDueNotifications(today);
        notifications.generateDueNotifications(today);
        check("running the check again creates no duplicates", countOfType("U001", NotificationService.TYPE_DUE_SOON) == 1);

        fresh();
        addLoan("EQ001", "Projector", student, -2, "Borrowed");
        notifications.generateDueNotifications(today);
        check("an overdue loan alerts its borrower", countOfType("U001", NotificationService.TYPE_OVERDUE) == 1);
        check("an overdue loan alerts the administrator", countOfType("U003", NotificationService.TYPE_OVERDUE) == 1);
        check("an overdue loan does not also get a Due Soon alert", countOfType("U001", NotificationService.TYPE_DUE_SOON) == 0);
        notifications.generateDueNotifications(today);
        check("overdue alerts are not duplicated", countOfType("U001", NotificationService.TYPE_OVERDUE) == 1 && countOfType("U003", NotificationService.TYPE_OVERDUE) == 1);

        fresh();
        addLoan("EQ001", "Projector", student, -2, "Returned");
        notifications.generateDueNotifications(today);
        check("a returned loan never triggers alerts", notifications.getNotificationsFor("U001").isEmpty());

        fresh();
        addLoan("EQ001", "Projector", student, 5, "Borrowed");
        notifications.generateDueNotifications(today.plusDays(4));
        check("when the date reaches 1 day before the due date, a Due Soon alert appears", countOfType("U001", NotificationService.TYPE_DUE_SOON) == 1);
        notifications.generateDueNotifications(today.plusDays(10));
        check("once past the due date, an Overdue alert follows", countOfType("U001", NotificationService.TYPE_OVERDUE) == 1);
    }
}
