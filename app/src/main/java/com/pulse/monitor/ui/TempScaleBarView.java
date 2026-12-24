package com.pulse.monitor.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import com.pulse.monitor.monitor.Formats;

/** A colour-zoned temperature bar (20°C - 60°C) with a marker showing the current reading. */
public class TempScaleBarView extends View {

    private static final float MIN_TEMP = 20f;
    private static final float MAX_TEMP = 60f;
    private static final int COLOR_COOL = 0xFF35E3B0;
    private static final int COLOR_WARM = 0xFFFFB454;
    private static final int COLOR_HOT = 0xFFFF6B6B;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private float temperature = Float.NaN;
    private float density;
    private boolean shaderDirty = true;

    public TempScaleBarView(Context context) {
        super(context);
        init();
    }

    public TempScaleBarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public TempScaleBarView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        trackPaint.setStyle(Paint.Style.FILL);
        fillPaint.setStyle(Paint.Style.FILL);
        knobPaint.setStyle(Paint.Style.FILL);
        knobInnerPaint.setStyle(Paint.Style.FILL);
        knobInnerPaint.setColor(0xFF0B1420);
    }

    public void setTemperature(float celsius) {
        temperature = celsius;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        shaderDirty = true;
    }

    private void ensureShader(int w) {
        if (!shaderDirty || w <= 0) return;
        LinearGradient gradient = new LinearGradient(
                0f, 0f, w, 0f,
                new int[]{COLOR_COOL, COLOR_WARM, COLOR_HOT},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP);
        trackPaint.setShader(gradient);
        trackPaint.setAlpha(62);
        fillPaint.setShader(gradient);
        fillPaint.setAlpha(255);
        shaderDirty = false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;
        ensureShader((int) w);

        float barH = Math.min(6f * density, h);
        float top = (h - barH) / 2f;
        float bottom = top + barH;
        float r = barH / 2f;
        rect.set(0f, top, w, bottom);
        canvas.drawRoundRect(rect, r, r, trackPaint);

        if (Float.isNaN(temperature) || temperature <= 0f) return;

        float fraction = Formats.clamp((temperature - MIN_TEMP) / (MAX_TEMP - MIN_TEMP), 0f, 1f);
        float knobR = 5f * density;
        float markerX = knobR + (w - 2f * knobR) * fraction;

        rect.set(0f, top, Math.max(barH, markerX), bottom);
        canvas.drawRoundRect(rect, r, r, fillPaint);

        knobPaint.setColor(colorFor(temperature));
        canvas.drawCircle(markerX, h / 2f, knobR, knobPaint);
        canvas.drawCircle(markerX, h / 2f, knobR * 0.48f, knobInnerPaint);
    }

    private static int colorFor(float temp) {
        if (temp <= 40f) {
            return blend(COLOR_COOL, COLOR_WARM, Formats.clamp((temp - MIN_TEMP) / (40f - MIN_TEMP), 0f, 1f));
        }
        return blend(COLOR_WARM, COLOR_HOT, Formats.clamp((temp - 40f) / (MAX_TEMP - 40f), 0f, 1f));
    }

    private static int blend(int from, int to, float t) {
        int r = (int) (Color.red(from) + (Color.red(to) - Color.red(from)) * t);
        int g = (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * t);
        int b = (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t);
        return Color.rgb(r, g, b);
    }
}
