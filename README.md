# Social Media Engagement & Content Performance Analytics (Java 22)

Complete, modular **Java 22** analytics project converted from the Colab notebook and ready to build and run in **VS Code** with **zero external library dependencies**.

## Project Structure

```text
Social_Media_Engagement/
├── .vscode/
│   ├── launch.json                      # F5 Run/Debug configurations for VS Code
│   ├── settings.json                    # JDK 22 source & output configuration
│   └── tasks.json                       # One-click javac build task
├── src/com/socialmedia/
│   ├── Main.java                        # End-to-end 9-stage analytics pipeline runner
│   ├── DashboardServer.java             # Built-in Java HTTP server for frontend/ & REST APIs
│   ├── config/ProjectConfig.java        # Workspace paths and constants
│   ├── model/SocialMediaPost.java       # Strongly-typed post record model
│   ├── util/
│   │   ├── CsvUtils.java                # RFC-4180 CSV parser & writer
│   │   └── PptxBuilder.java             # Pure Java OOXML PowerPoint (.pptx) builder
│   └── service/                         # Data audit, cleaning, EDA, stats, ML, forecast, reporting
├── frontend/
│   ├── index.html                       # Multi-view responsive analytics web app
│   ├── css/styles.css                   # Modern dashboard styling & chart lightbox
│   └── js/app.js                        # Real-time filtering, Canvas charts, API integration
├── data/
│   ├── raw/                             # Original & backup CSV files
│   └── processed/                       # Cleaned & feature-engineered CSV files
└── outputs/
    ├── charts/                          # 20 generated PNG charts
    ├── reports/                         # All analysis CSVs + TXT & HTML final reports
    └── submission/                      # Final .pptx presentation & .zip submission bundle
```

## How to Run in VS Code

1. Open `/Users/sriram/Desktop/Social_Media_Engagement` in **VS Code** (recommended extension: *Extension Pack for Java*).
2. Press **F5** (or open Run & Debug) and select **Run Full Analytics Pipeline (Main)** — or run in terminal:
   ```bash
   mkdir -p bin
   /Library/Java/JavaVirtualMachines/jdk-22.jdk/Contents/Home/bin/javac -d bin $(find src -name '*.java')
   /Library/Java/JavaVirtualMachines/jdk-22.jdk/Contents/Home/bin/java -cp bin com.socialmedia.Main
   ```
3. To start the interactive Java web dashboard, press **F5** and select **Run Interactive Web Dashboard**, or run:
   ```bash
   /Library/Java/JavaVirtualMachines/jdk-22.jdk/Contents/Home/bin/java -cp bin com.socialmedia.DashboardServer
   ```
   Then open [http://localhost:8080](http://localhost:8080) in your browser.
