package com.novisvet.kolbidjon;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.TileState;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class StructureModule implements Listener {

    private static final int FOUNDATION_MAX_DEPTH = 8;

    private static final Set<String> CARAVANSERAI_BIOMES = Set.of(
            "desert", "savanna", "savanna_plateau", "windswept_savanna",
            "plains", "sunflower_plains", "meadow", "badlands", "wooded_badlands",
            "snowy_plains", "snowy_taiga", "grove", "snowy_slopes"
    );
    private static final Set<String> CHAPEL_BIOMES = Set.of(
            "plains", "sunflower_plains", "forest", "flower_forest",
            "birch_forest", "old_growth_birch_forest", "taiga", "snowy_taiga",
            "snowy_plains", "meadow", "cherry_grove", "grove"
    );
    private static final Set<String> SHRINE_BIOMES = Set.of(
            "forest", "dark_forest", "pale_garden", "taiga", "old_growth_pine_taiga",
            "old_growth_spruce_taiga", "snowy_taiga", "snowy_plains", "cherry_grove",
            "birch_forest", "plains", "desert", "savanna", "meadow"
    );
    private static final Set<String> OBSERVATORY_BIOMES = Set.of(
            "meadow", "cherry_grove", "plains", "sunflower_plains", "taiga",
            "snowy_plains", "grove", "snowy_slopes", "windswept_hills",
            "windswept_forest", "savanna_plateau", "birch_forest", "forest"
    );
    private static final Set<String> FORGE_BIOMES = Set.of(
            "plains", "sunflower_plains", "forest", "birch_forest", "taiga",
            "snowy_taiga", "snowy_plains", "meadow", "savanna", "cherry_grove",
            "desert", "windswept_hills"
    );
    private static final Set<String> OASIS_BIOMES = Set.of(
            "desert", "savanna", "savanna_plateau", "badlands", "plains", "meadow",
            "snowy_plains", "snowy_taiga", "grove", "snowy_slopes"
    );

    public static boolean isCaravanseraiBiome(String biomeKey) {
        return biomeKey != null && CARAVANSERAI_BIOMES.contains(biomeKey.toLowerCase(Locale.ROOT));
    }

    public static boolean isOasisBiome(String biomeKey) {
        return biomeKey != null && OASIS_BIOMES.contains(biomeKey.toLowerCase(Locale.ROOT));
    }

    public static boolean isSignatureBlock(String configKey, Material mat) {
        if (configKey == null || mat == null || mat == Material.AIR || mat == Material.CAVE_AIR
                || mat == Material.VOID_AIR || mat == Material.WATER) return false;
        return switch (configKey) {
            case "tents" -> mat == Material.SANDSTONE || mat == Material.SMOOTH_SANDSTONE
                    || mat == Material.CHISELED_SANDSTONE || mat == Material.TERRACOTTA
                    || mat == Material.ORANGE_TERRACOTTA || mat == Material.LECTERN;
            case "shrines" -> mat == Material.POLISHED_BLACKSTONE_BRICKS || mat == Material.BLACKSTONE
                    || mat == Material.CRYING_OBSIDIAN || mat == Material.CHISELED_POLISHED_BLACKSTONE
                    || mat == Material.SOUL_LANTERN || mat == Material.LECTERN;
            case "chapels" -> mat == Material.CALCITE || mat == Material.DEEPSLATE_BRICKS
                    || mat == Material.STRIPPED_SPRUCE_LOG || mat == Material.GOLD_BLOCK || mat == Material.BELL;
            case "observatories" -> mat == Material.AMETHYST_BLOCK || mat == Material.QUARTZ_BLOCK
                    || mat == Material.SMOOTH_QUARTZ || mat == Material.BEACON || mat == Material.DEEPSLATE_TILES;
            case "forges" -> mat == Material.ANVIL || mat == Material.BLAST_FURNACE
                    || mat == Material.DEEPSLATE_BRICKS || mat == Material.COBBLED_DEEPSLATE || mat == Material.SMITHING_TABLE;
            case "oases" -> mat == Material.MOSS_BLOCK || mat == Material.SANDSTONE
                    || mat == Material.JUNGLE_LOG || mat == Material.AZALEA || mat == Material.FLOWERING_AZALEA;
            default -> false;
        };
    }

    private static final Material[] SMITHING_TEMPLATES = {
            Material.WAYFINDER_ARMOR_TRIM_SMITHING_TEMPLATE,
            Material.SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE,
            Material.DUNE_ARMOR_TRIM_SMITHING_TEMPLATE,
            Material.COAST_ARMOR_TRIM_SMITHING_TEMPLATE,
            Material.SPIRE_ARMOR_TRIM_SMITHING_TEMPLATE,
            Material.EYE_ARMOR_TRIM_SMITHING_TEMPLATE
    };

    private final KolbidjonPlugin plugin;
    private final NamespacedKey apostateNpcKey;
    private final NamespacedKey caravanMarkerKey;
    private final NamespacedKey caravanProgressKey;
    private final NamespacedKey chapelMarkerKey;
    private final NamespacedKey chapelProgressKey;
    private final NamespacedKey shrineMarkerKey;
    private final NamespacedKey shrineClueKey;
    private final List<WorldPoint> shrineLocations = new ArrayList<>();
    private final List<WorldPoint> tentLocations = new ArrayList<>();
    private final List<WorldPoint> chapelLocations = new ArrayList<>();
    private final List<WorldPoint> observatoryLocations = new ArrayList<>();
    private final List<WorldPoint> forgeLocations = new ArrayList<>();
    private final List<WorldPoint> oasisLocations = new ArrayList<>();
    private final Random random = new Random();

    public StructureModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        caravanMarkerKey = new NamespacedKey(plugin, "caravan_marker");
        caravanProgressKey = new NamespacedKey(plugin, "caravan_progress");
        chapelMarkerKey = new NamespacedKey(plugin, "chapel_marker");
        chapelProgressKey = new NamespacedKey(plugin, "chapel_progress");
        shrineMarkerKey = new NamespacedKey(plugin, "shrine_marker");
        shrineClueKey = new NamespacedKey(plugin, "shrine_clue");
        this.apostateNpcKey = new NamespacedKey(plugin, "apostate_npc");
        loadLocations("shrines", shrineLocations);
        loadLocations("tents", tentLocations);
        loadLocations("chapels", chapelLocations);
        loadLocations("observatories", observatoryLocations);
        loadLocations("forges", forgeLocations);
        loadLocations("oases", oasisLocations);

        // Periodic check for first-time landmark discoveries
        Bukkit.getScheduler().runTaskTimer(plugin, this::checkLandmarkDiscoveries, 40L, 40L);
    }

    public NamespacedKey getApostateNpcKey() {
        return apostateNpcKey;
    }

    public boolean isApostate(Entity e) {
        return e != null && e.getPersistentDataContainer().has(apostateNpcKey, PersistentDataType.BYTE);
    }

    private void loadLocations(String key, List<WorldPoint> target) {
        target.clear();
        for (String raw : plugin.getConfig().getStringList(key)) {
            WorldPoint point = WorldPoint.parse(raw);
            if (point != null) target.add(point);
        }
    }

    private void saveLocations(String key, List<WorldPoint> list) {
        plugin.getConfig().set(key, list.stream().map(WorldPoint::serialize).toList());
        plugin.saveConfig();
    }

    public Location findNearestShrine(Location from) {
        return findNearest(from, shrineLocations);
    }

    public Location findNearestTent(Location from) {
        return findNearest(from, tentLocations);
    }

    public Location findNearestChapel(Location from) {
        return findNearest(from, chapelLocations);
    }

    public Location findNearestObservatory(Location from) {
        return findNearest(from, observatoryLocations);
    }

    public Location findNearestForge(Location from) {
        return findNearest(from, forgeLocations);
    }

    public Location findNearestOasis(Location from) {
        return findNearest(from, oasisLocations);
    }

    public Villager findNearestApostate(Location from, double radius) {
        if (from == null || from.getWorld() == null) return null;
        Villager best = null;
        double bestSq = radius * radius;
        for (Entity e : from.getWorld().getNearbyEntities(from, radius, 12, radius)) {
            if (e instanceof Villager v && isApostate(v)) {
                double d = v.getLocation().distanceSquared(from);
                if (d < bestSq) {
                    bestSq = d;
                    best = v;
                }
            }
        }
        return best;
    }

    private Location findNearest(Location from, List<WorldPoint> list) {
        if (from == null) return null;
        World world = from.getWorld();
        if (world == null) return null;
        String worldName = world.getName();
        WorldPoint best = null;
        double bestDist = Double.MAX_VALUE;
        for (WorldPoint point : list) {
            if (!point.world().equals(worldName)) continue;
            double distance = point.distanceSquared(from.getX(), from.getY(), from.getZ());
            if (distance < bestDist) {
                best = point;
                bestDist = distance;
            }
        }
        return best == null ? null : new Location(world, best.x(), best.y(), best.z());
    }

    private boolean isTooClose(Location loc, List<WorldPoint> list, double minDist) {
        World world = loc.getWorld();
        if (world == null) return false;
        String worldName = world.getName();
        for (WorldPoint point : list) {
            if (point.world().equals(worldName)
                    && point.distanceSquared(loc.getX(), loc.getY(), loc.getZ()) < minDist * minDist) return true;
        }
        return false;
    }

    private boolean isTooCloseToAnyOther(Location loc, double minDist) {
        return isTooClose(loc, shrineLocations, minDist)
                || isTooClose(loc, tentLocations, minDist)
                || isTooClose(loc, chapelLocations, minDist)
                || isTooClose(loc, observatoryLocations, minDist)
                || isTooClose(loc, forgeLocations, minDist)
                || isTooClose(loc, oasisLocations, minDist);
    }

    private static boolean isFoliageOrSoft(Material t) {
        String name = t.name();
        return name.endsWith("_LEAVES") || name.endsWith("_LOG") || name.endsWith("_WOOD")
                || name.endsWith("_SAPLING") || name.endsWith("_STEM") || name.endsWith("_HYPHAE")
                || t == Material.SHORT_GRASS || t == Material.TALL_GRASS
                || t == Material.SEAGRASS || t == Material.TALL_SEAGRASS
                || name.contains("FERN") || name.contains("FLOWER") || name.contains("VINE")
                || name.contains("MUSHROOM") || name.contains("BUSH") || name.contains("BAMBOO")
                || name.contains("CACTUS") || name.contains("LITTER") || name.contains("PETALS")
                || t == Material.SNOW || t == Material.DANDELION || t == Material.POPPY
                || t == Material.BLUE_ORCHID || t == Material.ALLIUM || t == Material.AZURE_BLUET
                || t == Material.OXEYE_DAISY || t == Material.CORNFLOWER || t == Material.LILY_OF_THE_VALLEY
                || name.endsWith("_TULIP") || t == Material.SUNFLOWER || t == Material.LILAC
                || t == Material.ROSE_BUSH || t == Material.PEONY
                || t == Material.AZALEA || t == Material.FLOWERING_AZALEA
                || t == Material.MOSS_CARPET || t == Material.DEAD_BUSH || t == Material.SUGAR_CANE
                || t == Material.MANGROVE_ROOTS || t == Material.MUDDY_MANGROVE_ROOTS;
    }

    public static int findNaturalGroundY(World w, int x, int z) {
        int maxY = w.getHighestBlockYAt(x, z);
        int minY = w.getMinHeight() + 1;
        for (int y = maxY; y >= minY; y--) {
            Block b = w.getBlockAt(x, y, z);
            Material t = b.getType();
            if (t.isAir() || b.isLiquid()) {
                if (b.isLiquid()) return -1;
                continue;
            }
            if (isFoliageOrSoft(t)) {
                continue;
            }
            if (t.isSolid()) {
                return y;
            }
        }
        return -1;
    }

    private static String biomeKey(World w, int x, int y, int z) {
        try {
            return w.getBiome(x, y, z).getKey().getKey().toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
            return w.getBiome(x, y, z).toString().toLowerCase(Locale.ROOT);
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        if (!event.isNewChunk()) return;
        Chunk chunk = event.getChunk();
        World w = chunk.getWorld();
        if (w.getEnvironment() != World.Environment.NORMAL) return;

        int cx = (chunk.getX() << 4) + 8;
        int cz = (chunk.getZ() << 4) + 8;
        Location spawn = w.getSpawnLocation();
        if (Math.hypot(cx - spawn.getX(), cz - spawn.getZ()) < 140) return;

        int y = findNaturalGroundY(w, cx, cz);
        if (y < 60 || y > 135) return;

        String biome = biomeKey(w, cx, y, cz);
        Location center = new Location(w, cx, y + 1, cz);

        int minDistAny = Math.max(32, plugin.getConfig().getInt("structures.min-distance-any", 240));
        int minDistSame = Math.max(minDistAny, plugin.getConfig().getInt("structures.min-distance-same", 520));
        int chanceCaravan = Math.max(1, plugin.getConfig().getInt("structures.chance-caravanserai", 150));
        int chanceChapel = Math.max(1, plugin.getConfig().getInt("structures.chance-chapel", 160));
        int chanceShrine = Math.max(1, plugin.getConfig().getInt("structures.chance-shrine", 175));
        int chanceObservatory = Math.max(1, plugin.getConfig().getInt("structures.chance-observatory", 180));
        int chanceForge = Math.max(1, plugin.getConfig().getInt("structures.chance-forge", 165));
        int chanceOasis = Math.max(1, plugin.getConfig().getInt("structures.chance-oasis", 170));

        // 1 in chanceCaravan new chunks: Kolbidjon Caravanserai
        if (CARAVANSERAI_BIOMES.contains(biome) && random.nextInt(chanceCaravan) == 0) {
            if (!isTooClose(center, tentLocations, minDistSame) && !isTooCloseToAnyOther(center, minDistAny)) {
                if (buildKolbidjonTent(center, false)) return;
            }
        }

        // 1 in chanceChapel new chunks: Father Seraphim Chapel
        if (CHAPEL_BIOMES.contains(biome) && random.nextInt(chanceChapel) == 0) {
            if (!isTooClose(center, chapelLocations, minDistSame) && !isTooCloseToAnyOther(center, minDistAny)) {
                if (buildPriestChapel(center, false)) return;
            }
        }

        // 1 in chanceShrine new chunks: Apostate Dark Shrine
        if (SHRINE_BIOMES.contains(biome) && random.nextInt(chanceShrine) == 0) {
            if (!isTooClose(center, shrineLocations, minDistSame) && !isTooCloseToAnyOther(center, minDistAny)) {
                if (buildApostateShrine(center, false)) return;
            }
        }

        // 1 in chanceObservatory new chunks: Ancient Observatory
        if (OBSERVATORY_BIOMES.contains(biome) && random.nextInt(chanceObservatory) == 0) {
            if (!isTooClose(center, observatoryLocations, minDistSame) && !isTooCloseToAnyOther(center, minDistAny)) {
                if (buildObservatory(center, false)) return;
            }
        }

        // 1 in chanceForge new chunks: Traveler's Forge
        if (FORGE_BIOMES.contains(biome) && random.nextInt(chanceForge) == 0) {
            if (!isTooClose(center, forgeLocations, minDistSame) && !isTooCloseToAnyOther(center, minDistAny)) {
                if (buildForge(center, false)) return;
            }
        }

        // 1 in chanceOasis new chunks: Blooming Oasis
        if (OASIS_BIOMES.contains(biome) && random.nextInt(chanceOasis) == 0) {
            if (!isTooClose(center, oasisLocations, minDistSame) && !isTooCloseToAnyOther(center, minDistAny)) {
                buildOasis(center, false);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Admin Command: /kolbidjon structure <type>
    // -------------------------------------------------------------------------

    public void spawnStructureCommand(Player player, String rawType) {
        spawnStructureCommand(player, rawType, null);
    }

    public void spawnStructureCommand(Player player, String rawType, String extraArg) {
        if (player == null) return;
        World w = player.getWorld();
        if (w.getEnvironment() != World.Environment.NORMAL) {
            player.sendMessage("§cПостройки можно размещать только в обычном мире (Overworld).");
            return;
        }
        String type = rawType == null ? "" : rawType.trim().toLowerCase(Locale.ROOT);
        Vector dir = player.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 0.001) {
            dir = new Vector(0, 0, 1);
        } else {
            dir.normalize();
        }
        Location pLoc = player.getLocation();
        int tx = (int) Math.round(pLoc.getX() + dir.getX() * 12.0);
        int tz = (int) Math.round(pLoc.getZ() + dir.getZ() * 12.0);

        // Ensure chunks around target are loaded (radius 12 covers 21x21 Oasis & 13x17 Chapel)
        for (int cx = (tx - 12) >> 4; cx <= (tx + 12) >> 4; cx++) {
            for (int cz = (tz - 12) >> 4; cz <= (tz + 12) >> 4; cz++) {
                w.getChunkAt(cx, cz);
            }
        }

        int groundY = findNaturalGroundY(w, tx, tz);
        if (groundY < w.getMinHeight() + 10) {
            groundY = pLoc.getBlockY() - 1;
        }
        Location center = new Location(w, tx, groundY + 1, tz);

        boolean ok;
        String displayName;
        if (type.startsWith("oasis") || type.startsWith("оазис")) {
            int variant = parseOasisVariant(type, extraArg);
            displayName = "§aОазис: §e" + OasisTemplate.variantName(variant) + " §7(#" + variant + ")";
            ok = buildOasis(center, variant, true);
        } else {
            switch (type) {
                case "caravanserai", "tent", "караван", "шатёр" -> {
                    displayName = "§eКараван-сарай Колбиджона";
                    ok = buildKolbidjonTent(center, true);
                }
                case "chapel", "часовня" -> {
                    displayName = "§bХрам Отца Серафима";
                    ok = buildPriestChapel(center, true);
                }
                case "shrine", "руины" -> {
                    displayName = "§4Руины Отступника";
                    ok = buildApostateShrine(center, true);
                }
                case "observatory", "обсерватория" -> {
                    displayName = "§dДревняя Обсерватория";
                    ok = buildObservatory(center, true);
                }
                case "forge", "кузница" -> {
                    displayName = "§6Кузница Странников";
                    ok = buildForge(center, true);
                }
                default -> {
                    player.sendMessage("§eИспользование: §f/kolbidjon structure <caravanserai|chapel|shrine|oasis|observatory|forge|clean>");
                    return;
                }
            }
        }

        if (ok) {
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 0.7f, 1.2f);
            player.sendMessage("§a✦ Построено: " + displayName + " §7(X=" + center.getBlockX()
                    + ", Y=" + center.getBlockY() + ", Z=" + center.getBlockZ() + ")");
        } else {
            player.sendMessage("§cНе удалось построить " + displayName + " §cв этой точке (проверь высоту мира).");
        }
    }

    /**
     * Проверяет все сохранённые координаты структур в config.yml и удаляет призрачные записи,
     * в которых нет характерных блоков самой постройки (например, пустой океан/лес от старого сида).
     */
    public void cleanGhostStructures(org.bukkit.command.CommandSender sender) {
        int removedTents = pruneList("tents", tentLocations);
        int removedChapels = pruneList("chapels", chapelLocations);
        int removedShrines = pruneList("shrines", shrineLocations);
        int removedOases = pruneList("oases", oasisLocations);
        int removedObs = pruneList("observatories", observatoryLocations);
        int removedForges = pruneList("forges", forgeLocations);
        int totalRemoved = removedTents + removedChapels + removedShrines + removedOases + removedObs + removedForges;
        int totalKept = tentLocations.size() + chapelLocations.size() + shrineLocations.size()
                + oasisLocations.size() + observatoryLocations.size() + forgeLocations.size();
        sender.sendMessage("§a[Структуры] §fОчистка завершена: удалено призрачных записей §c" + totalRemoved
                + " §7(осталось реальных: §a" + totalKept + "§7)");
        sender.sendMessage("§7Детали: Караван-сараи §e" + tentLocations.size() + " §8(-" + removedTents + ")§7, "
                + "Руины §4" + shrineLocations.size() + " §8(-" + removedShrines + ")§7, "
                + "Храмы §b" + chapelLocations.size() + " §8(-" + removedChapels + ")§7, "
                + "Оазисы §a" + oasisLocations.size() + " §8(-" + removedOases + ")§7, "
                + "Обсерватории §d" + observatoryLocations.size() + " §8(-" + removedObs + ")§7, "
                + "Кузницы §6" + forgeLocations.size() + " §8(-" + removedForges + ")");
    }

    private int pruneList(String configKey, List<WorldPoint> list) {
        int before = list.size();
        list.removeIf(pt -> !hasSignatureBlocksInWorld(pt, configKey));
        int removed = before - list.size();
        if (removed > 0) {
            saveLocations(configKey, list);
        }
        return removed;
    }

    private boolean hasSignatureBlocksInWorld(WorldPoint pt, String configKey) {
        World w = Bukkit.getWorld(pt.world());
        if (w == null) return false;
        int cx = (int) Math.floor(pt.x()), cy = (int) Math.floor(pt.y()), cz = (int) Math.floor(pt.z());
        int hits = 0;
        for (int dx = -4; dx <= 4; dx += 2) {
            for (int dz = -4; dz <= 4; dz += 2) {
                for (int dy = -2; dy <= 3; dy++) {
                    Material m = w.getBlockAt(cx + dx, cy + dy, cz + dz).getType();
                    if (isSignatureBlock(configKey, m)) {
                        hits++;
                        if (hits >= 3) return true;
                    }
                }
            }
        }
        return false;
    }

    private int parseOasisVariant(String type, String extraArg) {
        int count = Math.max(1, OasisTemplate.variantCount());
        if (extraArg != null && !extraArg.isBlank()) {
            try {
                return Math.floorMod(Integer.parseInt(extraArg.trim()), count);
            } catch (NumberFormatException ignored) {}
        }
        String suffix = type.replace("oasis", "").replace("оазис", "").replace(":", "").replace("_", "").trim();
        if (!suffix.isEmpty()) {
            try {
                return Math.floorMod(Integer.parseInt(suffix), count);
            } catch (NumberFormatException ignored) {}
        }
        return random.nextInt(count);
    }

    // -------------------------------------------------------------------------
    // Admin Command: /kolbidjon locate <type|all> [tp]
    // -------------------------------------------------------------------------

    public void locateStructureCommand(Player player, String rawType, boolean teleport) {
        if (player == null) return;
        World w = player.getWorld();
        if (w.getEnvironment() != World.Environment.NORMAL) {
            player.sendMessage("§cПоиск построек работает только в обычном мире (Overworld).");
            return;
        }
        String type = rawType == null ? "all" : rawType.trim().toLowerCase(Locale.ROOT);
        Location from = player.getLocation();

        if ("all".equals(type) || "все".equals(type)) {
            player.sendMessage("§8§m----------------------------------------");
            player.sendMessage("§6§lБлижайшие постройки Kolbidjon в этом мире:");
            sendLocateLine(player, from, "caravanserai", "§eКараван-сарай Колбиджона", findNearestTent(from));
            sendLocateLine(player, from, "chapel", "§bЧасовня Отца Серафима", findNearestChapel(from));
            sendLocateLine(player, from, "shrine", "§4Руины Отступника", findNearestShrine(from));
            sendLocateLine(player, from, "oasis", "§aЦветущий Оазис", findNearestOasis(from));
            sendLocateLine(player, from, "observatory", "§dДревняя Обсерватория", findNearestObservatory(from));
            sendLocateLine(player, from, "forge", "§6Кузница Странников", findNearestForge(from));
            player.sendMessage("§7Нажми на §a[x, y, z]§7, чтобы телепортироваться!");
            player.sendMessage("§8§m----------------------------------------");
            return;
        }

        String canonical;
        String displayName;
        Location nearest;
        switch (type) {
            case "caravanserai", "tent", "караван", "шатёр" -> {
                canonical = "caravanserai";
                displayName = "§eКараван-сарай Колбиджона";
                nearest = findNearestTent(from);
            }
            case "chapel", "часовня" -> {
                canonical = "chapel";
                displayName = "§bЧасовня Отца Серафима";
                nearest = findNearestChapel(from);
            }
            case "shrine", "руины" -> {
                canonical = "shrine";
                displayName = "§4Руины Отступника";
                nearest = findNearestShrine(from);
            }
            case "oasis", "оазис" -> {
                canonical = "oasis";
                displayName = "§aЦветущий Оазис";
                nearest = findNearestOasis(from);
            }
            case "observatory", "обсерватория" -> {
                canonical = "observatory";
                displayName = "§dДревняя Обсерватория";
                nearest = findNearestObservatory(from);
            }
            case "forge", "кузница" -> {
                canonical = "forge";
                displayName = "§6Кузница Странников";
                nearest = findNearestForge(from);
            }
            default -> {
                player.sendMessage("§eИспользование: §f/kolbidjon locate <caravanserai|chapel|shrine|oasis|observatory|forge|all> [tp]");
                return;
            }
        }

        if (nearest == null) {
            // Auto-generate one ~120 blocks away so /kolbidjon locate ALWAYS works even in a brand-new world!
            nearest = generateStructureAtDistance(player, canonical, 120.0);
            if (nearest != null) {
                player.sendMessage("§7(В мире ещё не было этой постройки — сгенерирована новая в ~120 м!)");
            } else {
                sendLocateLine(player, from, canonical, displayName, null);
                return;
            }
        }

        sendLocateLine(player, from, canonical, displayName, nearest);

        if (teleport) {
            Location tpLoc = safeTeleportOutside(nearest);
            player.teleport(tpLoc);
            player.playSound(tpLoc, Sound.ENTITY_ENDERMAN_TELEPORT, 0.9f, 1.1f);
            player.sendMessage("§a✦ Телепортация к " + displayName + " §7(" + tpLoc.getBlockX()
                    + ", " + tpLoc.getBlockY() + ", " + tpLoc.getBlockZ() + ")");
        }
    }

    private Location generateStructureAtDistance(Player player, String canonical, double distance) {
        World w = player.getWorld();
        Vector dir = player.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 0.001) {
            dir = new Vector(0, 0, 1);
        } else {
            dir.normalize();
        }
        int tx = (int) Math.round(player.getLocation().getX() + dir.getX() * distance);
        int tz = (int) Math.round(player.getLocation().getZ() + dir.getZ() * distance);
        for (int cx = (tx - 12) >> 4; cx <= (tx + 12) >> 4; cx++) {
            for (int cz = (tz - 12) >> 4; cz <= (tz + 12) >> 4; cz++) {
                w.getChunkAt(cx, cz);
            }
        }
        int groundY = findNaturalGroundY(w, tx, tz);
        if (groundY < w.getMinHeight() + 10) {
            groundY = Math.max(64, player.getLocation().getBlockY() - 1);
        }
        Location center = new Location(w, tx, groundY + 1, tz);
        boolean ok = switch (canonical) {
            case "caravanserai" -> buildKolbidjonTent(center, true);
            case "chapel" -> buildPriestChapel(center, true);
            case "shrine" -> buildApostateShrine(center, true);
            case "oasis" -> buildOasis(center, true);
            case "observatory" -> buildObservatory(center, true);
            case "forge" -> buildForge(center, true);
            default -> false;
        };
        return ok ? center : null;
    }

    private Location safeTeleportOutside(Location center) {
        World w = center.getWorld();
        int tx = center.getBlockX();
        int tz = center.getBlockZ() + 7;
        w.getChunkAt(tx >> 4, tz >> 4);
        int gy = findNaturalGroundY(w, tx, tz);
        int ty = (gy >= w.getMinHeight() + 5) ? gy + 1 : center.getBlockY();
        return new Location(w, tx + 0.5, ty, tz + 0.5, 180f, 0f);
    }

    private void sendLocateLine(Player player, Location from, String key, String displayName, Location target) {
        if (target == null) {
            TextComponent line = new TextComponent("§7• " + displayName + "§7: ещё не найдена — ");
            TextComponent btn = new TextComponent("[Построить рядом]");
            btn.setColor(ChatColor.YELLOW);
            btn.setClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/kolbidjon structure " + key));
            btn.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text("§eКликни, чтобы вставить /kolbidjon structure " + key)));
            line.addExtra(btn);
            player.spigot().sendMessage(line);
            return;
        }
        int bx = target.getBlockX();
        int by = target.getBlockY();
        int bz = target.getBlockZ();
        int tpZ = bz + 7;
        long dist = Math.round(from.distance(target));
        TextComponent line = new TextComponent("§a• " + displayName + " §7(" + dist + " м): ");
        TextComponent coords = new TextComponent("[" + bx + ", " + by + ", " + bz + "]");
        coords.setColor(ChatColor.GREEN);
        coords.setBold(true);
        coords.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tp @s " + bx + " " + (by + 1) + " " + tpZ));
        coords.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text("§aНажми, чтобы телепортироваться к " + displayName)));
        line.addExtra(coords);
        player.spigot().sendMessage(line);
    }

    // -------------------------------------------------------------------------
    // Existing Structures (Upgraded with Foundation Skirt & Themed Loot Chests)
    // -------------------------------------------------------------------------

    public boolean buildApostateShrine(Location center) {
        return buildApostateShrine(center, false);
    }

    public boolean buildApostateShrine(Location center, boolean force) {
        World w = center.getWorld();
        if (w == null || (!force && tooCloseToLandmark(center))
                || !placeGroundLayout(center, ShrineLayout.RADIUS, ShrineLayout.RADIUS,
                        ShrineLayout.LOW, ShrineLayout.HIGH, ShrineLayout.blocks(),
                        Material.POLISHED_BLACKSTONE_BRICKS, Material.BLACKSTONE, force)) return false;
        int x = center.getBlockX(), y = center.getBlockY(), z = center.getBlockZ();
        String site = w.getUID() + ":" + x + ":" + y + ":" + z;
        markLandmark(w, x, y, z, ShrineLayout.LEDGER, shrineMarkerKey, site, "ledger", "Пепельная запись",
                "У каждой сделки две стороны. Слева от разбитого окна запечатай реликвию. Справа можешь забрать её. Выбор записывается один раз.");
        markLandmark(w, x, y, z, ShrineLayout.SEAL, shrineMarkerKey, site, "seal", null, null);
        markLandmark(w, x, y, z, ShrineLayout.TAKE, shrineMarkerKey, site, "take", null, null);

        var cache = ShrineLayout.MARKET_CHEST;
        if (w.getBlockAt(x + cache.x(), y + cache.y(), z + cache.z()).getState() instanceof Chest chest) {
            fillThemedLootChest(chest, "shrine");
        }
        var teacher = ShrineLayout.TEACHER;
        Location npcLoc = new Location(w, x + teacher.x() + 0.5, y + teacher.y(), z + teacher.z() + 0.5);
        Villager apostate = (Villager) w.spawnEntity(npcLoc, EntityType.VILLAGER);
        apostate.setCustomName("§4§lОтступник Иблиса §8(Тёмная Лавка)");
        apostate.setCustomNameVisible(true);
        apostate.setProfession(Villager.Profession.NITWIT);
        apostate.setVillagerLevel(5);
        apostate.setVillagerExperience(1);
        apostate.setInvulnerable(true);
        apostate.setRemoveWhenFarAway(false);
        apostate.setAI(false);
        apostate.getPersistentDataContainer().set(apostateNpcKey, PersistentDataType.BYTE, (byte) 1);
        shrineLocations.add(new WorldPoint(w.getName(), x, y, z));
        saveLocations("shrines", shrineLocations);
        return true;
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST, ignoreCancelled = true)
    public void onShrineArtifact(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null
                || (block.getType() != Material.LECTERN && block.getType() != Material.BARREL)
                || !(block.getState() instanceof TileState tile)) return;
        String marker = tile.getPersistentDataContainer().get(shrineMarkerKey, PersistentDataType.STRING);
        if (marker == null) return;
        int split = marker.lastIndexOf('|');
        if (split <= 0) return;
        String site = marker.substring(0, split);
        String action = marker.substring(split + 1);
        if (!"ledger".equals(action)) event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;

        Player player = event.getPlayer();
        var data = player.getPersistentDataContainer();
        if ("ledger".equals(action)) {
            data.set(shrineClueKey, PersistentDataType.STRING, site);
            player.sendMessage("§8[Руины] §7Прочти запись: из двух реликвариев можно выбрать один.");
            return;
        }
        if (!"seal".equals(action) && !"take".equals(action)) return;
        if (!site.equals(data.get(shrineClueKey, PersistentDataType.STRING))) {
            player.sendMessage("§7Сначала узнай историю места из пепельной записи на кафедре.");
            return;
        }
        boolean seal = "seal".equals(action);
        ItemStack relic = seal
                ? plugin.menuIcon(Material.AMETHYST_SHARD, "§d§lСломанная печать", "§7Ты оставил реликвию запечатанной.")
                : plugin.menuIcon(Material.CRYING_OBSIDIAN, "§5§lУголь Отступника", "§7Ты унёс реликвию из руин.");
        plugin.getMysteryModule().recordDiscovery(player, "shrine_choice", "Цена пепла", relic);
    }

    public boolean buildKolbidjonTent(Location center) {
        return buildKolbidjonTent(center, false);
    }

    public boolean buildKolbidjonTent(Location center, boolean force) {
        World w = center.getWorld();
        if (w == null || (!force && tooCloseToLandmark(center))
                || !placeGroundLayout(center, CaravanseraiLayout.RADIUS, CaravanseraiLayout.RADIUS,
                        CaravanseraiLayout.LOW, CaravanseraiLayout.HIGH, CaravanseraiLayout.blocks(),
                        Material.SANDSTONE, Material.SMOOTH_SANDSTONE, force)) return false;
        int bx = center.getBlockX(), by = center.getBlockY(), bz = center.getBlockZ();
        String site = w.getUID() + ":" + bx + ":" + by + ":" + bz;
        markCaravanserai(w, bx, by, bz, CaravanseraiLayout.LEDGER, site, "ledger");
        markCaravanserai(w, bx, by, bz, CaravanseraiLayout.WELL, site, "well");
        markCaravanserai(w, bx, by, bz, CaravanseraiLayout.SPICE, site, "spice");
        markCaravanserai(w, bx, by, bz, CaravanseraiLayout.LAMP, site, "lamp");
        markCaravanserai(w, bx, by, bz, CaravanseraiLayout.ARCHIVE, site, "archive");

        // Place upgraded Caravanserai Treasure Chest in the quiet NW market alcove
        Block chestBlock = w.getBlockAt(bx - 5, by, bz - 6);
        chestBlock.setBlockData(safeBlockData("chest[facing=south,type=single,waterlogged=false]"), false);
        w.getBlockAt(bx - 5, by + 1, bz - 6).setType(Material.AIR, false);
        if (chestBlock.getState() instanceof Chest chest) {
            fillThemedLootChest(chest, "caravanserai");
        }

        var npc = CaravanseraiLayout.MERCHANT;
        Villager merchant = plugin.spawnKolbidjonAt(new Location(w, bx + npc.x() + 0.5, by + npc.y(), bz + npc.z() + 0.5));
        if (merchant != null) merchant.setAI(false);
        tentLocations.add(new WorldPoint(w.getName(), bx, by, bz));
        saveLocations("tents", tentLocations);
        return true;
    }

    private static boolean naturalForStructure(Block block, int dy) {
        Material type = block.getType();
        if (type.isAir()) return true;
        if (block.isLiquid()) return false;
        if (isFoliageOrSoft(type)) return true;
        return switch (type) {
            case SAND, RED_SAND, SANDSTONE, RED_SANDSTONE, GRASS_BLOCK, DIRT, COARSE_DIRT,
                    PODZOL, ROOTED_DIRT, MYCELIUM, SNOW_BLOCK, POWDER_SNOW,
                    STONE, ANDESITE, GRANITE, DIORITE, DEEPSLATE, TUFF, CALCITE,
                    GRAVEL, CLAY, TERRACOTTA, RED_TERRACOTTA, ORANGE_TERRACOTTA,
                    YELLOW_TERRACOTTA, WHITE_TERRACOTTA, LIGHT_GRAY_TERRACOTTA, BROWN_TERRACOTTA,
                    MOSS_BLOCK, MUD -> dy <= 1;
            default -> false;
        };
    }

    private void markCaravanserai(World world, int x, int y, int z, CaravanseraiLayout.Cell cell,
                                  String site, String marker) {
        markLandmark(world, x, y, z, cell, caravanMarkerKey, site, marker, "Путевой журнал",
                "Сначала напоили верблюдов. Затем разгрузили пряности. К сумеркам пересчитали фонари.");
    }

    public ItemStack createDiscoveryJournal(String title, String author, String page) {
        ItemStack journal = new ItemStack(Material.WRITTEN_BOOK);
        if (journal.getItemMeta() instanceof org.bukkit.inventory.meta.BookMeta meta) {
            meta.setTitle(title);
            meta.setAuthor(author);
            meta.addPage(page);
            meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, "discovery_journal");
            journal.setItemMeta(meta);
        }
        plugin.applyItemVisuals(journal, "discovery_journal");
        return journal;
    }

    private void markLandmark(World world, int x, int y, int z, CaravanseraiLayout.Cell cell,
                              NamespacedKey markerKey, String site, String marker, String title, String page) {
        Block block = world.getBlockAt(x + cell.x(), y + cell.y(), z + cell.z());
        if (block.getState() instanceof TileState tile) {
            tile.getPersistentDataContainer().set(markerKey, PersistentDataType.STRING, site + "|" + marker);
            if (title != null && page != null && tile instanceof org.bukkit.block.Lectern lectern) {
                String author = markerKey.equals(chapelMarkerKey) ? "Отец Серафим" : markerKey.equals(shrineMarkerKey) ? "Отступник" : "Колбиджон";
                lectern.getSnapshotInventory().setItem(0, createDiscoveryJournal(title, author, page));
            }
            tile.update();
        }
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCaravanseraiInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null
                || (block.getType() != Material.BARREL && block.getType() != Material.LECTERN)
                || !(block.getState() instanceof TileState tile)) return;
        String marker = tile.getPersistentDataContainer().get(caravanMarkerKey, PersistentDataType.STRING);
        if (marker == null) return;
        int split = marker.lastIndexOf('|');
        if (split <= 0) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;

        Player player = event.getPlayer();
        String site = marker.substring(0, split);
        String action = marker.substring(split + 1);
        var data = player.getPersistentDataContainer();
        String prefix = site + "|";
        String progress = data.getOrDefault(caravanProgressKey, PersistentDataType.STRING, "");
        int step = CaravanseraiTrail.progress(progress, prefix);
        if ("ledger".equals(action)) {
            player.sendMessage("§6[Путевой журнал] §f«Караван шёл как всегда: сначала напоили верблюдов,");
            player.sendMessage("§fзатем разгрузили пряности, а к сумеркам пересчитали фонари».");
            if (!progress.startsWith(prefix)) data.set(caravanProgressKey, PersistentDataType.STRING, prefix + "0");
            return;
        }
        if ("archive".equals(action)) {
            if (step < 3) {
                player.sendMessage("§7Печать на архиве не поддаётся. Кто-то оставил маршрут в путевом журнале.");
                return;
            }
            plugin.getMysteryModule().recordDiscovery(player, "caravan_archive", "Архив трёх караванов",
                    plugin.menuIcon(Material.AMETHYST_SHARD, "§d§lПечать караванщика",
                            "§7Три остановки одного пути. Архив найден."));
            return;
        }
        if (!CaravanseraiTrail.known(action)) return;
        if (!progress.startsWith(prefix)) {
            player.sendMessage("§7На бочке есть отметка. Загляни в путевой журнал на кафедре.");
            return;
        }
        int next = CaravanseraiTrail.advance(step, action);
        if (step == 3) {
            player.sendMessage("§6[Тайна] §fЗа восточными полками есть спуск под двор.");
        } else if (next == 0) {
            data.set(caravanProgressKey, PersistentDataType.STRING, prefix + "0");
            player.sendMessage("§7Знаки вспыхнули не в том порядке. Маршрут можно начать заново.");
        } else {
            data.set(caravanProgressKey, PersistentDataType.STRING, prefix + next);
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 0.7f + next * 0.2f);
            player.sendMessage(next == 3
                    ? "§6[Тайна] §fТри знака сложились. За восточными полками есть спуск под двор."
                    : "§6[Тайна] §fЗнак принят (" + next + "/3).");
        }
    }

    public boolean buildPriestChapel(Location center) {
        return buildPriestChapel(center, false);
    }

    public boolean buildPriestChapel(Location center, boolean force) {
        World world = center.getWorld();
        if (world == null || (!force && tooCloseToLandmark(center))
                || !placeGroundLayout(center, ChapelLayout.WIDTH_RADIUS, ChapelLayout.DEPTH_RADIUS,
                        ChapelLayout.LOW, ChapelLayout.HIGH, ChapelLayout.blocks(),
                        Material.STONE_BRICKS, Material.POLISHED_DIORITE, force)) return false;
        int x = center.getBlockX(), y = center.getBlockY(), z = center.getBlockZ();
        String site = world.getUID() + ":" + x + ":" + y + ":" + z;
        markLandmark(world, x, y, z, ChapelLayout.LEDGER, chapelMarkerKey, site, "ledger",
                "Записки звонаря", "Сначала позови синие сумерки. Затем разбуди башню. Последним ответит тёплое окно.");
        markLandmark(world, x, y, z, ChapelLayout.ARCHIVE, chapelMarkerKey, site, "archive", null, null);
        markLandmark(world, x, y, z, ChapelLayout.WEST_BELL, chapelMarkerKey, site, "west", null, null);
        markLandmark(world, x, y, z, ChapelLayout.TOWER_BELL, chapelMarkerKey, site, "tower", null, null);
        markLandmark(world, x, y, z, ChapelLayout.EAST_BELL, chapelMarkerKey, site, "east", null, null);

        // Place upgraded Chapel Sanctuary Treasure Chest in the NW sacristy nook (preserving bookshelf at -5,0,-5)
        Block chestBlock = world.getBlockAt(x - 4, y, z - 5);
        chestBlock.setBlockData(safeBlockData("chest[facing=south,type=single,waterlogged=false]"), false);
        world.getBlockAt(x - 4, y + 1, z - 5).setType(Material.AIR, false);
        if (chestBlock.getState() instanceof Chest chest) {
            fillThemedLootChest(chest, "chapel");
        }

        Location anchor = new Location(world, x, y, z);
        chapelLocations.add(new WorldPoint(world.getName(), x, y, z));
        saveLocations("chapels", chapelLocations);
        if (plugin.getReligionModule() != null) plugin.getReligionModule().addChurchLocation(anchor);
        if (plugin.getNpcAiModule() != null) {
            var priest = ChapelLayout.PRIEST;
            Villager villager = plugin.getNpcAiModule().spawnPriestAt(
                    new Location(world, x + priest.x() + 0.5, y + priest.y(), z + priest.z() + 0.5));
            if (villager != null) villager.setAI(false);
        }
        return true;
    }

    public boolean buildCouncilHall(Location center) {
        return !tooCloseToLandmark(center)
                && placeGroundLayout(center, CouncilLayout.RX, CouncilLayout.RZ,
                        CouncilLayout.LOW, CouncilLayout.HIGH, CouncilLayout.blocks(),
                        Material.STONE_BRICKS, Material.COBBLESTONE, false);
    }

    // -------------------------------------------------------------------------
    // NEW Epic Landmark 1: Древняя Обсерватория (Ancient Observatory)
    // -------------------------------------------------------------------------

    public boolean buildObservatory(Location center) {
        return buildObservatory(center, false);
    }

    public boolean buildObservatory(Location center, boolean force) {
        World w = center.getWorld();
        if (w == null || (!force && tooCloseToLandmark(center))) return false;
        Map<CaravanseraiLayout.Cell, String> layout = buildObservatoryLayout();
        if (!placeGroundLayout(center, 5, 5, -2, 13, layout,
                Material.STONE_BRICKS, Material.COBBLED_DEEPSLATE, force)) return false;

        int x = center.getBlockX(), y = center.getBlockY(), z = center.getBlockZ();

        // Fill Observatory lectern with starlight lore
        Block lecternBlock = w.getBlockAt(x + 2, y, z + 1);
        if (lecternBlock.getState() instanceof org.bukkit.block.Lectern lectern) {
            lectern.getSnapshotInventory().setItem(0, createDiscoveryJournal(
                    "Звёздный Атлас",
                    "Звездочёт Нового Света",
                    "Когда аметистовый шпиль ловит свет полуночи, древние компасы указывают путь к сокровищам и звёздному знаку."));
            lectern.update();
        }

        // Fill Observatory Treasure Chest
        if (w.getBlockAt(x, y, z - 3).getState() instanceof Chest chest) {
            fillThemedLootChest(chest, "observatory");
        }

        observatoryLocations.add(new WorldPoint(w.getName(), x, y, z));
        saveLocations("observatories", observatoryLocations);
        return true;
    }

    private static Map<CaravanseraiLayout.Cell, String> buildObservatoryLayout() {
        var b = new LinkedHashMap<CaravanseraiLayout.Cell, String>();
        // Clear interior & exterior bounding box
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                int distSq = x * x + z * z;
                for (int y = 0; y <= 13; y++) {
                    if (distSq <= 27) setCell(b, x, y, z, "air");
                }
                // Octagonal/circular base floor (y = -2..-1)
                if (distSq <= 25) {
                    setCell(b, x, -2, z, "cobbled_deepslate");
                    String floor = "stone_bricks";
                    if (distSq <= 2 || (Math.abs(x) == 0 && Math.abs(z) <= 3) || (Math.abs(z) == 0 && Math.abs(x) <= 3)) {
                        floor = (x == 0 && z == 0) ? "amethyst_block" : "polished_deepslate";
                    } else if ((x + z) % 3 == 0) {
                        floor = "chiseled_stone_bricks";
                    }
                    setCell(b, x, -1, z, floor);
                }
            }
        }

        // Ground floor octagonal walls (y = 0..4), radius 4-5
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                int manhattan = Math.abs(x) + Math.abs(z);
                int cheb = Math.max(Math.abs(x), Math.abs(z));
                boolean wall = (cheb == 4 && manhattan <= 6) || (cheb == 3 && manhattan == 6);
                if (!wall) continue;
                for (int y = 0; y <= 4; y++) {
                    // South arched entrance (z == 4, |x| <= 1, y <= 2)
                    if (z == 4 && Math.abs(x) <= 1 && y <= 2) continue;
                    if (z == 4 && Math.abs(x) <= 1 && y == 3) {
                        setCell(b, x, y, z, x == 0 ? "gold_block" : "stone_brick_stairs[facing=" + (x < 0 ? "east" : "west") + ",half=top]");
                        continue;
                    }
                    // Stained glass windows on W, E, N
                    boolean window = (y >= 1 && y <= 3)
                            && ((z == -4 && Math.abs(x) <= 1) || (Math.abs(x) == 4 && Math.abs(z) <= 1));
                    if (window) {
                        setCell(b, x, y, z, y == 2 ? "purple_stained_glass_pane" : "blue_stained_glass_pane");
                    } else if (y == 4) {
                        setCell(b, x, y, z, (x + z) % 2 == 0 ? "waxed_cut_copper" : "deepslate_bricks");
                    } else if (Math.abs(x) == 3 && Math.abs(z) == 3) {
                        setCell(b, x, y, z, y == 0 || y == 3 ? "gold_block" : "deepslate_bricks");
                    } else {
                        setCell(b, x, y, z, (y == 0) ? "polished_deepslate" : ((x + y + z) % 4 == 0 ? "cracked_stone_bricks" : "stone_bricks"));
                    }
                }
            }
        }

        // Entrance flanking lanterns & copper trim
        setCell(b, -2, 2, 5, "lantern[hanging=false]");
        setCell(b, 2, 2, 5, "lantern[hanging=false]");
        setCell(b, -2, 0, 5, "stone_brick_wall");
        setCell(b, -2, 1, 5, "stone_brick_wall");
        setCell(b, 2, 0, 5, "stone_brick_wall");
        setCell(b, 2, 1, 5, "stone_brick_wall");

        // Ground floor interior: enchanting table, bookshelves, lectern, cartography, treasure chest
        setCell(b, 0, 0, 0, "enchanting_table");
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                setCell(b, dx, 0, dz, (dx + dz) % 2 == 0 ? "purple_carpet" : "blue_carpet");
            }
        }
        // Bookshelf alcoves
        for (int y = 0; y <= 2; y++) {
            setCell(b, -2, y, -3, "bookshelf");
            setCell(b, 2, y, -3, "bookshelf");
            setCell(b, 3, y, -1, y == 1 ? "chiseled_bookshelf[facing=west]" : "bookshelf");
            setCell(b, 3, y, 1, y == 1 ? "chiseled_bookshelf[facing=west]" : "bookshelf");
        }
        setCell(b, -2, 0, 2, "cartography_table");
        setCell(b, 2, 0, 1, "lectern[facing=south]");
        setCell(b, 0, 0, -3, "chest[facing=south,type=single,waterlogged=false]");
        setCell(b, -2, 3, -2, "lantern[hanging=true]");
        setCell(b, 2, 3, -2, "lantern[hanging=true]");
        setCell(b, 2, 3, 2, "lantern[hanging=true]");

        // Mid floor deck (y = 4) and exterior parapet (y = 5)
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                if (Math.abs(x) + Math.abs(z) <= 5) {
                    setCell(b, x, 4, z, (x + z) % 2 == 0 ? "polished_deepslate" : "spruce_planks");
                }
            }
        }
        // Exterior corner parapet lanterns on y = 5
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                setCell(b, sx * 3, 5, sz * 3, "stone_brick_wall");
                setCell(b, sx * 3, 6, sz * 3, "lantern[hanging=false]");
            }
        }

        // Upper tower (y = 5..8), narrower octagon (cheb <= 3, manhattan <= 4)
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                int manhattan = Math.abs(x) + Math.abs(z);
                int cheb = Math.max(Math.abs(x), Math.abs(z));
                boolean wall = (cheb == 3 && manhattan <= 4) || (cheb == 2 && manhattan == 4);
                if (!wall) continue;
                for (int y = 5; y <= 8; y++) {
                    boolean window = (y == 6 || y == 7) && ((Math.abs(x) == 3 && z == 0) || (Math.abs(z) == 3 && x == 0));
                    if (window && !(x == -3 && z == 0)) {
                        setCell(b, x, y, z, "light_blue_stained_glass_pane");
                    } else if (y == 5) {
                        setCell(b, x, y, z, (x + z) % 2 == 0 ? "waxed_cut_copper" : "deepslate_bricks");
                    } else if (y == 8) {
                        setCell(b, x, y, z, Math.abs(x) == 2 && Math.abs(z) == 2 ? "gold_block" : "waxed_cut_copper");
                    } else {
                        setCell(b, x, y, z, "deepslate_bricks");
                    }
                }
            }
        }
        setCell(b, 0, 7, 0, "soul_lantern[hanging=true]");
        setCell(b, 1, 5, -1, "bookshelf");
        setCell(b, 1, 6, -1, "bookshelf");

        // Observation deck floor (y = 8) & balustrade (y = 9)
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                setCell(b, x, 8, z, (Math.abs(x) + Math.abs(z) <= 1) ? "amethyst_block" : "polished_deepslate");
            }
        }
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                int cheb = Math.max(Math.abs(x), Math.abs(z));
                int manhattan = Math.abs(x) + Math.abs(z);
                if ((cheb == 3 && manhattan <= 4) || (cheb == 2 && manhattan == 4)) {
                    setCell(b, x, 9, z, (x + z) % 2 == 0 ? "deepslate_brick_wall" : "waxed_cut_copper_slab[type=bottom]");
                }
            }
        }

        // 4 Copper & Gold spire arches + Amethyst Crystal Spire (y = 9..13)
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                setCell(b, sx * 2, 9, sz * 2, "waxed_copper_block");
                setCell(b, sx * 2, 10, sz * 2, "gold_block");
                setCell(b, sx * 2, 11, sz * 2, "lantern[hanging=false]");
            }
        }
        setCell(b, 0, 9, 0, "amethyst_block");
        setCell(b, 0, 10, 0, "budding_amethyst");
        setCell(b, 0, 11, 0, "amethyst_block");
        setCell(b, 0, 12, 0, "amethyst_cluster[facing=up]");
        setCell(b, 0, 13, 0, "lightning_rod[facing=up]");
        setCell(b, 1, 9, 0, "amethyst_cluster[facing=up]");
        setCell(b, -1, 9, 0, "amethyst_cluster[facing=up]");
        setCell(b, 0, 9, 1, "amethyst_cluster[facing=up]");
        setCell(b, 0, 9, -1, "amethyst_cluster[facing=up]");
        setCell(b, 2, 10, 0, "end_rod[facing=up]");
        setCell(b, -2, 10, 0, "end_rod[facing=up]");
        setCell(b, 0, 10, 2, "end_rod[facing=up]");
        setCell(b, 0, 10, -2, "end_rod[facing=up]");

        // Ladder access on the inner west wall from y=0 up to observation deck y=8
        setCell(b, -3, 0, 0, "deepslate_bricks");
        for (int y = 0; y <= 8; y++) {
            setCell(b, -3, y, 0, "deepslate_bricks");
            setCell(b, -2, y, 0, "ladder[facing=east]");
        }
        setCell(b, -2, 9, 0, "air");

        return b;
    }

    // -------------------------------------------------------------------------
    // NEW Epic Landmark 2: Кузница Странников (Traveler's Forge - 11x13)
    // -------------------------------------------------------------------------

    public boolean buildForge(Location center) {
        return buildForge(center, false);
    }

    public boolean buildForge(Location center, boolean force) {
        World w = center.getWorld();
        if (w == null || (!force && tooCloseToLandmark(center))) return false;
        Map<CaravanseraiLayout.Cell, String> layout = buildForgeLayout();
        if (!placeGroundLayout(center, 5, 6, -2, 10, layout,
                Material.DEEPSLATE_BRICKS, Material.STONE_BRICKS, force)) return false;

        int x = center.getBlockX(), y = center.getBlockY(), z = center.getBlockZ();

        // Fill Master Smith Chest inside the workshop room
        if (w.getBlockAt(x, y, z - 4).getState() instanceof Chest chest) {
            fillThemedLootChest(chest, "forge");
        }

        // Spawn decorative smithy Armor Stand wearing iron gear on the covered porch
        Location standLoc = new Location(w, x + 1 + 0.5, y, z + 4 + 0.5, 160f, 0f);
        ArmorStand stand = (ArmorStand) w.spawnEntity(standLoc, EntityType.ARMOR_STAND);
        stand.setArms(true);
        stand.setBasePlate(true);
        stand.setGravity(false);
        stand.setInvulnerable(true);
        if (stand.getEquipment() != null) {
            stand.getEquipment().setHelmet(new ItemStack(Material.IRON_HELMET));
            stand.getEquipment().setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
            stand.getEquipment().setItemInMainHand(new ItemStack(Material.IRON_SWORD));
        }
        for (org.bukkit.inventory.EquipmentSlot slot : org.bukkit.inventory.EquipmentSlot.values()) {
            stand.addEquipmentLock(slot, ArmorStand.LockType.REMOVING_OR_CHANGING);
            stand.addEquipmentLock(slot, ArmorStand.LockType.ADDING_OR_CHANGING);
        }

        forgeLocations.add(new WorldPoint(w.getName(), x, y, z));
        saveLocations("forges", forgeLocations);
        return true;
    }

    private static Map<CaravanseraiLayout.Cell, String> buildForgeLayout() {
        var b = new LinkedHashMap<CaravanseraiLayout.Cell, String>();
        // Clear bounding box (11x13, y=0..10) & solid foundation/floor (y=-2..-1)
        for (int x = -5; x <= 5; x++) {
            for (int z = -6; z <= 6; z++) {
                for (int y = 0; y <= 10; y++) setCell(b, x, y, z, "air");
                if (Math.abs(x) <= 4 && Math.abs(z) <= 5) {
                    setCell(b, x, -2, z, (x + z) % 2 == 0 ? "cobbled_deepslate" : "cobblestone");
                    if (z >= 1) {
                        // Stonework open-air smithing porch floor (fireproof)
                        String porchFloor = (Math.abs(x) <= 1) ? "polished_deepslate"
                                : ((x + z) % 3 == 0 ? "stone_bricks" : "cobbled_deepslate");
                        setCell(b, x, -1, z, porchFloor);
                    } else {
                        // Cozy indoor workshop floor
                        String roomFloor = (Math.abs(x) == 4 || z == -5 || z == 0)
                                ? "deepslate_bricks"
                                : ((x + z) % 2 == 0 ? "spruce_planks" : "dark_oak_planks");
                        setCell(b, x, -1, z, roomFloor);
                    }
                }
            }
        }

        // Corner & porch timber pillars on deepslate bases (y = 0..3)
        for (int sx : new int[]{-4, 4}) {
            for (int sz : new int[]{-5, 0, 5}) {
                setCell(b, sx, 0, sz, "deepslate_bricks");
                for (int y = 1; y <= 3; y++) {
                    setCell(b, sx, y, sz, "stripped_spruce_log");
                }
            }
        }

        // Indoor workshop outer walls: back (z = -5), west/east (x = ±4, z = -4..-1)
        for (int x = -3; x <= 3; x++) {
            setCell(b, x, 0, -5, "deepslate_bricks");
            setCell(b, x, 1, -5, Math.abs(x) <= 1 ? "stone_bricks" : "cracked_stone_bricks");
            boolean win = (Math.abs(x) == 2);
            setCell(b, x, 2, -5, win ? "iron_bars" : "dark_oak_planks");
            setCell(b, x, 3, -5, "stripped_spruce_log");
        }
        for (int z = -4; z <= -1; z++) {
            for (int sx : new int[]{-4, 4}) {
                setCell(b, sx, 0, z, "deepslate_bricks");
                boolean win = (z == -3 || z == -2);
                setCell(b, sx, 1, z, win ? "stone_bricks" : "stone_bricks");
                setCell(b, sx, 2, z, win ? "iron_bars" : "dark_oak_planks");
                setCell(b, sx, 3, z, "stripped_spruce_log");
            }
        }

        // Dividing wall between porch and workshop (z = 0) with arched doorway at x = -1..0
        for (int x = -3; x <= 3; x++) {
            if (x == -1 || x == 0) {
                setCell(b, x, 3, 0, "stripped_spruce_log");
                continue;
            }
            setCell(b, x, 0, 0, "deepslate_bricks");
            boolean win = (x == 2);
            setCell(b, x, 1, 0, win ? "iron_bars" : "stone_bricks");
            setCell(b, x, 2, 0, win ? "iron_bars" : "dark_oak_planks");
            setCell(b, x, 3, 0, "stripped_spruce_log");
        }

        // Covered open-air smithing porch beams & railings (z = 1..5)
        for (int x = -3; x <= 3; x++) {
            setCell(b, x, 3, 5, "stripped_spruce_log");
        }
        for (int z = 1; z <= 4; z++) {
            setCell(b, 4, 3, z, "stripped_spruce_log");
            if (z >= 2) setCell(b, 4, 0, z, "spruce_fence");
        }
        // Porch front hanging chains + lanterns
        setCell(b, -2, 2, 5, "lantern[hanging=true]");
        setCell(b, 2, 2, 5, "lantern[hanging=true]");

        // Pitched deepslate-tile roof (y = 4..7) with overhanging eaves (x = -5..5, z = -6..6)
        for (int z = -6; z <= 6; z++) {
            setCell(b, -5, 4, z, "deepslate_tile_stairs[facing=east,half=bottom]");
            setCell(b, 5, 4, z, "deepslate_tile_stairs[facing=west,half=bottom]");
            setCell(b, -4, 4, z, "deepslate_tiles");
            setCell(b, 4, 4, z, "deepslate_tiles");
            setCell(b, -3, 5, z, "deepslate_tile_stairs[facing=east,half=bottom]");
            setCell(b, 3, 5, z, "deepslate_tile_stairs[facing=west,half=bottom]");
            setCell(b, -2, 5, z, "deepslate_tiles");
            setCell(b, 2, 5, z, "deepslate_tiles");
            setCell(b, -1, 6, z, "deepslate_tile_stairs[facing=east,half=bottom]");
            setCell(b, 1, 6, z, "deepslate_tile_stairs[facing=west,half=bottom]");
            setCell(b, 0, 6, z, "deepslate_tiles");
            setCell(b, 0, 7, z, "deepslate_tile_slab[type=bottom]");

            // Fill front (z=5), divider (z=0), and back (z=-5) gables
            if (z == -5 || z == 0 || z == 5) {
                for (int x = -3; x <= 3; x++) setCell(b, x, 4, z, (x == 0) ? "stripped_spruce_log" : "dark_oak_planks");
                for (int x = -1; x <= 1; x++) setCell(b, x, 5, z, (x == 0) ? "stripped_spruce_log" : "dark_oak_planks");
            }
        }
        // Front gable peak lantern
        setCell(b, 0, 5, 6, "iron_bars");
        setCell(b, 0, 4, 6, "lantern[hanging=true]");

        // Twin Lava Forge Hearth & Tall Smoking Stone Chimney on West Porch (x = -4..-2, z = 1..4, fireproof)
        for (int z = 1; z <= 4; z++) {
            for (int y = 0; y <= 4; y++) {
                setCell(b, -4, y, z, (y + z) % 2 == 0 ? "deepslate_bricks" : "stone_bricks");
            }
        }
        setCell(b, -3, -1, 2, "magma_block");
        setCell(b, -3, -1, 3, "magma_block");
        setCell(b, -3, 0, 2, "lava");
        setCell(b, -3, 0, 3, "lava");
        setCell(b, -3, 0, 1, "deepslate_bricks");
        setCell(b, -3, 1, 1, "deepslate_bricks");
        setCell(b, -3, 2, 1, "deepslate_bricks");
        setCell(b, -3, 0, 4, "deepslate_bricks");
        setCell(b, -3, 1, 4, "deepslate_bricks");
        setCell(b, -3, 2, 4, "deepslate_bricks");
        // Iron bars safety grate in front of twin lava hearth
        setCell(b, -2, 0, 2, "iron_bars");
        setCell(b, -2, 0, 3, "iron_bars");
        // Stone hood over hearth
        setCell(b, -3, 2, 2, "deepslate_brick_stairs[facing=west,half=top]");
        setCell(b, -3, 2, 3, "deepslate_brick_stairs[facing=west,half=top]");
        setCell(b, -3, 3, 2, "deepslate_bricks");
        setCell(b, -3, 3, 3, "deepslate_bricks");
        setCell(b, -3, 4, 2, "deepslate_bricks");
        setCell(b, -3, 4, 3, "deepslate_bricks");

        // Tall Chimney rising through roof to y = 9 with hay_block + signal campfire smoke!
        for (int y = 4; y <= 8; y++) {
            setCell(b, -4, y, 2, y % 2 == 0 ? "stone_bricks" : "cobblestone");
            setCell(b, -4, y, 3, y % 2 == 0 ? "deepslate_bricks" : "stone_bricks");
        }
        setCell(b, -4, 7, 2, "hay_block");
        setCell(b, -4, 8, 2, "campfire[facing=east,lit=true,signal_fire=true,waterlogged=false]");
        setCell(b, -4, 9, 2, "deepslate_brick_wall");
        setCell(b, -4, 9, 3, "stone_brick_wall");
        setCell(b, -5, 8, 2, "spruce_trapdoor[facing=west,half=top,open=true]");
        setCell(b, -3, 8, 2, "spruce_trapdoor[facing=east,half=top,open=true]");
        setCell(b, -4, 8, 1, "spruce_trapdoor[facing=north,half=top,open=true]");

        // Open-air Smithing Porch Workstations & Ore/Coal Piles
        setCell(b, 0, 0, 3, "anvil[facing=north]");
        setCell(b, -1, 0, 3, "water_cauldron[level=3]");
        setCell(b, 0, 5, 3, "iron_bars");
        setCell(b, 0, 4, 3, "iron_bars");
        setCell(b, 0, 3, 3, "lantern[hanging=true]");
        setCell(b, 3, 0, 2, "blast_furnace[facing=west]");
        setCell(b, 3, 0, 3, "blast_furnace[facing=west]");
        setCell(b, 3, 0, 4, "grindstone[face=floor,facing=west]");
        setCell(b, 2, 0, 4, "smithing_table");
        setCell(b, -3, 0, 5, "coal_block");
        setCell(b, -3, 1, 5, "coal_block");
        setCell(b, -2, 0, 5, "raw_iron_block");
        setCell(b, 3, 0, 1, "barrel[facing=up,open=false]");
        setCell(b, 3, 1, 1, "barrel[facing=up,open=false]");

        // Cozy Indoor Smith's Workshop Room (z = -4..-1)
        setCell(b, -3, 0, -2, "crafting_table");
        setCell(b, -3, 0, -3, "furnace[facing=east]");
        setCell(b, -3, 0, -4, "blast_furnace[facing=east]");
        setCell(b, 3, 0, -4, "barrel[facing=up,open=false]");
        setCell(b, 3, 1, -4, "barrel[facing=up,open=false]");
        setCell(b, 3, 0, -3, "barrel[facing=up,open=false]");
        setCell(b, 3, 0, -2, "raw_iron_block");
        setCell(b, -1, 0, -4, "barrel[facing=up,open=false]");
        setCell(b, 1, 0, -4, "barrel[facing=up,open=false]");
        setCell(b, -1, 1, -4, "lantern[hanging=false]");
        setCell(b, 1, 1, -4, "lantern[hanging=false]");
        // Master Smith Loot Chest
        setCell(b, 0, 0, -4, "chest[facing=south,type=single,waterlogged=false]");
        // Workshop rug, guild banners & hanging chandelier
        for (int rx = -1; rx <= 1; rx++) {
            setCell(b, rx, 0, -2, "red_carpet");
            setCell(b, rx, 0, -3, "brown_carpet");
        }
        setCell(b, -2, 2, -4, "red_wall_banner[facing=south]");
        setCell(b, 2, 2, -4, "red_wall_banner[facing=south]");
        setCell(b, 0, 5, -2, "iron_bars");
        setCell(b, 0, 4, -2, "iron_bars");
        setCell(b, 0, 3, -2, "lantern[hanging=true]");

        return b;
    }

    // -------------------------------------------------------------------------
    // Lush Oasis (all 4 variants from OasisTemplate)
    // -------------------------------------------------------------------------

    public boolean buildOasis(Location center) {
        return buildOasis(center, random.nextInt(Math.max(1, OasisTemplate.variantCount())), false);
    }

    public boolean buildOasis(Location center, boolean force) {
        return buildOasis(center, random.nextInt(Math.max(1, OasisTemplate.variantCount())), force);
    }

    public boolean buildOasis(Location center, int variant, boolean force) {
        World w = center.getWorld();
        if (w == null || (!force && tooCloseToLandmark(center))) return false;
        int v = Math.floorMod(variant, Math.max(1, OasisTemplate.variantCount()));
        Map<CaravanseraiLayout.Cell, String> layout = OasisTemplate.blocks(v);

        Material foundationPrimary;
        Material foundationSecondary;
        int chestDx;
        int chestDz;
        String chestFacing;
        switch (v) {
            case 1 -> {
                foundationPrimary = Material.STONE_BRICKS;
                foundationSecondary = Material.MOSSY_STONE_BRICKS;
                chestDx = 5;
                chestDz = 5;
                chestFacing = "west";
            }
            case 2 -> {
                foundationPrimary = Material.STONE_BRICKS;
                foundationSecondary = Material.MOSSY_STONE_BRICKS;
                chestDx = -6;
                chestDz = 5;
                chestFacing = "east";
            }
            case 3 -> {
                foundationPrimary = Material.CALCITE;
                foundationSecondary = Material.TUFF;
                chestDx = 2;
                chestDz = 5;
                chestFacing = "south";
            }
            default -> {
                foundationPrimary = Material.SANDSTONE;
                foundationSecondary = Material.SAND;
                chestDx = -2;
                chestDz = 5;
                chestFacing = "south";
            }
        }

        if (!placeGroundLayout(center, OasisTemplate.RADIUS, OasisTemplate.RADIUS,
                OasisTemplate.LOW, OasisTemplate.HIGH, layout,
                foundationPrimary, foundationSecondary, force)) return false;

        int x = center.getBlockX(), y = center.getBlockY(), z = center.getBlockZ();
        Block chestBlock = w.getBlockAt(x + chestDx, y, z + chestDz);
        chestBlock.setBlockData(safeBlockData("chest[facing=" + chestFacing + ",type=single,waterlogged=false]"), false);
        // Always ensure space directly above chest is clear so it opens cleanly and has no lantern/pot on top
        w.getBlockAt(x + chestDx, y + 1, z + chestDz).setType(Material.AIR, false);
        if (chestBlock.getState() instanceof Chest chest) {
            fillThemedLootChest(chest, "oasis");
        }

        oasisLocations.add(new WorldPoint(w.getName(), x, y, z));
        saveLocations("oases", oasisLocations);
        return true;
    }

    private static void setCell(Map<CaravanseraiLayout.Cell, String> b, int x, int y, int z, String block) {
        b.put(new CaravanseraiLayout.Cell(x, y, z), block);
    }

    // -------------------------------------------------------------------------
    // 2-Tier Survival-Balanced Themed Loot Chests
    // -------------------------------------------------------------------------

    private int scaleLootAmount(int base, double multiplier) {
        return Math.max(1, (int) Math.round(base * multiplier));
    }

    private void fillThemedLootChest(Chest chest, String theme) {
        Inventory inv = chest.getInventory();
        inv.clear();
        List<ItemStack> loot = new ArrayList<>();

        double lootMult = Math.max(0.25, Math.min(3.0, plugin.getConfig().getDouble("structures.loot-multiplier", 1.0)));
        boolean isRareTier = "forge".equals(theme) || "shrine".equals(theme) || "observatory".equals(theme);

        // Themed custom Kolbidjon v3 items
        String[] customPool = switch (theme) {
            case "caravanserai" -> new String[]{
                    "halal_shawarma", "sacred_plov", "dates", "traveler_coat",
                    "swim_trunks", "traveler_water", "prayer_mat", "misk"
            };
            case "chapel" -> new String[]{
                    "easter_kulich", "christian_cross", "christian_bible", "church_banner", "zamzam"
            };
            case "shrine" -> new String[]{
                    "tasbih", "misk", "zamzam", "dates", "ancient_compass"
            };
            case "oasis" -> new String[]{
                    "traveler_water", "dates", "halal_shawarma", "swim_trunks", "ancient_compass"
            };
            case "observatory" -> new String[]{
                    "star_tome", "ancient_compass", "starfall_sigil", "shadow_seal", "riddle_scroll"
            };
            case "forge" -> new String[]{
                    "traveler_coat", "ancient_compass"
            };
            default -> new String[]{"ancient_compass", "dates"};
        };

        KolbidjonItemsModule itemsMod = plugin.getItemsModule();
        if (itemsMod != null) {
            if ("forge".equals(theme)) {
                // Rare Tier: always 1 custom item, 60% chance for a 2nd; iblis_dagger is 10% rare drop
                List<String> shuffled = new ArrayList<>(List.of(customPool));
                Collections.shuffle(shuffled, random);
                ItemStack first = itemsMod.createByModelId(shuffled.get(0));
                if (first != null) loot.add(first);
                if (random.nextInt(100) < 10) {
                    ItemStack dagger = itemsMod.createByModelId("iblis_dagger");
                    if (dagger != null) loot.add(dagger);
                } else if (shuffled.size() > 1 && random.nextInt(100) < 60) {
                    ItemStack second = itemsMod.createByModelId(shuffled.get(1));
                    if (second != null) loot.add(second);
                }
                loot.add(createEnchantedForgeGear());
            } else {
                List<String> shuffled = new ArrayList<>(List.of(customPool));
                Collections.shuffle(shuffled, random);
                int secondChance = isRareTier ? 60 : 35;
                int count = 1 + (random.nextInt(100) < secondChance ? 1 : 0);
                for (int i = 0; i < Math.min(count, shuffled.size()); i++) {
                    ItemStack custom = itemsMod.createByModelId(shuffled.get(i));
                    if (custom != null) loot.add(custom);
                }
            }
        }

        if (isRareTier) {
            // Tier 2 — Rare (forge, shrine, observatory)
            loot.add(new ItemStack(Material.EMERALD, scaleLootAmount(6 + random.nextInt(9), lootMult)));
            if (random.nextInt(100) < 60) {
                loot.add(new ItemStack(Material.DIAMOND, 1 + random.nextInt(2)));
            }
            if (random.nextInt(100) < 50) {
                loot.add(new ItemStack(Material.GOLDEN_APPLE, 1));
            }
            if (random.nextInt(100) < 55) {
                loot.add(createHighTierEnchantedBook());
            }
            if (random.nextInt(100) < 35) {
                loot.add(random.nextBoolean()
                        ? new ItemStack(Material.NAME_TAG, 1)
                        : new ItemStack(SMITHING_TEMPLATES[random.nextInt(SMITHING_TEMPLATES.length)], 1));
            }
            if ("observatory".equals(theme) && random.nextInt(100) < 50) {
                loot.add(new ItemStack(Material.SPYGLASS, 1));
            }
            // Rare Jackpot: 5% chance for 1 Netherite Scrap in Observatory / Forge
            if (("observatory".equals(theme) || "forge".equals(theme)) && random.nextInt(100) < 5) {
                loot.add(new ItemStack(Material.NETHERITE_SCRAP, 1));
            }
        } else {
            // Tier 1 — Wayfarer (oasis, caravanserai, chapel)
            loot.add(new ItemStack(Material.EMERALD, scaleLootAmount(3 + random.nextInt(6), lootMult)));
            if (random.nextInt(100) < 25) {
                loot.add(new ItemStack(Material.DIAMOND, 1));
            }
            if (random.nextInt(100) < 35) {
                loot.add(new ItemStack(Material.GOLDEN_APPLE, 1));
            }
            if (random.nextInt(100) < 30) {
                loot.add(createModerateEnchantedBook());
            }
            if (random.nextInt(100) < 30) {
                loot.add(random.nextBoolean()
                        ? new ItemStack(Material.NAME_TAG, 1)
                        : new ItemStack(SMITHING_TEMPLATES[random.nextInt(SMITHING_TEMPLATES.length)], 1));
            }
        }

        // Thematic bonus supplies (gently scaled by loot-multiplier)
        switch (theme) {
            case "observatory" -> {
                loot.add(new ItemStack(Material.AMETHYST_SHARD, scaleLootAmount(3 + random.nextInt(4), lootMult)));
                loot.add(new ItemStack(Material.EXPERIENCE_BOTTLE, scaleLootAmount(3 + random.nextInt(4), lootMult)));
            }
            case "forge" -> {
                loot.add(new ItemStack(Material.IRON_INGOT, scaleLootAmount(4 + random.nextInt(5), lootMult)));
                loot.add(new ItemStack(Material.GOLD_INGOT, scaleLootAmount(2 + random.nextInt(4), lootMult)));
            }
            case "caravanserai", "oasis" -> {
                loot.add(new ItemStack(random.nextBoolean() ? Material.GOLD_INGOT : Material.IRON_INGOT,
                        scaleLootAmount(3 + random.nextInt(4), lootMult)));
                loot.add(new ItemStack(Material.EXPERIENCE_BOTTLE, scaleLootAmount(2 + random.nextInt(3), lootMult)));
            }
            case "chapel" -> {
                loot.add(new ItemStack(Material.GOLD_INGOT, scaleLootAmount(3 + random.nextInt(4), lootMult)));
                loot.add(new ItemStack(Material.EXPERIENCE_BOTTLE, scaleLootAmount(2 + random.nextInt(3), lootMult)));
            }
            case "shrine" -> {
                loot.add(new ItemStack(Material.CRYING_OBSIDIAN, scaleLootAmount(2 + random.nextInt(3), lootMult)));
                loot.add(new ItemStack(Material.GOLD_INGOT, scaleLootAmount(2 + random.nextInt(3), lootMult)));
            }
            default -> {}
        }

        // Scatter items across random slots in the 27-slot chest
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < inv.getSize(); i++) slots.add(i);
        Collections.shuffle(slots, random);
        for (int i = 0; i < Math.min(loot.size(), slots.size()); i++) {
            inv.setItem(slots.get(i), loot.get(i));
        }
    }

    private ItemStack createModerateEnchantedBook() {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        if (book.getItemMeta() instanceof EnchantmentStorageMeta meta) {
            int roll = random.nextInt(6);
            switch (roll) {
                case 0 -> meta.addStoredEnchant(Enchantment.UNBREAKING, 2, true);
                case 1 -> meta.addStoredEnchant(Enchantment.EFFICIENCY, 3, true);
                case 2 -> meta.addStoredEnchant(Enchantment.PROTECTION, 2 + random.nextInt(2), true);
                case 3 -> meta.addStoredEnchant(Enchantment.SHARPNESS, 2 + random.nextInt(2), true);
                case 4 -> meta.addStoredEnchant(Enchantment.FORTUNE, 2, true);
                default -> meta.addStoredEnchant(Enchantment.LOOTING, 2, true);
            }
            book.setItemMeta(meta);
        }
        return book;
    }

    private ItemStack createHighTierEnchantedBook() {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        if (book.getItemMeta() instanceof EnchantmentStorageMeta meta) {
            int roll = random.nextInt(6);
            switch (roll) {
                case 0 -> meta.addStoredEnchant(Enchantment.MENDING, 1, true);
                case 1 -> meta.addStoredEnchant(Enchantment.FORTUNE, 3, true);
                case 2 -> meta.addStoredEnchant(Enchantment.EFFICIENCY, 4, true);
                case 3 -> meta.addStoredEnchant(Enchantment.UNBREAKING, 3, true);
                case 4 -> meta.addStoredEnchant(Enchantment.PROTECTION, 4, true);
                default -> meta.addStoredEnchant(Enchantment.LOOTING, 3, true);
            }
            book.setItemMeta(meta);
        }
        return book;
    }

    private ItemStack createEnchantedForgeGear() {
        boolean diamond = random.nextInt(100) < 20;
        int type = random.nextInt(3);
        Material mat = switch (type) {
            case 0 -> diamond ? Material.DIAMOND_SWORD : Material.IRON_SWORD;
            case 1 -> diamond ? Material.DIAMOND_PICKAXE : Material.IRON_PICKAXE;
            default -> diamond ? Material.DIAMOND_CHESTPLATE : Material.IRON_CHESTPLATE;
        };
        ItemStack gear = new ItemStack(mat);
        ItemMeta meta = gear.getItemMeta();
        if (meta != null) {
            if (type == 0) {
                meta.addEnchant(Enchantment.SHARPNESS, diamond ? 2 : 3, true);
                meta.addEnchant(Enchantment.UNBREAKING, 2 + random.nextInt(2), true);
            } else if (type == 1) {
                meta.addEnchant(Enchantment.EFFICIENCY, 3 + random.nextInt(2), true);
                meta.addEnchant(Enchantment.UNBREAKING, 2 + random.nextInt(2), true);
            } else {
                meta.addEnchant(Enchantment.PROTECTION, diamond ? 2 : 3, true);
                meta.addEnchant(Enchantment.UNBREAKING, 2 + random.nextInt(2), true);
            }
            gear.setItemMeta(meta);
        }
        return gear;
    }

    // -------------------------------------------------------------------------
    // Epic First-Discovery Celebration
    // -------------------------------------------------------------------------

    private void checkLandmarkDiscoveries() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            World w = player.getWorld();
            if (w.getEnvironment() != World.Environment.NORMAL) continue;
            Location loc = player.getLocation();
            checkDiscoveryList(player, loc, tentLocations, "caravanserai", "§eКараван-сарай Колбиджона");
            checkDiscoveryList(player, loc, chapelLocations, "chapel", "§bЧасовня Отца Серафима");
            checkDiscoveryList(player, loc, shrineLocations, "shrine", "§4Руины Отступника");
            checkDiscoveryList(player, loc, observatoryLocations, "observatory", "§dДревняя Обсерватория");
            checkDiscoveryList(player, loc, forgeLocations, "forge", "§6Кузница Странников");
            checkDiscoveryList(player, loc, oasisLocations, "oasis", "§aЦветущий Оазис");
        }
    }

    private void checkDiscoveryList(Player player, Location loc, List<WorldPoint> list, String typeKey, String displayName) {
        String worldName = loc.getWorld().getName();
        for (WorldPoint point : list) {
            if (!point.world().equals(worldName)) continue;
            if (point.distanceSquared(loc.getX(), loc.getY(), loc.getZ()) <= 18.0 * 18.0) {
                String siteKey = typeKey + "_" + point.x() + "_" + point.z();
                String cfgPath = "discovered_landmarks." + player.getUniqueId() + "." + siteKey;
                if (plugin.getConfig().getBoolean(cfgPath, false)) return;

                plugin.getConfig().set(cfgPath, true);
                plugin.saveConfig();

                player.sendTitle("§6✦ Открытие ✦", displayName, 10, 60, 20);
                player.playSound(loc, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.05f);
                loc.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, loc.clone().add(0, 1.2, 0), 45, 0.8, 0.9, 0.8, 0.15);
                loc.getWorld().spawnParticle(Particle.END_ROD, loc.clone().add(0, 1.5, 0), 25, 0.7, 0.8, 0.7, 0.05);
                player.giveExp(150);
                player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 20 * 300, 0, true, true));
                player.sendMessage("§6✦ [Открытие] §fТы впервые открыл: " + displayName + " §7(+150 XP, Удача I на 5 мин)");
                return;
            }
        }
    }

    // -------------------------------------------------------------------------
    // Layout Placement & Solid Terrain Foundation Skirt
    // -------------------------------------------------------------------------

    private org.bukkit.block.data.BlockData safeBlockData(String blockKey) {
        try {
            return Bukkit.createBlockData("minecraft:" + blockKey);
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("StructureModule fallback for unknown block data 'minecraft:" + blockKey + "': " + ex.getMessage());
            return Material.AIR.createBlockData();
        }
    }

    private boolean tooCloseToLandmark(Location center) {
        return isTooCloseToAnyOther(center, 32);
    }

    private boolean placeGroundLayout(Location center, int rx, int rz, int low, int high,
                                      Map<CaravanseraiLayout.Cell, String> layout,
                                      Material foundationPrimary, Material foundationSecondary,
                                      boolean force) {
        World w = center.getWorld();
        if (w == null || w.getEnvironment() != World.Environment.NORMAL) return false;
        int bx = center.getBlockX(), by = center.getBlockY(), bz = center.getBlockZ();
        if (by + low < w.getMinHeight() + 1 || by + high >= w.getMaxHeight()) return false;

        for (int x = -rx; x <= rx; x++) {
            for (int z = -rz; z <= rz; z++) {
                if (!w.isChunkLoaded((bx + x) >> 4, (bz + z) >> 4)) return false;
                if (!force) {
                    int ground = findNaturalGroundY(w, bx + x, bz + z);
                    if (ground < by - 4 || ground > by + 2) return false;
                }
            }
        }

        var palette = new HashMap<String, org.bukkit.block.data.BlockData>();
        // Track the lowest non-air Y for each (x, z) column to build the foundation skirt cleanly
        var lowestSolidY = new HashMap<Long, Integer>();

        for (var entry : layout.entrySet()) {
            var c = entry.getKey();
            if (!force && !naturalForStructure(w.getBlockAt(bx + c.x(), by + c.y(), bz + c.z()), c.y())) {
                return false;
            }
            String blockKey = entry.getValue();
            palette.computeIfAbsent(blockKey, this::safeBlockData);
            if (!"air".equals(blockKey)) {
                long colKey = (((long) c.x()) << 32) ^ (c.z() & 0xffffffffL);
                lowestSolidY.merge(colKey, c.y(), Math::min);
            }
        }

        // Place structure blocks
        for (var entry : layout.entrySet()) {
            var c = entry.getKey();
            w.getBlockAt(bx + c.x(), by + c.y(), bz + c.z())
                    .setBlockData(palette.get(entry.getValue()), false);
        }

        // Build solid terrain foundation skirt (up to FOUNDATION_MAX_DEPTH blocks downward)
        for (var col : lowestSolidY.entrySet()) {
            int cx = (int) (col.getKey() >> 32);
            int cz = (int) (long) col.getKey();
            int minDy = col.getValue();
            if (minDy > 0) continue; // Only support base/floor columns, not overhanging eaves
            Block baseBlock = w.getBlockAt(bx + cx, by + minDy, bz + cz);
            if (!baseBlock.getType().isSolid() && !baseBlock.isLiquid()) continue;

            for (int depth = 1; depth <= FOUNDATION_MAX_DEPTH; depth++) {
                int yy = by + minDy - depth;
                if (yy <= w.getMinHeight()) break;
                Block below = w.getBlockAt(bx + cx, yy, bz + cz);
                Material t = below.getType();
                if (t.isSolid() && !below.isPassable() && !isFoliageOrSoft(t)) {
                    break;
                }
                Material fill = (depth <= 2) ? foundationPrimary
                        : ((cx + cz + depth) % 3 == 0 ? foundationSecondary : foundationPrimary);
                below.setType(fill, false);
            }
        }

        return true;
    }

    // -------------------------------------------------------------------------
    // Chapel & Apostate Listeners
    // -------------------------------------------------------------------------

    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChapelArtifact(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null
                || (block.getType() != Material.LECTERN && block.getType() != Material.BARREL)
                || !(block.getState() instanceof TileState tile)) return;
        String marker = tile.getPersistentDataContainer().get(chapelMarkerKey, PersistentDataType.STRING);
        if (marker == null || !marker.contains("|")) return;
        if (event.getHand() != EquipmentSlot.HAND) return;
        String prefix = marker.substring(0, marker.lastIndexOf('|') + 1);
        Player player = event.getPlayer();
        var data = player.getPersistentDataContainer();
        String current = data.getOrDefault(chapelProgressKey, PersistentDataType.STRING, "");
        if (marker.endsWith("|ledger")) {
            if (!current.startsWith(prefix)) data.set(chapelProgressKey, PersistentDataType.STRING, prefix + "0");
            player.sendMessage("§7[Серафим] §fЗаписки звонаря остались на кафедре. Порядок звона открывает архив.");
            return; // Normal lectern GUI shows the book.
        }
        if (!marker.endsWith("|archive")) return;
        event.setCancelled(true);
        if (CaravanseraiTrail.progress(current, prefix) != 3) {
            player.sendMessage("§7Архив закрыт. На замке три знака: окно, башня и ещё одно окно.");
            return;
        }
        plugin.getMysteryModule().recordDiscovery(player, "chapel_echo", "Эхо Серафима",
                plugin.menuIcon(Material.ECHO_SHARD, "§b§lЭхо Серафима", "§7Три колокола ответили друг другу."));
        if (plugin.getConfig().getBoolean("religion.chapel-temptation-enabled", true)
                && plugin.getReligionModule().getFaith(player) == ReligionModule.Faith.CHRISTIANITY) {
            player.sendMessage("§e[Серафим] §7Если услышишь под колоколом ещё один голос, не торопись отвечать. §f/prayer trial");
        }
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onChapelBell(org.bukkit.event.block.BellRingEvent event) {
        if (!(event.getEntity() instanceof Player player)
                || !(event.getBlock().getState() instanceof TileState tile)) return;
        String marker = tile.getPersistentDataContainer().get(chapelMarkerKey, PersistentDataType.STRING);
        if (marker == null) return;
        int split = marker.lastIndexOf('|');
        if (split <= 0) return;
        String prefix = marker.substring(0, split + 1);
        String action = marker.substring(split + 1);
        var data = player.getPersistentDataContainer();
        String current = data.getOrDefault(chapelProgressKey, PersistentDataType.STRING, "");
        if (!current.startsWith(prefix)) {
            player.sendMessage("§7[Колокола] §fСначала прочитай записки звонаря на кафедре.");
            return;
        }
        int step = CaravanseraiTrail.progress(current, prefix);
        if (step == 3) return;
        int next = ChapelLayout.advance(step, action);
        data.set(chapelProgressKey, PersistentDataType.STRING, prefix + next);
        if (next == 3) {
            player.sendMessage("§b[Эхо] §fПоследний звон отозвался в боковом архиве у алтаря.");
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
        } else if (next == 0) {
            player.sendMessage("§7[Колокола] §fЭхо оборвалось. Начни последовательность заново.");
        } else {
            player.sendActionBar("§b[Колокола] §fЭхо принято: " + next + "/3.");
        }
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.NORMAL, ignoreCancelled = true)
    public void onInteractApostate(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Entity entity = event.getRightClicked();
        if (!(entity instanceof LivingEntity living)) return;
        if (!living.getPersistentDataContainer().has(apostateNpcKey, PersistentDataType.BYTE)) return;

        event.setCancelled(true);
        Player player = event.getPlayer();
        if (plugin.isShaitanEnvoy(player)) {
            plugin.openShaitanShop(player);
            player.sendMessage("§7Подсказка: §cShift + ПКМ §7или напиши «Отступник, ...» для тайной беседы с ним.");
        } else {
            player.playSound(player.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 0.6f, 0.8f);
            player.getWorld().spawnParticle(Particle.SMOKE, living.getLocation().add(0, 1.2, 0), 20, 0.4, 0.5, 0.4, 0.03);
            player.sendMessage("§4[Отступник Иблиса] §cМоя Тёмная Лавка открыта лишь §4Посланникам Шайтана §c(Иман ≤ -20)! §7(Shift + ПКМ или «Отступник, ...» — заговорить)");
        }
    }

    // --- Wave 4: Observatory Star Altar & Forge Master Anvil ---

    private final Map<java.util.UUID, Long> observatoryAltarCooldown = new HashMap<>();
    private final Map<java.util.UUID, Long> forgeTemperCooldown = new HashMap<>();

    public static int calculateTemperedDamage(int currentDamage, int maxDurability) {
        if (maxDurability <= 0) return 0;
        int repair = Math.max(1, maxDurability / 2);
        return Math.max(0, currentDamage - repair);
    }

    private boolean isNearAnyPoint(Location loc, List<WorldPoint> points, double radius) {
        if (loc == null || loc.getWorld() == null || points == null) return false;
        String w = loc.getWorld().getName();
        double radSq = radius * radius;
        for (WorldPoint pt : points) {
            if (!w.equals(pt.world())) continue;
            double dx = pt.x() - loc.getX();
            double dz = pt.z() - loc.getZ();
            if (dx * dx + dz * dz <= radSq && Math.abs(pt.y() - loc.getY()) <= 16.0) {
                return true;
            }
        }
        return false;
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.NORMAL, ignoreCancelled = true)
    public void onObservatoryOrForgeInteract(org.bukkit.event.player.PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        Player player = event.getPlayer();
        Block block = event.getClickedBlock();
        Material bType = block.getType();

        // 1. Observatory Star Altar: Right-click Enchanting Table / Amethyst / Beacon with Amethyst Shard at night
        if ((bType == Material.ENCHANTING_TABLE || bType == Material.AMETHYST_BLOCK || bType == Material.BEACON)
                && player.getInventory().getItemInMainHand().getType() == Material.AMETHYST_SHARD
                && isNearAnyPoint(block.getLocation(), observatoryLocations, 12.0)) {
            event.setCancelled(true);
            long time = block.getWorld().getTime();
            if (time < 12500L || time > 23500L) {
                player.sendMessage("§5[Обсерватория] §7Звёздный алтарь откликается только ночью — приди после заката с осколком аметиста.");
                return;
            }
            long now = System.currentTimeMillis();
            long last = observatoryAltarCooldown.getOrDefault(player.getUniqueId(), 0L);
            if (now - last < 600_000L) {
                long sec = Math.max(1L, (600_000L - (now - last)) / 1000L);
                player.sendMessage("§5[Обсерватория] §7Звёзды отдыхают. Повторить ритуал можно через §f" + sec + " сек.");
                return;
            }
            observatoryAltarCooldown.put(player.getUniqueId(), now);
            ItemStack hand = player.getInventory().getItemInMainHand();
            hand.setAmount(hand.getAmount() - 1);
            player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.NIGHT_VISION, 20 * 180, 0, true, false));
            player.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.LUCK, 20 * 180, 0, true, false));
            player.getInventory().addItem(new ItemStack(Material.EMERALD, 3));
            player.giveExp(35);
            block.getWorld().spawnParticle(Particle.END_ROD, block.getLocation().add(0.5, 1.3, 0.5), 25, 0.5, 0.6, 0.5, 0.06);
            player.playSound(block.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.35f);
            player.sendMessage("§5§l[Звёздный алтарь] §fЗвёзды одарили тебя Ночным зрением, Удачей (3 мин) и §a+3 изумр.§f!");
            return;
        }

        // 2. Forge Master Anvil: Shift + Right-click Anvil in Forge with damageable gear + 4 emeralds
        if ((bType == Material.ANVIL || bType == Material.CHIPPED_ANVIL || bType == Material.DAMAGED_ANVIL)
                && player.isSneaking()
                && isNearAnyPoint(block.getLocation(), forgeLocations, 12.0)) {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand == null || hand.getType() == Material.AIR || !(hand.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable dmgMeta)) {
                return;
            }
            int maxDur = hand.getType().getMaxDurability();
            if (maxDur <= 0) return;

            event.setCancelled(true);
            long now = System.currentTimeMillis();
            long last = forgeTemperCooldown.getOrDefault(player.getUniqueId(), 0L);
            if (now - last < 300_000L) {
                long sec = Math.max(1L, (300_000L - (now - last)) / 1000L);
                player.sendMessage("§6[Кузница Мастера] §7Горн остывает. Следующая закалка через §f" + sec + " сек.");
                return;
            }
            if (!player.getInventory().contains(Material.EMERALD, 4)) {
                player.sendMessage("§6[Кузница Мастера] §7Для закалки предмета на наковальне нужно §e4 изумруда §7в инвентаре.");
                return;
            }
            player.getInventory().removeItem(new ItemStack(Material.EMERALD, 4));
            forgeTemperCooldown.put(player.getUniqueId(), now);

            dmgMeta.setDamage(calculateTemperedDamage(dmgMeta.getDamage(), maxDur));
            boolean addedUnbreaking = false;
            if (!hand.containsEnchantment(org.bukkit.enchantments.Enchantment.UNBREAKING)) {
                dmgMeta.addEnchant(org.bukkit.enchantments.Enchantment.UNBREAKING, 1, false);
                addedUnbreaking = true;
            }
            hand.setItemMeta(dmgMeta);
            block.getWorld().spawnParticle(Particle.LAVA, block.getLocation().add(0.5, 1.0, 0.5), 14, 0.35, 0.25, 0.35, 0.05);
            player.playSound(block.getLocation(), Sound.BLOCK_ANVIL_USE, 0.9f, 1.15f);
            player.sendMessage("§6§l[Закалка Мастера] §fПредмет восстановлен на 50% прочности"
                    + (addedUnbreaking ? " и получил чары §bПрочность I§f!" : "!"));
        }
    }
}
