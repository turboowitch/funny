package com.pulse.monitor.monitor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MemoryGpuTest {

    @Test
    public void parsesProcMemInfoUsingMemAvailable() {
        String sample = ""
                + "MemTotal:        8192000 kB\n"
                + "MemFree:          512000 kB\n"
                + "MemAvailable:    4194304 kB\n"
                + "Buffers:           65536 kB\n"
                + "Cached:          2200000 kB\n"
                + "SwapCached:            0 kB\n"
                + "SReclaimable:     200000 kB\n"
                + "Shmem:            150000 kB\n"
                + "SwapTotal:       3145728 kB\n"
                + "SwapFree:        1572864 kB\n";
        long[] mem = SystemMonitor.parseMemInfo(sample);
        assertNotNull(mem);
        assertEquals(8192000L * 1024L, mem[0]);
        assertEquals(4194304L * 1024L, mem[1]);
        assertEquals(512000L * 1024L, mem[2]);
        assertEquals((2200000L + 200000L - 150000L) * 1024L, mem[3]);
        assertEquals(3145728L * 1024L, mem[4]);
        assertEquals(1572864L * 1024L, mem[5]);

        long used = mem[0] - mem[1];
        float usage = used * 100f / mem[0];
        assertEquals(48.8f, usage, 0.1f);
    }

    @Test
    public void fallsBackToReclaimableCacheWhenMemAvailableIsMissing() {
        String sample = ""
                + "MemTotal:        4194304 kB\n"
                + "MemFree:         1048576 kB\n"
                + "Buffers:           65536 kB\n"
                + "Cached:          1572864 kB\n"
                + "SReclaimable:     131072 kB\n"
                + "Shmem:             65536 kB\n"
                + "SwapTotal:             0 kB\n"
                + "SwapFree:              0 kB\n";
        long[] mem = SystemMonitor.parseMemInfo(sample);
        assertNotNull(mem);
        long expectedAvailKb = 1048576L + 65536L + 1572864L + 131072L - 65536L;
        assertEquals(expectedAvailKb * 1024L, mem[1]);
        assertEquals((1572864L + 131072L - 65536L) * 1024L, mem[3]);
        long used = mem[0] - mem[1];
        assertEquals(34.4f, used * 100f / mem[0], 0.1f);
    }

    @Test
    public void handlesMissingOrClampedMemInfo() {
        assertNull(SystemMonitor.parseMemInfo(""));
        assertNull(SystemMonitor.parseMemInfo("MemFree: 1024 kB\n"));
        long[] capped = SystemMonitor.parseMemInfo(
                "MemTotal: 1000 kB\nMemAvailable: 5000 kB\n");
        assertNotNull(capped);
        assertEquals(capped[0], capped[1]);
        assertEquals(0L, capped[0] - capped[1]);
    }

    @Test
    public void normalizesGpuClockUnits() {
        assertEquals(680f, GpuReader.normalizeMhz(680_000_000L), 0.01f);
        assertEquals(680f, GpuReader.normalizeMhz(680_000L), 0.01f);
        assertEquals(680f, GpuReader.normalizeMhz(680L), 0.01f);
        assertEquals(886f, GpuReader.normalizeMhz(886_000_000L), 0.01f);
        assertEquals(0f, GpuReader.normalizeMhz(0L), 0.01f);
        assertEquals(0f, GpuReader.normalizeMhz(-1L), 0.01f);
    }

    @Test
    public void parsesGpuLoadFormats() {
        assertEquals(34f, GpuReader.parseLoadPercent("34 %"), 0.01f);
        assertEquals(45f, GpuReader.parseLoadPercent("45@600000000"), 0.01f);
        assertEquals(0f, GpuReader.parseLoadPercent("0"), 0.01f);
        assertEquals(100f, GpuReader.parseLoadPercent("100%"), 0.01f);
        assertEquals(27f, GpuReader.parseLoadPercent("gpu_loading: 27"), 0.01f);
        assertTrue(Float.isNaN(GpuReader.parseLoadPercent("101")));
        assertTrue(Float.isNaN(GpuReader.parseLoadPercent("")));
        assertTrue(Float.isNaN(GpuReader.parseLoadPercent(null)));
        assertTrue(Float.isNaN(GpuReader.parseLoadPercent("n/a")));
    }

    @Test
    public void cleansRendererNamesAndVendors() {
        assertEquals("Adreno 740", GpuReader.cleanRendererName("Adreno (TM) 740", "Qualcomm"));
        assertEquals("Mali-G715-Immortalis MC11",
                GpuReader.cleanRendererName("Mali-G715-Immortalis MC11", "ARM"));
        assertEquals("", GpuReader.cleanRendererName("unknown", ""));
        assertEquals("Qualcomm", GpuReader.cleanVendor("Qualcomm", ""));
        assertEquals("ARM", GpuReader.cleanVendor("ARM", ""));
        assertEquals("Qualcomm", GpuReader.cleanVendor("", "Adreno 740"));
        assertEquals("Imagination", GpuReader.cleanVendor("", "PowerVR Rogue GE8320"));
        assertEquals("OpenGL ES 3.2", GpuReader.glEsLabel(0x00030002));
        assertEquals("", GpuReader.glEsLabel(0));
    }

    @Test
    public void extractsFirstIntegerFromSysfsText() {
        assertEquals(680_000_000L,
                GpuReader.extractFirstLong("gpuclk: 680000000\n", -1L));
        assertEquals(886_000_000L,
                GpuReader.extractFirstLong("current_freq: 886000000", -1L));
        assertEquals(-1L, GpuReader.extractFirstLong("not available", -1L));
        assertEquals(-1L, GpuReader.extractFirstLong(null, -1L));
    }
}
