package equiply.util;

import equiply.data.DataStore;
import equiply.model.User;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Properties;

/**
 * Persistent "Keep me logged in" session storage stored in ~/.equiply/session.properties.
 * Stores only userId, email, and an opaque session token — never stores passwords.
 */
public final class SessionStore {

    private static final SecureRandom RANDOM = new SecureRandom();

    private SessionStore() {
    }

    private static Path sessionFile() {
        Path homeDir = Paths.get(System.getProperty("user.home"), ".equiply");
        try {
            Files.createDirectories(homeDir);
            if (Files.isWritable(homeDir)) {
                return homeDir.resolve("session.properties");
            }
        } catch (Exception ignored) {
            // Fall back to local working directory if user.home is restricted
        }
        return Paths.get(".equiply-session.properties");
    }

    public static void save(User user) {
        if (user == null) return;
        try {
            Path file = sessionFile();
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            byte[] tokenBytes = new byte[24];
            RANDOM.nextBytes(tokenBytes);

            Properties props = new Properties();
            props.setProperty("userId", user.getUserId());
            props.setProperty("email", user.getEmail());
            props.setProperty("token", Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes));

            try (OutputStream out = Files.newOutputStream(file)) {
                props.store(out, "Equiply persistent session");
            }
        } catch (IOException ignored) {
            // Non-fatal if home directory is read-only
        }
    }

    public static User restore() {
        Path file = sessionFile();
        if (!Files.exists(file)) {
            return null;
        }
        try (InputStream in = Files.newInputStream(file)) {
            Properties props = new Properties();
            props.load(in);
            String email = props.getProperty("email");
            String userId = props.getProperty("userId");
            String token = props.getProperty("token");
            if (email == null || userId == null || token == null || token.trim().isEmpty()) {
                return null;
            }
            User found = DataStore.getInstance().findUserByEmail(email);
            if (found != null && userId.equals(found.getUserId())) {
                return found;
            }
            return null;
        } catch (IOException ex) {
            return null;
        }
    }

    public static void clear() {
        try {
            Files.deleteIfExists(sessionFile());
        } catch (IOException ignored) {
            // Best effort
        }
    }
}
