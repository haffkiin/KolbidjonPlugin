package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class CityDiplomacyAndEventsModule implements Listener {

    public record QuestSpec(Material material, int amount, int rewardEmeralds, String russianLabel) {}

    public static final List<String> PROFESSION_ROTATION = List.of(
            "FARMER",
            "LIBRARIAN",
            "ARMORER",
            "TOOLSMITH",
            "WEAPONSMITH",
            "CLERIC",
            "MASON",
            "SHEPHERD",
            "BUTCHER",
            "CARTOGRAPHER"
    );

    private static final List<QuestSpec> CITY_QUESTS = List.of(
            new QuestSpec(Material.WHEAT, 64, 14, "Пшеница"),
            new QuestSpec(Material.STONE_BRICKS, 32, 12, "Каменные кирпичи"),
            new QuestSpec(Material.IRON_INGOT, 16, 18, "Железные слитки"),
            new QuestSpec(Material.OAK_LOG, 32, 12, "Дубовые брёвна"),
            new QuestSpec(Material.BOOKSHELF, 12, 20, "Книжные полки"),
            new QuestSpec(Material.BREAD, 32, 14, "Хлеб"),
            new QuestSpec(Material.GLASS, 16, 12, "Стекло")
    );

    private static final List<String> MAYOR_GREETINGS = List.of(
            "Рад видеть вас, мэр! Город процветает!",
            "Доброго дня, правитель! Торговля идёт бойко.",
            "Слава нашему городу! Жители довольны.",
            "Спасибо за заботу о городе, наш край крепнет!",
            "Хорошая погода для строительства новых кварталов!"
    );

    private static final long HOME_COOLDOWN_MS = 60_000L;
    private static final long VISIT_COOLDOWN_MS = 30_000L;
    private static final long COMBAT_TAG_MS = 10_000L;
    private static final long BANNER_COOLDOWN_MS = 15_000L;
    private static final long INVITE_TTL_MS = 120_000L;
    private static final long ALLY_REQUEST_TTL_MS = 300_000L;
    private static final long GREETING_COOLDOWN_MS = 180_000L;
    private static final long INCOME_PERIOD_TICKS = 20L * 60L * 15L; // 15 minutes
    private static final long VILLAGER_LIFE_TICKS = 20L * 30L;       // 30 seconds

    private final KolbidjonPlugin plugin;
    private final SultanateModule sultanate;
    private final CityDistrictModule districts;
    private final Random random = new Random();

    private final Map<UUID, Long> homeCooldowns = new HashMap<>();
    private final Map<UUID, Long> visitCooldowns = new HashMap<>();
    private final Map<UUID, Long> lastCombatAt = new HashMap<>();
    private final Map<UUID, Map<String, Long>> bannerCooldowns = new HashMap<>();
    private final Map<UUID, Map<String, Long>> pendingInvites = new HashMap<>();
    private final Map<String, Map<String, Long>> pendingAllyRequests = new HashMap<>();
    private final Map<UUID, Long> lastVillagerGreeting = new HashMap<>();

    private BukkitTask incomeTask;
    private BukkitTask livingVillagerTask;

    public CityDiplomacyAndEventsModule(KolbidjonPlugin plugin, SultanateModule sultanate, CityDistrictModule districts) {
        this.plugin = plugin;
        this.sultanate = sultanate;
        this.districts = districts;
    }

    public void startTasks() {
        stopTasks();
        this.incomeTask = Bukkit.getScheduler().runTaskTimer(plugin, this::runPeriodicIncomeTick, INCOME_PERIOD_TICKS, INCOME_PERIOD_TICKS);
        this.livingVillagerTask = Bukkit.getScheduler().runTaskTimer(plugin, this::runLivingVillagersTick, VILLAGER_LIFE_TICKS, VILLAGER_LIFE_TICKS);
    }

    public void stopTasks() {
        if (incomeTask != null) {
            incomeTask.cancel();
            incomeTask = null;
        }
        if (livingVillagerTask != null) {
            livingVillagerTask.cancel();
            livingVillagerTask = null;
        }
    }

    // --- Pure Static Helpers (Unit-Testable) ---

    public static int calculateCityLevel(int chunks, int villagers, int distinctDistricts, int questsDone) {
        if (chunks >= 25 && villagers >= 14 && distinctDistricts >= 5 && questsDone >= 8) {
            return 5;
        }
        if (chunks >= 18 && villagers >= 10 && distinctDistricts >= 4 && questsDone >= 4) {
            return 4;
        }
        if (chunks >= 13 && villagers >= 7 && distinctDistricts >= 2 && questsDone >= 2) {
            return 3;
        }
        if (chunks >= 10 && villagers >= 4 && distinctDistricts >= 1 && questsDone >= 1) {
            return 2;
        }
        return 1;
    }

    public static String levelTitle(int level) {
        return switch (level) {
            case 2 -> "Городок";
            case 3 -> "Город";
            case 4 -> "Столица";
            case 5 -> "Мегаполис";
            default -> "Посёлок";
        };
    }

    public static String formatNextLevelProgress(int level, int chunks, int villagers, int distinctDistricts, int questsDone) {
        return switch (level) {
            case 1 -> "До Ур.2: чанки " + chunks + "/10, жит. " + villagers + "/4, районы " + distinctDistricts + "/1, заказы " + questsDone + "/1";
            case 2 -> "До Ур.3: чанки " + chunks + "/13, жит. " + villagers + "/7, районы " + distinctDistricts + "/2, заказы " + questsDone + "/2";
            case 3 -> "До Ур.4: чанки " + chunks + "/18, жит. " + villagers + "/10, районы " + distinctDistricts + "/4, заказы " + questsDone + "/4";
            case 4 -> "До Ур.5: чанки " + chunks + "/25, жит. " + villagers + "/14, районы " + distinctDistricts + "/5, заказы " + questsDone + "/8";
            default -> "Максимальный уровень достигнут!";
        };
    }

    public static String levelPerkDescription(int level) {
        return switch (level) {
            case 2 -> "Доступно городское знамя (клик по Паспорту)";
            case 3 -> "Герой деревни I по всему городу (скидки у жителей)";
            case 4 -> "Постоянная Скорость I + Герой деревни I в городе";
            case 5 -> "Постоянная Спешка I + Скорость I + Герой деревни I";
            default -> "Базовый доход казны и приват территории";
        };
    }

    public String getCityLevelProgressLine(String cityId) {
        if (cityId == null) return "";
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        int chunks = sultanate.getCityChunkCount(cityId);
        int villagers = sultanate.getCityVillagerCount(cityId);
        int distinct = districts != null ? districts.getDistinctDistrictCount(cityId) : 0;
        int questsDone = cfg != null ? cfg.getInt("cities." + cityId + ".quests_done", 0) : 0;
        int level = calculateCityLevel(chunks, villagers, distinct, questsDone);
        return formatNextLevelProgress(level, chunks, villagers, distinct, questsDone);
    }

    public static int baseIncomeForLevel(int level) {
        return switch (level) {
            case 2 -> 4;
            case 3 -> 7;
            case 4 -> 11;
            case 5 -> 16;
            default -> 2;
        };
    }

    public static int calculatePeriodicIncome(int level, int villagers, int districtBonus, int happiness, boolean hasAlly) {
        int clampedLevel = Math.max(1, Math.min(5, level));
        int clampedHappiness = Math.max(0, Math.min(100, happiness));
        int base = baseIncomeForLevel(clampedLevel);
        double raw = base + Math.max(0, villagers) + Math.max(0, districtBonus);
        double happinessMult = 0.7 + (clampedHappiness / 100.0) * 0.6; // 0.7x .. 1.3x
        double total = raw * happinessMult;
        if (hasAlly) {
            total *= 1.15;
        }
        return Math.max(1, (int) Math.round(total));
    }

    public static String pickProfessionKeyForIndex(int index) {
        int slot = Math.floorMod(index, PROFESSION_ROTATION.size());
        return PROFESSION_ROTATION.get(slot);
    }

    // --- Public Query API ---

    public int getCityLevel(String cityId) {
        if (cityId == null) return 1;
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        int chunks = sultanate.getCityChunkCount(cityId);
        int villagers = sultanate.getCityVillagerCount(cityId);
        int distinct = districts != null ? districts.getDistinctDistrictCount(cityId) : 0;
        int questsDone = cfg != null ? cfg.getInt("cities." + cityId + ".quests_done", 0) : 0;
        return calculateCityLevel(chunks, villagers, distinct, questsDone);
    }

    public String getCityLevelTitle(int level) {
        return levelTitle(level);
    }

    public String getCityLevelTitle(String cityId, int level) {
        if (cityId == null) return levelTitle(level);
        return sultanate.getCityType(cityId).getLevelTitle(level);
    }

    public QuestSpec getActiveQuestSummary(String cityId) {
        if (cityId == null) return CITY_QUESTS.get(0);
        return ensureActiveQuest(cityId);
    }

    public int getEffectiveQuestReward(String cityId, int baseReward) {
        if (cityId == null) return Math.max(1, baseReward);
        return CityGovernance.applyQuestRewardBonus(sultanate.getCityType(cityId), baseReward);
    }

    public int getVisitFee(String ownCityId, String targetCityId) {
        if (targetCityId == null || targetCityId.equals(ownCityId)) return 0;
        if (ownCityId != null && areAllies(ownCityId, targetCityId)) return 0;
        if (ownCityId != null && CityGovernance.hasFreeVisits(sultanate.getCityType(ownCityId))) return 0;
        return Math.max(0, plugin.getConfig().getInt("sultanate.visit-fee", 4));
    }

    public boolean areAllies(String cityA, String cityB) {
        if (cityA == null || cityB == null || cityA.equals(cityB)) return false;
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        if (cfg == null) return false;
        List<String> alliesA = cfg.getStringList("cities." + cityA + ".allies");
        List<String> alliesB = cfg.getStringList("cities." + cityB + ".allies");
        return alliesA.contains(cityB) && alliesB.contains(cityA);
    }

    public Villager.Profession pickNextVillagerProfession(String cityId) {
        int index = 0;
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        if (cfg != null && cityId != null) {
            index = cfg.getInt("cities." + cityId + ".profession_cursor", 0);
            cfg.set("cities." + cityId + ".profession_cursor", index + 1);
            sultanate.saveCitiesConfig();
        }
        String key = pickProfessionKeyForIndex(index);
        return professionFromKey(key);
    }

    private Villager.Profession professionFromKey(String key) {
        return switch (key) {
            case "LIBRARIAN" -> Villager.Profession.LIBRARIAN;
            case "ARMORER" -> Villager.Profession.ARMORER;
            case "TOOLSMITH" -> Villager.Profession.TOOLSMITH;
            case "WEAPONSMITH" -> Villager.Profession.WEAPONSMITH;
            case "CLERIC" -> Villager.Profession.CLERIC;
            case "MASON" -> Villager.Profession.MASON;
            case "SHEPHERD" -> Villager.Profession.SHEPHERD;
            case "BUTCHER" -> Villager.Profession.BUTCHER;
            case "CARTOGRAPHER" -> Villager.Profession.CARTOGRAPHER;
            default -> Villager.Profession.FARMER;
        };
    }

    // --- Commands ---

    public boolean handleHomeCommand(Player player) {
        String cityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (cityId == null) {
            player.sendMessage("§c[Город] §fВы не состоите в городе. Основать: §e/sultan create <название>");
            return true;
        }
        if (isInCombat(player)) {
            player.sendMessage("§c[Город] §fНельзя телепортироваться домой во время боя! Подождите немного.");
            return true;
        }
        long now = System.currentTimeMillis();
        if (!player.hasPermission("kolbidjon.admin")) {
            long last = homeCooldowns.getOrDefault(player.getUniqueId(), 0L);
            long rem = HOME_COOLDOWN_MS - (now - last);
            if (rem > 0) {
                player.sendMessage("§e[Город] §fТелепорт домой будет доступен через §f" + ((rem + 999) / 1000) + " сек.");
                return true;
            }
        }
        Location center = sultanate.getCityCenter(cityId);
        if (center == null || center.getWorld() == null) {
            player.sendMessage("§c[Город] §fЦентр города не найден.");
            return true;
        }
        Location safe = findSafeTeleportLocation(center);
        player.teleport(safe);
        homeCooldowns.put(player.getUniqueId(), now);
        player.playSound(safe, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.15f);
        safe.getWorld().spawnParticle(Particle.PORTAL, safe.clone().add(0, 1.0, 0), 20, 0.4, 0.6, 0.4, 0.05);
        player.sendMessage("§a[Город] §fДобро пожаловать домой в «§e" + sultanate.getCityDisplayName(cityId) + "§f»!");
        return true;
    }

    public boolean handleVisitCommand(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage("§eИспользование: §f/sultan visit <город> §7(бесплатно к союзникам, 4 изумр. к нейтральным)");
            return true;
        }
        String query = joinArgs(args, 1);
        String targetCityId = resolveCityId(query);
        if (targetCityId == null) {
            player.sendMessage("§c[Город] §fГород «§e" + query + "§f» не найден. Список: §e/sultan list");
            return true;
        }
        String ownCityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (targetCityId.equals(ownCityId)) {
            return handleHomeCommand(player);
        }
        if (isInCombat(player)) {
            player.sendMessage("§c[Город] §fНельзя путешествовать в другой город во время боя!");
            return true;
        }
        long now = System.currentTimeMillis();
        if (!player.hasPermission("kolbidjon.admin")) {
            long last = visitCooldowns.getOrDefault(player.getUniqueId(), 0L);
            long rem = VISIT_COOLDOWN_MS - (now - last);
            if (rem > 0) {
                player.sendMessage("§e[Город] §fСледующий визит будет доступен через §f" + ((rem + 999) / 1000) + " сек.");
                return true;
            }
        }
        Location targetCenter = sultanate.getCityCenter(targetCityId);
        if (targetCenter == null || targetCenter.getWorld() == null) {
            player.sendMessage("§c[Город] §fУ города «§e" + sultanate.getCityDisplayName(targetCityId) + "§f» не задан центр.");
            return true;
        }

        boolean allied = ownCityId != null && areAllies(ownCityId, targetCityId);
        int fee = getVisitFee(ownCityId, targetCityId);
        if (fee > 0 && !player.hasPermission("kolbidjon.admin")) {
            int have = countMaterial(player.getInventory(), Material.EMERALD);
            if (have < fee) {
                player.sendMessage("§c[Город] §fПошлина за визит в нейтральный город: §e" + fee + " изумр.§f (у вас §e" + have + "§f). К союзникам — бесплатно!");
                return true;
            }
            removeMaterial(player.getInventory(), Material.EMERALD, fee);
            sultanate.addCityTreasury(targetCityId, fee);
        }

        Location safe = findSafeTeleportLocation(targetCenter);
        player.teleport(safe);
        visitCooldowns.put(player.getUniqueId(), now);
        player.playSound(safe, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.05f);
        safe.getWorld().spawnParticle(Particle.PORTAL, safe.clone().add(0, 1.0, 0), 20, 0.4, 0.6, 0.4, 0.05);
        String targetName = sultanate.getCityDisplayName(targetCityId);
        if (allied) {
            player.sendMessage("§a[Визит] §fВы прибыли в союзный город «§e" + targetName + "§f» §7(бесплатно)§f!");
        } else if (fee > 0 && !player.hasPermission("kolbidjon.admin")) {
            player.sendMessage("§a[Визит] §fВы прибыли в город «§e" + targetName + "§f»! Пошлина §e" + fee + " изумр. §fпоступила в его казну.");
        } else {
            player.sendMessage("§a[Визит] §fВы прибыли в город «§e" + targetName + "§f»!");
        }
        return true;
    }

    public boolean handleTreasuryCommand(Player player, String[] args) {
        String cityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (cityId == null) {
            player.sendMessage("§c[Казна] §fВы не состоите в городе.");
            return true;
        }

        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "treasury";
        String action = "info";
        int amountIndex = 1;

        if (sub.equals("deposit") || sub.equals("вложить")) {
            action = "deposit";
            amountIndex = 1;
        } else if (sub.equals("withdraw") || sub.equals("снять")) {
            action = "withdraw";
            amountIndex = 1;
        } else if (args.length >= 2) {
            String second = args[1].toLowerCase(Locale.ROOT);
            if (second.equals("deposit") || second.equals("вложить")) {
                action = "deposit";
                amountIndex = 2;
            } else if (second.equals("withdraw") || second.equals("снять")) {
                action = "withdraw";
                amountIndex = 2;
            }
        }

        if (action.equals("deposit")) {
            if (args.length <= amountIndex) {
                player.sendMessage("§eИспользование: §f/sultan deposit <кол-во изумрудов>");
                return true;
            }
            int amount = parsePositiveInt(args[amountIndex]);
            if (amount <= 0 || amount > 10_000) {
                player.sendMessage("§c[Казна] §fУкажите корректное число изумрудов (1..10000).");
                return true;
            }
            int have = countMaterial(player.getInventory(), Material.EMERALD);
            if (have < amount) {
                player.sendMessage("§c[Казна] §fУ вас только §e" + have + " изумр.§f, а вы хотите вложить §e" + amount + "§f.");
                return true;
            }
            removeMaterial(player.getInventory(), Material.EMERALD, amount);
            sultanate.addCityTreasury(cityId, amount);
            int balance = sultanate.getCityTreasury(cityId);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
            notifyCityMembers(cityId, "§a[Казна] §f" + player.getName() + " вложил в казну §e" + amount + " изумр. §7(Баланс: §e" + balance + "§7)");
            return true;
        }

        if (action.equals("withdraw")) {
            if (!sultanate.isCityManager(cityId, player.getUniqueId())) {
                player.sendMessage("§c[Казна] §fСнимать средства из казны могут только мэр и заместители.");
                return true;
            }
            if (args.length <= amountIndex) {
                player.sendMessage("§eИспользование: §f/sultan withdraw <кол-во изумрудов>");
                return true;
            }
            int amount = parsePositiveInt(args[amountIndex]);
            if (amount <= 0 || amount > 10_000) {
                player.sendMessage("§c[Казна] §fУкажите корректное число изумрудов (1..10000).");
                return true;
            }
            int balance = sultanate.getCityTreasury(cityId);
            if (balance < amount) {
                player.sendMessage("§c[Казна] §fВ казне только §e" + balance + " изумр.");
                return true;
            }
            sultanate.addCityTreasury(cityId, -amount);
            giveEmeralds(player, amount);
            int nextBalance = sultanate.getCityTreasury(cityId);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 0.9f);
            notifyCityMembers(cityId, "§e[Казна] §f" + player.getName() + " снял из казны §e" + amount + " изумр. §7(Остаток: §e" + nextBalance + "§7)");
            return true;
        }

        // Info view
        int balance = sultanate.getCityTreasury(cityId);
        int level = getCityLevel(cityId);
        String levelTitle = getCityLevelTitle(level);
        int happiness = districts != null ? districts.getCityHappiness(cityId) : 50;
        int villagers = sultanate.getCityVillagerCount(cityId);
        int districtBonus = districts != null ? districts.getDistrictIncomeBonus(cityId) : 0;
        boolean hasAlly = !getAllies(cityId).isEmpty();
        int estIncome = calculatePeriodicIncome(level, villagers, districtBonus, happiness, hasAlly);
        int questsDone = sultanate.getCitiesConfig().getInt("cities." + cityId + ".quests_done", 0);

        player.sendMessage("§8§m----------------------------------------");
        player.sendMessage("§6§lКазна города «§e" + sultanate.getCityDisplayName(cityId) + "§6§l»");
        player.sendMessage("§7Баланс казны: §a" + balance + " изумр.");
        player.sendMessage("§7Уровень: §e" + level + " (" + levelTitle + ") §8| §7Счастье: §a" + happiness + "%");
        player.sendMessage("§7Ожидаемый доход (раз в 15 мин): §e+" + estIncome + " изумр." + (hasAlly ? " §a(+15% союз)" : ""));
        player.sendMessage("§7Выполнено заказов: §f" + questsDone + " §8| §7Жителей: §f" + villagers + " §8| §7Бонус районов: §b+" + districtBonus);
        player.sendMessage("§7Команды: §f/sultan deposit <кол-во> §8| §f/sultan withdraw <кол-во>");
        player.sendMessage("§8§m----------------------------------------");
        return true;
    }

    public boolean handleRoleCommand(Player player, String[] args) {
        String cityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (cityId == null) {
            player.sendMessage("§c[Город] §fВы не состоите в городе.");
            return true;
        }
        if (!sultanate.isCityOwner(cityId, player.getUniqueId()) && !player.hasPermission("kolbidjon.admin")) {
            player.sendMessage("§c[Город] §fНазначать роли может только основатель (мэр) города.");
            return true;
        }
        if (args.length < 3) {
            player.sendMessage("§eИспользование: §f/sultan role <игрок> <deputy|builder|citizen> §7(или зам|строитель|житель)");
            return true;
        }

        UUID targetId = findMemberUuidByName(cityId, args[1]);
        if (targetId == null) {
            player.sendMessage("§c[Город] §fИгрок «§e" + args[1] + "§f» не найден среди жителей вашего города.");
            return true;
        }
        if (sultanate.isCityOwner(cityId, targetId)) {
            player.sendMessage("§c[Город] §fНельзя изменить роль основателя города.");
            return true;
        }

        String normalized = normalizeRole(args[2]);
        if (normalized == null) {
            player.sendMessage("§c[Город] §fДоступные роли: §edeputy (зам)§f, §ebuilder (строитель)§f, §ecitizen (житель)§f.");
            return true;
        }

        YamlConfiguration cfg = sultanate.getCitiesConfig();
        cfg.set("cities." + cityId + ".roles." + targetId, normalized);
        sultanate.saveCitiesConfig();

        String targetName = resolvePlayerName(targetId, args[1]);
        String roleRu = formatRoleRussian(normalized);
        player.sendMessage("§a[Город] §fИгроку §e" + targetName + " §fназначена роль: §b" + roleRu + "§f.");
        Player onlineTarget = Bukkit.getPlayer(targetId);
        if (onlineTarget != null && onlineTarget.isOnline()) {
            onlineTarget.sendMessage("§6[Город] §fВам назначена роль §b" + roleRu + " §fв городе «§e" + sultanate.getCityDisplayName(cityId) + "§f»!");
        }
        return true;
    }

    public boolean handleAllyCommand(Player player, String[] args) {
        String cityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (cityId == null) {
            player.sendMessage("§c[Дипломатия] §fВы не состоите в городе.");
            return true;
        }
        if (!sultanate.isCityManager(cityId, player.getUniqueId())) {
            player.sendMessage("§c[Дипломатия] §fУправлять союзами могут только мэр и заместители.");
            return true;
        }

        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "ally";
        boolean isNeutral = sub.equals("neutral") || sub.equals("нейтрал");
        int targetArgStart = 1;
        if (!isNeutral && args.length >= 2) {
            String second = args[1].toLowerCase(Locale.ROOT);
            if (second.equals("neutral") || second.equals("нейтрал") || second.equals("break") || second.equals("разорвать")) {
                isNeutral = true;
                targetArgStart = 2;
            } else if (second.equals("accept") || second.equals("принять")) {
                targetArgStart = 2;
            }
        }

        if (args.length <= targetArgStart) {
            List<String> allies = getAllies(cityId);
            player.sendMessage("§8§m----------------------------------------");
            if (allies.isEmpty()) {
                player.sendMessage("§7Союзники города: §fнет");
            } else {
                List<String> names = new ArrayList<>();
                for (String a : allies) names.add(sultanate.getCityDisplayName(a));
                player.sendMessage("§aСоюзники города: §e" + String.join(", ", names));
            }
            Map<String, Long> incoming = pendingAllyRequests.get(cityId);
            if (incoming != null && !incoming.isEmpty()) {
                long now = System.currentTimeMillis();
                List<String> reqNames = new ArrayList<>();
                incoming.entrySet().removeIf(e -> e.getValue() < now);
                for (String fromId : incoming.keySet()) {
                    reqNames.add(sultanate.getCityDisplayName(fromId));
                }
                if (!reqNames.isEmpty()) {
                    player.sendMessage("§eВходящие предложения союза: §f" + String.join(", ", reqNames));
                }
            }
            player.sendMessage("§7Заключить/принять: §f/sultan ally <город> §8| §7Разорвать: §f/sultan neutral <город>");
            player.sendMessage("§8§m----------------------------------------");
            return true;
        }

        String query = joinArgs(args, targetArgStart);
        String targetCityId = resolveCityId(query);
        if (targetCityId == null) {
            player.sendMessage("§c[Дипломатия] §fГород «§e" + query + "§f» не найден.");
            return true;
        }
        if (targetCityId.equals(cityId)) {
            player.sendMessage("§c[Дипломатия] §fНельзя заключить или разорвать союз со своим же городом.");
            return true;
        }

        String myName = sultanate.getCityDisplayName(cityId);
        String targetName = sultanate.getCityDisplayName(targetCityId);

        if (isNeutral) {
            if (!areAllies(cityId, targetCityId)) {
                player.sendMessage("§e[Дипломатия] §fВы не состоите в союзе с городом «§e" + targetName + "§f».");
                return true;
            }
            removeAllyPair(cityId, targetCityId);
            notifyCityMembers(cityId, "§e[Дипломатия] §fСоюз с городом «§e" + targetName + "§f» расторгнут. Отношения теперь нейтральные.");
            notifyCityMembers(targetCityId, "§e[Дипломатия] §fГород «§e" + myName + "§f» расторг союз с вами.");
            return true;
        }

        if (areAllies(cityId, targetCityId)) {
            player.sendMessage("§a[Дипломатия] §fВы уже в союзе с городом «§e" + targetName + "§f»!");
            return true;
        }

        long now = System.currentTimeMillis();
        Map<String, Long> incomingForMe = pendingAllyRequests.get(cityId);
        if (incomingForMe != null) {
            Long expires = incomingForMe.get(targetCityId);
            if (expires != null && expires >= now) {
                incomingForMe.remove(targetCityId);
                addAllyPair(cityId, targetCityId);
                notifyCityMembers(cityId, "§a§l[СОЮЗ] §fЗаключён союз с городом «§e" + targetName + "§f»! (+15% к доходу, бесплатный /sultan visit и защита от урона союзникам)");
                notifyCityMembers(targetCityId, "§a§l[СОЮЗ] §fГород «§e" + myName + "§f» принял ваш союз! (+15% к доходу, бесплатный /sultan visit и защита от урона союзникам)");
                return true;
            }
        }

        pendingAllyRequests.computeIfAbsent(targetCityId, k -> new HashMap<>()).put(cityId, now + ALLY_REQUEST_TTL_MS);
        player.sendMessage("§a[Дипломатия] §fПредложение союза отправлено городу «§e" + targetName + "§f» (действует 5 мин).");
        notifyCityMembers(targetCityId, "§b[Дипломатия] §fГород «§e" + myName + "§f» предлагает вам союз! Принять: §e/sultan ally " + myName);
        return true;
    }

    public boolean handleInviteCommand(Player player, String[] args) {
        String cityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (cityId == null) {
            player.sendMessage("§c[Город] §fВы не состоите в городе.");
            return true;
        }
        if (!sultanate.isCityManager(cityId, player.getUniqueId())) {
            player.sendMessage("§c[Город] §fПриглашать игроков могут только мэр и заместители.");
            return true;
        }
        if (args.length < 2) {
            player.sendMessage("§eИспользование: §f/sultan invite <ник_игрока>");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null || !target.isOnline()) {
            player.sendMessage("§c[Город] §fИгрок «§e" + args[1] + "§f» не в сети.");
            return true;
        }
        if (sultanate.getPlayerCityId(target.getUniqueId()) != null) {
            player.sendMessage("§c[Город] §fИгрок §e" + target.getName() + " §fуже состоит в другом городе.");
            return true;
        }

        long expiresAt = System.currentTimeMillis() + INVITE_TTL_MS;
        pendingInvites.computeIfAbsent(target.getUniqueId(), k -> new HashMap<>()).put(cityId, expiresAt);
        String cityName = sultanate.getCityDisplayName(cityId);
        player.sendMessage("§a[Город] §fПриглашение отправлено игроку §e" + target.getName() + " §7(действует 2 мин)§f.");
        target.sendMessage("§8§m----------------------------------------");
        target.sendMessage("§6[Приглашение] §fИгрок §e" + player.getName() + " §fприглашает вас в город «§e" + cityName + "§f»!");
        target.sendMessage("§aВступить: §f/sultan join " + cityName + " §7(действует 2 минуты)");
        target.sendMessage("§8§m----------------------------------------");
        target.playSound(target.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.3f);
        return true;
    }

    public boolean handleJoinCommand(Player player, String[] args) {
        if (sultanate.getPlayerCityId(player.getUniqueId()) != null) {
            player.sendMessage("§c[Город] §fВы уже состоите в городе. Сначала покиньте его: §e/sultan leave");
            return true;
        }
        Map<String, Long> invites = pendingInvites.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        if (invites != null) {
            invites.entrySet().removeIf(e -> e.getValue() < now);
        }
        if (invites == null || invites.isEmpty()) {
            player.sendMessage("§c[Город] §fУ вас нет активных приглашений в город.");
            return true;
        }

        String targetCityId;
        if (args.length < 2) {
            if (invites.size() == 1) {
                targetCityId = invites.keySet().iterator().next();
            } else {
                player.sendMessage("§eИспользование: §f/sultan join <название_города>");
                return true;
            }
        } else {
            String query = joinArgs(args, 1);
            targetCityId = resolveCityId(query);
            if (targetCityId == null || !invites.containsKey(targetCityId)) {
                player.sendMessage("§c[Город] §fНет активного приглашения от города «§e" + query + "§f».");
                return true;
            }
        }

        invites.remove(targetCityId);
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        cfg.set("player_cities." + player.getUniqueId(), targetCityId);
        cfg.set("cities." + targetCityId + ".roles." + player.getUniqueId(), "citizen");
        sultanate.saveCitiesConfig();

        String cityName = sultanate.getCityDisplayName(targetCityId);
        plugin.updatePlayerRankDisplay(player);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        notifyCityMembers(targetCityId, "§a[Город] §fИгрок §e" + player.getName() + " §fвступил в город «§e" + cityName + "§f»!");
        return true;
    }

    public boolean handleLeaveCommand(Player player) {
        String cityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (cityId == null) {
            player.sendMessage("§c[Город] §fВы не состоите ни в одном городе.");
            return true;
        }
        if (sultanate.isCityOwner(cityId, player.getUniqueId())) {
            player.sendMessage("§c[Город] §fОснователь города не может просто покинуть город.");
            return true;
        }

        String cityName = sultanate.getCityDisplayName(cityId);
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        cfg.set("player_cities." + player.getUniqueId(), null);
        cfg.set("cities." + cityId + ".roles." + player.getUniqueId(), null);
        sultanate.saveCitiesConfig();

        player.sendMessage("§e[Город] §fВы покинули город «§e" + cityName + "§f».");
        plugin.updatePlayerRankDisplay(player);
        notifyCityMembers(cityId, "§e[Город] §fИгрок §e" + player.getName() + " §fпокинул город.");
        return true;
    }

    public boolean handleKickCommand(Player player, String[] args) {
        String cityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (cityId == null) {
            player.sendMessage("§c[Город] §fВы не состоите в городе.");
            return true;
        }
        if (!sultanate.isCityManager(cityId, player.getUniqueId())) {
            player.sendMessage("§c[Город] §fИсключать жителей могут только мэр и заместители.");
            return true;
        }
        if (args.length < 2) {
            player.sendMessage("§eИспользование: §f/sultan kick <ник_игрока>");
            return true;
        }

        UUID targetId = findMemberUuidByName(cityId, args[1]);
        if (targetId == null) {
            player.sendMessage("§c[Город] §fИгрок «§e" + args[1] + "§f» не состоит в вашем городе.");
            return true;
        }
        if (targetId.equals(player.getUniqueId())) {
            player.sendMessage("§c[Город] §fНельзя исключить самого себя. Используйте §e/sultan leave§f.");
            return true;
        }
        if (sultanate.isCityOwner(cityId, targetId)) {
            player.sendMessage("§c[Город] §fНельзя исключить основателя города!");
            return true;
        }

        YamlConfiguration cfg = sultanate.getCitiesConfig();
        cfg.set("player_cities." + targetId, null);
        cfg.set("cities." + cityId + ".roles." + targetId, null);
        sultanate.saveCitiesConfig();

        String targetName = resolvePlayerName(targetId, args[1]);
        String cityName = sultanate.getCityDisplayName(cityId);
        notifyCityMembers(cityId, "§e[Город] §fИгрок §e" + targetName + " §fисключён из города.");
        Player onlineTarget = Bukkit.getPlayer(targetId);
        if (onlineTarget != null && onlineTarget.isOnline()) {
            onlineTarget.sendMessage("§c[Город] §fВас исключили из города «§e" + cityName + "§f».");
        }
        return true;
    }

    public boolean handleCityListCommand(Player player) {
        Set<String> allIds = sultanate.getAllCityIds();
        if (allIds == null || allIds.isEmpty()) {
            player.sendMessage("§e[Города] §fПока не основано ни одного города. Будьте первым: §f/sultan create <название>");
            return true;
        }
        List<String> sorted = new ArrayList<>(allIds);
        sorted.sort(Comparator
                .comparingInt(this::getCityLevel).reversed()
                .thenComparingInt(sultanate::getCityChunkCount).reversed());

        player.sendMessage("§8§m----------------------------------------");
        player.sendMessage("§6§lГорода мира §7(" + sorted.size() + "):");
        for (String cid : sorted) {
            String name = sultanate.getCityDisplayName(cid);
            String color = sultanate.getCityColor(cid);
            String typeLabel = sultanate.getCityTypeLabel(cid);
            int level = getCityLevel(cid);
            String title = getCityLevelTitle(cid, level);
            int chunks = sultanate.getCityChunkCount(cid);
            int villagers = sultanate.getCityVillagerCount(cid);
            int happiness = districts != null ? districts.getCityHappiness(cid) : 50;
            String mayor = findMayorName(cid);
            String rulerTitle = sultanate.getCityType(cid).getRulerTitle();
            List<String> allies = getAllies(cid);
            String allyInfo = allies.isEmpty() ? "§7нет" : "§a" + allies.size();
            player.sendMessage(color + "• " + name + " §7[" + typeLabel + " • Ур." + level + " " + title + "] §8| §b" + chunks + " ч. §8| §a" + villagers + " жит. §8| §e☺" + happiness + "% §8| §7" + rulerTitle + ": §f" + mayor + " §8| §7Союзы: " + allyInfo);
        }
        player.sendMessage("§7Визит: §f/city visit <город> §8| Меню: §f/city");
        player.sendMessage("§8§m----------------------------------------");
        return true;
    }

    public boolean handleQuestCommand(Player player, String[] args) {
        String cityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (cityId == null) {
            player.sendMessage("§c[Заказ] §fВы не состоите в городе.");
            return true;
        }

        QuestSpec quest = ensureActiveQuest(cityId);
        int questsDone = sultanate.getCitiesConfig().getInt("cities." + cityId + ".quests_done", 0);
        int have = countMaterial(player.getInventory(), quest.material());

        boolean turnIn = args.length >= 2 && (
                args[1].equalsIgnoreCase("turnin") ||
                args[1].equalsIgnoreCase("сдать") ||
                args[1].equalsIgnoreCase("complete") ||
                args[1].equalsIgnoreCase("выполнить")
        );

        if (!turnIn) {
            int reward = getEffectiveQuestReward(cityId, quest.rewardEmeralds());
            player.sendMessage("§8§m----------------------------------------");
            player.sendMessage("§6§lГородской заказ «§e" + sultanate.getCityDisplayName(cityId) + "§6§l»");
            player.sendMessage("§7Нужно доставить: §e" + quest.russianLabel() + " ×" + quest.amount() + " §7(у вас: §f" + have + "§7)");
            player.sendMessage("§7Награда: §a+" + reward + " изумр. в казну §8+ §b25 опыта города");
            player.sendMessage("§7Всего выполнено заказов: §f" + questsDone);
            player.sendMessage("§aСдать заказ: §f/city quest turnin §7(или через меню §f/city§7)");
            player.sendMessage("§8§m----------------------------------------");
            return true;
        }

        if (have < quest.amount()) {
            player.sendMessage("§c[Заказ] §fНедостаточно ресурсов! Нужно §e" + quest.russianLabel() + " ×" + quest.amount() + "§f, у вас §e" + have + "§f.");
            return true;
        }

        int oldLevel = getCityLevel(cityId);
        int reward = getEffectiveQuestReward(cityId, quest.rewardEmeralds());
        removeMaterial(player.getInventory(), quest.material(), quest.amount());
        sultanate.addCityTreasury(cityId, reward);

        YamlConfiguration cfg = sultanate.getCitiesConfig();
        int nextDone = questsDone + 1;
        int nextXp = cfg.getInt("cities." + cityId + ".xp", 0) + 25;
        int nextIdx = (cfg.getInt("cities." + cityId + ".quest.index", 0) + 1) % CITY_QUESTS.size();
        QuestSpec nextQuest = CITY_QUESTS.get(nextIdx);

        cfg.set("cities." + cityId + ".quests_done", nextDone);
        cfg.set("cities." + cityId + ".xp", nextXp);
        saveQuestToConfig(cfg, cityId, nextIdx, nextQuest);
        sultanate.saveCitiesConfig();

        int newLevel = getCityLevel(cityId);
        notifyCityMembers(cityId, "§a§l[ЗАКАЗ ВЫПОЛНЕН] §f" + player.getName() + " сдал §e" + quest.russianLabel() + " ×" + quest.amount()
                + "§f! В казну зачислено §a+" + reward + " изумр.§f (+25 опыта города).");
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (sultanate.isCityMember(cityId, p.getUniqueId())) {
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.15f);
            }
        }
        if (newLevel > oldLevel) {
            String lvlTitle = getCityLevelTitle(cityId, newLevel);
            String cColor = sultanate.getCityColor(cityId);
            notifyCityMembers(cityId, "§6§l✦ ПОВЫШЕНИЕ УРОВНЯ ГОРОДА! ✦ §fТеперь город имеет уровень §e" + newLevel + " (" + lvlTitle + ")§f!");
            for (Player p : getOnlineCitizens(cityId)) {
                p.sendTitle(cColor + "✦ Уровень " + newLevel + "! ✦", "§fТеперь ваш город — " + lvlTitle, 10, 65, 20);
                p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1.2, 0), 24, 0.6, 0.6, 0.6, 0.12);
            }
        }
        int nextReward = getEffectiveQuestReward(cityId, nextQuest.rewardEmeralds());
        player.sendMessage("§7Следующий заказ: §e" + nextQuest.russianLabel() + " ×" + nextQuest.amount() + " §7(награда: §a" + nextReward + " изумр.§7)");
        return true;
    }

    // --- Event Listeners ---

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || from.getWorld() == null || to.getWorld() == null) return;
        if (from.getWorld().equals(to.getWorld())
                && (from.getBlockX() >> 4) == (to.getBlockX() >> 4)
                && (from.getBlockZ() >> 4) == (to.getBlockZ() >> 4)) {
            return;
        }

        Player player = event.getPlayer();
        Chunk fromChunk = from.getChunk();
        Chunk toChunk = to.getChunk();
        String fromCity = sultanate.findCityAtChunk(fromChunk);
        String toCity = sultanate.findCityAtChunk(toChunk);

        if (toCity != null && !toCity.equals(fromCity)) {
            long now = System.currentTimeMillis();
            Map<String, Long> perCity = bannerCooldowns.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>());
            long lastShown = perCity.getOrDefault(toCity, 0L);
            if (now - lastShown >= BANNER_COOLDOWN_MS) {
                perCity.put(toCity, now);
                String cityName = sultanate.getCityDisplayName(toCity);
                String color = sultanate.getCityColor(toCity);
                String typeLabel = sultanate.getCityTypeLabel(toCity);
                String levelTitle = getCityLevelTitle(toCity, getCityLevel(toCity));
                String districtName = getDistrictLabelForChunk(toCity, toChunk);
                String motto = sultanate.getCityMotto(toCity);
                int happiness = districts != null ? districts.getCityHappiness(toCity) : 50;
                String subtitle = "§f" + typeLabel + " §8• §7" + levelTitle + " §8• §b" + districtName + " §8• §a" + happiness + "%";
                player.sendTitle(
                        color + "✦ " + cityName + " ✦",
                        subtitle,
                        10, 55, 15
                );
                if (!motto.isEmpty()) {
                    ActionBarManager.send(player, ActionBarManager.PRIORITY_EVENT, 3500L, color + "«" + motto + "»");
                }
            }
        } else if (toCity != null && toCity.equals(fromCity) && districts != null) {
            String fromDist = districts.getChunkDistrict(toCity, sultanate.getChunkKey(fromChunk));
            String toDist = districts.getChunkDistrict(toCity, sultanate.getChunkKey(toChunk));
            if (!Objects.equals(fromDist, toDist)) {
                ActionBarManager.send(player, ActionBarManager.PRIORITY_EVENT, 3000L,
                        "§bРайон: §f" + districts.getDistrictDisplayName(toDist));
            }
        } else if (fromCity != null && toCity == null) {
            ActionBarManager.send(player, ActionBarManager.PRIORITY_EVENT, 2500L, "§7Дикие земли");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        Player attacker = extractPlayerDamager(event.getDamager());
        long now = System.currentTimeMillis();

        if (event.getEntity() instanceof Player victim) {
            if (attacker != null && !attacker.getUniqueId().equals(victim.getUniqueId())) {
                String chunkCity = sultanate.findCityAtLocation(victim.getLocation());
                if (chunkCity != null) {
                    String aCity = sultanate.getPlayerCityId(attacker.getUniqueId());
                    String vCity = sultanate.getPlayerCityId(victim.getUniqueId());
                    if (aCity != null && vCity != null && areAllies(aCity, vCity)
                            && (chunkCity.equals(aCity) || chunkCity.equals(vCity))) {
                        event.setCancelled(true);
                        attacker.sendActionBar("§a[Союз] §fНельзя атаковать союзника на союзной территории!");
                        return;
                    }
                }
                lastCombatAt.put(attacker.getUniqueId(), now);
                lastCombatAt.put(victim.getUniqueId(), now);
            } else if (event.getDamager() instanceof Monster
                    || (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Monster)) {
                lastCombatAt.put(victim.getUniqueId(), now);
            }
        } else if (attacker != null && event.getEntity() instanceof Monster) {
            lastCombatAt.put(attacker.getUniqueId(), now);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        bannerCooldowns.remove(id);
        lastCombatAt.remove(id);
        lastVillagerGreeting.remove(id);
    }

    // --- Scheduled Tasks ---

    private void runPeriodicIncomeTick() {
        Set<String> allIds = sultanate.getAllCityIds();
        if (allIds == null || allIds.isEmpty()) return;

        for (String cityId : allIds) {
            List<Player> onlineCitizens = getOnlineCitizens(cityId);
            if (onlineCitizens.isEmpty()) continue;

            int level = getCityLevel(cityId);
            int villagers = sultanate.getCityVillagerCount(cityId);
            int districtBonus = districts != null ? districts.getDistrictIncomeBonus(cityId) : 0;
            int happiness = districts != null ? districts.getCityHappiness(cityId) : 50;
            boolean hasAlly = !getAllies(cityId).isEmpty();
            int baseIncome = calculatePeriodicIncome(level, villagers, districtBonus, happiness, hasAlly);
            int income = CityGovernance.applyIncomeBonus(sultanate.getCityType(cityId), baseIncome);

            sultanate.addCityTreasury(cityId, income);
            int newBalance = sultanate.getCityTreasury(cityId);
            String cityName = sultanate.getCityDisplayName(cityId);
            String color = sultanate.getCityColor(cityId);
            String msg = "§a[Доход города] §f«" + color + cityName + "§f» получил §a+" + income + " изумр. §fв казну"
                    + (hasAlly ? " §7(+15% союз)" : "")
                    + " §8| §7Казна: §e" + newBalance;
            for (Player citizen : onlineCitizens) {
                citizen.sendMessage(msg);
            }
        }
    }

    private void runLivingVillagersTick() {
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            String cityId = sultanate.getPlayerCityId(p.getUniqueId());
            if (cityId == null || !sultanate.isCityManager(cityId, p.getUniqueId())) continue;
            if (!cityId.equals(sultanate.findCityAtLocation(p.getLocation()))) continue;

            for (Entity e : p.getNearbyEntities(8, 4, 8)) {
                if (e instanceof Villager v && v.isValid()) {
                    v.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, v.getLocation().add(0, 1.9, 0), 3, 0.3, 0.2, 0.3, 0);
                    long lastGreet = lastVillagerGreeting.getOrDefault(p.getUniqueId(), 0L);
                    if (now - lastGreet >= GREETING_COOLDOWN_MS) {
                        lastVillagerGreeting.put(p.getUniqueId(), now);
                        String rawName = v.getCustomName();
                        String speaker = (rawName != null && !rawName.isBlank()) ? rawName : "§6Житель";
                        String line = sultanate.getCityType(cityId).pickRandomGreeting(random);
                        p.sendMessage(speaker + "§f: §7«" + line + "»");
                    }
                    break;
                }
            }
        }
    }

    // --- Internal Helpers ---

    private boolean isInCombat(Player player) {
        if (player.hasPermission("kolbidjon.admin")) return false;
        long last = lastCombatAt.getOrDefault(player.getUniqueId(), 0L);
        return System.currentTimeMillis() - last < COMBAT_TAG_MS;
    }

    private Player extractPlayerDamager(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }

    private Location findSafeTeleportLocation(Location center) {
        World world = center.getWorld();
        int baseX = center.getBlockX();
        int baseZ = center.getBlockZ();
        int[][] offsets = {
                {0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1},
                {1, 1}, {-1, 1}, {1, -1}, {-1, -1},
                {2, 0}, {-2, 0}, {0, 2}, {0, -2}
        };
        for (int[] off : offsets) {
            int x = baseX + off[0];
            int z = baseZ + off[1];
            world.getChunkAt(x >> 4, z >> 4);
            int highestY = world.getHighestBlockYAt(x, z);
            Block floor = world.getBlockAt(x, highestY, z);
            Block feet = world.getBlockAt(x, highestY + 1, z);
            Block head = world.getBlockAt(x, highestY + 2, z);
            if (isSafeFloor(floor.getType()) && feet.isPassable() && head.isPassable()) {
                return new Location(world, x + 0.5, highestY + 1.0, z + 0.5, center.getYaw(), center.getPitch());
            }
        }
        int fallbackY = world.getHighestBlockYAt(baseX, baseZ);
        return new Location(world, baseX + 0.5, fallbackY + 1.0, baseZ + 0.5, center.getYaw(), center.getPitch());
    }

    private boolean isSafeFloor(Material mat) {
        if (!mat.isSolid()) return false;
        return mat != Material.LAVA
                && mat != Material.MAGMA_BLOCK
                && mat != Material.CACTUS
                && mat != Material.FIRE
                && mat != Material.SOUL_FIRE
                && mat != Material.CAMPFIRE
                && mat != Material.SOUL_CAMPFIRE
                && mat != Material.SWEET_BERRY_BUSH
                && mat != Material.POWDER_SNOW;
    }

    private String resolveCityId(String query) {
        if (query == null || query.isBlank()) return null;
        String needle = query.trim().toLowerCase(Locale.ROOT);
        Set<String> allIds = sultanate.getAllCityIds();
        if (allIds == null) return null;

        for (String id : allIds) {
            if (id.equalsIgnoreCase(needle)) return id;
        }
        for (String id : allIds) {
            String display = sultanate.getCityDisplayName(id);
            if (display != null && display.trim().equalsIgnoreCase(needle)) return id;
        }
        String prefixMatch = null;
        for (String id : allIds) {
            String display = sultanate.getCityDisplayName(id);
            if (display != null && display.trim().toLowerCase(Locale.ROOT).startsWith(needle)) {
                if (prefixMatch != null) return null; // ambiguous
                prefixMatch = id;
            }
        }
        return prefixMatch;
    }

    private List<String> getAllies(String cityId) {
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        if (cfg == null) return List.of();
        List<String> raw = cfg.getStringList("cities." + cityId + ".allies");
        List<String> valid = new ArrayList<>();
        for (String other : raw) {
            if (areAllies(cityId, other)) {
                valid.add(other);
            }
        }
        return valid;
    }

    private void addAllyPair(String cityA, String cityB) {
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        List<String> aList = new ArrayList<>(cfg.getStringList("cities." + cityA + ".allies"));
        List<String> bList = new ArrayList<>(cfg.getStringList("cities." + cityB + ".allies"));
        if (!aList.contains(cityB)) aList.add(cityB);
        if (!bList.contains(cityA)) bList.add(cityA);
        cfg.set("cities." + cityA + ".allies", aList);
        cfg.set("cities." + cityB + ".allies", bList);
        sultanate.saveCitiesConfig();
    }

    private void removeAllyPair(String cityA, String cityB) {
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        List<String> aList = new ArrayList<>(cfg.getStringList("cities." + cityA + ".allies"));
        List<String> bList = new ArrayList<>(cfg.getStringList("cities." + cityB + ".allies"));
        aList.remove(cityB);
        bList.remove(cityA);
        cfg.set("cities." + cityA + ".allies", aList);
        cfg.set("cities." + cityB + ".allies", bList);
        sultanate.saveCitiesConfig();
    }

    private QuestSpec ensureActiveQuest(String cityId) {
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        String basePath = "cities." + cityId + ".quest";
        if (cfg.isConfigurationSection(basePath)) {
            String matName = cfg.getString(basePath + ".material");
            int amount = cfg.getInt(basePath + ".amount", 0);
            int reward = cfg.getInt(basePath + ".reward", 0);
            String label = cfg.getString(basePath + ".label");
            Material mat = matName != null ? Material.matchMaterial(matName) : null;
            if (mat != null && amount > 0 && reward > 0 && label != null) {
                return new QuestSpec(mat, amount, reward, label);
            }
        }
        int idx = Math.floorMod(cfg.getInt(basePath + ".index", 0), CITY_QUESTS.size());
        QuestSpec spec = CITY_QUESTS.get(idx);
        saveQuestToConfig(cfg, cityId, idx, spec);
        sultanate.saveCitiesConfig();
        return spec;
    }

    private void saveQuestToConfig(YamlConfiguration cfg, String cityId, int index, QuestSpec spec) {
        String basePath = "cities." + cityId + ".quest";
        cfg.set(basePath + ".index", index);
        cfg.set(basePath + ".material", spec.material().name());
        cfg.set(basePath + ".amount", spec.amount());
        cfg.set(basePath + ".reward", spec.rewardEmeralds());
        cfg.set(basePath + ".label", spec.russianLabel());
    }

    private String getDistrictLabelForChunk(String cityId, Chunk chunk) {
        if (districts == null) return "Центр";
        String key = sultanate.getChunkKey(chunk);
        String dist = districts.getChunkDistrict(cityId, key);
        String label = districts.getDistrictDisplayName(dist);
        return (label != null && !label.isBlank()) ? label : "Центр";
    }

    private List<Player> getOnlineCitizens(String cityId) {
        List<Player> list = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (sultanate.isCityMember(cityId, p.getUniqueId())) {
                list.add(p);
            }
        }
        return list;
    }

    private void notifyCityMembers(String cityId, String message) {
        for (Player p : getOnlineCitizens(cityId)) {
            p.sendMessage(message);
        }
    }

    private UUID findMemberUuidByName(String cityId, String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null && sultanate.isCityMember(cityId, online.getUniqueId())) {
            return online.getUniqueId();
        }
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        ConfigurationSection roles = cfg.getConfigurationSection("cities." + cityId + ".roles");
        if (roles != null) {
            for (String key : roles.getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(key);
                    OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
                    if (op.getName() != null && op.getName().equalsIgnoreCase(name)) {
                        return uuid;
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return null;
    }

    private String findMayorName(String cityId) {
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        String ownerStr = cfg.getString("cities." + cityId + ".owner");
        if (ownerStr != null) {
            try {
                return resolvePlayerName(UUID.fromString(ownerStr), "Неизвестно");
            } catch (IllegalArgumentException ignored) {
            }
        }
        ConfigurationSection roles = cfg.getConfigurationSection("cities." + cityId + ".roles");
        if (roles != null) {
            for (String key : roles.getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(key);
                    if (sultanate.isCityOwner(cityId, uuid)) {
                        return resolvePlayerName(uuid, "Неизвестно");
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return "Неизвестно";
    }

    private String resolvePlayerName(UUID uuid, String fallback) {
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) return online.getName();
        OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
        return op.getName() != null ? op.getName() : fallback;
    }

    private String normalizeRole(String raw) {
        if (raw == null) return null;
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "deputy", "зам", "заместитель", "vizier", "визирь" -> "deputy";
            case "builder", "строитель" -> "builder";
            case "citizen", "житель", "гражданин" -> "citizen";
            default -> null;
        };
    }

    private String formatRoleRussian(String normalized) {
        return switch (normalized) {
            case "deputy" -> "Заместитель (deputy)";
            case "builder" -> "Строитель (builder)";
            default -> "Житель (citizen)";
        };
    }

    private int countMaterial(Inventory inv, Material mat) {
        int total = 0;
        for (ItemStack item : inv.getContents()) {
            if (item != null && item.getType() == mat) {
                total += item.getAmount();
            }
        }
        return total;
    }

    private void removeMaterial(Inventory inv, Material mat, int amount) {
        int remaining = amount;
        for (int i = 0; i < inv.getSize() && remaining > 0; i++) {
            ItemStack item = inv.getItem(i);
            if (item != null && item.getType() == mat) {
                int take = Math.min(remaining, item.getAmount());
                item.setAmount(item.getAmount() - take);
                if (item.getAmount() <= 0) {
                    inv.setItem(i, null);
                }
                remaining -= take;
            }
        }
    }

    private void giveEmeralds(Player player, int amount) {
        int remaining = amount;
        while (remaining > 0) {
            int stackSize = Math.min(64, remaining);
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(new ItemStack(Material.EMERALD, stackSize));
            for (ItemStack extra : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), extra);
            }
            remaining -= stackSize;
        }
    }

    private int parsePositiveInt(String raw) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private String joinArgs(String[] args, int startIndex) {
        if (startIndex >= args.length) return "";
        return String.join(" ", Arrays.copyOfRange(args, startIndex, args.length)).trim();
    }
}
