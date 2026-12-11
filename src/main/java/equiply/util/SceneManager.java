package equiply.util;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;

/**
 * Mobile-first screen navigator.
 *
 * Uses smartphone proportions (420 x 820) across the entire application,
 * wrapping authenticated screens in the mobile AppShell (top mobile header +
 * dark-navy bottom navigation bar). Window remains resizable so users can
 * test portrait and landscape mobile viewports.
 */
public class SceneManager {

    private static Stage primaryStage;
    private static Runnable onLeaveHook;

    private static final double MOBILE_WIDTH = 420;
    private static final double MOBILE_HEIGHT = 820;

    public static void init(Stage stage) {
        primaryStage = stage;
        primaryStage.setMinWidth(360);
        primaryStage.setMinHeight(640);
        primaryStage.setResizable(true);
        primaryStage.setOnCloseRequest(e -> runLeaveHook());
    }

    public static void setOnLeaveHook(Runnable hook) {
        onLeaveHook = hook;
    }

    private static void runLeaveHook() {
        if (onLeaveHook != null) {
            Runnable hook = onLeaveHook;
            onLeaveHook = null;
            try {
                hook.run();
            } catch (Exception ignored) {
                // Best effort cleanup
            }
        }
    }

    public static void switchTo(String fxmlFile, String title) {
        loadScreen(fxmlFile, title);
    }

    // Preserved for compatibility with existing controller calls; all screens
    // render natively inside the mobile-first layout.
    public static void switchToWide(String fxmlFile, String title) {
        loadScreen(fxmlFile, title);
    }

    private static void loadScreen(String fxmlFile, String title) {
        runLeaveHook();
        try {
            URL fxmlUrl = SceneManager.class.getResource("/fxml/" + fxmlFile);
            FXMLLoader loader = new FXMLLoader(fxmlUrl);
            Parent screenRoot = loader.load();

            boolean isAuthScreen = "Login.fxml".equals(fxmlFile) || "RoleSelection.fxml".equals(fxmlFile);
            Parent finalRoot = isAuthScreen ? screenRoot : AppShell.wrap(screenRoot, fxmlFile, title);

            Scene existing = primaryStage.getScene();
            if (existing == null) {
                Scene scene = new Scene(finalRoot, MOBILE_WIDTH, MOBILE_HEIGHT);
                applyStylesheet(scene);
                primaryStage.setScene(scene);
                primaryStage.centerOnScreen();
            } else {
                existing.setRoot(finalRoot);
                applyStylesheet(existing);
            }

            primaryStage.setTitle("Equiply - " + title);
            if (!primaryStage.isShowing()) {
                primaryStage.show();
            }
        } catch (IOException e) {
            e.printStackTrace();
            GuiUtil.warn("Could not open screen \"" + title + "\": " + e.getMessage());
        }
    }

    private static void applyStylesheet(Scene scene) {
        URL cssUrl = SceneManager.class.getResource("/styles.css");
        if (cssUrl != null && !scene.getStylesheets().contains(cssUrl.toExternalForm())) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }
    }

    public static void toDashboard() {
        if (Session.currentRole == null) {
            switchTo("Login.fxml", "Login");
        } else if (Session.currentRole.equals("Student")) {
            switchTo("StudentDashboard.fxml", "Student Dashboard");
        } else if (Session.currentRole.equals("Maintenance")) {
            switchTo("MaintenanceDashboard.fxml", "Maintenance Dashboard");
        } else if (Session.currentRole.equals("Faculty")) {
            switchTo("FacultyDashboard.fxml", "Faculty Dashboard");
        } else {
            switchTo("AdminDashboard.fxml", "Admin Dashboard");
        }
    }
}
