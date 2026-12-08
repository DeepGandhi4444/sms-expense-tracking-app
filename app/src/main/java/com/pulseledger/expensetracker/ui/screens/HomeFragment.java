package com.pulseledger.expensetracker.ui.screens;

import android.content.res.Configuration;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.pulseledger.expensetracker.MainActivity;
import com.pulseledger.expensetracker.R;
import com.pulseledger.expensetracker.data.local.TransactionEntity;
import com.pulseledger.expensetracker.data.prefs.AppPreferences;
import com.pulseledger.expensetracker.domain.budget.MonthlyBudgetResolver;
import com.pulseledger.expensetracker.domain.report.MonthlySummary;
import com.pulseledger.expensetracker.model.TransactionType;
import com.pulseledger.expensetracker.ui.MainViewModel;
import com.pulseledger.expensetracker.ui.adapters.TransactionAdapter;
import com.pulseledger.expensetracker.ui.sheets.EditPayeeRuleBottomSheet;
import com.pulseledger.expensetracker.util.CurrencyFormatter;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class HomeFragment extends Fragment {

    private TransactionAdapter adapter;
    private TransactionEntity firstNeedsReview = null;
    private View cardSetupAutotrack;
    private TextView tvAutoStatus;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        MainViewModel viewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        AppPreferences prefs = viewModel.getRepository().getPrefs();

        TextView tvMonth = view.findViewById(R.id.tv_home_month);
        View btnToday = view.findViewById(R.id.btn_home_today);
        tvAutoStatus = view.findViewById(R.id.tv_auto_status_pill);
        TextView tvSafeToSpend = view.findViewById(R.id.tv_safe_to_spend);
        TextView tvDailyAllowance = view.findViewById(R.id.tv_daily_allowance);
        TextView tvSavingsRate = view.findViewById(R.id.tv_savings_rate_pill);
        TextView tvPaceHint = view.findViewById(R.id.tv_pace_hint);
        TextView tvBudgetCap = view.findViewById(R.id.tv_budget_cap);
        TextView tvCredits = view.findViewById(R.id.tv_home_credits);
        TextView tvDebits = view.findViewById(R.id.tv_home_debits);
        TextView tvInvested = view.findViewById(R.id.tv_home_invested);
        TextView tvFriends = view.findViewById(R.id.tv_home_friends);
        LinearProgressIndicator progressBudget = view.findViewById(R.id.progress_budget);
        cardSetupAutotrack = view.findViewById(R.id.card_setup_autotrack);
        View cardReview = view.findViewById(R.id.card_needs_review);
        TextView tvReviewBanner = view.findViewById(R.id.tv_needs_review_banner);
        TextView tvReviewPreview = view.findViewById(R.id.tv_needs_review_preview);
        TextView tvHomeSavingsGoal = view.findViewById(R.id.tv_home_savings_goal);
        View cardRecentContainer = view.findViewById(R.id.card_recent_container);
        View cardEmpty = view.findViewById(R.id.card_home_empty);
        TextView tvEmptyTitle = view.findViewById(R.id.tv_empty_title);
        RecyclerView rvRecent = view.findViewById(R.id.rv_home_recent);

        adapter = new TransactionAdapter(tx ->
                EditPayeeRuleBottomSheet.newInstance(tx.id).show(getParentFragmentManager(), "edit_payee")
        );
        rvRecent.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvRecent.setAdapter(adapter);

        refreshAutoTrackBanner(prefs);

        tvAutoStatus.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                MainActivity act = (MainActivity) getActivity();
                if (!act.hasSmsReadPermission() || !act.isNotificationListenerEnabled()) {
                    act.startAutoTrackSetupFlow();
                } else {
                    act.navigateToTab(R.id.nav_settings);
                }
            }
        });

        view.findViewById(R.id.btn_toggle_theme).setOnClickListener(v -> {
            int currentUi = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            boolean isCurrentlyDark = currentUi == Configuration.UI_MODE_NIGHT_YES;
            int nextPref = isCurrentlyDark ? 1 : 2;
            prefs.setThemeMode(nextPref);
            AppCompatDelegate.setDefaultNightMode(prefs.toNightModeFlag());
        });

        view.findViewById(R.id.btn_home_prev_month).setOnClickListener(v -> viewModel.shiftMonth(-1));
        view.findViewById(R.id.btn_home_next_month).setOnClickListener(v -> viewModel.shiftMonth(1));
        btnToday.setOnClickListener(v -> viewModel.resetToCurrentMonth());

        view.findViewById(R.id.btn_edit_budget_inline).setOnClickListener(v -> showQuickBudgetDialog(viewModel, prefs));

        view.findViewById(R.id.cell_home_credits).setOnClickListener(v -> openFilteredActivity(R.id.chip_filter_credit));
        view.findViewById(R.id.cell_home_debits).setOnClickListener(v -> openFilteredActivity(R.id.chip_filter_debit));
        view.findViewById(R.id.cell_home_invested).setOnClickListener(v -> openFilteredActivity(R.id.chip_filter_invest));
        view.findViewById(R.id.cell_home_friends).setOnClickListener(v -> openFilteredActivity(R.id.chip_filter_friends));

        view.findViewById(R.id.btn_quick_expense).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openQuickAdd(false);
            }
        });
        view.findViewById(R.id.btn_quick_income).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openQuickAdd(true);
            }
        });
        view.findViewById(R.id.btn_quick_sync_sms).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).syncCurrentMonthSmsSafely();
            }
        });

        view.findViewById(R.id.btn_enable_autotrack).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).startAutoTrackSetupFlow();
            }
        });
        view.findViewById(R.id.btn_dismiss_setup).setOnClickListener(v -> {
            prefs.setDismissedSetupCard(true);
            cardSetupAutotrack.setVisibility(View.GONE);
        });

        view.findViewById(R.id.card_savings_nudge).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openInsights(true);
            }
        });

        view.findViewById(R.id.btn_see_all).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).navigateToTab(R.id.nav_activity);
            }
        });

        view.findViewById(R.id.btn_empty_add).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openQuickAdd(false);
            }
        });
        view.findViewById(R.id.btn_empty_sample).setOnClickListener(v -> {
            viewModel.getRepository().loadDemoDataNow();
            viewModel.resetToCurrentMonth();
            Toast.makeText(requireContext(), "Sample month loaded", Toast.LENGTH_SHORT).show();
        });

        cardReview.setOnClickListener(v -> {
            if (firstNeedsReview != null) {
                EditPayeeRuleBottomSheet.newInstance(firstNeedsReview.id)
                        .show(getParentFragmentManager(), "edit_payee");
            } else {
                openFilteredActivity(R.id.chip_filter_review);
            }
        });

        viewModel.getSelectedMonth().observe(getViewLifecycleOwner(), cal -> {
            tvMonth.setText(viewModel.getFormattedSelectedMonth());
            btnToday.setVisibility(viewModel.isSelectedMonthCurrent() ? View.GONE : View.VISIBLE);
            tvEmptyTitle.setText("No entries in " + viewModel.getShortFormattedSelectedMonth());
        });

        viewModel.getMonthlySummary().observe(getViewLifecycleOwner(), summary -> {
            if (summary == null) return;
            String cur = prefs.getCurrencyCode();
            Calendar selCal = viewModel.getSelectedMonth().getValue();
            if (selCal == null) selCal = Calendar.getInstance();
            long budgetMinor = prefs.getMonthlyBudgetMinor(selCal.get(Calendar.YEAR), selCal.get(Calendar.MONTH));

            tvSafeToSpend.setText(CurrencyFormatter.format(summary.remainingBudgetMinor, cur));
            if (summary.remainingBudgetMinor < 0) {
                tvSafeToSpend.setTextColor(ContextCompat.getColor(requireContext(), R.color.hero_loss));
            } else {
                tvSafeToSpend.setTextColor(ContextCompat.getColor(requireContext(), R.color.hero_text_primary));
            }

            tvDailyAllowance.setText(buildDailyGuidance(summary, viewModel.isSelectedMonthCurrent(), cur));
            tvSavingsRate.setText("Saved " + summary.savingsRatePercent + "%");
            tvBudgetCap.setText("Budget " + CurrencyFormatter.format(budgetMinor, cur));
            String netPrefix = summary.netCashflowMinor >= 0 ? "+" : "";
            tvPaceHint.setText("Net " + netPrefix + CurrencyFormatter.format(summary.netCashflowMinor, cur));

            int pct = budgetMinor > 0 ? (int) Math.min(100, Math.round((summary.lifestyleSpendingMinor * 100.0) / budgetMinor)) : 0;
            progressBudget.setProgress(pct, true);
            int barColor = pct >= 95 ? R.color.hero_loss : (pct >= 80 ? R.color.hero_friends : R.color.hero_gain);
            progressBudget.setIndicatorColor(ContextCompat.getColor(requireContext(), barColor));

            tvCredits.setText("+" + CurrencyFormatter.format(summary.totalCreditsMinor, cur));
            tvDebits.setText("-" + CurrencyFormatter.format(summary.lifestyleSpendingMinor, cur));
            tvInvested.setText(CurrencyFormatter.format(summary.investmentMinor, cur));

            long friendsNet = summary.friendsReceivedMinor - summary.friendsSentMinor;
            if (friendsNet == 0L && summary.friendsSentMinor == 0L && summary.friendsReceivedMinor == 0L) {
                tvFriends.setText(CurrencyFormatter.format(0L, cur));
            } else {
                tvFriends.setText((friendsNet >= 0 ? "+" : "") + CurrencyFormatter.format(friendsNet, cur));
            }

            tvHomeSavingsGoal.setText("Goal: "
                    + CurrencyFormatter.format(prefs.getMonthlySavingsGoalMinor(), cur)
                    + "/mo • Tap for action plan");

            if (summary.needsReviewCount > 0) {
                cardReview.setVisibility(View.VISIBLE);
                tvReviewBanner.setText(summary.needsReviewCount + " transaction"
                        + (summary.needsReviewCount > 1 ? "s" : "") + " waiting for label");
            } else {
                cardReview.setVisibility(View.GONE);
            }
        });

        viewModel.getMonthlyTransactions().observe(getViewLifecycleOwner(), list -> {
            List<TransactionEntity> safe = list != null ? list : new ArrayList<>();
            firstNeedsReview = null;
            for (TransactionEntity t : safe) {
                if (t.needsReview) {
                    firstNeedsReview = t;
                    break;
                }
            }
            if (firstNeedsReview != null) {
                boolean isCredit = TransactionType.CREDIT.name().equals(firstNeedsReview.type);
                tvReviewPreview.setText(firstNeedsReview.displayPayee + " • "
                        + CurrencyFormatter.formatSigned(firstNeedsReview.amountMinor, isCredit, firstNeedsReview.currencyCode));
            }
            List<TransactionEntity> preview = safe.size() > 5 ? new ArrayList<>(safe.subList(0, 5)) : safe;
            adapter.submitList(preview);
            cardRecentContainer.setVisibility(safe.isEmpty() ? View.GONE : View.VISIBLE);
            cardEmpty.setVisibility(safe.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (isAdded()) {
            AppPreferences prefs = new ViewModelProvider(requireActivity()).get(MainViewModel.class)
                    .getRepository().getPrefs();
            refreshAutoTrackBanner(prefs);
        }
    }

    private void refreshAutoTrackBanner(AppPreferences prefs) {
        if (!(getActivity() instanceof MainActivity)) return;
        MainActivity act = (MainActivity) getActivity();
        boolean hasSms = act.hasSmsReadPermission();
        boolean hasNotif = act.isNotificationListenerEnabled();
        boolean autoEnabled = prefs.isAutoSmsEnabled() || prefs.isAutoNotifEnabled();

        if (autoEnabled && (hasSms || hasNotif)) {
            tvAutoStatus.setText("● Auto On");
            tvAutoStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.brand_teal));
            cardSetupAutotrack.setVisibility(View.GONE);
        } else if (!autoEnabled) {
            tvAutoStatus.setText("Auto Off");
            tvAutoStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            cardSetupAutotrack.setVisibility(View.GONE);
        } else {
            tvAutoStatus.setText("Setup Auto");
            tvAutoStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.brand_primary));
            cardSetupAutotrack.setVisibility(prefs.hasDismissedSetupCard() ? View.GONE : View.VISIBLE);
        }
    }

    private void openFilteredActivity(int chipId) {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).openActivityWithFilter(chipId);
        }
    }

    private String buildDailyGuidance(MonthlySummary summary, boolean isCurrentMonth, String cur) {
        if (summary.remainingBudgetMinor < 0) {
            return "Over budget by " + CurrencyFormatter.format(Math.abs(summary.remainingBudgetMinor), cur);
        }
        if (!isCurrentMonth) {
            return summary.transactionCount + " transactions logged this month";
        }
        Calendar now = Calendar.getInstance();
        int today = now.get(Calendar.DAY_OF_MONTH);
        int daysRemaining = Math.max(1, summary.daysInMonth - today + 1);
        long perDay = summary.remainingBudgetMinor / daysRemaining;
        return "~" + CurrencyFormatter.format(perDay, cur) + "/day safe for " + daysRemaining
                + (daysRemaining == 1 ? " day left" : " days left");
    }

    private void showQuickBudgetDialog(MainViewModel viewModel, AppPreferences prefs) {
        Calendar selCal = viewModel.getSelectedMonth().getValue();
        Calendar cal = selCal != null ? (Calendar) selCal.clone() : Calendar.getInstance();
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH);
        String monthLabel = viewModel.getFormattedSelectedMonth();
        MonthlyBudgetResolver.BudgetResolution res = prefs.getMonthlyBudgetResolution(year, month);

        String cur = prefs.getCurrencyCode();
        String sym = CurrencyFormatter.symbolFor(cur);
        float d = getResources().getDisplayMetrics().density;

        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * d);
        container.setPadding(pad, Math.round(10 * d), pad, Math.round(4 * d));

        TextView tvHint = new TextView(requireContext());
        tvHint.setTextSize(12f);
        tvHint.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        if (res.isManualOverride) {
            tvHint.setText("Custom budget set for " + monthLabel + ". Changing this won't alter past months.");
        } else if (res.sourceYearMonth != null) {
            tvHint.setText("Carried forward automatically from "
                    + MonthlyBudgetResolver.formatReadableMonth(res.sourceYearMonth)
                    + ". Save a different amount for " + monthLabel + " anytime.");
        } else {
            tvHint.setText("Set a monthly spending limit for " + monthLabel + ". Future months carry it forward.");
        }
        container.addView(tvHint);

        TextInputLayout til = new TextInputLayout(requireContext());
        LinearLayout.LayoutParams tilLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tilLp.topMargin = Math.round(10 * d);
        til.setLayoutParams(tilLp);
        til.setHint("Budget for " + viewModel.getShortFormattedSelectedMonth() + " (" + sym + ")");
        TextInputEditText et = new TextInputEditText(requireContext());
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        et.setText(String.valueOf(res.budgetMinor / 100));
        til.addView(et);
        container.addView(til);

        ChipGroup presets = new ChipGroup(requireContext());
        LinearLayout.LayoutParams cgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cgLp.topMargin = Math.round(10 * d);
        presets.setLayoutParams(cgLp);

        long[] valuesMajor = "INR".equalsIgnoreCase(cur)
                ? new long[]{25000, 40000, 60000, 100000}
                : new long[]{1500, 2500, 4000, 6000};
        for (long val : valuesMajor) {
            Chip chip = new Chip(requireContext());
            chip.setText(CurrencyFormatter.format(val * 100L, cur));
            chip.setOnClickListener(v -> et.setText(String.valueOf(val)));
            presets.addView(chip);
        }
        container.addView(presets);

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Budget • " + monthLabel)
                .setView(container)
                .setPositiveButton("Save", (dialog, which) -> {
                    try {
                        String raw = et.getText() != null ? et.getText().toString().trim() : "";
                        double val = Double.parseDouble(raw);
                        if (val <= 0) throw new NumberFormatException();
                        prefs.setMonthlyBudgetMinor(year, month, Math.round(val * 100.0));
                        viewModel.refreshSummaryForBudgetChange();
                        Toast.makeText(requireContext(), "Saved budget for " + monthLabel, Toast.LENGTH_SHORT).show();
                    } catch (NumberFormatException e) {
                        Toast.makeText(requireContext(), "Enter a valid positive budget", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null);
        if (res.isManualOverride) {
            builder.setNeutralButton("Reset Override", (d2, w2) -> {
                prefs.clearMonthlyBudgetOverride(year, month);
                viewModel.refreshSummaryForBudgetChange();
                Toast.makeText(requireContext(), "Reverted to carried-forward budget", Toast.LENGTH_SHORT).show();
            });
        }
        builder.show();
    }
}
