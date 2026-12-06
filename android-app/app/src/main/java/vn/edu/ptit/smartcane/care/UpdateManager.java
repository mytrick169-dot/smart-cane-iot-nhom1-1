package vn.edu.ptit.smartcane.care;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * In-App OTA Self-Updater via GitHub Releases latest endpoint.
 * Install the APK once; every subsequent push to GitHub triggers an automatic
 * in-app prompt to download and install the update over the network.
 */
public class UpdateManager {
    private static final String VERSION_JSON_URL =
            "https://github.com/mytrick169-dot/smart-cane-iot-nhom1-1/releases/latest/download/version.json";
    private static final String DEFAULT_APK_URL =
            "https://github.com/mytrick169-dot/smart-cane-iot-nhom1-1/releases/latest/download/SmartCane-Care-Nhom1.1-debug.apk";

    private final Activity activity;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private volatile boolean busy = false;

    public UpdateManager(Activity activity) {
        this.activity = activity;
    }

    public void checkForUpdates(boolean manualTrigger) {
        if (busy) return;
        busy = true;
        if (manualTrigger) {
            Toast.makeText(activity, "Đang kiểm tra bản cập nhật mới...", Toast.LENGTH_SHORT).show();
        }

        executor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                conn = openFollowingRedirects(VERSION_JSON_URL, 8000);
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    if (manualTrigger) {
                        showToast("Chưa có bản phát hành mới trên GitHub (HTTP " + code + ").");
                    }
                    return;
                }
                StringBuilder sb = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) sb.append(line);
                }

                JSONObject json = new JSONObject(sb.toString());
                int remoteCode = json.optInt("versionCode", 0);
                String remoteName = json.optString("versionName", "mới");
                String apkUrl = json.optString("apkUrl", DEFAULT_APK_URL);
                String notes = json.optString("notes", "Cập nhật tính năng và sửa lỗi mới nhất.");

                if (remoteCode > BuildConfig.VERSION_CODE) {
                    activity.runOnUiThread(() -> showUpdateDialog(remoteName, remoteCode, notes, apkUrl));
                } else if (manualTrigger) {
                    showToast("✓ Bạn đang dùng phiên bản mới nhất (v" + BuildConfig.VERSION_NAME
                            + " / build " + BuildConfig.VERSION_CODE + ").");
                }
            } catch (Exception e) {
                if (manualTrigger) {
                    showToast("Không kiểm tra được cập nhật: " + e.getMessage());
                }
            } finally {
                if (conn != null) conn.disconnect();
                busy = false;
            }
        });
    }

    private void showUpdateDialog(String remoteName, int remoteCode, String notes, String apkUrl) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        new AlertDialog.Builder(activity)
                .setTitle("🚀 Có bản cập nhật mới (v" + remoteName + ")")
                .setMessage("Bản hiện tại: v" + BuildConfig.VERSION_NAME + " (#" + BuildConfig.VERSION_CODE + ")\n"
                        + "Bản mới: v" + remoteName + " (#" + remoteCode + ")\n\n"
                        + notes + "\n\nTải và cài đè ngay qua mạng?")
                .setPositiveButton("Cập nhật ngay", (d, w) -> downloadAndInstall(apkUrl))
                .setNegativeButton("Để sau", null)
                .show();
    }

    private void downloadAndInstall(String apkUrl) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(activity,
                    "Hãy bật 'Cho phép từ nguồn này' cho Smart Cane Care rồi bấm Cập nhật lại!",
                    Toast.LENGTH_LONG).show();
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(intent);
            return;
        }

        if (busy) return;
        busy = true;
        Toast.makeText(activity, "⏳ Đang tải bản cập nhật qua mạng...", Toast.LENGTH_LONG).show();

        executor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                File dir = new File(activity.getCacheDir(), "updates");
                if (!dir.exists()) dir.mkdirs();
                File apkFile = new File(dir, "smartcane-update.apk");

                conn = openFollowingRedirects(apkUrl, 20000);
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    showToast("Lỗi tải APK (HTTP " + code + ").");
                    return;
                }

                try (InputStream in = new BufferedInputStream(conn.getInputStream());
                     FileOutputStream out = new FileOutputStream(apkFile)) {
                    byte[] buf = new byte[8192];
                    int read;
                    while ((read = in.read(buf)) != -1) {
                        out.write(buf, 0, read);
                    }
                    out.flush();
                }

                activity.runOnUiThread(() -> launchInstaller(apkFile));
            } catch (Exception e) {
                showToast("Lỗi tải bản cập nhật: " + e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
                busy = false;
            }
        });
    }

    private void launchInstaller(File apkFile) {
        try {
            Uri uri = FileProvider.getUriForFile(
                    activity,
                    activity.getPackageName() + ".fileprovider",
                    apkFile);
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(uri, "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(install);
        } catch (Exception e) {
            Toast.makeText(activity, "Không mở được trình cài đặt: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static HttpURLConnection openFollowingRedirects(String urlStr, int timeoutMs) throws Exception {
        String current = urlStr;
        for (int i = 0; i < 6; i++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setRequestProperty("User-Agent", "SmartCaneCare-Android/" + BuildConfig.VERSION_NAME);
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307 || code == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.isEmpty()) break;
                current = new URL(new URL(current), location).toString();
                continue;
            }
            return conn;
        }
        throw new IllegalStateException("Quá nhiều chuyển hướng HTTP");
    }

    private void showToast(String msg) {
        activity.runOnUiThread(() -> Toast.makeText(activity, msg, Toast.LENGTH_LONG).show());
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}
