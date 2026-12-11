package equiply.db;

import equiply.model.Notification;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC data-access class for the "notifications" table. The table has a
 * UNIQUE key on (recipient_id, event_key), so even if two code paths tried
 * to store the same event for the same user, MySQL would refuse the second.
 */
public class NotificationDao {

    public List<Notification> findAll() {
        String sql = "SELECT notification_id, recipient_id, type, message, created_at, is_read, event_key "
                + "FROM notifications ORDER BY notification_id";
        List<Notification> list = new ArrayList<>();
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement st = c.prepareStatement(sql);
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                Notification n = new Notification(rs.getString("recipient_id"), rs.getString("type"),
                        rs.getString("message"), rs.getTimestamp("created_at").toLocalDateTime());
                n.setNotificationId(rs.getString("notification_id"));
                n.setRead(rs.getBoolean("is_read"));
                n.setEventKey(rs.getString("event_key"));
                list.add(n);
            }
            return list;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to load notifications from the database.", ex);
        }
    }

    public void insert(Notification n) {
        String sql = "INSERT INTO notifications (notification_id, recipient_id, type, message, created_at, is_read, event_key) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement st = c.prepareStatement(sql)) {
            st.setString(1, n.getNotificationId());
            st.setString(2, n.getRecipientId());
            st.setString(3, n.getType());
            st.setString(4, n.getMessage());
            st.setTimestamp(5, Timestamp.valueOf(n.getCreatedAt()));
            st.setBoolean(6, n.isRead());
            st.setString(7, n.getEventKey());
            st.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to save notification " + n.getNotificationId() + ".", ex);
        }
    }

    public void updateRead(Notification n) {
        String sql = "UPDATE notifications SET is_read = ? WHERE notification_id = ?";
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement st = c.prepareStatement(sql)) {
            st.setBoolean(1, n.isRead());
            st.setString(2, n.getNotificationId());
            st.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to update notification " + n.getNotificationId() + ".", ex);
        }
    }
}
