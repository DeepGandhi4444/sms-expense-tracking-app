package com.pulseledger.expensetracker.ui.sheets;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.pulseledger.expensetracker.R;
import com.pulseledger.expensetracker.data.local.TransactionEntity;
import com.pulseledger.expensetracker.data.repository.ExpenseRepository;
import com.pulseledger.expensetracker.model.ExpenseCategory;
import com.pulseledger.expensetracker.model.TransactionSource;
import com.pulseledger.expensetracker.model.TransactionType;
import com.pulseledger.expensetracker.ui.MainViewModel;
import com.pulseledger.expensetracker.ui.views.CategoryIconHelper;
import com.pulseledger.expensetracker.util.CurrencyFormatter;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Displays trashed transactions with one-tap Restore (back to main list & sync counts),
 * View Full Message, and permanent deletion options.
 */
public class TrashBottomSheet extends BottomSheetDialogFragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_trash, container, false);
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() instanceof BottomSheetDialog) {
            View sheet = getDialog().findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                BottomSheetBehavior.from(sheet).setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        MainViewModel viewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        ExpenseRepository repo = viewModel.getRepository();

        RecyclerView rv = view.findViewById(R.id.rv_trash);
        View layoutEmpty = view.findViewById(R.id.layout_trash_empty);
        MaterialButton btnEmptyTrash = view.findViewById(R.id.btn_empty_trash);
        TextView tvSubtitle = view.findViewById(R.id.tv_trash_subtitle);

        TrashAdapter adapter = new TrashAdapter(
                tx -> {
                    repo.restoreTransactionFromTrash(tx.id);
                    Toast.makeText(requireContext(), "Restored \"" + tx.displayPayee + "\"", Toast.LENGTH_SHORT).show();
                },
                tx -> ViewFullMessageDialog.show(requireContext(), tx),
                tx -> new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Delete Permanently?")
                        .setMessage("Remove \"" + tx.displayPayee + "\" permanently? Future SMS syncs may treat matching alerts as new.")
                        .setPositiveButton("Delete Forever", (d, w) -> {
                            repo.permanentlyDeleteTransaction(tx.id);
                            Toast.makeText(requireContext(), "Deleted permanently", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Cancel", null)
                        .show()
        );
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(adapter);

        btnEmptyTrash.setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Empty Trash?")
                        .setMessage("Permanently remove all items in Trash?")
                        .setPositiveButton("Empty Trash", (d, w) -> {
                            repo.emptyTrash();
                            Toast.makeText(requireContext(), "Trash emptied", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Cancel", null)
                        .show()
        );

        viewModel.getTrashedTransactions().observe(getViewLifecycleOwner(), list -> {
            List<TransactionEntity> safe = list != null ? list : new ArrayList<>();
            adapter.submitList(safe);
            boolean empty = safe.isEmpty();
            rv.setVisibility(empty ? View.GONE : View.VISIBLE);
            layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
            btnEmptyTrash.setVisibility(empty ? View.GONE : View.VISIBLE);
            tvSubtitle.setText(empty
                    ? "Trashed items are ignored when syncing SMS until restored."
                    : safe.size() + " trashed item" + (safe.size() == 1 ? "" : "s") + " • Excluded from totals & sync");
        });
    }

    private interface TrashActionListener {
        void onTx(@NonNull TransactionEntity tx);
    }

    private static final class TrashAdapter extends RecyclerView.Adapter<TrashAdapter.Holder> {
        private final List<TransactionEntity> items = new ArrayList<>();
        private final TrashActionListener onRestore;
        private final TrashActionListener onViewMsg;
        private final TrashActionListener onPurge;
        private final SimpleDateFormat dateFmt = new SimpleDateFormat("dd MMM yyyy", Locale.US);

        TrashAdapter(TrashActionListener onRestore, TrashActionListener onViewMsg, TrashActionListener onPurge) {
            this.onRestore = onRestore;
            this.onViewMsg = onViewMsg;
            this.onPurge = onPurge;
        }

        void submitList(@NonNull List<TransactionEntity> updated) {
            items.clear();
            items.addAll(updated);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_trash_transaction, parent, false);
            return new Holder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int pos) {
            TransactionEntity tx = items.get(pos);
            Context ctx = h.itemView.getContext();
            ExpenseCategory category = ExpenseCategory.fromId(tx.categoryId);
            boolean isCredit = TransactionType.CREDIT.name().equals(tx.type);

            CategoryIconHelper.applyBadge(h.ivIcon, category);
            h.tvPayee.setText(tx.displayPayee);
            h.tvMeta.setText(category.displayName + " • " + tx.intentLabel);
            h.tvAmount.setText(CurrencyFormatter.formatSigned(tx.amountMinor, isCredit, tx.currencyCode));
            h.tvAmount.setTextColor(ContextCompat.getColor(ctx, isCredit ? R.color.gain_color : R.color.text_primary));
            h.tvDate.setText(dateFmt.format(new Date(tx.timestampEpochMs)) + " • " + sourceShort(tx.source));

            boolean hasAlert = !tx.getBestFullAlertText().isEmpty();
            h.btnViewMsg.setVisibility(hasAlert ? View.VISIBLE : View.GONE);
            h.btnViewMsg.setOnClickListener(v -> onViewMsg.onTx(tx));
            h.btnRestore.setOnClickListener(v -> onRestore.onTx(tx));
            h.btnPurge.setOnClickListener(v -> onPurge.onTx(tx));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        private String sourceShort(String s) {
            try {
                return TransactionSource.valueOf(s).label;
            } catch (Exception e) {
                return "Manual";
            }
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final ImageView ivIcon;
            final TextView tvPayee;
            final TextView tvMeta;
            final TextView tvAmount;
            final TextView tvDate;
            final MaterialButton btnViewMsg;
            final MaterialButton btnPurge;
            final MaterialButton btnRestore;

            Holder(@NonNull View itemView) {
                super(itemView);
                ivIcon = itemView.findViewById(R.id.iv_trash_icon);
                tvPayee = itemView.findViewById(R.id.tv_trash_payee);
                tvMeta = itemView.findViewById(R.id.tv_trash_meta);
                tvAmount = itemView.findViewById(R.id.tv_trash_amount);
                tvDate = itemView.findViewById(R.id.tv_trash_date);
                btnViewMsg = itemView.findViewById(R.id.btn_trash_view_msg);
                btnPurge = itemView.findViewById(R.id.btn_trash_purge);
                btnRestore = itemView.findViewById(R.id.btn_trash_restore);
            }
        }
    }
}
