package com.custom.miboxlauncher;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.UiModeManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 100% self-contained CODEX OS Control Center — zero stock Android Settings jumps!
 * Tabs:
 *   0: Görünüm (Theme, QR, Seconds, Particles, Card Density, System Animation Speed)
 *   1: Ağ & Wi-Fi (Live Wi-Fi status, On/Off, Real Wi-Fi Scanner & Connect/Switch)
 *   2: Ses & Görüntü (Media Volume slider, Mute, System Sound, Resolution/Hz/HDR, Sleep Timeout)
 *   3: Bluetooth (On/Off, Live Discovery Scan, Direct In-App Pair & Unpair)
 *   4: Uygulamalar (Installed App Manager: Launch, Stop, Uninstall, Version/Size)
 *   5: Sistem (Live RAM/Storage Gauges, Uptime, RAM Optimizer, Cache Cleaner, CODEX Info)
 */
public class CodexSettingsOverlay extends FrameLayout {

    public interface HostCallbacks {
        ThemePreset getCurrentTheme();
        void onCycleTheme();
        void onCycleLanguage();
        boolean isShowMiniQr();
        void onToggleMiniQr();
        boolean isShowSeconds();
        void onToggleSeconds();
        boolean isShowParticles();
        void onToggleParticles();
        boolean isCompactCards();
        void onToggleCompactCards();
        boolean isShowLiveTvRail();
        void onToggleLiveTvRail();
        boolean isShowYoutubeRail();
        void onToggleYoutubeRail();
        boolean isShowPlatformsRail();
        void onTogglePlatformsRail();
        boolean isShowPersonalRail();
        void onTogglePersonalRail();
        boolean isShowUsbRail();
        void onToggleUsbRail();
        boolean isShowToolsRail();
        void onToggleToolsRail();
        boolean isShowDeviceRail();
        void onToggleDeviceRail();
        boolean isShowBootSplash();
        void onToggleBootSplash();
        void onPreviewBootSplash();
        void onDeviceNameChanged(String newName);
        void onProfileOrLayoutChanged();
        void onWallpaperChanged();
        void onOpenRemoteQr();
        List<AppEntry> getAllApps();
        void onLaunchApp(AppEntry app);
        void onOpenMirrorHub();
        void onOpenRemoteQrModal();
        void onCloseSettings();
        void onOptimizeRam();
    }

    private static final String[] TAB_KEYS = new String[] {
        "tab_look", "tab_wifi", "tab_av", "tab_bt", "tab_apps", "tab_sys"
    };

    private static final String[] TAB_NAMES = new String[] {
        "Görünüm",
        "Ağ & Wi-Fi",
        "Ses & Görüntü",
        "Bluetooth",
        "Uygulamalar",
        "Sistem"
    };

    public static String getDeviceDisplayName(Context ctx) {
        try {
            String n = Settings.Global.getString(ctx.getContentResolver(), Settings.Global.DEVICE_NAME);
            if (n != null && !n.trim().isEmpty()) return n.trim();
        } catch (Throwable ignored) {}
        try {
            BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
            if (bt != null && bt.getName() != null && !bt.getName().trim().isEmpty()) return bt.getName().trim();
        } catch (Throwable ignored) {}
        return "CODEX TV";
    }

    public static String getDeviceTypeLabel(Context ctx) {
        boolean tr = CodexI18n.isTr(ctx);
        try {
            UiModeManager um = (UiModeManager) ctx.getSystemService(Context.UI_MODE_SERVICE);
            boolean isTv = (um != null && um.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION)
                || ctx.getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK);
            if (isTv) {
                String model = Build.MODEL != null ? Build.MODEL.toUpperCase(Locale.US) : "";
                if (model.contains("BOX") || model.contains("SHIELD") || model.contains("STICK") || model.contains("CHROMECAST")) {
                    return tr ? "Android TV Medya Kutusu" : "Android TV Media Box";
                }
                return tr ? "Android TV / Akıllı TV" : "Android TV / Smart TV";
            }
        } catch (Throwable ignored) {}
        int screenLayout = ctx.getResources().getConfiguration().screenLayout & Configuration.SCREENLAYOUT_SIZE_MASK;
        if (screenLayout >= Configuration.SCREENLAYOUT_SIZE_LARGE) {
            return tr ? "Tablet" : "Tablet";
        }
        return tr ? "Android Cihaz" : "Android Device";
    }

    private final Activity activity;
    private final HostCallbacks host;
    private final float density;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private int activeTab = 0;
    private CodexLogoView brandLogo;
    private TextView osBadge;
    private TextView subHeader;
    private TextView closeBtn;
    private LinearLayout sidebar;
    private final List<TextView> tabButtons = new ArrayList<>();
    private LinearLayout contentContainer;
    private ScrollView contentScroll;

    // In-app Wi-Fi password / Device Rename modal
    private FrameLayout wifiPassOverlay;
    private TextView wifiPassTitle;
    private TextView wifiPassTip;
    private EditText wifiPassInput;
    private TextView wifiPassSubmitBtn;
    private String pendingWifiSsid = null;
    private int modalMode = 0; // 0=Wi-Fi Password, 1=Device Rename, 2=User Profile Greeting Name

    // Bluetooth & Wi-Fi live discovery state
    private final Map<String, BluetoothDevice> discoveredBt = new LinkedHashMap<>();
    private boolean btScanning = false;
    private boolean receiversRegistered = false;
    private boolean wifiAutoScanTriggered = false;
    private int lastRenderedTab = -1;

    private final BroadcastReceiver scanReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String act = intent.getAction();
            if (BluetoothDevice.ACTION_FOUND.equals(act)) {
                BluetoothDevice dev = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (dev != null && dev.getAddress() != null) {
                    discoveredBt.put(dev.getAddress(), dev);
                    if (getVisibility() == VISIBLE && activeTab == 3) {
                        renderCurrentTab(false);
                    }
                }
            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(act)) {
                btScanning = false;
                if (getVisibility() == VISIBLE && activeTab == 3) {
                    renderCurrentTab(false);
                }
            } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(act)
                || BluetoothAdapter.ACTION_STATE_CHANGED.equals(act)) {
                if (getVisibility() == VISIBLE && activeTab == 3) {
                    renderCurrentTab(false);
                }
            } else if (WifiManager.SCAN_RESULTS_AVAILABLE_ACTION.equals(act)) {
                if (getVisibility() == VISIBLE && activeTab == 1) {
                    renderCurrentTab(false);
                }
            }
        }
    };

    public CodexSettingsOverlay(Activity activity, HostCallbacks host) {
        super(activity);
        this.activity = activity;
        this.host = host;
        this.density = activity.getResources().getDisplayMetrics().density;

        setVisibility(GONE);
        setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        setClickable(true);
        buildLayout();
    }

    public void onOpen(int initialTab) {
        activeTab = Math.max(0, Math.min(TAB_NAMES.length - 1, initialTab));
        wifiAutoScanTriggered = false;
        lastRenderedTab = -1;
        registerReceivers();
        applyThemeChrome();
        renderCurrentTab(false);
    }

    public void onClose() {
        stopBtDiscovery();
        unregisterReceivers();
        if (wifiPassOverlay != null) wifiPassOverlay.setVisibility(GONE);
    }

    public boolean handleBackInside() {
        if (wifiPassOverlay != null && wifiPassOverlay.getVisibility() == VISIBLE) {
            wifiPassOverlay.setVisibility(GONE);
            if (!tabButtons.isEmpty()) tabButtons.get(activeTab).requestFocus();
            return true;
        }
        return false;
    }

    public View getInitialFocusView() {
        if (activeTab >= 0 && activeTab < tabButtons.size()) {
            return tabButtons.get(activeTab);
        }
        return closeBtn;
    }

    public void refreshActiveTab() {
        if (getVisibility() == VISIBLE) {
            applyThemeChrome();
            renderCurrentTab(false);
        }
    }

    private void registerReceivers() {
        if (receiversRegistered) return;
        try {
            IntentFilter f = new IntentFilter();
            f.addAction(BluetoothDevice.ACTION_FOUND);
            f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
            f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
            f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            f.addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
            activity.registerReceiver(scanReceiver, f);
            receiversRegistered = true;
        } catch (Throwable ignored) {}
    }

    private void unregisterReceivers() {
        if (!receiversRegistered) return;
        try { activity.unregisterReceiver(scanReceiver); } catch (Throwable ignored) {}
        receiversRegistered = false;
    }

    private void buildLayout() {
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(34), dp(22), dp(34), dp(18));
        addView(wrap, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // Top Header
        LinearLayout hdr = new LinearLayout(activity);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
        );
        hLp.bottomMargin = dp(16);
        wrap.addView(hdr, hLp);

        brandLogo = new CodexLogoView(activity);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(dp(26), dp(26));
        lLp.rightMargin = dp(10);
        hdr.addView(brandLogo, lLp);

        LinearLayout titleCol = new LinearLayout(activity);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        hdr.addView(titleCol, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout tLine = new LinearLayout(activity);
        tLine.setOrientation(LinearLayout.HORIZONTAL);
        tLine.setGravity(Gravity.CENTER_VERTICAL);
        titleCol.addView(tLine);

        TextView title = new TextView(activity);
        title.setText("CODEX");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(0.20f);
        title.setTextColor(0xFFF3F1EC);
        tLine.addView(title);

        osBadge = new TextView(activity);
        osBadge.setText("AYARLAR");
        osBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        osBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        osBadge.setLetterSpacing(0.14f);
        osBadge.setPadding(dp(7), dp(2.5f), dp(7), dp(2.5f));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT
        );
        bLp.leftMargin = dp(8);
        tLine.addView(osBadge, bLp);

        subHeader = new TextView(activity);
        subHeader.setText("CODEX TV v5.0  •  Tam Kontrol Merkezi");
        subHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        subHeader.setTextColor(0xFF8E929B);
        titleCol.addView(subHeader);

        closeBtn = createActionBtn("✕  Kapat", v -> host.onCloseSettings());
        hdr.addView(closeBtn);

        // Two-Column Body: Left Sidebar Navigation + Right Dynamic Detail Pane
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.HORIZONTAL);
        wrap.addView(body, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        sidebar = new LinearLayout(activity);
        sidebar.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(dp(196), LayoutParams.MATCH_PARENT);
        sbLp.rightMargin = dp(20);
        body.addView(sidebar, sbLp);

        tabButtons.clear();
        for (int i = 0; i < TAB_NAMES.length; i++) {
            final int tabIdx = i;
            TextView tb = new TextView(activity);
            tb.setText(TAB_NAMES[i]);
            tb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            tb.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tb.setPadding(dp(15), dp(12), dp(14), dp(12));
            tb.setFocusable(true);
            tb.setClickable(true);
            tb.setOnFocusChangeListener((v, f) -> {
                styleTabBtn(tb, f, tabIdx == activeTab);
                if (f && activeTab != tabIdx) {
                    activeTab = tabIdx;
                    refreshTabStyles();
                    renderCurrentTab(false);
                }
            });
            tb.setOnHoverListener((v, e) -> {
                if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) { v.requestFocus(); return true; }
                return false;
            });
            tb.setOnClickListener(v -> {
                activeTab = tabIdx;
                refreshTabStyles();
                renderCurrentTab(true);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = dp(7);
            sidebar.addView(tb, lp);
            tabButtons.add(tb);
        }

        contentScroll = new ScrollView(activity);
        contentScroll.setVerticalScrollBarEnabled(false);
        contentContainer = new LinearLayout(activity);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        contentContainer.setPadding(dp(2), 0, dp(4), dp(24));
        contentScroll.addView(contentContainer, new FrameLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
        ));
        body.addView(contentScroll, new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));

        buildWifiPasswordModal();
    }

    private void buildWifiPasswordModal() {
        wifiPassOverlay = new FrameLayout(activity);
        wifiPassOverlay.setBackgroundColor(0xDD060709);
        wifiPassOverlay.setVisibility(GONE);
        wifiPassOverlay.setClickable(true);
        addView(wifiPassOverlay, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(26), dp(22), dp(26), dp(20));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF16181C);
        bg.setStroke(dp(1.2f), 0xFF323640);
        bg.setCornerRadius(dp(14));
        box.setBackground(bg);

        wifiPassTitle = new TextView(activity);
        wifiPassTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        wifiPassTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        wifiPassTitle.setTextColor(0xFFF3F1EC);
        box.addView(wifiPassTitle);

        wifiPassTip = new TextView(activity);
        wifiPassTip.setText("Şifreyi kumanda veya telefon klavyesiyle girip Bağlan'a basın.");
        wifiPassTip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        wifiPassTip.setTextColor(0xFF8E929B);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(4);
        tLp.bottomMargin = dp(12);
        box.addView(wifiPassTip, tLp);

        wifiPassInput = new EditText(activity);
        wifiPassInput.setHint("Wi-Fi şifresi");
        wifiPassInput.setHintTextColor(0xFF6B707B);
        wifiPassInput.setTextColor(0xFFF3F1EC);
        wifiPassInput.setSingleLine(true);
        wifiPassInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        wifiPassInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable inBg = new GradientDrawable();
        inBg.setColor(0xFF0E0F11);
        inBg.setStroke(dp(1), 0xFF383D47);
        inBg.setCornerRadius(dp(8));
        wifiPassInput.setBackground(inBg);
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        inLp.bottomMargin = dp(14);
        box.addView(wifiPassInput, inLp);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        wifiPassSubmitBtn = createActionBtn("Bağlan", v -> {
            String val = wifiPassInput.getText().toString().trim();
            wifiPassOverlay.setVisibility(GONE);
            if (modalMode == 1) {
                applyDeviceRename(val);
            } else if (modalMode == 2) {
                HomeLayoutStore.setUserName(activity, val);
                host.onProfileOrLayoutChanged();
                renderCurrentTab(false);
                Toast.makeText(activity, val.isEmpty() ? "Kişisel isim temizlendi" : ("Merhaba " + val), Toast.LENGTH_SHORT).show();
            } else {
                connectToWifiSsid(pendingWifiSsid, val);
            }
        });
        TextView cancelBtn = createActionBtn("İptal", v -> {
            wifiPassOverlay.setVisibility(GONE);
            if (!tabButtons.isEmpty()) tabButtons.get(activeTab).requestFocus();
        });
        row.addView(wifiPassSubmitBtn, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        cLp.leftMargin = dp(8);
        row.addView(cancelBtn, cLp);
        box.addView(row);

        LayoutParams bLp = new LayoutParams(dp(420), LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        wifiPassOverlay.addView(box, bLp);
    }

    private void applyThemeChrome() {
        ThemePreset t = host.getCurrentTheme();
        setBackgroundColor(t.bgBase);
        brandLogo.setColors(t.primaryAccent, t.textPrimary);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(t.primaryAccent);
        badgeBg.setCornerRadius(dp(4));
        osBadge.setBackground(badgeBg);
        osBadge.setTextColor(ColorExtractor.contrastTextColor(t.primaryAccent));

        String ip = CodexRemoteService.getLocalIpv4Address();
        String devName = getDeviceDisplayName(activity);
        subHeader.setText(devName + "  •  CODEX OS v7.0  •  " + Build.MODEL
            + "  •  " + (ip != null ? ("http://" + ip + ":" + CodexRemoteService.PORT) : "Çevrimdışı"));
        closeBtn.setText(CodexI18n.s(activity, "close"));
        for (int i = 0; i < tabButtons.size() && i < TAB_KEYS.length; i++) {
            tabButtons.get(i).setText(CodexI18n.s(activity, TAB_KEYS[i]));
        }
        refreshTabStyles();
    }

    private void refreshTabStyles() {
        for (int i = 0; i < tabButtons.size(); i++) {
            TextView tb = tabButtons.get(i);
            styleTabBtn(tb, tb.hasFocus(), i == activeTab);
        }
    }

    private void styleTabBtn(TextView tv, boolean focused, boolean selected) {
        ThemePreset t = host.getCurrentTheme();
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(9));
        if (focused) {
            bg.setColor(t.focusStroke);
            tv.setTextColor(0xFF0E0F11);
        } else if (selected) {
            bg.setColor(t.cardSurfaceFocused);
            bg.setStroke(dp(1.2f), t.primaryAccent);
            tv.setTextColor(t.textPrimary);
        } else {
            bg.setColor(t.cardSurface);
            bg.setStroke(dp(1), t.borderHairline);
            tv.setTextColor(t.textSecondary);
        }
        tv.setBackground(bg);
    }

    private void renderCurrentTab(boolean focusFirstContent) {
        boolean sameTab = (lastRenderedTab == activeTab);
        int savedFocusIdx = -1;
        int savedScrollY = sameTab ? contentScroll.getScrollY() : 0;
        if (sameTab && !focusFirstContent) {
            View curFocus = contentContainer.findFocus();
            if (curFocus != null) {
                List<View> oldFocusables = new ArrayList<>();
                collectFocusables(contentContainer, oldFocusables);
                savedFocusIdx = oldFocusables.indexOf(curFocus);
            }
        }
        lastRenderedTab = activeTab;

        contentContainer.removeAllViews();
        if (!sameTab) contentScroll.scrollTo(0, 0);
        View first = null;
        switch (activeTab) {
            case 0: first = renderAppearanceTab(); break;
            case 1: first = renderWifiTab(); break;
            case 2: first = renderAudioDisplayTab(); break;
            case 3: first = renderBluetoothTab(); break;
            case 4: first = renderAppsTab(); break;
            default: first = renderSystemTab(); break;
        }
        if (focusFirstContent && first != null) {
            final View f = first;
            contentContainer.post(f::requestFocus);
        } else if (savedFocusIdx >= 0) {
            final int targetIdx = savedFocusIdx;
            final int targetScroll = savedScrollY;
            contentContainer.post(() -> {
                List<View> newFocusables = new ArrayList<>();
                collectFocusables(contentContainer, newFocusables);
                if (!newFocusables.isEmpty()) {
                    int clamped = Math.min(targetIdx, newFocusables.size() - 1);
                    newFocusables.get(clamped).requestFocus();
                }
                contentScroll.scrollTo(0, targetScroll);
            });
        }
    }

    private void collectFocusables(View v, List<View> out) {
        if (v == null || v.getVisibility() != VISIBLE) return;
        if (v.isFocusable() && v != contentContainer && v != contentScroll) {
            out.add(v);
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectFocusables(vg.getChildAt(i), out);
            }
        }
    }

    private void ensureLocationModeForScan() {
        try {
            int mode = Settings.Secure.getInt(activity.getContentResolver(), Settings.Secure.LOCATION_MODE, 0);
            if (mode == 0) {
                Settings.Secure.putInt(activity.getContentResolver(), Settings.Secure.LOCATION_MODE, Settings.Secure.LOCATION_MODE_SENSORS_ONLY);
            }
        } catch (Throwable ignored) {}
    }

    // ==================== TAB 0: GÖRÜNÜM & ANİMASYON ====================

    private View renderAppearanceTab() {
        ThemePreset t = host.getCurrentTheme();
        String onLbl = CodexI18n.s(activity, "on");
        String offLbl = CodexI18n.s(activity, "off");
        String hidLbl = CodexI18n.s(activity, "hidden");

        contentContainer.addView(sectionHeader("ARAYÜZ, TEMA VE DİL"));

        View first = addRow("Tema Paleti", t.displayName + "  ▸", v -> {
            host.onCycleTheme();
            applyThemeChrome();
            renderCurrentTab(true);
        });
        addRow("Dil & Canlı TV Bölgesi", CodexI18n.getLangDisplayLabel(activity) + "  ▸", v -> {
            host.onCycleLanguage();
            applyThemeChrome();
            renderCurrentTab(false);
        });
        addRow("Arka Plan Uçuşan Partiküller", host.isShowParticles() ? onLbl : offLbl, v -> {
            host.onToggleParticles();
            renderCurrentTab(false);
        });
        addRow("Favori Kart Boyutu", host.isCompactCards() ? "Kompakt" : "Standart", v -> {
            host.onToggleCompactCards();
            renderCurrentTab(false);
        });

        contentContainer.addView(sectionHeader("ANA EKRAN BÖLÜMLERİ VE ÖZELLEŞTİRME"));
        addRow("Ana Ekran: YouTube Trendler Şeridi", host.isShowYoutubeRail() ? onLbl : hidLbl, v -> {
            host.onToggleYoutubeRail();
            renderCurrentTab(false);
        });
        addRow("Ana Ekran: Yayın Platformları (Apple/Netflix/HBO…)", host.isShowPlatformsRail() ? onLbl : hidLbl, v -> {
            host.onTogglePlatformsRail();
            renderCurrentTab(false);
        });
        addRow("Ana Ekran: CODEX LIVE TV Şeridi", host.isShowLiveTvRail() ? onLbl : hidLbl, v -> {
            host.onToggleLiveTvRail();
            renderCurrentTab(false);
        });
        addRow("Ana Ekran: Kişisel Alanlar (Özel Kutular)", host.isShowPersonalRail() ? onLbl : hidLbl, v -> {
            host.onTogglePersonalRail();
            renderCurrentTab(false);
        });
        addRow("Ana Ekran: USB Medya & APK Şeridi", host.isShowUsbRail() ? onLbl : hidLbl, v -> {
            host.onToggleUsbRail();
            renderCurrentTab(false);
        });
        addRow("Ana Ekran: Hızlı Araçlar Şeridi", host.isShowToolsRail() ? onLbl : hidLbl, v -> {
            host.onToggleToolsRail();
            renderCurrentTab(false);
        });
        addRow("Ana Ekran: Cihaz & Sistem Özeti", host.isShowDeviceRail() ? onLbl : hidLbl, v -> {
            host.onToggleDeviceRail();
            renderCurrentTab(false);
        });
        addRow("Ana Ekran: Karekod Kartı", host.isShowMiniQr() ? onLbl : hidLbl, v -> {
            host.onToggleMiniQr();
            renderCurrentTab(false);
        });
        addRow("Saat Saniye Göstergesi", host.isShowSeconds() ? onLbl : hidLbl, v -> {
            host.onToggleSeconds();
            renderCurrentTab(false);
        });
        addRow("Açılış Ekranı (Boot Splash)", host.isShowBootSplash() ? onLbl : offLbl, v -> {
            host.onToggleBootSplash();
            renderCurrentTab(false);
        });
        addRow("Açılış Ekranını Önizle", "Başlat  ▸", v -> host.onPreviewBootSplash());

        // Kişisel Karşılama & Duvar Kağıdı Albümü
        contentContainer.addView(sectionHeader("KİŞİSEL KARŞILAMA VE ÖZEL ARKA PLAN ALBÜMÜ"));
        String userName = HomeLayoutStore.getUserName(activity);
        addRow("Karşılama İsmi (Merhaba İsim)", userName.isEmpty() ? "Ayarlanmadı (Düzenle  ▸)" : ("Merhaba " + userName + "  ▸"), v -> {
            modalMode = 2;
            wifiPassTitle.setText("Kişisel Karşılama İsmi");
            wifiPassTip.setText("Ana ekranda 'Merhaba [İsminiz]' şeklinde görünür (veya QR Telefondan da yazabilirsiniz).");
            wifiPassInput.setHint("Örn: Ahmet (Temizlemek için boş bırakın)");
            wifiPassSubmitBtn.setText("Kaydet");
            wifiPassInput.setText(HomeLayoutStore.getUserName(activity));
            wifiPassOverlay.setVisibility(VISIBLE);
            wifiPassInput.post(() -> {
                wifiPassInput.requestFocus();
                wifiPassInput.setSelection(wifiPassInput.getText().length());
            });
        });

        addRow("Arka Plan Modu", WallpaperAlbumStore.getModeDisplay(activity, true) + "  ▸", v -> {
            WallpaperAlbumStore.cycleMode(activity);
            host.onWallpaperChanged();
            renderCurrentTab(false);
        });
        addRow("Telefondan QR ile Fotoğraf Yükle", "QR Kodunu Aç  ▸", v -> host.onOpenRemoteQr());

        List<File> albumPhotos = WallpaperAlbumStore.listPhotos(activity);
        if (!albumPhotos.isEmpty()) {
            addRow("Albüm Slayt Süresi", WallpaperAlbumStore.getIntervalSec(activity) + " saniye  ▸", v -> {
                WallpaperAlbumStore.cycleIntervalSec(activity);
                host.onWallpaperChanged();
                renderCurrentTab(false);
            });
            addRow("Arka Plan Koyu Okunabilirlik Örtüsü", "%" + WallpaperAlbumStore.getDimPct(activity) + "  ▸", v -> {
                WallpaperAlbumStore.cycleDimPct(activity);
                host.onWallpaperChanged();
                renderCurrentTab(false);
            });
            String activeWp = WallpaperAlbumStore.getActiveFileName(activity);
            for (int pi = 0; pi < albumPhotos.size(); pi++) {
                File pf = albumPhotos.get(pi);
                boolean isSel = pf.getName().equals(activeWp) && WallpaperAlbumStore.getMode(activity) != WallpaperAlbumStore.MODE_THEME;
                addTwoActionRow(
                        (pi + 1) + ". Albüm Fotoğrafı" + (isSel ? "  (Aktif)" : ""),
                        "Seç", v -> {
                            WallpaperAlbumStore.setActiveFileName(activity, pf.getName());
                            WallpaperAlbumStore.setMode(activity, WallpaperAlbumStore.MODE_SINGLE);
                            host.onWallpaperChanged();
                            renderCurrentTab(false);
                        },
                        "Sil", v -> {
                            WallpaperAlbumStore.deletePhoto(activity, pf.getName());
                            host.onWallpaperChanged();
                            renderCurrentTab(false);
                        });
            }
        }

        // Ana Ekran Şerit Sıralaması (Yukarı / Aşağı)
        contentContainer.addView(sectionHeader("ANA EKRAN ŞERİT SIRALAMASI (YUKARI / AŞAĞI)"));
        List<String> railOrder = HomeLayoutStore.getRailOrder(activity);
        for (int ri = 0; ri < railOrder.size(); ri++) {
            final int idx = ri;
            final String rId = railOrder.get(ri);
            String title = (ri + 1) + ".  " + HomeLayoutStore.getRailDisplayTitle(rId, CodexI18n.isTr(activity));
            addTwoActionRow(title,
                    "▲ Yukarı", ri > 0 ? (v -> {
                        HomeLayoutStore.moveRail(activity, idx, -1);
                        host.onProfileOrLayoutChanged();
                        renderCurrentTab(false);
                    }) : null,
                    "▼ Aşağı", ri < railOrder.size() - 1 ? (v -> {
                        HomeLayoutStore.moveRail(activity, idx, 1);
                        host.onProfileOrLayoutChanged();
                        renderCurrentTab(false);
                    }) : null);
        }
        addRow("Şerit Sıralamasını Varsayılana Döndür", "Sıfırla  ↺", v -> {
            HomeLayoutStore.resetRailOrder(activity);
            host.onProfileOrLayoutChanged();
            renderCurrentTab(false);
            Toast.makeText(activity, "Ana ekran sırası varsayılana döndürüldü", Toast.LENGTH_SHORT).show();
        });

        contentContainer.addView(sectionHeader("SİSTEM HIZI (GERÇEK ANİMASYON ÖLÇEĞİ)"));
        float curScale = getAnimationScale();
        addRow("Menü Animasyon Hızı", formatAnimScale(curScale) + "  ▸", v -> {
            cycleAnimationScale();
            renderCurrentTab(false);
        });

        return first;
    }

    private float getAnimationScale() {
        try {
            return Settings.Global.getFloat(activity.getContentResolver(), Settings.Global.WINDOW_ANIMATION_SCALE, 0.5f);
        } catch (Throwable ignored) {
            return 0.5f;
        }
    }

    private String formatAnimScale(float s) {
        if (s <= 0.05f) return "Kapalı (Anlık)";
        if (s <= 0.35f) return "Çok Hızlı (0.25x)";
        if (s <= 0.7f) return "Hızlı (0.5x)";
        return "Normal (1.0x)";
    }

    private void cycleAnimationScale() {
        float cur = getAnimationScale();
        float next;
        if (cur <= 0.05f) next = 0.25f;
        else if (cur <= 0.35f) next = 0.5f;
        else if (cur <= 0.7f) next = 1.0f;
        else next = 0.0f;
        try {
            Settings.Global.putFloat(activity.getContentResolver(), Settings.Global.WINDOW_ANIMATION_SCALE, next);
            Settings.Global.putFloat(activity.getContentResolver(), Settings.Global.TRANSITION_ANIMATION_SCALE, next);
            Settings.Global.putFloat(activity.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, next == 0f ? 0.25f : next);
            Toast.makeText(activity, "Animasyon hızı: " + formatAnimScale(next), Toast.LENGTH_SHORT).show();
        } catch (Throwable e) {
            Toast.makeText(activity, "Sistem hızı ayarlanamadı", Toast.LENGTH_SHORT).show();
        }
    }

    // ==================== TAB 1: AĞ & WI-FI (100% DAHİLİ!) ====================

    private View renderWifiTab() {
        ensureLocationModeForScan();
        WifiManager wm = (WifiManager) activity.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        boolean wifiOn = wm != null && wm.isWifiEnabled();
        List<WifiConfiguration> savedConfigs = null;
        if (wifiOn) {
            try { savedConfigs = wm.getConfiguredNetworks(); } catch (Throwable ignored) {}
        }

        // Live Connection Info Card
        LinearLayout infoCard = makeInfoCard();
        String ssid = "Bağlı değil";
        String detail = "Wi-Fi kapalı";
        if (wifiOn) {
            try {
                WifiInfo wi = wm.getConnectionInfo();
                if (wi != null && wi.getNetworkId() != -1) {
                    String raw = wi.getSSID();
                    String clean = raw != null ? raw.replace("\"", "").trim() : "";
                    if (clean.isEmpty() || clean.toLowerCase(Locale.ROOT).contains("unknown ssid")) {
                        clean = findSavedSsidByNetId(savedConfigs, wi.getNetworkId());
                    }
                    ssid = (clean != null && !clean.isEmpty()) ? clean : "Wi-Fi Bağlı";
                    int level = WifiManager.calculateSignalLevel(wi.getRssi(), 100);
                    String ip = CodexRemoteService.getLocalIpv4Address();
                    detail = "IP: " + (ip != null ? ip : "—")
                        + "  •  Hız: " + wi.getLinkSpeed() + " Mbps"
                        + "  •  Sinyal: %" + level;
                } else {
                    detail = "Ağa bağlı değil";
                }
            } catch (Throwable ignored) {}
        }
        addInfoCardTitle(infoCard, "BAĞLI AĞ:  " + ssid, detail);
        contentContainer.addView(infoCard);

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
        );
        brLp.bottomMargin = dp(14);

        TextView toggleWifi = createActionBtn(wifiOn ? "Wi-Fi Kapat" : "Wi-Fi Aç", v -> {
            if (wm != null) {
                try {
                    wm.setWifiEnabled(!wifiOn);
                    Toast.makeText(activity, wifiOn ? "Wi-Fi kapatılıyor…" : "Wi-Fi açılıyor…", Toast.LENGTH_SHORT).show();
                    handler.postDelayed(() -> renderCurrentTab(false), 1200);
                } catch (Throwable ignored) {}
            }
        });
        TextView scanWifi = createActionBtn("Ağları Tara", v -> {
            if (wm != null && wm.isWifiEnabled()) {
                try {
                    ensureLocationModeForScan();
                    wm.startScan();
                    Toast.makeText(activity, "Wi-Fi ağları taranıyor…", Toast.LENGTH_SHORT).show();
                    handler.postDelayed(() -> {
                        if (getVisibility() == VISIBLE && activeTab == 1) renderCurrentTab(false);
                    }, 1800);
                } catch (Throwable ignored) {}
            }
        });

        btnRow.addView(toggleWifi, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        sLp.leftMargin = dp(8);
        btnRow.addView(scanWifi, sLp);
        contentContainer.addView(btnRow, brLp);

        if (wifiOn) {
            contentContainer.addView(sectionHeader("ÇEVREDEKİ VE KAYITLI WI-FI AĞLARI"));
            try {
                List<ScanResult> results = wm.getScanResults();
                Map<String, ScanResult> unique = new LinkedHashMap<>();
                if (results != null) {
                    Collections.sort(results, (a, b) -> Integer.compare(b.level, a.level));
                    for (ScanResult sr : results) {
                        if (sr.SSID != null && !sr.SSID.trim().isEmpty() && !unique.containsKey(sr.SSID)) {
                            unique.put(sr.SSID, sr);
                        }
                    }
                }
                if (unique.isEmpty() && !wifiAutoScanTriggered) {
                    wifiAutoScanTriggered = true;
                    try {
                        wm.startScan();
                        handler.postDelayed(() -> {
                            if (getVisibility() == VISIBLE && activeTab == 1) renderCurrentTab(false);
                        }, 1800);
                    } catch (Throwable ignored) {}
                }
                int shown = 0;
                for (ScanResult sr : unique.values()) {
                    if (shown++ >= 10) break;
                    int pct = WifiManager.calculateSignalLevel(sr.level, 100);
                    boolean isConnected = sr.SSID.equals(ssid);
                    WifiConfiguration matchedSaved = findSavedConfig(savedConfigs, sr.SSID);
                    String rightBadge = isConnected ? "● BAĞLI"
                        : (matchedSaved != null ? ("Kayıtlı  •  %" + pct) : ("%" + pct));
                    addRow(sr.SSID, rightBadge, v -> {
                        if (isConnected) {
                            Toast.makeText(activity, sr.SSID + " zaten bağlı", Toast.LENGTH_SHORT).show();
                        } else if (matchedSaved != null) {
                            wm.enableNetwork(matchedSaved.networkId, true);
                            wm.reconnect();
                            Toast.makeText(activity, sr.SSID + " ağına bağlanılıyor…", Toast.LENGTH_SHORT).show();
                            handler.postDelayed(() -> renderCurrentTab(false), 2000);
                        } else {
                            boolean open = sr.capabilities == null || (!sr.capabilities.contains("WPA") && !sr.capabilities.contains("WEP"));
                            if (open) {
                                connectToWifiSsid(sr.SSID, "");
                            } else {
                                pendingWifiSsid = sr.SSID;
                                modalMode = 0;
                                wifiPassTitle.setText("Wi-Fi Bağlan: " + sr.SSID);
                                wifiPassTip.setText("Şifreyi kumanda veya telefon klavyesiyle girip Bağlan'a basın.");
                                wifiPassInput.setHint("Wi-Fi şifresi");
                                wifiPassSubmitBtn.setText("Bağlan");
                                wifiPassInput.setText("");
                                wifiPassOverlay.setVisibility(VISIBLE);
                                wifiPassInput.post(wifiPassInput::requestFocus);
                            }
                        }
                    });
                }
                // Also display saved networks not currently seen in scan results
                if (savedConfigs != null) {
                    for (WifiConfiguration wc : savedConfigs) {
                        if (wc.SSID == null) continue;
                        String cleanName = wc.SSID.replace("\"", "").trim();
                        if (cleanName.isEmpty() || unique.containsKey(cleanName)) continue;
                        final WifiConfiguration targetCfg = wc;
                        boolean isConnected = cleanName.equals(ssid);
                        shown++;
                        addRow(cleanName, isConnected ? "● BAĞLI" : "Kayıtlı Ağ", v -> {
                            if (isConnected) {
                                Toast.makeText(activity, cleanName + " zaten bağlı", Toast.LENGTH_SHORT).show();
                            } else {
                                wm.enableNetwork(targetCfg.networkId, true);
                                wm.reconnect();
                                Toast.makeText(activity, cleanName + " ağına bağlanılıyor…", Toast.LENGTH_SHORT).show();
                                handler.postDelayed(() -> renderCurrentTab(false), 2000);
                            }
                        });
                    }
                }
                if (shown == 0) {
                    addHintRow("Çevredeki ağlar taranıyor… Yenilemek için 'Ağları Tara'ya basın.");
                }
            } catch (Throwable e) {
                addHintRow("Wi-Fi taraması için konum izni gerekli.");
            }
        }
        return toggleWifi;
    }

    private String findSavedSsidByNetId(List<WifiConfiguration> saved, int netId) {
        if (saved == null || netId < 0) return null;
        for (WifiConfiguration wc : saved) {
            if (wc.networkId == netId && wc.SSID != null) {
                return wc.SSID.replace("\"", "").trim();
            }
        }
        return null;
    }

    private WifiConfiguration findSavedConfig(List<WifiConfiguration> saved, String ssid) {
        if (saved == null || ssid == null) return null;
        String quoted = "\"" + ssid + "\"";
        for (WifiConfiguration wc : saved) {
            if (quoted.equals(wc.SSID) || ssid.equals(wc.SSID)) return wc;
        }
        return null;
    }

    private void connectToWifiSsid(String ssid, String password) {
        if (ssid == null) return;
        WifiManager wm = (WifiManager) activity.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm == null) return;
        try {
            WifiConfiguration cfg = new WifiConfiguration();
            cfg.SSID = "\"" + ssid + "\"";
            if (password == null || password.isEmpty()) {
                cfg.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
            } else {
                cfg.preSharedKey = "\"" + password + "\"";
            }
            int netId = wm.addNetwork(cfg);
            if (netId != -1) {
                wm.disconnect();
                wm.enableNetwork(netId, true);
                wm.reconnect();
                Toast.makeText(activity, ssid + " ağına bağlanılıyor…", Toast.LENGTH_SHORT).show();
                handler.postDelayed(() -> renderCurrentTab(false), 2200);
            } else {
                Toast.makeText(activity, "Ağ eklenemedi", Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable e) {
            Toast.makeText(activity, "Bağlantı hatası: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    // ==================== TAB 2: SES & GÖRÜNTÜ (100% DAHİLİ!) ====================

    private View renderAudioDisplayTab() {
        AudioManager am = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
        int curVol = am != null ? am.getStreamVolume(AudioManager.STREAM_MUSIC) : 0;
        int maxVol = am != null ? Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)) : 15;
        int volPct = (curVol * 100) / maxVol;
        boolean muted = am != null && am.isStreamMute(AudioManager.STREAM_MUSIC);

        contentContainer.addView(sectionHeader("SES KONTROLÜ"));
        LinearLayout volCard = makeInfoCard();
        addInfoCardTitle(volCard, "Medya Sesi:  " + (muted ? "SESSİZ" : ("%" + volPct + "  (" + curVol + " / " + maxVol + ")")),
            "Kumanda ses tuşları veya aşağıdaki butonlarla anlık ayarlayın.");
        addGaugeBar(volCard, muted ? 0 : volPct);
        contentContainer.addView(volCard);

        LinearLayout volRow = new LinearLayout(activity);
        volRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams vrLp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        vrLp.bottomMargin = dp(14);

        TextView vDown = createActionBtn("Ses Azalt (−)", v -> {
            if (am != null) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0);
                renderCurrentTab(false);
            }
        });
        TextView vMute = createActionBtn(muted ? "Sesi Aç" : "Sessize Al", v -> {
            if (am != null) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0);
                renderCurrentTab(false);
            }
        });
        TextView vUp = createActionBtn("Ses Artır (+)", v -> {
            if (am != null) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0);
                renderCurrentTab(false);
            }
        });

        volRow.addView(vDown, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        mLp.leftMargin = dp(8);
        volRow.addView(vMute, mLp);
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        uLp.leftMargin = dp(8);
        volRow.addView(vUp, uLp);
        contentContainer.addView(volRow, vrLp);

        boolean sfxOn = Settings.System.getInt(activity.getContentResolver(), Settings.System.SOUND_EFFECTS_ENABLED, 1) == 1;
        addRow("Sistem & Menü Tuş Sesleri", sfxOn ? "Açık" : "Kapalı", v -> {
            try {
                Settings.System.putInt(activity.getContentResolver(), Settings.System.SOUND_EFFECTS_ENABLED, sfxOn ? 0 : 1);
                renderCurrentTab(false);
            } catch (Throwable ignored) {}
        });

        contentContainer.addView(sectionHeader("GÖRÜNTÜ VE EKRAN"));
        Display d = activity.getWindowManager().getDefaultDisplay();
        String modeStr = "1920×1080 • 60 Hz";
        String hdrStr = "SDR / Standart";
        if (d != null) {
            Display.Mode mode = d.getMode();
            if (mode != null) {
                modeStr = mode.getPhysicalWidth() + "×" + mode.getPhysicalHeight()
                    + "  •  " + Math.round(mode.getRefreshRate()) + " Hz";
            }
            Display.HdrCapabilities hc = d.getHdrCapabilities();
            if (hc != null && hc.getSupportedHdrTypes() != null && hc.getSupportedHdrTypes().length > 0) {
                hdrStr = "HDR Destekli (" + hc.getSupportedHdrTypes().length + " profil)";
            }
        }
        LinearLayout dispCard = makeInfoCard();
        addInfoCardTitle(dispCard, "Aktif Çıkış:  " + modeStr, hdrStr + "  •  " + activity.getResources().getDisplayMetrics().densityDpi + " dpi");
        contentContainer.addView(dispCard);

        int timeoutMs = Settings.System.getInt(activity.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, 1200000);
        addRow("Ekran Uyku Süresi", formatTimeout(timeoutMs) + "  ▸", v -> {
            cycleSleepTimeout(timeoutMs);
            renderCurrentTab(false);
        });

        return vDown;
    }

    private String formatTimeout(int ms) {
        if (ms <= 0 || ms >= 1800000000) return "Asla Kapanma";
        int min = ms / 60000;
        if (min >= 60) return (min / 60) + " Saat";
        return Math.max(1, min) + " Dakika";
    }

    private void cycleSleepTimeout(int curMs) {
        int next;
        if (curMs < 15 * 60000) next = 15 * 60000;
        else if (curMs < 30 * 60000) next = 30 * 60000;
        else if (curMs < 60 * 60000) next = 60 * 60000;
        else if (curMs < 1800000000) next = Integer.MAX_VALUE;
        else next = 10 * 60000;
        try {
            Settings.System.putInt(activity.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, next);
            Toast.makeText(activity, "Uyku süresi: " + formatTimeout(next), Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {}
    }

    // ==================== TAB 3: BLUETOOTH (100% DAHİLİ TARAMA & EŞLEŞTİRME!) ====================

    private View renderBluetoothTab() {
        BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
        boolean btOn = bt != null && bt.isEnabled();

        LinearLayout btCard = makeInfoCard();
        addInfoCardTitle(btCard, "Bluetooth:  " + (btOn ? "AÇIK  •  CODEX TV" : "KAPALI"),
            btScanning ? "Çevredeki fare, klavye ve kulaklıklar taranıyor…"
                : "Farenizi/klavyenizi eşleştirme moduna alıp 'Cihaz Ara'ya basın.");
        contentContainer.addView(btCard);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        rLp.bottomMargin = dp(14);

        TextView scanBtn = createActionBtn(btScanning ? "Taranıyor… (Durdur)" : "✚  Fare / Klavye Ara", v -> {
            if (bt == null) return;
            if (!bt.isEnabled()) {
                bt.enable();
                Toast.makeText(activity, "Bluetooth açılıyor…", Toast.LENGTH_SHORT).show();
                handler.postDelayed(() -> startBtDiscovery(), 1200);
            } else if (btScanning) {
                stopBtDiscovery();
                renderCurrentTab(false);
            } else {
                startBtDiscovery();
            }
        });
        TextView toggleBtn = createActionBtn(btOn ? "BT Kapat" : "BT Aç", v -> {
            if (bt == null) return;
            if (btOn) {
                stopBtDiscovery();
                bt.disable();
            } else {
                bt.enable();
            }
            handler.postDelayed(() -> renderCurrentTab(false), 900);
        });

        row.addView(scanBtn, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.4f));
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 0.9f);
        tLp.leftMargin = dp(8);
        row.addView(toggleBtn, tLp);
        contentContainer.addView(row, rLp);

        if (btOn && !discoveredBt.isEmpty()) {
            contentContainer.addView(sectionHeader("BULUNAN YENİ CİHAZLAR (OK: EŞLEŞTİR)"));
            for (BluetoothDevice d : discoveredBt.values()) {
                if (d.getBondState() == BluetoothDevice.BOND_BONDED) continue;
                String name = safeBtName(d);
                String state = d.getBondState() == BluetoothDevice.BOND_BONDING ? "Eşleştiriliyor…" : "Eşleştir  ▸";
                addRow(name + "  (" + d.getAddress() + ")", state, v -> {
                    stopBtDiscovery();
                    try {
                        d.createBond();
                        Toast.makeText(activity, name + " ile eşleştiriliyor…", Toast.LENGTH_SHORT).show();
                        renderCurrentTab(false);
                    } catch (Throwable e) {
                        Toast.makeText(activity, "Eşleştirme başlatılamadı", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }

        if (btOn) {
            contentContainer.addView(sectionHeader("EŞLEŞMİŞ CİHAZLAR (OK: EŞLEŞMEYİ KALDIR)"));
            Set<BluetoothDevice> bonded = null;
            try { bonded = bt.getBondedDevices(); } catch (Throwable ignored) {}
            if (bonded == null || bonded.isEmpty()) {
                addHintRow("Henüz eşleşmiş cihaz yok.");
            } else {
                for (BluetoothDevice d : bonded) {
                    String name = safeBtName(d);
                    String kind = classifyBt(d, name);
                    addRow(name + "  •  " + d.getAddress(), kind, v -> {
                        if (name.toLowerCase(Locale.US).contains("xiaomi rc")) {
                            Toast.makeText(activity, "Ana TV kumandası koruma altında", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        try {
                            Method m = d.getClass().getMethod("removeBond");
                            m.invoke(d);
                            Toast.makeText(activity, name + " eşleşmesi kaldırıldı", Toast.LENGTH_SHORT).show();
                            handler.postDelayed(() -> renderCurrentTab(false), 700);
                        } catch (Throwable ignored) {}
                    });
                }
            }
        }
        return scanBtn;
    }

    private void startBtDiscovery() {
        BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
        if (bt == null || !bt.isEnabled()) return;
        discoveredBt.clear();
        try {
            if (bt.isDiscovering()) bt.cancelDiscovery();
            btScanning = bt.startDiscovery();
            Toast.makeText(activity, "Bluetooth cihazlar taranıyor…", Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {}
        renderCurrentTab(false);
    }

    private void stopBtDiscovery() {
        btScanning = false;
        try {
            BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
            if (bt != null && bt.isDiscovering()) bt.cancelDiscovery();
        } catch (Throwable ignored) {}
    }

    private String safeBtName(BluetoothDevice d) {
        try {
            String n = d.getName();
            if (n != null && !n.trim().isEmpty()) return n.trim();
        } catch (Throwable ignored) {}
        return "Bluetooth Cihaz";
    }

    private String classifyBt(BluetoothDevice d, String name) {
        String l = name.toLowerCase(Locale.US);
        if (l.contains("mouse") || l.contains("fare")) return "FARE";
        if (l.contains("keyb") || l.contains("klavye")) return "KLAVYE";
        if (l.contains("rc") || l.contains("remote")) return "KUMANDA";
        BluetoothClass bc = d.getBluetoothClass();
        if (bc != null && bc.getMajorDeviceClass() == BluetoothClass.Device.Major.PERIPHERAL) return "FARE / KLAVYE";
        return "EŞLEŞMİŞ";
    }

    // ==================== TAB 4: UYGULAMALAR (100% DAHİLİ YÖNETİCİ!) ====================

    private View renderAppsTab() {
        List<AppEntry> apps = host.getAllApps();
        contentContainer.addView(sectionHeader("KURULU UYGULAMALAR (" + apps.size() + ") — OK: AÇ  •  UZUN OK: KALDIR / DURDUR"));

        PackageManager pm = activity.getPackageManager();
        View first = null;
        for (AppEntry app : apps) {
            String ver = "";
            boolean isUserApp = false;
            try {
                PackageInfo pi = pm.getPackageInfo(app.packageName, 0);
                ver = pi.versionName != null ? ("v" + pi.versionName) : "";
                isUserApp = (pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) == 0;
            } catch (Throwable ignored) {}

            String right = (isUserApp ? "Kullanıcı  •  " : "Sistem  •  ") + ver;
            final boolean canUninstall = isUserApp;
            TextView row = addRow(app.label, right, v -> {
                host.onCloseSettings();
                host.onLaunchApp(app);
            });
            row.setOnLongClickListener(v -> {
                if (canUninstall) {
                    try {
                        Intent del = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.packageName));
                        activity.startActivity(del);
                    } catch (Throwable ignored) {}
                } else {
                    try {
                        ActivityManager am = (ActivityManager) activity.getSystemService(Context.ACTIVITY_SERVICE);
                        if (am != null) am.killBackgroundProcesses(app.packageName);
                        Toast.makeText(activity, app.label + " arka planda durduruldu", Toast.LENGTH_SHORT).show();
                    } catch (Throwable ignored) {}
                }
                return true;
            });
            if (first == null) first = row;
        }
        return first;
    }

    // ==================== TAB 5: SİSTEM, CİHAZ BİLGİSİ & PERFORMANS ====================

    private View renderSystemTab() {
        String devName = getDeviceDisplayName(activity);
        String devType = getDeviceTypeLabel(activity);
        String mfrTmp = Build.MANUFACTURER != null ? Build.MANUFACTURER : "Android";
        if (mfrTmp.length() > 1) mfrTmp = mfrTmp.substring(0, 1).toUpperCase(Locale.US) + mfrTmp.substring(1);
        final String mfr = mfrTmp;
        String abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0) ? Build.SUPPORTED_ABIS[0] : Build.CPU_ABI;
        int cores = Runtime.getRuntime().availableProcessors();
        String secPatch = Build.VERSION.SDK_INT >= 23 && Build.VERSION.SECURITY_PATCH != null ? Build.VERSION.SECURITY_PATCH : "—";
        String ip = CodexRemoteService.getLocalIpv4Address();
        String countryCode = CodexI18n.getDefaultCountryCode(activity);
        String countryName = CodexI18n.countryName(activity, countryCode);

        // 1) Device Identity & Hardware Card
        contentContainer.addView(sectionHeader("CİHAZ KİMLİĞİ VE DONANIM ÖZELLİKLERİ"));
        LinearLayout idCard = makeInfoCard();
        addInfoCardTitle(idCard,
            devName + "  •  " + devType,
            mfr + " " + Build.MODEL + " (" + Build.DEVICE + ")  •  " + cores + " Çekirdek " + abi + " (" + Build.HARDWARE + ")\n"
                + "CODEX OS v7.0  •  Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")  •  Güvenlik: " + secPatch + "\n"
                + "Dil & Bölge: " + CodexI18n.getLangDisplayLabel(activity) + " (" + countryName + ")  •  IP: " + (ip != null ? ip : "Çevrimdışı"));
        contentContainer.addView(idCard);

        View first = addRow("Cihaz Adı (Yansıtma & Bluetooth)", devName + "  ▸", v -> {
            modalMode = 1;
            wifiPassTitle.setText("Cihaz Adını Değiştir");
            wifiPassTip.setText("Yeni cihaz adını yazın (CODEX TV yansıtma ve Bluetooth adı güncellenir).");
            wifiPassInput.setHint("Örn: CODEX TV");
            wifiPassSubmitBtn.setText("Kaydet");
            wifiPassInput.setText(devName);
            wifiPassOverlay.setVisibility(VISIBLE);
            wifiPassInput.post(() -> {
                wifiPassInput.requestFocus();
                wifiPassInput.setSelection(wifiPassInput.getText().length());
            });
        });

        addRow("Cihaz Türü", devType, v ->
            Toast.makeText(activity, devType + "  •  " + mfr + " " + Build.MODEL, Toast.LENGTH_SHORT).show());
        addRow("Üretici / Model / Anakart", mfr + " " + Build.MODEL + "  •  " + Build.BOARD, v -> {});
        addRow("İşlemci & Mimari", cores + " Çekirdek  •  " + abi + "  •  " + Build.HARDWARE, v -> {});
        addRow("İşletim Sistemi", "CODEX OS v7.0  •  Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")", v -> {});
        addRow("Başlangıç Sistemi (Boot)", "CODEX OS — Açılışta Otomatik Başlar (Aktif)", v ->
            Toast.makeText(activity, "Cihaz kapatılıp açıldığında otomatik CODEX OS açılır", Toast.LENGTH_SHORT).show());

        // 2) Live RAM & Storage Gauges
        contentContainer.addView(sectionHeader("BELLEK, DEPOLAMA VE ÇALIŞMA SÜRESİ"));
        LinearLayout card = makeInfoCard();
        long availMb = 0, totalMb = 2048;
        int ramPct = 50;
        try {
            ActivityManager am = (ActivityManager) activity.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            if (am != null) {
                am.getMemoryInfo(mi);
                totalMb = Math.max(1, mi.totalMem / (1024L * 1024L));
                availMb = mi.availMem / (1024L * 1024L);
                ramPct = (int) (((totalMb - availMb) * 100L) / totalMb);
            }
        } catch (Throwable ignored) {}

        long totalB = 1, availB = 0;
        int stoPct = 50;
        try {
            StatFs sf = new StatFs(Environment.getDataDirectory().getPath());
            totalB = Math.max(1, sf.getTotalBytes());
            availB = sf.getAvailableBytes();
            stoPct = (int) (((totalB - availB) * 100L) / totalB);
        } catch (Throwable ignored) {}

        long upMin = SystemClock.elapsedRealtime() / 60000L;
        String uptime = (upMin >= 60 ? ((upMin / 60) + " sa ") : "") + (upMin % 60) + " dk";

        addInfoCardTitle(card,
            "RAM:  " + (totalMb - availMb) + " / " + totalMb + " MB  (" + availMb + " MB boş)",
            "Çalışma Süresi: " + uptime + "  •  " + activity.getResources().getDisplayMetrics().widthPixels
                + "×" + activity.getResources().getDisplayMetrics().heightPixels + " @ "
                + activity.getResources().getDisplayMetrics().densityDpi + " dpi");
        addGaugeBar(card, ramPct);

        TextView stoLbl = new TextView(activity);
        stoLbl.setText(String.format(Locale.US, "Depolama:  %.1f / %.1f GB  (%.1f GB boş)",
            (totalB - availB) / 1e9, totalB / 1e9, availB / 1e9));
        stoLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        stoLbl.setTextColor(host.getCurrentTheme().textPrimary);
        LinearLayout.LayoutParams slLp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        slLp.topMargin = dp(12);
        card.addView(stoLbl, slLp);
        addGaugeBar(card, stoPct);

        contentContainer.addView(card);

        contentContainer.addView(sectionHeader("BAKIM VE CODEX ARAÇLARI"));
        addRow("Belleği Rahatlat (Arka Plan RAM Temizle)", "Şimdi Çalıştır  ▸", v -> {
            host.onOptimizeRam();
            handler.postDelayed(() -> renderCurrentTab(false), 450);
        });

        long cacheKb = getApkCacheSizeKb();
        addRow("İndirilen APK Önbelleğini Temizle", (cacheKb > 0 ? (cacheKb / 1024 + " MB") : "Temiz"), v -> {
            long freed = clearApkCache();
            Toast.makeText(activity, freed > 0 ? ((freed / 1024) + " MB önbellek temizlendi") : "Önbellek zaten temiz", Toast.LENGTH_SHORT).show();
            renderCurrentTab(false);
        });

        addRow("CODEX TV Ekran Yansıtma (Full HD 60 FPS)", "Aç  ▸", v -> host.onOpenMirrorHub());
        addRow("CODEX Telefon Kumandası (Karekod & IP)", "Aç  ▸", v -> host.onOpenRemoteQrModal());

        boolean adbOnTmp = false;
        try { adbOnTmp = Settings.Global.getInt(activity.getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1; } catch (Throwable ignored) {}
        final boolean adbOn = adbOnTmp;
        addRow("USB Port Modu", adbOn ? "PC / Geliştirici (USB Fare için kapat)" : "USB Host (Fare & Bellek Aktif)", v -> {
            if (adbOn) {
                try {
                    Settings.Global.putInt(activity.getContentResolver(), Settings.Global.ADB_ENABLED, 0);
                    Toast.makeText(activity, "USB Host modu açıldı — USB fareniz artık çalışır", Toast.LENGTH_LONG).show();
                    renderCurrentTab(false);
                } catch (Throwable ignored) {}
            } else {
                Toast.makeText(activity, "USB Host modu zaten aktif", Toast.LENGTH_SHORT).show();
            }
        });

        return first;
    }

    private void applyDeviceRename(String newName) {
        if (newName == null || newName.trim().isEmpty()) return;
        String clean = newName.trim();
        try {
            Settings.Global.putString(activity.getContentResolver(), Settings.Global.DEVICE_NAME, clean);
        } catch (Throwable ignored) {}
        try {
            BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
            if (bt != null && bt.isEnabled()) bt.setName(clean);
        } catch (Throwable ignored) {}
        try {
            Intent b = new Intent("io.github.jqssun.airplay.SET_SETTING");
            b.setComponent(new ComponentName("io.github.jqssun.airplay", "io.github.jqssun.airplay.SettingsReceiver"));
            b.putExtra("key", "server_name");
            b.putExtra("value", clean);
            activity.sendBroadcast(b);
        } catch (Throwable ignored) {}
        host.onDeviceNameChanged(clean);
        Toast.makeText(activity, "Cihaz adı güncellendi: " + clean, Toast.LENGTH_SHORT).show();
        applyThemeChrome();
        renderCurrentTab(false);
    }

    private long getApkCacheSizeKb() {
        long sum = 0;
        File dir = ExternalStoreCatalog.getApkCacheDir(activity);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) sum += f.length();
        }
        return sum / 1024L;
    }

    private long clearApkCache() {
        long sum = 0;
        File dir = ExternalStoreCatalog.getApkCacheDir(activity);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                sum += f.length();
                f.delete();
            }
        }
        return sum / 1024L;
    }

    // ==================== SHARED UI HELPERS ====================

    private LinearLayout makeInfoCard() {
        ThemePreset t = host.getCurrentTheme();
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(t.cardSurface);
        bg.setStroke(dp(1), t.borderHairline);
        bg.setCornerRadius(dp(12));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        return card;
    }

    private void addInfoCardTitle(LinearLayout card, String titleText, String subText) {
        ThemePreset t = host.getCurrentTheme();
        TextView tv = new TextView(activity);
        tv.setText(titleText);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(t.textPrimary);
        card.addView(tv);

        TextView sub = new TextView(activity);
        sub.setText(subText);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        sub.setTextColor(t.textSecondary);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(3);
        card.addView(sub, lp);
    }

    private void addGaugeBar(LinearLayout card, int percent) {
        ThemePreset t = host.getCurrentTheme();
        FrameLayout track = new FrameLayout(activity);
        GradientDrawable trBg = new GradientDrawable();
        trBg.setColor(t.borderHairline);
        trBg.setCornerRadius(dp(99));
        track.setBackground(trBg);

        View fill = new View(activity);
        GradientDrawable fBg = new GradientDrawable();
        fBg.setColor(t.primaryAccent);
        fBg.setCornerRadius(dp(99));
        fill.setBackground(fBg);
        track.addView(fill, new FrameLayout.LayoutParams(dp(10), LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(6));
        lp.topMargin = dp(8);
        card.addView(track, lp);

        final int pct = Math.max(0, Math.min(100, percent));
        track.post(() -> {
            int pw = track.getWidth();
            if (pw <= 0) return;
            ViewGroup.LayoutParams flp = fill.getLayoutParams();
            flp.width = pct == 0 ? 0 : Math.max(dp(8), (pw * pct) / 100);
            fill.setLayoutParams(flp);
        });
    }

    private TextView sectionHeader(String text) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setLetterSpacing(0.18f);
        tv.setTextColor(host.getCurrentTheme().textSecondary);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(8);
        tv.setLayoutParams(lp);
        return tv;
    }

    private void addTwoActionRow(String labelText, String btn1Label, OnClickListener click1,
            String btn2Label, OnClickListener click2) {
        ThemePreset t = host.getCurrentTheme();
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(7), dp(10), dp(7));
        GradientDrawable rBg = new GradientDrawable();
        rBg.setColor(t.cardSurface);
        rBg.setStroke(dp(1), t.borderHairline);
        rBg.setCornerRadius(dp(9));
        row.setBackground(rBg);

        TextView lbl = new TextView(activity);
        lbl.setText(labelText);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        lbl.setTextColor(t.textPrimary);
        lbl.setSingleLine(true);
        lbl.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(lbl, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        if (click1 != null) {
            TextView b1 = createActionBtn(btn1Label, click1);
            b1.setPadding(dp(11), dp(6), dp(11), dp(6));
            LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            b1Lp.leftMargin = dp(8);
            row.addView(b1, b1Lp);
        }
        if (click2 != null) {
            TextView b2 = createActionBtn(btn2Label, click2);
            b2.setPadding(dp(11), dp(6), dp(11), dp(6));
            LinearLayout.LayoutParams b2Lp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            b2Lp.leftMargin = dp(6);
            row.addView(b2, b2Lp);
        }
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        rLp.bottomMargin = dp(6);
        contentContainer.addView(row, rLp);
    }

    private TextView addRow(String leftLabel, String rightValue, OnClickListener click) {
        ThemePreset t = host.getCurrentTheme();
        TextView tv = new TextView(activity);
        tv.setText(leftLabel + "    —    " + rightValue);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setPadding(dp(14), dp(11.5f), dp(14), dp(11.5f));
        tv.setFocusable(true);
        tv.setClickable(true);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        styleRow(tv, false);
        tv.setOnFocusChangeListener((v, f) -> styleRow(tv, f));
        tv.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) { v.requestFocus(); return true; }
            return false;
        });
        tv.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(7);
        contentContainer.addView(tv, lp);
        return tv;
    }

    private void addHintRow(String msg) {
        TextView tv = new TextView(activity);
        tv.setText(msg);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTextColor(host.getCurrentTheme().textSecondary);
        tv.setPadding(dp(8), dp(10), dp(8), dp(10));
        contentContainer.addView(tv);
    }

    private TextView createActionBtn(String text, OnClickListener click) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(14), dp(10), dp(14), dp(10));
        tv.setFocusable(true);
        tv.setClickable(true);
        styleRow(tv, false);
        tv.setOnFocusChangeListener((v, f) -> styleRow(tv, f));
        tv.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) { v.requestFocus(); return true; }
            return false;
        });
        tv.setOnClickListener(click);
        return tv;
    }

    private void styleRow(TextView tv, boolean focused) {
        ThemePreset t = host.getCurrentTheme();
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(9));
        if (focused) {
            bg.setColor(t.focusStroke);
            tv.setTextColor(0xFF0E0F11);
        } else {
            bg.setColor(t.cardSurface);
            bg.setStroke(dp(1), t.borderHairline);
            tv.setTextColor(t.textPrimary);
        }
        tv.setBackground(bg);
    }

    private int dp(float v) {
        return Math.round(v * density);
    }
}
