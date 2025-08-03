package com.ainulrokhman.simosu.repositories;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Repository ini sekarang hanya mendengarkan perubahan data di Firebase Realtime Database.
 */
public class DataRepository {
    private static final String TAG = "DataRepository";
    private final DatabaseReference sensorLogsRef;
    private final DatabaseReference logsBySensorRef;
    private final Handler mainThreadHandler = new Handler(Looper.getMainLooper());
    private ChildEventListener dataUpdateListener; // Listener untuk update realtime

    // --- Definisi Callback ---
    public interface OnNewDataCallback {
        void onNewDataReceived(); // Sinyal bahwa ada data baru
    }

    public interface OnDataLoadedCallback {
        void onDataLoaded(List<Map<String, Object>> logs);
    }

    public interface OnSensorIdsLoadedCallback {
        void onIdsLoaded(List<String> sensorIds);
    }

    // --- Constructor ---
    public DataRepository() {
        // Dapatkan instance dan referensi ke root database
        DatabaseReference rootRef = FirebaseDatabase.getInstance().getReference();
        this.sensorLogsRef = rootRef.child("sensor_logs");
        this.logsBySensorRef = rootRef.child("logs_by_sensor");
    }

    // --- Metode Listener Realtime ---

    /**
     * Memasang listener yang akan aktif setiap kali ada data baru ditambahkan ke 'sensor_logs'.
     * @param callback Callback yang akan dipanggil untuk memberi sinyal ke UI.
     */
    public void attachDataUpdateListener(OnNewDataCallback callback) {
        if (dataUpdateListener == null) {
            dataUpdateListener = new ChildEventListener() {
                @Override
                public void onChildAdded(@NonNull DataSnapshot snapshot, @Nullable String previousChildName) {
                    // Ada data baru, kirim sinyal!
                    Log.d(TAG, "Data baru terdeteksi di Firebase. Mengirim sinyal update.");
                    mainThreadHandler.post(callback::onNewDataReceived);
                }
                // Metode lain bisa diabaikan untuk kasus ini
                @Override public void onChildChanged(@NonNull DataSnapshot snapshot, @Nullable String previousChildName) {}
                @Override public void onChildRemoved(@NonNull DataSnapshot snapshot) {}
                @Override public void onChildMoved(@NonNull DataSnapshot snapshot, @Nullable String previousChildName) {}
                @Override public void onCancelled(@NonNull DatabaseError error) {
                    Log.w(TAG, "Listener data update dibatalkan.", error.toException());
                }
            };
            // Dengarkan hanya untuk anak (data) baru yang ditambahkan
            sensorLogsRef.addChildEventListener(dataUpdateListener);
        }
    }

    /**
     * Melepaskan listener untuk mencegah memory leak.
     */
    public void detachDataUpdateListener() {
        if (dataUpdateListener != null) {
            sensorLogsRef.removeEventListener(dataUpdateListener);
            dataUpdateListener = null;
        }
    }

    // --- Metode Pengambilan Data (Fetch) ---

    /**
     * Mengambil data historis dari Realtime Database untuk ditampilkan di grafik.
     * Ini tetap merupakan operasi sekali ambil (one-time fetch).
     */
    public void getHistoricalData(String sensorId, long startTime, long endTime, OnDataLoadedCallback callback) {
        logsBySensorRef.child(sensorId)
                .orderByChild("timestamp")
                .startAt(startTime)
                .endAt(endTime)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        List<Map<String, Object>> logs = new ArrayList<>();
                        for (DataSnapshot childSnapshot : snapshot.getChildren()) {
                            Map<String, Object> log = (Map<String, Object>) childSnapshot.getValue();
                            Object tempObj = log.get("temperature");
                            if (tempObj instanceof Long) {
                                log.put("temperature", ((Long) tempObj).doubleValue());
                            }
                            if (log != null) logs.add(log);
                        }
                        mainThreadHandler.post(() -> callback.onDataLoaded(logs));
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.e(TAG, "Gagal memuat data historis", error.toException());
                    }
                });
    }

    /**
     * Mengambil data terakhir dari setiap sensor.
     * Digunakan oleh MainActivity untuk me-refresh RecyclerView.
     */
    public void getLatestSensorData(OnDataLoadedCallback callback) {
        getDistinctSensorIds(sensorIds -> {
            if (sensorIds == null || sensorIds.isEmpty()) {
                callback.onDataLoaded(new ArrayList<>());
                return;
            }

            List<Map<String, Object>> latestLogs = new ArrayList<>();
            AtomicInteger counter = new AtomicInteger(sensorIds.size());

            for (String id : sensorIds) {
                logsBySensorRef.child(id)
                        .orderByChild("timestamp")
                        .limitToLast(1)
                        .addListenerForSingleValueEvent(new ValueEventListener() {
                            @Override
                            public void onDataChange(@NonNull DataSnapshot snapshot) {
                                for (DataSnapshot child : snapshot.getChildren()) {
                                    Map<String, Object> log = (Map<String, Object>) child.getValue();
                                    if (log != null) {
                                        log.put("sensorId", id);
                                        latestLogs.add(log);
                                    }
                                }
                                if (counter.decrementAndGet() == 0) {
                                    mainThreadHandler.post(() -> callback.onDataLoaded(latestLogs));
                                }
                            }
                            @Override public void onCancelled(@NonNull DatabaseError error) {
                                Log.w(TAG, "Gagal mengambil data terakhir untuk sensor: " + id, error.toException());
                                if (counter.decrementAndGet() == 0) {
                                    mainThreadHandler.post(() -> callback.onDataLoaded(latestLogs));
                                }
                            }
                        });
            }
        });
    }

    /**
     * Mengambil semua ID sensor yang unik.
     */
    public void getDistinctSensorIds(OnSensorIdsLoadedCallback callback) {
        logsBySensorRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Set<String> sensorIds = new HashSet<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    sensorIds.add(child.getKey());
                }
                mainThreadHandler.post(() -> callback.onIdsLoaded(new ArrayList<>(sensorIds)));
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                Log.w(TAG, "Gagal mengambil ID sensor", error.toException());
            }
        });
    }
}
