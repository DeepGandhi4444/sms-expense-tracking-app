package com.pulseledger.expensetracker.model;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;

import com.pulseledger.expensetracker.R;

public enum ExpenseCategory {
    GROCERIES("GROCERIES", "Groceries", R.drawable.ic_cat_groceries, R.color.cat_groceries, "Essential"),
    FOOD_DINING("FOOD_DINING", "Food & Dining", R.drawable.ic_cat_food, R.color.cat_food, "Casual Spending"),
    TRANSPORT("TRANSPORT", "Transport & Fuel", R.drawable.ic_cat_transport, R.color.cat_transport, "Essential"),
    BILLS_UTILITIES("BILLS_UTILITIES", "Bills & Utilities", R.drawable.ic_cat_bills, R.color.cat_bills, "Bills & Fixed"),
    SHOPPING("SHOPPING", "Shopping", R.drawable.ic_cat_shopping, R.color.cat_shopping, "Casual Spending"),
    HEALTH("HEALTH", "Health & Pharmacy", R.drawable.ic_cat_health, R.color.cat_health, "Essential"),
    ENTERTAINMENT("ENTERTAINMENT", "Subscriptions & Fun", R.drawable.ic_cat_entertainment, R.color.cat_entertainment, "Casual Spending"),
    INVESTMENT("INVESTMENT", "Investments", R.drawable.ic_cat_investment, R.color.cat_investment, "Investment"),
    FRIENDS_RELATIVES("FRIENDS_RELATIVES", "Friends & Relatives", R.drawable.ic_cat_friends, R.color.cat_friends, "Friends & Family"),
    SALARY_INCOME("SALARY_INCOME", "Salary & Income", R.drawable.ic_cat_salary, R.color.gain_color, "Earning"),
    OTHER("OTHER", "Other", R.drawable.ic_cat_other, R.color.cat_other, "Casual Spending");

    public final String id;
    public final String displayName;
    @DrawableRes public final int iconResId;
    @ColorRes public final int colorResId;
    public final String defaultIntentLabel;

    ExpenseCategory(
            String id,
            String displayName,
            @DrawableRes int iconResId,
            @ColorRes int colorResId,
            String defaultIntentLabel
    ) {
        this.id = id;
        this.displayName = displayName;
        this.iconResId = iconResId;
        this.colorResId = colorResId;
        this.defaultIntentLabel = defaultIntentLabel;
    }

    public static ExpenseCategory fromId(String id) {
        if (id == null) return OTHER;
        for (ExpenseCategory category : values()) {
            if (category.id.equalsIgnoreCase(id)) {
                return category;
            }
        }
        return OTHER;
    }
}
