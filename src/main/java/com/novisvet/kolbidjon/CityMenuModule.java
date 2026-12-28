package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Interactive chest GUI for Cities 3.0 (/city, /город, /city menu).
 */
public class CityMenuModule implements Listener {

    public enum MenuKind {
        NO_CITY,
        CREATE_TYPE,
        MAIN,
        DISTRICTS,
        CITIES,
        STYLE,
        DIPLOMACY
    }

    public static final class CityMenuHolder implements InventoryHolder {
        private final MenuKind kind;
        private final String cityId;
        private final String pendingCityName;
        private final Map<Integer, String> slotData = new HashMap<>();
        private Inventory inventory;

        public CityMenuHolder(MenuKind kind, String cityId, String pendingCityName) {
            this.kind = kind;
            this.cityId = cityId;
            this.pendingCityName = pendingCityName;
        }

        public MenuKind getKind() { return kind; }
        public String getCityId() { return cityId; }
        public String getPendingCityName() { return pendingCityName; }
        public Map<Integer, String> getSlotData() { return slotData; }

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final KolbidjonPlugin plugin;
    private final SultanateModule sultanate;
    private final CityDistrictModule districts;
    private final CityDiplomacyAndEventsModule diplomacy;

    public CityMenuModule(KolbidjonPlugin plugin,
                          SultanateModule sultanate,
                          CityDistrictModule districts,
                          CityDiplomacyAndEventsModule diplomacy) {
        this.plugin = plugin;
        this.sultanate = sultanate;
        this.districts = districts;
        this.diplomacy = diplomacy;
    }

    public void openSmartMenu(Player player) {
        String cityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (cityId == null) {
            openNoCityMenu(player);
        } else {
            openMainMenu(player, cityId);
        }
    }

    public void openNoCityMenu(Player player) {
        CityMenuHolder holder = new CityMenuHolder(MenuKind.NO_CITY, null, null);
        Inventory inv = Bukkit.createInventory(holder, 27, "§6§lГорода мира — Меню");
        holder.setInventory(inv);
        fillBorder(inv, Material.GRAY_STAINED_GLASS_PANE);

        inv.setItem(11, makeItem(
                Material.BELL,
                "§6§lОсновать свой город",
                "§7Выберите один из §e6 типов государств§7:",
                "§6• Султанат §7| §bКоролевство §7| §aРеспублика",
                "§e• Вольный город §7| §9Цитадель §7| §5Империя",
                "",
                "§7Нажмите, чтобы посмотреть все типы!",
                "§8Или сразу: §f/city create <Название> [тип]"
        ));

        int totalCities = sultanate.getAllCityIds().size();
        inv.setItem(15, makeItem(
                Material.COMPASS,
                "§b§lГорода сервера §7(" + totalCities + ")",
                "§7Посмотрите существующие города,",
                "§7посетите их или вступите по приглашению.",
                "",
                "§aНажмите, чтобы открыть список!"
        ));

        inv.setItem(22, makeItem(
                Material.BOOK,
                "§e§lСправка по командам",
                "§7Вывести краткий список команд в чат."
        ));

        player.openInventory(inv);
    }

    public void openCreateTypeMenu(Player player, String pendingName) {
        String title = (pendingName != null && !pendingName.isBlank())
                ? "§6§lТип для «" + truncate(pendingName, 16) + "»"
                : "§6§lВыберите тип государства";
        CityMenuHolder holder = new CityMenuHolder(MenuKind.CREATE_TYPE, null, pendingName);
        Inventory inv = Bukkit.createInventory(holder, 27, title);
        holder.setInventory(inv);
        fillBorder(inv, Material.BLACK_STAINED_GLASS_PANE);

        int[] slots = {10, 11, 12, 14, 15, 16};
        CityGovernance.CityType[] types = CityGovernance.CityType.values();
        for (int i = 0; i < types.length && i < slots.length; i++) {
            CityGovernance.CityType type = types[i];
            holder.getSlotData().put(slots[i], type.getId());
            List<String> lore = new ArrayList<>();
            lore.add("§7Правитель: " + type.getDefaultColor() + type.getRulerTitle()
                    + " §8| §7Зам: §f" + type.getDeputyTitle());
            lore.add("§7Стража: §f" + type.getGuardLabel());
            lore.add("§7Рост: §8" + type.getLevelTitle(1) + " → " + type.getLevelTitle(5));
            lore.add("");
            lore.add("§aБонус: §f" + type.getBonusDescription());
            lore.add("");
            if (pendingName != null && !pendingName.isBlank()) {
                lore.add("§e▶ Клик — основать «" + pendingName + "»!");
            } else {
                lore.add("§e▶ Клик — получить команду создания");
            }
            inv.setItem(slots[i], makeItem(
                    type.getIcon(),
                    type.getDefaultColor() + "§l" + type.getDisplayName(),
                    lore.toArray(new String[0])
            ));
        }

        inv.setItem(22, makeItem(Material.ARROW, "§7← Назад", "§8Вернуться в меню"));
        player.openInventory(inv);
    }

    public void openMainMenu(Player player, String cityId) {
        CityGovernance.CityType type = sultanate.getCityType(cityId);
        String color = sultanate.getCityColor(cityId);
        String cityName = sultanate.getCityDisplayName(cityId);
        String typeLabel = sultanate.getCityTypeLabel(cityId);
        String motto = sultanate.getCityMotto(cityId);
        int level = diplomacy != null ? diplomacy.getCityLevel(cityId) : 1;
        String levelTitle = diplomacy != null ? diplomacy.getCityLevelTitle(cityId, level) : type.getLevelTitle(level);
        int treasury = sultanate.getCityTreasury(cityId);
        int chunks = sultanate.getCityChunkCount(cityId);
        int nextChunkPrice = sultanate.getNextChunkPrice(cityId);
        int villagers = sultanate.getCityVillagerCount(cityId);
        int villagerCap = sultanate.getCityVillagerCap(cityId);
        int beds = sultanate.getCityBedCount(cityId);
        int growthLimit = sultanate.getCityNaturalGrowthLimit(cityId);
        int recruitCost = sultanate.getVillagerRecruitCost(cityId);
        int distinctDistricts = districts != null ? districts.getDistinctDistrictCount(cityId) : 0;
        CityDistrictModule.HappinessBreakdown hBreakdown = districts != null
                ? districts.getHappinessBreakdown(cityId)
                : CityDistrictModule.calculateHappinessBreakdown(
                        0, 0, villagers, beds, treasury, false, CityGovernance.getBonusHappiness(type),
                        sultanate.getCityAverageSatiety(cityId), sultanate.getCityAvailableFoodCount(cityId));
        int happiness = hBreakdown.total();
        int growthCooldown = sultanate.getNaturalGrowthRemainingCooldownMinutes(cityId, happiness);
        int trust = plugin.getConfig().getInt("cities." + cityId + ".trust", 50);
        boolean isManager = sultanate.isCityManager(cityId, player.getUniqueId());
        String growthLine = SultanateModule.formatGrowthStatusLine(
                sultanate.isNaturalGrowthEnabled(), villagers, beds, growthLimit, trust, happiness, growthCooldown);

        CityMenuHolder holder = new CityMenuHolder(MenuKind.MAIN, cityId, null);
        Inventory inv = Bukkit.createInventory(holder, 54, color + "§l" + truncate(cityName, 22) + " §8• Меню");
        holder.setInventory(inv);
        fillBorder(inv, glassForColor(color));

        // Slot 4: City Passport
        List<String> passportLore = new ArrayList<>();
        passportLore.add("§7Форма правления: " + color + typeLabel + " §8(" + type.getDisplayName() + ")");
        passportLore.add("§7Уровень: §e" + level + " §7(" + levelTitle + ")");
        passportLore.add("§7Ваша роль: §e" + sultanate.getPlayerRoleLabel(player, cityId));
        if (!motto.isEmpty()) {
            passportLore.add("§7Девиз: §f«" + motto + "»");
        }
        passportLore.add("");
        passportLore.add("§7Счастье: " + CityDistrictModule.happinessColorCode(happiness) + happiness + "% §7("
                + CityDistrictModule.happinessTierLabel(happiness) + "§7) §8| §eДоверие: §f" + trust);
        passportLore.add("§2Казна: §a" + treasury + " изумр. §8| §bРайонов: §f" + distinctDistricts);
        passportLore.add("§bЧанки: §f" + chunks + " §8| §eЖители: §f" + villagers + "/" + villagerCap);
        String foodColor = hBreakdown.avgSatiety() >= 60 ? "§a" : (hBreakdown.avgSatiety() >= 30 ? "§e" : "§c");
        String foodSourceHint = CityDistrictModule.formatFoodSourceHint(sultanate.hasCityBarn(cityId), hBreakdown.foodStock());
        passportLore.add("§dКровати: §f" + beds + " §8| " + growthLine);
        passportLore.add("§6Питание: " + foodColor + hBreakdown.avgSatiety() + "% §8(запас: §f" + hBreakdown.foodStock() + " еды§8)");
        passportLore.add(foodSourceHint);
        passportLore.add("");
        passportLore.add("§aБонус типа: §f" + type.getBonusDescription());
        passportLore.add("§6Перк уровня: §f" + CityDiplomacyAndEventsModule.levelPerkDescription(level));
        if (diplomacy != null) {
            passportLore.add("§7" + diplomacy.getCityLevelProgressLine(cityId));
        }
        if (level >= 2) {
            passportLore.add("§e▶ Клик — получить Знамя города");
        }
        inv.setItem(4, makeItem(type.getIcon(), color + "§l" + cityName, passportLore.toArray(new String[0])));

        // Slot 13: Dedicated City Happiness Breakdown Button (directly under Passport)
        List<String> happinessLore = new ArrayList<>();
        happinessLore.add(CityDistrictModule.formatHappinessBar(happiness) + " " + CityDistrictModule.happinessTierLabel(happiness));
        happinessLore.add("");
        happinessLore.add("§eИз чего складывается:");
        happinessLore.addAll(CityDistrictModule.formatHappinessBreakdownLines(hBreakdown));
        happinessLore.add(foodSourceHint);
        happinessLore.add("");
        happinessLore.add("§aАктивные эффекты:");
        happinessLore.addAll(CityDistrictModule.formatHappinessActivePerks(happiness));
        happinessLore.add(CityDistrictModule.formatNextHappinessThreshold(happiness));
        if (hBreakdown.food() < 0) {
            happinessLore.add("§c⚠ Жители голодают! Положите еду в /city setbarn или сундук Фермера");
        }
        happinessLore.add("");
        happinessLore.add("§e▶ Клик — подробный разбор и советы в чат");
        inv.setItem(13, makeItem(
                Material.SUNFLOWER,
                CityDistrictModule.happinessColorCode(happiness) + "§lСчастье города: " + happiness + "%",
                happinessLore.toArray(new String[0])
        ));

        // Slot 19: Map & Surveyor
        inv.setItem(19, makeItem(
                Material.FILLED_MAP,
                "§b§lКарта чанков и Межевание",
                "§7Интерактивная карта территории (9×5)",
                "§7с покупкой чанков в 1 клик, а также",
                "§6Карта межевания §7в руку (живая 2D-карта",
                "§7+ красивая 3D-подсветка чанков!).",
                "",
                "§e▶ ЛКМ — открыть интерактивную карту",
                "§a▶ ПКМ — взять «Карту межевания» в руку"
        ));

        // Slot 20: Buy current chunk
        Chunk here = player.getLocation().getChunk();
        String hereOwner = sultanate.findCityAtChunk(here);
        boolean adjacent = hereOwner == null && sultanate.isChunkAdjacentToCity(cityId, here.getWorld(), here.getX(), here.getZ());
        String chunkStatus;
        if (cityId.equals(hereOwner)) {
            chunkStatus = "§aЭтот чанк уже ваш";
        } else if (hereOwner != null) {
            chunkStatus = "§cЗанят городом «" + sultanate.getCityDisplayName(hereOwner) + "»";
        } else if (adjacent) {
            chunkStatus = "§aСвободен и примыкает к городу!";
        } else {
            chunkStatus = "§7Не примыкает к границе города";
        }
        inv.setItem(20, makeItem(
                Material.GRASS_BLOCK,
                "§a§lКупить текущий чанк",
                "§7Статус: " + chunkStatus,
                "§7Цена: §e" + nextChunkPrice + " изумр. §8(казна + инвентарь)",
                "§7Всего чанков: §f" + chunks,
                "",
                isManager ? "§e▶ Клик — купить этот чанк" : "§8Только руководство города"
        ));

        // Slot 21: Districts submenu
        String currentDist = districts != null
                ? districts.getDistrictDisplayName(districts.getChunkDistrict(cityId, sultanate.getChunkKey(here)))
                : "Обычный чанк";
        inv.setItem(21, makeItem(
                Material.BRICKS,
                "§6§lРайоны города",
                "§7Текущий чанк: §f" + currentDist,
                "§7Уникальных районов: §b" + distinctDistricts + "/6",
                "",
                "§7Назначайте специализацию чанков:",
                "§7Жилой, Ферма, Базар, Мастерская, Крепость, Парк.",
                "",
                "§e▶ Клик — открыть выбор района"
        ));

        // Slot 22: Treasury
        inv.setItem(22, makeItem(
                Material.EMERALD_BLOCK,
                "§2§lКазна города: §a" + treasury + " изумр.",
                "§7Из казны автоматически оплачиваются",
                "§7чанки, районы, жители и стража.",
                "",
                "§aЛКМ §7— вложить §e10 изумр.",
                "§aПКМ §7— вложить §eвсе изумруды",
                isManager ? "§cShift+ПКМ §7— снять §e10 изумр." : "§8Снимать может только руководство"
        ));

        // Slot 23: Villagers
        inv.setItem(23, makeItem(
                Material.VILLAGER_SPAWN_EGG,
                "§e§lНанять жителя §7(" + villagers + "/" + villagerCap + ")",
                "§7Жители: §f" + villagers + "/" + villagerCap + " §8| §dКровати: §f" + beds,
                "§7Бесплатный рост: " + growthLine,
                "§7Мгновенный найм: §e" + recruitCost + " изумр. §8(сразу, без ожидания)",
                "§7Культура: §f" + type.getDisplayName() + " §7+ редкая профессия.",
                "",
                "§e▶ Клик — нанять жителя рядом"
        ));

        // Slot 24: Guard Golems 2.0
        int guardCap = districts != null ? districts.getCityGuardCap(cityId) : 1;
        int guardCount = plugin.getCityGuardModule() != null ? plugin.getCityGuardModule().countCityGuards(cityId) : 0;
        int guardCost = districts != null ? districts.getGuardCost() : 20;
        inv.setItem(24, makeItem(
                Material.IRON_CHESTPLATE,
                "§9§lСтража города (" + type.getGuardLabel() + ")",
                "§7Управление Железными Стражами города:",
                "§7посты по координатам, патруль границ и железо.",
                "§7Гарнизон: §e" + guardCount + "/" + guardCap + " §8(увеличивается «Крепостью»)",
                "§7Найм нового: §e" + guardCost + " изумр.",
                "",
                "§e▶ Клик — открыть меню стражи"
        ));

        // Slot 25: Quest
        CityDiplomacyAndEventsModule.QuestSpec quest = diplomacy != null ? diplomacy.getActiveQuestSummary(cityId) : null;
        if (quest != null) {
            int have = countMaterial(player, quest.material());
            int reward = diplomacy.getEffectiveQuestReward(cityId, quest.rewardEmeralds());
            boolean ready = have >= quest.amount();
            inv.setItem(25, makeItem(
                    quest.material(),
                    "§d§lГородской заказ",
                    "§7Нужно: §e" + quest.russianLabel() + " ×" + quest.amount(),
                    "§7У вас в инвентаре: " + (ready ? "§a" : "§c") + have + "/" + quest.amount(),
                    "§7Награда: §a+" + reward + " изумр. в казну §8+ 25 опыта",
                    "",
                    ready ? "§a▶ Клик — сдать заказ!" : "§7Соберите ресурсы и нажмите сюда"
            ));
        }

        // Slot 30: Passports & Migration (CityMigrationModule)
        CityMigrationModule mig = plugin.getCityMigrationModule();
        if (mig != null) {
            CityMigrationModule.CityMigrationSummary ms = mig.getCityMigrationSummary(cityId);
            List<String> migLore = new ArrayList<>();
            migLore.add("§aГраждан: §f" + ms.citizens() + " §8| §eМигрантов: §f" + ms.migrants() + " §8| §cНелегалов: §f" + ms.illegals());
            migLore.add("§7В зоне риска: " + (ms.atRisk() > 0 ? "§c" + ms.atRisk() : "§a0")
                    + (ms.pendingArrivals() > 0 ? " §8| §bВ пути: §f" + ms.pendingArrivals() : ""));
            migLore.add("§7ПКМ бумагой — паспорт, Shift+ПКМ — выдать");
            migLore.add("");
            migLore.add("§e▶ Клик — открыть сводку (/city migrants)");
            inv.setItem(30, makeItem(
                    Material.PAPER,
                    "§e§lПаспорта и Миграция",
                    migLore.toArray(new String[0])
            ));
        }

        // Slot 31: Members & Diplomacy submenu
        inv.setItem(31, makeItem(
                Material.PLAYER_HEAD,
                "§d§lУчастники и Союзы",
                "§7Посмотреть состав города и управлять",
                "§7союзами с другими государствами в 1 клик.",
                "",
                "§e▶ Клик — открыть дипломатию"
        ));

        // Bottom row actions
        inv.setItem(39, makeItem(
                Material.COMPASS,
                "§b§lГорода мира",
                "§7Список всех государств на сервере,",
                "§7союзы и координаты городов.",
                "",
                "§e▶ Клик — открыть список городов"
        ));

        CityAnthemModule anthemMod = plugin.getCityAnthemModule();
        CityAnthemModule.AnthemTrack currentAnthem = anthemMod != null ? anthemMod.getCityAnthem(cityId) : null;
        boolean anthemPlaying = anthemMod != null && anthemMod.isCityAnthemPlaying(cityId);
        inv.setItem(40, makeItem(
                Material.JUKEBOX,
                "§6§l♪ Гимн города",
                "§7Текущий гимн: " + (currentAnthem != null ? "§a" + currentAnthem.title() : "§cНе выбран"),
                "§7Статус: " + (anthemPlaying ? "§e♪ Играет сейчас!" : "§712 гимнов без модов"),
                "§7Кнопка в центре, именная пластинка,",
                "§7превью 12с и победный салют после Штурма!",
                "",
                "§6▶ Клик — открыть меню гимнов"
        ));

        inv.setItem(41, makeItem(
                Material.LOOM,
                color + "§lСтиль и форма правления",
                "§7Сменить тип государства, цвет города,",
                "§7настроить титул и девиз.",
                "§7Смена типа: §e" + (sultanate.getTypeChangeCost(cityId) == 0 ? "Бесплатно (1 раз)" : sultanate.getTypeChangeCost(cityId) + " изумр."),
                "",
                isManager ? "§e▶ Клик — открыть настройки стиля" : "§8Только правитель города"
        ));

        inv.setItem(49, makeItem(
                Material.BOOK,
                "§7§lВсе команды (/city help)",
                "§7Вывести подробный список команд в чат."
        ));

        player.openInventory(inv);
    }

    public void openDistrictsMenu(Player player, String cityId) {
        CityMenuHolder holder = new CityMenuHolder(MenuKind.DISTRICTS, cityId, null);
        Inventory inv = Bukkit.createInventory(holder, 27, "§6§lРайоны города — Выбор");
        holder.setInventory(inv);
        fillBorder(inv, Material.GRAY_STAINED_GLASS_PANE);

        Chunk here = player.getLocation().getChunk();
        String current = districts.getChunkDistrict(cityId, sultanate.getChunkKey(here));
        boolean passiveIncome = plugin.getConfig().getBoolean("cities.passive-income-enabled", false);

        addDistrictButton(inv, holder, 10, cityId, CityDistrictModule.DISTRICT_RESIDENTIAL, Material.RED_BED,
                "§e§lЖилой квартал", "+2 к лимиту жителей" + (passiveIncome ? " и +1 к доходу" : " (+5% счастья за новый тип)"), current);
        addDistrictButton(inv, holder, 11, cityId, CityDistrictModule.DISTRICT_FARM, Material.WHEAT,
                "§a§lФерма", "Ускоренный рост культур и +40% бонус-урожай" + (passiveIncome ? " (+2 доход)" : ""), current);
        addDistrictButton(inv, holder, 12, cityId, CityDistrictModule.DISTRICT_MARKET, Material.EMERALD,
                "§6§lБазар", "Герой деревни I при счастье ≥60%" + (passiveIncome ? " и +3 к доходу" : " (+5% счастья за новый тип)"), current);
        addDistrictButton(inv, holder, 13, cityId, CityDistrictModule.DISTRICT_WORKSHOP, Material.ANVIL,
                "§b§lМастерская", "Спешка I для горожан в этом чанке", current);
        addDistrictButton(inv, holder, 14, cityId, CityDistrictModule.DISTRICT_FORT, Material.SHIELD,
                "§9§lКрепость", "+1 к лимиту стражей, анти-спавн мобов, Сопротивление I", current);
        addDistrictButton(inv, holder, 15, cityId, CityDistrictModule.DISTRICT_PARK, Material.OAK_SAPLING,
                "§2§lПарк", "+5% к счастью (до +15%), Скорость I и Регенерация I", current);

        holder.getSlotData().put(16, CityDistrictModule.DISTRICT_NONE);
        inv.setItem(16, makeItem(
                Material.BARRIER,
                "§c§lСбросить район",
                "§7Вернуть чанк в статус «Обычный чанк».",
                "§7Цена: §aбесплатно",
                "",
                "§e▶ Клик — сбросить"
        ));

        inv.setItem(22, makeItem(Material.ARROW, "§7← Назад в меню города", "§8Вернуться"));
        player.openInventory(inv);
    }

    private void addDistrictButton(Inventory inv, CityMenuHolder holder, int slot, String cityId,
                                   String districtId, Material icon, String title, String effect, String current) {
        holder.getSlotData().put(slot, districtId);
        int cost = districts.getDistrictCost(cityId, districtId);
        boolean active = districtId.equals(current);
        inv.setItem(slot, makeItem(
                icon,
                title + (active ? " §a✔" : ""),
                "§7Эффект: §f" + effect,
                "§7Цена: §e" + cost + " изумр.",
                "",
                active ? "§aУже установлен в этом чанке" : "§e▶ Клик — назначить текущему чанку"
        ));
    }

    public void openCitiesListMenu(Player player) {
        String ownCity = sultanate.getPlayerCityId(player.getUniqueId());
        Set<String> allIds = sultanate.getAllCityIds();
        int size = allIds.size() <= 7 ? 27 : 54;
        CityMenuHolder holder = new CityMenuHolder(MenuKind.CITIES, ownCity, null);
        Inventory inv = Bukkit.createInventory(holder, size, "§b§lГорода мира §7(" + allIds.size() + ")");
        holder.setInventory(inv);
        fillBorder(inv, Material.LIGHT_BLUE_STAINED_GLASS_PANE);

        int slot = 10;
        for (String cid : allIds) {
            if (slot % 9 == 0) slot++;
            if (slot % 9 == 8) slot += 2;
            if (slot >= size - 9) break;

            CityGovernance.CityType type = sultanate.getCityType(cid);
            String color = sultanate.getCityColor(cid);
            String name = sultanate.getCityDisplayName(cid);
            String typeLabel = sultanate.getCityTypeLabel(cid);
            String motto = sultanate.getCityMotto(cid);
            int level = diplomacy != null ? diplomacy.getCityLevel(cid) : 1;
            String levelTitle = diplomacy != null ? diplomacy.getCityLevelTitle(cid, level) : type.getLevelTitle(level);
            int chunks = sultanate.getCityChunkCount(cid);
            int villagers = sultanate.getCityVillagerCount(cid);
            boolean isMine = cid.equals(ownCity);
            boolean allied = ownCity != null && diplomacy != null && diplomacy.areAllies(ownCity, cid);
            int fee = diplomacy != null ? diplomacy.getVisitFee(ownCity, cid) : 4;

            List<String> lore = new ArrayList<>();
            lore.add("§7Государство: " + color + typeLabel + " §8• " + levelTitle + " (Ур. " + level + ")");
            if (!motto.isEmpty()) {
                lore.add("§7Девиз: §f«" + motto + "»");
            }
            lore.add("§bЧанки: §f" + chunks + " §8| §eЖители: §f" + villagers);
            org.bukkit.Location cLoc = sultanate.getCityCenter(cid);
            if (cLoc != null) {
                lore.add("§7Координаты: §fX: " + cLoc.getBlockX() + ", Z: " + cLoc.getBlockZ());
            }
            if (isMine) {
                lore.add("§a★ Это ваш город");
            } else if (allied) {
                lore.add("§d✦ Союзный город");
            }
            lore.add("§e▶ Клик — показать координаты в чат");

            holder.getSlotData().put(slot, cid);
            inv.setItem(slot, makeItem(type.getIcon(), color + "§l" + name, lore.toArray(new String[0])));
            slot++;
        }

        inv.setItem(size - 5, makeItem(Material.ARROW, "§7← Назад", "§8Вернуться"));
        player.openInventory(inv);
    }

    public void openStyleMenu(Player player, String cityId) {
        CityGovernance.CityType currentType = sultanate.getCityType(cityId);
        String currentColor = sultanate.getCityColor(cityId);
        int changeCost = sultanate.getTypeChangeCost(cityId);

        CityMenuHolder holder = new CityMenuHolder(MenuKind.STYLE, cityId, null);
        Inventory inv = Bukkit.createInventory(holder, 45, "§6§lСтиль и форма правления");
        holder.setInventory(inv);
        fillBorder(inv, Material.GRAY_STAINED_GLASS_PANE);

        int[] typeSlots = {10, 11, 12, 14, 15, 16};
        CityGovernance.CityType[] types = CityGovernance.CityType.values();
        for (int i = 0; i < types.length && i < typeSlots.length; i++) {
            CityGovernance.CityType type = types[i];
            boolean selected = type == currentType;
            holder.getSlotData().put(typeSlots[i], "type:" + type.getId());
            inv.setItem(typeSlots[i], makeItem(
                    type.getIcon(),
                    type.getDefaultColor() + "§l" + type.getDisplayName() + (selected ? " §a✔" : ""),
                    "§7Правитель: §f" + type.getRulerTitle() + " §8| §7Стража: §f" + type.getGuardLabel(),
                    "§aБонус: §f" + type.getBonusDescription(),
                    "",
                    selected ? "§aТекущая форма правления"
                            : "§e▶ Клик — сменить (" + (changeCost == 0 ? "§aбесплатно§e" : changeCost + " изумр.") + ")"
            ));
        }

        int[] colorSlots = {28, 29, 30, 31, 32, 33, 34};
        for (int i = 0; i < colorSlots.length && i < CityGovernance.COLOR_PALETTE.size(); i++) {
            CityGovernance.ColorOption opt = CityGovernance.COLOR_PALETTE.get(i);
            boolean selected = opt.code().equals(currentColor);
            holder.getSlotData().put(colorSlots[i], "color:" + opt.id());
            inv.setItem(colorSlots[i], makeItem(
                    opt.icon(),
                    opt.code() + "§lЦвет: " + opt.russianName() + (selected ? " §a✔" : ""),
                    "§7Меняет цвет баннера, меню и",
                    "§7сообщений вашего города.",
                    "",
                    selected ? "§aАктивный цвет" : "§e▶ Клик — выбрать цвет (бесплатно)"
            ));
        }

        inv.setItem(40, makeItem(Material.ARROW, "§7← Назад в меню города",
                "§7Дополнительно в чат:",
                "§f/city title <свой титул>",
                "§f/city motto <девиз>",
                "§f/city rename <новое имя>"));

        player.openInventory(inv);
    }

    public void openDiplomacyMenu(Player player, String cityId) {
        CityMenuHolder holder = new CityMenuHolder(MenuKind.DIPLOMACY, cityId, null);
        Inventory inv = Bukkit.createInventory(holder, 27, "§d§lУчастники и Союзы");
        holder.setInventory(inv);
        fillBorder(inv, Material.MAGENTA_STAINED_GLASS_PANE);

        List<String> memberLore = new ArrayList<>();
        org.bukkit.configuration.ConfigurationSection roles = plugin.getConfig().getConfigurationSection("cities." + cityId + ".roles");
        CityGovernance.CityType myType = sultanate.getCityType(cityId);
        if (roles != null) {
            for (String uidStr : roles.getKeys(false)) {
                try {
                    UUID uid = UUID.fromString(uidStr);
                    String pName = Bukkit.getOfflinePlayer(uid).getName();
                    if (pName == null) pName = uidStr.substring(0, 8);
                    String rLabel = myType.formatRole(roles.getString(uidStr, "CITIZEN"));
                    boolean online = Bukkit.getPlayer(uid) != null;
                    memberLore.add((online ? "§a● " : "§7○ ") + "§f" + pName + " §8— §e" + rLabel);
                } catch (IllegalArgumentException ignored) {}
            }
        }
        memberLore.add("");
        memberLore.add("§7Пригласить друга: §f/city invite <ник>");
        memberLore.add("§7Назначить роль: §f/city role <ник> deputy");
        inv.setItem(10, makeItem(Material.PLAYER_HEAD, "§e§lЖители города", memberLore.toArray(new String[0])));

        int slot = 12;
        boolean isManager = sultanate.isCityManager(cityId, player.getUniqueId());
        for (String otherId : sultanate.getAllCityIds()) {
            if (otherId.equals(cityId) || slot > 16) continue;
            boolean allied = diplomacy != null && diplomacy.areAllies(cityId, otherId);
            String otherName = sultanate.getCityDisplayName(otherId);
            String otherColor = sultanate.getCityColor(otherId);
            holder.getSlotData().put(slot, (allied ? "neutral:" : "ally:") + otherName);
            inv.setItem(slot, makeItem(
                    allied ? Material.LIME_BANNER : Material.WHITE_BANNER,
                    otherColor + "§l" + otherName + (allied ? " §a[СОЮЗ]" : " §7[Нейтрал]"),
                    allied ? "§a+15% к доходу казны, без PvP, бесплатные визиты" : "§7Заключите союз для +15% дохода и бесплатных визитов",
                    "",
                    isManager ? (allied ? "§c▶ Клик — разорвать союз" : "§a▶ Клик — предложить/принять союз") : "§8Только руководство города"
            ));
            slot++;
        }

        inv.setItem(22, makeItem(Material.ARROW, "§7← Назад в меню города", "§8Вернуться"));
        player.openInventory(inv);
    }

    private Material bannerForColor(String code) {
        if (code == null) return Material.ORANGE_BANNER;
        return switch (code) {
            case "§b" -> Material.LIGHT_BLUE_BANNER;
            case "§a" -> Material.LIME_BANNER;
            case "§e" -> Material.YELLOW_BANNER;
            case "§9" -> Material.BLUE_BANNER;
            case "§5" -> Material.PURPLE_BANNER;
            case "§c" -> Material.RED_BANNER;
            case "§d" -> Material.PINK_BANNER;
            case "§f" -> Material.WHITE_BANNER;
            default -> Material.ORANGE_BANNER;
        };
    }

    // --- Event Handling ---

    @EventHandler(priority = EventPriority.HIGH)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof CityMenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }

        int slot = event.getRawSlot();
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR || clicked.getType().name().endsWith("STAINED_GLASS_PANE")) {
            return;
        }

        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.15f);

        switch (holder.getKind()) {
            case NO_CITY -> handleNoCityClick(player, slot);
            case CREATE_TYPE -> handleCreateTypeClick(player, holder, slot);
            case MAIN -> handleMainClick(player, holder, slot, event.getClick());
            case DISTRICTS -> handleDistrictClick(player, holder, slot);
            case CITIES -> handleCitiesClick(player, holder, slot);
            case STYLE -> handleStyleClick(player, holder, slot);
            case DIPLOMACY -> handleDiplomacyClick(player, holder, slot);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof CityMenuHolder) {
            event.setCancelled(true);
        }
    }

    private void handleNoCityClick(Player player, int slot) {
        if (slot == 11) {
            openCreateTypeMenu(player, null);
        } else if (slot == 15) {
            openCitiesListMenu(player);
        } else if (slot == 22) {
            player.closeInventory();
            sultanate.handleCommand(player, new String[]{"help"});
        }
    }

    private void handleCreateTypeClick(Player player, CityMenuHolder holder, int slot) {
        if (slot == 22) {
            openNoCityMenu(player);
            return;
        }
        String typeId = holder.getSlotData().get(slot);
        if (typeId == null) return;
        CityGovernance.CityType type = CityGovernance.parseType(typeId);
        if (type == null) return;

        player.closeInventory();
        String pendingName = holder.getPendingCityName();
        if (pendingName != null && !pendingName.isBlank()) {
            sultanate.createCity(player, pendingName, type);
        } else {
            player.sendMessage(type.getDefaultColor() + "§l[" + type.getDisplayName() + "] §fОтличный выбор!");
            player.sendMessage("§7Введите команду с названием вашего города:");
            player.sendMessage("§e/city create <Название> " + type.getId());
        }
    }

    private void handleMainClick(Player player, CityMenuHolder holder, int slot, ClickType click) {
        String cityId = holder.getCityId();
        if (cityId == null || !sultanate.isCityMember(cityId, player.getUniqueId())) {
            player.closeInventory();
            return;
        }
        switch (slot) {
            case 4 -> {
                int level = diplomacy != null ? diplomacy.getCityLevel(cityId) : 1;
                if (level >= 2) {
                    String color = sultanate.getCityColor(cityId);
                    ItemStack banner = makeItem(
                            bannerForColor(color),
                            color + "§lЗнамя «" + sultanate.getCityDisplayName(cityId) + "»",
                            "§7Государство: " + color + sultanate.getCityTypeLabel(cityId),
                            "§7Символ города уровня " + level + "+"
                    );
                    player.getInventory().addItem(banner);
                    player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.8f, 1.1f);
                    player.sendMessage("§a[Город] §fВы получили " + color + "Знамя города§f!");
                }
            }
            case 13 -> {
                player.closeInventory();
                if (districts != null) {
                    districts.handleHappinessCommand(player);
                }
            }
            case 19 -> {
                if (click == ClickType.RIGHT && plugin.getCitySurveyorModule() != null) {
                    player.closeInventory();
                    plugin.getCitySurveyorModule().giveSurveyorItem(player);
                } else if (plugin.getCitySurveyorModule() != null) {
                    plugin.getCitySurveyorModule().openChunkMapGui(player);
                } else {
                    player.closeInventory();
                    sultanate.handleCommand(player, new String[]{"map"});
                }
            }
            case 20 -> {
                sultanate.handleCommand(player, new String[]{"buychunk"});
                openMainMenu(player, cityId);
            }
            case 21 -> openDistrictsMenu(player, cityId);
            case 22 -> {
                if (click == ClickType.RIGHT) {
                    int all = countMaterial(player, Material.EMERALD);
                    if (all > 0) {
                        sultanate.handleCommand(player, new String[]{"deposit", String.valueOf(all)});
                    } else {
                        player.sendMessage("§c[Казна] §fУ вас нет изумрудов в инвентаре.");
                    }
                } else if (click == ClickType.SHIFT_RIGHT) {
                    sultanate.handleCommand(player, new String[]{"withdraw", "10"});
                } else {
                    sultanate.handleCommand(player, new String[]{"deposit", "10"});
                }
                openMainMenu(player, cityId);
            }
            case 23 -> {
                sultanate.handleCommand(player, new String[]{"recruit"});
                openMainMenu(player, cityId);
            }
            case 24 -> {
                if (plugin.getCityGuardModule() != null) {
                    plugin.getCityGuardModule().openCityGuardsMenu(player, cityId);
                } else {
                    sultanate.handleCommand(player, new String[]{"guard"});
                    openMainMenu(player, cityId);
                }
            }
            case 25 -> {
                sultanate.handleCommand(player, new String[]{"quest", "turnin"});
                openMainMenu(player, cityId);
            }
            case 30 -> {
                player.closeInventory();
                if (plugin.getCityMigrationModule() != null) {
                    plugin.getCityMigrationModule().handleMigrantsCommand(player, new String[0]);
                }
            }
            case 31 -> openDiplomacyMenu(player, cityId);
            case 39 -> openCitiesListMenu(player);
            case 40 -> {
                if (plugin.getCityAnthemModule() != null) {
                    plugin.getCityAnthemModule().openAnthemMenu(player, cityId);
                }
            }
            case 41 -> {
                if (sultanate.isCityManager(cityId, player.getUniqueId())) {
                    openStyleMenu(player, cityId);
                } else {
                    player.sendMessage("§c[Город] §fМенять стиль и тип может только правитель или заместитель.");
                }
            }
            case 49 -> {
                player.closeInventory();
                sultanate.handleCommand(player, new String[]{"help"});
            }
        }
    }

    private void handleDistrictClick(Player player, CityMenuHolder holder, int slot) {
        String cityId = holder.getCityId();
        if (slot == 22) {
            openMainMenu(player, cityId);
            return;
        }
        String dist = holder.getSlotData().get(slot);
        if (dist == null) return;
        sultanate.handleCommand(player, new String[]{"district", dist});
        openDistrictsMenu(player, cityId);
    }

    private void handleCitiesClick(Player player, CityMenuHolder holder, int slot) {
        int backSlot = holder.getInventory().getSize() - 5;
        if (slot == backSlot) {
            openSmartMenu(player);
            return;
        }
        String targetCityId = holder.getSlotData().get(slot);
        if (targetCityId == null) return;
        player.closeInventory();
        String name = sultanate.getCityDisplayName(targetCityId);
        String color = sultanate.getCityColor(targetCityId);
        org.bukkit.Location center = sultanate.getCityCenter(targetCityId);
        if (center != null) {
            int dist = (center.getWorld() != null && center.getWorld().equals(player.getWorld()))
                    ? (int) Math.round(center.distance(player.getLocation())) : -1;
            String distStr = dist >= 0 ? " §7(~" + dist + " блоков от вас)" : "";
            player.sendMessage(color + "§l[" + name + "] §fКоординаты: §eX: " + center.getBlockX()
                    + ", Y: " + center.getBlockY() + ", Z: " + center.getBlockZ() + distStr);
        } else {
            player.sendMessage("§c[Город] §fУ города «" + name + "» не задан центр.");
        }
    }

    private void handleStyleClick(Player player, CityMenuHolder holder, int slot) {
        String cityId = holder.getCityId();
        if (slot == 40) {
            openMainMenu(player, cityId);
            return;
        }
        String action = holder.getSlotData().get(slot);
        if (action == null) return;
        if (action.startsWith("type:")) {
            CityGovernance.CityType nextType = CityGovernance.parseType(action.substring(5));
            if (nextType != null) {
                sultanate.changeCityType(player, cityId, nextType);
                openStyleMenu(player, cityId);
            }
        } else if (action.startsWith("color:")) {
            CityGovernance.ColorOption opt = CityGovernance.parseColor(action.substring(6));
            if (opt != null) {
                sultanate.changeCityColor(player, cityId, opt);
                openStyleMenu(player, cityId);
            }
        }
    }

    private void handleDiplomacyClick(Player player, CityMenuHolder holder, int slot) {
        String cityId = holder.getCityId();
        if (slot == 22) {
            openMainMenu(player, cityId);
            return;
        }
        String action = holder.getSlotData().get(slot);
        if (action == null) return;
        if (action.startsWith("ally:")) {
            sultanate.handleCommand(player, new String[]{"ally", action.substring(5)});
            openDiplomacyMenu(player, cityId);
        } else if (action.startsWith("neutral:")) {
            sultanate.handleCommand(player, new String[]{"neutral", action.substring(8)});
            openDiplomacyMenu(player, cityId);
        }
    }

    // --- Helpers ---

    private void fillBorder(Inventory inv, Material paneMat) {
        ItemStack pane = makeItem(paneMat, " ");
        int size = inv.getSize();
        int rows = size / 9;
        for (int i = 0; i < size; i++) {
            int r = i / 9;
            int c = i % 9;
            if (r == 0 || r == rows - 1 || c == 0 || c == 8) {
                inv.setItem(i, pane);
            }
        }
    }

    private Material glassForColor(String code) {
        if (code == null) return Material.ORANGE_STAINED_GLASS_PANE;
        return switch (code) {
            case "§b" -> Material.LIGHT_BLUE_STAINED_GLASS_PANE;
            case "§a" -> Material.LIME_STAINED_GLASS_PANE;
            case "§e" -> Material.YELLOW_STAINED_GLASS_PANE;
            case "§9" -> Material.BLUE_STAINED_GLASS_PANE;
            case "§5" -> Material.PURPLE_STAINED_GLASS_PANE;
            case "§c" -> Material.RED_STAINED_GLASS_PANE;
            case "§d" -> Material.PINK_STAINED_GLASS_PANE;
            case "§f" -> Material.WHITE_STAINED_GLASS_PANE;
            default -> Material.ORANGE_STAINED_GLASS_PANE;
        };
    }

    private ItemStack makeItem(Material mat, String name, String... loreLines) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            if (loreLines != null && loreLines.length > 0) {
                meta.setLore(Arrays.asList(loreLines));
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            item.setItemMeta(meta);
        }
        return item;
    }

    private int countMaterial(Player player, Material mat) {
        int total = 0;
        for (ItemStack it : player.getInventory().getContents()) {
            if (it != null && it.getType() == mat) {
                total += it.getAmount();
            }
        }
        return total;
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
