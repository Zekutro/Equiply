package equiply.controller;

import equiply.model.Equipment;
import equiply.service.EquipmentService;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.ValidationResult;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

public class AddEquipmentController {

    @FXML private TextField nameField;
    @FXML private ComboBox<String> categoryCombo;
    @FXML private TextField descriptionField;
    @FXML private TextField quantityField;
    @FXML private TextField locationField;
    @FXML private ComboBox<String> conditionCombo;
    @FXML private ComboBox<String> statusCombo;
    @FXML private Label messageLabel;
    @FXML private Label formTitleLabel;

    private final EquipmentService equipmentService = new EquipmentService();

    @FXML
    public void initialize() {
        categoryCombo.getItems().addAll(
                "Computers & Laptops",
                "Cameras & Photography",
                "Microphones & Audio",
                "Projectors & Presentation",
                "Speakers & Sound Systems",
                "Tripods & Lighting",
                "Laboratory Equipment",
                "Cables & Accessories",
                "Other");
        conditionCombo.getItems().addAll("Good", "Fair", "Poor", "Under Maintenance");
        statusCombo.getItems().addAll("Available", "Unavailable");

        Equipment editing = Session.editingEquipment;
        if (editing != null) {
            formTitleLabel.setText("Edit Equipment — " + editing.getEquipmentId());
            nameField.setText(editing.getName());
            categoryCombo.setValue(editing.getCategory());
            descriptionField.setText(editing.getDescription());
            quantityField.setText(String.valueOf(editing.getQuantity()));
            locationField.setText(editing.getLocation());
            conditionCombo.setValue(editing.getCondition());
            statusCombo.setValue("Unavailable".equals(editing.getStatus()) ? "Unavailable" : "Available");
        } else {
            formTitleLabel.setText("Add New Equipment");
            conditionCombo.setValue("Good");
            statusCombo.setValue("Available");
        }
    }

    @FXML
    private void handleSave() {
        String name = nameField.getText() == null ? "" : nameField.getText().trim();
        String category = categoryCombo.getValue();
        String quantityText = quantityField.getText() == null ? "" : quantityField.getText().trim();
        String location = locationField.getText() == null ? "" : locationField.getText().trim();
        String condition = conditionCombo.getValue();
        String status = statusCombo.getValue();
        String description = descriptionField.getText() == null ? "" : descriptionField.getText().trim();

        ValidationResult result = equipmentService.validate(name, category, quantityText, location, condition, status);
        if (!result.isValid()) {
            messageLabel.setText(result.getMessage());
            return;
        }

        int quantity = Integer.parseInt(quantityText);

        if (Session.editingEquipment != null) {
            ValidationResult updateResult = equipmentService.updateEquipment(
                    Session.editingEquipment, name, category, quantity, location, condition, status, description);
            if (!updateResult.isValid()) {
                messageLabel.setText(updateResult.getMessage());
                return;
            }
        } else {
            Equipment newEquipment = new Equipment(null, name, category, quantity, location, condition, status, description);
            equipmentService.addEquipment(newEquipment);
        }

        GuiUtil.info("Equipment saved successfully.");
        Session.editingEquipment = null;
        SceneManager.switchToWide("EquipmentInventory.fxml", "Equipment Inventory");
    }

    @FXML
    private void handleClear() {
        nameField.clear();
        categoryCombo.setValue(null);
        descriptionField.clear();
        quantityField.clear();
        locationField.clear();
        conditionCombo.setValue(null);
        statusCombo.setValue(null);
        messageLabel.setText("");
    }

    @FXML
    private void handleCancel() {
        Session.editingEquipment = null;
        SceneManager.switchToWide("EquipmentInventory.fxml", "Equipment Inventory");
    }
}
