package com.socialmedia.service;

import com.socialmedia.config.ProjectConfig;
import com.socialmedia.util.CsvUtils;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Steps 1-13: Dataset download/loading, SHA-256 verification, backup, and comprehensive data audit.
 */
public class DataAcquisitionService {
    private static final DateTimeFormatter TS_FORMAT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss[.SSS]");

    public record AcquisitionResult(
        String[] headers,
        List<String[]> rawRows,
        String sha256,
        int totalMissing,
        int duplicateRows
    ) {}

    public AcquisitionResult acquireAndAudit(boolean forceDownload) throws Exception {
        ProjectConfig.ensureDirectories();
        byte[] rawBytes;

        if (Files.exists(ProjectConfig.RAW_DATASET_PATH) && !forceDownload) {
            rawBytes = Files.readAllBytes(ProjectConfig.RAW_DATASET_PATH);
            System.out.println("Using cached dataset: " + ProjectConfig.RAW_DATASET_PATH);
        } else {
            System.out.println("Downloading dataset from " + ProjectConfig.DATASET_URL + " ...");
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(ProjectConfig.DATASET_URL))
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();
            HttpResponse<byte[]> resp = client.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new IOException("HTTP " + resp.statusCode() + " while downloading dataset");
            }
            rawBytes = resp.body();
            Files.write(ProjectConfig.RAW_DATASET_PATH, rawBytes);
            System.out.println("Dataset downloaded: " + ProjectConfig.RAW_DATASET_PATH);
        }

        String sha256 = computeSha256(rawBytes);
        double sizeKb = rawBytes.length / 1024.0;
        System.out.printf("File size: %.2f KB | SHA-256: %s%n", sizeKb, sha256);

        Files.copy(ProjectConfig.RAW_DATASET_PATH, ProjectConfig.BACKUP_DATASET_PATH,
            StandardCopyOption.REPLACE_EXISTING);
        System.out.println("Backup created: " + ProjectConfig.BACKUP_DATASET_PATH);

        List<String[]> allRows = CsvUtils.readCsv(ProjectConfig.RAW_DATASET_PATH);
        if (allRows.isEmpty()) {
            throw new IllegalStateException("Dataset CSV is empty!");
        }
        String[] headers = allRows.get(0);
        List<String[]> dataRows = allRows.subList(1, allRows.size());
        System.out.printf("Loaded dataset: %,d rows x %d columns%n", dataRows.size(), headers.length);

        return runAudit(headers, dataRows, sha256);
    }

    private AcquisitionResult runAudit(String[] headers, List<String[]> rows, String sha256)
        throws IOException {
        System.out.println("\n========== DATA QUALITY AUDIT ==========");
        int numCols = headers.length;
        int numRows = rows.size();

        int[] missingCounts = new int[numCols];
        List<Set<String>> uniqueSets = new ArrayList<>();
        for (int c = 0; c < numCols; c++) uniqueSets.add(new HashSet<>());

        Set<String> seenRows = new HashSet<>();
        int duplicates = 0;
        int totalMissing = 0;

        for (String[] r : rows) {
            String rowKey = String.join("\u0001", r);
            if (!seenRows.add(rowKey)) duplicates++;

            for (int c = 0; c < numCols; c++) {
                String val = c < r.length ? r[c] : "";
                if (val == null || val.trim().isEmpty()) {
                    missingCounts[c]++;
                    totalMissing++;
                } else {
                    uniqueSets.get(c).add(val.trim());
                }
            }
        }

        List<String[]> dictRows = new ArrayList<>();
        List<String[]> auditRows = new ArrayList<>();
        List<String> colNames = new ArrayList<>();
        double[] missingPcts = new double[numCols];

        for (int c = 0; c < numCols; c++) {
            int nonNull = numRows - missingCounts[c];
            double pct = (missingCounts[c] * 100.0) / numRows;
            missingPcts[c] = pct;
            colNames.add(headers[c]);

            String inferredType = inferColumnType(rows, c);
            dictRows.add(new String[] {
                headers[c], inferredType, String.valueOf(nonNull),
                String.valueOf(missingCounts[c]), String.valueOf(uniqueSets.get(c).size())
            });
            auditRows.add(new String[] {
                headers[c], inferredType, String.valueOf(numRows),
                String.valueOf(nonNull), String.valueOf(missingCounts[c]),
                String.format("%.2f", pct), String.valueOf(uniqueSets.get(c).size())
            });
        }

        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Preliminary_Data_Dictionary.csv"),
            new String[] {"Column Name", "Data Type", "Non-Null Count", "Missing Count", "Unique Values"},
            dictRows
        );
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Complete_Data_Audit_Report.csv"),
            new String[] {
                "Column", "Data_Type", "Total_Records", "Non_Null_Values",
                "Missing_Values", "Missing_Percentage", "Unique_Values"
            },
            auditRows
        );

        ChartService.drawMissingnessHeatmap(
            ProjectConfig.CHARTS_DIR.resolve("01_missing_values_heatmap.png"),
            colNames,
            missingPcts
        );

        // Numerical outlier & logical consistency audit
        List<String[]> outlierRows = new ArrayList<>();
        List<String[]> logicalRows = new ArrayList<>();
        for (int c = 0; c < numCols; c++) {
            List<Double> nums = new ArrayList<>();
            for (String[] r : rows) {
                if (c < r.length && !r[c].trim().isEmpty()) {
                    try {
                        nums.add(Double.parseDouble(r[c].trim()));
                    } catch (NumberFormatException ignored) {
                        nums.clear();
                        break;
                    }
                }
            }
            if (!nums.isEmpty() && nums.size() >= numRows / 2) {
                double[] arr = nums.stream().mapToDouble(Double::doubleValue).toArray();
                Arrays.sort(arr);
                double q1 = percentile(arr, 25);
                double q3 = percentile(arr, 75);
                double iqr = q3 - q1;
                double low = q1 - 1.5 * iqr;
                double high = q3 + 1.5 * iqr;
                int outliers = 0, zeros = 0, negatives = 0;
                for (double v : arr) {
                    if (v < low || v > high) outliers++;
                    if (v == 0.0) zeros++;
                    if (v < 0.0) negatives++;
                }
                outlierRows.add(new String[] {
                    headers[c], String.format("%.2f", low), String.format("%.2f", high), String.valueOf(outliers)
                });
                logicalRows.add(new String[] {
                    headers[c], String.valueOf(zeros), String.valueOf(negatives),
                    String.format("%.2f", arr[0]), String.format("%.2f", arr[arr.length - 1])
                });
            }
        }
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Outlier_Audit_Report.csv"),
            new String[] {"Column", "Lower_Limit", "Upper_Limit", "Outlier_Count"},
            outlierRows
        );
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Logical_Consistency_Audit.csv"),
            new String[] {"Column", "Zero_Values", "Negative_Values", "Minimum", "Maximum"},
            logicalRows
        );

        // Date validation audit
        List<String[]> dateRows = new ArrayList<>();
        for (int c = 0; c < numCols; c++) {
            String hLower = headers[c].toLowerCase();
            if (hLower.contains("timestamp") || hLower.contains("date")) {
                int valid = 0, invalid = 0;
                LocalDateTime minDt = null, maxDt = null;
                for (String[] r : rows) {
                    String s = c < r.length ? r[c].trim() : "";
                    if (!s.isEmpty()) {
                        try {
                            LocalDateTime dt = LocalDateTime.parse(s, TS_FORMAT);
                            valid++;
                            if (minDt == null || dt.isBefore(minDt)) minDt = dt;
                            if (maxDt == null || dt.isAfter(maxDt)) maxDt = dt;
                        } catch (Exception e) {
                            invalid++;
                        }
                    }
                }
                dateRows.add(new String[] {
                    headers[c], String.valueOf(valid), String.valueOf(invalid),
                    String.valueOf(minDt), String.valueOf(maxDt)
                });
            }
        }
        CsvUtils.writeCsv(
            ProjectConfig.REPORTS_DIR.resolve("Date_Validation_Audit.csv"),
            new String[] {"Column", "Valid_Dates", "Invalid_Dates", "Earliest_Date", "Latest_Date"},
            dateRows
        );

        System.out.printf("Total missing values: %,d | Exact duplicate rows: %,d%n", totalMissing, duplicates);
        return new AcquisitionResult(headers, rows, sha256, totalMissing, duplicates);
    }

    private static String inferColumnType(List<String[]> rows, int col) {
        boolean seenInt = false, seenFloat = false;
        for (int i = 0; i < Math.min(rows.size(), 200); i++) {
            String[] r = rows.get(i);
            if (col >= r.length) continue;
            String v = r[col].trim();
            if (v.isEmpty()) continue;
            try {
                Long.parseLong(v);
                seenInt = true;
            } catch (NumberFormatException e1) {
                try {
                    Double.parseDouble(v);
                    seenFloat = true;
                } catch (NumberFormatException e2) {
                    return "string";
                }
            }
        }
        if (seenFloat) return "double";
        if (seenInt) return "long";
        return "string";
    }

    private static double percentile(double[] sorted, double p) {
        double idx = (p / 100.0) * (sorted.length - 1);
        int lo = (int) Math.floor(idx);
        int hi = (int) Math.ceil(idx);
        if (lo == hi) return sorted[lo];
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (idx - lo);
    }

    private static String computeSha256(byte[] data) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(data);
        StringBuilder sb = new StringBuilder();
        for (byte b : hash) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
