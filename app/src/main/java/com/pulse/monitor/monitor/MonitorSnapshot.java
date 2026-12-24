package com.pulse.monitor.monitor;

import java.util.ArrayList;
import java.util.List;

/** Immutable-by-convention reading of the whole device, produced once per second. */
public final class MonitorSnapshot {

    public static final class CoreStat {
        public final int index;
        public final float curGhz;
        public final float maxGhz;
        public final float minGhz;

        public CoreStat(int index, float curGhz, float maxGhz, float minGhz) {
            this.index = index;
            this.curGhz = curGhz;
            this.maxGhz = maxGhz;
            this.minGhz = minGhz;
        }

        public float loadFraction() {
            if (maxGhz <= 0f) return 0f;
            return Formats.clamp(curGhz / maxGhz, 0f, 1f);
        }
    }

    public long timestamp;

    // CPU
    public float cpuUsage;
    public boolean cpuUsageReliable;
    public List<CoreStat> cores = new ArrayList<>();
    public float avgFreqGhz;
    public float maxCurrentFreqGhz;
    public float maxFreqGhz;
    public float minFreqGhz;
    public int coreCount;
    public String socTitle = "未知处理器";
    public String socSubtitle = "";
    public String abi = "";

    // Memory
    public long memTotal;
    public long memAvail;
    public long memUsed;
    public long memCached;
    public float memUsage;
    public long swapTotal;
    public long swapUsed;
    public String memSource = "";

    // GPU
    public String gpuName = "";
    public String gpuVendor = "";
    public String gpuSubtitle = "";
    public float gpuFreqMhz;
    public float gpuMaxFreqMhz;
    public float gpuLoadPercent = Float.NaN;
    public String gpuSource = "";

    // Temperature
    public float cpuTempC = Float.NaN;
    public boolean cpuTempAvailable;
    public String cpuTempSource = "";
    public float batteryTempC = Float.NaN;
    public int thermalStatus = -1;

    // Battery
    public int batteryLevel = -1;
    public int batteryStatus = -1;
    public boolean charging;
    public boolean plugged;
    public float batteryVoltageV = Float.NaN;
    public int batteryCurrentUa;
    public String batteryHealth = "未知";

    // Device
    public String deviceModel = "";
    public String androidVersion = "";
    public String resolution = "";
    public long storageTotal;
    public long storageAvail;
    public long uptimeMs;

    public float displayTempC() {
        if (cpuTempAvailable && !Float.isNaN(cpuTempC)) return cpuTempC;
        return batteryTempC;
    }

    public String displayTempSource() {
        if (cpuTempAvailable && !Float.isNaN(cpuTempC)) {
            return cpuTempSource.isEmpty() ? "CPU 传感器" : cpuTempSource;
        }
        if (!Float.isNaN(batteryTempC)) return "电池传感器";
        return "传感器不可用";
    }

    public boolean hasGpuFreq() {
        return gpuFreqMhz > 0f;
    }

    public boolean hasGpuLoad() {
        return !Float.isNaN(gpuLoadPercent);
    }

    public boolean hasGpuTelemetry() {
        return hasGpuFreq() || hasGpuLoad();
    }
}
