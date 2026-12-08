package com.pulseledger.expensetracker.domain.advisor;

import androidx.annotation.NonNull;

import java.util.List;

public class SavingsPlanResult {

    public static class ActionTip {
        @NonNull public final String title;
        @NonNull public final String detail;
        @NonNull public final String estimatedImpact;

        public ActionTip(@NonNull String title, @NonNull String detail, @NonNull String estimatedImpact) {
            this.title = title;
            this.detail = detail;
            this.estimatedImpact = estimatedImpact;
        }
    }

    public final boolean poweredByGemini;
    @NonNull public final String engineLabel;
    @NonNull public final String headline;
    @NonNull public final String gapAnalysis;
    @NonNull public final String weeklyChallenge;
    @NonNull public final List<ActionTip> actionTips;

    public SavingsPlanResult(
            boolean poweredByGemini,
            @NonNull String engineLabel,
            @NonNull String headline,
            @NonNull String gapAnalysis,
            @NonNull String weeklyChallenge,
            @NonNull List<ActionTip> actionTips
    ) {
        this.poweredByGemini = poweredByGemini;
        this.engineLabel = engineLabel;
        this.headline = headline;
        this.gapAnalysis = gapAnalysis;
        this.weeklyChallenge = weeklyChallenge;
        this.actionTips = actionTips;
    }
}
