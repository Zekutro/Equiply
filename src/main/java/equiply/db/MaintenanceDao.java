package equiply.db;

import equiply.model.MaintenanceRequest;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** JDBC data-access class for the "maintenance_requests" table. */
public class MaintenanceDao {

    public List<MaintenanceRequest> findAll() {
        String sql = "SELECT request_id, equipment_id, asset_id, equipment_name, reported_by_id, reported_by_name, issue, "
                + "description, reported_at, status, assigned_to_id, assigned_to_name, progress_notes, "
                + "repair_details, condition_after, completed_at, cleared_by_id, cleared_by_name, cleared_at "
                + "FROM maintenance_requests ORDER BY request_id";
        List<MaintenanceRequest> list = new ArrayList<>();
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement st = c.prepareStatement(sql);
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                MaintenanceRequest m = new MaintenanceRequest(rs.getString("equipment_id"),
                        rs.getString("equipment_name"), rs.getString("reported_by_id"),
                        rs.getString("reported_by_name"), rs.getString("issue"), rs.getString("description"),
                        rs.getTimestamp("reported_at").toLocalDateTime());
                m.setRequestId(rs.getString("request_id"));
                m.setAssetId(rs.getString("asset_id"));
                m.setStatus(rs.getString("status"));
                m.setAssignedToId(rs.getString("assigned_to_id"));
                m.setAssignedToName(rs.getString("assigned_to_name"));
                m.setProgressNotes(rs.getString("progress_notes"));
                m.setRepairDetails(rs.getString("repair_details"));
                m.setConditionAfter(rs.getString("condition_after"));
                m.setCompletedAt(toLdt(rs.getTimestamp("completed_at")));
                m.setClearedById(rs.getString("cleared_by_id"));
                m.setClearedByName(rs.getString("cleared_by_name"));
                m.setClearedAt(toLdt(rs.getTimestamp("cleared_at")));
                list.add(m);
            }
            return list;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to load maintenance requests from the database.", ex);
        }
    }

    public void insert(MaintenanceRequest m) {
        String sql = "INSERT INTO maintenance_requests (request_id, equipment_id, asset_id, equipment_name, reported_by_id, "
                + "reported_by_name, issue, description, reported_at, status, progress_notes) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement st = c.prepareStatement(sql)) {
            st.setString(1, m.getRequestId());
            st.setString(2, m.getEquipmentId());
            st.setString(3, m.getAssetId());
            st.setString(4, m.getEquipmentName());
            st.setString(5, m.getReportedById());
            st.setString(6, m.getReportedByName());
            st.setString(7, m.getIssue());
            st.setString(8, m.getDescription());
            st.setTimestamp(9, Timestamp.valueOf(m.getReportedAt()));
            st.setString(10, m.getStatus());
            st.setString(11, m.getProgressNotes());
            st.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to save maintenance request " + m.getRequestId() + ".", ex);
        }
    }

    // Every field that changes as the request moves through its life cycle.
    public void update(MaintenanceRequest m) {
        String sql = "UPDATE maintenance_requests SET status = ?, assigned_to_id = ?, assigned_to_name = ?, "
                + "progress_notes = ?, repair_details = ?, condition_after = ?, completed_at = ?, "
                + "cleared_by_id = ?, cleared_by_name = ?, cleared_at = ? WHERE request_id = ?";
        try (Connection c = ConnectionManager.getConnection();
             PreparedStatement st = c.prepareStatement(sql)) {
            st.setString(1, m.getStatus());
            st.setString(2, m.getAssignedToId());
            st.setString(3, m.getAssignedToName());
            st.setString(4, m.getProgressNotes());
            st.setString(5, m.getRepairDetails());
            st.setString(6, m.getConditionAfter());
            st.setTimestamp(7, toTs(m.getCompletedAt()));
            st.setString(8, m.getClearedById());
            st.setString(9, m.getClearedByName());
            st.setTimestamp(10, toTs(m.getClearedAt()));
            st.setString(11, m.getRequestId());
            st.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to update maintenance request " + m.getRequestId() + ".", ex);
        }
    }

    private static Timestamp toTs(LocalDateTime t) { return t == null ? null : Timestamp.valueOf(t); }
    private static LocalDateTime toLdt(Timestamp t) { return t == null ? null : t.toLocalDateTime(); }
}
