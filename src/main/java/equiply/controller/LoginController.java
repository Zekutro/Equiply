package equiply.controller;

import equiply.model.User;
import equiply.service.UserService;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.SessionStore;
import equiply.util.UiHelper;
import equiply.util.ValidationResult;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

import java.util.Optional;

public class LoginController {

    @FXML private VBox brandLogoContainer;
    @FXML private TextField emailField;
    @FXML private PasswordField passwordField;
    @FXML private TextField visiblePasswordField;
    @FXML private Button togglePasswordBtn;
    @FXML private CheckBox keepLoggedInCheck;
    @FXML private Label errorLabel;

    private final UserService userService = new UserService();
    private boolean passwordVisible = false;

    @FXML
    public void initialize() {
        if (brandLogoContainer != null) {
            brandLogoContainer.getChildren().setAll(UiHelper.createBrandLockup(1.25, 30));
        }
        if (visiblePasswordField != null && passwordField != null) {
            visiblePasswordField.textProperty().bindBidirectional(passwordField.textProperty());
        }
    }

    @FXML
    private void handleTogglePassword() {
        passwordVisible = !passwordVisible;
        visiblePasswordField.setVisible(passwordVisible);
        visiblePasswordField.setManaged(passwordVisible);
        passwordField.setVisible(!passwordVisible);
        passwordField.setManaged(!passwordVisible);
        togglePasswordBtn.setText(passwordVisible ? "Hide" : "Show");
    }

    @FXML
    private void handleForgotPassword() {
        Optional<String> emailOpt = GuiUtil.ask("Password Recovery",
                "Enter your registered campus email address:");
        emailOpt.ifPresent(email -> {
            ValidationResult result = userService.requestPasswordRecovery(email);
            GuiUtil.report(result);
        });
    }

    @FXML
    private void handleLogin() {
        String email = emailField.getText() == null ? "" : emailField.getText().trim();
        String password = passwordField.getText() == null ? "" : passwordField.getText();

        if (email.isEmpty() || password.isEmpty()) {
            showError("Please enter both your email address and password.");
            return;
        }

        User matchedUser = userService.authenticate(email, password);
        if (matchedUser == null) {
            showError("Invalid email or password. Please check your credentials and try again.");
            return;
        }

        showError("");
        Session.currentUser = matchedUser;
        Session.currentRole = matchedUser.getRole();
        if (keepLoggedInCheck != null && keepLoggedInCheck.isSelected()) {
            SessionStore.save(matchedUser);
        } else {
            SessionStore.clear();
        }
        SceneManager.toDashboard();
    }

    private void showError(String message) {
        boolean hasError = message != null && !message.isEmpty();
        errorLabel.setText(hasError ? message : "");
        errorLabel.setVisible(hasError);
        errorLabel.setManaged(hasError);
    }

    @FXML private void fillStudent() { fillDemo("student1@cit.edu", "pass123"); }
    @FXML private void fillFaculty() { fillDemo("faculty1@cit.edu", "pass123"); }
    @FXML private void fillAdmin() { fillDemo("admin1@cit.edu", "pass123"); }
    @FXML private void fillMaintenance() { fillDemo("maintenance1@cit.edu", "pass123"); }

    private void fillDemo(String email, String pass) {
        emailField.setText(email);
        passwordField.setText(pass);
        showError("");
    }

    @FXML
    private void handleExit() {
        Platform.exit();
    }
}
