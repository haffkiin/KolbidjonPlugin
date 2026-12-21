package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Frog;
import org.bukkit.entity.LeashHitch;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityUnleashEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Позволяет связывать любые два забора поводком (ПКМ поводком по 1-му забору -> ПКМ по 2-му).
 * Использует невидимого беззвучного микро-якоря (Frog, scale 0.1) внутри забора А,
 * привязанного к ванильному узлу LeashHitch на заборе Б (и декоративный узел на заборе А).
 * Все связи сохраняются в fence_leads.yml и автоматически восстанавливаются при загрузке чанков/рестарте.
 */
public class FenceLeadModule implements Listener {

    public static final double DEFAULT_MAX_DISTANCE = 24.0;
    public static final double MIN_MAX_DISTANCE = 4.0;
    public static final double MAX_MAX_DISTANCE = 48.0;
    private static final long SELECTION_TTL_MS = 30_000L;
    private static final long CLICK_DEBOUNCE_MS = 150L;

    public record FenceLink(String worldName, int ax, int ay, int az, int bx, int by, int bz) {
        public boolean touches(String world, int x, int y, int z) {
            if (world == null || !world.equals(worldName)) return false;
            return (ax == x && ay == y && az == z) || (bx == x && by == y && bz == z);
        }

        public String canonicalKey() {
            return canonicalPairKey(worldName, ax, ay, az, bx, by, bz);
        }

        public String endpointAKey() {
            return blockKey(worldName, ax, ay, az);
        }

        public String endpointBKey() {
            return blockKey(worldName, bx, by, bz);
        }
    }

    private static final class ActiveLink {
        final FenceLink link;
        UUID anchorUuid;

        ActiveLink(FenceLink link, UUID anchorUuid) {
            this.link = link;
            this.anchorUuid = anchorUuid;
        }
    }

    private record PendingSelection(String worldName, int x, int y, int z, long expiresAt) {}

    private final KolbidjonPlugin plugin;
    private final SultanateModule sultanate;
    private final NamespacedKey anchorKey;
    private final File dataFile;

    private final Map<String, ActiveLink> activeLinks = new LinkedHashMap<>();
    private final Map<UUID, PendingSelection> pendingSelections = new HashMap<>();
    private final Map<UUID, Long> lastClickAt = new HashMap<>();

    private BukkitTask maintenanceTask;
    private boolean dirty = false;

    public FenceLeadModule(KolbidjonPlugin plugin, SultanateModule sultanate) {
        this.plugin = plugin;
        this.sultanate = sultanate;
        this.anchorKey = new NamespacedKey(plugin, "fence_lead_anchor");
        this.dataFile = new File(plugin.getDataFolder(), "fence_leads.yml");
        loadData();
    }

    // ==================== Pure Static Helpers (TDD-tested) ====================

    public static boolean isFenceMaterial(Material mat) {
        return mat != null && mat.name().endsWith("_FENCE");
    }

    public static double clampMaxDistance(double raw) {
        if (Double.isNaN(raw) || Double.isInfinite(raw)) return DEFAULT_MAX_DISTANCE;
        return Math.max(MIN_MAX_DISTANCE, Math.min(MAX_MAX_DISTANCE, raw));
    }

    public static String blockKey(String worldName, int x, int y, int z) {
        return worldName + "," + x + "," + y + "," + z;
    }

    public static String canonicalPairKey(String worldName, int ax, int ay, int az, int bx, int by, int bz) {
        boolean aFirst = ax < bx
                || (ax == bx && ay < by)
                || (ax == bx && ay == by && az <= bz);
        if (aFirst) {
            return worldName + ":" + ax + "," + ay + "," + az + "|" + bx + "," + by + "," + bz;
        }
        return worldName + ":" + bx + "," + by + "," + bz + "|" + ax + "," + ay + "," + az;
    }

    public static boolean isValidFencePair(String worldA, int ax, int ay, int az,
                                           String worldB, int bx, int by, int bz,
                                           double maxDistance) {
        if (worldA == null || worldB == null || worldA.isBlank() || !worldA.equals(worldB)) {
            return false;
        }
        long dx = (long) ax - bx;
        long dy = (long) ay - by;
        long dz = (long) az - bz;
        long distSq = dx * dx + dy * dy + dz * dz;
        if (distSq <= 0L) {
            return false;
        }
        double limit = clampMaxDistance(maxDistance);
        return distSq <= limit * limit + 1e-6;
    }

    public static String serializeLink(FenceLink link) {
        if (link == null || link.worldName() == null || link.worldName().isBlank()) return "";
        return link.worldName() + "," + link.ax() + "," + link.ay() + "," + link.az()
                + "," + link.bx() + "," + link.by() + "," + link.bz();
    }

    public static FenceLink parseLink(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String[] parts = raw.trim().split(",");
        if (parts.length != 7 || parts[0].isBlank()) return null;
        try {
            int ax = Integer.parseInt(parts[1]);
            int ay = Integer.parseInt(parts[2]);
            int az = Integer.parseInt(parts[3]);
            int bx = Integer.parseInt(parts[4]);
            int by = Integer.parseInt(parts[5]);
            int bz = Integer.parseInt(parts[6]);
            if (ax == bx && ay == by && az == bz) return null;
            return new FenceLink(parts[0], ax, ay, az, bx, by, bz);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static List<FenceLink> findLinksTouching(Collection<FenceLink> links, String world, int x, int y, int z) {
        if (links == null || links.isEmpty() || world == null) return List.of();
        List<FenceLink> out = new ArrayList<>();
        for (FenceLink link : links) {
            if (link != null && link.touches(world, x, y, z)) {
                out.add(link);
            }
        }
        return out;
    }

    // ==================== Lifecycle & Persistence ====================

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("fence-leads.enabled", true);
    }

    public double getMaxDistance() {
        return clampMaxDistance(plugin.getConfig().getDouble("fence-leads.max-distance", DEFAULT_MAX_DISTANCE));
    }

    public void startTasks() {
        stopTasks();
        // Initial restore after worlds load + periodic lightweight integrity check every 5s
        this.maintenanceTask = Bukkit.getScheduler().runTaskTimer(plugin, this::maintainLoadedLinks, 40L, 100L);
    }

    public void stopTasks() {
        if (maintenanceTask != null) {
            maintenanceTask.cancel();
            maintenanceTask = null;
        }
        pendingSelections.clear();
        lastClickAt.clear();
        if (dirty) {
            saveData();
        }
    }

    public void loadData() {
        activeLinks.clear();
        if (!dataFile.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(dataFile);
        for (String raw : yaml.getStringList("links")) {
            FenceLink link = parseLink(raw);
            if (link != null) {
                activeLinks.putIfAbsent(link.canonicalKey(), new ActiveLink(link, null));
            }
        }
    }

    public void saveData() {
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        YamlConfiguration yaml = new YamlConfiguration();
        List<String> serialized = new ArrayList<>(activeLinks.size());
        for (ActiveLink al : activeLinks.values()) {
            serialized.add(serializeLink(al.link));
        }
        yaml.set("links", serialized);
        try {
            yaml.save(dataFile);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save fence_leads.yml: " + e.getMessage());
        }
    }

    public boolean isFenceLeadAnchor(Entity entity) {
        return entity != null && entity.getPersistentDataContainer().has(anchorKey, PersistentDataType.STRING);
    }

    // ==================== Player Interactions ====================

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFenceBlockInteract(PlayerInteractEvent event) {
        if (!isEnabled()) return;
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;

        Block block = event.getClickedBlock();
        if (!isFenceMaterial(block.getType())) return;

        Player player = event.getPlayer();
        if (isPlayerLeadingRealMob(player)) return;

        ItemStack hand = player.getInventory().getItemInMainHand();
        Material mat = hand != null ? hand.getType() : Material.AIR;

        if (mat == Material.LEAD) {
            if (isDebounced(player)) {
                event.setCancelled(true);
                return;
            }
            event.setCancelled(true);
            handleFenceLeadClick(player, block);
        } else if (mat == Material.SHEARS && hasLinksAt(block)) {
            if (isDebounced(player)) {
                event.setCancelled(true);
                return;
            }
            event.setCancelled(true);
            handleSnipClick(player, block);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFenceEntityInteract(PlayerInteractEntityEvent event) {
        if (!isEnabled()) return;
        if (event.getHand() != EquipmentSlot.HAND) return;

        Entity clicked = event.getRightClicked();
        Player player = event.getPlayer();
        ItemStack hand = player.getInventory().getItemInMainHand();
        Material mat = hand != null ? hand.getType() : Material.AIR;

        if (isFenceLeadAnchor(clicked)) {
            event.setCancelled(true);
            Block fenceBlock = clicked.getLocation().getBlock();
            if (isFenceMaterial(fenceBlock.getType()) && !isPlayerLeadingRealMob(player)) {
                if (mat == Material.LEAD && !isDebounced(player)) {
                    handleFenceLeadClick(player, fenceBlock);
                } else if ((mat == Material.SHEARS || (player.isSneaking() && mat == Material.AIR)) && !isDebounced(player)) {
                    handleSnipClick(player, fenceBlock);
                }
            }
            return;
        }

        if (clicked instanceof LeashHitch hitch) {
            Block fenceBlock = hitch.getLocation().getBlock();
            if (!isFenceMaterial(fenceBlock.getType())) return;
            if (isPlayerLeadingRealMob(player)) return;

            if (mat == Material.LEAD) {
                if (isDebounced(player)) {
                    event.setCancelled(true);
                    return;
                }
                event.setCancelled(true);
                handleFenceLeadClick(player, fenceBlock);
                return;
            }

            if (hasLinksAt(fenceBlock)) {
                if (mat == Material.SHEARS || (player.isSneaking() && mat == Material.AIR)) {
                    if (!isDebounced(player)) {
                        handleSnipClick(player, fenceBlock);
                    }
                    event.setCancelled(true);
                    return;
                }
                if (!hasRealMobLeashedTo(hitch)) {
                    event.setCancelled(true);
                    ActionBarManager.send(player, ActionBarManager.PRIORITY_EVENT, 2500L,
                            "§7Снять поводок: §fудар ЛКМ§7, §fножницы §7или §fShift+ПКМ пустой рукой");
                }
            }
        }
    }

    private void handleFenceLeadClick(Player player, Block block) {
        if (!canEditFenceAt(player, block.getLocation())) {
            player.sendMessage("§c[Город] §fНельзя привязывать поводки на территории чужого города.");
            player.playSound(block.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        long now = System.currentTimeMillis();
        PendingSelection prev = pendingSelections.get(player.getUniqueId());
        if (prev != null && now > prev.expiresAt()) {
            pendingSelections.remove(player.getUniqueId());
            prev = null;
        }

        String worldName = block.getWorld().getName();
        int x = block.getX();
        int y = block.getY();
        int z = block.getZ();

        if (prev == null) {
            pendingSelections.put(player.getUniqueId(), new PendingSelection(worldName, x, y, z, now + SELECTION_TTL_MS));
            player.playSound(block.getLocation(), Sound.ENTITY_LEASH_KNOT_PLACE, 0.7f, 1.25f);
            block.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, block.getLocation().add(0.5, 0.65, 0.5), 6, 0.2, 0.2, 0.2, 0.01);
            ActionBarManager.send(player, ActionBarManager.PRIORITY_EVENT, 4000L,
                    "§a[Поводок] §fЗабор 1 выбран §7(" + x + ", " + y + ", " + z + ") §f→ ПКМ поводком по 2-му забору");
            return;
        }

        // Clicking same fence cancels selection
        if (prev.worldName().equals(worldName) && prev.x() == x && prev.y() == y && prev.z() == z) {
            pendingSelections.remove(player.getUniqueId());
            player.playSound(block.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 0.9f);
            ActionBarManager.send(player, ActionBarManager.PRIORITY_EVENT, 2500L, "§e[Поводок] §fВыбор забора отменён.");
            return;
        }

        double maxDist = getMaxDistance();
        if (!isValidFencePair(prev.worldName(), prev.x(), prev.y(), prev.z(), worldName, x, y, z, maxDist)) {
            if (!prev.worldName().equals(worldName)) {
                pendingSelections.remove(player.getUniqueId());
                player.sendMessage("§c[Поводок] §fОба забора должны быть в одном мире!");
            } else {
                player.sendMessage("§c[Поводок] §fЗаборы слишком далеко! Максимум §e" + (int) Math.round(maxDist) + " блоков§c.");
            }
            player.playSound(block.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        World w = block.getWorld();
        if (!w.isChunkLoaded(prev.x() >> 4, prev.z() >> 4)) {
            pendingSelections.remove(player.getUniqueId());
            player.sendMessage("§c[Поводок] §fПервый забор оказался в выгруженном чанке.");
            return;
        }
        Block blockA = w.getBlockAt(prev.x(), prev.y(), prev.z());
        if (!isFenceMaterial(blockA.getType())) {
            pendingSelections.remove(player.getUniqueId());
            player.sendMessage("§c[Поводок] §fПервый забор был сломан.");
            return;
        }
        if (!canEditFenceAt(player, blockA.getLocation())) {
            pendingSelections.remove(player.getUniqueId());
            player.sendMessage("§c[Город] §fНельзя привязывать поводки на территории чужого города.");
            return;
        }

        FenceLink link = new FenceLink(worldName, prev.x(), prev.y(), prev.z(), x, y, z);
        String key = link.canonicalKey();
        if (activeLinks.containsKey(key)) {
            pendingSelections.remove(player.getUniqueId());
            player.playSound(block.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
            ActionBarManager.send(player, ActionBarManager.PRIORITY_EVENT, 3000L, "§e[Поводок] §fЭти два забора уже связаны!");
            return;
        }

        // Consume 1 lead in survival/adventure
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (player.getGameMode() != GameMode.CREATIVE) {
            if (hand == null || hand.getType() != Material.LEAD || hand.getAmount() < 1) {
                pendingSelections.remove(player.getUniqueId());
                return;
            }
            hand.setAmount(hand.getAmount() - 1);
        }

        ActiveLink active = new ActiveLink(link, null);
        activeLinks.put(key, active);
        if (!materializeLink(active)) {
            activeLinks.remove(key);
            if (player.getGameMode() != GameMode.CREATIVE) {
                giveOrDropLead(player, block.getLocation(), 1);
            }
            pendingSelections.remove(player.getUniqueId());
            player.sendMessage("§c[Поводок] §fНе удалось закрепить поводок на этих заборах.");
            return;
        }

        dirty = true;
        saveData();

        // Visual & sound feedback
        w.playSound(block.getLocation(), Sound.ENTITY_LEASH_KNOT_PLACE, 0.9f, 1.05f);
        spawnLinkParticles(blockA.getLocation().add(0.5, 0.55, 0.5), block.getLocation().add(0.5, 0.55, 0.5));

        if (player.isSneaking()) {
            // Shift+RMB chains immediately from Fence B!
            pendingSelections.put(player.getUniqueId(), new PendingSelection(worldName, x, y, z, now + SELECTION_TTL_MS));
            ActionBarManager.send(player, ActionBarManager.PRIORITY_EVENT, 3500L,
                    "§a✔ Заборы связаны! §bЦепочка продолжена от (" + x + ", " + y + ", " + z + ")");
        } else {
            pendingSelections.remove(player.getUniqueId());
            ActionBarManager.send(player, ActionBarManager.PRIORITY_EVENT, 3500L,
                    "§a✔ Заборы связаны поводком! §7(Shift+ПКМ по 2-му — цепочка, удар/ножницы — снять)");
        }
    }

    private void handleSnipClick(Player player, Block fenceBlock) {
        if (!canEditFenceAt(player, fenceBlock.getLocation())) {
            player.sendMessage("§c[Город] §fНельзя снимать поводки на территории чужого города.");
            player.playSound(fenceBlock.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }
        int removed = breakLinksAt(fenceBlock, false);
        if (removed > 0) {
            if (player.getGameMode() != GameMode.CREATIVE) {
                giveOrDropLead(player, fenceBlock.getLocation(), removed);
            }
            fenceBlock.getWorld().playSound(fenceBlock.getLocation(), Sound.ENTITY_SHEEP_SHEAR, 0.7f, 1.15f);
            fenceBlock.getWorld().playSound(fenceBlock.getLocation(), Sound.ENTITY_LEASH_KNOT_BREAK, 0.85f, 1.0f);
            ActionBarManager.send(player, ActionBarManager.PRIORITY_EVENT, 2500L,
                    "§e[Поводок] §fСнято связей: §e" + removed);
        }
    }

    // ==================== Protection & Cleanup Events ====================

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAnchorDamage(EntityDamageEvent event) {
        if (isFenceLeadAnchor(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAnchorTarget(EntityTargetLivingEntityEvent event) {
        if (isFenceLeadAnchor(event.getTarget())) {
            event.setCancelled(true);
            event.setTarget(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAnchorUnleash(EntityUnleashEvent event) {
        if (!isFenceLeadAnchor(event.getEntity())) return;
        event.setDropLeash(false);
        EntityUnleashEvent.UnleashReason reason = event.getReason();
        if (reason == EntityUnleashEvent.UnleashReason.DISTANCE
                || reason == EntityUnleashEvent.UnleashReason.UNKNOWN) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakEvent event) {
        if (!(event.getEntity() instanceof LeashHitch hitch)) return;
        Block block = hitch.getLocation().getBlock();
        if (!hasLinksAt(block)) return;

        Player removerPlayer = null;
        if (event instanceof HangingBreakByEntityEvent byEnt) {
            Entity remover = byEnt.getRemover();
            if (remover instanceof Player p) {
                removerPlayer = p;
            } else if (remover instanceof Projectile proj && proj.getShooter() instanceof Player p) {
                removerPlayer = p;
            }
            if (removerPlayer != null && !canEditFenceAt(removerPlayer, block.getLocation())) {
                event.setCancelled(true);
                removerPlayer.sendMessage("§c[Город] §fНельзя снимать поводки на территории чужого города.");
                return;
            }
        }

        boolean dropLeads = removerPlayer == null || removerPlayer.getGameMode() != GameMode.CREATIVE;
        breakLinksAt(block, dropLeads);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFenceBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!isFenceMaterial(block.getType())) return;
        if (!hasLinksAt(block)) return;
        boolean drop = event.getPlayer() == null || event.getPlayer().getGameMode() != GameMode.CREATIVE;
        breakLinksAt(block, drop);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        for (Block block : event.blockList()) {
            if (isFenceMaterial(block.getType()) && hasLinksAt(block)) {
                breakLinksAt(block, true);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        for (Block block : event.blockList()) {
            if (isFenceMaterial(block.getType()) && hasLinksAt(block)) {
                breakLinksAt(block, true);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        Block block = event.getBlock();
        if (isFenceMaterial(block.getType()) && hasLinksAt(block)) {
            breakLinksAt(block, true);
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        if (!isEnabled()) return;
        Chunk chunk = event.getChunk();
        String worldName = chunk.getWorld().getName();
        int cx = chunk.getX();
        int cz = chunk.getZ();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!chunk.isLoaded()) return;
            for (Entity ent : chunk.getEntities()) {
                if (isFenceLeadAnchor(ent)) {
                    String linkKey = ent.getPersistentDataContainer().get(anchorKey, PersistentDataType.STRING);
                    if (linkKey == null || !activeLinks.containsKey(linkKey)) {
                        ent.remove();
                    } else {
                        ActiveLink al = activeLinks.get(linkKey);
                        if (al.anchorUuid == null) {
                            al.anchorUuid = ent.getUniqueId();
                        } else if (!al.anchorUuid.equals(ent.getUniqueId())) {
                            ent.remove();
                        }
                    }
                }
            }
            for (ActiveLink al : new ArrayList<>(activeLinks.values())) {
                FenceLink l = al.link;
                if (!worldName.equals(l.worldName())) continue;
                boolean touchesChunk = ((l.ax() >> 4) == cx && (l.az() >> 4) == cz)
                        || ((l.bx() >> 4) == cx && (l.bz() >> 4) == cz);
                if (touchesChunk) {
                    ensureLinkAlive(al);
                }
            }
        }, 2L);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        pendingSelections.remove(id);
        lastClickAt.remove(id);
    }

    // ==================== Core Maintenance & Entity Spawning ====================

    private void maintainLoadedLinks() {
        if (!isEnabled()) return;
        long now = System.currentTimeMillis();
        pendingSelections.entrySet().removeIf(e -> now > e.getValue().expiresAt());

        // Remove any orphaned anchor entities in loaded worlds
        for (World w : Bukkit.getWorlds()) {
            for (Frog frog : w.getEntitiesByClass(Frog.class)) {
                if (!isFenceLeadAnchor(frog)) continue;
                String key = frog.getPersistentDataContainer().get(anchorKey, PersistentDataType.STRING);
                ActiveLink al = key != null ? activeLinks.get(key) : null;
                if (al == null) {
                    frog.remove();
                } else if (al.anchorUuid == null) {
                    al.anchorUuid = frog.getUniqueId();
                } else if (!al.anchorUuid.equals(frog.getUniqueId())) {
                    frog.remove();
                }
            }
        }

        List<String> staleKeys = new ArrayList<>();
        for (Map.Entry<String, ActiveLink> entry : new ArrayList<>(activeLinks.entrySet())) {
            ActiveLink al = entry.getValue();
            if (!ensureLinkAlive(al)) {
                staleKeys.add(entry.getKey());
            }
        }
        if (!staleKeys.isEmpty()) {
            for (String key : staleKeys) {
                ActiveLink removed = activeLinks.remove(key);
                if (removed != null) {
                    cleanupRemovedActiveLink(removed, true);
                }
            }
            dirty = true;
        }
        if (dirty) {
            saveData();
        }
    }

    /**
     * Ensures a loaded link has intact fences, knots, and anchored leash.
     * Returns false ONLY when chunks are loaded and one of the fence blocks is genuinely gone.
     */
    private boolean ensureLinkAlive(ActiveLink al) {
        FenceLink l = al.link;
        World w = Bukkit.getWorld(l.worldName());
        if (w == null) return true;
        if (!w.isChunkLoaded(l.ax() >> 4, l.az() >> 4) || !w.isChunkLoaded(l.bx() >> 4, l.bz() >> 4)) {
            return true;
        }
        Block blockA = w.getBlockAt(l.ax(), l.ay(), l.az());
        Block blockB = w.getBlockAt(l.bx(), l.by(), l.bz());
        if (!isFenceMaterial(blockA.getType()) || !isFenceMaterial(blockB.getType())) {
            return false;
        }

        LeashHitch knotA = findOrSpawnKnot(blockA);
        LeashHitch knotB = findOrSpawnKnot(blockB);
        if (knotA == null || knotB == null) return true;

        Entity anchorEnt = al.anchorUuid != null ? Bukkit.getEntity(al.anchorUuid) : null;
        Frog anchor = (anchorEnt instanceof Frog f && f.isValid() && !f.isDead()) ? f : null;
        if (anchor == null) {
            anchor = findExistingAnchorAt(blockA, l.canonicalKey());
            if (anchor == null) {
                return materializeLink(al);
            }
            al.anchorUuid = anchor.getUniqueId();
        }

        Location expected = anchorLocation(blockA);
        if (!anchor.getWorld().equals(w) || anchor.getLocation().distanceSquared(expected) > 0.04) {
            anchor.teleport(expected);
        }
        anchor.setVelocity(new Vector(0, 0, 0));
        if (!anchor.isLeashed() || !knotB.equals(anchor.getLeashHolder())) {
            anchor.setLeashHolder(knotB);
        }
        return true;
    }

    private boolean materializeLink(ActiveLink al) {
        FenceLink l = al.link;
        World w = Bukkit.getWorld(l.worldName());
        if (w == null) return false;
        Block blockA = w.getBlockAt(l.ax(), l.ay(), l.az());
        Block blockB = w.getBlockAt(l.bx(), l.by(), l.bz());
        if (!isFenceMaterial(blockA.getType()) || !isFenceMaterial(blockB.getType())) return false;

        LeashHitch knotA = findOrSpawnKnot(blockA);
        LeashHitch knotB = findOrSpawnKnot(blockB);
        if (knotA == null || knotB == null) return false;

        String key = l.canonicalKey();
        Frog anchor = findExistingAnchorAt(blockA, key);
        if (anchor == null) {
            Location spawnLoc = anchorLocation(blockA);
            try {
                anchor = w.spawn(spawnLoc, Frog.class, frog -> {
                    frog.setInvisible(true);
                    frog.setSilent(true);
                    frog.setInvulnerable(true);
                    frog.setAI(false);
                    frog.setAware(false);
                    frog.setGravity(false);
                    frog.setCollidable(false);
                    frog.setPersistent(true);
                    frog.setRemoveWhenFarAway(false);
                    AttributeInstance scale = frog.getAttribute(Attribute.SCALE);
                    if (scale != null) {
                        scale.setBaseValue(0.1);
                    }
                    frog.getPersistentDataContainer().set(anchorKey, PersistentDataType.STRING, key);
                });
            } catch (Throwable t) {
                plugin.getLogger().warning("Failed to spawn fence-lead anchor: " + t.getMessage());
                return false;
            }
        }
        anchor.setVelocity(new Vector(0, 0, 0));
        anchor.setLeashHolder(knotB);
        al.anchorUuid = anchor.getUniqueId();
        return true;
    }

    private int breakLinksAt(Block fenceBlock, boolean dropLeads) {
        if (fenceBlock == null || fenceBlock.getWorld() == null) return 0;
        String wName = fenceBlock.getWorld().getName();
        int x = fenceBlock.getX();
        int y = fenceBlock.getY();
        int z = fenceBlock.getZ();

        List<ActiveLink> removed = new ArrayList<>();
        for (Map.Entry<String, ActiveLink> entry : new ArrayList<>(activeLinks.entrySet())) {
            if (entry.getValue().link.touches(wName, x, y, z)) {
                ActiveLink al = activeLinks.remove(entry.getKey());
                if (al != null) {
                    removed.add(al);
                }
            }
        }
        if (removed.isEmpty()) return 0;

        for (ActiveLink al : removed) {
            cleanupRemovedActiveLink(al, false);
        }
        if (dropLeads) {
            fenceBlock.getWorld().dropItemNaturally(
                    fenceBlock.getLocation().add(0.5, 0.5, 0.5),
                    new ItemStack(Material.LEAD, removed.size())
            );
        }
        dirty = true;
        saveData();
        return removed.size();
    }

    private void cleanupRemovedActiveLink(ActiveLink al, boolean dropLead) {
        FenceLink l = al.link;
        World w = Bukkit.getWorld(l.worldName());
        if (al.anchorUuid != null) {
            Entity ent = Bukkit.getEntity(al.anchorUuid);
            if (ent != null) {
                if (ent instanceof LivingEntity le && le.isLeashed()) {
                    le.setLeashHolder(null);
                }
                ent.remove();
            }
        }
        if (w == null) return;
        if (w.isChunkLoaded(l.ax() >> 4, l.az() >> 4)) {
            Block a = w.getBlockAt(l.ax(), l.ay(), l.az());
            Frog leftover = findExistingAnchorAt(a, l.canonicalKey());
            if (leftover != null) {
                if (leftover.isLeashed()) leftover.setLeashHolder(null);
                leftover.remove();
            }
            removeKnotIfUnused(a);
            if (dropLead) {
                w.dropItemNaturally(a.getLocation().add(0.5, 0.5, 0.5), new ItemStack(Material.LEAD, 1));
            }
        }
        if (w.isChunkLoaded(l.bx() >> 4, l.bz() >> 4)) {
            Block b = w.getBlockAt(l.bx(), l.by(), l.bz());
            removeKnotIfUnused(b);
        }
    }

    private Location anchorLocation(Block fenceA) {
        return new Location(fenceA.getWorld(), fenceA.getX() + 0.5, fenceA.getY() + 0.5, fenceA.getZ() + 0.5);
    }

    private LeashHitch findKnotAt(Block fenceBlock) {
        Location center = fenceBlock.getLocation().add(0.5, 0.5, 0.5);
        for (Entity ent : fenceBlock.getWorld().getNearbyEntities(center, 0.75, 0.75, 0.75, e -> e instanceof LeashHitch)) {
            Block eb = ent.getLocation().getBlock();
            if (eb.getX() == fenceBlock.getX() && eb.getY() == fenceBlock.getY() && eb.getZ() == fenceBlock.getZ()) {
                return (LeashHitch) ent;
            }
        }
        return null;
    }

    private LeashHitch findOrSpawnKnot(Block fenceBlock) {
        LeashHitch existing = findKnotAt(fenceBlock);
        if (existing != null && existing.isValid()) return existing;
        try {
            return fenceBlock.getWorld().spawn(fenceBlock.getLocation(), LeashHitch.class);
        } catch (Throwable t) {
            return findKnotAt(fenceBlock);
        }
    }

    private void removeKnotIfUnused(Block fenceBlock) {
        if (hasLinksAt(fenceBlock)) return;
        LeashHitch hitch = findKnotAt(fenceBlock);
        if (hitch == null || !hitch.isValid()) return;
        if (!hasRealMobLeashedTo(hitch)) {
            hitch.remove();
        }
    }

    private Frog findExistingAnchorAt(Block fenceA, String linkKey) {
        Location center = fenceA.getLocation().add(0.5, 0.5, 0.5);
        for (Entity ent : fenceA.getWorld().getNearbyEntities(center, 1.2, 1.2, 1.2, e -> e instanceof Frog)) {
            String stored = ent.getPersistentDataContainer().get(anchorKey, PersistentDataType.STRING);
            if (linkKey.equals(stored)) {
                return (Frog) ent;
            }
        }
        return null;
    }

    private boolean hasLinksAt(Block block) {
        if (block == null || block.getWorld() == null) return false;
        String w = block.getWorld().getName();
        int x = block.getX();
        int y = block.getY();
        int z = block.getZ();
        for (ActiveLink al : activeLinks.values()) {
            if (al.link.touches(w, x, y, z)) return true;
        }
        return false;
    }

    private boolean hasRealMobLeashedTo(LeashHitch hitch) {
        if (hitch == null || !hitch.isValid()) return false;
        for (Entity ent : hitch.getNearbyEntities(16, 16, 16)) {
            if (isFenceLeadAnchor(ent)) continue;
            if (ent instanceof LivingEntity le && le.isLeashed() && hitch.equals(le.getLeashHolder())) {
                return true;
            }
        }
        return false;
    }

    private boolean isPlayerLeadingRealMob(Player player) {
        if (player == null) return false;
        for (Entity ent : player.getNearbyEntities(16, 16, 16)) {
            if (isFenceLeadAnchor(ent)) continue;
            if (ent instanceof LivingEntity le && le.isLeashed() && player.equals(le.getLeashHolder())) {
                return true;
            }
        }
        return false;
    }

    private boolean canEditFenceAt(Player player, Location loc) {
        if (player == null || loc == null) return false;
        if (sultanate == null || !sultanate.isTerritoryProtectionEnabled()) return true;
        if (player.isOp() || player.hasPermission("kolbidjon.city.admin") || player.hasPermission("kolbidjon.admin")) {
            return true;
        }
        String cityId = sultanate.findCityAtChunk(loc);
        if (cityId == null) return true;
        return sultanate.isCityMember(cityId, player.getUniqueId()) || sultanate.canCommandCity(player, cityId);
    }

    private boolean isDebounced(Player player) {
        long now = System.currentTimeMillis();
        long prev = lastClickAt.getOrDefault(player.getUniqueId(), 0L);
        if (now - prev < CLICK_DEBOUNCE_MS) {
            return true;
        }
        lastClickAt.put(player.getUniqueId(), now);
        return false;
    }

    private void giveOrDropLead(Player player, Location fallbackLoc, int amount) {
        if (amount <= 0) return;
        ItemStack stack = new ItemStack(Material.LEAD, amount);
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(stack);
        for (ItemStack extra : overflow.values()) {
            fallbackLoc.getWorld().dropItemNaturally(fallbackLoc.clone().add(0.5, 0.5, 0.5), extra);
        }
    }

    private void spawnLinkParticles(Location a, Location b) {
        if (a == null || b == null || a.getWorld() == null || !a.getWorld().equals(b.getWorld())) return;
        double dist = a.distance(b);
        int steps = Math.max(4, Math.min(20, (int) Math.ceil(dist * 1.5)));
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            double x = a.getX() + (b.getX() - a.getX()) * t;
            double y = a.getY() + (b.getY() - a.getY()) * t - Math.sin(Math.PI * t) * Math.min(0.45, dist * 0.04);
            double z = a.getZ() + (b.getZ() - a.getZ()) * t;
            a.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, x, y, z, 1, 0.02, 0.02, 0.02, 0.0);
        }
    }
}
