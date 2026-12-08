package com.custom.miboxlauncher;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.Locale;

/**
 * Serves APK & USB media files via content:// URI so Android 9+ (targetSdk 34) never raises
 * FileUriExposedException when launching installers or external video/audio/image players.
 */
public class ApkContentProvider extends ContentProvider {

    public static final String AUTHORITY = "com.custom.miboxlauncher.apkprovider";

    public static Uri uriForFile(String safeName) {
        return Uri.parse("content://" + AUTHORITY + "/" + safeName);
    }

    public static Uri uriForLocalFile(File file) {
        return new Uri.Builder()
            .scheme("content")
            .authority(AUTHORITY)
            .appendPath(file.getName())
            .appendQueryParameter("local", file.getAbsolutePath())
            .build();
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    private File resolveTargetFile(Uri uri) throws FileNotFoundException {
        if (getContext() == null) throw new FileNotFoundException("No context");
        String localParam = uri.getQueryParameter("local");
        if (localParam != null && !localParam.isEmpty()) {
            try {
                File f = new File(localParam).getCanonicalFile();
                String p = f.getAbsolutePath();
                String appFiles = getContext().getFilesDir().getCanonicalPath();
                if ((p.startsWith("/storage/") || p.startsWith("/mnt/") || p.startsWith(appFiles))
                        && f.exists() && f.isFile()) {
                    return f;
                }
            } catch (Throwable ignored) {}
            throw new FileNotFoundException("Invalid local path");
        }
        String seg = uri.getLastPathSegment();
        if (seg == null || seg.contains("..") || seg.contains("/") || seg.contains("\\")) {
            throw new FileNotFoundException("Invalid filename");
        }
        File dir = new File(getContext().getCacheDir(), "apks");
        File f = new File(dir, seg);
        if (!f.exists()) throw new FileNotFoundException("Missing APK: " + seg);
        return f;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = resolveTargetFile(uri);
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        String seg = uri.getLastPathSegment();
        String low = seg != null ? seg.toLowerCase(Locale.US) : "";
        if (low.endsWith(".mp4") || low.endsWith(".m4v")) return "video/mp4";
        if (low.endsWith(".mkv")) return "video/x-matroska";
        if (low.endsWith(".avi")) return "video/x-msvideo";
        if (low.endsWith(".webm")) return "video/webm";
        if (low.endsWith(".ts") || low.endsWith(".mov")) return "video/*";
        if (low.endsWith(".mp3")) return "audio/mpeg";
        if (low.endsWith(".flac") || low.endsWith(".wav") || low.endsWith(".m4a")) return "audio/*";
        if (low.endsWith(".jpg") || low.endsWith(".jpeg")) return "image/jpeg";
        if (low.endsWith(".png")) return "image/png";
        if (low.endsWith(".webp")) return "image/webp";
        return "application/vnd.android.package-archive";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        try {
            File f = resolveTargetFile(uri);
            MatrixCursor mc = new MatrixCursor(new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE });
            mc.addRow(new Object[] { f.getName(), f.length() });
            return mc;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) { return null; }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
