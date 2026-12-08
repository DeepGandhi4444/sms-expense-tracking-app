package com.pulseledger.expensetracker;

import static org.junit.Assert.assertEquals;

import com.pulseledger.expensetracker.domain.classifier.MerchantClassifier;
import com.pulseledger.expensetracker.model.ExpenseCategory;
import com.pulseledger.expensetracker.model.TransactionType;

import org.junit.Test;

public class MerchantClassifierTest {

    @Test
    public void classifiesKnownBusinessesAutomatically() {
        assertEquals(ExpenseCategory.GROCERIES, MerchantClassifier.classify("Zepto India", TransactionType.DEBIT));
        assertEquals(ExpenseCategory.GROCERIES, MerchantClassifier.classify("Blinkit Superstore", TransactionType.DEBIT));
        assertEquals(ExpenseCategory.FOOD_DINING, MerchantClassifier.classify("Swiggy Instafood", TransactionType.DEBIT));
        assertEquals(ExpenseCategory.INVESTMENT, MerchantClassifier.classify("Zerodha Coin SIP", TransactionType.DEBIT));
        assertEquals(ExpenseCategory.TRANSPORT, MerchantClassifier.classify("Uber Trip", TransactionType.DEBIT));
        assertEquals(ExpenseCategory.BILLS_UTILITIES, MerchantClassifier.classify("Airtel Fiber", TransactionType.DEBIT));
        assertEquals(ExpenseCategory.SALARY_INCOME, MerchantClassifier.classify("TechCorp Payroll", TransactionType.CREDIT));
    }

    @Test
    public void normalizesPayeeKeysConsistently() {
        assertEquals("zepto india", MerchantClassifier.normalizePayeeKey("  Zepto-India!! "));
    }
}
