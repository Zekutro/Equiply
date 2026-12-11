package equiply.db;

/**
 * MySQL connection settings. Reads overrides from either a Java system
 * property or an environment variable (system property wins), so the
 * database can be pointed anywhere without editing source code:
 *
 *   -Dequiply.db.host=...  / EQUIPLY_DB_HOST
 *   -Dequiply.db.port=...  / EQUIPLY_DB_PORT
 *   -Dequiply.db.name=...  / EQUIPLY_DB_NAME
 *   -Dequiply.db.user=...  / EQUIPLY_DB_USER
 *   -Dequiply.db.password= / EQUIPLY_DB_PASSWORD
 *
 * Defaults match a fresh local MySQL install with a database named
 * "equiply" created from src/main/resources/db/schema.sql.
 *
 * Setting -Dequiply.offline=true (or EQUIPLY_OFFLINE=true) skips the
 * database entirely and runs DataStore in pure in-memory mode - this is
 * what the automated test suite uses, since it cannot assume a MySQL
 * server is reachable in every environment it runs in.
 */
public class DbConfig {

    public static String host() {
        return setting("equiply.db.host", "EQUIPLY_DB_HOST", "localhost");
    }

    public static String port() {
        return setting("equiply.db.port", "EQUIPLY_DB_PORT", "3306");
    }

    public static String databaseName() {
        return setting("equiply.db.name", "EQUIPLY_DB_NAME", "equiply");
    }

    public static String user() {
        return setting("equiply.db.user", "EQUIPLY_DB_USER", "root");
    }

    public static String password() {
        return setting("equiply.db.password", "EQUIPLY_DB_PASSWORD", "");
    }

    public static String jdbcUrl() {
        return "jdbc:mysql://" + host() + ":" + port() + "/" + databaseName()
                + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
    }

    // True when the application should skip MySQL entirely and run on
    // in-memory data only (used by the automated test suite).
    public static boolean isOfflineMode() {
        return Boolean.parseBoolean(setting("equiply.offline", "EQUIPLY_OFFLINE", "false"));
    }

    private static String setting(String systemPropertyKey, String envVarKey, String defaultValue) {
        String fromProperty = System.getProperty(systemPropertyKey);
        if (fromProperty != null && !fromProperty.isEmpty()) {
            return fromProperty;
        }
        String fromEnv = System.getenv(envVarKey);
        if (fromEnv != null && !fromEnv.isEmpty()) {
            return fromEnv;
        }
        return defaultValue;
    }
}
