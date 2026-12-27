package com.novisvet.kolbidjon;

import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Jukebox;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Система Гимнов Городов без модов (через KolbidjonResourcePack v14).
 * Поддерживает 12 встроенных гимнов, выбор в GUI /city, кнопку в центре города,
 * именные пластинки (прошиваются из настоящей ванильной пластинки), превью 12 сек,
 * патриотический бафф и автоматический победный гимн после Штурма города.
 */
public class CityAnthemModule implements Listener {

    public static final long PLAY_COOLDOWN_MS = 15_000L;
    public static final long BUFF_COOLDOWN_MS = 300_000L;
    public static final int PREVIEW_SECONDS = 12;
    public static final double JUKEBOX_HEAR_RADIUS = 48.0;

    public record AnthemTrack(
            String id,
            String title,
            String subtitle,
            String soundKey,
            int durationSeconds,
            Material icon,
            int guiSlot,
            List<String> aliases
    ) {}

    public record BlockPos(String world, int x, int y, int z) {}

    private static final List<AnthemTrack> ANTHEMS = buildCatalog();

    private static List<AnthemTrack> buildCatalog() {
        List<AnthemTrack> list = new ArrayList<>();
        list.add(new AnthemTrack(
                "superearth", "Гимн Супер-Земли", "Helldivers 2 • За управляемую демократию!",
                "kolbidjon:anthem.superearth", 142, Material.MUSIC_DISC_STRAD, 10,
                List.of("superearth", "супер-земля", "суперземля", "helldivers", "хеллдайверс", "демократия")
        ));
        list.add(new AnthemTrack(
                "russia", "Гимн России", "Торжественный государственный гимн",
                "kolbidjon:anthem.russia", 243, Material.MUSIC_DISC_BLOCKS, 11,
                List.of("russia", "россия", "рф", "российский", "ru")
        ));
        list.add(new AnthemTrack(
                "ukraine", "Гимн Украины", "Ще не вмерла України",
                "kolbidjon:anthem.ukraine", 112, Material.MUSIC_DISC_WAIT, 12,
                List.of("ukraine", "украина", "украинский", "ua")
        ));
        list.add(new AnthemTrack(
                "arab", "Восточный гимн", "Пряный восточный мотив для Султанатов",
                "kolbidjon:anthem.arab", 230, Material.MUSIC_DISC_PIGSTEP, 13,
                List.of("arab", "восток", "арабский", "восточный", "султанат", "habibi")
        ));
        list.add(new AnthemTrack(
                "jewish", "Хава Нагила", "Зажигательный еврейский гимн",
                "kolbidjon:anthem.jewish", 165, Material.MUSIC_DISC_CHIRP, 14,
                List.of("jewish", "хава", "нагила", "еврейский", "израиль", "hava")
        ));
        list.add(new AnthemTrack(
                "ussr", "Гимн СССР", "Монументальная классика великой державы",
                "kolbidjon:anthem.ussr", 193, Material.MUSIC_DISC_STAL, 15,
                List.of("ussr", "ссср", "союз", "советский")
        ));
        list.add(new AnthemTrack(
                "imperial", "Имперский марш", "Мощь Тёмной Империи и Цитаделей",
                "kolbidjon:anthem.imperial", 229, Material.MUSIC_DISC_11, 16,
                List.of("imperial", "имперский", "марш", "империя", "дарк", "starwars", "вейдер")
        ));
        list.add(new AnthemTrack(
                "skyrim", "Гимн Скайрима", "Dragonborn • Зов северных вершин",
                "kolbidjon:anthem.skyrim", 236, Material.MUSIC_DISC_OTHERSIDE, 19,
                List.of("skyrim", "скайрим", "довакин", "dragonborn", "север")
        ));
        list.add(new AnthemTrack(
                "pirates", "Гимн Пиратов", "He's a Pirate • Для Вольных городов",
                "kolbidjon:anthem.pirates", 91, Material.MUSIC_DISC_MALL, 20,
                List.of("pirates", "пираты", "пиратский", "море", "вольный")
        ));
        list.add(new AnthemTrack(
                "marseillaise", "Марсельеза", "Гимн Республики и свободы",
                "kolbidjon:anthem.marseillaise", 330, Material.MUSIC_DISC_FAR, 21,
                List.of("marseillaise", "марсельеза", "франция", "республика")
        ));
        list.add(new AnthemTrack(
                "rome", "Марш Легионов Рима", "Железный шаг имперских легионов",
                "kolbidjon:anthem.rome", 290, Material.MUSIC_DISC_WARD, 22,
                List.of("rome", "рим", "римский", "легион", "цезарь")
        ));
        list.add(new AnthemTrack(
                "newyear", "Новогодний гимн", "Carol of the Bells • Зимняя магия",
                "kolbidjon:anthem.newyear", 189, Material.MUSIC_DISC_MELLOHI, 23,
                List.of("newyear", "новый год", "новогодний", "нг", "зима", "ёлка", "елка", "bells")
        ));
        return Collections.unmodifiableList(list);
    }

    public static List<AnthemTrack> allAnthems() {
        return ANTHEMS;
    }

    public static AnthemTrack byId(String id) {
        if (id == null || id.isBlank()) return null;
        String norm = id.trim().toLowerCase(Locale.ROOT);
        for (AnthemTrack t : ANTHEMS) {
            if (t.id().equals(norm)) return t;
        }
        return null;
    }

    public static AnthemTrack resolveAnthem(String query) {
        if (query == null || query.isBlank()) return null;
        String norm = query.trim().toLowerCase(Locale.ROOT);
        AnthemTrack direct = byId(norm);
        if (direct != null) return direct;
        for (AnthemTrack t : ANTHEMS) {
            for (String alias : t.aliases()) {
                if (alias.equals(norm)) return t;
            }
        }
        for (AnthemTrack t : ANTHEMS) {
            if (t.title().toLowerCase(Locale.ROOT).contains(norm)) return t;
            for (String alias : t.aliases()) {
                if (norm.contains(alias) || alias.contains(norm)) return t;
            }
        }
        return null;
    }

    public static boolean isVanillaMusicDisc(Material mat) {
        return mat != null && mat.name().startsWith("MUSIC_DISC_");
    }

    public static boolean isAnthemButtonMaterial(Material mat) {
        return mat != null && mat.name().endsWith("_BUTTON");
    }

    public static String encodeBlockKey(String world, int x, int y, int z) {
        return world + ":" + x + ":" + y + ":" + z;
    }

    public static BlockPos decodeBlockKey(String key) {
        if (key == null || key.isBlank()) return null;
        String[] parts = key.split(":");
        if (parts.length != 4) return null;
        try {
            return new BlockPos(parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static double computeBossBarProgress(int elapsedSeconds, int durationSeconds) {
        if (durationSeconds <= 0) return 0.0;
        double remaining = (double) (durationSeconds - elapsedSeconds) / (double) durationSeconds;
        return Math.max(0.0, Math.min(1.0, remaining));
    }

    public static boolean isBuffOnCooldown(long lastBuffMs, long nowMs) {
        return lastBuffMs > 0L && (nowMs - lastBuffMs) < BUFF_COOLDOWN_MS;
    }

    public static boolean isPlayOnCooldown(long lastPlayMs, long nowMs) {
        return lastPlayMs > 0L && (nowMs - lastPlayMs) < PLAY_COOLDOWN_MS;
    }

    public static String formatDuration(int totalSeconds) {
        int safe = Math.max(0, totalSeconds);
        int mins = safe / 60;
        int secs = safe % 60;
        return mins + ":" + (secs < 10 ? "0" : "") + secs;
    }

    public static boolean shouldEjectJukeboxOnInteract(boolean sneaking, boolean handIsBlock) {
        return !(sneaking && handIsBlock);
    }

    // ==================== Runtime State ====================

    private static final class AnthemGuiHolder implements InventoryHolder {
        private final String cityId;
        private Inventory inventory;

        AnthemGuiHolder(String cityId) {
            this.cityId = cityId;
        }

        String getCityId() {
            return cityId;
        }

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final class ActiveCityAnthem {
        final String cityId;
        final AnthemTrack track;
        final BossBar bossBar;
        final boolean victory;
        final Set<UUID> listeners = new HashSet<>();
        final long startedAtMs;
        int elapsedSeconds = 0;

        ActiveCityAnthem(String cityId, AnthemTrack track, BossBar bossBar, boolean victory) {
            this.cityId = cityId;
            this.track = track;
            this.bossBar = bossBar;
            this.victory = victory;
            this.startedAtMs = System.currentTimeMillis();
        }
    }

    private static final class ActiveJukeboxAnthem {
        final String blockKey;
        final Location location;
        final AnthemTrack track;
        final String cityLabel;
        final Set<UUID> listeners = new HashSet<>();
        int elapsedSeconds = 0;

        ActiveJukeboxAnthem(String blockKey, Location location, AnthemTrack track, String cityLabel) {
            this.blockKey = blockKey;
            this.location = location;
            this.track = track;
            this.cityLabel = cityLabel;
        }
    }

    private final KolbidjonPlugin plugin;
    private final SultanateModule sultanate;
    private final NamespacedKey discAnthemIdKey;
    private final NamespacedKey discCityIdKey;

    private final Map<String, ActiveCityAnthem> activeCityAnthems = new HashMap<>();
    private final Map<String, ActiveJukeboxAnthem> activeJukeboxes = new HashMap<>();
    private final Map<String, Long> lastPlayTimeMs = new HashMap<>();
    private final Map<String, Long> lastBuffTimeMs = new HashMap<>();
    private final Map<UUID, String> activePreviews = new HashMap<>();
    private final Map<UUID, BukkitTask> previewStopTasks = new HashMap<>();

    private BukkitTask tickTask;

    public CityAnthemModule(KolbidjonPlugin plugin, SultanateModule sultanate) {
        this.plugin = plugin;
        this.sultanate = sultanate;
        this.discAnthemIdKey = new NamespacedKey(plugin, "city_anthem_id");
        this.discCityIdKey = new NamespacedKey(plugin, "city_anthem_city");
    }

    public void start() {
        stop();
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickActiveAnthems, 20L, 20L);
    }

    public void stop() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        for (String cityId : new ArrayList<>(activeCityAnthems.keySet())) {
            stopCityAnthem(cityId, false);
        }
        for (String bk : new ArrayList<>(activeJukeboxes.keySet())) {
            stopJukeboxAnthem(bk);
        }
        for (UUID uid : new ArrayList<>(previewStopTasks.keySet())) {
            stopPreview(uid);
        }
    }

    // ==================== Config Accessors ====================

    public AnthemTrack getCityAnthem(String cityId) {
        if (cityId == null) return null;
        String id = plugin.getConfig().getString("cities." + cityId + ".anthem", "");
        return byId(id);
    }

    public void setCityAnthem(String cityId, AnthemTrack track) {
        plugin.getConfig().set("cities." + cityId + ".anthem", track != null ? track.id() : null);
        plugin.saveConfig();
    }

    public BlockPos getCityAnthemButton(String cityId) {
        if (cityId == null) return null;
        return decodeBlockKey(plugin.getConfig().getString("cities." + cityId + ".anthem_button", ""));
    }

    public void setCityAnthemButton(String cityId, Block block) {
        if (block == null) {
            plugin.getConfig().set("cities." + cityId + ".anthem_button", null);
        } else {
            plugin.getConfig().set("cities." + cityId + ".anthem_button",
                    encodeBlockKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()));
        }
        plugin.saveConfig();
    }

    public String findCityByButton(Block block) {
        if (block == null) return null;
        String target = encodeBlockKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
        var sec = plugin.getConfig().getConfigurationSection("cities");
        if (sec == null) return null;
        for (String cityId : sec.getKeys(false)) {
            if (target.equals(plugin.getConfig().getString("cities." + cityId + ".anthem_button", ""))) {
                return cityId;
            }
        }
        return null;
    }

    public boolean isCityAnthemPlaying(String cityId) {
        return activeCityAnthems.containsKey(cityId);
    }

    // ==================== Commands ====================

    public void handleCommand(Player player, String[] args) {
        String cityId = sultanate.getPlayerCityId(player.getUniqueId());
        if (cityId == null) {
            player.sendMessage("§c[Гимн] §fВы не состоите в городе. Создайте или вступите в город через §e/city§f.");
            return;
        }
        if (args.length < 2) {
            openAnthemMenu(player, cityId);
            return;
        }

        String sub = args[1].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "menu", "gui", "меню" -> openAnthemMenu(player, cityId);
            case "list", "список" -> {
                player.sendMessage("§6§l♪ Каталог гимнов сервера (12 треков, без модов):");
                for (AnthemTrack t : ANTHEMS) {
                    player.sendMessage("  §e" + t.id() + " §7— §f" + t.title() + " §8(" + formatDuration(t.durationSeconds()) + ") §7" + t.subtitle());
                }
                player.sendMessage("§7Выбрать: возьмите §6настоящую пластинку §7в руку → §e/city anthem set <id> §7или §e/city");
            }
            case "set", "выбрать" -> {
                if (!sultanate.isCityManager(cityId, player.getUniqueId())) {
                    player.sendMessage("§c[Гимн] §fМенять гимн города может только правитель или заместитель.");
                    return;
                }
                if (args.length < 3) {
                    player.sendMessage("§eИспользование: §f/city anthem set <id> §7(список: /city anthem list)");
                    return;
                }
                String query = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
                AnthemTrack track = resolveAnthem(query);
                if (track == null) {
                    player.sendMessage("§c[Гимн] §fТрек «" + query + "» не найден. Список: §e/city anthem list");
                    return;
                }
                applyAnthemSelection(player, cityId, track);
            }
            case "play", "включить", "старт" -> triggerCityAnthem(player, cityId);
            case "stop", "стоп", "выключить" -> {
                if (!sultanate.isCityManager(cityId, player.getUniqueId()) && !player.isOp()) {
                    player.sendMessage("§c[Гимн] §fОстанавливать гимн может только правитель или заместитель.");
                    return;
                }
                if (!isCityAnthemPlaying(cityId)) {
                    player.sendMessage("§7[Гимн] В вашем городе сейчас не играет гимн.");
                    return;
                }
                stopCityAnthem(cityId, true);
                player.sendMessage("§e[Гимн] §fВоспроизведение гимна города остановлено.");
            }
            case "button", "кнопка" -> {
                if (!sultanate.isCityManager(cityId, player.getUniqueId())) {
                    player.sendMessage("§c[Гимн] §fПривязывать кнопку гимна может только правитель или заместитель.");
                    return;
                }
                bindLookedButton(player, cityId);
            }
            case "disc", "пластинка" -> imprintCityDisc(player, cityId);
            default -> {
                AnthemTrack quick = resolveAnthem(sub);
                if (quick != null && sultanate.isCityManager(cityId, player.getUniqueId())) {
                    applyAnthemSelection(player, cityId, quick);
                } else {
                    openAnthemMenu(player, cityId);
                }
            }
        }
    }

    // ==================== GUI ====================

    public void openAnthemMenu(Player player, String cityId) {
        AnthemGuiHolder holder = new AnthemGuiHolder(cityId);
        String cityName = sultanate.getCityDisplayName(cityId);
        Inventory inv = Bukkit.createInventory(holder, 54, "§6§l♪ Гимн города — " + cityName);
        holder.setInventory(inv);

        ItemStack glass = makeItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) inv.setItem(i, glass);

        AnthemTrack current = getCityAnthem(cityId);
        BlockPos btnPos = getCityAnthemButton(cityId);
        boolean playing = isCityAnthemPlaying(cityId);
        boolean isManager = sultanate.isCityManager(cityId, player.getUniqueId());

        // Slot 4: Status header
        List<String> headerLore = new ArrayList<>();
        headerLore.add("§7Текущий гимн: " + (current != null ? "§a§l" + current.title() + " §8(" + formatDuration(current.durationSeconds()) + ")" : "§cНе выбран"));
        headerLore.add("§7Кнопка в городе: " + (btnPos != null ? "§aПривязана §8(" + btnPos.x() + ", " + btnPos.y() + ", " + btnPos.z() + ")" : "§7Не привязана"));
        headerLore.add("§7Статус: " + (playing ? "§e♪ Играет по всему городу!" : "§7Тишина"));
        headerLore.add("");
        headerLore.add("§fСлышат §a100% игроков §fбез модов (через ресурспак v14)!");
        headerLore.add("§7Для выбора гимна держите §6настоящую пластинку §7в руке.");
        inv.setItem(4, makeItem(Material.JUKEBOX, "§6§lГимн города «" + cityName + "»", headerLore.toArray(new String[0])));

        // Slots 10..16, 19..23: 12 anthems
        for (AnthemTrack t : ANTHEMS) {
            boolean selected = current != null && current.id().equals(t.id());
            ItemStack item = makeItem(
                    t.icon(),
                    (selected ? "§a§l✔ " : "§e§l♪ ") + t.title(),
                    "§7" + t.subtitle(),
                    "§7Длительность: §f" + formatDuration(t.durationSeconds()),
                    "",
                    selected ? "§a★ Текущий гимн вашего города!" : (isManager ? "§eЛКМ §7— выбрать гимн (нужна пластинка в руке)" : "§8Выбор доступен правителю города"),
                    "§bПКМ §7— прослушать превью (12 сек)"
            );
            if (selected) {
                ItemMeta meta = item.getItemMeta();
                if (meta != null) {
                    meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                    meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                    item.setItemMeta(meta);
                }
            }
            inv.setItem(t.guiSlot(), item);
        }

        // Bottom controls
        inv.setItem(38, makeItem(
                playing ? Material.BARRIER : Material.NOTE_BLOCK,
                playing ? "§c§l■ Остановить гимн" : "§a§l▶ Включить гимн города",
                playing
                        ? new String[]{"§7Остановить воспроизведение гимна по городу.", "", isManager ? "§c▶ Клик — остановить" : "§8Только правитель/зам"}
                        : new String[]{"§7Торжественно включить гимн по всей", "§7территории города для всех игроков!", "§7Бонус: §bСкорость I + Спешка I §8(кд 5 мин)", "", "§a▶ Клик — запустить гимн"}
        ));

        inv.setItem(40, makeItem(
                Material.STONE_BUTTON,
                "§e§l🔘 Привязать кнопку гимна",
                "§7Поставьте любую кнопку в центре города,",
                "§7наведите на неё прицел и нажмите сюда",
                "§7(или введите §f/city anthem button§7).",
                "",
                btnPos != null ? "§aТекущая кнопка: §f" + btnPos.x() + ", " + btnPos.y() + ", " + btnPos.z() : "§7Кнопка ещё не привязана",
                isManager ? "§e▶ Клик — привязать кнопку под прицелом" : "§8Только правитель/зам"
        ));

        inv.setItem(42, makeItem(
                Material.MUSIC_DISC_5,
                "§d§l💿 Записать пластинку гимна",
                "§7Возьмите §6настоящую ванильную пластинку §7в руку",
                "§7и нажмите сюда, чтобы прошить на неё",
                "§7гимн вашего города — её можно вставлять",
                "§7в любой проигрыватель в мире или дарить!",
                "",
                "§d▶ Клик — прошить пластинку в руке"
        ));

        inv.setItem(49, makeItem(Material.ARROW, "§7← Назад в меню города", "§8Вернуться в /city"));

        player.openInventory(inv);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof AnthemGuiHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getInventory())) return;

        int slot = event.getRawSlot();
        String cityId = holder.getCityId();
        ClickType click = event.getClick();

        if (slot == 49) {
            if (plugin.getCityMenuModule() != null) {
                plugin.getCityMenuModule().openMainMenu(player, cityId);
            } else {
                player.closeInventory();
            }
            return;
        }

        if (slot == 38) {
            if (isCityAnthemPlaying(cityId)) {
                if (sultanate.isCityManager(cityId, player.getUniqueId()) || player.isOp()) {
                    stopCityAnthem(cityId, true);
                    player.sendMessage("§e[Гимн] §fГимн города остановлен.");
                } else {
                    player.sendMessage("§c[Гимн] §fОстанавливать гимн может только правитель или заместитель.");
                }
            } else {
                triggerCityAnthem(player, cityId);
            }
            openAnthemMenu(player, cityId);
            return;
        }

        if (slot == 40) {
            if (!sultanate.isCityManager(cityId, player.getUniqueId())) {
                player.sendMessage("§c[Гимн] §fПривязывать кнопку может только правитель или заместитель.");
                return;
            }
            player.closeInventory();
            bindLookedButton(player, cityId);
            return;
        }

        if (slot == 42) {
            imprintCityDisc(player, cityId);
            openAnthemMenu(player, cityId);
            return;
        }

        for (AnthemTrack t : ANTHEMS) {
            if (t.guiSlot() == slot) {
                if (click == ClickType.RIGHT || click == ClickType.SHIFT_RIGHT) {
                    playPreview(player, t);
                } else {
                    if (!sultanate.isCityManager(cityId, player.getUniqueId())) {
                        player.sendMessage("§c[Гимн] §fВыбирать гимн города может только правитель или заместитель. §7(ПКМ — послушать превью)");
                        return;
                    }
                    applyAnthemSelection(player, cityId, t);
                    openAnthemMenu(player, cityId);
                }
                return;
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof AnthemGuiHolder) {
            event.setCancelled(true);
        }
    }

    // ==================== Selection, Button & Disc ====================

    private void applyAnthemSelection(Player player, String cityId, AnthemTrack track) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!isVanillaMusicDisc(hand.getType())) {
            player.sendMessage("§c[Гимн] §fЧтобы закрепить гимн города, возьмите в главную руку §6настоящую ванильную пластинку§f!");
            player.sendMessage("§7Пластинка не пропадёт — она превратится в именную Пластинку Гимна вашего города.");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }

        setCityAnthem(cityId, track);
        ItemStack imprinted = createImprintedDisc(hand, track, cityId);
        player.getInventory().setItemInMainHand(imprinted);

        String cityName = sultanate.getCityDisplayName(cityId);
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
        player.sendMessage("§a§l[Гимн] §fДля города «" + sultanate.getCityColor(cityId) + cityName + "§f» установлен гимн: §e§l" + track.title() + "§f!");
        player.sendMessage("§7Ваша пластинка прошита! Поставьте её в проигрыватель или привяжите кнопку в центре города (§e/city anthem button§7).");
    }

    private void imprintCityDisc(Player player, String cityId) {
        AnthemTrack track = getCityAnthem(cityId);
        if (track == null) {
            player.sendMessage("§c[Гимн] §fСначала выберите гимн города в этом меню (кликните по треку с пластинкой в руке).");
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!isVanillaMusicDisc(hand.getType())) {
            player.sendMessage("§c[Гимн] §fВозьмите §6настоящую ванильную пластинку §fв главную руку, чтобы прошить на неё гимн!");
            return;
        }
        ItemStack imprinted = createImprintedDisc(hand, track, cityId);
        player.getInventory().setItemInMainHand(imprinted);
        player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.9f, 1.2f);
        player.sendMessage("§d[Гимн] §fПластинка прошита гимном §e«" + track.title() + "»§f! Вставьте её в любой проигрыватель.");
    }

    private ItemStack createImprintedDisc(ItemStack baseDisc, AnthemTrack track, String cityId) {
        // Создаём чистый ItemStack без чужих PDC-тегов (например, CustomDiscs), чтобы не было конфликтов!
        ItemStack copy = new ItemStack(baseDisc.getType(), 1);
        ItemMeta meta = copy.getItemMeta();
        if (meta != null) {
            String cityName = sultanate.getCityDisplayName(cityId);
            String color = sultanate.getCityColor(cityId);
            meta.setDisplayName("§6§l♪ Пластинка гимна: " + color + cityName);
            meta.setLore(List.of(
                    "§eТрек: §f" + track.title(),
                    "§7" + track.subtitle(),
                    "§7Длительность: §f" + formatDuration(track.durationSeconds()),
                    "",
                    "§aВставьте в любой проигрыватель (Jukebox),",
                    "§aчтобы включить гимн для всех без модов!"
            ));
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(discAnthemIdKey, PersistentDataType.STRING, track.id());
            pdc.set(discCityIdKey, PersistentDataType.STRING, cityId);
            copy.setItemMeta(meta);
        }
        // КРИТИЧНО для Paper 26.2: убираем ванильный компонент JUKEBOX_PLAYABLE,
        // чтобы проигрыватель никогда не запускал ванильную мелодию параллельно с гимном!
        copy.unsetData(DataComponentTypes.JUKEBOX_PLAYABLE);
        return copy;
    }

    public AnthemTrack getDiscAnthem(ItemStack item) {
        if (item == null || !isVanillaMusicDisc(item.getType()) || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        String id = meta.getPersistentDataContainer().get(discAnthemIdKey, PersistentDataType.STRING);
        return byId(id);
    }

    private void bindLookedButton(Player player, String cityId) {
        Block target = player.getTargetBlockExact(6);
        if (target == null || !isAnthemButtonMaterial(target.getType())) {
            player.sendMessage("§c[Гимн] §fНаведите прицел на любую §eкнопку §f(каменную/деревянную) внутри вашего города в радиусе 6 блоков и повторите §e/city anthem button§f.");
            return;
        }
        if (!sultanate.isInCityTerritory(cityId, target.getLocation())) {
            player.sendMessage("§c[Гимн] §fКнопка должна находиться на территории вашего города!");
            return;
        }
        String otherCity = findCityByButton(target);
        if (otherCity != null && !otherCity.equals(cityId)) {
            player.sendMessage("§c[Гимн] §fЭта кнопка уже привязана к другому городу.");
            return;
        }
        setCityAnthemButton(cityId, target);
        target.getWorld().spawnParticle(Particle.NOTE, target.getLocation().add(0.5, 0.8, 0.5), 12, 0.4, 0.4, 0.4, 1.0);
        player.playSound(target.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.4f);
        player.sendMessage("§a§l[Гимн] §fКнопка в точке §e" + target.getX() + ", " + target.getY() + ", " + target.getZ()
                + " §fпривязана к гимну города! Теперь любой игрок может нажать её и включить гимн.");
    }

    // ==================== Playback: City, Victory, Preview, Jukebox ====================

    public void triggerCityAnthem(Player initiator, String cityId) {
        AnthemTrack track = getCityAnthem(cityId);
        if (track == null) {
            if (initiator != null) {
                initiator.sendMessage("§c[Гимн] §fУ города ещё не выбран гимн! Откройте §e/city §f→ §6«Гимн города»§f.");
            }
            return;
        }
        if (isCityAnthemPlaying(cityId)) {
            if (initiator != null) {
                initiator.sendMessage("§e[Гимн] §fГимн города уже звучит!");
            }
            return;
        }
        long now = System.currentTimeMillis();
        long lastPlay = lastPlayTimeMs.getOrDefault(cityId, 0L);
        if (isPlayOnCooldown(lastPlay, now)) {
            long rem = Math.max(1L, (PLAY_COOLDOWN_MS - (now - lastPlay) + 999L) / 1000L);
            if (initiator != null) {
                initiator.sendMessage("§7[Гимн] Подождите ещё §e" + rem + " сек. §7перед повторным запуском.");
            }
            return;
        }
        playCityAnthem(cityId, false);
        if (initiator != null && !isNearCity(cityId, initiator.getLocation())) {
            initiator.sendMessage("§a♪ [Гимн] §fГимн «§e" + track.title() + "§f» торжественно запущен в вашем городе!");
        }
    }

    public void playVictoryAnthem(String cityId) {
        AnthemTrack track = getCityAnthem(cityId);
        if (track == null) return;
        if (isCityAnthemPlaying(cityId)) {
            stopCityAnthem(cityId, false);
        }
        playCityAnthem(cityId, true);
        Location center = sultanate.getCityCenter(cityId);
        if (center != null && center.getWorld() != null) {
            for (int i = 0; i < 3; i++) {
                final int idx = i;
                Bukkit.getScheduler().runTaskLater(plugin, () -> spawnVictoryFirework(center, idx), i * 15L);
            }
        }
    }

    private void playCityAnthem(String cityId, boolean victory) {
        AnthemTrack track = getCityAnthem(cityId);
        if (track == null) return;

        long now = System.currentTimeMillis();
        lastPlayTimeMs.put(cityId, now);

        String cityName = sultanate.getCityDisplayName(cityId);
        String color = sultanate.getCityColor(cityId);
        String prefix = victory ? "§6✦ ПОБЕДНЫЙ ГИМН: " : "§e♪ Гимн города ";
        BossBar bar = Bukkit.createBossBar(
                prefix + color + cityName + " §7— §f" + track.title() + " §8[" + formatDuration(track.durationSeconds()) + "]",
                victory ? BarColor.PURPLE : BarColor.YELLOW,
                BarStyle.SEGMENTED_10
        );
        bar.setProgress(1.0);

        ActiveCityAnthem active = new ActiveCityAnthem(cityId, track, bar, victory);
        boolean grantBuff = victory || !isBuffOnCooldown(lastBuffTimeMs.getOrDefault(cityId, 0L), now);
        if (grantBuff) {
            lastBuffTimeMs.put(cityId, now);
        }

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!isNearCity(cityId, p.getLocation())) continue;
            stopPreview(p.getUniqueId());
            // Глушим любые играющие пластинки/превью перед стартом гимна, чтобы не было наложения!
            p.stopSound(SoundCategory.RECORDS);
            // Entity-attached playSound(p, ...): звук плавно следует за игроком по всему городу (не затухает через 16 блоков!)
            p.playSound(p, track.soundKey(), SoundCategory.RECORDS, 0.92f, 1.0f);
            bar.addPlayer(p);
            active.listeners.add(p.getUniqueId());
            if (grantBuff) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 60, 0, true, false));
                p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 20 * 60, 0, true, false));
            }
            p.sendMessage("§6♪ §fВ городе «" + color + cityName + "§f» звучит гимн: §e§l" + track.title()
                    + (grantBuff ? " §b(+Скорость и Спешка!)" : ""));
        }

        // Cheer nearby city villagers (without synchronously loading unloaded chunks!)
        Location center = sultanate.getCityCenter(cityId);
        if (center != null && center.getWorld() != null
                && center.getWorld().isChunkLoaded(center.getBlockX() >> 4, center.getBlockZ() >> 4)) {
            for (Entity ent : center.getWorld().getNearbyEntities(center, 48, 24, 48)) {
                if (ent instanceof Villager v) {
                    v.getWorld().spawnParticle(Particle.NOTE, v.getLocation().add(0, 2.2, 0), 3, 0.3, 0.2, 0.3, 1.0);
                    v.getWorld().spawnParticle(Particle.HEART, v.getLocation().add(0, 2.0, 0), 2, 0.3, 0.2, 0.3, 0.0);
                }
            }
        }

        activeCityAnthems.put(cityId, active);
    }

    public void stopCityAnthem(String cityId, boolean notify) {
        ActiveCityAnthem active = activeCityAnthems.remove(cityId);
        if (active == null) return;
        active.bossBar.removeAll();
        for (UUID uid : active.listeners) {
            Player p = Bukkit.getPlayer(uid);
            if (p != null && p.isOnline()) {
                p.stopSound(active.track.soundKey(), SoundCategory.RECORDS);
            }
        }
        active.listeners.clear();
    }

    private void playPreview(Player player, AnthemTrack track) {
        stopPreview(player.getUniqueId());
        player.stopSound(SoundCategory.RECORDS);
        player.playSound(player, track.soundKey(), SoundCategory.RECORDS, 0.85f, 1.0f);
        activePreviews.put(player.getUniqueId(), track.soundKey());
        player.sendMessage("§b♪ [Превью " + PREVIEW_SECONDS + "с] §fИграет §e" + track.title() + " §7(громкость: настройки → Проигрыватели)");
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> stopPreview(player.getUniqueId()), PREVIEW_SECONDS * 20L);
        previewStopTasks.put(player.getUniqueId(), task);
    }

    private void stopPreview(UUID playerId) {
        BukkitTask prevTask = previewStopTasks.remove(playerId);
        if (prevTask != null) prevTask.cancel();
        String soundKey = activePreviews.remove(playerId);
        if (soundKey != null) {
            Player p = Bukkit.getPlayer(playerId);
            if (p != null && p.isOnline()) {
                p.stopSound(soundKey, SoundCategory.RECORDS);
            }
        }
    }

    // ==================== Jukebox & Button Events ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block block = event.getClickedBlock();
        if (block == null) return;
        Player player = event.getPlayer();
        EquipmentSlot handSlot = event.getHand();
        if (handSlot != EquipmentSlot.HAND && handSlot != EquipmentSlot.OFF_HAND) return;

        // 1. Bound city anthem button (only main hand to avoid double trigger)
        if (handSlot == EquipmentSlot.HAND && isAnthemButtonMaterial(block.getType())) {
            String cityId = findCityByButton(block);
            if (cityId != null) {
                if (isCityAnthemPlaying(cityId)) {
                    if (sultanate.isCityManager(cityId, player.getUniqueId()) || player.isOp()) {
                        stopCityAnthem(cityId, true);
                        player.sendMessage("§e[Гимн] §fГимн города остановлен.");
                    } else {
                        player.sendMessage("§e[Гимн] §fГимн города уже звучит!");
                    }
                } else {
                    triggerCityAnthem(player, cityId);
                }
                return;
            }
        }

        // 2. Jukebox with imprinted City Anthem disc (supports both HAND and OFF_HAND)
        if (block.getType() == Material.JUKEBOX && block.getState() instanceof Jukebox jukebox) {
            String bk = encodeBlockKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
            ItemStack handItem = handSlot == EquipmentSlot.HAND
                    ? player.getInventory().getItemInMainHand()
                    : player.getInventory().getItemInOffHand();
            ItemStack existing = jukebox.getRecord();
            if (existing.getType() != Material.AIR) {
                // Ejecting our anthem disc -> stop sound only if player is not sneak-placing a block
                if (handSlot == EquipmentSlot.HAND
                        && activeJukeboxes.containsKey(bk)
                        && shouldEjectJukeboxOnInteract(player.isSneaking(), handItem.getType().isBlock())) {
                    stopJukeboxAnthem(bk);
                }
                return;
            }

            AnthemTrack track = getDiscAnthem(handItem);
            if (track == null) return; // Vanilla or CustomDiscs disc — do not interfere!

            event.setCancelled(true);
            ItemStack single = handItem.clone();
            single.setAmount(1);
            // Страховка для уже прошитых ранее пластинок: снимаем ванильный JUKEBOX_PLAYABLE!
            single.unsetData(DataComponentTypes.JUKEBOX_PLAYABLE);
            jukebox.setRecord(single);
            jukebox.update(true, false);
            if (block.getState(false) instanceof Jukebox liveJb) {
                liveJb.stopPlaying();
            }

            if (player.getGameMode() != GameMode.CREATIVE) {
                if (handItem.getAmount() <= 1) {
                    if (handSlot == EquipmentSlot.HAND) {
                        player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
                    } else {
                        player.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
                    }
                } else {
                    handItem.setAmount(handItem.getAmount() - 1);
                }
            }

            String cityId = single.getItemMeta() != null
                    ? single.getItemMeta().getPersistentDataContainer().get(discCityIdKey, PersistentDataType.STRING)
                    : null;
            String cityLabel = cityId != null ? sultanate.getCityDisplayName(cityId) : "";
            startJukeboxAnthem(block, track, cityLabel);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        handleExplodedBlocks(event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        handleExplodedBlocks(event.blockList());
    }

    private void handleExplodedBlocks(List<Block> blocks) {
        for (Block block : blocks) {
            if (isAnthemButtonMaterial(block.getType())) {
                String cityId = findCityByButton(block);
                if (cityId != null) setCityAnthemButton(cityId, null);
            } else if (block.getType() == Material.JUKEBOX) {
                stopJukeboxAnthem(encodeBlockKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryMoveItem(InventoryMoveItemEvent event) {
        if (event.getSource().getHolder() instanceof Jukebox jukebox) {
            Block b = jukebox.getBlock();
            String bk = encodeBlockKey(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
            if (activeJukeboxes.containsKey(bk)) {
                stopJukeboxAnthem(bk);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (isAnthemButtonMaterial(block.getType())) {
            String cityId = findCityByButton(block);
            if (cityId != null) {
                setCityAnthemButton(cityId, null);
                event.getPlayer().sendMessage("§e[Гимн] §fКнопка гимна города отвязана.");
            }
        } else if (block.getType() == Material.JUKEBOX) {
            String bk = encodeBlockKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
            stopJukeboxAnthem(bk);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uid = event.getPlayer().getUniqueId();
        stopPreview(uid);
        for (ActiveCityAnthem a : activeCityAnthems.values()) {
            a.listeners.remove(uid);
            a.bossBar.removePlayer(event.getPlayer());
        }
        for (ActiveJukeboxAnthem j : activeJukeboxes.values()) {
            j.listeners.remove(uid);
        }
    }

    private void startJukeboxAnthem(Block block, AnthemTrack track, String cityLabel) {
        String bk = encodeBlockKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
        stopJukeboxAnthem(bk);

        Location loc = block.getLocation().add(0.5, 0.5, 0.5);
        ActiveJukeboxAnthem active = new ActiveJukeboxAnthem(bk, loc, track, cityLabel);
        activeJukeboxes.put(bk, active);
        double r2 = JUKEBOX_HEAR_RADIUS * JUKEBOX_HEAR_RADIUS;
        // Глушим возможный ванильный трек Jukebox и запускаем гимн через 1 тик, чтобы 100% не было наложения!
        for (Player p : block.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(loc) <= r2) {
                stopPreview(p.getUniqueId());
                p.stopSound(SoundCategory.RECORDS);
                active.listeners.add(p.getUniqueId());
            }
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (activeJukeboxes.get(bk) != active) return;
            if (block.getState() instanceof Jukebox jb) {
                jb.stopPlaying();
            }
            for (UUID uid : new ArrayList<>(active.listeners)) {
                Player p = Bukkit.getPlayer(uid);
                if (p == null || !p.isOnline()) continue;
                p.stopSound(SoundCategory.RECORDS);
                p.playSound(loc, track.soundKey(), SoundCategory.RECORDS, 3.0f, 1.0f);
                String label = cityLabel != null && !cityLabel.isBlank() ? " (" + cityLabel + ")" : "";
                p.sendActionBar(net.kyori.adventure.text.Component.text("§6♪ Играет: §e" + track.title() + "§7" + label));
            }
        }, 1L);
    }

    private void stopJukeboxAnthem(String blockKey) {
        ActiveJukeboxAnthem active = activeJukeboxes.remove(blockKey);
        if (active == null) return;
        for (UUID uid : active.listeners) {
            Player p = Bukkit.getPlayer(uid);
            if (p != null && p.isOnline()) {
                p.stopSound(active.track.soundKey(), SoundCategory.RECORDS);
            }
        }
        active.listeners.clear();
    }

    // ==================== Tick Loop ====================

    private void tickActiveAnthems() {
        // 1. City-wide anthems
        for (String cityId : new ArrayList<>(activeCityAnthems.keySet())) {
            ActiveCityAnthem active = activeCityAnthems.get(cityId);
            if (active == null) continue;
            active.elapsedSeconds++;
            if (active.elapsedSeconds >= active.track.durationSeconds()) {
                stopCityAnthem(cityId, false);
                continue;
            }
            int remaining = Math.max(0, active.track.durationSeconds() - active.elapsedSeconds);
            String cityName = sultanate.getCityDisplayName(cityId);
            String color = sultanate.getCityColor(cityId);
            String prefix = active.victory ? "§6✦ ПОБЕДНЫЙ ГИМН: " : "§e♪ Гимн города ";
            active.bossBar.setTitle(prefix + color + cityName + " §7— §f" + active.track.title() + " §8[" + formatDuration(remaining) + "]");
            active.bossBar.setProgress(computeBossBarProgress(active.elapsedSeconds, active.track.durationSeconds()));

            // Stop sound if player left the city; show BossBar if entered
            for (UUID uid : new ArrayList<>(active.listeners)) {
                Player p = Bukkit.getPlayer(uid);
                if (p == null || !p.isOnline() || !isNearCity(cityId, p.getLocation())) {
                    if (p != null && p.isOnline()) {
                        p.stopSound(active.track.soundKey(), SoundCategory.RECORDS);
                        active.bossBar.removePlayer(p);
                    }
                    active.listeners.remove(uid);
                }
            }
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (isNearCity(cityId, p.getLocation())) {
                    if (!active.bossBar.getPlayers().contains(p)) {
                        active.bossBar.addPlayer(p);
                    }
                } else if (active.bossBar.getPlayers().contains(p)) {
                    active.bossBar.removePlayer(p);
                }
            }

            // Music notes around the bound button (and auto-clean if button was washed away/moved)
            BlockPos btn = getCityAnthemButton(cityId);
            if (btn != null) {
                World w = Bukkit.getWorld(btn.world());
                if (w != null && w.isChunkLoaded(btn.x() >> 4, btn.z() >> 4)) {
                    if (!isAnthemButtonMaterial(w.getBlockAt(btn.x(), btn.y(), btn.z()).getType())) {
                        setCityAnthemButton(cityId, null);
                    } else {
                        w.spawnParticle(Particle.NOTE, btn.x() + 0.5, btn.y() + 1.0, btn.z() + 0.5, 2, 0.35, 0.35, 0.35, 1.0);
                    }
                }
            }
        }

        // 2. Jukebox anthems
        for (String bk : new ArrayList<>(activeJukeboxes.keySet())) {
            ActiveJukeboxAnthem active = activeJukeboxes.get(bk);
            if (active == null) continue;
            active.elapsedSeconds++;
            World w = active.location.getWorld();
            if (active.elapsedSeconds >= active.track.durationSeconds()
                    || w == null
                    || !w.isChunkLoaded(active.location.getBlockX() >> 4, active.location.getBlockZ() >> 4)
                    || active.location.getBlock().getType() != Material.JUKEBOX
                    || !(active.location.getBlock().getState(false) instanceof Jukebox liveJb)
                    || liveJb.getRecord().getType() == Material.AIR) {
                stopJukeboxAnthem(bk);
                continue;
            }
            w.spawnParticle(Particle.NOTE, active.location.clone().add(0, 0.85, 0), 1, 0.25, 0.15, 0.25, 1.0);
        }
    }

    private boolean isNearCity(String cityId, Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        if (sultanate.isInCityTerritory(cityId, loc)) return true;
        Location center = sultanate.getCityCenter(cityId);
        if (center == null || center.getWorld() == null || !center.getWorld().equals(loc.getWorld())) return false;
        // 1 chunk buffer around any claimed city chunk
        Set<String> chunks = sultanate.getCityChunks(cityId);
        int cx = loc.getBlockX() >> 4;
        int cz = loc.getBlockZ() >> 4;
        String wName = loc.getWorld().getName();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (chunks.contains(wName + ":" + (cx + dx) + ":" + (cz + dz))) {
                    return true;
                }
            }
        }
        return false;
    }

    private void spawnVictoryFirework(Location center, int index) {
        if (center.getWorld() == null
                || !center.getWorld().isChunkLoaded(center.getBlockX() >> 4, center.getBlockZ() >> 4)) return;
        double angle = index * (Math.PI * 2.0 / 3.0);
        Location spawnLoc = center.clone().add(Math.cos(angle) * 3.0, 2.0, Math.sin(angle) * 3.0);
        Firework fw = center.getWorld().spawn(spawnLoc, Firework.class);
        FireworkMeta fm = fw.getFireworkMeta();
        Color primary = index == 0 ? Color.YELLOW : (index == 1 ? Color.AQUA : Color.LIME);
        fm.addEffect(FireworkEffect.builder()
                .withColor(primary, Color.WHITE)
                .with(FireworkEffect.Type.STAR)
                .trail(true)
                .flicker(true)
                .build());
        fm.setPower(1);
        fw.setFireworkMeta(fm);
    }

    private static ItemStack makeItem(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            if (lore != null && lore.length > 0) {
                meta.setLore(List.of(lore));
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            item.setItemMeta(meta);
        }
        return item;
    }
}
