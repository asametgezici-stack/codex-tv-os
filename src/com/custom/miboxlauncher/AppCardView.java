package com.custom.miboxlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Clean matte tactile TV App Card — crisp solid border on focus, restrained indicator bar.
 */
public class AppCardView extends FrameLayout {

    public interface OnAppFocusListener {
        void onAppFocused(AppEntry entry, AppCardView card);
    }

    private final AppEntry entry;
    private ThemePreset theme;
    private boolean focusedState = false;
    private final float density;

    private final Paint cardBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint indicatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cardRect = new RectF();
    private final RectF pillRect = new RectF();

    private final TextView titleView;

    public AppCardView(Context context, AppEntry entry, ThemePreset theme, boolean compact,
                       OnAppFocusListener focusListener) {
        super(context);
        this.entry = entry;
        this.theme = theme;
        this.density = context.getResources().getDisplayMetrics().density;

        setWillNotDraw(false);
        setFocusable(true);
        setFocusableInTouchMode(false);
        setClickable(true);
        setLongClickable(true);
        setClipChildren(false);
        setClipToPadding(false);

        int cardW = dp(compact ? 140 : 158);
        int cardH = dp(compact ? 110 : 124);
        LinearLayout.LayoutParams rootLp = new LinearLayout.LayoutParams(cardW, cardH);
        int marginH = dp(compact ? 6 : 7);
        rootLp.setMargins(marginH, dp(5), marginH, dp(7));
        setLayoutParams(rootLp);

        LinearLayout inner = new LinearLayout(context);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER_HORIZONTAL);
        inner.setPadding(dp(8), dp(8), dp(8), dp(7));
        addView(inner, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        ArtworkContainer artworkContainer = new ArtworkContainer(context, entry);
        int artW = dp(compact ? 124 : 142);
        int artH = dp(compact ? 68 : 78);
        inner.addView(artworkContainer, new LinearLayout.LayoutParams(artW, artH));

        titleView = new TextView(context);
        titleView.setText(entry.label);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, compact ? 11f : 12f);
        titleView.setTextColor(theme.textSecondary);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
        );
        titleLp.topMargin = dp(6.5f);
        inner.addView(titleView, titleLp);

        borderPaint.setStyle(Paint.Style.STROKE);

        setOnFocusChangeListener((v, hasFocus) -> {
            applyFocusVisual(hasFocus);
            if (hasFocus && focusListener != null) {
                focusListener.onAppFocused(entry, this);
            }
        });

        setOnHoverListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_HOVER_ENTER) {
                v.requestFocus();
                return true;
            }
            return false;
        });
    }

    public AppEntry getEntry() {
        return entry;
    }

    public void setThemePreset(ThemePreset preset) {
        this.theme = preset;
        titleView.setTextColor(focusedState ? theme.textPrimary : theme.textSecondary);
        invalidate();
    }

    private int activeAccent() {
        return theme.adaptiveSubtle ? entry.accentColor : theme.primaryAccent;
    }

    private void applyFocusVisual(boolean hasFocus) {
        focusedState = hasFocus;
        float scale = hasFocus ? 1.07f : 1.0f;
        animate()
            .scaleX(scale)
            .scaleY(scale)
            .translationY(hasFocus ? -dp(3.5f) : 0f)
            .setDuration(150)
            .setInterpolator(new DecelerateInterpolator(2.0f))
            .start();
        setElevation(hasFocus ? dp(10) : dp(1));
        titleView.setTextColor(hasFocus ? theme.textPrimary : theme.textSecondary);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float r = dp(12);
        float inset = dp(1.5f);
        cardRect.set(inset, inset, w - inset, h - inset);

        cardBgPaint.setColor(focusedState ? theme.cardSurfaceFocused : theme.cardSurface);
        canvas.drawRoundRect(cardRect, r, r, cardBgPaint);

        if (focusedState) {
            borderPaint.setStrokeWidth(dp(2.0f));
            borderPaint.setColor(theme.focusStroke);
        } else {
            borderPaint.setStrokeWidth(dp(1.0f));
            borderPaint.setColor(theme.borderHairline);
        }
        canvas.drawRoundRect(cardRect, r, r, borderPaint);

        if (focusedState) {
            float pw = dp(26);
            float ph = dp(2.5f);
            float cx = w * 0.5f;
            float py = h - dp(4.5f);
            pillRect.set(cx - pw * 0.5f, py - ph * 0.5f, cx + pw * 0.5f, py + ph * 0.5f);
            indicatorPaint.setColor(activeAccent());
            canvas.drawRoundRect(pillRect, ph, ph, indicatorPaint);
        }
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    private class ArtworkContainer extends FrameLayout {
        private final Path clipPath = new Path();
        private final RectF rect = new RectF();
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean wideBanner;

        ArtworkContainer(Context context, AppEntry app) {
            super(context);
            this.wideBanner = app.hasWideBanner();
            setWillNotDraw(false);
            bgPaint.setColor(0xFF101215);

            ImageView iv = new ImageView(context);
            if (wideBanner) {
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setImageDrawable(app.banner);
                addView(iv, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            } else {
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                iv.setImageDrawable(app.icon != null ? app.icon : app.banner);
                int iconSize = dp(44);
                LayoutParams lp = new LayoutParams(iconSize, iconSize);
                lp.gravity = Gravity.CENTER;
                addView(iv, lp);
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            rect.set(0, 0, w, h);
            clipPath.reset();
            clipPath.addRoundRect(rect, dp(8), dp(8), Path.Direction.CW);
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            int save = canvas.save();
            canvas.clipPath(clipPath);
            if (!wideBanner) {
                canvas.drawRect(rect, bgPaint);
            }
            super.dispatchDraw(canvas);
            canvas.restoreToCount(save);
        }
    }
}
