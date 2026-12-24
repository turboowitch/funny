package com.pulse.monitor.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/** Static ambient background: deep navy with soft teal/blue glows. */
public class BackdropView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int width;
    private int height;

    public BackdropView(Context context) {
        super(context);
    }

    public BackdropView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        width = w;
        height = h;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = width > 0 ? width : getWidth();
        int h = height > 0 ? height : getHeight();
        if (w <= 0 || h <= 0) return;

        canvas.drawColor(0xFF060A11);

        paint.setShader(new RadialGradient(w * 0.08f, h * 0.02f, w * 0.95f,
                new int[]{0x3320C9A5, 0x00060A11}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h * 0.62f, paint);

        paint.setShader(new RadialGradient(w * 0.98f, h * 0.10f, w * 0.85f,
                new int[]{0x2A2E6BFF, 0x00060A11}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h * 0.55f, paint);

        paint.setShader(new RadialGradient(w * 0.5f, h * 1.02f, w * 0.9f,
                new int[]{0x1FA78BFA, 0x00060A11}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, h * 0.45f, w, h, paint);
    }
}
