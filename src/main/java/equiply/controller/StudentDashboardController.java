package equiply.controller;

import equiply.data.DataStore;
import equiply.model.BorrowingRecord;
import equiply.model.Equipment;
import equiply.model.Reservation;
import equiply.service.EquipmentService;
import equiply.service.NotificationService;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.UiHelper;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.Collections;

public class StudentDashboardController {

    @FXML private Label avatarLabel;
    @FXML private Label welcomeLabel;
    @FXML private Label availableCountValue;
    @FXML private Label reservationsCountValue;
    @FXML private Label reservationsBreakdownSub;
    @FXML private Label borrowedCountValue;
    @FXML private Label overdueSub;
    @FXML private Label unreadNotifValue;
    @FXML private VBox loansFeedBox;
    @FXML private VBox reservationsFeedBox;

    private final EquipmentService equipmentService = new EquipmentService();

    @FXML
    public void initialize() {
        String userId = null;
        if (Session.currentUser != null) {
            userId = Session.currentUser.getUserId();
            welcomeLabel.setText("Hello, " + Session.currentUser.getName());
            if (avatarLabel != null) {
                avatarLabel.setText(UiHelper.initials(Session.currentUser.getName()));
            }
        }
        NotificationService ns = new NotificationService();
        ns.generateDueNotifications();
        int unread = userId == null ? 0 : ns.countUnread(userId);
        unreadNotifValue.setText(String.valueOf(unread));

        loadDashboardData(userId);
    }

    private void loadDashboardData(String userId) {
        int readyCount = 0;
        for (Equipment e : equipmentService.getAllEquipment()) {
            if ("Ready".equals(e.getAvailabilityStatus())) readyCount++;
        }
        availableCountValue.setText(String.valueOf(readyCount));

        ArrayList<Reservation> myRes = new ArrayList<>();
        int pending = 0, approved = 0;
        if (userId != null) {
            for (Reservation r : DataStore.getInstance().getReservationsRaw()) {
                if (userId.equals(r.getRequesterId())) {
                    myRes.add(r);
                    if ("Pending".equals(r.getStatus())) pending++;
                    else if ("Approved".equals(r.getStatus())) approved++;
                }
            }
        }
        reservationsCountValue.setText(String.valueOf(myRes.size()));
        reservationsBreakdownSub.setText(pending + " pending • " + approved + " approved");
        Collections.reverse(myRes);

        ArrayList<BorrowingRecord> activeLoans = new ArrayList<>();
        int overdue = 0;
        if (userId != null) {
            for (BorrowingRecord b : DataStore.getInstance().getBorrowingHistoryRaw()) {
                if (userId.equals(b.getBorrowerId()) && !"Returned".equals(b.getDisplayStatus())) {
                    activeLoans.add(b);
                    if ("Overdue".equals(b.getDisplayStatus())) overdue++;
                }
            }
        }
        borrowedCountValue.setText(String.valueOf(activeLoans.size()));
        overdueSub.setText(overdue == 0 ? "On track" : overdue + " overdue!");

        // Active loans mobile cards
        loansFeedBox.getChildren().clear();
        if (activeLoans.isEmpty()) {
            VBox empty = new VBox(UiHelper.emptyState("No active loans", "Borrowed items and return deadlines will appear here."));
            empty.getStyleClass().add("mobile-card");
            loansFeedBox.getChildren().add(empty);
        } else {
            for (int i = 0; i < Math.min(3, activeLoans.size()); i++) {
                BorrowingRecord b = activeLoans.get(i);
                Label title = new Label(b.getEquipmentName());
                title.getStyleClass().add("card-title");
                Label badge = new Label(b.getDisplayStatus());
                UiHelper.styleBadge(badge, b.getDisplayStatus());
                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);
                HBox row = new HBox(8, title, sp, badge);
                row.setAlignment(Pos.CENTER_LEFT);

                Label due = new Label("Due: " + b.getExpectedReturn() + " " + b.getExpectedReturnTime());
                due.getStyleClass().add("helper-label");

                VBox card = new VBox(4, row, due);
                card.getStyleClass().add("mobile-card-interactive");
                if ("Overdue".equals(b.getDisplayStatus())) card.getStyleClass().add("mobile-card-overdue");
                card.setOnMouseClicked(e -> handleBorrowed());
                loansFeedBox.getChildren().add(card);
            }
        }

        // Recent reservations mobile cards
        reservationsFeedBox.getChildren().clear();
        if (myRes.isEmpty()) {
            VBox empty = new VBox(UiHelper.emptyState("No reservations yet", "Tap \"+ New Reservation\" to book campus equipment."));
            empty.getStyleClass().add("mobile-card");
            reservationsFeedBox.getChildren().add(empty);
        } else {
            for (int i = 0; i < Math.min(3, myRes.size()); i++) {
                Reservation r = myRes.get(i);
                Label title = new Label(r.getEquipmentName());
                title.getStyleClass().add("card-title");
                Label badge = new Label(r.getStatus());
                UiHelper.styleBadge(badge, r.getStatus());
                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);
                HBox row = new HBox(8, title, sp, badge);
                row.setAlignment(Pos.CENTER_LEFT);

                Label prio = new Label(r.getPriorityLabel());
                UiHelper.styleBadge(prio, r.getPriorityLabel());
                Label date = new Label(r.getReservationDate() + " " + r.getStartTime());
                date.getStyleClass().add("helper-label");
                HBox meta = new HBox(8, prio, date);
                meta.setAlignment(Pos.CENTER_LEFT);

                VBox card = new VBox(6, row, meta);
                card.getStyleClass().add("mobile-card-interactive");
                card.setOnMouseClicked(e -> handleMyReservations());
                reservationsFeedBox.getChildren().add(card);
            }
        }
    }

    @FXML private void handleBrowse() { SceneManager.switchTo("BrowseEquipment.fxml", "Browse Equipment"); }
    @FXML private void handleSearch() { SceneManager.switchTo("SearchEquipment.fxml", "Search Equipment"); }

    @FXML
    private void handleMakeReservation() {
        Session.selectedEquipment = null;
        SceneManager.switchTo("ReservationForm.fxml", "New Reservation");
    }

    @FXML private void handleMyReservations() { SceneManager.switchTo("MyReservations.fxml", "My Reservations"); }
    @FXML private void handleBorrowed() { SceneManager.switchTo("BorrowingRecords.fxml", "My Loans"); }
    @FXML private void handleNotifications() { SceneManager.switchTo("Notifications.fxml", "Notifications"); }
    @FXML private void handleReportDamage() { SceneManager.switchTo("MaintenanceReport.fxml", "Report Issue"); }
    @FXML private void handleProfile() { SceneManager.switchTo("Profile.fxml", "Profile"); }

    @FXML
    private void handleLogout() {
        Session.clear();
        SceneManager.switchTo("Login.fxml", "Login");
    }
}
