package com.pulseledger.expensetracker.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.pulseledger.expensetracker.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Cumulative monthly spending pace curve compared against an ideal linear monthly budget pace.
 */
public class SpendingPaceView extends View {

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint budgetCapPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paceLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spendLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spendFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final List<Long> cumulativeDailySpend = new ArrayList<>();
    private float density = 1f;
    private long monthlyBudgetMinor = 0L;
    private int totalDaysInMonth = 30;
    private String budgetCapLabel = "";

    public SpendingPaceView(Context context) {
        super(context);
        init(context);
    }

    public SpendingPaceView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public SpendingPaceView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;

        gridPaint.setColor(ContextCompat.getColor(context, R.color.card_stroke));
        gridPaint.setStrokeWidth(1f * density);

        budgetCapPaint.setColor(ContextCompat.getColor(context, R.color.warning_color));
        budgetCapPaint.setStyle(Paint.Style.STROKE);
        budgetCapPaint.setStrokeWidth(1.2f * density);
        budgetCapPaint.setAlpha(120);
        budgetCapPaint.setPathEffect(new DashPathEffect(new float[]{4f * density, 5f * density}, 0));

        paceLinePaint.setColor(ContextCompat.getColor(context, R.color.brand_teal));
        paceLinePaint.setStyle(Paint.Style.STROKE);
        paceLinePaint.setStrokeWidth(2f * density);
        paceLinePaint.setPathEffect(new DashPathEffect(new float[]{8f * density, 6f * density}, 0));

        spendLinePaint.setColor(ContextCompat.getColor(context, R.color.brand_primary));
        spendLinePaint.setStyle(Paint.Style.STROKE);
        spendLinePaint.setStrokeWidth(3f * density);
        spendLinePaint.setStrokeCap(Paint.Cap.ROUND);
        spendLinePaint.setStrokeJoin(Paint.Join.ROUND);

        spendFillPaint.setStyle(Paint.Style.FILL);

        dotPaint.setColor(ContextCompat.getColor(context, R.color.brand_primary));
        dotPaint.setStyle(Paint.Style.FILL);

        labelPaint.setColor(ContextCompat.getColor(context, R.color.text_secondary));
        labelPaint.setTextSize(10.5f * density);
    }

    public void setPaceData(
            @NonNull List<Long> cumulativeSpendByDay,
            long budgetMinor,
            int daysInMonth,
            @NonNull String formattedBudgetCap
    ) {
        cumulativeDailySpend.clear();
        cumulativeDailySpend.addAll(cumulativeSpendByDay);
        this.monthlyBudgetMinor = Math.max(1L, budgetMinor);
        this.totalDaysInMonth = Math.max(28, daysInMonth);
        this.budgetCapLabel = formattedBudgetCap;
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float padLeft = 8f * density;
        float padRight = 8f * density;
        float padTop = 18f * density;
        float padBottom = 24f * density;

        float chartW = Math.max(1f, w - padLeft - padRight);
        float chartH = Math.max(1f, h - padTop - padBottom);

        canvas.drawLine(padLeft, padTop + chartH, w - padRight, padTop + chartH, gridPaint);
        canvas.drawLine(padLeft, padTop + chartH * 0.5f, w - padRight, padTop + chartH * 0.5f, gridPaint);

        long maxY = monthlyBudgetMinor;
        for (Long v : cumulativeDailySpend) {
            if (v > maxY) maxY = v;
        }
        maxY = (long) (maxY * 1.15);

        float budgetEndY = padTop + chartH - (monthlyBudgetMinor / (float) maxY) * chartH;
        canvas.drawLine(padLeft, budgetEndY, w - padRight, budgetEndY, budgetCapPaint);
        if (!budgetCapLabel.isEmpty()) {
            labelPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText("Cap " + budgetCapLabel, w - padRight, Math.max(12f * density, budgetEndY - 4f * density), labelPaint);
            labelPaint.setTextAlign(Paint.Align.LEFT);
        }

        // Ideal linear budget pace dashed line
        canvas.drawLine(padLeft, padTop + chartH, w - padRight, budgetEndY, paceLinePaint);

        if (!cumulativeDailySpend.isEmpty()) {
            Path linePath = new Path();
            Path fillPath = new Path();
            float lastX = padLeft;
            float lastY = padTop + chartH;

            for (int i = 0; i < cumulativeDailySpend.size(); i++) {
                float x = padLeft + ((i + 1) / (float) totalDaysInMonth) * chartW;
                float y = padTop + chartH - (cumulativeDailySpend.get(i) / (float) maxY) * chartH;
                if (i == 0) {
                    linePath.moveTo(padLeft, padTop + chartH);
                    linePath.lineTo(x, y);
                    fillPath.moveTo(padLeft, padTop + chartH);
                    fillPath.lineTo(x, y);
                } else {
                    linePath.lineTo(x, y);
                    fillPath.lineTo(x, y);
                }
                lastX = x;
                lastY = y;
            }

            fillPath.lineTo(lastX, padTop + chartH);
            fillPath.close();

            int primaryColor = spendLinePaint.getColor();
            int transparentPrimary = (primaryColor & 0x00FFFFFF) | 0x33000000;
            int faintPrimary = (primaryColor & 0x00FFFFFF) | 0x03000000;
            spendFillPaint.setShader(new LinearGradient(0, padTop, 0, padTop + chartH,
                    transparentPrimary, faintPrimary, Shader.TileMode.CLAMP));

            canvas.drawPath(fillPath, spendFillPaint);
            canvas.drawPath(linePath, spendLinePaint);
            canvas.drawCircle(lastX, lastY, 4.5f * density, dotPaint);
        }

        canvas.drawText("Day 1", padLeft, h - 4f * density, labelPaint);
        labelPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("Day " + totalDaysInMonth, w - padRight, h - 4f * density, labelPaint);
        labelPaint.setTextAlign(Paint.Align.LEFT);
    }
}
