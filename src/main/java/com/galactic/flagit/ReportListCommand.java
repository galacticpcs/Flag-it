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

import java.io.*;
import java.util.*;
import java.util.logging.Level;

public class ReportListCommand implements CommandExecutor, TabCompleter {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("flagit.list")) {
            sender.sendMessage(getMessage("no-permission"));
            return true;
        }

        int page = 1;
        if (args.length >= 1) {
            try {
                page = Integer.parseInt(args[0]);
                if (page < 1) page = 1;
            } catch (NumberFormatException e) {
                sender.sendMessage("§cInvalid page number.");
                return true;
            }
        }

        // Read config on the main thread; FileConfiguration is not thread-safe.
        final int requestedPage = page;
        final int perPage = Math.max(1, Main.getInstance().getConfig().getInt("reports-per-page", 10));

        if (DatabaseManager.isDatabaseStorage()) {
            Bukkit.getScheduler().runTaskAsynchronously(Main.getInstance(),
                    () -> showDatabasePage(sender, requestedPage, perPage));
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(Main.getInstance(),
                    () -> showLogPage(sender, requestedPage, perPage));
        }

        return true;
    }

    private void showDatabasePage(CommandSender sender, int requestedPage, int perPage) {
        int totalReports = DatabaseManager.getTotalReportCount();
        int totalPages = Math.max(1, (int) Math.ceil((double) totalReports / perPage));
        int safePage = Math.min(requestedPage, totalPages);

        List<Report> reports = DatabaseManager.getReports(safePage, perPage);

        Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
            if (reports.isEmpty()) {
                sender.sendMessage(getMessage("reportlist-empty"));
                return;
            }

            sender.sendMessage("§6=== Recent Reports (Page " + safePage + "/" + totalPages + ") ===");

            for (Report r : reports) {
                String statusColor = getStatusColor(r.status());
                String categoryTag = r.category() != null && !r.category().equals("other")
                        ? " §8[§b" + r.category() + "§8]" : "";

                String line = "§7#" + r.id() + " §e" + r.reporter()
                        + " §7→ §e" + r.reported()
                        + categoryTag
                        + " §7- §f" + truncate(r.reason(), 30)
                        + " " + statusColor + "[" + r.status() + "]";

                if (sender instanceof Player p) {
                    TextComponent component = new TextComponent(line);
                    component.setClickEvent(new ClickEvent(
                            ClickEvent.Action.RUN_COMMAND, "/reportview " + r.id()));
                    component.setHoverEvent(new HoverEvent(
                            HoverEvent.Action.SHOW_TEXT,
                            new ComponentBuilder("§7Click to view report #" + r.id()).create()));
                    p.spigot().sendMessage(component);
                } else {
                    sender.sendMessage(line);
                }
            }

            sendFooter(sender, safePage, totalPages);
        });
    }

    private void showLogPage(CommandSender sender, int requestedPage, int perPage) {
        List<String> allLines = readLogLines();

        Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
            if (allLines == null) {
                sender.sendMessage("§cError reading reports log!");
                return;
            }
            if (allLines.isEmpty()) {
                sender.sendMessage(getMessage("reportlist-empty"));
                return;
            }

            int totalPages = Math.max(1, (int) Math.ceil((double) allLines.size() / perPage));
            int safePage = Math.min(requestedPage, totalPages);

            // The log is written oldest-first, so show it newest-first.
            int from = (safePage - 1) * perPage;
            int to = Math.min(from + perPage, allLines.size());

            sender.sendMessage(getMessage("reportlist-header"));
            for (int i = from; i < to; i++) {
                sender.sendMessage("§7" + allLines.get(allLines.size() - 1 - i));
            }

            sendFooter(sender, safePage, totalPages);
        });
    }

    private void sendFooter(CommandSender sender, int currentPage, int totalPages) {
        if (sender instanceof Player p && totalPages > 1) {
            sendPageNavigation(p, currentPage, totalPages);
        } else {
            sender.sendMessage(getMessage("page-footer")
                    .replace("{page}", String.valueOf(currentPage))
                    .replace("{total}", String.valueOf(totalPages)));
        }
    }

    private void sendPageNavigation(Player player, int currentPage, int totalPages) {
        TextComponent nav = new TextComponent("");

        if (currentPage > 1) {
            TextComponent prev = new TextComponent("§e[◀ Previous] ");
            prev.setClickEvent(new ClickEvent(
                    ClickEvent.Action.RUN_COMMAND, "/reportlist " + (currentPage - 1)));
            prev.setHoverEvent(new HoverEvent(
                    HoverEvent.Action.SHOW_TEXT,
                    new ComponentBuilder("§7Go to page " + (currentPage - 1)).create()));
            nav.addExtra(prev);
        }

        nav.addExtra(new TextComponent("§7Page " + currentPage + "/" + totalPages));

        if (currentPage < totalPages) {
            TextComponent next = new TextComponent(" §e[Next ▶]");
            next.setClickEvent(new ClickEvent(
                    ClickEvent.Action.RUN_COMMAND, "/reportlist " + (currentPage + 1)));
            next.setHoverEvent(new HoverEvent(
                    HoverEvent.Action.SHOW_TEXT,
                    new ComponentBuilder("§7Go to page " + (currentPage + 1)).create()));
            nav.addExtra(next);
        }

        player.spigot().sendMessage(nav);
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

    // Returns null if the log could not be read.
    private List<String> readLogLines() {
        File logFile = new File(Main.getInstance().getDataFolder(), "reports.log");
        if (!logFile.exists()) return Collections.emptyList();

        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new FileReader(logFile))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        } catch (IOException e) {
            Main.getInstance().getLogger().log(Level.SEVERE, "Failed to read reports log", e);
            return null;
        }
        return lines;
    }

    private static String truncate(String input, int maxLength) {
        if (input.length() <= maxLength) return input;
        return input.substring(0, maxLength - 3) + "...";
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
