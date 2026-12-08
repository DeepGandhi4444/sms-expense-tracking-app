package com.pulseledger.expensetracker.data.contacts;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.ContactsContract;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Matches transaction counterparties against phone contacts to detect Friends & Relatives.
 */
public interface ContactMatcher {

    final class ContactEntry {
        @NonNull
        public final String name;
        @Nullable
        public final String phoneNumber;

        public ContactEntry(@NonNull String name, @Nullable String phoneNumber) {
            this.name = name;
            this.phoneNumber = phoneNumber;
        }
    }

    @Nullable
    String findMatchingContactName(@NonNull String counterpartyOrPhone);

    @NonNull
    List<String> listAllContactNames();

    @NonNull
    default List<ContactEntry> listAllContacts() {
        List<String> names = listAllContactNames();
        List<ContactEntry> entries = new ArrayList<>(names.size());
        for (String name : names) {
            entries.add(new ContactEntry(name, null));
        }
        return entries;
    }

    /**
     * Pure matching logic usable both by AndroidContactMatcher and JVM unit tests.
     */
    @Nullable
    static String matchContactFromDirectory(
            @NonNull String counterpartyOrPhone,
            @NonNull List<ContactEntry> contacts,
            @NonNull Map<String, String> last10DigitIndex
    ) {
        String raw = counterpartyOrPhone.trim();
        if (raw.length() < 3) {
            return null;
        }

        String lowerRaw = raw.toLowerCase(Locale.US);
        if (lowerRaw.equals("cash withdrawal") || lowerRaw.equals("cash deposit")
                || lowerRaw.equals("bank credit") || lowerRaw.equals("merchant payment")) {
            return null;
        }

        // Priority A: Match 10-digit mobile numbers embedded directly or inside a UPI ID (e.g. 9876543210@ybl)
        String handleOrText = raw.contains("@") ? raw.substring(0, raw.indexOf('@')) : raw;
        String digits = handleOrText.replaceAll("[^0-9]", "");
        if (digits.length() >= 10 && digits.length() <= 13) {
            String last10 = digits.substring(digits.length() - 10);
            String phoneMatch = last10DigitIndex.get(last10);
            if (phoneMatch != null) {
                return phoneMatch;
            }
        }

        // Priority B: Whole-word / token matching on normalized names (never mid-word substring,
        // so contacts like "Deep" cannot falsely match "Pradeep" in "Aum Pradeep Patel").
        String normalizedNeedle = normalizeContactText(handleOrText);
        if (normalizedNeedle.length() < 3) {
            return null;
        }
        List<String> needleTokens = tokenizeContactWords(normalizedNeedle);
        if (needleTokens.isEmpty()) {
            return null;
        }

        String bestMatch = null;
        int bestScore = -1;

        for (ContactEntry entry : contacts) {
            String normalizedContact = normalizeContactText(entry.name);
            if (normalizedContact.length() < 3) {
                continue;
            }
            if (normalizedContact.equals(normalizedNeedle)) {
                return entry.name;
            }
            List<String> contactTokens = tokenizeContactWords(normalizedContact);
            if (contactTokens.isEmpty()) {
                continue;
            }
            if (contactTokens.equals(needleTokens)) {
                return entry.name;
            }

            int score = scoreMultiWordTokenMatch(needleTokens, contactTokens);
            if (score > bestScore) {
                bestScore = score;
                bestMatch = entry.name;
            }
        }
        return bestMatch;
    }

    /**
     * Detects legacy false-positive matches produced solely by raw character substring containment
     * without a valid whole-word / token match (e.g. "Deep" matched inside "Aum Pradeep Patel").
     */
    static boolean wasLegacySubstringOnlyMatch(@Nullable String counterparty, @Nullable String candidateContactName) {
        if (counterparty == null || candidateContactName == null) {
            return false;
        }
        String handleOrText = counterparty.contains("@")
                ? counterparty.substring(0, counterparty.indexOf('@'))
                : counterparty;
        String needle = normalizeContactText(handleOrText);
        String contact = normalizeContactText(candidateContactName);
        if (needle.length() < 4 || contact.length() < 4) {
            return false;
        }
        if (needle.equals(contact)) {
            return false;
        }
        List<String> needleTokens = tokenizeContactWords(needle);
        List<String> contactTokens = tokenizeContactWords(contact);
        if (contactTokens.equals(needleTokens) || scoreMultiWordTokenMatch(needleTokens, contactTokens) > 0) {
            return false;
        }
        return needle.contains(contact) || contact.contains(needle);
    }

    @NonNull
    private static String normalizeContactText(@NonNull String raw) {
        return raw.replace('.', ' ')
                .replace('_', ' ')
                .replace('-', ' ')
                .replace('/', ' ')
                .toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    @NonNull
    private static List<String> tokenizeContactWords(@NonNull String normalized) {
        if (normalized.isEmpty()) {
            return Collections.emptyList();
        }
        String[] parts = normalized.split("\\s+");
        List<String> tokens = new ArrayList<>(parts.length);
        for (String p : parts) {
            if (!p.isEmpty()) {
                tokens.add(p);
            }
        }
        return tokens;
    }

    private static boolean isGenericContactNoiseWord(@NonNull String word) {
        return word.equals("bank") || word.equals("hdfc") || word.equals("icici")
                || word.equals("sbi") || word.equals("axis") || word.equals("kotak")
                || word.equals("idfc") || word.equals("india") || word.equals("pvt")
                || word.equals("ltd") || word.equals("llp") || word.equals("inc")
                || word.equals("payments") || word.equals("payment") || word.equals("pay")
                || word.equals("services") || word.equals("solutions") || word.equals("fund")
                || word.equals("mutual") || word.equals("store") || word.equals("mart")
                || word.equals("shop") || word.equals("traders") || word.equals("enterprises")
                || word.equals("airtel") || word.equals("jio") || word.equals("office")
                || word.equals("home") || word.equals("work");
    }

    private static boolean containsAllWordsInOrder(@NonNull List<String> longer, @NonNull List<String> shorter) {
        int j = 0;
        for (String token : longer) {
            if (j < shorter.size() && token.equals(shorter.get(j))) {
                j++;
            }
        }
        return j == shorter.size();
    }

    private static int scoreMultiWordTokenMatch(@NonNull List<String> needleTokens, @NonNull List<String> contactTokens) {
        if (needleTokens.size() < 2 || contactTokens.size() < 2) {
            return -1;
        }
        Set<String> contactSet = new HashSet<>(contactTokens);
        Set<String> sharedMeaningful = new HashSet<>();
        int totalSharedChars = 0;
        for (String token : needleTokens) {
            if (token.length() < 2 || isGenericContactNoiseWord(token)) {
                continue;
            }
            if (contactSet.contains(token) && sharedMeaningful.add(token)) {
                totalSharedChars += token.length();
            }
        }

        if (sharedMeaningful.size() < 2 || totalSharedChars < 6) {
            return -1;
        }

        boolean firstWordEqual = contactTokens.get(0).equals(needleTokens.get(0));
        List<String> longer = needleTokens.size() >= contactTokens.size() ? needleTokens : contactTokens;
        List<String> shorter = needleTokens.size() < contactTokens.size() ? needleTokens : contactTokens;
        boolean orderedContainment = containsAllWordsInOrder(longer, shorter);
        int minSize = Math.min(needleTokens.size(), contactTokens.size());

        // Require ordered multi-word containment, identical first word, or all words of shorter name present.
        if (!orderedContainment && !firstWordEqual && sharedMeaningful.size() < minSize) {
            return -1;
        }

        int score = 600 + (sharedMeaningful.size() * 40) + totalSharedChars;
        if (orderedContainment) score += 160;
        if (firstWordEqual) score += 80;
        score -= Math.abs(needleTokens.size() - contactTokens.size()) * 5;
        return score;
    }

    class AndroidContactMatcher implements ContactMatcher {
        private final Context appContext;
        private volatile List<ContactEntry> cachedEntries = null;
        private volatile Map<String, String> cachedPhoneIndex = Collections.emptyMap();

        public AndroidContactMatcher(@NonNull Context context) {
            this.appContext = context.getApplicationContext();
        }

        public boolean hasPermission() {
            return ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_CONTACTS)
                    == PackageManager.PERMISSION_GRANTED;
        }

        public void invalidateCache() {
            cachedEntries = null;
            cachedPhoneIndex = Collections.emptyMap();
        }

        @Override
        @Nullable
        public String findMatchingContactName(@NonNull String counterpartyOrPhone) {
            if (!hasPermission()) return null;
            List<ContactEntry> contacts = listAllContacts();
            return matchContactFromDirectory(counterpartyOrPhone, contacts, cachedPhoneIndex);
        }

        @Override
        @NonNull
        public List<String> listAllContactNames() {
            List<ContactEntry> entries = listAllContacts();
            List<String> names = new ArrayList<>(entries.size());
            for (ContactEntry entry : entries) {
                names.add(entry.name);
            }
            return names;
        }

        @Override
        @NonNull
        public List<ContactEntry> listAllContacts() {
            if (!hasPermission()) return Collections.emptyList();
            if (cachedEntries != null) return cachedEntries;

            Map<String, ContactEntry> byNameLower = new LinkedHashMap<>();
            Map<String, String> phoneIndex = new HashMap<>();
            ContentResolver resolver = appContext.getContentResolver();

            try (Cursor phoneCursor = resolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                            ContactsContract.CommonDataKinds.Phone.NUMBER
                    },
                    null,
                    null,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY + " ASC"
            )) {
                if (phoneCursor != null) {
                    int nameIdx = phoneCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY);
                    int numIdx = phoneCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER);
                    while (phoneCursor.moveToNext()) {
                        String name = nameIdx >= 0 ? phoneCursor.getString(nameIdx) : null;
                        if (name == null || name.trim().isEmpty()) {
                            continue;
                        }
                        String trimmedName = name.trim();
                        String key = trimmedName.toLowerCase(Locale.US);
                        String rawPhone = numIdx >= 0 ? phoneCursor.getString(numIdx) : null;
                        String cleanPhone = rawPhone != null && !rawPhone.trim().isEmpty() ? rawPhone.trim() : null;

                        if (cleanPhone != null) {
                            String digits = cleanPhone.replaceAll("[^0-9]", "");
                            if (digits.length() >= 10) {
                                String last10 = digits.substring(digits.length() - 10);
                                phoneIndex.putIfAbsent(last10, trimmedName);
                            }
                        }

                        ContactEntry existing = byNameLower.get(key);
                        if (existing == null || (existing.phoneNumber == null && cleanPhone != null)) {
                            byNameLower.put(key, new ContactEntry(trimmedName, cleanPhone));
                        }
                    }
                }
            } catch (Exception ignored) {
            }

            try (Cursor contactsCursor = resolver.query(
                    ContactsContract.Contacts.CONTENT_URI,
                    new String[]{ContactsContract.Contacts.DISPLAY_NAME_PRIMARY},
                    null,
                    null,
                    ContactsContract.Contacts.DISPLAY_NAME_PRIMARY + " ASC"
            )) {
                if (contactsCursor != null) {
                    int idx = contactsCursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY);
                    while (contactsCursor.moveToNext()) {
                        if (idx >= 0) {
                            String name = contactsCursor.getString(idx);
                            if (name != null && !name.trim().isEmpty()) {
                                String trimmed = name.trim();
                                byNameLower.putIfAbsent(trimmed.toLowerCase(Locale.US), new ContactEntry(trimmed, null));
                            }
                        }
                    }
                }
            } catch (Exception ignored) {
            }

            List<ContactEntry> result = new ArrayList<>(byNameLower.values());
            Collections.sort(result, (a, b) -> a.name.compareToIgnoreCase(b.name));
            cachedPhoneIndex = phoneIndex;
            cachedEntries = Collections.unmodifiableList(result);
            return cachedEntries;
        }
    }
}
