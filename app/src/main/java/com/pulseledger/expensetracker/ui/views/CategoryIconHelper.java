package com.pulseledger.expensetracker.ui.views;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.pulseledger.expensetracker.model.ExpenseCategory;

/**
 * Renders crisp single-color vector category badges inside soft-tinted Material 3 squircles.
 */
public final class CategoryIconHelper {

    private CategoryIconHelper() {}

    public static void applyBadge(@NonNull ImageView imageView, @NonNull ExpenseCategory category) {
        Context ctx = imageView.getContext();
        int catColor = ContextCompat.getColor(ctx, category.colorResId);

        boolean isDark = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        int alpha = isDark ? 46 : 36; // ~18% in Dark, ~14% in Light

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(12f * ctx.getResources().getDisplayMetrics().density);
        bg.setColor(ColorUtils.setAlphaComponent(catColor, alpha));

        imageView.setBackground(bg);
        imageView.setImageResource(category.iconResId);
        imageView.setImageTintList(ColorStateList.valueOf(catColor));
    }
}
