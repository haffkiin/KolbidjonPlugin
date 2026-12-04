package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.data.type.Bed;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Pillager;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Vindicator;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public class SultanateModule implements Listener {

    public enum CitizenJob {
        CITIZEN("Житель", Villager.Profession.NONE),
        FARMER("Крестьянин", Villager.Profession.FARMER),
        TRADER("Торговец", Villager.Profession.LIBRARIAN),
        WORKER("Рабочий", Villager.Profession.MASON),
        JANISSARY("Янычар", Villager.Profession.ARMORER);

        private final String label;
        private final Villager.Profession profession;

        CitizenJob(String label, Villager.Profession profession) {
            this.label = label;
            this.profession = profession;
        }

        public String getLabel() {
            return label;
        }

        public Villager.Profession getProfession() {
            return profession;
        }

        public static CitizenJob fromString(String s) {
            if (s == null) return CITIZEN;
            return switch (s.toUpperCase()) {
                case "FARMER", "ФЕРМЕР", "КРЕСТЬЯНИН" -> FARMER;
                case "TRADER", "ТОРГОВЕЦ" -> TRADER;
                case "WORKER", "РАБОЧИЙ", "СТРОИТЕЛЬ" -> WORKER;
                case "JANISSARY", "GUARD", "ЯНЫЧАР", "СТРАЖНИК" -> JANISSARY;
                default -> CITIZEN;
            };
        }
    }

    private record DamagedBlock(String cityId, Location loc, Material mat) {}

    private static final List<String> EASTERN_NAMES = Arrays.asList(
            "Юсуф", "Хасан", "Ибрагим", "Сулейман", "Карим", "Тимур", "Мустафа",
            "Дауд", "Омар", "Исмаил", "Ахмад", "Салим", "Рашид", "Халил", "Али", "Мансур"
    );

    private final KolbidjonPlugin plugin;
    private final NamespacedKey npcNameKey;
    private final NamespacedKey npcJobKey;
    private final NamespacedKey npcCityKey;
    private final NamespacedKey raiderMobKey;
    private final NamespacedKey villageDefenderKey;
    private final NamespacedKey captureOwnerKey;
    private final NamespacedKey captureSessionKey;

    private final Map<UUID, String> pendingTaskType = new HashMap<>();
    private final Map<UUID, Location> pendingTaskLoc = new HashMap<>();
    private final Map<UUID, Long> pendingTaskUntil = new HashMap<>();
    private final Map<UUID, UUID> followingTarget = new HashMap<>();
    private final Map<UUID, Location> guardPosts = new HashMap<>();
    private final List<DamagedBlock> recentDamaged = new ArrayList<>();
    private final Map<UUID, String> capturePendingCity = new HashMap<>();
    private final Map<UUID, Location> capturePendingLoc = new HashMap<>();
    private final Map<UUID, Integer> captureRemainingMobs = new HashMap<>();
    private final Map<UUID, Long> captureStartedAt = new HashMap<>();
    private final Map<UUID, String> captureSessionIds = new HashMap<>();
    private final Map<UUID, Long> secularCityMeritCooldown = new HashMap<>();
    private final Random random = new Random();

    public SultanateModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        this.npcNameKey = new NamespacedKey(plugin, "sultanate_npc_name");
        this.npcJobKey = new NamespacedKey(plugin, "sultanate_npc_job");
        this.npcCityKey = new NamespacedKey(plugin, "sultanate_npc_city");
        this.raiderMobKey = new NamespacedKey(plugin, "sultanate_raider");
        this.villageDefenderKey = new NamespacedKey(plugin, "village_defender");
        this.captureOwnerKey = new NamespacedKey(plugin, "capture_owner");
        this.captureSessionKey = new NamespacedKey(plugin, "capture_session");
        startTasks();
    }

    public boolean isCitizen(Villager v) {
        return v != null && v.getPersistentDataContainer().has(npcCityKey, PersistentDataType.STRING);
    }

    public boolean isRaiderOrDefender(Entity e) {
        if (e == null) return false;
        PersistentDataContainer pdc = e.getPersistentDataContainer();
        return pdc.has(raiderMobKey, PersistentDataType.BYTE) || pdc.has(villageDefenderKey, PersistentDataType.BYTE);
    }

    private boolean isSpecialNpc(Villager v) {
        PersistentDataContainer pdc = v.getPersistentDataContainer();
        return pdc.has(plugin.getKolbidjonNpcKey(), PersistentDataType.BYTE) ||
                pdc.has(plugin.getHaramVillagerKey(), PersistentDataType.BYTE) ||
                plugin.getStructureModule().isApostate(v) ||
                (plugin.getNpcAiModule() != null && plugin.getNpcAiModule().isAiSpecialNpc(v));
    }

    public String getCitizenName(Villager v) {
        return v.getPersistentDataContainer().get(npcNameKey, PersistentDataType.STRING);
    }

    public String getCitizenJobLabel(Villager v) {
        return getJob(v).getLabel();
    }

    public boolean isWorkOrderMessage(String lower) {
        return detectTask(lower) != null;
    }

    public boolean hasPendingWorkOrder(Player player) {
        return pendingTaskUntil.getOrDefault(player.getUniqueId(), 0L) >= System.currentTimeMillis();
    }

    public String getCitySummaryForAi(Player player) {
        String cityId = getPlayerCity(player);
        if (cityId == null) cityId = findCityNear(player.getLocation());
        if (cityId == null) return "";
        String name = plugin.getConfig().getString("cities." + cityId + ".name", cityId);
        name = name.replaceAll("[§\\r\\n]", "").trim();
        if (name.length() > 40) name = name.substring(0, 40);
        int trust = plugin.getConfig().getInt("cities." + cityId + ".trust", 50);
        int vassals = plugin.getConfig().getInt("cities." + cityId + ".vassals", 0);
        String faith = plugin.getConfig().getString("cities." + cityId + ".faith", "ISLAM");
        return "Султанат='" + name + "', доверие=" + trust + ", данников=" + vassals + ", гос.вера=" + faith;
    }

    // --- City Storage Helpers ---

    private boolean hasCity(String cityId) {
        return plugin.getConfig().isConfigurationSection("cities." + cityId);
    }

    public boolean shareCity(Player first, Player second) {
        String city = getPlayerCity(first);
        return city != null && city.equals(getPlayerCity(second));
    }

    private String getPlayerCity(Player p) {
        String direct = plugin.getConfig().getString("player_cities." + p.getUniqueId());
        if (direct != null && hasCity(direct)) return direct;
        return null;
    }

    private String getPlayerRole(Player p, String cityId) {
        return plugin.getConfig().getString("cities." + cityId + ".roles." + p.getUniqueId(), "CITIZEN");
    }

    private boolean canCommandCity(Player p, String cityId) {
        if (p.hasPermission("kolbidjon.city.admin")) return true;
        String role = getPlayerRole(p, cityId);
        return role.equals("SULTAN") || role.equals("VIZIER") || role.equals("AGA");
    }

    private Location getCityLocation(String cityId, String path) {
        String raw = plugin.getConfig().getString("cities." + cityId + "." + path);
        if (raw == null) return null;
        String[] parts = raw.split(",");
        if (parts.length != 4) return null;
        World w = Bukkit.getWorld(parts[0]);
        if (w == null) return null;
        try {
            return new Location(w, Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private void setCityLocation(String cityId, String path, Location loc) {
        if (loc.getWorld() == null) return;
        plugin.getConfig().set("cities." + cityId + "." + path,
                loc.getWorld().getName() + "," + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ());
        plugin.saveConfig();
    }

    private boolean sameBlock(Location a, Location b) {
        return a != null && b != null && a.getWorld() != null && b.getWorld() != null
                && a.getWorld().equals(b.getWorld())
                && a.getBlockX() == b.getBlockX()
                && a.getBlockY() == b.getBlockY()
                && a.getBlockZ() == b.getBlockZ();
    }

    private boolean isCityStorage(String cityId, Location loc) {
        return sameBlock(getCityLocation(cityId, "barn"), loc)
                || sameBlock(getCityLocation(cityId, "treasury"), loc);
    }

    private String getStorageCity(Location loc) {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cities");
        if (sec == null) return null;
        for (String cityId : sec.getKeys(false)) {
            if (isCityStorage(cityId, loc)) return cityId;
        }
        return null;
    }

    private boolean isTreasury(String cityId, Location loc) {
        return sameBlock(getCityLocation(cityId, "treasury"), loc);
    }

    private boolean canAccessStorage(Player p, String cityId, Location loc) {
        if (p.hasPermission("kolbidjon.city.admin")) return true;
        if (!cityId.equals(getPlayerCity(p))) return false;
        if (isTreasury(cityId, loc)) {
            return canCommandCity(p, cityId);
        }
        return true;
    }

    // --- Territory settings ---

    public double getCityRadius() {
        return Math.max(16.0, plugin.getConfig().getDouble("sultanate.city-radius", 128.0));
    }

    public double getCityHeight() {
        return Math.max(8.0, plugin.getConfig().getDouble("sultanate.city-height", 64.0));
    }

    private double getBedRadius() {
        return Math.max(8.0, Math.min(getCityRadius(), plugin.getConfig().getDouble("sultanate.bed-radius", 48.0)));
    }

    private double getBedHeight() {
        return Math.max(4.0, Math.min(getCityHeight(), plugin.getConfig().getDouble("sultanate.bed-height", 32.0)));
    }

    private double getMinCityDistance() {
        double configured = plugin.getConfig().getDouble("sultanate.min-city-distance", 260.0);
        return Math.max(getCityRadius() * 2.0, configured);
    }

    private double getClaimSpacing() {
        return Math.max(getCityRadius() + 16.0, plugin.getConfig().getDouble("sultanate.claim-spacing", 160.0));
    }

    private double getEconomyRadius() {
        return Math.max(getCityRadius() + 16.0, plugin.getConfig().getDouble("sultanate.economy-radius", 160.0));
    }

    private int maxVassals() {
        return Math.max(0, plugin.getConfig().getInt("sultanate.max-vassals", 3));
    }

    private int maxTraderIncome() {
        return Math.max(0, plugin.getConfig().getInt("sultanate.max-trader-income", 3));
    }

    private boolean prosperityMeritEnabled() {
        return plugin.getConfig().getBoolean("sultanate.prosperity-merit", false);
    }

    private boolean isWithin(Location center, Location loc, double radius, double height) {
        if (center == null || loc == null || center.getWorld() == null || loc.getWorld() == null) return false;
        if (!center.getWorld().equals(loc.getWorld())) return false;
        double dx = center.getX() - loc.getX();
        double dz = center.getZ() - loc.getZ();
        return dx * dx + dz * dz <= radius * radius && Math.abs(center.getY() - loc.getY()) <= height;
    }

    public String findCityNear(Location loc) {
        return findCityWithin(loc, getCityRadius());
    }

    private String findCityWithin(Location loc, double radius) {
        if (loc == null || loc.getWorld() == null) return null;
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cities");
        if (sec == null) return null;
        for (String cityId : sec.getKeys(false)) {
            Location center = getCityLocation(cityId, "center");
            if (isWithin(center, loc, radius, getCityHeight())) return cityId;
        }
        return null;
    }

    private String findCityWithinHorizontal(Location loc, double radius) {
        if (loc == null || loc.getWorld() == null) return null;
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cities");
        if (sec == null) return null;
        double radSq = radius * radius;
        for (String cityId : sec.getKeys(false)) {
            Location center = getCityLocation(cityId, "center");
            if (center == null || center.getWorld() == null || !center.getWorld().equals(loc.getWorld())) continue;
            double dx = center.getX() - loc.getX();
            double dz = center.getZ() - loc.getZ();
            if (dx * dx + dz * dz <= radSq) return cityId;
        }
        return null;
    }

    private boolean isVillageAlreadyClaimed(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        double spacing = getClaimSpacing();
        for (String s : plugin.getConfig().getStringList("claimed_villages")) {
            String[] p = s.split(",");
            if (p.length == 4) {
                World w = Bukkit.getWorld(p[0]);
                if (w != null && w.equals(loc.getWorld())) {
                    try {
                        Location c = new Location(w, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]));
                        if (c.distanceSquared(loc) <= spacing * spacing) return true;
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return false;
    }

    private void recordClaimedVillage(Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        List<String> list = new ArrayList<>(plugin.getConfig().getStringList("claimed_villages"));
        list.add(loc.getWorld().getName() + "," + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ());
        plugin.getConfig().set("claimed_villages", list);
    }

    // --- NPC Naming & Jobs ---

    public void ensureCitizenIdentity(Villager v, String cityId) {
        if (isSpecialNpc(v)) {
            return;
        }
        PersistentDataContainer pdc = v.getPersistentDataContainer();
        String existingName = pdc.get(npcNameKey, PersistentDataType.STRING);
        if (existingName == null || "Тарик".equals(existingName)) {
            String name = EASTERN_NAMES.get(random.nextInt(EASTERN_NAMES.size()));
            pdc.set(npcNameKey, PersistentDataType.STRING, name);
            if (!pdc.has(npcJobKey, PersistentDataType.STRING)) {
                pdc.set(npcJobKey, PersistentDataType.STRING, CitizenJob.CITIZEN.name());
            }
        }
        pdc.set(npcCityKey, PersistentDataType.STRING, cityId);
        updateVillagerLabel(v);
    }

    private void updateVillagerLabel(Villager v) {
        String name = v.getPersistentDataContainer().get(npcNameKey, PersistentDataType.STRING);
        CitizenJob job = CitizenJob.fromString(v.getPersistentDataContainer().get(npcJobKey, PersistentDataType.STRING));
        if (name != null) {
            v.setCustomName("§6" + name + " §7[" + job.getLabel() + "]");
            v.setCustomNameVisible(true);
        }
    }

    private CitizenJob getJob(Villager v) {
        return CitizenJob.fromString(v.getPersistentDataContainer().get(npcJobKey, PersistentDataType.STRING));
    }

    // --- Tasks: Economy, Follow, Guard Patrol, Raids ---

    private void startTasks() {
        // Every 1.5s: follow orders, guard patrol & Janissary defense
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (World w : Bukkit.getWorlds()) {
                for (Villager v : w.getEntitiesByClass(Villager.class)) {
                    UUID vid = v.getUniqueId();
                    if (followingTarget.containsKey(vid)) {
                        Player p = Bukkit.getPlayer(followingTarget.get(vid));
                        if (p != null && p.isOnline() && p.getWorld().equals(v.getWorld())) {
                            if (p.getLocation().distanceSquared(v.getLocation()) > 6.0) {
                                v.getPathfinder().moveTo(p.getLocation(), 1.1);
                            }
                        } else {
                            followingTarget.remove(vid);
                        }
                    } else if (guardPosts.containsKey(vid)) {
                        Location post = guardPosts.get(vid);
                        if (post.getWorld().equals(v.getWorld()) && v.getLocation().distanceSquared(post) > 36.0) {
                            v.getPathfinder().moveTo(post, 1.0);
                        }
                    }

                    // Janissaries fight nearby monsters/raiders!
                    if (getJob(v) == CitizenJob.JANISSARY) {
                        for (Entity e : v.getNearbyEntities(12, 5, 12)) {
                            if (e instanceof Monster m && m.isValid()) {
                                v.getPathfinder().moveTo(m.getLocation(), 1.2);
                                if (v.getLocation().distanceSquared(m.getLocation()) <= 6.25) {
                                    m.damage(4.5, v);
                                    v.getWorld().spawnParticle(Particle.CRIT, m.getLocation().add(0, 1, 0), 8);
                                }
                                break;
                            }
                        }
                    }
                }
            }
        }, 30L, 30L);

        // Every 90s: Sultanate economy cycle (food, taxes, growth, raid check)
        Bukkit.getScheduler().runTaskTimer(plugin, this::runEconomyTick, 20L * 90, 20L * 90);
    }

    private void runEconomyTick() {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cities");
        if (sec == null) return;

        boolean dirty = false;
        for (String cityId : sec.getKeys(false)) {
            Location center = getCityLocation(cityId, "center");
            if (center == null || center.getWorld() == null) continue;
            // Only simulate cities with an online player nearby to protect 2GB RAM
            boolean anyNear = false;
            for (Player p : center.getWorld().getPlayers()) {
                if (isWithin(center, p.getLocation(), getEconomyRadius(), getCityHeight() * 2.0)) {
                    anyNear = true;
                    break;
                }
            }
            if (!anyNear) continue;

            int farmers = 0, traders = 0, workers = 0, janissaries = 0, total = 0;
            for (Entity e : center.getWorld().getNearbyEntities(center, getCityRadius(), getCityHeight(), getCityRadius(),
                    entity -> entity instanceof Villager)) {
                if (e instanceof Villager v && !isSpecialNpc(v)) {
                    ensureCitizenIdentity(v, cityId);
                    total++;
                    switch (getJob(v)) {
                        case FARMER -> farmers++;
                        case TRADER -> traders++;
                        case WORKER -> workers++;
                        case JANISSARY -> janissaries++;
                        default -> {}
                    }
                }
            }
            if (total == 0) continue;
            int beds = scanBedsNear(center);

            Location barnLoc = getCityLocation(cityId, "barn");
            Location treasLoc = getCityLocation(cityId, "treasury");
            Chest barn = (barnLoc != null && barnLoc.getBlock().getState() instanceof Chest c) ? c : null;
            Chest treasury = (treasLoc != null && treasLoc.getBlock().getState() instanceof Chest c) ? c : null;

            // Farmers produce bread into Barn
            if (barn != null && farmers > 0) {
                barn.getInventory().addItem(new ItemStack(Material.BREAD, farmers * 2));
            }

            // Food consumption: 1 per citizen, 2 per janissary (scaled gently so it's not grindy)
            int neededFood = Math.max(1, (total + janissaries) / 2);
            boolean fed = consumeFood(barn, neededFood);
            int prevTrust = plugin.getConfig().getInt("cities." + cityId + ".trust", 50);
            int trust = prevTrust;

            if (fed) {
                trust = Math.min(100, trust + 2);
                if (treasury != null && traders > 0 && trust >= 20) {
                    treasury.getInventory().addItem(new ItemStack(Material.EMERALD, Math.min(traders, maxTraderIncome())));
                }
                if (prosperityMeritEnabled() && trust >= 50 && total >= 3 && plugin.getReligionModule() != null) {
                    long nowSec = System.currentTimeMillis();
                    for (Player online : Bukkit.getOnlinePlayers()) {
                        if (cityId.equals(getPlayerCity(online))
                                && plugin.getReligionModule().getFaith(online) == ReligionModule.Faith.SECULAR
                                && plugin.getReligionModule().getSecularMerit(online) < 25
                                && nowSec - secularCityMeritCooldown.getOrDefault(online.getUniqueId(), 0L) >= 180_000L) {
                            secularCityMeritCooldown.put(online.getUniqueId(), nowSec);
                            plugin.getReligionModule().addSecularMerit(online, 1);
                            plugin.getReligionModule().markPathAction(online);
                            plugin.updatePlayerRankDisplay(online);
                            online.sendActionBar("§b✦ Процветание Султаната! +1 Доблесть (Всего: " + plugin.getReligionModule().getSecularMerit(online) + ")");
                        }
                    }
                }
                // Honest population growth if beds > total and food plenty
                if (total < 18 && beds > total && trust >= 40 && random.nextInt(4) == 0) {
                    Location spawn = findSafeSpawnNear(center);
                    Villager newborn = (Villager) center.getWorld().spawnEntity(spawn, EntityType.VILLAGER);
                    ensureCitizenIdentity(newborn, cityId);
                    notifyCity(cityId, "§a[Султанат] §fВ вашем городе родился новый подданный!");
                }
            } else {
                trust = Math.max(-100, trust - 6);
                notifyCity(cityId, "§c[Султанат] §eПодданные голодают! Пополните Амбар едой или назначьте Крестьян (Доверие: " + trust + ").");
            }
            if (trust != prevTrust) {
                plugin.getConfig().set("cities." + cityId + ".trust", trust);
                dirty = true;
            }

            // Periodic Raid threat check for wealthy/large cities
            int tributes = plugin.getConfig().getInt("cities." + cityId + ".vassals", 0);
            if (treasury != null && tributes > 0) {
                treasury.getInventory().addItem(new ItemStack(Material.EMERALD, Math.min(tributes, maxVassals()) * 2));
            }
            if (total >= 5 && random.nextInt(14) == 0) {
                triggerRaid(cityId, center);
            }
        }
        if (dirty) {
            plugin.saveConfig();
        }
    }

    private boolean consumeFood(Chest barn, int amount) {
        if (barn == null) return false;
        Inventory inv = barn.getInventory();
        int remaining = amount;
        for (int i = 0; i < inv.getSize() && remaining > 0; i++) {
            ItemStack it = inv.getItem(i);
            if (it != null && it.getType().isEdible()) {
                int take = Math.min(remaining, it.getAmount());
                if (take >= it.getAmount()) {
                    inv.setItem(i, null);
                } else {
                    it.setAmount(it.getAmount() - take);
                }
                remaining -= take;
            }
        }
        return remaining == 0;
    }

    private int scanBedsNear(Location center) {
        World w = center.getWorld();
        if (w == null) return 0;
        int radius = (int) Math.ceil(getBedRadius());
        int height = (int) Math.ceil(getBedHeight());
        int minChunkX = (center.getBlockX() - radius) >> 4;
        int maxChunkX = (center.getBlockX() + radius) >> 4;
        int minChunkZ = (center.getBlockZ() - radius) >> 4;
        int maxChunkZ = (center.getBlockZ() + radius) >> 4;
        int beds = 0;
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                if (!w.isChunkLoaded(chunkX, chunkZ)) continue;
                for (BlockState state : w.getChunkAt(chunkX, chunkZ).getTileEntities()) {
                    if (!(state.getBlockData() instanceof Bed bedData) || bedData.getPart() != Bed.Part.HEAD) continue;
                    Location bed = state.getLocation();
                    if (Math.abs(bed.getBlockX() - center.getBlockX()) > radius) continue;
                    if (Math.abs(bed.getBlockZ() - center.getBlockZ()) > radius) continue;
                    int dy = bed.getBlockY() - center.getBlockY();
                    if (dy < -height || dy > height) continue;
                    beds++;
                }
            }
        }
        if (beds == 0) {
            // Fallback is deliberately capped: the normal path reads loaded chunk tile entities.
            // A full 97x97x65 brute-force scan every 90s was a measurable lag spike.
            beds = scanBedsByBlocks(center, Math.min(radius, 24), Math.min(height, 16));
        }
        return beds;
    }

    private int scanBedsByBlocks(Location center, int radius, int height) {
        World w = center.getWorld();
        if (w == null) return 0;
        int beds = 0;
        int cx = center.getBlockX(), cy = center.getBlockY(), cz = center.getBlockZ();
        int bottom = Math.max(w.getMinHeight(), cy - height);
        int top = Math.min(w.getMaxHeight() - 1, cy + height);
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) {
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                for (int y = bottom; y <= top; y++) {
                    Block block = w.getBlockAt(x, y, z);
                    if (block.getType().name().endsWith("_BED") && block.getBlockData() instanceof Bed bedData
                            && bedData.getPart() == Bed.Part.HEAD) {
                        beds++;
                    }
                }
            }
        }
        return beds;
    }

    private void notifyCity(String cityId, String msg) {
        Location center = getCityLocation(cityId, "center");
        if (center == null || center.getWorld() == null) return;
        for (Player p : center.getWorld().getPlayers()) {
            if (isWithin(center, p.getLocation(), getCityRadius(), getCityHeight())) {
                p.sendMessage(msg);
            }
        }
    }

    private Location findSafeSpawnNear(Location center) {
        World w = center.getWorld();
        if (w == null) return center;
        int ox = center.getBlockX() + random.nextInt(5) - 2;
        int oz = center.getBlockZ() + random.nextInt(5) - 2;
        int baseY = center.getBlockY();
        for (int dy = -2; dy <= 3; dy++) {
            int y = baseY + dy;
            Block below = w.getBlockAt(ox, y - 1, oz);
            Block feet = w.getBlockAt(ox, y, oz);
            Block head = w.getBlockAt(ox, y + 1, oz);
            if (below.getType().isSolid() && feet.isPassable() && head.isPassable()) {
                return new Location(w, ox + 0.5, y, oz + 0.5);
            }
        }
        return center.clone();
    }

    public void triggerRaid(String cityId, Location center) {
        if (center.getWorld() == null) return;
        notifyCity(cityId, "§4§l[НАБЕГ!] §cНа Султанат идут налётчики! Янычары выходят на защиту!");
        for (Player p : center.getWorld().getPlayers()) {
            if (isWithin(center, p.getLocation(), getCityRadius(), getCityHeight())) {
                p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 1.0f, 1.0f);
            }
        }
        double raidDistance = Math.max(26.0, getCityRadius() * 0.4);
        for (int i = 0; i < 4; i++) {
            double ang = (Math.PI * 2 * i) / 4.0;
            Location spawn = center.clone().add(Math.cos(ang) * raidDistance, 0, Math.sin(ang) * raidDistance);
            int gy = StructureModule.findNaturalGroundY(center.getWorld(), spawn.getBlockX(), spawn.getBlockZ());
            spawn.setY(gy > 0 ? gy + 1 : center.getWorld().getHighestBlockYAt(spawn) + 1);
            Monster mob = (Monster) center.getWorld().spawnEntity(spawn, i == 0 ? EntityType.VINDICATOR : EntityType.PILLAGER);
            mob.setCustomName("§cНалётчик");
            mob.setCustomNameVisible(true);
            mob.getPersistentDataContainer().set(raiderMobKey, PersistentDataType.BYTE, (byte) 1);
        }
    }

    private void runCouncil(Player player, String[] args) {
        String cityId = getPlayerCity(player);
        if (cityId == null) {
            player.sendMessage("§e[Тарик] §fСначала вступи в Султанат или основай свой: /sultan create <название>.");
            return;
        }
        String action = args.length > 1 ? args[1].toLowerCase(java.util.Locale.ROOT) : "";
        Location hall = getCityLocation(cityId, "council");
        if ("build".equals(action)) {
            if (!canCommandCity(player, cityId)) {
                player.sendMessage("§cПостроить штаб может только руководство Султаната.");
                return;
            }
            if (hall != null) {
                player.sendMessage("§e[Тарик] §fШтаб уже отмечен на карте: X=" + hall.getBlockX() + ", Z=" + hall.getBlockZ());
                return;
            }
            Location here = player.getLocation().getBlock().getLocation();
            Location center = getCityLocation(cityId, "center");
            if (center == null) {
                player.sendMessage("§cЦентр Султаната сейчас недоступен.");
                return;
            }
            for (int x : new int[]{-CouncilLayout.RX, CouncilLayout.RX}) {
                for (int z : new int[]{-CouncilLayout.RZ, CouncilLayout.RZ}) {
                    if (!isWithin(center, here.clone().add(x, CouncilLayout.HIGH, z), getCityRadius(), getCityHeight())
                            || !isWithin(center, here.clone().add(x, CouncilLayout.LOW, z), getCityRadius(), getCityHeight())) {
                        player.sendMessage("§eВся площадка 9×11 должна находиться внутри твоего Султаната.");
                        return;
                    }
                }
            }
            if (!plugin.getStructureModule().buildCouncilHall(here)) {
                player.sendMessage("§eНужна ровная свободная площадка 9×11 вдали от других построек плагина.");
                return;
            }
            setCityLocation(cityId, "council", here);
            plugin.saveConfig();
            player.sendMessage("§b[Тарик] §fШтаб с картографической готов. Следующий шаг: /sultan council.");
            return;
        }
        if (!action.isEmpty() && !"claim".equals(action)) {
            player.sendMessage("§7Использование: §f/sultan council [build|claim]");
            return;
        }

        Chest barn = loadedChest(getCityLocation(cityId, "barn"));
        Chest treasury = loadedChest(getCityLocation(cityId, "treasury"));
        int food = 0;
        if (barn != null) for (ItemStack item : barn.getInventory().getContents()) {
            if (item != null && item.getType().isEdible()) food += item.getAmount();
        }
        boolean complete = plugin.getConfig().getBoolean("cities." + cityId + ".council_provisions_claimed", false);
        if ("claim".equals(action)) {
            if (!canCommandCity(player, cityId)) {
                player.sendMessage("§cПолучить награду в казну может только руководство Султаната.");
                return;
            }
            if (complete) {
                player.sendMessage("§7[Тарик] §fНаграда за первый обоз уже получена.");
                return;
            }
            if (!CouncilLayout.ready(hall != null, treasury != null, food)) {
                player.sendMessage("§e[Тарик] §fОбоз ещё не готов. Условия: /sultan council.");
                return;
            }
            Inventory target = treasury.getInventory();
            ItemStack voucher = plugin.menuIcon(Material.MAP, "§b§lХартия первого обоза",
                    "§7Тарик подтвердил, что поселение готово принять первый обоз.");
            if (!target.addItem(voucher).isEmpty()) {
                player.sendMessage("§eВ казне нет свободного места для хартии.");
                return;
            }
            plugin.getConfig().set("cities." + cityId + ".council_provisions_claimed", true);
            var religion = plugin.getReligionModule();
            if (religion != null && religion.getFaith(player) == ReligionModule.Faith.SECULAR
                    && religion.getSecularMerit(player) >= 0 && religion.getSecularMerit(player) < 25) {
                religion.addSecularMerit(player, Math.min(3, 25 - religion.getSecularMerit(player)));
                religion.markPathAction(player);
                plugin.updatePlayerRankDisplay(player);
                player.sendMessage("§b[Тарик] §fПодготовка первого обоза укрепила твою Доблесть.");
            }
            plugin.saveConfig();
            player.sendMessage("§b[Тарик] §fПервый обоз принят. Хартия Султаната лежит в казне.");
            return;
        }

        player.sendMessage("§b§l[Тарик] Первое задание: принять обоз");
        player.sendMessage(hall == null ? "§7Штаб: §f/sultan council build"
                : "§aШтаб: §fX=" + hall.getBlockX() + ", Z=" + hall.getBlockZ());
        player.sendMessage(barn == null ? "§7Амбар: назначь сундук или прогрузи его чанк. §f/sultan setbarn"
                : "§7Запасы в амбаре: §f" + food + "/" + CouncilLayout.FOOD);
        player.sendMessage(treasury == null ? "§7Казна: назначь сундук или прогрузи его чанк. §f/sultan settreasury"
                : "§aКазна на месте.");
        player.sendMessage(complete ? "§aОбоз принят, хартия выдана."
                : "§7Когда всё готово, правитель может принять обоз: §f/sultan council claim");
    }

    private Chest loadedChest(Location loc) {
        if (loc == null || loc.getWorld() == null
                || !loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return null;
        return loc.getBlock().getState() instanceof Chest chest ? chest : null;
    }

    // --- Commands: /sultan ---

    public boolean handleCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return true;
        if (args.length == 0 || args[0].equalsIgnoreCase("info")) {
            String cityId = getPlayerCity(player);
            if (cityId == null) cityId = findCityNear(player.getLocation());
            if (cityId == null) {
                player.sendMessage("§eУ вас нет Султаната. Основать: §a/sultan create <название>");
                return true;
            }
            int trust = plugin.getConfig().getInt("cities." + cityId + ".trust", 50);
            int vassals = plugin.getConfig().getInt("cities." + cityId + ".vassals", 0);
            String name = plugin.getConfig().getString("cities." + cityId + ".name", cityId);
            String faith = plugin.getConfig().getString("cities." + cityId + ".faith", "ISLAM");
            player.sendMessage("§8§m----------------------------------------");
            player.sendMessage("§6§lСултанат: §f" + name + " §7(Ваша роль: §e" + getPlayerRole(player, cityId) + "§7)");
            player.sendMessage("§eГосударственная вера: §f" + ReligionModule.Faith.fromString(faith).getDisplay());
            player.sendMessage("§aДоверие подданных: §f" + trust + " §7| §eДанников: §f" + vassals);
            player.sendMessage("§7Границы: §fрадиус " + Math.round(getCityRadius()) + " §7| §fвысота ±" + Math.round(getCityHeight()));
            player.sendMessage("§7Привязка складов (смотреть на сундук): §f/sultan setbarn §7| §f/sultan settreasury");
            player.sendMessage("§7Наём: §f/sultan hire <имя> <farmer|worker|trader|janissary>");
            player.sendMessage("§7Штаб и первый обоз Тарика: §f/sultan council");
            player.sendMessage("§7Захват деревни: §f/sultan claim §7| Смена веры города: §f/sultan religion <islam|christianity|buddhism|secular>");
            player.sendMessage("§8§m----------------------------------------");
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "create", "создать" -> {
                if (args.length < 2) {
                    player.sendMessage("§eИспользование: §f/sultan create <Название>");
                    return true;
                }
                if (getPlayerCity(player) != null) {
                    player.sendMessage("§cВы уже состоите в Султанате! Нельзя перезаписать существующий город.");
                    return true;
                }
                double minDistance = getMinCityDistance();
                if (findCityWithinHorizontal(player.getLocation(), minDistance) != null) {
                    player.sendMessage("§cСлишком близко к чужому Султанату! Отойдите минимум на " + Math.round(minDistance) + " блоков.");
                    return true;
                }
                String cityName = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                String cityId = "city_" + player.getUniqueId().toString().substring(0, 8);
                setCityLocation(cityId, "center", player.getLocation());
                plugin.getConfig().set("cities." + cityId + ".name", cityName);
                plugin.getConfig().set("cities." + cityId + ".trust", 50);
                plugin.getConfig().set("cities." + cityId + ".faith", plugin.getReligionModule().getFaith(player).name());
                plugin.getConfig().set("cities." + cityId + ".roles." + player.getUniqueId(), "SULTAN");
                plugin.getConfig().set("player_cities." + player.getUniqueId(), cityId);
                plugin.saveConfig();
                if (plugin.getNpcAiModule() != null) {
                    plugin.getNpcAiModule().spawnAdvisorAt(player.getLocation());
                }
                player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
                Bukkit.broadcastMessage("§6§l[СУЛТАНАТ] §f" + player.getName() + " основал Султанат «§e" + cityName + "§f»!");
                player.sendMessage("§b[Советник] §fК вам приставлен §b§lМагистр Тарик§f! (Shift+ПКМ или «Тарик, ...» в чат)");
                return true;
            }
            case "council", "совет" -> {
                runCouncil(player, args);
                return true;
            }
            case "advisor", "советник" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !canCommandCity(player, cityId)) {
                    player.sendMessage("§cВы должны быть правителем/визирем Султаната.");
                    return true;
                }
                if (plugin.getNpcAiModule().hasNearbyAdvisor(player.getLocation(), 45.0)) {
                    player.sendMessage("§b[Магистр Тарик] §fЯ уже неподалёку! Напиши «Тарик, ...» или нажми Shift+ПКМ по мне.");
                    return true;
                }
                if (!player.hasPermission("kolbidjon.admin")) {
                    if (!player.getInventory().contains(Material.EMERALD, 8)) {
                        player.sendMessage("§cЧтобы пригласить нового Советника, нужно §e8 изумрудов§c.");
                        return true;
                    }
                    player.getInventory().removeItem(new ItemStack(Material.EMERALD, 8));
                }
                plugin.getNpcAiModule().spawnAdvisorAt(player.getLocation());
                player.sendMessage("§b[Советник] §aМагистр Тарик прибыл в Султанат!");
                return true;
            }
            case "setbarn", "амбар" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !canCommandCity(player, cityId)) {
                    player.sendMessage("§cВы должны быть правителем/визирем своего Султаната.");
                    return true;
                }
                Block target = player.getTargetBlockExact(6);
                if (target == null || !(target.getState() instanceof Chest)) {
                    player.sendMessage("§cПосмотрите на сундук (в радиусе 6 блоков), чтобы назначить Амбар!");
                    return true;
                }
                Location cityCenter = getCityLocation(cityId, "center");
                if (cityCenter == null || !isWithin(cityCenter, target.getLocation(), getCityRadius(), getCityHeight())) {
                    player.sendMessage("§cАмбар должен находиться внутри границ вашего Султаната.");
                    return true;
                }
                String storageOwner = getStorageCity(target.getLocation());
                if (storageOwner != null && !storageOwner.equals(cityId)) {
                    player.sendMessage("§cЭтот сундук уже принадлежит другому Султанату.");
                    return true;
                }
                if (sameBlock(getCityLocation(cityId, "treasury"), target.getLocation())) {
                    player.sendMessage("§cЭтот сундук уже назначен Казной. Выберите отдельный сундук.");
                    return true;
                }
                setCityLocation(cityId, "barn", target.getLocation());
                player.sendMessage("§a[Султанат] §fЭтот сундук назначен §eАмбаром§f (еда и стройматериалы).");
                return true;
            }
            case "settreasury", "казна" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !canCommandCity(player, cityId)) {
                    player.sendMessage("§cВы должны быть правителем/визирем своего Султаната.");
                    return true;
                }
                Block target = player.getTargetBlockExact(6);
                if (target == null || !(target.getState() instanceof Chest)) {
                    player.sendMessage("§cПосмотрите на сундук (в радиусе 6 блоков), чтобы назначить Казну!");
                    return true;
                }
                Location cityCenter = getCityLocation(cityId, "center");
                if (cityCenter == null || !isWithin(cityCenter, target.getLocation(), getCityRadius(), getCityHeight())) {
                    player.sendMessage("§cКазна должна находиться внутри границ вашего Султаната.");
                    return true;
                }
                String storageOwner = getStorageCity(target.getLocation());
                if (storageOwner != null && !storageOwner.equals(cityId)) {
                    player.sendMessage("§cЭтот сундук уже принадлежит другому Султанату.");
                    return true;
                }
                if (sameBlock(getCityLocation(cityId, "barn"), target.getLocation())) {
                    player.sendMessage("§cЭтот сундук уже назначен Амбаром. Выберите отдельный сундук.");
                    return true;
                }
                setCityLocation(cityId, "treasury", target.getLocation());
                player.sendMessage("§a[Султанат] §fЭтот сундук назначен §6Казной Султаната§f.");
                return true;
            }
            case "rank", "роль" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !"SULTAN".equals(getPlayerRole(player, cityId))) {
                    player.sendMessage("§cТолько Султан может назначать должности!");
                    return true;
                }
                if (args.length < 3) {
                    player.sendMessage("§eИспользование: §f/sultan rank <ник> <vizier|aga|citizen>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    player.sendMessage("§cИгрок не найден.");
                    return true;
                }
                String r = args[2].toUpperCase();
                if (!r.equals("VIZIER") && !r.equals("AGA") && !r.equals("CITIZEN")) {
                    player.sendMessage("§cРоли: VIZIER (Визирь), AGA (Ага Янычар), CITIZEN.");
                    return true;
                }
                plugin.getConfig().set("cities." + cityId + ".roles." + target.getUniqueId(), r);
                plugin.getConfig().set("player_cities." + target.getUniqueId(), cityId);
                plugin.saveConfig();
                player.sendMessage("§aНазначена роль §e" + r + " §aигроку §f" + target.getName());
                target.sendMessage("§6[Султанат] §aСултан назначил тебя на должность: §e" + r);
                return true;
            }
            case "hire", "нанять" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !canCommandCity(player, cityId)) {
                    player.sendMessage("§cНет прав командовать жителями.");
                    return true;
                }
                if (args.length < 3) {
                    player.sendMessage("§eИспользование: §f/sultan hire <ИмяЖителя> <farmer|worker|trader|janissary>");
                    return true;
                }
                CitizenJob job = CitizenJob.fromString(args[2]);
                for (Entity e : player.getNearbyEntities(20, 8, 20)) {
                    if (e instanceof Villager v && !isSpecialNpc(v)) {
                        String existingCity = v.getPersistentDataContainer().get(npcCityKey, PersistentDataType.STRING);
                        String nearCity = findCityNear(v.getLocation());
                        if ((existingCity != null && !existingCity.equals(cityId)) ||
                                (nearCity != null && !nearCity.equals(cityId))) {
                            continue;
                        }
                        ensureCitizenIdentity(v, cityId);
                        String vName = v.getPersistentDataContainer().get(npcNameKey, PersistentDataType.STRING);
                        if (vName != null && vName.equalsIgnoreCase(args[1])) {
                            v.getPersistentDataContainer().set(npcJobKey, PersistentDataType.STRING, job.name());
                            v.setProfession(job.getProfession());
                            updateVillagerLabel(v);
                            player.sendMessage("§a[Султанат] §f" + vName + " теперь: §e" + job.getLabel());
                            return true;
                        }
                    }
                }
                player.sendMessage("§cЖитель с именем '" + args[1] + "' не найден рядом (или принадлежит чужому городу).");
                return true;
            }
            case "religion", "религия" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !"SULTAN".equals(getPlayerRole(player, cityId))) {
                    player.sendMessage("§cТолько Султан может сменить государственную религию города!");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage("§eИспользование: §f/sultan religion <islam|christianity|buddhism|secular>");
                    return true;
                }
                ReligionModule rm = plugin.getReligionModule();
                ReligionModule.Faith nextFaith = switch (args[1].toLowerCase(Locale.ROOT)) {
                    case "islam", "ислам" -> ReligionModule.Faith.ISLAM;
                    case "christianity", "christian", "христианство", "православие" -> ReligionModule.Faith.CHRISTIANITY;
                    case "buddhism", "buddha", "буддизм", "будда" -> ReligionModule.Faith.BUDDHISM;
                    case "secular", "светский" -> ReligionModule.Faith.SECULAR;
                    default -> null;
                };
                if (nextFaith == null) {
                    player.sendMessage("§cНеизвестный путь. §f/sultan religion <islam|christianity|buddhism|secular>");
                    return true;
                }
                String curFaith = plugin.getConfig().getString("cities." + cityId + ".faith", "ISLAM");
                if (nextFaith.name().equals(curFaith)) {
                    player.sendMessage("§eВ вашем Султанате уже установлена эта вера!");
                    return true;
                }
                String lockMsg = rm.checkNegativeStandingLock(player, rm.getFaith(player));
                if (lockMsg != null) {
                    player.sendMessage(lockMsg);
                    return true;
                }
                int curTrust = plugin.getConfig().getInt("cities." + cityId + ".trust", 50);
                int reqTrust = nextFaith == ReligionModule.Faith.SECULAR ? 40 : 30;
                if (curTrust < reqTrust) {
                    player.sendMessage("§cДля смены государственной веры Султаната нужно Доверие города ≥ " + reqTrust + " (сейчас: " + curTrust + ")!");
                    return true;
                }
                if (rm.getFaith(player) != nextFaith && !rm.initiateFaith(player, nextFaith)) {
                    return true;
                }
                plugin.getConfig().set("cities." + cityId + ".faith", nextFaith.name());
                int trust = Math.max(0, curTrust - 12);
                plugin.getConfig().set("cities." + cityId + ".trust", trust);
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (cityId.equals(getPlayerCity(p))) {
                        if (rm.getFaith(p) == nextFaith) {
                            p.sendMessage("§6§l[УКАЗ СУЛТАНА] §fГосударственный путь Султаната теперь совпадает с твоим: " + nextFaith.getDisplay());
                        } else {
                            p.sendMessage("§6§l[УКАЗ СУЛТАНА] §fГосударственный путь Султаната изменён на: " + nextFaith.getDisplay() + " §7(прими путь через §e/religion§7 или у наставника, пройдя испытание!)");
                        }
                    }
                }
                plugin.saveConfig();
                return true;
            }
            case "raid", "набег" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !player.hasPermission("kolbidjon.admin")) return true;
                Location c = getCityLocation(cityId, "center");
                if (c != null) triggerRaid(cityId, c);
                return true;
            }
            case "claim", "захват" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !canCommandCity(player, cityId)) {
                    player.sendMessage("§cНужно состоять в руководстве Султаната.");
                    return true;
                }
                int currentVassals = plugin.getConfig().getInt("cities." + cityId + ".vassals", 0);
                if (currentVassals >= maxVassals()) {
                    player.sendMessage("§cДостигнут лимит данников: " + maxVassals() + ". Больше деревень этот Султанат не удержит.");
                    return true;
                }
                if (findCityNear(player.getLocation()) != null) {
                    player.sendMessage("§cЭта территория уже принадлежит Султанату!");
                    return true;
                }
                if (isVillageAlreadyClaimed(player.getLocation())) {
                    player.sendMessage("§cЭта деревня уже платит дань одному из Султанатов!");
                    return true;
                }
                long nowCap = System.currentTimeMillis();
                if (captureRemainingMobs.getOrDefault(player.getUniqueId(), 0) > 0) {
                    if (nowCap - captureStartedAt.getOrDefault(player.getUniqueId(), 0L) < 300_000L) {
                        player.sendMessage("§eВы уже начали захват! Победите оставшихся стражей.");
                        return true;
                    }
                    captureRemainingMobs.remove(player.getUniqueId());
                    capturePendingCity.remove(player.getUniqueId());
                    capturePendingLoc.remove(player.getUniqueId());
                }
                int villagers = 0;
                for (Entity e : player.getNearbyEntities(35, 15, 35)) {
                    if (e instanceof Villager v && !isSpecialNpc(v)) villagers++;
                }
                if (villagers < 2) {
                    player.sendMessage("§cРядом нет деревни для захвата (нужно минимум 2 обычных жителя).");
                    return true;
                }
                String claimSession = UUID.randomUUID().toString();
                capturePendingCity.put(player.getUniqueId(), cityId);
                capturePendingLoc.put(player.getUniqueId(), player.getLocation().clone());
                captureRemainingMobs.put(player.getUniqueId(), 3);
                captureStartedAt.put(player.getUniqueId(), nowCap);
                captureSessionIds.put(player.getUniqueId(), claimSession);
                for (int i = 0; i < 3; i++) {
                    Location sp = player.getLocation().add(random.nextInt(9) - 4, 0, random.nextInt(9) - 4);
                    int gy = StructureModule.findNaturalGroundY(player.getWorld(), sp.getBlockX(), sp.getBlockZ());
                    sp.setY(gy > 0 ? gy + 1 : player.getWorld().getHighestBlockYAt(sp) + 1);
                    Vindicator guard = (Vindicator) player.getWorld().spawnEntity(sp, EntityType.VINDICATOR);
                    guard.setCustomName("§cСтраж Деревни");
                    guard.setCustomNameVisible(true);
                    guard.setRemoveWhenFarAway(false);
                    guard.getPersistentDataContainer().set(villageDefenderKey, PersistentDataType.BYTE, (byte) 1);
                    guard.getPersistentDataContainer().set(captureOwnerKey, PersistentDataType.STRING, player.getUniqueId().toString());
                    guard.getPersistentDataContainer().set(captureSessionKey, PersistentDataType.STRING, claimSession);
                }
                player.sendMessage("§4[Захват деревни] §cПобеди 3 стражей деревни, чтобы присоединить её к Султанату!");
                return true;
            }
        }
        return false;
    }

    // --- Events: Chat Orders, Block Damage Tracking, Capture Victory ---

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onStorageOpen(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        if (!(event.getClickedBlock().getState() instanceof Chest)) return;
        Location loc = event.getClickedBlock().getLocation();
        String cityId = getStorageCity(loc);
        if (cityId == null) return;
        if (!canAccessStorage(event.getPlayer(), cityId, loc)) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§c[Султанат] §fЭто склад чужого Султаната.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHopperMove(InventoryMoveItemEvent event) {
        Location source = event.getSource().getLocation();
        if (source != null && getStorageCity(source) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreakTrack(BlockBreakEvent event) {
        Material t = event.getBlock().getType();
        if (t.name().contains("FENCE") || t.name().contains("PLANKS") || t == Material.COBBLESTONE || t == Material.DIRT_PATH || t == Material.GLASS_PANE) {
            String cityId = findCityNear(event.getBlock().getLocation());
            if (cityId != null) {
                recentDamaged.add(new DamagedBlock(cityId, event.getBlock().getLocation(), t));
                if (recentDamaged.size() > 60) recentDamaged.remove(0);
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onVillagerClick(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof Villager v)) return;
        if (isSpecialNpc(v)) {
            return;
        }
        String cityId = findCityNear(v.getLocation());
        if (cityId != null) {
            ensureCitizenIdentity(v, cityId);
            Player p = event.getPlayer();
            if (p.isSneaking() && canCommandCity(p, cityId)) {
                event.setCancelled(true);
                String name = v.getPersistentDataContainer().get(npcNameKey, PersistentDataType.STRING);
                CitizenJob job = getJob(v);
                p.sendMessage("§6[" + name + "] §fПрофессия: §e" + job.getLabel() + " §7| Прикажи в чат: §f«" + name + ", за мной» / «" + name + ", охраняй» / «" + name + ", почини» / «" + name + ", дорожка»");
            }
        }
    }

    @EventHandler
    public void onDefenderDeath(EntityDeathEvent event) {
        PersistentDataContainer pdc = event.getEntity().getPersistentDataContainer();
        if (!pdc.has(villageDefenderKey, PersistentDataType.BYTE)) return;
        String ownerRaw = pdc.get(captureOwnerKey, PersistentDataType.STRING);
        UUID ownerId = null;
        if (ownerRaw != null) {
            try {
                ownerId = UUID.fromString(ownerRaw);
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (ownerId == null && event.getEntity().getKiller() != null) {
            ownerId = event.getEntity().getKiller().getUniqueId();
        }
        if (ownerId == null) return;
        String mobSession = pdc.get(captureSessionKey, PersistentDataType.STRING);
        String activeSession = captureSessionIds.get(ownerId);
        if (mobSession != null && activeSession != null && !mobSession.equals(activeSession)) {
            return;
        }
        Player owner = Bukkit.getPlayer(ownerId);
        if (captureRemainingMobs.containsKey(ownerId)) {
            int rem = captureRemainingMobs.get(ownerId) - 1;
            if (rem <= 0) {
                captureRemainingMobs.remove(ownerId);
                captureStartedAt.remove(ownerId);
                captureSessionIds.remove(ownerId);
                String cityId = capturePendingCity.remove(ownerId);
                Location capLoc = capturePendingLoc.remove(ownerId);
                if (cityId != null) {
                    int vassals = plugin.getConfig().getInt("cities." + cityId + ".vassals", 0) + 1;
                    plugin.getConfig().set("cities." + cityId + ".vassals", vassals);
                    recordClaimedVillage(capLoc != null ? capLoc : event.getEntity().getLocation());
                    plugin.saveConfig();
                    String killerName = owner != null ? owner.getName() : "Султанат";
                    if (owner != null && plugin.getReligionModule() != null && plugin.getReligionModule().getFaith(owner) == ReligionModule.Faith.SECULAR) {
                        plugin.getReligionModule().addSecularMerit(owner, 6);
                        plugin.getReligionModule().markPathAction(owner);
                        plugin.updatePlayerRankDisplay(owner);
                        owner.sendMessage("§b✦ [Завоевание] §fДеревня покорена! +6 Доблесть (Всего: " + plugin.getReligionModule().getSecularMerit(owner) + ")");
                    }
                    Bukkit.broadcastMessage("§6§l[ЗАХВАТ] §e" + killerName + " §fзахватил деревню! Теперь она платит дань Султанату.");
                }
            } else {
                captureRemainingMobs.put(ownerId, rem);
                if (owner != null) {
                    owner.sendActionBar("§cОсталось стражей деревни: " + rem);
                }
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        pendingTaskType.remove(id);
        pendingTaskLoc.remove(id);
        pendingTaskUntil.remove(id);
        capturePendingCity.remove(id);
        capturePendingLoc.remove(id);
        captureRemainingMobs.remove(id);
        captureStartedAt.remove(id);
        captureSessionIds.remove(id);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChatOrder(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String msg = event.getMessage().trim();
        String lower = msg.toLowerCase();

        Bukkit.getScheduler().runTask(plugin, () -> processChatOrder(player, msg, lower));
    }

    private void processChatOrder(Player player, String msg, String lower) {
        if (plugin.getNpcAiModule() != null && plugin.getNpcAiModule().detectExplicitPersona(lower) != null) {
            return;
        }
        String cityId = getPlayerCity(player);
        if (cityId == null || !canCommandCity(player, cityId)) return;

        List<Villager> nearby = new ArrayList<>();
        for (Entity e : player.getNearbyEntities(20, 8, 20)) {
            if (e instanceof Villager v && !isSpecialNpc(v)) {
                String existingCity = v.getPersistentDataContainer().get(npcCityKey, PersistentDataType.STRING);
                String nearCity = findCityNear(v.getLocation());
                if ((existingCity != null && !existingCity.equals(cityId)) ||
                        (nearCity != null && !nearCity.equals(cityId))) {
                    continue;
                }
                ensureCitizenIdentity(v, cityId);
                nearby.add(v);
            }
        }
        if (nearby.isEmpty()) return;

        // Check if completing a 2-step order ("task" first, then "names")
        long now = System.currentTimeMillis();
        if (pendingTaskUntil.getOrDefault(player.getUniqueId(), 0L) >= now) {
            List<Villager> matched = matchVillagersByName(nearby, lower);
            if (!matched.isEmpty()) {
                String task = pendingTaskType.remove(player.getUniqueId());
                Location loc = pendingTaskLoc.remove(player.getUniqueId());
                pendingTaskUntil.remove(player.getUniqueId());
                executeOrder(player, cityId, matched, task, loc);
                return;
            }
        }

        String detectedTask = detectTask(lower);
        if (detectedTask == null) return;

        List<Villager> matched = matchVillagersByName(nearby, lower);
        if (lower.contains("стража") || lower.contains("янычар")) {
            for (Villager v : nearby) {
                if (getJob(v) == CitizenJob.JANISSARY && !matched.contains(v)) matched.add(v);
            }
        } else if (lower.contains("рабочи")) {
            for (Villager v : nearby) {
                if (getJob(v) == CitizenJob.WORKER && !matched.contains(v)) matched.add(v);
            }
        }

        if (!matched.isEmpty()) {
            executeOrder(player, cityId, matched, detectedTask, player.getLocation());
        } else {
            // Start 2-step order: ask who should perform it!
            pendingTaskType.put(player.getUniqueId(), detectedTask);
            pendingTaskLoc.put(player.getUniqueId(), player.getLocation());
            pendingTaskUntil.put(player.getUniqueId(), now + 15_000L);
            List<String> names = new ArrayList<>();
            for (Villager v : nearby) {
                names.add(v.getPersistentDataContainer().get(npcNameKey, PersistentDataType.STRING));
            }
            player.sendMessage("§6[Султанат] §fКого отправить на задачу? Напиши имя в чат: §e" + String.join(", ", names));
        }
    }

    private List<Villager> matchVillagersByName(List<Villager> nearby, String lowerMsg) {
        List<Villager> out = new ArrayList<>();
        for (Villager v : nearby) {
            String name = v.getPersistentDataContainer().get(npcNameKey, PersistentDataType.STRING);
            if (name != null && lowerMsg.contains(name.toLowerCase())) {
                out.add(v);
            }
        }
        return out;
    }

    private static boolean hasWord(String lower, String... words) {
        for (String w : words) {
            if (java.util.regex.Pattern.compile("(?<![а-яёa-z])" + java.util.regex.Pattern.quote(w) + "(?![а-яёa-z])").matcher(lower).find()) {
                return true;
            }
        }
        return false;
    }

    private String detectTask(String lower) {
        if (hasWord(lower, "за мной", "иди сюда", "ко мне")) return "FOLLOW";
        if (hasWord(lower, "стой", "охраняй", "на пост", "пост")) return "GUARD";
        if (lower.contains("дорожк") || lower.contains("тропин")) return "PATH";
        if (lower.contains("почини") || lower.contains("ремонт")) return "REPAIR";
        if (lower.contains("вышк") || hasWord(lower, "построй", "построй вышку")) return "WATCHTOWER";
        if (hasWord(lower, "домой", "в город")) return "HOME";
        return null;
    }

    private void executeOrder(Player player, String cityId, List<Villager> workers, String task, Location targetLoc) {
        Location center = getCityLocation(cityId, "center");
        Location barnLoc = getCityLocation(cityId, "barn");
        Chest barn = (barnLoc != null && barnLoc.getBlock().getState() instanceof Chest c) ? c : null;

        for (Villager v : workers) {
            String name = v.getPersistentDataContainer().get(npcNameKey, PersistentDataType.STRING);
            switch (task) {
                case "FOLLOW" -> {
                    guardPosts.remove(v.getUniqueId());
                    followingTarget.put(v.getUniqueId(), player.getUniqueId());
                    player.sendMessage("§a[" + name + "] §fСлушаюсь, повелитель! Иду за вами.");
                }
                case "GUARD" -> {
                    followingTarget.remove(v.getUniqueId());
                    guardPosts.put(v.getUniqueId(), targetLoc.clone());
                    v.getPathfinder().moveTo(targetLoc, 1.15);
                    player.sendMessage("§a[" + name + "] §fЗаступаю на охрану этой точки!");
                }
                case "HOME" -> {
                    followingTarget.remove(v.getUniqueId());
                    guardPosts.remove(v.getUniqueId());
                    if (center != null) v.getPathfinder().moveTo(center, 1.1);
                    player.sendMessage("§a[" + name + "] §fВозвращаюсь в город.");
                }
                case "PATH" -> {
                    followingTarget.remove(v.getUniqueId());
                    if (center == null) break;
                    v.getPathfinder().moveTo(targetLoc, 1.15);
                    buildPath(targetLoc, center);
                    player.sendMessage("§a[" + name + "] §fПроложил дорожку к центру города!");
                }
                case "REPAIR" -> {
                    followingTarget.remove(v.getUniqueId());
                    if (barn == null) {
                        player.sendMessage("§c[" + name + "] Сначала назначьте Амбар (/sultan setbarn) и положите туда стройматериалы!");
                        break;
                    }
                    int fixed = repairNearby(cityId, targetLoc, barn);
                    player.sendMessage("§a[" + name + "] §fПочинил повреждённых блоков: §e" + fixed);
                }
                case "WATCHTOWER" -> {
                    followingTarget.remove(v.getUniqueId());
                    if (!cityId.equals(findCityNear(targetLoc)) ||
                            plugin.isInMosque(targetLoc) ||
                            plugin.getReligionModule().isInChurch(targetLoc)) {
                        player.sendMessage("§c[" + name + "] Вышку можно строить только внутри своего Султаната (и вне Мечети/Церкви)!");
                        break;
                    }
                    if (!canPlaceWatchtower(targetLoc)) {
                        player.sendMessage("§c[" + name + "] Здесь мешают постройки! Выберите свободную площадку.");
                        break;
                    }
                    if (barn == null || !consumeMaterial(barn, Material.COBBLESTONE, 16)) {
                        player.sendMessage("§c[" + name + "] Для постройки вышки нужно 16 булыжника в Амбаре!");
                        break;
                    }
                    buildSmallWatchtower(targetLoc);
                    player.sendMessage("§a[" + name + "] §fСторожевая вышка возведена из камня Амбара!");
                }
            }
        }
    }

    private void buildPath(Location from, Location to) {
        if (from.getWorld() == null || !from.getWorld().equals(to.getWorld())) return;
        World w = from.getWorld();
        int steps = Math.min(25, (int) from.distance(to));
        int curY = from.getBlockY();
        for (int i = 0; i <= steps; i++) {
            double t = steps == 0 ? 0 : (double) i / steps;
            int x = (int) Math.round(from.getX() + (to.getX() - from.getX()) * t);
            int z = (int) Math.round(from.getZ() + (to.getZ() - from.getZ()) * t);
            for (int dy = 2; dy >= -2; dy--) {
                Block ground = w.getBlockAt(x, curY + dy - 1, z);
                Block above = w.getBlockAt(x, curY + dy, z);
                if (ground.getType().isSolid() && above.isPassable()) {
                    curY = curY + dy;
                    if (ground.getType() == Material.GRASS_BLOCK || ground.getType() == Material.DIRT || ground.getType() == Material.SAND) {
                        ground.setType(Material.DIRT_PATH);
                    }
                    break;
                }
            }
        }
    }

    private int repairNearby(String cityId, Location loc, Chest barn) {
        if (barn == null) return 0;
        int fixed = 0;
        List<DamagedBlock> done = new ArrayList<>();
        for (DamagedBlock db : recentDamaged) {
            if (cityId.equals(db.cityId()) && db.loc().getWorld().equals(loc.getWorld()) && db.loc().distanceSquared(loc) <= 225.0) {
                if (db.loc().getBlock().getType() == Material.AIR && consumeMaterial(barn, db.mat(), 1)) {
                    db.loc().getBlock().setType(db.mat());
                    fixed++;
                    done.add(db);
                }
            }
        }
        recentDamaged.removeAll(done);
        return fixed;
    }

    private boolean canPlaceWatchtower(Location center) {
        World w = center.getWorld();
        if (w == null) return false;
        int bx = center.getBlockX() + 2, by = center.getBlockY(), bz = center.getBlockZ() + 2;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int y = 0; y <= 5; y++) {
                    Material t = w.getBlockAt(bx + dx, by + y, bz + dz).getType();
                    if (t != Material.AIR && !w.getBlockAt(bx + dx, by + y, bz + dz).isPassable()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private boolean consumeMaterial(Chest barn, Material mat, int amount) {
        Inventory inv = barn.getInventory();
        if (!inv.contains(mat, amount)) return false;
        inv.removeItem(new ItemStack(mat, amount));
        return true;
    }

    private void buildSmallWatchtower(Location center) {
        World w = center.getWorld();
        if (w == null) return;
        int bx = center.getBlockX() + 2, by = center.getBlockY(), bz = center.getBlockZ() + 2;
        for (int y = 0; y < 4; y++) {
            w.getBlockAt(bx - 1, by + y, bz - 1).setType(Material.COBBLESTONE);
            w.getBlockAt(bx + 1, by + y, bz - 1).setType(Material.COBBLESTONE);
            w.getBlockAt(bx - 1, by + y, bz + 1).setType(Material.COBBLESTONE);
            w.getBlockAt(bx + 1, by + y, bz + 1).setType(Material.COBBLESTONE);
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                w.getBlockAt(bx + dx, by + 4, bz + dz).setType(Material.OAK_PLANKS);
                if (Math.abs(dx) == 1 || Math.abs(dz) == 1) {
                    w.getBlockAt(bx + dx, by + 5, bz + dz).setType(Material.COBBLESTONE_WALL);
                }
            }
        }
        w.getBlockAt(bx, by + 5, bz).setType(Material.TORCH);
    }
}
