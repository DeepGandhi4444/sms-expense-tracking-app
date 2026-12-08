package com.pulseledger.expensetracker;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.pulseledger.expensetracker.data.local.TransactionEntity;
import com.pulseledger.expensetracker.domain.classifier.MerchantClassifier;
import com.pulseledger.expensetracker.domain.parser.AlertParserEngine;
import com.pulseledger.expensetracker.domain.parser.ParsedBankAlert;
import com.pulseledger.expensetracker.domain.parser.ParsedBankAlert.AlertRole;
import com.pulseledger.expensetracker.domain.parser.TransactionMergeHelper;
import com.pulseledger.expensetracker.domain.parser.TransactionMergeHelper.Decision;
import com.pulseledger.expensetracker.model.ExpenseCategory;
import com.pulseledger.expensetracker.model.TransactionType;

import org.junit.Test;

public class AlertParserAndMergeTest {

    @Test
    public void mergesBankDebitWithMerchantConfirmationInBothOrders() {
        long tBank = 1_700_000_000_000L;
        long tAirtel = tBank + 90_000L;

        String bankSms = "Sent Rs.824.82 From HDFC Bank A/C *4624 To Airtel On 27/11/26 Ref 133411855210 Not You? Call 18002586161/SMS BLOCK UPI to 7308080808";
        String airtelSms = "Dear Customer, we have received your payment of Rs. 824.82 for your Airtel Xstream ID 123456. Thank you for paying!";

        ParsedBankAlert bank = AlertParserEngine.parse(bankSms, tBank, "INR");
        ParsedBankAlert airtel = AlertParserEngine.parse(airtelSms, tAirtel, "INR");

        assertNotNull(bank);
        assertNotNull(airtel);
        assertEquals(AlertRole.BANK_ACTUAL, bank.alertRole);
        assertEquals(AlertRole.MERCHANT_CONFIRMATION, airtel.alertRole);
        assertEquals(TransactionType.DEBIT, airtel.type);
        assertEquals("Airtel", bank.counterparty);

        TransactionEntity bankRow = toEntity(bank, tBank);
        assertEquals(Decision.SKIP_KEEP_EXISTING, TransactionMergeHelper.evaluateMerge(bankRow, airtel, tAirtel));

        TransactionEntity airtelRow = toEntity(airtel, tAirtel);
        assertEquals(Decision.UPGRADE_EXISTING_WITH_INCOMING, TransactionMergeHelper.evaluateMerge(airtelRow, bank, tBank));
    }

    @Test
    public void mergesEMandatePreDebitAndActualDeductionPreferringActualDeduction() {
        long tNotice = 1_700_000_000_000L;
        long tActual = tNotice + (24L * 3600_000L);

        String mandateNotice = "E-Mandate! Rs. 250.00 will be debited from HDFC Bank A/c *4624 on 26/11/26 towards ANGEL ONE MUTUAL FUND. UMN 41e58a1390c83260e06abcdef1234567";
        String actualDeduction = "UPI Mandate: Sent Rs.250.00 from HDFC Bank A/c 4624 To ANGEL ONE MUTUL FUND 26/11/26 Ref 100238609248 Not You? Call 18002586161/SMS BLOCK UPI to 7308080808";

        ParsedBankAlert notice = AlertParserEngine.parse(mandateNotice, tNotice, "INR");
        ParsedBankAlert actual = AlertParserEngine.parse(actualDeduction, tActual, "INR");

        assertNotNull(notice);
        assertNotNull(actual);
        assertEquals(AlertRole.MANDATE_NOTICE, notice.alertRole);
        assertEquals(AlertRole.BANK_ACTUAL, actual.alertRole);
        assertTrue(notice.isMandateRelated);
        assertTrue(actual.isMandateRelated);
        assertEquals("Angel One Mutul Fund", actual.counterparty);

        // If notice arrived first, actual deduction upgrades it
        TransactionEntity noticeEntity = toEntity(notice, tNotice);
        assertEquals(Decision.UPGRADE_EXISTING_WITH_INCOMING, TransactionMergeHelper.evaluateMerge(noticeEntity, actual, tActual));

        // If actual arrived first (e.g. inbox date DESC sync), notice skips cleanly
        TransactionEntity actualEntity = toEntity(actual, tActual);
        assertEquals(Decision.SKIP_KEEP_EXISTING, TransactionMergeHelper.evaluateMerge(actualEntity, notice, tNotice));
    }

    @Test
    public void stripsMandateUmnAndMergesSecondaryHexUmnMandateAlert() {
        long ts = 1_700_000_000_000L;
        String namedMandate = "UPI Mandate: Sent Rs.69.00 from HDFC Bank A/c 4624 To SPOTIFY INDIA PVT LTD mandate UMN 6d8dda7561714defa8b9f0f51d253c30@axisb";
        String hexMandate = "AutoPay debit Rs.69.00 for mandate UMN 6d8dda7561714defa8b9f0f51d253c30@axisb";

        ParsedBankAlert pNamed = AlertParserEngine.parse(namedMandate, ts, "INR");
        ParsedBankAlert pHex = AlertParserEngine.parse(hexMandate, ts + 60_000L, "INR");

        assertNotNull(pNamed);
        assertNotNull(pHex);
        assertEquals("Spotify India Pvt Ltd", pNamed.counterparty);
        assertEquals(AlertRole.MANDATE_NOTICE, pHex.alertRole);

        TransactionEntity hexEntity = toEntity(pHex, ts + 60_000L);
        assertEquals(Decision.UPGRADE_EXISTING_WITH_INCOMING, TransactionMergeHelper.evaluateMerge(hexEntity, pNamed, ts));
    }

    @Test
    public void classifiesImpsHankersnestCreditAsSalaryInsteadOfFriends() {
        long ts = 1_700_000_000_000L;
        String impsCredit = "Update: Rs. 35,250.00 credited to HDFC Bank A/c **4624 on 05-11-26 from IMPS - Hankersnest Ref 630912345678.";

        ParsedBankAlert parsed = AlertParserEngine.parse(impsCredit, ts, "INR");
        assertNotNull(parsed);
        assertEquals(TransactionType.CREDIT, parsed.type);
        assertEquals("Hankersnest", parsed.counterparty);
        assertEquals("IMPS", parsed.transferRail);
        assertTrue(TransactionMergeHelper.shouldSkipContactAutoMatch(parsed));
        assertEquals(ExpenseCategory.SALARY_INCOME, MerchantClassifier.classify(parsed));

        String p2pCredit = "Received Rs. 1,250.50 from Priya Verma on PhonePe UPI";
        ParsedBankAlert p2p = AlertParserEngine.parse(p2pCredit, ts, "INR");
        assertNotNull(p2p);
        assertFalse(TransactionMergeHelper.shouldSkipContactAutoMatch(p2p));
    }

    @Test
    public void preservesUntruncatedFullSmsAndHandlesRefundsAndReminders() {
        long ts = 1_700_000_000_000L;
        String longSms = "Sent Rs.824.82 From HDFC Bank A/C *4624 To Airtel On 27/11/26 Ref 133411855210 Not You? Call 18002586161 or SMS BLOCK UPI to 7308080808 immediately to block unauthorized access and verify your statement online.";
        ParsedBankAlert parsed = AlertParserEngine.parse(longSms, ts, "INR");
        assertNotNull(parsed);
        assertTrue(parsed.rawSnippet.endsWith("..."));
        assertEquals(longSms, parsed.fullMessage);
        assertFalse(parsed.fullMessage.endsWith("..."));

        ParsedBankAlert refund = AlertParserEngine.parse("Your order payment of Rs. 450.00 has been refunded to your HDFC Bank A/c *4624", ts, "INR");
        assertNotNull(refund);
        assertEquals(TransactionType.CREDIT, refund.type);

        assertNull(AlertParserEngine.parse("HDFC Bank Card bill generated for Rs. 12,500. Minimum due Rs. 625 due date 05/12/26", ts, "INR"));
    }

    @Test
    public void keepsTrashedTransactionsExcludedAcrossResyncsAndSeparatesDistinctMerchants() {
        long ts = 1_700_000_000_000L;
        String bankSms = "Sent Rs.824.82 From HDFC Bank A/C *4624 To Airtel On 27/11/26 Ref 133411855210";
        ParsedBankAlert parsedBank = AlertParserEngine.parse(bankSms, ts, "INR");
        assertNotNull(parsedBank);

        TransactionEntity trashed = toEntity(parsedBank, ts);
        trashed.isTrashed = true;
        trashed.trashedAtEpochMs = ts + 5_000L;

        assertEquals(Decision.SKIP_KEEP_EXISTING, TransactionMergeHelper.evaluateMerge(trashed, parsedBank, ts));

        String airtelConfirm = "Thank you for your payment of Rs. 824.82 for Airtel Fiber.";
        ParsedBankAlert parsedConfirm = AlertParserEngine.parse(airtelConfirm, ts + 60_000L, "INR");
        assertNotNull(parsedConfirm);
        assertEquals(Decision.SKIP_KEEP_EXISTING, TransactionMergeHelper.evaluateMerge(trashed, parsedConfirm, ts + 60_000L));

        ParsedBankAlert swiggy = AlertParserEngine.parse("Paid Rs. 150 to Swiggy via UPI", ts, "INR");
        ParsedBankAlert zepto = AlertParserEngine.parse("Paid Rs. 150 to Zepto via UPI", ts + 10_000L, "INR");
        assertNotNull(swiggy);
        assertNotNull(zepto);
        assertEquals(Decision.NO_MERGE, TransactionMergeHelper.evaluateMerge(toEntity(swiggy, ts), zepto, ts + 10_000L));
    }

    private static TransactionEntity toEntity(ParsedBankAlert p, long ts) {
        TransactionEntity e = new TransactionEntity();
        e.amountMinor = p.amountMinor;
        e.currencyCode = p.currencyCode;
        e.type = p.type.name();
        e.timestampEpochMs = ts;
        e.rawCounterparty = p.counterparty;
        e.displayPayee = p.counterparty;
        e.rawAlertSnippet = p.rawSnippet;
        e.fullAlertMessage = p.fullMessage;
        e.alertRole = p.alertRole.name();
        e.dedupKey = p.dedupKey;
        return e;
    }
}
