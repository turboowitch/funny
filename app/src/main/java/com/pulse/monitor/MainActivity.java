package com.pulse.monitor;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Choreographer;
import android.view.Display;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.pulse.monitor.monitor.AppUsageReader;
import com.pulse.monitor.monitor.DeviceInfo;
import com.pulse.monitor.monitor.Formats;
import com.pulse.monitor.monitor.MonitorEngine;
import com.pulse.monitor.monitor.MonitorSnapshot;
import com.pulse.monitor.monitor.ThermalAlert;
import com.pulse.monitor.overlay.FloatingWindowService;
import com.pulse.monitor.ui.DetailDialog;
import com.pulse.monitor.ui.MeterBarView;
import com.pulse.monitor.ui.RingGaugeView;
import com.pulse.monitor.ui.SparklineView;
import com.pulse.monitor.ui.TempScaleBarView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity implements MonitorEngine.Listener {

    private static final int REQ_OVERLAY = 4101;
    private static final int REQ_NOTIFICATIONS = 4102;
    private static final String STATE_PENDING_OVERLAY = "pending_overlay";

    private static final int COLOR_ACCENT = 0xFF35E3B0;
    private static final int COLOR_ORANGE = 0xFFFFB454;
    private static final int COLOR_RED = 0xFFFF6B6B;
    private static final int COLOR_SECONDARY = 0xFF8C9BAE;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<CoreHolder> coreHolders = new ArrayList<>();

    private MaterialButton btnOverlay;
    private RingGaugeView ringCpu;
    private TextView tvLiveLabel;
    private TextView tvAvgFreq;
    private TextView tvFreqHint;
    private TextView tvPeakFreq;
    private SparklineView sparkCpu;
    private TextView tvSparkPeak;

    private TextView tvMemUsed;
    private TextView tvMemTotal;
    private MeterBarView barMem;
    private TextView tvMemPercent;
    private TextView tvMemAvail;
    private TextView tvMemCache;

    private TextView tvTemp;
    private TempScaleBarView barTemp;
    private TextView tvThermalPill;
    private TextView tvTempSource;

    private TextView tvCpuArch;
    private TextView tvSocName;
    private TextView tvSocSub;
    private LinearLayout coreGrid;

    private TextView tvGpuName;
    private TextView tvGpuSub;
    private TextView tvGpuStatus;
    private TextView tvGpuFreq;
    private TextView tvGpuFreqMax;
    private TextView tvGpuLoadLabel;
    private TextView tvGpuLoad;
    private TextView tvGpuNote;
    private MeterBarView barGpu;

    private RingGaugeView ringBattery;
    private TextView tvBatteryStatus;
    private TextView tvBatteryDetail;
    private TextView tvBatteryExtra;

    private TextView tvDeviceModel;
    private TextView tvAndroidVersion;
    private TextView tvResolution;
    private TextView tvRefreshRate;
    private TextView tvStorage;
    private TextView tvUptime;

    // Temperature sensor list
    private LinearLayout tempSensorList;
    private TextView tvTempAlertNote;

    // Network
    private TextView tvNetHint;
    private TextView tvNetDown;
    private TextView tvNetUp;
    private TextView tvNetTotal;
    private SparklineView sparkNet;

    // Storage
    private TextView tvStorageRead;
    private TextView tvStorageWrite;
    private TextView tvStorageFree;
    private TextView tvStoragePercent;
    private MeterBarView barStorage;
    private SparklineView sparkStorage;

    // Battery power
    private TextView tvBatteryPower;
    private SparklineView sparkPower;
    private TextView tvPowerCurveLabel;

    // App usage
    private LinearLayout appUsageList;
    private LinearLayout appUsageEmptyRow;
    private TextView tvAppUsageEmpty;
    private MaterialButton btnUsageAccess;

    // Screen & sensors
    private TextView tvUiFps;
    private TextView tvRefreshModes;
    private TextView tvSensorCount;
    private TextView tvSensorAccel;
    private TextView tvSensorGyro;
    private TextView tvSensorMag;
    private TextView tvSensorLight;
    private TextView tvSensorProx;

    // Detail buttons
    private TextView btnCpuDetail;
    private TextView btnMemDetail;
    private TextView btnTempDetail;
    private TextView btnSocDetail;
    private TextView btnGpuDetail;
    private TextView btnNetDetail;
    private TextView btnStorageDetail;
    private TextView btnBatteryDetail;
    private TextView btnDeviceDetail;
    private TextView btnSensorDetail;

    private SensorManager sensorManager;
    private final List<Sensor> activeSensors = new ArrayList<>();

    private boolean fpsRunning;
    private boolean fpsWindowActive;
    private long fpsWindowStartNanos;
    private long fpsWindowStartRealNanos;
    private int fpsFrames;
    private final Runnable fpsRestart = new Runnable() {
        @Override
        public void run() {
            startFpsWindow();
        }
    };

    private MonitorSnapshot lastSnapshot;
    private boolean pendingStartOverlay;
    private boolean receiverRegistered;

    private final BroadcastReceiver overlayReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateOverlayButton();
        }
    };

    private final SensorEventListener sensorListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (event == null || event.values == null || event.sensor == null) return;
            float[] v = event.values;
            switch (event.sensor.getType()) {
                case Sensor.TYPE_ACCELEROMETER:
                    if (v.length >= 3 && tvSensorAccel != null) {
                        tvSensorAccel.setText(String.format(Locale.US,
                                "%.2f / %.2f / %.2f m/s²", v[0], v[1], v[2]));
                    }
                    break;
                case Sensor.TYPE_GYROSCOPE:
                    if (v.length >= 3 && tvSensorGyro != null) {
                        tvSensorGyro.setText(String.format(Locale.US,
                                "%.2f / %.2f / %.2f rad/s", v[0], v[1], v[2]));
                    }
                    break;
                case Sensor.TYPE_MAGNETIC_FIELD:
                    if (v.length >= 3 && tvSensorMag != null) {
                        tvSensorMag.setText(String.format(Locale.US,
                                "%.1f / %.1f / %.1f µT", v[0], v[1], v[2]));
                    }
                    break;
                case Sensor.TYPE_LIGHT:
                    if (v.length >= 1 && tvSensorLight != null) {
                        tvSensorLight.setText(String.format(Locale.US, "%.0f lx", v[0]));
                    }
                    break;
                case Sensor.TYPE_PROXIMITY:
                    if (v.length >= 1 && tvSensorProx != null) {
                        float max = event.sensor.getMaximumRange();
                        boolean near = max > 0f && v[0] < max * 0.5f;
                        tvSensorProx.setText(near ? "靠近" : String.format(Locale.US, "远离（%.1f cm）", v[0]));
                    }
                    break;
                default:
                    break;
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!fpsRunning || !fpsWindowActive) return;
            if (fpsFrames == 0) {
                fpsWindowStartNanos = frameTimeNanos;
                fpsWindowStartRealNanos = System.nanoTime();
            }
            fpsFrames++;
            long elapsed = frameTimeNanos - fpsWindowStartNanos;
            long realElapsed = System.nanoTime() - fpsWindowStartRealNanos;
            // A frame cap keeps test/headless environments from spinning on a frozen clock.
            if (elapsed >= 1_000_000_000L || realElapsed >= 1_000_000_000L || fpsFrames >= 180) {
                float fps = 0f;
                if (elapsed > 0L) {
                    fps = fpsFrames * 1_000_000_000f / elapsed;
                } else if (realElapsed > 0L) {
                    fps = fpsFrames * 1_000_000_000f / realElapsed;
                }
                if (fps > 0f && fps <= 240f && tvUiFps != null) {
                    tvUiFps.setText(Math.round(fps) + " fps");
                }
                fpsWindowActive = false;
                fpsFrames = 0;
                mainHandler.postDelayed(fpsRestart, 1000L);
                return;
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    private static final class CoreHolder {
        final TextView freq;
        final TextView unit;
        final MeterBarView bar;

        CoreHolder(TextView freq, TextView unit, MeterBarView bar) {
            this.freq = freq;
            this.unit = unit;
            this.bar = bar;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureWindow();
        setContentView(R.layout.activity_main);
        bindViews();
        setupInsets();
        configureGauges();
        configureActions();

        if (savedInstanceState != null) {
            pendingStartOverlay = savedInstanceState.getBoolean(STATE_PENDING_OVERLAY, false);
        }
        updateOverlayButton();
    }

    private void configureWindow() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getWindow().setNavigationBarContrastEnforced(false);
            getWindow().setStatusBarContrastEnforced(false);
        }
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);
    }

    private void bindViews() {
        btnOverlay = findViewById(R.id.btnOverlay);
        ringCpu = findViewById(R.id.ringCpu);
        tvLiveLabel = findViewById(R.id.tvLiveLabel);
        tvAvgFreq = findViewById(R.id.tvAvgFreq);
        tvFreqHint = findViewById(R.id.tvFreqHint);
        tvPeakFreq = findViewById(R.id.tvPeakFreq);
        sparkCpu = findViewById(R.id.sparkCpu);
        tvSparkPeak = findViewById(R.id.tvSparkPeak);

        tvMemUsed = findViewById(R.id.tvMemUsed);
        tvMemTotal = findViewById(R.id.tvMemTotal);
        barMem = findViewById(R.id.barMem);
        tvMemPercent = findViewById(R.id.tvMemPercent);
        tvMemAvail = findViewById(R.id.tvMemAvail);
        tvMemCache = findViewById(R.id.tvMemCache);

        tvTemp = findViewById(R.id.tvTemp);
        barTemp = findViewById(R.id.barTemp);
        tvThermalPill = findViewById(R.id.tvThermalPill);
        tvTempSource = findViewById(R.id.tvTempSource);

        tvCpuArch = findViewById(R.id.tvCpuArch);
        tvSocName = findViewById(R.id.tvSocName);
        tvSocSub = findViewById(R.id.tvSocSub);
        coreGrid = findViewById(R.id.coreGrid);

        tvGpuName = findViewById(R.id.tvGpuName);
        tvGpuSub = findViewById(R.id.tvGpuSub);
        tvGpuStatus = findViewById(R.id.tvGpuStatus);
        tvGpuFreq = findViewById(R.id.tvGpuFreq);
        tvGpuFreqMax = findViewById(R.id.tvGpuFreqMax);
        tvGpuLoadLabel = findViewById(R.id.tvGpuLoadLabel);
        tvGpuLoad = findViewById(R.id.tvGpuLoad);
        tvGpuNote = findViewById(R.id.tvGpuNote);
        barGpu = findViewById(R.id.barGpu);

        ringBattery = findViewById(R.id.ringBattery);
        tvBatteryStatus = findViewById(R.id.tvBatteryStatus);
        tvBatteryDetail = findViewById(R.id.tvBatteryDetail);
        tvBatteryExtra = findViewById(R.id.tvBatteryExtra);

        tvDeviceModel = findViewById(R.id.tvDeviceModel);
        tvAndroidVersion = findViewById(R.id.tvAndroidVersion);
        tvResolution = findViewById(R.id.tvResolution);
        tvRefreshRate = findViewById(R.id.tvRefreshRate);
        tvStorage = findViewById(R.id.tvStorage);
        tvUptime = findViewById(R.id.tvUptime);

        tempSensorList = findViewById(R.id.tempSensorList);
        tvTempAlertNote = findViewById(R.id.tvTempAlertNote);

        tvNetHint = findViewById(R.id.tvNetHint);
        tvNetDown = findViewById(R.id.tvNetDown);
        tvNetUp = findViewById(R.id.tvNetUp);
        tvNetTotal = findViewById(R.id.tvNetTotal);
        sparkNet = findViewById(R.id.sparkNet);

        tvStorageRead = findViewById(R.id.tvStorageRead);
        tvStorageWrite = findViewById(R.id.tvStorageWrite);
        tvStorageFree = findViewById(R.id.tvStorageFree);
        tvStoragePercent = findViewById(R.id.tvStoragePercent);
        barStorage = findViewById(R.id.barStorage);
        sparkStorage = findViewById(R.id.sparkStorage);

        tvBatteryPower = findViewById(R.id.tvBatteryPower);
        sparkPower = findViewById(R.id.sparkPower);
        tvPowerCurveLabel = findViewById(R.id.tvPowerCurveLabel);

        appUsageList = findViewById(R.id.appUsageList);
        appUsageEmptyRow = findViewById(R.id.appUsageEmptyRow);
        tvAppUsageEmpty = findViewById(R.id.tvAppUsageEmpty);
        btnUsageAccess = findViewById(R.id.btnUsageAccess);

        tvUiFps = findViewById(R.id.tvUiFps);
        tvRefreshModes = findViewById(R.id.tvRefreshModes);
        tvSensorCount = findViewById(R.id.tvSensorCount);
        tvSensorAccel = findViewById(R.id.tvSensorAccel);
        tvSensorGyro = findViewById(R.id.tvSensorGyro);
        tvSensorMag = findViewById(R.id.tvSensorMag);
        tvSensorLight = findViewById(R.id.tvSensorLight);
        tvSensorProx = findViewById(R.id.tvSensorProx);

        btnCpuDetail = findViewById(R.id.btnCpuDetail);
        btnMemDetail = findViewById(R.id.btnMemDetail);
        btnTempDetail = findViewById(R.id.btnTempDetail);
        btnSocDetail = findViewById(R.id.btnSocDetail);
        btnGpuDetail = findViewById(R.id.btnGpuDetail);
        btnNetDetail = findViewById(R.id.btnNetDetail);
        btnStorageDetail = findViewById(R.id.btnStorageDetail);
        btnBatteryDetail = findViewById(R.id.btnBatteryDetail);
        btnDeviceDetail = findViewById(R.id.btnDeviceDetail);
        btnSensorDetail = findViewById(R.id.btnSensorDetail);
    }

    private void setupInsets() {
        final View root = findViewById(R.id.root);
        final ScrollView scroll = findViewById(R.id.scroll);
        final LinearLayout topBar = findViewById(R.id.topBar);
        final LinearLayout content = findViewById(R.id.content);
        final int baseTop = dp(10);
        final int baseBottomBar = dp(6);
        final int baseSide = dp(18);
        final int baseBottom = dp(28);

        scroll.setClipToPadding(true);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            scroll.setPadding(0, bars.top, 0, bars.bottom);
            topBar.setPadding(0, baseTop, 0, baseBottomBar);
            content.setPadding(baseSide + bars.left, 0, baseSide + bars.right, baseBottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    private void configureGauges() {
        ringCpu.setLabel("使用率");
        ringCpu.setProgress(0f);

        ringBattery.setLabel("电量");
        ringBattery.setShowTicks(false);
        ringBattery.setPalette(0xFFFFB454, 0xFFFFD36B);
        ringBattery.setProgress(0f);

        barMem.setColors(0xFF4B8DFF, 0xFF6FA8FF);
        barMem.setProgress(0f);

        barGpu.setColors(0xFFA78BFA, 0xFF3BC8FF);
        barGpu.setProgress(0f);

        barStorage.setColors(0xFFA78BFA, 0xFF7FB0FF);
        barStorage.setProgress(0f);
    }

    private void configureActions() {
        btnOverlay.setOnClickListener(v -> onOverlayButtonClick());
        btnCpuDetail.setOnClickListener(v -> showCpuDetail());
        btnMemDetail.setOnClickListener(v -> showMemoryDetail());
        btnTempDetail.setOnClickListener(v -> showTemperatureDetail());
        btnSocDetail.setOnClickListener(v -> showProcessorDetail());
        btnGpuDetail.setOnClickListener(v -> showGpuDetail());
        btnNetDetail.setOnClickListener(v -> showNetworkDetail());
        btnStorageDetail.setOnClickListener(v -> showStorageDetail());
        btnBatteryDetail.setOnClickListener(v -> showBatteryDetail());
        btnDeviceDetail.setOnClickListener(v -> showDeviceDetail());
        btnSensorDetail.setOnClickListener(v -> showSensorDetail());
        btnUsageAccess.setOnClickListener(v -> openUsageAccessSettings());
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(this, overlayReceiver,
                    new IntentFilter(FloatingWindowService.ACTION_STATE_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED);
            receiverRegistered = true;
        }
        MonitorEngine.get(this).addListener(this);
        updateOverlayButton();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateOverlayButton();
        updateRefreshRate();
        refreshAppUsage();
        registerSensors();
        startFpsMeter();
        if (pendingStartOverlay) {
            pendingStartOverlay = false;
            if (Settings.canDrawOverlays(this)) {
                startOverlayWithNotificationPermission();
            }
        }
    }

    @Override
    protected void onPause() {
        stopFpsMeter();
        unregisterSensors();
        super.onPause();
    }

    @Override
    protected void onStop() {
        MonitorEngine.get(this).removeListener(this);
        if (receiverRegistered) {
            unregisterReceiver(overlayReceiver);
            receiverRegistered = false;
        }
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_PENDING_OVERLAY, pendingStartOverlay);
    }

    @Override
    public void onSnapshot(MonitorSnapshot s, List<Float> history) {
        lastSnapshot = s;
        bindSnapshot(s, history);
    }

    // ---------------------------------------------------------------------------------------------
    // Dashboard binding
    // ---------------------------------------------------------------------------------------------

    private void bindSnapshot(MonitorSnapshot s, List<Float> history) {
        // CPU hero
        tvLiveLabel.setText(s.cpuUsageReliable ? "实时采样" : "频率估算");
        ringCpu.setProgress(s.cpuUsage);
        tvAvgFreq.setText(Formats.ghz(s.avgFreqGhz));
        tvFreqHint.setText("平均频率 · " + s.coreCount + " 核");
        tvPeakFreq.setText(s.maxFreqGhz > 0f
                ? "峰值 " + Formats.ghz(s.maxFreqGhz) + " GHz"
                : "峰值 -- GHz");
        sparkCpu.setData(history);
        float peak = 0f;
        if (history != null) {
            for (Float v : history) {
                if (v != null && v > peak) peak = v;
            }
        }
        tvSparkPeak.setText("峰值 " + Math.round(peak) + "%");

        // Memory
        tvMemUsed.setText(Formats.bytesValue(s.memUsed));
        tvMemTotal.setText("/ " + Formats.bytes(s.memTotal));
        barMem.setProgress(s.memUsage / 100f);
        tvMemPercent.setText(Formats.percent1(s.memUsage));
        tvMemAvail.setText("可用 " + Formats.bytes(s.memAvail));
        StringBuilder cache = new StringBuilder();
        if (s.memCached > 0L) {
            cache.append("缓存 ").append(Formats.bytesCompact(s.memCached));
        } else {
            cache.append("缓存 --");
        }
        if (s.swapUsed > 0L) {
            cache.append(" · ZRAM ").append(Formats.bytesCompact(s.swapUsed));
        }
        tvMemCache.setText(cache.toString());

        // Temperature
        bindTemperature(s);

        // Processor
        tvCpuArch.setText(s.coreCount + " 核 · " + s.abi);
        tvSocName.setText(s.socTitle);
        tvSocSub.setText(s.socSubtitle);
        bindCores(s);

        // GPU
        bindGpu(s);

        // Temperature sensor list
        bindTempSensors(s);

        // Network & storage
        bindNetwork(s);
        bindStorage(s);

        // Battery
        int level = Math.max(0, s.batteryLevel);
        ringBattery.setProgress(level);
        String batteryState;
        if (s.batteryStatus == android.os.BatteryManager.BATTERY_STATUS_FULL) {
            batteryState = "已充满";
        } else if (s.charging) {
            batteryState = "充电中";
        } else if (s.plugged) {
            batteryState = "已接电源 · 未充电";
        } else {
            batteryState = "电池供电";
        }
        tvBatteryStatus.setText(s.batteryLevel >= 0
                ? batteryState + " · " + s.batteryLevel + "%"
                : batteryState);
        String batteryTemp = Float.isNaN(s.batteryTempC) ? "--" : Formats.temp(s.batteryTempC) + "°C";
        String voltage = Float.isNaN(s.batteryVoltageV) || s.batteryVoltageV <= 0f
                ? "--" : String.format(Locale.US, "%.2f V", s.batteryVoltageV);
        tvBatteryDetail.setText("电池温度 " + batteryTemp + " · " + voltage);
        tvBatteryExtra.setText("电流 " + Formats.current(s.batteryCurrentUa) + " · 健康 " + s.batteryHealth);
        bindBatteryPower(s);

        // Device
        tvDeviceModel.setText(s.deviceModel);
        tvAndroidVersion.setText(s.androidVersion);
        tvResolution.setText(s.resolution);
        if (s.storageTotal > 0L) {
            tvStorage.setText("可用 " + Formats.storageShort(s.storageAvail)
                    + " / " + Formats.storageShort(s.storageTotal));
        } else {
            tvStorage.setText("--");
        }
        tvUptime.setText(Formats.duration(s.uptimeMs));
    }

    private void bindTemperature(MonitorSnapshot s) {
        float temp = s.displayTempC();
        if (Float.isNaN(temp) || temp <= 0f) {
            tvTemp.setText("--");
            tvTemp.setTextColor(COLOR_SECONDARY);
            barTemp.setTemperature(Float.NaN);
            tvThermalPill.setText("不可用");
            tvThermalPill.setTextColor(COLOR_SECONDARY);
            tvTempSource.setText("来源：设备未开放温度传感器");
            return;
        }

        tvTemp.setText(Formats.temp(temp));
        barTemp.setTemperature(temp);
        tvTempSource.setText("来源：" + s.displayTempSource());

        String label;
        int color;
        if (s.thermalStatus >= 3) {
            label = thermalStatusLabel(s.thermalStatus);
            color = COLOR_RED;
        } else if (temp >= 48f) {
            label = "过热";
            color = COLOR_RED;
        } else if (temp >= 40f || s.thermalStatus == 1 || s.thermalStatus == 2) {
            label = "偏热";
            color = COLOR_ORANGE;
        } else {
            label = "正常";
            color = COLOR_ACCENT;
        }
        tvTemp.setTextColor(color);
        tvThermalPill.setText(label);
        tvThermalPill.setTextColor(color);
    }

    private void bindGpu(MonitorSnapshot s) {
        boolean hasFreq = s.hasGpuFreq();
        boolean hasLoad = s.hasGpuLoad();

        tvGpuName.setText(s.gpuName == null || s.gpuName.isEmpty() ? "未知 GPU" : s.gpuName);
        tvGpuSub.setText(s.gpuSubtitle == null || s.gpuSubtitle.isEmpty()
                ? "GPU 信息不可用" : s.gpuSubtitle);
        tvGpuFreq.setText(hasFreq ? Formats.mhz(s.gpuFreqMhz) : "--");
        tvGpuFreqMax.setText(hasFreq && s.gpuMaxFreqMhz > 0f
                ? "/ " + Formats.mhz(s.gpuMaxFreqMhz) + " MHz" : "");

        if (hasLoad) {
            tvGpuLoadLabel.setText("GPU 占用");
            tvGpuLoad.setText(Formats.percent(s.gpuLoadPercent));
            tvGpuLoad.setTextColor(COLOR_ACCENT);
            barGpu.setProgress(s.gpuLoadPercent / 100f);
            tvGpuStatus.setText("实时读取");
            tvGpuStatus.setTextColor(COLOR_ACCENT);
        } else if (hasFreq && s.gpuMaxFreqMhz > 0f) {
            float fraction = Formats.clamp(s.gpuFreqMhz / s.gpuMaxFreqMhz, 0f, 1f);
            tvGpuLoadLabel.setText("频率占比");
            tvGpuLoad.setText(Formats.percent(fraction * 100f));
            tvGpuLoad.setTextColor(0xFF3BC8FF);
            barGpu.setProgress(fraction);
            tvGpuStatus.setText("部分读取");
            tvGpuStatus.setTextColor(0xFF3BC8FF);
        } else if (hasFreq) {
            tvGpuLoadLabel.setText("GPU 占用");
            tvGpuLoad.setText("--");
            tvGpuLoad.setTextColor(COLOR_SECONDARY);
            barGpu.setProgress(0f);
            tvGpuStatus.setText("仅频率");
            tvGpuStatus.setTextColor(COLOR_ACCENT);
        } else {
            tvGpuLoadLabel.setText("GPU 占用");
            tvGpuLoad.setText("--");
            tvGpuLoad.setTextColor(COLOR_SECONDARY);
            barGpu.setProgress(0f);
            tvGpuStatus.setText("系统未开放");
            tvGpuStatus.setTextColor(COLOR_SECONDARY);
        }

        if (hasFreq || hasLoad) {
            String source = s.gpuSource == null || s.gpuSource.isEmpty() ? "内核接口" : s.gpuSource;
            tvGpuNote.setText("数据来源：" + source + " · 每秒刷新");
        } else {
            String source = s.gpuSource == null || s.gpuSource.isEmpty()
                    ? "系统未开放读取" : s.gpuSource;
            tvGpuNote.setText("仅识别 GPU 型号；频率与占用受系统限制（" + source
                    + "，荣耀/华为等机型需 root 才能放开）");
        }
    }

    private void bindTempSensors(MonitorSnapshot s) {
        if (tempSensorList == null) return;
        tempSensorList.removeAllViews();
        List<MonitorSnapshot.TempSensor> sensors = s.tempSensors;
        if (sensors == null || sensors.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("系统未开放热区传感器（荣耀/华为等机型较常见），仅保留电池温度");
            empty.setTextColor(COLOR_SECONDARY);
            empty.setTextSize(11f);
            tempSensorList.addView(empty);
        } else {
            LayoutInflater inflater = LayoutInflater.from(this);
            for (MonitorSnapshot.TempSensor sensor : sensors) {
                View row = inflater.inflate(R.layout.item_temp_sensor, tempSensorList, false);
                TextView label = row.findViewById(R.id.tvTempSensorLabel);
                TextView value = row.findViewById(R.id.tvTempSensorValue);
                label.setText(sensor.label);
                value.setText(Formats.temp(sensor.tempC) + "°C");
                value.setTextColor(tempColor(sensor.tempC));
                tempSensorList.addView(row);
            }
        }
        tvTempAlertNote.setText("高温提醒：电池 ≥" + (int) ThermalAlert.BATTERY_LIMIT_C
                + "°C 或 CPU ≥" + (int) ThermalAlert.CPU_LIMIT_C
                + "°C 时发送通知（5 分钟内不重复）");
    }

    private static int tempColor(float temp) {
        if (temp >= 48f) return COLOR_RED;
        if (temp >= 40f) return COLOR_ORANGE;
        return COLOR_ACCENT;
    }

    private void bindNetwork(MonitorSnapshot s) {
        if (tvNetDown == null) return;
        if (s.netAvailable) {
            tvNetDown.setText(Formats.speed(s.netRxBps));
            tvNetUp.setText(Formats.speed(s.netTxBps));
            tvNetTotal.setText("累计 ↓ " + Formats.bytesCompact(s.netTotalRx)
                    + " · ↑ " + Formats.bytesCompact(s.netTotalTx));
            tvNetHint.setText("全设备（移动网络 + Wi-Fi）· 每秒刷新");
        } else {
            tvNetDown.setText("--");
            tvNetUp.setText("--");
            tvNetTotal.setText("TrafficStats 不可用");
            tvNetHint.setText("当前系统未提供网络统计");
        }
        float max = maxOf(s.netHistory);
        sparkNet.setMaxValue(Math.max(64f, max * 1.15f));
        sparkNet.setData(s.netHistory);
    }

    private void bindStorage(MonitorSnapshot s) {
        if (tvStorageRead == null) return;
        if (s.hasStorageIo()) {
            tvStorageRead.setText(Formats.speed(s.storageReadBps));
            tvStorageWrite.setText(Formats.speed(s.storageWriteBps));
        } else {
            tvStorageRead.setText("--");
            tvStorageWrite.setText("--");
        }
        if (s.storageTotal > 0L) {
            tvStorageFree.setText("可用 " + Formats.storageShort(s.storageAvail)
                    + " / " + Formats.storageShort(s.storageTotal));
            tvStoragePercent.setText(Formats.percent(s.storageUsedPercent) + " 已用");
            barStorage.setProgress(s.storageUsedPercent / 100f);
        } else {
            tvStorageFree.setText("存储信息不可用");
            tvStoragePercent.setText("--");
            barStorage.setProgress(0f);
        }
        sparkStorage.setMaxValue(100f);
        sparkStorage.setData(s.storageHistory);
    }

    private void bindBatteryPower(MonitorSnapshot s) {
        if (tvBatteryPower == null) return;
        if (s.hasBatteryPower()) {
            boolean charging = s.charging || s.plugged;
            tvBatteryPower.setText((charging ? "充电功率 " : "放电功率 ")
                    + Formats.powerW(s.batteryPowerW));
            sparkPower.setVisibility(View.VISIBLE);
            tvPowerCurveLabel.setVisibility(View.VISIBLE);
            tvPowerCurveLabel.setText((charging ? "充电功率曲线" : "放电功率曲线")
                    + " · 最近 60 秒");
            float max = maxOf(s.powerHistory);
            sparkPower.setMaxValue(Math.max(5f, max * 1.2f));
            sparkPower.setData(s.powerHistory);
        } else {
            tvBatteryPower.setText("功率 --（系统未提供电流数据）");
            sparkPower.setVisibility(View.GONE);
            tvPowerCurveLabel.setVisibility(View.GONE);
        }
    }

    private static float maxOf(List<Float> values) {
        float max = 0f;
        if (values != null) {
            for (Float v : values) {
                if (v != null && v > max) max = v;
            }
        }
        return max;
    }

    private static String thermalStatusLabel(int status) {
        switch (status) {
            case 1:
                return "轻微";
            case 2:
                return "偏热";
            case 3:
                return "过热";
            case 4:
                return "严重";
            case 5:
                return "紧急";
            case 6:
                return "关机";
            default:
                return "正常";
        }
    }

    private void bindCores(MonitorSnapshot s) {
        if (coreHolders.isEmpty() || coreHolders.size() != s.cores.size()) {
            buildCoreGrid(s);
        }
        float globalMax = s.maxFreqGhz;
        for (int i = 0; i < coreHolders.size() && i < s.cores.size(); i++) {
            CoreHolder holder = coreHolders.get(i);
            MonitorSnapshot.CoreStat core = s.cores.get(i);
            holder.freq.setText(Formats.ghz(core.curGhz));
            holder.unit.setVisibility(core.curGhz > 0f ? View.VISIBLE : View.GONE);
            holder.bar.setProgress(core.maxGhz > 0f
                    ? Formats.clamp(core.curGhz / core.maxGhz, 0f, 1f)
                    : 0f);
        }
    }

    private void buildCoreGrid(MonitorSnapshot s) {
        coreGrid.removeAllViews();
        coreHolders.clear();
        LayoutInflater inflater = LayoutInflater.from(this);
        int n = s.cores.size();
        float globalMax = s.maxFreqGhz;
        int gap = dp(8);

        if (n == 1) {
            View item = inflater.inflate(R.layout.item_core, coreGrid, false);
            bindCoreItem(item, s.cores.get(0), globalMax);
            coreGrid.addView(item);
            return;
        }

        for (int i = 0; i < n; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setBaselineAligned(false);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) rowLp.topMargin = gap;

            View left = inflater.inflate(R.layout.item_core, row, false);
            bindCoreItem(left, s.cores.get(i), globalMax);
            LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(left, leftLp);

            View spacer = new View(this);
            row.addView(spacer, new LinearLayout.LayoutParams(gap, 1));

            if (i + 1 < n) {
                View right = inflater.inflate(R.layout.item_core, row, false);
                bindCoreItem(right, s.cores.get(i + 1), globalMax);
                row.addView(right, new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            } else {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            }
            coreGrid.addView(row, rowLp);
        }
    }

    private void bindCoreItem(View item, MonitorSnapshot.CoreStat core, float globalMax) {
        TextView name = item.findViewById(R.id.tvCoreName);
        TextView freq = item.findViewById(R.id.tvCoreFreq);
        TextView unit = item.findViewById(R.id.tvCoreUnit);
        MeterBarView bar = item.findViewById(R.id.barCore);
        name.setText("CPU " + core.index);
        boolean highTier = globalMax > 0f && core.maxGhz >= globalMax * 0.85f;
        if (highTier) {
            bar.setColors(0xFF35E3B0, 0xFF3BC8FF);
        } else {
            bar.setColors(0xFF5B9DFF, 0xFF8B9DFF);
        }
        bar.setAnimate(false);
        coreHolders.add(new CoreHolder(freq, unit, bar));
    }

    @SuppressWarnings("deprecation")
    private Display currentDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return getDisplay();
        }
        return getWindowManager().getDefaultDisplay();
    }

    private void updateRefreshRate() {
        try {
            Display display = currentDisplay();
            float hz = 0f;
            if (display != null) {
                if (display.getMode() != null) {
                    hz = display.getMode().getRefreshRate();
                }
                if (hz <= 0f) {
                    hz = display.getRefreshRate();
                }
                if (hz <= 0f) {
                    Display.Mode[] modes = display.getSupportedModes();
                    if (modes != null) {
                        for (Display.Mode mode : modes) {
                            hz = Math.max(hz, mode.getRefreshRate());
                        }
                    }
                }
            }
            if (hz <= 0f) hz = 60f;
            tvRefreshRate.setText(Math.round(hz) + " Hz");
            if (tvRefreshModes != null) {
                tvRefreshModes.setText("当前 " + Math.round(hz) + " Hz · 支持 "
                        + DeviceInfo.refreshModes(display));
            }
        } catch (Exception e) {
            // Some OEM display implementations throw here; 60 Hz is the safe baseline.
            tvRefreshRate.setText("60 Hz");
            if (tvRefreshModes != null) tvRefreshModes.setText("支持刷新率 60 Hz");
        }
    }

    // ---------------------------------------------------------------------------------------------
    // App usage, sensors and frame rate
    // ---------------------------------------------------------------------------------------------

    private void refreshAppUsage() {
        if (appUsageList == null || appUsageEmptyRow == null) return;
        appUsageList.removeAllViews();
        boolean granted = AppUsageReader.hasPermission(this);
        if (!granted) {
            appUsageEmptyRow.setVisibility(View.VISIBLE);
            tvAppUsageEmpty.setText("授予「使用情况访问」后显示前台使用时长排行");
            btnUsageAccess.setVisibility(View.VISIBLE);
            return;
        }
        List<AppUsageReader.Item> items = AppUsageReader.topApps(this, 5);
        if (items.isEmpty()) {
            appUsageEmptyRow.setVisibility(View.VISIBLE);
            tvAppUsageEmpty.setText("暂无使用记录，使用一段时间后再回来看看");
            btnUsageAccess.setVisibility(View.GONE);
            return;
        }
        appUsageEmptyRow.setVisibility(View.GONE);
        float maxMs = 1f;
        for (AppUsageReader.Item item : items) maxMs = Math.max(maxMs, item.foregroundMs);
        for (int i = 0; i < items.size(); i++) {
            AppUsageReader.Item item = items.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) rowLp.topMargin = dp(9);

            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            TextView label = new TextView(this);
            label.setText((i + 1) + ". " + item.label);
            label.setTextColor(0xFFD5DFEA);
            label.setTextSize(12f);
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            line.addView(label, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView duration = new TextView(this);
            duration.setText(Formats.durationShort(item.foregroundMs));
            duration.setTextColor(COLOR_SECONDARY);
            duration.setTextSize(11f);
            line.addView(duration);
            row.addView(line, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

            MeterBarView bar = new MeterBarView(this);
            bar.setColors(0xFF5B9DFF, 0xFF8B9DFF);
            bar.setAnimate(false);
            bar.setProgress(item.foregroundMs / maxMs);
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(3));
            barLp.topMargin = dp(4);
            row.addView(bar, barLp);

            appUsageList.addView(row, rowLp);
        }
    }

    private void openUsageAccessSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            } catch (Exception e2) {
                Toast.makeText(this, "无法打开使用情况访问设置", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void registerSensors() {
        if (sensorManager == null) {
            sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        }
        if (sensorManager == null) return;
        unregisterSensors();
        Sensor accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        Sensor gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        Sensor mag = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        Sensor light = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
        Sensor prox = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY);
        registerOne(accel, tvSensorAccel);
        registerOne(gyro, tvSensorGyro);
        registerOne(mag, tvSensorMag);
        registerOne(light, tvSensorLight);
        registerOne(prox, tvSensorProx);
        int total = sensorManager.getSensorList(Sensor.TYPE_ALL).size();
        tvSensorCount.setText(total + " 个传感器");
    }

    private void registerOne(Sensor sensor, TextView view) {
        if (view == null) return;
        if (sensor == null) {
            view.setText("不可用");
            return;
        }
        if (sensorManager.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)) {
            activeSensors.add(sensor);
        }
        view.setText("等待数据…");
    }

    private void unregisterSensors() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(sensorListener);
        }
        activeSensors.clear();
    }

    private void startFpsMeter() {
        if (fpsRunning) return;
        fpsRunning = true;
        startFpsWindow();
    }

    private void startFpsWindow() {
        if (!fpsRunning || fpsWindowActive) return;
        fpsWindowActive = true;
        fpsFrames = 0;
        fpsWindowStartNanos = 0L;
        fpsWindowStartRealNanos = 0L;
        Choreographer.getInstance().postFrameCallback(frameCallback);
    }

    private void stopFpsMeter() {
        fpsRunning = false;
        fpsWindowActive = false;
        mainHandler.removeCallbacks(fpsRestart);
        try {
            Choreographer.getInstance().removeFrameCallback(frameCallback);
        } catch (Exception ignored) {
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Detail dialogs
    // ---------------------------------------------------------------------------------------------

    private MonitorSnapshot currentSnapshot() {
        return lastSnapshot != null ? lastSnapshot : new MonitorSnapshot();
    }

    private static String safe(String value) {
        return value == null || value.trim().isEmpty() ? "--" : value.trim();
    }

    private void showCpuDetail() {
        MonitorSnapshot s = currentSnapshot();
        List<DetailDialog.Entry> e = DetailDialog.entries();
        e.add(DetailDialog.Entry.header("当前状态"));
        e.add(DetailDialog.Entry.pair("负载", Formats.percent1(s.cpuUsage)
                + (s.cpuUsageReliable ? "（/proc/stat 实测）" : "（频率估算）")));
        e.add(DetailDialog.Entry.pair("平均频率", Formats.ghz(s.avgFreqGhz) + " GHz"));
        e.add(DetailDialog.Entry.pair("峰值频率", s.maxFreqGhz > 0f
                ? Formats.ghz(s.maxFreqGhz) + " GHz" : "--"));
        e.add(DetailDialog.Entry.pair("核心数", String.valueOf(s.coreCount)));
        e.add(DetailDialog.Entry.pair("架构", safe(s.abi)));
        e.add(DetailDialog.Entry.header("各核心频率"));
        List<String> governors = DeviceInfo.governors(s.coreCount);
        for (int i = 0; i < s.cores.size(); i++) {
            MonitorSnapshot.CoreStat core = s.cores.get(i);
            String governor = i < governors.size() ? governors.get(i) : "--";
            e.add(DetailDialog.Entry.pair("CPU " + core.index,
                    "当前 " + Formats.ghz(core.curGhz) + " GHz · 范围 "
                            + Formats.ghz(core.minGhz) + "–" + Formats.ghz(core.maxGhz)
                            + " GHz · " + governor));
        }
        e.add(DetailDialog.Entry.header("系统与内核"));
        e.add(DetailDialog.Entry.pair("系统版本", safe(s.androidVersion)));
        e.add(DetailDialog.Entry.pair("内核版本", DeviceInfo.kernelVersion()));
        e.add(DetailDialog.Entry.pair("安全补丁", safe(Build.VERSION.SECURITY_PATCH)));
        e.add(DetailDialog.Entry.header("硬件标识"));
        e.add(DetailDialog.Entry.pair("厂商", safe(Build.MANUFACTURER)));
        e.add(DetailDialog.Entry.pair("品牌", safe(Build.BRAND)));
        e.add(DetailDialog.Entry.pair("型号", safe(Build.MODEL)));
        e.add(DetailDialog.Entry.pair("主板", safe(Build.BOARD)));
        e.add(DetailDialog.Entry.pair("硬件", safe(Build.HARDWARE)));
        e.add(DetailDialog.Entry.pair("设备代号", safe(Build.DEVICE)));
        e.add(DetailDialog.Entry.pair("说明", "Android 未公开出厂日期接口，以上为系统构建日期与硬件标识"));
        DetailDialog.show(this, "CPU 详情", e);
    }

    private void showProcessorDetail() {
        MonitorSnapshot s = currentSnapshot();
        List<DetailDialog.Entry> e = DetailDialog.entries();
        e.add(DetailDialog.Entry.header("处理器"));
        e.add(DetailDialog.Entry.pair("SoC", safe(s.socTitle)));
        e.add(DetailDialog.Entry.pair("厂商/架构", safe(s.socSubtitle)));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            e.add(DetailDialog.Entry.pair("SoC 型号", safe(Build.SOC_MODEL)));
            e.add(DetailDialog.Entry.pair("SoC 厂商", safe(Build.SOC_MANUFACTURER)));
        }
        e.add(DetailDialog.Entry.pair("硬件标识", safe(Build.HARDWARE)));
        e.add(DetailDialog.Entry.pair("CPU 硬件", safe(DeviceInfo.cpuField("Hardware"))));
        e.add(DetailDialog.Entry.pair("核心数", String.valueOf(s.coreCount)));
        e.add(DetailDialog.Entry.pair("ABI", safe(s.abi)));
        e.add(DetailDialog.Entry.pair("CPU 特性", safe(DeviceInfo.cpuField("Features"))));
        e.add(DetailDialog.Entry.pair("CPU 实现者", safe(DeviceInfo.cpuField("CPU implementer"))));
        e.add(DetailDialog.Entry.pair("CPU Part", safe(DeviceInfo.cpuField("CPU part"))));
        e.add(DetailDialog.Entry.header("核心频率"));
        List<String> governors = DeviceInfo.governors(s.coreCount);
        for (int i = 0; i < s.cores.size(); i++) {
            MonitorSnapshot.CoreStat core = s.cores.get(i);
            String governor = i < governors.size() ? governors.get(i) : "--";
            e.add(DetailDialog.Entry.pair("CPU " + core.index,
                    Formats.ghz(core.minGhz) + "–" + Formats.ghz(core.maxGhz)
                            + " GHz · 当前 " + Formats.ghz(core.curGhz)
                            + " GHz · " + governor));
        }
        e.add(DetailDialog.Entry.pair("说明", "频率来自 cpufreq 内核接口；调度策略为 scaling_governor"));
        DetailDialog.show(this, "处理器详情", e);
    }

    private void showMemoryDetail() {
        MonitorSnapshot s = currentSnapshot();
        List<DetailDialog.Entry> e = DetailDialog.entries();
        e.add(DetailDialog.Entry.header("内存"));
        e.add(DetailDialog.Entry.pair("总容量", Formats.bytes(s.memTotal)));
        e.add(DetailDialog.Entry.pair("已用", Formats.bytes(s.memUsed) + "（"
                + Formats.percent1(s.memUsage) + "）"));
        e.add(DetailDialog.Entry.pair("可用", Formats.bytes(s.memAvail)));
        e.add(DetailDialog.Entry.pair("缓存", Formats.bytes(s.memCached)));
        e.add(DetailDialog.Entry.pair("空闲", Formats.bytes(s.memFree)));
        e.add(DetailDialog.Entry.pair("ZRAM 总量", Formats.bytes(s.swapTotal)));
        e.add(DetailDialog.Entry.pair("ZRAM 已用", Formats.bytes(s.swapUsed)));
        e.add(DetailDialog.Entry.pair("数据来源", "proc".equals(s.memSource)
                ? "/proc/meminfo（MemAvailable）" : "ActivityManager"));
        e.add(DetailDialog.Entry.pair("说明",
                "已用 = 总量 − MemAvailable；缓存为可回收页缓存，不计入真实占用"));
        DetailDialog.show(this, "内存详情", e);
    }

    private void showTemperatureDetail() {
        MonitorSnapshot s = currentSnapshot();
        List<DetailDialog.Entry> e = DetailDialog.entries();
        e.add(DetailDialog.Entry.header("温度概览"));
        e.add(DetailDialog.Entry.pair("显示温度", Float.isNaN(s.displayTempC())
                ? "--" : Formats.temp(s.displayTempC()) + " °C"));
        e.add(DetailDialog.Entry.pair("来源", safe(s.displayTempSource())));
        e.add(DetailDialog.Entry.pair("系统热状态", thermalStatusLabel(s.thermalStatus)));
        e.add(DetailDialog.Entry.header("传感器列表"));
        if (s.tempSensors == null || s.tempSensors.isEmpty()) {
            e.add(DetailDialog.Entry.pair("传感器", "系统未开放热区节点，仅电池温度可用"));
        } else {
            for (MonitorSnapshot.TempSensor sensor : s.tempSensors) {
                e.add(DetailDialog.Entry.pair(sensor.label,
                        Formats.temp(sensor.tempC) + " °C · " + sensor.type));
            }
        }
        e.add(DetailDialog.Entry.header("高温提醒"));
        e.add(DetailDialog.Entry.pair("阈值", "电池 ≥" + (int) ThermalAlert.BATTERY_LIMIT_C
                + "°C 或 CPU ≥" + (int) ThermalAlert.CPU_LIMIT_C + "°C"));
        e.add(DetailDialog.Entry.pair("说明", "监测运行期间触发通知，5 分钟内不重复提醒"));
        DetailDialog.show(this, "温度详情", e);
    }

    private void showGpuDetail() {
        MonitorSnapshot s = currentSnapshot();
        List<DetailDialog.Entry> e = DetailDialog.entries();
        e.add(DetailDialog.Entry.header("GPU 信息"));
        e.add(DetailDialog.Entry.pair("名称", safe(s.gpuName)));
        e.add(DetailDialog.Entry.pair("厂商/API", safe(s.gpuSubtitle)));
        e.add(DetailDialog.Entry.pair("当前频率", s.hasGpuFreq()
                ? Formats.mhz(s.gpuFreqMhz) + " MHz" : "--"));
        e.add(DetailDialog.Entry.pair("最高频率", s.gpuMaxFreqMhz > 0f
                ? Formats.mhz(s.gpuMaxFreqMhz) + " MHz" : "--"));
        e.add(DetailDialog.Entry.pair("占用", s.hasGpuLoad()
                ? Formats.percent(s.gpuLoadPercent) : "--"));
        e.add(DetailDialog.Entry.pair("读取状态", s.hasGpuLoad() ? "实时读取"
                : (s.hasGpuFreq() ? "仅频率" : "仅识别型号")));
        e.add(DetailDialog.Entry.pair("数据来源", safe(s.gpuSource)));
        e.add(DetailDialog.Entry.pair("已尝试接口",
                "Qualcomm kgsl · devfreq · /sys/kernel/gpu · 联发科 GED"));
        if (!s.hasGpuTelemetry()) {
            e.add(DetailDialog.Entry.pair("说明",
                    "荣耀/华为等机型对普通应用关闭 kgsl/devfreq 节点，无 root 无法放开；"
                            + "GPU 型号通过 OpenGL ES 接口识别"));
        } else {
            e.add(DetailDialog.Entry.pair("说明", "频率/占用来自内核节点，每秒刷新"));
        }
        DetailDialog.show(this, "GPU 详情", e);
    }

    private void showBatteryDetail() {
        MonitorSnapshot s = currentSnapshot();
        List<DetailDialog.Entry> e = DetailDialog.entries();
        e.add(DetailDialog.Entry.header("电池状态"));
        e.add(DetailDialog.Entry.pair("电量", s.batteryLevel >= 0 ? s.batteryLevel + "%" : "--"));
        e.add(DetailDialog.Entry.pair("状态", batteryStateLabel(s)));
        e.add(DetailDialog.Entry.pair("健康", safe(s.batteryHealth)));
        e.add(DetailDialog.Entry.pair("温度", Float.isNaN(s.batteryTempC)
                ? "--" : Formats.temp(s.batteryTempC) + " °C"));
        e.add(DetailDialog.Entry.pair("电压", Float.isNaN(s.batteryVoltageV) || s.batteryVoltageV <= 0f
                ? "--" : String.format(Locale.US, "%.2f V", s.batteryVoltageV)));
        e.add(DetailDialog.Entry.pair("电流", Formats.current(s.batteryCurrentUa)));
        e.add(DetailDialog.Entry.pair("功率", Formats.powerW(s.batteryPowerW)));
        e.add(DetailDialog.Entry.header("电池信息"));
        e.add(DetailDialog.Entry.pair("技术", safe(s.batteryTechnology)));
        if (s.batteryChargeCounterUah > 0) {
            e.add(DetailDialog.Entry.pair("剩余电荷",
                    String.format(Locale.US, "%.0f mAh", s.batteryChargeCounterUah / 1000f)));
        } else {
            e.add(DetailDialog.Entry.pair("剩余电荷", "--"));
        }
        e.add(DetailDialog.Entry.pair("估算容量", Float.isNaN(s.batteryCapacityMah)
                ? "--" : String.format(Locale.US, "%.0f mAh", s.batteryCapacityMah)));
        e.add(DetailDialog.Entry.pair("说明",
                "功率 = 电压 × 电流绝对值；部分机型电流方向或单位不同，仅供参考"));
        DetailDialog.show(this, "电池详情", e);
    }

    private static String batteryStateLabel(MonitorSnapshot s) {
        if (s.batteryStatus == BatteryManager.BATTERY_STATUS_FULL) return "已充满";
        if (s.charging) return "充电中";
        if (s.plugged) return "已接电源 · 未充电";
        return "电池供电";
    }

    private void showNetworkDetail() {
        MonitorSnapshot s = currentSnapshot();
        List<DetailDialog.Entry> e = DetailDialog.entries();
        e.add(DetailDialog.Entry.header("实时速率"));
        e.add(DetailDialog.Entry.pair("下行", s.netAvailable
                ? Formats.speed(s.netRxBps) : "--"));
        e.add(DetailDialog.Entry.pair("上行", s.netAvailable
                ? Formats.speed(s.netTxBps) : "--"));
        e.add(DetailDialog.Entry.header("累计流量"));
        e.add(DetailDialog.Entry.pair("累计接收", Formats.bytesCompact(s.netTotalRx)));
        e.add(DetailDialog.Entry.pair("累计发送", Formats.bytesCompact(s.netTotalTx)));
        e.add(DetailDialog.Entry.pair("数据来源", "TrafficStats（全设备，移动网络 + Wi-Fi）"));
        e.add(DetailDialog.Entry.pair("说明", "无需权限；速率 = 两次采样的累计字节差 ÷ 时间"));
        DetailDialog.show(this, "网络详情", e);
    }

    private void showStorageDetail() {
        MonitorSnapshot s = currentSnapshot();
        List<DetailDialog.Entry> e = DetailDialog.entries();
        e.add(DetailDialog.Entry.header("存储空间"));
        e.add(DetailDialog.Entry.pair("总容量", Formats.bytes(s.storageTotal)));
        e.add(DetailDialog.Entry.pair("可用", Formats.bytes(s.storageAvail)));
        e.add(DetailDialog.Entry.pair("已用", s.storageTotal > 0L
                ? Formats.bytes(s.storageTotal - s.storageAvail) : "--"));
        e.add(DetailDialog.Entry.pair("使用率", Formats.percent1(s.storageUsedPercent)));
        e.add(DetailDialog.Entry.header("存储 I/O"));
        e.add(DetailDialog.Entry.pair("读取", s.hasStorageIo()
                ? Formats.speed(s.storageReadBps) : "--"));
        e.add(DetailDialog.Entry.pair("写入", s.hasStorageIo()
                ? Formats.speed(s.storageWriteBps) : "--"));
        e.add(DetailDialog.Entry.pair("数据来源", "/proc/diskstats + StatFs"));
        e.add(DetailDialog.Entry.pair("说明", "部分机型限制 /proc/diskstats 读取；空间趋势按 1 秒采样绘制"));
        DetailDialog.show(this, "存储详情", e);
    }

    private void showDeviceDetail() {
        MonitorSnapshot s = currentSnapshot();
        List<DetailDialog.Entry> e = DetailDialog.entries();
        e.add(DetailDialog.Entry.header("设备标识"));
        e.add(DetailDialog.Entry.pair("厂商", safe(Build.MANUFACTURER)));
        e.add(DetailDialog.Entry.pair("品牌", safe(Build.BRAND)));
        e.add(DetailDialog.Entry.pair("型号", safe(Build.MODEL)));
        e.add(DetailDialog.Entry.pair("设备名", safe(Build.DEVICE)));
        e.add(DetailDialog.Entry.pair("产品名", safe(Build.PRODUCT)));
        e.add(DetailDialog.Entry.pair("主板", safe(Build.BOARD)));
        e.add(DetailDialog.Entry.pair("硬件", safe(Build.HARDWARE)));
        e.add(DetailDialog.Entry.header("系统构建"));
        e.add(DetailDialog.Entry.pair("系统版本", safe(s.androidVersion)));
        e.add(DetailDialog.Entry.pair("构建 ID", safe(Build.ID)));
        e.add(DetailDialog.Entry.pair("构建日期", DeviceInfo.buildDate()));
        e.add(DetailDialog.Entry.pair("安全补丁", safe(Build.VERSION.SECURITY_PATCH)));
        e.add(DetailDialog.Entry.pair("内核版本", DeviceInfo.kernelVersion()));
        e.add(DetailDialog.Entry.header("屏幕"));
        e.add(DetailDialog.Entry.pair("分辨率", safe(s.resolution)));
        e.add(DetailDialog.Entry.pair("刷新率", tvRefreshRate != null
                ? tvRefreshRate.getText().toString() : "--"));
        e.add(DetailDialog.Entry.pair("支持模式", tvRefreshModes != null
                ? tvRefreshModes.getText().toString() : "--"));
        e.add(DetailDialog.Entry.pair("密度", getResources().getDisplayMetrics().densityDpi + " dpi"));
        e.add(DetailDialog.Entry.header("存储与运行"));
        e.add(DetailDialog.Entry.pair("存储", Formats.bytes(s.storageAvail)
                + " 可用 / " + Formats.bytes(s.storageTotal)));
        e.add(DetailDialog.Entry.pair("运行时间", Formats.duration(s.uptimeMs)));
        if (sensorManager != null) {
            e.add(DetailDialog.Entry.pair("传感器数量",
                    sensorManager.getSensorList(Sensor.TYPE_ALL).size() + " 个"));
        }
        e.add(DetailDialog.Entry.pair("说明", "Android 未公开出厂日期接口；构建日期为系统镜像编译时间"));
        DetailDialog.show(this, "设备详情", e);
    }

    private void showSensorDetail() {
        List<DetailDialog.Entry> e = DetailDialog.entries();
        e.add(DetailDialog.Entry.header("屏幕"));
        e.add(DetailDialog.Entry.pair("界面帧率", tvUiFps != null ? tvUiFps.getText().toString() : "--"));
        e.add(DetailDialog.Entry.pair("刷新率", tvRefreshRate != null
                ? tvRefreshRate.getText().toString() : "--"));
        e.add(DetailDialog.Entry.pair("支持模式", tvRefreshModes != null
                ? tvRefreshModes.getText().toString() : "--"));
        e.add(DetailDialog.Entry.pair("说明", "界面帧率仅统计本应用渲染；系统级帧率需系统权限"));
        e.add(DetailDialog.Entry.header("全部传感器"));
        if (sensorManager == null) {
            sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        }
        if (sensorManager == null) {
            e.add(DetailDialog.Entry.pair("传感器", "系统未提供传感器服务"));
        } else {
            List<Sensor> sensors = sensorManager.getSensorList(Sensor.TYPE_ALL);
            int shown = 0;
            for (Sensor sensor : sensors) {
                if (shown >= 24) break;
                String detail = DeviceInfo.sensorTypeLabel(sensor.getType())
                        + " · " + safe(sensor.getVendor())
                        + " · " + String.format(Locale.US, "%.2f mA", sensor.getPower());
                e.add(DetailDialog.Entry.pair(safe(sensor.getName()), detail));
                shown++;
            }
            if (shown == 0) e.add(DetailDialog.Entry.pair("传感器", "未检测到传感器"));
        }
        DetailDialog.show(this, "传感器详情", e);
    }

    // ---------------------------------------------------------------------------------------------
    // Floating window flow
    // ---------------------------------------------------------------------------------------------

    private void onOverlayButtonClick() {
        if (FloatingWindowService.isRunning()) {
            Intent stop = new Intent(this, FloatingWindowService.class)
                    .setAction(FloatingWindowService.ACTION_STOP);
            startService(stop);
            mainHandler.postDelayed(this::updateOverlayButton, 200);
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            showOverlayPermissionDialog();
            return;
        }
        startOverlayWithNotificationPermission();
    }

    private void showOverlayPermissionDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("开启悬浮窗")
                .setMessage("芯脉需要在其他应用上层显示一个小窗，用来实时查看 CPU 速度、内存占用和温度。\n\n"
                        + "点击「去授权」后，请在系统页面允许「显示在其他应用的上层」。")
                .setNegativeButton("取消", null)
                .setPositiveButton("去授权", (dialog, which) -> {
                    pendingStartOverlay = true;
                    try {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName()));
                        startActivityForResult(intent, REQ_OVERLAY);
                    } catch (ActivityNotFoundException e) {
                        try {
                            startActivityForResult(
                                    new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION), REQ_OVERLAY);
                        } catch (ActivityNotFoundException ignored) {
                            pendingStartOverlay = false;
                            Toast.makeText(this, "无法打开悬浮窗权限设置", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .show();
    }

    private void startOverlayWithNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
            return;
        }
        startOverlayService();
    }

    private void startOverlayService() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "尚未授予悬浮窗权限", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent start = new Intent(this, FloatingWindowService.class)
                    .setAction(FloatingWindowService.ACTION_START);
            ContextCompat.startForegroundService(this, start);
            Toast.makeText(this, "悬浮窗已开启：点击展开详情，拖动可移动位置", Toast.LENGTH_LONG).show();
            mainHandler.postDelayed(this::updateOverlayButton, 250);
        } catch (Exception e) {
            Toast.makeText(this, "悬浮窗启动失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OVERLAY) {
            if (pendingStartOverlay && Settings.canDrawOverlays(this)) {
                pendingStartOverlay = false;
                startOverlayWithNotificationPermission();
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIFICATIONS) {
            if (Settings.canDrawOverlays(this)) {
                startOverlayService();
            }
        }
    }

    private void updateOverlayButton() {
        if (btnOverlay == null) return;
        boolean running = FloatingWindowService.isRunning();
        btnOverlay.setSelected(running);
        btnOverlay.setText(running ? "已开启" : "悬浮窗");
        btnOverlay.setContentDescription(running ? "关闭悬浮窗" : "开启悬浮窗");
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
