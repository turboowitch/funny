package com.pulse.monitor.monitor;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Maps raw SoC identifiers reported by the platform to readable names. */
public final class SocNames {

    private static final Map<String, String> SOC_NAMES = new HashMap<>();
    private static final Map<String, String> VENDORS = new HashMap<>();

    static {
        SOC_NAMES.put("SM8750", "骁龙 8 Elite");
        SOC_NAMES.put("SM8650", "骁龙 8 Gen 3");
        SOC_NAMES.put("SM8550", "骁龙 8 Gen 2");
        SOC_NAMES.put("SM8475", "骁龙 8+ Gen 1");
        SOC_NAMES.put("SM8450", "骁龙 8 Gen 1");
        SOC_NAMES.put("SM8350", "骁龙 888");
        SOC_NAMES.put("SM8250", "骁龙 870");
        SOC_NAMES.put("SM8150", "骁龙 855");
        SOC_NAMES.put("SM7675", "骁龙 7+ Gen 3");
        SOC_NAMES.put("SM7550", "骁龙 7 Gen 3");
        SOC_NAMES.put("SM7475", "骁龙 7+ Gen 2");
        SOC_NAMES.put("SM7325", "骁龙 778G");
        SOC_NAMES.put("SM6375", "骁龙 695");
        SOC_NAMES.put("SM6450", "骁龙 6 Gen 1");
        SOC_NAMES.put("SM6225", "骁龙 680");
        SOC_NAMES.put("SM6115", "骁龙 662");
        SOC_NAMES.put("SM4350", "骁龙 480");
        SOC_NAMES.put("SM4250", "骁龙 460");
        SOC_NAMES.put("MT6989", "天玑 9300");
        SOC_NAMES.put("MT6985", "天玑 9200");
        SOC_NAMES.put("MT6983", "天玑 9000");
        SOC_NAMES.put("MT6897", "天玑 8200");
        SOC_NAMES.put("MT6895", "天玑 8100");
        SOC_NAMES.put("MT6893", "天玑 1200");
        SOC_NAMES.put("MT6891", "天玑 1100");
        SOC_NAMES.put("MT6877", "天玑 900");
        SOC_NAMES.put("MT6833", "天玑 700");
        SOC_NAMES.put("SM8850", "骁龙 8 Elite Gen 5");
        SOC_NAMES.put("S5E9925", "Exynos 2200");
        SOC_NAMES.put("S5E9945", "Exynos 2400");
        SOC_NAMES.put("ZUMA", "Google Tensor G3");
        SOC_NAMES.put("ZOE", "Google Tensor G4");

        VENDORS.put("QUALCOMM", "高通");
        VENDORS.put("QTI", "高通");
        VENDORS.put("MEDIATEK", "联发科");
        VENDORS.put("MTK", "联发科");
        VENDORS.put("SAMSUNG", "三星");
        VENDORS.put("GOOGLE", "Google");
        VENDORS.put("UNISOC", "紫光展锐");
        VENDORS.put("SPREADTRUM", "紫光展锐");
        VENDORS.put("HISILICON", "海思");
        VENDORS.put("HI SILICON", "海思");
        VENDORS.put("NVIDIA", "NVIDIA");
        VENDORS.put("INTEL", "英特尔");
        VENDORS.put("ARM", "ARM");
        VENDORS.put("ROCKCHIP", "瑞芯微");
        VENDORS.put("AMLOGIC", "晶晨");
    }

    private SocNames() {
    }

    public static String friendlyName(String rawModel) {
        if (rawModel == null) return null;
        String key = rawModel.trim().toUpperCase(Locale.US);
        if (key.isEmpty() || "UNKNOWN".equals(key)) return null;
        String direct = SOC_NAMES.get(key);
        if (direct != null) return direct;
        int dash = key.indexOf('-');
        if (dash > 0) {
            String base = key.substring(0, dash);
            return SOC_NAMES.get(base);
        }
        return null;
    }

    /** Finds a known SoC code inside a longer string such as a /proc/cpuinfo "Hardware" line. */
    public static String friendlyNameFromText(String text) {
        if (text == null || text.isEmpty()) return null;
        String upper = text.toUpperCase(Locale.US);
        String best = null;
        int bestLen = 0;
        for (Map.Entry<String, String> entry : SOC_NAMES.entrySet()) {
            String key = entry.getKey();
            if (key.length() <= bestLen) continue;
            if (upper.matches(".*(^|[^A-Z0-9])" + key + "([^A-Z0-9]|$).*")) {
                best = entry.getValue();
                bestLen = key.length();
            }
        }
        return best;
    }

    public static String vendorLabel(String rawVendor) {
        if (rawVendor == null) return "";
        String trimmed = rawVendor.trim();
        if (trimmed.isEmpty() || "UNKNOWN".equalsIgnoreCase(trimmed)) return "";
        String mapped = VENDORS.get(trimmed.toUpperCase(Locale.US));
        return mapped != null ? mapped : trimmed;
    }
}
