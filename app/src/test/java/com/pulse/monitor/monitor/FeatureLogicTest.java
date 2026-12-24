package com.pulse.monitor.monitor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;


import org.junit.Test;

public class FeatureLogicTest {

    @Test
    public void formatsSpeedsPowersAndDurations() {
        assertEquals("--", Formats.speed(Float.NaN));
        assertEquals("--", Formats.speed(-1f));
        assertEquals("0 B/s", Formats.speed(0f));
        assertEquals("512 B/s", Formats.speed(512f));
        assertEquals("1.50 KB/s", Formats.speed(1536f));
        assertEquals("480 KB/s", Formats.speed(480f * 1024f));
        assertEquals("1.25 MB/s", Formats.speed(1.25f * 1048576f));
        assertEquals("--", Formats.powerW(Float.NaN));
        assertEquals("5.25 W", Formats.powerW(5.25f));
        assertEquals("--", Formats.powerW(600f));
        assertEquals("42 秒", Formats.durationShort(42_000L));
        assertEquals("35 分钟", Formats.durationShort(35L * 60_000L));
        assertEquals("2 小时 15 分", Formats.durationShort((2L * 3600L + 15L * 60L) * 1000L));
        assertEquals("2 天 3 小时", Formats.durationShort((2L * 86400L + 3L * 3600L) * 1000L));
        assertEquals("--", Formats.durationShort(0L));
    }

    @Test
    public void parsesDiskStatsForWholeDisks() {
        String sample = ""
                + " 179   0 mmcblk0 100 0 2048 10 50 0 1024 5 0 0 0 0 0 0\n"
                + " 179   1 mmcblk0p1 100 0 2048 10 50 0 1024 5 0 0 0 0 0 0\n"
                + " 253   0 dm-0 10 0 100 1 20 0 200 2 0 0 0 0 0 0\n"
                + " 259   0 zram0 1 0 999 0 1 0 999 0 0 0 0 0 0 0\n"
                + "   8   0 sda 2 0 4 0 3 0 8 0 0 0 0 0 0 0\n";
        long[] io = SystemMonitor.parseDiskStats(sample);
        assertNotNull(io);
        // mmcblk0: 2048 + 4 = 2052 sectors; sda: 4 + 8 = 12 sectors; partition/zram excluded.
        assertEquals((2048L + 4L) * 512L, io[0]);
        assertEquals((1024L + 8L) * 512L, io[1]);
        assertTrue(SystemMonitor.isWholeDisk("mmcblk0"));
        assertTrue(SystemMonitor.isWholeDisk("nvme0n1"));
        assertFalse(SystemMonitor.isWholeDisk("mmcblk0p1"));
        assertFalse(SystemMonitor.isWholeDisk("zram0"));
        assertFalse(SystemMonitor.isWholeDisk("loop3"));
        assertNull(SystemMonitor.parseDiskStats("garbage"));
    }

    @Test
    public void diskStatsFallsBackToDeviceMapper() {
        String sample = " 253 0 dm-0 10 0 100 1 20 0 200 2 0 0 0 0 0 0\n";
        long[] io = SystemMonitor.parseDiskStats(sample);
        assertNotNull(io);
        assertEquals(100L * 512L, io[0]);
        assertEquals(200L * 512L, io[1]);
    }

    @Test
    public void computesBatteryPowerAndCapacity() {
        assertEquals(5.25f, SystemMonitor.computePowerW(4.2f, 1250000), 0.01f);
        assertEquals(1.89f, SystemMonitor.computePowerW(4.2f, -450000), 0.01f);
        assertEquals(2.1f, SystemMonitor.computePowerW(4.2f, 500), 0.01f);
        assertTrue(Float.isNaN(SystemMonitor.computePowerW(Float.NaN, 1000000)));
        assertTrue(Float.isNaN(SystemMonitor.computePowerW(4.2f, 0)));
        assertTrue(Float.isNaN(SystemMonitor.computePowerW(4.2f, Integer.MIN_VALUE)));
        assertEquals(3815.8f, SystemMonitor.estimateCapacityMah(2_900_000, 76), 1f);
        assertTrue(Float.isNaN(SystemMonitor.estimateCapacityMah(0, 76)));
        assertTrue(Float.isNaN(SystemMonitor.estimateCapacityMah(2_900_000, 0)));
    }

    @Test
    public void classifiesThermalZones() {
        assertEquals("cpu", SystemMonitor.classifyThermalKind("cpu-0-0"));
        assertEquals("cpu", SystemMonitor.classifyThermalKind("big_cluster"));
        assertEquals("cpu", SystemMonitor.classifyThermalKind("little_cluster"));
        assertEquals("gpu", SystemMonitor.classifyThermalKind("gpu0"));
        assertEquals("battery", SystemMonitor.classifyThermalKind("battery"));
        assertEquals("skin", SystemMonitor.classifyThermalKind("skin-therm"));
        assertEquals("soc", SystemMonitor.classifyThermalKind("soc_therm"));
        assertEquals("other", SystemMonitor.classifyThermalKind("modem"));
        assertEquals("CPU 大核", SystemMonitor.friendlyThermalLabel("big_cluster", "cpu", 0));
        assertEquals("CPU 小核", SystemMonitor.friendlyThermalLabel("little_cluster", "cpu", 1));
        assertEquals("CPU 传感器", SystemMonitor.friendlyThermalLabel("cpu-0-0", "cpu", 0));
        assertEquals("CPU 传感器 2", SystemMonitor.friendlyThermalLabel("cpu-1-0", "cpu", 1));
        assertEquals("GPU", SystemMonitor.friendlyThermalLabel("gpu0", "gpu", 0));
        assertEquals(42.5f, SystemMonitor.parseThermalCelsius("42500"), 0.01f);
        assertEquals(38.6f, SystemMonitor.parseThermalCelsius("386"), 0.01f);
        assertEquals(36.0f, SystemMonitor.parseThermalCelsius("36.0"), 0.01f);
        assertTrue(Float.isNaN(SystemMonitor.parseThermalCelsius("999999")));
        assertTrue(Float.isNaN(SystemMonitor.parseThermalCelsius(null)));
    }

    @Test
    public void detectsOverheatForNotification() {
        MonitorSnapshot s = new MonitorSnapshot();
        assertFalse(ThermalAlert.isOverheat(s));

        s.batteryTempC = 40f;
        assertFalse(ThermalAlert.isOverheat(s));

        s.batteryTempC = 45.5f;
        assertTrue(ThermalAlert.isOverheat(s));
        assertTrue(ThermalAlert.alertSummary(s).contains("电池 45.5°C"));

        MonitorSnapshot cpu = new MonitorSnapshot();
        cpu.cpuTempC = 80f;
        cpu.cpuTempAvailable = true;
        assertTrue(ThermalAlert.isOverheat(cpu));
        assertTrue(ThermalAlert.alertSummary(cpu).contains("CPU 80.0°C"));

        MonitorSnapshot thermal = new MonitorSnapshot();
        thermal.thermalStatus = 3;
        assertTrue(ThermalAlert.isOverheat(thermal));
        assertTrue(ThermalAlert.alertSummary(thermal).contains("热状态"));
    }

    @Test
    public void parsesCpuInfoAndSensorLabels() {
        String cpuinfo = "processor\t: 0\nHardware\t: Qualcomm Technologies, Inc SM7325\n"
                + "CPU implementer\t: 0x41\nCPU part\t: 0xd0c\nFeatures\t: fp asimd evtstrm\n";
        assertEquals("Qualcomm Technologies, Inc SM7325",
                DeviceInfo.parseCpuInfoField(cpuinfo, "hardware"));
        assertEquals("0x41", DeviceInfo.parseCpuInfoField(cpuinfo, "CPU implementer"));
        assertEquals("", DeviceInfo.parseCpuInfoField(cpuinfo, "missing"));
        assertEquals("加速度计", DeviceInfo.sensorTypeLabel(android.hardware.Sensor.TYPE_ACCELEROMETER));
        assertEquals("光线传感器", DeviceInfo.sensorTypeLabel(android.hardware.Sensor.TYPE_LIGHT));
        assertEquals("距离传感器", DeviceInfo.sensorTypeLabel(android.hardware.Sensor.TYPE_PROXIMITY));
        assertEquals("计步器", DeviceInfo.sensorTypeLabel(android.hardware.Sensor.TYPE_STEP_COUNTER));
        assertTrue(DeviceInfo.sensorTypeLabel(9999).contains("9999"));
    }
}
