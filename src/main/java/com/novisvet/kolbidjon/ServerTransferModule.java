package com.novisvet.kolbidjon;

import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.scheduler.BukkitTask;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Безопасный перезапуск сервера с бесшовным перебросом игроков на лимбо-сервер (Transfer Packets),
 * ежедневным авторестартом по расписанию, защитой от падения TPS и межсерверным чатом (nsk1 <-> hi4).
 */
public class ServerTransferModule implements Listener {

    public enum RestartVoteChoice {
        DELAY,
        CANCEL
    }

    public static final int DEFAULT_ONLINE_RESTART_SECONDS = 180;
    public static final int VOTE_DELAY_SECONDS = 300;
    public static final int MAX_VOTE_DELAYS = 3;

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd.MM HH:mm");
    private static final DateTimeFormatter SLOT_KEY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
    private static final long MIN_AUTO_RESTART_UPTIME_MS = 120_000L;

    private final KolbidjonPlugin plugin;
    private final long startedAtMs = System.currentTimeMillis();
    private BukkitTask schedulerTask;
    private BukkitTask countdownTask;
    private BukkitTask shutdownTask;
    private ScheduledExecutorService heartbeatExecutor;
    private BossBar restartBar;

    private volatile boolean restartInProgress = false;
    private volatile int remainingSeconds = 0;
    private volatile int totalSeconds = 0;
    private volatile String restartReason = "";
    private volatile boolean shuttingDown = false;
    private int consecutiveLowTps = 0;
    private ZonedDateTime lastTriggeredSlot = null;
    private final Map<UUID, RestartVoteChoice> restartVotes = new HashMap<>();
    private int voteDelaysUsed = 0;

    public ServerTransferModule(KolbidjonPlugin plugin) {
        this.plugin = plugin;
    }

    // ==================== Pure testable helpers ====================

    public static boolean shouldAnnounceSecond(int seconds) {
        if (seconds <= 0) return false;
        return seconds == 300 || seconds == 180 || seconds == 120 || seconds == 60
                || seconds == 30 || seconds == 15 || seconds == 10 || seconds <= 5;
    }

    public static String formatCountdown(int seconds) {
        int safe = Math.max(0, seconds);
        int mins = safe / 60;
        int secs = safe % 60;
        if (mins > 0 && secs == 0) {
            return mins + " мин";
        }
        if (mins > 0) {
            return mins + " мин " + secs + " сек";
        }
        return secs + " сек";
    }

    public static int parseRestartSeconds(String arg, int defaultSeconds, int onlineCount) {
        if (arg == null || arg.isBlank()) {
            return onlineCount <= 0 ? 3 : Math.max(3, defaultSeconds);
        }
        String norm = arg.trim().toLowerCase(Locale.ROOT);
        if (norm.equals("now") || norm.equals("сейчас") || norm.equals("fast")) {
            return 3;
        }
        try {
            if (norm.endsWith("m") || norm.endsWith("м")) {
                int mins = Integer.parseInt(norm.substring(0, norm.length() - 1));
                return mins > 0 ? mins * 60 : -1;
            }
            if (norm.endsWith("s") || norm.endsWith("с")) {
                int secs = Integer.parseInt(norm.substring(0, norm.length() - 1));
                return secs > 0 ? secs : -1;
            }
            int secs = Integer.parseInt(norm);
            return secs > 0 ? secs : -1;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    public static boolean isValidLimboTarget(String host, int port) {
        return host != null && !host.isBlank() && port >= 1 && port <= 65535;
    }

    public static RestartVoteChoice parseVoteChoice(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "delay", "перенести", "позже", "сдвинуть", "+5", "5m", "5м" -> RestartVoteChoice.DELAY;
            case "cancel", "отмена", "отменить", "нет", "stop" -> RestartVoteChoice.CANCEL;
            default -> null;
        };
    }

    public static int requiredRestartVotes(int onlineCount) {
        if (onlineCount <= 1) return 1;
        return (onlineCount / 2) + 1;
    }

    public static boolean hasVotePassed(int votes, int onlineCount) {
        return votes >= requiredRestartVotes(onlineCount);
    }

    public static ZonedDateTime nextScheduledRestart(List<String> times, ZoneId zone, ZonedDateTime now) {
        if (times == null || times.isEmpty() || zone == null || now == null) {
            return null;
        }
        ZonedDateTime best = null;
        for (String raw : times) {
            if (raw == null || raw.isBlank()) continue;
            try {
                LocalTime lt = LocalTime.parse(raw.trim(), TIME_FMT);
                ZonedDateTime candidate = now.withHour(lt.getHour()).withMinute(lt.getMinute()).withSecond(0).withNano(0);
                if (!candidate.isAfter(now)) {
                    candidate = candidate.plusDays(1);
                }
                if (best == null || candidate.isBefore(best)) {
                    best = candidate;
                }
            } catch (Exception ignored) {
            }
        }
        return best;
    }

    public static boolean shouldStartAutoRestart(ZonedDateTime now, ZonedDateTime target, int countdownSeconds) {
        if (now == null || target == null) return false;
        long diff = Duration.between(now, target).getSeconds();
        return diff <= Math.max(5, countdownSeconds) && diff >= 0;
    }

    public static String formatSlotKey(ZonedDateTime target) {
        return target == null ? "" : target.format(SLOT_KEY_FMT);
    }

    public static boolean canTriggerAutoRestartSlot(String candidateSlotKey, String lastPersistedSlotKey, long uptimeMs) {
        if (candidateSlotKey == null || candidateSlotKey.isBlank()) return false;
        if (uptimeMs < MIN_AUTO_RESTART_UPTIME_MS) return false;
        return !candidateSlotKey.equals(lastPersistedSlotKey);
    }

    public static String buildHeartbeatHost(String state, String token, String limboHost) {
        String safeState = (state == null || state.isBlank()) ? "ok" : state.trim().toLowerCase(Locale.ROOT);
        String safeToken = (token == null || token.isBlank()) ? "kolbidjon-hb-2026" : token.trim();
        String safeHost = (limboHost == null || limboHost.isBlank()) ? "hi4.qwertyx.host" : limboHost.trim();
        return "hb-" + safeState + "-" + safeToken + "." + safeHost;
    }

    public static String encodeCrossChatHost(String token, String senderName, String message) {
        String safeTok = (token == null || token.isBlank()) ? "kolbidjon-hb-2026" : token.trim();
        String prefix = "xc." + safeTok + ".";
        String safeSender = senderName == null ? "?" : senderName.replace("\n", " ").trim();
        String safeMsg = message == null ? "" : message.replace("\n", " ").trim();
        int maxRawBytes = Math.max(24, ((252 - prefix.length()) / 4) * 3);
        String combined = safeSender + "\n" + safeMsg;
        byte[] raw = combined.getBytes(StandardCharsets.UTF_8);
        if (raw.length > maxRawBytes) {
            // Аккуратно обрезаем по символам, чтобы не сломать UTF-8 кириллицу
            StringBuilder sb = new StringBuilder(safeSender).append('\n');
            int budget = Math.max(8, maxRawBytes - (safeSender + "\n…").getBytes(StandardCharsets.UTF_8).length);
            int used = 0;
            for (int i = 0; i < safeMsg.length(); i++) {
                char ch = safeMsg.charAt(i);
                int clen = String.valueOf(ch).getBytes(StandardCharsets.UTF_8).length;
                if (used + clen > budget) break;
                sb.append(ch);
                used += clen;
            }
            sb.append('…');
            raw = sb.toString().getBytes(StandardCharsets.UTF_8);
        }
        return prefix + Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }

    public static String[] decodeCrossChatHost(String virtualHost, String token) {
        if (virtualHost == null || token == null || token.isBlank()) return null;
        String prefix = "xc." + token.trim() + ".";
        if (!virtualHost.startsWith(prefix)) return null;
        String b64 = virtualHost.substring(prefix.length());
        if (b64.isEmpty()) return null;
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(b64), StandardCharsets.UTF_8);
            int nl = decoded.indexOf('\n');
            if (nl <= 0 || nl >= decoded.length() - 1) return null;
            return new String[]{decoded.substring(0, nl), decoded.substring(nl + 1)};
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChatForward(AsyncPlayerChatEvent event) {
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("transfer.cross-chat.enabled", true)) return;
        String host = cfg.getString("transfer.limbo-host", "hi4.qwertyx.host");
        int port = cfg.getInt("transfer.limbo-port", 27696);
        if (!isValidLimboTarget(host, port)) return;
        String token = cfg.getString("transfer.heartbeat-token", "kolbidjon-hb-2026");
        String encodedHost = encodeCrossChatHost(token, event.getPlayer().getName(), event.getMessage());
        byte[] packet = buildSlpHandshakePacket(encodedHost, port);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(host, port), 1800);
                socket.setSoTimeout(1200);
                OutputStream out = socket.getOutputStream();
                out.write(packet);
                out.flush();
                socket.getInputStream().read();
            } catch (Throwable ignored) {
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onIncomingCrossChat(PaperServerListPingEvent event) {
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("transfer.cross-chat.enabled", true)) return;
        InetSocketAddress vh = event.getClient().getVirtualHost();
        if (vh == null) return;
        String token = cfg.getString("transfer.heartbeat-token", "kolbidjon-hb-2026");
        String[] pair = decodeCrossChatHost(vh.getHostString(), token);
        if (pair == null) return;
        String formatted = "§8[§6Лимбо§8] §e" + pair[0] + "§7: §f" + pair[1];
        Bukkit.getScheduler().runTask(plugin, () -> Bukkit.broadcastMessage(formatted));
    }

    private static void writeVarInt(ByteArrayOutputStream out, int value) {
        int v = value;
        while ((v & 0xFFFFFF80) != 0) {
            out.write((v & 0x7F) | 0x80);
            v >>>= 7;
        }
        out.write(v & 0x7F);
    }

    public static byte[] buildSlpHandshakePacket(String virtualHost, int port) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        writeVarInt(body, 0x00); // Handshake
        writeVarInt(body, 770);  // Protocol
        byte[] hb = virtualHost.getBytes(StandardCharsets.UTF_8);
        writeVarInt(body, hb.length);
        body.write(hb, 0, hb.length);
        body.write((port >>> 8) & 0xFF);
        body.write(port & 0xFF);
        writeVarInt(body, 1); // Next state = Status

        byte[] payload = body.toByteArray();
        ByteArrayOutputStream packet = new ByteArrayOutputStream(payload.length + 8);
        writeVarInt(packet, payload.length);
        packet.write(payload, 0, payload.length);
        // Status Request packet (len=1, id=0x00)
        packet.write(0x01);
        packet.write(0x00);
        return packet.toByteArray();
    }

    private void sendHeartbeatNow(String state) {
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("transfer.enabled", true)) return;
        String host = cfg.getString("transfer.limbo-host", "hi4.qwertyx.host");
        int port = cfg.getInt("transfer.limbo-port", 27696);
        if (!isValidLimboTarget(host, port)) return;
        String token = cfg.getString("transfer.heartbeat-token", "kolbidjon-hb-2026");
        String virtualHost = buildHeartbeatHost(state, token, host);
        byte[] packet = buildSlpHandshakePacket(virtualHost, port);
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 2000);
            socket.setSoTimeout(1500);
            OutputStream out = socket.getOutputStream();
            out.write(packet);
            out.flush();
            // Читаем хотя бы 1 байт ответа, чтобы Paper успел обработать PaperServerListPingEvent
            socket.getInputStream().read();
        } catch (Throwable ignored) {
        }
    }

    // ==================== Lifecycle ====================

    public void startTasks() {
        stopTasks();
        // Проверка расписания авторестарта и CrashGuard каждые 10 секунд (200 тиков)
        schedulerTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickMonitor, 200L, 200L);
        // Запускаем heartbeat только ЧЕРЕЗ 5 сек после полного запуска мира/фаервола хостинга (100 тиков),
        // чтобы лимбо не возвращало игроков раньше, чем порт реально откроется!
        int hbSec = Math.max(2, plugin.getConfig().getInt("transfer.heartbeat-interval-seconds", 4));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (shuttingDown || !plugin.isEnabled()) return;
            heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "Kolbidjon-LimboHeartbeat");
                t.setDaemon(true);
                return t;
            });
            heartbeatExecutor.scheduleAtFixedRate(() -> {
                if (!shuttingDown) {
                    sendHeartbeatNow("ok");
                }
            }, 2, hbSec, TimeUnit.SECONDS);
        }, 100L);
    }

    public void stopTasks() {
        if (schedulerTask != null) {
            schedulerTask.cancel();
            schedulerTask = null;
        }
        if (heartbeatExecutor != null) {
            heartbeatExecutor.shutdownNow();
            heartbeatExecutor = null;
        }
        cancelCountdownInternal();
    }

    public void handleOnDisable() {
        stopTasks();
        sendHeartbeatNow("down");
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("transfer.enabled", true)) return;
        if (!cfg.getBoolean("transfer.transfer-on-disable", true)) return;
        if (shuttingDown) return; // Уже перевели игроков в executeSafeShutdown

        String host = cfg.getString("transfer.limbo-host", "hi4.qwertyx.host");
        int port = cfg.getInt("transfer.limbo-port", 27696);
        if (!isValidLimboTarget(host, port)) return;

        int count = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            try {
                p.sendMessage("§e⚡ Сервер выключается — перекидываем вас в паркур-лобби!");
                p.transfer(host, port);
                count++;
            } catch (Throwable ignored) {
            }
        }
        if (count > 0) {
            plugin.getLogger().info("[Transfer] Emergency onDisable transfer sent for " + count + " player(s) -> " + host + ":" + port);
        }
    }

    private void tickMonitor() {
        if (restartInProgress || shuttingDown) {
            return;
        }
        FileConfiguration cfg = plugin.getConfig();

        // 1. Авторестарт по расписанию (с защитой от повторного срабатывания после рестарта и 2-мин аптаймом)
        long uptimeMs = System.currentTimeMillis() - startedAtMs;
        if (cfg.getBoolean("transfer.auto-restart.enabled", true)) {
            ZoneId zone = resolveZone(cfg.getString("transfer.auto-restart.time-zone", "Europe/Moscow"));
            List<String> times = cfg.getStringList("transfer.auto-restart.times");
            int countdown = Math.max(15, cfg.getInt("transfer.auto-restart.countdown-seconds", 300));
            ZonedDateTime now = ZonedDateTime.now(zone);
            ZonedDateTime next = nextScheduledRestart(times, zone, now);
            String slotKey = formatSlotKey(next);
            String persistedSlot = cfg.getString("transfer.auto-restart.last-triggered-slot", "");
            if (next != null
                    && !next.equals(lastTriggeredSlot)
                    && canTriggerAutoRestartSlot(slotKey, persistedSlot, uptimeMs)
                    && shouldStartAutoRestart(now, next, countdown)) {
                lastTriggeredSlot = next;
                cfg.set("transfer.auto-restart.last-triggered-slot", slotKey);
                plugin.saveConfig();
                int secs = Bukkit.getOnlinePlayers().isEmpty() ? 5 : (int) Math.max(10, Duration.between(now, next).getSeconds());
                startRestartCountdown(secs, "Плановый авторестарт", null);
                return;
            }
        }

        // 2. CrashGuard — следит за критическим падением TPS (только после 2 мин работы)
        if (uptimeMs >= MIN_AUTO_RESTART_UPTIME_MS && cfg.getBoolean("transfer.crash-guard.enabled", true)) {
            double threshold = cfg.getDouble("transfer.crash-guard.low-tps-threshold", 4.0);
            int maxChecks = Math.max(3, cfg.getInt("transfer.crash-guard.low-tps-checks", 6));
            try {
                double[] tps = Bukkit.getTPS();
                if (tps.length > 0 && tps[0] < threshold) {
                    consecutiveLowTps++;
                    plugin.getLogger().warning(String.format(Locale.US,
                            "[CrashGuard] Критически низкий TPS: %.2f (%d/%d)", tps[0], consecutiveLowTps, maxChecks));
                    if (consecutiveLowTps >= maxChecks) {
                        consecutiveLowTps = 0;
                        startRestartCountdown(10, "Аварийный рестарт (падение TPS)", null);
                    }
                } else {
                    consecutiveLowTps = 0;
                }
            } catch (Throwable ignored) {
            }
        }
    }

    // ==================== Commands ====================

    public boolean handleRestartCommand(CommandSender sender, String[] args) {
        if (args.length >= 2) {
            String sub = args[1].toLowerCase(Locale.ROOT);
            if (sub.equals("cancel") || sub.equals("отмена") || sub.equals("stop")) {
                if (!restartInProgress) {
                    sender.sendMessage("§e[Рестарт] §fСейчас нет активного обратного отсчёта.");
                    return true;
                }
                cancelCountdownInternal();
                Bukkit.broadcastMessage("§a✔ Перезапуск сервера отменён администратором.");
                sender.sendMessage("§a[Рестарт] §fОбратный отсчёт отменён.");
                return true;
            }
            if (sub.equals("status") || sub.equals("статус")) {
                sendStatus(sender);
                return true;
            }
        }

        int defaultSecs = plugin.getConfig().getInt("transfer.default-countdown-seconds", DEFAULT_ONLINE_RESTART_SECONDS);
        int online = Bukkit.getOnlinePlayers().size();
        String timeArg = args.length >= 2 ? args[1] : null;
        int seconds = parseRestartSeconds(timeArg, defaultSecs, online);
        if (seconds < 0) {
            sender.sendMessage("§cИспользование: §f/kolbidjon restart [секунды|3m|now|cancel|status]");
            return true;
        }
        String reason = "Обновление / перезапуск сервера";
        if (args.length >= 3) {
            StringBuilder sb = new StringBuilder();
            for (int i = 2; i < args.length; i++) {
                if (i > 2) sb.append(' ');
                sb.append(args[i]);
            }
            reason = sb.toString();
        }
        startRestartCountdown(seconds, reason, sender);
        return true;
    }

    public boolean handleVoteCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cГолосовать могут только игроки в игре.");
            return true;
        }
        if (!restartInProgress) {
            player.sendMessage("§e[Голосование] §fСейчас нет активного перезапуска сервера.");
            return true;
        }
        String rawChoice = args.length > 0 ? args[0] : null;
        RestartVoteChoice choice = parseVoteChoice(rawChoice);
        if (choice == null) {
            player.sendMessage("§e[Голосование] §fИспользование: §b/rvote delay §7(перенести +5 мин) §fили §c/rvote cancel §7(отменить рестарт)");
            return true;
        }
        if (choice == RestartVoteChoice.DELAY && voteDelaysUsed >= MAX_VOTE_DELAYS) {
            player.sendMessage("§c[Голосование] §fДостигнут лимит переносов рестарта (§e" + MAX_VOTE_DELAYS + "/" + MAX_VOTE_DELAYS + "§c). Можно проголосовать за §f/rvote cancel§c.");
            return true;
        }

        RestartVoteChoice prev = restartVotes.put(player.getUniqueId(), choice);
        // Clean offline voters
        restartVotes.keySet().removeIf(uid -> Bukkit.getPlayer(uid) == null);

        int online = Math.max(1, Bukkit.getOnlinePlayers().size());
        int needed = requiredRestartVotes(online);
        int delayVotes = 0;
        int cancelVotes = 0;
        for (RestartVoteChoice v : restartVotes.values()) {
            if (v == RestartVoteChoice.DELAY) delayVotes++;
            else if (v == RestartVoteChoice.CANCEL) cancelVotes++;
        }

        if (prev == choice) {
            int cur = choice == RestartVoteChoice.DELAY ? delayVotes : cancelVotes;
            player.sendMessage("§7[Голосование] Вы уже проголосовали (§e" + cur + "/" + needed + "§7).");
            return true;
        }

        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
        if (choice == RestartVoteChoice.DELAY) {
            Bukkit.broadcastMessage("§e[Голосование] §f" + player.getName() + " проголосовал за §bперенос рестарта (+5 мин) §7(" + delayVotes + "/" + needed + ")");
            if (hasVotePassed(delayVotes, online)) {
                voteDelaysUsed++;
                restartVotes.clear();
                remainingSeconds += VOTE_DELAY_SECONDS;
                totalSeconds = Math.max(totalSeconds, remainingSeconds);
                if (restartBar != null) {
                    restartBar.setColor(BarColor.YELLOW);
                    restartBar.setTitle("§6⚡ Перезапуск через §f" + formatCountdown(remainingSeconds) + " §7— перенесён игроками");
                    restartBar.setProgress(1.0);
                }
                Bukkit.broadcastMessage("§a✔ [Голосование] §fРестарт перенесён на §b+5 мин §fпо решению игроков! Осталось: §e" + formatCountdown(remainingSeconds) + "§f.");
                for (Player p : Bukkit.getOnlinePlayers()) {
                    p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.2f);
                }
            }
        } else {
            Bukkit.broadcastMessage("§e[Голосование] §f" + player.getName() + " проголосовал за §cотмену рестарта §7(" + cancelVotes + "/" + needed + ")");
            if (hasVotePassed(cancelVotes, online)) {
                cancelCountdownInternal();
                Bukkit.broadcastMessage("§a✔ [Голосование] §fПерезапуск сервера §aотменён §fпо решению игроков!");
                for (Player p : Bukkit.getOnlinePlayers()) {
                    p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.15f);
                }
            }
        }
        return true;
    }

    private void broadcastVotePrompt() {
        Component msg = Component.text("  Голосование: ", NamedTextColor.GRAY)
                .append(Component.text("[⏳ Перенести +5 мин]", NamedTextColor.AQUA, TextDecoration.BOLD)
                        .clickEvent(ClickEvent.runCommand("/rvote delay"))
                        .hoverEvent(HoverEvent.showText(Component.text("Нажмите, чтобы проголосовать за перенос рестарта на +5 минут", NamedTextColor.AQUA))))
                .append(Component.text("  ", NamedTextColor.GRAY))
                .append(Component.text("[✖ Отменить рестарт]", NamedTextColor.RED, TextDecoration.BOLD)
                        .clickEvent(ClickEvent.runCommand("/rvote cancel"))
                        .hoverEvent(HoverEvent.showText(Component.text("Нажмите, чтобы проголосовать за отмену рестарта", NamedTextColor.RED))));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendMessage(msg);
        }
    }

    public boolean handleLimboCommand(CommandSender sender, String[] args) {
        String host = plugin.getConfig().getString("transfer.limbo-host", "hi4.qwertyx.host");
        int port = plugin.getConfig().getInt("transfer.limbo-port", 27696);
        if (!isValidLimboTarget(host, port)) {
            sender.sendMessage("§c[Лимбо] Некорректный адрес лимбо в config.yml.");
            return true;
        }
        if (args.length >= 2 && (args[1].equalsIgnoreCase("all") || args[1].equalsIgnoreCase("все"))) {
            if (!sender.isOp()) {
                sender.sendMessage("§cТолько администратор может отправить всех в лимбо.");
                return true;
            }
            int sent = transferAllPlayers("§e⚡ Переходим в паркур-лобби!");
            sender.sendMessage("§a[Лимбо] §fОтправлено игроков: §e" + sent + " §7(" + host + ":" + port + ")");
            return true;
        }
        Player target;
        if (args.length >= 2) {
            if (!sender.isOp()) {
                sender.sendMessage("§cТолько администратор может отправлять других игроков.");
                return true;
            }
            target = Bukkit.getPlayerExact(args[1]);
            if (target == null) target = Bukkit.getPlayer(args[1]);
            if (target == null) {
                sender.sendMessage("§cИгрок не найден: §f" + args[1]);
                return true;
            }
        } else if (sender instanceof Player p) {
            target = p;
        } else {
            sender.sendMessage("§eИспользование из консоли: §f/kolbidjon limbo <игрок|all>");
            return true;
        }
        target.sendMessage("§a⚡ Переключаем вас на паркур-лобби (§f" + host + ":" + port + "§a)...");
        target.transfer(host, port);
        return true;
    }

    private void sendStatus(CommandSender sender) {
        FileConfiguration cfg = plugin.getConfig();
        boolean enabled = cfg.getBoolean("transfer.enabled", true);
        String host = cfg.getString("transfer.limbo-host", "hi4.qwertyx.host");
        int port = cfg.getInt("transfer.limbo-port", 27696);
        boolean auto = cfg.getBoolean("transfer.auto-restart.enabled", true);
        ZoneId zone = resolveZone(cfg.getString("transfer.auto-restart.time-zone", "Europe/Moscow"));
        ZonedDateTime next = nextScheduledRestart(cfg.getStringList("transfer.auto-restart.times"), zone, ZonedDateTime.now(zone));

        sender.sendMessage("§6§l=== Рестарт и Лимбо ===");
        sender.sendMessage("§7Переброс: " + (enabled ? "§aВКЛ" : "§cВЫКЛ") + " §7→ §f" + host + ":" + port);
        sender.sendMessage("§7Авторестарт: " + (auto ? "§aВКЛ" : "§cВЫКЛ")
                + (next != null ? " §7(следующий: §e" + next.format(DATE_TIME_FMT) + " " + zone.getId() + "§7)" : ""));
        if (restartInProgress) {
            sender.sendMessage("§e⏳ Идёт отсчёт: §f" + formatCountdown(remainingSeconds) + " §7(" + restartReason + ")");
        } else {
            sender.sendMessage("§7Активный отсчёт: §aнет");
        }
    }

    // ==================== Countdown & Transfer ====================

    public void startRestartCountdown(int seconds, String reason, CommandSender initiator) {
        cancelCountdownInternal();
        this.restartInProgress = true;
        this.totalSeconds = Math.max(3, seconds);
        this.remainingSeconds = this.totalSeconds;
        this.restartReason = reason == null || reason.isBlank() ? "Перезапуск сервера" : reason;

        restartBar = Bukkit.createBossBar(
                "§6⚡ Перезапуск через §f" + formatCountdown(remainingSeconds) + " §7— вас перекинет в паркур-лобби!",
                BarColor.YELLOW,
                BarStyle.SOLID
        );
        for (Player p : Bukkit.getOnlinePlayers()) {
            restartBar.addPlayer(p);
        }

        if (initiator != null) {
            initiator.sendMessage("§a[Рестарт] §fЗапущен безопасный рестарт через §e" + formatCountdown(remainingSeconds) + "§f.");
        }
        announceTick(remainingSeconds, true);

        countdownTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            remainingSeconds--;
            if (remainingSeconds <= 0) {
                executeSafeShutdown();
                return;
            }
            if (restartBar != null) {
                restartBar.setTitle("§6⚡ Перезапуск через §f" + formatCountdown(remainingSeconds) + " §7— переброс в паркур-лобби");
                restartBar.setProgress(Math.max(0.0, Math.min(1.0, (double) remainingSeconds / Math.max(1, totalSeconds))));
                if (remainingSeconds <= 10) {
                    restartBar.setColor(BarColor.RED);
                }
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (!restartBar.getPlayers().contains(p)) {
                        restartBar.addPlayer(p);
                    }
                }
            }
            if (shouldAnnounceSecond(remainingSeconds)) {
                announceTick(remainingSeconds, false);
            }
        }, 20L, 20L);
    }

    private void announceTick(int secs, boolean initial) {
        String timeStr = formatCountdown(secs);
        if (initial || secs >= 30) {
            Bukkit.broadcastMessage("§6§l⚡ [Рестарт] §e" + restartReason + " через §f" + timeStr
                    + "§e. §7Вас не кикнет — автоматически перекинет в паркур-лобби!");
            if (initial || secs == 180 || secs == 120 || secs == 60 || secs == 30) {
                broadcastVotePrompt();
            }
        } else {
            Bukkit.broadcastMessage("§c⚡ Переброс в паркур-лобби через §f" + timeStr + "§c...");
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (secs <= 5) {
                p.sendTitle("§e⚡ Рестарт: §f" + secs, "§7Перекидываем в паркур-лобби...", 0, 25, 5);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.2f + (5 - secs) * 0.12f);
            } else if (initial || secs == 60 || secs == 30 || secs == 10) {
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.1f);
            }
        }
    }

    private void executeSafeShutdown() {
        cancelCountdownInternal();
        shuttingDown = true;
        // Сразу уведомляем лимбо, что основной сервер уходит в рестарт
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> sendHeartbeatNow("down"));

        // 1. Сохраняем игроков и миры перед перебросом
        try {
            Bukkit.savePlayers();
            for (World w : Bukkit.getWorlds()) {
                w.save();
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("[Transfer] World save warning: " + t.getMessage());
        }

        // 2. Перекидываем всех на лимбо-сервер
        int transferred = 0;
        if (plugin.getConfig().getBoolean("transfer.enabled", true)) {
            transferred = transferAllPlayers("§a⚡ Основной сервер перезапускается! Играйте в паркур — вернём автоматически!");
        }
        plugin.getLogger().info("[Transfer] Safe shutdown: transferred " + transferred + " player(s), shutting down in 25 ticks...");

        // 3. Даём Netty 1.25 сек на отправку Transfer Packet, затем мягко останавливаем сервер
        long delayTicks = transferred > 0 ? 25L : 5L;
        shutdownTask = Bukkit.getScheduler().runTaskLater(plugin, Bukkit::shutdown, delayTicks);
    }

    public int transferAllPlayers(String message) {
        String host = plugin.getConfig().getString("transfer.limbo-host", "hi4.qwertyx.host");
        int port = plugin.getConfig().getInt("transfer.limbo-port", 27696);
        if (!isValidLimboTarget(host, port)) {
            return 0;
        }
        int count = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            try {
                if (message != null && !message.isEmpty()) {
                    p.sendMessage(message);
                }
                p.transfer(host, port);
                count++;
            } catch (Throwable t) {
                plugin.getLogger().warning("[Transfer] Failed to transfer " + p.getName() + ": " + t.getMessage());
            }
        }
        return count;
    }

    private void cancelCountdownInternal() {
        restartInProgress = false;
        remainingSeconds = 0;
        restartVotes.clear();
        voteDelaysUsed = 0;
        if (countdownTask != null) {
            countdownTask.cancel();
            countdownTask = null;
        }
        if (shutdownTask != null) {
            shutdownTask.cancel();
            shutdownTask = null;
        }
        if (restartBar != null) {
            restartBar.removeAll();
            restartBar = null;
        }
    }

    private static ZoneId resolveZone(String raw) {
        try {
            return ZoneId.of(raw == null || raw.isBlank() ? "Europe/Moscow" : raw.trim());
        } catch (Exception e) {
            return ZoneId.of("Europe/Moscow");
        }
    }
}
