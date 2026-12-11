package equiply.controller;

import equiply.model.Equipment;
import equiply.service.EquipmentService;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.UiHelper;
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

public class SearchEquipmentController {

    @FXML private TextField searchField;
    @FXML private ComboBox<String> categoryCombo;
    @FXML private ComboBox<String> statusCombo;
    @FXML private ComboBox<String> sortFieldCombo;
    @FXML private Label countLabel;
    @FXML private VBox resultsBox;

    private final EquipmentService equipmentService = new EquipmentService();

    @FXML
    public void initialize() {
        sortFieldCombo.setItems(FXCollections.observableArrayList("Name", "Category", "Status"));
        sortFieldCombo.setValue("Name");

        equipmentService.getAllEquipment();
        ArrayList<String> categories = new ArrayList<>();
        categories.add(EquipmentService.ALL);
        categories.addAll(equipmentService.getCategories());
        categoryCombo.setItems(FXCollections.observableArrayList(categories));
        categoryCombo.setValue(EquipmentService.ALL);
        statusCombo.setItems(FXCollections.observableArrayList(EquipmentService.STATUS_FILTERS));
        statusCombo.setValue(EquipmentService.ALL);

        categoryCombo.valueProperty().addListener((obs, o, n) -> applyFilters());
        statusCombo.valueProperty().addListener((obs, o, n) -> applyFilters());
        applyFilters();
    }

    private void applyFilters() {
        String keyword = searchField.getText() == null ? "" : searchField.getText().trim();
        ArrayList<Equipment> rows = equipmentService.filterEquipment(keyword, categoryCombo.getValue(), statusCombo.getValue());
        countLabel.setText(rows.size() + " item" + (rows.size() == 1 ? "" : "s"));

        resultsBox.getChildren().clear();
        if (rows.isEmpty()) {
            VBox empty = new VBox(UiHelper.emptyState(
                    "No matching equipment",
                    "Try clearing the filters or searching with another keyword."));
            empty.getStyleClass().add("mobile-card");
            resultsBox.getChildren().add(empty);
            return;
        }
        for (Equipment eq : rows) {
            resultsBox.getChildren().add(buildResultCard(eq));
        }
    }

    private VBox buildResultCard(Equipment eq) {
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

        Label sub = new Label(eq.getEquipmentId() + " • " + eq.getCategory() + " • " + eq.getLocation());
        sub.getStyleClass().add("helper-label");
        sub.setWrapText(true);

        Label summary = new Label(eq.getUnitSummary() + "  |  Condition: " + eq.getCondition());
        summary.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #334155;");
        summary.setWrapText(true);

        Button detailsBtn = new Button("Details");
        detailsBtn.getStyleClass().addAll("secondary-button", "btn-compact");
        detailsBtn.setOnAction(e -> {
            Session.selectedEquipment = eq;
            SceneManager.switchTo("EquipmentDetails.fxml", "Equipment Details");
        });

        HBox actions = new HBox(8);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getChildren().add(detailsBtn);

        boolean canReserve = Session.currentUser != null && !"Maintenance".equals(Session.currentUser.getRole());
        if (canReserve) {
            Button resBtn = new Button("Reserve");
            resBtn.getStyleClass().addAll("primary-button", "btn-compact");
            resBtn.setDisable(!eq.isReservable());
            resBtn.setOnAction(e -> {
                if (!eq.isReservable()) {
                    GuiUtil.warn(eq.getName() + " is " + eq.getAvailabilityStatus() + " and cannot be reserved.");
                    return;
                }
                Session.selectedEquipment = eq;
                SceneManager.switchTo("ReservationForm.fxml", "New Reservation");
            });
            actions.getChildren().add(resBtn);
        }

        VBox card = new VBox(6, top, sub, summary, actions);
        card.getStyleClass().add("mobile-card-interactive");
        card.setOnMouseClicked(e -> {
            Session.selectedEquipment = eq;
            SceneManager.switchTo("EquipmentDetails.fxml", "Equipment Details");
        });
        return card;
    }

    @FXML private void handleSearch() { applyFilters(); }

    @FXML
    private void handleSort() {
        String choice = sortFieldCombo.getValue();
        EquipmentService.SortField field;
        if ("Category".equals(choice)) field = EquipmentService.SortField.CATEGORY;
        else if ("Status".equals(choice)) field = EquipmentService.SortField.STATUS;
        else field = EquipmentService.SortField.NAME;
        equipmentService.sortEquipment(field);
        applyFilters();
    }

    @FXML
    private void handleClear() {
        searchField.clear();
        categoryCombo.setValue(EquipmentService.ALL);
        statusCombo.setValue(EquipmentService.ALL);
        applyFilters();
    }

    @FXML private void handleBack() { SceneManager.toDashboard(); }
}
