package com.galactic.flagit;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class BugCommand implements CommandExecutor {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(getMessage("players-only"));
            return true;
        }

        if (!player.hasPermission("flagit.bugreport")) {
            sender.sendMessage(getMessage("no-permission"));
            return true;
        }

        if (args.length < 1) {
            sender.sendMessage(getMessage("bug-usage"));
            return true;
        }

        if (CooldownManager.isOnCooldown(CooldownManager.Type.BUG, player.getUniqueId())) {
            int seconds = CooldownManager.getSecondsLeft(CooldownManager.Type.BUG, player.getUniqueId());
            sender.sendMessage(getMessage("on-cooldown").replace("{seconds}", String.valueOf(seconds)));
            return true;
        }

        String description = sanitize(String.join(" ", args));

        int maxLength = Main.getInstance().getConfig().getInt("max-reason-length", 500);
        if (description.length() > maxLength) {
            sender.sendMessage(getMessage("reason-too-long").replace("{max}", String.valueOf(maxLength)));
            return true;
        }

        String reporter = player.getName();
        String uuid = player.getUniqueId().toString();
        String world = player.getWorld().getName();

        ReportLogger.logBugReport(reporter, description);

        Bukkit.getScheduler().runTaskAsynchronously(Main.getInstance(), () -> {
            DatabaseManager.saveBugReport(reporter, description);
            DiscordMessenger.sendBugReport(reporter, uuid, world, description);

            Bukkit.getScheduler().runTask(Main.getInstance(), () ->
                    StaffNotifier.notifyBugReport(reporter, description));
        });

        CooldownManager.setCooldown(CooldownManager.Type.BUG, player.getUniqueId());

        sender.sendMessage(getMessage("bug-submitted"));
        return true;
    }

    private static String sanitize(String input) {
        return input.replace("\n", " ").replace("\r", " ").replace("\t", " ");
    }

    private String getMessage(String key) {
        String msg = Main.getInstance().getConfig().getString("messages." + key);
        return msg != null ? msg : "§cMissing message: " + key;
    }
}
