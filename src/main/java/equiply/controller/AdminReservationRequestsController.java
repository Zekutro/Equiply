package equiply.controller;

import equiply.data.DataStore;
import equiply.model.Reservation;
import equiply.model.UrgencyChange;
import equiply.service.ReservationService;
import equiply.service.UrgencyLevel;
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
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.Optional;

public class AdminReservationRequestsController {

    @FXML private CheckBox pendingOnlyCheck;
    @FXML private Label queueCountLabel;
    @FXML private VBox queueCardsBox;

    private final ReservationService reservationService = new ReservationService();

    @FXML
    public void initialize() {
        pendingOnlyCheck.setSelected(true);
        pendingOnlyCheck.selectedProperty().addListener((obs, o, n) -> refreshQueue());
        refreshQueue();
    }

    private void refreshQueue() {
        DataStore dataStore = DataStore.getInstance();
        ArrayList<Reservation> pending = dataStore.getPendingInPriorityOrder();
        queueCountLabel.setText(pending.size() + " pending");

        ArrayList<Reservation> rows = new ArrayList<>(pending);
        if (!pendingOnlyCheck.isSelected()) {
            for (Reservation r : dataStore.getReservationsRaw()) {
                if (!"Pending".equals(r.getStatus())) {
                    rows.add(r);
                }
            }
        }

        queueCardsBox.getChildren().clear();
        if (rows.isEmpty()) {
            VBox empty = new VBox(UiHelper.emptyState(
                    "No pending reservation requests",
                    "Uncheck \"Pending only\" to view past approved, rejected, or cancelled requests."));
            empty.getStyleClass().add("mobile-card");
            queueCardsBox.getChildren().add(empty);
            return;
        }

        int queueIndex = 1;
        for (Reservation r : rows) {
            boolean isPending = "Pending".equals(r.getStatus());
            queueCardsBox.getChildren().add(buildQueueCard(r, isPending ? queueIndex++ : -1));
        }
    }

    private VBox buildQueueCard(Reservation r, int queueNo) {
        Label equip = new Label(r.getEquipmentName());
        equip.getStyleClass().add("card-title");
        equip.setWrapText(true);
        Label status = new Label(r.getStatus());
        UiHelper.styleBadge(status, r.getStatus());
        status.setMinWidth(Region.USE_PREF_SIZE);
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox top = new HBox(8, equip, sp, status);
        top.setAlignment(Pos.CENTER_LEFT);

        Label prio = new Label(r.getPriorityLabel());
        UiHelper.styleBadge(prio, r.getPriorityLabel());
        String qPrefix = queueNo > 0 ? "Queue #" + queueNo + " • " : "";
        Label who = new Label(qPrefix + r.getRequesterName() + " (" + r.getReservationId() + ")");
        who.getStyleClass().add("helper-label");
        who.setWrapText(true);
        HBox metaRow = new HBox(8, prio, who);
        metaRow.setAlignment(Pos.CENTER_LEFT);

        Label schedule = new Label("Pick-up: " + r.getReservationDate() + " " + r.getStartTime()
                + "  ->  " + r.getReturnDate() + " " + r.getEndTime()
                + "\nPurpose: " + r.getPurpose());
        schedule.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #334155;");
        schedule.setWrapText(true);

        HBox actions = new HBox(6);
        actions.setAlignment(Pos.CENTER_RIGHT);

        if ("Pending".equals(r.getStatus())) {
            Button approveBtn = new Button("Approve");
            approveBtn.getStyleClass().addAll("success-button", "btn-compact");
            approveBtn.setOnAction(e -> report(reservationService.approve(r, Session.currentUser)));

            Button rejectBtn = new Button("Reject");
            rejectBtn.getStyleClass().addAll("danger-button", "btn-compact");
            rejectBtn.setOnAction(e -> {
                if (GuiUtil.confirm("Reject Request", "Reject " + r.getReservationId() + "?",
                        "Requester: " + r.getRequesterName() + "\nEquipment: " + r.getEquipmentName())) {
                    report(reservationService.reject(r, Session.currentUser));
                }
            });

            Button urgencyBtn = new Button("Urgency");
            urgencyBtn.getStyleClass().addAll("warning-button", "btn-compact");
            urgencyBtn.setOnAction(e -> promptUrgencyOverride(r));

            actions.getChildren().addAll(approveBtn, rejectBtn, urgencyBtn);
        }

        Button detailsBtn = new Button("Receipt");
        detailsBtn.getStyleClass().addAll("secondary-button", "btn-compact");
        detailsBtn.setOnAction(e -> showFullDetails(r));
        actions.getChildren().add(detailsBtn);

        VBox card = new VBox(7, top, metaRow, schedule, actions);
        card.getStyleClass().add("mobile-card");
        return card;
    }

    private void showFullDetails(Reservation r) {
        StringBuilder sb = new StringBuilder();
        sb.append(reservationService.getReceiptText(r)).append('\n');
        for (UrgencyChange change : DataStore.getInstance().getUrgencyChanges()) {
            if (change.getReservationId().equals(r.getReservationId())) {
                sb.append("Urgency corrected: P").append(change.getOldRank())
                        .append(" -> P").append(change.getNewRank())
                        .append(" by ").append(change.getChangedByName())
                        .append(" (").append(change.getReason()).append(")\n");
            }
        }
        GuiUtil.showPrintableText("Request Details - " + r.getReservationId(),
                sb.toString(), r.getReservationId() + "-receipt.txt");
    }

    private void promptUrgencyOverride(Reservation r) {
        ArrayList<String> levels = new ArrayList<>();
        for (UrgencyLevel l : UrgencyLevel.values()) {
            levels.add(l.getDisplayName());
        }
        ChoiceDialog<String> levelDialog = new ChoiceDialog<>(levels.get(0), levels);
        levelDialog.setTitle("Override Urgency");
        levelDialog.setHeaderText("Select new urgency for " + r.getReservationId());
        levelDialog.setContentText("Priority:");
        GuiUtil.applyStyles(levelDialog.getDialogPane());
        Optional<String> picked = levelDialog.showAndWait();
        if (!picked.isPresent()) return;

        Optional<String> reason = GuiUtil.ask("Reason Required", "Enter reason for urgency correction:");
        if (!reason.isPresent()) return;

        int newRank = Integer.parseInt(picked.get().substring(1, 2));
        report(reservationService.overrideUrgency(r, newRank, Session.currentUser, reason.get()));
    }

    private void report(ValidationResult result) {
        GuiUtil.report(result);
        refreshQueue();
    }

    @FXML
    private void handleProcessNext() {
        report(reservationService.processNextRequest(Session.currentUser));
    }

    @FXML
    private void handleUndo() {
        report(reservationService.undoLastAction());
    }

    @FXML private void handleBack() { SceneManager.toDashboard(); }
}
