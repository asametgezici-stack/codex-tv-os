package com.custom.miboxlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

public class SecondsBarView extends View {

    private float progress = 0f;
    private int accent = 0xFFE05A2B;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private final RectF fillRect = new RectF();

    public SecondsBarView(Context context) {
        super(context);
        trackPaint.setColor(0xFF282B32);
    }

    public void setColors(int primary, int secondary) {
        this.accent = primary;
        fillPaint.setColor(primary);
        invalidate();
    }

    public void setSeconds(int sec) {
        this.progress = Math.max(0.02f, Math.min(1f, (sec + 1) / 60f));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cy = h * 0.5f;
        float barH = Math.min(h * 0.45f, 4f);
        float r = barH * 0.5f;

        trackRect.set(0, cy - r, w, cy + r);
        canvas.drawRoundRect(trackRect, r, r, trackPaint);

        float fw = Math.max(barH, w * progress);
        fillRect.set(0, cy - r, fw, cy + r);
        fillPaint.setColor(accent);
        canvas.drawRoundRect(fillRect, r, r, fillPaint);
    }
}
