package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Openable;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Door;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Pillager;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Vindicator;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class SultanateModule implements Listener, TabCompleter {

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

    public record RaidPlan(int waves, List<Integer> waveSizes, int totalRaiders) {
        public int waveSize(int wave) {
            if (wave < 1 || wave > waveSizes.size()) return 0;
            return waveSizes.get(wave - 1);
        }
    }

    private record StolenLoot(Location chestLoc, ItemStack item) {}

    private static final class TrackedDoor {
        final Location bottomLoc;
        long lastTouchedAt;
        TrackedDoor(Location bottomLoc, long lastTouchedAt) {
            this.bottomLoc = bottomLoc;
            this.lastTouchedAt = lastTouchedAt;
        }
    }

    private static final class ActiveRaidState {
        final String cityId;
        final Location center;
        final RaidPlan plan;
        final BossBar bossBar;
        final long startedAt;
        final double attackAngle;
        final String directionRu;
        final int maxSabotageBlocks;
        int currentWave = 1;
        long waveStartedAt;
        int waveRemaining = 0;
        int totalKilled = 0;
        int brokenBlocks = 0;
        boolean nextWaveScheduled = false;
        final Set<UUID> raiderIds = new LinkedHashSet<>();
        final Map<UUID, Long> lastSabotageAt = new HashMap<>();
        final Set<UUID> looterDone = new LinkedHashSet<>();
        final List<StolenLoot> stolenLoot = new ArrayList<>();
        final Map<UUID, Double> contributorDamage = new HashMap<>();

        ActiveRaidState(String cityId, Location center, RaidPlan plan, BossBar bossBar,
                        long startedAt, double attackAngle, String directionRu, int maxSabotageBlocks) {
            this.cityId = cityId;
            this.center = center;
            this.plan = plan;
            this.bossBar = bossBar;
            this.startedAt = startedAt;
            this.waveStartedAt = startedAt;
            this.attackAngle = attackAngle;
            this.directionRu = directionRu;
            this.maxSabotageBlocks = maxSabotageBlocks;
        }
    }

    private static final Set<Material> RAID_LOOTABLE_MATERIALS = Set.of(
            Material.BREAD, Material.WHEAT, Material.CARROT, Material.POTATO,
            Material.BAKED_POTATO, Material.BEETROOT, Material.APPLE,
            Material.COOKED_BEEF, Material.COOKED_PORKCHOP, Material.COOKED_CHICKEN, Material.COOKED_MUTTON,
            Material.COAL, Material.CHARCOAL, Material.STICK,
            Material.OAK_PLANKS, Material.SPRUCE_PLANKS, Material.BIRCH_PLANKS,
            Material.COBBLESTONE, Material.LEATHER, Material.WHITE_WOOL, Material.ARROW, Material.TORCH
    );

    private static final List<String> EASTERN_NAMES = Arrays.asList(
            "Юсуф", "Хасан", "Ибрагим", "Сулейман", "Карим", "Тимур", "Мустафа",
            "Дауд", "Омар", "Исмаил", "Ахмад", "Салим", "Рашид", "Халил", "Али", "Мансур"
    );

    public static final int DEFAULT_VILLAGER_SATIETY = 85;
    public static final long BED_CHUNK_RESCAN_TTL_MS = 60_000L;

    private static final Set<Material> HEARTY_VILLAGER_FOODS = Set.of(
            Material.BREAD,
            Material.BAKED_POTATO,
            Material.PUMPKIN_PIE,
            Material.COOKED_BEEF,
            Material.COOKED_PORKCHOP,
            Material.COOKED_MUTTON,
            Material.COOKED_CHICKEN,
            Material.COOKED_RABBIT,
            Material.COOKED_COD,
            Material.COOKED_SALMON,
            Material.MUSHROOM_STEW,
            Material.RABBIT_STEW,
            Material.BEETROOT_SOUP
    );

    private static final Set<Material> SIMPLE_VILLAGER_FOODS = Set.of(
            Material.CARROT,
            Material.POTATO,
            Material.BEETROOT,
            Material.APPLE,
            Material.MELON_SLICE,
            Material.SWEET_BERRIES,
            Material.GLOW_BERRIES,
            Material.DRIED_KELP,
            Material.COOKIE,
            Material.BEEF,
            Material.PORKCHOP,
            Material.MUTTON,
            Material.CHICKEN,
            Material.RABBIT,
            Material.COD,
            Material.SALMON,
            Material.TROPICAL_FISH
    );

    private final KolbidjonPlugin plugin;
    private final NamespacedKey npcNameKey;
    private final NamespacedKey npcJobKey;
    private final NamespacedKey npcCityKey;
    private final NamespacedKey raiderMobKey;
    private final NamespacedKey raidCityKey;
    private final NamespacedKey raidRoleKey;
    private final NamespacedKey villageDefenderKey;
    private final NamespacedKey captureOwnerKey;
    private final NamespacedKey captureSessionKey;
    private final NamespacedKey homeBedKey;
    private final NamespacedKey villagerSatietyKey;
    private final NamespacedKey workChestPdcKey;
    private final NamespacedKey workChestLegacyPdcKey;
    private final NamespacedKey workStationPdcKey;

    private final Map<UUID, String> pendingTaskType = new HashMap<>();
    private final Map<UUID, Location> pendingTaskLoc = new HashMap<>();
    private final Map<UUID, Long> pendingTaskUntil = new HashMap<>();
    private final Map<UUID, UUID> pendingBedBindVillager = new HashMap<>();
    private final Map<UUID, Long> pendingBedBindUntil = new HashMap<>();
    private final Map<UUID, UUID> followingTarget = new HashMap<>();
    private final Map<UUID, Location> guardPosts = new HashMap<>();
    private final Map<UUID, Integer> villagerStrayTicks = new HashMap<>();
    private final List<DamagedBlock> recentDamaged = new ArrayList<>();
    private final Map<UUID, String> capturePendingCity = new HashMap<>();
    private final Map<UUID, Location> capturePendingLoc = new HashMap<>();
    private final Map<UUID, Integer> captureRemainingMobs = new HashMap<>();
    private final Map<UUID, Long> captureStartedAt = new HashMap<>();
    private final Map<UUID, String> captureSessionIds = new HashMap<>();
    private final Map<UUID, Long> secularCityMeritCooldown = new HashMap<>();
    private final Map<String, BossBar> activeRaidBars = new HashMap<>();
    private final Map<String, Integer> activeRaidRemaining = new HashMap<>();
    private final Map<String, Integer> activeRaidTotal = new HashMap<>();
    private final Map<String, ActiveRaidState> activeRaids = new HashMap<>();
    private final Map<String, TrackedDoor> villagerTrackedDoors = new HashMap<>();
    private final Map<String, Long> lastBellRingAt = new HashMap<>();
    private final Map<String, Map<String, Integer>> cachedChunkVillagers = new HashMap<>();
    private final Map<String, Map<String, Integer>> cachedChunkBeds = new HashMap<>();
    private final Map<String, Long> bedChunkRescanAt = new HashMap<>();
    private final Map<UUID, Location> villagerSeekingFood = new HashMap<>();
    private final Map<UUID, Long> villagerSeekingFoodSince = new HashMap<>();
    private final Map<String, Long> lastHungerWarningAt = new HashMap<>();
    private boolean chunkCacheSaveScheduled = false;
    private final Random random = new Random();
    private CityDistrictModule districtModule;
    private CityDiplomacyAndEventsModule diplomacyModule;
    private CityMenuModule menuModule;

    public void setExtensions(CityDistrictModule districts, CityDiplomacyAndEventsModule diplomacy) {
        this.districtModule = districts;
        this.diplomacyModule = diplomacy;
    }

    public void setMenuModule(CityMenuModule menuModule) {
        this.menuModule = menuModule;
    }

    public SultanateModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        this.npcNameKey = new NamespacedKey(plugin, "sultanate_npc_name");
        this.homeBedKey = new NamespacedKey(plugin, "villager_home_bed");
        this.villagerSatietyKey = new NamespacedKey(plugin, "villager_satiety");
        this.workChestPdcKey = new NamespacedKey(plugin, "villager_work_chest");
        this.workChestLegacyPdcKey = new NamespacedKey(plugin, "villager_chest");
        this.workStationPdcKey = new NamespacedKey(plugin, "villager_workstation");
        this.npcJobKey = new NamespacedKey(plugin, "sultanate_npc_job");
        this.npcCityKey = new NamespacedKey(plugin, "sultanate_npc_city");
        this.raiderMobKey = new NamespacedKey(plugin, "sultanate_raider");
        this.raidCityKey = new NamespacedKey(plugin, "sultanate_raid_city");
        this.raidRoleKey = new NamespacedKey(plugin, "sultanate_raid_role");
        this.villageDefenderKey = new NamespacedKey(plugin, "village_defender");
        this.captureOwnerKey = new NamespacedKey(plugin, "capture_owner");
        this.captureSessionKey = new NamespacedKey(plugin, "capture_session");
        backfillStarterChunks();
        loadChunkCaches();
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

    public boolean isSpecialNpc(Villager v) {
        if (v == null) return false;
        PersistentDataContainer pdc = v.getPersistentDataContainer();
        return pdc.has(plugin.getKolbidjonNpcKey(), PersistentDataType.BYTE) ||
                pdc.has(plugin.getHaramVillagerKey(), PersistentDataType.BYTE) ||
                (plugin.getStructureModule() != null && plugin.getStructureModule().isApostate(v)) ||
                (plugin.getCityMerchantModule() != null && plugin.getCityMerchantModule().isMerchant(v)) ||
                (plugin.getNpcAiModule() != null && plugin.getNpcAiModule().isAiSpecialNpc(v)) ||
                (plugin.getSiliconValleyModule() != null && plugin.getSiliconValleyModule().isSiliconWorker(v));
    }

    public static boolean isEligibleCityVillagerData(boolean valid, boolean dead, boolean specialNpc,
                                                     String existingCityId, String targetCityId) {
        if (!valid || dead || specialNpc || targetCityId == null || targetCityId.isBlank()) {
            return false;
        }
        return existingCityId == null || existingCityId.isBlank() || targetCityId.equals(existingCityId);
    }

    public boolean isEligibleCityVillager(Villager v, String cityId) {
        if (v == null || cityId == null) return false;
        String existingCity = v.getPersistentDataContainer().get(npcCityKey, PersistentDataType.STRING);
        return isEligibleCityVillagerData(v.isValid(), v.isDead(), isSpecialNpc(v), existingCity, cityId);
    }

    public boolean cityExists(String cityId) {
        return cityId != null && plugin.getConfig().contains("cities." + cityId + ".center");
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

    // --- City Storage Helpers & Public Contract ---

    public YamlConfiguration getCitiesConfig() {
        return plugin.getConfig() instanceof YamlConfiguration yc ? yc : new YamlConfiguration();
    }

    public void saveCitiesConfig() {
        plugin.saveConfig();
    }

    public Set<String> getAllCityIds() {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cities");
        if (sec == null) return Collections.emptySet();
        Set<String> valid = new LinkedHashSet<>();
        for (String key : sec.getKeys(false)) {
            if (plugin.getConfig().isConfigurationSection("cities." + key)
                    && (plugin.getConfig().contains("cities." + key + ".center")
                    || plugin.getConfig().contains("cities." + key + ".owner"))) {
                valid.add(key);
            }
        }
        return valid;
    }

    public boolean hasCity(String cityId) {
        return cityId != null && plugin.getConfig().isConfigurationSection("cities." + cityId);
    }

    public boolean shareCity(Player first, Player second) {
        String city = getPlayerCity(first);
        return city != null && city.equals(getPlayerCity(second));
    }

    public String getPlayerCityId(UUID playerId) {
        if (playerId == null) return null;
        String direct = plugin.getConfig().getString("player_cities." + playerId);
        if (direct != null && hasCity(direct)) return direct;
        String uid = playerId.toString();
        for (String cityId : getAllCityIds()) {
            if (uid.equals(plugin.getConfig().getString("cities." + cityId + ".owner"))
                    || plugin.getConfig().contains("cities." + cityId + ".roles." + uid)) {
                return cityId;
            }
        }
        return null;
    }

    public String getPlayerCity(Player p) {
        return p == null ? null : getPlayerCityId(p.getUniqueId());
    }

    public String getCityDisplayName(String cityId) {
        if (cityId == null) return "";
        return plugin.getConfig().getString("cities." + cityId + ".name", cityId);
    }

    public static String formatCityChatTag(String color, String cityName, boolean isOwner) {
        if (cityName == null || cityName.isBlank()) return "";
        String clean = CityGovernance.sanitizeCustomText(cityName, 12);
        if (clean.isEmpty()) return "";
        String c = (color != null && !color.isBlank()) ? color : "§6";
        String crown = isOwner ? "♛" : "";
        return c + "[" + crown + clean + "] §f";
    }

    public static int calculateRaidReward(int level, int raidersCount) {
        int clampedLevel = Math.max(1, Math.min(5, level));
        int extraRaiders = Math.max(0, raidersCount - 4);
        return 8 + clampedLevel * 4 + extraRaiders * 2;
    }

    public static int calculateRaidMeritPool(int cityLevel, int totalRaiders) {
        int lvl = Math.max(1, Math.min(5, cityLevel));
        int raiders = Math.max(4, totalRaiders);
        return Math.max(10, Math.min(32, 6 + lvl * 3 + raiders));
    }

    public static Map<UUID, Integer> distributeRaidMerit(Map<UUID, Double> damageByPlayer, int totalPool) {
        Map<UUID, Integer> result = new java.util.LinkedHashMap<>();
        if (damageByPlayer == null || damageByPlayer.isEmpty() || totalPool <= 0) return result;
        double totalDmg = 0.0;
        for (Double d : damageByPlayer.values()) {
            if (d != null && d > 0.0) totalDmg += d;
        }
        if (totalDmg <= 0.0) return result;

        // Filter out tiny pokes (<10% of total damage) so bystanders don't leach raid merit
        Map<UUID, Double> qualified = new java.util.LinkedHashMap<>();
        double qualifiedDmg = 0.0;
        for (Map.Entry<UUID, Double> e : damageByPlayer.entrySet()) {
            double dmg = e.getValue() != null ? e.getValue() : 0.0;
            if (dmg > 0.0 && (dmg / totalDmg) >= 0.10) {
                qualified.put(e.getKey(), dmg);
                qualifiedDmg += dmg;
            }
        }
        if (qualified.isEmpty() || qualifiedDmg <= 0.0) return result;

        for (Map.Entry<UUID, Double> e : qualified.entrySet()) {
            double share = e.getValue() / qualifiedDmg;
            int award = (int) Math.round(totalPool * share);
            award = Math.max(2, Math.min(18, award));
            result.put(e.getKey(), award);
        }
        return result;
    }

    public static boolean isVillagerOperableDoor(Material mat) {
        if (mat == null) return false;
        String name = mat.name();
        return name.endsWith("_DOOR") && !name.equals("IRON_DOOR") && !name.endsWith("_TRAPDOOR");
    }

    public static boolean shouldCloseVillagerDoor(boolean isOpen, long elapsedMs,
                                                  boolean villagerNear, boolean playerNear) {
        return isOpen && elapsedMs >= 1200L && !villagerNear && !playerNear;
    }

    public static boolean isRaidCooldownReady(long nowMs, long lastRaidMs, int cooldownMinutes) {
        if (lastRaidMs <= 0L) return true;
        long cooldownMs = Math.max(1, cooldownMinutes) * 60_000L;
        return (nowMs - lastRaidMs) >= cooldownMs;
    }

    public static RaidPlan buildRaidPlan(int cityLevel, int villagerCount) {
        int lvl = Math.max(1, Math.min(5, cityLevel));
        int popBonus = villagerCount >= 12 ? 2 : (villagerCount >= 8 ? 1 : 0);
        return switch (lvl) {
            case 1 -> {
                int w1 = 6 + Math.min(1, popBonus);
                yield new RaidPlan(1, List.of(w1), w1);
            }
            case 2 -> {
                int w1 = 4;
                int w2 = 4 + Math.min(1, popBonus);
                yield new RaidPlan(2, List.of(w1, w2), w1 + w2);
            }
            case 3 -> {
                int w1 = 5;
                int w2 = 5 + Math.min(1, popBonus);
                yield new RaidPlan(2, List.of(w1, w2), w1 + w2);
            }
            case 4 -> {
                int w1 = 5;
                int w2 = 6 + Math.min(1, popBonus);
                yield new RaidPlan(2, List.of(w1, w2), w1 + w2);
            }
            default -> {
                int w1 = 5;
                int w2 = 5;
                int w3 = 5 + Math.min(2, popBonus);
                yield new RaidPlan(3, List.of(w1, w2, w3), w1 + w2 + w3);
            }
        };
    }

    public static String compassDirectionRu(double dx, double dz) {
        double angle = Math.toDegrees(Math.atan2(dz, dx)); // 0=East, 90=South, -90=North, ±180=West
        if (angle < 0) angle += 360.0;
        if (angle >= 337.5 || angle < 22.5) return "с Востока";
        if (angle < 67.5) return "с Юго-Востока";
        if (angle < 112.5) return "с Юга";
        if (angle < 157.5) return "с Юго-Запада";
        if (angle < 202.5) return "с Запада";
        if (angle < 247.5) return "с Северо-Запада";
        if (angle < 292.5) return "с Севера";
        return "с Северо-Востока";
    }

    public static boolean isValidRaidSpawnSpot(Material floorMat, boolean floorSolid,
                                               boolean feetPassable, boolean headPassable,
                                               boolean isLiquidFloor) {
        if (floorMat == null || !floorSolid || isLiquidFloor || !feetPassable || !headPassable) {
            return false;
        }
        String name = floorMat.name();
        if (name.endsWith("_LEAVES") || name.contains("GLASS") || name.contains("PANE")
                || name.endsWith("_FENCE") || name.endsWith("_WALL") || name.endsWith("_DOOR")
                || name.endsWith("_SLAB") || name.endsWith("_STAIRS") || name.endsWith("_BED")
                || name.contains("WATER") || name.contains("LAVA") || name.contains("ICE")
                || floorMat == Material.CACTUS || floorMat == Material.MAGMA_BLOCK
                || floorMat == Material.CAMPFIRE || floorMat == Material.SOUL_CAMPFIRE) {
            return false;
        }
        return true;
    }

    public static boolean isSabotageableBlock(Material mat) {
        if (mat == null) return false;
        if (isVillagerOperableDoor(mat)) return true;
        String name = mat.name();
        return mat == Material.GLASS || mat == Material.TINTED_GLASS || mat == Material.GLASS_PANE
                || name.endsWith("_STAINED_GLASS") || name.endsWith("_STAINED_GLASS_PANE");
    }

    public static boolean isLootableRaidItem(Material mat, boolean hasCustomMeta) {
        if (mat == null || hasCustomMeta) return false;
        return RAID_LOOTABLE_MATERIALS.contains(mat);
    }

    public static boolean shouldEvacuateForRaid(boolean isCitizen, boolean isGuard,
                                                boolean isSpecialNpc, boolean isAdvisor,
                                                boolean leashed, boolean raidActive) {
        if (!raidActive || leashed || isGuard) return false;
        return isAdvisor || (!isSpecialNpc && isCitizen);
    }

    public static final int BELL_GLOW_DURATION_TICKS = 20 * 15;
    public static final double BELL_GLOW_RADIUS = 128.0;

    public static boolean shouldAutoGlowRaiders(int aliveInWave, long waveElapsedMs) {
        return aliveInWave > 0 && (aliveInWave <= 2 || waveElapsedMs >= 90_000L);
    }

    public static double guardAggroRadius(boolean raidActive) {
        return raidActive ? 120.0 : 28.0;
    }

    public boolean isRaidActive(String cityId) {
        return cityId != null && activeRaids.containsKey(cityId);
    }

    public List<Monster> getActiveRaidMonsters(String cityId) {
        if (cityId == null) return Collections.emptyList();
        ActiveRaidState state = activeRaids.get(cityId);
        if (state == null || state.raiderIds.isEmpty()) return Collections.emptyList();
        List<Monster> out = new ArrayList<>();
        for (UUID rid : state.raiderIds) {
            Entity ent = Bukkit.getEntity(rid);
            if (ent instanceof Monster m && m.isValid() && !m.isDead()) {
                out.add(m);
            }
        }
        return out;
    }

    public Location getBoundBedLocation(Villager v) {
        if (v == null) return null;
        String raw = v.getPersistentDataContainer().get(homeBedKey, PersistentDataType.STRING);
        String[] parts = parseBedLocation(raw);
        if (parts == null) return null;
        World w = Bukkit.getWorld(parts[0]);
        if (w == null) return null;
        int bx = Integer.parseInt(parts[1]);
        int by = Integer.parseInt(parts[2]);
        int bz = Integer.parseInt(parts[3]);
        if (w.isChunkLoaded(bx >> 4, bz >> 4)) {
            Block b = w.getBlockAt(bx, by, bz);
            if (!isBedMaterial(b.getType())) {
                v.getPersistentDataContainer().remove(homeBedKey);
                return null;
            }
        }
        return new Location(w, bx, by, bz);
    }

    public String getPlayerCityTag(Player player) {
        if (player == null) return "";
        String cityId = getPlayerCityId(player.getUniqueId());
        if (cityId == null) return "";
        return formatCityChatTag(getCityColor(cityId), getCityDisplayName(cityId), isCityOwner(cityId, player.getUniqueId()));
    }

    public void refreshCityMembersDisplay(String cityId) {
        if (cityId == null) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (isCityMember(cityId, p.getUniqueId())) {
                plugin.updatePlayerRankDisplay(p);
            }
        }
    }

    public CityGovernance.CityType getCityType(String cityId) {
        if (cityId == null) return CityGovernance.CityType.SULTANATE;
        return CityGovernance.fromStored(plugin.getConfig().getString("cities." + cityId + ".type"));
    }

    public String getCityTypeLabel(String cityId) {
        if (cityId == null) return CityGovernance.CityType.SULTANATE.getDisplayName();
        String custom = plugin.getConfig().getString("cities." + cityId + ".custom_title", "");
        if (custom != null && !custom.isBlank()) {
            return custom;
        }
        return getCityType(cityId).getDisplayName();
    }

    public String getCityColor(String cityId) {
        if (cityId == null) return CityGovernance.CityType.SULTANATE.getDefaultColor();
        String stored = plugin.getConfig().getString("cities." + cityId + ".color", "");
        if (stored != null && !stored.isBlank()) {
            CityGovernance.ColorOption opt = CityGovernance.parseColor(stored);
            if (opt != null) return opt.code();
        }
        return getCityType(cityId).getDefaultColor();
    }

    public String getCityMotto(String cityId) {
        if (cityId == null) return "";
        String raw = plugin.getConfig().getString("cities." + cityId + ".motto", "");
        return raw == null ? "" : raw;
    }

    public String getPlayerRoleLabel(Player p, String cityId) {
        if (p == null || cityId == null) return "Житель";
        return getCityType(cityId).formatRole(getPlayerRole(p, cityId));
    }

    public int getTypeChangeCost(String cityId) {
        if (cityId != null && plugin.getConfig().getBoolean("cities." + cityId + ".free_type_change", false)) {
            return 0;
        }
        return Math.max(0, plugin.getConfig().getInt("sultanate.type-change-cost", 16));
    }

    public boolean changeCityType(Player player, String cityId, CityGovernance.CityType nextType) {
        if (player == null || cityId == null || nextType == null) return false;
        if (!isCityManager(cityId, player.getUniqueId())) {
            player.sendMessage("§c[Город] §fМенять форму правления может только правитель или заместитель.");
            return false;
        }
        CityGovernance.CityType current = getCityType(cityId);
        if (current == nextType) {
            player.sendMessage("§e[Город] §fВаш город уже имеет форму правления «" + nextType.getDefaultColor() + nextType.getDisplayName() + "§f».");
            return false;
        }
        int cost = getTypeChangeCost(cityId);
        if (cost > 0 && !spendFromTreasuryOrInventory(player, cityId, cost)) {
            player.sendMessage("§c[Город] §fНедостаточно изумрудов для смены формы правления! Нужно §e" + cost + " изумр.");
            return false;
        }
        plugin.getConfig().set("cities." + cityId + ".type", nextType.name());
        plugin.getConfig().set("cities." + cityId + ".free_type_change", false);
        if (!plugin.getConfig().contains("cities." + cityId + ".color_custom")) {
            plugin.getConfig().set("cities." + cityId + ".color", nextType.getDefaultColor());
        }
        plugin.saveConfig();
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.15f);
        String costNote = cost == 0 ? "§aбесплатно" : "§7-" + cost + " изумр.";
        Bukkit.broadcastMessage(getCityColor(cityId) + "§l[" + getCityTypeLabel(cityId) + "] §fГород «" + getCityColor(cityId) + getCityDisplayName(cityId) + "§f» провозглашён как " + nextType.getDefaultColor() + nextType.getDisplayName() + "§f!");
        player.sendMessage("§a[Город] §fФорма правления изменена (" + costNote + "§f). Бонус: §e" + nextType.getBonusDescription());
        return true;
    }

    public boolean changeCityColor(Player player, String cityId, CityGovernance.ColorOption color) {
        if (player == null || cityId == null || color == null) return false;
        if (!isCityManager(cityId, player.getUniqueId())) {
            player.sendMessage("§c[Город] §fМенять цвет города может только правитель или заместитель.");
            return false;
        }
        plugin.getConfig().set("cities." + cityId + ".color", color.code());
        plugin.getConfig().set("cities." + cityId + ".color_custom", true);
        plugin.saveConfig();
        refreshCityMembersDisplay(cityId);
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
        player.sendMessage("§a[Город] §fЦвет города изменён на " + color.code() + "§l" + color.russianName() + "§a!");
        return true;
    }

    public Location getCityCenter(String cityId) {
        return getCityLocation(cityId, "center");
    }

    public boolean isCityOwner(String cityId, UUID playerId) {
        if (cityId == null || playerId == null || !hasCity(cityId)) return false;
        String uid = playerId.toString();
        if (uid.equals(plugin.getConfig().getString("cities." + cityId + ".owner"))) return true;
        String role = plugin.getConfig().getString("cities." + cityId + ".roles." + uid, "");
        return "SULTAN".equalsIgnoreCase(role) || "OWNER".equalsIgnoreCase(role);
    }

    public boolean isCityMember(String cityId, UUID playerId) {
        if (cityId == null || playerId == null || !hasCity(cityId)) return false;
        return cityId.equals(getPlayerCityId(playerId))
                || isCityOwner(cityId, playerId)
                || plugin.getConfig().contains("cities." + cityId + ".roles." + playerId);
    }

    public boolean isCityManager(String cityId, UUID playerId) {
        if (cityId == null || playerId == null || !hasCity(cityId)) return false;
        if (isCityOwner(cityId, playerId)) return true;
        Player online = Bukkit.getPlayer(playerId);
        if (online != null && (online.hasPermission("kolbidjon.city.admin") || online.hasPermission("kolbidjon.admin"))) {
            return true;
        }
        String role = plugin.getConfig().getString("cities." + cityId + ".roles." + playerId, "");
        return "SULTAN".equalsIgnoreCase(role)
                || "OWNER".equalsIgnoreCase(role)
                || "DEPUTY".equalsIgnoreCase(role)
                || "VIZIER".equalsIgnoreCase(role)
                || "AGA".equalsIgnoreCase(role);
    }

    public int getCityTreasury(String cityId) {
        if (cityId == null || !hasCity(cityId)) return 0;
        Object raw = plugin.getConfig().get("cities." + cityId + ".treasury");
        if (raw instanceof Number n) {
            return Math.max(0, n.intValue());
        }
        return 0;
    }

    public void addCityTreasury(String cityId, int amount) {
        if (cityId == null || !hasCity(cityId)) return;
        migrateLegacyTreasuryChest(cityId);
        int next = Math.max(0, getCityTreasury(cityId) + amount);
        plugin.getConfig().set("cities." + cityId + ".treasury", next);
        plugin.saveConfig();
    }

    public boolean spendFromTreasuryOrInventory(Player player, String cityId, int amount) {
        if (amount <= 0) return true;
        if (player != null && player.hasPermission("kolbidjon.admin")) return true;
        if (cityId != null && player != null && isCityManager(cityId, player.getUniqueId())) {
            int treasury = getCityTreasury(cityId);
            int invEmeralds = countItem(player.getInventory(), Material.EMERALD);
            if (treasury + invEmeralds < amount) return false;
            int fromTreasury = Math.min(treasury, amount);
            int fromInv = amount - fromTreasury;
            if (fromTreasury > 0) {
                addCityTreasury(cityId, -fromTreasury);
            }
            if (fromInv > 0) {
                player.getInventory().removeItem(new ItemStack(Material.EMERALD, fromInv));
            }
            return true;
        }
        if (player == null) return false;
        int invEmeralds = countItem(player.getInventory(), Material.EMERALD);
        if (invEmeralds < amount) return false;
        player.getInventory().removeItem(new ItemStack(Material.EMERALD, amount));
        return true;
    }

    private void migrateLegacyTreasuryChest(String cityId) {
        Object raw = plugin.getConfig().get("cities." + cityId + ".treasury");
        if (raw instanceof String s && s.contains(",")) {
            if (!plugin.getConfig().contains("cities." + cityId + ".treasury_chest")) {
                plugin.getConfig().set("cities." + cityId + ".treasury_chest", s);
            }
            plugin.getConfig().set("cities." + cityId + ".treasury", 0);
        }
    }

    private Location getTreasuryChestLocation(String cityId) {
        Location loc = getCityLocation(cityId, "treasury_chest");
        if (loc != null) return loc;
        Object raw = plugin.getConfig().get("cities." + cityId + ".treasury");
        if (raw instanceof String s && s.contains(",")) {
            return getCityLocation(cityId, "treasury");
        }
        return null;
    }

    private void setTreasuryChestLocation(String cityId, Location loc) {
        setCityLocation(cityId, "treasury_chest", loc);
    }

    private String getPlayerRole(Player p, String cityId) {
        return plugin.getConfig().getString("cities." + cityId + ".roles." + p.getUniqueId(), "CITIZEN");
    }

    public boolean canCommandCity(Player p, String cityId) {
        if (p == null || cityId == null) return false;
        if (p.hasPermission("kolbidjon.city.admin") || p.hasPermission("kolbidjon.admin")) return true;
        return isCityManager(cityId, p.getUniqueId());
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
                || sameBlock(getTreasuryChestLocation(cityId), loc);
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
        return sameBlock(getTreasuryChestLocation(cityId), loc);
    }

    private boolean canAccessStorage(Player p, String cityId, Location loc) {
        if (p.hasPermission("kolbidjon.city.admin") || p.hasPermission("kolbidjon.admin")) return true;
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

    public boolean isNaturalGrowthEnabled() {
        return plugin.getConfig().getBoolean("sultanate.natural-growth-enabled", true);
    }

    public int getNaturalGrowthMax() {
        return Math.max(0, plugin.getConfig().getInt("sultanate.natural-growth-max", 12));
    }

    public double getNaturalGrowthChance() {
        return Math.max(0.0, Math.min(1.0, plugin.getConfig().getDouble("sultanate.natural-growth-chance", 0.06)));
    }

    public int getNaturalGrowthCooldownMinutes() {
        return Math.max(1, plugin.getConfig().getInt("sultanate.natural-growth-cooldown-minutes", 180));
    }

    public int getNaturalGrowthMinHappiness() {
        return Math.max(0, Math.min(100, plugin.getConfig().getInt("sultanate.natural-growth-min-happiness", 55)));
    }

    public boolean isHungerEnabled() {
        return plugin.getConfig().getBoolean("sultanate.hunger-enabled", true);
    }

    public int getHungerDecayPerCycle() {
        return Math.max(0, Math.min(30, plugin.getConfig().getInt("sultanate.hunger-decay-per-cycle", 6)));
    }

    public static int clampSatiety(int value) {
        return Math.max(0, Math.min(100, value));
    }

    public static boolean isVillagerEdibleFood(Material mat, boolean hasCustomPdc) {
        if (mat == null || hasCustomPdc) return false;
        return HEARTY_VILLAGER_FOODS.contains(mat) || SIMPLE_VILLAGER_FOODS.contains(mat);
    }

    public static int foodSatietyValue(Material mat) {
        if (mat == null) return 0;
        if (HEARTY_VILLAGER_FOODS.contains(mat)) return 40;
        if (SIMPLE_VILLAGER_FOODS.contains(mat)) return 25;
        return 0;
    }

    public static int computeCityFoodHappinessDelta(int avgSatiety, int availableFoodUnits, int villagerCount) {
        if (villagerCount <= 0) return 0;
        if (avgSatiety >= 75 && availableFoodUnits >= villagerCount) return 10;
        if (avgSatiety >= 60) return 5;
        if (avgSatiety >= 40) return 0;
        if (avgSatiety >= 20) return -8;
        return -15;
    }

    public int getVillagerSatiety(Villager v) {
        if (v == null) return DEFAULT_VILLAGER_SATIETY;
        Integer stored = v.getPersistentDataContainer().get(villagerSatietyKey, PersistentDataType.INTEGER);
        if (stored == null) return DEFAULT_VILLAGER_SATIETY;
        return clampSatiety(stored);
    }

    public void setVillagerSatiety(Villager v, int value) {
        if (v == null) return;
        v.getPersistentDataContainer().set(villagerSatietyKey, PersistentDataType.INTEGER, clampSatiety(value));
    }

    public int feedVillager(Villager v, Material foodMat) {
        if (v == null) return DEFAULT_VILLAGER_SATIETY;
        int gain = foodSatietyValue(foodMat);
        int next = clampSatiety(getVillagerSatiety(v) + gain);
        setVillagerSatiety(v, next);
        if (gain > 0 && v.isValid() && !v.isDead()) {
            v.getWorld().playSound(v.getLocation(), Sound.ENTITY_GENERIC_EAT, 0.75f, 1.0f);
            v.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, v.getLocation().add(0, 1.6, 0), 6, 0.3, 0.25, 0.3, 0.02);
        }
        return next;
    }

    public boolean hasCityBarn(String cityId) {
        return cityId != null && getCityLocation(cityId, "barn") != null;
    }

    private static boolean isCityFoodContainerType(Material mat) {
        return mat == Material.CHEST || mat == Material.TRAPPED_CHEST || mat == Material.BARREL;
    }

    private boolean isCustomItemStack(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        return !meta.getPersistentDataContainer().isEmpty() || meta.hasCustomModelData();
    }

    private boolean isEdibleFoodStack(ItemStack item) {
        return item != null && item.getAmount() > 0
                && isVillagerEdibleFood(item.getType(), isCustomItemStack(item));
    }

    private Location parseWorkLocPdc(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String[] parts = raw.split(",");
        if (parts.length != 4) return null;
        World w = Bukkit.getWorld(parts[0]);
        if (w == null) return null;
        try {
            return new Location(w, Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private String canonicalContainerKey(Location loc, Container container) {
        if (container != null && container.getInventory().getHolder() instanceof DoubleChest dc) {
            Location l = dc.getLocation();
            if (l != null && l.getWorld() != null) {
                return "dc:" + l.getWorld().getName() + ":" + Math.round(l.getX() * 2) + ":" + l.getBlockY() + ":" + Math.round(l.getZ() * 2);
            }
        }
        if (loc == null || loc.getWorld() == null) return "";
        return loc.getWorld().getName() + ":" + loc.getBlockX() + ":" + loc.getBlockY() + ":" + loc.getBlockZ();
    }

    private void addLoadedFoodContainer(List<Location> out, Set<String> seenKeys, Location loc, boolean barrelOnly) {
        if (loc == null || loc.getWorld() == null) return;
        World w = loc.getWorld();
        if (!w.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return;
        Block b = loc.getBlock();
        Material t = b.getType();
        if (barrelOnly ? (t != Material.BARREL) : !isCityFoodContainerType(t)) return;
        if (!(b.getState() instanceof Container container)) return;
        String key = canonicalContainerKey(b.getLocation(), container);
        if (seenKeys.add(key)) {
            out.add(b.getLocation());
        }
    }

    private List<Villager> collectLoadedCityVillagers(String cityId) {
        List<Villager> out = new ArrayList<>();
        if (cityId == null || !hasCity(cityId)) return out;
        Set<UUID> seen = new java.util.HashSet<>();
        Set<String> ownedChunks = getCityChunks(cityId);
        if (!ownedChunks.isEmpty()) {
            for (String raw : ownedChunks) {
                String[] parts = raw.split(":");
                if (parts.length != 3) continue;
                World w = Bukkit.getWorld(parts[0]);
                if (w == null) continue;
                try {
                    int cx = Integer.parseInt(parts[1]);
                    int cz = Integer.parseInt(parts[2]);
                    if (!w.isChunkLoaded(cx, cz)) continue;
                    Chunk chunk = w.getChunkAt(cx, cz);
                    if (!chunk.isEntitiesLoaded()) continue;
                    for (Entity e : chunk.getEntities()) {
                        if (e instanceof Villager v && isEligibleCityVillager(v, cityId) && seen.add(v.getUniqueId())) {
                            out.add(v);
                        }
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            return out;
        }
        Location center = getCityLocation(cityId, "center");
        if (center == null || center.getWorld() == null) return out;
        for (Entity e : center.getWorld().getNearbyEntities(center, getCityRadius(), getCityHeight(), getCityRadius(),
                entity -> entity instanceof Villager)) {
            if (e instanceof Villager v && isEligibleCityVillager(v, cityId) && seen.add(v.getUniqueId())) {
                out.add(v);
            }
        }
        return out;
    }

    private boolean isAnyCityChunkLoaded(String cityId) {
        if (cityId == null || !hasCity(cityId)) return false;
        Location barnLoc = getCityLocation(cityId, "barn");
        if (barnLoc != null && barnLoc.getWorld() != null
                && barnLoc.getWorld().isChunkLoaded(barnLoc.getBlockX() >> 4, barnLoc.getBlockZ() >> 4)) {
            return true;
        }
        for (String raw : getCityChunks(cityId)) {
            String[] parts = raw.split(":");
            if (parts.length != 3) continue;
            World w = Bukkit.getWorld(parts[0]);
            if (w == null) continue;
            try {
                if (w.isChunkLoaded(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]))) {
                    return true;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return false;
    }

    private List<Location> collectCityFoodContainers(String cityId, List<Villager> loadedCitizens) {
        List<Location> out = new ArrayList<>();
        Set<String> seenKeys = new java.util.HashSet<>();
        // Priority 1: City Barn (Chest or Barrel)
        addLoadedFoodContainer(out, seenKeys, getCityLocation(cityId, "barn"), false);
        // Priority 2: Bound work chests/barrels of this city's FARMER, BUTCHER, and FISHERMAN villagers
        if (loadedCitizens != null) {
            for (Villager v : loadedCitizens) {
                Villager.Profession prof = v.getProfession();
                if (prof != Villager.Profession.FARMER
                        && prof != Villager.Profession.BUTCHER
                        && prof != Villager.Profession.FISHERMAN) {
                    continue;
                }
                PersistentDataContainer pdc = v.getPersistentDataContainer();
                String chestRaw = pdc.get(workChestPdcKey, PersistentDataType.STRING);
                if (chestRaw == null || chestRaw.isBlank()) {
                    chestRaw = pdc.get(workChestLegacyPdcKey, PersistentDataType.STRING);
                }
                addLoadedFoodContainer(out, seenKeys, parseWorkLocPdc(chestRaw), false);
                if (prof == Villager.Profession.FISHERMAN) {
                    String stationRaw = pdc.get(workStationPdcKey, PersistentDataType.STRING);
                    addLoadedFoodContainer(out, seenKeys, parseWorkLocPdc(stationRaw), true);
                }
            }
        }
        return out;
    }

    private int countEdibleFoodInContainer(Location loc) {
        if (loc == null || loc.getWorld() == null) return 0;
        if (!loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return 0;
        if (!(loc.getBlock().getState() instanceof Container container)) return 0;
        int total = 0;
        for (ItemStack it : container.getInventory().getContents()) {
            if (isEdibleFoodStack(it)) {
                total += it.getAmount();
            }
        }
        return total;
    }

    private int countEdibleFoodInContainers(List<Location> containers) {
        int total = 0;
        if (containers == null) return 0;
        for (Location loc : containers) {
            total += countEdibleFoodInContainer(loc);
        }
        return total;
    }

    private Material takeOneEdibleFromContainer(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        if (!loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return null;
        if (!(loc.getBlock().getState() instanceof Container container)) return null;
        Inventory inv = container.getInventory();
        int bestSlot = -1;
        int bestValue = -1;
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (!isEdibleFoodStack(it)) continue;
            int val = foodSatietyValue(it.getType());
            if (val > bestValue) {
                bestValue = val;
                bestSlot = i;
                if (val >= 40) break;
            }
        }
        if (bestSlot < 0) return null;
        ItemStack chosen = inv.getItem(bestSlot);
        if (chosen == null) return null;
        Material eaten = chosen.getType();
        if (chosen.getAmount() <= 1) {
            inv.setItem(bestSlot, null);
        } else {
            chosen.setAmount(chosen.getAmount() - 1);
        }
        return eaten;
    }

    private Location findNearestFoodContainerWithFood(Location from, List<Location> containers) {
        if (from == null || from.getWorld() == null || containers == null || containers.isEmpty()) return null;
        Location best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (Location cLoc : containers) {
            if (cLoc == null || cLoc.getWorld() == null || !cLoc.getWorld().equals(from.getWorld())) continue;
            if (countEdibleFoodInContainer(cLoc) <= 0) continue;
            double dSq = from.distanceSquared(cLoc.clone().add(0.5, 0.5, 0.5));
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                best = cLoc;
            }
        }
        return best;
    }

    public int getCityAverageSatiety(String cityId) {
        if (cityId == null || !hasCity(cityId)) return DEFAULT_VILLAGER_SATIETY;
        List<Villager> loaded = collectLoadedCityVillagers(cityId);
        if (!loaded.isEmpty()) {
            int sum = 0;
            for (Villager v : loaded) {
                sum += getVillagerSatiety(v);
            }
            return clampSatiety((int) Math.round((double) sum / loaded.size()));
        }
        return clampSatiety(plugin.getConfig().getInt("cities." + cityId + ".food_avg_satiety", DEFAULT_VILLAGER_SATIETY));
    }

    public static boolean shouldFallbackToCachedFoodStock(int loadedContainerCount,
                                                          int loadedCitizenCount,
                                                          boolean hasBarn,
                                                          boolean barnChunkLoaded) {
        if (loadedContainerCount > 0) return false;
        return loadedCitizenCount <= 0 || (hasBarn && !barnChunkLoaded);
    }

    private boolean isLocationChunkLoaded(Location loc) {
        return loc != null && loc.getWorld() != null
                && loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
    }

    public int getCityAvailableFoodCount(String cityId) {
        if (cityId == null || !hasCity(cityId)) return 0;
        if (!isAnyCityChunkLoaded(cityId)) {
            return Math.max(0, plugin.getConfig().getInt("cities." + cityId + ".food_stock", 0));
        }
        List<Villager> loaded = collectLoadedCityVillagers(cityId);
        List<Location> containers = collectCityFoodContainers(cityId, loaded);
        Location barnLoc = getCityLocation(cityId, "barn");
        if (shouldFallbackToCachedFoodStock(containers.size(), loaded.size(), barnLoc != null, isLocationChunkLoaded(barnLoc))) {
            return Math.max(0, plugin.getConfig().getInt("cities." + cityId + ".food_stock", 0));
        }
        return countEdibleFoodInContainers(containers);
    }

    public int getCityNaturalGrowthLimit(String cityId) {
        return computeNaturalGrowthLimit(getCityVillagerCap(cityId), getNaturalGrowthMax());
    }

    public int getCityBedCount(String cityId) {
        Location center = getCityLocation(cityId, "center");
        if (center == null || center.getWorld() == null) return 0;
        return scanBedsNear(cityId, center);
    }

    public static int effectiveGrowthCooldownMinutes(int baseCooldownMinutes, int happiness) {
        int base = Math.max(1, baseCooldownMinutes);
        if (happiness >= 85) {
            return Math.max(5, (int) Math.round(base * 0.48));
        }
        if (happiness >= 70) {
            return Math.max(5, (int) Math.round(base * 0.72));
        }
        return base;
    }

    public static double effectiveGrowthChance(double baseChance, int happiness) {
        double clamped = Math.max(0.0, Math.min(1.0, baseChance));
        if (happiness >= 85) {
            return Math.min(1.0, clamped * 2.0);
        }
        if (happiness >= 70) {
            return Math.min(1.0, clamped * 1.5);
        }
        return clamped;
    }

    public static int computeRemainingCooldownMinutes(long nowMs, long lastBirthMs, int effectiveCooldownMinutes) {
        if (lastBirthMs <= 0L) return 0;
        long cooldownMs = Math.max(1, effectiveCooldownMinutes) * 60_000L;
        long elapsed = nowMs - lastBirthMs;
        if (elapsed >= cooldownMs) return 0;
        long remainingMs = cooldownMs - Math.max(0L, elapsed);
        return (int) Math.ceil(remainingMs / 60_000.0);
    }

    public int getNaturalGrowthRemainingCooldownMinutes(String cityId, int happiness) {
        if (cityId == null) return 0;
        long lastBirthMs = plugin.getConfig().getLong("cities." + cityId + ".last_birth_at", 0L);
        int effCooldown = effectiveGrowthCooldownMinutes(getNaturalGrowthCooldownMinutes(), happiness);
        return computeRemainingCooldownMinutes(System.currentTimeMillis(), lastBirthMs, effCooldown);
    }

    private static String normalizeChunkKeyForYaml(String chunkKey) {
        if (chunkKey == null) return "";
        return chunkKey.replace(':', '_').replace('.', '_');
    }

    public static int mergeChunkCounts(Set<String> ownedChunks,
                                       Map<String, Integer> loadedLiveCounts,
                                       Map<String, Integer> cachedCounts) {
        if (ownedChunks == null || ownedChunks.isEmpty()) return 0;
        int total = 0;
        for (String key : ownedChunks) {
            if (key == null) continue;
            if (loadedLiveCounts != null && loadedLiveCounts.containsKey(key)) {
                total += Math.max(0, loadedLiveCounts.getOrDefault(key, 0));
            } else if (cachedCounts != null && cachedCounts.containsKey(key)) {
                total += Math.max(0, cachedCounts.getOrDefault(key, 0));
            }
        }
        return total;
    }

    private void loadChunkCaches() {
        cachedChunkVillagers.clear();
        cachedChunkBeds.clear();
        for (String cityId : getAllCityIds()) {
            Map<String, Integer> vMap = new HashMap<>();
            Map<String, Integer> bMap = new HashMap<>();
            for (String rawKey : getCityChunks(cityId)) {
                String norm = normalizeChunkKeyForYaml(rawKey);
                String vPath = "cities." + cityId + ".chunk_cache.villagers." + norm;
                String bPath = "cities." + cityId + ".chunk_cache.beds." + norm;
                if (plugin.getConfig().contains(vPath)) {
                    vMap.put(rawKey, Math.max(0, plugin.getConfig().getInt(vPath, 0)));
                }
                if (plugin.getConfig().contains(bPath)) {
                    bMap.put(rawKey, Math.max(0, plugin.getConfig().getInt(bPath, 0)));
                }
            }
            if (!vMap.isEmpty()) cachedChunkVillagers.put(cityId, vMap);
            if (!bMap.isEmpty()) cachedChunkBeds.put(cityId, bMap);
        }
    }

    private boolean updateChunkCacheInConfig(String cityId, String rawChunkKey, Integer villagers, Integer beds) {
        if (cityId == null || rawChunkKey == null) return false;
        String norm = normalizeChunkKeyForYaml(rawChunkKey);
        boolean changed = false;
        if (villagers != null) {
            int val = Math.max(0, villagers);
            cachedChunkVillagers.computeIfAbsent(cityId, k -> new HashMap<>()).put(rawChunkKey, val);
            String path = "cities." + cityId + ".chunk_cache.villagers." + norm;
            if (!plugin.getConfig().contains(path) || plugin.getConfig().getInt(path, -1) != val) {
                plugin.getConfig().set(path, val);
                changed = true;
            }
        }
        if (beds != null) {
            int val = Math.max(0, beds);
            cachedChunkBeds.computeIfAbsent(cityId, k -> new HashMap<>()).put(rawChunkKey, val);
            String path = "cities." + cityId + ".chunk_cache.beds." + norm;
            if (!plugin.getConfig().contains(path) || plugin.getConfig().getInt(path, -1) != val) {
                plugin.getConfig().set(path, val);
                changed = true;
            }
        }
        return changed;
    }

    private void scheduleChunkCacheSave() {
        if (chunkCacheSaveScheduled || !plugin.isEnabled()) return;
        chunkCacheSaveScheduled = true;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            chunkCacheSaveScheduled = false;
            plugin.saveConfig();
        }, 100L);
    }

    public static int computeChunkSectionIndex(int worldY, int minWorldHeight) {
        return (worldY - minWorldHeight) >> 4;
    }

    public static boolean shouldRescanBedChunk(boolean hasCachedValue, long nowMs, long lastScannedMs, long ttlMs) {
        if (!hasCachedValue || lastScannedMs <= 0L) return true;
        return (nowMs - lastScannedMs) >= Math.max(1L, ttlMs);
    }

    public static String formatCityFoodInfoLine(int avgSatiety, int foodStock, boolean hasBarn) {
        String satColor = avgSatiety >= 60 ? "§a" : (avgSatiety >= 40 ? "§e" : "§c");
        if (hasBarn) {
            return "§6Питание: " + satColor + avgSatiety + "% §7(Амбар + фермеры: §e" + foodStock + " еды§7)";
        }
        if (foodStock > 0) {
            return "§6Питание: " + satColor + avgSatiety + "% §7(из сундуков фермеров: §e" + foodStock + " еды§7 | общий Амбар: §e/city setbarn§7)";
        }
        return "§6Питание: " + satColor + avgSatiety + "% §c(нет еды! Поставь Амбар: §e/city setbarn §cили сундук Фермера/Мясника/Рыбака)";
    }

    private int countLiveBedsInChunk(Chunk chunk, int centerY, int cityHeight) {
        if (chunk == null) return 0;
        World w = chunk.getWorld();
        if (w == null) return 0;
        int maxDy = Math.max(4, cityHeight);
        int minWorldY = w.getMinHeight();
        int maxWorldY = w.getMaxHeight() - 1;
        int minY = Math.max(minWorldY, centerY - maxDy);
        int maxY = Math.min(maxWorldY, centerY + maxDy);
        if (minY > maxY) return 0;

        ChunkSnapshot snap = chunk.getChunkSnapshot(false, false, false);
        int totalSections = (w.getMaxHeight() - minWorldY) >> 4;
        int startSec = computeChunkSectionIndex(minY, minWorldY);
        int endSec = computeChunkSectionIndex(maxY, minWorldY);
        int beds = 0;

        for (int secIdx = startSec; secIdx <= endSec; secIdx++) {
            if (secIdx >= 0 && secIdx < totalSections && snap.isSectionEmpty(secIdx)) {
                continue;
            }
            int secBottomY = Math.max(minY, minWorldY + (secIdx << 4));
            int secTopY = Math.min(maxY, minWorldY + (secIdx << 4) + 15);
            for (int y = secBottomY; y <= secTopY; y++) {
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        Material mat = snap.getBlockType(x, y, z);
                        if (isBedMaterial(mat)
                                && snap.getBlockData(x, y, z) instanceof Bed bedData
                                && bedData.getPart() == Bed.Part.HEAD) {
                            beds++;
                        }
                    }
                }
            }
        }
        return beds;
    }

    private int countLiveVillagersInChunk(Chunk chunk, String cityId, UUID excludeEntityId) {
        if (chunk == null || cityId == null) return 0;
        int count = 0;
        Set<UUID> seen = new java.util.HashSet<>();
        for (Entity e : chunk.getEntities()) {
            if (e instanceof Villager v
                    && (excludeEntityId == null || !excludeEntityId.equals(v.getUniqueId()))
                    && isEligibleCityVillager(v, cityId)
                    && seen.add(v.getUniqueId())) {
                count++;
            }
        }
        return count;
    }

    public void refreshOwnedChunkCache(String cityId, Chunk chunk, UUID excludeEntityId, boolean saveSoon) {
        if (cityId == null || chunk == null || !hasCity(cityId)) return;
        String rawKey = getChunkKey(chunk);
        if (rawKey == null || !getCityChunks(cityId).contains(rawKey)) return;
        Integer liveVillagers = chunk.isEntitiesLoaded()
                ? countLiveVillagersInChunk(chunk, cityId, excludeEntityId)
                : null;
        Integer liveBeds = null;
        Location center = getCityLocation(cityId, "center");
        if (center != null && center.getWorld() != null && center.getWorld().equals(chunk.getWorld())) {
            liveBeds = countLiveBedsInChunk(chunk, center.getBlockY(), (int) Math.ceil(getCityHeight()));
            bedChunkRescanAt.put(cityId + "|" + rawKey, System.currentTimeMillis());
        }
        boolean changed = updateChunkCacheInConfig(cityId, rawKey, liveVillagers, liveBeds);
        if (changed && saveSoon) {
            scheduleChunkCacheSave();
        }
    }

    public static long packChunkKey(int cx, int cz) {
        return (((long) cx) << 32) | (cz & 0xffffffffL);
    }

    public static int unpackChunkX(long key) {
        return (int) (key >> 32);
    }

    public static int unpackChunkZ(long key) {
        return (int) key;
    }

    /**
     * Collects all unique chunk keys to scan for city beds: the legacy square around the center
     * plus every owned chunk of the city in the same world.
     */
    public static Set<Long> collectBedScanChunkKeys(int centerBlockX, int centerBlockZ, int bedRadius,
                                                    Collection<String> cityChunks, String worldName) {
        Set<Long> keys = new LinkedHashSet<>();
        int r = Math.max(0, bedRadius);
        int minChunkX = (centerBlockX - r) >> 4;
        int maxChunkX = (centerBlockX + r) >> 4;
        int minChunkZ = (centerBlockZ - r) >> 4;
        int maxChunkZ = (centerBlockZ + r) >> 4;
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                keys.add(packChunkKey(cx, cz));
            }
        }
        if (cityChunks != null && worldName != null) {
            for (String raw : cityChunks) {
                if (raw == null) continue;
                String[] parts = raw.split(":");
                if (parts.length != 3 || !worldName.equals(parts[0])) continue;
                try {
                    int cx = Integer.parseInt(parts[1]);
                    int cz = Integer.parseInt(parts[2]);
                    keys.add(packChunkKey(cx, cz));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return keys;
    }

    /**
     * Checks whether a bed head block belongs to the city's population bed count.
     * Beds inside any owned chunk count within cityHeight; beds outside owned chunks only count
     * within the legacy bedRadius/bedHeight box around the center.
     */
    public static boolean isBedCountedForCity(boolean inOwnedChunk, int bedX, int bedY, int bedZ,
                                              int centerX, int centerY, int centerZ,
                                              int bedRadius, int bedHeight, int cityHeight) {
        int dy = Math.abs(bedY - centerY);
        if (inOwnedChunk) {
            return dy <= Math.max(4, cityHeight);
        }
        return Math.abs(bedX - centerX) <= Math.max(0, bedRadius)
                && Math.abs(bedZ - centerZ) <= Math.max(0, bedRadius)
                && dy <= Math.max(4, bedHeight);
    }

    public static int computeNaturalGrowthLimit(int cityVillagerCap, int configuredMax) {
        if (cityVillagerCap <= 0 || configuredMax <= 0) return 0;
        return Math.min(cityVillagerCap, configuredMax);
    }

    public static boolean shouldSpawnNaturalVillager(boolean growthEnabled, int totalVillagers, int beds,
                                                     int growthLimit, int trust, double roll, double chance) {
        return shouldSpawnNaturalVillager(growthEnabled, totalVillagers, beds, growthLimit, trust,
                60, 55, 1_000_000L, 0L, 25, roll, chance);
    }

    public static boolean shouldSpawnNaturalVillager(boolean growthEnabled, int totalVillagers, int beds,
                                                     int growthLimit, int trust, int happiness, int minHappiness,
                                                     long nowMs, long lastBirthMs, int baseCooldownMin,
                                                     double roll, double baseChance) {
        if (!growthEnabled || totalVillagers <= 0 || growthLimit <= 0) return false;
        if (totalVillagers >= growthLimit) return false;
        if (beds <= totalVillagers) return false;
        if (trust < 40) return false;
        if (happiness < Math.max(0, minHappiness)) return false;
        int effCooldown = effectiveGrowthCooldownMinutes(baseCooldownMin, happiness);
        if (lastBirthMs > 0L && (nowMs - lastBirthMs) < effCooldown * 60_000L) return false;
        double effChance = effectiveGrowthChance(baseChance, happiness);
        return effChance > 0.0 && roll >= 0.0 && roll < effChance;
    }

    public static String formatGrowthStatusLine(boolean growthEnabled, int villagers, int beds,
                                                int growthLimit, int trust) {
        if (!growthEnabled || growthLimit <= 0) {
            return "§7Рост: §cвыкл.";
        }
        if (villagers >= growthLimit) {
            return "§7Рост: §aмакс. (" + growthLimit + ")";
        }
        if (trust < 40) {
            return "§7Рост: §eнужно доверие ≥40";
        }
        if (beds > villagers) {
            return "§7Рост: §aидёт §7(до " + growthLimit + ")";
        }
        return "§7Рост: §eнужно >" + villagers + " кроватей";
    }

    public static String formatCooldownDurationRu(int minutes) {
        int safe = Math.max(0, minutes);
        if (safe < 60) {
            return safe + " мин.";
        }
        int hours = safe / 60;
        int rem = safe % 60;
        return rem == 0 ? (hours + "ч") : (hours + "ч " + rem + "м");
    }

    public static String formatGrowthStatusLine(boolean growthEnabled, int villagers, int beds,
                                                int growthLimit, int trust, int happiness,
                                                int cooldownMinutesRemaining) {
        if (!growthEnabled || growthLimit <= 0) {
            return "§7Рост: §cвыкл.";
        }
        if (villagers >= growthLimit) {
            return "§7Рост: §aмакс. (" + growthLimit + ")";
        }
        if (villagers <= 0) {
            return "§7Рост: §eнужен ≥1 житель";
        }
        if (trust < 40) {
            return "§7Рост: §eнужно доверие ≥40";
        }
        if (happiness < 55) {
            return "§7Рост: §eнужно счастье ≥55% §7(сейчас " + happiness + "%)";
        }
        if (beds <= villagers) {
            return "§7Рост: §eнужно >" + villagers + " кроватей";
        }
        if (cooldownMinutesRemaining > 0) {
            return "§7Рост: §eпауза ~" + formatCooldownDurationRu(cooldownMinutesRemaining) + " §7(до " + growthLimit + ")";
        }
        if (happiness >= 85) {
            return "§7Рост: §aидёт §6(×2, до " + growthLimit + ")";
        }
        if (happiness >= 70) {
            return "§7Рост: §aидёт §a(×1.5, до " + growthLimit + ")";
        }
        return "§7Рост: §aидёт §7(до " + growthLimit + ")";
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

    private int maxVassals(String cityId) {
        return maxVassals() + CityGovernance.getBonusMaxVassals(getCityType(cityId));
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

    private static final int STARTER_CHUNK_RADIUS = 1; // 3x3 = 9 starter chunks
    private static final int STARTER_CHUNK_COUNT = 9;

    public String getChunkKey(String world, int cx, int cz) {
        return world + ":" + cx + ":" + cz;
    }

    public String getChunkKey(Chunk chunk) {
        if (chunk == null || chunk.getWorld() == null) return null;
        return getChunkKey(chunk.getWorld().getName(), chunk.getX(), chunk.getZ());
    }

    private String chunkKey(World world, int chunkX, int chunkZ) {
        return getChunkKey(world.getName(), chunkX, chunkZ);
    }

    private String chunkKey(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        return chunkKey(loc.getWorld(), loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
    }

    public Set<String> getCityChunks(String cityId) {
        if (cityId == null) return Collections.emptySet();
        return new LinkedHashSet<>(plugin.getConfig().getStringList("cities." + cityId + ".chunks"));
    }

    public int getCityChunkCount(String cityId) {
        return getCityChunks(cityId).size();
    }

    private List<String> buildStarterChunks(Location center) {
        List<String> list = new ArrayList<>(STARTER_CHUNK_COUNT);
        if (center == null || center.getWorld() == null) return list;
        int cx = center.getBlockX() >> 4;
        int cz = center.getBlockZ() >> 4;
        for (int dx = -STARTER_CHUNK_RADIUS; dx <= STARTER_CHUNK_RADIUS; dx++) {
            for (int dz = -STARTER_CHUNK_RADIUS; dz <= STARTER_CHUNK_RADIUS; dz++) {
                list.add(chunkKey(center.getWorld(), cx + dx, cz + dz));
            }
        }
        return list;
    }

    private void backfillStarterChunks() {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cities");
        if (sec == null) return;
        boolean dirty = false;
        // Clean up any stray non-city flag accidentally placed under cities.*
        if (plugin.getConfig().contains("cities.territory-protection")
                && !plugin.getConfig().contains("cities.territory-protection.center")) {
            plugin.getConfig().set("cities.territory-protection", null);
            dirty = true;
        }
        sec = plugin.getConfig().getConfigurationSection("cities");
        if (sec == null) {
            if (dirty) plugin.saveConfig();
            return;
        }
        for (String cityId : sec.getKeys(false)) {
            if (!plugin.getConfig().contains("cities." + cityId + ".center")
                    && !plugin.getConfig().contains("cities." + cityId + ".owner")) {
                continue;
            }
            Object rawTreasury = plugin.getConfig().get("cities." + cityId + ".treasury");
            if (rawTreasury instanceof String s && s.contains(",")) {
                migrateLegacyTreasuryChest(cityId);
                dirty = true;
            }
            List<String> existing = plugin.getConfig().getStringList("cities." + cityId + ".chunks");
            if (existing.isEmpty()) {
                Location center = getCityLocation(cityId, "center");
                if (center != null && center.getWorld() != null) {
                    plugin.getConfig().set("cities." + cityId + ".chunks", buildStarterChunks(center));
                    dirty = true;
                }
            }
            if (!plugin.getConfig().contains("cities." + cityId + ".type")) {
                plugin.getConfig().set("cities." + cityId + ".type", CityGovernance.CityType.SULTANATE.name());
                plugin.getConfig().set("cities." + cityId + ".free_type_change", true);
                dirty = true;
            }
        }
        if (dirty) {
            plugin.saveConfig();
        }
    }

    public String findCityAtChunk(Chunk chunk) {
        if (chunk == null || chunk.getWorld() == null) return null;
        return findCityAtChunk(chunk.getWorld(), chunk.getX(), chunk.getZ());
    }

    public String findCityAtChunk(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        return findCityAtChunk(loc.getWorld(), loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
    }

    public String findCityAtChunk(World world, int chunkX, int chunkZ) {
        if (world == null) return null;
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cities");
        if (sec == null) return null;
        String key = chunkKey(world, chunkX, chunkZ);
        for (String cityId : sec.getKeys(false)) {
            if (plugin.getConfig().getStringList("cities." + cityId + ".chunks").contains(key)) {
                return cityId;
            }
        }
        return null;
    }

    public String findCityAtLocation(Location loc) {
        return findCityNear(loc);
    }

    public boolean isInCityTerritory(String cityId, Location loc) {
        if (cityId == null || loc == null || loc.getWorld() == null) return false;
        List<String> chunks = plugin.getConfig().getStringList("cities." + cityId + ".chunks");
        if (!chunks.isEmpty()) {
            String key = chunkKey(loc);
            return key != null && chunks.contains(key);
        }
        Location center = getCityLocation(cityId, "center");
        return isWithin(center, loc, getCityRadius(), getCityHeight());
    }

    public boolean isChunkAdjacentToCity(String cityId, World world, int chunkX, int chunkZ) {
        if (world == null) return false;
        List<String> owned = plugin.getConfig().getStringList("cities." + cityId + ".chunks");
        return owned.contains(chunkKey(world, chunkX + 1, chunkZ))
                || owned.contains(chunkKey(world, chunkX - 1, chunkZ))
                || owned.contains(chunkKey(world, chunkX, chunkZ + 1))
                || owned.contains(chunkKey(world, chunkX, chunkZ - 1));
    }

    public int getNextChunkPrice(String cityId) {
        return getChunkPrice(cityId);
    }

    private int getChunkPrice(String cityId) {
        int base = Math.max(1, plugin.getConfig().getInt("sultanate.chunk-base-price", 24));
        int step = Math.max(0, plugin.getConfig().getInt("sultanate.chunk-price-step", 8));
        int owned = getCityChunks(cityId).size();
        int extra = Math.max(0, owned - STARTER_CHUNK_COUNT);
        int rawPrice = base + step * extra;
        return CityGovernance.applyChunkDiscount(getCityType(cityId), rawPrice);
    }

    private int getVillagerRecruitCost() {
        return Math.max(1, plugin.getConfig().getInt("sultanate.villager-recruit-cost", 12));
    }

    public int getVillagerRecruitCost(String cityId) {
        return CityGovernance.applyRecruitDiscount(getCityType(cityId), getVillagerRecruitCost());
    }

    public int getCityVillagerCount(String cityId) {
        return countCityVillagers(cityId);
    }

    public int getCityVillagerCap(String cityId) {
        return getVillagerCap(cityId);
    }

    private int getVillagerCap(String cityId) {
        int baseCap = Math.max(1, plugin.getConfig().getInt("sultanate.villager-base-cap", 4));
        int perChunk = Math.max(0, plugin.getConfig().getInt("sultanate.villager-per-chunk-cap", 2));
        int maxCap = Math.max(baseCap, plugin.getConfig().getInt("sultanate.villager-max-cap", 24));
        int chunks = Math.max(1, getCityChunks(cityId).size());
        int bonus = (districtModule != null ? districtModule.getBonusVillagerCap(cityId) : 0)
                + CityGovernance.getBonusVillagerCap(getCityType(cityId));
        return Math.min(maxCap + 18, Math.min(maxCap, baseCap + perChunk * chunks) + bonus);
    }

    private int countCityVillagers(String cityId) {
        if (cityId == null || !hasCity(cityId)) return 0;
        Set<String> ownedChunks = getCityChunks(cityId);
        if (!ownedChunks.isEmpty()) {
            Map<String, Integer> liveCounts = new HashMap<>();
            Map<String, Integer> cache = cachedChunkVillagers.computeIfAbsent(cityId, k -> new HashMap<>());
            Set<UUID> seen = new java.util.HashSet<>();
            for (String raw : ownedChunks) {
                String[] parts = raw.split(":");
                if (parts.length != 3) continue;
                World w = Bukkit.getWorld(parts[0]);
                if (w == null) continue;
                try {
                    int cx = Integer.parseInt(parts[1]);
                    int cz = Integer.parseInt(parts[2]);
                    if (!w.isChunkLoaded(cx, cz)) continue;
                    Chunk chunk = w.getChunkAt(cx, cz);
                    if (!chunk.isEntitiesLoaded()) continue;
                    int inChunk = 0;
                    for (Entity e : chunk.getEntities()) {
                        if (e instanceof Villager v && isEligibleCityVillager(v, cityId) && seen.add(v.getUniqueId())) {
                            inChunk++;
                        }
                    }
                    liveCounts.put(raw, inChunk);
                    cache.put(raw, inChunk);
                } catch (NumberFormatException ignored) {
                }
            }
            return mergeChunkCounts(ownedChunks, liveCounts, cache);
        }
        Location center = getCityLocation(cityId, "center");
        if (center == null || center.getWorld() == null) return 0;
        Set<UUID> seen = new java.util.HashSet<>();
        for (Entity e : center.getWorld().getNearbyEntities(center, getCityRadius(), getCityHeight(), getCityRadius(),
                entity -> entity instanceof Villager)) {
            if (e instanceof Villager v && isEligibleCityVillager(v, cityId)) {
                seen.add(v.getUniqueId());
            }
        }
        return seen.size();
    }

    public static final String TERRITORY_PROTECTION_CONFIG_KEY = "sultanate.territory-protection";
    public static final boolean DEFAULT_TERRITORY_PROTECTION = false;

    public static boolean shouldEnforceTerritoryProtection(boolean protectionEnabled, boolean isOutsider) {
        return protectionEnabled && isOutsider;
    }

    public boolean isTerritoryProtectionEnabled() {
        return plugin.getConfig().getBoolean(TERRITORY_PROTECTION_CONFIG_KEY, DEFAULT_TERRITORY_PROTECTION);
    }

    private boolean isOutsider(Player p, String cityId) {
        if (p.hasPermission("kolbidjon.city.admin") || p.hasPermission("kolbidjon.admin")) return false;
        return !cityId.equals(getPlayerCity(p));
    }

    private int countItem(Inventory inv, Material mat) {
        int total = 0;
        for (ItemStack it : inv.getContents()) {
            if (it != null && it.getType() == mat) {
                total += it.getAmount();
            }
        }
        return total;
    }

    public boolean buyChunkAt(Player player, World world, int cx, int cz) {
        if (player == null || world == null) return false;
        String cityId = getPlayerCity(player);
        if (cityId == null || !canCommandCity(player, cityId)) {
            player.sendMessage("§cПокупать чанки для города может только руководство города (владелец/зам).");
            return false;
        }
        String owner = findCityAtChunk(world, cx, cz);
        if (cityId.equals(owner)) {
            player.sendMessage("§eЭтот чанк уже принадлежит вашему городу!");
            return false;
        }
        if (owner != null) {
            String ownerName = getCityDisplayName(owner);
            player.sendMessage("§cЭтот чанк уже принадлежит городу «§e" + ownerName + "§c»!");
            return false;
        }
        if (!isChunkAdjacentToCity(cityId, world, cx, cz)) {
            player.sendMessage("§cМожно покупать только чанк, примыкающий (по стороне) к территории вашего города!");
            return false;
        }
        int cost = getNextChunkPrice(cityId);
        if (!spendFromTreasuryOrInventory(player, cityId, cost)) {
            int invHave = countItem(player.getInventory(), Material.EMERALD);
            int treasHave = getCityTreasury(cityId);
            int totalHave = invHave + treasHave;
            player.sendMessage("§cНедостаточно изумрудов для покупки чанка! Нужно §e" + cost + "§c, доступно (казна + инвентарь): §e" + totalHave + "§c (не хватает §e" + Math.max(0, cost - totalHave) + "§c).");
            return false;
        }
        List<String> chunks = new ArrayList<>(getCityChunks(cityId));
        chunks.add(chunkKey(world, cx, cz));
        plugin.getConfig().set("cities." + cityId + ".chunks", chunks);
        plugin.saveConfig();
        if (world.isChunkLoaded(cx, cz)) {
            refreshOwnedChunkCache(cityId, world.getChunkAt(cx, cz), null, true);
        }
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.1f);
        spawnChunkBorderParticles(player, world, cx, cz);
        player.sendMessage("§a[Город] §fЧанк (§e" + cx + ", " + cz + "§f) куплен за §e" + cost + " изумрудов§f! Всего чанков: §e" + chunks.size() + "§f. Следующий чанк: §e" + getNextChunkPrice(cityId) + " изумр.");
        return true;
    }

    public void spawnChunkBorderParticles(Player player, World world, int chunkX, int chunkZ) {
        int minX = chunkX << 4;
        int minZ = chunkZ << 4;
        double y = player.getLocation().getY() + 0.6;
        for (int step = 0; step < 10; step++) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline() || !player.getWorld().equals(world)) return;
                for (int i = 0; i <= 16; i += 2) {
                    player.spawnParticle(Particle.HAPPY_VILLAGER, minX + i, y, minZ, 1, 0, 0, 0, 0);
                    player.spawnParticle(Particle.HAPPY_VILLAGER, minX + i, y, minZ + 16, 1, 0, 0, 0, 0);
                    player.spawnParticle(Particle.HAPPY_VILLAGER, minX, y, minZ + i, 1, 0, 0, 0, 0);
                    player.spawnParticle(Particle.HAPPY_VILLAGER, minX + 16, y, minZ + i, 1, 0, 0, 0, 0);
                }
            }, step * 10L);
        }
    }

    public String findCityNear(Location loc) {
        String byChunk = findCityAtChunk(loc);
        if (byChunk != null) return byChunk;
        // Fallback only for legacy cities that somehow have no chunk list.
        if (loc == null || loc.getWorld() == null) return null;
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cities");
        if (sec == null) return null;
        for (String cityId : sec.getKeys(false)) {
            if (!plugin.getConfig().getStringList("cities." + cityId + ".chunks").isEmpty()) continue;
            Location center = getCityLocation(cityId, "center");
            if (isWithin(center, loc, getCityRadius(), getCityHeight())) return cityId;
        }
        return null;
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
            CityGovernance.CityType type = getCityType(cityId);
            String name = type.pickRandomCitizenName(random);
            pdc.set(npcNameKey, PersistentDataType.STRING, name);
            if (!pdc.has(npcJobKey, PersistentDataType.STRING)) {
                pdc.set(npcJobKey, PersistentDataType.STRING, CitizenJob.CITIZEN.name());
            }
        }
        pdc.set(npcCityKey, PersistentDataType.STRING, cityId);
        updateVillagerLabel(v);
    }

    public static String russianProfessionName(String profKey) {
        if (profKey == null) return "Житель";
        return switch (profKey.trim().toUpperCase(Locale.ROOT)) {
            case "FARMER" -> "Фермер";
            case "LIBRARIAN" -> "Библиотекарь";
            case "ARMORER" -> "Бронник";
            case "TOOLSMITH" -> "Инструментальщик";
            case "WEAPONSMITH" -> "Оружейник";
            case "CLERIC" -> "Священник";
            case "MASON" -> "Каменщик";
            case "SHEPHERD" -> "Пастух";
            case "BUTCHER" -> "Мясник";
            case "CARTOGRAPHER" -> "Картограф";
            case "FLETCHER" -> "Лучник";
            case "FISHERMAN" -> "Рыбак";
            case "LEATHERWORKER" -> "Кожевник";
            default -> "Житель";
        };
    }

    public static boolean hasExplicitGroupAddress(String lower) {
        if (lower == null) return false;
        return lower.contains("стража") || lower.contains("янычар")
                || lower.contains("рабочи") || lower.contains("жители");
    }

    public static boolean shouldApplyStarvationPenalty(boolean hasBarn, boolean fed) {
        return hasBarn && !fed;
    }

    public void syncCitizenProfessionLabel(Villager v) {
        if (v == null || isSpecialNpc(v)) return;
        PersistentDataContainer pdc = v.getPersistentDataContainer();
        CitizenJob job = CitizenJob.fromString(pdc.get(npcJobKey, PersistentDataType.STRING));
        if (job != CitizenJob.JANISSARY && job != CitizenJob.CITIZEN) {
            pdc.set(npcJobKey, PersistentDataType.STRING, CitizenJob.CITIZEN.name());
        }
        updateVillagerLabel(v);
    }

    private void updateVillagerLabel(Villager v) {
        String name = v.getPersistentDataContainer().get(npcNameKey, PersistentDataType.STRING);
        CitizenJob job = CitizenJob.fromString(v.getPersistentDataContainer().get(npcJobKey, PersistentDataType.STRING));
        String cityId = v.getPersistentDataContainer().get(npcCityKey, PersistentDataType.STRING);
        if (name != null) {
            String jobLabel;
            if (job == CitizenJob.JANISSARY && cityId != null) {
                jobLabel = getCityType(cityId).getGuardLabel();
            } else if (job == CitizenJob.CITIZEN && v.getProfession() != Villager.Profession.NONE) {
                jobLabel = russianProfessionName(v.getProfession().getKey().getKey());
            } else {
                jobLabel = job.getLabel();
            }
            String color = cityId != null ? getCityColor(cityId) : "§6";
            v.setCustomName(color + name + " §7[" + jobLabel + "]");
            v.setCustomNameVisible(true);
        }
    }

    public CitizenJob getJob(Villager v) {
        return CitizenJob.fromString(v.getPersistentDataContainer().get(npcJobKey, PersistentDataType.STRING));
    }

    public static boolean isVillagerNightCurfew(long worldTime, boolean thundering) {
        if (thundering) return true;
        long t = Math.floorMod(worldTime, 24000L);
        return t >= 12500L && t < 23500L;
    }

    public static boolean canLeadOrBindVillager(boolean isSpecialNpc, boolean isAdvisor) {
        return !isSpecialNpc || isAdvisor;
    }

    public static boolean shouldParticipateInNightCurfew(boolean isCitizen, boolean isJanissary, boolean isSpecialNpc, boolean isAdvisor) {
        return isAdvisor || (!isSpecialNpc && isCitizen && !isJanissary);
    }

    public static boolean isBedMaterial(Material mat) {
        return mat != null && mat.name().endsWith("_BED");
    }

    public static String serializeBedLocation(String worldName, int x, int y, int z) {
        return worldName + ":" + x + ":" + y + ":" + z;
    }

    public static String[] parseBedLocation(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String[] parts = raw.split(":");
        if (parts.length != 4) return null;
        try {
            Integer.parseInt(parts[1]);
            Integer.parseInt(parts[2]);
            Integer.parseInt(parts[3]);
            return parts;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static boolean shouldReturnVillagerHome(boolean curfew, boolean outsideCity, int skyLight, double distToHome) {
        return shouldReturnVillagerHome(curfew, outsideCity, skyLight, distToHome, false);
    }

    public static boolean shouldReturnVillagerHome(boolean curfew, boolean outsideCity, int skyLight, double distToHome, boolean leashed) {
        if (leashed) return false;
        if (outsideCity) return true;
        return curfew && skyLight >= 12;
    }

    private Location resolveVillagerHomeBed(Villager v, String cityId) {
        String raw = v.getPersistentDataContainer().get(homeBedKey, PersistentDataType.STRING);
        String[] parts = parseBedLocation(raw);
        if (parts != null) {
            World w = Bukkit.getWorld(parts[0]);
            if (w != null) {
                int bx = Integer.parseInt(parts[1]);
                int by = Integer.parseInt(parts[2]);
                int bz = Integer.parseInt(parts[3]);
                if (w.isChunkLoaded(bx >> 4, bz >> 4)) {
                    Block b = w.getBlockAt(bx, by, bz);
                    if (isBedMaterial(b.getType())) {
                        return b.getLocation().add(0.5, 0.2, 0.5);
                    }
                    // Привязанную кровать сломали — сбрасываем привязку
                    v.getPersistentDataContainer().remove(homeBedKey);
                } else {
                    return new Location(w, bx + 0.5, by + 0.2, bz + 0.5);
                }
            }
        }
        return findNearestBedInCity(cityId, v.getLocation());
    }

    private Location findNearestBedInCity(String cityId, Location near) {
        Location center = getCityLocation(cityId, "center");
        if (center == null || center.getWorld() == null) return null;
        World w = center.getWorld();
        int minWorldY = w.getMinHeight();
        int maxWorldY = w.getMaxHeight() - 1;
        int maxDy = (int) Math.ceil(getCityHeight());
        int minY = Math.max(minWorldY, center.getBlockY() - maxDy);
        int maxY = Math.min(maxWorldY, center.getBlockY() + maxDy);
        int totalSections = (w.getMaxHeight() - minWorldY) >> 4;
        int startSec = computeChunkSectionIndex(minY, minWorldY);
        int endSec = computeChunkSectionIndex(maxY, minWorldY);
        Map<String, Integer> bedCache = cachedChunkBeds.get(cityId);

        Location best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (String raw : getCityChunks(cityId)) {
            if (bedCache != null && bedCache.containsKey(raw) && bedCache.getOrDefault(raw, 0) <= 0
                    && bedChunkRescanAt.containsKey(cityId + "|" + raw)) {
                continue;
            }
            String[] parts = raw.split(":");
            if (parts.length != 3 || !w.getName().equals(parts[0])) continue;
            try {
                int cx = Integer.parseInt(parts[1]);
                int cz = Integer.parseInt(parts[2]);
                if (!w.isChunkLoaded(cx, cz)) continue;
                ChunkSnapshot snap = w.getChunkAt(cx, cz).getChunkSnapshot(false, false, false);
                int baseX = cx << 4;
                int baseZ = cz << 4;
                for (int secIdx = startSec; secIdx <= endSec; secIdx++) {
                    if (secIdx >= 0 && secIdx < totalSections && snap.isSectionEmpty(secIdx)) continue;
                    int secBottomY = Math.max(minY, minWorldY + (secIdx << 4));
                    int secTopY = Math.min(maxY, minWorldY + (secIdx << 4) + 15);
                    for (int y = secBottomY; y <= secTopY; y++) {
                        for (int x = 0; x < 16; x++) {
                            for (int z = 0; z < 16; z++) {
                                Material mat = snap.getBlockType(x, y, z);
                                if (!isBedMaterial(mat)) continue;
                                if (!(snap.getBlockData(x, y, z) instanceof Bed bedData) || bedData.getPart() != Bed.Part.HEAD) continue;
                                Location bedLoc = new Location(w, baseX + x + 0.5, y + 0.2, baseZ + z + 0.5);
                                double dSq = near != null && w.equals(near.getWorld())
                                        ? bedLoc.distanceSquared(near)
                                        : bedLoc.distanceSquared(center);
                                if (dSq < bestDistSq) {
                                    bestDistSq = dSq;
                                    best = bedLoc;
                                }
                            }
                        }
                    }
                }
            } catch (NumberFormatException ignored) {}
        }
        return best != null ? best : findSafeSpawnNear(center);
    }

    private Location resolveVillagerRaidShelter(Villager v, String cityId) {
        Location cityShelter = getCityLocation(cityId, "shelter");
        if (cityShelter != null && cityShelter.getWorld() != null) {
            return cityShelter.clone().add(0.5, 0.2, 0.5);
        }
        return resolveVillagerHomeBed(v, cityId);
    }

    // --- Tasks: Economy, Follow, Guard Patrol, Night Curfew, Doors, Raids ---

    private void startTasks() {
        // Every 0.5s: villagers automatically close wooden doors behind themselves
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickVillagerDoors, 20L, 10L);

        // Every 1.5s: follow orders, guard patrol, night shelter curfew, raid evacuation, guard defense & raid AI
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            for (World w : Bukkit.getWorlds()) {
                boolean curfew = w.getEnvironment() == World.Environment.NORMAL
                        && isVillagerNightCurfew(w.getTime(), w.isThundering());
                for (Villager v : w.getEntitiesByClass(Villager.class)) {
                    UUID vid = v.getUniqueId();
                    boolean isGuard = getJob(v) == CitizenJob.JANISSARY;
                    String guardCity = isGuard ? v.getPersistentDataContainer().get(npcCityKey, PersistentDataType.STRING) : null;
                    boolean guardInRaid = isGuard && guardCity != null && isRaidActive(guardCity);

                    if (followingTarget.containsKey(vid)) {
                        Player p = Bukkit.getPlayer(followingTarget.get(vid));
                        if (p != null && p.isOnline() && p.getWorld().equals(v.getWorld())) {
                            if (p.getLocation().distanceSquared(v.getLocation()) > 6.0) {
                                v.getPathfinder().moveTo(p.getLocation(), 1.1);
                            }
                        } else {
                            followingTarget.remove(vid);
                        }
                    } else if (isGuard) {
                        // Guards prioritize hunting raiders/monsters across the whole city before returning to post!
                        boolean engaged = stepGuardDefense(v, guardCity, guardInRaid);
                        if (!engaged && !guardInRaid && guardPosts.containsKey(vid)) {
                            Location post = guardPosts.get(vid);
                            if (post.getWorld().equals(v.getWorld()) && v.getLocation().distanceSquared(post) > 36.0) {
                                v.getPathfinder().moveTo(post, 1.0);
                            }
                        }
                    } else if (guardPosts.containsKey(vid)) {
                        Location post = guardPosts.get(vid);
                        if (post.getWorld().equals(v.getWorld()) && v.getLocation().distanceSquared(post) > 36.0) {
                            v.getPathfinder().moveTo(post, 1.0);
                        }
                    } else {
                        boolean isAdvisor = plugin.getNpcAiModule() != null && plugin.getNpcAiModule().isAdvisor(v);
                        String cityId = v.getPersistentDataContainer().get(npcCityKey, PersistentDataType.STRING);
                        if (cityId == null && isAdvisor) {
                            cityId = findCityNear(v.getLocation());
                            if (cityId != null) {
                                v.getPersistentDataContainer().set(npcCityKey, PersistentDataType.STRING, cityId);
                            }
                        }
                        boolean raidActive = cityId != null && isRaidActive(cityId);
                        if (raidActive && cityId != null && hasCity(cityId)
                                && shouldEvacuateForRaid(isCitizen(v), false, isSpecialNpc(v), isAdvisor, v.isLeashed(), true)) {
                            Location shelter = resolveVillagerRaidShelter(v, cityId);
                            if (shelter != null && shelter.getWorld().equals(w)) {
                                if (!v.hasAI()) v.setAI(true);
                                int skyLight = v.getLocation().getBlock().getLightFromSky();
                                double distSq = v.getLocation().distanceSquared(shelter);
                                if (skyLight >= 12 || distSq > 25.0) {
                                    int stray = villagerStrayTicks.getOrDefault(vid, 0) + 1;
                                    villagerStrayTicks.put(vid, stray);
                                    if (stray >= 8) {
                                        v.teleport(shelter);
                                        v.getPathfinder().stopPathfinding();
                                        villagerStrayTicks.remove(vid);
                                    } else {
                                        v.getPathfinder().moveTo(shelter, 1.25);
                                    }
                                } else {
                                    villagerStrayTicks.remove(vid);
                                    v.getPathfinder().stopPathfinding();
                                }
                            }
                        } else if (shouldParticipateInNightCurfew(isCitizen(v), false, isSpecialNpc(v), isAdvisor)) {
                            if (cityId != null && hasCity(cityId)) {
                                boolean outsideCity = !isInCityTerritory(cityId, v.getLocation());
                                int skyLight = v.getLocation().getBlock().getLightFromSky();
                                if (shouldReturnVillagerHome(curfew, outsideCity, skyLight, 0.0, v.isLeashed())) {
                                    Location shelter = resolveVillagerHomeBed(v, cityId);
                                    if (shelter != null && shelter.getWorld().equals(w)) {
                                        if (!v.hasAI()) v.setAI(true);
                                        int stray = villagerStrayTicks.getOrDefault(vid, 0) + 1;
                                        villagerStrayTicks.put(vid, stray);
                                        if (stray >= 5 || (outsideCity && v.getLocation().distanceSquared(shelter) > 576.0)) {
                                            v.teleport(shelter);
                                            v.getPathfinder().stopPathfinding();
                                            villagerStrayTicks.remove(vid);
                                        } else {
                                            v.getPathfinder().moveTo(shelter, 1.15);
                                        }
                                    }
                                } else {
                                    villagerStrayTicks.remove(vid);
                                    if (curfew && skyLight < 12) {
                                        // Already safe indoors at night: stop wandering out the door!
                                        v.getPathfinder().stopPathfinding();
                                    } else if (isHungerEnabled() && !v.isLeashed() && villagerSeekingFood.containsKey(vid)) {
                                        Location foodLoc = villagerSeekingFood.get(vid);
                                        long since = villagerSeekingFoodSince.getOrDefault(vid, 0L);
                                        if (foodLoc == null || foodLoc.getWorld() == null
                                                || !foodLoc.getWorld().equals(w)
                                                || now - since > 60_000L
                                                || getVillagerSatiety(v) > 75) {
                                            villagerSeekingFood.remove(vid);
                                            villagerSeekingFoodSince.remove(vid);
                                        } else {
                                            Location targetCenter = foodLoc.clone().add(0.5, 0.5, 0.5);
                                            if (v.getLocation().distanceSquared(targetCenter) <= 12.25) { // 3.5 blocks
                                                Material eaten = takeOneEdibleFromContainer(foodLoc);
                                                if (eaten != null) {
                                                    feedVillager(v, eaten);
                                                }
                                                villagerSeekingFood.remove(vid);
                                                villagerSeekingFoodSince.remove(vid);
                                            } else {
                                                v.getPathfinder().moveTo(foodLoc.clone().add(0.5, 0.0, 0.5), 0.72);
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            tickActiveRaids(now);
        }, 30L, 30L);

        // Every 90s: Sultanate economy cycle (food, taxes, growth, raid check)
        Bukkit.getScheduler().runTaskTimer(plugin, this::runEconomyTick, 20L * 90, 20L * 90);
    }

    private boolean stepGuardDefense(Villager guard, String guardCity, boolean raidActive) {
        double guardDmg = CityGovernance.getGuardDamage(getCityType(guardCity));
        double radius = guardAggroRadius(raidActive);
        Monster target = null;
        double bestDistSq = radius * radius;

        // During a raid, hunt the city's active raiders across the entire city!
        if (raidActive && guardCity != null) {
            ActiveRaidState state = activeRaids.get(guardCity);
            if (state != null) {
                for (UUID rid : state.raiderIds) {
                    Entity ent = Bukkit.getEntity(rid);
                    if (ent instanceof Monster m && m.isValid() && !m.isDead() && m.getWorld().equals(guard.getWorld())) {
                        double dSq = guard.getLocation().distanceSquared(m.getLocation());
                        if (dSq < bestDistSq) {
                            bestDistSq = dSq;
                            target = m;
                        }
                    }
                }
            }
        }

        // Fallback / peacetime: engage any hostile monster within generous radius
        if (target == null) {
            double search = Math.min(radius, 36.0);
            for (Entity e : guard.getNearbyEntities(search, 12, search)) {
                if (e instanceof Monster m && m.isValid() && !m.isDead()) {
                    double dSq = guard.getLocation().distanceSquared(m.getLocation());
                    if (dSq < bestDistSq) {
                        bestDistSq = dSq;
                        target = m;
                    }
                }
            }
        }

        if (target == null) return false;

        // Rally & fight!
        if (raidActive && !guard.hasPotionEffect(PotionEffectType.REGENERATION)) {
            guard.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 60, 0, false, false));
        }
        guard.getPathfinder().moveTo(target.getLocation(), raidActive ? 1.28 : 1.18);
        if (guard.getLocation().distanceSquared(target.getLocation()) <= 7.84) { // 2.8 blocks
            guard.swingMainHand();
            target.damage(guardDmg, guard);
            guard.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0, 1.0, 0), 8, 0.25, 0.25, 0.25, 0.05);
            guard.getWorld().playSound(guard.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.7f, 1.05f);
        }
        return true;
    }

    private void tickVillagerDoors() {
        long now = System.currentTimeMillis();
        // 1. Register wooden doors that city villagers walk through (and help open closed doors on their path)
        for (World w : Bukkit.getWorlds()) {
            if (w.getPlayers().isEmpty()) continue;
            for (Villager v : w.getEntitiesByClass(Villager.class)) {
                if (!v.isValid() || v.isDead()) continue;
                if (!isCitizen(v) && !(plugin.getNpcAiModule() != null && plugin.getNpcAiModule().isAdvisor(v))) continue;
                Location vLoc = v.getLocation();
                int vx = vLoc.getBlockX();
                int vy = vLoc.getBlockY();
                int vz = vLoc.getBlockZ();
                boolean moving = v.getPathfinder().hasPath();
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        Block b = w.getBlockAt(vx + dx, vy, vz + dz);
                        if (!isVillagerOperableDoor(b.getType())) continue;
                        Block bottom = resolveDoorBottom(b);
                        if (!(bottom.getBlockData() instanceof Door door)) continue;
                        String key = w.getName() + ":" + bottom.getX() + ":" + bottom.getY() + ":" + bottom.getZ();
                        if (door.isOpen()) {
                            TrackedDoor existing = villagerTrackedDoors.get(key);
                            if (existing != null) {
                                existing.lastTouchedAt = now;
                            } else {
                                villagerTrackedDoors.put(key, new TrackedDoor(bottom.getLocation(), now));
                            }
                        } else if (moving && (Math.abs(dx) + Math.abs(dz) == 1)) {
                            // Help villager open wooden door along their active path and remember to close it behind them
                            door.setOpen(true);
                            bottom.setBlockData(door, true);
                            w.playSound(bottom.getLocation(), Sound.BLOCK_WOODEN_DOOR_OPEN, 0.45f, 1.0f);
                            villagerTrackedDoors.put(key, new TrackedDoor(bottom.getLocation(), now));
                        }
                    }
                }
            }
        }

        // 2. Close tracked doors once villagers and players have stepped away
        if (villagerTrackedDoors.isEmpty()) return;
        java.util.Iterator<Map.Entry<String, TrackedDoor>> it = villagerTrackedDoors.entrySet().iterator();
        while (it.hasNext()) {
            TrackedDoor td = it.next().getValue();
            Location loc = td.bottomLoc;
            World w = loc.getWorld();
            if (w == null || !w.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                it.remove();
                continue;
            }
            Block bottom = loc.getBlock();
            if (!isVillagerOperableDoor(bottom.getType()) || !(bottom.getBlockData() instanceof Door door)) {
                it.remove();
                continue;
            }
            if (!door.isOpen()) {
                it.remove();
                continue;
            }
            long elapsed = now - td.lastTouchedAt;
            Location center = loc.clone().add(0.5, 0.5, 0.5);
            boolean villagerNear = false;
            boolean playerNear = false;
            for (Entity near : w.getNearbyEntities(center, 2.2, 2.0, 2.2)) {
                if (near instanceof Villager) villagerNear = true;
                else if (near instanceof Player) playerNear = true;
            }
            if (shouldCloseVillagerDoor(door.isOpen(), elapsed, villagerNear, playerNear)) {
                door.setOpen(false);
                bottom.setBlockData(door, true);
                w.playSound(center, Sound.BLOCK_WOODEN_DOOR_CLOSE, 0.5f, 1.0f);
                it.remove();
            } else if (elapsed > 30_000L) {
                it.remove();
            }
        }
    }

    private Block resolveDoorBottom(Block b) {
        if (b != null && b.getBlockData() instanceof Bisected bis && bis.getHalf() == Bisected.Half.TOP) {
            return b.getRelative(BlockFace.DOWN);
        }
        return b;
    }

    private void runEconomyTick() {
        Set<String> cityIds = getAllCityIds();
        if (cityIds.isEmpty()) return;

        boolean dirty = false;
        for (String cityId : cityIds) {
            Location center = getCityLocation(cityId, "center");
            if (center == null || center.getWorld() == null) continue;
            // Only simulate cities with an online player nearby to protect 2GB RAM
            boolean anyNear = false;
            for (Player p : center.getWorld().getPlayers()) {
                if (isWithin(center, p.getLocation(), getEconomyRadius(), getCityHeight() * 2.0)
                        || isInCityTerritory(cityId, p.getLocation())) {
                    anyNear = true;
                    break;
                }
            }
            if (!anyNear) continue;

            int farmers = 0, traders = 0, workers = 0, janissaries = 0, total = 0;
            int beds = 0;
            java.util.Set<UUID> counted = new java.util.HashSet<>();
            List<Villager> loadedCitizens = new ArrayList<>();
            Set<String> ownedChunks = getCityChunks(cityId);
            if (!ownedChunks.isEmpty()) {
                Map<String, Integer> loadedLiveVillagers = new HashMap<>();
                Map<String, Integer> loadedLiveBeds = new HashMap<>();
                int centerY = center.getBlockY();
                int cityHeight = (int) Math.ceil(getCityHeight());
                for (String raw : ownedChunks) {
                    String[] parts = raw.split(":");
                    if (parts.length != 3) continue;
                    World cw = Bukkit.getWorld(parts[0]);
                    if (cw == null) continue;
                    try {
                        int cx = Integer.parseInt(parts[1]);
                        int cz = Integer.parseInt(parts[2]);
                        if (!cw.isChunkLoaded(cx, cz)) continue;
                        Chunk chunk = cw.getChunkAt(cx, cz);
                        Integer inChunk = null;
                        if (chunk.isEntitiesLoaded()) {
                            int countHere = 0;
                            for (Entity e : chunk.getEntities()) {
                                if (e instanceof Villager v && isEligibleCityVillager(v, cityId) && counted.add(v.getUniqueId())) {
                                    ensureCitizenIdentity(v, cityId);
                                    loadedCitizens.add(v);
                                    countHere++;
                                    switch (getJob(v)) {
                                        case FARMER -> farmers++;
                                        case TRADER -> traders++;
                                        case WORKER -> workers++;
                                        case JANISSARY -> janissaries++;
                                        default -> {}
                                    }
                                }
                            }
                            inChunk = countHere;
                            loadedLiveVillagers.put(raw, countHere);
                        }
                        Integer bedsInChunk = null;
                        if (cw.equals(center.getWorld())) {
                            bedsInChunk = countLiveBedsInChunk(chunk, centerY, cityHeight);
                            bedChunkRescanAt.put(cityId + "|" + raw, System.currentTimeMillis());
                            loadedLiveBeds.put(raw, bedsInChunk);
                        }
                        if (updateChunkCacheInConfig(cityId, raw, inChunk, bedsInChunk)) {
                            dirty = true;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
                total = mergeChunkCounts(ownedChunks, loadedLiveVillagers, cachedChunkVillagers.get(cityId));
                beds = mergeChunkCounts(ownedChunks, loadedLiveBeds, cachedChunkBeds.get(cityId));
            } else {
                for (Entity e : center.getWorld().getNearbyEntities(center, getCityRadius(), getCityHeight(), getCityRadius(),
                        entity -> entity instanceof Villager)) {
                    if (e instanceof Villager v && isEligibleCityVillager(v, cityId) && counted.add(v.getUniqueId())) {
                        ensureCitizenIdentity(v, cityId);
                        loadedCitizens.add(v);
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
                beds = scanBedsNear(cityId, center);
            }
            if (total == 0) continue;

            Location barnLoc = getCityLocation(cityId, "barn");
            Location treasLoc = getTreasuryChestLocation(cityId);
            Container barn = loadedContainer(barnLoc);
            Chest treasury = loadedChest(treasLoc);

            // Legacy hired FARMER role produces bread into Barn if present
            if (barn != null && farmers > 0) {
                barn.getInventory().addItem(new ItemStack(Material.BREAD, farmers * 2));
            }

            // Real City Food & Villager Satiety cycle (offline-safe: only runs when player is near!)
            long nowMs = System.currentTimeMillis();
            List<Location> foodContainers = collectCityFoodContainers(cityId, loadedCitizens);
            int avgSatiety = getCityAverageSatiety(cityId);
            boolean anyStarvingNoFood = false;
            if (isHungerEnabled() && !loadedCitizens.isEmpty()) {
                int decay = getHungerDecayPerCycle();
                int satietySum = 0;
                for (Villager v : loadedCitizens) {
                    UUID vid = v.getUniqueId();
                    int satiety = clampSatiety(getVillagerSatiety(v) - decay);
                    setVillagerSatiety(v, satiety);
                    if (satiety <= 65) {
                        Location foodLoc = findNearestFoodContainerWithFood(v.getLocation(), foodContainers);
                        if (foodLoc != null) {
                            boolean wasSeeking = villagerSeekingFood.containsKey(vid);
                            double distSq = v.getLocation().distanceSquared(foodLoc.clone().add(0.5, 0.5, 0.5));
                            if (!v.isLeashed()) {
                                v.getPathfinder().moveTo(foodLoc.clone().add(0.5, 0.0, 0.5), 0.72);
                            }
                            if (distSq <= 42.25 || (wasSeeking && distSq <= 256.0)) { // <=6.5 blocks, or retry <=16 blocks
                                Material eaten = takeOneEdibleFromContainer(foodLoc);
                                if (eaten != null) {
                                    satiety = feedVillager(v, eaten);
                                }
                                villagerSeekingFood.remove(vid);
                                villagerSeekingFoodSince.remove(vid);
                            } else {
                                villagerSeekingFood.put(vid, foodLoc);
                                villagerSeekingFoodSince.put(vid, nowMs);
                            }
                        } else {
                            villagerSeekingFood.remove(vid);
                            villagerSeekingFoodSince.remove(vid);
                            if (satiety < 35) {
                                anyStarvingNoFood = true;
                                v.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, v.getLocation().add(0, 1.8, 0), 4, 0.3, 0.2, 0.3, 0.02);
                            }
                        }
                    } else {
                        villagerSeekingFood.remove(vid);
                        villagerSeekingFoodSince.remove(vid);
                    }
                    satietySum += satiety;
                }
                avgSatiety = clampSatiety((int) Math.round((double) satietySum / loadedCitizens.size()));
            }
            int availableFood = countEdibleFoodInContainers(foodContainers);
            int prevCachedSatiety = plugin.getConfig().getInt("cities." + cityId + ".food_avg_satiety", -1);
            int prevCachedStock = plugin.getConfig().getInt("cities." + cityId + ".food_stock", -1);
            if (prevCachedSatiety != avgSatiety) {
                plugin.getConfig().set("cities." + cityId + ".food_avg_satiety", avgSatiety);
                dirty = true;
            }
            if (prevCachedStock != availableFood) {
                plugin.getConfig().set("cities." + cityId + ".food_stock", availableFood);
                dirty = true;
            }
            if (anyStarvingNoFood) {
                long lastWarn = lastHungerWarningAt.getOrDefault(cityId, 0L);
                if (nowMs - lastWarn >= 240_000L) {
                    lastHungerWarningAt.put(cityId, nowMs);
                    notifyCity(cityId, "§e[Питание] §fЖители города голодают! Положите еду в Амбар (§e/city setbarn§f) или в сундук Фермера/Мясника/Рыбака.");
                }
            }

            int prevTrust = plugin.getConfig().getInt("cities." + cityId + ".trust", 50);
            int trust = prevTrust;
            String cityTag = getCityColor(cityId) + "[" + getCityTypeLabel(cityId) + "]";

            if (!isHungerEnabled() || avgSatiety >= 40) {
                trust = Math.min(100, trust + 2);
                if (plugin.getConfig().getBoolean("cities.passive-income-enabled", false) && traders > 0 && trust >= 20) {
                    int traderIncome = Math.min(traders, maxTraderIncome());
                    if (treasury != null) {
                        treasury.getInventory().addItem(new ItemStack(Material.EMERALD, traderIncome));
                    } else {
                        addCityTreasury(cityId, traderIncome);
                    }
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
                            ActionBarManager.send(online, ActionBarManager.PRIORITY_EVENT, 3000L,
                                    "§b✦ Процветание города! +1 Доблесть (Всего: " + plugin.getReligionModule().getSecularMerit(online) + ")");
                        }
                    }
                }
                // Honest population growth linked to happiness, beds, cap, and cooldown (never force-loads center chunk)
                int growthLimit = getCityNaturalGrowthLimit(cityId);
                int happiness = districtModule != null ? districtModule.getCityHappiness(cityId) : 50;
                long lastBirthMs = plugin.getConfig().getLong("cities." + cityId + ".last_birth_at", 0L);
                if (center.getWorld().isChunkLoaded(center.getBlockX() >> 4, center.getBlockZ() >> 4)
                        && shouldSpawnNaturalVillager(isNaturalGrowthEnabled(), total, beds, growthLimit, trust,
                        happiness, getNaturalGrowthMinHappiness(), nowMs, lastBirthMs,
                        getNaturalGrowthCooldownMinutes(), random.nextDouble(), getNaturalGrowthChance())) {
                    Location spawn = findSafeSpawnNear(center);
                    Villager newborn = (Villager) center.getWorld().spawnEntity(spawn, EntityType.VILLAGER);
                    newborn.setRemoveWhenFarAway(false);
                    ensureCitizenIdentity(newborn, cityId);
                    plugin.getConfig().set("cities." + cityId + ".last_birth_at", nowMs);
                    dirty = true;
                    if (spawn.getWorld() != null && spawn.getWorld().isChunkLoaded(spawn.getBlockX() >> 4, spawn.getBlockZ() >> 4)) {
                        refreshOwnedChunkCache(cityId, spawn.getChunk(), null, false);
                    }
                    notifyCity(cityId, cityTag + " §fВ вашем городе родился новый житель!");
                }
            } else if (avgSatiety < 25) {
                trust = Math.max(-100, trust - 2);
            }
            if (trust != prevTrust) {
                plugin.getConfig().set("cities." + cityId + ".trust", trust);
                dirty = true;
            }

            // Periodic Raid threat check for wealthy/large cities
            int tributes = plugin.getConfig().getInt("cities." + cityId + ".vassals", 0);
            if (tributes > 0) {
                int tributeAmt = Math.min(tributes, maxVassals(cityId)) * 2;
                if (treasury != null) {
                    treasury.getInventory().addItem(new ItemStack(Material.EMERALD, tributeAmt));
                } else {
                    addCityTreasury(cityId, tributeAmt);
                }
            }
            int raidCooldownMin = Math.max(15, plugin.getConfig().getInt("sultanate.raid-cooldown-minutes", 90));
            long lastRaidAt = plugin.getConfig().getLong("cities." + cityId + ".last_raid_at", 0L);
            if (total >= 5 && !isRaidActive(cityId)
                    && isRaidCooldownReady(System.currentTimeMillis(), lastRaidAt, raidCooldownMin)
                    && random.nextInt(28) == 0) {
                triggerRaid(cityId, center);
            }
        }
        if (dirty) {
            plugin.saveConfig();
        }
    }

    private int scanBedsNear(String cityId, Location center) {
        World w = center.getWorld();
        if (w == null) return 0;
        int cityHeight = (int) Math.ceil(getCityHeight());
        long nowMs = System.currentTimeMillis();
        Set<String> ownedRaw = cityId != null ? getCityChunks(cityId) : Collections.emptySet();
        if (cityId != null && !ownedRaw.isEmpty()) {
            Map<String, Integer> liveCounts = new HashMap<>();
            Map<String, Integer> cache = cachedChunkBeds.computeIfAbsent(cityId, k -> new HashMap<>());
            int centerY = center.getBlockY();
            boolean anyUpdated = false;
            for (String raw : ownedRaw) {
                if (raw == null) continue;
                String[] parts = raw.split(":");
                if (parts.length != 3 || !w.getName().equals(parts[0])) continue;
                try {
                    int cx = Integer.parseInt(parts[1]);
                    int cz = Integer.parseInt(parts[2]);
                    if (!w.isChunkLoaded(cx, cz)) continue;
                    String rescanKey = cityId + "|" + raw;
                    boolean hasCached = cache.containsKey(raw);
                    long lastScan = bedChunkRescanAt.getOrDefault(rescanKey, 0L);
                    int inChunk;
                    if (shouldRescanBedChunk(hasCached, nowMs, lastScan, BED_CHUNK_RESCAN_TTL_MS)) {
                        inChunk = countLiveBedsInChunk(w.getChunkAt(cx, cz), centerY, cityHeight);
                        bedChunkRescanAt.put(rescanKey, nowMs);
                        if (updateChunkCacheInConfig(cityId, raw, null, inChunk)) {
                            anyUpdated = true;
                        }
                    } else {
                        inChunk = cache.getOrDefault(raw, 0);
                    }
                    liveCounts.put(raw, inChunk);
                } catch (NumberFormatException ignored) {
                }
            }
            if (anyUpdated) {
                scheduleChunkCacheSave();
            }
            return mergeChunkCounts(ownedRaw, liveCounts, cache);
        }
        int radius = (int) Math.ceil(getBedRadius());
        int bedHeight = (int) Math.ceil(getBedHeight());
        Set<Long> scanChunks = collectBedScanChunkKeys(
                center.getBlockX(), center.getBlockZ(), radius, Collections.emptyList(), w.getName());
        int beds = 0;
        for (long key : scanChunks) {
            int chunkX = unpackChunkX(key);
            int chunkZ = unpackChunkZ(key);
            if (!w.isChunkLoaded(chunkX, chunkZ)) continue;
            beds += countLiveBedsInChunk(w.getChunkAt(chunkX, chunkZ), center.getBlockY(), bedHeight);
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

    public void notifyCity(String cityId, String msg) {
        Location center = getCityLocation(cityId, "center");
        if (center == null || center.getWorld() == null) return;
        for (Player p : center.getWorld().getPlayers()) {
            if (isInCityTerritory(cityId, p.getLocation())) {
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
        if (center == null || center.getWorld() == null) return;
        clearRaidBar(cityId);

        int cityLevel = diplomacyModule != null ? diplomacyModule.getCityLevel(cityId) : 1;
        int villagers = getCityVillagerCount(cityId);
        RaidPlan plan = buildRaidPlan(cityLevel, villagers);
        double attackAngle = random.nextDouble() * Math.PI * 2.0;
        String dirRu = compassDirectionRu(Math.cos(attackAngle), Math.sin(attackAngle));
        int maxSabotage = Math.max(2, plugin.getConfig().getInt("sultanate.raid-max-sabotage-blocks", 8));

        plugin.getConfig().set("cities." + cityId + ".last_raid_at", System.currentTimeMillis());
        plugin.saveConfig();

        String cityName = getCityDisplayName(cityId);
        BossBar bar = Bukkit.createBossBar(
                "§4⚔ Штурм на «" + cityName + "» • Волна 1/" + plan.waves() + " • Врагов: " + plan.waveSize(1),
                BarColor.RED, BarStyle.SEGMENTED_10);
        bar.setProgress(1.0);

        ActiveRaidState state = new ActiveRaidState(
                cityId, center.clone(), plan, bar, System.currentTimeMillis(), attackAngle, dirRu, maxSabotage);
        activeRaids.put(cityId, state);
        activeRaidBars.put(cityId, bar);
        activeRaidTotal.put(cityId, plan.totalRaiders());

        notifyCity(cityId, "§8§m----------------------------------------");
        notifyCity(cityId, "§4§l[ШТУРМ!] §cОтряд врагов (§e" + plan.totalRaiders() + " бойцов, " + plan.waves()
                + " волн.§c) идёт на «" + getCityColor(cityId) + cityName + "§c» §e" + dirRu + "§c!");
        notifyCity(cityId, "§7Жители уходят в укрытия, " + getCityType(cityId).getGuardLabel()
                + " выходит на перехват! Не дайте им разбить окна и обчистить склады!");
        notifyCity(cityId, "§8§m----------------------------------------");

        for (Player p : center.getWorld().getPlayers()) {
            if (isWithin(center, p.getLocation(), getCityRadius(), getCityHeight())
                    || isInCityTerritory(cityId, p.getLocation())
                    || isCityMember(cityId, p.getUniqueId())) {
                p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 1.0f, 0.95f);
                p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 0.9f, 0.9f);
                bar.addPlayer(p);
            }
        }

        spawnRaidWave(state, 1);
    }

    private void spawnRaidWave(ActiveRaidState state, int wave) {
        World w = state.center.getWorld();
        if (w == null) return;
        int count = state.plan.waveSize(wave);
        if (count <= 0) return;

        state.currentWave = wave;
        state.waveStartedAt = System.currentTimeMillis();
        state.nextWaveScheduled = false;
        double baseDist = estimateRaidSpawnDistance(state.cityId, state.center);
        int spawned = 0;

        for (int i = 0; i < count; i++) {
            Location spawn = findValidRaidSpawnPoint(w, state.center, state.attackAngle, baseDist, i);
            if (spawn == null) continue;

            String role;
            EntityType type;
            String title;
            if (i == 0) {
                role = "CAPTAIN";
                type = EntityType.VINDICATOR;
                title = "§4★ Командир штурма";
            } else if (i == 1 || (count >= 6 && i == 2)) {
                role = "BREAKER";
                type = EntityType.VINDICATOR;
                title = "§cПогромщик";
            } else if (i == count - 1) {
                role = "LOOTER";
                type = EntityType.PILLAGER;
                title = "§eМародёр";
            } else if (wave >= 2 && i == count - 2) {
                role = "RAIDER";
                type = (state.plan.waves() >= 3 && wave == 3) ? EntityType.EVOKER : EntityType.WITCH;
                title = type == EntityType.EVOKER ? "§5Заклинатель штурма" : "§dВедьма штурма";
            } else {
                role = "RAIDER";
                type = EntityType.PILLAGER;
                title = "§cШтурмовик";
            }

            Entity raw = w.spawnEntity(spawn, type);
            if (!(raw instanceof Monster mob)) continue;
            mob.setCustomName(title);
            mob.setCustomNameVisible(true);
            mob.setRemoveWhenFarAway(false);
            mob.getPersistentDataContainer().set(raiderMobKey, PersistentDataType.BYTE, (byte) 1);
            mob.getPersistentDataContainer().set(raidCityKey, PersistentDataType.STRING, state.cityId);
            mob.getPersistentDataContainer().set(raidRoleKey, PersistentDataType.STRING, role);

            // Equip captain & breakers for stronger, more memorable raids
            EntityEquipment eq = mob.getEquipment();
            if ("CAPTAIN".equals(role)) {
                var maxHp = mob.getAttribute(Attribute.MAX_HEALTH);
                if (maxHp != null) {
                    maxHp.setBaseValue(Math.max(maxHp.getBaseValue(), 42.0));
                    mob.setHealth(maxHp.getBaseValue());
                }
                if (eq != null) {
                    eq.setHelmet(new ItemStack(Material.IRON_HELMET));
                    eq.setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
                    eq.setHelmetDropChance(0.05f);
                    eq.setChestplateDropChance(0.05f);
                }
            } else if ("BREAKER".equals(role) && eq != null) {
                eq.setHelmet(new ItemStack(Material.CHAINMAIL_HELMET));
                eq.setHelmetDropChance(0.05f);
            }

            state.raiderIds.add(mob.getUniqueId());
            spawned++;
        }

        state.waveRemaining = spawned;
        activeRaidRemaining.put(state.cityId, spawned);
        updateRaidBossBar(state);
    }

    private double estimateRaidSpawnDistance(String cityId, Location center) {
        int chunks = Math.max(1, getCityChunkCount(cityId));
        double approxRadius = Math.sqrt(chunks) * 8.0 + 18.0;
        return Math.max(26.0, Math.min(64.0, approxRadius));
    }

    private Location findValidRaidSpawnPoint(World w, Location center, double baseAngle, double baseDist, int index) {
        // Cluster squad tight around chosen compass direction, checking up to 24 safe ground spots
        for (int attempt = 0; attempt < 24; attempt++) {
            double angleOffset = (attempt == 0)
                    ? ((index - 2) * 0.08)
                    : ((attempt % 2 == 0 ? 1 : -1) * (attempt * 0.14));
            double dist = baseDist + (attempt / 4) * 3.0 + (index % 3) * 1.8;
            int bx = center.getBlockX() + (int) Math.round(Math.cos(baseAngle + angleOffset) * dist);
            int bz = center.getBlockZ() + (int) Math.round(Math.sin(baseAngle + angleOffset) * dist);
            if (!w.isChunkLoaded(bx >> 4, bz >> 4)) continue;

            int topY = w.getHighestBlockYAt(bx, bz);
            for (int y = Math.min(w.getMaxHeight() - 3, topY + 1); y >= Math.max(w.getMinHeight() + 1, topY - 8); y--) {
                Block floor = w.getBlockAt(bx, y - 1, bz);
                Block feet = w.getBlockAt(bx, y, bz);
                Block head = w.getBlockAt(bx, y + 1, bz);
                if (isValidRaidSpawnSpot(floor.getType(), floor.getType().isSolid(),
                        feet.isPassable() && !feet.isLiquid(), head.isPassable() && !head.isLiquid(), floor.isLiquid())) {
                    return new Location(w, bx + 0.5, y, bz + 0.5);
                }
            }
        }
        return findSafeSpawnNear(center.clone().add(Math.cos(baseAngle) * 24.0, 0, Math.sin(baseAngle) * 24.0));
    }

    private void tickActiveRaids(long now) {
        if (activeRaids.isEmpty()) return;
        List<String> cityIds = new ArrayList<>(activeRaids.keySet());
        for (String cityId : cityIds) {
            ActiveRaidState state = activeRaids.get(cityId);
            if (state == null) continue;
            World w = state.center.getWorld();
            if (w == null) {
                clearRaidBar(cityId);
                continue;
            }

            // Hard 6-minute timeout: surviving raiders retreat
            if (now - state.startedAt >= 360_000L) {
                endRaidTimeout(state);
                continue;
            }

            // Keep BossBar visible to all players entering the city
            for (Player p : w.getPlayers()) {
                if (isInCityTerritory(cityId, p.getLocation()) || isCityMember(cityId, p.getUniqueId())) {
                    if (!state.bossBar.getPlayers().contains(p)) {
                        state.bossBar.addPlayer(p);
                    }
                }
            }

            // Clean up invalid/dead raiders & drive active assault AI toward the city!
            int aliveCount = 0;
            java.util.Iterator<UUID> it = state.raiderIds.iterator();
            while (it.hasNext()) {
                UUID rid = it.next();
                Entity ent = Bukkit.getEntity(rid);
                if (!(ent instanceof Monster mob) || !mob.isValid() || mob.isDead()) {
                    it.remove();
                    continue;
                }
                aliveCount++;
                stepRaiderAssaultAi(state, mob, now);
            }

            state.waveRemaining = aliveCount;
            activeRaidRemaining.put(cityId, aliveCount);
            updateRaidBossBar(state);

            // Auto-highlight last 1-2 stragglers (or if wave drags past 90s) just like vanilla raids!
            if (shouldAutoGlowRaiders(aliveCount, now - state.waveStartedAt)) {
                for (UUID rid : state.raiderIds) {
                    Entity ent = Bukkit.getEntity(rid);
                    if (ent instanceof LivingEntity le && le.isValid() && !le.isDead()) {
                        le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 50, 0, false, false));
                    }
                }
            }

            if (aliveCount <= 0 && !state.nextWaveScheduled) {
                if (state.currentWave < state.plan.waves()) {
                    state.nextWaveScheduled = true;
                    int nextWave = state.currentWave + 1;
                    notifyCity(cityId, "§c[Штурм] §fВолна " + state.currentWave + " отбита! Приближается §4Волна "
                            + nextWave + "/" + state.plan.waves() + " §7(" + state.directionRu + ")§f!");
                    state.bossBar.setTitle("§6⚔ Штурм на «" + getCityDisplayName(cityId) + "» • Готовится волна "
                            + nextWave + "/" + state.plan.waves() + "...");
                    state.bossBar.setProgress(0.0);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        ActiveRaidState cur = activeRaids.get(cityId);
                        if (cur != state) return;
                        for (Player p : w.getPlayers()) {
                            if (isInCityTerritory(cityId, p.getLocation()) || isCityMember(cityId, p.getUniqueId())) {
                                p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 0.9f, 1.05f);
                            }
                        }
                        spawnRaidWave(state, nextWave);
                    }, 100L);
                } else {
                    completeRaidVictory(state);
                }
            }
        }
    }

    private void stepRaiderAssaultAi(ActiveRaidState state, Monster mob, long now) {
        String role = mob.getPersistentDataContainer().getOrDefault(raidRoleKey, PersistentDataType.STRING, "RAIDER");
        Location mobLoc = mob.getLocation();

        // 1. Engage nearby defenders (Players in survival/adventure, Janissary Guards, Iron Golems)
        LivingEntity nearestDefender = null;
        double bestDefSq = 20.0 * 20.0;
        for (Entity e : mob.getNearbyEntities(20, 8, 20)) {
            if (e instanceof Player p && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE)) {
                double dSq = mobLoc.distanceSquared(p.getLocation());
                if (dSq < bestDefSq) {
                    bestDefSq = dSq;
                    nearestDefender = p;
                }
            } else if (e instanceof Villager v && getJob(v) == CitizenJob.JANISSARY && !v.isDead()) {
                double dSq = mobLoc.distanceSquared(v.getLocation());
                if (dSq < bestDefSq) {
                    bestDefSq = dSq;
                    nearestDefender = v;
                }
            } else if (e instanceof IronGolem g && !g.isDead()) {
                double dSq = mobLoc.distanceSquared(g.getLocation());
                if (dSq < bestDefSq) {
                    bestDefSq = dSq;
                    nearestDefender = g;
                }
            }
        }
        if (nearestDefender != null) {
            mob.setTarget(nearestDefender);
            if (bestDefSq > 9.0) {
                mob.getPathfinder().moveTo(nearestDefender.getLocation(), 1.15);
            }
            return;
        }

        boolean inCity = isInCityTerritory(state.cityId, mobLoc) || mobLoc.distanceSquared(state.center) <= 45.0 * 45.0;

        // 2. Breakers & Captain: sabotage wooden doors and glass/glass panes if not stopped in time!
        if (inCity && ("BREAKER".equals(role) || "CAPTAIN".equals(role))
                && state.brokenBlocks < state.maxSabotageBlocks) {
            long lastSab = state.lastSabotageAt.getOrDefault(mob.getUniqueId(), 0L);
            if (now - lastSab >= 12_000L) {
                Block sabTarget = findNearbySabotageBlock(mobLoc, 6);
                if (sabTarget != null) {
                    if (mobLoc.distanceSquared(sabTarget.getLocation().add(0.5, 0.5, 0.5)) <= 7.5) {
                        performRaiderSabotage(state, mob, sabTarget, now);
                        return;
                    }
                    mob.getPathfinder().moveTo(sabTarget.getLocation().add(0.5, 0.0, 0.5), 1.15);
                    return;
                }
            }
        }

        // 3. Looters: steal a small handful of plain provisions (returned 100% on raid victory!) without breaking chests
        if (inCity && "LOOTER".equals(role) && !state.looterDone.contains(mob.getUniqueId())) {
            Block chestBlock = findNearbyLootableChest(mobLoc, 14);
            if (chestBlock != null) {
                if (mobLoc.distanceSquared(chestBlock.getLocation().add(0.5, 0.5, 0.5)) <= 7.5) {
                    performRaiderLoot(state, mob, chestBlock);
                    return;
                }
                mob.getPathfinder().moveTo(chestBlock.getLocation().add(0.5, 0.0, 0.5), 1.15);
                return;
            }
        }

        // 4. Otherwise march relentlessly into the city center!
        if (mobLoc.distanceSquared(state.center) > 49.0) {
            mob.getPathfinder().moveTo(state.center, 1.15);
        }
    }

    private Block findNearbySabotageBlock(Location origin, int radius) {
        World w = origin.getWorld();
        if (w == null) return null;
        int ox = origin.getBlockX();
        int oy = origin.getBlockY();
        int oz = origin.getBlockZ();
        Block best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -1; dy <= 2; dy++) {
                    Block b = w.getBlockAt(ox + dx, oy + dy, oz + dz);
                    if (!isSabotageableBlock(b.getType())) continue;
                    double dSq = dx * dx + dy * dy + dz * dz;
                    if (dSq < bestDistSq) {
                        bestDistSq = dSq;
                        best = b;
                    }
                }
            }
        }
        return best;
    }

    private void performRaiderSabotage(ActiveRaidState state, Monster mob, Block target, long now) {
        Material mat = target.getType();
        if (!isSabotageableBlock(mat)) return;
        Location fx = target.getLocation().add(0.5, 0.5, 0.5);
        boolean isDoor = isVillagerOperableDoor(mat);
        if (isDoor) {
            Block bottom = resolveDoorBottom(target);
            bottom.breakNaturally();
            mob.getWorld().playSound(fx, Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, 0.9f, 0.95f);
        } else {
            target.setType(Material.AIR, true);
            mob.getWorld().playSound(fx, Sound.BLOCK_GLASS_BREAK, 0.95f, 1.0f);
        }
        mob.swingMainHand();
        mob.getWorld().spawnParticle(Particle.CRIT, fx, 10, 0.3, 0.3, 0.3, 0.05);
        state.brokenBlocks++;
        state.lastSabotageAt.put(mob.getUniqueId(), now);
        if (state.brokenBlocks == 1 || state.brokenBlocks == 4 || state.brokenBlocks == state.maxSabotageBlocks) {
            notifyCity(state.cityId, "§c[Штурм] §fШтурмовики " + (isDoor ? "выбили дверь" : "разбили окно")
                    + " в городе! §7(Повреждено: " + state.brokenBlocks + ")");
        }
    }

    private Block findNearbyLootableChest(Location origin, int radius) {
        World w = origin.getWorld();
        if (w == null) return null;
        int minCx = (origin.getBlockX() - radius) >> 4;
        int maxCx = (origin.getBlockX() + radius) >> 4;
        int minCz = (origin.getBlockZ() - radius) >> 4;
        int maxCz = (origin.getBlockZ() + radius) >> 4;
        Block best = null;
        double bestDistSq = radius * radius;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                if (!w.isChunkLoaded(cx, cz)) continue;
                for (BlockState bs : w.getChunkAt(cx, cz).getTileEntities()) {
                    if (!(bs instanceof Container container)) continue;
                    Material mat = bs.getType();
                    if (mat != Material.CHEST && mat != Material.TRAPPED_CHEST && mat != Material.BARREL) continue;
                    double dSq = bs.getLocation().distanceSquared(origin);
                    if (dSq >= bestDistSq) continue;
                    if (hasAnyLootableItem(container.getInventory())) {
                        bestDistSq = dSq;
                        best = bs.getBlock();
                    }
                }
            }
        }
        return best;
    }

    private boolean hasAnyLootableItem(Inventory inv) {
        for (ItemStack it : inv.getContents()) {
            if (it == null || it.getType() == Material.AIR) continue;
            if (isLootableRaidItem(it.getType(), it.hasItemMeta())) return true;
        }
        return false;
    }

    private void performRaiderLoot(ActiveRaidState state, Monster mob, Block chestBlock) {
        state.looterDone.add(mob.getUniqueId());
        if (!(chestBlock.getState() instanceof Container container)) return;
        Inventory inv = container.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || it.getType() == Material.AIR) continue;
            if (!isLootableRaidItem(it.getType(), it.hasItemMeta())) continue;
            int take = Math.min(8, it.getAmount());
            ItemStack stolen = new ItemStack(it.getType(), take);
            if (take >= it.getAmount()) {
                inv.setItem(i, null);
            } else {
                it.setAmount(it.getAmount() - take);
            }
            state.stolenLoot.add(new StolenLoot(chestBlock.getLocation(), stolen));
            mob.swingMainHand();
            mob.getWorld().playSound(chestBlock.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.7f, 0.9f);
            mob.getWorld().spawnParticle(Particle.SMOKE, chestBlock.getLocation().add(0.5, 1.0, 0.5), 8, 0.3, 0.2, 0.3, 0.02);
            notifyCity(state.cityId, "§e[Штурм] §fМародёр стащил припасы из сундука! §aУбейте всех врагов штурма, чтобы вернуть награбленное!");
            return;
        }
    }

    private void updateRaidBossBar(ActiveRaidState state) {
        int waveTotal = Math.max(1, state.plan.waveSize(state.currentWave));
        double progress = Math.max(0.0, Math.min(1.0, (double) state.waveRemaining / (double) waveTotal));
        state.bossBar.setTitle("§4⚔ Штурм на «" + getCityDisplayName(state.cityId) + "» • Волна "
                + state.currentWave + "/" + state.plan.waves() + " • Осталось: " + state.waveRemaining);
        state.bossBar.setProgress(progress);
    }

    private void completeRaidVictory(ActiveRaidState state) {
        String cityId = state.cityId;
        clearRaidBar(cityId);
        int returnedItems = returnStolenLoot(state);
        int level = diplomacyModule != null ? diplomacyModule.getCityLevel(cityId) : 1;
        int reward = calculateRaidReward(level, state.plan.totalRaiders());
        addCityTreasury(cityId, reward);
        String cityName = getCityDisplayName(cityId);
        String damageNote = state.brokenBlocks == 0
                ? "§aГород устоял без единой царапины!"
                : "§7Повреждено окон/дверей: §e" + state.brokenBlocks;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (isCityMember(cityId, p.getUniqueId())
                    || (state.center.getWorld() != null && p.getWorld().equals(state.center.getWorld())
                    && isInCityTerritory(cityId, p.getLocation()))) {
                p.sendTitle("§a✦ Штурм отбит! ✦", "§e+" + reward + " изумр. в казну «" + cityName + "»", 10, 60, 20);
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.1f);
                p.addPotionEffect(new PotionEffect(PotionEffectType.HERO_OF_THE_VILLAGE, 20 * 120, 0, false, true));
                p.sendMessage("§8§m----------------------------------------");
                p.sendMessage("§a§l[ПОБЕДА] §fШтурм на «" + getCityColor(cityId) + cityName + "§f» отбит! Награда: §e+" + reward + " изумр. §fв казну.");
                p.sendMessage(damageNote);
                if (returnedItems > 0) {
                    p.sendMessage("§a✔ Всё награбленное (§e" + returnedItems + " предм.§a) возвращено обратно в сундуки!");
                }
                p.sendMessage("§8§m----------------------------------------");
            }
        }

        // Победный гимн города + залп салютов!
        if (plugin.getCityAnthemModule() != null) {
            plugin.getCityAnthemModule().playVictoryAnthem(cityId);
        }

        // Fairly distribute Secular Merit among defending players proportionally to actual damage dealt!
        if (plugin.getReligionModule() != null && !state.contributorDamage.isEmpty()) {
            int meritPool = calculateRaidMeritPool(level, state.plan.totalRaiders());
            Map<UUID, Integer> meritShares = distributeRaidMerit(state.contributorDamage, meritPool);
            double sumDmg = 0.0;
            for (Double d : state.contributorDamage.values()) {
                if (d != null && d > 0.0) sumDmg += d;
            }
            for (Map.Entry<UUID, Integer> entry : meritShares.entrySet()) {
                Player defender = Bukkit.getPlayer(entry.getKey());
                if (defender == null || !defender.isOnline()) continue;
                if (plugin.getReligionModule().getFaith(defender) != ReligionModule.Faith.SECULAR) continue;
                int pct = sumDmg > 0.0 ? (int) Math.round((state.contributorDamage.getOrDefault(entry.getKey(), 0.0) / sumDmg) * 100.0) : 100;
                int gain = entry.getValue();
                plugin.getReligionModule().markPathAction(defender);
                plugin.getReligionModule().addSecularMerit(defender, gain);
                plugin.updatePlayerRankDisplay(defender);
                defender.sendMessage("§b✦ [Доблесть] §fТвой боевой вклад в оборону (§e" + pct + "%§f): §a+" + gain
                        + " Доблести §7(Всего: " + plugin.getReligionModule().getSecularMerit(defender)
                        + "/" + ReligionModule.MAX_SECULAR_MERIT + ")");
            }
        }
    }

    private void endRaidTimeout(ActiveRaidState state) {
        for (UUID rid : state.raiderIds) {
            Entity ent = Bukkit.getEntity(rid);
            if (ent != null && ent.isValid()) {
                ent.remove();
            }
        }
        String cityId = state.cityId;
        clearRaidBar(cityId);
        notifyCity(cityId, "§e[Штурм] §fШтурмовой отряд отступил из «" + getCityDisplayName(cityId) + "». "
                + (state.brokenBlocks > 0 ? "Повреждено окон/дверей: §e" + state.brokenBlocks + "§f." : ""));
        if (plugin.getReligionModule() != null && (state.brokenBlocks > 0 || !state.stolenLoot.isEmpty())) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (isCityMember(cityId, p.getUniqueId())
                        && state.center.getWorld() != null && p.getWorld().equals(state.center.getWorld())
                        && isInCityTerritory(cityId, p.getLocation())
                        && plugin.getReligionModule().getFaith(p) == ReligionModule.Faith.SECULAR
                        && plugin.getReligionModule().getSecularMerit(p) >= 20) {
                    plugin.getReligionModule().addSecularMerit(p, -4);
                    plugin.updatePlayerRankDisplay(p);
                    p.sendMessage("§c[Светский путь] §fГород не сумел отбить штурм вовремя (-4 Доблести, всего: "
                            + plugin.getReligionModule().getSecularMerit(p) + "/" + ReligionModule.MAX_SECULAR_MERIT + ").");
                }
            }
        }
    }

    private int returnStolenLoot(ActiveRaidState state) {
        int totalReturned = 0;
        for (StolenLoot sl : state.stolenLoot) {
            if (sl.item() == null || sl.item().getAmount() <= 0) continue;
            totalReturned += sl.item().getAmount();
            boolean placed = false;
            Location cLoc = sl.chestLoc();
            if (cLoc != null && cLoc.getWorld() != null
                    && cLoc.getWorld().isChunkLoaded(cLoc.getBlockX() >> 4, cLoc.getBlockZ() >> 4)
                    && cLoc.getBlock().getState() instanceof Container container) {
                Map<Integer, ItemStack> leftover = container.getInventory().addItem(sl.item().clone());
                if (leftover.isEmpty()) {
                    placed = true;
                } else {
                    for (ItemStack rem : leftover.values()) {
                        cLoc.getWorld().dropItemNaturally(cLoc.clone().add(0.5, 1.0, 0.5), rem);
                    }
                    placed = true;
                }
            }
            if (!placed && state.center.getWorld() != null) {
                state.center.getWorld().dropItemNaturally(state.center.clone().add(0.5, 1.0, 0.5), sl.item().clone());
            }
        }
        state.stolenLoot.clear();
        return totalReturned;
    }

    private void clearRaidBar(String cityId) {
        ActiveRaidState state = activeRaids.remove(cityId);
        if (state != null && state.bossBar != null) {
            state.bossBar.removeAll();
        }
        BossBar old = activeRaidBars.remove(cityId);
        if (old != null) {
            old.removeAll();
        }
        activeRaidRemaining.remove(cityId);
        activeRaidTotal.remove(cityId);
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
                    if (!isInCityTerritory(cityId, here.clone().add(x, CouncilLayout.HIGH, z))
                            || !isInCityTerritory(cityId, here.clone().add(x, CouncilLayout.LOW, z))) {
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

        Container barn = loadedContainer(getCityLocation(cityId, "barn"));
        Chest treasury = loadedChest(getTreasuryChestLocation(cityId));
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

    private Container loadedContainer(Location loc) {
        if (loc == null || loc.getWorld() == null
                || !loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return null;
        Block b = loc.getBlock();
        if (!isCityFoodContainerType(b.getType())) return null;
        return b.getState() instanceof Container c ? c : null;
    }

    // --- Commands: /sultan ---

    private void sendHelp(Player player) {
        player.sendMessage("§8§m----------------------------------------");
        player.sendMessage("§6§lКоманды города (/city, /город, /sultan):");
        player.sendMessage("§6• Меню и основы: §emenu§7, §ecreate <имя> [тип]§7, §einfo§7, §ehappiness§7, §elist");
        player.sendMessage("§d• Стиль и тип: §etype <тип>§7, §etitle <титул>§7, §ecolor <цвет>§7, §emotto <девиз>§7, §erename <имя>");
        player.sendMessage("§b• Чанки и районы: §ebuychunk§7, §echunks§7, §emap§7, §esurveyor§7 (карта в руку), §edistrict <тип>§7, §eguard");
        player.sendMessage("§a• Жители и казна: §erecruit§7, §epassport§7, §emigrants§7, §emerchant§7, §etreasury§7, §edeposit <N>§7, §ewithdraw <N>§7, §equest");
        player.sendMessage("§e• Участники и союзы: §einvite <ник>§7, §ejoin <город>§7, §eleave§7, §ekick <ник>§7, §erole§7, §eally§7, §eneutral");
        player.sendMessage("§7• Прочее: §fhire§7, §fsetshelter§7 (убежище от штурмов), §fsetbarn§7, §fsettreasury§7, §fcouncil§7, §fadvisor§7, §fclaim§7, §freligion");
        player.sendMessage("§8§m----------------------------------------");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = Arrays.asList(
                    "menu", "info", "happiness", "help", "create", "type", "title", "color", "motto", "rename",
                    "recruit", "passport", "migrants", "buychunk", "chunks", "borders",
                    "map", "surveyor", "district", "guard",
                    "treasury", "deposit", "withdraw", "role", "ally", "neutral",
                    "invite", "join", "leave", "kick", "list", "quest",
                    "hire", "setshelter", "setbarn", "settreasury", "council", "advisor", "merchant", "religion", "claim"
            );
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String s : subs) {
                if (s.startsWith(prefix)) out.add(s);
            }
            return out;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            List<String> candidates = switch (sub) {
                case "type", "тип" -> Arrays.asList("sultanate", "kingdom", "republic", "free_city", "citadel", "empire");
                case "color", "цвет" -> Arrays.asList("gold", "aqua", "green", "yellow", "blue", "purple", "red", "pink", "white");
                case "title", "титул" -> Arrays.asList("reset");
                case "district", "район" -> Arrays.asList("residential", "farm", "market", "workshop", "fort", "park", "list", "clear");
                case "guard", "страж" -> Arrays.asList("hire", "list", "post", "patrol", "free", "help");
                case "quest", "заказ" -> Arrays.asList("turnin");
                case "passport", "паспорт" -> Arrays.asList("issue", "выдать");
                case "council", "совет" -> Arrays.asList("build", "claim");
                case "religion", "религия" -> Arrays.asList("islam", "christianity", "buddhism", "secular");
                case "visit", "визит", "ally", "союз", "neutral", "нейтрал", "join", "вступить" -> {
                    List<String> names = new ArrayList<>();
                    for (String cid : getAllCityIds()) {
                        names.add(getCityDisplayName(cid));
                    }
                    yield names;
                }
                case "role", "роль", "invite", "пригласитьигрока", "kick", "выгнать", "rank" -> {
                    List<String> names = new ArrayList<>();
                    for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
                    yield names;
                }
                default -> Collections.emptyList();
            };
            List<String> out = new ArrayList<>();
            for (String c : candidates) {
                if (c.toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(c);
            }
            return out;
        }
        if (args.length == 3) {
            List<String> candidates = switch (sub) {
                case "create", "создать" -> Arrays.asList("sultanate", "kingdom", "republic", "free_city", "citadel", "empire");
                case "role", "роль" -> Arrays.asList("deputy", "builder", "citizen");
                case "hire", "нанять" -> Arrays.asList("farmer", "worker", "trader", "janissary");
                case "rank" -> Arrays.asList("vizier", "aga", "citizen");
                default -> Collections.emptyList();
            };
            List<String> out = new ArrayList<>();
            for (String c : candidates) {
                if (c.toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(c);
            }
            return out;
        }
        return Collections.emptyList();
    }

    public boolean createCity(Player player, String rawCityName, CityGovernance.CityType type) {
        if (player == null) return false;
        String cityName = CityGovernance.sanitizeCustomText(rawCityName, 32);
        if (cityName.isEmpty()) {
            player.sendMessage("§cУкажите корректное название города.");
            return false;
        }
        CityGovernance.CityType chosenType = type != null ? type : CityGovernance.CityType.SULTANATE;
        if (getPlayerCity(player) != null) {
            player.sendMessage("§cВы уже состоите в городе! Нельзя перезаписать существующий город.");
            return false;
        }
        double minDistance = getMinCityDistance();
        if (findCityWithinHorizontal(player.getLocation(), minDistance) != null) {
            player.sendMessage("§cСлишком близко к чужому городу! Отойдите минимум на " + Math.round(minDistance) + " блоков.");
            return false;
        }
        List<String> starterChunks = buildStarterChunks(player.getLocation());
        int centerCx = player.getLocation().getBlockX() >> 4;
        int centerCz = player.getLocation().getBlockZ() >> 4;
        for (int dx = -STARTER_CHUNK_RADIUS; dx <= STARTER_CHUNK_RADIUS; dx++) {
            for (int dz = -STARTER_CHUNK_RADIUS; dz <= STARTER_CHUNK_RADIUS; dz++) {
                if (findCityAtChunk(player.getWorld(), centerCx + dx, centerCz + dz) != null) {
                    player.sendMessage("§cОдин из стартовых чанков уже принадлежит другому городу! Отойдите подальше.");
                    return false;
                }
            }
        }
        String cityId = "city_" + player.getUniqueId().toString().substring(0, 8);
        setCityLocation(cityId, "center", player.getLocation());
        plugin.getConfig().set("cities." + cityId + ".name", cityName);
        plugin.getConfig().set("cities." + cityId + ".type", chosenType.name());
        plugin.getConfig().set("cities." + cityId + ".color", chosenType.getDefaultColor());
        plugin.getConfig().set("cities." + cityId + ".free_type_change", false);
        plugin.getConfig().set("cities." + cityId + ".owner", player.getUniqueId().toString());
        plugin.getConfig().set("cities." + cityId + ".trust", 50);
        plugin.getConfig().set("cities." + cityId + ".treasury", 0);
        String faithName = plugin.getReligionModule() != null
                ? plugin.getReligionModule().getFaith(player).name()
                : "ISLAM";
        plugin.getConfig().set("cities." + cityId + ".faith", faithName);
        plugin.getConfig().set("cities." + cityId + ".roles." + player.getUniqueId(), "SULTAN");
        plugin.getConfig().set("cities." + cityId + ".chunks", starterChunks);
        plugin.getConfig().set("player_cities." + player.getUniqueId(), cityId);
        plugin.saveConfig();

        Villager.Profession[] fallbackProfs = {
                Villager.Profession.FARMER,
                Villager.Profession.LIBRARIAN,
                Villager.Profession.ARMORER
        };
        List<String> starterNames = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Location spawnLoc = findSafeSpawnNear(player.getLocation());
            Villager citizen = (Villager) player.getWorld().spawnEntity(spawnLoc, EntityType.VILLAGER);
            citizen.setRemoveWhenFarAway(false);
            ensureCitizenIdentity(citizen, cityId);
            Villager.Profession prof = diplomacyModule != null
                    ? diplomacyModule.pickNextVillagerProfession(cityId)
                    : fallbackProfs[i];
            citizen.setProfession(prof);
            citizen.setVillagerExperience(1);
            updateVillagerLabel(citizen);
            String cName = getCitizenName(citizen);
            if (cName != null) starterNames.add(cName);
            if (spawnLoc.getWorld() != null && spawnLoc.getWorld().isChunkLoaded(spawnLoc.getBlockX() >> 4, spawnLoc.getBlockZ() >> 4)) {
                refreshOwnedChunkCache(cityId, spawnLoc.getChunk(), null, true);
            }
        }

        if (plugin.getNpcAiModule() != null) {
            plugin.getNpcAiModule().spawnAdvisorAt(player.getLocation());
        }
        String color = getCityColor(cityId);
        plugin.updatePlayerRankDisplay(player);
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
        player.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, player.getLocation().add(0, 1.2, 0), 30, 0.7, 0.7, 0.7, 0.15);
        player.sendTitle(color + "✦ " + cityName + " ✦", "§f" + chosenType.getDisplayName() + " основано!", 10, 65, 20);
        Bukkit.broadcastMessage(color + "§l[" + chosenType.getDisplayName().toUpperCase(Locale.ROOT) + "] §f"
                + player.getName() + " основал «" + color + cityName + "§f» (" + chosenType.getDisplayName() + ")!");
        player.sendMessage("§a[Город] §fВыделено §e" + starterChunks.size() + " стартовых чанков (3×3)§f. Жители: §e" + String.join(", ", starterNames) + "§f.");
        player.sendMessage("§a[Бонус] §f" + chosenType.getBonusDescription());
        player.sendMessage("§7Откройте меню города: §e/city §8| Карта: §f/city map §8| Девиз: §f/city motto <текст>");
        player.sendMessage("§b[Советник] §fК вам приставлен §b§lМагистр Тарик§f! (Shift+ПКМ или «Тарик, ...» в чат)");
        if (plugin.getCitySurveyorModule() != null) {
            plugin.getCitySurveyorModule().giveSurveyorItem(player);
        }
        return true;
    }

    public boolean handleCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return true;
        if (args.length == 0 || args[0].equalsIgnoreCase("menu") || args[0].equalsIgnoreCase("меню")) {
            if (menuModule != null) {
                menuModule.openSmartMenu(player);
                return true;
            }
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("info") || args[0].equalsIgnoreCase("инфо")) {
            String cityId = getPlayerCity(player);
            if (cityId == null) cityId = findCityNear(player.getLocation());
            if (cityId == null) {
                player.sendMessage("§eУ вас нет города. Откройте меню: §a/city §7или создайте: §a/city create <название> [тип]");
                player.sendMessage("§7Подсказка: §f/city help §7| §f/city list §7| §f/city map");
                return true;
            }
            int trust = plugin.getConfig().getInt("cities." + cityId + ".trust", 50);
            int vassals = plugin.getConfig().getInt("cities." + cityId + ".vassals", 0);
            String name = getCityDisplayName(cityId);
            String color = getCityColor(cityId);
            CityGovernance.CityType type = getCityType(cityId);
            String typeLabel = getCityTypeLabel(cityId);
            String motto = getCityMotto(cityId);
            String faith = plugin.getConfig().getString("cities." + cityId + ".faith", "ISLAM");
            int chunkCount = getCityChunkCount(cityId);
            int villagersCount = getCityVillagerCount(cityId);
            int villagerCap = getCityVillagerCap(cityId);
            int bedsCount = getCityBedCount(cityId);
            int growthLimit = getCityNaturalGrowthLimit(cityId);
            int nextChunkPrice = getNextChunkPrice(cityId);
            int treasury = getCityTreasury(cityId);
            int level = diplomacyModule != null ? diplomacyModule.getCityLevel(cityId) : 1;
            String levelTitle = diplomacyModule != null ? diplomacyModule.getCityLevelTitle(cityId, level) : type.getLevelTitle(level);
            int happiness = districtModule != null ? districtModule.getCityHappiness(cityId) : 50;
            String happinessTier = CityDistrictModule.happinessTierLabel(happiness);
            int growthCooldown = getNaturalGrowthRemainingCooldownMinutes(cityId, happiness);
            String growthStatus = formatGrowthStatusLine(
                    isNaturalGrowthEnabled(), villagersCount, bedsCount, growthLimit, trust, happiness, growthCooldown);
            int distinctDistricts = districtModule != null ? districtModule.getDistinctDistrictCount(cityId) : 0;
            List<String> allies = new ArrayList<>();
            if (diplomacyModule != null) {
                for (String other : getAllCityIds()) {
                    if (!other.equals(cityId) && diplomacyModule.areAllies(cityId, other)) {
                        allies.add(getCityDisplayName(other));
                    }
                }
            }
            player.sendMessage("§8§m----------------------------------------");
            player.sendMessage(color + "§l" + typeLabel + " «" + name + "» §7[" + levelTitle + " • Ур. " + level + "] §7(Роль: §e" + getPlayerRoleLabel(player, cityId) + "§7)");
            if (!motto.isEmpty()) {
                player.sendMessage("§7Девиз: §f«" + motto + "»");
            }
            player.sendMessage("§aБонус типа: §f" + type.getBonusDescription());
            player.sendMessage("§aСчастье: §f" + happiness + "% §7(" + happinessTier + "§7) §8(/city happiness) §7| §2Казна: §a" + treasury + " изумр. §7| §bРайонов: §f" + distinctDistricts);
            player.sendMessage("§bЧанки: §f" + chunkCount + " §7(след.: §a" + nextChunkPrice + " изумр.§7) §7| §eЖители: §f" + villagersCount + "/" + villagerCap);
            player.sendMessage("§dКровати: §f" + bedsCount + " §7| " + growthStatus);
            int avgSatiety = getCityAverageSatiety(cityId);
            int foodStock = getCityAvailableFoodCount(cityId);
            player.sendMessage(formatCityFoodInfoLine(avgSatiety, foodStock, hasCityBarn(cityId)));
            player.sendMessage("§eВера: §f" + ReligionModule.Faith.fromString(faith).getDisplay() + " §7| §aДоверие: §f" + trust + " §7| §eДанники: §f" + vassals + "/" + maxVassals(cityId));
            player.sendMessage("§dСоюзники: §f" + (allies.isEmpty() ? "нет" : String.join(", ", allies)));
            player.sendMessage("§7Меню: §e/city §7| Карта: §f/city map §7| Чанк: §f/city buychunk §7| Стиль: §f/city type");
            player.sendMessage("§8§m----------------------------------------");
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "help", "помощь", "?" -> {
                sendHelp(player);
                return true;
            }
            case "happiness", "счастье", "настроение" -> {
                if (districtModule != null) return districtModule.handleHappinessCommand(player);
                player.sendMessage("§cМодуль счастья недоступен.");
                return true;
            }
            case "passport", "паспорт" -> {
                if (plugin.getCityMigrationModule() != null) {
                    return plugin.getCityMigrationModule().handlePassportCommand(player, args);
                }
                player.sendMessage("§cМодуль паспортов и миграции недоступен.");
                return true;
            }
            case "migrants", "мигранты", "миграция" -> {
                if (plugin.getCityMigrationModule() != null) {
                    return plugin.getCityMigrationModule().handleMigrantsCommand(player, args);
                }
                player.sendMessage("§cМодуль паспортов и миграции недоступен.");
                return true;
            }
            case "district", "район" -> {
                if (districtModule != null) return districtModule.handleDistrictCommand(player, args);
                player.sendMessage("§cМодуль районов недоступен.");
                return true;
            }
            case "map", "карта" -> {
                if (args.length >= 2 && (args[1].equalsIgnoreCase("text") || args[1].equalsIgnoreCase("чат"))) {
                    if (districtModule != null) return districtModule.handleMapCommand(player);
                }
                if (plugin.getCitySurveyorModule() != null) {
                    plugin.getCitySurveyorModule().openChunkMapGui(player);
                    return true;
                }
                if (districtModule != null) return districtModule.handleMapCommand(player);
                player.sendMessage("§cМодуль карты недоступен.");
                return true;
            }
            case "surveyor", "межа", "жезл", "tool", "картавруку" -> {
                if (plugin.getCitySurveyorModule() != null) {
                    return plugin.getCitySurveyorModule().giveSurveyorItem(player);
                }
                player.sendMessage("§cМодуль межевания недоступен.");
                return true;
            }
            case "guard", "страж" -> {
                if (plugin.getCityGuardModule() != null) return plugin.getCityGuardModule().handleGuardCommand(player, args);
                if (districtModule != null) return districtModule.handleGuardCommand(player);
                player.sendMessage("§cМодуль стражей недоступен.");
                return true;
            }
            case "home", "дом" -> {
                if (diplomacyModule != null) return diplomacyModule.handleHomeCommand(player);
                player.sendMessage("§cМодуль дипломатии недоступен.");
                return true;
            }
            case "visit", "визит" -> {
                if (diplomacyModule != null) return diplomacyModule.handleVisitCommand(player, args);
                player.sendMessage("§cМодуль дипломатии недоступен.");
                return true;
            }
            case "treasury", "казна", "deposit", "вложить", "withdraw", "снять" -> {
                if (diplomacyModule != null) return diplomacyModule.handleTreasuryCommand(player, args);
                player.sendMessage("§cМодуль казны недоступен.");
                return true;
            }
            case "role", "роль" -> {
                if (diplomacyModule != null) return diplomacyModule.handleRoleCommand(player, args);
                player.sendMessage("§cМодуль ролей недоступен.");
                return true;
            }
            case "ally", "союз", "neutral", "нейтрал" -> {
                if (diplomacyModule != null) return diplomacyModule.handleAllyCommand(player, args);
                player.sendMessage("§cМодуль дипломатии недоступен.");
                return true;
            }
            case "invite", "пригласитьигрока" -> {
                if (diplomacyModule != null) return diplomacyModule.handleInviteCommand(player, args);
                player.sendMessage("§cМодуль дипломатии недоступен.");
                return true;
            }
            case "join", "вступить" -> {
                if (diplomacyModule != null) return diplomacyModule.handleJoinCommand(player, args);
                player.sendMessage("§cМодуль дипломатии недоступен.");
                return true;
            }
            case "leave", "покинуть" -> {
                if (diplomacyModule != null) return diplomacyModule.handleLeaveCommand(player);
                player.sendMessage("§cМодуль дипломатии недоступен.");
                return true;
            }
            case "kick", "выгнать" -> {
                if (diplomacyModule != null) return diplomacyModule.handleKickCommand(player, args);
                player.sendMessage("§cМодуль дипломатии недоступен.");
                return true;
            }
            case "list", "список" -> {
                if (diplomacyModule != null) return diplomacyModule.handleCityListCommand(player);
                player.sendMessage("§cМодуль дипломатии недоступен.");
                return true;
            }
            case "quest", "заказ" -> {
                if (diplomacyModule != null) return diplomacyModule.handleQuestCommand(player, args);
                player.sendMessage("§cМодуль заказов недоступен.");
                return true;
            }
            case "create", "создать" -> {
                if (args.length < 2) {
                    if (menuModule != null) {
                        menuModule.openCreateTypeMenu(player, null);
                    } else {
                        player.sendMessage("§eИспользование: §f/city create <Название> [sultanate|kingdom|republic|free_city|citadel|empire]");
                    }
                    return true;
                }
                CityGovernance.CityType explicitType = null;
                int nameEnd = args.length;
                if (args.length >= 3) {
                    CityGovernance.CityType maybeType = CityGovernance.parseType(args[args.length - 1]);
                    if (maybeType != null) {
                        explicitType = maybeType;
                        nameEnd = args.length - 1;
                    }
                }
                String cityName = String.join(" ", Arrays.copyOfRange(args, 1, nameEnd)).trim();
                if (cityName.isEmpty()) {
                    player.sendMessage("§eИспользование: §f/city create <Название> [тип]");
                    return true;
                }
                if (explicitType == null && menuModule != null) {
                    menuModule.openCreateTypeMenu(player, cityName);
                    return true;
                }
                createCity(player, cityName, explicitType != null ? explicitType : CityGovernance.CityType.SULTANATE);
                return true;
            }
            case "type", "тип" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null) {
                    player.sendMessage("§cВы не состоите в городе.");
                    return true;
                }
                if (args.length < 2) {
                    if (menuModule != null && isCityManager(cityId, player.getUniqueId())) {
                        menuModule.openStyleMenu(player, cityId);
                    } else {
                        player.sendMessage("§eТипы государств: §fsultanate, kingdom, republic, free_city, citadel, empire");
                    }
                    return true;
                }
                CityGovernance.CityType nextType = CityGovernance.parseType(args[1]);
                if (nextType == null) {
                    player.sendMessage("§cНеизвестный тип! Доступно: §fsultanate, kingdom, republic, free_city, citadel, empire");
                    return true;
                }
                changeCityType(player, cityId, nextType);
                return true;
            }
            case "title", "титул" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !canCommandCity(player, cityId)) {
                    player.sendMessage("§cМенять название формы правления может только руководство города.");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage("§eИспользование: §f/city title <Своё название типа|reset>");
                    return true;
                }
                String rawTitle = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).trim();
                if (rawTitle.equalsIgnoreCase("reset") || rawTitle.equalsIgnoreCase("сброс")) {
                    plugin.getConfig().set("cities." + cityId + ".custom_title", null);
                    plugin.saveConfig();
                    player.sendMessage("§a[Город] §fСброшено на стандартное название: §e" + getCityType(cityId).getDisplayName());
                    return true;
                }
                String cleaned = CityGovernance.sanitizeCustomText(rawTitle, 24);
                if (cleaned.isEmpty()) {
                    player.sendMessage("§cВведите корректное название (до 24 символов).");
                    return true;
                }
                plugin.getConfig().set("cities." + cityId + ".custom_title", cleaned);
                plugin.saveConfig();
                player.sendMessage("§a[Город] §fТеперь ваш город называется: " + getCityColor(cityId) + cleaned + " «" + getCityDisplayName(cityId) + "»§a!");
                return true;
            }
            case "color", "цвет" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !canCommandCity(player, cityId)) {
                    player.sendMessage("§cМенять цвет может только руководство города.");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage("§eДоступные цвета: §6gold §baqua §agreen §eyellow §9blue §5purple §cred §dpink §fwhite");
                    return true;
                }
                CityGovernance.ColorOption opt = CityGovernance.parseColor(args[1]);
                if (opt == null) {
                    player.sendMessage("§cНеизвестный цвет. Доступно: gold, aqua, green, yellow, blue, purple, red, pink, white");
                    return true;
                }
                changeCityColor(player, cityId, opt);
                return true;
            }
            case "motto", "девиз" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !canCommandCity(player, cityId)) {
                    player.sendMessage("§cМенять девиз может только руководство города.");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage("§eИспользование: §f/city motto <девиз|clear>");
                    return true;
                }
                String rawMotto = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).trim();
                if (rawMotto.equalsIgnoreCase("clear") || rawMotto.equalsIgnoreCase("сброс")) {
                    plugin.getConfig().set("cities." + cityId + ".motto", null);
                    plugin.saveConfig();
                    player.sendMessage("§a[Город] §fДевиз города очищен.");
                    return true;
                }
                String cleaned = CityGovernance.sanitizeCustomText(rawMotto, 48);
                plugin.getConfig().set("cities." + cityId + ".motto", cleaned);
                plugin.saveConfig();
                player.sendMessage("§a[Город] §fУстановлен девиз: §f«" + cleaned + "»");
                return true;
            }
            case "rename", "название" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !isCityOwner(cityId, player.getUniqueId())) {
                    player.sendMessage("§cПереименовать город может только его основатель.");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage("§eИспользование: §f/city rename <Новое название>");
                    return true;
                }
                String newName = CityGovernance.sanitizeCustomText(String.join(" ", Arrays.copyOfRange(args, 1, args.length)), 32);
                if (newName.isEmpty()) {
                    player.sendMessage("§cВведите корректное название (до 32 символов).");
                    return true;
                }
                plugin.getConfig().set("cities." + cityId + ".name", newName);
                plugin.saveConfig();
                refreshCityMembersDisplay(cityId);
                player.sendMessage("§a[Город] §fГород переименован в «" + getCityColor(cityId) + newName + "§f»!");
                return true;
            }
            case "recruit", "житель", "пригласить", "villager" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null) {
                    player.sendMessage("§cСначала вступите в город или основайте свой: §f/city create <название>");
                    return true;
                }
                if (!isInCityTerritory(cityId, player.getLocation())) {
                    player.sendMessage("§cПриглашать новых жителей можно только на территории своего города!");
                    return true;
                }
                int current = getCityVillagerCount(cityId);
                int cap = getCityVillagerCap(cityId);
                if (current >= cap) {
                    player.sendMessage("§cДостигнут лимит жителей города: §e" + current + "/" + cap + "§c! Купите больше чанков (§f/city buychunk§c) или жилой район (§f/city district residential§c).");
                    return true;
                }
                int cost = getVillagerRecruitCost(cityId);
                if (!spendFromTreasuryOrInventory(player, cityId, cost)) {
                    int invHave = countItem(player.getInventory(), Material.EMERALD);
                    int treasHave = isCityManager(cityId, player.getUniqueId()) ? getCityTreasury(cityId) : 0;
                    int totalHave = invHave + treasHave;
                    player.sendMessage("§cНедостаточно изумрудов! Нужно §e" + cost + "§c, доступно §e" + totalHave + "§c (не хватает §e" + Math.max(0, cost - totalHave) + "§c).");
                    return true;
                }
                Location spawnLoc = findSafeSpawnNear(player.getLocation());
                Villager citizen = (Villager) player.getWorld().spawnEntity(spawnLoc, EntityType.VILLAGER);
                citizen.setRemoveWhenFarAway(false);
                ensureCitizenIdentity(citizen, cityId);
                Villager.Profession prof = diplomacyModule != null
                        ? diplomacyModule.pickNextVillagerProfession(cityId)
                        : Villager.Profession.FARMER;
                citizen.setProfession(prof);
                citizen.setVillagerExperience(1);
                updateVillagerLabel(citizen);
                if (spawnLoc.getWorld() != null && spawnLoc.getWorld().isChunkLoaded(spawnLoc.getBlockX() >> 4, spawnLoc.getBlockZ() >> 4)) {
                    refreshOwnedChunkCache(cityId, spawnLoc.getChunk(), null, true);
                }
                String vName = getCitizenName(citizen);
                String profRu = russianProfessionName(prof.getKey().getKey());
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_YES, 1.0f, 1.0f);
                player.sendMessage("§a[Город] §fВ ваш город прибыл новый житель: §e" + vName + "§f (§7" + profRu + "§f)! (Жителей: §e" + (current + 1) + "/" + cap + "§f)");
                return true;
            }
            case "buychunk", "купитьчанк", "expand", "чанк" -> {
                World world = player.getWorld();
                int cx = player.getLocation().getBlockX() >> 4;
                int cz = player.getLocation().getBlockZ() >> 4;
                buyChunkAt(player, world, cx, cz);
                return true;
            }
            case "borders", "границы" -> {
                if (districtModule != null) return districtModule.toggleBordersCommand(player);
                player.sendMessage("§cМодуль границ недоступен.");
                return true;
            }
            case "chunks", "чанки" -> {
                World world = player.getWorld();
                int cx = player.getLocation().getBlockX() >> 4;
                int cz = player.getLocation().getBlockZ() >> 4;
                String chunkOwner = findCityAtChunk(world, cx, cz);
                String playerCity = getPlayerCity(player);
                spawnChunkBorderParticles(player, world, cx, cz);
                player.sendMessage("§8§m----------------------------------------");
                if (chunkOwner == null) {
                    player.sendMessage("§7Текущий чанк (§f" + cx + ", " + cz + "§7): §aсвободен");
                } else {
                    String ownerName = getCityDisplayName(chunkOwner);
                    String relation = chunkOwner.equals(playerCity) ? "§aваш город" : "§cчужой город";
                    String distInfo = districtModule != null
                            ? " §7| Район: §b" + districtModule.getDistrictDisplayName(districtModule.getChunkDistrict(chunkOwner, getChunkKey(world.getName(), cx, cz)))
                            : "";
                    player.sendMessage("§7Текущий чанк (§f" + cx + ", " + cz + "§7): §e" + ownerName + " §7(" + relation + "§7)" + distInfo);
                }
                if (playerCity != null) {
                    int owned = getCityChunkCount(playerCity);
                    int nextPrice = getNextChunkPrice(playerCity);
                    boolean adjacent = chunkOwner == null && isChunkAdjacentToCity(playerCity, world, cx, cz);
                    player.sendMessage("§bЧанков у вашего города: §f" + owned + " §7| §eЦена следующего чанка: §f" + nextPrice + " изумр.");
                    if (chunkOwner == null) {
                        player.sendMessage(adjacent
                                ? "§aЭтот чанк примыкает к городу! Купить: §f/sultan buychunk"
                                : "§7Этот чанк не примыкает к границе вашего города.");
                    }
                } else {
                    player.sendMessage("§7У вас нет города. Основать: §f/sultan create <название>");
                }
                player.sendMessage("§7Границы текущего чанка подсвечены частицами на 5 секунд. Карта: §f/sultan map");
                player.sendMessage("§8§m----------------------------------------");
                return true;
            }
            case "council", "совет" -> {
                runCouncil(player, args);
                return true;
            }
            case "merchant", "скупщик", "купец", "рынок" -> {
                if (plugin.getCityMerchantModule() != null) {
                    return plugin.getCityMerchantModule().handleMerchantCommand(player);
                }
                player.sendMessage("§cМодуль Скупщика не загружен.");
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
            case "setbarn", "амбар", "склад_еды" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !canCommandCity(player, cityId)) {
                    player.sendMessage("§cВы должны быть правителем/заместителем своего города.");
                    return true;
                }
                Block target = player.getTargetBlockExact(6);
                if (target == null || !isCityFoodContainerType(target.getType()) || !(target.getState() instanceof Container)) {
                    player.sendMessage("§cПосмотрите на сундук или бочку (в радиусе 6 блоков), чтобы назначить Амбар!");
                    return true;
                }
                if (!isInCityTerritory(cityId, target.getLocation())) {
                    player.sendMessage("§cАмбар должен находиться внутри границ вашего города.");
                    return true;
                }
                String storageOwner = getStorageCity(target.getLocation());
                if (storageOwner != null && !storageOwner.equals(cityId)) {
                    player.sendMessage("§cЭтот контейнер уже принадлежит другому городу.");
                    return true;
                }
                if (sameBlock(getTreasuryChestLocation(cityId), target.getLocation())) {
                    player.sendMessage("§cЭтот контейнер уже назначен Казной. Выберите отдельный сундук или бочку.");
                    return true;
                }
                setCityLocation(cityId, "barn", target.getLocation());
                int foodNow = getCityAvailableFoodCount(cityId);
                plugin.getConfig().set("cities." + cityId + ".food_stock", foodNow);
                plugin.saveConfig();
                player.playSound(target.getLocation(), Sound.BLOCK_BARREL_OPEN, 0.8f, 1.15f);
                player.sendMessage("§a[Город] §fЭтот контейнер назначен §eАмбаром§f (склад еды для жителей и стройматериалов). Запас еды: §e" + foodNow + "§f.");
                return true;
            }
            case "settreasury", "сундукказны" -> {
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
                if (!isInCityTerritory(cityId, target.getLocation())) {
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
                setTreasuryChestLocation(cityId, target.getLocation());
                player.sendMessage("§a[Султанат] §fЭтот сундук назначен §6Казной Султаната§f.");
                return true;
            }
            case "rank", "должность" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !isCityOwner(cityId, player.getUniqueId())) {
                    player.sendMessage("§cТолько правитель города может назначать должности!");
                    return true;
                }
                if (args.length < 3) {
                    player.sendMessage("§eИспользование: §f/city role <ник> <deputy|builder|citizen>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    player.sendMessage("§cИгрок не найден.");
                    return true;
                }
                String r = args[2].toUpperCase();
                if (!r.equals("VIZIER") && !r.equals("AGA") && !r.equals("CITIZEN")) {
                    player.sendMessage("§cРоли: VIZIER (Заместитель), AGA (Командир стражи), CITIZEN.");
                    return true;
                }
                plugin.getConfig().set("cities." + cityId + ".roles." + target.getUniqueId(), r);
                plugin.getConfig().set("player_cities." + target.getUniqueId(), cityId);
                plugin.saveConfig();
                String roleLabel = getCityType(cityId).formatRole(r);
                player.sendMessage("§aНазначена роль §e" + roleLabel + " §aигроку §f" + target.getName());
                target.sendMessage(getCityColor(cityId) + "[" + getCityTypeLabel(cityId) + "] §aПравитель назначил тебя на должность: §e" + roleLabel);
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
                if (cityId == null || !isCityOwner(cityId, player.getUniqueId())) {
                    player.sendMessage("§cТолько правитель может сменить государственную религию города!");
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
            case "anthem", "гимн", "гимны" -> {
                if (plugin.getCityAnthemModule() != null) {
                    plugin.getCityAnthemModule().handleCommand(player, args);
                } else {
                    player.sendMessage("§cМодуль гимнов ещё не загружен.");
                }
                return true;
            }
            case "setshelter", "убежище", "укрытие" -> {
                String cityId = getPlayerCity(player);
                if (cityId == null || !canCommandCity(player, cityId)) {
                    player.sendMessage("§cЗадать точку убежища может только мэр или заместитель города.");
                    return true;
                }
                Location here = player.getLocation().getBlock().getLocation();
                if (!isInCityTerritory(cityId, here)) {
                    player.sendMessage("§cУбежище должно находиться на территории вашего города!");
                    return true;
                }
                setCityLocation(cityId, "shelter", here);
                plugin.saveConfig();
                player.playSound(here, Sound.BLOCK_BELL_USE, 0.8f, 1.2f);
                player.sendMessage("§a✔ Точка убежища города «§e" + getCityDisplayName(cityId) + "§a» задана (§f"
                        + here.getBlockX() + ", " + here.getBlockY() + ", " + here.getBlockZ()
                        + "§a)! Во время штурма мирные жители будут бежать сюда.");
                return true;
            }
            case "raid", "набег", "штурм", "assault" -> {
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
                int limit = maxVassals(cityId);
                if (currentVassals >= limit) {
                    player.sendMessage("§cДостигнут лимит данников: " + limit + ". Больше деревень этот город не удержит.");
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
            default -> {
                sendHelp(player);
                return true;
            }
        }
    }

    // --- Events: Chat Orders, Block Damage Tracking, Capture Victory ---

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onStorageOpen(PlayerInteractEvent event) {
        if (!isTerritoryProtectionEnabled()) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        BlockState state = event.getClickedBlock().getState();
        Location loc = event.getClickedBlock().getLocation();
        if (state instanceof Chest) {
            String storageCity = getStorageCity(loc);
            if (storageCity != null) {
                if (!canAccessStorage(event.getPlayer(), storageCity, loc)) {
                    event.setCancelled(true);
                    event.getPlayer().sendMessage("§c[Султанат] §fЭто склад чужого Султаната.");
                }
                return;
            }
        }
        if (state instanceof Container) {
            String chunkCity = findCityAtChunk(loc);
            if (chunkCity != null && shouldEnforceTerritoryProtection(true, isOutsider(event.getPlayer(), chunkCity))) {
                event.setCancelled(true);
                event.getPlayer().sendMessage("§c[Город] §fНельзя открывать контейнеры на территории чужого города.");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHopperMove(InventoryMoveItemEvent event) {
        if (!isTerritoryProtectionEnabled()) return;
        Location source = event.getSource().getLocation();
        if (source != null && getStorageCity(source) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreakTrack(BlockBreakEvent event) {
        Location loc = event.getBlock().getLocation();
        String chunkCity = findCityAtChunk(loc);
        if (chunkCity != null && shouldEnforceTerritoryProtection(isTerritoryProtectionEnabled(), isOutsider(event.getPlayer(), chunkCity))) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§c[Город] §fВы не можете ломать блоки на территории чужого города.");
            return;
        }
        Material t = event.getBlock().getType();
        if (t.name().contains("FENCE") || t.name().contains("PLANKS") || t == Material.COBBLESTONE || t == Material.DIRT_PATH || t == Material.GLASS_PANE) {
            String cityId = findCityNear(loc);
            if (cityId != null) {
                recentDamaged.add(new DamagedBlock(cityId, loc, t));
                if (recentDamaged.size() > 60) recentDamaged.remove(0);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlaceProtect(BlockPlaceEvent event) {
        if (!isTerritoryProtectionEnabled()) return;
        String chunkCity = findCityAtChunk(event.getBlock().getLocation());
        if (chunkCity != null && shouldEnforceTerritoryProtection(true, isOutsider(event.getPlayer(), chunkCity))) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§c[Город] §fВы не можете ставить блоки на территории чужого города.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVillagerDamageProtect(EntityDamageByEntityEvent event) {
        if (!isTerritoryProtectionEnabled()) return;
        if (!(event.getEntity() instanceof Villager v)) return;
        Player attacker = null;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            attacker = p;
        }
        if (attacker == null) return;
        String cityId = findCityAtChunk(v.getLocation());
        if (cityId == null) {
            cityId = v.getPersistentDataContainer().get(npcCityKey, PersistentDataType.STRING);
        }
        if (cityId != null && shouldEnforceTerritoryProtection(true, isOutsider(attacker, cityId))) {
            event.setCancelled(true);
            attacker.sendMessage("§c[Город] §fНельзя бить жителей чужого города.");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onVillagerClick(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof Villager v)) return;
        boolean isAdvisor = plugin.getNpcAiModule() != null
                && plugin.getNpcAiModule().detectEntityPersona(v) == NpcAiModule.NpcPersona.ADVISOR;
        if (!canLeadOrBindVillager(isSpecialNpc(v), isAdvisor)) {
            return;
        }
        String cityId = findCityNear(v.getLocation());
        Player p = event.getPlayer();
        ItemStack inHand = p.getInventory().getItemInMainHand();
        Material handType = inHand != null ? inHand.getType() : Material.AIR;

        // 1. Поводок для жителей (включая Магистра Тарика в своём городе!)
        if (handType == Material.LEAD) {
            if (isTerritoryProtectionEnabled() && cityId != null && !canCommandCity(p, cityId) && !p.isOp()) {
                event.setCancelled(true);
                p.sendMessage("§cНельзя уводить чужих городских жителей на поводке!");
                return;
            }
            event.setCancelled(true);
            if (v.isLeashed()) {
                if (p.equals(v.getLeashHolder()) || p.isOp()) {
                    v.setLeashHolder(null);
                    if (p.getGameMode() != org.bukkit.GameMode.CREATIVE) {
                        p.getInventory().addItem(new ItemStack(Material.LEAD, 1));
                    }
                    p.playSound(v.getLocation(), Sound.ENTITY_LEASH_KNOT_BREAK, 0.8f, 1.0f);
                    p.sendMessage("§eВы отпустили " + (isAdvisor ? "Магистра Тарика" : "жителя") + " с поводка.");
                }
            } else {
                if (!v.hasAI()) v.setAI(true);
                v.setLeashHolder(p);
                if (p.getGameMode() != org.bukkit.GameMode.CREATIVE) {
                    inHand.setAmount(Math.max(0, inHand.getAmount() - 1));
                }
                p.playSound(v.getLocation(), Sound.ENTITY_LEASH_KNOT_PLACE, 0.9f, 1.1f);
                p.sendMessage("§a✔ " + (isAdvisor ? "Магистр Тарик" : "Житель") + " взят на поводок! §7Отпустить — ПКМ поводком ещё раз.");
            }
            return;
        }

        // 2. Привязка жителя (или Магистра Тарика) к конкретной кровати (ПКМ с любой кроватью в руке!)
        if (isBedMaterial(handType)) {
            if (isTerritoryProtectionEnabled() && cityId != null && !isCityMember(cityId, p.getUniqueId()) && !canCommandCity(p, cityId) && !p.isOp()) {
                event.setCancelled(true);
                p.sendMessage("§cПривязывать жителей к кроватям могут только участники этого города.");
                return;
            }
            event.setCancelled(true);
            if (cityId != null && !isAdvisor) {
                ensureCitizenIdentity(v, cityId);
            }
            String vName = isAdvisor ? "Магистр Тарик" : v.getPersistentDataContainer().get(npcNameKey, PersistentDataType.STRING);
            if (vName == null || vName.isBlank()) vName = "Житель";
            pendingBedBindVillager.put(p.getUniqueId(), v.getUniqueId());
            pendingBedBindUntil.put(p.getUniqueId(), System.currentTimeMillis() + 30_000L);
            p.playSound(v.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
            p.sendMessage("§a[Кровать] §fВыбран §e" + vName + "§f! Нажмите §eПКМ по нужной кровати §f(30 сек), чтобы привязать его к ней.");
            return;
        }

        if (isAdvisor) {
            return;
        }

        if (cityId != null) {
            ensureCitizenIdentity(v, cityId);
            if (p.isSneaking() && handType == Material.AIR
                    && (!isTerritoryProtectionEnabled() || isCityMember(cityId, p.getUniqueId()) || canCommandCity(p, cityId) || p.isOp())) {
                event.setCancelled(true);
                if (plugin.getVillagerWorkModule() != null) {
                    plugin.getVillagerWorkModule().sendWorkCard(p, v);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBedBindInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        Player p = event.getPlayer();
        UUID vid = pendingBedBindVillager.get(p.getUniqueId());
        if (vid == null) return;
        long until = pendingBedBindUntil.getOrDefault(p.getUniqueId(), 0L);
        if (System.currentTimeMillis() > until) {
            pendingBedBindVillager.remove(p.getUniqueId());
            pendingBedBindUntil.remove(p.getUniqueId());
            return;
        }
        Block block = event.getClickedBlock();
        if (!isBedMaterial(block.getType())) return;
        event.setCancelled(true);
        pendingBedBindVillager.remove(p.getUniqueId());
        pendingBedBindUntil.remove(p.getUniqueId());

        Entity ent = Bukkit.getEntity(vid);
        if (!(ent instanceof Villager v) || !v.isValid()) {
            p.sendMessage("§cЖитель не найден (возможно, он слишком далеко или погиб).");
            return;
        }
        Location bedLoc = block.getLocation();
        if (block.getBlockData() instanceof Bed bedData && bedData.getPart() == Bed.Part.FOOT) {
            bedLoc = block.getRelative(bedData.getFacing()).getLocation();
        }
        String serialized = serializeBedLocation(bedLoc.getWorld().getName(),
                bedLoc.getBlockX(), bedLoc.getBlockY(), bedLoc.getBlockZ());
        v.getPersistentDataContainer().set(homeBedKey, PersistentDataType.STRING, serialized);
        try {
            v.setMemory(org.bukkit.entity.memory.MemoryKey.HOME, bedLoc);
        } catch (Throwable ignored) {
        }
        String vName = v.getPersistentDataContainer().get(npcNameKey, PersistentDataType.STRING);
        if (vName == null || vName.isBlank()) vName = "Житель";
        p.playSound(bedLoc, Sound.ENTITY_VILLAGER_YES, 1.0f, 1.15f);
        bedLoc.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, bedLoc.clone().add(0.5, 0.8, 0.5), 14, 0.4, 0.3, 0.4, 0.02);
        p.sendMessage("§a✔ Житель §e" + vName + " §aпривязан к этой кровати (§f"
                + bedLoc.getBlockX() + ", " + bedLoc.getBlockY() + ", " + bedLoc.getBlockZ()
                + "§a)! Ночью он всегда будет возвращаться именно сюда.");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRaidBellRing(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        if (event.getClickedBlock().getType() != Material.BELL) return;
        if (activeRaids.isEmpty()) return;

        Player player = event.getPlayer();
        Location bellLoc = event.getClickedBlock().getLocation();
        String cityId = findCityNear(bellLoc);
        if (cityId == null || !activeRaids.containsKey(cityId)) {
            String pCity = getPlayerCity(player);
            if (pCity != null && activeRaids.containsKey(pCity)) {
                cityId = pCity;
            }
        }
        if (cityId == null) return;
        ActiveRaidState state = activeRaids.get(cityId);
        if (state == null || state.center.getWorld() == null || !state.center.getWorld().equals(bellLoc.getWorld())) return;
        if (bellLoc.distanceSquared(state.center) > BELL_GLOW_RADIUS * BELL_GLOW_RADIUS) return;

        long now = System.currentTimeMillis();
        if (now - lastBellRingAt.getOrDefault(cityId, 0L) < 3000L) return;
        lastBellRingAt.put(cityId, now);

        int highlighted = 0;
        for (UUID rid : state.raiderIds) {
            Entity ent = Bukkit.getEntity(rid);
            if (ent instanceof LivingEntity le && le.isValid() && !le.isDead()) {
                le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, BELL_GLOW_DURATION_TICKS, 0, false, false));
                highlighted++;
            }
        }
        if (highlighted > 0) {
            bellLoc.getWorld().playSound(bellLoc, Sound.BLOCK_BELL_RESONATE, 1.0f, 1.0f);
            notifyCity(cityId, "§6[Колокол тревоги] §fЗвон колокола подсветил врагов штурма (§e" + highlighted + "§f) на 15 сек!");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRaiderDamaged(EntityDamageByEntityEvent event) {
        PersistentDataContainer pdc = event.getEntity().getPersistentDataContainer();
        if (!pdc.has(raiderMobKey, PersistentDataType.BYTE)) return;
        String raidCity = pdc.get(raidCityKey, PersistentDataType.STRING);
        if (raidCity == null) return;
        ActiveRaidState state = activeRaids.get(raidCity);
        if (state == null) return;
        Player attacker = null;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player shooter) {
            attacker = shooter;
        }
        if (attacker == null) return;
        double dmg = Math.max(0.0, event.getFinalDamage());
        if (dmg > 0.0) {
            state.contributorDamage.merge(attacker.getUniqueId(), dmg, Double::sum);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCityEntitiesUnload(EntitiesUnloadEvent event) {
        Chunk chunk = event.getChunk();
        String cityId = findCityAtChunk(chunk);
        if (cityId == null || !hasCity(cityId)) return;
        String rawKey = getChunkKey(chunk);
        if (rawKey == null || !getCityChunks(cityId).contains(rawKey)) return;
        int count = 0;
        Set<UUID> seen = new java.util.HashSet<>();
        for (Entity e : event.getEntities()) {
            if (e instanceof Villager v && isEligibleCityVillager(v, cityId) && seen.add(v.getUniqueId())) {
                count++;
            }
        }
        if (updateChunkCacheInConfig(cityId, rawKey, count, null)) {
            scheduleChunkCacheSave();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCityEntitiesLoad(EntitiesLoadEvent event) {
        Chunk chunk = event.getChunk();
        String cityId = findCityAtChunk(chunk);
        if (cityId != null) {
            refreshOwnedChunkCache(cityId, chunk, null, false);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCityChunkUnload(ChunkUnloadEvent event) {
        Chunk chunk = event.getChunk();
        String cityId = findCityAtChunk(chunk);
        if (cityId != null) {
            refreshOwnedChunkCache(cityId, chunk, null, true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBedBlockPlace(BlockPlaceEvent event) {
        if (!isBedMaterial(event.getBlock().getType())) return;
        scheduleBedChunkRefresh(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBedBlockBreak(BlockBreakEvent event) {
        if (!isBedMaterial(event.getBlock().getType())) return;
        scheduleBedChunkRefresh(event.getBlock());
    }

    private void scheduleBedChunkRefresh(Block block) {
        if (block == null || !plugin.isEnabled()) return;
        World w = block.getWorld();
        int cx = block.getX() >> 4;
        int cz = block.getZ() >> 4;
        Set<Long> chunkKeys = new LinkedHashSet<>();
        chunkKeys.add(packChunkKey(cx, cz));
        // If bed straddles a chunk border, refresh adjacent half's chunk too
        if (block.getBlockData() instanceof Bed bedData) {
            BlockFace dir = bedData.getPart() == Bed.Part.HEAD ? bedData.getFacing().getOppositeFace() : bedData.getFacing();
            Block other = block.getRelative(dir);
            chunkKeys.add(packChunkKey(other.getX() >> 4, other.getZ() >> 4));
        }
        for (long ck : chunkKeys) {
            int kCx = unpackChunkX(ck);
            int kCz = unpackChunkZ(ck);
            String cityId = findCityAtChunk(w, kCx, kCz);
            if (cityId == null) continue;
            String raw = getChunkKey(w.getName(), kCx, kCz);
            bedChunkRescanAt.remove(cityId + "|" + raw);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (w.isChunkLoaded(kCx, kCz)) {
                    refreshOwnedChunkCache(cityId, w.getChunkAt(kCx, kCz), null, true);
                }
            }, 1L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCityChunkLoad(ChunkLoadEvent event) {
        Chunk chunk = event.getChunk();
        String cityId = findCityAtChunk(chunk);
        if (cityId == null || !plugin.isEnabled()) return;
        String raw = getChunkKey(chunk);
        if (raw != null) {
            bedChunkRescanAt.remove(cityId + "|" + raw);
        }
        World w = chunk.getWorld();
        int cx = chunk.getX();
        int cz = chunk.getZ();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (w.isChunkLoaded(cx, cz)) {
                refreshOwnedChunkCache(cityId, w.getChunkAt(cx, cz), null, false);
            }
        }, 5L);
    }

    @EventHandler
    public void onDefenderDeath(EntityDeathEvent event) {
        if (event.getEntity() instanceof Villager deadVillager && !isSpecialNpc(deadVillager)) {
            villagerSeekingFood.remove(deadVillager.getUniqueId());
            villagerSeekingFoodSince.remove(deadVillager.getUniqueId());
            String vCity = deadVillager.getPersistentDataContainer().get(npcCityKey, PersistentDataType.STRING);
            if (vCity == null) {
                vCity = findCityAtChunk(deadVillager.getLocation());
            }
            if (vCity != null && hasCity(vCity)) {
                Location loc = deadVillager.getLocation();
                if (loc.getWorld() != null && loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                    refreshOwnedChunkCache(vCity, loc.getChunk(), deadVillager.getUniqueId(), true);
                }
            }
            return;
        }
        PersistentDataContainer pdc = event.getEntity().getPersistentDataContainer();
        if (pdc.has(raiderMobKey, PersistentDataType.BYTE)) {
            String raidCity = pdc.get(raidCityKey, PersistentDataType.STRING);
            if (raidCity != null) {
                ActiveRaidState state = activeRaids.get(raidCity);
                if (state != null) {
                    state.raiderIds.remove(event.getEntity().getUniqueId());
                    state.totalKilled++;
                    state.waveRemaining = state.raiderIds.size();
                    activeRaidRemaining.put(raidCity, state.waveRemaining);
                    updateRaidBossBar(state);
                    if (state.waveRemaining <= 0 && !state.nextWaveScheduled && state.currentWave >= state.plan.waves()) {
                        completeRaidVictory(state);
                    }
                }
            }
            return;
        }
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
        } else if (hasExplicitGroupAddress(lower)) {
            // Only ask for a name when the player explicitly addressed guards/workers/citizens.
            pendingTaskType.put(player.getUniqueId(), detectedTask);
            pendingTaskLoc.put(player.getUniqueId(), player.getLocation());
            pendingTaskUntil.put(player.getUniqueId(), now + 15_000L);
            List<String> names = new ArrayList<>();
            for (Villager v : nearby) {
                names.add(v.getPersistentDataContainer().get(npcNameKey, PersistentDataType.STRING));
            }
            player.sendMessage(getCityColor(cityId) + "[" + getCityTypeLabel(cityId) + "] §fКого отправить на задачу? Напиши имя в чат: §e" + String.join(", ", names));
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
        Container barn = loadedContainer(barnLoc);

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
                    if (!isInCityTerritory(cityId, targetLoc) ||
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

    private int repairNearby(String cityId, Location loc, Container barn) {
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

    private boolean consumeMaterial(Container barn, Material mat, int amount) {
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
