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
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class CityDistrictModule implements Listener {

    public static final String DISTRICT_NONE = "none";
    public static final String DISTRICT_RESIDENTIAL = "residential";
    public static final String DISTRICT_FARM = "farm";
    public static final String DISTRICT_MARKET = "market";
    public static final String DISTRICT_WORKSHOP = "workshop";
    public static final String DISTRICT_FORT = "fort";
    public static final String DISTRICT_PARK = "park";

    private static final Set<String> VALID_DISTRICTS = Set.of(
            DISTRICT_RESIDENTIAL,
            DISTRICT_FARM,
            DISTRICT_MARKET,
            DISTRICT_WORKSHOP,
            DISTRICT_FORT,
            DISTRICT_PARK
    );

    private static final int DEFAULT_DISTRICT_COST = 12;
    private static final int DEFAULT_GUARD_COST = 20;
    private static final int MAX_GUARDS_PER_CITY = 6;
    private static final long FORT_ALERT_COOLDOWN_MS = 10_000L;

    private final KolbidjonPlugin plugin;
    private final SultanateModule sultanate;
    private final NamespacedKey guardCityKey;
    private final Random random = new Random();
    private final Map<UUID, Long> fortAlertCooldown = new HashMap<>();
    private final Set<UUID> borderViewers = new java.util.HashSet<>();

    private BukkitTask buffTask;
    private BukkitTask farmGrowthTask;
    private BukkitTask borderRenderTask;

    public CityDistrictModule(KolbidjonPlugin plugin, SultanateModule sultanate) {
        this.plugin = plugin;
        this.sultanate = sultanate;
        this.guardCityKey = new NamespacedKey(plugin, "city_guard_golem");
    }

    public void startTasks() {
        stopTasks();
        buffTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickPlayerDistrictEffects, 40L, 60L);
        farmGrowthTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickFarmGrowth, 100L, 200L);
        borderRenderTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickCityBorderParticles, 20L, 20L);
    }

    public void stopTasks() {
        if (buffTask != null) {
            buffTask.cancel();
            buffTask = null;
        }
        if (farmGrowthTask != null) {
            farmGrowthTask.cancel();
            farmGrowthTask = null;
        }
        if (borderRenderTask != null) {
            borderRenderTask.cancel();
            borderRenderTask = null;
        }
        fortAlertCooldown.clear();
        borderViewers.clear();
    }

    public static int[] rgbForColorCode(String code) {
        if (code == null) return new int[]{255, 170, 0};
        return switch (code) {
            case "§b" -> new int[]{85, 255, 255};
            case "§a" -> new int[]{85, 255, 85};
            case "§e" -> new int[]{255, 255, 85};
            case "§9" -> new int[]{85, 85, 255};
            case "§5" -> new int[]{170, 0, 170};
            case "§c" -> new int[]{255, 85, 85};
            case "§d" -> new int[]{255, 85, 255};
            case "§f" -> new int[]{255, 255, 255};
            default -> new int[]{255, 170, 0};
        };
    }

    public static boolean isOuterEdge(boolean neighborOwned) {
        return !neighborOwned;
    }

    public boolean toggleBordersCommand(Player player) {
        UUID id = player.getUniqueId();
        if (borderViewers.remove(id)) {
            player.sendMessage("§e[Границы] §fПостоянная подсветка границ города §cвыключена§f.");
            return true;
        }
        String cityId = sultanate.getPlayerCityId(id);
        if (cityId == null) {
            cityId = sultanate.findCityAtChunk(player.getLocation().getChunk());
        }
        if (cityId == null) {
            player.sendMessage("§c[Границы] §fВы не состоите в городе и не стоите на территории города.");
            return true;
        }
        borderViewers.add(id);
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.3f);
        player.sendMessage("§a[Границы] §fПодсветка внешнего периметра города §aвключена§f! Введите §e/city borders §fещё раз, чтобы выключить.");
        return true;
    }

    @EventHandler
    public void onViewerQuit(PlayerQuitEvent event) {
        borderViewers.remove(event.getPlayer().getUniqueId());
    }

    private void tickCityBorderParticles() {
        if (borderViewers.isEmpty()) return;
        for (UUID viewerId : new java.util.ArrayList<>(borderViewers)) {
            Player player = Bukkit.getPlayer(viewerId);
            if (player == null || !player.isOnline()) {
                borderViewers.remove(viewerId);
                continue;
            }
            if (plugin.getCitySurveyorModule() != null && plugin.getCitySurveyorModule().isHoldingSurveyor(viewerId)) {
                continue;
            }
            String cityId = sultanate.getPlayerCityId(viewerId);
            if (cityId == null) {
                cityId = sultanate.findCityAtChunk(player.getLocation().getChunk());
            }
            if (cityId == null) continue;

            World world = player.getWorld();
            String wName = world.getName();
            Set<String> chunks = sultanate.getCityChunks(cityId);
            int pCx = player.getLocation().getBlockX() >> 4;
            int pCz = player.getLocation().getBlockZ() >> 4;
            double y = player.getLocation().getY() + 1.0;

            int[] rgb = rgbForColorCode(sultanate.getCityColor(cityId));
            Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(rgb[0], rgb[1], rgb[2]), 1.35f);

            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    int cx = pCx + dx;
                    int cz = pCz + dz;
                    if (!chunks.contains(sultanate.getChunkKey(wName, cx, cz))) continue;
                    int minX = cx << 4;
                    int minZ = cz << 4;
                    if (isOuterEdge(chunks.contains(sultanate.getChunkKey(wName, cx, cz - 1)))) {
                        for (int i = 0; i <= 16; i += 2) player.spawnParticle(Particle.DUST, minX + i, y, minZ, 1, 0, 0, 0, 0, dust);
                    }
                    if (isOuterEdge(chunks.contains(sultanate.getChunkKey(wName, cx, cz + 1)))) {
                        for (int i = 0; i <= 16; i += 2) player.spawnParticle(Particle.DUST, minX + i, y, minZ + 16, 1, 0, 0, 0, 0, dust);
                    }
                    if (isOuterEdge(chunks.contains(sultanate.getChunkKey(wName, cx - 1, cz)))) {
                        for (int i = 0; i <= 16; i += 2) player.spawnParticle(Particle.DUST, minX, y, minZ + i, 1, 0, 0, 0, 0, dust);
                    }
                    if (isOuterEdge(chunks.contains(sultanate.getChunkKey(wName, cx + 1, cz)))) {
                        for (int i = 0; i <= 16; i += 2) player.spawnParticle(Particle.DUST, minX + 16, y, minZ + i, 1, 0, 0, 0, 0, dust);
                    }
                }
            }
        }
    }

    // --- Pure Static Helpers (unit-tested in CityDistrictCheck) ---

    public static String normalizeChunkKeyForYaml(String chunkKey) {
        if (chunkKey == null) return "";
        return chunkKey.replace(':', '_').replace('.', '_');
    }

    public static String parseDistrictAlias(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "residential", "жилой", "жилье", "жильё", "квартал" -> DISTRICT_RESIDENTIAL;
            case "farm", "ферма", "поле" -> DISTRICT_FARM;
            case "market", "рынок", "базар", "торг" -> DISTRICT_MARKET;
            case "workshop", "мастерская", "кузница" -> DISTRICT_WORKSHOP;
            case "fort", "крепость", "форт", "бастион" -> DISTRICT_FORT;
            case "park", "парк", "сад" -> DISTRICT_PARK;
            case "clear", "none", "сброс", "убрать", "очистить" -> DISTRICT_NONE;
            default -> null;
        };
    }

    public static String districtDisplayName(String districtType) {
        if (districtType == null) return "Обычный чанк";
        return switch (districtType.toLowerCase(Locale.ROOT)) {
            case DISTRICT_RESIDENTIAL -> "Жилой квартал";
            case DISTRICT_FARM -> "Ферма";
            case DISTRICT_MARKET -> "Базар";
            case DISTRICT_WORKSHOP -> "Мастерская";
            case DISTRICT_FORT -> "Крепость";
            case DISTRICT_PARK -> "Парк";
            default -> "Обычный чанк";
        };
    }

    public static int calculateBonusVillagerCap(int residentialChunks) {
        return Math.max(0, residentialChunks) * 2;
    }

    public static int calculateDistrictIncomeBonus(int marketChunks, int farmChunks, int residentialChunks) {
        return Math.max(0, marketChunks) * 3
                + Math.max(0, farmChunks) * 2
                + Math.max(0, residentialChunks);
    }

    public static int calculateGuardCap(int fortChunks) {
        return Math.min(MAX_GUARDS_PER_CITY, 1 + Math.max(0, fortChunks));
    }

    public static int calculateHappiness(int distinctDistricts, int parkChunks, int villagerCount, int villagerCap, int treasury) {
        int base = 45;
        int diversityBonus = Math.min(25, Math.max(0, distinctDistricts) * 5);
        int parkBonus = Math.min(15, Math.max(0, parkChunks) * 5);
        int villagerBonus = 0;
        if (villagerCap > 0 && villagerCount > 0) {
            double ratio = Math.min(1.0, (double) villagerCount / (double) villagerCap);
            villagerBonus = (int) Math.round(ratio * 10.0);
        }
        int treasuryBonus = Math.min(10, Math.max(0, treasury) / 6);
        int total = base + diversityBonus + parkBonus + villagerBonus + treasuryBonus;
        return Math.max(0, Math.min(100, total));
    }

    // --- Public Query Contract ---

    public String getChunkDistrict(String cityId, String chunkKey) {
        if (cityId == null || chunkKey == null) return DISTRICT_NONE;
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        if (cfg == null) return DISTRICT_NONE;
        String basePath = "cities." + cityId + ".districts.";
        String raw = cfg.getString(basePath + normalizeChunkKeyForYaml(chunkKey));
        if (raw == null && chunkKey.contains(":")) {
            raw = cfg.getString(basePath + chunkKey);
        }
        if (raw == null) return DISTRICT_NONE;
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        return VALID_DISTRICTS.contains(normalized) ? normalized : DISTRICT_NONE;
    }

    public String getDistrictDisplayName(String districtType) {
        return districtDisplayName(districtType);
    }

    public int getCityHappiness(String cityId) {
        if (cityId == null) return 0;
        Map<String, Integer> counts = getDistrictCounts(cityId);
        int distinct = counts.size();
        int parks = counts.getOrDefault(DISTRICT_PARK, 0);
        int villagers = sultanate.getCityVillagerCount(cityId);
        int villagerCap = sultanate.getCityVillagerCap(cityId);
        int treasury = sultanate.getCityTreasury(cityId);
        int base = calculateHappiness(distinct, parks, villagers, villagerCap, treasury);
        int bonus = CityGovernance.getBonusHappiness(sultanate.getCityType(cityId));
        return Math.max(0, Math.min(100, base + bonus));
    }

    public int getDistrictCost(String cityId, String districtType) {
        int base = Math.max(0, plugin.getConfig().getInt("sultanate.district-cost", DEFAULT_DISTRICT_COST));
        return CityGovernance.applyDistrictDiscount(sultanate.getCityType(cityId), districtType, base);
    }

    public int getGuardCost() {
        return Math.max(0, plugin.getConfig().getInt("sultanate.guard-cost", DEFAULT_GUARD_COST));
    }

    public int getCityGuardCap(String cityId) {
        if (cityId == null) return 1;
        int fortChunks = getDistrictCounts(cityId).getOrDefault(DISTRICT_FORT, 0);
        int bonus = CityGovernance.getBonusGuardCap(sultanate.getCityType(cityId));
        return Math.min(MAX_GUARDS_PER_CITY + bonus, calculateGuardCap(fortChunks) + bonus);
    }

    public int getBonusVillagerCap(String cityId) {
        if (cityId == null) return 0;
        return calculateBonusVillagerCap(getDistrictCounts(cityId).getOrDefault(DISTRICT_RESIDENTIAL, 0));
    }

    public int getDistinctDistrictCount(String cityId) {
        if (cityId == null) return 0;
        return getDistrictCounts(cityId).size();
    }

    public int getDistrictIncomeBonus(String cityId) {
        if (cityId == null) return 0;
        Map<String, Integer> counts = getDistrictCounts(cityId);
        return calculateDistrictIncomeBonus(
                counts.getOrDefault(DISTRICT_MARKET, 0),
                counts.getOrDefault(DISTRICT_FARM, 0),
                counts.getOrDefault(DISTRICT_RESIDENTIAL, 0)
        );
    }

    // --- Commands ---

    public boolean handleDistrictCommand(Player player, String[] args) {
        String cityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (cityId == null) {
            player.sendMessage("§c[Город] §fВы не состоите в городе. Создайте его командой §e/sultan create <название>§f.");
            return true;
        }

        String sub = extractSubArg(args);
        if (sub.isEmpty() || sub.equalsIgnoreCase("list") || sub.equalsIgnoreCase("список")) {
            sendDistrictList(player, cityId);
            return true;
        }

        String targetDistrict = parseDistrictAlias(sub);
        if (targetDistrict == null) {
            player.sendMessage("§c[Районы] §fНеизвестный тип района: §e" + sub);
            player.sendMessage("§7Доступно: §eresidential§7 (жилой), §afarm§7 (ферма), §6market§7 (рынок), §bworkshop§7 (мастерская), §9fort§7 (крепость), §2park§7 (парк), §fclear§7 (сброс), §flist§7 (список).");
            return true;
        }

        if (!sultanate.isCityManager(cityId, player.getUniqueId())) {
            player.sendMessage("§c[Районы] §fМенять специализацию чанков может только правитель или заместитель города.");
            return true;
        }

        Chunk chunk = player.getLocation().getChunk();
        String chunkOwner = sultanate.findCityAtChunk(chunk);
        if (!cityId.equals(chunkOwner)) {
            player.sendMessage("§c[Районы] §fВстаньте в чанк, принадлежащий вашему городу.");
            return true;
        }

        String chunkKey = sultanate.getChunkKey(chunk);
        String current = getChunkDistrict(cityId, chunkKey);
        String yamlPath = "cities." + cityId + ".districts." + normalizeChunkKeyForYaml(chunkKey);
        YamlConfiguration cfg = sultanate.getCitiesConfig();

        if (DISTRICT_NONE.equals(targetDistrict)) {
            if (DISTRICT_NONE.equals(current)) {
                player.sendMessage("§e[Районы] §fЭтот чанк уже является обычным.");
                return true;
            }
            cfg.set(yamlPath, null);
            sultanate.saveCitiesConfig();
            player.sendMessage("§a[Районы] §fСпециализация чанка сброшена. Теперь это: §fОбычный чанк§a.");
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 0.9f);
            return true;
        }

        if (targetDistrict.equals(current)) {
            player.sendMessage("§e[Районы] §fЭтот чанк уже назначен как " + getDistrictColor(current) + getDistrictDisplayName(current) + "§f.");
            return true;
        }

        int cost = getDistrictCost(cityId, targetDistrict);
        if (cost > 0 && !sultanate.spendFromTreasuryOrInventory(player, cityId, cost)) {
            player.sendMessage("§c[Районы] §fНедостаточно изумрудов! Нужно §e" + cost + " изумр. §f(из казны города или инвентаря).");
            return true;
        }

        cfg.set(yamlPath, targetDistrict);
        sultanate.saveCitiesConfig();

        String coloredName = getDistrictColor(targetDistrict) + getDistrictDisplayName(targetDistrict);
        player.sendMessage("§a[Районы] §fЧанк назначен как " + coloredName + "§f! (§7-" + cost + " изумр.§f)");
        player.sendMessage("§7Эффект: §f" + getDistrictDescription(targetDistrict));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
        player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1.0, 0), 16, 0.6, 0.5, 0.6, 0.05);
        return true;
    }

    public boolean handleMapCommand(Player player) {
        World world = player.getWorld();
        String worldName = world.getName();
        Chunk playerChunk = player.getLocation().getChunk();
        int centerX = playerChunk.getX();
        int centerZ = playerChunk.getZ();

        String myCity = sultanate.getPlayerCityId(player.getUniqueId());
        Set<String> myChunks = myCity != null ? sultanate.getCityChunks(myCity) : Collections.emptySet();

        // Build in-memory chunk -> cityId index so we never load unloaded chunks.
        Map<String, String> chunkOwners = new HashMap<>();
        for (String cid : sultanate.getAllCityIds()) {
            for (String key : sultanate.getCityChunks(cid)) {
                chunkOwners.put(key, cid);
            }
        }

        String currentKey = sultanate.getChunkKey(worldName, centerX, centerZ);
        String currentOwner = chunkOwners.get(currentKey);
        String locationLabel;
        if (currentOwner != null) {
            String district = getChunkDistrict(currentOwner, currentKey);
            locationLabel = "§e" + sultanate.getCityDisplayName(currentOwner) + " §7(" + getDistrictColor(district) + getDistrictDisplayName(district) + "§7)";
        } else {
            locationLabel = "§8Дикие земли";
        }

        player.sendMessage("§6§l═══ Карта чанков §7(С ↑) §6§l═══");
        player.sendMessage("§7Чанк §f[" + centerX + ", " + centerZ + "] §7• " + locationLabel);

        for (int dz = -3; dz <= 3; dz++) {
            StringBuilder row = new StringBuilder(dz == 0 ? "§7З " : "  ");
            for (int dx = -4; dx <= 4; dx++) {
                int cx = centerX + dx;
                int cz = centerZ + dz;
                String key = sultanate.getChunkKey(worldName, cx, cz);
                String owner = chunkOwners.get(key);
                boolean isCenter = (dx == 0 && dz == 0);

                if (isCenter) {
                    if (myCity != null && myCity.equals(owner)) {
                        String dist = getChunkDistrict(myCity, key);
                        row.append(getDistrictColor(dist)).append("★");
                    } else if (owner != null) {
                        row.append("§c★");
                    } else {
                        row.append("§f★");
                    }
                } else if (myCity != null && myCity.equals(owner)) {
                    String dist = getChunkDistrict(myCity, key);
                    row.append(getDistrictColor(dist)).append("■");
                } else if (owner != null) {
                    row.append("§c■");
                } else if (myCity != null && isAdjacentToChunkSet(myChunks, worldName, cx, cz)) {
                    row.append("§7□");
                } else {
                    row.append("§8·");
                }
                if (dx < 4) row.append(" ");
            }
            if (dz == 0) row.append(" §7В");
            player.sendMessage(row.toString());
        }

        player.sendMessage("§f★§7 Вы  §f■§7 Свой  §7□§7 Купить  §c■§7 Чужой  §8·§7 Дикие");
        player.sendMessage("§e■§7 Жилой  §a■§7 Ферма  §6■§7 Базар  §b■§7 Мастерская  §9■§7 Крепость  §2■§7 Парк");
        if (myCity != null) {
            int nextPrice = sultanate.getNextChunkPrice(myCity);
            player.sendMessage("§7Следующий чанк: §a" + nextPrice + " изумр. §8(/city buychunk)");
        }
        sultanate.spawnChunkBorderParticles(player, world, centerX, centerZ);
        return true;
    }

    public boolean handleGuardCommand(Player player) {
        String cityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (cityId == null) {
            player.sendMessage("§c[Стража] §fВы не состоите в городе.");
            return true;
        }
        if (!sultanate.isCityManager(cityId, player.getUniqueId())) {
            player.sendMessage("§c[Стража] §fПризывать стражей может только правитель или заместитель города.");
            return true;
        }

        Chunk chunk = player.getLocation().getChunk();
        String chunkOwner = sultanate.findCityAtChunk(chunk);
        if (!cityId.equals(chunkOwner)) {
            player.sendMessage("§c[Стража] §fВстаньте в чанк вашего города (лучше всего — в район «Крепость»).");
            return true;
        }

        int cap = getCityGuardCap(cityId);
        int currentGuards = countCityGuards(cityId);
        if (currentGuards >= cap) {
            player.sendMessage("§c[Стража] §fДостигнут лимит стражей: §e" + currentGuards + "/" + cap + "§c.");
            player.sendMessage("§7Назначьте больше чанков крепостью (§e/city district fort§7), чтобы увеличить лимит.");
            return true;
        }

        int cost = getGuardCost();
        if (cost > 0 && !sultanate.spendFromTreasuryOrInventory(player, cityId, cost)) {
            player.sendMessage("§c[Стража] §fНедостаточно изумрудов! Найм стража стоит §e" + cost + " изумр.");
            return true;
        }

        CityGovernance.CityType type = sultanate.getCityType(cityId);
        String cityColor = sultanate.getCityColor(cityId);
        Location spawnLoc = player.getLocation();
        IronGolem golem = (IronGolem) player.getWorld().spawnEntity(spawnLoc, EntityType.IRON_GOLEM);
        golem.setPlayerCreated(true);
        golem.setPersistent(true);
        golem.setRemoveWhenFarAway(false);
        golem.setCustomName(cityColor + "⚔ " + type.getGuardLabel() + " §f" + sultanate.getCityDisplayName(cityId));
        golem.setCustomNameVisible(true);
        golem.getPersistentDataContainer().set(guardCityKey, PersistentDataType.STRING, cityId);

        player.playSound(spawnLoc, Sound.BLOCK_ANVIL_USE, 0.7f, 1.15f);
        player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, spawnLoc.clone().add(0, 1.4, 0), 18, 0.6, 0.6, 0.6, 0.05);
        player.sendMessage("§a[Стража] §f" + type.getGuardLabel() + " призван на защиту города! (§e" + (currentGuards + 1) + "/" + cap + "§f, §7-" + cost + " изумр.§f)");

        String district = getChunkDistrict(cityId, sultanate.getChunkKey(chunk));
        if (!DISTRICT_FORT.equals(district)) {
            player.sendMessage("§7Совет: в районе «Крепость» (§e/city district fort§7) не спавнятся монстры и растёт лимит стражей.");
        }
        return true;
    }

    // --- Event Listeners ---

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockGrow(BlockGrowEvent event) {
        Block block = event.getBlock();
        String cityId = sultanate.findCityAtChunk(block.getChunk());
        if (cityId == null) return;
        String district = getChunkDistrict(cityId, sultanate.getChunkKey(block.getChunk()));
        if (!DISTRICT_FARM.equals(district)) return;

        BlockState newState = event.getNewState();
        BlockData data = newState.getBlockData();
        if (data instanceof Ageable ageable && ageable.getAge() < ageable.getMaximumAge() && random.nextDouble() < 0.35) {
            ageable.setAge(Math.min(ageable.getMaximumAge(), ageable.getAge() + 1));
            newState.setBlockData(ageable);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCropHarvest(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE) return;
        Block block = event.getBlock();
        BlockData data = block.getBlockData();
        if (!(data instanceof Ageable ageable) || ageable.getAge() < ageable.getMaximumAge()) return;

        Material bonusDrop = getBonusCropDrop(block.getType());
        if (bonusDrop == null) return;

        String cityId = sultanate.findCityAtChunk(block.getChunk());
        if (cityId == null) return;
        String district = getChunkDistrict(cityId, sultanate.getChunkKey(block.getChunk()));
        if (!DISTRICT_FARM.equals(district)) return;

        if (random.nextDouble() < 0.40) {
            block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.3, 0.5), new ItemStack(bonusDrop, 1));
        }
    }

    public static boolean shouldBlockMonsterSpawn(boolean inOrNearCity, int blockLight) {
        return inOrNearCity || blockLight >= 8;
    }

    public boolean isInOrNearAnyCity(Chunk chunk) {
        if (chunk == null || chunk.getWorld() == null) return false;
        World w = chunk.getWorld();
        int cx = chunk.getX();
        int cz = chunk.getZ();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (sultanate.findCityAtChunk(w, cx + dx, cz + dz) != null) {
                    return true;
                }
            }
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        if (!(event.getEntity() instanceof Monster)
                && event.getEntityType() != EntityType.PHANTOM
                && event.getEntityType() != EntityType.SLIME) {
            return;
        }
        CreatureSpawnEvent.SpawnReason reason = event.getSpawnReason();
        if (reason != CreatureSpawnEvent.SpawnReason.NATURAL
                && reason != CreatureSpawnEvent.SpawnReason.DEFAULT
                && reason != CreatureSpawnEvent.SpawnReason.CHUNK_GEN
                && reason != CreatureSpawnEvent.SpawnReason.PATROL
                && reason != CreatureSpawnEvent.SpawnReason.REINFORCEMENTS) {
            return;
        }
        Location loc = event.getLocation();
        if (loc.getWorld() == null || loc.getWorld().getEnvironment() != World.Environment.NORMAL) {
            return;
        }
        boolean inOrNearCity = isInOrNearAnyCity(loc.getChunk());
        int blockLight = loc.getBlock().getLightFromBlocks();
        if (shouldBlockMonsterSpawn(inOrNearCity, blockLight)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || from.getWorld() == null || to.getWorld() == null) return;
        if (from.getWorld().equals(to.getWorld())
                && (from.getBlockX() >> 4) == (to.getBlockX() >> 4)
                && (from.getBlockZ() >> 4) == (to.getBlockZ() >> 4)) {
            return;
        }

        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.SPECTATOR) return;
        Chunk toChunk = to.getChunk();
        String cityId = sultanate.findCityAtChunk(toChunk);
        if (cityId == null) return;
        String district = getChunkDistrict(cityId, sultanate.getChunkKey(toChunk));
        if (!DISTRICT_FORT.equals(district)) return;

        if (isIntruder(player, cityId)) {
            applySoftEffect(player, PotionEffectType.GLOWING, 120, 0);
            long now = System.currentTimeMillis();
            if (now - fortAlertCooldown.getOrDefault(player.getUniqueId(), 0L) >= FORT_ALERT_COOLDOWN_MS) {
                fortAlertCooldown.put(player.getUniqueId(), now);
                player.sendActionBar("§c⚔ Вы вошли в крепость города §f" + sultanate.getCityDisplayName(cityId) + "§c!");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGuardTarget(EntityTargetLivingEntityEvent event) {
        if (!(event.getEntity() instanceof IronGolem golem)) return;
        String guardCity = golem.getPersistentDataContainer().get(guardCityKey, PersistentDataType.STRING);
        if (guardCity == null) return;

        LivingEntity target = event.getTarget();
        if (target == null) return;
        if (target instanceof Villager) {
            event.setCancelled(true);
            event.setTarget(null);
            return;
        }
        if (target instanceof Player targetPlayer) {
            if (sultanate.isCityMember(guardCity, targetPlayer.getUniqueId())
                    || isCityAlly(guardCity, sultanate.getPlayerCityId(targetPlayer.getUniqueId()))) {
                event.setCancelled(true);
                event.setTarget(null);
            }
        }
    }

    // --- Periodic Tasks ---

    private void tickPlayerDistrictEffects() {
        Map<String, Integer> happinessCache = new HashMap<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.isOnline() || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) continue;
            Chunk chunk = player.getLocation().getChunk();
            String cityId = sultanate.findCityAtChunk(chunk);
            if (cityId == null) continue;

            String district = getChunkDistrict(cityId, sultanate.getChunkKey(chunk));
            boolean isMember = sultanate.isCityMember(cityId, player.getUniqueId());

            if (isMember) {
                int happiness = happinessCache.computeIfAbsent(cityId, this::getCityHappiness);
                switch (district) {
                    case DISTRICT_WORKSHOP -> applySoftEffect(player, PotionEffectType.HASTE, 100, 0);
                    case DISTRICT_FORT -> applySoftEffect(player, PotionEffectType.RESISTANCE, 100, 0);
                    case DISTRICT_PARK -> {
                        applySoftEffect(player, PotionEffectType.SPEED, 100, 0);
                        applySoftEffect(player, PotionEffectType.REGENERATION, 100, 0);
                    }
                    case DISTRICT_MARKET -> {
                        if (happiness >= 60) {
                            applySoftEffect(player, PotionEffectType.HERO_OF_THE_VILLAGE, 120, 0);
                        }
                    }
                    default -> {
                    }
                }
                if (happiness >= 75) {
                    applySoftEffect(player, PotionEffectType.SPEED, 100, 0);
                }
                CityDiplomacyAndEventsModule dip = plugin.getCityDiplomacyModule();
                if (dip != null) {
                    int lvl = dip.getCityLevel(cityId);
                    if (lvl >= 3) applySoftEffect(player, PotionEffectType.HERO_OF_THE_VILLAGE, 120, 0);
                    if (lvl >= 4) applySoftEffect(player, PotionEffectType.SPEED, 100, 0);
                    if (lvl >= 5) applySoftEffect(player, PotionEffectType.HASTE, 100, 0);
                }
            } else if (DISTRICT_FORT.equals(district) && isIntruder(player, cityId)) {
                applySoftEffect(player, PotionEffectType.GLOWING, 100, 0);
            }
        }
    }

    private void tickFarmGrowth() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.isOnline() || player.isDead()) continue;
            Chunk chunk = player.getLocation().getChunk();
            String cityId = sultanate.findCityAtChunk(chunk);
            if (cityId == null) continue;
            String district = getChunkDistrict(cityId, sultanate.getChunkKey(chunk));
            if (!DISTRICT_FARM.equals(district)) continue;

            World world = chunk.getWorld();
            int baseX = chunk.getX() << 4;
            int baseZ = chunk.getZ() << 4;
            int baseY = player.getLocation().getBlockY();

            for (int attempt = 0; attempt < 4; attempt++) {
                int bx = baseX + random.nextInt(16);
                int bz = baseZ + random.nextInt(16);
                for (int dy = -2; dy <= 3; dy++) {
                    int by = baseY + dy;
                    if (by < world.getMinHeight() || by >= world.getMaxHeight()) continue;
                    Block block = world.getBlockAt(bx, by, bz);
                    if (!isBoostableCrop(block.getType())) continue;
                    BlockData data = block.getBlockData();
                    if (data instanceof Ageable ageable && ageable.getAge() < ageable.getMaximumAge()) {
                        ageable.setAge(ageable.getAge() + 1);
                        block.setBlockData(ageable, false);
                        world.spawnParticle(Particle.HAPPY_VILLAGER, bx + 0.5, by + 0.5, bz + 0.5, 3, 0.25, 0.2, 0.25, 0.0);
                        break;
                    }
                }
            }
        }
    }

    // --- Internal Helpers ---

    private Map<String, Integer> getDistrictCounts(String cityId) {
        Map<String, Integer> counts = new HashMap<>();
        if (cityId == null) return counts;
        for (String chunkKey : sultanate.getCityChunks(cityId)) {
            String district = getChunkDistrict(cityId, chunkKey);
            if (!DISTRICT_NONE.equals(district)) {
                counts.merge(district, 1, Integer::sum);
            }
        }
        return counts;
    }

    private int countCityGuards(String cityId) {
        if (plugin.getCityGuardModule() != null) {
            return plugin.getCityGuardModule().countCityGuards(cityId);
        }
        int count = 0;
        for (World world : Bukkit.getWorlds()) {
            for (IronGolem golem : world.getEntitiesByClass(IronGolem.class)) {
                if (!golem.isValid() || golem.isDead()) continue;
                String tag = golem.getPersistentDataContainer().get(guardCityKey, PersistentDataType.STRING);
                if (cityId.equals(tag)) {
                    count++;
                }
            }
        }
        return count;
    }

    private boolean isIntruder(Player player, String cityId) {
        if (player.hasPermission("kolbidjon.city.admin") || player.hasPermission("kolbidjon.admin")) {
            return false;
        }
        if (sultanate.isCityMember(cityId, player.getUniqueId())) {
            return false;
        }
        String playerCity = sultanate.getPlayerCityId(player.getUniqueId());
        return !isCityAlly(cityId, playerCity);
    }

    private boolean isCityAlly(String cityA, String cityB) {
        if (cityA == null || cityB == null) return false;
        if (cityA.equals(cityB)) return true;
        YamlConfiguration cfg = sultanate.getCitiesConfig();
        if (cfg == null) return false;
        List<String> allies = cfg.getStringList("cities." + cityA + ".allies");
        return allies.contains(cityB);
    }

    private boolean isAdjacentToChunkSet(Set<String> chunks, String worldName, int cx, int cz) {
        return chunks.contains(sultanate.getChunkKey(worldName, cx + 1, cz))
                || chunks.contains(sultanate.getChunkKey(worldName, cx - 1, cz))
                || chunks.contains(sultanate.getChunkKey(worldName, cx, cz + 1))
                || chunks.contains(sultanate.getChunkKey(worldName, cx, cz - 1));
    }

    private void applySoftEffect(Player player, PotionEffectType type, int durationTicks, int amplifier) {
        PotionEffect existing = player.getPotionEffect(type);
        if (existing != null) {
            if (existing.getAmplifier() > amplifier) return;
            if (existing.getAmplifier() == amplifier && existing.getDuration() > durationTicks + 40) return;
        }
        player.addPotionEffect(new PotionEffect(type, durationTicks, amplifier, true, false, true));
    }

    private String extractSubArg(String[] args) {
        if (args == null || args.length == 0) return "";
        String first = args[0] == null ? "" : args[0].trim();
        if (first.equalsIgnoreCase("district") || first.equalsIgnoreCase("район")) {
            return args.length > 1 && args[1] != null ? args[1].trim() : "";
        }
        return first;
    }

    private void sendDistrictList(Player player, String cityId) {
        Map<String, Integer> counts = getDistrictCounts(cityId);
        int happiness = getCityHappiness(cityId);
        int incomeBonus = getDistrictIncomeBonus(cityId);
        int villagerBonus = getBonusVillagerCap(cityId);
        int fortChunks = counts.getOrDefault(DISTRICT_FORT, 0);
        int guardCap = getCityGuardCap(cityId);
        int cost = getDistrictCost(cityId, DISTRICT_RESIDENTIAL);

        player.sendMessage("§6§l═══ Районы города §e" + sultanate.getCityDisplayName(cityId) + " §6§l═══");
        player.sendMessage("§7Счастье: §a" + happiness + "% §7• Разнообразие: §f" + counts.size() + "/6 §7• Бонус дохода: §a+" + incomeBonus + " изумр.");
        player.sendMessage("§7Лимит жителей: §a+" + villagerBonus + " §7• Лимит стражей: §9" + countCityGuards(cityId) + "/" + guardCap);
        player.sendMessage("§e• Жилой квартал (residential): §f" + counts.getOrDefault(DISTRICT_RESIDENTIAL, 0) + " §7(+2 к лимиту жителей, +1 доход)");
        player.sendMessage("§a• Ферма (farm): §f" + counts.getOrDefault(DISTRICT_FARM, 0) + " §7(рост урожая, бонус-сбор, +2 доход)");
        player.sendMessage("§6• Базар (market): §f" + counts.getOrDefault(DISTRICT_MARKET, 0) + " §7(+3 доход, Герой деревни при счастье ≥60%)");
        player.sendMessage("§b• Мастерская (workshop): §f" + counts.getOrDefault(DISTRICT_WORKSHOP, 0) + " §7(Спешка I для горожан)");
        player.sendMessage("§9• Крепость (fort): §f" + fortChunks + " §7(нет спавна монстров, подсветка чужаков, +1 страж)");
        player.sendMessage("§2• Парк (park): §f" + counts.getOrDefault(DISTRICT_PARK, 0) + " §7(Скорость I + Регенерация I, +5% счастья)");

        Chunk chunk = player.getLocation().getChunk();
        if (cityId.equals(sultanate.findCityAtChunk(chunk))) {
            String cur = getChunkDistrict(cityId, sultanate.getChunkKey(chunk));
            player.sendMessage("§7Текущий чанк: " + getDistrictColor(cur) + getDistrictDisplayName(cur));
        }
        player.sendMessage("§7Назначить (§aот " + cost + " изумр.§7): §e/city district <тип|сброс> §8или через меню §f/city");
    }

    private String getDistrictColor(String districtType) {
        if (districtType == null) return "§f";
        return switch (districtType.toLowerCase(Locale.ROOT)) {
            case DISTRICT_RESIDENTIAL -> "§e";
            case DISTRICT_FARM -> "§a";
            case DISTRICT_MARKET -> "§6";
            case DISTRICT_WORKSHOP -> "§b";
            case DISTRICT_FORT -> "§9";
            case DISTRICT_PARK -> "§2";
            default -> "§f";
        };
    }

    private String getDistrictDescription(String districtType) {
        return switch (districtType) {
            case DISTRICT_RESIDENTIAL -> "+2 к лимиту жителей и +1 изумр. к доходу города.";
            case DISTRICT_FARM -> "Ускоренный рост культур, шанс бонусного урожая и +2 изумр. к доходу.";
            case DISTRICT_MARKET -> "+3 изумр. к доходу и «Герой деревни I» при счастье ≥60%.";
            case DISTRICT_WORKSHOP -> "«Спешка I» для жителей города внутри чанка.";
            case DISTRICT_FORT -> "Защита от спавна монстров, подсветка чужаков и +1 к лимиту стражей.";
            case DISTRICT_PARK -> "«Скорость I» и «Регенерация I» для жителей, +5% к счастью города.";
            default -> "Обычная территория города.";
        };
    }

    private boolean isBoostableCrop(Material mat) {
        return switch (mat) {
            case WHEAT, CARROTS, POTATOES, BEETROOTS, NETHER_WART, SWEET_BERRY_BUSH, MELON_STEM, PUMPKIN_STEM -> true;
            default -> false;
        };
    }

    private Material getBonusCropDrop(Material mat) {
        return switch (mat) {
            case WHEAT -> Material.WHEAT;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case BEETROOTS -> Material.BEETROOT;
            case NETHER_WART -> Material.NETHER_WART;
            case COCOA -> Material.COCOA_BEANS;
            default -> null;
        };
    }
}
