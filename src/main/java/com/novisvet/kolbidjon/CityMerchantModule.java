package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Городской Скупщик с динамическим рынком (спрос/предложение) для каждого города.
 * Чем больше товаров одной категории продаётся в этом городе, тем сильнее падает цена (до 25%),
 * что стимулирует игроков возить товары в другие города.
 */
public class CityMerchantModule implements Listener {

    public enum MarketCategory {
        BOOKS("Книги и свитки", Material.BOOK),
        FOOD("Еда и урожай", Material.BREAD),
        GEAR("Броня и оружие", Material.IRON_CHESTPLATE),
        STONE("Камень и стройка", Material.STONE_BRICKS),
        ARROWS("Стрелы и луки", Material.ARROW),
        POTIONS("Зелья и алхимия", Material.EXPERIENCE_BOTTLE),
        FISH("Рыба и море", Material.SALMON),
        TEXTILES("Шерсть и кожа", Material.LEATHER),
        MAPS("Карты и приборы", Material.COMPASS);

        private final String label;
        private final Material icon;

        MarketCategory(String label, Material icon) {
            this.label = label;
            this.icon = icon;
        }

        public String getLabel() { return label; }
        public Material getIcon() { return icon; }
    }

    public record SaleResult(int sellerEmeralds, int hostCityTax) {}

    public static final class MerchantMenuHolder implements InventoryHolder {
        private final String hostCityId;
        private Inventory inventory;

        public MerchantMenuHolder(String hostCityId) {
            this.hostCityId = hostCityId;
        }

        public String getHostCityId() { return hostCityId; }
        @Override public Inventory getInventory() { return inventory; }
        public void setInventory(Inventory inventory) { this.inventory = inventory; }
    }

    private static final double MIN_MULTIPLIER = 0.25;
    private static final double MAX_MULTIPLIER = 1.35;
    private static final double DROP_PER_16_UNITS = 0.15;
    private static final int RECOVERY_PER_STEP = 12;
    private static final long RECOVERY_PERIOD_TICKS = 20L * 60L * 20L; // 20 minutes

    private final KolbidjonPlugin plugin;
    private final SultanateModule sultanate;
    private final CityDiplomacyAndEventsModule diplomacy;
    private final NamespacedKey merchantKey;
    private final NamespacedKey merchantCityKey;
    private BukkitTask recoveryTask;

    public CityMerchantModule(KolbidjonPlugin plugin, SultanateModule sultanate, CityDiplomacyAndEventsModule diplomacy) {
        this.plugin = plugin;
        this.sultanate = sultanate;
        this.diplomacy = diplomacy;
        this.merchantKey = new NamespacedKey(plugin, "city_merchant_npc");
        this.merchantCityKey = new NamespacedKey(plugin, "city_merchant_city");
    }

    public void start() {
        stop();
        this.recoveryTask = Bukkit.getScheduler().runTaskTimer(plugin, this::decayAllMarkets,
                RECOVERY_PERIOD_TICKS, RECOVERY_PERIOD_TICKS);
    }

    public void stop() {
        if (recoveryTask != null) {
            recoveryTask.cancel();
            recoveryTask = null;
        }
    }

    public boolean isMerchant(Entity entity) {
        return entity instanceof Villager v
                && v.getPersistentDataContainer().has(merchantKey, PersistentDataType.BYTE);
    }

    // ==================== Static Pure Helpers (TDD-tested) ====================

    public static MarketCategory categoryForMaterial(Material mat) {
        if (mat == null) return null;
        return switch (mat) {
            case BOOK, ENCHANTED_BOOK, WRITABLE_BOOK, PAPER -> MarketCategory.BOOKS;
            case BREAD, WHEAT, CARROT, POTATO, BAKED_POTATO, BEETROOT, PUMPKIN_PIE, GOLDEN_CARROT,
                    COOKED_BEEF, COOKED_PORKCHOP, COOKED_CHICKEN, COOKED_MUTTON, COOKED_RABBIT, RABBIT_STEW -> MarketCategory.FOOD;
            case IRON_INGOT, IRON_HELMET, IRON_CHESTPLATE, IRON_LEGGINGS, IRON_BOOTS,
                    CHAINMAIL_HELMET, CHAINMAIL_CHESTPLATE, CHAINMAIL_LEGGINGS, CHAINMAIL_BOOTS,
                    SHIELD, IRON_SWORD, IRON_AXE, IRON_PICKAXE, IRON_SHOVEL, IRON_HOE -> MarketCategory.GEAR;
            case STONE_BRICKS, CHISELED_STONE_BRICKS, POLISHED_ANDESITE, POLISHED_DIORITE,
                    POLISHED_GRANITE, TERRACOTTA, QUARTZ_BLOCK, BRICKS -> MarketCategory.STONE;
            case ARROW, SPECTRAL_ARROW, TIPPED_ARROW, BOW, CROSSBOW, FLINT, FEATHER -> MarketCategory.ARROWS;
            case EXPERIENCE_BOTTLE, POTION, SPLASH_POTION, GLOWSTONE_DUST, REDSTONE, LAPIS_LAZULI -> MarketCategory.POTIONS;
            case COD, SALMON, COOKED_COD, COOKED_SALMON, NAUTILUS_SHELL, NAME_TAG -> MarketCategory.FISH;
            case LEATHER, LEATHER_HELMET, LEATHER_CHESTPLATE, LEATHER_LEGGINGS, LEATHER_BOOTS,
                    ITEM_FRAME, SADDLE, STRING -> MarketCategory.TEXTILES;
            case MAP, FILLED_MAP, COMPASS, LANTERN, SPYGLASS -> MarketCategory.MAPS;
            default -> {
                String n = mat.name();
                if (n.endsWith("_WOOL") || n.endsWith("_CARPET") || n.endsWith("_DYE")) {
                    yield MarketCategory.TEXTILES;
                }
                yield null;
            }
        };
    }

    public static double baseUnitPrice(Material mat) {
        if (mat == null) return 0.0;
        return switch (mat) {
            // Books
            case PAPER -> 0.15;
            case BOOK -> 0.85;
            case WRITABLE_BOOK -> 1.2;
            case ENCHANTED_BOOK -> 6.0;
            // Food
            case WHEAT, CARROT, POTATO, BEETROOT -> 0.2;
            case BREAD, BAKED_POTATO -> 0.45;
            case PUMPKIN_PIE, GOLDEN_CARROT, RABBIT_STEW -> 1.2;
            case COOKED_BEEF, COOKED_PORKCHOP, COOKED_MUTTON -> 0.65;
            case COOKED_CHICKEN, COOKED_RABBIT -> 0.5;
            // Gear
            case IRON_INGOT -> 0.8;
            case IRON_HELMET, IRON_BOOTS, CHAINMAIL_HELMET, CHAINMAIL_BOOTS, IRON_SHOVEL, IRON_HOE -> 2.2;
            case IRON_LEGGINGS, CHAINMAIL_LEGGINGS, SHIELD, IRON_SWORD, IRON_AXE, IRON_PICKAXE -> 3.2;
            case IRON_CHESTPLATE, CHAINMAIL_CHESTPLATE -> 4.0;
            // Stone
            case STONE_BRICKS, CHISELED_STONE_BRICKS, POLISHED_ANDESITE, POLISHED_DIORITE,
                    POLISHED_GRANITE, TERRACOTTA, BRICKS -> 0.18;
            case QUARTZ_BLOCK -> 0.7;
            // Arrows
            case ARROW -> 0.15;
            case SPECTRAL_ARROW, TIPPED_ARROW -> 0.5;
            case FLINT, FEATHER -> 0.15;
            case BOW, CROSSBOW -> 2.5;
            // Potions
            case EXPERIENCE_BOTTLE -> 1.1;
            case POTION, SPLASH_POTION -> 3.0;
            case GLOWSTONE_DUST, REDSTONE, LAPIS_LAZULI -> 0.25;
            // Fish
            case COD, SALMON -> 0.4;
            case COOKED_COD, COOKED_SALMON -> 0.6;
            case NAUTILUS_SHELL, NAME_TAG -> 5.0;
            // Textiles
            case LEATHER -> 0.7;
            case LEATHER_HELMET, LEATHER_BOOTS, ITEM_FRAME -> 1.0;
            case LEATHER_CHESTPLATE, LEATHER_LEGGINGS -> 1.6;
            case SADDLE -> 6.0;
            case STRING -> 0.2;
            // Maps
            case MAP, FILLED_MAP -> 1.3;
            case COMPASS -> 1.6;
            case LANTERN -> 0.9;
            case SPYGLASS -> 4.5;
            default -> {
                String n = mat.name();
                if (n.endsWith("_WOOL")) yield 0.3;
                if (n.endsWith("_CARPET") || n.endsWith("_DYE")) yield 0.2;
                yield 0.0;
            }
        };
    }

    public static double specialtyBonus(CityGovernance.CityType type, MarketCategory cat) {
        if (type == null || cat == null) return 0.0;
        return switch (type) {
            case SULTANATE -> (cat == MarketCategory.BOOKS || cat == MarketCategory.POTIONS || cat == MarketCategory.MAPS) ? 0.20 : 0.0;
            case CITADEL -> (cat == MarketCategory.GEAR || cat == MarketCategory.ARROWS) ? 0.20 : 0.0;
            case KINGDOM -> (cat == MarketCategory.FOOD || cat == MarketCategory.STONE) ? 0.20 : 0.0;
            case REPUBLIC, FREE_CITY -> (cat == MarketCategory.TEXTILES || cat == MarketCategory.FISH) ? 0.20 : 0.0;
            case EMPIRE -> 0.10;
        };
    }

    public static double priceMultiplier(int soldCount, double specialtyBonus, boolean isAlly) {
        int clampedSold = Math.max(0, soldCount);
        double base = 1.0 + Math.max(0.0, specialtyBonus) + (isAlly ? 0.10 : 0.0);
        double drop = (clampedSold / 16.0) * DROP_PER_16_UNITS;
        return Math.max(MIN_MULTIPLIER, Math.min(MAX_MULTIPLIER, base - drop));
    }

    public static int decaySoldCount(int soldCount, int steps) {
        if (steps <= 0 || soldCount <= 0) return Math.max(0, soldCount);
        return Math.max(0, soldCount - steps * RECOVERY_PER_STEP);
    }

    public static SaleResult calculateSale(double baseTotal, double multiplier, boolean isForeignCity) {
        if (baseTotal <= 0.0) return new SaleResult(0, 0);
        double raw = baseTotal * Math.max(MIN_MULTIPLIER, multiplier);
        int seller = (int) Math.round(raw);
        if (seller <= 0 && raw >= 0.45) {
            seller = 1;
        }
        int tax = 0;
        if (isForeignCity && seller >= 5) {
            tax = Math.max(1, (int) Math.floor(seller * 0.10));
        }
        return new SaleResult(seller, tax);
    }

    public static String demandLabel(double multiplier) {
        if (multiplier >= 1.12) return "§a▲ Дефицит";
        if (multiplier >= 0.88) return "§e● Норма";
        if (multiplier >= 0.45) return "§6▼ Насыщен";
        return "§c▼▼ Переизбыток (вези в другой город!)";
    }

    // ==================== Spawning & Command ====================

    public boolean handleMerchantCommand(Player player) {
        String cityId = sultanate.getPlayerCity(player);
        if (cityId == null) {
            player.sendMessage("§cВы не состоите в городе.");
            return true;
        }
        if (!sultanate.canCommandCity(player, cityId)) {
            player.sendMessage("§cПоставить Скупщика может только правитель или заместитель города.");
            return true;
        }
        if (!sultanate.isInCityTerritory(cityId, player.getLocation())) {
            player.sendMessage("§cСкупщика можно поставить только на территории своего города!");
            return true;
        }

        // Remove previous merchant of this city if exists
        String oldUuidRaw = plugin.getConfig().getString("cities." + cityId + ".merchant_uuid");
        if (oldUuidRaw != null && !oldUuidRaw.isBlank()) {
            try {
                Entity prev = Bukkit.getEntity(UUID.fromString(oldUuidRaw));
                if (prev != null) prev.remove();
            } catch (IllegalArgumentException ignored) {
            }
        }

        Location loc = player.getLocation();
        Villager merchant = (Villager) loc.getWorld().spawnEntity(loc, EntityType.VILLAGER);
        merchant.setProfession(Villager.Profession.NITWIT);
        merchant.setVillagerType(Villager.Type.DESERT);
        merchant.setVillagerLevel(5);
        merchant.setAI(false);
        merchant.setInvulnerable(true);
        merchant.setSilent(true);
        merchant.setRemoveWhenFarAway(false);
        merchant.setCustomName("§6§lСкупщик §7(" + sultanate.getCityColor(cityId) + sultanate.getCityDisplayName(cityId) + "§7)");
        merchant.setCustomNameVisible(true);
        merchant.getPersistentDataContainer().set(merchantKey, PersistentDataType.BYTE, (byte) 1);
        merchant.getPersistentDataContainer().set(merchantCityKey, PersistentDataType.STRING, cityId);

        plugin.getConfig().set("cities." + cityId + ".merchant_uuid", merchant.getUniqueId().toString());
        plugin.saveConfig();

        loc.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, loc.clone().add(0, 1.2, 0), 16, 0.4, 0.4, 0.4, 0.03);
        player.playSound(loc, Sound.ENTITY_VILLAGER_YES, 1.0f, 1.0f);
        player.sendMessage("§a✔ Городской Скупщик установлен! §7ПКМ по нему откроет рынок города.");
        player.sendMessage("§7Чем больше товаров одной категории продаётся здесь, тем ниже цена — возите излишки в другие города!");
        return true;
    }

    // ==================== Market State Storage ====================

    private int getSoldCount(String cityId, MarketCategory cat) {
        return plugin.getConfig().getInt("cities." + cityId + ".market." + cat.name(), 0);
    }

    private void addSoldCount(String cityId, MarketCategory cat, int delta) {
        int next = Math.max(0, getSoldCount(cityId, cat) + delta);
        plugin.getConfig().set("cities." + cityId + ".market." + cat.name(), next);
    }

    private void decayAllMarkets() {
        if (sultanate == null) return;
        boolean dirty = false;
        for (String cityId : sultanate.getAllCityIds()) {
            for (MarketCategory cat : MarketCategory.values()) {
                int cur = getSoldCount(cityId, cat);
                if (cur > 0) {
                    plugin.getConfig().set("cities." + cityId + ".market." + cat.name(), decaySoldCount(cur, 1));
                    dirty = true;
                }
            }
        }
        if (dirty) {
            plugin.saveConfig();
        }
    }

    // ==================== Interactions & GUI ====================

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMerchantInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!isMerchant(event.getRightClicked())) return;
        event.setCancelled(true);

        Villager merchant = (Villager) event.getRightClicked();
        String hostCityId = merchant.getPersistentDataContainer().get(merchantCityKey, PersistentDataType.STRING);
        if (hostCityId == null || !sultanate.cityExists(hostCityId)) {
            event.getPlayer().sendMessage("§cЭтот скупщик потерял связь со своим городом.");
            return;
        }
        openMerchantMenu(event.getPlayer(), hostCityId);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMerchantDamage(EntityDamageEvent event) {
        if (isMerchant(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    public void openMerchantMenu(Player player, String hostCityId) {
        String cityName = sultanate.getCityDisplayName(hostCityId);
        MerchantMenuHolder holder = new MerchantMenuHolder(hostCityId);
        Inventory inv = Bukkit.createInventory(holder, 54, "§6§lСкупщик: " + sultanate.getCityColor(hostCityId) + cityName);
        holder.setInventory(inv);

        refreshMenuChrome(inv, player, hostCityId);
        player.openInventory(inv);
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_TRADE, 0.8f, 1.05f);
    }

    private void refreshMenuChrome(Inventory inv, Player player, String hostCityId) {
        String playerCityId = sultanate.getPlayerCity(player);
        boolean isForeign = playerCityId == null || !playerCityId.equals(hostCityId);
        boolean isAlly = playerCityId != null && !playerCityId.equals(hostCityId)
                && diplomacy != null && diplomacy.areAllies(playerCityId, hostCityId);
        CityGovernance.CityType hostType = sultanate.getCityType(hostCityId);

        // Top row (0..8): 9 Market categories with live demand multiplier
        MarketCategory[] cats = MarketCategory.values();
        for (int i = 0; i < cats.length && i < 9; i++) {
            MarketCategory cat = cats[i];
            int sold = getSoldCount(hostCityId, cat);
            double spec = specialtyBonus(hostType, cat);
            double mult = priceMultiplier(sold, spec, isAlly);
            int pct = (int) Math.round(mult * 100.0);

            List<String> lore = new ArrayList<>();
            lore.add("§7Текущий курс: §e" + pct + "% " + demandLabel(mult));
            if (spec > 0.0) {
                lore.add("§a★ Специализация города (+" + (int) Math.round(spec * 100) + "%)");
            }
            if (isAlly) {
                lore.add("§b✦ Бонус союзника (+10%)");
            }
            lore.add("§7Продано в этом городе: §f" + sold + " шт.");
            lore.add("§8Чем больше продаёшь — тем ниже курс.");
            inv.setItem(i, makeIcon(cat.getIcon(), "§f§l" + cat.getLabel(), lore));
        }

        // Bottom row (45..53)
        ItemStack glass = makeIcon(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int s = 45; s < 54; s++) {
            inv.setItem(s, glass);
        }

        // Calculate live preview of items placed in slots 9..44
        PreviewQuote quote = computeQuote(inv, hostCityId, hostType, isForeign, isAlly);

        inv.setItem(45, makeIcon(Material.HOPPER, "§e§lЗагрузить товары из инвентаря",
                List.of("§7Переносит все продаваемые товары", "§7из твоего инвентаря на прилавок.")));

        List<String> treasuryLore = new ArrayList<>();
        treasuryLore.add("§7Выручка в казну: §a+" + quote.totalSellerEmeralds + " изумр.");
        if (isForeign && quote.totalHostTax > 0) {
            treasuryLore.add("§7Пошлина городу-хозяину: §e+" + quote.totalHostTax + " изумр. (10%)");
        }
        treasuryLore.add(playerCityId != null ? "§aКлик — продать в казну своего города!" : "§cВы не состоите в городе.");
        inv.setItem(47, makeIcon(Material.EMERALD_BLOCK, "§a§lПродать → В казну города", treasuryLore));

        List<String> infoLore = new ArrayList<>();
        infoLore.add("§7Товаров на прилавке: §f" + quote.itemCount + " шт.");
        infoLore.add("§7Оценка сделки: §a" + quote.totalSellerEmeralds + " изумр.");
        if (isForeign) {
            infoLore.add("§b✈ Вы в чужом городе!");
            infoLore.add("§7Если дома цены упали — здесь выгоднее.");
        }
        infoLore.add("§8Непроданные вещи вернутся при закрытии.");
        inv.setItem(49, makeIcon(Material.BOOK, "§6§lИтог сделки", infoLore));

        List<String> pocketLore = new ArrayList<>();
        pocketLore.add("§7Выручка на руки: §a+" + quote.totalSellerEmeralds + " изумр.");
        if (isForeign && quote.totalHostTax > 0) {
            pocketLore.add("§7Пошлина городу-хозяину: §e+" + quote.totalHostTax + " изумр.");
        }
        pocketLore.add("§eКлик — продать и получить изумруды!");
        inv.setItem(51, makeIcon(Material.EMERALD, "§e§lПродать → Себе в карман", pocketLore));
    }

    private record PreviewQuote(int itemCount, int totalSellerEmeralds, int totalHostTax, Map<MarketCategory, Integer> countsByCat) {}

    private PreviewQuote computeQuote(Inventory inv, String hostCityId, CityGovernance.CityType hostType,
                                      boolean isForeign, boolean isAlly) {
        Map<MarketCategory, Double> baseByCat = new EnumMap<>(MarketCategory.class);
        Map<MarketCategory, Integer> countByCat = new EnumMap<>(MarketCategory.class);
        int totalItems = 0;

        for (int s = 9; s <= 44; s++) {
            ItemStack it = inv.getItem(s);
            if (it == null || it.getType() == Material.AIR) continue;
            MarketCategory cat = categoryForMaterial(it.getType());
            double unit = baseUnitPrice(it.getType());
            if (cat == null || unit <= 0.0) continue;
            double stackBase = unit * it.getAmount();
            // Slight bonus for enchanted gear
            if (it.getType() != Material.ENCHANTED_BOOK && !it.getEnchantments().isEmpty()) {
                stackBase *= 1.35;
            }
            baseByCat.merge(cat, stackBase, Double::sum);
            countByCat.merge(cat, it.getAmount(), Integer::sum);
            totalItems += it.getAmount();
        }

        int totalSeller = 0;
        int totalTax = 0;
        for (Map.Entry<MarketCategory, Double> entry : baseByCat.entrySet()) {
            MarketCategory cat = entry.getKey();
            int currentSold = getSoldCount(hostCityId, cat);
            int batchCount = countByCat.getOrDefault(cat, 0);
            // Average multiplier across batch so selling 2 stacks at once doesn't bypass price drop
            double spec = specialtyBonus(hostType, cat);
            double multStart = priceMultiplier(currentSold, spec, isAlly);
            double multEnd = priceMultiplier(currentSold + batchCount, spec, isAlly);
            double avgMult = (multStart + multEnd) * 0.5;
            SaleResult res = calculateSale(entry.getValue(), avgMult, isForeign);
            totalSeller += res.sellerEmeralds();
            totalTax += res.hostCityTax();
        }
        return new PreviewQuote(totalItems, totalSeller, totalTax, countByCat);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MerchantMenuHolder holder)) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;

        int raw = event.getRawSlot();
        Inventory top = event.getInventory();

        // Top info row (0..8) and bottom control row (45..53) are protected
        if ((raw >= 0 && raw <= 8) || (raw >= 45 && raw <= 53)) {
            event.setCancelled(true);
            if (raw == 45) {
                loadSellablesFromPlayer(player, top);
                refreshMenuChrome(top, player, holder.getHostCityId());
                player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.7f, 1.2f);
            } else if (raw == 47) {
                executeSale(player, top, holder.getHostCityId(), true);
            } else if (raw == 51) {
                executeSale(player, top, holder.getHostCityId(), false);
            }
            return;
        }

        // Refresh quote on next tick after player moves items in/out of slots 9..44
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && player.getOpenInventory().getTopInventory().getHolder() == holder) {
                refreshMenuChrome(top, player, holder.getHostCityId());
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMenuDrag(InventoryDragEvent event) {
        if (!(event.getInventory().getHolder() instanceof MerchantMenuHolder holder)) return;
        for (int raw : event.getRawSlots()) {
            if ((raw >= 0 && raw <= 8) || (raw >= 45 && raw <= 53)) {
                event.setCancelled(true);
                return;
            }
        }
        if (event.getWhoClicked() instanceof Player player) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline() && player.getOpenInventory().getTopInventory().getHolder() == holder) {
                    refreshMenuChrome(event.getInventory(), player, holder.getHostCityId());
                }
            });
        }
    }

    @EventHandler
    public void onMenuClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof MerchantMenuHolder)) return;
        if (!(event.getPlayer() instanceof Player player)) return;

        Inventory top = event.getInventory();
        for (int s = 9; s <= 44; s++) {
            ItemStack it = top.getItem(s);
            if (it == null || it.getType() == Material.AIR) continue;
            top.setItem(s, null);
            Map<Integer, ItemStack> leftover = player.getInventory().addItem(it);
            for (ItemStack drop : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), drop);
            }
        }
    }

    private void loadSellablesFromPlayer(Player player, Inventory top) {
        Inventory pInv = player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack it = pInv.getItem(i);
            if (it == null || it.getType() == Material.AIR) continue;
            if (categoryForMaterial(it.getType()) == null || baseUnitPrice(it.getType()) <= 0.0) continue;
            int freeSlot = findFreeCounterSlot(top);
            if (freeSlot == -1) break;
            top.setItem(freeSlot, it.clone());
            pInv.setItem(i, null);
        }
    }

    private int findFreeCounterSlot(Inventory top) {
        for (int s = 9; s <= 44; s++) {
            ItemStack it = top.getItem(s);
            if (it == null || it.getType() == Material.AIR) return s;
        }
        return -1;
    }

    private void executeSale(Player player, Inventory top, String hostCityId, boolean toTreasury) {
        String playerCityId = sultanate.getPlayerCity(player);
        if (toTreasury && playerCityId == null) {
            player.sendMessage("§cВы не состоите в городе — выберите продажу «Себе в карман».");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.9f, 1.0f);
            return;
        }

        boolean isForeign = playerCityId == null || !playerCityId.equals(hostCityId);
        boolean isAlly = playerCityId != null && !playerCityId.equals(hostCityId)
                && diplomacy != null && diplomacy.areAllies(playerCityId, hostCityId);
        CityGovernance.CityType hostType = sultanate.getCityType(hostCityId);

        PreviewQuote quote = computeQuote(top, hostCityId, hostType, isForeign, isAlly);
        if (quote.itemCount() <= 0 || quote.totalSellerEmeralds() <= 0) {
            player.sendMessage("§eПоложи на прилавок товары, произведённые жителями (или нажми Воронку слева).");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        // Consume sold items from slots 9..44 (leave non-sellable items untouched!)
        for (int s = 9; s <= 44; s++) {
            ItemStack it = top.getItem(s);
            if (it == null || it.getType() == Material.AIR) continue;
            if (categoryForMaterial(it.getType()) != null && baseUnitPrice(it.getType()) > 0.0) {
                top.setItem(s, null);
            }
        }

        // Update city saturation
        for (Map.Entry<MarketCategory, Integer> entry : quote.countsByCat().entrySet()) {
            addSoldCount(hostCityId, entry.getKey(), entry.getValue());
        }

        // Payout
        if (toTreasury) {
            sultanate.addCityTreasury(playerCityId, quote.totalSellerEmeralds());
        } else {
            int rem = quote.totalSellerEmeralds();
            while (rem > 0) {
                int stack = Math.min(64, rem);
                Map<Integer, ItemStack> left = player.getInventory().addItem(new ItemStack(Material.EMERALD, stack));
                for (ItemStack drop : left.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), drop);
                }
                rem -= stack;
            }
        }

        // Foreign host city trade tax
        if (isForeign && quote.totalHostTax() > 0) {
            sultanate.addCityTreasury(hostCityId, quote.totalHostTax());
            sultanate.notifyCity(hostCityId, "§6[Рынок] §fТорговец §e" + player.getName()
                    + " §fпродал товары у вашего Скупщика! Пошлина в казну: §a+" + quote.totalHostTax() + " изумр.");
        }

        plugin.saveConfig();
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.2f);
        player.sendMessage("§a✔ Продано §f" + quote.itemCount() + " шт. §aза §e" + quote.totalSellerEmeralds() + " изумр. "
                + (toTreasury ? "§7(зачислено в казну города)" : "§7(выдано в инвентарь)"));
        if (quote.totalSellerEmeralds() >= 10 && plugin.getReligionModule() != null) {
            plugin.getReligionModule().awardSecularCityAction(player, 2, "Торговля через Скупщика", 180_000L);
        }
        refreshMenuChrome(top, player, hostCityId);
    }

    private ItemStack makeIcon(Material mat, String title, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(title);
            if (lore != null && !lore.isEmpty()) {
                meta.setLore(lore);
            }
            item.setItemMeta(meta);
        }
        return item;
    }
}
