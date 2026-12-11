package equiply.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * One in-app notification message addressed to a single user
 * (e.g. "Your reservation RS001 was approved"). Notifications are stored
 * per user in DataStore and shown on the Notifications screen.
 */
public class Notification {

    private static final DateTimeFormatter DISPLAY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private String notificationId;
    private final String recipientId;   // User.userId of the person who should see it
    private final String type;          // e.g. Approved, Rejected, Due Soon, Overdue
    private final String message;
    private final LocalDateTime createdAt;
    private boolean read;
    // Identifies the EVENT this notification reports (e.g. "APPROVED:RS001@..."), so the
    // same event never notifies the same user twice. Null for ad-hoc messages.
    private String eventKey;

    public Notification(String recipientId, String type, String message, LocalDateTime createdAt) {
        this.recipientId = recipientId;
        this.type = type;
        this.message = message;
        this.createdAt = createdAt;
        this.read = false;
    }

    public String getNotificationId() { return notificationId; }
    public void setNotificationId(String notificationId) { this.notificationId = notificationId; }

    public String getRecipientId() { return recipientId; }
    public String getType() { return type; }
    public String getMessage() { return message; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public String getEventKey() { return eventKey; }
    public void setEventKey(String eventKey) { this.eventKey = eventKey; }

    public boolean isRead() { return read; }
    public void setRead(boolean read) { this.read = read; }

    // Text getters used directly by the TableView columns.
    public String getTimestampText() { return createdAt.format(DISPLAY_FORMAT); }
    public String getReadLabel() { return read ? "Read" : "Unread"; }

    @Override
    public String toString() {
        return notificationId + " [" + type + "] " + message + " (" + getReadLabel() + ")";
    }
}
