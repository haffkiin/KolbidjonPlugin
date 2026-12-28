package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Firework;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowman;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Живой странствующий NPC Дед Мороз:
 * - Редко сам приходит к зарегистрированным ёлкам (/ny) или игрокам в Overworld, также призывается командой /dedmoroz spawn.
 * - ПКМ открывает «Мешок Деда Мороза» (подарок из рук в руки, поздравление с баффом, лавка новогодних предметов).
 * - Если игрок в Survival/Adventure ударит Деда Мороза — получает морозный отпор (обморожение + замедление + отбрасывание),
 *   попадает в Список непослушных на 5 минут (можно задобрить печенькой), а вокруг Деда Мороза появляются злые снеговики-телохранители.
 */
public class DedMorozModule implements Listener, CommandExecutor, TabCompleter {

    public enum AuraEffect {
        NONE,
        WARM_BLESSING,
        FROST_WARNING
    }

    public static final String VISUAL_MODEL_KEY = "ded_moroz_npc";
    public static final String SOUND_MERRY_CHRISTMAS = "kolbidjon:santa.merry_christmas";
    public static final String SOUND_HOHOHO = "kolbidjon:santa.hohoho";
    public static final long AMBIENT_VOICE_MIN_MS = 14_000L;
    public static final long AMBIENT_VOICE_MAX_MS = 26_000L;
    public static final double AMBIENT_VOICE_HEAR_RADIUS = 24.0;

    private static final class DedMorozMenuHolder implements InventoryHolder {
        final UUID santaEntityId;

        DedMorozMenuHolder(UUID santaEntityId) {
            this.santaEntityId = santaEntityId;
        }

        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    private record ActiveSanta(
            UUID entityId,
            UUID visualEntityId,
            String hostName,
            long expiresAtMillis,
            Set<UUID> giftedPlayers,
            Set<UUID> blessedPlayers
    ) {}

    private record GuardSnowman(UUID entityId, UUID santaId, long expiresAtMillis) {}

    private static final String[] GREETINGS = {
            "«С Новым годом, дружок! Пусть метель обходит твой дом стороной!»",
            "«Хо-хо-хо! Вижу, ты старался весь год — пусть удача не подводит!»",
            "«Тёплого очага, звонкого смеха и полных сундуков в Новом году!»",
            "«Не мёрзни в пурге, носи тулуп и делись мандаринами с друзьями!»",
            "«Пусть каждый рассвет над Новым Светом приносит чудо!»"
    };

    private static final int SLOT_GIFT = 11;
    private static final int SLOT_WISH = 13;
    private static final int SLOT_INFO = 15;

    private static final int SLOT_TRADE_MANDARIN = 19;
    private static final int SLOT_TRADE_SPARKLER = 20;
    private static final int SLOT_TRADE_CIDER = 21;
    private static final int SLOT_TRADE_GIFT = 22;
    private static final int SLOT_TRADE_LANTERN = 23;
    private static final int SLOT_TRADE_HAT = 24;
    private static final int SLOT_TRADE_COAT = 25;

    private final KolbidjonPlugin plugin;
    private final NamespacedKey dedMorozKey;
    private final NamespacedKey visualKey;
    private final NamespacedKey guardKey;
    private final Random random = new Random();

    private final Map<UUID, ActiveSanta> activeSantas = new HashMap<>();
    private final Map<UUID, GuardSnowman> activeGuards = new HashMap<>();
    private final Map<UUID, Long> naughtyUntil = new HashMap<>();
    private final Map<UUID, Long> lastFrostRetaliation = new HashMap<>();
    private final Map<UUID, Long> lastGuardSummon = new HashMap<>();
    private final Map<UUID, Long> lastAuraNotice = new HashMap<>();
    private final Map<UUID, Long> nextAmbientVoiceAt = new HashMap<>();
    private final Map<UUID, Long> lastInteractVoiceAt = new HashMap<>();

    private long nextAutoVisitAtMillis = 0L;
    private int auraStep = 0;
    private BukkitTask tickTask;
    private BukkitTask visualTask;

    public DedMorozModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        this.dedMorozKey = new NamespacedKey(plugin, "ded_moroz_npc");
        this.visualKey = new NamespacedKey(plugin, "ded_moroz_visual");
        this.guardKey = new NamespacedKey(plugin, "ded_moroz_guard");
        scheduleNextAutoVisit(System.currentTimeMillis());
    }

    // ==================== Pure Static Logic (TDD-tested) ====================

    public static boolean canTriggerSelfDefense(boolean enabled, GameMode attackerMode) {
        return enabled && (attackerMode == GameMode.SURVIVAL || attackerMode == GameMode.ADVENTURE);
    }

    public static long computeNaughtyUntilMillis(long nowMillis, int penaltySeconds) {
        long sec = Math.max(10, penaltySeconds);
        return nowMillis + sec * 1000L;
    }

    public static boolean isOnNaughtyList(long nowMillis, long naughtyUntilMillis) {
        return naughtyUntilMillis > 0L && nowMillis < naughtyUntilMillis;
    }

    public static boolean canTriggerCooldown(long nowMillis, long lastTriggeredMillis, long cooldownMillis) {
        if (cooldownMillis <= 0L) return true;
        return lastTriggeredMillis <= 0L || (nowMillis - lastTriggeredMillis) >= cooldownMillis;
    }

    public static int computeGuardSpawnCount(int activeGuards, int maxGuards, int desiredBatch) {
        if (maxGuards <= 0 || desiredBatch <= 0) return 0;
        int remaining = maxGuards - Math.max(0, activeGuards);
        if (remaining <= 0) return 0;
        return Math.min(desiredBatch, remaining);
    }

    public static NewYearModule.GiftRarity rollVisitGiftRarity(boolean hasRegisteredTree, boolean offeredTreat, double roll) {
        double r = Math.max(0.0, Math.min(1.0, roll));
        if (hasRegisteredTree && offeredTreat) {
            return r >= 0.65 ? NewYearModule.GiftRarity.LEGENDARY : NewYearModule.GiftRarity.RARE;
        }
        if (hasRegisteredTree || offeredTreat) {
            if (r >= 0.85) return NewYearModule.GiftRarity.LEGENDARY;
            if (r >= 0.45) return NewYearModule.GiftRarity.RARE;
            return NewYearModule.GiftRarity.COMMON;
        }
        if (r >= 0.95) return NewYearModule.GiftRarity.LEGENDARY;
        if (r >= 0.72) return NewYearModule.GiftRarity.RARE;
        return NewYearModule.GiftRarity.COMMON;
    }

    public static long computeNextVisitDelayMillis(int minMinutes, int maxMinutes, double randomUnit) {
        int min = Math.max(5, minMinutes);
        int max = Math.max(min, maxMinutes);
        double clamped = Math.max(0.0, Math.min(1.0, randomUnit));
        long minutes = min + Math.round((max - min) * clamped);
        return minutes * 60_000L;
    }

    public static boolean shouldAutoSpawnVisit(
            boolean enabled,
            boolean hasActiveDedMoroz,
            int onlineOverworldPlayers,
            long nowMillis,
            long nextVisitAtMillis) {
        return enabled
                && !hasActiveDedMoroz
                && onlineOverworldPlayers > 0
                && nextVisitAtMillis > 0L
                && nowMillis >= nextVisitAtMillis;
    }

    public static int computeTradeSlotPrice(int slot) {
        return switch (slot) {
            case SLOT_TRADE_MANDARIN -> 2;
            case SLOT_TRADE_SPARKLER -> 4;
            case SLOT_TRADE_CIDER -> 5;
            case SLOT_TRADE_GIFT -> 10;
            case SLOT_TRADE_LANTERN -> 12;
            case SLOT_TRADE_HAT -> 16;
            case SLOT_TRADE_COAT -> 18;
            default -> -1;
        };
    }

    public static String normalizeSubcommand(String raw) {
        if (raw == null || raw.isBlank()) return "status";
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "spawn", "призвать", "вызвать", "summon" -> "spawn";
            case "dismiss", "remove", "убрать", "прогнать", "уйти" -> "dismiss";
            case "reload", "перезагрузка", "перезагрузить" -> "reload";
            default -> "status";
        };
    }

    public static double computeVisualOffsetY(boolean moving, double phaseRad) {
        if (!moving) return 0.5;
        return 0.5 + Math.abs(Math.sin(phaseRad)) * 0.06;
    }

    public static AuraEffect classifyAuraEffect(double distanceSquared, double auraRadius, boolean onNaughtyList) {
        if (auraRadius <= 0.0 || distanceSquared < 0.0 || distanceSquared > auraRadius * auraRadius) {
            return AuraEffect.NONE;
        }
        return onNaughtyList ? AuraEffect.FROST_WARNING : AuraEffect.WARM_BLESSING;
    }

    public static double[] computeAuraRingPoint(double angleRad, double radius) {
        return new double[] { Math.cos(angleRad) * radius, Math.sin(angleRad) * radius };
    }

    public static String selectSantaVoiceKey(boolean festiveGreeting) {
        return festiveGreeting ? SOUND_MERRY_CHRISTMAS : SOUND_HOHOHO;
    }

    public static long computeNextVoiceDelayMillis(long minMs, long maxMs, double randomUnit) {
        long min = Math.max(5_000L, minMs);
        long max = Math.max(min, maxMs);
        double clamped = Math.max(0.0, Math.min(1.0, randomUnit));
        return min + Math.round((max - min) * clamped);
    }

    public static boolean shouldSpeakAmbientVoice(boolean hasNearbyPlayer, long nowMillis, long nextVoiceAtMillis) {
        return hasNearbyPlayer && nextVoiceAtMillis > 0L && nowMillis >= nextVoiceAtMillis;
    }

    // ==================== Lifecycle & Scheduler ====================

    public void startTasks() {
        stopTasks();
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 40L, 20L);
        visualTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickVisualsAndAura, 10L, 2L);
    }

    public void stopTasks() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        if (visualTask != null) {
            visualTask.cancel();
            visualTask = null;
        }
        dismissAll(false);
    }

    public void reloadSettings() {
        if (nextAutoVisitAtMillis <= 0L) {
            scheduleNextAutoVisit(System.currentTimeMillis());
        }
    }

    private void scheduleNextAutoVisit(long now) {
        int minMin = plugin.getConfig().getInt("ded-moroz.min-visit-interval-minutes", 45);
        int maxMin = plugin.getConfig().getInt("ded-moroz.max-visit-interval-minutes", 75);
        nextAutoVisitAtMillis = now + computeNextVisitDelayMillis(minMin, maxMin, random.nextDouble());
    }

    private boolean isEnabled() {
        return plugin.getConfig().getBoolean("ded-moroz.enabled", true);
    }

    private void tick() {
        long now = System.currentTimeMillis();

        // 1. Tick active Santas: gameplay aura (10m warmth / frost warning), departure timer
        double auraRadius = Math.max(2.0, plugin.getConfig().getDouble("ded-moroz.aura-radius", 10.0));
        Iterator<Map.Entry<UUID, ActiveSanta>> santaIt = activeSantas.entrySet().iterator();
        while (santaIt.hasNext()) {
            Map.Entry<UUID, ActiveSanta> entry = santaIt.next();
            ActiveSanta data = entry.getValue();
            Entity entity = Bukkit.getEntity(data.entityId());
            if (!(entity instanceof WanderingTrader santa) || !santa.isValid() || santa.isDead()) {
                removeVisualEntity(data.visualEntityId());
                nextAmbientVoiceAt.remove(data.entityId());
                lastInteractVoiceAt.remove(data.entityId());
                santaIt.remove();
                continue;
            }
            if (now >= data.expiresAtMillis()) {
                departSanta(santa, data.visualEntityId(), true);
                nextAmbientVoiceAt.remove(data.entityId());
                lastInteractVoiceAt.remove(data.entityId());
                santaIt.remove();
                continue;
            }
            sanitizeSantaEntity(santa);
            applyGameplayAura(santa, auraRadius, now);
            tickAmbientVoice(santa, now);
        }

        // 2. Tick temporary snowman bodyguards
        Iterator<Map.Entry<UUID, GuardSnowman>> guardIt = activeGuards.entrySet().iterator();
        while (guardIt.hasNext()) {
            GuardSnowman guard = guardIt.next().getValue();
            Entity entity = Bukkit.getEntity(guard.entityId());
            if (!(entity instanceof Snowman snowman) || !snowman.isValid() || snowman.isDead()) {
                guardIt.remove();
                continue;
            }
            if (now >= guard.expiresAtMillis() || !activeSantas.containsKey(guard.santaId())) {
                snowman.getWorld().spawnParticle(Particle.SNOWFLAKE, snowman.getLocation().add(0.0, 1.0, 0.0), 14, 0.4, 0.6, 0.4, 0.04);
                snowman.remove();
                guardIt.remove();
            }
        }

        // 3. Prune expired naughty entries
        naughtyUntil.entrySet().removeIf(e -> now >= e.getValue());

        // 4. Auto-visit check
        List<Player> overworldPlayers = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getWorld().getEnvironment() == World.Environment.NORMAL) {
                overworldPlayers.add(p);
            }
        }
        boolean autoEnabled = isEnabled() && plugin.getConfig().getBoolean("ded-moroz.auto-visits", true);
        if (shouldAutoSpawnVisit(autoEnabled, !activeSantas.isEmpty(), overworldPlayers.size(), now, nextAutoVisitAtMillis)) {
            spawnAutomaticVisit(overworldPlayers);
            scheduleNextAutoVisit(now);
        }
    }

    // ==================== Spawning & Departure ====================

    private void spawnAutomaticVisit(List<Player> overworldPlayers) {
        if (overworldPlayers.isEmpty()) return;
        NewYearModule ny = plugin.getNewYearModule();

        // Prefer visiting a registered New Year tree of an online player
        List<Player> treeOwners = new ArrayList<>();
        if (ny != null) {
            for (Player p : overworldPlayers) {
                Location treeLoc = ny.getRegisteredTreeLocation(p.getUniqueId());
                if (treeLoc != null && treeLoc.getWorld() != null
                        && treeLoc.getWorld().isChunkLoaded(treeLoc.getBlockX() >> 4, treeLoc.getBlockZ() >> 4)) {
                    treeOwners.add(p);
                }
            }
        }

        Player host;
        Location anchor;
        boolean atTree = false;
        if (!treeOwners.isEmpty()) {
            host = treeOwners.get(random.nextInt(treeOwners.size()));
            anchor = ny.getRegisteredTreeLocation(host.getUniqueId());
            atTree = true;
        } else {
            host = overworldPlayers.get(random.nextInt(overworldPlayers.size()));
            anchor = host.getLocation();
        }

        Location spawnLoc = findSafeSpawnNear(anchor, atTree ? 3 : 10, atTree ? 7 : 16);
        if (spawnLoc == null) {
            spawnLoc = anchor.clone().add(2.0, 0.5, 2.0);
        }

        spawnDedMoroz(spawnLoc, host.getName(), atTree);
    }

    public WanderingTrader spawnDedMoroz(Location loc, String hostName, boolean atTree) {
        if (loc == null || loc.getWorld() == null) return null;
        World world = loc.getWorld();
        int durationSec = Math.max(60, plugin.getConfig().getInt("ded-moroz.visit-duration-seconds", 600));

        WanderingTrader santa = (WanderingTrader) world.spawnEntity(loc, EntityType.WANDERING_TRADER);
        santa.setCustomName("§c§l❄ Дед Мороз ❄");
        santa.setCustomNameVisible(true);
        santa.setInvisible(true);
        santa.setSilent(true);
        santa.setCanDrinkMilk(false);
        santa.setCanDrinkPotion(false);
        santa.setRemoveWhenFarAway(false);
        santa.setCanPickupItems(false);
        santa.setDespawnDelay(durationSec * 20 + 200);
        santa.setRecipes(List.of());
        santa.getPersistentDataContainer().set(dedMorozKey, PersistentDataType.BYTE, (byte) 1);

        AttributeInstance maxHp = santa.getAttribute(Attribute.MAX_HEALTH);
        if (maxHp != null) {
            maxHp.setBaseValue(120.0);
            santa.setHealth(120.0);
        }
        santa.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, durationSec * 20, 1, false, false));

        equipSanta(santa);
        ItemDisplay visual = spawnSantaVisual(loc);

        long now = System.currentTimeMillis();
        long expiresAt = now + durationSec * 1000L;
        activeSantas.put(santa.getUniqueId(), new ActiveSanta(
                santa.getUniqueId(),
                visual != null ? visual.getUniqueId() : null,
                hostName != null ? hostName : "Новый Свет",
                expiresAt,
                new HashSet<>(),
                new HashSet<>()));
        nextAmbientVoiceAt.put(santa.getUniqueId(),
                now + computeNextVoiceDelayMillis(AMBIENT_VOICE_MIN_MS, AMBIENT_VOICE_MAX_MS, random.nextDouble()));

        launchFestiveFirework(loc.clone().add(0.0, 1.5, 0.0), Color.RED, Color.AQUA);
        world.playSound(loc, Sound.BLOCK_BELL_USE, 1.4f, 1.15f);
        playSantaVoice(santa, true, 1.35f);
        world.spawnParticle(Particle.SNOWFLAKE, loc.clone().add(0.0, 1.2, 0.0), 40, 1.2, 1.0, 1.2, 0.05);

        int mins = Math.max(1, Math.round(durationSec / 60.0f));
        String where = atTree
                ? "к ёлке §e" + hostName
                : "в гости к §e" + hostName;
        Bukkit.broadcastMessage("§c§l❄ [Дед Мороз] §fДед Мороз прилетел " + where
                + " §7(X: " + loc.getBlockX() + ", Y: " + loc.getBlockY() + ", Z: " + loc.getBlockZ() + ")§f!"
                + " Успейте забрать подарки — он пробудет §e" + mins + " мин§f!");

        return santa;
    }

    private void equipSanta(WanderingTrader santa) {
        EntityEquipment eq = santa.getEquipment();
        if (eq == null) return;

        // 3D ItemDisplay (kolbidjon:ded_moroz_npc) already renders the full outfit & ice staff;
        // keep hands empty so nothing ever floats in front of Santa's face.
        eq.setHelmet(null);
        eq.setChestplate(null);
        eq.setLeggings(null);
        eq.setBoots(null);
        eq.setItemInMainHand(null);
        eq.setItemInOffHand(null);

        eq.setHelmetDropChance(0.0f);
        eq.setChestplateDropChance(0.0f);
        eq.setLeggingsDropChance(0.0f);
        eq.setBootsDropChance(0.0f);
        eq.setItemInMainHandDropChance(0.0f);
        eq.setItemInOffHandDropChance(0.0f);
    }

    private void sanitizeSantaEntity(WanderingTrader santa) {
        if (santa.canDrinkMilk()) santa.setCanDrinkMilk(false);
        if (santa.canDrinkPotion()) santa.setCanDrinkPotion(false);
        if (!santa.isSilent()) santa.setSilent(true);
        EntityEquipment eq = santa.getEquipment();
        if (eq != null) {
            ItemStack main = eq.getItemInMainHand();
            if (main != null && main.getType() != Material.AIR) {
                eq.setItemInMainHand(null);
            }
            ItemStack off = eq.getItemInOffHand();
            if (off != null && off.getType() != Material.AIR) {
                eq.setItemInOffHand(null);
            }
        }
    }

    private void playSantaVoice(WanderingTrader santa, boolean festiveGreeting, float volume) {
        if (santa == null || !santa.isValid()) return;
        String soundKey = selectSantaVoiceKey(festiveGreeting);
        float pitch = 0.97f + random.nextFloat() * 0.06f;
        santa.getWorld().playSound(santa.getLocation(), soundKey, SoundCategory.NEUTRAL, volume, pitch);
    }

    private void playSantaVoiceThrottled(WanderingTrader santa, boolean festiveGreeting, float volume, long cooldownMs) {
        if (santa == null || !santa.isValid()) return;
        long now = System.currentTimeMillis();
        long last = lastInteractVoiceAt.getOrDefault(santa.getUniqueId(), 0L);
        if (!canTriggerCooldown(now, last, cooldownMs)) return;
        lastInteractVoiceAt.put(santa.getUniqueId(), now);
        playSantaVoice(santa, festiveGreeting, volume);
    }

    private void tickAmbientVoice(WanderingTrader santa, long now) {
        long nextAt = nextAmbientVoiceAt.getOrDefault(santa.getUniqueId(), 0L);
        if (nextAt <= 0L) {
            nextAmbientVoiceAt.put(santa.getUniqueId(),
                    now + computeNextVoiceDelayMillis(AMBIENT_VOICE_MIN_MS, AMBIENT_VOICE_MAX_MS, random.nextDouble()));
            return;
        }
        double radiusSq = AMBIENT_VOICE_HEAR_RADIUS * AMBIENT_VOICE_HEAR_RADIUS;
        boolean hasNearby = false;
        Location sLoc = santa.getLocation();
        for (Player p : santa.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(sLoc) <= radiusSq) {
                hasNearby = true;
                break;
            }
        }
        if (shouldSpeakAmbientVoice(hasNearby, now, nextAt)) {
            playSantaVoice(santa, false, 1.15f);
            nextAmbientVoiceAt.put(santa.getUniqueId(),
                    now + computeNextVoiceDelayMillis(AMBIENT_VOICE_MIN_MS, AMBIENT_VOICE_MAX_MS, random.nextDouble()));
        }
    }

    private ItemStack createColoredLeather(Material mat, Color color) {
        ItemStack item = new ItemStack(mat);
        if (item.getItemMeta() instanceof LeatherArmorMeta lam) {
            lam.setColor(color);
            item.setItemMeta(lam);
        }
        return item;
    }

    private ItemStack createDedMorozVisualItem() {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§c§lДед Мороз");
            meta.setItemModel(new NamespacedKey("kolbidjon", VISUAL_MODEL_KEY));
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemDisplay spawnSantaVisual(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        Location vLoc = loc.clone().add(0.0, 0.5, 0.0);
        vLoc.setPitch(0.0f);
        ItemDisplay display = (ItemDisplay) loc.getWorld().spawnEntity(vLoc, EntityType.ITEM_DISPLAY);
        display.setItemStack(createDedMorozVisualItem());
        display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
        display.setTeleportDuration(2);
        display.setInterpolationDuration(2);
        display.setGlowing(true);
        display.setGlowColorOverride(Color.fromRGB(255, 224, 120));
        display.setBrightness(new Display.Brightness(15, 15));
        display.setPersistent(false);
        display.getPersistentDataContainer().set(visualKey, PersistentDataType.BYTE, (byte) 1);
        return display;
    }

    private void removeVisualEntity(UUID visualId) {
        if (visualId == null) return;
        Entity e = Bukkit.getEntity(visualId);
        if (e != null && e.isValid()) {
            e.remove();
        }
    }

    private void tickVisualsAndAura() {
        if (activeSantas.isEmpty()) return;
        auraStep = (auraStep + 1) % 3600;
        double phase = auraStep * 0.35;
        boolean emitParticles = (auraStep % 2 == 0);
        Particle.DustOptions iceDust = new Particle.DustOptions(Color.fromRGB(130, 225, 255), 1.05f);
        Particle.DustOptions goldDust = new Particle.DustOptions(Color.fromRGB(255, 215, 85), 0.95f);

        for (ActiveSanta data : activeSantas.values()) {
            Entity se = Bukkit.getEntity(data.entityId());
            if (!(se instanceof WanderingTrader santa) || !santa.isValid() || santa.isDead()) continue;

            Location sLoc = santa.getLocation();
            boolean moving = santa.getVelocity().lengthSquared() > 0.0025;
            double offsetY = computeVisualOffsetY(moving, phase);

            if (data.visualEntityId() != null) {
                Entity ve = Bukkit.getEntity(data.visualEntityId());
                if (ve instanceof ItemDisplay visual && visual.isValid()) {
                    Location targetLoc = sLoc.clone().add(0.0, offsetY, 0.0);
                    targetLoc.setYaw(sLoc.getYaw());
                    targetLoc.setPitch(0.0f);
                    visual.teleport(targetLoc);
                }
            }

            if (emitParticles) {
                World world = santa.getWorld();
                double baseAngle = auraStep * 0.22;
                // Rotating frost & gold ring at Ded Moroz's feet
                double[] p1 = computeAuraRingPoint(baseAngle, 1.35);
                double[] p2 = computeAuraRingPoint(baseAngle + Math.PI, 1.35);
                world.spawnParticle(Particle.DUST, sLoc.getX() + p1[0], sLoc.getY() + 0.15, sLoc.getZ() + p1[1], 1, 0, 0, 0, 0, iceDust);
                world.spawnParticle(Particle.DUST, sLoc.getX() + p2[0], sLoc.getY() + 0.15, sLoc.getZ() + p2[1], 1, 0, 0, 0, 0, goldDust);

                // Ascending snowflake spiral + golden staff sparkles
                double[] sp = computeAuraRingPoint(-baseAngle * 1.4, 0.85);
                double spiralY = (auraStep % 20) * 0.11;
                world.spawnParticle(Particle.SNOWFLAKE, sLoc.getX() + sp[0], sLoc.getY() + 0.3 + spiralY, sLoc.getZ() + sp[1], 1, 0.05, 0.05, 0.05, 0.005);
                if (auraStep % 6 == 0) {
                    world.spawnParticle(Particle.END_ROD, sLoc.getX(), sLoc.getY() + 1.9, sLoc.getZ(), 2, 0.45, 0.35, 0.45, 0.01);
                }
            }
        }
    }

    private void applyGameplayAura(WanderingTrader santa, double auraRadius, long now) {
        Location sLoc = santa.getLocation();
        World world = santa.getWorld();
        for (Player player : world.getPlayers()) {
            double distSq = player.getLocation().distanceSquared(sLoc);
            boolean naughty = isOnNaughtyList(now, naughtyUntil.getOrDefault(player.getUniqueId(), 0L));
            AuraEffect effect = classifyAuraEffect(distSq, auraRadius, naughty);
            if (effect == AuraEffect.WARM_BLESSING) {
                if (player.getFreezeTicks() > 0) {
                    player.setFreezeTicks(0);
                }
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 60, 0, true, false, false));
                long lastNotice = lastAuraNotice.getOrDefault(player.getUniqueId(), 0L);
                if (canTriggerCooldown(now, lastNotice, 6_000L)) {
                    lastAuraNotice.put(player.getUniqueId(), now);
                    player.sendActionBar("§b❄ §fАура Деда Мороза согревает вас §e✦");
                }
            } else if (effect == AuraEffect.FROST_WARNING) {
                player.setFreezeTicks(Math.min(200, player.getFreezeTicks() + 40));
                world.spawnParticle(Particle.SNOWFLAKE, player.getLocation().add(0.0, 1.0, 0.0), 6, 0.4, 0.5, 0.4, 0.02);
                long lastNotice = lastAuraNotice.getOrDefault(player.getUniqueId(), 0L);
                if (canTriggerCooldown(now, lastNotice, 4_000L)) {
                    lastAuraNotice.put(player.getUniqueId(), now);
                    player.sendActionBar("§b❄ §cЛедяная аура Деда Мороза! Принеси Печеньку, чтобы помириться.");
                }
            }
        }
    }

    private void departSanta(WanderingTrader santa, UUID visualId, boolean announce) {
        Location loc = santa.getLocation();
        World world = santa.getWorld();
        launchFestiveFirework(loc.clone().add(0.0, 1.5, 0.0), Color.AQUA, Color.WHITE);
        world.spawnParticle(Particle.SNOWFLAKE, loc.clone().add(0.0, 1.2, 0.0), 45, 1.3, 1.1, 1.3, 0.06);
        world.playSound(loc, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1.0f, 1.2f);
        playSantaVoice(santa, true, 1.3f);
        removeVisualEntity(visualId);
        santa.remove();
        if (announce) {
            Bukkit.broadcastMessage("§b❄ §c§l[Дед Мороз] §fДед Мороз попрощался и улетел на санях дальше! До новых встреч!");
        }
    }

    public int dismissAll(boolean announce) {
        int count = 0;
        for (ActiveSanta data : new ArrayList<>(activeSantas.values())) {
            Entity e = Bukkit.getEntity(data.entityId());
            if (e instanceof WanderingTrader santa && santa.isValid()) {
                departSanta(santa, data.visualEntityId(), announce && count == 0);
                count++;
            } else {
                removeVisualEntity(data.visualEntityId());
            }
        }
        activeSantas.clear();
        nextAmbientVoiceAt.clear();
        lastInteractVoiceAt.clear();
        for (GuardSnowman guard : new ArrayList<>(activeGuards.values())) {
            Entity e = Bukkit.getEntity(guard.entityId());
            if (e instanceof Snowman snowman && snowman.isValid()) {
                snowman.remove();
            }
        }
        activeGuards.clear();
        return count;
    }

    private Location findSafeSpawnNear(Location anchor, int minRadius, int maxRadius) {
        if (anchor == null || anchor.getWorld() == null) return null;
        World world = anchor.getWorld();
        for (int attempt = 0; attempt < 24; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double dist = minRadius + random.nextDouble() * Math.max(1, maxRadius - minRadius);
            int x = anchor.getBlockX() + (int) Math.round(Math.cos(angle) * dist);
            int z = anchor.getBlockZ() + (int) Math.round(Math.sin(angle) * dist);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if (y <= world.getMinHeight() + 1 || y >= world.getMaxHeight() - 3) continue;
            Block ground = world.getBlockAt(x, y, z);
            if (!ground.getType().isSolid() || ground.isLiquid()) continue;
            Block feet = world.getBlockAt(x, y + 1, z);
            Block head = world.getBlockAt(x, y + 2, z);
            if ((feet.getType() == Material.AIR || feet.getType() == Material.SNOW) && head.getType() == Material.AIR) {
                return new Location(world, x + 0.5, y + 1.0, z + 0.5);
            }
        }
        return null;
    }

    private void launchFestiveFirework(Location loc, Color primary, Color fade) {
        if (loc.getWorld() == null) return;
        Firework fw = (Firework) loc.getWorld().spawnEntity(loc, EntityType.FIREWORK_ROCKET);
        FireworkMeta meta = fw.getFireworkMeta();
        meta.addEffect(FireworkEffect.builder()
                .with(FireworkEffect.Type.STAR)
                .withColor(primary, Color.WHITE)
                .withFade(fade)
                .trail(true)
                .flicker(true)
                .build());
        meta.setPower(0);
        fw.setFireworkMeta(meta);
    }

    public boolean isDedMoroz(Entity entity) {
        return entity instanceof WanderingTrader
                && entity.getPersistentDataContainer().has(dedMorozKey, PersistentDataType.BYTE);
    }

    // ==================== Interaction & GUI («Мешок Деда Мороза») ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!isDedMoroz(event.getRightClicked())) return;
        event.setCancelled(true);

        Player player = event.getPlayer();
        WanderingTrader santa = (WanderingTrader) event.getRightClicked();
        long now = System.currentTimeMillis();

        // Allow making peace with a cookie if on the naughty list
        long until = naughtyUntil.getOrDefault(player.getUniqueId(), 0L);
        if (isOnNaughtyList(now, until)) {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand != null && hand.getType() == Material.COOKIE) {
                if (player.getGameMode() != GameMode.CREATIVE) {
                    hand.setAmount(hand.getAmount() - 1);
                }
                naughtyUntil.remove(player.getUniqueId());
                santa.getWorld().spawnParticle(Particle.HEART, santa.getLocation().add(0.0, 2.0, 0.0), 6, 0.3, 0.2, 0.3, 0.0);
                playSantaVoice(santa, false, 1.15f);
                player.sendMessage("§b❄ §c§lДед Мороз: §f«Ох, вкусное печенье! Ладно, прощаю тебя, больше не балуйся!»");
            } else {
                long leftSec = Math.max(1L, (until - now) / 1000L);
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.7f);
                player.sendMessage("§b❄ §c§lДед Мороз: §f«Ай-яй-яй, ты в §cСписке непослушных§f ещё §e"
                        + leftSec + " сек§f! Принеси §6Печеньку§f, чтобы помириться!»");
                return;
            }
        }

        playSantaVoiceThrottled(santa, false, 1.05f, 4_000L);
        openDedMorozMenu(player, santa);
    }

    private void openDedMorozMenu(Player player, WanderingTrader santa) {
        ActiveSanta data = activeSantas.get(santa.getUniqueId());
        Inventory inv = Bukkit.createInventory(new DedMorozMenuHolder(santa.getUniqueId()), 36, "§c§l❄ Мешок Деда Мороза ❄");

        ItemStack border = makeIcon(Material.LIGHT_BLUE_STAINED_GLASS_PANE, "§b❄", List.of());
        for (int i = 0; i < 36; i++) {
            inv.setItem(i, border);
        }

        boolean alreadyGifted = data != null && data.giftedPlayers().contains(player.getUniqueId());
        boolean hasTree = plugin.getNewYearModule() != null && plugin.getNewYearModule().hasRegisteredTree(player.getUniqueId());
        boolean hasTreat = hasCookieAndMilk(player);

        List<String> giftLore = new ArrayList<>();
        if (alreadyGifted) {
            giftLore.add("§a✔ Ты уже получил подарок в этот визит!");
            giftLore.add("§7Заглядывай в следующий прилёт Деда Мороза.");
        } else {
            giftLore.add("§fНажми, чтобы получить §eНовогодний подарок§f!");
            giftLore.add(hasTree ? "§a✔ Своя ёлка (/ny) — повышенный шанс редкости!" : "§7Совет: поставь ёлку (/ny) для лучшего лута.");
            if (hasTreat) {
                giftLore.add("§6✦ У тебя есть Печенька и Молоко — Дед Мороз");
                giftLore.add("§6  угостится и даст Редкий/Легендарный подарок!");
            }
        }
        inv.setItem(SLOT_GIFT, makeIcon(alreadyGifted ? Material.MINECART : Material.CHEST,
                alreadyGifted ? "§7Подарок уже получен" : "§6§l🎁 Получить Новогодний Подарок", giftLore));

        boolean alreadyBlessed = data != null && data.blessedPlayers().contains(player.getUniqueId());
        inv.setItem(SLOT_WISH, makeIcon(Material.NETHER_STAR,
                "§e§l✦ Поздравление Деда Мороза",
                List.of(
                        "§7Тёплые слова и праздничный бафф:",
                        "§a• Удача I на 5 минут",
                        "§b• Полное согревание и фейерверк",
                        alreadyBlessed ? "§8(уже получено в этот визит)" : "§eНажми, чтобы получить!"
                )));

        long leftMin = data == null ? 0L : Math.max(1L, (data.expiresAtMillis() - System.currentTimeMillis()) / 60_000L);
        inv.setItem(SLOT_INFO, makeIcon(Material.SNOWBALL,
                "§b§l❄ О визите Деда Мороза",
                List.of(
                        "§7Осталось до отлёта: §e~" + leftMin + " мин",
                        "§7Лавка ниже принимает §aИзумруды§7.",
                        "§c⚠ Не бей Деда Мороза — заморозит",
                        "§c  и призовёт толпу злых снеговиков!"
                )));

        // Festive Shop Row (slots 19..25)
        inv.setItem(SLOT_TRADE_MANDARIN, makeShopIcon(Material.APPLE, "§6§lНовогодний мандарин §7×4", 2,
                "§7Согревает, Скорость I и Регенерация I"));
        inv.setItem(SLOT_TRADE_SPARKLER, makeShopIcon(Material.BLAZE_ROD, "§e§lБенгальский огонь", 4,
                "§7Искры на 5 сек, согревает друзей и даёт Сопротивление I"));
        inv.setItem(SLOT_TRADE_CIDER, makeShopIcon(Material.HONEY_BOTTLE, "§e§lНовогодний сбитень §7×2", 5,
                "§7Согревание, Прыгучесть I, Ускорение II и Ночное зрение"));
        inv.setItem(SLOT_TRADE_GIFT, makeShopIcon(Material.CHEST, "§c§lНовогодний подарок", 10,
                "§7Случайный праздничный подарок (Обычный / Редкий)"));
        inv.setItem(SLOT_TRADE_LANTERN, makeShopIcon(Material.LANTERN, "§6§lТёплый фонарь", 12,
                "§7Согревает в руках и защищает от лютой стужи"));
        inv.setItem(SLOT_TRADE_HAT, makeShopIcon(Material.LEATHER_HELMET, "§c§lНовогодний колпак", 16,
                "§7Полностью согревает в мороз + Удача I и снежинки"));
        inv.setItem(SLOT_TRADE_COAT, makeShopIcon(Material.LEATHER_CHESTPLATE, "§c§lТёплый тулуп", 18,
                "§7Надёжная зимняя одежда против обморожения"));

        player.openInventory(inv);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof DedMorozMenuHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getInventory().getSize()) return;

        Entity entity = Bukkit.getEntity(holder.santaEntityId);
        if (!(entity instanceof WanderingTrader santa) || !santa.isValid() || santa.isDead()) {
            player.closeInventory();
            player.sendMessage("§b❄ §7Дед Мороз уже улетел на санях!");
            return;
        }

        ActiveSanta data = activeSantas.get(santa.getUniqueId());
        if (slot == SLOT_GIFT) {
            handleFreeGift(player, santa, data);
            openDedMorozMenu(player, santa);
            return;
        }
        if (slot == SLOT_WISH) {
            handleGreetingBuff(player, santa, data);
            openDedMorozMenu(player, santa);
            return;
        }

        int price = computeTradeSlotPrice(slot);
        if (price > 0) {
            handleShopPurchase(player, santa, slot, price);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMenuDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof DedMorozMenuHolder) {
            event.setCancelled(true);
        }
    }

    private void handleFreeGift(Player player, WanderingTrader santa, ActiveSanta data) {
        if (data == null) return;
        if (data.giftedPlayers().contains(player.getUniqueId())) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.75f);
            player.sendMessage("§b❄ §c§lДед Мороз: §f«Ты уже получил подарок в этот визит, дружок!»");
            return;
        }
        NewYearModule ny = plugin.getNewYearModule();
        if (ny == null) return;

        boolean hasTree = ny.hasRegisteredTree(player.getUniqueId());
        boolean offeredTreat = consumeCookieAndMilk(player);
        NewYearModule.GiftRarity rarity = rollVisitGiftRarity(hasTree, offeredTreat, random.nextDouble());
        ItemStack gift = ny.createGiftBoxItem(rarity);
        giveOrDrop(player, gift);
        data.giftedPlayers().add(player.getUniqueId());

        launchFestiveFirework(santa.getLocation().add(0.0, 1.5, 0.0), rarity.primaryColor, rarity.fadeColor);
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.2f);
        playSantaVoice(santa, true, 1.2f);
        if (offeredTreat) {
            player.sendMessage("§b❄ §c§lДед Мороз: §f«Ммм, печенька с молоком! Держи особый подарок: " + rarity.title + "§f!»");
        } else {
            player.sendMessage("§b❄ §c§lДед Мороз: §f«С Новым годом! Держи от меня подарок: " + rarity.title + "§f!»");
        }
    }

    private void handleGreetingBuff(Player player, WanderingTrader santa, ActiveSanta data) {
        String quote = GREETINGS[random.nextInt(GREETINGS.length)];
        player.sendMessage("§b❄ §c§lДед Мороз: §f" + quote);
        if (data != null && data.blessedPlayers().add(player.getUniqueId())) {
            player.setFreezeTicks(0);
            player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 20 * 60 * 5, 0, true, true));
            launchFestiveFirework(player.getLocation().add(0.0, 1.2, 0.0), Color.YELLOW, Color.RED);
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.3f);
            playSantaVoice(santa, true, 1.2f);
            player.sendMessage("§a✦ Получено «Новогоднее настроение»: §eУдача I (5 мин) §aи полное согревание!");
        } else {
            playSantaVoiceThrottled(santa, true, 1.1f, 3_500L);
        }
    }

    private void handleShopPurchase(Player player, WanderingTrader santa, int slot, int price) {
        if (!hasEmeralds(player, price)) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.75f);
            player.sendMessage("§cНужно §a" + price + " Изумруд(ов)§c для обмена у Деда Мороза.");
            return;
        }
        ItemStack reward = createShopReward(slot);
        if (reward == null) {
            player.sendMessage("§cЭтот предмет временно недоступен.");
            return;
        }
        if (!removeEmeralds(player, price)) {
            player.sendMessage("§cНе удалось списать Изумруды.");
            return;
        }
        giveOrDrop(player, reward);
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.25f);
        playSantaVoiceThrottled(santa, false, 1.05f, 3_000L);
        santa.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, santa.getLocation().add(0.0, 1.6, 0.0), 6, 0.4, 0.3, 0.4, 0.0);
        player.sendMessage("§b❄ §aОбмен успешен! §7(-" + price + " изумр.)");
    }

    private ItemStack createShopReward(int slot) {
        NewYearModule ny = plugin.getNewYearModule();
        return switch (slot) {
            case SLOT_TRADE_MANDARIN -> ny != null ? ny.createMandarin(4) : null;
            case SLOT_TRADE_SPARKLER -> ny != null ? ny.createSparkler() : null;
            case SLOT_TRADE_CIDER -> ny != null ? ny.createChampagneCider(2) : null;
            case SLOT_TRADE_GIFT -> ny != null
                    ? ny.createGiftBoxItem(random.nextDouble() < 0.30 ? NewYearModule.GiftRarity.RARE : NewYearModule.GiftRarity.COMMON)
                    : null;
            case SLOT_TRADE_LANTERN -> plugin.getClimateArmorModule() != null ? plugin.getClimateArmorModule().createWarmLantern() : null;
            case SLOT_TRADE_HAT -> ny != null ? ny.createSantaHat() : null;
            case SLOT_TRADE_COAT -> plugin.getNpcAiModule() != null ? plugin.getNpcAiModule().createTravelerCoat() : null;
            default -> null;
        };
    }

    // ==================== Self-Defense (Frost Retaliation + Angry Snowmen) ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!isDedMoroz(event.getEntity())) return;
        // Protect Ded Moroz from environmental accidents (fire, lava, suffocation, fall, freeze)
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause == EntityDamageEvent.DamageCause.FREEZE
                || cause == EntityDamageEvent.DamageCause.FALL
                || cause == EntityDamageEvent.DamageCause.SUFFOCATION
                || cause == EntityDamageEvent.DamageCause.DROWNING) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (!isDedMoroz(event.getEntity())) return;
        WanderingTrader santa = (WanderingTrader) event.getEntity();

        // Cancel stray snowman snowballs hitting Santa
        if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Snowman) {
            event.setCancelled(true);
            return;
        }

        Player attacker = resolveAttackingPlayer(event.getDamager());
        if (attacker == null) return;

        if (!canTriggerSelfDefense(isEnabled(), attacker.getGameMode())) {
            return;
        }

        // Santa is sturdy: cap single-hit damage so trolls can't one-shot him
        event.setDamage(Math.min(event.getDamage(), 4.0));

        long now = System.currentTimeMillis();
        int naughtySec = plugin.getConfig().getInt("ded-moroz.naughty-duration-seconds", 300);
        naughtyUntil.put(attacker.getUniqueId(), computeNaughtyUntilMillis(now, naughtySec));

        // 1. Frost retaliation (freeze + slow + knockback)
        long lastFrost = lastFrostRetaliation.getOrDefault(attacker.getUniqueId(), 0L);
        if (canTriggerCooldown(now, lastFrost, 4_000L)) {
            lastFrostRetaliation.put(attacker.getUniqueId(), now);
            triggerFrostRetaliation(santa, attacker);
        }

        // 2. Rally existing snowmen nearby + summon bodyguard snowmen
        rallyNearbySnowmen(santa, attacker);

        long lastSummon = lastGuardSummon.getOrDefault(santa.getUniqueId(), 0L);
        if (canTriggerCooldown(now, lastSummon, 15_000L)) {
            lastGuardSummon.put(santa.getUniqueId(), now);
            summonSnowmanGuards(santa, attacker);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        if (isDedMoroz(event.getEntity())) {
            event.getDrops().clear();
            event.setDroppedExp(0);
            ActiveSanta removed = activeSantas.remove(event.getEntity().getUniqueId());
            nextAmbientVoiceAt.remove(event.getEntity().getUniqueId());
            lastInteractVoiceAt.remove(event.getEntity().getUniqueId());
            if (removed != null) {
                removeVisualEntity(removed.visualEntityId());
            }
        } else if (event.getEntity().getPersistentDataContainer().has(guardKey, PersistentDataType.BYTE)) {
            activeGuards.remove(event.getEntity().getUniqueId());
        }
    }

    private void triggerFrostRetaliation(WanderingTrader santa, Player attacker) {
        attacker.setFreezeTicks(Math.max(attacker.getFreezeTicks(), 240));
        attacker.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20 * 5, 1, true, true));
        attacker.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 30, 0, true, false));

        Vector push = attacker.getLocation().toVector().subtract(santa.getLocation().toVector());
        if (push.lengthSquared() < 0.01) {
            push = new Vector(0.0, 0.35, 0.5);
        } else {
            push.normalize().multiply(0.85).setY(0.35);
        }
        attacker.setVelocity(push);

        World world = santa.getWorld();
        world.spawnParticle(Particle.SNOWFLAKE, attacker.getLocation().add(0.0, 1.0, 0.0), 32, 0.7, 0.8, 0.7, 0.08);
        world.playSound(attacker.getLocation(), Sound.ENTITY_PLAYER_HURT_FREEZE, 1.2f, 0.9f);
        world.playSound(santa.getLocation(), Sound.BLOCK_GLASS_BREAK, 1.0f, 1.4f);

        attacker.sendMessage("§b❄ §c§lДед Мороз: §f«Ах ты непослушный! Познай-ка силу зимней стужи — снеговики, в атаку!»");
    }

    private void rallyNearbySnowmen(WanderingTrader santa, Player attacker) {
        for (Entity nearby : santa.getNearbyEntities(32.0, 32.0, 32.0)) {
            if (!(nearby instanceof Snowman snowman) || !snowman.isValid() || snowman.isDead()) continue;
            snowman.setTarget(attacker);
            snowman.getPathfinder().moveTo(attacker, 1.35);
            snowman.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, snowman.getLocation().add(0.0, 1.9, 0.0), 3, 0.25, 0.2, 0.25, 0.0);
        }
    }

    private void summonSnowmanGuards(WanderingTrader santa, Player attacker) {
        int activeForSanta = 0;
        for (GuardSnowman g : activeGuards.values()) {
            if (santa.getUniqueId().equals(g.santaId())) {
                Entity e = Bukkit.getEntity(g.entityId());
                if (e instanceof Snowman s && s.isValid() && !s.isDead()) {
                    activeForSanta++;
                }
            }
        }

        int maxGuards = plugin.getConfig().getInt("ded-moroz.max-snowman-guards", 8);
        int batch = plugin.getConfig().getInt("ded-moroz.guard-spawn-count", 4);
        int toSpawn = computeGuardSpawnCount(activeForSanta, maxGuards, batch);
        if (toSpawn <= 0) return;

        long expiresAt = System.currentTimeMillis() + 60_000L;
        World world = santa.getWorld();
        Location base = santa.getLocation();

        for (int i = 0; i < toSpawn; i++) {
            double angle = (Math.PI * 2.0 * i) / toSpawn + random.nextDouble() * 0.4;
            Location spawnLoc = base.clone().add(Math.cos(angle) * 2.4, 0.2, Math.sin(angle) * 2.4);
            Snowman guard = (Snowman) world.spawnEntity(spawnLoc, EntityType.SNOW_GOLEM);
            guard.setCustomName("§b❄ Снеговик Деда Мороза");
            guard.setCustomNameVisible(false);
            guard.getPersistentDataContainer().set(guardKey, PersistentDataType.BYTE, (byte) 1);
            guard.setTarget(attacker);
            guard.getPathfinder().moveTo(attacker, 1.35);

            world.spawnParticle(Particle.SNOWFLAKE, spawnLoc.clone().add(0.0, 1.0, 0.0), 16, 0.4, 0.6, 0.4, 0.05);
            world.spawnParticle(Particle.ANGRY_VILLAGER, spawnLoc.clone().add(0.0, 1.9, 0.0), 4, 0.25, 0.2, 0.25, 0.0);
            activeGuards.put(guard.getUniqueId(), new GuardSnowman(guard.getUniqueId(), santa.getUniqueId(), expiresAt));
        }
        world.playSound(base, Sound.ENTITY_SNOW_GOLEM_HURT, 1.2f, 0.7f);
    }

    // ==================== Commands (/dedmoroz, /santa) ====================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = normalizeSubcommand(args.length > 0 ? args[0] : "status");
        switch (sub) {
            case "spawn" -> {
                if (!sender.hasPermission("kolbidjon.admin")) {
                    sender.sendMessage("§cНет прав (нужен OP / kolbidjon.admin).");
                    return true;
                }
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("§cКоманда только для игрока.");
                    return true;
                }
                Location spawnLoc = findSafeSpawnNear(player.getLocation(), 2, 4);
                if (spawnLoc == null) {
                    spawnLoc = player.getLocation().clone().add(1.5, 0.0, 1.5);
                }
                spawnDedMoroz(spawnLoc, player.getName(), false);
                return true;
            }
            case "dismiss" -> {
                if (!sender.hasPermission("kolbidjon.admin")) {
                    sender.sendMessage("§cНет прав (нужен OP / kolbidjon.admin).");
                    return true;
                }
                int removed = dismissAll(true);
                sender.sendMessage("§b❄ §fПроводили Дедов Морозов: §e" + removed);
                return true;
            }
            case "reload" -> {
                if (!sender.hasPermission("kolbidjon.admin")) {
                    sender.sendMessage("§cНет прав (нужен OP / kolbidjon.admin).");
                    return true;
                }
                plugin.reloadConfig();
                reloadSettings();
                sender.sendMessage("§b❄ §aНастройки Деда Мороза перезагружены.");
                return true;
            }
            default -> {
                if (activeSantas.isEmpty()) {
                    long leftMin = Math.max(1L, (nextAutoVisitAtMillis - System.currentTimeMillis()) / 60_000L);
                    sender.sendMessage("§b❄ §c§l[Дед Мороз] §fСейчас Дед Мороз в пути на санях. Ожидается примерно через §e~" + leftMin + " мин§f.");
                } else {
                    for (ActiveSanta data : activeSantas.values()) {
                        Entity e = Bukkit.getEntity(data.entityId());
                        if (e != null && e.isValid()) {
                            Location l = e.getLocation();
                            long leftMin = Math.max(1L, (data.expiresAtMillis() - System.currentTimeMillis()) / 60_000L);
                            sender.sendMessage("§b❄ §c§l[Дед Мороз] §fСейчас в гостях у §e" + data.hostName()
                                    + " §7(X: " + l.getBlockX() + ", Y: " + l.getBlockY() + ", Z: " + l.getBlockZ()
                                    + ")§f — осталось §e~" + leftMin + " мин§f!");
                        }
                    }
                }
                if (sender.hasPermission("kolbidjon.admin")) {
                    sender.sendMessage("§7Админ-команды: §f/dedmoroz spawn | dismiss | reload");
                }
                return true;
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String p = args[0].toLowerCase(Locale.ROOT);
            List<String> opts = sender.hasPermission("kolbidjon.admin")
                    ? List.of("status", "spawn", "dismiss", "reload")
                    : List.of("status");
            return opts.stream().filter(s -> s.startsWith(p)).toList();
        }
        return List.of();
    }

    // ==================== Inventory & Item Helpers ====================

    private Player resolveAttackingPlayer(Entity damager) {
        if (damager instanceof Player player) return player;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player shooter) {
            return shooter;
        }
        return null;
    }

    private ItemStack makeIcon(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack makeShopIcon(Material mat, String name, int price, String desc) {
        return makeIcon(mat, name, List.of(desc, "", "§aЦена: §e" + price + " Изумруд(ов)", "§eНажми, чтобы обменять!"));
    }

    private boolean hasCookieAndMilk(Player player) {
        return player.getInventory().contains(Material.COOKIE, 1)
                && player.getInventory().contains(Material.MILK_BUCKET, 1);
    }

    private boolean consumeCookieAndMilk(Player player) {
        if (!hasCookieAndMilk(player)) return false;
        // Consume 1 cookie
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st != null && st.getType() == Material.COOKIE) {
                if (st.getAmount() > 1) st.setAmount(st.getAmount() - 1);
                else player.getInventory().setItem(i, null);
                break;
            }
        }
        // Replace 1 milk bucket with empty bucket
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st != null && st.getType() == Material.MILK_BUCKET) {
                player.getInventory().setItem(i, new ItemStack(Material.BUCKET));
                break;
            }
        }
        return true;
    }

    private boolean hasEmeralds(Player player, int needed) {
        int total = 0;
        for (ItemStack st : player.getInventory().getContents()) {
            if (st != null && st.getType() == Material.EMERALD) {
                total += st.getAmount();
                if (total >= needed) return true;
            }
        }
        return false;
    }

    private boolean removeEmeralds(Player player, int needed) {
        if (!hasEmeralds(player, needed)) return false;
        int left = needed;
        for (int i = 0; i < player.getInventory().getSize() && left > 0; i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st == null || st.getType() != Material.EMERALD) continue;
            int take = Math.min(left, st.getAmount());
            if (st.getAmount() > take) {
                st.setAmount(st.getAmount() - take);
            } else {
                player.getInventory().setItem(i, null);
            }
            left -= take;
        }
        return left == 0;
    }

    private void giveOrDrop(Player player, ItemStack item) {
        if (item == null) return;
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(item);
        for (ItemStack leftover : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
    }
}
