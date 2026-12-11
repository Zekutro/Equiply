package equiply.controller;

import equiply.model.User;
import equiply.service.UserService;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.SessionStore;
import equiply.util.UiHelper;
import equiply.util.ValidationResult;
import javafx.fxml.FXML;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

import java.util.Optional;

public class ProfileController {

    @FXML private Label avatarLabel;
    @FXML private Label nameLabel;
    @FXML private Label userIdLabel;
    @FXML private Label roleLabel;
    @FXML private Label emailLabel;

    private final UserService userService = new UserService();

    @FXML
    public void initialize() {
        refreshDisplay();
    }

    private void refreshDisplay() {
        if (Session.currentUser != null) {
            nameLabel.setText(Session.currentUser.getName());
            userIdLabel.setText(Session.currentUser.getUserId());
            emailLabel.setText(Session.currentUser.getEmail());
            if (avatarLabel != null) {
                avatarLabel.setText(UiHelper.initials(Session.currentUser.getName()));
            }
        }
        if (Session.currentRole != null) {
            roleLabel.setText(Session.currentRole);
            UiHelper.styleBadge(roleLabel, "Administrator".equals(Session.currentRole) ? "Borrowed" : "Reserved");
        }
    }

    @FXML
    private void handleEditProfile() {
        User current = Session.currentUser;
        if (current == null) {
            return;
        }
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Edit Profile");
        dialog.setHeaderText("Update your name, email, or password");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        GuiUtil.applyStyles(dialog.getDialogPane());

        TextField nameField = new TextField(current.getName());
        nameField.setPromptText("Full Name");
        TextField emailField = new TextField(current.getEmail());
        emailField.setPromptText("Campus Email");
        PasswordField currentPass = new PasswordField();
        currentPass.setPromptText("Current password (required only to change password)");
        PasswordField newPass = new PasswordField();
        newPass.setPromptText("New password (leave blank to keep current)");

        VBox content = new VBox(8,
                new Label("Full Name"), nameField,
                new Label("Campus Email"), emailField,
                new Label("Current Password"), currentPass,
                new Label("New Password (optional)"), newPass);
        content.setPrefWidth(320);
        dialog.getDialogPane().setContent(content);

        Optional<ButtonType> response = dialog.showAndWait();
        if (response.isPresent() && response.get() == ButtonType.OK) {
            ValidationResult result = userService.updateProfile(
                    current, nameField.getText(), emailField.getText(),
                    currentPass.getText(), newPass.getText());
            GuiUtil.report(result);
            if (result.isValid()) {
                refreshDisplay();
            }
        }
    }

    @FXML
    private void handleLogout() {
        SessionStore.clear();
        Session.clear();
        SceneManager.switchTo("Login.fxml", "Login");
    }

    @FXML
    private void handleBack() {
        SceneManager.toDashboard();
    }
}
