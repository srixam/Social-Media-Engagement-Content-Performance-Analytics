package com.socialmedia.service;

import com.socialmedia.config.ProjectConfig;
import com.socialmedia.model.SocialMediaPost;
import com.socialmedia.util.CsvUtils;

import java.io.IOException;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Steps 28-35: Engagement KPI calculation, temporal feature extraction, and segmentation.
 */
public class FeatureEngineeringService {

    public record FeatureResult(
        List<SocialMediaPost> posts,
        double totalEngagementSum,
        double avgEngagement,
        double medianEngagement,
        double maxEngagement,
        double minEngagement,
        double avgCalculatedEngagementRate,
        double avgReportedEngagementRate
    ) {}

    public FeatureResult engineer(List<SocialMediaPost> posts) throws IOException {
        System.out.println("\n========== FEATURE ENGINEERING ==========");
        int n = posts.size();
        double[] totals = new double[n];
        double totalSum = 0.0;
        double rateSum = 0.0;
        int rateCount = 0;
        double repRateSum = 0.0;

        for (int i = 0; i < n; i++) {
            SocialMediaPost p = posts.get(i);
            p.totalEngagement = p.likes + p.comments + p.shares;
            p.engagementRate = p.reach > 0 ? (p.totalEngagement / p.reach) * 100.0 : 0.0;

            if (p.postTimestamp != null) {
                p.postYear = p.postTimestamp.getYear();
                p.postMonth = p.postTimestamp.getMonthValue();
                p.postDay = p.postTimestamp.getDayOfMonth();
                p.postHour = p.postTimestamp.getHour();
                p.postWeekday = p.postTimestamp.getDayOfWeek().getValue() - 1; // 0 = Monday
                p.postDayName = p.postTimestamp.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
            }

            p.isCampaignPost = !"No Campaign".equals(p.campaignId);
            p.isInfluencerPost = !"No Influencer".equals(p.influencerId);
            p.audienceAgeGroup = assignAgeGroup(p.audienceAge);

            totals[i] = p.totalEngagement;
            totalSum += p.totalEngagement;
            if (p.reach > 0) {
                rateSum += p.engagementRate;
                rateCount++;
            }
            repRateSum += p.reportedEngagementRate;
        }

        double[] sorted = totals.clone();
        Arrays.sort(sorted);
        double q25 = sorted[(int) Math.floor(0.25 * (n - 1))];
        double q50 = sorted[(int) Math.floor(0.50 * (n - 1))];
        double q75 = sorted[(int) Math.floor(0.75 * (n - 1))];

        for (SocialMediaPost p : posts) {
            if (p.totalEngagement <= q25) {
                p.performanceCategory = "Low";
            } else if (p.totalEngagement <= q50) {
                p.performanceCategory = "Medium";
            } else if (p.totalEngagement <= q75) {
                p.performanceCategory = "High";
            } else {
                p.performanceCategory = "Very High";
            }
        }

        double avgEng = totalSum / n;
        double avgCalcRate = rateCount > 0 ? rateSum / rateCount : 0.0;
        double avgRepRate = repRateSum / n;

        List<String[]> feRows = new ArrayList<>(n);
        for (SocialMediaPost p : posts) {
            feRows.add(p.toFeatureEngineeredRow());
        }

        String[] feHeaders = {
            "platform", "post_id", "post_type", "post_content", "post_timestamp",
            "likes", "comments", "shares", "impressions", "reach", "engagement_rate",
            "audience_age", "audience_gender", "audience_location", "audience_interests",
            "campaign_id", "sentiment", "influencer_id", "reported_engagement_rate",
            "total_engagement", "post_year", "post_month", "post_day", "post_hour",
            "post_weekday", "post_day_name", "performance_category", "audience_age_group",
            "is_campaign_post", "is_influencer_post"
        };
        CsvUtils.writeCsv(ProjectConfig.FEATURE_ENGINEERED_PATH, feHeaders, feRows);

        List<String[]> kpiRows = List.of(
            new String[] {"Total Engagement", String.format("%.0f", totalSum)},
            new String[] {"Average Engagement", String.format("%.4f", avgEng)},
            new String[] {"Median Engagement", String.format("%.2f", q50)},
            new String[] {"Maximum Engagement", String.format("%.0f", sorted[n - 1])},
            new String[] {"Minimum Engagement", String.format("%.0f", sorted[0])},
            new String[] {"Average Calculated Engagement Rate (%)", String.format("%.4f", avgCalcRate)},
            new String[] {"Average Reported Engagement Rate (%)", String.format("%.4f", avgRepRate)}
        );
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Social_Media_KPI_Summary.csv"),
            new String[] {"KPI", "Value"},
            kpiRows
        );

        System.out.printf("Total engagement: %,.0f | Mean: %.2f | Median: %.1f | Avg Rate: %.2f%%%n",
            totalSum, avgEng, q50, avgCalcRate);
        return new FeatureResult(
            posts, totalSum, avgEng, q50, sorted[n - 1], sorted[0], avgCalcRate, avgRepRate
        );
    }

    private static String assignAgeGroup(int age) {
        if (age <= 18) return "Under 18";
        if (age <= 25) return "18-25";
        if (age <= 35) return "26-35";
        if (age <= 45) return "36-45";
        if (age <= 55) return "46-55";
        return "Above 55";
    }
}
