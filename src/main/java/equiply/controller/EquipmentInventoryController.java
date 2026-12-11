package equiply.controller;

import equiply.model.Equipment;
import equiply.service.EquipmentService;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.UiHelper;
import equiply.util.ValidationResult;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

public class EquipmentInventoryController {

    @FXML private TextField quickSearchField;
    @FXML private ComboBox<String> sortFieldCombo;
    @FXML private Label countLabel;
    @FXML private VBox inventoryCardsBox;

    private final EquipmentService equipmentService = new EquipmentService();

    @FXML
    public void initialize() {
        sortFieldCombo.setItems(FXCollections.observableArrayList("Name", "Category", "Status"));
        sortFieldCombo.setValue("Name");
        quickSearchField.textProperty().addListener((obs, o, n) -> handleQuickFilter());
        refreshCards();
    }

    private void refreshCards() {
        displayCards(filterList(equipmentService.getAllEquipment()));
    }

    private List<Equipment> filterList(List<Equipment> source) {
        String q = quickSearchField.getText() == null ? "" : quickSearchField.getText().trim().toLowerCase();
        if (q.isEmpty()) return source;
        ArrayList<Equipment> out = new ArrayList<>();
        for (Equipment e : source) {
            if (has(e.getEquipmentId(), q) || has(e.getName(), q)
                    || has(e.getCategory(), q) || has(e.getLocation(), q)
                    || has(e.getAvailabilityStatus(), q)) {
                out.add(e);
            }
        }
        return out;
    }

    private boolean has(String v, String q) {
        return v != null && v.toLowerCase().contains(q);
    }

    private void displayCards(List<Equipment> rows) {
        countLabel.setText(rows.size() + " item" + (rows.size() == 1 ? "" : "s"));
        inventoryCardsBox.getChildren().clear();
        if (rows.isEmpty()) {
            VBox empty = new VBox(UiHelper.emptyState(
                    "No equipment found",
                    "Tap \"+ Add\" to register new campus equipment."));
            empty.getStyleClass().add("mobile-card");
            inventoryCardsBox.getChildren().add(empty);
            return;
        }
        for (Equipment eq : rows) {
            inventoryCardsBox.getChildren().add(buildInventoryCard(eq));
        }
    }

    private VBox buildInventoryCard(Equipment eq) {
        Label name = new Label(eq.getName());
        name.getStyleClass().add("card-title");
        name.setWrapText(true);
        Label status = new Label(eq.getAvailabilityStatus());
        UiHelper.styleBadge(status, eq.getAvailabilityStatus());
        status.setMinWidth(Region.USE_PREF_SIZE);
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox top = new HBox(8, name, sp, status);
        top.setAlignment(Pos.CENTER_LEFT);

        Label meta = new Label("Catalog: " + eq.getEquipmentId() + "  •  Assets: "
                + equipmentService.getAssetRangeLabel(eq) + "\n" + eq.getCategory());
        meta.getStyleClass().add("helper-label");
        meta.setWrapText(true);

        Label counts = new Label("Total: " + eq.getQuantity()
                + "  |  Avail: " + eq.getAvailableCount()
                + "  |  Res: " + eq.getReservedCount()
                + "  |  Borr: " + eq.getBorrowedCount());
        counts.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #334155;");

        Label cond = new Label(eq.getCondition());
        UiHelper.styleBadge(cond, eq.getCondition());
        Label loc = new Label(eq.getLocation());
        loc.getStyleClass().add("helper-label");
        HBox row2 = new HBox(8, cond, loc);
        row2.setAlignment(Pos.CENTER_LEFT);

        Button viewBtn = new Button("View");
        viewBtn.getStyleClass().addAll("secondary-button", "btn-compact");
        viewBtn.setOnAction(e -> {
            Session.selectedEquipment = eq;
            SceneManager.switchTo("EquipmentDetails.fxml", "Equipment Details");
        });

        Button editBtn = new Button("Edit");
        editBtn.getStyleClass().addAll("accent-button", "btn-compact");
        editBtn.setOnAction(e -> {
            Session.editingEquipment = eq;
            SceneManager.switchTo("AddEquipment.fxml", "Edit Equipment");
        });

        Button delBtn = new Button("Delete");
        delBtn.getStyleClass().addAll("danger-outline-button", "btn-compact");
        delBtn.setOnAction(e -> deleteEquipment(eq));

        Region sp2 = new Region();
        HBox.setHgrow(sp2, Priority.ALWAYS);
        HBox actions = new HBox(6, sp2, viewBtn, editBtn, delBtn);
        actions.setAlignment(Pos.CENTER_RIGHT);

        VBox card = new VBox(6, top, meta, counts, row2, actions);
        card.getStyleClass().add("mobile-card");
        return card;
    }

    private void deleteEquipment(Equipment eq) {
        boolean ok = GuiUtil.confirm("Delete Equipment",
                "Delete \"" + eq.getName() + "\" (" + eq.getEquipmentId() + ")?",
                "This permanently removes the equipment if it has no active loans or history.");
        if (ok) {
            ValidationResult result = equipmentService.deleteEquipment(eq);
            if (!result.isValid()) GuiUtil.warn(result.getMessage());
            else GuiUtil.info("Equipment deleted.");
            refreshCards();
        }
    }

    @FXML private void handleQuickFilter() { refreshCards(); }

    @FXML
    private void handleAdd() {
        Session.editingEquipment = null;
        SceneManager.switchTo("AddEquipment.fxml", "Add Equipment");
    }

    @FXML
    private void handleSort() {
        String choice = sortFieldCombo.getValue();
        EquipmentService.SortField field;
        if ("Category".equals(choice)) field = EquipmentService.SortField.CATEGORY;
        else if ("Status".equals(choice)) field = EquipmentService.SortField.STATUS;
        else field = EquipmentService.SortField.NAME;
        displayCards(filterList(equipmentService.sortEquipment(field)));
    }

    @FXML private void handleBack() { SceneManager.toDashboard(); }
}
