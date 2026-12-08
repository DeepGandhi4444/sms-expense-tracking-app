package com.pulseledger.expensetracker.ui.screens;

import android.Manifest;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.pulseledger.expensetracker.MainActivity;
import com.pulseledger.expensetracker.R;
import com.pulseledger.expensetracker.data.prefs.AppPreferences;
import com.pulseledger.expensetracker.data.repository.ExpenseRepository;
import com.pulseledger.expensetracker.domain.budget.MonthlyBudgetResolver;
import com.pulseledger.expensetracker.service.BankNotificationListenerService;
import com.pulseledger.expensetracker.ui.MainViewModel;
import com.pulseledger.expensetracker.ui.sheets.TrashBottomSheet;
import com.pulseledger.expensetracker.util.CurrencyFormatter;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class SettingsFragment extends Fragment {

    private ActivityResultLauncher<String[]> smsPermissionLauncher;
    private ActivityResultLauncher<String> contactsPermissionLauncher;
    private MaterialButton btnSmsPerm;
    private MaterialButton btnContactsPerm;
    private MaterialButton btnNotifAccess;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        smsPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> updatePermissionButtons()
        );
        contactsPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (granted && isAdded()) {
                        new ViewModelProvider(requireActivity()).get(MainViewModel.class)
                                .getRepository().getContactMatcher().invalidateCache();
                    }
                    updatePermissionButtons();
                }
        );
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        MainViewModel viewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        ExpenseRepository repo = viewModel.getRepository();
        AppPreferences prefs = repo.getPrefs();

        MaterialButtonToggleGroup toggleTheme = view.findViewById(R.id.toggle_theme_mode);
        MaterialButtonToggleGroup toggleCurrency = view.findViewById(R.id.toggle_currency);
        TextInputLayout tilBudget = view.findViewById(R.id.til_monthly_budget);
        TextInputEditText etBudget = view.findViewById(R.id.et_monthly_budget);
        TextView tvBudgetMonth = view.findViewById(R.id.tv_settings_budget_month);
        TextView tvBudgetStatus = view.findViewById(R.id.tv_settings_budget_status);
        View btnResetMonthBudget = view.findViewById(R.id.btn_settings_reset_budget);
        MaterialSwitch switchNotif = view.findViewById(R.id.switch_auto_notif);
        MaterialSwitch switchSms = view.findViewById(R.id.switch_auto_sms);
        MaterialSwitch switchIgnorePersonal = view.findViewById(R.id.switch_ignore_personal_sms);
        MaterialSwitch switchContacts = view.findViewById(R.id.switch_contact_match);
        btnNotifAccess = view.findViewById(R.id.btn_notif_access);
        btnSmsPerm = view.findViewById(R.id.btn_sms_permission);
        btnContactsPerm = view.findViewById(R.id.btn_contacts_permission);
        TextInputEditText etSimAlert = view.findViewById(R.id.et_sim_alert);
        TextInputEditText etGeminiKey = view.findViewById(R.id.et_gemini_key);

        int themeMode = prefs.getThemeMode();
        if (themeMode == 1) toggleTheme.check(R.id.btn_theme_light);
        else if (themeMode == 2) toggleTheme.check(R.id.btn_theme_dark);
        else toggleTheme.check(R.id.btn_theme_system);

        toggleTheme.addOnButtonCheckedListener((g, id, checked) -> {
            if (!checked) return;
            int mode = id == R.id.btn_theme_light ? 1 : (id == R.id.btn_theme_dark ? 2 : 0);
            prefs.setThemeMode(mode);
            AppCompatDelegate.setDefaultNightMode(prefs.toNightModeFlag());
        });

        String cur = prefs.getCurrencyCode();
        tilBudget.setPrefixText(CurrencyFormatter.symbolFor(cur) + " ");
        if ("USD".equals(cur)) toggleCurrency.check(R.id.btn_cur_usd);
        else if ("EUR".equals(cur)) toggleCurrency.check(R.id.btn_cur_eur);
        else if ("GBP".equals(cur)) toggleCurrency.check(R.id.btn_cur_gbp);
        else toggleCurrency.check(R.id.btn_cur_inr);

        toggleCurrency.addOnButtonCheckedListener((g, id, checked) -> {
            if (!checked) return;
            String next = "INR";
            if (id == R.id.btn_cur_usd) next = "USD";
            else if (id == R.id.btn_cur_eur) next = "EUR";
            else if (id == R.id.btn_cur_gbp) next = "GBP";
            prefs.setCurrencyCode(next);
            tilBudget.setPrefixText(CurrencyFormatter.symbolFor(next) + " ");
            viewModel.refreshSummaryForBudgetChange();
        });

        View advancedSection = view.findViewById(R.id.ll_advanced_section);
        TextView tvAdvancedArrow = view.findViewById(R.id.tv_advanced_arrow);
        view.findViewById(R.id.row_toggle_advanced).setOnClickListener(v -> {
            boolean show = advancedSection.getVisibility() != View.VISIBLE;
            advancedSection.setVisibility(show ? View.VISIBLE : View.GONE);
            tvAdvancedArrow.setText(show ? "Hide ▴" : "Show ▾");
        });

        Calendar activeSel = viewModel.getSelectedMonth().getValue();
        final Calendar budgetCal = activeSel != null ? (Calendar) activeSel.clone() : Calendar.getInstance();
        SimpleDateFormat monthFmt = new SimpleDateFormat("MMMM yyyy", Locale.US);

        Runnable refreshMonthBudgetUi = () -> {
            int y = budgetCal.get(Calendar.YEAR);
            int m = budgetCal.get(Calendar.MONTH);
            MonthlyBudgetResolver.BudgetResolution res = prefs.getMonthlyBudgetResolution(y, m);
            String mLabel = monthFmt.format(budgetCal.getTime());
            tvBudgetMonth.setText(mLabel);
            etBudget.setText(String.valueOf(res.budgetMinor / 100));
            if (res.isManualOverride) {
                tvBudgetStatus.setText("Custom budget for " + mLabel + " (past months unchanged)");
                btnResetMonthBudget.setVisibility(View.VISIBLE);
            } else if (res.sourceYearMonth != null) {
                tvBudgetStatus.setText("Carried forward from "
                        + MonthlyBudgetResolver.formatReadableMonth(res.sourceYearMonth));
                btnResetMonthBudget.setVisibility(View.GONE);
            } else {
                tvBudgetStatus.setText("Default budget (changes carry forward to future months)");
                btnResetMonthBudget.setVisibility(View.GONE);
            }
        };
        refreshMonthBudgetUi.run();

        view.findViewById(R.id.btn_settings_prev_month).setOnClickListener(v -> {
            budgetCal.add(Calendar.MONTH, -1);
            refreshMonthBudgetUi.run();
        });
        view.findViewById(R.id.btn_settings_next_month).setOnClickListener(v -> {
            budgetCal.add(Calendar.MONTH, 1);
            refreshMonthBudgetUi.run();
        });
        btnResetMonthBudget.setOnClickListener(v -> {
            prefs.clearMonthlyBudgetOverride(budgetCal.get(Calendar.YEAR), budgetCal.get(Calendar.MONTH));
            refreshMonthBudgetUi.run();
            viewModel.refreshSummaryForBudgetChange();
            Toast.makeText(requireContext(), "Reverted to carried-forward budget", Toast.LENGTH_SHORT).show();
        });

        view.findViewById(R.id.btn_save_budget).setOnClickListener(v -> {
            try {
                double val = Double.parseDouble(etBudget.getText() != null ? etBudget.getText().toString().trim() : "");
                if (val <= 0) throw new NumberFormatException();
                prefs.setMonthlyBudgetMinor(
                        budgetCal.get(Calendar.YEAR),
                        budgetCal.get(Calendar.MONTH),
                        Math.round(val * 100.0)
                );
                refreshMonthBudgetUi.run();
                viewModel.refreshSummaryForBudgetChange();
                Toast.makeText(requireContext(), "Saved budget for " + monthFmt.format(budgetCal.getTime()), Toast.LENGTH_SHORT).show();
            } catch (NumberFormatException e) {
                Toast.makeText(requireContext(), "Enter a valid positive budget", Toast.LENGTH_SHORT).show();
            }
        });

        switchNotif.setChecked(prefs.isAutoNotifEnabled());
        switchNotif.setOnCheckedChangeListener((b, isChecked) -> prefs.setAutoNotifEnabled(isChecked));

        switchSms.setChecked(prefs.isAutoSmsEnabled());
        switchSms.setOnCheckedChangeListener((b, isChecked) -> prefs.setAutoSmsEnabled(isChecked));

        switchIgnorePersonal.setChecked(prefs.isIgnorePersonalSmsEnabled());
        switchIgnorePersonal.setOnCheckedChangeListener((b, isChecked) -> prefs.setIgnorePersonalSmsEnabled(isChecked));

        switchContacts.setChecked(prefs.isContactMatchEnabled());
        switchContacts.setOnCheckedChangeListener((b, isChecked) -> prefs.setContactMatchEnabled(isChecked));

        btnNotifAccess.setOnClickListener(v -> showDisclosureThen(
                "Allow Notification Listener Access",
                () -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        ));

        btnSmsPerm.setOnClickListener(v -> showDisclosureThen(
                "Allow Bank SMS Reading",
                () -> smsPermissionLauncher.launch(new String[]{
                        Manifest.permission.RECEIVE_SMS,
                        Manifest.permission.READ_SMS
                })
        ));

        btnContactsPerm.setOnClickListener(v ->
                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        );

        view.findViewById(R.id.btn_sync_month_safe).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).syncCurrentMonthSmsSafely();
            }
        });

        view.findViewById(R.id.btn_scan_sms).setOnClickListener(v ->
                repo.scanRecentSmsInbox(count -> {
                    if (isAdded()) {
                        requireActivity().runOnUiThread(() -> Toast.makeText(
                                requireContext(),
                                "Imported " + count + " bank SMS transactions",
                                Toast.LENGTH_SHORT
                        ).show());
                    }
                })
        );

        view.findViewById(R.id.chip_sim_zepto).setOnClickListener(v ->
                etSimAlert.setText("Rs. 485.00 debited from a/c **1234 to VPA zepto@okaxis (Zepto) via UPI"));
        view.findViewById(R.id.chip_sim_friend_out).setOnClickListener(v ->
                etSimAlert.setText("Paid ₹650.00 to Rahul Sharma via Google Pay UPI"));
        view.findViewById(R.id.chip_sim_friend_in).setOnClickListener(v ->
                etSimAlert.setText("Received ₹900.00 from Priya Verma on PhonePe UPI"));
        view.findViewById(R.id.chip_sim_sip).setOnClickListener(v ->
                etSimAlert.setText("Rs. 5,000.00 debited towards Groww Mutual Fund SIP via UPI"));

        view.findViewById(R.id.btn_simulate_alert).setOnClickListener(v -> {
            String msg = etSimAlert.getText() != null ? etSimAlert.getText().toString().trim() : "";
            if (msg.isEmpty()) return;
            repo.simulateBankAlert(msg, () -> {
                if (isAdded()) {
                    requireActivity().runOnUiThread(() -> Toast.makeText(
                            requireContext(),
                            "Simulated alert parsed & logged!",
                            Toast.LENGTH_SHORT
                    ).show());
                }
            });
        });

        etGeminiKey.setText(prefs.getGeminiApiKey());
        view.findViewById(R.id.btn_save_gemini_key).setOnClickListener(v -> {
            String key = etGeminiKey.getText() != null ? etGeminiKey.getText().toString().trim() : "";
            prefs.setGeminiApiKey(key);
            Toast.makeText(requireContext(),
                    key.isEmpty() ? "Cleared Gemini key (using Smart Local Engine)" : "Gemini API key saved",
                    Toast.LENGTH_SHORT).show();
        });

        MaterialButton btnSettingsTrash = view.findViewById(R.id.btn_open_settings_trash);
        btnSettingsTrash.setOnClickListener(v ->
                new TrashBottomSheet().show(getParentFragmentManager(), "trash_sheet")
        );
        viewModel.getTrashedTransactions().observe(getViewLifecycleOwner(), trashed -> {
            int count = trashed != null ? trashed.size() : 0;
            btnSettingsTrash.setText("Trash (" + count + ")");
        });

        view.findViewById(R.id.btn_reset_sync_sms).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).syncCurrentMonthSmsAndShowReport();
            }
        });

        view.findViewById(R.id.btn_load_sample).setOnClickListener(v -> {
            repo.loadDemoDataNow();
            viewModel.resetToCurrentMonth();
            Toast.makeText(requireContext(), "Sample transactions loaded", Toast.LENGTH_SHORT).show();
        });

        view.findViewById(R.id.btn_clear_data).setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Clear All Transactions & Rules?")
                        .setMessage("This removes all logged transactions and saved payee rules from this device.")
                        .setPositiveButton("Clear All", (d, w) -> {
                            repo.clearAllData();
                            Toast.makeText(requireContext(), "Ledger cleared", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Cancel", null)
                        .show()
        );

        updatePermissionButtons();
    }

    @Override
    public void onResume() {
        super.onResume();
        updatePermissionButtons();
    }

    private void updatePermissionButtons() {
        if (!isAdded()) return;
        boolean hasSms = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECEIVE_SMS)
                == PackageManager.PERMISSION_GRANTED;
        boolean hasContacts = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED;
        boolean hasNotif = isNotificationListenerEnabled();

        if (btnSmsPerm != null) {
            btnSmsPerm.setText(hasSms ? "SMS Granted ✓" : "SMS Access");
            btnSmsPerm.setTextColor(ContextCompat.getColor(requireContext(),
                    hasSms ? R.color.gain_color : R.color.brand_primary));
        }
        if (btnContactsPerm != null) {
            btnContactsPerm.setText(hasContacts ? "Contacts Granted ✓" : "Contacts Access");
            btnContactsPerm.setTextColor(ContextCompat.getColor(requireContext(),
                    hasContacts ? R.color.gain_color : R.color.brand_primary));
        }
        if (btnNotifAccess != null) {
            btnNotifAccess.setText(hasNotif ? "Notification Access On ✓" : "Enable Notification Access");
            btnNotifAccess.setTextColor(ContextCompat.getColor(requireContext(),
                    hasNotif ? R.color.gain_color : R.color.brand_primary));
        }
    }

    private boolean isNotificationListenerEnabled() {
        String flat = Settings.Secure.getString(requireContext().getContentResolver(), "enabled_notification_listeners");
        if (TextUtils.isEmpty(flat)) return false;
        ComponentName cn = new ComponentName(requireContext(), BankNotificationListenerService.class);
        return flat.contains(cn.flattenToString());
    }

    private void showDisclosureThen(String title, Runnable onProceed) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setMessage(R.string.auto_disclosure_body)
                .setPositiveButton("Continue", (d, w) -> onProceed.run())
                .setNegativeButton("Not Now", null)
                .show();
    }
}
