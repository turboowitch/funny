package com.pulse.monitor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;

import com.pulse.monitor.monitor.MonitorEngine;
import com.pulse.monitor.monitor.MonitorSnapshot;
import com.pulse.monitor.overlay.FloatingMonitorView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Renders the dashboard and floating widget off-device so the layout can be inspected. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DashboardRenderTest {

    private static final int WIDTH = 720;
    private static final int HEIGHT = 1600;
    private static final File OUT_DIR = new File("build/screenshots");

    @Test
    public void renderDashboardAndOverlay() throws Exception {
        OUT_DIR.mkdirs();
        ActivityController<MainActivity> controller =
                Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get();

        // Stop the live sampler so the deterministic fixture stays on screen.
        MonitorEngine.get(activity).removeListener(activity);
        ShadowLooper.idleMainLooper();

        MonitorSnapshot snapshot = fakeSnapshot();
        activity.onSnapshot(snapshot, fakeHistory());
        ShadowLooper.idleMainLooper(800, TimeUnit.MILLISECONDS);

        assertEquals("65.3%", ((TextView) activity.findViewById(R.id.tvMemPercent)).getText().toString());
        String cacheLine = ((TextView) activity.findViewById(R.id.tvMemCache)).getText().toString();
        assertTrue(cacheLine.contains("缓存 2.4G"));
        assertTrue(cacheLine.contains("ZRAM 300M"));
        assertEquals("Adreno 740", ((TextView) activity.findViewById(R.id.tvGpuName)).getText().toString());
        assertEquals("680", ((TextView) activity.findViewById(R.id.tvGpuFreq)).getText().toString());
        assertEquals("34%", ((TextView) activity.findViewById(R.id.tvGpuLoad)).getText().toString());
        assertEquals("1.25 MB/s", ((TextView) activity.findViewById(R.id.tvNetDown)).getText().toString());
        assertEquals("480 KB/s", ((TextView) activity.findViewById(R.id.tvNetUp)).getText().toString());
        assertEquals("2.40 MB/s", ((TextView) activity.findViewById(R.id.tvStorageRead)).getText().toString());
        assertEquals("860 KB/s", ((TextView) activity.findViewById(R.id.tvStorageWrite)).getText().toString());
        assertEquals("66% 已用", ((TextView) activity.findViewById(R.id.tvStoragePercent)).getText().toString());
        assertEquals("充电功率 5.25 W", ((TextView) activity.findViewById(R.id.tvBatteryPower)).getText().toString());
        android.widget.LinearLayout tempList = activity.findViewById(R.id.tempSensorList);
        assertEquals(5, tempList.getChildCount());
        assertEquals("CPU 大核", ((TextView) tempList.getChildAt(0)
                .findViewById(R.id.tvTempSensorLabel)).getText().toString());
        assertEquals("46.8°C", ((TextView) tempList.getChildAt(0)
                .findViewById(R.id.tvTempSensorValue)).getText().toString());

        View decor = activity.getWindow().getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, WIDTH, HEIGHT);
        save(decor, WIDTH, HEIGHT, "dashboard_top.png");

        ScrollView scroll = activity.findViewById(R.id.scroll);
        int maxScroll = Math.max(0, scroll.getChildAt(0).getHeight() - scroll.getHeight());
        scroll.scrollTo(0, maxScroll / 2);
        decor.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, WIDTH, HEIGHT);
        save(decor, WIDTH, HEIGHT, "dashboard_mid.png");

        scroll.scrollTo(0, maxScroll);
        decor.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, WIDTH, HEIGHT);
        save(decor, WIDTH, HEIGHT, "dashboard_bottom.png");

        // Floating widget, collapsed and expanded, over a neutral backdrop.
        FloatingMonitorView collapsed = new FloatingMonitorView(activity);
        collapsed.setSnapshot(snapshot);
        collapsed.setExpanded(false);
        renderOverlay(collapsed, 286, 56, "overlay_collapsed.png");

        FloatingMonitorView expanded = new FloatingMonitorView(activity);
        expanded.setSnapshot(snapshot);
        expanded.setExpanded(true);
        renderOverlay(expanded, 304, 342, "overlay_expanded.png");

        controller.pause().stop().destroy();
    }

    private void renderOverlay(FloatingMonitorView view, int widthDp, int heightDp, String name)
            throws Exception {
        float density = view.getResources().getDisplayMetrics().density;
        int w = Math.round(widthDp * density);
        int h = Math.round(heightDp * density);
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, w, h);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.drawColor(Color.rgb(26, 36, 48));
        view.draw(canvas);
        File file = new File(OUT_DIR, name);
        try (FileOutputStream out = new FileOutputStream(file)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        assertTrue(file.length() > 0);
    }

    private void save(View view, int w, int h, String name) throws Exception {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        view.draw(canvas);
        File file = new File(OUT_DIR, name);
        try (FileOutputStream out = new FileOutputStream(file)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        assertTrue(file.length() > 0);
    }

    static MonitorSnapshot fakeSnapshot() {
        MonitorSnapshot s = new MonitorSnapshot();
        s.timestamp = System.currentTimeMillis();
        s.cpuUsage = 47.6f;
        s.cpuUsageReliable = true;
        s.coreCount = 8;
        s.socTitle = "骁龙 8 Gen 2";
        s.socSubtitle = "高通 · SM8550 · arm64-v8a";
        s.abi = "arm64-v8a";
        s.maxFreqGhz = 3.20f;
        s.minFreqGhz = 0.30f;
        s.avgFreqGhz = 2.31f;
        s.maxCurrentFreqGhz = 3.18f;
        float[] cur = {1.80f, 1.72f, 1.65f, 1.58f, 2.42f, 2.36f, 2.28f, 2.21f};
        float[] max = {2.02f, 2.02f, 2.02f, 2.02f, 2.80f, 2.80f, 3.20f, 3.20f};
        s.cores = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            s.cores.add(new MonitorSnapshot.CoreStat(i, cur[i], max[i], 0.30f));
        }
        s.memTotal = (long) (7.5 * 1073741824L);
        s.memUsed = (long) (4.9 * 1073741824L);
        s.memAvail = s.memTotal - s.memUsed;
        s.memCached = (long) (2.4 * 1073741824L);
        s.memUsage = 65.3f;
        s.memSource = "proc";
        s.swapTotal = 2L * 1073741824L;
        s.swapUsed = 300L * 1048576L;
        s.gpuName = "Adreno 740";
        s.gpuVendor = "Qualcomm";
        s.gpuSubtitle = "Qualcomm · OpenGL ES 3.2";
        s.gpuFreqMhz = 680f;
        s.gpuMaxFreqMhz = 719f;
        s.gpuLoadPercent = 34.2f;
        s.gpuSource = "内核 kgsl 接口";
        s.cpuTempC = 42.3f;
        s.cpuTempAvailable = true;
        s.cpuTempSource = "CPU 传感器";
        s.batteryTempC = 38.6f;
        s.thermalStatus = 0;
        s.batteryLevel = 76;
        s.batteryStatus = android.os.BatteryManager.BATTERY_STATUS_CHARGING;
        s.charging = true;
        s.plugged = true;
        s.batteryVoltageV = 4.21f;
        s.batteryCurrentUa = 1250000;
        s.batteryHealth = "良好";
        s.deviceModel = "Xiaomi 14";
        s.androidVersion = "Android 15 · API 35";
        s.resolution = "1200 × 2670";
        s.storageTotal = 256L * 1073741824L;
        s.storageAvail = 86L * 1073741824L;
        s.storageUsedPercent = 66.4f;
        s.storageIoAvailable = true;
        s.storageReadBps = 2.4f * 1048576f;
        s.storageWriteBps = 860f * 1024f;
        s.storageHistory = ramp(66.0f, 66.4f, 60);
        s.netAvailable = true;
        s.netRxBps = 1.25f * 1048576f;
        s.netTxBps = 480f * 1024f;
        s.netTotalRx = 12L * 1073741824L;
        s.netTotalTx = 3L * 1073741824L;
        s.netHistory = ramp(120f, 980f, 60);
        s.batteryPowerW = 5.25f;
        s.batteryTechnology = "Li-ion";
        s.batteryChargeCounterUah = 2_900_000;
        s.batteryCapacityMah = 3815f;
        s.powerHistory = ramp(4.2f, 5.3f, 60);
        s.ioHistory = ramp(0.5f, 3.2f, 60);
        s.tempSensors = new ArrayList<>();
        s.tempSensors.add(new MonitorSnapshot.TempSensor("CPU 大核", "big_cluster", 46.8f, "cpu"));
        s.tempSensors.add(new MonitorSnapshot.TempSensor("CPU 小核", "little_cluster", 41.2f, "cpu"));
        s.tempSensors.add(new MonitorSnapshot.TempSensor("GPU", "gpu0", 39.5f, "gpu"));
        s.tempSensors.add(new MonitorSnapshot.TempSensor("电池", "battery", 38.6f, "battery"));
        s.tempSensors.add(new MonitorSnapshot.TempSensor("机身", "skin-therm", 36.1f, "skin"));
        s.uptimeMs = (2L * 86400L + 5L * 3600L + 17L * 60L) * 1000L;
        return s;
    }

    private static List<Float> ramp(float from, float to, int count) {
        List<Float> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            float t = count <= 1 ? 1f : i / (float) (count - 1);
            list.add(from + (to - from) * t);
        }
        return list;
    }

    static List<Float> fakeHistory() {
        List<Float> list = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            double v = 42 + 16 * Math.sin(i * 0.33) + 6 * Math.sin(i * 0.9 + 1.2);
            list.add((float) Math.max(8, Math.min(92, v)));
        }
        return list;
    }
}
