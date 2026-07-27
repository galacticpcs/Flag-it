package com.galactic.flagit;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.logging.Level;
import java.util.stream.Collectors;

public class ReportHistoryCommand implements CommandExecutor, TabCompleter {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("flagit.history")) {
            sender.sendMessage(getMessage("no-permission"));
            return true;
        }
        if (args.length < 1) {
            sender.sendMessage(getMessage("history-usage"));
            return true;
        }

        String targetName = args[0];

        // Matches the storage check used by the other commands, so a dropped
        // connection does not silently fall back to reading the log file.
        boolean useDatabase = DatabaseManager.isDatabaseStorage();

        Bukkit.getScheduler().runTaskAsynchronously(Main.getInstance(), () -> {
            int count = useDatabase
                    ? DatabaseManager.getReportCount(targetName)
                    : countFromLogFile(targetName);

            Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
                if (count < 0) {
                    sender.sendMessage("§cError reading reports log!");
                    return;
                }
                sender.sendMessage("§6" + targetName + " §7has been reported §6" + count + " §7time(s).");
            });
        });

        return true;
    }

    private int countFromLogFile(String targetName) {
        File logFile = new File(Main.getInstance().getDataFolder(), "reports.log");
        if (!logFile.exists()) return 0;

        int count = 0;
        String marker = ("| Reported: " + targetName + " |").toLowerCase();
        try (BufferedReader reader = new BufferedReader(new FileReader(logFile))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.toLowerCase().contains(marker)) {
                    count++;
                }
            }
        } catch (IOException e) {
            Main.getInstance().getLogger().log(Level.SEVERE, "Failed to read reports log", e);
            return -1;
        }
        return count;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase().startsWith(partial))
                    .collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    private String getMessage(String key) {
        String msg = Main.getInstance().getConfig().getString("messages." + key);
        return msg != null ? msg : "§cMissing message: " + key;
    }
}
