package equiply.db;

import equiply.model.Equipment;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC data-access class for the "equipment" table (see
 * src/main/resources/db/schema.sql). Every method opens its own
 * short-lived Connection (try-with-resources) and uses a
 * PreparedStatement, never string-concatenated SQL, so user input can
 * never be interpreted as SQL (prevents SQL injection).
 *
 * NOTE: the "computed" availability fields on Equipment (availableCount,
 * reservedCount, borrowedCount, availabilityStatus) are deliberately NOT
 * persisted - they are always re-derived at runtime by
 * AvailabilityService from the reservations/borrowing_records tables, so
 * they can never drift out of sync with the records they come from (see
 * the schema's own comment on the equipment table).
 */
public class EquipmentDao {

    // Reads every equipment row, used at startup to populate the
    // in-memory DynamicArray<Equipment> cache (DataStore.loadFromDatabase()).
    public List<Equipment> findAll() {
        String sql = "SELECT equipment_id, name, category, quantity, location, `condition`, status, description, qr_code FROM equipment";
        List<Equipment> equipment = new ArrayList<>();
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                equipment.add(map(resultSet));
            }
            return equipment;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to load equipment from the database.", ex);
        }
    }

    // Inserts a new equipment row. Called right after DataStore assigns
    // a fresh equipment_id (EquipmentService.addEquipment -> DataStore.addEquipment).
    public void insert(Equipment equipment) {
        String sql = "INSERT INTO equipment (equipment_id, name, category, quantity, location, `condition`, status, description, qr_code) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bindAllColumns(statement, equipment);
            statement.setString(1, equipment.getEquipmentId());
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to save equipment " + equipment.getEquipmentId() + " to the database.", ex);
        }
    }

    // Updates every mutable column (name, category, quantity, location,
    // condition, status) for an existing equipment row, looked up by its
    // primary key, equipment_id. Called by EquipmentService.updateEquipment.
    public void update(Equipment equipment) {
        String sql = "UPDATE equipment SET name = ?, category = ?, quantity = ?, location = ?, "
                + "`condition` = ?, status = ?, description = ?, qr_code = ? WHERE equipment_id = ?";
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, equipment.getName());
            statement.setString(2, equipment.getCategory());
            statement.setInt(3, equipment.getQuantity());
            statement.setString(4, equipment.getLocation());
            statement.setString(5, equipment.getCondition());
            statement.setString(6, equipment.getStatus());
            statement.setString(7, equipment.getDescription());
            statement.setString(8, equipment.getQrCode());
            statement.setString(9, equipment.getEquipmentId());
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to update equipment " + equipment.getEquipmentId() + " in the database.", ex);
        }
    }

    // Deletes an equipment row by its primary key. Called by
    // EquipmentService.deleteEquipment, which already refuses to delete
    // equipment that has active reservations or open loans (the foreign
    // keys in borrowing_records/reservations use ON DELETE RESTRICT as a
    // second line of defense against deleting referenced equipment).
    public void delete(String equipmentId) {
        String sql = "DELETE FROM equipment WHERE equipment_id = ?";
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, equipmentId);
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to delete equipment " + equipmentId + " from the database.", ex);
        }
    }

    // Shared column binding for insert() (columns 2-7; column 1,
    // equipment_id, is bound separately since update() does not send it
    // as a value column).
    private void bindAllColumns(PreparedStatement statement, Equipment equipment) throws SQLException {
        statement.setString(2, equipment.getName());
        statement.setString(3, equipment.getCategory());
        statement.setInt(4, equipment.getQuantity());
        statement.setString(5, equipment.getLocation());
        statement.setString(6, equipment.getCondition());
        statement.setString(7, equipment.getStatus());
        statement.setString(8, equipment.getDescription());
        statement.setString(9, equipment.getQrCode());
    }

    private Equipment map(ResultSet resultSet) throws SQLException {
        Equipment e = new Equipment(
                resultSet.getString("equipment_id"),
                resultSet.getString("name"),
                resultSet.getString("category"),
                resultSet.getInt("quantity"),
                resultSet.getString("location"),
                resultSet.getString("condition"),
                resultSet.getString("status"),
                resultSet.getString("description")
        );
        e.setQrCode(resultSet.getString("qr_code"));
        return e;
    }
}
