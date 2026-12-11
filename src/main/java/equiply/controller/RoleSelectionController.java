package equiply.controller;

import equiply.util.SceneManager;
import equiply.util.Session;
import javafx.fxml.FXML;

public class RoleSelectionController {

    // The role picked here decides which dashboard the rest of the demo
    // will use, and is stored in Session so every later screen knows it.
    @FXML
    private void selectStudent() {
        Session.currentRole = "Student";
        SceneManager.switchTo("StudentDashboard.fxml", "Student Dashboard");
    }

    @FXML
    private void selectFaculty() {
        Session.currentRole = "Faculty";
        SceneManager.switchTo("FacultyDashboard.fxml", "Faculty Dashboard");
    }

    @FXML
    private void selectAdmin() {
        Session.currentRole = "Administrator";
        SceneManager.switchTo("AdminDashboard.fxml", "Admin Dashboard");
    }
}
