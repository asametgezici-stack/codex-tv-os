package com.custom.miboxlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * CODEX OS Architectural Boot Splash Screen (7-second wall-clock precision sequence).
 */
public class CodexBootSplashView extends FrameLayout {

    public interface OnCompleteListener {
        void onSplashFinished();
    }

    private final float density;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ThemePreset theme = ThemePreset.PRESETS[0];

    private final OpticalBackdropCanvas backdropCanvas;
    private final LinearLayout centerStack;
    private final BootEmblemView emblemView;
    private final TextView osBadge;
    private final TextView subTitleView;
    private final TextView statusLineView;
    private final View progressTrack;
    private final View progressFill;
    private final TextView skipHintView;

    private static final long SPLASH_DURATION_MS = 7000L;
    private long splashStartUptimeMs = 0L;
    private boolean splashTr = true;
    private boolean finished = false;
    private OnCompleteListener completeListener;

    private final Runnable frameTicker = new Runnable() {
        @Override
        public void run() {
            if (finished) return;
            long elapsed = SystemClock.uptimeMillis() - splashStartUptimeMs;
            float linear = Math.max(0f, Math.min(1f, elapsed / (float) SPLASH_DURATION_MS));
            // Smooth cubic-out curve so motion glides gracefully across all 7 seconds
            float eased = 1f - (1f - linear) * (1f - linear);
            emblemView.setProgress(eased);

            int totalW = dp(260);
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) progressFill.getLayoutParams();
            lp.width = Math.max(dp(10), Math.round(totalW * eased));
            progressFill.setLayoutParams(lp);

            if (elapsed < 1600L) {
                statusLineView.setText(splashTr ? "Donanım ve görüntü başlatılıyor…" : "Initializing hardware & display…");
            } else if (elapsed < 3300L) {
                statusLineView.setText(splashTr ? "Ağ ve Wi-Fi bağlantısı doğrulanıyor…" : "Verifying network & Wi-Fi…");
            } else if (elapsed < 5000L) {
                statusLineView.setText(splashTr ? "CODEX LIVE TV (1440p QHD) hazırlanıyor…" : "Priming CODEX LIVE TV (1440p QHD)…");
            } else if (elapsed < 6300L) {
                statusLineView.setText(splashTr ? "Yansıtma & telefon kumandası aktif" : "Mirroring & phone remote active");
            } else {
                statusLineView.setText(splashTr ? "CODEX OS hazır" : "CODEX OS ready");
            }

            if (elapsed >= SPLASH_DURATION_MS) {
                finishNow(false);
            } else {
                postOnAnimation(this);
            }
        }
    };

    public CodexBootSplashView(Context context) {
        super(context);
        this.density = context.getResources().getDisplayMetrics().density;
        setVisibility(GONE);
        setClickable(true);
        setFocusable(true);

        backdropCanvas = new OpticalBackdropCanvas(context);
        addView(backdropCanvas, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        centerStack = new LinearLayout(context);
        centerStack.setOrientation(LinearLayout.VERTICAL);
        centerStack.setGravity(Gravity.CENTER_HORIZONTAL);
        LayoutParams cLp = new LayoutParams(dp(540), LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        addView(centerStack, cLp);

        // 1. Optical CODEX Boot Emblem
        emblemView = new BootEmblemView(context);
        LinearLayout.LayoutParams emLp = new LinearLayout.LayoutParams(dp(116), dp(116));
        emLp.bottomMargin = dp(20);
        centerStack.addView(emblemView, emLp);

        // 2. CODEX + OS Wordmark Line
        LinearLayout brandRow = new LinearLayout(context);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);
        centerStack.addView(brandRow, new LinearLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT
        ));

        TextView brandWord = new TextView(context);
        brandWord.setText("C O D E X");
        brandWord.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f);
        brandWord.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        brandWord.setLetterSpacing(0.28f);
        brandWord.setTextColor(0xFFF3F1EC);
        brandRow.addView(brandWord);

        osBadge = new TextView(context);
        osBadge.setText("OS");
        osBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        osBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        osBadge.setLetterSpacing(0.18f);
        osBadge.setPadding(dp(9), dp(3.5f), dp(9), dp(3.5f));
        LinearLayout.LayoutParams obLp = new LinearLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT
        );
        obLp.leftMargin = dp(10);
        brandRow.addView(osBadge, obLp);

        // 3. Hardware & Architectural Subtitle
        subTitleView = new TextView(context);
        subTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        subTitleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        subTitleView.setLetterSpacing(0.22f);
        subTitleView.setTextColor(0xFF8E929B);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT
        );
        stLp.topMargin = dp(8);
        centerStack.addView(subTitleView, stLp);

        // 4. Precision Hardware Init Bar
        FrameLayout barFrame = new FrameLayout(context);
        LinearLayout.LayoutParams bfLp = new LinearLayout.LayoutParams(dp(260), dp(4));
        bfLp.topMargin = dp(26);
        centerStack.addView(barFrame, bfLp);

        progressTrack = new View(context);
        GradientDrawable trBg = new GradientDrawable();
        trBg.setColor(0xFF23262E);
        trBg.setCornerRadius(dp(99));
        progressTrack.setBackground(trBg);
        barFrame.addView(progressTrack, new FrameLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT
        ));

        progressFill = new View(context);
        barFrame.addView(progressFill, new FrameLayout.LayoutParams(
            dp(10), LayoutParams.MATCH_PARENT
        ));

        // 5. Status Readout Ticker
        statusLineView = new TextView(context);
        statusLineView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        statusLineView.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
        statusLineView.setTextColor(0xFF8E929B);
        LinearLayout.LayoutParams slLp = new LinearLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT
        );
        slLp.topMargin = dp(10);
        centerStack.addView(statusLineView, slLp);

        // 6. Quiet Corner Build Tag
        skipHintView = new TextView(context);
        skipHintView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        skipHintView.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
        skipHintView.setTextColor(0xFF565A64);
        LayoutParams skLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        skLp.bottomMargin = dp(22);
        addView(skipHintView, skLp);

        setOnClickListener(v -> finishNow(true));
    }

    public void startSplash(ThemePreset activeTheme, OnCompleteListener listener) {
        this.theme = activeTheme != null ? activeTheme : ThemePreset.PRESETS[0];
        this.completeListener = listener;
        this.finished = false;
        this.splashTr = CodexI18n.isTr(getContext());
        handler.removeCallbacksAndMessages(null);
        removeCallbacks(frameTicker);

        int bg = theme.bgBase;
        int accent = theme.primaryAccent;
        boolean tr = CodexI18n.isTr(getContext());
        String devName = CodexSettingsOverlay.getDeviceDisplayName(getContext());
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;

        setBackgroundColor(bg);
        backdropCanvas.setAccent(accent);
        emblemView.setColors(accent, theme.textPrimary);

        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(accent);
        badgeBg.setCornerRadius(dp(5));
        osBadge.setBackground(badgeBg);
        osBadge.setTextColor(ColorExtractor.contrastTextColor(accent));

        GradientDrawable fillBg = new GradientDrawable();
        fillBg.setColor(accent);
        fillBg.setCornerRadius(dp(99));
        progressFill.setBackground(fillBg);

        subTitleView.setText(tr
            ? (devName.toUpperCase(CodexI18n.getActiveLocale(getContext())) + "  •  CODEX TV SİSTEMİ  •  v6.1")
            : (devName.toUpperCase(CodexI18n.getActiveLocale(getContext())) + "  •  CODEX TV SYSTEM  •  v6.1"));
        skipHintView.setText(Build.MODEL + "  •  Android " + Build.VERSION.RELEASE + "  •  " + sw + "×" + sh);

        setAlpha(1f);
        setScaleX(1f);
        setScaleY(1f);
        setVisibility(VISIBLE);
        requestFocus();

        centerStack.setAlpha(0f);
        centerStack.setScaleX(0.92f);
        centerStack.setScaleY(0.92f);
        centerStack.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(420)
            .setInterpolator(new DecelerateInterpolator(2.0f))
            .start();

        statusLineView.setText(tr ? "Donanım ve görüntü başlatılıyor…" : "Initializing hardware & display…");
        splashStartUptimeMs = SystemClock.uptimeMillis();
        postOnAnimation(frameTicker);
    }

    public void finishNow(boolean immediate) {
        if (finished) return;
        finished = true;
        handler.removeCallbacksAndMessages(null);
        removeCallbacks(frameTicker);

        long dur = immediate ? 160L : 320L;
        animate()
            .alpha(0f)
            .scaleX(1.025f)
            .scaleY(1.025f)
            .setDuration(dur)
            .setInterpolator(new DecelerateInterpolator())
            .withEndAction(() -> {
                setVisibility(GONE);
                if (completeListener != null) {
                    completeListener.onSplashFinished();
                }
            })
            .start();
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    /** Subtle optical radial glow + 4 precision viewfinder corner brackets. */
    private class OpticalBackdropCanvas extends View {
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bracketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int accentColor = 0xFFE05A2B;

        OpticalBackdropCanvas(Context ctx) {
            super(ctx);
            bracketPaint.setStyle(Paint.Style.STROKE);
            bracketPaint.setStrokeWidth(dp(1.4f));
            bracketPaint.setColor(0x40F3F1EC);
        }

        void setAccent(int accent) {
            this.accentColor = accent;
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (w > 0 && h > 0) {
                int centerGlow = (0x24 << 24) | (accentColor & 0x00FFFFFF);
                glowPaint.setShader(new RadialGradient(
                    w * 0.5f, h * 0.44f, Math.max(w, h) * 0.42f,
                    centerGlow, 0x00000000, Shader.TileMode.CLAMP
                ));
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            int centerGlow = (0x24 << 24) | (accentColor & 0x00FFFFFF);
            glowPaint.setShader(new RadialGradient(
                w * 0.5f, h * 0.44f, Math.max(w, h) * 0.42f,
                centerGlow, 0x00000000, Shader.TileMode.CLAMP
            ));
            canvas.drawRect(0, 0, w, h, glowPaint);

            // Corner architectural framing brackets
            float m = dp(34);
            float arm = dp(20);
            // Top-left
            canvas.drawLine(m, m, m + arm, m, bracketPaint);
            canvas.drawLine(m, m, m, m + arm, bracketPaint);
            // Top-right
            canvas.drawLine(w - m - arm, m, w - m, m, bracketPaint);
            canvas.drawLine(w - m, m, w - m, m + arm, bracketPaint);
            // Bottom-left
            canvas.drawLine(m, h - m, m + arm, h - m, bracketPaint);
            canvas.drawLine(m, h - m - arm, m, h - m, bracketPaint);
            // Bottom-right
            canvas.drawLine(w - m - arm, h - m, w - m, h - m, bracketPaint);
            canvas.drawLine(w - m, h - m - arm, w - m, h - m, bracketPaint);
        }
    }

    /** Custom geometric optical emblem matching CodexLogoView with animated outer sweep ring. */
    private class BootEmblemView extends View {
        private final Paint framePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sweepPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arcRect = new RectF();
        private final RectF innerBox = new RectF();
        private float progress = 0f;

        BootEmblemView(Context ctx) {
            super(ctx);
            framePaint.setStyle(Paint.Style.STROKE);
            framePaint.setStrokeWidth(dp(2.6f));
            framePaint.setColor(0xFFF3F1EC);

            trackPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setStrokeWidth(dp(1.2f));
            trackPaint.setColor(0x2CF3F1EC);

            sweepPaint.setStyle(Paint.Style.STROKE);
            sweepPaint.setStrokeWidth(dp(2.2f));
            sweepPaint.setStrokeCap(Paint.Cap.ROUND);
            sweepPaint.setColor(0xFFE05A2B);

            dotPaint.setStyle(Paint.Style.FILL);
            dotPaint.setColor(0xFFE05A2B);
        }

        void setColors(int accent, int stroke) {
            framePaint.setColor(stroke);
            sweepPaint.setColor(accent);
            dotPaint.setColor(accent);
            invalidate();
        }

        void setProgress(float p) {
            this.progress = Math.max(0f, Math.min(1f, p));
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w * 0.5f;
            float cy = h * 0.5f;

            // Subtle outer orbital calibration ring
            float pad = dp(4);
            arcRect.set(pad, pad, w - pad, h - pad);
            canvas.drawArc(arcRect, 0f, 360f, false, trackPaint);
            canvas.drawArc(arcRect, -90f, 360f * progress, false, sweepPaint);

            // Signature CODEX architectural square frame + crossbar + optical aperture dot
            float boxHalf = w * 0.27f;
            innerBox.set(cx - boxHalf, cy - boxHalf, cx + boxHalf, cy + boxHalf);
            canvas.drawRoundRect(innerBox, dp(9), dp(9), framePaint);

            float barLeft = cx - boxHalf * 0.52f;
            float barRight = cx + boxHalf * 0.14f;
            framePaint.setStrokeWidth(dp(2.8f));
            canvas.drawLine(barLeft, cy, barRight, cy, framePaint);
            framePaint.setStrokeWidth(dp(2.6f));

            float dotR = dp(4.2f + 1.1f * (float) Math.sin(progress * Math.PI));
            canvas.drawCircle(cx + boxHalf * 0.45f, cy, dotR, dotPaint);
        }
    }
}
