package com.galactic.flagit;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;

public class ReportViewCommand implements CommandExecutor, TabCompleter {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("flagit.view")) {
            sender.sendMessage(getMessage("no-permission"));
            return true;
        }

        if (!DatabaseManager.isDatabaseStorage()) {
            sender.sendMessage(getMessage("storage-required"));
            return true;
        }

        if (args.length < 1) {
            sender.sendMessage(getMessage("view-usage"));
            return true;
        }

        int id;
        try {
            id = Integer.parseInt(args[0]);
        } catch (NumberFormatException e) {
            sender.sendMessage(getMessage("view-usage"));
            return true;
        }

        Bukkit.getScheduler().runTaskAsynchronously(Main.getInstance(), () -> {
            Report report = DatabaseManager.getReportById(id);
            int totalReports = report != null
                    ? DatabaseManager.getReportCount(report.reported()) : 0;

            Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
                if (report == null) {
                    sender.sendMessage(getMessage("report-not-found")
                            .replace("{id}", String.valueOf(id)));
                    return;
                }

                String statusColor = getStatusColor(report.status());

                sender.sendMessage("§6§l=== Report #" + report.id() + " ===");
                sender.sendMessage("§7Reporter: §e" + report.reporter());
                sender.sendMessage("§7Reported: §e" + report.reported());
                if (report.category() != null) {
                    sender.sendMessage("§7Category: §b" + report.category());
                }
                sender.sendMessage("§7Reason: §f" + report.reason());
                sender.sendMessage("§7Status: " + statusColor + report.status());
                sender.sendMessage("§7Date: §e" + report.timestamp());
                sender.sendMessage("§7Total Reports Against " + report.reported() + ": §e" + totalReports);
                sender.sendMessage("");

                if (sender instanceof Player p && sender.hasPermission("flagit.admin")) {
                    TextComponent buttons = new TextComponent("");

                    buttons.addExtra(createStatusButton(id, "OPEN", "§a"));
                    buttons.addExtra(new TextComponent(" "));
                    buttons.addExtra(createStatusButton(id, "IN_PROGRESS", "§e"));
                    buttons.addExtra(new TextComponent(" "));
                    buttons.addExtra(createStatusButton(id, "RESOLVED", "§2"));
                    buttons.addExtra(new TextComponent(" "));
                    buttons.addExtra(createStatusButton(id, "DISMISSED", "§8"));

                    p.spigot().sendMessage(buttons);
                }

                sender.sendMessage("§6§l========================");
            });
        });

        return true;
    }

    private TextComponent createStatusButton(int reportId, String status, String color) {
        String displayName = status.replace("_", " ");
        TextComponent btn = new TextComponent(color + "[" + displayName + "]");
        btn.setClickEvent(new ClickEvent(
                ClickEvent.Action.RUN_COMMAND,
                "/flagit status " + reportId + " " + status.toLowerCase()));
        btn.setHoverEvent(new HoverEvent(
                HoverEvent.Action.SHOW_TEXT,
                new ComponentBuilder("§7Set status to " + displayName).create()));
        return btn;
    }

    private String getStatusColor(String status) {
        if (status == null) return "§7";
        return switch (status.toUpperCase()) {
            case "OPEN" -> "§a";
            case "IN_PROGRESS" -> "§e";
            case "RESOLVED" -> "§2";
            case "DISMISSED" -> "§8";
            default -> "§7";
        };
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return Collections.emptyList();
    }

    private String getMessage(String key) {
        String msg = Main.getInstance().getConfig().getString("messages." + key);
        return msg != null ? msg : "§cMissing message: " + key;
    }
}
