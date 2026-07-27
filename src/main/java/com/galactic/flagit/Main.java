package com.galactic.flagit;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.java.JavaPlugin;

public class Main extends JavaPlugin {

    private static Main instance;

    public static Main getInstance() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        getLogger().info("FlagIt enabling...");
        saveDefaultConfig();

        if (getServer().getPluginManager().getPlugin("DiscordSRV") == null) {
            getLogger().severe("DiscordSRV not found! Disabling FlagIt.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        DatabaseManager.connect();

        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new StatsPlaceholder().register();
            getLogger().info("PlaceholderAPI hooked!");
        }

        getServer().getScheduler().runTaskAsynchronously(this, UpdateChecker::check);

        register("report", new ReportCommand());
        register("bugreport", new BugCommand());
        register("flagit", new ReportSystemCommand());
        register("reporthistory", new ReportHistoryCommand());
        register("reportlist", new ReportListCommand());
        register("reportview", new ReportViewCommand());
        register("reportmenu", new ReportMenuCommand());

        getLogger().info("FlagIt enabled!");
    }

    private void register(String name, CommandExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().warning("Command '" + name + "' is missing from plugin.yml and was not registered.");
            return;
        }
        command.setExecutor(executor);
        if (executor instanceof TabCompleter completer) {
            command.setTabCompleter(completer);
        }
    }

    @Override
    public void onDisable() {
        DatabaseManager.disconnect();
        getLogger().info("FlagIt disabled.");
    }
}
