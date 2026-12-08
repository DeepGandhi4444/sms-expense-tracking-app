package com.pulseledger.expensetracker.ui;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import com.pulseledger.expensetracker.data.local.CustomLabelEntity;
import com.pulseledger.expensetracker.data.local.PayeeRuleEntity;
import com.pulseledger.expensetracker.data.local.TransactionEntity;
import com.pulseledger.expensetracker.data.repository.ExpenseRepository;
import com.pulseledger.expensetracker.domain.report.MonthlySummary;
import com.pulseledger.expensetracker.domain.report.MonthlySummaryCalculator;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class MainViewModel extends AndroidViewModel {

    private final ExpenseRepository repository;
    private final LiveData<List<TransactionEntity>> allTransactions;
    private final LiveData<List<TransactionEntity>> trashedTransactions;
    private final LiveData<List<PayeeRuleEntity>> payeeRules;
    private final LiveData<List<CustomLabelEntity>> customLabels;

    private final MutableLiveData<Calendar> selectedMonth = new MutableLiveData<>();
    private final MediatorLiveData<List<TransactionEntity>> monthlyTransactions = new MediatorLiveData<>();
    private final MediatorLiveData<MonthlySummary> monthlySummary = new MediatorLiveData<>();

    private final MutableLiveData<Integer> pendingActivityFilterId = new MutableLiveData<>(null);
    private final MutableLiveData<String> pendingActivitySearch = new MutableLiveData<>(null);
    private final MutableLiveData<Integer> insightsSubTabIndex = new MutableLiveData<>(0); // 0=Report, 1=Savings AI

    public MainViewModel(@NonNull Application application) {
        super(application);
        repository = ExpenseRepository.getInstance(application);
        allTransactions = repository.observeAllTransactions();
        trashedTransactions = repository.observeTrashedTransactions();
        payeeRules = repository.observePayeeRules();
        customLabels = repository.observeCustomLabels();

        Calendar now = Calendar.getInstance();
        now.set(Calendar.DAY_OF_MONTH, 1);
        selectedMonth.setValue(now);

        monthlyTransactions.addSource(allTransactions, list -> recomputeMonthly());
        monthlyTransactions.addSource(selectedMonth, cal -> recomputeMonthly());

        monthlySummary.addSource(monthlyTransactions, list -> recomputeSummary(list));
    }

    public ExpenseRepository getRepository() {
        return repository;
    }

    public LiveData<List<TransactionEntity>> getAllTransactions() {
        return allTransactions;
    }

    public LiveData<List<TransactionEntity>> getTrashedTransactions() {
        return trashedTransactions;
    }

    public LiveData<List<PayeeRuleEntity>> getPayeeRules() {
        return payeeRules;
    }

    public LiveData<List<CustomLabelEntity>> getCustomLabels() {
        return customLabels;
    }

    public LiveData<Calendar> getSelectedMonth() {
        return selectedMonth;
    }

    public LiveData<List<TransactionEntity>> getMonthlyTransactions() {
        return monthlyTransactions;
    }

    public LiveData<MonthlySummary> getMonthlySummary() {
        return monthlySummary;
    }

    public LiveData<Integer> getPendingActivityFilterId() {
        return pendingActivityFilterId;
    }

    public void requestActivityFilter(int chipId) {
        pendingActivityFilterId.setValue(chipId);
    }

    public void clearPendingActivityFilter() {
        pendingActivityFilterId.setValue(null);
    }

    public LiveData<String> getPendingActivitySearch() {
        return pendingActivitySearch;
    }

    public void requestActivitySearch(@NonNull String query) {
        pendingActivitySearch.setValue(query);
    }

    public void clearPendingActivitySearch() {
        pendingActivitySearch.setValue(null);
    }

    public LiveData<Integer> getInsightsSubTabIndex() {
        return insightsSubTabIndex;
    }

    public void setInsightsSubTabIndex(int index) {
        insightsSubTabIndex.setValue(index);
    }

    public void shiftMonth(int delta) {
        Calendar cur = selectedMonth.getValue();
        Calendar next = cur != null ? (Calendar) cur.clone() : Calendar.getInstance();
        next.add(Calendar.MONTH, delta);
        selectedMonth.setValue(next);
    }

    public void resetToCurrentMonth() {
        Calendar now = Calendar.getInstance();
        now.set(Calendar.DAY_OF_MONTH, 1);
        selectedMonth.setValue(now);
    }

    public boolean isSelectedMonthCurrent() {
        Calendar cal = selectedMonth.getValue();
        if (cal == null) return true;
        Calendar now = Calendar.getInstance();
        return cal.get(Calendar.YEAR) == now.get(Calendar.YEAR)
                && cal.get(Calendar.MONTH) == now.get(Calendar.MONTH);
    }

    public void refreshSummaryForBudgetChange() {
        recomputeSummary(monthlyTransactions.getValue());
    }

    @NonNull
    public String getFormattedSelectedMonth() {
        Calendar cal = selectedMonth.getValue();
        if (cal == null) cal = Calendar.getInstance();
        return new SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.getTime());
    }

    @NonNull
    public String getShortFormattedSelectedMonth() {
        Calendar cal = selectedMonth.getValue();
        if (cal == null) cal = Calendar.getInstance();
        return new SimpleDateFormat("MMM yyyy", Locale.US).format(cal.getTime());
    }

    private void recomputeMonthly() {
        List<TransactionEntity> all = allTransactions.getValue();
        Calendar cal = selectedMonth.getValue();
        if (all == null || cal == null) {
            monthlyTransactions.setValue(new ArrayList<>());
            return;
        }
        int targetYear = cal.get(Calendar.YEAR);
        int targetMonth = cal.get(Calendar.MONTH);

        Calendar itemCal = Calendar.getInstance();
        List<TransactionEntity> filtered = new ArrayList<>();
        for (TransactionEntity tx : all) {
            itemCal.setTimeInMillis(tx.timestampEpochMs);
            if (itemCal.get(Calendar.YEAR) == targetYear && itemCal.get(Calendar.MONTH) == targetMonth) {
                filtered.add(tx);
            }
        }
        monthlyTransactions.setValue(filtered);
    }

    private void recomputeSummary(List<TransactionEntity> list) {
        Calendar cal = selectedMonth.getValue();
        if (cal == null) cal = Calendar.getInstance();
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH);
        List<TransactionEntity> safeList = list != null ? list : new ArrayList<>();
        MonthlySummary summary = MonthlySummaryCalculator.compute(
                safeList,
                repository.getPrefs().getMonthlyBudgetMinor(year, month),
                year,
                month
        );
        monthlySummary.setValue(summary);
    }
}
