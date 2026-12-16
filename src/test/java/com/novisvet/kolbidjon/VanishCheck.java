package com.novisvet.kolbidjon;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class VanishCheck {

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAILED: " + msg);
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("FAILED: " + msg + " | expected=" + expected + ", actual=" + actual);
        }
    }

    public static void main(String[] args) {
        // 1. Visible player count calculation for Server List Ping
        assertEquals(0, VanishModule.computeVisibleOnlineCount(1, 1), "1 online, 1 vanished -> 0 visible");
        assertEquals(2, VanishModule.computeVisibleOnlineCount(3, 1), "3 online, 1 vanished -> 2 visible");
        assertEquals(0, VanishModule.computeVisibleOnlineCount(0, 2), "never negative");

        // 2. Visibility rules
        assertTrue(!VanishModule.canViewerSeeVanished(false, false), "Normal player cannot see vanished");
        assertTrue(VanishModule.canViewerSeeVanished(true, false), "OP can see vanished");
        assertTrue(VanishModule.canViewerSeeVanished(false, true), "Explicit permission can see vanished");

        // 3. Fake join/quit message formatting
        assertEquals("§ehaffkiin left the game", VanishModule.formatFakeQuit("haffkiin"), "Fake quit format");
        assertEquals("§ehaffkiin joined the game", VanishModule.formatFakeJoin("haffkiin"), "Fake join format");

        // 4. Silent flag parsing
        assertTrue(VanishModule.isSilentFlag(new String[]{"silent"}), "silent flag");
        assertTrue(VanishModule.isSilentFlag(new String[]{"-s"}), "-s flag");
        assertTrue(VanishModule.isSilentFlag(new String[]{"тихо"}), "RU silent flag");
        assertTrue(!VanishModule.isSilentFlag(new String[]{}), "empty args not silent");

        // 5. Filtering vanished UUIDs from sample list
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Set<UUID> vanished = new HashSet<>(List.of(a));
        assertTrue(VanishModule.shouldHideFromList(a, vanished), "Vanished UUID hidden");
        assertTrue(!VanishModule.shouldHideFromList(b, vanished), "Normal UUID visible");

        System.out.println("VanishCheck: OK");
    }
}
