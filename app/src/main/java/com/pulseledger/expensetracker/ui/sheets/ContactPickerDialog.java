package com.pulseledger.expensetracker.ui.sheets;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.pulseledger.expensetracker.R;
import com.pulseledger.expensetracker.data.contacts.ContactMatcher;
import com.pulseledger.expensetracker.data.contacts.ContactMatcher.ContactEntry;
import com.pulseledger.expensetracker.data.repository.ExpenseRepository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Searchable Material 3 bottom sheet contact picker with phone number subtitle,
 * initial badges, and one-tap custom name fallback.
 */
public final class ContactPickerDialog {

    private static final int[] AVATAR_BG_COLORS = {
            R.color.brand_primary_soft,
            R.color.brand_teal_soft,
            R.color.friends_soft,
            R.color.invest_soft,
            R.color.gain_soft
    };

    private static final int[] AVATAR_FG_COLORS = {
            R.color.brand_primary,
            R.color.brand_teal,
            R.color.friends_color,
            R.color.invest_color,
            R.color.gain_color
    };

    private ContactPickerDialog() {}

    public static void show(
            @NonNull Context ctx,
            @NonNull ExpenseRepository repo,
            @NonNull Consumer<String> onContactChosen
    ) {
        BottomSheetDialog dialog = new BottomSheetDialog(ctx);
        View root = LayoutInflater.from(ctx).inflate(R.layout.dialog_contact_picker, null);
        dialog.setContentView(root);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        dialog.setOnShowListener(d -> {
            FrameLayout sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(sheet);
                behavior.setSkipCollapsed(true);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        });

        TextView tvCount = root.findViewById(R.id.tv_contact_count);
        ImageButton btnClose = root.findViewById(R.id.btn_close_contact_picker);
        TextInputEditText etSearch = root.findViewById(R.id.et_contact_search);
        RecyclerView rvContacts = root.findViewById(R.id.rv_contacts);
        ProgressBar pbLoading = root.findViewById(R.id.pb_contacts_loading);
        LinearLayout layoutEmpty = root.findViewById(R.id.layout_contact_empty);
        TextView tvEmptyTitle = root.findViewById(R.id.tv_contact_empty_title);
        TextView tvEmptySubtitle = root.findViewById(R.id.tv_contact_empty_subtitle);
        MaterialButton btnCustom = root.findViewById(R.id.btn_use_custom_contact);

        btnClose.setOnClickListener(v -> dialog.dismiss());

        ContactAdapter adapter = new ContactAdapter(entry -> {
            dialog.dismiss();
            onContactChosen.accept(entry.name);
        });
        rvContacts.setLayoutManager(new LinearLayoutManager(ctx));
        rvContacts.setAdapter(adapter);

        final List<ContactEntry> allContacts = new ArrayList<>();
        final boolean[] hasPermission = {true};
        final boolean[] isLoaded = {false};

        Runnable refreshFiltered = () -> {
            String query = etSearch.getText() != null ? etSearch.getText().toString().trim() : "";
            List<ContactEntry> filtered = filterContacts(allContacts, query);
            adapter.submitList(filtered);

            if (!isLoaded[0]) {
                pbLoading.setVisibility(View.VISIBLE);
                rvContacts.setVisibility(View.GONE);
                layoutEmpty.setVisibility(View.GONE);
                return;
            }
            pbLoading.setVisibility(View.GONE);

            if (allContacts.isEmpty()) {
                rvContacts.setVisibility(View.GONE);
                layoutEmpty.setVisibility(View.VISIBLE);
                tvCount.setText(hasPermission[0] ? "0 contacts available" : "Contacts access needed");
                if (hasPermission[0]) {
                    tvEmptyTitle.setText("No contacts on device");
                    tvEmptySubtitle.setText("Enter a friend or family member's name below.");
                } else {
                    tvEmptyTitle.setText("Contacts access not granted");
                    tvEmptySubtitle.setText("Allow Contacts in Settings to pick from your phonebook, or enter a name below.");
                }
            } else if (filtered.isEmpty()) {
                rvContacts.setVisibility(View.GONE);
                layoutEmpty.setVisibility(View.VISIBLE);
                tvCount.setText("0 of " + allContacts.size() + " contacts match");
                tvEmptyTitle.setText("No matches for \"" + query + "\"");
                tvEmptySubtitle.setText("Tap the button below to use \"" + query + "\" anyway.");
            } else {
                layoutEmpty.setVisibility(View.GONE);
                rvContacts.setVisibility(View.VISIBLE);
                if (query.isEmpty()) {
                    tvCount.setText(allContacts.size() + (allContacts.size() == 1 ? " contact" : " contacts"));
                } else {
                    tvCount.setText(filtered.size() + " of " + allContacts.size() + " contacts");
                }
            }

            if (query.length() >= 2 && !hasExactNameMatch(filtered, query)) {
                btnCustom.setText("Use \"" + query + "\"");
            } else {
                btnCustom.setText("Enter a friend name manually");
            }
        };

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                refreshFiltered.run();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        btnCustom.setOnClickListener(v -> {
            String query = etSearch.getText() != null ? etSearch.getText().toString().trim() : "";
            if (query.length() >= 2) {
                dialog.dismiss();
                onContactChosen.accept(query);
                return;
            }
            showCustomNamePrompt(ctx, query, chosenName -> {
                dialog.dismiss();
                onContactChosen.accept(chosenName);
            });
        });

        refreshFiltered.run();
        dialog.show();

        ContactMatcher matcher = repo.getContactMatcher();
        if (matcher instanceof ContactMatcher.AndroidContactMatcher) {
            ContactMatcher.AndroidContactMatcher androidMatcher = (ContactMatcher.AndroidContactMatcher) matcher;
            hasPermission[0] = androidMatcher.hasPermission();
            // Always refresh when user explicitly opens the picker so newly saved contacts appear.
            androidMatcher.invalidateCache();
        }

        new Thread(() -> {
            List<ContactEntry> loaded = matcher.listAllContacts();
            root.post(() -> {
                if (!dialog.isShowing()) {
                    return;
                }
                allContacts.clear();
                allContacts.addAll(loaded);
                isLoaded[0] = true;
                refreshFiltered.run();
            });
        }, "contact-picker-loader").start();
    }

    @NonNull
    public static List<ContactEntry> filterContacts(
            @NonNull List<ContactEntry> contacts,
            @Nullable String rawQuery
    ) {
        if (contacts.isEmpty()) {
            return Collections.emptyList();
        }
        String query = rawQuery != null ? rawQuery.trim() : "";
        if (query.isEmpty()) {
            return new ArrayList<>(contacts);
        }

        String lowerQuery = query.toLowerCase(Locale.US);
        String digitQuery = query.replaceAll("[^0-9]", "");
        boolean checkDigits = digitQuery.length() >= 3;

        List<ContactEntry> matches = new ArrayList<>();
        for (ContactEntry entry : contacts) {
            if (entry.name.toLowerCase(Locale.US).contains(lowerQuery)) {
                matches.add(entry);
                continue;
            }
            if (entry.phoneNumber != null) {
                String lowerPhone = entry.phoneNumber.toLowerCase(Locale.US);
                if (lowerPhone.contains(lowerQuery)) {
                    matches.add(entry);
                    continue;
                }
                if (checkDigits) {
                    String phoneDigits = entry.phoneNumber.replaceAll("[^0-9]", "");
                    if (phoneDigits.contains(digitQuery)) {
                        matches.add(entry);
                    }
                }
            }
        }
        return matches;
    }

    private static boolean hasExactNameMatch(@NonNull List<ContactEntry> entries, @NonNull String query) {
        for (ContactEntry entry : entries) {
            if (entry.name.equalsIgnoreCase(query)) {
                return true;
            }
        }
        return false;
    }

    private static void showCustomNamePrompt(
            @NonNull Context ctx,
            @NonNull String prefill,
            @NonNull Consumer<String> onConfirm
    ) {
        float d = ctx.getResources().getDisplayMetrics().density;
        TextInputLayout til = new TextInputLayout(ctx);
        til.setHint("Friend or relative name");
        TextInputEditText input = new TextInputEditText(ctx);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        if (!prefill.isEmpty()) {
            input.setText(prefill);
            input.setSelection(prefill.length());
        }
        til.addView(input);

        LinearLayout box = new LinearLayout(ctx);
        box.setPadding(Math.round(20 * d), Math.round(12 * d), Math.round(20 * d), Math.round(4 * d));
        box.addView(til, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        new MaterialAlertDialogBuilder(ctx)
                .setTitle("Friend / Relative Name")
                .setView(box)
                .setPositiveButton("Use Name", (d1, w) -> {
                    String val = input.getText() != null ? input.getText().toString().trim() : "";
                    if (!val.isEmpty()) {
                        onConfirm.accept(val);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @NonNull
    static String initialsForName(@NonNull String name) {
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            return "?";
        }
        String[] parts = trimmed.split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase(Locale.US);
        }
        String first = parts[0].isEmpty() ? "" : parts[0].substring(0, 1);
        String second = parts[parts.length - 1].isEmpty() ? "" : parts[parts.length - 1].substring(0, 1);
        String combined = (first + second).toUpperCase(Locale.US);
        return combined.isEmpty() ? "?" : combined;
    }

    private static final class ContactAdapter extends RecyclerView.Adapter<ContactAdapter.Holder> {
        private final List<ContactEntry> items = new ArrayList<>();
        private final Consumer<ContactEntry> onClick;

        ContactAdapter(@NonNull Consumer<ContactEntry> onClick) {
            this.onClick = onClick;
        }

        void submitList(@NonNull List<ContactEntry> updated) {
            items.clear();
            items.addAll(updated);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_contact_picker, parent, false);
            return new Holder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ContactEntry entry = items.get(position);
            Context ctx = holder.itemView.getContext();

            holder.tvName.setText(entry.name);
            holder.tvAvatar.setText(initialsForName(entry.name));

            int paletteIdx = Math.abs(entry.name.toLowerCase(Locale.US).hashCode()) % AVATAR_BG_COLORS.length;
            int bgColor = ContextCompat.getColor(ctx, AVATAR_BG_COLORS[paletteIdx]);
            int fgColor = ContextCompat.getColor(ctx, AVATAR_FG_COLORS[paletteIdx]);
            ViewCompat.setBackgroundTintList(holder.tvAvatar, ColorStateList.valueOf(bgColor));
            holder.tvAvatar.setTextColor(fgColor);

            if (entry.phoneNumber != null && !entry.phoneNumber.trim().isEmpty()) {
                holder.tvPhone.setVisibility(View.VISIBLE);
                holder.tvPhone.setText(entry.phoneNumber);
            } else {
                holder.tvPhone.setVisibility(View.GONE);
            }

            holder.itemView.setOnClickListener(v -> onClick.accept(entry));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final TextView tvAvatar;
            final TextView tvName;
            final TextView tvPhone;

            Holder(@NonNull View itemView) {
                super(itemView);
                tvAvatar = itemView.findViewById(R.id.tv_contact_avatar);
                tvName = itemView.findViewById(R.id.tv_contact_name);
                tvPhone = itemView.findViewById(R.id.tv_contact_phone);
            }
        }
    }
}
