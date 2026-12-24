package com.pulse.monitor.monitor;

import android.hardware.Sensor;
import android.os.Build;
import android.view.Display;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/** Static device / CPU / display metadata used by the expandable detail dialogs. */
public final class DeviceInfo {

    private DeviceInfo() {
    }

    public static String kernelVersion() {
        String version = System.getProperty("os.version");
        return version == null || version.isEmpty() ? "--" : version;
    }

    public static String buildDate() {
        return Formats.millisToClock(Build.TIME);
    }

    public static String cpuField(String key) {
        String text = readText("/proc/cpuinfo");
        if (text == null) return "";
        return parseCpuInfoField(text, key);
    }

    /** Extracts a colon-separated field from /proc/cpuinfo, case-insensitively. */
    static String parseCpuInfoField(String text, String key) {
        if (text == null || key == null) return "";
        String wanted = key.trim().toLowerCase(Locale.US);
        for (String line : text.split("\n")) {
            int colon = line.indexOf(':');
            if (colon <= 0) continue;
            String k = line.substring(0, colon).trim().toLowerCase(Locale.US);
            if (k.equals(wanted)) return line.substring(colon + 1).trim();
        }
        return "";
    }

    public static List<String> governors(int cores) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < cores; i++) {
            String raw = readFirstLine(new File(
                    "/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_governor"));
            out.add(raw == null || raw.isEmpty() ? "--" : raw);
        }
        return out;
    }

    public static String refreshModes(Display display) {
        if (display == null) return "--";
        try {
            Display.Mode[] modes = display.getSupportedModes();
            if (modes == null || modes.length == 0) return "--";
            TreeSet<Integer> rates = new TreeSet<>();
            for (Display.Mode mode : modes) {
                float hz = mode.getRefreshRate();
                if (hz > 0f) rates.add(Math.round(hz));
            }
            if (rates.isEmpty()) return "--";
            StringBuilder sb = new StringBuilder();
            for (Integer hz : rates) {
                if (sb.length() > 0) sb.append(" / ");
                sb.append(hz);
            }
            return sb.append(" Hz").toString();
        } catch (Exception e) {
            return "--";
        }
    }

    public static String sensorTypeLabel(int type) {
        switch (type) {
            case Sensor.TYPE_ACCELEROMETER:
                return "加速度计";
            case Sensor.TYPE_MAGNETIC_FIELD:
                return "磁力计";
            case Sensor.TYPE_GYROSCOPE:
                return "陀螺仪";
            case Sensor.TYPE_LIGHT:
                return "光线传感器";
            case Sensor.TYPE_PRESSURE:
                return "气压计";
            case Sensor.TYPE_PROXIMITY:
                return "距离传感器";
            case Sensor.TYPE_GRAVITY:
                return "重力传感器";
            case Sensor.TYPE_LINEAR_ACCELERATION:
                return "线性加速度";
            case Sensor.TYPE_ROTATION_VECTOR:
                return "旋转矢量";
            case Sensor.TYPE_RELATIVE_HUMIDITY:
                return "湿度传感器";
            case Sensor.TYPE_AMBIENT_TEMPERATURE:
                return "环境温度";
            case Sensor.TYPE_STEP_COUNTER:
                return "计步器";
            case Sensor.TYPE_STEP_DETECTOR:
                return "计步检测";
            case Sensor.TYPE_HEART_RATE:
                return "心率";
            case Sensor.TYPE_ORIENTATION:
                return "方向";
            case Sensor.TYPE_GAME_ROTATION_VECTOR:
                return "游戏旋转矢量";
            case Sensor.TYPE_SIGNIFICANT_MOTION:
                return "显著运动";
            case Sensor.TYPE_POSE_6DOF:
                return "6DoF 姿态";
            case Sensor.TYPE_STATIONARY_DETECT:
                return "静止检测";
            case Sensor.TYPE_MOTION_DETECT:
                return "运动检测";
            case Sensor.TYPE_HEART_BEAT:
                return "心跳";
            case Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT:
                return "离体检测";
            case Sensor.TYPE_ACCELEROMETER_UNCALIBRATED:
                return "未校准加速度计";
            case Sensor.TYPE_GYROSCOPE_UNCALIBRATED:
                return "未校准陀螺仪";
            case Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED:
                return "未校准磁力计";
            default:
                return "传感器 #" + type;
        }
    }

    private static String readText(String path) {
        StringBuilder sb = new StringBuilder(1024);
        try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
            String line;
            int guard = 0;
            while ((line = reader.readLine()) != null && guard++ < 300) {
                sb.append(line).append('\n');
                if (sb.length() > 16384) break;
            }
        } catch (Exception e) {
            return null;
        }
        return sb.toString();
    }

    private static String readFirstLine(File file) {
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line = reader.readLine();
            return line == null ? null : line.trim();
        } catch (Exception e) {
            return null;
        }
    }
}
