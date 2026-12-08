package com.custom.miboxlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Clean matte architectural Spotlight Card — flat surface, sharp hairline border, solid action button.
 */
public class SpotlightCardView extends FrameLayout {

    private ThemePreset theme = ThemePreset.PRESETS[0];
    private int currentAccent = 0xFFE05A2B;
    private final float density;

    private final Paint surfacePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accentBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF boundsRect = new RectF();

    private final LinearLayout contentRow;
    private final SpotlightArtBox artBox;
    private final TextView badgeView;
    private final TextView indexView;
    private final TextView titleView;
    private final TextView subtitleView;
    private final TextView actionPill;

    public SpotlightCardView(Context context) {
        super(context);
        this.density = context.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(1.2f));

        contentRow = new LinearLayout(context);
        contentRow.setOrientation(LinearLayout.HORIZONTAL);
        contentRow.setGravity(Gravity.CENTER_VERTICAL);
        contentRow.setPadding(dp(26), dp(14), dp(8), dp(14));
        addView(contentRow, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout infoCol = new LinearLayout(context);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        infoCol.setGravity(Gravity.CENTER_VERTICAL);
        contentRow.addView(infoCol, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout badgeRow = new LinearLayout(context);
        badgeRow.setOrientation(LinearLayout.HORIZONTAL);
        badgeRow.setGravity(Gravity.CENTER_VERTICAL);
        infoCol.addView(badgeRow, new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
        ));

        badgeView = new TextView(context);
        badgeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        badgeView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        badgeView.setLetterSpacing(0.22f);
        badgeRow.addView(badgeView, new LinearLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT
        ));

        indexView = new TextView(context);
        indexView.setText("  •  01 / 11");
        indexView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        indexView.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
        indexView.setTextColor(0xFF7B7F88);
        badgeRow.addView(indexView);

        titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f);
        titleView.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        titleView.setTextColor(0xFFF3F1EC);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
        );
        tLp.topMargin = dp(4);
        infoCol.addView(titleView, tLp);

        subtitleView = new TextView(context);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        subtitleView.setTextColor(0xFF9498A3);
        subtitleView.setSingleLine(true);
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
        );
        sLp.topMargin = dp(3);
        infoCol.addView(subtitleView, sLp);

        actionPill = new TextView(context);
        actionPill.setText(CodexI18n.isTr(context) ? "BAŞLAT  ▸" : "LAUNCH  ▸");
        actionPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        actionPill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        actionPill.setLetterSpacing(0.16f);
        actionPill.setPadding(dp(18), dp(8), dp(18), dp(8));
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT
        );
        pLp.topMargin = dp(14);
        infoCol.addView(actionPill, pLp);

        artBox = new SpotlightArtBox(context);
        LinearLayout.LayoutParams artLp = new LinearLayout.LayoutParams(dp(236), dp(134));
        artLp.leftMargin = dp(24);
        contentRow.addView(artBox, artLp);
    }

    public void setThemePreset(ThemePreset preset) {
        this.theme = preset;
        if (!preset.adaptiveSubtle) {
            currentAccent = preset.primaryAccent;
        }
        titleView.setTextColor(preset.textPrimary);
        subtitleView.setTextColor(preset.textSecondary);
        updateAccentColors();
        invalidate();
    }

    public void bindApp(AppEntry app, int index, int total) {
        if (app == null) return;
        currentAccent = theme.adaptiveSubtle ? app.accentColor : theme.primaryAccent;

        badgeView.setText(app.categoryTag);
        indexView.setText(String.format(java.util.Locale.US, "  •  %02d / %02d", index + 1, Math.max(1, total)));
        boolean tr = CodexI18n.isTr(getContext());
        titleView.setText(app.label);
        subtitleView.setText(app.isTvApp
            ? (tr ? "Android TV Uygulaması" : "Android TV App")
            : (tr ? "Mobil Uygulama" : "Mobile App"));
        actionPill.setText(tr ? "BAŞLAT  ▸" : "LAUNCH  ▸");
        artBox.setApp(app);
        updateAccentColors();

        contentRow.animate().cancel();
        contentRow.setAlpha(0.65f);
        contentRow.setTranslationY(dp(4));
        contentRow.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(170)
            .setInterpolator(new DecelerateInterpolator(1.6f))
            .start();

        invalidate();
    }

    private void updateAccentColors() {
        badgeView.setTextColor(currentAccent);
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(7));
        pillBg.setColor(currentAccent);
        actionPill.setBackground(pillBg);
        actionPill.setTextColor(ColorExtractor.contrastTextColor(currentAccent));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        // Open-air borderless cinema spotlight canvas with subtle vertical accent hairline only
        float r = dp(18);
        boundsRect.set(0, 0, w, h);
        surfacePaint.setColor(0x5214171D);
        canvas.drawRoundRect(boundsRect, r, r, surfacePaint);

        accentBarPaint.setColor(ColorExtractor.withAlpha(currentAccent, 210));
        canvas.drawRoundRect(
            dp(10), dp(26), dp(13), h - dp(26),
            dp(2), dp(2), accentBarPaint
        );
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    private class SpotlightArtBox extends FrameLayout {
        private final Path artClipPath = new Path();
        private final RectF rect = new RectF();
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ImageView imageView;
        private boolean wideBanner = false;

        SpotlightArtBox(Context context) {
            super(context);
            setWillNotDraw(false);
            bgPaint.setColor(0xFF101215);
            imageView = new ImageView(context);
            addView(imageView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }

        void setApp(AppEntry app) {
            this.wideBanner = app.hasWideBanner();
            LayoutParams lp = (LayoutParams) imageView.getLayoutParams();
            if (wideBanner) {
                lp.width = LayoutParams.MATCH_PARENT;
                lp.height = LayoutParams.MATCH_PARENT;
                lp.gravity = Gravity.FILL;
                imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                imageView.setImageDrawable(app.banner);
            } else {
                lp.width = dp(60);
                lp.height = dp(60);
                lp.gravity = Gravity.CENTER;
                imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
                imageView.setImageDrawable(app.icon != null ? app.icon : app.banner);
            }
            imageView.setLayoutParams(lp);
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            rect.set(0, 0, w, h);
            artClipPath.reset();
            artClipPath.addRoundRect(rect, dp(14), dp(14), Path.Direction.CW);
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            int save = canvas.save();
            canvas.clipPath(artClipPath);
            if (!wideBanner) {
                canvas.drawRect(rect, bgPaint);
            }
            super.dispatchDraw(canvas);
            canvas.restoreToCount(save);
        }
    }
}
