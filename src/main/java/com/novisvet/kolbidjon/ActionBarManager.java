package com.novisvet.kolbidjon;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Coordinates ActionBar messages across modules so frequent background loops
 * (e.g. ClimateArmorModule) never overwrite transient city, item, or alert cues.
 */
public final class ActionBarManager {

    public static final int PRIORITY_CLIMATE = 10;
    public static final int PRIORITY_AMBIENT = 20;
    public static final int PRIORITY_EVENT = 30;
    public static final int PRIORITY_ALERT = 40;

    private record ActiveBar(int priority, long expiresAtMs) {}

    private static final Map<UUID, ActiveBar> ACTIVE = new ConcurrentHashMap<>();

    private ActionBarManager() {}

    public static boolean shouldAllow(UUID playerId, int priority, long nowMs, long ttlMs) {
        if (playerId == null) return false;
        ActiveBar current = ACTIVE.get(playerId);
        if (current != null && current.expiresAtMs() > nowMs && priority < current.priority()) {
            return false;
        }
        ACTIVE.put(playerId, new ActiveBar(priority, nowMs + Math.max(200L, ttlMs)));
        return true;
    }

    public static void send(Player player, int priority, long ttlMs, String message) {
        if (player == null || message == null) return;
        if (shouldAllow(player.getUniqueId(), priority, System.currentTimeMillis(), ttlMs)) {
            player.sendActionBar(message);
        }
    }

    public static void sendComponent(Player player, int priority, long ttlMs, Component component) {
        if (player == null || component == null) return;
        if (shouldAllow(player.getUniqueId(), priority, System.currentTimeMillis(), ttlMs)) {
            player.sendActionBar(component);
        }
    }

    public static void clear(UUID playerId) {
        if (playerId != null) {
            ACTIVE.remove(playerId);
        }
    }
}
