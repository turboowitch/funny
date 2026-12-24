package com.pulse.monitor.monitor;

import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Process;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Reads foreground usage time for installed apps. Android exposes app usage only after the
 * user grants the Usage Access permission; per-app CPU or battery attribution needs Shizuku
 * or root and is intentionally not attempted here.
 */
public final class AppUsageReader {

    public static final class Item {
        public final String packageName;
        public final String label;
        public final long foregroundMs;

        public Item(String packageName, String label, long foregroundMs) {
            this.packageName = packageName;
            this.label = label;
            this.foregroundMs = foregroundMs;
        }
    }

    private AppUsageReader() {
    }

    public static boolean hasPermission(Context context) {
        if (context == null) return false;
        try {
            AppOpsManager ops = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
            if (ops == null) return false;
            int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(), context.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable e) {
            return false;
        }
    }

    public static List<Item> topApps(Context context, int limit) {
        List<Item> out = new ArrayList<>();
        if (context == null || limit <= 0 || !hasPermission(context)) return out;
        try {
            UsageStatsManager usm = (UsageStatsManager) context.getSystemService(
                    Context.USAGE_STATS_SERVICE);
            if (usm == null) return out;
            long end = System.currentTimeMillis();
            long begin = end - 24L * 3600_000L;
            Map<String, UsageStats> stats = usm.queryAndAggregateUsageStats(begin, end);
            if (stats == null) return out;
            PackageManager pm = context.getPackageManager();
            String self = context.getPackageName();
            for (Map.Entry<String, UsageStats> entry : stats.entrySet()) {
                String pkg = entry.getKey();
                UsageStats usage = entry.getValue();
                if (pkg == null || usage == null || pkg.equals(self)) continue;
                long fg = usage.getTotalTimeInForeground();
                if (fg <= 0L) continue;
                String label = pkg;
                try {
                    ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
                    CharSequence cs = pm.getApplicationLabel(info);
                    if (cs != null && cs.length() > 0) label = cs.toString();
                } catch (Exception ignored) {
                }
                out.add(new Item(pkg, label, fg));
            }
            Collections.sort(out, new Comparator<Item>() {
                @Override
                public int compare(Item a, Item b) {
                    return Long.compare(b.foregroundMs, a.foregroundMs);
                }
            });
            if (out.size() > limit) return new ArrayList<>(out.subList(0, limit));
        } catch (Throwable ignored) {
        }
        return out;
    }
}
