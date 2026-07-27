package com.galactic.flagit;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class UpdateChecker {

    private final JavaPlugin plugin;
    private final String projectId; // immutable Modrinth ID, e.g. "xnErRv6B"
    private final String loader;    // "paper"

    public UpdateChecker(JavaPlugin plugin, String projectId, String loader) {
        this.plugin = plugin;
        this.projectId = projectId;
        this.loader = loader;
    }

    public void check() {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                String url = "https://api.modrinth.com/v2/project/" + projectId
                        + "/version?loaders=[\"" + loader + "\"]";

                HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setRequestMethod("GET");
                conn.setRequestProperty("User-Agent",
                        "FL1GHT/FlagIt/" + plugin.getDescription().getVersion());
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);

                if (conn.getResponseCode() != 200) {
                    plugin.getLogger().warning("Update check failed: HTTP " + conn.getResponseCode());
                    return;
                }

                JsonArray versions;
                try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                    versions = JsonParser.parseReader(reader).getAsJsonArray();
                }

                if (versions.isEmpty()) return;

                // Modrinth returns newest-first
                JsonObject latest = versions.get(0).getAsJsonObject();
                String latestVersion = latest.get("version_number").getAsString();
                String current = plugin.getDescription().getVersion();

                int cmp = compareVersions(latestVersion, current);
                if (cmp > 0) {
                    plugin.getLogger().info("A new version of FlagIt is available: "
                            + latestVersion + " (you have " + current + ")");
                    plugin.getLogger().info("Download: https://modrinth.com/plugin/" + projectId);
                } else if (cmp < 0) {
                    plugin.getLogger().info("Running a development build of FlagIt ("
                            + current + ", latest release is " + latestVersion + ").");
                } else {
                    plugin.getLogger().info("FlagIt is up to date (" + current + ").");
                }

            } catch (Exception e) {
                plugin.getLogger().warning("Update check failed: " + e.getMessage());
            }
        });
    }

    /**
     * Compares two semantic version strings.
     * Returns >0 if a > b, <0 if a < b, 0 if equal.
     * Strips any pre-release/build suffix (e.g. "-SNAPSHOT", "+build") before comparing.
     */
    private int compareVersions(String a, String b) {
        int[] pa = parse(a);
        int[] pb = parse(b);
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int x = i < pa.length ? pa[i] : 0;
            int y = i < pb.length ? pb[i] : 0;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }

    private int[] parse(String version) {
        // Drop leading "v" and anything after "-" or "+"
        String core = version.trim().replaceFirst("^[vV]", "").split("[-+]")[0];
        String[] parts = core.split("\\.");
        int[] nums = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                nums[i] = Integer.parseInt(parts[i].replaceAll("[^0-9]", ""));
            } catch (NumberFormatException e) {
                nums[i] = 0;
            }
        }
        return nums;
    }
}