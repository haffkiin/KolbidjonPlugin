package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.Random;

/**
 * Rare atmospheric Blood Moon night event (every 6..9 game days):
 * crimson BossBar until sunrise, boosted elite mob chance (25%), and richer drops.
 */
public class BloodMoonModule implements Listener {

    private final KolbidjonPlugin plugin;
    private final Random random = new Random();
    private BukkitTask tickTask;
    private BossBar bossBar;
    private boolean active = false;
    private long lastCheckedDay = -1L;

    public BloodMoonModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
    }

    public void startTasks() {
        stopTasks();
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 100L);
    }

    public void stopTasks() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        clearBossBar();
        active = false;
    }

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("blood-moon.enabled", true);
    }

    public boolean isActive() {
        return active && isEnabled();
    }

    // --- Pure Static Helpers (Unit-Testable) ---

    public static boolean isNightTime(long worldTime) {
        long t = Math.floorMod(worldTime, 24000L);
        return t >= 13000L && t < 23000L;
    }

    public static boolean shouldTriggerBloodMoon(long worldDay, long lastBloodMoonDay,
                                                 int minIntervalDays, int maxIntervalDays,
                                                 double chance, double roll) {
        long elapsed = worldDay - lastBloodMoonDay;
        if (elapsed < Math.max(1, minIntervalDays)) return false;
        if (elapsed >= Math.max(minIntervalDays, maxIntervalDays)) return true;
        return roll < Math.max(0.0, Math.min(1.0, chance));
    }

    public static double eliteChanceDuringBloodMoon(double baseChance) {
        return Math.min(0.45, Math.max(0.25, baseChance * 5.0));
    }

    // --- Runtime Logic ---

    private World getOverworld() {
        for (World w : Bukkit.getWorlds()) {
            if (w.getEnvironment() == World.Environment.NORMAL) return w;
        }
        return null;
    }

    private void tick() {
        if (!isEnabled()) {
            if (active) stopBloodMoon(false);
            return;
        }
        World world = getOverworld();
        if (world == null) return;
        long time = world.getTime();
        long day = world.getFullTime() / 24000L;

        if (active) {
            if (!isNightTime(time)) {
                stopBloodMoon(true);
                return;
            }
            updateBossBar(world, time);
            return;
        }

        if (world.getPlayers().isEmpty()) return;
        if (time >= 13000L && time <= 13800L && day != lastCheckedDay) {
            lastCheckedDay = day;
            long lastBmDay = plugin.getConfig().getLong("blood-moon.last-day", -10L);
            int minDays = plugin.getConfig().getInt("blood-moon.min-interval-days", 6);
            int maxDays = plugin.getConfig().getInt("blood-moon.max-interval-days", 9);
            double chance = plugin.getConfig().getDouble("blood-moon.chance", 0.35);
            if (shouldTriggerBloodMoon(day, lastBmDay, minDays, maxDays, chance, random.nextDouble())) {
                startBloodMoon(world, day);
            }
        }
    }

    public void startBloodMoon(World world, long day) {
        if (world == null) world = getOverworld();
        if (world == null) return;
        if (!isNightTime(world.getTime())) {
            world.setTime(13200L);
        }
        active = true;
        plugin.getConfig().set("blood-moon.last-day", day);
        plugin.saveConfig();

        clearBossBar();
        bossBar = Bukkit.createBossBar("§4§l☠ КРОВАВАЯ ЛУНА §c— Элитные монстры на охоте!", BarColor.RED, BarStyle.SEGMENTED_10);
        updateBossBar(world, world.getTime());

        Bukkit.broadcastMessage("§4§l[КРОВАВАЯ ЛУНА] §cВзошла Кровавая Луна! До рассвета на охоту выходят элитные монстры с ценным лутом!");
        for (Player p : world.getPlayers()) {
            bossBar.addPlayer(p);
            p.sendTitle("§4§l✦ КРОВАВАЯ ЛУНА ✦", "§cЭлитные монстры и щедрый лут до рассвета!", 15, 70, 20);
            p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.45f, 0.65f);
            p.getWorld().spawnParticle(Particle.CRIMSON_SPORE, p.getLocation().add(0, 1.5, 0), 30, 1.5, 1.0, 1.5, 0.02);
        }
    }

    public void stopBloodMoon(boolean announceDawn) {
        active = false;
        clearBossBar();
        if (announceDawn) {
            Bukkit.broadcastMessage("§e§l[РАССВЕТ] §fКровавая Луна отступила. Ночь пережита!");
        }
    }

    private void updateBossBar(World world, long time) {
        if (bossBar == null) return;
        double progress = Math.max(0.0, Math.min(1.0, (23000.0 - time) / 10000.0));
        bossBar.setProgress(progress);
        for (Player p : world.getPlayers()) {
            if (!bossBar.getPlayers().contains(p)) {
                bossBar.addPlayer(p);
            }
        }
    }

    private void clearBossBar() {
        if (bossBar != null) {
            bossBar.removeAll();
            bossBar = null;
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (active && bossBar != null && event.getPlayer().getWorld().getEnvironment() == World.Environment.NORMAL) {
            bossBar.addPlayer(event.getPlayer());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (bossBar != null) {
            bossBar.removePlayer(event.getPlayer());
        }
    }
}
