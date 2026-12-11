package equiply.db;

import equiply.model.BorrowingRecord;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import equiply.util.DateTimeUtil;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC data-access class for the "borrowing_records" table (see
 * src/main/resources/db/schema.sql). Every method opens its own
 * short-lived Connection (try-with-resources) and uses a
 * PreparedStatement, never string-concatenated SQL.
 */
public class BorrowingRecordDao {

    // Reads every loan row, oldest first, used at startup to populate
    // the in-memory SinglyLinkedList<BorrowingRecord> cache
    // (DataStore.loadFromDatabase()), preserving loan history order.
    public List<BorrowingRecord> findAll() {
        String sql = "SELECT borrowing_id, equipment_id, asset_id, equipment_name, borrower_id, borrower_name, "
                + "reservation_id, date_borrowed, expected_return, date_returned, status, expected_return_time, "
                + "checked_out_at, checked_out_by_id, checked_out_by_name, returned_at, returned_by_id, "
                + "returned_by_name, return_condition FROM borrowing_records ORDER BY borrowing_id";
        List<BorrowingRecord> records = new ArrayList<>();
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                records.add(map(resultSet));
            }
            return records;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to load borrowing records from the database.", ex);
        }
    }

    // Inserts a new loan row. Called right after DataStore assigns a
    // fresh borrowing_id (BorrowingService.borrowEquipment /
    // checkoutReservation -> DataStore.addBorrowingRecord).
    public void insert(BorrowingRecord b) {
        String sql = "INSERT INTO borrowing_records (borrowing_id, equipment_id, asset_id, equipment_name, borrower_id, "
                + "borrower_name, reservation_id, date_borrowed, expected_return, date_returned, status, "
                + "expected_return_time, checked_out_at, checked_out_by_id, checked_out_by_name) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, b.getBorrowingId());
            statement.setString(2, b.getEquipmentId());
            statement.setString(3, b.getAssetId());
            statement.setString(4, b.getEquipmentName());
            statement.setString(5, b.getBorrowerId());
            statement.setString(6, b.getBorrowerName());
            statement.setString(7, b.getReservationId());
            statement.setDate(8, Date.valueOf(b.getDateBorrowed()));
            statement.setDate(9, Date.valueOf(b.getExpectedReturn()));
            statement.setDate(10, b.getDateReturned() == null ? null : Date.valueOf(b.getDateReturned()));
            statement.setString(11, b.getStatus());
            java.time.LocalTime due = DateTimeUtil.parseTime(b.getExpectedReturnTime());
            statement.setTime(12, due == null ? null : Time.valueOf(due));
            statement.setTimestamp(13, ts(b.getCheckedOutAt()));
            statement.setString(14, b.getCheckedOutById());
            statement.setString(15, b.getCheckedOutByName());
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to save borrowing record " + b.getBorrowingId() + " to the database.", ex);
        }
    }

    // Updates the status and the date-returned column. The only thing
    // that ever changes after a loan is created is a "Borrowed" ->
    // "Returned" transition and the date it happened on
    // (BorrowingService.returnEquipment).
    public void updateReturn(BorrowingRecord b) {
        String sql = "UPDATE borrowing_records SET status = ?, date_returned = ?, returned_at = ?, returned_by_id = ?, "
                + "returned_by_name = ?, return_condition = ? WHERE borrowing_id = ?";
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, b.getStatus());
            statement.setDate(2, b.getDateReturned() == null ? null : Date.valueOf(b.getDateReturned()));
            statement.setTimestamp(3, ts(b.getReturnedAt()));
            statement.setString(4, b.getReturnedById());
            statement.setString(5, b.getReturnedByName());
            statement.setString(6, b.getReturnCondition());
            statement.setString(7, b.getBorrowingId());
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to update borrowing record " + b.getBorrowingId() + " in the database.", ex);
        }
    }

    private static Timestamp ts(LocalDateTime t) {
        return t == null ? null : Timestamp.valueOf(t);
    }

    private static LocalDateTime ldt(Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }

    private BorrowingRecord map(ResultSet resultSet) throws SQLException {
        BorrowingRecord b = new BorrowingRecord(
                resultSet.getString("equipment_name"),
                resultSet.getString("borrower_name"),
                resultSet.getDate("date_borrowed").toString(),
                resultSet.getDate("expected_return").toString(),
                resultSet.getString("status")
        );
        b.setBorrowingId(resultSet.getString("borrowing_id"));
        b.setEquipmentId(resultSet.getString("equipment_id"));
        b.setAssetId(resultSet.getString("asset_id"));
        b.setBorrowerId(resultSet.getString("borrower_id"));
        b.setReservationId(resultSet.getString("reservation_id"));
        java.sql.Date dateReturned = resultSet.getDate("date_returned");
        if (dateReturned != null) {
            b.setDateReturned(dateReturned.toString());
        }
        Time due = resultSet.getTime("expected_return_time");
        if (due != null) {
            b.setExpectedReturnTime(DateTimeUtil.formatTime(due.toLocalTime()));
        }
        b.setCheckedOutAt(ldt(resultSet.getTimestamp("checked_out_at")));
        b.setCheckedOutById(resultSet.getString("checked_out_by_id"));
        b.setCheckedOutByName(resultSet.getString("checked_out_by_name"));
        b.setReturnedAt(ldt(resultSet.getTimestamp("returned_at")));
        b.setReturnedById(resultSet.getString("returned_by_id"));
        b.setReturnedByName(resultSet.getString("returned_by_name"));
        b.setReturnCondition(resultSet.getString("return_condition"));
        return b;
    }
}
