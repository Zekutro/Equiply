package equiply.db;

import equiply.model.Reservation;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import equiply.model.UrgencyChange;
import equiply.util.DateTimeUtil;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC data-access class for the "reservations" table (see
 * src/main/resources/db/schema.sql). Every method opens its own
 * short-lived Connection (try-with-resources) and uses a
 * PreparedStatement, never string-concatenated SQL.
 *
 * urgency_rank / urgency_label / submission_order / submitted_at persist
 * the exact fields the four-level priority scheduler needs (see
 * equiply.service.ReservationPriority, UrgencyClassifier, UrgencyLevel),
 * so the priority queue can be rebuilt identically after a restart
 * (DataStore.loadFromDatabase() re-adds every "Pending" row to the
 * PriorityQueue in insertion order, and the comparator re-sorts it).
 */
public class ReservationDao {

    // Reads every reservation row, used at startup to populate the
    // in-memory DynamicArray<Reservation> cache AND re-seed the pending
    // PriorityQueue/four-level queues (DataStore.loadFromDatabase()).
    public List<Reservation> findAll() {
        String sql = "SELECT reservation_id, requester_id, requester_name, requester_role, equipment_id, "
                + "equipment_name, reservation_date, start_time, return_date, end_time, purpose, status, "
                + "urgency_rank, urgency_label, submission_order, submitted_at, purpose_category, comments, "
                + "decided_by_id, decided_by_name, decided_at FROM reservations "
                + "ORDER BY submission_order";
        List<Reservation> reservations = new ArrayList<>();
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                reservations.add(map(resultSet));
            }
            return reservations;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to load reservations from the database.", ex);
        }
    }

    // Inserts a new reservation row. Called right after DataStore assigns
    // a fresh reservation_id and submission_order
    // (ReservationService.createReservation -> DataStore.addReservation).
    public void insert(Reservation r) {
        String sql = "INSERT INTO reservations (reservation_id, requester_id, requester_name, requester_role, "
                + "equipment_id, equipment_name, reservation_date, start_time, return_date, end_time, purpose, "
                + "status, urgency_rank, urgency_label, submission_order, submitted_at, purpose_category, comments) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, r.getReservationId());
            statement.setString(2, r.getRequesterId());
            statement.setString(3, r.getRequesterName());
            statement.setString(4, r.getRequesterRole());
            statement.setString(5, r.getEquipmentId());
            statement.setString(6, r.getEquipmentName());
            statement.setDate(7, Date.valueOf(r.getReservationDate()));
            statement.setTime(8, toTime(r.getStartTime()));
            statement.setDate(9, Date.valueOf(r.getReturnDate()));
            statement.setTime(10, toTime(r.getEndTime()));
            statement.setString(11, r.getPurpose());
            statement.setString(12, r.getStatus());
            statement.setInt(13, r.getPriorityRank());
            statement.setString(14, r.getUrgencyLabel());
            statement.setLong(15, r.getSubmissionOrder());
            statement.setTimestamp(16, r.getSubmittedAt() == null ? null : Timestamp.valueOf(r.getSubmittedAt()));
            statement.setString(17, r.getPurposeCategory());
            statement.setString(18, r.getComments());
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to save reservation " + r.getReservationId() + " to the database.", ex);
        }
    }

    // Updates the status plus the decision audit columns (which
    // administrator decided and when). Every lifecycle step only ever
    // changes these, never the original request details.
    public void updateStatus(Reservation r) {
        String sql = "UPDATE reservations SET status = ?, decided_by_id = ?, decided_by_name = ?, decided_at = ? "
                + "WHERE reservation_id = ?";
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, r.getStatus());
            statement.setString(2, r.getDecidedById());
            statement.setString(3, r.getDecidedByName());
            statement.setTimestamp(4, r.getDecidedAt() == null ? null : Timestamp.valueOf(r.getDecidedAt()));
            statement.setString(5, r.getReservationId());
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to update reservation " + r.getReservationId() + " in the database.", ex);
        }
    }

    // Saves an administrator's urgency correction: the new rank/label on the
    // reservation row and one audit row, in whatever transaction is open.
    public void updateUrgency(Reservation r, UrgencyChange change) {
        String update = "UPDATE reservations SET urgency_rank = ?, urgency_label = ? WHERE reservation_id = ?";
        String audit = "INSERT INTO urgency_changes (reservation_id, old_rank, new_rank, changed_by_id, "
                + "changed_by_name, reason, changed_at) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement st1 = connection.prepareStatement(update);
             PreparedStatement st2 = connection.prepareStatement(audit)) {
            st1.setInt(1, r.getPriorityRank());
            st1.setString(2, r.getUrgencyLabel());
            st1.setString(3, r.getReservationId());
            st1.executeUpdate();
            st2.setString(1, change.getReservationId());
            st2.setInt(2, change.getOldRank());
            st2.setInt(3, change.getNewRank());
            st2.setString(4, change.getChangedById());
            st2.setString(5, change.getChangedByName());
            st2.setString(6, change.getReason());
            st2.setTimestamp(7, Timestamp.valueOf(change.getChangedAt()));
                        st2.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to save the urgency change for " + r.getReservationId() + ".", ex);
        }
    }

    public List<UrgencyChange> findAllUrgencyChanges() {
        String sql = "SELECT reservation_id, old_rank, new_rank, changed_by_id, changed_by_name, reason, changed_at "
                + "FROM urgency_changes ORDER BY change_id";
        List<UrgencyChange> list = new ArrayList<>();
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                list.add(new UrgencyChange(rs.getString("reservation_id"), rs.getInt("old_rank"),
                        rs.getInt("new_rank"), rs.getString("changed_by_id"), rs.getString("changed_by_name"),
                        rs.getString("reason"), rs.getTimestamp("changed_at").toLocalDateTime()));
            }
            return list;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to load urgency changes from the database.", ex);
        }
    }

    // Times are stored in MySQL TIME columns; in memory they are "h:mm a" text.
    private static Time toTime(String text) {
        java.time.LocalTime t = DateTimeUtil.parseTime(text);
        return t == null ? null : Time.valueOf(t);
    }

    private static String fromTime(Time time) {
        return time == null ? "" : DateTimeUtil.formatTime(time.toLocalTime());
    }

    private Reservation map(ResultSet resultSet) throws SQLException {
        Reservation r = new Reservation(
                resultSet.getString("requester_name"),
                resultSet.getString("equipment_name"),
                resultSet.getDate("reservation_date").toString(),
                fromTime(resultSet.getTime("start_time")),
                resultSet.getDate("return_date").toString(),
                fromTime(resultSet.getTime("end_time")),
                resultSet.getString("purpose"),
                resultSet.getString("status")
        );
        r.setReservationId(resultSet.getString("reservation_id"));
        r.setRequesterId(resultSet.getString("requester_id"));
        r.setRequesterRole(resultSet.getString("requester_role"));
        r.setEquipmentId(resultSet.getString("equipment_id"));
        r.setPriorityRank(resultSet.getInt("urgency_rank"));
        r.setUrgencyLabel(resultSet.getString("urgency_label"));
        r.setSubmissionOrder(resultSet.getLong("submission_order"));
        r.setPurposeCategory(resultSet.getString("purpose_category"));
        r.setComments(resultSet.getString("comments"));
        r.setDecidedById(resultSet.getString("decided_by_id"));
        r.setDecidedByName(resultSet.getString("decided_by_name"));
        Timestamp decidedAt = resultSet.getTimestamp("decided_at");
        if (decidedAt != null) {
            r.setDecidedAt(decidedAt.toLocalDateTime());
        }
        Timestamp submittedAt = resultSet.getTimestamp("submitted_at");
        if (submittedAt != null) {
            r.setSubmittedAt(submittedAt.toLocalDateTime());
        }
        return r;
    }
}
