package com.custom.miboxlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * Clean Swiss-industrial square monogram mark for CODEX TV (Braun/Leica inspired).
 */
public class CodexLogoView extends View {

    private int accent = 0xFFE05A2B;
    private int ink = 0xFFF3F1EC;

    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public CodexLogoView(Context context) {
        super(context);
        boxPaint.setStyle(Paint.Style.STROKE);
        innerPaint.setStyle(Paint.Style.STROKE);
        innerPaint.setStrokeCap(Paint.Cap.SQUARE);
        dotPaint.setStyle(Paint.Style.FILL);
    }

    public void setColors(int primary, int secondary) {
        this.accent = primary;
        this.ink = secondary;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float s = Math.min(w, h);
        float stroke = Math.max(2.5f, s * 0.09f);
        float pad = stroke;
        rect.set(pad, pad, w - pad, h - pad);

        boxPaint.setStrokeWidth(stroke);
        boxPaint.setColor(ink);
        canvas.drawRoundRect(rect, s * 0.22f, s * 0.22f, boxPaint);

        // Minimal horizontal precision bar + Braun red/terracotta signal dot
        innerPaint.setStrokeWidth(stroke);
        innerPaint.setColor(ink);
        float cy = h * 0.5f;
        canvas.drawLine(w * 0.27f, cy, w * 0.56f, cy, innerPaint);

        dotPaint.setColor(accent);
        canvas.drawCircle(w * 0.72f, cy, s * 0.11f, dotPaint);
    }
}
