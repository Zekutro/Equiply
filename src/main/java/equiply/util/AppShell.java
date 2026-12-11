package equiply.util;

import equiply.service.NotificationService;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Mobile-first application shell wrapping all authenticated EQUIPLY screens:
 *   - Top Mobile Header Bar: EQUIPLY tri-color brand (on root dashboards) OR
 *     Back chevron + page title (on sub-screens), plus live Notifications pill
 *   - Center: vertically scrollable mobile content area
 *   - Bottom Navigation Bar (dark navy #0B1A33, matching GUI_REFERENCE.zip)
 *     tailored to each user role
 */
public final class AppShell {

    private AppShell() {
    }

    public static Parent wrap(Parent content, String activeFxml, String pageTitle) {
        BorderPane shell = new BorderPane();
        shell.getStyleClass().add("mobile-shell");

        String userId = Session.currentUser == null ? null : Session.currentUser.getUserId();
        int unread = 0;
        if (userId != null) {
            try {
                NotificationService ns = new NotificationService();
                ns.generateDueNotifications();
                unread = ns.countUnread(userId);
            } catch (Exception ignored) {
                // Keep UI resilient
            }
        }

        shell.setTop(buildTopBar(activeFxml, pageTitle, unread));
        shell.setCenter(content);
        shell.setBottom(buildBottomNav(activeFxml));
        return shell;
    }

    private static boolean isRootDashboard(String fxml) {
        return "AdminDashboard.fxml".equals(fxml)
                || "StudentDashboard.fxml".equals(fxml)
                || "FacultyDashboard.fxml".equals(fxml)
                || "MaintenanceDashboard.fxml".equals(fxml);
    }

    private static HBox buildTopBar(String activeFxml, String pageTitle, int unreadCount) {
        HBox bar = new HBox(10);
        bar.getStyleClass().add("mobile-top-bar");
        bar.setAlignment(Pos.CENTER_LEFT);

        if (isRootDashboard(activeFxml)) {
            HBox brand = UiHelper.createBrandLockup(0.65, 19);
            bar.getChildren().add(brand);
        } else {
            Button backBtn = new Button("<");
            backBtn.getStyleClass().add("mobile-back-btn");
            backBtn.setStyle("-fx-padding: 0;");
            backBtn.setOnAction(e -> SceneManager.toDashboard());

            Label title = new Label(pageTitle);
            title.getStyleClass().add("mobile-header-title");
            Label sub = new Label(shortSubtitleFor(activeFxml));
            sub.getStyleClass().add("mobile-header-sub");
            VBox titleBox = new VBox(1, title, sub);
            bar.getChildren().addAll(backBtn, titleBox);
        }

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button notifBtn = new Button(unreadCount > 0 ? "Alerts (" + unreadCount + ")" : "Alerts");
        notifBtn.getStyleClass().add("mobile-notif-btn");
        if (unreadCount > 0) {
            notifBtn.getStyleClass().add("mobile-notif-btn-unread");
        }
        notifBtn.setOnAction(e -> SceneManager.switchTo("Notifications.fxml", "Notifications"));

        bar.getChildren().addAll(spacer, notifBtn);
        return bar;
    }

    private static HBox buildBottomNav(String activeFxml) {
        HBox nav = new HBox(4);
        nav.getStyleClass().add("bottom-nav");
        nav.setAlignment(Pos.CENTER);

        String role = Session.currentRole == null ? "" : Session.currentRole;

        if ("Administrator".equals(role)) {
            addTab(nav, "Home", "AdminDashboard.fxml", "Admin Dashboard", activeFxml);
            addTab(nav, "Inventory", "EquipmentInventory.fxml", "Inventory", activeFxml);
            addTab(nav, "Queue", "AdminReservationRequests.fxml", "Queue", activeFxml);
            addTab(nav, "Scan QR", "QrScan.fxml", "QR Scanner", activeFxml);
            addTab(nav, "Profile", "Profile.fxml", "Profile", activeFxml);
        } else if ("Maintenance".equals(role)) {
            addTab(nav, "Home", "MaintenanceDashboard.fxml", "Maintenance", activeFxml);
            addTab(nav, "Tickets", "MaintenanceRequests.fxml", "Maintenance Queue", activeFxml);
            addTab(nav, "Report", "MaintenanceReport.fxml", "Report Issue", activeFxml);
            addTab(nav, "Catalog", "SearchEquipment.fxml", "Equipment", activeFxml);
            addTab(nav, "Profile", "Profile.fxml", "Profile", activeFxml);
        } else {
            // Student & Faculty
            String dashFxml = "Faculty".equals(role) ? "FacultyDashboard.fxml" : "StudentDashboard.fxml";
            String dashTitle = "Faculty".equals(role) ? "Faculty Dashboard" : "Student Dashboard";
            addTab(nav, "Home", dashFxml, dashTitle, activeFxml);
            addTab(nav, "Browse", "BrowseEquipment.fxml", "Browse", activeFxml);
            addTab(nav, "Reserve", "ReservationForm.fxml", "New Reservation", activeFxml, () -> {
                Session.selectedEquipment = null;
                SceneManager.switchTo("ReservationForm.fxml", "New Reservation");
            });
            addTab(nav, "Loans", "BorrowingRecords.fxml", "My Loans", activeFxml);
            addTab(nav, "Profile", "Profile.fxml", "Profile", activeFxml);
        }

        return nav;
    }

    private static void addTab(HBox nav, String label, String fxml, String title, String activeFxml) {
        addTab(nav, label, fxml, title, activeFxml, () -> SceneManager.switchTo(fxml, title));
    }

    private static void addTab(HBox nav, String label, String fxml, String title,
                               String activeFxml, Runnable action) {
        Button btn = new Button(label);
        btn.getStyleClass().add("bottom-nav-btn");
        HBox.setHgrow(btn, Priority.ALWAYS);
        boolean active = fxml.equals(activeFxml)
                || ("EquipmentDetails.fxml".equals(activeFxml)
                    && ("BrowseEquipment.fxml".equals(fxml) || "EquipmentInventory.fxml".equals(fxml)))
                || ("AddEquipment.fxml".equals(activeFxml) && "EquipmentInventory.fxml".equals(fxml))
                || ("SearchEquipment.fxml".equals(activeFxml) && "BrowseEquipment.fxml".equals(fxml))
                || ("MyReservations.fxml".equals(activeFxml) && "ReservationForm.fxml".equals(fxml));
        if (active) {
            btn.getStyleClass().add("bottom-nav-btn-active");
        }
        btn.setOnAction(e -> action.run());
        nav.getChildren().add(btn);
    }

    private static String shortSubtitleFor(String fxml) {
        if (fxml == null) return "Equiply Mobile";
        switch (fxml) {
            case "EquipmentInventory.fxml": return "Manage campus catalog";
            case "AddEquipment.fxml": return "Register or edit item";
            case "BrowseEquipment.fxml": return "Available campus gear";
            case "SearchEquipment.fxml": return "Filter & sort catalog";
            case "EquipmentDetails.fxml": return "Specs & live unit counts";
            case "ReservationForm.fxml": return "Schedule equipment booking";
            case "MyReservations.fxml": return "Requests & receipts";
            case "AdminReservationRequests.fxml": return "Priority queue (P1–P4 FIFO)";
            case "BorrowingRecords.fxml": return "Active loans & returns";
            case "QrScan.fxml": return "Scan & confirm transaction";
            case "QrCodes.fxml": return "Generate & print QR labels";
            case "MaintenanceRequests.fxml": return "Repair tickets & clearance";
            case "MaintenanceReport.fxml": return "Report damaged equipment";
            case "Notifications.fxml": return "Alerts & reminders";
            case "Reports.fxml": return "Live reports & CSV export";
            case "Profile.fxml": return "Account & session";
            default: return "Campus Equipment Hub";
        }
    }
}
