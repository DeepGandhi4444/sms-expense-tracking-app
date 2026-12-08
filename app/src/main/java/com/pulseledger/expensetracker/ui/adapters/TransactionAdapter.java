package com.pulseledger.expensetracker.ui.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.pulseledger.expensetracker.R;
import com.pulseledger.expensetracker.data.local.TransactionEntity;
import com.pulseledger.expensetracker.model.ExpenseCategory;
import com.pulseledger.expensetracker.model.TransactionSource;
import com.pulseledger.expensetracker.model.TransactionType;
import com.pulseledger.expensetracker.ui.sheets.ViewFullMessageDialog;
import com.pulseledger.expensetracker.ui.views.CategoryIconHelper;
import com.pulseledger.expensetracker.util.CurrencyFormatter;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class TransactionAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_TX = 1;

    public interface OnTransactionClickListener {
        void onTransactionClick(@NonNull TransactionEntity transaction);
    }

    private static class Row {
        final int viewType;
        final String headerTitle;
        final String headerTotal;
        final TransactionEntity tx;
        final boolean showDivider;

        Row(String headerTitle, String headerTotal) {
            this.viewType = TYPE_HEADER;
            this.headerTitle = headerTitle;
            this.headerTotal = headerTotal;
            this.tx = null;
            this.showDivider = false;
        }

        Row(TransactionEntity tx, boolean showDivider) {
            this.viewType = TYPE_TX;
            this.headerTitle = null;
            this.headerTotal = null;
            this.tx = tx;
            this.showDivider = showDivider;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private final OnTransactionClickListener listener;
    private final SimpleDateFormat shortDateFormat = new SimpleDateFormat("dd MMM", Locale.US);
    private final SimpleDateFormat dayKeyFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private final SimpleDateFormat headerDateFormat = new SimpleDateFormat("EEE, dd MMM yyyy", Locale.US);

    public TransactionAdapter(@NonNull OnTransactionClickListener listener) {
        this.listener = listener;
    }

    public void submitList(@NonNull List<TransactionEntity> newItems) {
        rows.clear();
        for (int i = 0; i < newItems.size(); i++) {
            rows.add(new Row(newItems.get(i), i < newItems.size() - 1));
        }
        notifyDataSetChanged();
    }

    public void submitGroupedList(@NonNull List<TransactionEntity> newItems, @NonNull String currencyCode) {
        rows.clear();
        if (newItems.isEmpty()) {
            notifyDataSetChanged();
            return;
        }

        Calendar cal = Calendar.getInstance();
        String todayKey = dayKeyFormat.format(cal.getTime());
        cal.add(Calendar.DAY_OF_YEAR, -1);
        String yesterdayKey = dayKeyFormat.format(cal.getTime());

        Map<String, List<TransactionEntity>> groups = new LinkedHashMap<>();
        for (TransactionEntity tx : newItems) {
            String key = dayKeyFormat.format(new Date(tx.timestampEpochMs));
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(tx);
        }

        for (Map.Entry<String, List<TransactionEntity>> entry : groups.entrySet()) {
            String key = entry.getKey();
            List<TransactionEntity> dayItems = entry.getValue();
            long dayNet = 0L;
            for (TransactionEntity tx : dayItems) {
                boolean isCredit = TransactionType.CREDIT.name().equals(tx.type);
                dayNet += isCredit ? tx.amountMinor : -tx.amountMinor;
            }
            String title;
            if (key.equals(todayKey)) {
                title = "Today";
            } else if (key.equals(yesterdayKey)) {
                title = "Yesterday";
            } else {
                title = headerDateFormat.format(new Date(dayItems.get(0).timestampEpochMs));
            }
            String netStr = (dayNet >= 0 ? "+" : "") + CurrencyFormatter.format(dayNet, currencyCode);
            rows.add(new Row(title, netStr));
            for (int i = 0; i < dayItems.size(); i++) {
                rows.add(new Row(dayItems.get(i), i < dayItems.size() - 1));
            }
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).viewType;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_HEADER) {
            return new HeaderViewHolder(inflater.inflate(R.layout.item_date_header, parent, false));
        }
        return new TxViewHolder(inflater.inflate(R.layout.item_transaction, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Row row = rows.get(position);
        if (holder instanceof HeaderViewHolder) {
            HeaderViewHolder h = (HeaderViewHolder) holder;
            h.tvTitle.setText(row.headerTitle);
            h.tvTotal.setText(row.headerTotal);
            return;
        }

        TxViewHolder txHolder = (TxViewHolder) holder;
        TransactionEntity tx = row.tx;
        if (tx == null) return;

        Context ctx = txHolder.itemView.getContext();
        ExpenseCategory category = ExpenseCategory.fromId(tx.categoryId);
        boolean isCredit = TransactionType.CREDIT.name().equals(tx.type);

        CategoryIconHelper.applyBadge(txHolder.ivIcon, category);
        txHolder.tvPayee.setText(tx.displayPayee);
        txHolder.tvNeedsReview.setVisibility(tx.needsReview ? View.VISIBLE : View.GONE);

        String subtitle = category.displayName + " • " + tx.intentLabel;
        if (tx.note != null && !tx.note.isEmpty()) {
            subtitle = subtitle + " • " + tx.note;
        }
        txHolder.tvMeta.setText(subtitle);

        txHolder.tvAmount.setText(CurrencyFormatter.formatSigned(tx.amountMinor, isCredit, tx.currencyCode));
        txHolder.tvAmount.setTextColor(ContextCompat.getColor(
                ctx,
                isCredit ? R.color.gain_color : R.color.text_primary
        ));
        String sourceTag = shortSourceDisplay(tx.source);
        String dateLabel = shortDateFormat.format(new Date(tx.timestampEpochMs));
        txHolder.tvDate.setText(sourceTag.isEmpty() ? dateLabel : dateLabel + " • " + sourceTag);
        txHolder.divider.setVisibility(row.showDivider ? View.VISIBLE : View.GONE);

        boolean hasAlertMsg = !tx.getBestFullAlertText().isEmpty();
        txHolder.tvViewFullMsg.setVisibility(hasAlertMsg ? View.VISIBLE : View.GONE);
        if (hasAlertMsg) {
            txHolder.tvViewFullMsg.setOnClickListener(v -> ViewFullMessageDialog.show(ctx, tx));
        } else {
            txHolder.tvViewFullMsg.setOnClickListener(null);
        }

        txHolder.itemView.setOnClickListener(v -> listener.onTransactionClick(tx));
    }

    private String shortSourceDisplay(String sourceName) {
        try {
            TransactionSource src = TransactionSource.valueOf(sourceName);
            switch (src) {
                case SMS_AUTO: return "SMS";
                case NOTIFICATION_AUTO: return "Push";
                case SIMULATED: return "Test";
                case MANUAL:
                default: return "";
            }
        } catch (Exception e) {
            return "";
        }
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static class HeaderViewHolder extends RecyclerView.ViewHolder {
        final TextView tvTitle;
        final TextView tvTotal;

        HeaderViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tv_date_header_title);
            tvTotal = itemView.findViewById(R.id.tv_date_header_total);
        }
    }

    static class TxViewHolder extends RecyclerView.ViewHolder {
        final ImageView ivIcon;
        final TextView tvPayee;
        final TextView tvNeedsReview;
        final TextView tvMeta;
        final TextView tvViewFullMsg;
        final TextView tvAmount;
        final TextView tvDate;
        final View divider;

        TxViewHolder(@NonNull View itemView) {
            super(itemView);
            ivIcon = itemView.findViewById(R.id.iv_category_icon);
            tvPayee = itemView.findViewById(R.id.tv_payee);
            tvNeedsReview = itemView.findViewById(R.id.tv_needs_review);
            tvMeta = itemView.findViewById(R.id.tv_meta);
            tvViewFullMsg = itemView.findViewById(R.id.tv_view_full_msg);
            tvAmount = itemView.findViewById(R.id.tv_amount);
            tvDate = itemView.findViewById(R.id.tv_date);
            divider = itemView.findViewById(R.id.divider_row);
        }
    }
}
