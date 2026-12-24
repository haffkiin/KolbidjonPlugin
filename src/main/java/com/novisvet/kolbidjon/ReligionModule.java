package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class ReligionModule implements Listener {

    public enum Faith {
        NONE("§7Путь не выбран"),
        ISLAM("§2Ислам (Строгий)"),
        CHRISTIANITY("§eПравославие (Путь Милосердия и Поста)"),
        BUDDHISM("§6Буддизм (Срединный путь)"),
        SECULAR("§7Светский путь (Путь Воли и Меча)");

        private final String display;

        Faith(String display) {
            this.display = display;
        }

        public String getDisplay() {
            return display;
        }

        public static Faith fromString(String s) {
            if (s == null) return NONE;
            return switch (s.toUpperCase()) {
                case "NONE", "НЕТ", "НЕ ВЫБРАН", "НЕВЫБРАН" -> NONE;
                case "CHRISTIANITY", "CHRISTIAN", "ХРИСТИАНСТВО", "ПРАВОСЛАВИЕ" -> CHRISTIANITY;
                case "BUDDHISM", "BUDDHA", "БУДДИЗМ", "БУДДА" -> BUDDHISM;
                case "SECULAR", "СВЕТСКИЙ" -> SECULAR;
                default -> ISLAM;
            };
        }
    }

    private static final Set<Material> CHRISTIAN_UNCLEAN_FOODS = EnumSet.of(
            Material.ROTTEN_FLESH, Material.SPIDER_EYE, Material.POISONOUS_POTATO, Material.PUFFERFISH
    );

    private static final Set<Material> CHRISTIAN_FAST_FORBIDDEN_MEATS = EnumSet.of(
            Material.PORKCHOP, Material.COOKED_PORKCHOP,
            Material.BEEF, Material.COOKED_BEEF,
            Material.MUTTON, Material.COOKED_MUTTON,
            Material.CHICKEN, Material.COOKED_CHICKEN,
            Material.RABBIT, Material.COOKED_RABBIT,
            Material.RABBIT_STEW
    );

    private static final Set<Material> CHRISTIAN_FAST_ALLOWED_FOODS = EnumSet.of(
            Material.BREAD, Material.APPLE, Material.GOLDEN_APPLE, Material.ENCHANTED_GOLDEN_APPLE,
            Material.COOKED_COD, Material.COOKED_SALMON, Material.COD, Material.SALMON, Material.TROPICAL_FISH,
            Material.BAKED_POTATO, Material.POTATO, Material.CARROT, Material.GOLDEN_CARROT,
            Material.BEETROOT, Material.BEETROOT_SOUP, Material.MUSHROOM_STEW, Material.DRIED_KELP,
            Material.SWEET_BERRIES, Material.GLOW_BERRIES, Material.MELON_SLICE,
            Material.HONEY_BOTTLE, Material.COOKIE, Material.PUMPKIN_PIE
    );

    public static final int MAX_SECULAR_MERIT = 1000;
    public static final int MIN_SECULAR_MERIT = -200;

    private static final Set<Material> SECULAR_MERIT_ORES = EnumSet.of(
            Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE,
            Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE,
            Material.REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE,
            Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE,
            Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE,
            Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE,
            Material.ANCIENT_DEBRIS
    );

    private final KolbidjonPlugin plugin;
    private final NamespacedKey faithKey;
    private final NamespacedKey pietyKey;
    private final NamespacedKey secularMeritKey;
    private final NamespacedKey buddhismKarmaKey;
    private final NamespacedKey faithChosenKey;
    private final NamespacedKey faithSwitchAtKey;
    private final NamespacedKey itemKey;
    private final NamespacedKey christianTempterKey;
    private final NamespacedKey chapelTrialKey;
    private final List<WorldPoint> churchLocations = new ArrayList<>();
    private final Set<String> placedOreLocations = java.util.Collections.newSetFromMap(
            new java.util.LinkedHashMap<String, Boolean>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                    return size() > 5000;
                }
            }
    );

    private final Map<UUID, Long> prayerCooldown = new HashMap<>();
    private final Map<UUID, Long> bibleCooldown = new HashMap<>();
    private final Map<UUID, Long> kulichCooldown = new HashMap<>();
    private final Map<UUID, Long> penanceCooldown = new HashMap<>();
    private final Map<UUID, Long> christianBlessCooldown = new HashMap<>();
    private final Map<UUID, Location> penancePending = new HashMap<>();
    private final Map<UUID, Long> lastPathActionAt = new HashMap<>();
    private final Map<UUID, Long> lastPathDecayAt = new HashMap<>();
    private final Map<UUID, Long> christianFastClaimedDay = new HashMap<>();
    private final Map<UUID, Long> tempterSpawnCooldown = new HashMap<>();
    private final Map<UUID, Integer> secularMobKills = new HashMap<>();
    private final Map<UUID, Long> secularMobMeritCooldown = new HashMap<>();
    private final Map<UUID, Integer> secularOreProgress = new HashMap<>();
    private final Map<UUID, Long> secularOreCooldown = new HashMap<>();
    private final Map<UUID, Long> secularLowHpCooldown = new HashMap<>();
    private final Map<UUID, Long> secularEnchantCooldown = new HashMap<>();
    private final Map<UUID, Long> secularFishCooldown = new HashMap<>();
    private final Map<UUID, Long> secularMerchantCooldown = new HashMap<>();
    private final Map<UUID, Long> meditationCooldown = new HashMap<>();
    private final Map<UUID, Location> meditationPending = new HashMap<>();

    private long lastFastAnnouncedDay = -1;
    private boolean lastFastSunsetAnnounced = false;
    private final Random random = new Random();

    private static final String RELIGION_MENU_TITLE = "§6§lВыбор Веры и Пути";
    private static final long FAITH_SWITCH_COOLDOWN_MS = 300_000L; // 5 minutes

    public ReligionModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        this.faithKey = new NamespacedKey(plugin, "player_faith");
        this.pietyKey = new NamespacedKey(plugin, "christian_piety");
        this.secularMeritKey = new NamespacedKey(plugin, "secular_merit");
        this.buddhismKarmaKey = new NamespacedKey(plugin, "buddhism_karma");
        this.faithChosenKey = new NamespacedKey(plugin, "faith_chosen");
        this.faithSwitchAtKey = new NamespacedKey(plugin, "faith_switch_at");
        this.itemKey = plugin.getSpecialItemKey();
        this.christianTempterKey = new NamespacedKey(plugin, "christian_tempter");
        this.chapelTrialKey = new NamespacedKey(plugin, "chapel_temptation");
        loadChurches();
    }

    public Faith getFaith(Player player) {
        String raw = player.getPersistentDataContainer().get(faithKey, PersistentDataType.STRING);
        return Faith.fromString(raw);
    }

    public boolean hasChosenFaith(Player player) {
        return player.getPersistentDataContainer().has(faithChosenKey, PersistentDataType.BYTE);
    }

    public void migrateLegacyFaith(Player player) {
        if (hasChosenFaith(player)) return;
        if (!player.hasPlayedBefore()) return;
        if (getFaith(player) != Faith.NONE) return;
        setFaith(player, Faith.ISLAM);
        player.getPersistentDataContainer().set(faithChosenKey, PersistentDataType.BYTE, (byte) 1);
    }

    public void setFaith(Player player, Faith faith) {
        player.getPersistentDataContainer().set(faithKey, PersistentDataType.STRING, faith.name());
        lastPathActionAt.put(player.getUniqueId(), System.currentTimeMillis());
        plugin.updatePlayerRankDisplay(player);
    }

    public int getPiety(Player player) {
        return player.getPersistentDataContainer().getOrDefault(pietyKey, PersistentDataType.INTEGER, 0);
    }

    public void addPiety(Player player, int delta) {
        int cur = getPiety(player);
        player.getPersistentDataContainer().set(pietyKey, PersistentDataType.INTEGER, cur + delta);
    }

    public void setPiety(Player player, int val) {
        player.getPersistentDataContainer().set(pietyKey, PersistentDataType.INTEGER, val);
    }

    public static int clampSecularMerit(int val) {
        return Math.max(MIN_SECULAR_MERIT, Math.min(MAX_SECULAR_MERIT, val));
    }

    public static String secularRankTitle(int merit) {
        if (merit < 0) return "Изгой";
        if (merit < 25) return "Вольный";
        if (merit < 60) return "Дружинник";
        if (merit < 120) return "Ветеран";
        if (merit < 200) return "Стратег";
        if (merit < 320) return "Воевода";
        if (merit < 480) return "Полководец";
        if (merit < 680) return "Маршал";
        if (merit < 900) return "Верховный Гетман";
        return "Легенда Меча";
    }

    public static String secularRankPrefix(int merit) {
        if (merit < 0) return "§c[Изгой] §f";
        if (merit < 25) return "§7[Вольный] §f";
        if (merit < 60) return "§f[Дружинник] §f";
        if (merit < 120) return "§b[Ветеран] §f";
        if (merit < 200) return "§3[Стратег] §f";
        if (merit < 320) return "§9[Воевода] §f";
        if (merit < 480) return "§6[Полководец] §f";
        if (merit < 680) return "§e§l[Маршал] §f";
        if (merit < 900) return "§d§l[Верховный Гетман] §f";
        return "§6§l✦ [Легенда Меча] §f";
    }

    public static double secularBonusDamage(int merit) {
        if (merit >= 900) return 5.0;
        if (merit >= 680) return 4.0;
        if (merit >= 480) return 3.5;
        if (merit >= 320) return 3.0;
        if (merit >= 200) return 2.5;
        if (merit >= 120) return 2.0;
        if (merit >= 60) return 1.5;
        if (merit >= 25) return 1.0;
        return 0.0;
    }

    public static double secularMonsterDamageMultiplier(int merit) {
        if (merit >= 900) return 0.80;
        if (merit >= 680) return 0.82;
        if (merit >= 480) return 0.85;
        if (merit >= 320) return 0.90;
        return 1.0;
    }

    public static int secularDecayPenalty(int merit) {
        return merit >= 400 ? 2 : 1;
    }

    public static int secularDeathPenalty(int merit, boolean killedByPlayer) {
        if (merit <= 0) return 0;
        if (killedByPlayer) return 4;
        return merit >= 20 ? 2 : 0;
    }

    public static int bossMeritReward(EntityType type) {
        if (type == null) return 0;
        return switch (type) {
            case ENDER_DRAGON -> 40;
            case WITHER -> 35;
            case WARDEN -> 30;
            case ELDER_GUARDIAN -> 12;
            case RAVAGER, EVOKER -> 4;
            default -> 0;
        };
    }

    public int getSecularMerit(Player player) {
        return player.getPersistentDataContainer().getOrDefault(secularMeritKey, PersistentDataType.INTEGER, 0);
    }

    public void addSecularMerit(Player player, int delta) {
        int cur = getSecularMerit(player);
        int next = clampSecularMerit(cur + delta);
        String oldTitle = secularRankTitle(cur);
        String newTitle = secularRankTitle(next);
        player.getPersistentDataContainer().set(secularMeritKey, PersistentDataType.INTEGER, next);
        if (delta > 0 && !oldTitle.equals(newTitle) && next > cur) {
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.15f);
            player.sendMessage("§6§l✦ Новое звание Светского пути: " + secularRankPrefix(next).trim() + " §7(" + next + "/" + MAX_SECULAR_MERIT + ")!");
        }
    }

    public void setSecularMerit(Player player, int val) {
        player.getPersistentDataContainer().set(secularMeritKey, PersistentDataType.INTEGER, clampSecularMerit(val));
    }

    public void awardSecularCityAction(Player player, int delta, String reason, long cooldownMs) {
        if (player == null || getFaith(player) != Faith.SECULAR || delta == 0) return;
        if (cooldownMs > 0L) {
            long now = System.currentTimeMillis();
            if (now - secularMerchantCooldown.getOrDefault(player.getUniqueId(), 0L) < cooldownMs) return;
            secularMerchantCooldown.put(player.getUniqueId(), now);
        }
        markPathAction(player);
        addSecularMerit(player, delta);
        plugin.updatePlayerRankDisplay(player);
        String sign = delta > 0 ? "§a+" + delta : "§c" + delta;
        player.sendActionBar("§b✦ " + reason + " (" + sign + " Доблесть, всего: " + getSecularMerit(player) + "/" + MAX_SECULAR_MERIT + ")");
    }

    public int getKarma(Player player) {
        return player.getPersistentDataContainer().getOrDefault(buddhismKarmaKey, PersistentDataType.INTEGER, 0);
    }

    public void addKarma(Player player, int delta) {
        int next = Math.max(0, Math.min(100, getKarma(player) + delta));
        player.getPersistentDataContainer().set(buddhismKarmaKey, PersistentDataType.INTEGER, next);
    }

    public void setKarma(Player player, int val) {
        player.getPersistentDataContainer().set(buddhismKarmaKey, PersistentDataType.INTEGER,
                Math.max(0, Math.min(100, val)));
    }

    public String getBuddhismRankTitle(int karma) {
        if (karma < 15) return "Ищущий";
        if (karma < 35) return "Мирянин";
        if (karma < 60) return "Созерцатель";
        if (karma < 85) return "Монах";
        if (karma < 100) return "Бодхисаттва";
        return "Просветлённый";
    }

    public String getBuddhismRankPrefix(int karma) {
        if (karma < 15) return "§7[Ищущий] §f";
        if (karma < 35) return "§e[Мирянин] §f";
        if (karma < 60) return "§6[Созерцатель] §f";
        if (karma < 85) return "§a[Монах] §f";
        if (karma < 100) return "§2[Бодхисаттва] §f";
        return "§6§l[Просветлённый] §f";
    }

    public void markPathAction(Player player) {
        lastPathActionAt.put(player.getUniqueId(), System.currentTimeMillis());
    }

    public String getChristianRankTitle(int piety) {
        if (piety < 0) return "Отпавший";
        if (piety < 15) return "Оглашенный";
        if (piety < 35) return "Прихожанин";
        if (piety < 60) return "Праведный";
        if (piety < 90) return "Подвижник";
        return "Святой Старец";
    }

    public String getChristianRankPrefix(int piety) {
        if (piety < 0) return "§c[Отпавший] §f";
        if (piety < 15) return "§7[Оглашенный] §f";
        if (piety < 35) return "§e[Прихожанин] §f";
        if (piety < 60) return "§6[Праведный] §f";
        if (piety < 90) return "§b[Подвижник] §f";
        return "§6§l[Святой Старец] §f";
    }

    public String getSecularRankTitle(int merit) {
        return secularRankTitle(merit);
    }

    public String getSecularRankPrefix(int merit) {
        return secularRankPrefix(merit);
    }

    public boolean isInChurch(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        String world = loc.getWorld().getName();
        for (WorldPoint point : churchLocations) {
            if (point.world().equals(world) && point.distanceSquared(loc.getX(), loc.getY(), loc.getZ()) <= 25.0 * 25.0) {
                return true;
            }
        }
        return false;
    }

    public void addChurchLocation(Location loc) {
        if (loc == null || loc.getWorld() == null) return;
        String world = loc.getWorld().getName();
        int x = loc.getBlockX(), y = loc.getBlockY(), z = loc.getBlockZ();
        for (WorldPoint point : churchLocations) {
            if (point.world().equals(world) && point.isBlock(x, y, z)) return;
        }
        churchLocations.add(new WorldPoint(world, x, y, z));
        saveChurches();
    }

    private void loadChurches() {
        churchLocations.clear();
        for (String raw : plugin.getConfig().getStringList("churches")) {
            WorldPoint point = WorldPoint.parse(raw);
            if (point != null) churchLocations.add(point);
        }
    }

    private void saveChurches() {
        plugin.getConfig().set("churches", churchLocations.stream().map(WorldPoint::serialize).toList());
        plugin.saveConfig();
    }

    public int countPlainMaterial(Player player, Material mat) {
        int total = 0;
        for (ItemStack it : player.getInventory().getStorageContents()) {
            if (it != null && it.getType() == mat && plugin.getSpecialTag(it) == null) {
                total += it.getAmount();
            }
        }
        return total;
    }

    public boolean consumePlainMaterial(Player player, Material mat, int amount) {
        if (countPlainMaterial(player, mat) < amount) return false;
        int remaining = amount;
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack it = contents[i];
            if (it != null && it.getType() == mat && plugin.getSpecialTag(it) == null) {
                int take = Math.min(remaining, it.getAmount());
                if (take >= it.getAmount()) {
                    contents[i] = null;
                } else {
                    it.setAmount(it.getAmount() - take);
                }
                remaining -= take;
            }
        }
        player.getInventory().setStorageContents(contents);
        return remaining == 0;
    }

    public ItemStack createCross() {
        ItemStack item = new ItemStack(Material.GOLD_NUGGET, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§e§lНательный Крестик");
            meta.setLore(Arrays.asList(
                    "§7Христианский оберег (покупается у Отца Серафима).",
                    "§aПри Благочестии ≥ 0 снижает урон от монстров на 20%",
                    "§6(на ранге Праведный +35 — на 25% и может ослабить монстра)."
            ));
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "christian_cross");
            item.setItemMeta(meta);
        }
        plugin.applyItemVisuals(item, "christian_cross");
        return item;
    }

    public ItemStack createKulich() {
        ItemStack item = new ItemStack(Material.PUMPKIN_PIE, 2);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§6§lПасхальный Кулич");
            meta.setLore(Arrays.asList(
                    "§7Праздничная выпечка Отца Серафима.",
                    "§aДаёт Регенерацию и +2 Благочестие (до 25)."));
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "easter_kulich");
            item.setItemMeta(meta);
        }
        plugin.applyItemVisuals(item, "easter_kulich");
        return item;
    }

    public ItemStack createChurchBanner() {
        ItemStack item = new ItemStack(Material.WHITE_BANNER, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§e§lСтяг Церкви (Безопасная зона)");
            meta.setLore(Arrays.asList(
                    "§7Поставь на землю для создания Церкви (радиус 25 бл.).",
                    "§cТребует Христианство и Благочестие ≥ 15!"));
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "church_banner");
            item.setItemMeta(meta);
        }
        plugin.applyItemVisuals(item, "church_banner");
        return item;
    }

    public ItemStack createBibleBook() {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK, 1);
        BookMeta meta = (BookMeta) book.getItemMeta();
        if (meta != null) {
            meta.setTitle("§e§lЕвангелие и Устав Веры");
            meta.setAuthor("Отец Серафим");
            meta.setPages(
                    "§0§lХРИСТИАНСКИЙ ПУТЬ\n§8Путь Милосердия и Поста\n\n1. Свинина разрешена, но в §2Постный день§0 (каждый 3-й) днём запрещено мясо — ешь хлеб, рыбу и плоды.\n2. Без молитвы Благочестие угасает!\n3. Нечистая пища, мат, кража и насилие губят душу (< 0 Отпавший).",
                    "§0§lРАНГИ БЛАГОЧЕСТИЯ\n\n- < 0: Отпавший (Слабость, /prayer penance)\n- 0..14: Оглашенный\n- 15..34: Прихожанин (Стяг Церкви)\n- 35..59: Праведный (Крестик 25% + свет)\n- 60..89: Подвижник (+2 по нежити/Шайтанам)\n- 90+: Святой Старец (/prayer bless)",
                    "§0§lСЛУЖЕНИЕ И ЛАВКА\n\n- §2/prayer§0: +3 в Церкви, +1 вне её.\n- §2/prayer penance§0 (или §2/tawba§0): покаяние через боль.\n- Крестик (6 изум.), Кулич (4 изум.) и Стяг (12 изум.) покупаются ТОЛЬКО у Отца Серафима!\n- Призыв: Аналой + 4 свечи/факела + 4 изум. + книга.",
                    "§0§lСВЕТСКИЙ ПУТЬ\n\nПуть Воли и Меча (без чудес):\n- Угасает без сражений, руды и службы Султанату.\n- Ранги: Вольный -> Дружинник (15) -> Ветеран (35) -> Стратег (65) -> Великий Полководец (100).\n- Преступники (< 0 Изгой) искупают вину в §2/religion redeem§0."
            );
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "christian_bible");
            book.setItemMeta(meta);
        }
        plugin.applyItemVisuals(book, "christian_bible");
        return book;
    }

    public boolean isChristianFastDay(World world) {
        if (world == null || world.getEnvironment() != World.Environment.NORMAL) return false;
        long day = world.getFullTime() / 24000L;
        return day % 3 == 1;
    }

    public void checkFastCycleAndBroadcast() {
        World overworld = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        if (overworld == null || Bukkit.getOnlinePlayers().isEmpty()) return;
        long day = overworld.getFullTime() / 24000L;
        long time = overworld.getTime();
        if (isChristianFastDay(overworld)) {
            if (time < 1200 && lastFastAnnouncedDay != day) {
                lastFastAnnouncedDay = day;
                lastFastSunsetAnnounced = false;
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (getFaith(p) == Faith.CHRISTIANITY) {
                        p.sendMessage("§e§l[ХРИСТИАНСКИЙ ПОСТ] §fСегодня день воздержания! От рассвета до заката ешь только хлеб, рыбу и плоды (мясо запрещено).");
                    }
                }
            } else if (time >= 12000 && time < 13500 && !lastFastSunsetAnnounced) {
                lastFastSunsetAnnounced = true;
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (getFaith(p) == Faith.CHRISTIANITY) {
                        p.sendMessage("§6§l[ВЕЧЕРНЯ] §fСолнце зашло! Пост завершён — первая благочестивая трапеза укрепит Благочестие (+3)!");
                    }
                }
            }
        }
    }

    public void tickChristianAndSecular(Player player, long nowTick) {
        Faith faith = getFaith(player);
        if (faith == Faith.CHRISTIANITY) {
            int piety = getPiety(player);
            if (piety > 0) {
                long lastAct = lastPathActionAt.computeIfAbsent(player.getUniqueId(), k -> nowTick);
                long lastDec = lastPathDecayAt.getOrDefault(player.getUniqueId(), 0L);
                if (plugin.shouldDecayPath(nowTick, lastAct, lastDec)) {
                    lastPathDecayAt.put(player.getUniqueId(), nowTick);
                    addPiety(player, -1);
                    plugin.updatePlayerRankDisplay(player);
                    player.sendMessage("§7[Вера] §fДавно не было молитвы (/prayer) — Благочестие немного снизилось (-1, всего: " + getPiety(player) + ").");
                }
            }
            if (piety < 0) {
                player.sendActionBar("§e✦ Благочестие снижено (" + piety + "). Можешь помолиться: /prayer или /prayer penance");
            } else if (piety >= 90) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 20 * 35, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * 35, 0));
                if (isInChurch(player.getLocation())) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 20, 0));
                }
            }
            // Nightly spiritual tempter outside Church and Mosque
            World w = player.getWorld();
            if (w.getEnvironment() == World.Environment.NORMAL && w.getTime() >= 13500 && w.getTime() <= 22500
                    && !isInChurch(player.getLocation()) && !plugin.isInMosque(player.getLocation())) {
                long lastSp = tempterSpawnCooldown.getOrDefault(player.getUniqueId(), 0L);
                int chance = piety < 15 ? 6 : 12;
                if (nowTick - lastSp >= 180_000L && random.nextInt(chance) == 0) {
                    tempterSpawnCooldown.put(player.getUniqueId(), nowTick);
                    spawnChristianTempterNear(player);
                }
            }
        } else if (faith == Faith.SECULAR) {
            int merit = getSecularMerit(player);
            if (merit > 0) {
                long lastAct = lastPathActionAt.computeIfAbsent(player.getUniqueId(), k -> nowTick);
                long lastDec = lastPathDecayAt.getOrDefault(player.getUniqueId(), 0L);
                if (plugin.shouldDecayPath(nowTick, lastAct, lastDec)) {
                    lastPathDecayAt.put(player.getUniqueId(), nowTick);
                    int dec = secularDecayPenalty(merit);
                    addSecularMerit(player, -dec);
                    plugin.updatePlayerRankDisplay(player);
                    player.sendMessage("§7[Светский путь] §fБез дел и подвигов слава немного угасла (-" + dec + ", всего: "
                            + getSecularMerit(player) + "/" + MAX_SECULAR_MERIT + ").");
                }
            }
            if (merit < 0) {
                player.sendActionBar("§e✦ Доблесть снижена (" + merit + "). Сражайся с монстрами или /religion redeem");
            } else if (merit >= 900) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 20 * 35, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * 35, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 20 * 35, 0));
            } else if (merit >= 680) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 20 * 35, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * 35, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 20 * 35, 0));
            } else if (merit >= 200) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 20 * 35, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * 35, 0));
            }
        } else if (faith == Faith.BUDDHISM) {
            if (getKarma(player) >= 100) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 20 * 35, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * 35, 0));
            }
        }
    }

    private void spawnChristianTempterNear(Player player) {
        Location base = player.getLocation();
        if (plugin.getCityDistrictModule() != null && plugin.getCityDistrictModule().isInOrNearAnyCity(base.getChunk())) {
            return;
        }
        double angle = random.nextDouble() * Math.PI * 2;
        Location spawnLoc = base.clone().add(Math.cos(angle) * 11, 0, Math.sin(angle) * 11);
        int gy = StructureModule.findNaturalGroundY(player.getWorld(), spawnLoc.getBlockX(), spawnLoc.getBlockZ());
        spawnLoc.setY(gy > 0 ? gy + 1 : player.getWorld().getHighestBlockYAt(spawnLoc) + 1);
        if (spawnLoc.getBlock().getLightFromBlocks() >= 8) {
            return;
        }
        if (plugin.getCityDistrictModule() != null && plugin.getCityDistrictModule().isInOrNearAnyCity(spawnLoc.getChunk())) {
            return;
        }

        WitherSkeleton tempter = (WitherSkeleton) player.getWorld().spawnEntity(spawnLoc, EntityType.WITHER_SKELETON);
        tempter.setCustomName("§4§lБес Искуситель");
        tempter.setCustomNameVisible(true);
        if (tempter.getAttribute(Attribute.MAX_HEALTH) != null) {
            tempter.getAttribute(Attribute.MAX_HEALTH).setBaseValue(32.0);
            tempter.setHealth(32.0);
        }
        if (tempter.getEquipment() != null) {
            tempter.getEquipment().setHelmet(new ItemStack(Material.IRON_HELMET));
            tempter.getEquipment().setItemInMainHand(new ItemStack(Material.IRON_SWORD));
            tempter.getEquipment().setHelmetDropChance(0.0f);
            tempter.getEquipment().setItemInMainHandDropChance(0.0f);
        }
        tempter.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 120, 0));
        tempter.getPersistentDataContainer().set(christianTempterKey, PersistentDataType.BYTE, (byte) 1);
        tempter.setTarget(player);
        player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.5f, 1.3f);
        player.sendMessage("§4[Ночное Искушение] §cВо тьме явился Бес Искуситель! Одолей его с Крестиком и молитвой!");
    }

    public boolean isChristianTempter(Entity e) {
        return e != null && e.getPersistentDataContainer().has(christianTempterKey, PersistentDataType.BYTE);
    }

    public void sendPathStatus(Player player) {
        Faith faith = getFaith(player);
        if (faith == Faith.NONE) {
            long deadline = plugin.getFaithDecisionDeadline(player);
            long left = deadline - System.currentTimeMillis();
            player.sendMessage("§8§m----------------------------------------");
            player.sendMessage("§7§lПуть не выбран");
            player.sendMessage("§fТы пока нейтрален: азан, угасание Имана и харам не действуют.");
            if (left > 0) {
                player.sendMessage("§eНа размышление осталось: §f" + formatDuration(left) + " §7(3 игровых дня).");
            } else {
                player.sendMessage("§7Время на размышление истекло, но это не штраф — выбор всегда открыт.");
            }
            player.sendMessage("§2Ислам§7 · §eПравославие§7 · §6Буддизм§7 · §fСветский путь");
            player.sendMessage("§e/religion§7 — открыть выбор. Испытания входа остаются прежними.");
            player.sendMessage("§8§m----------------------------------------");
            return;
        }
        if (faith == Faith.CHRISTIANITY) {
            int piety = getPiety(player);
            player.sendMessage("§8§m----------------------------------------");
            player.sendMessage("§e§lПравославный Путь: §f" + player.getName() + " " + getChristianRankPrefix(piety).trim());
            player.sendMessage("§eБлагочестие: " + (piety >= 0 ? "§a" + piety : "§c" + piety) + " §7| Ранг: §f" + getChristianRankTitle(piety));
            player.sendMessage((piety >= 15 ? "§a✔" : "§7✘") + " §e+15 (Прихожанин): §fПраво ставить Стяг Церкви, усиленная Регенерация от /prayer");
            player.sendMessage((piety >= 35 ? "§a✔" : "§7✘") + " §e+35 (Праведный): §fКрестик снижает урон от монстров на 25% и иногда ослабляет их");
            player.sendMessage((piety >= 60 ? "§a✔" : "§7✘") + " §e+60 (Подвижник): §f+2 урона по нежити, Бесам и Шайтанам; /prayer даёт Сопротивление");
            player.sendMessage((piety >= 90 ? "§a✔" : "§7✘") + " §6+90 (Святой Старец): §fУдача I + Сопротивление I + /prayer bless <ник>");
            player.sendMessage("§7Команды: §f/prayer §7| §f/prayer penance §7| §f/religion priest §7| §f/prayer trial");
            player.sendMessage("§8§m----------------------------------------");
        } else if (faith == Faith.BUDDHISM) {
            int karma = getKarma(player);
            player.sendMessage("§8§m----------------------------------------");
            player.sendMessage("§6§lБуддийский Путь: §f" + player.getName() + " " + getBuddhismRankPrefix(karma).trim());
            player.sendMessage("§6Карма: §f" + karma + " §7| Ранг: §f" + getBuddhismRankTitle(karma));
            player.sendMessage((karma >= 15 ? "§a✔" : "§7✘") + " §e+15 (Мирянин): §fмедитация восстанавливается быстрее; на высоких рангах Карма растёт медленнее");
            player.sendMessage((karma >= 35 ? "§a✔" : "§7✘") + " §6+35 (Созерцатель): §fСопротивление I после медитации");
            player.sendMessage((karma >= 60 ? "§a✔" : "§7✘") + " §a+60 (Монах): §f-20% урона от монстров; медитация даёт короткую защиту двум горожанам рядом");
            player.sendMessage((karma >= 85 ? "§a✔" : "§7✘") + " §2+85 (Бодхисаттва): §fРегенерация II после медитации");
            player.sendMessage((karma >= 100 ? "§a✔" : "§7✘") + " §6+100 (Просветлённый): §fУдача I + Сопротивление I");
            player.sendMessage("§7Команды: §f/meditate §7| §f/religion status");
            player.sendMessage("§8§m----------------------------------------");
        } else if (faith == Faith.SECULAR) {
            int merit = getSecularMerit(player);
            player.sendMessage("§8§m----------------------------------------");
            player.sendMessage("§b§lСветский Путь (Воля и Меч): §f" + player.getName() + " " + getSecularRankPrefix(merit).trim());
            player.sendMessage("§bДоблесть: " + (merit >= 0 ? "§a" + merit : "§c" + merit) + "§7/" + MAX_SECULAR_MERIT + " §8| §7Звание: §f" + getSecularRankTitle(merit));
            player.sendMessage((merit >= 25 ? "§a✔" : "§7✘") + " §f25 (Дружинник): §f+1.0 урон по монстрам, Спешка I при добыче руд");
            player.sendMessage((merit >= 60 ? "§a✔" : "§7✘") + " §b60 (Ветеран): §f-30% перегрева/усталости брони, +1.5 урона");
            player.sendMessage((merit >= 120 ? "§a✔" : "§7✘") + " §3120 (Стратег): §fАвто-Сопротивление при < 8 HP, +2.0 урона");
            player.sendMessage((merit >= 200 ? "§a✔" : "§7✘") + " §9200 (Воевода): §fУдача I + Сопротивление I, +2.5 урона");
            player.sendMessage((merit >= 320 ? "§a✔" : "§7✘") + " §6320 (Полководец): §fБоевой азарт (Скорость I), -10% урона монстров, +3.0 урона");
            player.sendMessage((merit >= 480 ? "§a✔" : "§7✘") + " §e480 (Маршал): §fЗакалка (Сопр. II + Реген I при < 8 HP), -15% урона, +3.5 урона");
            player.sendMessage((merit >= 680 ? "§a✔" : "§7✘") + " §d680 (Верховный Гетман): §fПостоянная Спешка I, -18% урона, +4.0 урона");
            player.sendMessage((merit >= 900 ? "§a✔" : "§7✘") + " §6§l900 (Легенда Меча): §fУдача II, -20% урона, +5.0 урона + 15% Крит-рывок (+4)");
            player.sendMessage("§7Растёт от: §fобороны от штурмов (по вкладу урона), боссов, серий монстров, руд, заказов/развития города, Скупщика, зачарований и рыбалки.");
            player.sendMessage("§7Снимается за: §fсмерть в бою/PvP, убийство мирных жителей/питомцев/големов, провал штурма и долгое бездействие.");
            player.sendMessage("§8§m----------------------------------------");
        } else {
            player.performCommand("halal");
        }
    }

    private String formatDuration(long ms) {
        long totalMinutes = Math.max(0L, ms) / 60_000L;
        long days = totalMinutes / (60L * 24L);
        long hours = (totalMinutes / 60L) % 24L;
        long minutes = totalMinutes % 60L;
        if (days > 0) return days + " дн. " + hours + " ч.";
        if (hours > 0) return hours + " ч. " + minutes + " мин.";
        return minutes + " мин.";
    }

    public boolean handleCommand(CommandSender sender, Command command, String[] args) {
        if (!(sender instanceof Player player)) return false;
        String cmd = command.getName().toLowerCase();
        switch (cmd) {
            case "meditate" -> {
                performMeditation(player);
                return true;
            }
            case "religion" -> {
                if (args.length == 1 && (args[0].equalsIgnoreCase("balance") || args[0].equalsIgnoreCase("баланс"))) {
                    player.sendMessage("§6§lЧетыре пути: выбери то, как хочешь играть");
                    player.sendMessage("§2Ислам: §fзащита от тьмы и ритуалы. У Алима благословение снимает Тьму.");
                    player.sendMessage("§eПравославие: §fлечение и очищение. Начни с часовни: /church find.");
                    player.sendMessage("§6Буддизм: §fстойкость и спокойствие. Медитация защищает своих горожан на высоком ранге.");
                    player.sendMessage("§7Светский путь: §fдобыча, город и оборона. Тарик ждёт первый обоз: /sultan council.");
                    player.sendMessage("§8Тёмная ветка: §7мобильность и краткий всплеск силы, а не постоянный урон.");
                    return true;
                }
                if (args.length > 0 && (args[0].equalsIgnoreCase("status") || args[0].equalsIgnoreCase("rank") || args[0].equalsIgnoreCase("статус"))) {
                    sendPathStatus(player);
                    return true;
                }
                if (args.length > 0 && (args[0].equalsIgnoreCase("redeem") || args[0].equalsIgnoreCase("искупление"))) {
                    performSecularRestitution(player);
                    return true;
                }
                if (args.length > 0 && (args[0].equalsIgnoreCase("priest") || args[0].equalsIgnoreCase("священник"))) {
                    if (args.length > 1 && args[1].equalsIgnoreCase("spawn") && player.hasPermission("kolbidjon.admin")) {
                        plugin.getNpcAiModule().spawnPriestAt(player.getLocation());
                        player.sendMessage("§e[Церковь] §aОтец Серафим призван!");
                    } else {
                        Location nearestChapel = plugin.getStructureModule() != null ? plugin.getStructureModule().findNearestChapel(player.getLocation()) : null;
                        player.sendMessage("§e§l[Отец Серафим] §fКак найти или призвать Священника:");
                        if (nearestChapel != null) {
                            player.sendMessage("§f1. Ближайшая Часовня: §eX=" + nearestChapel.getBlockX() + ", Z=" + nearestChapel.getBlockZ() + " §7(~" + Math.round(nearestChapel.distance(player.getLocation())) + " м)");
                        } else {
                            player.sendMessage("§f1. Ищи §eСеверную Часовню §fв новых чанках (>160 бл. от спавна).");
                        }
                        player.sendMessage("§f2. Либо соверши §eОбряд Призыва§f: поставь §eКафедру (Аналой)§f, окружи с 4 сторон свечами/факелами и кликни ПКМ книгой (или Евангелием) с §e4 изумрудами§f в инвентаре!");
                        if (plugin.getConfig().getBoolean("religion.chapel-temptation-enabled", true)) {
                            player.sendMessage("§73. После загадки колоколов в часовне Серафим расскажет о шёпоте: §f/prayer trial§7.");
                        }
                        if (player.hasPermission("kolbidjon.admin")) {
                            player.sendMessage("§7(OP: призвать прямо сюда — §f/religion priest spawn§7)");
                        }
                    }
                    return true;
                }
                if (args.length > 0 && args[0].equalsIgnoreCase("items")) {
                    if (getFaith(player) != Faith.CHRISTIANITY) {
                        player.sendMessage("§cЕвангелие выдаётся только принявшим Христианство (/religion).");
                        return true;
                    }
                    issueBibleOnly(player);
                    return true;
                }
                openReligionMenu(player);
                return true;
            }
            case "church" -> {
                if (args.length > 0 && args[0].equalsIgnoreCase("find")) {
                    Location nearest = plugin.getStructureModule().findNearestChapel(player.getLocation());
                    if (nearest == null) {
                        player.sendMessage("§7Часовня Серафима в этом мире ещё не найдена. Ищи витражи и колокольню в новых чанках.");
                    } else {
                        player.sendMessage("§eЧасовня Серафима: X=" + nearest.getBlockX() + ", Z=" + nearest.getBlockZ());
                    }
                    return true;
                }
                if (args.length > 0 && args[0].equalsIgnoreCase("chapel")) {
                    if (!player.hasPermission("kolbidjon.admin")) {
                        player.sendMessage("§cСтроить часовню командой может только администратор.");
                    } else if (plugin.getStructureModule().buildPriestChapel(player.getLocation())) {
                        player.sendMessage("§aЧасовня Серафима построена.");
                    } else {
                        player.sendMessage("§eНужна ровная свободная площадка 13×15 на суше, вдали от других построек.");
                    }
                    return true;
                }
                if (!player.hasPermission("kolbidjon.admin")) {
                    player.sendMessage("§cКупи Стяг Церкви у Отца Серафима (12 изумрудов, нужно Благочестие ≥ 15) или попроси админа.");
                    return true;
                }
                if (args.length > 0 && args[0].equalsIgnoreCase("remove")) {
                    Location here = player.getLocation();
                    String world = player.getWorld().getName();
                    churchLocations.removeIf(point -> point.world().equals(world)
                            && point.distanceSquared(here.getX(), here.getY(), here.getZ()) <= 25.0 * 25.0);
                    saveChurches();
                    player.sendMessage("§eБлижайшая зона Церкви удалена.");
                    return true;
                }
                addChurchLocation(player.getLocation().getBlock().getLocation());
                player.playSound(player.getLocation(), Sound.BLOCK_BELL_USE, 1.0f, 1.0f);
                player.sendMessage("§e[Церковь] §fБезопасная зона Церкви (радиус 25 бл.) установлена!");
                return true;
            }
            case "prayer" -> {
                Faith f = getFaith(player);
                if (f == Faith.NONE) {
                    player.sendMessage("§7Ты ещё не выбрал путь. Сначала §e/religion§7, потом молитвы и покаяние.");
                    return true;
                }
                if (f == Faith.ISLAM) {
                    if (args.length == 0) player.performCommand("namaz");
                    else player.sendMessage("§7Для намаза: §f/namaz§7. Твой статус: §f/religion status§7.");
                    return true;
                }
                if (f == Faith.BUDDHISM) {
                    player.sendMessage("§7На Буддийском пути для практики и Кармы используй §f/meditate§7.");
                    return true;
                }
                if (f != Faith.CHRISTIANITY) {
                    player.sendMessage("§7У тебя Светский путь — молитвы не действуют. Статус пути: §f/religion status");
                    return true;
                }
                if (args.length > 0 && (args[0].equalsIgnoreCase("status") || args[0].equalsIgnoreCase("статус"))) {
                    sendPathStatus(player);
                    return true;
                }
                if (args.length > 0 && (args[0].equalsIgnoreCase("trial") || args[0].equalsIgnoreCase("искушение"))) {
                    return handleChapelTrial(player, args);
                }
                if (args.length > 0 && (args[0].equalsIgnoreCase("penance") || args[0].equalsIgnoreCase("покаяние"))) {
                    performChristianPenance(player);
                    return true;
                }
                if (args.length > 1 && (args[0].equalsIgnoreCase("bless") || args[0].equalsIgnoreCase("благословить"))) {
                    int piety = getPiety(player);
                    if (piety < 90) {
                        player.sendMessage("§cБлагословение союзника открывается на ранге Святой Старец (Благочестие ≥ 90, сейчас: " + piety + ").");
                        return true;
                    }
                    Player target = Bukkit.getPlayerExact(args[1]);
                    if (target == null || !target.isOnline()) {
                        player.sendMessage("§cИгрок не найден.");
                        return true;
                    }
                    if (!target.getWorld().equals(player.getWorld()) || target.getLocation().distanceSquared(player.getLocation()) > 24.0 * 24.0) {
                        player.sendMessage("§cСоюзник должен быть рядом (в радиусе 24 блоков)!");
                        return true;
                    }
                    if (target.getUniqueId().equals(player.getUniqueId())) {
                        player.sendMessage("§7Это благословение для другого игрока. Для себя используй §f/prayer§7.");
                        return true;
                    }
                    if (plugin.isShaitanEnvoy(target)) {
                        player.sendMessage("§4[Запрет] §cНельзя благословить Посланника Шайтана!");
                        return true;
                    }
                    long now = System.currentTimeMillis();
                    long last = christianBlessCooldown.getOrDefault(player.getUniqueId(), 0L);
                    if (now - last < 300_000L) {
                        player.sendMessage("§eПерезарядка: §f" + ((300_000L - (now - last)) / 1000L) + " сек.");
                        return true;
                    }
                    christianBlessCooldown.put(player.getUniqueId(), now);
                    markPathAction(player);
                    PathAid.bless(target, PathAid.Blessing.ELDER);
                    target.getWorld().spawnParticle(Particle.END_ROD, target.getLocation().add(0, 1.2, 0), 20, 0.4, 0.5, 0.4, 0.03);
                    target.sendMessage("§e✦ [Благословение Старца] §a" + player.getName() + " §fблагословил тебя!");
                    player.sendMessage("§eТы благословил §f" + target.getName() + "§e: лечение и снятие слабости.");
                    return true;
                }
                long now = System.currentTimeMillis();
                long last = prayerCooldown.getOrDefault(player.getUniqueId(), 0L);
                if (now - last < 240_000L) {
                    player.sendMessage("§eСледующая молитва через §f" + ((240_000L - (now - last)) / 1000L) + " сек.");
                    return true;
                }
                prayerCooldown.put(player.getUniqueId(), now);
                markPathAction(player);
                boolean inChurch = isInChurch(player.getLocation());
                int gain = inChurch ? 3 : 1;
                addPiety(player, gain);
                int piety = getPiety(player);
                plugin.updatePlayerRankDisplay(player);

                int regenSec = piety >= 15 ? 8 : 5;
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * regenSec, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 20 * 30, 0));
                if (piety >= 60) {
                    player.removePotionEffect(PotionEffectType.MINING_FATIGUE);
                    player.removePotionEffect(PotionEffectType.WEAKNESS);
                    player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * 25, 0));
                }
                player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1.3, 0), 20, 0.4, 0.5, 0.4, 0.02);
                player.playSound(player.getLocation(), Sound.BLOCK_BELL_USE, 0.9f, 1.15f);
                player.sendMessage("§e✦ [Молитва" + (inChurch ? " в Церкви" : "") + "] §fГосподь услышал тебя! +" + gain + " Благочестие (Всего: " + piety + ", Ранг: " + getChristianRankTitle(piety) + ")");
                return true;
            }
        }
        return false;
    }

    private void issueBibleOnly(Player player) {
        long now = System.currentTimeMillis();
        long last = bibleCooldown.getOrDefault(player.getUniqueId(), 0L);
        long bibleCd = plugin.getItemCooldownMs("christian_bible", 300.0);
        if (now - last < bibleCd) {
            player.sendMessage("§eЕвангелие можно обновить позже. Осталось: §f" + Math.max(1L, (bibleCd - (now - last)) / 1000L) + " сек.");
            return;
        }
        boolean hasBible = false;
        for (ItemStack it : player.getInventory().getContents()) {
            if ("christian_bible".equals(plugin.getSpecialTag(it))) {
                hasBible = true;
                break;
            }
        }
        bibleCooldown.put(player.getUniqueId(), now);
        if (!hasBible) {
            player.getInventory().addItem(createBibleBook());
            player.sendMessage("§e[Церковь] §fВыдано Евангелие и Устав Веры!");
        } else {
            player.sendMessage("§e[Церковь] §fУ тебя уже есть Евангелие. Крестик (6 изум.), Кулич (4 изум.) и Стяг (12 изум.) покупаются у §eОтца Серафима §7(/religion priest)!");
        }
    }

    private ChapelTemptation.Stage chapelTrialStage(Player player) {
        return ChapelTemptation.restore(player.getPersistentDataContainer().get(chapelTrialKey, PersistentDataType.STRING));
    }

    private void saveChapelTrialStage(Player player, ChapelTemptation.Stage stage) {
        player.getPersistentDataContainer().set(chapelTrialKey, PersistentDataType.STRING, stage.name());
    }

    private boolean handleChapelTrial(Player player, String[] args) {
        if (!plugin.getConfig().getBoolean("religion.chapel-temptation-enabled", true)) {
            player.sendMessage("§7История у колокола отключена настройками мира.");
            return true;
        }
        var action = args.length == 1 ? ChapelTemptation.Action.OPEN
                : args.length == 2 ? ChapelTemptation.command(args[1]) : null;
        if (action == null) {
            player.sendMessage("§7Использование: §f/prayer trial [accept|resist]");
            return true;
        }
        var stage = chapelTrialStage(player);
        switch (stage) {
            case ACCEPTED -> {
                player.sendMessage("§8[Шёпот под колоколом] §7Ты принял дар. Заверши историю через §f/prayer penance§7.");
                return true;
            }
            case RESISTED, REDEEMED -> {
                player.sendMessage("§e[Серафим] §fКолокол молчит. Ты уже прошёл это испытание.");
                return true;
            }
            default -> {}
        }
        Location here = player.getLocation();
        Location chapel = plugin.getStructureModule().findNearestChapel(here);
        if (chapel == null || chapel.distanceSquared(here) > 25.0 * 25.0 || !isInChurch(here)) {
            player.sendMessage("§7Это история часовни Серафима. Узнать дорогу: §f/church find§7.");
            return true;
        }
        String discovery = "discoveries_claimed." + player.getUniqueId() + ".chapel_echo";
        if (!plugin.getConfig().getBoolean(discovery, false)) {
            player.sendMessage("§e[Серафим] §7Сначала послушай колокола и отыщи Эхо Серафима. Записки звонаря лежат на кафедре.");
            return true;
        }

        var next = ChapelTemptation.advance(stage, action);
        if (next != stage) saveChapelTrialStage(player, next);
        if (next == ChapelTemptation.Stage.NEW) {
            player.sendMessage("§7Сначала выслушай предложение: §f/prayer trial§7.");
        } else if (next == ChapelTemptation.Stage.OFFERED) {
            player.sendMessage("§8[Шёпот под колоколом] §7«Звонарь годами точил камень. Я сделаю твои руки быстрее. На минуту. Решай сам».");
            player.sendMessage("§7Принять: §f/prayer trial accept §8(Спешка I на 60 сек., −3 Благочестия).");
            player.sendMessage("§7Отказаться: §f/prayer trial resist §8(+2 Благочестия). Выбор один, веру он не меняет.");
        } else if (next == ChapelTemptation.Stage.ACCEPTED) {
            addPiety(player, -3);
            player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 20 * 60, 0));
            plugin.updatePlayerRankDisplay(player);
            player.sendMessage("§8[Бес Искуситель] §7«Вот видишь: часами молиться не пришлось». Шёпот утих.");
            player.sendMessage("§e[Серафим] §fСделка не перечёркивает твой путь. Если захочешь оставить её позади: §e/prayer penance§f.");
        } else if (next == ChapelTemptation.Stage.RESISTED) {
            addPiety(player, 2);
            markPathAction(player);
            plugin.updatePlayerRankDisplay(player);
            player.sendMessage("§e[Серафим] §fХорошо, что ты услышал не только обещание, но и его цену. §a+2 Благочестия.");
        }
        return true;
    }

    public void performChristianPenance(Player player) {
        if (getFaith(player) != Faith.CHRISTIANITY) {
            player.sendMessage("§7Церковное покаяние относится к Христианству.");
            return;
        }
        long now = System.currentTimeMillis();
        long last = penanceCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < 600_000L) {
            player.sendMessage("§eПокаяние (/prayer penance) доступно раз в 10 минут. Осталось: §f" + ((600_000L - (now - last)) / 1000L) + " сек.");
            return;
        }
        if (penancePending.containsKey(player.getUniqueId())) {
            player.sendMessage("§eТы уже проходишь покаяние, не двигайся!");
            return;
        }
        int piety = getPiety(player);
        if (piety <= -10 && !isInChurch(player.getLocation())) {
            player.sendMessage("§c[Епитимья] §fПри глубоком падении (Благочестие ≤ -10) покаяние нужно начать внутри Церкви!");
            return;
        }
        penanceCooldown.put(player.getUniqueId(), now);
        Location startLoc = player.getLocation().clone();
        penancePending.put(player.getUniqueId(), startLoc);
        player.sendMessage("§e[Покаяние] §fПостой спокойно 5 секунд и очисти душу молитвой...");

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            UUID id = player.getUniqueId();
            if (penancePending.get(id) != startLoc) return;
            Location saved = penancePending.remove(id);
            if (getFaith(player) != Faith.CHRISTIANITY) return;
            if (saved == null || !player.isOnline() || player.isDead()) return;
            if (!saved.getWorld().equals(player.getWorld()) || player.getLocation().distanceSquared(saved) > 0.4) {
                player.sendMessage("§c[Покаяние] Ты сдвинулся с места — покаяние не принято!");
                return;
            }
            int cur = getPiety(player);
            if (cur < 0) {
                setPiety(player, Math.min(0, cur + 5));
            } else {
                addPiety(player, 2);
            }
            markPathAction(player);
            plugin.updatePlayerRankDisplay(player);
            player.playSound(player.getLocation(), Sound.BLOCK_BELL_USE, 1.0f, 1.0f);
            player.sendMessage("§e✦ [Прощение] §aТвоё покаяние принято! Благочестие: §f" + getPiety(player));
            var trialStage = chapelTrialStage(player);
            var revised = ChapelTemptation.advance(trialStage, ChapelTemptation.Action.PENANCE);
            if (revised != trialStage) {
                saveChapelTrialStage(player, revised);
                player.sendMessage("§e[Серафим] §fШёпот под колоколом больше тебя не тревожит.");
            }
        }, 20L * 5);
    }

    public void performMeditation(Player player) {
        if (getFaith(player) != Faith.BUDDHISM) {
            player.sendMessage("§7Медитация относится к Буддийскому пути. Выбери его через §e/religion§7.");
            return;
        }
        long now = System.currentTimeMillis();
        long cooldownMs = PathBalance.meditationCooldownSeconds(
                plugin.getConfig().getInt("buddhism.meditation-cooldown-seconds", 120), getKarma(player)) * 1000L;
        long last = meditationCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < cooldownMs) {
            long left = (cooldownMs - (now - last)) / 1000L;
            player.sendMessage("§6[Медитация] §7Сначала выдохни: ещё §f" + Math.max(1, left) + " сек.");
            return;
        }
        if (meditationPending.containsKey(player.getUniqueId())) {
            player.sendMessage("§6[Медитация] §7Ты уже сидишь. Не двигайся.");
            return;
        }
        meditationCooldown.put(player.getUniqueId(), now);
        Location start = player.getLocation().clone();
        meditationPending.put(player.getUniqueId(), start);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20 * 9, 2));
        player.sendMessage("§6[Медитация] §7Сядь неподвижно на §f8 секунд§7 и отпусти мысли...");
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            UUID id = player.getUniqueId();
            if (meditationPending.get(id) != start) return;
            Location saved = meditationPending.remove(id);
            if (getFaith(player) != Faith.BUDDHISM) return;
            if (saved == null || !player.isOnline() || player.isDead()) return;
            if (!saved.getWorld().equals(player.getWorld()) || player.getLocation().distanceSquared(saved) > 0.4) {
                meditationCooldown.remove(player.getUniqueId());
                player.sendMessage("§c[Медитация] §7Ты сдвинулся — созерцание прервано.");
                return;
            }
            int gain = PathBalance.meditationGain(
                    plugin.getConfig().getInt("buddhism.karma-per-meditation", 5), getKarma(player));
            addKarma(player, gain);
            int karma = getKarma(player);
            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 6, 0));
            if (karma >= 35) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * 10, 0));
            }
            if (karma >= 60 && plugin.getSultanateModule() != null) {
                var allies = PathAid.nearestCityAllies(player, player.getWorld().getPlayers(),
                        other -> plugin.getSultanateModule().shareCity(player, other), plugin::isShaitanEnvoy);
                for (Player ally : allies) {
                    ally.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * 6, 0));
                    ally.sendActionBar("§6✦ Спокойствие созерцателя помогло тебе собраться.");
                }
            }
            if (karma >= 85) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 8, 1));
            }
            markPathAction(player);
            plugin.updatePlayerRankDisplay(player);
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 0.7f);
            player.sendMessage("§6✦ [Созерцание] §fКарма: §6" + karma + " §7(" + getBuddhismRankTitle(karma) + ").");
        }, 20L * 8);
    }

    public void performSecularRestitution(Player player) {
        if (getFaith(player) != Faith.SECULAR) {
            player.sendMessage("§7Гражданское искупление относится к Светскому пути.");
            return;
        }
        int merit = getSecularMerit(player);
        if (merit >= 0) {
            player.sendMessage("§aТвоя честь перед Султанатом чиста (Доблесть: " + merit + ").");
            return;
        }
        if (penancePending.containsKey(player.getUniqueId())) {
            player.sendMessage("§eТы уже проходишь наказание, не двигайся!");
            return;
        }
        if (countPlainMaterial(player, Material.EMERALD) < 2) {
            player.sendMessage("§c[Суд Султаната] §fДля восстановления чести нужен символический штраф §e2 изумруда §f(либо побеждай монстров).");
            return;
        }
        Location startLoc = player.getLocation().clone();
        penancePending.put(player.getUniqueId(), startLoc);
        player.sendMessage("§7[Суд] §fОстанься на месте 4 секунды для уплаты штрафа (2 изумруда)...");

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            UUID id = player.getUniqueId();
            if (penancePending.get(id) != startLoc) return;
            Location saved = penancePending.remove(id);
            if (getFaith(player) != Faith.SECULAR) return;
            if (saved == null || !player.isOnline() || player.isDead()) return;
            if (!saved.getWorld().equals(player.getWorld()) || player.getLocation().distanceSquared(saved) > 0.4) {
                player.sendMessage("§c[Суд] Ты сдвинулся с места — процедура прервана.");
                return;
            }
            if (getSecularMerit(player) >= 0) return;
            if (countPlainMaterial(player, Material.EMERALD) < 2) {
                player.sendMessage("§c[Суд] Штраф не уплачен: не хватает 2 изумрудов.");
                return;
            }
            consumePlainMaterial(player, Material.EMERALD, 2);
            setSecularMerit(player, Math.min(0, getSecularMerit(player) + 5));
            markPathAction(player);
            plugin.updatePlayerRankDisplay(player);
            player.playSound(player.getLocation(), Sound.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1.0f, 0.9f);
            player.sendMessage("§a[Честь восстановлена] §fШтраф принят! Доблесть: §e" + getSecularMerit(player));
        }, 20L * 4);
    }

    public void openReligionMenu(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, RELIGION_MENU_TITLE);
        ItemStack glass = plugin.menuIcon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 27; i++) inv.setItem(i, glass);

        Faith cur = getFaith(player);
        String rankSummary = switch (cur) {
            case NONE -> "путь не выбран";
            case ISLAM -> "Иман: " + plugin.getIman(player);
            case CHRISTIANITY -> getChristianRankTitle(getPiety(player)) + " (" + getPiety(player) + ")";
            case BUDDHISM -> getBuddhismRankTitle(getKarma(player)) + " (" + getKarma(player) + ")";
            case SECULAR -> getSecularRankTitle(getSecularMerit(player)) + " (" + getSecularMerit(player) + ")";
        };
        inv.setItem(4, plugin.menuIcon(Material.NETHER_STAR, "§b§lТвой Текущий Путь и Прогресс",
                "§7Путь: " + cur.getDisplay(),
                "§7Ранг: §f" + rankSummary,
                "§eНажми для подробного списка рангов (/religion status)"));

        inv.setItem(10, plugin.menuIcon(Material.EMERALD, "§2§lИслам (Путь Мира и Молитвы)" + (cur == Faith.ISLAM ? " §a[АКТИВНО]" : ""),
                "§7- Намаз, Мечети, Рамадан, Коран, Тасбих",
                "§7- Спокойное соблюдение традиций без жёстких кар",
                "§7- Ветка Света (+100 Алим) и Тьмы Шайтана (-100)",
                "§eПодношение: §f2 изумруда",
                "§eНажми, чтобы принять Ислам"));
        inv.setItem(12, plugin.menuIcon(Material.GOLD_INGOT, "§e§lПравославие (Путь Милосердия)" + (cur == Faith.CHRISTIANITY ? " §a[АКТИВНО]" : ""),
                "§7- Свинина разрешена, в Постный день — без мяса",
                "§7- Молитвы, бесы ночью, ранги до +90",
                "§7- Крестик/Кулич/Стяг покупаются у Отца Серафима",
                "§eПодношение: §f2 изумруда, 1 хлеб",
                "§eНажми, чтобы принять Православие"));
        inv.setItem(14, plugin.menuIcon(Material.LILY_PAD, "§6§lБуддизм (Срединный путь)" + (cur == Faith.BUDDHISM ? " §a[АКТИВНО]" : ""),
                "§7- Созерцание, карма и отказ от крайностей",
                "§7- /meditate: стоять неподвижно, получать Карму и Регенерацию",
                "§7- С ростом Кармы — защита от монстров и внутренний покой",
                "§eПодношение: §f2 изумруда, 1 кувшинка",
                "§eНажми, чтобы принять Буддизм"));
        inv.setItem(16, plugin.menuIcon(Material.IRON_PICKAXE, "§f§lСветский путь (Воля и Меч)" + (cur == Faith.SECULAR ? " §a[АКТИВНО]" : ""),
                "§7- Без чудес и молитв; рост Доблести боем, рудой и городом",
                "§7- Свободный выбор без религиозных ограничений",
                "§aВход свободный (бесплатно)",
                "§eНажми, чтобы принять Светский путь"));
        if (cur == Faith.CHRISTIANITY) {
            inv.setItem(22, plugin.menuIcon(Material.WRITTEN_BOOK, "§e§lПолучить Евангелие",
                    "§7Выдаёт/обновляет §eЕвангелие§7 (откат 5 мин).",
                    "§7Крестик, Кулич и Стяг — у Отца Серафима (§f/religion priest§7)."));
        } else if (cur == Faith.ISLAM) {
            inv.setItem(22, plugin.menuIcon(Material.WRITTEN_BOOK, "§2§lПолучить Коран и Учебник",
                    "§7Выдаёт священные книги, если их нет в инвентаре."));
        } else {
            inv.setItem(22, plugin.menuIcon(Material.ARROW, "§7← Вернуться в Главное меню (/guide)",
                    "§8Открыть общий хаб сервера"));
        }

        player.openInventory(inv);
    }

    private List<String> checkIslamInitiationMissing(Player p) {
        List<String> miss = new ArrayList<>();
        if (countPlainMaterial(p, Material.EMERALD) < 2) miss.add("2 изумруда");
        return miss;
    }

    private List<String> checkChristianInitiationMissing(Player p) {
        List<String> miss = new ArrayList<>();
        if (countPlainMaterial(p, Material.EMERALD) < 2) miss.add("2 изумруда");
        if (countPlainMaterial(p, Material.BREAD) < 1) miss.add("1 хлеб");
        return miss;
    }

    private List<String> checkSecularInitiationMissing(Player p) {
        return List.of();
    }

    private List<String> checkBuddhismInitiationMissing(Player p) {
        List<String> miss = new ArrayList<>();
        if (countPlainMaterial(p, Material.EMERALD) < 2) miss.add("2 изумруда");
        if (countPlainMaterial(p, Material.LILY_PAD) < 1) miss.add("1 кувшинка");
        return miss;
    }

    public List<String> checkDarkRenounceMissing(Player p) {
        List<String> miss = new ArrayList<>();
        if (plugin.hasHolyItemInInventory(p)) miss.add("убрать все святые предметы");
        if (countPlainMaterial(p, Material.COPPER_INGOT) < 8) miss.add("8 медных слитков");
        if (countPlainMaterial(p, Material.ROTTEN_FLESH) < 4) miss.add("4 гнилой плоти");
        if (p.getLevel() < 5) miss.add("5+ ур. опыта");
        return miss;
    }

    public List<String> checkDarkPactMissing(Player p) {
        List<String> miss = new ArrayList<>();
        if (plugin.hasHolyItemInInventory(p)) miss.add("убрать все святые предметы");
        if (countPlainMaterial(p, Material.COPPER_INGOT) < 12) miss.add("12 медных слитков");
        if (countPlainMaterial(p, Material.ROTTEN_FLESH) < 4) miss.add("4 гнилой плоти");
        if (countPlainMaterial(p, Material.SPIDER_EYE) < 2) miss.add("2 паучьих глаза");
        if (countPlainMaterial(p, Material.BONE) < 2) miss.add("2 кости");
        if (p.getLevel() < 6) miss.add("6+ ур. опыта");
        if (p.getHealth() <= 10.0) miss.add("более 10 HP здоровья для кровавой жертвы");
        return miss;
    }

    public String checkNegativeStandingLock(Player player, Faith cur) {
        return null;
    }

    public boolean initiateFaith(Player player, Faith target) {
        if (!canSwitchFaith(player, target)) return false;
        setFaith(player, target);
        if (target == Faith.ISLAM) {
            plugin.giveIslamicStarterBooksIfMissing(player);
        } else if (target == Faith.CHRISTIANITY) {
            boolean hasBible = false;
            for (ItemStack it : player.getInventory().getContents()) {
                if ("christian_bible".equals(plugin.getSpecialTag(it))) {
                    hasBible = true;
                    break;
                }
            }
            if (!hasBible) {
                player.getInventory().addItem(createBibleBook());
            }
        }
        return true;
    }

    private boolean canSwitchFaith(Player player, Faith target) {
        Faith cur = getFaith(player);
        if (cur == target) {
            player.sendMessage("§eТы уже следуешь этому пути!");
            return false;
        }
        String lockMsg = checkNegativeStandingLock(player, cur);
        if (lockMsg != null) {
            player.sendMessage(lockMsg);
            return false;
        }
        long now = System.currentTimeMillis();
        boolean alreadyChosen = player.getPersistentDataContainer().has(faithChosenKey, PersistentDataType.BYTE);
        long lastSwitch = player.getPersistentDataContainer().getOrDefault(faithSwitchAtKey, PersistentDataType.LONG, 0L);
        if (alreadyChosen && now - lastSwitch < FAITH_SWITCH_COOLDOWN_MS) {
            long minLeft = Math.max(1, (FAITH_SWITCH_COOLDOWN_MS - (now - lastSwitch)) / 60_000L);
            player.sendMessage("§cСменить веру можно раз в 5 минут! Осталось ~§f" + minLeft + " мин.");
            return false;
        }

        List<String> missing = switch (target) {
            case NONE -> List.of();
            case ISLAM -> checkIslamInitiationMissing(player);
            case CHRISTIANITY -> checkChristianInitiationMissing(player);
            case BUDDHISM -> checkBuddhismInitiationMissing(player);
            case SECULAR -> checkSecularInitiationMissing(player);
        };
        if (!missing.isEmpty()) {
            player.sendMessage("§e[Выбор пути] §fДля вступления не хватает: §e" + String.join(", ", missing) + "§f.");
            return false;
        }

        switch (target) {
            case ISLAM -> consumePlainMaterial(player, Material.EMERALD, 2);
            case CHRISTIANITY -> {
                consumePlainMaterial(player, Material.EMERALD, 2);
                consumePlainMaterial(player, Material.BREAD, 1);
            }
            case BUDDHISM -> {
                consumePlainMaterial(player, Material.EMERALD, 2);
                consumePlainMaterial(player, Material.LILY_PAD, 1);
            }
            case SECULAR, NONE -> { }
        }

        player.getPersistentDataContainer().set(faithChosenKey, PersistentDataType.BYTE, (byte) 1);
        player.getPersistentDataContainer().set(faithSwitchAtKey, PersistentDataType.LONG, now);
        return true;
    }

    public String getInitiationStatusForAi(Player player, NpcAiModule.NpcPersona persona) {
        Faith cur = getFaith(player);
        int iman = plugin.getIman(player);
        int piety = getPiety(player);
        int merit = getSecularMerit(player);
        long now = System.currentTimeMillis();
        boolean alreadyChosen = player.getPersistentDataContainer().has(faithChosenKey, PersistentDataType.BYTE);
        long lastSwitch = player.getPersistentDataContainer().getOrDefault(faithSwitchAtKey, PersistentDataType.LONG, 0L);
        boolean onCooldown = alreadyChosen && (now - lastSwitch < FAITH_SWITCH_COOLDOWN_MS);
        long minLeft = onCooldown ? Math.max(1, (FAITH_SWITCH_COOLDOWN_MS - (now - lastSwitch)) / 60_000L) : 0;

        return switch (persona) {
            case KOLBIDJON -> {
                if (cur == Faith.ISLAM) {
                    yield iman < 0
                            ? "УЖЕ В ИСЛАМЕ, НО В ГРЕХЕ/ТЬМЕ (Иман=" + iman + "). Посвящение не нужно — строго наставь на покаяние /tawba! Не выводи [[INITIATE]]."
                            : "УЖЕ В ИСЛАМЕ (Иман=" + iman + "). Посвящение не нужно — наставь на укрепление веры (/namaz, /quran, /zakat, пост Рамадана). Не выводи [[INITIATE]].";
                }
                if (cur == Faith.CHRISTIANITY && piety < 0) {
                    yield "ЗАПРЕЩЕНО ПОСВЯЩАТЬ (у игрока Благочестие=" + piety + " < 0; пусть сначала покается /prayer penance). Не выводи [[INITIATE]].";
                }
                if (cur == Faith.SECULAR && merit < 0) {
                    yield "ЗАПРЕЩЕНО ПОСВЯЩАТЬ (у игрока Светская Доблесть=" + merit + " < 0 — Изгой; пусть сначала восстановит честь /religion redeem). Не выводи [[INITIATE]].";
                }
                if (onCooldown) {
                    yield "ОТКАТ СМЕНЫ ВЕРЫ (осталось ~" + minLeft + " мин). Пока нельзя посвятить — не выводи [[INITIATE]].";
                }
                List<String> miss = checkIslamInitiationMissing(player);
                if (!miss.isEmpty()) {
                    yield "ИСПЫТАНИЕ ИСЛАМА НЕ ПРОЙДЕНО (не хватает: " + String.join(", ", miss) + "). Чётко откажи и перечисли недостающее — не выводи [[INITIATE]].";
                }
                yield "МОЖНО ПОСВЯТИТЬ В ИСЛАМ (все испытания пройдены; если игрок прямо попросит принять Ислам/посвятить в веру сейчас — добавь в самый конец ответа [[INITIATE]]).";
            }
            case PRIEST -> {
                if (cur == Faith.CHRISTIANITY) {
                    yield "УЖЕ ХРИСТИАНИН (Благочестие=" + piety + ", ранг=" + getChristianRankTitle(piety) + "). Посвящение не нужно — наставь на /prayer, пост, крестик и епитимью /prayer penance. Не выводи [[INITIATE]].";
                }
                if (cur == Faith.ISLAM && iman < 0) {
                    yield "ЗАПРЕЩЕНО ПОСВЯЩАТЬ (у игрока Иман=" + iman + " < 0; нельзя бежать от грехов без /tawba). Не выводи [[INITIATE]].";
                }
                if (cur == Faith.SECULAR && merit < 0) {
                    yield "ЗАПРЕЩЕНО ПОСВЯЩАТЬ (у игрока Доблесть=" + merit + " < 0 — Изгой; сначала искупи вину /religion redeem). Не выводи [[INITIATE]].";
                }
                if (onCooldown) {
                    yield "ОТКАТ СМЕНЫ ВЕРЫ (осталось ~" + minLeft + " мин). Пока нельзя посвятить — не выводи [[INITIATE]].";
                }
                List<String> miss = checkChristianInitiationMissing(player);
                if (!miss.isEmpty()) {
                    yield "ИСПЫТАНИЕ КРЕЩЕНИЯ НЕ ПРОЙДЕНО (не хватает: " + String.join(", ", miss) + "). Чётко откажи и перечисли недостающее — не выводи [[INITIATE]].";
                }
                yield "МОЖНО КРЕСТИТЬ И ПОСВЯТИТЬ В ХРИСТИАНСТВО (все испытания пройдены; если игрок прямо попросит крестить/посвятить сейчас — добавь в самый конец ответа [[INITIATE]]).";
            }
            case ADVISOR -> {
                if (cur == Faith.SECULAR) {
                    yield "УЖЕ НА СВЕТСКОМ ПУТИ (Доблесть=" + merit + ", звание=" + getSecularRankTitle(merit) + "). Посвящение не нужно — консультируй по Султанату, броне и добыче доблести. Не выводи [[INITIATE]].";
                }
                if (cur == Faith.ISLAM && iman < 0) {
                    yield "ЗАПРЕЩЕНО (Иман=" + iman + " < 0; закон не позволяет сбежать от проклятия без /tawba). Не выводи [[INITIATE]].";
                }
                if (cur == Faith.CHRISTIANITY && piety < 0) {
                    yield "ЗАПРЕЩЕНО (Благочестие=" + piety + " < 0; нельзя сбежать от отпадения без /prayer penance). Не выводи [[INITIATE]].";
                }
                if (onCooldown) {
                    yield "ОТКАТ СМЕНЫ ВЕРЫ (осталось ~" + minLeft + " мин). Пока нельзя оформить грамоту — не выводи [[INITIATE]].";
                }
                List<String> miss = checkSecularInitiationMissing(player);
                if (!miss.isEmpty()) {
                    yield "ИСПЫТАНИЕ СВЕТСКОЙ ГРАМОТЫ НЕ ПРОЙДЕНО (не хватает: " + String.join(", ", miss) + "). Строго откажи и перечисли требования — не выводи [[INITIATE]].";
                }
                yield "МОЖНО ОФОРМИТЬ СВЕТСКУЮ ГРАМОТУ (все испытания зрелости пройдены; если игрок прямо попросит перейти на светский путь — добавь в самый конец ответа [[INITIATE]]).";
            }
            case APOSTATE -> {
                if (plugin.isShaitanEnvoy(player)) {
                    yield "УЖЕ ПОСЛАННИК ШАЙТАНА (Иман=" + iman + "). Наставляй по Тёмному пути и медной лавке. Не выводи [[INITIATE]].";
                }
                if (cur != Faith.ISLAM) {
                    if (cur == Faith.CHRISTIANITY && piety < 0) {
                        yield "ЗАПРЕЩЕНО ОТРЕЧЕНИЕ (Благочестие=" + piety + " < 0 — Отпавший; пусть сначала искупит вину через /prayer penance). Не выводи [[INITIATE]].";
                    }
                    if (cur == Faith.SECULAR && merit < 0) {
                        yield "ЗАПРЕЩЕНО ОТРЕЧЕНИЕ (Доблесть=" + merit + " < 0 — Изгой; пусть сначала восстановит честь /religion redeem). Не выводи [[INITIATE]].";
                    }
                    if (onCooldown) {
                        yield "ОТКАТ СМЕНЫ ВЕРЫ (осталось ~" + minLeft + " мин). Не выводи [[INITIATE]].";
                    }
                    List<String> miss = checkDarkRenounceMissing(player);
                    if (!miss.isEmpty()) {
                        yield "ПЕРВЫЙ ШАГ ОТРЕЧЕНИЯ НЕ ГОТОВ (не хватает: " + String.join(", ", miss) + "). Объясни, что сначала нужно отречься от прошлой веры (это даст лишь Иман=-5 Грешник, НЕ сразу Посланника -20). Не выводи [[INITIATE]].";
                    }
                    yield "МОЖНО ПРИНЯТЬ ПЕРВОЕ ОТРЕЧЕНИЕ ОТ СВЕТА (переведёт в Ислам с Иман=-5 как Грешника; до Посланника -20 ещё понадобится пасть и совершить кровавый ритуал! Если игрок просит отречься прямо сейчас — добавь [[INITIATE]]).";
                }
                if (iman > -5) {
                    yield "ДУША ЕЩЁ СЛИШКОМ ЧИСТА (Иман=" + iman + ", нужно ≤ -5). Нельзя прыгнуть в Посланники Шайтана с чистой душой! Вели игроку сначала согрешить и пасть до Иман ≤ -5. Не выводи [[INITIATE]].";
                }
                List<String> miss = checkDarkPactMissing(player);
                if (!miss.isEmpty()) {
                    yield "КРОВАВЫЙ РИТУАЛ БЕЗДНЫ НЕ ГОТОВ (не хватает: " + String.join(", ", miss) + "). Перечисли недостающие жертвы для ритуала — не выводи [[INITIATE]].";
                }
                yield "МОЖНО СКРЕПИТЬ КЛЯТВУ ШАЙТАНУ КРОВЬЮ (Иман=" + iman + " ≤ -5 и все жертвы принесены; если игрок прямо просит принять печать Иблиса — добавь в самый конец [[INITIATE]]).";
            }
            default -> "Не применимо.";
        };
    }

    public void tryInitiateViaNpc(Player player, NpcAiModule.NpcPersona persona) {
        switch (persona) {
            case KOLBIDJON -> {
                if (!canSwitchFaith(player, Faith.ISLAM)) return;
                setFaith(player, Faith.ISLAM);
                plugin.giveIslamicStarterBooksIfMissing(player);
                player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1.3, 0), 30, 0.5, 0.7, 0.5, 0.04);
                player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.2f);
                player.sendMessage("§2§l[Посвящение в Ислам] §aКолбиджон принял твоё испытание и Шахаду! (§f/namaz, /quran, /pillars§a)");
            }
            case PRIEST -> {
                if (!canSwitchFaith(player, Faith.CHRISTIANITY)) return;
                setFaith(player, Faith.CHRISTIANITY);
                boolean hasBible = false;
                for (ItemStack it : player.getInventory().getContents()) {
                    if ("christian_bible".equals(plugin.getSpecialTag(it))) {
                        hasBible = true;
                        break;
                    }
                }
                if (!hasBible) {
                    player.getInventory().addItem(createBibleBook());
                }
                player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1.3, 0), 30, 0.5, 0.7, 0.5, 0.04);
                player.playSound(player.getLocation(), Sound.BLOCK_BELL_USE, 1.0f, 1.15f);
                player.sendMessage("§e§l[Крещение] §aОтец Серафим принял твоё испытание и благословил тебя! (§f/prayer, /religion status§a)");
            }
            case ADVISOR -> {
                if (!canSwitchFaith(player, Faith.SECULAR)) return;
                setFaith(player, Faith.SECULAR);
                player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1.3, 0), 20, 0.5, 0.5, 0.5);
                player.playSound(player.getLocation(), Sound.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1.0f, 1.0f);
                player.sendMessage("§b§l[Светская грамота] §fМагистр Тарик проверил твою доблесть, принял дань и утвердил Светский путь! (§f/religion status§f)");
            }
            case APOSTATE -> {
                if (plugin.isShaitanEnvoy(player)) return;
                if (getFaith(player) != Faith.ISLAM) {
                    String lockMsg = checkNegativeStandingLock(player, getFaith(player));
                    if (lockMsg != null) {
                        player.sendMessage(lockMsg);
                        return;
                    }
                    long now = System.currentTimeMillis();
                    boolean alreadyChosen = player.getPersistentDataContainer().has(faithChosenKey, PersistentDataType.BYTE);
                    long lastSwitch = player.getPersistentDataContainer().getOrDefault(faithSwitchAtKey, PersistentDataType.LONG, 0L);
                    if (alreadyChosen && now - lastSwitch < FAITH_SWITCH_COOLDOWN_MS) {
                        long minLeft = Math.max(1, (FAITH_SWITCH_COOLDOWN_MS - (now - lastSwitch)) / 60_000L);
                        player.sendMessage("§cСменить путь можно раз в 5 минут! Осталось ~§f" + minLeft + " мин.");
                        return;
                    }
                    List<String> miss = checkDarkRenounceMissing(player);
                    if (!miss.isEmpty()) {
                        player.sendMessage("§4[Отречение] §cЧтобы отречься от прежней веры, нужно: §e" + String.join(", ", miss));
                        return;
                    }
                    consumePlainMaterial(player, Material.COPPER_INGOT, 8);
                    consumePlainMaterial(player, Material.ROTTEN_FLESH, 4);
                    player.setLevel(Math.max(0, player.getLevel() - 3));
                    player.getPersistentDataContainer().set(faithChosenKey, PersistentDataType.BYTE, (byte) 1);
                    player.getPersistentDataContainer().set(faithSwitchAtKey, PersistentDataType.LONG, now);
                    setFaith(player, Faith.ISLAM);
                    plugin.renounceLightToDark(player);
                    return;
                }
                plugin.initiateDarkPact(player);
            }
            default -> { }
        }
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!RELIGION_MENU_TITLE.equals(event.getView().getTitle())) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        int slot = event.getRawSlot();
        if (slot == 4) {
            player.closeInventory();
            sendPathStatus(player);
        } else if (slot == 10) {
            if (!canSwitchFaith(player, Faith.ISLAM)) return;
            setFaith(player, Faith.ISLAM);
            plugin.giveIslamicStarterBooksIfMissing(player);
            player.closeInventory();
            player.sendTitle("§2✦ Ислам ✦", "§7Путь Мира и Молитвы выбран", 10, 55, 15);
            player.sendMessage("§2[Религия] §aТы выбрал путь Ислама! (§f/namaz, /quran, /halal§a)");
        } else if (slot == 12) {
            if (!canSwitchFaith(player, Faith.CHRISTIANITY)) return;
            setFaith(player, Faith.CHRISTIANITY);
            boolean hasBible = false;
            for (ItemStack it : player.getInventory().getContents()) {
                if ("christian_bible".equals(plugin.getSpecialTag(it))) {
                    hasBible = true;
                    break;
                }
            }
            if (!hasBible) player.getInventory().addItem(createBibleBook());
            player.closeInventory();
            player.playSound(player.getLocation(), Sound.BLOCK_BELL_USE, 0.9f, 1.1f);
            player.sendTitle("§e✦ Православие ✦", "§7Путь Милосердия выбран", 10, 55, 15);
            player.sendMessage("§e[Религия] §aТы выбрал Православный путь! (§f/prayer, /religion priest§a)");
        } else if (slot == 14) {
            if (!canSwitchFaith(player, Faith.BUDDHISM)) return;
            setFaith(player, Faith.BUDDHISM);
            player.closeInventory();
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 0.7f);
            player.sendTitle("§6✦ Буддизм ✦", "§7Срединный путь выбран", 10, 55, 15);
            player.sendMessage("§6[Религия] §aТы выбрал Буддизм — Срединный путь. Созерцай: §f/meditate§a, статус: §f/religion status§a.");
        } else if (slot == 16) {
            if (!canSwitchFaith(player, Faith.SECULAR)) return;
            setFaith(player, Faith.SECULAR);
            player.closeInventory();
            player.sendTitle("§f✦ Светский путь ✦", "§7Путь воли и меча выбран", 10, 55, 15);
            player.sendMessage("§7[Религия] §fТы выбрал Светский путь — путь воли и меча! (§f/religion status§f)");
        } else if (slot == 22) {
            Faith cur = getFaith(player);
            if (cur == Faith.CHRISTIANITY) {
                player.closeInventory();
                issueBibleOnly(player);
            } else if (cur == Faith.ISLAM) {
                player.closeInventory();
                plugin.giveIslamicStarterBooksIfMissing(player);
                player.sendMessage("§2[Религия] §aСвященные книги выданы!");
            } else if (plugin.getMysteryModule() != null) {
                plugin.getMysteryModule().openGuideMenu(player);
            } else {
                player.closeInventory();
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onInteractPriestAltar(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        Block b = event.getClickedBlock();
        if (b.getType() != Material.LECTERN) return;

        ItemStack held = event.getItem();
        String tag = plugin.getSpecialTag(held);
        boolean isBible = "christian_bible".equals(tag);
        boolean isPlainBook = held != null && held.getType() == Material.BOOK && tag == null;
        if (!isBible && !isPlainBook) return;

        boolean hasCandles = isPriestAltarLight(b.getRelative(1, 0, 0))
                && isPriestAltarLight(b.getRelative(-1, 0, 0))
                && isPriestAltarLight(b.getRelative(0, 0, 1))
                && isPriestAltarLight(b.getRelative(0, 0, -1));
        if (!hasCandles) return;

        event.setCancelled(true);
        Player player = event.getPlayer();
        if (plugin.getNpcAiModule() != null && plugin.getNpcAiModule().hasNearbyPriest(b.getLocation(), 80.0)) {
            player.sendMessage("§e[Обряд] §fОтец Серафим уже находится неподалёку!");
            return;
        }
        if (countPlainMaterial(player, Material.EMERALD) < 4) {
            player.sendMessage("§c[Обряд] Для призыва Отца Серафима нужно §e4 изумруда §cв инвентаре!");
            return;
        }
        consumePlainMaterial(player, Material.EMERALD, 4);
        if (isPlainBook) {
            if (held.getAmount() <= 1) player.getInventory().setItemInMainHand(null);
            else held.setAmount(held.getAmount() - 1);
        }
        b.setType(Material.AIR);
        if (plugin.getNpcAiModule() != null) {
            plugin.getNpcAiModule().spawnPriestAt(b.getLocation().add(0.5, 0, 0.5));
        }
        b.getWorld().spawnParticle(Particle.END_ROD, b.getLocation().add(0.5, 1.0, 0.5), 40, 0.6, 1.0, 0.6, 0.05);
        player.playSound(b.getLocation(), Sound.BLOCK_BELL_USE, 1.0f, 1.05f);
        Bukkit.broadcastMessage("§e✦ [Обряд Прихода] §f" + player.getName() + " вознёс молитву у Аналоя и призвал §eОтца Серафима§f!");
    }

    private boolean isPriestAltarLight(Block b) {
        Material t = b.getType();
        return t == Material.TORCH || t == Material.WALL_TORCH || t == Material.CANDLE || t.name().endsWith("_CANDLE");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChurchBannerPlaceCheck(BlockPlaceEvent event) {
        if ("church_banner".equals(plugin.getSpecialTag(event.getItemInHand()))) {
            Player player = event.getPlayer();
            if (getFaith(player) != Faith.CHRISTIANITY) {
                event.setCancelled(true);
                player.sendMessage("§c[Церковь] §fВоздвигать Стяг Церкви могут только христиане!");
                return;
            }
            if (getPiety(player) < 15) {
                event.setCancelled(true);
                player.sendMessage("§e[Церковь] §cЧтобы воздвигнуть Стяг Церкви, нужно Благочестие ≥ 15 (сейчас: " + getPiety(player) + "). Молись §f/prayer§c!");
            }
        }
    }

    private String oreLocKey(Block block) {
        return block.getWorld().getName() + "," + block.getX() + "," + block.getY() + "," + block.getZ();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Block placed = event.getBlockPlaced();
        if (SECULAR_MERIT_ORES.contains(placed.getType())) {
            placedOreLocations.add(oreLocKey(placed));
        }
        if ("church_banner".equals(plugin.getSpecialTag(event.getItemInHand()))) {
            Location bannerLoc = placed.getLocation();
            addChurchLocation(bannerLoc);
            event.getPlayer().playSound(bannerLoc, Sound.BLOCK_BELL_USE, 1.0f, 1.0f);
            event.getPlayer().sendMessage("§e[Церковь] §aТы воздвиг Стяг Церкви! Безопасная зона (радиус 25 бл.) активна.");
            if (plugin.getNpcAiModule() != null && !plugin.getNpcAiModule().hasNearbyPriest(bannerLoc, 35.0)) {
                plugin.getNpcAiModule().spawnPriestAt(bannerLoc.clone().add(0.5, 0, 0.5));
                event.getPlayer().sendMessage("§e[Приход] §fВ твою Церковь прибыл §e§lОтец Серафим§f! §7(ПКМ — лавка, Shift+ПКМ — живой диалог с ИИ)");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        boolean removed = removeChurchIfBanner(block);
        Block above = block.getRelative(BlockFace.UP);
        if (above.getType() == Material.WHITE_BANNER) {
            removed |= removeChurchIfBanner(above);
        }
        for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            Block side = block.getRelative(face);
            if (side.getType() == Material.WHITE_WALL_BANNER
                    && side.getBlockData() instanceof org.bukkit.block.data.Directional dir
                    && side.getRelative(dir.getFacing().getOppositeFace()).equals(block)) {
                removed |= removeChurchIfBanner(side);
            }
        }
        if (removed) {
            saveChurches();
            event.getPlayer().sendMessage("§e[Церковь] §fЗона Церкви снята.");
            return;
        }

        // Secular mining merit (natural valuable ores without Silk Touch, up to 400 merit)
        boolean wasPlacedOre = SECULAR_MERIT_ORES.contains(block.getType()) && placedOreLocations.remove(oreLocKey(block));
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        boolean silkTouch = tool.hasItemMeta() && tool.getItemMeta().hasEnchant(Enchantment.SILK_TOUCH);
        if (getFaith(player) == Faith.SECULAR && event.isDropItems() && SECULAR_MERIT_ORES.contains(block.getType())
                && !wasPlacedOre && !silkTouch && !plugin.isBlockPlayerPlaced(block)) {
            markPathAction(player);
            int merit = getSecularMerit(player);
            if (merit >= 25) {
                int hasteSecs = merit >= 200 ? 30 : 20;
                player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 20 * hasteSecs, 0));
            }
            if (merit < 400) {
                Material bt = block.getType();
                int weight = (bt == Material.DIAMOND_ORE || bt == Material.DEEPSLATE_DIAMOND_ORE
                        || bt == Material.EMERALD_ORE || bt == Material.DEEPSLATE_EMERALD_ORE
                        || bt == Material.ANCIENT_DEBRIS) ? 2 : 1;
                int count = secularOreProgress.getOrDefault(player.getUniqueId(), 0) + weight;
                if (count >= 4) {
                    long now = System.currentTimeMillis();
                    if (now - secularOreCooldown.getOrDefault(player.getUniqueId(), 0L) >= 50_000L) {
                        secularOreCooldown.put(player.getUniqueId(), now);
                        secularOreProgress.put(player.getUniqueId(), 0);
                        addSecularMerit(player, 1);
                        plugin.updatePlayerRankDisplay(player);
                        player.sendActionBar("§b✦ Труд кузнеца и рудокопа! +1 Доблесть (Всего: " + getSecularMerit(player) + "/" + MAX_SECULAR_MERIT + ")");
                    }
                } else {
                    secularOreProgress.put(player.getUniqueId(), count);
                }
            }
        }
    }

    private boolean removeChurchIfBanner(Block b) {
        Material t = b.getType();
        if (t != Material.WHITE_BANNER && t != Material.WHITE_WALL_BANNER) return false;
        return churchLocations.removeIf(point -> point.world().equals(b.getWorld().getName())
                && point.isBlock(b.getX(), b.getY(), b.getZ()));
    }

    @EventHandler
    public void onMonsterSpawn(CreatureSpawnEvent event) {
        if (event.getEntity() instanceof Monster && isInChurch(event.getLocation()) &&
                event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChurchExplosion(EntityExplodeEvent event) {
        event.blockList().removeIf(b -> isInChurch(b.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChurchBlockExplosion(BlockExplodeEvent event) {
        event.blockList().removeIf(b -> isInChurch(b.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Player attacker = null;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player shooter) {
            attacker = shooter;
        }
        if (event.getEntity() instanceof Player victim && attacker != null && !attacker.equals(victim)) {
            if (isInChurch(victim.getLocation()) || isInChurch(attacker.getLocation())) {
                event.setCancelled(true);
                attacker.sendActionBar("§e[Церковь] §fВнутри Церкви запрещено сражаться!");
                return;
            }
        }
        boolean monsterAttack = (event.getDamager() instanceof Monster)
                || (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Monster);
        if (event.getEntity() instanceof Player victim && monsterAttack) {
            if (getFaith(victim) == Faith.CHRISTIANITY && getPiety(victim) >= 0 && hasCross(victim)) {
                int piety = getPiety(victim);
                double mult = piety >= 35 ? 0.75 : 0.80;
                event.setDamage(event.getDamage() * mult);
                if (piety >= 35 && event.getDamager() instanceof Monster m && random.nextInt(5) == 0) {
                    m.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 20 * 4, 0));
                    m.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 20 * 4, 0));
                    victim.sendActionBar("§e✦ Сияние Крестика ослабило тьму!");
                }
            }
            if (getFaith(victim) == Faith.BUDDHISM && getKarma(victim) >= 60) {
                event.setDamage(event.getDamage() * 0.8);
            }
            if (getFaith(victim) == Faith.SECULAR) {
                double mult = secularMonsterDamageMultiplier(getSecularMerit(victim));
                if (mult < 1.0) {
                    event.setDamage(event.getDamage() * mult);
                }
            }
        }
        // Secular Strategist / Marshal emergency grit (< 8 HP)
        if (event.getEntity() instanceof Player victim && getFaith(victim) == Faith.SECULAR) {
            int merit = getSecularMerit(victim);
            if (merit >= 120 && victim.getHealth() - event.getFinalDamage() <= 8.0) {
                long now = System.currentTimeMillis();
                long cd = merit >= 480 ? 30_000L : 35_000L;
                if (now - secularLowHpCooldown.getOrDefault(victim.getUniqueId(), 0L) >= cd) {
                    secularLowHpCooldown.put(victim.getUniqueId(), now);
                    if (merit >= 480) {
                        victim.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * 6, 1));
                        victim.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 6, 0));
                        victim.sendActionBar("§e✦ Закалка Маршала: несгибаемая стойкость!");
                    } else {
                        victim.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * 6, 0));
                        victim.sendActionBar("§3✦ Стойкость Стратега: второе дыхание в бою!");
                    }
                }
            }
        }
        // Christian +60 Подвижник bonus damage vs monsters / Shaitans / Tempters
        if (attacker != null && getFaith(attacker) == Faith.CHRISTIANITY && getPiety(attacker) >= 60) {
            boolean targetDark = event.getEntity() instanceof Monster
                    || isChristianTempter(event.getEntity())
                    || (event.getEntity() instanceof Player p && plugin.isShaitanEnvoy(p));
            if (targetDark) {
                event.setDamage(event.getDamage() + 2.0);
            }
        }
        // Secular combat bonus vs Monsters & Raiders (scales up to 1000)
        if (attacker != null && getFaith(attacker) == Faith.SECULAR && event.getEntity() instanceof Monster) {
            int merit = getSecularMerit(attacker);
            double bonus = secularBonusDamage(merit);
            if (bonus > 0.0) {
                if (merit >= 900 && random.nextDouble() < 0.15) {
                    bonus += 4.0;
                    event.getEntity().getWorld().spawnParticle(Particle.CRIT, event.getEntity().getLocation().add(0, 1.1, 0), 12, 0.3, 0.3, 0.3, 0.08);
                    attacker.playSound(attacker.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.7f, 1.2f);
                }
                event.setDamage(event.getDamage() + bonus);
            }
        }
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        if (isChristianTempter(event.getEntity())) {
            event.getDrops().clear();
            event.getDrops().add(new ItemStack(Material.EMERALD, 1 + random.nextInt(2)));
            event.getDrops().add(new ItemStack(Material.BONE, 2));
            Player killer = event.getEntity().getKiller();
            if (killer != null) {
                if (getFaith(killer) == Faith.CHRISTIANITY) {
                    addPiety(killer, 3);
                    markPathAction(killer);
                    plugin.updatePlayerRankDisplay(killer);
                    killer.sendMessage("§e§l[Победа!] §fТы одолел Беса Искусителя! (+3 Благочестие, всего: " + getPiety(killer) + ")");
                } else if (getFaith(killer) == Faith.SECULAR) {
                    addSecularMerit(killer, 2);
                    markPathAction(killer);
                    plugin.updatePlayerRankDisplay(killer);
                    killer.sendMessage("§b§l[Победа!] §fТы одолел ночную тварь! (+2 Доблесть)");
                }
                killer.playSound(killer.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
            }
            return;
        }
        Player killer = event.getEntity().getKiller();
        if (killer == null) return;
        if (getFaith(killer) == Faith.SECULAR) {
            // Dishonorable acts: killing peaceful villagers, city iron golems, or other players' tamed pets!
            if (event.getEntity() instanceof Villager) {
                addSecularMerit(killer, -10);
                plugin.updatePlayerRankDisplay(killer);
                killer.sendMessage("§c[Бесчестие] §fУбийство мирного жителя уронило твою славу! (-10 Доблесть, всего: "
                        + getSecularMerit(killer) + "/" + MAX_SECULAR_MERIT + ")");
                return;
            }
            if (event.getEntity() instanceof IronGolem) {
                addSecularMerit(killer, -6);
                plugin.updatePlayerRankDisplay(killer);
                killer.sendMessage("§c[Бесчестие] §fУбийство защитника-голема! (-6 Доблесть, всего: "
                        + getSecularMerit(killer) + "/" + MAX_SECULAR_MERIT + ")");
                return;
            }
            if (event.getEntity() instanceof Tameable tame && tame.isTamed()
                    && tame.getOwner() != null && !tame.getOwner().getUniqueId().equals(killer.getUniqueId())) {
                addSecularMerit(killer, -6);
                plugin.updatePlayerRankDisplay(killer);
                killer.sendMessage("§c[Бесчестие] §fУбийство чужого питомца! (-6 Доблесть, всего: "
                        + getSecularMerit(killer) + "/" + MAX_SECULAR_MERIT + ")");
                return;
            }

            if (event.getEntity() instanceof Monster) {
                markPathAction(killer);
                // Raiders no longer award flat +3 per kill — raid merit is distributed fairly by total damage contribution!
                boolean isRaider = plugin.getSultanateModule() != null && plugin.getSultanateModule().isRaiderOrDefender(event.getEntity());
                if (isRaider) {
                    if (getSecularMerit(killer) >= 320) {
                        killer.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 5, 0));
                    }
                    return;
                }

                // Bosses & elite enemies
                int bossReward = bossMeritReward(event.getEntity().getType());
                if (bossReward > 0) {
                    addSecularMerit(killer, bossReward);
                    plugin.updatePlayerRankDisplay(killer);
                    killer.sendMessage("§b§l[Подвиг!] §fПобеда над сильным врагом! §a+" + bossReward + " Доблести §7(Всего: "
                            + getSecularMerit(killer) + "/" + MAX_SECULAR_MERIT + ")");
                    return;
                }

                // Commander perk (320+): brief Speed I battle rush after killing a monster
                if (getSecularMerit(killer) >= 320) {
                    killer.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 5, 0));
                }

                // Regular monster streak: +1 per 4 kills (45s cooldown)
                int count = secularMobKills.getOrDefault(killer.getUniqueId(), 0) + 1;
                if (count >= 4) {
                    long now = System.currentTimeMillis();
                    if (now - secularMobMeritCooldown.getOrDefault(killer.getUniqueId(), 0L) >= 45_000L) {
                        secularMobMeritCooldown.put(killer.getUniqueId(), now);
                        secularMobKills.put(killer.getUniqueId(), 0);
                        addSecularMerit(killer, 1);
                        plugin.updatePlayerRankDisplay(killer);
                        killer.sendActionBar("§b✦ Закалка в бою (серия)! +1 Доблесть (Всего: " + getSecularMerit(killer) + "/" + MAX_SECULAR_MERIT + ")");
                    }
                } else {
                    secularMobKills.put(killer.getUniqueId(), count);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchantItem(EnchantItemEvent event) {
        Player p = event.getEnchanter();
        if (getFaith(p) != Faith.SECULAR || event.getExpLevelCost() < 2) return;
        long now = System.currentTimeMillis();
        if (now - secularEnchantCooldown.getOrDefault(p.getUniqueId(), 0L) < 120_000L) return;
        secularEnchantCooldown.put(p.getUniqueId(), now);
        markPathAction(p);
        addSecularMerit(p, 2);
        plugin.updatePlayerRankDisplay(p);
        p.sendActionBar("§b✦ Мастерство кузницы и знаний! +2 Доблести (Всего: " + getSecularMerit(p) + "/" + MAX_SECULAR_MERIT + ")");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerFish(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH) return;
        Player p = event.getPlayer();
        if (getFaith(p) != Faith.SECULAR || getSecularMerit(p) >= 500) return;
        long now = System.currentTimeMillis();
        if (now - secularFishCooldown.getOrDefault(p.getUniqueId(), 0L) < 90_000L) return;
        secularFishCooldown.put(p.getUniqueId(), now);
        markPathAction(p);
        addSecularMerit(p, 1);
        plugin.updatePlayerRankDisplay(p);
        p.sendActionBar("§b✦ Добыча и выдержка! +1 Доблесть (Всего: " + getSecularMerit(p) + "/" + MAX_SECULAR_MERIT + ")");
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        if (getFaith(p) == Faith.SECULAR) {
            int merit = getSecularMerit(p);
            int penalty = secularDeathPenalty(merit, p.getKiller() != null);
            if (penalty > 0) {
                addSecularMerit(p, -penalty);
                plugin.updatePlayerRankDisplay(p);
                p.sendMessage("§7[Светский путь] §fПоражение в бою стоило тебе §c-" + penalty + " Доблести §7(Всего: "
                        + getSecularMerit(p) + "/" + MAX_SECULAR_MERIT + ").");
            }
        }
    }

    private boolean hasCross(Player player) {
        for (ItemStack it : player.getInventory().getContents()) {
            if ("christian_cross".equals(plugin.getSpecialTag(it))) return true;
        }
        return false;
    }

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        if (getFaith(player) != Faith.CHRISTIANITY) return;

        ItemStack item = event.getItem();
        Material type = item.getType();
        String tag = plugin.getSpecialTag(item);

        if ("easter_kulich".equals(tag)) {
            markPathAction(player);
            long now = System.currentTimeMillis();
            long kulichCd = plugin.getItemCooldownMs("easter_kulich", 30.0);
            if (now - kulichCooldown.getOrDefault(player.getUniqueId(), 0L) >= kulichCd) {
                kulichCooldown.put(player.getUniqueId(), now);
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 6, 0));
                if (getPiety(player) < 25) {
                    addPiety(player, 2);
                    plugin.updatePlayerRankDisplay(player);
                    player.sendActionBar("§6✦ Пасхальный Кулич! +2 Благочестие (Всего: " + getPiety(player) + ")");
                } else {
                    player.sendActionBar("§6✦ Пасхальный Кулич! (После 25 Благочестия путь растёт молитвой, постом и подвигами)");
                }
            }
            return;
        }

        if (CHRISTIAN_UNCLEAN_FOODS.contains(type)) {
            addPiety(player, -2);
            plugin.updatePlayerRankDisplay(player);
            player.sendMessage("§e[Вера] §fНечистая пища нежелательна на этом пути. (-2 Благочестие, всего: " + getPiety(player) + ")");
            return;
        }

        World w = player.getWorld();
        if (isChristianFastDay(w)) {
            long time = w.getTime();
            long day = w.getFullTime() / 24000L;
            if (time < 12000 && CHRISTIAN_FAST_FORBIDDEN_MEATS.contains(type) && player.getFoodLevel() > 10) {
                addPiety(player, -2);
                plugin.updatePlayerRankDisplay(player);
                player.sendMessage("§e[Пост] §cВ день поста до заката запрещено мясо! Ешь хлеб, рыбу и плоды. (-2 Благочестие, всего: " + getPiety(player) + ")");
            } else if (time >= 12000 && CHRISTIAN_FAST_ALLOWED_FOODS.contains(type) && christianFastClaimedDay.getOrDefault(player.getUniqueId(), -1L) != day) {
                christianFastClaimedDay.put(player.getUniqueId(), day);
                addPiety(player, 3);
                markPathAction(player);
                plugin.updatePlayerRankDisplay(player);
                player.sendMessage("§6[Разговение] §aТы честно выдержал христианский пост! (+3 Благочестие, всего: " + getPiety(player) + ")");
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        penancePending.remove(id);
        meditationPending.remove(id);
        lastPathActionAt.remove(id);
        lastPathDecayAt.remove(id);
    }
}
