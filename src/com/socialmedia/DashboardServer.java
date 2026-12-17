package com.socialmedia;

import com.socialmedia.config.ProjectConfig;
import com.socialmedia.util.CsvUtils;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.BindException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Full-stack Java HTTP Server serving the frontend/ web app, REST APIs, charts, and downloads.
 * Run after Main.java: http://localhost:8080
 */
public class DashboardServer {
    private static List<String[]> cachedPosts;

    public static void main(String[] args) throws Exception {
        int requestedPort = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        if (!Files.exists(ProjectConfig.FEATURE_ENGINEERED_PATH)) {
            System.err.println("Processed dataset not found! Run com.socialmedia.Main first.");
            System.exit(1);
        }
        if (!Files.exists(ProjectConfig.FRONTEND_DIR.resolve("index.html"))) {
            System.err.println("Frontend directory not found at: " + ProjectConfig.FRONTEND_DIR);
            System.exit(1);
        }

        cachedPosts = CsvUtils.readCsv(ProjectConfig.FEATURE_ENGINEERED_PATH);

        HttpServer server = null;
        int port = requestedPort;
        for (int attempt = 0; attempt < 11; attempt++) {
            try {
                // Bind dual-stack wildcard so both localhost (::1 / 127.0.0.1) and 127.0.0.1 work on macOS
                server = HttpServer.create(new InetSocketAddress(port), 0);
                break;
            } catch (BindException be) {
                System.out.println("Port " + port + " is already in use, trying " + (port + 1) + "...");
                port++;
            }
        }
        if (server == null) {
            throw new IOException("Could not bind to any port from " + requestedPort + " to " + (port - 1));
        }

        server.createContext("/", DashboardServer::handleStaticFrontend);
        server.createContext("/api/data", DashboardServer::handleData);
        server.createContext("/api/reports", DashboardServer::handleReports);
        server.createContext("/api/predict", DashboardServer::handlePredict);
        server.createContext("/charts/", ex -> handleFileFromDir(ex, ProjectConfig.CHARTS_DIR, "/charts/", "image/png"));
        server.createContext("/submission/", ex -> handleSubmission(ex));
        server.createContext("/report", DashboardServer::handleFullReport);
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();

        System.out.println("======================================================================");
        System.out.println("Java Full-Stack Analytics Frontend running at: http://localhost:" + port);
        System.out.println("Alternate URL                                : http://127.0.0.1:" + port);
        System.out.println("Standalone HTML Report at                    : http://localhost:" + port + "/report");
        System.out.println("Keep this terminal open while viewing the dashboard (Ctrl+C to stop).");
        System.out.println("======================================================================");
    }

    private static void handleStaticFrontend(HttpExchange ex) throws IOException {
        String reqPath = ex.getRequestURI().getPath();
        if ("/".equals(reqPath) || reqPath.isEmpty()) {
            reqPath = "/index.html";
        }
        if (reqPath.contains("..")) {
            sendBytes(ex, 403, "text/plain", "Forbidden".getBytes(StandardCharsets.UTF_8));
            return;
        }
        Path target = ProjectConfig.FRONTEND_DIR.resolve(reqPath.substring(1)).normalize();
        if (!target.startsWith(ProjectConfig.FRONTEND_DIR) || !Files.exists(target) || Files.isDirectory(target)) {
            sendBytes(ex, 404, "text/plain", "Not Found".getBytes(StandardCharsets.UTF_8));
            return;
        }
        String contentType = guessContentType(target.getFileName().toString());
        sendBytes(ex, 200, contentType, Files.readAllBytes(target));
    }

    private static void handleData(HttpExchange ex) throws IOException {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 1; i < cachedPosts.size(); i++) {
            String[] r = cachedPosts.get(i);
            if (i > 1) sb.append(',');
            String ts = r[4];
            String ym = ts != null && ts.length() >= 7 ? ts.substring(0, 7) : "";
            sb.append("{\"platform\":\"").append(jsonEsc(r[0]))
                .append("\",\"postType\":\"").append(jsonEsc(r[2]))
                .append("\",\"ym\":\"").append(jsonEsc(ym))
                .append("\",\"likes\":").append(numOrZero(r[5]))
                .append(",\"comments\":").append(numOrZero(r[6]))
                .append(",\"shares\":").append(numOrZero(r[7]))
                .append(",\"imp\":").append(numOrZero(r[8]))
                .append(",\"reach\":").append(numOrZero(r[9]))
                .append(",\"rate\":").append(numOrZero(r[10]))
                .append(",\"gender\":\"").append(jsonEsc(r[12]))
                .append("\",\"sentiment\":\"").append(jsonEsc(r[16]))
                .append("\",\"eng\":").append(numOrZero(r[19]))
                .append(",\"hour\":").append(numOrZero(r[23]))
                .append(",\"weekday\":").append(numOrZero(r[24]))
                .append(",\"tier\":\"").append(jsonEsc(r[26]))
                .append("\",\"ageGroup\":\"").append(jsonEsc(r[27]))
                .append("\"}");
        }
        sb.append(']');
        sendBytes(ex, 200, "application/json; charset=UTF-8", sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void handleReports(HttpExchange ex) throws IOException {
        List<String> charts;
        try (Stream<Path> s = Files.list(ProjectConfig.CHARTS_DIR)) {
            charts = s.filter(p -> p.toString().endsWith(".png")).map(p -> p.getFileName().toString()).sorted().toList();
        }

        StringBuilder sb = new StringBuilder("{");
        appendCsvJsonField(sb, "models", ProjectConfig.REPORTS_DIR.resolve("Model_Performance_Comparison.csv"));
        sb.append(',');
        appendCsvJsonField(sb, "stats", ProjectConfig.REPORTS_DIR.resolve("Statistical_Analysis_Results.csv"));
        sb.append(',');
        appendCsvJsonField(sb, "ci", ProjectConfig.REPORTS_DIR.resolve("Confidence_Interval_Report.csv"));
        sb.append(',');
        appendCsvJsonField(sb, "forecastComparison", ProjectConfig.REPORTS_DIR.resolve("Forecast_Comparison.csv"));
        sb.append(',');
        appendCsvJsonField(sb, "forecast", ProjectConfig.REPORTS_DIR.resolve("Monthly_Forecast_Results.csv"));
        sb.append(',');
        appendCsvJsonField(sb, "decisionSupport", ProjectConfig.REPORTS_DIR.resolve("Decision_Support_Summary.csv"));
        sb.append(',');
        appendCsvJsonField(sb, "insights", ProjectConfig.REPORTS_DIR.resolve("Final_Business_Insights.csv"));
        sb.append(',');
        appendCsvJsonField(sb, "limitations", ProjectConfig.REPORTS_DIR.resolve("Project_Limitations.csv"));
        sb.append(",\"charts\":[");
        for (int i = 0; i < charts.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(jsonEsc(charts.get(i))).append('"');
        }
        sb.append("]}");
        sendBytes(ex, 200, "application/json; charset=UTF-8", sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void handlePredict(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendBytes(ex, 405, "text/plain", "Method Not Allowed".getBytes(StandardCharsets.UTF_8));
            return;
        }
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String platform = extractJsonString(body, "platform");
        String postType = extractJsonString(body, "postType");
        String gender = extractJsonString(body, "audienceGender");
        int hour = extractJsonInt(body, "postHour", 12);
        int weekday = extractJsonInt(body, "postWeekday", 1);
        int age = extractJsonInt(body, "audienceAge", 30);

        double globalSum = 0, segSum = 0, hourSum = 0, daySum = 0, genderSum = 0, ageSum = 0;
        int globalN = 0, segN = 0, hourN = 0, dayN = 0, genderN = 0, ageN = 0;

        for (int i = 1; i < cachedPosts.size(); i++) {
            String[] r = cachedPosts.get(i);
            double eng = Double.parseDouble(numOrZero(r[19]));
            globalSum += eng;
            globalN++;
            if (platform.equalsIgnoreCase(r[0]) && postType.equalsIgnoreCase(r[2])) {
                segSum += eng;
                segN++;
            }
            if ((int) Double.parseDouble(numOrZero(r[23])) == hour) {
                hourSum += eng;
                hourN++;
            }
            if ((int) Double.parseDouble(numOrZero(r[24])) == weekday) {
                daySum += eng;
                dayN++;
            }
            if (gender.equalsIgnoreCase(r[12])) {
                genderSum += eng;
                genderN++;
            }
            int rowAge = (int) Double.parseDouble(numOrZero(r[11]));
            if (Math.abs(rowAge - age) <= 5) {
                ageSum += eng;
                ageN++;
            }
        }

        double globalMean = globalN > 0 ? globalSum / globalN : 0;
        double segMean = segN > 0 ? segSum / segN : globalMean;
        double hourAdj = hourN > 0 ? (hourSum / hourN - globalMean) : 0;
        double dayAdj = dayN > 0 ? (daySum / dayN - globalMean) : 0;
        double genderAdj = genderN > 0 ? (genderSum / genderN - globalMean) : 0;
        double ageAdj = ageN > 0 ? (ageSum / ageN - globalMean) : 0;

        double predicted = segMean + 0.25 * (hourAdj + dayAdj + genderAdj + ageAdj);
        String tier = predicted < 600 ? "Low" : (predicted < 849 ? "Medium" : (predicted < 1100 ? "High" : "Very High"));

        String json = String.format(
            "{\"predictedEngagement\":%.2f,\"expectedTier\":\"%s\",\"matchingSamples\":%d,\"segmentMean\":%.2f,\"globalMean\":%.2f}",
            predicted, tier, segN, segMean, globalMean
        );
        sendBytes(ex, 200, "application/json; charset=UTF-8", json.getBytes(StandardCharsets.UTF_8));
    }

    private static void handleSubmission(HttpExchange ex) throws IOException {
        String name = ex.getRequestURI().getPath().substring("/submission/".length());
        if (name.contains("..") || name.contains("/")) {
            sendBytes(ex, 403, "text/plain", "Forbidden".getBytes(StandardCharsets.UTF_8));
            return;
        }
        Path file = ProjectConfig.SUBMISSION_DIR.resolve(name);
        if (!Files.exists(file)) {
            sendBytes(ex, 404, "text/plain", "Not Found".getBytes(StandardCharsets.UTF_8));
            return;
        }
        ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + name + "\"");
        sendBytes(ex, 200, guessContentType(name), Files.readAllBytes(file));
    }

    private static void handleFileFromDir(HttpExchange ex, Path dir, String prefix, String contentType)
        throws IOException {
        String name = ex.getRequestURI().getPath().substring(prefix.length());
        if (name.contains("..") || name.contains("/")) {
            sendBytes(ex, 403, "text/plain", "Forbidden".getBytes(StandardCharsets.UTF_8));
            return;
        }
        Path file = dir.resolve(name);
        if (!Files.exists(file)) {
            sendBytes(ex, 404, "text/plain", "Not Found".getBytes(StandardCharsets.UTF_8));
            return;
        }
        sendBytes(ex, 200, contentType, Files.readAllBytes(file));
    }

    private static void handleFullReport(HttpExchange ex) throws IOException {
        Path rep = ProjectConfig.REPORTS_DIR.resolve("Social_Media_Capstone_Report.html");
        if (!Files.exists(rep)) {
            sendBytes(ex, 404, "text/plain", "Report not generated yet".getBytes(StandardCharsets.UTF_8));
            return;
        }
        sendBytes(ex, 200, "text/html; charset=UTF-8", Files.readAllBytes(rep));
    }

    private static void appendCsvJsonField(StringBuilder sb, String fieldName, Path csvPath) throws IOException {
        sb.append('"').append(fieldName).append("\":[");
        if (Files.exists(csvPath)) {
            List<String[]> rows = CsvUtils.readCsv(csvPath);
            for (int i = 0; i < rows.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append('[');
                for (int j = 0; j < rows.get(i).length; j++) {
                    if (j > 0) sb.append(',');
                    sb.append('"').append(jsonEsc(rows.get(i)[j])).append('"');
                }
                sb.append(']');
            }
        }
        sb.append(']');
    }

    private static String extractJsonString(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        return m.find() ? m.group(1) : "";
    }

    private static int extractJsonInt(String json, String key, int defVal) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?\\d+)").matcher(json);
        return m.find() ? Integer.parseInt(m.group(1)) : defVal;
    }

    private static String guessContentType(String filename) {
        String lower = filename.toLowerCase();
        if (lower.endsWith(".html")) return "text/html; charset=UTF-8";
        if (lower.endsWith(".css")) return "text/css; charset=UTF-8";
        if (lower.endsWith(".js")) return "application/javascript; charset=UTF-8";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".pptx")) return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
        if (lower.endsWith(".zip")) return "application/zip";
        return "application/octet-stream";
    }

    private static void sendBytes(HttpExchange ex, int status, String contentType, byte[] data) throws IOException {
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.sendResponseHeaders(status, data.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(data);
        }
    }

    private static String jsonEsc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String numOrZero(String s) {
        if (s == null || s.isEmpty()) return "0";
        try {
            Double.parseDouble(s);
            return s;
        } catch (NumberFormatException e) {
            return "0";
        }
    }
}
