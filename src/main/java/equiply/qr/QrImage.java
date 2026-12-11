package equiply.qr;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * Turns a QR module grid into a picture (BufferedImage / PNG file).
 * Uses only the JDK's java.awt.image + javax.imageio (no JavaFX), so it also
 * works in the headless test run. JavaFX screens convert the result with
 * SwingFXUtils or by writing the PNG to disk and loading it.
 */
public final class QrImage {

    private QrImage() {
    }

    // scale = pixels per module, border = quiet-zone modules (the spec asks for 4).
    public static BufferedImage render(boolean[][] modules, int scale, int border) {
        int size = modules.length;
        int pixels = (size + border * 2) * scale;
        BufferedImage image = new BufferedImage(pixels, pixels, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < pixels; y++) {
            for (int x = 0; x < pixels; x++) {
                int mx = x / scale - border;
                int my = y / scale - border;
                boolean dark = mx >= 0 && my >= 0 && mx < size && my < size && modules[my][mx];
                image.setRGB(x, y, dark ? Color.BLACK.getRGB() : Color.WHITE.getRGB());
            }
        }
        return image;
    }

    public static BufferedImage render(String text, int scale) {
        return render(QrCodeEncoder.encode(text), scale, 4);
    }

    public static void writePng(String text, int scale, File file) throws IOException {
        ImageIO.write(render(text, scale), "png", file);
    }
}
