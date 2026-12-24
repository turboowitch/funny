package com.pulse.monitor.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import com.pulse.monitor.monitor.Formats;

/** Rounded horizontal meter with a horizontal gradient fill. */
public class MeterBarView extends View {

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private float progress = 0f;
    private float animated = 0f;
    private int startColor = 0xFF35E3B0;
    private int endColor = 0xFF3BC8FF;
    private boolean animate = true;
    private boolean shaderDirty = true;
    private ValueAnimator animator;

    public MeterBarView(Context context) {
        super(context);
        init();
    }

    public MeterBarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public MeterBarView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setWillNotDraw(false);
        trackPaint.setColor(0xFF1A2A3A);
        fillPaint.setStyle(Paint.Style.FILL);
    }

    public void setColors(int start, int end) {
        startColor = start;
        endColor = end;
        shaderDirty = true;
        invalidate();
    }

    public void setAnimate(boolean enabled) {
        animate = enabled;
        if (!enabled && animator != null) {
            animator.cancel();
            animator = null;
            animated = progress;
        }
    }

    public void setProgress(float fraction) {
        float target = Formats.clamp(fraction, 0f, 1f);
        if (Math.abs(target - progress) < 0.0005f && (animator == null || !animator.isRunning())) {
            return;
        }
        progress = target;
        if (!animate || !isAttachedToWindow()) {
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
            animated = target;
            invalidate();
            return;
        }
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(animated, target);
        animator.setDuration(480L);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                animated = (float) animation.getAnimatedValue();
                invalidate();
            }
        });
        animator.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        shaderDirty = true;
    }

    private void ensureShader(int w) {
        if (!shaderDirty || w <= 0) return;
        fillPaint.setShader(new LinearGradient(0f, 0f, w, 0f, startColor, endColor, Shader.TileMode.CLAMP));
        shaderDirty = false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;
        float r = h / 2f;
        rect.set(0f, 0f, w, h);
        canvas.drawRoundRect(rect, r, r, trackPaint);

        float fillWidth = w * animated;
        if (fillWidth > 0.5f) {
            fillWidth = Math.max(h, Math.min(w, fillWidth));
            ensureShader((int) w);
            rect.set(0f, 0f, fillWidth, h);
            canvas.drawRoundRect(rect, r, r, fillPaint);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        animated = progress;
    }
}
