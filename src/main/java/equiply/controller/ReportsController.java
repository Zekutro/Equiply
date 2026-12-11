package equiply.controller;

import equiply.model.Equipment;
import equiply.service.EquipmentService;
import equiply.service.ReportService;
import equiply.service.ReportService.ReportTable;
import equiply.util.GuiUtil;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.UiHelper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

public class ReportsController {

    private static final String INVENTORY = "Inventory summary";
    private static final String AVAILABLE = "Available vs borrowed";
    private static final String RESERVATIONS = "Reservation records";
    private static final String REQUEST_STATUS = "Approved / rejected / pending";
    private static final String TRANSACTIONS = "Borrow and return transactions";
    private static final String OVERDUE = "Overdue equipment";
    private static final String MAINTENANCE = "Maintenance history";
    private static final String USAGE = "Equipment usage summary";

    @FXML private ComboBox<String> reportCombo;
    @FXML private DatePicker fromPicker;
    @FXML private DatePicker toPicker;
    @FXML private ComboBox<String> equipmentCombo;
    @FXML private ComboBox<String> categoryCombo;
    @FXML private ComboBox<String> statusCombo;
    @FXML private Label titleLabel;
    @FXML private TableView<List<String>> reportTable;
    @FXML private Label messageLabel;

    private final ReportService reports = new ReportService();
    private final EquipmentService equipmentService = new EquipmentService();
    private ReportTable current;

    @FXML
    public void initialize() {
        reportTable.setPlaceholder(UiHelper.emptyState(
                "No records matched the selected report filters",
                "Adjust the date range, category, or status filters and click Generate Report."));

        if (Session.currentUser == null || !"Administrator".equals(Session.currentUser.getRole())) {
            messageLabel.setText("Reports are available to administrators only.");
            reportCombo.setDisable(true);
            return;
        }
        reportCombo.setItems(FXCollections.observableArrayList(INVENTORY, AVAILABLE, RESERVATIONS,
                REQUEST_STATUS, TRANSACTIONS, OVERDUE, MAINTENANCE, USAGE));
        reportCombo.setValue(INVENTORY);

        equipmentCombo.getItems().add(EquipmentService.ALL);
        for (Equipment e : equipmentService.getAllEquipment()) {
            equipmentCombo.getItems().add(e.getEquipmentId() + " - " + e.getName());
        }
        equipmentCombo.setValue(EquipmentService.ALL);

        categoryCombo.getItems().add(EquipmentService.ALL);
        categoryCombo.getItems().addAll(equipmentService.getCategories());
        categoryCombo.setValue(EquipmentService.ALL);

        statusCombo.setItems(FXCollections.observableArrayList(EquipmentService.ALL,
                "Ready", "Reserved", "Borrowed", "Under Maintenance",
                "Pending", "Approved", "Rejected", "Cancelled",
                "Returned", "Overdue", "In Progress", "Completed", "Cleared"));
        statusCombo.setValue(EquipmentService.ALL);

        reportCombo.valueProperty().addListener((obs, o, n) -> handleGenerate());
        handleGenerate();
    }

    private ReportService.Filter buildFilter() {
        String choice = equipmentCombo.getValue();
        String equipmentId = (choice == null || EquipmentService.ALL.equals(choice))
                ? null : choice.substring(0, choice.indexOf(' '));
        return new ReportService.Filter(fromPicker.getValue(), toPicker.getValue(), equipmentId,
                statusCombo.getValue(), categoryCombo.getValue());
    }

    @FXML
    private void handleGenerate() {
        messageLabel.setText("");
        if (reportCombo.getValue() == null) {
            return;
        }
        if (fromPicker.getValue() != null && toPicker.getValue() != null
                && toPicker.getValue().isBefore(fromPicker.getValue())) {
            messageLabel.setText("The 'To' date cannot be before the 'From' date.");
            return;
        }
        reports.refreshFromDatabase();
        ReportService.Filter f = buildFilter();
        LocalDateTime now = LocalDateTime.now();
        switch (reportCombo.getValue()) {
            case INVENTORY:      current = reports.inventorySummary(f); break;
            case AVAILABLE:      current = reports.availableVsBorrowed(f); break;
            case RESERVATIONS:   current = reports.reservations(f); break;
            case REQUEST_STATUS: current = reports.requestStatusSummary(f); break;
            case TRANSACTIONS:   current = reports.transactions(f, now); break;
            case OVERDUE:        current = reports.overdue(f, now); break;
            case MAINTENANCE:    current = reports.maintenanceHistory(f); break;
            default:             current = reports.usageSummary(f, now); break;
        }
        show(current);
    }

    private void show(ReportTable table) {
        titleLabel.setText(table.getTitle() + "  (" + table.size() + " row" + (table.size() == 1 ? "" : "s") + ")");
        reportTable.getColumns().clear();
        List<String> headers = table.getHeaders();
        for (int i = 0; i < headers.size(); i++) {
            final int index = i;
            String heading = headers.get(i);
            TableColumn<List<String>, String> column = new TableColumn<>(heading);
            column.setCellValueFactory(c -> new SimpleStringProperty(
                    index < c.getValue().size() ? c.getValue().get(index) : ""));
            if ("Status".equalsIgnoreCase(heading) || "Priority".equalsIgnoreCase(heading)) {
                column.setCellFactory(UiHelper.badgeCellFactory());
            }
            column.setPrefWidth(Math.max(105, heading.length() * 11 + 18));
            reportTable.getColumns().add(column);
        }
        reportTable.setItems(FXCollections.observableArrayList(table.getRows()));
    }

    @FXML
    private void handleExport() {
        if (current == null) {
            messageLabel.setText("Generate a report first.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setInitialFileName(current.getTitle().replaceAll("[^A-Za-z0-9]+", "-") + ".csv");
        File file = chooser.showSaveDialog(reportTable.getScene().getWindow());
        if (file == null) {
            return;
        }
        try {
            reports.exportCsv(current, file);
            GuiUtil.info("Report saved to " + file.getName());
        } catch (IOException ex) {
            GuiUtil.warn("Could not save the report: " + ex.getMessage());
        }
    }

    @FXML
    private void handlePrint() {
        if (current == null) {
            messageLabel.setText("Generate a report first.");
            return;
        }
        GuiUtil.showPrintableText(current.getTitle(), current.toText(),
                current.getTitle().replaceAll("[^A-Za-z0-9]+", "-") + ".txt");
    }

    @FXML
    private void handleBack() {
        SceneManager.toDashboard();
    }
}
