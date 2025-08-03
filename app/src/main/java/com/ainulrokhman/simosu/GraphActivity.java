package com.ainulrokhman.simosu;

import android.app.DatePickerDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.widget.Button;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.ainulrokhman.simosu.repositories.DataRepository;
import com.ainulrokhman.simosu.utils.CustomMarkerView;
import com.ainulrokhman.simosu.utils.TimestampAxisFormatter;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.components.Legend;
import com.github.mikephil.charting.components.LimitLine;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.interfaces.datasets.ILineDataSet;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

public class GraphActivity extends BaseActivity implements DataRepository.OnDataLoadedCallback, DataRepository.OnSensorIdsLoadedCallback {

    private LineChart lineChart;
    private DataRepository dataRepository;
    private Button btnStartDate, btnEndDate;
    private ChipGroup chipGroupSensors;
    private final Calendar startDate = Calendar.getInstance();
    private final Calendar endDate = Calendar.getInstance();
    private final SimpleDateFormat buttonDateFormat = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());
    private final int[] sensorColors = {Color.BLUE, Color.RED, Color.GREEN, Color.MAGENTA, Color.CYAN};
    private final Map<String, Integer> sensorColorMap = new HashMap<>();
    private List<Map<String, Object>> currentlyLoadedLogs = new ArrayList<>();

    // PERBAIKAN 1: Satu BroadcastReceiver untuk menangani semua sinyal
    private final BroadcastReceiver appUpdateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;

            switch (intent.getAction()) {
                case MainActivity.ACTION_DATA_UPDATED:
                    Log.d("GraphActivity", "Menerima sinyal update data, memuat ulang grafik...");
                    loadGraphData();
                    break;
                case SettingsActivity.ACTION_SETTINGS_UPDATED:
                    Log.d("GraphActivity", "Menerima sinyal update pengaturan, memperbarui garis batas...");
                    updateLimitLines();
                    break;
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_graph);
        toolbar.setTitle("Grafik Historis");

        // Inisialisasi View
        lineChart = findViewById(R.id.line_chart);
        btnStartDate = findViewById(R.id.btn_start_date);
        btnEndDate = findViewById(R.id.btn_end_date);
        chipGroupSensors = findViewById(R.id.chip_group_sensors);

        // Inisialisasi Repository
        dataRepository = new DataRepository();

        setupInitialState();
        setupListeners();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // PERBAIKAN 2: Daftarkan receiver untuk mendengarkan DUA sinyal
        IntentFilter filter = new IntentFilter();
        filter.addAction(MainActivity.ACTION_DATA_UPDATED);
        filter.addAction(SettingsActivity.ACTION_SETTINGS_UPDATED);
        ContextCompat.registerReceiver(this, appUpdateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);

        // Muat ulang data dan batas saat kembali ke halaman ini
        updateLimitLines();
        loadGraphData();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Hentikan pendaftaran receiver saat activity tidak terlihat
        unregisterReceiver(appUpdateReceiver);
    }

    private void setupInitialState() {
        endDate.setTimeInMillis(System.currentTimeMillis());
        endDate.set(Calendar.HOUR_OF_DAY, 23);
        endDate.set(Calendar.MINUTE, 59);
        endDate.set(Calendar.SECOND, 59);

        startDate.setTimeInMillis(System.currentTimeMillis());
        startDate.set(Calendar.HOUR_OF_DAY, 0);
        startDate.set(Calendar.MINUTE, 0);
        startDate.set(Calendar.SECOND, 0);
        startDate.set(Calendar.MILLISECOND, 0);

        updateDateButtons();
        setupChartStyle();

        // Muat ID sensor untuk membuat filter
        dataRepository.getDistinctSensorIds(this);
    }

    private void setupListeners() {
        btnStartDate.setOnClickListener(v -> showDatePicker(true));
        btnEndDate.setOnClickListener(v -> showDatePicker(false));
    }

    private void setupChartStyle() {
        lineChart.getDescription().setEnabled(false);
        lineChart.setDrawGridBackground(false);

        CustomMarkerView mv = new CustomMarkerView(this, R.layout.custom_marker_view);
        mv.setChartView(lineChart);
        lineChart.setMarker(mv);

        lineChart.setNoDataText("Pilih filter untuk melihat data.");
        lineChart.setNoDataTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.BLACK));

        lineChart.setDragEnabled(true);
        lineChart.setPinchZoom(true);
        lineChart.setScaleYEnabled(false);
        lineChart.setScaleXEnabled(true);

        int textColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);

        YAxis leftAxis = lineChart.getAxisLeft();
        lineChart.getAxisRight().setEnabled(false);
        leftAxis.setDrawGridLines(true);
        leftAxis.setGridColor(ContextCompat.getColor(this, com.google.android.material.R.color.material_on_surface_disabled));
        leftAxis.setTextColor(textColor);

        XAxis xAxis = lineChart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setLabelRotationAngle(-45);
        xAxis.setLabelCount(6, true);
        xAxis.setGranularity(1f);
        xAxis.setGranularityEnabled(true);
        xAxis.setDrawGridLines(false);
        xAxis.setTextColor(textColor);

        Legend legend = lineChart.getLegend();
        legend.setForm(Legend.LegendForm.LINE);
        legend.setVerticalAlignment(Legend.LegendVerticalAlignment.TOP);
        legend.setHorizontalAlignment(Legend.LegendHorizontalAlignment.CENTER);
        legend.setOrientation(Legend.LegendOrientation.HORIZONTAL);
        legend.setDrawInside(false);
        legend.setTextColor(textColor);

        // Panggil metode ini untuk mengatur garis batas awal
        updateLimitLines();
    }

    /**
     * Metode baru untuk membaca SharedPreferences dan memperbarui garis batas di grafik.
     */
    private void updateLimitLines() {
        YAxis leftAxis = lineChart.getAxisLeft();
        int textColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int errorColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorError, Color.RED);

        SharedPreferences settings = getSharedPreferences(SettingsActivity.PREFS_NAME, MODE_PRIVATE);
        float upperLimitValue = settings.getFloat(SettingsActivity.KEY_UPPER_LIMIT, 32.0f);
        float lowerLimitValue = settings.getFloat(SettingsActivity.KEY_LOWER_LIMIT, 26.0f);

        leftAxis.setAxisMinimum(lowerLimitValue - 2f);
        leftAxis.setAxisMaximum(upperLimitValue + 2f);

        leftAxis.removeAllLimitLines();
        LimitLine upperLimit = new LimitLine(upperLimitValue, "Batas Atas");
        upperLimit.setLineWidth(2f);
        upperLimit.setLineColor(errorColor);
        upperLimit.setTextColor(textColor);
        upperLimit.enableDashedLine(10f, 10f, 0f);
        upperLimit.setLabelPosition(LimitLine.LimitLabelPosition.RIGHT_TOP);
        upperLimit.setTextSize(10f);

        LimitLine lowerLimit = new LimitLine(lowerLimitValue, "Batas Bawah");
        lowerLimit.setLineWidth(2f);
        lowerLimit.setLineColor(errorColor);
        lowerLimit.setTextColor(textColor);
        lowerLimit.enableDashedLine(10f, 10f, 0f);
        lowerLimit.setLabelPosition(LimitLine.LimitLabelPosition.RIGHT_BOTTOM);
        lowerLimit.setTextSize(10f);

        leftAxis.addLimitLine(upperLimit);
        leftAxis.addLimitLine(lowerLimit);
        leftAxis.setDrawLimitLinesBehindData(true);

        lineChart.invalidate(); // Refresh grafik untuk menampilkan perubahan
    }


    @Override
    public void onIdsLoaded(List<String> sensorIds) {
        chipGroupSensors.removeAllViews();
        SharedPreferences prefs = getSharedPreferences("SensorLabels", MODE_PRIVATE);

        sensorColorMap.clear();
        int colorIndex = 0;
        for (String id : sensorIds) {
            sensorColorMap.put(id, sensorColors[colorIndex % sensorColors.length]);
            colorIndex++;

            Chip chip = (Chip) LayoutInflater.from(this).inflate(R.layout.item_chip_filter, chipGroupSensors, false);
            String label = prefs.getString(id, id);
            chip.setText(label);
            chip.setChecked(true);
            chip.setTag(id);
            chip.setOnCheckedChangeListener((buttonView, isChecked) -> updateChart(currentlyLoadedLogs));
            chipGroupSensors.addView(chip);
        }
        loadGraphData();
    }

    private void loadGraphData() {
        List<String> selectedSensorIds = getSelectedSensorIds();
        if (selectedSensorIds.isEmpty()) {
            Toast.makeText(this, "Pilih setidaknya satu sensor.", Toast.LENGTH_SHORT).show();
            updateChart(new ArrayList<>()); // Kirim list kosong untuk membersihkan grafik
            return;
        }

        long startTimeMillis = startDate.getTimeInMillis();
        long endTimeMillis = endDate.getTimeInMillis();

        Toast.makeText(this, "Memuat data...", Toast.LENGTH_SHORT).show();

        final List<Map<String, Object>> allLogs = new ArrayList<>();
        final AtomicInteger counter = new AtomicInteger(selectedSensorIds.size());

        for (String sensorId : selectedSensorIds) {
            dataRepository.getHistoricalData(sensorId, startTimeMillis, endTimeMillis, logs -> {
                for (Map<String, Object> log : logs) {
                    log.put("sensorId", sensorId);
                }
                allLogs.addAll(logs);

                if (counter.decrementAndGet() == 0) {
                    onDataLoaded(allLogs);
                }
            });
        }
    }

    @Override
    public void onDataLoaded(List<Map<String, Object>> logs) {
        this.currentlyLoadedLogs = logs;
        updateChart(this.currentlyLoadedLogs);
    }

    private void updateChart(List<Map<String, Object>> logs) {
        List<String> selectedSensorIds = getSelectedSensorIds();

        if (logs == null || logs.isEmpty() || selectedSensorIds.isEmpty()) {
            lineChart.clear();
            lineChart.invalidate();
            return;
        }

        List<Map<String, Object>> filteredLogs = logs.stream()
                .filter(log -> selectedSensorIds.contains(log.get("sensorId")))
                .collect(Collectors.toList());

        if (filteredLogs.isEmpty()) {
            lineChart.clear();
            lineChart.invalidate();
            return;
        }

        filteredLogs.sort(Comparator.comparingLong(log -> (long) log.get("timestamp")));
        Log.d("GraphActivity", "Total data setelah diurutkan: " + filteredLogs.size());

        long referenceTimestamp = (long) filteredLogs.get(0).get("timestamp");
        lineChart.getXAxis().setValueFormatter(new TimestampAxisFormatter(referenceTimestamp));

        Map<String, List<Entry>> dataBySensor = new HashMap<>();
        for (Map<String, Object> log : filteredLogs) {
            String sensorId = (String) log.get("sensorId");
            if (sensorId == null) continue;

            long timestamp = (long) log.get("timestamp");
            double suhu = (double) log.get("temperature");

            dataBySensor.computeIfAbsent(sensorId, k -> new ArrayList<>());
            float xValue = timestamp - referenceTimestamp;
            dataBySensor.get(sensorId).add(new Entry(xValue, (float) suhu));
        }

        Log.d("GraphActivity", "Jumlah sensor yang akan digambar: " + dataBySensor.size());

        ArrayList<ILineDataSet> dataSets = new ArrayList<>();
        SharedPreferences prefs = getSharedPreferences("SensorLabels", MODE_PRIVATE);

        for (Map.Entry<String, List<Entry>> entry : dataBySensor.entrySet()) {
            String sensorId = entry.getKey();
            String label = prefs.getString(sensorId, sensorId);

            LineDataSet dataSet = new LineDataSet(entry.getValue(), label);

            int color = sensorColorMap.getOrDefault(sensorId, Color.GRAY);
            dataSet.setColor(color);

            dataSet.setLineWidth(2.5f);

            boolean drawCircles = entry.getValue().size() < 100;
            dataSet.setDrawCircles(drawCircles);
            dataSet.setCircleRadius(4f);
            dataSet.setCircleColor(color);

            dataSet.setDrawValues(false);
            dataSet.setMode(LineDataSet.Mode.CUBIC_BEZIER);
            dataSet.setHighLightColor(Color.DKGRAY);
            dataSets.add(dataSet);
        }

        LineData lineData = new LineData(dataSets);
        lineChart.setData(lineData);
        lineChart.invalidate();
    }

    private List<String> getSelectedSensorIds() {
        List<String> selectedIds = new ArrayList<>();
        for (int i = 0; i < chipGroupSensors.getChildCount(); i++) {
            Chip chip = (Chip) chipGroupSensors.getChildAt(i);
            if (chip.isChecked()) {
                selectedIds.add(chip.getTag().toString());
            }
        }
        return selectedIds;
    }

    private void showDatePicker(boolean isStart) {
        Calendar calendar = isStart ? startDate : endDate;
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            calendar.set(year, month, dayOfMonth);
            if (isStart) {
                calendar.set(Calendar.HOUR_OF_DAY, 0);
                calendar.set(Calendar.MINUTE, 0);
                calendar.set(Calendar.SECOND, 0);
            } else {
                calendar.set(Calendar.HOUR_OF_DAY, 23);
                calendar.set(Calendar.MINUTE, 59);
                calendar.set(Calendar.SECOND, 59);
            }
            updateDateButtons();
            loadGraphData();
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void updateDateButtons() {
        btnStartDate.setText(buttonDateFormat.format(startDate.getTime()));
        btnEndDate.setText(buttonDateFormat.format(endDate.getTime()));
    }
}
