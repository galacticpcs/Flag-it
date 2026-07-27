package com.galactic.flagit;

import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

public class ReportMenuCommand implements CommandExecutor {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(getMessage("players-only"));
            return true;
        }

        if (!player.hasPermission("flagit.menu")) {
            sender.sendMessage(getMessage("no-permission"));
            return true;
        }

        List<String> categories = Main.getInstance().getConfig().getStringList("categories");
        boolean categoriesEnabled = categories != null && !categories.isEmpty();

        player.sendMessage("§6§l=== FlagIt ===");
        player.sendMessage("§7Click a button below:");
        player.sendMessage("");

        String reportSuggest = categoriesEnabled
                ? "/report <player> <category> <reason>"
                : "/report <player> <reason>";

        TextComponent reportBtn = new TextComponent("§c§l[🚨 Report a Player]");
        reportBtn.setClickEvent(new ClickEvent(
                ClickEvent.Action.SUGGEST_COMMAND, reportSuggest));
        reportBtn.setHoverEvent(new HoverEvent(
                HoverEvent.Action.SHOW_TEXT,
                new ComponentBuilder("§7Click to report a player").create()));

        TextComponent bugBtn = new TextComponent("  §e§l[🐛 Report a Bug]");
        bugBtn.setClickEvent(new ClickEvent(
                ClickEvent.Action.SUGGEST_COMMAND, "/bugreport <description>"));
        bugBtn.setHoverEvent(new HoverEvent(
                HoverEvent.Action.SHOW_TEXT,
                new ComponentBuilder("§7Click to report a bug").create()));

        player.spigot().sendMessage(reportBtn, bugBtn);

        if (categoriesEnabled) {
            player.sendMessage("§7Categories: §e" + String.join("§7, §e", categories));
        }

        player.sendMessage("");
        player.sendMessage("§6§l====================");
        return true;
    }

    private String getMessage(String key) {
        String msg = Main.getInstance().getConfig().getString("messages." + key);
        return msg != null ? msg : "§cMissing message: " + key;
    }
}
