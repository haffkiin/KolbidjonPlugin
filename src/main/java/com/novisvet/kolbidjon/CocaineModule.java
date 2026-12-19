package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class CocaineModule implements Listener, CommandExecutor, TabCompleter {

    public static final String ITEM_ID = "cocaine";
    public static final String RECIPE_KEY_NAME = "recipe_cocaine";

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
    private NamespacedKey recipeKey;

    private boolean enabled = true;
    private long cooldownMs = 2_000L;
    private long stackWindowMs = 45_000L;
    private int overdriveAt = 2;
    private int overdoseAt = 3;
    private int comedownDelaySeconds = 22;

    public CocaineModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        reloadSettings();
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
        if (damage <= 0.0) {
            return currentHealth;
        }
        if (currentHealth <= 1.0) {
            return currentHealth;
        }
        return Math.max(1.0, currentHealth - damage);
    }

    public static boolean isValidGiveAmount(int amount) {
        return amount >= 1 && amount <= 64;
    }

    // --- Config & Lifecycle ---

    public void reloadSettings() {
        this.enabled = plugin.getConfig().getBoolean("cocaine.enabled", true);
        double cdSec = plugin.getConfig().getDouble("cocaine.cooldown-seconds", 2.0);
        this.cooldownMs = Math.max(0L, Math.round(cdSec * 1000.0));
        double winSec = plugin.getConfig().getDouble("cocaine.stack-window-seconds", 45.0);
        this.stackWindowMs = Math.max(5_000L, Math.round(winSec * 1000.0));
        this.overdriveAt = Math.max(2, plugin.getConfig().getInt("cocaine.overdrive-at", 2));
        this.overdoseAt = Math.max(this.overdriveAt + 1, plugin.getConfig().getInt("cocaine.overdose-at", 3));
        this.comedownDelaySeconds = Math.max(5, plugin.getConfig().getInt("cocaine.comedown-delay-seconds", 22));
    }

    public void registerRecipes() {
        recipeKey = new NamespacedKey(plugin, RECIPE_KEY_NAME);
        try {
            if (Bukkit.getRecipe(recipeKey) != null) {
                return;
            }
            ShapelessRecipe recipe = new ShapelessRecipe(recipeKey, createCocaine(2));
            recipe.addIngredient(Material.SUGAR);
            recipe.addIngredient(Material.SUGAR);
            recipe.addIngredient(Material.GLOWSTONE_DUST);
            recipe.addIngredient(Material.REDSTONE);
            Bukkit.addRecipe(recipe);
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to register cocaine recipe: " + e.getMessage());
        }
    }

    public void stopTasks() {
        for (DoseState state : states.values()) {
            cancelComedown(state);
        }
        states.clear();
    }

    private void cancelComedown(DoseState state) {
        if (state.comedownTask != null) {
            state.comedownTask.cancel();
            state.comedownTask = null;
        }
        state.comedownAtMs = 0L;
    }

    // --- Item Creation & Detection ---

    public ItemStack createCocaine(int amount) {
        int clamped = Math.max(1, Math.min(64, amount));
        ItemStack item = new ItemStack(Material.SUGAR, clamped);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§f§lКокаин");
            meta.setLore(List.of(
                    "§7Подозрительно чистый белый порошок",
                    "",
                    "§bПКМ §7— закинуться дорожкой:",
                    "§a• 1× Кайф: §fСкорость II, Спешка II, Прыгучесть",
                    "§e• 2× Турбо: §fСкорость III, Спешка III, Сила I, Свечение",
                    "§c• 3× Передоз: §fТошнота, Слепота, Сердцебиение",
                    "",
                    "§8После кайфа жди лёгкий отходняк (снимается молоком).",
                    "§8Команда: §f/cocaine"
            ));
            meta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, ITEM_ID);
            try {
                meta.setEnchantmentGlintOverride(true);
                meta.setRarity(ItemRarity.RARE);
            } catch (Throwable ignored) {
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean isCocaine(ItemStack item) {
        if (item == null || item.getType() != Material.SUGAR || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        String tag = meta.getPersistentDataContainer().get(plugin.getSpecialItemKey(), PersistentDataType.STRING);
        return ITEM_ID.equals(tag);
    }

    // --- Events ---

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (recipeKey != null) {
            event.getPlayer().discoverRecipe(recipeKey);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onPlayerUse(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.useItemInHand() == Event.Result.DENY) {
            return;
        }
        EquipmentSlot hand = event.getHand();
        if (hand != EquipmentSlot.HAND && hand != EquipmentSlot.OFF_HAND) {
            return;
        }
        ItemStack item = event.getItem();
        if (!isCocaine(item)) {
            return;
        }
        event.setCancelled(true);

        Player player = event.getPlayer();
        if (!enabled) {
            player.sendMessage("§7[Кокаин] §cСейчас отключён в конфиге.");
            return;
        }

        long now = System.currentTimeMillis();
        DoseState state = states.computeIfAbsent(player.getUniqueId(), id -> new DoseState());
        long remaining = remainingCooldownMs(state.lastDoseAtMs, now, cooldownMs);
        if (remaining > 0L) {
            double sec = remaining / 1000.0;
            player.sendActionBar(net.kyori.adventure.text.Component.text(
                    String.format(Locale.ROOT, "§cПодожди %.1f сек перед следующей дорожкой!", sec)));
            return;
        }

        // Consume one item from the exact hand used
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

        int stack = nextStackCount(state.stacks, state.lastDoseAtMs, now, stackWindowMs);
        state.stacks = stack;
        state.lastDoseAtMs = now;
        state.totalUses++;
        cancelComedown(state);

        DoseResult result = computeDose(stack, overdriveAt, overdoseAt, comedownDelaySeconds);
        applyDose(player, state, result);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        ItemStack[] matrix = event.getInventory().getMatrix();
        for (ItemStack stack : matrix) {
            if (isCocaine(stack)) {
                event.getInventory().setResult(null);
                return;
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
                    sender.sendMessage("§f[Кокаин] enabled=" + enabled + ", cooldown=" + (cooldownMs / 1000.0)
                            + "s, window=" + (stackWindowMs / 1000.0) + "s, overdrive=" + overdriveAt
                            + ", overdose=" + overdoseAt);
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
                p.sendMessage("§7• Всего употреблений за сессию: §f" + totalUses);
                if (comedownSec > 0L) {
                    p.sendMessage("§7• До отходняка: §e" + comedownSec + " сек");
                }
                p.sendMessage("§7• Рецепт: §f/cocaine recipe");
                return true;
            }
            case "recipe", "крафт", "рецепт" -> {
                sender.sendMessage("§f§l[Кокаин] §7Бесформенный крафт на верстаке (§a2× Кокаин§7):");
                sender.sendMessage("§f2× Сахар §7+ §e1× Светокаменная пыль §7+ §c1× Редстоун");
                return true;
            }
            case "give", "выдать" -> {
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
                    sender.sendMessage("§cУкажи онлайн-игрока: /cocaine give <кол-во> <ник>");
                    return true;
                }
                ItemStack stack = createCocaine(amount);
                Map<Integer, ItemStack> overflow = target.getInventory().addItem(stack);
                for (ItemStack left : overflow.values()) {
                    target.getWorld().dropItemNaturally(target.getLocation(), left);
                }
                sender.sendMessage("§a[Кокаин] §fВыдано §e" + amount + "× §fигроку §e" + target.getName() + "§f.");
                if (!sender.equals(target)) {
                    target.sendMessage("§f§l[Кокаин] §7Тебе выдали §e" + amount + "× §7белого порошка.");
                }
                return true;
            }
            case "reload", "перезагрузить" -> {
                if (!sender.hasPermission("kolbidjon.admin") && !sender.isOp()) {
                    sender.sendMessage("§cНет прав (нужен OP / kolbidjon.admin).");
                    return true;
                }
                plugin.reloadConfig();
                reloadSettings();
                sender.sendMessage("§a[Кокаин] §fНастройки перезагружены из config.yml.");
                return true;
            }
            default -> {
                sender.sendMessage("§f§l[Кокаин] §7Использование: §f/cocaine [status|recipe|give|reload]");
                return true;
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("status", "recipe"));
            if (sender.isOp() || sender.hasPermission("kolbidjon.admin")) {
                subs.add("give");
                subs.add("reload");
            }
            String prefix = args[0].toLowerCase(Locale.ROOT);
            subs.removeIf(s -> !s.startsWith(prefix));
            return subs;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("give")
                && (sender.isOp() || sender.hasPermission("kolbidjon.admin"))) {
            return List.of("1", "4", "8", "16", "32", "64");
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("give")
                && (sender.isOp() || sender.hasPermission("kolbidjon.admin"))) {
            List<String> names = new ArrayList<>();
            String prefix = args[2].toLowerCase(Locale.ROOT);
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    names.add(p.getName());
                }
            }
            return names;
        }
        return Collections.emptyList();
    }
}
