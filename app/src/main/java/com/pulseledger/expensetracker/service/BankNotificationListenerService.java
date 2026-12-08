package com.pulseledger.expensetracker.service;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import com.pulseledger.expensetracker.data.repository.ExpenseRepository;
import com.pulseledger.expensetracker.model.TransactionSource;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Listens locally to push notifications from banking, wallet, and UPI apps to log debits/credits.
 */
public class BankNotificationListenerService extends NotificationListenerService {

    private static final Set<String> FINANCIAL_PACKAGE_HINTS = new HashSet<>(Arrays.asList(
            "com.google.android.apps.nbu.paisa.user", // Google Pay
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp", // BHIM
            "com.csam.icici.bank.imobile",
            "com.snapwork.hdfc",
            "com.sbi.lotusintouch",
            "com.axis.mobile",
            "com.kotak.bank.mobile",
            "com.dreamplug.androidapp", // CRED
            "com.whatsapp",
            "com.chase.sig.android",
            "com.infonow.bofa",
            "com.revolut.revolut",
            "com.transferwise.android"
    ));

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) return;
        ExpenseRepository repo = ExpenseRepository.getInstance(getApplicationContext());
        if (!repo.getPrefs().isAutoNotifEnabled()) return;

        String pkg = sbn.getPackageName() != null ? sbn.getPackageName().toLowerCase(Locale.US) : "";
        if (pkg.equals(getPackageName().toLowerCase(Locale.US))) return;

        Bundle extras = sbn.getNotification().extras;
        if (extras == null) return;

        CharSequence titleCs = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence textCs = extras.getCharSequence(Notification.EXTRA_TEXT);
        CharSequence bigCs = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);

        String combined = ((titleCs != null ? titleCs.toString() : "") + " "
                + (bigCs != null ? bigCs.toString() : (textCs != null ? textCs.toString() : ""))).trim();
        if (combined.isEmpty()) return;

        boolean isKnownFinancialPkg = FINANCIAL_PACKAGE_HINTS.contains(pkg)
                || pkg.contains("bank")
                || pkg.contains("pay")
                || pkg.contains("upi")
                || pkg.contains("wallet");

        // Only process known financial apps or explicit currency+bank-alert messages
        if (!isKnownFinancialPkg && !looksLikeBankAlert(combined)) {
            return;
        }

        long postTime = sbn.getPostTime() > 0 ? sbn.getPostTime() : System.currentTimeMillis();
        executor.execute(() -> repo.ingestAlertSync(combined, postTime, TransactionSource.NOTIFICATION_AUTO));
    }

    private boolean looksLikeBankAlert(String text) {
        String lower = text.toLowerCase(Locale.US);
        boolean hasCurrency = lower.contains("₹") || lower.contains("rs") || lower.contains("inr")
                || lower.contains("$") || lower.contains("€") || lower.contains("£");
        boolean hasTxnWord = lower.contains("debited") || lower.contains("credited")
                || lower.contains("paid") || lower.contains("received") || lower.contains("spent");
        return hasCurrency && hasTxnWord;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }
}
