package com.pulseledger.expensetracker;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.pulseledger.expensetracker.data.local.TransactionEntity;
import com.pulseledger.expensetracker.domain.advisor.SavingsAdvisorEngine;
import com.pulseledger.expensetracker.domain.advisor.SavingsPlanResult;
import com.pulseledger.expensetracker.domain.report.MonthlySummary;
import com.pulseledger.expensetracker.domain.report.MonthlySummaryCalculator;
import com.pulseledger.expensetracker.model.ExpenseCategory;
import com.pulseledger.expensetracker.model.TransactionType;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;

public class SavingsAdvisorEngineTest {

    @Test
    public void generatesLocalSmartSavingsPlanWithoutGeminiKey() {
        long now = System.currentTimeMillis();
        TransactionEntity income = new TransactionEntity();
        income.amountMinor = 4000000L;
        income.type = TransactionType.CREDIT.name();
        income.categoryId = ExpenseCategory.SALARY_INCOME.id;
        income.intentLabel = "Earning";
        income.displayPayee = "Salary";
        income.timestampEpochMs = now;

        TransactionEntity dining = new TransactionEntity();
        dining.amountMinor = 1200000L;
        dining.type = TransactionType.DEBIT.name();
        dining.categoryId = ExpenseCategory.FOOD_DINING.id;
        dining.intentLabel = "Casual Spending";
        dining.displayPayee = "Swiggy";
        dining.timestampEpochMs = now;

        Calendar cal = Calendar.getInstance();
        MonthlySummary summary = MonthlySummaryCalculator.compute(
                Arrays.asList(income, dining),
                2500000L,
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH)
        );

        SavingsPlanResult result = SavingsAdvisorEngine.generatePlan(
                summary,
                3500000L,
                "Save for emergency fund",
                "INR",
                ""
        );

        assertFalse(result.poweredByGemini);
        assertFalse(result.actionTips.isEmpty());
        assertTrue(result.weeklyChallenge.contains("Save for emergency fund"));
    }
}
