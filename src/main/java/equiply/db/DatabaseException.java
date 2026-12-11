package equiply.db;

/**
 * Unchecked wrapper around java.sql.SQLException. The DAO/service layers
 * throw this instead of declaring "throws SQLException" everywhere,
 * which would force every controller to deal with checked-exception
 * plumbing for a problem (a database error) they usually cannot recover
 * from on the spot - the GUI layer catches this and shows a plain error
 * message instead of crashing.
 */
public class DatabaseException extends RuntimeException {

    public DatabaseException(String message, Throwable cause) {
        super(message, cause);
    }

    public DatabaseException(String message) {
        super(message);
    }
}
