package com.custom.miboxlauncher;

import android.app.Activity;
import android.app.ActivityManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity implements CodexRemoteService.ForegroundHandler {

    private static final String PREFS_NAME = "codex_tv_prefs_v4";
    private static final String KEY_THEME = "theme_id";
    private static final String KEY_FAVORITES = "favorite_packages";
    private static final String KEY_SHOW_MINI_QR = "show_mini_qr";
    private static final String KEY_SHOW_SECONDS = "show_seconds";
    private static final String KEY_SHOW_PARTICLES = "show_particles";
    private static final String KEY_COMPACT_CARDS = "compact_cards";
    private static final String KEY_SHOW_LIVETV_RAIL = "show_livetv_rail";
    private static final String KEY_SHOW_YOUTUBE_RAIL = "show_youtube_rail";
    private static final String KEY_SHOW_PLATFORMS_RAIL = "show_platforms_rail";
    private static final String KEY_SHOW_PERSONAL_RAIL = "show_personal_rail";
    private static final String KEY_SHOW_USB_RAIL = "show_usb_rail";
    private static final String KEY_SHOW_TOOLS_RAIL = "show_tools_rail";
    private static final String KEY_SHOW_DEVICE_RAIL = "show_device_rail";
    private static final String KEY_MIRROR_PIN = "mirror_pin_enabled";
    private static final String KEY_SHOW_BOOT_SPLASH = "show_boot_splash";

    private static volatile boolean processStarted = false;
    private static boolean splashShownThisProcess = false;

    public static boolean hasStartedInProcess() {
        return processStarted;
    }

    private static final List<String> DEFAULT_PRIORITY_PACKAGES = Arrays.asList(
            "com.netflix.ninja",
            "com.google.android.youtube.tv",
            "com.beonetv.tod",
            "com.turkcell.ott",
            "com.wbd.stream",
            "com.apple.atve.androidtv.appletv",
            "com.amazon.amazonvideo.livingroom",
            "com.dogusdigital.puhutv",
            "org.cromite.cromite",
            "com.tcl.browser",
            "com.android.vending");

    private float density;
    private SharedPreferences prefs;
    private ThemePreset currentTheme;
    private boolean showMiniQr = false;
    private boolean showSeconds = false;
    private boolean showParticles = true;
    private boolean compactCards = false;
    private boolean showLiveTvRail = true;
    private boolean showYoutubeRail = true;
    private boolean showPlatformsRail = true;
    private boolean showPersonalRail = true;
    private boolean showUsbRail = true;
    private boolean showToolsRail = true;
    private boolean showDeviceRail = false;
    private boolean showBootSplash = true;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Locale trLocale = new Locale("tr", "TR");

    private final Map<String, AppEntry> allAppsMap = new LinkedHashMap<>();
    private final List<AppEntry> allAppsList = new ArrayList<>();
    private final List<String> favoritePackages = new ArrayList<>();
    private AppEntry focusedApp = null;
    private int focusedIndex = 0;
    private String lastRenderedQrUrl = "";
    private String lastActiveLang = "";

    // Main screen views
    private FrameLayout rootFrame;
    private LinearLayout mainCol;
    private AmbientBackgroundView backgroundView;
    private CodexLogoView codexLogo;
    private TextView brandWordmark;
    private TextView tvTagBadge;
    private TextView greetingView;
    private TextView telemetryView;
    private TextView liveTvBtn;
    private TextView mirrorBtn;
    private TextView storeBtn;
    private TextView remoteBtn;
    private LinearLayout btBtn;
    private BluetoothIconView btBtnIcon;
    private TextView btBtnText;
    private TextView appsBtn;
    private TextView settingsBtn;
    private TextView clockView;
    private TextView secondsView;
    private TextView dateView;
    private SecondsBarView secondsBar;
    private TextView weatherPill;
    private LinearLayout miniQrCard;
    private ImageView miniQrImage;
    private SpotlightCardView spotlightCard;
    private View favDot;
    private TextView favTitleView;
    private TextView favCountView;
    private TextView dockHintView;
    private HorizontalScrollView favScrollView;
    private LinearLayout favContainer;
    private LinearLayout dockDotsContainer;
    private final List<AppCardView> favCards = new ArrayList<>();

    // Multi-rail vertical scrollable Home body & new customizable rails
    private ScrollView homeScrollView;
    private LinearLayout homeScrollBody;
    private LinearLayout homeHeroSection;
    private LinearLayout homeFavSection;
    // Rail: YouTube Trending Videos strip
    private LinearLayout homeYtSection;
    private View homeYtDot;
    private TextView homeYtTitle;
    private TextView homeYtMeta;
    private TextView homeYtHint;
    private HorizontalScrollView homeYtScroll;
    private LinearLayout homeYtContainer;
    private List<YouTubeTrendingFetcher.VideoItem> homeYtVideos = Collections.emptyList();
    private YouTubeInlinePreviewHost ytPreviewHost;
    private Runnable ytPreloadRunnable;
    private Runnable ytPreviewRunnable;
    private long ytFocusSeq = 0L;
    // Rail: Streaming Platforms Showcase (Apple, Netflix, HBO, Prime, PuhuTV...
    // customizable)
    private LinearLayout homePlatformsSection;
    private View homePlatformsDot;
    private TextView homePlatformsTitle;
    private TextView homePlatformsHint;
    private HorizontalScrollView homePlatformsScroll;
    private LinearLayout homePlatformsContainer;
    // Rail: CODEX LIVE TV horizontal channel strip
    private LinearLayout homeLiveTvSection;
    private View homeLiveTvDot;
    private TextView homeLiveTvTitle;
    private TextView homeLiveTvMeta;
    private TextView homeLiveTvHint;
    private HorizontalScrollView homeLiveTvScroll;
    private LinearLayout homeLiveTvContainer;
    private List<LiveTvRepository.Channel> homeLiveChannels = Collections.emptyList();
    // Rail: Personal Customizable Slots (user-fillable with any installed app)
    private LinearLayout homePersonalSection;
    private View homePersonalDot;
    private TextView homePersonalTitle;
    private TextView homePersonalHint;
    private HorizontalScrollView homePersonalScroll;
    private LinearLayout homePersonalContainer;
    // Rail: USB Flash Drive / External Media & APK Explorer
    private LinearLayout homeUsbSection;
    private View homeUsbDot;
    private TextView homeUsbTitle;
    private TextView homeUsbMeta;
    private TextView homeUsbHint;
    private HorizontalScrollView homeUsbScroll;
    private LinearLayout homeUsbContainer;
    private UsbMediaScanner.ScanResult usbScanResult = new UsbMediaScanner.ScanResult();
    // App Picker Modal Overlay for customizable Home slots
    private FrameLayout slotPickerOverlay;
    private TextView slotPickerTitle;
    private TextView slotPickerCloseBtn;
    private LinearLayout slotPickerGrid;
    private boolean pickerForPlatforms = true;
    private int pickerTargetIndex = -1;
    // Rail: Quick Tools & Controls strip
    private LinearLayout homeToolsSection;
    private View homeToolsDot;
    private TextView homeToolsTitle;
    private HorizontalScrollView homeToolsScroll;
    private LinearLayout homeToolsContainer;
    // Rail 4: Device & System Summary strip
    private LinearLayout homeDeviceSection;
    private View homeDeviceDot;
    private TextView homeDeviceTitle;
    private LinearLayout homeDeviceRow;

    // Overlay focus-trap state
    private View activeOverlay = null;
    private View lastFocusedBeforeOverlay = null;
    private View previousOverlayForActionModal = null;

    // App Drawer overlay
    private FrameLayout drawerOverlay;
    private LinearLayout drawerGridContainer;
    private TextView tabAllBtn, tabTvBtn, tabMobileBtn;
    private int drawerFilter = 0;

    // Bluetooth Hub overlay
    private FrameLayout btOverlay;
    private LinearLayout btModalBox;
    private LinearLayout btDevicesContainer;
    private TextView btStatusBadge;
    private TextView btPairBtn;
    private TextView btToggleBtn;
    private TextView btCloseBtn;
    private TextView btUsbHintView;

    // Phone Remote QR overlay
    private FrameLayout remoteQrOverlay;
    private LinearLayout remoteQrModalBox;
    private ImageView largeQrImage;
    private TextView remoteUrlText;
    private TextView remoteLiveStatus;
    private TextView remoteGlobalStatus;
    private TextView remoteAccBtn;
    private TextView remoteCloseBtn;

    // CODEX LIVE TV (Ülke Ülke Ücretsiz TV'ler + Favoriler) overlay
    private FrameLayout liveTvOverlay;
    private CodexLogoView tvBrandLogo;
    private TextView tvLiveBadge;
    private TextView tvResumeBtn;
    private LinearLayout tvCountryList;
    private LinearLayout tvChannelGrid;
    private TextView tvHeaderMeta;
    private TextView tvCloseBtn;
    private LinearLayout tvCatBar;
    private LiveTvRepository.Country selectedCountry = LiveTvRepository.COUNTRIES[1];
    private List<LiveTvRepository.Channel> currentCountryChannels = Collections.emptyList();
    private String selectedTvCategory = "Tümü";
    private final List<TextView> countryButtons = new ArrayList<>();

    // Screen Mirroring (CODEX TV Full HD 1080p60) Hub overlay
    private FrameLayout mirrorOverlay;
    private TextView mirrorNameChip;
    private TextView mirrorAndroidTag;
    private TextView mirrorIosTag;
    private TextView mirrorAndroidStatus;
    private TextView mirrorIosStatus;
    private TextView mirrorPinBtn;
    private TextView mirrorLaunchAirplayBtn;
    private TextView mirrorCloseBtn;
    private boolean airplayPinEnabled = false;

    // External Store & APK Hub overlay
    private FrameLayout storeOverlay;
    private LinearLayout storeGridContainer;
    private TextView storeStatusBanner;
    private TextView storeCloseBtn;
    private boolean storeDownloading = false;

    // 100% Native Self-Contained CODEX OS Settings Control Center overlay
    private CodexSettingsOverlay codexSettingsOverlay;

    // Long-press Action Modal overlay
    private FrameLayout actionModalOverlay;
    private LinearLayout actionModalBox;

    // Cold-boot / Startup architectural splash overlay
    private CodexBootSplashView bootSplashView;

    private long lastWeatherFetchMs = 0L;

    private final Runnable clockTicker = new Runnable() {
        @Override
        public void run() {
            updateClockAndTelemetry();
            refreshQrIfNeeded();
            handler.postDelayed(this, 1000);
        }
    };

    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            reloadAppsAndRebuild();
            if (storeOverlay != null && storeOverlay.getVisibility() == View.VISIBLE) {
                populateStoreGrid();
            }
        }
    };

    private final BroadcastReceiver btReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateBluetoothTopBadge();
            if (btOverlay != null && btOverlay.getVisibility() == View.VISIBLE) {
                populateBluetoothModal(false);
            }
        }
    };

    private final BroadcastReceiver mediaReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            handler.postDelayed(() -> loadHomeUsbRail(), 450);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        processStarted = true;
        density = getResources().getDisplayMetrics().density;
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (!prefs.getBoolean("migrated_v7_clean_defaults", false)) {
            prefs.edit()
                    .putBoolean("migrated_v7_clean_defaults", true)
                    .putBoolean(KEY_SHOW_MINI_QR, false)
                    .putBoolean(KEY_SHOW_SECONDS, false)
                    .putBoolean(KEY_SHOW_DEVICE_RAIL, false)
                    .apply();
        }
        currentTheme = ThemePreset.byId(prefs.getString(KEY_THEME, "graphite"));
        showMiniQr = prefs.getBoolean(KEY_SHOW_MINI_QR, false);
        showSeconds = prefs.getBoolean(KEY_SHOW_SECONDS, false);
        showParticles = prefs.getBoolean(KEY_SHOW_PARTICLES, true);
        compactCards = prefs.getBoolean(KEY_COMPACT_CARDS, false);
        showLiveTvRail = prefs.getBoolean(KEY_SHOW_LIVETV_RAIL, true);
        showYoutubeRail = prefs.getBoolean(KEY_SHOW_YOUTUBE_RAIL, true);
        showPlatformsRail = prefs.getBoolean(KEY_SHOW_PLATFORMS_RAIL, true);
        showPersonalRail = prefs.getBoolean(KEY_SHOW_PERSONAL_RAIL, true);
        showUsbRail = prefs.getBoolean(KEY_SHOW_USB_RAIL, true);
        showToolsRail = prefs.getBoolean(KEY_SHOW_TOOLS_RAIL, true);
        showDeviceRail = prefs.getBoolean(KEY_SHOW_DEVICE_RAIL, false);
        showBootSplash = prefs.getBoolean(KEY_SHOW_BOOT_SPLASH, true);
        airplayPinEnabled = prefs.getBoolean(KEY_MIRROR_PIN, false);
        lastActiveLang = CodexI18n.getActiveLang(this);
        selectedCountry = LiveTvRepository.getDefaultCountryForLocale(this);

        startRemoteService();
        ytPreviewHost = new YouTubeInlinePreviewHost(this);
        buildUi();
        setContentView(rootFrame);

        reloadAppsAndRebuild();
        applyLocalizedLabels();
        applyThemeToUi();
        applyPreferenceVisibility();
        syncMirrorPinState(false);
        refreshQrIfNeeded();
        refreshWeatherIfNeeded();
        loadHomeYoutubeRail();
        rebuildHomePlatformsRail();
        loadHomeLiveTvRail();
        rebuildHomePersonalRail();
        loadHomeUsbRail();
        rebuildHomeToolsRail();
        rebuildHomeDeviceRail();
        applyHomeRailOrder();

        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            try {
                requestPermissions(new String[] {
                        android.Manifest.permission.READ_EXTERNAL_STORAGE,
                        android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                }, 401);
            } catch (Throwable ignored) {}
        }

        boolean forceSplash = getIntent() != null && getIntent().getBooleanExtra("preview_splash", false);
        if (forceSplash || (showBootSplash && !splashShownThisProcess)) {
            splashShownThisProcess = true;
            playBootSplash();
            handler.postDelayed(() -> {
                if (ytPreviewHost != null) ytPreviewHost.warmUp();
            }, 7200L);
        } else {
            splashShownThisProcess = true;
            handler.postDelayed(() -> {
                if (ytPreviewHost != null) ytPreviewHost.warmUp();
            }, 600L);
        }
        handleLaunchIntent(getIntent());

        IntentFilter pkgFilter = new IntentFilter();
        pkgFilter.addAction(Intent.ACTION_PACKAGE_ADDED);
        pkgFilter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pkgFilter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pkgFilter.addDataScheme("package");
        registerReceiver(packageReceiver, pkgFilter);

        IntentFilter btFilter = new IntentFilter();
        btFilter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        btFilter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        btFilter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        btFilter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        registerReceiver(btReceiver, btFilter);

        IntentFilter mediaFilter = new IntentFilter();
        mediaFilter.addAction(Intent.ACTION_MEDIA_MOUNTED);
        mediaFilter.addAction(Intent.ACTION_MEDIA_UNMOUNTED);
        mediaFilter.addAction(Intent.ACTION_MEDIA_EJECT);
        mediaFilter.addAction(Intent.ACTION_MEDIA_REMOVED);
        mediaFilter.addAction(Intent.ACTION_MEDIA_BAD_REMOVAL);
        mediaFilter.addDataScheme("file");
        registerReceiver(mediaReceiver, mediaFilter);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLaunchIntent(intent);
    }

    private void handleLaunchIntent(Intent intent) {
        if (intent == null)
            return;
        String act = intent.getStringExtra("codex_action");
        if ("preview_splash".equals(act)) {
            if (activeOverlay != null)
                closeActiveOverlay();
            playBootSplash();
        } else if ("open_settings".equals(act)) {
            if (bootSplashView != null && bootSplashView.getVisibility() == View.VISIBLE) {
                bootSplashView.finishNow(true);
            }
            openSettingsHubAt(0);
        }
    }

    private void playBootSplash() {
        if (bootSplashView == null)
            return;
        mainCol.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        bootSplashView.startSplash(currentTheme, () -> {
            if (activeOverlay == null) {
                mainCol.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
                mainCol.post(() -> {
                    if (!favCards.isEmpty())
                        favCards.get(0).requestFocus();
                });
            }
        });
    }

    private void startRemoteService() {
        try {
            Intent svc = new Intent(this, CodexRemoteService.class);
            if (Build.VERSION.SDK_INT >= 26)
                startForegroundService(svc);
            else
                startService(svc);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        CodexRemoteService.setForegroundHandler(this);
        backgroundView.startAmbientMotion();
        String curLang = CodexI18n.getActiveLang(this);
        if (!curLang.equals(lastActiveLang)) {
            lastActiveLang = curLang;
            selectedCountry = LiveTvRepository.getDefaultCountryForLocale(this);
            applyLocalizedLabels();
            lastWeatherFetchMs = 0L;
            loadHomeYoutubeRail();
            loadHomeLiveTvRail();
        }
        updateClockAndTelemetry();
        updateBluetoothTopBadge();
        refreshQrIfNeeded();
        refreshWeatherIfNeeded();
        rebuildHomePlatformsRail();
        rebuildHomePersonalRail();
        loadHomeUsbRail();
        rebuildHomeToolsRail();
        rebuildHomeDeviceRail();
        applyHomeRailOrder();
        if (!homeLiveChannels.isEmpty()) {
            renderHomeLiveTvCards();
        }
        if (btOverlay != null && btOverlay.getVisibility() == View.VISIBLE) {
            populateBluetoothModal(false);
        }
        if (remoteQrOverlay != null && remoteQrOverlay.getVisibility() == View.VISIBLE) {
            populateRemoteQrModal();
        }
        if (codexSettingsOverlay != null && codexSettingsOverlay.getVisibility() == View.VISIBLE) {
            codexSettingsOverlay.refreshActiveTab();
        }
        if (liveTvOverlay != null && liveTvOverlay.getVisibility() == View.VISIBLE) {
            updateResumeChannelBtn();
            renderFilteredChannels(false);
        }
        handler.removeCallbacks(clockTicker);
        handler.postDelayed(clockTicker, 1000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        cancelAndStopYoutubePreview();
        CodexRemoteService.setForegroundHandler(null);
        backgroundView.stopAmbientMotion();
        handler.removeCallbacks(clockTicker);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        cancelAndStopYoutubePreview();
        if (ytPreviewHost != null) {
            ytPreviewHost.destroy();
        }
        CodexRemoteService.setForegroundHandler(null);
        handler.removeCallbacks(clockTicker);
        try {
            unregisterReceiver(packageReceiver);
        } catch (Throwable ignored) {
        }
        try {
            unregisterReceiver(btReceiver);
        } catch (Throwable ignored) {
        }
        try {
            unregisterReceiver(mediaReceiver);
        } catch (Throwable ignored) {
        }
    }

    // ==================== FOCUS-TRAPPED OVERLAY MANAGER ====================

    private void showOverlay(View overlay, View initialFocus) {
        cancelAndStopYoutubePreview();
        if (activeOverlay == null) {
            lastFocusedBeforeOverlay = getCurrentFocus();
        }
        // Block background main screen completely so D-pad / focus can NEVER leak
        // behind modals!
        mainCol.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        mainCol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

        if (codexSettingsOverlay != null && overlay != codexSettingsOverlay) {
            codexSettingsOverlay.onClose();
        }
        View[] allOverlays = new View[] {
                drawerOverlay, btOverlay, remoteQrOverlay, liveTvOverlay, mirrorOverlay, storeOverlay,
                codexSettingsOverlay, actionModalOverlay, slotPickerOverlay
        };
        for (View ov : allOverlays) {
            if (ov != null && ov != overlay) {
                ov.setVisibility(View.GONE);
                if (ov instanceof ViewGroup) {
                    ((ViewGroup) ov).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
                }
            }
        }

        activeOverlay = overlay;
        if (overlay instanceof ViewGroup) {
            ((ViewGroup) overlay).setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        }
        overlay.setAlpha(0f);
        overlay.setVisibility(View.VISIBLE);
        overlay.animate().alpha(1f).setDuration(150).setInterpolator(new DecelerateInterpolator()).start();

        if (initialFocus != null) {
            overlay.post(() -> {
                initialFocus.requestFocus();
                initialFocus.requestFocusFromTouch();
            });
        }
    }

    private void closeActiveOverlay() {
        if (activeOverlay == actionModalOverlay && previousOverlayForActionModal != null) {
            actionModalOverlay.setVisibility(View.GONE);
            actionModalOverlay.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            View prev = previousOverlayForActionModal;
            previousOverlayForActionModal = null;
            activeOverlay = prev;
            if (prev instanceof ViewGroup) {
                ((ViewGroup) prev).setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            }
            prev.setVisibility(View.VISIBLE);
            if (lastFocusedBeforeOverlay != null)
                lastFocusedBeforeOverlay.requestFocus();
            return;
        }

        if (activeOverlay == codexSettingsOverlay && codexSettingsOverlay.handleBackInside()) {
            return;
        }
        if (codexSettingsOverlay != null) {
            codexSettingsOverlay.onClose();
        }

        View[] allOverlays = new View[] {
                drawerOverlay, btOverlay, remoteQrOverlay, liveTvOverlay, mirrorOverlay, storeOverlay,
                codexSettingsOverlay, actionModalOverlay, slotPickerOverlay
        };
        for (View ov : allOverlays) {
            if (ov != null) {
                ov.setVisibility(View.GONE);
                if (ov instanceof ViewGroup) {
                    ((ViewGroup) ov).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
                }
            }
        }
        activeOverlay = null;
        previousOverlayForActionModal = null;

        mainCol.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        mainCol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);

        mainCol.post(() -> {
            if (lastFocusedBeforeOverlay != null && lastFocusedBeforeOverlay.isShown()) {
                lastFocusedBeforeOverlay.requestFocus();
            } else if (!favCards.isEmpty()) {
                favCards.get(0).requestFocus();
            }
        });
    }

    // ==================== PHONE REMOTE FOREGROUND HOOK ====================

    @Override
    public boolean handleKey(String code) {
        if (bootSplashView != null && bootSplashView.getVisibility() == View.VISIBLE) {
            if ("OK".equals(code) || "BACK".equals(code)) {
                bootSplashView.finishNow(true);
            }
            return true;
        }
        if ("BACK".equals(code)) {
            onBackPressed();
            return true;
        }
        View current = getCurrentFocus();
        if (current == null) {
            if (activeOverlay != null) {
                View first = activeOverlay.focusSearch(View.FOCUS_DOWN);
                if (first != null) {
                    first.requestFocus();
                    current = first;
                }
            } else if (!favCards.isEmpty()) {
                current = favCards.get(0);
                current.requestFocus();
            }
        }
        if ("OK".equals(code)) {
            if (current != null)
                current.performClick();
            return true;
        }
        if ("LONG_OK".equals(code) || "MENU".equals(code)) {
            if (current instanceof AppCardView) {
                AppEntry e = ((AppCardView) current).getEntry();
                boolean inDrawer = (activeOverlay == drawerOverlay);
                openActionModal(e, inDrawer, current);
            } else if (current != null) {
                current.performLongClick();
            }
            return true;
        }
        int dir = View.FOCUS_RIGHT;
        if ("LEFT".equals(code))
            dir = View.FOCUS_LEFT;
        else if ("UP".equals(code))
            dir = View.FOCUS_UP;
        else if ("DOWN".equals(code))
            dir = View.FOCUS_DOWN;
        else if (!"RIGHT".equals(code))
            return false;

        if (current != null) {
            View next = current.focusSearch(dir);
            if (next != null) {
                next.requestFocus();
                return true;
            }
        }
        return false;
    }

    @Override
    public String handleAction(String cmd) {
        if ("theme".equals(cmd)) {
            cycleTheme();
            return "Tema: " + currentTheme.displayName;
        }
        if ("bluetooth".equals(cmd)) {
            openSettingsHubAt(3);
            return "Bluetooth";
        }
        if ("livetv".equals(cmd)) {
            openLiveTvHub();
            return "Canlı TV";
        }
        if ("mirror".equals(cmd)) {
            openMirrorHub();
            return "Ekran Yansıtma";
        }
        if ("store".equals(cmd)) {
            openStoreHub();
            return "Harici Mağaza";
        }
        if ("settings".equals(cmd)) {
            openSettingsHubAt(0);
            return "Ayarlar";
        }
        if ("refresh_wallpaper".equals(cmd)) {
            backgroundView.reloadWallpaper(false);
            rebuildHomeToolsRail();
            if (codexSettingsOverlay != null && codexSettingsOverlay.getVisibility() == View.VISIBLE) {
                codexSettingsOverlay.refreshActiveTab();
            }
            return "Arka Plan";
        }
        if ("refresh_profile".equals(cmd)) {
            updateClockAndTelemetry();
            if (codexSettingsOverlay != null && codexSettingsOverlay.getVisibility() == View.VISIBLE) {
                codexSettingsOverlay.refreshActiveTab();
            }
            return "Profil";
        }
        return "Tamam";
    }

    @Override
    public void onBackPressed() {
        if (bootSplashView != null && bootSplashView.getVisibility() == View.VISIBLE) {
            bootSplashView.finishNow(true);
            return;
        }
        if (activeOverlay != null) {
            closeActiveOverlay();
            return;
        }
        if (!favCards.isEmpty()) {
            favCards.get(0).requestFocus();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (bootSplashView != null && bootSplashView.getVisibility() == View.VISIBLE) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                    || keyCode == KeyEvent.KEYCODE_BACK) {
                bootSplashView.finishNow(true);
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            View current = getCurrentFocus();
            if (current instanceof AppCardView) {
                AppEntry e = ((AppCardView) current).getEntry();
                boolean inDrawer = (activeOverlay == drawerOverlay);
                openActionModal(e, inDrawer, current);
                return true;
            } else if (current != null && current.performLongClick()) {
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    // ==================== MAIN SCREEN UI ====================

    private void buildUi() {
        rootFrame = new FrameLayout(this);
        rootFrame.setClipChildren(false);
        rootFrame.setClipToPadding(false);

        backgroundView = new AmbientBackgroundView(this);
        rootFrame.addView(backgroundView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mainCol = new LinearLayout(this);
        mainCol.setOrientation(LinearLayout.VERTICAL);
        mainCol.setPadding(0, 0, 0, dp(10));
        mainCol.setClipChildren(true);
        mainCol.setClipToPadding(true);
        rootFrame.addView(mainCol, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 1. FLOATING SPATIAL TOP NAVIGATION BAR
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(38), dp(18), dp(38), dp(10));
        topBar.setBackgroundColor(0xA6090A0D);
        topBar.setElevation(dp(8));
        topBar.setClipChildren(false);
        mainCol.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout leftMeta = new LinearLayout(this);
        leftMeta.setOrientation(LinearLayout.HORIZONTAL);
        leftMeta.setGravity(Gravity.CENTER_VERTICAL);
        topBar.addView(leftMeta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        codexLogo = new CodexLogoView(this);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        logoLp.rightMargin = dp(9);
        leftMeta.addView(codexLogo, logoLp);

        brandWordmark = new TextView(this);
        brandWordmark.setText("CODEX");
        brandWordmark.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        brandWordmark.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        brandWordmark.setLetterSpacing(0.24f);
        leftMeta.addView(brandWordmark);

        tvTagBadge = new TextView(this);
        tvTagBadge.setText("TV");
        tvTagBadge.setVisibility(View.GONE);
        leftMeta.addView(tvTagBadge, new LinearLayout.LayoutParams(dp(1), dp(1)));

        greetingView = new TextView(this);
        greetingView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        greetingView.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gLp.leftMargin = dp(12);
        leftMeta.addView(greetingView, gLp);

        telemetryView = new TextView(this);
        telemetryView.setVisibility(View.GONE);
        leftMeta.addView(telemetryView, new LinearLayout.LayoutParams(dp(1), dp(1)));

        // Calm 4-item floating navigation (plus subtle BT badge)
        LinearLayout rightActions = new LinearLayout(this);
        rightActions.setOrientation(LinearLayout.HORIZONTAL);
        rightActions.setGravity(Gravity.CENTER_VERTICAL);
        rightActions.setClipChildren(false);
        topBar.addView(rightActions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        liveTvBtn = createTopPill("Live TV", v -> openLiveTvHub());
        mirrorBtn = createTopPill("Yansıtma", v -> openMirrorHub());
        storeBtn = createTopPill("Mağaza", v -> openStoreHub());
        remoteBtn = createTopPill("Kumanda", v -> openRemoteQrModal());
        btBtn = createBluetoothPill();
        appsBtn = createTopPill("Uygulamalar", v -> openAppDrawer());
        settingsBtn = createTopPill("Ayarlar", v -> openSettingsHubAt(0));

        mirrorBtn.setVisibility(View.GONE);
        storeBtn.setVisibility(View.GONE);
        rightActions.addView(liveTvBtn, marginRight(dp(8)));
        rightActions.addView(appsBtn, marginRight(dp(8)));
        rightActions.addView(remoteBtn, marginRight(dp(8)));
        rightActions.addView(btBtn, marginRight(dp(8)));
        rightActions.addView(settingsBtn);

        // 2. SCROLLABLE MULTI-RAIL EDITORIAL BODY (Hero -> Favorites -> CODEX LIVE TV
        // -> Quick Tools -> Device Summary)
        homeScrollView = new ScrollView(this);
        homeScrollView.setVerticalScrollBarEnabled(false);
        homeScrollView.setClipChildren(true);
        homeScrollView.setClipToPadding(true);
        homeScrollView.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRect(0, 0, view.getWidth(), view.getHeight());
            }
        });
        homeScrollView.setClipToOutline(true);
        homeScrollView.setSmoothScrollingEnabled(true);
        LinearLayout.LayoutParams hsvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        mainCol.addView(homeScrollView, hsvLp);

        homeScrollBody = new LinearLayout(this);
        homeScrollBody.setOrientation(LinearLayout.VERTICAL);
        homeScrollBody.setPadding(dp(38), dp(14), dp(38), dp(32));
        homeScrollBody.setClipChildren(false);
        homeScrollBody.setClipToPadding(false);
        homeScrollView.addView(homeScrollBody, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2A. WIDESCREEN BORDERLESS CINEMA HERO STAGE
        LinearLayout heroRow = new LinearLayout(this);
        homeHeroSection = heroRow;
        heroRow.setOrientation(LinearLayout.HORIZONTAL);
        heroRow.setGravity(Gravity.CENTER_VERTICAL);
        heroRow.setClipChildren(false);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(164));
        heroLp.bottomMargin = dp(20);
        homeScrollBody.addView(heroRow, heroLp);

        LinearLayout clockCol = new LinearLayout(this);
        clockCol.setOrientation(LinearLayout.VERTICAL);
        clockCol.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams clockColLp = new LinearLayout.LayoutParams(dp(256),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        clockColLp.rightMargin = dp(20);
        heroRow.addView(clockCol, clockColLp);

        LinearLayout timeLine = new LinearLayout(this);
        timeLine.setOrientation(LinearLayout.HORIZONTAL);
        timeLine.setGravity(Gravity.BOTTOM);
        clockCol.addView(timeLine);

        clockView = new TextView(this);
        clockView.setText("00:00");
        clockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 64f);
        clockView.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        clockView.setLetterSpacing(-0.04f);
        clockView.setIncludeFontPadding(false);
        timeLine.addView(clockView);

        secondsView = new TextView(this);
        secondsView.setText(":00");
        secondsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        secondsView.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        secLp.leftMargin = dp(4);
        secLp.bottomMargin = dp(9);
        timeLine.addView(secondsView, secLp);

        dateView = new TextView(this);
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        dateView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        dateView.setLetterSpacing(0.20f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(6);
        clockCol.addView(dateView, dLp);

        secondsBar = new SecondsBarView(this);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(dp(168), dp(4));
        sbLp.topMargin = dp(7);
        clockCol.addView(secondsBar, sbLp);

        weatherPill = new TextView(this);
        weatherPill.setText("CODEX TV  •  Canlı TV & Medya");
        weatherPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        weatherPill.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        weatherPill.setPadding(0, dp(2), 0, dp(2));
        LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wLp.topMargin = dp(7);
        clockCol.addView(weatherPill, wLp);

        miniQrCard = buildMiniQrCard();
        LinearLayout.LayoutParams qrLp = new LinearLayout.LayoutParams(dp(122), dp(122));
        qrLp.rightMargin = dp(18);
        heroRow.addView(miniQrCard, qrLp);

        spotlightCard = new SpotlightCardView(this);
        spotlightCard.setOnClickListener(v -> {
            if (focusedApp != null)
                launchApp(focusedApp);
        });
        heroRow.addView(spotlightCard, new LinearLayout.LayoutParams(0, dp(158), 1f));

        // 2B. RAIL 1 — FAVORİLER (App Dock Wrapped cleanly for Home Reordering)
        homeFavSection = new LinearLayout(this);
        homeFavSection.setOrientation(LinearLayout.VERTICAL);
        homeFavSection.setClipChildren(false);
        homeFavSection.setClipToPadding(false);
        homeScrollBody.addView(homeFavSection, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout dockHeader = new LinearLayout(this);
        dockHeader.setOrientation(LinearLayout.HORIZONTAL);
        dockHeader.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams dhLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dhLp.topMargin = dp(2);
        dhLp.bottomMargin = dp(2);
        homeFavSection.addView(dockHeader, dhLp);

        favDot = new View(this);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(6), dp(6));
        dotLp.rightMargin = dp(8);
        dockHeader.addView(favDot, dotLp);

        favTitleView = new TextView(this);
        favTitleView.setText("FAVORİLER");
        favTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        favTitleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        favTitleView.setLetterSpacing(0.20f);
        dockHeader.addView(favTitleView);

        favCountView = new TextView(this);
        favCountView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        LinearLayout.LayoutParams fcLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        fcLp.leftMargin = dp(10);
        dockHeader.addView(favCountView, fcLp);

        dockHintView = new TextView(this);
        dockHintView.setText("OK: Başlat   •   Uzun OK: Düzenle   •   ▼ Kanallar & Araçlar");
        dockHintView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        dockHintView.setTextColor(0xFF6F737C);
        dockHeader.addView(dockHintView);

        favScrollView = new HorizontalScrollView(this);
        favScrollView.setHorizontalScrollBarEnabled(false);
        favScrollView.setClipChildren(false);
        favScrollView.setClipToPadding(false);
        favScrollView.setPadding(dp(8), dp(6), dp(12), dp(6));
        homeFavSection.addView(favScrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(138)));

        favContainer = new LinearLayout(this);
        favContainer.setOrientation(LinearLayout.HORIZONTAL);
        favContainer.setGravity(Gravity.CENTER_VERTICAL);
        favContainer.setClipChildren(false);
        favContainer.setClipToPadding(false);
        favScrollView.addView(favContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        dockDotsContainer = new LinearLayout(this);
        dockDotsContainer.setOrientation(LinearLayout.HORIZONTAL);
        dockDotsContainer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dotsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(8));
        dotsLp.topMargin = dp(2);
        dotsLp.bottomMargin = dp(6);
        homeFavSection.addView(dockDotsContainer, dotsLp);

        // 2C-1. RAIL — YOUTUBE • TRENDLER (Horizontal Live Thumbnail Videos Strip)
        homeYtSection = new LinearLayout(this);
        homeYtSection.setOrientation(LinearLayout.VERTICAL);
        homeYtSection.setClipChildren(false);
        homeYtSection.setClipToPadding(false);
        LinearLayout.LayoutParams ytSecLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ytSecLp.bottomMargin = dp(18);
        homeScrollBody.addView(homeYtSection, ytSecLp);

        LinearLayout ytHdr = new LinearLayout(this);
        ytHdr.setOrientation(LinearLayout.HORIZONTAL);
        ytHdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams yhLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        yhLp.bottomMargin = dp(6);
        homeYtSection.addView(ytHdr, yhLp);

        homeYtDot = new View(this);
        LinearLayout.LayoutParams ydLp = new LinearLayout.LayoutParams(dp(6), dp(6));
        ydLp.rightMargin = dp(8);
        ytHdr.addView(homeYtDot, ydLp);

        homeYtTitle = new TextView(this);
        homeYtTitle.setText("YOUTUBE  •  TRENDLER");
        homeYtTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        homeYtTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        homeYtTitle.setLetterSpacing(0.20f);
        ytHdr.addView(homeYtTitle);

        homeYtMeta = new TextView(this);
        homeYtMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        LinearLayout.LayoutParams ymLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ymLp.leftMargin = dp(10);
        ytHdr.addView(homeYtMeta, ymLp);

        homeYtHint = new TextView(this);
        homeYtHint.setText("OK: YouTube'da Aç");
        homeYtHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        homeYtHint.setTextColor(0xFF6F737C);
        ytHdr.addView(homeYtHint);

        homeYtScroll = new HorizontalScrollView(this);
        homeYtScroll.setHorizontalScrollBarEnabled(false);
        homeYtScroll.setClipChildren(false);
        homeYtScroll.setClipToPadding(false);
        homeYtScroll.setPadding(dp(4), dp(4), dp(8), dp(6));
        homeYtSection.addView(homeYtScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        homeYtContainer = new LinearLayout(this);
        homeYtContainer.setOrientation(LinearLayout.HORIZONTAL);
        homeYtContainer.setGravity(Gravity.CENTER_VERTICAL);
        homeYtContainer.setClipChildren(false);
        homeYtScroll.addView(homeYtContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2C-2. RAIL — YAYIN PLATFORMLARI (Apple TV, Netflix, HBO, Prime, PuhuTV...
        // User-Customizable!)
        homePlatformsSection = new LinearLayout(this);
        homePlatformsSection.setOrientation(LinearLayout.VERTICAL);
        homePlatformsSection.setClipChildren(false);
        homePlatformsSection.setClipToPadding(false);
        LinearLayout.LayoutParams pfSecLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pfSecLp.bottomMargin = dp(18);
        homeScrollBody.addView(homePlatformsSection, pfSecLp);

        LinearLayout pfHdr = new LinearLayout(this);
        pfHdr.setOrientation(LinearLayout.HORIZONTAL);
        pfHdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams phLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        phLp.bottomMargin = dp(6);
        homePlatformsSection.addView(pfHdr, phLp);

        homePlatformsDot = new View(this);
        LinearLayout.LayoutParams pdLp = new LinearLayout.LayoutParams(dp(6), dp(6));
        pdLp.rightMargin = dp(8);
        pfHdr.addView(homePlatformsDot, pdLp);

        homePlatformsTitle = new TextView(this);
        homePlatformsTitle.setText("YAYIN PLATFORMLARI");
        homePlatformsTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        homePlatformsTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        homePlatformsTitle.setLetterSpacing(0.20f);
        pfHdr.addView(homePlatformsTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        homePlatformsHint = new TextView(this);
        homePlatformsHint.setText("OK: Başlat  •  Uzun OK / Menü: Uygulamayı Değiştir  •  + Alan Ekle");
        homePlatformsHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        homePlatformsHint.setTextColor(0xFF6F737C);
        pfHdr.addView(homePlatformsHint);

        homePlatformsScroll = new HorizontalScrollView(this);
        homePlatformsScroll.setHorizontalScrollBarEnabled(false);
        homePlatformsScroll.setClipChildren(false);
        homePlatformsScroll.setClipToPadding(false);
        homePlatformsScroll.setPadding(dp(4), dp(4), dp(8), dp(6));
        homePlatformsSection.addView(homePlatformsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        homePlatformsContainer = new LinearLayout(this);
        homePlatformsContainer.setOrientation(LinearLayout.HORIZONTAL);
        homePlatformsContainer.setGravity(Gravity.CENTER_VERTICAL);
        homePlatformsContainer.setClipChildren(false);
        homePlatformsScroll.addView(homePlatformsContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2C-3. RAIL — CODEX LIVE TV (Localized Side-by-Side Live Channel Strip!)
        homeLiveTvSection = new LinearLayout(this);
        homeLiveTvSection.setOrientation(LinearLayout.VERTICAL);
        homeLiveTvSection.setClipChildren(false);
        homeLiveTvSection.setClipToPadding(false);
        LinearLayout.LayoutParams tvSecLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tvSecLp.bottomMargin = dp(18);
        homeScrollBody.addView(homeLiveTvSection, tvSecLp);

        LinearLayout tvHdr = new LinearLayout(this);
        tvHdr.setOrientation(LinearLayout.HORIZONTAL);
        tvHdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams thLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        thLp.bottomMargin = dp(6);
        homeLiveTvSection.addView(tvHdr, thLp);

        homeLiveTvDot = new View(this);
        LinearLayout.LayoutParams tdLp = new LinearLayout.LayoutParams(dp(6), dp(6));
        tdLp.rightMargin = dp(8);
        tvHdr.addView(homeLiveTvDot, tdLp);

        homeLiveTvTitle = new TextView(this);
        homeLiveTvTitle.setText("CODEX LIVE TV");
        homeLiveTvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        homeLiveTvTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        homeLiveTvTitle.setLetterSpacing(0.20f);
        tvHdr.addView(homeLiveTvTitle);

        homeLiveTvMeta = new TextView(this);
        homeLiveTvMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        LinearLayout.LayoutParams tmLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tmLp.leftMargin = dp(10);
        tvHdr.addView(homeLiveTvMeta, tmLp);

        homeLiveTvHint = new TextView(this);
        homeLiveTvHint.setText("OK: 1440p / 1080p İzle");
        homeLiveTvHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        homeLiveTvHint.setTextColor(0xFF6F737C);
        tvHdr.addView(homeLiveTvHint);

        homeLiveTvScroll = new HorizontalScrollView(this);
        homeLiveTvScroll.setHorizontalScrollBarEnabled(false);
        homeLiveTvScroll.setClipChildren(false);
        homeLiveTvScroll.setClipToPadding(false);
        homeLiveTvScroll.setPadding(dp(4), dp(4), dp(8), dp(6));
        homeLiveTvSection.addView(homeLiveTvScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        homeLiveTvContainer = new LinearLayout(this);
        homeLiveTvContainer.setOrientation(LinearLayout.HORIZONTAL);
        homeLiveTvContainer.setGravity(Gravity.CENTER_VERTICAL);
        homeLiveTvContainer.setClipChildren(false);
        homeLiveTvScroll.addView(homeLiveTvContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2C-4. RAIL — KİŞİSEL ALANLARIM (User-Fillable Empty/Assigned Custom App
        // Slots)
        homePersonalSection = new LinearLayout(this);
        homePersonalSection.setOrientation(LinearLayout.VERTICAL);
        homePersonalSection.setClipChildren(false);
        homePersonalSection.setClipToPadding(false);
        LinearLayout.LayoutParams psSecLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        psSecLp.bottomMargin = dp(18);
        homeScrollBody.addView(homePersonalSection, psSecLp);

        LinearLayout psHdr = new LinearLayout(this);
        psHdr.setOrientation(LinearLayout.HORIZONTAL);
        psHdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams pshLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pshLp.bottomMargin = dp(6);
        homePersonalSection.addView(psHdr, pshLp);

        homePersonalDot = new View(this);
        LinearLayout.LayoutParams psdLp = new LinearLayout.LayoutParams(dp(6), dp(6));
        psdLp.rightMargin = dp(8);
        psHdr.addView(homePersonalDot, psdLp);

        homePersonalTitle = new TextView(this);
        homePersonalTitle.setText("KİŞİSEL ALANLARIM");
        homePersonalTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        homePersonalTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        homePersonalTitle.setLetterSpacing(0.20f);
        psHdr.addView(homePersonalTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        homePersonalHint = new TextView(this);
        homePersonalHint.setText("OK: Aç / Boş Kutuya Uygulama Ata  •  Uzun OK: Düzenle");
        homePersonalHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        homePersonalHint.setTextColor(0xFF6F737C);
        psHdr.addView(homePersonalHint);

        homePersonalScroll = new HorizontalScrollView(this);
        homePersonalScroll.setHorizontalScrollBarEnabled(false);
        homePersonalScroll.setClipChildren(false);
        homePersonalScroll.setClipToPadding(false);
        homePersonalScroll.setPadding(dp(4), dp(4), dp(8), dp(6));
        homePersonalSection.addView(homePersonalScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        homePersonalContainer = new LinearLayout(this);
        homePersonalContainer.setOrientation(LinearLayout.HORIZONTAL);
        homePersonalContainer.setGravity(Gravity.CENTER_VERTICAL);
        homePersonalContainer.setClipChildren(false);
        homePersonalScroll.addView(homePersonalContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2C-5. RAIL — USB MEDYA & APK DOSYALARI
        homeUsbSection = new LinearLayout(this);
        homeUsbSection.setOrientation(LinearLayout.VERTICAL);
        homeUsbSection.setClipChildren(false);
        homeUsbSection.setClipToPadding(false);
        LinearLayout.LayoutParams usbSecLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        usbSecLp.bottomMargin = dp(18);
        homeScrollBody.addView(homeUsbSection, usbSecLp);

        LinearLayout usbHdr = new LinearLayout(this);
        usbHdr.setOrientation(LinearLayout.HORIZONTAL);
        usbHdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams ushLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ushLp.bottomMargin = dp(6);
        homeUsbSection.addView(usbHdr, ushLp);

        homeUsbDot = new View(this);
        LinearLayout.LayoutParams udLp = new LinearLayout.LayoutParams(dp(6), dp(6));
        udLp.rightMargin = dp(8);
        usbHdr.addView(homeUsbDot, udLp);

        homeUsbTitle = new TextView(this);
        homeUsbTitle.setText("USB  •  MEDYA VE DOSYALAR");
        homeUsbTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        homeUsbTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        homeUsbTitle.setLetterSpacing(0.20f);
        usbHdr.addView(homeUsbTitle);

        homeUsbMeta = new TextView(this);
        homeUsbMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        LinearLayout.LayoutParams umLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        umLp.leftMargin = dp(10);
        usbHdr.addView(homeUsbMeta, umLp);

        homeUsbHint = new TextView(this);
        homeUsbHint.setText("OK: Film Oynat / APK Kur  •  Uzun OK: Duvar Kağıdına Ekle");
        homeUsbHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        homeUsbHint.setTextColor(0xFF6F737C);
        usbHdr.addView(homeUsbHint);

        homeUsbScroll = new HorizontalScrollView(this);
        homeUsbScroll.setHorizontalScrollBarEnabled(false);
        homeUsbScroll.setClipChildren(false);
        homeUsbScroll.setClipToPadding(false);
        homeUsbScroll.setPadding(dp(4), dp(4), dp(8), dp(6));
        homeUsbSection.addView(homeUsbScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        homeUsbContainer = new LinearLayout(this);
        homeUsbContainer.setOrientation(LinearLayout.HORIZONTAL);
        homeUsbContainer.setGravity(Gravity.CENTER_VERTICAL);
        homeUsbContainer.setClipChildren(false);
        homeUsbScroll.addView(homeUsbContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2D. RAIL 3 — HIZLI ARAÇLAR VE KONTROL (Quick Widgets & Shortcuts)
        homeToolsSection = new LinearLayout(this);
        homeToolsSection.setOrientation(LinearLayout.VERTICAL);
        homeToolsSection.setClipChildren(false);
        LinearLayout.LayoutParams toolSecLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        toolSecLp.bottomMargin = dp(18);
        homeScrollBody.addView(homeToolsSection, toolSecLp);

        LinearLayout toolHdr = new LinearLayout(this);
        toolHdr.setOrientation(LinearLayout.HORIZONTAL);
        toolHdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams toLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        toLp.bottomMargin = dp(6);
        homeToolsSection.addView(toolHdr, toLp);

        homeToolsDot = new View(this);
        LinearLayout.LayoutParams todLp = new LinearLayout.LayoutParams(dp(6), dp(6));
        todLp.rightMargin = dp(8);
        toolHdr.addView(homeToolsDot, todLp);

        homeToolsTitle = new TextView(this);
        homeToolsTitle.setText("HIZLI ARAÇLAR VE KONTROL");
        homeToolsTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        homeToolsTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        homeToolsTitle.setLetterSpacing(0.20f);
        toolHdr.addView(homeToolsTitle);

        homeToolsScroll = new HorizontalScrollView(this);
        homeToolsScroll.setHorizontalScrollBarEnabled(false);
        homeToolsScroll.setClipChildren(false);
        homeToolsScroll.setPadding(dp(4), dp(4), dp(8), dp(6));
        homeToolsSection.addView(homeToolsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        homeToolsContainer = new LinearLayout(this);
        homeToolsContainer.setOrientation(LinearLayout.HORIZONTAL);
        homeToolsContainer.setGravity(Gravity.CENTER_VERTICAL);
        homeToolsScroll.addView(homeToolsContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2E. RAIL 4 — CİHAZ VE SİSTEM ÖZETİ (4-Column Live Hardware Strip)
        homeDeviceSection = new LinearLayout(this);
        homeDeviceSection.setOrientation(LinearLayout.VERTICAL);
        homeDeviceSection.setClipChildren(false);
        homeScrollBody.addView(homeDeviceSection, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout devHdr = new LinearLayout(this);
        devHdr.setOrientation(LinearLayout.HORIZONTAL);
        devHdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams devHLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        devHLp.bottomMargin = dp(6);
        homeDeviceSection.addView(devHdr, devHLp);

        homeDeviceDot = new View(this);
        LinearLayout.LayoutParams ddLp = new LinearLayout.LayoutParams(dp(6), dp(6));
        ddLp.rightMargin = dp(8);
        devHdr.addView(homeDeviceDot, ddLp);

        homeDeviceTitle = new TextView(this);
        homeDeviceTitle.setText("CİHAZ VE SİSTEM ÖZETİ");
        homeDeviceTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        homeDeviceTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        homeDeviceTitle.setLetterSpacing(0.20f);
        devHdr.addView(homeDeviceTitle);

        homeDeviceRow = new LinearLayout(this);
        homeDeviceRow.setOrientation(LinearLayout.HORIZONTAL);
        homeDeviceRow.setClipChildren(false);
        homeDeviceSection.addView(homeDeviceRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 4. ALL FOCUS-TRAPPED OVERLAYS
        buildAppDrawerOverlay();
        buildBluetoothOverlay();
        buildRemoteQrOverlay();
        buildLiveTvOverlay();
        buildMirrorOverlay();
        buildStoreOverlay();
        buildSettingsOverlay();
        buildActionModalOverlay();
        buildSlotPickerOverlay();

        bootSplashView = new CodexBootSplashView(this);
        rootFrame.addView(bootSplashView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // ==================== MINI QR WIDGET ====================

    private LinearLayout buildMiniQrCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(8), dp(8), dp(8), dp(8));
        card.setFocusable(true);
        card.setClickable(true);
        styleMiniQrCard(card, false);

        FrameLayout qrFrame = new FrameLayout(this);
        GradientDrawable qBg = new GradientDrawable();
        qBg.setColor(0xFFF6F5F0);
        qBg.setCornerRadius(dp(12));
        qrFrame.setBackground(qBg);
        qrFrame.setPadding(dp(4), dp(4), dp(4), dp(4));

        miniQrImage = new ImageView(this);
        miniQrImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrFrame.addView(miniQrImage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        card.addView(qrFrame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        card.setOnFocusChangeListener((v, hasFocus) -> {
            styleMiniQrCard(card, hasFocus);
            card.animate().scaleX(hasFocus ? 1.05f : 1.0f).scaleY(hasFocus ? 1.05f : 1.0f).setDuration(140).start();
        });
        card.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        card.setOnClickListener(v -> openRemoteQrModal());
        return card;
    }

    private void styleMiniQrCard(LinearLayout card, boolean focused) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        if (focused) {
            bg.setColor(currentTheme.cardSurfaceFocused);
            bg.setStroke(dp(2), currentTheme.focusStroke);
        } else {
            bg.setColor(currentTheme.cardSurface);
            bg.setStroke(dp(1), currentTheme.borderHairline);
        }
        card.setBackground(bg);
    }

    // ==================== LIVE TV HUB (ÜLKE ÜLKE ÜCRETSİZ TV'LER)
    // ====================

    private void buildLiveTvOverlay() {
        liveTvOverlay = new FrameLayout(this);
        liveTvOverlay.setBackgroundColor(0xFF0C0D10);
        liveTvOverlay.setVisibility(View.GONE);
        liveTvOverlay.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        liveTvOverlay.setClickable(true);
        rootFrame.addView(liveTvOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(34), dp(22), dp(34), dp(18));
        liveTvOverlay.addView(wrap, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Header: CODEX LIVE TV Brand + Resume Last Watched + Close
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.bottomMargin = dp(12);
        wrap.addView(hdr, hLp);

        tvBrandLogo = new CodexLogoView(this);
        LinearLayout.LayoutParams tblLp = new LinearLayout.LayoutParams(dp(26), dp(26));
        tblLp.rightMargin = dp(10);
        hdr.addView(tvBrandLogo, tblLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        hdr.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout nameLine = new LinearLayout(this);
        nameLine.setOrientation(LinearLayout.HORIZONTAL);
        nameLine.setGravity(Gravity.CENTER_VERTICAL);
        titleCol.addView(nameLine);

        TextView title = new TextView(this);
        title.setText("CODEX");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(0.20f);
        title.setTextColor(0xFFF3F1EC);
        nameLine.addView(title);

        tvLiveBadge = new TextView(this);
        tvLiveBadge.setText("LIVE TV");
        tvLiveBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        tvLiveBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tvLiveBadge.setLetterSpacing(0.14f);
        tvLiveBadge.setPadding(dp(7), dp(2.5f), dp(7), dp(2.5f));
        LinearLayout.LayoutParams lbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lbLp.leftMargin = dp(8);
        nameLine.addView(tvLiveBadge, lbLp);

        tvHeaderMeta = new TextView(this);
        tvHeaderMeta.setText("Ülke seçin ve kanala basarak tam ekran izleyin  •  Uzun OK: Favori");
        tvHeaderMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tvHeaderMeta.setTextColor(0xFF8E929B);
        titleCol.addView(tvHeaderMeta);

        tvResumeBtn = createModalBtn("▸  Son İzlenen", v -> resumeLastWatchedChannel());
        tvResumeBtn.setVisibility(View.GONE);
        hdr.addView(tvResumeBtn, marginRight(dp(8)));

        tvCloseBtn = createModalBtn("✕  Kapat", v -> closeActiveOverlay());
        hdr.addView(tvCloseBtn);

        // Category Filter Row
        tvCatBar = new LinearLayout(this);
        tvCatBar.setOrientation(LinearLayout.HORIZONTAL);
        tvCatBar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams catLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        catLp.bottomMargin = dp(12);
        wrap.addView(tvCatBar, catLp);

        String[] cats = new String[] { "Tümü", "Haber", "Genel", "Spor", "Belgesel", "Eğlence", "Müzik", "Çocuk" };
        for (String cat : cats) {
            TextView pill = createModalBtn(cat, v -> {
                selectedTvCategory = cat;
                renderFilteredChannels(false);
            });
            pill.setPadding(dp(12), dp(6), dp(12), dp(6));
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            tvCatBar.addView(pill, marginRight(dp(7)));
        }

        // Body: Left Country Rail + Right Channel Grid
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        wrap.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        ScrollView countryScroll = new ScrollView(this);
        countryScroll.setVerticalScrollBarEnabled(false);
        tvCountryList = new LinearLayout(this);
        tvCountryList.setOrientation(LinearLayout.VERTICAL);
        tvCountryList.setPadding(0, 0, dp(12), dp(16));
        countryScroll.addView(tvCountryList, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(countryScroll, new LinearLayout.LayoutParams(dp(188), ViewGroup.LayoutParams.MATCH_PARENT));

        countryButtons.clear();
        for (LiveTvRepository.Country c : LiveTvRepository.COUNTRIES) {
            TextView cb = createCountryRowButton(c);
            tvCountryList.addView(cb);
            countryButtons.add(cb);
        }

        ScrollView chanScroll = new ScrollView(this);
        chanScroll.setVerticalScrollBarEnabled(false);
        tvChannelGrid = new LinearLayout(this);
        tvChannelGrid.setOrientation(LinearLayout.VERTICAL);
        tvChannelGrid.setPadding(dp(6), 0, dp(4), dp(20));
        chanScroll.addView(tvChannelGrid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(chanScroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
    }

    private TextView createCountryRowButton(LiveTvRepository.Country country) {
        TextView tv = new TextView(this);
        tv.setText(country.tag + "   " + CodexI18n.countryName(this, country.code));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setPadding(dp(12), dp(10), dp(12), dp(10));
        tv.setFocusable(true);
        tv.setClickable(true);
        tv.setTag(country.code);
        styleCountryButton(tv, false, country.code.equals(selectedCountry.code));

        tv.setOnFocusChangeListener((v, f) -> styleCountryButton(tv, f, country.code.equals(selectedCountry.code)));
        tv.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        tv.setOnClickListener(v -> selectCountryAndLoad(country));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private void styleCountryButton(TextView tv, boolean focused, boolean selected) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(8));
        if (focused) {
            bg.setColor(currentTheme.focusStroke);
            tv.setTextColor(0xFF0E0F11);
        } else if (selected) {
            bg.setColor(currentTheme.cardSurfaceFocused);
            bg.setStroke(dp(1.2f), currentTheme.primaryAccent);
            tv.setTextColor(currentTheme.textPrimary);
        } else {
            bg.setColor(currentTheme.cardSurface);
            bg.setStroke(dp(1), currentTheme.borderHairline);
            tv.setTextColor(currentTheme.textSecondary);
        }
        tv.setBackground(bg);
    }

    private void openLiveTvHub() {
        selectedTvCategory = "Tümü";
        liveTvOverlay.setBackgroundColor(currentTheme.bgBase);
        tvBrandLogo.setColors(currentTheme.primaryAccent, currentTheme.textPrimary);
        GradientDrawable lbBg = new GradientDrawable();
        lbBg.setColor(currentTheme.primaryAccent);
        lbBg.setCornerRadius(dp(4));
        tvLiveBadge.setBackground(lbBg);
        tvLiveBadge.setTextColor(ColorExtractor.contrastTextColor(currentTheme.primaryAccent));
        updateResumeChannelBtn();
        View initialFocus = tvCloseBtn;
        for (TextView cb : countryButtons) {
            if (selectedCountry.code.equals(cb.getTag())) {
                initialFocus = cb;
                break;
            }
        }
        if (initialFocus == tvCloseBtn && countryButtons.size() > 1)
            initialFocus = countryButtons.get(1);
        showOverlay(liveTvOverlay, initialFocus);
        selectCountryAndLoad(selectedCountry);
    }

    private void updateResumeChannelBtn() {
        LiveTvRepository.Channel last = LiveTvRepository.getLastWatched(this);
        if (last != null) {
            tvResumeBtn.setText("▸  " + last.name);
            tvResumeBtn.setVisibility(View.VISIBLE);
        } else {
            tvResumeBtn.setVisibility(View.GONE);
        }
    }

    private void resumeLastWatchedChannel() {
        LiveTvRepository.Channel last = LiveTvRepository.getLastWatched(this);
        if (last == null)
            return;
        int matchIdx = -1;
        for (int i = 0; i < currentCountryChannels.size(); i++) {
            if (last.streamUrl.equals(currentCountryChannels.get(i).streamUrl)) {
                matchIdx = i;
                break;
            }
        }
        if (matchIdx >= 0) {
            TvPlayerActivity.launch(this, currentCountryChannels, matchIdx);
        } else {
            List<LiveTvRepository.Channel> single = new ArrayList<>();
            single.add(last);
            TvPlayerActivity.launch(this, single, 0);
        }
    }

    private void selectCountryAndLoad(LiveTvRepository.Country country) {
        selectedCountry = country;
        selectedTvCategory = "Tümü";
        for (TextView cb : countryButtons) {
            boolean isSel = country.code.equals(cb.getTag());
            styleCountryButton(cb, cb.hasFocus(), isSel);
        }

        tvHeaderMeta.setText(country.name + " kanalları yükleniyor…");
        tvChannelGrid.removeAllViews();
        TextView loading = new TextView(this);
        loading.setText("Açık yayın listesi alınıyor…");
        loading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        loading.setTextColor(0xFF8E929B);
        loading.setPadding(dp(10), dp(20), dp(10), dp(20));
        tvChannelGrid.addView(loading);

        LiveTvRepository.fetchCountryAsync(this, country, (channels, err) -> handler.post(() -> {
            if (!country.code.equals(selectedCountry.code))
                return;
            currentCountryChannels = channels;
            if (err != null && channels.isEmpty()) {
                tvHeaderMeta.setText(err);
                tvChannelGrid.removeAllViews();
                TextView et = new TextView(this);
                et.setText(err);
                et.setTextColor(0xFFE05A2B);
                et.setPadding(dp(10), dp(16), dp(10), dp(16));
                tvChannelGrid.addView(et);
                return;
            }
            renderFilteredChannels(false);
        }));
    }

    private void renderFilteredChannels(boolean focusFirst) {
        tvChannelGrid.removeAllViews();
        List<LiveTvRepository.Channel> filtered = new ArrayList<>();
        for (LiveTvRepository.Channel ch : currentCountryChannels) {
            if ("Tümü".equals(selectedTvCategory) || ch.category.equalsIgnoreCase(selectedTvCategory)) {
                filtered.add(ch);
            }
        }

        tvHeaderMeta.setText(
                CodexI18n.countryName(this, selectedCountry.code) + "  •  " + filtered.size() + " "
                        + CodexI18n.s(this, "channel_unit") + " (" + CodexI18n.categoryLabel(this, selectedTvCategory)
                        + ")");

        if (filtered.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("fav".equals(selectedCountry.code)
                    ? "Henüz favori kanal eklemediniz. İzlerken ▶ Sağ tuşuna veya listede kanala uzun OK basarak ekleyebilirsiniz."
                    : "Bu kategoride açık yayın kanalı bulunamadı.");
            empty.setTextColor(0xFF8E929B);
            empty.setPadding(dp(10), dp(20), dp(10), dp(20));
            tvChannelGrid.addView(empty);
            return;
        }

        int cols = 3;
        int limit = Math.min(filtered.size(), 90);
        LinearLayout row = null;
        View firstCard = null;

        for (int i = 0; i < limit; i++) {
            if (i % cols == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(8);
                tvChannelGrid.addView(row, rLp);
            }
            final int chIndex = i;
            LiveTvRepository.Channel ch = filtered.get(i);
            LinearLayout card = buildChannelCard(ch, i + 1, v -> TvPlayerActivity.launch(this, filtered, chIndex));
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % cols < cols - 1)
                cLp.rightMargin = dp(8);
            row.addView(card, cLp);
            if (firstCard == null)
                firstCard = card;
        }
        // Fill empty cells in last row so weights align evenly
        int rem = limit % cols;
        if (rem != 0 && row != null) {
            for (int k = rem; k < cols; k++) {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1f));
            }
        }
        if (focusFirst && firstCard != null)
            firstCard.requestFocus();
    }

    private LinearLayout buildChannelCard(LiveTvRepository.Channel ch, int num, View.OnClickListener click) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(13), dp(11), dp(13), dp(11));
        card.setFocusable(true);
        card.setClickable(true);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(top);

        TextView numTv = new TextView(this);
        numTv.setText(String.format(Locale.US, "%02d", num));
        numTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        numTv.setTypeface(Typeface.create("monospace", Typeface.BOLD));
        numTv.setTextColor(currentTheme.primaryAccent);
        top.addView(numTv, marginRight(dp(8)));

        TextView catTv = new TextView(this);
        catTv.setText(CodexI18n.categoryLabel(this, ch.category).toUpperCase(CodexI18n.getActiveLocale(this)));
        catTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        catTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        catTv.setLetterSpacing(0.12f);
        catTv.setTextColor(0xFF8E929B);
        top.addView(catTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        String qBadge = ch.getQualityBadge();
        final TextView qTv = qBadge.isEmpty() ? null : new TextView(this);
        if (qTv != null) {
            qTv.setText(qBadge);
            qTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
            qTv.setTypeface(Typeface.create("monospace", Typeface.BOLD));
            qTv.setTextColor(ch.reportedHeight >= 1350 ? currentTheme.primaryAccent : 0xFFAEB4C0);
            top.addView(qTv);
        }

        boolean isFav = LiveTvRepository.isFavorite(this, ch.streamUrl);
        TextView nameTv = new TextView(this);
        nameTv.setText((isFav ? "★ " : "") + ch.name);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        nameTv.setTextColor(currentTheme.textPrimary);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nLp.topMargin = dp(5);
        card.addView(nameTv, nLp);

        styleSurfaceCard(card, false);
        card.setOnFocusChangeListener((v, f) -> {
            styleSurfaceCard(card, f);
            nameTv.setTextColor(f ? 0xFF0E0F11 : currentTheme.textPrimary);
            catTv.setTextColor(f ? 0xFF3A3D45 : currentTheme.textSecondary);
            if (qTv != null)
                qTv.setTextColor(
                        f ? 0xFF0E0F11 : (ch.reportedHeight >= 1350 ? currentTheme.primaryAccent : 0xFFAEB4C0));
        });
        card.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        card.setOnClickListener(click);
        card.setOnLongClickListener(v -> {
            boolean added = LiveTvRepository.toggleFavorite(this, ch);
            nameTv.setText((added ? "★ " : "") + ch.name);
            Toast.makeText(this,
                    added ? ("★ " + ch.name + " favorilere eklendi") : (ch.name + " favorilerden çıkarıldı"),
                    Toast.LENGTH_SHORT).show();
            if ("fav".equals(selectedCountry.code))
                selectCountryAndLoad(selectedCountry);
            return true;
        });
        return card;
    }

    // ==================== SCREEN MIRRORING HUB (ANDROID CAST & iOS AIRPLAY 2)
    // ====================

    private void buildMirrorOverlay() {
        mirrorOverlay = new FrameLayout(this);
        mirrorOverlay.setBackgroundColor(0xFF0C0D10);
        mirrorOverlay.setVisibility(View.GONE);
        mirrorOverlay.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        mirrorOverlay.setClickable(true);
        rootFrame.addView(mirrorOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(36), dp(24), dp(36), dp(20));
        mirrorOverlay.addView(wrap, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Header
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.bottomMargin = dp(18);
        wrap.addView(hdr, hLp);

        LinearLayout tCol = new LinearLayout(this);
        tCol.setOrientation(LinearLayout.VERTICAL);
        hdr.addView(tCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText("CODEX TV  •  EKRAN YANSITMA");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(0.14f);
        title.setTextColor(0xFFF3F1EC);
        tCol.addView(title);

        TextView sub = new TextView(this);
        sub.setText(
                "Reklamsız, gecikmesiz Full HD 1080p60 ekran yansıtma — telefona uygulama kurmadan CODEX TV'yi seçin.");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        sub.setTextColor(0xFF8E929B);
        tCol.addView(sub);

        mirrorNameChip = new TextView(this);
        mirrorNameChip.setText("Ağ Adı: CODEX TV");
        mirrorNameChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        mirrorNameChip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        mirrorNameChip.setTextColor(0xFFF3F1EC);
        mirrorNameChip.setPadding(dp(12), dp(7), dp(12), dp(7));
        hdr.addView(mirrorNameChip, marginRight(dp(10)));

        mirrorCloseBtn = createModalBtn("✕  Kapat", v -> closeActiveOverlay());
        hdr.addView(mirrorCloseBtn);

        // Two-column CODEX TV Mirroring Cards (Android & iOS/Mac)
        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.HORIZONTAL);
        wrap.addView(cols, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // LEFT CARD: ANDROID -> CODEX TV
        LinearLayout androidCard = makeMirrorPanelCard();
        LinearLayout.LayoutParams acLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        acLp.rightMargin = dp(16);
        cols.addView(androidCard, acLp);

        mirrorAndroidTag = makeTagLabel("CODEX TV  •  ANDROID CİHAZLAR");
        androidCard.addView(mirrorAndroidTag);
        TextView aTitle = makePanelTitle("CODEX TV Yansıtma");
        androidCard.addView(aTitle);

        mirrorAndroidStatus = new TextView(this);
        mirrorAndroidStatus.setText("●  Kontrol ediliyor…");
        mirrorAndroidStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        mirrorAndroidStatus.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams asLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        asLp.topMargin = dp(8);
        asLp.bottomMargin = dp(14);
        androidCard.addView(mirrorAndroidStatus, asLp);

        TextView aSteps = new TextView(this);
        aSteps.setText(
                "1. Telefonunuzu aynı Wi-Fi ağına bağlayın.\n\n"
                        + "2. Bildirim panelinden Yayınla / Ekranı Yansıt menüsünü açın.\n\n"
                        + "3. Listeden CODEX TV'yi seçin — reklamsız, gecikmesiz Full HD ekran ve ses anında TV'ye yansır.");
        aSteps.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        aSteps.setTextColor(0xFFB4B7C0);
        aSteps.setLineSpacing(dp(2.5f), 1f);
        androidCard.addView(aSteps, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView castSettingsBtn = createModalBtn("Durumu Yenile", v -> refreshMirrorStatuses());
        androidCard.addView(castSettingsBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        // RIGHT CARD: iOS / MAC -> CODEX TV
        LinearLayout iosCard = makeMirrorPanelCard();
        cols.addView(iosCard, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        mirrorIosTag = makeTagLabel("CODEX TV  •  iPHONE / iPAD / MAC");
        iosCard.addView(mirrorIosTag);
        TextView iTitle = makePanelTitle("CODEX TV Yansıtma");
        iosCard.addView(iTitle);

        mirrorIosStatus = new TextView(this);
        mirrorIosStatus.setText("●  Kontrol ediliyor…");
        mirrorIosStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        mirrorIosStatus.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams isLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        isLp.topMargin = dp(8);
        isLp.bottomMargin = dp(14);
        iosCard.addView(mirrorIosStatus, isLp);

        TextView iSteps = new TextView(this);
        iSteps.setText(
                "1. iPhone, iPad veya Mac'inizi aynı Wi-Fi ağına bağlayın.\n\n"
                        + "2. Denetim Merkezi'nden Ekran Yansıtma simgesine dokunun.\n\n"
                        + "3. CODEX TV'yi seçin — harici uygulama gerekmeden reklamsız Full HD 60 FPS tam ekran başlar.");
        iSteps.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        iSteps.setTextColor(0xFFB4B7C0);
        iSteps.setLineSpacing(dp(2.5f), 1f);
        iosCard.addView(iSteps, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout iosBtns = new LinearLayout(this);
        iosBtns.setOrientation(LinearLayout.HORIZONTAL);
        iosCard.addView(iosBtns, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        mirrorLaunchAirplayBtn = createModalBtn("CODEX TV Yansıtma Ekranı", v -> launchAirplayReceiver());
        mirrorPinBtn = createModalBtn("CODEX TV PIN Koruması: Kapalı", v -> toggleAirplayPin());
        iosBtns.addView(mirrorLaunchAirplayBtn,
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.05f));
        LinearLayout.LayoutParams pinLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f);
        pinLp.leftMargin = dp(8);
        iosBtns.addView(mirrorPinBtn, pinLp);

        // Footer note
        TextView foot = new TextView(this);
        foot.setText(
                "Kalite Profili: Full HD 1920×1080 • 60 FPS • Düşük Gecikme • Reklamsız. Cihaz yeniden başlasa bile CODEX TV yansıtma arka planda otomatik başlar.");
        foot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        foot.setTextColor(0xFF8E929B);
        foot.setPadding(dp(12), dp(9), dp(12), dp(9));
        GradientDrawable fBg = new GradientDrawable();
        fBg.setColor(0xFF15171B);
        fBg.setStroke(dp(1), 0xFF262930);
        fBg.setCornerRadius(dp(8));
        foot.setBackground(fBg);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = dp(14);
        wrap.addView(foot, fLp);
    }

    private LinearLayout makeMirrorPanelCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(22), dp(20), dp(22), dp(18));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF16181C);
        bg.setStroke(dp(1), 0xFF282B32);
        bg.setCornerRadius(dp(14));
        card.setBackground(bg);
        return card;
    }

    private TextView makeTagLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setLetterSpacing(0.16f);
        tv.setTextColor(0xFFE05A2B);
        return tv;
    }

    private TextView makePanelTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(0xFFF3F1EC);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        tv.setLayoutParams(lp);
        return tv;
    }

    private void openMirrorHub() {
        mirrorOverlay.setBackgroundColor(currentTheme.bgBase);
        String devName = CodexSettingsOverlay.getDeviceDisplayName(this);
        mirrorNameChip.setText("YAYIN ADI: " + devName);
        GradientDrawable ncBg = new GradientDrawable();
        ncBg.setColor(currentTheme.cardSurface);
        ncBg.setStroke(dp(1), currentTheme.primaryAccent);
        ncBg.setCornerRadius(dp(7));
        mirrorNameChip.setBackground(ncBg);
        mirrorAndroidTag.setTextColor(currentTheme.primaryAccent);
        mirrorIosTag.setTextColor(currentTheme.primaryAccent);
        syncMirrorPinState(false);
        showOverlay(mirrorOverlay, mirrorLaunchAirplayBtn);
        refreshMirrorStatuses();
    }

    private void refreshMirrorStatuses() {
        mirrorAndroidStatus.setText("●  Kontrol ediliyor…");
        mirrorAndroidStatus.setTextColor(0xFFD4A359);
        mirrorIosStatus.setText("●  Kontrol ediliyor…");
        mirrorIosStatus.setTextColor(0xFFD4A359);

        Thread t = new Thread(() -> {
            boolean castUp = isLocalPortOpen(8008) || isLocalPortOpen(8009);
            boolean airplayInstalled = isPackageInstalled("io.github.jqssun.airplay");
            boolean airplayUp = isLocalPortOpen(7000);
            String ip = CodexRemoteService.getLocalIpv4Address();
            String ipSuffix = ip != null ? ("  (" + ip + ")") : "";

            handler.post(() -> {
                if (castUp) {
                    mirrorAndroidStatus.setText("●  CODEX TV Aktif  •  Full HD 1080p60" + ipSuffix);
                    mirrorAndroidStatus.setTextColor(0xFF84A98C);
                } else {
                    mirrorAndroidStatus.setText("●  CODEX TV bekleniyor (Wi-Fi kontrol edin)");
                    mirrorAndroidStatus.setTextColor(0xFFE05A2B);
                }

                if (airplayUp) {
                    mirrorIosStatus.setText("●  CODEX TV Aktif  •  Full HD 1080p60 • Düşük Gecikme");
                    mirrorIosStatus.setTextColor(0xFF84A98C);
                    mirrorLaunchAirplayBtn.setText("CODEX TV Yansıtma Ekranı");
                } else if (airplayInstalled) {
                    mirrorIosStatus.setText("●  CODEX TV alıcısı hazır — Başlatmak için basın");
                    mirrorIosStatus.setTextColor(0xFFD4A359);
                    mirrorLaunchAirplayBtn.setText("CODEX TV Alıcıyı Başlat");
                } else {
                    mirrorIosStatus.setText("●  CODEX TV yansıtma modülü kurulu değil (Mağaza'dan kurun)");
                    mirrorIosStatus.setTextColor(0xFFE05A2B);
                    mirrorLaunchAirplayBtn.setText("Mağaza'dan Kur");
                }
            });
        });
        t.setDaemon(true);
        t.start();
    }

    private boolean isLocalPortOpen(int port) {
        java.net.Socket s = null;
        try {
            s = new java.net.Socket();
            s.connect(new java.net.InetSocketAddress("127.0.0.1", port), 350);
            return true;
        } catch (Throwable ignored) {
            return false;
        } finally {
            try {
                if (s != null)
                    s.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private void launchAirplayReceiver() {
        if (!isPackageInstalled("io.github.jqssun.airplay")) {
            openStoreHub();
            return;
        }
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName("io.github.jqssun.airplay", "io.github.jqssun.airplay.MainActivity"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable e) {
            Toast.makeText(this, "CODEX TV yansıtma ekranı açılamadı", Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleAirplayPin() {
        airplayPinEnabled = !airplayPinEnabled;
        prefs.edit().putBoolean(KEY_MIRROR_PIN, airplayPinEnabled).apply();
        syncMirrorPinState(true);
    }

    private void syncMirrorPinState(boolean showToast) {
        if (mirrorPinBtn != null) {
            mirrorPinBtn.setText(airplayPinEnabled ? "CODEX TV PIN Koruması: Açık" : "CODEX TV PIN Koruması: Kapalı");
        }
        try {
            Intent b = new Intent("io.github.jqssun.airplay.SET_SETTING");
            b.setComponent(new ComponentName("io.github.jqssun.airplay", "io.github.jqssun.airplay.SettingsReceiver"));
            b.putExtra("key", "require_pin");
            b.putExtra("value", airplayPinEnabled ? "true" : "false");
            sendBroadcast(b);
            if (showToast) {
                Toast.makeText(this,
                        airplayPinEnabled ? "CODEX TV PIN koruması açıldı" : "CODEX TV PIN koruması kapatıldı",
                        Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
        }
    }

    // ==================== EXTERNAL OPEN-SOURCE APP STORE & APK HUB
    // ====================

    private void buildStoreOverlay() {
        storeOverlay = new FrameLayout(this);
        storeOverlay.setBackgroundColor(0xFF0C0D10);
        storeOverlay.setVisibility(View.GONE);
        storeOverlay.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        storeOverlay.setClickable(true);
        rootFrame.addView(storeOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(34), dp(22), dp(34), dp(18));
        storeOverlay.addView(wrap, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.bottomMargin = dp(10);
        wrap.addView(hdr, hLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        hdr.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText("HARİCİ MAĞAZA  •  BAĞIMSIZ APK KURUCU");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(0.14f);
        title.setTextColor(0xFFF3F1EC);
        titleCol.addView(title);

        TextView sub = new TextView(this);
        sub.setText(
                "Play Store'a bağlı kalmadan açık kaynak mağaza & uygulamaları kurun. Kendi APK dosyanız için Telefon Kumandası → APK Yükle sekmesini kullanın.");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        sub.setTextColor(0xFF8E929B);
        titleCol.addView(sub);

        storeCloseBtn = createModalBtn("✕  Kapat", v -> closeActiveOverlay());
        hdr.addView(storeCloseBtn);

        storeStatusBanner = new TextView(this);
        storeStatusBanner.setText("Kurmak istediğiniz uygulamanın üzerine gelip OK'a basın.");
        storeStatusBanner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        storeStatusBanner.setTextColor(0xFFD4A359);
        storeStatusBanner.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable sbBg = new GradientDrawable();
        sbBg.setColor(0xFF17191D);
        sbBg.setStroke(dp(1), 0xFF282B32);
        sbBg.setCornerRadius(dp(8));
        storeStatusBanner.setBackground(sbBg);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.bottomMargin = dp(12);
        wrap.addView(storeStatusBanner, sbLp);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        storeGridContainer = new LinearLayout(this);
        storeGridContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(storeGridContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        wrap.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private void openStoreHub() {
        View first = populateStoreGrid();
        showOverlay(storeOverlay, first != null ? first : storeCloseBtn);
    }

    private View populateStoreGrid() {
        storeGridContainer.removeAllViews();
        int cols = 2;
        LinearLayout row = null;
        View firstCard = null;

        for (int i = 0; i < ExternalStoreCatalog.APPS.length; i++) {
            if (i % cols == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(9);
                storeGridContainer.addView(row, rLp);
            }
            ExternalStoreCatalog.StoreApp item = ExternalStoreCatalog.APPS[i];
            boolean installed = isPackageInstalled(item.packageName);
            LinearLayout card = buildStoreCard(item, installed);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % cols == 0)
                cLp.rightMargin = dp(10);
            row.addView(card, cLp);
            if (firstCard == null)
                firstCard = card;
        }
        if (ExternalStoreCatalog.APPS.length % 2 != 0 && row != null) {
            row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1f));
        }
        return firstCard;
    }

    private LinearLayout buildStoreCard(ExternalStoreCatalog.StoreApp item, boolean installed) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(13), dp(16), dp(13));
        card.setFocusable(true);
        card.setClickable(true);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(top);

        TextView cat = new TextView(this);
        cat.setText(item.category);
        cat.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        cat.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        cat.setLetterSpacing(0.14f);
        cat.setTextColor(currentTheme.primaryAccent);
        top.addView(cat, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView stateBadge = new TextView(this);
        stateBadge.setText(installed ? "KURULU  ▸  AÇ" : "İNDİR & KUR");
        stateBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        stateBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        stateBadge.setTextColor(installed ? 0xFF84A98C : 0xFFF3F1EC);
        stateBadge.setPadding(dp(8), dp(3), dp(8), dp(3));
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(installed ? 0x2884A98C : 0xFF272A32);
        sb.setCornerRadius(dp(5));
        stateBadge.setBackground(sb);
        top.addView(stateBadge);

        TextView title = new TextView(this);
        title.setText(item.title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(0xFFF3F1EC);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(5);
        card.addView(title, tLp);

        TextView desc = new TextView(this);
        desc.setText(item.description);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        desc.setTextColor(0xFF8E929B);
        desc.setMaxLines(2);
        desc.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(4);
        card.addView(desc, dLp);

        styleSurfaceCard(card, false);
        card.setOnFocusChangeListener((v, f) -> {
            styleSurfaceCard(card, f);
            title.setTextColor(f ? 0xFF0E0F11 : currentTheme.textPrimary);
            desc.setTextColor(f ? 0xFF3A3D45 : currentTheme.textSecondary);
        });
        card.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        card.setOnClickListener(v -> {
            if (installed) {
                AppEntry existing = allAppsMap.get(item.packageName);
                if (existing != null) {
                    closeActiveOverlay();
                    launchApp(existing);
                    return;
                }
            }
            if (storeDownloading) {
                Toast.makeText(this, "Devam eden indirme bitmesini bekleyin…", Toast.LENGTH_SHORT).show();
                return;
            }
            storeDownloading = true;
            storeStatusBanner.setText(item.title + " indiriliyor…");
            ExternalStoreCatalog.downloadAndInstallAsync(this, item.downloadUrl, item.fileName,
                    new ExternalStoreCatalog.DownloadListener() {
                        @Override
                        public void onProgress(int percent, String status) {
                            handler.post(() -> storeStatusBanner.setText(item.title + " — " + status));
                        }

                        @Override
                        public void onComplete(File apkFile) {
                            handler.post(() -> {
                                storeDownloading = false;
                                storeStatusBanner.setText(item.title + " indirildi — Android kurulum ekranı açılıyor…");
                            });
                        }

                        @Override
                        public void onError(String message) {
                            handler.post(() -> {
                                storeDownloading = false;
                                storeStatusBanner.setText(item.title + " — " + message);
                            });
                        }
                    });
        });
        return card;
    }

    private boolean isPackageInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ==================== 100% NATIVE CODEX OS CONTROL CENTER (AYARLAR)
    // ====================

    private void buildSettingsOverlay() {
        codexSettingsOverlay = new CodexSettingsOverlay(this, new CodexSettingsOverlay.HostCallbacks() {
            @Override
            public ThemePreset getCurrentTheme() {
                return currentTheme;
            }

            @Override
            public void onCycleTheme() {
                cycleTheme();
            }

            @Override
            public void onCycleLanguage() {
                cycleLanguageAndRegion();
            }

            @Override
            public boolean isShowMiniQr() {
                return showMiniQr;
            }

            @Override
            public void onToggleMiniQr() {
                showMiniQr = !showMiniQr;
                prefs.edit().putBoolean(KEY_SHOW_MINI_QR, showMiniQr).apply();
                applyPreferenceVisibility();
            }

            @Override
            public boolean isShowSeconds() {
                return showSeconds;
            }

            @Override
            public void onToggleSeconds() {
                showSeconds = !showSeconds;
                prefs.edit().putBoolean(KEY_SHOW_SECONDS, showSeconds).apply();
                applyPreferenceVisibility();
            }

            @Override
            public boolean isShowParticles() {
                return showParticles;
            }

            @Override
            public void onToggleParticles() {
                showParticles = !showParticles;
                prefs.edit().putBoolean(KEY_SHOW_PARTICLES, showParticles).apply();
                applyPreferenceVisibility();
            }

            @Override
            public boolean isCompactCards() {
                return compactCards;
            }

            @Override
            public void onToggleCompactCards() {
                compactCards = !compactCards;
                prefs.edit().putBoolean(KEY_COMPACT_CARDS, compactCards).apply();
                rebuildFavoritesDock(focusedApp != null ? focusedApp.packageName : null);
            }

            @Override
            public boolean isShowLiveTvRail() {
                return showLiveTvRail;
            }

            @Override
            public void onToggleLiveTvRail() {
                showLiveTvRail = !showLiveTvRail;
                prefs.edit().putBoolean(KEY_SHOW_LIVETV_RAIL, showLiveTvRail).apply();
                applyPreferenceVisibility();
            }

            @Override
            public boolean isShowYoutubeRail() {
                return showYoutubeRail;
            }

            @Override
            public void onToggleYoutubeRail() {
                showYoutubeRail = !showYoutubeRail;
                prefs.edit().putBoolean(KEY_SHOW_YOUTUBE_RAIL, showYoutubeRail).apply();
                applyPreferenceVisibility();
            }

            @Override
            public boolean isShowPlatformsRail() {
                return showPlatformsRail;
            }

            @Override
            public void onTogglePlatformsRail() {
                showPlatformsRail = !showPlatformsRail;
                prefs.edit().putBoolean(KEY_SHOW_PLATFORMS_RAIL, showPlatformsRail).apply();
                applyPreferenceVisibility();
            }

            @Override
            public boolean isShowPersonalRail() {
                return showPersonalRail;
            }

            @Override
            public void onTogglePersonalRail() {
                showPersonalRail = !showPersonalRail;
                prefs.edit().putBoolean(KEY_SHOW_PERSONAL_RAIL, showPersonalRail).apply();
                applyPreferenceVisibility();
            }

            @Override
            public boolean isShowUsbRail() {
                return showUsbRail;
            }

            @Override
            public void onToggleUsbRail() {
                showUsbRail = !showUsbRail;
                prefs.edit().putBoolean(KEY_SHOW_USB_RAIL, showUsbRail).apply();
                applyPreferenceVisibility();
            }

            @Override
            public boolean isShowToolsRail() {
                return showToolsRail;
            }

            @Override
            public void onToggleToolsRail() {
                showToolsRail = !showToolsRail;
                prefs.edit().putBoolean(KEY_SHOW_TOOLS_RAIL, showToolsRail).apply();
                applyPreferenceVisibility();
            }

            @Override
            public boolean isShowDeviceRail() {
                return showDeviceRail;
            }

            @Override
            public void onToggleDeviceRail() {
                showDeviceRail = !showDeviceRail;
                prefs.edit().putBoolean(KEY_SHOW_DEVICE_RAIL, showDeviceRail).apply();
                applyPreferenceVisibility();
            }

            @Override
            public boolean isShowBootSplash() {
                return showBootSplash;
            }

            @Override
            public void onToggleBootSplash() {
                showBootSplash = !showBootSplash;
                prefs.edit().putBoolean(KEY_SHOW_BOOT_SPLASH, showBootSplash).apply();
            }

            @Override
            public void onPreviewBootSplash() {
                closeActiveOverlay();
                handler.postDelayed(() -> playBootSplash(), 120);
            }

            @Override
            public void onDeviceNameChanged(String newName) {
                rebuildHomeDeviceRail();
                rebuildHomeToolsRail();
            }

            @Override
            public void onProfileOrLayoutChanged() {
                updateClockAndTelemetry();
                applyHomeRailOrder();
                applyPreferenceVisibility();
            }

            @Override
            public void onWallpaperChanged() {
                backgroundView.reloadWallpaper(false);
                rebuildHomeToolsRail();
            }

            @Override
            public void onOpenRemoteQr() {
                closeActiveOverlay();
                handler.postDelayed(() -> openRemoteQrModal(), 120);
            }

            @Override
            public List<AppEntry> getAllApps() {
                return allAppsList;
            }

            @Override
            public void onLaunchApp(AppEntry app) {
                launchApp(app);
            }

            @Override
            public void onOpenMirrorHub() {
                openMirrorHub();
            }

            @Override
            public void onOpenRemoteQrModal() {
                openRemoteQrModal();
            }

            @Override
            public void onCloseSettings() {
                closeActiveOverlay();
            }

            @Override
            public void onOptimizeRam() {
                optimizeRamNow();
            }
        });
        rootFrame.addView(codexSettingsOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void openSettingsHubAt(int tabIndex) {
        codexSettingsOverlay.onOpen(tabIndex);
        showOverlay(codexSettingsOverlay, codexSettingsOverlay.getInitialFocusView());
    }

    private void optimizeRamNow() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            if (am == null)
                return;
            ActivityManager.MemoryInfo before = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(before);

            String self = getPackageName();
            for (AppEntry app : allAppsList) {
                if (!app.packageName.equals(self)) {
                    try {
                        am.killBackgroundProcesses(app.packageName);
                    } catch (Throwable ignored) {
                    }
                }
            }
            handler.postDelayed(() -> {
                ActivityManager.MemoryInfo after = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(after);
                long gainedMb = Math.max(0, (after.availMem - before.availMem) / (1024L * 1024L));
                if (codexSettingsOverlay != null && codexSettingsOverlay.getVisibility() == View.VISIBLE) {
                    codexSettingsOverlay.refreshActiveTab();
                }
                updateClockAndTelemetry();
                rebuildHomeToolsRail();
                rebuildHomeDeviceRail();
                Toast.makeText(this,
                        gainedMb > 0 ? ("Bellek rahatlatıldı (+" + gainedMb + " MB açıldı)")
                                : "Arka plan önbelleği temizlendi",
                        Toast.LENGTH_SHORT).show();
            }, 350);
        } catch (Throwable ignored) {
        }
    }

    private void applyPreferenceVisibility() {
        miniQrCard.setVisibility(showMiniQr ? View.VISIBLE : View.GONE);
        secondsView.setVisibility(showSeconds ? View.VISIBLE : View.GONE);
        secondsBar.setVisibility(showSeconds ? View.VISIBLE : View.GONE);
        backgroundView.setParticlesEnabled(showParticles);
        if (homeLiveTvSection != null)
            homeLiveTvSection.setVisibility(showLiveTvRail ? View.VISIBLE : View.GONE);
        if (homeYtSection != null)
            homeYtSection.setVisibility(showYoutubeRail ? View.VISIBLE : View.GONE);
        if (homePlatformsSection != null)
            homePlatformsSection.setVisibility(showPlatformsRail ? View.VISIBLE : View.GONE);
        if (homePersonalSection != null)
            homePersonalSection.setVisibility(showPersonalRail ? View.VISIBLE : View.GONE);
        if (homeUsbSection != null) {
            boolean hasUsb = usbScanResult != null && !usbScanResult.drives.isEmpty();
            homeUsbSection.setVisibility((showUsbRail && hasUsb) ? View.VISIBLE : View.GONE);
        }
        if (homeToolsSection != null)
            homeToolsSection.setVisibility(showToolsRail ? View.VISIBLE : View.GONE);
        if (homeDeviceSection != null)
            homeDeviceSection.setVisibility(showDeviceRail ? View.VISIBLE : View.GONE);
    }

    // ==================== LOCALIZATION & MULTI-RAIL HOME BUILDERS
    // ====================

    private void cycleLanguageAndRegion() {
        CodexI18n.cycleLangOverride(this);
        lastActiveLang = CodexI18n.getActiveLang(this);
        selectedCountry = LiveTvRepository.getDefaultCountryForLocale(this);
        applyLocalizedLabels();
        updateClockAndTelemetry();
        lastWeatherFetchMs = 0L;
        refreshWeatherIfNeeded();
        loadHomeYoutubeRail();
        rebuildHomePlatformsRail();
        loadHomeLiveTvRail();
        rebuildHomePersonalRail();
        rebuildHomeToolsRail();
        rebuildHomeDeviceRail();
        Toast.makeText(this, CodexI18n.getLangDisplayLabel(this), Toast.LENGTH_SHORT).show();
    }

    private void applyLocalizedLabels() {
        boolean tr = CodexI18n.isTr(this);
        liveTvBtn.setText(CodexI18n.s(this, "nav_livetv"));
        mirrorBtn.setText(CodexI18n.s(this, "nav_mirror"));
        storeBtn.setText(CodexI18n.s(this, "nav_store"));
        remoteBtn.setText(CodexI18n.s(this, "nav_remote"));
        appsBtn.setText(CodexI18n.s(this, "nav_apps"));
        settingsBtn.setText(CodexI18n.s(this, "nav_settings"));
        favTitleView.setText(CodexI18n.s(this, "sec_favorites"));
        favCountView.setText(favCards.size() + " " + CodexI18n.s(this, "app_unit"));
        if (dockHintView != null)
            dockHintView.setVisibility(View.GONE);
        if (dockDotsContainer != null)
            dockDotsContainer.setVisibility(View.GONE);
        if (homeYtTitle != null)
            homeYtTitle.setText(CodexI18n.s(this, "sec_youtube"));
        if (homeYtHint != null)
            homeYtHint.setText(tr ? "2sn Bekle: Sesli Önizleme" : "2s Hover: Audio Preview");
        if (homePlatformsTitle != null)
            homePlatformsTitle.setText(CodexI18n.s(this, "sec_platforms"));
        if (homePlatformsHint != null)
            homePlatformsHint.setVisibility(View.GONE);
        if (homeLiveTvTitle != null)
            homeLiveTvTitle.setText(CodexI18n.s(this, "sec_livetv"));
        if (homeLiveTvHint != null)
            homeLiveTvHint.setVisibility(View.GONE);
        if (homePersonalTitle != null)
            homePersonalTitle.setText(CodexI18n.s(this, "sec_personal"));
        if (homePersonalHint != null)
            homePersonalHint.setVisibility(View.GONE);
        if (homeUsbTitle != null)
            homeUsbTitle.setText(CodexI18n.s(this, "sec_usb"));
        if (homeUsbHint != null)
            homeUsbHint.setVisibility(View.GONE);
        if (homeToolsTitle != null)
            homeToolsTitle.setText(CodexI18n.s(this, "sec_tools"));
        if (homeDeviceTitle != null)
            homeDeviceTitle.setText(CodexI18n.s(this, "sec_device"));
        for (int i = 0; i < countryButtons.size() && i < LiveTvRepository.COUNTRIES.length; i++) {
            LiveTvRepository.Country c = LiveTvRepository.COUNTRIES[i];
            countryButtons.get(i).setText(c.tag + "   " + CodexI18n.countryName(this, c.code));
        }
    }

    // ==================== YOUTUBE TRENDING RAIL ENGINE ====================

    private void loadHomeYoutubeRail() {
        if (homeYtContainer == null)
            return;
        boolean tr = CodexI18n.isTr(this);
        homeYtContainer.removeAllViews();
        if (homeYtMeta != null) {
            homeYtMeta.setText(tr ? "Yükleniyor…" : "Loading…");
        }
        AppEntry ytApp = allAppsMap.get("com.google.android.youtube.tv");
        if (ytApp != null) {
            homeYtContainer.addView(buildEmptyAddCard("YouTube TV  ▸",
                    tr ? "Tüm trend akışını aç" : "Open YouTube TV",
                    homeYtScroll, homeYtSection,
                    v -> launchApp(ytApp)), marginRight(dp(10)));
        }

        YouTubeTrendingFetcher.fetchForRegionAsync(this, (videos, regionLabel) -> handler.post(() -> {
            if (homeYtMeta != null) {
                homeYtMeta.setText(regionLabel + "  •  " + videos.size() + (tr ? " video" : " videos"));
            }
            if (videos != null && !videos.isEmpty()) {
                homeYtVideos = videos;
                renderHomeYoutubeCards();
            }
        }));
    }

    private void renderHomeYoutubeCards() {
        if (homeYtContainer == null)
            return;
        cancelAndStopYoutubePreview();
        homeYtContainer.removeAllViews();
        boolean tr = CodexI18n.isTr(this);
        for (YouTubeTrendingFetcher.VideoItem vi : homeYtVideos) {
            homeYtContainer.addView(buildYoutubeVideoCard(vi, tr), marginRight(dp(12)));
        }
        AppEntry ytApp = allAppsMap.get("com.google.android.youtube.tv");
        if (ytApp != null) {
            homeYtContainer.addView(buildEmptyAddCard("YOUTUBE TV  ▸",
                    tr ? "Daha fazla keşfet" : "Explore all videos",
                    homeYtScroll, homeYtSection,
                    v -> launchApp(ytApp)));
        }
    }

    private LinearLayout buildYoutubeVideoCard(YouTubeTrendingFetcher.VideoItem vi, boolean tr) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(8), dp(8), dp(8), dp(9));
        card.setFocusable(true);
        card.setClickable(true);
        card.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        card.setLayoutParams(new LinearLayout.LayoutParams(dp(262), dp(204)));

        // 16:9 Full-HD Thumbnail + Live 2s Auto-Play Preview Window
        FrameLayout thumbBox = new FrameLayout(this);
        thumbBox.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        GradientDrawable tBg = new GradientDrawable();
        tBg.setColor(0xFF101216);
        tBg.setCornerRadius(dp(9));
        thumbBox.setBackground(tBg);
        thumbBox.setClipToOutline(true);

        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbBox.addView(img, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Top-left topic badge
        TextView tagPill = new TextView(this);
        tagPill.setText(vi.categoryTag);
        tagPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 7.8f);
        tagPill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tagPill.setLetterSpacing(0.10f);
        tagPill.setTextColor(0xFFF3F1EC);
        tagPill.setPadding(dp(6), dp(2.5f), dp(6), dp(2.5f));
        GradientDrawable tpBg = new GradientDrawable();
        tpBg.setColor(0xCC0D0E12);
        tpBg.setCornerRadius(dp(4));
        tagPill.setBackground(tpBg);
        FrameLayout.LayoutParams tpLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        tpLp.setMargins(dp(6), dp(6), 0, 0);
        thumbBox.addView(tagPill, tpLp);

        // Bottom-right play pill
        TextView playPill = new TextView(this);
        playPill.setText("▶");
        playPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        playPill.setTextColor(0xFFF3F1EC);
        playPill.setPadding(dp(7), dp(2.5f), dp(6), dp(2.5f));
        GradientDrawable ppBg = new GradientDrawable();
        ppBg.setColor(0xCC16181E);
        ppBg.setCornerRadius(dp(4));
        playPill.setBackground(ppBg);
        FrameLayout.LayoutParams ppLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        ppLp.setMargins(0, 0, dp(6), dp(6));
        thumbBox.addView(playPill, ppLp);

        // Subtle 2-second dwell progress hairline at bottom edge of preview window
        View dwellBar = new View(this);
        dwellBar.setBackgroundColor(activeAccent());
        dwellBar.setPivotX(0f);
        dwellBar.setScaleX(0f);
        dwellBar.setAlpha(0f);
        FrameLayout.LayoutParams dbLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3), Gravity.BOTTOM);
        thumbBox.addView(dwellBar, dbLp);

        card.addView(thumbBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(138)));

        TextView titleTv = new TextView(this);
        titleTv.setText(vi.title);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setMaxLines(2);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        titleTv.setTextColor(currentTheme.textPrimary);
        LinearLayout.LayoutParams tiLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tiLp.topMargin = dp(6);
        card.addView(titleTv, tiLp);

        TextView metaTv = new TextView(this);
        metaTv.setText(vi.author + "  •  " + vi.getDateBadge(tr));
        metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        metaTv.setSingleLine(true);
        metaTv.setEllipsize(TextUtils.TruncateAt.END);
        metaTv.setTextColor(currentTheme.textSecondary);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mLp.topMargin = dp(2);
        card.addView(metaTv, mLp);

        styleHomeTile(card, false, false);
        card.setOnFocusChangeListener((v, f) -> {
            Log.d("CodexYtPreview", "YT_CARD focus=" + f + " videoId=" + vi.videoId);
            styleHomeTile(card, f, false);
            titleTv.setTextColor(currentTheme.textPrimary);
            metaTv.setTextColor(f ? 0xFFC5C8D2 : currentTheme.textSecondary);
            card.animate().scaleX(f ? 1.05f : 1.0f).scaleY(f ? 1.05f : 1.0f).setDuration(130).start();
            dwellBar.animate().cancel();
            if (f) {
                scrollHorizontalChildToCenter(homeYtScroll, card);
                scrollHomeToSection(homeYtSection);
                final long mySeq = ++ytFocusSeq;
                dwellBar.setScaleX(0f);
                dwellBar.setAlpha(1f);
                dwellBar.setBackgroundColor(activeAccent());
                dwellBar.animate().scaleX(1f).setDuration(2000L)
                        .setInterpolator(new LinearInterpolator()).start();
                if (ytPreloadRunnable != null)
                    handler.removeCallbacks(ytPreloadRunnable);
                if (ytPreviewRunnable != null)
                    handler.removeCallbacks(ytPreviewRunnable);
                ytPreloadRunnable = () -> {
                    if (mySeq == ytFocusSeq && v.hasFocus() && activeOverlay == null
                            && ytPreviewHost != null) {
                        ytPreviewHost.preloadMuted(thumbBox, vi.videoId,
                                () -> launchYouTubeVideo(vi.videoId));
                    }
                };
                ytPreviewRunnable = () -> {
                    Log.d("CodexYtPreview", "YT_DWELL_2S fired mySeq=" + mySeq + " curSeq=" + ytFocusSeq + " hasFocus=" + v.hasFocus() + " overlay=" + (activeOverlay != null));
                    if (mySeq == ytFocusSeq && v.hasFocus() && activeOverlay == null
                            && ytPreviewHost != null) {
                        dwellBar.setAlpha(0f);
                        ytPreviewHost.revealWithAudio(tr);
                    }
                };
                handler.postDelayed(ytPreloadRunnable, 350L);
                handler.postDelayed(ytPreviewRunnable, 2000L);
            } else {
                dwellBar.setScaleX(0f);
                dwellBar.setAlpha(0f);
                cancelAndStopYoutubePreview();
            }
        });
        card.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        card.setOnClickListener(v -> launchYouTubeVideo(vi.videoId));

        YouTubeTrendingFetcher.loadThumbnailAsync(vi.videoId, bmp -> handler.post(() -> {
            if (bmp != null && !bmp.isRecycled())
                img.setImageBitmap(bmp);
        }));
        return card;
    }

    private void cancelAndStopYoutubePreview() {
        ytFocusSeq++;
        if (ytPreloadRunnable != null) {
            handler.removeCallbacks(ytPreloadRunnable);
            ytPreloadRunnable = null;
        }
        if (ytPreviewRunnable != null) {
            handler.removeCallbacks(ytPreviewRunnable);
            ytPreviewRunnable = null;
        }
        if (ytPreviewHost != null) {
            ytPreviewHost.stopPreview();
        }
    }

    private void launchYouTubeVideo(String videoId) {
        if (videoId == null || videoId.isEmpty())
            return;
        cancelAndStopYoutubePreview();
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=" + videoId));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (isPackageInstalled("com.google.android.youtube.tv")) {
                i.setPackage("com.google.android.youtube.tv");
            }
            startActivity(i);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Intent fb = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=" + videoId));
            fb.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(fb);
        } catch (Throwable ignored) {
        }
    }

    // ==================== STREAMING PLATFORMS & USER-FILLABLE SHOWCASE RAILS
    // ====================

    private void rebuildHomePlatformsRail() {
        if (homePlatformsContainer == null)
            return;
        homePlatformsContainer.removeAllViews();
        boolean tr = CodexI18n.isTr(this);
        List<String> slots = HomeShowcaseStore.getPlatformSlots(this, allAppsMap);

        for (int i = 0; i < slots.size(); i++) {
            final int slotIdx = i;
            String pkg = slots.get(i);
            AppEntry app = allAppsMap.get(pkg);
            if (app == null) {
                homePlatformsContainer.addView(buildEmptySlotCard(slotIdx, true, tr), marginRight(dp(11)));
            } else {
                homePlatformsContainer.addView(buildShowcaseSlotCard(app, slotIdx, true, tr), marginRight(dp(11)));
            }
        }
        homePlatformsContainer.addView(buildEmptyAddCard(
                tr ? "+ ALAN EKLE" : "+ ADD SLOT",
                tr ? "İstediğin uygulamayı ekle" : "Add any installed app",
                homePlatformsScroll, homePlatformsSection,
                v -> openSlotPicker(true, -1)));
    }

    private void rebuildHomePersonalRail() {
        if (homePersonalContainer == null)
            return;
        homePersonalContainer.removeAllViews();
        boolean tr = CodexI18n.isTr(this);
        List<String> slots = HomeShowcaseStore.getPersonalSlots(this, allAppsMap);

        for (int i = 0; i < slots.size(); i++) {
            final int slotIdx = i;
            String pkg = slots.get(i);
            AppEntry app = (pkg != null && !pkg.isEmpty()) ? allAppsMap.get(pkg) : null;
            if (app == null) {
                homePersonalContainer.addView(buildEmptySlotCard(slotIdx, false, tr), marginRight(dp(11)));
            } else {
                homePersonalContainer.addView(buildShowcaseSlotCard(app, slotIdx, false, tr), marginRight(dp(11)));
            }
        }
        homePersonalContainer.addView(buildEmptyAddCard(
                tr ? "+ KUTU EKLE" : "+ ADD BOX",
                tr ? "Yeni kişisel alan aç" : "Create another slot",
                homePersonalScroll, homePersonalSection,
                v -> openSlotPicker(false, -1)));
    }

    private LinearLayout buildShowcaseSlotCard(AppEntry app, int slotIdx, boolean isPlatform, boolean tr) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(10), dp(10), dp(12), dp(10));
        card.setFocusable(true);
        card.setClickable(true);
        card.setLayoutParams(new LinearLayout.LayoutParams(isPlatform ? dp(246) : dp(224), dp(88)));

        // Left vertical platform color ribbon
        View ribbon = new View(this);
        GradientDrawable rBg = new GradientDrawable();
        rBg.setColor(app.accentColor);
        rBg.setCornerRadius(dp(99));
        ribbon.setBackground(rBg);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(dp(3.5f), dp(54));
        rLp.rightMargin = dp(10);
        card.addView(ribbon, rLp);

        // App Artwork Box
        FrameLayout artBox = new FrameLayout(this);
        GradientDrawable aBg = new GradientDrawable();
        aBg.setColor(0xFF101216);
        aBg.setCornerRadius(dp(8));
        artBox.setBackground(aBg);
        artBox.setClipToOutline(true);

        ImageView img = new ImageView(this);
        if (app.hasWideBanner()) {
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setImageDrawable(app.banner);
            artBox.addView(img, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            img.setImageDrawable(app.icon != null ? app.icon : app.banner);
            FrameLayout.LayoutParams icLp = new FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER);
            artBox.addView(img, icLp);
        }
        LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(dp(78), dp(56));
        abLp.rightMargin = dp(11);
        card.addView(artBox, abLp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tagTv = new TextView(this);
        tagTv.setText(HomeShowcaseStore.getShowcaseTag(app, tr));
        tagTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8f);
        tagTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tagTv.setLetterSpacing(0.11f);
        tagTv.setSingleLine(true);
        tagTv.setEllipsize(TextUtils.TruncateAt.END);
        tagTv.setTextColor(app.accentColor);
        info.addView(tagTv);

        TextView nameTv = new TextView(this);
        nameTv.setText(app.label);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        nameTv.setTextColor(currentTheme.textPrimary);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nLp.topMargin = dp(2);
        info.addView(nameTv, nLp);

        TextView subTv = new TextView(this);
        subTv.setText(HomeShowcaseStore.getShowcaseSubtitle(app, tr));
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        subTv.setSingleLine(true);
        subTv.setEllipsize(TextUtils.TruncateAt.END);
        subTv.setTextColor(currentTheme.textSecondary);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(2);
        info.addView(subTv, sLp);

        styleHomeTile(card, false, false);
        card.setOnFocusChangeListener((v, f) -> {
            styleHomeTile(card, f, false);
            tagTv.setTextColor(app.accentColor);
            nameTv.setTextColor(currentTheme.textPrimary);
            subTv.setTextColor(f ? 0xFFC5C8D2 : currentTheme.textSecondary);
            card.animate().scaleX(f ? 1.05f : 1.0f).scaleY(f ? 1.05f : 1.0f).setDuration(130).start();
            if (f) {
                scrollHorizontalChildToCenter(isPlatform ? homePlatformsScroll : homePersonalScroll, card);
                scrollHomeToSection(isPlatform ? homePlatformsSection : homePersonalSection);
            }
        });
        card.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        card.setOnClickListener(v -> launchApp(app));
        card.setOnLongClickListener(v -> {
            openSlotActionModal(app, slotIdx, isPlatform);
            return true;
        });
        return card;
    }

    private LinearLayout buildEmptySlotCard(int slotIdx, boolean isPlatform, boolean tr) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.setFocusable(true);
        card.setClickable(true);
        card.setLayoutParams(new LinearLayout.LayoutParams(dp(194), isPlatform ? dp(88) : dp(88)));

        TextView plusTv = new TextView(this);
        plusTv.setText(tr ? ("✚  " + (slotIdx + 1) + ". YUVA BOŞ") : ("✚  SLOT " + (slotIdx + 1)));
        plusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        plusTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        plusTv.setLetterSpacing(0.14f);
        plusTv.setTextColor(activeAccent());
        card.addView(plusTv);

        TextView msgTv = new TextView(this);
        msgTv.setText(tr ? "İstediğin Uygulamayı Seç" : "Assign Any App Here");
        msgTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        msgTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        msgTv.setTextColor(currentTheme.textPrimary);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mLp.topMargin = dp(5);
        card.addView(msgTv, mLp);

        styleHomeTile(card, false, false);
        card.setOnFocusChangeListener((v, f) -> {
            styleHomeTile(card, f, false);
            plusTv.setTextColor(activeAccent());
            msgTv.setTextColor(currentTheme.textPrimary);
            card.animate().scaleX(f ? 1.05f : 1.0f).scaleY(f ? 1.05f : 1.0f).setDuration(130).start();
            if (f) {
                scrollHorizontalChildToCenter(isPlatform ? homePlatformsScroll : homePersonalScroll, card);
                scrollHomeToSection(isPlatform ? homePlatformsSection : homePersonalSection);
            }
        });
        card.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        card.setOnClickListener(v -> openSlotPicker(isPlatform, slotIdx));
        return card;
    }

    private LinearLayout buildEmptyAddCard(String tag, String subtitle,
            HorizontalScrollView scrollHost, View sectionHost, View.OnClickListener click) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.setFocusable(true);
        card.setClickable(true);
        card.setLayoutParams(new LinearLayout.LayoutParams(dp(178), dp(88)));

        TextView tTv = new TextView(this);
        tTv.setText(tag);
        tTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tTv.setTextColor(activeAccent());
        card.addView(tTv);

        TextView sTv = new TextView(this);
        sTv.setText(subtitle);
        sTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        sTv.setSingleLine(true);
        sTv.setEllipsize(TextUtils.TruncateAt.END);
        sTv.setTextColor(currentTheme.textSecondary);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(5);
        card.addView(sTv, sLp);

        styleHomeTile(card, false, true);
        card.setOnFocusChangeListener((v, f) -> {
            styleHomeTile(card, f, true);
            tTv.setTextColor(activeAccent());
            sTv.setTextColor(f ? 0xFFC5C8D2 : currentTheme.textSecondary);
            card.animate().scaleX(f ? 1.05f : 1.0f).scaleY(f ? 1.05f : 1.0f).setDuration(130).start();
            if (f) {
                scrollHorizontalChildToCenter(scrollHost, card);
                scrollHomeToSection(sectionHost);
            }
        });
        card.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        card.setOnClickListener(click);
        return card;
    }

    private void openSlotActionModal(AppEntry app, int slotIdx, boolean isPlatform) {
        boolean tr = CodexI18n.isTr(this);
        actionModalBox.removeAllViews();
        previousOverlayForActionModal = null;

        TextView title = new TextView(this);
        title.setText(app.label);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(0xFFF3F1EC);
        actionModalBox.addView(title);

        TextView sub = new TextView(this);
        sub.setText(isPlatform
                ? (tr ? "Yayın Platformu Vitrini  •  Yuva #" + (slotIdx + 1)
                        : "Platform Showcase  •  Slot #" + (slotIdx + 1))
                : (tr ? "Kişisel Alan  •  Yuva #" + (slotIdx + 1) : "Personal Space  •  Slot #" + (slotIdx + 1)));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        sub.setTextColor(0xFF8E929B);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.topMargin = dp(3);
        pLp.bottomMargin = dp(14);
        actionModalBox.addView(sub, pLp);

        List<String> list = isPlatform
                ? HomeShowcaseStore.getPlatformSlots(this, allAppsMap)
                : HomeShowcaseStore.getPersonalSlots(this, allAppsMap);

        View firstBtn = addActionRow(tr ? "▸  Uygulamayı Başlat" : "▸  Launch App", v -> {
            closeActiveOverlay();
            launchApp(app);
        });
        addActionRow(tr ? "⇄  Bu Yere Başka Uygulama Koy" : "⇄  Replace With Another App", v -> {
            closeActiveOverlay();
            openSlotPicker(isPlatform, slotIdx);
        });
        if (slotIdx > 0) {
            addActionRow(tr ? "◀  Sola Taşı" : "◀  Move Left", v -> {
                Collections.swap(list, slotIdx, slotIdx - 1);
                if (isPlatform) {
                    HomeShowcaseStore.savePlatformSlots(this, list);
                    rebuildHomePlatformsRail();
                } else {
                    HomeShowcaseStore.savePersonalSlots(this, list);
                    rebuildHomePersonalRail();
                }
                closeActiveOverlay();
            });
        }
        if (slotIdx < list.size() - 1) {
            addActionRow(tr ? "▶  Sağa Taşı" : "▶  Move Right", v -> {
                Collections.swap(list, slotIdx, slotIdx + 1);
                if (isPlatform) {
                    HomeShowcaseStore.savePlatformSlots(this, list);
                    rebuildHomePlatformsRail();
                } else {
                    HomeShowcaseStore.savePersonalSlots(this, list);
                    rebuildHomePersonalRail();
                }
                closeActiveOverlay();
            });
        }
        addActionRow(isPlatform
                ? (tr ? "✕  Vitrinden Kaldır" : "✕  Remove From Row")
                : (tr ? "○  Yuvayı Boşalt (Yeni Seçim İçin)" : "○  Clear Slot"), v -> {
                    if (isPlatform) {
                        list.remove(slotIdx);
                        HomeShowcaseStore.savePlatformSlots(this, list);
                        rebuildHomePlatformsRail();
                    } else {
                        list.set(slotIdx, "");
                        HomeShowcaseStore.savePersonalSlots(this, list);
                        rebuildHomePersonalRail();
                    }
                    closeActiveOverlay();
                });
        if (isPlatform) {
            addActionRow(tr ? "↺  Varsayılan Platformları Geri Yükle" : "↺  Reset Default Platforms", v -> {
                HomeShowcaseStore.resetPlatformSlots(this, allAppsMap);
                rebuildHomePlatformsRail();
                closeActiveOverlay();
            });
        }
        addActionRow(tr ? "Kapat" : "Close", v -> closeActiveOverlay());

        showOverlay(actionModalOverlay, firstBtn);
    }

    private void buildSlotPickerOverlay() {
        slotPickerOverlay = new FrameLayout(this);
        slotPickerOverlay.setBackgroundColor(0xF00B0C0F);
        slotPickerOverlay.setVisibility(View.GONE);
        slotPickerOverlay.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        slotPickerOverlay.setClickable(true);
        rootFrame.addView(slotPickerOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(38), dp(24), dp(38), dp(18));
        slotPickerOverlay.addView(wrap, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.bottomMargin = dp(14);
        wrap.addView(hdr, hLp);

        slotPickerTitle = new TextView(this);
        slotPickerTitle.setText("YUVA İÇİN UYGULAMA SEÇ");
        slotPickerTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        slotPickerTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        slotPickerTitle.setLetterSpacing(0.14f);
        slotPickerTitle.setTextColor(0xFFF3F1EC);
        hdr.addView(slotPickerTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        slotPickerCloseBtn = createModalBtn("✕  Kapat", v -> closeActiveOverlay());
        hdr.addView(slotPickerCloseBtn);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        slotPickerGrid = new LinearLayout(this);
        slotPickerGrid.setOrientation(LinearLayout.VERTICAL);
        slotPickerGrid.setPadding(dp(2), dp(6), dp(2), dp(20));
        scroll.addView(slotPickerGrid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        wrap.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private void openSlotPicker(boolean isPlatform, int slotIdx) {
        this.pickerForPlatforms = isPlatform;
        this.pickerTargetIndex = slotIdx;
        boolean tr = CodexI18n.isTr(this);
        slotPickerOverlay.setBackgroundColor(currentTheme.bgBase);
        slotPickerTitle.setText(slotIdx >= 0
                ? (tr ? ((slotIdx + 1) + ". YUVA İÇİN UYGULAMA SEÇİN")
                        : ("SELECT APP FOR SLOT #" + (slotIdx + 1)))
                : (tr ? "YENİ ALAN EKLE — UYGULAMA SEÇİN" : "ADD NEW SLOT — PICK APP"));
        slotPickerCloseBtn.setText(CodexI18n.s(this, "close"));
        slotPickerGrid.removeAllViews();

        int cols = 4;
        LinearLayout row = null;
        View firstFocus = null;
        for (int i = 0; i < allAppsList.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(8);
                slotPickerGrid.addView(row, rLp);
            }
            AppEntry app = allAppsList.get(i);
            LinearLayout card = buildPickerAppCell(app);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % cols < cols - 1)
                cLp.rightMargin = dp(8);
            row.addView(card, cLp);
            if (firstFocus == null)
                firstFocus = card;
        }
        int rem = allAppsList.size() % cols;
        if (rem != 0 && row != null) {
            for (int k = rem; k < cols; k++) {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1f));
            }
        }
        showOverlay(slotPickerOverlay, firstFocus != null ? firstFocus : slotPickerCloseBtn);
    }

    private LinearLayout buildPickerAppCell(AppEntry app) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(11), dp(10), dp(11), dp(10));
        card.setFocusable(true);
        card.setClickable(true);

        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        img.setImageDrawable(app.banner != null ? app.banner : app.icon);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(44), dp(32));
        iLp.rightMargin = dp(10);
        card.addView(img, iLp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView nameTv = new TextView(this);
        nameTv.setText(app.label);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        nameTv.setTextColor(currentTheme.textPrimary);
        info.addView(nameTv);

        TextView catTv = new TextView(this);
        catTv.setText(app.categoryTag);
        catTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
        catTv.setTextColor(currentTheme.textSecondary);
        info.addView(catTv);

        styleSurfaceCard(card, false);
        card.setOnFocusChangeListener((v, f) -> {
            styleSurfaceCard(card, f);
            nameTv.setTextColor(f ? 0xFF0E0F11 : currentTheme.textPrimary);
            catTv.setTextColor(f ? 0xFF3A3D45 : currentTheme.textSecondary);
        });
        card.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        card.setOnClickListener(v -> {
            List<String> list = pickerForPlatforms
                    ? HomeShowcaseStore.getPlatformSlots(this, allAppsMap)
                    : HomeShowcaseStore.getPersonalSlots(this, allAppsMap);
            if (pickerTargetIndex >= 0 && pickerTargetIndex < list.size()) {
                list.set(pickerTargetIndex, app.packageName);
            } else {
                list.add(app.packageName);
            }
            if (pickerForPlatforms) {
                HomeShowcaseStore.savePlatformSlots(this, list);
                rebuildHomePlatformsRail();
            } else {
                HomeShowcaseStore.savePersonalSlots(this, list);
                rebuildHomePersonalRail();
            }
            Toast.makeText(this, app.label + " ana ekrana eklendi", Toast.LENGTH_SHORT).show();
            closeActiveOverlay();
        });
        return card;
    }

    private void loadHomeLiveTvRail() {
        final LiveTvRepository.Country country = LiveTvRepository.getDefaultCountryForLocale(this);
        final String cName = CodexI18n.countryName(this, country.code);
        if (homeLiveTvMeta != null) {
            homeLiveTvMeta.setText(country.tag + " • " + cName + " • " + CodexI18n.s(this, "loading_channels"));
        }
        LiveTvRepository.fetchCountryAsync(this, country, (channels, err) -> handler.post(() -> {
            if (channels != null && !channels.isEmpty()) {
                homeLiveChannels = channels;
                if (homeLiveTvMeta != null) {
                    homeLiveTvMeta.setText(country.tag + " • " + cName + "  •  "
                            + channels.size() + " " + CodexI18n.s(this, "channel_unit"));
                }
                renderHomeLiveTvCards();
            } else if (homeLiveTvMeta != null) {
                homeLiveTvMeta.setText(country.tag + " • " + cName);
            }
        }));
    }

    private void renderHomeLiveTvCards() {
        if (homeLiveTvContainer == null)
            return;
        homeLiveTvContainer.removeAllViews();
        if (homeLiveChannels == null || homeLiveChannels.isEmpty())
            return;

        // Optional Quick-Resume Last Watched card first!
        LiveTvRepository.Channel last = LiveTvRepository.getLastWatched(this);
        if (last != null) {
            homeLiveTvContainer.addView(buildHomeChannelCard(
                    "▸", CodexI18n.s(this, "last_watched").toUpperCase(CodexI18n.getActiveLocale(this)),
                    last.getQualityBadge(), last.name, true,
                    v -> {
                        int matchIdx = -1;
                        for (int i = 0; i < homeLiveChannels.size(); i++) {
                            if (last.streamUrl.equals(homeLiveChannels.get(i).streamUrl)) {
                                matchIdx = i;
                                break;
                            }
                        }
                        if (matchIdx >= 0) {
                            TvPlayerActivity.launch(this, homeLiveChannels, matchIdx);
                        } else {
                            List<LiveTvRepository.Channel> single = new ArrayList<>();
                            single.add(last);
                            TvPlayerActivity.launch(this, single, 0);
                        }
                    }), marginRight(dp(10)));
        }

        // Top 18 localized HD/QHD channels side-by-side right on Home!
        int maxCards = Math.min(18, homeLiveChannels.size());
        for (int i = 0; i < maxCards; i++) {
            final int chIdx = i;
            LiveTvRepository.Channel ch = homeLiveChannels.get(i);
            String numStr = String.format(Locale.US, "%02d", i + 1);
            String catStr = CodexI18n.categoryLabel(this, ch.category).toUpperCase(CodexI18n.getActiveLocale(this));
            homeLiveTvContainer.addView(buildHomeChannelCard(
                    numStr, catStr,
                    ch.getQualityBadge(), ch.name, false,
                    v -> TvPlayerActivity.launch(this, homeLiveChannels, chIdx)), marginRight(dp(10)));
        }

        // Final card: Open Full Multi-Country CODEX LIVE TV Hub
        homeLiveTvContainer.addView(buildHomeChannelCard(
                "TV", CodexI18n.s(this, "all_channels").toUpperCase(CodexI18n.getActiveLocale(this)),
                homeLiveChannels.size() + " ▸", CodexI18n.s(this, "all_channels") + "  ▸", false,
                v -> openLiveTvHub()));
    }

    private LinearLayout buildHomeChannelCard(String numTag, String catTag, String resBadge,
            String title, boolean accented, View.OnClickListener click) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(13), dp(11), dp(13), dp(11));
        card.setFocusable(true);
        card.setClickable(true);
        card.setLayoutParams(new LinearLayout.LayoutParams(dp(170), dp(78)));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(top);

        TextView numTv = new TextView(this);
        numTv.setText(numTag);
        numTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        numTv.setTypeface(Typeface.create("monospace", Typeface.BOLD));
        numTv.setTextColor(activeAccent());
        top.addView(numTv, marginRight(dp(7)));

        TextView catTv = new TextView(this);
        catTv.setText(catTag);
        catTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
        catTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        catTv.setLetterSpacing(0.10f);
        catTv.setSingleLine(true);
        catTv.setEllipsize(TextUtils.TruncateAt.END);
        catTv.setTextColor(currentTheme.textSecondary);
        top.addView(catTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView badgeTv = (resBadge != null && !resBadge.isEmpty()) ? new TextView(this) : null;
        if (badgeTv != null) {
            badgeTv.setText(resBadge);
            badgeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
            badgeTv.setTypeface(Typeface.create("monospace", Typeface.BOLD));
            badgeTv.setTextColor(resBadge.contains("1440") || resBadge.contains("4K")
                    ? activeAccent()
                    : currentTheme.textSecondary);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bLp.leftMargin = dp(8);
            top.addView(badgeTv, bLp);
        }

        TextView nameTv = new TextView(this);
        nameTv.setText(title);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        nameTv.setTextColor(currentTheme.textPrimary);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nLp.topMargin = dp(8);
        card.addView(nameTv, nLp);

        styleHomeTile(card, false, accented);
        card.setOnFocusChangeListener((v, f) -> {
            styleHomeTile(card, f, accented);
            nameTv.setTextColor(currentTheme.textPrimary);
            catTv.setTextColor(f ? 0xFFC5C8D2 : currentTheme.textSecondary);
            numTv.setTextColor(activeAccent());
            if (badgeTv != null) {
                badgeTv.setTextColor(resBadge.contains("1440") || resBadge.contains("4K")
                        ? activeAccent()
                        : (f ? currentTheme.textPrimary : currentTheme.textSecondary));
            }
            card.animate().scaleX(f ? 1.05f : 1.0f).scaleY(f ? 1.05f : 1.0f).setDuration(130).start();
            if (f) {
                scrollHorizontalChildToCenter(homeLiveTvScroll, card);
                scrollHomeToSection(homeLiveTvSection);
            }
        });
        card.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        card.setOnClickListener(click);
        return card;
    }

    private void rebuildHomeToolsRail() {
        if (homeToolsContainer == null)
            return;
        homeToolsContainer.removeAllViews();

        String ip = CodexRemoteService.getLocalIpv4Address();
        String devName = CodexSettingsOverlay.getDeviceDisplayName(this);
        long availMb = 0;
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            if (am != null) {
                am.getMemoryInfo(mi);
                availMb = mi.availMem / (1024L * 1024L);
            }
        } catch (Throwable ignored) {
        }

        boolean tr = CodexI18n.isTr(this);
        homeToolsContainer.addView(buildHomeToolCard(
                tr ? "EKRAN YANSITMA" : "SCREEN MIRROR",
                devName + " • Full HD 60",
                v -> openMirrorHub()), marginRight(dp(12)));
        homeToolsContainer.addView(buildHomeToolCard(
                tr ? "HARİCİ MAĞAZA" : "OPEN STORE",
                tr ? "Bağımsız APK Kur" : "Independent APKs",
                v -> openStoreHub()), marginRight(dp(12)));
        homeToolsContainer.addView(buildHomeToolCard(
                tr ? "ÖZEL ARKA PLAN" : "CUSTOM WALLPAPER",
                WallpaperAlbumStore.getModeDisplay(this, tr),
                v -> openSettingsHubAt(0)), marginRight(dp(12)));
        homeToolsContainer.addView(buildHomeToolCard(
                tr ? "BELLEĞİ RAHATLAT" : "OPTIMIZE RAM",
                availMb + " MB " + CodexI18n.s(this, "free_ram"),
                v -> {
                    optimizeRamNow();
                    handler.postDelayed(this::rebuildHomeToolsRail, 500);
                }));
    }

    // ==================== HOME RAIL REORDERING ENGINE ====================

    private void applyHomeRailOrder() {
        if (homeScrollBody == null || homeHeroSection == null) return;
        Map<String, View> map = new LinkedHashMap<>();
        map.put("favorites", homeFavSection);
        map.put("youtube", homeYtSection);
        map.put("platforms", homePlatformsSection);
        map.put("livetv", homeLiveTvSection);
        map.put("personal", homePersonalSection);
        map.put("usb", homeUsbSection);
        map.put("tools", homeToolsSection);
        map.put("device", homeDeviceSection);

        for (View v : map.values()) {
            if (v != null && v.getParent() == homeScrollBody) {
                homeScrollBody.removeView(v);
            }
        }
        List<String> order = HomeLayoutStore.getRailOrder(this);
        for (int i = 0; i < order.size(); i++) {
            View sec = map.get(order.get(i));
            if (sec == null) continue;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = (i == order.size() - 1) ? 0 : dp(16);
            homeScrollBody.addView(sec, lp);
        }
    }

    // ==================== USB FLASH / EXTERNAL DISK MEDIA & APK SCANNER ====================

    private void loadHomeUsbRail() {
        if (homeUsbContainer == null) return;
        boolean tr = CodexI18n.isTr(this);
        new Thread(() -> {
            UsbMediaScanner.ScanResult res = UsbMediaScanner.scanAttachedDrives(MainActivity.this);
            handler.post(() -> {
                usbScanResult = res;
                renderHomeUsbCards(tr);
            });
        }).start();
    }

    private void renderHomeUsbCards(boolean tr) {
        if (homeUsbContainer == null) return;
        homeUsbContainer.removeAllViews();

        if (usbScanResult == null || usbScanResult.drives.isEmpty()) {
            if (homeUsbMeta != null) {
                homeUsbMeta.setText("");
            }
            if (homeUsbSection != null) {
                homeUsbSection.setVisibility(View.GONE);
            }
            return;
        }
        if (homeUsbSection != null) {
            homeUsbSection.setVisibility(showUsbRail ? View.VISIBLE : View.GONE);
        }

        UsbMediaScanner.UsbDriveInfo firstDrive = usbScanResult.drives.get(0);
        if (homeUsbMeta != null) {
            homeUsbMeta.setText(firstDrive.label + "  •  "
                    + UsbMediaScanner.formatSize(firstDrive.freeMb * 1024L * 1024L)
                    + (tr ? " boş  •  " : " free  •  ")
                    + usbScanResult.items.size() + (tr ? " dosya" : " files"));
        }

        if (usbScanResult.items.isEmpty()) {
            homeUsbContainer.addView(buildEmptyAddCard(
                    firstDrive.label.toUpperCase(Locale.US),
                    tr ? "Disk bağlı — Desteklenen video, APK, müzik veya fotoğraf bulunamadı (Yenile)"
                       : "Drive mounted — No supported media/APKs found (Rescan)",
                    homeUsbScroll, homeUsbSection,
                    v -> loadHomeUsbRail()));
            return;
        }

        for (UsbMediaScanner.UsbMediaItem item : usbScanResult.items) {
            homeUsbContainer.addView(buildUsbItemCard(item, tr), marginRight(dp(10)));
        }
        homeUsbContainer.addView(buildEmptyAddCard(
                tr ? "↻  USB YENİLE" : "↻  RESCAN USB",
                firstDrive.label,
                homeUsbScroll, homeUsbSection,
                v -> loadHomeUsbRail()));
    }

    private LinearLayout buildUsbItemCard(UsbMediaScanner.UsbMediaItem item, boolean tr) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(11), dp(10), dp(13), dp(10));
        card.setFocusable(true);
        card.setClickable(true);
        card.setLayoutParams(new LinearLayout.LayoutParams(dp(236), dp(80)));

        View bar = new View(this);
        GradientDrawable bBg = new GradientDrawable();
        bBg.setColor(item.accentColor());
        bBg.setCornerRadius(dp(99));
        bar.setBackground(bBg);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(3.5f), dp(48));
        bLp.rightMargin = dp(11);
        card.addView(bar, bLp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        String kindLabel;
        if (item.type == UsbMediaScanner.ItemType.VIDEO) kindLabel = tr ? "FİLM / VİDEO  ▸" : "MOVIE / VIDEO  ▸";
        else if (item.type == UsbMediaScanner.ItemType.APK) kindLabel = tr ? "APK KURULUMU  ▸" : "APK INSTALLER  ▸";
        else if (item.type == UsbMediaScanner.ItemType.IMAGE) kindLabel = tr ? "FOTOĞRAF" : "PHOTO";
        else kindLabel = tr ? "MÜZİK / SES" : "AUDIO";

        TextView tagTv = new TextView(this);
        tagTv.setText(kindLabel + "  •  " + item.sizeLabel);
        tagTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8f);
        tagTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tagTv.setLetterSpacing(0.10f);
        tagTv.setTextColor(item.accentColor());
        info.addView(tagTv);

        TextView nameTv = new TextView(this);
        nameTv.setText(item.displayName);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        nameTv.setTextColor(currentTheme.textPrimary);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nLp.topMargin = dp(3);
        info.addView(nameTv, nLp);

        TextView folderTv = new TextView(this);
        folderTv.setText("USB: " + item.folderHint);
        folderTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        folderTv.setSingleLine(true);
        folderTv.setEllipsize(TextUtils.TruncateAt.END);
        folderTv.setTextColor(currentTheme.textSecondary);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = dp(2);
        info.addView(folderTv, fLp);

        styleHomeTile(card, false, false);
        card.setOnFocusChangeListener((v, f) -> {
            styleHomeTile(card, f, false);
            tagTv.setTextColor(item.accentColor());
            nameTv.setTextColor(currentTheme.textPrimary);
            folderTv.setTextColor(f ? 0xFFC5C8D2 : currentTheme.textSecondary);
            card.animate().scaleX(f ? 1.05f : 1.0f).scaleY(f ? 1.05f : 1.0f).setDuration(130).start();
            if (f) {
                scrollHorizontalChildToCenter(homeUsbScroll, card);
                scrollHomeToSection(homeUsbSection);
            }
        });
        card.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) { v.requestFocus(); return true; }
            return false;
        });
        card.setOnClickListener(v -> UsbMediaScanner.launchUsbItem(this, item, tr));
        card.setOnLongClickListener(v -> {
            if (item.type == UsbMediaScanner.ItemType.IMAGE) {
                File imported = WallpaperAlbumStore.importLocalFile(this, item.file);
                if (imported != null) {
                    backgroundView.reloadWallpaper(false);
                    rebuildHomeToolsRail();
                    Toast.makeText(this, tr ? "Duvar kağıdı albümüne eklendi!" : "Added to wallpaper album!", Toast.LENGTH_SHORT).show();
                    return true;
                }
            }
            return false;
        });
        return card;
    }

    private LinearLayout buildHomeToolCard(String tag, String value, View.OnClickListener click) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(13), dp(10), dp(13), dp(10));
        card.setFocusable(true);
        card.setClickable(true);
        card.setLayoutParams(new LinearLayout.LayoutParams(dp(166), dp(66)));

        TextView tagTv = new TextView(this);
        tagTv.setText(tag);
        tagTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
        tagTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tagTv.setLetterSpacing(0.14f);
        tagTv.setTextColor(activeAccent());
        card.addView(tagTv);

        TextView valTv = new TextView(this);
        valTv.setText(value);
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        valTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        valTv.setSingleLine(true);
        valTv.setEllipsize(TextUtils.TruncateAt.END);
        valTv.setTextColor(currentTheme.textPrimary);
        LinearLayout.LayoutParams vLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vLp.topMargin = dp(5);
        card.addView(valTv, vLp);

        styleHomeTile(card, false, false);
        card.setOnFocusChangeListener((v, f) -> {
            styleHomeTile(card, f, false);
            tagTv.setTextColor(activeAccent());
            valTv.setTextColor(currentTheme.textPrimary);
            card.animate().scaleX(f ? 1.05f : 1.0f).scaleY(f ? 1.05f : 1.0f).setDuration(130).start();
            if (f) {
                scrollHorizontalChildToCenter(homeToolsScroll, card);
                scrollHomeToSection(homeToolsSection);
            }
        });
        card.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        card.setOnClickListener(click);
        return card;
    }

    private void rebuildHomeDeviceRail() {
        if (homeDeviceRow == null)
            return;
        homeDeviceRow.removeAllViews();

        String devName = CodexSettingsOverlay.getDeviceDisplayName(this);
        String devType = CodexSettingsOverlay.getDeviceTypeLabel(this);
        String mfr = Build.MANUFACTURER != null ? Build.MANUFACTURER : "Android";
        if (mfr.length() > 1)
            mfr = mfr.substring(0, 1).toUpperCase(Locale.US) + mfr.substring(1);
        String abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0) ? Build.SUPPORTED_ABIS[0]
                : Build.CPU_ABI;
        int cores = Runtime.getRuntime().availableProcessors();
        String ip = CodexRemoteService.getLocalIpv4Address();
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        long availMb = 0;
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            if (am != null) {
                am.getMemoryInfo(mi);
                availMb = mi.availMem / (1024L * 1024L);
            }
        } catch (Throwable ignored) {
        }
        double availGb = 0.0;
        try {
            StatFs sf = new StatFs(Environment.getDataDirectory().getPath());
            availGb = sf.getAvailableBytes() / 1e9;
        } catch (Throwable ignored) {
        }

        boolean tr = CodexI18n.isTr(this);
        homeDeviceRow.addView(buildDeviceSummaryCard(
                tr ? "CİHAZ ADI & TÜRÜ" : "DEVICE NAME & TYPE",
                devName, devType, 5), new LinearLayout.LayoutParams(0, dp(72), 1f));
        LinearLayout.LayoutParams gapLp1 = new LinearLayout.LayoutParams(0, dp(72), 1f);
        gapLp1.leftMargin = dp(10);
        homeDeviceRow.addView(buildDeviceSummaryCard(
                tr ? "DONANIM & İŞLEMCİ" : "HARDWARE & CPU",
                mfr + " " + Build.MODEL, cores + (tr ? " Çekirdek • " : " Cores • ") + abi, 5), gapLp1);
        LinearLayout.LayoutParams gapLp2 = new LinearLayout.LayoutParams(0, dp(72), 1f);
        gapLp2.leftMargin = dp(10);
        homeDeviceRow.addView(buildDeviceSummaryCard(
                tr ? "AĞ & EKRAN ÇIKIŞI" : "NETWORK & DISPLAY",
                ip != null ? ip : (tr ? "Çevrimdışı" : "Offline"), sw + "×" + sh + " • 60 Hz", 1), gapLp2);
        LinearLayout.LayoutParams gapLp3 = new LinearLayout.LayoutParams(0, dp(72), 1f);
        gapLp3.leftMargin = dp(10);
        homeDeviceRow.addView(buildDeviceSummaryCard(
                tr ? "BELLEK & İŞLETİM SİSTEMİ" : "MEMORY & OS",
                String.format(Locale.US, "%d MB  •  %.1f GB", availMb, availGb),
                "CODEX OS v7.0 • Android " + Build.VERSION.RELEASE, 5), gapLp3);
    }

    private LinearLayout buildDeviceSummaryCard(String label, String primary, String secondary, int targetSettingsTab) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(13), dp(9), dp(13), dp(9));
        card.setFocusable(true);
        card.setClickable(true);

        TextView lTv = new TextView(this);
        lTv.setText(label);
        lTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8f);
        lTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        lTv.setLetterSpacing(0.14f);
        lTv.setTextColor(currentTheme.textSecondary);
        card.addView(lTv);

        TextView pTv = new TextView(this);
        pTv.setText(primary);
        pTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        pTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        pTv.setSingleLine(true);
        pTv.setEllipsize(TextUtils.TruncateAt.END);
        pTv.setTextColor(currentTheme.textPrimary);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.topMargin = dp(3);
        card.addView(pTv, pLp);

        TextView sTv = new TextView(this);
        sTv.setText(secondary);
        sTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        sTv.setSingleLine(true);
        sTv.setEllipsize(TextUtils.TruncateAt.END);
        sTv.setTextColor(currentTheme.textSecondary);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(2);
        card.addView(sTv, sLp);

        styleHomeTile(card, false, false);
        card.setOnFocusChangeListener((v, f) -> {
            styleHomeTile(card, f, false);
            lTv.setTextColor(f ? 0xFFC5C8D2 : currentTheme.textSecondary);
            pTv.setTextColor(currentTheme.textPrimary);
            sTv.setTextColor(f ? 0xFFC5C8D2 : currentTheme.textSecondary);
            if (f)
                scrollHomeToSection(homeDeviceSection);
        });
        card.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        card.setOnClickListener(v -> openSettingsHubAt(targetSettingsTab));
        return card;
    }

    private void styleHomeTile(LinearLayout card, boolean focused, boolean accented) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        if (focused) {
            bg.setColor(currentTheme.cardSurfaceFocused);
            bg.setStroke(dp(2f), currentTheme.focusStroke);
            card.setElevation(dp(10));
        } else if (accented) {
            bg.setColor(0x88161920);
            bg.setStroke(dp(1.2f), ColorExtractor.withAlpha(activeAccent(), 160));
            card.setElevation(dp(1));
        } else {
            bg.setColor(currentTheme.cardSurface);
            bg.setStroke(dp(1f), currentTheme.borderHairline);
            card.setElevation(dp(1));
        }
        card.setBackground(bg);
    }

    private void scrollHorizontalChildToCenter(HorizontalScrollView hsv, View child) {
        if (hsv == null || child == null)
            return;
        hsv.post(() -> {
            int w = hsv.getWidth();
            if (w <= 0)
                return;
            int targetX = child.getLeft() - (w - child.getWidth()) / 2;
            hsv.smoothScrollTo(Math.max(0, targetX), 0);
        });
    }

    private void scrollHomeToSection(View section) {
        if (homeScrollView == null || section == null)
            return;
        homeScrollView.post(() -> {
            int y = Math.max(0, section.getTop() - dp(14));
            homeScrollView.smoothScrollTo(0, y);
        });
    }

    // ==================== PHONE REMOTE QR MODAL ====================

    private void buildRemoteQrOverlay() {
        remoteQrOverlay = new FrameLayout(this);
        remoteQrOverlay.setBackgroundColor(0xEB08090B);
        remoteQrOverlay.setVisibility(View.GONE);
        remoteQrOverlay.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        remoteQrOverlay.setClickable(true);
        remoteQrOverlay.setOnClickListener(v -> closeActiveOverlay());
        rootFrame.addView(remoteQrOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        remoteQrModalBox = new LinearLayout(this);
        remoteQrModalBox.setOrientation(LinearLayout.HORIZONTAL);
        remoteQrModalBox.setGravity(Gravity.CENTER_VERTICAL);
        remoteQrModalBox.setPadding(dp(28), dp(26), dp(28), dp(26));
        remoteQrModalBox.setClickable(true);
        GradientDrawable boxBg = new GradientDrawable();
        boxBg.setColor(0xFF15171B);
        boxBg.setStroke(dp(1.2f), 0xFF2D313A);
        boxBg.setCornerRadius(dp(16));
        remoteQrModalBox.setBackground(boxBg);

        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(dp(640), ViewGroup.LayoutParams.WRAP_CONTENT);
        boxLp.gravity = Gravity.CENTER;
        remoteQrOverlay.addView(remoteQrModalBox, boxLp);

        FrameLayout qrWrap = new FrameLayout(this);
        GradientDrawable qBg = new GradientDrawable();
        qBg.setColor(0xFFFFFFFF);
        qBg.setCornerRadius(dp(12));
        qrWrap.setBackground(qBg);
        qrWrap.setPadding(dp(8), dp(8), dp(8), dp(8));

        largeQrImage = new ImageView(this);
        largeQrImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrWrap.addView(largeQrImage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(dp(220), dp(220));
        qLp.rightMargin = dp(26);
        remoteQrModalBox.addView(qrWrap, qLp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        remoteQrModalBox.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText("CODEX TELEFON KUMANDASI");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(0.12f);
        title.setTextColor(0xFFF3F1EC);
        info.addView(title);

        TextView desc = new TextView(this);
        desc.setText(
                "Aynı Wi-Fi ağındaki telefonunuzla karekodu okutun. Kumanda, dokunmatik yüzey, klavye ve doğrudan APK yükleyici anında tarayıcıda açılır.");
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        desc.setTextColor(0xFFA0A4AD);
        desc.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(8);
        info.addView(desc, dLp);

        remoteUrlText = new TextView(this);
        remoteUrlText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        remoteUrlText.setTypeface(Typeface.create("monospace", Typeface.BOLD));
        remoteUrlText.setTextColor(0xFFF3F1EC);
        remoteUrlText.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable uBg = new GradientDrawable();
        uBg.setColor(0xFF0E0F11);
        uBg.setStroke(dp(1), 0xFF2D313A);
        uBg.setCornerRadius(dp(8));
        remoteUrlText.setBackground(uBg);
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uLp.topMargin = dp(12);
        info.addView(remoteUrlText, uLp);

        remoteLiveStatus = new TextView(this);
        remoteLiveStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        LinearLayout.LayoutParams lsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lsLp.topMargin = dp(10);
        info.addView(remoteLiveStatus, lsLp);

        remoteGlobalStatus = new TextView(this);
        remoteGlobalStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        remoteGlobalStatus.setTextColor(0xFF8E929B);
        LinearLayout.LayoutParams gsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gsLp.topMargin = dp(4);
        info.addView(remoteGlobalStatus, gsLp);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = dp(16);
        info.addView(btnRow, brLp);

        remoteAccBtn = createModalBtn("Durumu Yenile", v -> populateRemoteQrModal());
        remoteCloseBtn = createModalBtn("✕  Kapat", v -> closeActiveOverlay());

        btnRow.addView(remoteAccBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = dp(8);
        btnRow.addView(remoteCloseBtn, clp);
    }

    private void refreshQrIfNeeded() {
        String url = CodexRemoteService.getRemoteUrl();
        if (url == null) {
            lastRenderedQrUrl = "OFFLINE";
            return;
        }
        String cacheKey = url + "|" + currentTheme.id;
        if (!cacheKey.equals(lastRenderedQrUrl)) {
            lastRenderedQrUrl = cacheKey;
            Bitmap miniBmp = QrCodeGenerator.generateAestheticBitmap(url, 320, 0xFF111317, currentTheme.primaryAccent,
                    0xFFF6F5F0);
            Bitmap largeBmp = QrCodeGenerator.generateAestheticBitmap(url, 480, 0xFF111317, currentTheme.primaryAccent,
                    0xFFF6F5F0);
            miniQrImage.setImageBitmap(miniBmp);
            largeQrImage.setImageBitmap(largeBmp);
            remoteUrlText.setText(url);
        }
    }

    private void openRemoteQrModal() {
        lastRenderedQrUrl = "";
        refreshQrIfNeeded();
        populateRemoteQrModal();
        View target = remoteAccBtn.getVisibility() == View.VISIBLE ? remoteAccBtn : remoteCloseBtn;
        showOverlay(remoteQrOverlay, target);
    }

    private void populateRemoteQrModal() {
        String url = CodexRemoteService.getRemoteUrl();
        remoteUrlText.setText(url != null ? url : "Ağ bağlantısı bulunamadı (Wi-Fi açın)");

        String client = CodexRemoteService.getLastClientInfo();
        if (!client.isEmpty()) {
            remoteLiveStatus.setText("●  Telefon bağlı (" + client + ")  •  Yalnızca aynı yerel ağ");
            remoteLiveStatus.setTextColor(0xFF84A98C);
        } else {
            remoteLiveStatus.setText("●  Sunucu hazır  •  Yalnızca aynı Wi-Fi ağında çalışır");
            remoteLiveStatus.setTextColor(0xFFD4A359);
        }

        boolean globalOn = CodexRemoteAccessibilityService.isActive();
        if (globalOn) {
            remoteGlobalStatus.setText("✓  Global Kontrol Aktif (tüm uygulamalarda çalışır)");
            remoteAccBtn.setVisibility(View.GONE);
        } else {
            remoteGlobalStatus.setText("Diğer uygulamalarda da kontrol için Erişilebilirlik iznini açın.");
            remoteAccBtn.setVisibility(View.VISIBLE);
        }
    }

    // ==================== FIXED FOCUS-TRAPPED BLUETOOTH HUB ====================

    private LinearLayout createBluetoothPill() {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(9), dp(6), dp(10), dp(6));
        pill.setFocusable(true);
        pill.setClickable(true);

        btBtnIcon = new BluetoothIconView(this);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(12), dp(13));
        iconLp.rightMargin = dp(4);
        pill.addView(btBtnIcon, iconLp);

        btBtnText = new TextView(this);
        btBtnText.setText("BT");
        btBtnText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        btBtnText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        pill.addView(btBtnText);

        styleBluetoothPill(pill, false);

        pill.setOnFocusChangeListener((v, hasFocus) -> {
            styleBluetoothPill(pill, hasFocus);
            pill.animate().scaleX(hasFocus ? 1.05f : 1.0f).scaleY(hasFocus ? 1.05f : 1.0f).setDuration(130).start();
        });
        pill.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        pill.setOnClickListener(v -> openSettingsHubAt(3));
        return pill;
    }

    private void styleBluetoothPill(LinearLayout pill, boolean focused) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(7));
        if (focused) {
            bg.setColor(currentTheme.focusStroke);
            btBtnText.setTextColor(0xFF0E0F11);
            btBtnIcon.setIconColor(0xFF0E0F11);
        } else {
            bg.setColor(currentTheme.cardSurface);
            bg.setStroke(dp(1), currentTheme.borderHairline);
            btBtnText.setTextColor(currentTheme.textPrimary);
            btBtnIcon.setIconColor(currentTheme.primaryAccent);
        }
        pill.setBackground(bg);
    }

    private void buildBluetoothOverlay() {
        btOverlay = new FrameLayout(this);
        btOverlay.setBackgroundColor(0xEB08090B);
        btOverlay.setVisibility(View.GONE);
        btOverlay.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        btOverlay.setClickable(true);
        btOverlay.setOnClickListener(v -> closeActiveOverlay());
        rootFrame.addView(btOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        btModalBox = new LinearLayout(this);
        btModalBox.setOrientation(LinearLayout.VERTICAL);
        btModalBox.setPadding(dp(26), dp(22), dp(26), dp(20));
        btModalBox.setClickable(true);
        GradientDrawable boxBg = new GradientDrawable();
        boxBg.setColor(0xFF15171B);
        boxBg.setStroke(dp(1.2f), 0xFF2E323B);
        boxBg.setCornerRadius(dp(16));
        btModalBox.setBackground(boxBg);

        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(dp(560), ViewGroup.LayoutParams.WRAP_CONTENT);
        boxLp.gravity = Gravity.CENTER;
        btOverlay.addView(btModalBox, boxLp);

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        btModalBox.addView(headerRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        BluetoothIconView hdrIcon = new BluetoothIconView(this);
        hdrIcon.setIconColor(0xFFE05A2B);
        LinearLayout.LayoutParams hiLp = new LinearLayout.LayoutParams(dp(20), dp(22));
        hiLp.rightMargin = dp(10);
        headerRow.addView(hdrIcon, hiLp);

        TextView title = new TextView(this);
        title.setText("BLUETOOTH  •  FARE & KLAVYE");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(0.12f);
        title.setTextColor(0xFFF3F1EC);
        headerRow.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        btStatusBadge = new TextView(this);
        btStatusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        btStatusBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btStatusBadge.setPadding(dp(9), dp(4), dp(9), dp(4));
        headerRow.addView(btStatusBadge);

        TextView sub = new TextView(this);
        sub.setText("Bluetooth fare veya klavyeyi eşleştirme moduna alıp aşağıdaki butona basın.");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        sub.setTextColor(0xFF8E929B);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(8);
        subLp.bottomMargin = dp(14);
        btModalBox.addView(sub, subLp);

        // Focus-wired action buttons row (explicit IDs so D-pad navigation is 100%
        // trapped & reliable!)
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.bottomMargin = dp(16);
        btModalBox.addView(btnRow, brLp);

        btPairBtn = createModalBtn("✚  Yeni Fare / Klavye Eşleştir", v -> launchBluetoothPairing());
        btToggleBtn = createModalBtn("BT Kapat", v -> toggleBluetoothAdapter());
        btCloseBtn = createModalBtn("✕  Kapat", v -> closeActiveOverlay());

        btPairBtn.setId(View.generateViewId());
        btToggleBtn.setId(View.generateViewId());
        btCloseBtn.setId(View.generateViewId());

        btPairBtn.setNextFocusRightId(btToggleBtn.getId());
        btPairBtn.setNextFocusLeftId(btCloseBtn.getId());
        btToggleBtn.setNextFocusLeftId(btPairBtn.getId());
        btToggleBtn.setNextFocusRightId(btCloseBtn.getId());
        btCloseBtn.setNextFocusLeftId(btToggleBtn.getId());
        btCloseBtn.setNextFocusRightId(btPairBtn.getId());

        btnRow.addView(btPairBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.55f));
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f);
        tLp.leftMargin = dp(8);
        btnRow.addView(btToggleBtn, tLp);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.leftMargin = dp(8);
        btnRow.addView(btCloseBtn, cLp);

        TextView devLabel = new TextView(this);
        devLabel.setText("EŞLEŞMİŞ CİHAZLAR");
        devLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        devLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        devLabel.setLetterSpacing(0.18f);
        devLabel.setTextColor(0xFF8E929B);
        LinearLayout.LayoutParams dlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlLp.bottomMargin = dp(8);
        btModalBox.addView(devLabel, dlLp);

        ScrollView devScroll = new ScrollView(this);
        devScroll.setVerticalScrollBarEnabled(false);
        btDevicesContainer = new LinearLayout(this);
        btDevicesContainer.setOrientation(LinearLayout.VERTICAL);
        devScroll.addView(btDevicesContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        btModalBox.addView(devScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(132)));

        btUsbHintView = new TextView(this);
        btUsbHintView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        btUsbHintView.setTextColor(0xFF8E929B);
        btUsbHintView.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable hintBg = new GradientDrawable();
        hintBg.setColor(0xFF101215);
        hintBg.setStroke(dp(1), 0xFF24272E);
        hintBg.setCornerRadius(dp(8));
        btUsbHintView.setBackground(hintBg);
        LinearLayout.LayoutParams uhLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uhLp.topMargin = dp(12);
        btModalBox.addView(btUsbHintView, uhLp);
    }

    private void openBluetoothHub() {
        populateBluetoothModal(true);
        showOverlay(btOverlay, btPairBtn);
    }

    private void populateBluetoothModal(boolean focusPrimary) {
        btDevicesContainer.removeAllViews();
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        boolean btOn = adapter != null && adapter.isEnabled();

        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(6));
        if (btOn) {
            btStatusBadge.setText("●  AÇIK");
            btStatusBadge.setTextColor(0xFF84A98C);
            badgeBg.setColor(0x2884A98C);
            btToggleBtn.setText("BT Kapat");
        } else {
            btStatusBadge.setText("●  KAPALI");
            btStatusBadge.setTextColor(0xFFE05A2B);
            badgeBg.setColor(0x28E05A2B);
            btToggleBtn.setText("BT Aç");
        }
        btStatusBadge.setBackground(badgeBg);

        if (btOn) {
            Set<BluetoothDevice> bonded = null;
            try {
                bonded = adapter.getBondedDevices();
            } catch (Throwable ignored) {
            }
            if (bonded == null || bonded.isEmpty()) {
                addBtEmptyRow("Henüz eşleşmiş Bluetooth cihazı yok.");
            } else {
                for (BluetoothDevice d : bonded)
                    addBtDeviceRow(d);
            }
        } else {
            addBtEmptyRow("Bluetooth kapalı. Fare veya klavye bağlamak için BT Aç'a basın.");
        }

        boolean adbOn = false;
        try {
            adbOn = Settings.Global.getInt(getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1;
        } catch (Throwable ignored) {
        }
        if (adbOn) {
            btUsbHintView.setText(
                    "USB Fare Notu: USB Hata Ayıklama açık olduğu için USB portu PC modunda. Bluetooth fareyi yukarıdan eşleştirebilir veya USB alıcılı fare için Geliştirici Seçenekleri'nden USB hata ayıklamayı kapatabilirsiniz.");
        } else {
            btUsbHintView.setText("✓  Hem Bluetooth hem USB alıcılı fare ve klavye kullanıma hazır.");
        }

        if (focusPrimary) {
            btModalBox.post(() -> btPairBtn.requestFocus());
        }
    }

    private void addBtEmptyRow(String msg) {
        TextView tv = new TextView(this);
        tv.setText(msg);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTextColor(0xFF8E929B);
        tv.setPadding(dp(12), dp(14), dp(12), dp(14));
        btDevicesContainer.addView(tv);
    }

    private void addBtDeviceRow(BluetoothDevice device) {
        String name = "Bilinmeyen Cihaz";
        String addr = "";
        String kind = "CİHAZ";
        try {
            if (device.getName() != null && !device.getName().trim().isEmpty())
                name = device.getName().trim();
            addr = device.getAddress() != null ? device.getAddress() : "";
            kind = classifyBluetoothDevice(device, name);
        } catch (Throwable ignored) {
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(10), dp(14), dp(10));
        row.setFocusable(true);
        row.setClickable(true);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView nameTv = new TextView(this);
        nameTv.setText(name);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nameTv.setTextColor(0xFFF3F1EC);
        info.addView(nameTv);

        TextView addrTv = new TextView(this);
        addrTv.setText(addr);
        addrTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        addrTv.setTextColor(0xFF8E929B);
        info.addView(addrTv);

        TextView kindBadge = new TextView(this);
        kindBadge.setText(kind);
        kindBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        kindBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        kindBadge.setLetterSpacing(0.12f);
        kindBadge.setTextColor(currentTheme.primaryAccent);
        kindBadge.setPadding(dp(9), dp(4), dp(9), dp(4));
        GradientDrawable kb = new GradientDrawable();
        kb.setColor(0xFF22252C);
        kb.setCornerRadius(dp(6));
        kindBadge.setBackground(kb);
        row.addView(kindBadge);

        styleSurfaceCard(row, false);
        row.setOnFocusChangeListener((v, f) -> {
            styleSurfaceCard(row, f);
            nameTv.setTextColor(f ? 0xFF0E0F11 : currentTheme.textPrimary);
            addrTv.setTextColor(f ? 0xFF3A3D45 : currentTheme.textSecondary);
        });
        row.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        row.setOnClickListener(v -> openSettingsHubAt(3));

        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.bottomMargin = dp(7);
        btDevicesContainer.addView(row, rLp);
    }

    private String classifyBluetoothDevice(BluetoothDevice device, String name) {
        String lower = name.toLowerCase(Locale.US);
        if (lower.contains("mouse") || lower.contains("fare") || lower.contains("mx "))
            return "FARE";
        if (lower.contains("keyb") || lower.contains("klavye") || lower.contains("k380") || lower.contains("k400"))
            return "KLAVYE";
        if (lower.contains("rc") || lower.contains("remote") || lower.contains("kumanda"))
            return "KUMANDA";
        if (lower.contains("gamepad") || lower.contains("controller") || lower.contains("xbox")
                || lower.contains("dual"))
            return "OYUN KOLU";
        BluetoothClass bc = device.getBluetoothClass();
        if (bc != null) {
            int major = bc.getMajorDeviceClass();
            if (major == BluetoothClass.Device.Major.PERIPHERAL) {
                int cls = bc.getDeviceClass();
                if ((cls & 0x0580) == 0x0580)
                    return "FARE";
                if ((cls & 0x0540) == 0x0540)
                    return "KLAVYE";
                return "FARE / KLAVYE";
            }
            if (major == BluetoothClass.Device.Major.AUDIO_VIDEO)
                return "SES";
        }
        return "BLUETOOTH";
    }

    private void launchBluetoothPairing() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter != null && !adapter.isEnabled()) {
            try {
                adapter.enable();
            } catch (Throwable ignored) {
            }
        }
        Toast.makeText(this, "Farenizi veya klavyenizi eşleştirme moduna alın…", Toast.LENGTH_SHORT).show();
        openSettingsHubAt(3);
    }

    private void toggleBluetoothAdapter() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null)
            return;
        try {
            if (adapter.isEnabled()) {
                adapter.disable();
                Toast.makeText(this, "Bluetooth kapatılıyor…", Toast.LENGTH_SHORT).show();
            } else {
                adapter.enable();
                Toast.makeText(this, "Bluetooth açılıyor…", Toast.LENGTH_SHORT).show();
            }
            handler.postDelayed(() -> {
                updateBluetoothTopBadge();
                if (btOverlay.getVisibility() == View.VISIBLE)
                    populateBluetoothModal(false);
            }, 900);
        } catch (Throwable ignored) {
        }
    }

    private void updateBluetoothTopBadge() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            btBtnText.setText("BT Off");
            return;
        }
        int count = 0;
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded != null)
                count = bonded.size();
        } catch (Throwable ignored) {
        }
        btBtnText.setText(count > 0 ? "BT (" + count + ")" : "BT");
    }

    // ==================== APP DRAWER & ACTION MODAL ====================

    private void buildAppDrawerOverlay() {
        drawerOverlay = new FrameLayout(this);
        drawerOverlay.setBackgroundColor(0xFF0C0D10);
        drawerOverlay.setVisibility(View.GONE);
        drawerOverlay.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        drawerOverlay.setClickable(true);
        rootFrame.addView(drawerOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout drawerCol = new LinearLayout(this);
        drawerCol.setOrientation(LinearLayout.VERTICAL);
        drawerCol.setPadding(dp(38), dp(24), dp(38), dp(20));
        drawerOverlay.addView(drawerCol, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.bottomMargin = dp(14);
        drawerCol.addView(header, hLp);

        TextView title = new TextView(this);
        title.setText("TÜM UYGULAMALAR");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(0.14f);
        title.setTextColor(0xFFF3F1EC);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tabAllBtn = createModalBtn("Tümü", v -> {
            drawerFilter = 0;
            populateDrawerGrid();
        });
        tabTvBtn = createModalBtn("TV", v -> {
            drawerFilter = 1;
            populateDrawerGrid();
        });
        tabMobileBtn = createModalBtn("Mobil", v -> {
            drawerFilter = 2;
            populateDrawerGrid();
        });
        TextView closeBtn = createModalBtn("✕  Kapat", v -> closeActiveOverlay());

        header.addView(tabAllBtn, marginRight(dp(8)));
        header.addView(tabTvBtn, marginRight(dp(8)));
        header.addView(tabMobileBtn, marginRight(dp(12)));
        header.addView(closeBtn);

        TextView hint = new TextView(this);
        hint.setText("OK: Aç   •   Uzun OK veya Menü: Favorilere ekle / çıkar   •   Geri: Kapat");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        hint.setTextColor(0xFF8E929B);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.bottomMargin = dp(12);
        drawerCol.addView(hint, hintLp);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        drawerCol.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        drawerGridContainer = new LinearLayout(this);
        drawerGridContainer.setOrientation(LinearLayout.VERTICAL);
        drawerGridContainer.setPadding(dp(4), dp(8), dp(4), dp(20));
        drawerGridContainer.setClipChildren(false);
        drawerGridContainer.setClipToPadding(false);
        scroll.addView(drawerGridContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void openAppDrawer() {
        drawerFilter = 0;
        View first = populateDrawerGrid();
        showOverlay(drawerOverlay, first != null ? first : tabAllBtn);
    }

    private View populateDrawerGrid() {
        drawerGridContainer.removeAllViews();

        List<AppEntry> filtered = new ArrayList<>();
        for (AppEntry e : allAppsList) {
            if (drawerFilter == 1 && !e.isTvApp)
                continue;
            if (drawerFilter == 2 && e.isTvApp)
                continue;
            filtered.add(e);
        }

        tabAllBtn.setText(drawerFilter == 0 ? "● Tümü (" + allAppsList.size() + ")" : "Tümü");
        tabTvBtn.setText(drawerFilter == 1 ? "● TV" : "TV");
        tabMobileBtn.setText(drawerFilter == 2 ? "● Mobil" : "Mobil");

        int cols = 5;
        LinearLayout currentRow = null;
        AppCardView firstCard = null;

        for (int i = 0; i < filtered.size(); i++) {
            if (i % cols == 0) {
                currentRow = new LinearLayout(this);
                currentRow.setOrientation(LinearLayout.HORIZONTAL);
                currentRow.setClipChildren(false);
                currentRow.setClipToPadding(false);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(8);
                drawerGridContainer.addView(currentRow, rLp);
            }
            AppEntry app = filtered.get(i);
            boolean isFav = favoritePackages.contains(app.packageName);
            AppEntry displayEntry = isFav
                    ? new AppEntry(app.packageName, "★ " + app.label, app.banner, app.icon,
                            app.isTvApp, app.categoryTag, app.accentColor)
                    : app;

            AppCardView card = new AppCardView(this, displayEntry, currentTheme, true, null);
            card.setOnClickListener(v -> {
                closeActiveOverlay();
                launchApp(app);
            });
            card.setOnLongClickListener(v -> {
                openActionModal(app, true, card);
                return true;
            });
            currentRow.addView(card);
            if (firstCard == null)
                firstCard = card;
        }
        return firstCard;
    }

    private void buildActionModalOverlay() {
        actionModalOverlay = new FrameLayout(this);
        actionModalOverlay.setBackgroundColor(0xE008090B);
        actionModalOverlay.setVisibility(View.GONE);
        actionModalOverlay.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        actionModalOverlay.setClickable(true);
        actionModalOverlay.setOnClickListener(v -> closeActiveOverlay());
        rootFrame.addView(actionModalOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        actionModalBox = new LinearLayout(this);
        actionModalBox.setOrientation(LinearLayout.VERTICAL);
        actionModalBox.setPadding(dp(24), dp(22), dp(24), dp(20));
        GradientDrawable boxBg = new GradientDrawable();
        boxBg.setColor(0xFF15171B);
        boxBg.setStroke(dp(1.2f), 0xFF2D313A);
        boxBg.setCornerRadius(dp(14));
        actionModalBox.setBackground(boxBg);
        actionModalBox.setClickable(true);

        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(dp(350), ViewGroup.LayoutParams.WRAP_CONTENT);
        boxLp.gravity = Gravity.CENTER;
        actionModalOverlay.addView(actionModalBox, boxLp);
    }

    private void openActionModal(AppEntry app, boolean fromDrawer, View anchorView) {
        previousOverlayForActionModal = fromDrawer ? drawerOverlay : null;
        lastFocusedBeforeOverlay = anchorView;
        actionModalBox.removeAllViews();

        TextView title = new TextView(this);
        title.setText(app.label);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setTextColor(0xFFF3F1EC);
        actionModalBox.addView(title);

        TextView pkgTv = new TextView(this);
        pkgTv.setText(app.categoryTag + "  •  " + app.packageName);
        pkgTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        pkgTv.setTextColor(0xFF8E929B);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.topMargin = dp(3);
        pLp.bottomMargin = dp(14);
        actionModalBox.addView(pkgTv, pLp);

        boolean isFav = favoritePackages.contains(app.packageName);
        int favIndex = favoritePackages.indexOf(app.packageName);
        List<View> buttons = new ArrayList<>();

        buttons.add(addActionRow("▸  Uygulamayı Aç", v -> {
            closeActiveOverlay();
            launchApp(app);
        }));

        if (!fromDrawer && isFav) {
            if (favIndex > 0) {
                buttons.add(addActionRow("◀  Sola Taşı", v -> {
                    Collections.swap(favoritePackages, favIndex, favIndex - 1);
                    saveFavoritesList();
                    closeActiveOverlay();
                    rebuildFavoritesDock(app.packageName);
                }));
            }
            if (favIndex < favoritePackages.size() - 1) {
                buttons.add(addActionRow("▶  Sağa Taşı", v -> {
                    Collections.swap(favoritePackages, favIndex, favIndex + 1);
                    saveFavoritesList();
                    closeActiveOverlay();
                    rebuildFavoritesDock(app.packageName);
                }));
            }
        }

        if (isFav) {
            buttons.add(addActionRow("✕  Favorilerden Çıkar", v -> {
                favoritePackages.remove(app.packageName);
                saveFavoritesList();
                closeActiveOverlay();
                rebuildFavoritesDock(null);
                if (activeOverlay == drawerOverlay)
                    populateDrawerGrid();
            }));
        } else {
            buttons.add(addActionRow("★  Favorilere Ekle", v -> {
                favoritePackages.add(app.packageName);
                saveFavoritesList();
                closeActiveOverlay();
                rebuildFavoritesDock(app.packageName);
                if (activeOverlay == drawerOverlay)
                    populateDrawerGrid();
                Toast.makeText(this, app.label + " favorilere eklendi", Toast.LENGTH_SHORT).show();
            }));
        }

        buttons.add(addActionRow("Arka Planda Durdur", v -> {
            closeActiveOverlay();
            try {
                ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
                if (am != null)
                    am.killBackgroundProcesses(app.packageName);
                Toast.makeText(this, app.label + " durduruldu", Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {
            }
        }));
        buttons.add(addActionRow("Kapat", v -> closeActiveOverlay()));

        showOverlay(actionModalOverlay, buttons.isEmpty() ? null : buttons.get(0));
    }

    private TextView addActionRow(String text, View.OnClickListener click) {
        TextView btn = createModalBtn(text, click);
        btn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(7);
        actionModalBox.addView(btn, lp);
        return btn;
    }

    // ==================== SHARED MATTE BUTTON & CARD STYLING ====================

    private TextView createTopPill(String text, View.OnClickListener clickListener) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setPadding(dp(10), dp(6), dp(10), dp(6));
        tv.setFocusable(true);
        tv.setClickable(true);
        tv.setGravity(Gravity.CENTER);
        stylePill(tv, false);

        tv.setOnFocusChangeListener((v, hasFocus) -> {
            stylePill(tv, hasFocus);
            tv.animate().scaleX(hasFocus ? 1.05f : 1.0f).scaleY(hasFocus ? 1.05f : 1.0f).setDuration(130).start();
        });
        tv.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        tv.setOnClickListener(clickListener);
        return tv;
    }

    private void stylePill(TextView tv, boolean focused) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(99));
        if (focused) {
            bg.setColor(currentTheme.cardSurfaceFocused);
            bg.setStroke(dp(1.8f), currentTheme.focusStroke);
            tv.setTextColor(currentTheme.textPrimary);
        } else {
            bg.setColor(0x4A181B22);
            bg.setStroke(dp(1f), 0x22FFFFFF);
            tv.setTextColor(currentTheme.textSecondary);
        }
        tv.setBackground(bg);
    }

    private TextView createModalBtn(String text, View.OnClickListener listener) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(14), dp(9.5f), dp(14), dp(9.5f));
        tv.setFocusable(true);
        tv.setClickable(true);
        styleModalBtn(tv, false);
        tv.setOnFocusChangeListener((v, f) -> styleModalBtn(tv, f));
        tv.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
        tv.setOnClickListener(listener);
        return tv;
    }

    private void styleModalBtn(TextView btn, boolean focused) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(8));
        if (focused) {
            bg.setColor(currentTheme.focusStroke);
            btn.setTextColor(0xFF0E0F11);
        } else {
            bg.setColor(0xFF202329);
            bg.setStroke(dp(1), 0xFF323640);
            btn.setTextColor(0xFFF3F1EC);
        }
        btn.setBackground(bg);
    }

    private void styleSurfaceCard(View card, boolean focused) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(10));
        if (focused) {
            bg.setColor(currentTheme.focusStroke);
            bg.setStroke(dp(1.5f), currentTheme.focusStroke);
        } else {
            bg.setColor(currentTheme.cardSurface);
            bg.setStroke(dp(1), currentTheme.borderHairline);
        }
        card.setBackground(bg);
    }

    // ==================== APPS, FAVORITES & THEME ====================

    private int activeAccent() {
        return (currentTheme.adaptiveSubtle && focusedApp != null)
                ? focusedApp.accentColor
                : currentTheme.primaryAccent;
    }

    private void reloadAppsAndRebuild() {
        loadInstalledApps();
        loadFavoritesList();
        rebuildFavoritesDock(null);
        if (activeOverlay == drawerOverlay)
            populateDrawerGrid();
    }

    private void loadInstalledApps() {
        PackageManager pm = getPackageManager();
        String selfPkg = getPackageName();
        allAppsMap.clear();
        allAppsList.clear();

        Set<String> tvPackages = new HashSet<>();
        Intent tvIntent = new Intent(Intent.ACTION_MAIN);
        tvIntent.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(tvIntent, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(selfPkg))
                continue;
            tvPackages.add(pkg);
            addResolveInfo(pm, ri, true);
        }

        Intent mobileIntent = new Intent(Intent.ACTION_MAIN);
        mobileIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(mobileIntent, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(selfPkg) || allAppsMap.containsKey(pkg) || pkg.equals("com.android.tv.settings"))
                continue;
            addResolveInfo(pm, ri, tvPackages.contains(pkg));
        }

        allAppsList.addAll(allAppsMap.values());
        Collections.sort(allAppsList, (a, b) -> a.label.compareToIgnoreCase(b.label));
    }

    private void addResolveInfo(PackageManager pm, ResolveInfo ri, boolean isTv) {
        String pkg = ri.activityInfo.packageName;
        CharSequence labelCs = ri.loadLabel(pm);
        String label = labelCs != null ? labelCs.toString().trim() : pkg;

        Drawable banner = null;
        try {
            banner = ri.activityInfo.loadBanner(pm);
            if (banner == null)
                banner = pm.getApplicationInfo(pkg, 0).loadBanner(pm);
        } catch (Throwable ignored) {
        }

        Drawable icon = null;
        try {
            icon = ri.loadIcon(pm);
        } catch (Throwable ignored) {
        }

        String tag = classifyApp(pkg, isTv);
        int accent = ColorExtractor.extractAccent(icon != null ? icon : banner, pkg);
        allAppsMap.put(pkg, new AppEntry(pkg, label, banner, icon, isTv, tag, accent));
    }

    private String classifyApp(String pkg, boolean isTv) {
        String p = pkg.toLowerCase(Locale.US);
        if (p.contains("netflix") || p.contains("youtube") || p.contains("tod") || p.contains("beonetv")
                || p.contains("turkcell") || p.contains("wbd") || p.contains("appletv")
                || p.contains("amazonvideo") || p.contains("puhutv") || p.contains("disney")) {
            return "STREAMING";
        }
        if (p.contains("cromite") || p.contains("chrome") || p.contains("browser"))
            return "TARAYICI";
        if (p.contains("vending") || p.contains("fdroid") || p.contains("aurora"))
            return "MAĞAZA";
        if (p.contains("vlc") || p.contains("nova") || p.contains("jellyfin") || p.contains("kodi"))
            return "MEDYA";
        return isTv ? "TV UYGULAMASI" : "MOBİL UYGULAMA";
    }

    private void loadFavoritesList() {
        favoritePackages.clear();
        String saved = prefs.getString(KEY_FAVORITES, null);
        if (saved != null && !saved.trim().isEmpty()) {
            for (String pkg : saved.split(",")) {
                String clean = pkg.trim();
                if (!clean.isEmpty() && allAppsMap.containsKey(clean) && !favoritePackages.contains(clean)) {
                    favoritePackages.add(clean);
                }
            }
        }
        if (favoritePackages.isEmpty()) {
            for (String pkg : DEFAULT_PRIORITY_PACKAGES) {
                if (allAppsMap.containsKey(pkg) && !favoritePackages.contains(pkg))
                    favoritePackages.add(pkg);
            }
            for (AppEntry e : allAppsList) {
                if (favoritePackages.size() >= 11)
                    break;
                if (!favoritePackages.contains(e.packageName))
                    favoritePackages.add(e.packageName);
            }
            saveFavoritesList();
        }
    }

    private void saveFavoritesList() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < favoritePackages.size(); i++) {
            if (i > 0)
                sb.append(",");
            sb.append(favoritePackages.get(i));
        }
        prefs.edit().putString(KEY_FAVORITES, sb.toString()).apply();
    }

    private void rebuildFavoritesDock(String focusPackage) {
        favContainer.removeAllViews();
        favCards.clear();

        int idxCounter = 0;
        for (String pkg : favoritePackages) {
            AppEntry app = allAppsMap.get(pkg);
            if (app == null)
                continue;
            final int cardIndex = idxCounter++;
            AppCardView card = new AppCardView(this, app, currentTheme, compactCards, (entry, c) -> {
                onFocusedAppChanged(entry, cardIndex);
                centerCardInScrollView(c);
            });
            card.setOnClickListener(v -> launchApp(app));
            card.setOnLongClickListener(v -> {
                openActionModal(app, false, card);
                return true;
            });
            favContainer.addView(card);
            favCards.add(card);
        }

        favCountView.setText(favCards.size() + " " + CodexI18n.s(this, "app_unit"));
        rebuildDockDots();

        AppCardView targetCard = null;
        int targetIdx = 0;
        if (focusPackage != null) {
            for (int i = 0; i < favCards.size(); i++) {
                if (favCards.get(i).getEntry().packageName.equals(focusPackage)) {
                    targetCard = favCards.get(i);
                    targetIdx = i;
                    break;
                }
            }
        }
        if (targetCard == null && !favCards.isEmpty()) {
            targetCard = favCards.get(0);
            targetIdx = 0;
        }
        if (targetCard != null) {
            final AppCardView fc = targetCard;
            onFocusedAppChanged(fc.getEntry(), targetIdx);
            if (activeOverlay == null)
                favScrollView.post(fc::requestFocus);
        }
    }

    private void rebuildDockDots() {
        dockDotsContainer.removeAllViews();
        int count = favCards.size();
        int accent = activeAccent();
        for (int i = 0; i < count; i++) {
            boolean active = (i == focusedIndex);
            View dot = new View(this);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(99));
            bg.setColor(active ? accent : 0xFF2D3038);
            dot.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    dp(active ? 18 : 5), dp(4));
            lp.setMargins(dp(3), 0, dp(3), 0);
            dockDotsContainer.addView(dot, lp);
        }
    }

    private void centerCardInScrollView(View card) {
        favScrollView.post(() -> {
            int scrollW = favScrollView.getWidth();
            if (scrollW <= 0)
                return;
            int targetX = card.getLeft() - (scrollW - card.getWidth()) / 2;
            favScrollView.smoothScrollTo(Math.max(0, targetX), 0);
        });
    }

    private void onFocusedAppChanged(AppEntry app, int index) {
        focusedApp = app;
        focusedIndex = index;
        backgroundView.animateAccentTo(app.accentColor);
        spotlightCard.bindApp(app, index, favCards.size());
        applyAccentHighlights(activeAccent());
        rebuildDockDots();
        if (homeScrollView != null) {
            homeScrollView.smoothScrollTo(0, 0);
        }
    }

    private void applyAccentHighlights(int accent) {
        codexLogo.setColors(accent, currentTheme.textPrimary);
        brandWordmark.setTextColor(currentTheme.textPrimary);
        greetingView.setTextColor(currentTheme.textSecondary);
        clockView.setTextColor(currentTheme.textPrimary);
        secondsView.setTextColor(currentTheme.textSecondary);
        dateView.setTextColor(currentTheme.textSecondary);
        favTitleView.setTextColor(currentTheme.textPrimary);
        favCountView.setTextColor(currentTheme.textSecondary);

        GradientDrawable tvTagBg = new GradientDrawable();
        tvTagBg.setCornerRadius(dp(4));
        tvTagBg.setColor(accent);
        tvTagBadge.setBackground(tvTagBg);
        tvTagBadge.setTextColor(ColorExtractor.contrastTextColor(accent));

        GradientDrawable pillSurface = new GradientDrawable();
        pillSurface.setColor(currentTheme.cardSurface);
        pillSurface.setStroke(dp(1), currentTheme.borderHairline);
        pillSurface.setCornerRadius(dp(7));
        telemetryView.setBackground(pillSurface);
        telemetryView.setTextColor(currentTheme.textSecondary);

        weatherPill.setBackground(null);
        weatherPill.setTextColor(currentTheme.textSecondary);

        secondsBar.setColors(accent, accent);
        styleMiniQrCard(miniQrCard, miniQrCard.hasFocus());

        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(accent);
        favDot.setBackground(dotBg);

        if (homeYtTitle != null)
            homeYtTitle.setTextColor(currentTheme.textPrimary);
        if (homeYtMeta != null)
            homeYtMeta.setTextColor(currentTheme.textSecondary);
        if (homePlatformsTitle != null)
            homePlatformsTitle.setTextColor(currentTheme.textPrimary);
        if (homePersonalTitle != null)
            homePersonalTitle.setTextColor(currentTheme.textPrimary);
        if (homeUsbTitle != null)
            homeUsbTitle.setTextColor(currentTheme.textPrimary);
        if (homeUsbMeta != null)
            homeUsbMeta.setTextColor(currentTheme.textSecondary);
        if (homeLiveTvTitle != null)
            homeLiveTvTitle.setTextColor(currentTheme.textPrimary);
        if (homeLiveTvMeta != null)
            homeLiveTvMeta.setTextColor(currentTheme.textSecondary);
        if (homeToolsTitle != null)
            homeToolsTitle.setTextColor(currentTheme.textPrimary);
        if (homeDeviceTitle != null)
            homeDeviceTitle.setTextColor(currentTheme.textPrimary);
        for (View d : new View[] { homeYtDot, homePlatformsDot, homeLiveTvDot, homePersonalDot,
                homeUsbDot, homeToolsDot, homeDeviceDot }) {
            if (d != null) {
                GradientDrawable db = new GradientDrawable();
                db.setShape(GradientDrawable.OVAL);
                db.setColor(accent);
                d.setBackground(db);
            }
        }
    }

    private void cycleTheme() {
        int idx = (ThemePreset.indexOf(currentTheme.id) + 1) % ThemePreset.PRESETS.length;
        currentTheme = ThemePreset.PRESETS[idx];
        prefs.edit().putString(KEY_THEME, currentTheme.id).apply();
        applyThemeToUi();
        Toast.makeText(this, "Tema: " + currentTheme.displayName, Toast.LENGTH_SHORT).show();
    }

    private void applyThemeToUi() {
        backgroundView.setThemePreset(currentTheme);
        spotlightCard.setThemePreset(currentTheme);
        for (AppCardView c : favCards)
            c.setThemePreset(currentTheme);
        if (focusedApp != null) {
            backgroundView.animateAccentTo(focusedApp.accentColor);
            spotlightCard.bindApp(focusedApp, focusedIndex, favCards.size());
        }
        applyAccentHighlights(activeAccent());
        rebuildDockDots();
        stylePill(liveTvBtn, liveTvBtn.hasFocus());
        stylePill(mirrorBtn, mirrorBtn.hasFocus());
        stylePill(storeBtn, storeBtn.hasFocus());
        stylePill(remoteBtn, remoteBtn.hasFocus());
        styleBluetoothPill(btBtn, btBtn.hasFocus());
        stylePill(appsBtn, appsBtn.hasFocus());
        stylePill(settingsBtn, settingsBtn.hasFocus());
        if (!homeYtVideos.isEmpty())
            renderHomeYoutubeCards();
        rebuildHomePlatformsRail();
        if (!homeLiveChannels.isEmpty())
            renderHomeLiveTvCards();
        rebuildHomePersonalRail();
        renderHomeUsbCards(CodexI18n.isTr(this));
        rebuildHomeToolsRail();
        rebuildHomeDeviceRail();
    }

    private void launchApp(AppEntry app) {
        cancelAndStopYoutubePreview();
        PackageManager pm = getPackageManager();
        Intent intent = pm.getLeanbackLaunchIntentForPackage(app.packageName);
        if (intent == null)
            intent = pm.getLaunchIntentForPackage(app.packageName);
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(intent);
            } catch (Throwable e) {
                Toast.makeText(this, "Açılamadı: " + app.label, Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void refreshWeatherIfNeeded() {
        long now = System.currentTimeMillis();
        if (now - lastWeatherFetchMs < 30 * 60 * 1000L)
            return;
        lastWeatherFetchMs = now;
        WeatherFetcher.fetchAsync(this, summary -> handler.post(() -> {
            if (summary != null && !summary.isEmpty())
                weatherPill.setText(summary);
        }));
    }

    private void updateClockAndTelemetry() {
        Date now = new Date();
        Calendar cal = Calendar.getInstance();
        Locale activeLoc = CodexI18n.getActiveLocale(this);
        SimpleDateFormat hm = new SimpleDateFormat("HH:mm", activeLoc);
        SimpleDateFormat ss = new SimpleDateFormat(":ss", activeLoc);
        SimpleDateFormat dateFmt = new SimpleDateFormat("d MMMM EEEE", activeLoc);

        clockView.setText(hm.format(now));
        secondsView.setText(ss.format(now));
        secondsBar.setSeconds(cal.get(Calendar.SECOND));
        dateView.setText(dateFmt.format(now).toUpperCase(activeLoc));

        int hour = cal.get(Calendar.HOUR_OF_DAY);
        greetingView.setText("•  " + CodexI18n.greeting(this, hour));

        String ramText = "";
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            if (am != null) {
                am.getMemoryInfo(mi);
                ramText = (mi.availMem / (1024L * 1024L)) + " MB " + CodexI18n.s(this, "free_ram");
            }
        } catch (Throwable ignored) {
        }

        String netText = CodexI18n.isTr(this) ? "Çevrimdışı" : "Offline";
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null) {
                NetworkInfo ni = cm.getActiveNetworkInfo();
                if (ni != null && ni.isConnected()) {
                    netText = ni.getType() == ConnectivityManager.TYPE_ETHERNET ? "Ethernet" : "Wi-Fi";
                }
            }
        } catch (Throwable ignored) {
        }

        telemetryView.setText(netText + (ramText.isEmpty() ? "" : "  •  " + ramText));
    }

    private LinearLayout.LayoutParams marginRight(int rightPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = rightPx;
        return lp;
    }

    private int dp(float v) {
        return Math.round(v * density);
    }
}