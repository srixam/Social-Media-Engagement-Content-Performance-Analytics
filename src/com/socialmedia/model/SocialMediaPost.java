package com.socialmedia.model;

import java.time.LocalDateTime;

/**
 * Strongly-typed representation of a single social media post record,
 * holding raw fields alongside cleaned and engineered features.
 */
public class SocialMediaPost {
    public String platform;
    public String postId;
    public String postType;
    public String postContent;
    public String rawTimestamp;
    public LocalDateTime postTimestamp;

    public double likes;
    public double comments;
    public double shares;
    public double impressions;
    public double reach;
    public double reportedEngagementRate;

    public int audienceAge;
    public String audienceGender;
    public String audienceLocation;
    public String audienceInterests;

    public String campaignId;
    public String sentiment;
    public String influencerId;

    // Engineered features
    public double totalEngagement;
    public double engagementRate;
    public int postYear;
    public int postMonth;
    public int postDay;
    public int postHour;
    public int postWeekday; // 0 = Monday .. 6 = Sunday
    public String postDayName;
    public String performanceCategory;
    public String audienceAgeGroup;
    public boolean isCampaignPost;
    public boolean isInfluencerPost;

    public String[] toFeatureEngineeredRow() {
        return new String[] {
            safe(platform),
            safe(postId),
            safe(postType),
            safe(postContent),
            postTimestamp != null ? postTimestamp.toString() : safe(rawTimestamp),
            formatInt(likes),
            formatInt(comments),
            formatInt(shares),
            formatInt(impressions),
            formatInt(reach),
            String.format("%.2f", engagementRate),
            String.valueOf(audienceAge),
            safe(audienceGender),
            safe(audienceLocation),
            safe(audienceInterests),
            safe(campaignId),
            safe(sentiment),
            safe(influencerId),
            String.format("%.2f", reportedEngagementRate),
            formatInt(totalEngagement),
            String.valueOf(postYear),
            String.valueOf(postMonth),
            String.valueOf(postDay),
            String.valueOf(postHour),
            String.valueOf(postWeekday),
            safe(postDayName),
            safe(performanceCategory),
            safe(audienceAgeGroup),
            String.valueOf(isCampaignPost),
            String.valueOf(isInfluencerPost)
        };
    }

    private static String safe(String v) {
        return v == null ? "" : v;
    }

    private static String formatInt(double v) {
        if (Double.isNaN(v)) return "";
        if (Math.floor(v) == v) return String.valueOf((long) v);
        return String.format("%.2f", v);
    }
}
