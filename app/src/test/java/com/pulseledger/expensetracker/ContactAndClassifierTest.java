package com.pulseledger.expensetracker;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.pulseledger.expensetracker.data.contacts.ContactMatcher;
import com.pulseledger.expensetracker.data.contacts.ContactMatcher.ContactEntry;
import com.pulseledger.expensetracker.domain.classifier.MerchantClassifier;
import com.pulseledger.expensetracker.model.ExpenseCategory;
import com.pulseledger.expensetracker.model.TransactionType;
import com.pulseledger.expensetracker.ui.sheets.ContactPickerDialog;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ContactAndClassifierTest {

    @Test
    public void matchesContactFromPhoneBasedUpiIdAndHandle() {
        List<ContactEntry> contacts = Arrays.asList(
                new ContactEntry("Rahul Sharma", "+91 98765 43210"),
                new ContactEntry("Priya Verma", "9988776655"),
                new ContactEntry("Vaishali Airtel", "9820011223"),
                new ContactEntry("Cash", "9111111111")
        );
        Map<String, String> phoneIndex = new HashMap<>();
        phoneIndex.put("9876543210", "Rahul Sharma");
        phoneIndex.put("9988776655", "Priya Verma");

        assertEquals("Rahul Sharma", ContactMatcher.matchContactFromDirectory("9876543210@ybl", contacts, phoneIndex));
        assertEquals("Priya Verma", ContactMatcher.matchContactFromDirectory("priya.verma@okaxis", contacts, phoneIndex));
        assertNull(ContactMatcher.matchContactFromDirectory("Airtel", contacts, phoneIndex));
        assertTrue(MerchantClassifier.isKnownMerchantName("Airtel"));
        assertFalse(MerchantClassifier.isKnownMerchantName("Rahul Sharma"));
        assertNull(ContactMatcher.matchContactFromDirectory("Cash Withdrawal", contacts, phoneIndex));
        assertNull(ContactMatcher.matchContactFromDirectory("Cash Deposit", contacts, phoneIndex));
    }

    @Test
    public void preventsSubstringContactMatchLikeDeepInsidePradeep() {
        List<ContactEntry> contactsWithOnlyDeep = Arrays.asList(
                new ContactEntry("Deep", "9800000001"),
                new ContactEntry("Deepak C Hankersnest", "9800000002")
        );
        // Must NEVER match "Deep" via substring inside "PRADEEP"
        assertNull(ContactMatcher.matchContactFromDirectory(
                "Aum Pradeep Patel", contactsWithOnlyDeep, Collections.emptyMap()));
        assertTrue(ContactMatcher.wasLegacySubstringOnlyMatch("Aum Pradeep Patel", "Deep"));
        assertFalse(ContactMatcher.wasLegacySubstringOnlyMatch("Zomato", "John Smith"));

        // With friend contact saved as "Aum Patel Hankersnest", whole-word token match resolves Aum cleanly
        List<ContactEntry> fullContacts = Arrays.asList(
                new ContactEntry("Deep", "9800000001"),
                new ContactEntry("Aum Patel Hankersnest", "9800000003"),
                new ContactEntry("Deepak C Hankersnest", "9800000002")
        );
        assertEquals("Aum Patel Hankersnest", ContactMatcher.matchContactFromDirectory(
                "Aum Pradeep Patel", fullContacts, Collections.emptyMap()));
        assertFalse(ContactMatcher.wasLegacySubstringOnlyMatch("Aum Pradeep Patel", "Aum Patel Hankersnest"));
        assertNull(ContactMatcher.matchContactFromDirectory(
                "Hankersnest", fullContacts, Collections.emptyMap()));
        assertNull(ContactMatcher.matchContactFromDirectory(
                "Patel Tea Stall", fullContacts, Collections.emptyMap()));
        assertEquals("Deep", ContactMatcher.matchContactFromDirectory(
                "Deep", fullContacts, Collections.emptyMap()));
    }

    @Test
    public void filtersContactsByNameAndNormalizedPhoneDigits() {
        List<ContactEntry> contacts = Arrays.asList(
                new ContactEntry("Rahul Sharma", "+91 98765 43210"),
                new ContactEntry("Priya Verma", "9988776655"),
                new ContactEntry("Mom", null)
        );

        assertEquals(3, ContactPickerDialog.filterContacts(contacts, "").size());
        List<ContactEntry> byName = ContactPickerDialog.filterContacts(contacts, "rah");
        assertEquals(1, byName.size());
        assertEquals("Rahul Sharma", byName.get(0).name);

        List<ContactEntry> byDigits = ContactPickerDialog.filterContacts(contacts, "9876543");
        assertEquals(1, byDigits.size());
        assertEquals("Rahul Sharma", byDigits.get(0).name);

        assertEquals(Collections.emptyList(), ContactPickerDialog.filterContacts(contacts, "nonexistent"));
    }

    @Test
    public void classifiesCashWithdrawalAndCashDepositConsistently() {
        assertEquals(
                ExpenseCategory.OTHER,
                MerchantClassifier.classify("Cash Withdrawal HDFC ATM", TransactionType.DEBIT)
        );
        assertEquals(
                ExpenseCategory.SALARY_INCOME,
                MerchantClassifier.classify("Cash Deposit Andheri Branch", TransactionType.CREDIT)
        );
    }
}
