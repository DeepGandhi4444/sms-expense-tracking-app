package com.pulseledger.expensetracker;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import com.pulseledger.expensetracker.data.prefs.AppPreferences;
import com.pulseledger.expensetracker.data.repository.ExpenseRepository;

public class PulseLedgerApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        AppPreferences prefs = new AppPreferences(this);
        AppCompatDelegate.setDefaultNightMode(prefs.toNightModeFlag());
        ExpenseRepository.getInstance(this);
    }
}
