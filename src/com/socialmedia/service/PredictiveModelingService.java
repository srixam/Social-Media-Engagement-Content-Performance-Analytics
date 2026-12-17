package com.socialmedia.service;

import com.socialmedia.config.ProjectConfig;
import com.socialmedia.model.SocialMediaPost;
import com.socialmedia.util.CsvUtils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Steps 54-63: Chronological train-test split, Dummy Baseline, Ridge Regression,
 * and pure Java Random Forest Regressor with feature importance and error analysis.
 */
public class PredictiveModelingService {

    public record ModelComparisonRow(String modelName, double mae, double rmse, double r2) {}

    public record FeatureImportanceRow(String featureName, double importance) {}

    public record ModelingResult(
        int modellingRows,
        int trainingRows,
        int testingRows,
        double baselineMae,
        double baselineRmse,
        double baselineR2,
        double rfMae,
        double rfRmse,
        double rfR2,
        double meanSignedError,
        List<ModelComparisonRow> comparisons,
        List<FeatureImportanceRow> topFeatures
    ) {}

    public ModelingResult trainAndEvaluate(List<SocialMediaPost> posts) throws IOException {
        System.out.println("\n========== PREDICTIVE MODELLING ==========");

        List<SocialMediaPost> valid = posts.stream()
            .filter(p -> p.postTimestamp != null && p.totalEngagement >= 0)
            .sorted(Comparator.comparing(p -> p.postTimestamp))
            .toList();

        int n = valid.size();
        int splitIdx = (int) (n * 0.80);
        List<SocialMediaPost> train = valid.subList(0, splitIdx);
        List<SocialMediaPost> test = valid.subList(splitIdx, n);

        System.out.printf("Chronological split -> Train: %,d (%s to %s) | Test: %,d (%s to %s)%n",
            train.size(),
            train.get(0).postTimestamp.toLocalDate(),
            train.get(train.size() - 1).postTimestamp.toLocalDate(),
            test.size(),
            test.get(0).postTimestamp.toLocalDate(),
            test.get(test.size() - 1).postTimestamp.toLocalDate());

        // Build one-hot encoder on training set (min_frequency = 10, matching notebook)
        FeatureEncoder encoder = FeatureEncoder.fit(train, 10);
        double[][] xTrain = encoder.transform(train);
        double[][] xTest = encoder.transform(test);
        double[] yTrain = train.stream().mapToDouble(p -> p.totalEngagement).toArray();
        double[] yTest = test.stream().mapToDouble(p -> p.totalEngagement).toArray();

        // 1. Dummy Mean Baseline
        double trainMean = Arrays.stream(yTrain).average().orElse(0.0);
        double[] dummyPred = new double[yTest.length];
        Arrays.fill(dummyPred, trainMean);
        double[] bMetrics = evalMetrics(yTest, dummyPred);

        // 2. Ridge Regression (L2 regularized OLS)
        double[] ridgePred = fitAndPredictRidge(xTrain, yTrain, xTest, 10.0);
        double[] rMetrics = evalMetrics(yTest, ridgePred);

        // 3. Random Forest Regressor (75 trees, max_depth=12, min_samples_split=10, min_samples_leaf=4)
        RandomForest forest = RandomForest.train(
            xTrain, yTrain, encoder.featureNames,
            75, 12, 10, 4, ProjectConfig.RANDOM_SEED
        );
        double[] rfPred = forest.predict(xTest);
        double[] rfMetrics = evalMetrics(yTest, rfPred);

        List<ModelComparisonRow> comparisons = List.of(
            new ModelComparisonRow("Baseline (Dummy Mean)", bMetrics[0], bMetrics[1], bMetrics[2]),
            new ModelComparisonRow("Ridge Regression", rMetrics[0], rMetrics[1], rMetrics[2]),
            new ModelComparisonRow("Random Forest Regressor", rfMetrics[0], rfMetrics[1], rfMetrics[2])
        );

        List<String[]> compCsv = new ArrayList<>();
        for (var row : comparisons) {
            System.out.printf("%-26s | MAE: %7.2f | RMSE: %7.2f | R2: %7.4f%n",
                row.modelName(), row.mae(), row.rmse(), row.r2());
            compCsv.add(new String[] {
                row.modelName(),
                String.format("%.4f", row.mae()),
                String.format("%.4f", row.rmse()),
                String.format("%.4f", row.r2())
            });
        }
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Model_Performance_Comparison.csv"),
            new String[] {"Model", "MAE", "RMSE", "R2_Score"},
            compCsv
        );

        // Predictions & Error Analysis CSV
        double[] errors = new double[yTest.length];
        double errSum = 0.0;
        List<String[]> predCsv = new ArrayList<>(yTest.length);
        for (int i = 0; i < yTest.length; i++) {
            double err = yTest[i] - rfPred[i];
            errors[i] = err;
            errSum += err;
            double absErr = Math.abs(err);
            String pctErr = yTest[i] > 0 ? String.format("%.2f", (absErr / yTest[i]) * 100.0) : "";
            predCsv.add(new String[] {
                String.format("%.2f", yTest[i]),
                String.format("%.2f", rfPred[i]),
                String.format("%.2f", err),
                String.format("%.2f", absErr),
                pctErr
            });
        }
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Engagement_Predictions.csv"),
            new String[] {"Actual_Engagement", "Predicted_Engagement", "Error", "Absolute_Error", "Percentage_Error"},
            predCsv
        );

        // Charts 11 & 12
        ChartService.drawScatterWithDiagonal(
            ProjectConfig.CHARTS_DIR.resolve("11_actual_vs_predicted.png"),
            "Actual vs Predicted Total Engagement (Random Forest)",
            "Actual Engagement",
            "Predicted Engagement",
            yTest,
            rfPred
        );
        ChartService.drawHistogram(
            ProjectConfig.CHARTS_DIR.resolve("12_prediction_error_distribution.png"),
            "Distribution of Prediction Errors (Actual - Predicted)",
            "Prediction Error",
            "Number of Posts",
            errors,
            40,
            0.0
        );

        // Feature Importances
        List<FeatureImportanceRow> importances = forest.getSortedImportances();
        List<String[]> fiCsv = importances.stream()
            .map(f -> new String[] {f.featureName(), String.format("%.6f", f.importance())})
            .toList();
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Random_Forest_Feature_Importance.csv"),
            new String[] {"Feature", "Importance"},
            fiCsv
        );

        List<FeatureImportanceRow> top15 = importances.subList(0, Math.min(15, importances.size()));
        ChartService.drawHorizontalBarChart(
            ProjectConfig.CHARTS_DIR.resolve("13_feature_importance.png"),
            "Top 15 Random Forest Feature Importances",
            "Importance",
            top15.stream().map(FeatureImportanceRow::featureName).toList(),
            top15.stream().mapToDouble(FeatureImportanceRow::importance).toArray()
        );

        return new ModelingResult(
            n, train.size(), test.size(),
            bMetrics[0], bMetrics[1], bMetrics[2],
            rfMetrics[0], rfMetrics[1], rfMetrics[2],
            errSum / yTest.length,
            comparisons,
            top15
        );
    }

    private static double[] evalMetrics(double[] yTrue, double[] yPred) {
        double absErr = 0, sqErr = 0, sum = 0;
        for (int i = 0; i < yTrue.length; i++) {
            double d = yTrue[i] - yPred[i];
            absErr += Math.abs(d);
            sqErr += d * d;
            sum += yTrue[i];
        }
        double mean = sum / yTrue.length;
        double ssTot = 0;
        for (double y : yTrue) ssTot += (y - mean) * (y - mean);
        double mae = absErr / yTrue.length;
        double rmse = Math.sqrt(sqErr / yTrue.length);
        double r2 = ssTot > 0 ? 1.0 - (sqErr / ssTot) : 0.0;
        return new double[] {mae, rmse, r2};
    }

    private static double[] fitAndPredictRidge(double[][] xTrain, double[] yTrain, double[][] xTest, double alpha) {
        int n = xTrain.length;
        int p = xTrain[0].length;
        int d = p + 1; // +1 for intercept

        double[] means = new double[p];
        double[] stds = new double[p];
        for (int j = 0; j < p; j++) {
            double s = 0;
            for (int i = 0; i < n; i++) s += xTrain[i][j];
            means[j] = s / n;
            double v = 0;
            for (int i = 0; i < n; i++) {
                double diff = xTrain[i][j] - means[j];
                v += diff * diff;
            }
            stds[j] = Math.sqrt(v / n);
            if (stds[j] < 1e-9) stds[j] = 1.0;
        }

        double[][] aMat = new double[d][d];
        double[] bVec = new double[d];
        for (int i = 0; i < n; i++) {
            double[] row = new double[d];
            row[0] = 1.0;
            for (int j = 0; j < p; j++) row[j + 1] = (xTrain[i][j] - means[j]) / stds[j];
            for (int r = 0; r < d; r++) {
                bVec[r] += row[r] * yTrain[i];
                for (int c = r; c < d; c++) {
                    aMat[r][c] += row[r] * row[c];
                }
            }
        }
        for (int r = 0; r < d; r++) {
            for (int c = 0; c < r; c++) aMat[r][c] = aMat[c][r];
            if (r > 0) aMat[r][r] += alpha;
        }

        double[] weights = solveLinearSystem(aMat, bVec);
        double[] preds = new double[xTest.length];
        for (int i = 0; i < xTest.length; i++) {
            double yHat = weights[0];
            for (int j = 0; j < p; j++) {
                yHat += weights[j + 1] * ((xTest[i][j] - means[j]) / stds[j]);
            }
            preds[i] = yHat;
        }
        return preds;
    }

    private static double[] solveLinearSystem(double[][] a, double[] b) {
        int n = b.length;
        for (int i = 0; i < n; i++) {
            int maxRow = i;
            for (int k = i + 1; k < n; k++) {
                if (Math.abs(a[k][i]) > Math.abs(a[maxRow][i])) maxRow = k;
            }
            double[] tmpRow = a[i]; a[i] = a[maxRow]; a[maxRow] = tmpRow;
            double tmpB = b[i]; b[i] = b[maxRow]; b[maxRow] = tmpB;

            double diag = Math.abs(a[i][i]) < 1e-12 ? 1e-12 : a[i][i];
            for (int k = i + 1; k < n; k++) {
                double factor = a[k][i] / diag;
                b[k] -= factor * b[i];
                for (int j = i; j < n; j++) {
                    a[k][j] -= factor * a[i][j];
                }
            }
        }
        double[] x = new double[n];
        for (int i = n - 1; i >= 0; i--) {
            double sum = b[i];
            for (int j = i + 1; j < n; j++) sum -= a[i][j] * x[j];
            x[i] = sum / (Math.abs(a[i][i]) < 1e-12 ? 1e-12 : a[i][i]);
        }
        return x;
    }

    private static class FeatureEncoder {
        final List<String> featureNames = new ArrayList<>();
        final Map<String, List<String>> catVocab = new LinkedHashMap<>();

        static FeatureEncoder fit(List<SocialMediaPost> train, int minFreq) {
            FeatureEncoder enc = new FeatureEncoder();
            enc.featureNames.addAll(List.of("num__post_hour", "num__post_day", "num__post_month", "num__post_weekday", "num__audience_age"));

            String[] catCols = {"platform", "post_type", "audience_gender", "audience_location", "audience_interests"};
            for (String col : catCols) {
                Map<String, Integer> counts = new LinkedHashMap<>();
                for (SocialMediaPost p : train) {
                    String val = getCat(p, col);
                    counts.merge(val, 1, Integer::sum);
                }
                List<String> kept = new ArrayList<>();
                for (var e : counts.entrySet()) {
                    if (e.getValue() >= minFreq) {
                        kept.add(e.getKey());
                        enc.featureNames.add("cat__" + col + "_" + e.getKey());
                    }
                }
                enc.catVocab.put(col, kept);
            }
            return enc;
        }

        double[][] transform(List<SocialMediaPost> rows) {
            int p = featureNames.size();
            double[][] out = new double[rows.size()][p];
            for (int i = 0; i < rows.size(); i++) {
                SocialMediaPost post = rows.get(i);
                out[i][0] = post.postHour;
                out[i][1] = post.postDay;
                out[i][2] = post.postMonth;
                out[i][3] = post.postWeekday;
                out[i][4] = post.audienceAge;

                int idx = 5;
                for (var entry : catVocab.entrySet()) {
                    String val = getCat(post, entry.getKey());
                    for (String cat : entry.getValue()) {
                        out[i][idx++] = cat.equals(val) ? 1.0 : 0.0;
                    }
                }
            }
            return out;
        }

        private static String getCat(SocialMediaPost p, String col) {
            return switch (col) {
                case "platform" -> p.platform;
                case "post_type" -> p.postType;
                case "audience_gender" -> p.audienceGender;
                case "audience_location" -> p.audienceLocation;
                case "audience_interests" -> p.audienceInterests;
                default -> "";
            };
        }
    }

    private static class RandomForest {
        private final List<DecisionTree> trees;
        private final List<String> featureNames;
        private final double[] featureImportances;

        private RandomForest(List<DecisionTree> trees, List<String> featureNames, double[] importances) {
            this.trees = trees;
            this.featureNames = featureNames;
            this.featureImportances = importances;
        }

        static RandomForest train(
            double[][] x, double[] y, List<String> featureNames,
            int nEstimators, int maxDepth, int minSamplesSplit, int minSamplesLeaf, long seed
        ) {
            int n = x.length;
            int p = x[0].length;
            int maxFeatures = Math.max(1, p / 3);
            double[] totalImp = new double[p];
            Random rng = new Random(seed);

            List<DecisionTree> forest = new ArrayList<>(nEstimators);
            for (int t = 0; t < nEstimators; t++) {
                int[] sampleIdx = new int[n];
                for (int i = 0; i < n; i++) sampleIdx[i] = rng.nextInt(n);
                double[] treeImp = new double[p];
                DecisionTree tree = DecisionTree.build(
                    x, y, sampleIdx, maxDepth, minSamplesSplit, minSamplesLeaf, maxFeatures, rng, treeImp
                );
                forest.add(tree);
                for (int j = 0; j < p; j++) totalImp[j] += treeImp[j];
            }

            double impSum = Arrays.stream(totalImp).sum();
            if (impSum > 0) {
                for (int j = 0; j < p; j++) totalImp[j] /= impSum;
            }
            return new RandomForest(forest, featureNames, totalImp);
        }

        double[] predict(double[][] xTest) {
            double[] preds = new double[xTest.length];
            for (int i = 0; i < xTest.length; i++) {
                double sum = 0.0;
                for (DecisionTree tree : trees) sum += tree.predictRow(xTest[i]);
                preds[i] = sum / trees.size();
            }
            return preds;
        }

        List<FeatureImportanceRow> getSortedImportances() {
            List<FeatureImportanceRow> list = new ArrayList<>();
            for (int j = 0; j < featureNames.size(); j++) {
                list.add(new FeatureImportanceRow(featureNames.get(j), featureImportances[j]));
            }
            list.sort((a, b) -> Double.compare(b.importance(), a.importance()));
            return list;
        }
    }

    private static class DecisionTree {
        int featureIdx = -1;
        double threshold;
        double value;
        DecisionTree left;
        DecisionTree right;

        static DecisionTree build(
            double[][] x, double[] y, int[] indices,
            int depthRemaining, int minSplit, int minLeaf, int maxFeatures,
            Random rng, double[] importances
        ) {
            DecisionTree node = new DecisionTree();
            int n = indices.length;
            double sum = 0.0, sumSq = 0.0;
            for (int idx : indices) {
                double val = y[idx];
                sum += val;
                sumSq += val * val;
            }
            node.value = sum / n;
            double totalSse = sumSq - (sum * sum) / n;

            if (depthRemaining <= 0 || n < minSplit || totalSse <= 1e-9) {
                return node;
            }

            int p = x[0].length;
            int[] featPool = new int[p];
            for (int j = 0; j < p; j++) featPool[j] = j;
            for (int j = 0; j < maxFeatures; j++) {
                int swap = j + rng.nextInt(p - j);
                int tmp = featPool[j]; featPool[j] = featPool[swap]; featPool[swap] = tmp;
            }

            int bestFeat = -1;
            double bestThresh = 0.0;
            double bestGain = 0.0;

            for (int k = 0; k < maxFeatures; k++) {
                int f = featPool[k];
                // Determine candidate thresholds (fast path for binary 0/1 one-hot features)
                if (f >= 5) {
                    int leftCount = 0;
                    double leftSum = 0.0;
                    for (int idx : indices) {
                        if (x[idx][f] <= 0.5) {
                            leftCount++;
                            leftSum += y[idx];
                        }
                    }
                    int rightCount = n - leftCount;
                    if (leftCount >= minLeaf && rightCount >= minLeaf) {
                        double rightSum = sum - leftSum;
                        double score = (leftSum * leftSum) / leftCount + (rightSum * rightSum) / rightCount;
                        double gain = score - (sum * sum) / n;
                        if (gain > bestGain) {
                            bestGain = gain;
                            bestFeat = f;
                            bestThresh = 0.5;
                        }
                    }
                } else {
                    double minV = Double.POSITIVE_INFINITY, maxV = Double.NEGATIVE_INFINITY;
                    for (int idx : indices) {
                        double v = x[idx][f];
                        if (v < minV) minV = v;
                        if (v > maxV) maxV = v;
                    }
                    if (maxV - minV < 1e-9) continue;
                    int steps = Math.min(16, (int) (maxV - minV) + 1);
                    for (int s = 1; s < steps; s++) {
                        double thresh = minV + ((maxV - minV) * s) / steps;
                        int leftCount = 0;
                        double leftSum = 0.0;
                        for (int idx : indices) {
                            if (x[idx][f] <= thresh) {
                                leftCount++;
                                leftSum += y[idx];
                            }
                        }
                        int rightCount = n - leftCount;
                        if (leftCount >= minLeaf && rightCount >= minLeaf) {
                            double rightSum = sum - leftSum;
                            double score = (leftSum * leftSum) / leftCount + (rightSum * rightSum) / rightCount;
                            double gain = score - (sum * sum) / n;
                            if (gain > bestGain) {
                                bestGain = gain;
                                bestFeat = f;
                                bestThresh = thresh;
                            }
                        }
                    }
                }
            }

            if (bestFeat == -1) return node;

            int leftCount = 0;
            for (int idx : indices) if (x[idx][bestFeat] <= bestThresh) leftCount++;
            int[] leftIdx = new int[leftCount];
            int[] rightIdx = new int[n - leftCount];
            int li = 0, ri = 0;
            for (int idx : indices) {
                if (x[idx][bestFeat] <= bestThresh) leftIdx[li++] = idx;
                else rightIdx[ri++] = idx;
            }

            importances[bestFeat] += bestGain;
            node.featureIdx = bestFeat;
            node.threshold = bestThresh;
            node.left = build(x, y, leftIdx, depthRemaining - 1, minSplit, minLeaf, maxFeatures, rng, importances);
            node.right = build(x, y, rightIdx, depthRemaining - 1, minSplit, minLeaf, maxFeatures, rng, importances);
            return node;
        }

        double predictRow(double[] row) {
            DecisionTree cur = this;
            while (cur.featureIdx != -1) {
                cur = row[cur.featureIdx] <= cur.threshold ? cur.left : cur.right;
            }
            return cur.value;
        }
    }
}
