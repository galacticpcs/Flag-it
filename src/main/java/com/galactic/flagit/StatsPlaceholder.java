package com.galactic.flagit;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class StatsPlaceholder extends PlaceholderExpansion {

    private record CachedCount(int count, long fetchedAt) {}

    private static final long CACHE_TTL_MS = 30_000L;
    private static final long CACHE_EVICT_MS = 600_000L;

    // Placeholder requests happen on the main thread, often every tick, so the
    // count is served from cache and refreshed asynchronously in the background.
    private final ConcurrentHashMap<UUID, CachedCount> cache = new ConcurrentHashMap<>();

    @Override
    public String getIdentifier() {
        return "flagit";
    }

    @Override
    public String getAuthor() {
        return "Nolan";
    }

    @Override
    public String getVersion() {
        return Main.getInstance().getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onPlaceholderRequest(Player player, String identifier) {
        if (player == null) return "";
        if (!identifier.equals("timesreported")) return null;
        if (!DatabaseManager.isDatabaseStorage()) return "N/A";

        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        CachedCount cached = cache.get(uuid);

        if (cached == null || now - cached.fetchedAt() >= CACHE_TTL_MS) {
            // Stamp the entry before scheduling so repeated requests in the same
            // tick do not queue a task each.
            cache.put(uuid, new CachedCount(cached != null ? cached.count() : 0, now));
            scheduleRefresh(uuid, player.getName());
        }

        CachedCount current = cache.get(uuid);
        return String.valueOf(current != null ? current.count() : 0);
    }

    private void scheduleRefresh(UUID uuid, String name) {
        Main plugin = Main.getInstance();
        if (plugin == null || !plugin.isEnabled()) return;

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            int count = DatabaseManager.getReportCount(name);
            long now = System.currentTimeMillis();
            cache.put(uuid, new CachedCount(count, now));
            cache.entrySet().removeIf(e -> now - e.getValue().fetchedAt() > CACHE_EVICT_MS);
        });
    }
}
