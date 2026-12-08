package com.pulseledger.expensetracker.domain.report;

import androidx.annotation.NonNull;

import com.pulseledger.expensetracker.data.local.TransactionEntity;
import com.pulseledger.expensetracker.model.ExpenseCategory;
import com.pulseledger.expensetracker.model.TransactionType;
import com.pulseledger.expensetracker.util.CurrencyFormatter;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class MonthlySummaryCalculator {

    private MonthlySummaryCalculator() {}

    @NonNull
    public static MonthlySummary compute(
            @NonNull List<TransactionEntity> transactions,
            long monthlyBudgetMinor,
            int year,
            int monthZeroBased
    ) {
        Calendar cal = Calendar.getInstance();
        cal.set(year, monthZeroBased, 1, 0, 0, 0);
        int daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH);

        long totalCredits = 0L;
        long totalDebits = 0L;
        long investment = 0L;
        long friendsSent = 0L;
        long friendsReceived = 0L;
        int needsReviewCount = 0;

        Map<ExpenseCategory, Long> categoryTotals = new EnumMap<>(ExpenseCategory.class);
        Map<String, Long> labelTotals = new HashMap<>();
        Map<String, long[]> merchantTotals = new HashMap<>(); // [0]=sum, [1]=count
        long[] dailyDebits = new long[daysInMonth];

        for (TransactionEntity tx : transactions) {
            if (tx.needsReview) needsReviewCount++;

            boolean isCredit = TransactionType.CREDIT.name().equals(tx.type);
            ExpenseCategory category = ExpenseCategory.fromId(tx.categoryId);
            boolean isFriend = category == ExpenseCategory.FRIENDS_RELATIVES || tx.isContactMatched;
            boolean isInvest = category == ExpenseCategory.INVESTMENT || "Investment".equalsIgnoreCase(tx.intentLabel);

            if (isCredit) {
                totalCredits += tx.amountMinor;
                if (isFriend) {
                    friendsReceived += tx.amountMinor;
                }
            } else {
                totalDebits += tx.amountMinor;
                if (isInvest) {
                    investment += tx.amountMinor;
                }
                if (isFriend) {
                    friendsSent += tx.amountMinor;
                }

                categoryTotals.put(category, categoryTotals.getOrDefault(category, 0L) + tx.amountMinor);
                labelTotals.put(tx.intentLabel, labelTotals.getOrDefault(tx.intentLabel, 0L) + tx.amountMinor);

                long[] mStats = merchantTotals.getOrDefault(tx.displayPayee, new long[]{0L, 0L});
                mStats[0] += tx.amountMinor;
                mStats[1] += 1L;
                merchantTotals.put(tx.displayPayee, mStats);

                cal.setTimeInMillis(tx.timestampEpochMs);
                int dayIdx = Math.max(0, Math.min(daysInMonth - 1, cal.get(Calendar.DAY_OF_MONTH) - 1));
                dailyDebits[dayIdx] += tx.amountMinor;
            }
        }

        long lifestyleSpend = Math.max(0L, totalDebits - investment);
        long netCashflow = totalCredits - totalDebits;
        int savingsRate = totalCredits > 0 ? (int) Math.round(((totalCredits - lifestyleSpend) * 100.0) / totalCredits) : 0;
        long remainingBudget = monthlyBudgetMinor - lifestyleSpend;

        List<MonthlySummary.CategoryBreakdown> catList = new ArrayList<>();
        for (Map.Entry<ExpenseCategory, Long> entry : categoryTotals.entrySet()) {
            float pct = totalDebits > 0 ? (entry.getValue() * 100f) / totalDebits : 0f;
            catList.add(new MonthlySummary.CategoryBreakdown(entry.getKey(), entry.getValue(), pct));
        }
        Collections.sort(catList, (a, b) -> Long.compare(b.amountMinor, a.amountMinor));

        List<MonthlySummary.LabelBreakdown> labelList = new ArrayList<>();
        for (Map.Entry<String, Long> entry : labelTotals.entrySet()) {
            labelList.add(new MonthlySummary.LabelBreakdown(entry.getKey(), entry.getValue()));
        }
        Collections.sort(labelList, (a, b) -> Long.compare(b.amountMinor, a.amountMinor));

        List<MonthlySummary.MerchantBreakdown> merchantList = new ArrayList<>();
        for (Map.Entry<String, long[]> entry : merchantTotals.entrySet()) {
            merchantList.add(new MonthlySummary.MerchantBreakdown(entry.getKey(), entry.getValue()[0], (int) entry.getValue()[1]));
        }
        Collections.sort(merchantList, (a, b) -> Long.compare(b.amountMinor, a.amountMinor));
        if (merchantList.size() > 5) {
            merchantList = new ArrayList<>(merchantList.subList(0, 5));
        }

        // Determine max active day so pace curve stops cleanly at current/last active day
        Calendar now = Calendar.getInstance();
        int maxDayToPlot = daysInMonth;
        if (now.get(Calendar.YEAR) == year && now.get(Calendar.MONTH) == monthZeroBased) {
            maxDayToPlot = now.get(Calendar.DAY_OF_MONTH);
        }
        List<Long> cumulative = new ArrayList<>();
        long running = 0L;
        for (int i = 0; i < maxDayToPlot; i++) {
            running += dailyDebits[i];
            cumulative.add(running);
        }

        return new MonthlySummary(
                totalCredits,
                totalDebits,
                lifestyleSpend,
                investment,
                friendsSent,
                friendsReceived,
                netCashflow,
                savingsRate,
                remainingBudget,
                daysInMonth,
                transactions.size(),
                needsReviewCount,
                catList,
                labelList,
                merchantList,
                cumulative
        );
    }

    @NonNull
    public static String buildShareableText(@NonNull MonthlySummary summary, @NonNull String monthTitle, @NonNull String currency) {
        StringBuilder sb = new StringBuilder();
        sb.append("PulseLedger Monthly Report — ").append(monthTitle).append("\n");
        sb.append("----------------------------------\n");
        sb.append("Earnings (+): ").append(CurrencyFormatter.format(summary.totalCreditsMinor, currency)).append("\n");
        sb.append("Total Debits (-): ").append(CurrencyFormatter.format(summary.totalDebitsMinor, currency)).append("\n");
        sb.append("Lifestyle Spend: ").append(CurrencyFormatter.format(summary.lifestyleSpendingMinor, currency)).append("\n");
        sb.append("Investments: ").append(CurrencyFormatter.format(summary.investmentMinor, currency)).append("\n");
        sb.append("Friends & Relatives: Sent ")
                .append(CurrencyFormatter.format(summary.friendsSentMinor, currency))
                .append(" | Received ")
                .append(CurrencyFormatter.format(summary.friendsReceivedMinor, currency))
                .append("\n");
        sb.append("Net Cashflow: ").append(CurrencyFormatter.format(summary.netCashflowMinor, currency))
                .append(" (Savings Rate: ").append(summary.savingsRatePercent).append("%)\n\n");
        sb.append("Top Categories:\n");
        for (MonthlySummary.CategoryBreakdown c : summary.categoryBreakdowns) {
            sb.append("• ").append(c.category.displayName)
                    .append(": ").append(CurrencyFormatter.format(c.amountMinor, currency))
                    .append(String.format(" (%.1f%%)\n", c.percent));
        }
        return sb.toString();
    }
}
