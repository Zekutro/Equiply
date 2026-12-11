package equiply.model;

/**
 * Represents a person who can log in to Equiply.
 * The "role" field determines which dashboard the user sees after
 * logging in and selecting a role (Student, Faculty, or Administrator).
 */
public class User {

    private String userId;
    private String name;
    private String email;
    private String password;
    private String role;

    public User(String userId, String name, String email, String password, String role) {
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.password = password;
        this.role = role;
    }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    @Override
    public String toString() {
        return userId + ": " + name + " (" + role + ")";
    }
}
