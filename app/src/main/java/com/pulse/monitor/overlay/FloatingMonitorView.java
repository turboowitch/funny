package com.pulse.monitor.overlay;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.pulse.monitor.monitor.Formats;
import com.pulse.monitor.monitor.MonitorSnapshot;

import java.util.List;

/**
 * Self-drawn floating widget. Collapsed it is a compact pill with CPU speed, memory and
 * temperature; tapping expands it into a detailed panel. Dragging anywhere moves the window.
 */
public class FloatingMonitorView extends View {

    public interface Listener {
        void onClose();

        void onExpandedChanged(boolean expanded);

        void onDragStart();

        void onDrag(int dx, int dy);

        void onDragEnd();

        void onOverlaySizeChanged(int width, int height);
    }

    private static final int COLLAPSED_WIDTH_DP = 286;
    private static final int COLLAPSED_HEIGHT_DP = 56;
    private static final int EXPANDED_WIDTH_DP = 304;
    private static final int EXPANDED_HEIGHT_DP = 342;

    private static final int COLOR_TEXT = 0xFFF2F6FB;
    private static final int COLOR_SECONDARY = 0xFF8C9BAE;
    private static final int COLOR_TERTIARY = 0xFF5E6D80;
    private static final int COLOR_LABEL = 0xFF8293A7;
    private static final int COLOR_ACCENT = 0xFF35E3B0;
    private static final int COLOR_CYAN = 0xFF3BC8FF;
    private static final int COLOR_BLUE = 0xFF5B9DFF;
    private static final int COLOR_BLUE_LIGHT = 0xFF8B9DFF;
    private static final int COLOR_ORANGE = 0xFFFFB454;
    private static final int COLOR_RED = 0xFFFF6B6B;
    private static final int COLOR_TRACK = 0xFF1A2A3A;
    private static final int COLOR_DIVIDER = 0xFF1B2A3A;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private final Typeface mediumTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final float density;
    private final float touchSlop;

    private MonitorSnapshot snapshot;
    private boolean expanded;
    private Listener listener;

    private float downRawX;
    private float downRawY;
    private boolean moved;
    private boolean closePressed;

    public FloatingMonitorView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setWillNotDraw(false);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setSnapshot(MonitorSnapshot snapshot) {
        this.snapshot = snapshot;
        invalidate();
    }

    public boolean isExpanded() {
        return expanded;
    }

    public void setExpanded(boolean value) {
        if (expanded == value) return;
        expanded = value;
        requestLayout();
        invalidate();
    }

    private float dp(float value) {
        return value * density;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredW = Math.round(dp(expanded ? EXPANDED_WIDTH_DP : COLLAPSED_WIDTH_DP));
        int desiredH = Math.round(dp(expanded ? EXPANDED_HEIGHT_DP : COLLAPSED_HEIGHT_DP));
        setMeasuredDimension(resolveSize(desiredW, widthMeasureSpec),
                resolveSize(desiredH, heightMeasureSpec));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (listener != null) listener.onOverlaySizeChanged(w, h);
    }

    // ---------------------------------------------------------------------------------------------
    // Drawing
    // ---------------------------------------------------------------------------------------------

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;

        float radius = dp(expanded ? 24f : 28f);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setShader(new LinearGradient(0f, 0f, 0f, h,
                new int[]{0xF2132637, 0xF20A131E}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fillPaint);
        fillPaint.setShader(null);

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(dp(1f));
        strokePaint.setColor(0xFF2B4652);
        rect.set(dp(0.5f), dp(0.5f), w - dp(0.5f), h - dp(0.5f));
        canvas.drawRoundRect(rect, radius, radius, strokePaint);

        if (expanded) {
            drawExpanded(canvas, w, h);
        } else {
            drawCollapsed(canvas, w, h);
        }
    }

    private void drawCollapsed(Canvas canvas, float w, float h) {
        float cy = h / 2f;
        float usage = snapshot != null ? snapshot.cpuUsage : 0f;

        // Mini usage ring
        float ringCx = dp(27f);
        float ringR = dp(10.5f);
        rect.set(ringCx - ringR, cy - ringR, ringCx + ringR, cy + ringR);
        barPaint.setStyle(Paint.Style.STROKE);
        barPaint.setStrokeCap(Paint.Cap.ROUND);
        barPaint.setStrokeWidth(dp(2.6f));
        barPaint.setShader(null);
        barPaint.setColor(0xFF223548);
        canvas.drawArc(rect, 135f, 270f, false, barPaint);
        float sweep = 270f * Formats.clamp(usage, 0f, 100f) / 100f;
        if (sweep > 1f) {
            barPaint.setColor(COLOR_ACCENT);
            canvas.drawArc(rect, 135f, sweep, false, barPaint);
        }
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(COLOR_ACCENT);
        canvas.drawCircle(ringCx, cy, dp(1.7f), fillPaint);

        float labelY = cy - dp(3.2f);
        float valueY = cy + dp(11f);
        float x1 = dp(48f);
        float x2 = dp(138f);
        float x3 = dp(196f);

        String cpuValue = "--";
        if (snapshot != null && snapshot.avgFreqGhz > 0f) {
            cpuValue = Formats.ghz(snapshot.avgFreqGhz) + " GHz";
        }
        String memValue = snapshot != null ? Formats.percent1(snapshot.memUsage) : "--";
        String tempValue = "--";
        int tempColor = COLOR_TEXT;
        if (snapshot != null) {
            float t = snapshot.displayTempC();
            if (!Float.isNaN(t) && t > 0f) {
                tempValue = Formats.temp(t) + "°";
                tempColor = temperatureColor(t);
            }
        }

        drawCollapsedColumn(canvas, x1, labelY, valueY, "CPU", cpuValue, COLOR_TEXT);
        drawCollapsedColumn(canvas, x2, labelY, valueY, "内存", memValue, COLOR_TEXT);
        drawCollapsedColumn(canvas, x3, labelY, valueY, "温度", tempValue, tempColor);

        // Dividers
        strokePaint.setStrokeWidth(dp(1f));
        strokePaint.setColor(COLOR_DIVIDER);
        float dy1 = cy - dp(11f);
        float dy2 = cy + dp(11f);
        canvas.drawLine(dp(127f), dy1, dp(127f), dy2, strokePaint);
        canvas.drawLine(dp(185f), dy1, dp(185f), dy2, strokePaint);

        // Chevron pointing down (tap to expand)
        float chevronX = w - dp(17f);
        strokePaint.setStrokeWidth(dp(1.6f));
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setColor(0xFF7F90A4);
        canvas.drawLine(chevronX - dp(4f), cy - dp(2f), chevronX, cy + dp(2f), strokePaint);
        canvas.drawLine(chevronX, cy + dp(2f), chevronX + dp(4f), cy - dp(2f), strokePaint);
    }

    private void drawCollapsedColumn(Canvas canvas, float x, float labelY, float valueY,
                                     String label, String value, int valueColor) {
        textPaint.setTypeface(mediumTypeface);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(dp(8.2f));
        textPaint.setColor(COLOR_LABEL);
        canvas.drawText(label, x, labelY, textPaint);

        textPaint.setTextSize(dp(12.8f));
        textPaint.setColor(valueColor);
        canvas.drawText(value, x, valueY, textPaint);
    }

    private void drawExpanded(Canvas canvas, float w, float h) {
        float left = dp(16f);
        float right = w - dp(16f);
        float innerW = right - left;

        // Header
        float headerCy = dp(28f);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(COLOR_ACCENT);
        fillPaint.setAlpha(46);
        canvas.drawCircle(left + dp(5f), headerCy, dp(6.6f), fillPaint);
        fillPaint.setAlpha(255);
        canvas.drawCircle(left + dp(5f), headerCy, dp(3f), fillPaint);

        textPaint.setTypeface(mediumTypeface);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(dp(11f));
        textPaint.setColor(0xFFC7D3E1);
        canvas.drawText("芯脉 · 实时监控", left + dp(16f), headerCy + dp(4f), textPaint);

        // Close button
        float closeCx = w - dp(28f);
        float closeR = dp(12f);
        fillPaint.setColor(0xFF182838);
        canvas.drawCircle(closeCx, headerCy, closeR, fillPaint);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(dp(1f));
        strokePaint.setColor(0xFF2E4457);
        canvas.drawCircle(closeCx, headerCy, closeR, strokePaint);
        strokePaint.setStrokeWidth(dp(1.6f));
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setColor(0xFFC7D3E1);
        float xr = dp(4f);
        canvas.drawLine(closeCx - xr, headerCy - xr, closeCx + xr, headerCy + xr, strokePaint);
        canvas.drawLine(closeCx - xr, headerCy + xr, closeCx + xr, headerCy - xr, strokePaint);

        drawDivider(canvas, left, right, dp(48f));

        MonitorSnapshot s = snapshot;

        // CPU block
        float usage = s != null ? s.cpuUsage : 0f;
        drawBlockLabel(canvas, left, dp(64f), "CPU 速度");
        String loadText = "--";
        if (s != null) {
            loadText = "负载 " + Math.round(usage) + "%" + (s.cpuUsageReliable ? "" : " · 估算");
        }
        drawRightText(canvas, right, dp(64f), loadText, COLOR_ACCENT, dp(10f));
        if (s != null && s.avgFreqGhz > 0f) {
            String freq = Formats.ghz(s.avgFreqGhz);
            textPaint.setTypeface(mediumTypeface);
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTextSize(dp(23f));
            textPaint.setColor(COLOR_TEXT);
            canvas.drawText(freq, left, dp(92f), textPaint);
            float freqWidth = textPaint.measureText(freq);
            textPaint.setTextSize(dp(11f));
            textPaint.setColor(COLOR_SECONDARY);
            canvas.drawText("GHz", left + freqWidth + dp(4f), dp(90f), textPaint);
        } else {
            drawBigText(canvas, left, dp(92f), "--", COLOR_SECONDARY);
        }
        drawGradientBar(canvas, left, right, dp(100f), dp(105f), usage / 100f,
                COLOR_ACCENT, COLOR_CYAN);

        drawDivider(canvas, left, right, dp(117f));

        // Memory block
        drawBlockLabel(canvas, left, dp(133f), "内存");
        float memUsage = s != null ? s.memUsage : 0f;
        drawRightText(canvas, right, dp(133f), s != null ? Formats.percent1(memUsage) : "--",
                COLOR_BLUE, dp(10f));
        if (s != null && s.memTotal > 0L) {
            String mem = Formats.bytesValue(s.memUsed) + " / " + Formats.bytes(s.memTotal);
            textPaint.setTypeface(mediumTypeface);
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTextSize(dp(16f));
            textPaint.setColor(COLOR_TEXT);
            canvas.drawText(mem, left, dp(155f), textPaint);
        } else {
            textPaint.setTypeface(mediumTypeface);
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTextSize(dp(16f));
            textPaint.setColor(COLOR_SECONDARY);
            canvas.drawText("--", left, dp(155f), textPaint);
        }
        drawGradientBar(canvas, left, right, dp(163f), dp(168f), memUsage / 100f,
                COLOR_BLUE, 0xFF7FB0FF);

        drawDivider(canvas, left, right, dp(180f));

        // Temperature block
        String tempSource = s != null ? s.displayTempSource() : "--";
        drawBlockLabel(canvas, left, dp(196f), "温度 · " + tempSource);
        float temp = s != null ? s.displayTempC() : Float.NaN;
        boolean hasTemp = !Float.isNaN(temp) && temp > 0f;
        int tempColor = hasTemp ? temperatureColor(temp) : COLOR_SECONDARY;
        drawRightText(canvas, right, dp(196f), hasTemp ? temperatureLabel(s, temp) : "不可用",
                tempColor, dp(10f));
        textPaint.setTypeface(mediumTypeface);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(dp(16f));
        textPaint.setColor(tempColor);
        canvas.drawText(hasTemp ? Formats.temp(temp) + "°C" : "--", left, dp(218f), textPaint);
        drawTemperatureBar(canvas, left, right, dp(226f), dp(231f), hasTemp ? temp : Float.NaN);

        drawDivider(canvas, left, right, dp(244f));

        // Per-core frequency strip
        drawBlockLabel(canvas, left, dp(259f), "各核心频率");
        if (s != null && s.maxFreqGhz > 0f) {
            drawRightText(canvas, right, dp(259f), "最高 " + Formats.ghz(s.maxFreqGhz) + " GHz",
                    COLOR_TERTIARY, dp(9f));
        }
        drawCoreStrip(canvas, left, innerW, dp(266f), dp(298f), dp(311f), s);

        // Footer hint
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(dp(8.5f));
        textPaint.setColor(0xFF566579);
        canvas.drawText("拖动移动 · 点击空白处收起", w / 2f, dp(328f), textPaint);
    }

    private void drawBlockLabel(Canvas canvas, float x, float y, String text) {
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(dp(9.5f));
        textPaint.setColor(COLOR_SECONDARY);
        canvas.drawText(text, x, y, textPaint);
    }

    private void drawRightText(Canvas canvas, float right, float y, String text, int color, float size) {
        textPaint.setTypeface(mediumTypeface);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setTextSize(size);
        textPaint.setColor(color);
        canvas.drawText(text, right, y, textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
    }

    private void drawBigText(Canvas canvas, float x, float y, String text, int color) {
        textPaint.setTypeface(mediumTypeface);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(dp(23f));
        textPaint.setColor(color);
        canvas.drawText(text, x, y, textPaint);
    }

    private void drawDivider(Canvas canvas, float left, float right, float y) {
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(dp(1f));
        strokePaint.setColor(COLOR_DIVIDER);
        canvas.drawLine(left, y, right, y, strokePaint);
    }

    private void drawGradientBar(Canvas canvas, float left, float right, float top, float bottom,
                                 float fraction, int startColor, int endColor) {
        float r = (bottom - top) / 2f;
        barPaint.setStyle(Paint.Style.FILL);
        barPaint.setShader(null);
        barPaint.setColor(COLOR_TRACK);
        rect.set(left, top, right, bottom);
        canvas.drawRoundRect(rect, r, r, barPaint);

        float f = Formats.clamp(fraction, 0f, 1f);
        float fillWidth = (right - left) * f;
        if (fillWidth > 0.5f) {
            fillWidth = Math.max(bottom - top, Math.min(right - left, fillWidth));
            barPaint.setShader(new LinearGradient(left, 0f, right, 0f, startColor, endColor,
                    Shader.TileMode.CLAMP));
            rect.set(left, top, left + fillWidth, bottom);
            canvas.drawRoundRect(rect, r, r, barPaint);
            barPaint.setShader(null);
        }
    }

    private void drawTemperatureBar(Canvas canvas, float left, float right, float top, float bottom,
                                    float temp) {
        float r = (bottom - top) / 2f;
        int[] colors = {COLOR_ACCENT, COLOR_ORANGE, COLOR_RED};
        float[] positions = {0f, 0.5f, 1f};
        LinearGradient gradient = new LinearGradient(left, 0f, right, 0f, colors, positions,
                Shader.TileMode.CLAMP);

        barPaint.setStyle(Paint.Style.FILL);
        barPaint.setShader(gradient);
        barPaint.setAlpha(66);
        rect.set(left, top, right, bottom);
        canvas.drawRoundRect(rect, r, r, barPaint);

        if (Float.isNaN(temp) || temp <= 0f) {
            barPaint.setShader(null);
            barPaint.setAlpha(255);
            return;
        }
        float fraction = Formats.clamp((temp - 20f) / 40f, 0f, 1f);
        float knobR = dp(4.6f);
        float markerX = left + knobR + (right - left - 2f * knobR) * fraction;

        barPaint.setAlpha(255);
        rect.set(left, top, Math.max(left + (bottom - top), markerX), bottom);
        canvas.drawRoundRect(rect, r, r, barPaint);
        barPaint.setShader(null);

        knobPaint.setStyle(Paint.Style.FILL);
        knobPaint.setColor(temperatureColor(temp));
        canvas.drawCircle(markerX, (top + bottom) / 2f, knobR, knobPaint);
        fillPaint.setColor(0xFF0B1420);
        canvas.drawCircle(markerX, (top + bottom) / 2f, knobR * 0.48f, fillPaint);
    }

    private void drawCoreStrip(Canvas canvas, float left, float innerW, float top, float bottom,
                               float labelBaseline, MonitorSnapshot s) {
        if (s == null || s.cores.isEmpty()) return;
        int n = s.cores.size();
        float slot = innerW / n;
        float barW = Math.min(dp(18f), slot * 0.52f);
        float barH = bottom - top;
        float globalMax = s.maxFreqGhz;

        for (int i = 0; i < n; i++) {
            MonitorSnapshot.CoreStat core = s.cores.get(i);
            float cx = left + slot * (i + 0.5f);
            float l = cx - barW / 2f;
            float r = cx + barW / 2f;

            barPaint.setStyle(Paint.Style.FILL);
            barPaint.setShader(null);
            barPaint.setColor(0xFF182838);
            rect.set(l, top, r, bottom);
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, barPaint);

            float fraction = core.maxGhz > 0f
                    ? Formats.clamp(core.curGhz / core.maxGhz, 0f, 1f) : 0f;
            if (fraction > 0.015f) {
                float fillH = Math.max(dp(3f), barH * fraction);
                boolean highTier = globalMax > 0f && core.maxGhz >= globalMax * 0.85f;
                int start = highTier ? COLOR_ACCENT : COLOR_BLUE;
                int end = highTier ? COLOR_CYAN : COLOR_BLUE_LIGHT;
                barPaint.setShader(new LinearGradient(0f, top, 0f, bottom, start, end,
                        Shader.TileMode.CLAMP));
                rect.set(l, bottom - fillH, r, bottom);
                canvas.drawRoundRect(rect, barW / 2f, barW / 2f, barPaint);
                barPaint.setShader(null);
            }

            textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(dp(7.5f));
            textPaint.setColor(COLOR_TERTIARY);
            canvas.drawText(String.valueOf(i), cx, labelBaseline, textPaint);
        }
        textPaint.setTextAlign(Paint.Align.LEFT);
    }

    private static int temperatureColor(float temp) {
        if (temp >= 48f) return COLOR_RED;
        if (temp >= 40f) return COLOR_ORANGE;
        return COLOR_ACCENT;
    }

    private static String temperatureLabel(MonitorSnapshot s, float temp) {
        if (s.thermalStatus >= 3) return "过热";
        if (temp >= 48f) return "过热";
        if (temp >= 40f || s.thermalStatus == 1 || s.thermalStatus == 2) return "偏热";
        return "正常";
    }

    // ---------------------------------------------------------------------------------------------
    // Touch handling: tap toggles, drag moves, close button dismisses
    // ---------------------------------------------------------------------------------------------

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                moved = false;
                closePressed = expanded && isInCloseArea(event.getX(), event.getY());
                return true;

            case MotionEvent.ACTION_MOVE: {
                float dx = event.getRawX() - downRawX;
                float dy = event.getRawY() - downRawY;
                if (!moved && Math.hypot(dx, dy) > touchSlop) {
                    moved = true;
                    closePressed = false;
                    if (listener != null) listener.onDragStart();
                }
                if (moved && listener != null) {
                    listener.onDrag(Math.round(dx), Math.round(dy));
                }
                return true;
            }

            case MotionEvent.ACTION_UP:
                if (closePressed && isInCloseArea(event.getX(), event.getY())) {
                    closePressed = false;
                    if (listener != null) listener.onClose();
                    return true;
                }
                closePressed = false;
                if (moved) {
                    if (listener != null) listener.onDragEnd();
                } else {
                    performClick();
                    toggleExpanded();
                }
                return true;

            case MotionEvent.ACTION_CANCEL:
                if (moved && listener != null) listener.onDragEnd();
                moved = false;
                closePressed = false;
                return true;

            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private void toggleExpanded() {
        expanded = !expanded;
        requestLayout();
        invalidate();
        if (listener != null) listener.onExpandedChanged(expanded);
    }

    private boolean isInCloseArea(float x, float y) {
        return expanded && x >= getWidth() - dp(56f) && y <= dp(56f);
    }
}
