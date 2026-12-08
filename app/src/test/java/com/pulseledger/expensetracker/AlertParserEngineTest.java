package com.pulseledger.expensetracker;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import com.pulseledger.expensetracker.domain.parser.AlertParserEngine;
import com.pulseledger.expensetracker.domain.parser.ParsedBankAlert;
import com.pulseledger.expensetracker.model.PaymentMethod;
import com.pulseledger.expensetracker.model.TransactionType;

import org.junit.Test;

public class AlertParserEngineTest {

    @Test
    public void parsesIndianUpiDebitAlert() {
        String sms = "Rs. 485.00 debited from a/c **1234 to VPA zepto@okaxis (Zepto) via UPI";
        ParsedBankAlert parsed = AlertParserEngine.parse(sms, 1_700_000_000_000L, "INR");

        assertNotNull(parsed);
        assertEquals(TransactionType.DEBIT, parsed.type);
        assertEquals(48500L, parsed.amountMinor);
        assertEquals("INR", parsed.currencyCode);
        assertEquals("Zepto", parsed.counterparty);
        assertEquals(PaymentMethod.UPI, parsed.paymentMethod);
    }

    @Test
    public void parsesFriendCreditAndDebitAlerts() {
        String credit = "Received ₹1,250.50 from Priya Verma on PhonePe UPI";
        ParsedBankAlert parsedCredit = AlertParserEngine.parse(credit, 1_700_000_000_000L, "INR");

        assertNotNull(parsedCredit);
        assertEquals(TransactionType.CREDIT, parsedCredit.type);
        assertEquals(125050L, parsedCredit.amountMinor);
        assertEquals("Priya Verma", parsedCredit.counterparty);
    }

    @Test
    public void ignoresOtpAndDeclinedAlerts() {
        assertNull(AlertParserEngine.parse("Your OTP for Rs. 500 transaction is 123456", 1_700_000_000_000L, "INR"));
        assertNull(AlertParserEngine.parse("Transaction of Rs. 999.00 failed due to insufficient balance", 1_700_000_000_000L, "INR"));
    }

    @Test
    public void deduplicatesSameAlertWithinTwoMinuteBucket() {
        long ts1 = 1_700_000_040_000L;
        long ts2 = ts1 + 30_000L;
        ParsedBankAlert sms = AlertParserEngine.parse("Paid ₹320 to Swiggy via UPI", ts1, "INR");
        ParsedBankAlert push = AlertParserEngine.parse("Paid ₹320.00 to Swiggy on Google Pay", ts2, "INR");

        assertNotNull(sms);
        assertNotNull(push);
        assertEquals(sms.dedupKey, push.dedupKey);
    }

    @Test
    public void parsesUsdCardAlert() {
        ParsedBankAlert parsed = AlertParserEngine.parse("Charged $24.75 at Trader Joe's using Visa Card", 1_700_000_000_000L, "USD");
        assertNotNull(parsed);
        assertEquals(TransactionType.DEBIT, parsed.type);
        assertEquals(2475L, parsed.amountMinor);
        assertEquals("USD", parsed.currencyCode);
        assertEquals(PaymentMethod.CARD, parsed.paymentMethod);
    }

    @Test
    public void distinguishesBankSendersFromPersonalPhoneNumbers() {
        org.junit.Assert.assertTrue(AlertParserEngine.isLikelyBankSender("AD-HDFCBK"));
        org.junit.Assert.assertTrue(AlertParserEngine.isLikelyBankSender("SBIINB"));
        org.junit.Assert.assertTrue(AlertParserEngine.isLikelyBankSender("56767"));
        org.junit.Assert.assertFalse(AlertParserEngine.isLikelyBankSender("+919876543210"));
        org.junit.Assert.assertFalse(AlertParserEngine.isLikelyBankSender("9876543210"));
    }

    @Test
    public void allowsSameAmountDifferentPayeeWithinTwoMinutes() {
        long ts = 1_700_000_040_000L;
        ParsedBankAlert a = AlertParserEngine.parse("Paid ₹150 to Swiggy via UPI", ts, "INR");
        ParsedBankAlert b = AlertParserEngine.parse("Paid ₹150 to Zepto via UPI", ts + 15_000L, "INR");
        assertNotNull(a);
        assertNotNull(b);
        org.junit.Assert.assertNotEquals(a.dedupKey, b.dedupKey);
    }

    @Test
    public void extractsHdfcToPeerInsteadOfSenderBankName() {
        String hdfcMultiline = "Sent Rs.1000.00\n"
                + "From HDFC Bank A/C *1234\n"
                + "To RAHUL SHARMA\n"
                + "On 27/11/26\n"
                + "Ref 633219485712";
        ParsedBankAlert parsed = AlertParserEngine.parse(hdfcMultiline, 1_700_000_000_000L, "INR");

        assertNotNull(parsed);
        assertEquals(TransactionType.DEBIT, parsed.type);
        assertEquals(100000L, parsed.amountMinor);
        assertEquals("Rahul Sharma", parsed.counterparty);
    }

    @Test
    public void prioritizesPeerNameOverVpaWhenBothPresent() {
        String sms = "Update: Rs.2,222.00 credited to HDFC Bank A/c **1234 on 27-11-26 from VPA priya.verma@oksbi (Priya Verma).";
        ParsedBankAlert parsed = AlertParserEngine.parse(sms, 1_700_000_000_000L, "INR");

        assertNotNull(parsed);
        assertEquals(TransactionType.CREDIT, parsed.type);
        assertEquals("Priya Verma", parsed.counterparty);
    }

    @Test
    public void fallsBackToUpiIdWhenNoPeerDisplayNameExists() {
        String debitUpi = "Sent Rs.250.00 From HDFC Bank A/C *1234 To 9876543210@ybl On 27/11/26 Ref 123456";
        ParsedBankAlert parsedDebit = AlertParserEngine.parse(debitUpi, 1_700_000_000_000L, "INR");

        assertNotNull(parsedDebit);
        assertEquals(TransactionType.DEBIT, parsedDebit.type);
        assertEquals("9876543210@ybl", parsedDebit.counterparty);
        assertEquals(PaymentMethod.UPI, parsedDebit.paymentMethod);

        String creditUpi = "Rs. 1,500.00 credited to HDFC Bank A/c **1234 on 27-11-26 from priya.verma@okaxis.";
        ParsedBankAlert parsedCredit = AlertParserEngine.parse(creditUpi, 1_700_000_000_000L, "INR");

        assertNotNull(parsedCredit);
        assertEquals(TransactionType.CREDIT, parsedCredit.type);
        assertEquals("priya.verma@okaxis", parsedCredit.counterparty);
        assertEquals(PaymentMethod.UPI, parsedCredit.paymentMethod);
    }

    @Test
    public void detectsCashWithdrawalAndCashDepositAlerts() {
        String atm = "Rs. 2,000.00 withdrawn from HDFC Bank A/c **1234 at ATM MG Road on 27-11-26.";
        ParsedBankAlert parsedAtm = AlertParserEngine.parse(atm, 1_700_000_000_000L, "INR");

        assertNotNull(parsedAtm);
        assertEquals(TransactionType.DEBIT, parsedAtm.type);
        assertEquals("Cash Withdrawal", parsedAtm.counterparty);
        assertEquals(PaymentMethod.CASH, parsedAtm.paymentMethod);

        String cashDeposit = "Rs. 5,000.00 deposited cash in HDFC Bank A/c **1234 at Andheri Branch on 27-11-26.";
        ParsedBankAlert parsedDeposit = AlertParserEngine.parse(cashDeposit, 1_700_000_000_000L, "INR");

        assertNotNull(parsedDeposit);
        assertEquals(TransactionType.CREDIT, parsedDeposit.type);
        assertEquals("Cash Deposit", parsedDeposit.counterparty);
        assertEquals(PaymentMethod.CASH, parsedDeposit.paymentMethod);
    }

    @Test
    public void parsesDelimitedUpiInfoAndIgnoresBankSupportEmails() {
        String infoSms = "Rs. 1,200.00 credited to HDFC Bank A/c xx1234 on 27-11-26; Info: UPI/P2A/4123456789/AMIT PATEL.";
        ParsedBankAlert parsedInfo = AlertParserEngine.parse(infoSms, 1_700_000_000_000L, "INR");

        assertNotNull(parsedInfo);
        assertEquals("Amit Patel", parsedInfo.counterparty);

        String genericWithSupportEmail = "Rs. 500.00 debited from HDFC Bank A/c **1234. Not you? Mail support@hdfcbank.com";
        ParsedBankAlert parsedFallback = AlertParserEngine.parse(genericWithSupportEmail, 1_700_000_000_000L, "INR");

        assertNotNull(parsedFallback);
        assertEquals("Merchant Payment", parsedFallback.counterparty);
    }

    @Test
    public void preservesWordsContainingPrepositionSubstringsLikeAngelOne() {
        String mandate = "UPI Mandate: Sent Rs.250.00 from HDFC Bank A/c 4624 To ANGEL ONE MUTUL FUND 26/11/26 Ref 100238609248 Not You? Call 18002586161/SMS BLOCK UPI to 7308080808";
        ParsedBankAlert parsed = AlertParserEngine.parse(mandate, 1_700_000_000_000L, "INR");

        assertNotNull(parsed);
        assertEquals(TransactionType.DEBIT, parsed.type);
        assertEquals(25000L, parsed.amountMinor);
        assertEquals("Angel One Mutul Fund", parsed.counterparty);
    }
}
