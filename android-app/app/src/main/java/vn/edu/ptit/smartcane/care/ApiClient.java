package vn.edu.ptit.smartcane.care;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class ApiClient {

    public interface Callback<T> {
        void onSuccess(T data);
        void onError(String errorMessage);
    }

    public interface StreamListener {
        void onConnected();
        void onStatus(JSONObject json);
        void onTelemetry(JSONObject json);
        void onIncident(JSONObject json);
        void onDisconnected(String reason);
    }

    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final AtomicBoolean streaming = new AtomicBoolean(false);
    private volatile HttpURLConnection activeStreamConn;
    private volatile Thread streamThread;

    public void fetchStatus(String baseUrl, String deviceId, Callback<JSONObject> cb) {
        getJsonObject(baseUrl + "/api/devices/" + deviceId + "/status", cb);
    }

    public void fetchLatestTelemetry(String baseUrl, String deviceId, Callback<JSONObject> cb) {
        getJsonObject(baseUrl + "/api/devices/" + deviceId + "/telemetry/latest", cb);
    }

    public void fetchSummary(String baseUrl, String deviceId, int hours, Callback<JSONObject> cb) {
        getJsonObject(baseUrl + "/api/devices/" + deviceId + "/summary?hours=" + hours, cb);
    }

    public void fetchIncidents(String baseUrl, String deviceId, int limit, Callback<JSONArray> cb) {
        executor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                conn = openGet(baseUrl + "/api/devices/" + deviceId + "/incidents?limit=" + limit, 5000);
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    cb.onError("HTTP " + code);
                    return;
                }
                cb.onSuccess(new JSONArray(readAll(conn.getInputStream())));
            } catch (Exception e) {
                cb.onError(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    public void sendCancelSos(String baseUrl, String deviceId, Callback<Boolean> cb) {
        executor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(baseUrl + "/api/devices/" + deviceId + "/commands/cancel-sos");
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setDoOutput(true);
                int code = conn.getResponseCode();
                if (code >= 200 && code < 300) {
                    cb.onSuccess(true);
                } else {
                    cb.onError("HTTP " + code);
                }
            } catch (Exception e) {
                cb.onError(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    public boolean isStreaming() {
        return streaming.get();
    }

    public void startSseStream(String baseUrl, String deviceId, StreamListener listener) {
        stopSseStream();
        streaming.set(true);
        streamThread = new Thread(() -> {
            String streamUrl = baseUrl + "/api/devices/" + deviceId + "/stream";
            while (streaming.get()) {
                HttpURLConnection conn = null;
                try {
                    URL url = new URL(streamUrl);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("GET");
                    conn.setUseCaches(false);
                    conn.setRequestProperty("Accept", "text/event-stream");
                    conn.setRequestProperty("Cache-Control", "no-cache");
                    conn.setRequestProperty("Connection", "keep-alive");
                    conn.setConnectTimeout(4000);
                    conn.setReadTimeout(12000);
                    activeStreamConn = conn;

                    int code = conn.getResponseCode();
                    if (code < 200 || code >= 300) {
                        throw new IllegalStateException("SSE HTTP " + code);
                    }
                    listener.onConnected();

                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                        String eventType = "message";
                        StringBuilder dataBuf = new StringBuilder();
                        String line;
                        while (streaming.get() && (line = reader.readLine()) != null) {
                            if (line.isEmpty()) {
                                if (dataBuf.length() > 0) {
                                    dispatchSseEvent(eventType, dataBuf.toString().trim(), listener);
                                    dataBuf.setLength(0);
                                }
                                eventType = "message";
                            } else if (line.startsWith("event:")) {
                                eventType = line.substring(6).trim();
                            } else if (line.startsWith("data:")) {
                                if (dataBuf.length() > 0) dataBuf.append('\n');
                                dataBuf.append(line.substring(5).trim());
                            }
                        }
                    }
                } catch (Exception e) {
                    if (streaming.get()) {
                        listener.onDisconnected(e.getMessage() != null ? e.getMessage() : "Mất kết nối SSE");
                    }
                } finally {
                    if (conn != null) conn.disconnect();
                    activeStreamConn = null;
                }

                if (streaming.get()) {
                    try {
                        Thread.sleep(800);
                    } catch (InterruptedException ignored) {
                        break;
                    }
                }
            }
        }, "SmartCane-SSE");
        streamThread.start();
    }

    public void stopSseStream() {
        streaming.set(false);
        HttpURLConnection conn = activeStreamConn;
        if (conn != null) {
            try { conn.disconnect(); } catch (Exception ignored) {}
        }
        Thread t = streamThread;
        if (t != null) {
            t.interrupt();
        }
    }

    private void dispatchSseEvent(String type, String rawData, StreamListener listener) {
        try {
            if ("telemetry".equals(type)) {
                listener.onTelemetry(new JSONObject(rawData));
            } else if ("incident".equals(type)) {
                listener.onIncident(new JSONObject(rawData));
            } else if ("status".equals(type)) {
                listener.onStatus(new JSONObject(rawData));
            }
        } catch (Exception ignored) {
        }
    }

    private void getJsonObject(String urlStr, Callback<JSONObject> cb) {
        executor.execute(() -> {
            HttpURLConnection conn = null;
            try {
                conn = openGet(urlStr, 5000);
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    cb.onError("HTTP " + code);
                    return;
                }
                cb.onSuccess(new JSONObject(readAll(conn.getInputStream())));
            } catch (Exception e) {
                cb.onError(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static HttpURLConnection openGet(String urlStr, int timeoutMs) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setUseCaches(false);
        conn.setRequestProperty("Cache-Control", "no-cache");
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        return conn;
    }

    private static String readAll(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    public void shutdown() {
        stopSseStream();
        executor.shutdownNow();
    }
}
