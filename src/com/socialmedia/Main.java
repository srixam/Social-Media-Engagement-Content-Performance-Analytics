package com.socialmedia;

import com.socialmedia.config.ProjectConfig;
import com.socialmedia.service.DataAcquisitionService;
import com.socialmedia.service.DataCleaningService;
import com.socialmedia.service.DecisionAnalysisService;
import com.socialmedia.service.EdaService;
import com.socialmedia.service.FeatureEngineeringService;
import com.socialmedia.service.ForecastingService;
import com.socialmedia.service.PredictiveModelingService;
import com.socialmedia.service.ReportingService;
import com.socialmedia.service.StatisticalAnalysisService;

/**
 * Main entry point to run the full Social Media Engagement & Content Performance Analytics pipeline in VS Code.
 */
public class Main {
    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");
        boolean forceDownload = false;
        for (String arg : args) {
            if ("--force-download".equalsIgnoreCase(arg)) {
                forceDownload = true;
            }
        }

        try {
            long startMs = System.currentTimeMillis();
            ProjectConfig.ensureDirectories();

            System.out.println("======================================================================");
            System.out.println("SOCIAL MEDIA ENGAGEMENT & CONTENT PERFORMANCE ANALYTICS (JAVA 22)");
            System.out.println("======================================================================");

            // 1. Acquisition & Data Quality Audit
            var acqService = new DataAcquisitionService();
            var acqResult = acqService.acquireAndAudit(forceDownload);

            // 2. Data Cleaning & Standardisation
            var cleanService = new DataCleaningService();
            var cleanResult = cleanService.clean(acqResult);

            // 3. Feature Engineering & KPIs
            var feService = new FeatureEngineeringService();
            var feResult = feService.engineer(cleanResult.posts());

            // 4. Exploratory Data Analysis
            var edaService = new EdaService();
            edaService.runEda(feResult.posts());

            // 5. Statistical Hypothesis Testing
            var statService = new StatisticalAnalysisService();
            var statResult = statService.analyze(feResult.posts());

            // 6. Predictive Modelling (Baseline, Ridge, Random Forest)
            var modelService = new PredictiveModelingService();
            var modelResult = modelService.trainAndEvaluate(feResult.posts());

            // 7. Monthly Engagement Forecasting
            var forecastService = new ForecastingService();
            var forecastResult = forecastService.forecast(feResult.posts());

            // 8. Decision Analysis & Metadata
            var decisionService = new DecisionAnalysisService();
            var decisionResult = decisionService.analyze(feResult.posts(), cleanResult, modelResult);

            // 9. Complete Report, PowerPoint & Submission Package
            var reportService = new ReportingService();
            var bundle = reportService.generateAll(
                acqResult, cleanResult, statResult, modelResult, forecastResult, decisionResult
            );

            double elapsedSec = (System.currentTimeMillis() - startMs) / 1000.0;
            System.out.println("\n======================================================================");
            System.out.printf("PIPELINE COMPLETED SUCCESSFULLY IN %.2f SECONDS%n", elapsedSec);
            System.out.println("======================================================================");
            System.out.println("Text Report   : " + bundle.textReport());
            System.out.println("HTML Report   : " + bundle.htmlReport());
            System.out.println("Presentation  : " + bundle.pptxPresentation());
            System.out.println("Output Zip    : " + bundle.zipPackage());
            System.out.println("Web Dashboard : Run DashboardServer -> http://localhost:8080");
        } catch (Exception e) {
            System.err.println("Pipeline failed: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }
}
