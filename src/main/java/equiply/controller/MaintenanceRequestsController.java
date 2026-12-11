package equiply.controller;

import equiply.data.DataStore;
import equiply.model.MaintenanceRequest;
import equiply.model.User;
import equiply.service.MaintenanceService;
import equiply.util.DateTimeUtil;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.UiHelper;
import equiply.util.ValidationResult;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class MaintenanceRequestsController {

    @FXML private CheckBox openOnlyCheck;
    @FXML private Label countLabel;
    @FXML private Label messageLabel;
    @FXML private VBox ticketsCardsBox;

    private final MaintenanceService service = new MaintenanceService();

    @FXML
    public void initialize() {
        reload();
    }

    private boolean isAdmin() {
        return Session.currentUser != null && "Administrator".equals(Session.currentUser.getRole());
    }

    private void reload() {
        List<MaintenanceRequest> source = isAdmin()
                ? service.getAll() : service.getAssignedOrPendingFor(Session.currentUser);
        List<MaintenanceRequest> shown = new ArrayList<>();
        for (MaintenanceRequest r : source) {
            if (!openOnlyCheck.isSelected() || r.isOpen()) {
                shown.add(r);
            }
        }
        countLabel.setText(shown.size() + " ticket" + (shown.size() == 1 ? "" : "s"));

        ticketsCardsBox.getChildren().clear();
        if (shown.isEmpty()) {
            VBox empty = new VBox(UiHelper.emptyState(
                    "No maintenance tickets",
                    "Uncheck \"Open tickets only\" to view cleared maintenance history."));
            empty.getStyleClass().add("mobile-card");
            ticketsCardsBox.getChildren().add(empty);
            return;
        }
        for (MaintenanceRequest r : shown) {
            ticketsCardsBox.getChildren().add(buildTicketCard(r));
        }
    }

    private VBox buildTicketCard(MaintenanceRequest r) {
        String idTag = r.getAssetId() != null ? r.getAssetId() : r.getEquipmentId();
        Label equip = new Label(r.getEquipmentName() + " (" + idTag + ")");
        equip.getStyleClass().add("card-title");
        equip.setWrapText(true);
        Label badge = new Label(r.getStatus());
        UiHelper.styleBadge(badge, r.getStatus());
        badge.setMinWidth(Region.USE_PREF_SIZE);
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox top = new HBox(8, equip, sp, badge);
        top.setAlignment(Pos.CENTER_LEFT);

        Label issue = new Label(r.getRequestId() + "  •  " + r.getIssue());
        issue.setStyle("-fx-font-weight: bold; -fx-font-size: 12px; -fx-text-fill: #334155;");
        issue.setWrapText(true);

        String assigned = r.getAssignedToName() == null ? "Unassigned" : r.getAssignedToName();
        String when = r.getReportedAt() == null ? "" : " • " + DateTimeUtil.formatDateTime(r.getReportedAt());
        Label meta = new Label("Tech: " + assigned + when);
        meta.getStyleClass().add("helper-label");
        meta.setWrapText(true);

        FlowPane actions = new FlowPane(6, 6);
        actions.setAlignment(Pos.CENTER_RIGHT);

        if (isAdmin() && r.isOpen()) {
            Button assignBtn = new Button("Assign");
            assignBtn.getStyleClass().addAll("secondary-button", "btn-compact");
            assignBtn.setOnAction(e -> assignTechnician(r));
            actions.getChildren().add(assignBtn);
        }
        if (r.isOpen()) {
            Button startBtn = new Button("Start");
            startBtn.getStyleClass().addAll("accent-button", "btn-compact");
            startBtn.setOnAction(e -> finish(service.startWork(r, Session.currentUser)));

            Button progBtn = new Button("Progress");
            progBtn.getStyleClass().addAll("secondary-button", "btn-compact");
            progBtn.setOnAction(e -> addProgress(r));

            Button compBtn = new Button("Complete");
            compBtn.getStyleClass().addAll("primary-button", "btn-compact");
            compBtn.setOnAction(e -> completeRepair(r));

            Button clearBtn = new Button("Clear");
            clearBtn.getStyleClass().addAll("success-button", "btn-compact");
            clearBtn.setOnAction(e -> finish(service.clearForUse(r, Session.currentUser)));

            actions.getChildren().addAll(startBtn, progBtn, compBtn, clearBtn);
        }

        Button detailsBtn = new Button("Log");
        detailsBtn.getStyleClass().addAll("secondary-button", "btn-compact");
        detailsBtn.setOnAction(e -> showDetails(r));
        actions.getChildren().add(detailsBtn);

        VBox card = new VBox(7, top, issue, meta, actions);
        card.getStyleClass().add("mobile-card");
        return card;
    }

    private void showDetails(MaintenanceRequest r) {
        StringBuilder sb = new StringBuilder();
        sb.append("Ticket: ").append(r.getRequestId()).append(" (").append(r.getStatus()).append(")\n");
        sb.append("Equipment: ").append(r.getEquipmentId()).append(" - ").append(r.getEquipmentName()).append('\n');
        sb.append("Reported by: ").append(r.getReportedByName()).append('\n');
        sb.append("Issue: ").append(r.getIssue()).append('\n');
        sb.append("Description: ").append(r.getDescription()).append('\n');
        sb.append("Assigned to: ").append(r.getAssignedToName() == null ? "(unassigned)" : r.getAssignedToName()).append('\n');
        sb.append("Progress notes:\n").append(r.getProgressNotes() == null || r.getProgressNotes().isEmpty() ? "  (none)" : r.getProgressNotes()).append('\n');
        if (r.getRepairDetails() != null) {
            sb.append("Repair details: ").append(r.getRepairDetails()).append('\n');
            sb.append("Condition after: ").append(r.getConditionAfter()).append('\n');
        }
        if (r.getClearedByName() != null) {
            sb.append("Cleared by ").append(r.getClearedByName()).append(" on ")
              .append(DateTimeUtil.formatDateTime(r.getClearedAt())).append('\n');
        }
        GuiUtil.info(sb.toString());
    }

    private void finish(ValidationResult result) {
        if (result.isValid()) {
            showError("");
            if (!result.getMessage().isEmpty()) GuiUtil.info(result.getMessage());
        } else {
            showError(result.getMessage());
        }
        reload();
    }

    private void showError(String msg) {
        boolean has = msg != null && !msg.isEmpty();
        messageLabel.setText(has ? msg : "");
        messageLabel.setVisible(has);
        messageLabel.setManaged(has);
    }

    private void assignTechnician(MaintenanceRequest r) {
        List<String> choices = new ArrayList<>();
        List<User> staff = new ArrayList<>();
        for (User u : DataStore.getInstance().getUsers()) {
            if (MaintenanceService.isStaff(u) && "Maintenance".equals(u.getRole())) {
                choices.add(u.getUserId() + " - " + u.getName());
                staff.add(u);
            }
        }
        if (choices.isEmpty()) {
            showError("There are no maintenance personnel accounts.");
            return;
        }
        ChoiceDialog<String> dialog = new ChoiceDialog<>(choices.get(0), choices);
        dialog.setTitle("Assign Technician");
        dialog.setHeaderText("Assign " + r.getRequestId() + " to:");
        GuiUtil.applyStyles(dialog.getDialogPane());
        Optional<String> picked = dialog.showAndWait();
        picked.ifPresent(p -> finish(service.assign(r, staff.get(choices.indexOf(p)), Session.currentUser)));
    }

    private void addProgress(MaintenanceRequest r) {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("Progress Note");
        dialog.setHeaderText("Progress update for " + r.getRequestId());
        dialog.setContentText("Note:");
        GuiUtil.applyStyles(dialog.getDialogPane());
        dialog.showAndWait().ifPresent(note -> finish(service.addProgress(r, Session.currentUser, note)));
    }

    private void completeRepair(MaintenanceRequest r) {
        TextInputDialog details = new TextInputDialog();
        details.setTitle("Complete Repair");
        details.setHeaderText("Repair summary for " + r.getRequestId());
        details.setContentText("Details:");
        GuiUtil.applyStyles(details.getDialogPane());
        Optional<String> text = details.showAndWait();
        if (!text.isPresent()) return;

        ChoiceDialog<String> cond = new ChoiceDialog<>(MaintenanceService.CONDITIONS_AFTER[0], MaintenanceService.CONDITIONS_AFTER);
        cond.setTitle("Post-Repair Condition");
        cond.setHeaderText("Equipment condition after repair:");
        GuiUtil.applyStyles(cond.getDialogPane());
        cond.showAndWait().ifPresent(after -> finish(service.complete(r, Session.currentUser, text.get(), after)));
    }

    @FXML private void handleFilter() { reload(); }
    @FXML private void handleBack() { SceneManager.toDashboard(); }
}
