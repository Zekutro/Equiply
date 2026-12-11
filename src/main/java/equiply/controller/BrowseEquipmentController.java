package equiply.controller;

import equiply.model.Equipment;
import equiply.service.EquipmentService;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.UiHelper;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

public class BrowseEquipmentController {

    @FXML private TextField filterField;
    @FXML private Label countLabel;
    @FXML private VBox cardsBox;

    private final EquipmentService equipmentService = new EquipmentService();
    private List<Equipment> cachedAll = new ArrayList<>();

    @FXML
    public void initialize() {
        cachedAll = equipmentService.getAllEquipment();
        if (filterField != null) {
            filterField.textProperty().addListener((obs, o, n) -> applyFilter());
        }
        applyFilter();
    }

    private void applyFilter() {
        String q = filterField == null || filterField.getText() == null
                ? "" : filterField.getText().trim().toLowerCase();
        ArrayList<Equipment> shown = new ArrayList<>();
        for (Equipment e : cachedAll) {
            if (q.isEmpty()
                    || (e.getName() != null && e.getName().toLowerCase().contains(q))
                    || (e.getCategory() != null && e.getCategory().toLowerCase().contains(q))
                    || (e.getEquipmentId() != null && e.getEquipmentId().toLowerCase().contains(q))) {
                shown.add(e);
            }
        }

        countLabel.setText(shown.size() + " equipment item" + (shown.size() == 1 ? "" : "s"));
        cardsBox.getChildren().clear();
        if (shown.isEmpty()) {
            VBox empty = new VBox(UiHelper.emptyState("No equipment found", "Try a different search keyword."));
            empty.getStyleClass().add("mobile-card");
            cardsBox.getChildren().add(empty);
            return;
        }
        for (Equipment eq : shown) {
            cardsBox.getChildren().add(buildEquipmentCard(eq));
        }
    }

    private VBox buildEquipmentCard(Equipment eq) {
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

        Label units = new Label("Available: " + eq.getAvailableCount() + " / " + eq.getQuantity()
                + "   •   " + eq.getLocation());
        units.setStyle("-fx-font-size: 12px; -fx-text-fill: #334155;");

        Button detailsBtn = new Button("Details");
        detailsBtn.getStyleClass().addAll("secondary-button", "btn-compact");
        detailsBtn.setOnAction(e -> {
            Session.selectedEquipment = eq;
            SceneManager.switchTo("EquipmentDetails.fxml", "Equipment Details");
        });

        Button reserveBtn = new Button("Reserve");
        reserveBtn.getStyleClass().addAll("primary-button", "btn-compact");
        reserveBtn.setDisable(!eq.isReservable());
        reserveBtn.setOnAction(e -> {
            if (!eq.isReservable()) {
                GuiUtil.warn(eq.getName() + " is " + eq.getAvailabilityStatus() + " and cannot be reserved.");
                return;
            }
            Session.selectedEquipment = eq;
            SceneManager.switchTo("ReservationForm.fxml", "New Reservation");
        });

        Region sp2 = new Region();
        HBox.setHgrow(sp2, Priority.ALWAYS);
        HBox actions = new HBox(8, sp2, detailsBtn, reserveBtn);
        actions.setAlignment(Pos.CENTER_RIGHT);

        VBox card = new VBox(6, top, meta, units, actions);
        card.getStyleClass().add("mobile-card-interactive");
        card.setOnMouseClicked(e -> {
            Session.selectedEquipment = eq;
            SceneManager.switchTo("EquipmentDetails.fxml", "Equipment Details");
        });
        return card;
    }

    @FXML
    private void handleOpenSearch() {
        SceneManager.switchTo("SearchEquipment.fxml", "Search Equipment");
    }

    @FXML
    private void handleBack() {
        SceneManager.toDashboard();
    }
}
