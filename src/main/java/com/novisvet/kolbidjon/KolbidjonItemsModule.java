package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class KolbidjonItemsModule implements Listener {

    public static final String MODEL_NAMESPACE = "kolbidjon";

    public record ItemVisualSpec(String modelId, ItemRarity rarity, EquipmentSlot equipSlot) {
        public boolean isWearable() {
            return equipSlot != null;
        }
    }

    public static final Map<String, String> TAG_TO_MODEL;
    public static final Map<String, ItemVisualSpec> MODEL_SPECS;

    private static final Set<String> CUSTOM_BOOK_MODELS = Set.of(
            "quran",
            "christian_bible",
            "arabic_book",
            "road_chronicle",
            "riddle_scroll",
            "discovery_journal"
    );

    private static final Set<String> CUSTOM_FOOD_MODELS = Set.of(
            "halal_shawarma",
            "sacred_plov",
            "easter_kulich",
            "dates",
            "zamzam",
            "traveler_water",
            "mandarin",
            "champagne_cider"
    );

    private static final Pattern COLOR_CODE_PATTERN = Pattern.compile("§[0-9a-fk-orA-FK-OR]");

    static {
        Map<String, ItemVisualSpec> specs = new LinkedHashMap<>();
        // Books & Tomes (7)
        specs.put("quran", new ItemVisualSpec("quran", ItemRarity.EPIC, null));
        specs.put("christian_bible", new ItemVisualSpec("christian_bible", ItemRarity.EPIC, null));
        specs.put("arabic_book", new ItemVisualSpec("arabic_book", ItemRarity.UNCOMMON, null));
        specs.put("star_tome", new ItemVisualSpec("star_tome", ItemRarity.EPIC, null));
        specs.put("road_chronicle", new ItemVisualSpec("road_chronicle", ItemRarity.RARE, null));
        specs.put("riddle_scroll", new ItemVisualSpec("riddle_scroll", ItemRarity.UNCOMMON, null));
        specs.put("discovery_journal", new ItemVisualSpec("discovery_journal", ItemRarity.UNCOMMON, null));

        // Ritual, Food & Drinks (8)
        specs.put("prayer_mat", new ItemVisualSpec("prayer_mat", ItemRarity.UNCOMMON, null));
        specs.put("halal_shawarma", new ItemVisualSpec("halal_shawarma", ItemRarity.UNCOMMON, null));
        specs.put("sacred_plov", new ItemVisualSpec("sacred_plov", ItemRarity.UNCOMMON, null));
        specs.put("dates", new ItemVisualSpec("dates", ItemRarity.UNCOMMON, null));
        specs.put("easter_kulich", new ItemVisualSpec("easter_kulich", ItemRarity.UNCOMMON, null));
        specs.put("zamzam", new ItemVisualSpec("zamzam", ItemRarity.RARE, null));
        specs.put("tasbih", new ItemVisualSpec("tasbih", ItemRarity.RARE, null));
        specs.put("misk", new ItemVisualSpec("misk", ItemRarity.UNCOMMON, null));

        // Relics, Weapons & Artifacts (7)
        specs.put("christian_cross", new ItemVisualSpec("christian_cross", ItemRarity.RARE, null));
        specs.put("iblis_dagger", new ItemVisualSpec("iblis_dagger", ItemRarity.EPIC, null));
        specs.put("jinn_eye", new ItemVisualSpec("jinn_eye", ItemRarity.RARE, null));
        specs.put("abyss_elixir", new ItemVisualSpec("abyss_elixir", ItemRarity.RARE, null));
        specs.put("ancient_compass", new ItemVisualSpec("ancient_compass", ItemRarity.RARE, null));
        specs.put("shadow_seal", new ItemVisualSpec("shadow_seal", ItemRarity.EPIC, null));
        specs.put("starfall_sigil", new ItemVisualSpec("starfall_sigil", ItemRarity.EPIC, null));

        // 3D Wearables (3)
        specs.put("traveler_coat", new ItemVisualSpec("traveler_coat", ItemRarity.UNCOMMON, EquipmentSlot.CHEST));
        specs.put("tubeteika", new ItemVisualSpec("tubeteika", ItemRarity.RARE, EquipmentSlot.HEAD));
        specs.put("swim_trunks", new ItemVisualSpec("swim_trunks", ItemRarity.UNCOMMON, EquipmentSlot.LEGS));

        // Banners, Utility & Travel (5)
        specs.put("islamic_banner", new ItemVisualSpec("islamic_banner", ItemRarity.RARE, null));
        specs.put("church_banner", new ItemVisualSpec("church_banner", ItemRarity.RARE, null));
        specs.put("sacred_ladder", new ItemVisualSpec("sacred_ladder", ItemRarity.EPIC, null));
        specs.put("dark_leap", new ItemVisualSpec("dark_leap", ItemRarity.RARE, null));
        specs.put("traveler_water", new ItemVisualSpec("traveler_water", ItemRarity.COMMON, null));
        specs.put("warm_lantern", new ItemVisualSpec("warm_lantern", ItemRarity.UNCOMMON, null));

        // New Year Update (5)
        specs.put("santa_hat", new ItemVisualSpec("santa_hat", ItemRarity.RARE, EquipmentSlot.HEAD));
        specs.put("mandarin", new ItemVisualSpec("mandarin", ItemRarity.UNCOMMON, null));
        specs.put("sparkler", new ItemVisualSpec("sparkler", ItemRarity.RARE, null));
        specs.put("newyear_gift", new ItemVisualSpec("newyear_gift", ItemRarity.EPIC, null));
        specs.put("champagne_cider", new ItemVisualSpec("champagne_cider", ItemRarity.RARE, null));

        MODEL_SPECS = Collections.unmodifiableMap(specs);

        Map<String, String> tags = new LinkedHashMap<>();
        for (String modelId : specs.keySet()) {
            tags.put(modelId, modelId);
        }
        tags.put("warm_coat", "traveler_coat");
        TAG_TO_MODEL = Collections.unmodifiableMap(tags);
    }

    private final KolbidjonPlugin plugin;
    private final List<NamespacedKey> lookupPdcKeys;
    private final List<NamespacedKey> registeredRecipeKeys = new ArrayList<>();

    public KolbidjonItemsModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        this.lookupPdcKeys = List.of(
                plugin.getSpecialItemKey(),
                new NamespacedKey(plugin, "religion_item"),
                new NamespacedKey(plugin, "mystery_item"),
                new NamespacedKey(plugin, "climate_item")
        );
    }

    public static String resolveModelId(String tag) {
        if (tag == null || tag.isBlank()) return null;
        String normalized = tag.trim().toLowerCase(Locale.ROOT);
        String direct = TAG_TO_MODEL.get(normalized);
        if (direct != null) return direct;
        if (normalized.startsWith("riddle_scroll_")) {
            return "riddle_scroll";
        }
        return null;
    }

    public static String resolveFallbackModelId(String displayName, String bookTitle) {
        String candidate = stripColors(displayName);
        String resolved = matchTitleFallback(candidate);
        if (resolved != null) return resolved;
        return matchTitleFallback(stripColors(bookTitle));
    }

    private static String matchTitleFallback(String plain) {
        if (plain == null || plain.isBlank()) return null;
        String lower = plain.toLowerCase(Locale.ROOT);
        if (lower.contains("звёздный фолиант") || lower.contains("звездный фолиант")) return "star_tome";
        if (lower.contains("освежающая вода путника")) return "traveler_water";
        if (lower.contains("тёплый тулуп путника") || lower.contains("теплый тулуп путника")) return "traveler_coat";
        if (lower.contains("дневник") || lower.contains("путевой журнал")
                || lower.contains("записки звонаря") || lower.contains("пепельная запись")) {
            return "discovery_journal";
        }
        if (lower.contains("дорога старого обоза")) return "road_chronicle";
        if (lower.contains("загадочный свиток")) return "riddle_scroll";
        if (lower.contains("священный коран")) return "quran";
        if (lower.contains("евангелие и устав веры")) return "christian_bible";
        if (lower.contains("арабский за 5 минут")) return "arabic_book";
        return null;
    }

    private static String stripColors(String text) {
        if (text == null) return null;
        return COLOR_CODE_PATTERN.matcher(text).replaceAll("").trim();
    }

    public static ItemVisualSpec getVisualSpec(String tagOrModelId) {
        String modelId = resolveModelId(tagOrModelId);
        return modelId == null ? null : MODEL_SPECS.get(modelId);
    }

    public static ItemRarity getRarity(String tagOrModelId) {
        ItemVisualSpec spec = getVisualSpec(tagOrModelId);
        return spec == null ? null : spec.rarity();
    }

    public static EquipmentSlot getEquipmentSlot(String tagOrModelId) {
        ItemVisualSpec spec = getVisualSpec(tagOrModelId);
        return spec == null ? null : spec.equipSlot();
    }

    public static NamespacedKey getModelKey(String modelId) {
        return new NamespacedKey(MODEL_NAMESPACE, modelId);
    }

    public void applyVisuals(ItemStack item, String tag) {
        if (item == null || item.getType().isAir()) return;
        ItemVisualSpec spec = getVisualSpec(tag);
        if (spec == null) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;

        try {
            NamespacedKey modelKey = getModelKey(spec.modelId());
            meta.setItemModel(modelKey);
            if (spec.rarity() != null) {
                meta.setRarity(spec.rarity());
            }
            if (spec.isWearable()) {
                EquippableComponent eq = meta.getEquippable();
                eq.setSlot(spec.equipSlot());
                eq.setModel(modelKey);
                eq.setEquipSound(Sound.ITEM_ARMOR_EQUIP_LEATHER);
                meta.setEquippable(eq);
            }
            item.setItemMeta(meta);
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to apply Kolbidjon visuals for " + spec.modelId() + ": " + e.getMessage());
        }
    }

    public String detectModelId(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        for (NamespacedKey key : lookupPdcKeys) {
            String tag = pdc.get(key, PersistentDataType.STRING);
            String resolved = resolveModelId(tag);
            if (resolved != null) return resolved;
        }
        String displayName = meta.hasDisplayName() ? meta.getDisplayName() : null;
        String bookTitle = (meta instanceof BookMeta bm) ? bm.getTitle() : null;
        return resolveFallbackModelId(displayName, bookTitle);
    }

    public boolean upgradeItemIfNeeded(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;

        String modelId = detectModelId(item);
        if (modelId == null) return false;

        NamespacedKey expectedKey = getModelKey(modelId);
        boolean hasExpectedModel = meta.hasItemModel() && expectedKey.equals(meta.getItemModel());
        if (hasExpectedModel) return false;

        if (!meta.getPersistentDataContainer().has(plugin.getSpecialItemKey(), PersistentDataType.STRING)) {
            meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, modelId);
            item.setItemMeta(meta);
        }
        applyVisuals(item, modelId);
        return true;
    }

    public void upgradePlayerInventory(Player player) {
        if (player == null) return;
        ItemStack[] contents = player.getInventory().getContents();
        boolean changed = false;
        for (ItemStack stack : contents) {
            if (upgradeItemIfNeeded(stack)) {
                changed = true;
            }
        }
        ItemStack[] armor = player.getInventory().getArmorContents();
        for (ItemStack piece : armor) {
            if (upgradeItemIfNeeded(piece)) {
                changed = true;
            }
        }
        ItemStack offHand = player.getInventory().getItemInOffHand();
        if (upgradeItemIfNeeded(offHand)) {
            changed = true;
        }
        if (changed) {
            player.updateInventory();
        }
    }

    public void registerRecipes() {
        registeredRecipeKeys.clear();

        // halal_shawarma: Bread + Cooked Beef + Carrot -> 2x Shawarma
        registerShapeless("recipe_halal_shawarma", plugin.createHalalShawarma(),
                Material.BREAD, Material.COOKED_BEEF, Material.CARROT);

        // sacred_plov: Bowl + Cooked Mutton + Carrot + Wheat -> Sacred Plov
        registerShapeless("recipe_sacred_plov", plugin.createSacredPlov(),
                Material.BOWL, Material.COOKED_MUTTON, Material.CARROT, Material.WHEAT);

        // easter_kulich: Wheat + Egg + Sugar + Milk Bucket -> 2x Kulich
        if (plugin.getReligionModule() != null) {
            registerShapeless("recipe_easter_kulich", plugin.getReligionModule().createKulich(),
                    Material.WHEAT, Material.EGG, Material.SUGAR, Material.MILK_BUCKET);
        }

        // traveler_coat: Leather Chestplate + 2x White Wool -> Traveler Coat
        if (plugin.getNpcAiModule() != null) {
            registerShapeless("recipe_traveler_coat", plugin.getNpcAiModule().createTravelerCoat(),
                    Material.LEATHER_CHESTPLATE, Material.WHITE_WOOL, Material.WHITE_WOOL);
            registerShapeless("recipe_traveler_water", plugin.getNpcAiModule().createTravelerWater(),
                    Material.POTION, Material.LEATHER);
        }

        // swim_trunks: Leather Leggings + Light Blue Dye + Gold Nugget -> Traveler Pants
        if (plugin.getClimateArmorModule() != null) {
            registerShapeless("recipe_swim_trunks", plugin.getClimateArmorModule().createSwimTrunks(),
                    Material.LEATHER_LEGGINGS, Material.LIGHT_BLUE_DYE, Material.GOLD_NUGGET);
        }

        // prayer_mat: Red Carpet + Gold Nugget + Cyan Dye -> Prayer Mat
        registerShapeless("recipe_prayer_mat", plugin.createPrayerMat(),
                Material.RED_CARPET, Material.GOLD_NUGGET, Material.CYAN_DYE);

        // tubeteika: Leather Helmet + White Wool + Gold Nugget -> Tubeteika (heat protection)
        registerShapeless("recipe_tubeteika", plugin.createTubeteika(),
                Material.LEATHER_HELMET, Material.WHITE_WOOL, Material.GOLD_NUGGET);

        // warm_lantern: Lantern + Coal + Gold Nugget -> Warm Lantern (cold protection in either hand)
        if (plugin.getClimateArmorModule() != null) {
            registerShapeless("recipe_warm_lantern", plugin.getClimateArmorModule().createWarmLantern(),
                    Material.LANTERN, Material.COAL, Material.GOLD_NUGGET);
        }
    }

    private void registerShapeless(String keyName, ItemStack result, Material... ingredients) {
        if (result == null) return;
        NamespacedKey key = new NamespacedKey(plugin, keyName);
        ShapelessRecipe recipe = new ShapelessRecipe(key, result);
        for (Material mat : ingredients) {
            recipe.addIngredient(mat);
        }
        try {
            if (Bukkit.getRecipe(key) == null) {
                Bukkit.addRecipe(recipe);
            }
            registeredRecipeKeys.add(key);
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to register recipe " + keyName + ": " + e.getMessage());
        }
    }

    public List<NamespacedKey> getRegisteredRecipeKeys() {
        return Collections.unmodifiableList(registeredRecipeKeys);
    }

    public ItemStack createByModelId(String rawId) {
        String id = resolveModelId(rawId);
        if (id == null) return null;
        return switch (id) {
            case "quran" -> plugin.createQuranBook();
            case "christian_bible" -> plugin.getReligionModule() != null ? plugin.getReligionModule().createBibleBook() : null;
            case "arabic_book" -> plugin.createArabicGuideBook();
            case "star_tome" -> plugin.getMysteryModule() != null ? plugin.getMysteryModule().createStarfallBook() : null;
            case "road_chronicle" -> plugin.getMysteryModule() != null ? plugin.getMysteryModule().createRoadChronicleBook() : null;
            case "riddle_scroll" -> plugin.getMysteryModule() != null ? plugin.getMysteryModule().createRiddleScroll(1) : null;
            case "discovery_journal" -> plugin.getStructureModule() != null
                    ? plugin.getStructureModule().createDiscoveryJournal(
                    "Путевой журнал",
                    "Колбиджон",
                    "Записи о караванах, колоколах и забытых руинах Нового Света.")
                    : null;
            case "prayer_mat" -> plugin.createPrayerMat();
            case "halal_shawarma" -> plugin.createHalalShawarma();
            case "sacred_plov" -> plugin.createSacredPlov();
            case "dates" -> plugin.createDates();
            case "easter_kulich" -> plugin.getReligionModule() != null ? plugin.getReligionModule().createKulich() : null;
            case "zamzam" -> plugin.createZamzamWater();
            case "tasbih" -> plugin.createTasbih();
            case "misk" -> plugin.createMisk();
            case "christian_cross" -> plugin.getReligionModule() != null ? plugin.getReligionModule().createCross() : null;
            case "iblis_dagger" -> plugin.createIblisDagger();
            case "jinn_eye" -> plugin.createJinnEye();
            case "abyss_elixir" -> plugin.createAbyssElixir();
            case "ancient_compass" -> plugin.getMysteryModule() != null ? plugin.getMysteryModule().createAncientCompass() : null;
            case "shadow_seal" -> plugin.getMysteryModule() != null ? plugin.getMysteryModule().createShadowSeal() : null;
            case "starfall_sigil" -> plugin.getMysteryModule() != null ? plugin.getMysteryModule().createStarfallSigil() : null;
            case "traveler_coat" -> plugin.getNpcAiModule() != null ? plugin.getNpcAiModule().createTravelerCoat() : null;
            case "tubeteika" -> plugin.createTubeteika();
            case "islamic_banner" -> plugin.createIslamicBanner();
            case "church_banner" -> plugin.getReligionModule() != null ? plugin.getReligionModule().createChurchBanner() : null;
            case "sacred_ladder" -> plugin.createSacredLadder();
            case "dark_leap" -> plugin.createDarkLeap();
            case "traveler_water" -> plugin.getNpcAiModule() != null ? plugin.getNpcAiModule().createTravelerWater() : null;
            case "swim_trunks" -> plugin.getClimateArmorModule() != null ? plugin.getClimateArmorModule().createSwimTrunks() : null;
            case "warm_lantern" -> plugin.getClimateArmorModule() != null ? plugin.getClimateArmorModule().createWarmLantern() : null;
            default -> null;
        };
    }

    public int giveAllItems(Player target) {
        if (target == null) return 0;
        int given = 0;
        for (String id : MODEL_SPECS.keySet()) {
            ItemStack item = createByModelId(id);
            if (item == null) continue;
            Map<Integer, ItemStack> overflow = target.getInventory().addItem(item);
            for (ItemStack leftover : overflow.values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), leftover);
            }
            given++;
        }
        return given;
    }

    public boolean giveItem(Player target, String rawId) {
        if (target == null) return false;
        ItemStack item = createByModelId(rawId);
        if (item == null) return false;
        Map<Integer, ItemStack> overflow = target.getInventory().addItem(item);
        for (ItemStack leftover : overflow.values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), leftover);
        }
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        upgradePlayerInventory(player);
        if (!registeredRecipeKeys.isEmpty()) {
            player.discoverRecipes(registeredRecipeKeys);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityPickupItem(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        ItemStack stack = event.getItem().getItemStack();
        if (upgradeItemIfNeeded(stack)) {
            event.getItem().setItemStack(stack);
        }
        if (!registeredRecipeKeys.isEmpty()) {
            player.discoverRecipes(registeredRecipeKeys);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBookInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = event.getItem();
        if (item == null || item.getType().isAir()) return;
        String modelId = detectModelId(item);
        if (modelId != null && CUSTOM_BOOK_MODELS.contains(modelId)) {
            Player player = event.getPlayer();
            player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1.05f);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCustomItemConsume(PlayerItemConsumeEvent event) {
        String modelId = detectModelId(event.getItem());
        if (modelId == null || !CUSTOM_FOOD_MODELS.contains(modelId)) return;
        Player player = event.getPlayer();
        if ("zamzam".equals(modelId) || "traveler_water".equals(modelId)) {
            player.getWorld().spawnParticle(Particle.SPLASH, player.getLocation().add(0, 1.2, 0), 12, 0.35, 0.3, 0.35, 0.05);
            player.getWorld().spawnParticle(Particle.ENCHANT, player.getLocation().add(0, 1.2, 0), 8, 0.35, 0.35, 0.35, 0.03);
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.3f);
        } else if ("sacred_plov".equals(modelId) || "halal_shawarma".equals(modelId)) {
            player.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, player.getLocation().add(0, 1.4, 0), 5, 0.25, 0.2, 0.25, 0.01);
            player.getWorld().spawnParticle(Particle.HEART, player.getLocation().add(0, 1.5, 0), 4, 0.35, 0.25, 0.35, 0.02);
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_BURP, 0.5f, 1.2f);
        } else {
            player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1.2, 0), 8, 0.35, 0.35, 0.35, 0.02);
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.25f);
        }
    }
}
