package com.novisvet.kolbidjon;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ServerTransferCheck {

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError("FAILED: " + msg);
        }
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("FAILED: " + msg + " | expected=" + expected + ", actual=" + actual);
        }
    }

    public static void main(String[] args) {
        // 1. Announce milestones
        assertTrue(ServerTransferModule.shouldAnnounceSecond(300), "300s should announce");
        assertTrue(ServerTransferModule.shouldAnnounceSecond(180), "180s should announce");
        assertTrue(ServerTransferModule.shouldAnnounceSecond(120), "120s should announce");
        assertTrue(ServerTransferModule.shouldAnnounceSecond(60), "60s should announce");
        assertTrue(ServerTransferModule.shouldAnnounceSecond(30), "30s should announce");
        assertTrue(ServerTransferModule.shouldAnnounceSecond(10), "10s should announce");
        assertTrue(ServerTransferModule.shouldAnnounceSecond(5), "5s should announce");
        assertTrue(ServerTransferModule.shouldAnnounceSecond(1), "1s should announce");
        assertTrue(!ServerTransferModule.shouldAnnounceSecond(47), "47s should not announce");
        assertTrue(!ServerTransferModule.shouldAnnounceSecond(0), "0s should not announce");

        // 2. Countdown formatting
        assertEquals("5 мин", ServerTransferModule.formatCountdown(300), "300s format");
        assertEquals("1 мин 30 сек", ServerTransferModule.formatCountdown(90), "90s format");
        assertEquals("10 сек", ServerTransferModule.formatCountdown(10), "10s format");

        // 3. Parse restart seconds
        assertEquals(3, ServerTransferModule.parseRestartSeconds("now", 60, 5), "now -> 3s");
        assertEquals(3, ServerTransferModule.parseRestartSeconds("сейчас", 60, 5), "сейчас -> 3s");
        assertEquals(30, ServerTransferModule.parseRestartSeconds("30", 60, 5), "30 -> 30s");
        assertEquals(300, ServerTransferModule.parseRestartSeconds("5m", 60, 5), "5m -> 300s");
        assertEquals(120, ServerTransferModule.parseRestartSeconds("2м", 60, 5), "2м -> 120s");
        assertEquals(3, ServerTransferModule.parseRestartSeconds(null, 60, 0), "empty server -> 3s");
        assertEquals(60, ServerTransferModule.parseRestartSeconds(null, 60, 2), "non-empty server -> default");
        assertEquals(-1, ServerTransferModule.parseRestartSeconds("abc", 60, 2), "invalid arg -> -1");

        // 4. Target validation
        assertTrue(ServerTransferModule.isValidLimboTarget("hi4.qwertyx.host", 27696), "valid host+port");
        assertTrue(!ServerTransferModule.isValidLimboTarget("", 27696), "empty host invalid");
        assertTrue(!ServerTransferModule.isValidLimboTarget("hi4.qwertyx.host", 0), "port 0 invalid");
        assertTrue(!ServerTransferModule.isValidLimboTarget("hi4.qwertyx.host", 70000), "port >65535 invalid");

        // 5. Daily auto-restart schedule
        ZoneId msk = ZoneId.of("Europe/Moscow");
        ZonedDateTime now = ZonedDateTime.of(2026, 12, 12, 14, 0, 0, 0, msk);
        ZonedDateTime next = ServerTransferModule.nextScheduledRestart(List.of("05:00"), msk, now);
        assertEquals(ZonedDateTime.of(2026, 12, 13, 5, 0, 0, 0, msk), next, "next 05:00 should be tomorrow");

        ZonedDateTime nextMulti = ServerTransferModule.nextScheduledRestart(Arrays.asList("05:00", "17:30"), msk, now);
        assertEquals(ZonedDateTime.of(2026, 12, 12, 17, 30, 0, 0, msk), nextMulti, "next of 05:00/17:30 should be today 17:30");

        assertEquals(null, ServerTransferModule.nextScheduledRestart(Collections.emptyList(), msk, now), "empty schedule -> null");

        // 6. Auto-restart trigger window + persisted slot + uptime guard
        ZonedDateTime target = ZonedDateTime.of(2026, 12, 13, 5, 0, 0, 0, msk);
        assertTrue(!ServerTransferModule.shouldStartAutoRestart(target.minusSeconds(305), target, 300), "too early");
        assertTrue(ServerTransferModule.shouldStartAutoRestart(target.minusSeconds(300), target, 300), "exact start");
        assertTrue(ServerTransferModule.shouldStartAutoRestart(target.minusSeconds(295), target, 300), "inside window");
        String slotKey = ServerTransferModule.formatSlotKey(target);
        assertEquals("2026-12-13T05:00", slotKey, "slot key format");
        assertTrue(!ServerTransferModule.canTriggerAutoRestartSlot(slotKey, slotKey, 600_000L), "already triggered slot must NOT re-trigger after reboot");
        assertTrue(!ServerTransferModule.canTriggerAutoRestartSlot(slotKey, "2026-12-12T05:00", 30_000L), "uptime < 120s must NOT trigger auto-restart");
        assertTrue(ServerTransferModule.canTriggerAutoRestartSlot(slotKey, "2026-12-12T05:00", 180_000L), "new slot with uptime >= 120s triggers");

        // 7. Reverse heartbeat packet builder
        String hbHost = ServerTransferModule.buildHeartbeatHost("ok", "secret123", "hi4.qwertyx.host");
        assertEquals("hb-ok-secret123.hi4.qwertyx.host", hbHost, "heartbeat host format");
        byte[] hbPkt = ServerTransferModule.buildSlpHandshakePacket(hbHost, 27696);
        assertTrue(hbPkt.length > 20, "heartbeat handshake packet length");

        // 8. Cross-server chat encode/decode (Cyrillic + long truncation + token check)
        String encoded = ServerTransferModule.encodeCrossChatHost("kolbidjon-hb-2026", "haffkiin", "Привет, погнали в SkyWars!");
        assertTrue(encoded.length() <= 255, "encoded cross-chat <= 255 chars");
        String[] decoded = ServerTransferModule.decodeCrossChatHost(encoded, "kolbidjon-hb-2026");
        assertTrue(decoded != null && decoded.length == 2, "decoded pair");
        assertEquals("haffkiin", decoded[0], "decoded sender");
        assertEquals("Привет, погнали в SkyWars!", decoded[1], "decoded Cyrillic message");
        assertEquals(null, ServerTransferModule.decodeCrossChatHost(encoded, "wrong-token"), "wrong token rejected");
        String longEncoded = ServerTransferModule.encodeCrossChatHost("kolbidjon-hb-2026", "haffkiin", "А".repeat(300));
        assertTrue(longEncoded.length() <= 255, "long Cyrillic message safely truncated <= 255 chars");

        // 9. Restart voting (delay / cancel) and 3-minute online default
        assertEquals(180, ServerTransferModule.DEFAULT_ONLINE_RESTART_SECONDS, "default online restart is 3 minutes (180s)");
        assertEquals(ServerTransferModule.RestartVoteChoice.DELAY, ServerTransferModule.parseVoteChoice("delay"), "parse delay");
        assertEquals(ServerTransferModule.RestartVoteChoice.DELAY, ServerTransferModule.parseVoteChoice("перенести"), "parse перенести");
        assertEquals(ServerTransferModule.RestartVoteChoice.CANCEL, ServerTransferModule.parseVoteChoice("cancel"), "parse cancel");
        assertEquals(ServerTransferModule.RestartVoteChoice.CANCEL, ServerTransferModule.parseVoteChoice("отмена"), "parse отмена");
        assertEquals(null, ServerTransferModule.parseVoteChoice("unknown"), "unknown vote -> null");

        assertEquals(1, ServerTransferModule.requiredRestartVotes(1), "1 online -> 1 vote");
        assertEquals(2, ServerTransferModule.requiredRestartVotes(2), "2 online -> 2 votes");
        assertEquals(2, ServerTransferModule.requiredRestartVotes(3), "3 online -> 2 votes");
        assertEquals(3, ServerTransferModule.requiredRestartVotes(4), "4 online -> 3 votes");
        assertTrue(ServerTransferModule.hasVotePassed(2, 3), "2/3 passes");
        assertTrue(!ServerTransferModule.hasVotePassed(1, 3), "1/3 does not pass");

        System.out.println("ServerTransferCheck: OK");
    }
}
