package com.custom.miboxlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

public class BluetoothIconView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public BluetoothIconView(Context context) {
        super(context);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(0xFFCBD5E1);
    }

    public void setIconColor(int color) {
        paint.setColor(color);
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float cx = w * 0.5f;
        float top = h * 0.14f;
        float bot = h * 0.86f;
        float mid = h * 0.50f;
        float dx = w * 0.27f;
        float dy = h * 0.18f;

        paint.setStrokeWidth(Math.max(2f, w * 0.11f));

        path.reset();
        // Upper-left tail -> center -> bottom-right -> bottom -> top -> upper-right -> center -> lower-left
        path.moveTo(cx - dx, mid - dy);
        path.lineTo(cx + dx, mid + dy);
        path.lineTo(cx, bot);
        path.lineTo(cx, top);
        path.lineTo(cx + dx, mid - dy);
        path.lineTo(cx - dx, mid + dy);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawPath(path, paint);
    }
}
