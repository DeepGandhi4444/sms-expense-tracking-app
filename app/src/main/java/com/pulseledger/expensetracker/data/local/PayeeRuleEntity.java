package com.pulseledger.expensetracker.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "payee_rules")
public class PayeeRuleEntity {
    @PrimaryKey
    @NonNull
    public String normalizedPayeeKey = "";

    @NonNull
    public String customPayeeName = "";

    @NonNull
    public String categoryId = "OTHER";

    @NonNull
    public String intentLabel = "Casual Spending";

    public boolean markAsFriendOrRelative;

    public long updatedAtMs;
}
