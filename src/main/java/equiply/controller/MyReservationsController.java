package equiply.controller;

import equiply.data.DataStore;
import equiply.model.Reservation;
import equiply.service.ReservationService;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.UiHelper;
import equiply.util.ValidationResult;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.Collections;

public class MyReservationsController {

    @FXML private Label summaryLabel;
    @FXML private VBox cardsBox;

    private final ReservationService reservationService = new ReservationService();

    @FXML
    public void initialize() {
        loadReservations();
    }

    private void loadReservations() {
        ArrayList<Reservation> mine = new ArrayList<>();
        String myId = Session.currentUser != null ? Session.currentUser.getUserId() : "";
        int pending = 0, approved = 0;
        for (Reservation r : DataStore.getInstance().getReservationsRaw()) {
            if (myId.equals(r.getRequesterId())) {
                mine.add(r);
                if ("Pending".equals(r.getStatus())) pending++;
                else if ("Approved".equals(r.getStatus())) approved++;
            }
        }
        Collections.reverse(mine);
        summaryLabel.setText(mine.size() + " total  •  " + pending + " pending  •  " + approved + " approved");

        cardsBox.getChildren().clear();
        if (mine.isEmpty()) {
            VBox empty = new VBox(UiHelper.emptyState(
                    "No reservations yet",
                    "Tap \"+ New\" to submit an equipment reservation request."));
            empty.getStyleClass().add("mobile-card");
            cardsBox.getChildren().add(empty);
            return;
        }
        for (Reservation r : mine) {
            cardsBox.getChildren().add(buildCard(r));
        }
    }

    private VBox buildCard(Reservation r) {
        Label title = new Label(r.getEquipmentName());
        title.getStyleClass().add("card-title");
        title.setWrapText(true);
        Label status = new Label(r.getStatus());
        UiHelper.styleBadge(status, r.getStatus());
        status.setMinWidth(Region.USE_PREF_SIZE);
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox top = new HBox(8, title, sp, status);
        top.setAlignment(Pos.CENTER_LEFT);

        Label prio = new Label(r.getPriorityLabel());
        UiHelper.styleBadge(prio, r.getPriorityLabel());
        Label ref = new Label(r.getReservationId() + " • " + r.getPurpose());
        ref.getStyleClass().add("helper-label");
        ref.setWrapText(true);
        HBox badges = new HBox(8, prio, ref);
        badges.setAlignment(Pos.CENTER_LEFT);

        Label dates = new Label("Pick-up: " + r.getReservationDate() + " " + r.getStartTime()
                + "\nReturn:  " + r.getReturnDate() + " " + r.getEndTime());
        dates.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #334155;");

        Button viewBtn = new Button("Details");
        viewBtn.getStyleClass().addAll("secondary-button", "btn-compact");
        viewBtn.setOnAction(e -> showDetails(r));

        Button receiptBtn = new Button("Receipt");
        receiptBtn.getStyleClass().addAll("accent-button", "btn-compact");
        receiptBtn.setOnAction(e -> GuiUtil.showPrintableText(
                "Reservation Receipt - " + r.getReservationId(),
                reservationService.getReceiptText(r),
                r.getReservationId() + "-receipt.txt"));

        HBox actions = new HBox(6, viewBtn, receiptBtn);
        actions.setAlignment(Pos.CENTER_RIGHT);

        if ("Pending".equals(r.getStatus()) || "Approved".equals(r.getStatus())) {
            Button cancelBtn = new Button("Cancel");
            cancelBtn.getStyleClass().addAll("danger-outline-button", "btn-compact");
            cancelBtn.setOnAction(e -> cancelReservation(r));
            actions.getChildren().add(cancelBtn);
        }

        VBox card = new VBox(7, top, badges, dates, actions);
        card.getStyleClass().add("mobile-card");
        return card;
    }

    private void showDetails(Reservation r) {
        GuiUtil.info("Reservation: " + r.getReservationId()
                + "\nEquipment: " + r.getEquipmentName() + " (" + r.getEquipmentId() + ")"
                + "\nPick-up: " + r.getReservationDate() + " " + r.getStartTime()
                + "\nReturn: " + r.getReturnDate() + " " + r.getEndTime()
                + "\nPurpose: " + r.getPurpose()
                + "\nComments: " + (r.getComments().isEmpty() ? "-" : r.getComments())
                + "\nUrgency: " + r.getPriorityLabel()
                + "\nStatus: " + r.getStatus());
    }

    private void cancelReservation(Reservation r) {
        boolean ok = GuiUtil.confirm("Cancel Reservation",
                "Cancel " + r.getReservationId() + "?",
                "Equipment: " + r.getEquipmentName());
        if (!ok) return;
        ValidationResult result = reservationService.cancelReservation(r);
        if (!result.isValid()) {
            GuiUtil.warn(result.getMessage());
            return;
        }
        GuiUtil.info("Reservation " + r.getReservationId() + " cancelled.");
        loadReservations();
    }

    @FXML
    private void handleNewReservation() {
        Session.selectedEquipment = null;
        SceneManager.switchTo("ReservationForm.fxml", "New Reservation");
    }

    @FXML private void handleBack() { SceneManager.toDashboard(); }
}
