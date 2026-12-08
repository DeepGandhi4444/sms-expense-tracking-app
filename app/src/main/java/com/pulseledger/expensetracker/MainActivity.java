package com.pulseledger.expensetracker;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.provider.Telephony;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.pulseledger.expensetracker.model.TransactionType;
import com.pulseledger.expensetracker.service.BankNotificationListenerService;
import com.pulseledger.expensetracker.service.BankSmsReceiver;
import com.pulseledger.expensetracker.ui.MainViewModel;
import com.pulseledger.expensetracker.ui.screens.HomeFragment;
import com.pulseledger.expensetracker.ui.screens.InsightsFragment;
import com.pulseledger.expensetracker.ui.screens.SettingsFragment;
import com.pulseledger.expensetracker.ui.screens.TransactionsFragment;
import com.pulseledger.expensetracker.ui.sheets.AddTransactionBottomSheet;
import com.pulseledger.expensetracker.util.CurrencyFormatter;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private BottomNavigationView bottomNav;
    private ExtendedFloatingActionButton fabQuickAdd;
    private MainViewModel viewModel;
    private ActivityResultLauncher<String[]> runtimePermsLauncher;
    private boolean pendingKeepExistingSyncAfterSmsGrant = false;
    private boolean pendingResetSyncAfterSmsGrant = false;
    private boolean pendingPromptNotifAfterPerms = false;
    private long activityCreatedAtMs;
    private long lastToastedTxId = -1L;

    private final BroadcastReceiver foregroundSmsReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            BankSmsReceiver.handleSmsIntent(context, intent, null);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        activityCreatedAtMs = System.currentTimeMillis();
        setContentView(R.layout.activity_main);

        viewModel = new ViewModelProvider(this).get(MainViewModel.class);
        bottomNav = findViewById(R.id.bottom_nav);
        fabQuickAdd = findViewById(R.id.fab_quick_add);

        runtimePermsLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    if (Boolean.TRUE.equals(result.get(Manifest.permission.READ_CONTACTS))) {
                        viewModel.getRepository().getContactMatcher().invalidateCache();
                    }
                    boolean smsGranted = Boolean.TRUE.equals(result.get(Manifest.permission.READ_SMS))
                            || ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS)
                            == PackageManager.PERMISSION_GRANTED;

                    if (pendingResetSyncAfterSmsGrant) {
                        pendingResetSyncAfterSmsGrant = false;
                        if (smsGranted) {
                            performResetAndSyncMonthSms();
                        } else {
                            Toast.makeText(this, "SMS access is needed to read bank alerts.", Toast.LENGTH_LONG).show();
                        }
                        return;
                    }

                    if (pendingKeepExistingSyncAfterSmsGrant) {
                        pendingKeepExistingSyncAfterSmsGrant = false;
                        if (smsGranted) {
                            performSafeCurrentMonthSmsSync();
                        } else {
                            Toast.makeText(this, "SMS access is needed to sync bank alerts.", Toast.LENGTH_LONG).show();
                        }
                        return;
                    }

                    if (pendingPromptNotifAfterPerms) {
                        pendingPromptNotifAfterPerms = false;
                        promptNotificationListenerIfNeeded();
                    }
                }
        );

        viewModel.getRepository().getLatestAutoCapturedEvent().observe(this, tx -> {
            if (tx == null || tx.id == lastToastedTxId) return;
            if (tx.timestampEpochMs >= activityCreatedAtMs - 5000L) {
                lastToastedTxId = tx.id;
                boolean isCredit = TransactionType.CREDIT.name().equals(tx.type);
                String dir = isCredit ? "Money In +" : "Spent -";
                String amt = CurrencyFormatter.format(tx.amountMinor, tx.currencyCode);
                Toast.makeText(this, "Auto-logged: " + dir + amt + " • " + tx.displayPayee, Toast.LENGTH_SHORT).show();
            }
        });

        fabQuickAdd.setOnClickListener(v -> openQuickAdd(false));

        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            syncFabForTab(id);
            if (id == R.id.nav_home) {
                switchFragment(new HomeFragment());
                return true;
            } else if (id == R.id.nav_activity) {
                switchFragment(new TransactionsFragment());
                return true;
            } else if (id == R.id.nav_report) {
                switchFragment(new InsightsFragment());
                return true;
            } else if (id == R.id.nav_settings) {
                switchFragment(new SettingsFragment());
                return true;
            }
            return false;
        });

        if (savedInstanceState == null) {
            bottomNav.setSelectedItemId(R.id.nav_home);
            syncFabForTab(R.id.nav_home);
        } else {
            bottomNav.post(() -> syncFabForTab(bottomNav.getSelectedItemId()));
        }
    }

    private void syncFabForTab(int tabId) {
        if (fabQuickAdd == null) return;
        if (tabId == R.id.nav_activity) {
            fabQuickAdd.show();
        } else {
            fabQuickAdd.hide();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(Telephony.Sms.Intents.SMS_RECEIVED_ACTION);
        filter.setPriority(999);
        ContextCompat.registerReceiver(this, foregroundSmsReceiver, filter, ContextCompat.RECEIVER_EXPORTED);
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(foregroundSmsReceiver);
        } catch (IllegalArgumentException ignored) {
        }
    }

    public boolean isNotificationListenerEnabled() {
        String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (TextUtils.isEmpty(flat)) return false;
        ComponentName cn = new ComponentName(this, BankNotificationListenerService.class);
        return flat.contains(cn.flattenToString());
    }

    public boolean hasSmsReadPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    public void startAutoTrackSetupFlow() {
        String[] required = {
                Manifest.permission.RECEIVE_SMS,
                Manifest.permission.READ_SMS,
                Manifest.permission.READ_CONTACTS
        };
        List<String> missing = new ArrayList<>();
        for (String perm : required) {
            if (ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED) {
                missing.add(perm);
            }
        }
        if (!missing.isEmpty()) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.auto_disclosure_title)
                    .setMessage(R.string.auto_disclosure_body)
                    .setPositiveButton("Allow Access", (d, w) -> {
                        pendingPromptNotifAfterPerms = true;
                        runtimePermsLauncher.launch(missing.toArray(new String[0]));
                    })
                    .setNegativeButton("Not Now", null)
                    .show();
        } else {
            promptNotificationListenerIfNeeded();
        }
    }

    private void promptNotificationListenerIfNeeded() {
        if (!isNotificationListenerEnabled()) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Watch UPI & Bank Notifications?")
                    .setMessage("Enable notification access so PulseLedger catches Google Pay, PhonePe, and banking alerts automatically.")
                    .setPositiveButton("Open Settings", (d, w) ->
                            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    )
                    .setNegativeButton("Done", null)
                    .show();
        } else {
            Toast.makeText(this, "Auto-tracking is ready!", Toast.LENGTH_SHORT).show();
        }
    }

    public void syncCurrentMonthSmsSafely() {
        if (!hasSmsReadPermission()) {
            pendingKeepExistingSyncAfterSmsGrant = true;
            runtimePermsLauncher.launch(new String[]{
                    Manifest.permission.RECEIVE_SMS,
                    Manifest.permission.READ_SMS
            });
            return;
        }
        performSafeCurrentMonthSmsSync();
    }

    private void performSafeCurrentMonthSmsSync() {
        viewModel.getRepository().syncCurrentMonthSmsKeepExisting(count -> runOnUiThread(() -> {
            viewModel.resetToCurrentMonth();
            String msg = count > 0
                    ? "Imported " + count + " new bank alert" + (count == 1 ? "" : "s") + " for " + viewModel.getFormattedSelectedMonth()
                    : "All bank SMS for " + viewModel.getFormattedSelectedMonth() + " are already synced";
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        }));
    }

    public void syncCurrentMonthSmsAndShowReport() {
        if (!hasSmsReadPermission()) {
            pendingResetSyncAfterSmsGrant = true;
            runtimePermsLauncher.launch(new String[]{
                    Manifest.permission.RECEIVE_SMS,
                    Manifest.permission.READ_SMS
            });
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("Reset & Re-Sync This Month's SMS?")
                .setMessage("This clears all existing entries and payee rules, then re-imports bank SMS from the 1st of this month.")
                .setPositiveButton("Reset & Sync", (d, w) -> performResetAndSyncMonthSms())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void performResetAndSyncMonthSms() {
        viewModel.getRepository().resetAndSyncCurrentMonthSms(count -> runOnUiThread(() -> {
            viewModel.resetToCurrentMonth();
            viewModel.setInsightsSubTabIndex(0);
            navigateToTab(R.id.nav_report);
            Toast.makeText(
                    this,
                    "Synced " + count + " bank SMS transactions for " + viewModel.getFormattedSelectedMonth(),
                    Toast.LENGTH_LONG
            ).show();
        }));
    }

    public void openQuickAdd(boolean startWithIncome) {
        AddTransactionBottomSheet.newInstance(startWithIncome)
                .show(getSupportFragmentManager(), "add_tx");
    }

    public void openActivityWithFilter(int chipId) {
        viewModel.requestActivityFilter(chipId);
        navigateToTab(R.id.nav_activity);
    }

    public void openInsights(boolean openSavingsCoach) {
        viewModel.setInsightsSubTabIndex(openSavingsCoach ? 1 : 0);
        navigateToTab(R.id.nav_report);
    }

    public void navigateToTab(int menuItemId) {
        if (bottomNav != null) {
            bottomNav.setSelectedItemId(menuItemId);
        }
    }

    private void switchFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .commit();
    }
}
