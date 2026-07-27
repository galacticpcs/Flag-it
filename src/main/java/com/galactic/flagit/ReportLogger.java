package com.galactic.flagit;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.logging.Level;

public class ReportLogger {

    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static String getTimestamp() {
        return LocalDateTime.now().format(FORMATTER);
    }

    public static void logPlayerReport(String reporter, String reported, String reason, String category) {
        String safe = sanitizeForLog(reason);
        String categoryTag = (category != null && !category.isEmpty()) ? " | Category: " + category : "";
        String line = "[" + getTimestamp() + "] PLAYER | Reporter: " + reporter
                + " | Reported: " + reported
                + categoryTag
                + " | Reason: " + safe + "\n";
        writeToLog(line);
    }

    public static void logBugReport(String reporter, String description) {
        String safe = sanitizeForLog(description);
        String line = "[" + getTimestamp() + "] BUG | Reporter: " + reporter
                + " | Description: " + safe + "\n";
        writeToLog(line);
    }

    private static void writeToLog(String line) {
        File folder = Main.getInstance().getDataFolder();
        if (!folder.exists()) folder.mkdirs();
        File logFile = new File(folder, "reports.log");
        try (FileWriter fw = new FileWriter(logFile, true)) {
            fw.write(line);
        } catch (IOException e) {
            Main.getInstance().getLogger().log(Level.SEVERE, "Failed to write to reports log", e);
        }
    }

    private static String sanitizeForLog(String input) {
        return input.replace("\n", " ").replace("\r", " ").replace("\t", " ");
    }
}
