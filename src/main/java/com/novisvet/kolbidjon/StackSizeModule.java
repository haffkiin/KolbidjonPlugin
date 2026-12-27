package com.novisvet.kolbidjon;

import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.BlockState;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.Furnace;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockCookEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.inventory.FurnaceSmeltEvent;
import org.bukkit.event.inventory.FurnaceStartSmeltEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.BlastingRecipe;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.CampfireRecipe;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.SmokingRecipe;
import org.bukkit.inventory.StonecuttingRecipe;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Модуль увеличенного размера стака (по умолчанию 67 вместо 64).
 *
 * Работает на нативном Paper 26.2 Data Components API (DataComponentTypes.MAX_STACK_SIZE, 1..99),
 * поэтому отображается и стакается нативно на ванильном клиенте без модов и без NMS-хаков.
 *
 * Не трогает:
 * - нестакаемые предметы (инструменты, броня, зелья, шалкеры, кровати — defaultMax == 1);
 * - 16-стак предметы (эндер-жемчуг, снежки, яйца, вёдра, таблички), если only-default-64 == true;
 * - кастомные предметы с явно заниженным max_stack_size (< 64);
 * - виртуальные GUI-меню плагинов.
 */
public final class StackSizeModule implements Listener {

    public static final int VANILLA_DEFAULT_STACK = 64;
    public static final int DEFAULT_MAX_STACK_SIZE = 67;
    public static final int MIN_STACK_SIZE = 1;
    public static final int MAX_SUPPORTED_STACK_SIZE = 99;

    private final JavaPlugin plugin;
    private boolean enabled;
    private int targetStackSize;
    private boolean onlyDefault64;

    public StackSizeModule(JavaPlugin plugin) {
        this.plugin = plugin;
        reloadSettings();
    }

    public static int clampStackSize(int requested) {
        if (requested < MIN_STACK_SIZE) {
            return MIN_STACK_SIZE;
        }
        if (requested > MAX_SUPPORTED_STACK_SIZE) {
            return MAX_SUPPORTED_STACK_SIZE;
        }
        return requested;
    }

    public static Integer parseTargetSizeArg(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            if (parsed < MIN_STACK_SIZE || parsed > MAX_SUPPORTED_STACK_SIZE) {
                return null;
            }
            return parsed;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static boolean isExcludedMaterial(Material material) {
        return material != null && isExcludedMaterialName(material.name());
    }

    /**
     * Материалы, которые в ванильном Minecraft сравниваются через
     * ItemStack.isSameItemSameComponents() с эталонным предметом в BlockEntity.
     * В частности, VaultBlockEntity.Server.isValidToInsert() сверяет ключ игрока с config.keyItem()
     * (чистый ванильный TRIAL_KEY / OMINOUS_TRIAL_KEY без патча max_stack_size=67).
     */
    public static boolean isExcludedMaterialName(String materialName) {
        if (materialName == null) {
            return false;
        }
        return "TRIAL_KEY".equals(materialName)
                || "OMINOUS_TRIAL_KEY".equals(materialName);
    }

    public static boolean shouldApplyStackSize(
            int vanillaDefaultMaxStack,
            Integer currentComponentValue,
            boolean isHoneyBottle,
            int targetSize,
            boolean onlyDefault64,
            boolean enabled
    ) {
        return shouldApplyStackSize(
                vanillaDefaultMaxStack,
                currentComponentValue,
                isHoneyBottle,
                false,
                targetSize,
                onlyDefault64,
                enabled
        );
    }

    public static boolean shouldApplyStackSize(
            int vanillaDefaultMaxStack,
            Integer currentComponentValue,
            boolean isHoneyBottle,
            boolean excludedMaterial,
            int targetSize,
            boolean onlyDefault64,
            boolean enabled
    ) {
        if (excludedMaterial || !enabled || targetSize == VANILLA_DEFAULT_STACK) {
            return false;
        }
        if (vanillaDefaultMaxStack <= 1) {
            return false;
        }
        if (onlyDefault64 && vanillaDefaultMaxStack != VANILLA_DEFAULT_STACK && !isHoneyBottle) {
            return false;
        }
        if (currentComponentValue != null && currentComponentValue == targetSize) {
            return false;
        }
        // Не ломаем кастомные предметы, которым специально задали меньший стак (например, 1 на базе PAPER)
        if (!isHoneyBottle
                && currentComponentValue != null
                && currentComponentValue != vanillaDefaultMaxStack
                && currentComponentValue < VANILLA_DEFAULT_STACK) {
            return false;
        }
        return true;
    }

    public static boolean shouldResetStackSize(
            int vanillaDefaultMaxStack,
            Integer currentComponentValue,
            int amount,
            boolean enabled,
            int targetSize
    ) {
        return shouldResetStackSize(vanillaDefaultMaxStack, currentComponentValue, amount, false, enabled, targetSize);
    }

    public static boolean shouldResetStackSize(
            int vanillaDefaultMaxStack,
            Integer currentComponentValue,
            int amount,
            boolean excludedMaterial,
            boolean enabled,
            int targetSize
    ) {
        if (!excludedMaterial && enabled && targetSize != VANILLA_DEFAULT_STACK) {
            return false;
        }
        if (vanillaDefaultMaxStack != VANILLA_DEFAULT_STACK) {
            return false;
        }
        if (currentComponentValue == null || currentComponentValue <= VANILLA_DEFAULT_STACK) {
            return false;
        }
        return amount <= VANILLA_DEFAULT_STACK;
    }

    public static int computeEffectiveInventoryMaxStack(
            int currentMax,
            int targetSize,
            boolean enabled,
            boolean hasOversizedStack
    ) {
        if (currentMax < VANILLA_DEFAULT_STACK) {
            return currentMax;
        }
        if (enabled && targetSize > VANILLA_DEFAULT_STACK) {
            if (hasOversizedStack && currentMax > targetSize) {
                return currentMax;
            }
            return targetSize;
        }
        return hasOversizedStack ? currentMax : VANILLA_DEFAULT_STACK;
    }

    public static boolean isFurnaceType(InventoryType type) {
        return type != null && isFurnaceTypeName(type.name());
    }

    public static boolean isFurnaceTypeName(String typeName) {
        if (typeName == null) {
            return false;
        }
        return "FURNACE".equals(typeName)
                || "BLAST_FURNACE".equals(typeName)
                || "SMOKER".equals(typeName);
    }

    public static boolean shouldSyncRecipeResult(
            int vanillaDefaultMaxStack,
            Integer currentComponentValue,
            boolean isHoneyBottle,
            int targetSize,
            boolean onlyDefault64,
            boolean enabled
    ) {
        return shouldApplyStackSize(vanillaDefaultMaxStack, currentComponentValue, isHoneyBottle, targetSize, onlyDefault64, enabled)
                || shouldResetStackSize(vanillaDefaultMaxStack, currentComponentValue, 1, enabled, targetSize);
    }

    public void reloadSettings() {
        this.enabled = plugin.getConfig().getBoolean("stack-size.enabled", true);
        this.targetStackSize = clampStackSize(
                plugin.getConfig().getInt("stack-size.max-stack-size", DEFAULT_MAX_STACK_SIZE)
        );
        this.onlyDefault64 = plugin.getConfig().getBoolean("stack-size.only-default-64", true);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getTargetStackSize() {
        return targetStackSize;
    }

    public boolean isOnlyDefault64() {
        return onlyDefault64;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        plugin.getConfig().set("stack-size.enabled", enabled);
        plugin.saveConfig();
        syncRecipes();
        normalizeAllOnlinePlayers();
    }

    public void setTargetStackSize(int size) {
        int clamped = clampStackSize(size);
        this.targetStackSize = clamped;
        this.enabled = clamped != VANILLA_DEFAULT_STACK;
        plugin.getConfig().set("stack-size.max-stack-size", clamped);
        plugin.getConfig().set("stack-size.enabled", this.enabled);
        plugin.saveConfig();
        syncRecipes();
        normalizeAllOnlinePlayers();
    }

    /**
     * Синхронизирует результаты рецептов переплавки (печь, плавильня, коптильня, костёр)
     * и камнереза с текущим целевым размером стака.
     *
     * Критично для Paper 26.2: AbstractFurnaceBlockEntity.canBurn() проверяет
     * ItemStack.isSameItemSameComponents(outputSlot, recipeResult) и
     * outputSlot.getCount() < recipeResult.getMaxStackSize(). Без синхронизации рецептов
     * печка останавливается намертво после 1-го слитка или на 64.
     */
    public int syncRecipes() {
        List<Recipe> toReplace = new ArrayList<>();
        Iterator<Recipe> it = Bukkit.recipeIterator();
        while (it.hasNext()) {
            Recipe recipe = it.next();
            if (recipe instanceof CookingRecipe<?> cooking) {
                ItemStack res = cooking.getResult();
                if (needsRecipeSync(res) && cooking.getInputChoice() != null) {
                    toReplace.add(cooking);
                }
            } else if (recipe instanceof StonecuttingRecipe stone) {
                ItemStack res = stone.getResult();
                if (needsRecipeSync(res) && stone.getInputChoice() != null) {
                    toReplace.add(stone);
                }
            }
        }
        if (toReplace.isEmpty()) {
            return 0;
        }
        int updated = 0;
        for (Recipe recipe : toReplace) {
            try {
                if (recipe instanceof CookingRecipe<?> cooking) {
                    NamespacedKey key = cooking.getKey();
                    ItemStack result = cooking.getResult().clone();
                    if (!normalizeItem(result)) {
                        continue;
                    }
                    RecipeChoice choice = cooking.getInputChoice();
                    CookingRecipe<?> replacement = cloneCookingRecipe(cooking, key, result, choice);
                    if (replacement == null) {
                        continue;
                    }
                    replacement.setGroup(cooking.getGroup());
                    replacement.setCategory(cooking.getCategory());
                    Bukkit.removeRecipe(key, false);
                    if (Bukkit.addRecipe(replacement, false)) {
                        updated++;
                    }
                } else if (recipe instanceof StonecuttingRecipe stone) {
                    NamespacedKey key = stone.getKey();
                    ItemStack result = stone.getResult().clone();
                    if (!normalizeItem(result)) {
                        continue;
                    }
                    StonecuttingRecipe replacement = new StonecuttingRecipe(key, result, stone.getInputChoice());
                    replacement.setGroup(stone.getGroup());
                    Bukkit.removeRecipe(key, false);
                    if (Bukkit.addRecipe(replacement, false)) {
                        updated++;
                    }
                }
            } catch (Exception ex) {
                plugin.getLogger().warning("[StackSize] Failed to sync recipe: " + ex.getMessage());
            }
        }
        if (updated > 0) {
            Bukkit.updateRecipes();
            plugin.getLogger().info("[StackSize] Synced " + updated + " cooking/stonecutting recipes to max stack "
                    + (enabled ? targetStackSize : VANILLA_DEFAULT_STACK));
        }
        return updated;
    }

    private boolean needsRecipeSync(ItemStack result) {
        if (result == null || result.getType().isAir() || result.getAmount() <= 0) {
            return false;
        }
        Material type = result.getType();
        int vanillaDefault = type.getMaxStackSize();
        boolean isHoney = type == Material.HONEY_BOTTLE;
        Integer current = result.getData(DataComponentTypes.MAX_STACK_SIZE);
        return shouldSyncRecipeResult(vanillaDefault, current, isHoney, targetStackSize, onlyDefault64, enabled);
    }

    private static CookingRecipe<?> cloneCookingRecipe(
            CookingRecipe<?> original,
            NamespacedKey key,
            ItemStack result,
            RecipeChoice choice
    ) {
        float exp = original.getExperience();
        int time = original.getCookingTime();
        if (original instanceof FurnaceRecipe) {
            return new FurnaceRecipe(key, result, choice, exp, time);
        }
        if (original instanceof BlastingRecipe) {
            return new BlastingRecipe(key, result, choice, exp, time);
        }
        if (original instanceof SmokingRecipe) {
            return new SmokingRecipe(key, result, choice, exp, time);
        }
        if (original instanceof CampfireRecipe) {
            return new CampfireRecipe(key, result, choice, exp, time);
        }
        return null;
    }

    public void normalizeAllOnlinePlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            normalizeInventory(player.getInventory());
            normalizeInventory(player.getEnderChest());
        }
    }

    public boolean handleAdminCommand(CommandSender sender, String[] args) {
        if (args.length < 2 || args[1].equalsIgnoreCase("status") || args[1].equalsIgnoreCase("статус")) {
            sender.sendMessage("§6[Размер стака] §fСтатус: "
                    + (enabled ? "§aВКЛЮЧЁН (§e" + targetStackSize + "§a)" : "§cВЫКЛЮЧЕН (§764§c)")
                    + " §7| Только 64-предметы: §f" + (onlyDefault64 ? "да" : "нет"));
            sender.sendMessage("§7Команды: §f/kolbidjon stacksize <on|off|status|1..99>");
            return true;
        }
        String arg = args[1].toLowerCase(java.util.Locale.ROOT);
        if (arg.equals("on") || arg.equals("вкл")) {
            if (targetStackSize == VANILLA_DEFAULT_STACK) {
                setTargetStackSize(DEFAULT_MAX_STACK_SIZE);
            } else {
                setEnabled(true);
            }
            sender.sendMessage("§a[Размер стака] §fВключён: максимальный стак теперь §e" + targetStackSize + "§f!");
            return true;
        }
        if (arg.equals("off") || arg.equals("выкл")) {
            setEnabled(false);
            sender.sendMessage("§e[Размер стака] §fВыключен (новые и ≤64 стаки вернутся к 64; стаки >64 не пропадут).");
            return true;
        }
        Integer parsed = parseTargetSizeArg(arg);
        if (parsed != null) {
            setTargetStackSize(parsed);
            if (parsed == VANILLA_DEFAULT_STACK) {
                sender.sendMessage("§e[Размер стака] §fВозвращён стандартный размер стака §e64§f.");
            } else {
                sender.sendMessage("§a[Размер стака] §fМаксимальный размер стака установлен на §e" + parsed + "§f!");
            }
            return true;
        }
        sender.sendMessage("§eИспользование: §f/kolbidjon stacksize <on|off|status|1..99>");
        return true;
    }

    /**
     * Приводит ItemStack к текущему целевому размеру стака (или безопасно откатывает к 64).
     * Возвращает true, если предмет был изменён.
     */
    public boolean normalizeItem(ItemStack item) {
        if (item == null || item.getType().isAir() || item.getAmount() <= 0) {
            return false;
        }
        Material type = item.getType();
        int vanillaDefault = type.getMaxStackSize();
        boolean isHoney = type == Material.HONEY_BOTTLE;
        boolean excluded = isExcludedMaterial(type);
        Integer current = item.getData(DataComponentTypes.MAX_STACK_SIZE);

        if (shouldApplyStackSize(vanillaDefault, current, isHoney, excluded, targetStackSize, onlyDefault64, enabled)) {
            item.setData(DataComponentTypes.MAX_STACK_SIZE, targetStackSize);
            return true;
        }
        if (shouldResetStackSize(vanillaDefault, current, item.getAmount(), excluded, enabled, targetStackSize)) {
            item.resetData(DataComponentTypes.MAX_STACK_SIZE);
            return true;
        }
        return false;
    }

    public void applyInventoryMaxStack(Inventory inv) {
        if (inv == null) {
            return;
        }
        if (inv instanceof DoubleChestInventory dci) {
            applyInventoryMaxStack(dci.getLeftSide());
            applyInventoryMaxStack(dci.getRightSide());
        }
        boolean hasOversized = hasOversizedStack(inv);
        int currentMax = inv.getMaxStackSize();
        int desired = computeEffectiveInventoryMaxStack(currentMax, targetStackSize, enabled, hasOversized);
        if (desired != currentMax) {
            inv.setMaxStackSize(desired);
        }
    }

    private static boolean hasOversizedStack(Inventory inv) {
        int size = inv.getSize();
        for (int i = 0; i < size; i++) {
            ItemStack item = inv.getItem(i);
            if (item != null && !item.getType().isAir() && item.getAmount() > VANILLA_DEFAULT_STACK) {
                return true;
            }
        }
        return false;
    }

    public void normalizeInventory(Inventory inv) {
        if (inv == null) {
            return;
        }
        applyInventoryMaxStack(inv);
        int size = inv.getSize();
        for (int i = 0; i < size; i++) {
            ItemStack item = inv.getItem(i);
            if (normalizeItem(item)) {
                inv.setItem(i, item);
            }
        }
    }

    private static boolean isRealContainer(Inventory inv) {
        if (inv == null) {
            return false;
        }
        if (inv instanceof PlayerInventory) {
            return true;
        }
        InventoryType type = inv.getType();
        return switch (type) {
            case PLAYER, CRAFTING, CREATIVE, ENDER_CHEST, WORKBENCH, FURNACE, BLAST_FURNACE, SMOKER,
                    BREWING, ANVIL, SMITHING, GRINDSTONE, LOOM, STONECUTTER, CARTOGRAPHY, ENCHANTING,
                    BEACON, MERCHANT, CRAFTER, CHISELED_BOOKSHELF, COMPOSTER, LECTERN -> true;
            default -> {
                InventoryHolder holder = inv.getHolder();
                yield holder instanceof BlockInventoryHolder
                        || holder instanceof DoubleChest
                        || holder instanceof Entity;
            }
        };
    }

    private static boolean isOutputWorkstation(InventoryType type) {
        return switch (type) {
            case MERCHANT, STONECUTTER, LOOM, CARTOGRAPHY, WORKBENCH, CRAFTING, SMITHING, ANVIL, GRINDSTONE,
                    FURNACE, BLAST_FURNACE, SMOKER, BREWING -> true;
            default -> false;
        };
    }

    // === Слушатели событий ===

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        normalizeInventory(player.getInventory());
        normalizeInventory(player.getEnderChest());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        for (Item itemEntity : event.getItems()) {
            ItemStack stack = itemEntity.getItemStack();
            if (normalizeItem(stack)) {
                itemEntity.setItemStack(stack);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        Item entity = event.getEntity();
        ItemStack stack = entity.getItemStack();
        if (normalizeItem(stack)) {
            entity.setItemStack(stack);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onItemMerge(ItemMergeEvent event) {
        ItemStack first = event.getEntity().getItemStack();
        if (normalizeItem(first)) {
            event.getEntity().setItemStack(first);
        }
        ItemStack target = event.getTarget().getItemStack();
        if (normalizeItem(target)) {
            event.getTarget().setItemStack(target);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEntityPickup(EntityPickupItemEvent event) {
        Item entity = event.getItem();
        ItemStack stack = entity.getItemStack();
        if (normalizeItem(stack)) {
            entity.setItemStack(stack);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInventoryPickup(InventoryPickupItemEvent event) {
        applyInventoryMaxStack(event.getInventory());
        Item entity = event.getItem();
        ItemStack stack = entity.getItemStack();
        if (normalizeItem(stack)) {
            entity.setItemStack(stack);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInventoryMove(InventoryMoveItemEvent event) {
        Inventory source = event.getSource();
        Inventory dest = event.getDestination();
        if (isRealContainer(source)) {
            applyInventoryMaxStack(source);
        }
        if (isRealContainer(dest)) {
            applyInventoryMaxStack(dest);
            if (dest instanceof FurnaceInventory fi) {
                ItemStack existingOut = fi.getResult();
                if (normalizeItem(existingOut)) {
                    fi.setResult(existingOut);
                }
            }
        }
        ItemStack stack = event.getItem();
        if (normalizeItem(stack)) {
            event.setItem(stack);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLootGenerate(LootGenerateEvent event) {
        List<ItemStack> loot = event.getLoot();
        for (int i = 0; i < loot.size(); i++) {
            ItemStack item = loot.get(i);
            if (normalizeItem(item)) {
                loot.set(i, item);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        ItemStack result = event.getInventory().getResult();
        if (normalizeItem(result)) {
            event.getInventory().setResult(result);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCrafterCraft(CrafterCraftEvent event) {
        ItemStack result = event.getResult();
        if (normalizeItem(result)) {
            event.setResult(result);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFurnaceBurn(FurnaceBurnEvent event) {
        BlockState state = event.getBlock().getState();
        if (state instanceof Furnace furnace) {
            normalizeInventory(furnace.getInventory());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onFurnaceStartSmelt(FurnaceStartSmeltEvent event) {
        BlockState state = event.getBlock().getState();
        if (state instanceof Furnace furnace) {
            normalizeInventory(furnace.getInventory());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFurnaceSmelt(FurnaceSmeltEvent event) {
        BlockState state = event.getBlock().getState();
        if (state instanceof Furnace furnace) {
            FurnaceInventory fi = furnace.getInventory();
            applyInventoryMaxStack(fi);
            ItemStack existingOut = fi.getResult();
            if (normalizeItem(existingOut)) {
                fi.setResult(existingOut);
            }
        }
        ItemStack result = event.getResult();
        if (normalizeItem(result)) {
            event.setResult(result);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onFurnaceExtract(FurnaceExtractEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                normalizeInventory(player.getInventory());
            }
        }, 1L);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockCook(BlockCookEvent event) {
        ItemStack result = event.getResult();
        if (normalizeItem(result)) {
            event.setResult(result);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        ItemStack result = event.getResult();
        if (normalizeItem(result)) {
            event.setResult(result);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareSmithing(PrepareSmithingEvent event) {
        ItemStack result = event.getResult();
        if (normalizeItem(result)) {
            event.setResult(result);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareGrindstone(PrepareGrindstoneEvent event) {
        ItemStack result = event.getResult();
        if (normalizeItem(result)) {
            event.setResult(result);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        normalizeInventory(event.getPlayer().getInventory());
        Inventory top = event.getInventory();
        if (isRealContainer(top)) {
            normalizeInventory(top);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        normalizeItem(event.getCursor());
        Inventory clicked = event.getClickedInventory();
        if (isRealContainer(clicked)) {
            applyInventoryMaxStack(clicked);
            ItemStack current = event.getCurrentItem();
            if (normalizeItem(current)) {
                event.setCurrentItem(current);
            }
        }
        Inventory top = event.getView().getTopInventory();
        if (isRealContainer(top)) {
            applyInventoryMaxStack(top);
        }
        if (top != null && isOutputWorkstation(top.getType()) && event.getWhoClicked() instanceof Player player) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    normalizeInventory(player.getInventory());
                }
            }, 1L);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (isRealContainer(top)) {
            applyInventoryMaxStack(top);
        }
        normalizeItem(event.getOldCursor());
        normalizeItem(event.getCursor());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemConsume(PlayerItemConsumeEvent event) {
        if (!enabled) {
            return;
        }
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                normalizeInventory(player.getInventory());
            }
        }, 1L);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInventoryCreative(InventoryCreativeEvent event) {
        ItemStack cursor = event.getCursor();
        if (normalizeItem(cursor)) {
            event.setCursor(cursor);
        }
        normalizeItem(event.getCurrentItem());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemHeld(PlayerItemHeldEvent event) {
        PlayerInventory inv = event.getPlayer().getInventory();
        ItemStack item = inv.getItem(event.getNewSlot());
        if (normalizeItem(item)) {
            inv.setItem(event.getNewSlot(), item);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerInteractVault(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.getClickedBlock() == null || event.getClickedBlock().getType() != Material.VAULT) {
            return;
        }
        ItemStack handItem = event.getItem();
        if (handItem == null || !isExcludedMaterial(handItem.getType())) {
            return;
        }
        if (normalizeItem(handItem)) {
            EquipmentSlot hand = event.getHand();
            if (hand == EquipmentSlot.HAND) {
                event.getPlayer().getInventory().setItemInMainHand(handItem);
            } else if (hand == EquipmentSlot.OFF_HAND) {
                event.getPlayer().getInventory().setItemInOffHand(handItem);
            }
        }
    }
}
