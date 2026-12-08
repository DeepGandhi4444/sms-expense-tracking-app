package com.pulseledger.expensetracker.data.repository;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.pulseledger.expensetracker.data.contacts.ContactMatcher;
import com.pulseledger.expensetracker.data.local.CustomLabelDao;
import com.pulseledger.expensetracker.data.local.CustomLabelEntity;
import com.pulseledger.expensetracker.data.local.PayeeRuleDao;
import com.pulseledger.expensetracker.data.local.PayeeRuleEntity;
import com.pulseledger.expensetracker.data.local.PulseDatabase;
import com.pulseledger.expensetracker.data.local.TransactionDao;
import com.pulseledger.expensetracker.data.local.TransactionEntity;
import com.pulseledger.expensetracker.data.prefs.AppPreferences;
import com.pulseledger.expensetracker.domain.classifier.MerchantClassifier;
import com.pulseledger.expensetracker.domain.parser.AlertParserEngine;
import com.pulseledger.expensetracker.domain.parser.ParsedBankAlert;
import com.pulseledger.expensetracker.domain.parser.ParsedBankAlert.AlertRole;
import com.pulseledger.expensetracker.domain.parser.TransactionMergeHelper;
import com.pulseledger.expensetracker.model.ExpenseCategory;
import com.pulseledger.expensetracker.model.PaymentMethod;
import com.pulseledger.expensetracker.model.TransactionSource;
import com.pulseledger.expensetracker.model.TransactionType;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ExpenseRepository {

    private static volatile ExpenseRepository INSTANCE;

    private final Context appContext;
    private final TransactionDao transactionDao;
    private final PayeeRuleDao payeeRuleDao;
    private final CustomLabelDao customLabelDao;
    private final AppPreferences prefs;
    private final ContactMatcher.AndroidContactMatcher contactMatcher;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final MutableLiveData<TransactionEntity> latestAutoCapturedEvent = new MutableLiveData<>();

    private ExpenseRepository(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        PulseDatabase db = PulseDatabase.getInstance(appContext);
        this.transactionDao = db.transactionDao();
        this.payeeRuleDao = db.payeeRuleDao();
        this.customLabelDao = db.customLabelDao();
        this.prefs = new AppPreferences(appContext);
        this.contactMatcher = new ContactMatcher.AndroidContactMatcher(appContext);

        ioExecutor.execute(() -> {
            if (customLabelDao.countSync() == 0) {
                PulseDatabase.seedDefaultLabels(customLabelDao);
            }
            backfillFullSmsMessagesIfPermittedSync();
            repairLegacyAutoCapturedTransactionsSync();
        });
    }

    public static ExpenseRepository getInstance(@NonNull Context context) {
        if (INSTANCE == null) {
            synchronized (ExpenseRepository.class) {
                if (INSTANCE == null) {
                    INSTANCE = new ExpenseRepository(context);
                }
            }
        }
        return INSTANCE;
    }

    public AppPreferences getPrefs() {
        return prefs;
    }

    public ContactMatcher.AndroidContactMatcher getContactMatcher() {
        return contactMatcher;
    }

    public LiveData<List<TransactionEntity>> observeAllTransactions() {
        return transactionDao.observeAll();
    }

    public LiveData<List<TransactionEntity>> observeTrashedTransactions() {
        return transactionDao.observeTrashed();
    }

    public LiveData<List<PayeeRuleEntity>> observePayeeRules() {
        return payeeRuleDao.observeAll();
    }

    public LiveData<List<CustomLabelEntity>> observeCustomLabels() {
        return customLabelDao.observeAll();
    }

    public LiveData<TransactionEntity> getLatestAutoCapturedEvent() {
        return latestAutoCapturedEvent;
    }

    public void addManualTransaction(
            long amountMinor,
            @NonNull TransactionType type,
            @NonNull String payeeName,
            @Nullable ExpenseCategory explicitCategory,
            @Nullable String explicitLabel,
            @NonNull PaymentMethod paymentMethod,
            boolean isFriendOrRelative,
            @NonNull String note,
            boolean rememberPayeeRule
    ) {
        addManualTransaction(
                amountMinor,
                type,
                payeeName,
                explicitCategory,
                explicitLabel,
                paymentMethod,
                isFriendOrRelative,
                note,
                rememberPayeeRule,
                System.currentTimeMillis()
        );
    }

    public void addManualTransaction(
            long amountMinor,
            @NonNull TransactionType type,
            @NonNull String payeeName,
            @Nullable ExpenseCategory explicitCategory,
            @Nullable String explicitLabel,
            @NonNull PaymentMethod paymentMethod,
            boolean isFriendOrRelative,
            @NonNull String note,
            boolean rememberPayeeRule,
            long timestampEpochMs
    ) {
        ioExecutor.execute(() -> {
            long now = timestampEpochMs > 0 ? timestampEpochMs : System.currentTimeMillis();
            String cleanPayee = payeeName.trim().isEmpty()
                    ? (type == TransactionType.CREDIT ? "Manual Income" : "Manual Expense")
                    : payeeName.trim();
            String normalizedKey = MerchantClassifier.normalizePayeeKey(cleanPayee);

            PayeeRuleEntity rule = payeeRuleDao.findByKeySync(normalizedKey);
            ExpenseCategory resolvedCategory;
            String resolvedLabel;
            boolean friendFlag = isFriendOrRelative;
            String displayPayee = cleanPayee;

            if (explicitCategory != null) {
                resolvedCategory = explicitCategory;
                resolvedLabel = (explicitLabel != null && !explicitLabel.trim().isEmpty())
                        ? explicitLabel.trim()
                        : resolvedCategory.defaultIntentLabel;
            } else if (rule != null) {
                displayPayee = rule.customPayeeName;
                resolvedCategory = ExpenseCategory.fromId(rule.categoryId);
                resolvedLabel = rule.intentLabel;
                friendFlag = rule.markAsFriendOrRelative;
            } else if (friendFlag) {
                resolvedCategory = ExpenseCategory.FRIENDS_RELATIVES;
                resolvedLabel = explicitLabel != null ? explicitLabel : "Friends & Family";
            } else {
                String contact = prefs.isContactMatchEnabled()
                        ? contactMatcher.findMatchingContactName(cleanPayee)
                        : null;
                if (contact != null) {
                    displayPayee = contact;
                    friendFlag = true;
                    resolvedCategory = ExpenseCategory.FRIENDS_RELATIVES;
                    resolvedLabel = "Friends & Family";
                } else {
                    resolvedCategory = MerchantClassifier.classify(cleanPayee + " " + note, type);
                    resolvedLabel = (explicitLabel != null && !explicitLabel.trim().isEmpty())
                            ? explicitLabel.trim()
                            : resolvedCategory.defaultIntentLabel;
                }
            }

            TransactionEntity entity = new TransactionEntity();
            entity.amountMinor = amountMinor;
            entity.currencyCode = prefs.getCurrencyCode();
            entity.type = type.name();
            entity.timestampEpochMs = now;
            entity.rawCounterparty = cleanPayee;
            entity.displayPayee = displayPayee;
            entity.categoryId = resolvedCategory.id;
            entity.intentLabel = resolvedLabel;
            entity.paymentMethod = paymentMethod.name();
            entity.source = TransactionSource.MANUAL.name();
            entity.isContactMatched = friendFlag;
            entity.contactName = friendFlag ? displayPayee : null;
            entity.needsReview = false;
            entity.dedupKey = "MANUAL_" + UUID.randomUUID();
            entity.note = note.trim();

            transactionDao.insert(entity);

            if (rememberPayeeRule) {
                upsertRuleInternal(normalizedKey, displayPayee, resolvedCategory, resolvedLabel, friendFlag);
            }
        });
    }

    public boolean ingestAlertSync(
            @NonNull String rawText,
            long timestampMs,
            @NonNull TransactionSource source
    ) {
        ParsedBankAlert parsed = AlertParserEngine.parse(rawText, timestampMs, prefs.getCurrencyCode());
        if (parsed == null) return false;
        return ingestParsedAlertSync(parsed, timestampMs, source);
    }

    private static final class ResolvedClassification {
        final String displayPayee;
        final ExpenseCategory category;
        final String intentLabel;
        final boolean isContactMatched;
        final String contactName;
        final boolean needsReview;

        ResolvedClassification(
                String displayPayee,
                ExpenseCategory category,
                String intentLabel,
                boolean isContactMatched,
                String contactName,
                boolean needsReview
        ) {
            this.displayPayee = displayPayee;
            this.category = category;
            this.intentLabel = intentLabel;
            this.isContactMatched = isContactMatched;
            this.contactName = contactName;
            this.needsReview = needsReview;
        }
    }

    @NonNull
    private ResolvedClassification resolveClassification(@NonNull ParsedBankAlert parsed) {
        String normalizedKey = MerchantClassifier.normalizePayeeKey(parsed.counterparty);
        PayeeRuleEntity rule = payeeRuleDao.findByKeySync(normalizedKey);
        if (rule != null) {
            ExpenseCategory cat = ExpenseCategory.fromId(rule.categoryId);
            return new ResolvedClassification(
                    rule.customPayeeName,
                    cat,
                    rule.intentLabel,
                    rule.markAsFriendOrRelative,
                    rule.markAsFriendOrRelative ? rule.customPayeeName : null,
                    false
            );
        }

        boolean skipContactOverride = TransactionMergeHelper.shouldSkipContactAutoMatch(parsed);
        String matchedContact = (prefs.isContactMatchEnabled() && !skipContactOverride)
                ? contactMatcher.findMatchingContactName(parsed.counterparty)
                : null;
        if (matchedContact != null) {
            return new ResolvedClassification(
                    matchedContact,
                    ExpenseCategory.FRIENDS_RELATIVES,
                    "Friends & Family",
                    true,
                    matchedContact,
                    false
            );
        }

        ExpenseCategory category = MerchantClassifier.classify(parsed);
        return new ResolvedClassification(
                parsed.counterparty,
                category,
                category.defaultIntentLabel,
                false,
                null,
                category == ExpenseCategory.OTHER
        );
    }

    public boolean ingestParsedAlertSync(
            @NonNull ParsedBankAlert parsed,
            long timestampMs,
            @NonNull TransactionSource source
    ) {
        ResolvedClassification resolved = resolveClassification(parsed);

        TransactionEntity entity = new TransactionEntity();
        entity.amountMinor = parsed.amountMinor;
        entity.currencyCode = parsed.currencyCode;
        entity.type = parsed.type.name();
        entity.timestampEpochMs = timestampMs;
        entity.rawCounterparty = parsed.counterparty;
        entity.displayPayee = resolved.displayPayee;
        entity.categoryId = resolved.category.id;
        entity.intentLabel = resolved.intentLabel;
        entity.paymentMethod = parsed.paymentMethod.name();
        entity.source = source.name();
        entity.isContactMatched = resolved.isContactMatched;
        entity.contactName = resolved.contactName;
        entity.needsReview = resolved.needsReview;
        entity.rawAlertSnippet = parsed.rawSnippet;
        entity.fullAlertMessage = parsed.fullMessage;
        entity.alertRole = parsed.alertRole.name();
        entity.isTrashed = false;
        entity.trashedAtEpochMs = 0L;
        entity.dedupKey = parsed.dedupKey;
        entity.note = "";

        long searchWindow = TransactionMergeHelper.MANDATE_WINDOW_MS;
        List<TransactionEntity> nearby = transactionDao.findNearDuplicatesSync(
                entity.type,
                entity.amountMinor,
                entity.currencyCode,
                timestampMs - searchWindow,
                timestampMs + searchWindow
        );
        for (TransactionEntity existing : nearby) {
            TransactionMergeHelper.Decision decision =
                    TransactionMergeHelper.evaluateMerge(existing, parsed, timestampMs);
            if (decision == TransactionMergeHelper.Decision.NO_MERGE) {
                continue;
            }
            if (existing.isTrashed) {
                // Trashed entries remain excluded across syncs until user restores them.
                return false;
            }
            boolean changed = false;
            if (decision == TransactionMergeHelper.Decision.UPGRADE_EXISTING_WITH_INCOMING) {
                String oldMsg = existing.getBestFullAlertText();
                if (!oldMsg.isEmpty() && !oldMsg.equals(entity.fullAlertMessage)) {
                    existing.mergedAlertMessages = TransactionMergeHelper.appendMergedMessage(
                            existing.mergedAlertMessages, oldMsg);
                }
                boolean hasUserRuleOnExisting = payeeRuleDao.findByKeySync(
                        MerchantClassifier.normalizePayeeKey(existing.rawCounterparty)) != null;
                boolean preserveCustomPayee = hasUserRuleOnExisting
                        || (!existing.displayPayee.equalsIgnoreCase(existing.rawCounterparty)
                        && !existing.isContactMatched
                        && !TransactionMergeHelper.isGenericOrBankCounterparty(existing.displayPayee)
                        && !TransactionMergeHelper.isHexOrVpaHash(existing.displayPayee));

                existing.rawCounterparty = entity.rawCounterparty;
                existing.paymentMethod = entity.paymentMethod;
                existing.timestampEpochMs = entity.timestampEpochMs;
                existing.source = entity.source;
                existing.rawAlertSnippet = entity.rawAlertSnippet;
                existing.fullAlertMessage = entity.fullAlertMessage;
                existing.alertRole = entity.alertRole;

                if (!preserveCustomPayee) {
                    existing.displayPayee = entity.displayPayee;
                    existing.categoryId = entity.categoryId;
                    existing.intentLabel = entity.intentLabel;
                    existing.isContactMatched = entity.isContactMatched;
                    existing.contactName = entity.contactName;
                    existing.needsReview = entity.needsReview;
                }
                if (transactionDao.findByDedupKeySync(entity.dedupKey) == null) {
                    existing.dedupKey = entity.dedupKey;
                }
                changed = true;
            } else {
                // SKIP_KEEP_EXISTING: preserve primary transaction, backfill complete SMS or append secondary alert text
                if ((existing.fullAlertMessage == null || existing.fullAlertMessage.trim().isEmpty())
                        && !parsed.fullMessage.isEmpty()
                        && (existing.dedupKey.equals(parsed.dedupKey)
                        || (existing.rawAlertSnippet != null && existing.rawAlertSnippet.equals(parsed.rawSnippet)))) {
                    existing.fullAlertMessage = parsed.fullMessage;
                    changed = true;
                } else if (!parsed.fullMessage.isEmpty()
                        && !existing.getBestFullAlertText().equals(parsed.fullMessage)) {
                    String updatedMerged = TransactionMergeHelper.appendMergedMessage(
                            existing.mergedAlertMessages, parsed.fullMessage);
                    if (updatedMerged != null && !updatedMerged.equals(existing.mergedAlertMessages)) {
                        existing.mergedAlertMessages = updatedMerged;
                        changed = true;
                    }
                }
                // Enrich weak aggregator/generic payee from a merchant confirmation if needed
                if (TransactionMergeHelper.isGenericOrGatewayCounterparty(existing.displayPayee)
                        && !TransactionMergeHelper.isGenericOrBankCounterparty(entity.displayPayee)
                        && !TransactionMergeHelper.isHexOrVpaHash(entity.displayPayee)) {
                    existing.displayPayee = entity.displayPayee;
                    existing.categoryId = entity.categoryId;
                    existing.intentLabel = entity.intentLabel;
                    existing.needsReview = entity.needsReview;
                    changed = true;
                }
            }
            if (changed) {
                transactionDao.update(existing);
                PulseDatabase.getInstance(appContext).getInvalidationTracker().refreshVersionsAsync();
            }
            return false;
        }

        long insertedId = transactionDao.insert(entity);
        if (insertedId != -1L) {
            entity.id = insertedId;
            PulseDatabase.getInstance(appContext).getInvalidationTracker().refreshVersionsAsync();
            if (source == TransactionSource.SMS_AUTO
                    || source == TransactionSource.NOTIFICATION_AUTO
                    || source == TransactionSource.SIMULATED) {
                latestAutoCapturedEvent.postValue(entity);
            }
            return true;
        }
        return false;
    }

    /**
     * Backfills complete untruncated SMS text for previously truncated alerts when READ_SMS is granted.
     */
    private void backfillFullSmsMessagesIfPermittedSync() {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        List<TransactionEntity> allAuto = transactionDao.getAutoTransactionsSync();
        if (allAuto == null || allAuto.isEmpty()) {
            return;
        }
        List<TransactionEntity> missingFull = new java.util.ArrayList<>();
        long earliestTs = Long.MAX_VALUE;
        for (TransactionEntity tx : allAuto) {
            if (TransactionSource.SMS_AUTO.name().equals(tx.source)
                    && (tx.fullAlertMessage == null || tx.fullAlertMessage.trim().isEmpty())
                    && tx.rawAlertSnippet != null && !tx.rawAlertSnippet.trim().isEmpty()) {
                missingFull.add(tx);
                if (tx.timestampEpochMs < earliestTs) {
                    earliestTs = tx.timestampEpochMs;
                }
            }
        }
        if (missingFull.isEmpty()) {
            return;
        }

        boolean anyUpdated = false;
        try (Cursor cursor = appContext.getContentResolver().query(
                Uri.parse("content://sms/inbox"),
                new String[]{"body", "date"},
                "date >= ?",
                new String[]{Long.toString(Math.max(0L, earliestTs - 120_000L))},
                "date DESC"
        )) {
            if (cursor != null) {
                int bodyIdx = cursor.getColumnIndex("body");
                int dateIdx = cursor.getColumnIndex("date");
                while (cursor.moveToNext() && !missingFull.isEmpty()) {
                    String body = bodyIdx >= 0 ? cursor.getString(bodyIdx) : null;
                    if (body == null || body.trim().isEmpty()) continue;
                    long smsDate = dateIdx >= 0 ? cursor.getLong(dateIdx) : 0L;
                    String normalizedBody = body.replace('\n', ' ').replaceAll("\\s+", " ").trim();

                    for (int i = 0; i < missingFull.size(); i++) {
                        TransactionEntity tx = missingFull.get(i);
                        String snip = tx.rawAlertSnippet != null ? tx.rawAlertSnippet : "";
                        String prefix = snip.endsWith("...") && snip.length() > 30
                                ? snip.substring(0, snip.length() - 3)
                                : snip;
                        if (Math.abs(smsDate - tx.timestampEpochMs) <= 120_000L
                                && !prefix.isEmpty()
                                && normalizedBody.startsWith(prefix)) {
                            tx.fullAlertMessage = body.trim();
                            transactionDao.update(tx);
                            missingFull.remove(i);
                            anyUpdated = true;
                            break;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (anyUpdated) {
            PulseDatabase.getInstance(appContext).getInvalidationTracker().refreshVersionsAsync();
        }
    }

    /**
     * Re-evaluates saved auto-captured alerts using the context-aware parser and merges
     * bank/merchant confirmations and E-Mandate/actual-deduction duplicates automatically.
     */
    private void repairLegacyAutoCapturedTransactionsSync() {
        List<TransactionEntity> autoRows = transactionDao.getAutoTransactionsSync();
        if (autoRows == null || autoRows.isEmpty()) {
            return;
        }
        boolean anyChanged = false;
        for (TransactionEntity tx : autoRows) {
            String sourceText = tx.getBestFullAlertText();
            if (sourceText.isEmpty()) {
                continue;
            }
            ParsedBankAlert reparsed = AlertParserEngine.parse(
                    sourceText,
                    tx.timestampEpochMs,
                    tx.currencyCode
            );
            if (reparsed == null) {
                continue;
            }

            boolean counterpartyChanged = !reparsed.counterparty.equalsIgnoreCase(tx.rawCounterparty);
            boolean dedupChanged = !reparsed.dedupKey.equals(tx.dedupKey);
            boolean roleChanged = !reparsed.alertRole.name().equals(tx.alertRole);
            boolean falseMerchantContact = tx.isContactMatched
                    && MerchantClassifier.isKnownMerchantName(reparsed.counterparty);
            boolean falseSalaryContact = tx.isContactMatched
                    && reparsed.type == TransactionType.CREDIT
                    && MerchantClassifier.isSalaryOrBusinessCredit(
                    sourceText, reparsed.counterparty, reparsed.transferRail);
            boolean hasRule = payeeRuleDao.findByKeySync(
                    MerchantClassifier.normalizePayeeKey(reparsed.counterparty)) != null
                    || payeeRuleDao.findByKeySync(MerchantClassifier.normalizePayeeKey(tx.rawCounterparty)) != null;
            boolean falseSubstringContact = tx.isContactMatched
                    && !hasRule
                    && tx.contactName != null
                    && ContactMatcher.wasLegacySubstringOnlyMatch(reparsed.counterparty, tx.contactName);

            if (!counterpartyChanged && !dedupChanged && !roleChanged
                    && !falseMerchantContact && !falseSalaryContact && !falseSubstringContact) {
                continue;
            }

            TransactionEntity existingBetter = dedupChanged
                    ? transactionDao.findByDedupKeySync(reparsed.dedupKey)
                    : null;
            if (existingBetter != null && existingBetter.id != tx.id) {
                if (TransactionMergeHelper.isGenericOrBankCounterparty(tx.rawCounterparty)
                        || falseMerchantContact
                        || falseSalaryContact
                        || falseSubstringContact) {
                    if (!existingBetter.isTrashed && !sourceText.equals(existingBetter.getBestFullAlertText())) {
                        existingBetter.mergedAlertMessages = TransactionMergeHelper.appendMergedMessage(
                                existingBetter.mergedAlertMessages, sourceText);
                        transactionDao.update(existingBetter);
                    }
                    transactionDao.deleteById(tx.id);
                    anyChanged = true;
                }
                continue;
            }

            if (hasRule && !falseMerchantContact && !falseSalaryContact) {
                tx.alertRole = reparsed.alertRole.name();
                transactionDao.update(tx);
                anyChanged = true;
                continue;
            }

            boolean preserveCustomEdit = !tx.displayPayee.equalsIgnoreCase(tx.rawCounterparty)
                    && !tx.isContactMatched
                    && !TransactionMergeHelper.isGenericOrBankCounterparty(tx.displayPayee);

            tx.rawCounterparty = reparsed.counterparty;
            tx.paymentMethod = reparsed.paymentMethod.name();
            tx.alertRole = reparsed.alertRole.name();
            if (!preserveCustomEdit
                    || TransactionMergeHelper.isGenericOrBankCounterparty(tx.displayPayee)
                    || falseMerchantContact
                    || falseSalaryContact
                    || falseSubstringContact) {
                ResolvedClassification resolved = resolveClassification(reparsed);
                tx.displayPayee = resolved.displayPayee;
                tx.categoryId = resolved.category.id;
                tx.intentLabel = resolved.intentLabel;
                tx.isContactMatched = resolved.isContactMatched;
                tx.contactName = resolved.contactName;
                tx.needsReview = resolved.needsReview;
            }
            if (existingBetter == null) {
                tx.dedupKey = reparsed.dedupKey;
            }
            transactionDao.update(tx);
            anyChanged = true;
        }

        // Second pass: collapse existing cross-sender duplicates (Mandate<->Actual & Bank<->Merchant)
        List<TransactionEntity> refreshed = transactionDao.getAutoTransactionsSync();
        if (refreshed != null && refreshed.size() > 1) {
            java.util.Set<Long> removedIds = new java.util.HashSet<>();
            for (int i = 0; i < refreshed.size(); i++) {
                TransactionEntity primary = refreshed.get(i);
                if (removedIds.contains(primary.id)) continue;
                String msgA = primary.getBestFullAlertText();
                if (msgA.isEmpty()) continue;

                for (int j = i + 1; j < refreshed.size(); j++) {
                    TransactionEntity candidate = refreshed.get(j);
                    if (removedIds.contains(candidate.id)) continue;
                    String msgB = candidate.getBestFullAlertText();
                    if (msgB.isEmpty()) continue;
                    ParsedBankAlert parsedB = AlertParserEngine.parse(
                            msgB, candidate.timestampEpochMs, candidate.currencyCode);
                    if (parsedB == null) continue;

                    TransactionMergeHelper.Decision d =
                            TransactionMergeHelper.evaluateMerge(primary, parsedB, candidate.timestampEpochMs);
                    if (d == TransactionMergeHelper.Decision.SKIP_KEEP_EXISTING) {
                        primary.mergedAlertMessages = TransactionMergeHelper.appendMergedMessage(
                                primary.mergedAlertMessages, msgB);
                        transactionDao.update(primary);
                        transactionDao.deleteById(candidate.id);
                        removedIds.add(candidate.id);
                        anyChanged = true;
                    } else if (d == TransactionMergeHelper.Decision.UPGRADE_EXISTING_WITH_INCOMING) {
                        candidate.mergedAlertMessages = TransactionMergeHelper.appendMergedMessage(
                                candidate.mergedAlertMessages, msgA);
                        transactionDao.update(candidate);
                        transactionDao.deleteById(primary.id);
                        removedIds.add(primary.id);
                        anyChanged = true;
                        break;
                    }
                }
            }
        }

        if (anyChanged) {
            PulseDatabase.getInstance(appContext).getInvalidationTracker().refreshVersionsAsync();
        }
    }

    public void simulateBankAlert(@NonNull String messageText, @Nullable Runnable onDone) {
        ioExecutor.execute(() -> {
            ingestAlertSync(messageText, System.currentTimeMillis(), TransactionSource.SIMULATED);
            if (onDone != null) onDone.run();
        });
    }

    public void updateTransactionAndSaveRule(
            long transactionId,
            @NonNull String newPayeeName,
            @NonNull ExpenseCategory category,
            @NonNull String intentLabel,
            boolean isFriendOrRelative,
            boolean rememberRule,
            boolean applyToPast
    ) {
        updateTransactionDetails(
                transactionId,
                null,
                null,
                null,
                newPayeeName,
                category,
                intentLabel,
                null,
                isFriendOrRelative,
                null,
                rememberRule,
                applyToPast
        );
    }

    public void updateTransactionDetails(
            long transactionId,
            @Nullable Long amountMinor,
            @Nullable TransactionType type,
            @Nullable Long timestampEpochMs,
            @NonNull String newPayeeName,
            @NonNull ExpenseCategory category,
            @NonNull String intentLabel,
            @Nullable PaymentMethod paymentMethod,
            boolean isFriendOrRelative,
            @Nullable String note,
            boolean rememberRule,
            boolean applyToPast
    ) {
        ioExecutor.execute(() -> {
            TransactionEntity tx = transactionDao.getByIdSync(transactionId);
            if (tx == null) return;

            String cleanPayee = newPayeeName.trim().isEmpty() ? tx.displayPayee : newPayeeName.trim();
            String oldRawKey = MerchantClassifier.normalizePayeeKey(tx.rawCounterparty);
            String oldDisplayKey = MerchantClassifier.normalizePayeeKey(tx.displayPayee);
            String newKey = MerchantClassifier.normalizePayeeKey(cleanPayee);

            if (amountMinor != null && amountMinor > 0L) {
                tx.amountMinor = amountMinor;
            }
            if (type != null) {
                tx.type = type.name();
            }
            if (timestampEpochMs != null && timestampEpochMs > 0L) {
                tx.timestampEpochMs = timestampEpochMs;
            }
            if (paymentMethod != null) {
                tx.paymentMethod = paymentMethod.name();
            }
            if (note != null) {
                tx.note = note.trim();
            }

            tx.displayPayee = cleanPayee;
            tx.categoryId = category.id;
            tx.intentLabel = intentLabel.trim().isEmpty() ? category.defaultIntentLabel : intentLabel.trim();
            tx.isContactMatched = isFriendOrRelative || category == ExpenseCategory.FRIENDS_RELATIVES;
            tx.contactName = tx.isContactMatched ? cleanPayee : null;
            tx.needsReview = false;
            transactionDao.update(tx);

            ensureLabelExistsInternal(tx.intentLabel);

            if (rememberRule) {
                upsertRuleInternal(oldRawKey, cleanPayee, category, tx.intentLabel, tx.isContactMatched);
                if (!newKey.equals(oldRawKey)) {
                    upsertRuleInternal(newKey, cleanPayee, category, tx.intentLabel, tx.isContactMatched);
                }
            }

            if (applyToPast) {
                List<TransactionEntity> all = transactionDao.getAllSync();
                for (TransactionEntity candidate : all) {
                    if (candidate.id == tx.id) continue;
                    String candRawKey = MerchantClassifier.normalizePayeeKey(candidate.rawCounterparty);
                    String candDisplayKey = MerchantClassifier.normalizePayeeKey(candidate.displayPayee);
                    if (candRawKey.equals(oldRawKey) || candDisplayKey.equals(oldDisplayKey) || candRawKey.equals(newKey)) {
                        candidate.displayPayee = cleanPayee;
                        candidate.categoryId = category.id;
                        candidate.intentLabel = tx.intentLabel;
                        candidate.isContactMatched = tx.isContactMatched;
                        candidate.contactName = tx.contactName;
                        candidate.needsReview = false;
                        transactionDao.update(candidate);
                    }
                }
            }
        });
    }

    public void deleteTransaction(long id) {
        moveTransactionToTrash(id);
    }

    public void moveTransactionToTrash(long id) {
        ioExecutor.execute(() -> {
            transactionDao.moveToTrash(id, System.currentTimeMillis());
            PulseDatabase.getInstance(appContext).getInvalidationTracker().refreshVersionsAsync();
        });
    }

    public void restoreTransactionFromTrash(long id) {
        ioExecutor.execute(() -> {
            transactionDao.restoreFromTrash(id);
            PulseDatabase.getInstance(appContext).getInvalidationTracker().refreshVersionsAsync();
        });
    }

    public void permanentlyDeleteTransaction(long id) {
        ioExecutor.execute(() -> {
            transactionDao.deleteById(id);
            PulseDatabase.getInstance(appContext).getInvalidationTracker().refreshVersionsAsync();
        });
    }

    public void emptyTrash() {
        ioExecutor.execute(() -> {
            transactionDao.deleteTrashed();
            PulseDatabase.getInstance(appContext).getInvalidationTracker().refreshVersionsAsync();
        });
    }

    public void deletePayeeRule(@NonNull String normalizedKey) {
        ioExecutor.execute(() -> payeeRuleDao.deleteByKey(normalizedKey));
    }

    public void createCustomLabel(@NonNull String name, @NonNull String colorHex) {
        ioExecutor.execute(() -> {
            CustomLabelEntity label = new CustomLabelEntity();
            label.name = name.trim();
            label.colorHex = colorHex;
            label.isSystemDefault = false;
            customLabelDao.insert(label);
        });
    }

    public void scanRecentSmsInbox(@Nullable java.util.function.IntConsumer onImportedCount) {
        ioExecutor.execute(() -> {
            long thirtyDaysAgo = System.currentTimeMillis() - (30L * 24L * 3600L * 1000L);
            int imported = importSmsSinceInternal(thirtyDaysAgo);
            if (onImportedCount != null) {
                onImportedCount.accept(imported);
            }
        });
    }

    /**
     * Non-destructively scans bank SMS from the 1st of the current month, preserving manual edits & rules.
     */
    public void syncCurrentMonthSmsKeepExisting(@Nullable java.util.function.IntConsumer onImportedCount) {
        ioExecutor.execute(() -> {
            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.set(java.util.Calendar.DAY_OF_MONTH, 1);
            cal.set(java.util.Calendar.HOUR_OF_DAY, 0);
            cal.set(java.util.Calendar.MINUTE, 0);
            cal.set(java.util.Calendar.SECOND, 0);
            cal.set(java.util.Calendar.MILLISECOND, 0);

            int imported = importSmsSinceInternal(cal.getTimeInMillis());
            if (onImportedCount != null) {
                onImportedCount.accept(imported);
            }
        });
    }

    /**
     * Clears active transactions and payee rules (preserving Trash so trashed items are not
     * re-imported on sync), then reads every bank SMS from the start of the current month.
     */
    public void resetAndSyncCurrentMonthSms(@Nullable java.util.function.IntConsumer onImportedCount) {
        ioExecutor.execute(() -> {
            transactionDao.deleteNonTrashed();
            payeeRuleDao.deleteAll();

            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.set(java.util.Calendar.DAY_OF_MONTH, 1);
            cal.set(java.util.Calendar.HOUR_OF_DAY, 0);
            cal.set(java.util.Calendar.MINUTE, 0);
            cal.set(java.util.Calendar.SECOND, 0);
            cal.set(java.util.Calendar.MILLISECOND, 0);

            int imported = importSmsSinceInternal(cal.getTimeInMillis());
            if (onImportedCount != null) {
                onImportedCount.accept(imported);
            }
        });
    }

    private int importSmsSinceInternal(long sinceEpochMs) {
        int imported = 0;
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            return 0;
        }
        try (Cursor cursor = appContext.getContentResolver().query(
                Uri.parse("content://sms/inbox"),
                new String[]{"address", "body", "date"},
                "date >= ?",
                new String[]{Long.toString(sinceEpochMs)},
                "date DESC"
        )) {
            if (cursor != null) {
                int addrIdx = cursor.getColumnIndex("address");
                int bodyIdx = cursor.getColumnIndex("body");
                int dateIdx = cursor.getColumnIndex("date");
                while (cursor.moveToNext()) {
                    String address = addrIdx >= 0 ? cursor.getString(addrIdx) : null;
                    if (prefs.isIgnorePersonalSmsEnabled()
                            && !AlertParserEngine.isLikelyBankSender(address)) {
                        continue;
                    }
                    String body = bodyIdx >= 0 ? cursor.getString(bodyIdx) : null;
                    long date = dateIdx >= 0 ? cursor.getLong(dateIdx) : System.currentTimeMillis();
                    if (body != null && ingestAlertSync(body, date, TransactionSource.SMS_AUTO)) {
                        imported++;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return imported;
    }

    public void clearAllData() {
        ioExecutor.execute(() -> {
            transactionDao.deleteAll();
            payeeRuleDao.deleteAll();
        });
    }

    public void loadDemoDataNow() {
        ioExecutor.execute(this::seedDemoDataInternal);
    }

    private void ensureLabelExistsInternal(@NonNull String name) {
        CustomLabelEntity label = new CustomLabelEntity();
        label.name = name;
        label.colorHex = "#2563EB";
        label.isSystemDefault = false;
        customLabelDao.insert(label);
    }

    private void upsertRuleInternal(
            @NonNull String normalizedKey,
            @NonNull String customPayeeName,
            @NonNull ExpenseCategory category,
            @NonNull String intentLabel,
            boolean isFriend
    ) {
        if (normalizedKey.isEmpty() || "unknown".equals(normalizedKey)) return;
        PayeeRuleEntity rule = new PayeeRuleEntity();
        rule.normalizedPayeeKey = normalizedKey;
        rule.customPayeeName = customPayeeName;
        rule.categoryId = category.id;
        rule.intentLabel = intentLabel;
        rule.markAsFriendOrRelative = isFriend;
        rule.updatedAtMs = System.currentTimeMillis();
        payeeRuleDao.upsert(rule);
    }

    private void seedDemoDataInternal() {
        long now = System.currentTimeMillis();
        long dayMs = 24L * 3600L * 1000L;

        insertSeed("Salary Credit - TechCorp", 6800000L, TransactionType.CREDIT,
                ExpenseCategory.SALARY_INCOME, "Earning", PaymentMethod.BANK_TRANSFER,
                TransactionSource.SMS_AUTO, false, false, now - 14 * dayMs, "NEFT Salary credited");

        insertSeed("Zerodha Coin SIP", 1200000L, TransactionType.DEBIT,
                ExpenseCategory.INVESTMENT, "Investment", PaymentMethod.UPI,
                TransactionSource.NOTIFICATION_AUTO, false, false, now - 10 * dayMs, "Monthly Nifty 50 SIP");

        insertSeed("Blinkit Groceries", 184500L, TransactionType.DEBIT,
                ExpenseCategory.GROCERIES, "Essential", PaymentMethod.UPI,
                TransactionSource.SMS_AUTO, false, false, now - 7 * dayMs, "Weekly fruits & staples");

        insertSeed("Airtel Fiber & Postpaid", 149900L, TransactionType.DEBIT,
                ExpenseCategory.BILLS_UTILITIES, "Bills & Fixed", PaymentMethod.UPI,
                TransactionSource.SMS_AUTO, false, false, now - 6 * dayMs, "Monthly broadband");

        insertSeed("Rahul Sharma", 250000L, TransactionType.DEBIT,
                ExpenseCategory.FRIENDS_RELATIVES, "Friends & Family", PaymentMethod.UPI,
                TransactionSource.NOTIFICATION_AUTO, true, false, now - 5 * dayMs, "Dinner split");

        insertSeed("Priya Verma", 125000L, TransactionType.CREDIT,
                ExpenseCategory.FRIENDS_RELATIVES, "Friends & Family", PaymentMethod.UPI,
                TransactionSource.NOTIFICATION_AUTO, true, false, now - 3 * dayMs, "Movie tickets payback");

        insertSeed("Swiggy", 64000L, TransactionType.DEBIT,
                ExpenseCategory.FOOD_DINING, "Casual Spending", PaymentMethod.UPI,
                TransactionSource.SMS_AUTO, false, false, now - 2 * dayMs, "Evening dinner order");

        insertSeed("Uber India", 38500L, TransactionType.DEBIT,
                ExpenseCategory.TRANSPORT, "Essential", PaymentMethod.UPI,
                TransactionSource.NOTIFICATION_AUTO, false, false, now - dayMs, "Airport cab");

        insertSeed("Local Bakery Point", 42000L, TransactionType.DEBIT,
                ExpenseCategory.OTHER, "Casual Spending", PaymentMethod.UPI,
                TransactionSource.SMS_AUTO, false, true, now - 3600_000L, "Tap to assign payee rule");
    }

    private void insertSeed(
            String payee,
            long amountMinor,
            TransactionType type,
            ExpenseCategory category,
            String label,
            PaymentMethod method,
            TransactionSource source,
            boolean isFriend,
            boolean needsReview,
            long ts,
            String note
    ) {
        TransactionEntity e = new TransactionEntity();
        e.amountMinor = amountMinor;
        e.currencyCode = prefs.getCurrencyCode();
        e.type = type.name();
        e.timestampEpochMs = ts;
        e.rawCounterparty = payee;
        e.displayPayee = payee;
        e.categoryId = category.id;
        e.intentLabel = label;
        e.paymentMethod = method.name();
        e.source = source.name();
        e.isContactMatched = isFriend;
        e.contactName = isFriend ? payee : null;
        e.needsReview = needsReview;
        e.dedupKey = "SEED_" + payee.hashCode() + "_" + ts;
        e.note = note;
        transactionDao.insert(e);
    }
}
