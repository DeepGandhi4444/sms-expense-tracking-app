package com.pulseledger.expensetracker.ui.screens;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.pulseledger.expensetracker.MainActivity;
import com.pulseledger.expensetracker.R;
import com.pulseledger.expensetracker.data.prefs.AppPreferences;
import com.pulseledger.expensetracker.domain.report.MonthlySummary;
import com.pulseledger.expensetracker.ui.MainViewModel;
import com.pulseledger.expensetracker.ui.views.CategoryIconHelper;
import com.pulseledger.expensetracker.ui.views.DonutChartView;
import com.pulseledger.expensetracker.ui.views.SpendingPaceView;
import com.pulseledger.expensetracker.util.CurrencyFormatter;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class ReportFragment extends Fragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_report, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        MainViewModel viewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        AppPreferences prefs = viewModel.getRepository().getPrefs();

        TextView tvNet = view.findViewById(R.id.tv_report_net);
        LinearProgressIndicator progressRatio = view.findViewById(R.id.progress_cashflow_ratio);
        TextView tvIncome = view.findViewById(R.id.tv_report_income);
        TextView tvSpend = view.findViewById(R.id.tv_report_spend);
        TextView tvInvested = view.findViewById(R.id.tv_report_invested);
        TextView tvFriendsSent = view.findViewById(R.id.tv_friends_sent);
        TextView tvFriendsRec = view.findViewById(R.id.tv_friends_received);
        TextView tvFriendsPill = view.findViewById(R.id.tv_friends_net_pill);
        DonutChartView donutChart = view.findViewById(R.id.donut_chart);
        LinearLayout llCategories = view.findViewById(R.id.ll_category_rows);
        TextView tvPaceStatus = view.findViewById(R.id.tv_pace_status_pill);
        SpendingPaceView paceChart = view.findViewById(R.id.pace_chart);
        LinearLayout llIntentLabels = view.findViewById(R.id.ll_intent_labels);
        LinearLayout llTopPayees = view.findViewById(R.id.ll_top_payees);

        viewModel.getMonthlySummary().observe(getViewLifecycleOwner(), summary -> {
            if (summary == null) return;
            String cur = prefs.getCurrencyCode();
            Calendar selCal = viewModel.getSelectedMonth().getValue();
            if (selCal == null) selCal = Calendar.getInstance();
            long budgetMinor = prefs.getMonthlyBudgetMinor(selCal.get(Calendar.YEAR), selCal.get(Calendar.MONTH));

            String netSign = summary.netCashflowMinor >= 0 ? "+" : "";
            tvNet.setText(netSign + CurrencyFormatter.format(summary.netCashflowMinor, cur));
            tvNet.setTextColor(ContextCompat.getColor(requireContext(),
                    summary.netCashflowMinor >= 0 ? R.color.gain_color : R.color.loss_color));

            long totalFlow = summary.totalCreditsMinor + summary.totalDebitsMinor;
            int outRatio = totalFlow > 0
                    ? (int) Math.min(100, Math.round((summary.totalDebitsMinor * 100.0) / totalFlow))
                    : 0;
            progressRatio.setProgress(outRatio, true);

            tvIncome.setText(CurrencyFormatter.format(summary.totalCreditsMinor, cur));
            tvSpend.setText(CurrencyFormatter.format(summary.lifestyleSpendingMinor, cur));
            tvInvested.setText(CurrencyFormatter.format(summary.investmentMinor, cur));

            tvFriendsSent.setText(CurrencyFormatter.format(summary.friendsSentMinor, cur));
            tvFriendsRec.setText(CurrencyFormatter.format(summary.friendsReceivedMinor, cur));
            long friendsDiff = summary.friendsSentMinor - summary.friendsReceivedMinor;
            if (friendsDiff > 0) {
                tvFriendsPill.setText("Net sent " + CurrencyFormatter.format(friendsDiff, cur));
                tvFriendsPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.friends_color));
            } else if (friendsDiff < 0) {
                tvFriendsPill.setText("Net got +" + CurrencyFormatter.format(-friendsDiff, cur));
                tvFriendsPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.gain_color));
            } else {
                tvFriendsPill.setText("All settled");
                tvFriendsPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            }

            List<DonutChartView.Slice> slices = new ArrayList<>();
            llCategories.removeAllViews();
            for (MonthlySummary.CategoryBreakdown c : summary.categoryBreakdowns) {
                int color = ContextCompat.getColor(requireContext(), c.category.colorResId);
                slices.add(new DonutChartView.Slice(c.category.displayName, c.amountMinor, color));
                addCategoryRow(viewModel, llCategories, c, color, cur);
            }
            if (summary.categoryBreakdowns.isEmpty()) {
                addEmptyRow(llCategories, "No debits logged for this month yet.");
            }

            donutChart.setData(slices, CurrencyFormatter.format(summary.totalDebitsMinor, cur), "Total Debits");

            paceChart.setPaceData(
                    summary.cumulativeDailyDebits,
                    budgetMinor,
                    summary.daysInMonth,
                    CurrencyFormatter.format(budgetMinor, cur)
            );
            boolean overBudget = summary.totalDebitsMinor > budgetMinor;
            tvPaceStatus.setText(overBudget ? "Over Budget" : "On Track");
            tvPaceStatus.setTextColor(ContextCompat.getColor(requireContext(),
                    overBudget ? R.color.warning_color : R.color.brand_teal));

            llIntentLabels.removeAllViews();
            if (summary.labelBreakdowns.isEmpty()) {
                addEmptyRow(llIntentLabels, "No labeled debits yet.");
            } else {
                for (MonthlySummary.LabelBreakdown lb : summary.labelBreakdowns) {
                    addKeyValueRow(llIntentLabels, lb.label, CurrencyFormatter.format(lb.amountMinor, cur), null, null);
                }
            }

            llTopPayees.removeAllViews();
            if (summary.topMerchants.isEmpty()) {
                addEmptyRow(llTopPayees, "No payees yet this month.");
            } else {
                int rank = 1;
                for (MonthlySummary.MerchantBreakdown m : summary.topMerchants) {
                    String badge = String.valueOf(rank++);
                    String right = CurrencyFormatter.format(m.amountMinor, cur) + " (" + m.count + "x)";
                    addKeyValueRow(llTopPayees, m.payee, right, badge, v -> openActivitySearch(viewModel, m.payee));
                }
            }
        });
    }

    private void addCategoryRow(
            MainViewModel viewModel,
            LinearLayout parent,
            MonthlySummary.CategoryBreakdown c,
            int color,
            String currency
    ) {
        float density = getResources().getDisplayMetrics().density;

        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.HORIZONTAL);
        container.setGravity(Gravity.CENTER_VERTICAL);
        container.setPadding(0, Math.round(9 * density), 0, Math.round(9 * density));
        container.setOnClickListener(v -> openActivitySearch(viewModel, c.category.displayName));

        ImageView icon = new ImageView(requireContext());
        int iconSize = Math.round(36 * density);
        int iconPad = Math.round(8 * density);
        icon.setLayoutParams(new LinearLayout.LayoutParams(iconSize, iconSize));
        icon.setPadding(iconPad, iconPad, iconPad, iconPad);
        CategoryIconHelper.applyBadge(icon, c.category);
        container.addView(icon);

        LinearLayout rightCol = new LinearLayout(requireContext());
        rightCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMarginStart(Math.round(12 * density));
        rightCol.setLayoutParams(colLp);

        LinearLayout top = new LinearLayout(requireContext());
        top.setOrientation(LinearLayout.HORIZONTAL);

        TextView name = new TextView(requireContext());
        name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        name.setText(c.category.displayName);
        name.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
        name.setTextSize(14f);
        name.setTypeface(null, Typeface.BOLD);

        TextView amt = new TextView(requireContext());
        amt.setText(CurrencyFormatter.format(c.amountMinor, currency) + String.format(Locale.US, " • %.0f%%", c.percent));
        amt.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        amt.setTextSize(13f);
        amt.setFontFeatureSettings("tnum");

        top.addView(name);
        top.addView(amt);
        rightCol.addView(top);

        LinearProgressIndicator bar = new LinearProgressIndicator(requireContext());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(6 * density);
        bar.setLayoutParams(lp);
        bar.setTrackThickness(Math.round(5 * density));
        bar.setProgress(Math.max(2, Math.round(c.percent)));
        bar.setIndicatorColor(color);
        bar.setTrackColor(ContextCompat.getColor(requireContext(), R.color.surface_elevated));
        bar.setTrackCornerRadius(Math.round(4 * density));
        rightCol.addView(bar);

        container.addView(rightCol);
        parent.addView(container);
    }

    private void addKeyValueRow(
            LinearLayout parent,
            String leftText,
            String rightText,
            @Nullable String badgeText,
            @Nullable View.OnClickListener onClick
    ) {
        float d = getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Math.round(8 * d), 0, Math.round(8 * d));
        if (onClick != null) {
            row.setOnClickListener(onClick);
        }

        if (badgeText != null) {
            TextView badge = new TextView(requireContext());
            int sz = Math.round(24 * d);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(sz, sz);
            bLp.setMarginEnd(Math.round(10 * d));
            badge.setLayoutParams(bLp);
            badge.setGravity(Gravity.CENTER);
            badge.setBackgroundResource(R.drawable.bg_circle_badge);
            badge.setText(badgeText);
            badge.setTextSize(11f);
            badge.setTypeface(null, Typeface.BOLD);
            badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.brand_primary));
            row.addView(badge);
        }

        TextView left = new TextView(requireContext());
        left.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        left.setText(leftText);
        left.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
        left.setTextSize(14f);

        TextView right = new TextView(requireContext());
        right.setText(rightText);
        right.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        right.setTextSize(13f);
        right.setTypeface(null, Typeface.BOLD);
        right.setFontFeatureSettings("tnum");

        row.addView(left);
        row.addView(right);
        parent.addView(row);
    }

    private void addEmptyRow(LinearLayout parent, String msg) {
        TextView tv = new TextView(requireContext());
        tv.setText(msg);
        tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        tv.setTextSize(13f);
        parent.addView(tv);
    }

    private void openActivitySearch(MainViewModel viewModel, String query) {
        viewModel.requestActivityFilter(R.id.chip_filter_all);
        viewModel.requestActivitySearch(query);
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).navigateToTab(R.id.nav_activity);
        }
    }
}
