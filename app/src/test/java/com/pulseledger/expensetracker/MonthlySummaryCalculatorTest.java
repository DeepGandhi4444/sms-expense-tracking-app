package com.pulseledger.expensetracker;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.pulseledger.expensetracker.data.local.TransactionEntity;
import com.pulseledger.expensetracker.domain.report.MonthlySummary;
import com.pulseledger.expensetracker.domain.report.MonthlySummaryCalculator;
import com.pulseledger.expensetracker.model.ExpenseCategory;
import com.pulseledger.expensetracker.model.TransactionType;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

public class MonthlySummaryCalculatorTest {

    @Test
    public void separatesInvestmentsAndCountsFriendsInBothDirections() {
        Calendar cal = Calendar.getInstance();
        cal.set(2026, Calendar.NOVEMBER, 10, 12, 0, 0);
        long ts = cal.getTimeInMillis();

        TransactionEntity salary = makeTx(5000000L, TransactionType.CREDIT, ExpenseCategory.SALARY_INCOME, "Earning", false, ts);
        TransactionEntity sip = makeTx(1000000L, TransactionType.DEBIT, ExpenseCategory.INVESTMENT, "Investment", false, ts);
        TransactionEntity groceries = makeTx(200000L, TransactionType.DEBIT, ExpenseCategory.GROCERIES, "Essential", false, ts);
        TransactionEntity friendSent = makeTx(150000L, TransactionType.DEBIT, ExpenseCategory.FRIENDS_RELATIVES, "Friends & Family", true, ts);
        TransactionEntity friendRec = makeTx(80000L, TransactionType.CREDIT, ExpenseCategory.FRIENDS_RELATIVES, "Friends & Family", true, ts);

        List<TransactionEntity> list = Arrays.asList(salary, sip, groceries, friendSent, friendRec);
        MonthlySummary summary = MonthlySummaryCalculator.compute(list, 2000000L, 2026, Calendar.NOVEMBER);

        assertEquals(5080000L, summary.totalCreditsMinor);
        assertEquals(1350000L, summary.totalDebitsMinor);
        assertEquals(1000000L, summary.investmentMinor);
        assertEquals(350000L, summary.lifestyleSpendingMinor);
        assertEquals(150000L, summary.friendsSentMinor);
        assertEquals(80000L, summary.friendsReceivedMinor);
        assertEquals(3730000L, summary.netCashflowMinor);
        assertEquals(1650000L, summary.remainingBudgetMinor);

        String share = MonthlySummaryCalculator.buildShareableText(summary, "November 2026", "INR");
        assertTrue(share.contains("PulseLedger Monthly Report"));
        assertTrue(share.contains("Friends & Relatives"));
    }

    private TransactionEntity makeTx(long minor, TransactionType type, ExpenseCategory cat, String label, boolean friend, long ts) {
        TransactionEntity e = new TransactionEntity();
        e.amountMinor = minor;
        e.currencyCode = "INR";
        e.type = type.name();
        e.categoryId = cat.id;
        e.intentLabel = label;
        e.isContactMatched = friend;
        e.displayPayee = "Payee";
        e.timestampEpochMs = ts;
        return e;
    }
}
