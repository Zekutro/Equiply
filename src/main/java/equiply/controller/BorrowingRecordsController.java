package equiply.controller;

import equiply.data.DataStore;
import equiply.model.BorrowingRecord;
import equiply.model.Equipment;
import equiply.model.Reservation;
import equiply.service.BorrowingService;
import equiply.service.NotificationService;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.UiHelper;
import equiply.util.ValidationResult;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Optional;

public class BorrowingRecordsController {

    @FXML private Button borrowButton;
    @FXML private Button checkoutButton;
    @FXML private Label summaryLabel;
    @FXML private VBox recordsCardsBox;

    private final BorrowingService borrowingService = new BorrowingService();

    @FXML
    public void initialize() {
        boolean admin = isAdmin();
        borrowButton.setVisible(!admin);
        borrowButton.setManaged(!admin);
        checkoutButton.setVisible(admin);
        checkoutButton.setManaged(admin);

        new NotificationService().generateDueNotifications();
        loadRecords();
    }

    private boolean isAdmin() {
        return "Administrator".equals(Session.currentRole);
    }

    private void loadRecords() {
        ArrayList<BorrowingRecord> rows = new ArrayList<>();
        String myId = Session.currentUser != null ? Session.currentUser.getUserId() : "";
        for (BorrowingRecord b : DataStore.getInstance().getBorrowingHistoryRaw()) {
            if (isAdmin() || myId.equals(b.getBorrowerId())) {
                rows.add(b);
            }
        }
        Collections.reverse(rows);
        updateSummary(rows);

        recordsCardsBox.getChildren().clear();
        if (rows.isEmpty()) {
            VBox empty = new VBox(UiHelper.emptyState(
                    "No borrowing records yet",
                    "Checked-out equipment and return history will appear here."));
            empty.getStyleClass().add("mobile-card");
            recordsCardsBox.getChildren().add(empty);
            return;
        }
        for (BorrowingRecord b : rows) {
            recordsCardsBox.getChildren().add(buildLoanCard(b));
        }
    }

    private VBox buildLoanCard(BorrowingRecord b) {
        String displayStatus = b.getDisplayStatus();
        Label equip = new Label(b.getEquipmentName());
        equip.getStyleClass().add("card-title");
        equip.setWrapText(true);
        Label badge = new Label(displayStatus);
        UiHelper.styleBadge(badge, displayStatus);
        badge.setMinWidth(Region.USE_PREF_SIZE);
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox top = new HBox(8, equip, sp, badge);
        top.setAlignment(Pos.CENTER_LEFT);

        String assetTag = b.getAssetId() != null ? "  •  Asset: " + b.getAssetId() : "";
        Label who = new Label(b.getBorrowingId() + assetTag + "\nBorrower: " + b.getBorrowerName());
        who.getStyleClass().add("helper-label");
        who.setWrapText(true);

        Label dates = new Label("Out: " + b.getDateBorrowed()
                + "   |   Due: " + b.getExpectedReturn() + " " + b.getExpectedReturnTime());
        dates.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #334155;");
        dates.setWrapText(true);

        HBox actions = new HBox(8);
        actions.setAlignment(Pos.CENTER_RIGHT);

        Button detailsBtn = new Button("Details");
        detailsBtn.getStyleClass().addAll("secondary-button", "btn-compact");
        detailsBtn.setOnAction(e -> showDetails(b));

        Button receiptBtn = new Button("Receipt");
        receiptBtn.getStyleClass().addAll("accent-button", "btn-compact");
        receiptBtn.setOnAction(e -> GuiUtil.showPrintableText(
                "Borrowing Receipt - " + b.getBorrowingId(),
                borrowingService.getReceiptText(b),
                "RCPT-" + b.getBorrowingId() + ".pdf"));

        actions.getChildren().addAll(detailsBtn, receiptBtn);

        if (isAdmin() && !"Returned".equals(displayStatus)) {
            Button retBtn = new Button("Return & Inspect");
            retBtn.getStyleClass().addAll("success-button", "btn-compact");
            retBtn.setOnAction(e -> processReturn(b));
            actions.getChildren().add(retBtn);
        }

        VBox card = new VBox(6, top, who, dates, actions);
        card.getStyleClass().add("mobile-card");
        if ("Overdue".equals(displayStatus)) {
            card.getStyleClass().add("mobile-card-overdue");
        }
        return card;
    }

    private void updateSummary(ArrayList<BorrowingRecord> rows) {
        HashMap<String, Integer> counts = new HashMap<>();
        for (BorrowingRecord b : rows) {
            counts.merge(b.getDisplayStatus(), 1, Integer::sum);
        }
        summaryLabel.setText("Borrowed: " + counts.getOrDefault("Borrowed", 0)
                + "  •  Overdue: " + counts.getOrDefault("Overdue", 0)
                + "  •  Returned: " + counts.getOrDefault("Returned", 0));
    }

    private void report(ValidationResult result) {
        GuiUtil.report(result);
        loadRecords();
    }

    @FXML
    private void handleBorrow() {
        ArrayList<String> names = new ArrayList<>();
        for (Equipment e : DataStore.getInstance().getEquipmentRaw()) {
            names.add(e.getName());
        }
        if (names.isEmpty()) {
            GuiUtil.info("There is no equipment available to borrow.");
            return;
        }
        ChoiceDialog<String> dialog = new ChoiceDialog<>(names.get(0), names);
        dialog.setTitle("Borrow Equipment");
        dialog.setHeaderText("Walk-in Equipment Loan");
        dialog.setContentText("Select equipment:");
        GuiUtil.applyStyles(dialog.getDialogPane());
        Optional<String> choice = dialog.showAndWait();
        choice.ifPresent(name -> report(borrowingService.borrowEquipment(Session.currentUser, name)));
    }

    @FXML
    private void handleCheckout() {
        ArrayList<Reservation> approved = new ArrayList<>();
        for (Reservation r : DataStore.getInstance().getReservationsRaw()) {
            if ("Approved".equals(r.getStatus())) approved.add(r);
        }
        if (approved.isEmpty()) {
            GuiUtil.info("There are no approved reservations waiting for checkout.");
            return;
        }
        ChoiceDialog<Reservation> dialog = new ChoiceDialog<>(approved.get(0), approved);
        dialog.setTitle("Check Out Reservation");
        dialog.setHeaderText("Select an Approved Reservation");
        dialog.setContentText("Reservation:");
        GuiUtil.applyStyles(dialog.getDialogPane());
        Optional<Reservation> choice = dialog.showAndWait();
        choice.ifPresent(r -> report(borrowingService.checkoutReservation(r, Session.currentUser)));
    }

    private void processReturn(BorrowingRecord selected) {
        ChoiceDialog<String> dialog = new ChoiceDialog<>(BorrowingService.CONDITION_GOOD, BorrowingService.RETURN_CONDITIONS);
        dialog.setTitle("Return Inspection");
        dialog.setHeaderText("Inspect \"" + selected.getEquipmentName() + "\"");
        dialog.setContentText("Returned condition:");
        GuiUtil.applyStyles(dialog.getDialogPane());
        Optional<String> condition = dialog.showAndWait();
        condition.ifPresent(c -> report(borrowingService.returnEquipment(selected, Session.currentUser, c,
                LocalDateTime.now())));
    }

    private void showDetails(BorrowingRecord selected) {
        String returned = selected.getDateReturned() == null ? "-" : selected.getDateReturned();
        String fromRes = selected.getReservationId() == null ? "walk-in loan" : selected.getReservationId();
        GuiUtil.info("Loan: " + selected.getBorrowingId() + " (" + fromRes + ")"
                + "\nCatalog ID: " + selected.getEquipmentId() + " - " + selected.getEquipmentName()
                + "\nUnit Asset ID: " + (selected.getAssetId() == null ? "-" : selected.getAssetId())
                + "\nBorrower: " + selected.getBorrowerName()
                + "\nChecked out: " + (selected.getCheckedOutAt() == null ? selected.getDateBorrowed()
                        : selected.getCheckedOutAt().toString().replace('T', ' '))
                + "\nExpected Return: " + selected.getExpectedReturn() + " " + selected.getExpectedReturnTime()
                + "\nReturned: " + (selected.getReturnedAt() == null ? returned
                        : selected.getReturnedAt().toString().replace('T', ' '))
                + "\nCondition at return: " + (selected.getReturnCondition() == null ? "-" : selected.getReturnCondition())
                + "\nStatus: " + selected.getDisplayStatus());
    }

    @FXML private void handleBack() { SceneManager.toDashboard(); }
}
