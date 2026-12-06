package vn.edu.ptit.smartcane.care;

import android.content.Context;
import android.content.SharedPreferences;

public class PrefsManager {
    private static final String PREF_NAME = "smartcane_care_prefs";
    private static final String KEY_SERVER_URL = "server_url";
    private static final String KEY_DEVICE_ID = "device_id";
    private static final String KEY_EMERGENCY_PHONE = "emergency_phone";
    private static final String KEY_ALARM_ENABLED = "alarm_enabled";
    private static final String KEY_TTS_ENABLED = "tts_enabled";

    private final SharedPreferences prefs;

    public PrefsManager(Context context) {
        this.prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public String getServerUrl() {
        return prefs.getString(KEY_SERVER_URL, "http://192.168.1.129:8081");
    }

    public String getDeviceId() {
        return prefs.getString(KEY_DEVICE_ID, "cane-01");
    }

    public String getEmergencyPhone() {
        return prefs.getString(KEY_EMERGENCY_PHONE, "115");
    }

    public boolean isAlarmEnabled() {
        return prefs.getBoolean(KEY_ALARM_ENABLED, true);
    }

    public boolean isTtsEnabled() {
        return prefs.getBoolean(KEY_TTS_ENABLED, true);
    }

    public void save(String url, String deviceId, String phone, boolean alarmEnabled, boolean ttsEnabled) {
        String cleanUrl = url == null ? "" : url.trim();
        while (cleanUrl.endsWith("/")) {
            cleanUrl = cleanUrl.substring(0, cleanUrl.length() - 1);
        }
        if (cleanUrl.isEmpty()) cleanUrl = "http://192.168.1.129:8081";

        String cleanDevice = (deviceId == null || deviceId.trim().isEmpty()) ? "cane-01" : deviceId.trim();
        String cleanPhone = (phone == null || phone.trim().isEmpty()) ? "115" : phone.trim();

        prefs.edit()
                .putString(KEY_SERVER_URL, cleanUrl)
                .putString(KEY_DEVICE_ID, cleanDevice)
                .putString(KEY_EMERGENCY_PHONE, cleanPhone)
                .putBoolean(KEY_ALARM_ENABLED, alarmEnabled)
                .putBoolean(KEY_TTS_ENABLED, ttsEnabled)
                .apply();
    }
}
