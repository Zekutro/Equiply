package equiply;

import equiply.model.User;
import equiply.service.NotificationService;
import equiply.util.SceneManager;
import equiply.util.Session;
import equiply.util.SessionStore;
import javafx.application.Application;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.InputStream;

/**
 * Application entry point. Initializes SceneManager, starts the background
 * due-soon/overdue notification monitor, and restores a saved persistent
 * session ("Keep me logged in") when available.
 */
public class Main extends Application {

    @Override
    public void start(Stage primaryStage) {
        try (InputStream iconStream = getClass().getResourceAsStream("/images/equiply-icon.png")) {
            if (iconStream != null) {
                primaryStage.getIcons().add(new Image(iconStream));
            }
        } catch (Exception ignored) {
            // Keep default icon if resource cannot be loaded
        }
        SceneManager.init(primaryStage);
        NotificationService.startBackgroundMonitor(5);

        User remembered = SessionStore.restore();
        if (remembered != null) {
            Session.currentUser = remembered;
            Session.currentRole = remembered.getRole();
            SceneManager.toDashboard();
        } else {
            SceneManager.switchTo("Login.fxml", "Login");
        }
    }

    @Override
    public void stop() {
        NotificationService.stopBackgroundMonitor();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
