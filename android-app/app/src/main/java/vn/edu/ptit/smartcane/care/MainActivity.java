package vn.edu.ptit.smartcane.care;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_NOTIF_PERM = 2001;

    private PrefsManager prefs;
    private ApiClient api;
    private AlertHelper alertHelper;

    // Header & Banner
    private TextView tvDeviceBadge, tvConnectionStatus;
    private LinearLayout bannerEmergency;
    private TextView tvEmergencyTitle, tvEmergencyDesc;

    // Tabs
    private View tabMonitor, tabStats, tabSettings;

    // Monitor Views
    private TextView tvFrontDist, tvFrontState, tvDownDist, tvDownState;
    private TextView tvTiltAngle, tvSafetyState, tvMotorState;
    private TextView tvWaterState, tvWaterAdc, tvLightState, tvLedState;
    private TextView tvGpsCoords, tvLastUpdated;
    private MaterialButton btnOpenMaps;

    // Stats Views
    private TextView tvStatFront, tvStatDown, tvStatWater, tvStatEmergency, tvStatExtra;
    private LinearLayout layoutIncidentsList;

    // Settings Views
    private EditText etServerUrl, etDeviceId, etEmergencyPhone;
    private SwitchMaterial swAlarm, swTts;

    // Live State
    private boolean demoMode = false;
    private boolean sosActive = false;
    private boolean fallAlertActive = false;
    private boolean fallWarningActive = false;
    private long fallWarningRemainingMs = 0L;
    private Double lastLat = null;
    private Double lastLng = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = new PrefsManager(this);
        api = new ApiClient();
        alertHelper = new AlertHelper(this);

        bindViews();
        requestNotificationPermissionIfNeeded();
        loadSettingsIntoForm();
        setupListeners();
        connectLive();
    }

    private void bindViews() {
        tvDeviceBadge = findViewById(R.id.tvDeviceBadge);
        tvConnectionStatus = findViewById(R.id.tvConnectionStatus);
        bannerEmergency = findViewById(R.id.bannerEmergency);
        tvEmergencyTitle = findViewById(R.id.tvEmergencyTitle);
        tvEmergencyDesc = findViewById(R.id.tvEmergencyDesc);

        tabMonitor = findViewById(R.id.tabMonitor);
        tabStats = findViewById(R.id.tabStats);
        tabSettings = findViewById(R.id.tabSettings);

        tvFrontDist = findViewById(R.id.tvFrontDist);
        tvFrontState = findViewById(R.id.tvFrontState);
        tvDownDist = findViewById(R.id.tvDownDist);
        tvDownState = findViewById(R.id.tvDownState);
        tvTiltAngle = findViewById(R.id.tvTiltAngle);
        tvSafetyState = findViewById(R.id.tvSafetyState);
        tvMotorState = findViewById(R.id.tvMotorState);
        tvWaterState = findViewById(R.id.tvWaterState);
        tvWaterAdc = findViewById(R.id.tvWaterAdc);
        tvLightState = findViewById(R.id.tvLightState);
        tvLedState = findViewById(R.id.tvLedState);
        tvGpsCoords = findViewById(R.id.tvGpsCoords);
        tvLastUpdated = findViewById(R.id.tvLastUpdated);
        btnOpenMaps = findViewById(R.id.btnOpenMaps);

        tvStatFront = findViewById(R.id.tvStatFront);
        tvStatDown = findViewById(R.id.tvStatDown);
        tvStatWater = findViewById(R.id.tvStatWater);
        tvStatEmergency = findViewById(R.id.tvStatEmergency);
        tvStatExtra = findViewById(R.id.tvStatExtra);
        layoutIncidentsList = findViewById(R.id.layoutIncidentsList);

        etServerUrl = findViewById(R.id.etServerUrl);
        etDeviceId = findViewById(R.id.etDeviceId);
        etEmergencyPhone = findViewById(R.id.etEmergencyPhone);
        swAlarm = findViewById(R.id.swAlarm);
        swTts = findViewById(R.id.swTts);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                    this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF_PERM);
        }
    }

    private void loadSettingsIntoForm() {
        etServerUrl.setText(prefs.getServerUrl());
        etDeviceId.setText(prefs.getDeviceId());
        etEmergencyPhone.setText(prefs.getEmergencyPhone());
        swAlarm.setChecked(prefs.isAlarmEnabled());
        swTts.setChecked(prefs.isTtsEnabled());
        tvDeviceBadge.setText("Nhóm 1.1 • " + prefs.getDeviceId());
    }

    private void setupListeners() {
        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            tabMonitor.setVisibility(id == R.id.nav_monitor ? View.VISIBLE : View.GONE);
            tabStats.setVisibility(id == R.id.nav_stats ? View.VISIBLE : View.GONE);
            tabSettings.setVisibility(id == R.id.nav_settings ? View.VISIBLE : View.GONE);
            if (id == R.id.nav_stats && !demoMode) {
                loadStatsAndIncidents();
            }
            return true;
        });

        View.OnClickListener cancelAction = v -> handleCancelSos();
        findViewById(R.id.btnBannerCancelSos).setOnClickListener(cancelAction);
        findViewById(R.id.btnQuickCancelSos).setOnClickListener(cancelAction);

        View.OnClickListener callAction = v -> dialEmergencyPhone();
        findViewById(R.id.btnBannerCall).setOnClickListener(callAction);
        findViewById(R.id.btnQuickCall).setOnClickListener(callAction);

        btnOpenMaps.setOnClickListener(v -> {
            if (lastLat != null && lastLng != null) {
                openGoogleMaps(lastLat, lastLng);
            } else {
                Toast.makeText(this, "Chưa có tọa độ GPS FIX từ gậy.", Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.btnRefreshStats).setOnClickListener(v -> {
            if (demoMode) {
                applyDemoStats();
            } else {
                loadStatsAndIncidents();
            }
        });

        findViewById(R.id.btnSaveConnect).setOnClickListener(v -> {
            prefs.save(
                    etServerUrl.getText().toString(),
                    etDeviceId.getText().toString(),
                    etEmergencyPhone.getText().toString(),
                    swAlarm.isChecked(),
                    swTts.isChecked()
            );
            demoMode = false;
            tvDeviceBadge.setText("Nhóm 1.1 • " + prefs.getDeviceId());
            Toast.makeText(this, "Đã lưu cấu hình, đang kết nối LIVE...", Toast.LENGTH_SHORT).show();
            connectLive();
            bottomNav.setSelectedItemId(R.id.nav_monitor);
        });

        findViewById(R.id.btnDemoNormal).setOnClickListener(v -> {
            activateDemo(false);
            bottomNav.setSelectedItemId(R.id.nav_monitor);
        });

        findViewById(R.id.btnDemoSos).setOnClickListener(v -> {
            activateDemo(true);
            bottomNav.setSelectedItemId(R.id.nav_monitor);
        });
    }

    private void connectLive() {
        String url = prefs.getServerUrl();
        String deviceId = prefs.getDeviceId();
        tvConnectionStatus.setText("🟡 Đang kết nối " + url + " ...");
        tvConnectionStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warn));

        api.fetchStatus(url, deviceId, new ApiClient.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject statusJson) {
                boolean online = statusJson.optBoolean("online", false);
                runOnUiThread(() -> updateConnectionBanner(true, online));
            }

            @Override
            public void onError(String err) {
                runOnUiThread(() -> {
                    tvConnectionStatus.setText("🔴 Chưa nối được " + url + " (" + err + ") — Vào Cài đặt để đổi IP hoặc thử Demo");
                    tvConnectionStatus.setTextColor(ContextCompat.getColor(MainActivity.this, R.color.status_danger));
                });
            }
        });

        api.fetchLatestTelemetry(url, deviceId, new ApiClient.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject data) {
                runOnUiThread(() -> renderTelemetry(data));
            }

            @Override
            public void onError(String err) {
            }
        });

        loadStatsAndIncidents();

        api.startSseStream(url, deviceId, new ApiClient.StreamListener() {
            @Override
            public void onConnected() {
                runOnUiThread(() -> updateConnectionBanner(true, true));
            }

            @Override
            public void onStatus(JSONObject json) {
                boolean online = json.optBoolean("online", false);
                runOnUiThread(() -> updateConnectionBanner(true, online));
            }

            @Override
            public void onTelemetry(JSONObject json) {
                runOnUiThread(() -> {
                    updateConnectionBanner(true, true);
                    renderTelemetry(json);
                });
            }

            @Override
            public void onIncident(JSONObject json) {
                runOnUiThread(() -> handleIncidentEvent(json));
            }

            @Override
            public void onDisconnected(String reason) {
                runOnUiThread(() -> {
                    if (!demoMode) {
                        tvConnectionStatus.setText("🟡 Mất kết nối SSE (" + reason + ") — đang tự thử lại...");
                        tvConnectionStatus.setTextColor(ContextCompat.getColor(MainActivity.this, R.color.status_warn));
                    }
                });
            }
        });
    }

    private void updateConnectionBanner(boolean serverUp, boolean caneOnline) {
        if (demoMode) {
            tvConnectionStatus.setText("🎮 CHẾ ĐỘ DEMO OFFLINE (Dữ liệu mô phỏng)");
            tvConnectionStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warn));
            return;
        }
        if (serverUp && caneOnline) {
            tvConnectionStatus.setText("🟢 TRỰC TUYẾN (LIVE SSE) • " + prefs.getServerUrl());
            tvConnectionStatus.setTextColor(ContextCompat.getColor(this, R.color.status_safe));
        } else if (serverUp) {
            tvConnectionStatus.setText("🟡 Đã nối Backend • Gậy ESP32 đang ngoại tuyến");
            tvConnectionStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warn));
        }
    }

    private void renderTelemetry(JSONObject json) {
        if (json == null) return;

        // 1. HC-SR04 Front
        Double front = readOptDouble(json, "distanceCm", "distance_cm");
        if (front != null && front > 0) {
            tvFrontDist.setText(String.format(Locale.US, "%.1f cm", front));
            boolean danger = front < 50.0;
            tvFrontState.setText(danger ? "⚠️ VẬT CẢN GẦN (< 50cm)" : "✓ AN TOÀN");
            tvFrontState.setTextColor(ContextCompat.getColor(this, danger ? R.color.status_danger : R.color.status_safe));
        } else {
            tvFrontDist.setText("-- cm");
            tvFrontState.setText("Không có vật cản gần");
            tvFrontState.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
        }

        // 2. HC-SR04 Down
        Double down = readOptDouble(json, "downDistanceCm", "distance_down_cm");
        if (down != null && down > 0) {
            tvDownDist.setText(String.format(Locale.US, "%.1f cm", down));
            boolean hazard = down > 25.0;
            tvDownState.setText(hazard ? "⚠️ CẢNH BÁO HỐ / BẬC (> 25cm)" : "✓ MẶT ĐẤT ỔN ĐỊNH");
            tvDownState.setTextColor(ContextCompat.getColor(this, hazard ? R.color.status_danger : R.color.status_safe));
        } else {
            tvDownDist.setText("-- cm");
            tvDownState.setText("Chờ cảm biến dưới");
            tvDownState.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
        }

        // 3. MPU6050 Tilt, Fall Warning & Motor
        Double tilt = readOptDouble(json, "tiltAngle", "tilt_angle");
        tvTiltAngle.setText(tilt != null ? String.format(Locale.US, "%.1f°", tilt) : "--°");

        boolean motorOn = readOptBool(json, "motorOn", "motor_on");
        tvMotorState.setText(motorOn ? "📳 Motor rung (GPIO 27): ĐANG RUNG" : "📳 Motor rung (GPIO 27): TẮT");
        tvMotorState.setTextColor(ContextCompat.getColor(this, motorOn ? R.color.status_warn : R.color.text_muted));

        fallWarningActive = readOptBool(json, "fallWarning", "fall_warning");
        fallWarningRemainingMs = json.optLong("fallWarningRemainingMs", json.optLong("fall_warning_remaining_ms", 0L));
        boolean incomingSos = readOptBool(json, "sosActive", "sos_active");
        if (incomingSos && !sosActive) {
            sosActive = true;
            alertHelper.triggerEmergencyAlert(
                    "🚨 CẢNH BÁO SOS KHẨN CẤP",
                    "Gậy thông minh đang phát tín hiệu SOS khẩn cấp. Vui lòng kiểm tra ngay!",
                    prefs.isAlarmEnabled(),
                    prefs.isTtsEnabled()
            );
        } else if (!incomingSos) {
            sosActive = false;
        }
        updateEmergencyUi();

        // 4. Water & Light LDR / LED
        boolean wet = readOptBool(json, "waterDetected", "water_detected");
        int waterAdc = json.optInt("waterAdc", json.optInt("water_adc", -1));
        tvWaterState.setText(wet ? "🌊 PHÁT HIỆN NƯỚC!" : "KHÔ RÁO");
        tvWaterState.setTextColor(ContextCompat.getColor(this, wet ? R.color.accent_cyan : R.color.status_safe));
        tvWaterAdc.setText(waterAdc >= 0 ? "ADC: " + waterAdc + " / 4095" : "ADC: --");

        boolean ledOn = readOptBool(json, "ledOn", "led_on");
        int lightLevel = json.optInt("lightLevel", json.optInt("light_level", 0));
        boolean dark = (lightLevel == 1) || ledOn;
        tvLightState.setText(dark ? "🌙 TRỜI TỐI (1)" : "☀️ TRỜI SÁNG (0)");
        tvLedState.setText(ledOn ? "💡 LED ban đêm: ĐANG BẬT" : "💡 LED ban đêm: TẮT");
        tvLedState.setTextColor(ContextCompat.getColor(this, ledOn ? R.color.status_warn : R.color.text_muted));

        // 5. GPS NEO-6M
        boolean gpsValid = readOptBool(json, "gpsValid", "gps_valid");
        Double lat = readOptDouble(json, "latitude", "latitude");
        Double lng = readOptDouble(json, "longitude", "longitude");
        if (gpsValid && lat != null && lng != null) {
            lastLat = lat;
            lastLng = lng;
            tvGpsCoords.setText(String.format(Locale.US, "📍 GPS FIX: %.6f, %.6f", lat, lng));
            tvGpsCoords.setTextColor(ContextCompat.getColor(this, R.color.status_safe));
            btnOpenMaps.setEnabled(true);
        } else {
            tvGpsCoords.setText("GPS: CHƯA CÓ TÍN HIỆU FIX (cần ra ngoài trời)");
            tvGpsCoords.setTextColor(ContextCompat.getColor(this, R.color.status_warn));
        }

        String nowStr = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        tvLastUpdated.setText("Cập nhật lúc: " + nowStr);
    }

    private void handleIncidentEvent(JSONObject inc) {
        String type = inc.optString("type", "");
        Double lat = readOptDouble(inc, "latitude", "latitude");
        Double lng = readOptDouble(inc, "longitude", "longitude");
        if (readOptBool(inc, "gpsValid", "gps_valid") && lat != null && lng != null) {
            lastLat = lat;
            lastLng = lng;
        }

        if ("SOS".equals(type)) {
            sosActive = true;
            fallAlertActive = false;
            alertHelper.triggerEmergencyAlert(
                    "🚨 CẢNH BÁO SOS KHẨN CẤP",
                    "Người sử dụng vừa nhấn nút SOS trên gậy thông minh. Hãy kiểm tra và hỗ trợ ngay!",
                    prefs.isAlarmEnabled(),
                    prefs.isTtsEnabled()
            );
        } else if ("CANE_FALL_ALERT".equals(type)) {
            fallAlertActive = true;
            alertHelper.triggerEmergencyAlert(
                    "⚠️ CẢNH BÁO GẬY ĐỔ",
                    "Gậy thông minh bị nghiêng quá 70 độ trong 10 giây. Vui lòng kiểm tra người sử dụng!",
                    prefs.isAlarmEnabled(),
                    prefs.isTtsEnabled()
            );
        } else if ("CANCEL".equals(type)) {
            sosActive = false;
            fallAlertActive = false;
            fallWarningActive = false;
            alertHelper.stopAlarm();
            Toast.makeText(this, "Đã hủy cảnh báo SOS.", Toast.LENGTH_SHORT).show();
        }
        updateEmergencyUi();
        if (!demoMode) loadStatsAndIncidents();
    }

    private void updateEmergencyUi() {
        if (sosActive) {
            bannerEmergency.setVisibility(View.VISIBLE);
            bannerEmergency.setBackgroundColor(ContextCompat.getColor(this, R.color.danger_dark));
            tvEmergencyTitle.setText("🚨 CẢNH BÁO SOS KHẨN CẤP!");
            tvEmergencyDesc.setText("Còi và motor rung trên gậy đang hú liên tục. Bấm Tắt còi hoặc Gọi khẩn cấp!");
            tvSafetyState.setText("🚨 KHẨN CẤP: SOS ĐANG KÍCH HOẠT");
            tvSafetyState.setTextColor(ContextCompat.getColor(this, R.color.status_danger));
        } else if (fallAlertActive) {
            bannerEmergency.setVisibility(View.VISIBLE);
            bannerEmergency.setBackgroundColor(ContextCompat.getColor(this, R.color.danger_dark));
            tvEmergencyTitle.setText("⚠️ CẢNH BÁO: NGHI NGỜ GẬY BỊ ĐỔ!");
            tvEmergencyDesc.setText("Gậy nghiêng >= 70° quá 10 giây. Hãy kiểm tra hoặc gọi ngay!");
            tvSafetyState.setText("⚠️ BÁO ĐỘNG GẬY ĐỔ");
            tvSafetyState.setTextColor(ContextCompat.getColor(this, R.color.status_danger));
        } else if (fallWarningActive) {
            bannerEmergency.setVisibility(View.VISIBLE);
            bannerEmergency.setBackgroundColor(ContextCompat.getColor(this, R.color.status_warn));
            long sec = Math.max(1, (fallWarningRemainingMs + 999) / 1000);
            tvEmergencyTitle.setText("⚠️ CẢNH BÁO NGHIÊNG GẬY (" + sec + "s)");
            tvEmergencyDesc.setText("Dựng thẳng gậy để hủy, nếu không sẽ tự nâng cấp thành SOS.");
            tvSafetyState.setText("⚠️ GẬY ĐANG NGHIÊNG — Đếm ngược " + sec + "s");
            tvSafetyState.setTextColor(ContextCompat.getColor(this, R.color.status_warn));
        } else {
            bannerEmergency.setVisibility(View.GONE);
            tvSafetyState.setText("✓ TRẠNG THÁI: BÌNH THƯỜNG");
            tvSafetyState.setTextColor(ContextCompat.getColor(this, R.color.status_safe));
        }
    }

    private void handleCancelSos() {
        alertHelper.stopAlarm();
        if (demoMode) {
            sosActive = false;
            fallAlertActive = false;
            fallWarningActive = false;
            updateEmergencyUi();
            Toast.makeText(this, "Đã tắt báo động SOS (Demo).", Toast.LENGTH_SHORT).show();
            return;
        }
        api.sendCancelSos(prefs.getServerUrl(), prefs.getDeviceId(), new ApiClient.Callback<Boolean>() {
            @Override
            public void onSuccess(Boolean ok) {
                runOnUiThread(() -> {
                    sosActive = false;
                    fallAlertActive = false;
                    fallWarningActive = false;
                    updateEmergencyUi();
                    Toast.makeText(MainActivity.this, "✓ Đã gửi lệnh CANCEL_SOS xuống gậy!", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onError(String err) {
                runOnUiThread(() -> Toast.makeText(
                        MainActivity.this, "Lỗi gửi CANCEL_SOS: " + err, Toast.LENGTH_LONG).show());
            }
        });
    }

    private void dialEmergencyPhone() {
        String phone = prefs.getEmergencyPhone();
        Intent intent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone));
        startActivity(intent);
    }

    private void openGoogleMaps(double lat, double lng) {
        String uriStr = String.format(Locale.US, "geo:%.6f,%.6f?q=%.6f,%.6f(Smart+Cane)", lat, lng, lat, lng);
        Intent mapIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(uriStr));
        try {
            startActivity(mapIntent);
        } catch (Exception e) {
            Intent webIntent = new Intent(Intent.ACTION_VIEW,
                    Uri.parse(String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", lat, lng)));
            startActivity(webIntent);
        }
    }

    private void loadStatsAndIncidents() {
        String url = prefs.getServerUrl();
        String deviceId = prefs.getDeviceId();

        api.fetchSummary(url, deviceId, 24, new ApiClient.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject s) {
                runOnUiThread(() -> {
                    tvStatFront.setText(String.valueOf(s.optInt("frontObstacleCount", 0)));
                    tvStatDown.setText(String.valueOf(s.optInt("downHazardCount", 0)));
                    tvStatWater.setText(String.valueOf(s.optInt("waterEventCount", 0)));
                    int emerg = s.optInt("sosCount", 0) + s.optInt("fallAlertCount", 0);
                    tvStatEmergency.setText(String.valueOf(emerg));
                    String minDist = s.isNull("minFrontDistanceCm")
                            ? "--" : String.format(Locale.US, "%.1f", s.optDouble("minFrontDistanceCm"));
                    String maxTilt = s.isNull("maxTiltAngle")
                            ? "--" : String.format(Locale.US, "%.1f", s.optDouble("maxTiltAngle"));
                    tvStatExtra.setText(String.format(
                            Locale.US,
                            "Gần nhất: %s cm • Nghiêng max: %s° • Đi đêm: %.1f%% (%d mẫu)",
                            minDist, maxTilt, s.optDouble("nightRatioPercent", 0.0), s.optInt("telemetryCount", 0)));
                });
            }

            @Override
            public void onError(String err) {
            }
        });

        api.fetchIncidents(url, deviceId, 15, new ApiClient.Callback<JSONArray>() {
            @Override
            public void onSuccess(JSONArray arr) {
                runOnUiThread(() -> renderIncidentsList(arr));
            }

            @Override
            public void onError(String err) {
            }
        });
    }

    private void renderIncidentsList(JSONArray arr) {
        layoutIncidentsList.removeAllViews();
        if (arr == null || arr.length() == 0) {
            TextView empty = new TextView(this);
            empty.setText("Chưa có sự cố nào được ghi nhận trong hệ thống.");
            empty.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            empty.setPadding(8, 12, 8, 12);
            layoutIncidentsList.addView(empty);
            return;
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject inc = arr.optJSONObject(i);
            if (inc == null) continue;
            String type = inc.optString("type", "EVENT");
            String eventId = inc.optString("eventId", "--");
            String receivedAt = inc.optString("receivedAt", "");
            boolean gpsValid = readOptBool(inc, "gpsValid", "gps_valid");
            Double lat = readOptDouble(inc, "latitude", "latitude");
            Double lng = readOptDouble(inc, "longitude", "longitude");

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card_rounded);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, 18);
            card.setLayoutParams(lp);
            card.setPadding(28, 22, 28, 22);

            TextView title = new TextView(this);
            String label = "SOS".equals(type) ? "🚨 BÁO ĐỘNG SOS"
                    : ("CANE_FALL_ALERT".equals(type) ? "⚠️ CẢNH BÁO GẬY ĐỔ" : "✓ ĐÃ HỦY CẢNH BÁO (CANCEL)");
            title.setText(label);
            title.setTextSize(14f);
            title.setTextColor(ContextCompat.getColor(this,
                    "SOS".equals(type) || "CANE_FALL_ALERT".equals(type) ? R.color.status_danger : R.color.status_safe));
            card.addView(title);

            TextView meta = new TextView(this);
            meta.setText("Thời gian: " + receivedAt + "\nMã: " + eventId);
            meta.setTextSize(12f);
            meta.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            card.addView(meta);

            if (gpsValid && lat != null && lng != null) {
                MaterialButton btnMap = new MaterialButton(this);
                btnMap.setText(String.format(Locale.US, "📍 Mở bản đồ (%.5f, %.5f)", lat, lng));
                btnMap.setAllCaps(false);
                btnMap.setOnClickListener(v -> openGoogleMaps(lat, lng));
                card.addView(btnMap);
            }

            layoutIncidentsList.addView(card);
        }
    }

    private void activateDemo(boolean triggerSos) {
        api.stopSseStream();
        demoMode = true;
        updateConnectionBanner(false, false);
        try {
            JSONObject sample = new JSONObject();
            sample.put("distanceCm", triggerSos ? 34.5 : 112.0);
            sample.put("downDistanceCm", triggerSos ? 28.0 : 14.0);
            sample.put("tiltAngle", triggerSos ? 76.2 : 6.5);
            sample.put("waterDetected", triggerSos);
            sample.put("waterAdc", triggerSos ? 320 : 45);
            sample.put("lightLevel", triggerSos ? 1 : 0);
            sample.put("ledOn", triggerSos);
            sample.put("motorOn", triggerSos);
            sample.put("gpsValid", true);
            sample.put("latitude", 20.980903);
            sample.put("longitude", 105.787438);
            sample.put("sosActive", triggerSos);
            sample.put("fallWarning", false);
            renderTelemetry(sample);
            applyDemoStats();
            if (!triggerSos) {
                alertHelper.stopAlarm();
            }
        } catch (Exception ignored) {
        }
    }

    private void applyDemoStats() {
        tvStatFront.setText("14");
        tvStatDown.setText("3");
        tvStatWater.setText("2");
        tvStatEmergency.setText("1");
        tvStatExtra.setText("Gần nhất: 24.5 cm • Nghiêng max: 76.2° • Đi đêm: 28.0% (Demo)");
    }

    private static Double readOptDouble(JSONObject obj, String camel, String snake) {
        if (obj.has(camel) && !obj.isNull(camel)) {
            return obj.optDouble(camel);
        }
        if (obj.has(snake) && !obj.isNull(snake)) {
            return obj.optDouble(snake);
        }
        return null;
    }

    private static boolean readOptBool(JSONObject obj, String camel, String snake) {
        if (obj.has(camel) && !obj.isNull(camel)) {
            return obj.optBoolean(camel, false);
        }
        if (obj.has(snake) && !obj.isNull(snake)) {
            return obj.optBoolean(snake, false);
        }
        return false;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        api.shutdown();
        alertHelper.release();
    }
}
