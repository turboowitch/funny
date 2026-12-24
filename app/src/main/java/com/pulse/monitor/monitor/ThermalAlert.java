package com.pulse.monitor.monitor;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.pulse.monitor.R;

/**
 * Watches the temperature of the current snapshot and raises a high-priority notification
 * when the battery or CPU crosses a safe threshold. Alerts are rate-limited.
 */
public final class ThermalAlert {

    public static final String CHANNEL_ID = "thermal_alert";
    public static final int NOTIFICATION_ID = 2002;
    public static final float BATTERY_LIMIT_C = 45f;
    public static final float CPU_LIMIT_C = 75f;
    static final long COOLDOWN_MS = 5 * 60_000L;

    private static long lastAlertAt = Long.MIN_VALUE;

    private ThermalAlert() {
    }

    public static boolean isOverheat(MonitorSnapshot s) {
        if (s == null) return false;
        if (s.thermalStatus >= 3) return true;
        if (!Float.isNaN(s.batteryTempC) && s.batteryTempC >= BATTERY_LIMIT_C) return true;
        return s.cpuTempAvailable && !Float.isNaN(s.cpuTempC) && s.cpuTempC >= CPU_LIMIT_C;
    }

    public static String alertSummary(MonitorSnapshot s) {
        StringBuilder sb = new StringBuilder();
        if (s.cpuTempAvailable && !Float.isNaN(s.cpuTempC) && s.cpuTempC >= CPU_LIMIT_C) {
            sb.append("CPU ").append(Formats.temp(s.cpuTempC)).append("°C");
        }
        if (!Float.isNaN(s.batteryTempC) && s.batteryTempC >= BATTERY_LIMIT_C) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("电池 ").append(Formats.temp(s.batteryTempC)).append("°C");
        }
        if (sb.length() == 0 && s.thermalStatus >= 3) {
            sb.append("系统热状态等级 ").append(s.thermalStatus);
        }
        return sb.toString();
    }

    public static void maybeNotify(Context context, MonitorSnapshot s) {
        if (context == null || !isOverheat(s)) return;
        long now = SystemClock.elapsedRealtime();
        if (lastAlertAt != Long.MIN_VALUE && now - lastAlertAt < COOLDOWN_MS) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        try {
            NotificationManager nm = context.getSystemService(NotificationManager.class);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "高温提醒",
                        NotificationManager.IMPORTANCE_HIGH);
                channel.setDescription("设备温度过高时提醒");
                nm.createNotificationChannel(channel);
            }
            String summary = alertSummary(s);
            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_monitor)
                    .setContentTitle("设备温度偏高")
                    .setContentText(summary.isEmpty() ? "建议降低负载或暂停充电"
                            : summary + "，建议降低负载或暂停充电")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setColor(0xFFFF6B6B);
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build());
            lastAlertAt = now;
        } catch (Throwable ignored) {
            // Notification failures (permission revoked, channel blocked) must not break sampling.
        }
    }

    static void resetForTest() {
        lastAlertAt = Long.MIN_VALUE;
    }
}
