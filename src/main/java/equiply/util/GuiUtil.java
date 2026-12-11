package equiply.util;

import javafx.print.PrinterJob;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputDialog;
import javafx.scene.image.Image;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Optional;

/**
 * Shared UI helpers for styled dialogs, confirmation prompts, printable receipts,
 * printing, file saving, and AWT-to-JavaFX image conversion.
 * Nothing here contains business logic.
 */
public final class GuiUtil {

    private GuiUtil() {
    }

    public static void applyStyles(DialogPane pane) {
        if (pane == null) {
            return;
        }
        URL cssUrl = GuiUtil.class.getResource("/styles.css");
        if (cssUrl != null && !pane.getStylesheets().contains(cssUrl.toExternalForm())) {
            pane.getStylesheets().add(cssUrl.toExternalForm());
        }
    }

    public static void info(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, message);
        alert.setTitle("Equiply");
        alert.setHeaderText(null);
        applyStyles(alert.getDialogPane());
        alert.showAndWait();
    }

    public static void warn(String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING, message);
        alert.setTitle("Equiply - Notice");
        alert.setHeaderText(null);
        applyStyles(alert.getDialogPane());
        alert.showAndWait();
    }

    public static boolean confirm(String title, String header, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message);
        alert.setTitle(title);
        alert.setHeaderText(header);
        applyStyles(alert.getDialogPane());
        return alert.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    // Shows the outcome of a service call (a success message is optional).
    public static void report(ValidationResult result) {
        if (result.isValid()) {
            if (!result.getMessage().isEmpty()) {
                info(result.getMessage());
            }
        } else {
            warn(result.getMessage());
        }
    }

    public static Optional<String> ask(String title, String prompt) {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle(title);
        dialog.setHeaderText(null);
        dialog.setContentText(prompt);
        applyStyles(dialog.getDialogPane());
        return dialog.showAndWait();
    }

    // A read-only monospaced text window with Print and Save buttons (used for receipts).
    public static void showPrintableText(String title, String text, String suggestedFileName) {
        TextArea area = new TextArea(text);
        area.setEditable(false);
        area.setFont(Font.font("Consolas", 12.5));
        area.setPrefColumnCount(52);
        area.setPrefRowCount(Math.min(24, text.split("\n").length + 2));
        area.getStyleClass().add("detail-textarea");

        ButtonType pdf = new ButtonType("Save as PDF");
        ButtonType print = new ButtonType("Print");
        ButtonType save = new ButtonType("Save as Text");
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle(title);
        dialog.setHeaderText(title);
        dialog.getDialogPane().setContent(area);
        dialog.getDialogPane().getButtonTypes().addAll(pdf, print, save, ButtonType.CLOSE);
        applyStyles(dialog.getDialogPane());

        // Keep the dialog open after PDF/Print/Save so the user can perform multiple actions.
        for (ButtonType type : new ButtonType[] {pdf, print, save}) {
            dialog.getDialogPane().lookupButton(type).addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
                event.consume();
                Window owner = dialog.getDialogPane().getScene().getWindow();
                if (type == pdf) {
                    String pdfName = suggestedFileName.endsWith(".txt")
                            ? suggestedFileName.substring(0, suggestedFileName.length() - 4) + ".pdf"
                            : suggestedFileName + ".pdf";
                    savePdf(pdfName, title, text, owner);
                } else if (type == print) {
                    printText(text, owner);
                } else {
                    saveText(suggestedFileName, text, owner);
                }
            });
        }
        dialog.showAndWait();
    }

    public static void savePdf(String suggestedName, String title, String content, Window owner) {
        FileChooser chooser = new FileChooser();
        chooser.setInitialFileName(suggestedName);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF Files (*.pdf)", "*.pdf"));
        File file = chooser.showSaveDialog(owner);
        if (file == null) {
            return;
        }
        try {
            PdfExporter.writeTextPdf(title, content, file);
            info("PDF saved to " + file.getName());
        } catch (IOException ex) {
            warn("Could not save PDF: " + ex.getMessage());
        }
    }

    // Prints plain text through the system print dialog.
    public static void printText(String text, Window owner) {
        Text node = new Text(text);
        node.setFont(Font.font("Monospaced", 10));
        printNode(node, owner);
    }

    public static void printNode(Node node, Window owner) {
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            warn("No printer is available on this computer. Use \"Save\" instead and print the file.");
            return;
        }
        if (job.showPrintDialog(owner)) {
            if (job.printPage(node)) {
                job.endJob();
            } else {
                warn("Printing failed.");
            }
        }
    }

    public static void saveText(String suggestedName, String content, Window owner) {
        FileChooser chooser = new FileChooser();
        chooser.setInitialFileName(suggestedName);
        File file = chooser.showSaveDialog(owner);
        if (file == null) {
            return;
        }
        try {
            Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
            info("Saved " + file.getName());
        } catch (IOException ex) {
            warn("Could not save the file: " + ex.getMessage());
        }
    }

    // Converts an AWT BufferedImage into a JavaFX Image pixel by pixel
    // (avoids needing the javafx-swing module).
    public static Image toFxImage(BufferedImage source) {
        WritableImage image = new WritableImage(source.getWidth(), source.getHeight());
        PixelWriter writer = image.getPixelWriter();
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                writer.setArgb(x, y, source.getRGB(x, y));
            }
        }
        return image;
    }
}
