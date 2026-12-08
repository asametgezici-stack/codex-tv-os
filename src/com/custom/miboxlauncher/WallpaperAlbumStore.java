package com.custom.miboxlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Manages the user's custom background wallpapers & photo album slideshow stored privately in
 * internal storage (uploaded over Wi-Fi via Phone QR Web UI or imported from an attached USB drive).
 */
public class WallpaperAlbumStore {

    private static final String PREFS = "codex_tv_prefs_v4";
    private static final String KEY_WP_MODE = "wp_mode_v1";         // 0=Theme, 1=Single Photo, 2=Album Slideshow
    private static final String KEY_WP_ACTIVE = "wp_active_file_v1";
    private static final String KEY_WP_INTERVAL = "wp_interval_sec_v1";
    private static final String KEY_WP_DIM = "wp_dim_pct_v1";         // 55, 70, 82

    public static final int MODE_THEME = 0;
    public static final int MODE_SINGLE = 1;
    public static final int MODE_ALBUM = 2;

    public static File getAlbumDir(Context ctx) {
        File dir = new File(ctx.getFilesDir(), "codex_wallpapers");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static List<File> listPhotos(Context ctx) {
        File dir = getAlbumDir(ctx);
        File[] raw = dir.listFiles();
        List<File> out = new ArrayList<>();
        if (raw != null) {
            for (File f : raw) {
                if (f.isFile() && f.length() > 0) out.add(f);
            }
            Collections.sort(out, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        }
        return out;
    }

    public static int getMode(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_WP_MODE, MODE_THEME);
    }

    public static void setMode(Context ctx, int mode) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_WP_MODE, mode).apply();
    }

    public static String getActiveFileName(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_WP_ACTIVE, "");
    }

    public static void setActiveFileName(Context ctx, String name) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_WP_ACTIVE, name != null ? name : "").apply();
    }

    public static int getIntervalSec(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_WP_INTERVAL, 25);
    }

    public static void cycleIntervalSec(Context ctx) {
        int[] opts = new int[] { 15, 25, 45, 90, 180 };
        int cur = getIntervalSec(ctx);
        int next = opts[0];
        for (int i = 0; i < opts.length; i++) {
            if (opts[i] == cur) {
                next = opts[(i + 1) % opts.length];
                break;
            }
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_WP_INTERVAL, next).apply();
    }

    public static int getDimPct(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_WP_DIM, 68);
    }

    public static void cycleDimPct(Context ctx) {
        int[] opts = new int[] { 48, 68, 82 };
        int cur = getDimPct(ctx);
        int next = opts[1];
        for (int i = 0; i < opts.length; i++) {
            if (opts[i] == cur) {
                next = opts[(i + 1) % opts.length];
                break;
            }
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_WP_DIM, next).apply();
    }

    public static int cycleMode(Context ctx) {
        List<File> photos = listPhotos(ctx);
        if (photos.isEmpty()) {
            setMode(ctx, MODE_THEME);
            return MODE_THEME;
        }
        int cur = getMode(ctx);
        int next = (cur + 1) % 3;
        if (next == MODE_ALBUM && photos.size() < 2) {
            next = MODE_THEME;
        }
        if (next == MODE_SINGLE && getActiveFileName(ctx).isEmpty()) {
            setActiveFileName(ctx, photos.get(0).getName());
        }
        setMode(ctx, next);
        return next;
    }

    public static String getModeDisplay(Context ctx, boolean tr) {
        int m = getMode(ctx);
        int count = listPhotos(ctx).size();
        if (m == MODE_SINGLE && count > 0) {
            return tr ? ("Tek Fotoğraf (" + count + " kayıtlı)") : ("Single Photo (" + count + ")");
        }
        if (m == MODE_ALBUM && count > 0) {
            return tr ? ("Fotoğraf Albümü Slayt (" + count + " fotoğraf)") : ("Photo Album Slideshow (" + count + ")");
        }
        return tr ? "CODEX Stüdyo Teması" : "CODEX Studio Theme";
    }

    /** Decodes raw image bytes safely to max 1920x1080 JPEG and saves into album. */
    public static File saveUploadedImage(Context ctx, byte[] data, String hintName) {
        if (data == null || data.length == 0) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            int sample = 1;
            while ((bounds.outWidth / sample) > 2200 || (bounds.outHeight / sample) > 1400) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length, opts);
            if (bmp == null) return null;

            String clean = (hintName != null ? hintName.replaceAll("[^A-Za-z0-9_-]", "") : "wp");
            if (clean.isEmpty()) clean = "wp";
            if (clean.length() > 16) clean = clean.substring(0, 16);
            File out = new File(getAlbumDir(ctx), clean + "_" + System.currentTimeMillis() + ".jpg");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos);
                fos.flush();
            }
            bmp.recycle();

            // Auto-activate uploaded wallpaper cleanly!
            setActiveFileName(ctx, out.getName());
            List<File> photos = listPhotos(ctx);
            if (photos.size() >= 2 && getMode(ctx) == MODE_THEME) {
                setMode(ctx, MODE_ALBUM);
            } else if (getMode(ctx) == MODE_THEME) {
                setMode(ctx, MODE_SINGLE);
            }
            return out;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static File importLocalFile(Context ctx, File src) {
        if (src == null || !src.exists() || src.length() <= 0 || src.length() > 25L * 1024L * 1024L) {
            return null;
        }
        try (FileInputStream fis = new FileInputStream(src)) {
            byte[] buf = new byte[(int) src.length()];
            int off = 0;
            while (off < buf.length) {
                int r = fis.read(buf, off, buf.length - off);
                if (r < 0) break;
                off += r;
            }
            if (off < buf.length) buf = Arrays.copyOf(buf, off);
            return saveUploadedImage(ctx, buf, src.getName());
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void deletePhoto(Context ctx, String fileName) {
        if (fileName == null || fileName.isEmpty()) return;
        try {
            File target = new File(getAlbumDir(ctx), fileName);
            if (target.exists()) target.delete();
            List<File> remaining = listPhotos(ctx);
            if (remaining.isEmpty()) {
                setActiveFileName(ctx, "");
                setMode(ctx, MODE_THEME);
            } else if (fileName.equals(getActiveFileName(ctx))) {
                setActiveFileName(ctx, remaining.get(0).getName());
            }
        } catch (Throwable ignored) {}
    }

    public static Bitmap loadBitmapForScreen(File file) {
        if (file == null || !file.exists()) return null;
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
