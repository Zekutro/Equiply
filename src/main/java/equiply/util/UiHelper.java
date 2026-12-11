package equiply.util;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Callback;

/**
 * Reusable JavaFX UI builders for the EQUIPLY Phase 3 design system:
 * brand logo mark, tri-color wordmark, status/priority pill badges,
 * avatar initials, and empty-state placeholders.
 */
public final class UiHelper {

    private UiHelper() {
    }

    /** Tri-color EQUIPLY wordmark matching the GUI reference (EQ coral, UIP cyan, LY amber). */
    public static HBox createWordmark(double fontSize) {
        Label eq = new Label("EQ");
        Label uip = new Label("UIP");
        Label ly = new Label("LY");
        String base = "-fx-font-weight: 900; -fx-font-size: " + fontSize + "px;";
        eq.setStyle(base + " -fx-text-fill: #FF6B5B;");
        uip.setStyle(base + " -fx-text-fill: #00BDD6;");
        ly.setStyle(base + " -fx-text-fill: #F9C432;");
        HBox box = new HBox(0, eq, uip, ly);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /** Geometric 4-tile EQUIPLY logo mark (coral, cyan, amber, blue calendar tile). */
    public static Node createLogoMark(double scale) {
        double gap = 3.5 * scale;
        double topSize = 18 * scale;
        double arc = 5 * scale;

        Rectangle coral = new Rectangle(topSize, topSize, Color.web("#FF6B5B"));
        coral.setArcWidth(arc);
        coral.setArcHeight(arc);

        Rectangle cyan = new Rectangle(topSize, topSize, Color.web("#00BDD6"));
        cyan.setArcWidth(arc);
        cyan.setArcHeight(arc);

        Rectangle amber = new Rectangle(11 * scale, 19 * scale, Color.web("#F9C432"));
        amber.setArcWidth(arc);
        amber.setArcHeight(arc);

        // Mini calendar tile
        StackPane calendar = new StackPane();
        Rectangle calBg = new Rectangle(22 * scale, 19 * scale, Color.web("#1D9BF0"));
        calBg.setArcWidth(arc);
        calBg.setArcHeight(arc);
        Rectangle calInner = new Rectangle(17 * scale, 12 * scale, Color.WHITE);
        calInner.setArcWidth(2.5 * scale);
        calInner.setArcHeight(2.5 * scale);
        calInner.setTranslateY(1.8 * scale);

        GridPane dots = new GridPane();
        dots.setHgap(2.4 * scale);
        dots.setVgap(2.2 * scale);
        dots.setAlignment(Pos.CENTER);
        dots.setTranslateY(1.8 * scale);
        for (int r = 0; r < 2; r++) {
            for (int c = 0; c < 3; c++) {
                dots.add(new Circle(1.3 * scale, Color.web("#1D9BF0")), c, r);
            }
        }
        calendar.getChildren().addAll(calBg, calInner, dots);

        HBox topRow = new HBox(gap, coral, cyan);
        topRow.setAlignment(Pos.CENTER_LEFT);
        HBox bottomRow = new HBox(gap, amber, calendar);
        bottomRow.setAlignment(Pos.CENTER_LEFT);

        VBox mark = new VBox(gap, topRow, bottomRow);
        mark.setAlignment(Pos.CENTER_LEFT);
        return mark;
    }

    /** Full brand lockup: logo mark + tri-color wordmark. */
    public static HBox createBrandLockup(double logoScale, double wordmarkSize) {
        HBox box = new HBox(10, createLogoMark(logoScale), createWordmark(wordmarkSize));
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /** Returns 1-2 uppercase initials from a full name for avatar circles. */
    public static String initials(String fullName) {
        if (fullName == null || fullName.trim().isEmpty()) {
            return "U";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase();
    }

    /** Applies the appropriate semantic pill badge class to a Label based on status/priority text. */
    public static void styleBadge(Label badge, String value) {
        badge.getStyleClass().removeAll(
                "badge", "badge-success", "badge-warning", "badge-info",
                "badge-purple", "badge-danger", "badge-neutral",
                "badge-p1", "badge-p2", "badge-p3", "badge-p4");
        badge.getStyleClass().add("badge");
        if (value == null || value.trim().isEmpty()) {
            badge.getStyleClass().add("badge-neutral");
            return;
        }
        String v = value.trim().toLowerCase();
        if (v.startsWith("p1") || v.contains("critical")) {
            badge.getStyleClass().add("badge-p1");
        } else if (v.startsWith("p2") || v.equals("high")) {
            badge.getStyleClass().add("badge-p2");
        } else if (v.startsWith("p3") || v.contains("moderate")) {
            badge.getStyleClass().add("badge-p3");
        } else if (v.startsWith("p4") || v.equals("low")) {
            badge.getStyleClass().add("badge-p4");
        } else if (v.equals("ready") || v.equals("available") || v.equals("approved")
                || v.equals("completed") || v.equals("cleared") || v.equals("returned") || v.equals("good")) {
            badge.getStyleClass().add("badge-success");
        } else if (v.equals("pending") || v.equals("in progress") || v.equals("fair") || v.equals("unread")) {
            badge.getStyleClass().add("badge-warning");
        } else if (v.equals("reserved") || v.equals("assigned") || v.equals("checkout")) {
            badge.getStyleClass().add("badge-info");
        } else if (v.equals("borrowed") || v.equals("checked out")) {
            badge.getStyleClass().add("badge-purple");
        } else if (v.equals("overdue") || v.equals("rejected") || v.equals("under maintenance")
                || v.equals("unavailable") || v.equals("poor") || v.equals("needs maintenance")) {
            badge.getStyleClass().add("badge-danger");
        } else {
            badge.getStyleClass().add("badge-neutral");
        }
    }

    /** TableCell factory that renders string values as color-coded rounded pill badges. */
    public static <T> Callback<TableColumn<T, String>, TableCell<T, String>> badgeCellFactory() {
        return col -> new TableCell<T, String>() {
            private final Label badge = new Label();

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || item.trim().isEmpty()) {
                    setGraphic(null);
                    setText(null);
                } else {
                    badge.setText(item);
                    styleBadge(badge, item);
                    setGraphic(badge);
                    setText(null);
                }
            }
        };
    }

    /** Styled empty-state placeholder for TableViews. */
    public static VBox emptyState(String title, String subtitle) {
        Label t = new Label(title);
        t.getStyleClass().add("empty-state-title");
        Label s = new Label(subtitle);
        s.getStyleClass().add("empty-state-sub");
        s.setWrapText(true);
        VBox box = new VBox(4, t, s);
        box.getStyleClass().add("empty-state-box");
        return box;
    }
}
