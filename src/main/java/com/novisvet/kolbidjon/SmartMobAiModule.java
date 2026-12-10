package com.novisvet.kolbidjon;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Spider;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Lightweight, toggleable Smart Mob AI for Paper 26.2 (zero NMS, zero door breaking, no creeper buffs).
 * Can be toggled instantly via /kolbidjon mobai on|off or config.yml (smart-mobs.enabled).
 */
public class SmartMobAiModule implements Listener {

    private final KolbidjonPlugin plugin;
    private final NamespacedKey eliteKey;
    private final Random random = new Random();

    private final Map<UUID, Long> actionCooldown = new HashMap<>();
    private final Set<Location> temporaryWebs = new HashSet<>();
    private BukkitTask aiTask;

    public SmartMobAiModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        this.eliteKey = new NamespacedKey(plugin, "smart_elite_mob");
    }

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("smart-mobs.enabled", true);
    }

    public void setEnabled(boolean enabled) {
        plugin.getConfig().set("smart-mobs.enabled", enabled);
        plugin.saveConfig();
        if (!enabled) {
            clearTemporaryWebs();
        }
    }

    public void startTasks() {
        stopTasks();
        aiTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (!isEnabled()) return;
                long now = System.currentTimeMillis();
                for (Player player : plugin.getServer().getOnlinePlayers()) {
                    if (player.isDead() || player.getGameMode().name().equals("CREATIVE")
                            || player.getGameMode().name().equals("SPECTATOR")) {
                        continue;
                    }
                    for (Entity nearby : player.getNearbyEntities(12, 6, 12)) {
                        if (!(nearby instanceof Monster mob) || mob.isDead()) continue;
                        if (mob.getType() == EntityType.CREEPER) continue; // Never buff creepers
                        if (!player.equals(mob.getTarget())) continue;

                        if (mob instanceof Zombie && plugin.getConfig().getBoolean("smart-mobs.zombie-leap", true)) {
                            tryZombieLeap(mob, player, now);
                        } else if (mob instanceof Skeleton && plugin.getConfig().getBoolean("smart-mobs.skeleton-backstep", true)) {
                            trySkeletonBackstep(mob, player, now);
                        } else if (mob instanceof Spider && plugin.getConfig().getBoolean("smart-mobs.spider-temp-web", true)) {
                            trySpiderTempWeb(mob, player, now);
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, 40L, 25L);
    }

    public void stopTasks() {
        if (aiTask != null) {
            aiTask.cancel();
            aiTask = null;
        }
        clearTemporaryWebs();
    }

    private void clearTemporaryWebs() {
        for (Location loc : temporaryWebs) {
            if (loc.getWorld() != null && loc.getBlock().getType() == Material.COBWEB) {
                loc.getBlock().setType(Material.AIR, false);
            }
        }
        temporaryWebs.clear();
    }

    private boolean isOnCooldown(UUID id, long now, long cdMs) {
        long last = actionCooldown.getOrDefault(id, 0L);
        if (now - last < cdMs) return true;
        actionCooldown.put(id, now);
        return false;
    }

    private void tryZombieLeap(Monster zombie, Player target, long now) {
        double distSq = zombie.getLocation().distanceSquared(target.getLocation());
        if (distSq < 16.0 || distSq > 81.0) return; // 4..9 blocks
        if (!zombie.isOnGround()) return;
        if (isOnCooldown(zombie.getUniqueId(), now, 8_000L)) return;

        Vector dir = target.getLocation().toVector().subtract(zombie.getLocation().toVector());
        dir.setY(0);
        if (dir.lengthSquared() < 0.01) return;
        dir.normalize().multiply(0.68).setY(0.32);
        zombie.setVelocity(dir);
        zombie.getWorld().spawnParticle(Particle.CLOUD, zombie.getLocation().add(0, 0.3, 0), 8, 0.3, 0.1, 0.3, 0.04);
        zombie.getWorld().playSound(zombie.getLocation(), Sound.ENTITY_ZOMBIE_AMBIENT, 0.7f, 1.3f);
    }

    private void trySkeletonBackstep(Monster skeleton, Player target, long now) {
        double distSq = skeleton.getLocation().distanceSquared(target.getLocation());
        if (distSq > 12.25) return; // within 3.5 blocks
        if (!skeleton.isOnGround()) return;
        if (isOnCooldown(skeleton.getUniqueId(), now, 6_000L)) return;

        Vector away = skeleton.getLocation().toVector().subtract(target.getLocation().toVector());
        away.setY(0);
        if (away.lengthSquared() < 0.01) return;
        away.normalize().multiply(0.62).setY(0.30);
        skeleton.setVelocity(away);
        skeleton.getWorld().spawnParticle(Particle.CLOUD, skeleton.getLocation().add(0, 0.2, 0), 7, 0.25, 0.1, 0.25, 0.03);
        skeleton.getWorld().playSound(skeleton.getLocation(), Sound.ENTITY_SKELETON_STEP, 0.8f, 1.25f);
    }

    private void trySpiderTempWeb(Monster spider, Player target, long now) {
        double distSq = spider.getLocation().distanceSquared(target.getLocation());
        if (distSq > 36.0) return; // within 6 blocks
        if (isOnCooldown(spider.getUniqueId(), now, 10_000L)) return;
        if (random.nextInt(100) >= 22) return;

        Block feet = target.getLocation().getBlock();
        if (feet.getType() != Material.AIR) return;
        if (plugin.getSultanateModule() != null && plugin.getSultanateModule().findCityAtChunk(feet.getChunk()) != null) {
            return;
        }

        Location webLoc = feet.getLocation();
        feet.setType(Material.COBWEB, false);
        temporaryWebs.add(webLoc);
        spider.getWorld().playSound(webLoc, Sound.ENTITY_SPIDER_AMBIENT, 0.8f, 1.4f);

        new BukkitRunnable() {
            @Override
            public void run() {
                temporaryWebs.remove(webLoc);
                if (webLoc.getWorld() != null && webLoc.getBlock().getType() == Material.COBWEB) {
                    webLoc.getBlock().setType(Material.AIR, false);
                }
            }
        }.runTaskLater(plugin, 80L); // 4 seconds
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onZombiePackCall(EntityDamageByEntityEvent event) {
        if (!isEnabled()) return;
        if (!plugin.getConfig().getBoolean("smart-mobs.zombie-pack-call", true)) return;
        if (!(event.getEntity() instanceof Zombie zombie)) return;
        if (!(event.getDamager() instanceof Player attacker)) return;

        long now = System.currentTimeMillis();
        if (isOnCooldown(zombie.getUniqueId(), now, 7_000L)) return;

        boolean called = false;
        for (Entity nearby : zombie.getNearbyEntities(14, 6, 14)) {
            if (nearby instanceof Zombie ally && !ally.isDead() && ally.getTarget() == null) {
                ally.setTarget(attacker);
                called = true;
            }
        }
        if (called) {
            zombie.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, zombie.getLocation().add(0, 1.8, 0), 5, 0.3, 0.2, 0.3, 0.02);
            zombie.getWorld().playSound(zombie.getLocation(), Sound.ENTITY_ZOMBIE_AMBIENT, 0.85f, 0.7f);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onSkeletonShoot(EntityShootBowEvent event) {
        if (!isEnabled()) return;
        if (!plugin.getConfig().getBoolean("smart-mobs.skeleton-slow-arrow", true)) return;
        if (!(event.getEntity() instanceof Skeleton skeleton)) return;
        if (!(event.getProjectile() instanceof Arrow arrow)) return;
        if (random.nextInt(100) >= 25) return;

        arrow.addCustomEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20 * 3, 0), true);
        skeleton.getWorld().spawnParticle(Particle.SNOWFLAKE, skeleton.getEyeLocation(), 6, 0.2, 0.2, 0.2, 0.03);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onNightEliteSpawn(CreatureSpawnEvent event) {
        if (!isEnabled()) return;
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL) return;
        LivingEntity entity = event.getEntity();
        if (!isEligibleForElite(entity.getType())) return;

        World w = entity.getWorld();
        if (w.getEnvironment() == World.Environment.NORMAL) {
            long time = w.getTime();
            if (time < 13000L || time > 23000L) return; // Night only on surface
        }

        double chance = plugin.getConfig().getDouble("smart-mobs.elite-spawn-chance", 0.05);
        boolean bloodMoon = plugin.getBloodMoonModule() != null && plugin.getBloodMoonModule().isActive();
        if (bloodMoon) {
            chance = BloodMoonModule.eliteChanceDuringBloodMoon(chance);
        }
        if (chance <= 0.0 || random.nextDouble() >= chance) return;

        entity.getPersistentDataContainer().set(eliteKey, PersistentDataType.BYTE, (byte) 1);
        entity.setCustomName(eliteDisplayName(entity.getType()));
        entity.setCustomNameVisible(true);

        AttributeInstance maxHp = entity.getAttribute(Attribute.MAX_HEALTH);
        if (maxHp != null) {
            double boosted = Math.round(maxHp.getBaseValue() * 1.35);
            maxHp.setBaseValue(boosted);
            entity.setHealth(boosted);
        }

        EntityEquipment eq = entity.getEquipment();
        if (eq != null && (entity instanceof Zombie || entity instanceof Skeleton)) {
            if (eq.getHelmet() == null || eq.getHelmet().getType() == Material.AIR) {
                eq.setHelmet(new ItemStack(Material.IRON_HELMET));
                eq.setHelmetDropChance(0.08f);
            }
            if (eq.getChestplate() == null || eq.getChestplate().getType() == Material.AIR) {
                eq.setChestplate(new ItemStack(Material.CHAINMAIL_CHESTPLATE));
                eq.setChestplateDropChance(0.08f);
            }
        }
        w.spawnParticle(Particle.ENCHANT, entity.getLocation().add(0, 1, 0), 12, 0.4, 0.6, 0.4, 0.05);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onEliteDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!entity.getPersistentDataContainer().has(eliteKey, PersistentDataType.BYTE)) return;
        actionCooldown.remove(entity.getUniqueId());

        boolean bloodMoon = plugin.getBloodMoonModule() != null && plugin.getBloodMoonModule().isActive();
        int emeralds = (2 + random.nextInt(4)) + (bloodMoon ? 2 : 0);
        event.getDrops().add(new ItemStack(Material.EMERALD, emeralds));
        if (random.nextInt(100) < (bloodMoon ? 35 : 20)) {
            event.getDrops().add(new ItemStack(bloodMoon && random.nextBoolean() ? Material.DIAMOND : Material.GOLDEN_APPLE, 1));
        }
        event.setDroppedExp(event.getDroppedExp() + (bloodMoon ? 40 : 25));
        entity.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, entity.getLocation().add(0, 1.0, 0), 20, 0.5, 0.5, 0.5, 0.12);
        entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.35f);
    }

    public static boolean isEligibleForElite(EntityType type) {
        return type == EntityType.ZOMBIE
                || type == EntityType.HUSK
                || type == EntityType.DROWNED
                || type == EntityType.SKELETON
                || type == EntityType.STRAY
                || type == EntityType.SPIDER
                || type == EntityType.CAVE_SPIDER;
    }

    public static String eliteDisplayName(EntityType type) {
        return switch (type) {
            case ZOMBIE -> "§6⚔ Элитный Зомби";
            case HUSK -> "§6⚔ Элитный Кадавр";
            case DROWNED -> "§6⚔ Элитный Утопленник";
            case SKELETON -> "§6⚔ Элитный Скелет";
            case STRAY -> "§6⚔ Элитный Зимогор";
            case SPIDER -> "§6⚔ Элитный Паук";
            case CAVE_SPIDER -> "§6⚔ Элитный Пещерный Паук";
            default -> "§6⚔ Элитный Монстр";
        };
    }
}
