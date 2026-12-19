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
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Кремниевая долина, функциональные дата-центры, работающие маленькие жители-инженеры
 * (Baby Villagers с ageLock) и мемная экосистема (67 / SIX SEVEEEN, Голда, Коч братан,
 * Пантера, Колбиджон).
 */
public class SiliconValleyModule implements Listener, CommandExecutor, TabCompleter {

    public enum WorkerRole {
        SYSADMIN("sysadmin", "Сисадмин", "§b", "Чинит стойки и сбрасывает сбои"),
        CRYO_TECH("cryo", "Крио-техник", "§3", "Охлаждает серверы льдом"),
        CRYPTO_MINER("miner", "Майнер Голды", "§6", "Добывает Голду и кремниевые чипы"),
        MEME_DEV("meme", "Мем-инженер", "§d", "Кричит мемы и поднимает мораль");

        public final String key;
        public final String russianName;
        public final String color;
        public final String description;

        WorkerRole(String key, String russianName, String color, String description) {
            this.key = key;
            this.russianName = russianName;
            this.color = color;
            this.description = description;
        }

        public Villager.Profession visualProfession() {
            return switch (this) {
                case SYSADMIN -> Villager.Profession.LIBRARIAN;
                case CRYO_TECH -> Villager.Profession.CLERIC;
                case CRYPTO_MINER -> Villager.Profession.TOOLSMITH;
                case MEME_DEV -> Villager.Profession.FLETCHER;
            };
        }

        public WorkerRole next() {
            WorkerRole[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }

        public static WorkerRole fromKey(String raw) {
            if (raw == null) return null;
            String k = raw.trim().toLowerCase(Locale.ROOT);
            return switch (k) {
                case "sysadmin", "admin", "сисадмин", "админ" -> SYSADMIN;
                case "cryo", "cryo_tech", "cool", "крио", "охлаждение", "техник" -> CRYO_TECH;
                case "miner", "crypto", "crypto_miner", "golda", "майнер", "голда" -> CRYPTO_MINER;
                case "meme", "meme_dev", "dev", "мем", "мемер" -> MEME_DEV;
                default -> null;
            };
        }
    }

    public enum MemeId {
        SIX_SEVEN("67", "§b§l67 SIX SEVEEEN", Material.NAME_TAG,
                "Идеальная температура 67°C даёт +35% хешрейта и +25% Голды!"),
        GOLDA("golda", "§6§lГОЛДА", Material.GOLD_INGOT,
                "Валюта дата-центров Кремниевой долины. Обменивается на изумруды!"),
        KOCH_BRATAN("koch", "§e§lКОЧ БРАТАН", Material.CLOCK,
                "Боевой клич стартаперов: ускоряет работу малышей-инженеров!"),
        PANTHER("panther", "§8§lПАНТЕРА", Material.ECHO_SHARD,
                "Тихий холодный режим (<55°C + 3 льда): +15% КПД и ночной талисман."),
        KOLBIDJON("kolbidjon", "§2§lКОЛБИДЖОН", Material.AMETHYST_SHARD,
                "Чип Мастера Колбиджона навсегда усиливает дата-центр на +10% (до 3 шт.).");

        public final String key;
        public final String title;
        public final Material icon;
        public final String lore;

        MemeId(String key, String title, Material icon, String lore) {
            this.key = key;
            this.title = title;
            this.icon = icon;
            this.lore = lore;
        }

        public static MemeId fromKey(String raw) {
            if (raw == null) return null;
            String k = raw.trim().toLowerCase(Locale.ROOT);
            return switch (k) {
                case "67", "six", "sixseven", "sixseveeen", "сикс", "сикссевен" -> SIX_SEVEN;
                case "golda", "gold", "голда" -> GOLDA;
                case "koch", "bratan", "коч", "кочбратан", "братан" -> KOCH_BRATAN;
                case "panther", "пантера" -> PANTHER;
                case "kolbidjon", "колбиджон", "колб" -> KOLBIDJON;
                default -> null;
            };
        }
    }

    public static final class WorkerRecord {
        public final UUID workerId;
        public final UUID dcId;
        public String name;
        public WorkerRole role;
        public int xp;
        public double morale; // 0.5 .. 1.5
        public long coffeeBoostUntil; // System.currentTimeMillis()
        public double goldaContributed;
        public int phaseTick;
        public long lastMemeShoutAt;

        public WorkerRecord(UUID workerId, UUID dcId, String name, WorkerRole role) {
            this.workerId = workerId;
            this.dcId = dcId;
            this.name = name;
            this.role = role;
            this.xp = 0;
            this.morale = 1.0;
            this.coffeeBoostUntil = 0L;
            this.goldaContributed = 0.0;
            this.phaseTick = 0;
            this.lastMemeShoutAt = 0L;
        }
    }

    public static final class DataCenterRecord {
        public final UUID id;
        public final UUID ownerId;
        public String ownerName;
        public String name;
        public String worldName;
        public int x, y, z;
        public int tier; // 1..3
        public int rackCount;
        public int coolingBlocks;
        public double temperature;
        public double manualCoolBonus; // временное охлаждение льдом
        public double hashrate;
        public double accumulatedGolda;
        public double totalGoldaEarned;
        public long totalHashes;
        public int kolbidjonChips; // 0..3
        public long hypeBoostUntil; // Бейдж «67»
        public long memeInspireUntil; // Ежедневный /meme бафф
        public long createdAt;
        public long lastTickAt;
        public long lastScanAt;
        public UUID hologramId;
        public final List<UUID> workerIds = new ArrayList<>();

        public DataCenterRecord(UUID id, UUID ownerId, String ownerName, String name,
                                String worldName, int x, int y, int z) {
            this.id = id;
            this.ownerId = ownerId;
            this.ownerName = ownerName;
            this.name = name;
            this.worldName = worldName;
            this.x = x;
            this.y = y;
            this.z = z;
            this.tier = 1;
            this.rackCount = 4;
            this.coolingBlocks = 3;
            this.temperature = 67.0;
            this.manualCoolBonus = 0.0;
            this.hashrate = 0.0;
            this.accumulatedGolda = 0.0;
            this.totalGoldaEarned = 0.0;
            this.totalHashes = 0L;
            this.kolbidjonChips = 0;
            this.hypeBoostUntil = 0L;
            this.memeInspireUntil = 0L;
            this.createdAt = System.currentTimeMillis();
            this.lastTickAt = this.createdAt;
            this.lastScanAt = 0L;
        }

        public Location coreLocation() {
            World w = Bukkit.getWorld(worldName);
            return w == null ? null : new Location(w, x, y, z);
        }

        public boolean isCoreChunkLoaded() {
            World w = Bukkit.getWorld(worldName);
            return w != null && w.isChunkLoaded(x >> 4, z >> 4);
        }
    }

    // InventoryHolders for safe Paper 26.2 GUI handling
    private static final class SiliconMainHolder implements InventoryHolder {
        @Override public Inventory getInventory() { return null; }
    }

    private static final class DcMenuHolder implements InventoryHolder {
        final UUID dcId;
        DcMenuHolder(UUID dcId) { this.dcId = dcId; }
        @Override public Inventory getInventory() { return null; }
    }

    private static final class WorkerMenuHolder implements InventoryHolder {
        final UUID workerId;
        WorkerMenuHolder(UUID workerId) { this.workerId = workerId; }
        @Override public Inventory getInventory() { return null; }
    }

    private static final class MemeMenuHolder implements InventoryHolder {
        @Override public Inventory getInventory() { return null; }
    }

    private static final Set<Material> COOLING_BLOCKS = EnumSet.of(
            Material.ICE, Material.PACKED_ICE, Material.BLUE_ICE,
            Material.SNOW_BLOCK, Material.POWDER_SNOW
    );

    private static final Set<Material> RACK_BLOCKS = EnumSet.of(
            Material.OBSERVER, Material.DROPPER, Material.DISPENSER,
            Material.IRON_BLOCK, Material.COPPER_BULB, Material.EXPOSED_COPPER_BULB,
            Material.WEATHERED_COPPER_BULB, Material.OXIDIZED_COPPER_BULB,
            Material.REDSTONE_LAMP
    );

    private static final Set<Material> FEED_ITEMS = EnumSet.of(
            Material.COOKIE, Material.GOLDEN_CARROT, Material.APPLE,
            Material.PUMPKIN_PIE, Material.CAKE, Material.SWEET_BERRIES,
            Material.GLOW_BERRIES
    );

    private static final String[] BABY_WORKER_NAMES = {
            "Пашка", "Тимур", "Коч-Стажёр", "Мишаня", "Лёха",
            "Даня", "Сева", "Артур", "Богдан", "Никита",
            "Клим", "Голдик", "Пантерчик", "Чипик", "Байтик",
            "Кулер", "Сикс", "Севен", "Скриптик", "Котлин"
    };

    private static final Pattern STANDALONE_67 = Pattern.compile("(?<!\\d)67(?!\\d)");
    private static final Pattern COLOR_CODES = Pattern.compile("§[0-9a-fk-orA-FK-OR]");

    private static final Map<MemeId, String[]> MEME_PHRASES = Map.of(
            MemeId.SIX_SEVEN, new String[]{
                    "§b§l67! SIX SEVEEEN! §fТемпература на пике, кулеры поют!",
                    "§b§lSIX SEVEEEN! §fМалыш-сисадмин поднял аптайм до 67.67%!",
                    "§b§l67! §fНикто не знает почему 67, но Голда пошла быстрее!",
                    "§b§lSIX SEVEEEN, братан! §fЛовим идеальный режим 67°C!"
            },
            MemeId.GOLDA, new String[]{
                    "§6§lГОЛДА! §fГолда сама себя не нафармит!",
                    "§6§lГОЛДА ПОШЛА! §fСервера крутятся — голда мутится.",
                    "§6§lКурс голды: §fсегодня дороже, чем вчера — копите!",
                    "§6§lЗарплата в долине: §fпол-слитка голды и две печеньки."
            },
            MemeId.KOCH_BRATAN, new String[]{
                    "§e§lКОЧ, БРАТАН! §fНе спать — релиз в пятницу без отката!",
                    "§e§lКОЧ БРАТАН, §fподай синий лёд, стойка греется!",
                    "§e§lКоч, братан, §fмы только что задеплоили прямо в прод!",
                    "§e§lКОЧ! §fЕсли не падает — значит, ещё не запустили!"
            },
            MemeId.PANTHER, new String[]{
                    "§8§lПАНТЕРА! §fТихая как тень — дата-центр шепчет на 45°C.",
                    "§8§lРежим Пантеры: §fнулевой пинг, холодные стойки, быстрый кэш.",
                    "§8§lПантера в серверной! §fТсс, не разбуди кулеры.",
                    "§8§lЧёрная Пантера одобряет §fэтот кабель-менеджмент!"
            },
            MemeId.KOLBIDJON, new String[]{
                    "§2§lКОЛБИДЖОН! §fМастер Колбиджон проверил логи — багов ноль!",
                    "§2§lПередайте Колбиджону, §fчто наш кластер работает как часы!",
                    "§2§lЧип Колбиджона: §f+10% к халяльному аптайму сервера!",
                    "§2§lКолбиджон зашёл в долину — §fмалыши сразу побежали чинить стойки!"
            }
    );

    private final KolbidjonPlugin plugin;
    private final NamespacedKey workerPdcKey;
    private final NamespacedKey dcIdPdcKey;
    private final NamespacedKey corePdcKey;
    private final NamespacedKey chipRecipeKey;
    private final File dataFile;

    private final Map<UUID, DataCenterRecord> dataCenters = new LinkedHashMap<>();
    private final Map<UUID, WorkerRecord> workers = new LinkedHashMap<>();
    private final Map<UUID, Long> chatMemeCooldown = new ConcurrentHashMap<>();
    private final Map<UUID, Long> memeCmdCooldown = new HashMap<>();
    private final Map<UUID, Long> memeDailyBonusDay = new HashMap<>();
    private final Map<UUID, Long> pantherCharmCooldown = new HashMap<>();
    private final Random random = new Random();
    private BukkitTask tickTask;

    public SiliconValleyModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        this.workerPdcKey = new NamespacedKey(plugin, "silicon_worker");
        this.dcIdPdcKey = new NamespacedKey(plugin, "silicon_dc_id");
        this.corePdcKey = new NamespacedKey(plugin, "silicon_core");
        this.chipRecipeKey = new NamespacedKey(plugin, "recipe_silicon_chip");
        this.dataFile = new File(plugin.getDataFolder(), "silicon_valley.yml");
        loadData();
    }

    // ==================== Pure Static Logic (TDD-tested) ====================

    public static MemeId matchChatMeme(String message) {
        if (message == null || message.isBlank()) return null;
        String lower = message.toLowerCase(Locale.ROOT);
        if (lower.contains("six seven") || lower.contains("six seve")
                || lower.contains("сикс севен") || lower.contains("шесть семь")
                || STANDALONE_67.matcher(lower).find()) {
            return MemeId.SIX_SEVEN;
        }
        if (lower.contains("коч братан") || lower.contains("коч, братан")
                || lower.contains("koch bratan")) {
            return MemeId.KOCH_BRATAN;
        }
        if (lower.contains("колбиджон") || lower.contains("kolbidjon")) {
            return MemeId.KOLBIDJON;
        }
        if (lower.contains("пантер") || lower.contains("panther")) {
            return MemeId.PANTHER;
        }
        if (lower.contains("голд") || lower.contains("golda")) {
            return MemeId.GOLDA;
        }
        return null;
    }

    public static String pickMemePhrase(MemeId id, int seed) {
        if (id == null) return "";
        String[] pool = MEME_PHRASES.get(id);
        if (pool == null || pool.length == 0) return id.title;
        int idx = Math.floorMod(seed, pool.length);
        return pool[idx];
    }

    public static double computeTemperature(int tier, int rackCount, int coolingBlocks, int cryoWorkers, double boostHeat) {
        int clampedTier = Math.max(1, Math.min(3, tier));
        int racks = Math.max(0, rackCount);
        int cooling = Math.max(0, coolingBlocks);
        int cryo = Math.max(0, cryoWorkers);
        double heat = 28.0 + racks * (7.0 + (clampedTier - 1) * 2.5) + Math.max(0.0, boostHeat);
        double cool = cooling * 5.2 + cryo * 9.5;
        return Math.max(22.0, Math.min(120.0, heat - cool));
    }

    public static boolean isOverheated(double tempC) {
        return tempC >= 85.0;
    }

    public static boolean isSixSevenSweetSpot(double tempC) {
        return tempC >= 66.0 && tempC <= 68.0;
    }

    public static boolean isPantherMode(double tempC, int coolingBlocks) {
        return tempC <= 55.0 && coolingBlocks >= 3;
    }

    public static double computeHashrate(int tier, int rackCount, int workerCount, int sysadmins,
                                         double tempC, double morale, int kolbidjonChips, boolean hypeBoost) {
        int clampedTier = Math.max(1, Math.min(3, tier));
        int racks = Math.max(0, rackCount);
        if (racks == 0) return 0.0;
        double base = racks * (12.0 * clampedTier);
        double workerMult = 1.0 + Math.min(2.0, Math.max(0, workerCount) * 0.22 + Math.max(0, sysadmins) * 0.10);
        double tempMult;
        if (tempC >= 100.0) {
            tempMult = 0.15;
        } else if (tempC >= 85.0) {
            tempMult = 0.45;
        } else if (isSixSevenSweetSpot(tempC)) {
            tempMult = 1.35;
        } else if (tempC <= 55.0) {
            tempMult = 1.15;
        } else {
            tempMult = 1.0;
        }
        double clampedMorale = Math.max(0.5, Math.min(1.5, morale));
        double chipMult = 1.0 + Math.min(3, Math.max(0, kolbidjonChips)) * 0.10;
        double hypeMult = hypeBoost ? 1.40 : 1.0;
        return base * workerMult * tempMult * clampedMorale * chipMult * hypeMult;
    }

    public static double computeGoldaPerInterval(double hashrate, int minerCount, double tempC, double elapsedSeconds) {
        if (hashrate <= 0.0 || elapsedSeconds <= 0.0) return 0.0;
        double minerMult = 1.0 + Math.max(0, minerCount) * 0.18;
        double sixSevenMult = isSixSevenSweetSpot(tempC) ? 1.25 : 1.0;
        return (hashrate / 25.0) * minerMult * sixSevenMult * (elapsedSeconds / 60.0);
    }

    public static int computeEmeraldValue(double goldaAmount, int goldaPerEmerald) {
        if (goldaAmount <= 0.0) return 0;
        int rate = Math.max(1, goldaPerEmerald);
        return (int) Math.floor(goldaAmount / rate);
    }

    public static int tierUpgradeCostGolda(int currentTier) {
        return switch (currentTier) {
            case 1 -> 67;
            case 2 -> 167;
            default -> 9999;
        };
    }

    public static int tierUpgradeCostEmeralds(int currentTier) {
        return switch (currentTier) {
            case 1 -> 16;
            case 2 -> 32;
            default -> 9999;
        };
    }

    public static int maxWorkersForTier(int tier) {
        return switch (Math.max(1, Math.min(3, tier))) {
            case 1 -> 3;
            case 2 -> 6;
            default -> 10;
        };
    }

    public static int workerHireCostEmeralds(int currentCount) {
        return 8 + Math.max(0, currentCount) * 3;
    }

    public static int workerLevelFromXp(int xp) {
        if (xp >= 190) return 5;
        if (xp >= 110) return 4;
        if (xp >= 55) return 3;
        if (xp >= 20) return 2;
        return 1;
    }

    public static double workerLevelBonus(int level) {
        int clamped = Math.max(1, Math.min(5, level));
        return 1.0 + (clamped - 1) * 0.12;
    }

    public static String validateCampusName(String raw) {
        if (raw == null) return null;
        String clean = COLOR_CODES.matcher(raw).replaceAll("").trim();
        clean = clean.replaceAll("[\\r\\n\\t]", " ").replaceAll("\\s+", " ");
        if (clean.length() < 3) return null;
        if (clean.length() > 24) clean = clean.substring(0, 24).trim();
        return clean.length() >= 3 ? clean : null;
    }

    public static boolean isTooCloseToOtherDc(int x1, int y1, int z1, int x2, int y2, int z2, int minDist) {
        long dx = (long) x1 - x2;
        long dy = (long) y1 - y2;
        long dz = (long) z1 - z2;
        long minSq = (long) minDist * minDist;
        return (dx * dx + dy * dy + dz * dz) < minSq;
    }

    public static boolean isCoolingBlock(Material m) {
        return m != null && COOLING_BLOCKS.contains(m);
    }

    public static boolean isRackBlock(Material m) {
        return m != null && RACK_BLOCKS.contains(m);
    }

    public static boolean isFeedItem(Material m) {
        return m != null && FEED_ITEMS.contains(m);
    }

    public static String workerDisplayName(String baseName, WorkerRole role, int level) {
        String safeName = (baseName == null || baseName.isBlank()) ? "Стажёр" : baseName;
        WorkerRole safeRole = role == null ? WorkerRole.SYSADMIN : role;
        int lv = Math.max(1, Math.min(5, level));
        return safeRole.color + "§l" + safeName + " §7[" + safeRole.color + safeRole.russianName + " ур." + lv + "§7]";
    }

    // ==================== Lifecycle & Public Hooks ====================

    public boolean isSiliconWorker(Entity entity) {
        return entity instanceof Villager v &&
                v.getPersistentDataContainer().has(workerPdcKey, PersistentDataType.BYTE);
    }

    public void registerRecipes() {
        try {
            if (Bukkit.getRecipe(chipRecipeKey) != null) {
                Bukkit.removeRecipe(chipRecipeKey);
            }
            ItemStack result = createSiliconChip(2);
            ShapelessRecipe recipe = new ShapelessRecipe(chipRecipeKey, result);
            recipe.addIngredient(2, Material.REDSTONE);
            recipe.addIngredient(2, Material.QUARTZ);
            recipe.addIngredient(1, Material.COPPER_INGOT);
            Bukkit.addRecipe(recipe);
        } catch (Exception e) {
            plugin.getLogger().warning("Silicon chip recipe failed: " + e.getMessage());
        }
    }

    public void startTasks() {
        stopTasks();
        int tickSeconds = Math.max(2, plugin.getConfig().getInt("silicon.tick-seconds", 2));
        long periodTicks = 20L * tickSeconds;
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, periodTicks, periodTicks);
    }

    public void stopTasks() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
    }

    // ==================== Custom Items ====================

    public ItemStack createSiliconChip(int amount) {
        ItemStack item = new ItemStack(Material.QUARTZ, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§b§lКремниевый чип");
        meta.setLore(List.of(
                "§7Деталь из Кремниевой долины.",
                "§eShift+ПКМ §7по маленькому жителю рядом с ДЦ —",
                "§7нанять его в штат инженером!",
                "§8Крафт: 2 Редстоун + 2 Кварц + 1 Медь"
        ));
        meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, "silicon_chip");
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createGoldaIngot(int amount) {
        ItemStack item = new ItemStack(Material.GOLD_INGOT, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§6§lСлиток Голды");
        meta.setLore(List.of(
                "§7Намайнено маленькими жителями",
                "§7в дата-центрах Кремниевой долины.",
                "§e«Голда сама себя не нафармит!»",
                "§8Обмен в /silicon: 10 Голды → 1 Изумруд"
        ));
        meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, "silicon_golda");
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createBadge67() {
        ItemStack item = new ItemStack(Material.NAME_TAG, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§b§lБейдж «67 SIX SEVEEEN»");
        meta.setLore(List.of(
                "§fЛегендарный мем Кремниевой долины.",
                "§eПКМ: §7запускает Хайп-разгон (+40% хешрейта)",
                "§7ближайшего дата-центра на §b67 секунд§7!",
                "§8Падает при режиме ровно 67°C или за 67 Голды."
        ));
        meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, "badge_67");
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createPantherCharm() {
        ItemStack item = new ItemStack(Material.ECHO_SHARD, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§8§lТалисман Пантеры");
        meta.setLore(List.of(
                "§7Дух бесшумных серверов (<55°C).",
                "§eПКМ: §7Скорость II + Ночное зрение на 45 сек",
                "§8Кулдаун: 60 сек."
        ));
        meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, "panther_charm");
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createKolbidjonChip() {
        ItemStack item = new ItemStack(Material.AMETHYST_SHARD, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§2§lЧип Колбиджона");
        meta.setLore(List.of(
                "§aЛичный эталонный процессор Мастера.",
                "§eПКМ по ядру ДЦ: §7навсегда §a+10% §7к эффективности!",
                "§8Максимум 3 чипа на один дата-центр."
        ));
        meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, "kolbidjon_chip");
        item.setItemMeta(meta);
        return item;
    }

    private String getSpecialTag(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(plugin.getSpecialItemKey(), PersistentDataType.STRING);
    }

    // ==================== Simulation Tick ====================

    private void tickAll() {
        if (!plugin.getConfig().getBoolean("silicon.enabled", true)) return;
        if (Bukkit.getOnlinePlayers().isEmpty() || dataCenters.isEmpty()) return;

        long now = System.currentTimeMillis();
        for (DataCenterRecord dc : dataCenters.values()) {
            if (!dc.isCoreChunkLoaded()) {
                dc.lastTickAt = now;
                continue;
            }
            double elapsedSec = Math.min(15.0, Math.max(0.5, (now - dc.lastTickAt) / 1000.0));
            dc.lastTickAt = now;

            Location core = dc.coreLocation();
            if (core == null) continue;

            // Rescan racks & cooling blocks every 12s to stay ultra-lightweight on 2GB RAM
            if (now - dc.lastScanAt > 12_000L) {
                scanDcBlocks(dc, core);
                dc.lastScanAt = now;
            }

            // Decay manual ice-cooling bonus gradually
            dc.manualCoolBonus = Math.max(0.0, dc.manualCoolBonus - elapsedSec * 0.35);

            // Tally live baby workers & run their tiny behaviors
            int activeWorkers = 0;
            int sysadmins = 0;
            int cryoTechs = 0;
            int miners = 0;
            int memeDevs = 0;
            double moraleSum = 0.0;
            double levelMultSum = 0.0;

            List<UUID> missing = new ArrayList<>();
            for (UUID wid : new ArrayList<>(dc.workerIds)) {
                WorkerRecord wr = workers.get(wid);
                if (wr == null) {
                    missing.add(wid);
                    continue;
                }
                Entity ent = Bukkit.getEntity(wid);
                if (!(ent instanceof Villager v) || v.isDead()) {
                    // Only treat missing if chunk is loaded (prevents losing unloaded villagers)
                    continue;
                }
                if (!v.isAdult()) {
                    v.setAgeLock(true);
                } else {
                    v.setBaby();
                    v.setAgeLock(true);
                }

                activeWorkers++;
                int lv = workerLevelFromXp(wr.xp);
                double lvBonus = workerLevelBonus(lv);
                double coffeeMult = wr.coffeeBoostUntil > now ? 1.5 : 1.0;
                levelMultSum += lvBonus * coffeeMult;

                // Subtle morale drift based on overheating
                if (isOverheated(dc.temperature)) {
                    wr.morale = Math.max(0.6, wr.morale - 0.008);
                } else if (isSixSevenSweetSpot(dc.temperature) || isPantherMode(dc.temperature, dc.coolingBlocks)) {
                    wr.morale = Math.min(1.45, wr.morale + 0.01);
                }
                moraleSum += wr.morale;

                switch (wr.role) {
                    case SYSADMIN -> sysadmins++;
                    case CRYO_TECH -> cryoTechs++;
                    case CRYPTO_MINER -> miners++;
                    case MEME_DEV -> memeDevs++;
                }

                // Passive XP trickle while working
                if (wr.phaseTick % 12 == 0) {
                    wr.xp = Math.min(500, wr.xp + 1);
                    String wantedName = workerDisplayName(wr.name, wr.role, workerLevelFromXp(wr.xp));
                    if (!wantedName.equals(v.getCustomName())) {
                        v.setCustomName(wantedName);
                    }
                }

                tickWorkerBehavior(dc, core, v, wr, now);
                wr.phaseTick++;
            }
            if (!missing.isEmpty()) {
                dc.workerIds.removeAll(missing);
            }

            double avgMorale = activeWorkers > 0 ? moraleSum / activeWorkers : 1.0;
            if (dc.memeInspireUntil > now) {
                avgMorale = Math.min(1.5, avgMorale + 0.25);
            }
            if (memeDevs > 0) {
                avgMorale = Math.min(1.5, avgMorale + Math.min(0.25, memeDevs * 0.10));
            }

            double boostHeat = (dc.hypeBoostUntil > now ? 6.0 : 0.0) + (dc.memeInspireUntil > now ? 2.5 : 0.0);
            double targetTemp = computeTemperature(dc.tier, dc.rackCount, dc.coolingBlocks, cryoTechs, boostHeat) - dc.manualCoolBonus;
            targetTemp = Math.max(22.0, Math.min(120.0, targetTemp));
            dc.temperature = dc.temperature + (targetTemp - dc.temperature) * 0.25;

            boolean hypeActive = dc.hypeBoostUntil > now;
            double hr = computeHashrate(dc.tier, dc.rackCount, activeWorkers, sysadmins,
                    dc.temperature, avgMorale, dc.kolbidjonChips, hypeActive);
            if (activeWorkers > 0) {
                double avgLvMult = levelMultSum / activeWorkers;
                hr *= (0.85 + avgLvMult * 0.25);
            }
            dc.hashrate = hr;
            dc.totalHashes += Math.round(hr * elapsedSec);

            double goldaDelta = computeGoldaPerInterval(hr, miners, dc.temperature, elapsedSec);
            dc.accumulatedGolda += goldaDelta;
            dc.totalGoldaEarned += goldaDelta;

            if (activeWorkers > 0 && goldaDelta > 0.0) {
                double share = goldaDelta / activeWorkers;
                for (UUID wid : dc.workerIds) {
                    WorkerRecord wr = workers.get(wid);
                    if (wr != null) wr.goldaContributed += share;
                }
            }

            // Rare meme drops during ticks in special thermal states!
            if (isSixSevenSweetSpot(dc.temperature) && random.nextDouble() < 0.004) {
                Player owner = Bukkit.getPlayer(dc.ownerId);
                if (owner != null && owner.isOnline() && owner.getWorld().equals(core.getWorld())
                        && owner.getLocation().distanceSquared(core) < 40 * 40) {
                    giveOrDrop(owner, createBadge67());
                    owner.sendMessage("§b§l[67 SIX SEVEEEN] §fВаш дата-центр §e" + dc.name + " §fпоймал идеальные 67°C и выбил §bБейдж «67»§f!");
                    owner.playSound(owner.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
                }
            }
            if (miners > 0 && random.nextDouble() < 0.006 * miners) {
                Player owner = Bukkit.getPlayer(dc.ownerId);
                if (owner != null && owner.isOnline() && owner.getWorld().equals(core.getWorld())
                        && owner.getLocation().distanceSquared(core) < 32 * 32) {
                    giveOrDrop(owner, createSiliconChip(1));
                    owner.sendMessage("§6§l[Дата-центр] §fМалыш-майнер выкопал §bКремниевый чип §fв §e" + dc.name + "§f!");
                }
            }

            // Particles for thermal state
            World w = core.getWorld();
            if (w != null) {
                if (isOverheated(dc.temperature)) {
                    w.spawnParticle(Particle.LARGE_SMOKE, core.clone().add(0.5, 1.4, 0.5), 4, 0.5, 0.3, 0.5, 0.02);
                    w.spawnParticle(Particle.FLAME, core.clone().add(0.5, 1.1, 0.5), 2, 0.6, 0.2, 0.6, 0.01);
                } else if (isSixSevenSweetSpot(dc.temperature)) {
                    w.spawnParticle(Particle.ELECTRIC_SPARK, core.clone().add(0.5, 1.5, 0.5), 5, 0.8, 0.4, 0.8, 0.02);
                } else if (isPantherMode(dc.temperature, dc.coolingBlocks)) {
                    w.spawnParticle(Particle.SNOWFLAKE, core.clone().add(0.5, 1.5, 0.5), 3, 0.7, 0.3, 0.7, 0.01);
                }
            }

            updateHologram(dc, core, activeWorkers);
        }
    }

    private void tickWorkerBehavior(DataCenterRecord dc, Location core, Villager v, WorkerRecord wr, long now) {
        Location vLoc = v.getLocation();
        double distSq = vLoc.distanceSquared(core);

        // Return smoothly if wandered out of the campus
        if (distSq > 40 * 40) {
            v.teleport(core.clone().add(1.5, 0.0, 1.5));
        } else if (distSq > 12 * 12) {
            v.getPathfinder().moveTo(core.clone().add(1.5, 0.0, 1.5), 1.0);
        } else if (wr.phaseTick % 3 == 0) {
            double rx = (random.nextDouble() - 0.5) * 6.0;
            double rz = (random.nextDouble() - 0.5) * 6.0;
            Location spot = core.clone().add(rx + 0.5, 0.0, rz + 0.5);
            if (spot.getBlock().isPassable()) {
                double speed = wr.coffeeBoostUntil > now ? 1.15 : 0.85;
                v.getPathfinder().moveTo(spot, speed);
            }
        }

        World w = v.getWorld();
        Location head = vLoc.clone().add(0, 1.1, 0);
        switch (wr.role) {
            case SYSADMIN -> {
                if (wr.phaseTick % 2 == 0) {
                    w.spawnParticle(Particle.ELECTRIC_SPARK, head, 3, 0.2, 0.15, 0.2, 0.01);
                }
            }
            case CRYO_TECH -> {
                if (wr.phaseTick % 2 == 0) {
                    w.spawnParticle(Particle.SNOWFLAKE, head, 3, 0.25, 0.15, 0.25, 0.01);
                }
            }
            case CRYPTO_MINER -> {
                if (wr.phaseTick % 2 == 0) {
                    w.spawnParticle(Particle.WAX_ON, head, 2, 0.2, 0.15, 0.2, 0.01);
                }
            }
            case MEME_DEV -> {
                if (now - wr.lastMemeShoutAt > 90_000L && wr.phaseTick > 4) {
                    wr.lastMemeShoutAt = now;
                    MemeId[] all = MemeId.values();
                    MemeId picked = all[random.nextInt(all.length)];
                    String phrase = pickMemePhrase(picked, random.nextInt(100));
                    boolean heard = false;
                    for (Player p : w.getPlayers()) {
                        if (p.getLocation().distanceSquared(vLoc) <= 20 * 20) {
                            p.sendMessage("§d[" + wr.name + "]: " + phrase);
                            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.4f, 1.3f);
                            heard = true;
                        }
                    }
                    if (heard) {
                        w.spawnParticle(Particle.NOTE, head, 4, 0.3, 0.2, 0.3, 0.5);
                        if (picked == MemeId.KOCH_BRATAN) {
                            dc.memeInspireUntil = Math.max(dc.memeInspireUntil, now + 45_000L);
                        }
                    }
                }
            }
        }
    }

    private void scanDcBlocks(DataCenterRecord dc, Location core) {
        World w = core.getWorld();
        if (w == null) return;
        int racks = 0;
        int cooling = 0;
        int cx = core.getBlockX();
        int cy = core.getBlockY();
        int cz = core.getBlockZ();
        for (int dx = -6; dx <= 6; dx++) {
            for (int dy = -2; dy <= 4; dy++) {
                for (int dz = -6; dz <= 6; dz++) {
                    Material m = w.getBlockAt(cx + dx, cy + dy, cz + dz).getType();
                    if (isRackBlock(m)) racks++;
                    else if (isCoolingBlock(m)) cooling++;
                }
            }
        }
        dc.rackCount = Math.max(0, racks);
        dc.coolingBlocks = Math.max(0, cooling);
    }

    private void updateHologram(DataCenterRecord dc, Location core, int activeWorkers) {
        World w = core.getWorld();
        if (w == null) return;
        TextDisplay td = null;
        if (dc.hologramId != null) {
            Entity e = Bukkit.getEntity(dc.hologramId);
            if (e instanceof TextDisplay existing && !existing.isDead()) {
                td = existing;
            }
        }
        if (td == null) {
            td = w.spawn(core.clone().add(0.5, 2.35, 0.5), TextDisplay.class, entity -> {
                entity.setBillboard(Display.Billboard.CENTER);
                entity.setShadowed(true);
                entity.setDefaultBackground(false);
                entity.setBackgroundColor(Color.fromARGB(130, 12, 24, 38));
                entity.setPersistent(true);
            });
            dc.hologramId = td.getUniqueId();
        }
        String tempColor = isOverheated(dc.temperature) ? "§c"
                : (isSixSevenSweetSpot(dc.temperature) ? "§b§l"
                : (isPantherMode(dc.temperature, dc.coolingBlocks) ? "§3" : "§e"));
        String badge = isSixSevenSweetSpot(dc.temperature) ? " §b[67!]"
                : (isOverheated(dc.temperature) ? " §c[ПЕРЕГРЕВ!]"
                : (isPantherMode(dc.temperature, dc.coolingBlocks) ? " §8[ПАНТЕРА]" : ""));
        String text = "§b§l" + dc.name + " §7(Ур." + dc.tier + ")" + badge + "\n"
                + tempColor + String.format(Locale.US, "%.1f°C", dc.temperature)
                + " §7| §a" + String.format(Locale.US, "%.0f H/s", dc.hashrate)
                + " §7| §6" + String.format(Locale.US, "%.1f Голды", dc.accumulatedGolda) + "\n"
                + "§7Малышей: §f" + activeWorkers + "/" + maxWorkersForTier(dc.tier)
                + " §7| Стойки: §f" + dc.rackCount + " §7| Лёд: §b" + dc.coolingBlocks;
        td.setText(text);
    }

    // ==================== World Structure Builder ====================

    private void buildDataCenterStructure(Location core, int tier) {
        World w = core.getWorld();
        if (w == null) return;
        int cx = core.getBlockX();
        int cy = core.getBlockY();
        int cz = core.getBlockZ();

        // Clear interior & build sleek Silicon Valley glass-and-quartz campus (11x6x11)
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                // Foundation slab (prevents floating)
                setSafe(w, cx + dx, cy - 2, cz + dz, Material.POLISHED_ANDESITE);
                boolean border = Math.abs(dx) == 5 || Math.abs(dz) == 5;
                boolean innerCross = dx == 0 || dz == 0;
                Material floorMat = border ? Material.DEEPSLATE_TILES
                        : (innerCross ? Material.CYAN_CONCRETE : Material.SMOOTH_QUARTZ);
                setSafe(w, cx + dx, cy - 1, cz + dz, floorMat);

                for (int dy = 0; dy <= 4; dy++) {
                    if (dy == 4) {
                        // Roof with neon sea lantern ring
                        boolean roofGlow = (Math.abs(dx) == 3 && Math.abs(dz) <= 3)
                                || (Math.abs(dz) == 3 && Math.abs(dx) <= 3);
                        Material roofMat = border ? Material.DEEPSLATE_TILES
                                : (roofGlow ? Material.SEA_LANTERN : Material.QUARTZ_BLOCK);
                        if (tier >= 3 && Math.abs(dx) == 4 && Math.abs(dz) == 4) roofMat = Material.BEACON;
                        setSafe(w, cx + dx, cy + dy, cz + dz, roofMat);
                    } else if (border) {
                        boolean corner = Math.abs(dx) == 5 && Math.abs(dz) == 5;
                        boolean door = (dz == 5 && Math.abs(dx) <= 1 && dy <= 2);
                        if (door) {
                            setSafe(w, cx + dx, cy + dy, cz + dz, Material.AIR);
                        } else if (corner) {
                            setSafe(w, cx + dx, cy + dy, cz + dz, dy == 2 ? Material.SEA_LANTERN : Material.DEEPSLATE_TILES);
                        } else if (dy == 0) {
                            setSafe(w, cx + dx, cy + dy, cz + dz, Material.SMOOTH_QUARTZ);
                        } else {
                            setSafe(w, cx + dx, cy + dy, cz + dz, Material.LIGHT_BLUE_STAINED_GLASS);
                        }
                    } else {
                        setSafe(w, cx + dx, cy + dy, cz + dz, Material.AIR);
                    }
                }
            }
        }

        // Cooling columns (ice blocks)
        Material iceMat = tier >= 2 ? Material.BLUE_ICE : Material.PACKED_ICE;
        int[][] iceSpots = {{-4, -4}, {4, -4}, {-4, 4}, {4, 4}};
        for (int[] s : iceSpots) {
            setSafe(w, cx + s[0], cy, cz + s[1], iceMat);
            setSafe(w, cx + s[0], cy + 1, cz + s[1], iceMat);
            if (tier >= 2) {
                setSafe(w, cx + s[0], cy + 2, cz + s[1], Material.PACKED_ICE);
            }
        }

        // Server racks (observers + iron blocks + copper bulbs)
        int[][] rackCols = {{-3, -2}, {-3, 0}, {3, -2}, {3, 0}};
        for (int[] r : rackCols) {
            setSafe(w, cx + r[0], cy, cz + r[1], Material.IRON_BLOCK);
            setSafe(w, cx + r[0], cy + 1, cz + r[1], Material.OBSERVER);
            setSafe(w, cx + r[0], cy + 2, cz + r[1], Material.REDSTONE_LAMP);
        }
        if (tier >= 2) {
            int[][] tier2Racks = {{-3, 2}, {3, 2}};
            for (int[] r : tier2Racks) {
                setSafe(w, cx + r[0], cy, cz + r[1], Material.IRON_BLOCK);
                setSafe(w, cx + r[0], cy + 1, cz + r[1], Material.COPPER_BULB);
            }
        }
        if (tier >= 3) {
            int[][] tier3Racks = {{-2, -3}, {2, -3}, {0, -3}};
            for (int[] r : tier3Racks) {
                setSafe(w, cx + r[0], cy, cz + r[1], Material.IRON_BLOCK);
                setSafe(w, cx + r[0], cy + 1, cz + r[1], Material.OBSERVER);
                setSafe(w, cx + r[0], cy + 2, cz + r[1], Material.SEA_LANTERN);
            }
        }

        // Central data center core (interactive LODESTONE)
        setSafe(w, cx, cy - 1, cz, Material.SEA_LANTERN);
        setSafe(w, cx, cy, cz, Material.LODESTONE);
    }

    private void setSafe(World w, int x, int y, int z, Material m) {
        Block b = w.getBlockAt(x, y, z);
        if (b.getType() != m) {
            b.setType(m, false);
        }
    }

    // ==================== Baby Villager Spawning & Binding ====================

    private WorkerRecord spawnBabyWorker(DataCenterRecord dc, WorkerRole role, String customName) {
        Location core = dc.coreLocation();
        if (core == null || core.getWorld() == null) return null;
        World w = core.getWorld();
        Location spawnLoc = core.clone().add(1.5 + (random.nextDouble() - 0.5) * 1.5, 0.1, 1.5 + (random.nextDouble() - 0.5) * 1.5);
        String name = customName != null ? customName : BABY_WORKER_NAMES[random.nextInt(BABY_WORKER_NAMES.length)];
        Villager v = (Villager) w.spawnEntity(spawnLoc, EntityType.VILLAGER);
        setupBabyWorkerEntity(v, dc.id, name, role, 0);
        WorkerRecord wr = new WorkerRecord(v.getUniqueId(), dc.id, name, role);
        workers.put(wr.workerId, wr);
        dc.workerIds.add(wr.workerId);
        saveData();
        return wr;
    }

    private void setupBabyWorkerEntity(Villager v, UUID dcId, String name, WorkerRole role, int xp) {
        v.setBaby();
        v.setAgeLock(true);
        v.setProfession(role.visualProfession());
        v.setVillagerLevel(1);
        v.setPersistent(true);
        v.setRemoveWhenFarAway(false);
        v.setInvulnerable(true);
        v.setCustomName(workerDisplayName(name, role, workerLevelFromXp(xp)));
        v.setCustomNameVisible(true);
        PersistentDataContainer pdc = v.getPersistentDataContainer();
        pdc.set(workerPdcKey, PersistentDataType.BYTE, (byte) 1);
        pdc.set(dcIdPdcKey, PersistentDataType.STRING, dcId.toString());
    }

    // ==================== Lookup Helpers ====================

    private DataCenterRecord findDcAtCore(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        String wn = loc.getWorld().getName();
        int bx = loc.getBlockX(), by = loc.getBlockY(), bz = loc.getBlockZ();
        for (DataCenterRecord dc : dataCenters.values()) {
            if (dc.worldName.equals(wn) && dc.x == bx && dc.y == by && dc.z == bz) {
                return dc;
            }
        }
        return null;
    }

    private DataCenterRecord findNearestDc(Location loc, UUID ownerFilter, double maxDist) {
        if (loc == null || loc.getWorld() == null) return null;
        String wn = loc.getWorld().getName();
        DataCenterRecord best = null;
        double bestSq = maxDist * maxDist;
        for (DataCenterRecord dc : dataCenters.values()) {
            if (!dc.worldName.equals(wn)) continue;
            if (ownerFilter != null && !dc.ownerId.equals(ownerFilter)) continue;
            double dx = dc.x - loc.getX();
            double dy = dc.y - loc.getY();
            double dz = dc.z - loc.getZ();
            double sq = dx * dx + dy * dy + dz * dz;
            if (sq <= bestSq) {
                bestSq = sq;
                best = dc;
            }
        }
        return best;
    }

    private List<DataCenterRecord> getPlayerDcs(UUID playerId) {
        List<DataCenterRecord> list = new ArrayList<>();
        for (DataCenterRecord dc : dataCenters.values()) {
            if (dc.ownerId.equals(playerId)) list.add(dc);
        }
        return list;
    }

    private int countEmeralds(Player p) {
        int total = 0;
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && it.getType() == Material.EMERALD) total += it.getAmount();
        }
        return total;
    }

    private boolean takeEmeralds(Player p, int amount) {
        if (amount <= 0) return true;
        if (countEmeralds(p) < amount) return false;
        int left = amount;
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length && left > 0; i++) {
            ItemStack it = contents[i];
            if (it != null && it.getType() == Material.EMERALD) {
                int take = Math.min(left, it.getAmount());
                left -= take;
                if (take >= it.getAmount()) contents[i] = null;
                else it.setAmount(it.getAmount() - take);
            }
        }
        p.getInventory().setContents(contents);
        return true;
    }

    private int countSpecial(Player p, String tag) {
        int total = 0;
        for (ItemStack it : p.getInventory().getContents()) {
            if (tag.equals(getSpecialTag(it))) total += it.getAmount();
        }
        return total;
    }

    private boolean takeSpecial(Player p, String tag, int amount) {
        if (amount <= 0) return true;
        if (countSpecial(p, tag) < amount) return false;
        int left = amount;
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length && left > 0; i++) {
            ItemStack it = contents[i];
            if (tag.equals(getSpecialTag(it))) {
                int take = Math.min(left, it.getAmount());
                left -= take;
                if (take >= it.getAmount()) contents[i] = null;
                else it.setAmount(it.getAmount() - take);
            }
        }
        p.getInventory().setContents(contents);
        return true;
    }

    private void giveOrDrop(Player p, ItemStack item) {
        Map<Integer, ItemStack> left = p.getInventory().addItem(item);
        for (ItemStack rem : left.values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), rem);
        }
    }

    // ==================== GUIs ====================

    public void openMainMenu(Player p) {
        Inventory inv = Bukkit.createInventory(new SiliconMainHolder(), 45, "§b§lКремниевая долина");
        fillGlass(inv, Material.CYAN_STAINED_GLASS_PANE);

        List<DataCenterRecord> mine = getPlayerDcs(p.getUniqueId());
        int slot = 10;
        for (DataCenterRecord dc : mine) {
            if (slot > 16) break;
            inv.setItem(slot++, makeItem(Material.LODESTONE,
                    "§b§l" + dc.name + " §7(Ур." + dc.tier + ")",
                    List.of(
                            "§7Координаты: §f" + dc.x + ", " + dc.y + ", " + dc.z,
                            "§7Температура: §e" + String.format(Locale.US, "%.1f°C", dc.temperature),
                            "§7Хешрейт: §a" + String.format(Locale.US, "%.0f H/s", dc.hashrate),
                            "§7Голда: §6" + String.format(Locale.US, "%.1f", dc.accumulatedGolda),
                            "§7Малышей-инженеров: §f" + dc.workerIds.size() + "/" + maxWorkersForTier(dc.tier),
                            "",
                            "§eКлик: §fоткрыть управление ДЦ"
                    )));
        }
        if (mine.isEmpty()) {
            inv.setItem(13, makeItem(Material.QUARTZ_BLOCK,
                    "§a§lПостроить первый дата-центр",
                    List.of(
                            "§7Первый дата-центр — §aбесплатно§7!",
                            "§7В комплекте идёт §b1 малыш-стажёр§7,",
                            "§7стеклянный кампус, стойки и лёд.",
                            "",
                            "§eКлик: §fпостроить прямо здесь!"
                    )));
        }

        inv.setItem(28, makeItem(Material.EMERALD_BLOCK,
                "§a§lНовый дата-центр",
                List.of(
                        "§7Построить новый ДЦ прямо на месте.",
                        "§7Первый — §aбесплатно§7, далее — §a" + plugin.getConfig().getInt("silicon.second-dc-emeralds", 24) + " изумр.",
                        "§eКоманда: §f/silicon build <название>"
                )));
        inv.setItem(30, makeItem(Material.NAME_TAG,
                "§d§lМем-архив",
                List.of(
                        "§fВсе мемы Кремниевой долины:",
                        "§b67 SIX SEVEEEN §7• §6Голда §7• §eКоч братан",
                        "§8Пантера §7• §2Колбиджон",
                        "",
                        "§eКлик: §fоткрыть мемы и магазин!"
                )));
        inv.setItem(32, makeItem(Material.QUARTZ,
                "§b§lКупить 2 Кремниевых чипа",
                List.of(
                        "§7Цена: §a4 изумруда",
                        "§7Нужны для найма диких малышей-жителей",
                        "§7(Shift+ПКМ чипом по малышу рядом с ДЦ)."
                )));
        inv.setItem(34, makeItem(Material.AMETHYST_SHARD,
                "§2§lЧип Колбиджона",
                List.of(
                        "§7Цена: §6120 Голды (слитками) §7+ §a16 изумрудов",
                        "§7Навсегда даёт §a+10% §7к эффективности ДЦ",
                        "§7(максимум 3 шт. на один дата-центр)."
                )));

        p.openInventory(inv);
    }

    public void openDcMenu(Player p, DataCenterRecord dc) {
        Inventory inv = Bukkit.createInventory(new DcMenuHolder(dc.id), 45, "§b§lДЦ: §f" + dc.name);
        fillGlass(inv, Material.LIGHT_BLUE_STAINED_GLASS_PANE);

        String stateLine = isOverheated(dc.temperature) ? "§c⚠ ПЕРЕГРЕВ! Положите лёд рядом"
                : (isSixSevenSweetSpot(dc.temperature) ? "§b★ РЕЖИМ 67 SIX SEVEEEN! (+35% H/s, +25% Голда)"
                : (isPantherMode(dc.temperature, dc.coolingBlocks) ? "§8★ РЕЖИМ ПАНТЕРЫ! (+15% H/s)" : "§aСтабильная работа"));

        inv.setItem(4, makeItem(Material.LODESTONE,
                "§b§l" + dc.name + " §7(Ур." + dc.tier + ")",
                List.of(
                        stateLine,
                        "§7Координаты: §f" + dc.x + ", " + dc.y + ", " + dc.z,
                        "§7Температура: §e" + String.format(Locale.US, "%.1f°C", dc.temperature),
                        "§7Хешрейт: §a" + String.format(Locale.US, "%.1f H/s", dc.hashrate),
                        "§7Накоплено Голды: §6" + String.format(Locale.US, "%.2f", dc.accumulatedGolda),
                        "§7Всего добыто: §6" + String.format(Locale.US, "%.1f", dc.totalGoldaEarned),
                        "§7Стойки: §f" + dc.rackCount + " §7| Охлаждение: §b" + dc.coolingBlocks,
                        "§7Чипы Колбиджона: §2" + dc.kolbidjonChips + "/3"
                )));

        int rate = Math.max(1, plugin.getConfig().getInt("silicon.golda-per-emerald", 10));
        int goldaBars = (int) Math.floor(dc.accumulatedGolda);
        int emValue = computeEmeraldValue(dc.accumulatedGolda, rate);

        inv.setItem(19, makeItem(Material.GOLD_INGOT,
                "§6§lЗабрать Голду (" + goldaBars + " слитков)",
                List.of(
                        "§7Вывести накопленную Голду",
                        "§7в физические §6Слитки Голды§7.",
                        "§eКлик: §fзабрать §6" + goldaBars + " шт."
                )));
        inv.setItem(20, makeItem(Material.EMERALD,
                "§a§lОбменять в изумруды (" + emValue + " изумр.)",
                List.of(
                        "§7Курс: §6" + rate + " Голды §7= §a1 изумруд",
                        "§eКлик: §fобменять всё накопленное!"
                )));

        int hireCost = workerHireCostEmeralds(dc.workerIds.size());
        inv.setItem(22, makeItem(Material.VILLAGER_SPAWN_EGG,
                "§e§lНанять малыша-инженера",
                List.of(
                        "§7Штат: §f" + dc.workerIds.size() + "/" + maxWorkersForTier(dc.tier),
                        "§7Цена: §a" + hireCost + " изумрудов",
                        "§7Спавнит вечно маленького жителя (ageLock)",
                        "§7со случайной ролью!"
                )));

        inv.setItem(24, makeItem(Material.BLUE_ICE,
                "§3§lЭкстренное охлаждение (-18°C)",
                List.of(
                        "§7Цена: §b1 блок Льда / Плотного / Синего льда",
                        "§7Или просто §eПКМ льдом §7по ядру ДЦ!"
                )));

        if (dc.tier < 3) {
            int upGolda = tierUpgradeCostGolda(dc.tier);
            int upEm = tierUpgradeCostEmeralds(dc.tier);
            inv.setItem(25, makeItem(Material.BEACON,
                    "§a§lАпгрейд до Уровня " + (dc.tier + 1),
                    List.of(
                            "§7Цена: §6" + upGolda + " Голды §7(на балансе ДЦ)",
                            "§7+ §a" + upEm + " изумрудов",
                            "§7Достраивает стойки, синий лёд и",
                            "§7увеличивает лимит малышей до §f" + maxWorkersForTier(dc.tier + 1) + "!"
                    )));
        } else {
            inv.setItem(25, makeItem(Material.NETHER_STAR,
                    "§6§lМаксимальный уровень (Гиперскейлер)",
                    List.of("§7Этот дата-центр прокачан до максимума!")));
        }

        // Row of tiny worker cards
        int wSlot = 28;
        for (UUID wid : dc.workerIds) {
            if (wSlot > 34) break;
            WorkerRecord wr = workers.get(wid);
            if (wr == null) continue;
            int lv = workerLevelFromXp(wr.xp);
            inv.setItem(wSlot++, makeItem(Material.PLAYER_HEAD,
                    workerDisplayName(wr.name, wr.role, lv),
                    List.of(
                            "§7Роль: " + wr.role.color + wr.role.russianName,
                            "§7" + wr.role.description,
                            "§7XP: §f" + wr.xp + " §7| Мораль: §e" + Math.round(wr.morale * 100) + "%",
                            "§7Добыл Голды: §6" + String.format(Locale.US, "%.1f", wr.goldaContributed),
                            "",
                            "§eКлик: §fсменить роль / управление"
                    )));
        }

        inv.setItem(40, makeItem(Material.ARROW, "§7← Назад в Кремниевую долину", List.of()));
        p.openInventory(inv);
    }

    public void openWorkerMenu(Player p, WorkerRecord wr) {
        Inventory inv = Bukkit.createInventory(new WorkerMenuHolder(wr.workerId), 27, "§e§lМалыш: §f" + wr.name);
        fillGlass(inv, Material.GRAY_STAINED_GLASS_PANE);
        int lv = workerLevelFromXp(wr.xp);
        inv.setItem(4, makeItem(Material.VILLAGER_SPAWN_EGG,
                workerDisplayName(wr.name, wr.role, lv),
                List.of(
                        "§7" + wr.role.description,
                        "§7Уровень: §f" + lv + "/5 §7(XP: " + wr.xp + ")",
                        "§7Бонус: §a+" + Math.round((workerLevelBonus(lv) - 1.0) * 100) + "%",
                        "§7Мораль: §e" + Math.round(wr.morale * 100) + "%",
                        "§7Вклад в Голду: §6" + String.format(Locale.US, "%.1f", wr.goldaContributed)
                )));

        WorkerRole[] roles = WorkerRole.values();
        int[] slots = {10, 12, 14, 16};
        Material[] icons = {Material.REDSTONE, Material.BLUE_ICE, Material.GOLD_INGOT, Material.JUKEBOX};
        for (int i = 0; i < roles.length; i++) {
            WorkerRole r = roles[i];
            boolean current = r == wr.role;
            inv.setItem(slots[i], makeItem(icons[i],
                    r.color + "§l" + r.russianName + (current ? " §a✔" : ""),
                    List.of(
                            "§7" + r.description,
                            current ? "§aТекущая роль" : "§eКлик: перевести на эту роль!"
                    )));
        }
        inv.setItem(22, makeItem(Material.COOKIE,
                "§6§lКофе-брейк (1 печенька)",
                List.of("§7+10 XP, мораль 100% и буст ×1.5 на 2 мин!")));
        inv.setItem(26, makeItem(Material.ARROW, "§7← Назад к ДЦ", List.of()));
        p.openInventory(inv);
    }

    public void openMemeMenu(Player p) {
        Inventory inv = Bukkit.createInventory(new MemeMenuHolder(), 27, "§d§lМемы Кремниевой долины");
        fillGlass(inv, Material.MAGENTA_STAINED_GLASS_PANE);
        int[] slots = {10, 11, 13, 15, 16};
        MemeId[] ids = MemeId.values();
        for (int i = 0; i < ids.length; i++) {
            MemeId m = ids[i];
            String extra = switch (m) {
                case SIX_SEVEN -> "§eКлик: §fкупить Бейдж «67» (§667 Голды слитками§f)";
                case PANTHER -> "§eКлик: §fкупить Талисман Пантеры (§690 Голды слитками§f)";
                case KOLBIDJON -> "§eКлик: §fкупить Чип Колбиджона (§6120 Голды + 16 изумр.§f)";
                default -> "§eКлик: §fвыдать случайную мем-фразу!";
            };
            inv.setItem(slots[i], makeItem(m.icon, m.title, List.of("§7" + m.lore, "", extra)));
        }
        inv.setItem(22, makeItem(Material.ARROW, "§7← Назад в Кремниевую долину", List.of()));
        p.openInventory(inv);
    }

    private void fillGlass(Inventory inv, Material pane) {
        ItemStack glass = makeItem(pane, " ", List.of());
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, glass);
        }
    }

    private ItemStack makeItem(Material mat, String name, List<String> lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            if (!lore.isEmpty()) meta.setLore(lore);
            it.setItemMeta(meta);
        }
        return it;
    }

    // ==================== Event Handlers ====================

    @EventHandler(ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (holder instanceof SiliconMainHolder || holder instanceof DcMenuHolder
                || holder instanceof WorkerMenuHolder || holder instanceof MemeMenuHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (!(holder instanceof SiliconMainHolder || holder instanceof DcMenuHolder
                || holder instanceof WorkerMenuHolder || holder instanceof MemeMenuHolder)) {
            return;
        }
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getSlot();

        if (holder instanceof SiliconMainHolder) {
            List<DataCenterRecord> mine = getPlayerDcs(p.getUniqueId());
            if (slot >= 10 && slot <= 16) {
                int idx = slot - 10;
                if (idx < mine.size()) {
                    openDcMenu(p, mine.get(idx));
                } else if (mine.isEmpty() && slot == 13) {
                    p.closeInventory();
                    handleBuildCommand(p, "Кремний-1");
                }
            } else if (slot == 28) {
                p.closeInventory();
                handleBuildCommand(p, "Стартап-" + (mine.size() + 1));
            } else if (slot == 30) {
                openMemeMenu(p);
            } else if (slot == 32) {
                if (takeEmeralds(p, 4)) {
                    giveOrDrop(p, createSiliconChip(2));
                    p.sendMessage("§b§l[Кремниевая долина] §fКуплено §b2 Кремниевых чипа§f!");
                    p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f);
                } else {
                    p.sendMessage("§cНужно 4 изумруда!");
                }
            } else if (slot == 34) {
                buyKolbidjonChip(p);
            }
            return;
        }

        if (holder instanceof DcMenuHolder dm) {
            DataCenterRecord dc = dataCenters.get(dm.dcId);
            if (dc == null) {
                p.closeInventory();
                return;
            }
            boolean ownerOrOp = dc.ownerId.equals(p.getUniqueId()) || p.hasPermission("kolbidjon.admin");
            if (slot == 40) {
                openMainMenu(p);
                return;
            }
            if (!ownerOrOp) {
                p.sendMessage("§cЭто чужой дата-центр!");
                return;
            }
            if (slot == 19) {
                int bars = (int) Math.floor(dc.accumulatedGolda);
                if (bars <= 0) {
                    p.sendMessage("§eПока нет ни одного полного слитка Голды.");
                    return;
                }
                dc.accumulatedGolda -= bars;
                int give = bars;
                while (give > 0) {
                    int stack = Math.min(64, give);
                    giveOrDrop(p, createGoldaIngot(stack));
                    give -= stack;
                }
                p.sendMessage("§6§l[ГОЛДА] §fВыведено §6" + bars + " Слитков Голды§f!");
                p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.9f, 1.2f);
                saveData();
                openDcMenu(p, dc);
            } else if (slot == 20) {
                int rate = Math.max(1, plugin.getConfig().getInt("silicon.golda-per-emerald", 10));
                int em = computeEmeraldValue(dc.accumulatedGolda, rate);
                if (em <= 0) {
                    p.sendMessage("§eНужно минимум " + rate + " Голды для обмена на 1 изумруд.");
                    return;
                }
                dc.accumulatedGolda -= (double) em * rate;
                giveOrDrop(p, new ItemStack(Material.EMERALD, em));
                p.sendMessage("§a§l[Биржа] §fОбменено на §a" + em + " изумр. §7(курс " + rate + ":1)");
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
                saveData();
                openDcMenu(p, dc);
            } else if (slot == 22) {
                int max = maxWorkersForTier(dc.tier);
                if (dc.workerIds.size() >= max) {
                    p.sendMessage("§cДостигнут лимит малышей (" + max + "). Прокачайте дата-центр!");
                    return;
                }
                int cost = workerHireCostEmeralds(dc.workerIds.size());
                if (!p.isOp() && !takeEmeralds(p, cost)) {
                    p.sendMessage("§cДля найма нужно §a" + cost + " изумрудов§c.");
                    return;
                }
                WorkerRole role = WorkerRole.values()[random.nextInt(WorkerRole.values().length)];
                WorkerRecord wr = spawnBabyWorker(dc, role, null);
                if (wr != null) {
                    p.sendMessage("§a§l[Найм] §fПринят малыш " + wr.role.color + wr.name + " §7(" + wr.role.russianName + ")§f!");
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 0.9f, 1.5f);
                }
                openDcMenu(p, dc);
            } else if (slot == 24) {
                if (consumeOneCoolingBlock(p)) {
                    applyEmergencyCool(p, dc);
                    openDcMenu(p, dc);
                } else {
                    p.sendMessage("§cНужен хотя бы 1 блок льда, плотного или синего льда!");
                }
            } else if (slot == 25 && dc.tier < 3) {
                int upG = tierUpgradeCostGolda(dc.tier);
                int upE = tierUpgradeCostEmeralds(dc.tier);
                if (!p.isOp() && (dc.accumulatedGolda < upG || countEmeralds(p) < upE)) {
                    p.sendMessage("§cНужно §6" + upG + " Голды §cна балансе ДЦ и §a" + upE + " изумрудов§c!");
                    return;
                }
                if (!p.isOp()) {
                    dc.accumulatedGolda -= upG;
                    takeEmeralds(p, upE);
                }
                dc.tier++;
                Location core = dc.coreLocation();
                if (core != null) {
                    buildDataCenterStructure(core, dc.tier);
                    scanDcBlocks(dc, core);
                    core.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, core.clone().add(0.5, 1.5, 0.5), 35, 1.5, 1.0, 1.5, 0.2);
                }
                p.sendMessage("§a§l[АПГРЕЙД] §fДата-центр §b" + dc.name + " §fулучшен до §eУровня " + dc.tier + "§f!");
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.1f);
                saveData();
                openDcMenu(p, dc);
            } else if (slot >= 28 && slot <= 34) {
                int idx = slot - 28;
                if (idx < dc.workerIds.size()) {
                    WorkerRecord wr = workers.get(dc.workerIds.get(idx));
                    if (wr != null) openWorkerMenu(p, wr);
                }
            }
            return;
        }

        if (holder instanceof WorkerMenuHolder wm) {
            WorkerRecord wr = workers.get(wm.workerId);
            if (wr == null) {
                p.closeInventory();
                return;
            }
            DataCenterRecord dc = dataCenters.get(wr.dcId);
            if (slot == 26) {
                if (dc != null) openDcMenu(p, dc);
                else openMainMenu(p);
                return;
            }
            int[] roleSlots = {10, 12, 14, 16};
            WorkerRole[] roles = WorkerRole.values();
            for (int i = 0; i < roleSlots.length; i++) {
                if (slot == roleSlots[i]) {
                    wr.role = roles[i];
                    Entity ent = Bukkit.getEntity(wr.workerId);
                    if (ent instanceof Villager v) {
                        v.setProfession(wr.role.visualProfession());
                        v.setCustomName(workerDisplayName(wr.name, wr.role, workerLevelFromXp(wr.xp)));
                    }
                    p.sendMessage("§aМалыш §f" + wr.name + " §aтеперь " + wr.role.color + wr.role.russianName + "§a!");
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_CELEBRATE, 0.8f, 1.5f);
                    saveData();
                    openWorkerMenu(p, wr);
                    return;
                }
            }
            if (slot == 22) {
                if (p.getInventory().containsAtLeast(new ItemStack(Material.COOKIE), 1)) {
                    p.getInventory().removeItem(new ItemStack(Material.COOKIE, 1));
                    feedWorker(p, wr);
                    openWorkerMenu(p, wr);
                } else {
                    p.sendMessage("§cНужна хотя бы 1 печенька!");
                }
            }
            return;
        }

        if (holder instanceof MemeMenuHolder) {
            if (slot == 22) {
                openMainMenu(p);
                return;
            }
            if (slot == 10) {
                if (takeSpecial(p, "silicon_golda", 67)) {
                    giveOrDrop(p, createBadge67());
                    p.sendMessage("§b§l[67 SIX SEVEEEN] §fПолучен §bБейдж «67»§f!");
                    p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.4f);
                } else {
                    p.sendMessage("§cНужно 67 Слитков Голды в инвентаре!");
                }
            } else if (slot == 15) {
                if (takeSpecial(p, "silicon_golda", 90)) {
                    giveOrDrop(p, createPantherCharm());
                    p.sendMessage("§8§l[ПАНТЕРА] §fПолучен §8Талисман Пантеры§f!");
                    p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 0.8f);
                } else {
                    p.sendMessage("§cНужно 90 Слитков Голды в инвентаре!");
                }
            } else if (slot == 16) {
                buyKolbidjonChip(p);
            } else if (slot == 11) {
                p.sendMessage(pickMemePhrase(MemeId.GOLDA, random.nextInt(100)));
            } else if (slot == 13) {
                p.sendMessage(pickMemePhrase(MemeId.KOCH_BRATAN, random.nextInt(100)));
            }
        }
    }

    private void buyKolbidjonChip(Player p) {
        if (countSpecial(p, "silicon_golda") < 120 || countEmeralds(p) < 16) {
            p.sendMessage("§cНужно §6120 Слитков Голды §cи §a16 изумрудов§c!");
            return;
        }
        takeSpecial(p, "silicon_golda", 120);
        takeEmeralds(p, 16);
        giveOrDrop(p, createKolbidjonChip());
        p.sendMessage("§2§l[КОЛБИДЖОН] §fПолучен §2Чип Колбиджона§f! ПКМ по ядру ДЦ для +10%!");
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
    }

    private boolean consumeOneCoolingBlock(Player p) {
        for (Material m : COOLING_BLOCKS) {
            if (p.getInventory().containsAtLeast(new ItemStack(m), 1)) {
                p.getInventory().removeItem(new ItemStack(m, 1));
                return true;
            }
        }
        return false;
    }

    private void applyEmergencyCool(Player p, DataCenterRecord dc) {
        dc.manualCoolBonus = Math.min(45.0, dc.manualCoolBonus + 18.0);
        dc.temperature = Math.max(22.0, dc.temperature - 18.0);
        Location core = dc.coreLocation();
        if (core != null) {
            core.getWorld().spawnParticle(Particle.CLOUD, core.clone().add(0.5, 1.2, 0.5), 18, 0.7, 0.5, 0.7, 0.04);
            core.getWorld().playSound(core, Sound.BLOCK_FIRE_EXTINGUISH, 0.8f, 1.3f);
        }
        p.sendMessage("§3§l[Охлаждение] §fСброшено §b-18°C§f! Сейчас в §e" + dc.name + "§f: §b"
                + String.format(Locale.US, "%.1f°C", dc.temperature));
    }

    private void feedWorker(Player p, WorkerRecord wr) {
        long now = System.currentTimeMillis();
        wr.xp = Math.min(500, wr.xp + 10);
        wr.morale = Math.min(1.5, Math.max(1.0, wr.morale + 0.35));
        wr.coffeeBoostUntil = Math.max(wr.coffeeBoostUntil, now + 120_000L);
        Entity ent = Bukkit.getEntity(wr.workerId);
        if (ent instanceof Villager v) {
            v.getWorld().spawnParticle(Particle.HEART, v.getLocation().add(0, 1.2, 0), 6, 0.3, 0.2, 0.3, 0.05);
            v.getWorld().playSound(v.getLocation(), Sound.ENTITY_GENERIC_EAT, 0.8f, 1.4f);
            v.setCustomName(workerDisplayName(wr.name, wr.role, workerLevelFromXp(wr.xp)));
        }
        p.sendMessage("§6§l[Кофе-брейк] §fМалыш §e" + wr.name + " §fдоволен! +10 XP, скорость ×1.5 на 2 мин!");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof Villager v)) return;
        Player p = event.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        String tag = getSpecialTag(hand);

        // Existing baby worker interaction
        if (isSiliconWorker(v)) {
            event.setCancelled(true);
            WorkerRecord wr = workers.get(v.getUniqueId());
            if (wr == null) {
                p.sendMessage("§cЭтот малыш потерял привязку к дата-центру.");
                return;
            }
            if (hand != null && isFeedItem(hand.getType())) {
                hand.setAmount(hand.getAmount() - 1);
                feedWorker(p, wr);
                return;
            }
            if (p.isSneaking()) {
                openWorkerMenu(p, wr);
            } else {
                p.sendMessage(workerDisplayName(wr.name, wr.role, workerLevelFromXp(wr.xp))
                        + " §7— " + wr.role.description + " §8(Shift+ПКМ — меню, еда — кофе-брейк)");
            }
            return;
        }

        // Convert any wild baby villager into a Silicon Valley intern with a silicon chip!
        if (!v.isAdult() && "silicon_chip".equals(tag) && p.isSneaking()) {
            event.setCancelled(true);
            DataCenterRecord dc = findNearestDc(v.getLocation(), p.getUniqueId(), 32.0);
            if (dc == null) {
                p.sendMessage("§cРядом (в радиусе 32 бл.) нет вашего дата-центра!");
                return;
            }
            if (dc.workerIds.size() >= maxWorkersForTier(dc.tier)) {
                p.sendMessage("§cВ дата-центре §e" + dc.name + " §cдостигнут лимит малышей!");
                return;
            }
            hand.setAmount(hand.getAmount() - 1);
            WorkerRole role = WorkerRole.values()[random.nextInt(WorkerRole.values().length)];
            String name = BABY_WORKER_NAMES[random.nextInt(BABY_WORKER_NAMES.length)];
            setupBabyWorkerEntity(v, dc.id, name, role, 0);
            WorkerRecord wr = new WorkerRecord(v.getUniqueId(), dc.id, name, role);
            workers.put(wr.workerId, wr);
            dc.workerIds.add(wr.workerId);
            v.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, v.getLocation().add(0, 1.0, 0), 12, 0.3, 0.3, 0.3, 0.05);
            v.getWorld().playSound(v.getLocation(), Sound.ENTITY_VILLAGER_YES, 0.9f, 1.5f);
            p.sendMessage("§a§l[Стажёр принят!] §fМалыш " + role.color + name + " §7(" + role.russianName + ") §fтеперь работает в §b" + dc.name + "§f!");
            saveData();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_BLOCK && action != Action.RIGHT_CLICK_AIR) return;

        Player p = event.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        String tag = getSpecialTag(hand);

        // Right-click DC core block
        if (action == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
            DataCenterRecord dc = findDcAtCore(event.getClickedBlock().getLocation());
            if (dc != null) {
                event.setCancelled(true);
                if (hand != null && isCoolingBlock(hand.getType())) {
                    hand.setAmount(hand.getAmount() - 1);
                    applyEmergencyCool(p, dc);
                    return;
                }
                if ("kolbidjon_chip".equals(tag)) {
                    if (dc.kolbidjonChips >= 3) {
                        p.sendMessage("§eВ этом ДЦ уже установлено 3/3 Чипов Колбиджона!");
                        return;
                    }
                    hand.setAmount(hand.getAmount() - 1);
                    dc.kolbidjonChips++;
                    saveData();
                    p.getWorld().spawnParticle(Particle.ENCHANT, event.getClickedBlock().getLocation().add(0.5, 1.4, 0.5), 25, 0.5, 0.5, 0.5, 0.2);
                    p.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.9f, 1.3f);
                    p.sendMessage("§2§l[КОЛБИДЖОН] §fУстановлен Чип Колбиджона (§a" + dc.kolbidjonChips + "/3§f, навсегда +10%!)");
                    return;
                }
                openDcMenu(p, dc);
                return;
            }
        }

        // Badge 67 activation
        if ("badge_67".equals(tag)) {
            event.setCancelled(true);
            DataCenterRecord dc = findNearestDc(p.getLocation(), p.getUniqueId(), 48.0);
            if (dc == null) {
                p.sendMessage("§cПодойдите к своему дата-центру (в радиусе 48 бл.)!");
                return;
            }
            hand.setAmount(hand.getAmount() - 1);
            long now = System.currentTimeMillis();
            dc.hypeBoostUntil = Math.max(dc.hypeBoostUntil, now + 67_000L);
            p.sendMessage("§b§l[67 SIX SEVEEEN!] §fХайп-разгон §e" + dc.name + " §fна §b67 секунд§f (+40% H/s)!");
            p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.9f, 1.3f);
            p.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, p.getLocation().add(0, 1.2, 0), 25, 0.7, 0.5, 0.7, 0.08);
            saveData();
            return;
        }

        // Panther Charm activation
        if ("panther_charm".equals(tag)) {
            event.setCancelled(true);
            long now = System.currentTimeMillis();
            long next = pantherCharmCooldown.getOrDefault(p.getUniqueId(), 0L);
            if (now < next) {
                long left = (next - now + 999) / 1000;
                p.sendMessage("§8[Пантера] §7Перезарядка: " + left + " сек.");
                return;
            }
            pantherCharmCooldown.put(p.getUniqueId(), now + 60_000L);
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 45, 1, false, true));
            p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 20 * 45, 0, false, true));
            p.playSound(p.getLocation(), Sound.ENTITY_CAT_PURREOW, 0.9f, 0.6f);
            p.sendMessage("§8§l[ПАНТЕРА] §fТы движешься бесшумно, как дата-центр на 45°C!");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCoreBreak(BlockBreakEvent event) {
        DataCenterRecord dc = findDcAtCore(event.getBlock().getLocation());
        if (dc == null) return;
        Player p = event.getPlayer();
        if (!dc.ownerId.equals(p.getUniqueId()) && !p.hasPermission("kolbidjon.admin")) {
            event.setCancelled(true);
            p.sendMessage("§cЭто ядро чужого дата-центра §e" + dc.name + "§c!");
            return;
        }
        // Owner dismantled core: clean up hologram & remove DC record safely
        if (dc.hologramId != null) {
            Entity e = Bukkit.getEntity(dc.hologramId);
            if (e != null) e.remove();
        }
        dataCenters.remove(dc.id);
        for (UUID wid : dc.workerIds) {
            workers.remove(wid);
            Entity we = Bukkit.getEntity(wid);
            if (we instanceof Villager v) {
                v.getPersistentDataContainer().remove(workerPdcKey);
                v.getPersistentDataContainer().remove(dcIdPdcKey);
                v.setInvulnerable(false);
            }
        }
        saveData();
        p.sendMessage("§e[Дата-центр] §fДЦ §b" + dc.name + " §fразобран. Малыши-жители освобождены!");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChatMeme(AsyncPlayerChatEvent event) {
        if (!plugin.getConfig().getBoolean("silicon.chat-meme-reactions", true)) return;
        MemeId meme = matchChatMeme(event.getMessage());
        if (meme == null) return;
        Player p = event.getPlayer();
        long now = System.currentTimeMillis();
        long cdMs = plugin.getConfig().getLong("silicon.chat-meme-cooldown-seconds", 45L) * 1000L;
        long next = chatMemeCooldown.getOrDefault(p.getUniqueId(), 0L);
        if (now < next) return;
        chatMemeCooldown.put(p.getUniqueId(), now + cdMs);

        String reply = pickMemePhrase(meme, random.nextInt(100));
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            p.sendMessage("§8[Долина] " + reply);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.45f, meme == MemeId.SIX_SEVEN ? 1.67f : 1.2f);
        });
    }

    // ==================== Commands ====================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmdName = command.getName().toLowerCase(Locale.ROOT);
        if (cmdName.equals("meme")) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage(pickMemePhrase(MemeId.SIX_SEVEN, random.nextInt(100)));
                return true;
            }
            handleMemeCommand(p, args.length > 0 ? args[0] : null);
            return true;
        }

        if (!(sender instanceof Player p)) {
            sender.sendMessage("Команда доступна только игрокам. Всего дата-центров: " + dataCenters.size());
            return true;
        }
        if (args.length == 0) {
            openMainMenu(p);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "build", "create", "новый", "построить" -> {
                String rawName = args.length >= 2
                        ? String.join(" ", Arrays.copyOfRange(args, 1, args.length))
                        : ("Кремний-" + (getPlayerDcs(p.getUniqueId()).size() + 1));
                handleBuildCommand(p, rawName);
            }
            case "list", "список" -> {
                if (dataCenters.isEmpty()) {
                    p.sendMessage("§eВ Кремниевой долине пока нет дата-центров. Построй первый: §f/silicon build <название>");
                    return true;
                }
                p.sendMessage("§b§l=== Дата-центры Кремниевой долины ===");
                for (DataCenterRecord dc : dataCenters.values()) {
                    p.sendMessage("§7• §b" + dc.name + " §7(" + dc.ownerName + ", Ур." + dc.tier + ") — §f"
                            + dc.x + ", " + dc.y + ", " + dc.z + " §7| §e"
                            + String.format(Locale.US, "%.1f°C", dc.temperature)
                            + " §7| §6" + String.format(Locale.US, "%.1f Голды", dc.accumulatedGolda)
                            + " §7| малышей: §f" + dc.workerIds.size());
                }
            }
            case "status", "статус" -> {
                DataCenterRecord dc = findNearestDc(p.getLocation(), null, 64.0);
                if (dc == null) {
                    p.sendMessage("§cРядом нет дата-центров. Список: /silicon list");
                    return true;
                }
                openDcMenu(p, dc);
            }
            case "hire", "нанять" -> {
                DataCenterRecord dc = findNearestDc(p.getLocation(), p.getUniqueId(), 48.0);
                if (dc == null) {
                    p.sendMessage("§cПодойдите к своему дата-центру!");
                    return true;
                }
                int max = maxWorkersForTier(dc.tier);
                if (dc.workerIds.size() >= max) {
                    p.sendMessage("§cЛимит малышей (" + max + ") достигнут!");
                    return true;
                }
                WorkerRole role = args.length >= 2 ? WorkerRole.fromKey(args[1]) : null;
                if (role == null) role = WorkerRole.values()[random.nextInt(WorkerRole.values().length)];
                int cost = workerHireCostEmeralds(dc.workerIds.size());
                if (!p.isOp() && !takeEmeralds(p, cost)) {
                    p.sendMessage("§cДля найма нужно §a" + cost + " изумрудов§c.");
                    return true;
                }
                WorkerRecord wr = spawnBabyWorker(dc, role, null);
                if (wr != null) {
                    p.sendMessage("§a§l[Найм] §fМалыш " + role.color + wr.name + " §7(" + role.russianName + ") §fприступил к работе!");
                }
            }
            case "claim", "голда", "забрать" -> {
                DataCenterRecord dc = findNearestDc(p.getLocation(), p.getUniqueId(), 64.0);
                if (dc == null) {
                    p.sendMessage("§cРядом нет вашего дата-центра!");
                    return true;
                }
                int bars = (int) Math.floor(dc.accumulatedGolda);
                if (bars <= 0) {
                    p.sendMessage("§eПока нет целых слитков Голды.");
                    return true;
                }
                dc.accumulatedGolda -= bars;
                int give = bars;
                while (give > 0) {
                    int st = Math.min(64, give);
                    giveOrDrop(p, createGoldaIngot(st));
                    give -= st;
                }
                saveData();
                p.sendMessage("§6§l[ГОЛДА] §fПолучено §6" + bars + " Слитков Голды§f!");
            }
            case "meme", "мем" -> handleMemeCommand(p, args.length >= 2 ? args[1] : null);
            case "items" -> {
                if (!p.hasPermission("kolbidjon.admin")) {
                    p.sendMessage("§cТолько для OP!");
                    return true;
                }
                giveOrDrop(p, createSiliconChip(8));
                giveOrDrop(p, createGoldaIngot(64));
                giveOrDrop(p, createBadge67());
                giveOrDrop(p, createPantherCharm());
                giveOrDrop(p, createKolbidjonChip());
                p.sendMessage("§aВыдан тестовый набор предметов Кремниевой долины!");
            }
            default -> {
                p.sendMessage("§b§lКремниевая долина — команды:");
                p.sendMessage("§e/silicon §7— открыть меню долины");
                p.sendMessage("§e/silicon build <название> §7— построить дата-центр");
                p.sendMessage("§e/silicon list §7— все дата-центры и координаты");
                p.sendMessage("§e/silicon hire [sysadmin|cryo|miner|meme] §7— нанять малыша");
                p.sendMessage("§e/silicon claim §7— забрать накопленную Голду");
                p.sendMessage("§e/meme [67|golda|koch|panther|kolbidjon] §7— мемы и дневной бафф");
            }
        }
        return true;
    }

    private void handleBuildCommand(Player p, String rawName) {
        String name = validateCampusName(rawName);
        if (name == null) {
            p.sendMessage("§cНазвание должно быть от 3 до 24 символов!");
            return;
        }
        int maxDc = plugin.getConfig().getInt("silicon.max-dc-per-player", 5);
        List<DataCenterRecord> mine = getPlayerDcs(p.getUniqueId());
        if (!p.isOp() && mine.size() >= maxDc) {
            p.sendMessage("§cМаксимум дата-центров на игрока: " + maxDc);
            return;
        }
        Location loc = p.getLocation().getBlock().getLocation();
        int minDist = plugin.getConfig().getInt("silicon.min-dc-distance", 18);
        for (DataCenterRecord existing : dataCenters.values()) {
            if (existing.worldName.equals(loc.getWorld().getName())
                    && isTooCloseToOtherDc(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(),
                    existing.x, existing.y, existing.z, minDist)) {
                p.sendMessage("§cСлишком близко к другому дата-центру (§e" + existing.name + "§c)! Минимум " + minDist + " блоков.");
                return;
            }
        }
        boolean free = mine.isEmpty() && plugin.getConfig().getBoolean("silicon.first-dc-free", true);
        int price = plugin.getConfig().getInt("silicon.second-dc-emeralds", 24);
        if (!p.isOp() && !free && !takeEmeralds(p, price)) {
            p.sendMessage("§cДля нового дата-центра нужно §a" + price + " изумрудов§c.");
            return;
        }

        buildDataCenterStructure(loc, 1);
        DataCenterRecord dc = new DataCenterRecord(UUID.randomUUID(), p.getUniqueId(), p.getName(), name,
                loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        scanDcBlocks(dc, loc);
        dataCenters.put(dc.id, dc);
        // Move player gently to front entrance so they don't stand inside the core block
        p.teleport(loc.clone().add(0.5, 0.2, 6.2));
        WorkerRecord starter = spawnBabyWorker(dc, WorkerRole.SYSADMIN, "Коч-Стажёр");
        updateHologram(dc, loc, starter != null ? 1 : 0);
        saveData();

        p.sendMessage("§b§l[Кремниевая долина] §fПостроен дата-центр §e" + dc.name + "§f!");
        p.sendMessage("§7Координаты ядра: §f" + dc.x + ", " + dc.y + ", " + dc.z + " §7| В штате: §bКоч-Стажёр (малыш)§7.");
        p.sendMessage("§7ПКМ по §fМагнетиту §7в центре — управление, §bЛёд §7по ядру — охлаждение!");
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.15f);
    }

    private void handleMemeCommand(Player p, String rawKey) {
        long now = System.currentTimeMillis();
        long next = memeCmdCooldown.getOrDefault(p.getUniqueId(), 0L);
        if (now < next && !p.isOp()) {
            p.sendMessage("§d[Мем] §7Подожди " + ((next - now + 999) / 1000) + " сек.");
            return;
        }
        memeCmdCooldown.put(p.getUniqueId(), now + 15_000L);
        MemeId meme = rawKey != null ? MemeId.fromKey(rawKey) : null;
        if (meme == null) {
            MemeId[] all = MemeId.values();
            meme = all[random.nextInt(all.length)];
        }
        String phrase = pickMemePhrase(meme, random.nextInt(100));
        p.sendMessage(phrase);
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, meme == MemeId.SIX_SEVEN ? 1.67f : 1.25f);
        p.getWorld().spawnParticle(Particle.NOTE, p.getLocation().add(0, 1.8, 0), 8, 0.5, 0.3, 0.5, 0.5);

        long day = p.getWorld().getFullTime() / 24000L;
        if (memeDailyBonusDay.getOrDefault(p.getUniqueId(), -1L) != day) {
            memeDailyBonusDay.put(p.getUniqueId(), day);
            int boosted = 0;
            for (DataCenterRecord dc : getPlayerDcs(p.getUniqueId())) {
                dc.memeInspireUntil = Math.max(dc.memeInspireUntil, now + 120_000L);
                boosted++;
            }
            if (boosted > 0) {
                p.sendMessage("§d§l[Мем-вдохновение] §fВсе ваши ДЦ (" + boosted + ") получили буст морали на 2 минуты!");
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("meme")) {
            return args.length == 1
                    ? List.of("67", "golda", "koch", "panther", "kolbidjon")
                    : List.of();
        }
        if (args.length == 1) {
            return List.of("build", "list", "status", "hire", "claim", "meme");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("hire")) {
            return List.of("sysadmin", "cryo", "miner", "meme");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("meme")) {
            return List.of("67", "golda", "koch", "panther", "kolbidjon");
        }
        return List.of();
    }

    // ==================== Atomic Persistence ====================

    public void saveData() {
        YamlConfiguration yml = new YamlConfiguration();
        for (DataCenterRecord dc : dataCenters.values()) {
            String base = "dcs." + dc.id;
            yml.set(base + ".owner", dc.ownerId.toString());
            yml.set(base + ".owner_name", dc.ownerName);
            yml.set(base + ".name", dc.name);
            yml.set(base + ".world", dc.worldName);
            yml.set(base + ".x", dc.x);
            yml.set(base + ".y", dc.y);
            yml.set(base + ".z", dc.z);
            yml.set(base + ".tier", dc.tier);
            yml.set(base + ".rack_count", dc.rackCount);
            yml.set(base + ".cooling_blocks", dc.coolingBlocks);
            yml.set(base + ".temperature", dc.temperature);
            yml.set(base + ".golda", dc.accumulatedGolda);
            yml.set(base + ".total_golda", dc.totalGoldaEarned);
            yml.set(base + ".total_hashes", dc.totalHashes);
            yml.set(base + ".kolbidjon_chips", dc.kolbidjonChips);
            yml.set(base + ".created_at", dc.createdAt);
            if (dc.hologramId != null) yml.set(base + ".hologram", dc.hologramId.toString());
            List<String> wids = new ArrayList<>();
            for (UUID wid : dc.workerIds) wids.add(wid.toString());
            yml.set(base + ".workers", wids);
        }
        for (WorkerRecord wr : workers.values()) {
            String base = "workers." + wr.workerId;
            yml.set(base + ".dc", wr.dcId.toString());
            yml.set(base + ".name", wr.name);
            yml.set(base + ".role", wr.role.key);
            yml.set(base + ".xp", wr.xp);
            yml.set(base + ".morale", wr.morale);
            yml.set(base + ".golda", wr.goldaContributed);
        }

        File parent = dataFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        File tmp = new File(dataFile.getParentFile(), dataFile.getName() + ".tmp");
        try {
            yml.save(tmp);
            try {
                Files.move(tmp.toPath(), dataFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
                Files.move(tmp.toPath(), dataFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("SiliconValley save failed: " + e.getMessage());
        }
    }

    private void loadData() {
        dataCenters.clear();
        workers.clear();
        if (!dataFile.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection dcsSec = yml.getConfigurationSection("dcs");
        if (dcsSec != null) {
            for (String key : dcsSec.getKeys(false)) {
                try {
                    ConfigurationSection s = dcsSec.getConfigurationSection(key);
                    if (s == null) continue;
                    UUID id = UUID.fromString(key);
                    UUID owner = UUID.fromString(s.getString("owner", ""));
                    DataCenterRecord dc = new DataCenterRecord(
                            id, owner,
                            s.getString("owner_name", "Игрок"),
                            s.getString("name", "Кремний"),
                            s.getString("world", "world"),
                            s.getInt("x"), s.getInt("y"), s.getInt("z"));
                    dc.tier = Math.max(1, Math.min(3, s.getInt("tier", 1)));
                    dc.rackCount = s.getInt("rack_count", 4);
                    dc.coolingBlocks = s.getInt("cooling_blocks", 3);
                    dc.temperature = s.getDouble("temperature", 67.0);
                    dc.accumulatedGolda = s.getDouble("golda", 0.0);
                    dc.totalGoldaEarned = s.getDouble("total_golda", 0.0);
                    dc.totalHashes = s.getLong("total_hashes", 0L);
                    dc.kolbidjonChips = Math.max(0, Math.min(3, s.getInt("kolbidjon_chips", 0)));
                    dc.createdAt = s.getLong("created_at", System.currentTimeMillis());
                    String holo = s.getString("hologram");
                    if (holo != null && !holo.isBlank()) dc.hologramId = UUID.fromString(holo);
                    for (String widStr : s.getStringList("workers")) {
                        dc.workerIds.add(UUID.fromString(widStr));
                    }
                    dataCenters.put(id, dc);
                } catch (Exception ignored) {
                }
            }
        }
        ConfigurationSection wSec = yml.getConfigurationSection("workers");
        if (wSec != null) {
            for (String key : wSec.getKeys(false)) {
                try {
                    ConfigurationSection s = wSec.getConfigurationSection(key);
                    if (s == null) continue;
                    UUID wid = UUID.fromString(key);
                    UUID dcId = UUID.fromString(s.getString("dc", ""));
                    WorkerRole role = WorkerRole.fromKey(s.getString("role", "sysadmin"));
                    if (role == null) role = WorkerRole.SYSADMIN;
                    WorkerRecord wr = new WorkerRecord(wid, dcId, s.getString("name", "Стажёр"), role);
                    wr.xp = Math.max(0, s.getInt("xp", 0));
                    wr.morale = Math.max(0.5, Math.min(1.5, s.getDouble("morale", 1.0)));
                    wr.goldaContributed = s.getDouble("golda", 0.0);
                    workers.put(wid, wr);
                } catch (Exception ignored) {
                }
            }
        }
    }
}
