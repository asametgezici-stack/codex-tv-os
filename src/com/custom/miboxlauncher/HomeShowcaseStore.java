package com.custom.miboxlauncher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Manages persisted user-customizable Home showcase rails:
 * 1) Platform Showcase Rail (Netflix, Apple TV, HBO Max, Prime Video, PuhuTV, TOD, TV+ or any chosen app)
 * 2) Personal Assignable Slots Rail (user-fillable slots with "" meaning an open "+ Select App" slot)
 */
public class HomeShowcaseStore {

    private static final String PREFS = "codex_tv_prefs_v4";
    private static final String KEY_PLATFORM_SLOTS = "home_platform_slots_v1";
    private static final String KEY_PERSONAL_SLOTS = "home_personal_slots_v2";

    private static final List<String> DEFAULT_PLATFORM_PKGS = Arrays.asList(
        "com.netflix.ninja",
        "com.apple.atve.androidtv.appletv",
        "com.wbd.stream",
        "com.amazon.amazonvideo.livingroom",
        "com.dogusdigital.puhutv",
        "com.beonetv.tod",
        "com.turkcell.ott"
    );

    private static final List<String> DEFAULT_PERSONAL_SEED_PKGS = Arrays.asList(
        "org.cromite.cromite",
        "com.google.android.youtube.tvmusic"
    );

    public static List<String> getPlatformSlots(Context ctx, Map<String, AppEntry> installedMap) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_PLATFORM_SLOTS, null);
        if (raw == null) {
            List<String> defaults = new ArrayList<>();
            for (String pkg : DEFAULT_PLATFORM_PKGS) {
                if (installedMap.containsKey(pkg)) defaults.add(pkg);
            }
            if (defaults.isEmpty()) {
                for (AppEntry e : installedMap.values()) {
                    defaults.add(e.packageName);
                    if (defaults.size() >= 6) break;
                }
            }
            saveList(ctx, KEY_PLATFORM_SLOTS, defaults);
            return defaults;
        }
        return parseList(raw);
    }

    public static void savePlatformSlots(Context ctx, List<String> pkgs) {
        saveList(ctx, KEY_PLATFORM_SLOTS, pkgs);
    }

    public static void resetPlatformSlots(Context ctx, Map<String, AppEntry> installedMap) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_PLATFORM_SLOTS).apply();
        getPlatformSlots(ctx, installedMap);
    }

    /** Personal slots allow "" entries to represent open user-assignable empty slots! */
    public static List<String> getPersonalSlots(Context ctx, Map<String, AppEntry> installedMap) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_PERSONAL_SLOTS, null);
        if (raw == null) {
            List<String> defaults = new ArrayList<>();
            for (String pkg : DEFAULT_PERSONAL_SEED_PKGS) {
                if (installedMap.containsKey(pkg)) defaults.add(pkg);
            }
            while (defaults.size() < 6) {
                defaults.add(""); // Open user-fillable slot!
            }
            saveList(ctx, KEY_PERSONAL_SLOTS, defaults);
            return defaults;
        }
        List<String> parsed = parseList(raw);
        if (parsed.size() < 4) {
            while (parsed.size() < 4) parsed.add("");
        }
        return parsed;
    }

    public static void savePersonalSlots(Context ctx, List<String> pkgs) {
        saveList(ctx, KEY_PERSONAL_SLOTS, pkgs);
    }

    public static String getShowcaseTag(AppEntry app, boolean tr) {
        if (app == null) return tr ? "BOŞ YUVA" : "EMPTY SLOT";
        String pkg = app.packageName;
        if ("com.netflix.ninja".equals(pkg)) return "4K HDR • STREAMING";
        if ("com.apple.atve.androidtv.appletv".equals(pkg)) return "APPLE ORIGINALS";
        if ("com.wbd.stream".equals(pkg)) return "HBO & WARNER";
        if ("com.amazon.amazonvideo.livingroom".equals(pkg)) return "PRIME ORIGINALS";
        if ("com.dogusdigital.puhutv".equals(pkg)) return tr ? "YERLİ DİZİ ARŞİVİ" : "SERIES & FILM";
        if ("com.beonetv.tod".equals(pkg)) return tr ? "SPOR & SİNEMA" : "SPORTS & CINEMA";
        if ("com.turkcell.ott".equals(pkg)) return tr ? "CANLI TV & FİLM" : "LIVE TV & MOVIES";
        if ("com.google.android.youtube.tv".equals(pkg)) return "4K VİDEO & CANLI";
        if ("com.google.android.youtube.tvmusic".equals(pkg)) return tr ? "MÜZİK & KLİP" : "MUSIC";
        if ("org.cromite.cromite".equals(pkg)) return tr ? "HIZLI WEB TARAYICI" : "WEB BROWSER";
        if ("com.aurora.store".equals(pkg)) return tr ? "AÇIK MAĞAZA" : "OPEN STORE";
        return app.categoryTag;
    }

    public static String getShowcaseSubtitle(AppEntry app, boolean tr) {
        if (app == null) return tr ? "İstediğiniz uygulamayı seçin" : "Tap to assign any app";
        String pkg = app.packageName;
        if ("com.netflix.ninja".equals(pkg)) return tr ? "Özel Diziler, Filmler & Belgeseller" : "Series, Films & Documentaries";
        if ("com.apple.atve.androidtv.appletv".equals(pkg)) return tr ? "Dolby Vision Apple Orijinal Yapımlar" : "Dolby Vision Apple Originals";
        if ("com.wbd.stream".equals(pkg)) return tr ? "HBO, DC, Warner Bros. Seçkileri" : "HBO, DC & Warner Bros. Originals";
        if ("com.amazon.amazonvideo.livingroom".equals(pkg)) return tr ? "Prime Özel Diziler & Sinema" : "Prime Originals & Cinema";
        if ("com.dogusdigital.puhutv".equals(pkg)) return tr ? "Ücretsiz Yerli Diziler & Filmler" : "Turkish Drama & Film Archive";
        if ("com.beonetv.tod".equals(pkg)) return tr ? "Süper Lig, Premier Lig & İçerikler" : "Live Football & Entertainment";
        if ("com.turkcell.ott".equals(pkg)) return tr ? "Kanallar, Maçlar ve Film Arşivi" : "TV Channels & Movies";
        if ("org.cromite.cromite".equals(pkg)) return tr ? "Reklamsız Hızlı Web Gezintisi" : "Ad-free Fast Web Browsing";
        if ("com.tcl.browser".equals(pkg)) return tr ? "TV İçin Web Tarayıcısı" : "TV Web Browser";
        if ("com.google.android.youtube.tvmusic".equals(pkg)) return tr ? "Müziğe ve Listelere Geç" : "Music & Playlists";
        if ("com.aurora.store".equals(pkg)) return tr ? "Kısıtlamasız Uygulama İndir" : "Install Any App";
        return app.isTvApp
            ? (tr ? "Android TV Vitrin Uygulaması" : "Android TV Showcase App")
            : (tr ? "Özel Atanan Uygulama" : "Custom Assigned App");
    }

    private static List<String> parseList(String raw) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String v = arr.optString(i, "");
                out.add(v != null ? v : "");
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static void saveList(Context ctx, String key, List<String> list) {
        JSONArray arr = new JSONArray();
        for (String s : list) arr.put(s != null ? s : "");
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(key, arr.toString()).apply();
    }
}
