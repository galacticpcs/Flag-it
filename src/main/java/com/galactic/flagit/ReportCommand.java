package com.galactic.flagit;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public class ReportCommand implements CommandExecutor, TabCompleter {

    private record RecentReport(String target, long timestamp) {}

    private static final ConcurrentHashMap<UUID, RecentReport> recentReports = new ConcurrentHashMap<>();

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(getMessage("players-only"));
            return true;
        }

        if (!player.hasPermission("flagit.report")) {
            sender.sendMessage(getMessage("no-permission"));
            return true;
        }

        List<String> categories = Main.getInstance().getConfig().getStringList("categories");
        boolean categoriesEnabled = categories != null && !categories.isEmpty();

        int minArgs = categoriesEnabled ? 3 : 2;
        if (args.length < minArgs) {
            sender.sendMessage(getMessage(categoriesEnabled ? "report-usage-categories" : "report-usage"));
            if (categoriesEnabled) {
                sender.sendMessage("§7Categories: §e" + String.join("§7, §e", categories));
            }
            return true;
        }

        String reporter = player.getName();
        String reporterUUID = player.getUniqueId().toString();
        String reporterWorld = player.getWorld().getName();
        UUID reporterId = player.getUniqueId();

        String targetArg = args[0];
        String reportedName;
        String reportedUUID;
        String reportedWorld;

        Player onlineTarget = Bukkit.getPlayer(targetArg);
        if (onlineTarget != null) {
            reportedName = onlineTarget.getName();
            reportedUUID = onlineTarget.getUniqueId().toString();
            reportedWorld = onlineTarget.getWorld().getName();
        } else if (Main.getInstance().getConfig().getBoolean("allow-offline-reports", true)) {
            OfflinePlayer offline = findOfflinePlayer(targetArg);
            if (offline == null) {
                sender.sendMessage(getMessage("player-not-found"));
                return true;
            }
            reportedName = offline.getName() != null ? offline.getName() : targetArg;
            reportedUUID = offline.getUniqueId().toString();
            reportedWorld = "N/A";
        } else {
            sender.sendMessage(getMessage("player-not-found"));
            return true;
        }

        if (reporter.equalsIgnoreCase(reportedName)) {
            sender.sendMessage(getMessage("self-report"));
            return true;
        }

        if (CooldownManager.isOnCooldown(CooldownManager.Type.REPORT, reporterId)) {
            int seconds = CooldownManager.getSecondsLeft(CooldownManager.Type.REPORT, reporterId);
            sender.sendMessage(getMessage("on-cooldown").replace("{seconds}", String.valueOf(seconds)));
            return true;
        }

        if (isDuplicate(reporterId, reportedName)) {
            sender.sendMessage(getMessage("duplicate-report"));
            return true;
        }

        String category = null;
        String reason;

        if (categoriesEnabled) {
            category = args[1].toLowerCase();
            if (!categories.contains(category)) {
                sender.sendMessage(getMessage("invalid-category")
                        .replace("{categories}", String.join(", ", categories)));
                return true;
            }
            reason = sanitize(String.join(" ", Arrays.copyOfRange(args, 2, args.length)));
        } else {
            reason = sanitize(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
        }

        int maxLength = Main.getInstance().getConfig().getInt("max-reason-length", 500);
        if (reason.length() > maxLength) {
            sender.sendMessage(getMessage("reason-too-long").replace("{max}", String.valueOf(maxLength)));
            return true;
        }

        ReportLogger.logPlayerReport(reporter, reportedName, reason, category);

        final String finalCategory = category;
        final String finalReportedName = reportedName;
        final String finalReportedUUID = reportedUUID;
        final String finalReportedWorld = reportedWorld;
        final String finalReason = reason;

        int autoThreshold = Main.getInstance().getConfig().getInt("auto-notify.threshold", 5);
        boolean autoNotify = Main.getInstance().getConfig().getBoolean("auto-notify.enabled", true);

        Bukkit.getScheduler().runTaskAsynchronously(Main.getInstance(), () -> {
            int reportId = DatabaseManager.savePlayerReport(reporter, finalReportedName, finalReason, finalCategory);
            int totalCount = DatabaseManager.getReportCount(finalReportedName);

            DiscordMessenger.sendPlayerReport(
                    reporter, reporterUUID, reporterWorld,
                    finalReportedName, finalReportedUUID, finalReportedWorld,
                    finalReason, finalCategory, totalCount);

            Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
                StaffNotifier.notifyPlayerReport(reporter, finalReportedName, finalReason, reportId);
                if (autoNotify && totalCount > 0 && totalCount >= autoThreshold) {
                    StaffNotifier.notifyThreshold(finalReportedName, totalCount);
                }
            });
        });

        CooldownManager.setCooldown(CooldownManager.Type.REPORT, reporterId);
        recentReports.put(reporterId, new RecentReport(reportedName, System.currentTimeMillis()));

        sender.sendMessage(getMessage("report-submitted"));
        return true;
    }

    // Blocks re-reporting the same player within duplicate-window seconds.
    // Set duplicate-window to 0 to disable the check entirely.
    private boolean isDuplicate(UUID reporterId, String reportedName) {
        long window = Main.getInstance().getConfig().getLong("duplicate-window", 300) * 1000L;
        if (window <= 0) {
            recentReports.clear();
            return false;
        }

        long now = System.currentTimeMillis();
        recentReports.values().removeIf(recent -> now - recent.timestamp() >= window);

        RecentReport recent = recentReports.get(reporterId);
        return recent != null && recent.target().equalsIgnoreCase(reportedName);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> categories = Main.getInstance().getConfig().getStringList("categories");
        boolean categoriesEnabled = categories != null && !categories.isEmpty();

        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase().startsWith(partial))
                    .collect(Collectors.toList());
        }
        if (args.length == 2 && categoriesEnabled) {
            String partial = args[1].toLowerCase();
            return categories.stream()
                    .filter(c -> c.toLowerCase().startsWith(partial))
                    .collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    // Uses the username cache instead of Bukkit.getOfflinePlayers(), which reads
    // every playerdata file on disk and would do so on the main thread.
    private OfflinePlayer findOfflinePlayer(String name) {
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached == null) return null;
        return cached.hasPlayedBefore() || cached.isOnline() ? cached : null;
    }

    private static String sanitize(String input) {
        return input.replace("\n", " ").replace("\r", " ").replace("\t", " ");
    }

    private String getMessage(String key) {
        String msg = Main.getInstance().getConfig().getString("messages." + key);
        return msg != null ? msg : "§cMissing message: " + key;
    }
}
