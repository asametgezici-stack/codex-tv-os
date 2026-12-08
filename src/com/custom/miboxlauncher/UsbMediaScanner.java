package com.custom.miboxlauncher;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.widget.Toast;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Scans attached USB flash drives / external disks on Android TV for playable movies, audio,
 * photos, and sideloadable APK installers.
 */
public class UsbMediaScanner {

    public enum ItemType {
        VIDEO, APK, AUDIO, IMAGE
    }

    public static class UsbDriveInfo {
        public final String label;
        public final File root;
        public final long freeMb;
        public final long totalMb;

        public UsbDriveInfo(String label, File root, long freeMb, long totalMb) {
            this.label = label;
            this.root = root;
            this.freeMb = freeMb;
            this.totalMb = totalMb;
        }
    }

    public static class UsbMediaItem {
        public final File file;
        public final String displayName;
        public final String folderHint;
        public final String sizeLabel;
        public final ItemType type;

        public UsbMediaItem(File file, String folderHint, ItemType type) {
            this.file = file;
            this.displayName = file.getName();
            this.folderHint = folderHint;
            this.type = type;
            this.sizeLabel = formatSize(file.length());
        }

        public int accentColor() {
            switch (type) {
                case VIDEO: return 0xFFE05A2B;
                case APK: return 0xFF34D399;
                case IMAGE: return 0xFF60A5FA;
                case AUDIO: return 0xFFD4A359;
                default: return 0xFF9CA3AF;
            }
        }
    }

    public static class ScanResult {
        public final List<UsbDriveInfo> drives = new ArrayList<>();
        public final List<UsbMediaItem> items = new ArrayList<>();
    }

    private static final Set<String> VIDEO_EXT = new HashSet<>(Arrays.asList(
            "mp4", "mkv", "avi", "mov", "webm", "ts", "m4v", "3gp", "flv", "wmv"));
    private static final Set<String> AUDIO_EXT = new HashSet<>(Arrays.asList(
            "mp3", "flac", "wav", "m4a", "aac", "ogg"));
    private static final Set<String> IMAGE_EXT = new HashSet<>(Arrays.asList(
            "jpg", "jpeg", "png", "webp"));

    public static ScanResult scanAttachedDrives(Context ctx) {
        ScanResult result = new ScanResult();
        Map<String, UsbDriveInfo> roots = new LinkedHashMap<>();

        // 1. Official StorageManager removable volumes
        try {
            StorageManager sm = (StorageManager) ctx.getSystemService(Context.STORAGE_SERVICE);
            if (sm != null && Build.VERSION.SDK_INT >= 24) {
                Method getPathFile = StorageVolume.class.getDeclaredMethod("getPathFile");
                getPathFile.setAccessible(true);
                for (StorageVolume vol : sm.getStorageVolumes()) {
                    if (!vol.isRemovable()) continue;
                    if (!Environment.MEDIA_MOUNTED.equals(vol.getState())) continue;
                    File dir = (File) getPathFile.invoke(vol);
                    if (dir != null && dir.exists() && dir.isDirectory() && dir.canRead()) {
                        String lbl = vol.getDescription(ctx);
                        if (lbl == null || lbl.trim().isEmpty()) lbl = dir.getName();
                        registerDrive(roots, lbl, dir);
                    }
                }
            }
        } catch (Throwable ignored) {}

        // 2. Direct /storage and /mnt fallback scan for removable USB sticks
        scanMountParent(roots, new File("/storage"));
        scanMountParent(roots, new File("/mnt/media_rw"));

        result.drives.addAll(roots.values());

        for (UsbDriveInfo drive : result.drives) {
            walkDirectory(drive.root, drive.label, 0, result.items);
            if (result.items.size() >= 48) break;
        }

        // Sort: APKs & Videos first, alphabetical inside each group
        Collections.sort(result.items, (a, b) -> {
            int pA = a.type == ItemType.VIDEO ? 0 : (a.type == ItemType.APK ? 1 : (a.type == ItemType.IMAGE ? 2 : 3));
            int pB = b.type == ItemType.VIDEO ? 0 : (b.type == ItemType.APK ? 1 : (b.type == ItemType.IMAGE ? 2 : 3));
            if (pA != pB) return Integer.compare(pA, pB);
            return a.displayName.compareToIgnoreCase(b.displayName);
        });
        if (result.items.size() > 48) {
            result.items.subList(48, result.items.size()).clear();
        }
        return result;
    }

    private static void scanMountParent(Map<String, UsbDriveInfo> roots, File parent) {
        try {
            if (!parent.exists() || !parent.isDirectory()) return;
            File[] children = parent.listFiles();
            if (children == null) return;
            for (File f : children) {
                if (!f.isDirectory() || !f.canRead()) continue;
                String name = f.getName();
                if ("emulated".equals(name) || "self".equals(name) || name.startsWith(".")) continue;
                registerDrive(roots, name, f);
            }
        } catch (Throwable ignored) {}
    }

    private static void registerDrive(Map<String, UsbDriveInfo> roots, String label, File dir) {
        try {
            String key = dir.getCanonicalPath();
            if (roots.containsKey(key)) return;
            long freeMb = 0, totalMb = 0;
            try {
                StatFs sf = new StatFs(dir.getAbsolutePath());
                freeMb = (sf.getAvailableBlocksLong() * sf.getBlockSizeLong()) / (1024L * 1024L);
                totalMb = (sf.getBlockCountLong() * sf.getBlockSizeLong()) / (1024L * 1024L);
            } catch (Throwable ignored) {}
            if (totalMb <= 0) return;
            roots.put(key, new UsbDriveInfo(label, dir, freeMb, totalMb));
        } catch (Throwable ignored) {}
    }

    private static void walkDirectory(File dir, String rootLabel, int depth, List<UsbMediaItem> out) {
        if (depth > 3 || out.size() >= 60) return;
        File[] list;
        try {
            list = dir.listFiles();
        } catch (Throwable ignored) {
            return;
        }
        if (list == null) return;
        for (File f : list) {
            String name = f.getName();
            if (name.startsWith(".") || "Android".equals(name) || "LOST.DIR".equals(name)
                    || "System Volume Information".equals(name)) {
                continue;
            }
            if (f.isDirectory()) {
                walkDirectory(f, rootLabel, depth + 1, out);
            } else if (f.isFile() && f.length() > 0) {
                ItemType type = classifyFile(name);
                if (type != null) {
                    String folder = depth == 0 ? rootLabel : f.getParentFile().getName();
                    out.add(new UsbMediaItem(f, folder, type));
                    if (out.size() >= 60) return;
                }
            }
        }
    }

    private static ItemType classifyFile(String name) {
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot >= name.length() - 1) return null;
        String ext = name.substring(dot + 1).toLowerCase(Locale.US);
        if ("apk".equals(ext)) return ItemType.APK;
        if (VIDEO_EXT.contains(ext)) return ItemType.VIDEO;
        if (AUDIO_EXT.contains(ext)) return ItemType.AUDIO;
        if (IMAGE_EXT.contains(ext)) return ItemType.IMAGE;
        return null;
    }

    public static void launchUsbItem(Context ctx, UsbMediaItem item, boolean tr) {
        if (item == null || item.file == null || !item.file.exists()) return;
        try {
            Uri uri = ApkContentProvider.uriForLocalFile(item.file);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            String mime;
            if (item.type == ItemType.APK) mime = "application/vnd.android.package-archive";
            else if (item.type == ItemType.VIDEO) mime = "video/*";
            else if (item.type == ItemType.AUDIO) mime = "audio/*";
            else mime = "image/*";

            intent.setDataAndType(uri, mime);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            ctx.startActivity(intent);
        } catch (Throwable e) {
            Toast.makeText(ctx,
                    tr ? "Bu dosya için oynatıcı bulunamadı (Mağazadan VLC / Nova kurabilirsiniz)."
                       : "No player installed for this file.",
                    Toast.LENGTH_LONG).show();
        }
    }

    public static String formatSize(long bytes) {
        if (bytes >= 1024L * 1024L * 1024L) {
            return String.format(Locale.US, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0));
        }
        if (bytes >= 1024L * 1024L) {
            return String.format(Locale.US, "%.0f MB", bytes / (1024.0 * 1024.0));
        }
        return Math.max(1L, bytes / 1024L) + " KB";
    }
}
