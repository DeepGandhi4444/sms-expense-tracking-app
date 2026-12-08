package com.pulseledger.expensetracker.ui.sheets;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.pulseledger.expensetracker.R;
import com.pulseledger.expensetracker.data.local.TransactionEntity;
import com.pulseledger.expensetracker.model.TransactionSource;
import com.pulseledger.expensetracker.util.CurrencyFormatter;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Displays the complete untruncated SMS / notification alert text (and any merged duplicate alerts)
 * without ellipsis clipping, with copy support.
 */
public final class ViewFullMessageDialog {

    private ViewFullMessageDialog() {}

    public static void show(@NonNull Context ctx, @NonNull TransactionEntity tx) {
        String primary = tx.getBestFullAlertText();
        if (primary.isEmpty()) {
            primary = "No original SMS or alert message stored for this entry.";
        }
        String merged = tx.mergedAlertMessages != null ? tx.mergedAlertMessages.trim() : "";

        float d = ctx.getResources().getDisplayMetrics().density;
        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(Math.round(20 * d), Math.round(10 * d), Math.round(20 * d), Math.round(6 * d));

        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US);
        String sourceLabel = formatSource(tx.source);
        boolean isCredit = "CREDIT".equals(tx.type);
        String metaLine = fmt.format(new Date(tx.timestampEpochMs))
                + " • " + sourceLabel
                + " • " + CurrencyFormatter.formatSigned(tx.amountMinor, isCredit, tx.currencyCode);

        TextView tvMeta = new TextView(ctx);
        tvMeta.setText(metaLine);
        tvMeta.setTextSize(12f);
        tvMeta.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
        container.addView(tvMeta);

        TextView tvBody = new TextView(ctx);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bodyLp.topMargin = Math.round(12 * d);
        tvBody.setLayoutParams(bodyLp);
        tvBody.setBackgroundResource(R.drawable.bg_soft_primary_card);
        int boxPad = Math.round(14 * d);
        tvBody.setPadding(boxPad, boxPad, boxPad, boxPad);
        tvBody.setText(primary);
        tvBody.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
        tvBody.setTextSize(14f);
        tvBody.setLineSpacing(0f, 1.25f);
        tvBody.setTextIsSelectable(true);
        container.addView(tvBody);

        StringBuilder copyText = new StringBuilder(primary);

        if (!merged.isEmpty()) {
            TextView tvMergedHeader = new TextView(ctx);
            LinearLayout.LayoutParams mhLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            mhLp.topMargin = Math.round(14 * d);
            tvMergedHeader.setLayoutParams(mhLp);
            tvMergedHeader.setText("Merged Confirmation / E-Mandate Alert(s)");
            tvMergedHeader.setTextSize(12f);
            tvMergedHeader.setTypeface(null, Typeface.BOLD);
            tvMergedHeader.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
            container.addView(tvMergedHeader);

            TextView tvMergedBody = new TextView(ctx);
            LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            mbLp.topMargin = Math.round(6 * d);
            tvMergedBody.setLayoutParams(mbLp);
            tvMergedBody.setBackgroundResource(R.drawable.bg_status_pill);
            tvMergedBody.setPadding(boxPad, boxPad, boxPad, boxPad);
            tvMergedBody.setText(merged);
            tvMergedBody.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
            tvMergedBody.setTextSize(13f);
            tvMergedBody.setLineSpacing(0f, 1.25f);
            tvMergedBody.setTextIsSelectable(true);
            container.addView(tvMergedBody);

            copyText.append("\n\n").append(merged);
        }

        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(container);

        final String finalCopy = copyText.toString();
        new MaterialAlertDialogBuilder(ctx)
                .setTitle("Full Message • " + tx.displayPayee)
                .setView(scroll)
                .setPositiveButton("Close", null)
                .setNeutralButton("Copy", (d1, w) -> {
                    ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("PulseLedger SMS", finalCopy));
                        Toast.makeText(ctx, "Message copied", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    @NonNull
    private static String formatSource(@NonNull String src) {
        try {
            return TransactionSource.valueOf(src).label;
        } catch (Exception e) {
            return "SMS";
        }
    }
}
