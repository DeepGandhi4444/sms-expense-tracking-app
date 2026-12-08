package com.pulseledger.expensetracker.data.local;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "transactions",
        indices = {
                @Index(value = {"timestampEpochMs"}),
                @Index(value = {"dedupKey"}, unique = true),
                @Index(value = {"isTrashed"})
        }
)
public class TransactionEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;

    public long amountMinor;

    @NonNull
    public String currencyCode = "INR";

    @NonNull
    public String type = "DEBIT"; // DEBIT or CREDIT

    public long timestampEpochMs;

    @NonNull
    public String rawCounterparty = "";

    @NonNull
    public String displayPayee = "";

    @NonNull
    public String categoryId = "OTHER";

    @NonNull
    public String intentLabel = "Casual Spending";

    @NonNull
    public String paymentMethod = "MANUAL";

    @NonNull
    public String source = "MANUAL";

    public boolean isContactMatched;

    @Nullable
    public String contactName;

    public boolean needsReview;

    @Nullable
    public String rawAlertSnippet;

    @Nullable
    public String fullAlertMessage;

    @NonNull
    public String alertRole = "BANK_ACTUAL";

    @Nullable
    public String mergedAlertMessages;

    public boolean isTrashed = false;

    public long trashedAtEpochMs = 0L;

    @NonNull
    public String dedupKey = "";

    @NonNull
    public String note = "";

    @NonNull
    public String getBestFullAlertText() {
        if (fullAlertMessage != null && !fullAlertMessage.trim().isEmpty()) {
            return fullAlertMessage.trim();
        }
        return rawAlertSnippet != null ? rawAlertSnippet.trim() : "";
    }
}
