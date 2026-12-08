package com.pulseledger.expensetracker.ui.screens;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.pulseledger.expensetracker.R;
import com.pulseledger.expensetracker.data.prefs.AppPreferences;
import com.pulseledger.expensetracker.domain.advisor.SavingsAdvisorEngine;
import com.pulseledger.expensetracker.domain.advisor.SavingsPlanResult;
import com.pulseledger.expensetracker.domain.report.MonthlySummary;
import com.pulseledger.expensetracker.ui.MainViewModel;
import com.pulseledger.expensetracker.util.CurrencyFormatter;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SavingsPlanFragment extends Fragment {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private MonthlySummary currentSummary;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_savings_plan, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        MainViewModel viewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        AppPreferences prefs = viewModel.getRepository().getPrefs();
        String cur = prefs.getCurrencyCode();

        TextView tvBadge = view.findViewById(R.id.tv_engine_badge);
        TextView tvGoalSummary = view.findViewById(R.id.tv_goal_progress_summary);
        LinearProgressIndicator progressGoal = view.findViewById(R.id.progress_savings_goal);
        TextInputLayout tilGoal = view.findViewById(R.id.til_savings_goal);
        TextInputEditText etGoal = view.findViewById(R.id.et_savings_goal);
        ChipGroup cgPresets = view.findViewById(R.id.cg_savings_presets);
        TextInputEditText etPrompt = view.findViewById(R.id.et_savings_prompt);
        MaterialButton btnGenerate = view.findViewById(R.id.btn_generate_plan);
        TextView tvHeadline = view.findViewById(R.id.tv_plan_headline);
        TextView tvGap = view.findViewById(R.id.tv_plan_gap);
        LinearLayout llTips = view.findViewById(R.id.ll_plan_tips);
        TextView tvChallenge = view.findViewById(R.id.tv_plan_challenge);

        tilGoal.setPrefixText(CurrencyFormatter.symbolFor(cur) + " ");
        etGoal.setText(String.valueOf(prefs.getMonthlySavingsGoalMinor() / 100));
        etPrompt.setText(prefs.getUserSavingsPrompt());

        String[] presets = {
                "Build emergency fund",
                "Trim food delivery",
                "Save for a trip",
                "Protect groceries"
        };
        for (String preset : presets) {
            Chip chip = new Chip(requireContext());
            chip.setText(preset);
            chip.setEnsureMinTouchTargetSize(false);
            chip.setOnClickListener(v -> etPrompt.setText(preset));
            cgPresets.addView(chip);
        }

        boolean hasKey = !prefs.getGeminiApiKey().isEmpty();
        tvBadge.setText(hasKey ? "Gemini AI Ready" : "Smart Local Engine");

        Runnable updateGoalProgress = () -> {
            if (currentSummary == null) return;
            long goalMinor = prefs.getMonthlySavingsGoalMinor();
            long surplus = Math.max(0L, currentSummary.totalCreditsMinor - currentSummary.lifestyleSpendingMinor);
            tvGoalSummary.setText("Surplus " + CurrencyFormatter.format(surplus, cur)
                    + " of " + CurrencyFormatter.format(goalMinor, cur) + " target");
            int pct = goalMinor > 0 ? (int) Math.min(100, Math.round((surplus * 100.0) / goalMinor)) : 0;
            progressGoal.setProgress(pct, true);
        };

        Runnable runPlan = () -> {
            if (currentSummary == null) return;
            long goalMinor = prefs.getMonthlySavingsGoalMinor();
            try {
                String g = etGoal.getText() != null ? etGoal.getText().toString().trim() : "";
                if (!g.isEmpty()) {
                    goalMinor = Math.round(Double.parseDouble(g) * 100.0);
                    prefs.setMonthlySavingsGoalMinor(goalMinor);
                }
            } catch (NumberFormatException ignored) {}

            updateGoalProgress.run();

            String req = etPrompt.getText() != null ? etPrompt.getText().toString().trim() : "";
            prefs.setUserSavingsPrompt(req);

            btnGenerate.setEnabled(false);
            btnGenerate.setText("Analyzing spending...");

            final long finalGoal = goalMinor;
            executor.execute(() -> {
                SavingsPlanResult plan = SavingsAdvisorEngine.generatePlan(
                        currentSummary,
                        finalGoal,
                        req,
                        prefs.getCurrencyCode(),
                        prefs.getGeminiApiKey()
                );
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    btnGenerate.setEnabled(true);
                    btnGenerate.setText("Refresh Action Plan");
                    tvBadge.setText(plan.engineLabel);
                    tvHeadline.setText(plan.headline);
                    tvGap.setText(plan.gapAnalysis);
                    tvChallenge.setText(plan.weeklyChallenge);

                    llTips.removeAllViews();
                    int idx = 1;
                    for (SavingsPlanResult.ActionTip tip : plan.actionTips) {
                        addTipCard(llTips, idx++, tip);
                    }
                });
            });
        };

        btnGenerate.setOnClickListener(v -> runPlan.run());

        viewModel.getMonthlySummary().observe(getViewLifecycleOwner(), summary -> {
            currentSummary = summary;
            if (summary != null) {
                runPlan.run();
            }
        });
    }

    private void addTipCard(LinearLayout parent, int index, SavingsPlanResult.ActionTip tip) {
        float d = getResources().getDisplayMetrics().density;

        MaterialCardView card = new MaterialCardView(requireContext());
        card.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_card));
        card.setStrokeColor(ContextCompat.getColor(requireContext(), R.color.card_stroke));
        card.setStrokeWidth(Math.round(1 * d));
        card.setRadius(18f * d);
        card.setCardElevation(0f);

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = Math.round(10 * d);
        card.setLayoutParams(cardLp);

        LinearLayout body = new LinearLayout(requireContext());
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * d);
        body.setPadding(pad, Math.round(14 * d), pad, Math.round(14 * d));

        LinearLayout headerRow = new LinearLayout(requireContext());
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView numBadge = new TextView(requireContext());
        int bSize = Math.round(24 * d);
        LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(bSize, bSize);
        numLp.setMarginEnd(Math.round(10 * d));
        numBadge.setLayoutParams(numLp);
        numBadge.setGravity(Gravity.CENTER);
        numBadge.setBackgroundResource(R.drawable.bg_circle_badge);
        numBadge.setText(String.valueOf(index));
        numBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.brand_primary));
        numBadge.setTextSize(12f);
        numBadge.setTypeface(null, Typeface.BOLD);

        TextView title = new TextView(requireContext());
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        title.setText(tip.title);
        title.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
        title.setTextSize(15f);
        title.setTypeface(null, Typeface.BOLD);

        headerRow.addView(numBadge);
        headerRow.addView(title);
        body.addView(headerRow);

        if (tip.estimatedImpact != null && !tip.estimatedImpact.isEmpty()) {
            TextView impact = new TextView(requireContext());
            LinearLayout.LayoutParams impLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            impLp.topMargin = Math.round(8 * d);
            impLp.bottomMargin = Math.round(6 * d);
            impact.setLayoutParams(impLp);
            impact.setBackgroundResource(R.drawable.bg_status_pill);
            impact.setPadding(Math.round(10 * d), Math.round(4 * d), Math.round(10 * d), Math.round(4 * d));
            impact.setText(tip.estimatedImpact);
            impact.setTextColor(ContextCompat.getColor(requireContext(), R.color.gain_color));
            impact.setTextSize(12f);
            impact.setTypeface(null, Typeface.BOLD);
            body.addView(impact);
        }

        TextView detail = new TextView(requireContext());
        detail.setText(tip.detail);
        detail.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        detail.setTextSize(13f);
        detail.setLineSpacing(2f * d, 1f);
        body.addView(detail);

        card.addView(body);
        parent.addView(card);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }
}
