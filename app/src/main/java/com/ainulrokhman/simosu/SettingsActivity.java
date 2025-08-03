package com.ainulrokhman.simosu;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.Toast;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.HashMap;
import java.util.Map;

public class SettingsActivity extends BaseActivity {

    // Kunci untuk SharedPreferences, dibuat public agar bisa diakses dari activity lain
    public static final String PREFS_NAME = "App_Settings";
    public static final String KEY_UPPER_LIMIT = "upperLimit";
    public static final String KEY_LOWER_LIMIT = "lowerLimit";
    public static final String KEY_INTERVAL = "intervalSeconds";
    // Aksi untuk siaran pembaruan pengaturan
    public static final String ACTION_SETTINGS_UPDATED = "com.ainulrokhman.simosu.SETTINGS_UPDATED";

    private TextInputEditText etUpper, etLower, etInterval;
    private DatabaseReference settingsRef; // Tambahkan referensi database

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        toolbar.setTitle("Pengaturan");

        // Inisialisasi referensi ke Firebase Realtime Database
        settingsRef = FirebaseDatabase.getInstance().getReference("settings");

        // Inisialisasi View
        etUpper = findViewById(R.id.et_upper_threshold);
        etLower = findViewById(R.id.et_lower_threshold);
        etInterval = findViewById(R.id.et_interval);
        Button btnSave = findViewById(R.id.btn_save_settings);

        loadSettings();

        btnSave.setOnClickListener(v -> saveSettings());
    }

    /**
     * Memuat nilai dari SharedPreferences dan menampilkannya di UI.
     */
    private void loadSettings() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        // Ambil nilai, berikan nilai default jika belum pernah disimpan
        float upperLimit = prefs.getFloat(KEY_UPPER_LIMIT, 32.0f);
        float lowerLimit = prefs.getFloat(KEY_LOWER_LIMIT, 26.0f);
        int interval = prefs.getInt(KEY_INTERVAL, 15);

        etUpper.setText(String.valueOf(upperLimit));
        etLower.setText(String.valueOf(lowerLimit));
        etInterval.setText(String.valueOf(interval));
    }

    /**
     * Menyimpan nilai dari UI ke SharedPreferences, Firebase, dan mengirim broadcast.
     */
    private void saveSettings() {
        try {
            float upperLimit = Float.parseFloat(etUpper.getText().toString());
            float lowerLimit = Float.parseFloat(etLower.getText().toString());
            int interval = Integer.parseInt(etInterval.getText().toString());

            if (upperLimit <= lowerLimit) {
                Toast.makeText(this, "Batas atas harus lebih besar dari batas bawah.", Toast.LENGTH_SHORT).show();
                return;
            }

            // 1. Simpan ke SharedPreferences untuk akses lokal yang cepat
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            SharedPreferences.Editor editor = prefs.edit();
            editor.putFloat(KEY_UPPER_LIMIT, upperLimit);
            editor.putFloat(KEY_LOWER_LIMIT, lowerLimit);
            editor.putInt(KEY_INTERVAL, interval);
            editor.apply();

            // 2. Siapkan data untuk Firebase
            Map<String, Object> settingsUpdate = new HashMap<>();
            settingsUpdate.put(KEY_UPPER_LIMIT, upperLimit);
            settingsUpdate.put(KEY_LOWER_LIMIT, lowerLimit);
            settingsUpdate.put(KEY_INTERVAL, interval);

            // 3. Simpan ke Firebase Realtime Database
            settingsRef.setValue(settingsUpdate)
                    .addOnSuccessListener(aVoid -> {
                        // 4. Kirim sinyal siaran HANYA SETELAH berhasil menyimpan ke Firebase
                        Intent intent = new Intent(ACTION_SETTINGS_UPDATED);
                        intent.setPackage(getPackageName());
                        sendBroadcast(intent);

                        Toast.makeText(SettingsActivity.this, "Pengaturan berhasil disimpan!", Toast.LENGTH_SHORT).show();
                        finish(); // Tutup activity setelah berhasil
                    })
                    .addOnFailureListener(e -> Toast.makeText(SettingsActivity.this, "Gagal menyimpan ke database: " + e.getMessage(), Toast.LENGTH_SHORT).show());

        } catch (NumberFormatException e) {
            Toast.makeText(this, "Pastikan semua kolom terisi dengan angka yang benar.", Toast.LENGTH_SHORT).show();
        }
    }
}
