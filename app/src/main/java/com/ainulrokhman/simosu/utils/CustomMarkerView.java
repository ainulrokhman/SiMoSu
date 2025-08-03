package com.ainulrokhman.simosu.utils;

import android.annotation.SuppressLint;
import android.content.Context;
import android.widget.TextView;
import com.ainulrokhman.simosu.R;
import com.github.mikephil.charting.components.MarkerView;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.highlight.Highlight;
import com.github.mikephil.charting.utils.MPPointF;
import java.util.Locale;

@SuppressLint("ViewConstructor")
public class CustomMarkerView extends MarkerView {

    private final TextView tvContent;

    public CustomMarkerView(Context context, int layoutResource) {
        super(context, layoutResource);
        // Temukan TextView dari layout custom_marker_view.xml
        tvContent = findViewById(R.id.tvContent);
    }

    // Metode ini dipanggil setiap kali marker digambar ulang
    @Override
    public void refreshContent(Entry e, Highlight highlight) {
        // Set nilai suhu ke TextView
        tvContent.setText(String.format(Locale.getDefault(), "%.1f °C", e.getY()));
        super.refreshContent(e, highlight);
    }

    // Metode ini mengatur posisi marker relatif terhadap titik yang diklik
    @Override
    public MPPointF getOffset() {
        // Tampilkan marker di atas titik, dengan posisi di tengah
        return new MPPointF(-(getWidth() / 2f), -getHeight());
    }
}
