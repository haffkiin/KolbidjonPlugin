package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapCursor;
import org.bukkit.map.MapCursorCollection;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Surveyor's Chunk Map ("Карта межевания"):
 * 1. Live 2D pixel chunk map rendered right on the held FILLED_MAP.
 * 2. Gorgeous 3D chunk cage + city perimeter particles whenever held in main/off hand.
 * 3. Live ActionBar HUD with chunk coordinates, owner, district, and quick-action hints.
 * 4. Interactive 9x5 GUI chunk map with panning, 1-click chunk buying, and district overview.
 */
public class CitySurveyorModule implements Listener {

    public enum ChunkRelation {
        OWN,
        ALLY,
        FOREIGN,
        BUYABLE,
        WILDERNESS
    }

    public static final int MAP_GRID_CHUNKS = 15;
    public static final int MAP_CELL_PX = 8;
    public static final int MAP_BORDER_PX = 4;
    private static final int GUI_WIDTH = 9;
    private static final int GUI_MAP_ROWS = 5;
    private static final int MAX_PAN_CHUNKS = 24;

    public static final class SurveyorMapHolder implements InventoryHolder {
        private final String worldName;
        private final int centerCx;
        private final int centerCz;
        private final int playerCx;
        private final int playerCz;
        private Inventory inventory;

        public SurveyorMapHolder(String worldName, int centerCx, int centerCz, int playerCx, int playerCz) {
            this.worldName = worldName;
            this.centerCx = centerCx;
            this.centerCz = centerCz;
            this.playerCx = playerCx;
            this.playerCz = playerCz;
        }

        public String getWorldName() { return worldName; }
        public int getCenterCx() { return centerCx; }
        public int getCenterCz() { return centerCz; }
        public int getPlayerCx() { return playerCx; }
        public int getPlayerCz() { return playerCz; }

        void setInventory(Inventory inventory) { this.inventory = inventory; }

        @Override
        public Inventory getInventory() { return inventory; }
    }

    private final KolbidjonPlugin plugin;
    private final SultanateModule sultanate;
    private final CityDistrictModule districts;
    private final CityDiplomacyAndEventsModule diplomacy;
    private final CityMenuModule cityMenu;
    private final NamespacedKey surveyorItemKey;
    private final NamespacedKey surveyorRecipeKey;

    private final Map<UUID, Long> interactCooldown = new HashMap<>();
    private final Map<UUID, Long> lastRenderStamp = new HashMap<>();
    private final Map<UUID, String> lastRenderKey = new HashMap<>();
    private final Set<UUID> activeHolders = Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    private MapView sharedMapView;
    private SurveyorMapRenderer sharedRenderer;
    private BukkitTask visualTask;
    private int visualTickCounter = 0;

    public CitySurveyorModule(KolbidjonPlugin plugin,
                              SultanateModule sultanate,
                              CityDistrictModule districts,
                              CityDiplomacyAndEventsModule diplomacy,
                              CityMenuModule cityMenu) {
        this.plugin = plugin;
        this.sultanate = sultanate;
        this.districts = districts;
        this.diplomacy = diplomacy;
        this.cityMenu = cityMenu;
        this.surveyorItemKey = new NamespacedKey(plugin, "city_surveyor_map");
        this.surveyorRecipeKey = new NamespacedKey(plugin, "city_surveyor_map_recipe");
    }

    // --- Pure Static Helpers (unit-tested in CitySurveyorCheck) ---

    public static ChunkRelation classifyChunk(String playerCityId, String chunkOwnerCityId,
                                              boolean isAlly, boolean isAdjacentToPlayerCity) {
        if (chunkOwnerCityId != null) {
            if (playerCityId != null && playerCityId.equals(chunkOwnerCityId)) {
                return ChunkRelation.OWN;
            }
            return isAlly ? ChunkRelation.ALLY : ChunkRelation.FOREIGN;
        }
        if (playerCityId != null && isAdjacentToPlayerCity) {
            return ChunkRelation.BUYABLE;
        }
        return ChunkRelation.WILDERNESS;
    }

    public static int[] rgbForChunk(ChunkRelation relation, String cityColorCode, String districtType) {
        if (relation == null) return new int[]{190, 210, 230};
        return switch (relation) {
            case BUYABLE -> new int[]{50, 255, 110};
            case FOREIGN -> new int[]{245, 65, 65};
            case ALLY -> new int[]{210, 105, 255};
            case WILDERNESS -> new int[]{185, 205, 225};
            case OWN -> {
                if (districtType != null && !CityDistrictModule.DISTRICT_NONE.equals(districtType)) {
                    yield switch (districtType.toLowerCase(Locale.ROOT)) {
                        case CityDistrictModule.DISTRICT_RESIDENTIAL -> new int[]{245, 215, 75};
                        case CityDistrictModule.DISTRICT_FARM -> new int[]{85, 230, 85};
                        case CityDistrictModule.DISTRICT_MARKET -> new int[]{255, 165, 45};
                        case CityDistrictModule.DISTRICT_WORKSHOP -> new int[]{75, 225, 250};
                        case CityDistrictModule.DISTRICT_FORT -> new int[]{80, 130, 255};
                        case CityDistrictModule.DISTRICT_PARK -> new int[]{40, 185, 95};
                        default -> CityDistrictModule.rgbForColorCode(cityColorCode);
                    };
                }
                yield CityDistrictModule.rgbForColorCode(cityColorCode);
            }
        };
    }

    public static int chunkOffsetToPixel(int chunkOffsetFromCenter) {
        int half = MAP_GRID_CHUNKS / 2;
        return MAP_BORDER_PX + (chunkOffsetFromCenter + half) * MAP_CELL_PX;
    }

    public static int guiSlotForOffset(int dx, int dz) {
        int col = dx + 4;
        int row = dz + 2;
        if (col < 0 || col >= GUI_WIDTH || row < 0 || row >= GUI_MAP_ROWS) {
            return -1;
        }
        return row * GUI_WIDTH + col;
    }

    public static int[] guiOffsetForSlot(int slot) {
        if (slot < 0 || slot >= GUI_WIDTH * GUI_MAP_ROWS) {
            return null;
        }
        int col = slot % GUI_WIDTH;
        int row = slot / GUI_WIDTH;
        return new int[]{col - 4, row - 2};
    }

    public static int clampPan(int value, int maxAbs) {
        int limit = Math.max(0, maxAbs);
        return Math.max(-limit, Math.min(limit, value));
    }

    public static String formatSurveyorActionBar(int cx, int cz, ChunkRelation relation,
                                                 String ownerDisplayName, String ownerColorCode,
                                                 String districtType, int nextChunkPrice) {
        String coords = "§f[" + cx + ", " + cz + "]";
        return switch (relation) {
            case OWN -> {
                String c = ownerColorCode != null ? ownerColorCode : "§6";
                String dName = CityDistrictModule.districtDisplayName(districtType);
                yield c + "⚑ Чанк " + coords + " §8• " + c + ownerDisplayName
                        + " §7(" + dName + ") §8| §fПКМ: Карта §8| §eShift+ПКМ: Район";
            }
            case BUYABLE -> "§a✦ Чанк " + coords + " §8• §aСвободен (Купить: §e" + nextChunkPrice
                    + " изумр.§a) §8| §fПКМ: Карта §8| §aShift+ПКМ: Купить";
            case ALLY -> "§d⚑ Чанк " + coords + " §8• §dСоюзник: §f" + (ownerDisplayName != null ? ownerDisplayName : "Город")
                    + " §8| §fПКМ: Карта";
            case FOREIGN -> "§c⚑ Чанк " + coords + " §8• §cГород: §f" + (ownerDisplayName != null ? ownerDisplayName : "Чужой")
                    + " §8| §fПКМ: Карта";
            case WILDERNESS -> "§7⚑ Чанк " + coords + " §8• §8Дикие земли §8| §fПКМ: Карта";
        };
    }

    // --- Lifecycle ---

    public void start() {
        stop();
        registerRecipe();
        ensureSharedMapView(Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0));
        visualTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickSurveyorVisuals, 10L, 6L);
    }

    public void stop() {
        if (visualTask != null) {
            visualTask.cancel();
            visualTask = null;
        }
        interactCooldown.clear();
        lastRenderStamp.clear();
        lastRenderKey.clear();
        activeHolders.clear();
    }

    public boolean isHoldingSurveyor(UUID playerId) {
        return playerId != null && activeHolders.contains(playerId);
    }

    private void registerRecipe() {
        try {
            Bukkit.removeRecipe(surveyorRecipeKey);
        } catch (Throwable ignored) {
        }
        World w = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        ShapelessRecipe recipe = new ShapelessRecipe(surveyorRecipeKey, createSurveyorItem(w));
        recipe.addIngredient(Material.PAPER);
        recipe.addIngredient(Material.COMPASS);
        try {
            Bukkit.addRecipe(recipe);
        } catch (Throwable ignored) {
        }
    }

    // --- Item Creation & Recognition ---

    private MapView ensureSharedMapView(World preferredWorld) {
        if (sharedMapView == null) {
            int savedId = plugin.getConfig().getInt("surveyor.map-id", -1);
            if (savedId >= 0) {
                MapView existing = Bukkit.getMap(savedId);
                if (existing != null) {
                    sharedMapView = existing;
                }
            }
            if (sharedMapView == null) {
                World world = preferredWorld != null ? preferredWorld
                        : (!Bukkit.getWorlds().isEmpty() ? Bukkit.getWorlds().get(0) : null);
                if (world != null) {
                    sharedMapView = Bukkit.createMap(world);
                    plugin.getConfig().set("surveyor.map-id", sharedMapView.getId());
                    plugin.saveConfig();
                }
            }
        }
        if (sharedMapView != null) {
            attachRenderer(sharedMapView);
        }
        return sharedMapView;
    }

    private void attachRenderer(MapView view) {
        if (view == null) return;
        if (sharedRenderer == null) {
            sharedRenderer = new SurveyorMapRenderer();
        }
        boolean alreadyAttached = false;
        for (MapRenderer r : new ArrayList<>(view.getRenderers())) {
            if (r == sharedRenderer) {
                alreadyAttached = true;
            } else {
                view.removeRenderer(r);
            }
        }
        if (!alreadyAttached) {
            view.addRenderer(sharedRenderer);
        }
        view.setTrackingPosition(false);
        view.setUnlimitedTracking(false);
        view.setLocked(true);
    }

    public ItemStack createSurveyorItem(World world) {
        ItemStack item = new ItemStack(Material.FILLED_MAP);
        MapMeta meta = (MapMeta) item.getItemMeta();
        if (meta != null) {
            MapView view = ensureSharedMapView(world);
            if (view != null) {
                meta.setMapView(view);
            }
            meta.setDisplayName("§6§lКарта межевания");
            meta.setLore(Arrays.asList(
                    "§7Держите в §fосновной §7или §fлевой §7руке:",
                    "§a• §fЖивая 2D-карта чанков §7прямо на карте",
                    "§a• §f3D-подсветка текущего чанка §7и границ города",
                    "",
                    "§e▶ ПКМ §7— открыть большую интерактивную карту",
                    "§a▶ Shift + ПКМ §7— купить чанк / сменить район"
            ));
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            meta.getPersistentDataContainer().set(surveyorItemKey, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean isSurveyorItem(ItemStack item) {
        if (item == null || item.getType() != Material.FILLED_MAP) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        Byte tag = meta.getPersistentDataContainer().get(surveyorItemKey, PersistentDataType.BYTE);
        return tag != null && tag == (byte) 1;
    }

    private void ensureItemViewAttached(ItemStack item, World world) {
        if (!isSurveyorItem(item)) return;
        if (!(item.getItemMeta() instanceof MapMeta meta)) return;
        MapView target = ensureSharedMapView(world);
        if (target == null) return;
        MapView current = meta.hasMapView() ? meta.getMapView() : null;
        if (current == null || current.getId() != target.getId()) {
            meta.setMapView(target);
            item.setItemMeta(meta);
        } else {
            attachRenderer(current);
        }
    }

    public boolean giveSurveyorItem(Player player) {
        if (player == null) return false;
        // If player already has one, just refresh its MapView and inform them
        for (ItemStack slotItem : player.getInventory().getContents()) {
            if (isSurveyorItem(slotItem)) {
                ensureItemViewAttached(slotItem, player.getWorld());
                player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.9f, 1.15f);
                player.sendMessage("§a[Межевание] §fУ вас уже есть §6Карта межевания§f! Возьмите её в основную или левую руку.");
                return true;
            }
        }
        ItemStack map = createSurveyorItem(player.getWorld());
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(map);
        if (!leftover.isEmpty()) {
            player.getWorld().dropItemNaturally(player.getLocation(), map);
        }
        player.playSound(player.getLocation(), Sound.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 0.9f, 1.1f);
        player.sendMessage("§a[Межевание] §fВы получили §6§lКарту межевания§f!");
        player.sendMessage("§7Возьмите её в §fруку§7 (или левую руку) для 3D-подсветки чанков и живой мини-карты. §eПКМ §7— большая интерактивная карта.");
        return true;
    }

    // --- Interactive 9x5 GUI Chunk Map ---

    public void openChunkMapGui(Player player) {
        Chunk c = player.getLocation().getChunk();
        openChunkMapGui(player, c.getX(), c.getZ());
    }

    public void openChunkMapGui(Player player, int centerCx, int centerCz) {
        World world = player.getWorld();
        String worldName = world.getName();
        Chunk playerChunk = player.getLocation().getChunk();
        int playerCx = playerChunk.getX();
        int playerCz = playerChunk.getZ();

        int clampedX = playerCx + clampPan(centerCx - playerCx, MAX_PAN_CHUNKS);
        int clampedZ = playerCz + clampPan(centerCz - playerCz, MAX_PAN_CHUNKS);

        String myCity = sultanate.getPlayerCityId(player.getUniqueId());
        Set<String> myChunks = myCity != null ? sultanate.getCityChunks(myCity) : Collections.emptySet();
        int nextPrice = myCity != null ? sultanate.getNextChunkPrice(myCity) : 0;
        boolean isManager = myCity != null && sultanate.isCityManager(myCity, player.getUniqueId());

        Map<String, String> chunkOwners = buildChunkOwnerIndex();

        String title = "§6§lКарта чанков §8[" + clampedX + ", " + clampedZ + "] §7(С ↑)";
        SurveyorMapHolder holder = new SurveyorMapHolder(worldName, clampedX, clampedZ, playerCx, playerCz);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inv);

        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -4; dx <= 4; dx++) {
                int slot = guiSlotForOffset(dx, dz);
                int cx = clampedX + dx;
                int cz = clampedZ + dz;
                String key = sultanate.getChunkKey(worldName, cx, cz);
                String owner = chunkOwners.get(key);
                boolean isAlly = myCity != null && owner != null && !myCity.equals(owner)
                        && diplomacy != null && diplomacy.areAllies(myCity, owner);
                boolean adjacent = myCity != null && owner == null
                        && isAdjacentToChunkSet(myChunks, worldName, cx, cz);
                ChunkRelation rel = classifyChunk(myCity, owner, isAlly, adjacent);
                boolean isPlayerHere = (cx == playerCx && cz == playerCz);
                String district = owner != null ? districts.getChunkDistrict(owner, key) : CityDistrictModule.DISTRICT_NONE;

                inv.setItem(slot, buildChunkGuiIcon(cx, cz, rel, owner, district, isPlayerHere, isManager, nextPrice));
            }
        }

        // Bottom control bar (slots 45..53)
        inv.setItem(45, makeItem(Material.ARROW, "§e§l← Запад (З)", "§7Сдвинуть карту на 3 чанка западнее"));
        inv.setItem(46, makeItem(Material.ARROW, "§e§l↑ Север (С)", "§7Сдвинуть карту на 2 чанка севернее"));
        inv.setItem(47, makeItem(Material.ARROW, "§e§l↓ Юг (Ю)", "§7Сдвинуть карту на 2 чанка южнее"));
        inv.setItem(48, makeItem(Material.ARROW, "§e§l→ Восток (В)", "§7Сдвинуть карту на 3 чанка восточнее"));

        int offsetDx = clampedX - playerCx;
        int offsetDz = clampedZ - playerCz;
        inv.setItem(49, makeItem(
                Material.COMPASS,
                "§b§lЦентр на мне",
                "§7Вы в чанке: §f[" + playerCx + ", " + playerCz + "]",
                "§7Смещение карты: §f(" + offsetDx + ", " + offsetDz + ")",
                "",
                "§e▶ Клик — вернуть центр на себя"
        ));

        inv.setItem(50, makeItem(
                Material.FILLED_MAP,
                "§6§lВзять «Карту межевания»",
                "§7Выдаёт живую карту в руку для",
                "§73D-подсветки чанков прямо в мире!",
                "",
                "§a▶ Клик — получить предмет"
        ));

        List<String> legend = new ArrayList<>();
        legend.add("§f★ §7— ваша позиция");
        legend.add("§a■ §7— свободный чанк (можно купить!)");
        legend.add("§d■ §7— союзный город  §c■ §7— чужой город");
        legend.add("§8■ §7— дикие земли");
        legend.add("");
        legend.add("§e■ §7Жилой  §a■ §7Ферма  §6■ §7Базар");
        legend.add("§b■ §7Мастерская  §9■ §7Крепость  §2■ §7Парк");
        if (myCity != null) {
            legend.add("");
            legend.add("§7Ваш город: " + sultanate.getCityColor(myCity) + sultanate.getCityDisplayName(myCity));
            legend.add("§7Чанков: §f" + myChunks.size() + " §8| §7Казна: §a" + sultanate.getCityTreasury(myCity) + " изумр.");
            legend.add("§7Цена след. чанка: §e" + nextPrice + " изумр.");
        }
        inv.setItem(51, makeItem(Material.BOOK, "§f§lЛегенда и статистика", legend.toArray(new String[0])));

        inv.setItem(52, makeItem(
                Material.PAPER,
                "§7§lТекстовая карта в чат",
                "§7Вывести компактную карту 9×7 в чат."
        ));

        inv.setItem(53, makeItem(
                Material.OAK_DOOR,
                "§7← В меню города",
                "§8Открыть /city"
        ));

        player.openInventory(inv);
    }

    private ItemStack buildChunkGuiIcon(int cx, int cz, ChunkRelation rel, String ownerCityId,
                                        String district, boolean isPlayerHere, boolean isManager, int nextPrice) {
        int minX = cx << 4;
        int minZ = cz << 4;
        String blockRange = "§8Блоки X: " + minX + ".." + (minX + 15) + ", Z: " + minZ + ".." + (minZ + 15);
        List<String> lore = new ArrayList<>();
        lore.add(blockRange);

        Material mat;
        String name;
        boolean glow = isPlayerHere;

        switch (rel) {
            case OWN -> {
                String c = sultanate.getCityColor(ownerCityId);
                String cName = sultanate.getCityDisplayName(ownerCityId);
                mat = iconForOwnChunk(c, district);
                name = (isPlayerHere ? "§f★ " : "") + c + "§l" + cName + " §7[" + cx + ", " + cz + "]";
                lore.add("§7Район: §f" + CityDistrictModule.districtDisplayName(district));
                if (isPlayerHere) {
                    lore.add("§aВы стоите в этом чанке!");
                    if (isManager) {
                        lore.add("");
                        lore.add("§e▶ ЛКМ — сменить район этого чанка");
                    }
                } else {
                    lore.add("");
                    lore.add("§7▶ ЛКМ — подсветить чанк в мире");
                }
            }
            case BUYABLE -> {
                mat = isPlayerHere ? Material.EMERALD_BLOCK : Material.LIME_STAINED_GLASS_PANE;
                name = (isPlayerHere ? "§f★ " : "") + "§a§lСвободный чанк §7[" + cx + ", " + cz + "]";
                lore.add("§aПримыкает к вашему городу!");
                lore.add("§7Цена покупки: §e" + nextPrice + " изумр.");
                lore.add("");
                lore.add(isManager ? "§a▶ ЛКМ — КУПИТЬ этот чанк!" : "§8Покупать может только руководство");
            }
            case ALLY -> {
                mat = Material.MAGENTA_STAINED_GLASS_PANE;
                String cName = ownerCityId != null ? sultanate.getCityDisplayName(ownerCityId) : "Союзник";
                name = (isPlayerHere ? "§f★ " : "") + "§d§lСоюзник: " + cName + " §7[" + cx + ", " + cz + "]";
                lore.add("§dСоюзная территория");
            }
            case FOREIGN -> {
                mat = Material.RED_STAINED_GLASS_PANE;
                String cName = ownerCityId != null ? sultanate.getCityDisplayName(ownerCityId) : "Чужой город";
                name = (isPlayerHere ? "§f★ " : "") + "§c§l" + cName + " §7[" + cx + ", " + cz + "]";
                lore.add("§cТерритория другого государства");
            }
            default -> {
                mat = isPlayerHere ? Material.WHITE_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE;
                name = (isPlayerHere ? "§f★ " : "") + "§7Дикие земли §8[" + cx + ", " + cz + "]";
                lore.add("§8Свободная территория");
                if (isPlayerHere) {
                    lore.add("§fВы стоите здесь");
                }
            }
        }

        ItemStack item = makeItem(mat, name, lore.toArray(new String[0]));
        if (glow) {
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                item.setItemMeta(meta);
            }
        }
        return item;
    }

    private Material iconForOwnChunk(String cityColorCode, String district) {
        if (district != null && !CityDistrictModule.DISTRICT_NONE.equals(district)) {
            return switch (district) {
                case CityDistrictModule.DISTRICT_RESIDENTIAL -> Material.RED_BED;
                case CityDistrictModule.DISTRICT_FARM -> Material.WHEAT;
                case CityDistrictModule.DISTRICT_MARKET -> Material.EMERALD;
                case CityDistrictModule.DISTRICT_WORKSHOP -> Material.ANVIL;
                case CityDistrictModule.DISTRICT_FORT -> Material.SHIELD;
                case CityDistrictModule.DISTRICT_PARK -> Material.OAK_SAPLING;
                default -> paneForCityColor(cityColorCode);
            };
        }
        return paneForCityColor(cityColorCode);
    }

    private Material paneForCityColor(String code) {
        if (code == null) return Material.ORANGE_STAINED_GLASS;
        return switch (code) {
            case "§b" -> Material.LIGHT_BLUE_STAINED_GLASS;
            case "§a" -> Material.LIME_STAINED_GLASS;
            case "§e" -> Material.YELLOW_STAINED_GLASS;
            case "§9" -> Material.BLUE_STAINED_GLASS;
            case "§5" -> Material.PURPLE_STAINED_GLASS;
            case "§c" -> Material.RED_STAINED_GLASS;
            case "§d" -> Material.PINK_STAINED_GLASS;
            case "§f" -> Material.WHITE_STAINED_GLASS;
            default -> Material.ORANGE_STAINED_GLASS;
        };
    }

    // --- Event Listeners ---

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        try {
            player.discoverRecipe(surveyorRecipeKey);
        } catch (Throwable ignored) {
        }
        // Refresh any surveyor maps already in inventory after restart
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            for (ItemStack it : player.getInventory().getContents()) {
                if (isSurveyorItem(it)) {
                    ensureItemViewAttached(it, player.getWorld());
                }
            }
        }, 20L);
    }

    @EventHandler
    public void onItemHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        ItemStack next = player.getInventory().getItem(event.getNewSlot());
        if (isSurveyorItem(next)) {
            ensureItemViewAttached(next, player.getWorld());
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        interactCooldown.remove(id);
        lastRenderStamp.remove(id);
        lastRenderKey.remove(id);
        activeHolders.remove(id);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSurveyorUse(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() != EquipmentSlot.HAND && event.getHand() != EquipmentSlot.OFF_HAND) return;

        ItemStack item = event.getItem();
        if (!isSurveyorItem(item)) return;

        event.setCancelled(true);
        Player player = event.getPlayer();
        ensureItemViewAttached(item, player.getWorld());

        long now = System.currentTimeMillis();
        if (now - interactCooldown.getOrDefault(player.getUniqueId(), 0L) < 350L) {
            return;
        }
        interactCooldown.put(player.getUniqueId(), now);

        if (player.isSneaking()) {
            Chunk chunk = player.getLocation().getChunk();
            String myCity = sultanate.getPlayerCityId(player.getUniqueId());
            String owner = sultanate.findCityAtChunk(chunk);
            if (myCity != null && owner == null
                    && sultanate.isChunkAdjacentToCity(myCity, chunk.getWorld(), chunk.getX(), chunk.getZ())) {
                sultanate.buyChunkAt(player, chunk.getWorld(), chunk.getX(), chunk.getZ());
                lastRenderKey.remove(player.getUniqueId());
                return;
            }
            if (myCity != null && myCity.equals(owner) && cityMenu != null) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.15f);
                cityMenu.openDistrictsMenu(player, myCity);
                return;
            }
        }

        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.85f, 1.1f);
        openChunkMapGui(player);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMapGuiClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof SurveyorMapHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }

        int slot = event.getRawSlot();
        if (slot < 0 || slot >= 54) return;

        // Map grid click (0..44)
        if (slot < GUI_WIDTH * GUI_MAP_ROWS) {
            int[] off = guiOffsetForSlot(slot);
            if (off == null) return;
            int targetCx = holder.getCenterCx() + off[0];
            int targetCz = holder.getCenterCz() + off[1];
            World world = Bukkit.getWorld(holder.getWorldName());
            if (world == null || !world.equals(player.getWorld())) return;

            String myCity = sultanate.getPlayerCityId(player.getUniqueId());
            String owner = sultanate.findCityAtChunk(world, targetCx, targetCz);

            if (myCity != null && owner == null && sultanate.isChunkAdjacentToCity(myCity, world, targetCx, targetCz)) {
                if (sultanate.buyChunkAt(player, world, targetCx, targetCz)) {
                    lastRenderKey.remove(player.getUniqueId());
                }
                openChunkMapGui(player, holder.getCenterCx(), holder.getCenterCz());
                return;
            }

            if (myCity != null && myCity.equals(owner)) {
                if (targetCx == holder.getPlayerCx() && targetCz == holder.getPlayerCz() && cityMenu != null) {
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.15f);
                    cityMenu.openDistrictsMenu(player, myCity);
                    return;
                }
                player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.25f);
                sultanate.spawnChunkBorderParticles(player, world, targetCx, targetCz);
                String dist = districts.getChunkDistrict(myCity, sultanate.getChunkKey(world.getName(), targetCx, targetCz));
                player.sendMessage("§a[Карта] §fПодсвечен чанк §e[" + targetCx + ", " + targetCz + "] §7("
                        + CityDistrictModule.districtDisplayName(dist) + ")§f.");
                return;
            }

            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 0.9f);
            return;
        }

        // Bottom control bar (45..53)
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.65f, 1.15f);
        switch (slot) {
            case 45 -> openChunkMapGui(player, holder.getCenterCx() - 3, holder.getCenterCz());
            case 46 -> openChunkMapGui(player, holder.getCenterCx(), holder.getCenterCz() - 2);
            case 47 -> openChunkMapGui(player, holder.getCenterCx(), holder.getCenterCz() + 2);
            case 48 -> openChunkMapGui(player, holder.getCenterCx() + 3, holder.getCenterCz());
            case 49 -> openChunkMapGui(player, holder.getPlayerCx(), holder.getPlayerCz());
            case 50 -> {
                giveSurveyorItem(player);
                player.closeInventory();
            }
            case 52 -> {
                player.closeInventory();
                districts.handleMapCommand(player);
            }
            case 53 -> {
                if (cityMenu != null) {
                    cityMenu.openSmartMenu(player);
                } else {
                    player.closeInventory();
                }
            }
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMapGuiDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof SurveyorMapHolder) {
            event.setCancelled(true);
        }
    }

    // --- 3D World Chunk & Perimeter Particle Highlighter ---

    private void tickSurveyorVisuals() {
        visualTickCounter++;
        Map<String, String> chunkOwners = null;

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.isOnline() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) {
                activeHolders.remove(player.getUniqueId());
                continue;
            }
            ItemStack main = player.getInventory().getItemInMainHand();
            ItemStack off = player.getInventory().getItemInOffHand();
            boolean holdingMain = isSurveyorItem(main);
            boolean holdingOff = isSurveyorItem(off);

            if (!holdingMain && !holdingOff) {
                activeHolders.remove(player.getUniqueId());
                continue;
            }

            activeHolders.add(player.getUniqueId());
            if (holdingMain) ensureItemViewAttached(main, player.getWorld());
            if (holdingOff) ensureItemViewAttached(off, player.getWorld());

            if (chunkOwners == null) {
                chunkOwners = buildChunkOwnerIndex();
            }
            render3DForPlayer(player, chunkOwners);
        }
    }

    private void render3DForPlayer(Player player, Map<String, String> chunkOwners) {
        World world = player.getWorld();
        String wName = world.getName();
        Location loc = player.getLocation();
        int pCx = loc.getBlockX() >> 4;
        int pCz = loc.getBlockZ() >> 4;
        double baseY = loc.getY();

        String myCity = sultanate.getPlayerCityId(player.getUniqueId());
        Set<String> myChunks = myCity != null ? sultanate.getCityChunks(myCity) : Collections.emptySet();

        // 1. Hero 3D Cage for the CURRENT chunk
        String curKey = sultanate.getChunkKey(wName, pCx, pCz);
        String curOwner = chunkOwners.get(curKey);
        boolean curAlly = myCity != null && curOwner != null && !myCity.equals(curOwner)
                && diplomacy != null && diplomacy.areAllies(myCity, curOwner);
        boolean curAdj = myCity != null && curOwner == null && isAdjacentToChunkSet(myChunks, wName, pCx, pCz);
        ChunkRelation curRel = classifyChunk(myCity, curOwner, curAlly, curAdj);
        String curDist = curOwner != null ? districts.getChunkDistrict(curOwner, curKey) : CityDistrictModule.DISTRICT_NONE;
        String curColor = curOwner != null ? sultanate.getCityColor(curOwner) : null;

        int[] curRgb = rgbForChunk(curRel, curColor, curDist);
        Particle.DustOptions heroDust = new Particle.DustOptions(Color.fromRGB(curRgb[0], curRgb[1], curRgb[2]), 1.45f);
        Particle.DustOptions accentDust = new Particle.DustOptions(Color.fromRGB(255, 255, 255), 1.0f);

        int minX = pCx << 4;
        int minZ = pCz << 4;
        int maxX = minX + 16;
        int maxZ = minZ + 16;

        // 4 glowing vertical corner pillars
        double[][] corners = {{minX, minZ}, {maxX, minZ}, {minX, maxZ}, {maxX, maxZ}};
        for (double[] corner : corners) {
            for (double dy = -0.8; dy <= 7.2; dy += 0.75) {
                player.spawnParticle(Particle.DUST, corner[0], baseY + dy, corner[1], 1, 0, 0, 0, 0, heroDust);
            }
            if (visualTickCounter % 2 == 0) {
                player.spawnParticle(Particle.END_ROD, corner[0], baseY + 7.4, corner[1], 1, 0, 0, 0, 0);
                if (curRel == ChunkRelation.BUYABLE) {
                    player.spawnParticle(Particle.HAPPY_VILLAGER, corner[0], baseY + 1.8, corner[1], 2, 0.2, 0.4, 0.2, 0);
                }
            }
        }

        // 3 horizontal perimeter rings around the current chunk
        double[] ringHeights = {baseY + 0.25, baseY + 1.85, baseY + 4.6};
        double[] ringSteps = {1.0, 1.6, 2.0};
        for (int r = 0; r < ringHeights.length; r++) {
            double ry = ringHeights[r];
            double step = ringSteps[r];
            Particle.DustOptions d = (r == 2) ? accentDust : heroDust;
            for (double t = 0; t <= 16.0; t += step) {
                player.spawnParticle(Particle.DUST, minX + t, ry, minZ, 1, 0, 0, 0, 0, d);
                player.spawnParticle(Particle.DUST, minX + t, ry, maxZ, 1, 0, 0, 0, 0, d);
                player.spawnParticle(Particle.DUST, minX, ry, minZ + t, 1, 0, 0, 0, 0, d);
                player.spawnParticle(Particle.DUST, maxX, ry, minZ + t, 1, 0, 0, 0, 0, d);
            }
        }

        // 2. Outer perimeter of ALL nearby cities (radius 3 chunks) + district dividers
        if (visualTickCounter % 2 == 0) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    int cx = pCx + dx;
                    int cz = pCz + dz;
                    String k = sultanate.getChunkKey(wName, cx, cz);
                    String owner = chunkOwners.get(k);
                    if (owner == null) continue;

                    boolean ally = myCity != null && !myCity.equals(owner)
                            && diplomacy != null && diplomacy.areAllies(myCity, owner);
                    ChunkRelation rel = classifyChunk(myCity, owner, ally, false);
                    int[] rgb = rgbForChunk(rel, sultanate.getCityColor(owner), CityDistrictModule.DISTRICT_NONE);
                    Particle.DustOptions borderDust = new Particle.DustOptions(Color.fromRGB(rgb[0], rgb[1], rgb[2]), 1.35f);

                    int bx = cx << 4;
                    int bz = cz << 4;

                    boolean northOut = !owner.equals(chunkOwners.get(sultanate.getChunkKey(wName, cx, cz - 1)));
                    boolean southOut = !owner.equals(chunkOwners.get(sultanate.getChunkKey(wName, cx, cz + 1)));
                    boolean westOut = !owner.equals(chunkOwners.get(sultanate.getChunkKey(wName, cx - 1, cz)));
                    boolean eastOut = !owner.equals(chunkOwners.get(sultanate.getChunkKey(wName, cx + 1, cz)));

                    double yLow = baseY + 0.6;
                    double yHigh = baseY + 2.6;

                    if (northOut) {
                        for (int i = 0; i <= 16; i += 2) {
                            player.spawnParticle(Particle.DUST, bx + i, yLow, bz, 1, 0, 0, 0, 0, borderDust);
                            player.spawnParticle(Particle.DUST, bx + i, yHigh, bz, 1, 0, 0, 0, 0, borderDust);
                        }
                    }
                    if (southOut) {
                        for (int i = 0; i <= 16; i += 2) {
                            player.spawnParticle(Particle.DUST, bx + i, yLow, bz + 16, 1, 0, 0, 0, 0, borderDust);
                            player.spawnParticle(Particle.DUST, bx + i, yHigh, bz + 16, 1, 0, 0, 0, 0, borderDust);
                        }
                    }
                    if (westOut) {
                        for (int i = 0; i <= 16; i += 2) {
                            player.spawnParticle(Particle.DUST, bx, yLow, bz + i, 1, 0, 0, 0, 0, borderDust);
                            player.spawnParticle(Particle.DUST, bx, yHigh, bz + i, 1, 0, 0, 0, 0, borderDust);
                        }
                    }
                    if (eastOut) {
                        for (int i = 0; i <= 16; i += 2) {
                            player.spawnParticle(Particle.DUST, bx + 16, yLow, bz + i, 1, 0, 0, 0, 0, borderDust);
                            player.spawnParticle(Particle.DUST, bx + 16, yHigh, bz + i, 1, 0, 0, 0, 0, borderDust);
                        }
                    }

                    // Outer city corners get a tall post
                    if (northOut && westOut) spawnMiniPillar(player, bx, baseY, bz, borderDust);
                    if (northOut && eastOut) spawnMiniPillar(player, bx + 16, baseY, bz, borderDust);
                    if (southOut && westOut) spawnMiniPillar(player, bx, baseY, bz + 16, borderDust);
                    if (southOut && eastOut) spawnMiniPillar(player, bx + 16, baseY, bz + 16, borderDust);
                }
            }
        }

        // 3. Live ActionBar HUD
        if (visualTickCounter % 2 == 0) {
            String ownerName = curOwner != null ? sultanate.getCityDisplayName(curOwner) : null;
            int nextPrice = myCity != null ? sultanate.getNextChunkPrice(myCity) : 0;
            String bar = formatSurveyorActionBar(pCx, pCz, curRel, ownerName, curColor, curDist, nextPrice);
            ActionBarManager.send(player, ActionBarManager.PRIORITY_AMBIENT, 1100L, bar);
        }
    }

    private void spawnMiniPillar(Player player, double x, double baseY, double z, Particle.DustOptions dust) {
        for (double dy = 0.2; dy <= 5.0; dy += 1.2) {
            player.spawnParticle(Particle.DUST, x, baseY + dy, z, 1, 0, 0, 0, 0, dust);
        }
    }

    // --- Live 2D In-Hand MapRenderer ---

    private final class SurveyorMapRenderer extends MapRenderer {

        private static final java.awt.Color FRAME_BG = new java.awt.Color(26, 22, 18);
        private static final java.awt.Color FRAME_GOLD = new java.awt.Color(210, 165, 65);
        private static final java.awt.Color WILD_A = new java.awt.Color(34, 42, 38);
        private static final java.awt.Color WILD_B = new java.awt.Color(40, 50, 44);
        private static final java.awt.Color BUYABLE_FILL = new java.awt.Color(28, 78, 48);
        private static final java.awt.Color BUYABLE_EDGE = new java.awt.Color(65, 240, 120);
        private static final java.awt.Color WHITE = new java.awt.Color(255, 255, 255);
        private static final java.awt.Color PERIMETER_GOLD = new java.awt.Color(255, 235, 130);

        SurveyorMapRenderer() {
            super(true); // contextual per player!
        }

        @Override
        public void render(MapView map, MapCanvas canvas, Player player) {
            if (player == null || !player.isOnline()) return;

            Location loc = player.getLocation();
            World world = loc.getWorld();
            if (world == null) return;

            int pCx = loc.getBlockX() >> 4;
            int pCz = loc.getBlockZ() >> 4;
            String wName = world.getName();

            // Always update player cursor smoothly
            MapCursorCollection cursors = new MapCursorCollection();
            int subX = Math.floorMod(loc.getBlockX(), 16);
            int subZ = Math.floorMod(loc.getBlockZ(), 16);
            // Center chunk spans pixel 60..67 => map cursor coord -8..+7
            byte curX = (byte) Math.max(-128, Math.min(127, -8 + subX));
            byte curY = (byte) Math.max(-128, Math.min(127, -8 + subZ));
            float yaw = loc.getYaw();
            if (yaw < 0) yaw += 360f;
            byte dir = (byte) (Math.round(yaw / 22.5f) & 15);
            cursors.addCursor(new MapCursor(curX, curY, dir, MapCursor.Type.PLAYER, true));
            canvas.setCursors(cursors);

            // Throttle full pixel redraws to chunk change or every 1000ms
            UUID uid = player.getUniqueId();
            long now = System.currentTimeMillis();
            String renderKey = wName + ":" + pCx + ":" + pCz;
            long lastMs = lastRenderStamp.getOrDefault(uid, 0L);
            if (renderKey.equals(lastRenderKey.get(uid)) && (now - lastMs) < 1000L) {
                return;
            }
            lastRenderStamp.put(uid, now);
            lastRenderKey.put(uid, renderKey);

            // Draw dark wooden/gold frame (4px)
            for (int x = 0; x < 128; x++) {
                for (int y = 0; y < 128; y++) {
                    if (x < MAP_BORDER_PX || x >= 128 - MAP_BORDER_PX || y < MAP_BORDER_PX || y >= 128 - MAP_BORDER_PX) {
                        boolean isTrim = (x == MAP_BORDER_PX - 1 || x == 128 - MAP_BORDER_PX
                                || y == MAP_BORDER_PX - 1 || y == 128 - MAP_BORDER_PX);
                        canvas.setPixelColor(x, y, isTrim ? FRAME_GOLD : FRAME_BG);
                    }
                }
            }
            // Tiny North indicator at top center (pixels 62..65, y=0..2)
            for (int nx = 61; nx <= 66; nx++) {
                canvas.setPixelColor(nx, 1, new java.awt.Color(255, 85, 85));
            }
            canvas.setPixelColor(63, 0, WHITE);
            canvas.setPixelColor(64, 0, WHITE);

            String myCity = sultanate.getPlayerCityId(uid);
            Set<String> myChunks = myCity != null ? sultanate.getCityChunks(myCity) : Collections.emptySet();
            Map<String, String> chunkOwners = buildChunkOwnerIndex();

            int half = MAP_GRID_CHUNKS / 2;
            for (int dz = -half; dz <= half; dz++) {
                for (int dx = -half; dx <= half; dx++) {
                    int cx = pCx + dx;
                    int cz = pCz + dz;
                    String key = sultanate.getChunkKey(wName, cx, cz);
                    String owner = chunkOwners.get(key);
                    boolean isAlly = myCity != null && owner != null && !myCity.equals(owner)
                            && diplomacy != null && diplomacy.areAllies(myCity, owner);
                    boolean adjacent = myCity != null && owner == null
                            && isAdjacentToChunkSet(myChunks, wName, cx, cz);
                    ChunkRelation rel = classifyChunk(myCity, owner, isAlly, adjacent);
                    String dist = owner != null ? districts.getChunkDistrict(owner, key) : CityDistrictModule.DISTRICT_NONE;

                    int px0 = chunkOffsetToPixel(dx);
                    int py0 = chunkOffsetToPixel(dz);

                    java.awt.Color fill;
                    java.awt.Color grid;
                    if (rel == ChunkRelation.WILDERNESS) {
                        fill = ((cx + cz) & 1) == 0 ? WILD_A : WILD_B;
                        grid = fill;
                    } else if (rel == ChunkRelation.BUYABLE) {
                        fill = BUYABLE_FILL;
                        grid = BUYABLE_EDGE;
                    } else {
                        int[] rgb = rgbForChunk(rel, sultanate.getCityColor(owner), dist);
                        fill = new java.awt.Color(rgb[0], rgb[1], rgb[2]);
                        grid = new java.awt.Color(
                                Math.max(0, rgb[0] - 45),
                                Math.max(0, rgb[1] - 45),
                                Math.max(0, rgb[2] - 45)
                        );
                    }

                    boolean northOut = owner != null && !owner.equals(chunkOwners.get(sultanate.getChunkKey(wName, cx, cz - 1)));
                    boolean southOut = owner != null && !owner.equals(chunkOwners.get(sultanate.getChunkKey(wName, cx, cz + 1)));
                    boolean westOut = owner != null && !owner.equals(chunkOwners.get(sultanate.getChunkKey(wName, cx - 1, cz)));
                    boolean eastOut = owner != null && !owner.equals(chunkOwners.get(sultanate.getChunkKey(wName, cx + 1, cz)));

                    boolean isCenter = (dx == 0 && dz == 0);
                    java.awt.Color outerEdgeColor = (rel == ChunkRelation.OWN) ? PERIMETER_GOLD : WHITE;

                    for (int lx = 0; lx < MAP_CELL_PX; lx++) {
                        for (int ly = 0; ly < MAP_CELL_PX; ly++) {
                            java.awt.Color pixel = fill;
                            boolean onBorder = (lx == 0 || ly == 0 || lx == MAP_CELL_PX - 1 || ly == MAP_CELL_PX - 1);

                            if (rel == ChunkRelation.BUYABLE && onBorder && ((lx + ly) % 2 == 0)) {
                                pixel = grid;
                            } else if (owner != null && (lx == 0 || ly == 0)) {
                                pixel = grid;
                            }

                            if (northOut && ly == 0) pixel = outerEdgeColor;
                            if (southOut && ly == MAP_CELL_PX - 1) pixel = outerEdgeColor;
                            if (westOut && lx == 0) pixel = outerEdgeColor;
                            if (eastOut && lx == MAP_CELL_PX - 1) pixel = outerEdgeColor;

                            if (isCenter && onBorder) {
                                pixel = WHITE;
                            }

                            canvas.setPixelColor(px0 + lx, py0 + ly, pixel);
                        }
                    }
                }
            }
        }
    }

    // --- Internal Helpers ---

    private Map<String, String> buildChunkOwnerIndex() {
        Map<String, String> chunkOwners = new HashMap<>();
        for (String cid : sultanate.getAllCityIds()) {
            for (String key : sultanate.getCityChunks(cid)) {
                chunkOwners.put(key, cid);
            }
        }
        return chunkOwners;
    }

    private boolean isAdjacentToChunkSet(Set<String> chunks, String worldName, int cx, int cz) {
        return chunks.contains(sultanate.getChunkKey(worldName, cx + 1, cz))
                || chunks.contains(sultanate.getChunkKey(worldName, cx - 1, cz))
                || chunks.contains(sultanate.getChunkKey(worldName, cx, cz + 1))
                || chunks.contains(sultanate.getChunkKey(worldName, cx, cz - 1));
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
}
