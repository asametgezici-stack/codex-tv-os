package com.custom.miboxlauncher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CodexRemoteService extends Service {

    public static final int PORT = 8787;
    private static final String CHANNEL_ID = "codex_remote_channel";

    public interface ForegroundHandler {
        boolean handleKey(String code);
        String handleAction(String cmd);
    }

    private static volatile ForegroundHandler foregroundHandler;
    private static volatile boolean running = false;
    private static volatile String lastClientIp = "";
    private static volatile long lastClientTimeMs = 0L;
    private static volatile String lockedHlsM3u8 = "";
    private static volatile long lockedHlsSeq = 0L;

    public static String registerLockedHlsPlaylist(String m3u8Content) {
        lockedHlsM3u8 = m3u8Content != null ? m3u8Content : "";
        lockedHlsSeq++;
        return "http://127.0.0.1:" + PORT + "/hls/locked.m3u8?v=" + lockedHlsSeq;
    }

    private ServerSocket serverSocket;
    private ExecutorService pool;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public static void setForegroundHandler(ForegroundHandler handler) {
        foregroundHandler = handler;
    }

    public static String getLastClientInfo() {
        if (lastClientIp.isEmpty() || (System.currentTimeMillis() - lastClientTimeMs) > 60000L) {
            return "";
        }
        return lastClientIp;
    }

    public static String getLocalIpv4Address() {
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            String fallback = null;
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface iface = ifaces.nextElement();
                if (!iface.isUp() || iface.isLoopback()) continue;
                Enumeration<InetAddress> addrs = iface.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        String ip = addr.getHostAddress();
                        if (addr.isSiteLocalAddress()) return ip;
                        if (fallback == null) fallback = ip;
                    }
                }
            }
            if (fallback != null) return fallback;
        } catch (Throwable ignored) {}
        return null;
    }

    public static String getRemoteUrl() {
        String ip = getLocalIpv4Address();
        return ip != null ? ("http://" + ip + ":" + PORT) : null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        startAsQuietForeground();
        startServer();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!running) startServer();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopServer();
    }

    private void startAsQuietForeground() {
        try {
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) {
                    NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID, "CODEX TV Telefon Kumandası", NotificationManager.IMPORTANCE_MIN
                    );
                    ch.setShowBadge(false);
                    nm.createNotificationChannel(ch);
                }
                b = new Notification.Builder(this, CHANNEL_ID);
            } else {
                b = new Notification.Builder(this);
            }
            b.setContentTitle("CODEX TV Kumanda Hazır")
                .setContentText("Yerel ağ kumanda sunucusu aktif (Port " + PORT + ")")
                .setSmallIcon(R.drawable.ic_launcher)
                .setOngoing(true);
            startForeground(101, b.build());
        } catch (Throwable ignored) {}
    }

    private void startServer() {
        if (running) return;
        running = true;
        pool = Executors.newCachedThreadPool();
        Thread acceptThread = new Thread(() -> {
            try {
                serverSocket = new ServerSocket(PORT);
                serverSocket.setReuseAddress(true);
                while (running && !serverSocket.isClosed()) {
                    final Socket client = serverSocket.accept();
                    pool.execute(() -> handleClient(client));
                }
            } catch (Throwable ignored) {
                running = false;
            }
        });
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    private void stopServer() {
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (Throwable ignored) {}
        try { if (pool != null) pool.shutdownNow(); } catch (Throwable ignored) {}
    }

    private String readHttpLine(BufferedInputStream bis) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int prev = -1, cur;
        while ((cur = bis.read()) != -1) {
            if (cur == '\n') {
                byte[] b = baos.toByteArray();
                int len = (b.length > 0 && b[b.length - 1] == '\r') ? b.length - 1 : b.length;
                return new String(b, 0, len, StandardCharsets.UTF_8);
            }
            baos.write(cur);
            prev = cur;
        }
        return baos.size() == 0 ? null : new String(baos.toByteArray(), StandardCharsets.UTF_8);
    }

    private void handleClient(Socket socket) {
        try {
            socket.setSoTimeout(30000);
            InetAddress remoteAddr = socket.getInetAddress();

            // Strictly enforce same local private network (LAN / loopback only)
            if (remoteAddr == null || (!remoteAddr.isSiteLocalAddress() && !remoteAddr.isLoopbackAddress())) {
                sendResponse(socket.getOutputStream(), 403, "text/plain; charset=utf-8",
                    "Yalnızca aynı yerel Wi-Fi ağı üzerinden erişilebilir.");
                return;
            }

            lastClientIp = remoteAddr.getHostAddress();
            lastClientTimeMs = System.currentTimeMillis();

            BufferedInputStream bis = new BufferedInputStream(socket.getInputStream(), 16384);
            String reqLine = readHttpLine(bis);
            if (reqLine == null || reqLine.trim().isEmpty()) return;

            String[] parts = reqLine.split(" ");
            if (parts.length < 2) return;
            String method = parts[0];
            String fullPath = parts[1];

            long contentLength = 0;
            String headerLine;
            while ((headerLine = readHttpLine(bis)) != null && !headerLine.isEmpty()) {
                if (headerLine.toLowerCase(Locale.US).startsWith("content-length:")) {
                    try {
                        contentLength = Long.parseLong(headerLine.substring(15).trim());
                    } catch (Throwable ignored) {}
                }
            }

            String path = fullPath;
            Map<String, String> query = new HashMap<>();
            int qIdx = fullPath.indexOf('?');
            if (qIdx >= 0) {
                path = fullPath.substring(0, qIdx);
                parseQuery(fullPath.substring(qIdx + 1), query);
            }

            OutputStream out = socket.getOutputStream();

            // Binary APK Upload from Phone over Wi-Fi (up to 250 MB)
            if ("POST".equals(method) && "/api/upload-apk".equals(path)) {
                if (contentLength <= 0 || contentLength > 260L * 1024L * 1024L) {
                    sendResponse(out, 400, "application/json; charset=utf-8", "{\"ok\":false,\"msg\":\"Geçersiz dosya boyutu\"}");
                    return;
                }
                String safeName = "uploaded-" + System.currentTimeMillis() + ".apk";
                File outFile = new File(ExternalStoreCatalog.getApkCacheDir(this), safeName);
                FileOutputStream fos = new FileOutputStream(outFile);
                byte[] buf = new byte[16384];
                long remaining = contentLength;
                while (remaining > 0) {
                    int toRead = (int) Math.min(buf.length, remaining);
                    int n = bis.read(buf, 0, toRead);
                    if (n < 0) break;
                    fos.write(buf, 0, n);
                    remaining -= n;
                }
                fos.flush();
                fos.close();

                mainHandler.post(() -> {
                    Toast.makeText(this, "APK alındı, kurulum açılıyor…", Toast.LENGTH_SHORT).show();
                    ExternalStoreCatalog.triggerApkInstall(this, safeName);
                });
                sendResponse(out, 200, "application/json; charset=utf-8", "{\"ok\":true}");
                return;
            }

            // Binary Custom Wallpaper / Album Photo Upload from Phone over Wi-Fi (up to 25 MB)
            if ("POST".equals(method) && "/api/upload-wallpaper".equals(path)) {
                if (contentLength <= 0 || contentLength > 26L * 1024L * 1024L) {
                    sendResponse(out, 400, "application/json; charset=utf-8", "{\"ok\":false,\"msg\":\"Fotoğraf 25 MB altında olmalıdır\"}");
                    return;
                }
                ByteArrayOutputStream imgBuf = new ByteArrayOutputStream((int) Math.min(contentLength, 2097152L));
                byte[] buf = new byte[16384];
                long remaining = contentLength;
                while (remaining > 0) {
                    int toRead = (int) Math.min(buf.length, remaining);
                    int n = bis.read(buf, 0, toRead);
                    if (n < 0) break;
                    imgBuf.write(buf, 0, n);
                    remaining -= n;
                }
                File saved = WallpaperAlbumStore.saveUploadedImage(this, imgBuf.toByteArray(), query.get("name"));
                if (saved != null) {
                    mainHandler.post(() -> {
                        Toast.makeText(this, "Arka plan albümüne eklendi", Toast.LENGTH_SHORT).show();
                        ForegroundHandler fg = foregroundHandler;
                        if (fg != null) fg.handleAction("refresh_wallpaper");
                    });
                    sendResponse(out, 200, "application/json; charset=utf-8",
                            "{\"ok\":true,\"file\":\"" + saved.getName() + "\"}");
                } else {
                    sendResponse(out, 400, "application/json; charset=utf-8", "{\"ok\":false,\"msg\":\"Geçersiz görsel\"}");
                }
                return;
            }

            String body = "";
            if (contentLength > 0 && contentLength < 16384) {
                byte[] buf = new byte[(int) contentLength];
                int read = 0;
                while (read < buf.length) {
                    int n = bis.read(buf, read, buf.length - read);
                    if (n < 0) break;
                    read += n;
                }
                body = new String(buf, 0, read, StandardCharsets.UTF_8);
            }

            if ("GET".equals(method) && "/hls/locked.m3u8".equals(path)) {
                if (remoteAddr != null && remoteAddr.isLoopbackAddress() && !lockedHlsM3u8.isEmpty()) {
                    sendResponse(out, 200, "application/vnd.apple.mpegurl; charset=utf-8", lockedHlsM3u8);
                } else {
                    sendResponse(out, 404, "text/plain", "Not Found");
                }
            } else if ("GET".equals(method) && ("/".equals(path) || "/index.html".equals(path))) {
                sendResponse(out, 200, "text/html; charset=utf-8", RemoteWebAssets.getRemoteHtml());
            } else if ("GET".equals(method) && "/api/status".equals(path)) {
                JSONObject j = new JSONObject();
                j.put("ok", true);
                j.put("ip", getLocalIpv4Address() != null ? getLocalIpv4Address() : "");
                j.put("port", PORT);
                j.put("globalControl", CodexRemoteAccessibilityService.isActive());
                sendResponse(out, 200, "application/json; charset=utf-8", j.toString());
            } else if ("GET".equals(method) && "/api/apps".equals(path)) {
                sendResponse(out, 200, "application/json; charset=utf-8", buildAppsJson());
            } else if ("GET".equals(method) && "/api/wallpapers".equals(path)) {
                sendResponse(out, 200, "application/json; charset=utf-8", buildWallpapersJson());
            } else if ("GET".equals(method) && "/api/wallpaper-file".equals(path)) {
                serveWallpaperFile(out, query.get("name"));
            } else if ("POST".equals(method) && "/api/wallpaper-action".equals(path)) {
                handleWallpaperAction(query);
                sendResponse(out, 200, "application/json; charset=utf-8", buildWallpapersJson());
            } else if ("GET".equals(method) && "/api/profile-name".equals(path)) {
                JSONObject j = new JSONObject();
                j.put("name", HomeLayoutStore.getUserName(this));
                sendResponse(out, 200, "application/json; charset=utf-8", j.toString());
            } else if ("POST".equals(method) && "/api/profile-name".equals(path)) {
                final String cleanName = body.trim();
                HomeLayoutStore.setUserName(this, cleanName);
                mainHandler.post(() -> {
                    Toast.makeText(this, cleanName.isEmpty() ? "Karşılama sıfırlandı" : ("Merhaba " + cleanName), Toast.LENGTH_SHORT).show();
                    ForegroundHandler fg = foregroundHandler;
                    if (fg != null) fg.handleAction("refresh_profile");
                });
                sendResponse(out, 200, "application/json; charset=utf-8", "{\"ok\":true}");
            } else if ("POST".equals(method) && "/api/key".equals(path)) {
                handleKeyCommand(query.get("code"));
                sendResponse(out, 200, "application/json; charset=utf-8", "{\"ok\":true}");
            } else if ("POST".equals(method) && "/api/launch".equals(path)) {
                launchPackage(query.get("pkg"));
                sendResponse(out, 200, "application/json; charset=utf-8", "{\"ok\":true}");
            } else if ("POST".equals(method) && "/api/text".equals(path)) {
                boolean ok = injectText(body);
                sendResponse(out, 200, "application/json; charset=utf-8", "{\"ok\":" + ok + "}");
            } else if ("POST".equals(method) && "/api/touch".equals(path)) {
                handleTouchCommand(query);
                sendResponse(out, 200, "application/json; charset=utf-8", "{\"ok\":true}");
            } else if ("POST".equals(method) && "/api/install-url".equals(path)) {
                String url = query.get("url");
                if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                    String safeName = "url-" + System.currentTimeMillis() + ".apk";
                    ExternalStoreCatalog.downloadAndInstallAsync(this, url, safeName, new ExternalStoreCatalog.DownloadListener() {
                        @Override public void onProgress(int percent, String status) {}
                        @Override public void onComplete(File apkFile) {
                            mainHandler.post(() -> Toast.makeText(CodexRemoteService.this, "APK indirildi, kurulum açılıyor…", Toast.LENGTH_SHORT).show());
                        }
                        @Override public void onError(String message) {
                            mainHandler.post(() -> Toast.makeText(CodexRemoteService.this, message, Toast.LENGTH_LONG).show());
                        }
                    });
                    sendResponse(out, 200, "application/json; charset=utf-8", "{\"ok\":true,\"msg\":\"Mi Box indiriyor, bitince kurulum açılacak\"}");
                } else {
                    sendResponse(out, 400, "application/json; charset=utf-8", "{\"ok\":false,\"msg\":\"Geçersiz adres\"}");
                }
            } else if ("POST".equals(method) && "/api/action".equals(path)) {
                String msg = handleQuickAction(query.get("cmd"));
                JSONObject j = new JSONObject();
                j.put("ok", true);
                j.put("msg", msg);
                sendResponse(out, 200, "application/json; charset=utf-8", j.toString());
            } else {
                sendResponse(out, 404, "text/plain; charset=utf-8", "Not Found");
            }
        } catch (Throwable ignored) {
        } finally {
            try { socket.close(); } catch (Throwable ignored) {}
        }
    }

    private void handleKeyCommand(String code) {
        if (code == null) return;

        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if ("VOL_UP".equals(code) && am != null) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
            return;
        }
        if ("VOL_DOWN".equals(code) && am != null) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
            return;
        }
        if ("MUTE".equals(code) && am != null) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI);
            return;
        }
        if (("PLAY_PAUSE".equals(code) || "NEXT".equals(code) || "PREV".equals(code)) && am != null) {
            int kc = "PLAY_PAUSE".equals(code) ? KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                : ("NEXT".equals(code) ? KeyEvent.KEYCODE_MEDIA_NEXT : KeyEvent.KEYCODE_MEDIA_PREVIOUS);
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, kc));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, kc));
            return;
        }

        if ("HOME".equals(code)) {
            CodexRemoteAccessibilityService acc = CodexRemoteAccessibilityService.getInstance();
            if (acc != null) {
                acc.performHome();
            } else {
                Intent home = new Intent(Intent.ACTION_MAIN);
                home.addCategory(Intent.CATEGORY_HOME);
                home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(home);
            }
            return;
        }

        ForegroundHandler fg = foregroundHandler;
        if (fg != null) {
            mainHandler.post(() -> fg.handleKey(code));
            return;
        }

        CodexRemoteAccessibilityService acc = CodexRemoteAccessibilityService.getInstance();
        if (acc != null) {
            mainHandler.post(() -> {
                if ("BACK".equals(code)) {
                    acc.performBack();
                } else if ("MENU".equals(code)) {
                    acc.performGlobalDpad("LONG_OK");
                } else {
                    acc.performGlobalDpad(code);
                }
            });
        }
    }

    private void handleTouchCommand(Map<String, String> q) {
        CodexRemoteAccessibilityService acc = CodexRemoteAccessibilityService.getInstance();
        if (acc == null) return;
        String action = q.get("action");
        try {
            if ("tap".equals(action)) {
                float x = Float.parseFloat(q.get("x"));
                float y = Float.parseFloat(q.get("y"));
                mainHandler.post(() -> acc.performTap(x, y));
            } else if ("swipe".equals(action)) {
                float x1 = Float.parseFloat(q.get("x1"));
                float y1 = Float.parseFloat(q.get("y1"));
                float x2 = Float.parseFloat(q.get("x2"));
                float y2 = Float.parseFloat(q.get("y2"));
                mainHandler.post(() -> acc.performSwipe(x1, y1, x2, y2, 220));
            }
        } catch (Throwable ignored) {}
    }

    private boolean injectText(String text) {
        CodexRemoteAccessibilityService acc = CodexRemoteAccessibilityService.getInstance();
        return acc != null && acc.inputText(text);
    }

    private String handleQuickAction(String cmd) {
        ForegroundHandler fg = foregroundHandler;
        if (fg != null && cmd != null) {
            if ("theme".equals(cmd) || "bluetooth".equals(cmd) || "livetv".equals(cmd)
                || "mirror".equals(cmd) || "store".equals(cmd) || "settings".equals(cmd)) {
                mainHandler.post(() -> fg.handleAction(cmd));
                return "Açıldı";
            }
        }
        if ("settings".equals(cmd) || "bluetooth".equals(cmd) || "livetv".equals(cmd)
            || "mirror".equals(cmd) || "store".equals(cmd)) {
            Intent home = new Intent(this, MainActivity.class);
            home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(home);
            final String targetCmd = cmd;
            mainHandler.postDelayed(() -> {
                ForegroundHandler f = foregroundHandler;
                if (f != null) f.handleAction(targetCmd);
            }, 350);
            return "CODEX TV açıldı";
        }
        return "Ana ekranda deneyin";
    }

    private String buildWallpapersJson() {
        JSONObject j = new JSONObject();
        try {
            j.put("mode", WallpaperAlbumStore.getMode(this));
            j.put("active", WallpaperAlbumStore.getActiveFileName(this));
            j.put("interval", WallpaperAlbumStore.getIntervalSec(this));
            j.put("dim", WallpaperAlbumStore.getDimPct(this));
            JSONArray arr = new JSONArray();
            for (File f : WallpaperAlbumStore.listPhotos(this)) {
                arr.put(f.getName());
            }
            j.put("files", arr);
        } catch (Throwable ignored) {}
        return j.toString();
    }

    private void serveWallpaperFile(OutputStream out, String name) {
        try {
            if (name == null || name.contains("..") || name.contains("/") || name.contains("\\")) {
                sendResponse(out, 404, "text/plain", "Not Found");
                return;
            }
            File f = new File(WallpaperAlbumStore.getAlbumDir(this), name);
            if (!f.exists() || !f.isFile()) {
                sendResponse(out, 404, "text/plain", "Not Found");
                return;
            }
            long len = f.length();
            String header = "HTTP/1.1 200 OK\r\n"
                + "Content-Type: image/jpeg\r\n"
                + "Content-Length: " + len + "\r\n"
                + "Cache-Control: max-age=120\r\n"
                + "Connection: close\r\n\r\n";
            out.write(header.getBytes(StandardCharsets.UTF_8));
            try (FileInputStream fis = new FileInputStream(f)) {
                byte[] buf = new byte[16384];
                int r;
                while ((r = fis.read(buf)) > 0) out.write(buf, 0, r);
            }
            out.flush();
        } catch (Throwable ignored) {}
    }

    private void handleWallpaperAction(Map<String, String> q) {
        String act = q.get("act");
        String name = q.get("name");
        if ("select".equals(act) && name != null) {
            WallpaperAlbumStore.setActiveFileName(this, name);
            WallpaperAlbumStore.setMode(this, WallpaperAlbumStore.MODE_SINGLE);
        } else if ("delete".equals(act) && name != null) {
            WallpaperAlbumStore.deletePhoto(this, name);
        } else if ("mode".equals(act)) {
            WallpaperAlbumStore.cycleMode(this);
        } else if ("album".equals(act)) {
            if (!WallpaperAlbumStore.listPhotos(this).isEmpty()) {
                WallpaperAlbumStore.setMode(this, WallpaperAlbumStore.MODE_ALBUM);
            }
        } else if ("theme".equals(act)) {
            WallpaperAlbumStore.setMode(this, WallpaperAlbumStore.MODE_THEME);
        }
        mainHandler.post(() -> {
            ForegroundHandler fg = foregroundHandler;
            if (fg != null) fg.handleAction("refresh_wallpaper");
        });
    }

    private void launchPackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i != null) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(i); } catch (Throwable ignored) {}
        }
    }

    private String buildAppsJson() {
        JSONArray arr = new JSONArray();
        try {
            PackageManager pm = getPackageManager();
            String self = getPackageName();
            Set<String> seen = new HashSet<>();
            List<JSONObject> items = new ArrayList<>();

            Intent tvIntent = new Intent(Intent.ACTION_MAIN);
            tvIntent.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
            for (ResolveInfo ri : pm.queryIntentActivities(tvIntent, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(self) || !seen.add(pkg)) continue;
                JSONObject o = new JSONObject();
                o.put("pkg", pkg);
                o.put("label", ri.loadLabel(pm).toString());
                o.put("tag", "TV");
                items.add(o);
            }

            Intent mobIntent = new Intent(Intent.ACTION_MAIN);
            mobIntent.addCategory(Intent.CATEGORY_LAUNCHER);
            for (ResolveInfo ri : pm.queryIntentActivities(mobIntent, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(self) || pkg.equals("com.android.tv.settings") || !seen.add(pkg)) continue;
                JSONObject o = new JSONObject();
                o.put("pkg", pkg);
                o.put("label", ri.loadLabel(pm).toString());
                o.put("tag", "MOBİL");
                items.add(o);
            }

            Collections.sort(items, (a, b) -> a.optString("label").compareToIgnoreCase(b.optString("label")));
            for (JSONObject o : items) arr.put(o);
        } catch (Throwable ignored) {}
        return arr.toString();
    }

    private void parseQuery(String raw, Map<String, String> out) {
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                try {
                    String k = URLDecoder.decode(pair.substring(0, eq), "UTF-8");
                    String v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                    out.put(k, v);
                } catch (Throwable ignored) {}
            }
        }
    }

    private void sendResponse(OutputStream out, int status, String contentType, String body) {
        try {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            String statusText = status == 200 ? "OK" : (status == 403 ? "Forbidden" : "Error");
            String header = "HTTP/1.1 " + status + " " + statusText + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + bytes.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
            out.write(header.getBytes(StandardCharsets.UTF_8));
            out.write(bytes);
            out.flush();
        } catch (Throwable ignored) {}
    }
}
