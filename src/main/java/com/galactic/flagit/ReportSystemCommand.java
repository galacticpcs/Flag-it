package com.galactic.flagit;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

public class ReportSystemCommand implements CommandExecutor, TabCompleter {

    private static final List<String> VALID_STATUSES =
            List.of("open", "in_progress", "resolved", "dismissed");

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("flagit.admin")) {
            sender.sendMessage(getMessage("no-permission"));
            return true;
        }
        if (args.length < 1) {
            sendUsage(sender);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "reload" -> {
                Main.getInstance().reloadConfig();
                // Storage settings may have changed, so rebuild the connection.
                Bukkit.getScheduler().runTaskAsynchronously(Main.getInstance(), DatabaseManager::reload);
                sender.sendMessage(getMessage("config-reloaded"));
            }
            case "status" -> handleStatus(sender, args);
            case "purge" -> handlePurge(sender, args);
            default -> sendUsage(sender);
        }
        return true;
    }

    private void handleStatus(CommandSender sender, String[] args) {
        if (!DatabaseManager.isDatabaseStorage()) {
            sender.sendMessage(getMessage("storage-required"));
            return;
        }
        if (args.length < 3) {
            sender.sendMessage("§eUsage: /flagit status <id> <open|in_progress|resolved|dismissed>");
            return;
        }

        int id;
        try {
            id = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            sender.sendMessage("§cInvalid report ID.");
            return;
        }

        String status = args[2].toLowerCase();
        if (!VALID_STATUSES.contains(status)) {
            sender.sendMessage(getMessage("invalid-status"));
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(Main.getInstance(), () -> {
            boolean success = DatabaseManager.updateReportStatus(id, status);
            Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
                if (success) {
                    sender.sendMessage(getMessage("status-changed")
                            .replace("{id}", String.valueOf(id))
                            .replace("{status}", status.toUpperCase()));
                } else {
                    sender.sendMessage(getMessage("report-not-found")
                            .replace("{id}", String.valueOf(id)));
                }
            });
        });
    }

    private void handlePurge(CommandSender sender, String[] args) {
        if (!DatabaseManager.isDatabaseStorage()) {
            sender.sendMessage(getMessage("storage-required"));
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(getMessage("purge-usage"));
            return;
        }

        if (args[1].equalsIgnoreCase("old")) {
            if (args.length < 3) {
                sender.sendMessage(getMessage("purge-usage"));
                return;
            }
            int days;
            try {
                days = Integer.parseInt(args[2]);
                if (days < 1) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                sender.sendMessage("§cInvalid number of days.");
                return;
            }

            Bukkit.getScheduler().runTaskAsynchronously(Main.getInstance(), () -> {
                int count = DatabaseManager.purgeOldReports(days);
                Bukkit.getScheduler().runTask(Main.getInstance(), () ->
                        sender.sendMessage(getMessage("purge-success")
                                .replace("{count}", String.valueOf(count))));
            });
        } else {
            String playerName = args[1];
            Bukkit.getScheduler().runTaskAsynchronously(Main.getInstance(), () -> {
                int count = DatabaseManager.purgeReportsByPlayer(playerName);
                Bukkit.getScheduler().runTask(Main.getInstance(), () ->
                        sender.sendMessage(getMessage("purge-success")
                                .replace("{count}", String.valueOf(count))));
            });
        }
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage("§6FlagIt Commands:");
        sender.sendMessage("§e/flagit reload §7- Reload the config");
        sender.sendMessage("§e/flagit status <id> <status> §7- Change report status");
        sender.sendMessage("§e/flagit purge <player> §7- Delete all reports for a player");
        sender.sendMessage("§e/flagit purge old <days> §7- Delete reports older than X days");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("flagit.admin")) return Collections.emptyList();

        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            return List.of("reload", "status", "purge").stream()
                    .filter(s -> s.startsWith(partial))
                    .collect(Collectors.toList());
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("purge")) {
            String partial = args[1].toLowerCase();
            List<String> options = new java.util.ArrayList<>(List.of("old"));
            Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
            return options.stream()
                    .filter(s -> s.toLowerCase().startsWith(partial))
                    .collect(Collectors.toList());
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("status")) {
            String partial = args[2].toLowerCase();
            return VALID_STATUSES.stream()
                    .filter(s -> s.startsWith(partial))
                    .collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    private String getMessage(String key) {
        String msg = Main.getInstance().getConfig().getString("messages." + key);
        return msg != null ? msg : "§cMissing message: " + key;
    }
}
