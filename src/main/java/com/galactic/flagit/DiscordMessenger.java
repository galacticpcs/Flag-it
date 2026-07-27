package com.galactic.flagit;

import github.scarsz.discordsrv.DiscordSRV;
import github.scarsz.discordsrv.dependencies.jda.api.EmbedBuilder;
import github.scarsz.discordsrv.dependencies.jda.api.entities.TextChannel;
import java.awt.Color;

public class DiscordMessenger {

    private static final int DISCORD_FIELD_MAX = 1024;

    public static void sendPlayerReport(String reporter, String reporterUUID, String reporterWorld,
                                         String reported, String reportedUUID, String reportedWorld,
                                         String reason, String category, int reportCount) {
        Main plugin = Main.getInstance();
        String channelName = plugin.getConfig().getString("channel");
        String footer = plugin.getConfig().getString("footer");
        String staffRoleId = plugin.getConfig().getString("staff-role-id");

        String safeReason = truncate(reason, DISCORD_FIELD_MAX);

        EmbedBuilder embed = new EmbedBuilder();
        embed.setTitle("🚨 PLAYER REPORT");
        embed.setColor(Color.RED);
        embed.addField("Reporter", reporter, true);
        embed.addField("Reporter UUID", reporterUUID, true);
        embed.addField("Reporter World", reporterWorld, true);
        embed.addField("Reported", reported, true);
        embed.addField("Reported UUID", reportedUUID, true);
        embed.addField("Reported World", reportedWorld, true);
        if (category != null && !category.isEmpty()) {
            embed.addField("Category", category, true);
        }
        embed.addField("Reason", safeReason, false);
        if (DatabaseManager.isDatabaseStorage()) {
            embed.addField("Total Reports Against " + reported, String.valueOf(reportCount), true);
        }
        embed.setFooter(footer);

        sendEmbed(channelName, staffRoleId, embed);
    }

    public static void sendBugReport(String reporter, String uuid, String world, String description) {
        Main plugin = Main.getInstance();
        String channelName = plugin.getConfig().getString("channel");
        String footer = plugin.getConfig().getString("footer");
        String staffRoleId = plugin.getConfig().getString("staff-role-id");

        String safeDescription = truncate(description, DISCORD_FIELD_MAX);

        EmbedBuilder embed = new EmbedBuilder();
        embed.setTitle("🐛 BUG REPORT");
        embed.setColor(Color.ORANGE);
        embed.addField("Reporter", reporter, true);
        embed.addField("UUID", uuid, true);
        embed.addField("World", world, true);
        embed.addField("Description", safeDescription, false);
        embed.setFooter(footer);

        sendEmbed(channelName, staffRoleId, embed);
    }

    private static void sendEmbed(String channelName, String staffRoleId, EmbedBuilder embed) {
        try {
            TextChannel channel = DiscordSRV.getPlugin()
                    .getDestinationTextChannelForGameChannelName(channelName);
            if (channel == null) return;

            if (staffRoleId != null && !staffRoleId.isEmpty()) {
                channel.sendMessage("<@&" + staffRoleId + ">").queue();
            }
            channel.sendMessageEmbeds(embed.build()).queue();
        } catch (Exception e) {
            Main.getInstance().getLogger().warning("Failed to send Discord message: " + e.getMessage());
        }
    }

    private static String truncate(String input, int maxLength) {
        if (input.length() <= maxLength) return input;
        return input.substring(0, maxLength - 3) + "...";
    }
}
