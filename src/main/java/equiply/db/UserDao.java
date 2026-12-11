package equiply.db;

import equiply.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC data-access class for the "users" table. Every method opens its
 * own short-lived Connection (try-with-resources) and uses a
 * PreparedStatement, never string-concatenated SQL, so user input can
 * never be interpreted as SQL (prevents SQL injection).
 */
public class UserDao {

    // Reads every user row, used once at startup to populate the
    // in-memory DynamicArray<User> cache (DataStore.loadFromDatabase()).
    public List<User> findAll() {
        String sql = "SELECT user_id, name, email, password, role FROM users";
        List<User> users = new ArrayList<>();
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                users.add(map(resultSet));
            }
            return users;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to load users from the database.", ex);
        }
    }

    // Inserts a new user row. Called when a new account is registered.
    public void insert(User user) {
        String sql = "INSERT INTO users (user_id, name, email, password, role) VALUES (?, ?, ?, ?, ?)";
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, user.getUserId());
            statement.setString(2, user.getName());
            statement.setString(3, user.getEmail());
            statement.setString(4, user.getPassword());
            statement.setString(5, user.getRole());
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to save user " + user.getUserId() + " to the database.", ex);
        }
    }

    // Updates every mutable column for an existing user (looked up by
    // its primary key, user_id).
    public void update(User user) {
        String sql = "UPDATE users SET name = ?, email = ?, password = ?, role = ? WHERE user_id = ?";
        try (Connection connection = ConnectionManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, user.getName());
            statement.setString(2, user.getEmail());
            statement.setString(3, user.getPassword());
            statement.setString(4, user.getRole());
            statement.setString(5, user.getUserId());
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to update user " + user.getUserId() + " in the database.", ex);
        }
    }

    private User map(ResultSet resultSet) throws SQLException {
        return new User(
                resultSet.getString("user_id"),
                resultSet.getString("name"),
                resultSet.getString("email"),
                resultSet.getString("password"),
                resultSet.getString("role")
        );
    }
}
