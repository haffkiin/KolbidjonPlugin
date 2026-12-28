package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Openable;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.memory.MemoryKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Живая система рабочих смен для городских жителей:
 * - ручная привязка личного станка (ПКМ станком по жителю -> ПКМ по станку)
 * - привязка рабочего сундука/бочки (ПКМ сундуком по жителю -> ПКМ по сундуку)
 * - обход тематического интерьера здания -> работа за станком -> сдача в сундук весь день
 * - адекватное потребление сырья из рабочего сундука и выгодный выпуск продукции.
 */
public class VillagerWorkModule implements Listener {

    public record RawOption(Material material, int amount, String label) {}

    public record WorkProfile(
            String professionKey,
            String russianName,
            Material workstation,
            Set<Material> interiorBlocks,
            List<RawOption> rawOptions,
            Particle workParticle,
            String workSoundKey,
            String rawSummary
    ) {}

    public static final int MAX_FARM_SPAN = 32;
    public static final int DEFAULT_WORK_RADIUS = 8;
    public static final int MIN_WORK_RADIUS = 3;
    public static final int MAX_WORK_RADIUS = 24;
    private static final int[] WORK_RADIUS_PRESETS = {4, 6, 8, 12, 16, 20, 24};

    public record FarmBounds(String worldName, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public boolean contains(int x, int y, int z) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
        public int widthX() { return maxX - minX + 1; }
        public int widthZ() { return maxZ - minZ + 1; }
    }

    private enum BindKind {
        STATION,
        CHEST,
        FARM_CORNER_1,
        FARM_CORNER_2
    }

    private record PendingBind(UUID villagerId, BindKind kind, Material expectedStation, Location firstCorner, long expiresAt) {}

    private enum Phase {
        TO_INTERIOR,
        AT_INTERIOR,
        TO_STATION,
        AT_STATION,
        TO_CHEST,
        AT_CHEST,
        IDLE_WAIT,
        FARM_TO_CROP,
        FARM_TO_BONEMEAL,
        FARM_FETCH_BONEMEAL,
        FARM_FETCH_SEEDS,
        FARM_TO_PLANT,
        FARM_PATROL,
        FARM_DEPOSIT_HARVEST
    }

    private record FarmScanResult(
            Location nearestMature,
            Location nearestEmptyFarmland,
            Location nearestGrowing,
            Material dominantCrop,
            boolean hasAnyFarmBlock
    ) {}

    private static final class WorkerState {
        Phase phase = Phase.TO_INTERIOR;
        Location targetLoc = null;
        Location effectLoc = null;
        long phaseStartedAt = 0L;
        long phaseDurationMs = 0L;
        long lastProgressAt = 0L;
        Location lastProgressLoc = null;
        int interiorVisitsDone = 0;
        List<Location> cachedInterior = Collections.emptyList();
        int cachedInteriorCount = 0;
        int cachedTier = 1;
        boolean cachedRoof = false;
        long lastScanAt = 0L;
        long lastFarmScanAt = 0L;
        boolean lastFarmHasBlocks = false;
        int inWaterSeconds = 0;
        String status = "Готовится к смене";
        int producedToday = 0;
        final List<ItemStack> harvestBasket = new ArrayList<>();
        int bonemealPouch = 0;
        Material seedPouchType = null;
        int seedPouchCount = 0;
        int cropsHarvestedTrip = 0;
        final Map<String, Long> unreachableUntil = new HashMap<>();
        Location lastKnownChestLoc = null;
    }

    private static final Map<String, WorkProfile> PROFILES = buildProfiles();
    private static final Map<Material, String> STATION_TO_PROF = buildStationReverseMap();

    private final KolbidjonPlugin plugin;
    private final SultanateModule sultanate;
    private final NamespacedKey workStationKey;
    private final NamespacedKey workChestKey;
    private final NamespacedKey farmBoundsKey;
    private final NamespacedKey workRadiusKey;
    private final Map<UUID, PendingBind> pendingBinds = new HashMap<>();
    private final Map<UUID, WorkerState> workerStates = new HashMap<>();
    private final Map<String, UUID> workstationClaims = new HashMap<>();
    private final Random random = new Random();
    private BukkitTask workTask;

    public VillagerWorkModule(KolbidjonPlugin plugin, SultanateModule sultanate) {
        this.plugin = plugin;
        this.sultanate = sultanate;
        this.workStationKey = new NamespacedKey(plugin, "villager_workstation");
        this.workChestKey = new NamespacedKey(plugin, "villager_work_chest");
        this.farmBoundsKey = new NamespacedKey(plugin, "villager_farm_bounds");
        this.workRadiusKey = new NamespacedKey(plugin, "villager_work_radius");
    }

    public void start() {
        stop();
        // Tick every 20 ticks (1 second) for smooth active workday behavior
        this.workTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickWorkers, 40L, 20L);
    }

    public void stop() {
        if (workTask != null) {
            workTask.cancel();
            workTask = null;
        }
        // Safely return any held farmer harvest/bonemeal/seeds to loaded chests on shutdown
        for (WorkerState st : workerStates.values()) {
            flushFarmerPouchesToChest(st, st.lastKnownChestLoc);
        }
        pendingBinds.clear();
        workerStates.clear();
    }

    // ==================== Static Pure Helpers (TDD-tested) ====================

    private static Map<String, WorkProfile> buildProfiles() {
        Map<String, WorkProfile> map = new LinkedHashMap<>();

        map.put("LIBRARIAN", new WorkProfile(
                "LIBRARIAN", "Библиотекарь", Material.LECTERN,
                EnumSet.of(Material.BOOKSHELF, Material.CHISELED_BOOKSHELF, Material.LECTERN),
                List.of(
                        new RawOption(Material.SUGAR_CANE, 2, "2 Тростника"),
                        new RawOption(Material.PAPER, 3, "3 Бумаги")
                ),
                Particle.ENCHANT, "ITEM_BOOK_PAGE_TURN", "2 Тростника или 3 Бумаги"
        ));

        map.put("FARMER", new WorkProfile(
                "FARMER", "Фермер", Material.COMPOSTER,
                EnumSet.of(Material.FARMLAND, Material.HAY_BLOCK, Material.COMPOSTER),
                List.of(
                        new RawOption(Material.WHEAT_SEEDS, 2, "2 Семени пшеницы"),
                        new RawOption(Material.BEETROOT_SEEDS, 2, "2 Семени свёклы"),
                        new RawOption(Material.BONE_MEAL, 1, "1 Костная мука")
                ),
                Particle.HAPPY_VILLAGER, "ITEM_CROP_PLANT", "2 Семени или 1 Костная мука"
        ));

        map.put("ARMORER", new WorkProfile(
                "ARMORER", "Бронник", Material.BLAST_FURNACE,
                EnumSet.of(Material.FURNACE, Material.BLAST_FURNACE, Material.ANVIL, Material.CHIPPED_ANVIL, Material.DAMAGED_ANVIL, Material.LAVA_CAULDRON),
                List.of(
                        new RawOption(Material.RAW_IRON, 2, "2 Сырого железа"),
                        new RawOption(Material.IRON_INGOT, 2, "2 Жел. слитка")
                ),
                Particle.FLAME, "BLOCK_ANVIL_USE", "2 Сырого железа или 2 Жел. слитка"
        ));

        map.put("WEAPONSMITH", new WorkProfile(
                "WEAPONSMITH", "Оружейник", Material.GRINDSTONE,
                EnumSet.of(Material.GRINDSTONE, Material.ANVIL, Material.CHIPPED_ANVIL, Material.FURNACE, Material.BLAST_FURNACE),
                List.of(
                        new RawOption(Material.RAW_IRON, 2, "2 Сырого железа"),
                        new RawOption(Material.IRON_INGOT, 2, "2 Жел. слитка")
                ),
                Particle.CRIT, "BLOCK_GRINDSTONE_USE", "2 Сырого железа или 2 Жел. слитка"
        ));

        map.put("TOOLSMITH", new WorkProfile(
                "TOOLSMITH", "Инструментальщик", Material.SMITHING_TABLE,
                EnumSet.of(Material.SMITHING_TABLE, Material.CRAFTING_TABLE, Material.ANVIL, Material.FURNACE),
                List.of(
                        new RawOption(Material.RAW_IRON, 2, "2 Сырого железа"),
                        new RawOption(Material.IRON_INGOT, 2, "2 Жел. слитка")
                ),
                Particle.CRIT, "BLOCK_SMITHING_TABLE_USE", "2 Сырого железа или 2 Жел. слитка"
        ));

        map.put("MASON", new WorkProfile(
                "MASON", "Каменщик", Material.STONECUTTER,
                EnumSet.of(Material.STONECUTTER, Material.STONE_BRICKS, Material.BRICKS, Material.DEEPSLATE_BRICKS, Material.FURNACE),
                List.of(
                        new RawOption(Material.COBBLESTONE, 4, "4 Булыжника"),
                        new RawOption(Material.STONE, 4, "4 Камня"),
                        new RawOption(Material.CLAY_BALL, 4, "4 Глины")
                ),
                Particle.CLOUD, "UI_STONECUTTER_TAKE_RESULT", "4 Булыжника, 4 Камня или 4 Глины"
        ));

        map.put("FLETCHER", new WorkProfile(
                "FLETCHER", "Лучник", Material.FLETCHING_TABLE,
                EnumSet.of(Material.FLETCHING_TABLE, Material.TARGET, Material.CRAFTING_TABLE, Material.BARREL),
                List.of(
                        new RawOption(Material.STICK, 2, "2 Палки"),
                        new RawOption(Material.FLINT, 1, "1 Кремень"),
                        new RawOption(Material.FEATHER, 1, "1 Перо")
                ),
                Particle.CRIT, "ENTITY_ARROW_SHOOT", "2 Палки, 1 Кремень или 1 Перо"
        ));

        map.put("BUTCHER", new WorkProfile(
                "BUTCHER", "Мясник", Material.SMOKER,
                EnumSet.of(Material.SMOKER, Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.BARREL),
                List.of(
                        new RawOption(Material.BEEF, 2, "2 Сырой говядины"),
                        new RawOption(Material.PORKCHOP, 2, "2 Сырой свинины"),
                        new RawOption(Material.CHICKEN, 2, "2 Сырой курицы"),
                        new RawOption(Material.MUTTON, 2, "2 Сырой баранины"),
                        new RawOption(Material.RABBIT, 2, "2 Сырой крольчатины")
                ),
                Particle.SMOKE, "BLOCK_SMOKER_SMOKE", "2 любого сырого мяса"
        ));

        map.put("FISHERMAN", new WorkProfile(
                "FISHERMAN", "Рыбак", Material.BARREL,
                EnumSet.of(
                        Material.WATER, Material.CAMPFIRE, Material.SOUL_CAMPFIRE,
                        Material.LANTERN, Material.SOUL_LANTERN, Material.BARREL,
                        Material.DRIED_KELP_BLOCK, Material.WATER_CAULDRON
                ),
                List.of(
                        new RawOption(Material.STRING, 1, "1 Нить"),
                        new RawOption(Material.STICK, 1, "1 Палка")
                ),
                Particle.SPLASH, "ENTITY_FISHING_BOBBER_SPLASH", "1 Нить или 1 Палка"
        ));

        map.put("SHEPHERD", new WorkProfile(
                "SHEPHERD", "Пастух", Material.LOOM,
                EnumSet.of(Material.LOOM, Material.WHITE_WOOL, Material.LIGHT_GRAY_WOOL, Material.BROWN_WOOL,
                        Material.RED_WOOL, Material.BLUE_WOOL, Material.WHITE_CARPET, Material.HAY_BLOCK),
                List.of(
                        new RawOption(Material.WHEAT, 2, "2 Пшеницы"),
                        new RawOption(Material.STRING, 1, "1 Нить")
                ),
                Particle.CLOUD, "UI_LOOM_TAKE_RESULT", "2 Пшеницы или 1 Нить"
        ));

        map.put("LEATHERWORKER", new WorkProfile(
                "LEATHERWORKER", "Кожевник", Material.CAULDRON,
                EnumSet.of(Material.CAULDRON, Material.WATER_CAULDRON, Material.CRAFTING_TABLE, Material.BARREL),
                List.of(
                        new RawOption(Material.ROTTEN_FLESH, 2, "2 Гнилой плоти"),
                        new RawOption(Material.LEATHER, 2, "2 Кожи")
                ),
                Particle.SPLASH, "ITEM_BUCKET_FILL", "2 Гнилой плоти или 2 Кожи"
        ));

        map.put("CLERIC", new WorkProfile(
                "CLERIC", "Священник", Material.BREWING_STAND,
                EnumSet.of(Material.BREWING_STAND, Material.BOOKSHELF, Material.ENCHANTING_TABLE, Material.CANDLE, Material.WHITE_CANDLE),
                List.of(
                        new RawOption(Material.NETHER_WART, 2, "2 Адского нароста"),
                        new RawOption(Material.REDSTONE, 2, "2 Редстоуна"),
                        new RawOption(Material.LAPIS_LAZULI, 2, "2 Лазурита"),
                        new RawOption(Material.GLOWSTONE_DUST, 2, "2 Светопыли")
                ),
                Particle.WITCH, "BLOCK_BREWING_STAND_BREW", "2 Нароста / Редстоуна / Лазурита / Светопыли"
        ));

        map.put("CARTOGRAPHER", new WorkProfile(
                "CARTOGRAPHER", "Картограф", Material.CARTOGRAPHY_TABLE,
                EnumSet.of(Material.CARTOGRAPHY_TABLE, Material.BOOKSHELF, Material.LANTERN, Material.CRAFTING_TABLE),
                List.of(
                        new RawOption(Material.PAPER, 3, "3 Бумаги"),
                        new RawOption(Material.SUGAR_CANE, 2, "2 Тростника")
                ),
                Particle.ENCHANT, "UI_CARTOGRAPHY_TABLE_TAKE_RESULT", "3 Бумаги или 2 Тростника"
        ));

        return Collections.unmodifiableMap(map);
    }

    private static Map<Material, String> buildStationReverseMap() {
        Map<Material, String> map = new HashMap<>();
        for (WorkProfile p : PROFILES.values()) {
            map.put(p.workstation(), p.professionKey());
        }
        return Collections.unmodifiableMap(map);
    }

    public static WorkProfile profileFor(String professionKey) {
        if (professionKey == null) return null;
        return PROFILES.get(professionKey.trim().toUpperCase(Locale.ROOT));
    }

    public static String professionKeyFromWorkstation(Material mat) {
        if (mat == null) return null;
        if (mat == Material.WATER_CAULDRON || mat == Material.LAVA_CAULDRON || mat == Material.POWDER_SNOW_CAULDRON) {
            return "LEATHERWORKER";
        }
        return STATION_TO_PROF.get(mat);
    }

    public static boolean isWorkstationMaterial(Material mat) {
        return professionKeyFromWorkstation(mat) != null;
    }

    public static boolean isWorkChestMaterial(Material mat) {
        return mat == Material.CHEST || mat == Material.TRAPPED_CHEST || mat == Material.BARREL;
    }

    public static boolean isInteriorBlock(String professionKey, Material mat) {
        WorkProfile p = profileFor(professionKey);
        if (p == null || mat == null) return false;
        if (p.interiorBlocks().contains(mat)) return true;
        if ("SHEPHERD".equals(p.professionKey())) {
            String n = mat.name();
            return n.endsWith("_WOOL") || n.endsWith("_CARPET");
        }
        if ("CLERIC".equals(p.professionKey()) && mat.name().endsWith("_CANDLE")) {
            return true;
        }
        return false;
    }

    public static int workshopTier(int interiorCount, boolean hasRoof) {
        if (!hasRoof || interiorCount < 4) return 1;
        if (interiorCount >= 10) return 3;
        return 2;
    }

    public static int cycleSecondsForTier(int tier) {
        return switch (tier) {
            case 3 -> 26;
            case 2 -> 34;
            default -> 42;
        };
    }

    public static int effectiveCycleSeconds(int tier, int happiness) {
        return effectiveCycleSeconds(tier, happiness, 85);
    }

    public static int effectiveCycleSeconds(int tier, int happiness, int villagerSatiety) {
        int base = cycleSecondsForTier(tier);
        double mult = CityDistrictModule.workshopSpeedMultiplier(happiness);
        if (villagerSatiety < 30) {
            mult *= 1.35;
        }
        return Math.max(12, (int) Math.round(base * mult));
    }

    public static boolean canReceiveHappinessBonusOutput(Material mat, int maxStackSize) {
        return mat != null && maxStackSize > 1;
    }

    public static double librarianEnchantChance(int tier) {
        return switch (tier) {
            case 3 -> 0.25;
            case 2 -> 0.14;
            default -> 0.05;
        };
    }

    public static RawOption findMatchingRaw(String professionKey, Map<Material, Integer> counts) {
        WorkProfile p = profileFor(professionKey);
        if (p == null || counts == null || counts.isEmpty()) return null;
        for (RawOption opt : p.rawOptions()) {
            int have = counts.getOrDefault(opt.material(), 0);
            if (have >= opt.amount()) {
                return opt;
            }
        }
        return null;
    }

    public static boolean isWorkstationClaimedByOther(String locKey, UUID selfId, Map<String, UUID> claims) {
        if (locKey == null || claims == null) return false;
        UUID owner = claims.get(locKey);
        return owner != null && !owner.equals(selfId);
    }

    public static boolean isWorkingTime(long worldTime, boolean storming) {
        if (storming) return false;
        long t = worldTime % 24000L;
        return t >= 0L && t < 12000L;
    }

    public static String serializeBlockLoc(String worldName, int x, int y, int z) {
        return worldName + "," + x + "," + y + "," + z;
    }

    public static String[] parseBlockLoc(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String[] parts = raw.split(",");
        if (parts.length != 4) return null;
        try {
            Integer.parseInt(parts[1]);
            Integer.parseInt(parts[2]);
            Integer.parseInt(parts[3]);
            return parts;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static boolean isHoeMaterial(Material mat) {
        return mat != null && mat.name().endsWith("_HOE");
    }

    public static FarmBounds createFarmBounds(String worldName, int x1, int y1, int z1, int x2, int y2, int z2) {
        if (worldName == null || worldName.isBlank()) return null;
        int minX = Math.min(x1, x2);
        int maxX = Math.max(x1, x2);
        int minZ = Math.min(z1, z2);
        int maxZ = Math.max(z1, z2);
        if ((maxX - minX + 1) > MAX_FARM_SPAN || (maxZ - minZ + 1) > MAX_FARM_SPAN) {
            return null;
        }
        int minY = Math.min(y1, y2) - 1;
        int maxY = Math.max(y1, y2) + 2;
        return new FarmBounds(worldName, minX, minY, minZ, maxX, maxY, maxZ);
    }

    public static String serializeFarmBounds(FarmBounds b) {
        if (b == null) return "";
        return b.worldName() + "," + b.minX() + "," + b.minY() + "," + b.minZ()
                + "," + b.maxX() + "," + b.maxY() + "," + b.maxZ();
    }

    public static FarmBounds parseFarmBounds(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String[] p = raw.split(",");
        if (p.length != 7) return null;
        try {
            return new FarmBounds(
                    p[0],
                    Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]),
                    Integer.parseInt(p[4]), Integer.parseInt(p[5]), Integer.parseInt(p[6])
            );
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static boolean isHarvestableCrop(Material mat) {
        if (mat == null) return false;
        return mat == Material.WHEAT || mat == Material.CARROTS
                || mat == Material.POTATOES || mat == Material.BEETROOTS;
    }

    public static int bonemealNextAge(int currentAge, int maxAge, int boost) {
        if (maxAge <= 0) return 0;
        return Math.min(maxAge, Math.max(0, currentAge) + Math.max(1, boost));
    }

    public static int harvestPrimaryAmount(Material crop, int tier) {
        if (crop == null) return 1;
        int bonus = tier >= 3 ? 1 : 0;
        return switch (crop) {
            case WHEAT -> 1 + bonus;
            case CARROTS, POTATOES -> 2 + bonus;
            case BEETROOTS -> 1 + bonus;
            default -> 1;
        };
    }

    public static int clampWorkRadius(int raw) {
        return Math.max(MIN_WORK_RADIUS, Math.min(MAX_WORK_RADIUS, raw));
    }

    public static int nextWorkRadiusPreset(int current) {
        for (int preset : WORK_RADIUS_PRESETS) {
            if (preset > current) {
                return preset;
            }
        }
        return WORK_RADIUS_PRESETS[0];
    }

    public static boolean shouldBarrelBindStation(boolean sneaking) {
        return !sneaking;
    }

    public static boolean canStationActAsFallbackChest(String profKey, Material stationMat) {
        return "FISHERMAN".equalsIgnoreCase(profKey) && stationMat == Material.BARREL;
    }

    public static boolean isHazardousWalkBlock(Material mat) {
        if (mat == null) return false;
        return switch (mat) {
            case WATER, LAVA, CAMPFIRE, SOUL_CAMPFIRE, LAVA_CAULDRON,
                    MAGMA_BLOCK, FIRE, SOUL_FIRE, CACTUS, SWEET_BERRY_BUSH, POWDER_SNOW -> true;
            default -> false;
        };
    }

    public static boolean isSafeStandSpot(Material floorMat, boolean floorSolid,
                                          Material feetMat, boolean feetPassable,
                                          Material headMat, boolean headPassable) {
        if (floorMat == null || !floorSolid || isHazardousWalkBlock(floorMat)) return false;
        if (feetMat != null && (!feetPassable || isHazardousWalkBlock(feetMat))) return false;
        if (headMat != null && (!headPassable || isHazardousWalkBlock(headMat))) return false;
        return true;
    }

    public static boolean isWithinReach(double ax, double ay, double az,
                                        double bx, double by, double bz,
                                        double maxHoriz, double maxVert) {
        double dx = ax - bx;
        double dz = az - bz;
        return (dx * dx + dz * dz) <= maxHoriz * maxHoriz && Math.abs(ay - by) <= maxVert;
    }

    public static boolean shouldResetDailyProduction(long worldTime) {
        long t = Math.floorMod(worldTime, 24000L);
        return t >= 12000L;
    }

    public static boolean matchesExpectedStation(Material expected, Material clicked) {
        if (expected == null) return true;
        String expProf = professionKeyFromWorkstation(expected);
        String clkProf = professionKeyFromWorkstation(clicked);
        return expProf != null && expProf.equals(clkProf);
    }

    public static Material cropBlockForSeed(Material seed) {
        if (seed == null) return null;
        return switch (seed) {
            case WHEAT_SEEDS -> Material.WHEAT;
            case BEETROOT_SEEDS -> Material.BEETROOTS;
            case CARROT -> Material.CARROTS;
            case POTATO -> Material.POTATOES;
            default -> null;
        };
    }

    public static Material seedForCropBlock(Material crop) {
        if (crop == null) return null;
        return switch (crop) {
            case WHEAT -> Material.WHEAT_SEEDS;
            case BEETROOTS -> Material.BEETROOT_SEEDS;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            default -> null;
        };
    }

    public static Material pickBestSeedFromChest(Map<Material, Integer> counts, Material dominantCrop) {
        if (counts == null || counts.isEmpty()) return null;
        if (dominantCrop != null) {
            Material domSeed = seedForCropBlock(dominantCrop);
            if (domSeed != null && counts.getOrDefault(domSeed, 0) > 0) {
                return domSeed;
            }
        }
        Material[] order = {Material.WHEAT_SEEDS, Material.BEETROOT_SEEDS, Material.CARROT, Material.POTATO};
        for (Material candidate : order) {
            if (counts.getOrDefault(candidate, 0) > 0) {
                return candidate;
            }
        }
        return null;
    }

    public static boolean shouldUseRealFarmMode(boolean hasCustomBounds, boolean hasFarmBlocksInBounds) {
        return hasCustomBounds || hasFarmBlocksInBounds;
    }

    public static boolean isMoveStuck(long elapsedMs, long stuckMs) {
        return stuckMs >= 4500L || elapsedMs >= 18_000L;
    }

    public static boolean canReachAcrossGapWhenStuck(double distSq) {
        return distSq <= 1.85 * 1.85;
    }

    public static boolean isBlockingBarrier(Material mat, boolean solid, boolean passable, boolean isOpenDoorOrGate) {
        if (mat == null || mat == Material.AIR || mat == Material.CAVE_AIR || mat == Material.VOID_AIR) return false;
        if (isOpenDoorOrGate) return false;
        if (passable) return false;
        if (solid) return true;
        String name = mat.name();
        return name.contains("GLASS") || name.contains("PANE") || name.equals("IRON_BARS")
                || name.endsWith("_WALL") || name.endsWith("_FENCE")
                || name.endsWith("_DOOR") || name.endsWith("_FENCE_GATE");
    }

    public static boolean canInteractWithBlock(double distHoriz, double distVert,
                                               double maxHoriz, double maxVert,
                                               boolean clearLine) {
        return clearLine && distHoriz <= maxHoriz && distVert <= maxVert;
    }

    public static String formatBedCardLine(boolean hasBoundBed, String coords, boolean hasVanillaBed) {
        if (hasBoundBed && coords != null && !coords.isBlank()) {
            return "§aесть §7(" + coords + ")";
        }
        if (hasVanillaBed && coords != null && !coords.isBlank()) {
            return "§aесть §7(" + coords + ", авто)";
        }
        return "§cнет §7(ПКМ кроватью по жителю → по кровати)";
    }

    // ==================== Interaction: Binding Station, Chest & Inspect ====================

    private boolean canManageCityWorkers(Player p, String cityId) {
        if (p == null || cityId == null) return false;
        if (sultanate == null || !sultanate.isTerritoryProtectionEnabled()) return true;
        if (p.isOp() || p.hasPermission("kolbidjon.city.admin") || p.hasPermission("kolbidjon.admin")) return true;
        return sultanate.isCityMember(cityId, p.getUniqueId()) || sultanate.canCommandCity(p, cityId);
    }

    private boolean isBoundFarmer(Villager v) {
        if (v == null) return false;
        String stationRaw = v.getPersistentDataContainer().get(workStationKey, PersistentDataType.STRING);
        if (stationRaw == null) return false;
        if ("FARMER".equals(getVillagerProfKey(v))) return true;
        Location loc = resolveLoadedLocation(stationRaw);
        return loc != null && loc.getBlock().getType() == Material.COMPOSTER;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVillagerCropGrief(EntityChangeBlockEvent event) {
        if (!(event.getEntity() instanceof Villager v)) return;
        if (!isBoundFarmer(v)) return;
        if (isHarvestableCrop(event.getBlock().getType()) || isHarvestableCrop(event.getTo())) {
            // Prevent vanilla HarvestFarmland AI from stealing crops into hidden villager inventory
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onVillagerInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof Villager v)) return;
        if (sultanate == null || sultanate.isSpecialNpc(v)) return;
        if (plugin.getSiliconValleyModule() != null && plugin.getSiliconValleyModule().isSiliconWorker(v)) return;

        Player p = event.getPlayer();
        String cityId = sultanate.findCityNear(v.getLocation());
        ItemStack inHand = p.getInventory().getItemInMainHand();
        Material handType = inHand != null ? inHand.getType() : Material.AIR;

        boolean holdingChest = handType == Material.CHEST || handType == Material.TRAPPED_CHEST;
        boolean holdingBarrel = handType == Material.BARREL;
        boolean holdingStation = isWorkstationMaterial(handType) && !holdingBarrel;
        boolean holdingHoe = isHoeMaterial(handType);
        boolean holdingStick = handType == Material.STICK;

        // Stick on any city villager -> adjust custom workshop/room radius (4..24 blocks)
        if (holdingStick && cityId != null) {
            if (!canManageCityWorkers(p, cityId)) {
                event.setCancelled(true);
                p.sendMessage("§cНастраивать радиус мастерской могут только участники этого города.");
                return;
            }
            event.setCancelled(true);
            String vName = getVillagerDisplayName(v);
            int nextRadius;
            if (p.isSneaking()) {
                v.getPersistentDataContainer().remove(workRadiusKey);
                nextRadius = DEFAULT_WORK_RADIUS;
                p.playSound(v.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 0.9f);
                p.sendMessage("§e[Мастерская] §fРадиус помещения для §e" + vName + " §fсброшен на стандартный: §b" + nextRadius + " бл.");
            } else {
                int current = getWorkRadius(v);
                nextRadius = nextWorkRadiusPreset(current);
                v.getPersistentDataContainer().set(workRadiusKey, PersistentDataType.INTEGER, nextRadius);
                p.playSound(v.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.15f);
                p.sendMessage("§a[Мастерская] §fРадиус помещения для §e" + vName + "§f: §b±" + nextRadius + " бл. §7(Shift+ПКМ палкой — сброс на 8)");
            }
            WorkerState st = workerStates.get(v.getUniqueId());
            if (st != null) {
                st.lastScanAt = 0L; // Force immediate workshop rescan with new radius
            }
            Location centerLoc = resolveLoadedLocation(v.getPersistentDataContainer().get(workStationKey, PersistentDataType.STRING));
            if (centerLoc == null) centerLoc = v.getLocation();
            showWorkRadiusParticles(p, centerLoc, nextRadius);
            return;
        }

        // Hoe on Farmer -> set or reset custom farm boundaries
        if (holdingHoe && cityId != null && ("FARMER".equals(getVillagerProfKey(v)) || isBoundFarmer(v))) {
            if (!canManageCityWorkers(p, cityId)) {
                event.setCancelled(true);
                p.sendMessage("§cРазмечать границы фермы могут только участники этого города.");
                return;
            }
            event.setCancelled(true);
            String vName = getVillagerDisplayName(v);
            if (p.isSneaking()) {
                v.getPersistentDataContainer().remove(farmBoundsKey);
                WorkerState st = workerStates.get(v.getUniqueId());
                if (st != null) {
                    st.lastFarmScanAt = 0L;
                    st.unreachableUntil.clear();
                }
                p.playSound(v.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 0.9f);
                p.sendMessage("§e[Ферма] §fГраницы фермы для §e" + vName + " §fсброшены (теперь стандартные ±10 бл. вокруг Компостницы).");
            } else {
                pendingBinds.put(p.getUniqueId(), new PendingBind(
                        v.getUniqueId(), BindKind.FARM_CORNER_1, null, null, System.currentTimeMillis() + 45_000L));
                p.playSound(v.getLocation(), Sound.ITEM_HOE_TILL, 0.9f, 1.15f);
                p.sendMessage("§a[Ферма] §fРазметка поля для §e" + vName + "§f!");
                p.sendMessage("§7Нажмите §eПКМ по 1-му углу фермы §7(макс. 32×32 бл., §fShift+ПКМ мотыгой по фермеру §7— сброс).");
            }
            return;
        }

        // Barrel disambiguation: plain RMB = Fisherman station (works for ANY villager!); Shift+RMB = chest/storage
        if (holdingBarrel) {
            if (shouldBarrelBindStation(p.isSneaking())) {
                holdingStation = true;
            } else {
                holdingChest = true;
            }
        }

        if (holdingStation || holdingChest) {
            if (cityId == null) {
                return;
            }
            if (!canManageCityWorkers(p, cityId)) {
                event.setCancelled(true);
                p.sendMessage("§cПривязывать рабочих жителей могут только участники этого города.");
                return;
            }
            event.setCancelled(true);
            sultanate.ensureCitizenIdentity(v, cityId);
            String vName = getVillagerDisplayName(v);

            if (holdingStation) {
                pendingBinds.put(p.getUniqueId(), new PendingBind(
                        v.getUniqueId(), BindKind.STATION, handType, null, System.currentTimeMillis() + 30_000L));
                p.playSound(v.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
                String targetProf = professionKeyFromWorkstation(handType);
                WorkProfile prof = profileFor(targetProf);
                p.sendMessage("§a[Работа] §fВыбран §e" + vName + " §7(" + (prof != null ? prof.russianName() : targetProf)
                        + ")§f! Нажмите §eПКМ по нужному станку в здании §f(30 сек).");
                if (holdingBarrel) {
                    p.sendMessage("§7(Чтобы привязать бочку именно как склад — используй §fShift+ПКМ бочкой §7или §fПКМ сундуком§7.)");
                }
            } else {
                pendingBinds.put(p.getUniqueId(), new PendingBind(
                        v.getUniqueId(), BindKind.CHEST, null, null, System.currentTimeMillis() + 30_000L));
                p.playSound(v.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.15f);
                p.sendMessage("§a[Склад] §fВыбран §e" + vName + "§f! Нажмите §eПКМ по рабочему сундуку или бочке §f(30 сек).");
            }
            return;
        }

        // Shift + ПКМ пустой рукой: показать полную рабочую карточку жителя
        if (p.isSneaking() && handType == Material.AIR && cityId != null && canManageCityWorkers(p, cityId)) {
            event.setCancelled(true);
            sendWorkCard(p, v);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBindBlockClick(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;

        Player p = event.getPlayer();
        PendingBind bind = pendingBinds.get(p.getUniqueId());
        if (bind == null) return;
        if (System.currentTimeMillis() > bind.expiresAt()) {
            pendingBinds.remove(p.getUniqueId());
            return;
        }

        Block block = event.getClickedBlock();
        Material clickedType = block.getType();

        if (bind.kind() == BindKind.STATION) {
            String clickedProf = professionKeyFromWorkstation(clickedType);
            if (clickedProf == null) return;
            if (!matchesExpectedStation(bind.expectedStation(), clickedType)) {
                event.setCancelled(true);
                WorkProfile expectedProf = profileFor(professionKeyFromWorkstation(bind.expectedStation()));
                p.sendMessage("§e[Работа] §fВы выбрали станок для §e"
                        + (expectedProf != null ? expectedProf.russianName() : bind.expectedStation().name())
                        + "§f — нажмите ПКМ именно по этому станку.");
                p.playSound(block.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
                return;
            }
            event.setCancelled(true);
            pendingBinds.remove(p.getUniqueId());

            Entity ent = Bukkit.getEntity(bind.villagerId());
            if (!(ent instanceof Villager v) || !v.isValid()) {
                p.sendMessage("§cЖитель не найден (возможно, он слишком далеко или погиб).");
                return;
            }

            String locKey = serializeBlockLoc(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
            // Check if already claimed by another living villager whose PDC still points here
            if (isWorkstationClaimedByOther(locKey, v.getUniqueId(), workstationClaims)) {
                UUID otherId = workstationClaims.get(locKey);
                Entity other = otherId != null ? Bukkit.getEntity(otherId) : null;
                if (other instanceof Villager ov && ov.isValid()
                        && locKey.equals(ov.getPersistentDataContainer().get(workStationKey, PersistentDataType.STRING))) {
                    p.sendMessage("§cЭтот станок уже занят жителем §e" + getVillagerDisplayName(ov)
                            + "§c! Поставь второй станок для второго работника.");
                    p.playSound(block.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.9f, 1.0f);
                    return;
                }
                workstationClaims.remove(locKey);
            }

            // Release old station claim if any
            String oldStation = v.getPersistentDataContainer().get(workStationKey, PersistentDataType.STRING);
            if (oldStation != null && v.getUniqueId().equals(workstationClaims.get(oldStation))) {
                workstationClaims.remove(oldStation);
            }

            v.getPersistentDataContainer().set(workStationKey, PersistentDataType.STRING, locKey);
            workstationClaims.put(locKey, v.getUniqueId());

            // Sync villager profession, vanilla JOB_SITE memory, and overhead city nametag
            Villager.Profession bukkitProf = resolveBukkitProfession(clickedProf);
            if (bukkitProf != null) {
                v.setProfession(bukkitProf);
                if (v.getVillagerLevel() < 1) {
                    v.setVillagerLevel(1);
                }
                if (v.getVillagerExperience() <= 0) {
                    v.setVillagerExperience(1);
                }
            }
            try {
                v.setMemory(MemoryKey.JOB_SITE, block.getLocation());
            } catch (Throwable ignored) {
            }
            if (sultanate != null) {
                sultanate.syncCitizenProfessionLabel(v);
            }

            WorkProfile profile = profileFor(clickedProf);
            WorkerState st = workerStates.computeIfAbsent(v.getUniqueId(), k -> new WorkerState());
            st.lastScanAt = 0L; // Force rescan of workshop interior
            st.lastFarmScanAt = 0L;
            st.unreachableUntil.clear();
            st.phase = Phase.TO_INTERIOR;
            st.targetLoc = null;
            st.effectLoc = null;

            Location fx = block.getLocation().add(0.5, 1.0, 0.5);
            block.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, fx, 14, 0.4, 0.3, 0.4, 0.02);
            p.playSound(fx, Sound.ENTITY_VILLAGER_YES, 1.0f, 1.15f);
            p.sendMessage("§a✔ Житель §e" + getVillagerDisplayName(v) + " §aпривязан к станку §e"
                    + (profile != null ? profile.russianName() : clickedProf) + " §7("
                    + block.getX() + ", " + block.getY() + ", " + block.getZ() + ")§a!");
            if (!v.getPersistentDataContainer().has(workChestKey, PersistentDataType.STRING)) {
                if (canStationActAsFallbackChest(clickedProf, clickedType)) {
                    p.sendMessage("§7Бочка Рыбака уже работает и как склад! Клади туда §e1 Нить или 1 Палку§7 (или привяжи отдельный сундук: §fПКМ сундуком / Shift+ПКМ бочкой§7).");
                } else {
                    p.sendMessage("§7Теперь привяжи ему рабочий сундук: §fПКМ сундуком по жителю → ПКМ по сундуку§7.");
                }
            }
        } else if (bind.kind() == BindKind.CHEST) {
            if (!isWorkChestMaterial(clickedType)) return;
            event.setCancelled(true);
            pendingBinds.remove(p.getUniqueId());

            Entity ent = Bukkit.getEntity(bind.villagerId());
            if (!(ent instanceof Villager v) || !v.isValid()) {
                p.sendMessage("§cЖитель не найден (возможно, он слишком далеко или погиб).");
                return;
            }

            String locKey = serializeBlockLoc(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
            v.getPersistentDataContainer().set(workChestKey, PersistentDataType.STRING, locKey);

            Location fx = block.getLocation().add(0.5, 1.0, 0.5);
            block.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, fx, 14, 0.4, 0.3, 0.4, 0.02);
            p.playSound(fx, Sound.BLOCK_CHEST_CLOSE, 0.9f, 1.15f);

            WorkProfile profile = profileFor(getVillagerProfKey(v));
            p.sendMessage("§a✔ Рабочий сундук для §e" + getVillagerDisplayName(v) + " §aпривязан §7("
                    + block.getX() + ", " + block.getY() + ", " + block.getZ() + ")§a!");
            if (profile != null) {
                if ("FARMER".equals(profile.professionKey())) {
                    p.sendMessage("§7Клади туда §eКостную муку §7(для ускорения роста) и §eСемена §7(для засадки пустой пашни) — урожай Фермер сложит сюда же.");
                } else {
                    p.sendMessage("§7Клади в этот сундук сырьё (§e" + profile.rawSummary() + "§7) — житель будет пахать весь день и складывать туда продукцию.");
                }
            }
        } else if (bind.kind() == BindKind.FARM_CORNER_1) {
            event.setCancelled(true);
            Location c1 = block.getLocation();
            pendingBinds.put(p.getUniqueId(), new PendingBind(
                    bind.villagerId(), BindKind.FARM_CORNER_2, null, c1, System.currentTimeMillis() + 45_000L));
            p.playSound(c1, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.25f);
            block.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, c1.clone().add(0.5, 1.1, 0.5), 12, 0.3, 0.3, 0.3, 0.02);
            p.sendMessage("§a[Ферма] §fУгол 1 отмечен §7(" + c1.getBlockX() + ", " + c1.getBlockY() + ", " + c1.getBlockZ()
                    + ")§f! Теперь нажмите §eПКМ по 2-му противоположному углу фермы§f.");
        } else if (bind.kind() == BindKind.FARM_CORNER_2) {
            event.setCancelled(true);
            pendingBinds.remove(p.getUniqueId());
            Location c1 = bind.firstCorner();
            Location c2 = block.getLocation();
            if (c1 == null || c1.getWorld() == null || !c1.getWorld().equals(c2.getWorld())) {
                p.sendMessage("§cУглы фермы должны быть в одном мире!");
                return;
            }
            Entity ent = Bukkit.getEntity(bind.villagerId());
            if (!(ent instanceof Villager v) || !v.isValid()) {
                p.sendMessage("§cФермер не найден.");
                return;
            }
            FarmBounds bounds = createFarmBounds(c1.getWorld().getName(),
                    c1.getBlockX(), c1.getBlockY(), c1.getBlockZ(),
                    c2.getBlockX(), c2.getBlockY(), c2.getBlockZ());
            if (bounds == null) {
                p.sendMessage("§cСлишком большая ферма! Максимум §e" + MAX_FARM_SPAN + "×" + MAX_FARM_SPAN + " блоков§c.");
                p.playSound(c2, Sound.ENTITY_VILLAGER_NO, 0.9f, 1.0f);
                return;
            }
            v.getPersistentDataContainer().set(farmBoundsKey, PersistentDataType.STRING, serializeFarmBounds(bounds));
            WorkerState st = workerStates.get(v.getUniqueId());
            if (st != null) {
                st.lastFarmScanAt = 0L;
                st.unreachableUntil.clear();
            }
            p.playSound(c2, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.25f);
            showFarmBoundsParticles(p, bounds);
            p.sendMessage("§a✔ Границы фермы для §e" + getVillagerDisplayName(v) + " §aзаданы: §f"
                    + bounds.widthX() + "×" + bounds.widthZ() + " бл. §7(["
                    + bounds.minX() + "," + bounds.minZ() + "] → [" + bounds.maxX() + "," + bounds.maxZ() + "])§a!");
            p.sendMessage("§7Фермер будет собирать, пересаживать и засаживать пустую пашню семенами из сундука, удобрять §fКостной мукой §7и складывать урожай в сундук.");
        }
    }

    public void sendWorkCard(Player p, Villager v) {
        String name = getVillagerDisplayName(v);
        String profKey = getVillagerProfKey(v);
        WorkProfile profile = profileFor(profKey);
        String stationRaw = v.getPersistentDataContainer().get(workStationKey, PersistentDataType.STRING);
        String chestRaw = v.getPersistentDataContainer().get(workChestKey, PersistentDataType.STRING);
        WorkerState st = workerStates.get(v.getUniqueId());
        Location stationPreview = resolveLoadedLocation(stationRaw);

        String chestLine;
        if (chestRaw != null) {
            chestLine = "§a" + formatCoords(chestRaw);
        } else if (stationPreview != null && canStationActAsFallbackChest(profKey, stationPreview.getBlock().getType())) {
            chestLine = "§a" + formatCoords(stationRaw) + " §7(бочка-станок; Shift+ПКМ бочкой — отдельный)";
        } else {
            chestLine = "§cне привязан §7(ПКМ сундуком по жителю)";
        }

        p.sendMessage("§8§m----------------------------------------");
        p.sendMessage("§6§lРабочая карточка: §e" + name + " §7(" + (profile != null ? profile.russianName() : "Без профессии") + ")");
        p.sendMessage("§7• Станок: " + (stationRaw != null ? "§a" + formatCoords(stationRaw) : "§cне привязан §7(ПКМ станком по жителю)"));
        p.sendMessage("§7• Рабочий сундук: " + chestLine);
        p.sendMessage("§7• Кровать: " + buildBedCardLine(v));
        if (sultanate != null) {
            int sat = sultanate.getVillagerSatiety(v);
            String satColor = sat >= 60 ? "§a" : (sat >= 30 ? "§e" : "§c");
            p.sendMessage("§7• Сытость: " + satColor + sat + "%" + (sat < 30 ? " §c(голоден: работа замедлена!)" : ""));
        }
        if (profile != null) {
            if ("FARMER".equals(profKey)) {
                p.sendMessage("§7• Полевые припасы (в сундук): §fКостная мука (удобрение) и Семена (засадка пашни)");
            } else {
                p.sendMessage("§7• Сырьё (класть в сундук): §f" + profile.rawSummary());
            }
        }
        int workRad = getWorkRadius(v);
        p.sendMessage("§7• Радиус помещения: §b±" + workRad + " бл. §8(ПКМ палкой по жителю — изменить)");
        if (stationPreview != null && !"FARMER".equals(profKey)) {
            showWorkRadiusParticles(p, stationPreview, workRad);
        }
        if ("FARMER".equals(profKey)) {
            FarmBounds fb = parseFarmBounds(v.getPersistentDataContainer().get(farmBoundsKey, PersistentDataType.STRING));
            if (fb != null) {
                p.sendMessage("§7• Границы фермы: §a" + fb.widthX() + "×" + fb.widthZ() + " бл. §7([" + fb.minX() + "," + fb.minZ() + "] → [" + fb.maxX() + "," + fb.maxZ() + "])");
                showFarmBoundsParticles(p, fb);
            } else {
                p.sendMessage("§7• Границы фермы: §f±10 бл. вокруг Компостницы §8(ПКМ мотыгой по фермеру — задать свои)");
            }
            p.sendMessage("§7• Полевые работы: §aсобирает, пересаживает, сажает пустую пашню и удобряет Костной мукой");
        }
        if (st != null && stationRaw != null) {
            int interiorDisp = Math.max(st.cachedInteriorCount, st.cachedInterior.size());
            p.sendMessage("§7• Мастерская: §bУр. " + st.cachedTier + " §7(интерьер: " + interiorDisp
                    + " бл., крыша: " + (st.cachedRoof ? "§aда" : "§cнет") + "§7)");
            p.sendMessage("§7• Статус: §f" + st.status + " §7| Сделано сегодня: §a" + st.producedToday);
        }
        p.sendMessage("§8§m----------------------------------------");
    }

    // ==================== Active Workday Loop ====================

    private void tickWorkers() {
        if (sultanate == null) return;
        long now = System.currentTimeMillis();
        Set<UUID> tickedThisPass = new HashSet<>();

        for (String cityId : sultanate.getAllCityIds()) {
            Location center = sultanate.getCityCenter(cityId);
            if (center == null || center.getWorld() == null) continue;
            World world = center.getWorld();

            boolean playerNear = false;
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.getWorld().equals(world)
                        && (online.getLocation().distanceSquared(center) < 180 * 180
                        || sultanate.isInCityTerritory(cityId, online.getLocation()))) {
                    playerNear = true;
                    break;
                }
            }
            if (!playerNear) continue;

            boolean workingHours = isWorkingTime(world.getTime(), world.isThundering());
            boolean isNight = shouldResetDailyProduction(world.getTime());
            boolean raidActive = sultanate.isRaidActive(cityId);
            CityDistrictModule distMod = plugin.getCityDistrictModule();
            int cityHappiness = distMod != null ? distMod.getCityHappiness(cityId) : 50;

            List<Villager> cityVillagers = collectCityVillagers(cityId, center, tickedThisPass);
            for (Villager v : cityVillagers) {
                if (sultanate.isSpecialNpc(v) || v.isLeashed()) continue;

                PersistentDataContainer pdc = v.getPersistentDataContainer();
                String stationRaw = pdc.get(workStationKey, PersistentDataType.STRING);
                String chestRaw = pdc.get(workChestKey, PersistentDataType.STRING);
                if (stationRaw == null) continue;

                // Keep claim registry fresh across restarts
                workstationClaims.putIfAbsent(stationRaw, v.getUniqueId());

                WorkerState st = workerStates.computeIfAbsent(v.getUniqueId(), k -> new WorkerState());

                Location stationLoc = resolveLoadedLocation(stationRaw);
                Location chestLoc = chestRaw != null ? resolveLoadedLocation(chestRaw) : null;
                if (stationLoc != null) {
                    String resolvedProf = professionKeyFromWorkstation(stationLoc.getBlock().getType());
                    if (chestLoc == null && canStationActAsFallbackChest(resolvedProf, stationLoc.getBlock().getType())
                            && stationLoc.getBlock().getState() instanceof Container) {
                        chestLoc = stationLoc;
                    }
                }
                if (chestLoc != null) {
                    st.lastKnownChestLoc = chestLoc;
                }

                if (raidActive) {
                    st.status = "§cПрячется от штурма!";
                    st.targetLoc = null;
                    st.effectLoc = null;
                    flushFarmerPouchesToChest(st, chestLoc != null ? chestLoc : st.lastKnownChestLoc);
                    continue;
                }

                if (!workingHours) {
                    st.status = world.isThundering() ? "Пережидает грозу" : "Отдыхает (ночь)";
                    if (isNight) {
                        st.producedToday = 0;
                    }
                    // Safely flush farmer harvest/pouches on dusk/storm so nothing is lost
                    flushFarmerPouchesToChest(st, chestLoc != null ? chestLoc : st.lastKnownChestLoc);
                    continue;
                }

                if (stationLoc == null) continue;

                String profKey = professionKeyFromWorkstation(stationLoc.getBlock().getType());
                if (profKey == null) {
                    st.status = "§cСтанок сломан!";
                    continue;
                }
                WorkProfile profile = profileFor(profKey);
                if (profile == null) continue;

                // Keep villager profession & vanilla JOB_SITE synced with bound workstation
                if (!profKey.equals(getVillagerProfKey(v))) {
                    Villager.Profession bukkitProf = resolveBukkitProfession(profKey);
                    if (bukkitProf != null) {
                        v.setProfession(bukkitProf);
                        if (v.getVillagerExperience() <= 0) v.setVillagerExperience(1);
                        sultanate.syncCitizenProfessionLabel(v);
                    }
                }

                // Water rescue guard: if a Fisherman (or any worker) falls into water, guide/lift back to dry dock!
                if (v.isInWater()) {
                    st.inWaterSeconds++;
                    Location dryHome = resolveSafeApproach(stationLoc, v.getLocation());
                    if (dryHome != null) {
                        moveVillagerTo(v, dryHome, 0.95);
                        if (st.inWaterSeconds >= 5) {
                            v.teleport(dryHome.clone().add(0.5, 0.1, 0.5));
                            v.getPathfinder().stopPathfinding();
                            st.inWaterSeconds = 0;
                        }
                    }
                    continue;
                } else {
                    st.inWaterSeconds = 0;
                }

                if (chestLoc == null || !(chestLoc.getBlock().getState() instanceof Container)) {
                    st.status = "§eНет рабочего сундука";
                    continue;
                }

                // Periodically scan workshop interior (every 90s)
                if (now - st.lastScanAt >= 90_000L || st.lastScanAt == 0L) {
                    scanWorkshop(stationLoc, profKey, getWorkRadius(v), st);
                    st.lastScanAt = now;
                }

                if ("FARMER".equals(profKey) && stepFarmerRealWork(v, stationLoc, chestLoc, st, now, cityHappiness)) {
                    continue;
                }

                int villagerSatiety = sultanate.getVillagerSatiety(v);
                stepWorkerStateMachine(v, profile, stationLoc, chestLoc, st, now, cityHappiness, villagerSatiety);
            }
        }
    }

    private List<Villager> collectCityVillagers(String cityId, Location center, Set<UUID> seen) {
        List<Villager> out = new ArrayList<>();
        Set<String> chunks = sultanate.getCityChunks(cityId);
        if (chunks != null && !chunks.isEmpty()) {
            for (String raw : chunks) {
                String[] parts = raw.split(":");
                if (parts.length != 3) continue;
                World cw = Bukkit.getWorld(parts[0]);
                if (cw == null) continue;
                try {
                    int cx = Integer.parseInt(parts[1]);
                    int cz = Integer.parseInt(parts[2]);
                    if (!cw.isChunkLoaded(cx, cz)) continue;
                    for (Entity ent : cw.getChunkAt(cx, cz).getEntities()) {
                        if (ent instanceof Villager v
                                && sultanate.isEligibleCityVillager(v, cityId)
                                && seen.add(v.getUniqueId())) {
                            out.add(v);
                        }
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            return out;
        }
        World world = center != null ? center.getWorld() : null;
        if (world == null) return out;
        for (Entity ent : world.getNearbyEntities(center, 128, 80, 128, e -> e instanceof Villager)) {
            if (ent instanceof Villager v
                    && sultanate.isEligibleCityVillager(v, cityId)
                    && seen.add(v.getUniqueId())) {
                out.add(v);
            }
        }
        return out;
    }

    private void scanWorkshop(Location stationLoc, String profKey, int radius, WorkerState st) {
        World w = stationLoc.getWorld();
        if (w == null) return;
        int sx = stationLoc.getBlockX();
        int sy = stationLoc.getBlockY();
        int sz = stationLoc.getBlockZ();

        boolean isFisherman = "FISHERMAN".equals(profKey);
        int minDy = isFisherman ? -3 : -2;
        int maxDy = 3;

        List<Location> found = new ArrayList<>();
        Set<Long> countedWaterCols = isFisherman ? new HashSet<>() : null;
        int interiorCount = 0;
        int waterTierPoints = 0;
        int r = clampWorkRadius(radius);

        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int bx = sx + dx;
                int bz = sz + dz;
                if (!w.isChunkLoaded(bx >> 4, bz >> 4)) continue;
                for (int dy = maxDy; dy >= minDy; dy--) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    int by = sy + dy;
                    if (by < w.getMinHeight() || by >= w.getMaxHeight()) continue;
                    Block b = w.getBlockAt(bx, by, bz);
                    Material mat = b.getType();

                    boolean isWaterSpot = false;
                    if (isFisherman) {
                        if (mat == Material.WATER) {
                            isWaterSpot = true;
                        } else if ((mat == Material.ICE || mat == Material.FROSTED_ICE)
                                && by - 1 >= w.getMinHeight()
                                && w.getBlockAt(bx, by - 1, bz).getType() == Material.WATER) {
                            // WinterWorld frozen river/lake surface counts as a fishing spot!
                            isWaterSpot = true;
                        }
                    }

                    if (isWaterSpot) {
                        long colKey = (((long) bx) << 32) ^ (bz & 0xffffffffL);
                        if (!countedWaterCols.add(colKey)) continue;
                        if (waterTierPoints < 8) {
                            waterTierPoints++;
                            interiorCount++;
                        }
                        // Only add water spots that have a safe dry dock/shore spot adjacent to fish from!
                        if (found.size() < 48 && resolveSafeApproach(b.getLocation(), stationLoc) != null) {
                            found.add(b.getLocation());
                        }
                        continue;
                    }

                    if (isInteriorBlock(profKey, mat)) {
                        interiorCount++;
                        if (found.size() < 48) {
                            found.add(b.getLocation());
                        }
                    }
                }
            }
        }

        boolean hasRoof = false;
        for (int y = sy + 2; y <= Math.min(w.getMaxHeight() - 1, sy + 12); y++) {
            if (w.getBlockAt(sx, y, sz).getType().isSolid()) {
                hasRoof = true;
                break;
            }
        }

        st.cachedInterior = found;
        st.cachedInteriorCount = interiorCount;
        st.cachedRoof = hasRoof;
        st.cachedTier = workshopTier(interiorCount, hasRoof);
    }

    private void stepWorkerStateMachine(Villager v, WorkProfile profile, Location stationLoc,
                                        Location chestLoc, WorkerState st, long now, int cityHappiness, int villagerSatiety) {
        long elapsed = now - st.phaseStartedAt;
        int tierCycleSec = effectiveCycleSeconds(st.cachedTier, cityHappiness, villagerSatiety);
        long workStepMs = Math.max(2500L, (tierCycleSec * 1000L) / 6L);

        switch (st.phase) {
            case IDLE_WAIT -> {
                if (elapsed >= 8000L) {
                    st.phase = Phase.TO_INTERIOR;
                    st.targetLoc = null;
                    st.effectLoc = null;
                    st.phaseStartedAt = now;
                }
            }
            case TO_INTERIOR -> {
                if (st.targetLoc == null) {
                    Location workBlock = pickReachableInteriorTarget(stationLoc, st.cachedInterior, st.unreachableUntil, now);
                    if (workBlock == null) {
                        st.interiorVisitsDone = 0;
                        st.phase = Phase.TO_STATION;
                        st.phaseStartedAt = now;
                        st.lastProgressAt = now;
                        st.lastProgressLoc = v.getLocation().clone();
                        st.status = "Идёт к станку";
                        return;
                    }
                    Location standSpot = resolveSafeApproach(workBlock, v.getLocation());
                    if (standSpot == null) {
                        markUnreachable(st, workBlock, now);
                        return;
                    }
                    st.effectLoc = workBlock;
                    st.targetLoc = standSpot;
                    st.phaseStartedAt = now;
                    st.lastProgressAt = now;
                    st.lastProgressLoc = v.getLocation().clone();
                    st.status = "FISHERMAN".equals(profile.professionKey()) && isWaterOrIceBlock(workBlock)
                            ? "Идёт к воде на рыбалку"
                            : "Обходит мастерскую";
                    moveVillagerTo(v, st.targetLoc, 0.78);
                    return;
                }
                moveVillagerTo(v, st.targetLoc, 0.78);
                updateMoveProgress(v, st, now);
                long stuckMs = now - st.lastProgressAt;
                Location blockTarget = st.effectLoc != null ? st.effectLoc : st.targetLoc;
                double maxHoriz = ("FISHERMAN".equals(profile.professionKey()) && isWaterOrIceBlock(blockTarget)) ? 2.4 : 2.0;
                boolean arrived = hasDirectAccess(v.getLocation(), blockTarget, maxHoriz, 2.6)
                        || hasDirectAccess(v.getLocation(), st.targetLoc, 1.4, 2.0);
                if (arrived) {
                    st.phase = Phase.AT_INTERIOR;
                    st.phaseStartedAt = now;
                    st.phaseDurationMs = workStepMs;
                } else if (isMoveStuck(elapsed, stuckMs)) {
                    // Never work telekinetically from afar or through walls/glass: skip unreachable block!
                    if (st.effectLoc != null) {
                        markUnreachable(st, st.effectLoc, now);
                    }
                    st.targetLoc = null;
                    st.effectLoc = null;
                    st.interiorVisitsDone++;
                    if (st.interiorVisitsDone >= 2) {
                        st.interiorVisitsDone = 0;
                        st.phase = Phase.TO_STATION;
                        st.status = "Идёт к станку";
                    }
                    st.phaseStartedAt = now;
                    st.lastProgressAt = now;
                    st.lastProgressLoc = v.getLocation().clone();
                }
            }
            case AT_INTERIOR -> {
                Location fxSource = st.effectLoc != null ? st.effectLoc : (st.targetLoc != null ? st.targetLoc : v.getLocation());
                faceTarget(v, fxSource);
                v.swingMainHand();
                Location fxLoc = fxSource.clone().add(0.5, 1.05, 0.5);
                v.getWorld().spawnParticle(profile.workParticle(), fxLoc, 5, 0.3, 0.25, 0.3, 0.02);
                if ("FISHERMAN".equals(profile.professionKey()) && isWaterOrIceBlock(fxSource)) {
                    v.getWorld().spawnParticle(Particle.FISHING, fxLoc, 5, 0.35, 0.15, 0.35, 0.02);
                }
                if (elapsed < 1200L) {
                    playWorkSound(fxLoc, profile.workSoundKey(), 0.45f, 1.05f);
                }
                if (elapsed >= st.phaseDurationMs) {
                    st.interiorVisitsDone++;
                    st.targetLoc = null;
                    st.effectLoc = null;
                    if (st.interiorVisitsDone < 2 && !st.cachedInterior.isEmpty()) {
                        st.phase = Phase.TO_INTERIOR;
                    } else {
                        st.interiorVisitsDone = 0;
                        st.phase = Phase.TO_STATION;
                        st.status = "Идёт к станку";
                    }
                    st.phaseStartedAt = now;
                    st.lastProgressAt = now;
                    st.lastProgressLoc = v.getLocation().clone();
                }
            }
            case TO_STATION -> {
                Location approach = resolveSafeApproach(stationLoc, v.getLocation());
                Location dest = approach != null ? approach : stationLoc;
                moveVillagerTo(v, dest, 0.80);
                updateMoveProgress(v, st, now);
                long stuckMs = now - st.lastProgressAt;
                if (hasDirectAccess(v.getLocation(), stationLoc, 1.9, 2.0)) {
                    st.phase = Phase.AT_STATION;
                    st.phaseStartedAt = now;
                    st.phaseDurationMs = Math.max(3500L, workStepMs + 1000L);
                    st.status = "Работает за станком";
                } else if (isMoveStuck(elapsed, stuckMs)) {
                    // Must physically reach workstation — no remote telekinesis!
                    st.status = "§eНе может подойти к станку";
                    st.phase = Phase.IDLE_WAIT;
                    st.phaseStartedAt = now;
                }
            }
            case AT_STATION -> {
                if (!hasDirectAccess(v.getLocation(), stationLoc, 2.2, 2.2)) {
                    st.phase = Phase.TO_STATION;
                    st.phaseStartedAt = now;
                    st.lastProgressAt = now;
                    st.lastProgressLoc = v.getLocation().clone();
                    return;
                }
                faceTarget(v, stationLoc);
                v.swingMainHand();
                Location fxLoc = stationLoc.clone().add(0.5, 1.15, 0.5);
                v.getWorld().spawnParticle(profile.workParticle(), fxLoc, 6, 0.25, 0.25, 0.25, 0.03);
                if (elapsed < 1200L) {
                    playWorkSound(stationLoc, profile.workSoundKey(), 0.6f, 1.0f);
                }
                if (elapsed >= st.phaseDurationMs) {
                    st.phase = Phase.TO_CHEST;
                    st.phaseStartedAt = now;
                    st.lastProgressAt = now;
                    st.lastProgressLoc = v.getLocation().clone();
                    st.status = "Несёт продукцию на склад";
                }
            }
            case TO_CHEST -> {
                Location approach = resolveSafeApproach(chestLoc, v.getLocation());
                Location dest = approach != null ? approach : chestLoc;
                moveVillagerTo(v, dest, 0.80);
                updateMoveProgress(v, st, now);
                long stuckMs = now - st.lastProgressAt;
                if (hasDirectAccess(v.getLocation(), chestLoc, 1.9, 2.0)) {
                    st.phase = Phase.AT_CHEST;
                    st.phaseStartedAt = now;
                } else if (isMoveStuck(elapsed, stuckMs)) {
                    // Must physically reach chest — no remote telekinesis!
                    st.status = "§eНе может подойти к сундуку";
                    st.phase = Phase.IDLE_WAIT;
                    st.phaseStartedAt = now;
                }
            }
            case AT_CHEST -> {
                if (!hasDirectAccess(v.getLocation(), chestLoc, 2.2, 2.2)) {
                    st.phase = Phase.TO_CHEST;
                    st.phaseStartedAt = now;
                    st.lastProgressAt = now;
                    st.lastProgressLoc = v.getLocation().clone();
                    return;
                }
                faceTarget(v, chestLoc);
                v.swingMainHand();
                performChestExchange(v, profile, chestLoc, st, now, cityHappiness);
            }
            default -> {
                st.phase = Phase.TO_INTERIOR;
                st.targetLoc = null;
                st.effectLoc = null;
                st.phaseStartedAt = now;
            }
        }
    }

    // ==================== Real Farmer Field Work (Harvest + Plant + Replant + Bonemeal) ====================

    private boolean stepFarmerRealWork(Villager v, Location stationLoc, Location chestLoc, WorkerState st, long now, int cityHappiness) {
        FarmBounds customBounds = parseFarmBounds(v.getPersistentDataContainer().get(farmBoundsKey, PersistentDataType.STRING));
        FarmBounds bounds = customBounds != null ? customBounds : resolveFarmBounds(v, stationLoc);
        if (bounds == null) return false;
        World world = stationLoc.getWorld();
        if (world == null || !world.getName().equals(bounds.worldName())) return false;

        // Clean expired unreachable-block markers
        if (!st.unreachableUntil.isEmpty()) {
            st.unreachableUntil.entrySet().removeIf(e -> now > e.getValue());
        }

        // Respect quiet IDLE_WAIT (e.g. chest full pause — prevents 1-second spam loop!)
        if (st.phase == Phase.IDLE_WAIT) {
            if (now - st.phaseStartedAt < 8000L) {
                return shouldUseRealFarmMode(customBounds != null, st.lastFarmHasBlocks) || !st.harvestBasket.isEmpty();
            }
            st.phase = Phase.FARM_PATROL;
            st.targetLoc = null;
            st.phaseStartedAt = now;
        }

        switch (st.phase) {
            case FARM_TO_CROP -> {
                if (st.targetLoc == null || !isMatureCropBlock(st.targetLoc.getBlock())) {
                    FarmScanResult scan = scanFarm(world, bounds, v.getLocation(), st.unreachableUntil, now);
                    st.lastFarmHasBlocks = scan.hasAnyFarmBlock();
                    st.lastFarmScanAt = now;
                    if (scan.nearestMature() != null && st.cropsHarvestedTrip < 6) {
                        beginFarmerMove(v, st, Phase.FARM_TO_CROP, scan.nearestMature(), now, "Собирает урожай на ферме");
                        return true;
                    }
                    if (st.bonemealPouch > 0 && st.cropsHarvestedTrip < 6 && scan.nearestGrowing() != null) {
                        beginFarmerMove(v, st, Phase.FARM_TO_BONEMEAL, scan.nearestGrowing(), now, "Удобряет грядки костной мукой");
                        return true;
                    }
                    if (!st.harvestBasket.isEmpty()) {
                        beginFarmerMove(v, st, Phase.FARM_DEPOSIT_HARVEST, chestLoc, now, "Несёт урожай в сундук");
                        return true;
                    }
                    st.phase = Phase.FARM_PATROL;
                    st.targetLoc = null;
                    st.phaseStartedAt = now;
                    return shouldUseRealFarmMode(customBounds != null, st.lastFarmHasBlocks);
                }

                Location dest = resolveSafeApproach(st.targetLoc, v.getLocation());
                moveVillagerTo(v, dest != null ? dest : st.targetLoc, 0.85);
                updateMoveProgress(v, st, now);
                long elapsed = now - st.phaseStartedAt;
                long stuckMs = now - st.lastProgressAt;

                boolean arrived = hasDirectAccess(v.getLocation(), st.targetLoc, 1.85, 1.8);
                boolean stuck = !arrived && isMoveStuck(elapsed, stuckMs);
                if (stuck) {
                    // Never harvest through glass/walls or from afar: mark unreachable and pick another crop!
                    markUnreachable(st, st.targetLoc, now);
                    st.targetLoc = null;
                    return true;
                }

                if (arrived) {
                    faceTarget(v, st.targetLoc);
                    harvestCropAndReplant(v, st.targetLoc.getBlock(), st);
                    st.cropsHarvestedTrip++;
                    st.targetLoc = null;

                    FarmScanResult scan = scanFarm(world, bounds, v.getLocation(), st.unreachableUntil, now);
                    st.lastFarmHasBlocks = scan.hasAnyFarmBlock();
                    st.lastFarmScanAt = now;
                    if (st.cropsHarvestedTrip < 6 && scan.nearestMature() != null) {
                        beginFarmerMove(v, st, Phase.FARM_TO_CROP, scan.nearestMature(), now, "Собирает урожай на ферме");
                    } else if (st.cropsHarvestedTrip < 6 && st.bonemealPouch > 0 && scan.nearestGrowing() != null) {
                        beginFarmerMove(v, st, Phase.FARM_TO_BONEMEAL, scan.nearestGrowing(), now, "Удобряет грядки костной мукой");
                    } else {
                        beginFarmerMove(v, st, Phase.FARM_DEPOSIT_HARVEST, chestLoc, now, "Несёт урожай в сундук");
                    }
                }
                return true;
            }
            case FARM_DEPOSIT_HARVEST -> {
                Location approach = resolveSafeApproach(chestLoc, v.getLocation());
                moveVillagerTo(v, approach != null ? approach : chestLoc, 0.82);
                updateMoveProgress(v, st, now);
                long elapsed = now - st.phaseStartedAt;
                long stuckMs = now - st.lastProgressAt;
                if (hasDirectAccess(v.getLocation(), chestLoc, 1.9, 2.0)) {
                    faceTarget(v, chestLoc);
                    v.swingMainHand();
                    boolean deposited = depositHarvestBasket(v, chestLoc, st, cityHappiness);
                    st.cropsHarvestedTrip = 0;
                    st.targetLoc = null;
                    st.phaseStartedAt = now;
                    if (!deposited && !st.harvestBasket.isEmpty()) {
                        // Chest full: pause 8s cleanly instead of spamming every second!
                        st.phase = Phase.IDLE_WAIT;
                    } else {
                        st.phase = Phase.FARM_PATROL;
                    }
                } else if (isMoveStuck(elapsed, stuckMs)) {
                    st.status = "§eНе может подойти к сундуку";
                    st.phase = Phase.IDLE_WAIT;
                    st.phaseStartedAt = now;
                }
                return true;
            }
            case FARM_FETCH_BONEMEAL -> {
                Location approach = resolveSafeApproach(chestLoc, v.getLocation());
                moveVillagerTo(v, approach != null ? approach : chestLoc, 0.82);
                updateMoveProgress(v, st, now);
                long elapsed = now - st.phaseStartedAt;
                long stuckMs = now - st.lastProgressAt;
                if (hasDirectAccess(v.getLocation(), chestLoc, 1.9, 2.0)) {
                    faceTarget(v, chestLoc);
                    v.swingMainHand();
                    int taken = fetchBonemealFromChest(chestLoc, 4 - st.bonemealPouch);
                    st.bonemealPouch += taken;
                    if (st.bonemealPouch > 0) {
                        FarmScanResult scan = scanFarm(world, bounds, v.getLocation(), st.unreachableUntil, now);
                        st.lastFarmHasBlocks = scan.hasAnyFarmBlock();
                        st.lastFarmScanAt = now;
                        if (scan.nearestGrowing() != null) {
                            beginFarmerMove(v, st, Phase.FARM_TO_BONEMEAL, scan.nearestGrowing(), now, "Удобряет грядки костной мукой");
                            return true;
                        }
                    }
                    st.phase = Phase.FARM_PATROL;
                    st.targetLoc = null;
                    st.phaseStartedAt = now;
                } else if (isMoveStuck(elapsed, stuckMs)) {
                    st.status = "§eНе может подойти к сундуку";
                    st.phase = Phase.IDLE_WAIT;
                    st.phaseStartedAt = now;
                }
                return true;
            }
            case FARM_TO_BONEMEAL -> {
                if (st.bonemealPouch <= 0) {
                    if (!st.harvestBasket.isEmpty()) {
                        beginFarmerMove(v, st, Phase.FARM_DEPOSIT_HARVEST, chestLoc, now, "Несёт урожай в сундук");
                        return true;
                    }
                    st.phase = Phase.FARM_PATROL;
                    st.targetLoc = null;
                    st.phaseStartedAt = now;
                    return shouldUseRealFarmMode(customBounds != null, st.lastFarmHasBlocks);
                }
                if (st.targetLoc == null || !isGrowingCropBlock(st.targetLoc.getBlock())) {
                    FarmScanResult scan = scanFarm(world, bounds, v.getLocation(), st.unreachableUntil, now);
                    st.lastFarmHasBlocks = scan.hasAnyFarmBlock();
                    st.lastFarmScanAt = now;
                    if (scan.nearestGrowing() != null) {
                        beginFarmerMove(v, st, Phase.FARM_TO_BONEMEAL, scan.nearestGrowing(), now, "Удобряет грядки костной мукой");
                        return true;
                    }
                    if (!st.harvestBasket.isEmpty()) {
                        beginFarmerMove(v, st, Phase.FARM_DEPOSIT_HARVEST, chestLoc, now, "Несёт урожай в сундук");
                        return true;
                    }
                    st.phase = Phase.FARM_PATROL;
                    st.targetLoc = null;
                    st.phaseStartedAt = now;
                    return shouldUseRealFarmMode(customBounds != null, st.lastFarmHasBlocks);
                }

                Location dest = resolveSafeApproach(st.targetLoc, v.getLocation());
                moveVillagerTo(v, dest != null ? dest : st.targetLoc, 0.85);
                updateMoveProgress(v, st, now);
                long elapsed = now - st.phaseStartedAt;
                long stuckMs = now - st.lastProgressAt;

                boolean arrived = hasDirectAccess(v.getLocation(), st.targetLoc, 1.85, 1.8);
                boolean stuck = !arrived && isMoveStuck(elapsed, stuckMs);
                if (stuck) {
                    markUnreachable(st, st.targetLoc, now);
                    st.targetLoc = null;
                    return true;
                }

                if (arrived) {
                    faceTarget(v, st.targetLoc);
                    applyBonemealToCrop(v, st.targetLoc.getBlock(), st);
                    Block bonemealed = st.targetLoc.getBlock();
                    st.targetLoc = null;

                    if (isMatureCropBlock(bonemealed)) {
                        beginFarmerMove(v, st, Phase.FARM_TO_CROP, bonemealed.getLocation(), now, "Собирает урожай на ферме");
                        return true;
                    }
                    FarmScanResult scan = scanFarm(world, bounds, v.getLocation(), st.unreachableUntil, now);
                    st.lastFarmHasBlocks = scan.hasAnyFarmBlock();
                    st.lastFarmScanAt = now;
                    if (scan.nearestMature() != null) {
                        beginFarmerMove(v, st, Phase.FARM_TO_CROP, scan.nearestMature(), now, "Собирает урожай на ферме");
                    } else if (st.bonemealPouch > 0 && scan.nearestGrowing() != null) {
                        beginFarmerMove(v, st, Phase.FARM_TO_BONEMEAL, scan.nearestGrowing(), now, "Удобряет грядки костной мукой");
                    } else if (!st.harvestBasket.isEmpty()) {
                        beginFarmerMove(v, st, Phase.FARM_DEPOSIT_HARVEST, chestLoc, now, "Несёт урожай в сундук");
                    } else {
                        st.phase = Phase.FARM_PATROL;
                        st.phaseStartedAt = now;
                    }
                }
                return true;
            }
            case FARM_FETCH_SEEDS -> {
                Location approach = resolveSafeApproach(chestLoc, v.getLocation());
                moveVillagerTo(v, approach != null ? approach : chestLoc, 0.82);
                updateMoveProgress(v, st, now);
                long elapsed = now - st.phaseStartedAt;
                long stuckMs = now - st.lastProgressAt;
                if (hasDirectAccess(v.getLocation(), chestLoc, 1.9, 2.0)) {
                    faceTarget(v, chestLoc);
                    v.swingMainHand();
                    FarmScanResult scan = scanFarm(world, bounds, v.getLocation(), st.unreachableUntil, now);
                    st.lastFarmHasBlocks = scan.hasAnyFarmBlock();
                    st.lastFarmScanAt = now;
                    if (fetchSeedsFromChest(chestLoc, scan.dominantCrop(), st) > 0 && scan.nearestEmptyFarmland() != null) {
                        beginFarmerMove(v, st, Phase.FARM_TO_PLANT, scan.nearestEmptyFarmland(), now, "Засаживает пустые грядки");
                        return true;
                    }
                    st.phase = Phase.FARM_PATROL;
                    st.targetLoc = null;
                    st.phaseStartedAt = now;
                } else if (isMoveStuck(elapsed, stuckMs)) {
                    st.status = "§eНе может подойти к сундуку";
                    st.phase = Phase.IDLE_WAIT;
                    st.phaseStartedAt = now;
                }
                return true;
            }
            case FARM_TO_PLANT -> {
                if (st.seedPouchCount <= 0 || st.seedPouchType == null) {
                    st.phase = Phase.FARM_PATROL;
                    st.targetLoc = null;
                    st.phaseStartedAt = now;
                    return shouldUseRealFarmMode(customBounds != null, st.lastFarmHasBlocks);
                }
                if (st.targetLoc == null || !isEmptyFarmlandBlock(st.targetLoc.getBlock())) {
                    FarmScanResult scan = scanFarm(world, bounds, v.getLocation(), st.unreachableUntil, now);
                    st.lastFarmHasBlocks = scan.hasAnyFarmBlock();
                    st.lastFarmScanAt = now;
                    if (scan.nearestEmptyFarmland() != null) {
                        beginFarmerMove(v, st, Phase.FARM_TO_PLANT, scan.nearestEmptyFarmland(), now, "Засаживает пустые грядки");
                        return true;
                    }
                    st.phase = Phase.FARM_PATROL;
                    st.targetLoc = null;
                    st.phaseStartedAt = now;
                    return shouldUseRealFarmMode(customBounds != null, st.lastFarmHasBlocks);
                }

                Location dest = resolveSafeApproach(st.targetLoc, v.getLocation());
                moveVillagerTo(v, dest != null ? dest : st.targetLoc, 0.85);
                updateMoveProgress(v, st, now);
                long elapsed = now - st.phaseStartedAt;
                long stuckMs = now - st.lastProgressAt;

                boolean arrived = hasDirectAccess(v.getLocation(), st.targetLoc, 1.85, 1.8);
                boolean stuck = !arrived && isMoveStuck(elapsed, stuckMs);
                if (stuck) {
                    markUnreachable(st, st.targetLoc, now);
                    st.targetLoc = null;
                    return true;
                }

                if (arrived) {
                    faceTarget(v, st.targetLoc);
                    plantSeedOnFarmland(v, st.targetLoc.getBlock(), st);
                    st.targetLoc = null;
                    if (st.seedPouchCount > 0) {
                        FarmScanResult scan = scanFarm(world, bounds, v.getLocation(), st.unreachableUntil, now);
                        st.lastFarmHasBlocks = scan.hasAnyFarmBlock();
                        st.lastFarmScanAt = now;
                        if (scan.nearestEmptyFarmland() != null) {
                            beginFarmerMove(v, st, Phase.FARM_TO_PLANT, scan.nearestEmptyFarmland(), now, "Засаживает пустые грядки");
                            return true;
                        }
                    }
                    st.phase = Phase.FARM_PATROL;
                    st.phaseStartedAt = now;
                }
                return true;
            }
            default -> {
                // Idle or patrol: check real field priorities (throttled scan every 3s when waiting!)
                if (!st.harvestBasket.isEmpty()) {
                    beginFarmerMove(v, st, Phase.FARM_DEPOSIT_HARVEST, chestLoc, now, "Несёт урожай в сундук");
                    return true;
                }

                boolean needScan = (now - st.lastFarmScanAt >= 3000L) || st.lastFarmScanAt == 0L;
                if (!needScan) {
                    if (shouldUseRealFarmMode(customBounds != null, st.lastFarmHasBlocks)) {
                        stepFarmerPatrol(v, stationLoc, st, now);
                        return true;
                    }
                    return false;
                }

                FarmScanResult scan = scanFarm(world, bounds, v.getLocation(), st.unreachableUntil, now);
                st.lastFarmHasBlocks = scan.hasAnyFarmBlock();
                st.lastFarmScanAt = now;

                if (scan.nearestMature() != null) {
                    st.cropsHarvestedTrip = 0;
                    beginFarmerMove(v, st, Phase.FARM_TO_CROP, scan.nearestMature(), now, "Собирает урожай на ферме");
                    return true;
                }
                if (scan.nearestEmptyFarmland() != null) {
                    if (st.seedPouchCount > 0 && st.seedPouchType != null) {
                        beginFarmerMove(v, st, Phase.FARM_TO_PLANT, scan.nearestEmptyFarmland(), now, "Засаживает пустые грядки");
                        return true;
                    }
                    if (chestHasPlantableSeed(chestLoc, scan.dominantCrop())) {
                        beginFarmerMove(v, st, Phase.FARM_FETCH_SEEDS, chestLoc, now, "Идёт за семенами в сундук");
                        return true;
                    }
                }
                if (scan.nearestGrowing() != null) {
                    if (st.bonemealPouch > 0) {
                        beginFarmerMove(v, st, Phase.FARM_TO_BONEMEAL, scan.nearestGrowing(), now, "Удобряет грядки костной мукой");
                        return true;
                    }
                    if (chestHasMaterial(chestLoc, Material.BONE_MEAL)) {
                        beginFarmerMove(v, st, Phase.FARM_FETCH_BONEMEAL, chestLoc, now, "Идёт за костной мукой");
                        return true;
                    }
                }

                if (shouldUseRealFarmMode(customBounds != null, st.lastFarmHasBlocks)) {
                    st.phase = Phase.FARM_PATROL;
                    stepFarmerPatrol(v, stationLoc, st, now);
                    return true;
                }
                return false;
            }
        }
    }

    private void beginFarmerMove(Villager v, WorkerState st, Phase phase, Location target, long now, String status) {
        st.phase = phase;
        st.targetLoc = target != null ? target.clone() : null;
        st.phaseStartedAt = now;
        st.lastProgressAt = now;
        st.lastProgressLoc = v.getLocation().clone();
        st.status = status;
        if (target != null) {
            Location dest = resolveSafeApproach(target, v.getLocation());
            moveVillagerTo(v, dest != null ? dest : target, 0.84);
        }
    }

    private void updateMoveProgress(Villager v, WorkerState st, long now) {
        Location cur = v.getLocation();
        if (st.lastProgressLoc == null || !cur.getWorld().equals(st.lastProgressLoc.getWorld())) {
            st.lastProgressLoc = cur.clone();
            st.lastProgressAt = now;
            return;
        }
        if (cur.distanceSquared(st.lastProgressLoc) >= 0.25) {
            st.lastProgressLoc = cur.clone();
            st.lastProgressAt = now;
        }
    }

    private void markUnreachable(WorkerState st, Location loc, long now) {
        if (loc == null || loc.getWorld() == null) return;
        String key = serializeBlockLoc(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        st.unreachableUntil.put(key, now + 30_000L);
    }

    private void stepFarmerPatrol(Villager v, Location stationLoc, WorkerState st, long now) {
        st.status = "Ухаживает за полем (ждёт созревания)";
        if (now - st.phaseStartedAt >= 6000L) {
            st.phaseStartedAt = now;
            Location dest = resolveSafeApproach(stationLoc, v.getLocation());
            if (dest != null && horizontalDistSq(v.getLocation(), dest) > 9.0) {
                moveVillagerTo(v, dest, 0.65);
            }
        }
    }

    private int getWorkRadius(Villager v) {
        if (v == null) return DEFAULT_WORK_RADIUS;
        Integer stored = v.getPersistentDataContainer().get(workRadiusKey, PersistentDataType.INTEGER);
        return stored != null ? clampWorkRadius(stored) : DEFAULT_WORK_RADIUS;
    }

    private FarmBounds resolveFarmBounds(Villager v, Location stationLoc) {
        FarmBounds custom = parseFarmBounds(v.getPersistentDataContainer().get(farmBoundsKey, PersistentDataType.STRING));
        if (custom != null) return custom;
        if (stationLoc == null || stationLoc.getWorld() == null) return null;
        int sx = stationLoc.getBlockX();
        int sy = stationLoc.getBlockY();
        int sz = stationLoc.getBlockZ();
        Integer storedRad = v.getPersistentDataContainer().get(workRadiusKey, PersistentDataType.INTEGER);
        int rad = storedRad != null ? clampWorkRadius(storedRad) : 10;
        return new FarmBounds(stationLoc.getWorld().getName(), sx - rad, sy - 2, sz - rad, sx + rad, sy + 3, sz + rad);
    }

    private boolean isMatureCropBlock(Block b) {
        if (b == null || !isHarvestableCrop(b.getType())) return false;
        return b.getBlockData() instanceof Ageable ageable && ageable.getAge() >= ageable.getMaximumAge();
    }

    private boolean isGrowingCropBlock(Block b) {
        if (b == null || !isHarvestableCrop(b.getType())) return false;
        return b.getBlockData() instanceof Ageable ageable && ageable.getAge() < ageable.getMaximumAge();
    }

    private boolean isEmptyFarmlandBlock(Block b) {
        if (b == null || b.getType() != Material.FARMLAND) return false;
        Block above = b.getRelative(BlockFace.UP);
        return above.getType().isAir();
    }

    private FarmScanResult scanFarm(World world, FarmBounds bounds, Location from, Map<String, Long> unreachableUntil, long now) {
        Location bestMature = null;
        double bestMatureDist = Double.MAX_VALUE;
        Location bestEmpty = null;
        double bestEmptyDist = Double.MAX_VALUE;
        Location bestGrowing = null;
        double bestGrowingDist = Double.MAX_VALUE;
        Map<Material, Integer> cropCounts = new HashMap<>();
        boolean hasAny = false;
        String wName = world.getName();

        int minY = Math.max(world.getMinHeight(), bounds.minY());
        int maxY = Math.min(world.getMaxHeight() - 1, bounds.maxY());

        for (int x = bounds.minX(); x <= bounds.maxX(); x++) {
            for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                for (int y = minY; y <= maxY; y++) {
                    Block b = world.getBlockAt(x, y, z);
                    Material mat = b.getType();
                    if (mat == Material.FARMLAND) {
                        hasAny = true;
                        if (isEmptyFarmlandBlock(b)) {
                            String key = serializeBlockLoc(wName, x, y, z);
                            if (unreachableUntil.getOrDefault(key, 0L) <= now) {
                                double dSq = b.getLocation().distanceSquared(from);
                                if (dSq < bestEmptyDist) {
                                    bestEmptyDist = dSq;
                                    bestEmpty = b.getLocation();
                                }
                            }
                        }
                        continue;
                    }
                    if (!isHarvestableCrop(mat)) continue;
                    hasAny = true;
                    cropCounts.merge(mat, 1, Integer::sum);
                    String key = serializeBlockLoc(wName, x, y, z);
                    if (unreachableUntil.getOrDefault(key, 0L) > now) continue;
                    double dSq = b.getLocation().distanceSquared(from);
                    if (isMatureCropBlock(b)) {
                        if (dSq < bestMatureDist) {
                            bestMatureDist = dSq;
                            bestMature = b.getLocation();
                        }
                    } else if (isGrowingCropBlock(b)) {
                        if (dSq < bestGrowingDist) {
                            bestGrowingDist = dSq;
                            bestGrowing = b.getLocation();
                        }
                    }
                }
            }
        }

        Material dominant = null;
        int dominantCount = 0;
        for (Map.Entry<Material, Integer> entry : cropCounts.entrySet()) {
            if (entry.getValue() > dominantCount) {
                dominantCount = entry.getValue();
                dominant = entry.getKey();
            }
        }
        return new FarmScanResult(bestMature, bestEmpty, bestGrowing, dominant, hasAny);
    }

    private void plantSeedOnFarmland(Villager v, Block farmlandBlock, WorkerState st) {
        if (st.seedPouchCount <= 0 || st.seedPouchType == null || !isEmptyFarmlandBlock(farmlandBlock)) return;
        Material cropMat = cropBlockForSeed(st.seedPouchType);
        if (cropMat == null) return;

        Block cropBlock = farmlandBlock.getRelative(BlockFace.UP);
        cropBlock.setType(cropMat, false);
        if (cropBlock.getBlockData() instanceof Ageable ageable) {
            ageable.setAge(0);
            cropBlock.setBlockData(ageable, false);
        }
        st.seedPouchCount--;
        if (st.seedPouchCount <= 0) {
            st.seedPouchType = null;
        }

        v.swingMainHand();
        Location fx = cropBlock.getLocation().add(0.5, 0.35, 0.5);
        cropBlock.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, fx, 6, 0.25, 0.15, 0.25, 0.02);
        cropBlock.getWorld().playSound(fx, Sound.ITEM_CROP_PLANT, 0.7f, 1.05f);
    }

    private boolean chestHasPlantableSeed(Location chestLoc, Material dominantCrop) {
        if (chestLoc == null || !(chestLoc.getBlock().getState() instanceof Container container)) return false;
        return pickBestSeedFromChest(countMaterials(container.getInventory()), dominantCrop) != null;
    }

    private int fetchSeedsFromChest(Location chestLoc, Material dominantCrop, WorkerState st) {
        if (chestLoc == null || !(chestLoc.getBlock().getState() instanceof Container container)) return 0;
        Inventory inv = container.getInventory();
        Map<Material, Integer> counts = countMaterials(inv);
        Material chosen = st.seedPouchCount > 0 && st.seedPouchType != null
                ? st.seedPouchType
                : pickBestSeedFromChest(counts, dominantCrop);
        if (chosen == null) return 0;
        int want = Math.max(0, 8 - st.seedPouchCount);
        int take = Math.min(want, counts.getOrDefault(chosen, 0));
        if (take > 0) {
            consumeMaterial(inv, chosen, take);
            st.seedPouchType = chosen;
            st.seedPouchCount += take;
            Sound chestSound = chestLoc.getBlock().getType() == Material.BARREL ? Sound.BLOCK_BARREL_OPEN : Sound.BLOCK_CHEST_OPEN;
            chestLoc.getWorld().playSound(chestLoc, chestSound, 0.45f, 1.2f);
        }
        return take;
    }

    private void flushFarmerPouchesToChest(WorkerState st, Location chestLoc) {
        if (st == null || chestLoc == null || chestLoc.getWorld() == null) return;
        if (!chestLoc.getWorld().isChunkLoaded(chestLoc.getBlockX() >> 4, chestLoc.getBlockZ() >> 4)) return;
        if (!(chestLoc.getBlock().getState() instanceof Container container)) return;
        Inventory inv = container.getInventory();

        if (!st.harvestBasket.isEmpty()) {
            List<ItemStack> remaining = new ArrayList<>();
            for (ItemStack item : st.harvestBasket) {
                if (hasSpaceFor(inv, item)) {
                    inv.addItem(item);
                } else {
                    remaining.add(item);
                }
            }
            st.harvestBasket.clear();
            st.harvestBasket.addAll(remaining);
        }
        if (st.bonemealPouch > 0) {
            ItemStack bm = new ItemStack(Material.BONE_MEAL, st.bonemealPouch);
            if (hasSpaceFor(inv, bm)) {
                inv.addItem(bm);
                st.bonemealPouch = 0;
            }
        }
        if (st.seedPouchCount > 0 && st.seedPouchType != null) {
            ItemStack seeds = new ItemStack(st.seedPouchType, st.seedPouchCount);
            if (hasSpaceFor(inv, seeds)) {
                inv.addItem(seeds);
                st.seedPouchCount = 0;
                st.seedPouchType = null;
            }
        }
    }

    private void harvestCropAndReplant(Villager v, Block block, WorkerState st) {
        if (!isMatureCropBlock(block)) return;
        Material crop = block.getType();
        Ageable ageable = (Ageable) block.getBlockData();
        ageable.setAge(0); // Harvest and replant immediately!
        block.setBlockData(ageable, false);

        v.swingMainHand();
        Location fx = block.getLocation().add(0.5, 0.5, 0.5);
        block.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, fx, 6, 0.25, 0.2, 0.25, 0.02);
        block.getWorld().playSound(fx, Sound.BLOCK_CROP_BREAK, 0.65f, 1.05f);

        int qty = harvestPrimaryAmount(crop, st.cachedTier);
        switch (crop) {
            case WHEAT -> {
                st.harvestBasket.add(new ItemStack(Material.WHEAT, qty));
                st.harvestBasket.add(new ItemStack(Material.WHEAT_SEEDS, 1));
            }
            case CARROTS -> st.harvestBasket.add(new ItemStack(Material.CARROT, qty));
            case POTATOES -> st.harvestBasket.add(new ItemStack(Material.POTATO, qty));
            case BEETROOTS -> {
                st.harvestBasket.add(new ItemStack(Material.BEETROOT, qty));
                st.harvestBasket.add(new ItemStack(Material.BEETROOT_SEEDS, 1));
            }
            default -> {
            }
        }
    }

    private void applyBonemealToCrop(Villager v, Block block, WorkerState st) {
        if (st.bonemealPouch <= 0 || !isGrowingCropBlock(block)) return;
        Ageable ageable = (Ageable) block.getBlockData();
        int boost = 2 + random.nextInt(2); // +2..+3 stages like vanilla bonemeal
        int nextAge = bonemealNextAge(ageable.getAge(), ageable.getMaximumAge(), boost);
        ageable.setAge(nextAge);
        block.setBlockData(ageable, false);
        st.bonemealPouch--;

        v.swingMainHand();
        Location fx = block.getLocation().add(0.5, 0.5, 0.5);
        block.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, fx, 10, 0.3, 0.25, 0.3, 0.03);
        block.getWorld().playSound(fx, Sound.ITEM_BONE_MEAL_USE, 0.7f, 1.1f);
    }

    private boolean depositHarvestBasket(Villager v, Location chestLoc, WorkerState st, int cityHappiness) {
        if (st.harvestBasket.isEmpty()) return true;
        if (!(chestLoc.getBlock().getState() instanceof Container container)) {
            st.status = "§eСундук не найден";
            return false;
        }
        Inventory inv = container.getInventory();
        boolean depositedAny = false;
        Material firstDepositedMat = null;
        int firstDepositedMaxStack = 0;
        List<ItemStack> remaining = new ArrayList<>();
        for (ItemStack item : st.harvestBasket) {
            if (hasSpaceFor(inv, item)) {
                inv.addItem(item);
                depositedAny = true;
                if (firstDepositedMat == null && canReceiveHappinessBonusOutput(item.getType(), item.getMaxStackSize())) {
                    firstDepositedMat = item.getType();
                    firstDepositedMaxStack = item.getMaxStackSize();
                }
            } else {
                remaining.add(item);
            }
        }
        st.harvestBasket.clear();
        st.harvestBasket.addAll(remaining);

        if (depositedAny) {
            double bonusChance = CityDistrictModule.workshopBonusOutputChance(cityHappiness);
            if (bonusChance > 0.0 && firstDepositedMat != null
                    && canReceiveHappinessBonusOutput(firstDepositedMat, firstDepositedMaxStack)
                    && random.nextDouble() < bonusChance) {
                ItemStack bonus = new ItemStack(firstDepositedMat, 1);
                if (hasSpaceFor(inv, bonus)) {
                    inv.addItem(bonus);
                }
            }
            st.producedToday++;
            st.status = "Сложил урожай в сундук";
            Location fx = chestLoc.clone().add(0.5, 1.1, 0.5);
            v.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, fx, 8, 0.35, 0.25, 0.35, 0.02);
            Sound chestSound = chestLoc.getBlock().getType() == Material.BARREL ? Sound.BLOCK_BARREL_OPEN : Sound.BLOCK_CHEST_OPEN;
            v.getWorld().playSound(chestLoc, chestSound, 0.5f, 1.15f);
            return true;
        } else {
            st.status = "§cРабочий сундук полон!";
            v.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, chestLoc.clone().add(0.5, 1.2, 0.5), 4, 0.3, 0.2, 0.3, 0.01);
            return false;
        }
    }

    private boolean chestHasMaterial(Location chestLoc, Material mat) {
        if (chestLoc == null || !(chestLoc.getBlock().getState() instanceof Container container)) return false;
        return countMaterials(container.getInventory()).getOrDefault(mat, 0) > 0;
    }

    private int fetchBonemealFromChest(Location chestLoc, int maxTake) {
        if (maxTake <= 0 || chestLoc == null || !(chestLoc.getBlock().getState() instanceof Container container)) return 0;
        Inventory inv = container.getInventory();
        int available = countMaterials(inv).getOrDefault(Material.BONE_MEAL, 0);
        int take = Math.min(maxTake, available);
        if (take > 0) {
            consumeMaterial(inv, Material.BONE_MEAL, take);
            Sound chestSound = chestLoc.getBlock().getType() == Material.BARREL ? Sound.BLOCK_BARREL_OPEN : Sound.BLOCK_CHEST_OPEN;
            chestLoc.getWorld().playSound(chestLoc, chestSound, 0.45f, 1.2f);
        }
        return take;
    }

    private void showWorkRadiusParticles(Player player, Location center, int radius) {
        if (player == null || center == null || center.getWorld() == null) return;
        World world = center.getWorld();
        if (!world.equals(player.getWorld())) return;
        int cx = center.getBlockX();
        int cz = center.getBlockZ();
        int minX = cx - radius;
        int maxX = cx + radius + 1;
        int minZ = cz - radius;
        int maxZ = cz + radius + 1;
        double y = center.getBlockY() + 1.15;
        Particle.DustOptions cyanDust = new Particle.DustOptions(Color.fromRGB(65, 220, 255), 1.3f);
        int stepSize = radius > 14 ? 2 : 1;
        for (int tick = 0; tick < 6; tick++) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline() || !player.getWorld().equals(world)) return;
                for (int x = minX; x <= maxX; x += stepSize) {
                    player.spawnParticle(Particle.DUST, x, y, minZ, 1, 0, 0, 0, 0, cyanDust);
                    player.spawnParticle(Particle.DUST, x, y, maxZ, 1, 0, 0, 0, 0, cyanDust);
                }
                for (int z = minZ; z <= maxZ; z += stepSize) {
                    player.spawnParticle(Particle.DUST, minX, y, z, 1, 0, 0, 0, 0, cyanDust);
                    player.spawnParticle(Particle.DUST, maxX, y, z, 1, 0, 0, 0, 0, cyanDust);
                }
            }, tick * 10L);
        }
    }

    private void showFarmBoundsParticles(Player player, FarmBounds b) {
        World world = Bukkit.getWorld(b.worldName());
        if (world == null || !world.equals(player.getWorld())) return;
        Particle.DustOptions greenDust = new Particle.DustOptions(Color.fromRGB(60, 235, 95), 1.35f);
        double y = b.minY() + 1.4;
        for (int step = 0; step < 8; step++) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline() || !player.getWorld().equals(world)) return;
                for (int x = b.minX(); x <= b.maxX() + 1; x++) {
                    player.spawnParticle(Particle.DUST, x, y, b.minZ(), 1, 0, 0, 0, 0, greenDust);
                    player.spawnParticle(Particle.DUST, x, y, b.maxZ() + 1, 1, 0, 0, 0, 0, greenDust);
                }
                for (int z = b.minZ(); z <= b.maxZ() + 1; z++) {
                    player.spawnParticle(Particle.DUST, b.minX(), y, z, 1, 0, 0, 0, 0, greenDust);
                    player.spawnParticle(Particle.DUST, b.maxX() + 1, y, z, 1, 0, 0, 0, 0, greenDust);
                }
            }, step * 10L);
        }
    }

    private void performChestExchange(Villager v, WorkProfile profile, Location chestLoc, WorkerState st, long now, int cityHappiness) {
        if (!(chestLoc.getBlock().getState() instanceof Container container)) {
            st.status = "§eСундук не найден";
            st.phase = Phase.IDLE_WAIT;
            st.phaseStartedAt = now;
            return;
        }

        Inventory inv = container.getInventory();
        Map<Material, Integer> counts = countMaterials(inv);
        RawOption raw = findMatchingRaw(profile.professionKey(), counts);
        if (raw == null) {
            st.status = "§eНет сырья (" + profile.rawSummary() + ")";
            v.getWorld().spawnParticle(Particle.SMOKE, v.getLocation().add(0, 1.9, 0), 5, 0.25, 0.2, 0.25, 0.01);
            st.phase = Phase.IDLE_WAIT;
            st.phaseStartedAt = now;
            return;
        }

        ItemStack product = produceItem(profile.professionKey(), raw.material(), st.cachedTier);
        if (!hasSpaceFor(inv, product)) {
            st.status = "§cРабочий сундук полон!";
            v.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, chestLoc.clone().add(0.5, 1.2, 0.5), 4, 0.3, 0.2, 0.3, 0.01);
            st.phase = Phase.IDLE_WAIT;
            st.phaseStartedAt = now;
            return;
        }

        consumeMaterial(inv, raw.material(), raw.amount());
        inv.addItem(product);
        double bonusChance = CityDistrictModule.workshopBonusOutputChance(cityHappiness);
        if (bonusChance > 0.0
                && canReceiveHappinessBonusOutput(product.getType(), product.getMaxStackSize())
                && random.nextDouble() < bonusChance) {
            ItemStack bonus = new ItemStack(product.getType(), 1);
            if (hasSpaceFor(inv, bonus)) {
                inv.addItem(bonus);
            }
        }
        st.producedToday++;
        st.status = "Работает (Ур. " + st.cachedTier + ")";

        Location fx = chestLoc.clone().add(0.5, 1.1, 0.5);
        v.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, fx, 8, 0.35, 0.25, 0.35, 0.02);
        Sound chestSound = chestLoc.getBlock().getType() == Material.BARREL ? Sound.BLOCK_BARREL_OPEN : Sound.BLOCK_CHEST_OPEN;
        v.getWorld().playSound(chestLoc, chestSound, 0.5f, 1.15f);

        // Immediately start next shift cycle (no idle downtime!)
        st.phase = Phase.TO_INTERIOR;
        st.targetLoc = null;
        st.phaseStartedAt = now;
    }

    private ItemStack produceItem(String profKey, Material rawUsed, int tier) {
        return switch (profKey) {
            case "LIBRARIAN" -> {
                if (random.nextDouble() < librarianEnchantChance(tier)) {
                    yield createRandomEnchantedBook(tier);
                }
                int qty = (tier >= 2 && random.nextBoolean()) ? 2 : 1;
                yield new ItemStack(Material.BOOK, qty);
            }
            case "FARMER" -> {
                int r = random.nextInt(10);
                if (r == 0 && tier >= 2) yield new ItemStack(Material.PUMPKIN_PIE, 2);
                if (r <= 3) yield new ItemStack(Material.BREAD, tier >= 2 ? 3 : 2);
                if (r <= 5) yield new ItemStack(Material.WHEAT, 3 + (tier >= 3 ? 1 : 0));
                if (r <= 7) yield new ItemStack(Material.CARROT, 3);
                yield new ItemStack(Material.POTATO, 3);
            }
            case "ARMORER" -> {
                int r = random.nextInt(10);
                if (r == 0 && tier >= 2) yield new ItemStack(Material.SHIELD, 1);
                if (r <= 4) yield new ItemStack(Material.IRON_INGOT, tier >= 3 ? 4 : 3);
                Material[] pieces = {Material.IRON_HELMET, Material.IRON_CHESTPLATE, Material.IRON_LEGGINGS, Material.IRON_BOOTS};
                yield new ItemStack(pieces[random.nextInt(pieces.length)], 1);
            }
            case "WEAPONSMITH" -> {
                ItemStack weapon = new ItemStack(random.nextBoolean() ? Material.IRON_SWORD : Material.IRON_AXE, 1);
                if (tier >= 2 && random.nextDouble() < 0.25 * tier) {
                    weapon.addUnsafeEnchantment(random.nextBoolean() ? Enchantment.SHARPNESS : Enchantment.UNBREAKING, 1);
                }
                yield weapon;
            }
            case "TOOLSMITH" -> {
                Material[] tools = {Material.IRON_PICKAXE, Material.IRON_SHOVEL, Material.IRON_HOE};
                ItemStack tool = new ItemStack(tools[random.nextInt(tools.length)], 1);
                if (tier >= 2 && random.nextDouble() < 0.25 * tier) {
                    tool.addUnsafeEnchantment(random.nextBoolean() ? Enchantment.EFFICIENCY : Enchantment.UNBREAKING, 1);
                }
                yield tool;
            }
            case "MASON" -> {
                int qty = tier >= 3 ? 8 : 6;
                if (rawUsed == Material.CLAY_BALL) {
                    yield new ItemStack(Material.TERRACOTTA, qty);
                }
                Material[] stones = {Material.STONE_BRICKS, Material.POLISHED_ANDESITE, Material.POLISHED_DIORITE,
                        Material.POLISHED_GRANITE, Material.CHISELED_STONE_BRICKS};
                if (tier >= 3 && random.nextInt(6) == 0) {
                    yield new ItemStack(Material.QUARTZ_BLOCK, 4);
                }
                yield new ItemStack(stones[random.nextInt(stones.length)], qty);
            }
            case "FLETCHER" -> {
                if (tier >= 2 && random.nextInt(8) == 0) {
                    yield new ItemStack(Material.BOW, 1);
                }
                yield new ItemStack(Material.ARROW, tier >= 3 ? 8 : 6);
            }
            case "BUTCHER" -> {
                Material cooked = switch (rawUsed) {
                    case BEEF -> Material.COOKED_BEEF;
                    case PORKCHOP -> Material.COOKED_PORKCHOP;
                    case CHICKEN -> Material.COOKED_CHICKEN;
                    case MUTTON -> Material.COOKED_MUTTON;
                    case RABBIT -> Material.COOKED_RABBIT;
                    default -> Material.COOKED_BEEF;
                };
                yield new ItemStack(cooked, tier >= 3 ? 4 : 3);
            }
            case "FISHERMAN" -> {
                if (tier >= 3 && random.nextInt(14) == 0) yield new ItemStack(Material.NAUTILUS_SHELL, 1);
                if (tier >= 2 && random.nextInt(16) == 0) yield new ItemStack(Material.NAME_TAG, 1);
                Material[] fish = {Material.COD, Material.SALMON, Material.COOKED_COD, Material.COOKED_SALMON};
                yield new ItemStack(fish[random.nextInt(fish.length)], tier >= 2 ? 3 : 2);
            }
            case "SHEPHERD" -> {
                Material[] wool = {Material.WHITE_WOOL, Material.RED_WOOL, Material.BLUE_WOOL,
                        Material.YELLOW_WOOL, Material.GREEN_WOOL, Material.WHITE_CARPET};
                yield new ItemStack(wool[random.nextInt(wool.length)], tier >= 3 ? 4 : 3);
            }
            case "LEATHERWORKER" -> {
                if (tier >= 3 && random.nextInt(12) == 0) yield new ItemStack(Material.SADDLE, 1);
                if (random.nextInt(3) == 0) yield new ItemStack(Material.ITEM_FRAME, 2);
                yield new ItemStack(Material.LEATHER, tier >= 2 ? 2 : 1);
            }
            case "CLERIC" -> {
                if (random.nextInt(3) == 0) {
                    yield createUsefulPotion();
                }
                yield new ItemStack(Material.EXPERIENCE_BOTTLE, tier >= 2 ? 3 : 2);
            }
            case "CARTOGRAPHER" -> {
                if (tier >= 3 && random.nextInt(10) == 0) yield new ItemStack(Material.SPYGLASS, 1);
                int r = random.nextInt(3);
                if (r == 0) yield new ItemStack(Material.MAP, 1);
                if (r == 1) yield new ItemStack(Material.COMPASS, 1);
                yield new ItemStack(Material.LANTERN, 2);
            }
            default -> new ItemStack(Material.PAPER, 1);
        };
    }

    private ItemStack createRandomEnchantedBook(int tier) {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK, 1);
        if (book.getItemMeta() instanceof EnchantmentStorageMeta meta) {
            Enchantment[] pool = {
                    Enchantment.UNBREAKING, Enchantment.EFFICIENCY, Enchantment.SHARPNESS,
                    Enchantment.PROTECTION, Enchantment.FEATHER_FALLING, Enchantment.LOOTING,
                    Enchantment.FORTUNE, Enchantment.POWER
            };
            Enchantment chosen = pool[random.nextInt(pool.length)];
            int maxLvl = Math.min(chosen.getMaxLevel(), tier >= 3 ? 3 : (tier == 2 ? 2 : 1));
            int lvl = 1 + random.nextInt(Math.max(1, maxLvl));
            meta.addStoredEnchant(chosen, lvl, true);
            book.setItemMeta(meta);
        }
        return book;
    }

    private ItemStack createUsefulPotion() {
        ItemStack potion = new ItemStack(Material.POTION, 1);
        if (potion.getItemMeta() instanceof PotionMeta meta) {
            PotionType[] types = {PotionType.HEALING, PotionType.SWIFTNESS, PotionType.FIRE_RESISTANCE, PotionType.NIGHT_VISION};
            meta.setBasePotionType(types[random.nextInt(types.length)]);
            potion.setItemMeta(meta);
        }
        return potion;
    }

    // ==================== Helpers ====================

    private String buildBedCardLine(Villager v) {
        if (sultanate != null) {
            Location bound = sultanate.getBoundBedLocation(v);
            if (bound != null) {
                return formatBedCardLine(true, bound.getBlockX() + ", " + bound.getBlockY() + ", " + bound.getBlockZ(), false);
            }
        }
        try {
            Location home = v.getMemory(MemoryKey.HOME);
            if (home != null && home.getWorld() != null) {
                if (!home.getWorld().isChunkLoaded(home.getBlockX() >> 4, home.getBlockZ() >> 4)
                        || SultanateModule.isBedMaterial(home.getBlock().getType())) {
                    return formatBedCardLine(false, home.getBlockX() + ", " + home.getBlockY() + ", " + home.getBlockZ(), true);
                }
            }
        } catch (Throwable ignored) {
        }
        return formatBedCardLine(false, null, false);
    }

    private Location pickReachableInteriorTarget(Location stationLoc, List<Location> interior,
                                                 Map<String, Long> unreachableUntil, long now) {
        if (interior != null && !interior.isEmpty()) {
            List<Location> candidates = new ArrayList<>();
            for (Location loc : interior) {
                if (loc == null || loc.getWorld() == null) continue;
                String key = serializeBlockLoc(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
                if (unreachableUntil.getOrDefault(key, 0L) <= now) {
                    candidates.add(loc);
                }
            }
            if (!candidates.isEmpty()) {
                return candidates.get(random.nextInt(candidates.size())).clone();
            }
        }
        return null;
    }

    private boolean isBlockBarrier(Block b) {
        if (b == null) return false;
        Material mat = b.getType();
        boolean isOpenDoorOrGate = b.getBlockData() instanceof Openable openable && openable.isOpen();
        return isBlockingBarrier(mat, mat.isSolid(), b.isPassable(), isOpenDoorOrGate);
    }

    private boolean hasClearLineToBlock(Location fromLoc, Location blockLoc) {
        if (fromLoc == null || blockLoc == null || fromLoc.getWorld() == null || !fromLoc.getWorld().equals(blockLoc.getWorld())) {
            return false;
        }
        World w = fromLoc.getWorld();
        int fx = fromLoc.getBlockX();
        int fy = fromLoc.getBlockY();
        int fz = fromLoc.getBlockZ();
        int tx = blockLoc.getBlockX();
        int ty = blockLoc.getBlockY();
        int tz = blockLoc.getBlockZ();
        if (fx == tx && fz == tz && Math.abs(fy - ty) <= 1) {
            return true;
        }

        double sx = fromLoc.getX();
        double sy = fromLoc.getY() + 1.05;
        double sz = fromLoc.getZ();
        double ex = tx + 0.5;
        double ey = ty + 0.5;
        double ez = tz + 0.5;

        for (int i = 1; i <= 5; i++) {
            double t = i / 6.0;
            int ix = (int) Math.floor(sx + (ex - sx) * t);
            int iy = (int) Math.floor(sy + (ey - sy) * t);
            int iz = (int) Math.floor(sz + (ez - sz) * t);
            if (ix == tx && iy == ty && iz == tz) continue;
            if (ix == fx && iz == fz && (iy == fy || iy == fy + 1)) continue;
            if (!w.isChunkLoaded(ix >> 4, iz >> 4)) return false;
            if (isBlockBarrier(w.getBlockAt(ix, iy, iz))) {
                return false;
            }
        }
        return true;
    }

    private boolean hasDirectAccess(Location villagerLoc, Location targetBlock, double maxHoriz, double maxVert) {
        if (villagerLoc == null || targetBlock == null || villagerLoc.getWorld() == null
                || !villagerLoc.getWorld().equals(targetBlock.getWorld())) {
            return false;
        }
        double dx = villagerLoc.getX() - (targetBlock.getBlockX() + 0.5);
        double dz = villagerLoc.getZ() - (targetBlock.getBlockZ() + 0.5);
        double horiz = Math.sqrt(dx * dx + dz * dz);
        double vert = Math.abs(villagerLoc.getY() - targetBlock.getBlockY());
        if (horiz > maxHoriz || vert > maxVert) {
            return false;
        }
        return canInteractWithBlock(horiz, vert, maxHoriz, maxVert, hasClearLineToBlock(villagerLoc, targetBlock));
    }

    private Location pickInteriorTarget(Location stationLoc, List<Location> interior) {
        if (interior != null && !interior.isEmpty()) {
            return interior.get(random.nextInt(interior.size())).clone();
        }
        int dx = random.nextInt(5) - 2;
        int dz = random.nextInt(5) - 2;
        return stationLoc.clone().add(dx, 0, dz);
    }

    private boolean isWaterOrIceBlock(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        Material m = loc.getBlock().getType();
        return m == Material.WATER || m == Material.ICE || m == Material.FROSTED_ICE;
    }

    private boolean isSafeStandBlock(Block feetBlock) {
        if (feetBlock == null || feetBlock.getWorld() == null) return false;
        World w = feetBlock.getWorld();
        int y = feetBlock.getY();
        if (y - 1 < w.getMinHeight() || y + 1 >= w.getMaxHeight()) return false;
        Block floor = feetBlock.getRelative(BlockFace.DOWN);
        Block head = feetBlock.getRelative(BlockFace.UP);
        return isSafeStandSpot(
                floor.getType(), floor.getType().isSolid(),
                feetBlock.getType(), feetBlock.isPassable(),
                head.getType(), head.isPassable()
        );
    }

    /**
     * Finds the nearest dry, non-hazardous standable block adjacent to a work block
     * (prevents Fishermen from jumping into water and Butchers/Armorers from stepping onto campfires/lava!).
     */
    private Location resolveSafeApproach(Location workBlock, Location referenceLoc) {
        if (workBlock == null || workBlock.getWorld() == null) return null;
        World w = workBlock.getWorld();
        int bx = workBlock.getBlockX();
        int by = workBlock.getBlockY();
        int bz = workBlock.getBlockZ();
        if (!w.isChunkLoaded(bx >> 4, bz >> 4)) return null;

        // If standing directly on this tile is already safe (e.g. a crop block on farmland)
        Block direct = w.getBlockAt(bx, by, bz);
        if (isSafeStandBlock(direct)) {
            return direct.getLocation();
        }
        // If target is farmland itself, standing on the air/crop block directly above it is ideal
        if (direct.getType() == Material.FARMLAND && by + 1 < w.getMaxHeight()) {
            Block above = w.getBlockAt(bx, by + 1, bz);
            if (isSafeStandBlock(above)) {
                return above.getLocation();
            }
        }

        Location ref = (referenceLoc != null && w.equals(referenceLoc.getWorld())) ? referenceLoc : workBlock;
        boolean waterTarget = isWaterOrIceBlock(workBlock);
        int range = waterTarget ? 2 : 1;
        Location best = null;
        double bestScore = Double.MAX_VALUE;
        for (int dx = -range; dx <= range; dx++) {
            for (int dz = -range; dz <= range; dz++) {
                if (dx == 0 && dz == 0) continue;
                int x = bx + dx;
                int z = bz + dz;
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                int minDy = waterTarget ? -2 : -1;
                int maxDy = waterTarget ? 2 : 1;
                for (int dy = minDy; dy <= maxDy; dy++) {
                    int y = by + dy;
                    if (y - 1 < w.getMinHeight() || y + 1 >= w.getMaxHeight()) continue;
                    Block candidate = w.getBlockAt(x, y, z);
                    if (!isSafeStandBlock(candidate)) continue;
                    Location standCenter = candidate.getLocation().add(0.5, 0.0, 0.5);
                    // Reject spots on the other side of glass panes, walls, fences, or closed doors!
                    if (!hasClearLineToBlock(standCenter, workBlock)) continue;
                    double targetPenalty = (dx * dx + dz * dz) * 2.0 + Math.abs(dy) * 0.8;
                    double refDist = standCenter.distanceSquared(ref);
                    double score = targetPenalty + refDist * 0.12;
                    if (score < bestScore) {
                        bestScore = score;
                        best = candidate.getLocation();
                    }
                }
            }
        }
        return best;
    }

    private void faceTarget(Villager v, Location target) {
        if (v == null || target == null || target.getWorld() == null || !target.getWorld().equals(v.getWorld())) return;
        Location vLoc = v.getLocation();
        double dx = (target.getBlockX() + 0.5) - vLoc.getX();
        double dz = (target.getBlockZ() + 0.5) - vLoc.getZ();
        if (dx * dx + dz * dz < 0.01) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        v.setRotation(yaw, 0.0f);
    }

    private void moveVillagerTo(Villager v, Location target, double speed) {
        if (target == null || target.getWorld() == null || !target.getWorld().equals(v.getWorld())) return;
        try {
            v.getPathfinder().moveTo(target.clone().add(0.5, 0.0, 0.5), speed);
        } catch (Throwable ignored) {
        }
    }

    private double horizontalDistSq(Location a, Location b) {
        if (a == null || b == null || a.getWorld() == null || !a.getWorld().equals(b.getWorld())) return Double.MAX_VALUE;
        double dx = a.getX() - (b.getBlockX() + 0.5);
        double dz = a.getZ() - (b.getBlockZ() + 0.5);
        return dx * dx + dz * dz;
    }

    private boolean isCloseEnough(Location a, Location b, double maxHoriz, double maxVert) {
        if (a == null || b == null || a.getWorld() == null || !a.getWorld().equals(b.getWorld())) return false;
        return isWithinReach(a.getX(), a.getY(), a.getZ(), b.getBlockX() + 0.5, b.getBlockY(), b.getBlockZ() + 0.5, maxHoriz, maxVert);
    }

    private Location resolveLoadedLocation(String raw) {
        String[] parts = parseBlockLoc(raw);
        if (parts == null) return null;
        World w = Bukkit.getWorld(parts[0]);
        if (w == null) return null;
        int x = Integer.parseInt(parts[1]);
        int y = Integer.parseInt(parts[2]);
        int z = Integer.parseInt(parts[3]);
        if (!w.isChunkLoaded(x >> 4, z >> 4)) return null;
        return new Location(w, x, y, z);
    }

    private Map<Material, Integer> countMaterials(Inventory inv) {
        Map<Material, Integer> counts = new HashMap<>();
        for (ItemStack it : inv.getContents()) {
            if (it == null || it.getType() == Material.AIR) continue;
            counts.merge(it.getType(), it.getAmount(), Integer::sum);
        }
        return counts;
    }

    private void consumeMaterial(Inventory inv, Material mat, int amount) {
        int left = amount;
        for (int i = 0; i < inv.getSize() && left > 0; i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || it.getType() != mat) continue;
            int take = Math.min(left, it.getAmount());
            if (take >= it.getAmount()) {
                inv.setItem(i, null);
            } else {
                it.setAmount(it.getAmount() - take);
            }
            left -= take;
        }
    }

    private boolean hasSpaceFor(Inventory inv, ItemStack item) {
        if (plugin instanceof KolbidjonPlugin kp && kp.getStackSizeModule() != null) {
            kp.getStackSizeModule().applyInventoryMaxStack(inv);
            kp.getStackSizeModule().normalizeItem(item);
        }
        if (inv.firstEmpty() != -1) return true;
        int remaining = item.getAmount();
        for (ItemStack it : inv.getContents()) {
            if (it != null && it.isSimilar(item)) {
                int space = Math.min(inv.getMaxStackSize(), it.getMaxStackSize()) - it.getAmount();
                if (space > 0) {
                    remaining -= space;
                    if (remaining <= 0) return true;
                }
            }
        }
        return false;
    }

    private String getVillagerProfKey(Villager v) {
        if (v == null || v.getProfession() == null) return "NONE";
        return v.getProfession().getKey().getKey().toUpperCase(Locale.ROOT);
    }

    private Villager.Profession resolveBukkitProfession(String profKey) {
        if (profKey == null) return null;
        return switch (profKey.toUpperCase(Locale.ROOT)) {
            case "LIBRARIAN" -> Villager.Profession.LIBRARIAN;
            case "FARMER" -> Villager.Profession.FARMER;
            case "ARMORER" -> Villager.Profession.ARMORER;
            case "WEAPONSMITH" -> Villager.Profession.WEAPONSMITH;
            case "TOOLSMITH" -> Villager.Profession.TOOLSMITH;
            case "MASON" -> Villager.Profession.MASON;
            case "FLETCHER" -> Villager.Profession.FLETCHER;
            case "BUTCHER" -> Villager.Profession.BUTCHER;
            case "FISHERMAN" -> Villager.Profession.FISHERMAN;
            case "SHEPHERD" -> Villager.Profession.SHEPHERD;
            case "LEATHERWORKER" -> Villager.Profession.LEATHERWORKER;
            case "CLERIC" -> Villager.Profession.CLERIC;
            case "CARTOGRAPHER" -> Villager.Profession.CARTOGRAPHER;
            default -> null;
        };
    }

    private String getVillagerDisplayName(Villager v) {
        String custom = v.getCustomName();
        if (custom != null && !custom.isBlank()) return custom;
        return "Житель";
    }

    private void playWorkSound(Location loc, String key, float volume, float pitch) {
        if (loc == null || loc.getWorld() == null || key == null) return;
        Sound s = switch (key) {
            case "ITEM_BOOK_PAGE_TURN" -> Sound.ITEM_BOOK_PAGE_TURN;
            case "ITEM_CROP_PLANT" -> Sound.ITEM_CROP_PLANT;
            case "BLOCK_ANVIL_USE" -> Sound.BLOCK_ANVIL_USE;
            case "BLOCK_GRINDSTONE_USE" -> Sound.BLOCK_GRINDSTONE_USE;
            case "BLOCK_SMITHING_TABLE_USE" -> Sound.BLOCK_SMITHING_TABLE_USE;
            case "UI_STONECUTTER_TAKE_RESULT" -> Sound.UI_STONECUTTER_TAKE_RESULT;
            case "ENTITY_ARROW_SHOOT" -> Sound.ENTITY_ARROW_SHOOT;
            case "BLOCK_SMOKER_SMOKE" -> Sound.BLOCK_SMOKER_SMOKE;
            case "ENTITY_FISHING_BOBBER_SPLASH" -> Sound.ENTITY_FISHING_BOBBER_SPLASH;
            case "UI_LOOM_TAKE_RESULT" -> Sound.UI_LOOM_TAKE_RESULT;
            case "ITEM_BUCKET_FILL" -> Sound.ITEM_BUCKET_FILL;
            case "BLOCK_BREWING_STAND_BREW" -> Sound.BLOCK_BREWING_STAND_BREW;
            case "UI_CARTOGRAPHY_TABLE_TAKE_RESULT" -> Sound.UI_CARTOGRAPHY_TABLE_TAKE_RESULT;
            default -> Sound.ENTITY_VILLAGER_WORK_LIBRARIAN;
        };
        loc.getWorld().playSound(loc, s, volume, pitch);
    }

    private String formatCoords(String raw) {
        String[] p = parseBlockLoc(raw);
        if (p == null) return raw;
        return p[1] + ", " + p[2] + ", " + p[3];
    }
}
