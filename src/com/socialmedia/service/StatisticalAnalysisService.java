package com.socialmedia.service;

import com.socialmedia.config.ProjectConfig;
import com.socialmedia.model.SocialMediaPost;
import com.socialmedia.util.CsvUtils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Steps 46-53: Normality checks, Mann-Whitney U / Welch t-test, Kruskal-Wallis H-test, and 95% CIs.
 */
public class StatisticalAnalysisService {

    public record StatResult(
        List<String> selectedPlatforms,
        int group1Size,
        int group2Size,
        double normalityP1,
        double normalityP2,
        String primaryTestName,
        double primaryStatistic,
        double primaryPValue,
        String primaryDecision,
        double kruskalStat,
        double kruskalPValue,
        List<ConfidenceRow> confidenceRows
    ) {}

    public record ConfidenceRow(
        String platform,
        int sampleSize,
        double mean,
        double ciLower,
        double ciUpper
    ) {}

    public StatResult analyze(List<SocialMediaPost> posts) throws IOException {
        System.out.println("\n========== STATISTICAL HYPOTHESIS TESTING ==========");

        Map<String, List<SocialMediaPost>> byPlatform = posts.stream()
            .collect(Collectors.groupingBy(p -> p.platform, LinkedHashMap::new, Collectors.toList()));

        List<Map.Entry<String, List<SocialMediaPost>>> sortedPlatforms = byPlatform.entrySet().stream()
            .sorted((a, b) -> Integer.compare(b.getValue().size(), a.getValue().size()))
            .toList();

        String p1 = sortedPlatforms.get(0).getKey();
        String p2 = sortedPlatforms.get(1).getKey();
        double[] g1 = sortedPlatforms.get(0).getValue().stream().mapToDouble(p -> p.totalEngagement).toArray();
        double[] g2 = sortedPlatforms.get(1).getValue().stream().mapToDouble(p -> p.totalEngagement).toArray();

        // Jarque-Bera normality test (chi-square df=2)
        double normP1 = jarqueBeraPValue(g1);
        double normP2 = jarqueBeraPValue(g2);
        double alpha = 0.05;

        String testName;
        double stat;
        double pValue;
        if (normP1 > alpha && normP2 > alpha) {
            testName = "Welch Independent Samples T-Test";
            double[] res = welchTTest(g1, g2);
            stat = res[0];
            pValue = res[1];
        } else {
            testName = "Mann-Whitney U Test";
            double[] res = mannWhitneyU(g1, g2);
            stat = res[0];
            pValue = res[1];
        }
        String decision = pValue < alpha ? "Reject H0" : "Fail to reject H0";

        // All-platform Kruskal-Wallis H-test
        List<double[]> allGroups = sortedPlatforms.stream()
            .map(e -> e.getValue().stream().mapToDouble(p -> p.totalEngagement).toArray())
            .toList();
        double[] kw = kruskalWallis(allGroups);

        List<String[]> statCsv = List.of(
            new String[] {
                p1 + " vs " + p2,
                testName,
                String.format("%.4f", stat),
                String.format("%.6f", pValue),
                String.valueOf(alpha),
                decision
            },
            new String[] {
                "All Platforms (" + sortedPlatforms.stream().map(Map.Entry::getKey).collect(Collectors.joining(", ")) + ")",
                "Kruskal-Wallis H-Test",
                String.format("%.4f", kw[0]),
                String.format("%.6f", kw[1]),
                String.valueOf(alpha),
                kw[1] < alpha ? "Reject H0" : "Fail to reject H0"
            }
        );
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Statistical_Analysis_Results.csv"),
            new String[] {"Comparison", "Test", "Statistic", "P_Value", "Significance_Level", "Decision"},
            statCsv
        );

        // 95% Confidence intervals for all platforms
        List<ConfidenceRow> ciRows = new ArrayList<>();
        List<String[]> ciCsv = new ArrayList<>();
        List<String> boxLabels = new ArrayList<>();
        List<double[]> boxValues = new ArrayList<>();

        for (var entry : sortedPlatforms) {
            double[] vals = entry.getValue().stream().mapToDouble(p -> p.totalEngagement).toArray();
            double mean = mean(vals);
            double sd = stdDev(vals, mean);
            double se = sd / Math.sqrt(vals.length);
            double tCrit = tCritical95(vals.length - 1);
            double margin = tCrit * se;
            ConfidenceRow row = new ConfidenceRow(entry.getKey(), vals.length, mean, mean - margin, mean + margin);
            ciRows.add(row);
            ciCsv.add(new String[] {
                row.platform(),
                String.valueOf(row.sampleSize()),
                String.format("%.2f", row.mean()),
                String.format("%.2f", row.ciLower()),
                String.format("%.2f", row.ciUpper())
            });
            boxLabels.add(entry.getKey());
            boxValues.add(vals);
        }
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Confidence_Interval_Report.csv"),
            new String[] {"Platform", "Sample_Size", "Mean_Engagement", "95%_CI_Lower", "95%_CI_Upper"},
            ciCsv
        );

        ChartService.drawBoxplot(
            ProjectConfig.CHARTS_DIR.resolve("10_platform_engagement_boxplot.png"),
            "Total Engagement Distribution Across Social Media Platforms",
            "Social Media Platform",
            "Total Engagement",
            boxLabels,
            boxValues
        );

        System.out.printf("Primary (%s vs %s): %s | stat=%.2f | p=%.4f (%s)%n",
            p1, p2, testName, stat, pValue, decision);
        System.out.printf("Kruskal-Wallis across all platforms: H=%.4f | p=%.4f%n", kw[0], kw[1]);

        return new StatResult(
            List.of(p1, p2), g1.length, g2.length, normP1, normP2,
            testName, stat, pValue, decision, kw[0], kw[1], ciRows
        );
    }

    private static double jarqueBeraPValue(double[] x) {
        int n = x.length;
        if (n < 3) return 1.0;
        double m = mean(x);
        double m2 = 0, m3 = 0, m4 = 0;
        for (double v : x) {
            double d = v - m;
            double d2 = d * d;
            m2 += d2;
            m3 += d2 * d;
            m4 += d2 * d2;
        }
        m2 /= n;
        m3 /= n;
        m4 /= n;
        if (m2 <= 0) return 1.0;
        double skew = m3 / Math.pow(m2, 1.5);
        double kurt = m4 / (m2 * m2);
        double jb = (n / 6.0) * (skew * skew + 0.25 * (kurt - 3.0) * (kurt - 3.0));
        return Math.exp(-jb / 2.0); // Chi-square(df=2) survival function = exp(-jb/2)
    }

    private static double[] welchTTest(double[] a, double[] b) {
        double m1 = mean(a), m2 = mean(b);
        double v1 = variance(a, m1), v2 = variance(b, m2);
        double se2 = v1 / a.length + v2 / b.length;
        double t = (m1 - m2) / Math.sqrt(se2);
        double p = erfc(Math.abs(t) / Math.sqrt(2.0));
        return new double[] {t, p};
    }

    private static double[] mannWhitneyU(double[] a, double[] b) {
        int n1 = a.length, n2 = b.length;
        int n = n1 + n2;
        double[][] combined = new double[n][2];
        for (int i = 0; i < n1; i++) { combined[i][0] = a[i]; combined[i][1] = 1; }
        for (int i = 0; i < n2; i++) { combined[n1 + i][0] = b[i]; combined[n1 + i][1] = 2; }
        Arrays.sort(combined, Comparator.comparingDouble(o -> o[0]));

        double r1 = 0.0;
        double tieSum = 0.0;
        int i = 0;
        while (i < n) {
            int j = i + 1;
            while (j < n && combined[j][0] == combined[i][0]) j++;
            int count = j - i;
            double avgRank = (i + 1 + j) / 2.0;
            for (int k = i; k < j; k++) {
                if (combined[k][1] == 1) r1 += avgRank;
            }
            if (count > 1) tieSum += (double) count * count * count - count;
            i = j;
        }
        double u1 = r1 - (double) n1 * (n1 + 1) / 2.0;
        double mu = (double) n1 * n2 / 2.0;
        double sigma = Math.sqrt(((double) n1 * n2 / 12.0) * ((n + 1.0) - tieSum / ((double) n * (n - 1))));
        double z = sigma > 0 ? Math.abs(u1 - mu) / sigma : 0.0;
        double p = erfc(z / Math.sqrt(2.0));
        return new double[] {u1, p};
    }

    private static double[] kruskalWallis(List<double[]> groups) {
        int n = groups.stream().mapToInt(g -> g.length).sum();
        double[][] all = new double[n][2];
        int idx = 0;
        for (int g = 0; g < groups.size(); g++) {
            for (double v : groups.get(g)) {
                all[idx][0] = v;
                all[idx][1] = g;
                idx++;
            }
        }
        Arrays.sort(all, Comparator.comparingDouble(o -> o[0]));

        double[] rankSums = new double[groups.size()];
        double tieSum = 0.0;
        int i = 0;
        while (i < n) {
            int j = i + 1;
            while (j < n && all[j][0] == all[i][0]) j++;
            int count = j - i;
            double avgRank = (i + 1 + j) / 2.0;
            for (int k = i; k < j; k++) {
                rankSums[(int) all[k][1]] += avgRank;
            }
            if (count > 1) tieSum += (double) count * count * count - count;
            i = j;
        }

        double sumTerm = 0.0;
        for (int g = 0; g < groups.size(); g++) {
            int ni = groups.get(g).length;
            sumTerm += (rankSums[g] * rankSums[g]) / ni;
        }
        double h = (12.0 / ((double) n * (n + 1))) * sumTerm - 3.0 * (n + 1);
        double tieCorrection = 1.0 - tieSum / ((double) n * n * n - n);
        if (tieCorrection > 0) h /= tieCorrection;

        double df = groups.size() - 1.0;
        double p = chiSquareSurvival(h, df);
        return new double[] {h, p};
    }

    private static double chiSquareSurvival(double x, double df) {
        if (x <= 0) return 1.0;
        return regularizedGammaQ(df / 2.0, x / 2.0);
    }

    private static double regularizedGammaQ(double a, double x) {
        if (x < a + 1.0) {
            double sum = 1.0 / a;
            double term = sum;
            for (int n = 1; n <= 200; n++) {
                term *= x / (a + n);
                sum += term;
                if (Math.abs(term) < Math.abs(sum) * 1e-12) break;
            }
            double p = sum * Math.exp(-x + a * Math.log(x) - logGamma(a));
            return Math.max(0.0, Math.min(1.0, 1.0 - p));
        } else {
            // Continued fraction (Lentz's method)
            double b = x + 1.0 - a;
            double c = 1.0 / 1e-30;
            double d = 1.0 / b;
            double h = d;
            for (int i = 1; i <= 200; i++) {
                double an = -i * (i - a);
                b += 2.0;
                d = an * d + b;
                if (Math.abs(d) < 1e-30) d = 1e-30;
                c = b + an / c;
                if (Math.abs(c) < 1e-30) c = 1e-30;
                d = 1.0 / d;
                double del = d * c;
                h *= del;
                if (Math.abs(del - 1.0) < 1e-12) break;
            }
            return Math.max(0.0, Math.min(1.0, Math.exp(-x + a * Math.log(x) - logGamma(a)) * h));
        }
    }

    private static double logGamma(double z) {
        double[] c = {
            76.18009172947146, -86.50532032941677, 24.01409824083091,
            -1.231739572450155, 0.001208650973866179, -0.000005395239384953
        };
        double x = z, y = z;
        double tmp = x + 5.5;
        tmp -= (x + 0.5) * Math.log(tmp);
        double ser = 1.000000000190015;
        for (double v : c) ser += v / ++y;
        return -tmp + Math.log(2.5066282746310005 * ser / x);
    }

    private static double erfc(double x) {
        // Abramowitz & Stegun 7.1.26 approximation (max error 1.5e-7)
        double t = 1.0 / (1.0 + 0.3275911 * x);
        double poly = t * (0.254829592 + t * (-0.284496736 + t * (1.421413741
            + t * (-1.453152027 + t * 1.061405429))));
        return poly * Math.exp(-x * x);
    }

    private static double tCritical95(int df) {
        if (df >= 1000) return 1.962;
        if (df >= 100) return 1.984;
        if (df >= 30) return 2.042;
        return 2.262;
    }

    private static double mean(double[] arr) {
        double s = 0;
        for (double v : arr) s += v;
        return s / arr.length;
    }

    private static double variance(double[] arr, double m) {
        double s = 0;
        for (double v : arr) s += (v - m) * (v - m);
        return s / Math.max(1, arr.length - 1);
    }

    private static double stdDev(double[] arr, double m) {
        return Math.sqrt(variance(arr, m));
    }
}
