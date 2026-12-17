package com.socialmedia.service;

import com.socialmedia.config.ProjectConfig;
import com.socialmedia.util.PptxBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Steps 81-87: Generates the completed final report (.txt & .html),
 * 12-slide PowerPoint (.pptx) with embedded charts, and submission .zip package.
 */
public class ReportingService {

    public record ReportBundle(Path textReport, Path htmlReport, Path pptxPresentation, Path zipPackage) {}

    public ReportBundle generateAll(
        DataAcquisitionService.AcquisitionResult acq,
        DataCleaningService.CleaningResult clean,
        StatisticalAnalysisService.StatResult stats,
        PredictiveModelingService.ModelingResult modeling,
        ForecastingService.ForecastResult forecast,
        DecisionAnalysisService.DecisionResult decision
    ) throws IOException {
        ProjectConfig.ensureDirectories();
        System.out.println("\n========== REPORTING & PACKAGING ==========");

        Path txtPath = writeFinalTextReport(acq, clean, stats, modeling, forecast, decision);
        Path htmlPath = writeHtmlReport(acq, clean, stats, modeling, forecast, decision);
        Path pptxPath = writePresentation(acq, stats, modeling, forecast, decision);
        Path zipPath = packageOutputs(txtPath, htmlPath, pptxPath);

        return new ReportBundle(txtPath, htmlPath, pptxPath, zipPath);
    }

    private Path writeFinalTextReport(
        DataAcquisitionService.AcquisitionResult acq,
        DataCleaningService.CleaningResult clean,
        StatisticalAnalysisService.StatResult stats,
        PredictiveModelingService.ModelingResult modeling,
        ForecastingService.ForecastResult forecast,
        DecisionAnalysisService.DecisionResult decision
    ) throws IOException {
        var topPlat = decision.platformPerformance().get(0);
        var topCont = decision.contentPerformance().get(0);
        var bestCombo = decision.reliableCombos().get(0);

        StringBuilder platLines = new StringBuilder();
        for (var p : decision.platformPerformance()) {
            platLines.append(String.format(
                "  - %s: %,d posts | Avg Engagement = %.2f | Median = %.1f | Avg Rate = %.2f%%%n",
                p.key(), p.count(), p.avgEngagement(), p.medianEngagement(), p.avgEngagementRate()));
        }

        StringBuilder contLines = new StringBuilder();
        for (var c : decision.contentPerformance()) {
            contLines.append(String.format(
                "  - %s: %,d posts | Avg Engagement = %.2f | Median = %.1f%n",
                c.key(), c.count(), c.avgEngagement(), c.medianEngagement()));
        }

        StringBuilder ciLines = new StringBuilder();
        for (var ci : stats.confidenceRows()) {
            ciLines.append(String.format(
                "  - %s: mean = %.2f, 95%% CI = [%.2f, %.2f] (n = %,d)%n",
                ci.platform(), ci.mean(), ci.ciLower(), ci.ciUpper(), ci.sampleSize()));
        }

        StringBuilder modelLines = new StringBuilder();
        for (var m : modeling.comparisons()) {
            modelLines.append(String.format(
                "  - %s: MAE = %.2f | RMSE = %.2f | R2 = %.4f%n",
                m.modelName(), m.mae(), m.rmse(), m.r2()));
        }

        String seasonalLine = forecast.seasonalMae() != null
            ? String.format("  - Seasonal Naive (12-Month): MAE = %,.2f | RMSE = %,.2f%n",
                forecast.seasonalMae(), forecast.seasonalRmse())
            : "  - Seasonal Naive: Insufficient training months\n";

        String report = """
            SOCIAL MEDIA ENGAGEMENT & CONTENT PERFORMANCE ANALYTICS
            Integrated Decision Analysis and Responsible Reporting (Java 22 Pipeline)
            ========================================================================

            1. EXECUTIVE SUMMARY
            ------------------------------------------------------------------------
            This project executes an end-to-end analytics pipeline over %,d social
            media posts across %d platforms and %d content formats. Total engagement
            reached %,d interactions (mean %.2f per post; mean calculated engagement
            rate %.2f%%).

            Key Verified Outcomes:
            - Highest average engagement platform: %s (%.2f)
            - Highest average engagement format: %s (%.2f)
            - Best platform-content pair (>=30 posts): %s + %s (%.2f avg across %,d posts)
            - Hypothesis test (%s vs %s): %s, stat = %.2f, p = %.4f (%s)
            - Predictive modelling: Random Forest MAE = %.2f vs Dummy Baseline MAE = %.2f (R2 = %.4f)

            2. DATASET DESCRIPTION & DATA QUALITY AUDIT
            ------------------------------------------------------------------------
            - Raw dimensions: %,d rows x %d columns (SHA-256: %s)
            - Exact duplicate rows removed: %,d
            - Remaining missing values after cleaning: %d
            - Identifier coverage: Campaign ID present in %,d rows; Influencer ID in %,d rows.
            - Sentiment coverage: %,d non-null records preserved cleanly as Positive/Neutral/Negative/Unknown.

            3. KPI SUMMARY
            ------------------------------------------------------------------------
            - Total Posts: %,d
            - Total Likes: %,d
            - Total Comments: %,d
            - Total Shares: %,d
            - Total Engagement: %,d
            - Average Engagement per Post: %.2f
            - Average Calculated Engagement Rate: %.2f%%
            - Average Reach: %.2f
            - Average Impressions: %.2f

            4. EXPLORATORY & DECISION ANALYSIS FINDINGS
            ------------------------------------------------------------------------
            Platform Performance:
            %s
            Content Type Performance:
            %s
            Timing Patterns:
            - Highest observed posting hour: %02d:00 (avg engagement %.2f, n = %,d)
            - Highest observed weekday: %s (avg engagement %.2f, n = %,d)

            5. STATISTICAL HYPOTHESIS TESTING
            ------------------------------------------------------------------------
            Comparison (%s n=%,d vs %s n=%,d):
            - Selected test: %s
            - Test statistic: %.4f
            - P-value: %.6f
            - Decision (alpha = 0.05): %s
            - All-platform Kruskal-Wallis H-test: H = %.4f, p = %.6f

            95%% Confidence Intervals for Mean Engagement:
            %s
            6. PREDICTIVE MODELLING (CHRONOLOGICAL 80/20 SPLIT)
            ------------------------------------------------------------------------
            Training rows: %,d | Testing rows: %,d
            %s
            Conclusion: Pre-publication metadata alone yields R2 near 0 across models,
            indicating that richer signals (post text semantics, creator followers, paid spend)
            are required before operational deployment.

            7. MONTHLY ENGAGEMENT FORECASTING
            ------------------------------------------------------------------------
            Span: %s to %s (%d months: %d train / %d test)
              - Naive Forecast: MAE = %,.2f | RMSE = %,.2f
            %s
            8. LIMITATIONS & RESPONSIBLE REPORTING
            ------------------------------------------------------------------------
            - Observational data: associations do not establish causality.
            - Sparse metadata: campaign_id and influencer_id apply only to tagged subsets.
            - Predictive model should not be deployed operationally without stronger predictors.
            - Dataset provenance: https://github.com/abhishek07ma/Social_Media_Engagement_Dashboard
            """.formatted(
            clean.afterRows(), decision.platformCount(), decision.postTypeCount(),
            decision.totalEngagement(), decision.avgEngagement(), decision.avgEngagementRate(),
            topPlat.key(), topPlat.avgEngagement(),
            topCont.key(), topCont.avgEngagement(),
            bestCombo.platform(), bestCombo.postType(), bestCombo.avgEngagement(), bestCombo.count(),
            stats.selectedPlatforms().get(0), stats.selectedPlatforms().get(1),
            stats.primaryTestName(), stats.primaryStatistic(), stats.primaryPValue(), stats.primaryDecision(),
            modeling.rfMae(), modeling.baselineMae(), modeling.rfR2(),
            acq.rawRows().size(), acq.headers().length, acq.sha256(),
            clean.removedDuplicates(), clean.remainingMissing(),
            clean.rawCampaignCount(), clean.rawInfluencerCount(), clean.rawSentimentCount(),
            clean.afterRows(), decision.totalLikes(), decision.totalComments(), decision.totalShares(),
            decision.totalEngagement(), decision.avgEngagement(), decision.avgEngagementRate(),
            decision.avgReach(), decision.avgImpressions(),
            platLines.toString(), contLines.toString(),
            decision.bestHour(), decision.bestHourAvg(), decision.bestHourCount(),
            decision.bestWeekday(), decision.bestWeekdayAvg(), decision.bestWeekdayCount(),
            stats.selectedPlatforms().get(0), stats.group1Size(),
            stats.selectedPlatforms().get(1), stats.group2Size(),
            stats.primaryTestName(), stats.primaryStatistic(), stats.primaryPValue(), stats.primaryDecision(),
            stats.kruskalStat(), stats.kruskalPValue(), ciLines.toString(),
            modeling.trainingRows(), modeling.testingRows(), modelLines.toString(),
            forecast.dateStart(), forecast.dateEnd(), forecast.monthlyObservations(),
            forecast.trainMonths(), forecast.testMonths(),
            forecast.naiveMae(), forecast.naiveRmse(), seasonalLine
        );

        Path out = ProjectConfig.REPORTS_DIR.resolve("Social_Media_Capstone_Final_Report.txt");
        Files.writeString(out, report, StandardCharsets.UTF_8);
        System.out.println("Complete text report saved: " + out);
        return out;
    }

    private Path writeHtmlReport(
        DataAcquisitionService.AcquisitionResult acq,
        DataCleaningService.CleaningResult clean,
        StatisticalAnalysisService.StatResult stats,
        PredictiveModelingService.ModelingResult modeling,
        ForecastingService.ForecastResult forecast,
        DecisionAnalysisService.DecisionResult decision
    ) throws IOException {
        List<Path> charts;
        try (Stream<Path> s = Files.list(ProjectConfig.CHARTS_DIR)) {
            charts = s.filter(p -> p.toString().endsWith(".png")).sorted().toList();
        }
        StringBuilder chartHtml = new StringBuilder();
        for (Path ch : charts) {
            String rel = "../charts/" + ch.getFileName().toString();
            String label = ch.getFileName().toString().replace(".png", "").replace('_', ' ');
            chartHtml.append("<div class='chart-card'><h4>").append(label)
                .append("</h4><img src='").append(rel).append("' alt='").append(label).append("'/></div>\n");
        }

        String html = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="UTF-8"/>
              <title>Social Media Engagement Analytics - Final Report</title>
              <style>
                body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; margin: 0; background: #f4f7fb; color: #1f2937; }
                header { background: linear-gradient(135deg, #192D4B, #2D69A5); color: white; padding: 28px 40px; }
                .container { max-width: 1200px; margin: 24px auto; padding: 0 24px; }
                .kpi-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); gap: 16px; margin-bottom: 24px; }
                .kpi { background: white; padding: 18px; border-radius: 10px; box-shadow: 0 2px 8px rgba(0,0,0,0.06); }
                .kpi .lbl { font-size: 13px; color: #6b7280; }
                .kpi .val { font-size: 26px; font-weight: 700; color: #192D4B; margin-top: 6px; }
                .section { background: white; padding: 24px; border-radius: 10px; box-shadow: 0 2px 8px rgba(0,0,0,0.06); margin-bottom: 24px; }
                table { width: 100%%; border-collapse: collapse; margin-top: 12px; }
                th, td { border-bottom: 1px solid #e5e7eb; padding: 10px 12px; text-align: left; }
                th { background: #f8fafc; color: #192D4B; }
                .charts-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(460px, 1fr)); gap: 20px; }
                .chart-card { background: white; padding: 16px; border-radius: 10px; box-shadow: 0 2px 8px rgba(0,0,0,0.06); }
                .chart-card img { width: 100%%; height: auto; border-radius: 6px; }
              </style>
            </head>
            <body>
              <header>
                <h1>Social Media Engagement &amp; Content Performance Analytics</h1>
                <p>Complete Analytical Report (Generated by Java 22 Pipeline)</p>
              </header>
              <div class="container">
                <div class="kpi-grid">
                  <div class="kpi"><div class="lbl">Total Posts</div><div class="val">%,d</div></div>
                  <div class="kpi"><div class="lbl">Total Engagement</div><div class="val">%,d</div></div>
                  <div class="kpi"><div class="lbl">Avg Engagement / Post</div><div class="val">%.2f</div></div>
                  <div class="kpi"><div class="lbl">Avg Engagement Rate</div><div class="val">%.2f%%</div></div>
                  <div class="kpi"><div class="lbl">Random Forest MAE</div><div class="val">%.2f</div></div>
                </div>
                <div class="section">
                  <h2>Statistical &amp; Predictive Modelling Summary</h2>
                  <p><strong>Primary Hypothesis Test (%s vs %s):</strong> %s | Statistic = %.2f | p-value = %.4f (%s)</p>
                  <p><strong>All-Platform Kruskal-Wallis H-Test:</strong> H = %.4f | p-value = %.4f</p>
                  <p><strong>Monthly Forecast (%d observations):</strong> Naive MAE = %,.2f | Seasonal Naive MAE = %s</p>
                </div>
                <div class="section">
                  <h2>Visualizations (%d Generated Charts)</h2>
                  <div class="charts-grid">%s</div>
                </div>
              </div>
            </body>
            </html>
            """.formatted(
            clean.afterRows(), decision.totalEngagement(), decision.avgEngagement(),
            decision.avgEngagementRate(), modeling.rfMae(),
            stats.selectedPlatforms().get(0), stats.selectedPlatforms().get(1),
            stats.primaryTestName(), stats.primaryStatistic(), stats.primaryPValue(), stats.primaryDecision(),
            stats.kruskalStat(), stats.kruskalPValue(),
            forecast.monthlyObservations(), forecast.naiveMae(),
            forecast.seasonalMae() != null ? String.format("%,.2f", forecast.seasonalMae()) : "N/A",
            charts.size(), chartHtml.toString()
        );

        Path out = ProjectConfig.REPORTS_DIR.resolve("Social_Media_Capstone_Report.html");
        Files.writeString(out, html, StandardCharsets.UTF_8);
        System.out.println("Complete HTML report saved: " + out);
        return out;
    }

    private Path writePresentation(
        DataAcquisitionService.AcquisitionResult acq,
        StatisticalAnalysisService.StatResult stats,
        PredictiveModelingService.ModelingResult modeling,
        ForecastingService.ForecastResult forecast,
        DecisionAnalysisService.DecisionResult decision
    ) throws IOException {
        PptxBuilder pptx = new PptxBuilder();
        var topPlat = decision.platformPerformance().get(0);
        var topCont = decision.contentPerformance().get(0);
        var bestCombo = decision.reliableCombos().get(0);
        var ci1 = stats.confidenceRows().get(0);
        var ci2 = stats.confidenceRows().get(1);

        pptx.addTitleSlide(
            "SOCIAL MEDIA ENGAGEMENT & CONTENT PERFORMANCE ANALYTICS",
            "Integrated Decision Analysis and Responsible Reporting\nJava 22 Analytics Capstone Project"
        );

        pptx.addContentSlide("Business Problem", List.of(
            "Social media teams need empirical evidence on which platforms and formats receive stronger engagement.",
            "Post-level metrics reveal patterns across likes, comments, shares, reach, and timing.",
            "This project integrates EDA, hypothesis testing, ML modeling, and monthly forecasting.",
            "Findings are observational and descriptive, not proof of causal impact."
        ), null);

        pptx.addContentSlide("Project Objectives", List.of(
            "Audit, clean, and standardize raw social media post records in Java.",
            "Engineer total engagement, engagement rate, and posting time features.",
            "Compare engagement across platforms, formats, posting hours, and demographics.",
            "Evaluate platform differences using formal hypothesis tests and 95% confidence intervals.",
            "Benchmark predictive regression models chronologically against a dummy baseline.",
            "Explore monthly forecasting and consolidate responsible business recommendations."
        ), null);

        pptx.addContentSlide("Dataset Overview", List.of(
            String.format("Total records: %,d | Columns: %d", acq.rawRows().size(), acq.headers().length),
            String.format("Platforms: %d | Post types: %d", decision.platformCount(), decision.postTypeCount()),
            String.format("Date span: %s to %s", forecast.dateStart(), forecast.dateEnd()),
            "Includes timestamps, likes, comments, shares, reach, impressions, and demographics.",
            "Sparse Campaign and Influencer IDs are handled explicitly without distortion."
        ), ProjectConfig.CHARTS_DIR.resolve("01_missing_values_heatmap.png"));

        pptx.addContentSlide("Data Preparation & KPI Engineering", List.of(
            "Verified SHA-256 checksum, deduplicated rows, and standardized snake_case schema.",
            "Fixed timestamp detection so Sentiment labels (Positive/Neutral/Negative) remain intact.",
            "Computed total_engagement = likes + comments + shares.",
            "Computed engagement_rate = (total_engagement / reach) * 100.",
            "Extracted posting hour, weekday, month, quartile tier, and audience age brackets."
        ), ProjectConfig.CHARTS_DIR.resolve("03_engagement_components.png"));

        pptx.addContentSlide("Engagement Performance Overview", List.of(
            String.format("Total Engagement: %,d", decision.totalEngagement()),
            String.format("Average Engagement per Post: %.2f", decision.avgEngagement()),
            String.format("Average Engagement Rate: %.2f%%", decision.avgEngagementRate()),
            String.format("Top Platform: %s (%.2f avg, %,d posts)", topPlat.key(), topPlat.avgEngagement(), topPlat.count()),
            String.format("Top Content Type: %s (%.2f avg, %,d posts)", topCont.key(), topCont.avgEngagement(), topCont.count())
        ), ProjectConfig.CHARTS_DIR.resolve("02_engagement_distribution.png"));

        pptx.addContentSlide("Platform & Content Findings", List.of(
            String.format("Top combination (>=30 posts): %s + %s", bestCombo.platform(), bestCombo.postType()),
            String.format("Sample size: %,d posts", bestCombo.count()),
            String.format("Average engagement: %.2f | Median: %.1f", bestCombo.avgEngagement(), bestCombo.medianEngagement()),
            "Differences across platform-format pairs are modest in magnitude.",
            "Validate format priorities via controlled A/B campaigns."
        ), ProjectConfig.CHARTS_DIR.resolve("16_platform_content_heatmap.png"));

        pptx.addContentSlide("Statistical Hypothesis Testing", List.of(
            String.format("Compared %s (n=%,d) vs %s (n=%,d)", ci1.platform(), ci1.sampleSize(), ci2.platform(), ci2.sampleSize()),
            String.format("Test used: %s", stats.primaryTestName()),
            String.format("Statistic: %.1f | p-value: %.4f (%s)", stats.primaryStatistic(), stats.primaryPValue(), stats.primaryDecision()),
            String.format("95%% CI %s: [%.2f, %.2f]", ci1.platform(), ci1.ciLower(), ci1.ciUpper()),
            String.format("95%% CI %s: [%.2f, %.2f]", ci2.platform(), ci2.ciLower(), ci2.ciUpper()),
            String.format("All-platform Kruskal-Wallis: H = %.3f, p = %.4f", stats.kruskalStat(), stats.kruskalPValue())
        ), ProjectConfig.CHARTS_DIR.resolve("10_platform_engagement_boxplot.png"));

        pptx.addContentSlide("Predictive Modelling", List.of(
            String.format("Chronological split: %,d train / %,d test", modeling.trainingRows(), modeling.testingRows()),
            String.format("Baseline Dummy Mean MAE: %.2f", modeling.baselineMae()),
            String.format("Random Forest MAE: %.2f | RMSE: %.2f", modeling.rfMae(), modeling.rfRmse()),
            String.format("Random Forest R2: %.4f", modeling.rfR2()),
            "Pre-publication metadata alone has near-zero predictive power.",
            "Do not deploy operationally without creator/content features."
        ), ProjectConfig.CHARTS_DIR.resolve("11_actual_vs_predicted.png"));

        String seasonalStr = forecast.seasonalMae() != null
            ? String.format("Seasonal Naive MAE: %,.2f | RMSE: %,.2f", forecast.seasonalMae(), forecast.seasonalRmse())
            : "Seasonal Naive: Insufficient training months";
        pptx.addContentSlide("Monthly Engagement Forecasting", List.of(
            String.format("Series: %d months (%s to %s)", forecast.monthlyObservations(), forecast.dateStart(), forecast.dateEnd()),
            String.format("Train: %d months | Test: %d months", forecast.trainMonths(), forecast.testMonths()),
            String.format("Naive Forecast MAE: %,.2f | RMSE: %,.2f", forecast.naiveMae(), forecast.naiveRmse()),
            seasonalStr,
            "Short series limits confidence in long-horizon seasonality."
        ), ProjectConfig.CHARTS_DIR.resolve("15_monthly_forecast_comparison.png"));

        pptx.addContentSlide("Recommendations & Responsible Reporting", List.of(
            "Use platform and format summaries as exploratory guidance for pilot A/B tests.",
            "Focus creative testing on top-performing formats and peak posting hours.",
            "Do not deploy the predictive model without richer text/creator/budget predictors.",
            "Continue benchmarking monthly forecasts against naive baselines.",
            "Separate observational correlation from causal claims and protect audience privacy."
        ), null);

        pptx.addContentSlide("Conclusion & Future Work", List.of(
            "Built a complete, dependency-free Java 22 analytics pipeline runnable in VS Code.",
            String.format("%s, %s, and %s-%s led average engagement.", topPlat.key(), topCont.key(), bestCombo.platform(), bestCombo.postType()),
            "Statistical testing confirms engagement differences across platforms are modest.",
            "Future work: NLP text features on post content, follower history, and longer time series."
        ), null);

        Path pptxPath = ProjectConfig.SUBMISSION_DIR.resolve("Social_Media_Capstone_Final_Presentation.pptx");
        pptx.save(pptxPath);
        System.out.println("Complete PowerPoint saved: " + pptxPath);
        return pptxPath;
    }

    private Path packageOutputs(Path txtReport, Path htmlReport, Path pptxPath) throws IOException {
        Path zipPath = ProjectConfig.SUBMISSION_DIR.resolve("Social_Media_Capstone_Outputs.zip");
        List<Path> toZip = new ArrayList<>();
        toZip.add(ProjectConfig.RAW_DATASET_PATH);
        toZip.add(ProjectConfig.CLEANED_DATASET_PATH);
        toZip.add(ProjectConfig.FEATURE_ENGINEERED_PATH);
        toZip.add(txtReport);
        toZip.add(htmlReport);
        toZip.add(pptxPath);

        try (Stream<Path> s = Files.list(ProjectConfig.REPORTS_DIR)) {
            s.filter(p -> p.toString().endsWith(".csv")).sorted().forEach(toZip::add);
        }
        try (Stream<Path> s = Files.list(ProjectConfig.CHARTS_DIR)) {
            s.filter(p -> p.toString().endsWith(".png")).sorted().forEach(toZip::add);
        }

        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            for (Path p : toZip) {
                if (Files.exists(p)) {
                    String entryName = ProjectConfig.BASE_DIR.relativize(p).toString().replace("\\", "/");
                    zos.putNextEntry(new ZipEntry(entryName));
                    zos.write(Files.readAllBytes(p));
                    zos.closeEntry();
                }
            }
        }
        System.out.println("Submission package created: " + zipPath);
        return zipPath;
    }
}
