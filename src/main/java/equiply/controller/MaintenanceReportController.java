package equiply.controller;

import equiply.model.Equipment;
import equiply.model.EquipmentUnit;
import equiply.service.EquipmentService;
import equiply.service.MaintenanceService;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.ValidationResult;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;

public class MaintenanceReportController {

    private static final String ALL_UNITS = "Entire Equipment Record (All Units)";

    @FXML private ComboBox<String> equipmentCombo;
    @FXML private ComboBox<String> unitAssetCombo;
    @FXML private TextField issueField;
    @FXML private TextArea descriptionArea;
    @FXML private Label messageLabel;

    private final MaintenanceService maintenanceService = new MaintenanceService();
    private final EquipmentService equipmentService = new EquipmentService();

    @FXML
    public void initialize() {
        for (Equipment e : equipmentService.getAllEquipment()) {
            equipmentCombo.getItems().add(e.getEquipmentId() + " - " + e.getName());
        }
        equipmentCombo.valueProperty().addListener((obs, o, n) -> populateUnits(n));
        if (Session.selectedEquipment != null) {
            equipmentCombo.setValue(Session.selectedEquipment.getEquipmentId() + " - " + Session.selectedEquipment.getName());
        }
    }

    private void populateUnits(String choice) {
        if (unitAssetCombo == null) return;
        unitAssetCombo.getItems().clear();
        if (choice == null || !choice.contains(" ")) return;
        String eqId = choice.substring(0, choice.indexOf(' '));
        unitAssetCombo.getItems().add(ALL_UNITS);
        for (EquipmentUnit u : equipmentService.getUnitsFor(eqId)) {
            unitAssetCombo.getItems().add(u.getAssetId() + " (" + u.getStatus() + " - " + u.getCondition() + ")");
        }
        unitAssetCombo.getSelectionModel().selectFirst();
    }

    @FXML
    private void handleSubmit() {
        String choice = equipmentCombo.getValue();
        String equipmentId = choice == null ? null : choice.substring(0, choice.indexOf(' '));
        String unitChoice = unitAssetCombo == null ? null : unitAssetCombo.getValue();
        String assetId = (unitChoice == null || ALL_UNITS.equals(unitChoice) || !unitChoice.contains(" "))
                ? null : unitChoice.substring(0, unitChoice.indexOf(' '));

        ValidationResult result = maintenanceService.reportDamage(Session.currentUser, equipmentId, assetId,
                issueField.getText(), descriptionArea.getText());
        if (!result.isValid()) {
            messageLabel.setText(result.getMessage());
            return;
        }
        GuiUtil.info(result.getMessage());
        SceneManager.toDashboard();
    }

    @FXML
    private void handleBack() {
        SceneManager.toDashboard();
    }
}
