package equiply.service;

import equiply.data.DataStore;
import equiply.model.User;
import equiply.util.PasswordUtil;
import equiply.util.ValidationResult;

import java.time.LocalDateTime;
import java.util.ArrayList;

/**
 * Authentication, PBKDF2 password migration, profile editing, password recovery,
 * and administrator-controlled account management.
 */
public class UserService {

    public static final String[] VALID_ROLES = {"Student", "Faculty", "Administrator", "Maintenance"};

    private final DataStore dataStore;
    private final NotificationService notifications;

    public UserService() {
        this.dataStore = DataStore.getInstance();
        this.notifications = new NotificationService();
    }

    /**
     * Authenticates a user by email and password using O(1) HashMap lookup and PBKDF2 verification.
     * Transparently migrates legacy plain-text passwords to salted PBKDF2 hashes on successful login.
     */
    public User authenticate(String email, String plainPassword) {
        if (email == null || email.trim().isEmpty() || plainPassword == null || plainPassword.isEmpty()) {
            return null;
        }
        User user = dataStore.findUserByEmail(email.trim());
        if (user == null || !PasswordUtil.verify(plainPassword, user.getPassword())) {
            return null;
        }
        // Transparently upgrade legacy plain-text password to salted PBKDF2 hash
        if (!PasswordUtil.isHashed(user.getPassword())) {
            user.setPassword(PasswordUtil.hash(plainPassword));
            dataStore.persistUserUpdate(user, user.getEmail());
        }
        return user;
    }

    /** Updates a user's own profile (name, email, and optional password change). */
    public ValidationResult updateProfile(User user, String newName, String newEmail,
                                          String currentPassword, String newPassword) {
        if (user == null) {
            return ValidationResult.error("You must be logged in to edit your profile.");
        }
        if (newName == null || newName.trim().length() < 2) {
            return ValidationResult.error("Full name must be at least 2 characters.");
        }
        if (newEmail == null || !newEmail.trim().contains("@")) {
            return ValidationResult.error("Please enter a valid campus email address.");
        }
        String trimmedEmail = newEmail.trim();
        User existingByEmail = dataStore.findUserByEmail(trimmedEmail);
        if (existingByEmail != null && !existingByEmail.getUserId().equals(user.getUserId())) {
            return ValidationResult.error("That email address is already registered to another account.");
        }

        if (newPassword != null && !newPassword.isEmpty()) {
            if (currentPassword == null || !PasswordUtil.verify(currentPassword, user.getPassword())) {
                return ValidationResult.error("Current password is incorrect.");
            }
            if (newPassword.length() < 6) {
                return ValidationResult.error("New password must be at least 6 characters.");
            }
        }

        String oldEmail = user.getEmail();
        user.setName(newName.trim());
        user.setEmail(trimmedEmail);
        if (newPassword != null && !newPassword.isEmpty()) {
            user.setPassword(PasswordUtil.hash(newPassword));
        }
        dataStore.persistUserUpdate(user, oldEmail);
        return ValidationResult.ok("Profile updated successfully.");
    }

    /**
     * Submits a password recovery request: validates the account exists and notifies
     * all administrators (without revealing sensitive account details or plaintext passwords).
     */
    public ValidationResult requestPasswordRecovery(String email) {
        if (email == null || !email.trim().contains("@")) {
            return ValidationResult.error("Please enter your registered campus email address.");
        }
        User user = dataStore.findUserByEmail(email.trim());
        if (user != null) {
            notifications.notifyAdminsOnce(NotificationService.TYPE_UPDATE,
                    "Password recovery requested for " + user.getName() + " (" + user.getEmail()
                            + ", " + user.getUserId() + "). Use Manage Users to set a temporary password.",
                    "PW-RESET:" + user.getUserId() + "@" + LocalDateTime.now().toLocalDate());
        }
        return ValidationResult.ok("If an account exists for " + email.trim()
                + ", campus administrators have been notified to issue a password reset.");
    }

    /** Administrator-only account creation (prevents client-side privilege escalation). */
    public ValidationResult createAccount(User admin, String name, String email, String plainPassword, String role) {
        if (admin == null || !"Administrator".equals(admin.getRole())) {
            return ValidationResult.error("Only an administrator can create new user accounts.");
        }
        if (name == null || name.trim().length() < 2) {
            return ValidationResult.error("Name must be at least 2 characters.");
        }
        if (email == null || !email.trim().contains("@")) {
            return ValidationResult.error("Please enter a valid email address.");
        }
        if (dataStore.findUserByEmail(email.trim()) != null) {
            return ValidationResult.error("An account with that email already exists.");
        }
        if (plainPassword == null || plainPassword.length() < 6) {
            return ValidationResult.error("Password must be at least 6 characters.");
        }
        if (!isValidRole(role)) {
            return ValidationResult.error("Role must be Student, Faculty, Administrator, or Maintenance.");
        }
        User created = new User(null, name.trim(), email.trim(), PasswordUtil.hash(plainPassword), role);
        dataStore.addNewUser(created);
        return ValidationResult.ok("Created account " + created.getUserId() + " (" + created.getRole() + ").");
    }

    /** Administrator-only password reset for any user account. */
    public ValidationResult resetPasswordByAdmin(User admin, User target, String newTempPassword) {
        if (admin == null || !"Administrator".equals(admin.getRole())) {
            return ValidationResult.error("Only an administrator can reset user passwords.");
        }
        if (target == null) {
            return ValidationResult.error("Please select a user account first.");
        }
        if (newTempPassword == null || newTempPassword.length() < 6) {
            return ValidationResult.error("New password must be at least 6 characters.");
        }
        target.setPassword(PasswordUtil.hash(newTempPassword));
        dataStore.persistUserUpdate(target, target.getEmail());
        notifications.notifyUser(target.getUserId(), NotificationService.TYPE_UPDATE,
                "Your password was reset by administrator " + admin.getName() + ".");
        return ValidationResult.ok("Password reset for " + target.getName() + " (" + target.getEmail() + ").");
    }

    public ArrayList<User> getAllUsers() {
        return dataStore.getUsers();
    }

    private boolean isValidRole(String role) {
        if (role == null) return false;
        for (String r : VALID_ROLES) {
            if (r.equals(role)) return true;
        }
        return false;
    }
}
