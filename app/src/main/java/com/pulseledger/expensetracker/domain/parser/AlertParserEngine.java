package com.pulseledger.expensetracker.domain.parser;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.pulseledger.expensetracker.domain.parser.ParsedBankAlert.AlertRole;
import com.pulseledger.expensetracker.model.PaymentMethod;
import com.pulseledger.expensetracker.model.TransactionType;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Context-aware parser for incoming bank/UPI SMS, AutoPay mandates, salary credits,
 * merchant confirmations, and push notifications.
 */
public final class AlertParserEngine {

    private static final Pattern AMOUNT_PATTERN = Pattern.compile(
            "(?:(₹|rs\\.?|inr|\\$|usd|€|eur|£|gbp)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?))",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern DEBIT_VERBS = Pattern.compile(
            "\\b(debited|debit(?!\\s*card)|spent|paid|sent|withdrawn|deduct(?:ed)?|charged|purchase|txn of|payment of|dr)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CREDIT_VERBS = Pattern.compile(
            "\\b(credited|received|deposited|refund|refunded|reversed|reversal|cashback|got|added|cr)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern IGNORE_PATTERN = Pattern.compile(
            "\\b(otp|one time password|verification code|declined|failed|unsuccessful|insufficient|bounced|dishonoured|cancelled|expired|due date|minimum due|total amount due|bill generated|statement ready|statement is ready|payment reminder|apply now|pre-approved|loan offer|collect request|has requested)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern BANK_LEDGER_PATTERN = Pattern.compile(
            "\\b(?:debited\\s+(?:from|in)|credited\\s+(?:to|in|into)|withdrawn\\s+(?:from|at)|deposited\\s+(?:in|into|to)|spent\\s+on|sent\\s+(?:₹|rs\\.?|inr|\\$|usd|eur|gbp)[^\\r\\n]{0,40}\\bfrom\\b|(?:hdfc|icici|sbi|axis|kotak|idfc|pnb|bob|indusind|yes|federal|canara|rbl|hsbc|citi|union bank|bank of baroda)[\\w\\s]{0,16}\\b(?:a/c|acct|account|card)|(?:a/c|acct|account)\\s*(?:xx|\\*+|no\\.?|ending)[0-9x*]{2,8}|avl\\.?\\s*bal|available\\s+bal)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern MERCHANT_CONFIRMATION_PATTERN = Pattern.compile(
            "\\b(?:thank\\s+you\\s+for\\s+(?:your\\s+|making\\s+)?payment|thanks\\s+for\\s+(?:paying|your\\s+payment)|we\\s+have\\s+received\\s+(?:your\\s+)?payment|received\\s+(?:your\\s+)?payment|payment\\s+(?:of\\s+[^\\r\\n.]{1,30}\\s+)?(?:has\\s+been\\s+|is\\s+)?(?:received|successful|confirmed|completed|processed)|bill\\s+payment\\s+(?:of\\s+[^\\r\\n.]{1,30}\\s+)?(?:received|successful)|recharge\\s+(?:of\\s+[^\\r\\n.]{1,30}\\s+)?(?:is\\s+|was\\s+)?(?:successful|confirmed|done)|order\\s+payment\\s+(?:of\\s+[^\\r\\n.]{1,30}\\s+)?confirmed)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern MANDATE_FUTURE_PATTERN = Pattern.compile(
            "\\b(?:will\\s+be\\s+(?:auto[- ]?)?(?:debited|deducted|charged)|to\\s+be\\s+(?:auto[- ]?)?(?:debited|deducted)|e-?mandate\\s+(?:notification|alert|created|registered|approved|scheduled)|mandate\\s+(?:notification|alert|created|registered|approved|scheduled)|pre-debit|upcoming\\s+(?:autopay|mandate|si)|autopay\\s+(?:alert|notification|scheduled|reminder|created|due)|auto[- ]?debit\\s+scheduled|standing\\s+instruction)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern MANDATE_SIGNAL_PATTERN = Pattern.compile(
            "\\b(?:mandate|e-?mandate|autopay|auto[- ]?pay|umn|standing\\s+instruction)\\b|[0-9a-f]{24,36}",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern STRONG_CREDIT_OUTCOME_PATTERN = Pattern.compile(
            "\\b(?:credited\\s+(?:to|in|into|with)|has\\s+been\\s+credited|is\\s+credited|amount\\s+credited|(?:refund|refunded|reversed|cashback)\\s+(?:of|to|in|for|is|has)|salary\\s+(?:of\\s+[^\\r\\n]{0,25})?(?:credited|deposited|received)|received\\s+(?:in|into)\\s+(?:your\\s+)?(?:a/c|ac|acct|account)|deposited\\s+(?:in|into)\\s+(?:your\\s+)?(?:a/c|ac|acct|account))\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern STRONG_DEBIT_OUTCOME_PATTERN = Pattern.compile(
            "\\b(?:debited\\s+(?:from|by|for|towards)|deducted\\s+(?:from|for)|withdrawn\\s+(?:from|at)|spent\\s+on|will\\s+be\\s+(?:auto[- ]?)?(?:debited|deducted|charged)|sent\\s+(?:₹|rs\\.?|inr|\\$|usd|eur|gbp))\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern VPA_WITH_NAME_PATTERN = Pattern.compile(
            "(?:(?:to|from|by|at|towards)\\s+)?(?:vpa\\s+)?[A-Za-z0-9._-]+@[A-Za-z0-9]{2,20}(?![A-Za-z0-9]|\\.[A-Za-z])\\s*\\(([^()]{2,45})\\)",
            Pattern.CASE_INSENSITIVE
    );

    private static final String PARTY_CAPTURE =
            "([A-Za-z0-9][A-Za-z0-9 .&'\\-_/@]{1,56}?)"
            + "(?=[ \\t]+(?:(?:via|on|using|ref|utr|rrn|upi|vpa|avl|bal|not\\s+you|not|a/c|ac|acct|card|mandate|umn|autopay|at|for|from|to)\\b|\\S+@\\S+|\\d{2}[-/]\\d{2})|\\.(?=[\\s\\r\\n,;]|$)|[\\r\\n,;]|$)";

    private static final Pattern DEBIT_PRIMARY_PARTY_PATTERN = Pattern.compile(
            "(?:paid\\s+to|sent\\s+to|transfer(?:red)?\\s+to|\\bto|\\btowards|\\bat|merchant)[:\\s]+" + PARTY_CAPTURE,
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CREDIT_PRIMARY_PARTY_PATTERN = Pattern.compile(
            "(?:received\\s+from|credited\\s+(?:from|by)|deposited\\s+by|\\bfrom|\\bby)[:\\s]+" + PARTY_CAPTURE,
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SECONDARY_INFO_PARTY_PATTERN = Pattern.compile(
            "(?:info[:\\-\\s]+|(?:by|via|from|to|at|for)[:\\s]+)" + PARTY_CAPTURE,
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SLASH_INFO_PATTERN = Pattern.compile(
            "(?:info[:\\-\\s]+([A-Za-z0-9@._\\- /]{3,60}?)|\\b((?:upi|imps|neft|rtgs|ach)\\s*[/\\-]\\s*[A-Za-z0-9@._\\- /]{3,60}?))(?=[ \\t]+(?:(?:via|on|using|ref|utr|rrn|avl|bal|not\\s+you|mandate|umn|autopay|at)\\b|\\d{2}[-/]\\d{2})|[\\r\\n.,;]|$)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern P2P_NOTIFICATION_DEBIT_PATTERN = Pattern.compile(
            "^(?:you\\s+)?(?:paid|sent)[ \\t]+([A-Za-z][A-Za-z .&'\\-]{1,36}?)(?=[ \\t]+(?:rs\\.?|inr|usd|eur|gbp|\\u20B9|\\$|on\\b)|$)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern P2P_NOTIFICATION_CREDIT_PATTERN = Pattern.compile(
            "^([A-Za-z][A-Za-z .&'\\-]{1,36}?)[ \\t]+(?:paid\\s+you|sent\\s+you|transferred)(?=[ \\t]|$)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern VPA_HANDLE_PATTERN = Pattern.compile(
            "(?<![A-Za-z0-9._-])([A-Za-z0-9._-]{2,40}@[A-Za-z0-9]{2,20})(?![A-Za-z0-9]|\\.[A-Za-z])",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CASH_WITHDRAWAL_PATTERN = Pattern.compile(
            "\\b(?:cash\\s+withdr\\w*|cash\\s+wdl|atm\\s+withdr\\w*|atm\\s+wdl|cash\\s+dispensed|withdrawn[^\\r\\n.]{0,60}\\batm\\b|\\batm\\b[^\\r\\n.]{0,40}\\bwithdr\\w*)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CASH_DEPOSIT_PATTERN = Pattern.compile(
            "\\b(?:cash\\s+deposit\\w*|cash\\s+dep|deposited\\s+cash|cash\\s+deposited|cdm\\s+deposit\\w*|by\\s+cash|deposited[^\\r\\n.]{0,40}(?:cash|cdm))\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final String[] OWN_BANK_TOKENS = {
            "hdfc", "hdfc bank", "icici", "icici bank", "sbi", "state bank", "state bank of india",
            "axis", "axis bank", "kotak", "kotak bank", "kotak mahindra", "kotak mahindra bank",
            "pnb", "punjab national bank", "bob", "bank of baroda", "canara", "canara bank",
            "idfc", "idfc first", "idfc first bank", "indusind", "indusind bank",
            "yes", "yes bank", "federal", "federal bank", "union bank", "union bank of india",
            "indian bank", "bank of india", "boi", "central bank", "uco bank", "ucobank",
            "rbl", "rbl bank", "hsbc", "citi", "citibank", "standard chartered", "scb",
            "bandhan", "bandhan bank", "au bank", "au small finance bank", "dbs",
            "karur vysya", "south indian bank", "karnataka bank", "iob", "indian overseas bank",
            "paytm payments bank", "airtel payments bank", "jio payments bank", "ippb", "bank"
    };

    private AlertParserEngine() {}

    /**
     * Returns true for bank/UPI alphanumeric sender IDs (e.g. AD-HDFCBK, SBIINB) or shortcodes,
     * and false for regular personal mobile numbers (e.g. +919876543210).
     */
    public static boolean isLikelyBankSender(@Nullable String senderAddress) {
        if (senderAddress == null) return false;
        String trimmed = senderAddress.trim();
        if (trimmed.isEmpty()) return false;
        // Alphanumeric sender IDs (HDFCBK, AD-ICICIB, VK-PAYTM) always contain at least one letter
        for (int i = 0; i < trimmed.length(); i++) {
            if (Character.isLetter(trimmed.charAt(i))) {
                return true;
            }
        }
        // Purely numeric shortcodes (<= 6 digits, e.g., 56767) are service senders; 7+ digits are personal numbers
        String digits = trimmed.replaceAll("[^0-9]", "");
        return !digits.isEmpty() && digits.length() <= 6;
    }

    @Nullable
    public static ParsedBankAlert parse(@Nullable String rawText, long timestampMs, @NonNull String defaultCurrency) {
        if (rawText == null) return null;
        String fullMessage = rawText.trim();
        String text = fullMessage.replace('\n', ' ').replaceAll("\\s+", " ").trim();
        if (text.length() < 8) return null;

        if (IGNORE_PATTERN.matcher(text).find()) {
            return null;
        }

        Matcher amountMatcher = AMOUNT_PATTERN.matcher(text);
        if (!amountMatcher.find()) {
            return null;
        }

        String currencyToken = amountMatcher.group(1);
        String numberToken = amountMatcher.group(2);
        if (numberToken == null) return null;

        long amountMinor = parseAmountToMinor(numberToken);
        if (amountMinor <= 0L) return null;

        AlertRole alertRole = detectAlertRole(text);
        boolean isMandateRelated = alertRole == AlertRole.MANDATE_NOTICE
                || MANDATE_SIGNAL_PATTERN.matcher(text).find();

        TransactionType type = resolveTransactionType(text, alertRole);
        if (type == null) {
            return null;
        }

        String currencyCode = resolveCurrency(currencyToken, defaultCurrency);
        PaymentMethod method = detectPaymentMethod(text);
        String transferRail = detectTransferRail(text, method);
        String counterparty = extractCounterparty(text, type, alertRole);
        if ("Cash Withdrawal".equals(counterparty) || "Cash Deposit".equals(counterparty)) {
            method = PaymentMethod.CASH;
            transferRail = "CASH";
        } else if (counterparty.contains("@")) {
            method = PaymentMethod.UPI;
            transferRail = "UPI";
        }

        // If a secondary mandate execution alert yielded only a 20+ hex UMN hash (or VPA starting with one),
        // classify it as MANDATE_NOTICE so any named bank debit row automatically takes precedence.
        String lowerParty = counterparty.toLowerCase(Locale.US);
        String localPart = lowerParty.contains("@") ? lowerParty.substring(0, lowerParty.indexOf('@')) : lowerParty;
        if (isMandateRelated && localPart.matches("^[0-9a-f]{20,}$")) {
            alertRole = AlertRole.MANDATE_NOTICE;
        }

        // 2-minute bucket + counterparty deduplication key prevents double-logging identical alerts
        // while cross-alert merge rules handle Bank<->Merchant and E-Mandate<->Deduction over wider windows.
        long bucket = timestampMs / 120_000L;
        String cleanParty = counterparty.toLowerCase(Locale.US).replaceAll("[^a-z0-9]", "");
        String dedupKey = type.name() + "_" + amountMinor + "_" + currencyCode + "_" + cleanParty + "_" + bucket;

        String snippet = text.length() > 140 ? text.substring(0, 140) + "..." : text;
        return new ParsedBankAlert(
                amountMinor,
                currencyCode,
                type,
                counterparty,
                method,
                dedupKey,
                snippet,
                fullMessage,
                alertRole,
                transferRail,
                isMandateRelated
        );
    }

    @NonNull
    private static AlertRole detectAlertRole(@NonNull String text) {
        if (MANDATE_FUTURE_PATTERN.matcher(text).find()) {
            return AlertRole.MANDATE_NOTICE;
        }
        boolean hasBankLedger = BANK_LEDGER_PATTERN.matcher(text).find();
        if (!hasBankLedger && MERCHANT_CONFIRMATION_PATTERN.matcher(text).find()) {
            return AlertRole.MERCHANT_CONFIRMATION;
        }
        if (hasBankLedger) {
            return AlertRole.BANK_ACTUAL;
        }
        String lower = text.toLowerCase(Locale.US);
        if (lower.contains("google pay") || lower.contains("phonepe") || lower.contains("paytm")
                || lower.contains("gpay") || lower.contains("bhim")) {
            return AlertRole.UPI_APP_LEDGER;
        }
        return AlertRole.BANK_ACTUAL;
    }

    @Nullable
    private static TransactionType resolveTransactionType(@NonNull String text, @NonNull AlertRole role) {
        if (role == AlertRole.MERCHANT_CONFIRMATION) {
            // Confirmations like "We have received your payment of Rs. 824.82" confirm an expense you paid.
            return TransactionType.DEBIT;
        }

        boolean isDebit = DEBIT_VERBS.matcher(text).find();
        boolean isCredit = CREDIT_VERBS.matcher(text).find();
        if (!isDebit && !isCredit) {
            return null;
        }
        if (isCredit && !isDebit) {
            return TransactionType.CREDIT;
        }
        if (isDebit && !isCredit) {
            return TransactionType.DEBIT;
        }

        if (role == AlertRole.MANDATE_NOTICE) {
            return TransactionType.DEBIT;
        }
        if (STRONG_CREDIT_OUTCOME_PATTERN.matcher(text).find()) {
            return TransactionType.CREDIT;
        }
        if (STRONG_DEBIT_OUTCOME_PATTERN.matcher(text).find()) {
            return TransactionType.DEBIT;
        }

        Matcher dm = DEBIT_VERBS.matcher(text);
        Matcher cm = CREDIT_VERBS.matcher(text);
        int dPos = dm.find() ? dm.start() : Integer.MAX_VALUE;
        int cPos = cm.find() ? cm.start() : Integer.MAX_VALUE;
        return (cPos < dPos) ? TransactionType.CREDIT : TransactionType.DEBIT;
    }

    @NonNull
    private static String detectTransferRail(@NonNull String text, @NonNull PaymentMethod fallbackMethod) {
        String lower = text.toLowerCase(Locale.US);
        if (lower.contains("imps")) return "IMPS";
        if (lower.contains("neft")) return "NEFT";
        if (lower.contains("rtgs")) return "RTGS";
        if (lower.contains("nach") || lower.contains("ach") || lower.contains("ecs")) return "ACH";
        if (lower.contains("upi") || lower.contains("vpa") || lower.contains("gpay")
                || lower.contains("google pay") || lower.contains("phonepe") || lower.contains("paytm")) {
            return "UPI";
        }
        return fallbackMethod.name();
    }

    private static long parseAmountToMinor(@NonNull String numberStr) {
        try {
            String cleaned = numberStr.replace(",", "");
            double val = Double.parseDouble(cleaned);
            return Math.round(val * 100.0);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    @NonNull
    private static String resolveCurrency(@Nullable String token, @NonNull String fallback) {
        if (token == null) return fallback;
        String t = token.toLowerCase(Locale.US);
        if (t.contains("₹") || t.contains("rs") || t.contains("inr")) return "INR";
        if (t.contains("$") || t.contains("usd")) return "USD";
        if (t.contains("€") || t.contains("eur")) return "EUR";
        if (t.contains("£") || t.contains("gbp")) return "GBP";
        return fallback;
    }

    @NonNull
    private static PaymentMethod detectPaymentMethod(@NonNull String text) {
        String lower = text.toLowerCase(Locale.US);
        if (lower.contains("upi") || lower.contains("gpay") || lower.contains("google pay")
                || lower.contains("phonepe") || lower.contains("paytm") || lower.contains("vpa")
                || lower.contains("bhim")) {
            return PaymentMethod.UPI;
        }
        if (lower.contains("card") || lower.contains("visa") || lower.contains("mastercard") || lower.contains("rupay")) {
            return PaymentMethod.CARD;
        }
        if (lower.contains("neft") || lower.contains("imps") || lower.contains("rtgs") || lower.contains("a/c") || lower.contains("account")) {
            return PaymentMethod.BANK_TRANSFER;
        }
        return PaymentMethod.BANK_TRANSFER;
    }

    @NonNull
    private static String extractCounterparty(
            @NonNull String text,
            @NonNull TransactionType type,
            @NonNull AlertRole alertRole
    ) {
        String cashLabel = detectCashTransfer(text, type);
        if (cashLabel != null) {
            return cashLabel;
        }

        // Priority 1a: Explicit parenthesized peer name next to a VPA, e.g. "to VPA rahul@ybl (Rahul Sharma)"
        Matcher vpaWithName = VPA_WITH_NAME_PATTERN.matcher(text);
        while (vpaWithName.find()) {
            String candidate = extractValidPeerName(vpaWithName.group(1));
            if (candidate != null) {
                return candidate;
            }
        }

        // Priority 1b: P2P app notification formats like "Paid Rahul Sharma Rs 500" or "Rahul Sharma paid you Rs 500"
        Pattern p2pPattern = type == TransactionType.DEBIT
                ? P2P_NOTIFICATION_DEBIT_PATTERN
                : P2P_NOTIFICATION_CREDIT_PATTERN;
        Matcher p2pMatcher = p2pPattern.matcher(text.trim());
        if (p2pMatcher.find()) {
            String candidate = extractValidPeerName(p2pMatcher.group(1));
            if (candidate != null) {
                return candidate;
            }
        }

        // Priority 1c: Directional recipient/sender match (debit prefers To/At; credit prefers From/By)
        Pattern primaryPattern = type == TransactionType.DEBIT
                ? DEBIT_PRIMARY_PARTY_PATTERN
                : CREDIT_PRIMARY_PARTY_PATTERN;
        String primaryPeer = findFirstValidPeer(primaryPattern.matcher(text));
        if (primaryPeer != null) {
            return primaryPeer;
        }

        // Priority 1d: Delimited transfer info (e.g. "IMPS - Hankersnest", "UPI/P2A/12345/AMIT PATEL")
        Matcher slashMatcher = SLASH_INFO_PATTERN.matcher(text);
        while (slashMatcher.find()) {
            String rawChain = slashMatcher.group(1) != null ? slashMatcher.group(1) : slashMatcher.group(2);
            String candidate = extractPeerFromDelimitedTransfer(rawChain);
            if (candidate != null) {
                return candidate;
            }
        }

        // Priority 1e: Secondary prepositions (e.g. Info / From / By / For) skipping own bank & VPAs
        String secondaryPeer = findFirstValidPeer(SECONDARY_INFO_PARTY_PATTERN.matcher(text));
        if (secondaryPeer != null) {
            return secondaryPeer;
        }

        // Priority 1f (for Merchant Confirmation SMS like "Your Airtel recharge of Rs.299 is successful")
        if (alertRole == AlertRole.MERCHANT_CONFIRMATION) {
            String biller = extractConfirmationMerchant(text);
            if (biller != null) {
                return biller;
            }
        }

        // Priority 2: Fallback to full UPI ID (e.g. "rahul@okaxis", "9876543210@ybl")
        Matcher vpa = VPA_HANDLE_PATTERN.matcher(text);
        if (vpa.find()) {
            String upiId = vpa.group(1);
            if (upiId != null && !upiId.isEmpty()) {
                return upiId.trim().toLowerCase(Locale.US);
            }
        }

        // Priority 3 (implicit ATM cash mention without explicit "withdrawn" keyword)
        String lowerText = text.toLowerCase(Locale.US);
        if (lowerText.contains(" atm ") || lowerText.endsWith(" atm")) {
            return type == TransactionType.CREDIT ? "Cash Deposit" : "Cash Withdrawal";
        }

        return type == TransactionType.CREDIT ? "Bank Credit" : "Merchant Payment";
    }

    @Nullable
    private static String extractConfirmationMerchant(@NonNull String text) {
        String lower = text.toLowerCase(Locale.US);
        String[][] knownBrands = {
                {"airtel", "Airtel"}, {"jio", "Jio"}, {"vodafone", "Vi"}, {"vi ", "Vi"},
                {"bsnl", "BSNL"}, {"tata play", "Tata Play"}, {"act fibernet", "ACT Fibernet"},
                {"swiggy", "Swiggy"}, {"zomato", "Zomato"}, {"amazon", "Amazon"},
                {"flipkart", "Flipkart"}, {"blinkit", "Blinkit"}, {"zepto", "Zepto"},
                {"netflix", "Netflix"}, {"spotify", "Spotify"}, {"youtube", "YouTube"},
                {"hotstar", "Hotstar"}, {"uber", "Uber"}, {"ola", "Ola"},
                {"bescom", "BESCOM"}, {"tata power", "Tata Power"}, {"adani", "Adani Electricity"},
                {"lic", "LIC"}, {"angel one", "Angel One"}, {"zerodha", "Zerodha"}, {"groww", "Groww"}
        };
        for (String[] pair : knownBrands) {
            if (lower.contains(pair[0])) {
                return pair[1];
            }
        }
        return null;
    }

    private static String detectCashTransfer(@NonNull String text, @NonNull TransactionType type) {
        if (CASH_WITHDRAWAL_PATTERN.matcher(text).find()) {
            return "Cash Withdrawal";
        }
        if (CASH_DEPOSIT_PATTERN.matcher(text).find()) {
            return type == TransactionType.DEBIT ? "Cash Withdrawal" : "Cash Deposit";
        }
        return null;
    }

    private static String findFirstValidPeer(@NonNull Matcher matcher) {
        while (matcher.find()) {
            String raw = matcher.group(1);
            String peer = extractValidPeerName(raw);
            if (peer != null) {
                return peer;
            }
        }
        return null;
    }

    private static String extractValidPeerName(String rawCandidate) {
        if (rawCandidate == null) {
            return null;
        }
        String trimmed = rawCandidate.trim().replaceFirst("(?i)^(?:your|the)\\s+", "").trim();
        if (trimmed.isEmpty()) {
            return null;
        }

        // Handle slash/hyphen delimited UPI/IMPS/NEFT counterparty segments if captured after To/From/Info
        if (isDelimitedTransferChain(trimmed)) {
            return extractPeerFromDelimitedTransfer(trimmed);
        }

        // Skip raw UPI IDs in Priority 1 so real display peer names win, letting Priority 2 return the UPI ID
        if (trimmed.contains("@") || VPA_HANDLE_PATTERN.matcher(trimmed).matches()) {
            return null;
        }

        if (isOwnBankOrNoise(trimmed)) {
            return null;
        }
        return cleanCounterparty(trimmed);
    }

    private static boolean isDelimitedTransferChain(@NonNull String candidate) {
        if (candidate.contains("/")) {
            return true;
        }
        String upper = candidate.toUpperCase(Locale.US);
        return upper.matches("^(?:UPI|IMPS|NEFT|RTGS|ACH|MMT|BIL)\\s*[-/:].*")
                || candidate.split("-").length >= 3;
    }

    private static String extractPeerFromDelimitedTransfer(String rawChain) {
        if (rawChain == null) {
            return null;
        }
        String[] parts = rawChain.split("[/]+");
        for (String part : parts) {
            String subPartsCheck = part.trim();
            if (subPartsCheck.contains("-") && (subPartsCheck.split("-").length >= 3
                    || subPartsCheck.toUpperCase(Locale.US).matches("^(?:UPI|IMPS|NEFT|RTGS|ACH|MMT|BIL)\\s*-.*"))) {
                String[] dashParts = subPartsCheck.split("-");
                for (String dashPart : dashParts) {
                    String candidate = cleanDelimitedSegment(dashPart);
                    if (candidate != null) {
                        return candidate;
                    }
                }
            } else {
                String candidate = cleanDelimitedSegment(subPartsCheck);
                if (candidate != null) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private static String cleanDelimitedSegment(String segment) {
        if (segment == null) {
            return null;
        }
        String trimmed = segment.trim();
        if (trimmed.length() < 2 || trimmed.contains("@")) {
            return null;
        }
        String upper = trimmed.toUpperCase(Locale.US);
        if (upper.equals("UPI") || upper.equals("P2A") || upper.equals("P2M") || upper.equals("P2P")
                || upper.equals("P2V") || upper.equals("IMPS") || upper.equals("NEFT")
                || upper.equals("RTGS") || upper.equals("ACH") || upper.equals("CR")
                || upper.equals("DR") || upper.equals("INB") || upper.equals("MB")
                || upper.equals("MMT") || upper.equals("BIL") || upper.equals("PAY")
                || upper.equals("PAYMENT") || upper.equals("NA")) {
            return null;
        }
        // Skip bank IFSC-like prefixes or UTR alphanumeric IDs containing mostly digits
        if (trimmed.matches("^[A-Za-z]{2,6}\\d{3,}$") || trimmed.matches("^[0-9]{4,}$")) {
            return null;
        }
        if (isOwnBankOrNoise(trimmed)) {
            return null;
        }
        return cleanCounterparty(trimmed);
    }

    private static boolean isOwnBankOrNoise(@NonNull String candidate) {
        String normalized = candidate.trim().toLowerCase(Locale.US).replaceAll("\\s+", " ");
        if (normalized.length() < 2) {
            return true;
        }
        for (String bank : OWN_BANK_TOKENS) {
            if (normalized.equals(bank)
                    || normalized.startsWith(bank + " a/c")
                    || normalized.startsWith(bank + " ac ")
                    || normalized.startsWith(bank + " acct")
                    || normalized.startsWith(bank + " account")
                    || normalized.startsWith(bank + " card")
                    || normalized.startsWith(bank + " credit")
                    || normalized.startsWith(bank + " debit")
                    || normalized.startsWith(bank + " atm")) {
                return true;
            }
        }
        if (normalized.startsWith("a/c") || normalized.startsWith("ac ") || normalized.equals("ac")
                || normalized.startsWith("acct") || normalized.startsWith("account")
                || normalized.startsWith("your ") || normalized.equals("your")
                || normalized.equals("you") || normalized.equals("self")
                || normalized.equals("vpa") || normalized.equals("upi")
                || normalized.equals("imps") || normalized.equals("neft") || normalized.equals("rtgs")
                || normalized.equals("rs") || normalized.equals("inr")
                || normalized.equals("usd") || normalized.equals("eur") || normalized.equals("gbp")
                || normalized.equals("atm") || normalized.equals("cdm") || normalized.equals("pos")
                || normalized.equals("ref") || normalized.equals("utr") || normalized.equals("rrn")
                || normalized.equals("not you") || normalized.equals("card")
                || normalized.equals("mandate") || normalized.equals("e-mandate")
                || normalized.equals("autopay") || normalized.equals("auto-pay")
                || normalized.equals("umn") || normalized.equals("standing instruction")
                || normalized.equals("cash") || normalized.equals("branch")
                || normalized.equals("wallet") || normalized.equals("online")
                || normalized.equals("payment") || normalized.equals("transfer")
                || normalized.startsWith("payment of") || normalized.startsWith("payment towards")
                || normalized.startsWith("making payment") || normalized.startsWith("bill payment")
                || normalized.startsWith("bill of") || normalized.startsWith("recharge of")
                || normalized.startsWith("order of") || normalized.startsWith("purchase of")
                || normalized.startsWith("txn of") || normalized.startsWith("transaction of")
                || normalized.startsWith("transfer of")
                || normalized.equals("credited") || normalized.equals("debited")
                || normalized.equals("using") || normalized.equals("via")) {
            return true;
        }
        if (normalized.endsWith(" bank") || normalized.contains(" bank ")
                || normalized.contains(" a/c") || normalized.contains(" acct")
                || normalized.contains(" account") || normalized.contains("credit card")
                || normalized.contains("debit card") || normalized.contains("card ending")
                || normalized.startsWith("atm ") || normalized.endsWith(" atm")
                || normalized.contains(" atm ") || normalized.contains("cashback")) {
            return true;
        }
        // Reject masked accounts/cards like *1234, xx5678, ending 1234, pure hex UMN hashes, pure digits, or punctuation
        if (normalized.matches(".*(?:\\*+|[xX]{2,})\\d+.*")
                || normalized.matches("^ending\\s*\\d+$")
                || normalized.matches("^[0-9a-f]{20,}$")
                || normalized.matches("^[0-9\\s*xX./\\-]+$")) {
            return true;
        }
        return false;
    }

    @NonNull
    private static String cleanCounterparty(@NonNull String raw) {
        String cleaned = raw.replaceAll("(?i)\\b(upi|vpa|neft|imps|pos|ecom)\\b", "").trim();
        cleaned = cleaned.replaceAll("\\s+", " ").trim();
        if (cleaned.isEmpty()) return "Merchant";
        if (cleaned.equals(cleaned.toUpperCase(Locale.US)) && cleaned.length() > 3) {
            return capitalizeWords(cleaned.toLowerCase(Locale.US));
        }
        return cleaned;
    }

    @NonNull
    private static String capitalizeWords(@NonNull String input) {
        String[] parts = input.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1));
        }
        return sb.toString();
    }
}
