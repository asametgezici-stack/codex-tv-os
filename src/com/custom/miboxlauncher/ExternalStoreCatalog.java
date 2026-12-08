package com.custom.miboxlauncher;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Verified open-source & independent app catalog so users are never locked into Google Play TV.
 */
public class ExternalStoreCatalog {

    public static class StoreApp {
        public final String title;
        public final String category;
        public final String description;
        public final String packageName;
        public final String downloadUrl;
        public final String fileName;

        public StoreApp(String title, String category, String description,
                        String packageName, String downloadUrl, String fileName) {
            this.title = title;
            this.category = category;
            this.description = description;
            this.packageName = packageName;
            this.downloadUrl = downloadUrl;
            this.fileName = fileName;
        }
    }

    public interface DownloadListener {
        void onProgress(int percent, String status);
        void onComplete(File apkFile);
        void onError(String message);
    }

    public static final StoreApp[] APPS = new StoreApp[] {
        new StoreApp(
            "CODEX TV Yansıtma Modülü",
            "EKRAN YANSITMA",
            "iPhone, iPad ve Mac cihazlardan reklamsız, gecikmesiz Full HD 60 FPS ekran yansıtma.",
            "io.github.jqssun.airplay",
            "https://github.com/jqssun/android-airplay-server/releases/download/v0.0.36/app-release.apk",
            "airplay-receiver.apk"
        ),
        new StoreApp(
            "Aurora Store",
            "MAĞAZA",
            "Play Store kısıtlaması olmadan tüm Android uygulamalarını arayıp indiren açık kaynak mağaza.",
            "com.aurora.store",
            "https://auroraoss.com/downloads/AuroraStore/Release/AuroraStore-4.7.5.apk",
            "aurora-store.apk"
        ),
        new StoreApp(
            "F-Droid",
            "MAĞAZA",
            "Bağımsız, reklamsız, binlerce açık kaynak Android uygulamasının resmi deposu.",
            "org.fdroid.fdroid",
            "https://f-droid.org/F-Droid.apk",
            "fdroid.apk"
        ),
        new StoreApp(
            "VLC Media Player",
            "MEDYA",
            "USB, yerel ağ ve canlı yayın akışlarını sorunsuz oynatan açık kaynak medya oynatıcı (ARMv7).",
            "org.videolan.vlc",
            "https://get.videolan.org/vlc-android/3.7.1/VLC-Android-3.7.1-armeabi-v7a.apk",
            "vlc-armv7.apk"
        ),
        new StoreApp(
            "Nova Video Player",
            "MEDYA",
            "Otomatik altyazı ve poster desteğiyle USB/SMB/ağ filmleri için gelişmiş TV oynatıcı.",
            "org.courville.nova",
            "https://github.com/nova-video-player/aos-AVP/releases/download/v6.6.11/org.courville.nova-2677205-6.6.11-20261207.2233-armeabi-v7a-release.apk",
            "nova-player.apk"
        ),
        new StoreApp(
            "LocalSend",
            "DOSYA AKTARIM",
            "Telefon veya bilgisayardan aynı Wi-Fi üzerinden anında APK, video ve dosya gönderimi.",
            "org.localsend.localsend_app",
            "https://github.com/localsend/localsend/releases/download/v1.19.0/LocalSend-1.19.0-android-arm32v7.apk",
            "localsend.apk"
        ),
        new StoreApp(
            "Jellyfin TV",
            "MEDYA",
            "Kendi film ve dizi arşivinizi ev ağınızdan izlemek için tamamen ücretsiz açık kaynak medya merkezi.",
            "org.jellyfin.androidtv",
            "https://github.com/jellyfin/jellyfin-androidtv/releases/download/v0.20.2/jellyfin-androidtv-v0.20.2-release.apk",
            "jellyfin-tv.apk"
        ),
        new StoreApp(
            "Aerial Views 4K",
            "EKRAN KORUYUCU",
            "Apple TV tarzı 4K doğa ve şehir manzaralı açık kaynak ekran koruyucu.",
            "com.neilturner.aerialviews",
            "https://github.com/theothernt/AerialViews/releases/download/1.9.0/aerial-views-1.9.0.apk",
            "aerial-views.apk"
        ),
        new StoreApp(
            "Obtainium",
            "ARAÇ",
            "GitHub, GitLab ve F-Droid üzerindeki uygulamaları doğrudan kaynağından indirip güncel tutar.",
            "dev.imranr.obtainium",
            "https://github.com/ImranR98/Obtainium/releases/download/v1.7.5/app-armeabi-v7a-release.apk",
            "obtainium.apk"
        ),
        new StoreApp(
            "Cromite Tarayıcı",
            "TARAYICI",
            "Reklam engelleyicili, kısıtlamasız Chromium tabanlı tam web tarayıcısı (Android 9 ARMv7).",
            "org.cromite.cromite",
            "https://github.com/uazo/cromite/releases/download/v138.0.7204.184-0509d052981e047d6670967788a3e916c70fd4b9/arm_ChromePublic.apk",
            "cromite-arm.apk"
        )
    };

    public static File getApkCacheDir(Context context) {
        File dir = new File(context.getCacheDir(), "apks");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static void downloadAndInstallAsync(Context context, String urlStr, String safeFileName, DownloadListener listener) {
        Thread t = new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                File outFile = new File(getApkCacheDir(context), safeFileName);
                String currentUrl = urlStr;
                int redirects = 0;

                while (redirects < 6) {
                    URL url = new URL(currentUrl);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setInstanceFollowRedirects(false);
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(20000);
                    conn.setRequestProperty("User-Agent", "CodexTV/4.0");
                    int code = conn.getResponseCode();
                    if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                        String loc = conn.getHeaderField("Location");
                        conn.disconnect();
                        if (loc == null) throw new Exception("Geçersiz yönlendirme");
                        currentUrl = loc;
                        redirects++;
                        continue;
                    }
                    if (code != 200) {
                        throw new Exception("Sunucu hatası (HTTP " + code + ")");
                    }
                    break;
                }

                long total = conn.getContentLengthLong();
                InputStream in = conn.getInputStream();
                FileOutputStream fos = new FileOutputStream(outFile);
                byte[] buf = new byte[16384];
                long downloaded = 0;
                int n;
                int lastPct = -1;
                while ((n = in.read(buf)) != -1) {
                    fos.write(buf, 0, n);
                    downloaded += n;
                    if (total > 0) {
                        int pct = (int) ((downloaded * 100L) / total);
                        if (pct != lastPct && (pct % 4 == 0 || pct == 100)) {
                            lastPct = pct;
                            if (listener != null) {
                                listener.onProgress(pct, "İndiriliyor %" + pct + " (" + (downloaded / (1024 * 1024)) + " MB)");
                            }
                        }
                    } else if (listener != null && (downloaded % (512 * 1024) < 16384)) {
                        listener.onProgress(50, "İndiriliyor… " + (downloaded / (1024 * 1024)) + " MB");
                    }
                }
                fos.flush();
                fos.close();
                in.close();

                if (listener != null) listener.onComplete(outFile);
                triggerApkInstall(context, safeFileName);
            } catch (Throwable e) {
                if (listener != null) listener.onError("İndirme hatası: " + e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
        t.setDaemon(true);
        t.start();
    }

    public static void triggerApkInstall(Context context, String safeFileName) {
        try {
            Uri uri = ApkContentProvider.uriForFile(safeFileName);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            context.startActivity(intent);
        } catch (Throwable ignored) {}
    }
}
