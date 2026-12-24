package com.pulse.monitor.monitor;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ConfigurationInfo;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.Locale;

/**
 * Best-effort GPU reader. The model name comes from an off-screen EGL context, while clock
 * and utilisation are read from common kernel nodes (Qualcomm KGSL, generic devfreq,
 * Mali/Samsung and MediaTek GED). Locked-down devices simply report model-only data.
 */
public final class GpuReader {

    private final Context appContext;

    private boolean initialized;
    private String name = "";
    private String vendor = "";
    private String subtitle = "";
    private String freqPath;
    private String maxFreqPath;
    private String loadPath;
    private String source = "";
    private long lastScanAt;

    public GpuReader(Context context) {
        appContext = context == null ? null : context.getApplicationContext();
    }

    public void read(MonitorSnapshot s) {
        long now = SystemClock.elapsedRealtime();
        if (!initialized) {
            initialize();
            initialized = true;
        } else if (freqPath == null && loadPath == null && now - lastScanAt > 30_000L) {
            discoverPaths();
        }

        s.gpuName = name;
        s.gpuVendor = vendor;
        s.gpuSubtitle = subtitle;
        s.gpuSource = source;

        if (freqPath != null) {
            float mhz = normalizeMhz(extractFirstLong(readFirstLine(freqPath), -1L));
            if (mhz >= 30f && mhz <= 5000f) s.gpuFreqMhz = mhz;
        }
        if (maxFreqPath != null) {
            float mhz = normalizeMhz(extractFirstLong(readFirstLine(maxFreqPath), -1L));
            if (mhz >= 30f && mhz <= 5000f) s.gpuMaxFreqMhz = mhz;
        }
        if (loadPath != null) {
            float load = parseLoadPercent(readFirstLine(loadPath));
            if (!Float.isNaN(load)) s.gpuLoadPercent = load;
        }
        if (s.gpuMaxFreqMhz > 0f && s.gpuFreqMhz > s.gpuMaxFreqMhz) {
            s.gpuFreqMhz = s.gpuMaxFreqMhz;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Model / API identity
    // ---------------------------------------------------------------------------------------------

    private void initialize() {
        String[] gl = queryGlStrings();
        String renderer = cleanRendererName(gl[0], gl[1]);
        String glVendor = clean(gl[1]);

        discoverPaths();

        if (renderer.isEmpty()) {
            renderer = cleanRendererName(readFirstLine(
                    new File("/sys/class/kgsl/kgsl-3d0/gpu_model").getPath()), glVendor);
        }
        if (renderer.isEmpty()) {
            renderer = cleanRendererName(readFirstLine(
                    new File("/sys/kernel/gpu/gpu_model").getPath()), glVendor);
        }

        name = renderer.isEmpty() ? "未知 GPU" : renderer;
        vendor = cleanVendor(glVendor, renderer);

        String glLabel = glEsLabel(queryGlEsVersion());
        if (!vendor.isEmpty() && !glLabel.isEmpty()) {
            subtitle = vendor + " · " + glLabel;
        } else if (!glLabel.isEmpty()) {
            subtitle = glLabel;
        } else if (!vendor.isEmpty()) {
            subtitle = vendor;
        } else {
            subtitle = "GPU 信息";
        }
    }

    private int queryGlEsVersion() {
        if (appContext == null) return 0;
        try {
            ActivityManager am = (ActivityManager) appContext.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ConfigurationInfo info = am.getDeviceConfigurationInfo();
                if (info != null) return info.reqGlEsVersion;
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static String[] queryGlStrings() {
        String[] out = new String[]{"", ""};
        EGLDisplay display = null;
        EGLContext context = null;
        EGLSurface surface = null;
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if (display == null || display == EGL14.EGL_NO_DISPLAY) return out;
            int[] version = new int[2];
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) return out;
            EGL14.eglBindAPI(EGL14.EGL_OPENGL_ES_API);

            int[] configAttribs = {
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_NONE
            };
            EGLConfig[] configs = new EGLConfig[1];
            int[] numConfig = new int[1];
            if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfig, 0)
                    || numConfig[0] <= 0) {
                return out;
            }

            int[] contextAttribs = {
                    EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                    EGL14.EGL_NONE
            };
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                    contextAttribs, 0);
            if (context == null || context == EGL14.EGL_NO_CONTEXT) return out;

            int[] surfaceAttribs = {
                    EGL14.EGL_WIDTH, 1,
                    EGL14.EGL_HEIGHT, 1,
                    EGL14.EGL_NONE
            };
            surface = EGL14.eglCreatePbufferSurface(display, configs[0], surfaceAttribs, 0);
            if (surface == null || surface == EGL14.EGL_NO_SURFACE) return out;
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return out;

            String renderer = GLES20.glGetString(GLES20.GL_RENDERER);
            String glVendor = GLES20.glGetString(GLES20.GL_VENDOR);
            out[0] = renderer == null ? "" : renderer;
            out[1] = glVendor == null ? "" : glVendor;

            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT);
        } catch (Throwable ignored) {
        } finally {
            try {
                if (display != null && display != EGL14.EGL_NO_DISPLAY) {
                    if (surface != null && surface != EGL14.EGL_NO_SURFACE) {
                        EGL14.eglDestroySurface(display, surface);
                    }
                    if (context != null && context != EGL14.EGL_NO_CONTEXT) {
                        EGL14.eglDestroyContext(display, context);
                    }
                    EGL14.eglTerminate(display);
                }
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------
    // Kernel node discovery
    // ---------------------------------------------------------------------------------------------

    private void discoverPaths() {
        lastScanAt = SystemClock.elapsedRealtime();
        freqPath = null;
        maxFreqPath = null;
        loadPath = null;
        source = "";

        // Qualcomm KGSL
        File kgsl = new File("/sys/class/kgsl/kgsl-3d0");
        if (kgsl.isDirectory()) {
            String cur = firstReadable(
                    new File(kgsl, "gpuclk"), new File(kgsl, "devfreq/cur_freq"));
            String max = firstReadable(
                    new File(kgsl, "max_gpuclk"), new File(kgsl, "devfreq/max_freq"));
            String load = firstReadable(
                    new File(kgsl, "gpu_busy_percentage"), new File(kgsl, "gpu_utilization"));
            if (cur != null || load != null) {
                freqPath = cur;
                maxFreqPath = max;
                loadPath = load;
                source = "内核 kgsl 接口";
                return;
            }
        }

        // Generic devfreq (Mali, Exynos, Tensor, many MediaTek kernels)
        File[] devfreqDirs = new File("/sys/class/devfreq").listFiles();
        if (devfreqDirs != null) {
            for (File dir : devfreqDirs) {
                if (!dir.isDirectory()) continue;
                String dn = dir.getName().toLowerCase(Locale.US);
                if (!(dn.contains("gpu") || dn.contains("kgsl") || dn.contains("mali")
                        || dn.contains("gpufreq") || dn.contains("g3d"))) {
                    continue;
                }
                String cur = firstReadable(new File(dir, "cur_freq"));
                String max = firstReadable(new File(dir, "max_freq"));
                String load = firstReadable(
                        new File(dir, "load"), new File(dir, "utilization"),
                        new File(dir, "gpu_load"));
                if (cur != null || load != null) {
                    freqPath = cur;
                    maxFreqPath = max;
                    loadPath = load;
                    source = "内核 devfreq 接口";
                    return;
                }
            }
        }

        // Samsung / Mali generic GPU nodes
        String cur = firstReadable(
                new File("/sys/kernel/gpu/gpu_freq"),
                new File("/sys/devices/platform/soc/soc:gpu/gpu_freq"));
        String max = firstReadable(new File("/sys/kernel/gpu/gpu_max_freq"));
        String load = firstReadable(new File("/sys/kernel/gpu/gpu_busy"));
        if (cur != null || load != null) {
            freqPath = cur;
            maxFreqPath = max;
            loadPath = load;
            source = "内核 GPU 接口";
            return;
        }

        // MediaTek GED
        String mtkLoad = firstReadable(
                new File("/sys/module/ged/parameters/gpu_loading"),
                new File("/sys/module/ged/parameters/gpu_utilization"));
        String mtkCur = firstReadable(
                new File("/proc/gpufreq/gpufreq_opp_freq"),
                new File("/sys/module/ged/parameters/gpu_freq"));
        if (mtkLoad != null || mtkCur != null) {
            freqPath = mtkCur;
            maxFreqPath = null;
            loadPath = mtkLoad;
            source = "联发科 GPU 接口";
            return;
        }

        source = "系统未开放读取";
    }

    private static String firstReadable(File... candidates) {
        if (candidates == null) return null;
        for (File f : candidates) {
            if (f == null) continue;
            String line = readFirstLine(f.getPath());
            if (line != null && !line.isEmpty()) return f.getPath();
        }
        return null;
    }

    // ---------------------------------------------------------------------------------------------
    // Pure helpers (also covered by local unit tests)
    // ---------------------------------------------------------------------------------------------

    static float normalizeMhz(long raw) {
        if (raw <= 0L) return 0f;
        if (raw > 10_000_000L) return raw / 1_000_000f;
        if (raw > 10_000L) return raw / 1_000f;
        return raw;
    }

    static float parseLoadPercent(String raw) {
        if (raw == null) return Float.NaN;
        String t = raw.trim();
        if (t.isEmpty()) return Float.NaN;
        int at = t.indexOf('@');
        if (at >= 0) t = t.substring(0, at);
        int pct = t.indexOf('%');
        if (pct >= 0) t = t.substring(0, pct);
        int start = -1;
        int end = -1;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if ((c >= '0' && c <= '9') || c == '.') {
                if (start < 0) start = i;
                end = i + 1;
            } else if (start >= 0) {
                break;
            }
        }
        if (start < 0) return Float.NaN;
        try {
            float value = Float.parseFloat(t.substring(start, end));
            if (Float.isNaN(value) || value < 0f || value > 100f) return Float.NaN;
            return value;
        } catch (Exception e) {
            return Float.NaN;
        }
    }

    static String cleanRendererName(String renderer, String glVendor) {
        String r = clean(renderer);
        if (r.isEmpty()) return "";
        r = r.replace("(TM)", "").replace("(R)", "")
                .replace("(tm)", "").replace("(r)", "")
                .replaceAll("\\s+", " ").trim();
        if (r.toLowerCase(Locale.US).startsWith("adreno")) {
            r = "Adreno" + r.substring("Adreno".length());
        }
        return r;
    }

    static String cleanVendor(String rawVendor, String renderer) {
        String v = clean(rawVendor);
        String lower = v.toLowerCase(Locale.US);
        if (lower.contains("qualcomm")) return "Qualcomm";
        if (lower.equals("arm") || lower.contains("arm ltd") || lower.contains("arm limited")) {
            return "ARM";
        }
        if (lower.contains("imagination")) return "Imagination";
        if (!v.isEmpty()) return v;
        String r = renderer == null ? "" : renderer.toLowerCase(Locale.US);
        if (r.contains("adreno")) return "Qualcomm";
        if (r.contains("mali")) return "ARM";
        if (r.contains("powervr")) return "Imagination";
        if (r.contains("xclipse")) return "Samsung";
        return "";
    }

    static String glEsLabel(int version) {
        if (version <= 0) return "";
        int major = (version >> 16) & 0xFFFF;
        int minor = version & 0xFFFF;
        if (major <= 0) return "";
        return "OpenGL ES " + major + "." + minor;
    }

    static long extractFirstLong(String raw, long fallback) {
        if (raw == null) return fallback;
        int start = -1;
        int end = -1;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= '0' && c <= '9') {
                if (start < 0) start = i;
                end = i + 1;
            } else if (start >= 0) {
                break;
            }
        }
        if (start < 0) return fallback;
        try {
            return Long.parseLong(raw.substring(start, end));
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String readFirstLine(String path) {
        if (path == null) return null;
        try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
            String line = reader.readLine();
            return line == null ? null : line.trim();
        } catch (Throwable e) {
            return null;
        }
    }

    private static String clean(String value) {
        if (value == null) return "";
        String v = value.trim();
        if (v.isEmpty() || "unknown".equalsIgnoreCase(v)) return "";
        return v;
    }
}
