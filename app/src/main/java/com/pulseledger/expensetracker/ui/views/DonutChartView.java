package com.pulseledger.expensetracker.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.pulseledger.expensetracker.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Crisp Material 3 ring/donut chart for category spending breakdowns.
 */
public class DonutChartView extends View {

    public static class Slice {
        public final String label;
        public final long amountMinor;
        @ColorInt public final int color;

        public Slice(String label, long amountMinor, @ColorInt int color) {
            this.label = label;
            this.amountMinor = amountMinor;
            this.color = color;
        }
    }

    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerTitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerSubPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final List<Slice> slices = new ArrayList<>();

    private float density = 1f;
    private String centerAmountText = "₹0";
    private String centerSubtitle = "Total Debits";

    public DonutChartView(Context context) {
        super(context);
        init(context);
    }

    public DonutChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public DonutChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(22f * density);
        arcPaint.setStrokeCap(Paint.Cap.BUTT);

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(22f * density);
        trackPaint.setColor(ContextCompat.getColor(context, R.color.surface_elevated));

        centerTitlePaint.setColor(ContextCompat.getColor(context, R.color.text_primary));
        centerTitlePaint.setTextAlign(Paint.Align.CENTER);
        centerTitlePaint.setTextSize(18f * density);
        centerTitlePaint.setFakeBoldText(true);
        centerTitlePaint.setFontFeatureSettings("tnum");

        centerSubPaint.setColor(ContextCompat.getColor(context, R.color.text_secondary));
        centerSubPaint.setTextAlign(Paint.Align.CENTER);
        centerSubPaint.setTextSize(11.5f * density);
    }

    public void setData(@NonNull List<Slice> newSlices, @NonNull String centerAmount, @NonNull String subtitle) {
        slices.clear();
        slices.addAll(newSlices);
        this.centerAmountText = centerAmount;
        this.centerSubtitle = subtitle;
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float size = Math.min(w, h);
        float stroke = arcPaint.getStrokeWidth();
        float pad = stroke / 2f + 4f * density;
        float left = (w - size) / 2f + pad;
        float top = (h - size) / 2f + pad;
        float right = (w + size) / 2f - pad;
        float bottom = (h + size) / 2f - pad;
        oval.set(left, top, right, bottom);

        canvas.drawArc(oval, 0f, 360f, false, trackPaint);

        long total = 0L;
        int positiveCount = 0;
        for (Slice slice : slices) {
            if (slice.amountMinor > 0L) {
                total += slice.amountMinor;
                positiveCount++;
            }
        }

        if (total > 0L) {
            float startAngle = -90f;
            float gap = positiveCount > 1 ? 2.5f : 0f;
            for (Slice slice : slices) {
                if (slice.amountMinor <= 0) continue;
                float sweep = (slice.amountMinor * 360f) / (float) total;
                float drawSweep = Math.max(2f, sweep - gap);
                arcPaint.setColor(slice.color);
                canvas.drawArc(oval, startAngle, drawSweep, false, arcPaint);
                startAngle += sweep;
            }
        }

        float cx = w / 2f;
        float cy = h / 2f;
        float baseSize = centerAmountText.length() > 9 ? 15f * density : 18f * density;
        centerTitlePaint.setTextSize(baseSize);
        canvas.drawText(centerAmountText, cx, cy + 2f * density, centerTitlePaint);
        canvas.drawText(centerSubtitle, cx, cy + baseSize + 5f * density, centerSubPaint);
    }
}
