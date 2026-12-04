package com.novisvet.kolbidjon;

/** Shared progression defaults so invitations, costs and runtime checks agree. */
final class PathBalance {
    static final int SECULAR_EMERALDS = 10;
    static final int SECULAR_IRON = 4;
    static final int SECULAR_LEVEL = 5;
    static final int SECULAR_KILLS = 5;
    static final int DECAY_GRACE_MIN = 20;
    static final int DECAY_INTERVAL_MIN = 12;

    static boolean shouldDecay(long now, long lastAction, long lastDecay, int graceMins, int intervalMins) {
        long grace = Math.clamp(graceMins, 1, 180) * 60_000L;
        long interval = Math.clamp(intervalMins, 1, 180) * 60_000L;
        return now - lastAction >= grace && (lastDecay == 0L || now - lastDecay >= interval);
    }

    static int meditationCooldownSeconds(int configured, int karma) {
        int base = Math.clamp(configured, 30, 1800);
        return karma < 15 ? base : Math.max(30, base - Math.max(1, base / 12));
    }

    static int meditationGain(int configured, int karma) {
        int base = Math.clamp(configured, 1, 20);
        return karma < 35 ? base : karma < 60 ? (base * 3 + 4) / 5 : (base * 2 + 4) / 5;
    }

    static final long DARK_SURGE_COOLDOWN_MS = 75_000L;
    static final long DARK_CONTROL_COOLDOWN_MS = 10_000L;

    static int darkSurgeAmplifier(int iman) { return iman <= -60 ? 1 : 0; }

    static int darkSurgeSeconds(int iman) { return iman <= -60 ? 10 : 14; }

    static boolean cooldownReady(long now, long last, long interval) {
        return last == 0L || now - last >= interval;
    }

    private PathBalance() {}
}
