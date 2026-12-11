package equiply.controller;

import equiply.model.Equipment;
import equiply.model.Reservation;
import equiply.service.EquipmentService;
import equiply.service.PurposeCategory;
import equiply.service.ReservationService;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.UiHelper;
import equiply.util.ValidationResult;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;

import java.time.LocalDate;

public class ReservationFormController {

    @FXML private ComboBox<String> equipmentCombo;
    @FXML private DatePicker pickupDatePicker;
    @FXML private Spinner<Integer> startHourSpinner;
    @FXML private Spinner<Integer> startMinuteSpinner;
    @FXML private ComboBox<String> startAmPmCombo;
    @FXML private DatePicker dropoffDatePicker;
    @FXML private Spinner<Integer> endHourSpinner;
    @FXML private Spinner<Integer> endMinuteSpinner;
    @FXML private ComboBox<String> endAmPmCombo;
    @FXML private ComboBox<String> purposeCombo;
    @FXML private VBox priorityBanner;
    @FXML private Label priorityBadge;
    @FXML private Label priorityHintLabel;
    @FXML private TextArea commentsArea;
    @FXML private Label messageLabel;

    private final ReservationService reservationService = new ReservationService();
    private final EquipmentService equipmentService = new EquipmentService();

    @FXML
    public void initialize() {
        for (Equipment e : equipmentService.getReservableEquipment()) {
            equipmentCombo.getItems().add(e.getName());
        }
        if (Session.selectedEquipment != null) {
            if (Session.selectedEquipment.isReservable()) {
                equipmentCombo.setValue(Session.selectedEquipment.getName());
            } else {
                messageLabel.setText(Session.selectedEquipment.getName() + " is "
                        + Session.selectedEquipment.getAvailabilityStatus() + " and cannot be reserved.");
            }
        }

        setUpTimeControls(startHourSpinner, startMinuteSpinner, startAmPmCombo, 9, 0, "AM");
        setUpTimeControls(endHourSpinner, endMinuteSpinner, endAmPmCombo, 10, 0, "AM");

        pastDatesDisabled(pickupDatePicker);
        pastDatesDisabled(dropoffDatePicker);
        pickupDatePicker.valueProperty().addListener((obs, oldDate, newDate) -> {
            if (newDate != null && (dropoffDatePicker.getValue() == null || dropoffDatePicker.getValue().isBefore(newDate))) {
                dropoffDatePicker.setValue(newDate);
            }
        });

        purposeCombo.getItems().addAll(PurposeCategory.labels());
        purposeCombo.valueProperty().addListener((obs, oldValue, newValue) -> showPriorityHint(newValue));
    }

    private void setUpTimeControls(Spinner<Integer> hour, Spinner<Integer> minute, ComboBox<String> ampm,
                                   int defaultHour, int defaultMinute, String defaultAmPm) {
        hour.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 12, defaultHour));
        minute.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 59, defaultMinute));
        ampm.getItems().addAll("AM", "PM");
        ampm.setValue(defaultAmPm);
    }

    private void pastDatesDisabled(DatePicker picker) {
        picker.setDayCellFactory(p -> new DateCell() {
            @Override
            public void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setDisable(empty || date.isBefore(LocalDate.now()));
            }
        });
    }

    private void showPriorityHint(String purposeLabel) {
        PurposeCategory category = PurposeCategory.fromLabel(purposeLabel);
        if (category == null) {
            if (priorityBanner != null) {
                priorityBanner.setVisible(false);
                priorityBanner.setManaged(false);
            }
            priorityHintLabel.setText("");
            return;
        }
        String display = category.getDefaultUrgency().getDisplayName();
        if (priorityBanner != null) {
            priorityBanner.setVisible(true);
            priorityBanner.setManaged(true);
        }
        if (priorityBadge != null) {
            priorityBadge.setText(display);
            UiHelper.styleBadge(priorityBadge, display);
        }
        priorityHintLabel.setText("Default priority: " + display
                + ". An administrator reviews and may adjust urgency. Priority determines review order only — it is not automatic approval."
                + (category.requiresComments() ? "  [Comments required for this purpose]" : ""));
    }

    private String timeText(Spinner<Integer> hour, Spinner<Integer> minute, ComboBox<String> ampm) {
        return hour.getValue() + ":" + String.format("%02d", minute.getValue()) + " " + ampm.getValue();
    }

    @FXML
    private void handleSubmit() {
        startHourSpinner.increment(0);
        startMinuteSpinner.increment(0);
        endHourSpinner.increment(0);
        endMinuteSpinner.increment(0);

        String equipmentName = equipmentCombo.getValue();
        String startTimeText = timeText(startHourSpinner, startMinuteSpinner, startAmPmCombo);
        String endTimeText = timeText(endHourSpinner, endMinuteSpinner, endAmPmCombo);
        PurposeCategory category = PurposeCategory.fromLabel(purposeCombo.getValue());
        String comments = commentsArea.getText() == null ? "" : commentsArea.getText().trim();

        ValidationResult result = reservationService.validateRequest(equipmentName, pickupDatePicker.getValue(),
                startTimeText, dropoffDatePicker.getValue(), endTimeText, category, comments);
        if (!result.isValid()) {
            messageLabel.setText(result.getMessage());
            return;
        }
        if (Session.currentUser == null) {
            messageLabel.setText("You must be logged in to reserve equipment.");
            return;
        }

        Reservation reservation = reservationService.createReservation(Session.currentUser, equipmentName,
                pickupDatePicker.getValue(), startTimeText, dropoffDatePicker.getValue(), endTimeText,
                category, comments);

        GuiUtil.showPrintableText("Reservation Receipt - " + reservation.getReservationId(),
                reservationService.getReceiptText(reservation), reservation.getReservationId() + "-receipt.txt");
        SceneManager.switchTo("MyReservations.fxml", "My Reservations");
    }

    @FXML
    private void handleClear() {
        equipmentCombo.setValue(null);
        pickupDatePicker.setValue(null);
        dropoffDatePicker.setValue(null);
        purposeCombo.setValue(null);
        commentsArea.clear();
        startHourSpinner.getValueFactory().setValue(9);
        startMinuteSpinner.getValueFactory().setValue(0);
        startAmPmCombo.setValue("AM");
        endHourSpinner.getValueFactory().setValue(10);
        endMinuteSpinner.getValueFactory().setValue(0);
        endAmPmCombo.setValue("AM");
        messageLabel.setText("");
        showPriorityHint(null);
    }

    @FXML
    private void handleCancel() {
        SceneManager.toDashboard();
    }
}
