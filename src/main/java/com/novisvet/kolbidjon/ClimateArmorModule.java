package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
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

    private int getLeatherWarmthCount(Player player) {
        int count = 0;
        for (ItemStack piece : player.getInventory().getArmorContents()) {
            if (piece == null) continue;
            String tag = plugin.getSpecialTag(piece);
            if ("swim_trunks".equals(tag)) continue;
            if ("warm_coat".equals(tag) || "traveler_coat".equals(tag)) {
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

    public static String formatArmorWeightBar(int weight, int heat, int cold, boolean sinking) {
        int clampedWeight = Math.max(0, Math.min(16, weight));
        StringBuilder sb = new StringBuilder();
        if (clampedWeight > 0) {
            if (clampedWeight >= 10) {
                sb.append("§c⚖ Вес: ").append(clampedWeight).append("/16 §4(Тяжёлая)");
            } else if (clampedWeight >= 5) {
                sb.append("§e⚖ Вес: ").append(clampedWeight).append("/16 §7(Средняя)");
            } else {
                sb.append("§a⚖ Вес: ").append(clampedWeight).append("/16 §7(Лёгкая)");
            }
        }
        String extra = null;
        if (sinking) {
            extra = "§9⚓ Тянет ко дну!";
        } else if (heat >= 35) {
            extra = (heat >= 60 ? "§6☀ Перегрев: " : "§e☀ Жара: ") + heat + "%";
        } else if (cold >= 35) {
            extra = (cold >= 55 ? "§b❄ Холод: " : "§3❄ Прохладно: ") + cold + "%";
        }
        if (extra != null) {
            if (sb.length() > 0) sb.append(" §8| ");
            sb.append(extra);
        }
        return sb.toString();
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

                // 1. Water drag / swim trunks
                boolean sinking = false;
                if (player.isInWater()) {
                    heatLevel.put(player.getUniqueId(), 0);
                    if (weight >= 5) {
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
                boolean freezingBiome = w.getEnvironment() == World.Environment.NORMAL
                        && (temp <= coldTemperature || b.getY() >= coldAltitude);
                boolean warmed = freezingBiome && (safeZone || warmth >= 2 || isNearHeatSource(b));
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

                // 5. Unified ActionBar HUD above hotbar/hunger (armor weight + climate)
                String hudBar = formatArmorWeightBar(weight, heat, cold, sinking);
                if (!hudBar.isEmpty()) {
                    ActionBarManager.send(player, ActionBarManager.PRIORITY_CLIMATE, 1600L, hudBar);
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
        if (mat == Material.RABBIT_STEW || mat == Material.COOKED_BEEF || mat == Material.COOKED_MUTTON || isWarmFoodTag(tag)) {
            int cold = coldLevel.getOrDefault(p.getUniqueId(), 0);
            if (cold > 0) {
                coldLevel.put(p.getUniqueId(), Math.max(0, cold - 40));
                ActionBarManager.send(p, ActionBarManager.PRIORITY_EVENT, 2500L, "§6🔥 Горячая еда согрела тебя!");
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
