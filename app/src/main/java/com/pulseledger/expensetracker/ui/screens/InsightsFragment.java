package com.pulseledger.expensetracker.ui.screens;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButtonToggleGroup;
import com.pulseledger.expensetracker.MainActivity;
import com.pulseledger.expensetracker.R;
import com.pulseledger.expensetracker.data.prefs.AppPreferences;
import com.pulseledger.expensetracker.domain.report.MonthlySummary;
import com.pulseledger.expensetracker.domain.report.MonthlySummaryCalculator;
import com.pulseledger.expensetracker.ui.MainViewModel;

public class InsightsFragment extends Fragment {

    private MonthlySummary latestSummary;
    private int currentTab = -1;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_insights, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        MainViewModel viewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        AppPreferences prefs = viewModel.getRepository().getPrefs();

        TextView tvMonth = view.findViewById(R.id.tv_report_month);
        MaterialButtonToggleGroup toggleTab = view.findViewById(R.id.toggle_insights_tab);

        view.findViewById(R.id.btn_prev_month).setOnClickListener(v -> viewModel.shiftMonth(-1));
        view.findViewById(R.id.btn_next_month).setOnClickListener(v -> viewModel.shiftMonth(1));
        view.findViewById(R.id.btn_insights_sync_sms).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).syncCurrentMonthSmsSafely();
            }
        });
        view.findViewById(R.id.btn_share_report).setOnClickListener(v -> {
            if (latestSummary == null) return;
            String reportText = MonthlySummaryCalculator.buildShareableText(
                    latestSummary,
                    viewModel.getFormattedSelectedMonth(),
                    prefs.getCurrencyCode()
            );
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/plain");
            shareIntent.putExtra(Intent.EXTRA_SUBJECT, "PulseLedger Report — " + viewModel.getFormattedSelectedMonth());
            shareIntent.putExtra(Intent.EXTRA_TEXT, reportText);
            startActivity(Intent.createChooser(shareIntent, "Share Monthly Summary"));
        });

        toggleTab.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            int nextIndex = (checkedId == R.id.btn_tab_savings) ? 1 : 0;
            viewModel.setInsightsSubTabIndex(nextIndex);
        });

        viewModel.getInsightsSubTabIndex().observe(getViewLifecycleOwner(), idx -> {
            int target = (idx != null && idx == 1) ? 1 : 0;
            int expectedButton = target == 1 ? R.id.btn_tab_savings : R.id.btn_tab_report;
            if (toggleTab.getCheckedButtonId() != expectedButton) {
                toggleTab.check(expectedButton);
            }
            if (currentTab != target) {
                currentTab = target;
                Fragment child = target == 1 ? new SavingsPlanFragment() : new ReportFragment();
                getChildFragmentManager()
                        .beginTransaction()
                        .replace(R.id.insights_child_container, child)
                        .commit();
            }
        });

        viewModel.getSelectedMonth().observe(getViewLifecycleOwner(), cal ->
                tvMonth.setText(viewModel.getFormattedSelectedMonth())
        );

        viewModel.getMonthlySummary().observe(getViewLifecycleOwner(), summary ->
                latestSummary = summary
        );
    }
}
