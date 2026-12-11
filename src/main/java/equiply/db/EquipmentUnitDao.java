package equiply.db;

import equiply.model.EquipmentUnit;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC DAO for the equipment_units table (individual physical asset records
 * linked to their parent equipment catalog record).
 */
public class EquipmentUnitDao {

    public List<EquipmentUnit> findAll() {
        String sql = "SELECT asset_id, equipment_id, unit_number, `condition`, status, qr_code "
                + "FROM equipment_units ORDER BY equipment_id, unit_number";
        List<EquipmentUnit> results = new ArrayList<>();
        try (Connection conn = ConnectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                results.add(new EquipmentUnit(
                        rs.getString("asset_id"),
                        rs.getString("equipment_id"),
                        rs.getInt("unit_number"),
                        rs.getString("condition"),
                        rs.getString("status"),
                        rs.getString("qr_code")));
            }
            return results;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to load equipment_units.", ex);
        }
    }

    public void insert(EquipmentUnit unit) {
        String sql = "INSERT INTO equipment_units (asset_id, equipment_id, unit_number, `condition`, status, qr_code) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = ConnectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, unit.getAssetId());
            ps.setString(2, unit.getEquipmentId());
            ps.setInt(3, unit.getUnitNumber());
            ps.setString(4, unit.getCondition());
            ps.setString(5, unit.getStatus());
            ps.setString(6, unit.getQrCode());
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to insert equipment unit " + unit.getAssetId(), ex);
        }
    }

    public void update(EquipmentUnit unit) {
        String sql = "UPDATE equipment_units SET `condition` = ?, status = ?, qr_code = ? WHERE asset_id = ?";
        try (Connection conn = ConnectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, unit.getCondition());
            ps.setString(2, unit.getStatus());
            ps.setString(3, unit.getQrCode());
            ps.setString(4, unit.getAssetId());
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to update equipment unit " + unit.getAssetId(), ex);
        }
    }

    public void delete(String assetId) {
        String sql = "DELETE FROM equipment_units WHERE asset_id = ?";
        try (Connection conn = ConnectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, assetId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to delete equipment unit " + assetId, ex);
        }
    }

    public void deleteByEquipmentId(String equipmentId) {
        String sql = "DELETE FROM equipment_units WHERE equipment_id = ?";
        try (Connection conn = ConnectionManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, equipmentId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to delete units for equipment " + equipmentId, ex);
        }
    }
}
