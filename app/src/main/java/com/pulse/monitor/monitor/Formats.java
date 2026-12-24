package com.pulse.monitor.monitor;

import java.util.Locale;

public final class Formats {

    private Formats() {
    }

    public static String ghz(float ghz) {
        if (!(ghz > 0f)) return "--";
        return String.format(Locale.US, "%.2f", ghz);
    }

    public static String temp(float celsius) {
        if (Float.isNaN(celsius) || celsius <= 0f) return "--";
        return String.format(Locale.US, "%.1f", celsius);
    }

    public static String percent(float value) {
        if (Float.isNaN(value)) return "--";
        return String.format(Locale.US, "%.0f%%", clamp(value, 0f, 100f));
    }

    public static String percent1(float value) {
        if (Float.isNaN(value)) return "--";
        return String.format(Locale.US, "%.1f%%", clamp(value, 0f, 100f));
    }

    public static String mhz(float mhz) {
        if (!(mhz > 0f)) return "--";
        return String.format(Locale.US, "%.0f", mhz);
    }

    public static String bytes(long bytes) {
        if (bytes <= 0L) return "--";
        double gb = bytes / 1073741824.0;
        if (gb >= 1.0) return String.format(Locale.US, "%.1f GB", gb);
        return String.format(Locale.US, "%.0f MB", bytes / 1048576.0);
    }

    public static String bytesValue(long bytes) {
        if (bytes <= 0L) return "--";
        double gb = bytes / 1073741824.0;
        if (gb >= 1.0) return String.format(Locale.US, "%.1f", gb);
        return String.format(Locale.US, "%.0f", bytes / 1048576.0);
    }

    public static String bytesUnit(long bytes) {
        if (bytes <= 0L) return "GB";
        return bytes >= 1073741824.0 ? "GB" : "MB";
    }

    public static String storageShort(long bytes) {
        if (bytes <= 0L) return "--";
        return String.format(Locale.US, "%.0f GB", bytes / 1073741824.0);
    }

    public static String bytesCompact(long bytes) {
        if (bytes <= 0L) return "0";
        double gb = bytes / 1073741824.0;
        if (gb >= 1.0) return String.format(Locale.US, "%.1fG", gb);
        return String.format(Locale.US, "%.0fM", bytes / 1048576.0);
    }

    public static String current(int rawCurrent) {
        if (rawCurrent == Integer.MIN_VALUE || rawCurrent == 0) return "--";
        long raw = Math.abs((long) rawCurrent);
        // The platform reports microamps, but a few vendors report milliamps instead.
        long ma = raw < 10000L ? raw : raw / 1000L;
        if (ma <= 0L || ma > 20000L) return "--";
        if (ma >= 1000L) return String.format(Locale.US, "%.2f A", ma / 1000.0);
        return ma + " mA";
    }

    public static String duration(long millis) {
        if (millis <= 0L) return "--";
        long minutes = millis / 60000L;
        long days = minutes / 1440L;
        long hours = (minutes % 1440L) / 60L;
        long mins = minutes % 60L;
        if (days > 0) return days + " 天 " + hours + " 小时";
        if (hours > 0) return hours + " 小时 " + mins + " 分钟";
        return mins + " 分钟";
    }

    public static String durationShort(long millis) {
        if (millis <= 0L) return "--";
        long seconds = millis / 1000L;
        if (seconds < 60L) return seconds + " 秒";
        long minutes = seconds / 60L;
        if (minutes < 60L) return minutes + " 分钟";
        long hours = minutes / 60L;
        long mins = minutes % 60L;
        if (hours >= 24L) return (hours / 24L) + " 天 " + (hours % 24L) + " 小时";
        return mins > 0L ? hours + " 小时 " + mins + " 分" : hours + " 小时";
    }

    /** Formats a byte-per-second rate for network and storage throughput. */
    public static String speed(float bytesPerSec) {
        if (Float.isNaN(bytesPerSec) || bytesPerSec < 0f) return "--";
        if (bytesPerSec < 1024f) return String.format(Locale.US, "%.0f B/s", bytesPerSec);
        double kb = bytesPerSec / 1024.0;
        if (kb < 1024.0) {
            if (kb < 10.0) return String.format(Locale.US, "%.2f KB/s", kb);
            if (kb < 100.0) return String.format(Locale.US, "%.1f KB/s", kb);
            return String.format(Locale.US, "%.0f KB/s", kb);
        }
        return String.format(Locale.US, "%.2f MB/s", kb / 1024.0);
    }

    public static String powerW(float watts) {
        if (Float.isNaN(watts) || watts < 0f || watts > 500f) return "--";
        return String.format(Locale.US, "%.2f W", watts);
    }

    public static String millisToClock(long millis) {
        if (millis <= 0L) return "--";
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(millis);
        return String.format(Locale.US, "%04d-%02d-%02d %02d:%02d",
                c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1,
                c.get(java.util.Calendar.DAY_OF_MONTH), c.get(java.util.Calendar.HOUR_OF_DAY),
                c.get(java.util.Calendar.MINUTE));
    }

    public static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
