package equiply.util;

import equiply.model.Equipment;
import equiply.model.User;

/**
 * Holds temporary information that needs to survive moving from one
 * screen to another. Because navigation loads a brand-new FXML file (and
 * therefore a brand-new controller instance) every time, we cannot rely
 * on instance fields inside a controller to remember things like "who is
 * logged in" or "which equipment did the user click on". Session solves
 * this by storing that information in static fields that any controller
 * can read or write.
 */
public class Session {

    public static User currentUser;
    public static String currentRole; // "Student", "Faculty", or "Administrator"

    // The equipment record the user most recently selected (Browse/Inventory -> Details).
    public static Equipment selectedEquipment;

    // The equipment record currently being edited by an Administrator (Inventory -> Add/Edit form).
    public static Equipment editingEquipment;

    // Clears all session data, used when the user logs out.
    public static void clear() {
        currentUser = null;
        currentRole = null;
        selectedEquipment = null;
        editingEquipment = null;
    }
}
