package com.pulse.monitor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.pulse.monitor.monitor.MonitorSnapshot;
import com.pulse.monitor.monitor.SystemMonitor;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SystemMonitorTest {

    @Test
    public void samplesDeviceDataWithoutCrashing() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        SystemMonitor monitor = new SystemMonitor(context);

        MonitorSnapshot first = monitor.sample();
        Thread.sleep(40);
        MonitorSnapshot second = monitor.sample();

        assertNotNull(first);
        assertNotNull(second);
        assertEquals(monitor.getCoreCount(), second.cores.size());
        assertTrue(second.cpuUsage >= 0f && second.cpuUsage <= 100f);
        assertTrue(second.memUsage >= 0f && second.memUsage <= 100f);
        assertTrue(second.memUsed >= 0L);
        assertTrue(second.memAvail >= 0L);
        assertTrue(second.memCached >= 0L);
        if (second.memTotal > 0L) {
            assertTrue(second.memAvail <= second.memTotal);
        }
        assertNotNull(second.gpuName);
        assertFalse(second.gpuName.isEmpty());
        assertNotNull(second.gpuSubtitle);
        if (second.hasGpuFreq()) {
            assertTrue(second.gpuFreqMhz >= 30f && second.gpuFreqMhz <= 5000f);
        }
        if (second.hasGpuLoad()) {
            assertTrue(second.gpuLoadPercent >= 0f && second.gpuLoadPercent <= 100f);
        }
        assertNotNull(second.socTitle);
        assertFalse(second.socTitle.isEmpty());
        assertNotNull(second.socSubtitle);
        assertFalse(second.abi.isEmpty());
        assertNotNull(second.deviceModel);
        assertFalse(second.deviceModel.isEmpty());
        assertTrue(second.storageTotal >= 0L);
        assertTrue(second.storageUsedPercent >= 0f && second.storageUsedPercent <= 100f);
        assertNotNull(second.tempSensors);
        if (second.hasBatteryPower()) {
            assertTrue(second.batteryPowerW > 0f && second.batteryPowerW < 300f);
        }
        if (second.hasNetSpeed()) {
            assertTrue(second.netRxBps >= 0f);
            assertTrue(second.netTxBps >= 0f);
            assertTrue(second.netTotalRx >= 0L);
            assertTrue(second.netTotalTx >= 0L);
        }
        if (second.hasStorageIo()) {
            assertTrue(second.storageReadBps >= 0f);
            assertTrue(second.storageWriteBps >= 0f);
        }

        if (!Float.isNaN(second.cpuTempC)) {
            assertTrue(second.cpuTempC >= 5f && second.cpuTempC <= 115f);
        }
        if (!Float.isNaN(second.batteryTempC)) {
            assertTrue(second.batteryTempC > -30f && second.batteryTempC < 120f);
        }
        if (second.batteryLevel >= 0) {
            assertTrue(second.batteryLevel <= 100);
        }
        for (MonitorSnapshot.CoreStat core : second.cores) {
            assertTrue(core.curGhz >= 0f);
            assertTrue(core.maxGhz >= 0f);
            assertTrue(core.minGhz >= 0f);
            if (core.maxGhz > 0f) {
                assertTrue(core.curGhz <= core.maxGhz + 0.001f);
            }
        }
    }
}
