package com.pulseledger.expensetracker.ui.sheets;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.pulseledger.expensetracker.R;
import com.pulseledger.expensetracker.data.local.CustomLabelEntity;
import com.pulseledger.expensetracker.data.local.TransactionEntity;
import com.pulseledger.expensetracker.data.repository.ExpenseRepository;
import com.pulseledger.expensetracker.model.ExpenseCategory;
import com.pulseledger.expensetracker.model.TransactionSource;
import com.pulseledger.expensetracker.model.TransactionType;
import com.pulseledger.expensetracker.ui.MainViewModel;
import com.pulseledger.expensetracker.util.CurrencyFormatter;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class EditPayeeRuleBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_TX_ID = "arg_tx_id";

    private ExpenseCategory selectedCategory = ExpenseCategory.OTHER;
    private String selectedLabel = "Casual Spending";
    private long selectedTimestampMs = 0L;
    private List<CustomLabelEntity> currentLabels = new ArrayList<>();

    public static EditPayeeRuleBottomSheet newInstance(long transactionId) {
        EditPayeeRuleBottomSheet sheet = new EditPayeeRuleBottomSheet();
        Bundle args = new Bundle();
        args.putLong(ARG_TX_ID, transactionId);
        sheet.setArguments(args);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_edit_payee_rule, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        long txId = getArguments() != null ? getArguments().getLong(ARG_TX_ID, -1L) : -1L;
        MainViewModel viewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        ExpenseRepository repo = viewModel.getRepository();

        TextView tvMetaPill = view.findViewById(R.id.tv_edit_meta_pill);
        View cardRawAlert = view.findViewById(R.id.card_raw_alert);
        TextView tvRaw = view.findViewById(R.id.tv_raw_alert);
        View btnViewFullMsg = view.findViewById(R.id.btn_view_full_message);
        MaterialButtonToggleGroup toggleType = view.findViewById(R.id.toggle_edit_type);
        TextInputLayout tilAmount = view.findViewById(R.id.til_edit_amount);
        TextInputEditText etAmount = view.findViewById(R.id.et_edit_amount);
        MaterialButton btnEditDate = view.findViewById(R.id.btn_edit_date);
        TextInputEditText etPayee = view.findViewById(R.id.et_edit_payee);
        TextInputEditText etNote = view.findViewById(R.id.et_edit_note);
        ChipGroup cgCategories = view.findViewById(R.id.cg_edit_categories);
        ChipGroup cgLabels = view.findViewById(R.id.cg_edit_labels);
        MaterialSwitch switchFriend = view.findViewById(R.id.switch_edit_friend);
        MaterialSwitch switchRemember = view.findViewById(R.id.switch_edit_remember_rule);
        MaterialCheckBox cbApplyPast = view.findViewById(R.id.cb_apply_past);

        TransactionEntity target = null;
        List<TransactionEntity> all = viewModel.getAllTransactions().getValue();
        if (all != null) {
            for (TransactionEntity t : all) {
                if (t.id == txId) {
                    target = t;
                    break;
                }
            }
        }

        if (target == null) {
            dismiss();
            return;
        }

        final TransactionEntity tx = target;
        selectedTimestampMs = tx.timestampEpochMs;
        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM", Locale.US);
        String sourceLabel = sourceDisplay(tx.source);
        tvMetaPill.setText(fmt.format(new Date(selectedTimestampMs)) + " • " + sourceLabel);
        btnEditDate.setText(fmt.format(new Date(selectedTimestampMs)));

        tilAmount.setPrefixText(CurrencyFormatter.symbolFor(tx.currencyCode) + " ");
        if (tx.amountMinor % 100 == 0) {
            etAmount.setText(String.valueOf(tx.amountMinor / 100));
        } else {
            etAmount.setText(String.format(Locale.US, "%.2f", tx.amountMinor / 100.0));
        }

        boolean isCredit = TransactionType.CREDIT.name().equals(tx.type);
        toggleType.check(isCredit ? R.id.btn_edit_credit : R.id.btn_edit_debit);

        etPayee.setText(tx.displayPayee);
        etNote.setText(tx.note);
        selectedCategory = ExpenseCategory.fromId(tx.categoryId);
        selectedLabel = tx.intentLabel;
        switchFriend.setChecked(tx.isContactMatched);

        String bestAlert = tx.getBestFullAlertText();
        if (!bestAlert.isEmpty()) {
            cardRawAlert.setVisibility(View.VISIBLE);
            tvRaw.setText("Captured Alert: " + bestAlert);
            View.OnClickListener openFull = v -> ViewFullMessageDialog.show(requireContext(), tx);
            btnViewFullMsg.setOnClickListener(openFull);
            tvRaw.setOnClickListener(openFull);
        }

        btnEditDate.setOnClickListener(v ->
                SheetChipHelper.showDatePicker(requireContext(), selectedTimestampMs, ts -> {
                    selectedTimestampMs = ts;
                    String formatted = fmt.format(new Date(ts));
                    btnEditDate.setText(formatted);
                    tvMetaPill.setText(formatted + " • " + sourceLabel);
                })
        );

        Runnable refreshChips = () -> {
            SheetChipHelper.populateCategoryChips(requireContext(), cgCategories, selectedCategory, cat -> {
                selectedCategory = cat;
                selectedLabel = cat.defaultIntentLabel;
                switchFriend.setChecked(cat == ExpenseCategory.FRIENDS_RELATIVES);
                SheetChipHelper.populateLabelChips(requireContext(), cgLabels, currentLabels, selectedLabel, repo, lbl -> selectedLabel = lbl);
            });
            SheetChipHelper.populateLabelChips(requireContext(), cgLabels, currentLabels, selectedLabel, repo, lbl -> selectedLabel = lbl);
        };
        refreshChips.run();

        viewModel.getCustomLabels().observe(getViewLifecycleOwner(), labels -> {
            if (labels != null) {
                currentLabels = labels;
                SheetChipHelper.populateLabelChips(requireContext(), cgLabels, currentLabels, selectedLabel, repo, lbl -> selectedLabel = lbl);
            }
        });

        view.findViewById(R.id.btn_edit_pick_contact).setOnClickListener(v ->
                SheetChipHelper.showContactPickerDialog(requireContext(), repo, name -> {
                    etPayee.setText(name);
                    switchFriend.setChecked(true);
                    selectedCategory = ExpenseCategory.FRIENDS_RELATIVES;
                    selectedLabel = "Friends & Family";
                    refreshChips.run();
                })
        );

        view.findViewById(R.id.btn_delete_tx).setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Move to Trash?")
                        .setMessage("Move \"" + tx.displayPayee + "\" to Trash? It won't count in totals and Sync SMS won't re-add it unless you restore it from Trash.")
                        .setPositiveButton("Move to Trash", (d, w) -> {
                            repo.moveTransactionToTrash(tx.id);
                            Toast.makeText(requireContext(), "Moved to Trash", Toast.LENGTH_SHORT).show();
                            dismiss();
                        })
                        .setNegativeButton("Cancel", null)
                        .show()
        );

        view.findViewById(R.id.btn_save_rule).setOnClickListener(v -> {
            String amtRaw = etAmount.getText() != null ? etAmount.getText().toString().trim() : "";
            long updatedMinor;
            try {
                double val = Double.parseDouble(amtRaw);
                if (val <= 0) throw new NumberFormatException();
                updatedMinor = Math.round(val * 100.0);
            } catch (NumberFormatException e) {
                Toast.makeText(requireContext(), "Enter a valid positive amount", Toast.LENGTH_SHORT).show();
                return;
            }

            TransactionType updatedType = toggleType.getCheckedButtonId() == R.id.btn_edit_credit
                    ? TransactionType.CREDIT : TransactionType.DEBIT;
            String newName = etPayee.getText() != null ? etPayee.getText().toString().trim() : tx.displayPayee;
            String newNote = etNote.getText() != null ? etNote.getText().toString().trim() : "";

            repo.updateTransactionDetails(
                    tx.id,
                    updatedMinor,
                    updatedType,
                    selectedTimestampMs,
                    newName,
                    selectedCategory,
                    selectedLabel,
                    null,
                    switchFriend.isChecked(),
                    newNote,
                    switchRemember.isChecked(),
                    cbApplyPast.isChecked()
            );
            Toast.makeText(requireContext(),
                    switchRemember.isChecked() ? "Saved & auto-rule updated" : "Transaction updated",
                    Toast.LENGTH_SHORT).show();
            dismiss();
        });
    }

    private String sourceDisplay(String sourceName) {
        try {
            return TransactionSource.valueOf(sourceName).label;
        } catch (Exception e) {
            return "Manual";
        }
    }
}
