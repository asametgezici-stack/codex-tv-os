package com.custom.miboxlauncher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

public class ColorExtractor {

    public static int extractAccent(Drawable drawable, String packageName) {
        // Signature brand accents for well-known streaming/browser apps for crisp visual harmony
        if (packageName != null) {
            if (packageName.contains("netflix")) return 0xFFE50914;
            if (packageName.contains("youtube")) return 0xFFFF2436;
            if (packageName.contains("beonetv") || packageName.contains("tod")) return 0xFFF5B700;
            if (packageName.contains("turkcell")) return 0xFFFACC15;
            if (packageName.contains("wbd.stream")) return 0xFF7C3AED;
            if (packageName.contains("appletv")) return 0xFFE2E8F0;
            if (packageName.contains("amazonvideo")) return 0xFF00A8E1;
            if (packageName.contains("puhutv")) return 0xFFFF5A5F;
            if (packageName.contains("cromite")) return 0xFF10B981;
            if (packageName.contains("vending")) return 0xFF34D399;
            if (packageName.contains("tcl.browser")) return 0xFF38BDF8;
        }

        if (drawable == null) return 0xFF38BDF8;

        Bitmap bmp = null;
        boolean created = false;
        try {
            if (drawable instanceof BitmapDrawable && ((BitmapDrawable) drawable).getBitmap() != null) {
                Bitmap src = ((BitmapDrawable) drawable).getBitmap();
                bmp = Bitmap.createScaledBitmap(src, 24, 24, true);
                created = (bmp != src);
            } else {
                bmp = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888);
                created = true;
                Canvas c = new Canvas(bmp);
                drawable.setBounds(0, 0, 24, 24);
                drawable.draw(c);
            }

            float bestScore = -1f;
            int bestColor = 0xFF38BDF8;
            float[] hsv = new float[3];

            int[] pixels = new int[bmp.getWidth() * bmp.getHeight()];
            bmp.getPixels(pixels, 0, bmp.getWidth(), 0, 0, bmp.getWidth(), bmp.getHeight());

            for (int px : pixels) {
                int a = Color.alpha(px);
                if (a < 180) continue;
                Color.colorToHSV(px, hsv);
                float sat = hsv[1];
                float val = hsv[2];
                if (val < 0.22f) continue;
                if (sat < 0.18f && val > 0.85f) continue;

                float score = sat * 2.2f + val * 0.8f;
                if (score > bestScore) {
                    bestScore = score;
                    bestColor = px;
                }
            }

            // Refine extracted color into a tasteful glowing cinema tone
            Color.colorToHSV(bestColor, hsv);
            if (hsv[1] < 0.35f) hsv[1] = 0.45f;
            if (hsv[2] < 0.72f) hsv[2] = 0.82f;
            if (hsv[2] > 0.96f) hsv[2] = 0.94f;
            return Color.HSVToColor(255, hsv);
        } catch (Throwable ignored) {
            return 0xFF38BDF8;
        } finally {
            if (created && bmp != null && !bmp.isRecycled()) {
                bmp.recycle();
            }
        }
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public static int blend(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        int a = (int) (Color.alpha(c1) * inv + Color.alpha(c2) * ratio);
        int r = (int) (Color.red(c1) * inv + Color.red(c2) * ratio);
        int g = (int) (Color.green(c1) * inv + Color.green(c2) * ratio);
        int b = (int) (Color.blue(c1) * inv + Color.blue(c2) * ratio);
        return Color.argb(a, r, g, b);
    }

    public static int contrastTextColor(int bgColor) {
        double lum = (0.299 * Color.red(bgColor) + 0.587 * Color.green(bgColor) + 0.114 * Color.blue(bgColor)) / 255.0;
        return lum > 0.58 ? 0xFF0A0D14 : 0xFFFFFFFF;
    }
}
