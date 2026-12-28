package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.EntityEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Snow;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Стражи города 2.0:
 * - Посты по координатам (в городе или до 3 чанков от границы)
 * - Автоматический патруль границ города по внешнему периметру чанков
 * - Личный запас железа (0..64 слитков, принимаются слитки и блоки ×9) + автопочинка (<75% HP)
 * - Личное меню стража (ПКМ по голему) + экран «Стража» в /city + команды /city guard
 */
public class CityGuardModule implements Listener {

    public static final int MAX_IRON_STOCK = 64;
    public static final int IRON_PER_BLOCK = 9;
    public static final double HEAL_PER_INGOT = 25.0;
    public static final double AUTO_REPAIR_THRESHOLD_RATIO = 0.75;
    public static final long AUTO_REPAIR_COOLDOWN_MS = 4_000L;
    public static final int MAX_POST_CHUNK_DISTANCE = 3;
    public static final int MAX_PATROL_WAYPOINTS = 32;
    public static final int MAX_WALKABLE_SNOW_LAYERS = 4;
    public static final double MELEE_ASSIST_MAX_HORIZ = 3.2;
    public static final double MELEE_ASSIST_MAX_VERT = 2.2;
    public static final long MELEE_ASSIST_COOLDOWN_MS = 1_100L;

    private static final double PEACETIME_AGGRO_RADIUS = 14.0;
    private static final double POST_RAID_AGGRO_RADIUS = 24.0;
    private static final double CITY_RAID_AGGRO_RADIUS = 120.0;
    private static final double POST_HOLD_TOLERANCE = 4.5;
    private static final double POST_MAX_CHASE_DIST = 26.0;
    private static final double PATROL_REACH_DIST = 4.2;
    private static final long PATROL_STUCK_ADVANCE_MS = 14_000L;

    public enum GuardMode {
        FREE("Свободный", "§7Свободно охраняет окрестности; при Штурме бежит на перехват"),
        POST("На посту", "§eДержит заданные координаты; при Штурме держит пост (агро 24 бл.)"),
        PATROL("Патруль границ", "§bОбходит внешние границы города; при Штурме бежит на перехват");

        private final String russianLabel;
        private final String shortDescription;

        GuardMode(String russianLabel, String shortDescription) {
            this.russianLabel = russianLabel;
            this.shortDescription = shortDescription;
        }

        public String getRussianLabel() {
            return russianLabel;
        }

        public String getShortDescription() {
            return shortDescription;
        }
    }

    public record PostCoord(String world, int x, int y, int z) {
        public Location toLocation() {
            World w = Bukkit.getWorld(world);
            if (w == null) return null;
            return new Location(w, x + 0.5, y, z + 0.5);
        }

        public String formatShort() {
            return x + ", " + y + ", " + z;
        }
    }

    public enum GuardMenuKind {
        LIST,
        DETAIL
    }

    public static final class GuardMenuHolder implements InventoryHolder {
        private final GuardMenuKind kind;
        private final String cityId;
        private final UUID guardId;
        private final Map<Integer, UUID> slotGuardIds = new HashMap<>();
        private Inventory inventory;

        public GuardMenuHolder(GuardMenuKind kind, String cityId, UUID guardId) {
            this.kind = kind;
            this.cityId = cityId;
            this.guardId = guardId;
        }

        public GuardMenuKind getKind() { return kind; }
        public String getCityId() { return cityId; }
        public UUID getGuardId() { return guardId; }
        public Map<Integer, UUID> getSlotGuardIds() { return slotGuardIds; }

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final class PatrolRuntime {
        int routeHash;
        int waypointIndex;
        long waypointSinceMs;
    }

    private record BorderEdge(long startVertex, long endVertex, int wx, int wz) {}

    private final KolbidjonPlugin plugin;
    private final SultanateModule sultanate;
    private final CityDistrictModule districts;

    private final NamespacedKey guardCityKey;
    private final NamespacedKey guardModeKey;
    private final NamespacedKey guardIronKey;
    private final NamespacedKey guardPostKey;
    private final NamespacedKey guardIndexKey;

    private final Map<UUID, Long> lastAutoRepairMs = new HashMap<>();
    private final Map<UUID, Long> lastGuardAttackMs = new HashMap<>();
    private final Map<UUID, PatrolRuntime> patrolRuntimes = new HashMap<>();
    private final Map<String, Integer> cachedCityRouteHash = new HashMap<>();
    private final Map<String, List<int[]>> cachedCityRoutes = new HashMap<>();

    private BukkitTask guardAiTask;
    private BukkitTask guardCombatTask;

    public CityGuardModule(KolbidjonPlugin plugin,
                           SultanateModule sultanate,
                           CityDistrictModule districts) {
        this.plugin = plugin;
        this.sultanate = sultanate;
        this.districts = districts;
        this.guardCityKey = new NamespacedKey(plugin, "city_guard_golem");
        this.guardModeKey = new NamespacedKey(plugin, "city_guard_mode");
        this.guardIronKey = new NamespacedKey(plugin, "city_guard_iron");
        this.guardPostKey = new NamespacedKey(plugin, "city_guard_post");
        this.guardIndexKey = new NamespacedKey(plugin, "city_guard_index");
    }

    public void start() {
        stop();
        // Tick every 30 ticks (1.5s) for lightweight AI, patrol, post hold & auto-repair
        guardAiTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAllGuards, 40L, 30L);
        // Lightweight 10-tick (0.5s) combat-assist loop so snow layers never break Iron Golem strikes
        guardCombatTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickGuardCombatAssist, 20L, 10L);
    }

    public void stop() {
        if (guardAiTask != null) {
            guardAiTask.cancel();
            guardAiTask = null;
        }
        if (guardCombatTask != null) {
            guardCombatTask.cancel();
            guardCombatTask = null;
        }
        lastAutoRepairMs.clear();
        lastGuardAttackMs.clear();
        patrolRuntimes.clear();
        cachedCityRouteHash.clear();
        cachedCityRoutes.clear();
    }

    // ==================== PURE TESTABLE HELPERS ====================

    public static GuardMode parseMode(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "free", "свободно", "свободный", "вольно" -> GuardMode.FREE;
            case "post", "пост", "точка", "координаты" -> GuardMode.POST;
            case "patrol", "патруль", "граница", "границы" -> GuardMode.PATROL;
            default -> null;
        };
    }

    public static int calculateIronToAdd(int currentStock, int maxStock, int offeredIngots) {
        int safeCurrent = Math.max(0, Math.min(maxStock, currentStock));
        if (offeredIngots <= 0 || maxStock <= 0) return 0;
        int space = maxStock - safeCurrent;
        return Math.min(space, offeredIngots);
    }

    public static int calculateBlocksToAdd(int currentStock, int maxStock, int offeredBlocks) {
        int safeCurrent = Math.max(0, Math.min(maxStock, currentStock));
        if (offeredBlocks <= 0 || maxStock <= 0) return 0;
        int space = maxStock - safeCurrent;
        int maxFitBlocks = space / IRON_PER_BLOCK;
        return Math.min(maxFitBlocks, offeredBlocks);
    }

    public static boolean shouldAutoRepair(double hp, double maxHp, int ironStock, long nowMs, long lastRepairMs) {
        if (hp <= 0.0 || maxHp <= 0.0 || ironStock <= 0) return false;
        if ((hp / maxHp) >= AUTO_REPAIR_THRESHOLD_RATIO) return false;
        return (nowMs - lastRepairMs) >= AUTO_REPAIR_COOLDOWN_MS;
    }

    public static double computeHealedHp(double currentHp, double maxHp, double healAmount) {
        if (maxHp <= 0.0) return 0.0;
        if (healAmount <= 0.0) return Math.max(0.0, Math.min(maxHp, currentHp));
        return Math.max(0.0, Math.min(maxHp, currentHp + healAmount));
    }

    public static boolean isWithinChunkDistance(int targetCx, int targetCz, Collection<int[]> cityChunks, int maxChunkDist) {
        if (cityChunks == null || cityChunks.isEmpty() || maxChunkDist < 0) return false;
        for (int[] chunk : cityChunks) {
            if (chunk == null || chunk.length < 2) continue;
            int dist = Math.max(Math.abs(targetCx - chunk[0]), Math.abs(targetCz - chunk[1]));
            if (dist <= maxChunkDist) {
                return true;
            }
        }
        return false;
    }

    public static double effectiveAggroRadius(GuardMode mode, boolean raidActive) {
        GuardMode safeMode = mode != null ? mode : GuardMode.FREE;
        if (!raidActive) {
            return PEACETIME_AGGRO_RADIUS;
        }
        return safeMode == GuardMode.POST ? POST_RAID_AGGRO_RADIUS : CITY_RAID_AGGRO_RADIUS;
    }

    public static boolean shouldInterceptCityRaid(GuardMode mode, boolean raidActive) {
        if (!raidActive) return false;
        GuardMode safeMode = mode != null ? mode : GuardMode.FREE;
        return safeMode != GuardMode.POST;
    }

    public static boolean isSnowPassableForGuard(Material mat, int snowLayers) {
        return mat == Material.SNOW && snowLayers >= 1 && snowLayers <= MAX_WALKABLE_SNOW_LAYERS;
    }

    public static boolean isFeetBlockWalkableForGuard(Material mat, boolean isPassable, boolean isLiquid, int snowLayers) {
        if (mat == null || isLiquid) return false;
        if (isPassable) return true;
        return isSnowPassableForGuard(mat, snowLayers);
    }

    public static double adjustYForSnowLayers(int blockY, Material feetMat, int snowLayers) {
        if (feetMat == Material.SNOW && snowLayers >= 2 && snowLayers <= MAX_WALKABLE_SNOW_LAYERS) {
            return blockY + (snowLayers - 1) * 0.125;
        }
        return blockY;
    }

    public static boolean isValidGuardCombatTargetData(boolean isHostileMonster, boolean isPlayer,
                                                       boolean isVillager, boolean isTamedPet,
                                                       boolean isIronGolem, boolean valid, boolean dead) {
        if (!valid || dead) return false;
        if (isPlayer || isVillager || isTamedPet || isIronGolem) return false;
        return isHostileMonster;
    }

    public static boolean canAssistGuardMeleeStrike(boolean validHostileTarget,
                                                    double horizDist, double vertDist,
                                                    boolean hasClearSightOrSnowOnly,
                                                    long nowMs, long lastAttackMs) {
        if (!validHostileTarget || !hasClearSightOrSnowOnly) return false;
        if (horizDist < 0.0 || horizDist > MELEE_ASSIST_MAX_HORIZ) return false;
        if (vertDist < 0.0 || vertDist > MELEE_ASSIST_MAX_VERT) return false;
        return (nowMs - lastAttackMs) >= MELEE_ASSIST_COOLDOWN_MS;
    }

    public static boolean shouldPausePatrolForCombat(boolean hasValidCombatTarget) {
        return hasValidCombatTarget;
    }

    public static boolean shouldNudgeGuardOverSnow(boolean hasValidCombatTarget,
                                                   double horizDist,
                                                   boolean pathfinderFailedOrStalled,
                                                   boolean inOrFacingWalkableSnow,
                                                   boolean onGround) {
        return hasValidCombatTarget
                && horizDist > 2.8
                && horizDist <= 28.0
                && pathfinderFailedOrStalled
                && inOrFacingWalkableSnow
                && onGround;
    }

    public static double computeGuardStrikeDamage(CityGovernance.CityType type) {
        double typeScale = CityGovernance.getGuardDamage(type != null ? type : CityGovernance.CityType.SULTANATE) / 4.5;
        return Math.round(14.0 * typeScale * 2.0) / 2.0;
    }

    public static String serializePost(String world, int x, int y, int z) {
        if (world == null || world.isBlank()) return "";
        return world + "," + x + "," + y + "," + z;
    }

    public static PostCoord parsePost(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String[] parts = raw.split(",");
        if (parts.length != 4) return null;
        try {
            String world = parts[0].trim();
            if (world.isEmpty()) return null;
            int x = Integer.parseInt(parts[1].trim());
            int y = Integer.parseInt(parts[2].trim());
            int z = Integer.parseInt(parts[3].trim());
            return new PostCoord(world, x, y, z);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static long packPair(int a, int b) {
        return (((long) a) << 32) | (b & 0xffffffffL);
    }

    /**
     * Строит замкнутый маршрут патруля по внешним границам чанков города (по часовой стрелке).
     * Каждый waypoint сдвинут на 2 блока внутрь чанка, чтобы страж шёл внутри периметра города.
     */
    public static List<int[]> buildBorderPatrolRoute(List<int[]> cityChunks) {
        if (cityChunks == null || cityChunks.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> owned = new HashSet<>(cityChunks.size() * 2);
        for (int[] c : cityChunks) {
            if (c != null && c.length >= 2) {
                owned.add(packPair(c[0], c[1]));
            }
        }
        if (owned.isEmpty()) return Collections.emptyList();

        List<BorderEdge> allEdges = new ArrayList<>();
        Map<Long, List<BorderEdge>> outgoing = new HashMap<>();

        for (int[] c : cityChunks) {
            if (c == null || c.length < 2) continue;
            int cx = c[0];
            int cz = c[1];
            // North edge: (cx, cz) -> (cx+1, cz)
            if (!owned.contains(packPair(cx, cz - 1))) {
                BorderEdge e = new BorderEdge(packPair(cx, cz), packPair(cx + 1, cz), cx * 16 + 8, cz * 16 + 2);
                allEdges.add(e);
                outgoing.computeIfAbsent(e.startVertex(), k -> new ArrayList<>()).add(e);
            }
            // East edge: (cx+1, cz) -> (cx+1, cz+1)
            if (!owned.contains(packPair(cx + 1, cz))) {
                BorderEdge e = new BorderEdge(packPair(cx + 1, cz), packPair(cx + 1, cz + 1), cx * 16 + 13, cz * 16 + 8);
                allEdges.add(e);
                outgoing.computeIfAbsent(e.startVertex(), k -> new ArrayList<>()).add(e);
            }
            // South edge: (cx+1, cz+1) -> (cx, cz+1)
            if (!owned.contains(packPair(cx, cz + 1))) {
                BorderEdge e = new BorderEdge(packPair(cx + 1, cz + 1), packPair(cx, cz + 1), cx * 16 + 8, cz * 16 + 13);
                allEdges.add(e);
                outgoing.computeIfAbsent(e.startVertex(), k -> new ArrayList<>()).add(e);
            }
            // West edge: (cx, cz+1) -> (cx, cz)
            if (!owned.contains(packPair(cx - 1, cz))) {
                BorderEdge e = new BorderEdge(packPair(cx, cz + 1), packPair(cx, cz), cx * 16 + 2, cz * 16 + 8);
                allEdges.add(e);
                outgoing.computeIfAbsent(e.startVertex(), k -> new ArrayList<>()).add(e);
            }
        }
        if (allEdges.isEmpty()) return Collections.emptyList();

        // Pick top-most, then left-most edge (guaranteed to lie on the outer perimeter!)
        BorderEdge start = allEdges.stream()
                .min(Comparator.comparingInt((BorderEdge e) -> e.wz()).thenComparingInt(BorderEdge::wx))
                .orElse(allEdges.get(0));

        List<int[]> ordered = new ArrayList<>();
        Set<BorderEdge> visited = new HashSet<>();
        BorderEdge current = start;
        int safety = allEdges.size() + 2;

        while (current != null && !visited.contains(current) && safety-- > 0) {
            visited.add(current);
            ordered.add(new int[]{current.wx(), current.wz()});
            List<BorderEdge> nextCandidates = outgoing.getOrDefault(current.endVertex(), Collections.emptyList());
            BorderEdge next = null;
            for (BorderEdge cand : nextCandidates) {
                if (!visited.contains(cand)) {
                    next = cand;
                    break;
                }
            }
            current = next;
        }

        if (ordered.size() > MAX_PATROL_WAYPOINTS) {
            List<int[]> sampled = new ArrayList<>(MAX_PATROL_WAYPOINTS);
            int n = ordered.size();
            for (int i = 0; i < MAX_PATROL_WAYPOINTS; i++) {
                int idx = (int) ((long) i * n / MAX_PATROL_WAYPOINTS);
                sampled.add(ordered.get(idx));
            }
            return sampled;
        }
        return ordered;
    }

    // ==================== COMMANDS ====================

    public boolean handleGuardCommand(Player player, String[] args) {
        String cityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (cityId == null) {
            player.sendMessage("§c[Стража] §fВы не состоите в городе.");
            return true;
        }

        // /city guard -> open City Guards GUI
        if (args.length <= 1) {
            openCityGuardsMenu(player, cityId);
            return true;
        }

        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "hire", "spawn", "нанять", "призвать" -> {
                hireGuard(player, cityId);
                return true;
            }
            case "list", "список" -> {
                sendGuardList(player, cityId);
                return true;
            }
            case "post", "пост" -> {
                return handlePostCommand(player, cityId, args);
            }
            case "patrol", "патруль" -> {
                return handleModeCommand(player, cityId, args, GuardMode.PATROL);
            }
            case "free", "свободно", "вольно" -> {
                return handleModeCommand(player, cityId, args, GuardMode.FREE);
            }
            case "help", "помощь" -> {
                sendGuardHelp(player);
                return true;
            }
            default -> {
                player.sendMessage("§c[Стража] §fНеизвестная подкоманда: §e" + args[1]);
                sendGuardHelp(player);
                return true;
            }
        }
    }

    private void sendGuardHelp(Player player) {
        player.sendMessage("§9§l=== Стража города ===");
        player.sendMessage("§e/city guard §7— открыть меню всех стражей города");
        player.sendMessage("§e/city guard hire §7— призвать нового железного стража");
        player.sendMessage("§e/city guard list §7— список стражей с номерами и координатами");
        player.sendMessage("§e/city guard post <#> [X Y Z] §7— поставить стража на пост (до 3 чанков от города)");
        player.sendMessage("§e/city guard patrol <#> §7— отправить стража на патруль границ города");
        player.sendMessage("§e/city guard free <#> §7— перевести стража в свободный режим");
        player.sendMessage("§7Подсказка: §fПКМ §7по голему — меню стража, §fShift+ПКМ §7слитком/блоком железа — загрузить в запас!");
    }

    private void sendGuardList(Player player, String cityId) {
        syncLoadedGuardsForCity(cityId);
        List<UUID> guards = getRegisteredGuardIdsSorted(cityId);
        int cap = districts.getCityGuardCap(cityId);
        player.sendMessage("§9§l=== Стража города " + sultanate.getCityDisplayName(cityId) + " §7(" + guards.size() + "/" + cap + ") ===");
        if (guards.isEmpty()) {
            player.sendMessage("§7Стражей пока нет. Призвать: §e/city guard hire §7или через §e/city§7.");
            return;
        }
        for (UUID gid : guards) {
            String base = guardPath(cityId, gid);
            int idx = plugin.getConfig().getInt(base + ".index", 1);
            GuardMode mode = readConfigMode(base);
            int iron = plugin.getConfig().getInt(base + ".iron", 0);
            int hp = (int) Math.round(plugin.getConfig().getDouble(base + ".hp", 100.0));
            int maxHp = (int) Math.round(plugin.getConfig().getDouble(base + ".max_hp", 100.0));
            int x = plugin.getConfig().getInt(base + ".x", 0);
            int y = plugin.getConfig().getInt(base + ".y", 64);
            int z = plugin.getConfig().getInt(base + ".z", 0);
            boolean loaded = findLoadedGuard(gid) != null;
            String postText = "";
            if (mode == GuardMode.POST) {
                PostCoord pc = parsePost(plugin.getConfig().getString(base + ".post", ""));
                if (pc != null) postText = " §8[Пост: " + pc.formatShort() + "]";
            }
            player.sendMessage("§9#" + idx + " §f" + mode.getRussianLabel()
                    + " §7| §c❤" + hp + "/" + maxHp
                    + " §7| §f⛏" + iron + "/" + MAX_IRON_STOCK
                    + " §7| §e" + x + ", " + y + ", " + z
                    + (loaded ? " §a●" : " §8○ выгружен")
                    + postText);
        }
    }

    private boolean handlePostCommand(Player player, String cityId, String[] args) {
        if (!canManageGuards(cityId, player)) {
            player.sendMessage("§c[Стража] §fНазначать посты могут только правитель, заместитель или Командир стражи (Ага).");
            return true;
        }
        if (args.length < 3) {
            player.sendMessage("§eИспользование: §f/city guard post <номер> [X Y Z]");
            return true;
        }
        UUID guardId = resolveGuardByIndexArg(cityId, args[2]);
        if (guardId == null) {
            player.sendMessage("§c[Стража] §fСтраж с номером §e" + args[2] + " §fне найден. См. §e/city guard list§f.");
            return true;
        }

        World world = player.getWorld();
        int px = player.getLocation().getBlockX();
        int py = player.getLocation().getBlockY();
        int pz = player.getLocation().getBlockZ();
        if (args.length >= 6) {
            try {
                px = Integer.parseInt(args[3]);
                py = Integer.parseInt(args[4]);
                pz = Integer.parseInt(args[5]);
            } catch (NumberFormatException ex) {
                player.sendMessage("§c[Стража] §fКоординаты должны быть целыми числами: §e/city guard post <#> X Y Z");
                return true;
            }
        }
        return assignGuardPost(player, cityId, guardId, world, px, py, pz);
    }

    private boolean handleModeCommand(Player player, String cityId, String[] args, GuardMode mode) {
        if (!canManageGuards(cityId, player)) {
            player.sendMessage("§c[Стража] §fМенять режим стражей могут только правитель, заместитель или Командир стражи (Ага).");
            return true;
        }
        if (args.length < 3) {
            player.sendMessage("§eИспользование: §f/city guard " + mode.name().toLowerCase(Locale.ROOT) + " <номер>");
            return true;
        }
        UUID guardId = resolveGuardByIndexArg(cityId, args[2]);
        if (guardId == null) {
            player.sendMessage("§c[Стража] §fСтраж с номером §e" + args[2] + " §fне найден. См. §e/city guard list§f.");
            return true;
        }
        setGuardMode(player, cityId, guardId, mode);
        return true;
    }

    // ==================== CORE GUARD OPERATIONS ====================

    public boolean canSupportGuards(String cityId, Player player) {
        if (cityId == null || player == null) return false;
        return sultanate.isCityMember(cityId, player.getUniqueId())
                || player.hasPermission("kolbidjon.city.admin")
                || player.hasPermission("kolbidjon.admin");
    }

    public boolean canManageGuards(String cityId, Player player) {
        if (cityId == null || player == null) return false;
        return sultanate.isCityManager(cityId, player.getUniqueId());
    }

    public int countCityGuards(String cityId) {
        if (cityId == null) return 0;
        syncLoadedGuardsForCity(cityId);
        return getRegisteredGuardIdsSorted(cityId).size();
    }

    public boolean hireGuard(Player player, String cityId) {
        if (!canManageGuards(cityId, player)) {
            player.sendMessage("§c[Стража] §fПризывать стражей могут только правитель, заместитель или Командир стражи.");
            return false;
        }

        Chunk chunk = player.getLocation().getChunk();
        String chunkOwner = sultanate.findCityAtChunk(chunk);
        if (!cityId.equals(chunkOwner)) {
            player.sendMessage("§c[Стража] §fВстаньте в чанк вашего города (лучше всего — в район «Крепость»).");
            return false;
        }

        int cap = districts.getCityGuardCap(cityId);
        int currentGuards = countCityGuards(cityId);
        if (currentGuards >= cap) {
            player.sendMessage("§c[Стража] §fДостигнут лимит стражей: §e" + currentGuards + "/" + cap + "§c.");
            player.sendMessage("§7Назначьте больше чанков крепостью (§e/city district fort§7), чтобы увеличить лимит.");
            return false;
        }

        int cost = districts.getGuardCost();
        if (cost > 0 && !sultanate.spendFromTreasuryOrInventory(player, cityId, cost)) {
            player.sendMessage("§c[Стража] §fНедостаточно изумрудов! Найм стража стоит §e" + cost + " изумр.");
            return false;
        }

        int nextIndex = allocateNextGuardIndex(cityId);
        CityGovernance.CityType type = sultanate.getCityType(cityId);
        Location spawnLoc = player.getLocation();
        IronGolem golem = (IronGolem) player.getWorld().spawnEntity(spawnLoc, EntityType.IRON_GOLEM);
        golem.setPlayerCreated(true);
        golem.setPersistent(true);
        golem.setRemoveWhenFarAway(false);

        PersistentDataContainer pdc = golem.getPersistentDataContainer();
        pdc.set(guardCityKey, PersistentDataType.STRING, cityId);
        pdc.set(guardModeKey, PersistentDataType.STRING, GuardMode.FREE.name());
        pdc.set(guardIronKey, PersistentDataType.INTEGER, 0);
        pdc.set(guardIndexKey, PersistentDataType.INTEGER, nextIndex);

        updateGuardNameplate(golem, cityId, nextIndex, GuardMode.FREE, 0);
        saveGuardSnapshot(cityId, golem, nextIndex, GuardMode.FREE, 0, null);
        plugin.saveConfig();

        player.playSound(spawnLoc, Sound.BLOCK_ANVIL_USE, 0.7f, 1.15f);
        player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, spawnLoc.clone().add(0, 1.4, 0), 18, 0.6, 0.6, 0.6, 0.05);
        player.sendMessage("§a[Стража] §f" + type.getGuardLabel() + " §e#" + nextIndex
                + " §fпризван на защиту города! (§e" + (currentGuards + 1) + "/" + cap + "§f, §7-" + cost + " изумр.§f)");
        player.sendMessage("§7Нажмите §eПКМ §7по стражу, чтобы поставить его на пост, отправить в патруль границ или загрузить железо.");

        String district = districts.getChunkDistrict(cityId, sultanate.getChunkKey(chunk));
        if (!CityDistrictModule.DISTRICT_FORT.equals(district)) {
            player.sendMessage("§7Совет: в районе «Крепость» (§e/city district fort§7) не спавнятся монстры и растёт лимит стражей.");
        }
        return true;
    }

    public boolean assignGuardPost(Player player, String cityId, UUID guardId, World world, int x, int y, int z) {
        if (world == null) return false;
        String cityWorld = getCityWorldName(cityId);
        if (cityWorld != null && !cityWorld.equals(world.getName())) {
            player.sendMessage("§c[Стража] §fПост должен находиться в том же мире, что и город (§e" + cityWorld + "§f).");
            return false;
        }
        List<int[]> cityChunks = getCityChunkCoords(cityId);
        int targetCx = x >> 4;
        int targetCz = z >> 4;
        if (!isWithinChunkDistance(targetCx, targetCz, cityChunks, MAX_POST_CHUNK_DISTANCE)) {
            player.sendMessage("§c[Стража] §fСлишком далеко от города! Пост можно ставить в городе или до §e"
                    + MAX_POST_CHUNK_DISTANCE + " чанков (~48 бл.) §fот его границы.");
            return false;
        }

        String serialized = serializePost(world.getName(), x, y, z);
        String base = guardPath(cityId, guardId);
        int idx = plugin.getConfig().getInt(base + ".index", 1);
        int iron = plugin.getConfig().getInt(base + ".iron", 0);

        plugin.getConfig().set(base + ".mode", GuardMode.POST.name());
        plugin.getConfig().set(base + ".post", serialized);

        IronGolem golem = findLoadedGuard(guardId);
        if (golem != null) {
            PersistentDataContainer pdc = golem.getPersistentDataContainer();
            pdc.set(guardModeKey, PersistentDataType.STRING, GuardMode.POST.name());
            pdc.set(guardPostKey, PersistentDataType.STRING, serialized);
            iron = getGuardIron(golem);
            updateGuardNameplate(golem, cityId, idx, GuardMode.POST, iron);
            golem.getPathfinder().moveTo(new Location(world, x + 0.5, y, z + 0.5), 1.1);
        }
        plugin.saveConfig();

        spawnPostParticles(player, new Location(world, x + 0.5, y, z + 0.5));
        player.playSound(player.getLocation(), Sound.ITEM_LODESTONE_COMPASS_LOCK, 0.8f, 1.1f);
        player.sendMessage("§a[Стража] §fСтраж §e#" + idx + " §fназначен на пост: §e" + x + ", " + y + ", " + z + "§f.");
        return true;
    }

    public void setGuardMode(Player player, String cityId, UUID guardId, GuardMode mode) {
        String base = guardPath(cityId, guardId);
        int idx = plugin.getConfig().getInt(base + ".index", 1);
        int iron = plugin.getConfig().getInt(base + ".iron", 0);

        plugin.getConfig().set(base + ".mode", mode.name());
        IronGolem golem = findLoadedGuard(guardId);
        if (golem != null) {
            golem.getPersistentDataContainer().set(guardModeKey, PersistentDataType.STRING, mode.name());
            iron = getGuardIron(golem);
            updateGuardNameplate(golem, cityId, idx, mode, iron);
        }
        patrolRuntimes.remove(guardId);
        plugin.saveConfig();

        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
        if (mode == GuardMode.PATROL) {
            List<int[]> route = getOrBuildCityPatrolRoute(cityId);
            player.sendMessage("§b[Стража] §fСтраж §e#" + idx + " §fотправлен в §bпатруль границ города §7(" + route.size() + " точек периметра).");
            if (golem != null) {
                spawnPatrolParticles(player, cityId);
            }
        } else {
            player.sendMessage("§a[Стража] §fСтраж §e#" + idx + " §fпереведён в режим: §f" + mode.getRussianLabel() + "§f.");
        }
    }

    public int loadIronFromPlayer(Player player, String cityId, UUID guardId, int maxIngots, boolean useBlocks) {
        String base = guardPath(cityId, guardId);
        IronGolem golem = findLoadedGuard(guardId);
        int current = golem != null ? getGuardIron(golem) : plugin.getConfig().getInt(base + ".iron", 0);
        if (current >= MAX_IRON_STOCK) {
            player.sendMessage("§e[Стража] §fЗапас железа уже полон (§a" + current + "/" + MAX_IRON_STOCK + "§f).");
            return 0;
        }

        int addedTotal = 0;
        if (useBlocks) {
            int haveBlocks = countMaterial(player, Material.IRON_BLOCK);
            int maxBlocksWanted = maxIngots / IRON_PER_BLOCK;
            int blocksToTake = calculateBlocksToAdd(current, MAX_IRON_STOCK, Math.min(haveBlocks, maxBlocksWanted));
            if (blocksToTake > 0) {
                removeMaterial(player, Material.IRON_BLOCK, blocksToTake);
                int ingots = blocksToTake * IRON_PER_BLOCK;
                current += ingots;
                addedTotal += ingots;
            }
        }

        int remainingWanted = Math.max(0, maxIngots - addedTotal);
        if (remainingWanted > 0 && current < MAX_IRON_STOCK) {
            int haveIngots = countMaterial(player, Material.IRON_INGOT);
            int ingotsToTake = calculateIronToAdd(current, MAX_IRON_STOCK, Math.min(haveIngots, remainingWanted));
            if (ingotsToTake > 0) {
                removeMaterial(player, Material.IRON_INGOT, ingotsToTake);
                current += ingotsToTake;
                addedTotal += ingotsToTake;
            }
        }

        if (addedTotal <= 0) {
            player.sendMessage("§c[Стража] §fНет подходящего железа в инвентаре (или не хватает места для целого блока ×9).");
            return 0;
        }

        setGuardIron(cityId, guardId, golem, current);
        player.playSound(player.getLocation(), Sound.ENTITY_IRON_GOLEM_REPAIR, 0.8f, 1.15f);
        if (golem != null) {
            golem.getWorld().spawnParticle(Particle.WAX_ON, golem.getLocation().add(0, 1.4, 0), 10, 0.4, 0.5, 0.4, 0.02);
        }
        player.sendMessage("§a[Стража] §fЗагружено §e+" + addedTotal + " §fслитк. железа! Запас: §a" + current + "/" + MAX_IRON_STOCK + "§f.");
        return addedTotal;
    }

    public boolean manualRepairGuard(Player player, String cityId, UUID guardId) {
        IronGolem golem = findLoadedGuard(guardId);
        if (golem == null || !golem.isValid() || golem.isDead()) {
            player.sendMessage("§c[Стража] §fСтраж сейчас в выгруженном чанке — подойдите ближе, чтобы починить его.");
            return false;
        }
        double maxHp = getMaxHp(golem);
        double curHp = golem.getHealth();
        if (curHp >= maxHp - 0.1) {
            player.sendMessage("§a[Стража] §fУ стража уже полное здоровье (§a" + (int) Math.round(curHp) + "/" + (int) Math.round(maxHp) + "❤§f).");
            return false;
        }

        int stock = getGuardIron(golem);
        boolean usedStock = false;
        if (stock > 0) {
            stock--;
            usedStock = true;
        } else if (countMaterial(player, Material.IRON_INGOT) > 0) {
            removeMaterial(player, Material.IRON_INGOT, 1);
        } else {
            player.sendMessage("§c[Стража] §fНет железа ни в запасе стража, ни у вас в инвентаре!");
            return false;
        }

        double nextHp = computeHealedHp(curHp, maxHp, HEAL_PER_INGOT);
        golem.setHealth(nextHp);
        setGuardIron(cityId, guardId, golem, stock);
        plugin.getConfig().set(guardPath(cityId, guardId) + ".hp", nextHp);
        plugin.saveConfig();

        golem.getWorld().playSound(golem.getLocation(), Sound.ENTITY_IRON_GOLEM_REPAIR, 1.0f, 1.05f);
        golem.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, golem.getLocation().add(0, 1.5, 0), 14, 0.5, 0.6, 0.5, 0.05);
        player.sendMessage("§a[Стража] §fСтраж починен! Здоровье: §c❤" + (int) Math.round(nextHp) + "/" + (int) Math.round(maxHp)
                + (usedStock ? " §7(из запаса: " + stock + "/" + MAX_IRON_STOCK + ")" : " §7(из инвентаря)"));
        return true;
    }

    public boolean dismissGuard(Player player, String cityId, UUID guardId) {
        if (!canManageGuards(cityId, player)) {
            player.sendMessage("§c[Стража] §fРаспускать стражей могут только правитель, заместитель или Командир стражи.");
            return false;
        }
        String base = guardPath(cityId, guardId);
        int idx = plugin.getConfig().getInt(base + ".index", 1);
        IronGolem golem = findLoadedGuard(guardId);
        int iron = golem != null ? getGuardIron(golem) : plugin.getConfig().getInt(base + ".iron", 0);

        if (golem != null && golem.isValid()) {
            golem.getWorld().spawnParticle(Particle.CLOUD, golem.getLocation().add(0, 1.2, 0), 16, 0.5, 0.6, 0.5, 0.03);
            golem.remove();
        }
        plugin.getConfig().set(base, null);
        plugin.saveConfig();
        patrolRuntimes.remove(guardId);
        lastAutoRepairMs.remove(guardId);
        lastGuardAttackMs.remove(guardId);

        if (iron > 0) {
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(new ItemStack(Material.IRON_INGOT, iron));
            for (ItemStack drop : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), drop);
            }
        }
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 0.9f);
        player.sendMessage("§e[Стража] §fСтраж §e#" + idx + " §fраспущен."
                + (iron > 0 ? " §7Возвращено железа: §f" + iron + " слитк." : ""));
        return true;
    }

    // ==================== INTERACTION & DEATH EVENTS ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerInteractGuard(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof IronGolem golem)) return;

        String cityId = golem.getPersistentDataContainer().get(guardCityKey, PersistentDataType.STRING);
        if (cityId == null || !sultanate.hasCity(cityId)) return;

        Player player = event.getPlayer();
        if (!canSupportGuards(cityId, player)) {
            event.setCancelled(true);
            player.sendActionBar("§c⚔ Это страж города " + sultanate.getCityDisplayName(cityId));
            return;
        }

        ensureRegistered(cityId, golem);
        ItemStack hand = player.getInventory().getItemInMainHand();
        Material handType = hand != null ? hand.getType() : Material.AIR;

        // Shift + Right-Click with Iron Ingot or Iron Block -> quick load into iron stock!
        if (player.isSneaking() && (handType == Material.IRON_INGOT || handType == Material.IRON_BLOCK)) {
            event.setCancelled(true);
            if (handType == Material.IRON_BLOCK) {
                loadIronFromPlayer(player, cityId, golem.getUniqueId(), IRON_PER_BLOCK, true);
            } else {
                loadIronFromPlayer(player, cityId, golem.getUniqueId(), 1, false);
            }
            return;
        }

        // Normal Right-Click with Iron Ingot when hurt -> instant manual heal without popping GUI
        if (!player.isSneaking() && handType == Material.IRON_INGOT && golem.getHealth() < getMaxHp(golem) - 0.1) {
            event.setCancelled(true);
            removeMaterial(player, Material.IRON_INGOT, 1);
            double maxHp = getMaxHp(golem);
            double nextHp = computeHealedHp(golem.getHealth(), maxHp, HEAL_PER_INGOT);
            golem.setHealth(nextHp);
            plugin.getConfig().set(guardPath(cityId, golem.getUniqueId()) + ".hp", nextHp);
            plugin.saveConfig();
            golem.getWorld().playSound(golem.getLocation(), Sound.ENTITY_IRON_GOLEM_REPAIR, 1.0f, 1.05f);
            golem.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, golem.getLocation().add(0, 1.5, 0), 12, 0.4, 0.5, 0.4, 0.05);
            player.sendActionBar("§a⚒ Страж починен: §c❤" + (int) Math.round(nextHp) + "/" + (int) Math.round(maxHp)
                    + " §7| Запас: §f" + getGuardIron(golem) + "/" + MAX_IRON_STOCK + " §8(Shift+ПКМ — загрузить в запас)");
            return;
        }

        // Otherwise open personal Guard GUI!
        event.setCancelled(true);
        openGuardDetailMenu(player, cityId, golem.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGuardVanillaAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof IronGolem golem)) return;
        if (!golem.getPersistentDataContainer().has(guardCityKey, PersistentDataType.STRING)) return;
        lastGuardAttackMs.put(golem.getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGuardDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof IronGolem golem)) return;
        String cityId = golem.getPersistentDataContainer().get(guardCityKey, PersistentDataType.STRING);
        if (cityId == null) return;

        UUID gid = golem.getUniqueId();
        int idx = golem.getPersistentDataContainer().getOrDefault(guardIndexKey, PersistentDataType.INTEGER,
                plugin.getConfig().getInt(guardPath(cityId, gid) + ".index", 1));
        int iron = getGuardIron(golem);

        if (iron > 0) {
            event.getDrops().add(new ItemStack(Material.IRON_INGOT, iron));
        }

        plugin.getConfig().set(guardPath(cityId, gid), null);
        plugin.saveConfig();
        patrolRuntimes.remove(gid);
        lastAutoRepairMs.remove(gid);
        lastGuardAttackMs.remove(gid);

        Location loc = golem.getLocation();
        String msg = "§c⚔ [Стража] §fСтраж §e#" + idx + " §fпал в бою! §7("
                + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ()
                + (iron > 0 ? ", выпало железа: " + iron : "") + ")";
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (sultanate.isCityMember(cityId, p.getUniqueId())) {
                p.sendMessage(msg);
            }
        }
    }

    // ==================== GUI MENUS ====================

    public void openCityGuardsMenu(Player player, String cityId) {
        syncLoadedGuardsForCity(cityId);
        List<UUID> guards = getRegisteredGuardIdsSorted(cityId);
        int cap = districts.getCityGuardCap(cityId);
        int cost = districts.getGuardCost();
        boolean isManager = canManageGuards(cityId, player);
        CityGovernance.CityType type = sultanate.getCityType(cityId);

        GuardMenuHolder holder = new GuardMenuHolder(GuardMenuKind.LIST, cityId, null);
        Inventory inv = Bukkit.createInventory(holder, 45, "§9§lСтража города §7(" + guards.size() + "/" + cap + ")");
        holder.setInventory(inv);
        fillBorder(inv, Material.GRAY_STAINED_GLASS_PANE);

        // Slot 4: Header summary
        inv.setItem(4, makeItem(
                Material.SHIELD,
                "§9§lГарнизон: " + type.getGuardLabel(),
                "§7Активных стражей: §e" + guards.size() + "/" + cap,
                "§7Лимит растёт от районов §9«Крепость»§7.",
                "",
                "§7• §fПКМ по голему §7— его личное меню",
                "§7• §fShift+ПКМ слитком/блоком §7— загрузить железо",
                "§7• Автопочинка срабатывает при §cHP < 75%"
        ));

        int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};
        for (int i = 0; i < guards.size() && i < slots.length; i++) {
            UUID gid = guards.get(i);
            String base = guardPath(cityId, gid);
            int idx = plugin.getConfig().getInt(base + ".index", i + 1);
            GuardMode mode = readConfigMode(base);
            int iron = plugin.getConfig().getInt(base + ".iron", 0);
            int hp = (int) Math.round(plugin.getConfig().getDouble(base + ".hp", 100.0));
            int maxHp = (int) Math.round(plugin.getConfig().getDouble(base + ".max_hp", 100.0));
            int x = plugin.getConfig().getInt(base + ".x", 0);
            int y = plugin.getConfig().getInt(base + ".y", 64);
            int z = plugin.getConfig().getInt(base + ".z", 0);
            boolean loaded = findLoadedGuard(gid) != null;

            Material icon = switch (mode) {
                case POST -> Material.LODESTONE;
                case PATROL -> Material.COMPASS;
                case FREE -> Material.IRON_CHESTPLATE;
            };

            List<String> lore = new ArrayList<>();
            lore.add("§7Режим: §f" + mode.getRussianLabel());
            lore.add("§7Здоровье: §c❤ " + hp + "/" + maxHp);
            lore.add("§7Запас железа: §f⛏ " + iron + "/" + MAX_IRON_STOCK + " слитк.");
            lore.add("§7Координаты: §e" + x + ", " + y + ", " + z);
            if (mode == GuardMode.POST) {
                PostCoord pc = parsePost(plugin.getConfig().getString(base + ".post", ""));
                if (pc != null) {
                    lore.add("§7Точка поста: §6" + pc.formatShort());
                }
            }
            lore.add("§7Статус: " + (loaded ? "§a● Активен (загружен)" : "§8○ Чанк выгружен"));
            lore.add("");
            lore.add("§e▶ Клик — открыть управление стражем");

            inv.setItem(slots[i], makeItem(icon, "§9§l⚔ Страж #" + idx + " §8[" + mode.getRussianLabel() + "]",
                    lore.toArray(new String[0])));
            holder.getSlotGuardIds().put(slots[i], gid);
        }

        // Slot 36: Back to /city
        inv.setItem(36, makeItem(
                Material.ARROW,
                "§7← Назад в меню города",
                "§7Вернуться на главный экран /city"
        ));

        // Slot 40: Hire new guard
        inv.setItem(40, makeItem(
                Material.IRON_BLOCK,
                "§a§l+ Призвать нового стража",
                "§7Призовёт Железного Стража рядом с вами.",
                "§7Цена: §e" + cost + " изумр. §8(из казны или инвентаря)",
                "§7Лимит: §f" + guards.size() + "/" + cap,
                "",
                isManager
                        ? (guards.size() < cap ? "§a▶ Клик — призвать стража" : "§cДостигнут лимит стражей")
                        : "§8Только руководство города"
        ));

        // Slot 44: Show city patrol border preview
        inv.setItem(44, makeItem(
                Material.ENDER_EYE,
                "§b§lПоказать маршрут патруля",
                "§7Подсветить частицами внешний периметр",
                "§7города, по которому ходят патрульные.",
                "",
                "§e▶ Клик — подсветить границы"
        ));

        player.openInventory(inv);
    }

    public void openGuardDetailMenu(Player player, String cityId, UUID guardId) {
        String base = guardPath(cityId, guardId);
        if (!plugin.getConfig().contains(base)) {
            openCityGuardsMenu(player, cityId);
            return;
        }
        IronGolem golem = findLoadedGuard(guardId);
        if (golem != null) {
            saveGuardSnapshot(cityId, golem,
                    plugin.getConfig().getInt(base + ".index", 1),
                    getGuardMode(golem),
                    getGuardIron(golem),
                    golem.getPersistentDataContainer().get(guardPostKey, PersistentDataType.STRING));
        }

        int idx = plugin.getConfig().getInt(base + ".index", 1);
        GuardMode mode = readConfigMode(base);
        int iron = plugin.getConfig().getInt(base + ".iron", 0);
        int hp = (int) Math.round(plugin.getConfig().getDouble(base + ".hp", 100.0));
        int maxHp = (int) Math.round(plugin.getConfig().getDouble(base + ".max_hp", 100.0));
        int x = plugin.getConfig().getInt(base + ".x", 0);
        int y = plugin.getConfig().getInt(base + ".y", 64);
        int z = plugin.getConfig().getInt(base + ".z", 0);
        PostCoord post = parsePost(plugin.getConfig().getString(base + ".post", ""));
        boolean loaded = golem != null;
        boolean isManager = canManageGuards(cityId, player);

        GuardMenuHolder holder = new GuardMenuHolder(GuardMenuKind.DETAIL, cityId, guardId);
        Inventory inv = Bukkit.createInventory(holder, 45, "§9§lСтраж #" + idx + " §8— Управление");
        holder.setInventory(inv);
        fillBorder(inv, Material.GRAY_STAINED_GLASS_PANE);

        // Slot 4: Status Card
        List<String> infoLore = new ArrayList<>();
        infoLore.add("§7Режим: §f" + mode.getRussianLabel());
        infoLore.add(mode.getShortDescription());
        infoLore.add("");
        infoLore.add("§7Здоровье: §c❤ " + hp + "/" + maxHp);
        infoLore.add("§7Запас железа: §f⛏ " + iron + "/" + MAX_IRON_STOCK + " слитк.");
        infoLore.add("§7Текущие координаты: §e" + x + ", " + y + ", " + z);
        if (post != null) {
            infoLore.add("§7Заданный пост: §6" + post.formatShort());
        }
        infoLore.add("§7Состояние: " + (loaded ? "§a● Активен" : "§8○ Чанк выгружен"));
        inv.setItem(4, makeItem(Material.IRON_CHESTPLATE, "§9§l⚔ Страж #" + idx, infoLore.toArray(new String[0])));

        // Row 2: Mode buttons (slots 11, 13, 15)
        inv.setItem(11, makeItem(
                Material.FEATHER,
                (mode == GuardMode.FREE ? "§a§l✔ " : "§f§l") + "Свободный режим",
                "§7Страж свободно охраняет окрестности.",
                "§7Во время Штурма срывается на перехват.",
                "",
                isManager ? "§e▶ Клик — включить" : "§8Только руководство города"
        ));

        inv.setItem(13, makeItem(
                Material.LODESTONE,
                (mode == GuardMode.POST ? "§a§l✔ " : "§6§l") + "Пост на моих координатах",
                "§7Поставит стража охранять точку:",
                "§e" + player.getLocation().getBlockX() + ", "
                        + player.getLocation().getBlockY() + ", "
                        + player.getLocation().getBlockZ(),
                "§7Допустимо: в городе или до §f3 чанков §7от границы.",
                "§7При Штурме держит пост (агро 24 бл.).",
                "§8Или командой: /city guard post " + idx + " X Y Z",
                "",
                isManager ? "§e▶ Клик — назначить пост здесь" : "§8Только руководство города"
        ));

        inv.setItem(15, makeItem(
                Material.COMPASS,
                (mode == GuardMode.PATROL ? "§a§l✔ " : "§b§l") + "Патруль границ города",
                "§7Страж будет обходить весь внешний",
                "§7периметр чанков города по кругу.",
                "§7При расширении города маршрут обновится.",
                "§7Во время Штурма срывается на перехват.",
                "",
                isManager ? "§e▶ Клик — отправить в патруль" : "§8Только руководство города"
        ));

        // Row 3: Iron loading & Repair (slots 20, 21, 22, 24)
        inv.setItem(20, makeItem(
                Material.IRON_INGOT,
                "§f§lЗагрузить +1 слиток",
                "§7Текущий запас: §a" + iron + "/" + MAX_IRON_STOCK,
                "§7Автопочинка: §e1 слиток = +25 HP §7при HP < 75%",
                "",
                "§a▶ Клик — положить 1 слиток"
        ));

        inv.setItem(21, makeItem(
                Material.IRON_BLOCK,
                "§f§lЗагрузить +1 блок (×9)",
                "§7Текущий запас: §a" + iron + "/" + MAX_IRON_STOCK,
                "§7Конвертирует 1 железный блок в 9 слитков.",
                "",
                "§a▶ Клик — положить 1 блок"
        ));

        inv.setItem(22, makeItem(
                Material.HOPPER,
                "§e§lЗагрузить всё железо",
                "§7Дозаполнит запас стража до §f64 слитков",
                "§7из ваших слитков и железных блоков.",
                "",
                "§a▶ Клик — заполнить запас"
        ));

        inv.setItem(24, makeItem(
                Material.ANVIL,
                "§a§lПочинить сейчас (+25 HP)",
                "§7Здоровье: §c❤ " + hp + "/" + maxHp,
                "§7Сначала тратит 1 слиток из запаса стража,",
                "§7если запас пуст — берёт 1 слиток из инвентаря.",
                "",
                "§a▶ Клик — починить"
        ));

        // Bottom row: Back (36), Highlight (40), Dismiss (44)
        inv.setItem(36, makeItem(
                Material.ARROW,
                "§7← К списку стражей",
                "§7Вернуться ко всем стражам города"
        ));

        inv.setItem(40, makeItem(
                Material.ENDER_EYE,
                "§b§lПоказать пост / маршрут",
                "§7Подсветить частицами точку поста или",
                "§7маршрут патруля границ.",
                "",
                "§e▶ Клик — подсветить"
        ));

        inv.setItem(44, makeItem(
                Material.BARRIER,
                "§c§lРаспустить стража",
                "§7Удаляет стража и возвращает весь",
                "§7оставшийся запас железа вам в инвентарь.",
                "",
                isManager ? "§c▶ Shift + Клик — подтвердить роспуск" : "§8Только руководство города"
        ));

        player.openInventory(inv);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onGuardMenuClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof GuardMenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR || clicked.getType().name().endsWith("STAINED_GLASS_PANE")) {
            return;
        }

        String cityId = holder.getCityId();
        if (!canSupportGuards(cityId, player)) {
            player.closeInventory();
            return;
        }

        int slot = event.getSlot();
        if (holder.getKind() == GuardMenuKind.LIST) {
            if (slot == 36) {
                if (plugin.getCityMenuModule() != null) {
                    plugin.getCityMenuModule().openMainMenu(player, cityId);
                } else {
                    player.closeInventory();
                }
                return;
            }
            if (slot == 40) {
                hireGuard(player, cityId);
                openCityGuardsMenu(player, cityId);
                return;
            }
            if (slot == 44) {
                player.closeInventory();
                spawnPatrolParticles(player, cityId);
                player.sendMessage("§b[Стража] §fПериметр патруля границ подсвечен частицами.");
                return;
            }
            UUID selected = holder.getSlotGuardIds().get(slot);
            if (selected != null) {
                openGuardDetailMenu(player, cityId, selected);
            }
            return;
        }

        // DETAIL menu
        UUID guardId = holder.getGuardId();
        if (guardId == null) {
            openCityGuardsMenu(player, cityId);
            return;
        }
        switch (slot) {
            case 11 -> {
                if (!canManageGuards(cityId, player)) {
                    player.sendMessage("§c[Стража] §fТолько руководство города может менять режим.");
                } else {
                    setGuardMode(player, cityId, guardId, GuardMode.FREE);
                }
                openGuardDetailMenu(player, cityId, guardId);
            }
            case 13 -> {
                if (!canManageGuards(cityId, player)) {
                    player.sendMessage("§c[Стража] §fТолько руководство города может задавать пост.");
                } else {
                    Location loc = player.getLocation();
                    assignGuardPost(player, cityId, guardId, loc.getWorld(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
                }
                openGuardDetailMenu(player, cityId, guardId);
            }
            case 15 -> {
                if (!canManageGuards(cityId, player)) {
                    player.sendMessage("§c[Стража] §fТолько руководство города может менять режим.");
                } else {
                    setGuardMode(player, cityId, guardId, GuardMode.PATROL);
                }
                openGuardDetailMenu(player, cityId, guardId);
            }
            case 20 -> {
                loadIronFromPlayer(player, cityId, guardId, 1, false);
                openGuardDetailMenu(player, cityId, guardId);
            }
            case 21 -> {
                loadIronFromPlayer(player, cityId, guardId, IRON_PER_BLOCK, true);
                openGuardDetailMenu(player, cityId, guardId);
            }
            case 22 -> {
                loadIronFromPlayer(player, cityId, guardId, MAX_IRON_STOCK, true);
                openGuardDetailMenu(player, cityId, guardId);
            }
            case 24 -> {
                manualRepairGuard(player, cityId, guardId);
                openGuardDetailMenu(player, cityId, guardId);
            }
            case 36 -> openCityGuardsMenu(player, cityId);
            case 40 -> {
                String base = guardPath(cityId, guardId);
                GuardMode m = readConfigMode(base);
                if (m == GuardMode.POST) {
                    PostCoord pc = parsePost(plugin.getConfig().getString(base + ".post", ""));
                    if (pc != null && pc.toLocation() != null) {
                        spawnPostParticles(player, pc.toLocation());
                        player.sendMessage("§6[Стража] §fТочка поста (§e" + pc.formatShort() + "§f) подсвечена частицами.");
                    }
                } else {
                    spawnPatrolParticles(player, cityId);
                    player.sendMessage("§b[Стража] §fМаршрут патруля границ подсвечен частицами.");
                }
                player.closeInventory();
            }
            case 44 -> {
                if (!canManageGuards(cityId, player)) {
                    player.sendMessage("§c[Стража] §fТолько руководство города может распускать стражей.");
                    return;
                }
                if (event.getClick() != ClickType.SHIFT_LEFT && event.getClick() != ClickType.SHIFT_RIGHT) {
                    player.sendMessage("§e[Стража] §fДля подтверждения роспуска нажмите §cShift + Клик§f.");
                    return;
                }
                dismissGuard(player, cityId, guardId);
                openCityGuardsMenu(player, cityId);
            }
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onGuardMenuDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof GuardMenuHolder) {
            event.setCancelled(true);
        }
    }

    // ==================== PERIODIC GUARD AI & AUTO-REPAIR ====================

    private void tickAllGuards() {
        long now = System.currentTimeMillis();
        boolean configDirty = false;

        for (World world : Bukkit.getWorlds()) {
            for (IronGolem golem : world.getEntitiesByClass(IronGolem.class)) {
                if (!golem.isValid() || golem.isDead()) continue;
                String cityId = golem.getPersistentDataContainer().get(guardCityKey, PersistentDataType.STRING);
                if (cityId == null || !sultanate.hasCity(cityId)) continue;

                int idx = ensureRegistered(cityId, golem);
                GuardMode mode = getGuardMode(golem);
                int iron = getGuardIron(golem);

                // 1. Auto-repair if HP < 75% and has iron stock
                double maxHp = getMaxHp(golem);
                long lastRep = lastAutoRepairMs.getOrDefault(golem.getUniqueId(), 0L);
                if (shouldAutoRepair(golem.getHealth(), maxHp, iron, now, lastRep)) {
                    lastAutoRepairMs.put(golem.getUniqueId(), now);
                    iron--;
                    double nextHp = computeHealedHp(golem.getHealth(), maxHp, HEAL_PER_INGOT);
                    golem.setHealth(nextHp);
                    golem.getPersistentDataContainer().set(guardIronKey, PersistentDataType.INTEGER, iron);
                    updateGuardNameplate(golem, cityId, idx, mode, iron);
                    golem.getWorld().playSound(golem.getLocation(), Sound.ENTITY_IRON_GOLEM_REPAIR, 0.85f, 1.05f);
                    golem.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, golem.getLocation().add(0, 1.5, 0), 10, 0.4, 0.5, 0.4, 0.04);
                    configDirty = true;
                }

                // 2. Snapshot coordinates & HP to config in memory (saved periodically)
                saveGuardSnapshot(cityId, golem, idx, mode, iron,
                        golem.getPersistentDataContainer().get(guardPostKey, PersistentDataType.STRING));

                // 3. Combat / Raid / Post / Patrol AI
                boolean raidActive = sultanate.isRaidActive(cityId);
                stepGuardAi(golem, cityId, mode, raidActive, now);
            }
        }

        if (configDirty) {
            plugin.saveConfig();
        }
    }

    private void tickGuardCombatAssist() {
        long now = System.currentTimeMillis();
        for (World world : Bukkit.getWorlds()) {
            if (world.getPlayers().isEmpty()) continue;
            for (IronGolem golem : world.getEntitiesByClass(IronGolem.class)) {
                if (!golem.isValid() || golem.isDead()) continue;
                String cityId = golem.getPersistentDataContainer().get(guardCityKey, PersistentDataType.STRING);
                if (cityId == null || !sultanate.hasCity(cityId)) continue;
                LivingEntity target = golem.getTarget();
                if (!isValidGuardCombatTarget(target) || !target.getWorld().equals(world)) continue;
                boolean raidActive = sultanate.isRaidActive(cityId);
                stepGuardCombat(golem, cityId, target, raidActive, now);
            }
        }
    }

    private boolean isValidGuardCombatTarget(LivingEntity target) {
        if (target == null) return false;
        boolean isTamed = (target instanceof Tameable t) && t.isTamed();
        return isValidGuardCombatTargetData(
                target instanceof Monster,
                target instanceof Player,
                target instanceof Villager,
                isTamed,
                target instanceof IronGolem,
                target.isValid(),
                target.isDead()
        );
    }

    private int getSnowLayers(Block block) {
        if (block == null || block.getType() != Material.SNOW) return 0;
        if (block.getBlockData() instanceof Snow snow) {
            return snow.getLayers();
        }
        return 1;
    }

    private Location adjustLocationForSnow(Location loc) {
        if (loc == null || loc.getWorld() == null) return loc;
        Block feet = loc.getBlock();
        if (feet.getType() == Material.SNOW) {
            int layers = getSnowLayers(feet);
            double adjY = adjustYForSnowLayers(feet.getY(), feet.getType(), layers);
            if (adjY > loc.getY()) {
                return new Location(loc.getWorld(), loc.getX(), adjY, loc.getZ());
            }
        }
        return loc;
    }

    private boolean hasClearSightOrSnowOnly(IronGolem golem, LivingEntity target) {
        if (golem.hasLineOfSight(target)) return true;
        Location from = golem.getLocation().add(0, 1.1, 0);
        Location to = target.getLocation().add(0, 0.9, 0);
        World w = golem.getWorld();
        if (!w.equals(target.getWorld())) return false;
        for (int i = 1; i <= 3; i++) {
            double t = i / 4.0;
            double sx = from.getX() + (to.getX() - from.getX()) * t;
            double sy = from.getY() + (to.getY() - from.getY()) * t;
            double sz = from.getZ() + (to.getZ() - from.getZ()) * t;
            Block mid = w.getBlockAt((int) Math.floor(sx), (int) Math.floor(sy), (int) Math.floor(sz));
            if (!isFeetBlockWalkableForGuard(mid.getType(), mid.isPassable(), mid.isLiquid(), getSnowLayers(mid))) {
                return false;
            }
        }
        return true;
    }

    private boolean isStandingInOrFacingSnow(IronGolem golem, Location targetLoc) {
        Block feet = golem.getLocation().getBlock();
        if (isSnowPassableForGuard(feet.getType(), getSnowLayers(feet))) return true;
        Block below = golem.getLocation().clone().add(0, -0.2, 0).getBlock();
        if (isSnowPassableForGuard(below.getType(), getSnowLayers(below))) return true;
        if (targetLoc != null && targetLoc.getWorld().equals(golem.getWorld())) {
            Block targetFeet = targetLoc.getBlock();
            if (isSnowPassableForGuard(targetFeet.getType(), getSnowLayers(targetFeet))) return true;
            double dx = targetLoc.getX() - golem.getLocation().getX();
            double dz = targetLoc.getZ() - golem.getLocation().getZ();
            double len = Math.hypot(dx, dz);
            if (len > 0.1) {
                Block front = golem.getLocation().clone().add(dx / len, 0.0, dz / len).getBlock();
                if (isSnowPassableForGuard(front.getType(), getSnowLayers(front))) return true;
            }
        }
        return false;
    }

    private void stepGuardCombat(IronGolem golem, String cityId, LivingEntity target, boolean raidActive, long now) {
        if (!isValidGuardCombatTarget(target)) return;
        Location gLoc = golem.getLocation();
        Location tLoc = target.getLocation();
        if (!gLoc.getWorld().equals(tLoc.getWorld())) return;

        double dx = tLoc.getX() - gLoc.getX();
        double dz = tLoc.getZ() - gLoc.getZ();
        double horizDist = Math.hypot(dx, dz);
        double vertDist = Math.abs(tLoc.getY() - gLoc.getY());

        long lastAtk = lastGuardAttackMs.getOrDefault(golem.getUniqueId(), 0L);
        if (canAssistGuardMeleeStrike(true, horizDist, vertDist, hasClearSightOrSnowOnly(golem, target), now, lastAtk)) {
            lastGuardAttackMs.put(golem.getUniqueId(), now);
            golem.swingMainHand();
            golem.playEffect(EntityEffect.ENTITY_ATTACK);
            double dmg = computeGuardStrikeDamage(sultanate.getCityType(cityId));
            target.damage(dmg, golem);
            Vector kb = horizDist > 0.05
                    ? new Vector(dx / horizDist * 0.35, 0.42, dz / horizDist * 0.35)
                    : new Vector(0.0, 0.42, 0.0);
            target.setVelocity(target.getVelocity().add(kb));
            golem.getWorld().playSound(gLoc, Sound.ENTITY_IRON_GOLEM_ATTACK, 1.0f, 1.0f);
            return;
        }

        if (horizDist > 2.8) {
            Location chaseLoc = adjustLocationForSnow(tLoc);
            boolean pathOk = true;
            if (raidActive || !golem.getPathfinder().hasPath()) {
                pathOk = golem.getPathfinder().moveTo(chaseLoc, raidActive ? 1.25 : 1.12);
            }
            boolean stalled = !pathOk || !golem.getPathfinder().hasPath() || golem.getVelocity().lengthSquared() < 0.0025;
            if (shouldNudgeGuardOverSnow(true, horizDist, stalled, isStandingInOrFacingSnow(golem, tLoc), golem.isOnGround())) {
                double nx = dx / horizDist;
                double nz = dz / horizDist;
                Block frontFeet = gLoc.clone().add(nx * 0.9, 0.0, nz * 0.9).getBlock();
                Block frontHead = frontFeet.getRelative(0, 1, 0);
                int frontSnow = getSnowLayers(frontFeet);
                if (isFeetBlockWalkableForGuard(frontFeet.getType(), frontFeet.isPassable(), frontFeet.isLiquid(), frontSnow)
                        && frontHead.isPassable() && !frontHead.isLiquid()) {
                    double stepY = (frontSnow >= 2 && frontSnow <= MAX_WALKABLE_SNOW_LAYERS) ? 0.24 : 0.04;
                    golem.setVelocity(new Vector(nx * 0.26, stepY, nz * 0.26));
                }
            }
        }
    }

    private void stepGuardAi(IronGolem golem, String cityId, GuardMode mode, boolean raidActive, long now) {
        double aggroRadius = effectiveAggroRadius(mode, raidActive);
        boolean interceptRaid = shouldInterceptCityRaid(mode, raidActive);

        // If on POST, anchor search around post location
        Location anchor = golem.getLocation();
        Location postLoc = null;
        if (mode == GuardMode.POST) {
            PostCoord pc = parsePost(golem.getPersistentDataContainer().get(guardPostKey, PersistentDataType.STRING));
            if (pc != null) {
                postLoc = pc.toLocation();
                if (postLoc != null && postLoc.getWorld().equals(golem.getWorld())) {
                    anchor = postLoc;
                }
            }
        }

        // Check if current target is still valid and within allowed leash
        LivingEntity currentTarget = golem.getTarget();
        if (currentTarget != null) {
            boolean invalid = !isValidGuardCombatTarget(currentTarget)
                    || !currentTarget.getWorld().equals(golem.getWorld());
            boolean tooFarFromPost = postLoc != null && postLoc.getWorld().equals(golem.getWorld())
                    && currentTarget.getLocation().distanceSquared(postLoc) > POST_MAX_CHASE_DIST * POST_MAX_CHASE_DIST;
            if (invalid || tooFarFromPost) {
                golem.setTarget(null);
                currentTarget = null;
            }
        }

        // Find hostile target if none active
        if (currentTarget == null) {
            Monster best = findBestTarget(golem, cityId, anchor, aggroRadius, interceptRaid);
            if (best != null) {
                golem.setTarget(best);
                currentTarget = best;
            }
        }

        if (shouldPausePatrolForCombat(currentTarget != null)) {
            stepGuardCombat(golem, cityId, currentTarget, raidActive, now);
            return;
        }

        // No enemies -> execute mode movement
        if (mode == GuardMode.POST && postLoc != null && postLoc.getWorld().equals(golem.getWorld())) {
            double distSq = golem.getLocation().distanceSquared(postLoc);
            if (distSq > 64.0 * 64.0) {
                // Failsafe if knocked way off course
                golem.teleport(postLoc);
            } else if (distSq > POST_HOLD_TOLERANCE * POST_HOLD_TOLERANCE) {
                golem.getPathfinder().moveTo(postLoc, 1.08);
            }
        } else if (mode == GuardMode.PATROL) {
            stepPatrolMovement(golem, cityId, now);
        }
    }

    private Monster findBestTarget(IronGolem golem, String cityId, Location anchor, double radius, boolean interceptRaid) {
        Monster best = null;
        double bestDistSq = radius * radius;

        if (interceptRaid) {
            for (Monster raider : sultanate.getActiveRaidMonsters(cityId)) {
                if (!raider.isValid() || raider.isDead() || !raider.getWorld().equals(golem.getWorld())) continue;
                double dSq = golem.getLocation().distanceSquared(raider.getLocation());
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    best = raider;
                }
            }
            if (best != null) return best;
        }

        double search = Math.min(radius, 32.0);
        for (Entity e : anchor.getWorld().getNearbyEntities(anchor, search, 12, search)) {
            if (e instanceof Monster m && m.isValid() && !m.isDead()) {
                double dSq = anchor.distanceSquared(m.getLocation());
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    best = m;
                }
            }
        }
        return best;
    }

    private void stepPatrolMovement(IronGolem golem, String cityId, long now) {
        List<int[]> route = getOrBuildCityPatrolRoute(cityId);
        if (route.isEmpty()) return;

        int routeHash = cachedCityRouteHash.getOrDefault(cityId, 0);
        PatrolRuntime rt = patrolRuntimes.computeIfAbsent(golem.getUniqueId(), k -> {
            PatrolRuntime created = new PatrolRuntime();
            created.routeHash = routeHash;
            created.waypointIndex = findNearestWaypointIndex(golem.getLocation(), route);
            created.waypointSinceMs = now;
            return created;
        });

        if (rt.routeHash != routeHash || rt.waypointIndex >= route.size()) {
            rt.routeHash = routeHash;
            rt.waypointIndex = findNearestWaypointIndex(golem.getLocation(), route);
            rt.waypointSinceMs = now;
        }

        int[] wp = route.get(rt.waypointIndex);
        World world = golem.getWorld();
        int wy = findSafePatrolY(world, wp[0], wp[1], golem.getLocation().getBlockY());
        Block wpFeet = world.isChunkLoaded(wp[0] >> 4, wp[1] >> 4) ? world.getBlockAt(wp[0], wy, wp[1]) : null;
        double adjY = wpFeet != null ? adjustYForSnowLayers(wy, wpFeet.getType(), getSnowLayers(wpFeet)) : wy;
        Location targetLoc = new Location(world, wp[0] + 0.5, adjY, wp[1] + 0.5);

        double dx = golem.getLocation().getX() - targetLoc.getX();
        double dz = golem.getLocation().getZ() - targetLoc.getZ();
        double horizDistSq = dx * dx + dz * dz;

        if (horizDistSq <= PATROL_REACH_DIST * PATROL_REACH_DIST
                || (now - rt.waypointSinceMs) >= PATROL_STUCK_ADVANCE_MS) {
            rt.waypointIndex = (rt.waypointIndex + 1) % route.size();
            rt.waypointSinceMs = now;
            wp = route.get(rt.waypointIndex);
            wy = findSafePatrolY(world, wp[0], wp[1], golem.getLocation().getBlockY());
            wpFeet = world.isChunkLoaded(wp[0] >> 4, wp[1] >> 4) ? world.getBlockAt(wp[0], wy, wp[1]) : null;
            adjY = wpFeet != null ? adjustYForSnowLayers(wy, wpFeet.getType(), getSnowLayers(wpFeet)) : wy;
            targetLoc = new Location(world, wp[0] + 0.5, adjY, wp[1] + 0.5);
        }

        golem.getPathfinder().moveTo(targetLoc, 1.0);
    }

    // ==================== REGISTRY & VISUAL HELPERS ====================

    private int ensureRegistered(String cityId, IronGolem golem) {
        PersistentDataContainer pdc = golem.getPersistentDataContainer();
        String base = guardPath(cityId, golem.getUniqueId());
        Integer idx = pdc.get(guardIndexKey, PersistentDataType.INTEGER);
        if (idx == null || idx <= 0) {
            idx = plugin.getConfig().getInt(base + ".index", 0);
            if (idx <= 0) {
                idx = allocateNextGuardIndex(cityId);
            }
            pdc.set(guardIndexKey, PersistentDataType.INTEGER, idx);
        }
        if (!pdc.has(guardModeKey, PersistentDataType.STRING)) {
            GuardMode cfgMode = readConfigMode(base);
            pdc.set(guardModeKey, PersistentDataType.STRING, cfgMode.name());
        }
        if (!pdc.has(guardIronKey, PersistentDataType.INTEGER)) {
            int cfgIron = Math.max(0, Math.min(MAX_IRON_STOCK, plugin.getConfig().getInt(base + ".iron", 0)));
            pdc.set(guardIronKey, PersistentDataType.INTEGER, cfgIron);
        }
        if (!plugin.getConfig().contains(base)) {
            saveGuardSnapshot(cityId, golem, idx, getGuardMode(golem), getGuardIron(golem),
                    pdc.get(guardPostKey, PersistentDataType.STRING));
            updateGuardNameplate(golem, cityId, idx, getGuardMode(golem), getGuardIron(golem));
        }
        return idx;
    }

    private void syncLoadedGuardsForCity(String cityId) {
        Set<UUID> loadedAlive = new HashSet<>();
        for (World w : Bukkit.getWorlds()) {
            for (IronGolem golem : w.getEntitiesByClass(IronGolem.class)) {
                if (!golem.isValid() || golem.isDead()) continue;
                String tag = golem.getPersistentDataContainer().get(guardCityKey, PersistentDataType.STRING);
                if (cityId.equals(tag)) {
                    ensureRegistered(cityId, golem);
                    loadedAlive.add(golem.getUniqueId());
                }
            }
        }

        // Prune stale entries ONLY if their last known chunk is currently loaded and the entity is missing
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cities." + cityId + ".guards");
        if (sec == null) return;
        boolean dirty = false;
        for (String key : new ArrayList<>(sec.getKeys(false))) {
            UUID gid;
            try {
                gid = UUID.fromString(key);
            } catch (IllegalArgumentException ex) {
                sec.set(key, null);
                dirty = true;
                continue;
            }
            if (loadedAlive.contains(gid)) continue;
            String wName = sec.getString(key + ".world", "");
            int x = sec.getInt(key + ".x", 0);
            int z = sec.getInt(key + ".z", 0);
            World w = Bukkit.getWorld(wName);
            if (w != null && w.isChunkLoaded(x >> 4, z >> 4)) {
                Entity found = Bukkit.getEntity(gid);
                if (!(found instanceof IronGolem) || !found.isValid() || found.isDead()) {
                    sec.set(key, null);
                    dirty = true;
                }
            }
        }
        if (dirty) {
            plugin.saveConfig();
        }
    }

    private List<UUID> getRegisteredGuardIdsSorted(String cityId) {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cities." + cityId + ".guards");
        if (sec == null) return Collections.emptyList();
        List<Map.Entry<UUID, Integer>> list = new ArrayList<>();
        for (String key : sec.getKeys(false)) {
            try {
                UUID gid = UUID.fromString(key);
                int idx = sec.getInt(key + ".index", 999);
                list.add(Map.entry(gid, idx));
            } catch (IllegalArgumentException ignored) {
            }
        }
        list.sort(Comparator.comparingInt(Map.Entry::getValue));
        List<UUID> out = new ArrayList<>(list.size());
        for (Map.Entry<UUID, Integer> e : list) out.add(e.getKey());
        return out;
    }

    private UUID resolveGuardByIndexArg(String cityId, String arg) {
        syncLoadedGuardsForCity(cityId);
        String cleaned = arg.startsWith("#") ? arg.substring(1) : arg;
        int wanted;
        try {
            wanted = Integer.parseInt(cleaned);
        } catch (NumberFormatException ex) {
            return null;
        }
        for (UUID gid : getRegisteredGuardIdsSorted(cityId)) {
            int idx = plugin.getConfig().getInt(guardPath(cityId, gid) + ".index", -1);
            if (idx == wanted) return gid;
        }
        return null;
    }

    private int allocateNextGuardIndex(String cityId) {
        int max = 0;
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("cities." + cityId + ".guards");
        if (sec != null) {
            for (String key : sec.getKeys(false)) {
                max = Math.max(max, sec.getInt(key + ".index", 0));
            }
        }
        return max + 1;
    }

    private void saveGuardSnapshot(String cityId, IronGolem golem, int idx, GuardMode mode, int iron, String postSerialized) {
        String base = guardPath(cityId, golem.getUniqueId());
        Location loc = golem.getLocation();
        plugin.getConfig().set(base + ".index", idx);
        plugin.getConfig().set(base + ".mode", mode.name());
        plugin.getConfig().set(base + ".iron", iron);
        plugin.getConfig().set(base + ".world", loc.getWorld().getName());
        plugin.getConfig().set(base + ".x", loc.getBlockX());
        plugin.getConfig().set(base + ".y", loc.getBlockY());
        plugin.getConfig().set(base + ".z", loc.getBlockZ());
        plugin.getConfig().set(base + ".hp", golem.getHealth());
        plugin.getConfig().set(base + ".max_hp", getMaxHp(golem));
        if (postSerialized != null && !postSerialized.isBlank()) {
            plugin.getConfig().set(base + ".post", postSerialized);
        }
    }

    private void setGuardIron(String cityId, UUID guardId, IronGolem golem, int newIron) {
        int clamped = Math.max(0, Math.min(MAX_IRON_STOCK, newIron));
        String base = guardPath(cityId, guardId);
        plugin.getConfig().set(base + ".iron", clamped);
        if (golem != null) {
            golem.getPersistentDataContainer().set(guardIronKey, PersistentDataType.INTEGER, clamped);
            int idx = plugin.getConfig().getInt(base + ".index", 1);
            updateGuardNameplate(golem, cityId, idx, getGuardMode(golem), clamped);
        }
        plugin.saveConfig();
    }

    private void updateGuardNameplate(IronGolem golem, String cityId, int idx, GuardMode mode, int iron) {
        CityGovernance.CityType type = sultanate.getCityType(cityId);
        String cityColor = sultanate.getCityColor(cityId);
        String modeTag = switch (mode) {
            case POST -> " §6[Пост]";
            case PATROL -> " §b[Патруль]";
            case FREE -> "";
        };
        String ironTag = iron > 0 ? " §7[⛏" + iron + "]" : "";
        golem.setCustomName(cityColor + "⚔ " + type.getGuardLabel() + " #" + idx
                + " §f" + sultanate.getCityDisplayName(cityId) + modeTag + ironTag);
        golem.setCustomNameVisible(true);
    }

    private GuardMode getGuardMode(IronGolem golem) {
        String raw = golem.getPersistentDataContainer().get(guardModeKey, PersistentDataType.STRING);
        GuardMode parsed = parseMode(raw);
        return parsed != null ? parsed : GuardMode.FREE;
    }

    private GuardMode readConfigMode(String basePath) {
        GuardMode parsed = parseMode(plugin.getConfig().getString(basePath + ".mode", "FREE"));
        return parsed != null ? parsed : GuardMode.FREE;
    }

    private int getGuardIron(IronGolem golem) {
        Integer v = golem.getPersistentDataContainer().get(guardIronKey, PersistentDataType.INTEGER);
        return v == null ? 0 : Math.max(0, Math.min(MAX_IRON_STOCK, v));
    }

    private IronGolem findLoadedGuard(UUID guardId) {
        if (guardId == null) return null;
        Entity ent = Bukkit.getEntity(guardId);
        if (ent instanceof IronGolem g && g.isValid() && !g.isDead()) {
            return g;
        }
        return null;
    }

    private double getMaxHp(IronGolem golem) {
        AttributeInstance attr = golem.getAttribute(Attribute.MAX_HEALTH);
        return attr != null ? attr.getValue() : 100.0;
    }

    private String guardPath(String cityId, UUID guardId) {
        return "cities." + cityId + ".guards." + guardId;
    }

    private String getCityWorldName(String cityId) {
        for (String raw : sultanate.getCityChunks(cityId)) {
            String[] parts = raw.split(":");
            if (parts.length == 3) return parts[0];
        }
        return null;
    }

    private List<int[]> getCityChunkCoords(String cityId) {
        Set<String> rawChunks = sultanate.getCityChunks(cityId);
        List<int[]> out = new ArrayList<>(rawChunks.size());
        for (String raw : rawChunks) {
            String[] parts = raw.split(":");
            if (parts.length != 3) continue;
            try {
                out.add(new int[]{Integer.parseInt(parts[1]), Integer.parseInt(parts[2])});
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    private List<int[]> getOrBuildCityPatrolRoute(String cityId) {
        Set<String> raw = sultanate.getCityChunks(cityId);
        int hash = raw.hashCode();
        Integer cachedHash = cachedCityRouteHash.get(cityId);
        if (cachedHash != null && cachedHash == hash && cachedCityRoutes.containsKey(cityId)) {
            return cachedCityRoutes.get(cityId);
        }
        List<int[]> route = buildBorderPatrolRoute(getCityChunkCoords(cityId));
        cachedCityRouteHash.put(cityId, hash);
        cachedCityRoutes.put(cityId, route);
        return route;
    }

    private int findNearestWaypointIndex(Location loc, List<int[]> route) {
        int bestIdx = 0;
        double bestDistSq = Double.MAX_VALUE;
        for (int i = 0; i < route.size(); i++) {
            int[] wp = route.get(i);
            double dx = loc.getX() - (wp[0] + 0.5);
            double dz = loc.getZ() - (wp[1] + 0.5);
            double dSq = dx * dx + dz * dz;
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    private int findSafePatrolY(World world, int x, int z, int refY) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) {
            return refY;
        }
        // Search near refY first (supports bridges/terraces), then fallback to surface
        int minSearch = Math.max(world.getMinHeight() + 2, refY - 8);
        int maxSearch = Math.min(world.getMaxHeight() - 3, refY + 8);
        for (int dy = 0; dy <= 8; dy++) {
            int[] candidates = dy == 0 ? new int[]{refY} : new int[]{refY + dy, refY - dy};
            for (int y : candidates) {
                if (y < minSearch || y > maxSearch) continue;
                if (isSafeStandingSpot(world, x, y, z)) return y;
            }
        }
        int highest = world.getHighestBlockYAt(x, z);
        for (int y = highest; y >= Math.max(world.getMinHeight() + 2, highest - 12); y--) {
            if (isSafeStandingSpot(world, x, y + 1, z)) return y + 1;
        }
        return refY;
    }

    private boolean isSafeStandingSpot(World world, int x, int y, int z) {
        Block ground = world.getBlockAt(x, y - 1, z);
        Material gm = ground.getType();
        if (!gm.isSolid() || gm == Material.LAVA || gm == Material.WATER || gm == Material.MAGMA_BLOCK
                || gm == Material.CACTUS || gm == Material.CAMPFIRE || gm == Material.SOUL_CAMPFIRE
                || gm.name().endsWith("_LEAVES")) {
            return false;
        }
        Block feet = world.getBlockAt(x, y, z);
        Block head = world.getBlockAt(x, y + 1, z);
        return isFeetBlockWalkableForGuard(feet.getType(), feet.isPassable(), feet.isLiquid(), getSnowLayers(feet))
                && head.isPassable() && !head.isLiquid();
    }

    private void spawnPostParticles(Player player, Location post) {
        if (post == null || !post.getWorld().equals(player.getWorld())) return;
        for (double y = 0.2; y <= 3.2; y += 0.4) {
            player.spawnParticle(Particle.END_ROD, post.clone().add(0, y, 0), 2, 0.15, 0.05, 0.15, 0.01);
        }
    }

    private void spawnPatrolParticles(Player player, String cityId) {
        List<int[]> route = getOrBuildCityPatrolRoute(cityId);
        World world = player.getWorld();
        int refY = player.getLocation().getBlockY();
        for (int[] wp : route) {
            if (!world.isChunkLoaded(wp[0] >> 4, wp[1] >> 4)) continue;
            int y = findSafePatrolY(world, wp[0], wp[1], refY);
            player.spawnParticle(Particle.HAPPY_VILLAGER, wp[0] + 0.5, y + 1.2, wp[1] + 0.5, 6, 0.3, 0.4, 0.3, 0.02);
        }
    }

    private int countMaterial(Player player, Material mat) {
        int total = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.getType() == mat) {
                total += item.getAmount();
            }
        }
        return total;
    }

    private void removeMaterial(Player player, Material mat, int amount) {
        int remaining = amount;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack item = contents[i];
            if (item == null || item.getType() != mat) continue;
            int take = Math.min(remaining, item.getAmount());
            if (take >= item.getAmount()) {
                contents[i] = null;
            } else {
                item.setAmount(item.getAmount() - take);
            }
            remaining -= take;
        }
        player.getInventory().setContents(contents);
    }

    private void fillBorder(Inventory inv, Material pane) {
        ItemStack filler = makeItem(pane, " ");
        int size = inv.getSize();
        int rows = size / 9;
        for (int i = 0; i < size; i++) {
            int row = i / 9;
            int col = i % 9;
            if (row == 0 || row == rows - 1 || col == 0 || col == 8) {
                inv.setItem(i, filler);
            }
        }
    }

    private ItemStack makeItem(Material mat, String name, String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            if (lore != null && lore.length > 0) {
                meta.setLore(Arrays.asList(lore));
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            item.setItemMeta(meta);
        }
        return item;
    }
}
