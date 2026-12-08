package com.pulseledger.expensetracker.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "custom_labels")
public class CustomLabelEntity {
    @PrimaryKey
    @NonNull
    public String name = "";

    @NonNull
    public String colorHex = "#2563EB";

    public boolean isSystemDefault;
}
