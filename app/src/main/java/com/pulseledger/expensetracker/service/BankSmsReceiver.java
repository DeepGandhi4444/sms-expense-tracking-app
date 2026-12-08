package com.pulseledger.expensetracker.service;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Telephony;
import android.telephony.SmsMessage;

import androidx.annotation.Nullable;

import com.pulseledger.expensetracker.data.repository.ExpenseRepository;
import com.pulseledger.expensetracker.domain.parser.AlertParserEngine;
import com.pulseledger.expensetracker.model.TransactionSource;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Intercepts incoming bank debit/credit SMS alerts strictly on-device when enabled.
 */
public class BankSmsReceiver extends BroadcastReceiver {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    @Override
    public void onReceive(Context context, Intent intent) {
        final PendingResult pendingResult = goAsync();
        handleSmsIntent(context, intent, pendingResult);
    }

    public static void handleSmsIntent(Context context, Intent intent, @Nullable PendingResult pendingResult) {
        if (intent == null || !Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) {
            if (pendingResult != null) pendingResult.finish();
            return;
        }
        ExpenseRepository repo = ExpenseRepository.getInstance(context);
        if (!repo.getPrefs().isAutoSmsEnabled()) {
            if (pendingResult != null) pendingResult.finish();
            return;
        }

        Bundle extras = intent.getExtras();
        if (extras == null) {
            if (pendingResult != null) pendingResult.finish();
            return;
        }

        SmsMessage[] messages = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (messages == null || messages.length == 0) {
            if (pendingResult != null) pendingResult.finish();
            return;
        }

        StringBuilder fullBody = new StringBuilder();
        String senderAddress = null;
        long timestamp = System.currentTimeMillis();
        for (SmsMessage msg : messages) {
            if (msg != null && msg.getMessageBody() != null) {
                if (senderAddress == null) {
                    senderAddress = msg.getOriginatingAddress();
                }
                fullBody.append(msg.getMessageBody()).append(' ');
                if (msg.getTimestampMillis() > 0) {
                    timestamp = msg.getTimestampMillis();
                }
            }
        }

        if (repo.getPrefs().isIgnorePersonalSmsEnabled()
                && !AlertParserEngine.isLikelyBankSender(senderAddress)) {
            if (pendingResult != null) pendingResult.finish();
            return;
        }

        String text = fullBody.toString().trim();
        if (text.isEmpty()) {
            if (pendingResult != null) pendingResult.finish();
            return;
        }

        final long finalTimestamp = timestamp;
        EXECUTOR.execute(() -> {
            try {
                repo.ingestAlertSync(text, finalTimestamp, TransactionSource.SMS_AUTO);
            } finally {
                if (pendingResult != null) pendingResult.finish();
            }
        });
    }
}
