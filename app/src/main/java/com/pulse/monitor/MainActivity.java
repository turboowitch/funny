package com.pulse.monitor;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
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
import com.pulse.monitor.monitor.Formats;
import com.pulse.monitor.monitor.MonitorEngine;
import com.pulse.monitor.monitor.MonitorSnapshot;
import com.pulse.monitor.overlay.FloatingWindowService;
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

    private boolean pendingStartOverlay;
    private boolean receiverRegistered;

    private final BroadcastReceiver overlayReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateOverlayButton();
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
    }

    private void configureActions() {
        btnOverlay.setOnClickListener(v -> onOverlayButtonClick());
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
        if (pendingStartOverlay) {
            pendingStartOverlay = false;
            if (Settings.canDrawOverlays(this)) {
                startOverlayWithNotificationPermission();
            }
        }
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
            tvGpuNote.setText("仅识别 GPU 型号；频率与占用不可读（" + source + "）");
        }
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
    private void updateRefreshRate() {
        try {
            Display display;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display = getDisplay();
            } else {
                display = getWindowManager().getDefaultDisplay();
            }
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
        } catch (Exception e) {
            // Some OEM display implementations throw here; 60 Hz is the safe baseline.
            tvRefreshRate.setText("60 Hz");
        }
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
