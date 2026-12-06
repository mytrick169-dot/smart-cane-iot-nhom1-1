package vn.edu.ptit.smartcane.care;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure Java analyzer for Nhom 1.1 smart features (zero firmware changes required):
 * - #9: Multi-Sensor Risk Fusion (0..100 score across 4 risk levels)
 * - #12: Pre-Trip Self-Check Diagnostics (7 hardware/connection checks)
 */
public class RiskAnalyzer {

    public enum RiskLevel {
        SAFE, CAUTION, HIGH, CRITICAL
    }

    public static class RiskResult {
        public final int score;
        public final RiskLevel level;
        public final String badgeText;
        public final String detailText;
        public final String ttsText;

        public RiskResult(int score, RiskLevel level, String badgeText, String detailText, String ttsText) {
            this.score = score;
            this.level = level;
            this.badgeText = badgeText;
            this.detailText = detailText;
            this.ttsText = ttsText;
        }
    }

    public static class SelfCheckResult {
        public final int passedCount;
        public final int totalCount;
        public final boolean readyToGo;
        public final String summaryHeader;
        public final String checklistText;

        public SelfCheckResult(int passedCount, int totalCount, boolean readyToGo,
                               String summaryHeader, String checklistText) {
            this.passedCount = passedCount;
            this.totalCount = totalCount;
            this.readyToGo = readyToGo;
            this.summaryHeader = summaryHeader;
            this.checklistText = checklistText;
        }
    }

    public static RiskResult evaluateRisk(
            Double frontCm,
            Double downCm,
            Double tiltDeg,
            boolean waterDetected,
            boolean darkOrLedOn,
            boolean sosActive,
            boolean fallAlertActive) {

        int score = 0;
        List<String> factors = new ArrayList<>();
        List<String> spoken = new ArrayList<>();

        if (sosActive || fallAlertActive) {
            score += 100;
            factors.add(sosActive ? "SOS khẩn cấp (+100)" : "Cảnh báo gậy đổ (+100)");
            spoken.add(sosActive ? "tín hiệu khẩn cấp SOS" : "gậy bị đổ");
        }
        if (frontCm != null && frontCm > 0 && frontCm < 50.0) {
            score += 30;
            factors.add(String.format(Locale.US, "Vật cản trước %.0fcm (+30)", frontCm));
            spoken.add("vật cản phía trước");
        }
        if (downCm != null && downCm > 25.0) {
            score += 35;
            factors.add(String.format(Locale.US, "Hố / bậc %.0fcm (+35)", downCm));
            spoken.add("hố sâu hoặc bậc thang");
        }
        if (waterDetected) {
            score += 25;
            factors.add("Đường có nước (+25)");
            spoken.add("vũng nước trên đường");
        }
        if (tiltDeg != null && tiltDeg >= 45.0) {
            score += 30;
            factors.add(String.format(Locale.US, "Gậy nghiêng %.0f° (+30)", tiltDeg));
            spoken.add("gậy đang nghiêng mạnh");
        }
        if (darkOrLedOn) {
            score += 15;
            factors.add("Trời tối / LED bật (+15)");
            spoken.add("môi trường trời tối");
        }

        if (score > 100) score = 100;

        RiskLevel level;
        String badge;
        if (score >= 80) {
            level = RiskLevel.CRITICAL;
            badge = "🔴 KHẨN CẤP (" + score + "/100)";
        } else if (score >= 50) {
            level = RiskLevel.HIGH;
            badge = "🟠 NGUY HIỂM CAO (" + score + "/100)";
        } else if (score >= 25) {
            level = RiskLevel.CAUTION;
            badge = "🟡 CẦN CHÚ Ý (" + score + "/100)";
        } else {
            level = RiskLevel.SAFE;
            badge = "🟢 AN TOÀN (" + score + "/100)";
        }

        String detail = factors.isEmpty()
                ? "Các cảm biến ổn định, chưa phát hiện yếu tố nguy hiểm."
                : "Yếu tố: " + join(factors, " • ");

        String tts = "";
        if (score >= 50 && !sosActive && !fallAlertActive) {
            tts = "Cảnh báo nguy hiểm đa cảm biến: " + join(spoken, ", ") + ". Vui lòng chú ý!";
        }

        return new RiskResult(score, level, badge, detail, tts);
    }

    public static SelfCheckResult runSelfCheck(boolean caneOnline, JSONObject lastTelemetry) {
        int passed = 0;
        final int total = 7;
        StringBuilder sb = new StringBuilder();

        // 1. MQTT / Online
        if (caneOnline) {
            passed++;
            sb.append("✅ 1. Kết nối ESP32 & MQTT: Trực tuyến\n");
        } else {
            sb.append("❌ 1. Kết nối ESP32 & MQTT: Ngoại tuyến / Chưa có dữ liệu\n");
        }

        boolean hasData = (lastTelemetry != null);

        // 2. HC-SR04 Front
        Double front = hasData ? optDouble(lastTelemetry, "distanceCm", "distance_cm") : null;
        if (front != null && front > 0) {
            passed++;
            sb.append(String.format(Locale.US, "✅ 2. HC-SR04 Trước (GPIO 25/26): Hoạt động (%.1f cm)\n", front));
        } else {
            sb.append("⚠️ 2. HC-SR04 Trước (GPIO 25/26): Chưa đo được (kiểm tra dây hoặc hướng đo)\n");
        }

        // 3. HC-SR04 Down
        Double down = hasData ? optDouble(lastTelemetry, "downDistanceCm", "distance_down_cm") : null;
        if (down != null && down > 0) {
            passed++;
            sb.append(String.format(Locale.US, "✅ 3. HC-SR04 Dưới (GPIO 18/19): Hoạt động (%.1f cm)\n", down));
        } else {
            sb.append("⚠️ 3. HC-SR04 Dưới (GPIO 18/19): Chưa đo được\n");
        }

        // 4. MPU6050
        Double tilt = hasData ? optDouble(lastTelemetry, "tiltAngle", "tilt_angle") : null;
        if (tilt != null) {
            passed++;
            sb.append(String.format(Locale.US, "✅ 4. MPU6050 Góc nghiêng (GPIO 21/22): OK (%.1f°)\n", tilt));
        } else {
            sb.append("❌ 4. MPU6050 (GPIO 21/22): Không phản hồi I2C\n");
        }

        // 5. Water Sensor
        int waterAdc = hasData ? lastTelemetry.optInt("waterAdc", lastTelemetry.optInt("water_adc", -1)) : -1;
        if (waterAdc >= 0) {
            passed++;
            sb.append("✅ 5. Cảm biến nước (GPIO 35): Hoạt động (ADC ").append(waterAdc).append(")\n");
        } else {
            sb.append("⚠️ 5. Cảm biến nước (GPIO 35): Chưa có giá trị ADC\n");
        }

        // 6. LDR & Night LED
        boolean hasLight = hasData && (lastTelemetry.has("lightLevel") || lastTelemetry.has("light_level")
                || lastTelemetry.has("ledOn") || lastTelemetry.has("led_on"));
        if (hasLight) {
            passed++;
            boolean ledOn = lastTelemetry.optBoolean("ledOn", lastTelemetry.optBoolean("led_on", false));
            sb.append("✅ 6. Quang trở LDR & LED (GPIO 34/32): OK (LED ")
              .append(ledOn ? "BẬT" : "TẮT").append(")\n");
        } else {
            sb.append("⚠️ 6. Quang trở LDR & LED (GPIO 34/32): Chưa có dữ liệu\n");
        }

        // 7. GPS NEO-6M
        boolean gpsValid = hasData && lastTelemetry.optBoolean("gpsValid", lastTelemetry.optBoolean("gps_valid", false));
        if (gpsValid) {
            passed++;
            sb.append("✅ 7. GPS NEO-6M (GPIO 16/17): Đã khóa vệ tinh (GPS FIX)");
        } else {
            sb.append("⚠️ 7. GPS NEO-6M (GPIO 16/17): Chưa có FIX (cần đưa ra ngoài trời)");
        }

        // Ready when online + core safety sensors (at least 5/7; GPS may need outdoor sky)
        boolean ready = caneOnline && passed >= 5;
        String header = ready
                ? String.format(Locale.US, "✅ GẬY SẴN SÀNG RA NGOÀI (%d/%d đạt)", passed, total)
                : String.format(Locale.US, "⚠️ CẦN KIỂM TRA THIẾT BỊ (%d/%d đạt)", passed, total);

        return new SelfCheckResult(passed, total, ready, header, sb.toString());
    }

    private static Double optDouble(JSONObject obj, String camel, String snake) {
        if (obj.has(camel) && !obj.isNull(camel)) return obj.optDouble(camel);
        if (obj.has(snake) && !obj.isNull(snake)) return obj.optDouble(snake);
        return null;
    }

    private static String join(List<String> items, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(items.get(i));
        }
        return sb.toString();
    }
}
