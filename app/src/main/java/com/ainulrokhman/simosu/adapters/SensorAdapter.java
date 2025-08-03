package com.ainulrokhman.simosu.adapters;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.ainulrokhman.simosu.R;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class SensorAdapter extends RecyclerView.Adapter<SensorAdapter.ViewHolder> {
    private final List<Map<String, Object>> logs = new ArrayList<>();
    private final OnEditLabelListener editLabelListener;
    private final Context context;

    public interface OnEditLabelListener {
        void onEditLabelClicked(String sensorId, String currentLabel);
    }

    public SensorAdapter(Context context, OnEditLabelListener listener) {
        this.context = context;
        this.editLabelListener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_sensor_reading, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Map<String, Object> currentLog = logs.get(position);

        String sensorId = String.valueOf(currentLog.get("sensorId"));
        Object tempObj = currentLog.get("temperature");

        if (sensorId == null || tempObj == null) {
            return;
        }

        // --- PERBAIKAN DI SINI ---
        // Cek tipe data suhu dan konversi dengan aman
        double suhu = 0.0;
        if (tempObj instanceof Double) {
            suhu = (Double) tempObj;
        } else if (tempObj instanceof Long) {
            suhu = ((Long) tempObj).doubleValue();
        }

        SharedPreferences prefs = context.getSharedPreferences("SensorLabels", Context.MODE_PRIVATE);
        String label = prefs.getString(sensorId, sensorId);

        holder.tvSensorLabel.setText(label);
        holder.tvSensorIdSmall.setText(sensorId);
        holder.tvSuhu.setText(String.format(Locale.getDefault(), "%.1f °C", suhu));

        holder.ivEditLabel.setOnClickListener(v -> {
            if (editLabelListener != null) {
                editLabelListener.onEditLabelClicked(sensorId, label);
            }
        });
    }

    @Override
    public int getItemCount() {
        return logs.size();
    }

    public void updateData(List<Map<String, Object>> newData) {
        logs.clear();
        if (newData != null) {
            logs.addAll(newData);
        }
        notifyDataSetChanged();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvSensorLabel, tvSensorIdSmall, tvSuhu;
        ImageView ivEditLabel;

        public ViewHolder(View view) {
            super(view);
            tvSensorLabel = view.findViewById(R.id.tv_sensor_label);
            tvSensorIdSmall = view.findViewById(R.id.tv_sensor_id_small);
            tvSuhu = view.findViewById(R.id.tv_suhu);
            ivEditLabel = view.findViewById(R.id.iv_edit_label);
        }
    }
}
