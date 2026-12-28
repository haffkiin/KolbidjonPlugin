package com.novisvet.kolbidjon;

import org.bukkit.Material;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Defines city government types, cultural titles, villager name pools,
 * color palettes, and balanced gameplay bonuses for Cities 3.0.
 */
public final class CityGovernance {

    private CityGovernance() {}

    private static List<String> buildSharedFunnyCitizenNames() {
        return List.of(
                "Голда", "Навальный", "Санька Бредихин", "Муххамед", "Путин",
                "Эль Патрон", "Аркадий Паровозов", "Джошуа", "Камшут",
                "Коч Братан", "Сигма", "Чиназес", "Шлёпа", "Дед Инсайд",
                "Биба", "Боба", "Олег"
        );
    }

    public static final List<String> SHARED_FUNNY_CITIZEN_NAMES = buildSharedFunnyCitizenNames();

    public enum CityType {
        SULTANATE(
                "sultanate",
                "Султанат",
                "§6",
                Material.GOLD_INGOT,
                "Султан",
                "Визирь",
                "Зодчий",
                "Подданный",
                "Янычар",
                List.of("Оазис", "Поселение", "Эмират", "Султанат", "Великий Султанат"),
                List.of(
                        "Юсуф", "Хасан", "Ибрагим", "Сулейман", "Карим", "Тимур", "Мустафа", "Дауд",
                        "Омар", "Исмаил", "Ахмад", "Салим", "Рашид", "Халил", "Али", "Мансур"
                ),
                List.of(
                        "Мир вам, великий правитель! Караваны несут богатство.",
                        "Базар шумит, казна пополняется — слава нашему краю!",
                        "Да процветает наш город под вашим мудрым правлением!"
                ),
                "+15% к доходу казны и −25% на район «Базар»"
        ),
        KINGDOM(
                "kingdom",
                "Королевство",
                "§b",
                Material.GOLDEN_HELMET,
                "Король",
                "Наместник",
                "Мастер-каменщик",
                "Горожанин",
                "Рыцарь",
                List.of("Деревня", "Баронство", "Графство", "Герцогство", "Королевство"),
                List.of(
                        "Ярослав", "Святослав", "Добрыня", "Артур", "Роланд", "Мартин", "Богдан", "Олег",
                        "Владимир", "Ричард", "Генрих", "Роман", "Мирослав", "Степан", "Филипп", "Андрей"
                ),
                List.of(
                        "Здравия желаю, государь! Поля дают богатый урожай.",
                        "Рыцари на страже, а народ славит корону!",
                        "Доброго дня, Ваше Величество! Заказы ждут исполнения."
                ),
                "+25% награда за заказы и −25% на район «Ферма»"
        ),
        REPUBLIC(
                "republic",
                "Республика",
                "§a",
                Material.BOOK,
                "Консул",
                "Сенатор",
                "Архитектор",
                "Гражданин",
                "Гвардеец",
                List.of("Община", "Полис", "Вольный полис", "Республика", "Великая Республика"),
                List.of(
                        "Марк", "Луций", "Александр", "Виктор", "Стефан", "Павел", "Леон", "Нико",
                        "Теодор", "Юлий", "Эмиль", "Даниил", "Григорий", "Максим", "Арсений", "Михаил"
                ),
                List.of(
                        "Приветствую, консул! Граждане довольны и полны сил.",
                        "Свободный труд и согласие делают наш полис сильнее!",
                        "Сенат одобряет ваши труды на благо города!"
                ),
                "+10% к счастью города и +2 к лимиту жителей"
        ),
        FREE_CITY(
                "free_city",
                "Вольный город",
                "§e",
                Material.EMERALD,
                "Бургомистр",
                "Казначей",
                "Цехмейстер",
                "Бюргер",
                "Дружинник",
                List.of("Слобода", "Ярмарка", "Торговый град", "Вольный город", "Ганзейская столица"),
                List.of(
                        "Ганс", "Фёдор", "Тихон", "Карл", "Захар", "Лука", "Бруно", "Савва",
                        "Отто", "Матвей", "Кузьма", "Вильгельм", "Егор", "Прохор", "Яков", "Антон"
                ),
                List.of(
                        "Доброго дня, бургомистр! Торговые лавки полны гостей.",
                        "Наши мастера работают без устали, а купцы едут со всего мира!",
                        "Вольный город открыт для всех дорог и сделок!"
                ),
                "−20% цена найма жителей и бесплатные визиты в любые города"
        ),
        CITADEL(
                "citadel",
                "Цитадель",
                "§9",
                Material.SHIELD,
                "Командор",
                "Маршал",
                "Фортификатор",
                "Рекрут",
                "Страж Ордена",
                List.of("Аванпост", "Застава", "Гарнизон", "Крепость", "Неприступная Цитадель"),
                List.of(
                        "Бьёрн", "Эрик", "Рагнар", "Глеб", "Торстен", "Всеволод", "Харальд", "Игорь",
                        "Сигурд", "Влад", "Руслан", "Бронислав", "Ульрик", "Давид", "Семён", "Тарас"
                ),
                List.of(
                        "Так точно, командор! Стены крепки, дозоры на местах.",
                        "Ни один враг не прорвётся через наши укрепления!",
                        "Орден готов к обороне в любой час дня и ночи!"
                ),
                "+1 к лимиту стражей, −25% на «Крепость», стража бьёт сильнее"
        ),
        EMPIRE(
                "empire",
                "Империя",
                "§5",
                Material.NETHER_STAR,
                "Император",
                "Канцлер",
                "Имперский зодчий",
                "Имперец",
                "Преторианец",
                List.of("Провинция", "Наместничество", "Метрополия", "Имперский град", "Вечная Империя"),
                List.of(
                        "Август", "Константин", "Максимилиан", "Валерий", "Дмитрий", "Адриан", "Юлиан", "Леонид",
                        "Клавдий", "Тиберий", "Николай", "Кирилл", "Флавий", "Север", "Георгий", "Ростислав"
                ),
                List.of(
                        "Слава Императору! Границы державы расширяются!",
                        "Преторианцы верны вам, а казна ждёт новых земель.",
                        "Величие нашего града видно издалека!"
                ),
                "−15% цена покупки чанков и +1 к лимиту данников-деревень"
        );

        private final String id;
        private final String displayName;
        private final String defaultColor;
        private final Material icon;
        private final String rulerTitle;
        private final String deputyTitle;
        private final String builderTitle;
        private final String citizenTitle;
        private final String guardLabel;
        private final List<String> levelTitles;
        private final List<String> citizenNames;
        private final List<String> greetings;
        private final String bonusDescription;

        CityType(String id,
                 String displayName,
                 String defaultColor,
                 Material icon,
                 String rulerTitle,
                 String deputyTitle,
                 String builderTitle,
                 String citizenTitle,
                 String guardLabel,
                 List<String> levelTitles,
                 List<String> citizenNames,
                 List<String> greetings,
                 String bonusDescription) {
            this.id = id;
            this.displayName = displayName;
            this.defaultColor = defaultColor;
            this.icon = icon;
            this.rulerTitle = rulerTitle;
            this.deputyTitle = deputyTitle;
            this.builderTitle = builderTitle;
            this.citizenTitle = citizenTitle;
            this.guardLabel = guardLabel;
            this.levelTitles = levelTitles;
            LinkedHashSet<String> mergedNames = new LinkedHashSet<>(citizenNames);
            mergedNames.addAll(buildSharedFunnyCitizenNames());
            this.citizenNames = List.copyOf(mergedNames);
            this.greetings = greetings;
            this.bonusDescription = bonusDescription;
        }

        public String getId() { return id; }
        public String getDisplayName() { return displayName; }
        public String getDefaultColor() { return defaultColor; }
        public Material getIcon() { return icon; }
        public String getRulerTitle() { return rulerTitle; }
        public String getDeputyTitle() { return deputyTitle; }
        public String getBuilderTitle() { return builderTitle; }
        public String getCitizenTitle() { return citizenTitle; }
        public String getGuardLabel() { return guardLabel; }
        public List<String> getLevelTitles() { return levelTitles; }
        public List<String> getCitizenNames() { return citizenNames; }
        public List<String> getGreetings() { return greetings; }
        public String getBonusDescription() { return bonusDescription; }

        public String getLevelTitle(int level) {
            int idx = Math.max(0, Math.min(levelTitles.size() - 1, level - 1));
            return levelTitles.get(idx);
        }

        public String pickRandomCitizenName(Random random) {
            return citizenNames.get(random.nextInt(citizenNames.size()));
        }

        public String pickRandomGreeting(Random random) {
            return greetings.get(random.nextInt(greetings.size()));
        }

        public String formatRole(String roleKey) {
            if (roleKey == null) return citizenTitle;
            return switch (roleKey.trim().toUpperCase(Locale.ROOT)) {
                case "SULTAN", "OWNER", "RULER" -> rulerTitle;
                case "DEPUTY", "VIZIER", "AGA" -> deputyTitle;
                case "BUILDER" -> builderTitle;
                default -> citizenTitle;
            };
        }
    }

    public record ColorOption(String id, String russianName, String code, Material icon) {}

    public static final List<ColorOption> COLOR_PALETTE = List.of(
            new ColorOption("gold", "Золотой", "§6", Material.GOLD_BLOCK),
            new ColorOption("aqua", "Бирюзовый", "§b", Material.DIAMOND_BLOCK),
            new ColorOption("green", "Изумрудный", "§a", Material.EMERALD_BLOCK),
            new ColorOption("yellow", "Янтарный", "§e", Material.HONEYCOMB_BLOCK),
            new ColorOption("blue", "Сапфировый", "§9", Material.LAPIS_BLOCK),
            new ColorOption("purple", "Пурпурный", "§5", Material.AMETHYST_BLOCK),
            new ColorOption("red", "Рубиновый", "§c", Material.REDSTONE_BLOCK),
            new ColorOption("pink", "Розовый", "§d", Material.CHERRY_PLANKS),
            new ColorOption("white", "Белоснежный", "§f", Material.QUARTZ_BLOCK)
    );

    public static CityType parseType(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String key = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return switch (key) {
            case "sultanate", "sultan", "султанат", "султан" -> CityType.SULTANATE;
            case "kingdom", "king", "королевство", "княжество", "король" -> CityType.KINGDOM;
            case "republic", "респуб", "республика", "полис" -> CityType.REPUBLIC;
            case "free_city", "freecity", "free", "вольный", "вольный_город", "торговый", "гильдия" -> CityType.FREE_CITY;
            case "citadel", "fort", "order", "цитадель", "крепость", "орден" -> CityType.CITADEL;
            case "empire", "империя", "держава" -> CityType.EMPIRE;
            default -> null;
        };
    }

    public static CityType fromStored(String raw) {
        CityType parsed = parseType(raw);
        return parsed != null ? parsed : CityType.SULTANATE;
    }

    public static ColorOption parseColor(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String key = raw.trim().toLowerCase(Locale.ROOT);
        for (ColorOption opt : COLOR_PALETTE) {
            if (opt.id().equals(key) || opt.russianName().toLowerCase(Locale.ROOT).equals(key) || opt.code().equalsIgnoreCase(key)) {
                return opt;
            }
        }
        return switch (key) {
            case "золотой", "оранжевый", "orange" -> COLOR_PALETTE.get(0);
            case "голубой", "циановый", "cyan" -> COLOR_PALETTE.get(1);
            case "зелёный", "зеленый" -> COLOR_PALETTE.get(2);
            case "жёлтый", "желтый" -> COLOR_PALETTE.get(3);
            case "синий" -> COLOR_PALETTE.get(4);
            case "фиолетовый", "violet" -> COLOR_PALETTE.get(5);
            case "красный" -> COLOR_PALETTE.get(6);
            case "белый" -> COLOR_PALETTE.get(8);
            default -> null;
        };
    }

    public static String sanitizeCustomText(String raw, int maxLen) {
        if (raw == null) return "";
        String cleaned = raw.replaceAll("§[0-9a-fk-orA-FK-OR]", "")
                .replaceAll("[\\r\\n\\t]", " ")
                .trim();
        if (cleaned.length() > maxLen) {
            cleaned = cleaned.substring(0, maxLen).trim();
        }
        return cleaned;
    }

    // --- Balanced Gameplay Modifiers (Unit-Testable) ---

    public static int applyChunkDiscount(CityType type, int basePrice) {
        int clamped = Math.max(1, basePrice);
        if (type == CityType.EMPIRE) {
            return Math.max(1, (int) Math.round(clamped * 0.85));
        }
        return clamped;
    }

    public static int applyDistrictDiscount(CityType type, String districtType, int baseCost) {
        int clamped = Math.max(0, baseCost);
        if (clamped == 0 || districtType == null || type == null) return clamped;
        boolean matches = (type == CityType.SULTANATE && CityDistrictModule.DISTRICT_MARKET.equals(districtType))
                || (type == CityType.KINGDOM && CityDistrictModule.DISTRICT_FARM.equals(districtType))
                || (type == CityType.CITADEL && CityDistrictModule.DISTRICT_FORT.equals(districtType));
        if (matches) {
            return Math.max(1, (int) Math.round(clamped * 0.75));
        }
        return clamped;
    }

    public static int applyRecruitDiscount(CityType type, int baseCost) {
        int clamped = Math.max(1, baseCost);
        if (type == CityType.FREE_CITY) {
            return Math.max(1, (int) Math.round(clamped * 0.80));
        }
        return clamped;
    }

    public static int applyIncomeBonus(CityType type, int baseIncome) {
        int clamped = Math.max(1, baseIncome);
        if (type == CityType.SULTANATE) {
            return Math.max(1, (int) Math.round(clamped * 1.15));
        }
        return clamped;
    }

    public static int applyQuestRewardBonus(CityType type, int baseReward) {
        int clamped = Math.max(1, baseReward);
        if (type == CityType.KINGDOM) {
            return Math.max(1, (int) Math.round(clamped * 1.25));
        }
        return clamped;
    }

    public static int getBonusHappiness(CityType type) {
        return type == CityType.REPUBLIC ? 10 : 0;
    }

    public static int getBonusVillagerCap(CityType type) {
        return type == CityType.REPUBLIC ? 2 : 0;
    }

    public static int getBonusGuardCap(CityType type) {
        return type == CityType.CITADEL ? 1 : 0;
    }

    public static int getBonusMaxVassals(CityType type) {
        return type == CityType.EMPIRE ? 1 : 0;
    }

    public static double getGuardDamage(CityType type) {
        return type == CityType.CITADEL ? 6.0 : 4.5;
    }

    public static boolean hasFreeVisits(CityType type) {
        return type == CityType.FREE_CITY;
    }
}
