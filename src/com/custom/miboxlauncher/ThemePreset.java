package com.custom.miboxlauncher;

public class ThemePreset {
    public final String id;
    public final String displayName;
    public final int bgBase;
    public final int bgElevated;
    public final int cardSurface;
    public final int cardSurfaceFocused;
    public final int borderHairline;
    public final int primaryAccent;
    public final int focusStroke;
    public final int textPrimary;
    public final int textSecondary;
    public final boolean adaptiveSubtle;

    public ThemePreset(String id, String displayName,
                       int bgBase, int bgElevated,
                       int cardSurface, int cardSurfaceFocused,
                       int borderHairline, int primaryAccent, int focusStroke,
                       int textPrimary, int textSecondary,
                       boolean adaptiveSubtle) {
        this.id = id;
        this.displayName = displayName;
        this.bgBase = bgBase;
        this.bgElevated = bgElevated;
        this.cardSurface = cardSurface;
        this.cardSurfaceFocused = cardSurfaceFocused;
        this.borderHairline = borderHairline;
        this.primaryAccent = primaryAccent;
        this.focusStroke = focusStroke;
        this.textPrimary = textPrimary;
        this.textSecondary = textSecondary;
        this.adaptiveSubtle = adaptiveSubtle;
    }

    public static final ThemePreset[] PRESETS = new ThemePreset[] {
        new ThemePreset(
            "graphite",
            "Mat Grafit",
            0xFF0A0B0E,
            0xFF121419,
            0x9E16181E,
            0xEE222630,
            0x26FFFFFF,
            0xFFE05A2B,
            0xFFF3F1EC,
            0xFFF3F1EC,
            0xFF8E939E,
            false
        ),
        new ThemePreset(
            "walnut",
            "Sıcak Ceviz",
            0xFF12100E,
            0xFF191613,
            0xFF1C1815,
            0xFF27221D,
            0xFF312B25,
            0xFFD4A359,
            0xFFF5EFE6,
            0xFFF5EFE6,
            0xFF9C9388,
            false
        ),
        new ThemePreset(
            "monochrome",
            "Leica Mono",
            0xFF09090A,
            0xFF111113,
            0xFF141416,
            0xFF1E1E22,
            0xFF27272B,
            0xFFD93829,
            0xFFFFFFFF,
            0xFFFFFFFF,
            0xFF8A8A91,
            false
        ),
        new ThemePreset(
            "pine",
            "Koyu Arduvaz",
            0xFF0D1110,
            0xFF141A18,
            0xFF161D1B,
            0xFF1F2926,
            0xFF2A3531,
            0xFF84A98C,
            0xFFEEF3EF,
            0xFFEEF3EF,
            0xFF8B9993,
            false
        ),
        new ThemePreset(
            "adaptive",
            "Sinema Tonu",
            0xFF0E0F12,
            0xFF15171C,
            0xFF181A20,
            0xFF22252D,
            0xFF2B2E38,
            0xFFD6C7B2,
            0xFFF3F1EC,
            0xFFF3F1EC,
            0xFF90949E,
            true
        )
    };

    public static ThemePreset byId(String id) {
        if (id != null) {
            for (ThemePreset p : PRESETS) {
                if (p.id.equals(id)) return p;
            }
        }
        return PRESETS[0];
    }

    public static int indexOf(String id) {
        for (int i = 0; i < PRESETS.length; i++) {
            if (PRESETS[i].id.equals(id)) return i;
        }
        return 0;
    }
}
