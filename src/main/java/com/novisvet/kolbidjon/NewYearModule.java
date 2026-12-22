package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Barrel;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.ShulkerBox;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class NewYearModule implements Listener, CommandExecutor, TabCompleter {

    public enum GiftRarity {
        COMMON("§c§lНовогодний подарок", Material.RED_SHULKER_BOX, Color.RED, Color.WHITE),
        RARE("§a§lРедкий новогодний подарок", Material.LIME_SHULKER_BOX, Color.LIME, Color.AQUA),
        LEGENDARY("§6§l✦ ЛЕГЕНДАРНЫЙ ПОДАРОК ✦", Material.YELLOW_SHULKER_BOX, Color.YELLOW, Color.ORANGE);

        public final String title;
        public final Material blockMaterial;
        public final Color primaryColor;
        public final Color fadeColor;

        GiftRarity(String title, Material blockMaterial, Color primaryColor, Color fadeColor) {
            this.title = title;
            this.blockMaterial = blockMaterial;
            this.primaryColor = primaryColor;
            this.fadeColor = fadeColor;
        }
    }

    public enum TreeSize {
        SMALL(
                "small", "Маленькая (домашняя)", "Маленькая",
                3, 10, 12, 3, 1.8,
                3, 12, 8, 2, 2, 3, 5, 2,
                4, 18, 6, 10, 3,
                5, 26, 10, 18, 5
        ),
        MEDIUM(
                "medium", "Средняя (стандартная)", "Средняя",
                4, 20, 18, 4, 2.6,
                4, 18, 12, 2, 2, 4, 6, 2,
                6, 32, 8, 14, 3,
                8, 50, 12, 24, 5
        ),
        LARGE(
                "large", "Большая (уличная)", "Большая",
                6, 40, 28, 5, 3.6,
                6, 32, 20, 3, 3, 6, 10, 2,
                9, 60, 12, 20, 3,
                12, 95, 18, 34, 5
        ),
        GIANT(
                "giant", "Гигантская (площадная)", "Гигантская",
                9, 85, 42, 6, 4.8,
                10, 60, 36, 4, 4, 10, 16, 3,
                14, 110, 18, 30, 4,
                18, 170, 26, 48, 5
        );

        public final String id;
        public final String displayName;
        public final String shortName;
        public final int scanRadius;
        public final int scanRadiusSq;
        public final int maxTrunkScan;
        public final int topExtraY;
        public final double garlandRadius;

        public final int minTrunkLogs;
        public final int minLeaves;
        public final int minPersistentLeaves;
        public final int minLeafLevels;
        public final int minLanterns;
        public final int minLights;
        public final int minOrnaments;
        public final int minOrnamentVariety;

        public final int t2Trunk;
        public final int t2Leaves;
        public final int t2Lights;
        public final int t2Ornaments;
        public final int t2Variety;

        public final int t3Trunk;
        public final int t3Leaves;
        public final int t3Lights;
        public final int t3Ornaments;
        public final int t3Variety;

        TreeSize(
                String id, String displayName, String shortName,
                int scanRadius, int scanRadiusSq, int maxTrunkScan, int topExtraY, double garlandRadius,
                int minTrunkLogs, int minLeaves, int minPersistentLeaves, int minLeafLevels,
                int minLanterns, int minLights, int minOrnaments, int minOrnamentVariety,
                int t2Trunk, int t2Leaves, int t2Lights, int t2Ornaments, int t2Variety,
                int t3Trunk, int t3Leaves, int t3Lights, int t3Ornaments, int t3Variety
        ) {
            this.id = id;
            this.displayName = displayName;
            this.shortName = shortName;
            this.scanRadius = scanRadius;
            this.scanRadiusSq = scanRadiusSq;
            this.maxTrunkScan = maxTrunkScan;
            this.topExtraY = topExtraY;
            this.garlandRadius = garlandRadius;
            this.minTrunkLogs = minTrunkLogs;
            this.minLeaves = minLeaves;
            this.minPersistentLeaves = minPersistentLeaves;
            this.minLeafLevels = minLeafLevels;
            this.minLanterns = minLanterns;
            this.minLights = minLights;
            this.minOrnaments = minOrnaments;
            this.minOrnamentVariety = minOrnamentVariety;
            this.t2Trunk = t2Trunk;
            this.t2Leaves = t2Leaves;
            this.t2Lights = t2Lights;
            this.t2Ornaments = t2Ornaments;
            this.t2Variety = t2Variety;
            this.t3Trunk = t3Trunk;
            this.t3Leaves = t3Leaves;
            this.t3Lights = t3Lights;
            this.t3Ornaments = t3Ornaments;
            this.t3Variety = t3Variety;
        }

        public TreeSize next() {
            TreeSize[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }

        public static TreeSize parse(String raw) {
            if (raw == null || raw.isBlank()) return null;
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "small", "s", "mini", "home", "маленькая", "малая", "домашняя", "мини" -> SMALL;
                case "medium", "m", "normal", "default", "std", "средняя", "обычная", "стандартная" -> MEDIUM;
                case "large", "l", "big", "большая", "уличная" -> LARGE;
                case "giant", "xl", "huge", "mega", "гигантская", "огромная", "площадная" -> GIANT;
                default -> null;
            };
        }
    }

    public record TreeAssessment(
            boolean valid,
            int tier,
            int trunkLogs,
            int leavesCount,
            int persistentLeaves,
            int leafLevels,
            int lanternCount,
            int totalLights,
            int ornamentCount,
            int ornamentVariety,
            boolean hasTopper,
            List<String> missingReasons
    ) {}

    public static final class TreeRecord {
        public final UUID ownerId;
        public String ownerName;
        public String worldName;
        public int x, y, z;
        public int tier;
        public TreeSize size = TreeSize.MEDIUM;
        public long lastGiftDay = -1L;
        public int totalGifts = 0;

        // Active unopened gift under this tree (at most 1 at a time)
        public boolean hasActiveGift = false;
        public int giftX, giftY, giftZ;
        public GiftRarity giftRarity = GiftRarity.COMMON;
        public UUID giftDisplayId = null;

        public TreeRecord(UUID ownerId, String ownerName, String worldName, int x, int y, int z, int tier) {
            this.ownerId = ownerId;
            this.ownerName = ownerName;
            this.worldName = worldName;
            this.x = x;
            this.y = y;
            this.z = z;
            this.tier = tier;
        }

        public Location baseLocation() {
            World w = Bukkit.getWorld(worldName);
            return w == null ? null : new Location(w, x, y, z);
        }

        public Location giftLocation() {
            if (!hasActiveGift) return null;
            World w = Bukkit.getWorld(worldName);
            return w == null ? null : new Location(w, giftX, giftY, giftZ);
        }
    }

    private static final class NewYearMenuHolder implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    private final KolbidjonPlugin plugin;
    private final NamespacedKey giftOwnerKey;
    private final NamespacedKey giftRarityKey;
    private final File dataFile;
    private final Map<UUID, TreeRecord> trees = new LinkedHashMap<>();
    private final Map<UUID, TreeSize> preferredSizes = new HashMap<>();
    private final Map<UUID, Long> sparklerCooldown = new HashMap<>();
    private final Map<UUID, Long> fireworkCooldown = new HashMap<>();
    private final Map<UUID, Long> giftSendCooldown = new HashMap<>();
    private final Random random = new Random();

    private long lastCheckedDay = -1L;
    private int dryMornings = 0;
    private UUID lastWinnerUuid = null;

    private static final Color[] GARLAND_COLORS = {
            Color.fromRGB(235, 52, 52),
            Color.fromRGB(255, 212, 59),
            Color.fromRGB(64, 214, 96),
            Color.fromRGB(77, 196, 255),
            Color.fromRGB(255, 130, 210)
    };

    public NewYearModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        this.giftOwnerKey = new NamespacedKey(plugin, "ny_gift_owner");
        this.giftRarityKey = new NamespacedKey(plugin, "ny_gift_rarity");
        this.dataFile = new File(plugin.getDataFolder(), "newyear_trees.yml");
        loadData();
    }

    // ==================== Pure Static Logic (TDD-tested) ====================

    public static boolean shouldReplaceStarfall(boolean newYearEnabled, boolean replaceStarfall) {
        return newYearEnabled && replaceStarfall;
    }

    public static boolean isMorningWindow(long worldTime) {
        long t = Math.floorMod(worldTime, 24000L);
        return t >= 0L && t < 2000L;
    }

    public static boolean hasMilkAndCookie(boolean hasCookie, boolean hasMilkBucket) {
        return hasCookie && hasMilkBucket;
    }

    public static boolean isTreeTooCloseToOther(int x1, int y1, int z1, int x2, int y2, int z2, int minDistance) {
        long dx = (long) x1 - x2;
        long dy = (long) y1 - y2;
        long dz = (long) z1 - z2;
        long distSq = dx * dx + dy * dy + dz * dz;
        long minSq = (long) minDistance * minDistance;
        return distSq < minSq;
    }

    public static double computeMorningChance(double baseChance, int dryMornings) {
        double clampedBase = Math.max(0.05, Math.min(0.95, baseChance));
        int dry = Math.max(0, dryMornings);
        return Math.min(0.95, clampedBase + dry * 0.12);
    }

    public static boolean isEligibleForMorningGift(long currentDay, long lastGiftDay, int minDaysCooldown, boolean hasUnopenedGift) {
        if (hasUnopenedGift) return false;
        if (lastGiftDay < 0L) return true;
        return (currentDay - lastGiftDay) >= Math.max(1, minDaysCooldown);
    }

    public static double computeRecipientWeight(long currentDay, long lastGiftDay, int totalGifts, boolean wasLastWinner) {
        double weight;
        if (totalGifts <= 0 || lastGiftDay < 0L) {
            weight = 3.5;
        } else {
            long daysWaited = Math.max(1L, currentDay - lastGiftDay);
            weight = 1.0 + Math.min(2.0, daysWaited * 0.25);
        }
        if (wasLastWinner) {
            weight *= 0.25;
        }
        return Math.max(0.1, weight);
    }

    public static GiftRarity rollGiftRarity(int treeTier, double roll) {
        double r = Math.max(0.0, Math.min(0.999999, roll));
        double legendaryChance;
        double rareChance;
        if (treeTier >= 3) {
            legendaryChance = 0.30;
            rareChance = 0.50;
        } else if (treeTier == 2) {
            legendaryChance = 0.15;
            rareChance = 0.40;
        } else {
            legendaryChance = 0.05;
            rareChance = 0.20;
        }
        if (r < legendaryChance) return GiftRarity.LEGENDARY;
        if (r < legendaryChance + rareChance) return GiftRarity.RARE;
        return GiftRarity.COMMON;
    }

    public static TreeAssessment evaluateTree(
            int trunkLogs,
            int leavesCount,
            int persistentLeaves,
            int leafLevels,
            int lanternCount,
            int lightBlocksCount,
            int ornamentCount,
            int ornamentVariety,
            boolean hasTopper
    ) {
        return evaluateTree(TreeSize.MEDIUM, trunkLogs, leavesCount, persistentLeaves,
                leafLevels, lanternCount, lightBlocksCount, ornamentCount, ornamentVariety, hasTopper);
    }

    public static TreeAssessment evaluateTree(
            TreeSize size,
            int trunkLogs,
            int leavesCount,
            int persistentLeaves,
            int leafLevels,
            int lanternCount,
            int lightBlocksCount,
            int ornamentCount,
            int ornamentVariety,
            boolean hasTopper
    ) {
        TreeSize s = size != null ? size : TreeSize.MEDIUM;
        int totalLights = lanternCount + lightBlocksCount;
        List<String> missing = new ArrayList<>();

        if (trunkLogs < s.minTrunkLogs) {
            missing.add("Ствол из ели: " + trunkLogs + "/" + s.minTrunkLogs + " брёвен вверх");
        }
        if (leavesCount < s.minLeaves) {
            missing.add("Еловая хвоя: " + leavesCount + "/" + s.minLeaves + " блоков");
        }
        if (leafLevels < s.minLeafLevels) {
            missing.add("Ярусов хвои: " + leafLevels + "/" + s.minLeafLevels + " (ёлка должна быть пышной)");
        }
        if (persistentLeaves < s.minPersistentLeaves) {
            missing.add("Построенная вручную хвоя: " + persistentLeaves + "/" + s.minPersistentLeaves + " (дикие ели не засчитываются — поставь листву ножницами сам!)");
        }
        if (lanternCount < s.minLanterns) {
            missing.add("Фонари на ёлке: " + lanternCount + "/" + s.minLanterns + " (нужны обычные или фонари душ)");
        }
        if (totalLights < s.minLights) {
            missing.add("Огоньки гирлянды (фонари/светящиеся блоки): " + totalLights + "/" + s.minLights);
        }
        if (ornamentCount < s.minOrnaments) {
            missing.add("Новогодние украшения (шары/шерсть/стекло/свечи): " + ornamentCount + "/" + s.minOrnaments);
        }
        if (ornamentVariety < s.minOrnamentVariety) {
            missing.add("Разнообразие украшений: " + ornamentVariety + "/" + s.minOrnamentVariety + " разных цветов или видов");
        }
        if (!hasTopper) {
            missing.add("Звезда / верхушка на макушке (золотой блок, фонарь, светокамень, аметист, стержень Энда и т.п.)");
        }

        if (!missing.isEmpty()) {
            return new TreeAssessment(false, 0, trunkLogs, leavesCount, persistentLeaves,
                    leafLevels, lanternCount, totalLights, ornamentCount, ornamentVariety, hasTopper, missing);
        }

        int tier = 1;
        if (trunkLogs >= s.t3Trunk && leavesCount >= s.t3Leaves && totalLights >= s.t3Lights
                && ornamentCount >= s.t3Ornaments && ornamentVariety >= s.t3Variety) {
            tier = 3;
        } else if (trunkLogs >= s.t2Trunk && leavesCount >= s.t2Leaves && totalLights >= s.t2Lights
                && ornamentCount >= s.t2Ornaments && ornamentVariety >= s.t2Variety) {
            tier = 2;
        }

        return new TreeAssessment(true, tier, trunkLogs, leavesCount, persistentLeaves,
                leafLevels, lanternCount, totalLights, ornamentCount, ornamentVariety, hasTopper, List.of());
    }

    public static boolean isSpruceTrunkMaterial(Material mat) {
        return mat == Material.SPRUCE_LOG || mat == Material.STRIPPED_SPRUCE_LOG
                || mat == Material.SPRUCE_WOOD || mat == Material.STRIPPED_SPRUCE_WOOD;
    }

    public static boolean isLanternMaterial(Material mat) {
        if (mat == null) return false;
        return mat == Material.LANTERN || mat == Material.SOUL_LANTERN || mat.name().endsWith("_LANTERN");
    }

    public static boolean isExtraLightMaterial(Material mat) {
        if (mat == null) return false;
        return mat == Material.GLOWSTONE
                || mat == Material.SHROOMLIGHT
                || mat == Material.SEA_LANTERN
                || mat == Material.REDSTONE_LAMP
                || mat == Material.END_ROD
                || mat == Material.JACK_O_LANTERN
                || mat == Material.OCHRE_FROGLIGHT
                || mat == Material.VERDANT_FROGLIGHT
                || mat == Material.PEARLESCENT_FROGLIGHT
                || mat == Material.COPPER_BULB
                || mat == Material.EXPOSED_COPPER_BULB
                || mat == Material.WEATHERED_COPPER_BULB
                || mat == Material.OXIDIZED_COPPER_BULB
                || mat == Material.WAXED_COPPER_BULB;
    }

    public static boolean isOrnamentMaterial(Material mat) {
        if (mat == null) return false;
        String n = mat.name();
        if (n.endsWith("_WOOL") || n.endsWith("_CONCRETE") || n.endsWith("_STAINED_GLASS")
                || n.endsWith("_STAINED_GLASS_PANE") || n.endsWith("_GLAZED_TERRACOTTA")
                || n.endsWith("_CANDLE") || n.endsWith("_CARPET")) {
            return true;
        }
        return mat == Material.GOLD_BLOCK
                || mat == Material.EMERALD_BLOCK
                || mat == Material.DIAMOND_BLOCK
                || mat == Material.REDSTONE_BLOCK
                || mat == Material.LAPIS_BLOCK
                || mat == Material.AMETHYST_BLOCK
                || mat == Material.AMETHYST_CLUSTER
                || mat == Material.LARGE_AMETHYST_BUD
                || mat == Material.BELL
                || mat == Material.GOLD_ORE
                || mat == Material.EMERALD_ORE
                || mat == Material.GLOW_BERRIES
                || mat == Material.SWEET_BERRY_BUSH
                || mat == Material.CANDLE;
    }

    public static boolean isTopperMaterial(Material mat) {
        if (mat == null) return false;
        return mat == Material.GOLD_BLOCK
                || mat == Material.GLOWSTONE
                || mat == Material.SHROOMLIGHT
                || mat == Material.SEA_LANTERN
                || mat == Material.END_ROD
                || mat == Material.BEACON
                || mat == Material.AMETHYST_BLOCK
                || mat == Material.AMETHYST_CLUSTER
                || mat == Material.BELL
                || mat == Material.LIGHTNING_ROD
                || mat == Material.OCHRE_FROGLIGHT
                || mat == Material.YELLOW_STAINED_GLASS
                || isLanternMaterial(mat);
    }

    // ==================== Config Helpers ====================

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("newyear.enabled", true);
    }

    public boolean isReplacingStarfall() {
        return shouldReplaceStarfall(isEnabled(), plugin.getConfig().getBoolean("newyear.replace-starfall", true));
    }

    private double baseMorningChance() {
        return plugin.getConfig().getDouble("newyear.morning-chance", 0.55);
    }

    private int minTreeDistance() {
        return Math.max(6, plugin.getConfig().getInt("newyear.min-tree-distance", 12));
    }

    private int minDaysBetweenGifts() {
        return Math.max(1, plugin.getConfig().getInt("newyear.min-days-between-gifts", 1));
    }

    // ==================== Lifecycle & Schedulers ====================

    public void startTasks() {
        // 1. Every 4 seconds: check morning Santa arrival across Overworld
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickMorningCheck, 20L * 6, 20L * 4);

        // 2. Every 1.5 seconds: festive tree garland particles, gift sparkles, santa hat trail
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickFestiveEffects, 30L, 30L);
    }

    private void tickMorningCheck() {
        if (!isEnabled()) return;
        if (Bukkit.getOnlinePlayers().isEmpty()) return;

        World overworld = findMainOverworld();
        if (overworld == null) return;

        long currentDay = overworld.getFullTime() / 24000L;
        long timeOfDay = overworld.getTime();
        if (!isMorningWindow(timeOfDay)) return;
        if (currentDay <= lastCheckedDay) return;

        lastCheckedDay = currentDay;
        runMorningSantaVisit(overworld, currentDay, false, null);
        saveData();
    }

    private World findMainOverworld() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getWorld().getEnvironment() == World.Environment.NORMAL) {
                return p.getWorld();
            }
        }
        for (World w : Bukkit.getWorlds()) {
            if (w.getEnvironment() == World.Environment.NORMAL) {
                return w;
            }
        }
        return null;
    }

    private void tickFestiveEffects() {
        if (!isEnabled()) return;

        // Santa hat passive effects (Luck I + gentle snow trail)
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (isWearingSantaHat(p)) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 20 * 5, 0, true, false, false));
                if (random.nextInt(2) == 0) {
                    p.getWorld().spawnParticle(Particle.SNOWFLAKE, p.getLocation().add(0, 2.05, 0), 2, 0.25, 0.1, 0.25, 0.01);
                }
            }
        }

        // Registered trees garland & gift sparkles
        for (TreeRecord rec : trees.values()) {
            Location base = rec.baseLocation();
            if (base == null || base.getWorld() == null) continue;
            World w = base.getWorld();
            if (!w.isChunkLoaded(rec.x >> 4, rec.z >> 4)) continue;

            boolean viewerNearby = false;
            for (Player p : w.getPlayers()) {
                if (p.getLocation().distanceSquared(base) <= 32.0 * 32.0) {
                    viewerNearby = true;
                    break;
                }
            }
            if (!viewerNearby) continue;

            // Colorful garland particles around the tree
            TreeSize sz = rec.size != null ? rec.size : TreeSize.MEDIUM;
            int count = rec.tier >= 3 ? 8 : (rec.tier == 2 ? 5 : 3);
            double maxHeight = Math.max(3.5, sz.t3Trunk + 1.5);
            for (int i = 0; i < count; i++) {
                double angle = random.nextDouble() * Math.PI * 2;
                double height = 1.2 + random.nextDouble() * maxHeight;
                double frac = Math.min(1.0, height / (maxHeight + 1.0));
                double radius = Math.max(0.5, sz.garlandRadius * (1.0 - frac * 0.7));
                Location pt = base.clone().add(0.5 + Math.cos(angle) * radius, height, 0.5 + Math.sin(angle) * radius);
                Color col = GARLAND_COLORS[random.nextInt(GARLAND_COLORS.length)];
                w.spawnParticle(Particle.DUST, pt, 1, 0.05, 0.05, 0.05, new Particle.DustOptions(col, 1.15f));
            }
            w.spawnParticle(Particle.SNOWFLAKE, base.clone().add(0.5, Math.min(14.0, sz.t3Trunk * 0.75 + 2.0), 0.5),
                    3, sz.garlandRadius * 0.8, 1.5, sz.garlandRadius * 0.8, 0.01);

            // Unopened gift beacon sparkles
            if (rec.hasActiveGift) {
                Location gLoc = rec.giftLocation();
                if (gLoc != null && gLoc.getBlock().getType() == rec.giftRarity.blockMaterial) {
                    Location center = gLoc.clone().add(0.5, 0.8, 0.5);
                    w.spawnParticle(Particle.END_ROD, center, 3, 0.35, 0.45, 0.35, 0.015);
                    w.spawnParticle(Particle.DUST, center, 2, 0.3, 0.3, 0.3,
                            new Particle.DustOptions(rec.giftRarity.primaryColor, 1.2f));
                } else {
                    // Gift block was somehow removed externally
                    clearGiftDisplay(rec);
                    rec.hasActiveGift = false;
                }
            }
        }
    }

    // ==================== Santa Morning Visit ====================

    public boolean runMorningSantaVisit(World overworld, long currentDay, boolean forced, Player forcedTarget) {
        List<TreeRecord> eligible = new ArrayList<>();

        if (forcedTarget != null) {
            TreeRecord rec = trees.get(forcedTarget.getUniqueId());
            if (rec == null) return false;
            Location base = rec.baseLocation();
            if (base == null || base.getWorld() == null) return false;
            if (!base.getWorld().isChunkLoaded(rec.x >> 4, rec.z >> 4)) return false;
            TreeAssessment assessment = scanTreeFromBase(base.getBlock(), rec.size);
            if (!assessment.valid()) return false;
            rec.tier = assessment.tier();
            if (!forced && findTreatChest(base, rec.size) == null) return false;
            if (rec.hasActiveGift) return false;
            eligible.add(rec);
        } else {
            for (Player online : Bukkit.getOnlinePlayers()) {
                TreeRecord rec = trees.get(online.getUniqueId());
                if (rec == null) continue;
                rec.ownerName = online.getName();
                if (!forced && !isEligibleForMorningGift(currentDay, rec.lastGiftDay, minDaysBetweenGifts(), rec.hasActiveGift)) {
                    continue;
                }
                if (rec.hasActiveGift) continue;

                Location base = rec.baseLocation();
                if (base == null || base.getWorld() == null) continue;
                if (!base.getWorld().equals(overworld)) continue;
                if (!overworld.isChunkLoaded(rec.x >> 4, rec.z >> 4)) continue;

                TreeAssessment assessment = scanTreeFromBase(base.getBlock(), rec.size);
                if (!assessment.valid()) continue;
                rec.tier = assessment.tier();

                Inventory treatInv = findTreatChest(base, rec.size);
                if (treatInv == null) continue;

                eligible.add(rec);
            }
        }

        if (eligible.isEmpty()) {
            return false;
        }

        if (!forced) {
            double chance = computeMorningChance(baseMorningChance(), dryMornings);
            if (random.nextDouble() > chance) {
                dryMornings++;
                return false;
            }
        }

        // Weighted fair selection so gifts rotate between players!
        int giftsToSpawn = (!forced && eligible.size() >= 6) ? 2 : 1;
        boolean anySpawned = false;

        for (int g = 0; g < giftsToSpawn && !eligible.isEmpty(); g++) {
            TreeRecord chosen = pickWeightedRecipient(eligible, currentDay);
            if (chosen == null) break;
            eligible.remove(chosen);

            Location base = chosen.baseLocation();
            if (base == null) continue;

            Inventory treatInv = findTreatChest(base, chosen.size);
            if (!forced && treatInv == null) continue;

            Location giftSpot = findGiftSpotNearTree(base, chosen.size);
            if (giftSpot == null) continue;

            // Consume 1 cookie & drink 1 milk bucket (leaving empty bucket!)
            boolean ateTreat = false;
            if (treatInv != null) {
                ateTreat = consumeMilkAndCookie(treatInv);
            }

            GiftRarity rarity = rollGiftRarity(chosen.tier, random.nextDouble());
            spawnGiftUnderTree(chosen, giftSpot, rarity, currentDay);
            lastWinnerUuid = chosen.ownerId;
            dryMornings = 0;
            anySpawned = true;

            announceGiftArrival(chosen, rarity, ateTreat);
        }

        return anySpawned;
    }

    private TreeRecord pickWeightedRecipient(List<TreeRecord> candidates, long currentDay) {
        double totalWeight = 0.0;
        double[] weights = new double[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            TreeRecord r = candidates.get(i);
            boolean wasLast = lastWinnerUuid != null && lastWinnerUuid.equals(r.ownerId);
            weights[i] = computeRecipientWeight(currentDay, r.lastGiftDay, r.totalGifts, wasLast);
            totalWeight += weights[i];
        }
        double roll = random.nextDouble() * totalWeight;
        double acc = 0.0;
        for (int i = 0; i < candidates.size(); i++) {
            acc += weights[i];
            if (roll <= acc) return candidates.get(i);
        }
        return candidates.get(candidates.size() - 1);
    }

    private void spawnGiftUnderTree(TreeRecord rec, Location spot, GiftRarity rarity, long currentDay) {
        Block block = spot.getBlock();
        block.setType(rarity.blockMaterial, false);
        if (block.getState() instanceof ShulkerBox box) {
            PersistentDataContainer pdc = box.getPersistentDataContainer();
            pdc.set(giftOwnerKey, PersistentDataType.STRING, rec.ownerId.toString());
            pdc.set(giftRarityKey, PersistentDataType.STRING, rarity.name());
            box.setCustomName(rarity.title);
            box.update(true, false);
        }

        clearGiftDisplay(rec);
        Location textLoc = spot.clone().add(0.5, 1.35, 0.5);
        TextDisplay display = spot.getWorld().spawn(textLoc, TextDisplay.class, td -> {
            td.setText(rarity.title + "\n§7Для §e" + rec.ownerName + " §8• §aПКМ — открыть");
            td.setBillboard(Display.Billboard.CENTER);
            td.setShadowed(true);
            td.setSeeThrough(false);
            td.setBackgroundColor(Color.fromARGB(130, 15, 25, 45));
        });

        rec.hasActiveGift = true;
        rec.giftX = spot.getBlockX();
        rec.giftY = spot.getBlockY();
        rec.giftZ = spot.getBlockZ();
        rec.giftRarity = rarity;
        rec.giftDisplayId = display.getUniqueId();
        rec.lastGiftDay = currentDay;
        rec.totalGifts++;

        launchFestiveFirework(spot.clone().add(0.5, 1.2, 0.5), rarity.primaryColor, rarity.fadeColor, 0);
    }

    private void announceGiftArrival(TreeRecord rec, GiftRarity rarity, boolean ateTreat) {
        String treatText = ateTreat
                ? " §7(печенька съедена, а от молока осталось пустое ведро!)"
                : "";
        Bukkit.broadcastMessage("§b❄ §6§l[Новогоднее Чудо] §fЭтой ночью над миром пролетели сани Деда Мороза! "
                + "Под ёлкой игрока §e" + rec.ownerName + " §fпоявился " + rarity.title + "§f!" + treatText);

        for (Player online : Bukkit.getOnlinePlayers()) {
            playJingleChime(online);
        }

        Player owner = Bukkit.getPlayer(rec.ownerId);
        if (owner != null && owner.isOnline()) {
            owner.sendTitle("§c❄ §6Новогоднее Чудо! §c❄",
                    "§fПод твоей ёлкой появился " + rarity.title, 10, 80, 20);
            owner.sendMessage("§6§l🎁 [Дед Мороз] §fЗагляни под свою ёлку (§e"
                    + rec.x + ", " + rec.y + ", " + rec.z + "§f) — там ждёт подарок!");
        }
    }

    private void playJingleChime(Player p) {
        Location loc = p.getLocation();
        p.playSound(loc, Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1.0f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1.0f);
        }, 4L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.9f, 1.25f);
        }, 8L);
    }

    private void clearGiftDisplay(TreeRecord rec) {
        if (rec.giftDisplayId != null) {
            Entity ent = Bukkit.getEntity(rec.giftDisplayId);
            if (ent != null && ent.isValid()) {
                ent.remove();
            }
            rec.giftDisplayId = null;
        }
    }

    // ==================== Tree Scanning & Chest Check ====================

    public Block findNearbySpruceTrunkBase(Location around, int radius) {
        if (around == null || around.getWorld() == null) return null;
        World w = around.getWorld();
        int cx = around.getBlockX();
        int cy = around.getBlockY();
        int cz = around.getBlockZ();

        Block best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -2; dy <= 5; dy++) {
                    Block b = w.getBlockAt(cx + dx, cy + dy, cz + dz);
                    if (isSpruceTrunkMaterial(b.getType())) {
                        double d = dx * dx + dy * dy + dz * dz;
                        if (d < bestDistSq) {
                            bestDistSq = d;
                            best = b;
                        }
                    }
                }
            }
        }
        if (best == null) return null;
        return descendToTrunkBase(best);
    }

    private Block descendToTrunkBase(Block trunk) {
        Block cur = trunk;
        for (int i = 0; i < 16; i++) {
            Block below = cur.getRelative(0, -1, 0);
            if (isSpruceTrunkMaterial(below.getType())) {
                cur = below;
            } else {
                break;
            }
        }
        return cur;
    }

    public TreeAssessment scanTreeFromBase(Block baseTrunk) {
        return scanTreeFromBase(baseTrunk, TreeSize.MEDIUM);
    }

    public TreeAssessment scanTreeFromBase(Block baseTrunk, TreeSize size) {
        TreeSize s = size != null ? size : TreeSize.MEDIUM;
        World w = baseTrunk.getWorld();
        int bx = baseTrunk.getX();
        int by = baseTrunk.getY();
        int bz = baseTrunk.getZ();

        int trunkLogs = 0;
        int topTrunkY = by;
        for (int dy = 0; dy < s.maxTrunkScan; dy++) {
            Block b = w.getBlockAt(bx, by + dy, bz);
            if (isSpruceTrunkMaterial(b.getType())) {
                trunkLogs++;
                topTrunkY = by + dy;
            } else {
                break;
            }
        }

        int leavesCount = 0;
        int persistentLeaves = 0;
        Set<Integer> leafYLevels = new HashSet<>();
        int lanternCount = 0;
        int lightBlocksCount = 0;
        int ornamentCount = 0;
        Set<Material> ornamentTypes = new HashSet<>();
        boolean hasTopper = false;

        int maxScanY = Math.min(w.getMaxHeight() - 1, topTrunkY + s.topExtraY);
        int minScanY = Math.max(w.getMinHeight(), by);
        int topperRadius = (s == TreeSize.GIANT) ? 2 : 1;

        for (int y = minScanY; y <= maxScanY; y++) {
            for (int dx = -s.scanRadius; dx <= s.scanRadius; dx++) {
                for (int dz = -s.scanRadius; dz <= s.scanRadius; dz++) {
                    if (dx * dx + dz * dz > s.scanRadiusSq) continue;
                    Block b = w.getBlockAt(bx + dx, y, bz + dz);
                    Material mat = b.getType();
                    if (mat.isAir()) continue;

                    if (mat == Material.SPRUCE_LEAVES) {
                        leavesCount++;
                        leafYLevels.add(y);
                        if (b.getBlockData() instanceof Leaves leavesData && leavesData.isPersistent()) {
                            persistentLeaves++;
                        }
                    } else if (isLanternMaterial(mat)) {
                        lanternCount++;
                    } else if (isExtraLightMaterial(mat)) {
                        lightBlocksCount++;
                    } else if (isOrnamentMaterial(mat)) {
                        ornamentCount++;
                        ornamentTypes.add(mat);
                    }

                    // Topper check: above the trunk top within topperRadius
                    if (y >= topTrunkY + 1 && y <= topTrunkY + s.topExtraY
                            && Math.abs(dx) <= topperRadius && Math.abs(dz) <= topperRadius) {
                        if (isTopperMaterial(mat)) {
                            hasTopper = true;
                        }
                    }
                }
            }
        }

        return evaluateTree(
                s,
                trunkLogs,
                leavesCount,
                persistentLeaves,
                leafYLevels.size(),
                lanternCount,
                lightBlocksCount,
                ornamentCount,
                ornamentTypes.size(),
                hasTopper
        );
    }

    public Inventory findTreatChest(Location treeBase) {
        return findTreatChest(treeBase, TreeSize.MEDIUM);
    }

    public Inventory findTreatChest(Location treeBase, TreeSize size) {
        if (treeBase == null || treeBase.getWorld() == null) return null;
        TreeSize s = size != null ? size : TreeSize.MEDIUM;
        int r = Math.max(5, s.scanRadius + 1);
        World w = treeBase.getWorld();
        int bx = treeBase.getBlockX();
        int by = treeBase.getBlockY();
        int bz = treeBase.getBlockZ();

        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -1; dy <= 3; dy++) {
                    Block b = w.getBlockAt(bx + dx, by + dy, bz + dz);
                    Inventory inv = null;
                    if (b.getState() instanceof Chest chest) {
                        inv = chest.getInventory();
                    } else if (b.getState() instanceof Barrel barrel) {
                        inv = barrel.getInventory();
                    }
                    if (inv != null && inventoryHasMilkAndCookie(inv)) {
                        return inv;
                    }
                }
            }
        }
        return null;
    }

    public static boolean inventoryHasMilkAndCookie(Inventory inv) {
        if (inv == null) return false;
        boolean hasCookie = false;
        boolean hasMilk = false;
        for (ItemStack item : inv.getContents()) {
            if (item == null || item.getType().isAir()) continue;
            if (item.getType() == Material.COOKIE && item.getAmount() >= 1) hasCookie = true;
            if (item.getType() == Material.MILK_BUCKET && item.getAmount() >= 1) hasMilk = true;
            if (hasMilkAndCookie(hasCookie, hasMilk)) return true;
        }
        return false;
    }

    public static boolean consumeMilkAndCookie(Inventory inv) {
        if (!inventoryHasMilkAndCookie(inv)) return false;
        int cookieSlot = -1;
        int milkSlot = -1;
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (item == null || item.getType().isAir()) continue;
            if (cookieSlot < 0 && item.getType() == Material.COOKIE) cookieSlot = i;
            if (milkSlot < 0 && item.getType() == Material.MILK_BUCKET) milkSlot = i;
        }
        if (cookieSlot < 0 || milkSlot < 0) return false;

        ItemStack cookie = inv.getItem(cookieSlot);
        if (cookie != null) {
            if (cookie.getAmount() <= 1) inv.setItem(cookieSlot, null);
            else {
                cookie.setAmount(cookie.getAmount() - 1);
                inv.setItem(cookieSlot, cookie);
            }
        }
        // Santa drinks the milk and leaves an empty bucket!
        inv.setItem(milkSlot, new ItemStack(Material.BUCKET, 1));
        return true;
    }

    private Location findGiftSpotNearTree(Location base, TreeSize size) {
        World w = base.getWorld();
        if (w == null) return null;
        TreeSize s = size != null ? size : TreeSize.MEDIUM;
        int maxR = Math.max(3, Math.min(6, s.scanRadius - 1));
        int maxRSq = maxR * maxR + 1;
        int bx = base.getBlockX();
        int by = base.getBlockY();
        int bz = base.getBlockZ();

        List<Location> spots = new ArrayList<>();
        for (int dx = -maxR; dx <= maxR; dx++) {
            for (int dz = -maxR; dz <= maxR; dz++) {
                int distSq = dx * dx + dz * dz;
                if (distSq < 1 || distSq > maxRSq) continue;
                for (int dy = -1; dy <= 1; dy++) {
                    Block spot = w.getBlockAt(bx + dx, by + dy, bz + dz);
                    Block below = spot.getRelative(0, -1, 0);
                    if ((spot.getType().isAir() || spot.getType() == Material.SNOW || spot.getType() == Material.SHORT_GRASS)
                            && below.getType().isSolid() && !below.isLiquid()) {
                        spots.add(spot.getLocation());
                        break;
                    }
                }
            }
        }
        if (spots.isEmpty()) return null;
        return spots.get(random.nextInt(spots.size()));
    }

    // ==================== Climate Integration Helpers ====================

    public boolean isNearRegisteredTree(Location loc) {
        if (!isEnabled() || loc == null || loc.getWorld() == null) return false;
        String wName = loc.getWorld().getName();
        for (TreeRecord rec : trees.values()) {
            if (!wName.equals(rec.worldName)) continue;
            double dx = loc.getX() - (rec.x + 0.5);
            double dy = loc.getY() - (rec.y + 1.0);
            double dz = loc.getZ() - (rec.z + 0.5);
            if (dx * dx + dy * dy + dz * dz <= 100.0) { // radius 10 blocks
                return true;
            }
        }
        return false;
    }

    public boolean isWearingSantaHat(Player player) {
        if (player == null) return false;
        ItemStack helmet = player.getInventory().getHelmet();
        if (helmet == null || helmet.getType().isAir()) return false;
        String tag = plugin.getSpecialTag(helmet);
        if ("santa_hat".equals(tag)) return true;
        return plugin.getItemsModule() != null && "santa_hat".equals(plugin.getItemsModule().detectModelId(helmet));
    }

    public boolean hasRegisteredTree(UUID playerId) {
        return playerId != null && trees.containsKey(playerId);
    }

    public Location getRegisteredTreeLocation(UUID playerId) {
        if (playerId == null) return null;
        TreeRecord rec = trees.get(playerId);
        return rec == null ? null : rec.baseLocation();
    }

    // ==================== Custom New Year Items (5 items) ====================

    public ItemStack createSantaHat() {
        ItemStack item = new ItemStack(Material.LEATHER_HELMET, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof LeatherArmorMeta lam) {
            lam.setColor(Color.fromRGB(205, 32, 32));
            lam.setDisplayName("§c§lНовогодний колпак");
            lam.setLore(Arrays.asList(
                    "§7Тёплый красный колпак с пушистой белой опушкой.",
                    "§b❄ Полностью согревает в мороз и горы",
                    "§e✦ Пассивная Удача I и шлейф снежинок"
            ));
            lam.addEnchant(Enchantment.UNBREAKING, 3, true);
            lam.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, "santa_hat");
            item.setItemMeta(lam);
        }
        plugin.applyItemVisuals(item, "santa_hat");
        return item;
    }

    public ItemStack createMandarin(int amount) {
        ItemStack item = new ItemStack(Material.APPLE, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§6§lНовогодний мандарин");
            meta.setLore(Arrays.asList(
                    "§7Ароматный спелый мандарин с запахом праздника!",
                    "§e✦ Согревает, даёт Скорость I (45с) и Регенерацию I (10с)"
            ));
            meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, "mandarin");
            item.setItemMeta(meta);
        }
        plugin.applyItemVisuals(item, "mandarin");
        return item;
    }

    public ItemStack createSparkler() {
        ItemStack item = new ItemStack(Material.BLAZE_ROD, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§e§lБенгальский огонь");
            meta.setLore(Arrays.asList(
                    "§7Волшебная палочка с золотыми искрами!",
                    "§eПКМ — зажечь искры на 5 сек, согреть друзей рядом",
                    "§7и дать Сопротивление I (откат 12 сек)."
            ));
            meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, "sparkler");
            item.setItemMeta(meta);
        }
        plugin.applyItemVisuals(item, "sparkler");
        return item;
    }

    public ItemStack createChampagneCider(int amount) {
        ItemStack item = new ItemStack(Material.HONEY_BOTTLE, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§e§lНовогодний сбитень");
            meta.setLore(Arrays.asList(
                    "§7Искристый горячий напиток с мёдом и пряностями!",
                    "§a✦ Хлопок пробки, согревание, Прыгучесть I,",
                    "§a  Ускорение II и Ночное зрение на 2 минуты."
            ));
            meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, "champagne_cider");
            item.setItemMeta(meta);
        }
        plugin.applyItemVisuals(item, "champagne_cider");
        return item;
    }

    public ItemStack createGiftBoxItem(GiftRarity rarity) {
        ItemStack item = new ItemStack(Material.CHEST, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(rarity.title);
            meta.setLore(Arrays.asList(
                    "§7Красивая коробка с алой лентой и бантом.",
                    "§eПКМ — распаковать новогодний подарок!"
            ));
            meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, "newyear_gift");
            meta.getPersistentDataContainer().set(giftRarityKey, PersistentDataType.STRING, rarity.name());
            item.setItemMeta(meta);
        }
        plugin.applyItemVisuals(item, "newyear_gift");
        return item;
    }

    // ==================== Gift Opening & Loot Tables ====================

    private void openGiftForPlayer(Player player, Location effectLoc, GiftRarity rarity) {
        World w = effectLoc.getWorld();
        if (w != null) {
            w.spawnParticle(Particle.FIREWORK, effectLoc.clone().add(0.5, 0.8, 0.5), 45, 0.5, 0.6, 0.5, 0.12);
            w.spawnParticle(Particle.SNOWFLAKE, effectLoc.clone().add(0.5, 1.0, 0.5), 35, 0.7, 0.7, 0.7, 0.04);
            launchFestiveFirework(effectLoc.clone().add(0.5, 1.0, 0.5), rarity.primaryColor, rarity.fadeColor, 1);
            if (rarity == GiftRarity.LEGENDARY) {
                launchFestiveFirework(effectLoc.clone().add(1.2, 1.2, 0.5), Color.AQUA, Color.WHITE, 1);
                launchFestiveFirework(effectLoc.clone().add(-0.2, 1.2, 0.5), Color.RED, Color.YELLOW, 1);
            }
        }
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.15f);
        playJingleChime(player);

        List<ItemStack> loot = rollGiftLoot(rarity);
        for (ItemStack stack : loot) {
            giveOrDrop(player, stack);
        }

        int expLevels = switch (rarity) {
            case COMMON -> 3 + random.nextInt(4);
            case RARE -> 6 + random.nextInt(5);
            case LEGENDARY -> 12 + random.nextInt(9);
        };
        player.giveExpLevels(expLevels);

        player.sendMessage("§8§m----------------------------------------");
        player.sendMessage("§b❄ §fТы открыл " + rarity.title + "§f!");
        player.sendMessage("§7Внутри оказались новогодние дары и §a+" + expLevels + " ур. опыта§7!");
        player.sendMessage("§8§m----------------------------------------");

        if (rarity == GiftRarity.LEGENDARY) {
            Bukkit.broadcastMessage("§6§l✦ [ЛЕГЕНДАРНЫЙ ПОДАРОК] §e" + player.getName()
                    + " §fраспаковал золотой подарок от Деда Мороза!");
        }
    }

    private List<ItemStack> rollGiftLoot(GiftRarity rarity) {
        List<ItemStack> items = new ArrayList<>();
        switch (rarity) {
            case COMMON -> {
                items.add(createMandarin(3 + random.nextInt(4)));
                items.add(new ItemStack(Material.EMERALD, 4 + random.nextInt(7)));
                items.add(createFestiveFireworkItem(6 + random.nextInt(7)));
                switch (random.nextInt(4)) {
                    case 0 -> items.add(createSparkler());
                    case 1 -> items.add(createChampagneCider(1));
                    case 2 -> items.add(new ItemStack(Material.GOLDEN_CARROT, 6 + random.nextInt(7)));
                    default -> items.add(new ItemStack(Material.DIAMOND, 1 + random.nextInt(2)));
                }
            }
            case RARE -> {
                items.add(createMandarin(5 + random.nextInt(4)));
                items.add(createChampagneCider(2));
                items.add(new ItemStack(Material.DIAMOND, 3 + random.nextInt(4)));
                items.add(createFestiveFireworkItem(12));
                switch (random.nextInt(5)) {
                    case 0 -> items.add(createSantaHat());
                    case 1 -> items.add(new ItemStack(Material.GOLDEN_APPLE, 2 + random.nextInt(2)));
                    case 2 -> items.add(new ItemStack(Material.ANCIENT_DEBRIS, 1));
                    case 3 -> items.add(createHolidayEnchantBook());
                    default -> items.add(new ItemStack(Material.TOTEM_OF_UNDYING, 1));
                }
            }
            case LEGENDARY -> {
                items.add(createSantaHat());
                items.add(createMandarin(8));
                items.add(createSparkler());
                items.add(createChampagneCider(3));
                items.add(new ItemStack(Material.DIAMOND, 6 + random.nextInt(7)));
                items.add(createFestiveFireworkItem(24));
                switch (random.nextInt(5)) {
                    case 0 -> {
                        if (plugin.getMysteryModule() != null) {
                            items.add(plugin.getMysteryModule().createStarfallSigil());
                        } else {
                            items.add(new ItemStack(Material.NETHERITE_INGOT, 1));
                        }
                    }
                    case 1 -> items.add(new ItemStack(Material.NETHERITE_INGOT, 1));
                    case 2 -> items.add(new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, 1));
                    case 3 -> items.add(new ItemStack(Material.ANCIENT_DEBRIS, 2));
                    default -> {
                        if (plugin.getMysteryModule() != null) {
                            items.add(plugin.getMysteryModule().createStarfallBook());
                        } else {
                            items.add(createHolidayEnchantBook());
                        }
                    }
                }
            }
        }
        return items;
    }

    private ItemStack createHolidayEnchantBook() {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK, 1);
        if (book.getItemMeta() instanceof EnchantmentStorageMeta esm) {
            Enchantment[] pool = {
                    Enchantment.MENDING, Enchantment.FORTUNE, Enchantment.EFFICIENCY,
                    Enchantment.PROTECTION, Enchantment.SHARPNESS, Enchantment.UNBREAKING,
                    Enchantment.LOOTING, Enchantment.SILK_TOUCH
            };
            Enchantment ench = pool[random.nextInt(pool.length)];
            int lvl = (ench.equals(Enchantment.MENDING) || ench.equals(Enchantment.SILK_TOUCH))
                    ? 1 : Math.min(ench.getMaxLevel(), 3 + random.nextInt(2));
            esm.addStoredEnchant(ench, lvl, true);
            esm.setDisplayName("§b§lМорозный Фолиант");
            book.setItemMeta(esm);
        }
        return book;
    }

    private ItemStack createFestiveFireworkItem(int amount) {
        ItemStack fw = new ItemStack(Material.FIREWORK_ROCKET, amount);
        if (fw.getItemMeta() instanceof FireworkMeta fm) {
            fm.setPower(1);
            fm.addEffect(FireworkEffect.builder()
                    .with(FireworkEffect.Type.STAR)
                    .withColor(Color.RED, Color.YELLOW, Color.LIME)
                    .withFade(Color.WHITE)
                    .flicker(true)
                    .trail(true)
                    .build());
            fm.setDisplayName("§c§lНовогодний салют");
            fw.setItemMeta(fm);
        }
        return fw;
    }

    private void launchFestiveFirework(Location loc, Color primary, Color fade, int power) {
        if (loc == null || loc.getWorld() == null) return;
        loc.getWorld().spawn(loc, Firework.class, fw -> {
            FireworkMeta meta = fw.getFireworkMeta();
            meta.setPower(power);
            meta.addEffect(FireworkEffect.builder()
                    .with(FireworkEffect.Type.STAR)
                    .withColor(primary, Color.WHITE)
                    .withFade(fade)
                    .flicker(true)
                    .trail(true)
                    .build());
            fw.setFireworkMeta(meta);
        });
    }

    private void giveOrDrop(Player player, ItemStack item) {
        if (item == null || item.getType().isAir()) return;
        Map<Integer, ItemStack> left = player.getInventory().addItem(item);
        for (ItemStack stack : left.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), stack);
        }
    }

    // ==================== Tree Size & Registration ====================

    public TreeSize getPreferredSize(UUID playerId) {
        TreeSize pref = preferredSizes.get(playerId);
        if (pref != null) return pref;
        TreeRecord rec = trees.get(playerId);
        if (rec != null && rec.size != null) return rec.size;
        return TreeSize.MEDIUM;
    }

    public void setPreferredSize(Player player, TreeSize newSize, boolean silentRefresh) {
        if (player == null || newSize == null) return;
        preferredSizes.put(player.getUniqueId(), newSize);
        TreeRecord rec = trees.get(player.getUniqueId());
        String reevalNote = "";
        if (rec != null) {
            rec.size = newSize;
            Location base = rec.baseLocation();
            if (base != null && base.getWorld() != null && base.getWorld().isChunkLoaded(rec.x >> 4, rec.z >> 4)) {
                TreeAssessment a = scanTreeFromBase(base.getBlock(), newSize);
                if (a.valid()) {
                    rec.tier = a.tier();
                    reevalNote = " §a(ёлка пересчитана: Ур." + rec.tier + "/3!)";
                } else {
                    reevalNote = " §e(текущая ёлка пока не подходит под этот размер — проверь §f/ny tree§e)";
                }
            }
        }
        saveData();
        if (!silentRefresh) {
            player.sendMessage("§b❄ §fВыбран размер ёлки: §e" + newSize.displayName
                    + " §7(радиус скана: §f" + newSize.scanRadius + " бл.§7)" + reevalNote);
            player.sendMessage("§7Ур.1: ствол §f" + newSize.minTrunkLogs + "§7, хвоя §f" + newSize.minLeaves
                    + "§7, огни §f" + newSize.minLights + "§7, декор §f" + newSize.minOrnaments
                    + " §8| §6Ур.3: ствол §f" + newSize.t3Trunk + "§7, хвоя §f" + newSize.t3Leaves
                    + "§7, огни §f" + newSize.t3Lights + "§7, декор §f" + newSize.t3Ornaments + " (" + newSize.t3Variety + " вид.)");
            playJingleChime(player);
        }
    }

    public void tryRegisterTree(Player player, Block explicitTrunk) {
        if (!isEnabled()) {
            player.sendMessage("§7Новогоднее событие сейчас выключено.");
            return;
        }
        if (player.getWorld().getEnvironment() != World.Environment.NORMAL) {
            player.sendMessage("§c❄ Новогоднюю ёлку нужно построить в обычном мире (Overworld)!");
            return;
        }

        TreeSize size = getPreferredSize(player.getUniqueId());
        Block base = explicitTrunk != null
                ? descendToTrunkBase(explicitTrunk)
                : findNearbySpruceTrunkBase(player.getLocation(), Math.max(6, size.scanRadius));

        if (base == null) {
            player.sendMessage("§c❄ Рядом не найдено елового ствола!");
            player.sendMessage("§7Построй ёлку из §fеловых брёвен§7 и §fеловой листвы§7 (поставленной вручную), укрась фонарями, шарами и звездой на макушке, затем подойди к ней и напиши §e/ny tree§7.");
            return;
        }

        // Anti-abuse: check distance to OTHER players' registered trees
        int minDist = minTreeDistance();
        for (TreeRecord other : trees.values()) {
            if (other.ownerId.equals(player.getUniqueId())) continue;
            if (!base.getWorld().getName().equals(other.worldName)) continue;
            if (isTreeTooCloseToOther(base.getX(), base.getY(), base.getZ(), other.x, other.y, other.z, minDist)) {
                player.sendMessage("§c❄ Слишком близко к чужой ёлке (игрока §e" + other.ownerName
                        + "§c)! Нужно минимум §f" + minDist + " блоков§c между ёлками разных игроков.");
                return;
            }
        }

        TreeAssessment assessment = scanTreeFromBase(base, size);
        if (!assessment.valid()) {
            player.sendMessage("§8§m----------------------------------------");
            player.sendMessage("§c❄ §lЁлка пока не готова к приходу Деда Мороза!");
            player.sendMessage("§7Выбранный размер: §e" + size.displayName + " §7(радиус §f" + size.scanRadius + " бл.§7)");
            for (String reason : assessment.missingReasons()) {
                player.sendMessage("  §c✖ §7" + reason);
            }
            player.sendMessage("§7Когда достроишь — нажми §e/ny tree§7, или смени размер: §f/ny size <small|medium|large|giant>");
            player.sendMessage("§8§m----------------------------------------");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        // Preserve gift history if player is moving/re-registering their tree
        TreeRecord existing = trees.get(player.getUniqueId());
        if (existing != null && existing.hasActiveGift) {
            player.sendMessage("§e❄ Сначала открой текущий подарок под своей старой ёлкой!");
            return;
        }

        TreeRecord rec = new TreeRecord(
                player.getUniqueId(),
                player.getName(),
                base.getWorld().getName(),
                base.getX(),
                base.getY(),
                base.getZ(),
                assessment.tier()
        );
        rec.size = size;
        if (existing != null) {
            rec.lastGiftDay = existing.lastGiftDay;
            rec.totalGifts = existing.totalGifts;
        }
        trees.put(player.getUniqueId(), rec);
        saveData();

        int treatR = Math.max(5, size.scanRadius + 1);
        boolean hasTreat = findTreatChest(base.getLocation(), size) != null;
        String tierName = switch (assessment.tier()) {
            case 3 -> "§6§lУровень 3 — Царская Ёлка! §7(макс. шанс легендарных подарков!)";
            case 2 -> "§a§lУровень 2 — Нарядная Ёлка!";
            default -> "§e§lУровень 1 — Уютная Ёлка!";
        };

        player.sendMessage("§8§m----------------------------------------");
        player.sendMessage("§b❄ §a§lНовогодняя ёлка зарегистрирована!");
        player.sendMessage("§7Размер: §e" + size.displayName + " §8(радиус " + size.scanRadius + " бл.) §8| §7Оценка: " + tierName);
        player.sendMessage("§7Ствол: §f" + assessment.trunkLogs + " §8| §7Хвоя: §f" + assessment.leavesCount
                + " §8| §7Фонари/огни: §f" + assessment.totalLights
                + " §8| §7Украшения: §f" + assessment.ornamentCount + " (" + assessment.ornamentVariety + " вид.)");
        if (assessment.tier() < 3) {
            int nextTier = assessment.tier() + 1;
            int reqTrunk = nextTier == 2 ? size.t2Trunk : size.t3Trunk;
            int reqLeaves = nextTier == 2 ? size.t2Leaves : size.t3Leaves;
            int reqLights = nextTier == 2 ? size.t2Lights : size.t3Lights;
            int reqOrn = nextTier == 2 ? size.t2Ornaments : size.t3Ornaments;
            int reqVar = nextTier == 2 ? size.t2Variety : size.t3Variety;
            player.sendMessage("§7До §6Ур." + nextTier + "§7 (" + size.shortName + "): ствол §f"
                    + assessment.trunkLogs + "/" + reqTrunk
                    + "§7, хвоя §f" + assessment.leavesCount + "/" + reqLeaves
                    + "§7, огни §f" + assessment.totalLights + "/" + reqLights
                    + "§7, декор §f" + assessment.ornamentCount + "/" + reqOrn
                    + " (" + assessment.ornamentVariety + "/" + reqVar + " вид.)");
        }
        if (hasTreat) {
            player.sendMessage("§a✔ Сундук с печенькой и молоком найден! Дед Мороз может заглянуть любым утром.");
        } else {
            player.sendMessage("§e⚠ Поставь рядом с ёлкой (до " + treatR + " блоков) сундук или бочку и положи туда §fПеченьку + Ведро молока§e!");
        }
        player.sendMessage("§8§m----------------------------------------");
        playJingleChime(player);
        launchFestiveFirework(base.getLocation().add(0.5, assessment.trunkLogs + 2.0, 0.5), Color.LIME, Color.YELLOW, 0);
    }

    // ==================== Interactive GUI (/ny) ====================

    public void openMainMenu(Player player) {
        Inventory inv = Bukkit.createInventory(new NewYearMenuHolder(), 27, "§c❄ §6§lНовогоднее Чудо §c❄");
        ItemStack snowPane = plugin.menuIcon(Material.LIGHT_BLUE_STAINED_GLASS_PANE, " ");
        ItemStack redPane = plugin.menuIcon(Material.RED_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, (i % 2 == 0) ? snowPane : redPane);
        }

        TreeRecord rec = trees.get(player.getUniqueId());
        TreeSize prefSize = getPreferredSize(player.getUniqueId());
        if (rec != null) {
            TreeSize recSize = rec.size != null ? rec.size : prefSize;
            Location base = rec.baseLocation();
            boolean treatReady = base != null && base.getWorld() != null
                    && base.getWorld().isChunkLoaded(rec.x >> 4, rec.z >> 4)
                    && findTreatChest(base, recSize) != null;
            inv.setItem(10, plugin.menuIcon(Material.SPRUCE_SAPLING, "§a§lТвоя Новогодняя Ёлка",
                    "§7Координаты: §f" + rec.x + ", " + rec.y + ", " + rec.z,
                    "§7Размер: §e" + recSize.displayName + " §8(радиус " + recSize.scanRadius + " бл.)",
                    "§7Уровень красоты: §e" + rec.tier + "/3",
                    "§7Сундук с печеньем и молоком: " + (treatReady ? "§a✔ Готов!" : "§c✖ Не найден / пуст"),
                    "§7Активный подарок: " + (rec.hasActiveGift ? "§6🎁 Ждёт под ёлкой!" : "§7Пока нет"),
                    "§7Всего получено подарков: §f" + rec.totalGifts,
                    "",
                    "§e▶ Клик — перепроверить / обновить ёлку здесь"));
        } else {
            inv.setItem(10, plugin.menuIcon(Material.SPRUCE_SAPLING, "§e§lЗарегистрировать Ёлку",
                    "§7Размер: §e" + prefSize.displayName + " §8(радиус " + prefSize.scanRadius + " бл.)",
                    "§7Построй ёлку сам (не дикую!):",
                    "§7• Ствол из ели (" + prefSize.minTrunkLogs + "+ брёвен вверх)",
                    "§7• Хвоя ели вручную (" + prefSize.minLeaves + "+, " + prefSize.minPersistentLeaves + "+ свои)",
                    "§7• Фонари (" + prefSize.minLanterns + "+ фонарей, " + prefSize.minLights + "+ огней)",
                    "§7• Украшения (" + prefSize.minOrnaments + "+ блоков, " + prefSize.minOrnamentVariety + "+ вида)",
                    "§7• Звезда / верхушка + Сундук с Печенькой и Молоком",
                    "",
                    "§a▶ Клик — проверить и привязать ёлку рядом"));
        }

        inv.setItem(12, plugin.menuIcon(Material.COOKIE, "§6§lКак приходят подарки?",
                "§7Вместо Звёздного Знака каждое игровое утро",
                "§7с шансом на сервере пролетает §cДед Мороз§7!",
                "§7Он выбирает одного из онлайн-игроков,",
                "§7выпивает §fмолоко§7, съедает §fпеченьку§7",
                "§7и оставляет под ёлкой §6Подарок§7.",
                "",
                "§b✦ Подарки честно чередуются между игроками!",
                "§b✦ Чем красивее ёлка (Ур. 1–3), тем круче лут."));

        inv.setItem(14, plugin.menuIcon(Material.FIREWORK_ROCKET, "§e§lНовогодние Предметы",
                "§c• Новогодний колпак §7— греет в мороз + Удача I",
                "§6• Мандарин §7— согревает + Скорость + Реген",
                "§e• Бенгальский огонь §7— сноп искр и бафф друзьям",
                "§a• Новогодний сбитень §7— хлопок пробки + баффы",
                "§d• Почта Деда Мороза: §f/ny gift <ник>",
                "",
                "§7Все предметы падают из подарков под ёлкой!"));

        inv.setItem(16, plugin.menuIcon(Material.BELL, "§b§lЗапустить Новогодний Салют!",
                "§7Запускает красивый залп фейерверков",
                "§7и дарит праздничное настроение вокруг!",
                "§7Откат: 10 минут.",
                "",
                "§e▶ Клик — запустить салют!"));

        inv.setItem(20, plugin.menuIcon(Material.SPRUCE_LOG, "§a§lРазмер Ёлки: §e" + prefSize.shortName,
                "§7Текущий режим: §f" + prefSize.displayName,
                "§7Зона сканирования: §fрадиус " + prefSize.scanRadius + " бл. §7(ствол до " + prefSize.maxTrunkScan + " бл.)",
                "",
                "§7База (Ур.1): §fствол " + prefSize.minTrunkLogs + ", хвоя " + prefSize.minLeaves
                        + ", огни " + prefSize.minLights + ", декор " + prefSize.minOrnaments,
                "§6Царская (Ур.3): §fствол " + prefSize.t3Trunk + ", хвоя " + prefSize.t3Leaves
                        + ", огни " + prefSize.t3Lights + ", декор " + prefSize.t3Ornaments + " (" + prefSize.t3Variety + " вид.)",
                "",
                "§7Команда: §f/ny size <small|medium|large|giant>",
                "§e▶ Клик — переключить размер по кругу"));

        inv.setItem(24, plugin.menuIcon(Material.CHEST, "§d§lТайный Санта (/ny gift <ник>)",
                "§7Возьми любой предмет в руку и напиши:",
                "§e/ny gift <ник игрока>",
                "§7Дед Мороз доставит подарок другу",
                "§7с колокольчиками и салютом!"));

        player.openInventory(inv);
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof NewYearMenuHolder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        int slot = event.getRawSlot();
        switch (slot) {
            case 10 -> {
                player.closeInventory();
                tryRegisterTree(player, null);
            }
            case 12, 14 -> {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 1.2f);
            }
            case 16 -> {
                player.closeInventory();
                long now = System.currentTimeMillis();
                long last = fireworkCooldown.getOrDefault(player.getUniqueId(), 0L);
                if (now - last < 10 * 60_000L) {
                    long sec = Math.max(1L, (10 * 60_000L - (now - last)) / 1000L);
                    player.sendMessage("§e❄ Новый салют можно запустить через §f" + sec + " сек.");
                    return;
                }
                fireworkCooldown.put(player.getUniqueId(), now);
                Location base = player.getLocation().add(0, 1.0, 0);
                launchFestiveFirework(base, Color.RED, Color.YELLOW, 1);
                Bukkit.getScheduler().runTaskLater(plugin, () -> launchFestiveFirework(base.clone().add(1.5, 0, 0), Color.LIME, Color.AQUA, 1), 8L);
                Bukkit.getScheduler().runTaskLater(plugin, () -> launchFestiveFirework(base.clone().add(-1.5, 0, 0), Color.YELLOW, Color.WHITE, 1), 16L);
                playJingleChime(player);
                Bukkit.broadcastMessage("§c❄ §e" + player.getName() + " §fзапустил новогодний салют! С наступающим!");
            }
            case 20 -> {
                TreeSize next = getPreferredSize(player.getUniqueId()).next();
                setPreferredSize(player, next, true);
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.25f);
                openMainMenu(player);
            }
            case 24 -> {
                player.closeInventory();
                player.sendMessage("§d❄ [Почта Деда Мороза] §fВозьми предмет в руку и напиши §e/ny gift <ник>§f, чтобы отправить подарок другу!");
            }
        }
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof NewYearMenuHolder) {
            event.setCancelled(true);
        }
    }

    // ==================== Event Handlers ====================

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!isEnabled()) return;
        Player p = event.getPlayer();
        TreeRecord rec = trees.get(p.getUniqueId());
        if (rec != null) {
            rec.ownerName = p.getName();
            if (rec.hasActiveGift) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (p.isOnline()) {
                        p.sendMessage("§6§l🎁 [Новый Год] §fПод твоей ёлкой (§e" + rec.x + ", " + rec.y + ", " + rec.z + "§f) тебя ждёт нераскрытый подарок!");
                    }
                }, 60L);
            }
        } else {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) {
                    p.sendMessage("§b❄ §6§l[Новогодняя обнова!] §fПострой и укрась свою ёлку фонарями, положи рядом в сундук §eпеченьку и молоко§f, и напиши §a/ny §f— Дед Мороз принесёт подарки утром!");
                }
            }, 80L);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGiftBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!(block.getState() instanceof ShulkerBox box)) return;
        String ownerStr = box.getPersistentDataContainer().get(giftOwnerKey, PersistentDataType.STRING);
        if (ownerStr == null) return;

        event.setCancelled(true);
        handleGiftInteract(event.getPlayer(), block, ownerStr, box.getPersistentDataContainer().get(giftRarityKey, PersistentDataType.STRING));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGiftBlockExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isProtectedGiftBlock);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGiftBlockExplode2(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isProtectedGiftBlock);
    }

    private boolean isProtectedGiftBlock(Block b) {
        if (b == null || !(b.getState() instanceof ShulkerBox box)) return false;
        return box.getPersistentDataContainer().has(giftOwnerKey, PersistentDataType.STRING);
    }

    private void handleGiftInteract(Player player, Block block, String ownerStr, String rarityStr) {
        UUID ownerId;
        try {
            ownerId = UUID.fromString(ownerStr);
        } catch (IllegalArgumentException e) {
            return;
        }
        boolean protect = plugin.getSultanateModule() != null && plugin.getSultanateModule().isTerritoryProtectionEnabled();
        if (protect && !player.getUniqueId().equals(ownerId) && !player.hasPermission("kolbidjon.admin")) {
            TreeRecord rec = trees.get(ownerId);
            String name = rec != null ? rec.ownerName : "другого игрока";
            player.sendMessage("§c❄ Это новогодний подарок для §e" + name + "§c! Нельзя открывать чужие подарки.");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
            return;
        }

        GiftRarity rarity = GiftRarity.COMMON;
        if (rarityStr != null) {
            try {
                rarity = GiftRarity.valueOf(rarityStr);
            } catch (IllegalArgumentException ignored) {
            }
        }

        Location loc = block.getLocation();
        block.setType(Material.AIR);

        TreeRecord rec = trees.get(ownerId);
        if (rec != null) {
            clearGiftDisplay(rec);
            rec.hasActiveGift = false;
            saveData();
        }
        openGiftForPlayer(player, loc, rarity);
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();

        // 1. Right-click on physical gift box under a tree
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null) {
            Block clicked = event.getClickedBlock();
            if (clicked.getState() instanceof ShulkerBox box) {
                String ownerStr = box.getPersistentDataContainer().get(giftOwnerKey, PersistentDataType.STRING);
                if (ownerStr != null) {
                    event.setCancelled(true);
                    handleGiftInteract(player, clicked, ownerStr,
                            box.getPersistentDataContainer().get(giftRarityKey, PersistentDataType.STRING));
                    return;
                }
            }

            // 2. Shift + Right-click on spruce trunk with lantern or cookie -> quick register tree!
            if (player.isSneaking() && isSpruceTrunkMaterial(clicked.getType())) {
                ItemStack held = event.getItem();
                if (held != null && (isLanternMaterial(held.getType()) || held.getType() == Material.COOKIE)) {
                    event.setCancelled(true);
                    tryRegisterTree(player, clicked);
                    return;
                }
            }
        }

        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = event.getItem();
        String tag = plugin.getSpecialTag(item);
        if (tag == null) return;

        // 3. Sparkler activation
        if ("sparkler".equals(tag)) {
            event.setCancelled(true);
            long now = System.currentTimeMillis();
            long last = sparklerCooldown.getOrDefault(player.getUniqueId(), 0L);
            if (now - last < 12_000L) {
                long left = Math.max(1L, (12_000L - (now - last)) / 1000L);
                ActionBarManager.send(player, ActionBarManager.PRIORITY_EVENT, 1800L,
                        "§e✦ Бенгальский огонь остывает: §f" + left + " сек.");
                return;
            }
            sparklerCooldown.put(player.getUniqueId(), now);
            player.playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.9f, 1.4f);
            ActionBarManager.send(player, ActionBarManager.PRIORITY_EVENT, 2500L,
                    "§e§l✦ Бенгальский огонь зажёгся! Тепло и праздник вокруг!");

            // Warm & buff nearby friends
            for (Player near : player.getWorld().getPlayers()) {
                if (near.getLocation().distanceSquared(player.getLocation()) <= 36.0) {
                    near.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * 15, 0, true, false));
                    near.setFreezeTicks(0);
                }
            }

            // 5 seconds of sparkling bursts
            for (int t = 0; t < 20; t++) {
                final int step = t;
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (!player.isOnline()) return;
                    Location tip = player.getEyeLocation().add(player.getLocation().getDirection().multiply(0.9)).add(0, -0.15, 0);
                    player.getWorld().spawnParticle(Particle.FIREWORK, tip, 5, 0.15, 0.15, 0.15, 0.08);
                    player.getWorld().spawnParticle(Particle.END_ROD, tip, 3, 0.12, 0.12, 0.12, 0.05);
                    if (step % 5 == 0) {
                        player.getWorld().playSound(tip, Sound.BLOCK_FIRE_AMBIENT, 0.5f, 1.8f);
                    }
                }, t * 5L);
            }
            return;
        }

        // 4. Opening portable gift box item
        if ("newyear_gift".equals(tag)) {
            event.setCancelled(true);
            GiftRarity rarity = GiftRarity.COMMON;
            if (item != null && item.hasItemMeta()) {
                String rs = item.getItemMeta().getPersistentDataContainer().get(giftRarityKey, PersistentDataType.STRING);
                if (rs != null) {
                    try {
                        rarity = GiftRarity.valueOf(rs);
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
            if (item != null) {
                if (item.getAmount() <= 1) player.getInventory().setItemInMainHand(null);
                else item.setAmount(item.getAmount() - 1);
            }
            openGiftForPlayer(player, player.getLocation(), rarity);
        }
    }

    @EventHandler
    public void onConsumeNewYearFood(PlayerItemConsumeEvent event) {
        Player p = event.getPlayer();
        String tag = plugin.getSpecialTag(event.getItem());
        if ("mandarin".equals(tag)) {
            p.setFreezeTicks(0);
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 45, 0));
            p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 10, 0));
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1.3, 0), 18, 0.4, 0.4, 0.4,
                    new Particle.DustOptions(Color.ORANGE, 1.2f));
            ActionBarManager.send(p, ActionBarManager.PRIORITY_EVENT, 2500L,
                    "§6🍊 Сочный мандарин согрел и зарядил энергией!");
        } else if ("champagne_cider".equals(tag)) {
            p.setFreezeTicks(0);
            p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 20 * 120, 0));
            p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 20 * 120, 1));
            p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 20 * 120, 0));
            p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.8f, 1.3f);
            p.getWorld().spawnParticle(Particle.FIREWORK, p.getLocation().add(0, 1.6, 0), 25, 0.4, 0.5, 0.4, 0.08);
            ActionBarManager.send(p, ActionBarManager.PRIORITY_EVENT, 2800L,
                    "§e🥂 Хлоп! Новогодний сбитень согрел тебя!");
        }
    }

    @EventHandler
    public void onSnowballFestiveHit(ProjectileHitEvent event) {
        if (!isEnabled()) return;
        if (!(event.getEntity() instanceof Snowball sb)) return;
        Location loc = sb.getLocation();
        if (loc.getWorld() != null && random.nextInt(3) == 0) {
            loc.getWorld().spawnParticle(Particle.SNOWFLAKE, loc, 10, 0.35, 0.35, 0.35, 0.03);
            loc.getWorld().playSound(loc, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.35f, 1.5f + random.nextFloat() * 0.4f);
        }
    }

    // ==================== Commands (/ny, /newyear, /ёлка) ====================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player p) {
                openMainMenu(p);
            } else {
                sender.sendMessage("NewYearModule: enabled=" + isEnabled() + ", registeredTrees=" + trees.size());
            }
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "tree", "ёлка", "елка", "register", "check" -> {
                if (!(sender instanceof Player p)) return true;
                if (args.length >= 2) {
                    TreeSize parsed = TreeSize.parse(args[1]);
                    if (parsed == null) {
                        p.sendMessage("§cНеизвестный размер: §e" + args[1] + "§c. Доступно: §fsmall, medium, large, giant");
                        return true;
                    }
                    setPreferredSize(p, parsed, true);
                }
                tryRegisterTree(p, null);
                return true;
            }
            case "size", "размер" -> {
                if (!(sender instanceof Player p)) return true;
                if (args.length < 2) {
                    TreeSize cur = getPreferredSize(p.getUniqueId());
                    p.sendMessage("§8§m----------------------------------------");
                    p.sendMessage("§b❄ §6§lРазмеры Новогодней Ёлки §7(сейчас: §e" + cur.displayName + "§7):");
                    for (TreeSize s : TreeSize.values()) {
                        String mark = (s == cur) ? "§a▶ " : "§7• ";
                        p.sendMessage(mark + "§e" + s.id + " §7(" + s.displayName + ") — радиус §f" + s.scanRadius
                                + " бл. §8| §7Ур.1: §f" + s.minTrunkLogs + "/" + s.minLeaves + "/" + s.minLights + "/" + s.minOrnaments
                                + " §8| §6Ур.3: §f" + s.t3Trunk + "/" + s.t3Leaves + "/" + s.t3Lights + "/" + s.t3Ornaments);
                    }
                    p.sendMessage("§7Сменить: §e/ny size <small|medium|large|giant> §7или в меню §e/ny");
                    p.sendMessage("§8§m----------------------------------------");
                    return true;
                }
                TreeSize parsed = TreeSize.parse(args[1]);
                if (parsed == null) {
                    p.sendMessage("§cНеизвестный размер: §e" + args[1] + "§c. Доступно: §fsmall, medium, large, giant");
                    return true;
                }
                setPreferredSize(p, parsed, false);
                return true;
            }
            case "gift", "send", "подарить" -> {
                if (!(sender instanceof Player p)) return true;
                if (args.length < 2) {
                    p.sendMessage("§eИспользование: §f/ny gift <ник игрока> §7(держа предмет в руке)");
                    return true;
                }
                handleSecretSantaSend(p, args[1]);
                return true;
            }
            case "list", "status", "статус" -> {
                sender.sendMessage("§b❄ §6§lНовогодние ёлки сервера (" + trees.size() + "):");
                for (TreeRecord rec : trees.values()) {
                    TreeSize sz = rec.size != null ? rec.size : TreeSize.MEDIUM;
                    sender.sendMessage(" §7• §e" + rec.ownerName + " §8— §fУр." + rec.tier
                            + " §b[" + sz.shortName + "]"
                            + " §7(" + rec.x + "," + rec.y + "," + rec.z + ")"
                            + (rec.hasActiveGift ? " §6[🎁 Подарок]" : "")
                            + " §8(всего: " + rec.totalGifts + ")");
                }
                return true;
            }
            case "spawn", "santa" -> {
                if (!sender.hasPermission("kolbidjon.admin")) {
                    sender.sendMessage("§cТолько для администраторов.");
                    return true;
                }
                World ow = findMainOverworld();
                if (ow == null) {
                    sender.sendMessage("§cОбычный мир не найден.");
                    return true;
                }
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : null;
                boolean ok = runMorningSantaVisit(ow, ow.getFullTime() / 24000L, true, target);
                saveData();
                if (ok) {
                    sender.sendMessage("§a❄ Дед Мороз успешно доставил подарок!");
                } else {
                    sender.sendMessage("§cНе удалось заспавнить подарок: нет валидной загруженной ёлки (или у игрока уже стоит нераскрытый подарок).");
                }
                return true;
            }
            case "items" -> {
                if (!sender.hasPermission("kolbidjon.admin") || !(sender instanceof Player p)) {
                    sender.sendMessage("§cТолько для администраторов в игре.");
                    return true;
                }
                giveOrDrop(p, createSantaHat());
                giveOrDrop(p, createMandarin(8));
                giveOrDrop(p, createSparkler());
                giveOrDrop(p, createChampagneCider(2));
                giveOrDrop(p, createGiftBoxItem(GiftRarity.LEGENDARY));
                p.sendMessage("§a❄ Выданы все 5 новогодних предметов!");
                return true;
            }
            case "toggle" -> {
                if (!sender.hasPermission("kolbidjon.admin")) {
                    sender.sendMessage("§cТолько для администраторов.");
                    return true;
                }
                boolean next = !isEnabled();
                plugin.getConfig().set("newyear.enabled", next);
                plugin.saveConfig();
                sender.sendMessage("§b❄ Новогодний режим: " + (next ? "§aВКЛЮЧЁН" : "§cВЫКЛЮЧЕН"));
                return true;
            }
            default -> {
                if (sender instanceof Player p) {
                    openMainMenu(p);
                }
                return true;
            }
        }
    }

    private void handleSecretSantaSend(Player sender, String targetName) {
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null || !target.isOnline()) {
            sender.sendMessage("§cИгрок §e" + targetName + " §cсейчас не в сети.");
            return;
        }
        if (target.getUniqueId().equals(sender.getUniqueId())) {
            sender.sendMessage("§cНельзя отправить подарок самому себе!");
            return;
        }
        long now = System.currentTimeMillis();
        long last = giftSendCooldown.getOrDefault(sender.getUniqueId(), 0L);
        if (now - last < 30_000L) {
            sender.sendMessage("§eПодожди немного перед отправкой следующего подарка.");
            return;
        }
        ItemStack inHand = sender.getInventory().getItemInMainHand();
        if (inHand == null || inHand.getType().isAir()) {
            sender.sendMessage("§cВозьми предмет, который хочешь подарить, в основную руку!");
            return;
        }

        ItemStack giftCopy = inHand.clone();
        sender.getInventory().setItemInMainHand(null);
        giftSendCooldown.put(sender.getUniqueId(), now);

        giveOrDrop(target, giftCopy);
        playJingleChime(sender);
        playJingleChime(target);
        launchFestiveFirework(target.getLocation().add(0, 1.2, 0), Color.RED, Color.LIME, 0);

        String itemLabel = (giftCopy.hasItemMeta() && giftCopy.getItemMeta().hasDisplayName())
                ? giftCopy.getItemMeta().getDisplayName()
                : giftCopy.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');

        sender.sendMessage("§d🎁 [Почта Деда Мороза] §fТы отправил подарок §e" + target.getName() + "§f!");
        target.sendTitle("§d🎁 Подарок!", "§fОт игрока §e" + sender.getName(), 10, 60, 15);
        target.sendMessage("§d🎁 [Почта Деда Мороза] §e" + sender.getName()
                + " §fприслал тебе новогодний подарок: §a" + itemLabel + " §7×" + giftCopy.getAmount() + "§f!");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> opts = new ArrayList<>(Arrays.asList("tree", "size", "gift", "status"));
            if (sender.hasPermission("kolbidjon.admin")) {
                opts.addAll(Arrays.asList("spawn", "items", "toggle"));
            }
            String p = args[0].toLowerCase(Locale.ROOT);
            opts.removeIf(s -> !s.startsWith(p));
            return opts;
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("size") || args[0].equalsIgnoreCase("размер")
                || args[0].equalsIgnoreCase("tree") || args[0].equalsIgnoreCase("check"))) {
            List<String> sizes = new ArrayList<>(Arrays.asList("small", "medium", "large", "giant"));
            String p = args[1].toLowerCase(Locale.ROOT);
            sizes.removeIf(s -> !s.startsWith(p));
            return sizes;
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("gift") || args[0].equalsIgnoreCase("spawn"))) {
            List<String> names = new ArrayList<>();
            String p = args[1].toLowerCase(Locale.ROOT);
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.getName().toLowerCase(Locale.ROOT).startsWith(p)) {
                    names.add(online.getName());
                }
            }
            return names;
        }
        return Collections.emptyList();
    }

    // ==================== Persistence (newyear_trees.yml) ====================

    private void loadData() {
        trees.clear();
        preferredSizes.clear();
        if (!dataFile.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(dataFile);
        lastCheckedDay = yml.getLong("state.lastCheckedDay", -1L);
        dryMornings = yml.getInt("state.dryMornings", 0);
        String lastWinnerStr = yml.getString("state.lastWinnerUuid", null);
        if (lastWinnerStr != null && !lastWinnerStr.isBlank()) {
            try {
                lastWinnerUuid = UUID.fromString(lastWinnerStr);
            } catch (IllegalArgumentException ignored) {
            }
        }

        ConfigurationSection prefSec = yml.getConfigurationSection("preferences");
        if (prefSec != null) {
            for (String key : prefSec.getKeys(false)) {
                try {
                    UUID uid = UUID.fromString(key);
                    TreeSize sz = TreeSize.parse(prefSec.getString(key));
                    if (sz != null) preferredSizes.put(uid, sz);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }

        ConfigurationSection sec = yml.getConfigurationSection("trees");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            try {
                UUID uid = UUID.fromString(key);
                ConfigurationSection t = sec.getConfigurationSection(key);
                if (t == null) continue;
                TreeRecord rec = new TreeRecord(
                        uid,
                        t.getString("ownerName", "Player"),
                        t.getString("world", "world"),
                        t.getInt("x"),
                        t.getInt("y"),
                        t.getInt("z"),
                        t.getInt("tier", 1)
                );
                TreeSize loadedSize = TreeSize.parse(t.getString("size", "medium"));
                rec.size = loadedSize != null ? loadedSize : TreeSize.MEDIUM;
                preferredSizes.putIfAbsent(uid, rec.size);
                rec.lastGiftDay = t.getLong("lastGiftDay", -1L);
                rec.totalGifts = t.getInt("totalGifts", 0);
                rec.hasActiveGift = t.getBoolean("gift.active", false);
                if (rec.hasActiveGift) {
                    rec.giftX = t.getInt("gift.x");
                    rec.giftY = t.getInt("gift.y");
                    rec.giftZ = t.getInt("gift.z");
                    try {
                        rec.giftRarity = GiftRarity.valueOf(t.getString("gift.rarity", "COMMON"));
                    } catch (IllegalArgumentException ignored) {
                        rec.giftRarity = GiftRarity.COMMON;
                    }
                    String dId = t.getString("gift.displayId", null);
                    if (dId != null && !dId.isBlank()) {
                        try {
                            rec.giftDisplayId = UUID.fromString(dId);
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                }
                trees.put(uid, rec);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void saveData() {
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("state.lastCheckedDay", lastCheckedDay);
        yml.set("state.dryMornings", dryMornings);
        if (lastWinnerUuid != null) {
            yml.set("state.lastWinnerUuid", lastWinnerUuid.toString());
        }
        for (Map.Entry<UUID, TreeSize> entry : preferredSizes.entrySet()) {
            if (entry.getValue() != null) {
                yml.set("preferences." + entry.getKey(), entry.getValue().id);
            }
        }
        for (TreeRecord rec : trees.values()) {
            String base = "trees." + rec.ownerId;
            yml.set(base + ".ownerName", rec.ownerName);
            yml.set(base + ".world", rec.worldName);
            yml.set(base + ".x", rec.x);
            yml.set(base + ".y", rec.y);
            yml.set(base + ".z", rec.z);
            yml.set(base + ".tier", rec.tier);
            yml.set(base + ".size", (rec.size != null ? rec.size : TreeSize.MEDIUM).id);
            yml.set(base + ".lastGiftDay", rec.lastGiftDay);
            yml.set(base + ".totalGifts", rec.totalGifts);
            yml.set(base + ".gift.active", rec.hasActiveGift);
            if (rec.hasActiveGift) {
                yml.set(base + ".gift.x", rec.giftX);
                yml.set(base + ".gift.y", rec.giftY);
                yml.set(base + ".gift.z", rec.giftZ);
                yml.set(base + ".gift.rarity", rec.giftRarity.name());
                if (rec.giftDisplayId != null) {
                    yml.set(base + ".gift.displayId", rec.giftDisplayId.toString());
                }
            }
        }
        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }
            yml.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save newyear_trees.yml: " + e.getMessage());
        }
    }
}
