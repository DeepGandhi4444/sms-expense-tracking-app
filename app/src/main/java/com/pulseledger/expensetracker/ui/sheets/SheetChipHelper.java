package com.pulseledger.expensetracker.ui.sheets;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.pulseledger.expensetracker.R;
import com.pulseledger.expensetracker.data.local.CustomLabelEntity;
import com.pulseledger.expensetracker.data.repository.ExpenseRepository;
import com.pulseledger.expensetracker.model.ExpenseCategory;

import java.util.Calendar;
import java.util.List;
import java.util.function.Consumer;

public final class SheetChipHelper {

    private SheetChipHelper() {}

    public static void populateCategoryChips(
            @NonNull Context ctx,
            @NonNull ChipGroup group,
            @NonNull ExpenseCategory selected,
            @NonNull Consumer<ExpenseCategory> onSelected
    ) {
        group.removeAllViews();
        int brandSoft = ContextCompat.getColor(ctx, R.color.brand_primary_soft);
        int surfaceElev = ContextCompat.getColor(ctx, R.color.surface_elevated);
        int stroke = ContextCompat.getColor(ctx, R.color.card_stroke);
        int brand = ContextCompat.getColor(ctx, R.color.brand_primary);
        int textPrimary = ContextCompat.getColor(ctx, R.color.text_primary);

        for (ExpenseCategory category : ExpenseCategory.values()) {
            Chip chip = new Chip(ctx);
            chip.setText(category.displayName);
            chip.setChipIconResource(category.iconResId);
            int catColor = ContextCompat.getColor(ctx, category.colorResId);
            chip.setChipIconTint(ColorStateList.valueOf(catColor));
            chip.setIconStartPadding(4f);
            chip.setCheckable(true);
            chip.setCheckedIconVisible(false);
            chip.setEnsureMinTouchTargetSize(false);
            boolean isSel = category == selected;
            chip.setChecked(isSel);
            styleCheckableChip(chip, isSel, catColor, brandSoft, surfaceElev, stroke, textPrimary);

            chip.setOnClickListener(v -> {
                for (int i = 0; i < group.getChildCount(); i++) {
                    Chip c = (Chip) group.getChildAt(i);
                    boolean checked = (c == chip);
                    c.setChecked(checked);
                    ExpenseCategory catForChild = ExpenseCategory.values()[i];
                    int col = ContextCompat.getColor(ctx, catForChild.colorResId);
                    styleCheckableChip(c, checked, col, brandSoft, surfaceElev, stroke, textPrimary);
                }
                onSelected.accept(category);
            });
            group.addView(chip);
        }
    }

    public static void populateLabelChips(
            @NonNull Context ctx,
            @NonNull ChipGroup group,
            @NonNull List<CustomLabelEntity> labels,
            @NonNull String selectedLabel,
            @NonNull ExpenseRepository repo,
            @NonNull Consumer<String> onSelected
    ) {
        group.removeAllViews();
        int brand = ContextCompat.getColor(ctx, R.color.brand_primary);
        int brandSoft = ContextCompat.getColor(ctx, R.color.brand_primary_soft);
        int surfaceElev = ContextCompat.getColor(ctx, R.color.surface_elevated);
        int stroke = ContextCompat.getColor(ctx, R.color.card_stroke);
        int textPrimary = ContextCompat.getColor(ctx, R.color.text_primary);

        boolean matched = false;
        for (CustomLabelEntity label : labels) {
            Chip chip = new Chip(ctx);
            chip.setText(label.name);
            chip.setCheckable(true);
            chip.setCheckedIconVisible(false);
            chip.setEnsureMinTouchTargetSize(false);
            boolean isSel = label.name.equalsIgnoreCase(selectedLabel);
            if (isSel) matched = true;
            chip.setChecked(isSel);
            styleCheckableChip(chip, isSel, brand, brandSoft, surfaceElev, stroke, textPrimary);

            chip.setOnClickListener(v -> {
                for (int i = 0; i < group.getChildCount(); i++) {
                    Chip c = (Chip) group.getChildAt(i);
                    if (!c.isCheckable()) continue;
                    boolean checked = (c == chip);
                    c.setChecked(checked);
                    styleCheckableChip(c, checked, brand, brandSoft, surfaceElev, stroke, textPrimary);
                }
                onSelected.accept(label.name);
            });
            group.addView(chip);
        }

        if (!matched && !selectedLabel.isEmpty()) {
            Chip customChip = new Chip(ctx);
            customChip.setText(selectedLabel);
            customChip.setCheckable(true);
            customChip.setCheckedIconVisible(false);
            customChip.setEnsureMinTouchTargetSize(false);
            customChip.setChecked(true);
            styleCheckableChip(customChip, true, brand, brandSoft, surfaceElev, stroke, textPrimary);
            customChip.setOnClickListener(v -> onSelected.accept(selectedLabel));
            group.addView(customChip);
        }

        Chip addChip = new Chip(ctx);
        addChip.setText("+ New Label");
        addChip.setCheckable(false);
        addChip.setEnsureMinTouchTargetSize(false);
        addChip.setChipBackgroundColor(ColorStateList.valueOf(surfaceElev));
        addChip.setChipStrokeColor(ColorStateList.valueOf(stroke));
        addChip.setChipStrokeWidth(ctx.getResources().getDisplayMetrics().density);
        addChip.setTextColor(brand);
        addChip.setOnClickListener(v -> showNewLabelDialog(ctx, repo, onSelected));
        group.addView(addChip);
    }

    private static void styleCheckableChip(
            @NonNull Chip chip,
            boolean checked,
            int accentColor,
            int softBg,
            int normalBg,
            int normalStroke,
            int textPrimary
    ) {
        float d = chip.getResources().getDisplayMetrics().density;
        if (checked) {
            chip.setChipBackgroundColor(ColorStateList.valueOf(ColorUtils.setAlphaComponent(accentColor, 34)));
            chip.setChipStrokeColor(ColorStateList.valueOf(accentColor));
            chip.setChipStrokeWidth(1.5f * d);
            chip.setTextColor(textPrimary);
        } else {
            chip.setChipBackgroundColor(ColorStateList.valueOf(normalBg));
            chip.setChipStrokeColor(ColorStateList.valueOf(normalStroke));
            chip.setChipStrokeWidth(1f * d);
            chip.setTextColor(textPrimary);
        }
    }

    public static void showNewLabelDialog(
            @NonNull Context ctx,
            @NonNull ExpenseRepository repo,
            @NonNull Consumer<String> onCreated
    ) {
        float d = ctx.getResources().getDisplayMetrics().density;
        TextInputLayout til = new TextInputLayout(ctx);
        til.setHint("e.g. Vacation, Tax, Gym");
        TextInputEditText input = new TextInputEditText(ctx);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        til.addView(input);

        LinearLayout container = new LinearLayout(ctx);
        container.setPadding(Math.round(20 * d), Math.round(12 * d), Math.round(20 * d), Math.round(4 * d));
        container.addView(til, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        new MaterialAlertDialogBuilder(ctx)
                .setTitle("Create Custom Label")
                .setView(container)
                .setPositiveButton("Add", (d1, w) -> {
                    String name = input.getText() != null ? input.getText().toString().trim() : "";
                    if (!name.isEmpty()) {
                        repo.createCustomLabel(name, "#2563EB");
                        onCreated.accept(name);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    public static void showContactPickerDialog(
            @NonNull Context ctx,
            @NonNull ExpenseRepository repo,
            @NonNull Consumer<String> onContactChosen
    ) {
        ContactPickerDialog.show(ctx, repo, onContactChosen);
    }

    public static void showDatePicker(
            @NonNull Context ctx,
            long initialTimestampMs,
            @NonNull Consumer<Long> onTimestampPicked
    ) {
        Calendar cal = Calendar.getInstance();
        if (initialTimestampMs > 0L) {
            cal.setTimeInMillis(initialTimestampMs);
        }
        DatePickerDialog dialog = new DatePickerDialog(
                ctx,
                (view, year, month, dayOfMonth) -> {
                    Calendar chosen = Calendar.getInstance();
                    chosen.set(year, month, dayOfMonth);
                    onTimestampPicked.accept(chosen.getTimeInMillis());
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        );
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis() + 86_400_000L);
        dialog.show();
    }
}
