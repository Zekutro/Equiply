package equiply.test;

import equiply.data.DataStore;
import equiply.db.ConnectionManager;
import equiply.db.DbConfig;
import equiply.db.EquipmentDao;
import equiply.model.Equipment;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static equiply.test.TestFixture.*;
import static equiply.test.TestSupport.check;
import static equiply.test.TestSupport.section;

/**
 * Tests the MySQL layer as far as the environment allows:
 *  - schema.sql defines every required table, key and constraint (static check)
 *  - offline mode / unreachable MySQL falls back to in-memory data safely
 *  - IF a MySQL server is reachable, a live insert/read/update/delete round trip
 * Live checks are skipped (and clearly reported as skipped, not passed)
 * when no MySQL server is reachable.
 */
public class DatabaseTest {

    public static void main(String[] args) {
        TestSupport.reset();
        run();
        System.exit(TestSupport.summary() == 0 ? 0 : 1);
    }

    public static void run() {
        section("MySQL schema (static check of schema.sql)");
        schema();
        section("Offline fallback");
        offline();
        section("Live MySQL round trip");
        live();
    }

    private static void schema() {
        String sql = readSchema();
        if (sql == null) {
            check("schema.sql could be found on the classpath / src folder", false);
            return;
        }
        String s = sql.toLowerCase(Locale.ROOT);
        check("users table exists with a role column", s.contains("create table if not exists users") && s.contains("role"));
        check("equipment table exists", s.contains("create table if not exists equipment"));
        check("reservations table exists", s.contains("create table if not exists reservations"));
        check("borrowing_records table exists", s.contains("create table if not exists borrowing_records"));
        check("every table has a primary key", count(s, "primary key") >= 4);
        check("foreign keys link reservations/borrowing to users and equipment", count(s, "foreign key") >= 5);
        check("indexes are declared", count(s, "key idx_") >= 8);
        check("urgency level and submission timestamp are stored for the priority queue",
                s.contains("urgency_rank") && s.contains("submitted_at"));
        check("user email is unique", s.contains("unique key uq_users_email"));
    }

    private static void offline() {
        fresh(); // tests run with -Dequiply.offline=true or without MySQL
        if (!DbConfig.isOfflineMode() && ConnectionManager.isReachable()) {
            System.out.println("INFO - MySQL reachable; offline fallback not exercised here.");
            return;
        }
        check("without MySQL the DataStore runs in memory", !ds.isPersistent());
        check("seed users are available in memory", ds.findUserByEmail("admin1@cit.edu") != null);
        check("seed equipment is available in memory", ds.findEquipmentById("EQ001") != null);
        check("in-memory writes still work", equipment.getAllEquipment().size() == 3);
    }

    private static void live() {
        if (DbConfig.isOfflineMode() || !ConnectionManager.isReachable()) {
            System.out.println("SKIPPED - no MySQL server reachable at " + DbConfig.jdbcUrl()
                    + " (live DB checks NOT run).");
            return;
        }
        EquipmentDao dao = new EquipmentDao();
        String id = "ZZ" + (System.currentTimeMillis() % 100000);
        Equipment e = new Equipment(id, "DB Test Item", "Test", 2, "Lab", "Good", "Available");
        dao.insert(e);
        boolean found = dao.findAll().stream().anyMatch(x -> x.getEquipmentId().equals(id));
        check("inserted equipment is read back from MySQL", found);
        e.setQuantity(5);
        dao.update(e);
        check("updated quantity persisted", dao.findAll().stream()
                .anyMatch(x -> x.getEquipmentId().equals(id) && x.getQuantity() == 5));
        dao.delete(id);
        check("deleted equipment is gone", dao.findAll().stream().noneMatch(x -> x.getEquipmentId().equals(id)));
    }

    private static int count(String text, String part) {
        int n = 0, i = 0;
        while ((i = text.indexOf(part, i)) != -1) { n++; i += part.length(); }
        return n;
    }

    private static String readSchema() {
        try (InputStream in = DatabaseTest.class.getResourceAsStream("/db/schema.sql")) {
            if (in != null) return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception ignored) { }
        try {
            return new String(java.nio.file.Files.readAllBytes(
                    java.nio.file.Paths.get("src/main/resources/db/schema.sql")), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            return null;
        }
    }
}
