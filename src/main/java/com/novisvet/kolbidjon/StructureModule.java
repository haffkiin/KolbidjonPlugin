package com.novisvet.kolbidjon;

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
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class StructureModule implements Listener {

    private final KolbidjonPlugin plugin;
    private final NamespacedKey apostateNpcKey;
    private final NamespacedKey caravanMarkerKey;
    private final NamespacedKey caravanProgressKey;
    private final List<Location> shrineLocations = new ArrayList<>();
    private final List<Location> tentLocations = new ArrayList<>();
    private final List<Location> chapelLocations = new ArrayList<>();
    private final Random random = new Random();

    public StructureModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        caravanMarkerKey = new NamespacedKey(plugin, "caravan_marker");
        caravanProgressKey = new NamespacedKey(plugin, "caravan_progress");
        this.apostateNpcKey = new NamespacedKey(plugin, "apostate_npc");
        loadLocations("shrines", shrineLocations);
        loadLocations("tents", tentLocations);
        loadLocations("chapels", chapelLocations);
    }

    public NamespacedKey getApostateNpcKey() {
        return apostateNpcKey;
    }

    public boolean isApostate(Entity e) {
        return e != null && e.getPersistentDataContainer().has(apostateNpcKey, PersistentDataType.BYTE);
    }

    private void loadLocations(String key, List<Location> target) {
        target.clear();
        for (String s : plugin.getConfig().getStringList(key)) {
            String[] p = s.split(",");
            if (p.length == 4) {
                World w = Bukkit.getWorld(p[0]);
                if (w != null) {
                    try {
                        target.add(new Location(w, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3])));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
    }

    private void saveLocations(String key, List<Location> list) {
        List<String> raw = new ArrayList<>();
        for (Location loc : list) {
            if (loc.getWorld() != null) {
                raw.add(loc.getWorld().getName() + "," + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ());
            }
        }
        plugin.getConfig().set(key, raw);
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

    private Location findNearest(Location from, List<Location> list) {
        if (from == null || from.getWorld() == null) return null;
        Location best = null;
        double bestDist = Double.MAX_VALUE;
        for (Location l : list) {
            if (l.getWorld() != null && l.getWorld().equals(from.getWorld())) {
                double d = l.distanceSquared(from);
                if (d < bestDist) {
                    bestDist = d;
                    best = l;
                }
            }
        }
        return best;
    }

    private boolean isTooClose(Location loc, List<Location> list, double minDist) {
        for (Location l : list) {
            if (l.getWorld() != null && l.getWorld().equals(loc.getWorld()) && l.distanceSquared(loc) < minDist * minDist) {
                return true;
            }
        }
        return false;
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
            String name = t.name();
            if (name.endsWith("_LEAVES") || name.endsWith("_LOG") || name.endsWith("_WOOD")
                    || name.endsWith("_SAPLING") || name.endsWith("_STEM") || name.endsWith("_HYPHAE")
                    || t == Material.SHORT_GRASS || t == Material.TALL_GRASS
                    || t == Material.SEAGRASS || t == Material.TALL_SEAGRASS
                    || name.contains("FERN") || name.contains("FLOWER") || name.contains("VINE")
                    || name.contains("MUSHROOM") || name.contains("BUSH") || name.contains("BAMBOO")
                    || name.contains("CACTUS") || name.contains("LITTER")
                    || t == Material.SNOW || t == Material.DANDELION || t == Material.POPPY
                    || t == Material.AZALEA || t == Material.FLOWERING_AZALEA
                    || t == Material.MOSS_CARPET || t == Material.DEAD_BUSH || t == Material.SUGAR_CANE
                    || t == Material.MANGROVE_ROOTS || t == Material.MUDDY_MANGROVE_ROOTS) {
                continue;
            }
            if (t.isSolid()) {
                return y;
            }
        }
        return -1;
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
        if (Math.hypot(cx - spawn.getX(), cz - spawn.getZ()) < 160) return;

        // 1 in 95 new chunks: Apostate Dark Shrine
        if (random.nextInt(95) == 0) {
            int y = findNaturalGroundY(w, cx, cz);
            if (y >= 60 && y <= 120) {
                Location center = new Location(w, cx, y + 1, cz);
                if (!isTooClose(center, shrineLocations, 320) && !isTooClose(center, tentLocations, 120)) {
                    buildApostateShrine(center);
                    shrineLocations.add(center);
                    saveLocations("shrines", shrineLocations);
                    return;
                }
            }
        }

        // 1 in 110 new chunks: Kolbidjon Eastern Tent
        if (random.nextInt(110) == 0) {
            int y = findNaturalGroundY(w, cx, cz);
            if (y >= 60 && y <= 115) {
                Location center = new Location(w, cx, y + 1, cz);
                if (!isTooClose(center, tentLocations, 350) && !isTooClose(center, shrineLocations, 120) && !isTooClose(center, chapelLocations, 120)) {
                    if (buildKolbidjonTent(center)) return;
                }
            }
        }

        // 1 in 115 new chunks: Father Seraphim Northern Chapel
        if (random.nextInt(115) == 0) {
            int y = findNaturalGroundY(w, cx, cz);
            if (y >= 60 && y <= 120) {
                Location center = new Location(w, cx, y + 1, cz);
                if (!isTooClose(center, chapelLocations, 340) && !isTooClose(center, shrineLocations, 120) && !isTooClose(center, tentLocations, 120)) {
                    buildPriestChapel(center);
                    chapelLocations.add(center);
                    saveLocations("chapels", chapelLocations);
                }
            }
        }
    }

    public void buildApostateShrine(Location center) {
        World w = center.getWorld();
        if (w == null) return;
        int bx = center.getBlockX(), by = center.getBlockY(), bz = center.getBlockZ();

        // 9x9 dark stone platform with crying obsidian accents
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (Math.abs(dx) == 4 && Math.abs(dz) == 4) continue;
                for (int dy = -5; dy <= -2; dy++) {
                    Block base = w.getBlockAt(bx + dx, by + dy, bz + dz);
                    if (dy == -2 || base.isPassable() || base.isLiquid()) {
                        base.setType(Material.BLACKSTONE);
                    }
                }
                Material floorMat = (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) ? Material.RED_NETHER_BRICKS
                        : ((Math.abs(dx) + Math.abs(dz)) % 3 == 0 ? Material.CRYING_OBSIDIAN : Material.POLISHED_BLACKSTONE_BRICKS);
                w.getBlockAt(bx + dx, by - 1, bz + dz).setType(floorMat);
                for (int y = 0; y <= 8; y++) {
                    w.getBlockAt(bx + dx, by + y, bz + dz).setType(Material.AIR);
                }
            }
        }

        // 4 Corner Pillars with Soul Lanterns
        int[][] corners = {{-3, -3}, {3, -3}, {-3, 3}, {3, 3}};
        for (int[] c : corners) {
            int px = bx + c[0], pz = bz + c[1];
            w.getBlockAt(px, by, pz).setType(Material.POLISHED_BLACKSTONE_BRICKS);
            w.getBlockAt(px, by + 1, pz).setType(Material.BLACKSTONE_WALL);
            w.getBlockAt(px, by + 2, pz).setType(Material.BLACKSTONE_WALL);
            w.getBlockAt(px, by + 3, pz).setType(Material.POLISHED_BLACKSTONE_BRICKS);
            w.getBlockAt(px, by + 4, pz).setType(Material.SOUL_LANTERN);
        }

        // Dark roof arch frame
        for (int dx = -3; dx <= 3; dx++) {
            w.getBlockAt(bx + dx, by + 3, bz - 3).setType(Material.NETHER_BRICK_FENCE);
            w.getBlockAt(bx + dx, by + 3, bz + 3).setType(Material.NETHER_BRICK_FENCE);
        }
        for (int dz = -3; dz <= 3; dz++) {
            w.getBlockAt(bx - 3, by + 3, bz + dz).setType(Material.NETHER_BRICK_FENCE);
            w.getBlockAt(bx + 3, by + 3, bz + dz).setType(Material.NETHER_BRICK_FENCE);
        }

        // Central Altar & Abyss Chest
        w.getBlockAt(bx, by, bz).setType(Material.CHISELED_POLISHED_BLACKSTONE);
        w.getBlockAt(bx, by + 1, bz).setType(Material.SOUL_CAMPFIRE);
        setLitCandle(w.getBlockAt(bx - 1, by, bz), Material.RED_CANDLE);
        setLitCandle(w.getBlockAt(bx + 1, by, bz), Material.RED_CANDLE);

        Block chestBlock = w.getBlockAt(bx, by, bz - 2);
        chestBlock.setType(Material.CHEST);
        if (chestBlock.getState() instanceof Chest chest) {
            chest.getInventory().addItem(
                    new ItemStack(Material.COPPER_INGOT, 6 + random.nextInt(6)),
                    new ItemStack(Material.BONE, 4),
                    new ItemStack(Material.COAL, 5)
            );
        }

        // Spawn Apostate Teacher NPC
        Location npcLoc = new Location(w, bx + 0.5, by, bz + 1.5);
        Villager apostate = (Villager) w.spawnEntity(npcLoc, EntityType.VILLAGER);
        apostate.setCustomName("§4§lОтступник Иблиса §8(Тёмная Лавка)");
        apostate.setCustomNameVisible(true);
        apostate.setProfession(Villager.Profession.NITWIT);
        apostate.setVillagerLevel(5);
        apostate.setVillagerExperience(1);
        apostate.setInvulnerable(true);
        apostate.setRemoveWhenFarAway(false);
        apostate.getPersistentDataContainer().set(apostateNpcKey, PersistentDataType.BYTE, (byte) 1);
    }

    public boolean buildKolbidjonTent(Location center) {
        World w = center.getWorld();
        if (w == null || w.getEnvironment() != World.Environment.NORMAL) return false;
        int bx = center.getBlockX(), by = center.getBlockY(), bz = center.getBlockZ();
        if (by + CaravanseraiLayout.LOW < w.getMinHeight()
                || by + CaravanseraiLayout.HIGH >= w.getMaxHeight()) return false;
        if (!isTooClose(center, tentLocations, 32)
                && !isTooClose(center, shrineLocations, 32)
                && !isTooClose(center, chapelLocations, 32)) {
            // Validate the entire footprint before touching a single block.
            for (int x = -CaravanseraiLayout.RADIUS; x <= CaravanseraiLayout.RADIUS; x++) {
                for (int z = -CaravanseraiLayout.RADIUS; z <= CaravanseraiLayout.RADIUS; z++) {
                    if (!w.isChunkLoaded((bx + x) >> 4, (bz + z) >> 4)) return false;
                    int ground = findNaturalGroundY(w, bx + x, bz + z);
                    if (ground < by - 2 || ground > by) return false;
                }
            }

            var layout = CaravanseraiLayout.blocks();
            var palette = new java.util.HashMap<String, org.bukkit.block.data.BlockData>();
            for (var entry : layout.entrySet()) {
                var cell = entry.getKey();
                Block block = w.getBlockAt(bx + cell.x(), by + cell.y(), bz + cell.z());
                if (!naturalForCaravanserai(block, cell.y())) return false;
                palette.computeIfAbsent(entry.getValue(), key -> Bukkit.createBlockData("minecraft:" + key));
            }

            for (var entry : layout.entrySet()) {
                var cell = entry.getKey();
                w.getBlockAt(bx + cell.x(), by + cell.y(), bz + cell.z())
                        .setBlockData(palette.get(entry.getValue()), false);
            }
            String site = w.getUID() + ":" + bx + ":" + by + ":" + bz;
            markCaravanserai(w, bx, by, bz, CaravanseraiLayout.LEDGER, site, "ledger");
            markCaravanserai(w, bx, by, bz, CaravanseraiLayout.WELL, site, "well");
            markCaravanserai(w, bx, by, bz, CaravanseraiLayout.SPICE, site, "spice");
            markCaravanserai(w, bx, by, bz, CaravanseraiLayout.LAMP, site, "lamp");
            markCaravanserai(w, bx, by, bz, CaravanseraiLayout.ARCHIVE, site, "archive");
            var npc = CaravanseraiLayout.MERCHANT;
            Villager merchant = plugin.spawnKolbidjonAt(new Location(w, bx + npc.x() + 0.5, by + npc.y(), bz + npc.z() + 0.5));
            if (merchant != null) merchant.setAI(false);
            tentLocations.add(new Location(w, bx, by, bz));
            saveLocations("tents", tentLocations);
            return true;
        }
        return false;
    }

    private static boolean naturalForCaravanserai(Block block, int dy) {
        Material type = block.getType();
        if (type.isAir()) return true;
        if (block.isLiquid()) return false;
        return switch (type) {
            case SHORT_GRASS, TALL_GRASS, FERN, LARGE_FERN, DEAD_BUSH, SNOW -> true;
            case SAND, RED_SAND, SANDSTONE, RED_SANDSTONE, GRASS_BLOCK, DIRT, COARSE_DIRT,
                    PODZOL, ROOTED_DIRT, STONE, ANDESITE, GRANITE, DIORITE, GRAVEL, CLAY, TERRACOTTA -> dy <= 0;
            default -> false;
        };
    }

    private void markCaravanserai(World world, int x, int y, int z, CaravanseraiLayout.Cell cell,
                                  String site, String marker) {
        Block block = world.getBlockAt(x + cell.x(), y + cell.y(), z + cell.z());
        if (block.getState() instanceof TileState tile) {
            tile.getPersistentDataContainer().set(caravanMarkerKey, PersistentDataType.STRING, site + "|" + marker);
            if (tile instanceof org.bukkit.block.Lectern lectern) {
                ItemStack journal = new ItemStack(Material.WRITTEN_BOOK);
                if (journal.getItemMeta() instanceof org.bukkit.inventory.meta.BookMeta meta) {
                    meta.setTitle("Путевой журнал");
                    meta.setAuthor("Колбиджон");
                    meta.addPage("Сначала напоили верблюдов. Затем разгрузили пряности. К сумеркам пересчитали фонари.");
                    journal.setItemMeta(meta);
                }
                lectern.getSnapshotInventory().setItem(0, journal);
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

    public void buildPriestChapel(Location center) {
        World w = center.getWorld();
        if (w == null) return;
        int bx = center.getBlockX(), by = center.getBlockY(), bz = center.getBlockZ();

        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -5; dy <= -2; dy++) {
                    Block base = w.getBlockAt(bx + dx, by + dy, bz + dz);
                    if (dy == -2 || base.isPassable() || base.isLiquid()) {
                        base.setType(Material.COBBLESTONE);
                    }
                }
                w.getBlockAt(bx + dx, by - 1, bz + dz).setType((Math.abs(dx) + Math.abs(dz)) % 2 == 0 ? Material.STONE_BRICKS : Material.MOSSY_STONE_BRICKS);
                for (int y = 0; y <= 8; y++) {
                    w.getBlockAt(bx + dx, by + y, bz + dz).setType(Material.AIR);
                }
            }
        }
        int[][] corners = {{-3, -3}, {3, -3}, {-3, 3}, {3, 3}};
        for (int[] c : corners) {
            for (int y = 0; y < 4; y++) {
                w.getBlockAt(bx + c[0], by + y, bz + c[1]).setType(Material.STONE_BRICKS);
            }
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean inner = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
                int roofY = inner ? by + 5 : by + 4;
                w.getBlockAt(bx + dx, roofY, bz + dz).setType(Material.OAK_PLANKS);
            }
        }
        // Side walls with windows and a clear central aisle.
        for (int side : new int[]{-1, 1}) {
            for (int z = -2; z <= 2; z++) {
                w.getBlockAt(bx + side * 3, by, bz + z).setType(Material.STONE_BRICKS);
                Material pane = z == -1 ? Material.BLUE_STAINED_GLASS : Material.YELLOW_STAINED_GLASS;
                w.getBlockAt(bx + side * 3, by + 1, bz + z).setType(z % 2 == 0 ? Material.STONE_BRICKS : pane);
                w.getBlockAt(bx + side * 3, by + 2, bz + z).setType(z % 2 == 0 ? Material.STONE_BRICKS : pane);
                w.getBlockAt(bx + side * 3, by + 3, bz + z).setType(Material.STONE_BRICKS);
            }
            for (int z : new int[]{0, 2}) {
                w.getBlockAt(bx + side * 2, by, bz + z).setType(Material.SPRUCE_SLAB);
            }
        }
        for (int z = -1; z <= 3; z++) w.getBlockAt(bx, by, bz + z).setType(Material.RED_CARPET);
        for (int dx = -1; dx <= 1; dx++) w.getBlockAt(bx + dx, by - 1, bz - 2).setType(Material.POLISHED_ANDESITE);
        w.getBlockAt(bx, by, bz - 2).setType(Material.LECTERN);
        Block bellBlock = w.getBlockAt(bx, by + 4, bz);
        bellBlock.setType(Material.BELL);
        if (bellBlock.getBlockData() instanceof org.bukkit.block.data.type.Bell bellData) {
            bellData.setAttachment(org.bukkit.block.data.type.Bell.Attachment.CEILING);
            bellBlock.setBlockData(bellData);
        }
        setLitCandle(w.getBlockAt(bx - 1, by, bz - 2), Material.WHITE_CANDLE);
        setLitCandle(w.getBlockAt(bx + 1, by, bz - 2), Material.WHITE_CANDLE);
        Block bannerBlock = w.getBlockAt(bx, by, bz - 3);
        bannerBlock.setType(Material.WHITE_BANNER);
        if (plugin.getReligionModule() != null) {
            plugin.getReligionModule().addChurchLocation(bannerBlock.getLocation());
        }
        if (plugin.getNpcAiModule() != null) {
            plugin.getNpcAiModule().spawnPriestAt(new Location(w, bx + 0.5, by, bz + 0.5));
        }
    }

    private void setLitCandle(Block b, Material candleMat) {
        b.setType(candleMat);
        if (b.getBlockData() instanceof org.bukkit.block.data.type.Candle candle) {
            candle.setLit(true);
            b.setBlockData(candle);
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
}
