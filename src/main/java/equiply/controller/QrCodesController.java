package equiply.controller;

import equiply.model.Equipment;
import equiply.model.EquipmentUnit;
import equiply.service.EquipmentService;
import equiply.service.QrService;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.ValidationResult;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class QrCodesController {

    @FXML private ComboBox<String> equipmentCombo;
    @FXML private ComboBox<String> unitCombo;
    @FXML private ImageView qrView;
    @FXML private Label qrLabel;
    @FXML private Label messageLabel;

    private final EquipmentService equipmentService = new EquipmentService();
    private final QrService qrService = new QrService();
    private List<Equipment> allEquipment = new ArrayList<>();
    private List<EquipmentUnit> currentUnits = new ArrayList<>();

    @FXML
    public void initialize() {
        allEquipment = equipmentService.getAllEquipment();
        for (Equipment e : allEquipment) {
            equipmentCombo.getItems().add(e.getEquipmentId() + " - " + e.getName());
        }
        equipmentCombo.valueProperty().addListener((obs, o, n) -> populateUnits(selectedSilent()));
        if (unitCombo != null) {
            unitCombo.valueProperty().addListener((obs, o, n) -> refreshPreview());
        }
        if (!allEquipment.isEmpty()) {
            equipmentCombo.getSelectionModel().selectFirst();
        }
        if (!isAdmin()) {
            messageLabel.setText("Only administrators can manage QR codes.");
        }
    }

    private boolean isAdmin() {
        return Session.currentUser != null && "Administrator".equals(Session.currentUser.getRole());
    }

    private Equipment selectedSilent() {
        int idx = equipmentCombo.getSelectionModel().getSelectedIndex();
        return (idx >= 0 && idx < allEquipment.size()) ? allEquipment.get(idx) : null;
    }

    private Equipment selected() {
        Equipment e = selectedSilent();
        if (e == null) GuiUtil.warn("Please select an equipment item first.");
        return e;
    }

    private void populateUnits(Equipment e) {
        currentUnits.clear();
        if (unitCombo == null) {
            refreshPreview();
            return;
        }
        unitCombo.getItems().clear();
        if (e == null) {
            refreshPreview();
            return;
        }
        unitCombo.getItems().add("Catalog Record (" + e.getEquipmentId() + ")");
        currentUnits = equipmentService.getUnitsFor(e.getEquipmentId());
        for (EquipmentUnit u : currentUnits) {
            unitCombo.getItems().add("Unit Asset: " + u.getAssetId() + " (" + u.getStatus() + ")");
        }
        unitCombo.getSelectionModel().selectFirst();
    }

    private EquipmentUnit selectedUnitOrNull() {
        if (unitCombo == null) return null;
        int idx = unitCombo.getSelectionModel().getSelectedIndex();
        if (idx <= 0 || idx - 1 >= currentUnits.size()) {
            return null; // index 0 = Catalog Record QR
        }
        return currentUnits.get(idx - 1);
    }

    private void refreshPreview() {
        Equipment e = selectedSilent();
        if (e == null) {
            qrView.setImage(null);
            qrLabel.setText("Select an equipment item to preview its QR code.");
            return;
        }
        EquipmentUnit unit = selectedUnitOrNull();
        if (unit != null) {
            qrView.setImage(GuiUtil.toFxImage(qrService.imageFor(unit, 8)));
            qrLabel.setText("Unit Asset: " + unit.getAssetId() + " (" + e.getName() + ")\n" + unit.getQrCode());
        } else {
            if (e.getQrCode() == null) {
                qrView.setImage(null);
                qrLabel.setText(e.getEquipmentId() + " - " + e.getName() + "\nNo QR code yet. Tap Generate.");
                return;
            }
            qrView.setImage(GuiUtil.toFxImage(qrService.imageFor(e, 8)));
            qrLabel.setText("Catalog: " + e.getEquipmentId() + " - " + e.getName() + "\n" + e.getQrCode());
        }
    }

    @FXML
    private void handleGenerate() {
        Equipment e = selected();
        if (e == null || !isAdmin()) return;
        ValidationResult result = qrService.generate(e);
        refreshPreview();
        messageLabel.setText(result.getMessage());
    }

    @FXML
    private void handleSave() {
        Equipment e = selected();
        if (e == null || !isAdmin()) return;
        EquipmentUnit unit = selectedUnitOrNull();
        FileChooser chooser = new FileChooser();
        chooser.setInitialFileName((unit != null ? unit.getAssetId() : e.getEquipmentId()) + "-qr.png");
        File file = chooser.showSaveDialog(equipmentCombo.getScene().getWindow());
        if (file != null) {
            GuiUtil.report(unit != null ? qrService.savePng(unit, file) : qrService.savePng(e, file));
        }
    }

    @FXML
    private void handlePrint() {
        Equipment e = selected();
        if (e == null || !isAdmin()) return;
        refreshPreview();
        EquipmentUnit unit = selectedUnitOrNull();
        String caption = unit != null
                ? unit.getAssetId() + " - " + e.getName()
                : e.getEquipmentId() + " - " + e.getName();
        VBox page = new VBox(8);
        ImageView picture = new ImageView(qrView.getImage());
        picture.setFitWidth(250);
        picture.setPreserveRatio(true);
        page.getChildren().addAll(picture, new Label(caption));
        GuiUtil.printNode(page, equipmentCombo.getScene().getWindow());
    }

    @FXML private void handleBack() { SceneManager.toDashboard(); }
}
