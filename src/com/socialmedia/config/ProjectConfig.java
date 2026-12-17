package com.socialmedia.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Central configuration for project directories, file paths, and constants.
 */
public final class ProjectConfig {
    public static final Path BASE_DIR = Paths.get("").toAbsolutePath();

    public static final Path DATA_DIR = BASE_DIR.resolve("data");
    public static final Path RAW_DATA_DIR = DATA_DIR.resolve("raw");
    public static final Path PROCESSED_DATA_DIR = DATA_DIR.resolve("processed");

    public static final Path OUTPUT_DIR = BASE_DIR.resolve("outputs");
    public static final Path CHARTS_DIR = OUTPUT_DIR.resolve("charts");
    public static final Path REPORTS_DIR = OUTPUT_DIR.resolve("reports");
    public static final Path SUBMISSION_DIR = OUTPUT_DIR.resolve("submission");
    public static final Path FRONTEND_DIR = BASE_DIR.resolve("frontend");

    public static final String DATASET_URL =
        "https://raw.githubusercontent.com/abhishek07ma/Social_Media_Engagement_Dashboard/main/Social_Media_Engagement.csv";

    public static final Path RAW_DATASET_PATH = RAW_DATA_DIR.resolve("Social_Media_Engagement_Original.csv");
    public static final Path BACKUP_DATASET_PATH = RAW_DATA_DIR.resolve("Original_Dataset_Backup.csv");

    public static final Path CLEANED_DATASET_PATH =
        PROCESSED_DATA_DIR.resolve("Social_Media_Engagement_Cleaned.csv");
    public static final Path PROVISIONAL_CLEANED_PATH =
        PROCESSED_DATA_DIR.resolve("Social_Media_Engagement_Provisional_Cleaned.csv");
    public static final Path FEATURE_ENGINEERED_PATH =
        PROCESSED_DATA_DIR.resolve("Social_Media_Feature_Engineered.csv");

    public static final long RANDOM_SEED = 42L;

    private ProjectConfig() {}

    public static void ensureDirectories() throws IOException {
        Files.createDirectories(RAW_DATA_DIR);
        Files.createDirectories(PROCESSED_DATA_DIR);
        Files.createDirectories(CHARTS_DIR);
        Files.createDirectories(REPORTS_DIR);
        Files.createDirectories(SUBMISSION_DIR);
    }
}
