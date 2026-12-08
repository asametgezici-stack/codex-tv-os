package com.custom.miboxlauncher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

import java.io.File;
import java.util.List;

/**
 * Restrained matte architectural backdrop with gentle cinema-projector floating light motes,
 * plus optional user-uploaded custom Photo Wallpaper / Album Slideshow with dark scrim.
 */
public class AmbientBackgroundView extends View {

    private ThemePreset theme = ThemePreset.PRESETS[0];
    private int currentTint = 0xFFE05A2B;
    private int startTint = 0xFFE05A2B;
    private int targetTint = 0xFFE05A2B;
    private ValueAnimator colorAnimator;
    private ValueAnimator driftAnimator;
    private float phase = 0f;
    private boolean particlesEnabled = true;

    private final Handler wpHandler = new Handler(Looper.getMainLooper());
    private Bitmap currentPhoto = null;
    private Bitmap prevPhoto = null;
    private float photoFade = 1f;
    private int albumIdx = 0;
    private int wpMode = WallpaperAlbumStore.MODE_THEME;
    private int wpDimPct = 68;
    private final Paint photoPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint scrimPaint = new Paint();
    private ValueAnimator photoFadeAnimator;
    private final Runnable albumTick = new Runnable() {
        @Override
        public void run() {
            reloadWallpaper(true);
        }
    };

    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subtleWarmthPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hairlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint particleHaloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint particleCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int cachedW = 0;
    private int cachedH = 0;

    // Gentle floating cinema dust motes: {x, y, radius, alpha, riseSpeed}
    private static final float[][] PARTICLES = new float[][] {
        {0.06f, 0.24f, 2.3f, 0.34f, 0.14f},
        {0.13f, 0.68f, 1.8f, 0.28f, 0.19f},
        {0.21f, 0.42f, 2.6f, 0.40f, 0.11f},
        {0.29f, 0.84f, 1.7f, 0.25f, 0.17f},
        {0.36f, 0.19f, 2.4f, 0.36f, 0.13f},
        {0.44f, 0.54f, 1.9f, 0.24f, 0.18f},
        {0.51f, 0.29f, 2.8f, 0.42f, 0.10f},
        {0.58f, 0.74f, 2.0f, 0.30f, 0.16f},
        {0.65f, 0.16f, 2.5f, 0.38f, 0.12f},
        {0.73f, 0.49f, 1.9f, 0.32f, 0.18f},
        {0.81f, 0.26f, 2.9f, 0.44f, 0.09f},
        {0.88f, 0.66f, 2.1f, 0.32f, 0.15f},
        {0.94f, 0.36f, 1.8f, 0.28f, 0.16f},
        {0.17f, 0.90f, 2.2f, 0.26f, 0.13f},
        {0.39f, 0.46f, 1.6f, 0.24f, 0.20f},
        {0.62f, 0.88f, 2.2f, 0.30f, 0.14f},
        {0.78f, 0.82f, 1.9f, 0.26f, 0.17f},
        {0.91f, 0.89f, 2.4f, 0.32f, 0.12f}
    };

    public AmbientBackgroundView(Context context) {
        super(context);
        hairlinePaint.setStrokeWidth(1.5f);

        driftAnimator = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2.0));
        driftAnimator.setDuration(26000);
        driftAnimator.setRepeatCount(ValueAnimator.INFINITE);
        driftAnimator.setInterpolator(new LinearInterpolator());
        driftAnimator.addUpdateListener(a -> {
            phase = (Float) a.getAnimatedValue();
            invalidate();
        });
    }

    public void setParticlesEnabled(boolean enabled) {
        this.particlesEnabled = enabled;
        if (enabled) startAmbientMotion();
        else stopAmbientMotion();
        invalidate();
    }

    public void startAmbientMotion() {
        if (particlesEnabled && driftAnimator != null && !driftAnimator.isRunning()) {
            driftAnimator.start();
        }
        reloadWallpaper(false);
    }

    public void stopAmbientMotion() {
        if (driftAnimator != null && driftAnimator.isRunning()) {
            driftAnimator.cancel();
        }
        wpHandler.removeCallbacks(albumTick);
    }

    public void reloadWallpaper(boolean advanceSlide) {
        Context ctx = getContext();
        if (ctx == null) return;
        wpHandler.removeCallbacks(albumTick);
        wpMode = WallpaperAlbumStore.getMode(ctx);
        wpDimPct = WallpaperAlbumStore.getDimPct(ctx);
        List<File> photos = WallpaperAlbumStore.listPhotos(ctx);

        if (wpMode == WallpaperAlbumStore.MODE_THEME || photos.isEmpty()) {
            clearPhotoBitmaps();
            invalidate();
            return;
        }

        File target = null;
        if (wpMode == WallpaperAlbumStore.MODE_SINGLE) {
            String activeName = WallpaperAlbumStore.getActiveFileName(ctx);
            for (File f : photos) {
                if (f.getName().equals(activeName)) {
                    target = f;
                    break;
                }
            }
            if (target == null) target = photos.get(0);
        } else {
            if (advanceSlide && photos.size() > 1) {
                albumIdx = (albumIdx + 1) % photos.size();
            } else if (albumIdx >= photos.size()) {
                albumIdx = 0;
            }
            target = photos.get(albumIdx);
            int sec = Math.max(10, WallpaperAlbumStore.getIntervalSec(ctx));
            wpHandler.postDelayed(albumTick, sec * 1000L);
        }

        final File chosen = target;
        new Thread(() -> {
            Bitmap loaded = WallpaperAlbumStore.loadBitmapForScreen(chosen);
            wpHandler.post(() -> {
                if (loaded != null) {
                    if (prevPhoto != null && prevPhoto != currentPhoto && !prevPhoto.isRecycled()) {
                        prevPhoto.recycle();
                    }
                    prevPhoto = currentPhoto;
                    currentPhoto = loaded;
                    if (photoFadeAnimator != null) photoFadeAnimator.cancel();
                    photoFade = 0f;
                    photoFadeAnimator = ValueAnimator.ofFloat(0f, 1f);
                    photoFadeAnimator.setDuration(750);
                    photoFadeAnimator.setInterpolator(new DecelerateInterpolator());
                    photoFadeAnimator.addUpdateListener(a -> {
                        photoFade = (Float) a.getAnimatedValue();
                        invalidate();
                    });
                    photoFadeAnimator.start();
                }
            });
        }).start();
    }

    private void clearPhotoBitmaps() {
        if (prevPhoto != null && !prevPhoto.isRecycled()) prevPhoto.recycle();
        if (currentPhoto != null && !currentPhoto.isRecycled()) currentPhoto.recycle();
        prevPhoto = null;
        currentPhoto = null;
        photoFade = 1f;
    }

    private void drawCenterCropBitmap(Canvas canvas, Bitmap bmp, int w, int h, int alpha) {
        if (bmp == null || bmp.isRecycled() || alpha <= 0) return;
        int bw = bmp.getWidth();
        int bh = bmp.getHeight();
        if (bw <= 0 || bh <= 0) return;
        float scale = Math.max(w / (float) bw, h / (float) bh);
        int dw = Math.round(bw * scale);
        int dh = Math.round(bh * scale);
        int left = (w - dw) / 2;
        int top = (h - dh) / 2;
        photoPaint.setAlpha(alpha);
        canvas.drawBitmap(bmp, null, new Rect(left, top, left + dw, top + dh), photoPaint);
    }

    public void setThemePreset(ThemePreset preset) {
        this.theme = preset;
        rebuildShaders();
        if (!preset.adaptiveSubtle) {
            animateAccentTo(preset.primaryAccent);
        }
        invalidate();
    }

    public void animateAccentTo(int appAccent) {
        int resolved = theme.adaptiveSubtle ? appAccent : theme.primaryAccent;
        if (resolved == targetTint) return;
        if (colorAnimator != null) colorAnimator.cancel();
        startTint = currentTint;
        targetTint = resolved;
        colorAnimator = ValueAnimator.ofFloat(0f, 1f);
        colorAnimator.setDuration(360);
        colorAnimator.setInterpolator(new DecelerateInterpolator(1.5f));
        colorAnimator.addUpdateListener(a -> {
            float f = (Float) a.getAnimatedValue();
            currentTint = ColorExtractor.blend(startTint, targetTint, f);
            rebuildTintShader();
            invalidate();
        });
        colorAnimator.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        cachedW = w;
        cachedH = h;
        rebuildShaders();
    }

    private void rebuildShaders() {
        if (cachedW <= 0 || cachedH <= 0) return;
        basePaint.setShader(new LinearGradient(
            0f, 0f, 0f, cachedH,
            theme.bgElevated, theme.bgBase, Shader.TileMode.CLAMP
        ));
        hairlinePaint.setColor(theme.borderHairline);
        rebuildTintShader();
    }

    private void rebuildTintShader() {
        if (cachedW <= 0 || cachedH <= 0) return;
        int alpha = theme.adaptiveSubtle ? 26 : 16;
        subtleWarmthPaint.setShader(new RadialGradient(
            cachedW * 0.78f, cachedH * 0.22f, cachedW * 0.55f,
            new int[] {
                ColorExtractor.withAlpha(currentTint, alpha),
                0x00000000
            },
            new float[] { 0f, 1f },
            Shader.TileMode.CLAMP
        ));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        // 1. Clean matte charcoal surface OR custom uploaded Photo Wallpaper + dark cinema scrim
        if (wpMode != WallpaperAlbumStore.MODE_THEME && (currentPhoto != null || prevPhoto != null)) {
            canvas.drawColor(theme.bgBase);
            drawCenterCropBitmap(canvas, prevPhoto, w, h, Math.round((1f - photoFade) * 255));
            drawCenterCropBitmap(canvas, currentPhoto, w, h, Math.round(photoFade * 255));
            int scrimAlpha = Math.max(85, Math.min(230, Math.round((wpDimPct / 100f) * 255f)));
            scrimPaint.setColor(Color.argb(scrimAlpha, 11, 12, 15));
            canvas.drawRect(0, 0, w, h, scrimPaint);
        } else {
            canvas.drawRect(0, 0, w, h, basePaint);
        }

        // 2. Subtle warm studio falloff
        canvas.drawRect(0, 0, w, h, subtleWarmthPaint);

        // 3. Gentle floating cinema-beam particles matching matte palette
        if (particlesEnabled) {
            float normPhase = (float) (phase / (Math.PI * 2.0));
            for (int i = 0; i < PARTICLES.length; i++) {
                float[] p = PARTICLES[i];
                float py = p[1] - normPhase * p[4];
                if (py < 0f) py += 1f;
                float px = p[0] + (float) Math.sin(phase + i * 1.15f) * 0.011f;
                float pulse = 0.60f + 0.40f * (float) Math.sin(phase * 2f + i * 0.85f);
                int haloColor = (i % 3 == 0) ? currentTint : theme.textPrimary;

                particleHaloPaint.setColor(ColorExtractor.withAlpha(haloColor, (int) (p[3] * pulse * 145)));
                canvas.drawCircle(px * w, py * h, p[2] * 2.0f, particleHaloPaint);

                particleCorePaint.setColor(ColorExtractor.withAlpha(theme.textPrimary, (int) (p[3] * pulse * 145)));
                canvas.drawCircle(px * w, py * h, p[2] * 0.70f, particleCorePaint);
            }
        }
    }
}
