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

    public static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
