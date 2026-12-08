package com.pulseledger.expensetracker.ui.screens;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.pulseledger.expensetracker.R;
import com.pulseledger.expensetracker.data.local.TransactionEntity;
import com.pulseledger.expensetracker.model.ExpenseCategory;
import com.pulseledger.expensetracker.model.TransactionType;
import com.pulseledger.expensetracker.ui.MainViewModel;
import com.pulseledger.expensetracker.ui.adapters.TransactionAdapter;
import com.pulseledger.expensetracker.ui.sheets.EditPayeeRuleBottomSheet;
import com.pulseledger.expensetracker.ui.sheets.PayeeRulesBottomSheet;
import com.pulseledger.expensetracker.ui.sheets.TrashBottomSheet;
import com.pulseledger.expensetracker.util.CurrencyFormatter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TransactionsFragment extends Fragment {

    private TransactionAdapter adapter;
    private List<TransactionEntity> masterList = new ArrayList<>();
    private String searchQuery = "";
    private int activeFilterId = R.id.chip_filter_all;
    private View cardList;
    private View cardEmpty;
    private View btnResetFilters;
    private TextView tvSummary;
    private Chip chipReview;
    private String currencyCode = "INR";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_transactions, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        MainViewModel viewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        currencyCode = viewModel.getRepository().getPrefs().getCurrencyCode();

        TextInputEditText etSearch = view.findViewById(R.id.et_search_tx);
        ChipGroup cgFilters = view.findViewById(R.id.cg_tx_filters);
        chipReview = view.findViewById(R.id.chip_filter_review);
        MaterialButton btnTrash = view.findViewById(R.id.btn_open_trash);
        MaterialButton btnRules = view.findViewById(R.id.btn_manage_rules);
        RecyclerView rv = view.findViewById(R.id.rv_all_transactions);
        cardList = view.findViewById(R.id.card_tx_list);
        cardEmpty = view.findViewById(R.id.card_tx_empty);
        btnResetFilters = view.findViewById(R.id.btn_reset_tx_filters);
        tvSummary = view.findViewById(R.id.tv_tx_summary);

        adapter = new TransactionAdapter(tx ->
                EditPayeeRuleBottomSheet.newInstance(tx.id).show(getParentFragmentManager(), "edit_payee")
        );
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(adapter);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.US) : "";
                applyFilters();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        cgFilters.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (!checkedIds.isEmpty()) {
                activeFilterId = checkedIds.get(0);
                applyFilters();
            }
        });

        btnResetFilters.setOnClickListener(v -> {
            etSearch.setText("");
            cgFilters.check(R.id.chip_filter_all);
        });

        btnRules.setOnClickListener(v ->
                new PayeeRulesBottomSheet().show(getParentFragmentManager(), "payee_rules")
        );

        btnTrash.setOnClickListener(v ->
                new TrashBottomSheet().show(getParentFragmentManager(), "trash_sheet")
        );

        viewModel.getPendingActivityFilterId().observe(getViewLifecycleOwner(), pendingId -> {
            if (pendingId != null) {
                cgFilters.check(pendingId);
                activeFilterId = pendingId;
                viewModel.clearPendingActivityFilter();
                applyFilters();
            }
        });

        viewModel.getPendingActivitySearch().observe(getViewLifecycleOwner(), pendingQuery -> {
            if (pendingQuery != null) {
                etSearch.setText(pendingQuery);
                viewModel.clearPendingActivitySearch();
            }
        });

        viewModel.getAllTransactions().observe(getViewLifecycleOwner(), list -> {
            masterList = list != null ? list : new ArrayList<>();
            int reviewCount = 0;
            for (TransactionEntity t : masterList) {
                if (t.needsReview) reviewCount++;
            }
            chipReview.setText(reviewCount > 0 ? "Needs Label (" + reviewCount + ")" : "Needs Label");
            applyFilters();
        });

        viewModel.getPayeeRules().observe(getViewLifecycleOwner(), rules -> {
            int count = rules != null ? rules.size() : 0;
            btnRules.setText("Rules (" + count + ")");
        });

        viewModel.getTrashedTransactions().observe(getViewLifecycleOwner(), trashed -> {
            int count = trashed != null ? trashed.size() : 0;
            btnTrash.setText("Trash (" + count + ")");
        });
    }

    private void applyFilters() {
        List<TransactionEntity> filtered = new ArrayList<>();
        long totalIn = 0L;
        long totalOut = 0L;
        for (TransactionEntity tx : masterList) {
            if (!matchesChipFilter(tx)) continue;
            if (!searchQuery.isEmpty()) {
                ExpenseCategory cat = ExpenseCategory.fromId(tx.categoryId);
                String hay = (tx.displayPayee + " " + cat.displayName + " " + tx.categoryId + " "
                        + tx.intentLabel + " " + tx.note).toLowerCase(Locale.US);
                if (!hay.contains(searchQuery)) continue;
            }
            filtered.add(tx);
            if (TransactionType.CREDIT.name().equals(tx.type)) {
                totalIn += tx.amountMinor;
            } else {
                totalOut += tx.amountMinor;
            }
        }
        adapter.submitGroupedList(filtered, currencyCode);

        boolean empty = filtered.isEmpty();
        cardList.setVisibility(empty ? View.GONE : View.VISIBLE);
        cardEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        boolean isFiltered = activeFilterId != R.id.chip_filter_all || !searchQuery.isEmpty();
        btnResetFilters.setVisibility(isFiltered ? View.VISIBLE : View.GONE);

        StringBuilder sb = new StringBuilder();
        sb.append(filtered.size()).append(filtered.size() == 1 ? " entry" : " entries");
        if (totalIn > 0L) {
            sb.append(" • In +").append(CurrencyFormatter.format(totalIn, currencyCode));
        }
        if (totalOut > 0L) {
            sb.append(" • Out -").append(CurrencyFormatter.format(totalOut, currencyCode));
        }
        tvSummary.setText(sb.toString());
    }

    private boolean matchesChipFilter(TransactionEntity tx) {
        if (activeFilterId == R.id.chip_filter_debit) {
            return TransactionType.DEBIT.name().equals(tx.type);
        } else if (activeFilterId == R.id.chip_filter_credit) {
            return TransactionType.CREDIT.name().equals(tx.type);
        } else if (activeFilterId == R.id.chip_filter_friends) {
            return tx.isContactMatched || ExpenseCategory.FRIENDS_RELATIVES.id.equals(tx.categoryId);
        } else if (activeFilterId == R.id.chip_filter_invest) {
            return "Investment".equalsIgnoreCase(tx.intentLabel) || ExpenseCategory.INVESTMENT.id.equals(tx.categoryId);
        } else if (activeFilterId == R.id.chip_filter_casual) {
            return "Casual Spending".equalsIgnoreCase(tx.intentLabel);
        } else if (activeFilterId == R.id.chip_filter_review) {
            return tx.needsReview;
        }
        return true;
    }
}
