package com.ainulrokhman.simosu.utils;

import com.github.mikephil.charting.formatter.ValueFormatter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Formatter yang diubah untuk menangani timestamp referensi.
 */
public class TimestampAxisFormatter extends ValueFormatter {

    private final SimpleDateFormat dateFormat;
    private final Date date = new Date();
    private final long referenceTimestamp; // Timestamp awal sebagai referensi

    // Constructor diubah untuk menerima timestamp referensi
    public TimestampAxisFormatter(long referenceTimestamp) {
        this.dateFormat = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
        this.referenceTimestamp = referenceTimestamp;
    }

    @Override
    public String getFormattedValue(float value) {
        // 'value' sekarang adalah selisih waktu dalam milidetik.
        long originalTimestamp = referenceTimestamp + (long) value;

        // --- PERBAIKAN DI SINI ---
        // Buat objek Date baru setiap kali metode ini dipanggil.
        // Ini mencegah semua label menggunakan nilai waktu yang sama.
        Date date = new Date(originalTimestamp);

        return dateFormat.format(date);
    }
}
