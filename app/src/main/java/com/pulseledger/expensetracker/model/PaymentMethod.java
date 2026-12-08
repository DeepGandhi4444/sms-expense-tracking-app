package com.pulseledger.expensetracker.model;

public enum PaymentMethod {
    UPI("UPI"),
    CARD("Card"),
    BANK_TRANSFER("Bank Transfer"),
    CASH("Cash"),
    MANUAL("Manual");

    public final String label;

    PaymentMethod(String label) {
        this.label = label;
    }

    public static PaymentMethod fromName(String name) {
        if (name == null) return MANUAL;
        for (PaymentMethod method : values()) {
            if (method.name().equalsIgnoreCase(name)) {
                return method;
            }
        }
        return MANUAL;
    }
}
