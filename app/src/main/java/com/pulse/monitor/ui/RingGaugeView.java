package com.pulse.monitor.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import com.pulse.monitor.monitor.Formats;

/** Circular gauge with a 270-degree gradient arc, tick marks and a smooth value animation. */
public class RingGaugeView extends View {

    private static final float START_ANGLE = 135f;
    private static final float SWEEP_ANGLE = 270f;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcRect = new RectF();

    private int[] palette = {0xFF35E3B0, 0xFF3BC8FF, 0xFF5B9DFF};
    private float progress = 0f;
    private float animatedProgress = 0f;
    private String label = "使用率";
    private boolean showTicks = true;
    private ValueAnimator animator;

    private float density;
    private float cx;
    private float cy;
    private float radius;
    private float stroke;
    private float percentSize;
    private float unitSize;
    private float labelSize;

    public RingGaugeView(Context context) {
        super(context);
        init();
    }

    public RingGaugeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public RingGaugeView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        trackPaint.setColor(0xFF1A2A3A);

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);

        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setAlpha(64);

        tickPaint.setStyle(Paint.Style.STROKE);
        tickPaint.setStrokeCap(Paint.Cap.ROUND);
        tickPaint.setColor(0xFF33485C);

        knobPaint.setStyle(Paint.Style.FILL);
        knobPaint.setColor(0xFFF6FFFC);

        valuePaint.setColor(0xFFF2F6FB);
        valuePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        valuePaint.setTextAlign(Paint.Align.LEFT);

        unitPaint.setColor(0xFF9FB0C3);
        unitPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        unitPaint.setTextAlign(Paint.Align.LEFT);

        labelPaint.setColor(0xFF8C9BAE);
        labelPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setProgress(float value) {
        float target = Formats.clamp(value, 0f, 100f);
        if (Math.abs(target - progress) < 0.01f && (animator == null || !animator.isRunning())) {
            return;
        }
        progress = target;
        if (animator != null) animator.cancel();
        if (!isAttachedToWindow()) {
            animatedProgress = target;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(animatedProgress, target);
        animator.setDuration(520L);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                animatedProgress = (float) animation.getAnimatedValue();
                invalidate();
            }
        });
        animator.start();
    }

    public void setLabel(String text) {
        label = text == null ? "" : text;
        invalidate();
    }

    public void setPalette(int... colors) {
        if (colors == null || colors.length < 2) return;
        palette = colors.clone();
        if (radius > 0f) {
            buildShader();
            invalidate();
        }
    }

    public void setShowTicks(boolean show) {
        showTicks = show;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float base = Math.min(w, h);
        cx = w / 2f;
        cy = h / 2f;
        radius = base / 2f - base * 0.105f;
        stroke = base * 0.075f;
        percentSize = base * 0.225f;
        unitSize = base * 0.105f;
        labelSize = Math.max(base * 0.082f, 8f * density);
        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius);
        trackPaint.setStrokeWidth(stroke);
        arcPaint.setStrokeWidth(stroke);
        glowPaint.setStrokeWidth(stroke * 1.9f);
        tickPaint.setStrokeWidth(Math.max(1f, density * 0.9f));
        buildShader();
    }

    private void buildShader() {
        int n = palette.length;
        int[] colors = new int[n + 1];
        float[] positions = new float[n + 1];
        for (int i = 0; i < n; i++) {
            colors[i] = palette[i];
            positions[i] = (SWEEP_ANGLE / 360f) * i / (n - 1);
        }
        colors[n] = palette[n - 1];
        positions[n] = Math.min(0.86f, SWEEP_ANGLE / 360f + 0.05f);
        SweepGradient gradient = new SweepGradient(cx, cy, colors, positions);
        Matrix matrix = new Matrix();
        matrix.setRotate(START_ANGLE, cx, cy);
        gradient.setLocalMatrix(matrix);
        arcPaint.setShader(gradient);
        glowPaint.setShader(gradient);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (radius <= 0f) return;

        if (showTicks) {
            int ticks = 37;
            for (int i = 0; i < ticks; i++) {
                float angle = START_ANGLE + SWEEP_ANGLE * i / (ticks - 1);
                double rad = Math.toRadians(angle);
                boolean major = i % 6 == 0;
                float inner = radius + stroke * 0.72f;
                float outer = radius + stroke * (major ? 1.55f : 1.28f);
                tickPaint.setAlpha(major ? 170 : 80);
                canvas.drawLine(
                        cx + (float) Math.cos(rad) * inner,
                        cy + (float) Math.sin(rad) * inner,
                        cx + (float) Math.cos(rad) * outer,
                        cy + (float) Math.sin(rad) * outer,
                        tickPaint);
            }
        }

        canvas.drawArc(arcRect, START_ANGLE, SWEEP_ANGLE, false, trackPaint);

        float sweep = SWEEP_ANGLE * animatedProgress / 100f;
        if (sweep > 0.6f) {
            canvas.drawArc(arcRect, START_ANGLE, sweep, false, glowPaint);
            canvas.drawArc(arcRect, START_ANGLE, sweep, false, arcPaint);
            if (animatedProgress > 1.2f) {
                double rad = Math.toRadians(START_ANGLE + sweep);
                float ex = cx + (float) Math.cos(rad) * radius;
                float ey = cy + (float) Math.sin(rad) * radius;
                canvas.drawCircle(ex, ey, stroke * 0.21f, knobPaint);
            }
        }

        String number = String.valueOf(Math.round(animatedProgress));
        String unit = "%";
        valuePaint.setTextSize(percentSize);
        unitPaint.setTextSize(unitSize);
        float numberWidth = valuePaint.measureText(number);
        float unitWidth = unitPaint.measureText(unit);
        float gap = unitSize * 0.12f;
        float total = numberWidth + gap + unitWidth;
        float startX = cx - total / 2f;

        Paint.FontMetrics valueFm = valuePaint.getFontMetrics();
        Paint.FontMetrics unitFm = unitPaint.getFontMetrics();
        float rowCenterY = cy - labelSize * 0.42f;
        float valueBaseline = rowCenterY - (valueFm.ascent + valueFm.descent) / 2f;
        float unitBaseline = rowCenterY - (unitFm.ascent + unitFm.descent) / 2f;

        canvas.drawText(number, startX, valueBaseline, valuePaint);
        canvas.drawText(unit, startX + numberWidth + gap, unitBaseline, unitPaint);

        if (!label.isEmpty()) {
            labelPaint.setTextSize(labelSize);
            Paint.FontMetrics labelFm = labelPaint.getFontMetrics();
            float labelCenterY = cy + percentSize * 0.62f;
            float labelBaseline = labelCenterY - (labelFm.ascent + labelFm.descent) / 2f;
            canvas.drawText(label, cx, labelBaseline, labelPaint);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        animatedProgress = progress;
    }
}
