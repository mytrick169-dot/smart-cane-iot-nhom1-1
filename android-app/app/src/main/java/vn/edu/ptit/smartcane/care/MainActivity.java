package vn.edu.ptit.smartcane.care;

import android.Manifest;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_NOTIF_PERM = 2001;

    private PrefsManager prefs;
    private ApiClient api;
    private AlertHelper alertHelper;
    private UpdateManager updateManager;

    // Header & Banner
    private TextView tvDeviceBadge, tvConnectionStatus;
    private LinearLayout bannerEmergency;
    private TextView tvEmergencyTitle, tvEmergencyDesc;

    // 4 Tabs
    private View tabMonitor, tabCare, tabStats, tabSettings;

    // Monitor Views + #9 Multi-Sensor Risk Fusion
    private TextView tvRiskBadge, tvRiskDetail;
    private ProgressBar pbRiskScore;
    private TextView tvFrontDist, tvFrontState, tvDownDist, tvDownState;
    private TextView tvTiltAngle, tvSafetyState, tvMotorState;
    private TextView tvLightState, tvLedState;
    private TextView tvGpsCoords, tvLastUpdated;
    private MaterialButton btnOpenMaps;

    // Care Tab Views (#12 Self-Check & #15 Smart Trip Timer)
    private TextView tvSelfCheckHeader, tvSelfCheckDetails;
    private EditText etTripNote;
    private TextView tvTripCountdown, tvTripStatus;
    private MaterialButton btnTrip30s, btnTrip15m, btnTrip30m, btnTrip60m;

    // Stats Views
    private TextView tvStatFront, tvStatDown, tvStatNight, tvStatEmergency, tvStatExtra;
    private LinearLayout layoutIncidentsList;

    // Settings Views
    private EditText etServerUrl, etDeviceId, etEmergencyPhone;
    private SwitchMaterial swAlarm, swTts;

    // Live State
    private boolean demoMode = false;
    private boolean caneOnline = false;
    private boolean sosActive = false;
    private boolean fallAlertActive = false;
    private boolean fallWarningActive = false;
    private boolean tripOverdueActive = false;
    private long fallWarningRemainingMs = 0L;
    private long lastMultiRiskSpokenMs = 0L;
    private JSONObject lastTelemetry = null;
    private Double lastLat = null;
    private Double lastLng = null;

    // Hybrid Indoor Assisted GPS (Android LocationManager fallback when NEO-6M has no satellite fix)
    private LocationManager locationManager;
    private Double phoneLat = null;
    private Double phoneLng = null;
    private final LocationListener phoneLocationListener = new LocationListener() {
        @Override
        public void onLocationChanged(@NonNull Location loc) {
            phoneLat = loc.getLatitude();
            phoneLng = loc.getLongitude();
            runOnUiThread(() -> updateGpsDisplayFromLatest());
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {}

        @Override
        public void onProviderEnabled(@NonNull String provider) {}

        @Override
        public void onProviderDisabled(@NonNull String provider) {}
    };

    // Smooth live UI animations & fast fallback sync
    private float displayedFrontCm = -1f;
    private float displayedDownCm = -1f;
    private float displayedTiltDeg = -1f;
    private int displayedRiskScore = 0;
    private ValueAnimator animFront, animDown, animTilt, animRisk;
    private long lastLivePacketMs = 0L;
    private int livePacketCount = 0;
    private final Handler liveSyncHandler = new Handler(Looper.getMainLooper());
    private final Runnable liveSyncFallback = new Runnable() {
        @Override
        public void run() {
            if (!demoMode && !isFinishing() && !isDestroyed()) {
                long silentMs = System.currentTimeMillis() - lastLivePacketMs;
                if (silentMs > 2200L) {
                    String url = prefs.getServerUrl();
                    String deviceId = prefs.getDeviceId();
                    api.fetchStatus(url, deviceId, new ApiClient.Callback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject statusJson) {
                            boolean online = statusJson.optBoolean("online", false);
                            runOnUiThread(() -> updateConnectionBanner(true, online));
                            if (online) {
                                api.fetchLatestTelemetry(url, deviceId, new ApiClient.Callback<JSONObject>() {
                                    @Override
                                    public void onSuccess(JSONObject data) {
                                        runOnUiThread(() -> {
                                            lastLivePacketMs = System.currentTimeMillis();
                                            renderTelemetry(data);
                                        });
                                    }
                                    @Override
                                    public void onError(String err) {}
                                });
                            }
                        }
                        @Override
                        public void onError(String err) {}
                    });
                }
            }
            liveSyncHandler.postDelayed(this, 2000L);
        }
    };

    // #15 Smart Trip Timer State
    private long selectedTripDurationMs = 30_000L; // Default 30s Demo
    private CountDownTimer tripTimer = null;
    private boolean tripRunning = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = new PrefsManager(this);
        api = new ApiClient();
        alertHelper = new AlertHelper(this);
        updateManager = new UpdateManager(this);

        bindViews();
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        requestAppPermissionsIfNeeded();
        loadSettingsIntoForm();
        setupListeners();
        updateTripDurationSelection(30_000L, "30 giây Demo");
        connectLive();
        updateManager.checkForUpdates(false);
    }

    private void bindViews() {
        tvDeviceBadge = findViewById(R.id.tvDeviceBadge);
        tvConnectionStatus = findViewById(R.id.tvConnectionStatus);
        bannerEmergency = findViewById(R.id.bannerEmergency);
        tvEmergencyTitle = findViewById(R.id.tvEmergencyTitle);
        tvEmergencyDesc = findViewById(R.id.tvEmergencyDesc);

        tabMonitor = findViewById(R.id.tabMonitor);
        tabCare = findViewById(R.id.tabCare);
        tabStats = findViewById(R.id.tabStats);
        tabSettings = findViewById(R.id.tabSettings);

        tvRiskBadge = findViewById(R.id.tvRiskBadge);
        tvRiskDetail = findViewById(R.id.tvRiskDetail);
        pbRiskScore = findViewById(R.id.pbRiskScore);

        tvFrontDist = findViewById(R.id.tvFrontDist);
        tvFrontState = findViewById(R.id.tvFrontState);
        tvDownDist = findViewById(R.id.tvDownDist);
        tvDownState = findViewById(R.id.tvDownState);
        tvTiltAngle = findViewById(R.id.tvTiltAngle);
        tvSafetyState = findViewById(R.id.tvSafetyState);
        tvMotorState = findViewById(R.id.tvMotorState);
        tvLightState = findViewById(R.id.tvLightState);
        tvLedState = findViewById(R.id.tvLedState);
        tvGpsCoords = findViewById(R.id.tvGpsCoords);
        tvLastUpdated = findViewById(R.id.tvLastUpdated);
        btnOpenMaps = findViewById(R.id.btnOpenMaps);

        tvSelfCheckHeader = findViewById(R.id.tvSelfCheckHeader);
        tvSelfCheckDetails = findViewById(R.id.tvSelfCheckDetails);
        etTripNote = findViewById(R.id.etTripNote);
        tvTripCountdown = findViewById(R.id.tvTripCountdown);
        tvTripStatus = findViewById(R.id.tvTripStatus);
        btnTrip30s = findViewById(R.id.btnTrip30s);
        btnTrip15m = findViewById(R.id.btnTrip15m);
        btnTrip30m = findViewById(R.id.btnTrip30m);
        btnTrip60m = findViewById(R.id.btnTrip60m);

        tvStatFront = findViewById(R.id.tvStatFront);
        tvStatDown = findViewById(R.id.tvStatDown);
        tvStatNight = findViewById(R.id.tvStatNight);
        tvStatEmergency = findViewById(R.id.tvStatEmergency);
        tvStatExtra = findViewById(R.id.tvStatExtra);
        layoutIncidentsList = findViewById(R.id.layoutIncidentsList);

        etServerUrl = findViewById(R.id.etServerUrl);
        etDeviceId = findViewById(R.id.etDeviceId);
        etEmergencyPhone = findViewById(R.id.etEmergencyPhone);
        swAlarm = findViewById(R.id.swAlarm);
        swTts = findViewById(R.id.swTts);
    }

    private void requestAppPermissionsIfNeeded() {
        List<String> needed = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (!needed.isEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toArray(new String[0]), REQ_NOTIF_PERM);
        } else {
            startPhoneLocationFallback();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIF_PERM) {
            startPhoneLocationFallback();
        }
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void startPhoneLocationFallback() {
        if (locationManager == null || !hasLocationPermission()) return;
        try {
            String[] providers = {
                    LocationManager.GPS_PROVIDER,
                    LocationManager.NETWORK_PROVIDER,
                    LocationManager.PASSIVE_PROVIDER
            };
            Location best = null;
            for (String p : providers) {
                try {
                    if (locationManager.isProviderEnabled(p)) {
                        Location l = locationManager.getLastKnownLocation(p);
                        if (l != null && (best == null || l.getTime() > best.getTime())) {
                            best = l;
                        }
                        if (!LocationManager.PASSIVE_PROVIDER.equals(p)) {
                            locationManager.requestLocationUpdates(p, 3000L, 1f, phoneLocationListener, Looper.getMainLooper());
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            if (best != null) {
                phoneLat = best.getLatitude();
                phoneLng = best.getLongitude();
                updateGpsDisplayFromLatest();
            }
        } catch (SecurityException ignored) {
        }
    }

    private void stopPhoneLocationFallback() {
        if (locationManager != null) {
            try {
                locationManager.removeUpdates(phoneLocationListener);
            } catch (Exception ignored) {
            }
        }
    }

    private void updateGpsDisplayFromLatest() {
        boolean caneHasFix = false;
        Double caneLat = null;
        Double caneLng = null;
        if (lastTelemetry != null) {
            caneHasFix = readOptBool(lastTelemetry, "gpsValid", "gps_valid");
            caneLat = readOptDouble(lastTelemetry, "latitude", "latitude");
            caneLng = readOptDouble(lastTelemetry, "longitude", "longitude");
        }
        if (caneHasFix && caneLat != null && caneLng != null) {
            lastLat = caneLat;
            lastLng = caneLng;
            tvGpsCoords.setText(String.format(Locale.US, "📍 GPS NEO-6M FIX: %.6f, %.6f", caneLat, caneLng));
            tvGpsCoords.setTextColor(ContextCompat.getColor(this, R.color.status_safe));
            btnOpenMaps.setEnabled(true);
        } else if (phoneLat != null && phoneLng != null) {
            lastLat = phoneLat;
            lastLng = phoneLng;
            tvGpsCoords.setText(String.format(Locale.US, "📍 GPS Hỗ trợ trong nhà (A-GPS): %.6f, %.6f", phoneLat, phoneLng));
            tvGpsCoords.setTextColor(ContextCompat.getColor(this, R.color.accent_cyan));
            btnOpenMaps.setEnabled(true);
        } else {
            tvGpsCoords.setText("GPS NEO-6M chưa có FIX — Hãy bật Vị trí ĐT hoặc ra ngoài trời");
            tvGpsCoords.setTextColor(ContextCompat.getColor(this, R.color.status_warn));
        }
    }

    private void loadSettingsIntoForm() {
        etServerUrl.setText(prefs.getServerUrl());
        etDeviceId.setText(prefs.getDeviceId());
        etEmergencyPhone.setText(prefs.getEmergencyPhone());
        swAlarm.setChecked(prefs.isAlarmEnabled());
        swTts.setChecked(prefs.isTtsEnabled());
        tvDeviceBadge.setText("Nhóm 1.1 • " + prefs.getDeviceId());
        TextView tvVer = findViewById(R.id.tvAppVersion);
        if (tvVer != null) {
            tvVer.setText("Phiên bản: v" + BuildConfig.VERSION_NAME + " (Build #" + BuildConfig.VERSION_CODE + ") • Tự động cập nhật OTA");
        }
    }

    private void setupListeners() {
        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            tabMonitor.setVisibility(id == R.id.nav_monitor ? View.VISIBLE : View.GONE);
            tabCare.setVisibility(id == R.id.nav_care ? View.VISIBLE : View.GONE);
            tabStats.setVisibility(id == R.id.nav_stats ? View.VISIBLE : View.GONE);
            tabSettings.setVisibility(id == R.id.nav_settings ? View.VISIBLE : View.GONE);
            if (id == R.id.nav_care) {
                executeSelfCheck(false);
            } else if (id == R.id.nav_stats && !demoMode) {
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
            } else if (!hasLocationPermission()) {
                Toast.makeText(this, "Vui lòng cấp quyền Vị trí để bật GPS hỗ trợ trong nhà.", Toast.LENGTH_LONG).show();
                requestAppPermissionsIfNeeded();
            } else {
                startPhoneLocationFallback();
                Toast.makeText(this, "Đang lấy tọa độ GPS (hãy bật Vị trí / Location trên điện thoại)...", Toast.LENGTH_SHORT).show();
            }
        });

        // #12 Self-Check button
        findViewById(R.id.btnRunSelfCheck).setOnClickListener(v -> executeSelfCheck(true));

        // #15 Trip Timer buttons
        btnTrip30s.setOnClickListener(v -> updateTripDurationSelection(30_000L, "30 giây Demo"));
        btnTrip15m.setOnClickListener(v -> updateTripDurationSelection(15 * 60_000L, "15 phút"));
        btnTrip30m.setOnClickListener(v -> updateTripDurationSelection(30 * 60_000L, "30 phút"));
        btnTrip60m.setOnClickListener(v -> updateTripDurationSelection(60 * 60_000L, "60 phút"));
        findViewById(R.id.btnTripStart).setOnClickListener(v -> startTripTimer());
        findViewById(R.id.btnTripArrived).setOnClickListener(v -> finishTripSafely());

        // Stats refresh
        findViewById(R.id.btnRefreshStats).setOnClickListener(v -> {
            if (demoMode) applyDemoStats();
            else loadStatsAndIncidents();
        });

        // Settings & Demo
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

        findViewById(R.id.btnCheckUpdate).setOnClickListener(v -> updateManager.checkForUpdates(true));

        findViewById(R.id.btnDemoNormal).setOnClickListener(v -> {
            activateDemo("normal");
            bottomNav.setSelectedItemId(R.id.nav_monitor);
        });

        findViewById(R.id.btnDemoMultiRisk).setOnClickListener(v -> {
            activateDemo("multi_risk");
            bottomNav.setSelectedItemId(R.id.nav_monitor);
        });

        findViewById(R.id.btnDemoSos).setOnClickListener(v -> {
            activateDemo("sos");
            bottomNav.setSelectedItemId(R.id.nav_monitor);
        });
    }

    // ==================== #12 PRE-TRIP SELF-CHECK ====================
    private void executeSelfCheck(boolean speakResult) {
        RiskAnalyzer.SelfCheckResult res = RiskAnalyzer.runSelfCheck(
                caneOnline || demoMode, lastTelemetry, phoneLat != null && phoneLng != null);
        tvSelfCheckHeader.setText(res.summaryHeader);
        tvSelfCheckHeader.setTextColor(ContextCompat.getColor(
                this, res.readyToGo ? R.color.status_safe : R.color.status_warn));
        tvSelfCheckDetails.setText(res.checklistText);
        if (speakResult) {
            Toast.makeText(this, res.summaryHeader, Toast.LENGTH_SHORT).show();
            if (prefs.isTtsEnabled()) {
                String msg = res.readyToGo
                        ? "Gậy thông minh đã sẵn sàng ra ngoài, đạt " + res.passedCount + " trên " + res.totalCount + " tiêu chí."
                        : "Cần kiểm tra thiết bị trước khi ra ngoài, hiện mới đạt " + res.passedCount + " trên " + res.totalCount + " tiêu chí.";
                alertHelper.speakVietnamese(msg);
            }
        }
    }

    // ==================== #15 SMART TRIP TIMER ====================
    private void updateTripDurationSelection(long durationMs, String label) {
        if (tripRunning) {
            Toast.makeText(this, "Đang có hành trình chạy — bấm 'Đã về nhà' trước khi đổi giờ.", Toast.LENGTH_SHORT).show();
            return;
        }
        selectedTripDurationMs = durationMs;
        tvTripCountdown.setText(formatDuration(durationMs));
        tvTripCountdown.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        tvTripStatus.setText("CHƯA BẮT ĐẦU (Đã chọn: " + label + ")");
        tvTripStatus.setTextColor(ContextCompat.getColor(this, R.color.text_muted));

        highlightTripChip(btnTrip30s, durationMs == 30_000L);
        highlightTripChip(btnTrip15m, durationMs == 15 * 60_000L);
        highlightTripChip(btnTrip30m, durationMs == 30 * 60_000L);
        highlightTripChip(btnTrip60m, durationMs == 60 * 60_000L);
    }

    private void highlightTripChip(MaterialButton btn, boolean active) {
        btn.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(
                this, active ? R.color.status_warn : R.color.bg_surface)));
        btn.setTextColor(ContextCompat.getColor(
                this, active ? R.color.bg_primary : R.color.text_primary));
    }

    private void startTripTimer() {
        stopTripTimerInternal();
        tripRunning = true;
        tripOverdueActive = false;
        String note = etTripNote.getText().toString().trim();
        String tripLabel = note.isEmpty() ? "Hành trình hiện tại" : note;

        tvTripStatus.setText("🚶 ĐANG DI CHUYỂN: " + tripLabel);
        tvTripStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_cyan));
        tvTripCountdown.setTextColor(ContextCompat.getColor(this, R.color.accent_cyan));
        updateEmergencyUi();

        if (prefs.isTtsEnabled()) {
            alertHelper.speakVietnamese("Đã bắt đầu theo dõi hành trình.");
        }

        tripTimer = new CountDownTimer(selectedTripDurationMs, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                tvTripCountdown.setText(formatDuration(millisUntilFinished));
            }

            @Override
            public void onFinish() {
                tripRunning = false;
                tripOverdueActive = true;
                tvTripCountdown.setText("00:00");
                tvTripCountdown.setTextColor(ContextCompat.getColor(MainActivity.this, R.color.status_danger));
                tvTripStatus.setText("🚨 QUÁ GIỜ DỰ KIẾN VỀ NHÀ (" + tripLabel + ")!");
                tvTripStatus.setTextColor(ContextCompat.getColor(MainActivity.this, R.color.status_danger));
                updateEmergencyUi();

                alertHelper.triggerEmergencyAlert(
                        "⏰ QUÁ GIỜ DỰ KIẾN VỀ NHÀ!",
                        tripLabel + " đã quá thời gian dự kiến về nhà. Vui lòng gọi điện hoặc xem vị trí gậy trên bản đồ!",
                        prefs.isAlarmEnabled(),
                        prefs.isTtsEnabled()
                );
            }
        };
        tripTimer.start();
    }

    private void finishTripSafely() {
        stopTripTimerInternal();
        tripRunning = false;
        tripOverdueActive = false;
        alertHelper.stopAlarm();
        tvTripCountdown.setText(formatDuration(selectedTripDurationMs));
        tvTripCountdown.setTextColor(ContextCompat.getColor(this, R.color.status_safe));
        tvTripStatus.setText("🏠 ĐÃ VỀ NHÀ AN TOÀN (" + new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date()) + ")");
        tvTripStatus.setTextColor(ContextCompat.getColor(this, R.color.status_safe));
        updateEmergencyUi();
        Toast.makeText(this, "🏠 Đã xác nhận về nhà an toàn!", Toast.LENGTH_SHORT).show();
    }

    private void stopTripTimerInternal() {
        if (tripTimer != null) {
            tripTimer.cancel();
            tripTimer = null;
        }
    }

    private static String formatDuration(long ms) {
        long totalSec = Math.max(0L, (ms + 999L) / 1000L);
        long min = totalSec / 60L;
        long sec = totalSec % 60L;
        return String.format(Locale.US, "%02d:%02d", min, sec);
    }

    // ==================== LIVE BACKEND CONNECTION ====================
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
                    caneOnline = false;
                    tvConnectionStatus.setText("🔴 Chưa nối được " + url + " (" + err + ") — Vào Cài đặt đổi IP hoặc thử Demo");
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
                runOnUiThread(() -> {
                    updateConnectionBanner(true, caneOnline);
                    api.fetchLatestTelemetry(url, deviceId, new ApiClient.Callback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject data) {
                            runOnUiThread(() -> renderTelemetry(data));
                        }
                        @Override
                        public void onError(String err) {}
                    });
                });
            }

            @Override
            public void onStatus(JSONObject json) {
                boolean online = json.optBoolean("online", false);
                runOnUiThread(() -> updateConnectionBanner(true, online));
            }

            @Override
            public void onTelemetry(JSONObject json) {
                runOnUiThread(() -> {
                    lastLivePacketMs = System.currentTimeMillis();
                    livePacketCount++;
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
                        caneOnline = false;
                        tvConnectionStatus.setText("🟡 Mất kết nối SSE (" + reason + ") — đang tự thử lại...");
                        tvConnectionStatus.setTextColor(ContextCompat.getColor(MainActivity.this, R.color.status_warn));
                    }
                });
            }
        });
    }

    private void updateConnectionBanner(boolean serverUp, boolean online) {
        this.caneOnline = online;
        if (demoMode) {
            tvConnectionStatus.setText("🎮 CHẾ ĐỘ DEMO OFFLINE (Dữ liệu mô phỏng)");
            tvConnectionStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warn));
            return;
        }
        if (serverUp && online) {
            String timeStr = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
            String pulse = livePacketCount > 0 ? (" • #" + livePacketCount + " • " + timeStr) : "";
            tvConnectionStatus.setText("🟢 TRỰC TUYẾN (LIVE SSE)" + pulse);
            tvConnectionStatus.setTextColor(ContextCompat.getColor(this, R.color.status_safe));
        } else if (serverUp) {
            tvConnectionStatus.setText("🟡 Đã nối Backend • Gậy ESP32 đang ngoại tuyến");
            tvConnectionStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warn));
        }
    }

    private void renderTelemetry(JSONObject json) {
        if (json == null) return;
        this.lastTelemetry = json;

        // 1. HC-SR04 Front (smooth animated transition)
        Double front = readOptDouble(json, "distanceCm", "distance_cm");
        if (front != null && front > 0) {
            float targetFront = front.floatValue();
            animFront = animateFloatValue(animFront, displayedFrontCm, targetFront, tvFrontDist, "%.1f cm");
            displayedFrontCm = targetFront;
            boolean danger = front < 50.0;
            tvFrontState.setText(danger ? "⚠️ VẬT CẢN GẦN (< 50cm)" : "✓ AN TOÀN");
            tvFrontState.setTextColor(ContextCompat.getColor(this, danger ? R.color.status_danger : R.color.status_safe));
        } else {
            if (animFront != null) animFront.cancel();
            displayedFrontCm = -1f;
            tvFrontDist.setText("-- cm");
            tvFrontState.setText("Không có vật cản gần");
            tvFrontState.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
        }

        // 2. HC-SR04 Down (smooth animated transition)
        Double down = readOptDouble(json, "downDistanceCm", "distance_down_cm");
        if (down != null && down > 0) {
            float targetDown = down.floatValue();
            animDown = animateFloatValue(animDown, displayedDownCm, targetDown, tvDownDist, "%.1f cm");
            displayedDownCm = targetDown;
            boolean hazard = down > 25.0;
            tvDownState.setText(hazard ? "⚠️ CẢNH BÁO HỐ / BẬC (> 25cm)" : "✓ MẶT ĐẤT ỔN ĐỊNH");
            tvDownState.setTextColor(ContextCompat.getColor(this, hazard ? R.color.status_danger : R.color.status_safe));
        } else {
            if (animDown != null) animDown.cancel();
            displayedDownCm = -1f;
            tvDownDist.setText("-- cm");
            tvDownState.setText("Chờ cảm biến dưới");
            tvDownState.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
        }

        // 3. MPU6050 Tilt, Fall Warning & Motor (INSTANT zero-lag update for maximum sensitivity)
        Double tilt = readOptDouble(json, "tiltAngle", "tilt_angle");
        if (tilt != null) {
            if (animTilt != null) animTilt.cancel();
            displayedTiltDeg = tilt.floatValue();
            tvTiltAngle.setText(String.format(Locale.US, "%.1f°", tilt));
            int tiltColorRes = tilt >= 70.0 ? R.color.status_danger
                    : (tilt >= 45.0 ? R.color.status_warn
                    : (tilt >= 25.0 ? R.color.accent_cyan : R.color.text_primary));
            tvTiltAngle.setTextColor(ContextCompat.getColor(this, tiltColorRes));
        } else {
            if (animTilt != null) animTilt.cancel();
            displayedTiltDeg = -1f;
            tvTiltAngle.setText("--°");
            tvTiltAngle.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        }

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

        // 4. Light LDR / Night LED
        boolean ledOn = readOptBool(json, "ledOn", "led_on");
        int lightLevel = json.optInt("lightLevel", json.optInt("light_level", 0));
        boolean dark = (lightLevel == 1) || ledOn;
        tvLightState.setText(dark ? "🌙 TRỜI TỐI (1)" : "☀️ TRỜI SÁNG (0)");
        tvLedState.setText(ledOn ? "💡 LED ban đêm: ĐANG BẬT" : "💡 LED ban đêm: TẮT");
        tvLedState.setTextColor(ContextCompat.getColor(this, ledOn ? R.color.status_warn : R.color.text_muted));

        // 5. #9 Multi-Sensor Risk Fusion Evaluation
        RiskAnalyzer.RiskResult risk = RiskAnalyzer.evaluateRisk(
                front, down, tilt, dark, sosActive, fallAlertActive);
        renderRiskFusion(risk);

        // 6. Hybrid GPS (Cane NEO-6M Priority -> Android Assisted GPS indoors)
        updateGpsDisplayFromLatest();

        updateEmergencyUi();
        String nowStr = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        tvLastUpdated.setText("Cập nhật lúc: " + nowStr);
    }

    private void renderRiskFusion(RiskAnalyzer.RiskResult risk) {
        tvRiskBadge.setText(risk.badgeText);
        tvRiskDetail.setText(risk.detailText);
        if (animRisk != null) animRisk.cancel();
        if (displayedRiskScore != risk.score) {
            animRisk = ValueAnimator.ofInt(displayedRiskScore, risk.score);
            animRisk.setDuration(300L);
            animRisk.setInterpolator(new DecelerateInterpolator());
            animRisk.addUpdateListener(a -> pbRiskScore.setProgress((Integer) a.getAnimatedValue()));
            animRisk.start();
            displayedRiskScore = risk.score;
        } else {
            pbRiskScore.setProgress(risk.score);
        }

        int colorRes;
        switch (risk.level) {
            case CRITICAL:
                colorRes = R.color.status_danger;
                break;
            case HIGH:
                colorRes = R.color.status_warn;
                break;
            case CAUTION:
                colorRes = R.color.accent_cyan;
                break;
            default:
                colorRes = R.color.status_safe;
                break;
        }
        int color = ContextCompat.getColor(this, colorRes);
        tvRiskBadge.setTextColor(color);
        pbRiskScore.setProgressTintList(ColorStateList.valueOf(color));

        // Speak combined multi-sensor risk alert when HIGH (rate-limited every 12s)
        if (risk.level == RiskAnalyzer.RiskLevel.HIGH && !risk.ttsText.isEmpty() && prefs.isTtsEnabled()) {
            long now = System.currentTimeMillis();
            if (now - lastMultiRiskSpokenMs > 12_000L) {
                lastMultiRiskSpokenMs = now;
                alertHelper.speakVietnamese(risk.ttsText);
            }
        }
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
        } else if (tripOverdueActive) {
            bannerEmergency.setVisibility(View.VISIBLE);
            bannerEmergency.setBackgroundColor(ContextCompat.getColor(this, R.color.danger_dark));
            tvEmergencyTitle.setText("⏰ QUÁ GIỜ DỰ KIẾN VỀ NHÀ!");
            tvEmergencyDesc.setText("Hành trình đã quá hạn. Bấm Gọi khẩn cấp hoặc vào tab Hành trình xác nhận Đã về nhà.");
            tvSafetyState.setText("⏰ QUÁ GIỜ DỰ KIẾN VỀ NHÀ");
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
        if (tripOverdueActive && !sosActive && !fallAlertActive) {
            finishTripSafely();
            return;
        }
        if (demoMode) {
            sosActive = false;
            fallAlertActive = false;
            fallWarningActive = false;
            tripOverdueActive = false;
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
                    tripOverdueActive = false;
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
                    tvStatNight.setText(String.format(Locale.US, "%.1f%%", s.optDouble("nightRatioPercent", 0.0)));
                    int emerg = s.optInt("sosCount", 0) + s.optInt("fallAlertCount", 0);
                    tvStatEmergency.setText(String.valueOf(emerg));
                    String minDist = s.isNull("minFrontDistanceCm")
                            ? "--" : String.format(Locale.US, "%.1f", s.optDouble("minFrontDistanceCm"));
                    String maxTilt = s.isNull("maxTiltAngle")
                            ? "--" : String.format(Locale.US, "%.1f", s.optDouble("maxTiltAngle"));
                    tvStatExtra.setText(String.format(
                            Locale.US,
                            "Gần nhất: %s cm • Nghiêng max: %s° • Motor rung: %d lần (%d mẫu)",
                            minDist, maxTilt, s.optInt("motorActiveCount", 0), s.optInt("telemetryCount", 0)));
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

    private void activateDemo(String mode) {
        api.stopSseStream();
        demoMode = true;
        caneOnline = true;
        updateConnectionBanner(false, true);
        try {
            JSONObject sample = new JSONObject();
            if ("sos".equals(mode)) {
                sample.put("distanceCm", 34.5);
                sample.put("downDistanceCm", 28.0);
                sample.put("tiltAngle", 76.2);
                sample.put("lightLevel", 1);
                sample.put("ledOn", true);
                sample.put("motorOn", true);
                sample.put("sosActive", true);
            } else if ("multi_risk".equals(mode)) {
                // Demo #9: Multi-Sensor Risk Fusion (Front <50cm + Dark = 55/100 HIGH)
                lastMultiRiskSpokenMs = 0L;
                sample.put("distanceCm", 32.0);
                sample.put("downDistanceCm", 16.0);
                sample.put("tiltAngle", 12.0);
                sample.put("lightLevel", 1);
                sample.put("ledOn", true);
                sample.put("motorOn", true);
                sample.put("sosActive", false);
                alertHelper.stopAlarm();
            } else {
                sample.put("distanceCm", 118.0);
                sample.put("downDistanceCm", 14.0);
                sample.put("tiltAngle", 6.5);
                sample.put("lightLevel", 0);
                sample.put("ledOn", false);
                sample.put("motorOn", false);
                sample.put("sosActive", false);
                alertHelper.stopAlarm();
            }
            sample.put("gpsValid", true);
            sample.put("latitude", 20.980903);
            sample.put("longitude", 105.787438);
            sample.put("fallWarning", false);
            renderTelemetry(sample);
            applyDemoStats();
            executeSelfCheck(false);
        } catch (Exception ignored) {
        }
    }

    private void applyDemoStats() {
        tvStatFront.setText("14");
        tvStatDown.setText("3");
        tvStatNight.setText("28.0%");
        tvStatEmergency.setText("1");
        tvStatExtra.setText("Gần nhất: 24.5 cm • Nghiêng max: 76.2° • Motor rung: 12 lần (Demo)");
    }

    private static Double readOptDouble(JSONObject obj, String camel, String snake) {
        if (obj.has(camel) && !obj.isNull(camel)) return obj.optDouble(camel);
        if (obj.has(snake) && !obj.isNull(snake)) return obj.optDouble(snake);
        return null;
    }

    private static boolean readOptBool(JSONObject obj, String camel, String snake) {
        if (obj.has(camel) && !obj.isNull(camel)) return obj.optBoolean(camel, false);
        if (obj.has(snake) && !obj.isNull(snake)) return obj.optBoolean(snake, false);
        return false;
    }

    private ValueAnimator animateFloatValue(
            ValueAnimator existing, float fromVal, float toVal, TextView targetView, String format) {
        if (existing != null) existing.cancel();
        if (fromVal < 0f || Math.abs(toVal - fromVal) < 0.05f) {
            targetView.setText(String.format(Locale.US, format, toVal));
            return null;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(fromVal, toVal);
        animator.setDuration(90L);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            float v = (Float) a.getAnimatedValue();
            targetView.setText(String.format(Locale.US, format, v));
        });
        animator.start();
        return animator;
    }

    @Override
    protected void onResume() {
        super.onResume();
        startPhoneLocationFallback();
        liveSyncHandler.removeCallbacks(liveSyncFallback);
        liveSyncHandler.postDelayed(liveSyncFallback, 1500L);
        if (!demoMode) {
            if (!api.isStreaming()) {
                connectLive();
            } else {
                api.fetchLatestTelemetry(prefs.getServerUrl(), prefs.getDeviceId(), new ApiClient.Callback<JSONObject>() {
                    @Override
                    public void onSuccess(JSONObject data) {
                        runOnUiThread(() -> renderTelemetry(data));
                    }
                    @Override
                    public void onError(String err) {}
                });
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopPhoneLocationFallback();
        liveSyncHandler.removeCallbacks(liveSyncFallback);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopPhoneLocationFallback();
        liveSyncHandler.removeCallbacks(liveSyncFallback);
        if (animFront != null) animFront.cancel();
        if (animDown != null) animDown.cancel();
        if (animTilt != null) animTilt.cancel();
        if (animRisk != null) animRisk.cancel();
        stopTripTimerInternal();
        api.shutdown();
        alertHelper.release();
        if (updateManager != null) updateManager.shutdown();
    }
}
