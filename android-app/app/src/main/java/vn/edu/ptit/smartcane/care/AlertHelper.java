package vn.edu.ptit.smartcane.care;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import java.util.Locale;

public class AlertHelper {
    private static final String CHANNEL_ID = "smartcane_emergency_channel";
    private static final int NOTIFICATION_ID = 1001;

    private final Context context;
    private final Vibrator vibrator;
    private Ringtone currentRingtone;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private long lastAlertMs = 0L;

    @SuppressWarnings("deprecation")
    public AlertHelper(Context context) {
        this.context = context.getApplicationContext();
        this.vibrator = (Vibrator) this.context.getSystemService(Context.VIBRATOR_SERVICE);
        createChannel();
        initTts();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Cảnh báo khẩn cấp Smart Cane",
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Thông báo SOS và cảnh báo gậy đổ từ Smart Cane IoT");
            channel.enableVibration(true);
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void initTts() {
        tts = new TextToSpeech(context, status -> {
            if (status == TextToSpeech.SUCCESS && tts != null) {
                int res = tts.setLanguage(new Locale("vi", "VN"));
                ttsReady = (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED);
            }
        });
    }

    public void triggerEmergencyAlert(String title, String message, boolean soundVibrate, boolean speak) {
        long now = System.currentTimeMillis();
        if (now - lastAlertMs < 4000L) {
            return;
        }
        lastAlertMs = now;

        postNotification(title, message);

        if (soundVibrate) {
            vibrateEmergency();
            startRingtone();
        }
        if (speak) {
            speakVietnamese(message);
        }
    }

    public void speakVietnamese(String text) {
        if (ttsReady && tts != null && text != null && !text.isEmpty()) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "smartcane_alert");
        }
    }

    @SuppressWarnings("deprecation")
    private void vibrateEmergency() {
        if (vibrator == null || !vibrator.hasVibrator()) return;
        long[] pattern = {0, 450, 200, 450, 200, 600};
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1));
        } else {
            vibrator.vibrate(pattern, -1);
        }
    }

    private void startRingtone() {
        try {
            stopRingtone();
            Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (uri == null) {
                uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            }
            if (uri != null) {
                currentRingtone = RingtoneManager.getRingtone(context, uri);
                if (currentRingtone != null) {
                    currentRingtone.play();
                }
            }
        } catch (Exception ignored) {
        }
    }

    public void stopAlarm() {
        stopRingtone();
        if (vibrator != null) {
            vibrator.cancel();
        }
        if (tts != null) {
            tts.stop();
        }
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID);
    }

    private void stopRingtone() {
        try {
            if (currentRingtone != null && currentRingtone.isPlaying()) {
                currentRingtone.stop();
            }
        } catch (Exception ignored) {
        }
    }

    private void postNotification(String title, String message) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pending = PendingIntent.getActivity(
                context, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_app_logo)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setContentIntent(pending);

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build());
    }

    public void release() {
        stopAlarm();
        if (tts != null) {
            tts.shutdown();
            tts = null;
        }
    }
}
