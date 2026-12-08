package com.custom.miboxlauncher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/**
 * CODEX OS Localization & Automatic Region/Country Engine.
 * - Detects device system language & country automatically ("auto")
 * - Allows optional manual language override in CODEX Settings
 * - Maps active language/locale -> matching Live TV country (e.g. tr -> Türkiye, de -> Germany, en -> US/UK)
 */
public class CodexI18n {

    private static final String PREFS = "codex_tv_prefs_v4";
    private static final String KEY_LANG_OVERRIDE = "codex_lang_override"; // "auto", "tr", "en", "de", "fr", "es", "ru", "az"

    public static final String[] LANG_OPTIONS = new String[] {
        "auto", "tr", "en", "de", "fr", "es", "ru", "az"
    };

    public static String getLangOverride(Context ctx) {
        if (ctx == null) return "auto";
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LANG_OVERRIDE, "auto");
    }

    public static void setLangOverride(Context ctx, String code) {
        if (ctx == null) return;
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LANG_OVERRIDE, code != null ? code : "auto").apply();
    }

    public static String cycleLangOverride(Context ctx) {
        String cur = getLangOverride(ctx);
        int idx = 0;
        for (int i = 0; i < LANG_OPTIONS.length; i++) {
            if (LANG_OPTIONS[i].equals(cur)) {
                idx = i;
                break;
            }
        }
        String next = LANG_OPTIONS[(idx + 1) % LANG_OPTIONS.length];
        setLangOverride(ctx, next);
        return next;
    }

    /** Returns active 2-letter language code ("tr", "en", "de", "fr", "es", "ru", "az", etc.). */
    public static String getActiveLang(Context ctx) {
        String ov = getLangOverride(ctx);
        if (ov != null && !"auto".equals(ov) && !ov.isEmpty()) {
            return ov.toLowerCase(Locale.US);
        }
        String sys = Locale.getDefault().getLanguage();
        if (sys == null || sys.isEmpty()) return "tr";
        return sys.toLowerCase(Locale.US);
    }

    public static Locale getActiveLocale(Context ctx) {
        String lang = getActiveLang(ctx);
        if ("tr".equals(lang)) return new Locale("tr", "TR");
        if ("az".equals(lang)) return new Locale("az", "AZ");
        if ("de".equals(lang)) return Locale.GERMANY;
        if ("fr".equals(lang)) return Locale.FRANCE;
        if ("es".equals(lang)) return new Locale("es", "ES");
        if ("ru".equals(lang)) return new Locale("ru", "RU");
        if ("en".equals(lang)) {
            String c = Locale.getDefault().getCountry();
            return "GB".equalsIgnoreCase(c) ? Locale.UK : Locale.US;
        }
        return Locale.getDefault();
    }

    /** Maps active language/locale to the matching LiveTvRepository country code. */
    public static String getDefaultCountryCode(Context ctx) {
        String ov = getLangOverride(ctx);
        if (ov != null && !"auto".equals(ov)) {
            return mapLangToCountry(ov, "");
        }
        Locale def = Locale.getDefault();
        String lang = def.getLanguage() != null ? def.getLanguage().toLowerCase(Locale.US) : "";
        String region = def.getCountry() != null ? def.getCountry().toUpperCase(Locale.US) : "";
        return mapLangToCountry(lang, region);
    }

    private static String mapLangToCountry(String lang, String region) {
        if ("tr".equals(lang) || "TR".equals(region)) return "tr";
        if ("az".equals(lang) || "AZ".equals(region)) return "az";
        if ("de".equals(lang) || "DE".equals(region) || "AT".equals(region) || "CH".equals(region)) return "de";
        if ("fr".equals(lang) || "FR".equals(region)) return "fr";
        if ("it".equals(lang) || "IT".equals(region)) return "it";
        if ("es".equals(lang) || "ES".equals(region)) return "es";
        if ("nl".equals(lang) || "NL".equals(region)) return "nl";
        if ("ja".equals(lang) || "JP".equals(region)) return "jp";
        if ("ko".equals(lang) || "KR".equals(region)) return "kr";
        if ("ru".equals(lang) || "RU".equals(region)) return "ru";
        if ("pt".equals(lang) || "BR".equals(region)) return "br";
        if ("en".equals(lang)) {
            if ("GB".equals(region) || "UK".equals(region)) return "gb";
            return "us";
        }
        return "int";
    }

    public static String getLangDisplayLabel(Context ctx) {
        String ov = getLangOverride(ctx);
        String active = getActiveLang(ctx);
        String nativeName = langNativeName(active);
        String countryCode = getDefaultCountryCode(ctx).toUpperCase(Locale.US);
        if ("auto".equals(ov)) {
            return isTr(ctx)
                ? ("Otomatik (" + nativeName + " • " + countryCode + ")")
                : ("Auto (" + nativeName + " • " + countryCode + ")");
        }
        return nativeName + " (" + countryCode + ")";
    }

    private static String langNativeName(String lang) {
        if ("tr".equals(lang)) return "Türkçe";
        if ("az".equals(lang)) return "Azərbaycanca";
        if ("de".equals(lang)) return "Deutsch";
        if ("fr".equals(lang)) return "Français";
        if ("es".equals(lang)) return "Español";
        if ("ru".equals(lang)) return "Русский";
        if ("it".equals(lang)) return "Italiano";
        if ("nl".equals(lang)) return "Nederlands";
        if ("ja".equals(lang)) return "日本語";
        if ("ko".equals(lang)) return "한국어";
        if ("pt".equals(lang)) return "Português";
        return "English";
    }

    public static boolean isTr(Context ctx) {
        return "tr".equals(getActiveLang(ctx));
    }

    public static String greeting(Context ctx, int hour) {
        String l = getActiveLang(ctx);
        String name = HomeLayoutStore.getUserName(ctx);
        String timeStr;
        if ("tr".equals(l)) {
            if (hour >= 5 && hour < 12) timeStr = "Günaydın";
            else if (hour >= 12 && hour < 18) timeStr = "İyi günler";
            else if (hour >= 18 && hour < 23) timeStr = "İyi akşamlar";
            else timeStr = "İyi geceler";
            return name.isEmpty() ? timeStr : ("Merhaba " + name + "  •  " + timeStr);
        }
        if ("az".equals(l)) {
            if (hour >= 5 && hour < 12) timeStr = "Sabahınız xeyir";
            else if (hour >= 12 && hour < 18) timeStr = "Günortanız xeyir";
            else if (hour >= 18 && hour < 23) timeStr = "Axşamınız xeyir";
            else timeStr = "Gecəniz xeyrə";
            return name.isEmpty() ? timeStr : ("Salam " + name + "  •  " + timeStr);
        }
        if ("de".equals(l)) {
            if (hour >= 5 && hour < 12) timeStr = "Guten Morgen";
            else if (hour >= 12 && hour < 18) timeStr = "Guten Tag";
            else if (hour >= 18 && hour < 23) timeStr = "Guten Abend";
            else timeStr = "Gute Nacht";
            return name.isEmpty() ? timeStr : ("Hallo " + name + "  •  " + timeStr);
        }
        if ("fr".equals(l)) {
            timeStr = (hour >= 5 && hour < 18) ? "Bonjour" : "Bonsoir";
            return name.isEmpty() ? timeStr : (timeStr + " " + name);
        }
        if ("es".equals(l)) {
            if (hour >= 5 && hour < 12) timeStr = "Buenos días";
            else if (hour >= 12 && hour < 20) timeStr = "Buenas tardes";
            else timeStr = "Buenas noches";
            return name.isEmpty() ? timeStr : ("Hola " + name + "  •  " + timeStr);
        }
        if ("ru".equals(l)) {
            if (hour >= 5 && hour < 12) timeStr = "Доброе утро";
            else if (hour >= 12 && hour < 18) timeStr = "Добрый день";
            else if (hour >= 18 && hour < 23) timeStr = "Добрый вечер";
            else timeStr = "Доброй ночи";
            return name.isEmpty() ? timeStr : ("Привет, " + name + "  •  " + timeStr);
        }
        if (hour >= 5 && hour < 12) timeStr = "Good morning";
        else if (hour >= 12 && hour < 18) timeStr = "Good afternoon";
        else if (hour >= 18 && hour < 23) timeStr = "Good evening";
        else timeStr = "Good night";
        return name.isEmpty() ? timeStr : ("Hello " + name + "  •  " + timeStr);
    }

    public static String countryName(Context ctx, String code) {
        boolean tr = isTr(ctx);
        if ("fav".equals(code)) return tr ? "Favoriler" : "Favorites";
        if ("tr".equals(code)) return tr ? "Türkiye" : "Turkey";
        if ("az".equals(code)) return tr ? "Azerbaycan" : "Azerbaijan";
        if ("de".equals(code)) return tr ? "Almanya" : "Germany";
        if ("gb".equals(code)) return tr ? "İngiltere" : "United Kingdom";
        if ("us".equals(code)) return tr ? "ABD" : "United States";
        if ("fr".equals(code)) return tr ? "Fransa" : "France";
        if ("it".equals(code)) return tr ? "İtalya" : "Italy";
        if ("es".equals(code)) return tr ? "İspanya" : "Spain";
        if ("nl".equals(code)) return tr ? "Hollanda" : "Netherlands";
        if ("jp".equals(code)) return tr ? "Japonya" : "Japan";
        if ("kr".equals(code)) return tr ? "Güney Kore" : "South Korea";
        if ("ru".equals(code)) return tr ? "Rusya" : "Russia";
        if ("br".equals(code)) return tr ? "Brezilya" : "Brazil";
        return tr ? "Uluslararası" : "International";
    }

    public static String categoryLabel(Context ctx, String trCategory) {
        if (trCategory == null || trCategory.isEmpty()) return s(ctx, "gen_cat");
        if (isTr(ctx) || "az".equals(getActiveLang(ctx))) return trCategory;
        String l = getActiveLang(ctx);
        if ("de".equals(l)) {
            if ("Haber".equals(trCategory)) return "Nachrichten";
            if ("Spor".equals(trCategory)) return "Sport";
            if ("Belgesel".equals(trCategory)) return "Doku";
            if ("Çocuk".equals(trCategory)) return "Kinder";
            if ("Müzik".equals(trCategory)) return "Musik";
            if ("Sinema".equals(trCategory)) return "Filme";
            if ("Eğlence".equals(trCategory)) return "Unterhaltung";
            if ("Ekonomi".equals(trCategory)) return "Wirtschaft";
            if ("Kültür".equals(trCategory)) return "Kultur";
            return "Allgemein";
        }
        if ("Haber".equals(trCategory)) return "News";
        if ("Spor".equals(trCategory)) return "Sports";
        if ("Belgesel".equals(trCategory)) return "Documentary";
        if ("Çocuk".equals(trCategory)) return "Kids";
        if ("Müzik".equals(trCategory)) return "Music";
        if ("Sinema".equals(trCategory)) return "Movies";
        if ("Eğlence".equals(trCategory)) return "Entertainment";
        if ("Ekonomi".equals(trCategory)) return "Business";
        if ("Kültür".equals(trCategory)) return "Culture";
        return "General";
    }

    /** Clean localized UI strings (Turkish primary, English/DE/FR/ES/RU/AZ localized). */
    public static String s(Context ctx, String key) {
        String l = getActiveLang(ctx);
        if ("tr".equals(l)) {
            switch (key) {
                case "nav_livetv": return "Live TV";
                case "nav_mirror": return "Yansıtma";
                case "nav_store": return "Mağaza";
                case "nav_remote": return "Kumanda";
                case "nav_apps": return "Uygulamalar";
                case "nav_settings": return "Ayarlar";
                case "sec_favorites": return "FAVORİLER";
                case "sec_youtube": return "YOUTUBE  •  TRENDLER";
                case "sec_platforms": return "YAYIN PLATFORMLARI";
                case "sec_personal": return "KİŞİSEL ALANLARIM";
                case "sec_usb": return "USB  •  MEDYA VE DOSYALAR";
                case "sec_livetv": return "CODEX LIVE TV";
                case "sec_tools": return "HIZLI ARAÇLAR VE KONTROL";
                case "sec_device": return "CİHAZ VE SİSTEM ÖZETİ";
                case "dock_hint": return "OK: Başlat  •  Uzun OK: Düzenle  •  ▼ Aşağı: Kanallar & Araçlar";
                case "livetv_hint": return "OK: 1440p / 1080p İzle  •  Tüm Ülkeler için Live TV";
                case "all_channels": return "Tüm Kanallar";
                case "last_watched": return "Son İzlenen";
                case "loading_channels": return "Kanallar yükleniyor…";
                case "free_ram": return "boş";
                case "app_unit": return "uygulama";
                case "channel_unit": return "kanal";
                case "tab_look": return "Görünüm";
                case "tab_wifi": return "Ağ & Wi-Fi";
                case "tab_av": return "Ses & Görüntü";
                case "tab_bt": return "Bluetooth";
                case "tab_apps": return "Uygulamalar";
                case "tab_sys": return "Sistem";
                case "close": return "✕  Kapat";
                case "on": return "Açık";
                case "off": return "Kapalı";
                case "hidden": return "Gizli";
                default: return key;
            }
        }
        if ("de".equals(l)) {
            switch (key) {
                case "nav_livetv": return "Live TV";
                case "nav_mirror": return "Spiegeln";
                case "nav_store": return "Store";
                case "nav_remote": return "Fernbed.";
                case "nav_apps": return "Apps";
                case "nav_settings": return "Einstellungen";
                case "sec_favorites": return "FAVORITEN";
                case "sec_youtube": return "YOUTUBE  •  TRENDS";
                case "sec_platforms": return "STREAMING-PLATTFORMEN";
                case "sec_personal": return "MEINE BEREICHE";
                case "sec_usb": return "USB  •  MEDIEN & APPS";
                case "sec_livetv": return "CODEX LIVE TV";
                case "sec_tools": return "SCHNELLZUGRIFF & TOOLS";
                case "sec_device": return "GERÄT & SYSTEM";
                case "dock_hint": return "OK: Starten  •  Lang OK: Bearbeiten  •  ▼ Kanäle & Tools";
                case "livetv_hint": return "OK: HD / QHD ansehen  •  Alle Länder im Live TV";
                case "all_channels": return "Alle Sender";
                case "last_watched": return "Zuletzt gesehen";
                case "loading_channels": return "Sender werden geladen…";
                case "free_ram": return "frei";
                case "app_unit": return "Apps";
                case "channel_unit": return "Sender";
                case "tab_look": return "Design";
                case "tab_wifi": return "Netzwerk & WLAN";
                case "tab_av": return "Ton & Bild";
                case "tab_bt": return "Bluetooth";
                case "tab_apps": return "Apps";
                case "tab_sys": return "System";
                case "close": return "✕  Schließen";
                case "on": return "Ein";
                case "off": return "Aus";
                case "hidden": return "Ausgeblendet";
                default: return key;
            }
        }
        if ("fr".equals(l)) {
            switch (key) {
                case "nav_livetv": return "TV Direct";
                case "nav_mirror": return "Recopie";
                case "nav_store": return "Boutique";
                case "nav_remote": return "Télécomm.";
                case "nav_apps": return "Applis";
                case "nav_settings": return "Paramètres";
                case "sec_favorites": return "FAVORIS";
                case "sec_youtube": return "YOUTUBE  •  TENDANCES";
                case "sec_platforms": return "PLATEFORMES STREAMING";
                case "sec_personal": return "MES RACCOURCIS";
                case "sec_usb": return "USB  •  MÉDIAS & APK";
                case "sec_livetv": return "CODEX LIVE TV";
                case "sec_tools": return "OUTILS RAPIDES";
                case "sec_device": return "APPAREIL & SYSTÈME";
                case "dock_hint": return "OK: Ouvrir  •  Appui long: Modifier  •  ▼ Chaînes";
                case "livetv_hint": return "OK: Regarder en HD / QHD";
                case "all_channels": return "Toutes les chaînes";
                case "last_watched": return "Dernière vue";
                case "loading_channels": return "Chargement des chaînes…";
                case "free_ram": return "libre";
                case "app_unit": return "applis";
                case "channel_unit": return "chaînes";
                case "tab_look": return "Apparence";
                case "tab_wifi": return "Réseau & Wi-Fi";
                case "tab_av": return "Audio & Vidéo";
                case "tab_bt": return "Bluetooth";
                case "tab_apps": return "Applications";
                case "tab_sys": return "Système";
                case "close": return "✕  Fermer";
                case "on": return "Activé";
                case "off": return "Désactivé";
                case "hidden": return "Masqué";
                default: return key;
            }
        }
        if ("es".equals(l)) {
            switch (key) {
                case "nav_livetv": return "TV en Vivo";
                case "nav_mirror": return "Duplicar";
                case "nav_store": return "Tienda";
                case "nav_remote": return "Control";
                case "nav_apps": return "Apps";
                case "nav_settings": return "Ajustes";
                case "sec_favorites": return "FAVORITOS";
                case "sec_youtube": return "YOUTUBE  •  TENDENCIAS";
                case "sec_platforms": return "PLATAFORMAS";
                case "sec_personal": return "MIS ESPACIOS";
                case "sec_usb": return "USB  •  MEDIOS Y APK";
                case "sec_livetv": return "CODEX LIVE TV";
                case "sec_tools": return "HERRAMIENTAS RÁPIDAS";
                case "sec_device": return "DISPOSITIVO Y SISTEMA";
                case "dock_hint": return "OK: Abrir  •  Mantener OK: Editar  •  ▼ Canales";
                case "livetv_hint": return "OK: Ver en HD / QHD";
                case "all_channels": return "Todos los canales";
                case "last_watched": return "Último visto";
                case "loading_channels": return "Cargando canales…";
                case "free_ram": return "libre";
                case "app_unit": return "apps";
                case "channel_unit": return "canales";
                case "tab_look": return "Apariencia";
                case "tab_wifi": return "Red y Wi-Fi";
                case "tab_av": return "Audio y Pantalla";
                case "tab_bt": return "Bluetooth";
                case "tab_apps": return "Aplicaciones";
                case "tab_sys": return "Sistema";
                case "close": return "✕  Cerrar";
                case "on": return "Activado";
                case "off": return "Desactivado";
                case "hidden": return "Oculto";
                default: return key;
            }
        }
        if ("ru".equals(l)) {
            switch (key) {
                case "nav_livetv": return "ТВ Онлайн";
                case "nav_mirror": return "Экран";
                case "nav_store": return "Магазин";
                case "nav_remote": return "Пульт";
                case "nav_apps": return "Приложения";
                case "nav_settings": return "Настройки";
                case "sec_favorites": return "ИЗБРАННОЕ";
                case "sec_youtube": return "YOUTUBE  •  ТРЕНДЫ";
                case "sec_platforms": return "СТРИМИНГ-ПЛАТФОРМЫ";
                case "sec_personal": return "МОИ РАЗДЕЛЫ";
                case "sec_usb": return "USB  •  МЕДИА И ФАЙЛЫ";
                case "sec_livetv": return "CODEX LIVE TV";
                case "sec_tools": return "БЫСТРЫЕ ИНСТРУМЕНТЫ";
                case "sec_device": return "УСТРОЙСТВО И СИСТЕМА";
                case "dock_hint": return "OK: Открыть  •  Удержать OK: Изменить  •  ▼ Каналы";
                case "livetv_hint": return "OK: Смотреть HD / QHD";
                case "all_channels": return "Все каналы";
                case "last_watched": return "Последний канал";
                case "loading_channels": return "Загрузка каналов…";
                case "free_ram": return "свободно";
                case "app_unit": return "прил.";
                case "channel_unit": return "каналов";
                case "tab_look": return "Оформление";
                case "tab_wifi": return "Сеть и Wi-Fi";
                case "tab_av": return "Звук и Экран";
                case "tab_bt": return "Bluetooth";
                case "tab_apps": return "Приложения";
                case "tab_sys": return "Система";
                case "close": return "✕  Закрыть";
                case "on": return "Вкл";
                case "off": return "Выкл";
                case "hidden": return "Скрыто";
                default: return key;
            }
        }
        if ("az".equals(l)) {
            switch (key) {
                case "nav_livetv": return "Canlı TV";
                case "nav_mirror": return "Yansıtma";
                case "nav_store": return "Mağaza";
                case "nav_remote": return "Pult";
                case "nav_apps": return "Tətbiqlər";
                case "nav_settings": return "Ayarlar";
                case "sec_favorites": return "SEÇİLMİŞLƏR";
                case "sec_youtube": return "YOUTUBE  •  TRENDLƏR";
                case "sec_platforms": return "YAYIM PLATFORMALARI";
                case "sec_personal": return "ŞƏXSİ BÖLMƏLƏR";
                case "sec_usb": return "USB  •  MEDİA VƏ FAYLLAR";
                case "sec_livetv": return "CODEX LIVE TV";
                case "sec_tools": return "SÜRƏTLİ ALƏTLƏR";
                case "sec_device": return "CİHAZ VƏ SİSTEM";
                case "dock_hint": return "OK: Aç  •  Uzun OK: Düzəlt  •  ▼ Kanallar";
                case "livetv_hint": return "OK: HD / QHD İzlə";
                case "all_channels": return "Bütün Kanallar";
                case "last_watched": return "Son İzlənən";
                case "loading_channels": return "Kanallar yüklənir…";
                case "free_ram": return "boş";
                case "app_unit": return "tətbiq";
                case "channel_unit": return "kanal";
                case "tab_look": return "Görünüş";
                case "tab_wifi": return "Şəbəkə & Wi-Fi";
                case "tab_av": return "Səs & Ekran";
                case "tab_bt": return "Bluetooth";
                case "tab_apps": return "Tətbiqlər";
                case "tab_sys": return "Sistem";
                case "close": return "✕  Bağla";
                case "on": return "Açıq";
                case "off": return "Bağlı";
                case "hidden": return "Gizli";
                default: return key;
            }
        }
        // Default: English
        switch (key) {
            case "nav_livetv": return "Live TV";
            case "nav_mirror": return "Mirror";
            case "nav_store": return "Store";
            case "nav_remote": return "Remote";
            case "nav_apps": return "Apps";
            case "nav_settings": return "Settings";
            case "sec_favorites": return "FAVORITES";
            case "sec_youtube": return "YOUTUBE  •  TRENDING";
            case "sec_platforms": return "STREAMING PLATFORMS";
            case "sec_personal": return "MY CUSTOM SPACES";
            case "sec_usb": return "USB  •  MEDIA & APKS";
            case "sec_livetv": return "CODEX LIVE TV";
            case "sec_tools": return "QUICK TOOLS & CONTROLS";
            case "sec_device": return "DEVICE & SYSTEM SUMMARY";
            case "dock_hint": return "OK: Launch  •  Long OK: Edit  •  ▼ Channels & Tools";
            case "livetv_hint": return "OK: Watch in 1440p / 1080p  •  All Countries in Live TV";
            case "all_channels": return "All Channels";
            case "last_watched": return "Last Watched";
            case "loading_channels": return "Loading channels…";
            case "free_ram": return "free";
            case "app_unit": return "apps";
            case "channel_unit": return "channels";
            case "tab_look": return "Appearance";
            case "tab_wifi": return "Network & Wi-Fi";
            case "tab_av": return "Audio & Display";
            case "tab_bt": return "Bluetooth";
            case "tab_apps": return "Apps";
            case "tab_sys": return "System";
            case "close": return "✕  Close";
            case "on": return "On";
            case "off": return "Off";
            case "hidden": return "Hidden";
            default: return key;
        }
    }
}
