package com.pulseledger.expensetracker.model;

public enum TransactionSource {
    MANUAL("Manual"),
    SMS_AUTO("Auto SMS"),
    NOTIFICATION_AUTO("Auto Push"),
    SIMULATED("Simulated Alert");

    public final String label;

    TransactionSource(String label) {
        this.label = label;
    }
}
