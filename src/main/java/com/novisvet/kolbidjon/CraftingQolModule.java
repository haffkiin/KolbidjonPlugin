package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.StonecuttingRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * QoL-рецепты крафта и стакания:
 * - 8 любых брёвен -> 4 сундука
 * - 2 любых бревна -> 16 палок
 * - Камнерез (Woodcutter) для всех видов дерева (из брёвен и из досок)
 * - Бутылочки мёда стакаются до 64
 */
public final class CraftingQolModule implements Listener {

    public static final int CHESTS_FROM_LOGS_AMOUNT = 4;
    public static final int STICKS_FROM_LOGS_AMOUNT = 16;
    public static final int HONEY_BOTTLE_MAX_STACK = 64;

    public static final List<String> WOOD_FAMILIES = List.of(
        "OAK", "SPRUCE", "BIRCH", "JUNGLE", "ACACIA", "DARK_OAK",
        "MANGROVE", "CHERRY", "PALE_OAK", "CRIMSON", "WARPED", "BAMBOO"
    );

    private static final List<String> WOODCUTTER_SUFFIXES = List.of(
        "STAIRS", "SLAB", "FENCE", "FENCE_GATE", "DOOR", "TRAPDOOR",
        "PRESSURE_PLATE", "BUTTON", "SIGN"
    );

    private final JavaPlugin plugin;
    private final List<NamespacedKey> registeredKeys = new ArrayList<>();

    public CraftingQolModule(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public static List<String> logMaterialNames(String family) {
        if ("CRIMSON".equals(family) || "WARPED".equals(family)) {
            return List.of(
                family + "_STEM",
                "STRIPPED_" + family + "_STEM",
                family + "_HYPHAE",
                "STRIPPED_" + family + "_HYPHAE"
            );
        }
        if ("BAMBOO".equals(family)) {
            return List.of("BAMBOO_BLOCK", "STRIPPED_BAMBOO_BLOCK");
        }
        return List.of(
            family + "_LOG",
            "STRIPPED_" + family + "_LOG",
            family + "_WOOD",
            "STRIPPED_" + family + "_WOOD"
        );
    }

    public static int woodcutterAmountFromPlank(String suffix) {
        return switch (suffix) {
            case "SLAB" -> 2;
            case "STICK" -> 2;
            default -> 1;
        };
    }

    public static int woodcutterAmountFromLog(String suffix) {
        return switch (suffix) {
            case "PLANKS" -> 4;
            case "SLAB" -> 8;
            case "FENCE_GATE" -> 2;
            case "STICK" -> 8;
            default -> 4;
        };
    }

    public void registerRecipes() {
        registeredKeys.clear();
        registerLogCraftingRecipes();
        registerWoodcutterRecipes();
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private void registerLogCraftingRecipes() {
        RecipeChoice logsChoice = new RecipeChoice.MaterialChoice(Tag.LOGS);

        // 8 любых брёвен -> 4 сундука
        NamespacedKey chestKey = new NamespacedKey(plugin, "qol_chests_from_logs");
        Bukkit.removeRecipe(chestKey);
        ShapedRecipe chestRecipe = new ShapedRecipe(chestKey, new ItemStack(Material.CHEST, CHESTS_FROM_LOGS_AMOUNT));
        chestRecipe.shape("LLL", "L L", "LLL");
        chestRecipe.setIngredient('L', logsChoice);
        Bukkit.addRecipe(chestRecipe);
        registeredKeys.add(chestKey);

        // 2 любых бревна -> 16 палок
        NamespacedKey stickKey = new NamespacedKey(plugin, "qol_sticks_from_logs");
        Bukkit.removeRecipe(stickKey);
        ShapedRecipe stickRecipe = new ShapedRecipe(stickKey, new ItemStack(Material.STICK, STICKS_FROM_LOGS_AMOUNT));
        stickRecipe.shape("L", "L");
        stickRecipe.setIngredient('L', logsChoice);
        Bukkit.addRecipe(stickRecipe);
        registeredKeys.add(stickKey);
    }

    private void registerWoodcutterRecipes() {
        for (String family : WOOD_FAMILIES) {
            String lower = family.toLowerCase(Locale.ROOT);
            Material planks = Material.matchMaterial(family + "_PLANKS");

            List<Material> logMats = new ArrayList<>();
            for (String logName : logMaterialNames(family)) {
                Material m = Material.matchMaterial(logName);
                if (m != null) {
                    logMats.add(m);
                }
            }

            if (!logMats.isEmpty()) {
                RecipeChoice logChoice = new RecipeChoice.MaterialChoice(logMats);
                if (planks != null) {
                    addStonecut("wc_" + lower + "_log_to_planks", new ItemStack(planks, woodcutterAmountFromLog("PLANKS")), logChoice);
                }
                for (String suffix : WOODCUTTER_SUFFIXES) {
                    Material out = Material.matchMaterial(family + "_" + suffix);
                    if (out != null) {
                        addStonecut("wc_" + lower + "_log_to_" + suffix.toLowerCase(Locale.ROOT),
                            new ItemStack(out, woodcutterAmountFromLog(suffix)), logChoice);
                    }
                }
                addStonecut("wc_" + lower + "_log_to_stick", new ItemStack(Material.STICK, woodcutterAmountFromLog("STICK")), logChoice);

                // Обычное бревно -> обтёсанное бревно на камнерезе
                Material baseLog = logMats.get(0);
                Material strippedLog = logMats.size() > 1 ? logMats.get(1) : null;
                if (strippedLog != null) {
                    addStonecut("wc_" + lower + "_strip", new ItemStack(strippedLog, 1), new RecipeChoice.MaterialChoice(baseLog));
                }
            }

            if (planks != null) {
                RecipeChoice plankChoice = new RecipeChoice.MaterialChoice(planks);
                for (String suffix : WOODCUTTER_SUFFIXES) {
                    Material out = Material.matchMaterial(family + "_" + suffix);
                    if (out != null) {
                        addStonecut("wc_" + lower + "_plank_to_" + suffix.toLowerCase(Locale.ROOT),
                            new ItemStack(out, woodcutterAmountFromPlank(suffix)), plankChoice);
                    }
                }
                addStonecut("wc_" + lower + "_plank_to_stick", new ItemStack(Material.STICK, woodcutterAmountFromPlank("STICK")), plankChoice);
            }
        }
    }

    private void addStonecut(String keyName, ItemStack result, RecipeChoice input) {
        NamespacedKey key = new NamespacedKey(plugin, keyName);
        Bukkit.removeRecipe(key);
        StonecuttingRecipe recipe = new StonecuttingRecipe(key, result, input);
        Bukkit.addRecipe(recipe);
        registeredKeys.add(key);
    }

    // === Стакание бутылочек мёда до 64 ===

    public static void applyHoneyStackSize(ItemStack item) {
        if (item == null || item.getType() != Material.HONEY_BOTTLE) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        if (!meta.hasMaxStackSize() || meta.getMaxStackSize() != HONEY_BOTTLE_MAX_STACK) {
            meta.setMaxStackSize(HONEY_BOTTLE_MAX_STACK);
            item.setItemMeta(meta);
        }
    }

    private void normalizePlayerHoney(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            applyHoneyStackSize(item);
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        player.discoverRecipes(registeredKeys);
        normalizePlayerHoney(player);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        applyHoneyStackSize(event.getItem().getItemStack());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        applyHoneyStackSize(event.getCurrentItem());
        applyHoneyStackSize(event.getCursor());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        applyHoneyStackSize(event.getInventory().getResult());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInteractHive(PlayerInteractEvent event) {
        ItemStack hand = event.getItem();
        if (hand != null && hand.getType() == Material.GLASS_BOTTLE) {
            Player player = event.getPlayer();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    normalizePlayerHoney(player);
                }
            }, 1L);
        }
    }
}
