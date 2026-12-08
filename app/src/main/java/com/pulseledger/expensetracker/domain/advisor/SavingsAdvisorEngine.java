package com.pulseledger.expensetracker.domain.advisor;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.pulseledger.expensetracker.domain.report.MonthlySummary;
import com.pulseledger.expensetracker.util.CurrencyFormatter;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates personalized, shame-free financial saving plans via Gemini API when configured,
 * or via an on-device behavioral heuristic analyzer when offline / unconfigured.
 */
public final class SavingsAdvisorEngine {

    private static final String GEMINI_ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=";

    private SavingsAdvisorEngine() {}

    @NonNull
    public static SavingsPlanResult generatePlan(
            @NonNull MonthlySummary summary,
            long savingsGoalMinor,
            @NonNull String userRequirement,
            @NonNull String currencyCode,
            @Nullable String geminiApiKey
    ) {
        if (geminiApiKey != null && !geminiApiKey.trim().isEmpty()) {
            SavingsPlanResult remote = tryGeminiPlan(summary, savingsGoalMinor, userRequirement, currencyCode, geminiApiKey.trim());
            if (remote != null) {
                return remote;
            }
        }
        return generateLocalSmartPlan(summary, savingsGoalMinor, userRequirement, currencyCode);
    }

    @Nullable
    private static SavingsPlanResult tryGeminiPlan(
            @NonNull MonthlySummary summary,
            long savingsGoalMinor,
            @NonNull String userRequirement,
            @NonNull String currencyCode,
            @NonNull String apiKey
    ) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(GEMINI_ENDPOINT + apiKey);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(15_000);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setDoOutput(true);

            String prompt = buildPrompt(summary, savingsGoalMinor, userRequirement, currencyCode);

            JSONObject textPart = new JSONObject().put("text", prompt);
            JSONObject content = new JSONObject().put("parts", new JSONArray().put(textPart));
            JSONObject generationConfig = new JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("temperature", 0.4);
            JSONObject body = new JSONObject()
                    .put("contents", new JSONArray().put(content))
                    .put("generationConfig", generationConfig);

            byte[] outBytes = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(outBytes);
            }

            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }

            String responseBody = readStream(conn.getInputStream());
            JSONObject root = new JSONObject(responseBody);
            String modelText = root.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text");

            JSONObject parsed = new JSONObject(modelText);
            String headline = parsed.optString("headline", "Your Personalized Gemini Savings Plan");
            String gapAnalysis = parsed.optString("gapAnalysis", "");
            String weeklyChallenge = parsed.optString("weeklyChallenge", "");
            JSONArray tipsArr = parsed.optJSONArray("actionTips");
            List<SavingsPlanResult.ActionTip> tips = new ArrayList<>();
            if (tipsArr != null) {
                for (int i = 0; i < tipsArr.length(); i++) {
                    JSONObject item = tipsArr.getJSONObject(i);
                    tips.add(new SavingsPlanResult.ActionTip(
                            item.optString("title", "Smart Adjustment"),
                            item.optString("detail", ""),
                            item.optString("estimatedImpact", "")
                    ));
                }
            }
            if (tips.isEmpty()) return null;

            return new SavingsPlanResult(true, "Gemini AI Plan", headline, gapAnalysis, weeklyChallenge, tips);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    @NonNull
    private static String buildPrompt(
            @NonNull MonthlySummary summary,
            long savingsGoalMinor,
            @NonNull String userRequirement,
            @NonNull String currencyCode
    ) {
        StringBuilder cats = new StringBuilder();
        for (MonthlySummary.CategoryBreakdown c : summary.categoryBreakdowns) {
            cats.append(c.category.displayName).append(": ")
                    .append(CurrencyFormatter.format(c.amountMinor, currencyCode))
                    .append(String.format(" (%.0f%%), ", c.percent));
        }
        return "You are an encouraging, non-judgmental personal finance coach. "
                + "Return ONLY valid JSON with fields: headline (string), gapAnalysis (string), weeklyChallenge (string), "
                + "and actionTips (array of 3 objects with title, detail, estimatedImpact). "
                + "User monthly data in " + currencyCode + ": "
                + "Earnings=" + CurrencyFormatter.format(summary.totalCreditsMinor, currencyCode)
                + ", LifestyleSpend=" + CurrencyFormatter.format(summary.lifestyleSpendingMinor, currencyCode)
                + ", Investments=" + CurrencyFormatter.format(summary.investmentMinor, currencyCode)
                + ", FriendsSent=" + CurrencyFormatter.format(summary.friendsSentMinor, currencyCode)
                + ", FriendsReceived=" + CurrencyFormatter.format(summary.friendsReceivedMinor, currencyCode)
                + ", TargetMonthlySavings=" + CurrencyFormatter.format(savingsGoalMinor, currencyCode)
                + ", Categories=[" + cats + "]. "
                + "User requirement: \"" + userRequirement + "\". "
                + "Keep tone practical, positive, and shame-free.";
    }

    @NonNull
    public static SavingsPlanResult generateLocalSmartPlan(
            @NonNull MonthlySummary summary,
            long savingsGoalMinor,
            @NonNull String userRequirement,
            @NonNull String currencyCode
    ) {
        long currentSurplus = Math.max(0L, summary.totalCreditsMinor - summary.lifestyleSpendingMinor);
        long gap = savingsGoalMinor - currentSurplus;

        String headline;
        String gapAnalysis;
        if (summary.totalCreditsMinor == 0L && summary.totalDebitsMinor == 0L) {
            headline = "Ready to build your monthly plan";
            gapAnalysis = "Log a few transactions or simulate bank alerts so we can tailor exact category savings for your goal of "
                    + CurrencyFormatter.format(savingsGoalMinor, currencyCode) + ".";
        } else if (gap <= 0) {
            headline = "You are already hitting your savings target!";
            gapAnalysis = "Your current surplus (" + CurrencyFormatter.format(currentSurplus, currencyCode)
                    + ") beats your goal of " + CurrencyFormatter.format(savingsGoalMinor, currencyCode)
                    + ". Great momentum—consider auto-routing extra surplus into Investments.";
        } else {
            headline = "Close the " + CurrencyFormatter.format(gap, currencyCode) + " monthly gap calmly";
            gapAnalysis = "You currently keep " + CurrencyFormatter.format(currentSurplus, currencyCode)
                    + " before investments. Focused trims on discretionary categories can bridge the remaining "
                    + CurrencyFormatter.format(gap, currencyCode) + " without touching essentials.";
        }

        List<SavingsPlanResult.ActionTip> tips = new ArrayList<>();

        long casualTotal = 0L;
        for (MonthlySummary.LabelBreakdown lb : summary.labelBreakdowns) {
            if ("Casual Spending".equalsIgnoreCase(lb.label)) {
                casualTotal += lb.amountMinor;
            }
        }
        if (casualTotal > 0L) {
            long save25 = Math.round(casualTotal * 0.25);
            tips.add(new SavingsPlanResult.ActionTip(
                    "Trim Casual Spending by 25%",
                    "You tagged " + CurrencyFormatter.format(casualTotal, currencyCode)
                            + " under Casual Spending. Setting a Friday–Sunday cap frees cash without feeling restrictive.",
                    "Save ~" + CurrencyFormatter.format(save25, currencyCode) + "/mo"
            ));
        }

        if (!summary.categoryBreakdowns.isEmpty()) {
            MonthlySummary.CategoryBreakdown top = summary.categoryBreakdowns.get(0);
            for (MonthlySummary.CategoryBreakdown c : summary.categoryBreakdowns) {
                if (c.category.name().equals("FOOD_DINING") || c.category.name().equals("SHOPPING")) {
                    top = c;
                    break;
                }
            }
            long trim15 = Math.round(top.amountMinor * 0.15);
            tips.add(new SavingsPlanResult.ActionTip(
                    "15% Nudge on " + top.category.displayName,
                    top.category.displayName + " is "
                            + CurrencyFormatter.format(top.amountMinor, currencyCode)
                            + " (" + Math.round(top.percent) + "% of debits). Swapping 2 impulse orders/week keeps your goal intact.",
                    "Save ~" + CurrencyFormatter.format(trim15, currencyCode) + "/mo"
            ));
        }

        if (summary.friendsSentMinor > summary.friendsReceivedMinor) {
            long netOwed = summary.friendsSentMinor - summary.friendsReceivedMinor;
            tips.add(new SavingsPlanResult.ActionTip(
                    "Settle Friends & Relatives Net Flow",
                    "You sent " + CurrencyFormatter.format(netOwed, currencyCode)
                            + " more to contacts than you received back this month. A quick friendly split reminder recovers liquidity.",
                    "Recover up to " + CurrencyFormatter.format(netOwed, currencyCode)
            ));
        } else {
            long autoTransfer = Math.max(100000L, Math.round(savingsGoalMinor * 0.4));
            tips.add(new SavingsPlanResult.ActionTip(
                    "Pay Yourself First on Salary Day",
                    "Move " + CurrencyFormatter.format(autoTransfer, currencyCode)
                            + " into your Investment label right after income arrives so remaining cashflow self-regulates.",
                    "Locks " + CurrencyFormatter.format(autoTransfer, currencyCode) + " early"
            ));
        }

        String challenge = "7-Day Focus (" + (userRequirement.isEmpty() ? "Mindful Spend" : userRequirement)
                + "): Keep 2 zero-casual-spend days this week and review auto-captured alerts once each evening.";

        return new SavingsPlanResult(
                false,
                "Smart Local Engine (Gemini-Ready)",
                headline,
                gapAnalysis,
                challenge,
                tips
        );
    }

    private static String readStream(InputStream is) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }
}
