package com.pulseledger.expensetracker.domain.classifier;

import androidx.annotation.NonNull;

import com.pulseledger.expensetracker.domain.parser.ParsedBankAlert;
import com.pulseledger.expensetracker.model.ExpenseCategory;
import com.pulseledger.expensetracker.model.TransactionType;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Automatically detects spending/earning categories from business, salary, or context signals.
 */
public final class MerchantClassifier {

    private static final Pattern SALARY_INCOME_CONTEXT_PATTERN = Pattern.compile(
            "\\b(salary|sal[/\\-\\s]|payroll|stipend|wages|remuneration|compensation|bonus|arrears|dividend|interest\\s+credit|tax\\s+refund|pension|epf|payout|honorarium|freelance)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CORPORATE_ORG_PATTERN = Pattern.compile(
            "\\b(pvt\\.?\\s*ltd|private\\s+limited|limited|llp|inc\\.?|corp\\.?|technologies|tech|solutions|services|enterprises|industries|infotech|systems|studios|labs|consulting|ventures|holdings|global|digital)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern BANK_SALARY_RAIL_PATTERN = Pattern.compile(
            "\\b(neft|rtgs|ach|nach|ecs|imps)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Map<String, ExpenseCategory> KEYWORD_MAP = new LinkedHashMap<>();

    static {
        // Groceries
        String[] groceries = {"blinkit", "zepto", "instamart", "bigbasket", "dmart", "d-mart",
                "reliance fresh", "jiomart", "nature's basket", "more supermarket", "spencer",
                "mother dairy", "country delight", "milk", "grocery", "groceries", "supermarket",
                "kirana", "whole foods", "trader joe", "walmart", "aldi", "kroger", "tesco"};
        for (String k : groceries) KEYWORD_MAP.put(k, ExpenseCategory.GROCERIES);

        // Food & Dining
        String[] food = {"swiggy", "zomato", "starbucks", "mcdonald", "domino", "pizza", "kfc",
                "burger king", "chai", "cafe", "coffee", "bakery", "restaurant", "bistro", "dhaba",
                "eatfit", "haldiram", "barbeque", "ubereats", "doordash", "chipotle", "subway"};
        for (String k : food) KEYWORD_MAP.put(k, ExpenseCategory.FOOD_DINING);

        // Investments
        String[] invest = {"zerodha", "groww", "upstox", "angel one", "kuvera", "coin by zerodha",
                "mutual fund", "sip", "nps", "ppf", "nse", "bse", "cdsl", "vanguard", "fidelity",
                "schwab", "robinhood", "etf", "stock", "icicidirect", "hdfc sec"};
        for (String k : invest) KEYWORD_MAP.put(k, ExpenseCategory.INVESTMENT);

        // Transport & Fuel
        String[] transport = {"uber", "ola", "rapido", "metro", "irctc", "indigo", "air india",
                "vistara", "makemytrip", "redbus", "indianoil", "indian oil", "hpcl", "bpcl",
                "shell", "petrol", "diesel", "fuel", "fastag", "parking", "lyft", "rail"};
        for (String k : transport) KEYWORD_MAP.put(k, ExpenseCategory.TRANSPORT);

        // Bills & Utilities
        String[] bills = {"airtel", "jio", "vodafone", "vi ", "bsnl", "bescom", "tata power",
                "adani elec", "electricity", "water bill", "gas bill", "indane", "bharat gas",
                "broadband", "act fibernet", "wifi", "dth", "tata play", "rent", "maintenance",
                "recharge", "postpaid", "insurance", "lic"};
        for (String k : bills) KEYWORD_MAP.put(k, ExpenseCategory.BILLS_UTILITIES);

        // Shopping
        String[] shopping = {"amazon", "flipkart", "myntra", "ajio", "nykaa", "meesho", "tatacliq",
                "croma", "reliance digital", "decathlon", "ikea", "apple store", "zara", "h&m",
                "uniqlo", "target", "best buy", "nike", "adidas"};
        for (String k : shopping) KEYWORD_MAP.put(k, ExpenseCategory.SHOPPING);

        // Health & Pharmacy
        String[] health = {"apollo", "pharmeasy", "1mg", "tata 1mg", "netmeds", "practo",
                "medplus", "hospital", "clinic", "pharmacy", "medical", "diagnostic", "lal path",
                "thyrocare", "cult.fit", "cultfit", "gym", "cvs", "walgreens"};
        for (String k : health) KEYWORD_MAP.put(k, ExpenseCategory.HEALTH);

        // Entertainment & Subscriptions
        String[] entertainment = {"netflix", "spotify", "youtube", "prime video", "hotstar",
                "jiocinema", "sony liv", "bookmyshow", "pvr", "inox", "steam", "playstation",
                "xbox", "icloud", "google one", "chatgpt", "openai"};
        for (String k : entertainment) KEYWORD_MAP.put(k, ExpenseCategory.ENTERTAINMENT);

        // Salary / Income
        String[] salary = {"salary", "payroll", "stipend", "dividend", "interest credit",
                "cashback", "refund", "freelance", "payout"};
        for (String k : salary) KEYWORD_MAP.put(k, ExpenseCategory.SALARY_INCOME);
    }

    private MerchantClassifier() {}

    @NonNull
    public static ExpenseCategory classify(@NonNull String rawTextOrMerchant, @NonNull TransactionType type) {
        String lower = rawTextOrMerchant.toLowerCase(Locale.US);
        if (lower.contains("cash withdrawal") || lower.contains("atm wdl") || lower.contains("atm withdrawal")) {
            return ExpenseCategory.OTHER;
        }
        if (lower.contains("cash deposit") || lower.contains("cdm deposit")) {
            return ExpenseCategory.SALARY_INCOME;
        }
        if (type == TransactionType.CREDIT && isSalaryOrBusinessCredit(rawTextOrMerchant, "", "BANK_TRANSFER")) {
            return ExpenseCategory.SALARY_INCOME;
        }
        for (Map.Entry<String, ExpenseCategory> entry : KEYWORD_MAP.entrySet()) {
            if (lower.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        if (type == TransactionType.CREDIT) {
            return ExpenseCategory.SALARY_INCOME;
        }
        return ExpenseCategory.OTHER;
    }

    /**
     * Context-aware classification considering transfer rail, salary/corporate cues, and alert body.
     */
    @NonNull
    public static ExpenseCategory classify(@NonNull ParsedBankAlert parsed) {
        String combined = parsed.counterparty + " " + parsed.fullMessage;
        if (parsed.type == TransactionType.CREDIT
                && isSalaryOrBusinessCredit(parsed.fullMessage, parsed.counterparty, parsed.transferRail)) {
            return ExpenseCategory.SALARY_INCOME;
        }
        return classify(combined, parsed.type);
    }

    /**
     * Returns true when a credit alert carries salary, corporate payroll, or bank settlement rail
     * context (e.g. "IMPS - Hankersnest", NEFT/ACH payroll), so it is not misclassified as Friends & Family.
     */
    public static boolean isSalaryOrBusinessCredit(
            @NonNull String fullText,
            @NonNull String counterparty,
            @NonNull String transferRail
    ) {
        if (SALARY_INCOME_CONTEXT_PATTERN.matcher(fullText).find()
                || SALARY_INCOME_CONTEXT_PATTERN.matcher(counterparty).find()) {
            return true;
        }
        if (CORPORATE_ORG_PATTERN.matcher(counterparty).find()) {
            return true;
        }
        String rail = transferRail.trim().toUpperCase(Locale.US);
        if ("ACH".equals(rail) || "NACH".equals(rail) || "NEFT".equals(rail) || "RTGS".equals(rail)) {
            return true;
        }
        String lowerText = fullText.toLowerCase(Locale.US);
        if ("IMPS".equals(rail) || BANK_SALARY_RAIL_PATTERN.matcher(fullText).find()) {
            // Structured IMPS/NEFT bank credits (e.g. "IMPS - Hankersnest", "IMPS/P2A/...") without P2P UPI wording
            if (!lowerText.contains("google pay") && !lowerText.contains("phonepe") && !lowerText.contains("paid you")) {
                return true;
            }
        }
        return false;
    }

    @NonNull
    public static String normalizePayeeKey(@NonNull String name) {
        String cleaned = name.toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return cleaned.isEmpty() ? "unknown" : cleaned;
    }

    /**
     * Returns true when the extracted counterparty matches a commercial merchant/utility keyword
     * so contact substring matching won't relabel utilities (e.g. "Airtel") as a friend contact.
     */
    public static boolean isKnownMerchantName(@NonNull String counterparty) {
        String lower = counterparty.trim().toLowerCase(Locale.US);
        if (lower.isEmpty() || lower.contains("@")) {
            return false;
        }
        for (Map.Entry<String, ExpenseCategory> entry : KEYWORD_MAP.entrySet()) {
            ExpenseCategory cat = entry.getValue();
            if (cat == ExpenseCategory.SALARY_INCOME || cat == ExpenseCategory.FRIENDS_RELATIVES) {
                continue;
            }
            String kw = entry.getKey().trim();
            if (lower.equals(kw) || lower.contains(kw)) {
                return true;
            }
        }
        return false;
    }
}
