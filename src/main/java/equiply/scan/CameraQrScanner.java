package equiply.scan;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Camera-based QR scanning for the JavaFX app.
 *
 * Uses webcam-capture (com.github.sarxos.webcam.Webcam) and ZXing core
 * (com.google.zxing) via reflection so the application compiles and runs cleanly
 * even when those optional camera JARs are not on the classpath, while still
 * enabling live webcam QR decoding whenever they are present.
 */
public class CameraQrScanner {

    public interface Listener {
        void onFrame(BufferedImage frame);
        void onCode(String text);
        void onError(String message);
    }

    private static final long REPEAT_SUPPRESS_MS = 3000;

    private volatile boolean running;
    private Thread worker;
    private Object webcam;

    public static boolean isCameraAvailable() {
        try {
            Class<?> webcamClass = Class.forName("com.github.sarxos.webcam.Webcam");
            Method getDefault = webcamClass.getMethod("getDefault");
            return getDefault.invoke(null) != null;
        } catch (Throwable ex) {
            return false;
        }
    }

    public synchronized void start(Listener listener) {
        if (running) {
            return;
        }
        try {
            Class<?> webcamClass = Class.forName("com.github.sarxos.webcam.Webcam");
            webcam = webcamClass.getMethod("getDefault").invoke(null);
            if (webcam == null) {
                listener.onError("No camera was found. Use the manual equipment ID lookup instead.");
                return;
            }
            webcamClass.getMethod("setViewSize", Dimension.class).invoke(webcam, new Dimension(640, 480));
            webcamClass.getMethod("open").invoke(webcam);
        } catch (Throwable ex) {
            listener.onError("The camera could not be opened (or camera libraries are not installed). "
                    + "Use the manual equipment ID lookup instead.");
            return;
        }
        running = true;
        worker = new Thread(() -> loop(listener), "equiply-camera");
        worker.setDaemon(true);
        worker.start();
    }

    private void loop(Listener listener) {
        try {
            Class<?> readerClass = Class.forName("com.google.zxing.qrcode.QRCodeReader");
            Object reader = readerClass.getDeclaredConstructor().newInstance();
            Class<?> lumSourceClass = Class.forName("com.google.zxing.RGBLuminanceSource");
            Constructor<?> lumCtor = lumSourceClass.getConstructor(int.class, int.class, int[].class);
            Class<?> baseLumClass = Class.forName("com.google.zxing.LuminanceSource");
            Class<?> binarizerClass = Class.forName("com.google.zxing.common.HybridBinarizer");
            Constructor<?> binCtor = binarizerClass.getConstructor(baseLumClass);
            Class<?> baseBinClass = Class.forName("com.google.zxing.Binarizer");
            Class<?> bitmapClass = Class.forName("com.google.zxing.BinaryBitmap");
            Constructor<?> bmpCtor = bitmapClass.getConstructor(baseBinClass);
            Method decodeMethod = readerClass.getMethod("decode", bitmapClass);
            Method resetMethod = readerClass.getMethod("reset");
            Method getImageMethod = webcam.getClass().getMethod("getImage");

            String lastText = null;
            long lastTime = 0;
            while (running) {
                try {
                    BufferedImage frame = (BufferedImage) getImageMethod.invoke(webcam);
                    if (frame == null) {
                        Thread.sleep(100);
                        continue;
                    }
                    listener.onFrame(frame);
                    int[] pixels = frame.getRGB(0, 0, frame.getWidth(), frame.getHeight(), null, 0, frame.getWidth());
                    Object source = lumCtor.newInstance(frame.getWidth(), frame.getHeight(), pixels);
                    Object bitmap = bmpCtor.newInstance(binCtor.newInstance(source));
                    try {
                        Object result = decodeMethod.invoke(reader, bitmap);
                        String text = (String) result.getClass().getMethod("getText").invoke(result);
                        long now = System.currentTimeMillis();
                        if (!text.equals(lastText) || now - lastTime > REPEAT_SUPPRESS_MS) {
                            lastText = text;
                            lastTime = now;
                            listener.onCode(text);
                        }
                    } catch (Exception ignored) {
                        // NotFoundException or blurry frame — continue scanning
                    } finally {
                        resetMethod.invoke(reader);
                    }
                    Thread.sleep(100);
                } catch (InterruptedException ex) {
                    break;
                } catch (Throwable ex) {
                    running = false;
                    listener.onError("The camera stopped: " + ex.getMessage());
                }
            }
        } catch (Throwable ex) {
            running = false;
            listener.onError("ZXing QR decoder library is not available. Use the manual equipment ID lookup instead.");
        }
    }

    public synchronized void stop() {
        running = false;
        if (worker != null) {
            worker.interrupt();
            worker = null;
        }
        try {
            if (webcam != null) {
                boolean open = (Boolean) webcam.getClass().getMethod("isOpen").invoke(webcam);
                if (open) {
                    webcam.getClass().getMethod("close").invoke(webcam);
                }
            }
        } catch (Throwable ignored) {
            // Best effort
        }
    }

    public boolean isRunning() {
        return running;
    }
}
