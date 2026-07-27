package com.galactic.flagit;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class CooldownManager {

    // Player reports and bug reports are tracked separately so that submitting
    // one does not lock out the other.
    public enum Type { REPORT, BUG }

    private static final Map<Type, ConcurrentHashMap<UUID, Long>> cooldowns = new EnumMap<>(Type.class);

    static {
        for (Type type : Type.values()) {
            cooldowns.put(type, new ConcurrentHashMap<>());
        }
    }

    private static long cooldownMillis() {
        return Main.getInstance().getConfig().getLong("cooldown", 30) * 1000L;
    }

    public static boolean isOnCooldown(Type type, UUID playerId) {
        Long lastUse = cooldowns.get(type).get(playerId);
        if (lastUse == null) return false;
        return System.currentTimeMillis() - lastUse < cooldownMillis();
    }

    public static int getSecondsLeft(Type type, UUID playerId) {
        Long lastUse = cooldowns.get(type).get(playerId);
        if (lastUse == null) return 0;
        long remaining = cooldownMillis() - (System.currentTimeMillis() - lastUse);
        if (remaining <= 0) return 0;
        // Round up so a 0.5s remainder still reads as "1 second"
        return (int) ((remaining + 999) / 1000);
    }

    public static void setCooldown(Type type, UUID playerId) {
        ConcurrentHashMap<UUID, Long> map = cooldowns.get(type);
        long now = System.currentTimeMillis();
        long expiry = cooldownMillis();
        map.values().removeIf(last -> now - last >= expiry);
        map.put(playerId, now);
    }

    public static void clearCooldown(Type type, UUID playerId) {
        cooldowns.get(type).remove(playerId);
    }
}
