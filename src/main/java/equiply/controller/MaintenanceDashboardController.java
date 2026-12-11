package equiply.controller;

import equiply.model.MaintenanceRequest;
import equiply.service.MaintenanceService;
import equiply.service.NotificationService;
import equiply.util.DateTimeUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.UiHelper;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

public class MaintenanceDashboardController {

    @FXML private Label avatarLabel;
    @FXML private Label welcomeLabel;
    @FXML private Label requiringMaintValue;
    @FXML private Label activeWorkValue;
    @FXML private Label awaitingClearanceValue;
    @FXML private Label clearedCountValue;
    @FXML private VBox ticketsFeedBox;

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
        loadMaintenanceMetrics();
    }

    private void loadMaintenanceMetrics() {
        List<MaintenanceRequest> all = maintenanceService.getAll();
        List<MaintenanceRequest> mineOrPending = maintenanceService.getAssignedOrPendingFor(Session.currentUser);

        int openCount = 0, activeCount = 0, awaitingClearance = 0, clearedCount = 0;
        for (MaintenanceRequest r : all) {
            String st = r.getStatus();
            if (r.isOpen()) openCount++;
            if ("Assigned".equals(st) || "In Progress".equals(st)) activeCount++;
            else if ("Completed".equals(st)) awaitingClearance++;
            else if ("Cleared".equals(st)) clearedCount++;
        }

        ArrayList<MaintenanceRequest> openList = new ArrayList<>();
        for (MaintenanceRequest r : mineOrPending) {
            if (r.isOpen()) openList.add(r);
        }

        requiringMaintValue.setText(String.valueOf(openCount));
        activeWorkValue.setText(String.valueOf(activeCount));
        awaitingClearanceValue.setText(String.valueOf(awaitingClearance));
        clearedCountValue.setText(String.valueOf(clearedCount));

        ticketsFeedBox.getChildren().clear();
        if (openList.isEmpty()) {
            VBox empty = new VBox(UiHelper.emptyState(
                    "All caught up — no open tickets",
                    "Reported equipment issues will appear here automatically."));
            empty.getStyleClass().add("mobile-card");
            ticketsFeedBox.getChildren().add(empty);
        } else {
            for (MaintenanceRequest r : openList) {
                ticketsFeedBox.getChildren().add(buildTicketCard(r));
            }
        }
    }

    private VBox buildTicketCard(MaintenanceRequest r) {
        Label equip = new Label(r.getEquipmentName() + " (" + r.getEquipmentId() + ")");
        equip.getStyleClass().add("card-title");
        Label badge = new Label(r.getStatus());
        UiHelper.styleBadge(badge, r.getStatus());
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox head = new HBox(8, equip, sp, badge);
        head.setAlignment(Pos.CENTER_LEFT);

        Label issueLbl = new Label("Issue: " + r.getIssue());
        issueLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #334155;");
        issueLbl.setWrapText(true);

        Label descLbl = new Label(r.getDescription() == null || r.getDescription().isEmpty()
                ? "No additional details." : r.getDescription());
        descLbl.getStyleClass().add("helper-label");
        descLbl.setWrapText(true);

        String when = r.getReportedAt() == null ? "" : "  •  " + DateTimeUtil.formatDateTime(r.getReportedAt());
        Label meta = new Label("Reported by " + r.getReportedByName() + when);
        meta.getStyleClass().add("helper-label");
        meta.setWrapText(true);

        Button repairBtn = new Button("REPAIR / MANAGE");
        repairBtn.getStyleClass().addAll("primary-button", "pill-button");
        repairBtn.setMaxWidth(Double.MAX_VALUE);
        repairBtn.setOnAction(e -> handleRequests());

        VBox card = new VBox(8, head, issueLbl, descLbl, meta, repairBtn);
        card.getStyleClass().add("mobile-card");
        return card;
    }

    @FXML private void handleRequests() { SceneManager.switchTo("MaintenanceRequests.fxml", "Maintenance Queue"); }
    @FXML private void handleReportDamage() { SceneManager.switchTo("MaintenanceReport.fxml", "Report Issue"); }
    @FXML private void handleSearch() { SceneManager.switchTo("SearchEquipment.fxml", "Search Equipment"); }
    @FXML private void handleNotifications() { SceneManager.switchTo("Notifications.fxml", "Notifications"); }
    @FXML private void handleProfile() { SceneManager.switchTo("Profile.fxml", "Profile"); }

    @FXML
    private void handleLogout() {
        Session.clear();
        SceneManager.switchTo("Login.fxml", "Login");
    }
}
