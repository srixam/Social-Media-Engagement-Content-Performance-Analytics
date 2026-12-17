package com.socialmedia.service;

import com.socialmedia.config.ProjectConfig;
import com.socialmedia.model.SocialMediaPost;
import com.socialmedia.util.CsvUtils;

import java.io.IOException;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Steps 64-68: Monthly engagement aggregation and Naive / Seasonal Naive forecasting.
 */
public class ForecastingService {

    public record ForecastResult(
        int monthlyObservations,
        int trainMonths,
        int testMonths,
        String dateStart,
        String dateEnd,
        double naiveMae,
        double naiveRmse,
        Double seasonalMae,
        Double seasonalRmse
    ) {}

    public ForecastResult forecast(List<SocialMediaPost> posts) throws IOException {
        System.out.println("\n========== MONTHLY ENGAGEMENT FORECASTING ==========");

        Map<YearMonth, Double> monthlyTotals = new TreeMap<>();
        for (SocialMediaPost p : posts) {
            if (p.postTimestamp != null) {
                YearMonth ym = YearMonth.from(p.postTimestamp);
                monthlyTotals.merge(ym, p.totalEngagement, Double::sum);
            }
        }

        // Ensure continuous monthly index from min to max month
        List<YearMonth> months = new ArrayList<>();
        List<Double> values = new ArrayList<>();
        YearMonth start = monthlyTotals.keySet().iterator().next();
        YearMonth end = null;
        for (YearMonth ym : monthlyTotals.keySet()) end = ym;
        YearMonth cur = start;
        while (!cur.isAfter(end)) {
            months.add(cur);
            values.add(monthlyTotals.getOrDefault(cur, 0.0));
            cur = cur.plusMonths(1);
        }

        List<String[]> monthlyCsv = new ArrayList<>();
        List<String> xLabels = new ArrayList<>();
        double[] allVals = new double[months.size()];
        for (int i = 0; i < months.size(); i++) {
            String mStr = months.get(i).toString() + "-01";
            xLabels.add(months.get(i).toString());
            allVals[i] = values.get(i);
            monthlyCsv.add(new String[] {mStr, String.format("%.2f", allVals[i])});
        }
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Monthly_Engagement_Data.csv"),
            new String[] {"Month", "Total_Engagement"},
            monthlyCsv
        );

        ChartService.drawLineChart(
            ProjectConfig.CHARTS_DIR.resolve("14_monthly_total_engagement.png"),
            "Monthly Total Social Media Engagement",
            "Month",
            "Total Engagement",
            xLabels,
            List.of("Total Engagement"),
            List.of(allVals)
        );

        int split = (int) (months.size() * 0.80);
        int testLen = months.size() - split;

        double lastTrainVal = values.get(split - 1);
        double[] naivePreds = new double[testLen];
        double[] actualTest = new double[testLen];
        for (int i = 0; i < testLen; i++) {
            actualTest[i] = values.get(split + i);
            naivePreds[i] = lastTrainVal;
        }

        double naiveMae = mae(actualTest, naivePreds);
        double naiveRmse = rmse(actualTest, naivePreds);

        Double seasonalMae = null;
        Double seasonalRmse = null;
        double[] seasonalPreds = new double[testLen];
        boolean hasSeasonal = split >= 12;
        if (hasSeasonal) {
            List<Double> history = new ArrayList<>(values.subList(0, split));
            for (int i = 0; i < testLen; i++) {
                seasonalPreds[i] = history.get(history.size() - 12);
                history.add(actualTest[i]);
            }
            seasonalMae = mae(actualTest, seasonalPreds);
            seasonalRmse = rmse(actualTest, seasonalPreds);
        }

        List<String[]> forecastRows = new ArrayList<>();
        for (int i = 0; i < testLen; i++) {
            String mStr = months.get(split + i).toString() + "-01";
            if (hasSeasonal) {
                forecastRows.add(new String[] {
                    mStr,
                    String.format("%.2f", actualTest[i]),
                    String.format("%.2f", naivePreds[i]),
                    String.format("%.2f", seasonalPreds[i])
                });
            } else {
                forecastRows.add(new String[] {
                    mStr, String.format("%.2f", actualTest[i]), String.format("%.2f", naivePreds[i])
                });
            }
        }
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Monthly_Forecast_Results.csv"),
            hasSeasonal
                ? new String[] {"Month", "Actual", "Naive_Prediction", "Seasonal_Naive_Prediction"}
                : new String[] {"Month", "Actual", "Naive_Prediction"},
            forecastRows
        );

        List<String[]> compRows = new ArrayList<>();
        compRows.add(new String[] {"Naive", String.format("%.2f", naiveMae), String.format("%.2f", naiveRmse)});
        if (hasSeasonal) {
            compRows.add(new String[] {
                "Seasonal Naive (12-Month)", String.format("%.2f", seasonalMae), String.format("%.2f", seasonalRmse)
            });
        }
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Forecast_Comparison.csv"),
            new String[] {"Forecast_Model", "MAE", "RMSE"},
            compRows
        );

        // Plot actual vs forecast across full timeline
        double[] trainSeries = new double[months.size()];
        double[] actualTestSeries = new double[months.size()];
        double[] naiveSeries = new double[months.size()];
        double[] seasonalSeries = new double[months.size()];
        for (int i = 0; i < months.size(); i++) {
            trainSeries[i] = i < split ? allVals[i] : Double.NaN;
            actualTestSeries[i] = i >= split ? allVals[i] : Double.NaN;
            naiveSeries[i] = i >= split ? naivePreds[i - split] : Double.NaN;
            seasonalSeries[i] = (hasSeasonal && i >= split) ? seasonalPreds[i - split] : Double.NaN;
        }
        List<String> names = hasSeasonal
            ? List.of("Training Data", "Actual Test", "Naive Forecast", "Seasonal Naive")
            : List.of("Training Data", "Actual Test", "Naive Forecast");
        List<double[]> series = hasSeasonal
            ? List.of(trainSeries, actualTestSeries, naiveSeries, seasonalSeries)
            : List.of(trainSeries, actualTestSeries, naiveSeries);

        ChartService.drawLineChart(
            ProjectConfig.CHARTS_DIR.resolve("15_monthly_forecast_comparison.png"),
            "Monthly Engagement: Actual vs Forecast",
            "Month",
            "Total Engagement",
            xLabels,
            names,
            series
        );

        System.out.printf("Monthly observations: %d | Test: %d | Naive MAE: %,.2f | Seasonal Naive MAE: %s%n",
            months.size(), testLen, naiveMae, hasSeasonal ? String.format("%,.2f", seasonalMae) : "N/A");

        return new ForecastResult(
            months.size(), split, testLen,
            start.toString() + "-01", end.toString() + "-01",
            naiveMae, naiveRmse, seasonalMae, seasonalRmse
        );
    }

    private static double mae(double[] a, double[] p) {
        double s = 0;
        for (int i = 0; i < a.length; i++) s += Math.abs(a[i] - p[i]);
        return s / a.length;
    }

    private static double rmse(double[] a, double[] p) {
        double s = 0;
        for (int i = 0; i < a.length; i++) {
            double d = a[i] - p[i];
            s += d * d;
        }
        return Math.sqrt(s / a.length);
    }
}
