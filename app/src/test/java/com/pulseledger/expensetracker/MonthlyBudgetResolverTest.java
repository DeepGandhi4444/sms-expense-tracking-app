package com.pulseledger.expensetracker;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.pulseledger.expensetracker.domain.budget.MonthlyBudgetResolver;
import com.pulseledger.expensetracker.domain.budget.MonthlyBudgetResolver.BudgetResolution;

import org.junit.Test;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

public class MonthlyBudgetResolverTest {

    @Test
    public void carriesForwardLatestPriorBudgetWithoutOverwritingHistory() {
        Map<String, Long> overrides = new HashMap<>();
        long baseline = 4_000_000L; // ₹40,000

        overrides.put("2026-10", 3_500_000L); // ₹35,000 set in Oct 2026
        overrides.put("2026-12", 6_500_000L); // ₹65,000 manually overridden in Dec 2026

        // Before first override -> fallback baseline
        BudgetResolution sep = MonthlyBudgetResolver.resolveForMonth(overrides, baseline, 2026, Calendar.SEPTEMBER);
        assertEquals(4_000_000L, sep.budgetMinor);
        assertFalse(sep.isManualOverride);
        assertNull(sep.sourceYearMonth);

        // Oct -> explicit manual override preserved
        BudgetResolution oct = MonthlyBudgetResolver.resolveForMonth(overrides, baseline, 2026, Calendar.OCTOBER);
        assertEquals(3_500_000L, oct.budgetMinor);
        assertTrue(oct.isManualOverride);
        assertEquals("2026-10", oct.sourceYearMonth);

        // Nov -> not manually set, carries forward Oct (₹35,000)
        BudgetResolution nov = MonthlyBudgetResolver.resolveForMonth(overrides, baseline, 2026, Calendar.NOVEMBER);
        assertEquals(3_500_000L, nov.budgetMinor);
        assertFalse(nov.isManualOverride);
        assertEquals("2026-10", nov.sourceYearMonth);

        // Dec -> manual override (₹65,000), Oct & Nov remain ₹35,000!
        BudgetResolution dec = MonthlyBudgetResolver.resolveForMonth(overrides, baseline, 2026, Calendar.DECEMBER);
        assertEquals(6_500_000L, dec.budgetMinor);
        assertTrue(dec.isManualOverride);
        assertEquals("2026-12", dec.sourceYearMonth);

        // Jan 2027 -> carries forward Dec (₹65,000) across year boundary
        BudgetResolution jan27 = MonthlyBudgetResolver.resolveForMonth(overrides, baseline, 2027, Calendar.JANUARY);
        assertEquals(6_500_000L, jan27.budgetMinor);
        assertFalse(jan27.isManualOverride);
        assertEquals("2026-12", jan27.sourceYearMonth);

        // Removing Dec override reverts Dec & Jan 2027 to Oct's ₹35,000
        overrides.remove("2026-12");
        BudgetResolution decReverted = MonthlyBudgetResolver.resolveForMonth(overrides, baseline, 2026, Calendar.DECEMBER);
        assertEquals(3_500_000L, decReverted.budgetMinor);
        assertFalse(decReverted.isManualOverride);
        assertEquals("2026-10", decReverted.sourceYearMonth);
    }
}
