package com.galactic.flagit;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;

public class UpdateChecker {

    private static final String API_URL = "https://api.spigotmc.org/legacy/update.php?resource=";

    public static void check() {
        Main plugin = Main.getInstance();
        if (!plugin.getConfig().getBoolean("update-checker", true)) return;

        // No resource ID means the plugin has not been published yet; without a
        // real ID the API just returns an error page.
        int resourceId = plugin.getConfig().getInt("spigot-resource-id", 0);
        if (resourceId <= 0) return;

        String currentVersion = plugin.getDescription().getVersion();

        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) URI.create(API_URL + resourceId).toURL().openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(3000);
            connection.setReadTimeout(3000);

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream()))) {
                String latestVersion = reader.readLine();
                if (latestVersion == null) return;
                latestVersion = latestVersion.trim();

                if (!latestVersion.equals(currentVersion)) {
                    plugin.getLogger().warning(
                            "A new version of FlagIt is available: " + latestVersion
                                    + " (you have " + currentVersion + ")"
                    );
                } else {
                    plugin.getLogger().info("FlagIt is up to date!");
                }
            }
        } catch (Exception e) {
            plugin.getLogger().info("Could not check for updates.");
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
