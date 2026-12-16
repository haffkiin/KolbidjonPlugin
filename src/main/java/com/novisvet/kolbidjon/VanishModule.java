package com.novisvet.kolbidjon;

import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.block.EnderChest;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockReceiveGameEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 100% стелс-ваниш без неуязвимости и без полёта:
 * скрывает игрока из мира, Tab-листа, списка серверов (Server List Ping), Tab-дополнения,
 * отключает агр мобов, подбор предметов, нажимные плиты, скалк-сенсоры, ачивки,
 * сообщения о смерти/входе/выходе, коллизии, блокировку сна и открывает сундуки бесшумно.
 */
public class VanishModule implements Listener {

    private final KolbidjonPlugin plugin;
    private final NamespacedKey vanishedKey;
    private final Set<UUID> vanishedPlayers = ConcurrentHashMap.newKeySet();
    private final Set<UUID> allowPickup = ConcurrentHashMap.newKeySet();
    private BukkitTask indicatorTask;

    private static class SilentChestHolder implements InventoryHolder {
        @Override public Inventory getInventory() { return null; }
    }

    public VanishModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        this.vanishedKey = new NamespacedKey(plugin, "vanished_stealth");
    }

    // ==================== Pure testable helpers ====================

    public static int computeVisibleOnlineCount(int totalOnline, int vanishedCount) {
        return Math.max(0, totalOnline - Math.max(0, vanishedCount));
    }

    public static boolean canViewerSeeVanished(boolean isOp, boolean hasSeePermission) {
        return isOp || hasSeePermission;
    }

    public static String formatFakeQuit(String playerName) {
        return "§e" + playerName + " left the game";
    }

    public static String formatFakeJoin(String playerName) {
        return "§e" + playerName + " joined the game";
    }

    public static boolean isSilentFlag(String[] args) {
        if (args == null) return false;
        for (String a : args) {
            if (a == null) continue;
            String n = a.trim().toLowerCase(Locale.ROOT);
            if (n.equals("silent") || n.equals("-s") || n.equals("тихо") || n.equals("s")) {
                return true;
            }
        }
        return false;
    }

    public static boolean shouldHideFromList(UUID id, Set<UUID> vanished) {
        return id != null && vanished != null && vanished.contains(id);
    }

    // ==================== Lifecycle ====================

    public void startTasks() {
        stopTasks();
        // Восстанавливаем ваниш для игроков, которые уже онлайн (напр. после reload)
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (isMarkedVanishedInPdc(p)) {
                applyVanishState(p, false);
            }
        }
        indicatorTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID id : vanishedPlayers) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && p.isOnline()) {
                    ActionBarManager.send(p, ActionBarManager.PRIORITY_AMBIENT, 2500L, "§8[§b✦ ВАНИШ §8| §7Невидим везде§8]");
                }
            }
        }, 40L, 40L);
    }

    public void stopTasks() {
        if (indicatorTask != null) {
            indicatorTask.cancel();
            indicatorTask = null;
        }
    }

    public boolean isVanished(UUID id) {
        return id != null && vanishedPlayers.contains(id);
    }

    public boolean isVanished(Player p) {
        return p != null && vanishedPlayers.contains(p.getUniqueId());
    }

    private boolean isMarkedVanishedInPdc(Player p) {
        Byte b = p.getPersistentDataContainer().get(vanishedKey, PersistentDataType.BYTE);
        return b != null && b == 1;
    }

    private boolean canSeeVanished(Player viewer) {
        return canViewerSeeVanished(viewer.isOp(), viewer.hasPermission("kolbidjon.vanish.see"));
    }

    // ==================== Command ====================

    public boolean handleCommand(CommandSender sender, String[] args) {
        if (!sender.isOp() && !sender.hasPermission("kolbidjon.vanish")) {
            sender.sendMessage("§cНет прав на использование ваниша.");
            return true;
        }
        if (args.length >= 1) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("list") || sub.equals("список")) {
                List<String> names = new ArrayList<>();
                for (UUID id : vanishedPlayers) {
                    Player pl = Bukkit.getPlayer(id);
                    if (pl != null) names.add(pl.getName());
                }
                sender.sendMessage("§b[Ваниш] §fСейчас в ванише (" + names.size() + "): §7"
                        + (names.isEmpty() ? "никого" : String.join(", ", names)));
                return true;
            }
            if ((sub.equals("pickup") || sub.equals("подбор")) && sender instanceof Player p) {
                if (allowPickup.remove(p.getUniqueId())) {
                    if (isVanished(p)) p.setCanPickupItems(false);
                    p.sendMessage("§b[Ваниш] §fПодбор предметов: §cВЫКЛ §7(полный стелс)");
                } else {
                    allowPickup.add(p.getUniqueId());
                    p.setCanPickupItems(true);
                    p.sendMessage("§b[Ваниш] §fПодбор предметов: §aВКЛ");
                }
                return true;
            }
        }

        if (!(sender instanceof Player p)) {
            sender.sendMessage("§eИз консоли доступен только список: §f/vanish list");
            return true;
        }

        boolean silent = isSilentFlag(args);
        if (isVanished(p)) {
            disableVanish(p, !silent);
        } else {
            applyVanishState(p, !silent);
        }
        return true;
    }

    private void applyVanishState(Player p, boolean fakeQuitMessage) {
        UUID id = p.getUniqueId();
        vanishedPlayers.add(id);
        p.getPersistentDataContainer().set(vanishedKey, PersistentDataType.BYTE, (byte) 1);

        // Полная невидимость для всех без прав, БЕЗ неуязвимости и БЕЗ полёта!
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.getUniqueId().equals(id)) continue;
            if (!canSeeVanished(other)) {
                other.hidePlayer(plugin, p);
            }
        }
        p.setSilent(true);
        p.setCollidable(false);
        p.setSleepingIgnored(true);
        p.setCanPickupItems(allowPickup.contains(id));

        // Снимаем агр со всех ближайших мобов
        for (Entity e : p.getNearbyEntities(48, 32, 48)) {
            if (e instanceof Mob mob && p.equals(mob.getTarget())) {
                mob.setTarget(null);
            }
        }

        if (fakeQuitMessage) {
            String fake = formatFakeQuit(p.getName());
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (!other.getUniqueId().equals(id) && !canSeeVanished(other)) {
                    other.sendMessage(fake);
                }
            }
        }
        p.sendMessage("§b§l✦ ВАНИШ ВКЛЮЧЁН §8| §fВы полностью скрыты (мир, Tab, список серверов, мобы, скалк, сундуки).");
        p.sendMessage("§7Подсказка: замуть микрофон в Simple Voice Chat (M). Подбор предметов: §f/v pickup");
    }

    private void disableVanish(Player p, boolean fakeJoinMessage) {
        UUID id = p.getUniqueId();
        vanishedPlayers.remove(id);
        p.getPersistentDataContainer().remove(vanishedKey);

        for (Player other : Bukkit.getOnlinePlayers()) {
            if (!other.getUniqueId().equals(id)) {
                other.showPlayer(plugin, p);
            }
        }
        p.setSilent(false);
        p.setCollidable(true);
        p.setSleepingIgnored(false);
        p.setCanPickupItems(true);

        if (fakeJoinMessage) {
            String fake = formatFakeJoin(p.getName());
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (!other.getUniqueId().equals(id) && !canSeeVanished(other)) {
                    other.sendMessage(fake);
                }
            }
        }
        p.sendMessage("§e✦ ВАНИШ ВЫКЛЮЧЕН §8| §fВы снова видимы для всех игроков.");
    }

    // ==================== Stealth Event Listeners ====================

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent e) {
        Player joining = e.getPlayer();
        // 1. Скрываем всех уже заванишенных от зашедшего игрока (если он не OP)
        if (!canSeeVanished(joining)) {
            for (UUID id : vanishedPlayers) {
                Player v = Bukkit.getPlayer(id);
                if (v != null && v.isOnline()) {
                    joining.hidePlayer(plugin, v);
                }
            }
        }
        // 2. Если сам зашедший игрок выходил в ванише — заходит 100% тихо и невидимо!
        if (isMarkedVanishedInPdc(joining)) {
            e.setJoinMessage(null);
            applyVanishState(joining, false);
            // Перестраховка на следующий тик, чтобы клиент точно не увидел мелькание в Tab
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!joining.isOnline() || !isVanished(joining)) return;
                for (Player other : Bukkit.getOnlinePlayers()) {
                    if (!other.getUniqueId().equals(joining.getUniqueId()) && !canSeeVanished(other)) {
                        other.hidePlayer(plugin, joining);
                    }
                }
            });
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (isVanished(p)) {
            e.setQuitMessage(null);
            // Оставляем метку в PDC, но убираем из онлайн-сета (вернётся на onJoin)
            vanishedPlayers.remove(p.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onServerListPing(PaperServerListPingEvent e) {
        if (vanishedPlayers.isEmpty()) return;
        int vanishedOnline = 0;
        for (UUID id : vanishedPlayers) {
            Player pl = Bukkit.getPlayer(id);
            if (pl != null && pl.isOnline()) {
                vanishedOnline++;
            }
        }
        if (vanishedOnline <= 0) return;
        e.setNumPlayers(computeVisibleOnlineCount(e.getNumPlayers(), vanishedOnline));
        e.getListedPlayers().removeIf(info -> shouldHideFromList(info.id(), vanishedPlayers));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMobTarget(EntityTargetLivingEntityEvent e) {
        if (e.getTarget() instanceof Player p && isVanished(p)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickupItem(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && isVanished(p) && !allowPickup.contains(p.getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickupArrow(PlayerPickupArrowEvent e) {
        if (isVanished(e.getPlayer()) && !allowPickup.contains(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPhysicalInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!isVanished(p)) return;
        // Блокируем нажимные плиты, растяжки, вытаптывание грядок и свечение редстоуна
        if (e.getAction() == Action.PHYSICAL) {
            e.setCancelled(true);
            return;
        }
        // Бесшумное открытие сундуков / бочек / шалкеров / эндер-сундука (без анимации и звука!)
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && !p.isSneaking() && e.getClickedBlock() != null) {
            Block b = e.getClickedBlock();
            if (b.getState() instanceof EnderChest) {
                e.setCancelled(true);
                p.openInventory(p.getEnderChest());
            } else if (b.getState() instanceof Container container) {
                e.setCancelled(true);
                Inventory src = container.getInventory();
                int size = ((src.getSize() + 8) / 9) * 9;
                if (size < 9) size = 9;
                if (size > 54) size = 54;
                Inventory copy = Bukkit.createInventory(new SilentChestHolder(), size, "§8[Тихий просмотр] " + b.getType().name());
                ItemStack[] contents = src.getContents();
                for (int i = 0; i < Math.min(contents.length, size); i++) {
                    copy.setItem(i, contents[i] == null ? null : contents[i].clone());
                }
                p.openInventory(copy);
            }
        }
    }

    @EventHandler
    public void onSilentChestClick(InventoryClickEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof SilentChestHolder) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onSilentChestDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof SilentChestHolder) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSculkVibration(BlockReceiveGameEvent e) {
        if (e.getEntity() instanceof Player p && isVanished(p)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAdvancement(PlayerAdvancementDoneEvent e) {
        if (isVanished(e.getPlayer())) {
            e.message(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        if (isVanished(e.getEntity())) {
            e.deathMessage(null);
        }
    }
}
