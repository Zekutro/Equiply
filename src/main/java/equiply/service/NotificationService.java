package equiply.service;

import equiply.data.DataStore;
import equiply.model.BorrowingRecord;
import equiply.model.Notification;
import equiply.model.User;
import equiply.structures.DynamicArray;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * In-app notifications. Messages are created by the other services at the
 * moment something happens (request submitted, approved, rejected, checked
 * out, returned...). "Due soon" and "overdue" alerts depend on the
 * calendar rather than on a click, so generateDueNotifications() creates
 * them whenever a dashboard or the Notifications screen is opened.
 * (There is no background timer in this prototype.)
 */
public class NotificationService {

    public static final String TYPE_SUBMITTED = "Submitted";
    public static final String TYPE_APPROVED = "Approved";
    public static final String TYPE_REJECTED = "Rejected";
    public static final String TYPE_UPDATE = "Update";
    public static final String TYPE_CHECKOUT = "Checkout";
    public static final String TYPE_RETURN = "Return";
    public static final String TYPE_DUE_SOON = "Due Soon";
    public static final String TYPE_OVERDUE = "Overdue";
    public static final String TYPE_MAINTENANCE = "Maintenance";

    private final DataStore dataStore;

    public NotificationService() {
        this.dataStore = DataStore.getInstance();
    }

    public void notifyUser(String userId, String type, String message) {
        notifyUserOnce(userId, type, message, null);
    }

    // Creates a notification for ONE user about ONE event. When an event key is
    // given (e.g. "APPROVED:RS001@2026-11-27T10:15:30"), the same key never
    // notifies the same user twice - so a repeated click, a repeated scan or
    // re-opening a screen cannot produce duplicates. Returns true if created.
    // The notification is saved to MySQL (when active) by DataStore.
    public boolean notifyUserOnce(String userId, String type, String message, String eventKey) {
        if (userId == null) {
            return false; // e.g. old records created before user IDs were stored
        }
        if (eventKey != null && dataStore.hasNotificationFor(userId, eventKey)) {
            return false;
        }
        Notification n = new Notification(userId, type, message, LocalDateTime.now());
        n.setEventKey(eventKey);
        dataStore.addNotification(n);
        return true;
    }

    // Sends the same message to every Administrator account.
    public void notifyAdmins(String type, String message) {
        notifyRole("Administrator", type, message, null);
    }

    // Same, but de-duplicated per administrator by event key.
    public void notifyAdminsOnce(String type, String message, String eventKey) {
        notifyRole("Administrator", type, message, eventKey);
    }

    // Sends a message to every user holding a role (Administrator, Maintenance...).
    public void notifyRole(String role, String type, String message, String eventKey) {
        for (User u : dataStore.getUsersRaw()) {
            if (role.equals(u.getRole())) {
                notifyUserOnce(u.getUserId(), type, message, eventKey);
            }
        }
    }

    // The user's notifications, NEWEST first (walks the stored array backwards).
    public ArrayList<Notification> getNotificationsFor(String userId) {
        DynamicArray<Notification> mine = dataStore.getNotificationsRaw(userId);
        ArrayList<Notification> newestFirst = new ArrayList<>(mine.size());
        for (int i = mine.size() - 1; i >= 0; i--) {
            newestFirst.add(mine.get(i));
        }
        return newestFirst;
    }

    public int countUnread(String userId) {
        int unread = 0;
        for (Notification n : dataStore.getNotificationsRaw(userId)) {
            if (!n.isRead()) {
                unread++;
            }
        }
        return unread;
    }

    // Text for the dashboard button, e.g. "Notifications (3)" or just "Notifications".
    public String buttonLabelFor(String userId) {
        int unread = userId == null ? 0 : countUnread(userId);
        return unread > 0 ? "Notifications (" + unread + ")" : "Notifications";
    }

    public void markRead(Notification n) {
        if (n != null && !n.isRead()) {
            n.setRead(true);
            dataStore.persistNotificationRead(n);
        }
    }

    public void markUnread(Notification n) {
        if (n != null && n.isRead()) {
            n.setRead(false);
            dataStore.persistNotificationRead(n);
        }
    }

    public void markAllRead(String userId) {
        for (Notification n : dataStore.getNotificationsRaw(userId)) {
            markRead(n);
        }
    }

    private static ScheduledExecutorService monitorExecutor;

    /**
     * Starts a lightweight daemon scheduler that periodically checks for upcoming-return
     * and overdue loans so notifications do not depend solely on opening a screen.
     */
    public static synchronized void startBackgroundMonitor(long intervalMinutes) {
        if (monitorExecutor != null && !monitorExecutor.isShutdown()) {
            return;
        }
        long period = Math.max(1, intervalMinutes);
        monitorExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "equiply-notif-monitor");
            t.setDaemon(true);
            return t;
        });
        monitorExecutor.scheduleAtFixedRate(() -> {
            try {
                new NotificationService().generateDueNotifications();
            } catch (Exception ignored) {
                // Keep monitor resilient
            }
        }, 0, period, TimeUnit.MINUTES);
    }

    public static synchronized void stopBackgroundMonitor() {
        if (monitorExecutor != null) {
            monitorExecutor.shutdownNow();
            monitorExecutor = null;
        }
    }

    public void generateDueNotifications() {
        generateDueNotifications(LocalDateTime.now());
    }

    // Date-only overload (kept for existing callers/tests): treats "today" as the start of that day.
    public void generateDueNotifications(LocalDate today) {
        generateDueNotifications(today.atStartOfDay());
    }

    // Upcoming-return and overdue alerts, by date AND time.
    // Walks every loan once (O(B)). For each loan still out:
    //   - overdue (now is after the expected return date/time) -> alert the borrower and every administrator
    //   - due today or tomorrow -> alert the borrower
    // Each alert has an event key (e.g. "OVERDUE:BR001"); DataStore remembers
    // keys per recipient (and MySQL enforces them with a UNIQUE key), so opening a
    // screen repeatedly never creates a second alert for the same loan.
    public void generateDueNotifications(LocalDateTime now) {
        for (BorrowingRecord b : dataStore.getBorrowingHistoryRaw()) {
            if (b.isOverdueAt(now)) {
                String key = "OVERDUE:" + b.getBorrowingId();
                String text = "OVERDUE: " + b.getEquipmentName() + " borrowed by " + b.getBorrowerName()
                        + " was due on " + b.getExpectedReturn() + " " + b.getExpectedReturnTime()
                        + " (" + b.getBorrowingId() + ").";
                notifyUserOnce(b.getBorrowerId(), TYPE_OVERDUE, text, key);
                notifyAdminsOnce(TYPE_OVERDUE, text, key);
            } else if ("Borrowed".equals(b.getStatus())) {
                java.time.LocalDateTime due = b.getExpectedReturnDateTime();
                if (due != null && !due.toLocalDate().isAfter(now.toLocalDate().plusDays(1))) {
                    notifyUserOnce(b.getBorrowerId(), TYPE_DUE_SOON, "Reminder: " + b.getEquipmentName()
                            + " is due back on " + b.getExpectedReturn() + " " + b.getExpectedReturnTime()
                            + " (" + b.getBorrowingId() + ").", "DUESOON:" + b.getBorrowingId());
                }
            }
        }
    }
}
