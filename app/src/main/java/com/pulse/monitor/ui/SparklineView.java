package com.pulse.monitor.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import com.pulse.monitor.monitor.Formats;
import com.pulse.monitor.monitor.MonitorEngine;

import java.util.ArrayList;
import java.util.List;

/** Fixed 60-second CPU usage chart: smooth line, gradient fill and dotted guides. */
public class SparklineView extends View {

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final List<Float> data = new ArrayList<>();
    private final Path linePath = new Path();
    private final Path fillPath = new Path();
    private float density;
    private boolean shaderDirty = true;
    private int accent = 0xFF35E3B0;
    private float maxValue = 100f;

    public SparklineView(Context context) {
        super(context);
        init();
    }

    public SparklineView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public SparklineView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        gridPaint.setColor(0xFF1D2D3F);
        gridPaint.setStrokeWidth(Math.max(1f, density * 0.8f));
        gridPaint.setPathEffect(new DashPathEffect(new float[]{2.5f * density, 5f * density}, 0f));

        linePaint.setColor(accent);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2.1f * density);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);

        glowPaint.setColor(accent);
        glowPaint.setAlpha(55);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(6f * density);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setStrokeJoin(Paint.Join.ROUND);

        fillPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(0xFFF6FFFC);
        dotGlowPaint.setColor(accent);
        dotGlowPaint.setAlpha(80);
    }

    public void setData(List<Float> values) {
        data.clear();
        if (values != null) {
            int from = Math.max(0, values.size() - MonitorEngine.HISTORY_SIZE);
            for (int i = from; i < values.size(); i++) {
                Float v = values.get(i);
                if (v != null) data.add(Formats.clamp(v, 0f, maxValue));
            }
        }
        invalidate();
    }

    /** Sets the value that maps to the top of the chart; defaults to 100 for percentages. */
    public void setMaxValue(float max) {
        if (!(max > 0f) || Float.isNaN(max)) return;
        maxValue = max;
        invalidate();
    }

    public float getMaxValue() {
        return maxValue;
    }

    public void setAccentColor(int color) {
        accent = color;
        linePaint.setColor(color);
        glowPaint.setColor(color);
        dotGlowPaint.setColor(color);
        shaderDirty = true;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        shaderDirty = true;
    }

    private void ensureShader(int h) {
        if (!shaderDirty || h <= 0) return;
        fillPaint.setShader(new LinearGradient(0f, 0f, 0f, h,
                (accent & 0x00FFFFFF) | 0x4D000000, accent & 0x00FFFFFF, Shader.TileMode.CLAMP));
        shaderDirty = false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;
        ensureShader((int) h);

        float padTop = 7f * density;
        float padBottom = 5f * density;
        float padSide = 3f * density;
        float chartH = Math.max(1f, h - padTop - padBottom);
        float bottom = padTop + chartH;

        // horizontal guides at 25%, 50% and 75%
        for (int i = 1; i <= 3; i++) {
            float y = padTop + chartH * i / 4f;
            canvas.drawLine(padSide, y, w - padSide, y, gridPaint);
        }

        int n = data.size();
        if (n == 0) return;

        float left = padSide;
        float right = w - padSide;
        float step = (right - left) / (MonitorEngine.HISTORY_SIZE - 1);
        float[] xs = new float[n];
        float[] ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = right - (n - 1 - i) * step;
            ys[i] = padTop + (1f - data.get(i) / maxValue) * chartH;
        }

        linePath.reset();
        linePath.moveTo(xs[0], ys[0]);
        for (int i = 1; i < n; i++) {
            float midX = (xs[i - 1] + xs[i]) / 2f;
            linePath.cubicTo(midX, ys[i - 1], midX, ys[i], xs[i], ys[i]);
        }

        if (n >= 2) {
            fillPath.reset();
            fillPath.addPath(linePath);
            fillPath.lineTo(xs[n - 1], bottom);
            fillPath.lineTo(xs[0], bottom);
            fillPath.close();
            canvas.drawPath(fillPath, fillPaint);
            canvas.drawPath(linePath, glowPaint);
            canvas.drawPath(linePath, linePaint);
        }

        float endX = xs[n - 1];
        float endY = ys[n - 1];
        canvas.drawCircle(endX, endY, 5.5f * density, dotGlowPaint);
        canvas.drawCircle(endX, endY, 2.6f * density, dotPaint);
    }
}
