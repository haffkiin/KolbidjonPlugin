package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Villager;
import org.bukkit.entity.memory.MemoryKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Система паспортов, лояльности и миграции городских жителей:
 * - Выдача и проверка паспортов (ПКМ/Shift+ПКМ бумагой, /city passport [issue])
 * - Отслеживание лояльности (0..100): избиения, отсутствие работы/кровати, счастье города, подарки
 * - Безопасный переезд (дезертирство/миграция) в лучший город с поддержкой выгруженных чанков
 * - Хроника миграции и обзор города (/city migrants)
 */
public class CityMigrationModule implements Listener {

    public static final int DEFAULT_LOYALTY = 75;
    public static final int MIGRANT_ARRIVAL_LOYALTY = 55;
    public static final int NATURALIZED_MIN_LOYALTY = 70;
    public static final int ABUSE_LOYALTY_PENALTY = 18;
    public static final int GIFT_LOYALTY_BONUS = 12;
    public static final int HUNGER_LOYALTY_THRESHOLD = 30;
    public static final int HUNGER_LOYALTY_PENALTY = -6;
    public static final int AT_RISK_LOYALTY_THRESHOLD = 45;
    public static final int MAX_MIGRATION_LOG_ENTRIES = 10;

    public static final long GIFT_COOLDOWN_MS = 5 * 60_000L;
    public static final long ABUSE_CRY_COOLDOWN_MS = 15_000L;
    public static final long RECENT_ABUSE_WINDOW_MS = 15 * 60_000L;
    public static final long NO_DEST_WARN_COOLDOWN_MS = 10 * 60_000L;
    public static final int DEFAULT_MIN_CITY_VILLAGERS = 2;
    public static final int DEFAULT_CITY_COOLDOWN_MINUTES = 25;
    public static final int DEFAULT_VILLAGER_COOLDOWN_MINUTES = 60;
    public static final int DEFAULT_FLEE_LOYALTY_THRESHOLD = 25;
    public static final int DEFAULT_CYCLE_SECONDS = 150;

    public enum PassportStatus {
        CITIZEN("Гражданин", "§a"),
        MIGRANT("Мигрант", "§e"),
        ILLEGAL("Нелегал", "§c");

        private final String russianLabel;
        private final String colorCode;

        PassportStatus(String russianLabel, String colorCode) {
            this.russianLabel = russianLabel;
            this.colorCode = colorCode;
        }

        public String russianLabel() {
            return russianLabel;
        }

        public String colorCode() {
            return colorCode;
        }

        public String coloredLabel() {
            return colorCode + russianLabel;
        }

        public static PassportStatus fromString(String raw) {
            if (raw == null || raw.isBlank()) return CITIZEN;
            return switch (raw.trim().toUpperCase(Locale.ROOT)) {
                case "MIGRANT" -> MIGRANT;
                case "ILLEGAL" -> ILLEGAL;
                default -> CITIZEN;
            };
        }
    }

    public enum MigrationReason {
        NONE("нет", "нет причин"),
        ABUSE("избиения", "жителя бьют"),
        HUNGER("голод / нет еды", "житель голодает"),
        NO_WORK("нет работы", "нет профессии и станка"),
        NO_BED("нет кровати", "нет жилья и кровати"),
        LOW_HAPPINESS("низкое счастье города", "низкое счастье города");

        private final String russianShort;
        private final String russianDetail;

        MigrationReason(String russianShort, String russianDetail) {
            this.russianShort = russianShort;
            this.russianDetail = russianDetail;
        }

        public String russianShort() {
            return russianShort;
        }

        public String russianDetail() {
            return russianDetail;
        }

        public static MigrationReason fromString(String raw) {
            if (raw == null || raw.isBlank()) return NONE;
            return switch (raw.trim().toUpperCase(Locale.ROOT)) {
                case "ABUSE" -> ABUSE;
                case "HUNGER" -> HUNGER;
                case "NO_WORK" -> NO_WORK;
                case "NO_BED" -> NO_BED;
                case "LOW_HAPPINESS" -> LOW_HAPPINESS;
                default -> NONE;
            };
        }
    }

    public record LoyaltyCycleResult(
            int delta,
            int newLoyalty,
            int workDelta,
            int bedDelta,
            int happinessDelta,
            int goodConditionsDelta,
            int abusePenaltyDelta,
            int hungerDelta
    ) {}

    public record CityCandidate(
            String cityId,
            int happiness,
            int villagers,
            int villagerCap,
            int beds,
            boolean raidActive,
            int avgSatiety,
            int availableFood
    ) {
        public CityCandidate(String cityId, int happiness, int villagers, int villagerCap, int beds, boolean raidActive) {
            this(cityId, happiness, villagers, villagerCap, beds, raidActive, 85, 10);
        }
    }

    public record NaturalizationResult(
            boolean changed,
            PassportStatus status,
            String citizenship,
            int loyalty,
            String passportNo
    ) {}

    public record PendingMigrant(
            String name,
            String professionKey,
            int villagerLevel,
            int villagerXp,
            String originCity,
            String fromCity,
            MigrationReason reason,
            String passportNo,
            PassportStatus arrivalStatus,
            long migratedAt
    ) {
        public String serialize() {
            return cleanField(name, "Житель") + "|"
                    + cleanField(professionKey, "none") + "|"
                    + Math.max(1, villagerLevel) + "|"
                    + Math.max(0, villagerXp) + "|"
                    + cleanField(originCity, "") + "|"
                    + cleanField(fromCity, "") + "|"
                    + (reason != null ? reason.name() : MigrationReason.NONE.name()) + "|"
                    + cleanField(passportNo, "") + "|"
                    + (arrivalStatus != null ? arrivalStatus.name() : PassportStatus.MIGRANT.name()) + "|"
                    + Math.max(0L, migratedAt);
        }

        public static PendingMigrant deserialize(String raw) {
            if (raw == null || raw.isBlank()) return null;
            String[] p = raw.split("\\|", -1);
            if (p.length != 10) return null;
            try {
                String name = p[0].isBlank() ? "Житель" : p[0];
                String prof = p[1].isBlank() ? "none" : p[1];
                int lvl = Math.max(1, Integer.parseInt(p[2]));
                int xp = Math.max(0, Integer.parseInt(p[3]));
                String origin = p[4];
                String from = p[5];
                MigrationReason reason = MigrationReason.fromString(p[6]);
                String passNo = p[7];
                PassportStatus status = PassportStatus.fromString(p[8]);
                long ts = Long.parseLong(p[9]);
                return new PendingMigrant(name, prof, lvl, xp, origin, from, reason, passNo, status, ts);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }

        private static String cleanField(String val, String fallback) {
            if (val == null || val.isBlank()) return fallback;
            return val.replace('|', ' ').replace('\n', ' ').replace('\r', ' ').trim();
        }
    }

    public record CityMigrationSummary(
            int citizens,
            int migrants,
            int illegals,
            int atRisk,
            int pendingArrivals
    ) {}

    private final KolbidjonPlugin plugin;
    private final SultanateModule sultanate;
    private final CityDistrictModule districts;
    private final Random random = new Random();

    // Passport PDC keys
    private final NamespacedKey passportNoKey;
    private final NamespacedKey originCityKey;
    private final NamespacedKey citizenshipKey;
    private final NamespacedKey statusKey;
    private final NamespacedKey loyaltyKey;
    private final NamespacedKey abuseStrikesKey;
    private final NamespacedKey lastAbuseAtKey;
    private final NamespacedKey unemployedTicksKey;
    private final NamespacedKey homelessTicksKey;
    private final NamespacedKey migratedFromKey;
    private final NamespacedKey migrationReasonKey;
    private final NamespacedKey lastMigratedAtKey;
    private final NamespacedKey lastGiftAtKey;

    // Cross-module PDC keys (read/cleared consistently with SultanateModule & VillagerWorkModule)
    private final NamespacedKey npcCityKey;
    private final NamespacedKey npcJobKey;
    private final NamespacedKey npcNameKey;
    private final NamespacedKey homeBedKey;
    private final NamespacedKey workStationKey;
    private final NamespacedKey workChestKey;
    private final NamespacedKey legacyWorkChestKey;
    private final NamespacedKey farmBoundsKey;
    private final NamespacedKey legacyFarmBoxKey;
    private final NamespacedKey workRadiusKey;

    private final Map<UUID, Long> lastAbuseCryAt = new HashMap<>();
    private final Map<String, Long> lastNoDestWarnAt = new HashMap<>();

    private BukkitTask migrationCycleTask;
    private BukkitTask pendingDeliveryTask;
    private boolean passportSeqSaveScheduled = false;

    public CityMigrationModule(KolbidjonPlugin plugin, SultanateModule sultanate, CityDistrictModule districts) {
        this.plugin = plugin;
        this.sultanate = sultanate;
        this.districts = districts;

        this.passportNoKey = new NamespacedKey(plugin, "passport_no");
        this.originCityKey = new NamespacedKey(plugin, "origin_city");
        this.citizenshipKey = new NamespacedKey(plugin, "citizenship");
        this.statusKey = new NamespacedKey(plugin, "status");
        this.loyaltyKey = new NamespacedKey(plugin, "loyalty");
        this.abuseStrikesKey = new NamespacedKey(plugin, "abuse_strikes");
        this.lastAbuseAtKey = new NamespacedKey(plugin, "last_abuse_at");
        this.unemployedTicksKey = new NamespacedKey(plugin, "unemployed_ticks");
        this.homelessTicksKey = new NamespacedKey(plugin, "homeless_ticks");
        this.migratedFromKey = new NamespacedKey(plugin, "migrated_from");
        this.migrationReasonKey = new NamespacedKey(plugin, "migration_reason");
        this.lastMigratedAtKey = new NamespacedKey(plugin, "last_migrated_at");
        this.lastGiftAtKey = new NamespacedKey(plugin, "last_gift_at");

        this.npcCityKey = new NamespacedKey(plugin, "sultanate_npc_city");
        this.npcJobKey = new NamespacedKey(plugin, "sultanate_npc_job");
        this.npcNameKey = new NamespacedKey(plugin, "sultanate_npc_name");
        this.homeBedKey = new NamespacedKey(plugin, "villager_home_bed");
        this.workStationKey = new NamespacedKey(plugin, "villager_workstation");
        this.workChestKey = new NamespacedKey(plugin, "villager_work_chest");
        this.legacyWorkChestKey = new NamespacedKey(plugin, "villager_chest");
        this.farmBoundsKey = new NamespacedKey(plugin, "villager_farm_bounds");
        this.legacyFarmBoxKey = new NamespacedKey(plugin, "villager_farm_box");
        this.workRadiusKey = new NamespacedKey(plugin, "villager_work_radius");
    }

    public void start() {
        stop();
        int cycleSeconds = Math.max(30, Math.min(600,
                plugin.getConfig().getInt("sultanate.migration.cycle-seconds", DEFAULT_CYCLE_SECONDS)));
        long cycleTicks = cycleSeconds * 20L;
        this.migrationCycleTask = Bukkit.getScheduler().runTaskTimer(plugin, this::runMigrationCycle, 600L, cycleTicks);
        this.pendingDeliveryTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickPendingMigrantDeliveries, 200L, 400L);
    }

    public void stop() {
        if (migrationCycleTask != null) {
            migrationCycleTask.cancel();
            migrationCycleTask = null;
        }
        if (pendingDeliveryTask != null) {
            pendingDeliveryTask.cancel();
            pendingDeliveryTask = null;
        }
        if (passportSeqSaveScheduled) {
            passportSeqSaveScheduled = false;
            sultanate.saveCitiesConfig();
        }
        lastAbuseCryAt.clear();
        lastNoDestWarnAt.clear();
    }

    // ==================== Pure Static Logic (TDD-Tested) ====================

    public static int clampLoyalty(int value) {
        return Math.max(0, Math.min(100, value));
    }

    public static int applyAbuseDamage(int currentLoyalty) {
        return clampLoyalty(currentLoyalty - ABUSE_LOYALTY_PENALTY);
    }

    public static int applyGiftBonus(int currentLoyalty) {
        return clampLoyalty(currentLoyalty + GIFT_LOYALTY_BONUS);
    }

    public static boolean isGiftMaterial(Material mat) {
        return isGiftMaterial(mat, false);
    }

    public static boolean isGiftMaterial(Material mat, boolean isCustomItem) {
        if (isCustomItem) return false;
        return mat == Material.BREAD
                || mat == Material.GOLDEN_CARROT
                || mat == Material.COOKED_BEEF
                || mat == Material.EMERALD;
    }

    public static boolean isPassportPaper(Material mat, boolean isCustomItem) {
        return mat == Material.PAPER && !isCustomItem;
    }

    public static boolean isMigrationEligibleData(boolean valid, boolean dead, boolean specialNpc,
                                                  boolean siliconWorker, boolean isJanissary) {
        return valid && !dead && !specialNpc && !siliconWorker && !isJanissary;
    }

    public static boolean isCooldownReady(long nowMs, long lastEventMs, int cooldownMinutes) {
        if (lastEventMs <= 0L) return true;
        long cooldownMs = Math.max(1, cooldownMinutes) * 60_000L;
        return (nowMs - lastEventMs) >= cooldownMs;
    }

    public static String buildCityPassportPrefix(String cityName, String cityId) {
        String ascii = extractAsciiCityLetters(cityName);
        if (ascii.length() < 3) {
            String fallback = extractAsciiCityLetters(cityId);
            ascii = (ascii + fallback);
        }
        if (ascii.isEmpty()) {
            return "CTY";
        }
        // Prefer first letter + following consonants (e.g. SERBIYA -> SRB, SEVERNYY -> SVR, FEDERACIYA -> FDR)
        StringBuilder prefix = new StringBuilder(3);
        prefix.append(ascii.charAt(0));
        for (int i = 1; i < ascii.length() && prefix.length() < 3; i++) {
            char c = ascii.charAt(i);
            if (!isAsciiVowel(c)) {
                prefix.append(c);
            }
        }
        if (prefix.length() < 3) {
            prefix.setLength(0);
            for (int i = 0; i < ascii.length() && prefix.length() < 3; i++) {
                prefix.append(ascii.charAt(i));
            }
        }
        while (prefix.length() < 3) {
            prefix.append('X');
        }
        return prefix.toString();
    }

    private static String extractAsciiCityLetters(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String stripped = raw.replaceAll("§[0-9a-fk-orA-FK-OR]", "").trim();
        if (stripped.isEmpty()) return "";
        // Prefer first word when it has at least 3 letters; otherwise combine words
        String[] words = stripped.split("[\\s\\-_]+");
        String firstWord = words.length > 0 ? transliterateLetters(words[0]) : "";
        if (firstWord.length() >= 3) {
            return firstWord;
        }
        return transliterateLetters(stripped);
    }

    private static String transliterateLetters(String input) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            char ch = Character.toUpperCase(input.charAt(i));
            if (ch >= 'A' && ch <= 'Z') {
                sb.append(ch);
                continue;
            }
            String mapped = switch (ch) {
                case 'А' -> "A";
                case 'Б' -> "B";
                case 'В' -> "V";
                case 'Г' -> "G";
                case 'Д' -> "D";
                case 'Е', 'Ё', 'Э' -> "E";
                case 'Ж' -> "ZH";
                case 'З' -> "Z";
                case 'И' -> "I";
                case 'Й', 'Ы' -> "Y";
                case 'К' -> "K";
                case 'Л' -> "L";
                case 'М' -> "M";
                case 'Н' -> "N";
                case 'О' -> "O";
                case 'П' -> "P";
                case 'Р' -> "R";
                case 'С' -> "S";
                case 'Т' -> "T";
                case 'У' -> "U";
                case 'Ф' -> "F";
                case 'Х' -> "H";
                case 'Ц' -> "C";
                case 'Ч' -> "CH";
                case 'Ш', 'Щ' -> "SH";
                case 'Ю' -> "YU";
                case 'Я' -> "YA";
                default -> "";
            };
            sb.append(mapped);
        }
        return sb.toString();
    }

    private static boolean isAsciiVowel(char c) {
        return c == 'A' || c == 'E' || c == 'I' || c == 'O' || c == 'U' || c == 'Y';
    }

    public static String formatPassportNumber(String cityName, String cityId, int sequence) {
        String prefix = buildCityPassportPrefix(cityName, cityId);
        int seq = Math.max(1, sequence);
        return prefix + "-" + String.format(Locale.ROOT, "%04d", seq);
    }

    public static LoyaltyCycleResult calculateCycleLoyalty(int currentLoyalty,
                                                           boolean hasWork,
                                                           boolean hasBed,
                                                           int cityHappiness,
                                                           int recentAbuseStrikes) {
        return calculateCycleLoyalty(currentLoyalty, hasWork, hasBed, cityHappiness, recentAbuseStrikes, 85);
    }

    public static LoyaltyCycleResult calculateCycleLoyalty(int currentLoyalty,
                                                           boolean hasWork,
                                                           boolean hasBed,
                                                           int cityHappiness,
                                                           int recentAbuseStrikes,
                                                           int satiety) {
        int workDelta = hasWork ? 0 : -4;
        int bedDelta = hasBed ? 0 : -5;
        int hungerDelta = satiety < HUNGER_LOYALTY_THRESHOLD ? HUNGER_LOYALTY_PENALTY : 0;
        int happinessDelta;
        if (cityHappiness < 45) {
            happinessDelta = -6;
        } else if (cityHappiness <= 54) {
            happinessDelta = -3;
        } else if (cityHappiness >= 85) {
            happinessDelta = 10;
        } else if (cityHappiness >= 75) {
            happinessDelta = 6;
        } else {
            happinessDelta = 0;
        }
        int goodConditionsDelta = (hasWork && hasBed && recentAbuseStrikes <= 0 && satiety >= HUNGER_LOYALTY_THRESHOLD) ? 5 : 0;
        int abusePenaltyDelta = recentAbuseStrikes >= 2 ? -3 : 0;
        int delta = workDelta + bedDelta + happinessDelta + goodConditionsDelta + abusePenaltyDelta + hungerDelta;
        int newLoyalty = clampLoyalty(currentLoyalty + delta);
        return new LoyaltyCycleResult(delta, newLoyalty, workDelta, bedDelta, happinessDelta,
                goodConditionsDelta, abusePenaltyDelta, hungerDelta);
    }

    public static MigrationReason selectPrimaryDefectionReason(int recentAbuseStrikes,
                                                               boolean hasWork,
                                                               boolean hasBed,
                                                               int cityHappiness,
                                                               int unemployedTicks,
                                                               int homelessTicks) {
        return selectPrimaryDefectionReason(recentAbuseStrikes, hasWork, hasBed, cityHappiness,
                unemployedTicks, homelessTicks, 85);
    }

    public static MigrationReason selectPrimaryDefectionReason(int recentAbuseStrikes,
                                                               boolean hasWork,
                                                               boolean hasBed,
                                                               int cityHappiness,
                                                               int unemployedTicks,
                                                               int homelessTicks,
                                                               int satiety) {
        if (recentAbuseStrikes > 0) {
            return MigrationReason.ABUSE;
        }
        if (satiety < HUNGER_LOYALTY_THRESHOLD) {
            return MigrationReason.HUNGER;
        }
        if (!hasWork && !hasBed) {
            return unemployedTicks > homelessTicks ? MigrationReason.NO_WORK : MigrationReason.NO_BED;
        }
        if (!hasBed) {
            return MigrationReason.NO_BED;
        }
        if (!hasWork) {
            return MigrationReason.NO_WORK;
        }
        if (cityHappiness < 55) {
            return MigrationReason.LOW_HAPPINESS;
        }
        return MigrationReason.NONE;
    }

    public static boolean canVillagerDefect(boolean migrationEnabled,
                                            boolean isAdult,
                                            int cityVillagers,
                                            int minCityVillagers,
                                            long nowMs,
                                            long cityLastEmigrationAt,
                                            int cityCooldownMinutes,
                                            long villagerLastMigratedAt,
                                            int villagerCooldownMinutes,
                                            int loyalty,
                                            int fleeThreshold,
                                            MigrationReason reason) {
        if (!migrationEnabled || !isAdult) return false;
        if (cityVillagers <= Math.max(0, minCityVillagers)) return false;
        if (!isCooldownReady(nowMs, cityLastEmigrationAt, cityCooldownMinutes)) return false;
        if (!isCooldownReady(nowMs, villagerLastMigratedAt, villagerCooldownMinutes)) return false;
        if (loyalty > fleeThreshold) return false;
        return reason != null && reason != MigrationReason.NONE;
    }

    public static CityCandidate selectBestDestinationCity(String sourceCityId,
                                                          int sourceHappiness,
                                                          MigrationReason reason,
                                                          Collection<CityCandidate> candidates) {
        if (candidates == null || candidates.isEmpty()) return null;
        CityCandidate best = null;
        int bestScore = Integer.MIN_VALUE;
        for (CityCandidate cand : candidates) {
            if (cand == null || cand.cityId() == null || cand.cityId().equals(sourceCityId)) continue;
            if (cand.raidActive()) continue;
            boolean wellFed = cand.avgSatiety() >= 60 || cand.availableFood() >= Math.max(1, cand.villagers());
            if (reason == MigrationReason.HUNGER && !wellFed) continue;
            boolean happinessOk = cand.happiness() >= sourceHappiness + 10
                    || (reason == MigrationReason.ABUSE && cand.happiness() >= 55)
                    || (reason == MigrationReason.HUNGER && cand.avgSatiety() >= 65 && cand.happiness() >= 50);
            if (!happinessOk) continue;
            boolean hasRoom = cand.villagers() < cand.villagerCap() || cand.beds() > cand.villagers();
            if (!hasRoom) continue;

            int foodScore;
            if (cand.avgSatiety() >= 75 && cand.availableFood() >= Math.max(1, cand.villagers())) {
                foodScore = 20;
            } else if (cand.avgSatiety() >= 65) {
                foodScore = 10;
            } else if (cand.avgSatiety() < 35) {
                foodScore = -25;
            } else {
                foodScore = 0;
            }

            int score = cand.happiness() * 3
                    + (cand.villagers() < cand.villagerCap() ? 30 : 0)
                    + Math.min(20, Math.max(0, cand.beds() - cand.villagers()) * 4)
                    + foodScore;
            if (best == null || score > bestScore
                    || (score == bestScore && cand.cityId().compareTo(best.cityId()) < 0)) {
                best = cand;
                bestScore = score;
            }
        }
        return best;
    }

    public static PassportStatus determineArrivalStatus(int destVillagers, int destVillagerCap) {
        return destVillagers >= destVillagerCap ? PassportStatus.ILLEGAL : PassportStatus.MIGRANT;
    }

    public static NaturalizationResult applyNaturalization(PassportStatus currentStatus,
                                                           String currentCityId,
                                                           String targetCityId,
                                                           int currentLoyalty,
                                                           String freshPassportNo) {
        if (targetCityId == null || targetCityId.isBlank()) {
            return new NaturalizationResult(false, currentStatus, currentCityId, currentLoyalty, freshPassportNo);
        }
        if (currentStatus == PassportStatus.CITIZEN && targetCityId.equals(currentCityId)) {
            return new NaturalizationResult(false, PassportStatus.CITIZEN, currentCityId, currentLoyalty, freshPassportNo);
        }
        int nextLoyalty = clampLoyalty(Math.max(NATURALIZED_MIN_LOYALTY, currentLoyalty));
        return new NaturalizationResult(true, PassportStatus.CITIZEN, targetCityId, nextLoyalty, freshPassportNo);
    }

    public static List<String> appendCappedLog(List<String> existing, String entry, int maxEntries) {
        List<String> next = new ArrayList<>();
        if (existing != null) {
            next.addAll(existing);
        }
        if (entry != null && !entry.isBlank()) {
            next.add(entry);
        }
        int cap = Math.max(1, maxEntries);
        while (next.size() > cap) {
            next.remove(0);
        }
        return next;
    }

    public static String formatLoyaltyBar(int loyalty) {
        int clamped = clampLoyalty(loyalty);
        int filled = (int) Math.round(clamped / 10.0);
        String color = clamped >= 70 ? "§a" : (clamped >= 45 ? "§e" : "§c");
        StringBuilder bar = new StringBuilder("§8[");
        bar.append(color);
        for (int i = 0; i < filled; i++) bar.append('█');
        bar.append("§7");
        for (int i = filled; i < 10; i++) bar.append('░');
        bar.append("§8]");
        return bar.toString();
    }

    // ==================== Config Settings ====================

    public boolean isMigrationEnabled() {
        return plugin.getConfig().getBoolean("sultanate.migration.enabled", true);
    }

    public int getMinCityVillagers() {
        return Math.max(0, plugin.getConfig().getInt("sultanate.migration.min-city-villagers", DEFAULT_MIN_CITY_VILLAGERS));
    }

    public int getCityCooldownMinutes() {
        return Math.max(1, plugin.getConfig().getInt("sultanate.migration.city-cooldown-minutes", DEFAULT_CITY_COOLDOWN_MINUTES));
    }

    public int getVillagerCooldownMinutes() {
        return Math.max(1, plugin.getConfig().getInt("sultanate.migration.villager-cooldown-minutes", DEFAULT_VILLAGER_COOLDOWN_MINUTES));
    }

    public int getFleeLoyaltyThreshold() {
        return clampLoyalty(plugin.getConfig().getInt("sultanate.migration.flee-loyalty-threshold", DEFAULT_FLEE_LOYALTY_THRESHOLD));
    }

    // ==================== Eligibility & Passport Backfill ====================

    public boolean isMigrationEligible(Villager v) {
        if (v == null) return false;
        boolean special = sultanate.isSpecialNpc(v);
        boolean silicon = plugin.getSiliconValleyModule() != null && plugin.getSiliconValleyModule().isSiliconWorker(v);
        boolean janissary = "JANISSARY".equalsIgnoreCase(
                v.getPersistentDataContainer().get(npcJobKey, PersistentDataType.STRING));
        return isMigrationEligibleData(v.isValid(), v.isDead(), special, silicon, janissary);
    }

    public String resolveVillagerCity(Villager v) {
        if (v == null) return null;
        PersistentDataContainer pdc = v.getPersistentDataContainer();
        String city = pdc.get(npcCityKey, PersistentDataType.STRING);
        if (city != null && sultanate.hasCity(city)) return city;
        String citizenship = pdc.get(citizenshipKey, PersistentDataType.STRING);
        if (citizenship != null && sultanate.hasCity(citizenship)) return citizenship;
        String byChunk = sultanate.findCityAtChunk(v.getLocation());
        if (byChunk != null) return byChunk;
        return sultanate.findCityNear(v.getLocation());
    }

    public void ensurePassport(Villager v, String cityId) {
        if (v == null || cityId == null || !sultanate.hasCity(cityId) || !isMigrationEligible(v)) return;
        PersistentDataContainer pdc = v.getPersistentDataContainer();
        String existingCity = pdc.get(npcCityKey, PersistentDataType.STRING);
        if (existingCity != null && !existingCity.equals(cityId) && sultanate.hasCity(existingCity)) {
            cityId = existingCity;
        } else if (existingCity == null) {
            sultanate.ensureCitizenIdentity(v, cityId);
        }

        if (!pdc.has(passportNoKey, PersistentDataType.STRING)) {
            pdc.set(passportNoKey, PersistentDataType.STRING, allocateNextPassportNumber(cityId, false));
        }
        if (!pdc.has(originCityKey, PersistentDataType.STRING)) {
            pdc.set(originCityKey, PersistentDataType.STRING, cityId);
        }
        if (!pdc.has(citizenshipKey, PersistentDataType.STRING)) {
            pdc.set(citizenshipKey, PersistentDataType.STRING, cityId);
        } else {
            // Keep citizenship synchronized with sultanate_npc_city
            String currentNpcCity = pdc.get(npcCityKey, PersistentDataType.STRING);
            if (currentNpcCity != null && !currentNpcCity.equals(pdc.get(citizenshipKey, PersistentDataType.STRING))) {
                pdc.set(citizenshipKey, PersistentDataType.STRING, currentNpcCity);
            }
        }
        if (!pdc.has(statusKey, PersistentDataType.STRING)) {
            pdc.set(statusKey, PersistentDataType.STRING, PassportStatus.CITIZEN.name());
        }
        if (!pdc.has(loyaltyKey, PersistentDataType.INTEGER)) {
            pdc.set(loyaltyKey, PersistentDataType.INTEGER, DEFAULT_LOYALTY);
        }
        if (!pdc.has(abuseStrikesKey, PersistentDataType.INTEGER)) {
            pdc.set(abuseStrikesKey, PersistentDataType.INTEGER, 0);
        }
        if (!pdc.has(unemployedTicksKey, PersistentDataType.INTEGER)) {
            pdc.set(unemployedTicksKey, PersistentDataType.INTEGER, 0);
        }
        if (!pdc.has(homelessTicksKey, PersistentDataType.INTEGER)) {
            pdc.set(homelessTicksKey, PersistentDataType.INTEGER, 0);
        }
    }

    private String allocateNextPassportNumber(String cityId, boolean saveImmediately) {
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        int nextSeq = cfg.getInt("cities." + cityId + ".passport_seq", 0) + 1;
        cfg.set("cities." + cityId + ".passport_seq", nextSeq);
        if (saveImmediately) {
            passportSeqSaveScheduled = false;
            sultanate.saveCitiesConfig();
        } else {
            schedulePassportConfigSave();
        }
        return formatPassportNumber(sultanate.getCityDisplayName(cityId), cityId, nextSeq);
    }

    private void schedulePassportConfigSave() {
        if (passportSeqSaveScheduled || !plugin.isEnabled()) return;
        passportSeqSaveScheduled = true;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!passportSeqSaveScheduled) return;
            passportSeqSaveScheduled = false;
            sultanate.saveCitiesConfig();
        }, 100L);
    }

    private boolean isCustomItem(ItemStack item) {
        if (item == null || !item.hasItemMeta() || item.getItemMeta() == null) return false;
        var meta = item.getItemMeta();
        return !meta.getPersistentDataContainer().isEmpty() || meta.hasCustomModelData();
    }

    public int getLoyalty(Villager v) {
        if (v == null) return DEFAULT_LOYALTY;
        return clampLoyalty(v.getPersistentDataContainer().getOrDefault(loyaltyKey, PersistentDataType.INTEGER, DEFAULT_LOYALTY));
    }

    public PassportStatus getStatus(Villager v) {
        if (v == null) return PassportStatus.CITIZEN;
        return PassportStatus.fromString(v.getPersistentDataContainer().get(statusKey, PersistentDataType.STRING));
    }

    public CityMigrationSummary getCityMigrationSummary(String cityId) {
        if (cityId == null || !sultanate.hasCity(cityId)) {
            return new CityMigrationSummary(0, 0, 0, 0, 0);
        }
        int citizens = 0, migrants = 0, illegals = 0, atRisk = 0;
        for (Villager v : collectLoadedCityVillagers(cityId)) {
            ensurePassport(v, cityId);
            PassportStatus st = getStatus(v);
            switch (st) {
                case CITIZEN -> citizens++;
                case MIGRANT -> migrants++;
                case ILLEGAL -> illegals++;
            }
            if (getLoyalty(v) < AT_RISK_LOYALTY_THRESHOLD) {
                atRisk++;
            }
        }
        int pending = plugin.getConfig().getStringList("cities." + cityId + ".pending_migrants").size();
        return new CityMigrationSummary(citizens, migrants, illegals, atRisk, pending);
    }

    // ==================== Event Listeners ====================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVillagerAbuse(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Villager v)) return;
        if (event.getFinalDamage() <= 0.0) return;

        Player attacker = null;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player shooter) {
            attacker = shooter;
        }
        if (attacker == null) return;
        if (!isMigrationEligible(v)) return;

        String cityId = resolveVillagerCity(v);
        if (cityId == null) return;
        ensurePassport(v, cityId);

        PersistentDataContainer pdc = v.getPersistentDataContainer();
        int oldLoyalty = getLoyalty(v);
        int newLoyalty = applyAbuseDamage(oldLoyalty);
        int strikes = pdc.getOrDefault(abuseStrikesKey, PersistentDataType.INTEGER, 0) + 1;
        long now = System.currentTimeMillis();

        pdc.set(loyaltyKey, PersistentDataType.INTEGER, newLoyalty);
        pdc.set(abuseStrikesKey, PersistentDataType.INTEGER, strikes);
        pdc.set(lastAbuseAtKey, PersistentDataType.LONG, now);

        Location fx = v.getLocation().add(0, 1.4, 0);
        v.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, fx, 8, 0.35, 0.35, 0.35, 0.02);
        v.getWorld().playSound(v.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0f, 0.9f);

        long lastCry = lastAbuseCryAt.getOrDefault(v.getUniqueId(), 0L);
        if (now - lastCry >= ABUSE_CRY_COOLDOWN_MS) {
            lastAbuseCryAt.put(v.getUniqueId(), now);
            String vName = getVillagerDisplayName(v);
            String cry = newLoyalty <= getFleeLoyaltyThreshold()
                    ? "§c[" + vName + "] §f«Всё, с меня хватит! Меня тут бьют — я ухожу в другой город!» §7(Лояльность: §c" + newLoyalty + "%§7)"
                    : "§c[" + vName + "] §f«Хватит меня бить! Я уйду в другой город!» §7(Лояльность: §e" + newLoyalty + "%§7)";
            for (Player near : v.getWorld().getPlayers()) {
                if (near.getLocation().distanceSquared(v.getLocation()) <= 16.0 * 16.0) {
                    near.sendMessage(cry);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onVillagerInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof Villager v)) return;
        if (!isMigrationEligible(v)) return;

        Player player = event.getPlayer();
        ItemStack inHand = player.getInventory().getItemInMainHand();
        Material handType = inHand != null ? inHand.getType() : Material.AIR;

        boolean customItem = isCustomItem(inHand);
        boolean holdingPaper = isPassportPaper(handType, customItem);
        boolean validFood = SultanateModule.isVillagerEdibleFood(handType, customItem);
        boolean holdingGift = player.isSneaking() && (isGiftMaterial(handType, customItem) || validFood);
        if (!holdingPaper && !holdingGift) return;

        String cityId = resolveVillagerCity(v);
        if (cityId == null) return;
        ensurePassport(v, cityId);

        // Always cancel vanilla trading UI for paper inspection/naturalization and Shift+gift/feed
        event.setCancelled(true);

        if (holdingPaper) {
            if (player.isSneaking()) {
                tryNaturalize(player, v, true);
            } else {
                sendPassportCard(player, v);
            }
            return;
        }

        handleGiftInteraction(player, v, inHand, validFood);
    }

    private void handleGiftInteraction(Player player, Villager v, ItemStack inHand, boolean validFood) {
        PersistentDataContainer pdc = v.getPersistentDataContainer();
        long now = System.currentTimeMillis();
        long lastGift = pdc.getOrDefault(lastGiftAtKey, PersistentDataType.LONG, 0L);
        boolean giftCooldownReady = lastGift <= 0L || (now - lastGift) >= GIFT_COOLDOWN_MS;
        int oldSatiety = sultanate.getVillagerSatiety(v);
        boolean needsFood = validFood && oldSatiety < 85;

        if (!giftCooldownReady && !needsFood) {
            long remSec = Math.max(1L, (GIFT_COOLDOWN_MS - (now - lastGift) + 999L) / 1000L);
            String statePrefix = validFood ? "сыт (§a" + oldSatiety + "%§f) и " : "";
            player.sendMessage("§e[Паспорт] §f" + getVillagerDisplayName(v)
                    + " " + statePrefix + "недавно уже принимал подарок. Подождите §e"
                    + formatSecondsRu(remSec) + "§f.");
            return;
        }

        int newSatiety = oldSatiety;
        if (validFood) {
            newSatiety = sultanate.feedVillager(v, inHand.getType());
        }

        int oldLoyalty = getLoyalty(v);
        int newLoyalty = oldLoyalty;
        if (giftCooldownReady) {
            newLoyalty = applyGiftBonus(oldLoyalty);
            pdc.set(loyaltyKey, PersistentDataType.INTEGER, newLoyalty);
            pdc.set(lastGiftAtKey, PersistentDataType.LONG, now);

            int strikes = pdc.getOrDefault(abuseStrikesKey, PersistentDataType.INTEGER, 0);
            if (strikes > 0) {
                pdc.set(abuseStrikesKey, PersistentDataType.INTEGER, strikes - 1);
            }
        }

        if (player.getGameMode() != GameMode.CREATIVE) {
            inHand.setAmount(Math.max(0, inHand.getAmount() - 1));
        }

        Location fx = v.getLocation().add(0, 1.5, 0);
        v.getWorld().spawnParticle(Particle.HEART, fx, 8, 0.35, 0.35, 0.35, 0.02);
        player.playSound(v.getLocation(), Sound.ENTITY_VILLAGER_YES, 1.0f, 1.15f);
        String satietyPart = validFood ? " §8| §7Сытость: §a" + newSatiety + "%" : "";
        String loyaltyPart = giftCooldownReady
                ? formatLoyaltyBar(newLoyalty) + " §a" + newLoyalty + "% §7(+" + (newLoyalty - oldLoyalty) + ")"
                : "§7Лояльность: §f" + newLoyalty + "%";
        player.sendMessage("§a[" + getVillagerDisplayName(v) + "] §f«Спасибо за угощение!» "
                + loyaltyPart + satietyPart);
    }

    // ==================== Commands (/city passport & /city migrants) ====================

    public boolean handlePassportCommand(Player player, String[] args) {
        String sub = extractSubArg(args, "passport", "паспорт");
        boolean issue = sub.equalsIgnoreCase("issue")
                || sub.equalsIgnoreCase("выдать")
                || sub.equalsIgnoreCase("оформить")
                || sub.equalsIgnoreCase("натурализация");

        Villager target = findNearestCityVillager(player, 8.0, issue);
        if (target == null) {
            if (issue) {
                player.sendMessage("§e[Паспорт] §fРядом (в радиусе 8 блоков) нет мигрантов или нелегалов для выдачи паспорта.");
            } else {
                player.sendMessage("§e[Паспорт] §fРядом (в радиусе 8 блоков) нет городского жителя. Подойдите ближе или нажмите §fПКМ бумагой §fпо жителю.");
            }
            return true;
        }

        String cityId = resolveVillagerCity(target);
        if (cityId != null) {
            ensurePassport(target, cityId);
        }

        if (issue) {
            tryNaturalize(player, target, false);
        } else {
            sendPassportCard(player, target);
        }
        return true;
    }

    public boolean handleMigrantsCommand(Player player, String[] args) {
        String cityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (cityId == null) {
            cityId = sultanate.findCityAtChunk(player.getLocation());
        }
        if (cityId == null) {
            player.sendMessage("§c[Миграция] §fВы не состоите в городе и не находитесь на территории города.");
            return true;
        }

        List<Villager> villagers = collectLoadedCityVillagers(cityId);
        int citizens = 0, migrants = 0, illegals = 0;
        List<Villager> atRisk = new ArrayList<>();
        for (Villager v : villagers) {
            ensurePassport(v, cityId);
            PassportStatus st = getStatus(v);
            switch (st) {
                case CITIZEN -> citizens++;
                case MIGRANT -> migrants++;
                case ILLEGAL -> illegals++;
            }
            if (getLoyalty(v) < AT_RISK_LOYALTY_THRESHOLD) {
                atRisk.add(v);
            }
        }
        atRisk.sort(Comparator.comparingInt(this::getLoyalty));

        int happiness = getCityHappinessSafe(cityId);
        String cityColor = sultanate.getCityColor(cityId);
        String cityName = sultanate.getCityDisplayName(cityId);
        List<String> pending = plugin.getConfig().getStringList("cities." + cityId + ".pending_migrants");
        List<String> log = plugin.getConfig().getStringList("cities." + cityId + ".migration_log");

        player.sendMessage("§8§m----------------------------------------");
        player.sendMessage(cityColor + "§l[Паспорта и Миграция] §f" + cityName + " §7• Счастье: §e" + happiness + "%");
        player.sendMessage("§7Статус системы: " + (isMigrationEnabled() ? "§aактивна" : "§cвыключена")
                + " §8| §7Порог побега: §c≤" + getFleeLoyaltyThreshold() + "% §8| §7Защита малых городов: §f≤" + getMinCityVillagers() + " жит.");
        player.sendMessage("§aГраждан: §f" + citizens
                + " §8| §eМигрантов: §f" + migrants
                + " §8| §cНелегалов: §f" + illegals
                + (pending.isEmpty() ? "" : " §8| §bВ пути: §f" + pending.size()));

        if (atRisk.isEmpty()) {
            player.sendMessage("§a✔ В зоне риска (лояльность <" + AT_RISK_LOYALTY_THRESHOLD + "%) жителей сейчас нет.");
        } else {
            player.sendMessage("§c⚠ В зоне риска (§f" + atRisk.size() + "§c):");
            int limit = Math.min(8, atRisk.size());
            for (int i = 0; i < limit; i++) {
                Villager v = atRisk.get(i);
                int loy = getLoyalty(v);
                String reasons = formatActiveNegativeReasons(v, happiness);
                player.sendMessage("  §c• §e" + getVillagerDisplayName(v) + " §7(" + getStatus(v).coloredLabel() + "§7) — "
                        + formatLoyaltyBar(loy) + " §c" + loy + "% §7[" + reasons + "]");
            }
            if (atRisk.size() > limit) {
                player.sendMessage("  §8... и ещё " + (atRisk.size() - limit) + " жит.");
            }
        }

        if (log.isEmpty()) {
            player.sendMessage("§7Хроника миграции: §8пока пусто.");
        } else {
            player.sendMessage("§6Хроника миграции (последние 5):");
            int start = Math.max(0, log.size() - 5);
            for (int i = log.size() - 1; i >= start; i--) {
                player.sendMessage("  §7• " + log.get(i));
            }
        }
        player.sendMessage("§7Подсказка: §fПКМ бумагой §7— паспорт, §fShift+ПКМ бумагой §7— выдать гражданство, §fShift+ПКМ едой/изумрудом §7— задобрить (+12).");
        player.sendMessage("§8§m----------------------------------------");
        return true;
    }

    // ==================== Passport Card & Naturalization ====================

    public void sendPassportCard(Player player, Villager v) {
        String cityId = resolveVillagerCity(v);
        if (cityId == null) {
            player.sendMessage("§c[Паспорт] §fЭтот житель не приписан ни к одному городу.");
            return;
        }
        ensurePassport(v, cityId);
        PersistentDataContainer pdc = v.getPersistentDataContainer();

        String passportNo = pdc.getOrDefault(passportNoKey, PersistentDataType.STRING, "CTY-0001");
        String citizenship = pdc.getOrDefault(citizenshipKey, PersistentDataType.STRING, cityId);
        String origin = pdc.getOrDefault(originCityKey, PersistentDataType.STRING, citizenship);
        PassportStatus status = getStatus(v);
        int loyalty = getLoyalty(v);
        int satiety = sultanate.getVillagerSatiety(v);
        int happiness = getCityHappinessSafe(citizenship);
        boolean hasWork = hasVillagerWork(v);
        boolean hasBed = hasVillagerBed(v);
        int recentAbuse = getRecentAbuseStrikes(v, System.currentTimeMillis());

        LoyaltyCycleResult preview = calculateCycleLoyalty(loyalty, hasWork, hasBed, happiness, recentAbuse, satiety);
        String migratedFrom = pdc.get(migratedFromKey, PersistentDataType.STRING);
        String migReasonRaw = pdc.get(migrationReasonKey, PersistentDataType.STRING);

        String cityColor = sultanate.getCityColor(citizenship);
        String cityName = sultanate.hasCity(citizenship) ? sultanate.getCityDisplayName(citizenship) : citizenship;
        String originName = sultanate.hasCity(origin) ? sultanate.getCityDisplayName(origin) : origin;

        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.15f);
        player.sendMessage("§8§m----------------------------------------");
        player.sendMessage(cityColor + "§l[ПАСПОРТ ЖИТЕЛЯ] §f" + getVillagerDisplayName(v) + " §8(№ " + passportNo + ")");
        player.sendMessage("§7Статус: " + status.coloredLabel()
                + " §8| §7Гражданство: " + cityColor + cityName);
        player.sendMessage("§7Родной город: §f" + originName);
        if (migratedFrom != null && !migratedFrom.isBlank()) {
            String fromName = sultanate.hasCity(migratedFrom) ? sultanate.getCityDisplayName(migratedFrom) : migratedFrom;
            MigrationReason mr = MigrationReason.fromString(migReasonRaw);
            player.sendMessage("§7Перебежал из: §e" + fromName
                    + (mr != MigrationReason.NONE ? " §7(причина: §c" + mr.russianShort() + "§7)" : ""));
        }
        String deltaStr = preview.delta() > 0 ? "§a+" + preview.delta() : (preview.delta() < 0 ? "§c" + preview.delta() : "§70");
        player.sendMessage("§7Лояльность: " + formatLoyaltyBar(loyalty) + " §f" + loyalty + "/100 §7(" + deltaStr + "§7/цикл)");
        player.sendMessage("§7Факторы: "
                + (hasWork ? "§a✔ Работа" : "§c✘ Нет работы (-4)") + " §8| "
                + (hasBed ? "§a✔ Кровать" : "§c✘ Нет кровати (-5)") + " §8| "
                + (satiety < HUNGER_LOYALTY_THRESHOLD ? "§c✘ Голод " + satiety + "% (-6)" : "§a✔ Сытость " + satiety + "%") + " §8| "
                + "§7Счастье: " + formatHappinessFactor(happiness, preview.happinessDelta()));
        if (recentAbuse > 0) {
            player.sendMessage("§c⚠ Недавние побои: §f" + recentAbuse + " удар(а) §7(лишён бонуса уюта"
                    + (preview.abusePenaltyDelta() < 0 ? ", " + preview.abusePenaltyDelta() + "/цикл" : "") + ")");
        } else if (preview.goodConditionsDelta() > 0) {
            player.sendMessage("§a✦ Хорошие условия: §fработа + кровать + мир (+5/цикл)");
        }
        if (status == PassportStatus.MIGRANT || status == PassportStatus.ILLEGAL) {
            player.sendMessage("§e▶ Выдать гражданство: §fShift+ПКМ бумагой §7или §f/city passport issue");
        }
        if (loyalty < 65) {
            player.sendMessage("§7Совет: §fShift+ПКМ хлебом / зол. морковью / говядиной / изумрудом §7— задобрить (+12).");
        }
        player.sendMessage("§8§m----------------------------------------");
    }

    private void tryNaturalize(Player player, Villager v, boolean fromPaperClick) {
        String villagerCity = resolveVillagerCity(v);
        String chunkCity = sultanate.findCityAtChunk(v.getLocation());
        String playerCity = sultanate.getPlayerCityId(player.getUniqueId());

        String targetCity = null;
        if (chunkCity != null && (sultanate.isCityMember(chunkCity, player.getUniqueId()) || isAdmin(player))) {
            targetCity = chunkCity;
        } else if (villagerCity != null && (sultanate.isCityMember(villagerCity, player.getUniqueId()) || isAdmin(player))) {
            targetCity = villagerCity;
        } else if (playerCity != null && sultanate.isInCityTerritory(playerCity, v.getLocation())) {
            targetCity = playerCity;
        }

        if (targetCity == null) {
            player.sendMessage("§c[Паспорт] §fВыдать паспорт гражданина может только участник города, в котором находится житель.");
            return;
        }

        ensurePassport(v, villagerCity != null ? villagerCity : targetCity);
        PassportStatus curStatus = getStatus(v);
        String curCitizenship = v.getPersistentDataContainer().get(citizenshipKey, PersistentDataType.STRING);
        if (curStatus == PassportStatus.CITIZEN && targetCity.equals(curCitizenship)) {
            player.sendMessage("§a[Паспорт] §f" + getVillagerDisplayName(v) + " уже является гражданином города «"
                    + sultanate.getCityDisplayName(targetCity) + "»!");
            sendPassportCard(player, v);
            return;
        }

        if (player.getGameMode() != GameMode.CREATIVE) {
            if (fromPaperClick) {
                ItemStack hand = player.getInventory().getItemInMainHand();
                if (hand == null || !isPassportPaper(hand.getType(), isCustomItem(hand)) || hand.getAmount() < 1) {
                    player.sendMessage("§c[Паспорт] §fДля оформления паспорта нужна обычная §e1 Бумага§c.");
                    return;
                }
                hand.setAmount(hand.getAmount() - 1);
            } else {
                if (!consumeOnePlainPaper(player)) {
                    player.sendMessage("§c[Паспорт] §fДля оформления паспорта нужна обычная §e1 Бумага §cв инвентаре.");
                    return;
                }
            }
        }

        String freshPassportNo = allocateNextPassportNumber(targetCity, true);
        NaturalizationResult res = applyNaturalization(curStatus, curCitizenship, targetCity, getLoyalty(v), freshPassportNo);
        if (!res.changed()) {
            sendPassportCard(player, v);
            return;
        }

        PersistentDataContainer pdc = v.getPersistentDataContainer();
        pdc.set(passportNoKey, PersistentDataType.STRING, res.passportNo());
        pdc.set(citizenshipKey, PersistentDataType.STRING, res.citizenship());
        pdc.set(npcCityKey, PersistentDataType.STRING, res.citizenship());
        pdc.set(statusKey, PersistentDataType.STRING, res.status().name());
        pdc.set(loyaltyKey, PersistentDataType.INTEGER, res.loyalty());
        pdc.remove(migratedFromKey);
        pdc.remove(migrationReasonKey);

        sultanate.syncCitizenProfessionLabel(v);
        if (v.getLocation().getWorld() != null
                && v.getLocation().getWorld().isChunkLoaded(v.getLocation().getBlockX() >> 4, v.getLocation().getBlockZ() >> 4)) {
            sultanate.refreshOwnedChunkCache(targetCity, v.getLocation().getChunk(), null, true);
        }

        Location fx = v.getLocation().add(0, 1.4, 0);
        v.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, fx, 18, 0.5, 0.5, 0.5, 0.04);
        player.playSound(v.getLocation(), Sound.ENTITY_VILLAGER_CELEBRATE, 1.0f, 1.1f);

        String cityColor = sultanate.getCityColor(targetCity);
        String cityName = sultanate.getCityDisplayName(targetCity);
        String vName = getVillagerDisplayName(v);
        notifyCityAndMembers(targetCity, cityColor + "§l[Паспорт] §f" + player.getName()
                + " выдал паспорт гражданина §e" + vName + " §7(№ " + res.passportNo() + ", лояльность §a" + res.loyalty() + "%§7)!");
        if (!sultanate.isCityMember(targetCity, player.getUniqueId())) {
            player.sendMessage("§a✔ Паспорт № " + res.passportNo() + " оформлен для §e" + vName + " §aв городе «" + cityName + "»!");
        }
    }

    // ==================== Periodic Loyalty & Migration Cycle ====================

    private void runMigrationCycle() {
        long now = System.currentTimeMillis();
        Set<String> allCities = sultanate.getAllCityIds();
        if (allCities.isEmpty()) return;

        Map<String, Integer> happinessCache = new HashMap<>();
        boolean enabled = isMigrationEnabled();
        int minCityVillagers = getMinCityVillagers();
        int cityCooldownMin = getCityCooldownMinutes();
        int villagerCooldownMin = getVillagerCooldownMinutes();
        int fleeThreshold = getFleeLoyaltyThreshold();

        for (String cityId : allCities) {
            Location center = sultanate.getCityCenter(cityId);
            if (center == null || center.getWorld() == null) continue;
            if (!hasAnyPlayerNearCity(cityId, center)) continue;

            int cityHappiness = happinessCache.computeIfAbsent(cityId, this::getCityHappinessSafe);
            List<Villager> loadedVillagers = collectLoadedCityVillagers(cityId);
            if (loadedVillagers.isEmpty()) continue;

            int totalCityVillagers = sultanate.getCityVillagerCount(cityId);
            boolean cityEmigratedThisTick = false;

            for (Villager v : loadedVillagers) {
                if (!isMigrationEligible(v)) continue;
                ensurePassport(v, cityId);
                PersistentDataContainer pdc = v.getPersistentDataContainer();

                // Decay old abuse strikes gracefully after 15 min without hits
                int strikes = pdc.getOrDefault(abuseStrikesKey, PersistentDataType.INTEGER, 0);
                long lastAbuseAt = pdc.getOrDefault(lastAbuseAtKey, PersistentDataType.LONG, 0L);
                if (strikes > 0 && (now - lastAbuseAt) >= RECENT_ABUSE_WINDOW_MS) {
                    strikes = Math.max(0, strikes - 1);
                    pdc.set(abuseStrikesKey, PersistentDataType.INTEGER, strikes);
                }
                int recentAbuse = (strikes > 0 && (now - lastAbuseAt) < RECENT_ABUSE_WINDOW_MS) ? strikes : 0;

                boolean hasWork = hasVillagerWork(v);
                boolean hasBed = hasVillagerBed(v);

                int unemployedTicks = hasWork ? 0 : pdc.getOrDefault(unemployedTicksKey, PersistentDataType.INTEGER, 0) + 1;
                int homelessTicks = hasBed ? 0 : pdc.getOrDefault(homelessTicksKey, PersistentDataType.INTEGER, 0) + 1;
                pdc.set(unemployedTicksKey, PersistentDataType.INTEGER, unemployedTicks);
                pdc.set(homelessTicksKey, PersistentDataType.INTEGER, homelessTicks);

                int oldLoyalty = getLoyalty(v);
                int satiety = sultanate.getVillagerSatiety(v);
                LoyaltyCycleResult res = calculateCycleLoyalty(oldLoyalty, hasWork, hasBed, cityHappiness, recentAbuse, satiety);
                pdc.set(loyaltyKey, PersistentDataType.INTEGER, res.newLoyalty());

                if (!enabled || cityEmigratedThisTick) continue;

                MigrationReason reason = selectPrimaryDefectionReason(
                        recentAbuse, hasWork, hasBed, cityHappiness, unemployedTicks, homelessTicks, satiety);
                long cityLastEmigration = plugin.getConfig().getLong("cities." + cityId + ".last_emigration_at", 0L);
                long villagerLastMigrated = pdc.getOrDefault(lastMigratedAtKey, PersistentDataType.LONG, 0L);

                if (!canVillagerDefect(true, v.isAdult(), totalCityVillagers, minCityVillagers,
                        now, cityLastEmigration, cityCooldownMin, villagerLastMigrated, villagerCooldownMin,
                        res.newLoyalty(), fleeThreshold, reason)) {
                    continue;
                }

                // Build candidate list from all other cities
                List<CityCandidate> candidates = new ArrayList<>();
                for (String otherId : allCities) {
                    if (otherId.equals(cityId)) continue;
                    int otherHappy = happinessCache.computeIfAbsent(otherId, this::getCityHappinessSafe);
                    int otherVillagers = sultanate.getCityVillagerCount(otherId);
                    int otherCap = sultanate.getCityVillagerCap(otherId);
                    int otherBeds = sultanate.getCityBedCount(otherId);
                    boolean raided = sultanate.isRaidActive(otherId);
                    int otherSatiety = sultanate.getCityAverageSatiety(otherId);
                    int otherFood = sultanate.getCityAvailableFoodCount(otherId);
                    candidates.add(new CityCandidate(otherId, otherHappy, otherVillagers, otherCap, otherBeds,
                            raided, otherSatiety, otherFood));
                }

                CityCandidate dest = selectBestDestinationCity(cityId, cityHappiness, reason, candidates);
                if (dest == null) {
                    // No better city exists: stay, show anger particles, warn city on cooldown
                    v.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, v.getLocation().add(0, 1.5, 0),
                            10, 0.4, 0.4, 0.4, 0.02);
                    long lastWarn = lastNoDestWarnAt.getOrDefault(cityId, 0L);
                    if (now - lastWarn >= NO_DEST_WARN_COOLDOWN_MS) {
                        lastNoDestWarnAt.put(cityId, now);
                        notifyCityAndMembers(cityId, "§e[Миграция] §fЖитель §e" + getVillagerDisplayName(v)
                                + " §fкрайне недоволен (лояльность §c" + res.newLoyalty() + "%§f, причина: §c"
                                + reason.russianShort() + "§f) и хочет сбежать, но лучшего города пока нет!");
                    }
                    continue;
                }

                executeMigration(v, cityId, dest, reason, now);
                cityEmigratedThisTick = true;
            }
        }
    }

    private void executeMigration(Villager v, String fromCityId, CityCandidate dest, MigrationReason reason, long now) {
        String toCityId = dest.cityId();
        String fromName = sultanate.getCityDisplayName(fromCityId);
        String toName = sultanate.getCityDisplayName(toCityId);
        String fromColor = sultanate.getCityColor(fromCityId);
        String toColor = sultanate.getCityColor(toCityId);
        String vName = getVillagerDisplayName(v);
        PassportStatus arrivalStatus = determineArrivalStatus(dest.villagers(), dest.villagerCap());

        PersistentDataContainer pdc = v.getPersistentDataContainer();
        String originCity = pdc.getOrDefault(originCityKey, PersistentDataType.STRING, fromCityId);
        String passportNo = pdc.getOrDefault(passportNoKey, PersistentDataType.STRING, "");
        String profKey = v.getProfession() != null ? v.getProfession().getKey().getKey() : "none";
        int vLevel = Math.max(1, v.getVillagerLevel());
        int vXp = Math.max(0, v.getVillagerExperience());

        // Clear all old city work & bed bindings so nothing leaks to the old city
        clearWorkAndBedBindings(v);

        // Save cooldown & chronicles for both cities
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        cfg.set("cities." + fromCityId + ".last_emigration_at", now);
        String dateTag = new SimpleDateFormat("dd.MM HH:mm", Locale.ROOT).format(new Date(now));
        String outEntry = "§8[" + dateTag + "] §c← " + vName + " §7ушёл в " + toColor + toName + " §7(" + reason.russianShort() + ")";
        String inEntry = "§8[" + dateTag + "] §a→ " + vName + " §7прибыл из " + fromColor + fromName
                + " §7(" + arrivalStatus.coloredLabel() + "§7, " + reason.russianShort() + ")";
        cfg.set("cities." + fromCityId + ".migration_log",
                appendCappedLog(cfg.getStringList("cities." + fromCityId + ".migration_log"), outEntry, MAX_MIGRATION_LOG_ENTRIES));
        cfg.set("cities." + toCityId + ".migration_log",
                appendCappedLog(cfg.getStringList("cities." + toCityId + ".migration_log"), inEntry, MAX_MIGRATION_LOG_ENTRIES));

        // Departure FX
        Location oldLoc = v.getLocation();
        org.bukkit.Chunk oldChunk = (oldLoc.getWorld() != null
                && oldLoc.getWorld().isChunkLoaded(oldLoc.getBlockX() >> 4, oldLoc.getBlockZ() >> 4))
                ? oldLoc.getChunk() : null;
        if (oldLoc.getWorld() != null) {
            oldLoc.getWorld().spawnParticle(Particle.SMOKE, oldLoc.clone().add(0, 1.0, 0), 16, 0.4, 0.5, 0.4, 0.03);
            oldLoc.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, oldLoc.clone().add(0, 1.5, 0), 8, 0.3, 0.3, 0.3, 0.02);
        }

        Location destCenter = sultanate.getCityCenter(toCityId);
        boolean destLoaded = destCenter != null && destCenter.getWorld() != null
                && destCenter.getWorld().isChunkLoaded(destCenter.getBlockX() >> 4, destCenter.getBlockZ() >> 4);

        if (destLoaded) {
            Location safeSpot = findSafeSpawnNear(destCenter);
            pdc.set(npcCityKey, PersistentDataType.STRING, toCityId);
            pdc.set(citizenshipKey, PersistentDataType.STRING, toCityId);
            pdc.set(originCityKey, PersistentDataType.STRING, originCity);
            pdc.set(statusKey, PersistentDataType.STRING, arrivalStatus.name());
            pdc.set(loyaltyKey, PersistentDataType.INTEGER, MIGRANT_ARRIVAL_LOYALTY);
            pdc.set(abuseStrikesKey, PersistentDataType.INTEGER, 0);
            pdc.set(lastAbuseAtKey, PersistentDataType.LONG, 0L);
            pdc.set(unemployedTicksKey, PersistentDataType.INTEGER, 0);
            pdc.set(homelessTicksKey, PersistentDataType.INTEGER, 0);
            pdc.set(migratedFromKey, PersistentDataType.STRING, fromCityId);
            pdc.set(migrationReasonKey, PersistentDataType.STRING, reason.name());
            pdc.set(lastMigratedAtKey, PersistentDataType.LONG, now);

            v.teleport(safeSpot);
            if (sultanate.getVillagerSatiety(v) < 40) {
                sultanate.setVillagerSatiety(v, 40);
            }
            sultanate.syncCitizenProfessionLabel(v);
            if (oldChunk != null) {
                sultanate.refreshOwnedChunkCache(fromCityId, oldChunk, v.getUniqueId(), true);
            }
            if (safeSpot.getWorld() != null
                    && safeSpot.getWorld().isChunkLoaded(safeSpot.getBlockX() >> 4, safeSpot.getBlockZ() >> 4)) {
                sultanate.refreshOwnedChunkCache(toCityId, safeSpot.getChunk(), null, true);
            }

            safeSpot.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, safeSpot.clone().add(0, 1.2, 0), 16, 0.5, 0.5, 0.5, 0.04);
            safeSpot.getWorld().playSound(safeSpot, Sound.ENTITY_VILLAGER_AMBIENT, 1.0f, 1.1f);
            sultanate.saveCitiesConfig();

            notifyCityAndMembers(fromCityId, "§c§l[Миграция] §fЖитель §e" + vName + " §fсбежал из города в "
                    + toColor + toName + "§f! Причина: §c" + reason.russianShort() + "§f.");
            notifyCityAndMembers(toCityId, toColor + "§l[Миграция] §fВ город прибыл " + arrivalStatus.coloredLabel()
                    + " §e" + vName + " §fиз " + fromColor + fromName + " §7(причина: " + reason.russianShort()
                    + ")§f! Выдайте паспорт: §eShift+ПКМ бумагой§f.");
        } else {
            // Unloaded-chunk-safe transfer: queue compact pending arrival and remove old entity
            PendingMigrant pending = new PendingMigrant(
                    vName, profKey, vLevel, vXp, originCity, fromCityId,
                    reason, passportNo, arrivalStatus, now
            );
            List<String> queue = new ArrayList<>(cfg.getStringList("cities." + toCityId + ".pending_migrants"));
            queue.add(pending.serialize());
            cfg.set("cities." + toCityId + ".pending_migrants", queue);
            sultanate.saveCitiesConfig();

            UUID departingId = v.getUniqueId();
            v.remove();
            if (oldChunk != null) {
                sultanate.refreshOwnedChunkCache(fromCityId, oldChunk, departingId, true);
            }

            notifyCityAndMembers(fromCityId, "§c§l[Миграция] §fЖитель §e" + vName + " §fсобрал вещи и ушёл в "
                    + toColor + toName + "§f! Причина: §c" + reason.russianShort() + "§f.");
            notifyCityAndMembers(toCityId, toColor + "§l[Миграция] §fК вам в пути " + arrivalStatus.coloredLabel()
                    + " §e" + vName + " §fиз " + fromColor + fromName + " §7(причина: " + reason.russianShort()
                    + ")§f — он появится в центре, как только кто-нибудь зайдёт в город!");
        }
    }

    private void tickPendingMigrantDeliveries() {
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        boolean dirty = false;
        for (String cityId : sultanate.getAllCityIds()) {
            List<String> rawQueue = cfg.getStringList("cities." + cityId + ".pending_migrants");
            if (rawQueue.isEmpty()) continue;

            Location center = sultanate.getCityCenter(cityId);
            if (center == null || center.getWorld() == null) continue;
            if (!center.getWorld().isChunkLoaded(center.getBlockX() >> 4, center.getBlockZ() >> 4)) continue;

            int delivered = 0;
            String toColor = sultanate.getCityColor(cityId);
            for (String raw : rawQueue) {
                PendingMigrant pm = PendingMigrant.deserialize(raw);
                if (pm == null) continue;
                Location spot = findSafeSpawnNear(center);
                Villager v = (Villager) spot.getWorld().spawnEntity(spot, EntityType.VILLAGER);
                v.setAdult();
                v.setRemoveWhenFarAway(false);

                Villager.Profession prof = resolveBukkitProfession(pm.professionKey());
                if (prof != null) {
                    v.setProfession(prof);
                    v.setVillagerLevel(Math.max(1, pm.villagerLevel()));
                    v.setVillagerExperience(Math.max(1, pm.villagerXp()));
                }

                PersistentDataContainer pdc = v.getPersistentDataContainer();
                pdc.set(npcNameKey, PersistentDataType.STRING, pm.name());
                pdc.set(npcJobKey, PersistentDataType.STRING, SultanateModule.CitizenJob.CITIZEN.name());
                pdc.set(npcCityKey, PersistentDataType.STRING, cityId);
                pdc.set(citizenshipKey, PersistentDataType.STRING, cityId);
                pdc.set(originCityKey, PersistentDataType.STRING,
                        pm.originCity().isBlank() ? cityId : pm.originCity());
                pdc.set(passportNoKey, PersistentDataType.STRING,
                        pm.passportNo().isBlank() ? allocateNextPassportNumber(cityId, false) : pm.passportNo());
                pdc.set(statusKey, PersistentDataType.STRING, pm.arrivalStatus().name());
                pdc.set(loyaltyKey, PersistentDataType.INTEGER, MIGRANT_ARRIVAL_LOYALTY);
                pdc.set(abuseStrikesKey, PersistentDataType.INTEGER, 0);
                pdc.set(lastAbuseAtKey, PersistentDataType.LONG, 0L);
                pdc.set(unemployedTicksKey, PersistentDataType.INTEGER, 0);
                pdc.set(homelessTicksKey, PersistentDataType.INTEGER, 0);
                pdc.set(migratedFromKey, PersistentDataType.STRING, pm.fromCity());
                pdc.set(migrationReasonKey, PersistentDataType.STRING, pm.reason().name());
                pdc.set(lastMigratedAtKey, PersistentDataType.LONG, pm.migratedAt());
                sultanate.setVillagerSatiety(v, 55);

                sultanate.syncCitizenProfessionLabel(v);
                if (spot.getWorld() != null
                        && spot.getWorld().isChunkLoaded(spot.getBlockX() >> 4, spot.getBlockZ() >> 4)) {
                    sultanate.refreshOwnedChunkCache(cityId, spot.getChunk(), null, true);
                }

                spot.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, spot.clone().add(0, 1.2, 0), 16, 0.5, 0.5, 0.5, 0.04);
                String fromName = sultanate.hasCity(pm.fromCity()) ? sultanate.getCityDisplayName(pm.fromCity()) : pm.fromCity();
                notifyCityAndMembers(cityId, toColor + "§l[Миграция] §fВ город прибыл " + pm.arrivalStatus().coloredLabel()
                        + " §e" + pm.name() + " §fиз §e" + fromName + " §7(причина: " + pm.reason().russianShort()
                        + ")§f! Оформите паспорт: §eShift+ПКМ бумагой§f.");
                delivered++;
            }
            if (delivered > 0 || !rawQueue.isEmpty()) {
                cfg.set("cities." + cityId + ".pending_migrants", Collections.emptyList());
                dirty = true;
            }
        }
        if (dirty) {
            sultanate.saveCitiesConfig();
        }
    }

    // ==================== Internal Helpers ====================

    private void clearWorkAndBedBindings(Villager v) {
        PersistentDataContainer pdc = v.getPersistentDataContainer();
        pdc.remove(workStationKey);
        pdc.remove(workChestKey);
        pdc.remove(legacyWorkChestKey);
        pdc.remove(farmBoundsKey);
        pdc.remove(legacyFarmBoxKey);
        pdc.remove(workRadiusKey);
        pdc.remove(homeBedKey);
        if (v.isLeashed()) {
            v.setLeashHolder(null);
        }
        try {
            v.setMemory(MemoryKey.JOB_SITE, null);
            v.setMemory(MemoryKey.HOME, null);
            v.setMemory(MemoryKey.POTENTIAL_JOB_SITE, null);
        } catch (Throwable ignored) {
        }
    }

    private boolean hasVillagerWork(Villager v) {
        if (v == null) return false;
        if (!v.isAdult()) return true; // Baby villagers cannot hold a profession in Minecraft
        Villager.Profession prof = v.getProfession();
        if (prof != null && prof != Villager.Profession.NONE && prof != Villager.Profession.NITWIT) {
            return true;
        }
        return v.getPersistentDataContainer().has(workStationKey, PersistentDataType.STRING);
    }

    private boolean hasVillagerBed(Villager v) {
        if (v == null) return false;
        if (sultanate.getBoundBedLocation(v) != null) {
            return true;
        }
        try {
            return v.getMemory(MemoryKey.HOME) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private int getRecentAbuseStrikes(Villager v, long now) {
        PersistentDataContainer pdc = v.getPersistentDataContainer();
        int strikes = pdc.getOrDefault(abuseStrikesKey, PersistentDataType.INTEGER, 0);
        if (strikes <= 0) return 0;
        long lastAbuse = pdc.getOrDefault(lastAbuseAtKey, PersistentDataType.LONG, 0L);
        return (now - lastAbuse) < RECENT_ABUSE_WINDOW_MS ? strikes : 0;
    }

    private int getCityHappinessSafe(String cityId) {
        return districts != null ? districts.getCityHappiness(cityId) : 50;
    }

    private boolean hasAnyPlayerNearCity(String cityId, Location center) {
        World w = center.getWorld();
        if (w == null || w.getPlayers().isEmpty()) return false;
        double radiusSq = Math.pow(sultanate.getCityRadius() + 32.0, 2);
        for (Player p : w.getPlayers()) {
            if (sultanate.isInCityTerritory(cityId, p.getLocation())
                    || p.getLocation().distanceSquared(center) <= radiusSq) {
                return true;
            }
        }
        return false;
    }

    private List<Villager> collectLoadedCityVillagers(String cityId) {
        List<Villager> out = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        Set<String> chunks = sultanate.getCityChunks(cityId);
        if (!chunks.isEmpty()) {
            for (String raw : chunks) {
                String[] parts = raw.split(":");
                if (parts.length != 3) continue;
                World w = Bukkit.getWorld(parts[0]);
                if (w == null) continue;
                try {
                    int cx = Integer.parseInt(parts[1]);
                    int cz = Integer.parseInt(parts[2]);
                    if (!w.isChunkLoaded(cx, cz)) continue;
                    org.bukkit.Chunk ch = w.getChunkAt(cx, cz);
                    if (!ch.isEntitiesLoaded()) continue;
                    for (Entity e : ch.getEntities()) {
                        if (e instanceof Villager v && seen.add(v.getUniqueId())
                                && sultanate.isEligibleCityVillager(v, cityId)
                                && isMigrationEligible(v)) {
                            out.add(v);
                        }
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            return out;
        }
        Location center = sultanate.getCityCenter(cityId);
        if (center == null || center.getWorld() == null) return out;
        double r = sultanate.getCityRadius();
        double h = sultanate.getCityHeight();
        for (Entity e : center.getWorld().getNearbyEntities(center, r, h, r, ent -> ent instanceof Villager)) {
            if (e instanceof Villager v && seen.add(v.getUniqueId())
                    && sultanate.isEligibleCityVillager(v, cityId)
                    && isMigrationEligible(v)) {
                out.add(v);
            }
        }
        return out;
    }

    private Villager findNearestCityVillager(Player player, double radius, boolean onlyMigrantsOrIllegals) {
        Villager best = null;
        double bestDistSq = radius * radius;
        for (Entity e : player.getNearbyEntities(radius, radius, radius)) {
            if (!(e instanceof Villager v) || !isMigrationEligible(v)) continue;
            String cityId = resolveVillagerCity(v);
            if (cityId == null) continue;
            if (onlyMigrantsOrIllegals) {
                PassportStatus st = getStatus(v);
                if (st != PassportStatus.MIGRANT && st != PassportStatus.ILLEGAL) continue;
            }
            double dSq = v.getLocation().distanceSquared(player.getLocation());
            if (dSq <= bestDistSq) {
                bestDistSq = dSq;
                best = v;
            }
        }
        return best;
    }

    private void notifyCityAndMembers(String cityId, String message) {
        if (cityId == null || message == null) return;
        Set<UUID> sent = new LinkedHashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (sultanate.isCityMember(cityId, p.getUniqueId())
                    || sultanate.isInCityTerritory(cityId, p.getLocation())) {
                if (sent.add(p.getUniqueId())) {
                    p.sendMessage(message);
                }
            }
        }
    }

    private Location findSafeSpawnNear(Location center) {
        World w = center.getWorld();
        if (w == null) return center.clone();
        int baseX = center.getBlockX();
        int baseY = center.getBlockY();
        int baseZ = center.getBlockZ();
        for (int attempt = 0; attempt < 12; attempt++) {
            int ox = baseX + (attempt == 0 ? 0 : random.nextInt(9) - 4);
            int oz = baseZ + (attempt == 0 ? 0 : random.nextInt(9) - 4);
            if (!w.isChunkLoaded(ox >> 4, oz >> 4)) continue;
            for (int dy = -2; dy <= 4; dy++) {
                int y = baseY + dy;
                if (y <= w.getMinHeight() + 1 || y >= w.getMaxHeight() - 2) continue;
                Block below = w.getBlockAt(ox, y - 1, oz);
                Block feet = w.getBlockAt(ox, y, oz);
                Block head = w.getBlockAt(ox, y + 1, oz);
                if (below.getType().isSolid() && !below.isLiquid()
                        && below.getType() != Material.MAGMA_BLOCK
                        && below.getType() != Material.CACTUS
                        && feet.isPassable() && !feet.isLiquid()
                        && head.isPassable() && !head.isLiquid()) {
                    return new Location(w, ox + 0.5, y, oz + 0.5);
                }
            }
        }
        return center.clone().add(0.5, 0.2, 0.5);
    }

    private String formatActiveNegativeReasons(Villager v, int happiness) {
        List<String> parts = new ArrayList<>();
        if (getRecentAbuseStrikes(v, System.currentTimeMillis()) > 0) parts.add("избиения");
        if (sultanate.getVillagerSatiety(v) < HUNGER_LOYALTY_THRESHOLD) parts.add("голод");
        if (!hasVillagerWork(v)) parts.add("нет работы");
        if (!hasVillagerBed(v)) parts.add("нет кровати");
        if (happiness < 55) parts.add("счастье " + happiness + "%");
        return parts.isEmpty() ? "наблюдение" : String.join(", ", parts);
    }

    private String formatHappinessFactor(int happiness, int delta) {
        if (delta > 0) return "§a" + happiness + "% (+" + delta + ")";
        if (delta < 0) return "§c" + happiness + "% (" + delta + ")";
        return "§e" + happiness + "% (0)";
    }

    private String getVillagerDisplayName(Villager v) {
        String stored = sultanate.getCitizenName(v);
        if (stored != null && !stored.isBlank()) return stored;
        String custom = v.getCustomName();
        if (custom != null && !custom.isBlank()) {
            return custom.replaceAll("§[0-9a-fk-orA-FK-OR]", "").trim();
        }
        return "Житель";
    }

    private boolean consumeOnePlainPaper(Player player) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || !isPassportPaper(it.getType(), isCustomItem(it)) || it.getAmount() < 1) continue;
            if (it.getAmount() == 1) {
                inv.setItem(i, null);
            } else {
                it.setAmount(it.getAmount() - 1);
            }
            return true;
        }
        return false;
    }

    private boolean isAdmin(Player player) {
        return player != null && (player.hasPermission("kolbidjon.city.admin") || player.hasPermission("kolbidjon.admin"));
    }

    private String extractSubArg(String[] args, String... commandAliases) {
        if (args == null || args.length == 0) return "";
        String first = args[0] == null ? "" : args[0].trim();
        for (String alias : commandAliases) {
            if (first.equalsIgnoreCase(alias)) {
                return args.length > 1 && args[1] != null ? args[1].trim() : "";
            }
        }
        return first;
    }

    private String formatSecondsRu(long seconds) {
        long min = seconds / 60;
        long sec = seconds % 60;
        if (min <= 0) return sec + " сек.";
        if (sec == 0) return min + " мин.";
        return min + " мин. " + sec + " сек.";
    }

    private Villager.Profession resolveBukkitProfession(String profKey) {
        if (profKey == null) return null;
        return switch (profKey.trim().toUpperCase(Locale.ROOT)) {
            case "LIBRARIAN" -> Villager.Profession.LIBRARIAN;
            case "FARMER" -> Villager.Profession.FARMER;
            case "ARMORER" -> Villager.Profession.ARMORER;
            case "WEAPONSMITH" -> Villager.Profession.WEAPONSMITH;
            case "TOOLSMITH" -> Villager.Profession.TOOLSMITH;
            case "MASON" -> Villager.Profession.MASON;
            case "FLETCHER" -> Villager.Profession.FLETCHER;
            case "BUTCHER" -> Villager.Profession.BUTCHER;
            case "FISHERMAN" -> Villager.Profession.FISHERMAN;
            case "SHEPHERD" -> Villager.Profession.SHEPHERD;
            case "LEATHERWORKER" -> Villager.Profession.LEATHERWORKER;
            case "CLERIC" -> Villager.Profession.CLERIC;
            case "CARTOGRAPHER" -> Villager.Profession.CARTOGRAPHER;
            default -> null;
        };
    }
}
