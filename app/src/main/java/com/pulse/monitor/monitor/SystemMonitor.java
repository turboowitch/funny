package com.pulse.monitor.monitor;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Rect;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.StatFs;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reads CPU, memory, thermal and battery data from Android APIs and kernel sysfs/procfs nodes.
 * All file access is best-effort: locked-down devices simply produce "unavailable" values.
 */
public final class SystemMonitor {

    private static final String CPU_ROOT = "/sys/devices/system/cpu/";

    private final Context appContext;
    private final ActivityManager activityManager;
    private final BatteryManager batteryManager;
    private final PowerManager powerManager;
    private final GpuReader gpuReader;

    private final int coreCount;
    private final float[] coreMaxGhz;
    private final float[] coreMinGhz;

    private long prevCpuTotal = -1L;
    private long prevCpuIdle = -1L;

    private final List<String> thermalPaths = new ArrayList<>();
    private String thermalSource = "";
    private long lastThermalScan;

    private final String socTitle;
    private final String socSubtitle;
    private final String abi;
    private final String deviceModel;
    private final String androidVersion;
    private final String resolution;
    private final long storageTotal;
    private final long storageAvail;

    public SystemMonitor(Context context) {
        appContext = context.getApplicationContext();
        activityManager = (ActivityManager) appContext.getSystemService(Context.ACTIVITY_SERVICE);
        batteryManager = (BatteryManager) appContext.getSystemService(Context.BATTERY_SERVICE);
        powerManager = (PowerManager) appContext.getSystemService(Context.POWER_SERVICE);
        gpuReader = new GpuReader(appContext);

        coreCount = Math.max(1, Runtime.getRuntime().availableProcessors());
        coreMaxGhz = new float[coreCount];
        coreMinGhz = new float[coreCount];

        abi = Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0
                ? Build.SUPPORTED_ABIS[0] : "";

        String rawModel = "";
        String rawVendor = "";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            rawModel = clean(Build.SOC_MODEL);
            rawVendor = clean(Build.SOC_MANUFACTURER);
        }
        String procHardware = readCpuHardware();
        if (rawModel.isEmpty()) rawModel = procHardware;
        if (rawModel.isEmpty()) rawModel = clean(Build.HARDWARE);

        String friendly = SocNames.friendlyName(rawModel);
        if (friendly == null) friendly = SocNames.friendlyNameFromText(rawModel);
        String vendorLabel = SocNames.vendorLabel(rawVendor);
        if (friendly != null) {
            socTitle = friendly;
            StringBuilder sub = new StringBuilder();
            if (!vendorLabel.isEmpty()) sub.append(vendorLabel).append(" · ");
            sub.append(rawModel).append(" · ").append(abi);
            socSubtitle = sub.toString();
        } else if (!rawModel.isEmpty()) {
            socTitle = (vendorLabel.isEmpty() ? "" : vendorLabel + " ") + rawModel;
            socSubtitle = "架构 " + abi;
        } else {
            socTitle = "未知处理器";
            socSubtitle = "架构 " + abi;
        }

        deviceModel = buildDeviceModel();
        androidVersion = "Android " + Build.VERSION.RELEASE + " · API " + Build.VERSION.SDK_INT;
        resolution = readResolution();

        long st = 0L;
        long sa = 0L;
        try {
            StatFs statFs = new StatFs(Environment.getDataDirectory().getPath());
            st = statFs.getTotalBytes();
            sa = statFs.getAvailableBytes();
        } catch (Exception ignored) {
        }
        storageTotal = st;
        storageAvail = sa;

        long[] cpuTimes = readCpuTimes();
        if (cpuTimes != null) {
            prevCpuTotal = cpuTimes[0];
            prevCpuIdle = cpuTimes[1];
        }
    }

    public int getCoreCount() {
        return coreCount;
    }

    public String getSocTitle() {
        return socTitle;
    }

    public MonitorSnapshot sample() {
        MonitorSnapshot s = new MonitorSnapshot();
        s.timestamp = System.currentTimeMillis();
        s.coreCount = coreCount;
        s.socTitle = socTitle;
        s.socSubtitle = socSubtitle;
        s.abi = abi;
        s.deviceModel = deviceModel;
        s.androidVersion = androidVersion;
        s.resolution = resolution;
        s.storageTotal = storageTotal;
        s.storageAvail = storageAvail;
        s.uptimeMs = SystemClock.elapsedRealtime();

        readCpu(s);
        readMemory(s);
        readGpu(s);
        readBattery(s);
        readThermal(s);
        readThermalStatus(s);
        return s;
    }

    // ---------------------------------------------------------------------------------------------
    // CPU
    // ---------------------------------------------------------------------------------------------

    private void readCpu(MonitorSnapshot s) {
        float usage = -1f;
        boolean reliable = false;
        long[] times = readCpuTimes();
        if (times != null) {
            if (prevCpuTotal >= 0L && times[0] > prevCpuTotal) {
                long dTotal = times[0] - prevCpuTotal;
                long dIdle = Math.max(0L, times[1] - prevCpuIdle);
                if (dTotal > 0L) {
                    usage = (1f - (float) dIdle / (float) dTotal) * 100f;
                    reliable = true;
                }
            }
            prevCpuTotal = times[0];
            prevCpuIdle = times[1];
        }

        List<MonitorSnapshot.CoreStat> cores = new ArrayList<>(coreCount);
        float[] curFreqs = new float[coreCount];
        float sumCur = 0f;
        int curCount = 0;
        float maxCur = 0f;
        float globalMax = 0f;
        float globalMin = Float.MAX_VALUE;

        for (int i = 0; i < coreCount; i++) {
            File dir = new File(CPU_ROOT + "cpu" + i + "/cpufreq");
            float cur = readGhz(new File(dir, "scaling_cur_freq"));
            if (cur <= 0f) cur = readGhz(new File(dir, "cpuinfo_cur_freq"));
            curFreqs[i] = cur;
            if (coreMaxGhz[i] <= 0f) {
                coreMaxGhz[i] = readGhz(new File(dir, "cpuinfo_max_freq"));
                if (coreMaxGhz[i] <= 0f) coreMaxGhz[i] = readGhz(new File(dir, "scaling_max_freq"));
            }
            if (coreMinGhz[i] <= 0f) {
                coreMinGhz[i] = readGhz(new File(dir, "cpuinfo_min_freq"));
                if (coreMinGhz[i] <= 0f) coreMinGhz[i] = readGhz(new File(dir, "scaling_min_freq"));
            }
            if (coreMaxGhz[i] > 0f) globalMax = Math.max(globalMax, coreMaxGhz[i]);
            if (coreMinGhz[i] > 0f) globalMin = Math.min(globalMin, coreMinGhz[i]);
            if (cur > 0f) {
                sumCur += cur;
                curCount++;
                maxCur = Math.max(maxCur, cur);
            }
        }

        if (globalMin == Float.MAX_VALUE) globalMin = 0f;
        if (globalMax <= 0f && maxCur > 0f) {
            // No max-frequency nodes exposed: fall back to the highest frequency observed.
            globalMax = maxCur;
            for (int i = 0; i < coreCount; i++) {
                if (coreMaxGhz[i] <= 0f) coreMaxGhz[i] = globalMax;
            }
        }

        for (int i = 0; i < coreCount; i++) {
            float cur = curFreqs[i];
            float max = coreMaxGhz[i] > 0f ? coreMaxGhz[i] : globalMax;
            if (max > 0f && cur > max) cur = max;
            float min = coreMinGhz[i] > 0f ? coreMinGhz[i] : globalMin;
            cores.add(new MonitorSnapshot.CoreStat(i, cur, max, min));
        }

        s.cores = cores;
        s.avgFreqGhz = curCount > 0 ? sumCur / curCount : 0f;
        s.maxCurrentFreqGhz = maxCur;
        s.maxFreqGhz = globalMax;
        s.minFreqGhz = globalMin;

        if (usage < 0f) {
            usage = estimateUsageFromFreq(cores);
            reliable = false;
        }
        s.cpuUsage = Formats.clamp(usage, 0f, 100f);
        s.cpuUsageReliable = reliable;
    }

    private float estimateUsageFromFreq(List<MonitorSnapshot.CoreStat> cores) {
        float sum = 0f;
        int n = 0;
        for (MonitorSnapshot.CoreStat c : cores) {
            if (c.curGhz <= 0f || c.maxGhz <= c.minGhz) continue;
            sum += Formats.clamp((c.curGhz - c.minGhz) / (c.maxGhz - c.minGhz), 0f, 1f);
            n++;
        }
        return n > 0 ? (sum / n) * 100f : 0f;
    }

    private static long[] readCpuTimes() {
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/stat"))) {
            String line = reader.readLine();
            if (line == null || !line.startsWith("cpu ")) return null;
            String[] parts = line.trim().split("\\s+");
            if (parts.length < 5) return null;
            long total = 0L;
            int last = Math.min(parts.length - 1, 8);
            for (int i = 1; i <= last; i++) {
                total += parseLong(parts[i], 0L);
            }
            if (total <= 0L) return null;
            long idle = parseLong(parts[4], 0L);
            if (parts.length > 5) idle += parseLong(parts[5], 0L);
            return new long[]{total, idle};
        } catch (Exception e) {
            return null;
        }
    }

    private static float readGhz(File file) {
        long khz = readLong(file, 0L);
        if (khz < 50_000L || khz > 12_000_000L) return 0f;
        return khz / 1_000_000f;
    }

    private static String readCpuHardware() {
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/cpuinfo"))) {
            String line;
            int guard = 0;
            while ((line = reader.readLine()) != null && guard++ < 240) {
                int colon = line.indexOf(':');
                if (colon <= 0) continue;
                String key = line.substring(0, colon).trim().toLowerCase(Locale.US);
                if (key.equals("hardware") || key.equals("model name")) {
                    String value = line.substring(colon + 1).trim();
                    if (value.length() > 72) value = value.substring(0, 72);
                    return clean(value);
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    // ---------------------------------------------------------------------------------------------
    // Memory
    // ---------------------------------------------------------------------------------------------

    private void readMemory(MonitorSnapshot s) {
        // Prefer /proc/meminfo: MemAvailable already accounts for reclaimable page cache,
        // whereas ActivityManager.availMem can stay pinned to a low value on some ROMs and
        // make "used" look frozen near a constant percentage.
        long[] mem = readProcMemInfo();
        if (mem != null && mem[0] > 0L) {
            s.memTotal = mem[0];
            s.memAvail = Math.max(0L, Math.min(mem[0], mem[1]));
            s.memUsed = Math.max(0L, s.memTotal - s.memAvail);
            s.memUsage = Formats.clamp((float) s.memUsed * 100f / (float) s.memTotal, 0f, 100f);
            s.memCached = Math.max(0L, mem[3]);
            s.swapTotal = Math.max(0L, mem[4]);
            s.swapUsed = Math.max(0L, mem[5]);
            s.memSource = "proc";
        } else if (activityManager != null) {
            try {
                ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
                activityManager.getMemoryInfo(info);
                s.memTotal = info.totalMem;
                s.memAvail = Math.max(0L, Math.min(info.totalMem, info.availMem));
                s.memUsed = Math.max(0L, info.totalMem - s.memAvail);
                s.memUsage = info.totalMem > 0L
                        ? Formats.clamp((float) s.memUsed * 100f / (float) info.totalMem, 0f, 100f)
                        : 0f;
                s.memSource = "api";
            } catch (Exception ignored) {
            }
        }
        if (s.swapTotal <= 0L) {
            long[] swap = readSwap();
            if (swap != null) {
                s.swapTotal = swap[0];
                s.swapUsed = Math.max(0L, swap[0] - swap[1]);
            }
        }
    }

    private static long[] readProcMemInfo() {
        StringBuilder sb = new StringBuilder(1024);
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/meminfo"))) {
            String line;
            int guard = 0;
            while ((line = reader.readLine()) != null && guard++ < 80) {
                sb.append(line).append('\n');
                if (sb.length() > 8192) break;
            }
        } catch (Exception e) {
            return null;
        }
        return parseMemInfo(sb.toString());
    }

    /**
     * Parses /proc/meminfo into {total, available, free, cache, swapTotal, swapUsed} in bytes.
     * Returns null when MemTotal is missing. Package-visible for unit tests.
     */
    static long[] parseMemInfo(String text) {
        if (text == null) return null;
        long totalKb = -1L;
        long availKb = -1L;
        long freeKb = 0L;
        long buffersKb = 0L;
        long cachedKb = 0L;
        long sReclaimKb = 0L;
        long shmemKb = 0L;
        long swapTotalKb = 0L;
        long swapFreeKb = 0L;

        for (String line : text.split("\n")) {
            int colon = line.indexOf(':');
            if (colon <= 0) continue;
            String key = line.substring(0, colon).trim();
            long value = parseLeadingLong(line.substring(colon + 1));
            if (value < 0L) continue;
            switch (key) {
                case "MemTotal":
                    totalKb = value;
                    break;
                case "MemAvailable":
                    availKb = value;
                    break;
                case "MemFree":
                    freeKb = value;
                    break;
                case "Buffers":
                    buffersKb = value;
                    break;
                case "Cached":
                    cachedKb = value;
                    break;
                case "SReclaimable":
                    sReclaimKb = value;
                    break;
                case "Shmem":
                    shmemKb = value;
                    break;
                case "SwapTotal":
                    swapTotalKb = value;
                    break;
                case "SwapFree":
                    swapFreeKb = value;
                    break;
                default:
                    break;
            }
        }
        if (totalKb <= 0L) return null;

        long cacheKb = cachedKb + sReclaimKb - shmemKb;
        if (cacheKb < 0L) cacheKb = 0L;
        if (cacheKb > totalKb) cacheKb = totalKb;

        if (availKb < 0L) {
            // Older kernels without MemAvailable: approximate it from free + reclaimable cache.
            availKb = freeKb + buffersKb + cachedKb + sReclaimKb - shmemKb;
        }
        if (availKb < 0L) availKb = 0L;
        if (availKb > totalKb) availKb = totalKb;

        long swapUsedKb = Math.max(0L, swapTotalKb - Math.max(0L, swapFreeKb));
        return new long[]{
                totalKb * 1024L,
                availKb * 1024L,
                freeKb * 1024L,
                cacheKb * 1024L,
                swapTotalKb * 1024L,
                swapUsedKb * 1024L
        };
    }

    // ---------------------------------------------------------------------------------------------
    // GPU
    // ---------------------------------------------------------------------------------------------

    private void readGpu(MonitorSnapshot s) {
        try {
            gpuReader.read(s);
        } catch (Throwable ignored) {
            // GPU telemetry is optional; never let it break the main sampling loop.
        }
    }

    private static long[] readSwap() {
        long totalKb = -1L;
        long freeKb = -1L;
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/meminfo"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("SwapTotal:")) {
                    totalKb = parseFirstLong(line);
                } else if (line.startsWith("SwapFree:")) {
                    freeKb = parseFirstLong(line);
                }
                if (totalKb >= 0L && freeKb >= 0L) break;
            }
        } catch (Exception e) {
            return null;
        }
        if (totalKb <= 0L || freeKb < 0L) return null;
        return new long[]{totalKb * 1024L, freeKb * 1024L};
    }

    // ---------------------------------------------------------------------------------------------
    // Battery
    // ---------------------------------------------------------------------------------------------

    private void readBattery(MonitorSnapshot s) {
        Intent battery = null;
        try {
            battery = appContext.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        } catch (Exception ignored) {
        }

        int level = -1;
        int scale = 100;
        int status = -1;
        int plugged = 0;
        int voltageMv = -1;
        int tempTenths = Integer.MIN_VALUE;
        int health = BatteryManager.BATTERY_HEALTH_UNKNOWN;

        if (battery != null) {
            level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
            voltageMv = battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
            tempTenths = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
            health = battery.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN);
        }

        if (level < 0 && batteryManager != null) {
            try {
                level = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            } catch (Exception ignored) {
            }
        }
        if (level >= 0 && scale > 0 && scale != 100) {
            level = Math.round(level * 100f / scale);
        }
        s.batteryLevel = Math.max(-1, Math.min(100, level));
        s.batteryStatus = status;
        s.charging = status == BatteryManager.BATTERY_STATUS_CHARGING;
        s.plugged = plugged != 0;

        if (voltageMv > 0) s.batteryVoltageV = voltageMv / 1000f;
        if (tempTenths != Integer.MIN_VALUE) {
            float t = tempTenths / 10f;
            if (t > -30f && t < 120f) s.batteryTempC = t;
        }
        s.batteryHealth = healthLabel(health);

        int currentUa = 0;
        if (batteryManager != null) {
            try {
                currentUa = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                if (currentUa == Integer.MIN_VALUE || currentUa == 0) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        int avg = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE);
                        if (avg != Integer.MIN_VALUE && avg != 0) currentUa = avg;
                    }
                }
            } catch (Exception ignored) {
            }
        }
        s.batteryCurrentUa = currentUa;
    }

    private static String healthLabel(int health) {
        switch (health) {
            case BatteryManager.BATTERY_HEALTH_GOOD:
                return "良好";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT:
                return "过热";
            case BatteryManager.BATTERY_HEALTH_DEAD:
                return "损坏";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE:
                return "过压";
            case 6: // BatteryManager.BATTERY_HEALTH_FAILURE (hidden constant)
                return "故障";
            case BatteryManager.BATTERY_HEALTH_COLD:
                return "过冷";
            default:
                return "未知";
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Thermal
    // ---------------------------------------------------------------------------------------------

    private void readThermal(MonitorSnapshot s) {
        long now = SystemClock.elapsedRealtime();
        if (thermalPaths.isEmpty() || now - lastThermalScan > 30_000L) {
            scanThermalZones(now);
        }
        float best = Float.NaN;
        for (String path : thermalPaths) {
            float t = readThermalCelsius(new File(path));
            if (!Float.isNaN(t) && (Float.isNaN(best) || t > best)) best = t;
        }
        if (!Float.isNaN(best)) {
            s.cpuTempC = best;
            s.cpuTempAvailable = true;
            s.cpuTempSource = thermalSource;
        } else if (!thermalPaths.isEmpty() && now - lastThermalScan > 3_000L) {
            // Cached nodes may have disappeared after a thermal policy change; rescan next round.
            lastThermalScan = 0L;
        }
    }

    private void scanThermalZones(long now) {
        List<String> bestPaths = new ArrayList<>();
        int bestScore = 0;
        Set<String> seen = new HashSet<>();
        String[] roots = {"/sys/class/thermal", "/sys/devices/virtual/thermal"};
        for (String root : roots) {
            File dir = new File(root);
            File[] files = dir.listFiles();
            if (files == null) continue;
            for (File f : files) {
                if (!f.getName().startsWith("thermal_zone")) continue;
                String canonical;
                try {
                    canonical = f.getCanonicalPath();
                } catch (Exception e) {
                    canonical = f.getAbsolutePath();
                }
                if (!seen.add(canonical)) continue;
                String type = readFirstLine(new File(f, "type"));
                if (type == null || type.isEmpty()) continue;
                int score = thermalScore(type.toLowerCase(Locale.US));
                if (score <= 0) continue;
                String tempPath = new File(f, "temp").getAbsolutePath();
                if (Float.isNaN(readThermalCelsius(new File(tempPath)))) continue;
                if (score > bestScore) {
                    bestScore = score;
                    bestPaths.clear();
                    bestPaths.add(tempPath);
                } else if (score == bestScore) {
                    bestPaths.add(tempPath);
                }
            }
            if (!bestPaths.isEmpty()) break;
        }
        thermalPaths.clear();
        thermalPaths.addAll(bestPaths);
        if (bestPaths.isEmpty()) {
            thermalSource = "";
        } else {
            thermalSource = bestScore >= 2 ? "CPU 传感器" : "机身传感器";
        }
        lastThermalScan = now;
    }

    private static int thermalScore(String type) {
        String[] excluded = {"battery", "charger", "usb", "skin", "quiet", "modem", "gpu",
                "display", "backlight", "camera", "wlan", "wifi", "pmic", "pm8", "pm6", "pm5",
                "ddr", "npu", "isp", "mali", "adreno", "shell", "xo", "video"};
        for (String bad : excluded) {
            if (type.contains(bad)) return 0;
        }
        if (type.contains("cpu") || type.contains("pkg_temp")) return 4;
        if (type.contains("soc") || type.contains("cluster")) return 3;
        if (type.contains("tsens") || type.contains("core") || type.contains("big")
                || type.contains("little") || type.contains("prime") || type.contains("mid")
                || type.contains("silver") || type.contains("gold") || type.contains("acpitz")) return 2;
        if (type.contains("board") || type.contains("therm") || type.contains("goldfish")) return 1;
        return 0;
    }

    private static float readThermalCelsius(File file) {
        String raw = readFirstLine(file);
        if (raw == null || raw.isEmpty()) return Float.NaN;
        try {
            float v = Float.parseFloat(raw.trim());
            if (v > 1000f) v /= 1000f;
            else if (v > 200f) v /= 10f;
            if (v < 5f || v > 115f) return Float.NaN;
            return v;
        } catch (Exception e) {
            return Float.NaN;
        }
    }

    private void readThermalStatus(MonitorSnapshot s) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            try {
                s.thermalStatus = powerManager.getCurrentThermalStatus();
            } catch (Exception ignored) {
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Device helpers
    // ---------------------------------------------------------------------------------------------

    private static String buildDeviceModel() {
        String maker = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
        String model = Build.MODEL == null ? "" : Build.MODEL.trim();
        if (!maker.isEmpty()) {
            maker = Character.toUpperCase(maker.charAt(0)) + maker.substring(1);
        }
        if (maker.isEmpty()) return model.isEmpty() ? "Android 设备" : model;
        if (model.toLowerCase(Locale.US).startsWith(maker.toLowerCase(Locale.US))) return model;
        return (maker + " " + model).trim();
    }

    private String readResolution() {
        int w = 0;
        int h = 0;
        try {
            WindowManager wm = (WindowManager) appContext.getSystemService(Context.WINDOW_SERVICE);
            if (wm != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Rect bounds = wm.getMaximumWindowMetrics().getBounds();
                    w = bounds.width();
                    h = bounds.height();
                } else {
                    DisplayMetrics dm = new DisplayMetrics();
                    wm.getDefaultDisplay().getRealMetrics(dm);
                    w = dm.widthPixels;
                    h = dm.heightPixels;
                }
            }
        } catch (Exception ignored) {
        }
        if (w <= 0 || h <= 0) {
            DisplayMetrics dm = appContext.getResources().getDisplayMetrics();
            w = dm.widthPixels;
            h = dm.heightPixels;
        }
        return w + " × " + h;
    }

    private static String clean(String value) {
        if (value == null) return "";
        String v = value.trim();
        if (v.isEmpty() || "unknown".equalsIgnoreCase(v)) return "";
        return v;
    }

    private static String readFirstLine(File file) {
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line = reader.readLine();
            return line == null ? null : line.trim();
        } catch (Exception e) {
            return null;
        }
    }

    private static long readLong(File file, long fallback) {
        String line = readFirstLine(file);
        if (line == null || line.isEmpty()) return fallback;
        return parseLong(line.trim(), fallback);
    }

    private static long parseFirstLong(String line) {
        String[] parts = line.trim().split("\\s+");
        if (parts.length < 2) return -1L;
        return parseLong(parts[1], -1L);
    }

    private static long parseLeadingLong(String value) {
        if (value == null) return -1L;
        String[] parts = value.trim().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) return -1L;
        return parseLong(parts[0], -1L);
    }

    private static long parseLong(String value, long fallback) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return fallback;
        }
    }
}
