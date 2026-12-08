package com.custom.miboxlauncher;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * CODEX LIVE TV — Unified matte-industrial live player with:
 * - Instant Up/Down zapping
 * - Slide-in Left Channel Drawer over live video (Left key)
 * - Favorite channel starring (Right key / OSD button)
 * - Fit / 16:9 Fill aspect ratio toggle
 * - Live video resolution badge + live clock + smart 10s connection timeout
 * - Native CODEX TV phone remote support
 */
public class TvPlayerActivity extends Activity implements SurfaceHolder.Callback, CodexRemoteService.ForegroundHandler {

    private static List<LiveTvRepository.Channel> activePlaylist = Collections.emptyList();
    private static int activeIndex = 0;

    public static void launch(Activity parent, List<LiveTvRepository.Channel> playlist, int startIndex) {
        activePlaylist = playlist != null ? playlist : Collections.emptyList();
        activeIndex = Math.max(0, Math.min(startIndex, Math.max(0, activePlaylist.size() - 1)));
        Intent i = new Intent(parent, TvPlayerActivity.class);
        parent.startActivity(i);
    }

    private float density;
    private ThemePreset theme;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Locale trLocale = new Locale("tr", "TR");

    private SurfaceView surfaceView;
    private SurfaceHolder surfaceHolder;
    private boolean surfaceReady = false;
    private MediaPlayer mediaPlayer;
    private boolean fillScreenMode = false;
    private int videoW = 0;
    private int videoH = 0;

    // HLS High-Resolution Engine & Manual Quality Switcher state
    private int playRequestSeq = 0;
    private HlsQualityResolver.ResolvedPlaylist currentResolved = null;
    private int currentVariantIndex = -1;
    private boolean usingFallbackMaster = false;
    private int preferredQualityHeight = 0; // 0 = MAX (4K / 1440p / 1080p+)
    private boolean playerPrepared = false;
    private int lastBufferPosMs = -1;

    private final Runnable bufferWatchdog = new Runnable() {
        @Override
        public void run() {
            if (loadingBox == null || loadingBox.getVisibility() != View.VISIBLE || mediaPlayer == null || !playerPrepared) {
                return;
            }
            try {
                int pos = mediaPlayer.getCurrentPosition();
                if (mediaPlayer.isPlaying() && lastBufferPosMs >= 0 && pos > lastBufferPosMs) {
                    loadingBox.setVisibility(View.GONE);
                    return;
                }
                lastBufferPosMs = pos;
            } catch (Throwable ignored) {}
            handler.postDelayed(this, 650);
        }
    };

    // Top HUD bar (CODEX LIVE TV brand + live clock)
    private LinearLayout topHud;
    private TextView topClock;

    // Bottom OSD bar (Channel Info + Quick Controls)
    private LinearLayout osdContainer;
    private TextView osdNum;
    private TextView osdTitle;
    private TextView osdMeta;
    private TextView osdResBadge;
    private TextView osdQualityBtn;
    private TextView osdFavBtn;
    private TextView osdAspectBtn;
    private TextView osdListBtn;

    // Slide-in Left Channel Drawer over live video
    private FrameLayout drawerOverlay;
    private LinearLayout drawerPanel;
    private ScrollView drawerScroll;
    private LinearLayout drawerListContainer;
    private final List<LinearLayout> drawerRows = new ArrayList<>();

    // Slide-in Right Quality Switcher Drawer over live video
    private FrameLayout qualityOverlay;
    private LinearLayout qualityPanel;
    private ScrollView qualityScroll;
    private LinearLayout qualityListContainer;
    private TextView qualityLiveSummary;

    // Buffering & Error overlays
    private LinearLayout loadingBox;
    private TextView loadingText;
    private LinearLayout errorBox;
    private TextView errorMsg;
    private TextView errNextBtn;

    private final Runnable hideOsdTask = () -> {
        if (drawerOverlay.getVisibility() == View.VISIBLE
            || (qualityOverlay != null && qualityOverlay.getVisibility() == View.VISIBLE)
            || errorBox.getVisibility() == View.VISIBLE) return;
        topHud.animate().alpha(0f).setDuration(260).withEndAction(() -> topHud.setVisibility(View.GONE)).start();
        osdContainer.animate().alpha(0f).setDuration(260).withEndAction(() -> osdContainer.setVisibility(View.GONE)).start();
    };

    private final Runnable connectTimeoutTask = () -> {
        if (loadingBox.getVisibility() == View.VISIBLE) {
            loadingBox.setVisibility(View.GONE);
            showErrorOverlay("Yayın zaman aşımına uğradı — bu kanal şu an erişilebilir olmayabilir.");
        }
    };

    private final Runnable clockTicker = new Runnable() {
        @Override
        public void run() {
            if (topClock != null) {
                topClock.setText(new SimpleDateFormat("HH:mm", trLocale).format(new Date()));
            }
            handler.postDelayed(this, 10000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        density = getResources().getDisplayMetrics().density;

        SharedPreferences prefs = getSharedPreferences("codex_tv_prefs_v4", MODE_PRIVATE);
        theme = ThemePreset.byId(prefs.getString("theme_id", "graphite"));
        preferredQualityHeight = LiveTvRepository.getPreferredQualityHeight(this);

        if (activePlaylist.isEmpty()) {
            finish();
            return;
        }
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        CodexRemoteService.setForegroundHandler(this);
        handler.removeCallbacks(clockTicker);
        clockTicker.run();
    }

    @Override
    protected void onPause() {
        super.onPause();
        CodexRemoteService.setForegroundHandler(null);
        handler.removeCallbacks(clockTicker);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        CodexRemoteService.setForegroundHandler(null);
        handler.removeCallbacks(hideOsdTask);
        handler.removeCallbacks(connectTimeoutTask);
        handler.removeCallbacks(bufferWatchdog);
        handler.removeCallbacks(clockTicker);
        releasePlayer();
    }

    // ==================== PHONE REMOTE HOOK ====================

    @Override
    public boolean handleKey(String code) {
        if ("BACK".equals(code)) {
            onBackPressed();
            return true;
        }
        if (drawerOverlay.getVisibility() == View.VISIBLE
            || (qualityOverlay != null && qualityOverlay.getVisibility() == View.VISIBLE)
            || errorBox.getVisibility() == View.VISIBLE) {
            if (drawerOverlay.getVisibility() == View.VISIBLE && "RIGHT".equals(code)) {
                closeChannelDrawer();
                return true;
            }
            if (qualityOverlay != null && qualityOverlay.getVisibility() == View.VISIBLE && "LEFT".equals(code)) {
                View cur = getCurrentFocus();
                View left = cur != null ? cur.focusSearch(View.FOCUS_LEFT) : null;
                if (left != null && isDescendantOf(left, qualityPanel)) {
                    left.requestFocus();
                } else {
                    closeQualityDrawer();
                }
                return true;
            }
            View cur = getCurrentFocus();
            if ("OK".equals(code)) {
                if (cur != null) cur.performClick();
                return true;
            }
            int dir = View.FOCUS_DOWN;
            if ("UP".equals(code)) dir = View.FOCUS_UP;
            else if ("LEFT".equals(code)) dir = View.FOCUS_LEFT;
            else if ("RIGHT".equals(code)) dir = View.FOCUS_RIGHT;
            if (cur != null) {
                View next = cur.focusSearch(dir);
                if (next != null) next.requestFocus();
            }
            return true;
        }
        if ("UP".equals(code)) { zap(-1); return true; }
        if ("DOWN".equals(code)) { zap(1); return true; }
        if ("LEFT".equals(code)) { openChannelDrawer(); return true; }
        if ("RIGHT".equals(code)) { openQualityDrawer(); return true; }
        if ("OK".equals(code)) {
            if (osdContainer.getVisibility() == View.VISIBLE) hideOsdImmediate();
            else showOsd();
            return true;
        }
        if ("MENU".equals(code)) { toggleAspectMode(); return true; }
        return false;
    }

    @Override
    public String handleAction(String cmd) {
        return "CODEX LIVE TV";
    }

    // ==================== UI CONSTRUCTION ====================

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        setContentView(root);

        surfaceView = new SurfaceView(this);
        FrameLayout.LayoutParams svLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        );
        svLp.gravity = Gravity.CENTER;
        root.addView(surfaceView, svLp);
        surfaceHolder = surfaceView.getHolder();
        surfaceHolder.addCallback(this);

        // Tap anywhere on screen (mouse/touch) toggles OSD cleanly
        surfaceView.setOnClickListener(v -> {
            if (drawerOverlay.getVisibility() == View.VISIBLE) {
                closeChannelDrawer();
            } else if (qualityOverlay != null && qualityOverlay.getVisibility() == View.VISIBLE) {
                closeQualityDrawer();
            } else if (osdContainer.getVisibility() == View.VISIBLE) {
                hideOsdImmediate();
            } else {
                showOsd();
            }
        });

        // 1. TOP BRAND HUD (CODEX LIVE TV + Live Clock)
        topHud = new LinearLayout(this);
        topHud.setOrientation(LinearLayout.HORIZONTAL);
        topHud.setGravity(Gravity.CENTER_VERTICAL);
        topHud.setPadding(dp(28), dp(18), dp(28), dp(14));
        GradientDrawable topGrad = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[] { 0xD80A0B0D, 0x000A0B0D }
        );
        topHud.setBackground(topGrad);

        CodexLogoView logo = new CodexLogoView(this);
        logo.setColors(theme.primaryAccent, theme.textPrimary);
        LinearLayout.LayoutParams lgLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        lgLp.rightMargin = dp(8);
        topHud.addView(logo, lgLp);

        TextView brand = new TextView(this);
        brand.setText("CODEX");
        brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        brand.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        brand.setLetterSpacing(0.22f);
        brand.setTextColor(theme.textPrimary);
        topHud.addView(brand);

        TextView liveTag = new TextView(this);
        liveTag.setText("LIVE TV");
        liveTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        liveTag.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        liveTag.setLetterSpacing(0.14f);
        liveTag.setTextColor(ColorExtractor.contrastTextColor(theme.primaryAccent));
        liveTag.setPadding(dp(7), dp(2.5f), dp(7), dp(2.5f));
        GradientDrawable ltBg = new GradientDrawable();
        ltBg.setColor(theme.primaryAccent);
        ltBg.setCornerRadius(dp(4));
        liveTag.setBackground(ltBg);
        LinearLayout.LayoutParams ltLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        ltLp.leftMargin = dp(8);
        topHud.addView(liveTag, ltLp);

        topHud.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1f));

        topClock = new TextView(this);
        topClock.setText("00:00");
        topClock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        topClock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        topClock.setTextColor(theme.textPrimary);
        topHud.addView(topClock);

        root.addView(topHud, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP
        ));

        // 2. BOTTOM MATTE CINEMA OSD BAR
        osdContainer = new LinearLayout(this);
        osdContainer.setOrientation(LinearLayout.VERTICAL);
        osdContainer.setPadding(dp(22), dp(16), dp(22), dp(15));
        GradientDrawable osdBg = new GradientDrawable();
        osdBg.setColor(0xEB121418);
        osdBg.setStroke(dp(1), theme.borderHairline);
        osdBg.setCornerRadius(dp(14));
        osdContainer.setBackground(osdBg);

        LinearLayout infoRow = new LinearLayout(this);
        infoRow.setOrientation(LinearLayout.HORIZONTAL);
        infoRow.setGravity(Gravity.CENTER_VERTICAL);
        osdContainer.addView(infoRow, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        osdNum = new TextView(this);
        osdNum.setText("01");
        osdNum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        osdNum.setTypeface(Typeface.create("monospace", Typeface.BOLD));
        osdNum.setTextColor(theme.primaryAccent);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        nLp.rightMargin = dp(16);
        infoRow.addView(osdNum, nLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        infoRow.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        osdTitle = new TextView(this);
        osdTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        osdTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        osdTitle.setTextColor(theme.textPrimary);
        osdTitle.setSingleLine(true);
        osdTitle.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(osdTitle);

        osdMeta = new TextView(this);
        osdMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        osdMeta.setTextColor(theme.textSecondary);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        mLp.topMargin = dp(2);
        titleCol.addView(osdMeta, mLp);

        osdResBadge = new TextView(this);
        osdResBadge.setText("CANLI");
        osdResBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        osdResBadge.setTypeface(Typeface.create("monospace", Typeface.BOLD));
        osdResBadge.setTextColor(theme.textPrimary);
        osdResBadge.setPadding(dp(10), dp(5), dp(10), dp(5));
        osdResBadge.setClickable(true);
        osdResBadge.setOnClickListener(v -> openQualityDrawer());
        styleResBadge(0);
        infoRow.addView(osdResBadge, marginRight(dp(9)));

        // Quick Action Row inside OSD (mouse + remote hints!)
        osdListBtn = createOsdChip("◀  Kanallar", v -> openChannelDrawer());
        osdQualityBtn = createOsdChip("▶  Kalite", v -> openQualityDrawer());
        osdFavBtn = createOsdChip("☆  Favori", v -> toggleCurrentFavorite());
        osdAspectBtn = createOsdChip("Ekran: Orantılı", v -> toggleAspectMode());
        TextView osdExtBtn = createOsdChip("Harici", v -> openExternalPlayer());

        infoRow.addView(osdListBtn, marginRight(dp(6)));
        infoRow.addView(osdQualityBtn, marginRight(dp(6)));
        infoRow.addView(osdFavBtn, marginRight(dp(6)));
        infoRow.addView(osdAspectBtn, marginRight(dp(6)));
        infoRow.addView(osdExtBtn);

        TextView keyGuide = new TextView(this);
        keyGuide.setText("▲ / ▼ Kanal Değiştir   •   ◀ Sol: Kanal Listesi   •   ▶ Sağ: Çözünürlük / Kalite   •   Menü: Ekran Oranı   •   Geri: Çık");
        keyGuide.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        keyGuide.setTextColor(theme.textSecondary);
        LinearLayout.LayoutParams kgLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        kgLp.topMargin = dp(10);
        osdContainer.addView(keyGuide, kgLp);

        FrameLayout.LayoutParams osdLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM
        );
        osdLp.setMargins(dp(30), 0, dp(30), dp(24));
        root.addView(osdContainer, osdLp);

        // 3. BUFFERING INDICATOR
        loadingBox = new LinearLayout(this);
        loadingBox.setOrientation(LinearLayout.HORIZONTAL);
        loadingBox.setGravity(Gravity.CENTER_VERTICAL);
        loadingBox.setPadding(dp(20), dp(13), dp(22), dp(13));
        GradientDrawable loadBg = new GradientDrawable();
        loadBg.setColor(0xE614161A);
        loadBg.setStroke(dp(1), theme.borderHairline);
        loadBg.setCornerRadius(dp(10));
        loadingBox.setBackground(loadBg);

        ProgressBar pb = new ProgressBar(this);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(dp(24), dp(24));
        pbLp.rightMargin = dp(12);
        loadingBox.addView(pb, pbLp);

        loadingText = new TextView(this);
        loadingText.setText("Yayın bağlanıyor…");
        loadingText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        loadingText.setTextColor(theme.textPrimary);
        loadingBox.addView(loadingText);

        root.addView(loadingBox, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER
        ));

        // 4. ERROR RECOVERY CARD
        errorBox = new LinearLayout(this);
        errorBox.setOrientation(LinearLayout.VERTICAL);
        errorBox.setGravity(Gravity.CENTER_HORIZONTAL);
        errorBox.setPadding(dp(28), dp(22), dp(28), dp(22));
        errorBox.setVisibility(View.GONE);
        GradientDrawable errBg = new GradientDrawable();
        errBg.setColor(0xF214161A);
        errBg.setStroke(dp(1.2f), theme.borderHairline);
        errBg.setCornerRadius(dp(14));
        errorBox.setBackground(errBg);

        errorMsg = new TextView(this);
        errorMsg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        errorMsg.setTextColor(theme.textPrimary);
        errorMsg.setGravity(Gravity.CENTER);
        errorBox.addView(errorMsg);

        LinearLayout errBtns = new LinearLayout(this);
        errBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ebLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        ebLp.topMargin = dp(16);
        errorBox.addView(errBtns, ebLp);

        errNextBtn = createFocusBtn("Sonraki Kanal ▸", v -> zap(1));
        TextView errRetry = createFocusBtn("Tekrar Dene", v -> playChannel(activeIndex));
        TextView errList = createFocusBtn("Kanal Listesi", v -> { errorBox.setVisibility(View.GONE); openChannelDrawer(); });
        TextView errExt = createFocusBtn("Harici Oynatıcı", v -> openExternalPlayer());

        errBtns.addView(errNextBtn, marginRight(dp(8)));
        errBtns.addView(errRetry, marginRight(dp(8)));
        errBtns.addView(errList, marginRight(dp(8)));
        errBtns.addView(errExt);

        root.addView(errorBox, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER
        ));

        // 5. SLIDE-IN LIVE LEFT CHANNEL DRAWER
        buildChannelDrawer(root);

        // 6. SLIDE-IN LIVE RIGHT QUALITY DRAWER
        buildQualityDrawer(root);
    }

    private void buildChannelDrawer(FrameLayout root) {
        drawerOverlay = new FrameLayout(this);
        drawerOverlay.setBackgroundColor(0x88000000);
        drawerOverlay.setVisibility(View.GONE);
        drawerOverlay.setClickable(true);
        drawerOverlay.setOnClickListener(v -> closeChannelDrawer());
        root.addView(drawerOverlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        drawerPanel = new LinearLayout(this);
        drawerPanel.setOrientation(LinearLayout.VERTICAL);
        drawerPanel.setPadding(dp(20), dp(22), dp(18), dp(18));
        drawerPanel.setClickable(true);
        GradientDrawable dpBg = new GradientDrawable();
        dpBg.setColor(0xF5111317);
        dpBg.setStroke(dp(1), theme.borderHairline);
        drawerPanel.setBackground(dpBg);

        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(
            dp(340), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START
        );
        drawerOverlay.addView(drawerPanel, panelLp);

        TextView dTitle = new TextView(this);
        dTitle.setText("CODEX LIVE TV  •  KANALLAR");
        dTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        dTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        dTitle.setLetterSpacing(0.16f);
        dTitle.setTextColor(theme.primaryAccent);
        drawerPanel.addView(dTitle);

        TextView dSub = new TextView(this);
        dSub.setText(activePlaylist.size() + " kanal  •  OK: İzle  •  ▶ / Geri: Kapat");
        dSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        dSub.setTextColor(theme.textSecondary);
        LinearLayout.LayoutParams dsLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        dsLp.topMargin = dp(4);
        dsLp.bottomMargin = dp(12);
        drawerPanel.addView(dSub, dsLp);

        drawerScroll = new ScrollView(this);
        drawerScroll.setVerticalScrollBarEnabled(false);
        drawerListContainer = new LinearLayout(this);
        drawerListContainer.setOrientation(LinearLayout.VERTICAL);
        drawerScroll.addView(drawerListContainer, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        drawerPanel.addView(drawerScroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));
    }

    private void openChannelDrawer() {
        handler.removeCallbacks(hideOsdTask);
        drawerListContainer.removeAllViews();
        drawerRows.clear();

        int count = Math.min(activePlaylist.size(), 120);
        for (int i = 0; i < count; i++) {
            final int idx = i;
            LiveTvRepository.Channel ch = activePlaylist.get(i);
            boolean isCurrent = (i == activeIndex);
            boolean isFav = LiveTvRepository.isFavorite(this, ch.streamUrl);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setFocusable(true);
            row.setClickable(true);

            TextView numTv = new TextView(this);
            numTv.setText(String.format(Locale.US, "%02d", i + 1));
            numTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            numTv.setTypeface(Typeface.create("monospace", Typeface.BOLD));
            numTv.setTextColor(isCurrent ? theme.primaryAccent : theme.textSecondary);
            row.addView(numTv, marginRight(dp(10)));

            LinearLayout mid = new LinearLayout(this);
            mid.setOrientation(LinearLayout.VERTICAL);
            row.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView nameTv = new TextView(this);
            nameTv.setText((isFav ? "★ " : "") + ch.name);
            nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            nameTv.setTypeface(Typeface.create("sans-serif-medium", isCurrent ? Typeface.BOLD : Typeface.NORMAL));
            nameTv.setSingleLine(true);
            nameTv.setEllipsize(TextUtils.TruncateAt.END);
            nameTv.setTextColor(theme.textPrimary);
            mid.addView(nameTv);

            String qBadge = ch.getQualityBadge();
            TextView catTv = new TextView(this);
            catTv.setText(ch.category + (!qBadge.isEmpty() ? ("  •  " + qBadge) : "") + (isCurrent ? "  •  İZLENİYOR" : ""));
            catTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            catTv.setTextColor(isCurrent ? theme.primaryAccent : theme.textSecondary);
            mid.addView(catTv);

            styleDrawerRow(row, false, isCurrent);
            row.setOnFocusChangeListener((v, f) -> {
                styleDrawerRow(row, f, isCurrent);
                nameTv.setTextColor(f ? 0xFF0E0F11 : theme.textPrimary);
                catTv.setTextColor(f ? 0xFF3A3D45 : (isCurrent ? theme.primaryAccent : theme.textSecondary));
                numTv.setTextColor(f ? 0xFF0E0F11 : (isCurrent ? theme.primaryAccent : theme.textSecondary));
            });
            row.setOnHoverListener((v, e) -> {
                if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) { v.requestFocus(); return true; }
                return false;
            });
            row.setOnClickListener(v -> {
                closeChannelDrawer();
                playChannel(idx);
            });

            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            rLp.bottomMargin = dp(5);
            drawerListContainer.addView(row, rLp);
            drawerRows.add(row);
        }

        drawerPanel.setTranslationX(-dp(340));
        drawerOverlay.setVisibility(View.VISIBLE);
        drawerPanel.animate().translationX(0f).setDuration(190).setInterpolator(new DecelerateInterpolator(2f)).start();

        final int focusIdx = Math.max(0, Math.min(activeIndex, drawerRows.size() - 1));
        drawerListContainer.post(() -> {
            if (!drawerRows.isEmpty()) {
                View target = drawerRows.get(focusIdx);
                target.requestFocus();
                drawerScroll.smoothScrollTo(0, Math.max(0, target.getTop() - dp(120)));
            }
        });
    }

    private void styleDrawerRow(LinearLayout row, boolean focused, boolean current) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(9));
        if (focused) {
            bg.setColor(theme.focusStroke);
        } else if (current) {
            bg.setColor(theme.cardSurfaceFocused);
            bg.setStroke(dp(1), theme.primaryAccent);
        } else {
            bg.setColor(theme.cardSurface);
            bg.setStroke(dp(1), theme.borderHairline);
        }
        row.setBackground(bg);
    }

    private void closeChannelDrawer() {
        drawerOverlay.setVisibility(View.GONE);
        scheduleHideOsd();
    }

    // ==================== SLIDE-IN QUALITY SWITCHER DRAWER ====================

    private void buildQualityDrawer(FrameLayout root) {
        qualityOverlay = new FrameLayout(this);
        qualityOverlay.setBackgroundColor(0x88000000);
        qualityOverlay.setVisibility(View.GONE);
        qualityOverlay.setClickable(true);
        qualityOverlay.setOnClickListener(v -> closeQualityDrawer());
        root.addView(qualityOverlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        qualityPanel = new LinearLayout(this);
        qualityPanel.setOrientation(LinearLayout.VERTICAL);
        qualityPanel.setPadding(dp(22), dp(22), dp(22), dp(18));
        qualityPanel.setClickable(true);
        GradientDrawable qpBg = new GradientDrawable();
        qpBg.setColor(0xF5111317);
        qpBg.setStroke(dp(1), theme.borderHairline);
        qualityPanel.setBackground(qpBg);

        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(
            dp(360), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END
        );
        qualityOverlay.addView(qualityPanel, panelLp);

        TextView qTitle = new TextView(this);
        qTitle.setText("ÇÖZÜNÜRLÜK VE KALİTE");
        qTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        qTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        qTitle.setLetterSpacing(0.16f);
        qTitle.setTextColor(theme.primaryAccent);
        qualityPanel.addView(qTitle);

        qualityLiveSummary = new TextView(this);
        qualityLiveSummary.setText("Yayın kalitesi analiz ediliyor…");
        qualityLiveSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        qualityLiveSummary.setTextColor(theme.textSecondary);
        LinearLayout.LayoutParams qsLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        qsLp.topMargin = dp(4);
        qsLp.bottomMargin = dp(14);
        qualityPanel.addView(qualityLiveSummary, qsLp);

        qualityScroll = new ScrollView(this);
        qualityScroll.setVerticalScrollBarEnabled(false);
        qualityListContainer = new LinearLayout(this);
        qualityListContainer.setOrientation(LinearLayout.VERTICAL);
        qualityScroll.addView(qualityListContainer, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        qualityPanel.addView(qualityScroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        TextView qTip = new TextView(this);
        qTip.setText("OK: Kalite Seç  •  ◀ / Geri: Kapat");
        qTip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        qTip.setTextColor(theme.textSecondary);
        LinearLayout.LayoutParams qtLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        qtLp.topMargin = dp(10);
        qualityPanel.addView(qTip, qtLp);
    }

    private void openQualityDrawer() {
        if (drawerOverlay.getVisibility() == View.VISIBLE) drawerOverlay.setVisibility(View.GONE);
        handler.removeCallbacks(hideOsdTask);
        populateQualityDrawer();

        qualityPanel.setTranslationX(dp(360));
        qualityOverlay.setVisibility(View.VISIBLE);
        qualityPanel.animate().translationX(0f).setDuration(190).setInterpolator(new DecelerateInterpolator(2f)).start();
    }

    private void populateQualityDrawer() {
        qualityListContainer.removeAllViews();

        // Live active stream readout
        String activeStr;
        if (videoW > 0 && videoH > 0) {
            activeStr = "Aktif Yayın: " + videoW + "×" + videoH + " (" + formatHeightLabel(videoH) + ")";
        } else {
            activeStr = "Aktif Yayın: Bağlanıyor…";
        }
        if (currentResolved != null && currentVariantIndex >= 0
            && currentVariantIndex < currentResolved.variants.size()) {
            HlsQualityResolver.Variant curV = currentResolved.variants.get(currentVariantIndex);
            String extra = curV.getMetaDetails();
            if (!extra.isEmpty()) {
                activeStr = "Aktif Yayın: " + curV.getQualityLabel() + "  •  " + extra;
            }
        }
        qualityLiveSummary.setText(activeStr);

        final List<HlsQualityResolver.Variant> variants = (currentResolved != null)
            ? currentResolved.variants : Collections.emptyList();

        View firstFocus = null;

        // 1) Quick Step UP / DOWN row when multiple variants exist
        if (variants.size() >= 2) {
            LinearLayout stepRow = new LinearLayout(this);
            stepRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            srLp.bottomMargin = dp(12);

            boolean canRaise = currentVariantIndex > 0;
            boolean canLower = currentVariantIndex >= 0 && currentVariantIndex < variants.size() - 1;

            TextView upBtn = createFocusBtn(canRaise ? "▲  Yükselt" : "▲  En Yüksek", v -> {
                if (currentVariantIndex > 0) {
                    selectVariantManually(currentVariantIndex - 1, true);
                } else {
                    Toast.makeText(this, "Zaten bu kanalın en yüksek çözünürlüğündesiniz", Toast.LENGTH_SHORT).show();
                }
            });
            upBtn.setGravity(Gravity.CENTER);
            TextView downBtn = createFocusBtn(canLower ? "▼  Düşür" : "▼  En Düşük", v -> {
                if (currentVariantIndex >= 0 && currentVariantIndex < variants.size() - 1) {
                    selectVariantManually(currentVariantIndex + 1, true);
                } else {
                    Toast.makeText(this, "Zaten en düşük çözünürlüktesiniz", Toast.LENGTH_SHORT).show();
                }
            });
            downBtn.setGravity(Gravity.CENTER);

            stepRow.addView(upBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            dLp.leftMargin = dp(8);
            stepRow.addView(downBtn, dLp);
            qualityListContainer.addView(stepRow, srLp);
            firstFocus = upBtn;
        }

        // 2) Auto-MAX default lock option (always picks 4K / 1440p / 1080p+)
        boolean isAutoMax = (preferredQualityHeight == 0);
        LinearLayout autoRow = addQualityRow(
            "★  En Yüksek Kalite (Varsayılan)",
            "Her kanalda otomatik 4K / 1440p / 1080p+ açar",
            isAutoMax,
            v -> {
                preferredQualityHeight = 0;
                LiveTvRepository.setPreferredQualityHeight(this, 0);
                if (!variants.isEmpty() && currentVariantIndex != 0) {
                    selectVariantManually(0, false);
                } else {
                    Toast.makeText(this, "Varsayılan kalite: En Yüksek (1440p / 1080p+)", Toast.LENGTH_SHORT).show();
                    populateQualityDrawer();
                }
            }
        );
        if (firstFocus == null) firstFocus = autoRow;

        // 3) Available variants of the current channel
        if (!variants.isEmpty()) {
            qualityListContainer.addView(makeDrawerSectionLabel("BU KANALIN ÇÖZÜNÜRLÜKLERİ (" + variants.size() + ")"));
            for (int i = 0; i < variants.size(); i++) {
                final int vIdx = i;
                HlsQualityResolver.Variant vr = variants.get(i);
                boolean isSelected = (i == currentVariantIndex);
                String meta = vr.getMetaDetails();
                if (isSelected) {
                    meta = (meta.isEmpty() ? "" : (meta + "  •  ")) + "AKTİF";
                }
                LinearLayout row = addQualityRow(vr.getQualityLabel(), meta, isSelected, v -> {
                    selectVariantManually(vIdx, true);
                });
                if (isSelected) firstFocus = row;
            }
        } else {
            qualityListContainer.addView(makeDrawerSectionLabel("SABİT YAYIN AKIŞI"));
            String fixedNote = (videoW > 0 && videoH > 0)
                ? ("Bu kanal tek sabit akış yayınlıyor: " + videoW + "×" + videoH)
                : "Bu kanal çoklu çözünürlük listesi sunmuyor.";
            TextView noteTv = new TextView(this);
            noteTv.setText(fixedNote);
            noteTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            noteTv.setTextColor(theme.textSecondary);
            noteTv.setPadding(dp(4), dp(2), dp(4), dp(10));
            qualityListContainer.addView(noteTv);

            // Global target presets for multi-bitrate channels
            qualityListContainer.addView(makeDrawerSectionLabel("GENEL HEDEF ÇÖZÜNÜRLÜK"));
            int[] presets = new int[] { 2160, 1440, 1080, 720, 480 };
            String[] labels = new String[] { "2160p 4K UHD", "1440p QHD", "1080p Full HD", "720p HD", "480p SD" };
            for (int i = 0; i < presets.length; i++) {
                final int ph = presets[i];
                final String pl = labels[i];
                addQualityRow(pl, "Çoklu akış sunan kanallarda hedef kalite", preferredQualityHeight == ph, v -> {
                    preferredQualityHeight = ph;
                    LiveTvRepository.setPreferredQualityHeight(this, ph);
                    Toast.makeText(this, "Hedef kalite: " + pl, Toast.LENGTH_SHORT).show();
                    populateQualityDrawer();
                });
            }
        }

        // 4) Quick Channel Actions (Favorite + Aspect Ratio) inside drawer for 1-hand remote use
        qualityListContainer.addView(makeDrawerSectionLabel("HIZLI İŞLEMLER"));
        boolean fav = !activePlaylist.isEmpty() && LiveTvRepository.isFavorite(this, activePlaylist.get(activeIndex).streamUrl);
        addQualityRow(
            fav ? "★  Favorilerden Çıkar" : "☆  Favorilere Ekle",
            "Favoriler sekmesine hızlı erişim",
            false,
            v -> {
                toggleCurrentFavorite();
                populateQualityDrawer();
            }
        );
        addQualityRow(
            fillScreenMode ? "Ekran Oranı: Tam 16:9 Doldur" : "Ekran Oranı: Orijinal Orantılı",
            "Görüntü ölçekleme modunu değiştir",
            false,
            v -> {
                toggleAspectMode();
                populateQualityDrawer();
            }
        );

        final View targetFocus = firstFocus;
        if (targetFocus != null) {
            qualityListContainer.post(targetFocus::requestFocus);
        }
    }

    private LinearLayout addQualityRow(String title, String sub, boolean selected, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(13), dp(10), dp(13), dp(10));
        row.setFocusable(true);
        row.setClickable(true);

        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tTv.setTypeface(Typeface.create("sans-serif-medium", selected ? Typeface.BOLD : Typeface.NORMAL));
        tTv.setTextColor(theme.textPrimary);
        row.addView(tTv);

        TextView sTv = new TextView(this);
        sTv.setText(sub);
        sTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        sTv.setTextColor(selected ? theme.primaryAccent : theme.textSecondary);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        sLp.topMargin = dp(2);
        row.addView(sTv, sLp);

        styleDrawerRow(row, false, selected);
        row.setOnFocusChangeListener((v, f) -> {
            styleDrawerRow(row, f, selected);
            tTv.setTextColor(f ? 0xFF0E0F11 : theme.textPrimary);
            sTv.setTextColor(f ? 0xFF3A3D45 : (selected ? theme.primaryAccent : theme.textSecondary));
        });
        row.setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER) { v.requestFocus(); return true; }
            return false;
        });
        row.setOnClickListener(click);

        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rLp.bottomMargin = dp(6);
        qualityListContainer.addView(row, rLp);
        return row;
    }

    private TextView makeDrawerSectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setLetterSpacing(0.14f);
        tv.setTextColor(theme.textSecondary);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private void selectVariantManually(int variantIdx, boolean savePreference) {
        if (currentResolved == null || variantIdx < 0 || variantIdx >= currentResolved.variants.size()) return;
        HlsQualityResolver.Variant chosen = currentResolved.variants.get(variantIdx);
        currentVariantIndex = variantIdx;
        usingFallbackMaster = false;
        if (savePreference) {
            // If user picked index 0 (highest), keep auto-MAX (0); otherwise remember their target height
            int pref = (variantIdx == 0) ? 0 : Math.max(0, chosen.height);
            preferredQualityHeight = pref;
            LiveTvRepository.setPreferredQualityHeight(this, pref);
        }
        closeQualityDrawer();
        Toast.makeText(this, "Kalite: " + chosen.getQualityLabel(), Toast.LENGTH_SHORT).show();
        startMediaPlayerOnUrl(resolvePlaybackUrl(currentResolved, chosen), playRequestSeq, chosen);
    }

    private void closeQualityDrawer() {
        if (qualityOverlay != null) qualityOverlay.setVisibility(View.GONE);
        scheduleHideOsd();
    }

    // ==================== MEDIA PLAYER ENGINE ====================

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady = true;
        playChannel(activeIndex);
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        applyVideoScaling();
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady = false;
        releasePlayer();
    }

    private void releasePlayer() {
        if (mediaPlayer != null) {
            try { mediaPlayer.stop(); } catch (Throwable ignored) {}
            try { mediaPlayer.release(); } catch (Throwable ignored) {}
            mediaPlayer = null;
        }
    }

    private void playChannel(int idx) {
        if (activePlaylist.isEmpty() || !surfaceReady) return;
        activeIndex = (idx + activePlaylist.size()) % activePlaylist.size();
        LiveTvRepository.Channel ch = activePlaylist.get(activeIndex);
        LiveTvRepository.saveLastWatched(this, ch);

        final int reqSeq = ++playRequestSeq;
        currentResolved = null;
        currentVariantIndex = -1;
        usingFallbackMaster = false;

        handler.removeCallbacks(connectTimeoutTask);
        handler.removeCallbacks(bufferWatchdog);
        playerPrepared = false;
        lastBufferPosMs = -1;
        errorBox.setVisibility(View.GONE);
        loadingBox.setVisibility(View.VISIBLE);
        loadingText.setText(ch.name + " en yüksek kalite hazırlanıyor…");

        videoW = 0;
        videoH = 0;
        osdNum.setText(String.format(Locale.US, "%02d", activeIndex + 1));
        osdTitle.setText(ch.name);
        osdMeta.setText(ch.countryName + "  •  " + ch.category + "  •  " + (activeIndex + 1) + " / " + activePlaylist.size());
        updateResBadge(0, null);
        updateFavChip();
        showOsd();

        releasePlayer();

        // Parse HLS master playlist off the UI thread so we immediately lock onto 1440p / 4K / 1080p!
        Thread t = new Thread(() -> {
            HlsQualityResolver.ResolvedPlaylist resolved = HlsQualityResolver.resolve(ch.streamUrl);
            handler.post(() -> {
                if (reqSeq != playRequestSeq || !surfaceReady || isFinishing()) return;
                currentResolved = resolved;
                if (resolved != null && !resolved.variants.isEmpty()) {
                    int bestIdx = HlsQualityResolver.pickBestVariantIndex(resolved.variants, preferredQualityHeight);
                    currentVariantIndex = bestIdx;
                    HlsQualityResolver.Variant chosen = resolved.variants.get(bestIdx);
                    String playUrl = resolvePlaybackUrl(resolved, chosen);
                    loadingText.setText(ch.name + "  •  " + chosen.getQualityLabel() + " bağlanıyor…");
                    startMediaPlayerOnUrl(playUrl, reqSeq, chosen);
                } else {
                    usingFallbackMaster = true;
                    loadingText.setText(ch.name + " bağlanıyor…");
                    startMediaPlayerOnUrl(ch.streamUrl, reqSeq, null);
                }
            });
        });
        t.setDaemon(true);
        t.start();
    }

    private String resolvePlaybackUrl(HlsQualityResolver.ResolvedPlaylist rp, HlsQualityResolver.Variant v) {
        if (rp != null && rp.hasSeparateAudio()) {
            return CodexRemoteService.registerLockedHlsPlaylist(rp.buildLockedMasterM3u8(v));
        }
        return v.resolvedUrl;
    }

    private void startMediaPlayerOnUrl(String url, int reqSeq, HlsQualityResolver.Variant variant) {
        if (reqSeq != playRequestSeq || !surfaceReady || isFinishing()) return;
        LiveTvRepository.Channel ch = activePlaylist.get(activeIndex);

        handler.removeCallbacks(connectTimeoutTask);
        handler.removeCallbacks(bufferWatchdog);
        playerPrepared = false;
        lastBufferPosMs = -1;
        errorBox.setVisibility(View.GONE);
        loadingBox.setVisibility(View.VISIBLE);
        if (variant != null) {
            loadingText.setText(ch.name + "  •  " + variant.getQualityLabel() + " bağlanıyor…");
        }
        releasePlayer();

        try {
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDisplay(surfaceHolder);
            mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .build());

            mediaPlayer.setOnPreparedListener(mp -> {
                if (reqSeq != playRequestSeq) return;
                handler.removeCallbacks(connectTimeoutTask);
                handler.removeCallbacks(bufferWatchdog);
                playerPrepared = true;
                loadingBox.setVisibility(View.GONE);
                errorBox.setVisibility(View.GONE);
                videoW = mp.getVideoWidth();
                videoH = mp.getVideoHeight();
                updateResBadge(videoH, variant);
                updateMetaLine(ch, variant);
                applyVideoScaling();
                mp.start();
                scheduleHideOsd();
                if (qualityOverlay != null && qualityOverlay.getVisibility() == View.VISIBLE) {
                    populateQualityDrawer();
                }
            });

            mediaPlayer.setOnVideoSizeChangedListener((mp, w, h) -> {
                if (reqSeq != playRequestSeq) return;
                videoW = w;
                videoH = h;
                updateResBadge(h, variant);
                updateMetaLine(ch, variant);
                applyVideoScaling();
            });

            mediaPlayer.setOnInfoListener((mp, what, extra) -> {
                if (reqSeq != playRequestSeq) return false;
                if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START) {
                    if (playerPrepared) {
                        loadingText.setText("Arabelleğe alınıyor…");
                        loadingBox.setVisibility(View.VISIBLE);
                        try { lastBufferPosMs = mp.getCurrentPosition(); } catch (Throwable ignored) { lastBufferPosMs = -1; }
                        handler.removeCallbacks(bufferWatchdog);
                        handler.postDelayed(bufferWatchdog, 650);
                    }
                } else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END || what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    handler.removeCallbacks(bufferWatchdog);
                    loadingBox.setVisibility(View.GONE);
                }
                return false;
            });

            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                if (reqSeq != playRequestSeq) return true;
                handler.removeCallbacks(connectTimeoutTask);
                // Smart automatic step-down fallback if a high-tier variant fails to play
                if (currentResolved != null && !currentResolved.variants.isEmpty()
                    && currentVariantIndex >= 0 && currentVariantIndex + 1 < currentResolved.variants.size()) {
                    currentVariantIndex++;
                    HlsQualityResolver.Variant nextV = currentResolved.variants.get(currentVariantIndex);
                    Toast.makeText(this, nextV.getQualityLabel() + " akışına geçiliyor…", Toast.LENGTH_SHORT).show();
                    startMediaPlayerOnUrl(resolvePlaybackUrl(currentResolved, nextV), reqSeq, nextV);
                    return true;
                }
                if (!usingFallbackMaster) {
                    usingFallbackMaster = true;
                    currentVariantIndex = -1;
                    startMediaPlayerOnUrl(ch.streamUrl, reqSeq, null);
                    return true;
                }
                loadingBox.setVisibility(View.GONE);
                showErrorOverlay("Bu kanal yayını şu an yanıt vermiyor (kod " + what + ").");
                return true;
            });

            Map<String, String> headers = new HashMap<>();
            headers.put("User-Agent", HlsQualityResolver.USER_AGENT);
            mediaPlayer.setDataSource(this, Uri.parse(url), headers);
            mediaPlayer.prepareAsync();

            handler.postDelayed(connectTimeoutTask, 12000);
        } catch (Throwable e) {
            handler.removeCallbacks(connectTimeoutTask);
            loadingBox.setVisibility(View.GONE);
            showErrorOverlay("Akış açılamadı: " + e.getMessage());
        }
    }

    private void updateMetaLine(LiveTvRepository.Channel ch, HlsQualityResolver.Variant v) {
        StringBuilder sb = new StringBuilder();
        sb.append(ch.countryName).append("  •  ").append(ch.category);
        if (videoW > 0 && videoH > 0) {
            sb.append("  •  ").append(videoW).append("×").append(videoH);
        }
        if (v != null) {
            if (v.frameRate >= 23f) sb.append(" • ").append(Math.round(v.frameRate)).append(" fps");
            if (v.bandwidth > 0) sb.append(" • ").append(String.format(Locale.US, "%.1f Mbps", v.bandwidth / 1_000_000.0));
        }
        osdMeta.setText(sb.toString());
    }

    private void updateResBadge(int decodedH, HlsQualityResolver.Variant v) {
        int h = decodedH > 0 ? decodedH : (v != null ? v.height : 0);
        osdResBadge.setText(formatHeightLabel(h));
        styleResBadge(h);
    }

    private String formatHeightLabel(int h) {
        if (h >= 2000) return "4K UHD";
        if (h >= 1350) return "1440p QHD";
        if (h >= 1000) return "1080p FHD";
        if (h >= 700) return "720p HD";
        if (h > 0) return h + "p";
        return "CANLI";
    }

    private void styleResBadge(int h) {
        GradientDrawable rBg = new GradientDrawable();
        rBg.setCornerRadius(dp(6));
        if (h >= 1350) {
            rBg.setColor(theme.primaryAccent);
            osdResBadge.setTextColor(ColorExtractor.contrastTextColor(theme.primaryAccent));
        } else if (h >= 1000) {
            rBg.setColor(theme.cardSurfaceFocused);
            rBg.setStroke(dp(1.2f), theme.primaryAccent);
            osdResBadge.setTextColor(theme.textPrimary);
        } else {
            rBg.setColor(theme.cardSurfaceFocused);
            rBg.setStroke(dp(1), theme.borderHairline);
            osdResBadge.setTextColor(theme.textPrimary);
        }
        osdResBadge.setBackground(rBg);
    }

    private void applyVideoScaling() {
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) surfaceView.getLayoutParams();
        if (fillScreenMode || videoW <= 0 || videoH <= 0) {
            lp.width = sw;
            lp.height = sh;
        } else {
            float videoRatio = (float) videoW / (float) videoH;
            float screenRatio = (float) sw / (float) sh;
            if (videoRatio > screenRatio) {
                lp.width = sw;
                lp.height = Math.round(sw / videoRatio);
            } else {
                lp.height = sh;
                lp.width = Math.round(sh * videoRatio);
            }
        }
        lp.gravity = Gravity.CENTER;
        surfaceView.setLayoutParams(lp);
    }

    private void zap(int delta) {
        playChannel(activeIndex + delta);
    }

    private void toggleCurrentFavorite() {
        if (activePlaylist.isEmpty()) return;
        LiveTvRepository.Channel ch = activePlaylist.get(activeIndex);
        boolean added = LiveTvRepository.toggleFavorite(this, ch);
        updateFavChip();
        showOsd();
        Toast.makeText(this, added ? ("★ " + ch.name + " favorilere eklendi") : (ch.name + " favorilerden çıkarıldı"), Toast.LENGTH_SHORT).show();
    }

    private void updateFavChip() {
        if (activePlaylist.isEmpty()) return;
        boolean fav = LiveTvRepository.isFavorite(this, activePlaylist.get(activeIndex).streamUrl);
        osdFavBtn.setText(fav ? "★  Favori" : "☆  Favori");
    }

    private void toggleAspectMode() {
        fillScreenMode = !fillScreenMode;
        osdAspectBtn.setText(fillScreenMode ? "Ekran: Tam 16:9" : "Ekran: Orantılı");
        applyVideoScaling();
        showOsd();
    }

    private void showOsd() {
        handler.removeCallbacks(hideOsdTask);
        topHud.animate().cancel();
        osdContainer.animate().cancel();
        topHud.setAlpha(1f);
        osdContainer.setAlpha(1f);
        topHud.setVisibility(View.VISIBLE);
        osdContainer.setVisibility(View.VISIBLE);
        scheduleHideOsd();
    }

    private void hideOsdImmediate() {
        handler.removeCallbacks(hideOsdTask);
        topHud.setVisibility(View.GONE);
        osdContainer.setVisibility(View.GONE);
    }

    private void scheduleHideOsd() {
        handler.removeCallbacks(hideOsdTask);
        handler.postDelayed(hideOsdTask, 3800);
    }

    private void showErrorOverlay(String msg) {
        errorMsg.setText(msg);
        errorBox.setVisibility(View.VISIBLE);
        showOsd();
        errorBox.post(() -> errNextBtn.requestFocus());
    }

    private void openExternalPlayer() {
        if (activePlaylist.isEmpty()) return;
        LiveTvRepository.Channel ch = activePlaylist.get(activeIndex);
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Uri.parse(ch.streamUrl), "video/*");
            startActivity(i);
        } catch (Throwable e) {
            Toast.makeText(this, "Harici oynatıcı yok — Mağaza'dan VLC kurabilirsiniz", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onBackPressed() {
        if (qualityOverlay != null && qualityOverlay.getVisibility() == View.VISIBLE) {
            closeQualityDrawer();
            return;
        }
        if (drawerOverlay.getVisibility() == View.VISIBLE) {
            closeChannelDrawer();
            return;
        }
        super.onBackPressed();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (qualityOverlay != null && qualityOverlay.getVisibility() == View.VISIBLE) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                View cur = getCurrentFocus();
                View left = cur != null ? cur.focusSearch(View.FOCUS_LEFT) : null;
                if (left != null && isDescendantOf(left, qualityPanel)) {
                    left.requestFocus();
                } else {
                    closeQualityDrawer();
                }
                return true;
            }
            return super.onKeyDown(keyCode, event);
        }
        if (drawerOverlay.getVisibility() == View.VISIBLE) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                closeChannelDrawer();
                return true;
            }
            return super.onKeyDown(keyCode, event);
        }
        if (errorBox.getVisibility() == View.VISIBLE) {
            return super.onKeyDown(keyCode, event);
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_CHANNEL_UP) {
            zap(-1);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN) {
            zap(1);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            openChannelDrawer();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            openQualityDrawer();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            if (osdContainer.getVisibility() == View.VISIBLE) hideOsdImmediate();
            else showOsd();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            toggleAspectMode();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private TextView createOsdChip(String text, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(theme.textPrimary);
        tv.setPadding(dp(10), dp(6), dp(10), dp(6));
        tv.setClickable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(theme.cardSurface);
        bg.setStroke(dp(1), theme.borderHairline);
        bg.setCornerRadius(dp(7));
        tv.setBackground(bg);
        tv.setOnClickListener(click);
        return tv;
    }

    private TextView createFocusBtn(String text, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(dp(14), dp(9), dp(14), dp(9));
        tv.setFocusable(true);
        tv.setClickable(true);
        styleFocusBtn(tv, false);
        tv.setOnFocusChangeListener((v, f) -> styleFocusBtn(tv, f));
        tv.setOnClickListener(click);
        return tv;
    }

    private void styleFocusBtn(TextView tv, boolean focused) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(8));
        if (focused) {
            bg.setColor(theme.focusStroke);
            tv.setTextColor(0xFF0E0F11);
        } else {
            bg.setColor(theme.cardSurface);
            bg.setStroke(dp(1), theme.borderHairline);
            tv.setTextColor(theme.textPrimary);
        }
        tv.setBackground(bg);
    }

    private LinearLayout.LayoutParams marginRight(int r) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.rightMargin = r;
        return lp;
    }

    private boolean isDescendantOf(View child, ViewGroup ancestor) {
        if (child == null || ancestor == null) return false;
        android.view.ViewParent p = child.getParent();
        while (p != null) {
            if (p == ancestor) return true;
            p = p.getParent();
        }
        return false;
    }

    private int dp(float v) {
        return Math.round(v * density);
    }
}
