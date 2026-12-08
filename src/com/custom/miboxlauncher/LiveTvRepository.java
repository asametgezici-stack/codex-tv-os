package com.custom.miboxlauncher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CODEX LIVE TV channel directory (country-categorized free-to-air streams + Favorites + Last Watched).
 */
public class LiveTvRepository {

    private static final String TV_PREFS = "codex_live_tv_prefs";
    private static final String KEY_FAV_CHANNELS = "favorite_channels_json";
    private static final String KEY_LAST_CHANNEL = "last_channel_json";
    private static final String KEY_PREF_QUALITY_H = "preferred_quality_height"; // 0 = MAX (4K/1440p/1080p+)

    public static class Country {
        public final String code;
        public final String tag;
        public final String name;

        public Country(String code, String tag, String name) {
            this.code = code;
            this.tag = tag;
            this.name = name;
        }
    }

    public static class Channel {
        public final String name;
        public final String category;
        public final String streamUrl;
        public final String countryName;
        public final int priority;
        public final int reportedHeight;

        public Channel(String name, String category, String streamUrl, String countryName, int priority) {
            this(name, category, streamUrl, countryName, priority, 0);
        }

        public Channel(String name, String category, String streamUrl, String countryName, int priority, int reportedHeight) {
            this.name = name;
            this.category = category;
            this.streamUrl = streamUrl;
            this.countryName = countryName;
            this.priority = priority;
            this.reportedHeight = reportedHeight;
        }

        public String getQualityBadge() {
            if (reportedHeight >= 2000) return "4K";
            if (reportedHeight >= 1350) return "1440p";
            if (reportedHeight >= 1000) return "1080p";
            if (reportedHeight >= 700) return "720p";
            if (reportedHeight > 0) return reportedHeight + "p";
            return "";
        }

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("name", name);
                o.put("cat", category);
                o.put("url", streamUrl);
                o.put("country", countryName);
                o.put("res", reportedHeight);
            } catch (Throwable ignored) {}
            return o;
        }

        public static Channel fromJson(JSONObject o) {
            if (o == null) return null;
            String url = o.optString("url", "");
            if (url.isEmpty()) return null;
            return new Channel(
                o.optString("name", "Kanal"),
                o.optString("cat", "Genel"),
                url,
                o.optString("country", ""),
                0,
                o.optInt("res", 0)
            );
        }
    }

    public interface LoadCallback {
        void onLoaded(List<Channel> channels, String error);
    }

    public static final Country FAVORITES_COUNTRY = new Country("fav", "★", "Favoriler");

    public static Country getCountryByCode(String code) {
        if (code != null) {
            for (Country c : COUNTRIES) {
                if (c.code.equalsIgnoreCase(code)) return c;
            }
        }
        return COUNTRIES[1];
    }

    /** Auto-selects the matching country based on device language/locale (or manual CODEX language override). */
    public static Country getDefaultCountryForLocale(Context context) {
        String code = CodexI18n.getDefaultCountryCode(context);
        for (Country c : COUNTRIES) {
            if (!"fav".equals(c.code) && c.code.equalsIgnoreCase(code)) {
                return c;
            }
        }
        return getCountryByCode("int");
    }

    public static final Country[] COUNTRIES = new Country[] {
        FAVORITES_COUNTRY,
        new Country("tr", "TR", "Türkiye"),
        new Country("az", "AZ", "Azerbaycan"),
        new Country("de", "DE", "Almanya"),
        new Country("gb", "UK", "İngiltere"),
        new Country("us", "US", "ABD"),
        new Country("fr", "FR", "Fransa"),
        new Country("it", "IT", "İtalya"),
        new Country("es", "ES", "İspanya"),
        new Country("nl", "NL", "Hollanda"),
        new Country("jp", "JP", "Japonya"),
        new Country("kr", "KR", "Güney Kore"),
        new Country("ru", "RU", "Rusya"),
        new Country("br", "BR", "Brezilya"),
        new Country("int", "INT", "Uluslararası")
    };

    private static final String[] TR_FEATURED = new String[] {
        "trt 1", "trt haber", "trt spor", "trt spor yildiz", "trt spor yıldız",
        "trt belgesel", "trt çocuk", "trt cocuk", "trt müzik", "trt muzik", "trt 2",
        "kanal d", "atv", "show tv", "tv8", "ntv", "cnn türk", "cnn turk",
        "a haber", "a spor", "halk tv", "sözcü", "sozcu", "habertürk", "haberturk",
        "bloomberg ht", "star tv", "now", "tlc", "dmax"
    };

    private static final Pattern GROUP_PAT = Pattern.compile("group-title=\"([^\"]*)\"");
    private static final Pattern HEIGHT_PAT = Pattern.compile("\\((\\d{3,4})p\\)", Pattern.CASE_INSENSITIVE);
    private static final Map<String, List<Channel>> CACHE = new HashMap<>();

    /** 0 = En Yüksek (4K / 1440p / 1080p+), or explicit max height like 2160, 1440, 1080, 720, 480, 360. */
    public static int getPreferredQualityHeight(Context context) {
        return context.getSharedPreferences(TV_PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_PREF_QUALITY_H, 0);
    }

    public static void setPreferredQualityHeight(Context context, int height) {
        context.getSharedPreferences(TV_PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_PREF_QUALITY_H, Math.max(0, height)).apply();
    }

    public static List<Channel> getFavoriteChannels(Context context) {
        List<Channel> list = new ArrayList<>();
        try {
            SharedPreferences sp = context.getSharedPreferences(TV_PREFS, Context.MODE_PRIVATE);
            String raw = sp.getString(KEY_FAV_CHANNELS, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                Channel c = Channel.fromJson(arr.optJSONObject(i));
                if (c != null) list.add(c);
            }
        } catch (Throwable ignored) {}
        return list;
    }

    public static boolean isFavorite(Context context, String streamUrl) {
        if (streamUrl == null) return false;
        for (Channel c : getFavoriteChannels(context)) {
            if (streamUrl.equals(c.streamUrl)) return true;
        }
        return false;
    }

    public static boolean toggleFavorite(Context context, Channel channel) {
        if (channel == null) return false;
        List<Channel> favs = getFavoriteChannels(context);
        boolean removed = false;
        for (int i = 0; i < favs.size(); i++) {
            if (channel.streamUrl.equals(favs.get(i).streamUrl)) {
                favs.remove(i);
                removed = true;
                break;
            }
        }
        if (!removed) {
            favs.add(0, channel);
        }
        JSONArray arr = new JSONArray();
        for (Channel c : favs) arr.put(c.toJson());
        context.getSharedPreferences(TV_PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_FAV_CHANNELS, arr.toString()).apply();
        return !removed;
    }

    public static void saveLastWatched(Context context, Channel channel) {
        if (channel == null) return;
        context.getSharedPreferences(TV_PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LAST_CHANNEL, channel.toJson().toString()).apply();
    }

    public static Channel getLastWatched(Context context) {
        try {
            String raw = context.getSharedPreferences(TV_PREFS, Context.MODE_PRIVATE)
                .getString(KEY_LAST_CHANNEL, null);
            if (raw != null && !raw.isEmpty()) {
                return Channel.fromJson(new JSONObject(raw));
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static void fetchCountryAsync(Context context, Country country, LoadCallback callback) {
        if ("fav".equals(country.code)) {
            callback.onLoaded(getFavoriteChannels(context), null);
            return;
        }

        synchronized (CACHE) {
            List<Channel> cached = CACHE.get(country.code);
            if (cached != null && !cached.isEmpty()) {
                callback.onLoaded(cached, null);
                return;
            }
        }

        Thread t = new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                String urlStr = "https://iptv-org.github.io/iptv/countries/" + country.code + ".m3u";
                URL url = new URL(urlStr);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(7000);
                conn.setReadTimeout(9000);
                conn.setRequestProperty("User-Agent", "CodexLiveTV/4.3");
                if (conn.getResponseCode() != 200) {
                    callback.onLoaded(Collections.emptyList(), "Liste alınamadı (HTTP " + conn.getResponseCode() + ")");
                    return;
                }

                List<Channel> list = new ArrayList<>();
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                String line;
                String pendingName = null;
                String pendingCat = "Genel";
                int pendingPrio = 50;
                int pendingRes = 0;

                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) continue;
                    if (line.startsWith("#EXTINF:")) {
                        String rawGroup = "General";
                        Matcher m = GROUP_PAT.matcher(line);
                        if (m.find()) rawGroup = m.group(1);
                        int comma = line.lastIndexOf(',');
                        String rawName = comma >= 0 ? line.substring(comma + 1).trim() : "Kanal";

                        int resH = 0;
                        Matcher hm = HEIGHT_PAT.matcher(rawName);
                        if (hm.find()) {
                            try { resH = Integer.parseInt(hm.group(1)); } catch (Throwable ignored) {}
                        } else if (rawName.toUpperCase(Locale.US).contains("4K") || rawName.toUpperCase(Locale.US).contains("UHD")) {
                            resH = 2160;
                        }

                        boolean geoBlocked = rawName.toLowerCase(Locale.US).contains("geo-blocked");
                        boolean not247 = rawName.toLowerCase(Locale.US).contains("not 24/7");
                        String cleanName = rawName
                            .replaceAll("\\s*\\[[^\\]]*\\]", "")
                            .replaceAll("\\s*\\(\\d+p\\)", "")
                            .trim();
                        if (cleanName.isEmpty()) cleanName = rawName;

                        pendingName = cleanName;
                        pendingCat = mapCategory(rawGroup);
                        pendingRes = resH;
                        pendingPrio = computePriority(country.code, cleanName, geoBlocked, not247, resH);
                    } else if (!line.startsWith("#") && pendingName != null) {
                        if (line.startsWith("http://") || line.startsWith("https://")) {
                            String streamUrl = upgradeOfficialHighResUrl(country.code, pendingName, line);
                            int finalRes = pendingRes;
                            if (streamUrl.contains("medya.trt.com.tr/master.m3u8")) {
                                finalRes = Math.max(finalRes, 1440);
                            } else if (streamUrl.contains("_1080p.m3u8") || streamUrl.contains("1080")) {
                                finalRes = Math.max(finalRes, 1080);
                            }
                            list.add(new Channel(pendingName, pendingCat, streamUrl, country.name, pendingPrio, finalRes));
                        }
                        pendingName = null;
                    }
                }
                br.close();

                Collections.sort(list, (a, b) -> {
                    int cmp = Integer.compare(a.priority, b.priority);
                    if (cmp != 0) return cmp;
                    int rCmp = Integer.compare(b.reportedHeight, a.reportedHeight);
                    return rCmp != 0 ? rCmp : a.name.compareToIgnoreCase(b.name);
                });

                synchronized (CACHE) {
                    CACHE.put(country.code, list);
                }
                callback.onLoaded(list, null);
            } catch (Throwable e) {
                callback.onLoaded(Collections.emptyList(), "Bağlantı hatası: " + e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
        t.setDaemon(true);
        t.start();
    }

    /**
     * Upgrades known Turkish public free-to-air streams to their official multi-bitrate master URLs
     * (e.g. TRT 1440p QHD official streams, ATV/Show TV master playlists with 1080p..360p quality tiers).
     */
    private static String upgradeOfficialHighResUrl(String countryCode, String name, String url) {
        if (!"tr".equals(countryCode) || name == null) return url;
        String lower = name.toLowerCase(new Locale("tr", "TR"));
        if (lower.equals("trt spor")) {
            return "https://tv-trtspor1.medya.trt.com.tr/master.m3u8";
        }
        if (lower.startsWith("trt spor y")) {
            return "https://tv-trtspor2.medya.trt.com.tr/master.m3u8";
        }
        if (url.endsWith("/atv/atv_1080p.m3u8")) {
            return url.replace("/atv/atv_1080p.m3u8", "/atv/atv.m3u8");
        }
        if (url.endsWith("/showtv/showtv_1080p.m3u8")) {
            return url.replace("/showtv/showtv_1080p.m3u8", "/showtv/showtv.m3u8");
        }
        return url;
    }

    private static int computePriority(String countryCode, String name, boolean geoBlocked, boolean not247, int resH) {
        int p = 50;
        if (resH >= 1350) p -= 12;
        else if (resH >= 1000) p -= 6;
        else if (resH > 0 && resH < 700) p += 15;
        if (not247) p += 30;
        if (geoBlocked) p += 40;
        if ("tr".equals(countryCode)) {
            String lower = name.toLowerCase(new Locale("tr", "TR"));
            for (int i = 0; i < TR_FEATURED.length; i++) {
                String f = TR_FEATURED[i];
                boolean matched = lower.equals(f)
                    || lower.startsWith(f + " (")
                    || lower.equals(f + " hd")
                    || lower.equals(f + " sd")
                    || (f.length() >= 5 && lower.startsWith(f));
                if (matched && (resH == 0 || resH >= 720)) {
                    return i;
                }
            }
        }
        return p;
    }

    private static String mapCategory(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "Genel";
        String primary = raw.split(";")[0].trim().toLowerCase(Locale.US);
        if (primary.contains("news")) return "Haber";
        if (primary.contains("sport")) return "Spor";
        if (primary.contains("doc")) return "Belgesel";
        if (primary.contains("kid") || primary.contains("anim")) return "Çocuk";
        if (primary.contains("music")) return "Müzik";
        if (primary.contains("movie") || primary.contains("series") || primary.contains("classic")) return "Sinema";
        if (primary.contains("entertain") || primary.contains("comedy") || primary.contains("lifestyle")) return "Eğlence";
        if (primary.contains("business")) return "Ekonomi";
        if (primary.contains("culture") || primary.contains("educat") || primary.contains("science")) return "Kültür";
        if (primary.contains("relig")) return "Dini";
        return "Genel";
    }
}
