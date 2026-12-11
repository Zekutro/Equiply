package equiply.controller;

import equiply.model.BorrowingRecord;
import equiply.model.Reservation;
import equiply.scan.CameraQrScanner;
import equiply.service.BorrowingService;
import equiply.service.QrTransactionService;
import equiply.service.QrTransactionService.Preview;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.UiHelper;
import equiply.util.ValidationResult;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;

import java.awt.image.BufferedImage;
import java.util.ArrayList;

/**
 * QR scan + Transaction Confirmation (administrators only).
 * Strictly preserves Phase 2 rule: scanning NEVER auto-executes a checkout or return;
 * an administrator must explicitly click APPROVE on the Transaction Confirmation tab.
 */
public class QrScanController {

    @FXML private TabPane tabs;
    @FXML private Tab scanTab;
    @FXML private Tab confirmTab;
    @FXML private ImageView cameraView;
    @FXML private Label cameraStatusLabel;
    @FXML private TextField manualField;
    @FXML private Label scanMessageLabel;
    @FXML private HBox confirmBanner;
    @FXML private Label typeBadge;
    @FXML private Label typeLabel;
    @FXML private ComboBox<String> typeCombo;
    @FXML private Label candidateLabel;
    @FXML private ComboBox<String> candidateCombo;
    @FXML private TextArea detailsArea;
    @FXML private HBox conditionBox;
    @FXML private ComboBox<String> conditionCombo;
    @FXML private Label confirmMessageLabel;
    @FXML private Button approveButton;
    @FXML private Button cancelButton;

    private final QrTransactionService transactions = new QrTransactionService();
    private CameraQrScanner scanner;
    private Preview current;
    private boolean updatingControls;

    @FXML
    public void initialize() {
        SceneManager.setOnLeaveHook(this::stopCamera);

        typeCombo.setItems(FXCollections.observableArrayList("Automatic",
                QrTransactionService.CHECKOUT, QrTransactionService.RETURN));
        typeCombo.setValue("Automatic");
        conditionCombo.setItems(FXCollections.observableArrayList(BorrowingService.RETURN_CONDITIONS));
        conditionCombo.setValue(BorrowingService.CONDITION_GOOD);

        typeCombo.valueProperty().addListener((obs, o, n) -> { if (!updatingControls) rebuildFromControls(); });
        candidateCombo.valueProperty().addListener((obs, o, n) -> { if (!updatingControls) rebuildFromControls(); });

        boolean admin = Session.currentUser != null && "Administrator".equals(Session.currentUser.getRole());
        if (!admin) {
            scanMessageLabel.setText("Only administrators can process borrowing and returns.");
            manualField.setDisable(true);
        }
        if (!CameraQrScanner.isCameraAvailable()) {
            cameraStatusLabel.setText("No camera detected (or camera libraries are unavailable). Use the manual equipment ID lookup below.");
        }
    }

    @FXML
    private void handleStartCamera() {
        if (scanner == null) {
            scanner = new CameraQrScanner();
        }
        cameraStatusLabel.setText("Starting camera...");
        scanner.start(new CameraQrScanner.Listener() {
            @Override
            public void onFrame(BufferedImage frame) {
                Platform.runLater(() -> {
                    cameraView.setImage(GuiUtil.toFxImage(frame));
                    cameraStatusLabel.setText("Camera active — hold an EQUIPLY QR label in front of the lens.");
                });
            }

            @Override
            public void onCode(String text) {
                Platform.runLater(() -> {
                    if (current == null) {
                        process(text);
                    }
                });
            }

            @Override
            public void onError(String message) {
                Platform.runLater(() -> cameraStatusLabel.setText(message));
            }
        });
    }

    @FXML
    private void handleStopCamera() {
        stopCamera();
        cameraStatusLabel.setText("Camera stopped.");
    }

    private void stopCamera() {
        if (scanner != null) {
            scanner.stop();
        }
    }

    @FXML
    private void handleLookup() {
        String text = manualField.getText() == null ? "" : manualField.getText().trim();
        if (text.isEmpty()) {
            scanMessageLabel.setText("Please enter an equipment ID (e.g. EQ001) or QR payload.");
            return;
        }
        process(text);
    }

    private void process(String scannedText) {
        scanMessageLabel.setText("");
        Preview preview = transactions.preview(scannedText, Session.currentUser);
        if (preview.getEquipment() == null) {
            scanMessageLabel.setText(preview.getError());
            return;
        }
        show(preview);
    }

    private void show(Preview p) {
        current = p;
        updatingControls = true;

        boolean isReturn = QrTransactionService.RETURN.equals(p.getType());
        typeLabel.setText(p.getType() + " — " + p.getEquipment().getName()
                + " (" + p.getEquipment().getEquipmentId() + ")"
                + (p.canApprove() ? "" : "  [Cannot Be Approved]"));
        if (typeBadge != null) {
            typeBadge.setText(p.getType());
            UiHelper.styleBadge(typeBadge, isReturn ? "Pending" : "Checkout");
        }
        if (confirmBanner != null) {
            confirmBanner.getStyleClass().removeAll("banner-checkout", "banner-return");
            confirmBanner.getStyleClass().add(isReturn ? "banner-return" : "banner-checkout");
        }
        typeCombo.setValue(p.getType());

        ArrayList<String> choices = new ArrayList<>();
        String selected = null;
        if (QrTransactionService.CHECKOUT.equals(p.getType())) {
            candidateLabel.setText("Approved Reservation:");
            for (Reservation r : p.getApprovedReservations()) {
                String text = r.getReservationId() + " - " + r.getRequesterName();
                choices.add(text);
                if (r == p.getReservation()) selected = text;
            }
        } else {
            candidateLabel.setText("Active Loan Record:");
            for (BorrowingRecord b : p.getOpenLoans()) {
                String text = b.getBorrowingId() + " - " + b.getBorrowerName();
                choices.add(text);
                if (b == p.getBorrowing()) selected = text;
            }
        }
        candidateCombo.setItems(FXCollections.observableArrayList(choices));
        candidateCombo.setValue(selected);
        updatingControls = false;

        detailsArea.setText(p.toText());
        conditionBox.setVisible(isReturn);
        conditionBox.setManaged(isReturn);
        confirmMessageLabel.setText(p.getError() == null ? "" : p.getError());
        approveButton.setDisable(!p.canApprove());
        approveButton.setText(isReturn ? "APPROVE RETURN" : "APPROVE CHECKOUT");

        confirmTab.setDisable(false);
        tabs.getSelectionModel().select(confirmTab);
    }

    private void rebuildFromControls() {
        if (current == null) {
            return;
        }
        String type = "Automatic".equals(typeCombo.getValue()) ? null : typeCombo.getValue();
        String chosen = candidateCombo.getValue();
        String chosenId = chosen == null ? null : chosen.substring(0, chosen.indexOf(' '));
        if (type != null && !type.equals(current.getType())) {
            chosenId = null;
        }
        transactions.cancel(current);
        show(transactions.preview(current.getScannedText(), Session.currentUser, type, chosenId,
                java.time.LocalDateTime.now()));
    }

    @FXML
    private void handleApprove() {
        if (current == null) {
            return;
        }
        approveButton.setDisable(true);
        ValidationResult result = transactions.approve(current, Session.currentUser, conditionCombo.getValue());
        if (result.isValid()) {
            boolean wasCheckout = QrTransactionService.CHECKOUT.equals(current.getType());
            if (wasCheckout) {
                java.util.ArrayList<BorrowingRecord> loans = equiply.data.DataStore.getInstance().getBorrowingList();
                if (!loans.isEmpty()) {
                    BorrowingRecord latest = loans.get(loans.size() - 1);
                    BorrowingService bs = new BorrowingService();
                    GuiUtil.showPrintableText("Borrowing Receipt - " + latest.getBorrowingId(),
                            bs.getReceiptText(latest), "RCPT-" + latest.getBorrowingId() + ".pdf");
                } else {
                    GuiUtil.info("SUCCESS: " + result.getMessage());
                }
            } else {
                GuiUtil.info("SUCCESS: " + result.getMessage());
            }
            closeConfirmation();
        } else {
            confirmMessageLabel.setText(result.getMessage());
            if (current.isFinished()) {
                approveButton.setDisable(true);
            } else {
                approveButton.setDisable(!current.canApprove());
            }
        }
    }

    @FXML
    private void handleCancel() {
        transactions.cancel(current);
        closeConfirmation();
    }

    private void closeConfirmation() {
        current = null;
        confirmTab.setDisable(true);
        tabs.getSelectionModel().select(scanTab);
        manualField.clear();
        scanMessageLabel.setText("");
    }

    @FXML
    private void handleBack() {
        stopCamera();
        SceneManager.toDashboard();
    }
}
