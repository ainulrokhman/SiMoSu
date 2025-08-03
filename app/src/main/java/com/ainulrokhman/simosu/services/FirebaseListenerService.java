package com.ainulrokhman.simosu.services;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.ainulrokhman.simosu.MainActivity;
import com.ainulrokhman.simosu.R;
import com.ainulrokhman.simosu.SettingsActivity;
import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class FirebaseListenerService extends Service {

    private static final String TAG = "FirebaseListenerService";
    private static final int SERVICE_NOTIFICATION_ID = 1;
    private static final int WARNING_NOTIFICATION_ID = 2; // ID terpisah untuk notifikasi peringatan
    private static final String SERVICE_CHANNEL_ID = "DataFetchingChannel";
    private static final String WARNING_CHANNEL_ID = "WarningChannel"; // Channel terpisah untuk peringatan
    private static final long DEBOUNCE_DELAY_MS = 1000; // Tunggu 1 detik

    private DatabaseReference sensorLogsRef;
    private ChildEventListener dataListener;

    private final Handler debounceHandler = new Handler(Looper.getMainLooper());
    private final Runnable broadcastRunnable = () -> {
        Log.d(TAG, "Waktu tunggu selesai. Mengirim satu sinyal update.");
        Intent intent = new Intent(MainActivity.ACTION_DATA_UPDATED);
        intent.setPackage(getPackageName());
        sendBroadcast(intent);
    };

    @Override
    public void onCreate() {
        super.onCreate();
        sensorLogsRef = FirebaseDatabase.getInstance().getReference("sensor_logs");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createNotificationChannels();
        startForeground(SERVICE_NOTIFICATION_ID, createServiceNotification());
        Log.d(TAG, "Service dimulai, memasang listener ke Firebase...");
        attachDataListener();
        return START_STICKY;
    }

    private void attachDataListener() {
        if (dataListener == null) {
            dataListener = new ChildEventListener() {
                @Override
                public void onChildAdded(@NonNull DataSnapshot snapshot, @Nullable String previousChildName) {
                    Log.d(TAG, "Data baru terdeteksi. Mereset waktu tunggu...");
                    debounceHandler.removeCallbacks(broadcastRunnable);
                    debounceHandler.postDelayed(broadcastRunnable, DEBOUNCE_DELAY_MS);

                    // Periksa data baru untuk peringatan suhu
                    checkForTemperatureAlerts(snapshot);
                }

                @Override public void onChildChanged(@NonNull DataSnapshot snapshot, @Nullable String previousChildName) {}
                @Override public void onChildRemoved(@NonNull DataSnapshot snapshot) {}
                @Override public void onChildMoved(@NonNull DataSnapshot snapshot, @Nullable String previousChildName) {}
                @Override public void onCancelled(@NonNull DatabaseError error) {
                    Log.w(TAG, "Listener data update dibatalkan.", error.toException());
                }
            };
            sensorLogsRef.addChildEventListener(dataListener);
        }
    }

    /**
     * Memeriksa data yang baru masuk dan menampilkan notifikasi jika suhu melebihi batas.
     * @param snapshot DataSnapshot dari data log yang baru ditambahkan.
     */
    private void checkForTemperatureAlerts(DataSnapshot snapshot) {
        // 1. Baca pengaturan batas dari SharedPreferences
        SharedPreferences settingsPrefs = getSharedPreferences(SettingsActivity.PREFS_NAME, MODE_PRIVATE);
        float upperLimit = settingsPrefs.getFloat(SettingsActivity.KEY_UPPER_LIMIT, 32.0f);
        float lowerLimit = settingsPrefs.getFloat(SettingsActivity.KEY_LOWER_LIMIT, 26.0f);

        // 2. Baca label sensor dari SharedPreferences
        SharedPreferences labelsPrefs = getSharedPreferences("SensorLabels", MODE_PRIVATE);

        // 3. Loop melalui data sensor di dalam snapshot
        DataSnapshot readingsSnapshot = snapshot.child("readings");
        List<String> alertMessages = new ArrayList<>();

        for (DataSnapshot sensorSnapshot : readingsSnapshot.getChildren()) {
            String sensorId = sensorSnapshot.getKey();
            Object tempObj = sensorSnapshot.getValue();
            if (sensorId == null || tempObj == null) continue;

            double suhu = 0.0;
            if (tempObj instanceof Double) {
                suhu = (Double) tempObj;
            } else if (tempObj instanceof Long) {
                suhu = ((Long) tempObj).doubleValue();
            }

            String label = labelsPrefs.getString(sensorId, sensorId);

            // 4. Cek apakah suhu di luar batas
            if (suhu > upperLimit) {
                alertMessages.add(String.format(Locale.getDefault(), "%s: %.1f°C (di atas batas)", label, suhu));
            } else if (suhu < lowerLimit) {
                alertMessages.add(String.format(Locale.getDefault(), "%s: %.1f°C (di bawah batas)", label, suhu));
            }
        }

        // 5. Jika ada pesan peringatan, tampilkan notifikasi
        if (!alertMessages.isEmpty()) {
            String notificationContent = String.join("\n", alertMessages);
            showWarningNotification(notificationContent);
        }
    }

    /**
     * Menampilkan notifikasi peringatan dengan prioritas tinggi.
     */
    private void showWarningNotification(String content) {
        Intent notificationIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 1, notificationIntent, PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(this, WARNING_CHANNEL_ID)
                .setContentTitle("Peringatan Suhu!")
                .setContentText(content)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(content)) // Agar teks panjang bisa dibaca
                .setSmallIcon(R.drawable.ic_warning) // Pastikan Anda punya ikon ini
                .setContentIntent(pendingIntent)
                .setAutoCancel(true) // Notifikasi hilang saat diklik
                .build();

        NotificationManagerCompat notificationManager = NotificationManagerCompat.from(this);

        // --- PERBAIKAN DI SINI ---
        // Periksa izin sebelum menampilkan notifikasi (wajib untuk Android 13+)
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            // Jika izin tidak diberikan, jangan lakukan apa-apa.
            // Di service, kita tidak bisa meminta izin secara langsung.
            Log.w(TAG, "Izin notifikasi tidak diberikan. Peringatan tidak ditampilkan.");
            return;
        }
        notificationManager.notify(WARNING_NOTIFICATION_ID, notification);
    }


    @Override
    public void onDestroy() {
        super.onDestroy();
        if (dataListener != null) {
            sensorLogsRef.removeEventListener(dataListener);
        }
        debounceHandler.removeCallbacks(broadcastRunnable);
        Log.d(TAG, "Service dihentikan.");
    }

    private Notification createServiceNotification() {
        Intent notificationIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
                .setContentTitle("Monitoring Suhu")
                .setContentText("Mendengarkan update data sensor secara real-time.")
                .setSmallIcon(R.drawable.ic_thermometer)
                .setContentIntent(pendingIntent)
                .build();
    }

    private void createNotificationChannels() {
        // Channel untuk service yang berjalan
        NotificationChannel serviceChannel = new NotificationChannel(
                SERVICE_CHANNEL_ID,
                "Layanan Monitoring",
                NotificationManager.IMPORTANCE_DEFAULT
        );

        // Channel untuk notifikasi peringatan
        NotificationChannel warningChannel = new NotificationChannel(
                WARNING_CHANNEL_ID,
                "Peringatan Suhu",
                NotificationManager.IMPORTANCE_HIGH // Prioritas tinggi agar muncul sebagai pop-up
        );

        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(serviceChannel);
        manager.createNotificationChannel(warningChannel);
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
