package com.pulseledger.expensetracker.domain.budget;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.Map;

/**
 * Resolves month-wise expense budgets with automatic carry-forward from the most recent
 * prior month without mutating historical records.
 */
public final class MonthlyBudgetResolver {

    public static final class BudgetResolution {
        public final long budgetMinor;
        public final boolean isManualOverride;
        @Nullable
        public final String sourceYearMonth;

        public BudgetResolution(long budgetMinor, boolean isManualOverride, @Nullable String sourceYearMonth) {
            this.budgetMinor = budgetMinor;
            this.isManualOverride = isManualOverride;
            this.sourceYearMonth = sourceYearMonth;
        }
    }

    private MonthlyBudgetResolver() {}

    @NonNull
    public static String formatYearMonth(int year, int monthZeroBased) {
        int safeMonth = Math.max(1, Math.min(12, monthZeroBased + 1));
        return String.format(Locale.US, "%04d-%02d", year, safeMonth);
    }

    @NonNull
    public static String formatReadableMonth(@NonNull String yearMonth) {
        try {
            String[] parts = yearMonth.split("-");
            if (parts.length == 2) {
                int y = Integer.parseInt(parts[0]);
                int m = Integer.parseInt(parts[1]) - 1;
                Calendar c = Calendar.getInstance();
                c.set(y, m, 1, 0, 0, 0);
                return new SimpleDateFormat("MMM yyyy", Locale.US).format(c.getTime());
            }
        } catch (Exception ignored) {
        }
        return yearMonth;
    }

    @NonNull
    public static BudgetResolution resolveForMonth(
            @NonNull Map<String, Long> monthOverrides,
            long fallbackDefaultMinor,
            int year,
            int monthZeroBased
    ) {
        String targetYm = formatYearMonth(year, monthZeroBased);
        Long direct = monthOverrides.get(targetYm);
        if (direct != null && direct > 0L) {
            return new BudgetResolution(direct, true, targetYm);
        }

        String bestPriorYm = null;
        long bestPriorAmount = fallbackDefaultMinor;
        for (Map.Entry<String, Long> entry : monthOverrides.entrySet()) {
            String ym = entry.getKey();
            Long val = entry.getValue();
            if (ym == null || val == null || val <= 0L) {
                continue;
            }
            if (ym.compareTo(targetYm) < 0 && (bestPriorYm == null || ym.compareTo(bestPriorYm) > 0)) {
                bestPriorYm = ym;
                bestPriorAmount = val;
            }
        }

        if (bestPriorYm != null) {
            return new BudgetResolution(bestPriorAmount, false, bestPriorYm);
        }
        return new BudgetResolution(fallbackDefaultMinor, false, null);
    }
}
