package com.socialmedia.service;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Pure Java Graphics2D chart rendering engine for generating high-resolution PNG charts.
 */
public final class ChartService {
    private static final Color BG = Color.WHITE;
    private static final Color PLOT_BG = new Color(250, 251, 253);
    private static final Color GRID = new Color(224, 230, 238);
    private static final Color AXIS = new Color(75, 85, 99);
    private static final Color TITLE_COLOR = new Color(25, 45, 75);
    private static final Color[] PALETTE = {
        new Color(45, 105, 165),
        new Color(39, 174, 96),
        new Color(230, 126, 34),
        new Color(142, 68, 173),
        new Color(231, 76, 60),
        new Color(22, 160, 133)
    };

    private ChartService() {}

    private static Graphics2D createCanvas(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(BG);
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        return g;
    }

    private static void savePng(BufferedImage img, Path outPath) throws IOException {
        Files.createDirectories(outPath.getParent());
        ImageIO.write(img, "png", outPath.toFile());
    }

    private static void drawTitleAndAxes(
        Graphics2D g, int w, int h, int left, int top, int pw, int ph,
        String title, String xLabel, String yLabel
    ) {
        g.setColor(PLOT_BG);
        g.fillRect(left, top, pw, ph);
        g.setColor(AXIS);
        g.setStroke(new BasicStroke(1.2f));
        g.drawRect(left, top, pw, ph);

        g.setColor(TITLE_COLOR);
        g.setFont(new Font("SansSerif", Font.BOLD, 18));
        FontMetrics fmTitle = g.getFontMetrics();
        g.drawString(title, Math.max(20, (w - fmTitle.stringWidth(title)) / 2), 34);

        g.setColor(AXIS);
        g.setFont(new Font("SansSerif", Font.BOLD, 13));
        FontMetrics fmX = g.getFontMetrics();
        g.drawString(xLabel, left + (pw - fmX.stringWidth(xLabel)) / 2, h - 18);

        AffineTransform orig = g.getTransform();
        g.rotate(-Math.PI / 2);
        g.drawString(yLabel, -(top + ph / 2 + fmX.stringWidth(yLabel) / 2), 22);
        g.setTransform(orig);
    }

    public static void drawBarChart(
        Path outPath, String title, String xLabel, String yLabel,
        List<String> labels, double[] values
    ) throws IOException {
        int w = 960, h = 560;
        int left = 85, right = 35, top = 60, bottom = 95;
        int pw = w - left - right, ph = h - top - bottom;

        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = createCanvas(img);
        drawTitleAndAxes(g, w, h, left, top, pw, ph, title, xLabel, yLabel);

        double maxVal = Arrays.stream(values).max().orElse(1.0);
        if (maxVal <= 0) maxVal = 1.0;
        maxVal *= 1.12;

        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        for (int t = 0; t <= 5; t++) {
            double v = maxVal * t / 5.0;
            int y = top + ph - (int) Math.round((t / 5.0) * ph);
            g.setColor(GRID);
            g.drawLine(left + 1, y, left + pw - 1, y);
            g.setColor(AXIS);
            String tick = formatNumber(v);
            g.drawString(tick, left - g.getFontMetrics().stringWidth(tick) - 8, y + 4);
        }

        int n = labels.size();
        int slot = pw / Math.max(1, n);
        int barW = Math.max(16, Math.min(72, (int) (slot * 0.62)));

        for (int i = 0; i < n; i++) {
            int barH = (int) Math.round((values[i] / maxVal) * ph);
            int x = left + i * slot + (slot - barW) / 2;
            int y = top + ph - barH;
            g.setColor(PALETTE[i % PALETTE.length]);
            g.fillRoundRect(x, y, barW, barH, 6, 6);

            g.setColor(TITLE_COLOR);
            g.setFont(new Font("SansSerif", Font.BOLD, 11));
            String valStr = formatNumber(values[i]);
            g.drawString(valStr, x + (barW - g.getFontMetrics().stringWidth(valStr)) / 2, y - 6);

            g.setColor(AXIS);
            g.setFont(new Font("SansSerif", Font.PLAIN, 12));
            String lbl = labels.get(i);
            if (lbl.length() > 14) lbl = lbl.substring(0, 12) + "..";
            g.drawString(lbl, x + (barW - g.getFontMetrics().stringWidth(lbl)) / 2, top + ph + 20);
        }
        g.dispose();
        savePng(img, outPath);
    }

    public static void drawHorizontalBarChart(
        Path outPath, String title, String xLabel,
        List<String> labels, double[] values
    ) throws IOException {
        int w = 1020, h = 640;
        int left = 270, right = 60, top = 60, bottom = 65;
        int pw = w - left - right, ph = h - top - bottom;

        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = createCanvas(img);
        drawTitleAndAxes(g, w, h, left, top, pw, ph, title, xLabel, "");

        double maxVal = Arrays.stream(values).max().orElse(1.0);
        if (maxVal <= 0) maxVal = 1.0;
        maxVal *= 1.15;

        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        for (int t = 0; t <= 5; t++) {
            double v = maxVal * t / 5.0;
            int x = left + (int) Math.round((t / 5.0) * pw);
            g.setColor(GRID);
            g.drawLine(x, top + 1, x, top + ph - 1);
            g.setColor(AXIS);
            String tick = String.format("%.3f", v);
            g.drawString(tick, x - g.getFontMetrics().stringWidth(tick) / 2, top + ph + 18);
        }

        int n = labels.size();
        int slot = ph / Math.max(1, n);
        int barH = Math.max(12, (int) (slot * 0.65));

        for (int i = 0; i < n; i++) {
            int barW = (int) Math.round((values[i] / maxVal) * pw);
            int y = top + i * slot + (slot - barH) / 2;
            g.setColor(new Color(25, 45, 75));
            g.fillRect(left, y, barW, barH);

            g.setColor(AXIS);
            g.setFont(new Font("SansSerif", Font.PLAIN, 11));
            String lbl = labels.get(i);
            if (lbl.length() > 34) lbl = lbl.substring(0, 32) + "..";
            g.drawString(lbl, left - g.getFontMetrics().stringWidth(lbl) - 8, y + barH / 2 + 4);

            g.setColor(TITLE_COLOR);
            g.drawString(String.format("%.4f", values[i]), left + barW + 6, y + barH / 2 + 4);
        }
        g.dispose();
        savePng(img, outPath);
    }

    public static void drawHistogram(
        Path outPath, String title, String xLabel, String yLabel,
        double[] data, int bins, Double referenceLine
    ) throws IOException {
        int w = 960, h = 560;
        int left = 85, right = 35, top = 60, bottom = 75;
        int pw = w - left - right, ph = h - top - bottom;

        double min = Arrays.stream(data).min().orElse(0.0);
        double max = Arrays.stream(data).max().orElse(1.0);
        if (max <= min) max = min + 1.0;

        int[] counts = new int[bins];
        double binWidth = (max - min) / bins;
        for (double v : data) {
            int idx = (int) ((v - min) / binWidth);
            if (idx >= bins) idx = bins - 1;
            if (idx < 0) idx = 0;
            counts[idx]++;
        }
        int maxCount = Arrays.stream(counts).max().orElse(1);

        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = createCanvas(img);
        drawTitleAndAxes(g, w, h, left, top, pw, ph, title, xLabel, yLabel);

        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        for (int t = 0; t <= 5; t++) {
            int y = top + ph - (int) Math.round((t / 5.0) * ph);
            g.setColor(GRID);
            g.drawLine(left + 1, y, left + pw - 1, y);
            g.setColor(AXIS);
            String tick = String.valueOf((int) Math.round(maxCount * 1.1 * t / 5.0));
            g.drawString(tick, left - g.getFontMetrics().stringWidth(tick) - 8, y + 4);
        }

        double barSlot = (double) pw / bins;
        for (int i = 0; i < bins; i++) {
            int bh = (int) Math.round((counts[i] / (maxCount * 1.1)) * ph);
            int x = left + (int) Math.round(i * barSlot);
            int bw = Math.max(2, (int) Math.ceil(barSlot) - 1);
            int y = top + ph - bh;
            g.setColor(new Color(45, 105, 165, 210));
            g.fillRect(x, y, bw, bh);
            g.setColor(new Color(25, 45, 75));
            g.drawRect(x, y, bw, bh);
        }

        for (int t = 0; t <= 5; t++) {
            double val = min + (max - min) * (t / 5.0);
            int x = left + (int) Math.round((t / 5.0) * pw);
            g.setColor(AXIS);
            String tick = formatNumber(val);
            g.drawString(tick, x - g.getFontMetrics().stringWidth(tick) / 2, top + ph + 18);
        }

        if (referenceLine != null && referenceLine >= min && referenceLine <= max) {
            int rx = left + (int) Math.round(((referenceLine - min) / (max - min)) * pw);
            g.setColor(Color.RED);
            g.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 0, new float[]{6}, 0));
            g.drawLine(rx, top, rx, top + ph);
        }

        g.dispose();
        savePng(img, outPath);
    }

    public static void drawLineChart(
        Path outPath, String title, String xLabel, String yLabel,
        List<String> xLabels, List<String> seriesNames, List<double[]> seriesValues
    ) throws IOException {
        int w = 1040, h = 580;
        int left = 95, right = 40, top = 60, bottom = 100;
        int pw = w - left - right, ph = h - top - bottom;

        double minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        for (double[] arr : seriesValues) {
            for (double v : arr) {
                if (!Double.isNaN(v)) {
                    minY = Math.min(minY, v);
                    maxY = Math.max(maxY, v);
                }
            }
        }
        if (!Double.isFinite(minY)) { minY = 0; maxY = 1; }
        double pad = Math.max(1e-6, (maxY - minY) * 0.12);
        minY -= pad;
        maxY += pad;

        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = createCanvas(img);
        drawTitleAndAxes(g, w, h, left, top, pw, ph, title, xLabel, yLabel);

        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        for (int t = 0; t <= 5; t++) {
            double v = minY + (maxY - minY) * t / 5.0;
            int y = top + ph - (int) Math.round((t / 5.0) * ph);
            g.setColor(GRID);
            g.drawLine(left + 1, y, left + pw - 1, y);
            g.setColor(AXIS);
            String tick = formatNumber(v);
            g.drawString(tick, left - g.getFontMetrics().stringWidth(tick) - 8, y + 4);
        }

        int n = xLabels.size();
        int step = Math.max(1, n / 12);
        for (int i = 0; i < n; i += step) {
            int x = left + (n <= 1 ? pw / 2 : (int) Math.round((i / (double) (n - 1)) * pw));
            g.setColor(AXIS);
            String lbl = xLabels.get(i);
            g.drawString(lbl, x - g.getFontMetrics().stringWidth(lbl) / 2, top + ph + 20);
        }

        for (int s = 0; s < seriesValues.size(); s++) {
            double[] vals = seriesValues.get(s);
            Color col = PALETTE[s % PALETTE.length];
            g.setColor(col);
            g.setStroke(new BasicStroke(2.4f));
            int prevX = -1, prevY = -1;
            for (int i = 0; i < vals.length; i++) {
                if (Double.isNaN(vals[i])) {
                    prevX = -1;
                    continue;
                }
                int x = left + (n <= 1 ? pw / 2 : (int) Math.round((i / (double) (n - 1)) * pw));
                int y = top + ph - (int) Math.round(((vals[i] - minY) / (maxY - minY)) * ph);
                if (prevX >= 0) {
                    g.drawLine(prevX, prevY, x, y);
                }
                g.fillOval(x - 3, y - 3, 6, 6);
                prevX = x;
                prevY = y;
            }
        }

        // Legend
        if (seriesNames.size() > 1) {
            int lx = left + 14;
            int ly = top + 16;
            g.setFont(new Font("SansSerif", Font.BOLD, 12));
            for (int s = 0; s < seriesNames.size(); s++) {
                g.setColor(PALETTE[s % PALETTE.length]);
                g.fillRect(lx, ly - 9, 14, 4);
                g.setColor(TITLE_COLOR);
                g.drawString(seriesNames.get(s), lx + 20, ly);
                lx += 20 + g.getFontMetrics().stringWidth(seriesNames.get(s)) + 20;
            }
        }

        g.dispose();
        savePng(img, outPath);
    }

    public static void drawScatterWithDiagonal(
        Path outPath, String title, String xLabel, String yLabel,
        double[] xVals, double[] yVals
    ) throws IOException {
        int w = 880, h = 600;
        int left = 85, right = 40, top = 60, bottom = 75;
        int pw = w - left - right, ph = h - top - bottom;

        double min = Math.min(Arrays.stream(xVals).min().orElse(0), Arrays.stream(yVals).min().orElse(0));
        double max = Math.max(Arrays.stream(xVals).max().orElse(1), Arrays.stream(yVals).max().orElse(1));
        if (max <= min) max = min + 1;

        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = createCanvas(img);
        drawTitleAndAxes(g, w, h, left, top, pw, ph, title, xLabel, yLabel);

        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        for (int t = 0; t <= 5; t++) {
            double v = min + (max - min) * t / 5.0;
            int y = top + ph - (int) Math.round((t / 5.0) * ph);
            int x = left + (int) Math.round((t / 5.0) * pw);
            g.setColor(GRID);
            g.drawLine(left + 1, y, left + pw - 1, y);
            g.drawLine(x, top + 1, x, top + ph - 1);
            g.setColor(AXIS);
            String lbl = formatNumber(v);
            g.drawString(lbl, left - g.getFontMetrics().stringWidth(lbl) - 8, y + 4);
            g.drawString(lbl, x - g.getFontMetrics().stringWidth(lbl) / 2, top + ph + 18);
        }

        g.setColor(new Color(45, 105, 165, 90));
        for (int i = 0; i < xVals.length; i++) {
            int px = left + (int) Math.round(((xVals[i] - min) / (max - min)) * pw);
            int py = top + ph - (int) Math.round(((yVals[i] - min) / (max - min)) * ph);
            g.fillOval(px - 2, py - 2, 5, 5);
        }

        // Perfect prediction diagonal
        g.setColor(Color.RED);
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 0, new float[]{8}, 0));
        g.drawLine(left, top + ph, left + pw, top);

        g.dispose();
        savePng(img, outPath);
    }

    public static void drawBoxplot(
        Path outPath, String title, String xLabel, String yLabel,
        List<String> groupNames, List<double[]> groups
    ) throws IOException {
        int w = 960, h = 580;
        int left = 85, right = 35, top = 60, bottom = 80;
        int pw = w - left - right, ph = h - top - bottom;

        double globalMin = Double.POSITIVE_INFINITY, globalMax = Double.NEGATIVE_INFINITY;
        for (double[] gArr : groups) {
            for (double v : gArr) {
                globalMin = Math.min(globalMin, v);
                globalMax = Math.max(globalMax, v);
            }
        }
        double rangePad = Math.max(1.0, (globalMax - globalMin) * 0.08);
        globalMin -= rangePad;
        globalMax += rangePad;

        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = createCanvas(img);
        drawTitleAndAxes(g, w, h, left, top, pw, ph, title, xLabel, yLabel);

        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        for (int t = 0; t <= 5; t++) {
            double v = globalMin + (globalMax - globalMin) * t / 5.0;
            int y = top + ph - (int) Math.round((t / 5.0) * ph);
            g.setColor(GRID);
            g.drawLine(left + 1, y, left + pw - 1, y);
            g.setColor(AXIS);
            String tick = formatNumber(v);
            g.drawString(tick, left - g.getFontMetrics().stringWidth(tick) - 8, y + 4);
        }

        int n = groupNames.size();
        int slot = pw / Math.max(1, n);
        int boxW = Math.min(80, (int) (slot * 0.45));

        for (int i = 0; i < n; i++) {
            double[] sorted = groups.get(i).clone();
            Arrays.sort(sorted);
            if (sorted.length == 0) continue;

            double q1 = percentile(sorted, 25);
            double med = percentile(sorted, 50);
            double q3 = percentile(sorted, 75);
            double iqr = q3 - q1;
            double lowWhisker = sorted[0];
            for (double v : sorted) {
                if (v >= q1 - 1.5 * iqr) { lowWhisker = v; break; }
            }
            double highWhisker = sorted[sorted.length - 1];
            for (int k = sorted.length - 1; k >= 0; k--) {
                if (sorted[k] <= q3 + 1.5 * iqr) { highWhisker = sorted[k]; break; }
            }

            int cx = left + i * slot + slot / 2;
            int x = cx - boxW / 2;
            int yQ1 = top + ph - (int) Math.round(((q1 - globalMin) / (globalMax - globalMin)) * ph);
            int yQ3 = top + ph - (int) Math.round(((q3 - globalMin) / (globalMax - globalMin)) * ph);
            int yMed = top + ph - (int) Math.round(((med - globalMin) / (globalMax - globalMin)) * ph);
            int yLow = top + ph - (int) Math.round(((lowWhisker - globalMin) / (globalMax - globalMin)) * ph);
            int yHigh = top + ph - (int) Math.round(((highWhisker - globalMin) / (globalMax - globalMin)) * ph);

            g.setColor(AXIS);
            g.setStroke(new BasicStroke(1.5f));
            g.drawLine(cx, yHigh, cx, yQ3);
            g.drawLine(cx, yQ1, cx, yLow);
            g.drawLine(cx - 12, yHigh, cx + 12, yHigh);
            g.drawLine(cx - 12, yLow, cx + 12, yLow);

            g.setColor(PALETTE[i % PALETTE.length]);
            g.fillRect(x, yQ3, boxW, Math.max(2, yQ1 - yQ3));
            g.setColor(TITLE_COLOR);
            g.drawRect(x, yQ3, boxW, Math.max(2, yQ1 - yQ3));

            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(2.2f));
            g.drawLine(x, yMed, x + boxW, yMed);

            g.setColor(AXIS);
            g.setFont(new Font("SansSerif", Font.BOLD, 12));
            String lbl = groupNames.get(i);
            g.drawString(lbl, cx - g.getFontMetrics().stringWidth(lbl) / 2, top + ph + 22);
        }

        g.dispose();
        savePng(img, outPath);
    }

    public static void drawHeatmap(
        Path outPath, String title, String xLabel, String yLabel,
        List<String> rowLabels, List<String> colLabels, double[][] matrix,
        boolean diverging, String valueFormat
    ) throws IOException {
        int w = 1040, h = 700;
        int left = 180, right = 45, top = 65, bottom = 140;
        int pw = w - left - right, ph = h - top - bottom;

        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (double[] r : matrix) {
            for (double v : r) {
                if (!Double.isNaN(v)) {
                    min = Math.min(min, v);
                    max = Math.max(max, v);
                }
            }
        }
        if (diverging) { min = -1.0; max = 1.0; }
        if (max <= min) max = min + 1.0;

        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = createCanvas(img);
        drawTitleAndAxes(g, w, h, left, top, pw, ph, title, xLabel, yLabel);

        int rows = rowLabels.size(), cols = colLabels.size();
        double cw = (double) pw / cols, ch = (double) ph / rows;

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                double val = matrix[r][c];
                Color cellColor = heatColor(val, min, max, diverging);
                int x = left + (int) Math.round(c * cw);
                int y = top + (int) Math.round(r * ch);
                int cellW = (int) Math.ceil(cw);
                int cellH = (int) Math.ceil(ch);

                g.setColor(cellColor);
                g.fillRect(x, y, cellW, cellH);
                g.setColor(Color.WHITE);
                g.drawRect(x, y, cellW, cellH);

                if (!Double.isNaN(val)) {
                    String txt = String.format(valueFormat, val);
                    double norm = (val - min) / (max - min);
                    g.setColor((!diverging && norm > 0.58) || (diverging && Math.abs(val) > 0.55)
                        ? Color.WHITE : TITLE_COLOR);
                    g.setFont(new Font("SansSerif", Font.BOLD, cols > 8 ? 10 : 12));
                    FontMetrics fm = g.getFontMetrics();
                    g.drawString(txt, x + (cellW - fm.stringWidth(txt)) / 2, y + (cellH + fm.getAscent()) / 2 - 2);
                }
            }
        }

        g.setColor(AXIS);
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        for (int r = 0; r < rows; r++) {
            String lbl = rowLabels.get(r);
            int y = top + (int) Math.round((r + 0.5) * ch) + 4;
            g.drawString(lbl, left - g.getFontMetrics().stringWidth(lbl) - 8, y);
        }
        for (int c = 0; c < cols; c++) {
            String lbl = colLabels.get(c);
            int x = left + (int) Math.round((c + 0.5) * cw);
            AffineTransform orig = g.getTransform();
            g.translate(x, top + ph + 10);
            g.rotate(Math.PI / 4);
            g.drawString(lbl, 0, 0);
            g.setTransform(orig);
        }

        g.dispose();
        savePng(img, outPath);
    }

    public static void drawMissingnessHeatmap(
        Path outPath, List<String> colNames, double[] missingRates
    ) throws IOException {
        int w = 1040, h = 540;
        int left = 190, right = 45, top = 60, bottom = 70;
        int pw = w - left - right, ph = h - top - bottom;

        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = createCanvas(img);
        drawTitleAndAxes(g, w, h, left, top, pw, ph,
            "Missing Data Percentage by Column (Raw Dataset)", "Missing Percentage (%)", "");

        int n = colNames.size();
        int slot = pw / Math.max(1, n);
        int barH = Math.max(14, (int) ((ph / (double) Math.max(1, n)) * 0.68));
        int rowSlot = ph / Math.max(1, n);

        for (int i = 0; i < n; i++) {
            double pct = missingRates[i];
            int y = top + i * rowSlot + (rowSlot - barH) / 2;
            int bw = (int) Math.round((pct / 100.0) * pw);

            g.setColor(pct > 20 ? new Color(231, 76, 60) : (pct > 0 ? new Color(230, 126, 34) : new Color(39, 174, 96)));
            g.fillRect(left, y, Math.max(3, bw), barH);

            g.setColor(AXIS);
            g.setFont(new Font("SansSerif", Font.PLAIN, 11));
            String lbl = colNames.get(i);
            g.drawString(lbl, left - g.getFontMetrics().stringWidth(lbl) - 8, y + barH / 2 + 4);

            g.setColor(TITLE_COLOR);
            g.drawString(String.format("%.2f%%", pct), left + Math.max(3, bw) + 8, y + barH / 2 + 4);
        }

        g.dispose();
        savePng(img, outPath);
    }

    private static Color heatColor(double val, double min, double max, boolean diverging) {
        if (Double.isNaN(val)) return Color.LIGHT_GRAY;
        if (diverging) {
            double t = Math.max(-1.0, Math.min(1.0, val));
            if (t >= 0) {
                int r = (int) (245 - t * 35);
                int gr = (int) (245 - t * 170);
                int b = (int) (245 - t * 175);
                return new Color(clamp(r), clamp(gr), clamp(b));
            } else {
                double a = -t;
                int r = (int) (245 - a * 185);
                int gr = (int) (245 - a * 120);
                int b = (int) (245 - a * 20);
                return new Color(clamp(r), clamp(gr), clamp(b));
            }
        }
        double norm = Math.max(0.0, Math.min(1.0, (val - min) / (max - min)));
        int r = (int) (238 - norm * 213);
        int gr = (int) (245 - norm * 145);
        int b = (int) (250 - norm * 85);
        return new Color(clamp(r), clamp(gr), clamp(b));
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static double percentile(double[] sorted, double p) {
        double idx = (p / 100.0) * (sorted.length - 1);
        int lo = (int) Math.floor(idx);
        int hi = (int) Math.ceil(idx);
        if (lo == hi) return sorted[lo];
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (idx - lo);
    }

    private static String formatNumber(double v) {
        if (Math.abs(v) >= 1_000_000) return String.format("%.2fM", v / 1_000_000.0);
        if (Math.abs(v) >= 1_000) return String.format("%,.0f", v);
        if (Math.abs(v - Math.round(v)) < 1e-6) return String.valueOf((long) Math.round(v));
        return String.format("%.1f", v);
    }
}
