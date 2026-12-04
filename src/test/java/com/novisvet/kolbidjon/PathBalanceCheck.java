package com.novisvet.kolbidjon;

public final class PathBalanceCheck {
    private static void check(boolean good, String message) {
        if (!good) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        long entered = 1_000_000L;
        long first = entered + 20 * 60_000L;
        check(!PathBalance.shouldDecay(first - 1, entered, 0, 20, 12), "full grace");
        check(PathBalance.shouldDecay(first, entered, 0, 20, 12), "decay at grace threshold");
        check(!PathBalance.shouldDecay(first + 719_999L, entered, first, 20, 12), "no repeated decay inside interval");
        check(PathBalance.shouldDecay(first + 720_000L, entered, first, 20, 12), "dormant player loses one again after interval");
        check(!PathBalance.shouldDecay(first + 720_000L, first + 710_000L, first, 20, 12), "meaningful action refreshes grace");
        check(PathBalance.meditationCooldownSeconds(120, 14) == 120 && PathBalance.meditationCooldownSeconds(120, 15) == 110, "rank cooldown bonus really applies");
        check(PathBalance.meditationCooldownSeconds(20, 100) == 30, "bounded cooldown");
        for (int[] pair : new int[][] {{34, 5}, {35, 3}, {59, 3}, {60, 2}}) {
            check(PathBalance.meditationGain(5, pair[0]) == pair[1], "progression threshold " + pair[0]);
        }
        check(PathBalance.meditationGain(1, 100) == 1, "custom settings retain a positive gain");
        int score = 0, seconds = 8, sessions = 0;
        while (score < 100) {
            int before = score;
            sessions++;
            score = Math.min(100, score + PathBalance.meditationGain(5, score));
            if (score < 100) seconds += PathBalance.meditationCooldownSeconds(120, before);
        }
        check(sessions >= 30 && seconds > 3600 && seconds < 4500, "upper ranks need more than early repetition");
        check(PathBalance.darkSurgeAmplifier(-59) == 0 && PathBalance.darkSurgeAmplifier(-60) == 1, "dark surge rank boundary");
        check(PathBalance.darkSurgeSeconds(-20) == 14 && PathBalance.darkSurgeSeconds(-60) == 10, "stronger surge has a shorter window");
        check(PathBalance.cooldownReady(entered, 0, PathBalance.DARK_SURGE_COOLDOWN_MS), "first use allowed");
        check(!PathBalance.cooldownReady(entered + 74_999, entered, PathBalance.DARK_SURGE_COOLDOWN_MS), "no repeated surge");
        check(PathBalance.cooldownReady(entered + 75_000, entered, PathBalance.DARK_SURGE_COOLDOWN_MS), "surge unlocks at 75 seconds");
        System.out.printf("PASS: shared idle grace; Buddhist ranks, %d meditations, nominal minimum %d s%n", sessions, seconds);
    }
}
