package com.custom.miboxlauncher;

import android.graphics.drawable.Drawable;

public class AppEntry {
    public final String packageName;
    public final String label;
    public final Drawable banner;
    public final Drawable icon;
    public final boolean isTvApp;
    public final String categoryTag;
    public final int accentColor;

    public AppEntry(String packageName, String label, Drawable banner, Drawable icon,
                    boolean isTvApp, String categoryTag, int accentColor) {
        this.packageName = packageName;
        this.label = label;
        this.banner = banner;
        this.icon = icon;
        this.isTvApp = isTvApp;
        this.categoryTag = categoryTag;
        this.accentColor = accentColor;
    }

    public boolean hasWideBanner() {
        if (banner == null) return false;
        int w = banner.getIntrinsicWidth();
        int h = banner.getIntrinsicHeight();
        return w > 0 && h > 0 && ((float) w / (float) h) >= 1.25f;
    }
}
