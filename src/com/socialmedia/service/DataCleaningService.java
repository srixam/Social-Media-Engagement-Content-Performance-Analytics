package com.socialmedia.service;

import com.socialmedia.config.ProjectConfig;
import com.socialmedia.model.SocialMediaPost;
import com.socialmedia.util.CsvUtils;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Steps 14-27: Standardisation, deduplication, safe timestamp parsing, and missing value treatment.
 */
public class DataCleaningService {
    private static final DateTimeFormatter TS_FORMAT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss[.SSS][.SS][.S]");

    public record CleaningResult(
        List<SocialMediaPost> posts,
        int beforeRows,
        int afterRows,
        int removedDuplicates,
        int remainingMissing,
        int rawCampaignCount,
        int rawInfluencerCount,
        int rawSentimentCount
    ) {}

    public CleaningResult clean(DataAcquisitionService.AcquisitionResult acq) throws IOException {
        System.out.println("\n========== DATA CLEANING & STANDARDISATION ==========");
        String[] headers = acq.headers();
        Map<String, Integer> colIndex = new HashMap<>();
        for (int i = 0; i < headers.length; i++) {
            String std = headers[i].trim().toLowerCase().replaceAll("[^a-zA-Z0-9]+", "_");
            std = std.replaceAll("^_+|_+$", "");
            colIndex.put(std, i);
        }

        int beforeRows = acq.rawRows().size();
        Set<String> seen = new HashSet<>();
        List<String[]> deduped = new ArrayList<>();
        for (String[] r : acq.rawRows()) {
            String key = String.join("\u0001", r);
            if (seen.add(key)) {
                deduped.add(r);
            }
        }
        int afterRows = deduped.size();
        int removedDuplicates = beforeRows - afterRows;
        System.out.printf("Duplicates removed: %,d | Clean row count: %,d%n", removedDuplicates, afterRows);

        int rawCampaign = 0, rawInfluencer = 0, rawSentiment = 0;
        List<SocialMediaPost> posts = new ArrayList<>(afterRows);
        List<String[]> cleanedCsvRows = new ArrayList<>(afterRows);
        List<String[]> provisionalCsvRows = new ArrayList<>(afterRows);

        for (String[] r : deduped) {
            SocialMediaPost p = new SocialMediaPost();
            p.platform = toTitleCase(get(r, colIndex, "platform"));
            p.postId = get(r, colIndex, "post_id");
            p.postType = toTitleCase(get(r, colIndex, "post_type"));
            p.postContent = get(r, colIndex, "post_content");
            p.rawTimestamp = get(r, colIndex, "post_timestamp");
            p.postTimestamp = parseTimestamp(p.rawTimestamp);

            p.likes = parseDouble(get(r, colIndex, "likes"));
            p.comments = parseDouble(get(r, colIndex, "comments"));
            p.shares = parseDouble(get(r, colIndex, "shares"));
            p.impressions = parseDouble(get(r, colIndex, "impressions"));
            p.reach = parseDouble(get(r, colIndex, "reach"));
            p.reportedEngagementRate = parseDouble(get(r, colIndex, "engagement_rate"));

            p.audienceAge = (int) Math.round(parseDouble(get(r, colIndex, "audience_age")));
            p.audienceGender = toTitleCase(get(r, colIndex, "audience_gender"));
            p.audienceLocation = toTitleCase(get(r, colIndex, "audience_location"));
            p.audienceInterests = toTitleCase(get(r, colIndex, "audience_interests"));

            String rawCamp = get(r, colIndex, "campaign_id");
            String rawSent = toTitleCase(get(r, colIndex, "sentiment"));
            String rawInf = get(r, colIndex, "influencer_id");

            if (!rawCamp.isEmpty()) rawCampaign++;
            if (!rawSent.isEmpty()) rawSentiment++;
            if (!rawInf.isEmpty()) rawInfluencer++;

            cleanedCsvRows.add(new String[] {
                p.platform, p.postId, p.postType, p.postContent,
                p.postTimestamp != null ? p.postTimestamp.toString() : p.rawTimestamp,
                formatNum(p.likes), formatNum(p.comments), formatNum(p.shares),
                formatNum(p.impressions), formatNum(p.reach), formatNum(p.reportedEngagementRate),
                String.valueOf(p.audienceAge), p.audienceGender, p.audienceLocation,
                p.audienceInterests, rawCamp, rawSent, rawInf
            });

            // Explicit missing-value treatment (never corrupt sentiment or fake UUIDs with mode!)
            p.campaignId = rawCamp.isEmpty() ? "No Campaign" : rawCamp;
            p.sentiment = rawSent.isEmpty() ? "Unknown" : rawSent;
            p.influencerId = rawInf.isEmpty() ? "No Influencer" : rawInf;

            provisionalCsvRows.add(new String[] {
                p.platform, p.postId, p.postType, p.postContent,
                p.postTimestamp != null ? p.postTimestamp.toString() : p.rawTimestamp,
                formatNum(p.likes), formatNum(p.comments), formatNum(p.shares),
                formatNum(p.impressions), formatNum(p.reach), formatNum(p.reportedEngagementRate),
                String.valueOf(p.audienceAge), p.audienceGender, p.audienceLocation,
                p.audienceInterests, p.campaignId, p.sentiment, p.influencerId
            });

            posts.add(p);
        }

        String[] stdHeaders = {
            "platform", "post_id", "post_type", "post_content", "post_timestamp",
            "likes", "comments", "shares", "impressions", "reach", "engagement_rate",
            "audience_age", "audience_gender", "audience_location", "audience_interests",
            "campaign_id", "sentiment", "influencer_id"
        };

        CsvUtils.writeCsv(ProjectConfig.CLEANED_DATASET_PATH, stdHeaders, cleanedCsvRows);
        CsvUtils.writeCsv(ProjectConfig.PROVISIONAL_CLEANED_PATH, stdHeaders, provisionalCsvRows);

        System.out.printf("Preserved Sentiment non-null records: %,d (fixed timestamp bug)%n", rawSentiment);
        System.out.println("Cleaned dataset saved: " + ProjectConfig.CLEANED_DATASET_PATH);
        System.out.println("Provisional dataset saved: " + ProjectConfig.PROVISIONAL_CLEANED_PATH);

        return new CleaningResult(
            posts, beforeRows, afterRows, removedDuplicates, 0,
            rawCampaign, rawInfluencer, rawSentiment
        );
    }

    private static String get(String[] r, Map<String, Integer> idx, String key) {
        Integer i = idx.get(key);
        if (i == null || i >= r.length || r[i] == null) return "";
        return r[i].trim();
    }

    private static double parseDouble(String s) {
        if (s == null || s.isEmpty()) return 0.0;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private static LocalDateTime parseTimestamp(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        try {
            return LocalDateTime.parse(raw, TS_FORMAT);
        } catch (Exception e) {
            try {
                return LocalDateTime.parse(raw.replace(" ", "T"));
            } catch (Exception ex) {
                return null;
            }
        }
    }

    private static String toTitleCase(String input) {
        if (input == null || input.isEmpty()) return "";
        String[] words = input.trim().toLowerCase().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            if (words[i].isEmpty()) continue;
            if (i > 0) sb.append(' ');
            sb.append(Character.toUpperCase(words[i].charAt(0)));
            if (words[i].length() > 1) sb.append(words[i].substring(1));
        }
        return sb.toString();
    }

    private static String formatNum(double v) {
        if (Math.floor(v) == v) return String.valueOf((long) v);
        return String.format("%.2f", v);
    }
}
