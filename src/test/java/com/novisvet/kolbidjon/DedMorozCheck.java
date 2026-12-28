package com.novisvet.kolbidjon;

import org.bukkit.GameMode;

public final class DedMorozCheck {

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        // 1. Self-defense provocation rules
        check(DedMorozModule.canTriggerSelfDefense(true, GameMode.SURVIVAL), "survival triggers self-defense");
        check(DedMorozModule.canTriggerSelfDefense(true, GameMode.ADVENTURE), "adventure triggers self-defense");
        check(!DedMorozModule.canTriggerSelfDefense(true, GameMode.CREATIVE), "creative does not trigger self-defense");
        check(!DedMorozModule.canTriggerSelfDefense(true, GameMode.SPECTATOR), "spectator does not trigger self-defense");
        check(!DedMorozModule.canTriggerSelfDefense(true, null), "null gamemode does not trigger self-defense");
        check(!DedMorozModule.canTriggerSelfDefense(false, GameMode.SURVIVAL), "respects enabled=false");

        // 2. Naughty list & cooldowns
        long until = DedMorozModule.computeNaughtyUntilMillis(10_000L, 300);
        check(until == 310_000L, "5-minute naughty penalty");
        check(DedMorozModule.computeNaughtyUntilMillis(10_000L, 1) == 20_000L, "minimum 10s penalty floor");
        check(DedMorozModule.isOnNaughtyList(100_000L, until), "player is on naughty list before expiry");
        check(!DedMorozModule.isOnNaughtyList(310_000L, until), "player cleared at expiry");
        check(!DedMorozModule.isOnNaughtyList(100_000L, 0L), "zero timestamp means not naughty");

        check(DedMorozModule.canTriggerCooldown(10_000L, 0L, 4_000L), "first trigger allowed");
        check(!DedMorozModule.canTriggerCooldown(12_000L, 10_000L, 4_000L), "blocked during cooldown");
        check(DedMorozModule.canTriggerCooldown(14_000L, 10_000L, 4_000L), "allowed after cooldown");

        // 3. Snowman bodyguard spawn cap
        check(DedMorozModule.computeGuardSpawnCount(0, 8, 4) == 4, "spawn full batch when empty");
        check(DedMorozModule.computeGuardSpawnCount(6, 8, 4) == 2, "clamp batch to remaining cap");
        check(DedMorozModule.computeGuardSpawnCount(8, 8, 4) == 0, "spawn none at cap");
        check(DedMorozModule.computeGuardSpawnCount(10, 8, 4) == 0, "spawn none above cap");
        check(DedMorozModule.computeGuardSpawnCount(0, 0, 4) == 0, "zero cap spawns none");

        // 4. Gift rarity rolls (base vs tree bonus vs tree + milk & cookie)
        check(DedMorozModule.rollVisitGiftRarity(false, false, 0.50) == NewYearModule.GiftRarity.COMMON, "base mid roll -> COMMON");
        check(DedMorozModule.rollVisitGiftRarity(false, false, 0.80) == NewYearModule.GiftRarity.RARE, "base high roll -> RARE");
        check(DedMorozModule.rollVisitGiftRarity(false, false, 0.98) == NewYearModule.GiftRarity.LEGENDARY, "base top roll -> LEGENDARY");
        check(DedMorozModule.rollVisitGiftRarity(true, false, 0.55) == NewYearModule.GiftRarity.RARE, "tree owner gets better RARE chance");
        check(DedMorozModule.rollVisitGiftRarity(true, true, 0.05) == NewYearModule.GiftRarity.RARE, "tree + treat guarantees at least RARE");
        check(DedMorozModule.rollVisitGiftRarity(true, true, 0.70) == NewYearModule.GiftRarity.LEGENDARY, "tree + treat boosts LEGENDARY chance");

        // 5. Auto-visit scheduling
        check(DedMorozModule.computeNextVisitDelayMillis(45, 75, 0.0) == 45L * 60_000L, "min visit interval");
        check(DedMorozModule.computeNextVisitDelayMillis(45, 75, 1.0) == 75L * 60_000L, "max visit interval");
        check(DedMorozModule.computeNextVisitDelayMillis(60, 30, 0.5) == 60L * 60_000L, "inverted bounds fallback");
        check(DedMorozModule.computeNextVisitDelayMillis(1, 2, 0.0) == 5L * 60_000L, "min 5-minute safety floor");

        check(DedMorozModule.shouldAutoSpawnVisit(true, false, 2, 100_000L, 90_000L), "spawn when due and players online");
        check(!DedMorozModule.shouldAutoSpawnVisit(false, false, 2, 100_000L, 90_000L), "skip when disabled");
        check(!DedMorozModule.shouldAutoSpawnVisit(true, true, 2, 100_000L, 90_000L), "skip when already active");
        check(!DedMorozModule.shouldAutoSpawnVisit(true, false, 0, 100_000L, 90_000L), "skip when no overworld players");
        check(!DedMorozModule.shouldAutoSpawnVisit(true, false, 2, 80_000L, 90_000L), "skip before scheduled time");

        // 6. Shop prices & command aliases
        check(DedMorozModule.computeTradeSlotPrice(19) == 2, "mandarin pack costs 2 emeralds");
        check(DedMorozModule.computeTradeSlotPrice(20) == 4, "sparkler costs 4 emeralds");
        check(DedMorozModule.computeTradeSlotPrice(21) == 5, "champagne cider costs 5 emeralds");
        check(DedMorozModule.computeTradeSlotPrice(22) == 10, "gift box costs 10 emeralds");
        check(DedMorozModule.computeTradeSlotPrice(23) == 12, "warm lantern costs 12 emeralds");
        check(DedMorozModule.computeTradeSlotPrice(24) == 16, "santa hat costs 16 emeralds");
        check(DedMorozModule.computeTradeSlotPrice(25) == 18, "traveler coat costs 18 emeralds");
        check(DedMorozModule.computeTradeSlotPrice(0) == -1, "non-trade slot returns -1");

        check("spawn".equals(DedMorozModule.normalizeSubcommand("призвать")), "russian spawn alias");
        check("spawn".equals(DedMorozModule.normalizeSubcommand("spawn")), "english spawn");
        check("dismiss".equals(DedMorozModule.normalizeSubcommand("убрать")), "russian dismiss alias");
        check("reload".equals(DedMorozModule.normalizeSubcommand("перезагрузка")), "russian reload alias");
        check("status".equals(DedMorozModule.normalizeSubcommand("")), "empty defaults to status");

        // 7. 3D visual offset & festive aura classification
        check(DedMorozModule.VISUAL_MODEL_KEY.equals("ded_moroz_npc"), "resource pack model key matches v13");
        check(Math.abs(DedMorozModule.computeVisualOffsetY(false, 1.0) - 0.5) < 1e-6, "idle visual stands flush on ground");
        double bob = DedMorozModule.computeVisualOffsetY(true, Math.PI / 2.0);
        check(bob > 0.5 && bob <= 0.57, "walking visual adds gentle bobbing");

        check(DedMorozModule.classifyAuraEffect(25.0, 10.0, false) == DedMorozModule.AuraEffect.WARM_BLESSING,
                "good player inside 10m gets warm aura");
        check(DedMorozModule.classifyAuraEffect(25.0, 10.0, true) == DedMorozModule.AuraEffect.FROST_WARNING,
                "naughty player inside 10m gets frost warning aura");
        check(DedMorozModule.classifyAuraEffect(121.0, 10.0, false) == DedMorozModule.AuraEffect.NONE,
                "player outside aura radius gets none");

        double[] ringPt = DedMorozModule.computeAuraRingPoint(Math.PI / 3.0, 1.35);
        double ringDist = Math.hypot(ringPt[0], ringPt[1]);
        check(Math.abs(ringDist - 1.35) < 1e-6, "aura ring point lies on exact radius");

        // 8. Custom Santa voice ("Ho Ho Ho! Merry Christmas!") & anti-milk/anti-villager rules
        check("kolbidjon:santa.merry_christmas".equals(DedMorozModule.SOUND_MERRY_CHRISTMAS), "merry christmas sound key matches sounds.json");
        check("kolbidjon:santa.hohoho".equals(DedMorozModule.SOUND_HOHOHO), "hohoho sound key matches sounds.json");
        check(DedMorozModule.SOUND_MERRY_CHRISTMAS.equals(DedMorozModule.selectSantaVoiceKey(true)), "festive greeting picks merry christmas voice");
        check(DedMorozModule.SOUND_HOHOHO.equals(DedMorozModule.selectSantaVoiceKey(false)), "ambient/casual picks hohoho voice");

        check(DedMorozModule.computeNextVoiceDelayMillis(14_000L, 26_000L, 0.0) == 14_000L, "min ambient voice delay");
        check(DedMorozModule.computeNextVoiceDelayMillis(14_000L, 26_000L, 1.0) == 26_000L, "max ambient voice delay");
        check(DedMorozModule.computeNextVoiceDelayMillis(14_000L, 26_000L, 0.5) == 20_000L, "mid ambient voice delay");
        check(DedMorozModule.computeNextVoiceDelayMillis(20_000L, 10_000L, 0.5) == 20_000L, "inverted voice bounds fallback");
        check(DedMorozModule.computeNextVoiceDelayMillis(500L, 1000L, 0.0) == 5_000L, "minimum 5s voice safety floor");

        check(DedMorozModule.shouldSpeakAmbientVoice(true, 30_000L, 25_000L), "speaks when player nearby and timer due");
        check(!DedMorozModule.shouldSpeakAmbientVoice(false, 30_000L, 25_000L), "silent when no nearby players");
        check(!DedMorozModule.shouldSpeakAmbientVoice(true, 20_000L, 25_000L), "waits before next scheduled voice");
        check(!DedMorozModule.shouldSpeakAmbientVoice(true, 30_000L, 0L), "invalid zero timestamp does not spam");

        System.out.println("PASS: DedMorozCheck (self-defense, naughty list, guard cap, gift rarity, visit schedule, shop, aliases, 3D visual, aura, Santa voice)");
    }
}
