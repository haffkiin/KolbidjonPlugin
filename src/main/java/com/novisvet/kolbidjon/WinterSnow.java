package com.novisvet.kolbidjon;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

final class WinterSnow implements CommandExecutor {
    private static final long INTERVAL = 10L;
    private static final int PREVIEW_SECONDS = 60;
    private static final int MIN_CLOUDS = 2, MAX_CLOUDS = 8;
    private final KolbidjonPlugin plugin;
    private final NamespacedKey hiddenKey;
    private final Map<UUID, Instant> previews = new HashMap<>();
    private final WinterCalendar calendar;
    private final boolean enabled;
    private final int budget;
    private final int clouds;
    private int cursor;

    WinterSnow(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        hiddenKey = new NamespacedKey(plugin, "winter_snow_hidden");
        var cfg = plugin.getConfig();
        enabled = cfg.getBoolean("winter.snow.enabled", true);
        budget = Math.clamp(cfg.getInt("winter.snow.viewers-per-tick", 24), 1, 64);
        clouds = Math.clamp(cfg.getInt("winter.snow.clouds-per-viewer", 5), MIN_CLOUDS, MAX_CLOUDS);
        WinterCalendar parsed = null;
        try {
            parsed = WinterCalendar.parse(cfg.getString("winter.snow.time-zone", "Europe/Moscow"),
                    cfg.getString("winter.snow.from", "12-01"),
                    cfg.getString("winter.snow.peak-from", "12-27"),
                    cfg.getString("winter.snow.through", "01-08"));
        } catch (IllegalArgumentException | java.time.DateTimeException invalid) {
            plugin.getLogger().warning("Invalid winter.snow calendar; automatic snow is disabled: " + invalid.getMessage());
        }
        calendar = parsed;
    }

    void start() {
        var command = plugin.getCommand("winter");
        if (command != null) command.setExecutor(this);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, INTERVAL, INTERVAL);
    }

    boolean isScheduled(Instant now) {
        return enabled && calendar != null && calendar.snowing(now);
    }

    private void tick() {
        Instant now = Instant.now();
        previews.values().removeIf(until -> !until.isAfter(now));
        boolean seasonal = isScheduled(now);
        if ((!seasonal && previews.isEmpty()) || Bukkit.getOnlinePlayers().isEmpty()) return;
        var eligible = new ArrayList<Player>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (previews.containsKey(p.getUniqueId())) eligible.add(p);
            else if (seasonal && !hidesSnow(p)) eligible.add(p);
        }
        int size = eligible.size();
        if (size == 0) return;
        int first = Math.floorMod(cursor, size);
        int selected = Math.min(size, budget);
        for (int i = 0; i < selected; i++) render(eligible.get((first + i) % size));
        cursor = (first + selected) % size;
    }

    int render(Player player) {
        World world = player.getWorld();
        if (world.getEnvironment() != World.Environment.NORMAL || player.isDead()
                || player.getGameMode() == GameMode.SPECTATOR || player.isInWater()) return 0;
        Location eye = player.getEyeLocation();
        int centerX = eye.getBlockX(), centerZ = eye.getBlockZ();
        if (!world.isChunkLoaded(centerX >> 4, centerZ >> 4)
                || world.getHighestBlockYAt(centerX, centerZ, HeightMap.MOTION_BLOCKING_NO_LEAVES) >= eye.getBlockY()) return 0;

        double y = Math.min(eye.getY() + 6.5, world.getMaxHeight() - 0.75);
        if (y < eye.getY() + 2.0) return 0;
        int emitted = 0;
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < clouds; i++) {
            double x = eye.getX() + random.nextDouble(-9.0, 9.0);
            double z = eye.getZ() + random.nextDouble(-9.0, 9.0);
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            if (!world.isChunkLoaded(bx >> 4, bz >> 4)
                    || world.getHighestBlockYAt(bx, bz, HeightMap.MOTION_BLOCKING_NO_LEAVES) >= eye.getBlockY()) continue;
            player.spawnParticle(Particle.SNOWFLAKE, x, y, z, 7, 0.6, 0.65, 0.6, 0.035);
            emitted++;
        }
        return emitted;
    }

    private boolean hidesSnow(Player player) {
        return player.getPersistentDataContainer().has(hiddenKey, PersistentDataType.BYTE);
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || "status".equalsIgnoreCase(args[0])) {
            String state = !enabled || calendar == null ? "автоматический снег выключен"
                    : isScheduled(Instant.now()) ? "сейчас снегопад" : "сейчас перерыв между снегопадами";
            sender.sendMessage("§b[Зима] §f" + state + ".");
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Команда доступна из игры.");
            return true;
        }
        if (!"snow".equalsIgnoreCase(args[0])) return false;
        String action = args.length == 1 ? "" : args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "", "toggle" -> {
                if (hidesSnow(p)) {
                    p.getPersistentDataContainer().remove(hiddenKey);
                    p.sendMessage("§b[Зима] §fСезонный снег снова виден, когда он идёт.");
                } else {
                    p.getPersistentDataContainer().set(hiddenKey, PersistentDataType.BYTE, (byte) 1);
                    previews.remove(p.getUniqueId());
                    p.sendMessage("§b[Зима] §fСезонный снег скрыт только для тебя.");
                }
            }
            case "preview" -> {
                if (!p.hasPermission("kolbidjon.admin")) {
                    p.sendMessage("§cПревью доступно только администраторам.");
                    return true;
                }
                previews.put(p.getUniqueId(), Instant.now().plusSeconds(PREVIEW_SECONDS));
                p.sendMessage("§b[Зима] §fПревью на 60 секунд только для тебя. Выйди под открытое небо.");
            }
            case "stop" -> {
                previews.remove(p.getUniqueId());
                p.sendMessage("§b[Зима] §fПревью остановлено. Сезонное расписание не менялось.");
            }
            default -> { return false; }
        }
        return true;
    }
}
