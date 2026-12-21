package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.block.data.type.Bed;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Pillager;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Vindicator;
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
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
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

    private static final List<String> EASTERN_NAMES = Arrays.asList(
            "Юсуф", "Хасан", "Ибрагим", "Сулейман", "Карим", "Тимур", "Мустафа",
            "Дауд", "Омар", "Исмаил", "Ахмад", "Салим", "Рашид", "Халил", "Али", "Мансур"
    );

    private final KolbidjonPlugin plugin;
    private final NamespacedKey npcNameKey;
    private final NamespacedKey npcJobKey;
    private final NamespacedKey npcCityKey;
    private final NamespacedKey raiderMobKey;
    private final NamespacedKey raidCityKey;
    private final NamespacedKey villageDefenderKey;
    private final NamespacedKey captureOwnerKey;
    private final NamespacedKey captureSessionKey;
    private final NamespacedKey homeBedKey;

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
        this.npcJobKey = new NamespacedKey(plugin, "sultanate_npc_job");
        this.npcCityKey = new NamespacedKey(plugin, "sultanate_npc_city");
        this.raiderMobKey = new NamespacedKey(plugin, "sultanate_raider");
        this.raidCityKey = new NamespacedKey(plugin, "sultanate_raid_city");
        this.villageDefenderKey = new NamespacedKey(plugin, "village_defender");
        this.captureOwnerKey = new NamespacedKey(plugin, "capture_owner");
        this.captureSessionKey = new NamespacedKey(plugin, "capture_session");
        backfillStarterChunks();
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
        PersistentDataContainer pdc = v.getPersistentDataContainer();
        return pdc.has(plugin.getKolbidjonNpcKey(), PersistentDataType.BYTE) ||
                pdc.has(plugin.getHaramVillagerKey(), PersistentDataType.BYTE) ||
                plugin.getStructureModule().isApostate(v) ||
                (plugin.getCityMerchantModule() != null && plugin.getCityMerchantModule().isMerchant(v)) ||
                (plugin.getNpcAiModule() != null && plugin.getNpcAiModule().isAiSpecialNpc(v));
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

    private boolean hasCity(String cityId) {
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
        return 8 + clampedLevel * 4;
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
        Location center = getCityLocation(cityId, "center");
        if (center == null || center.getWorld() == null) return 0;
        java.util.Set<UUID> seen = new java.util.HashSet<>();
        for (Entity e : center.getWorld().getNearbyEntities(center, getCityRadius(), getCityHeight(), getCityRadius(),
                entity -> entity instanceof Villager)) {
            if (e instanceof Villager v && !isSpecialNpc(v)) {
                String existing = v.getPersistentDataContainer().get(npcCityKey, PersistentDataType.STRING);
                if (existing == null || cityId.equals(existing)) {
                    seen.add(v.getUniqueId());
                }
            }
        }
        for (String raw : getCityChunks(cityId)) {
            String[] parts = raw.split(":");
            if (parts.length != 3) continue;
            World w = Bukkit.getWorld(parts[0]);
            if (w == null) continue;
            try {
                int cx = Integer.parseInt(parts[1]);
                int cz = Integer.parseInt(parts[2]);
                if (!w.isChunkLoaded(cx, cz)) continue;
                for (Entity e : w.getChunkAt(cx, cz).getEntities()) {
                    if (e instanceof Villager v && !isSpecialNpc(v)) {
                        String existing = v.getPersistentDataContainer().get(npcCityKey, PersistentDataType.STRING);
                        if (existing == null || cityId.equals(existing)) {
                            seen.add(v.getUniqueId());
                        }
                    }
                }
            } catch (NumberFormatException ignored) {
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

    private CitizenJob getJob(Villager v) {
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
        Location best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (String raw : getCityChunks(cityId)) {
            String[] parts = raw.split(":");
            if (parts.length != 3 || !w.getName().equals(parts[0])) continue;
            try {
                int cx = Integer.parseInt(parts[1]);
                int cz = Integer.parseInt(parts[2]);
                if (!w.isChunkLoaded(cx, cz)) continue;
                for (BlockState state : w.getChunkAt(cx, cz).getTileEntities()) {
                    if (!(state.getBlockData() instanceof Bed bedData) || bedData.getPart() != Bed.Part.HEAD) continue;
                    Location bedLoc = state.getLocation().add(0.5, 0.2, 0.5);
                    double dSq = near != null && w.equals(near.getWorld())
                            ? bedLoc.distanceSquared(near)
                            : bedLoc.distanceSquared(center);
                    if (dSq < bestDistSq) {
                        bestDistSq = dSq;
                        best = bedLoc;
                    }
                }
            } catch (NumberFormatException ignored) {}
        }
        return best != null ? best : findSafeSpawnNear(center);
    }

    // --- Tasks: Economy, Follow, Guard Patrol, Night Curfew, Raids ---

    private void startTasks() {
        // Every 1.5s: follow orders, guard patrol, night shelter curfew & guard defense
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (World w : Bukkit.getWorlds()) {
                boolean curfew = w.getEnvironment() == World.Environment.NORMAL
                        && isVillagerNightCurfew(w.getTime(), w.isThundering());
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
                    } else {
                        boolean isAdvisor = plugin.getNpcAiModule() != null && plugin.getNpcAiModule().isAdvisor(v);
                        if (shouldParticipateInNightCurfew(isCitizen(v), getJob(v) == CitizenJob.JANISSARY, isSpecialNpc(v), isAdvisor)) {
                            String cityId = v.getPersistentDataContainer().get(npcCityKey, PersistentDataType.STRING);
                            if (cityId == null && isAdvisor) {
                                cityId = findCityNear(v.getLocation());
                                if (cityId != null) {
                                    v.getPersistentDataContainer().set(npcCityKey, PersistentDataType.STRING, cityId);
                                }
                            }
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
                                    }
                                }
                            }
                        }
                    }

                    // Guards fight nearby monsters/raiders!
                    if (getJob(v) == CitizenJob.JANISSARY) {
                        String guardCity = v.getPersistentDataContainer().get(npcCityKey, PersistentDataType.STRING);
                        double guardDmg = CityGovernance.getGuardDamage(getCityType(guardCity));
                        for (Entity e : v.getNearbyEntities(12, 5, 12)) {
                            if (e instanceof Monster m && m.isValid()) {
                                v.getPathfinder().moveTo(m.getLocation(), 1.2);
                                if (v.getLocation().distanceSquared(m.getLocation()) <= 6.25) {
                                    m.damage(guardDmg, v);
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
                if (isWithin(center, p.getLocation(), getEconomyRadius(), getCityHeight() * 2.0)
                        || isInCityTerritory(cityId, p.getLocation())) {
                    anyNear = true;
                    break;
                }
            }
            if (!anyNear) continue;

            int farmers = 0, traders = 0, workers = 0, janissaries = 0, total = 0;
            java.util.Set<UUID> counted = new java.util.HashSet<>();
            for (Entity e : center.getWorld().getNearbyEntities(center, getCityRadius(), getCityHeight(), getCityRadius(),
                    entity -> entity instanceof Villager)) {
                if (e instanceof Villager v && !isSpecialNpc(v) && counted.add(v.getUniqueId())) {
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
            for (String raw : getCityChunks(cityId)) {
                String[] parts = raw.split(":");
                if (parts.length != 3) continue;
                World cw = Bukkit.getWorld(parts[0]);
                if (cw == null) continue;
                try {
                    int cx = Integer.parseInt(parts[1]);
                    int cz = Integer.parseInt(parts[2]);
                    if (!cw.isChunkLoaded(cx, cz)) continue;
                    for (Entity e : cw.getChunkAt(cx, cz).getEntities()) {
                        if (e instanceof Villager v && !isSpecialNpc(v) && counted.add(v.getUniqueId())) {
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
                } catch (NumberFormatException ignored) {
                }
            }
            if (total == 0) continue;
            int beds = scanBedsNear(center);

            Location barnLoc = getCityLocation(cityId, "barn");
            Location treasLoc = getTreasuryChestLocation(cityId);
            Chest barn = (barnLoc != null && barnLoc.getBlock().getState() instanceof Chest c) ? c : null;
            Chest treasury = (treasLoc != null && treasLoc.getBlock().getState() instanceof Chest c) ? c : null;

            // Farmers produce bread into Barn
            if (barn != null && farmers > 0) {
                barn.getInventory().addItem(new ItemStack(Material.BREAD, farmers * 2));
            }

            // Food consumption: only enforced if the city has a legacy Barn chest set.
            boolean hasBarn = barn != null;
            int neededFood = Math.max(1, (total + janissaries) / 2);
            boolean fed = hasBarn ? consumeFood(barn, neededFood) : true;
            int prevTrust = plugin.getConfig().getInt("cities." + cityId + ".trust", 50);
            int trust = prevTrust;
            String cityTag = getCityColor(cityId) + "[" + getCityTypeLabel(cityId) + "]";

            if (!shouldApplyStarvationPenalty(hasBarn, fed)) {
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
                // Honest population growth if beds > total and food plenty
                if (total < 18 && beds > total && trust >= 40 && random.nextInt(4) == 0) {
                    Location spawn = findSafeSpawnNear(center);
                    Villager newborn = (Villager) center.getWorld().spawnEntity(spawn, EntityType.VILLAGER);
                    ensureCitizenIdentity(newborn, cityId);
                    notifyCity(cityId, cityTag + " §fВ вашем городе родился новый житель!");
                }
            } else {
                trust = Math.max(-100, trust - 6);
                notifyCity(cityId, cityTag + " §eЖители голодают! Пополните Амбар едой или назначьте Крестьян (Доверие: " + trust + ").");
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
        if (center.getWorld() == null) return;
        String cityName = getCityDisplayName(cityId);
        notifyCity(cityId, "§4§l[НАБЕГ!] §cНа " + getCityTypeLabel(cityId) + " идут налётчики! " + getCityType(cityId).getGuardLabel() + " выходит на защиту!");

        clearRaidBar(cityId);
        int raidSize = 4;
        BossBar bar = Bukkit.createBossBar("§4⚔ Набег на «" + cityName + "» — осталось: " + raidSize, BarColor.RED, BarStyle.SEGMENTED_10);
        bar.setProgress(1.0);
        activeRaidBars.put(cityId, bar);
        activeRaidRemaining.put(cityId, raidSize);
        activeRaidTotal.put(cityId, raidSize);

        for (Player p : center.getWorld().getPlayers()) {
            if (isWithin(center, p.getLocation(), getCityRadius(), getCityHeight()) || isCityMember(cityId, p.getUniqueId())) {
                p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 1.0f, 1.0f);
                bar.addPlayer(p);
            }
        }
        double raidDistance = Math.max(26.0, getCityRadius() * 0.4);
        for (int i = 0; i < raidSize; i++) {
            double ang = (Math.PI * 2 * i) / (double) raidSize;
            Location spawn = center.clone().add(Math.cos(ang) * raidDistance, 0, Math.sin(ang) * raidDistance);
            int gy = StructureModule.findNaturalGroundY(center.getWorld(), spawn.getBlockX(), spawn.getBlockZ());
            spawn.setY(gy > 0 ? gy + 1 : center.getWorld().getHighestBlockYAt(spawn) + 1);
            Monster mob = (Monster) center.getWorld().spawnEntity(spawn, i == 0 ? EntityType.VINDICATOR : EntityType.PILLAGER);
            mob.setCustomName("§cНалётчик");
            mob.setCustomNameVisible(true);
            mob.getPersistentDataContainer().set(raiderMobKey, PersistentDataType.BYTE, (byte) 1);
            mob.getPersistentDataContainer().set(raidCityKey, PersistentDataType.STRING, cityId);
        }

        // Auto-expire raid bossbar after 3 minutes so it never gets stuck
        Bukkit.getScheduler().runTaskLater(plugin, () -> clearRaidBar(cityId), 20L * 180L);
    }

    private void clearRaidBar(String cityId) {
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

        Chest barn = loadedChest(getCityLocation(cityId, "barn"));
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

    // --- Commands: /sultan ---

    private void sendHelp(Player player) {
        player.sendMessage("§8§m----------------------------------------");
        player.sendMessage("§6§lКоманды города (/city, /город, /sultan):");
        player.sendMessage("§6• Меню и основы: §emenu§7, §ecreate <имя> [тип]§7, §einfo§7, §elist");
        player.sendMessage("§d• Стиль и тип: §etype <тип>§7, §etitle <титул>§7, §ecolor <цвет>§7, §emotto <девиз>§7, §erename <имя>");
        player.sendMessage("§b• Чанки и районы: §ebuychunk§7, §echunks§7, §emap§7, §esurveyor§7 (карта в руку), §edistrict <тип>§7, §eguard");
        player.sendMessage("§a• Жители и казна: §erecruit§7, §emerchant§7, §etreasury§7, §edeposit <N>§7, §ewithdraw <N>§7, §equest");
        player.sendMessage("§e• Участники и союзы: §einvite <ник>§7, §ejoin <город>§7, §eleave§7, §ekick <ник>§7, §erole§7, §eally§7, §eneutral");
        player.sendMessage("§7• Прочее: §fhire§7, §fsetbarn§7, §fsettreasury§7, §fcouncil§7, §fadvisor§7, §fclaim§7, §freligion");
        player.sendMessage("§8§m----------------------------------------");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = Arrays.asList(
                    "menu", "info", "help", "create", "type", "title", "color", "motto", "rename",
                    "recruit", "buychunk", "chunks", "borders",
                    "map", "surveyor", "district", "guard",
                    "treasury", "deposit", "withdraw", "role", "ally", "neutral",
                    "invite", "join", "leave", "kick", "list", "quest",
                    "hire", "setbarn", "settreasury", "council", "advisor", "merchant", "religion", "claim"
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
                case "quest", "заказ" -> Arrays.asList("turnin");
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
            int nextChunkPrice = getNextChunkPrice(cityId);
            int treasury = getCityTreasury(cityId);
            int level = diplomacyModule != null ? diplomacyModule.getCityLevel(cityId) : 1;
            String levelTitle = diplomacyModule != null ? diplomacyModule.getCityLevelTitle(cityId, level) : type.getLevelTitle(level);
            int happiness = districtModule != null ? districtModule.getCityHappiness(cityId) : 50;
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
            player.sendMessage("§aСчастье: §f" + happiness + "% §7| §2Казна: §a" + treasury + " изумр. §7| §bРайонов: §f" + distinctDistricts);
            player.sendMessage("§bЧанки: §f" + chunkCount + " §7(след.: §a" + nextChunkPrice + " изумр.§7) §7| §eЖители: §f" + villagersCount + "/" + villagerCap);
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
                if (!isInCityTerritory(cityId, target.getLocation())) {
                    player.sendMessage("§cАмбар должен находиться внутри границ вашего Султаната.");
                    return true;
                }
                String storageOwner = getStorageCity(target.getLocation());
                if (storageOwner != null && !storageOwner.equals(cityId)) {
                    player.sendMessage("§cЭтот сундук уже принадлежит другому Султанату.");
                    return true;
                }
                if (sameBlock(getTreasuryChestLocation(cityId), target.getLocation())) {
                    player.sendMessage("§cЭтот сундук уже назначен Казной. Выберите отдельный сундук.");
                    return true;
                }
                setCityLocation(cityId, "barn", target.getLocation());
                player.sendMessage("§a[Султанат] §fЭтот сундук назначен §eАмбаром§f (еда и стройматериалы).");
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

    @EventHandler
    public void onDefenderDeath(EntityDeathEvent event) {
        PersistentDataContainer pdc = event.getEntity().getPersistentDataContainer();
        if (pdc.has(raiderMobKey, PersistentDataType.BYTE)) {
            String raidCity = pdc.get(raidCityKey, PersistentDataType.STRING);
            if (raidCity != null && activeRaidRemaining.containsKey(raidCity)) {
                int rem = Math.max(0, activeRaidRemaining.get(raidCity) - 1);
                int total = Math.max(1, activeRaidTotal.getOrDefault(raidCity, 4));
                BossBar bar = activeRaidBars.get(raidCity);
                if (rem <= 0) {
                    clearRaidBar(raidCity);
                    int level = diplomacyModule != null ? diplomacyModule.getCityLevel(raidCity) : 1;
                    int reward = calculateRaidReward(level, total);
                    addCityTreasury(raidCity, reward);
                    String cityName = getCityDisplayName(raidCity);
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        if (isCityMember(raidCity, p.getUniqueId())) {
                            p.sendTitle("§a✦ Набег отбит! ✦", "§e+" + reward + " изумр. в казну «" + cityName + "»", 10, 60, 20);
                            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.1f);
                            p.sendMessage("§a§l[ПОБЕДА] §fНабег на «" + getCityColor(raidCity) + cityName + "§f» отбит! Награда: §e+" + reward + " изумр. §fв казну.");
                        }
                    }
                } else {
                    activeRaidRemaining.put(raidCity, rem);
                    if (bar != null) {
                        bar.setTitle("§4⚔ Набег на «" + getCityDisplayName(raidCity) + "» — осталось: " + rem);
                        bar.setProgress((double) rem / (double) total);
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
