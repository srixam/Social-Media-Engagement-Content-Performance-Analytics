package com.socialmedia.service;

import com.socialmedia.config.ProjectConfig;
import com.socialmedia.model.SocialMediaPost;
import com.socialmedia.util.CsvUtils;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Steps 69-80: Platform/content/timing/audience decision analysis, KPIs, insights, and reproducibility record.
 */
public class DecisionAnalysisService {

    public record GroupMetrics(
        String key,
        int count,
        double avgLikes,
        double avgComments,
        double avgShares,
        double avgEngagement,
        double medianEngagement,
        double avgEngagementRate
    ) {}

    public record ComboMetrics(
        String platform,
        String postType,
        int count,
        double avgEngagement,
        double medianEngagement,
        double avgEngagementRate
    ) {}

    public record DecisionResult(
        List<GroupMetrics> platformPerformance,
        List<GroupMetrics> contentPerformance,
        List<ComboMetrics> platformContentCombos,
        List<ComboMetrics> reliableCombos,
        int bestHour,
        double bestHourAvg,
        int bestHourCount,
        String bestWeekday,
        double bestWeekdayAvg,
        int bestWeekdayCount,
        long totalLikes,
        long totalComments,
        long totalShares,
        long totalEngagement,
        double avgEngagement,
        double avgEngagementRate,
        double avgReach,
        double avgImpressions,
        int platformCount,
        int postTypeCount
    ) {}

    public DecisionResult analyze(
        List<SocialMediaPost> posts,
        DataCleaningService.CleaningResult cleaning,
        PredictiveModelingService.ModelingResult modeling
    ) throws IOException {
        System.out.println("\n========== BUSINESS DECISION ANALYSIS ==========");

        List<GroupMetrics> platformPerf = aggregateBy(posts, p -> p.platform);
        writeGroupCsv("Platform_Performance.csv", "platform", platformPerf);

        List<GroupMetrics> contentPerf = aggregateBy(posts, p -> p.postType);
        writeGroupCsv("Content_Type_Performance.csv", "post_type", contentPerf);

        // Platform x Post Type combinations
        Map<String, List<SocialMediaPost>> comboMap = new LinkedHashMap<>();
        for (SocialMediaPost p : posts) {
            comboMap.computeIfAbsent(p.platform + "\u0001" + p.postType, k -> new ArrayList<>()).add(p);
        }
        List<ComboMetrics> combos = new ArrayList<>();
        for (var e : comboMap.entrySet()) {
            String[] parts = e.getKey().split("\u0001");
            List<SocialMediaPost> grp = e.getValue();
            double[] vals = grp.stream().mapToDouble(p -> p.totalEngagement).sorted().toArray();
            double avgE = Arrays.stream(vals).average().orElse(0);
            double medE = percentile(vals, 50);
            double avgR = grp.stream().mapToDouble(p -> p.engagementRate).average().orElse(0);
            combos.add(new ComboMetrics(parts[0], parts[1], grp.size(), avgE, medE, avgR));
        }
        combos.sort((a, b) -> Double.compare(b.avgEngagement(), a.avgEngagement()));

        List<String[]> comboCsv = combos.stream().map(c -> new String[] {
            c.platform(), c.postType(), String.valueOf(c.count()),
            String.format("%.2f", c.avgEngagement()),
            String.format("%.2f", c.medianEngagement()),
            String.format("%.2f", c.avgEngagementRate())
        }).toList();
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Platform_Content_Comparison.csv"),
            new String[] {"platform", "post_type", "Number_of_Posts", "Average_Engagement", "Median_Engagement", "Average_Engagement_Rate"},
            comboCsv
        );

        List<ComboMetrics> reliableCombos = combos.stream().filter(c -> c.count() >= 30).toList();
        List<String[]> reliableCsv = reliableCombos.stream().map(c -> new String[] {
            c.platform(), c.postType(), String.valueOf(c.count()),
            String.format("%.2f", c.avgEngagement()),
            String.format("%.2f", c.medianEngagement()),
            String.format("%.2f", c.avgEngagementRate())
        }).toList();
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Decision_Support_Summary.csv"),
            new String[] {"platform", "post_type", "Number_of_Posts", "Average_Engagement", "Median_Engagement", "Average_Engagement_Rate"},
            reliableCsv
        );

        // Chart 16: Platform x Post Type heatmap
        List<String> platNames = platformPerf.stream().map(GroupMetrics::key).sorted().toList();
        List<String> typeNames = contentPerf.stream().map(GroupMetrics::key).sorted().toList();
        double[][] heat = new double[platNames.size()][typeNames.size()];
        for (int r = 0; r < platNames.size(); r++) {
            for (int c = 0; c < typeNames.size(); c++) {
                String pr = platNames.get(r), tc = typeNames.get(c);
                heat[r][c] = combos.stream()
                    .filter(cm -> cm.platform().equals(pr) && cm.postType().equals(tc))
                    .mapToDouble(ComboMetrics::avgEngagement)
                    .findFirst().orElse(Double.NaN);
            }
        }
        ChartService.drawHeatmap(
            ProjectConfig.CHARTS_DIR.resolve("16_platform_content_heatmap.png"),
            "Average Engagement: Platform vs Post Type",
            "Post Type",
            "Platform",
            platNames,
            typeNames,
            heat,
            false,
            "%.1f"
        );

        // Posting Hour performance
        List<String> hourLabels = new ArrayList<>();
        double[] hourMeans = new double[24];
        List<String[]> hourCsv = new ArrayList<>();
        int bestHour = 0, bestHourCount = 0;
        double bestHourAvg = -1;
        for (int h = 0; h < 24; h++) {
            int hr = h;
            List<SocialMediaPost> grp = posts.stream().filter(p -> p.postHour == hr).toList();
            double avg = grp.stream().mapToDouble(p -> p.totalEngagement).average().orElse(0);
            hourLabels.add(String.valueOf(h));
            hourMeans[h] = avg;
            hourCsv.add(new String[] {String.valueOf(h), String.valueOf(grp.size()), String.format("%.2f", avg)});
            if (avg > bestHourAvg) {
                bestHourAvg = avg;
                bestHour = h;
                bestHourCount = grp.size();
            }
        }
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Posting_Hour_Performance.csv"),
            new String[] {"post_hour", "Number_of_Posts", "Average_Engagement"},
            hourCsv
        );
        ChartService.drawLineChart(
            ProjectConfig.CHARTS_DIR.resolve("17_posting_hour_engagement.png"),
            "Average Engagement by Posting Hour",
            "Hour of Day (0-23)",
            "Average Engagement",
            hourLabels,
            List.of("Average Engagement"),
            List.of(hourMeans)
        );

        // Weekday performance
        String[] dayNames = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        List<String[]> dayCsv = new ArrayList<>();
        double[] dayMeans = new double[7];
        String bestWeekday = "Monday";
        double bestWeekdayAvg = -1;
        int bestWeekdayCount = 0;
        for (int d = 0; d < 7; d++) {
            int wd = d;
            List<SocialMediaPost> grp = posts.stream().filter(p -> p.postWeekday == wd).toList();
            double avg = grp.stream().mapToDouble(p -> p.totalEngagement).average().orElse(0);
            dayMeans[d] = avg;
            dayCsv.add(new String[] {String.valueOf(d), dayNames[d], String.valueOf(grp.size()), String.format("%.2f", avg)});
            if (avg > bestWeekdayAvg) {
                bestWeekdayAvg = avg;
                bestWeekday = dayNames[d];
                bestWeekdayCount = grp.size();
            }
        }
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Weekday_Performance.csv"),
            new String[] {"post_weekday", "Weekday", "Number_of_Posts", "Average_Engagement"},
            dayCsv
        );
        ChartService.drawBarChart(
            ProjectConfig.CHARTS_DIR.resolve("18_weekday_engagement.png"),
            "Average Engagement by Day of Week",
            "Weekday",
            "Average Engagement",
            Arrays.asList(dayNames),
            dayMeans
        );

        // Audience Age Group & Gender
        List<String> ageOrder = List.of("Under 18", "18-25", "26-35", "36-45", "46-55", "Above 55");
        List<String[]> ageCsv = new ArrayList<>();
        List<String> ageLabels = new ArrayList<>();
        List<Double> ageVals = new ArrayList<>();
        for (String ag : ageOrder) {
            List<SocialMediaPost> grp = posts.stream().filter(p -> ag.equals(p.audienceAgeGroup)).toList();
            if (!grp.isEmpty()) {
                double[] vals = grp.stream().mapToDouble(p -> p.totalEngagement).sorted().toArray();
                double avg = Arrays.stream(vals).average().orElse(0);
                double med = percentile(vals, 50);
                ageCsv.add(new String[] {ag, String.valueOf(grp.size()), String.format("%.2f", avg), String.format("%.2f", med)});
                ageLabels.add(ag);
                ageVals.add(avg);
            }
        }
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Audience_Age_Performance.csv"),
            new String[] {"audience_age_group", "Number_of_Posts", "Average_Engagement", "Median_Engagement"},
            ageCsv
        );
        ChartService.drawBarChart(
            ProjectConfig.CHARTS_DIR.resolve("19_audience_age_engagement.png"),
            "Average Engagement by Audience Age Group",
            "Age Group",
            "Average Engagement",
            ageLabels,
            ageVals.stream().mapToDouble(Double::doubleValue).toArray()
        );

        List<GroupMetrics> genderPerf = aggregateBy(posts, p -> p.audienceGender);
        List<String[]> genderCsv = genderPerf.stream().map(g -> new String[] {
            g.key(), String.valueOf(g.count()),
            String.format("%.2f", g.avgEngagement()),
            String.format("%.2f", g.medianEngagement())
        }).toList();
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Audience_Gender_Performance.csv"),
            new String[] {"audience_gender", "Number_of_Posts", "Average_Engagement", "Median_Engagement"},
            genderCsv
        );
        ChartService.drawBarChart(
            ProjectConfig.CHARTS_DIR.resolve("20_audience_gender_engagement.png"),
            "Average Engagement by Audience Gender",
            "Audience Gender",
            "Average Engagement",
            genderPerf.stream().map(GroupMetrics::key).toList(),
            genderPerf.stream().mapToDouble(GroupMetrics::avgEngagement).toArray()
        );

        // Dashboard KPI Summary
        long totalLikes = Math.round(posts.stream().mapToDouble(p -> p.likes).sum());
        long totalComments = Math.round(posts.stream().mapToDouble(p -> p.comments).sum());
        long totalShares = Math.round(posts.stream().mapToDouble(p -> p.shares).sum());
        long totalEng = totalLikes + totalComments + totalShares;
        double avgEng = (double) totalEng / posts.size();
        double avgEngRate = posts.stream().mapToDouble(p -> p.engagementRate).average().orElse(0);
        double avgReach = posts.stream().mapToDouble(p -> p.reach).average().orElse(0);
        double avgImp = posts.stream().mapToDouble(p -> p.impressions).average().orElse(0);

        List<String[]> kpiCsv = List.of(
            new String[] {"Total Posts", String.valueOf(posts.size())},
            new String[] {"Total Likes", String.valueOf(totalLikes)},
            new String[] {"Total Comments", String.valueOf(totalComments)},
            new String[] {"Total Shares", String.valueOf(totalShares)},
            new String[] {"Total Engagement", String.valueOf(totalEng)},
            new String[] {"Average Engagement per Post", String.format("%.2f", avgEng)},
            new String[] {"Average Calculated Engagement Rate (%)", String.format("%.2f", avgEngRate)},
            new String[] {"Average Reach", String.format("%.2f", avgReach)},
            new String[] {"Average Impressions", String.format("%.2f", avgImp)},
            new String[] {"Number of Platforms", String.valueOf(platformPerf.size())},
            new String[] {"Number of Post Types", String.valueOf(contentPerf.size())}
        );
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Dashboard_KPI_Summary.csv"),
            new String[] {"KPI", "Value"},
            kpiCsv
        );

        // Business Insights CSV
        GroupMetrics topPlat = platformPerf.get(0);
        GroupMetrics topCont = contentPerf.get(0);
        ComboMetrics topCombo = reliableCombos.get(0);
        List<String[]> insightsCsv = List.of(
            new String[] {
                "Platform",
                topPlat.key() + " has the highest average engagement among platforms.",
                String.format("Average engagement: %.2f; posts: %d", topPlat.avgEngagement(), topPlat.count())
            },
            new String[] {
                "Content Type",
                topCont.key() + " has the highest average engagement among post types.",
                String.format("Average engagement: %.2f; posts: %d", topCont.avgEngagement(), topCont.count())
            },
            new String[] {
                "Platform & Content Combination",
                topCombo.platform() + " + " + topCombo.postType() + " achieved the highest average engagement (>=30 posts).",
                String.format("Average engagement: %.2f; median: %.1f; posts: %d",
                    topCombo.avgEngagement(), topCombo.medianEngagement(), topCombo.count())
            },
            new String[] {
                "Posting Hour",
                String.format("Hour %02d:00 shows the highest average engagement.", bestHour),
                String.format("Average engagement: %.2f; posts: %d", bestHourAvg, bestHourCount)
            },
            new String[] {
                "Posting Weekday",
                bestWeekday + " shows the highest average engagement by weekday.",
                String.format("Average engagement: %.2f; posts: %d", bestWeekdayAvg, bestWeekdayCount)
            },
            new String[] {
                "Predictive Model",
                modeling.rfMae() < modeling.baselineMae()
                    ? "Random Forest outperformed the baseline on MAE."
                    : "Random Forest did not outperform the baseline on MAE.",
                String.format("Baseline MAE: %.2f; Random Forest MAE: %.2f; R2: %.4f",
                    modeling.baselineMae(), modeling.rfMae(), modeling.rfR2())
            }
        );
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Final_Business_Insights.csv"),
            new String[] {"Area", "Finding", "Evidence"},
            insightsCsv
        );

        // Limitations CSV
        List<String[]> limitCsv = List.of(
            new String[] {
                "Missing identifiers",
                String.format("Campaign ID present in %,d rows and Influencer ID in %,d rows.",
                    cleaning.rawCampaignCount(), cleaning.rawInfluencerCount()),
                "Campaign-level and influencer-level comparisons apply only to tagged subset posts."
            },
            new String[] {
                "Partial Sentiment",
                String.format("Sentiment populated in %,d of %,d rows (~50%%); remaining labelled 'Unknown'.",
                    cleaning.rawSentimentCount(), cleaning.afterRows()),
                "Sentiment findings reflect only posts with recorded sentiment labels."
            },
            new String[] {
                "Causality",
                "The analysis is observational.",
                "Observed differences do not prove that platform, format, or posting time caused engagement."
            },
            new String[] {
                "Predictive modelling",
                "Pre-publication metadata features show near-zero predictive signal (R2 near 0).",
                "Do not deploy the model operationally without richer creator/content features."
            },
            new String[] {
                "Forecasting",
                "Monthly aggregate data has a short span and potentially unstable seasonality.",
                "Treat forecasts as exploratory benchmarks rather than guaranteed outcomes."
            }
        );
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Project_Limitations.csv"),
            new String[] {"Area", "Limitation", "Impact"},
            limitCsv
        );

        // Reproducibility Record CSV
        List<String[]> metaCsv = List.of(
            new String[] {"Project_Title", "Social Media Engagement & Content Performance Analytics"},
            new String[] {"Dataset_Rows", String.valueOf(posts.size())},
            new String[] {"Modelling_Rows", String.valueOf(modeling.modellingRows())},
            new String[] {"Training_Rows", String.valueOf(modeling.trainingRows())},
            new String[] {"Testing_Rows", String.valueOf(modeling.testingRows())},
            new String[] {"Prediction_Target", "total_engagement"},
            new String[] {"Predictive_Model", "Java Random Forest Regressor"},
            new String[] {"Baseline_Model", "Dummy Mean Baseline"},
            new String[] {"Baseline_MAE", String.format("%.4f", modeling.baselineMae())},
            new String[] {"Random_Forest_MAE", String.format("%.4f", modeling.rfMae())},
            new String[] {"Random_Forest_RMSE", String.format("%.4f", modeling.rfRmse())},
            new String[] {"Random_Forest_R2", String.format("%.4f", modeling.rfR2())},
            new String[] {"Java_Version", System.getProperty("java.version")},
            new String[] {"OS_Name", System.getProperty("os.name")},
            new String[] {"Execution_Date", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))}
        );
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Project_Reproducibility_Record.csv"),
            new String[] {"Metadata_Field", "Value"},
            metaCsv
        );

        System.out.println("Decision analysis CSVs and charts saved.");
        return new DecisionResult(
            platformPerf, contentPerf, combos, reliableCombos,
            bestHour, bestHourAvg, bestHourCount,
            bestWeekday, bestWeekdayAvg, bestWeekdayCount,
            totalLikes, totalComments, totalShares, totalEng,
            avgEng, avgEngRate, avgReach, avgImp,
            platformPerf.size(), contentPerf.size()
        );
    }

    private interface KeyFn {
        String key(SocialMediaPost p);
    }

    private static List<GroupMetrics> aggregateBy(List<SocialMediaPost> posts, KeyFn keyFn) {
        Map<String, List<SocialMediaPost>> grouped = posts.stream()
            .collect(Collectors.groupingBy(keyFn::key, LinkedHashMap::new, Collectors.toList()));
        List<GroupMetrics> list = new ArrayList<>();
        for (var e : grouped.entrySet()) {
            List<SocialMediaPost> g = e.getValue();
            double avgL = g.stream().mapToDouble(p -> p.likes).average().orElse(0);
            double avgC = g.stream().mapToDouble(p -> p.comments).average().orElse(0);
            double avgS = g.stream().mapToDouble(p -> p.shares).average().orElse(0);
            double[] engs = g.stream().mapToDouble(p -> p.totalEngagement).sorted().toArray();
            double avgE = Arrays.stream(engs).average().orElse(0);
            double medE = percentile(engs, 50);
            double avgR = g.stream().mapToDouble(p -> p.engagementRate).average().orElse(0);
            list.add(new GroupMetrics(e.getKey(), g.size(), avgL, avgC, avgS, avgE, medE, avgR));
        }
        list.sort((a, b) -> Double.compare(b.avgEngagement(), a.avgEngagement()));
        return list;
    }

    private static void writeGroupCsv(String filename, String keyCol, List<GroupMetrics> rows) throws IOException {
        List<String[]> csv = rows.stream().map(g -> new String[] {
            g.key(),
            String.valueOf(g.count()),
            String.format("%.2f", g.avgLikes()),
            String.format("%.2f", g.avgComments()),
            String.format("%.2f", g.avgShares()),
            String.format("%.2f", g.avgEngagement()),
            String.format("%.2f", g.medianEngagement()),
            String.format("%.2f", g.avgEngagementRate())
        }).toList();
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve(filename),
            new String[] {
                keyCol, "Total_Posts", "Average_Likes", "Average_Comments",
                "Average_Shares", "Average_Engagement", "Median_Engagement", "Average_Engagement_Rate"
            },
            csv
        );
    }

    private static double percentile(double[] sorted, double p) {
        double idx = (p / 100.0) * (sorted.length - 1);
        int lo = (int) Math.floor(idx);
        int hi = (int) Math.ceil(idx);
        if (lo == hi) return sorted[lo];
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (idx - lo);
    }
}
