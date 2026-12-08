package com.pulseledger.expensetracker.ui.sheets;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.pulseledger.expensetracker.R;
import com.pulseledger.expensetracker.data.local.CustomLabelEntity;
import com.pulseledger.expensetracker.data.repository.ExpenseRepository;
import com.pulseledger.expensetracker.domain.classifier.MerchantClassifier;
import com.pulseledger.expensetracker.model.ExpenseCategory;
import com.pulseledger.expensetracker.model.PaymentMethod;
import com.pulseledger.expensetracker.model.TransactionType;
import com.pulseledger.expensetracker.ui.MainViewModel;
import com.pulseledger.expensetracker.util.CurrencyFormatter;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class AddTransactionBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_START_INCOME = "arg_start_income";

    private ExpenseCategory selectedCategory = ExpenseCategory.OTHER;
    private String selectedLabel = "Casual Spending";
    private boolean userPickedCategory = false;
    private long selectedTimestampMs = System.currentTimeMillis();
    private List<CustomLabelEntity> currentLabels = new ArrayList<>();

    public static AddTransactionBottomSheet newInstance(boolean startWithIncome) {
        AddTransactionBottomSheet sheet = new AddTransactionBottomSheet();
        Bundle args = new Bundle();
        args.putBoolean(ARG_START_INCOME, startWithIncome);
        sheet.setArguments(args);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_add_transaction, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        MainViewModel viewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        ExpenseRepository repo = viewModel.getRepository();
        String currencyCode = repo.getPrefs().getCurrencyCode();
        String sym = CurrencyFormatter.symbolFor(currencyCode);

        MaterialButtonToggleGroup toggleType = view.findViewById(R.id.toggle_type);
        TextInputLayout tilAmount = view.findViewById(R.id.til_amount);
        TextInputEditText etAmount = view.findViewById(R.id.et_amount);
        ChipGroup cgQuickAmounts = view.findViewById(R.id.cg_quick_amounts);
        TextInputEditText etPayee = view.findViewById(R.id.et_payee);
        TextInputEditText etNote = view.findViewById(R.id.et_note);
        ChipGroup cgDate = view.findViewById(R.id.cg_date);
        Chip chipDatePick = view.findViewById(R.id.chip_date_pick);
        ChipGroup cgMethod = view.findViewById(R.id.cg_method);
        ChipGroup cgCategories = view.findViewById(R.id.cg_categories);
        ChipGroup cgLabels = view.findViewById(R.id.cg_labels);
        TextView tvCatHeader = view.findViewById(R.id.tv_category_header);
        MaterialSwitch switchFriend = view.findViewById(R.id.switch_is_friend);
        MaterialSwitch switchRemember = view.findViewById(R.id.switch_remember_rule);

        tilAmount.setPrefixText(sym + " ");
        boolean startWithIncome = getArguments() != null && getArguments().getBoolean(ARG_START_INCOME, false);
        if (startWithIncome) {
            toggleType.check(R.id.btn_type_credit);
            selectedCategory = ExpenseCategory.SALARY_INCOME;
            selectedLabel = "Earning";
        }

        // Quick increment chips tailored to currency
        int[] quickSteps = "INR".equalsIgnoreCase(currencyCode)
                ? new int[]{100, 200, 500, 1000}
                : new int[]{10, 25, 50, 100};
        for (int step : quickSteps) {
            Chip chip = new Chip(requireContext());
            chip.setText("+" + sym + step);
            chip.setEnsureMinTouchTargetSize(false);
            chip.setOnClickListener(v -> {
                double existing = 0;
                try {
                    String raw = etAmount.getText() != null ? etAmount.getText().toString().trim() : "";
                    if (!raw.isEmpty()) existing = Double.parseDouble(raw);
                } catch (NumberFormatException ignored) {}
                double updated = existing + step;
                if (updated == Math.floor(updated)) {
                    etAmount.setText(String.valueOf((long) updated));
                } else {
                    etAmount.setText(String.format(Locale.US, "%.2f", updated));
                }
                if (etAmount.getText() != null) {
                    etAmount.setSelection(etAmount.getText().length());
                }
            });
            cgQuickAmounts.addView(chip);
        }

        Runnable refreshCategoryAndLabels = () -> {
            SheetChipHelper.populateCategoryChips(requireContext(), cgCategories, selectedCategory, cat -> {
                userPickedCategory = true;
                selectedCategory = cat;
                selectedLabel = cat.defaultIntentLabel;
                switchFriend.setChecked(cat == ExpenseCategory.FRIENDS_RELATIVES);
                tvCatHeader.setText("Category");
                SheetChipHelper.populateLabelChips(requireContext(), cgLabels, currentLabels, selectedLabel, repo, lbl -> selectedLabel = lbl);
            });
            SheetChipHelper.populateLabelChips(requireContext(), cgLabels, currentLabels, selectedLabel, repo, lbl -> selectedLabel = lbl);
        };

        refreshCategoryAndLabels.run();

        viewModel.getCustomLabels().observe(getViewLifecycleOwner(), labels -> {
            if (labels != null) {
                currentLabels = labels;
                SheetChipHelper.populateLabelChips(requireContext(), cgLabels, currentLabels, selectedLabel, repo, lbl -> selectedLabel = lbl);
            }
        });

        toggleType.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked || userPickedCategory) return;
            if (checkedId == R.id.btn_type_credit) {
                selectedCategory = ExpenseCategory.SALARY_INCOME;
                selectedLabel = "Earning";
            } else {
                String payee = etPayee.getText() != null ? etPayee.getText().toString().trim() : "";
                selectedCategory = payee.isEmpty()
                        ? ExpenseCategory.OTHER
                        : MerchantClassifier.classify(payee, TransactionType.DEBIT);
                selectedLabel = selectedCategory.defaultIntentLabel;
            }
            switchFriend.setChecked(selectedCategory == ExpenseCategory.FRIENDS_RELATIVES);
            refreshCategoryAndLabels.run();
        });

        // Live merchant auto-suggestion while typing
        etPayee.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (userPickedCategory) return;
                String input = s != null ? s.toString().trim() : "";
                if (input.length() < 2) return;
                TransactionType curType = toggleType.getCheckedButtonId() == R.id.btn_type_credit
                        ? TransactionType.CREDIT : TransactionType.DEBIT;
                ExpenseCategory guessed = MerchantClassifier.classify(input, curType);
                if (guessed != selectedCategory) {
                    selectedCategory = guessed;
                    selectedLabel = guessed.defaultIntentLabel;
                    tvCatHeader.setText("Category (suggested: " + guessed.displayName + ")");
                    refreshCategoryAndLabels.run();
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        cgDate.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chip_date_today) {
                selectedTimestampMs = System.currentTimeMillis();
                chipDatePick.setText("Pick Date");
            } else if (id == R.id.chip_date_yesterday) {
                selectedTimestampMs = System.currentTimeMillis() - 86_400_000L;
                chipDatePick.setText("Pick Date");
            } else if (id == R.id.chip_date_pick) {
                SheetChipHelper.showDatePicker(requireContext(), selectedTimestampMs, ts -> {
                    selectedTimestampMs = ts;
                    String label = new SimpleDateFormat("dd MMM", Locale.US).format(new Date(ts));
                    chipDatePick.setText(label);
                });
            }
        });

        view.findViewById(R.id.btn_pick_contact).setOnClickListener(v ->
                SheetChipHelper.showContactPickerDialog(requireContext(), repo, name -> {
                    etPayee.setText(name);
                    switchFriend.setChecked(true);
                    userPickedCategory = true;
                    selectedCategory = ExpenseCategory.FRIENDS_RELATIVES;
                    selectedLabel = "Friends & Family";
                    tvCatHeader.setText("Category");
                    refreshCategoryAndLabels.run();
                })
        );

        view.findViewById(R.id.btn_save_tx).setOnClickListener(v -> {
            String amtText = etAmount.getText() != null ? etAmount.getText().toString().trim() : "";
            double val;
            try {
                val = Double.parseDouble(amtText);
            } catch (NumberFormatException e) {
                Toast.makeText(requireContext(), "Enter a valid amount", Toast.LENGTH_SHORT).show();
                return;
            }
            if (val <= 0) {
                Toast.makeText(requireContext(), "Amount must be greater than zero", Toast.LENGTH_SHORT).show();
                return;
            }

            long minor = Math.round(val * 100.0);
            TransactionType type = toggleType.getCheckedButtonId() == R.id.btn_type_credit
                    ? TransactionType.CREDIT : TransactionType.DEBIT;
            String payee = etPayee.getText() != null ? etPayee.getText().toString().trim() : "";
            String note = etNote.getText() != null ? etNote.getText().toString().trim() : "";
            boolean isFriend = switchFriend.isChecked();
            boolean rememberRule = switchRemember.isChecked();

            PaymentMethod method = PaymentMethod.UPI;
            int checkedMethod = cgMethod.getCheckedChipId();
            if (checkedMethod == R.id.chip_method_cash) method = PaymentMethod.CASH;
            else if (checkedMethod == R.id.chip_method_card) method = PaymentMethod.CARD;
            else if (checkedMethod == R.id.chip_method_bank) method = PaymentMethod.BANK_TRANSFER;

            ExpenseCategory explicitCat = userPickedCategory ? selectedCategory : null;
            repo.addManualTransaction(
                    minor,
                    type,
                    payee,
                    explicitCat,
                    selectedLabel,
                    method,
                    isFriend,
                    note,
                    rememberRule,
                    selectedTimestampMs
            );
            dismiss();
        });
    }
}
