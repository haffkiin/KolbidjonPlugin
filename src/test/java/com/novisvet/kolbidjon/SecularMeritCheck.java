package com.novisvet.kolbidjon;

import org.bukkit.entity.EntityType;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class SecularMeritCheck {

    public static void main(String[] args) {
        testCapAndRanksTo1000();
        testCombatPerksScaling();
        testDecayAndDeathPenalties();
        testBossRewards();
        testFairRaidMeritDistribution();
        System.out.println("SecularMeritCheck PASSED!");
    }

    private static void testCapAndRanksTo1000() {
        assertEquals(1000, ReligionModule.MAX_SECULAR_MERIT, "Max secular merit cap is 1000");
        assertEquals(1000, ReligionModule.clampSecularMerit(1500), "Merit clamps at 1000");
        assertEquals(150, ReligionModule.clampSecularMerit(150), "Mid merit unchanged");
        assertEquals(-50, ReligionModule.clampSecularMerit(-50), "Negative merit preserved");

        assertEquals("Изгой", ReligionModule.secularRankTitle(-5), "<0 is Изгой");
        assertEquals("Вольный", ReligionModule.secularRankTitle(0), "0 is Вольный");
        assertEquals("Дружинник", ReligionModule.secularRankTitle(25), "25 is Дружинник");
        assertEquals("Ветеран", ReligionModule.secularRankTitle(60), "60 is Ветеран");
        assertEquals("Стратег", ReligionModule.secularRankTitle(150), "150 is Стратег (room to grow!)");
        assertEquals("Воевода", ReligionModule.secularRankTitle(200), "200 is Воевода");
        assertEquals("Полководец", ReligionModule.secularRankTitle(320), "320 is Полководец");
        assertEquals("Маршал", ReligionModule.secularRankTitle(480), "480 is Маршал");
        assertEquals("Верховный Гетман", ReligionModule.secularRankTitle(680), "680 is Верховный Гетман");
        assertEquals("Легенда Меча", ReligionModule.secularRankTitle(900), "900 is Легенда Меча");
        assertEquals("Легенда Меча", ReligionModule.secularRankTitle(1000), "1000 is Легенда Меча");

        assertTrue(ReligionModule.secularRankPrefix(950).contains("Легенда Меча"), "Prefix reflects top rank");
    }

    private static void testCombatPerksScaling() {
        assertEquals(0.0, ReligionModule.secularBonusDamage(10), "Вольный has no bonus damage");
        assertEquals(1.0, ReligionModule.secularBonusDamage(25), "Дружинник +1.0");
        assertEquals(1.5, ReligionModule.secularBonusDamage(60), "Ветеран +1.5");
        assertEquals(2.0, ReligionModule.secularBonusDamage(150), "Стратег +2.0");
        assertEquals(2.5, ReligionModule.secularBonusDamage(250), "Воевода +2.5");
        assertEquals(3.0, ReligionModule.secularBonusDamage(350), "Полководец +3.0");
        assertEquals(3.5, ReligionModule.secularBonusDamage(500), "Маршал +3.5");
        assertEquals(4.0, ReligionModule.secularBonusDamage(700), "Верховный Гетман +4.0");
        assertEquals(5.0, ReligionModule.secularBonusDamage(950), "Легенда Меча +5.0");

        assertEquals(1.0, ReligionModule.secularMonsterDamageMultiplier(200), "No damage reduction before 320");
        assertTrue(ReligionModule.secularMonsterDamageMultiplier(320) < 1.0, "Полководец gets monster DR");
        assertTrue(ReligionModule.secularMonsterDamageMultiplier(900) < ReligionModule.secularMonsterDamageMultiplier(320),
                "Легенда Меча gets stronger DR than Полководец");
    }

    private static void testDecayAndDeathPenalties() {
        assertEquals(1, ReligionModule.secularDecayPenalty(150), "Normal decay is -1");
        assertEquals(2, ReligionModule.secularDecayPenalty(500), "High-rank decay is -2");

        assertEquals(4, ReligionModule.secularDeathPenalty(100, true), "PvP death costs 4 merit");
        assertEquals(0, ReligionModule.secularDeathPenalty(10, false), "Newbie <20 loses 0 on PvE death");
        assertEquals(2, ReligionModule.secularDeathPenalty(150, false), "Experienced player loses 2 on PvE death");
    }

    private static void testBossRewards() {
        assertEquals(40, ReligionModule.bossMeritReward(EntityType.ENDER_DRAGON), "Dragon +40");
        assertEquals(35, ReligionModule.bossMeritReward(EntityType.WITHER), "Wither +35");
        assertEquals(30, ReligionModule.bossMeritReward(EntityType.WARDEN), "Warden +30");
        assertEquals(12, ReligionModule.bossMeritReward(EntityType.ELDER_GUARDIAN), "Elder Guardian +12");
        assertEquals(4, ReligionModule.bossMeritReward(EntityType.EVOKER), "Evoker +4");
        assertEquals(0, ReligionModule.bossMeritReward(EntityType.ZOMBIE), "Regular zombie uses streak, not boss reward");
    }

    private static void testFairRaidMeritDistribution() {
        int poolLow = SultanateModule.calculateRaidMeritPool(1, 6);
        int poolHigh = SultanateModule.calculateRaidMeritPool(5, 15);
        assertTrue(poolLow >= 10, "Level 1 raid pool >= 10");
        assertTrue(poolHigh > poolLow && poolHigh <= 32, "Higher raid yields larger pool");

        UUID tank = UUID.randomUUID();
        UUID archer = UUID.randomUUID();
        UUID bystander = UUID.randomUUID();

        Map<UUID, Double> dmg = new LinkedHashMap<>();
        dmg.put(tank, 140.0);     // ~70%
        dmg.put(archer, 55.0);    // ~27.5%
        dmg.put(bystander, 5.0);  // ~2.5% (< 10% threshold -> gets 0!)

        Map<UUID, Integer> shares = SultanateModule.distributeRaidMerit(dmg, 20);
        assertTrue(shares.getOrDefault(tank, 0) > shares.getOrDefault(archer, 0),
                "Player who dealt 70% damage gets more merit than 27.5% helper");
        assertTrue(shares.getOrDefault(archer, 0) >= 2,
                "Meaningful helper (27.5%) receives fair share");
        assertEquals(0, shares.getOrDefault(bystander, 0),
                "Tiny 2.5% poke does NOT leach raid merit");

        // Solo defender gets capped cleanly
        Map<UUID, Integer> solo = SultanateModule.distributeRaidMerit(Map.of(tank, 200.0), 24);
        assertTrue(solo.getOrDefault(tank, 0) >= 12 && solo.getOrDefault(tank, 0) <= 18,
                "Solo defender gets generous but capped merit");
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("Assertion failed: " + msg);
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("Assertion failed (" + msg + "): expected=" + expected + " actual=" + actual);
        }
    }
}
