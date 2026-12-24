package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class MysteryModule implements Listener {

    private final KolbidjonPlugin plugin;
    private final NamespacedKey itemKey;
    private final List<Location> monolithLocations = new ArrayList<>();
    private final Map<UUID, Long> shadowSealCooldown = new HashMap<>();
    private final Map<UUID, Long> compassCooldown = new HashMap<>();
    private final Map<UUID, Long> scrollCooldown = new HashMap<>();
    private final Map<UUID, Long> starfallSigilCooldown = new HashMap<>();
    private final Set<UUID> starfallClaimed = new HashSet<>();
    private Location activeMeteorLoc = null;
    private long activeMeteorUntil = 0L;
    private long nextStarfallAt = 0L;
    private final Random random = new Random();

    private static final String GUIDE_MENU_TITLE = "§6§lЭнциклопедия сервера — /guide";

    private static final class GuideMenuHolder implements org.bukkit.inventory.InventoryHolder {
        final int page;
        GuideMenuHolder(int page) {
            this.page = page;
        }
        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    public MysteryModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        this.itemKey = plugin.getSpecialItemKey();
        loadMonoliths();
        loadStarfallSchedule();
        startMiracleScheduler();
    }

    private void loadMonoliths() {
        monolithLocations.clear();
        for (String s : plugin.getConfig().getStringList("monoliths")) {
            String[] p = s.split(",");
            if (p.length == 4) {
                World w = Bukkit.getWorld(p[0]);
                if (w != null) {
                    try {
                        monolithLocations.add(new Location(w, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3])));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
    }

    private void saveMonoliths() {
        List<String> raw = new ArrayList<>();
        for (Location l : monolithLocations) {
            if (l.getWorld() != null) {
                raw.add(l.getWorld().getName() + "," + l.getBlockX() + "," + l.getBlockY() + "," + l.getBlockZ());
            }
        }
        plugin.getConfig().set("monoliths", raw);
        plugin.saveConfig();
    }

    private void loadStarfallSchedule() {
        nextStarfallAt = plugin.getConfig().getLong("mystery.starfall.next-at", 0L);
        if (nextStarfallAt <= 0L) {
            nextStarfallAt = System.currentTimeMillis() + starfallDelayMs();
            plugin.getConfig().set("mystery.starfall.next-at", nextStarfallAt);
            plugin.saveConfig();
        }
    }

    private long starfallDelayMs() {
        double minDays = Math.max(0.1, plugin.getConfig().getDouble("mystery.starfall.min-days", 3.0));
        double maxDays = Math.max(minDays, plugin.getConfig().getDouble("mystery.starfall.max-days", 30.0));
        double days = minDays + random.nextDouble() * (maxDays - minDays);
        return (long) (days * 1_200_000L);
    }

    private int starfallMinDistance() {
        return Math.max(16, plugin.getConfig().getInt("mystery.starfall.min-distance", 35));
    }

    private int starfallMaxDistance() {
        return Math.max(starfallMinDistance(), plugin.getConfig().getInt("mystery.starfall.max-distance", 75));
    }

    private int starfallActiveSeconds() {
        return Math.max(30, plugin.getConfig().getInt("mystery.starfall.active-seconds", 300));
    }

    private void startMiracleScheduler() {
        // Every 5s: update meteor beacon particles and check the rare starfall timer.
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            if (activeMeteorLoc != null && activeMeteorLoc.getWorld() != null) {
                if (now >= activeMeteorUntil) {
                    if (activeMeteorLoc.getBlock().getType() == Material.AMETHYST_CLUSTER) {
                        activeMeteorLoc.getBlock().setType(Material.AIR);
                    }
                    activeMeteorLoc = null;
                    starfallClaimed.clear();
                } else if (activeMeteorLoc.getBlock().getType() != Material.AMETHYST_CLUSTER) {
                    activeMeteorLoc = null;
                    starfallClaimed.clear();
                } else {
                    for (int y = 0; y < 18; y++) {
                        activeMeteorLoc.getWorld().spawnParticle(Particle.END_ROD,
                                activeMeteorLoc.clone().add(0.5, y * 0.8, 0.5), 3, 0.1, 0.2, 0.1, 0.01);
                    }
                }
            }
            if (activeMeteorLoc != null || Bukkit.getOnlinePlayers().isEmpty() || now < nextStarfallAt) return;
            if (plugin.getNewYearModule() != null && plugin.getNewYearModule().isReplacingStarfall()) return;

            List<Player> candidates = new ArrayList<>();
            for (Player online : Bukkit.getOnlinePlayers()) {
                World w = online.getWorld();
                if (w.getEnvironment() == World.Environment.NORMAL && w.getTime() >= 13000 && w.getTime() <= 22000) {
                    candidates.add(online);
                }
            }
            if (candidates.isEmpty()) return;

            Player p = candidates.get(random.nextInt(candidates.size()));
            World w = p.getWorld();
            double ang = random.nextDouble() * Math.PI * 2;
            int min = starfallMinDistance();
            int max = starfallMaxDistance();
            int dist = min + random.nextInt(Math.max(1, max - min + 1));
            Location m = p.getLocation().add(Math.cos(ang) * dist, 0, Math.sin(ang) * dist);
            int gy = StructureModule.findNaturalGroundY(w, m.getBlockX(), m.getBlockZ());
            if (gy < w.getMinHeight() + 5) return;

            Block ground = w.getBlockAt(m.getBlockX(), gy, m.getBlockZ());
            Block above = ground.getRelative(0, 1, 0);
            if (ground.isLiquid() || !ground.getType().isOccluding() || (!above.isEmpty() && !above.isPassable())) return;

            above.setType(Material.AMETHYST_CLUSTER);
            activeMeteorLoc = above.getLocation();
            activeMeteorUntil = now + starfallActiveSeconds() * 1000L;
            starfallClaimed.clear();
            nextStarfallAt = now + starfallDelayMs();
            plugin.getConfig().set("mystery.starfall.next-at", nextStarfallAt);
            plugin.saveConfig();
            int activeMin = Math.max(1, starfallActiveSeconds() / 60);
            Bukkit.broadcastMessage("§b✦ [Знамение] §fНочное небо прорезал звёздный свет! "
                    + "Упавший кристалл будет светиться ещё " + activeMin + " мин. — ищите столб света.");
            for (Player online : Bukkit.getOnlinePlayers()) {
                online.playSound(online.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 0.7f);
            }
        }, 20L * 15, 20L * 5);
    }

    // --- Secret Items & Riddle Book ---

    public ItemStack createRiddleScroll(int index) {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK, 1);
        BookMeta meta = (BookMeta) book.getItemMeta();
        if (meta != null) {
            meta.setTitle("§5§lЗагадочный Свиток #" + index);
            meta.setAuthor("Древний Путник");
            String page = switch (index) {
                case 1 -> "§0§lТАЙНА ЗОЛОТОГО АЛТАРЯ\n\n«Когда четыре огня окружат чистое золото земли, и мудрость Книги коснётся его с четырьмя зелёными камнями — пустынный торговец явится на зов».";
                case 2 -> "§0§lТАЙНА ЧИСТОГО КОТЛА\n\n«В глубине воды или у тихого котла брось плод садов и зелёный камень в воду — и жажда превратится в живую влагу чуда».";
                case 3 -> "§0§lТАЙНА КОСТРА ДУШ\n\n«В чёрном святилище Отступника накорми синий огонь четырьмя кусками меди и плотью тьмы — и получишь Печать Тени».";
                default -> "§0§lТАЙНА МОНОЛИТА ВЕТРОВ\n\n«Среди забытых земель стоит столб из аметиста и камня. Встань на него и произнеси: \"Свет ведёт путника\" — и небо ответит».";
            };
            meta.setPages(page);
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "riddle_scroll_" + index);
            book.setItemMeta(meta);
        }
        plugin.applyItemVisuals(book, "riddle_scroll_" + index);
        return book;
    }

    public ItemStack createAncientCompass() {
        ItemStack item = new ItemStack(Material.COMPASS, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§b§lКомпас Древних");
            meta.setLore(Arrays.asList("§7Артефакт первооткрывателя.", "§eПКМ — указывает направление к тайнам мира!"));
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "ancient_compass");
            item.setItemMeta(meta);
        }
        plugin.applyItemVisuals(item, "ancient_compass");
        return item;
    }

    public ItemStack createShadowSeal() {
        ItemStack item = new ItemStack(Material.ECHO_SHARD, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§5§lПечать Тени");
            meta.setLore(Arrays.asList("§7Тайный артефакт Бездны.", "§cПКМ — невидимость на 12 сек (откат 3 мин)."));
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "shadow_seal");
            item.setItemMeta(meta);
        }
        plugin.applyItemVisuals(item, "shadow_seal");
        return item;
    }

    public ItemStack createStarfallSigil() {
        ItemStack item = new ItemStack(Material.NETHER_STAR, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§b§lЗвёздный Знак");
            meta.setLore(Arrays.asList(
                    "§7Осколок упавшей звезды, сохранивший свет.",
                    "§eПКМ — звёздный рывок и медленное падение.",
                    "§7Откат: 60 секунд."
            ));
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "starfall_sigil");
            item.setItemMeta(meta);
        }
        plugin.applyItemVisuals(item, "starfall_sigil");
        return item;
    }

    private ItemStack rollStarfallBonus() {
        return switch (random.nextInt(6)) {
            case 0 -> new ItemStack(Material.DIAMOND, 3 + random.nextInt(4));
            case 1 -> new ItemStack(Material.ANCIENT_DEBRIS, 1);
            case 2 -> new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, 1);
            case 3 -> new ItemStack(Material.AMETHYST_SHARD, 8 + random.nextInt(9));
            case 4 -> new ItemStack(Material.EXPERIENCE_BOTTLE, 8 + random.nextInt(9));
            default -> createStarfallBook();
        };
    }

    public ItemStack createStarfallBook() {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK, 1);
        ItemMeta meta = book.getItemMeta();
        if (meta instanceof EnchantmentStorageMeta esm) {
            Enchantment[] pool = {
                    Enchantment.SHARPNESS, Enchantment.PROTECTION, Enchantment.EFFICIENCY,
                    Enchantment.FORTUNE, Enchantment.MENDING, Enchantment.UNBREAKING
            };
            Enchantment enchantment = pool[random.nextInt(pool.length)];
            int level = enchantment.equals(Enchantment.MENDING) ? 1 : 3 + random.nextInt(2);
            esm.addStoredEnchant(enchantment, level, true);
            esm.setDisplayName("§b§lЗвёздный Фолиант");
            esm.setLore(Arrays.asList("§7Страница, опалённая светом звезды."));
            esm.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "star_tome");
            book.setItemMeta(esm);
        }
        plugin.applyItemVisuals(book, "star_tome");
        return book;
    }

    private void giveOrDrop(Player player, ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return;
        Map<Integer, ItemStack> left = player.getInventory().addItem(item);
        for (ItemStack stack : left.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), stack);
        }
    }

    private void claimStarfall(Player player) {
        if (activeMeteorLoc == null) return;
        if (!starfallClaimed.add(player.getUniqueId())) {
            player.sendActionBar("§7Ты уже принял дар этой звезды. Дождись следующей.");
            return;
        }
        Location loc = activeMeteorLoc.clone().add(0.5, 0.8, 0.5);
        player.getWorld().spawnParticle(Particle.END_ROD, loc, 60, 0.7, 0.9, 0.7, 0.06);
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.25f);

        giveOrDrop(player, createStarfallSigil());
        giveOrDrop(player, rollStarfallBonus());
        player.giveExpLevels(5 + random.nextInt(8));
        player.sendMessage("§b§l✦ [Звёздный дар] §fТы принял свет упавшей звезды: §bЗвёздный Знак§f, редкий дар и опыт.");

        boolean first = !plugin.getConfig().contains("discoveries.starfall");
        plugin.getConfig().set("discoveries_claimed." + player.getUniqueId() + ".starfall", true);
        if (first) {
            plugin.getConfig().set("discoveries.starfall.player", player.getName());
            plugin.getConfig().set("discoveries.starfall.title", "Звёздный Знак");
            Bukkit.broadcastMessage("§6§l✦ [ПЕРВООТКРЫВАТЕЛЬ!] §e" + player.getName()
                    + " §fпервым на сервере принял §bЗвёздный Знак§f!");
        }
        plugin.saveConfig();
    }

    // --- Discovery Hall of Fame ---

    private boolean hasClaimedDiscovery(Player player, String secretId) {
        return plugin.getConfig().getBoolean("discoveries_claimed." + player.getUniqueId() + "." + secretId, false);
    }

    void recordDiscovery(Player player, String secretId, String secretTitle, ItemStack reward) {
        String path = "discoveries." + secretId;
        boolean isFirstServer = !plugin.getConfig().contains(path);
        String playerClaimPath = "discoveries_claimed." + player.getUniqueId() + "." + secretId;
        boolean playerAlreadyClaimed = plugin.getConfig().getBoolean(playerClaimPath, false);

        if (isFirstServer) {
            plugin.getConfig().set(path + ".player", player.getName());
            plugin.getConfig().set(path + ".title", secretTitle);
            Bukkit.broadcastMessage("§6§l✦ [ПЕРВООТКРЫВАТЕЛЬ!] §e" + player.getName() + " §fпервым на сервере раскрыл тайну: §b" + secretTitle + "§f!");
            player.getWorld().strikeLightningEffect(player.getLocation());
        } else if (!playerAlreadyClaimed) {
            player.sendMessage("§b✦ [Чудо] §fТы впервые разгадал древний секрет «" + secretTitle + "»!");
        } else {
            player.sendMessage("§b✦ [Чудо] §7Ты уже получал дар этой тайны ранее.");
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.0f);
            return;
        }

        plugin.getConfig().set(playerClaimPath, true);
        plugin.saveConfig();
        giveOrDrop(player, reward);
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.1f);
        player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1.5, 0), 35, 0.7, 0.8, 0.7, 0.04);
    }

    // --- Commands: /guide & /discoveries ---

    public boolean handleCommand(CommandSender sender, Command command, String[] args) {
        if (!(sender instanceof Player player)) return true;
        String cmd = command.getName().toLowerCase();
        if (cmd.equals("guide")) {
            if (args.length > 0) {
                if (args[0].equalsIgnoreCase("road") || args[0].equalsIgnoreCase("дорога")) {
                    return handleRoadChronicle(player, args);
                }
                if (args[0].equalsIgnoreCase("book") || args[0].equalsIgnoreCase("книга")) {
                    giveEncyclopediaBook(player);
                    return true;
                }
                if (args[0].equals("1") || args[0].equals("2")) {
                    openGuideMenu(player, Integer.parseInt(args[0]));
                    return true;
                }
                String query = String.join(" ", args);
                ServerGuideCatalog.Topic topic = ServerGuideCatalog.findTopic(query);
                if (topic != null) {
                    sendGuideTopic(player, topic);
                    return true;
                }
                player.sendMessage("§e[Гид] §fТема «§e" + query + "§f» не найдена. Открой §f/guide §7или введи, напр.: §f/guide фермер§7, §f/guide ислам§7, §f/guide штурм§7, §f/guide доблесть§7, §f/guide долина§7.");
                return true;
            }
            openGuideMenu(player, 1);
            return true;
        }
        if (cmd.equals("discoveries")) {
            if (args.length != 0) {
                if (args.length != 1 || !(args[0].equalsIgnoreCase("me") || args[0].equalsIgnoreCase("я"))) return false;
                DiscoveryJournal.personal(id -> hasClaimedDiscovery(player, id)).forEach(player::sendMessage);
                return true;
            }
            player.sendMessage("§8§m----------------------------------------");
            player.sendMessage("§b§lЛетопись Первооткрывателей (Секреты мира)");
            for (int i = 0; i < DiscoveryJournal.SECRETS.size(); i++) {
                var secret = DiscoveryJournal.SECRETS.get(i);
                String path = "discoveries." + secret.id() + ".player";
                if (plugin.getConfig().contains(path)) {
                    player.sendMessage("§a✔ " + secret.title() + " §7— открыл §e" + plugin.getConfig().getString(path));
                } else {
                    player.sendMessage("§7? Тайна #" + (i + 1) + " — §8ещё не открыта никем...");
                }
            }
            player.sendMessage("§7Ищи загадочные свитки или изучай знаки в мире!");
            player.sendMessage("§8§m----------------------------------------");
            return true;
        }
        return false;
    }

    private boolean handleRoadChronicle(Player player, String[] args) {
        if (args.length > 2 || (args.length == 2
                && !(args[1].equalsIgnoreCase("claim") || args[1].equalsIgnoreCase("получить")))) return false;
        String claim = "road_chronicle_claimed." + player.getUniqueId();
        boolean already = plugin.getConfig().getBoolean(claim, false);
        java.util.function.Predicate<String> found = key -> hasClaimedDiscovery(player, key);
        int total = RoadChronicle.STOPS.size();
        int progress = RoadChronicle.progress(found);
        if (args.length == 2) {
            if (already) {
                player.sendMessage("§7Картографическая летопись за этот маршрут уже получена.");
            } else if (!RoadChronicle.claimable(found, false)) {
                player.sendMessage("§7В архиве ещё не хватает путевых записей (" + progress + "/" + total + "). Подсказки: §f/guide road§7.");
            } else if (!player.getInventory().addItem(createRoadChronicleBook()).isEmpty()) {
                player.sendMessage("§7Освободи одно место в инвентаре. Записи никуда не денутся.");
            } else {
                plugin.getConfig().set(claim, true);
                plugin.saveConfig();
                player.sendMessage("§6[Тарик] §fТри записи сложились в одну историю. Вот летопись старого обоза.");
            }
            return true;
        }

        player.sendMessage("§6§lДорога старого обоза §f(" + progress + "/" + total + ")");
        for (var stop : RoadChronicle.STOPS) {
            player.sendMessage(found.test(stop.key()) ? "§a✔ " + stop.name()
                    : "§7? " + stop.name() + " (§f" + stop.route() + "§7). " + stop.clue());
        }
        player.sendMessage(already ? "§7Летопись уже получена."
                : "§7Посети три места в любом порядке. В конце §f/guide road claim§7 выдаст книгу. Веру менять не нужно.");
        return true;
    }

    public ItemStack createRoadChronicleBook() {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        if (book.getItemMeta() instanceof BookMeta meta) {
            meta.setTitle("Дорога старого обоза");
            meta.setAuthor("Магистр Тарик");
            meta.addPage("Когда встала метель, дорогу больше нельзя было узнать по колее. "
                    + "Колбиджон перечитал накладную и заметил: в списке был лишний воз. "
                    + "Его не ограбили, его отправили по короткому обходу.");
            meta.addPage("У Серафима в ту ночь звонили в три колокола. "
                    + "Путники услышали их и нашли ночлег. До рассвета они поделили хлеб и не спорили, кто первым увидел свет.");
            meta.addPage("На карте Отступника обход шёл прямо через каменную стену. "
                    + "За её пределами не было ни воды, ни крова. На новой карте я пометил три вещи: вода, кров, припасы. "
                    + "Без людей, которые их оставляют, тракт так и остался бы линией на бумаге.");
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "road_chronicle");
            book.setItemMeta(meta);
        }
        plugin.applyItemVisuals(book, "road_chronicle");
        return book;
    }

    public ItemStack createEncyclopediaBook() {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK, 1);
        if (book.getItemMeta() instanceof BookMeta meta) {
            meta.setTitle("§6§lЭнциклопедия сервера");
            meta.setAuthor("Магистр Тарик");
            meta.setPages(ServerGuideCatalog.buildEncyclopediaPages());
            meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "server_encyclopedia");
            book.setItemMeta(meta);
        }
        return book;
    }

    private void giveEncyclopediaBook(Player player) {
        giveOrDrop(player, createEncyclopediaBook());
        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1.0f, 1.1f);
        player.sendMessage("§6[Гид] §fТы получил §eКнигу-Энциклопедию сервера §f(29 стр., все 28 разделов)! Также доступен поиск: §f/guide <слово>§7.");
    }

    public void sendGuideTopic(Player player, ServerGuideCatalog.Topic topic) {
        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.1f);
        player.sendMessage("§8§m----------------------------------------");
        player.sendMessage(topic.title() + " §8(/guide " + topic.id() + ")");
        for (String line : topic.lines()) {
            player.sendMessage(line);
        }
        // Clickable navigation buttons in chat (Paper Adventure API)
        net.kyori.adventure.text.TextComponent.Builder nav = net.kyori.adventure.text.Component.text()
                .append(net.kyori.adventure.text.Component.text("[📖 Меню Стр." + topic.page() + "]", net.kyori.adventure.text.format.NamedTextColor.GOLD)
                        .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/guide " + topic.page()))
                        .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(
                                net.kyori.adventure.text.Component.text("Вернуться на страницу " + topic.page() + " Энциклопедии /guide"))))
                .append(net.kyori.adventure.text.Component.text("  "));
        int otherPage = topic.page() == 1 ? 2 : 1;
        nav.append(net.kyori.adventure.text.Component.text("[📄 Стр." + otherPage + "]", net.kyori.adventure.text.format.NamedTextColor.YELLOW)
                        .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/guide " + otherPage))
                        .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(
                                net.kyori.adventure.text.Component.text("Открыть страницу " + otherPage + " Энциклопедии"))))
                .append(net.kyori.adventure.text.Component.text("  "));
        if (topic.quickCommand() != null && !topic.quickCommand().isBlank()) {
            nav.append(net.kyori.adventure.text.Component.text("[▶ /" + topic.quickCommand() + "]", net.kyori.adventure.text.format.NamedTextColor.GREEN)
                            .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/" + topic.quickCommand()))
                            .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(
                                    net.kyori.adventure.text.Component.text("Выполнить /" + topic.quickCommand()))))
                    .append(net.kyori.adventure.text.Component.text("  "));
        }
        nav.append(net.kyori.adventure.text.Component.text("[📚 Книга]", net.kyori.adventure.text.format.NamedTextColor.AQUA)
                .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/guide book"))
                .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(
                        net.kyori.adventure.text.Component.text("Получить 29-страничную Книгу-Энциклопедию в инвентарь"))));
        player.sendMessage(nav.build());
        player.sendMessage("§8§m----------------------------------------");
    }

    public void openGuideMenu(Player player) {
        openGuideMenu(player, 1);
    }

    public void openGuideMenu(Player player, int page) {
        int clamped = Math.max(1, Math.min(ServerGuideCatalog.TOTAL_PAGES, page));
        String title = GUIDE_MENU_TITLE + " §8(Стр. " + clamped + "/" + ServerGuideCatalog.TOTAL_PAGES + ")";
        Inventory inv = Bukkit.createInventory(new GuideMenuHolder(clamped), 54, title);
        ItemStack darkGlass = plugin.menuIcon(Material.BLACK_STAINED_GLASS_PANE, " ");
        ItemStack grayGlass = plugin.menuIcon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) {
            inv.setItem(i, (i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8) ? darkGlass : grayGlass);
        }

        String pageSubtitle = clamped == 1
                ? "§fСтр. 1: §eГорода, Штурмы, Жители, Долина и все 5 Религий"
                : "§fСтр. 2: §bНовый год, Зима, Пчёлы, Крафты, Мир, Лимбо и Моды";
        inv.setItem(4, plugin.menuIcon(Material.ENCHANTED_BOOK, "§6§lЭнциклопедия сервера (28 разделов)",
                pageSubtitle,
                "§eЛКМ по разделу §7— подробный пошаговый гайд в чат",
                "§aПКМ / Shift+Клик §7— открыть меню раздела (если есть)",
                "§7Поиск из чата: §f/guide <слово> §8(напр. /guide ислам)",
                "§7Живые вопросы: §bМагистр Тарик §8(«Тарик, ...» или Shift+ПКМ)"));

        for (ServerGuideCatalog.Topic topic : ServerGuideCatalog.topicsForPage(clamped)) {
            List<String> lore = new ArrayList<>();
            lore.add("§7" + topic.shortDesc());
            lore.add("");
            lore.add("§e▶ ЛКМ — подробный гайд (/guide " + topic.id() + ")");
            if (topic.quickCommand() != null && !topic.quickCommand().isBlank()) {
                lore.add("§a▶ ПКМ — сразу открыть /" + topic.quickCommand());
            }
            inv.setItem(topic.slot(), plugin.menuIcon(topic.icon(), topic.title(), lore.toArray(new String[0])));
        }

        // Bottom utility & pagination bar (row 5)
        if (clamped > 1) {
            inv.setItem(37, plugin.menuIcon(Material.ARROW, "§e◀ Страница 1",
                    "§7Города, Штурмы, Жители, Долина и все 5 Религий"));
        }
        inv.setItem(39, plugin.menuIcon(Material.PAPER, "§5§lВзять Свиток Загадки",
                "§7Случайная подсказка к 4 тайнам мира",
                "§e▶ Клик — взять Свиток Загадки"));
        inv.setItem(40, plugin.menuIcon(Material.WRITTEN_BOOK, "§6§lКнига-Энциклопедия (29 стр.)",
                "§7Все 28 разделов в одной книге в руках!",
                "§e▶ Клик — получить книгу (/guide book)"));
        inv.setItem(41, plugin.menuIcon(Material.COMPASS, "§a§lДорога Старого Обоза",
                "§7Сюжетный маршрут по древним постройкам",
                "§e▶ Клик — посмотреть прогресс (/guide road)"));
        if (clamped < ServerGuideCatalog.TOTAL_PAGES) {
            inv.setItem(43, plugin.menuIcon(Material.ARROW, "§eСтраница 2 ▶",
                    "§7Новый год, Дед Мороз, Зима, Пчёлы, Крафты, Мир, Лимбо и Моды"));
        }

        player.openInventory(inv);
    }

    @EventHandler
    public void onGuideDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof GuideMenuHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onGuideClick(org.bukkit.event.inventory.InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof GuideMenuHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= 54) return;

        ServerGuideCatalog.Topic topic = ServerGuideCatalog.byPageAndSlot(holder.page, slot);
        if (topic != null) {
            boolean openQuick = (event.isRightClick() || event.isShiftClick())
                    && topic.quickCommand() != null && !topic.quickCommand().isBlank();
            if (openQuick) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
                String qc = topic.quickCommand();
                if (qc.equals("city") && plugin.getCityMenuModule() != null) {
                    plugin.getCityMenuModule().openSmartMenu(player);
                } else if (qc.equals("religion") && plugin.getReligionModule() != null) {
                    plugin.getReligionModule().openReligionMenu(player);
                } else if (qc.equals("ny") && plugin.getNewYearModule() != null) {
                    plugin.getNewYearModule().openMainMenu(player);
                } else {
                    player.closeInventory();
                    player.performCommand(qc);
                }
            } else {
                player.closeInventory();
                sendGuideTopic(player, topic);
            }
            return;
        }

        switch (slot) {
            case 37 -> {
                if (holder.page > 1) {
                    player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.0f);
                    openGuideMenu(player, holder.page - 1);
                }
            }
            case 43 -> {
                if (holder.page < ServerGuideCatalog.TOTAL_PAGES) {
                    player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.15f);
                    openGuideMenu(player, holder.page + 1);
                }
            }
            case 39 -> {
                long now = System.currentTimeMillis();
                long last = scrollCooldown.getOrDefault(player.getUniqueId(), 0L);
                long scrollCd = plugin.getItemCooldownMs("riddle_scroll", 60.0);
                if (now - last < scrollCd) {
                    player.sendMessage("§5[Загадка] §eНовый свиток можно взять через §f" + Math.max(1L, (scrollCd - (now - last)) / 1000L) + " сек.");
                    return;
                }
                scrollCooldown.put(player.getUniqueId(), now);
                int idx = 1 + random.nextInt(4);
                giveOrDrop(player, createRiddleScroll(idx));
                player.closeInventory();
                player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1.0f, 1.0f);
                player.sendMessage("§5[Загадка] §fТы получил древний свиток. Разгадай тайну первым!");
            }
            case 40 -> {
                player.closeInventory();
                giveEncyclopediaBook(player);
            }
            case 41 -> {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.15f);
                player.closeInventory();
                player.performCommand("guide road");
            }
        }
    }

    // --- World Generation: Ancient Wind Monolith ---

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        if (!event.isNewChunk()) return;
        Chunk c = event.getChunk();
        World w = c.getWorld();
        if (w.getEnvironment() != World.Environment.NORMAL) return;

        int cx = (c.getX() << 4) + 8;
        int cz = (c.getZ() << 4) + 8;
        if (Math.hypot(cx - w.getSpawnLocation().getX(), cz - w.getSpawnLocation().getZ()) < 220) return;

        if (random.nextInt(135) == 0) {
            int y = StructureModule.findNaturalGroundY(w, cx, cz);
            if (y >= 62 && y <= 110) {
                Location loc = new Location(w, cx, y + 1, cz);
                for (Location m : monolithLocations) {
                    if (m.getWorld() != null && m.getWorld().equals(w) && m.distanceSquared(loc) < 400.0 * 400.0) {
                        return;
                    }
                }
                buildMonolith(loc);
                monolithLocations.add(loc);
                saveMonoliths();
            }
        }
    }

    private void buildMonolith(Location base) {
        World w = base.getWorld();
        if (w == null) return;
        int bx = base.getBlockX(), by = base.getBlockY(), bz = base.getBlockZ();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = -4; dy <= -2; dy++) {
                    Block below = w.getBlockAt(bx + dx, by + dy, bz + dz);
                    if (below.isPassable() || below.isLiquid()) {
                        below.setType(Material.SANDSTONE);
                    }
                }
                w.getBlockAt(bx + dx, by - 1, bz + dz).setType(Material.CHISELED_SANDSTONE);
                for (int dy = 0; dy <= 5; dy++) {
                    w.getBlockAt(bx + dx, by + dy, bz + dz).setType(Material.AIR);
                }
            }
        }
        w.getBlockAt(bx, by, bz).setType(Material.AMETHYST_BLOCK);
        w.getBlockAt(bx, by + 1, bz).setType(Material.CHISELED_SANDSTONE);
        w.getBlockAt(bx, by + 2, bz).setType(Material.AMETHYST_BLOCK);
        w.getBlockAt(bx, by + 3, bz).setType(Material.LODESTONE);

        Block signBlock = w.getBlockAt(bx, by, bz + 1);
        signBlock.setType(Material.OAK_SIGN);
        if (signBlock.getState() instanceof Sign sign) {
            sign.setLine(0, "§5Монолит Ветров");
            sign.setLine(1, "Произнеси:");
            sign.setLine(2, "Свет ведёт");
            sign.setLine(3, "путника");
            sign.setWaxed(true);
            sign.update();
        }
    }

    // --- Secret Triggers: Monolith Phrase, Well Miracle, Abyss Pact, Starfall ---

    @EventHandler(ignoreCancelled = true)
    public void onChatMystery(AsyncPlayerChatEvent event) {
        String lower = event.getMessage().toLowerCase();
        if (lower.contains("свет ведёт путника") || lower.contains("свет ведет путника")) {
            Player player = event.getPlayer();
            Bukkit.getScheduler().runTask(plugin, () -> {
                for (Location m : monolithLocations) {
                    if (m.getWorld() != null && m.getWorld().equals(player.getWorld()) && m.distanceSquared(player.getLocation()) <= 49.0) {
                        recordDiscovery(player, "monolith", "Монолит Ветров", createAncientCompass());
                        return;
                    }
                }
            });
        }
    }

    @EventHandler
    public void onDropOffering(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        Item dropped = event.getItemDrop();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!dropped.isValid() || !player.isOnline()) return;
            Location loc = dropped.getLocation();
            Block b = loc.getBlock();

            // Secret 2: Well Miracle (Emerald + Apple in water or near Cauldron)
            boolean nearWaterOrCauldron = isNearBlockType(b, Material.WATER, Material.CAULDRON, Material.WATER_CAULDRON);
            if (nearWaterOrCauldron) {
                Item emeraldItem = null, appleItem = null;
                for (Entity e : loc.getWorld().getNearbyEntities(loc, 2.5, 2.0, 2.5)) {
                    if (e instanceof Item it && it.isValid()) {
                        Material t = it.getItemStack().getType();
                        if (t == Material.EMERALD) emeraldItem = it;
                        if (t == Material.APPLE) appleItem = it;
                    }
                }
                if (emeraldItem != null && appleItem != null) {
                    if (hasClaimedDiscovery(player, "well_miracle")) {
                        player.sendMessage("§b✦ [Чудо] §7Ты уже получал дар этой тайны ранее.");
                        return;
                    }
                    consumeOne(emeraldItem);
                    consumeOne(appleItem);
                    recordDiscovery(player, "well_miracle", "Чудо Живой Воды", new ItemStack(Material.GOLDEN_APPLE, 2));
                    return;
                }
            }

            // Secret 3: Abyss Pact (4 Copper + 1 Rotten Flesh on Soul Campfire)
            if (isNearBlockType(b, Material.SOUL_CAMPFIRE)) {
                List<Item> copperItems = new ArrayList<>();
                int totalCopper = 0;
                Item fleshItem = null;
                for (Entity e : loc.getWorld().getNearbyEntities(loc, 2.5, 2.0, 2.5)) {
                    if (e instanceof Item it && it.isValid()) {
                        Material t = it.getItemStack().getType();
                        if (t == Material.COPPER_INGOT) {
                            copperItems.add(it);
                            totalCopper += it.getItemStack().getAmount();
                        }
                        if (t == Material.ROTTEN_FLESH) fleshItem = it;
                    }
                }
                if (totalCopper >= 4 && fleshItem != null) {
                    if (hasClaimedDiscovery(player, "abyss_pact")) {
                        player.sendMessage("§b✦ [Чудо] §7Ты уже получал дар этой тайны ранее.");
                        return;
                    }
                    int rem = 4;
                    for (Item copperItem : copperItems) {
                        if (rem <= 0) break;
                        ItemStack cs = copperItem.getItemStack();
                        int take = Math.min(rem, cs.getAmount());
                        if (take >= cs.getAmount()) copperItem.remove();
                        else { cs.setAmount(cs.getAmount() - take); copperItem.setItemStack(cs); }
                        rem -= take;
                    }
                    consumeOne(fleshItem);
                    recordDiscovery(player, "abyss_pact", "Тайный Договор Бездны", createShadowSeal());
                }
            }
        }, 35L);
    }

    private boolean isNearBlockType(Block center, Material... types) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Material m = center.getRelative(dx, dy, dz).getType();
                    for (Material target : types) {
                        if (m == target) return true;
                    }
                }
            }
        }
        return false;
    }

    private void consumeOne(Item it) {
        ItemStack s = it.getItemStack();
        if (s.getAmount() <= 1) it.remove();
        else {
            s.setAmount(s.getAmount() - 1);
            it.setItemStack(s);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMeteorBreak(BlockBreakEvent event) {
        if (activeMeteorLoc == null) return;
        Block b = event.getBlock();
        if (activeMeteorLoc.getWorld() != null && b.getWorld().equals(activeMeteorLoc.getWorld())
                && b.getX() == activeMeteorLoc.getBlockX()
                && b.getY() == activeMeteorLoc.getBlockY()
                && b.getZ() == activeMeteorLoc.getBlockZ()) {
            event.setCancelled(true);
            claimStarfall(event.getPlayer());
        }
    }

    @EventHandler
    public void onInteractMystery(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();

        // Starfall crystal claim
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null && activeMeteorLoc != null) {
            Block clickedBlock = event.getClickedBlock();
            if (activeMeteorLoc.getWorld() != null && clickedBlock.getWorld().equals(activeMeteorLoc.getWorld())
                    && clickedBlock.getX() == activeMeteorLoc.getBlockX()
                    && clickedBlock.getY() == activeMeteorLoc.getBlockY()
                    && clickedBlock.getZ() == activeMeteorLoc.getBlockZ()
                    && clickedBlock.getType() == Material.AMETHYST_CLUSTER) {
                event.setCancelled(true);
                claimStarfall(player);
                return;
            }
        }

        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        String tag = plugin.getSpecialTag(event.getItem());
        if ("starfall_sigil".equals(tag)) {
            if (event.getAction() != Action.RIGHT_CLICK_AIR) return;
            event.setCancelled(true);
            long now = System.currentTimeMillis();
            long last = starfallSigilCooldown.getOrDefault(player.getUniqueId(), 0L);
            long sigilCd = plugin.getItemCooldownMs("starfall_sigil", 60.0);
            if (now - last < sigilCd) {
                long left = (sigilCd - (now - last)) / 1000L;
                player.sendActionBar("§b✦ Звёздный Знак восстанавливается: §f" + Math.max(1L, left) + " сек.");
                return;
            }
            starfallSigilCooldown.put(player.getUniqueId(), now);
            Vector dir = player.getLocation().getDirection().clone().normalize().multiply(1.6);
            dir.setY(0.55);
            player.setVelocity(dir);
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 20 * 10, 0));
            player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 8, 1));
            player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation(), 40, 0.5, 0.6, 0.5, 0.08);
            player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 0.7f, 1.3f);
            player.sendActionBar("§b✦ Звёздный рывок!");
            return;
        }
        if ("ancient_compass".equals(tag)) {
            event.setCancelled(true);
            long now = System.currentTimeMillis();
            long compassCd = plugin.getItemCooldownMs("ancient_compass", 1.0);
            if (now - compassCooldown.getOrDefault(player.getUniqueId(), 0L) < compassCd) return;
            compassCooldown.put(player.getUniqueId(), now);

            Location target = (activeMeteorLoc != null && activeMeteorLoc.getWorld() != null && activeMeteorLoc.getWorld().equals(player.getWorld()))
                    ? activeMeteorLoc : null;
            if (target == null) {
                Location pLoc = player.getLocation();
                double bestSq = Double.MAX_VALUE;
                for (Location cand : Arrays.asList(
                        plugin.getStructureModule().findNearestTent(pLoc),
                        plugin.getStructureModule().findNearestShrine(pLoc),
                        plugin.getStructureModule().findNearestChapel(pLoc),
                        findNearestMonolith(pLoc))) {
                    if (cand != null && cand.getWorld() != null && cand.getWorld().equals(pLoc.getWorld())) {
                        double d = cand.distanceSquared(pLoc);
                        if (d < bestSq) {
                            bestSq = d;
                            target = cand;
                        }
                    }
                }
            }
            if (target != null && target.getWorld().equals(player.getWorld())) {
                player.setCompassTarget(target);
                player.sendActionBar("§b✦ Стрелка Компаса Древних дрогнула... (~" + Math.round(target.distance(player.getLocation())) + " м)");
            } else {
                player.sendActionBar("§7Вокруг пока тихо... Исследуй новые земли!");
            }
        } else if ("shadow_seal".equals(tag)) {
            event.setCancelled(true);
            long now = System.currentTimeMillis();
            long last = shadowSealCooldown.getOrDefault(player.getUniqueId(), 0L);
            long shadowSealCd = plugin.getItemCooldownMs("shadow_seal", 180.0);
            if (now - last < shadowSealCd) {
                player.sendActionBar("§5Перезарядка Печати Тени: " + Math.max(1L, (shadowSealCd - (now - last)) / 1000L) + " сек.");
                return;
            }
            shadowSealCooldown.put(player.getUniqueId(), now);
            player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 20 * 12, 0));
            player.getWorld().spawnParticle(Particle.SMOKE, player.getLocation().add(0, 1, 0), 25, 0.4, 0.5, 0.4, 0.03);
            player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 0.7f);
            player.sendMessage("§5[Печать Тени] §7Ты растворился в тенях на 12 секунд...");
        }
    }

    public Location findNearestMonolith(Location from) {
        if (from == null || from.getWorld() == null) return null;
        Location best = null;
        double bestSq = Double.MAX_VALUE;
        for (Location l : monolithLocations) {
            if (l.getWorld() != null && l.getWorld().equals(from.getWorld())) {
                double d = l.distanceSquared(from);
                if (d < bestSq) {
                    bestSq = d;
                    best = l;
                }
            }
        }
        return best;
    }
}
