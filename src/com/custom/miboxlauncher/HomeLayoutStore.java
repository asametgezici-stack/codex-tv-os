package com.custom.miboxlauncher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Manages persisted user personalization:
 * 1) Reorderable Home screen section order (up/down rearrangement of shelves)
 * 2) Personalized user display name for "Merhaba [İsim]" greeting across CODEX OS
 */
public class HomeLayoutStore {

    private static final String PREFS = "codex_tv_prefs_v4";
    private static final String KEY_RAIL_ORDER = "home_rail_order_v1";
    private static final String KEY_USER_NAME = "codex_user_name_v1";

    public static final List<String> DEFAULT_RAILS = Arrays.asList(
            "favorites",
            "youtube",
            "platforms",
            "livetv",
            "personal",
            "usb",
            "tools",
            "device"
    );

    public static String getUserName(Context ctx) {
        if (ctx == null) return "";
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_USER_NAME, "").trim();
    }

    public static void setUserName(Context ctx, String name) {
        if (ctx == null) return;
        String clean = name != null ? name.trim() : "";
        if (clean.length() > 26) clean = clean.substring(0, 26);
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_USER_NAME, clean).apply();
    }

    public static List<String> getRailOrder(Context ctx) {
        if (ctx == null) return new ArrayList<>(DEFAULT_RAILS);
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_RAIL_ORDER, null);
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>(DEFAULT_RAILS);
        }
        List<String> parsed = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String id = arr.optString(i, "");
                if (DEFAULT_RAILS.contains(id) && !parsed.contains(id)) {
                    parsed.add(id);
                }
            }
        } catch (Throwable ignored) {}
        for (String defId : DEFAULT_RAILS) {
            if (!parsed.contains(defId)) parsed.add(defId);
        }
        return parsed;
    }

    public static void saveRailOrder(Context ctx, List<String> order) {
        if (ctx == null || order == null) return;
        JSONArray arr = new JSONArray();
        for (String id : order) arr.put(id);
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_RAIL_ORDER, arr.toString()).apply();
    }

    public static void moveRail(Context ctx, int index, int delta) {
        List<String> list = getRailOrder(ctx);
        int target = index + delta;
        if (index < 0 || index >= list.size() || target < 0 || target >= list.size()) return;
        Collections.swap(list, index, target);
        saveRailOrder(ctx, list);
    }

    public static void resetRailOrder(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_RAIL_ORDER).apply();
    }

    public static String getRailDisplayTitle(String id, boolean tr) {
        if ("favorites".equals(id)) return tr ? "Favori Uygulamalar" : "Favorites";
        if ("youtube".equals(id)) return tr ? "YouTube • Trendler" : "YouTube • Trending";
        if ("platforms".equals(id)) return tr ? "Yayın Platformları" : "Streaming Platforms";
        if ("livetv".equals(id)) return "CODEX Live TV";
        if ("personal".equals(id)) return tr ? "Kişisel Alanlarım" : "Personal Slots";
        if ("usb".equals(id)) return tr ? "USB Medya & APK Dosyaları" : "USB Media & APKs";
        if ("tools".equals(id)) return tr ? "Hızlı Araçlar & Kontrol" : "Quick Tools";
        if ("device".equals(id)) return tr ? "Cihaz & Sistem Özeti" : "Device Summary";
        return id;
    }
}
