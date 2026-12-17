package com.socialmedia.service;

import com.socialmedia.config.ProjectConfig;
import com.socialmedia.model.SocialMediaPost;
import com.socialmedia.util.CsvUtils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Steps 36-45: Exploratory Data Analysis, correlation matrix, and EDA chart generation.
 */
public class EdaService {

    public void runEda(List<SocialMediaPost> posts) throws IOException {
        System.out.println("\n========== EXPLORATORY DATA ANALYSIS ==========");

        double[] totalEng = posts.stream().mapToDouble(p -> p.totalEngagement).toArray();
        double[] engRates = posts.stream().mapToDouble(p -> p.engagementRate).toArray();

        // Save EDA engagement summary
        double[] sorted = totalEng.clone();
        Arrays.sort(sorted);
        double mean = Arrays.stream(sorted).average().orElse(0.0);
        double std = stdDev(sorted, mean);
        List<String[]> summaryRows = List.of(
            new String[] {"count", String.valueOf(sorted.length)},
            new String[] {"mean", String.format("%.4f", mean)},
            new String[] {"std", String.format("%.4f", std)},
            new String[] {"min", String.format("%.2f", sorted[0])},
            new String[] {"25%", String.format("%.2f", percentile(sorted, 25))},
            new String[] {"50%", String.format("%.2f", percentile(sorted, 50))},
            new String[] {"75%", String.format("%.2f", percentile(sorted, 75))},
            new String[] {"max", String.format("%.2f", sorted[sorted.length - 1])}
        );
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("EDA_Engagement_Summary.csv"),
            new String[] {"Metric", "total_engagement"},
            summaryRows
        );

        // Chart 2: Distribution of total engagement
        ChartService.drawHistogram(
            ProjectConfig.CHARTS_DIR.resolve("02_engagement_distribution.png"),
            "Distribution of Total Social Media Engagement",
            "Total Engagement",
            "Number of Posts",
            totalEng,
            30,
            null
        );

        // Chart 3: Average Likes, Comments, Shares
        double avgLikes = posts.stream().mapToDouble(p -> p.likes).average().orElse(0);
        double avgComments = posts.stream().mapToDouble(p -> p.comments).average().orElse(0);
        double avgShares = posts.stream().mapToDouble(p -> p.shares).average().orElse(0);
        ChartService.drawBarChart(
            ProjectConfig.CHARTS_DIR.resolve("03_engagement_components.png"),
            "Average Likes, Comments, and Shares per Post",
            "Engagement Component",
            "Average Count",
            List.of("Likes", "Comments", "Shares"),
            new double[] {avgLikes, avgComments, avgShares}
        );

        // Chart 4: Average engagement by Post Type
        Map<String, List<SocialMediaPost>> byType = posts.stream()
            .collect(Collectors.groupingBy(p -> p.postType));
        List<Map.Entry<String, Double>> sortedTypes = byType.entrySet().stream()
            .map(e -> Map.entry(e.getKey(), e.getValue().stream().mapToDouble(p -> p.totalEngagement).average().orElse(0)))
            .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
            .toList();
        ChartService.drawBarChart(
            ProjectConfig.CHARTS_DIR.resolve("04_content_type_engagement.png"),
            "Average Engagement by Content Type",
            "Content Type",
            "Average Total Engagement",
            sortedTypes.stream().map(Map.Entry::getKey).toList(),
            sortedTypes.stream().mapToDouble(Map.Entry::getValue).toArray()
        );

        // Chart 5: Average engagement by Platform
        Map<String, List<SocialMediaPost>> byPlat = posts.stream()
            .collect(Collectors.groupingBy(p -> p.platform));
        List<Map.Entry<String, Double>> sortedPlats = byPlat.entrySet().stream()
            .map(e -> Map.entry(e.getKey(), e.getValue().stream().mapToDouble(p -> p.totalEngagement).average().orElse(0)))
            .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
            .toList();
        ChartService.drawBarChart(
            ProjectConfig.CHARTS_DIR.resolve("05_platform_engagement.png"),
            "Average Engagement by Social Media Platform",
            "Platform",
            "Average Total Engagement",
            sortedPlats.stream().map(Map.Entry::getKey).toList(),
            sortedPlats.stream().mapToDouble(Map.Entry::getValue).toArray()
        );

        // Chart 6: Engagement rate distribution
        ChartService.drawHistogram(
            ProjectConfig.CHARTS_DIR.resolve("06_engagement_rate_distribution.png"),
            "Distribution of Calculated Engagement Rate (%)",
            "Engagement Rate (%)",
            "Number of Posts",
            engRates,
            30,
            null
        );

        // Chart 7: Correlation heatmap
        List<String> corrNames = List.of(
            "likes", "comments", "shares", "impressions", "reach", "engagement_rate", "total_engagement", "audience_age"
        );
        double[][] corrCols = new double[corrNames.size()][posts.size()];
        for (int i = 0; i < posts.size(); i++) {
            SocialMediaPost p = posts.get(i);
            corrCols[0][i] = p.likes;
            corrCols[1][i] = p.comments;
            corrCols[2][i] = p.shares;
            corrCols[3][i] = p.impressions;
            corrCols[4][i] = p.reach;
            corrCols[5][i] = p.engagementRate;
            corrCols[6][i] = p.totalEngagement;
            corrCols[7][i] = p.audienceAge;
        }
        double[][] corrMatrix = new double[corrNames.size()][corrNames.size()];
        for (int r = 0; r < corrNames.size(); r++) {
            for (int c = 0; c < corrNames.size(); c++) {
                corrMatrix[r][c] = pearsonCorrelation(corrCols[r], corrCols[c]);
            }
        }
        ChartService.drawHeatmap(
            ProjectConfig.CHARTS_DIR.resolve("07_correlation_heatmap.png"),
            "Social Media Metrics Correlation Heatmap",
            "Metric",
            "Metric",
            corrNames,
            corrNames,
            corrMatrix,
            true,
            "%.2f"
        );

        // Chart 8: Monthly calendar trend (Months 1..12)
        List<String> monthLabels = new ArrayList<>();
        double[] monthMeans = new double[12];
        for (int m = 1; m <= 12; m++) {
            int month = m;
            monthLabels.add(String.valueOf(m));
            monthMeans[m - 1] = posts.stream()
                .filter(p -> p.postMonth == month)
                .mapToDouble(p -> p.totalEngagement)
                .average()
                .orElse(0.0);
        }
        ChartService.drawLineChart(
            ProjectConfig.CHARTS_DIR.resolve("08_monthly_calendar_trend.png"),
            "Average Engagement by Calendar Month",
            "Month (1 = Jan, 12 = Dec)",
            "Average Total Engagement",
            monthLabels,
            List.of("Average Engagement"),
            List.of(monthMeans)
        );

        // Chart 9: Sentiment breakdown
        Map<String, List<SocialMediaPost>> bySent = new LinkedHashMap<>();
        for (SocialMediaPost p : posts) {
            bySent.computeIfAbsent(p.sentiment, k -> new ArrayList<>()).add(p);
        }
        List<Map.Entry<String, List<SocialMediaPost>>> sortedSent = bySent.entrySet().stream()
            .sorted((a, b) -> Double.compare(
                b.getValue().stream().mapToDouble(p -> p.totalEngagement).average().orElse(0),
                a.getValue().stream().mapToDouble(p -> p.totalEngagement).average().orElse(0)
            ))
            .toList();
        List<String[]> sentRows = new ArrayList<>();
        List<String> sentLabels = new ArrayList<>();
        double[] sentMeans = new double[sortedSent.size()];
        for (int i = 0; i < sortedSent.size(); i++) {
            String sName = sortedSent.get(i).getKey();
            List<SocialMediaPost> grp = sortedSent.get(i).getValue();
            double[] vals = grp.stream().mapToDouble(p -> p.totalEngagement).sorted().toArray();
            double sMean = Arrays.stream(vals).average().orElse(0);
            double sMed = percentile(vals, 50);
            sentLabels.add(sName);
            sentMeans[i] = sMean;
            sentRows.add(new String[] {sName, String.valueOf(vals.length), String.format("%.2f", sMean), String.format("%.1f", sMed)});
        }
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Sentiment_Performance.csv"),
            new String[] {"Sentiment", "Total_Posts", "Average_Engagement", "Median_Engagement"},
            sentRows
        );
        ChartService.drawBarChart(
            ProjectConfig.CHARTS_DIR.resolve("09_sentiment_engagement.png"),
            "Average Engagement by Post Sentiment",
            "Sentiment",
            "Average Total Engagement",
            sentLabels,
            sentMeans
        );

        System.out.println("EDA charts and summaries saved successfully.");
    }

    private static double pearsonCorrelation(double[] x, double[] y) {
        double meanX = Arrays.stream(x).average().orElse(0);
        double meanY = Arrays.stream(y).average().orElse(0);
        double num = 0, denX = 0, denY = 0;
        for (int i = 0; i < x.length; i++) {
            double dx = x[i] - meanX;
            double dy = y[i] - meanY;
            num += dx * dy;
            denX += dx * dx;
            denY += dy * dy;
        }
        double denom = Math.sqrt(denX * denY);
        return denom == 0 ? 0.0 : num / denom;
    }

    private static double stdDev(double[] arr, double mean) {
        double sumSq = 0;
        for (double v : arr) sumSq += (v - mean) * (v - mean);
        return Math.sqrt(sumSq / Math.max(1, arr.length - 1));
    }

    private static double percentile(double[] sorted, double p) {
        double idx = (p / 100.0) * (sorted.length - 1);
        int lo = (int) Math.floor(idx);
        int hi = (int) Math.ceil(idx);
        if (lo == hi) return sorted[lo];
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (idx - lo);
    }
}
