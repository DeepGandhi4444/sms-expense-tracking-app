package com.pulseledger.expensetracker.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;

import com.pulseledger.expensetracker.domain.budget.MonthlyBudgetResolver;
import com.pulseledger.expensetracker.domain.budget.MonthlyBudgetResolver.BudgetResolution;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

public class AppPreferences {

    private static final String PREFS_NAME = "pulse_ledger_prefs";

    private static final String KEY_THEME_MODE = "theme_mode"; // 0=system, 1=light, 2=dark
    private static final String KEY_CURRENCY = "currency_code";
    private static final String KEY_MONTHLY_BUDGET_MINOR = "monthly_budget_minor";
    private static final String PREFIX_MONTHLY_BUDGET = "budget_ym_";
    private static final String KEY_SAVINGS_GOAL_MINOR = "savings_goal_minor";
    private static final String KEY_AUTO_NOTIF = "auto_notif_enabled";
    private static final String KEY_AUTO_SMS = "auto_sms_enabled";
    private static final String KEY_CONTACT_MATCH = "contact_match_enabled";
    private static final String KEY_GEMINI_API_KEY = "gemini_api_key";
    private static final String KEY_SAVINGS_PROMPT = "user_savings_prompt";
    private static final String KEY_SEEDED_DEMO = "has_seeded_demo_v1";
    private static final String KEY_IGNORE_PERSONAL_SMS = "ignore_personal_sms";
    private static final String KEY_PROMPTED_PERMS = "prompted_startup_perms";
    private static final String KEY_ASKED_INITIAL_MONTH_SYNC = "asked_initial_month_sync";
    private static final String KEY_DISMISSED_SETUP_CARD = "dismissed_setup_card";

    private final SharedPreferences prefs;

    public AppPreferences(@NonNull Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public int getThemeMode() {
        return prefs.getInt(KEY_THEME_MODE, 0);
    }

    public void setThemeMode(int mode) {
        prefs.edit().putInt(KEY_THEME_MODE, mode).apply();
    }

    public int toNightModeFlag() {
        int mode = getThemeMode();
        if (mode == 1) return AppCompatDelegate.MODE_NIGHT_NO;
        if (mode == 2) return AppCompatDelegate.MODE_NIGHT_YES;
        return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    }

    @NonNull
    public String getCurrencyCode() {
        return prefs.getString(KEY_CURRENCY, "INR");
    }

    public void setCurrencyCode(@NonNull String code) {
        prefs.edit().putString(KEY_CURRENCY, code).apply();
    }

    public long getMonthlyBudgetMinor() {
        Calendar now = Calendar.getInstance();
        return getMonthlyBudgetMinor(now.get(Calendar.YEAR), now.get(Calendar.MONTH));
    }

    public void setMonthlyBudgetMinor(long minor) {
        Calendar now = Calendar.getInstance();
        setMonthlyBudgetMinor(now.get(Calendar.YEAR), now.get(Calendar.MONTH), minor);
    }

    public long getMonthlyBudgetMinor(int year, int monthZeroBased) {
        return getMonthlyBudgetResolution(year, monthZeroBased).budgetMinor;
    }

    @NonNull
    public BudgetResolution getMonthlyBudgetResolution(int year, int monthZeroBased) {
        long baseline = Math.max(10000L, prefs.getLong(KEY_MONTHLY_BUDGET_MINOR, 4000000L));
        Map<String, Long> overrides = loadAllMonthBudgetOverrides();
        return MonthlyBudgetResolver.resolveForMonth(overrides, baseline, year, monthZeroBased);
    }

    public void setMonthlyBudgetMinor(int year, int monthZeroBased, long minor) {
        long clamped = Math.max(10000L, minor);
        String key = PREFIX_MONTHLY_BUDGET + MonthlyBudgetResolver.formatYearMonth(year, monthZeroBased);
        prefs.edit().putLong(key, clamped).apply();
    }

    public void clearMonthlyBudgetOverride(int year, int monthZeroBased) {
        String key = PREFIX_MONTHLY_BUDGET + MonthlyBudgetResolver.formatYearMonth(year, monthZeroBased);
        prefs.edit().remove(key).apply();
    }

    @NonNull
    private Map<String, Long> loadAllMonthBudgetOverrides() {
        Map<String, Long> result = new HashMap<>();
        Map<String, ?> all = prefs.getAll();
        if (all == null) {
            return result;
        }
        for (Map.Entry<String, ?> entry : all.entrySet()) {
            String key = entry.getKey();
            Object val = entry.getValue();
            if (key != null && key.startsWith(PREFIX_MONTHLY_BUDGET) && val instanceof Number) {
                String ym = key.substring(PREFIX_MONTHLY_BUDGET.length());
                long minor = ((Number) val).longValue();
                if (minor > 0L) {
                    result.put(ym, minor);
                }
            }
        }
        return result;
    }

    public long getMonthlySavingsGoalMinor() {
        return prefs.getLong(KEY_SAVINGS_GOAL_MINOR, 1500000L); // Default ₹15,000
    }

    public void setMonthlySavingsGoalMinor(long minor) {
        prefs.edit().putLong(KEY_SAVINGS_GOAL_MINOR, Math.max(0L, minor)).apply();
    }

    public boolean isAutoNotifEnabled() {
        return prefs.getBoolean(KEY_AUTO_NOTIF, true);
    }

    public void setAutoNotifEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_NOTIF, enabled).apply();
    }

    public boolean isAutoSmsEnabled() {
        return prefs.getBoolean(KEY_AUTO_SMS, true);
    }

    public void setAutoSmsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_SMS, enabled).apply();
    }

    public boolean isContactMatchEnabled() {
        return prefs.getBoolean(KEY_CONTACT_MATCH, true);
    }

    public void setContactMatchEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_CONTACT_MATCH, enabled).apply();
    }

    @NonNull
    public String getGeminiApiKey() {
        return prefs.getString(KEY_GEMINI_API_KEY, "");
    }

    public void setGeminiApiKey(@NonNull String apiKey) {
        prefs.edit().putString(KEY_GEMINI_API_KEY, apiKey.trim()).apply();
    }

    @NonNull
    public String getUserSavingsPrompt() {
        return prefs.getString(KEY_SAVINGS_PROMPT, "Build an emergency fund without cutting groceries");
    }

    public void setUserSavingsPrompt(@NonNull String prompt) {
        prefs.edit().putString(KEY_SAVINGS_PROMPT, prompt).apply();
    }

    public boolean hasSeededDemo() {
        return prefs.getBoolean(KEY_SEEDED_DEMO, false);
    }

    public void setSeededDemo(boolean seeded) {
        prefs.edit().putBoolean(KEY_SEEDED_DEMO, seeded).apply();
    }

    public boolean isIgnorePersonalSmsEnabled() {
        return prefs.getBoolean(KEY_IGNORE_PERSONAL_SMS, true);
    }

    public void setIgnorePersonalSmsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_IGNORE_PERSONAL_SMS, enabled).apply();
    }

    public boolean hasPromptedStartupPerms() {
        return prefs.getBoolean(KEY_PROMPTED_PERMS, false);
    }

    public void setPromptedStartupPerms(boolean prompted) {
        prefs.edit().putBoolean(KEY_PROMPTED_PERMS, prompted).apply();
    }

    public boolean hasAskedInitialMonthSync() {
        return prefs.getBoolean(KEY_ASKED_INITIAL_MONTH_SYNC, false);
    }

    public void setAskedInitialMonthSync(boolean asked) {
        prefs.edit().putBoolean(KEY_ASKED_INITIAL_MONTH_SYNC, asked).apply();
    }

    public boolean hasDismissedSetupCard() {
        return prefs.getBoolean(KEY_DISMISSED_SETUP_CARD, false);
    }

    public void setDismissedSetupCard(boolean dismissed) {
        prefs.edit().putBoolean(KEY_DISMISSED_SETUP_CARD, dismissed).apply();
    }
}
