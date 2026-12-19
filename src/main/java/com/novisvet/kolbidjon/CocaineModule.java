package com.novisvet.kolbidjon;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.entity.EntityDamageByBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class CocaineModule implements Listener, CommandExecutor, TabCompleter {

    public static final String ITEM_ID = "cocaine";
    public static final String SEEDS_ID = "coca_seeds";
    public static final String LEAF_ID = "coca_leaf";
    public static final String RECIPE_KEY_NAME = "recipe_cocaine";
    public static final String LEGACY_RECIPE_KEY_NAME = "recipe_cocaine";
    public static final int MAX_BUSH_STAGE = 3;

    private static final Set<String> PLANTABLE_GROUND = Set.of(
            "GRASS_BLOCK",
            "DIRT",
            "PODZOL",
            "COARSE_DIRT",
            "MOSS_BLOCK",
            "FARMLAND",
            "ROOTED_DIRT"
    );

    private static final Set<Material> SEED_SOURCE_BLOCKS = Set.of(
            Material.SHORT_GRASS,
            Material.TALL_GRASS,
            Material.FERN,
            Material.LARGE_FERN,
            Material.SWEET_BERRY_BUSH
    );

    public enum DoseOutcome {
        BOOST,
        OVERDRIVE,
        OVERDOSE
    }

    public record DoseResult(
            DoseOutcome outcome,
            int stackCount,
            int speedAmp,
            int speedTicks,
            int hasteAmp,
            int hasteTicks,
            int jumpTicks,
            int strengthTicks,
            int glowingTicks,
            int nauseaTicks,
            int blindnessTicks,
            int slownessTicks,
            int hungerTicks,
            double damage,
            int comedownDelaySeconds
    ) {}

    private static final class DoseState {
        int stacks;
        long lastDoseAtMs;
        int totalUses;
        BukkitTask comedownTask;
        long comedownAtMs;
    }

    private final KolbidjonPlugin plugin;
    private final Map<UUID, DoseState> states = new ConcurrentHashMap<>();
    private final Set<String> cocaPlants = ConcurrentHashMap.newKeySet();
    private final File dataFile;

    private NamespacedKey recipeKey;
    private BukkitTask growthTask;
    private boolean dirtyPlants = false;

    private boolean enabled = true;
    private long cooldownMs = 2_000L;
    private long stackWindowMs = 45_000L;
    private int overdriveAt = 2;
    private int overdoseAt = 3;
    private int comedownDelaySeconds = 22;
    private int growthTickSeconds = 30;
    private double growthChance = 0.25;

    public CocaineModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "coca_plants.yml");
        reloadSettings();
        loadPlants();
    }

    // --- Pure testable helpers ---

    public static int nextStackCount(int previousStacks, long lastDoseAtMs, long nowMs, long windowMs) {
        int normalizedPrev = Math.max(0, previousStacks);
        if (lastDoseAtMs <= 0L || windowMs <= 0L || nowMs < lastDoseAtMs || (nowMs - lastDoseAtMs) > windowMs) {
            return 1;
        }
        return normalizedPrev + 1;
    }

    public static long remainingCooldownMs(long lastUseAtMs, long nowMs, long cooldownMs) {
        if (lastUseAtMs <= 0L || cooldownMs <= 0L) {
            return 0L;
        }
        if (nowMs < lastUseAtMs) {
            return cooldownMs;
        }
        long elapsed = nowMs - lastUseAtMs;
        return Math.max(0L, cooldownMs - elapsed);
    }

    public static DoseResult computeDose(int recentStacks, int overdriveAt, int overdoseAt, int baseComedownDelaySec) {
        int stacks = Math.max(1, recentStacks);
        int safeOverdrive = Math.max(2, overdriveAt);
        int safeOverdose = Math.max(safeOverdrive + 1, overdoseAt);
        int safeDelay = Math.max(1, baseComedownDelaySec);

        if (stacks >= safeOverdose) {
            return new DoseResult(
                    DoseOutcome.OVERDOSE,
                    stacks,
                    0, 0,
                    0, 0,
                    0, 0, 0,
                    240, 80, 240, 300,
                    4.0,
                    0
            );
        }
        if (stacks >= safeOverdrive) {
            return new DoseResult(
                    DoseOutcome.OVERDRIVE,
                    stacks,
                    2, 500,
                    2, 500,
                    300, 300, 200,
                    0, 0, 0, 0,
                    1.0,
                    safeDelay + 5
            );
        }
        return new DoseResult(
                DoseOutcome.BOOST,
                stacks,
                1, 400,
                1, 400,
                300, 0, 0,
                0, 0, 0, 0,
                0.0,
                safeDelay
        );
    }

    public static double safeNewHealth(double currentHealth, double damage) {
        if (damage <= 0.0 || currentHealth <= 1.0) {
            return currentHealth;
        }
        return Math.max(1.0, currentHealth - damage);
    }

    public static boolean isValidGiveAmount(int amount) {
        return amount >= 1 && amount <= 64;
    }

    public static boolean isPlantableGround(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return false;
        }
        return PLANTABLE_GROUND.contains(materialName.trim().toUpperCase(Locale.ROOT));
    }

    public static int nextGrowthStage(int currentStage, int maxStage) {
        int safeMax = Math.max(1, maxStage);
        int clamped = Math.max(0, Math.min(safeMax, currentStage));
        return Math.min(safeMax, clamped + 1);
    }

    public static boolean isValidHarvestStage(int stage) {
        return stage >= MAX_BUSH_STAGE;
    }

    public static int harvestResetStage(int currentStage) {
        return currentStage >= MAX_BUSH_STAGE ? 1 : currentStage;
    }

    public static int computeLeafYield(int stage, double roll01) {
        if (stage < MAX_BUSH_STAGE) {
            return 0;
        }
        double clamped = Math.max(0.0, Math.min(0.999999, roll01));
        return 2 + (int) Math.floor(clamped * 3.0);
    }

    public static int computeSeedDropFromGrass(double roll01, boolean warmBiome) {
        double chance = warmBiome ? 0.15 : 0.04;
        return roll01 >= 0.0 && roll01 < chance ? 1 : 0;
    }

    public static String plantKey(String worldName, int x, int y, int z) {
        if (worldName == null || worldName.isBlank()) {
            return null;
        }
        return worldName + ":" + x + ":" + y + ":" + z;
    }

    private String plantKey(Block block) {
        if (block == null || block.getWorld() == null) {
            return null;
        }
        return plantKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
    }

    // --- Config, Data & Lifecycle ---

    public void reloadSettings() {
        this.enabled = plugin.getConfig().getBoolean("cocaine.enabled", true);
        double cdSec = plugin.getConfig().getDouble("cocaine.cooldown-seconds", 2.0);
        this.cooldownMs = Math.max(0L, Math.round(cdSec * 1000.0));
        double winSec = plugin.getConfig().getDouble("cocaine.stack-window-seconds", 45.0);
        this.stackWindowMs = Math.max(5_000L, Math.round(winSec * 1000.0));
        this.overdriveAt = Math.max(2, plugin.getConfig().getInt("cocaine.overdrive-at", 2));
        this.overdoseAt = Math.max(this.overdriveAt + 1, plugin.getConfig().getInt("cocaine.overdose-at", 3));
        this.comedownDelaySeconds = Math.max(5, plugin.getConfig().getInt("cocaine.comedown-delay-seconds", 22));
        this.growthTickSeconds = Math.max(10, plugin.getConfig().getInt("cocaine.growth-tick-seconds", 30));
        this.growthChance = Math.max(0.05, Math.min(1.0, plugin.getConfig().getDouble("cocaine.growth-chance", 0.25)));
    }

    public void loadPlants() {
        cocaPlants.clear();
        if (!dataFile.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(dataFile);
        List<String> list = yaml.getStringList("plants");
        for (String entry : list) {
            if (entry != null && !entry.isBlank()) {
                cocaPlants.add(entry.trim());
            }
        }
    }

    public void savePlants() {
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("plants", new ArrayList<>(cocaPlants));
        try {
            yaml.save(dataFile);
            dirtyPlants = false;
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save coca_plants.yml: " + e.getMessage());
        }
    }

    public void registerRecipes() {
        // Remove any old sugar-only recipe if present
        NamespacedKey oldKey = new NamespacedKey(plugin, LEGACY_RECIPE_KEY_NAME);
        try {
            if (Bukkit.getRecipe(oldKey) != null) {
                Bukkit.removeRecipe(oldKey);
            }
        } catch (Throwable ignored) {
        }

        // Processing recipe: 3x Coca Leaf + 1x Sugar -> 2x Cocaine
        recipeKey = new NamespacedKey(plugin, "recipe_cocaine_process");
        try {
            if (Bukkit.getRecipe(recipeKey) != null) {
                return;
            }
            ShapelessRecipe recipe = new ShapelessRecipe(recipeKey, createCocaine(2));
            RecipeChoice.ExactChoice leafChoice = new RecipeChoice.ExactChoice(createCocaLeaf(1));
            recipe.addIngredient(leafChoice);
            recipe.addIngredient(leafChoice);
            recipe.addIngredient(leafChoice);
            recipe.addIngredient(Material.SUGAR);
            Bukkit.addRecipe(recipe);
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to register cocaine processing recipe: " + e.getMessage());
        }
    }

    public void startTasks() {
        stopGrowthTask();
        long periodTicks = growthTickSeconds * 20L;
        growthTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickPlants, periodTicks, periodTicks);
    }

    private void stopGrowthTask() {
        if (growthTask != null) {
            growthTask.cancel();
            growthTask = null;
        }
    }

    public void stopTasks() {
        stopGrowthTask();
        for (DoseState state : states.values()) {
            cancelComedown(state);
        }
        states.clear();
        if (dirtyPlants) {
            savePlants();
        }
    }

    private void cancelComedown(DoseState state) {
        if (state.comedownTask != null) {
            state.comedownTask.cancel();
            state.comedownTask = null;
        }
        state.comedownAtMs = 0L;
    }

    private void tickPlants() {
        if (!enabled || cocaPlants.isEmpty()) {
            return;
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        List<String> toRemove = new ArrayList<>();
        for (String key : cocaPlants) {
            Block block = resolveLoadedBlock(key);
            if (block == null) {
                continue;
            }
            if (block.getType() != Material.SWEET_BERRY_BUSH) {
                toRemove.add(key);
                continue;
            }
            if (!(block.getBlockData() instanceof Ageable ageable)) {
                continue;
            }
            if (ageable.getAge() >= MAX_BUSH_STAGE) {
                continue;
            }
            if (rng.nextDouble() < growthChance) {
                int next = nextGrowthStage(ageable.getAge(), MAX_BUSH_STAGE);
                ageable.setAge(next);
                block.setBlockData(ageable, false);
                block.getWorld().spawnParticle(
                        Particle.HAPPY_VILLAGER,
                        block.getLocation().add(0.5, 0.5, 0.5),
                        3, 0.25, 0.2, 0.25, 0.01
                );
            }
        }
        if (!toRemove.isEmpty()) {
            toRemove.forEach(cocaPlants::remove);
            dirtyPlants = true;
        }
        if (dirtyPlants) {
            savePlants();
        }
    }

    private Block resolveLoadedBlock(String key) {
        String[] parts = key.split(":");
        if (parts.length != 4) {
            return null;
        }
        World world = Bukkit.getWorld(parts[0]);
        if (world == null) {
            return null;
        }
        try {
            int x = Integer.parseInt(parts[1]);
            int y = Integer.parseInt(parts[2]);
            int z = Integer.parseInt(parts[3]);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                return null;
            }
            return world.getBlockAt(x, y, z);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // --- Items & Detection ---

    public ItemStack createCocaine(int amount) {
        int clamped = Math.max(1, Math.min(64, amount));
        ItemStack item = new ItemStack(Material.SUGAR, clamped);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§f§lКокаин");
            meta.setLore(List.of(
                    "§7Переработанный из листьев коки порошок",
                    "",
                    "§bПКМ §7— закинуться дорожкой:",
                    "§a• 1× Кайф: §fСкорость II, Спешка II, Прыгучесть",
                    "§e• 2× Турбо: §fСкорость III, Спешка III, Сила I, Свечение",
                    "§c• 3× Передоз: §fТошнота, Слепота, Сердцебиение",
                    "",
                    "§8После кайфа жди лёгкий отходняк (снимается молоком).",
                    "§8Цикл выращивания: §f/cocaine recipe"
            ));
            meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, ITEM_ID);
            applyGlintAndRarity(meta, ItemRarity.RARE);
            item.setItemMeta(meta);
        }
        return item;
    }

    public ItemStack createCocaSeeds(int amount) {
        int clamped = Math.max(1, Math.min(64, amount));
        ItemStack item = new ItemStack(Material.MELON_SEEDS, clamped);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§a§lСемена коки");
            meta.setLore(List.of(
                    "§7Посади на землю, траву, подзол или мох",
                    "§7Растёт как куст (4 стадии), ускоряется §fкостной мукой§7.",
                    "§7Сбор зрелого куста (§fПКМ§7): §a2–4 Листа коки§7.",
                    "",
                    "§8Добыча: редкий дроп с травы, папоротников и кустов."
            ));
            meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, SEEDS_ID);
            applyGlintAndRarity(meta, ItemRarity.UNCOMMON);
            item.setItemMeta(meta);
        }
        return item;
    }

    public ItemStack createCocaLeaf(int amount) {
        int clamped = Math.max(1, Math.min(64, amount));
        ItemStack item = new ItemStack(Material.GREEN_DYE, clamped);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§2§lЛист коки");
            meta.setLore(List.of(
                    "§7Свежий урожай с куста коки.",
                    "§7Переработка на верстаке:",
                    "§f3× Лист коки §7+ §f1× Сахар §7→ §f2× Кокаин"
            ));
            meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, LEAF_ID);
            applyGlintAndRarity(meta, ItemRarity.UNCOMMON);
            item.setItemMeta(meta);
        }
        return item;
    }

    private void applyGlintAndRarity(ItemMeta meta, ItemRarity rarity) {
        try {
            meta.setEnchantmentGlintOverride(true);
            meta.setRarity(rarity);
        } catch (Throwable ignored) {
        }
    }

    private String getSpecialTag(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        return meta.getPersistentDataContainer().get(plugin.getSpecialItemKey(), PersistentDataType.STRING);
    }

    public boolean isCocaine(ItemStack item) {
        return item != null && item.getType() == Material.SUGAR && ITEM_ID.equals(getSpecialTag(item));
    }

    public boolean isCocaSeeds(ItemStack item) {
        return item != null && item.getType() == Material.MELON_SEEDS && SEEDS_ID.equals(getSpecialTag(item));
    }

    public boolean isCocaLeaf(ItemStack item) {
        return item != null && item.getType() == Material.GREEN_DYE && LEAF_ID.equals(getSpecialTag(item));
    }

    private boolean isCocaBush(Block block) {
        if (block == null || block.getType() != Material.SWEET_BERRY_BUSH) {
            return false;
        }
        String key = plantKey(block);
        return key != null && cocaPlants.contains(key);
    }

    private void consumeOneFromHand(Player player, EquipmentSlot hand, ItemStack item) {
        int newAmount = item.getAmount() - 1;
        if (newAmount <= 0) {
            if (hand == EquipmentSlot.HAND) {
                player.getInventory().setItemInMainHand(null);
            } else {
                player.getInventory().setItemInOffHand(null);
            }
        } else {
            item.setAmount(newAmount);
        }
    }

    // --- Events ---

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (recipeKey != null) {
            event.getPlayer().discoverRecipe(recipeKey);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        EquipmentSlot hand = event.getHand();
        if (hand != EquipmentSlot.HAND && hand != EquipmentSlot.OFF_HAND) {
            return;
        }
        ItemStack item = event.getItem();

        // 1. Planting coca seeds
        if (action == Action.RIGHT_CLICK_BLOCK && isCocaSeeds(item)) {
            event.setCancelled(true);
            Block clicked = event.getClickedBlock();
            if (clicked == null || !isPlantableGround(clicked.getType().name())) {
                event.getPlayer().sendActionBar(Component.text("§cСемена коки сажаются только на землю, траву, подзол или мох!"));
                return;
            }
            Block above = clicked.getRelative(BlockFace.UP);
            if (!above.getType().isAir()) {
                return;
            }
            above.setType(Material.SWEET_BERRY_BUSH, false);
            if (above.getBlockData() instanceof Ageable ageable) {
                ageable.setAge(0);
                above.setBlockData(ageable, false);
            }
            String key = plantKey(above);
            if (key != null) {
                cocaPlants.add(key);
                dirtyPlants = true;
            }
            consumeOneFromHand(event.getPlayer(), hand, item);
            above.getWorld().playSound(above.getLocation(), Sound.ITEM_CROP_PLANT, 0.9f, 1.0f);
            above.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, above.getLocation().add(0.5, 0.3, 0.5), 5, 0.25, 0.15, 0.25, 0.01);
            event.getPlayer().sendActionBar(Component.text("§aКуст коки посажен! §7(стадия 0/3)"));
            return;
        }

        // 2. Harvesting or inspecting a coca bush
        if (action == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null && isCocaBush(event.getClickedBlock())) {
            Block bush = event.getClickedBlock();
            // Allow bone meal to work naturally on immature bushes
            if (item != null && item.getType() == Material.BONE_MEAL
                    && bush.getBlockData() instanceof Ageable a && a.getAge() < MAX_BUSH_STAGE) {
                return;
            }
            event.setCancelled(true);
            if (!(bush.getBlockData() instanceof Ageable ageable)) {
                return;
            }
            int stage = ageable.getAge();
            if (!isValidHarvestStage(stage)) {
                if (hand == EquipmentSlot.HAND) {
                    event.getPlayer().sendActionBar(Component.text("§aКуст коки: §fстадия " + stage + "/" + MAX_BUSH_STAGE + " §7(ускорь костной мукой)"));
                }
                return;
            }
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            int leaves = computeLeafYield(stage, rng.nextDouble());
            Location dropLoc = bush.getLocation().add(0.5, 0.5, 0.5);
            bush.getWorld().dropItemNaturally(dropLoc, createCocaLeaf(leaves));
            if (rng.nextDouble() < 0.5) {
                bush.getWorld().dropItemNaturally(dropLoc, createCocaSeeds(1));
            }
            ageable.setAge(harvestResetStage(stage));
            bush.setBlockData(ageable, false);
            bush.getWorld().playSound(dropLoc, Sound.BLOCK_SWEET_BERRY_BUSH_PICK_BERRIES, 1.0f, 1.1f);
            bush.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, dropLoc, 10, 0.3, 0.25, 0.3, 0.02);
            event.getPlayer().sendActionBar(Component.text("§aСобрано: §f" + leaves + "× Лист коки"));
            return;
        }

        // 3. Using cocaine powder
        if ((action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) && isCocaine(item)) {
            if (event.useItemInHand() == Event.Result.DENY) {
                return;
            }
            event.setCancelled(true);
            handlePowderUse(event.getPlayer(), hand, item);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBushBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        // Rare seed drop from wild grass/ferns/bushes
        if (!isCocaBush(block) && SEED_SOURCE_BLOCKS.contains(block.getType())) {
            String biomeName = block.getBiome().getKey().getKey().toUpperCase(Locale.ROOT);
            boolean warmBiome = biomeName.contains("JUNGLE") || biomeName.contains("SAVANNA") || biomeName.contains("BADLANDS");
            int seeds = computeSeedDropFromGrass(ThreadLocalRandom.current().nextDouble(), warmBiome);
            if (seeds > 0) {
                block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.3, 0.5), createCocaSeeds(seeds));
            }
            return;
        }

        // Breaking a coca bush directly
        if (isCocaBush(block)) {
            event.setDropItems(false);
            String key = plantKey(block);
            if (key != null) {
                cocaPlants.remove(key);
                dirtyPlants = true;
            }
            int stage = (block.getBlockData() instanceof Ageable a) ? a.getAge() : 0;
            Location dropLoc = block.getLocation().add(0.5, 0.4, 0.5);
            if (isValidHarvestStage(stage)) {
                ThreadLocalRandom rng = ThreadLocalRandom.current();
                int leaves = computeLeafYield(stage, rng.nextDouble());
                block.getWorld().dropItemNaturally(dropLoc, createCocaLeaf(leaves));
                int seedCount = rng.nextDouble() < 0.6 ? 2 : 1;
                block.getWorld().dropItemNaturally(dropLoc, createCocaSeeds(seedCount));
            } else {
                block.getWorld().dropItemNaturally(dropLoc, createCocaSeeds(1));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBushGrow(BlockGrowEvent event) {
        if (isCocaBush(event.getBlock())) {
            event.getBlock().getWorld().spawnParticle(
                    Particle.HAPPY_VILLAGER,
                    event.getBlock().getLocation().add(0.5, 0.4, 0.5),
                    2, 0.2, 0.15, 0.2, 0.01
            );
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        String key = plantKey(event.getBlock());
        if (key != null && cocaPlants.remove(key)) {
            dirtyPlants = true;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        for (Block b : event.blockList()) {
            String key = plantKey(b);
            if (key != null && cocaPlants.remove(key)) {
                dirtyPlants = true;
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        for (Block b : event.blockList()) {
            String key = plantKey(b);
            if (key != null && cocaPlants.remove(key)) {
                dirtyPlants = true;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBushDamage(EntityDamageByBlockEvent event) {
        Block damager = event.getDamager();
        if (damager != null && isCocaBush(damager)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        boolean hasCocaLeaf = false;
        for (ItemStack stack : event.getInventory().getMatrix()) {
            if (isCocaine(stack) || isCocaSeeds(stack)) {
                event.getInventory().setResult(null);
                return;
            }
            if (isCocaLeaf(stack)) {
                hasCocaLeaf = true;
            }
        }
        // Only allow custom coca leaves in the cocaine processing recipe
        if (hasCocaLeaf) {
            ItemStack result = event.getInventory().getResult();
            if (result == null || !isCocaine(result)) {
                event.getInventory().setResult(null);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMilkConsume(PlayerItemConsumeEvent event) {
        if (event.getItem().getType() != Material.MILK_BUCKET) {
            return;
        }
        DoseState state = states.get(event.getPlayer().getUniqueId());
        if (state != null) {
            cancelComedown(state);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        DoseState state = states.remove(event.getEntity().getUniqueId());
        if (state != null) {
            cancelComedown(state);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        DoseState state = states.remove(event.getPlayer().getUniqueId());
        if (state != null) {
            cancelComedown(state);
        }
    }

    private void handlePowderUse(Player player, EquipmentSlot hand, ItemStack item) {
        if (!enabled) {
            player.sendMessage("§7[Кокаин] §cСейчас отключён в конфиге.");
            return;
        }

        long now = System.currentTimeMillis();
        DoseState state = states.computeIfAbsent(player.getUniqueId(), id -> new DoseState());
        long remaining = remainingCooldownMs(state.lastDoseAtMs, now, cooldownMs);
        if (remaining > 0L) {
            double sec = remaining / 1000.0;
            player.sendActionBar(Component.text(
                    String.format(Locale.ROOT, "§cПодожди %.1f сек перед следующей дорожкой!", sec)));
            return;
        }

        consumeOneFromHand(player, hand, item);

        int stack = nextStackCount(state.stacks, state.lastDoseAtMs, now, stackWindowMs);
        state.stacks = stack;
        state.lastDoseAtMs = now;
        state.totalUses++;
        cancelComedown(state);

        DoseResult result = computeDose(stack, overdriveAt, overdoseAt, comedownDelaySeconds);
        applyDose(player, state, result);
    }

    private void applyDose(Player player, DoseState state, DoseResult result) {
        Location eye = player.getEyeLocation();
        Location front = eye.clone().add(eye.getDirection().multiply(0.6));
        player.getWorld().spawnParticle(Particle.SNOWFLAKE, front, 14, 0.25, 0.2, 0.25, 0.03);
        player.getWorld().spawnParticle(Particle.CLOUD, front, 8, 0.2, 0.15, 0.2, 0.02);

        switch (result.outcome()) {
            case BOOST -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, result.speedTicks(), result.speedAmp(), false, true, true));
                player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, result.hasteTicks(), result.hasteAmp(), false, true, true));
                player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, result.jumpTicks(), 0, false, true, true));
                player.getWorld().playSound(eye, Sound.ENTITY_SNIFFER_SNIFFING, 0.9f, 1.35f);
                player.sendMessage("§f§l[Кокаин] §bШмыг! §fПошла жара — скорость и спешка на максимум §7(доза " + result.stackCount() + "/" + overdoseAt + ").");
            }
            case OVERDRIVE -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, result.speedTicks(), result.speedAmp(), false, true, true));
                player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, result.hasteTicks(), result.hasteAmp(), false, true, true));
                player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, result.jumpTicks(), 1, false, true, true));
                player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, result.strengthTicks(), 0, false, true, true));
                player.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, result.glowingTicks(), 0, false, false, true));
                player.getWorld().spawnParticle(Particle.END_ROD, eye, 18, 0.35, 0.35, 0.35, 0.05);
                player.getWorld().playSound(eye, Sound.ENTITY_SNIFFER_SNIFFING, 1.0f, 1.6f);
                player.getWorld().playSound(eye, Sound.ENTITY_WARDEN_HEARTBEAT, 0.55f, 1.25f);
                applyNonLethalDamage(player, result.damage());
                player.sendMessage("§f§l[Кокаин] §eТУРБО-РЕЖИМ! §fСердце колотится, ты светишься §c(следующая — передоз!).");
            }
            case OVERDOSE -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, result.nauseaTicks(), 0, false, true, true));
                player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, result.blindnessTicks(), 0, false, true, true));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, result.slownessTicks(), 1, false, true, true));
                player.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, result.hungerTicks(), 1, false, true, true));
                player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation().add(0, 1.0, 0), 25, 0.5, 0.5, 0.5, 0.05);
                player.getWorld().playSound(eye, Sound.ENTITY_WARDEN_HEARTBEAT, 1.0f, 0.85f);
                applyNonLethalDamage(player, result.damage());
                player.sendMessage("§4§l[ПЕРЕДОЗ] §cТы перебрал с белым порошком! Дыши глубже и выпей молока.");
                Bukkit.broadcastMessage("§c[Сервер] §fУ игрока §e" + player.getName() + " §fприхватило сердце от передоза!");
                state.stacks = 0;
            }
        }

        if (plugin.isIslam(player)) {
            plugin.adjustIman(player, -1);
            player.sendMessage("§7[Вера] §fУпотребление дурмана — харам (-1 Иман).");
        }

        if (result.comedownDelaySeconds() > 0) {
            long delayTicks = result.comedownDelaySeconds() * 20L;
            state.comedownAtMs = System.currentTimeMillis() + (result.comedownDelaySeconds() * 1000L);
            state.comedownTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                state.comedownTask = null;
                state.comedownAtMs = 0L;
                if (!player.isOnline() || player.isDead()) {
                    return;
                }
                player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 160, 0, false, true, true));
                player.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, 200, 0, false, true, true));
                player.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 120, 0, false, true, true));
                player.sendMessage("§8[Кокаин] §7Начался отходняк... Молоко поможет.");
            }, delayTicks);
        }
    }

    private void applyNonLethalDamage(Player player, double damage) {
        double current = player.getHealth();
        double next = safeNewHealth(current, damage);
        if (next < current) {
            player.setHealth(next);
            player.playHurtAnimation(0f);
        }
    }

    // --- Commands ---

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "status", "статус", "info" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage("§f[Кокаин] enabled=" + enabled + ", plants=" + cocaPlants.size()
                            + ", growthTick=" + growthTickSeconds + "s, growthChance=" + growthChance);
                    return true;
                }
                DoseState state = states.get(p.getUniqueId());
                long now = System.currentTimeMillis();
                int activeStacks = 0;
                int totalUses = 0;
                long comedownSec = 0L;
                if (state != null) {
                    totalUses = state.totalUses;
                    if (state.lastDoseAtMs > 0L && (now - state.lastDoseAtMs) <= stackWindowMs) {
                        activeStacks = state.stacks;
                    }
                    if (state.comedownAtMs > now) {
                        comedownSec = (state.comedownAtMs - now + 999L) / 1000L;
                    }
                }
                p.sendMessage("§f§l[Кокаин] §7Статус:");
                p.sendMessage("§7• Доза в окне: §f" + activeStacks + "/" + overdoseAt + " §8(передоз на " + overdoseAt + ")");
                p.sendMessage("§7• Кустов коки на сервере: §a" + cocaPlants.size());
                p.sendMessage("§7• Всего употреблений за сессию: §f" + totalUses);
                if (comedownSec > 0L) {
                    p.sendMessage("§7• До отходняка: §e" + comedownSec + " сек");
                }
                p.sendMessage("§7• Как выращивать: §f/cocaine recipe");
                return true;
            }
            case "recipe", "крафт", "рецепт", "grow", "вырастить" -> {
                sender.sendMessage("§f§l[Кокаин] §aКак выращивать и перерабатывать:");
                sender.sendMessage("§a1. §fДобудь Семена коки §7— ломай траву, папоротники или кусты (4%, в джунглях/саванне 15%).");
                sender.sendMessage("§a2. §fПосади куст §7— ПКМ семенами по земле, траве, подзолу или мху.");
                sender.sendMessage("§a3. §fВырасти до стадии 3/3 §7— растёт сам или от костной муки.");
                sender.sendMessage("§a4. §fСобери ПКМ §7— выпадет §a2–4 Листа коки §7(куст откатится на 1/3).");
                sender.sendMessage("§a5. §fПереработай на верстаке: §f3× Лист коки §7+ §f1× Сахар §7→ §f2× Кокаин§7.");
                return true;
            }
            case "give", "выдать" -> { return handleAdminGive(sender, args, ITEM_ID); }
            case "seeds", "семена" -> { return handleAdminGive(sender, args, SEEDS_ID); }
            case "leaves", "листья" -> { return handleAdminGive(sender, args, LEAF_ID); }
            case "reload", "перезагрузить" -> {
                if (!sender.hasPermission("kolbidjon.admin") && !sender.isOp()) {
                    sender.sendMessage("§cНет прав (нужен OP / kolbidjon.admin).");
                    return true;
                }
                plugin.reloadConfig();
                reloadSettings();
                startTasks();
                sender.sendMessage("§a[Кокаин] §fНастройки перезагружены из config.yml.");
                return true;
            }
            default -> {
                sender.sendMessage("§f§l[Кокаин] §7Использование: §f/cocaine [status|recipe|give|seeds|leaves|reload]");
                return true;
            }
        }
    }

    private boolean handleAdminGive(CommandSender sender, String[] args, String itemId) {
        if (!sender.hasPermission("kolbidjon.admin") && !sender.isOp()) {
            sender.sendMessage("§cНет прав (нужен OP / kolbidjon.admin).");
            return true;
        }
        int amount = 8;
        Player target = sender instanceof Player p ? p : null;
        if (args.length >= 2) {
            try {
                amount = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                target = Bukkit.getPlayerExact(args[1]);
                if (args.length >= 3) {
                    try {
                        amount = Integer.parseInt(args[2]);
                    } catch (NumberFormatException ignored) {
                        sender.sendMessage("§cКоличество должно быть числом от 1 до 64.");
                        return true;
                    }
                }
            }
        }
        if (args.length >= 3 && target == null) {
            target = Bukkit.getPlayerExact(args[2]);
        }
        if (!isValidGiveAmount(amount)) {
            sender.sendMessage("§cКоличество должно быть от 1 до 64.");
            return true;
        }
        if (target == null) {
            sender.sendMessage("§cУкажи онлайн-игрока.");
            return true;
        }
        ItemStack stack = switch (itemId) {
            case SEEDS_ID -> createCocaSeeds(amount);
            case LEAF_ID -> createCocaLeaf(amount);
            default -> createCocaine(amount);
        };
        Map<Integer, ItemStack> overflow = target.getInventory().addItem(stack);
        for (ItemStack left : overflow.values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), left);
        }
        String label = switch (itemId) {
            case SEEDS_ID -> "Семян коки";
            case LEAF_ID -> "Листьев коки";
            default -> "Кокаина";
        };
        sender.sendMessage("§a[Кокаин] §fВыдано §e" + amount + "× " + label + " §fигроку §e" + target.getName() + "§f.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("status", "recipe"));
            if (sender.isOp() || sender.hasPermission("kolbidjon.admin")) {
                subs.add("give");
                subs.add("seeds");
                subs.add("leaves");
                subs.add("reload");
            }
            String prefix = args[0].toLowerCase(Locale.ROOT);
            subs.removeIf(s -> !s.startsWith(prefix));
            return subs;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        boolean isGiveSub = sub.equals("give") || sub.equals("seeds") || sub.equals("leaves");
        if (isGiveSub && (sender.isOp() || sender.hasPermission("kolbidjon.admin"))) {
            if (args.length == 2) {
                return List.of("1", "4", "8", "16", "32", "64");
            }
            if (args.length == 3) {
                List<String> names = new ArrayList<>();
                String prefix = args[2].toLowerCase(Locale.ROOT);
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                        names.add(p.getName());
                    }
                }
                return names;
            }
        }
        return Collections.emptyList();
    }
}
