package com.pulseledger.expensetracker.domain.parser;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.pulseledger.expensetracker.data.local.TransactionEntity;
import com.pulseledger.expensetracker.domain.classifier.MerchantClassifier;
import com.pulseledger.expensetracker.domain.parser.ParsedBankAlert.AlertRole;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure decision engine for deduplicating and merging:
 * - Bank debit alerts + Merchant payment confirmations (e.g. HDFC + Airtel)
 * - AutoPay / E-Mandate pre-debit notices + Actual deductions
 * - Legacy stale bank-name rows + Push/SMS alerts
 * while honoring Trashed items and keeping distinct same-amount merchants separate.
 */
public final class TransactionMergeHelper {

    public enum Decision {
        NO_MERGE,
        SKIP_KEEP_EXISTING,
        UPGRADE_EXISTING_WITH_INCOMING
    }

    public static final long MANDATE_WINDOW_MS = 72L * 3600_000L;
    public static final long MERCHANT_WINDOW_MS = 24L * 3600_000L;
    public static final long SHORT_WINDOW_MS = 5L * 60_000L;

    private static final Pattern HEX_HASH_PATTERN = Pattern.compile("^[0-9a-f]{20,}$", Pattern.CASE_INSENSITIVE);
    private static final Pattern MANDATE_TEXT_PATTERN = Pattern.compile(
            "\\b(?:mandate|e-?mandate|autopay|auto[- ]?pay|umn|standing\\s+instruction)\\b|[0-9a-f]{24,36}",
            Pattern.CASE_INSENSITIVE
    );

    private TransactionMergeHelper() {}

    @NonNull
    public static Decision evaluateMerge(
            @NonNull TransactionEntity existing,
            @NonNull ParsedBankAlert incoming,
            long incomingTimestampMs
    ) {
        if (existing.dedupKey.equals(incoming.dedupKey)) {
            return Decision.SKIP_KEEP_EXISTING;
        }

        long absDiffMs = Math.abs(incomingTimestampMs - existing.timestampEpochMs);
        String existingFull = existing.getBestFullAlertText();
        if (!existingFull.isEmpty() && !incoming.fullMessage.isEmpty()
                && (existingFull.equals(incoming.fullMessage)
                || (existing.rawAlertSnippet != null && existing.rawAlertSnippet.equals(incoming.rawSnippet)))
                && absDiffMs <= MERCHANT_WINDOW_MS) {
            return Decision.SKIP_KEEP_EXISTING;
        }

        if (!existing.type.equals(incoming.type.name())
                || existing.amountMinor != incoming.amountMinor
                || !existing.currencyCode.equalsIgnoreCase(incoming.currencyCode)) {
            return Decision.NO_MERGE;
        }

        AlertRole existingRole = parseRole(existing.alertRole);
        AlertRole incomingRole = incoming.alertRole;

        boolean existingMandate = existingRole == AlertRole.MANDATE_NOTICE
                || MANDATE_TEXT_PATTERN.matcher(existingFull).find()
                || isHexOrVpaHash(existing.rawCounterparty);
        boolean incomingMandate = incoming.isMandateRelated
                || incomingRole == AlertRole.MANDATE_NOTICE
                || isHexOrVpaHash(incoming.counterparty);

        // Rule 1: AutoPay / E-Mandate Notification <-> Actual Deduction (within 72h)
        if (absDiffMs <= MANDATE_WINDOW_MS
                && (existingRole == AlertRole.MANDATE_NOTICE || incomingRole == AlertRole.MANDATE_NOTICE
                || (existingMandate && incomingMandate))) {
            boolean overlap = payeesOverlap(existing.rawCounterparty, existing.displayPayee, incoming.counterparty);
            boolean oneUnnamedOrHash = isHexOrVpaHash(existing.rawCounterparty)
                    || isHexOrVpaHash(incoming.counterparty)
                    || isGenericOrBankCounterparty(existing.rawCounterparty)
                    || isGenericOrBankCounterparty(incoming.counterparty);
            if (overlap || oneUnnamedOrHash) {
                if (existing.isTrashed) {
                    return Decision.SKIP_KEEP_EXISTING;
                }
                return prefersIncomingOverExisting(existing, existingRole, incoming, incomingRole)
                        ? Decision.UPGRADE_EXISTING_WITH_INCOMING
                        : Decision.SKIP_KEEP_EXISTING;
            }
        }

        // Rule 2: Bank Debit Alert <-> Merchant Payment Confirmation (within 24h)
        if (absDiffMs <= MERCHANT_WINDOW_MS
                && (existingRole == AlertRole.MERCHANT_CONFIRMATION || incomingRole == AlertRole.MERCHANT_CONFIRMATION)) {
            boolean overlap = payeesOverlap(existing.rawCounterparty, existing.displayPayee, incoming.counterparty);
            boolean quickGenericPair = absDiffMs <= 30L * 60_000L
                    && (isGenericOrGatewayCounterparty(existing.rawCounterparty)
                    || isGenericOrGatewayCounterparty(incoming.counterparty));
            if (overlap || quickGenericPair) {
                if (existing.isTrashed) {
                    return Decision.SKIP_KEEP_EXISTING;
                }
                return prefersIncomingOverExisting(existing, existingRole, incoming, incomingRole)
                        ? Decision.UPGRADE_EXISTING_WITH_INCOMING
                        : Decision.SKIP_KEEP_EXISTING;
            }
        }

        // Rule 3: Short-window Push + SMS / Legacy Bank-name duplicate (within 5 min)
        if (absDiffMs <= SHORT_WINDOW_MS) {
            boolean overlap = payeesOverlap(existing.rawCounterparty, existing.displayPayee, incoming.counterparty);
            boolean genericUpgrade = isGenericOrBankCounterparty(existing.rawCounterparty)
                    || isGenericOrBankCounterparty(incoming.counterparty);
            if (overlap || genericUpgrade) {
                if (existing.isTrashed) {
                    return Decision.SKIP_KEEP_EXISTING;
                }
                return prefersIncomingOverExisting(existing, existingRole, incoming, incomingRole)
                        ? Decision.UPGRADE_EXISTING_WITH_INCOMING
                        : Decision.SKIP_KEEP_EXISTING;
            }
        }

        return Decision.NO_MERGE;
    }

    public static boolean prefersIncomingOverExisting(
            @NonNull TransactionEntity existing,
            @NonNull AlertRole existingRole,
            @NonNull ParsedBankAlert incoming,
            @NonNull AlertRole incomingRole
    ) {
        int existingScore = rolePriority(existingRole);
        int incomingScore = rolePriority(incomingRole);
        if (incomingScore != existingScore) {
            return incomingScore > existingScore;
        }
        boolean existingWeak = isGenericOrBankCounterparty(existing.rawCounterparty) || isHexOrVpaHash(existing.rawCounterparty);
        boolean incomingWeak = isGenericOrBankCounterparty(incoming.counterparty) || isHexOrVpaHash(incoming.counterparty);
        return existingWeak && !incomingWeak;
    }

    private static int rolePriority(@NonNull AlertRole role) {
        switch (role) {
            case BANK_ACTUAL:
                return 4;
            case UPI_APP_LEDGER:
                return 3;
            case MERCHANT_CONFIRMATION:
                return 2;
            case MANDATE_NOTICE:
            default:
                return 1;
        }
    }

    @NonNull
    public static AlertRole parseRole(@Nullable String roleName) {
        if (roleName == null) return AlertRole.BANK_ACTUAL;
        try {
            return AlertRole.valueOf(roleName);
        } catch (IllegalArgumentException e) {
            return AlertRole.BANK_ACTUAL;
        }
    }

    public static boolean payeesOverlap(
            @Nullable String existingRaw,
            @Nullable String existingDisplay,
            @Nullable String incomingParty
    ) {
        if (incomingParty == null) return false;
        Set<String> tokensB = significantTokens(incomingParty);
        if (tokensB.isEmpty()) return false;

        Set<String> tokensA = new HashSet<>();
        if (existingRaw != null) tokensA.addAll(significantTokens(existingRaw));
        if (existingDisplay != null) tokensA.addAll(significantTokens(existingDisplay));
        for (String t : tokensB) {
            if (tokensA.contains(t)) {
                return true;
            }
        }
        return false;
    }

    @NonNull
    private static Set<String> significantTokens(@NonNull String party) {
        String base = party.toLowerCase(Locale.US);
        int atIdx = base.indexOf('@');
        if (atIdx > 0) {
            base = base.substring(0, atIdx);
        }
        String[] parts = base.replaceAll("[^a-z0-9]", " ").trim().split("\\s+");
        Set<String> tokens = new HashSet<>();
        for (String p : parts) {
            if (p.length() < 3) continue;
            if (p.equals("pvt") || p.equals("ltd") || p.equals("llp") || p.equals("india")
                    || p.equals("limited") || p.equals("payment") || p.equals("payments")
                    || p.equals("bank") || p.equals("mandate") || p.equals("umn")
                    || p.equals("mutul") || p.equals("mutual") || p.equals("fund")) {
                continue;
            }
            tokens.add(p);
        }
        return tokens;
    }

    public static boolean isHexOrVpaHash(@Nullable String name) {
        if (name == null) return false;
        String lower = name.trim().toLowerCase(Locale.US);
        int atIdx = lower.indexOf('@');
        String local = atIdx > 0 ? lower.substring(0, atIdx) : lower;
        return HEX_HASH_PATTERN.matcher(local).matches();
    }

    public static boolean isGenericOrGatewayCounterparty(@Nullable String name) {
        if (isGenericOrBankCounterparty(name)) return true;
        String lower = name.trim().toLowerCase(Locale.US);
        return lower.contains("razorpay") || lower.contains("billdesk")
                || lower.contains("cashfree") || lower.contains("payu");
    }

    public static boolean isGenericOrBankCounterparty(@Nullable String name) {
        if (name == null) {
            return true;
        }
        String lower = name.trim().toLowerCase(Locale.US);
        return lower.isEmpty()
                || lower.equals("merchant payment")
                || lower.equals("bank credit")
                || lower.equals("hdfc")
                || lower.equals("hdfc bank")
                || lower.equals("sbi")
                || lower.equals("icici")
                || lower.equals("icici bank")
                || lower.equals("axis bank")
                || lower.equals("kotak bank")
                || lower.endsWith(" bank");
    }

    /**
     * Checks whether phonebook auto-matching should be skipped because the alert represents
     * a known commercial merchant or an IMPS/NEFT/ACH salary/business credit.
     */
    public static boolean shouldSkipContactAutoMatch(@NonNull ParsedBankAlert parsed) {
        if (MerchantClassifier.isKnownMerchantName(parsed.counterparty)) {
            return true;
        }
        if (parsed.type == com.pulseledger.expensetracker.model.TransactionType.CREDIT
                && MerchantClassifier.isSalaryOrBusinessCredit(parsed.fullMessage, parsed.counterparty, parsed.transferRail)) {
            return true;
        }
        return false;
    }

    @Nullable
    public static String appendMergedMessage(@Nullable String existingMerged, @NonNull String newMsg) {
        String cleanNew = newMsg.trim();
        if (cleanNew.isEmpty()) return existingMerged;
        if (existingMerged == null || existingMerged.trim().isEmpty()) {
            return cleanNew;
        }
        if (existingMerged.contains(cleanNew)) {
            return existingMerged;
        }
        return existingMerged + "\n\n---\n\n" + cleanNew;
    }
}
