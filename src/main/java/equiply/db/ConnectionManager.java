package equiply.db;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Opens JDBC connections to the MySQL database described by DbConfig.
 *
 * This project uses a NEW short-lived Connection per operation (try-with-
 * resources in every DAO method) rather than one long-lived shared
 * Connection, which is the simplest and safest pattern for a desktop app
 * with occasional bursts of database activity: a connection is opened,
 * used for one statement (or one small group of statements), and closed
 * immediately, so nothing is ever left open by accident.
 *
 * Requires the MySQL Connector/J driver jar on the classpath at runtime
 * (declared in pom.xml as mysql-connector-j). DriverManager auto-detects
 * it via the JDBC 4 service-provider mechanism - no Class.forName() call
 * is required with a modern connector, but attempting one defensively
 * costs nothing and helps with older connector versions.
 */
public final class ConnectionManager {

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException ignored) {
            // Fine on a modern (JDBC 4.2+) driver: DriverManager finds it
            // automatically via META-INF/services. If the driver jar is
            // missing entirely, getConnection() below will fail with a
            // clear "No suitable driver" SQLException instead.
        }
    }

    private ConnectionManager() {
    }

    // ---- Transaction support (Phase 2, Part 10) ----
    //
    // Some actions change SEVERAL tables at once (a QR checkout inserts a
    // borrowing record, updates the reservation and creates notifications).
    // They must either all happen or none. beginTransaction() opens ONE
    // connection with auto-commit off and remembers it for the current
    // thread; every DAO call made until commit()/rollback() then runs on
    // that same connection. DAO methods still close "their" connection with
    // try-with-resources, so getConnection() hands them a wrapper whose
    // close() does nothing while a transaction is open.
    private static final ThreadLocal<Connection> TRANSACTION = new ThreadLocal<>();

    public static boolean inTransaction() {
        return TRANSACTION.get() != null;
    }

    public static void beginTransaction() throws SQLException {
        Connection real = DriverManager.getConnection(DbConfig.jdbcUrl(), DbConfig.user(), DbConfig.password());
        real.setAutoCommit(false);
        TRANSACTION.set(real);
    }

    public static void commitTransaction() throws SQLException {
        Connection real = TRANSACTION.get();
        TRANSACTION.remove();
        if (real != null) {
            try {
                real.commit();
            } finally {
                real.close();
            }
        }
    }

    public static void rollbackTransaction() {
        Connection real = TRANSACTION.get();
        TRANSACTION.remove();
        if (real != null) {
            try {
                real.rollback();
            } catch (SQLException ignored) {
                // nothing more we can do; the connection is closed below
            } finally {
                try { real.close(); } catch (SQLException ignored) { }
            }
        }
    }

    // Opens a fresh connection (or, inside a transaction, returns the
    // transaction's connection). Caller closes it with try-with-resources.
    public static Connection getConnection() throws SQLException {
        Connection inTx = TRANSACTION.get();
        if (inTx != null) {
            return nonClosing(inTx);
        }
        return DriverManager.getConnection(DbConfig.jdbcUrl(), DbConfig.user(), DbConfig.password());
    }

    // A view of the transaction's connection whose close() is ignored, so the
    // DAOs' try-with-resources cannot end the transaction early.
    private static Connection nonClosing(Connection real) {
        InvocationHandler handler = (proxy, method, args) -> {
            if ("close".equals(method.getName())) {
                return null;
            }
            try {
                return method.invoke(real, args);
            } catch (InvocationTargetException ex) {
                throw ex.getCause();
            }
        };
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[] { Connection.class }, handler);
    }

    // Quick reachability check used once at startup (DataStore) to decide
    // whether to run in MySQL-backed mode or fall back to in-memory mode.
    // Never throws - returns false for any connection problem.
    public static boolean isReachable() {
        try (Connection connection = getConnection()) {
            return connection != null && !connection.isClosed();
        } catch (SQLException ex) {
            return false;
        }
    }
}
