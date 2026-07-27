package com.galactic.flagit;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public class StaffNotifier {

    public static void notifyPlayerReport(String reporter, String reported, String reason, int reportId) {
        Main plugin = Main.getInstance();
        if (!plugin.getConfig().getBoolean("staff-notify.enabled", true)) return;
        String perm = plugin.getConfig().getString("staff-notify.permission", "flagit.staff");

        String msg = getMessage("staff-notify")
                .replace("{reporter}", reporter)
                .replace("{reported}", reported)
                .replace("{reason}", reason);

        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (!staff.hasPermission(perm)) continue;
            if (reportId > 0) {
                TextComponent text = new TextComponent(msg + " ");
                TextComponent viewBtn = new TextComponent("§b[View #" + reportId + "]");
                viewBtn.setClickEvent(new ClickEvent(
                        ClickEvent.Action.RUN_COMMAND, "/reportview " + reportId));
                viewBtn.setHoverEvent(new HoverEvent(
                        HoverEvent.Action.SHOW_TEXT,
                        new ComponentBuilder("§7Click to view report details").create()));
                staff.spigot().sendMessage(text, viewBtn);
            } else {
                staff.sendMessage(msg);
            }
        }
    }

    public static void notifyBugReport(String reporter, String description) {
        Main plugin = Main.getInstance();
        if (!plugin.getConfig().getBoolean("staff-notify.enabled", true)) return;
        String perm = plugin.getConfig().getString("staff-notify.permission", "flagit.staff");

        String msg = getMessage("bug-staff-notify")
                .replace("{reporter}", reporter)
                .replace("{description}", description);

        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (staff.hasPermission(perm)) {
                staff.sendMessage(msg);
            }
        }
    }

    public static void notifyThreshold(String reported, int count) {
        Main plugin = Main.getInstance();
        if (!plugin.getConfig().getBoolean("auto-notify.enabled", true)) return;
        String perm = plugin.getConfig().getString("staff-notify.permission", "flagit.staff");

        String msg = getMessage("auto-notify-alert")
                .replace("{reported}", reported)
                .replace("{count}", String.valueOf(count));

        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (staff.hasPermission(perm)) {
                staff.sendMessage(msg);
            }
        }
    }

    private static String getMessage(String key) {
        String msg = Main.getInstance().getConfig().getString("messages." + key);
        return msg != null ? msg : "§cMissing message: " + key;
    }
}
