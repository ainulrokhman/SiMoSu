package com.ainulrokhman.simosu;
import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.ainulrokhman.simosu.adapters.SensorAdapter;
import com.ainulrokhman.simosu.repositories.DataRepository;
import com.ainulrokhman.simosu.services.FirebaseListenerService;

import java.util.List;
import java.util.Map;

// Kembalikan OnNewDataCallback jika diperlukan, tapi untuk broadcast tidak perlu
public class MainActivity extends BaseActivity implements DataRepository.OnDataLoadedCallback, SensorAdapter.OnEditLabelListener {

    public static final String ACTION_DATA_UPDATED = "com.ainulrokhman.simosu.DATA_UPDATED";
    private static final String TAG = "MainActivity";
    private DataRepository dataRepository;
    private SensorAdapter sensorAdapter;
    private TextView tvStatus;

    // --- PERBAIKAN 1: Buat launcher untuk meminta izin ---
    private final ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    Log.d(TAG, "Izin notifikasi diberikan.");
                    // Anda bisa memulai service di sini jika izin baru diberikan
                    startFirebaseListenerService();
                } else {
                    Log.w(TAG, "Izin notifikasi ditolak.");
                    Toast.makeText(this, "Peringatan suhu tidak akan muncul tanpa izin notifikasi.", Toast.LENGTH_LONG).show();
                }
            });

    // Tambahkan kembali BroadcastReceiver
    private final BroadcastReceiver dataUpdateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (ACTION_DATA_UPDATED.equals(intent.getAction())) {
                Log.d(TAG, "Menerima sinyal update, memuat data terbaru...");
                loadLatestData();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        toolbar.setTitle("Monitoring Suhu");

        tvStatus = findViewById(R.id.tv_connection_status);
        Button btnViewGraph = findViewById(R.id.btn_view_graph);
        RecyclerView recyclerView = findViewById(R.id.rv_sensors);

        sensorAdapter = new SensorAdapter(this, this);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(sensorAdapter);

        // Inisialisasi Repository
        dataRepository = new DataRepository();

        btnViewGraph.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, GraphActivity.class);
            startActivity(intent);
        });

        // Pastikan service yang mendengarkan Firebase dimulai
        startFirebaseListenerService();
        askNotificationPermission();
    }

    @Override
    protected void onStart() {
        super.onStart();
        // Daftarkan receiver untuk mendengarkan update saat halaman ini aktif
        ContextCompat.registerReceiver(this, dataUpdateReceiver, new IntentFilter(ACTION_DATA_UPDATED), ContextCompat.RECEIVER_NOT_EXPORTED);
        // Muat data terakhir sekali saat activity dimulai atau kembali aktif
        loadLatestData();
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Hentikan pendaftaran receiver untuk mencegah memory leak
        unregisterReceiver(dataUpdateReceiver);
    }

    private void startFirebaseListenerService() {
        Intent serviceIntent = new Intent(this, FirebaseListenerService.class);
        ContextCompat.startForegroundService(this, serviceIntent);
    }

    private void loadLatestData() {
        tvStatus.setText("Memuat data terakhir...");
        dataRepository.getLatestSensorData(this);
    }

    // Callback dari Repository setelah data terakhir berhasil diambil
    @Override
    public void onDataLoaded(List<Map<String, Object>> logs) {
        sensorAdapter.updateData(logs);
        tvStatus.setText("Menampilkan " + logs.size() + " sensor aktif");
    }

    // Callback dari Adapter saat ikon edit di-klik
    @Override
    public void onEditLabelClicked(String sensorId, String currentLabel) {
        showEditLabelDialog(sensorId, currentLabel);
    }

    // --- PERBAIKAN 3: Metode baru untuk meminta izin notifikasi ---
    private void askNotificationPermission() {
        // Hanya perlu untuk Android 13 (API 33) ke atas
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED) {
                // Izin sudah diberikan, langsung mulai service
                Log.d(TAG, "Izin notifikasi sudah ada. Memulai service...");
                startFirebaseListenerService();
            } else {
                // Jika belum, minta izin kepada pengguna
                Log.d(TAG, "Meminta izin notifikasi...");
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        } else {
            // Untuk versi Android di bawah 13, izin tidak diperlukan, langsung mulai service
            startFirebaseListenerService();
        }
    }

    private void showEditLabelDialog(String sensorId, String currentLabel) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Ubah Label Sensor");
        builder.setMessage("ID Sensor: " + sensorId);

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setHint("Contoh: Sensor Tengah");
        input.setText(currentLabel);
        builder.setView(input);

        builder.setPositiveButton("Simpan", (dialog, which) -> {
            String newLabel = input.getText().toString().trim();
            if (!newLabel.isEmpty()) {
                saveLabel(sensorId, newLabel);
                loadLatestData(); // Muat ulang data untuk menampilkan label baru
            } else {
                Toast.makeText(this, "Label tidak boleh kosong", Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton("Batal", (dialog, which) -> dialog.cancel());
        builder.show();
    }

    private void saveLabel(String sensorId, String label) {
        SharedPreferences prefs = getSharedPreferences("SensorLabels", MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putString(sensorId, label);
        editor.apply();
        Toast.makeText(this, "Label disimpan!", Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        return super.onOptionsItemSelected(item);
    }
}
