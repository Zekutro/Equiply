package equiply.controller;

import equiply.model.Notification;
import equiply.service.NotificationService;
import equiply.util.GuiUtil;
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

import java.util.List;

public class NotificationsController {

    @FXML private Label summaryLabel;
    @FXML private VBox notifCardsBox;

    private final NotificationService notificationService = new NotificationService();

    @FXML
    public void initialize() {
        notificationService.generateDueNotifications();
        loadNotifications();
    }

    private String currentUserId() {
        return Session.currentUser == null ? null : Session.currentUser.getUserId();
    }

    private void loadNotifications() {
        String userId = currentUserId();
        notifCardsBox.getChildren().clear();
        if (userId == null) {
            summaryLabel.setText("Not logged in.");
            return;
        }
        List<Notification> list = notificationService.getNotificationsFor(userId);
        summaryLabel.setText(list.size() + " total  •  " + notificationService.countUnread(userId) + " unread");

        if (list.isEmpty()) {
            VBox empty = new VBox(UiHelper.emptyState(
                    "You're all caught up!",
                    "Approvals, return reminders, and maintenance alerts will appear here."));
            empty.getStyleClass().add("mobile-card");
            notifCardsBox.getChildren().add(empty);
            return;
        }
        for (Notification n : list) {
            notifCardsBox.getChildren().add(buildNotificationCard(n));
        }
    }

    private VBox buildNotificationCard(Notification n) {
        boolean unread = "Unread".equalsIgnoreCase(n.getReadLabel());

        Label typeBadge = new Label(n.getType());
        UiHelper.styleBadge(typeBadge, n.getType());
        Label stateBadge = new Label(n.getReadLabel());
        UiHelper.styleBadge(stateBadge, n.getReadLabel());
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox top = new HBox(8, typeBadge, sp, stateBadge);
        top.setAlignment(Pos.CENTER_LEFT);

        Label msg = new Label(n.getMessage());
        msg.setWrapText(true);
        msg.setStyle(unread
                ? "-fx-font-weight: bold; -fx-text-fill: #0F172A; -fx-font-size: 12.5px;"
                : "-fx-text-fill: #334155; -fx-font-size: 12.5px;");

        Label time = new Label(n.getTimestampText());
        time.getStyleClass().add("helper-label");

        VBox card = new VBox(6, top, msg, time);
        card.getStyleClass().add("mobile-card-interactive");
        if (unread) {
            card.getStyleClass().add("mobile-card-unread");
        }
        card.setOnMouseClicked(e -> {
            notificationService.markRead(n);
            loadNotifications();
            GuiUtil.info(n.getType() + "  —  " + n.getTimestampText() + "\n\n" + n.getMessage());
        });
        return card;
    }

    @FXML
    private void handleMarkAllRead() {
        if (currentUserId() == null) return;
        notificationService.markAllRead(currentUserId());
        loadNotifications();
    }

    @FXML private void handleBack() { SceneManager.toDashboard(); }
}
