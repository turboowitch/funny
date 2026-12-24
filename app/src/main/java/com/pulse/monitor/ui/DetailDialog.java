package com.pulse.monitor.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

/** Scrollable key/value dialog used by the "+" buttons on each dashboard card. */
public final class DetailDialog {

    public static final class Entry {
        final boolean header;
        final String key;
        final String value;

        private Entry(boolean header, String key, String value) {
            this.header = header;
            this.key = key;
            this.value = value;
        }

        public static Entry header(String title) {
            return new Entry(true, title == null ? "" : title, null);
        }

        public static Entry pair(String key, String value) {
            String v = value == null || value.isEmpty() ? "--" : value;
            return new Entry(false, key == null ? "" : key, v);
        }
    }

    private DetailDialog() {
    }

    public static List<Entry> entries() {
        return new ArrayList<>();
    }

    public static void show(Context context, CharSequence title, List<Entry> entries) {
        if (context == null) return;
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int padH = dp(context, 22);
        int padV = dp(context, 6);
        box.setPadding(padH, padV, padH, padV);

        if (entries != null) {
            for (Entry entry : entries) {
                if (entry == null) continue;
                if (entry.header) {
                    TextView header = new TextView(context);
                    header.setText(entry.key);
                    header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                    header.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    header.setTextColor(0xFF35E3B0);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
                    lp.topMargin = dp(context, 12);
                    lp.bottomMargin = dp(context, 2);
                    box.addView(header, lp);
                } else {
                    LinearLayout row = new LinearLayout(context);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setBaselineAligned(false);
                    LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
                    rowLp.topMargin = dp(context, 5);

                    TextView key = new TextView(context);
                    key.setText(entry.key);
                    key.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                    key.setTextColor(0xFF8C9BAE);
                    row.addView(key, new LinearLayout.LayoutParams(dp(context, 88),
                            LinearLayout.LayoutParams.WRAP_CONTENT));

                    TextView value = new TextView(context);
                    value.setText(entry.value);
                    value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                    value.setTextColor(0xFFF2F6FB);
                    value.setLineSpacing(0f, 1.15f);
                    row.addView(value, new LinearLayout.LayoutParams(0,
                            LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    box.addView(row, rowLp);
                }
            }
        }

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(false);
        scroll.setOverScrollMode(ScrollView.OVER_SCROLL_NEVER);
        scroll.addView(box);

        new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setView(scroll)
                .setPositiveButton("关闭", null)
                .show();
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
