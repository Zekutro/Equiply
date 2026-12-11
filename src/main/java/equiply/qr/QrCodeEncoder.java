package equiply.qr;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * A small, self-contained QR Code (Model 2) encoder written for Equiply so
 * the project needs no QR library to GENERATE codes.
 *
 * Scope (kept deliberately small so it can be explained): byte mode, error
 * correction level M, versions 1-9 (up to 180 bytes of text - an equipment
 * ID payload needs about 13). Steps:
 *   1. pick the smallest version that fits the text
 *   2. build the data bits (mode, length, bytes, terminator, padding)
 *   3. split into blocks and add Reed-Solomon error-correction bytes
 *   4. interleave the blocks and place the bits in the grid
 *   5. try all 8 masks, keep the one with the lowest penalty score
 *   6. write the format information (and version information for v7+)
 * The output is checked by decoding the generated PNG with an independent
 * QR reader (see the QrCodeTest notes in the README).
 */
public final class QrCodeEncoder {

    private static final int MIN_VERSION = 1;
    private static final int MAX_VERSION = 9;

    // Error-correction level M tables, index = version (0 unused).
    private static final int[] ECC_PER_BLOCK = {-1, 10, 16, 26, 18, 24, 16, 18, 22, 22};
    private static final int[] NUM_BLOCKS = {-1, 1, 1, 1, 2, 2, 4, 4, 4, 5};

    private final int version;
    private final int size;
    private final boolean[][] modules;
    private final boolean[][] isFunction;

    private QrCodeEncoder(int version, byte[] data) {
        this.version = version;
        this.size = version * 4 + 17;
        this.modules = new boolean[size][size];
        this.isFunction = new boolean[size][size];
        drawFunctionPatterns();
        byte[] allCodewords = addEccAndInterleave(data);
        drawCodewords(allCodewords);
        int bestMask = 0;
        int bestPenalty = Integer.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            applyMask(mask);
            drawFormatBits(mask);
            int penalty = penaltyScore();
            if (penalty < bestPenalty) {
                bestPenalty = penalty;
                bestMask = mask;
            }
            applyMask(mask); // XOR again = undo
        }
        applyMask(bestMask);
        drawFormatBits(bestMask);
    }

    // Encodes text as a QR code; returns the grid (true = dark module).
    public static boolean[][] encode(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        for (int v = MIN_VERSION; v <= MAX_VERSION; v++) {
            int capacityBytes = dataCodewords(v);
            int lengthBits = 8; // byte mode, versions 1-9 use an 8-bit length; 10+ use 16
            if (v >= 10) {
                lengthBits = 16;
            }
            int neededBits = 4 + lengthBits + bytes.length * 8;
            if (neededBits <= capacityBytes * 8) {
                return new QrCodeEncoder(v, buildDataCodewords(bytes, v, lengthBits)).modules;
            }
        }
        throw new IllegalArgumentException("Text is too long for this QR encoder (max about 180 bytes).");
    }

    // ---------------- data bits ----------------

    private static byte[] buildDataCodewords(byte[] text, int version, int lengthBits) {
        int capacityBits = dataCodewords(version) * 8;
        StringBuilder bits = new StringBuilder();
        appendBits(bits, 0b0100, 4);          // byte mode indicator
        appendBits(bits, text.length, lengthBits);
        for (byte b : text) {
            appendBits(bits, b & 0xFF, 8);
        }
        appendBits(bits, 0, Math.min(4, capacityBits - bits.length())); // terminator
        while (bits.length() % 8 != 0) {
            bits.append('0');
        }
        int pad = 0xEC;
        while (bits.length() < capacityBits) {
            appendBits(bits, pad, 8);
            pad ^= 0xEC ^ 0x11;               // alternate 0xEC / 0x11
        }
        byte[] result = new byte[capacityBits / 8];
        for (int i = 0; i < result.length; i++) {
            result[i] = (byte) Integer.parseInt(bits.substring(i * 8, i * 8 + 8), 2);
        }
        return result;
    }

    private static void appendBits(StringBuilder sb, int value, int count) {
        for (int i = count - 1; i >= 0; i--) {
            sb.append(((value >>> i) & 1) == 1 ? '1' : '0');
        }
    }

    // ---------------- capacity helpers ----------------

    private static int rawDataModules(int ver) {
        int result = (16 * ver + 128) * ver + 64;
        if (ver >= 2) {
            int numAlign = ver / 7 + 2;
            result -= (25 * numAlign - 10) * numAlign - 55;
            if (ver >= 7) {
                result -= 36;
            }
        }
        return result;
    }

    private static int dataCodewords(int ver) {
        return rawDataModules(ver) / 8 - ECC_PER_BLOCK[ver] * NUM_BLOCKS[ver];
    }

    private static int[] alignmentPositions(int ver) {
        if (ver == 1) {
            return new int[0];
        }
        int numAlign = ver / 7 + 2;
        int step = (ver == 32) ? 26 : (ver * 4 + numAlign * 2 + 1) / (numAlign * 2 - 2) * 2;
        int[] result = new int[numAlign];
        result[0] = 6;
        for (int i = numAlign - 1, pos = ver * 4 + 17 - 7; i >= 1; i--, pos -= step) {
            result[i] = pos;
        }
        return result;
    }

    // ---------------- error correction ----------------

    private byte[] addEccAndInterleave(byte[] data) {
        int numBlocks = NUM_BLOCKS[version];
        int eccLen = ECC_PER_BLOCK[version];
        int rawCodewords = rawDataModules(version) / 8;
        int numShortBlocks = numBlocks - rawCodewords % numBlocks;
        int shortBlockLen = rawCodewords / numBlocks;

        byte[][] blocks = new byte[numBlocks][];
        byte[] divisor = reedSolomonDivisor(eccLen);
        for (int i = 0, k = 0; i < numBlocks; i++) {
            int dataLen = shortBlockLen - eccLen + (i < numShortBlocks ? 0 : 1);
            byte[] block = Arrays.copyOfRange(data, k, k + dataLen);
            k += dataLen;
            byte[] ecc = reedSolomonRemainder(block, divisor);
            byte[] full = Arrays.copyOf(block, shortBlockLen + 1);
            if (i < numShortBlocks) {
                full[shortBlockLen - eccLen] = 0; // placeholder byte skipped when interleaving
            }
            System.arraycopy(ecc, 0, full, full.length - eccLen, eccLen);
            blocks[i] = full;
        }

        byte[] result = new byte[rawCodewords];
        for (int i = 0, k = 0; i < blocks[0].length; i++) {
            for (int j = 0; j < blocks.length; j++) {
                if (i != shortBlockLen - eccLen || j >= numShortBlocks) {
                    result[k++] = blocks[j][i];
                }
            }
        }
        return result;
    }

    // Reed-Solomon over GF(2^8) with the QR polynomial 0x11D.
    private static byte[] reedSolomonDivisor(int degree) {
        byte[] result = new byte[degree];
        result[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < result.length; j++) {
                result[j] = (byte) gfMultiply(result[j] & 0xFF, root);
                if (j + 1 < result.length) {
                    result[j] ^= result[j + 1];
                }
            }
            root = gfMultiply(root, 0x02);
        }
        return result;
    }

    private static byte[] reedSolomonRemainder(byte[] data, byte[] divisor) {
        byte[] result = new byte[divisor.length];
        for (byte b : data) {
            int factor = (b ^ result[0]) & 0xFF;
            System.arraycopy(result, 1, result, 0, result.length - 1);
            result[result.length - 1] = 0;
            for (int i = 0; i < result.length; i++) {
                result[i] ^= gfMultiply(divisor[i] & 0xFF, factor);
            }
        }
        return result;
    }

    private static int gfMultiply(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z;
    }

    // ---------------- drawing ----------------

    private void setFunction(int x, int y, boolean dark) {
        modules[y][x] = dark;
        isFunction[y][x] = true;
    }

    private void drawFunctionPatterns() {
        for (int i = 0; i < size; i++) {           // timing patterns
            setFunction(6, i, i % 2 == 0);
            setFunction(i, 6, i % 2 == 0);
        }
        drawFinder(3, 3);
        drawFinder(size - 4, 3);
        drawFinder(3, size - 4);
        int[] align = alignmentPositions(version);
        for (int i = 0; i < align.length; i++) {
            for (int j = 0; j < align.length; j++) {
                boolean corner = (i == 0 && j == 0) || (i == 0 && j == align.length - 1)
                        || (i == align.length - 1 && j == 0);
                if (!corner) {
                    drawAlignment(align[i], align[j]);
                }
            }
        }
        drawFormatBits(0);  // reserves the format area
        drawVersion();
    }

    private void drawFinder(int cx, int cy) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int dist = Math.max(Math.abs(dx), Math.abs(dy));
                int x = cx + dx;
                int y = cy + dy;
                if (x >= 0 && x < size && y >= 0 && y < size) {
                    setFunction(x, y, dist != 2 && dist != 4);
                }
            }
        }
    }

    private void drawAlignment(int cx, int cy) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                setFunction(cx + dx, cy + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
            }
        }
    }

    private void drawFormatBits(int mask) {
        int data = (0 << 3) | mask;          // error-correction level M has indicator bits 00
        int rem = data;
        for (int i = 0; i < 10; i++) {
            rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        }
        int bits = ((data << 10) | rem) ^ 0x5412;
        for (int i = 0; i <= 5; i++) {
            setFunction(8, i, getBit(bits, i));
        }
        setFunction(8, 7, getBit(bits, 6));
        setFunction(8, 8, getBit(bits, 7));
        setFunction(7, 8, getBit(bits, 8));
        for (int i = 9; i < 15; i++) {
            setFunction(14 - i, 8, getBit(bits, i));
        }
        for (int i = 0; i < 8; i++) {
            setFunction(size - 1 - i, 8, getBit(bits, i));
        }
        for (int i = 8; i < 15; i++) {
            setFunction(8, size - 15 + i, getBit(bits, i));
        }
        setFunction(8, size - 8, true);       // the always-dark module
    }

    private void drawVersion() {
        if (version < 7) {
            return;
        }
        int rem = version;
        for (int i = 0; i < 12; i++) {
            rem = (rem << 1) ^ ((rem >>> 11) * 0x1F25);
        }
        int bits = (version << 12) | rem;
        for (int i = 0; i < 18; i++) {
            boolean bit = getBit(bits, i);
            int a = size - 11 + i % 3;
            int b = i / 3;
            setFunction(a, b, bit);
            setFunction(b, a, bit);
        }
    }

    private void drawCodewords(byte[] data) {
        int i = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) {
                right = 5;
            }
            for (int vert = 0; vert < size; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - vert : vert;
                    if (!isFunction[y][x] && i < data.length * 8) {
                        modules[y][x] = getBit(data[i >>> 3] & 0xFF, 7 - (i & 7));
                        i++;
                    }
                }
            }
        }
    }

    private void applyMask(int mask) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                boolean invert;
                switch (mask) {
                    case 0: invert = (x + y) % 2 == 0; break;
                    case 1: invert = y % 2 == 0; break;
                    case 2: invert = x % 3 == 0; break;
                    case 3: invert = (x + y) % 3 == 0; break;
                    case 4: invert = (x / 3 + y / 2) % 2 == 0; break;
                    case 5: invert = x * y % 2 + x * y % 3 == 0; break;
                    case 6: invert = (x * y % 2 + x * y % 3) % 2 == 0; break;
                    default: invert = ((x + y) % 2 + x * y % 3) % 2 == 0; break;
                }
                if (!isFunction[y][x] && invert) {
                    modules[y][x] = !modules[y][x];
                }
            }
        }
    }

    // ---------------- mask scoring (simplified version of the four standard penalty rules) ----------------

    private int penaltyScore() {
        int result = 0;
        for (int y = 0; y < size; y++) {                    // rule 1 + 3, rows
            result += runPenalty(rowAsArray(y));
        }
        for (int x = 0; x < size; x++) {                    // rule 1 + 3, columns
            result += runPenalty(colAsArray(x));
        }
        for (int y = 0; y < size - 1; y++) {                // rule 2: 2x2 blocks
            for (int x = 0; x < size - 1; x++) {
                boolean c = modules[y][x];
                if (c == modules[y][x + 1] && c == modules[y + 1][x] && c == modules[y + 1][x + 1]) {
                    result += 3;
                }
            }
        }
        int dark = 0;                                       // rule 4: balance
        for (boolean[] row : modules) {
            for (boolean m : row) {
                if (m) {
                    dark++;
                }
            }
        }
        int total = size * size;
        int k = (Math.abs(dark * 20 - total * 10) + total - 1) / total - 1;
        return result + Math.max(k, 0) * 10;
    }

    private boolean[] rowAsArray(int y) { return modules[y]; }

    private boolean[] colAsArray(int x) {
        boolean[] col = new boolean[size];
        for (int y = 0; y < size; y++) {
            col[y] = modules[y][x];
        }
        return col;
    }

    // Penalty for runs of 5+ same-colour modules (3 + extra) and for the
    // 1:1:3:1:1 finder-like pattern (40 each).
    private static int runPenalty(boolean[] line) {
        int penalty = 0;
        int run = 1;
        for (int i = 1; i < line.length; i++) {
            if (line[i] == line[i - 1]) {
                run++;
                if (run == 5) {
                    penalty += 3;
                } else if (run > 5) {
                    penalty++;
                }
            } else {
                run = 1;
            }
        }
        for (int i = 0; i + 6 < line.length; i++) {
            boolean core = line[i] && !line[i + 1] && line[i + 2] && line[i + 3] && line[i + 4]
                    && !line[i + 5] && line[i + 6];
            if (core) {
                boolean lightBefore = i >= 4 && !line[i - 1] && !line[i - 2] && !line[i - 3] && !line[i - 4];
                boolean lightAfter = i + 10 < line.length && !line[i + 7] && !line[i + 8]
                        && !line[i + 9] && !line[i + 10];
                if (lightBefore || lightAfter) {
                    penalty += 40;
                }
            }
        }
        return penalty;
    }

    private static boolean getBit(int x, int i) {
        return ((x >>> i) & 1) != 0;
    }
}
