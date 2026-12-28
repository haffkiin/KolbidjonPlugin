package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.TileState;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.loot.Lootable;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class KolbidjonPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private NamespacedKey imanKey;
    private NamespacedKey halalCountKey;
    private NamespacedKey haramCountKey;
    private NamespacedKey sinsCountKey;
    private NamespacedKey namazCountKey;
    private NamespacedKey zakatCountKey;
    private NamespacedKey specialItemKey;
    private NamespacedKey kolbidjonNpcKey;
    private NamespacedKey receivedQuranKey;
    private NamespacedKey playerPlacedKey;
    private NamespacedKey haramVillagerKey;
    private NamespacedKey shaitanKey;
    private NamespacedKey darkSurgeAtKey;
    private NamespacedKey darkControlAtKey;
    private NamespacedKey faithGraceKey;

    private final Map<UUID, Long> duaCooldown = new HashMap<>();
    private final Map<UUID, Long> bismillahBuffUntil = new HashMap<>();
    private final Map<UUID, Long> ladderCooldown = new HashMap<>();
    private final Map<UUID, Long> quranCooldown = new HashMap<>();
    private final Map<UUID, Long> saintCooldown = new HashMap<>();
    private final Map<UUID, Long> namazCooldown = new HashMap<>();
    private final Map<UUID, Long> tawbaCooldown = new HashMap<>();
    private final Map<UUID, Long> miskCooldown = new HashMap<>();
    private final Map<UUID, Long> foodImanCooldown = new HashMap<>();
    private final Map<UUID, Long> chatMuteUntil = new ConcurrentHashMap<>();
    private final Map<UUID, String> cachedDisplayPrefix = new ConcurrentHashMap<>();
    private final Map<UUID, Long> zakatCooldown = new HashMap<>();
    private final Map<UUID, Long> zamzamCooldown = new HashMap<>();
    private final Map<UUID, Long> shaitanCooldown = new HashMap<>();
    private final Map<UUID, Long> shaitanSummonCooldown = new HashMap<>();
    private final Map<UUID, Long> shaitanCurseCooldown = new HashMap<>();
    private final Map<UUID, Long> banishCooldown = new HashMap<>();
    private final Map<UUID, Long> blessAllyCooldown = new HashMap<>();
    private final Map<UUID, Long> guardianCooldown = new HashMap<>();
    private final Map<UUID, Long> darkEyeCooldown = new HashMap<>();
    private final Map<UUID, Long> darkLeapCooldown = new HashMap<>();
    private final Map<UUID, Long> lastFaithActionAt = new HashMap<>();
    private final Map<UUID, Long> lastImanDecayAt = new HashMap<>();
    private final Map<UUID, Long> tasbihClickCooldown = new HashMap<>();
    private final Map<UUID, Long> tasbihRewardCooldown = new HashMap<>();
    private final Map<UUID, Long> haramHoldCooldown = new HashMap<>();
    private final Map<UUID, Long> punishReminderCooldown = new HashMap<>();
    private final Map<UUID, Long> nitwitConvertCooldown = new HashMap<>();
    private final Set<UUID> prayingVillagers = new java.util.HashSet<>();
    private final Set<UUID> musicDisabled = new java.util.HashSet<>();
    private long mosqueGatherUntil = 0L;
    private int lightWins = 0;
    private int darkWins = 0;

    private ReligionModule religionModule;
    private ClimateArmorModule climateArmorModule;
    private SultanateModule sultanateModule;
    private CityDistrictModule cityDistrictModule;
    private CityDiplomacyAndEventsModule cityDiplomacyModule;
    private CityMenuModule cityMenuModule;
    private VillagerWorkModule villagerWorkModule;
    private CityMerchantModule cityMerchantModule;
    private CitySurveyorModule citySurveyorModule;
    private CityAnthemModule cityAnthemModule;
    private CityGuardModule cityGuardModule;
    private CityMigrationModule cityMigrationModule;
    private StructureModule structureModule;
    private MysteryModule mysteryModule;
    private NpcAiModule npcAiModule;
    private KolbidjonItemsModule itemsModule;
    private SmartMobAiModule smartMobAiModule;
    private BloodMoonModule bloodMoonModule;
    private CraftingQolModule craftingQolModule;
    private ServerTransferModule serverTransferModule;
    private VanishModule vanishModule;
    private NewYearModule newYearModule;
    private DedMorozModule dedMorozModule;
    private SiliconValleyModule siliconValleyModule;
    private CocaineModule cocaineModule;
    private FenceLeadModule fenceLeadModule;
    private StackSizeModule stackSizeModule;

    public NamespacedKey getSpecialItemKey() { return specialItemKey; }
    public NamespacedKey getKolbidjonNpcKey() { return kolbidjonNpcKey; }
    public NamespacedKey getHaramVillagerKey() { return haramVillagerKey; }
    public ReligionModule getReligionModule() { return religionModule; }
    public ClimateArmorModule getClimateArmorModule() { return climateArmorModule; }
    public SultanateModule getSultanateModule() { return sultanateModule; }
    public CityDistrictModule getCityDistrictModule() { return cityDistrictModule; }
    public CityDiplomacyAndEventsModule getCityDiplomacyModule() { return cityDiplomacyModule; }
    public CityMenuModule getCityMenuModule() { return cityMenuModule; }
    public VillagerWorkModule getVillagerWorkModule() { return villagerWorkModule; }
    public CityMerchantModule getCityMerchantModule() { return cityMerchantModule; }
    public CitySurveyorModule getCitySurveyorModule() { return citySurveyorModule; }
    public CityAnthemModule getCityAnthemModule() { return cityAnthemModule; }
    public CityGuardModule getCityGuardModule() { return cityGuardModule; }
    public CityMigrationModule getCityMigrationModule() { return cityMigrationModule; }
    public StructureModule getStructureModule() { return structureModule; }
    public MysteryModule getMysteryModule() { return mysteryModule; }
    public NpcAiModule getNpcAiModule() { return npcAiModule; }
    public KolbidjonItemsModule getItemsModule() { return itemsModule; }
    public BloodMoonModule getBloodMoonModule() { return bloodMoonModule; }
    public NewYearModule getNewYearModule() { return newYearModule; }
    public DedMorozModule getDedMorozModule() { return dedMorozModule; }
    public SiliconValleyModule getSiliconValleyModule() { return siliconValleyModule; }
    public CocaineModule getCocaineModule() { return cocaineModule; }
    public FenceLeadModule getFenceLeadModule() { return fenceLeadModule; }
    public StackSizeModule getStackSizeModule() { return stackSizeModule; }
    public void adjustIman(Player player, int delta) {
        if (player == null || delta == 0) return;
        addInt(player, imanKey, delta);
        updatePlayerRankDisplay(player);
    }
    public void applyItemVisuals(ItemStack item, String tag) {
        if (itemsModule != null) {
            itemsModule.applyVisuals(item, tag);
        }
    }

    public long getItemCooldownMs(String key, double defaultSeconds) {
        double seconds = getConfig().getDouble("cooldowns.items." + key, defaultSeconds);
        if (Double.isNaN(seconds) || seconds < 0.0) seconds = 0.0;
        return Math.round(seconds * 1000.0);
    }
    public boolean isIslam(Player p) { return religionModule == null || religionModule.getFaith(p) == ReligionModule.Faith.ISLAM; }
    public boolean isUnbound(Player p) {
        if (!getConfig().getBoolean("freedom.unbound-can-grief", true)) return false;
        if (religionModule == null) return false;
        ReligionModule.Faith faith = religionModule.getFaith(p);
        return faith == ReligionModule.Faith.NONE || faith == ReligionModule.Faith.SECULAR;
    }
    public int getIman(Player p) { return getInt(p, imanKey); }
    public boolean isInFaithGrace(Player p) {
        if (religionModule == null || religionModule.hasChosenFaith(p)) return false;
        long until = p.getPersistentDataContainer().getOrDefault(faithGraceKey, PersistentDataType.LONG, 0L);
        return until > System.currentTimeMillis();
    }

    public long getFaithDecisionDeadline(Player p) {
        return p.getPersistentDataContainer().getOrDefault(faithGraceKey, PersistentDataType.LONG, 0L);
    }
    private boolean isProtectedVillager(Villager v) {
        return v.getPersistentDataContainer().has(kolbidjonNpcKey, PersistentDataType.BYTE) ||
                (structureModule != null && structureModule.isApostate(v)) ||
                (sultanateModule != null && sultanateModule.isCitizen(v)) ||
                (cityMerchantModule != null && cityMerchantModule.isMerchant(v)) ||
                (npcAiModule != null && npcAiModule.isAiSpecialNpc(v)) ||
                (siliconValleyModule != null && siliconValleyModule.isSiliconWorker(v));
    }
    private final Map<UUID, Long> jinnActiveUntil = new HashMap<>();
    private final Map<UUID, Long> lastNamazDoneAt = new HashMap<>();
    private final Map<UUID, Long> iftarClaimedDay = new HashMap<>();
    private final Map<UUID, Integer> tasbihCounter = new HashMap<>();
    private final Map<UUID, Location> namazPending = new HashMap<>();
    private final Set<UUID> prayingNow = new java.util.HashSet<>();
    private final List<Location> mosqueLocations = new ArrayList<>();
    private long lastAnnouncedDay = -1;
    private boolean lastSunsetAnnounced = false;
    private final Random random = new Random();

    private static final Set<String> HOLY_ITEM_TAGS = Set.of(
            "quran", "prayer_mat", "tasbih", "zamzam", "dates", "misk",
            "tubeteika", "islamic_banner", "sacred_ladder", "halal_shawarma", "sacred_plov"
    );
    private static final String SAINTS_MENU_TITLE = "§6§lПраведники мусульманских стран";
    private static final String ISLAM_MENU_TITLE = "§2§lАтрибутика (покупается у Колбиджона)";
    private static final String QURAN_MENU_TITLE = "§6§lКоран — Законы и Знания";

    private static final Set<Material> HALAL_FOODS = EnumSet.of(
            Material.COOKED_BEEF, Material.BEEF,
            Material.COOKED_MUTTON, Material.MUTTON,
            Material.COOKED_CHICKEN, Material.CHICKEN,
            Material.BREAD, Material.APPLE, Material.GOLDEN_APPLE,
            Material.ENCHANTED_GOLDEN_APPLE, Material.MELON_SLICE,
            Material.BAKED_POTATO, Material.CARROT, Material.GOLDEN_CARROT,
            Material.SWEET_BERRIES, Material.GLOW_BERRIES,
            Material.COOKIE, Material.PUMPKIN_PIE,
            Material.RABBIT_STEW, Material.COOKED_RABBIT,
            Material.COOKED_COD, Material.COOKED_SALMON,
            Material.HONEY_BOTTLE, Material.MILK_BUCKET
    );

    private static final Set<Material> HARAM_FOODS = EnumSet.of(
            Material.PORKCHOP,
            Material.COOKED_PORKCHOP,
            Material.ROTTEN_FLESH,
            Material.SPIDER_EYE,
            Material.POISONOUS_POTATO,
            Material.PUFFERFISH
    );

    private static final List<String> BAD_WORDS_SUBSTRINGS = Arrays.asList(
            "хуй", "хуя", "хуе", "хуи", "хую", "пизд", "бляд", "блять",
            "ебан", "ебать", "ебуч", "ебыр", "уеб", "заеб", "выеб", "съеб", "разъеб",
            "долбо", "долбаеб", "сука", "суку", "сучк", "тварь", "твари", "тварью",
            "похуй", "похую", "нахуй", "нахуя", "охуе", "ахуе",
            "даун", "пидор", "пидар", "педик", "гандон", "гондон", "мудак", "мудил",
            "залуп", "шлюх", "мраз", "дебил", "пидр", "лошар",
            "pidor", "pidar", "blyat", "blyad", "suka", "cyka", "hui", "huy", "pizd", "eblan", "ebat",
            "dolbaeb", "gandon", "mudak", "fuck", "bitch", "whore", "faggot", "retard"
    );
    private static final Set<String> BAD_WORDS_EXACT = Set.of("бля", "блят", "суки", "чмо", "shit");

    private record SaintInfo(
            int slot,
            Material icon,
            String country,
            String name,
            String title,
            String story,
            PotionEffectType blessing,
            int durationSeconds
    ) {}

    private static final List<SaintInfo> SAINTS = Arrays.asList(
            new SaintInfo(10, Material.GOLD_BLOCK, "Саудовская Аравия (Мекка и Медина)",
                    "§6§lАбу Бакр ас-Сиддик и Билал аль-Хабаши",
                    "Сподвижник Пророка и первый муэдзин",
                    "Великие праведники Мекки и Медины, пример искренней веры, правдивости и стойкости.",
                    PotionEffectType.REGENERATION, 12),
            new SaintInfo(11, Material.BOOK, "Узбекистан (Бухара и Самарканд)",
                    "§6§lИмам аль-Бухари и Бахауддин Накшбанд",
                    "Великие учёные и духовные наставники",
                    "Имам аль-Бухари собрал достовернейшие хадисы, а Бахауддин Накшбанд прославил Бухару своим благочестием.",
                    PotionEffectType.LUCK, 45),
            new SaintInfo(12, Material.LANTERN, "Иран и Хорасан",
                    "§6§lИмам аль-Газали и Джалаладдин Руми",
                    "Мудрость и чистота сердца",
                    "Учили очищать сердце от гордыни, зависти и гнева, стремясь к познанию Творца.",
                    PotionEffectType.NIGHT_VISION, 45),
            new SaintInfo(13, Material.ENCHANTED_BOOK, "Ирак (Багдад)",
                    "§6§lШейх Абдул-Кадир аль-Гилани",
                    "Праведник Багдада",
                    "Прославился щедростью, помощью бедным и призывом к строгому соблюдению Корана и Сунны.",
                    PotionEffectType.HERO_OF_THE_VILLAGE, 30),
            new SaintInfo(14, Material.BELL, "Турция (Стамбул и Конья)",
                    "§6§lАбу Айюб аль-Ансари и Юнус Эмре",
                    "Смирение и братство",
                    "Символы гостеприимства, милосердия и духовной чистоты Анатолии.",
                    PotionEffectType.RESISTANCE, 25),
            new SaintInfo(15, Material.PAPER, "Египет (Каир)",
                    "§6§lИмам аш-Шафии",
                    "Основатель школы права и справедливости",
                    "Учёный, посвятивший жизнь знаниям, честному суду и защите слабых.",
                    PotionEffectType.HASTE, 30),
            new SaintInfo(16, Material.COMPASS, "Марокко (Фес)",
                    "§6§lМулай Идрис и Ибн Атаиллах",
                    "Упование на Аллаха",
                    "Хранители знаний Магриба, учившие терпению и благодарности.",
                    PotionEffectType.SPEED, 30),
            new SaintInfo(21, Material.SHIELD, "Кавказ (Дагестан и Чечня)",
                    "§6§lКунта-Хаджи Кишиев и Имам Шамиль",
                    "Честь, мир и стойкость духа",
                    "Призывали к миру, уважению старших, защите семьи и верности религии.",
                    PotionEffectType.STRENGTH, 20),
            new SaintInfo(23, Material.EMERALD, "Палестина (Аль-Кудс / Иерусалим)",
                    "§6§lСалахуддин аль-Айюби и Рабиа аль-Адавия",
                    "Милосердие и благородство",
                    "Салахуддин вошёл в историю своим благородством к побеждённым, а Рабиа — искренней любовью к Аллаху.",
                    PotionEffectType.SATURATION, 15)
    );

    @Override
    public void saveConfig() {
        File folder = getDataFolder();
        if (!folder.exists() && !folder.mkdirs()) {
            super.saveConfig();
            return;
        }
        File target = new File(folder, "config.yml");
        File temp = new File(folder, "config.yml.tmp");
        try {
            getConfig().save(temp);
            try {
                Files.move(temp.toPath(), target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException notAtomic) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            getLogger().warning("Atomic config save failed: " + e.getMessage());
            super.saveConfig();
        }
    }

    boolean shouldDecayPath(long now, long lastAction, long lastDecay) {
        int grace = Math.max(60, getConfig().getInt("balance.decay-grace-minutes", 60));
        int interval = Math.max(45, getConfig().getInt("balance.decay-interval-minutes", 45));
        return PathBalance.shouldDecay(now, lastAction, lastDecay, grace, interval);
    }

    private void registerConfigDefaults() {
        getConfig().addDefault("balance.decay-grace-minutes", 60);
        getConfig().addDefault("balance.decay-interval-minutes", 45);
        getConfig().addDefault("balance.azaan-missed-penalty", false);
        getConfig().addDefault("config-version", 2);
        getConfig().addDefault("ai.max_concurrent", 2);
        getConfig().addDefault("sultanate.city-radius", 128.0);
        getConfig().addDefault("sultanate.city-height", 64.0);
        getConfig().addDefault("sultanate.bed-radius", 48.0);
        getConfig().addDefault("sultanate.bed-height", 32.0);
        getConfig().addDefault("sultanate.natural-growth-enabled", true);
        getConfig().addDefault("sultanate.natural-growth-max", 12);
        getConfig().addDefault("sultanate.natural-growth-chance", 0.06);
        getConfig().addDefault("sultanate.natural-growth-cooldown-minutes", 180);
        getConfig().addDefault("sultanate.natural-growth-min-happiness", 55);
        getConfig().addDefault("sultanate.hunger-enabled", true);
        getConfig().addDefault("sultanate.hunger-decay-per-cycle", 6);
        getConfig().addDefault("sultanate.migration.enabled", true);
        getConfig().addDefault("sultanate.migration.min-city-villagers", 2);
        getConfig().addDefault("sultanate.migration.city-cooldown-minutes", 25);
        getConfig().addDefault("sultanate.migration.villager-cooldown-minutes", 60);
        getConfig().addDefault("sultanate.migration.flee-loyalty-threshold", 25);
        getConfig().addDefault("sultanate.min-city-distance", 260.0);
        getConfig().addDefault("sultanate.claim-spacing", 160.0);
        getConfig().addDefault("sultanate.economy-radius", 160.0);
        getConfig().addDefault("sultanate.max-vassals", 3);
        getConfig().addDefault("sultanate.max-trader-income", 3);
        getConfig().addDefault("sultanate.prosperity-merit", false);
        getConfig().addDefault("sultanate.villager-recruit-cost", 12);
        getConfig().addDefault("sultanate.villager-base-cap", 4);
        getConfig().addDefault("sultanate.villager-per-chunk-cap", 2);
        getConfig().addDefault("sultanate.villager-max-cap", 24);
        getConfig().addDefault("sultanate.chunk-base-price", 24);
        getConfig().addDefault("sultanate.chunk-price-step", 8);
        getConfig().addDefault("sultanate.district-cost", 12);
        getConfig().addDefault("sultanate.guard-cost", 20);
        getConfig().addDefault("sultanate.visit-fee", 4);
        getConfig().addDefault("sultanate.income-interval-minutes", 15);
        getConfig().addDefault("sultanate.type-change-cost", 16);
        getConfig().addDefault(SultanateModule.TERRITORY_PROTECTION_CONFIG_KEY, SultanateModule.DEFAULT_TERRITORY_PROTECTION);
        getConfig().addDefault("religion.new-player-grace-minutes", 30L);
        getConfig().addDefault("religion.neutral-days", 3L);
        getConfig().addDefault("climate.heat-temperature", 1.5);
        getConfig().addDefault("climate.cold-temperature", 0.15);
        getConfig().addDefault("climate.cold-altitude", 145);
        getConfig().addDefault("climate.heat-min-weight", 6);
        getConfig().addDefault("climate.tubeteika-factor", 0.5);
        getConfig().addDefault("climate.shelter-cold-factor", 0.5);
        getConfig().addDefault("climate.water-drag", false);
        getConfig().addDefault("buddhism.meditation-cooldown-seconds", 120);
        getConfig().addDefault("buddhism.karma-per-meditation", 5);
        getConfig().addDefault("freedom.unbound-can-grief", true);
        getConfig().addDefault("ded-moroz.enabled", true);
        getConfig().addDefault("ded-moroz.auto-visits", true);
        getConfig().addDefault("ded-moroz.min-visit-interval-minutes", 45);
        getConfig().addDefault("ded-moroz.max-visit-interval-minutes", 75);
        getConfig().addDefault("ded-moroz.visit-duration-seconds", 600);
        getConfig().addDefault("ded-moroz.naughty-duration-seconds", 300);
        getConfig().addDefault("ded-moroz.guard-spawn-count", 4);
        getConfig().addDefault("ded-moroz.max-snowman-guards", 8);
        getConfig().addDefault("mystery.starfall.min-days", 3.0);
        getConfig().addDefault("mystery.starfall.max-days", 30.0);
        getConfig().addDefault("mystery.starfall.active-seconds", 300);
        getConfig().addDefault("mystery.starfall.min-distance", 35);
        getConfig().addDefault("mystery.starfall.max-distance", 75);
        getConfig().addDefault("cooldowns.items.ancient_compass", 1.0);
        getConfig().addDefault("cooldowns.items.shadow_seal", 180.0);
        getConfig().addDefault("cooldowns.items.starfall_sigil", 60.0);
        getConfig().addDefault("cooldowns.items.riddle_scroll", 60.0);
        getConfig().addDefault("cooldowns.items.quran", 180.0);
        getConfig().addDefault("cooldowns.items.tasbih_click", 0.4);
        getConfig().addDefault("cooldowns.items.tasbih_reward", 120.0);
        getConfig().addDefault("cooldowns.items.misk", 90.0);
        getConfig().addDefault("cooldowns.items.jinn_eye", 60.0);
        getConfig().addDefault("cooldowns.items.dark_leap", 15.0);
        getConfig().addDefault("cooldowns.items.sacred_ladder", 12.0);
        getConfig().addDefault("cooldowns.items.zamzam", 60.0);
        getConfig().addDefault("cooldowns.items.halal_food_iman", 90.0);
        getConfig().addDefault("cooldowns.items.easter_kulich", 30.0);
        getConfig().addDefault("cooldowns.items.christian_bible", 300.0);
        getConfig().addDefault("structures.min-distance-any", 240);
        getConfig().addDefault("structures.min-distance-same", 520);
        getConfig().addDefault("structures.chance-caravanserai", 150);
        getConfig().addDefault("structures.chance-chapel", 160);
        getConfig().addDefault("structures.chance-shrine", 175);
        getConfig().addDefault("structures.chance-observatory", 180);
        getConfig().addDefault("structures.chance-forge", 165);
        getConfig().addDefault("structures.chance-oasis", 170);
        getConfig().addDefault("structures.loot-multiplier", 1.0);
        getConfig().addDefault("smart-mobs.enabled", false);
        getConfig().addDefault("smart-mobs.zombie-pack-call", true);
        getConfig().addDefault("smart-mobs.zombie-leap", true);
        getConfig().addDefault("smart-mobs.skeleton-backstep", true);
        getConfig().addDefault("smart-mobs.skeleton-slow-arrow", true);
        getConfig().addDefault("smart-mobs.spider-temp-web", true);
        getConfig().addDefault("smart-mobs.elite-spawn-chance", 0.05);
        getConfig().addDefault("blood-moon.enabled", true);
        getConfig().addDefault("blood-moon.min-interval-days", 6);
        getConfig().addDefault("blood-moon.max-interval-days", 9);
        getConfig().addDefault("blood-moon.chance", 0.35);
        getConfig().addDefault("newyear.enabled", true);
        getConfig().addDefault("newyear.replace-starfall", true);
        getConfig().addDefault("newyear.morning-chance", 0.55);
        getConfig().addDefault("newyear.min-tree-distance", 12);
        getConfig().addDefault("newyear.min-days-between-gifts", 1);
        getConfig().addDefault("silicon.enabled", true);
        getConfig().addDefault("silicon.min-dc-distance", 18);
        getConfig().addDefault("silicon.max-dc-per-player", 5);
        getConfig().addDefault("silicon.first-dc-free", false);
        getConfig().addDefault("silicon.second-dc-emeralds", 32);
        getConfig().addDefault("silicon.tick-seconds", 2);
        getConfig().addDefault("silicon.chat-meme-reactions", true);
        getConfig().addDefault("silicon.chat-meme-cooldown-seconds", 45);
        getConfig().addDefault("silicon.golda-per-emerald", 20);
        getConfig().addDefault("silicon.max-emeralds-per-day", 16);
        getConfig().addDefault("fence-leads.enabled", true);
        getConfig().addDefault("fence-leads.max-distance", 24.0);
        getConfig().addDefault("transfer.enabled", true);
        getConfig().addDefault("transfer.limbo-host", "hi4.qwertyx.host");
        getConfig().addDefault("transfer.limbo-port", 27696);
        getConfig().addDefault("transfer.transfer-on-disable", true);
        getConfig().addDefault("transfer.default-countdown-seconds", 60);
        getConfig().addDefault("transfer.auto-restart.enabled", true);
        getConfig().addDefault("transfer.auto-restart.times", List.of("05:00"));
        getConfig().addDefault("transfer.auto-restart.time-zone", "Europe/Moscow");
        getConfig().addDefault("transfer.auto-restart.countdown-seconds", 300);
        getConfig().addDefault("transfer.crash-guard.enabled", true);
        getConfig().addDefault("transfer.crash-guard.low-tps-threshold", 4.0);
        getConfig().addDefault("transfer.crash-guard.low-tps-checks", 6);
        getConfig().options().copyDefaults(true);
        saveConfig();
    }

    @Override
    public void onEnable() {
        imanKey = new NamespacedKey(this, "iman");
        halalCountKey = new NamespacedKey(this, "halal_count");
        haramCountKey = new NamespacedKey(this, "haram_count");
        sinsCountKey = new NamespacedKey(this, "sins_count");
        namazCountKey = new NamespacedKey(this, "namaz_count");
        zakatCountKey = new NamespacedKey(this, "zakat_count");
        specialItemKey = new NamespacedKey(this, "special_item");
        kolbidjonNpcKey = new NamespacedKey(this, "kolbidjon_npc");
        receivedQuranKey = new NamespacedKey(this, "received_quran");
        playerPlacedKey = new NamespacedKey(this, "player_placed");
        haramVillagerKey = new NamespacedKey(this, "haram_villager");
        shaitanKey = new NamespacedKey(this, "shaitan_mob");
        darkSurgeAtKey = new NamespacedKey(this, "dark_surge_at");
        darkControlAtKey = new NamespacedKey(this, "dark_control_at");
        faithGraceKey = new NamespacedKey(this, "faith_grace_until");

        saveDefaultConfig();
        registerConfigDefaults();
        loadMosques();
        lightWins = getConfig().getInt("war.light_wins", 0);
        darkWins = getConfig().getInt("war.dark_wins", 0);
        itemsModule = new KolbidjonItemsModule(this);
        religionModule = new ReligionModule(this);
        climateArmorModule = new ClimateArmorModule(this);
        sultanateModule = new SultanateModule(this);
        cityDistrictModule = new CityDistrictModule(this, sultanateModule);
        cityDiplomacyModule = new CityDiplomacyAndEventsModule(this, sultanateModule, cityDistrictModule);
        cityMenuModule = new CityMenuModule(this, sultanateModule, cityDistrictModule, cityDiplomacyModule);
        villagerWorkModule = new VillagerWorkModule(this, sultanateModule);
        cityMerchantModule = new CityMerchantModule(this, sultanateModule, cityDiplomacyModule);
        citySurveyorModule = new CitySurveyorModule(this, sultanateModule, cityDistrictModule, cityDiplomacyModule, cityMenuModule);
        cityAnthemModule = new CityAnthemModule(this, sultanateModule);
        cityGuardModule = new CityGuardModule(this, sultanateModule, cityDistrictModule);
        cityMigrationModule = new CityMigrationModule(this, sultanateModule, cityDistrictModule);
        sultanateModule.setExtensions(cityDistrictModule, cityDiplomacyModule);
        sultanateModule.setMenuModule(cityMenuModule);
        structureModule = new StructureModule(this);
        mysteryModule = new MysteryModule(this);
        npcAiModule = new NpcAiModule(this);
        smartMobAiModule = new SmartMobAiModule(this);
        bloodMoonModule = new BloodMoonModule(this);
        craftingQolModule = new CraftingQolModule(this);
        serverTransferModule = new ServerTransferModule(this);
        vanishModule = new VanishModule(this);
        newYearModule = new NewYearModule(this);
        dedMorozModule = new DedMorozModule(this);
        siliconValleyModule = new SiliconValleyModule(this);
        cocaineModule = new CocaineModule(this);
        fenceLeadModule = new FenceLeadModule(this, sultanateModule);
        stackSizeModule = new StackSizeModule(this);
        itemsModule.registerRecipes();
        craftingQolModule.registerRecipes();
        siliconValleyModule.registerRecipes();
        cocaineModule.registerRecipes();
        serverTransferModule.startTasks();
        Bukkit.getPluginManager().registerEvents(serverTransferModule, this);
        Bukkit.getPluginManager().registerEvents(vanishModule, this);
        vanishModule.startTasks();
        Bukkit.getPluginManager().registerEvents(newYearModule, this);
        newYearModule.startTasks();
        if (getCommand("newyear") != null) {
            getCommand("newyear").setExecutor(newYearModule);
            getCommand("newyear").setTabCompleter(newYearModule);
        }
        Bukkit.getPluginManager().registerEvents(dedMorozModule, this);
        dedMorozModule.startTasks();
        if (getCommand("dedmoroz") != null) {
            getCommand("dedmoroz").setExecutor(dedMorozModule);
            getCommand("dedmoroz").setTabCompleter(dedMorozModule);
        }
        Bukkit.getPluginManager().registerEvents(siliconValleyModule, this);
        siliconValleyModule.startTasks();
        if (getCommand("silicon") != null) {
            getCommand("silicon").setExecutor(siliconValleyModule);
            getCommand("silicon").setTabCompleter(siliconValleyModule);
        }
        if (getCommand("meme") != null) {
            getCommand("meme").setExecutor(siliconValleyModule);
            getCommand("meme").setTabCompleter(siliconValleyModule);
        }
        Bukkit.getPluginManager().registerEvents(cocaineModule, this);
        cocaineModule.startTasks();
        Bukkit.getPluginManager().registerEvents(fenceLeadModule, this);
        fenceLeadModule.startTasks();
        Bukkit.getPluginManager().registerEvents(stackSizeModule, this);
        stackSizeModule.syncRecipes();
        stackSizeModule.normalizeAllOnlinePlayers();
        Bukkit.getScheduler().runTask(this, () -> {
            if (stackSizeModule != null) {
                stackSizeModule.syncRecipes();
            }
        });
        if (getCommand("cocaine") != null) {
            getCommand("cocaine").setExecutor(cocaineModule);
            getCommand("cocaine").setTabCompleter(cocaineModule);
        }
        new WinterSnow(this).start();

        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getPluginManager().registerEvents(smartMobAiModule, this);
        smartMobAiModule.startTasks();
        Bukkit.getPluginManager().registerEvents(bloodMoonModule, this);
        bloodMoonModule.startTasks();
        Bukkit.getPluginManager().registerEvents(itemsModule, this);
        Bukkit.getPluginManager().registerEvents(religionModule, this);
        Bukkit.getPluginManager().registerEvents(climateArmorModule, this);
        Bukkit.getPluginManager().registerEvents(sultanateModule, this);
        Bukkit.getPluginManager().registerEvents(cityDistrictModule, this);
        Bukkit.getPluginManager().registerEvents(cityDiplomacyModule, this);
        Bukkit.getPluginManager().registerEvents(cityMenuModule, this);
        Bukkit.getPluginManager().registerEvents(villagerWorkModule, this);
        Bukkit.getPluginManager().registerEvents(cityMerchantModule, this);
        Bukkit.getPluginManager().registerEvents(citySurveyorModule, this);
        Bukkit.getPluginManager().registerEvents(cityAnthemModule, this);
        Bukkit.getPluginManager().registerEvents(cityGuardModule, this);
        Bukkit.getPluginManager().registerEvents(cityMigrationModule, this);
        Bukkit.getPluginManager().registerEvents(structureModule, this);
        Bukkit.getPluginManager().registerEvents(mysteryModule, this);
        Bukkit.getPluginManager().registerEvents(npcAiModule, this);

        cityDistrictModule.startTasks();
        cityDiplomacyModule.startTasks();
        villagerWorkModule.start();
        cityMerchantModule.start();
        citySurveyorModule.start();
        cityAnthemModule.start();
        cityGuardModule.start();
        cityMigrationModule.start();

        for (String cmd : Arrays.asList("kolbidjon", "halal", "dua", "quran", "arabic", "saints", "namaz", "tawba", "islam", "zakat", "pillars", "mosque", "shaitan", "war", "music", "religion", "church", "prayer", "city", "sultan", "guide", "discoveries", "vanish", "limbo", "rvote")) {
            if (getCommand(cmd) != null) {
                getCommand(cmd).setExecutor(this);
            }
        }
        for (String cmd : Arrays.asList("kolbidjon", "halal", "dua", "quran", "arabic", "saints", "namaz", "tawba", "islam", "zakat", "pillars", "mosque", "shaitan", "war", "music", "religion", "meditate", "church", "prayer", "guide", "discoveries", "winter")) {
            if (getCommand(cmd) != null) {
                getCommand(cmd).setTabCompleter(this);
            }
        }
        if (getCommand("city") != null) {
            getCommand("city").setTabCompleter(sultanateModule);
        }
        if (getCommand("sultan") != null) {
            getCommand("sultan").setTabCompleter(sultanateModule);
        }

        // Azan scheduler every 20 minutes
        Bukkit.getScheduler().runTaskTimer(this, this::broadcastAzan, 20L * 60 * 20, 20L * 60 * 20);

        // Ramadan & Christian Fast day/sunset check every 15 seconds
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            checkRamadanCycle();
            if (religionModule != null) {
                religionModule.checkFastCycleAndBroadcast();
            }
        }, 20L * 15, 20L * 15);

        // Strict Low Iman punishment + Faith Decay + Messenger of Shaitan dark buffs + Nitwit haram villagers every 30 seconds
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            long nowTick = System.currentTimeMillis();
            for (Player player : Bukkit.getOnlinePlayers()) {
                updatePlayerRankDisplay(player);
                if (!isIslam(player)) {
                    if (religionModule != null) {
                        religionModule.tickChristianAndSecular(player, nowTick);
                    }
                    continue;
                }
                int iman = getInt(player, imanKey);
                // Faith decay: cannot just earn Iman once and chill
                if (!isInFaithGrace(player) && iman > 0) {
                    long lastFaith = lastFaithActionAt.computeIfAbsent(player.getUniqueId(), k -> nowTick);
                    long lastDecay = lastImanDecayAt.getOrDefault(player.getUniqueId(), 0L);
                    if (shouldDecayPath(nowTick, lastFaith, lastDecay)) {
                        lastImanDecayAt.put(player.getUniqueId(), nowTick);
                        addInt(player, imanKey, -1);
                        updatePlayerRankDisplay(player);
                        player.sendMessage("§7[Вера] §fДавно не было молитвы (/namaz) — Иман немного снизился (-1, всего: " + getInt(player, imanKey) + ").");
                    }
                }
                if (isShaitanEnvoy(player)) {
                    player.getWorld().spawnParticle(Particle.SMOKE, player.getLocation().add(0, 1.0, 0), 18, 0.4, 0.6, 0.4, 0.03);
                    if (isInMosque(player.getLocation())) {
                        player.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 20 * 20, 1));
                        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20 * 20, 1));
                        player.sendActionBar("§4Святыня Мечети жжёт тебя, Посланник Шайтана!");
                    } else {
                        int spdAmp = iman <= -100 ? 1 : 0;
                        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 35, spdAmp));
                        player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 20 * 35, 0));
                        player.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, 20 * 25, 0));
                        if (iman <= -100) {
                            player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 20 * 35, 0));
                        }
                        player.sendActionBar("§4☠ " + getRankPrefix(iman).replace("§f", "").replace("§c", "").trim() + " §8| §cИман: " + iman + " §8| /shaitan");
                    }
                } else if (iman <= -15) {
                    player.sendActionBar("§e✦ Иман низок (" + iman + "). Можешь покаяться: /tawba или /quran");
                } else if (iman >= 100) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 20 * 35, 0));
                    player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * 35, 0));
                    if (isInMosque(player.getLocation())) {
                        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 20, 0));
                    }
                }
                // Spawn Shaitan at night if not in mosque or church
                World w = player.getWorld();
                if (w.getEnvironment() == World.Environment.NORMAL && w.getTime() >= 13500 && w.getTime() <= 22500
                        && !isInMosque(player.getLocation())
                        && (religionModule == null || !religionModule.isInChurch(player.getLocation()))) {
                    long now = System.currentTimeMillis();
                    long lastShaitan = shaitanCooldown.getOrDefault(player.getUniqueId(), 0L);
                    int chance = iman < 0 ? 4 : 12;
                    if (now - lastShaitan >= 150_000L && random.nextInt(chance) == 0) {
                        shaitanCooldown.put(player.getUniqueId(), now);
                        spawnShaitanNear(player);
                    }
                }
                // Jinn temptation whisper in darkness (Tubeteika gives 50% protection)
                ItemStack helmet = player.getInventory().getHelmet();
                boolean wearingTubeteika = "tubeteika".equals(getSpecialTag(helmet));
                if (wearingTubeteika) {
                    player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 2.1, 0), 4, 0.25, 0.1, 0.25);
                }
                if (!isInMosque(player.getLocation()) && player.getLocation().getBlock().getLightLevel() <= 4 && random.nextInt(15) == 0) {
                    if (wearingTubeteika && random.nextBoolean()) {
                        player.sendActionBar("§2✦ Тюбетейка защитила тебя от шёпота Джинна!");
                    } else {
                        long now = System.currentTimeMillis();
                        if (jinnActiveUntil.getOrDefault(player.getUniqueId(), 0L) < now) {
                            jinnActiveUntil.put(player.getUniqueId(), now + 15_000L);
                            player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_AMBIENT, 0.7f, 0.6f);
                            player.sendMessage("§5[Шёпот Джинна] §7«Зачем тебе этот пост... съешь свинину, открой чужой сундук...» §8(Прогони его за 15 сек: /dua, Миском или ПКМ Кораном!)");
                        }
                    }
                }
                // Check if holding haram item in main hand or off-hand
                checkHaramInHands(player);
                for (Entity e : player.getNearbyEntities(24, 10, 24)) {
                    if (e instanceof Villager v && !isProtectedVillager(v)
                            && (sultanateModule == null || sultanateModule.findCityNear(v.getLocation()) == null)) {
                        if (v.getProfession() == Villager.Profession.NONE &&
                                !v.getPersistentDataContainer().has(haramVillagerKey, PersistentDataType.BYTE) &&
                                random.nextInt(10) == 0) {
                            makeNitwit(v, random.nextBoolean());
                        }
                        if (v.getProfession() == Villager.Profession.NITWIT &&
                                v.getPersistentDataContainer().has(haramVillagerKey, PersistentDataType.BYTE) &&
                                random.nextInt(3) == 0) {
                            v.getWorld().dropItemNaturally(v.getLocation().add(0, 1, 0),
                                    new ItemStack(random.nextBoolean() ? Material.PORKCHOP : Material.ROTTEN_FLESH, 1));
                            v.getWorld().spawnParticle(Particle.SMOKE, v.getLocation().add(0, 1.5, 0), 8, 0.3, 0.3, 0.3, 0.02);
                            player.sendMessage("§c[Тунеядец] §7Житель-тунеядец рядом творит харам! Наставь его Кораном (ПКМ)!");
                            break;
                        }
                    }
                }
            }
        }, 20L * 30, 20L * 30);

        getLogger().info("KolbidjonPlugin v4.0.0 запущен!");
    }

    @Override
    public void onDisable() {
        if (cityDistrictModule != null) {
            cityDistrictModule.stopTasks();
        }
        if (cityDiplomacyModule != null) {
            cityDiplomacyModule.stopTasks();
        }
        if (villagerWorkModule != null) {
            villagerWorkModule.stop();
        }
        if (cityMerchantModule != null) {
            cityMerchantModule.stop();
        }
        if (citySurveyorModule != null) {
            citySurveyorModule.stop();
        }
        if (cityAnthemModule != null) {
            cityAnthemModule.stop();
        }
        if (cityGuardModule != null) {
            cityGuardModule.stop();
        }
        if (cityMigrationModule != null) {
            cityMigrationModule.stop();
        }
        if (smartMobAiModule != null) {
            smartMobAiModule.stopTasks();
        }
        if (serverTransferModule != null) {
            serverTransferModule.handleOnDisable();
        }
        if (vanishModule != null) {
            vanishModule.stopTasks();
        }
        if (newYearModule != null) {
            newYearModule.saveData();
        }
        if (dedMorozModule != null) {
            dedMorozModule.stopTasks();
        }
        if (siliconValleyModule != null) {
            siliconValleyModule.stopTasks();
            siliconValleyModule.saveData();
        }
        if (cocaineModule != null) {
            cocaineModule.stopTasks();
            cocaineModule.savePlants();
        }
        if (fenceLeadModule != null) {
            fenceLeadModule.stopTasks();
            fenceLeadModule.saveData();
        }
        for (UUID id : prayingVillagers) {
            Entity e = Bukkit.getEntity(id);
            if (e instanceof Villager v) {
                v.setAI(true);
            }
        }
        prayingVillagers.clear();
        getConfig().set("war.light_wins", lightWins);
        getConfig().set("war.dark_wins", darkWins);
        saveConfig();
    }

    private void broadcastAzan() {
        if (Bukkit.getOnlinePlayers().isEmpty()) {
            return;
        }
        BossBar bar = Bukkit.createBossBar("§6✦ АЗАН! Время Намаза — у вас 90 сек на /namaz ✦", BarColor.YELLOW, BarStyle.SOLID);
        long azanStart = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!isIslam(p) || isInFaithGrace(p)) {
                continue;
            }
            bar.addPlayer(p);
            playArabicAzanMelody(p);
            p.sendMessage("§6§l[АЗАН] §fНаступило время молитвы! Введите §e/namaz §fв течение 90 секунд.");
        }
        gatherVillagersAtMosques();
        Bukkit.getScheduler().runTaskLater(this, bar::removeAll, 20L * 20);
        if (!getConfig().getBoolean("balance.azaan-missed-penalty", false)) return;
        Bukkit.getScheduler().runTaskLater(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!isIslam(p) || isShaitanEnvoy(p) || p.hasPermission("kolbidjon.admin") || isInFaithGrace(p)) {
                    continue;
                }
                long lastDone = lastNamazDoneAt.getOrDefault(p.getUniqueId(), 0L);
                long lastCd = namazCooldown.getOrDefault(p.getUniqueId(), 0L);
                if (lastDone < azanStart && (azanStart - lastCd) > 300_000L && getInt(p, imanKey) > -15) {
                    addInt(p, imanKey, -1);
                    updatePlayerRankDisplay(p);
                    p.sendMessage("§e[Азан] §cТы пропустил время Намаза! (-1 Иман, всего: " + getInt(p, imanKey) + ")");
                }
            }
        }, 20L * 90);
    }

    private void gatherVillagersAtMosques() {
        long now = System.currentTimeMillis();
        if (now < mosqueGatherUntil) {
            return;
        }
        mosqueGatherUntil = now + 13_000L;
        for (Location mosque : mosqueLocations) {
            if (mosque.getWorld() == null || !mosque.getWorld().isChunkLoaded(mosque.getBlockX() >> 4, mosque.getBlockZ() >> 4)) {
                continue;
            }
            List<Villager> targets = new ArrayList<>();
            for (Entity e : mosque.getWorld().getNearbyEntities(mosque, 60, 20, 60)) {
                if (e instanceof Villager v &&
                        !v.getPersistentDataContainer().has(kolbidjonNpcKey, PersistentDataType.BYTE) &&
                        !v.getPersistentDataContainer().has(haramVillagerKey, PersistentDataType.BYTE) &&
                        !v.getPersistentDataContainer().has(structureModule.getApostateNpcKey(), PersistentDataType.BYTE) &&
                        (npcAiModule == null || !npcAiModule.isAiSpecialNpc(v))) {
                    targets.add(v);
                }
            }
            if (targets.isEmpty()) {
                continue;
            }

            // Assign each villager a unique prayer spot around the mosque floor (never on the roof!)
            List<Location> spots = new ArrayList<>();
            int baseY = mosque.getBlockY();
            for (int i = 0; i < targets.size(); i++) {
                double angle = (2.0 * Math.PI * i) / Math.max(1, targets.size());
                double radius = 1.8 + (i / 8) * 1.2;
                Location s = mosque.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
                double floorY = findFloorNearY(mosque.getWorld(), s.getBlockX(), baseY, s.getBlockZ());
                if (floorY < 0) {
                    s = mosque.clone();
                } else {
                    s.setY(floorY);
                }
                spots.add(s);
            }

            // Drive villagers toward their unique spots every second for 12 seconds, then animate Namaz bows
            for (int sec = 0; sec < 12; sec++) {
                final int tickSec = sec;
                Bukkit.getScheduler().runTaskLater(this, () -> {
                    if (mosque.getWorld() == null) {
                        return;
                    }
                    for (int i = 0; i < targets.size(); i++) {
                        Villager v = targets.get(i);
                        Location spot = spots.get(i);
                        if (!v.isValid() || v.isDead()) {
                            continue;
                        }
                        double distToSpotSq = v.getLocation().distanceSquared(spot);
                        if (distToSpotSq <= 2.25) {
                            prayingVillagers.add(v.getUniqueId());
                            v.getPathfinder().stopPathfinding();
                            v.setAI(false);
                            Location look = v.getLocation().clone();
                            org.bukkit.util.Vector dir = mosque.toVector().subtract(v.getLocation().toVector());
                            if (dir.lengthSquared() > 0.01) {
                                look.setDirection(dir);
                            }
                            // Alternate head bow down/up every second to look like Namaz
                            look.setPitch((tickSec % 2 == 0) ? 55.0f : 5.0f);
                            v.teleport(look);
                            v.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, v.getLocation().add(0, 1.8, 0), 4, 0.2, 0.2, 0.2);
                        } else if (!prayingVillagers.contains(v.getUniqueId())) {
                            v.getPathfinder().moveTo(spot, 1.15);
                            if (tickSec == 5 && distToSpotSq > 16.0) {
                                v.teleport(spot);
                            }
                        }
                    }
                }, 20L * sec);
            }

            // Release villagers after 13 seconds
            Bukkit.getScheduler().runTaskLater(this, () -> {
                for (Villager v : targets) {
                    if (prayingVillagers.remove(v.getUniqueId()) && v.isValid()) {
                        v.setAI(true);
                    }
                }
            }, 20L * 13);
        }
    }

    private double findFloorNearY(World w, int x, int baseY, int z) {
        for (int dy = 0; dy <= 2; dy++) {
            for (int sign : (dy == 0 ? new int[]{0} : new int[]{1, -1})) {
                int y = baseY + dy * sign;
                Block below = w.getBlockAt(x, y - 1, z);
                Block feet = w.getBlockAt(x, y, z);
                Block head = w.getBlockAt(x, y + 1, z);
                if (below.getType().isSolid() && feet.isPassable() && head.isPassable()) {
                    return y;
                }
            }
        }
        return -1;
    }

    private void playArabicAzanMelody(Player p) {
        p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1.0f, 0.85f);
    }

    private void playArabicNamazMelody(Player p) {
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
    }

    private void playArabicBlessingMelody(Player p) {
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.2f);
    }

    // --- Ranks, Mosques, Ramadan, Shaitan Helpers ---

    public boolean isShaitanEnvoy(Player player) {
        return isIslam(player) && getInt(player, imanKey) <= -20;
    }

    private String getRankPrefix(int iman) {
        if (iman <= -100) return "§4§l[Архи-Шайтан] §c";
        if (iman <= -60) return "§4[Владыка Тьмы] §c";
        if (iman <= -20) return "§4[Посланник Шайтана] §c";
        if (iman < 0) return "§c[Грешник] §f";
        if (iman < 25) return "§7[Путник] §f";
        if (iman < 50) return "§a[Праведник] §f";
        if (iman < 75) return "§b[Муджахид] §f";
        if (iman < 100) return "§3[Хафиз] §f";
        return "§6§l[Алим] §f";
    }

    public void updatePlayerRankDisplay(Player player) {
        int iman = getInt(player, imanKey);
        String prefix = getDisplayPrefix(player, iman);
        cachedDisplayPrefix.put(player.getUniqueId(), prefix);
        player.setPlayerListName(prefix + player.getName());
        getConfig().set("scores." + player.getUniqueId() + ".name", player.getName());
        getConfig().set("scores." + player.getUniqueId() + ".iman", iman);
    }

    private String getDisplayPrefix(Player player, int iman) {
        String cityTag = sultanateModule != null ? sultanateModule.getPlayerCityTag(player) : "";
        if (religionModule != null) {
            ReligionModule.Faith faith = religionModule.getFaith(player);
            if (faith == ReligionModule.Faith.NONE) {
                return cityTag + "§7[Путник] §f";
            }
            if (faith == ReligionModule.Faith.CHRISTIANITY) {
                return cityTag + religionModule.getChristianRankPrefix(religionModule.getPiety(player));
            }
            if (faith == ReligionModule.Faith.BUDDHISM) {
                return cityTag + religionModule.getBuddhismRankPrefix(religionModule.getKarma(player));
            }
            if (faith == ReligionModule.Faith.SECULAR) {
                return cityTag + religionModule.getSecularRankPrefix(religionModule.getSecularMerit(player));
            }
        }
        return cityTag + getRankPrefix(iman);
    }

    private void loadMosques() {
        mosqueLocations.clear();
        List<String> raw = getConfig().getStringList("mosques");
        for (String s : raw) {
            String[] parts = s.split(",");
            if (parts.length == 4) {
                World w = Bukkit.getWorld(parts[0]);
                if (w != null) {
                    try {
                        mosqueLocations.add(new Location(w,
                                Double.parseDouble(parts[1]),
                                Double.parseDouble(parts[2]),
                                Double.parseDouble(parts[3])));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
    }


    private void saveMosques() {
        List<String> raw = new ArrayList<>();
        for (Location loc : mosqueLocations) {
            if (loc.getWorld() != null) {
                raw.add(loc.getWorld().getName() + "," + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ());
            }
        }
        getConfig().set("mosques", raw);
        saveConfig();
    }

    public boolean isInMosque(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return false;
        }
        for (Location m : mosqueLocations) {
            if (m.getWorld() != null && m.getWorld().equals(loc.getWorld()) && m.distanceSquared(loc) <= 25.0 * 25.0) {
                return true;
            }
        }
        return false;
    }

    private boolean isRamadanDay(World world) {
        if (world == null || world.getEnvironment() != World.Environment.NORMAL) {
            return false;
        }
        long day = world.getFullTime() / 24000L;
        return day % 2 == 0;
    }

    private void checkRamadanCycle() {
        World overworld = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        if (overworld == null || Bukkit.getOnlinePlayers().isEmpty()) {
            return;
        }
        long day = overworld.getFullTime() / 24000L;
        long time = overworld.getTime();
        if (isRamadanDay(overworld)) {
            if (time < 1200 && lastAnnouncedDay != day) {
                lastAnnouncedDay = day;
                lastSunsetAnnounced = false;
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (isIslam(p)) {
                        p.sendMessage("§e§l[РАМАДАН] §fНаступил день поста! От рассвета до заката нельзя есть без крайней нужды.");
                    }
                }
            } else if (time >= 12000 && time < 13500 && !lastSunsetAnnounced) {
                lastSunsetAnnounced = true;
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (isIslam(p)) {
                        p.sendMessage("§6§l[ИФТАР] §fСолнце зашло! Время разговения — первая халяльная еда даст бонус Имана!");
                    }
                }
            }
        }
    }


    private void spawnShaitanNear(Player player) {
        Location base = player.getLocation();
        if (cityDistrictModule != null && cityDistrictModule.isInOrNearAnyCity(base.getChunk())) {
            return;
        }
        double angle = random.nextDouble() * Math.PI * 2;
        Location spawnLoc = base.clone().add(Math.cos(angle) * 10, 0, Math.sin(angle) * 10);
        spawnLoc.setY(player.getWorld().getHighestBlockYAt(spawnLoc) + 1);
        if (spawnLoc.getBlock().getLightFromBlocks() >= 8) {
            return;
        }
        if (cityDistrictModule != null && cityDistrictModule.isInOrNearAnyCity(spawnLoc.getChunk())) {
            return;
        }

        WitherSkeleton shaitan = (WitherSkeleton) player.getWorld().spawnEntity(spawnLoc, EntityType.WITHER_SKELETON);
        shaitan.setCustomName("§4§lШайтан-Искуситель");
        shaitan.setCustomNameVisible(true);
        if (shaitan.getAttribute(Attribute.MAX_HEALTH) != null) {
            shaitan.getAttribute(Attribute.MAX_HEALTH).setBaseValue(36.0);
            shaitan.setHealth(36.0);
        }
        if (shaitan.getEquipment() != null) {
            shaitan.getEquipment().setHelmet(new ItemStack(Material.NETHERITE_HELMET));
            shaitan.getEquipment().setItemInMainHand(new ItemStack(Material.IRON_SWORD));
            shaitan.getEquipment().setHelmetDropChance(0.0f);
            shaitan.getEquipment().setItemInMainHandDropChance(0.0f);
        }
        shaitan.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 120, 0));
        shaitan.getPersistentDataContainer().set(shaitanKey, PersistentDataType.BYTE, (byte) 1);

        if (isShaitanEnvoy(player)) {
            Player target = null;
            for (Entity e : player.getNearbyEntities(20, 8, 20)) {
                if (e instanceof Player other && !isShaitanEnvoy(other)) {
                    target = other;
                    break;
                }
            }
            shaitan.setTarget(target);
            player.playSound(player.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 0.6f, 1.1f);
            player.sendMessage("§4[Шайтан-Искуситель] §cПриветствую тебя, Посланник Шайтана! Я на твоей стороне!");
        } else {
            shaitan.setTarget(player);
            player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.5f, 1.4f);
            player.sendMessage("§4[Испытание] §cНочью рядом появился Шайтан-Искуситель! Победи его, чтобы укрепить Иман!");
        }
    }


    // --- Custom Islamic Books & Items ---

    ItemStack createArabicGuideBook() {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK, 1);
        BookMeta meta = (BookMeta) book.getItemMeta();
        if (meta != null) {
            meta.setTitle("§a§lАрабский за 5 минут (для русских)");
            meta.setAuthor("Колбиджон и Учёные");
            meta.setPages(
                    "§0§lКАК ЧИТАТЬ ПО-АРАБСКИ\n§8Быстрый старт для русских\n\n1. Читают СПРАВА НАЛЕВО.\n2. Заглавных букв нет.\n3. Почти все буквы в слове соединяются вязью.\n4. Гласные — это чёрточки (огласовки) над/под буквой:\n  َ = [а]   ِ = [и]   ُ = [у]\n  ْ = нет гласной (сукун)\n  ّ = удвоение буквы",
                    "§0§lАЛФАВИТ: ЧАСТЬ 1\n\nا = [а/э] (палка)\nب = [б] (1 точка снизу)\nت = [т] (2 точки сверху)\nث = [с] (3 точки сверху)\nج = [дж] (точка внутри)\nح = [х] (мягкое х)\nخ = [х'] (твёрдое х)\nد = [д], ذ = [з]\nر = [р], ز = [з]",
                    "§0§lАЛФАВИТ: ЧАСТЬ 2\n\nس = [с], ش = [ш]\nص/ض = твёрдые [с]/[д]\nط/ظ = твёрдые [т]/[з]\nع = [а'] (гортанная)\nغ = [г'] (картавое г)\nف = [ф], ق = [к]\nك = [к], ل = [л]\nم = [м], ن = [н]\nه = [х], و = [в/у], ي = [й/и]",
                    "§0§lРАЗБОР ПО СЛОВАМ\n\nبِسْمِ (Би-сми)\nبِ = [би] + سْ = [с] + مِ = [ми]\n\nاللَّهِ (Алла́хи)\nا + ل + ل + ه\n\nالْحَمْدُ (Аль-хамду)\nاَلْ = [аль] + حَمْ = [хам] + دُ = [ду]",
                    "§0§lФРАЗЫ НА КАЖДЫЙ ДЕНЬ\n\nبِسْمِ اللَّهِ\n[Бисмилля́х] — Во имя Аллаха\n\nالْحَمْدُ لِلَّهِ\n[Альхамдулилля́х] — Хвала Аллаху\n\nسُبْحَانَ اللَّهِ\n[Субханалла́х] — Слава Аллаху\n\nاللَّهُ أَكْبَرُ\n[Алла́ху А́кбар] — Аллах Велик",
                    "§0§lЕЩЁ ВАЖНЫЕ ФРАЗЫ\n\nأَسْتَغْفِرُ اللَّهَ\n[Астагфирулла́х] — Прости, Аллах\n\nإِنْ شَاءَ اللَّهُ\n[Ин ша́а Алла́х] — Если пожелает Аллах\n\nمَا شَاءَ اللَّهُ\n[Ма ша́а Алла́х] — Как пожелал Аллах\n\nالسَّلَامُ عَلَيْكُمْ\n[Ас-саля́му алейкум] — Мир вам!",
                    "§0§lСУРА АЛЬ-ФАТИХА\n(транскрипция для чтения)\n\n1. Бисмилля́хи-р-Рахма́ни-р-Рахи́м.\n2. Аль-хамду лилля́хи Раббиль-а́лями́н.\n3. Ар-Рахма́ни-р-Рахи́м.\n4. Ма́лики яуми-д-ди́н.\n5. Ийя́ка на'буду ва ийя́ка наста'и́н.\n6. Ихдина-с-сыра́таль-мустаки́м."
            );
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "arabic_book");
            book.setItemMeta(meta);
        }
        applyItemVisuals(book, "arabic_book");
        return book;
    }

    ItemStack createQuranBook() {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK, 1);
        BookMeta meta = (BookMeta) book.getItemMeta();
        if (meta != null) {
            meta.setTitle("§6§lСвященный Коран");
            meta.setAuthor("Ниспослано верующим");
            meta.setPages(
                    "§0§lСВЯЩЕННЫЙ КОРАН\n§8Полное руководство сервера\n\nبِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ\nВо имя Аллаха, Милостивого, Милосердного!\n\n§2Shift+ПКМ§0 этой книгой или §2/quran menu§0 открывает удобный интерфейс со всеми законами!",
                    "§0§l1. СУРА АЛЬ-ФАТИХА\n\nХвала Аллаху, Господу миров, Милостивому, Милосердному, Властелину Дня воздаяния!\nТебе одному мы поклоняемся и Тебя одного молим о помощи.\nВеди нас прямым путём!",
                    "§0§l112. СУРА АЛЬ-ИХЛЯС\n\nقُلْ هُوَ اللَّهُ أَحَدٌ\nСкажи: «Он — Аллах Единый, Аллах Самодостаточный.\nОн не родил и не был рождён, и нет никого, равного Ему».",
                    "§0§l113. АЛЬ-ФАЛАК И 114. АН-НАС\n\n«Прибегаю к защите Господа рассвета от зла того, что Он сотворил...»\n«Прибегаю к защите Господа людей, Царя людей, от зла искусителя...»",
                    "§0§lЗАКОНЫ ХАЛЯЛЬ И ХАРАМ\n\n- Ешь только Халяль: говядину, баранину, курицу, рыбу, хлеб, финики.\n- Свинина, гниль, мат и воровство чужих сундуков — ХАРАМ!\n- Держание харама в руках карается!",
                    "§0§lСВЕТ И ТЬМА\n\n§2Светлый путь (/halal):§0\n+10, +25, +50, +75, +100 (Алим).\n\n§4Тёмный путь (/shaitan):§0\n-20 (Посланник Шайтана), -40, -60, -80, -100 (Архи-Шайтан).\nИскупление: §4/tawba§0 (через боль!).",
                    "§0§lКОМАНДЫ СЕРВЕРА\n\n/quran menu — интерфейс Корана\n/arabic — учить арабский\n/namaz — намаз\n/halal top — топ игроков\n/saints — праведники\n/islam — атрибутика\n/war — счёт Света и Тьмы"
            );
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "quran");
            book.setItemMeta(meta);
        }
        applyItemVisuals(book, "quran");
        return book;
    }

    ItemStack createPrayerMat() {
        ItemStack item = new ItemStack(Material.RED_CARPET, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§6§lКоврик для Намаза (Саджада)");
            meta.setLore(Arrays.asList(
                    "§7Поставь и встань на него при /namaz:",
                    "§7молитва быстрее (5 сек) и даёт +3 Иман!"
            ));
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "prayer_mat");
            item.setItemMeta(meta);
        }
        applyItemVisuals(item, "prayer_mat");
        return item;
    }

    ItemStack createTasbih() {
        ItemStack item = new ItemStack(Material.AMETHYST_SHARD, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§b§lТасбих (Чётки 33 бусины)");
            meta.setLore(Arrays.asList(
                    "§7Нажимай ПКМ для зикра (33 раза):",
                    "§eНа 33-й бусине: +1 Иман и Удача!"
            ));
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "tasbih");
            item.setItemMeta(meta);
        }
        applyItemVisuals(item, "tasbih");
        return item;
    }

    ItemStack createZamzamWater() {
        ItemStack item = new ItemStack(Material.POTION, 1);
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        if (meta != null) {
            meta.setBasePotionType(PotionType.WATER);
            meta.setDisplayName("§b§lСвященная Вода Зам-Зам");
            meta.setLore(Arrays.asList("§7Снимает тошноту/отравление и лечит 4 HP (+1 Иман)."));
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "zamzam");
            item.setItemMeta(meta);
        }
        applyItemVisuals(item, "zamzam");
        return item;
    }

    ItemStack createDates() {
        ItemStack item = new ItemStack(Material.SWEET_BERRIES, 4);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§6§lФиники из Медины");
            meta.setLore(Arrays.asList("§7Благословенный плод Сунны. (+1 Иман)"));
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "dates");
            item.setItemMeta(meta);
        }
        applyItemVisuals(item, "dates");
        return item;
    }

    ItemStack createMisk() {
        ItemStack item = new ItemStack(Material.BLAZE_POWDER, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§d§lМиск (Благовоние Уд)");
            meta.setLore(Arrays.asList("§7ПКМ — окурить пространство благовонием."));
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "misk");
            item.setItemMeta(meta);
        }
        applyItemVisuals(item, "misk");
        return item;
    }

    ItemStack createTubeteika() {
        ItemStack item = new ItemStack(Material.LEATHER_HELMET, 1);
        LeatherArmorMeta meta = (LeatherArmorMeta) item.getItemMeta();
        if (meta != null) {
            meta.setColor(Color.fromRGB(22, 130, 65));
            meta.setDisplayName("§2§lБлагословенная Тюбетейка");
            meta.setLore(Arrays.asList("§7Традиционный головной убор праведника."));
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "tubeteika");
            item.setItemMeta(meta);
        }
        applyItemVisuals(item, "tubeteika");
        return item;
    }

    ItemStack createIslamicBanner() {
        ItemStack item = new ItemStack(Material.GREEN_BANNER, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§2§lЗнамя Мечети (Безопасная зона)");
            meta.setLore(Arrays.asList(
                    "§7Поставь на землю, чтобы создать Мечеть (радиус 25 бл.):",
                    "§a- Отключено PvP и спавн монстров",
                    "§a- Намаз даёт +4 Иман!",
                    "§cТребует Ислам и Иман ≥ 10!"
            ));
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "islamic_banner");
            item.setItemMeta(meta);
        }
        applyItemVisuals(item, "islamic_banner");
        return item;
    }

    ItemStack createSacredLadder() {
        ItemStack item = new ItemStack(Material.LADDER, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§6§lСвященная Лестница к Аллаху");
            meta.setLore(Arrays.asList("§7ПКМ в воздухе или подъём дарует вознесение!"));
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "sacred_ladder");
            item.setItemMeta(meta);
        }
        applyItemVisuals(item, "sacred_ladder");
        return item;
    }

    ItemStack createHalalShawarma() {
        ItemStack item = new ItemStack(Material.COOKED_BEEF, 2);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§a§lХаляльная Шаурма от Колбиджона");
            meta.setLore(Arrays.asList("§7100% Халяль. +Скорость на 8 сек."));
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "halal_shawarma");
            item.setItemMeta(meta);
        }
        applyItemVisuals(item, "halal_shawarma");
        return item;
    }

    ItemStack createSacredPlov() {
        ItemStack item = new ItemStack(Material.RABBIT_STEW, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§6§lСвященный Плов Колбиджона");
            meta.setLore(Arrays.asList("§7Приготовлен с молитвой. +Насыщение на 5 сек."));
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "sacred_plov");
            item.setItemMeta(meta);
        }
        applyItemVisuals(item, "sacred_plov");
        return item;
    }

    ItemStack createIblisDagger() {
        ItemStack item = new ItemStack(Material.IRON_SWORD, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§4§lКинжал Искушения");
            meta.setLore(Arrays.asList("§7Тёмное оружие Посланника Шайтана.", "§cПри ударе накладывает Иссушение I на 3 сек."));
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "iblis_dagger");
            item.setItemMeta(meta);
        }
        applyItemVisuals(item, "iblis_dagger");
        return item;
    }

    ItemStack createJinnEye() {
        ItemStack item = new ItemStack(Material.SOUL_TORCH, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§5§lОко Джинна");
            meta.setLore(Arrays.asList("§7ПКМ — ослепляет Тьмой всех праведников", "§7в радиусе 8 блоков (кулдаун 60 сек)."));
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "jinn_eye");
            item.setItemMeta(meta);
        }
        applyItemVisuals(item, "jinn_eye");
        return item;
    }

    ItemStack createAbyssElixir() {
        ItemStack item = new ItemStack(Material.POTION, 1);
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        if (meta != null) {
            meta.setColor(Color.fromRGB(90, 0, 20));
            meta.setDisplayName("§4§lЭликсир Бездны");
            meta.setLore(Arrays.asList("§7Лечит 6 HP и даёт Скорость II Посланнику Шайтана.", "§cПраведников отравляет!"));
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "abyss_elixir");
            item.setItemMeta(meta);
        }
        applyItemVisuals(item, "abyss_elixir");
        return item;
    }

    ItemStack createDarkLeap() {
        ItemStack item = new ItemStack(Material.NETHER_BRICK_FENCE, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§4§lТёмный Рывок Бездны");
            meta.setLore(Arrays.asList("§7ПКМ — тёмный прыжок вперёд (кулдаун 15 сек)."));
            meta.getPersistentDataContainer().set(specialItemKey, PersistentDataType.STRING, "dark_leap");
            item.setItemMeta(meta);
        }
        applyItemVisuals(item, "dark_leap");
        return item;
    }

    public String getSpecialTag(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        return meta == null ? null : meta.getPersistentDataContainer().get(specialItemKey, PersistentDataType.STRING);
    }

    // --- Iman & Strict Punishment Helpers ---

    private int getInt(Player player, NamespacedKey key) {
        return player.getPersistentDataContainer().getOrDefault(key, PersistentDataType.INTEGER, 0);
    }

    private void addInt(Player player, NamespacedKey key, int delta) {
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        pdc.set(key, PersistentDataType.INTEGER, pdc.getOrDefault(key, PersistentDataType.INTEGER, 0) + delta);
    }

    public boolean isBlockPlayerPlaced(Block block) {
        return isPlayerPlaced(block);
    }

    public boolean hasHaramInInventory(Player player) {
        for (ItemStack it : player.getInventory().getContents()) {
            if (it != null && HARAM_FOODS.contains(it.getType())) {
                return true;
            }
        }
        return false;
    }

    public boolean hasHolyItemInInventory(Player player) {
        for (ItemStack it : player.getInventory().getContents()) {
            String tag = getSpecialTag(it);
            if (tag != null && (HOLY_ITEM_TAGS.contains(tag)
                    || tag.equals("christian_bible") || tag.equals("christian_cross")
                    || tag.equals("easter_kulich") || tag.equals("church_banner"))) {
                return true;
            }
        }
        return false;
    }

    public boolean hasDarkItemInInventory(Player player) {
        for (ItemStack it : player.getInventory().getContents()) {
            String tag = getSpecialTag(it);
            if (tag != null && (tag.equals("iblis_dagger") || tag.equals("jinn_eye")
                    || tag.equals("abyss_elixir") || tag.equals("dark_leap") || tag.equals("shadow_seal"))) {
                return true;
            }
        }
        return false;
    }

    public void giveIslamicStarterBooksIfMissing(Player player) {
        upgradePlayerBooks(player);
        if (!hasBookTag(player, "quran")) {
            player.getInventory().addItem(createQuranBook());
        }
        if (!hasBookTag(player, "arabic_book")) {
            player.getInventory().addItem(createArabicGuideBook());
        }
    }

    public void renounceLightToDark(Player player) {
        int cur = getInt(player, imanKey);
        int next = Math.min(cur, -5);
        player.getPersistentDataContainer().set(imanKey, PersistentDataType.INTEGER, next);
        player.getWorld().spawnParticle(Particle.SMOKE, player.getLocation().add(0, 1.0, 0), 25, 0.4, 0.6, 0.4, 0.03);
        player.playSound(player.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 0.8f, 0.75f);
        updatePlayerRankDisplay(player);
        player.sendMessage("§4§l[Отречение от Света] §cТы вступил на первую ступень падения (Иман: " + next + " — Грешник). Чтобы стать Посланником Шайтана (-20), докажи верность тьме и пройди Кровавый Ритуал!");
    }

    public void initiateDarkPact(Player player) {
        int cur = getInt(player, imanKey);
        if (cur > -5) {
            player.sendMessage("§4[Тёмный Ритуал] §cТвоя душа ещё слишком чиста (Иман=" + cur + ", нужно ≤ -5)! Сначала пади во грех.");
            return;
        }
        if (religionModule != null) {
            List<String> miss = religionModule.checkDarkPactMissing(player);
            if (!miss.isEmpty()) {
                player.sendMessage("§4[Кровавый Ритуал] §cОтступник отверг тебя! Не хватает: §e" + String.join(", ", miss));
                return;
            }
            religionModule.consumePlainMaterial(player, Material.COPPER_INGOT, 12);
            religionModule.consumePlainMaterial(player, Material.ROTTEN_FLESH, 4);
            religionModule.consumePlainMaterial(player, Material.SPIDER_EYE, 2);
            religionModule.consumePlainMaterial(player, Material.BONE, 2);
            player.setLevel(Math.max(0, player.getLevel() - 4));
        }
        int next = Math.min(cur, -20);
        player.getPersistentDataContainer().set(imanKey, PersistentDataType.INTEGER, next);
        player.getWorld().spawnParticle(Particle.SMOKE, player.getLocation().add(0, 1.0, 0), 40, 0.5, 0.7, 0.5, 0.04);
        player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.8f, 0.7f);
        updatePlayerRankDisplay(player);
        Bukkit.broadcastMessage("§4§l[ТЁМНАЯ ПРИСЯГА] §cИгрок §4" + player.getName() + " §cпринёс кровавую жертву у Святилища и стал §4Посланником Шайтана§c!");
        player.sendMessage("§4§l[Посвящение Бездны] §cТвоя душа отмечена печатью Иблиса! (Иман: " + next + ", команды: §f/shaitan§c)");
    }

    private double getMaxHealthSafe(Player player) {
        var attr = player.getAttribute(Attribute.MAX_HEALTH);
        return attr != null ? attr.getValue() : 20.0;
    }

    private void punishSin(Player player, int imanPenalty, double damage, String reason) {
        int softPenalty = Math.max(1, imanPenalty / 2);
        addInt(player, imanKey, -softPenalty);
        addInt(player, sinsCountKey, 1);
        int iman = getInt(player, imanKey);

        long now = System.currentTimeMillis();
        long lastMsg = punishReminderCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - lastMsg >= 8_000L) {
            punishReminderCooldown.put(player.getUniqueId(), now);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
            player.sendMessage("§e[Напоминание веры] §f" + reason + " §7(-" + softPenalty + " Иман, всего: " + iman + ")");
        }
        updatePlayerRankDisplay(player);

        if (iman <= -20 && iman + softPenalty > -20) {
            Bukkit.broadcastMessage("§4§l[ТЬМА] §cИгрок §4" + player.getName() + " §cокончательно погряз в грехах и стал §4Посланником Шайтана§c!");
            player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.8f, 0.7f);
        }
        if (iman <= -100 && iman + softPenalty > -100) {
            Bukkit.broadcastMessage("§4§l[БЕЗДНА] §cИгрок §4" + player.getName() + " §cдостиг -100 Имана и стал §4§lАрхи-Шайтаном§c!");
            player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 1.0f, 0.5f);
        }
    }


    private void punishSinOrCivil(Player player, int imanPenalty, double damage, String reason) {
        if (isIslam(player)) {
            punishSin(player, imanPenalty, damage, reason);
            return;
        }
        long now = System.currentTimeMillis();
        boolean canMsg = now - punishReminderCooldown.getOrDefault(player.getUniqueId(), 0L) >= 8_000L;
        if (canMsg) {
            punishReminderCooldown.put(player.getUniqueId(), now);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
        }
        if (religionModule != null && religionModule.getFaith(player) == ReligionModule.Faith.CHRISTIANITY) {
            int pietyPenalty = Math.max(1, imanPenalty / 3);
            religionModule.addPiety(player, -pietyPenalty);
            updatePlayerRankDisplay(player);
            if (canMsg) {
                player.sendMessage("§e[Закон и вера] §f" + reason + " §7(-" + pietyPenalty + " Благочестие, всего: " + religionModule.getPiety(player) + ")");
            }
        } else if (religionModule != null && religionModule.getFaith(player) == ReligionModule.Faith.SECULAR) {
            int meritPenalty = Math.max(1, imanPenalty / 3);
            religionModule.addSecularMerit(player, -meritPenalty);
            updatePlayerRankDisplay(player);
            if (canMsg) {
                player.sendMessage("§e[Порядок Султаната] §f" + reason + " §7(-" + meritPenalty + " Доблесть, всего: " + religionModule.getSecularMerit(player) + ")");
            }
        } else {
            if (canMsg) {
                player.sendMessage("§e[Порядок Султаната] §f" + reason);
            }
        }
    }

    private String normalizeForFilter(String input) {
        String s = input.toLowerCase()
                .replace('0', 'о').replace('3', 'з').replace('6', 'б')
                .replace('@', 'а').replace('1', 'и').replace('$', 'с')
                .replace('a', 'а').replace('e', 'е').replace('o', 'о')
                .replace('p', 'р').replace('c', 'с').replace('x', 'х')
                .replace('y', 'у').replace('k', 'к').replace('m', 'м')
                .replace('t', 'т');
        return s.replaceAll("[^а-яёa-z]", "");
    }

    private boolean containsProfanity(String message) {
        String[] rawTokens = message.toLowerCase().split("[\\s.,!?;:\"'()\\[\\]{}_/\\\\-]+");
        for (String tok : rawTokens) {
            String cleanTok = tok.replaceAll("[^а-яёa-z]", "");
            String normTok = normalizeForFilter(tok);
            if (BAD_WORDS_EXACT.contains(cleanTok) || BAD_WORDS_EXACT.contains(normTok)) {
                return true;
            }
        }
        String lowerCollapsed = message.toLowerCase().replaceAll("[^а-яёa-z]", "");
        String normCollapsed = normalizeForFilter(message);
        for (String bad : BAD_WORDS_SUBSTRINGS) {
            if (lowerCollapsed.contains(bad) || normCollapsed.contains(bad)) {
                return true;
            }
        }
        return false;
    }

    // --- Commands ---

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("vanish")) {
            return vanishModule != null && vanishModule.handleCommand(sender, args);
        }
        if (command.getName().equalsIgnoreCase("limbo")) {
            String[] forwarded = new String[args.length + 1];
            forwarded[0] = "limbo";
            System.arraycopy(args, 0, forwarded, 1, args.length);
            return serverTransferModule != null && serverTransferModule.handleLimboCommand(sender, forwarded);
        }
        if (command.getName().equalsIgnoreCase("kolbidjon") && args.length > 0
                && (args[0].equalsIgnoreCase("limbo") || args[0].equalsIgnoreCase("лимбо"))) {
            return serverTransferModule != null && serverTransferModule.handleLimboCommand(sender, args);
        }
        if (command.getName().equalsIgnoreCase("rvote")) {
            return serverTransferModule != null && serverTransferModule.handleVoteCommand(sender, args);
        }
        if (command.getName().equalsIgnoreCase("kolbidjon") && args.length >= 2
                && (args[0].equalsIgnoreCase("restart") || args[0].equalsIgnoreCase("рестарт"))
                && (args[1].equalsIgnoreCase("vote") || args[1].equalsIgnoreCase("голос"))) {
            String[] voteArgs = args.length >= 3 ? new String[]{args[2]} : new String[0];
            return serverTransferModule != null && serverTransferModule.handleVoteCommand(sender, voteArgs);
        }
        if (command.getName().equalsIgnoreCase("kolbidjon") && args.length > 0 && sender.hasPermission("kolbidjon.admin")) {
            String sub = args[0].toLowerCase();
            if (sub.equals("aitest")) {
                npcAiModule.testConnectionAsync(sender);
                return true;
            }
            if (sub.equals("reload") || sub.equals("перезагрузить")) {
                reloadConfig();
                registerConfigDefaults();
                if (cocaineModule != null) {
                    cocaineModule.reloadSettings();
                }
                if (dedMorozModule != null) {
                    dedMorozModule.reloadSettings();
                }
                if (stackSizeModule != null) {
                    stackSizeModule.reloadSettings();
                    stackSizeModule.syncRecipes();
                    stackSizeModule.normalizeAllOnlinePlayers();
                }
                sender.sendMessage("§a[Kolbidjon] §fКонфигурация (config.yml) перезагружена!");
                return true;
            }
            if (sub.equals("stacksize") || sub.equals("stack") || sub.equals("стак")) {
                return stackSizeModule != null && stackSizeModule.handleAdminCommand(sender, args);
            }
            if (sub.equals("restart") || sub.equals("рестарт")) {
                return serverTransferModule != null && serverTransferModule.handleRestartCommand(sender, args);
            }
            if (sub.equals("limbo") || sub.equals("лимбо")) {
                return serverTransferModule != null && serverTransferModule.handleLimboCommand(sender, args);
            }
            if ((sub.equals("structure") || sub.equals("структура")) && args.length >= 2
                    && (args[1].equalsIgnoreCase("clean") || args[1].equalsIgnoreCase("очистить"))) {
                if (structureModule != null) {
                    structureModule.cleanGhostStructures(sender);
                }
                return true;
            }
            if (sub.equals("items") || sub.equals("предметы")) {
                sender.sendMessage("§6§lПредметы Kolbidjon (" + KolbidjonItemsModule.MODEL_SPECS.size() + "):");
                sender.sendMessage("§f" + String.join("§7, §f", KolbidjonItemsModule.MODEL_SPECS.keySet()));
                sender.sendMessage("§7Выдать один: §e/kolbidjon item <id> [игрок] §7| Все 30: §e/kolbidjon item all [игрок]");
                return true;
            }
            if (sub.equals("testkit") || sub.equals("item") || sub.equals("предмет")) {
                boolean isTestkit = sub.equals("testkit");
                if (!isTestkit && args.length < 2) {
                    sender.sendMessage("§eИспользование: §f/kolbidjon item <id|all> [игрок] §7(список: §f/kolbidjon items§7)");
                    return true;
                }
                String itemArg = isTestkit ? "all" : args[1];
                String targetName = isTestkit ? (args.length >= 2 ? args[1] : null) : (args.length >= 3 ? args[2] : null);
                Player target;
                if (targetName != null) {
                    target = Bukkit.getPlayerExact(targetName);
                    if (target == null) target = Bukkit.getPlayer(targetName);
                    if (target == null) {
                        sender.sendMessage("§cИгрок не найден в сети: §f" + targetName);
                        return true;
                    }
                } else if (sender instanceof Player p) {
                    target = p;
                } else {
                    sender.sendMessage("§eИз консоли укажите игрока: §f/kolbidjon item " + itemArg + " <игрок>");
                    return true;
                }
                if (itemsModule == null) {
                    sender.sendMessage("§cМодуль предметов ещё не инициализирован.");
                    return true;
                }
                if (itemArg.equalsIgnoreCase("all") || itemArg.equalsIgnoreCase("все")) {
                    int count = itemsModule.giveAllItems(target);
                    sender.sendMessage("§aВыдано §f" + count + " §aкастомных предметов Kolbidjon игроку §e" + target.getName() + "§a (лишнее упало к ногам).");
                    if (!sender.equals(target)) {
                        target.sendMessage("§6[Kolbidjon] §aВам выдан полный тестовый набор (§f" + count + " §aпредметов)!");
                    }
                    return true;
                }
                if (!itemsModule.giveItem(target, itemArg)) {
                    sender.sendMessage("§cНеизвестный предмет: §f" + itemArg + "§c. Список: §e/kolbidjon items");
                    return true;
                }
                String resolved = KolbidjonItemsModule.resolveModelId(itemArg);
                sender.sendMessage("§aВыдан предмет §f" + resolved + " §aигроку §e" + target.getName());
                return true;
            }
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Команда доступна только игрокам.");
            return true;
        }

        String cmd = command.getName().toLowerCase();
        switch (cmd) {
            case "religion", "church", "prayer", "meditate" -> {
                return religionModule.handleCommand(sender, command, args);
            }
            case "city", "sultan" -> {
                return sultanateModule.handleCommand(sender, args);
            }
            case "guide", "discoveries" -> {
                return mysteryModule.handleCommand(sender, command, args);
            }
            case "kolbidjon" -> {
                if (args.length > 0 && (player.isOp() || player.hasPermission("kolbidjon.admin"))) {
                    String sub = args[0].toLowerCase();
                    if (sub.equals("structure") || sub.equals("структура")) {
                        if (args.length < 2) {
                            player.sendMessage("§eИспользование: §f/kolbidjon structure <caravanserai|chapel|shrine|oasis|observatory|forge>");
                            return true;
                        }
                        structureModule.spawnStructureCommand(player, args[1]);
                        return true;
                    } else if (sub.equals("locate") || sub.equals("найти")) {
                        String targetType = args.length >= 2 ? args[1] : "all";
                        boolean tp = args.length >= 3 && (args[2].equalsIgnoreCase("tp") || args[2].equalsIgnoreCase("тп"));
                        structureModule.locateStructureCommand(player, targetType, tp);
                        return true;
                    } else if (sub.equals("bloodmoon") || sub.equals("луна")) {
                        if (bloodMoonModule == null) {
                            player.sendMessage("§cМодуль Кровавой Луны не инициализирован.");
                            return true;
                        }
                        if (args.length < 2 || args[1].equalsIgnoreCase("status")) {
                            player.sendMessage("§4[Кровавая Луна] §fСтатус: " + (bloodMoonModule.isActive() ? "§cАКТИВНА" : "§7неактивна") + " §7(/kolbidjon bloodmoon start|stop)");
                        } else if (args[1].equalsIgnoreCase("start") || args[1].equalsIgnoreCase("старт")) {
                            bloodMoonModule.startBloodMoon(player.getWorld(), player.getWorld().getFullTime() / 24000L);
                        } else if (args[1].equalsIgnoreCase("stop") || args[1].equalsIgnoreCase("стоп")) {
                            bloodMoonModule.stopBloodMoon(true);
                        } else {
                            player.sendMessage("§eИспользование: §f/kolbidjon bloodmoon <start|stop|status>");
                        }
                        return true;
                    } else if (sub.equals("mobai") || sub.equals("ии")) {
                        if (smartMobAiModule == null) {
                            player.sendMessage("§cМодуль ИИ мобов не инициализирован.");
                            return true;
                        }
                        if (args.length < 2 || args[1].equalsIgnoreCase("status")) {
                            player.sendMessage("§6[Умный ИИ мобов] §fСтатус: " + (smartMobAiModule.isEnabled() ? "§aВКЛЮЧЁН" : "§cВЫКЛЮЧЕН") + " §7(/kolbidjon mobai on|off)");
                        } else if (args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("вкл")) {
                            smartMobAiModule.setEnabled(true);
                            player.sendMessage("§a[Умный ИИ мобов] §fВключён!");
                        } else if (args[1].equalsIgnoreCase("off") || args[1].equalsIgnoreCase("выкл")) {
                            smartMobAiModule.setEnabled(false);
                            player.sendMessage("§e[Умный ИИ мобов] §fМгновенно выключен и сохранено в config.yml!");
                        } else {
                            player.sendMessage("§eИспользование: §f/kolbidjon mobai <on|off|status>");
                        }
                        return true;
                    } else if (sub.equals("spawn") || sub.equals("призвать")) {
                        spawnKolbidjon(player);
                        return true;
                    } else if (sub.equals("tent") || sub.equals("шатёр")) {
                        if (structureModule.buildKolbidjonTent(player.getLocation())) { player.sendMessage("§aКараван-сарай Колбиджона построен!"); } else { player.sendMessage("§eНужно ровное свободное место 15×15 на суше, вдали от других построек плагина."); }
                        return true;
                    } else if (sub.equals("oasis") || sub.equals("оазис")) {
                        OasisTemplate.place(this, player);
                        return true;
                    } else if (sub.equals("ladder") || sub.equals("лестница")) {
                        player.getInventory().addItem(createSacredLadder());
                        return true;
                    } else if (sub.equals("shawarma") || sub.equals("шаурма")) {
                        player.getInventory().addItem(createHalalShawarma());
                        return true;
                    } else if (sub.equals("plov") || sub.equals("плов")) {
                        player.getInventory().addItem(createSacredPlov());
                        return true;
                    }
                }
                Location nearestTent = structureModule.findNearestTent(player.getLocation());
                player.sendMessage("§8§m----------------------------------------");
                player.sendMessage("§6§lКак найти или призвать Колбиджона:");
                player.sendMessage("§f1. Найти его §aШатёр §fв мире (генерируется за >160 бл. от спавна).");
                if (nearestTent != null) {
                    player.sendMessage("§eБлижайший найденный шатёр: §fX=" + nearestTent.getBlockX() + ", Z=" + nearestTent.getBlockZ() + " §7(~" + Math.round(nearestTent.distance(player.getLocation())) + " м)");
                }
                player.sendMessage("§f2. Или разгадай §5Тайну Золотого Алтаря §fиз Свитка Загадок (взять в §e/guide§f)!");
                player.sendMessage("§8§m----------------------------------------");
                return true;
            }
            case "quran" -> {
                if (args.length > 0 && (args[0].equalsIgnoreCase("menu") || args[0].equalsIgnoreCase("меню"))) {
                    openQuranMenu(player);
                    return true;
                }
                upgradePlayerBooks(player);
                if (!hasBookTag(player, "quran")) {
                    player.getInventory().addItem(createQuranBook());
                }
                player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1.0f, 1.0f);
                player.sendMessage("§6[Коран] §aТвой Священный Коран обновлён! Нажми §eShift+ПКМ §aкнигой или §e/quran menu §aдля интерфейса.");
                return true;
            }
            case "arabic" -> {
                upgradePlayerBooks(player);
                if (!hasBookTag(player, "arabic_book")) {
                    player.getInventory().addItem(createArabicGuideBook());
                }
                player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1.0f, 1.0f);
                player.sendMessage("§a[Арабский] §fКнига «Арабский за 5 минут» обновлена и выдана!");
                return true;
            }
            case "saints" -> {
                if (!isIslam(player)) {
                    player.sendMessage("§7Раздел Праведников Ислама доступен только на пути Ислама (/religion).");
                    return true;
                }
                if (isShaitanEnvoy(player)) {
                    player.sendMessage("§4[Тьма] §cПосланник Шайтана не может обращаться к праведникам!");
                    return true;
                }
                openSaintsMenu(player);
                return true;
            }
            case "islam" -> {
                openIslamMenu(player);
                return true;
            }
            case "pillars" -> {
                int iman = getInt(player, imanKey);
                int namaz = getInt(player, namazCountKey);
                int zakat = getInt(player, zakatCountKey);
                int halal = getInt(player, halalCountKey);
                player.sendMessage("§8§m----------------------------------------");
                player.sendMessage("§2§lПять Столпов Ислама (§f" + player.getName() + "§2§l)");
                player.sendMessage("§e1. Шахада (Вера): §aИман = " + iman);
                player.sendMessage("§e2. Намаз (/namaz): §f" + namaz + " совершено");
                player.sendMessage("§e3. Закят (/zakat <ник>): §f" + zakat + " пожертвований");
                player.sendMessage("§e4. Воздержание от Харама: §f" + halal + " халяль трапез");
                player.sendMessage("§e5. Знания и Праведники: §a/arabic, /saints");
                player.sendMessage("§8§m----------------------------------------");
                return true;
            }
            case "zakat" -> {
                if (!isIslam(player)) {
                    player.sendMessage("§e[Закят] §7Эта обязанность относится к Исламу. Обычная передача изумрудов не даёт Имана.");
                    return true;
                }
                if (args.length < 1) {
                    player.sendMessage("§eИспользование: §f/zakat <ник_игрока> §7(держа изумруд в руке)");
                    return true;
                }
                long now = System.currentTimeMillis();
                long last = zakatCooldown.getOrDefault(player.getUniqueId(), 0L);
                if (now - last < 180_000L) {
                    player.sendMessage("§eЗакят можно подавать раз в 3 минуты. Осталось: §f" + ((180_000L - (now - last)) / 1000L) + " сек.");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[0]);
                if (target == null || !target.isOnline() || target.equals(player)) {
                    player.sendMessage("§cИгрок не найден или вы указали самого себя.");
                    return true;
                }
                if (!target.getWorld().equals(player.getWorld()) || target.getLocation().distanceSquared(player.getLocation()) > 16.0 * 16.0) {
                    player.sendMessage("§cИгрок должен находиться рядом с тобой (до 16 блоков)!");
                    return true;
                }
                ItemStack hand = player.getInventory().getItemInMainHand();
                if (hand.getType() != Material.EMERALD || hand.getAmount() < 1) {
                    player.sendMessage("§cВозьмите в главную руку хотя бы 1 изумруд для Закята!");
                    return true;
                }
                zakatCooldown.put(player.getUniqueId(), now);
                if (hand.getAmount() <= 1) {
                    player.getInventory().setItemInMainHand(null);
                } else {
                    hand.setAmount(hand.getAmount() - 1);
                }
                target.getInventory().addItem(new ItemStack(Material.EMERALD, 1));
                addInt(player, imanKey, 3);
                addInt(player, zakatCountKey, 1);
                updatePlayerRankDisplay(player);
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.2f);
                player.sendMessage("§a§l[Закят] §fТы подал милостыню игроку §e" + target.getName() + "§f! (+3 Иман)");
                target.sendMessage("§a§l[Закят] §fИгрок §e" + player.getName() + " §fподал тебе Закят (1 изумруд).");
                return true;
            }
            case "halal" -> {
                handleHalalCommand(player, args);
                return true;
            }
            case "dua" -> {
                if (!isIslam(player)) {
                    player.sendMessage("§7Дуа относится к Исламу. Для христианской молитвы используй §f/prayer§7.");
                    return true;
                }
                if (isShaitanEnvoy(player)) {
                    player.sendMessage("§4[Тьма] §cТвои уста прокляты, Посланник Шайтана! Используй /tawba для покаяния.");
                    return true;
                }
                triggerBlessing(player);
                return true;
            }
            case "namaz" -> {
                if (!isIslam(player)) {
                    switch (religionModule.getFaith(player)) {
                        case CHRISTIANITY -> {
                            if (args.length == 0) religionModule.handleCommand(player, getCommand("prayer"), args);
                            else player.sendMessage("§7Православная молитва: §f/prayer§7.");
                        }
                        case BUDDHISM -> player.sendMessage("§7Буддийская практика: §f/meditate§7.");
                        case SECULAR -> player.sendMessage("§7На Светском пути молитвы и религиозные эффекты недоступны.");
                        case NONE -> player.sendMessage("§7Сначала выбери путь через §f/religion§7.");
                        default -> {}
                    }
                    return true;
                }
                if (isShaitanEnvoy(player)) {
                    player.sendMessage("§4[Тьма] §cПосланник Шайтана не может совершать Намаз, пока не покается (/tawba)!");
                    return true;
                }
                startNamaz(player);
                return true;
            }
            case "tawba" -> {
                if (!isIslam(player)) {
                    if (religionModule != null && religionModule.getFaith(player) == ReligionModule.Faith.CHRISTIANITY) {
                        religionModule.performChristianPenance(player);
                    } else if (religionModule != null && religionModule.getFaith(player) == ReligionModule.Faith.SECULAR) {
                        religionModule.performSecularRestitution(player);
                    } else {
                        player.sendMessage("§7Тауба (покаяние за Иман) относится только к Исламу.");
                    }
                    return true;
                }
                performTawba(player);
                return true;
            }
            case "mosque" -> {
                if (!player.hasPermission("kolbidjon.admin")) {
                    player.sendMessage("§cКупи Знамя Мечети у Колбиджона (/kolbidjon) или попроси администратора.");
                    return true;
                }
                if (args.length > 0 && args[0].equalsIgnoreCase("remove")) {
                    mosqueLocations.removeIf(m -> m.getWorld() != null && m.getWorld().equals(player.getWorld()) && m.distanceSquared(player.getLocation()) <= 25.0 * 25.0);
                    saveMosques();
                    player.sendMessage("§eБлижайшая зона Мечети удалена.");
                    return true;
                }
                mosqueLocations.add(player.getLocation().getBlock().getLocation());
                saveMosques();
                player.sendMessage("§a[Мечеть] §fЗона Мечети (радиус 25 блоков) установлена!");
                return true;
            }
            case "shaitan" -> {
                handleShaitanCommand(player, args);
                return true;
            }
            case "war" -> {
                handleWarCommand(player);
                return true;
            }
            case "music" -> {
                player.sendMessage("§e[Музыка] §fФоновые мелодии из нотных блоков отключены по вашей просьбе. Включена стандартная музыка игры.");
                return true;
            }
        }
        return false;
    }

    private boolean isWarLightChampion(Player player) {
        if (isIslam(player)) return getInt(player, imanKey) >= 25;
        return religionModule != null && religionModule.getFaith(player) == ReligionModule.Faith.CHRISTIANITY
                && religionModule.getPiety(player) >= 35;
    }

    private void handleWarCommand(Player player) {
        List<String> light = new ArrayList<>();
        List<String> dark = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (isWarLightChampion(p)) {
                String score = isIslam(p) ? "Иман " + getInt(p, imanKey)
                        : "Благочестие " + religionModule.getPiety(p);
                light.add("§a" + p.getName() + " §7(" + score + ")");
            } else if (isShaitanEnvoy(p)) {
                dark.add("§c" + p.getName() + " §7(" + getInt(p, imanKey) + ")");
            }
        }
        player.sendMessage("§8§m----------------------------------------");
        player.sendMessage("§6§lПротивостояние Света и Тьмы");
        player.sendMessage("§eСчёт побед: §aСвет " + lightWins + " §7vs §c" + darkWins + " Тьма");
        player.sendMessage("§aЗащитники Света (Иман ≥ 25 или Благочестие ≥ 35): " + (light.isEmpty() ? "§7никого" : String.join("§7, ", light)));
        player.sendMessage("§4Посланники Шайтана (Иман ≤ -20): " + (dark.isEmpty() ? "§7никого" : String.join("§7, ", dark)));
        player.sendMessage("§8§m----------------------------------------");
    }

    private boolean isInFaithSanctuary(Location location) {
        return isInMosque(location) || (religionModule != null && religionModule.isInChurch(location));
    }

    private void handleShaitanCommand(Player player, String[] args) {
        if (args.length > 0 && (args[0].equalsIgnoreCase("shrine") || args[0].equalsIgnoreCase("святилище"))) {
            if (args.length > 1 && args[1].equalsIgnoreCase("here") && player.hasPermission("kolbidjon.admin")) {
                if (structureModule.buildApostateShrine(player.getLocation())) {
                    player.sendMessage("§4Святилище Отступника построено!");
                } else {
                    player.sendMessage("§eНужна ровная свободная площадка 11×11 на суше, вдали от других построек.");
                }
                return;
            }
            Location nearestShrine = structureModule.findNearestShrine(player.getLocation());
            if (nearestShrine != null) {
                player.sendMessage("§4[Святилище Отступника] §cБлижайшее капище Иблиса: §fX=" + nearestShrine.getBlockX() + ", Z=" + nearestShrine.getBlockZ() + " §7(~" + Math.round(nearestShrine.distance(player.getLocation())) + " м)");
            } else {
                player.sendMessage("§4[Святилище Отступника] §7Пока не обнаружено — исследуйте новые чанки дальше 160 блоков от спавна!");
            }
            return;
        }
        if (args.length > 0 && (args[0].equalsIgnoreCase("pact") || args[0].equalsIgnoreCase("ритуал"))) {
            if (isShaitanEnvoy(player)) {
                player.sendMessage("§4[Бездна] §cТы уже отмечен печатью Посланника Шайтана!");
                return;
            }
            if (structureModule.findNearestApostate(player.getLocation(), 8.0) == null) {
                player.sendMessage("§4[Святилище Отступника] §cКровавый ритуал и отречение можно совершить только рядом с Отступником Иблиса (§f/shaitan shrine§c)!");
                return;
            }
            religionModule.tryInitiateViaNpc(player, NpcAiModule.NpcPersona.APOSTATE);
            return;
        }
        if (!isIslam(player)) {
            player.sendMessage("§7Путь Шайтана начинается на ветке Ислама (или через отречение у Отступника Иблиса в §f/shaitan shrine§7).");
            return;
        }
        int iman = getInt(player, imanKey);
        if (iman > -20) {
            player.sendMessage("§cТы ещё не Посланник Шайтана (нужен Иман ≤ -20, у тебя: " + iman + "). Найди Отступника (§f/shaitan shrine§c) и проведи ритуал (§f/shaitan pact§c или в беседе с ним).");
            return;
        }
        if (args.length > 0 && (args[0].equalsIgnoreCase("shop") || args[0].equalsIgnoreCase("лавка"))) {
            openShaitanShop(player);
            return;
        }
        if (args.length > 0 && (args[0].equalsIgnoreCase("surge") || args[0].equalsIgnoreCase("порыв"))) {
            if (isInFaithSanctuary(player.getLocation())) {
                player.sendMessage("§cПорыв Бездны не действует на освящённой земле.");
                return;
            }
            var data = player.getPersistentDataContainer();
            long now = System.currentTimeMillis();
            long last = data.getOrDefault(darkSurgeAtKey, PersistentDataType.LONG, 0L);
            if (!PathBalance.cooldownReady(now, last, PathBalance.DARK_SURGE_COOLDOWN_MS)) {
                long seconds = Math.min(75L, Math.max(1L, (PathBalance.DARK_SURGE_COOLDOWN_MS - (now - last) + 999L) / 1000L));
                player.sendMessage("§7До нового порыва: §f" + seconds + " сек.");
                return;
            }
            int seconds = PathBalance.darkSurgeSeconds(iman);
            player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 20 * seconds, PathBalance.darkSurgeAmplifier(iman)));
            data.set(darkSurgeAtKey, PersistentDataType.LONG, now);
            player.sendMessage("§4[Порыв Бездны] §fСила на " + seconds + " сек. Между порывами нужно выждать.");
            return;
        }
        if (args.length > 0 && (args[0].equalsIgnoreCase("summon") || args[0].equalsIgnoreCase("призыв"))) {
            if (iman > -40) {
                player.sendMessage("§cПризыв союзника открывается при Имане ≤ -40 (у тебя: " + iman + ").");
                return;
            }
            if (isInFaithSanctuary(player.getLocation())) {
                player.sendMessage("§cНельзя призывать Шайтана в безопасной зоне Мечети или Церкви.");
                return;
            }
            long now = System.currentTimeMillis();
            long last = shaitanSummonCooldown.getOrDefault(player.getUniqueId(), 0L);
            if (now - last < 180_000L) {
                long sec = (180_000L - (now - last)) / 1000L;
                player.sendMessage("§cДо следующего призыва осталось §f" + sec + " сек.");
                return;
            }
            shaitanSummonCooldown.put(player.getUniqueId(), now);
            int count = iman <= -100 ? 2 : 1;
            for (int i = 0; i < count; i++) {
                spawnShaitanNear(player);
            }
            return;
        }
        if (args.length > 1 && (args[0].equalsIgnoreCase("curse") || args[0].equalsIgnoreCase("проклятие"))) {
            if (iman > -80) {
                player.sendMessage("§cПроклятие врага открывается при Имане ≤ -80 (у тебя: " + iman + ").");
                return;
            }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null || !target.isOnline() || target.equals(player)) {
                player.sendMessage("§cЦель не найдена.");
                return;
            }
            if (!target.getWorld().equals(player.getWorld()) || target.getLocation().distanceSquared(player.getLocation()) > 24.0 * 24.0) {
                player.sendMessage("§cПроклятие действует только рядом, в том же мире (до 24 блоков).");
                return;
            }
            if (isInFaithSanctuary(player.getLocation()) || isInFaithSanctuary(target.getLocation())) {
                player.sendMessage("§cПроклятие не действует в безопасной зоне Мечети или Церкви.");
                return;
            }
            long now = System.currentTimeMillis();
            long last = shaitanCurseCooldown.getOrDefault(player.getUniqueId(), 0L);
            if (now - last < 120_000L) {
                long sec = (120_000L - (now - last)) / 1000L;
                player.sendMessage("§cПерезарядка проклятия: §f" + sec + " сек.");
                return;
            }
            shaitanCurseCooldown.put(player.getUniqueId(), now);
            target.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 20 * 6, 0));
            target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20 * 5, 0));
            jinnActiveUntil.put(target.getUniqueId(), now + 15_000L);
            target.playSound(target.getLocation(), Sound.ENTITY_ENDERMAN_STARE, 0.9f, 0.6f);
            target.sendMessage("§4[Проклятие Тьмы] §cПосланник Шайтана §4" + player.getName() + " §cнаслал на тебя тьму и шёпот Джинна!");
            player.sendMessage("§4[Тьма] §fТы проклял §e" + target.getName() + "§f!");
            return;
        }

        player.sendMessage("§8§m----------------------------------------");
        player.sendMessage("§4§lТёмный путь Шайтана §7(Иман: §c" + iman + "§7)");
        player.sendMessage("§cСвятилище Отступника: §f/shaitan shrine §7| Лавка: §f/shaitan shop");
        player.sendMessage((iman <= -20 ? "§a✔" : "§7✘") + " §c-20: §fДружба Шайтанов, Скорость I, /shaitan surge (короткая Сила I)");
        player.sendMessage((iman <= -40 ? "§a✔" : "§7✘") + " §c-40: §f/shaitan summon — призыв Шайтана-союзника");
        player.sendMessage((iman <= -60 ? "§a✔" : "§7✘") + " §c-60: §fПорыв даёт короткую Силу II; удар с Shift иногда ослабляет соперника");
        player.sendMessage((iman <= -80 ? "§a✔" : "§7✘") + " §c-80: §f/shaitan curse <ник> — наслать Тьму и Джинна");
        player.sendMessage((iman <= -100 ? "§a✔" : "§7✘") + " §c-100: §4§lАрхи-Шайтан §f(Огнестойкость, Скорость II, 2 Шайтана)");
        player.sendMessage("§8§m----------------------------------------");
    }

    public void openShaitanShop(Player player) {
        Merchant merchant = Bukkit.createMerchant("§4§lТёмная Лавка Иблиса");
        List<MerchantRecipe> recipes = new ArrayList<>();

        MerchantRecipe elixir = new MerchantRecipe(createAbyssElixir(), 999);
        elixir.addIngredient(new ItemStack(Material.COPPER_INGOT, 6));
        recipes.add(elixir);

        MerchantRecipe eye = new MerchantRecipe(createJinnEye(), 999);
        eye.addIngredient(new ItemStack(Material.COPPER_INGOT, 8));
        recipes.add(eye);

        MerchantRecipe leap = new MerchantRecipe(createDarkLeap(), 999);
        leap.addIngredient(new ItemStack(Material.COPPER_INGOT, 10));
        recipes.add(leap);

        MerchantRecipe dagger = new MerchantRecipe(createIblisDagger(), 999);
        dagger.addIngredient(new ItemStack(Material.COPPER_INGOT, 12));
        recipes.add(dagger);

        merchant.setRecipes(recipes);
        player.openMerchant(merchant, true);
    }

    private void handleHalalCommand(Player player, String[] args) {
        int iman = getInt(player, imanKey);
        if (args.length > 0 && (args[0].equalsIgnoreCase("top") || args[0].equalsIgnoreCase("топ"))) {
            showImanTop(player);
            return;
        }
        if (!isIslam(player)) {
            religionModule.sendPathStatus(player);
            return;
        }
        if (args.length > 0 && (args[0].equalsIgnoreCase("banish") || args[0].equalsIgnoreCase("изгнание"))) {
            if (isShaitanEnvoy(player)) {
                player.sendMessage("§4[Тьма] §cПосланник Шайтана не может вызывать волну света!");
                return;
            }
            if (iman < 75) {
                player.sendMessage("§cСвященное Изгнание открывается при Имане ≥ 75 (у тебя: " + iman + ").");
                return;
            }
            long now = System.currentTimeMillis();
            long last = banishCooldown.getOrDefault(player.getUniqueId(), 0L);
            if (now - last < 180_000L) {
                player.sendMessage("§eПерезарядка: §f" + ((180_000L - (now - last)) / 1000L) + " сек.");
                return;
            }
            banishCooldown.put(player.getUniqueId(), now);
            player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1, 0), 40, 3.0, 1.0, 3.0, 0.05);
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.2f);
            for (Entity e : player.getNearbyEntities(8, 4, 8)) {
                if (e instanceof Monster m) {
                    m.setFireTicks(20 * 5);
                    m.setVelocity(m.getLocation().toVector().subtract(player.getLocation().toVector()).normalize().multiply(1.1).setY(0.4));
                } else if (e instanceof Player ally) {
                    jinnActiveUntil.remove(ally.getUniqueId());
                }
            }
            player.sendMessage("§6✦ [Священное Изгнание] §aВолна света отбросила тьму и нежить!");
            return;
        }
        if (args.length > 1 && (args[0].equalsIgnoreCase("bless") || args[0].equalsIgnoreCase("благословить"))) {
            if (isShaitanEnvoy(player)) {
                player.sendMessage("§4[Тьма] §cПосланник Шайтана не может благословлять!");
                return;
            }
            if (iman < 100) {
                player.sendMessage("§cБлагословение союзника открывается при Имане ≥ 100 (у тебя: " + iman + ").");
                return;
            }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null || !target.isOnline()) {
                player.sendMessage("§cИгрок не найден.");
                return;
            }
            if (!target.getWorld().equals(player.getWorld()) || target.getLocation().distanceSquared(player.getLocation()) > 24.0 * 24.0) {
                player.sendMessage("§cСоюзник должен быть рядом (в радиусе 24 блоков)!");
                return;
            }
            if (target.getUniqueId().equals(player.getUniqueId())) {
                player.sendMessage("§7Это благословение для другого игрока. Для себя используй §f/dua§7.");
                return;
            }
            if (isShaitanEnvoy(target)) {
                player.sendMessage("§4[Запрет] §cНельзя благословить Посланника Шайтана!");
                return;
            }
            long now = System.currentTimeMillis();
            long last = blessAllyCooldown.getOrDefault(player.getUniqueId(), 0L);
            if (now - last < 300_000L) {
                player.sendMessage("§eПерезарядка: §f" + ((300_000L - (now - last)) / 1000L) + " сек.");
                return;
            }
            blessAllyCooldown.put(player.getUniqueId(), now);
            jinnActiveUntil.remove(target.getUniqueId());
            PathAid.bless(target, PathAid.Blessing.ALIM);
            target.getWorld().spawnParticle(Particle.END_ROD, target.getLocation().add(0, 1.2, 0), 20, 0.4, 0.5, 0.4, 0.03);
            target.sendMessage("§6✦ [Благословение Алима] §a" + player.getName() + " §fблагословил тебя!");
            player.sendMessage("§aТы благословил §e" + target.getName() + "§a: защита и снятие Тьмы.");
            return;
        }

        int halal = getInt(player, halalCountKey);
        int haram = getInt(player, haramCountKey);
        int sins = getInt(player, sinsCountKey);
        player.sendMessage("§8§m----------------------------------------");
        player.sendMessage("§6§lДуховная книга: §f" + player.getName() + " " + getRankPrefix(iman).trim());
        player.sendMessage("§eИман: " + (iman >= 0 ? "§a" + iman : "§c" + iman) + " §7| §aХаляль: §f" + halal + " §7| §cХарам: §f" + haram + " §7| §4Грехи: §f" + sins);
        player.sendMessage("§6Светлый путь Имана:");
        player.sendMessage((iman >= 10 ? "§a✔" : "§7✘") + " §e+10: §fНамаз снимает усталость и замедление");
        player.sendMessage((iman >= 25 ? "§a✔" : "§7✘") + " §e+25: §fЩит Веры (шанс 20% ослабить Шайтана/нежить) + Реген в /dua");
        player.sendMessage((iman >= 50 ? "§a✔" : "§7✘") + " §e+50: §f+2 урона по Шайтанам и +2 меди с Шайтана-Искусителя");
        player.sendMessage((iman >= 75 ? "§a✔" : "§7✘") + " §e+75: §f/halal banish — волна света против нежити");
        player.sendMessage((iman >= 100 ? "§a✔" : "§7✘") + " §6+100 (Алим): §fУдача I + Сопротивление I + /halal bless <ник>");
        player.sendMessage("§7Топ игроков: §f/halal top");
        player.sendMessage("§8§m----------------------------------------");
    }

    private void showImanTop(Player player) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            updatePlayerRankDisplay(p);
        }
        saveConfig();
        List<Map.Entry<String, Integer>> entries = new ArrayList<>();
        if (getConfig().isConfigurationSection("scores")) {
            for (String uuid : getConfig().getConfigurationSection("scores").getKeys(false)) {
                String name = getConfig().getString("scores." + uuid + ".name", "Игрок");
                int val = getConfig().getInt("scores." + uuid + ".iman", 0);
                entries.add(Map.entry(name, val));
            }
        }
        player.sendMessage("§8§m----------------------------------------");
        player.sendMessage("§a§lТоп-5 Праведников:");
        entries.stream()
                .filter(e -> e.getValue() >= 0)
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .limit(5)
                .forEach(e -> player.sendMessage("  " + getRankPrefix(e.getValue()) + e.getKey() + " §7— §a" + e.getValue() + " Иман"));

        player.sendMessage("§4§lТоп-5 Грешников и Шайтанов:");
        List<Map.Entry<String, Integer>> sinners = entries.stream()
                .filter(e -> e.getValue() < 0)
                .sorted(Map.Entry.comparingByValue())
                .limit(5)
                .toList();
        if (sinners.isEmpty()) {
            player.sendMessage("  §7Пока все без греха...");
        } else {
            for (Map.Entry<String, Integer> e : sinners) {
                player.sendMessage("  " + getRankPrefix(e.getValue()) + e.getKey() + " §7— §c" + e.getValue() + " Иман");
            }
        }
        player.sendMessage("§8§m----------------------------------------");
    }

    public Villager spawnKolbidjonAt(Location loc) {
        if (loc.getWorld() == null) return null;
        Villager villager = (Villager) loc.getWorld().spawnEntity(loc, EntityType.VILLAGER);
        villager.setCustomName("§6§lКолбиджон §e(Хранитель Халяль Лавки)");
        villager.setCustomNameVisible(true);
        villager.setProfession(Villager.Profession.CLERIC);
        villager.setVillagerLevel(5);
        villager.setVillagerExperience(1);
        villager.setInvulnerable(true);
        villager.setRemoveWhenFarAway(false);
        villager.getPersistentDataContainer().set(kolbidjonNpcKey, PersistentDataType.BYTE, (byte) 1);
        return villager;
    }

    private void spawnKolbidjon(Player player) {
        Location loc = player.getLocation().add(player.getLocation().getDirection().multiply(2.0));
        loc.setY(player.getLocation().getY());
        spawnKolbidjonAt(loc);

        player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, loc.clone().add(0, 1, 0), 25, 0.5, 0.7, 0.5);
        player.playSound(loc, Sound.ENTITY_VILLAGER_YES, 1.0f, 1.0f);
        player.sendMessage("§6[Колбиджон] §fСалам алейкум! Я больше не ворую в деревнях. Покупай атрибутику у меня (ПКМ)!");
    }

    private void openKolbidjonShop(Player player) {
        Merchant merchant = Bukkit.createMerchant("§6§lЛавка Колбиджона");
        List<MerchantRecipe> recipes = new ArrayList<>();

        MerchantRecipe shawarma = new MerchantRecipe(createHalalShawarma(), 999);
        shawarma.addIngredient(new ItemStack(Material.EMERALD, 2));
        recipes.add(shawarma);

        MerchantRecipe plov = new MerchantRecipe(createSacredPlov(), 999);
        plov.addIngredient(new ItemStack(Material.EMERALD, 3));
        recipes.add(plov);

        MerchantRecipe mat = new MerchantRecipe(createPrayerMat(), 999);
        mat.addIngredient(new ItemStack(Material.EMERALD, 4));
        recipes.add(mat);

        MerchantRecipe tasbih = new MerchantRecipe(createTasbih(), 999);
        tasbih.addIngredient(new ItemStack(Material.EMERALD, 5));
        recipes.add(tasbih);

        MerchantRecipe zamzam = new MerchantRecipe(createZamzamWater(), 999);
        zamzam.addIngredient(new ItemStack(Material.EMERALD, 3));
        recipes.add(zamzam);

        MerchantRecipe dates = new MerchantRecipe(createDates(), 999);
        dates.addIngredient(new ItemStack(Material.EMERALD, 2));
        recipes.add(dates);

        MerchantRecipe misk = new MerchantRecipe(createMisk(), 999);
        misk.addIngredient(new ItemStack(Material.EMERALD, 4));
        recipes.add(misk);

        MerchantRecipe tubeteika = new MerchantRecipe(createTubeteika(), 999);
        tubeteika.addIngredient(new ItemStack(Material.EMERALD, 5));
        recipes.add(tubeteika);

        MerchantRecipe ladder = new MerchantRecipe(createSacredLadder(), 999);
        ladder.addIngredient(new ItemStack(Material.GOLD_INGOT, 8));
        ladder.addIngredient(new ItemStack(Material.LADDER, 1));
        recipes.add(ladder);

        MerchantRecipe mosqueBanner = new MerchantRecipe(createIslamicBanner(), 999);
        mosqueBanner.addIngredient(new ItemStack(Material.EMERALD, 8));
        recipes.add(mosqueBanner);

        merchant.setRecipes(recipes);
        player.openMerchant(merchant, true);
    }

    private void openIslamMenu(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, ISLAM_MENU_TITLE);
        ItemStack filler = new ItemStack(Material.GREEN_STAINED_GLASS_PANE);
        ItemMeta fMeta = filler.getItemMeta();
        if (fMeta != null) {
            fMeta.setDisplayName(" ");
            filler.setItemMeta(fMeta);
        }
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, filler);
        }
        inv.setItem(10, createQuranBook());
        inv.setItem(11, createArabicGuideBook());
        inv.setItem(12, createPrayerMat());
        inv.setItem(13, createTasbih());
        inv.setItem(14, createZamzamWater());
        inv.setItem(15, createDates());
        inv.setItem(16, createMisk());
        inv.setItem(21, createTubeteika());
        inv.setItem(22, createSacredLadder());
        inv.setItem(23, createIslamicBanner());
        player.openInventory(inv);
    }

    public ItemStack menuIcon(Material mat, String title, String... loreLines) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(title);
            meta.setLore(Arrays.asList(loreLines));
            item.setItemMeta(meta);
        }
        return item;
    }

    private void openQuranMenu(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, QURAN_MENU_TITLE);
        ItemStack filler = menuIcon(Material.YELLOW_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, filler);
        }
        inv.setItem(10, menuIcon(Material.BOOK, "§6§lСура аль-Фатиха",
                "§7Открывающая сура Корана", "§eНажми, чтобы прочитать в чате"));
        inv.setItem(11, menuIcon(Material.PAPER, "§6§lСуры Аль-Ихляс, Фалак, Нас",
                "§7Короткие суры защиты", "§eНажми, чтобы прочитать в чате"));
        inv.setItem(12, menuIcon(Material.EMERALD, "§a§lСветлый путь Имана (+10..+100)",
                "§f+10: §7Намаз снимает усталость",
                "§f+25: §7Щит Веры (20% смягчения ударов) + /dua реген",
                "§f+50: §7+2 урона по Шайтанам и +2 меди",
                "§f+75: §7/halal banish (волна света)",
                "§f+100 (Алим): §7Удача + Сопротивление + /halal bless",
                "§8(Еда даёт Иман до 15, Коран/Тасбих/Миск до 35-45; далее — Намаз, Пост, Закят и бой!)"));
        inv.setItem(13, menuIcon(Material.NETHER_STAR, "§4§lТёмный путь Шайтана (-20..-100)",
                "§c-20: §7Посланник Шайтана (Скорость I и /shaitan surge)",
                "§c-40: §7/shaitan summon (призыв союзника)",
                "§c-60: §7Сила II в порыве, контроль с перерывом",
                "§c-80: §7/shaitan curse <ник> (наслать тьму)",
                "§c-100: §7Архи-Шайтан (Огнестойкость, 2 Шайтана)",
                "§4Искупление: §f/tawba (19 HP боли в Мечети)"));
        inv.setItem(14, menuIcon(Material.COOKED_BEEF, "§2§lЗаконы Халяль и Харам",
                "§aХаляль: §7говядина, баранина, курица, рыба, фрукты",
                "§cХарам: §7свинина, гниль, паучий глаз, фугу",
                "§cЗапрещено: §7держать харам в руках, материться,",
                "§7открывать игровые сундуки, убивать жителей"));
        inv.setItem(15, menuIcon(Material.GREEN_BANNER, "§2§lМечеть, Намаз и Рамадан",
                "§fМечеть (25 бл.): §7нет PvP, монстров и взрывов",
                "§fНамаз (/namaz): §7в Мечети +4 Иман, с другом +2 (Джамаат)",
                "§fЖители: §7собираются у Мечети на Намаз",
                "§fРамадан: §7чётные дни — пост днём, Ифтар на закате"));
        inv.setItem(16, menuIcon(Material.COMPASS, "§b§lВсе команды сервера",
                "§e/quran menu §7— это меню",
                "§e/arabic §7— учить арабский",
                "§e/namaz §7| §e/dua §7| §e/tawba §7| §e/zakat <ник>",
                "§e/halal top §7— топ игроков",
                "§e/saints §7| §e/islam §7| §e/shaitan §7| §e/war"));
        inv.setItem(22, menuIcon(Material.WRITTEN_BOOK, "§a§lОбновить Коран и Арабский",
                "§7Нажми, чтобы заменить старые книги", "§7на самые новые издания!"));
        player.openInventory(inv);
    }

    private boolean hasBookTag(Player player, String tag) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (tag.equals(getSpecialTag(item))) {
                return true;
            }
        }
        return false;
    }

    private void upgradePlayerBooks(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        boolean changed = false;
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (item == null || item.getType() != Material.WRITTEN_BOOK) {
                continue;
            }
            String tag = getSpecialTag(item);
            String title = item.hasItemMeta() && item.getItemMeta() instanceof BookMeta bm && bm.hasTitle() ? bm.getTitle() : "";
            if ("quran".equals(tag) || title.contains("Священный Коран")) {
                ItemStack upgraded = createQuranBook();
                upgraded.setAmount(item.getAmount());
                contents[i] = upgraded;
                changed = true;
            } else if ("arabic_book".equals(tag) || title.contains("Арабский за 5 минут")) {
                ItemStack upgraded = createArabicGuideBook();
                upgraded.setAmount(item.getAmount());
                contents[i] = upgraded;
                changed = true;
            }
        }
        if (changed) {
            player.getInventory().setContents(contents);
        }
    }


    private void openSaintsMenu(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, SAINTS_MENU_TITLE);
        ItemStack filler = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta fMeta = filler.getItemMeta();
        if (fMeta != null) {
            fMeta.setDisplayName(" ");
            filler.setItemMeta(fMeta);
        }
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, filler);
        }

        for (SaintInfo s : SAINTS) {
            ItemStack item = new ItemStack(s.icon());
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(s.name());
                meta.setLore(Arrays.asList(
                        "§eСтрана: §f" + s.country(),
                        "§7" + s.title(),
                        "",
                        "§aНажми, чтобы прочитать историю"
                ));
                item.setItemMeta(meta);
            }
            inv.setItem(s.slot(), item);
        }
        player.openInventory(inv);
    }

    private void startNamaz(Player player) {
        long now = System.currentTimeMillis();
        long last = namazCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < 300_000L) {
            long sec = (300_000L - (now - last)) / 1000L;
            player.sendMessage("§eДо следующего Намаза осталось §f" + sec + " сек.");
            return;
        }
        if (namazPending.containsKey(player.getUniqueId())) {
            player.sendMessage("§eТы уже совершаешь Намаз, не двигайся!");
            return;
        }

        boolean onPrayerMat = player.getLocation().getBlock().getType() == Material.RED_CARPET;
        boolean inMosque = isInMosque(player.getLocation());
        if (inMosque) {
            gatherVillagersAtMosques();
        }
        int waitSec = inMosque ? 4 : (onPrayerMat ? 5 : 8);
        Location startLoc = player.getLocation().clone();
        namazPending.put(player.getUniqueId(), startLoc);
        prayingNow.add(player.getUniqueId());
        player.sendMessage(inMosque
                ? "§a[Намаз в Мечети] §fСтой спокойно 4 секунды..."
                : (onPrayerMat ? "§a[Намаз на Саджаде] §fСтой спокойно 5 секунд..." : "§a[Намаз] §fСтой спокойно 8 секунд и читай молитву..."));
        if (onPrayerMat || inMosque) {
            player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 0.2, 0), 18, 0.6, 0.1, 0.6, 0.01);
        }

        Bukkit.getScheduler().runTaskLater(this, () -> {
            UUID id = player.getUniqueId();
            if (namazPending.get(id) != startLoc) return;
            Location saved = namazPending.remove(id);
            prayingNow.remove(id);
            if (!player.isOnline() || player.isDead() || !isIslam(player) || isShaitanEnvoy(player)) {
                return;
            }
            if (!saved.getWorld().equals(player.getWorld()) || player.getLocation().distanceSquared(saved) > 0.3) {
                player.sendMessage("§c[Намаз] Ты сдвинулся с места! Намаз прерван.");
                return;
            }
            long doneNow = System.currentTimeMillis();
            namazCooldown.put(player.getUniqueId(), doneNow);
            lastNamazDoneAt.put(player.getUniqueId(), doneNow);
            lastFaithActionAt.put(player.getUniqueId(), doneNow);

            boolean jamaat = false;
            for (Entity e : player.getNearbyEntities(10, 5, 10)) {
                if (e instanceof Player other && !other.equals(player) && isIslam(other) && !isShaitanEnvoy(other)) {
                    boolean otherPending = prayingNow.contains(other.getUniqueId());
                    boolean otherRecent = (doneNow - lastNamazDoneAt.getOrDefault(other.getUniqueId(), 0L)) <= 30_000L;
                    if (otherPending || otherRecent) {
                        jamaat = true;
                        break;
                    }
                }
            }

            int gain = (inMosque ? 4 : (onPrayerMat ? 3 : 2)) + (jamaat ? 2 : 0);
            addInt(player, imanKey, gain);
            addInt(player, namazCountKey, 1);
            updatePlayerRankDisplay(player);
            player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20 * 25, 0));
            if (getInt(player, imanKey) >= 10) {
                player.removePotionEffect(PotionEffectType.MINING_FATIGUE);
                player.removePotionEffect(PotionEffectType.SLOWNESS);
            }
            player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1.2, 0), 25, 0.5, 0.6, 0.5, 0.03);
            playArabicNamazMelody(player);
            if (jamaat) {
                player.sendMessage("§6✦ [ДЖАМААТ] §aКоллективный Намаз принят! §f+" + gain + " Иман (Всего: " + getInt(player, imanKey) + "). Аллаху Акбар!");
            } else {
                player.sendMessage("§a§lНамаз принят! §f+" + gain + " Иман (Всего: " + getInt(player, imanKey) + "). Аллаху Акбар!");
            }
        }, 20L * waitSec);
    }

    private void performTawba(Player player) {
        long now = System.currentTimeMillis();
        long last = tawbaCooldown.getOrDefault(player.getUniqueId(), 0L);
        int iman = getInt(player, imanKey);
        long cd = iman <= -20 ? 1_200_000L : 900_000L;
        if (now - last < cd) {
            long sec = (cd - (now - last)) / 1000L;
            player.sendMessage("§eПокаяние (/tawba) недоступно ещё §f" + sec + " сек.");
            return;
        }
        if (namazPending.containsKey(player.getUniqueId())) {
            player.sendMessage("§cТы уже проходишь испытание!");
            return;
        }

        if (iman <= -20) {
            if (!isInMosque(player.getLocation()) && player.getLocation().getBlock().getType() != Material.RED_CARPET) {
                player.sendMessage("§e[Искупление] §fПосланник Шайтана может начать искупление в Мечети или на Саджаде.");
                return;
            }
            tawbaCooldown.put(player.getUniqueId(), now);
            Location startLoc = player.getLocation().clone();
            namazPending.put(player.getUniqueId(), startLoc);
            player.sendMessage("§e[Искупление] §fСтой спокойно 8 секунд и сосредоточься на покаянии...");

            Bukkit.getScheduler().runTaskLater(this, () -> {
                Location saved = namazPending.remove(player.getUniqueId());
                if (saved != startLoc) return;
                if (!player.isOnline() || player.isDead() || !isIslam(player)) return;
                if (!saved.getWorld().equals(player.getWorld()) || player.getLocation().distanceSquared(saved) > 0.4) {
                    player.sendMessage("§c[Искупление] Ты сдвинулся с места — покаяние прервано.");
                    return;
                }
                int oldIman = getInt(player, imanKey);
                int nextIman = Math.min(0, oldIman + 8);
                player.getPersistentDataContainer().set(imanKey, PersistentDataType.INTEGER, nextIman);
                updatePlayerRankDisplay(player);
                player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.0f);
                player.sendMessage("§a§l[Искупление] §fТвоё покаяние принято! Иман: §e" + nextIman);
                if (oldIman <= -20 && nextIman > -20) {
                    Bukkit.broadcastMessage("§6✦ [Искупление] §a" + player.getName() + " §fочистил душу и сбросил оковы Шайтана!");
                }
            }, 20L * 8);
            return;
        }

        tawbaCooldown.put(player.getUniqueId(), now);
        Location startLoc = player.getLocation().clone();
        namazPending.put(player.getUniqueId(), startLoc);
        player.sendMessage("§e[Покаяние] §fПостой спокойно 4 секунды...");

        Bukkit.getScheduler().runTaskLater(this, () -> {
            UUID id = player.getUniqueId();
            if (namazPending.get(id) != startLoc) return;
            Location saved = namazPending.remove(id);
            if (!player.isOnline() || player.isDead() || !isIslam(player) || isShaitanEnvoy(player)) {
                return;
            }
            if (!saved.getWorld().equals(player.getWorld()) || player.getLocation().distanceSquared(saved) > 0.4) {
                player.sendMessage("§c[Покаяние] Ты сдвинулся с места — покаяние не принято!");
                return;
            }
            int cur = getInt(player, imanKey);
            if (cur < 0) {
                int next = Math.min(0, cur + 3);
                player.getPersistentDataContainer().set(imanKey, PersistentDataType.INTEGER, next);
            } else {
                addInt(player, imanKey, 1);
            }
            updatePlayerRankDisplay(player);
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.0f);
            player.sendMessage("§a§lАстагфируллах! §fТвоё покаяние принято. Иман: §e" + getInt(player, imanKey));
        }, 20L * 4);
    }

    private void triggerBlessing(Player player) {
        long now = System.currentTimeMillis();
        if (jinnActiveUntil.getOrDefault(player.getUniqueId(), 0L) >= now) {
            jinnActiveUntil.remove(player.getUniqueId());
            addInt(player, imanKey, 2);
            updatePlayerRankDisplay(player);
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.4f);
            player.sendMessage("§a§l[Изгнание Джинна] §fСловом «Бисмиллях» ты прогнал искушение! (+2 Иман)");
            return;
        }
        long last = duaCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < 180_000L) {
            long secLeft = (180_000L - (now - last)) / 1000L;
            player.sendMessage("§eПодожди ещё §f" + secLeft + " сек. §eдо следующего благословения.");
            return;
        }
        duaCooldown.put(player.getUniqueId(), now);
        lastFaithActionAt.put(player.getUniqueId(), now);
        bismillahBuffUntil.put(player.getUniqueId(), now + 20_000L);

        player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 20 * 20, 0));
        if (getInt(player, imanKey) >= 25) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 5, 0));
        }
        player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1.2, 0), 15, 0.5, 0.6, 0.5, 0.03);
        playArabicBlessingMelody(player);
        player.sendMessage("§a§lБисмиллях! §fАллах даровал тебе скромное благословение.");
    }

    // --- Event Listeners ---

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (religionModule != null && !player.getPersistentDataContainer().has(faithGraceKey, PersistentDataType.LONG)) {
            religionModule.migrateLegacyFaith(player);
        }
        updatePlayerRankDisplay(player);
        upgradePlayerBooks(player);
        if (!player.getPersistentDataContainer().has(faithGraceKey, PersistentDataType.LONG)) {
            long days = Math.max(1L, getConfig().getLong("religion.neutral-days", 3L));
            player.getPersistentDataContainer().set(faithGraceKey, PersistentDataType.LONG,
                    System.currentTimeMillis() + days * 1_200_000L);
        }
        if (religionModule != null && religionModule.getFaith(player) == ReligionModule.Faith.NONE) {
            long deadline = getFaithDecisionDeadline(player);
            if (deadline > 0L && System.currentTimeMillis() > deadline) {
                player.sendMessage("§e[Путь] §fВремя на размышление истекло, но путь всё ещё не выбран. Это не штраф: выбери §e/religion§f, когда решишь.");
            }
        }
        if (!player.getPersistentDataContainer().has(receivedQuranKey, PersistentDataType.BYTE)) {
            player.getPersistentDataContainer().set(receivedQuranKey, PersistentDataType.BYTE, (byte) 1);
            player.sendTitle("§6§lДобро пожаловать!", "§7Меню сервера: §e/guide §8• §7Города: §e/city", 10, 70, 20);
            player.sendMessage("§6§l[Добро пожаловать!] §fГлавное меню: §e/guide §8| §fГорода: §e/city §8| §fПуть: §e/religion");
            if (religionModule != null && religionModule.getFaith(player) == ReligionModule.Faith.NONE) {
                player.sendMessage("§7Религия добровольна — можно выбрать любой путь в §e/religion §7или оставаться вольным путником.");
            }
        }
    }


    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        String title = event.getView().getTitle();
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (QURAN_MENU_TITLE.equals(title)) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            if (slot == 10) {
                player.closeInventory();
                player.sendMessage("§6§l[Сура аль-Фатиха] §fВо имя Аллаха, Милостивого, Милосердного! Хвала Аллаху, Господу миров... Веди нас прямым путём!");
            } else if (slot == 11) {
                player.closeInventory();
                player.sendMessage("§6§l[Сура аль-Ихляс] §fСкажи: «Он — Аллах Единый, Аллах Самодостаточный. Он не родил и не был рождён, и нет никого, равного Ему».");
            } else if (slot == 22) {
                upgradePlayerBooks(player);
                if (!hasBookTag(player, "quran")) player.getInventory().addItem(createQuranBook());
                if (!hasBookTag(player, "arabic_book")) player.getInventory().addItem(createArabicGuideBook());
                player.closeInventory();
                player.sendMessage("§a[Книги] §fТвои Коран и учебник арабского обновлены!");
            }
            return;
        }
        if (ISLAM_MENU_TITLE.equals(title)) {
            event.setCancelled(true);
            player.sendMessage("§e[Атрибутика] §fПокупай эти предметы честно за изумруды (и золото для Лестницы) у Колбиджона (§a/kolbidjon§f)!");
            return;
        }
        if (!SAINTS_MENU_TITLE.equals(title)) {
            return;
        }
        event.setCancelled(true);
        int slot = event.getRawSlot();
        for (SaintInfo s : SAINTS) {
            if (s.slot() == slot) {
                player.closeInventory();
                player.sendMessage("§8§m----------------------------------------");
                player.sendMessage(s.name() + " §7(" + s.country() + ")");
                player.sendMessage("§f" + s.story());
                player.sendMessage("§8§m----------------------------------------");

                long now = System.currentTimeMillis();
                long last = saintCooldown.getOrDefault(player.getUniqueId(), 0L);
                if (now - last >= 300_000L) {
                    saintCooldown.put(player.getUniqueId(), now);
                    player.addPotionEffect(new PotionEffect(s.blessing(), 20 * s.durationSeconds(), 0));
                    player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.2f);
                    player.sendMessage("§a✦ Получено благословение праведника!");
                }
                break;
            }
        }
    }


    private void makeNitwit(Villager v, boolean doesHaram) {
        v.setProfession(Villager.Profession.NITWIT);
        if (doesHaram) {
            v.setCustomName("§cГрешник-Тунеядец");
            v.setCustomNameVisible(true);
            v.getPersistentDataContainer().set(haramVillagerKey, PersistentDataType.BYTE, (byte) 1);
        } else {
            v.setCustomName("§7Житель-Тунеядец");
            v.setCustomNameVisible(true);
        }
    }


    private boolean isPlayerPlaced(Block block) {
        if (block.getState() instanceof TileState tile) {
            return tile.getPersistentDataContainer().has(playerPlacedKey, PersistentDataType.BYTE);
        }
        return false;
    }

    private boolean isGameGeneratedLootChest(Block block) {
        if (isPlayerPlaced(block)) {
            return false;
        }
        return block.getState() instanceof Lootable lootable && lootable.hasLootTable();
    }

    private boolean isHolderGameGenerated(InventoryHolder holder, Block fallbackBlock) {
        if (holder instanceof DoubleChest dc) {
            boolean leftGame = dc.getLeftSide() instanceof Chest c && isGameGeneratedLootChest(c.getBlock());
            boolean rightGame = dc.getRightSide() instanceof Chest c && isGameGeneratedLootChest(c.getBlock());
            return leftGame || rightGame;
        }
        return isGameGeneratedLootChest(fallbackBlock);
    }

    @EventHandler
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        if (event.getEntity() instanceof Monster && isInMosque(event.getLocation()) &&
                event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM) {
            event.setCancelled(true);
            return;
        }
        if (event.getEntity() instanceof Villager v &&
                event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM &&
                !isProtectedVillager(v) &&
                (sultanateModule == null || sultanateModule.findCityNear(v.getLocation()) == null)) {
            if (random.nextInt(5) == 0) {
                makeNitwit(v, random.nextBoolean());
            }
        }
    }


    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(b -> isInMosque(b.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(b -> isInMosque(b.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShaitanTarget(EntityTargetLivingEntityEvent event) {
        if (event.getEntity() instanceof Monster && event.getTarget() instanceof Villager v && isProtectedVillager(v)) {
            event.setCancelled(true);
            return;
        }
        if (!event.getEntity().getPersistentDataContainer().has(shaitanKey, PersistentDataType.BYTE)) {
            return;
        }
        if (event.getTarget() instanceof Player target && isShaitanEnvoy(target)) {
            event.setCancelled(true);
            if (event.getEntity() instanceof WitherSkeleton ws) {
                ws.setTarget(null);
            }
        }
    }


    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMosquePvp(EntityDamageByEntityEvent event) {
        Player source = event.getDamager() instanceof Player direct ? direct
                : (event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter)
                        ? shooter : null;
        if (event.getEntity() instanceof Player victim && source != null && !source.equals(victim)
                && (isInFaithSanctuary(victim.getLocation()) || isInFaithSanctuary(source.getLocation()))) {
            event.setCancelled(true);
            source.sendActionBar("§2[Убежище] §fВ безопасной зоне нельзя сражаться!");
            return;
        }
        if (event.getDamager().getPersistentDataContainer().has(shaitanKey, PersistentDataType.BYTE) &&
                event.getEntity() instanceof Player victim && isShaitanEnvoy(victim)) {
            event.setCancelled(true);
            return;
        }
        // Iman +25 Shield of Faith against monsters/Shaitan
        if (event.getEntity() instanceof Player victim && event.getDamager() instanceof Monster attacker &&
                isIslam(victim) && getInt(victim, imanKey) >= 25 && random.nextInt(5) == 0) {
            event.setDamage(event.getDamage() * 0.65);
            attacker.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 20 * 4, 0));
            attacker.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 20 * 4, 0));
            victim.sendActionBar("§e✦ Щит Веры смягчил удар тьмы!");
        }
        // Iman +50 bonus damage against Shaitan and Shaitan Envoys
        if (event.getDamager() instanceof Player attacker && isIslam(attacker) && getInt(attacker, imanKey) >= 50) {
            boolean targetDark = event.getEntity().getPersistentDataContainer().has(shaitanKey, PersistentDataType.BYTE) ||
                    (event.getEntity() instanceof Player p && isShaitanEnvoy(p));
            if (targetDark) {
                event.setDamage(event.getDamage() + 2.0);
                if (event.getEntity() instanceof LivingEntity le) {
                    le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 20 * 5, 0));
                }
            }
        }
        if (event.getEntity() instanceof Player victim && event.getDamager() instanceof Player attacker) {
            if (isShaitanEnvoy(attacker)) {
                var data = attacker.getPersistentDataContainer();
                long now = System.currentTimeMillis();
                long last = data.getOrDefault(darkControlAtKey, PersistentDataType.LONG, 0L);
                if (PathBalance.cooldownReady(now, last, PathBalance.DARK_CONTROL_COOLDOWN_MS)) {
                    data.set(darkControlAtKey, PersistentDataType.LONG, now);
                    victim.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 20 * 2, 0));
                    if (random.nextInt(4) == 0) {
                        victim.setFoodLevel(Math.max(0, victim.getFoodLevel() - 1));
                        attacker.setFoodLevel(Math.min(20, attacker.getFoodLevel() + 1));
                    }
                    boolean crouch = getInt(attacker, imanKey) <= -60 && attacker.isSneaking();
                    boolean dagger = "iblis_dagger".equals(getSpecialTag(attacker.getInventory().getItemInMainHand()));
                    if (crouch || dagger) victim.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 20 * 3, 0));
                    if (crouch) victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20 * 3, 0));
                }
                victim.getWorld().spawnParticle(Particle.SMOKE, victim.getLocation().add(0, 1, 0), 10, 0.3, 0.4, 0.3, 0.02);
                for (Entity e : attacker.getNearbyEntities(24, 10, 24)) {
                    if (e instanceof WitherSkeleton ws && ws.getPersistentDataContainer().has(shaitanKey, PersistentDataType.BYTE)) {
                        ws.setTarget(victim);
                    }
                }
                // Righteous Iman >= 50 summons a temporary Guardian Golem when attacked by Shaitan Envoy

                if (isIslam(victim) && getInt(victim, imanKey) >= 50) {
                    if (now - guardianCooldown.getOrDefault(victim.getUniqueId(), 0L) >= 300_000L) {
                        guardianCooldown.put(victim.getUniqueId(), now);
                        IronGolem golem = (IronGolem) victim.getWorld().spawnEntity(victim.getLocation(), EntityType.IRON_GOLEM);
                        golem.setCustomName("§6§lСтраж Света (" + victim.getName() + ")");
                        golem.setCustomNameVisible(true);
                        golem.setTarget(attacker);
                        victim.sendMessage("§6✦ [Страж Света] §aЖелезный голем встал на твою защиту на 45 секунд!");
                        Bukkit.getScheduler().runTaskLater(this, () -> {
                            if (golem.isValid()) {
                                golem.remove();
                            }
                        }, 20L * 45);
                    }
                }
            }
            if (isShaitanEnvoy(victim)) {
                if (isIslam(attacker) && getInt(attacker, imanKey) >= 25 && random.nextInt(4) == 0) {
                    victim.removePotionEffect(PotionEffectType.SPEED);
                    victim.removePotionEffect(PotionEffectType.STRENGTH);
                    victim.getWorld().spawnParticle(Particle.END_ROD, victim.getLocation().add(0, 1, 0), 15, 0.4, 0.5, 0.4, 0.03);
                    attacker.sendActionBar("§e✦ Удар Истины развеял тёмные чары!");
                }
                for (Entity e : victim.getNearbyEntities(24, 10, 24)) {
                    if (e instanceof WitherSkeleton ws && ws.getPersistentDataContainer().has(shaitanKey, PersistentDataType.BYTE)) {
                        ws.setTarget(attacker);
                    }
                }
            }
        }
    }


    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpecialItemPlaceGuard(BlockPlaceEvent event) {
        String tag = getSpecialTag(event.getItemInHand());
        if (tag == null) return;
        if ("sacred_ladder".equals(tag) || "dates".equals(tag) || "jinn_eye".equals(tag) || "dark_leap".equals(tag)) {
            event.setCancelled(true);
            return;
        }
        if (isShaitanEnvoy(event.getPlayer()) && HOLY_ITEM_TAGS.contains(tag)) {
            event.setCancelled(true);
            event.getPlayer().damage(1.0);
            event.getPlayer().sendMessage("§4[Тьма] §cСвятой предмет обжигает тебя! Посланник Шайтана не может его использовать.");
            return;
        }
        if ("islamic_banner".equals(tag)) {
            Player player = event.getPlayer();
            if (!isIslam(player)) {
                event.setCancelled(true);
                player.sendMessage("§c[Мечеть] §fВоздвигать Знамя Мечети могут только принявшие Ислам!");
                return;
            }
            if (getInt(player, imanKey) < 10) {
                event.setCancelled(true);
                player.sendMessage("§2[Мечеть] §cЧтобы воздвигнуть Знамя Мечети, нужен Иман ≥ 10 (сейчас: " + getInt(player, imanKey) + "). Совершай §f/namaz§c!");
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (block.getState() instanceof TileState tile) {
            tile.getPersistentDataContainer().set(playerPlacedKey, PersistentDataType.BYTE, (byte) 1);
            tile.update();
        }
        if ("islamic_banner".equals(getSpecialTag(event.getItemInHand()))) {
            mosqueLocations.add(block.getLocation());
            saveMosques();
            event.getPlayer().sendMessage("§2[Мечеть] §aТы установил Знамя Мечети! Безопасная зона (радиус 25 бл.) активирована.");
        }
    }


    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVillageBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        boolean removed = removeMosqueIfBanner(block);
        Block above = block.getRelative(BlockFace.UP);
        if (above.getType() == Material.GREEN_BANNER) {
            removed |= removeMosqueIfBanner(above);
        }
        for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            Block side = block.getRelative(face);
            if (side.getType() == Material.GREEN_WALL_BANNER
                    && side.getBlockData() instanceof org.bukkit.block.data.Directional dir
                    && side.getRelative(dir.getFacing().getOppositeFace()).equals(block)) {
                removed |= removeMosqueIfBanner(side);
            }
        }
        if (removed) {
            saveMosques();
            player.sendMessage("§e[Мечеть] §fЗона Мечети снята.");
        }
    }

    private boolean removeMosqueIfBanner(Block b) {
        Material t = b.getType();
        if (t != Material.GREEN_BANNER && t != Material.GREEN_WALL_BANNER) return false;
        return mosqueLocations.removeIf(m -> m.getWorld() != null &&
                m.getWorld().equals(b.getWorld()) &&
                m.getBlockX() == b.getX() && m.getBlockY() == b.getY() && m.getBlockZ() == b.getZ());
    }


    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Entity entity = event.getRightClicked();
        Player player = event.getPlayer();
        if (entity instanceof LivingEntity living &&
                living.getPersistentDataContainer().has(kolbidjonNpcKey, PersistentDataType.BYTE)) {
            event.setCancelled(true);
            openKolbidjonShop(player);
            player.sendMessage("§7Подсказка: §eShift + ПКМ §7или напиши «Колбиджон, ...» для живой беседы!");
            return;
        }
        if (entity instanceof Villager v && v.getProfession() == Villager.Profession.NITWIT && !isProtectedVillager(v)) {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if ("quran".equals(getSpecialTag(hand))) {
                event.setCancelled(true);
                if (!isIslam(player) || isShaitanEnvoy(player)) {
                    player.sendMessage("§c[Наставление] §7Наставлять Кораном может только правоверный мусульманин.");
                    return;
                }
                v.setProfession(Villager.Profession.FARMER);
                v.setCustomName("§aРаскаявшийся житель");
                v.getPersistentDataContainer().remove(haramVillagerKey);
                long now = System.currentTimeMillis();
                v.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, v.getLocation().add(0, 1.2, 0), 20, 0.4, 0.5, 0.4);
                player.playSound(v.getLocation(), Sound.ENTITY_VILLAGER_YES, 1.0f, 1.2f);
                if (getInt(player, imanKey) < 50 && now - nitwitConvertCooldown.getOrDefault(player.getUniqueId(), 0L) >= 60_000L) {
                    nitwitConvertCooldown.put(player.getUniqueId(), now);
                    lastFaithActionAt.put(player.getUniqueId(), now);
                    addInt(player, imanKey, 2);
                    updatePlayerRankDisplay(player);
                    player.sendMessage("§a[Наставление] §fТы наставил тунеядца Кораном на праведный путь! (+2 Иман, всего: " + getInt(player, imanKey) + ")");
                } else {
                    player.sendMessage("§a[Наставление] §fТы наставил тунеядца Кораном на праведный путь!");
                }
            }
        }
    }


    @EventHandler
    public void onItemInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            if (event.getAction() == Action.RIGHT_CLICK_BLOCK && "dates".equals(getSpecialTag(event.getItem()))) {
                event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            }
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack hand = event.getItem();
        String tag = getSpecialTag(hand);
        if (tag == null) {
            return;
        }
        if (isShaitanEnvoy(player) && HOLY_ITEM_TAGS.contains(tag)) {
            event.setCancelled(true);
            player.damage(1.0);
            player.sendMessage("§4[Тьма] §cСвятой предмет обжигает тебя! Посланник Шайтана не может его использовать.");
            return;
        }

        switch (tag) {
            case "dates" -> {
                if (action == Action.RIGHT_CLICK_BLOCK) {
                    event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
                }
            }
            case "sacred_ladder" -> {
                event.setCancelled(true);
                ascendPlayer(player);
            }
            case "quran" -> {
                if (action == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null &&
                        event.getClickedBlock().getType() == Material.GOLD_BLOCK) {
                    Block gb = event.getClickedBlock();
                    boolean altarReady = isTorchBlock(gb.getRelative(1, 0, 0)) &&
                            isTorchBlock(gb.getRelative(-1, 0, 0)) &&
                            isTorchBlock(gb.getRelative(0, 0, 1)) &&
                            isTorchBlock(gb.getRelative(0, 0, -1));
                    if (altarReady) {
                        event.setCancelled(true);
                        for (Entity e : gb.getWorld().getNearbyEntities(gb.getLocation(), 80, 30, 80)) {
                            if (e.getPersistentDataContainer().has(kolbidjonNpcKey, PersistentDataType.BYTE)) {
                                player.sendMessage("§6[Обряд] §eКолбиджон уже находится неподалёку!");
                                return;
                            }
                        }
                        if (!player.getInventory().contains(Material.EMERALD, 4)) {
                            player.sendMessage("§c[Обряд] Для призыва Колбиджона нужно 4 изумруда в инвентаре!");
                            return;
                        }
                        player.getInventory().removeItem(new ItemStack(Material.EMERALD, 4));
                        gb.setType(Material.AIR);
                        spawnKolbidjonAt(gb.getLocation().add(0.5, 0, 0.5));
                        gb.getWorld().spawnParticle(Particle.END_ROD, gb.getLocation().add(0.5, 1.0, 0.5), 40, 0.6, 1.0, 0.6, 0.05);
                        playArabicBlessingMelody(player);
                        Bukkit.broadcastMessage("§6✦ [Обряд] §e" + player.getName() + " §fпровел обряд и призвал §6Колбиджона§f!");
                        return;
                    }
                }
                if (player.isSneaking()) {
                    event.setCancelled(true);
                    openQuranMenu(player);
                    return;
                }
                if (!isIslam(player)) {
                    return;
                }
                long now = System.currentTimeMillis();
                lastFaithActionAt.put(player.getUniqueId(), now);
                long last = quranCooldown.getOrDefault(player.getUniqueId(), 0L);
                long quranCd = getItemCooldownMs("quran", 180.0);
                if (now - last >= quranCd) {
                    quranCooldown.put(player.getUniqueId(), now);
                    player.removePotionEffect(PotionEffectType.NAUSEA);
                    if (getInt(player, imanKey) < 35) {
                        addInt(player, imanKey, 1);
                        updatePlayerRankDisplay(player);
                        player.sendActionBar("§6✦ Чтение Корана укрепило твой Иман (+1 Иман, всего: " + getInt(player, imanKey) + ")");
                    } else {
                        player.sendActionBar("§6✦ Чтение Корана умиротворило душу (после 35 Имана расти через Намаз, Пост, Закят и бой!)");
                    }
                }
            }
            case "tasbih" -> {
                event.setCancelled(true);
                if (!isIslam(player)) {
                    player.sendMessage("§7Тасбих используется на пути Ислама (/religion).");
                    return;
                }
                long now = System.currentTimeMillis();
                long tasbihClickCd = getItemCooldownMs("tasbih_click", 0.4);
                if (now - tasbihClickCooldown.getOrDefault(player.getUniqueId(), 0L) < tasbihClickCd) {
                    return;
                }
                tasbihClickCooldown.put(player.getUniqueId(), now);
                lastFaithActionAt.put(player.getUniqueId(), now);
                int count = tasbihCounter.getOrDefault(player.getUniqueId(), 0) + 1;
                player.getWorld().spawnParticle(Particle.ENCHANT, player.getLocation().add(0, 1.3, 0), 8, 0.3, 0.3, 0.3, 0.5);
                if (count >= 33) {
                    tasbihCounter.put(player.getUniqueId(), 0);
                    long tasbihRewardCd = getItemCooldownMs("tasbih_reward", 120.0);
                    if (now - tasbihRewardCooldown.getOrDefault(player.getUniqueId(), 0L) >= tasbihRewardCd) {
                        tasbihRewardCooldown.put(player.getUniqueId(), now);
                        long lastNamaz = namazCooldown.getOrDefault(player.getUniqueId(), 0L);
                        if (lastNamaz > 0) {
                            namazCooldown.put(player.getUniqueId(), lastNamaz - 60_000L);
                        }
                        player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 20 * 30, 0));
                        if (getInt(player, imanKey) < 45) {
                            addInt(player, imanKey, 1);
                            updatePlayerRankDisplay(player);
                            player.sendMessage("§b§l[Тасбих 33/33] §fАллаху Акбар! (+1 Иман, Удача и -1 мин к откату Намаза)");
                        } else {
                            player.sendMessage("§b§l[Тасбих 33/33] §fАллаху Акбар! (Удача и -1 мин к откату Намаза)");
                        }
                    } else {
                        player.sendMessage("§b§l[Тасбих 33/33] §fАллаху Акбар! (зикр засчитан)");
                    }
                    player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1.2, 0), 18, 0.5, 0.5, 0.5, 0.02);
                    player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.4f);
                } else {
                    tasbihCounter.put(player.getUniqueId(), count);
                    String phrase = count <= 11 ? "Субханаллах" : (count <= 22 ? "Альхамдулиллах" : "Аллаху Акбар");
                    player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_STEP, 0.7f, 1.5f);
                    player.sendActionBar("§b✦ Тасбих (" + count + "/33): §f" + phrase);
                }
            }
            case "prayer_mat" -> {
                if (action == Action.RIGHT_CLICK_AIR) {
                    Location nearest = null;
                    double bestDist = Double.MAX_VALUE;
                    for (Location m : mosqueLocations) {
                        if (m.getWorld() != null && m.getWorld().equals(player.getWorld())) {
                            double d = m.distance(player.getLocation());
                            if (d < bestDist) {
                                bestDist = d;
                                nearest = m;
                            }
                        }
                    }
                    player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 0.8, 0), 12, 0.4, 0.3, 0.4, 0.02);
                    if (nearest != null) {
                        player.sendActionBar("§6✦ До ближайшей Мечети: §f" + Math.round(bestDist) + " м §7(Поставь коврик под ноги для /namaz)");
                    } else {
                        player.sendActionBar("§6✦ Поставь Саджаду под ноги перед /namaz для бонуса!");
                    }
                }
            }
            case "misk" -> {
                event.setCancelled(true);
                if (!isIslam(player)) {
                    player.sendMessage("§7Благословение Миска действует на пути Ислама (/religion).");
                    return;
                }
                long now = System.currentTimeMillis();
                long last = miskCooldown.getOrDefault(player.getUniqueId(), 0L);
                long miskCd = getItemCooldownMs("misk", 90.0);
                if (now - last < miskCd) {
                    player.sendActionBar("§dПерезарядка Миска: " + Math.max(1L, (miskCd - (now - last)) / 1000L) + " сек.");
                    return;
                }
                miskCooldown.put(player.getUniqueId(), now);
                lastFaithActionAt.put(player.getUniqueId(), now);
                player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1, 0), 35, 2.0, 1.0, 2.0, 0.02);
                player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation().add(0, 0.8, 0), 15, 1.5, 0.5, 1.5, 0.01);
                player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.0f);
                player.removePotionEffect(PotionEffectType.DARKNESS);
                player.removePotionEffect(PotionEffectType.NAUSEA);
                player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 20 * 20, 0));
                int miskIman = 0;
                if (getInt(player, imanKey) < 35) {
                    addInt(player, imanKey, 1);
                    updatePlayerRankDisplay(player);
                    miskIman = 1;
                }
                jinnActiveUntil.remove(player.getUniqueId());
                for (Entity e : player.getNearbyEntities(6, 4, 6)) {
                    if (e instanceof Player ally && !isShaitanEnvoy(ally)) {
                        jinnActiveUntil.remove(ally.getUniqueId());
                        ally.removePotionEffect(PotionEffectType.DARKNESS);
                        ally.sendActionBar("§d✦ Аромат Миска от " + player.getName() + " развеял тьму!");
                    }
                }
                player.sendMessage("§d[Миск] §fАромат уда очистил пространство, снял тьму и тошноту!" + (miskIman > 0 ? " (+1 Иман)" : ""));
            }
            case "jinn_eye" -> {
                event.setCancelled(true);
                if (!isShaitanEnvoy(player)) {
                    player.sendMessage("§cТолько Посланник Шайтана может использовать Око Джинна!");
                    return;
                }
                if (isInFaithSanctuary(player.getLocation())) {
                    player.sendMessage("§cОко Джинна не действует в безопасной зоне Мечети или Церкви.");
                    return;
                }
                long now = System.currentTimeMillis();
                long last = darkEyeCooldown.getOrDefault(player.getUniqueId(), 0L);
                long jinnEyeCd = getItemCooldownMs("jinn_eye", 60.0);
                if (now - last < jinnEyeCd) {
                    player.sendActionBar("§5Перезарядка Ока Джинна: " + Math.max(1L, (jinnEyeCd - (now - last)) / 1000L) + " сек.");
                    return;
                }
                darkEyeCooldown.put(player.getUniqueId(), now);
                player.getWorld().spawnParticle(Particle.SMOKE, player.getLocation().add(0, 1, 0), 40, 3.0, 1.0, 3.0, 0.04);
                player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_SCREAM, 0.7f, 0.6f);
                for (Entity e : player.getNearbyEntities(8, 4, 8)) {
                    if (e instanceof Player other && !other.equals(player) && !isShaitanEnvoy(other) && !isInFaithSanctuary(other.getLocation())) {
                        other.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 20 * 5, 0));
                    }
                }
                player.sendMessage("§5[Око Джинна] §cТьма окутала ближайших праведников!");
            }
            case "dark_leap" -> {
                event.setCancelled(true);
                if (!isShaitanEnvoy(player)) {
                    player.sendMessage("§cТолько Посланник Шайтана может использовать Тёмный Рывок!");
                    return;
                }
                long now = System.currentTimeMillis();
                long last = darkLeapCooldown.getOrDefault(player.getUniqueId(), 0L);
                long darkLeapCd = getItemCooldownMs("dark_leap", 15.0);
                if (now - last < darkLeapCd) {
                    player.sendActionBar("§4Перезарядка: " + Math.max(1L, (darkLeapCd - (now - last)) / 1000L) + " сек.");
                    return;
                }
                darkLeapCooldown.put(player.getUniqueId(), now);
                player.setVelocity(player.getLocation().getDirection().multiply(1.3).setY(0.55));
                player.getWorld().spawnParticle(Particle.SMOKE, player.getLocation(), 20, 0.4, 0.3, 0.4, 0.04);
                player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 0.7f, 0.8f);
            }
        }
    }


    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (event.getTo() == null) {
            return;
        }
        if (event.getTo().getY() > event.getFrom().getY() &&
                player.getLocation().getBlock().getType() == Material.LADDER) {
            ItemStack main = player.getInventory().getItemInMainHand();
            ItemStack off = player.getInventory().getItemInOffHand();
            if ("sacred_ladder".equals(getSpecialTag(main)) || "sacred_ladder".equals(getSpecialTag(off))) {
                ascendPlayer(player);
            }
        }
    }


    private void ascendPlayer(Player player) {
        long now = System.currentTimeMillis();
        long last = ladderCooldown.getOrDefault(player.getUniqueId(), 0L);
        long ladderCd = getItemCooldownMs("sacred_ladder", 12.0);
        if (now - last < ladderCd) {
            return;
        }
        ladderCooldown.put(player.getUniqueId(), now);

        player.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 20 * 3, 1));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 20 * 6, 0));
        player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 0.5, 0), 25, 0.4, 0.4, 0.4, 0.05);
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.5f);
        player.sendMessage("§6§lЛестница к Аллаху! §eТы возносишься к небесам, Субханаллах!");
    }

    private boolean isTorchBlock(Block b) {
        Material t = b.getType();
        return t == Material.TORCH || t == Material.WALL_TORCH;
    }

    private void checkHaramInHands(Player player) {
        if (player.hasPermission("kolbidjon.admin") || !isIslam(player)) {
            return;
        }
        ItemStack main = player.getInventory().getItemInMainHand();
        ItemStack off = player.getInventory().getItemInOffHand();
        boolean holdingHaram = HARAM_FOODS.contains(main.getType()) || HARAM_FOODS.contains(off.getType());
        if (!holdingHaram) {
            return;
        }
        long now = System.currentTimeMillis();
        long last = haramHoldCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < 120_000L) {
            return;
        }
        haramHoldCooldown.put(player.getUniqueId(), now);
        player.sendActionBar("§7[Напоминание] §fВ руках запретный предмет (харам) — лучше не есть его.");
    }

    @EventHandler
    public void onItemHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        ItemStack next = player.getInventory().getItem(event.getNewSlot());
        if (next != null && HARAM_FOODS.contains(next.getType())) {
            Bukkit.getScheduler().runTask(this, () -> checkHaramInHands(player));
        }
    }


    @EventHandler
    public void onConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        Material type = item.getType();
        String tag = getSpecialTag(item);

        if ("abyss_elixir".equals(tag)) {
            if (isShaitanEnvoy(player)) {
                player.setHealth(Math.min(getMaxHealthSafe(player), player.getHealth() + 6.0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 15, 1));
                player.sendActionBar("§4☠ Эликсир Бездны укрепил твою тьму!");
            } else {
                punishSinOrCivil(player, 6, 0.0, "Ты выпил Эликсир Бездны — он не подходит твоему пути.");
            }
            return;
        }
        if (tag != null && isShaitanEnvoy(player) && HOLY_ITEM_TAGS.contains(tag)) {
            event.setCancelled(true);
            player.damage(2.0);
            player.sendMessage("§4[Тьма] §cСвятая еда и вода Зам-Зам обжигают тебя!");
            return;
        }

        if ("easter_kulich".equals(tag) || "christian_cross".equals(tag)) {
            return;
        }
        if ("zamzam".equals(tag)) {
            player.setHealth(Math.min(getMaxHealthSafe(player), player.getHealth() + 4.0));
            player.removePotionEffect(PotionEffectType.POISON);
            player.removePotionEffect(PotionEffectType.NAUSEA);
            player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1.2, 0), 20, 0.4, 0.4, 0.4, 0.02);
            long now = System.currentTimeMillis();
            long zamzamCd = getItemCooldownMs("zamzam", 60.0);
            if (isIslam(player) && getInt(player, imanKey) < 35 && now - zamzamCooldown.getOrDefault(player.getUniqueId(), 0L) >= zamzamCd) {
                zamzamCooldown.put(player.getUniqueId(), now);
                addInt(player, imanKey, 1);
                updatePlayerRankDisplay(player);
                player.sendActionBar("§b✦ Вода Зам-Зам исцелила тебя! (+1 Иман, всего: " + getInt(player, imanKey) + ")");
            } else {
                player.sendActionBar("§b✦ Вода Зам-Зам исцелила тебя!");
            }
            return;
        }

        if (HARAM_FOODS.contains(type) && isIslam(player)) {
            addInt(player, haramCountKey, 1);
            punishSin(player, 4, 0.0, "Ты съел харамную пищу — постарайся избегать её.");
            return;
        }

        if (HALAL_FOODS.contains(type) && isIslam(player)) {
            World w = player.getWorld();
            if (isRamadanDay(w)) {
                long time = w.getTime();
                long day = w.getFullTime() / 24000L;
                if (time < 12000 && player.getFoodLevel() > 10) {
                    addInt(player, imanKey, -2);
                    updatePlayerRankDisplay(player);
                    player.sendMessage("§e[Рамадан] §cСейчас дневной пост! Ты поел без нужды (-2 Иман, всего: " + getInt(player, imanKey) + ")");
                    return;
                } else if (time >= 12000 && iftarClaimedDay.getOrDefault(player.getUniqueId(), -1L) != day) {
                    iftarClaimedDay.put(player.getUniqueId(), day);
                    addInt(player, imanKey, 3);
                    updatePlayerRankDisplay(player);
                    player.sendMessage("§6[Ифтар] §aС закатом! Разговение принято (+3 Иман, всего: " + getInt(player, imanKey) + ")");
                }
            }

            long now = System.currentTimeMillis();
            long lastFood = foodImanCooldown.getOrDefault(player.getUniqueId(), 0L);
            long foodImanCd = getItemCooldownMs("halal_food_iman", 90.0);
            int gain = 0;
            if (getInt(player, imanKey) < 15 && now - lastFood >= foodImanCd) {
                foodImanCooldown.put(player.getUniqueId(), now);
                boolean hasBismillah = bismillahBuffUntil.getOrDefault(player.getUniqueId(), 0L) > now;
                gain = hasBismillah ? 2 : 1;
                addInt(player, imanKey, gain);
            }
            addInt(player, halalCountKey, 1);
            updatePlayerRankDisplay(player);
            int iman = getInt(player, imanKey);

            if ("halal_shawarma".equals(tag)) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 8, 0));
            } else if ("sacred_plov".equals(tag)) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SATURATION, 20 * 5, 0));
            }

            player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1.2, 0), 10, 0.4, 0.4, 0.4);
            if (gain > 0) {
                player.sendActionBar("§a✦ Халяль! +" + gain + " Иман §7(Всего: " + iman + ")");
            } else {
                player.sendActionBar("§a✦ Халяль трапеза §7(Иман: " + iman + ")");
            }
        }
    }


    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(shaitanKey, PersistentDataType.BYTE)) {
            event.getDrops().clear();
            Player killer = event.getEntity().getKiller();
            int extraCopper = (killer != null && isIslam(killer) && getInt(killer, imanKey) >= 50) ? 2 : 0;
            event.getDrops().add(new ItemStack(Material.COPPER_INGOT, 3 + random.nextInt(4) + extraCopper));
            if (random.nextInt(3) == 0) {
                event.getDrops().add(new ItemStack(Material.COPPER_BLOCK, 1));
            }
            if (random.nextInt(4) == 0) {
                event.getDrops().add(new ItemStack(Material.LIGHTNING_ROD, 1));
            }
            if (killer != null) {
                if (isIslam(killer)) {
                    addInt(killer, imanKey, 4);
                    updatePlayerRankDisplay(killer);
                    killer.sendMessage("§a§l[Победа!] §fТы одолел Шайтана-Искусителя и получил медные дары! (+4 Иман, всего: " + getInt(killer, imanKey) + ")");
                } else if (religionModule.getFaith(killer) == ReligionModule.Faith.CHRISTIANITY) {
                    religionModule.addPiety(killer, 3);
                    religionModule.markPathAction(killer);
                    updatePlayerRankDisplay(killer);
                    killer.sendMessage("§e§l[Победа!] §fТы одолел Шайтана-Искусителя! (+3 Благочестие, всего: " + religionModule.getPiety(killer) + ")");
                } else if (religionModule.getFaith(killer) == ReligionModule.Faith.SECULAR) {
                    religionModule.addSecularMerit(killer, 3);
                    religionModule.markPathAction(killer);
                    updatePlayerRankDisplay(killer);
                    killer.sendMessage("§b§l[Победа!] §fТы сразил ночного Шайтана-Искусителя! (+3 Доблесть, всего: " + religionModule.getSecularMerit(killer) + ")");
                }
                killer.playSound(killer.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.3f);
            }
            return;
        }
        Player killer = event.getEntity().getKiller();
        if (killer == null) {
            return;
        }
        if (event.getEntity() instanceof Player victim && !killer.equals(victim)) {
            if (isShaitanEnvoy(victim) && !isShaitanEnvoy(killer)) {
                lightWins++;
                getConfig().set("war.light_wins", lightWins);
                if (isIslam(killer)) {
                    addInt(killer, imanKey, 6);
                } else if (religionModule.getFaith(killer) == ReligionModule.Faith.CHRISTIANITY) {
                    religionModule.addPiety(killer, 4);
                    religionModule.markPathAction(killer);
                } else if (religionModule.getFaith(killer) == ReligionModule.Faith.SECULAR) {
                    religionModule.addSecularMerit(killer, 4);
                    religionModule.markPathAction(killer);
                }
                updatePlayerRankDisplay(killer);
                killer.getInventory().addItem(new ItemStack(Material.EMERALD, 2));
                killer.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 6, 1));
                Bukkit.broadcastMessage("§6✦ [Свет победил!] §a" + killer.getName() + " §fодолел Посланника Шайтана §c" + victim.getName() + "§f! §7(Счёт: " + lightWins + ":" + darkWins + ")");
                return;
            }
            if (isShaitanEnvoy(killer) && isWarLightChampion(victim)) {
                darkWins++;
                getConfig().set("war.dark_wins", darkWins);
                addInt(killer, imanKey, -8);
                updatePlayerRankDisplay(killer);
                killer.getInventory().addItem(new ItemStack(Material.COPPER_INGOT, 3));
                killer.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 6, 0));
                Bukkit.broadcastMessage("§4☠ [Тьма торжествует!] §c" + killer.getName() + " §fсразил праведника §e" + victim.getName() + "§f! §7(Счёт: " + lightWins + ":" + darkWins + ")");
                return;
            }
        }
        if (event.getEntity() instanceof Pig && isIslam(killer)) {
            addInt(killer, imanKey, -2);
            killer.sendActionBar("§c⚠ Свинина — харам! (-2 Иман)");
        } else if ((event.getEntity() instanceof Sheep || event.getEntity() instanceof Cow) &&
                isIslam(killer) &&
                bismillahBuffUntil.getOrDefault(killer.getUniqueId(), 0L) > System.currentTimeMillis()) {
            Material meat = event.getEntity() instanceof Sheep ? Material.MUTTON : Material.BEEF;
            event.getDrops().add(new ItemStack(meat, 1 + random.nextInt(2)));
            killer.sendActionBar("§a✦ Халяльный убой (Бисмиллях)! +Доп. мясо");
        } else if (event.getEntity() instanceof Villager v) {
            if (v.getPersistentDataContainer().has(haramVillagerKey, PersistentDataType.BYTE)) {
                killer.sendActionBar("§eТы прогнал грешника-тунеядца. Но лучше наставлять их Кораном!");
            } else {
                punishSinOrCivil(killer, 15, 8.0, "Убийство мирного жителя — великий грех!");
                Bukkit.broadcastMessage("§c[Закон] §e" + killer.getName() + " §fубил невинного в деревне!");
            }
        } else if (event.getEntity() instanceof IronGolem) {
            punishSinOrCivil(killer, 15, 8.0, "Убийство защитника деревни — великий грех!");
            Bukkit.broadcastMessage("§c[Закон] §e" + killer.getName() + " §fубил защитника деревни!");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        namazPending.remove(id);
        prayingNow.remove(id);
        cachedDisplayPrefix.remove(id);
        lastFaithActionAt.remove(id);
        lastImanDecayAt.remove(id);
        punishReminderCooldown.remove(id);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        long now = System.currentTimeMillis();
        long muteEnd = chatMuteUntil.getOrDefault(player.getUniqueId(), 0L);
        if (muteEnd > now) {
            event.setCancelled(true);
            event.getRecipients().clear();
            long sec = (muteEnd - now) / 1000L;
            player.sendMessage("§c[Мут] §fТы не можешь писать в чат ещё §e" + sec + " сек. §fза сквернословие!");
            return;
        }

        String msg = event.getMessage();
        if (containsProfanity(msg)) {
            ReligionModule.Faith faith = religionModule != null
                    ? religionModule.getFaith(player)
                    : ReligionModule.Faith.ISLAM;
            if (faith == ReligionModule.Faith.ISLAM || faith == ReligionModule.Faith.CHRISTIANITY) {
                event.setCancelled(true);
                event.getRecipients().clear();
                chatMuteUntil.put(player.getUniqueId(), now + 60_000L);
                Bukkit.getScheduler().runTask(this, () ->
                        punishSinOrCivil(player, 5, 4.0, "Сквернословие и мат запрещены на этом пути! Мут на 60 сек."));
                return;
            }
            // Нейтральные, буддисты и светские могут говорить свободно — без мута и штрафа.
        }

        String prefix = cachedDisplayPrefix.getOrDefault(player.getUniqueId(), "§7[Путник] §f");
        event.setFormat(prefix + "%s§f: %s");

        if (npcAiModule != null && npcAiModule.isPrivateDialogueMessage(player, msg)) {
            event.setCancelled(true);
            event.getRecipients().clear();
            npcAiModule.handleChatAsync(player, msg, true);
            return;
        }

        if (npcAiModule != null) {
            npcAiModule.handleChatAsync(player, msg, false);
        }

        String lower = msg.toLowerCase();
        if (lower.contains("бисмиллях") || lower.contains("иншаллах") || lower.contains("машаллах") || lower.contains("аллах") || lower.contains("альхамдулиллах")) {
            Bukkit.getScheduler().runTask(this, () -> {
                if (player.isOnline() && isIslam(player) && !isShaitanEnvoy(player)) {
                    triggerBlessing(player);
                }
            });
        } else if (lower.contains("астагфируллах")) {
            Bukkit.getScheduler().runTask(this, () -> {
                if (player.isOnline() && isIslam(player)) {
                    player.sendMessage("§e[Покаяние] §fЧтобы принести настоящее покаяние, введи команду §a/tawba §7(нужно стоять на месте).");
                }
            });

        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String cmd = command.getName().toLowerCase(java.util.Locale.ROOT);
        boolean admin = sender.isOp() || sender.hasPermission("kolbidjon.admin");
        String current = args.length > 0 ? args[args.length - 1].toLowerCase(java.util.Locale.ROOT) : "";

        List<String> candidates = switch (cmd) {
            case "kolbidjon" -> {
                if (!admin) yield List.of();
                if (args.length == 1) {
                    yield List.of("restart", "limbo", "structure", "locate", "mobai", "bloodmoon", "stacksize", "item", "items", "testkit", "reload", "spawn", "tent", "oasis", "ladder", "shawarma", "plov");
                }
                String sub = args[0].toLowerCase(java.util.Locale.ROOT);
                if (args.length == 2) {
                    yield switch (sub) {
                        case "restart", "рестарт" -> List.of("now", "30", "60", "5m", "cancel", "status");
                        case "limbo", "лимбо" -> {
                            List<String> opts = new ArrayList<>();
                            opts.add("all");
                            opts.addAll(onlinePlayerNames());
                            yield opts;
                        }
                        case "structure", "структура" -> List.of("caravanserai", "chapel", "shrine", "oasis", "observatory", "forge", "clean");
                        case "locate", "найти" -> List.of("caravanserai", "chapel", "shrine", "oasis", "observatory", "forge", "all");
                        case "mobai", "ии" -> List.of("on", "off", "status");
                        case "stacksize", "stack", "стак" -> List.of("67", "64", "99", "on", "off", "status");
                        case "bloodmoon", "луна" -> List.of("start", "stop", "status");
                        case "item", "предмет" -> {
                            List<String> ids = new ArrayList<>();
                            ids.add("all");
                            ids.addAll(KolbidjonItemsModule.MODEL_SPECS.keySet());
                            yield ids;
                        }
                        case "testkit" -> onlinePlayerNames();
                        default -> List.of();
                    };
                }
                if (args.length == 3) {
                    if (sub.equals("locate") || sub.equals("найти")) yield List.of("tp");
                    if (sub.equals("item") || sub.equals("предмет")) yield onlinePlayerNames();
                }
                yield List.of();
            }
            case "vanish" -> {
                if (!admin) yield List.of();
                if (args.length == 1) yield List.of("silent", "pickup", "list");
                yield List.of();
            }
            case "halal" -> {
                if (args.length == 1) yield List.of("top", "banish", "bless");
                if (args.length == 2 && args[0].equalsIgnoreCase("bless")) yield onlinePlayerNames();
                yield List.of();
            }
            case "quran" -> args.length == 1 ? List.of("menu") : List.of();
            case "zakat" -> args.length == 1 ? onlinePlayerNames() : List.of();
            case "mosque" -> (admin && args.length == 1) ? List.of("remove") : List.of();
            case "shaitan" -> {
                if (args.length == 1) yield List.of("shrine", "shop", "pact", "surge", "summon", "curse");
                if (args.length == 2 && args[0].equalsIgnoreCase("curse")) yield onlinePlayerNames();
                yield List.of();
            }
            case "music" -> args.length == 1 ? List.of("toggle", "on", "off", "status") : List.of();
            case "religion" -> args.length == 1 ? List.of("status", "balance", "items", "priest", "redeem") : List.of();
            case "church" -> args.length == 1 ? (admin ? List.of("find", "chapel", "remove") : List.of("find")) : List.of();
            case "prayer" -> {
                if (args.length == 1) yield List.of("penance", "status", "bless", "trial");
                if (args.length == 2 && args[0].equalsIgnoreCase("bless")) yield onlinePlayerNames();
                if (args.length == 2 && args[0].equalsIgnoreCase("trial")) yield List.of("accept", "resist");
                yield List.of();
            }
            case "guide" -> {
                if (args.length == 1) yield ServerGuideCatalog.tabCompleteKeys();
                if (args.length == 2 && (args[0].equalsIgnoreCase("road") || args[0].equalsIgnoreCase("дорога"))) yield List.of("claim");
                yield List.of();
            }
            case "discoveries" -> args.length == 1 ? List.of("me") : List.of();
            case "winter" -> {
                if (args.length == 1) yield List.of("status", "snow");
                if (args.length == 2 && args[0].equalsIgnoreCase("snow")) yield List.of("toggle", "preview", "stop");
                yield List.of();
            }
            default -> List.of();
        };

        List<String> matches = new ArrayList<>();
        for (String opt : candidates) {
            if (opt.toLowerCase(java.util.Locale.ROOT).startsWith(current)) {
                matches.add(opt);
            }
        }
        return matches;
    }

    private List<String> onlinePlayerNames() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (vanishModule != null && vanishModule.isVanished(p)) continue;
            names.add(p.getName());
        }
        return names;
    }

}
