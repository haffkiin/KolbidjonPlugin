package com.novisvet.kolbidjon;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ClimateArmorModule implements Listener {

    private final KolbidjonPlugin plugin;
    private final NamespacedKey itemKey;
    private final Map<UUID, Integer> heatLevel = new HashMap<>();
    private final Map<UUID, Integer> coldLevel = new HashMap<>();

    public ClimateArmorModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        this.itemKey = plugin.getSpecialItemKey();
        registerRecipes();
        startTickTask();
    }

    public ItemStack createSwimTrunks() {
        ItemStack item = new ItemStack(Material.LEATHER_LEGGINGS, 1);
        LeatherArmorMeta meta = (LeatherArmorMeta) item.getItemMeta();
        if (meta != null) {
            meta.setColor(Color.fromRGB(45, 165, 220));
            meta.setDisplayName("§b§lПлавки / Шаровары Путника");
            meta.setLore(Arrays.asList(
                    "§7Лёгкая одежда для воды и пустыни.",
                    "§a- Ускоряет плавание",
                    "§a- Не вызывает перегрев на жаре"
            ));
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "swim_trunks");
            item.setItemMeta(meta);
        }
        plugin.applyItemVisuals(item, "swim_trunks");
        return item;
    }

    private void registerRecipes() {
        // 2-row recipes work in any vertical position of the 3x3 grid
        registerArmorRecipe("chain_helmet", new ItemStack(Material.CHAINMAIL_HELMET), "NIN", "I I");
        registerArmorRecipe("chain_chest", new ItemStack(Material.CHAINMAIL_CHESTPLATE), "I I", "NIN", "INI");
        registerArmorRecipe("chain_legs", new ItemStack(Material.CHAINMAIL_LEGGINGS), "NIN", "I I", "N N");
        registerArmorRecipe("chain_boots", new ItemStack(Material.CHAINMAIL_BOOTS), "N N", "I I");
    }

    private void registerArmorRecipe(String key, ItemStack result, String... rows) {
        ShapedRecipe rec = new ShapedRecipe(new NamespacedKey(plugin, key), result);
        rec.shape(rows);
        rec.setIngredient('I', Material.IRON_INGOT);
        rec.setIngredient('N', Material.IRON_NUGGET);
        safeAddRecipe(rec);
    }

    private void safeAddRecipe(ShapedRecipe rec) {
        try {
            if (Bukkit.getRecipe(rec.getKey()) == null) {
                Bukkit.addRecipe(rec);
            }
        } catch (Exception ignored) {
        }
    }

    private int getArmorWeight(Player player) {
        int weight = 0;
        for (ItemStack piece : player.getInventory().getArmorContents()) {
            if (piece == null || piece.getType() == Material.AIR) continue;
            String tag = plugin.getSpecialTag(piece);
            if ("swim_trunks".equals(tag) || "tubeteika".equals(tag)) continue;

            String name = piece.getType().name();
            if (name.startsWith("CHAINMAIL_")) {
                weight += 1;
            } else if (name.startsWith("COPPER_")) {
                weight += 2;
            } else if (name.startsWith("IRON_") || name.startsWith("GOLDEN_")) {
                weight += 2;
            } else if (name.startsWith("DIAMOND_") || name.startsWith("NETHERITE_")) {
                weight += 3;
            }
        }
        return weight;
    }

    private int getHeatWeight(Player player) {
        int weight = 0;
        for (ItemStack piece : player.getInventory().getArmorContents()) {
            if (piece == null || piece.getType() == Material.AIR) continue;
            String tag = plugin.getSpecialTag(piece);
            if ("swim_trunks".equals(tag) || "tubeteika".equals(tag)) continue;
            String name = piece.getType().name();
            if (name.startsWith("COPPER_")) continue;
            if (name.startsWith("CHAINMAIL_")) {
                weight += 1;
            } else if (name.startsWith("IRON_") || name.startsWith("GOLDEN_")) {
                weight += 2;
            } else if (name.startsWith("DIAMOND_") || name.startsWith("NETHERITE_")) {
                weight += 3;
            }
        }
        return weight;
    }

    public static boolean isWarmCoatTag(String tag) {
        return "warm_coat".equals(tag) || "traveler_coat".equals(tag) || "santa_hat".equals(tag);
    }

    private int getLeatherWarmthCount(Player player) {
        int count = 0;
        for (ItemStack piece : player.getInventory().getArmorContents()) {
            if (piece == null) continue;
            String tag = plugin.getSpecialTag(piece);
            if ("swim_trunks".equals(tag)) continue;
            String detected = plugin.getItemsModule() != null ? plugin.getItemsModule().detectModelId(piece) : null;
            if (isWarmCoatTag(tag) || isWarmCoatTag(detected)) {
                count += 2;
                continue;
            }
            if (piece.getType().name().startsWith("LEATHER_")) count++;
        }
        return count;
    }

    private boolean isNearHeatSource(Block center) {
        World w = center.getWorld();
        int bx = center.getX(), by = center.getY(), bz = center.getZ();
        int low = Math.max(w.getMinHeight(), by - 2);
        int high = Math.min(w.getMaxHeight() - 1, by + 2);
        for (int x = bx - 3; x <= bx + 3; x++) {
            for (int z = bz - 3; z <= bz + 3; z++) {
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                for (int y = low; y <= high; y++) {
                    Material t = w.getBlockAt(x, y, z).getType();
                    if (t == Material.TORCH || t == Material.WALL_TORCH || t == Material.CAMPFIRE ||
                            t == Material.SOUL_CAMPFIRE || t == Material.FURNACE || t == Material.BLAST_FURNACE ||
                            t == Material.SMOKER || t == Material.LAVA || t == Material.FIRE) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static final Key HUD_FONT_KEY = Key.key("kolbidjon", "hud");

    public ItemStack createWarmLantern() {
        ItemStack item = new ItemStack(Material.LANTERN, 1);
        org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§6§lТёплый фонарь");
            meta.setLore(Arrays.asList(
                    "§7Держи в основной или левой руке,",
                    "§7чтобы не замерзать в зимних биомах и горах."
            ));
            meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, "warm_lantern");
            item.setItemMeta(meta);
        }
        plugin.applyItemVisuals(item, "warm_lantern");
        return item;
    }

    public static boolean isHoldingWarmLantern(String mainTag, String offTag) {
        return "warm_lantern".equals(mainTag) || "warm_lantern".equals(offTag);
    }

    public static char selectTempGlyph(int heat, int cold, double biomeTemp, int y, int coldAlt) {
        return selectTempGlyph(heat, cold, biomeTemp, y, coldAlt, false);
    }

    public static char selectTempGlyph(int heat, int cold, double biomeTemp, int y, int coldAlt, boolean warmed) {
        if (heat >= 60) return '\uE122'; // hot/overheating sun
        if (cold >= 55) return '\uE124'; // frost snowflake
        if (heat >= 25 || biomeTemp >= 1.5) return '\uE121'; // warm sun
        if (!warmed && (cold >= 25 || biomeTemp <= 0.15 || y >= coldAlt)) return '\uE123'; // cool snowflake
        return '\uE120'; // comfortable green thermometer
    }

    public static String buildCombinedHudGlyphs(int weight, char tempGlyph) {
        String anvils = buildWeightHudGlyphs(weight);
        if (anvils.isEmpty()) {
            return String.valueOf(tempGlyph);
        }
        // Replace \uE110 (anvils-only offset) with \uE113 (centered temp + 4px gap + 10 anvils over hunger)
        return "\uE113" + tempGlyph + "\uE112" + anvils.substring(1);
    }

    public static String buildWeightHudGlyphs(int weight) {
        int clamped = Math.max(0, Math.min(16, weight));
        if (clamped == 0) return "";
        int points = Math.max(1, Math.min(20, (int) Math.round(clamped * 20.0 / 16.0)));
        char fullGlyph;
        char halfGlyph;
        if (clamped >= 10) {
            fullGlyph = '\uE106';
            halfGlyph = '\uE105';
        } else if (clamped >= 5) {
            fullGlyph = '\uE104';
            halfGlyph = '\uE103';
        } else {
            fullGlyph = '\uE102';
            halfGlyph = '\uE101';
        }
        char emptyGlyph = '\uE100';

        // 10 icons aligned right-to-left above the hunger bar (+101px offset, -2px stride)
        StringBuilder sb = new StringBuilder(20);
        sb.append('\uE110');
        for (int i = 9; i >= 0; i--) {
            int slotMin = i * 2 + 1;
            if (points >= slotMin + 1) {
                sb.append(fullGlyph);
            } else if (points == slotMin) {
                sb.append(halfGlyph);
            } else {
                sb.append(emptyGlyph);
            }
            if (i > 0) {
                sb.append('\uE111');
            }
        }
        return sb.toString();
    }

    public static String formatClimateWarning(int heat, int cold, boolean sinking) {
        if (sinking) return "§9⚓ Тяжёлая броня тянет ко дну!";
        if (heat >= 60) return "§6☀ Перегрев (" + heat + "%)! Зайди в тень, воду или сними тяжёлую броню.";
        if (cold >= 55) return "§b❄ Холод (" + cold + "%)! Надень кожу, зайди в дом или к костру.";
        return "";
    }

    public static boolean shouldApplyWaterDrag(int weight, boolean waterDragEnabled) {
        return waterDragEnabled && weight >= 5;
    }

    public static boolean isCityDistrictSheltered(String district) {
        return CityDistrictModule.DISTRICT_PARK.equals(district)
                || CityDistrictModule.DISTRICT_RESIDENTIAL.equals(district);
    }

    public static int capColdForShelter(int cold, boolean sheltered) {
        int clamped = Math.max(0, Math.min(100, cold));
        return sheltered ? Math.min(40, clamped) : clamped;
    }

    public static boolean isWarmFoodTag(String specialTag) {
        if (specialTag == null) return false;
        return switch (specialTag) {
            case "sacred_plov", "halal_shawarma", "easter_kulich" -> true;
            default -> false;
        };
    }

    private void startTickTask() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getGameMode().name().equals("CREATIVE") || player.getGameMode().name().equals("SPECTATOR")) {
                    continue;
                }
                int weight = getArmorWeight(player);
                ItemStack legs = player.getInventory().getLeggings();
                boolean hasSwimTrunks = "swim_trunks".equals(plugin.getSpecialTag(legs));

                // 1. Water drag (disabled by default via climate.water-drag) / swim trunks
                boolean sinking = false;
                boolean waterDragEnabled = plugin.getConfig().getBoolean("climate.water-drag", false);
                if (player.isInWater()) {
                    heatLevel.put(player.getUniqueId(), 0);
                    if (shouldApplyWaterDrag(weight, waterDragEnabled)) {
                        sinking = true;
                        Vector vel = player.getVelocity();
                        player.setVelocity(vel.setY(Math.min(vel.getY(), -0.08)));
                        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0, true, false));
                    } else if (hasSwimTrunks && weight <= 1) {
                        player.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, 45, 0, true, false));
                    }
                }

                boolean secularVeteran = plugin.getReligionModule() != null
                        && plugin.getReligionModule().getFaith(player) == ReligionModule.Faith.SECULAR
                        && plugin.getReligionModule().getSecularMerit(player) >= 35;

                // 2. Heavy Juggernaut sprint exhaustion
                if (!player.isInWater() && weight >= 10 && player.isSprinting()) {
                    player.setExhaustion(player.getExhaustion() + (secularVeteran ? 0.24f : 0.35f));
                }

                World w = player.getWorld();
                Block b = player.getLocation().getBlock();
                double temp = b.getTemperature();
                boolean daytime = w.getEnvironment() == World.Environment.NORMAL && w.getTime() < 12000;
                boolean inSky = b.getLightFromSky() >= 14;
                boolean citySafe = false;
                if (plugin.getSultanateModule() != null && plugin.getCityDistrictModule() != null) {
                    String cid = plugin.getSultanateModule().findCityAtChunk(player.getLocation().getChunk());
                    if (cid != null) {
                        String dist = plugin.getCityDistrictModule().getChunkDistrict(cid,
                                plugin.getSultanateModule().getChunkKey(player.getLocation().getChunk()));
                        citySafe = isCityDistrictSheltered(dist);
                    }
                }
                boolean safeZone = citySafe || plugin.isInMosque(player.getLocation()) || plugin.getReligionModule().isInChurch(player.getLocation());
                boolean wearingTubeteika = "tubeteika".equals(plugin.getSpecialTag(player.getInventory().getHelmet()));
                double heatTemperature = plugin.getConfig().getDouble("climate.heat-temperature", 1.5);
                int heatMinWeight = Math.max(1, plugin.getConfig().getInt("climate.heat-min-weight", 6));
                double coldTemperature = plugin.getConfig().getDouble("climate.cold-temperature", 0.15);
                int coldAltitude = plugin.getConfig().getInt("climate.cold-altitude", 145);
                double tubeteikaFactor = Math.max(0.1, Math.min(1.0, plugin.getConfig().getDouble("climate.tubeteika-factor", 0.5)));
                double shelterFactor = Math.max(0.1, Math.min(1.0, plugin.getConfig().getDouble("climate.shelter-cold-factor", 0.5)));

                // 3. Desert / Savanna Heat
                int heat = heatLevel.getOrDefault(player.getUniqueId(), 0);
                int heatWeight = getHeatWeight(player);
                if (!player.isInWater() && temp >= heatTemperature && daytime && inSky && !safeZone && heatWeight >= heatMinWeight) {
                    int gain = heatWeight >= 10 ? 11 : 7;
                    if (wearingTubeteika) {
                        gain = Math.max(1, (int) Math.round(gain * tubeteikaFactor));
                    }
                    if (secularVeteran) {
                        gain = Math.max(1, (gain * 7) / 10);
                    }
                    heat = Math.min(100, heat + gain);
                    heatLevel.put(player.getUniqueId(), heat);
                    if (heat >= 60) {
                        player.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 50, 0, true, false));
                        player.setExhaustion(player.getExhaustion() + 0.35f);
                    }
                    if (heat >= 100) {
                        player.damage(1.0);
                    }
                } else if (heat > 0) {
                    heat = Math.max(0, heat - 14);
                    heatLevel.put(player.getUniqueId(), heat);
                }

                // 4. Winter / Cold Biomes & High Peaks (roof caps cold safely below damage threshold)
                int cold = coldLevel.getOrDefault(player.getUniqueId(), 0);
                int warmth = getLeatherWarmthCount(player);
                String mainTag = plugin.getSpecialTag(player.getInventory().getItemInMainHand());
                String offTag = plugin.getSpecialTag(player.getInventory().getItemInOffHand());
                boolean holdingLantern = isHoldingWarmLantern(mainTag, offTag);
                if (holdingLantern) {
                    player.getWorld().spawnParticle(org.bukkit.Particle.FLAME, player.getLocation().add(0, 1.1, 0), 1, 0.25, 0.2, 0.25, 0.005);
                }
                boolean freezingBiome = w.getEnvironment() == World.Environment.NORMAL
                        && (temp <= coldTemperature || b.getY() >= coldAltitude);
                boolean nearNewYearTree = plugin.getNewYearModule() != null
                        && plugin.getNewYearModule().isNearRegisteredTree(player.getLocation());
                boolean nearDataCenter = plugin.getSiliconValleyModule() != null
                        && plugin.getSiliconValleyModule().isNearWarmDataCenter(player.getLocation());
                boolean warmed = freezingBiome && (safeZone || holdingLantern || warmth >= 2 || isNearHeatSource(b) || nearNewYearTree || nearDataCenter);
                boolean sheltered = !inSky && !player.isInWater();

                if (freezingBiome && !warmed) {
                    int coldGain = player.isInWater() ? 16 : (warmth == 1 ? 3 : 6);
                    if (sheltered) {
                        coldGain = Math.max(1, (int) Math.round(coldGain * shelterFactor));
                    }
                    cold = capColdForShelter(cold + coldGain, sheltered);
                    coldLevel.put(player.getUniqueId(), cold);
                    if (cold >= 55) {
                        player.setFreezeTicks(Math.min(140, player.getFreezeTicks() + 25));
                        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 45, 0, true, false));
                    }
                    if (cold >= 100 && player.getHealth() > 2.0) {
                        player.damage(1.0);
                    }
                } else if (cold > 0) {
                    cold = Math.max(0, cold - 16);
                    coldLevel.put(player.getUniqueId(), cold);
                }

                // 5. Vanilla-style HUD: centered 9x9 thermometer + 10 anvil weight icons above hunger
                String warning = formatClimateWarning(heat, cold, sinking);
                if (!warning.isEmpty()) {
                    ActionBarManager.send(player, ActionBarManager.PRIORITY_AMBIENT, 1600L, warning);
                } else {
                    char tempGlyph = selectTempGlyph(heat, cold, temp, b.getY(), coldAltitude, warmed);
                    int displayWeight = (player.getRemainingAir() >= player.getMaximumAir()) ? weight : 0;
                    String glyphs = buildCombinedHudGlyphs(displayWeight, tempGlyph);
                    ActionBarManager.sendComponent(player, ActionBarManager.PRIORITY_CLIMATE, 1600L,
                            Component.text(glyphs).font(HUD_FONT_KEY));
                }
            }
        }, 30L, 30L);
    }

    @EventHandler
    public void onDrinkOrEatWarm(PlayerItemConsumeEvent event) {
        Player p = event.getPlayer();
        String tag = plugin.getSpecialTag(event.getItem());
        if (event.getItem().getType() == Material.POTION && !"abyss_elixir".equals(tag)) {
            int heat = heatLevel.getOrDefault(p.getUniqueId(), 0);
            if (heat > 0) {
                heatLevel.put(p.getUniqueId(), Math.max(0, heat - 45));
                ActionBarManager.send(p, ActionBarManager.PRIORITY_EVENT, 2500L, "§b❄ Вода охладила тебя!");
            }
        }
        Material mat = event.getItem().getType();
        if (mat == Material.RABBIT_STEW || mat == Material.COOKED_BEEF || mat == Material.COOKED_MUTTON
                || isWarmFoodTag(tag) || "mandarin".equals(tag) || "champagne_cider".equals(tag)) {
            int cold = coldLevel.getOrDefault(p.getUniqueId(), 0);
            if (cold > 0) {
                coldLevel.put(p.getUniqueId(), Math.max(0, cold - 40));
                ActionBarManager.send(p, ActionBarManager.PRIORITY_EVENT, 2500L, "§6🔥 Горячая еда согрела тебя!");
            }
        }
    }

    public static boolean shouldBlockLanternPlace(String itemTag) {
        return "warm_lantern".equals(itemTag);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWarmLanternPlace(BlockPlaceEvent event) {
        ItemStack item = event.getItemInHand();
        if (item == null || item.getType() != Material.LANTERN) {
            return;
        }
        String tag = plugin.getSpecialTag(item);
        if (shouldBlockLanternPlace(tag)) {
            event.setCancelled(true);
            return;
        }
        if (plugin.getItemsModule() != null) {
            String detected = plugin.getItemsModule().detectModelId(item);
            if (shouldBlockLanternPlace(detected)) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        heatLevel.remove(id);
        coldLevel.remove(id);
        ActionBarManager.clear(id);
    }
}
