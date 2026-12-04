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
    private final NamespacedKey chapelMarkerKey;
    private final NamespacedKey chapelProgressKey;
    private final NamespacedKey shrineMarkerKey;
    private final NamespacedKey shrineClueKey;
    private final List<WorldPoint> shrineLocations = new ArrayList<>();
    private final List<WorldPoint> tentLocations = new ArrayList<>();
    private final List<WorldPoint> chapelLocations = new ArrayList<>();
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
                    if (buildApostateShrine(center)) return;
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
                }
            }
        }
    }

    public boolean buildApostateShrine(Location center) {
        World w = center.getWorld();
        if (w == null || tooCloseToLandmark(center)
                || !placeGroundLayout(center, ShrineLayout.RADIUS, ShrineLayout.RADIUS,
                        ShrineLayout.LOW, ShrineLayout.HIGH, ShrineLayout.blocks())) return false;
        int x = center.getBlockX(), y = center.getBlockY(), z = center.getBlockZ();
        String site = w.getUID() + ":" + x + ":" + y + ":" + z;
        markLandmark(w, x, y, z, ShrineLayout.LEDGER, shrineMarkerKey, site, "ledger", "Пепельная запись",
                "У каждой сделки две стороны. Слева от разбитого окна запечатай реликвию. Справа можешь забрать её. Выбор записывается один раз.");
        markLandmark(w, x, y, z, ShrineLayout.SEAL, shrineMarkerKey, site, "seal", null, null);
        markLandmark(w, x, y, z, ShrineLayout.TAKE, shrineMarkerKey, site, "take", null, null);

        var cache = ShrineLayout.MARKET_CHEST;
        if (w.getBlockAt(x + cache.x(), y + cache.y(), z + cache.z()).getState() instanceof Chest chest) {
            chest.getInventory().addItem(new ItemStack(Material.COPPER_INGOT, 6 + random.nextInt(6)),
                    new ItemStack(Material.BONE, 4), new ItemStack(Material.COAL, 5));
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
            tentLocations.add(new WorldPoint(w.getName(), bx, by, bz));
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
        markLandmark(world, x, y, z, cell, caravanMarkerKey, site, marker, "Путевой журнал",
                "Сначала напоили верблюдов. Затем разгрузили пряности. К сумеркам пересчитали фонари.");
    }

    private void markLandmark(World world, int x, int y, int z, CaravanseraiLayout.Cell cell,
                              NamespacedKey markerKey, String site, String marker, String title, String page) {
        Block block = world.getBlockAt(x + cell.x(), y + cell.y(), z + cell.z());
        if (block.getState() instanceof TileState tile) {
            tile.getPersistentDataContainer().set(markerKey, PersistentDataType.STRING, site + "|" + marker);
            if (title != null && page != null && tile instanceof org.bukkit.block.Lectern lectern) {
                ItemStack journal = new ItemStack(Material.WRITTEN_BOOK);
                if (journal.getItemMeta() instanceof org.bukkit.inventory.meta.BookMeta meta) {
                    meta.setTitle(title);
                    meta.setAuthor(markerKey.equals(chapelMarkerKey) ? "Отец Серафим" : markerKey.equals(shrineMarkerKey) ? "Отступник" : "Колбиджон");
                    meta.addPage(page);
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

    public boolean buildPriestChapel(Location center) {
        World world = center.getWorld();
        if (world == null || tooCloseToLandmark(center)
                || !placeGroundLayout(center, ChapelLayout.WIDTH_RADIUS, ChapelLayout.DEPTH_RADIUS,
                        ChapelLayout.LOW, ChapelLayout.HIGH, ChapelLayout.blocks())) return false;
        int x = center.getBlockX(), y = center.getBlockY(), z = center.getBlockZ();
        String site = world.getUID() + ":" + x + ":" + y + ":" + z;
        markLandmark(world, x, y, z, ChapelLayout.LEDGER, chapelMarkerKey, site, "ledger",
                "Записки звонаря", "Сначала позови синие сумерки. Затем разбуди башню. Последним ответит тёплое окно.");
        markLandmark(world, x, y, z, ChapelLayout.ARCHIVE, chapelMarkerKey, site, "archive", null, null);
        markLandmark(world, x, y, z, ChapelLayout.WEST_BELL, chapelMarkerKey, site, "west", null, null);
        markLandmark(world, x, y, z, ChapelLayout.TOWER_BELL, chapelMarkerKey, site, "tower", null, null);
        markLandmark(world, x, y, z, ChapelLayout.EAST_BELL, chapelMarkerKey, site, "east", null, null);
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
                        CouncilLayout.LOW, CouncilLayout.HIGH, CouncilLayout.blocks());
    }

    private boolean tooCloseToLandmark(Location center) {
        return isTooClose(center, tentLocations, 32) || isTooClose(center, shrineLocations, 32)
                || isTooClose(center, chapelLocations, 32);
    }

    private boolean placeGroundLayout(Location center, int rx, int rz, int low, int high,
                                      java.util.Map<CaravanseraiLayout.Cell, String> layout) {
        World w = center.getWorld();
        if (w == null || w.getEnvironment() != World.Environment.NORMAL) return false;
        int bx = center.getBlockX(), by = center.getBlockY(), bz = center.getBlockZ();
        if (by + low < w.getMinHeight() || by + high >= w.getMaxHeight()) return false;
        for (int x = -rx; x <= rx; x++) for (int z = -rz; z <= rz; z++) {
            if (!w.isChunkLoaded((bx + x) >> 4, (bz + z) >> 4)) return false;
            int ground = findNaturalGroundY(w, bx + x, bz + z);
            if (ground < by - 2 || ground > by) return false;
        }
        var palette = new java.util.HashMap<String, org.bukkit.block.data.BlockData>();
        for (var entry : layout.entrySet()) {
            var c = entry.getKey();
            if (!naturalForCaravanserai(w.getBlockAt(bx + c.x(), by + c.y(), bz + c.z()), c.y())) return false;
            palette.computeIfAbsent(entry.getValue(), key -> Bukkit.createBlockData("minecraft:" + key));
        }
        for (var entry : layout.entrySet()) {
            var c = entry.getKey();
            w.getBlockAt(bx + c.x(), by + c.y(), bz + c.z()).setBlockData(palette.get(entry.getValue()), false);
        }
        return true;
    }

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
}
