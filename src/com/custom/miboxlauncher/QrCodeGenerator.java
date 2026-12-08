package com.custom.miboxlauncher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.nio.charset.StandardCharsets;

/**
 * Aesthetic ISO/IEC 18004 QR Code encoder (Version 4, Error Correction Level H — 30% recovery).
 * Capacity: up to 34 UTF-8 bytes (4 blocks x 9 data + 16 EC = 100 codewords, 33x33 grid).
 * High 30% error correction allows a clean centered "CODEX" badge with effortless camera scanning.
 */
public class QrCodeGenerator {

    private static final int SIZE = 33;
    private static final int BLOCKS = 4;
    private static final int DATA_PER_BLOCK = 9;
    private static final int EC_PER_BLOCK = 16;
    private static final int TOTAL_DATA_CODEWORDS = BLOCKS * DATA_PER_BLOCK; // 36

    public static Bitmap generateAestheticBitmap(String text, int pixelSize,
                                                 int moduleColor, int accentColor, int bgColor) {
        boolean[][] matrix = encodeV4H(text);
        int quiet = 3;
        int totalModules = SIZE + quiet * 2;
        float mod = (float) pixelSize / (float) totalModules;
        int bmpSize = Math.round(totalModules * mod);

        Bitmap bmp = Bitmap.createBitmap(bmpSize, bmpSize, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.drawColor(bgColor);

        Paint modPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        modPaint.setColor(moduleColor);
        modPaint.setStyle(Paint.Style.FILL);

        Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        accentPaint.setColor(accentColor);
        accentPaint.setStyle(Paint.Style.FILL);

        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setColor(bgColor);
        bgPaint.setStyle(Paint.Style.FILL);

        // Center badge safe-clear zone in module coordinates (compact ~11x5 modules, well within 30% EC!)
        float centerMod = SIZE * 0.5f;
        float clearHalfW = 5.4f;
        float clearHalfH = 2.4f;

        // 1. Draw rounded data & alignment modules (skip finder zones & center CODEX badge zone)
        RectF r = new RectF();
        float dotInset = mod * 0.08f;
        float dotRadius = mod * 0.36f;

        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                if (!matrix[row][col]) continue;
                if (isInFinder(row, col)) continue;

                float mx = col + 0.5f;
                float my = row + 0.5f;
                if (Math.abs(mx - centerMod) < clearHalfW && Math.abs(my - centerMod) < clearHalfH) {
                    continue;
                }

                float left = (col + quiet) * mod + dotInset;
                float top = (row + quiet) * mod + dotInset;
                float right = (col + 1 + quiet) * mod - dotInset;
                float bottom = (row + 1 + quiet) * mod - dotInset;
                r.set(left, top, right, bottom);
                canvas.drawRoundRect(r, dotRadius, dotRadius, modPaint);
            }
        }

        // 2. Draw 3 sleek squircle Finder Eyes
        drawStyledFinder(canvas, quiet, quiet, mod, modPaint, bgPaint, modPaint);
        drawStyledFinder(canvas, quiet + (SIZE - 7), quiet, mod, modPaint, bgPaint, modPaint);
        drawStyledFinder(canvas, quiet, quiet + (SIZE - 7), mod, modPaint, bgPaint, modPaint);

        // 3. Draw centered "CODEX" pill badge
        float cx = bmpSize * 0.5f;
        float cy = bmpSize * 0.5f;
        float badgeW = mod * 10.6f;
        float badgeH = mod * 4.4f;
        float padOuter = mod * 0.55f;

        // Clean white halo cushion around badge
        r.set(cx - badgeW * 0.5f - padOuter, cy - badgeH * 0.5f - padOuter,
              cx + badgeW * 0.5f + padOuter, cy + badgeH * 0.5f + padOuter);
        canvas.drawRoundRect(r, badgeH * 0.42f, badgeH * 0.42f, bgPaint);

        // Crisp dark matte badge body
        r.set(cx - badgeW * 0.5f, cy - badgeH * 0.5f,
              cx + badgeW * 0.5f, cy + badgeH * 0.5f);
        canvas.drawRoundRect(r, badgeH * 0.34f, badgeH * 0.34f, modPaint);

        // Crisp bold "CODEX" wordmark centered inside badge
        Paint txtPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        txtPaint.setColor(0xFFF3F1EC);
        txtPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        txtPaint.setTextAlign(Paint.Align.CENTER);
        txtPaint.setLetterSpacing(0.14f);
        txtPaint.setTextSize(badgeH * 0.54f);
        Paint.FontMetrics fm = txtPaint.getFontMetrics();
        float textY = cy - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText("CODEX", cx, textY, txtPaint);

        return bmp;
    }

    private static void drawStyledFinder(Canvas canvas, int colOffset, int rowOffset, float mod,
                                         Paint outerPaint, Paint innerBgPaint, Paint corePaint) {
        float x = colOffset * mod;
        float y = rowOffset * mod;
        float s7 = 7f * mod;
        RectF r = new RectF(x, y, x + s7, y + s7);
        canvas.drawRoundRect(r, mod * 1.7f, mod * 1.7f, outerPaint);

        r.set(x + mod, y + mod, x + 6f * mod, y + 6f * mod);
        canvas.drawRoundRect(r, mod * 1.15f, mod * 1.15f, innerBgPaint);

        r.set(x + 2f * mod, y + 2f * mod, x + 5f * mod, y + 5f * mod);
        canvas.drawRoundRect(r, mod * 0.85f, mod * 0.85f, corePaint);
    }

    private static boolean isInFinder(int row, int col) {
        return (row < 7 && col < 7)
            || (row < 7 && col >= SIZE - 7)
            || (row >= SIZE - 7 && col < 7);
    }

    public static boolean[][] encodeV4H(String text) {
        byte[] payload = text.getBytes(StandardCharsets.UTF_8);
        if (payload.length > 34) {
            byte[] trimmed = new byte[34];
            System.arraycopy(payload, 0, trimmed, 0, 34);
            payload = trimmed;
        }

        // 1. Build 36 data codewords (Byte mode 0100 + 8-bit len + payload + terminator + pad)
        int[] data = new int[TOTAL_DATA_CODEWORDS];
        int bitPos = 0;
        bitPos = appendBits(data, bitPos, 0x4, 4);
        bitPos = appendBits(data, bitPos, payload.length, 8);
        for (byte b : payload) {
            bitPos = appendBits(data, bitPos, b & 0xFF, 8);
        }
        int maxBits = TOTAL_DATA_CODEWORDS * 8;
        int termLen = Math.min(4, maxBits - bitPos);
        bitPos = appendBits(data, bitPos, 0, termLen);
        while ((bitPos & 7) != 0) bitPos++;
        int byteIdx = bitPos / 8;
        boolean alt = true;
        while (byteIdx < TOTAL_DATA_CODEWORDS) {
            data[byteIdx++] = alt ? 0xEC : 0x11;
            alt = !alt;
        }

        // 2. Split into 4 equal blocks of 9 data bytes, compute 16 RS EC bytes each, interleave
        int[][] dataBlocks = new int[BLOCKS][DATA_PER_BLOCK];
        int[][] ecBlocks = new int[BLOCKS][EC_PER_BLOCK];
        for (int b = 0; b < BLOCKS; b++) {
            System.arraycopy(data, b * DATA_PER_BLOCK, dataBlocks[b], 0, DATA_PER_BLOCK);
            ecBlocks[b] = computeReedSolomon(dataBlocks[b], EC_PER_BLOCK);
        }

        int[] allCodewords = new int[BLOCKS * (DATA_PER_BLOCK + EC_PER_BLOCK)]; // 100
        int outPos = 0;
        for (int i = 0; i < DATA_PER_BLOCK; i++) {
            for (int b = 0; b < BLOCKS; b++) {
                allCodewords[outPos++] = dataBlocks[b][i];
            }
        }
        for (int i = 0; i < EC_PER_BLOCK; i++) {
            for (int b = 0; b < BLOCKS; b++) {
                allCodewords[outPos++] = ecBlocks[b][i];
            }
        }

        // 3. Draw function patterns & reserve map
        boolean[][] isFunc = new boolean[SIZE][SIZE];
        boolean[][] base = new boolean[SIZE][SIZE];
        drawFunctionPatterns(base, isFunc);

        // 4. Zigzag data + EC bit placement
        int bitIndex = 0;
        int totalBits = allCodewords.length * 8;
        boolean upward = true;
        for (int right = SIZE - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int step = 0; step < SIZE; step++) {
                int r = upward ? (SIZE - 1 - step) : step;
                for (int offset = 0; offset < 2; offset++) {
                    int c = right - offset;
                    if (!isFunc[r][c]) {
                        boolean dark = false;
                        if (bitIndex < totalBits) {
                            int cw = allCodewords[bitIndex >>> 3];
                            dark = ((cw >>> (7 - (bitIndex & 7))) & 1) != 0;
                            bitIndex++;
                        }
                        base[r][c] = dark;
                    }
                }
            }
            upward = !upward;
        }

        // 5. Evaluate all 8 masks with Level H format bits (0b10)
        int bestPenalty = Integer.MAX_VALUE;
        boolean[][] bestGrid = null;
        for (int mask = 0; mask < 8; mask++) {
            boolean[][] candidate = copyGrid(base);
            applyMask(candidate, isFunc, mask);
            drawFormatBitsLevelH(candidate, mask);
            int pen = penaltyScore(candidate);
            if (pen < bestPenalty) {
                bestPenalty = pen;
                bestGrid = candidate;
            }
        }
        return bestGrid;
    }

    private static int appendBits(int[] buf, int bitPos, int val, int len) {
        for (int i = len - 1; i >= 0; i--) {
            if (((val >>> i) & 1) != 0) {
                buf[bitPos >>> 3] |= (1 << (7 - (bitPos & 7)));
            }
            bitPos++;
        }
        return bitPos;
    }

    private static int[] computeReedSolomon(int[] data, int ecLen) {
        int[] gen = new int[ecLen + 1];
        gen[0] = 1;
        int root = 1;
        for (int i = 0; i < ecLen; i++) {
            for (int j = i + 1; j >= 1; j--) {
                gen[j] = gfMul(gen[j], root) ^ gen[j - 1];
            }
            gen[0] = gfMul(gen[0], root);
            root = gfMul(root, 2);
        }
        int[] poly = new int[ecLen];
        for (int i = 0; i < ecLen; i++) {
            poly[i] = gen[ecLen - 1 - i];
        }
        int[] rem = new int[ecLen];
        for (int b : data) {
            int factor = b ^ rem[0];
            System.arraycopy(rem, 1, rem, 0, ecLen - 1);
            rem[ecLen - 1] = 0;
            for (int j = 0; j < ecLen; j++) {
                rem[j] ^= gfMul(poly[j], factor);
            }
        }
        return rem;
    }

    private static int gfMul(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z & 0xFF;
    }

    private static void drawFunctionPatterns(boolean[][] m, boolean[][] isFunc) {
        for (int i = 0; i < SIZE; i++) {
            setFunc(m, isFunc, 6, i, (i & 1) == 0);
            setFunc(m, isFunc, i, 6, (i & 1) == 0);
        }
        drawFinder(m, isFunc, 0, 0);
        drawFinder(m, isFunc, 0, SIZE - 7);
        drawFinder(m, isFunc, SIZE - 7, 0);

        // Version 4 alignment pattern centered at (26, 26)
        for (int dr = -2; dr <= 2; dr++) {
            for (int dc = -2; dc <= 2; dc++) {
                int dist = Math.max(Math.abs(dr), Math.abs(dc));
                setFunc(m, isFunc, 26 + dr, 26 + dc, dist != 1);
            }
        }

        for (int i = 0; i <= 8; i++) {
            if (i != 6) {
                isFunc[8][i] = true;
                isFunc[i][8] = true;
            }
        }
        for (int i = SIZE - 8; i < SIZE; i++) {
            isFunc[8][i] = true;
            isFunc[i][8] = true;
        }
        // Dark module at (row=25, col=8)
        setFunc(m, isFunc, SIZE - 8, 8, true);
    }

    private static void drawFinder(boolean[][] m, boolean[][] isFunc, int top, int left) {
        for (int dr = -1; dr <= 7; dr++) {
            for (int dc = -1; dc <= 7; dc++) {
                int r = top + dr;
                int c = left + dc;
                if (r < 0 || r >= SIZE || c < 0 || c >= SIZE) continue;
                boolean dark = (dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6)
                    && (dr == 0 || dr == 6 || dc == 0 || dc == 6
                    || (dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4));
                setFunc(m, isFunc, r, c, dark);
            }
        }
    }

    private static void setFunc(boolean[][] m, boolean[][] isFunc, int r, int c, boolean dark) {
        m[r][c] = dark;
        isFunc[r][c] = true;
    }

    private static void applyMask(boolean[][] m, boolean[][] isFunc, int mask) {
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                if (isFunc[r][c]) continue;
                boolean invert;
                switch (mask) {
                    case 0: invert = ((r + c) % 2) == 0; break;
                    case 1: invert = (r % 2) == 0; break;
                    case 2: invert = (c % 3) == 0; break;
                    case 3: invert = ((r + c) % 3) == 0; break;
                    case 4: invert = (((r / 2) + (c / 3)) % 2) == 0; break;
                    case 5: invert = (((r * c) % 2) + ((r * c) % 3)) == 0; break;
                    case 6: invert = ((((r * c) % 2) + ((r * c) % 3)) % 2) == 0; break;
                    default: invert = ((((r + c) % 2) + ((r * c) % 3)) % 2) == 0; break;
                }
                if (invert) m[r][c] = !m[r][c];
            }
        }
    }

    private static void drawFormatBitsLevelH(boolean[][] m, int mask) {
        // Level H = 0b10 -> 5-bit data = (0b10 << 3) | mask = 0x10 | mask
        int data = (2 << 3) | (mask & 0x7);
        int rem = data;
        for (int i = 0; i < 10; i++) {
            rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        }
        int bits = ((data << 10) | rem) ^ 0x5412;

        int[] cols1 = { 0, 1, 2, 3, 4, 5, 7, 8 };
        for (int i = 0; i < 8; i++) {
            m[8][cols1[i]] = ((bits >>> (14 - i)) & 1) != 0;
        }
        int[] rows1 = { 7, 5, 4, 3, 2, 1, 0 };
        for (int i = 0; i < 7; i++) {
            m[rows1[i]][8] = ((bits >>> (6 - i)) & 1) != 0;
        }
        for (int i = 0; i < 7; i++) {
            m[SIZE - 1 - i][8] = ((bits >>> (14 - i)) & 1) != 0;
        }
        for (int i = 0; i < 8; i++) {
            m[8][SIZE - 8 + i] = ((bits >>> (7 - i)) & 1) != 0;
        }
    }

    private static boolean[][] copyGrid(boolean[][] src) {
        boolean[][] dst = new boolean[SIZE][SIZE];
        for (int r = 0; r < SIZE; r++) {
            System.arraycopy(src[r], 0, dst[r], 0, SIZE);
        }
        return dst;
    }

    private static int penaltyScore(boolean[][] m) {
        int score = 0;
        for (int r = 0; r < SIZE; r++) {
            int run = 1;
            for (int c = 1; c < SIZE; c++) {
                if (m[r][c] == m[r][c - 1]) {
                    run++;
                    if (run == 5) score += 3;
                    else if (run > 5) score += 1;
                } else run = 1;
            }
        }
        for (int c = 0; c < SIZE; c++) {
            int run = 1;
            for (int r = 1; r < SIZE; r++) {
                if (m[r][c] == m[r - 1][c]) {
                    run++;
                    if (run == 5) score += 3;
                    else if (run > 5) score += 1;
                } else run = 1;
            }
        }
        for (int r = 0; r < SIZE - 1; r++) {
            for (int c = 0; c < SIZE - 1; c++) {
                boolean v = m[r][c];
                if (v == m[r][c + 1] && v == m[r + 1][c] && v == m[r + 1][c + 1]) score += 3;
            }
        }
        return score;
    }
}
