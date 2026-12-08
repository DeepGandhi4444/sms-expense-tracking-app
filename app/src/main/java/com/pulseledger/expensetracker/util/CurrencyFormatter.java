package com.pulseledger.expensetracker.util;

import androidx.annotation.NonNull;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public final class CurrencyFormatter {

    private CurrencyFormatter() {}

    @NonNull
    public static String symbolFor(@NonNull String currencyCode) {
        switch (currencyCode.toUpperCase(Locale.US)) {
            case "USD":
                return "$";
            case "EUR":
                return "€";
            case "GBP":
                return "£";
            case "INR":
            default:
                return "₹";
        }
    }

    @NonNull
    public static String format(long amountMinor, @NonNull String currencyCode) {
        String symbol = symbolFor(currencyCode);
        boolean negative = amountMinor < 0;
        long absMinor = Math.abs(amountMinor);
        double major = absMinor / 100.0;

        String formatted;
        if ("INR".equalsIgnoreCase(currencyCode)) {
            formatted = formatIndianNumber(major);
        } else {
            DecimalFormat df = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
            if (absMinor % 100 == 0) {
                df = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.US));
            }
            formatted = df.format(major);
        }
        return (negative ? "-" : "") + symbol + formatted;
    }

    @NonNull
    public static String formatSigned(long amountMinor, boolean isCredit, @NonNull String currencyCode) {
        return (isCredit ? "+" : "-") + format(Math.abs(amountMinor), currencyCode);
    }

    private static String formatIndianNumber(double value) {
        long whole = (long) value;
        long paise = Math.round((value - whole) * 100);
        String wholeStr = formatIndianInteger(whole);
        if (paise > 0) {
            return wholeStr + String.format(Locale.US, ".%02d", paise);
        }
        return wholeStr;
    }

    private static String formatIndianInteger(long num) {
        String s = Long.toString(num);
        if (s.length() <= 3) return s;
        String lastThree = s.substring(s.length() - 3);
        String rest = s.substring(0, s.length() - 3);
        StringBuilder sb = new StringBuilder();
        while (rest.length() > 2) {
            sb.insert(0, "," + rest.substring(rest.length() - 2));
            rest = rest.substring(0, rest.length() - 2);
        }
        sb.insert(0, rest);
        sb.append(",").append(lastThree);
        return sb.toString();
    }
}
