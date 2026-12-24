package com.pulse.monitor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.pulse.monitor.monitor.Formats;
import com.pulse.monitor.monitor.MonitorSnapshot;
import com.pulse.monitor.monitor.SocNames;

import org.junit.Test;

public class MonitorLogicTest {

    @Test
    public void formatsHardwareValues() {
        assertEquals("--", Formats.ghz(0f));
        assertEquals("2.31", Formats.ghz(2.312f));
        assertEquals("--", Formats.temp(Float.NaN));
        assertEquals("38.6", Formats.temp(38.64f));
        assertEquals("8.0 GB", Formats.bytes(8L * 1073741824L));
        assertEquals("512 MB", Formats.bytes(512L * 1048576L));
        assertEquals("65%", Formats.percent(65.3f));
        assertEquals("65.3%", Formats.percent1(65.34f));
        assertEquals("--", Formats.percent1(Float.NaN));
        assertEquals("680", Formats.mhz(680.4f));
        assertEquals("--", Formats.mhz(0f));
        assertEquals("2.4G", Formats.bytesCompact((long) (2.4 * 1073741824L)));
        assertEquals("300M", Formats.bytesCompact(300L * 1048576L));
        assertEquals("0", Formats.bytesCompact(0L));
        assertEquals("1.25 A", Formats.current(1250000));
        assertEquals("450 mA", Formats.current(-450000));
        assertEquals("500 mA", Formats.current(500));
        assertEquals("--", Formats.current(0));
        assertEquals("--", Formats.current(Integer.MIN_VALUE));
        assertEquals("2 天 5 小时", Formats.duration((2L * 1440L + 5L * 60L + 7L) * 60000L));
        assertEquals("3 小时 12 分钟", Formats.duration((3L * 60L + 12L) * 60000L));
        assertEquals("42 分钟", Formats.duration(42L * 60000L));
    }

    @Test
    public void resolvesKnownSocNames() {
        assertEquals("骁龙 8 Gen 2", SocNames.friendlyName("SM8550"));
        assertEquals("骁龙 8 Gen 2", SocNames.friendlyName("sm8550-ab"));
        assertEquals("骁龙 8 Elite", SocNames.friendlyName("SM8750"));
        assertEquals("天玑 9300", SocNames.friendlyName("MT6989"));
        assertEquals("Google Tensor G3", SocNames.friendlyName("zuma"));
        assertNull(SocNames.friendlyName("unknown"));
        assertNull(SocNames.friendlyName(""));
        assertEquals("骁龙 855", SocNames.friendlyNameFromText("Qualcomm Technologies, Inc SM8150"));
        assertEquals("高通", SocNames.vendorLabel("Qualcomm"));
        assertEquals("联发科", SocNames.vendorLabel("MediaTek"));
        assertEquals("", SocNames.vendorLabel("unknown"));
    }

    @Test
    public void temperatureFallsBackToBatterySensor() {
        MonitorSnapshot s = new MonitorSnapshot();
        s.batteryTempC = 37.8f;
        assertEquals(37.8f, s.displayTempC(), 0.001f);
        assertEquals("电池传感器", s.displayTempSource());

        s.cpuTempC = 44.2f;
        s.cpuTempAvailable = true;
        s.cpuTempSource = "CPU 传感器";
        assertEquals(44.2f, s.displayTempC(), 0.001f);
        assertEquals("CPU 传感器", s.displayTempSource());
    }

    @Test
    public void coreLoadFractionIsClamped() {
        MonitorSnapshot.CoreStat high = new MonitorSnapshot.CoreStat(0, 4.0f, 2.0f, 0.3f);
        MonitorSnapshot.CoreStat unknown = new MonitorSnapshot.CoreStat(1, 0f, 0f, 0f);
        assertEquals(1f, high.loadFraction(), 0.001f);
        assertEquals(0f, unknown.loadFraction(), 0.001f);
        assertTrue(new MonitorSnapshot.CoreStat(2, 1.5f, 3f, 0.3f).loadFraction() > 0.49f);
    }
}
