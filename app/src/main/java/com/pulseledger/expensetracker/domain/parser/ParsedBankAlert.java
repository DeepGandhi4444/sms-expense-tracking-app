package com.pulseledger.expensetracker.domain.parser;

import androidx.annotation.NonNull;

import com.pulseledger.expensetracker.model.PaymentMethod;
import com.pulseledger.expensetracker.model.TransactionType;

public class ParsedBankAlert {

    public enum AlertRole {
        BANK_ACTUAL,
        UPI_APP_LEDGER,
        MANDATE_NOTICE,
        MERCHANT_CONFIRMATION
    }

    public final long amountMinor;
    @NonNull public final String currencyCode;
    @NonNull public final TransactionType type;
    @NonNull public final String counterparty;
    @NonNull public final PaymentMethod paymentMethod;
    @NonNull public final String dedupKey;
    @NonNull public final String rawSnippet;
    @NonNull public final String fullMessage;
    @NonNull public final AlertRole alertRole;
    @NonNull public final String transferRail;
    public final boolean isMandateRelated;

    public ParsedBankAlert(
            long amountMinor,
            @NonNull String currencyCode,
            @NonNull TransactionType type,
            @NonNull String counterparty,
            @NonNull PaymentMethod paymentMethod,
            @NonNull String dedupKey,
            @NonNull String rawSnippet
    ) {
        this(amountMinor, currencyCode, type, counterparty, paymentMethod, dedupKey,
                rawSnippet, rawSnippet, AlertRole.BANK_ACTUAL, paymentMethod.name(), false);
    }

    public ParsedBankAlert(
            long amountMinor,
            @NonNull String currencyCode,
            @NonNull TransactionType type,
            @NonNull String counterparty,
            @NonNull PaymentMethod paymentMethod,
            @NonNull String dedupKey,
            @NonNull String rawSnippet,
            @NonNull String fullMessage,
            @NonNull AlertRole alertRole,
            @NonNull String transferRail,
            boolean isMandateRelated
    ) {
        this.amountMinor = amountMinor;
        this.currencyCode = currencyCode;
        this.type = type;
        this.counterparty = counterparty;
        this.paymentMethod = paymentMethod;
        this.dedupKey = dedupKey;
        this.rawSnippet = rawSnippet;
        this.fullMessage = fullMessage;
        this.alertRole = alertRole;
        this.transferRail = transferRail;
        this.isMandateRelated = isMandateRelated;
    }
}
