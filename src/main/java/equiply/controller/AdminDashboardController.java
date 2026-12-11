package equiply.controller;

import equiply.data.DataStore;
import equiply.model.BorrowingRecord;
import equiply.model.Equipment;
import equiply.model.MaintenanceRequest;
import equiply.model.Reservation;
import equiply.model.User;
import equiply.service.EquipmentService;
import equiply.service.MaintenanceService;
import equiply.service.NotificationService;
import equiply.service.UserService;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.SessionStore;
import equiply.util.UiHelper;
import equiply.util.ValidationResult;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

public class AdminDashboardController {

    @FXML private Label avatarLabel;
    @FXML private Label welcomeLabel;
    @FXML private Label totalEquipmentValue;
    @FXML private Label availableEquipmentSub;
    @FXML private Label pendingRequestsValue;
    @FXML private Label reservedEquipmentSub;
    @FXML private Label borrowedValue;
    @FXML private Label overdueSub;
    @FXML private Label maintenanceValue;
    @FXML private Label openMaintSub;
    @FXML private VBox queuePreviewBox;

    private final EquipmentService equipmentService = new EquipmentService();
    private final MaintenanceService maintenanceService = new MaintenanceService();

    @FXML
    public void initialize() {
        if (Session.currentUser != null) {
            welcomeLabel.setText("Hello, " + Session.currentUser.getName());
            if (avatarLabel != null) {
                avatarLabel.setText(UiHelper.initials(Session.currentUser.getName()));
            }
        }
        new NotificationService().generateDueNotifications();
        loadLiveMetrics();
    }

    private void loadLiveMetrics() {
        List<Equipment> allEquipment = equipmentService.getAllEquipment();
        int readyEq = 0, reservedEq = 0, maintEq = 0;
        for (Equipment e : allEquipment) {
            String st = e.getAvailabilityStatus();
            if ("Ready".equals(st)) readyEq++;
            else if ("Reserved".equals(st)) reservedEq++;
            else if ("Under Maintenance".equals(st)) maintEq++;
        }

        ArrayList<Reservation> pending = DataStore.getInstance().getPendingInPriorityOrder();

        int activeBorrowed = 0, overdueCount = 0;
        for (BorrowingRecord b : DataStore.getInstance().getBorrowingHistoryRaw()) {
            String ds = b.getDisplayStatus();
            if ("Borrowed".equals(ds)) activeBorrowed++;
            else if ("Overdue".equals(ds)) {
                activeBorrowed++;
                overdueCount++;
            }
        }

        int openMaint = 0;
        for (MaintenanceRequest mr : maintenanceService.getAll()) {
            if (mr.isOpen()) openMaint++;
        }

        totalEquipmentValue.setText(String.valueOf(allEquipment.size()));
        availableEquipmentSub.setText(readyEq + " ready for use");
        pendingRequestsValue.setText(String.valueOf(pending.size()));
        reservedEquipmentSub.setText(reservedEq + " reserved");
        borrowedValue.setText(String.valueOf(activeBorrowed));
        overdueSub.setText(overdueCount + " overdue");
        maintenanceValue.setText(String.valueOf(maintEq));
        openMaintSub.setText(openMaint + " open ticket" + (openMaint == 1 ? "" : "s"));

        // Populate mobile priority queue preview cards
        queuePreviewBox.getChildren().clear();
        if (pending.isEmpty()) {
            VBox card = new VBox(UiHelper.emptyState("No pending requests", "New reservation requests will appear here in P1–P4 order."));
            card.getStyleClass().add("mobile-card");
            queuePreviewBox.getChildren().add(card);
        } else {
            int limit = Math.min(3, pending.size());
            for (int i = 0; i < limit; i++) {
                Reservation r = pending.get(i);
                queuePreviewBox.getChildren().add(buildQueueCard(r, i + 1));
            }
        }
    }

    private VBox buildQueueCard(Reservation r, int queueNo) {
        Label title = new Label(r.getEquipmentName());
        title.getStyleClass().add("card-title");
        Label badge = new Label(r.getPriorityLabel());
        UiHelper.styleBadge(badge, r.getPriorityLabel());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox top = new HBox(8, title, spacer, badge);
        top.setAlignment(Pos.CENTER_LEFT);

        Label sub = new Label("Queue #" + queueNo + "  •  " + r.getRequesterName() + "  •  " + r.getReservationDate());
        sub.getStyleClass().add("helper-label");
        sub.setWrapText(true);

        VBox card = new VBox(5, top, sub);
        card.getStyleClass().add("mobile-card-interactive");
        card.setOnMouseClicked(e -> handleReservations());
        return card;
    }

    @FXML private void handleInventory() { SceneManager.switchTo("EquipmentInventory.fxml", "Equipment Inventory"); }

    @FXML
    private void handleAddEquipment() {
        Session.editingEquipment = null;
        SceneManager.switchTo("AddEquipment.fxml", "Add Equipment");
    }

    @FXML private void handleSearch() { SceneManager.switchTo("SearchEquipment.fxml", "Search Equipment"); }
    @FXML private void handleReservations() { SceneManager.switchTo("AdminReservationRequests.fxml", "Reservation Queue"); }
    @FXML private void handleBorrowing() { SceneManager.switchTo("BorrowingRecords.fxml", "Borrowing & Returns"); }
    @FXML private void handleNotifications() { SceneManager.switchTo("Notifications.fxml", "Notifications"); }
    @FXML private void handleQrScan() { SceneManager.switchTo("QrScan.fxml", "QR Scanner"); }
    @FXML private void handleQrCodes() { SceneManager.switchTo("QrCodes.fxml", "Equipment QR Codes"); }
    @FXML private void handleMaintenance() { SceneManager.switchTo("MaintenanceRequests.fxml", "Maintenance Queue"); }
    @FXML private void handleReports() { SceneManager.switchTo("Reports.fxml", "Reports"); }
    @FXML private void handleReportDamage() { SceneManager.switchTo("MaintenanceReport.fxml", "Report Issue"); }
    @FXML private void handleProfile() { SceneManager.switchTo("Profile.fxml", "Profile"); }

    @FXML
    private void handleManageUsers() {
        UserService userService = new UserService();
        ArrayList<String> actions = new ArrayList<>();
        actions.add("Create New User Account");
        actions.add("Reset a User's Password");
        actions.add("View All Registered Accounts");
        ChoiceDialog<String> menu = new ChoiceDialog<>(actions.get(0), actions);
        menu.setTitle("User Management");
        menu.setHeaderText("Administrator Account Controls");
        menu.setContentText("Choose an action:");
        GuiUtil.applyStyles(menu.getDialogPane());

        menu.showAndWait().ifPresent(choice -> {
            if ("Create New User Account".equals(choice)) {
                openCreateUserDialog(userService);
            } else if ("Reset a User's Password".equals(choice)) {
                openResetPasswordDialog(userService);
            } else {
                StringBuilder sb = new StringBuilder("Registered EQUIPLY Accounts:\n\n");
                for (User u : userService.getAllUsers()) {
                    sb.append(u.getUserId()).append("  |  ").append(u.getName())
                      .append("  |  ").append(u.getEmail()).append("  |  ").append(u.getRole()).append('\n');
                }
                GuiUtil.info(sb.toString());
            }
        });
    }

    private void openCreateUserDialog(UserService userService) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Create User Account");
        dialog.setHeaderText("Register a new campus user");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        GuiUtil.applyStyles(dialog.getDialogPane());

        TextField nameField = new TextField();
        nameField.setPromptText("Full Name");
        TextField emailField = new TextField();
        emailField.setPromptText("campus.email@cit.edu");
        PasswordField passField = new PasswordField();
        passField.setPromptText("Temporary password (min 6 chars)");
        ComboBox<String> roleCombo = new ComboBox<>();
        roleCombo.getItems().addAll(UserService.VALID_ROLES);
        roleCombo.setValue("Student");
        roleCombo.setMaxWidth(Double.MAX_VALUE);

        VBox box = new VBox(8,
                new Label("Full Name"), nameField,
                new Label("Email"), emailField,
                new Label("Password"), passField,
                new Label("Role"), roleCombo);
        box.setPrefWidth(310);
        dialog.getDialogPane().setContent(box);

        dialog.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.OK) {
                ValidationResult res = userService.createAccount(Session.currentUser,
                        nameField.getText(), emailField.getText(), passField.getText(), roleCombo.getValue());
                GuiUtil.report(res);
            }
        });
    }

    private void openResetPasswordDialog(UserService userService) {
        ArrayList<User> users = userService.getAllUsers();
        if (users.isEmpty()) return;
        ChoiceDialog<User> pick = new ChoiceDialog<>(users.get(0), users);
        pick.setTitle("Reset User Password");
        pick.setHeaderText("Select user account to reset:");
        GuiUtil.applyStyles(pick.getDialogPane());
        pick.showAndWait().ifPresent(target -> {
            GuiUtil.ask("New Temporary Password", "Enter new password for " + target.getName() + " (min 6 chars):")
                    .ifPresent(newPass -> GuiUtil.report(
                            userService.resetPasswordByAdmin(Session.currentUser, target, newPass)));
        });
    }

    @FXML
    private void handleLogout() {
        SessionStore.clear();
        Session.clear();
        SceneManager.switchTo("Login.fxml", "Login");
    }
}
