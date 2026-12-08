package com.pulseledger.expensetracker.domain.report;

import androidx.annotation.NonNull;

import com.pulseledger.expensetracker.model.ExpenseCategory;

import java.util.List;

public class MonthlySummary {

    public static class CategoryBreakdown {
        public final ExpenseCategory category;
        public final long amountMinor;
        public final float percent;

        public CategoryBreakdown(ExpenseCategory category, long amountMinor, float percent) {
            this.category = category;
            this.amountMinor = amountMinor;
            this.percent = percent;
        }
    }

    public static class LabelBreakdown {
        public final String label;
        public final long amountMinor;

        public LabelBreakdown(String label, long amountMinor) {
            this.label = label;
            this.amountMinor = amountMinor;
        }
    }

    public static class MerchantBreakdown {
        public final String payee;
        public final long amountMinor;
        public final int count;

        public MerchantBreakdown(String payee, long amountMinor, int count) {
            this.payee = payee;
            this.amountMinor = amountMinor;
            this.count = count;
        }
    }

    public final long totalCreditsMinor;
    public final long totalDebitsMinor;
    public final long lifestyleSpendingMinor; // Excludes Investment label
    public final long investmentMinor;
    public final long friendsSentMinor;
    public final long friendsReceivedMinor;
    public final long netCashflowMinor;
    public final int savingsRatePercent;
    public final long remainingBudgetMinor;
    public final int daysInMonth;
    public final int transactionCount;
    public final int needsReviewCount;
    @NonNull public final List<CategoryBreakdown> categoryBreakdowns;
    @NonNull public final List<LabelBreakdown> labelBreakdowns;
    @NonNull public final List<MerchantBreakdown> topMerchants;
    @NonNull public final List<Long> cumulativeDailyDebits;

    public MonthlySummary(
            long totalCreditsMinor,
            long totalDebitsMinor,
            long lifestyleSpendingMinor,
            long investmentMinor,
            long friendsSentMinor,
            long friendsReceivedMinor,
            long netCashflowMinor,
            int savingsRatePercent,
            long remainingBudgetMinor,
            int daysInMonth,
            int transactionCount,
            int needsReviewCount,
            @NonNull List<CategoryBreakdown> categoryBreakdowns,
            @NonNull List<LabelBreakdown> labelBreakdowns,
            @NonNull List<MerchantBreakdown> topMerchants,
            @NonNull List<Long> cumulativeDailyDebits
    ) {
        this.totalCreditsMinor = totalCreditsMinor;
        this.totalDebitsMinor = totalDebitsMinor;
        this.lifestyleSpendingMinor = lifestyleSpendingMinor;
        this.investmentMinor = investmentMinor;
        this.friendsSentMinor = friendsSentMinor;
        this.friendsReceivedMinor = friendsReceivedMinor;
        this.netCashflowMinor = netCashflowMinor;
        this.savingsRatePercent = savingsRatePercent;
        this.remainingBudgetMinor = remainingBudgetMinor;
        this.daysInMonth = daysInMonth;
        this.transactionCount = transactionCount;
        this.needsReviewCount = needsReviewCount;
        this.categoryBreakdowns = categoryBreakdowns;
        this.labelBreakdowns = labelBreakdowns;
        this.topMerchants = topMerchants;
        this.cumulativeDailyDebits = cumulativeDailyDebits;
    }
}
