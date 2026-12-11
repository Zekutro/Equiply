package equiply.controller;

import equiply.model.Equipment;
import equiply.model.EquipmentUnit;
import equiply.service.EquipmentService;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.UiHelper;
import equiply.util.ValidationResult;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;

public class EquipmentDetailsController {

    @FXML private Label idLabel;
    @FXML private Label nameLabel;
    @FXML private Label categoryLabel;
    @FXML private Label quantityLabel;
    @FXML private Label availableLabel;
    @FXML private Label reservedLabel;
    @FXML private Label borrowedLabel;
    @FXML private Label locationLabel;
    @FXML private Label conditionLabel;
    @FXML private Label statusLabel;
    @FXML private Label descriptionLabel;
    @FXML private Label qrLabel;
    @FXML private Label unitsHeaderLabel;
    @FXML private VBox unitsListBox;

    @FXML private HBox userActionsBox;
    @FXML private HBox adminActionsBox;

    private final EquipmentService equipmentService = new EquipmentService();

    @FXML
    public void initialize() {
        equipmentService.getAllEquipment();
        Equipment eq = Session.selectedEquipment;
        if (eq == null) {
            return;
        }
        if (idLabel != null) {
            idLabel.setText("Catalog ID: " + eq.getEquipmentId());
        }
        nameLabel.setText(eq.getName());
        categoryLabel.setText(eq.getCategory());
        quantityLabel.setText(String.valueOf(eq.getQuantity()));
        locationLabel.setText(eq.getLocation());
        conditionLabel.setText(eq.getCondition());
        UiHelper.styleBadge(conditionLabel, eq.getCondition());
        availableLabel.setText(String.valueOf(eq.getAvailableCount()));
        reservedLabel.setText(String.valueOf(eq.getReservedCount()));
        borrowedLabel.setText(String.valueOf(eq.getBorrowedCount()));
        statusLabel.setText(eq.getAvailabilityStatus());
        UiHelper.styleBadge(statusLabel, eq.getAvailabilityStatus());
        descriptionLabel.setText(eq.getDescription() == null || eq.getDescription().isEmpty()
                ? "No additional description recorded." : eq.getDescription());
        qrLabel.setText(eq.getQrCode() == null ? "Not generated yet" : eq.getQrCode());

        if (unitsListBox != null) {
            ArrayList<EquipmentUnit> units = equipmentService.getUnitsFor(eq.getEquipmentId());
            if (unitsHeaderLabel != null) {
                unitsHeaderLabel.setText("Unit Assets (" + units.size() + ")");
            }
            unitsListBox.getChildren().clear();
            for (EquipmentUnit u : units) {
                Label assetLbl = new Label(u.getAssetId());
                assetLbl.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-weight: bold; -fx-text-fill: #132B55;");
                Label condBadge = new Label(u.getCondition());
                UiHelper.styleBadge(condBadge, u.getCondition());
                Label stBadge = new Label(u.getStatus());
                UiHelper.styleBadge(stBadge, u.getStatus());
                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);
                HBox row = new HBox(6, assetLbl, sp, condBadge, stBadge);
                row.setAlignment(Pos.CENTER_LEFT);
                row.getStyleClass().add("mobile-card-subtle");
                unitsListBox.getChildren().add(row);
            }
        }

        boolean isAdmin = "Administrator".equals(Session.currentRole);
        boolean isMaintenance = "Maintenance".equals(Session.currentRole);
        userActionsBox.setVisible(!isAdmin && !isMaintenance);
        userActionsBox.setManaged(!isAdmin && !isMaintenance);
        adminActionsBox.setVisible(isAdmin);
        adminActionsBox.setManaged(isAdmin);
    }

    @FXML
    private void handleReserve() {
        if (Session.selectedEquipment != null && !Session.selectedEquipment.isReservable()) {
            GuiUtil.warn(Session.selectedEquipment.getName() + " is "
                    + Session.selectedEquipment.getAvailabilityStatus() + " and cannot be reserved.");
            return;
        }
        SceneManager.switchTo("ReservationForm.fxml", "New Reservation");
    }

    @FXML
    private void handleReportDamage() {
        SceneManager.switchTo("MaintenanceReport.fxml", "Report Damaged Equipment");
    }

    @FXML
    private void handleEdit() {
        Session.editingEquipment = Session.selectedEquipment;
        SceneManager.switchTo("AddEquipment.fxml", "Edit Equipment");
    }

    @FXML
    private void handleDelete() {
        Equipment eq = Session.selectedEquipment;
        if (eq == null) return;
        boolean ok = GuiUtil.confirm("Delete Equipment",
                "Delete \"" + eq.getName() + "\" (" + eq.getEquipmentId() + ")?",
                "This permanently removes the equipment record if it has no active loans or history.");
        if (!ok) {
            return;
        }
        ValidationResult result = equipmentService.deleteEquipment(eq);
        if (!result.isValid()) {
            GuiUtil.warn(result.getMessage());
            return;
        }
        GuiUtil.info("Equipment deleted successfully.");
        SceneManager.switchToWide("EquipmentInventory.fxml", "Equipment Inventory");
    }

    @FXML
    private void handleBack() {
        if ("Administrator".equals(Session.currentRole)) {
            SceneManager.switchToWide("EquipmentInventory.fxml", "Equipment Inventory");
        } else {
            SceneManager.switchTo("BrowseEquipment.fxml", "Browse Equipment");
        }
    }
}
