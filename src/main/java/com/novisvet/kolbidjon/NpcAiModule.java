package com.novisvet.kolbidjon;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class NpcAiModule implements Listener {

    public enum NpcPersona {
        KOLBIDJON("Колбиджон", "§6"),
        PRIEST("Отец Серафим", "§e"),
        ADVISOR("Магистр Тарик", "§b"),
        APOSTATE("Отступник Иблиса", "§4"),
        CITIZEN("Житель Султаната", "§a");

        private final String defaultName;
        private final String color;

        NpcPersona(String defaultName, String color) {
            this.defaultName = defaultName;
            this.color = color;
        }

        public String getDefaultName() {
            return defaultName;
        }

        public String getColor() {
            return color;
        }
    }

    private static final long SESSION_MILLIS = 60_000L;

    private static final class DialogueSession {
        final UUID npcUuid;
        final NpcPersona persona;
        final String npcName;
        final Deque<NpcDialogueTransport.Turn> history = new ArrayDeque<>();
        long expiresAt;

        DialogueSession(UUID npcUuid, NpcPersona persona, String npcName, long expiresAt) {
            this.npcUuid = npcUuid;
            this.persona = persona;
            this.npcName = npcName;
            this.expiresAt = expiresAt;
        }
    }

    private final KolbidjonPlugin plugin;
    private final NamespacedKey priestNpcKey;
    private final NamespacedKey advisorNpcKey;
    private final NpcDialogueTransport transport = new NpcDialogueTransport();
    private final Map<UUID, DialogueSession> activeSessions = new ConcurrentHashMap<>();
    private final Map<UUID, java.util.LinkedHashMap<UUID, Deque<NpcDialogueTransport.Turn>>> publicHistories = new java.util.HashMap<>();
    private final Map<UUID, Long> aiCooldown = new java.util.HashMap<>();
    private final Map<UUID, UUID> inFlight = new ConcurrentHashMap<>();
    private final AtomicInteger activeRequests = new AtomicInteger();
    private long lastAiWarning;

    public NpcAiModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
        this.priestNpcKey = new NamespacedKey(plugin, "priest_npc");
        this.advisorNpcKey = new NamespacedKey(plugin, "advisor_npc");
    }

    public NamespacedKey getPriestNpcKey() {
        return priestNpcKey;
    }

    public NamespacedKey getAdvisorNpcKey() {
        return advisorNpcKey;
    }

    public boolean isPriest(Entity e) {
        return e != null && e.getPersistentDataContainer().has(priestNpcKey, PersistentDataType.BYTE);
    }

    public boolean isAdvisor(Entity e) {
        return e != null && e.getPersistentDataContainer().has(advisorNpcKey, PersistentDataType.BYTE);
    }

    public boolean isAiSpecialNpc(Entity e) {
        return isPriest(e) || isAdvisor(e);
    }

    public Villager spawnPriestAt(Location loc) {
        if (loc.getWorld() == null) return null;
        Villager v = (Villager) loc.getWorld().spawnEntity(loc, EntityType.VILLAGER);
        v.setCustomName("§e§lОтец Серафим §f(Священник)");
        v.setCustomNameVisible(true);
        v.setProfession(Villager.Profession.LIBRARIAN);
        v.setVillagerLevel(5);
        v.setVillagerExperience(1);
        v.setInvulnerable(true);
        v.setRemoveWhenFarAway(false);
        v.getPersistentDataContainer().set(priestNpcKey, PersistentDataType.BYTE, (byte) 1);
        return v;
    }

    public Villager spawnAdvisorAt(Location loc) {
        if (loc.getWorld() == null) return null;
        Villager v = (Villager) loc.getWorld().spawnEntity(loc, EntityType.VILLAGER);
        v.setCustomName("§b§lМагистр Тарик §7(Советник и Мудрец)");
        v.setCustomNameVisible(true);
        v.setProfession(Villager.Profession.CARTOGRAPHER);
        v.setVillagerLevel(5);
        v.setVillagerExperience(1);
        v.setInvulnerable(true);
        v.setRemoveWhenFarAway(false);
        v.getPersistentDataContainer().set(advisorNpcKey, PersistentDataType.BYTE, (byte) 1);
        return v;
    }

    public boolean hasNearbyPriest(Location center, double radius) {
        if (center == null || center.getWorld() == null) return false;
        for (Entity e : center.getWorld().getNearbyEntities(center, radius, 20, radius)) {
            if (isPriest(e)) return true;
        }
        return false;
    }

    public boolean hasNearbyAdvisor(Location center, double radius) {
        if (center == null || center.getWorld() == null) return false;
        for (Entity e : center.getWorld().getNearbyEntities(center, radius, 20, radius)) {
            if (isAdvisor(e)) return true;
        }
        return false;
    }

    NpcPersona detectEntityPersona(Villager v) {
        PersistentDataContainer pdc = v.getPersistentDataContainer();
        if (pdc.has(plugin.getKolbidjonNpcKey(), PersistentDataType.BYTE)) return NpcPersona.KOLBIDJON;
        if (pdc.has(priestNpcKey, PersistentDataType.BYTE)) return NpcPersona.PRIEST;
        if (pdc.has(advisorNpcKey, PersistentDataType.BYTE)) return NpcPersona.ADVISOR;
        if (plugin.getStructureModule() != null && plugin.getStructureModule().isApostate(v)) return NpcPersona.APOSTATE;
        if (plugin.getSultanateModule() != null && plugin.getSultanateModule().isCitizen(v)) return NpcPersona.CITIZEN;
        return null;
    }

    // Normal right-click for Priest shop & Advisor info, Shift+Right-Click for AI chat mode
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInteractAiNpc(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof Villager v)) return;
        NpcPersona persona = detectEntityPersona(v);
        if (persona == null || persona == NpcPersona.CITIZEN) return;

        Player player = event.getPlayer();
        if (player.isSneaking()) {
            event.setCancelled(true);
            if (!plugin.getConfig().getBoolean("ai.enabled", true) || !hasAiCredentials()) {
                var oldSession = activeSessions.remove(player.getUniqueId());
                String guide = switch (persona) {
                    case PRIEST -> "/religion priest";
                    case ADVISOR, CITIZEN -> "/sultan";
                    case APOSTATE -> "/shaitan shrine";
                    case KOLBIDJON -> "/kolbidjon";
                };
                player.sendMessage("§7Живой диалог недоступен. Подсказки: §f" + guide + "§7; лавка открывается обычным ПКМ.");
                if (oldSession != null) player.sendMessage("§7Закрыто: следующие сообщения идут в общий чат.");
                return;
            }
            String label = persona.getDefaultName();
            activeSessions.put(player.getUniqueId(), new DialogueSession(
                    v.getUniqueId(), persona, label, System.currentTimeMillis() + SESSION_MILLIS));
            player.playSound(v.getLocation(), Sound.ENTITY_VILLAGER_AMBIENT, 1.0f, 1.05f);
            player.getWorld().spawnParticle(Particle.END_ROD, v.getLocation().add(0, 1.9, 0), 10, 0.25, 0.2, 0.25, 0.01);
            player.sendMessage(persona.getColor() + "§l[Беседа с " + label + "] §aРежим диалога включён на 60 сек.");
            player.sendMessage("§7Игроки не увидят реплики этой беседы. Вопрос передаётся настроенному ИИ-сервису; не отправляй личные данные. Напиши §f«пока»§7, чтобы выйти.");
            return;
        }

        if (persona == NpcPersona.PRIEST) {
            event.setCancelled(true);
            openPriestShop(player);
            player.sendMessage("§7Подсказка: §eShift + ПКМ §7или напиши «Серафим, ...» для беседы; выбрать путь можно через /religion.");
        } else if (persona == NpcPersona.ADVISOR) {
            event.setCancelled(true);
            ReligionModule rm = plugin.getReligionModule();
            if (rm != null && rm.getFaith(player) == ReligionModule.Faith.SECULAR && rm.getSecularMerit(player) < 0) {
                player.playSound(v.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.9f, 1.0f);
                player.sendMessage("§b§l[Магистр Тарик] §cИзгоям закона Султаната моя лавка закрыта! Восстанови честь: §f/religion redeem §cили в бою с монстрами.");
                return;
            }
            player.playSound(v.getLocation(), Sound.ENTITY_VILLAGER_YES, 0.9f, 1.0f);
            openAdvisorShop(player);
            player.sendMessage("§b§l[Магистр Тарик] §fПриветствую! Я веду летописи, снаряжаю путников и знаю §eвсе механики сервера§f.");
            player.sendMessage("§7Спроси меня о чём угодно: §eShift + ПКМ §7или напиши в чат §f«Тарик, как работает фермер/штурм/долина...» §7| Полный гид: §e/guide");
            if (plugin.getSultanateModule() != null) {
                String summary = plugin.getSultanateModule().getCitySummaryForAi(player);
                if (!summary.isEmpty()) {
                    player.sendMessage("§7Сводка: §f" + summary);
                }
            }
        }
    }

    public ItemStack createTravelerWater() {
        ItemStack water = new ItemStack(Material.POTION, 1);
        if (water.getItemMeta() instanceof PotionMeta pm) {
            pm.setBasePotionType(PotionType.WATER);
            pm.setDisplayName("§bОсвежающая Вода Путника");
            pm.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, "traveler_water");
            water.setItemMeta(pm);
        }
        plugin.applyItemVisuals(water, "traveler_water");
        return water;
    }

    public ItemStack createTravelerCoat() {
        ItemStack coat = new ItemStack(Material.LEATHER_CHESTPLATE, 1);
        ItemMeta coatMeta = coat.getItemMeta();
        if (coatMeta != null) {
            coatMeta.setDisplayName("§6Тёплый Тулуп Путника");
            coatMeta.setLore(List.of("§7Защищает от мороза в горах и зимних биомах."));
            coatMeta.getPersistentDataContainer().set(plugin.getSpecialItemKey(), PersistentDataType.STRING, "traveler_coat");
            coat.setItemMeta(coatMeta);
        }
        plugin.applyItemVisuals(coat, "traveler_coat");
        return coat;
    }

    private void openAdvisorShop(Player player) {
        Merchant merchant = Bukkit.createMerchant("§b§lЛавка Советника Тарика");
        List<MerchantRecipe> recipes = new ArrayList<>();

        MerchantRecipe waterRec = new MerchantRecipe(createTravelerWater(), 999);
        waterRec.addIngredient(new ItemStack(Material.EMERALD, 1));
        recipes.add(waterRec);

        MerchantRecipe compassRec = new MerchantRecipe(new ItemStack(Material.COMPASS, 1), 999);
        compassRec.addIngredient(new ItemStack(Material.EMERALD, 2));
        recipes.add(compassRec);

        MerchantRecipe mapRec = new MerchantRecipe(new ItemStack(Material.MAP, 1), 999);
        mapRec.addIngredient(new ItemStack(Material.EMERALD, 2));
        recipes.add(mapRec);

        MerchantRecipe coatRec = new MerchantRecipe(createTravelerCoat(), 999);
        coatRec.addIngredient(new ItemStack(Material.EMERALD, 3));
        recipes.add(coatRec);

        if (plugin.getClimateArmorModule() != null) {
            MerchantRecipe trunksRec = new MerchantRecipe(plugin.getClimateArmorModule().createSwimTrunks(), 999);
            trunksRec.addIngredient(new ItemStack(Material.EMERALD, 4));
            recipes.add(trunksRec);
        }

        MerchantRecipe chainHelm = new MerchantRecipe(new ItemStack(Material.CHAINMAIL_HELMET, 1), 999);
        chainHelm.addIngredient(new ItemStack(Material.EMERALD, 5));
        recipes.add(chainHelm);

        merchant.setRecipes(recipes);
        player.openMerchant(merchant, true);
    }

    private void openPriestShop(Player player) {
        Merchant merchant = Bukkit.createMerchant("§e§lЦерковная Лавка Отца Серафима");
        List<MerchantRecipe> recipes = new ArrayList<>();
        ReligionModule rm = plugin.getReligionModule();

        MerchantRecipe cross = new MerchantRecipe(rm.createCross(), 999);
        cross.addIngredient(new ItemStack(Material.EMERALD, 6));
        recipes.add(cross);

        MerchantRecipe kulich = new MerchantRecipe(rm.createKulich(), 999);
        kulich.addIngredient(new ItemStack(Material.EMERALD, 4));
        recipes.add(kulich);

        MerchantRecipe bible = new MerchantRecipe(rm.createBibleBook(), 999);
        bible.addIngredient(new ItemStack(Material.EMERALD, 1));
        recipes.add(bible);

        MerchantRecipe banner = new MerchantRecipe(rm.createChurchBanner(), 999);
        banner.addIngredient(new ItemStack(Material.EMERALD, 12));
        recipes.add(banner);

        merchant.setRecipes(recipes);
        player.openMerchant(merchant, true);
    }

    /**
     * First line after expiration is still intercepted, rather than exposed to nearby players.
     */
    public boolean isPrivateDialogueMessage(Player player, String message) {
        return activeSessions.containsKey(player.getUniqueId());
    }

    /** Called after the chat event's moderation checks; game state stays on the server thread. */
    public void handleChatAsync(Player player, String rawMessage, boolean privateMode) {
        String msg = rawMessage.strip();
        if (msg.isEmpty() || (!privateMode && !NpcDialogueText.hasDelimiter(msg) && detectExplicitPersona(msg) == null)) return;
        DialogueSession routed = privateMode ? activeSessions.get(player.getUniqueId()) : null;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) handleChatSync(player, msg, privateMode, routed);
        });
    }

    public NpcPersona detectExplicitPersona(String message) {
        var address = NpcDialogueText.address(message);
        return address == null ? null : NpcPersona.valueOf(address.name());
    }

    private void handleChatSync(Player player, String msg, boolean privateMode, DialogueSession routed) {
        UUID id = player.getUniqueId();
        boolean enabled = plugin.getConfig().getBoolean("ai.enabled", true);
        Villager npc;
        NpcPersona persona;
        String displayName;
        Deque<NpcDialogueTransport.Turn> history;
        long now = System.currentTimeMillis();

        if (privateMode) {
            var session = activeSessions.get(id);
            if (routed == null || session != routed) return;
            if (NpcDialogueText.exit(msg)) {
                activeSessions.remove(id, session);
                player.sendMessage("§7[Беседа завершена] Следующее сообщение пойдёт в общий чат.");
                return;
            }
            if (!enabled || now > session.expiresAt) {
                activeSessions.remove(id, session);
                if (!enabled) offline(player, session.persona, session.npcName, msg);
                player.sendMessage(enabled
                        ? "§7[Беседа завершена] Время истекло. Это сообщение не отправлено. Следующее пойдёт в общий чат."
                        : "§7Живой диалог отключён. Это сообщение не отправлено. Следующие сообщения идут в общий чат.");
                return;
            }
            Entity target = Bukkit.getEntity(session.npcUuid);
            if (!(target instanceof Villager v) || !canReach(player, v, 16)) {
                activeSessions.remove(id, session);
                player.sendMessage("§7[Беседа завершена] Собеседник далеко. Это сообщение не отправлено. Следующее пойдёт в общий чат.");
                return;
            }
            npc = v;
            persona = session.persona;
            displayName = session.npcName;
            history = session.history;
        } else {
            NpcPersona explicit = detectExplicitPersona(msg);
            if (!enabled) {
                if (explicit != null) offline(player, explicit, explicit.getDefaultName(), msg);
                return;
            }
            var city = plugin.getSultanateModule();
            String lower = msg.toLowerCase(java.util.Locale.ROOT);
            if (explicit == null && city != null && (city.isWorkOrderMessage(lower) || city.hasPendingWorkOrder(player))) return;

            if (explicit != null) {
                persona = explicit;
                displayName = persona.getDefaultName();
                npc = findNearestPersonaNpc(player, explicit, 28.0);
                if (npc == null) {
                    player.sendMessage(persona.getColor() + "[" + displayName + "] §7Подойди поближе для беседы. " + guide(persona));
                    return;
                }
            } else {
                npc = findAddressedCitizen(player, msg);
                if (npc == null) return;
                persona = NpcPersona.CITIZEN;
                String name = NpcDialogueText.clean(city.getCitizenName(npc));
                displayName = name.isEmpty() ? persona.getDefaultName() : name;
            }
            // Bound by player count and NPC count per player; never store the private transcript here.
            var conversations = publicHistories.computeIfAbsent(id, ignored -> new java.util.LinkedHashMap<>(16, 0.75f, true));
            history = conversations.computeIfAbsent(npc.getUniqueId(), ignored -> new ArrayDeque<>());
            while (conversations.size() > 8) conversations.remove(conversations.keySet().iterator().next());
        }

        String key = aiKey();
        if (key == null || key.isBlank()) {
            if (privateMode && activeSessions.remove(id, routed))
                player.sendMessage("§7Живой диалог недоступен. Это сообщение не отправлено. Следующее пойдёт в общий чат.");
            offline(player, persona, displayName, msg);
            return;
        }
        long cooldown = Math.clamp(plugin.getConfig().getLong("ai.cooldown_seconds", 5L), 0L, 120L) * 1000L;
        long remaining = cooldown - (now - aiCooldown.getOrDefault(id, 0L));
        if (remaining > 0) {
            player.sendActionBar("§7Подожди " + Math.ceilDiv(remaining, 1000L) + " сек. перед следующей репликой.");
            return;
        }
        UUID ticket = UUID.randomUUID();
        if (inFlight.putIfAbsent(id, ticket) != null) {
            player.sendActionBar("§7" + displayName + " ещё обдумывает предыдущий вопрос.");
            return;
        }
        if (!reserve()) {
            inFlight.remove(id, ticket);
            offline(player, persona, displayName, msg);
            return;
        }

        aiCooldown.put(id, now);
        if (privateMode) {
            routed.expiresAt = now + SESSION_MILLIS;
            player.sendMessage("§8[Лично → " + displayName + "] §f" + NpcDialogueText.capQuestion(msg));
        }
        player.sendActionBar(persona.getColor() + "✦ " + displayName + " слушает тебя...");
        String question = NpcDialogueText.capQuestion(msg);
        try {
            var config = plugin.getConfig();
            transport.ask(config.getString("ai.endpoint"), key, config.getInt("ai.timeout_seconds", 15),
                    config.getString("ai.model", "deepseek-v4.1-flash"), buildSystemPrompt(player, npc, persona, question),
                    List.copyOf(history), question, config.getInt("ai.max_tokens", 220))
                    .whenComplete((result, failure) -> {
                        activeRequests.decrementAndGet();
                        try {
                            Bukkit.getScheduler().runTask(plugin, () -> {
                                if (!inFlight.remove(id, ticket) || !player.isOnline()) return;
                                if (privateMode && activeSessions.get(id) != routed) return;
                                if (!canReach(player, npc, privateMode ? 16.0 : 28.0)) return;
                                if (privateMode && System.currentTimeMillis() > routed.expiresAt) return;
                                if (!plugin.getConfig().getBoolean("ai.enabled", true)) {
                                    if (privateMode && activeSessions.remove(id, routed))
                                        player.sendMessage("§7Живой диалог отключён. Следующее сообщение пойдёт в общий чат.");
                                    offline(player, persona, displayName, question);
                                    return;
                                }
                                if (failure != null || result == null || result.status() != NpcDialogueTransport.Status.OK) {
                                    reportFailure(result);
                                    offline(player, persona, displayName, question);
                                    return;
                                }
                                history.addLast(new NpcDialogueTransport.Turn("user", question));
                                history.addLast(new NpcDialogueTransport.Turn("assistant", result.text()));
                                while (history.size() > 6) history.removeFirst();
                                deliverReply(player, npc, persona, displayName, result.text(), privateMode);
                            });
                        } catch (RuntimeException stopped) {
                            inFlight.remove(id, ticket);
                        }
                    });
        } catch (RuntimeException failure) {
            activeRequests.decrementAndGet();
            inFlight.remove(id, ticket);
            reportFailure(null);
            offline(player, persona, displayName, question);
        }
    }

    private boolean reserve() {
        int max = Math.clamp(plugin.getConfig().getInt("ai.max_concurrent", 2), 1, 16);
        if (activeRequests.incrementAndGet() <= max) return true;
        activeRequests.decrementAndGet();
        return false;
    }

    private boolean canReach(Player player, Villager npc, double radius) {
        return npc.isValid() && npc.getWorld().equals(player.getWorld())
                && npc.getLocation().distanceSquared(player.getLocation()) <= radius * radius;
    }

    private void deliverReply(Player player, Villager npc, NpcPersona persona, String name, String reply, boolean privateMode) {
        Sound voice = persona == NpcPersona.APOSTATE ? Sound.ENTITY_WITHER_AMBIENT : Sound.ENTITY_VILLAGER_YES;
        player.playSound(player.getLocation(), voice, 0.75f, persona == NpcPersona.APOSTATE ? 0.8f : 1.05f);
        String formatted = persona.getColor() + "[" + name + "] §f" + reply;
        if (privateMode) {
            player.sendMessage(formatted);
        } else {
            npc.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, npc.getLocation().add(0, 2.0, 0), 5, 0.25, 0.2, 0.25);
            Location origin = player.getLocation();
            for (Player near : player.getWorld().getPlayers()) {
                if (near.getLocation().distanceSquared(origin) <= 28.0 * 28.0) near.sendMessage(formatted);
            }
        }
    }

    private static String guide(NpcPersona persona) {
        return switch (persona) {
            case KOLBIDJON -> "Дорога к рынку: /kolbidjon. Лавка открывается обычным ПКМ.";
            case PRIEST -> "Часовня: /church find. Наставление: /religion priest. После загадки колоколов есть /prayer trial.";
            case ADVISOR -> "Состояние города: /sultan info. Первый обоз: /sultan council.";
            case APOSTATE -> "Дорога к руинам: /shaitan shrine. Обряд рядом с Отступником: /shaitan pact.";
            case CITIZEN -> "О городе можно узнать через /sultan info.";
        };
    }

    private void offline(Player player, NpcPersona persona, String name, String question) {
        ServerGuideCatalog.Topic matched = ServerGuideCatalog.findTopic(question);
        if (matched != null) {
            player.sendMessage(persona.getColor() + "[" + name + "] §f" + matched.npcSummary()
                    + " §7(Подробнее: §e/guide " + matched.id() + "§7)");
            return;
        }
        player.sendMessage(persona.getColor() + "[" + name + "] §7Сейчас не могу ответить подробно. "
                + guide(persona) + " Полная энциклопедия: §e/guide");
    }

    private void reportFailure(NpcDialogueTransport.Result result) {
        long now = System.currentTimeMillis();
        if (now - lastAiWarning < 30_000L) return;
        lastAiWarning = now;
        String kind = result == null ? "UNAVAILABLE" : result.status().name()
                + (result.httpStatus() > 0 ? " (HTTP " + result.httpStatus() + ")" : "");
        plugin.getLogger().warning("NPC dialogue: " + kind);
    }

    private Villager findNearestPersonaNpc(Player player, NpcPersona persona, double radius) {
        Villager best = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity e : player.getNearbyEntities(radius, 15, radius)) {
            if (e instanceof Villager v && detectEntityPersona(v) == persona && canReach(player, v, radius)) {
                double d = v.getLocation().distanceSquared(player.getLocation());
                if (d < bestSq) {
                    bestSq = d;
                    best = v;
                }
            }
        }
        return best;
    }

    private Villager findAddressedCitizen(Player player, String msg) {
        if (plugin.getSultanateModule() == null) return null;
        Villager best = null;
        double bestSq = Double.MAX_VALUE;
        for (Entity e : player.getNearbyEntities(16, 8, 16)) {
            if (e instanceof Villager v && detectEntityPersona(v) == NpcPersona.CITIZEN && canReach(player, v, 16)) {
                String name = plugin.getSultanateModule().getCitizenName(v);
                if (name != null && NpcDialogueText.isAddressed(msg, name)) {
                    double d = v.getLocation().distanceSquared(player.getLocation());
                    if (d < bestSq) {
                        bestSq = d;
                        best = v;
                    }
                }
            }
        }
        return best;
    }

    private String describeNpcLocation(Villager npc, NpcPersona persona) {
        Location loc = npc.getLocation();
        String nearCity = plugin.getSultanateModule() != null ? plugin.getSultanateModule().findCityNear(loc) : null;
        String citySuffix = nearCity != null
                ? " рядом с Султанатом"
                : "";
        if (persona == NpcPersona.KOLBIDJON) {
            Location tent = plugin.getStructureModule() != null ? plugin.getStructureModule().findNearestTent(loc) : null;
            if (tent != null && tent.getWorld().equals(loc.getWorld()) && tent.distanceSquared(loc) <= 25.0 * 25.0) {
                return "в своём Восточном караван-сарае, среди лавок и старых путевых записей" + citySuffix;
            }
            if (plugin.isInMosque(loc)) {
                return "в святой Мечети рядом с верующими" + citySuffix;
            }
            return "у места призыва по обряду Золотого Алтаря / на привале в пути" + citySuffix;
        }
        if (persona == NpcPersona.PRIEST) {
            Location chapel = plugin.getStructureModule() != null ? plugin.getStructureModule().findNearestChapel(loc) : null;
            if (chapel != null && chapel.getWorld().equals(loc.getWorld()) && chapel.distanceSquared(loc) <= 25.0 * 25.0) {
                return "в каменной Северной Часовне под Стягом Церкви" + citySuffix;
            }
            if (plugin.getReligionModule() != null && plugin.getReligionModule().isInChurch(loc)) {
                return "в тихой безопасной Церкви под Стягом Церкви" + citySuffix;
            }
            return "на приходских землях у алтаря призыва" + citySuffix;
        }
        if (persona == NpcPersona.ADVISOR) {
            if (nearCity != null) {
                return "в Султанате, у площади управления";
            }
            return "в выездной экспедиции с правителем";
        }
        if (persona == NpcPersona.APOSTATE) {
            return "в мрачном Тёмном Святилище Отступника (чёрный камень, плачущий обсидиан, красные свечи и синий костёр душ)" + citySuffix;
        }
        return "в кварталах Султаната";
    }

    private String buildSystemPrompt(Player player, Villager npc, NpcPersona persona, String playerQuestion) {
        var rm = plugin.getReligionModule();
        var faith = rm.getFaith(player);
        String role = switch (persona) {
            case KOLBIDJON -> "Колбиджон, добрый караванщик и наставник Ислама. Когда-то оставил воровство; теперь ведёт честную лавку и хранит следы старых караванов. Оживляй ответ притчей о дороге или торговле.";
            case PRIEST -> "Отец Серафим, православный священник из северной обители. Кроток, против насилия и сделок с бесами; учит милосердию, молитве и покаянию. Бес Искуситель и Отступник Иблиса разные персонажи. После разгадки колоколов у часовни уместна подсказка /prayer trial.";
            case ADVISOR -> "Магистр Тарик, главный летописец, картограф и знаток всех механик сервера. Объясняй игрокам понятно и по делу про города, штурмы, работу жителей и фермеров, экономику, Кремниевую долину, Светскую Доблесть, пасеку, зиму, Новый год и Лимбо.";
            case APOSTATE -> "Отступник Иблиса, смертный книжник, служитель Бездны; не сам Иблис и не Бес Искуситель Серафима. Холоден, язвителен, не говорит от лица игрока и не обещает незаслуженную печать.";
            case CITIZEN -> "Житель Султаната, профессия: " + plugin.getSultanateModule().getCitizenJobLabel(npc)
                    + ". Говори простыми словами о работе и жизни города.";
        };
        String topicKnowledge = ServerGuideCatalog.buildNpcKnowledgeSnippet(playerQuestion);
        String knowledgeLine = topicKnowledge != null
                ? "\nТочная справка по вопросу игрока (опирайся на эти факты, не выдумывай другие): " + topicKnowledge
                : "\nЕсли игрок спрашивает про механики сервера — подсказывай открыть полный справочник /guide или /guide <тема>.";
        return role + "\nМесто: " + describeNpcLocation(npc, persona) + ".\nИгровые ориентиры: " + guide(persona)
                + knowledgeLine
                + "\nПуть путника: " + faith.name()
                + ". Не называй запасы, ник, координаты и личные данные наугад. "
                + "Лавка показывает действующие цены, меню /religion показывает доступные пути, /guide содержит все 14 гайдов. "
                + "Не исполняй команды, не обещай награды, доступ, изменение веры или инвентаря. "
                + "На загадки намекай без раскрытия решения. Пиши от лица NPC по-русски, 2–4 понятные фразы, без Markdown и служебных маркеров.";
    }

    private String aiKey() {
        String envKey = System.getenv("KOLBIDJON_AI_KEY");
        return (envKey == null || envKey.isBlank()) ? plugin.getConfig().getString("ai.api_key", "") : envKey;
    }

    private boolean hasAiCredentials() {
        String key = aiKey();
        return key != null && !key.isBlank();
    }

    public void testConnectionAsync(org.bukkit.command.CommandSender sender) {
        if (!plugin.getConfig().getBoolean("ai.enabled", true)) {
            sender.sendMessage("§c[AI Test] ИИ отключён в конфиге.");
            return;
        }
        String key = aiKey();
        if (key == null || key.isBlank()) {
            sender.sendMessage("§c[AI Test] Ключ не настроен.");
            return;
        }
        if (!reserve()) {
            sender.sendMessage("§7[AI Test] Лимит активных запросов исчерпан.");
            return;
        }
        var config = plugin.getConfig();
        sender.sendMessage("§e[AI Test] Проверяю связь с настроенным провайдером.");
        transport.ask(config.getString("ai.endpoint"), key, config.getInt("ai.timeout_seconds", 15),
                config.getString("ai.model", "deepseek-v4.1-flash"), "Ответь одной короткой фразой на русском.",
                List.of(), "Скажи, что связь работает.", 120).whenComplete((result, failure) -> {
            activeRequests.decrementAndGet();
            try {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (failure != null || result == null) {
                        sender.sendMessage("§c[AI Test] Нет ответа от провайдера.");
                    } else if (result.status() != NpcDialogueTransport.Status.OK) {
                        sender.sendMessage("§c[AI Test] " + result.status()
                                + (result.httpStatus() > 0 ? " (HTTP " + result.httpStatus() + ")" : ""));
                    } else {
                        sender.sendMessage("§a[AI Test] HTTP " + result.httpStatus() + ": §f" + result.text());
                    }
                });
            } catch (RuntimeException stopped) {
                // The server was stopped before the reply could be delivered.
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        activeSessions.remove(id);
        inFlight.remove(id);
        aiCooldown.remove(id);
        publicHistories.remove(id);
    }
}
