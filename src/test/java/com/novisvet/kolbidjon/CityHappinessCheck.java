package com.novisvet.kolbidjon;

import org.bukkit.Material;

import java.util.List;

public final class CityHappinessCheck {

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void checkEq(int expected, int actual, String message) {
        if (expected != actual) {
            throw new AssertionError(message + " (expected " + expected + ", got " + actual + ")");
        }
    }

    private static void checkClose(double expected, double actual, String message) {
        if (Math.abs(expected - actual) > 1e-9) {
            throw new AssertionError(message + " (expected " + expected + ", got " + actual + ")");
        }
    }

    public static void main(String[] args) {
        testBreakdownFormulaAndCaps();
        testFoodHappinessIntegration();
        testTierLabelsAndBars();
        testWorkshopAndQuestMultipliers();
        testFormattingHelpers();
        System.out.println("PASS: CityHappinessCheck (breakdown, food delta, tiers, workshop/quest multipliers, formatting)");
    }

    private static void testBreakdownFormulaAndCaps() {
        // 1. Empty starter city
        CityDistrictModule.HappinessBreakdown empty = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 0, 0, 0, false, 0);
        checkEq(40, empty.base(), "base must be 40");
        checkEq(0, empty.housing(), "0 villagers -> 0 housing bonus");
        checkEq(0, empty.diversity(), "0 districts -> 0 diversity");
        checkEq(0, empty.parks(), "0 parks -> 0 parks");
        checkEq(0, empty.treasury(), "0 treasury -> 0 treasury bonus");
        checkEq(0, empty.civic(), "no civic -> 0");
        checkEq(0, empty.governance(), "0 governance -> 0");
        checkEq(40, empty.total(), "empty city starts at 40%");

        // Zero villagers even with many beds still gives 0 housing bonus
        CityDistrictModule.HappinessBreakdown emptyWithBeds = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 0, 10, 0, false, 0);
        checkEq(0, emptyWithBeds.housing(), "0 villagers with beds -> 0 housing");
        checkEq(40, emptyWithBeds.total(), "0 villagers with beds -> 40%");

        // 2. Housing tiers: surplus (+15), exact/near (+10), overcrowding (-2 per missing bed, max -10)
        CityDistrictModule.HappinessBreakdown surplus = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 5, 7, 0, false, 0);
        checkEq(15, surplus.housing(), "beds >= villagers + 2 -> +15 housing");
        checkEq(55, surplus.total(), "40 + 15 = 55");

        CityDistrictModule.HappinessBreakdown exact = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 5, 5, 0, false, 0);
        checkEq(10, exact.housing(), "beds == villagers -> +10 housing");
        checkEq(50, exact.total(), "40 + 10 = 50");

        CityDistrictModule.HappinessBreakdown plusOne = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 5, 6, 0, false, 0);
        checkEq(10, plusOne.housing(), "beds == villagers + 1 -> +10 housing");

        CityDistrictModule.HappinessBreakdown short1 = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 5, 4, 0, false, 0);
        checkEq(-2, short1.housing(), "1 missing bed -> -2 housing");
        checkEq(38, short1.total(), "40 - 2 = 38");

        CityDistrictModule.HappinessBreakdown short3 = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 5, 2, 0, false, 0);
        checkEq(-6, short3.housing(), "3 missing beds -> -6 housing");
        checkEq(34, short3.total(), "40 - 6 = 34");

        CityDistrictModule.HappinessBreakdown overcrowded = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 14, 2, 0, false, 0);
        checkEq(-10, overcrowded.housing(), "12 missing beds clamped to -10");
        checkEq(30, overcrowded.total(), "40 - 10 = 30");

        // Negative bedCount safely clamped to 0
        CityDistrictModule.HappinessBreakdown negBeds = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 3, -5, 0, false, 0);
        checkEq(-6, negBeds.housing(), "negative bedCount treated as 0 -> -6");
        checkEq(0, negBeds.beds(), "stored beds clamped to 0");

        // 3. Component caps (diversity <=25, parks <=15, treasury <=10, civic 5, governance >=0)
        CityDistrictModule.HappinessBreakdown mid = CityDistrictModule.calculateHappinessBreakdown(
                3, 1, 6, 8, 30, true, 0);
        // 40 + 15 + 15 + 5 + 5 + 5 + 0 = 85
        checkEq(15, mid.housing(), "mid housing");
        checkEq(15, mid.diversity(), "3 distinct -> +15");
        checkEq(5, mid.parks(), "1 park -> +5");
        checkEq(5, mid.treasury(), "30 treasury -> +5");
        checkEq(5, mid.civic(), "civic -> +5");
        checkEq(85, mid.total(), "mid thriving city reaches Golden Age 85%");
        checkEq(6, mid.villagers(), "villagers field preserved");
        checkEq(8, mid.beds(), "beds field preserved");
        checkEq(3, mid.distinctDistricts(), "distinctDistricts preserved");
        checkEq(1, mid.parkChunks(), "parkChunks preserved");
        checkEq(30, mid.treasuryAmount(), "treasuryAmount preserved");
        check(mid.hasCivicBonus(), "hasCivicBonus preserved");

        CityDistrictModule.HappinessBreakdown capped = CityDistrictModule.calculateHappinessBreakdown(
                6, 5, 10, 20, 500, true, 10);
        checkEq(25, capped.diversity(), "6 distinct capped at 25");
        checkEq(15, capped.parks(), "5 parks capped at 15");
        checkEq(10, capped.treasury(), "500 treasury capped at 10");
        checkEq(5, capped.civic(), "civic = 5");
        checkEq(10, capped.governance(), "Republic governance = 10");
        checkEq(100, capped.total(), "total clamped at 100");

        // Negative inputs safely clamped
        CityDistrictModule.HappinessBreakdown negatives = CityDistrictModule.calculateHappinessBreakdown(
                -2, -3, -4, -1, -50, false, -10);
        checkEq(0, negatives.diversity(), "neg diversity -> 0");
        checkEq(0, negatives.parks(), "neg parks -> 0");
        checkEq(0, negatives.treasury(), "neg treasury -> 0");
        checkEq(0, negatives.governance(), "neg governance -> 0");
        checkEq(40, negatives.total(), "neg inputs -> base 40");
    }

    private static void testFoodHappinessIntegration() {
        // Zero villagers -> food delta is 0 regardless of satiety/stock
        CityDistrictModule.HappinessBreakdown noVill = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 0, 0, 0, false, 0, 10, 0);
        checkEq(0, noVill.food(), "0 villagers -> 0 food delta");
        checkEq(40, noVill.total(), "0 villagers -> 40% total");

        // Well-fed (>=75%) + stock >= villagers -> +10
        CityDistrictModule.HappinessBreakdown wellFed = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 6, 8, 0, false, 0, 80, 10);
        checkEq(10, wellFed.food(), "satiety 80 & stock 10 >= 6 -> +10 food");
        checkEq(80, wellFed.avgSatiety(), "avgSatiety preserved");
        checkEq(10, wellFed.foodStock(), "foodStock preserved");
        checkEq(65, wellFed.total(), "40 + 15 + 10 = 65");

        // Well-fed (>=75%) but stock < villagers -> falls to +5
        CityDistrictModule.HappinessBreakdown lowStock = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 6, 8, 0, false, 0, 80, 3);
        checkEq(5, lowStock.food(), "satiety 80 & stock 3 < 6 -> +5 food");
        checkEq(60, lowStock.total(), "40 + 15 + 5 = 60");

        // Neutral satiety (40..59) -> 0
        CityDistrictModule.HappinessBreakdown neutralFood = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 6, 6, 0, false, 0, 45, 0);
        checkEq(0, neutralFood.food(), "satiety 45 -> 0 food delta");
        checkEq(50, neutralFood.total(), "40 + 10 + 0 = 50");

        // Hungry (20..39) -> -8
        CityDistrictModule.HappinessBreakdown hungry = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 6, 6, 0, false, 0, 25, 0);
        checkEq(-8, hungry.food(), "satiety 25 -> -8 food delta");
        checkEq(42, hungry.total(), "40 + 10 - 8 = 42");

        // Starving (<20) -> -15
        CityDistrictModule.HappinessBreakdown starving = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 6, 2, 0, false, 0, 10, 0);
        checkEq(-15, starving.food(), "satiety 10 -> -15 food delta");
        checkEq(-8, starving.housing(), "4 missing beds -> -8 housing");
        checkEq(17, starving.total(), "40 - 8 - 15 = 17");
    }

    private static void testTierLabelsAndBars() {
        check("§cУныние".equals(CityDistrictModule.happinessTierLabel(0)), "0% -> Уныние");
        check("§cУныние".equals(CityDistrictModule.happinessTierLabel(44)), "44% -> Уныние");
        check("§eСпокойствие".equals(CityDistrictModule.happinessTierLabel(45)), "45% -> Спокойствие");
        check("§eСпокойствие".equals(CityDistrictModule.happinessTierLabel(69)), "69% -> Спокойствие");
        check("§aПроцветание".equals(CityDistrictModule.happinessTierLabel(70)), "70% -> Процветание");
        check("§aПроцветание".equals(CityDistrictModule.happinessTierLabel(84)), "84% -> Процветание");
        check("§6Золотой век".equals(CityDistrictModule.happinessTierLabel(85)), "85% -> Золотой век");
        check("§6Золотой век".equals(CityDistrictModule.happinessTierLabel(100)), "100% -> Золотой век");

        String bar0 = CityDistrictModule.formatHappinessBar(0);
        String bar80 = CityDistrictModule.formatHappinessBar(80);
        String bar100 = CityDistrictModule.formatHappinessBar(100);
        check(bar0.contains("░░░░░░░░░░") && !bar0.contains("█"), "0% bar has 0 filled blocks: " + bar0);
        check(bar80.contains("████████") && bar80.contains("░░"), "80% bar has 8 filled + 2 empty: " + bar80);
        check(bar100.contains("██████████") && !bar100.contains("░"), "100% bar has 10 filled blocks: " + bar100);
    }

    private static void testWorkshopAndQuestMultipliers() {
        // Workshop speed multiplier
        checkClose(1.15, CityDistrictModule.workshopSpeedMultiplier(30), "30% -> 1.15x slower");
        checkClose(1.15, CityDistrictModule.workshopSpeedMultiplier(44), "44% -> 1.15x slower");
        checkClose(1.0, CityDistrictModule.workshopSpeedMultiplier(45), "45% -> 1.0x");
        checkClose(1.0, CityDistrictModule.workshopSpeedMultiplier(69), "69% -> 1.0x");
        checkClose(0.85, CityDistrictModule.workshopSpeedMultiplier(70), "70% -> 0.85x");
        checkClose(0.85, CityDistrictModule.workshopSpeedMultiplier(84), "84% -> 0.85x");
        checkClose(0.75, CityDistrictModule.workshopSpeedMultiplier(85), "85% -> 0.75x");
        checkClose(0.75, CityDistrictModule.workshopSpeedMultiplier(100), "100% -> 0.75x");

        // Workshop bonus output chance
        checkClose(0.0, CityDistrictModule.workshopBonusOutputChance(40), "40% -> 0.0 bonus chance");
        checkClose(0.0, CityDistrictModule.workshopBonusOutputChance(69), "69% -> 0.0 bonus chance");
        checkClose(0.15, CityDistrictModule.workshopBonusOutputChance(70), "70% -> 0.15 bonus chance");
        checkClose(0.15, CityDistrictModule.workshopBonusOutputChance(84), "84% -> 0.15 bonus chance");
        checkClose(0.25, CityDistrictModule.workshopBonusOutputChance(85), "85% -> 0.25 bonus chance");
        checkClose(0.25, CityDistrictModule.workshopBonusOutputChance(100), "100% -> 0.25 bonus chance");

        // Quest reward multiplier
        checkClose(1.0, CityDistrictModule.questRewardMultiplier(50), "50% -> 1.0x quest");
        checkClose(1.0, CityDistrictModule.questRewardMultiplier(84), "84% -> 1.0x quest");
        checkClose(1.10, CityDistrictModule.questRewardMultiplier(85), "85% -> 1.10x quest");
        checkClose(1.10, CityDistrictModule.questRewardMultiplier(100), "100% -> 1.10x quest");

        // Diplomacy effective quest reward with happiness
        checkEq(14, CityDiplomacyAndEventsModule.calculateEffectiveQuestReward(CityGovernance.CityType.SULTANATE, 14, 70),
                "Normal city at 70% gets base 14");
        checkEq(15, CityDiplomacyAndEventsModule.calculateEffectiveQuestReward(CityGovernance.CityType.SULTANATE, 14, 85),
                "Normal city at 85% gets +10% -> 15");
        checkEq(22, CityDiplomacyAndEventsModule.calculateEffectiveQuestReward(CityGovernance.CityType.FREE_CITY, 20, 90),
                "Base 20 at 90% -> 22");
        checkEq(6, CityDiplomacyAndEventsModule.calculateEffectiveQuestReward(CityGovernance.CityType.FREE_CITY, 5, 85),
                "Base 5 at 85% gets at least +1 -> 6");
        checkEq(15, CityDiplomacyAndEventsModule.calculateEffectiveQuestReward(CityGovernance.CityType.KINGDOM, 12, 70),
                "Kingdom at 70%: 12 * 1.25 = 15");
        checkEq(17, CityDiplomacyAndEventsModule.calculateEffectiveQuestReward(CityGovernance.CityType.KINGDOM, 12, 85),
                "Kingdom at 85%: 15 * 1.10 = 16.5 -> 17");

        // VillagerWorkModule effectiveCycleSeconds
        checkEq(48, VillagerWorkModule.effectiveCycleSeconds(1, 30), "T1 unhappy: 42*1.15 -> 48");
        checkEq(42, VillagerWorkModule.effectiveCycleSeconds(1, 55), "T1 calm: 42");
        checkEq(36, VillagerWorkModule.effectiveCycleSeconds(1, 75), "T1 prosperous: 42*0.85 -> 36");
        checkEq(32, VillagerWorkModule.effectiveCycleSeconds(1, 90), "T1 golden: 42*0.75 -> 32");

        checkEq(39, VillagerWorkModule.effectiveCycleSeconds(2, 30), "T2 unhappy: 34*1.15 -> 39");
        checkEq(34, VillagerWorkModule.effectiveCycleSeconds(2, 55), "T2 calm: 34");
        checkEq(29, VillagerWorkModule.effectiveCycleSeconds(2, 75), "T2 prosperous: 34*0.85 -> 29");
        checkEq(26, VillagerWorkModule.effectiveCycleSeconds(2, 90), "T2 golden: 34*0.75 -> 26");

        checkEq(30, VillagerWorkModule.effectiveCycleSeconds(3, 30), "T3 unhappy: 26*1.15 -> 30");
        checkEq(26, VillagerWorkModule.effectiveCycleSeconds(3, 55), "T3 calm: 26");
        checkEq(22, VillagerWorkModule.effectiveCycleSeconds(3, 75), "T3 prosperous: 26*0.85 -> 22");
        checkEq(20, VillagerWorkModule.effectiveCycleSeconds(3, 90), "T3 golden: 26*0.75 -> 20");
        check(VillagerWorkModule.effectiveCycleSeconds(3, 100) >= 12, "clamped min 12s");

        // Hungry worker slowdown (satiety < 30 -> +35% cycle time)
        checkEq(42, VillagerWorkModule.effectiveCycleSeconds(1, 55, 30), "satiety 30 is NOT hungry -> 42s");
        checkEq(57, VillagerWorkModule.effectiveCycleSeconds(1, 55, 29), "satiety 29 is hungry: 42*1.35 = 56.7 -> 57s");
        checkEq(35, VillagerWorkModule.effectiveCycleSeconds(3, 55, 10), "T3 calm hungry: 26*1.35 = 35.1 -> 35s");
        checkEq(26, VillagerWorkModule.effectiveCycleSeconds(3, 90, 15), "T3 golden hungry: 26*0.75*1.35 = 26.325 -> 26s");
        check(VillagerWorkModule.effectiveCycleSeconds(2, 75, 10) > VillagerWorkModule.effectiveCycleSeconds(2, 75, 80),
                "Hungry worker must be slower than fed worker");

        // Bonus output eligibility (never duplicate unstackable gear/books)
        check(VillagerWorkModule.canReceiveHappinessBonusOutput(Material.WHEAT, 64), "WHEAT stackable eligible");
        check(VillagerWorkModule.canReceiveHappinessBonusOutput(Material.ARROW, 64), "ARROW stackable eligible");
        check(!VillagerWorkModule.canReceiveHappinessBonusOutput(Material.IRON_SWORD, 1), "IRON_SWORD not eligible");
        check(!VillagerWorkModule.canReceiveHappinessBonusOutput(Material.ENCHANTED_BOOK, 1), "ENCHANTED_BOOK not eligible");
        check(!VillagerWorkModule.canReceiveHappinessBonusOutput(null, 64), "null not eligible");
    }

    private static void testFormattingHelpers() {
        CityDistrictModule.HappinessBreakdown low = CityDistrictModule.calculateHappinessBreakdown(
                0, 0, 6, 2, 0, false, 0, 15, 0);
        List<String> lines = CityDistrictModule.formatHappinessBreakdownLines(low);
        checkEq(8, lines.size(), "breakdown must have exactly 8 component lines (incl. food)");
        check(lines.stream().anyMatch(s -> s.contains("Питание")), "breakdown includes food line");

        List<String> lowTips = CityDistrictModule.formatHappinessTips(low);
        check(!lowTips.isEmpty(), "low happiness city must receive actionable tips");
        check(lowTips.stream().anyMatch(s -> s.contains("кроват")), "overcrowded city tip mentions beds");
        check(lowTips.stream().anyMatch(s -> s.contains("setbarn") || s.contains("Амбар")),
                "starving city tip mentions /city setbarn or Barn");

        CityDistrictModule.HappinessBreakdown maxed = CityDistrictModule.calculateHappinessBreakdown(
                6, 3, 8, 12, 60, true, 10);
        List<String> maxPerks = CityDistrictModule.formatHappinessActivePerks(maxed.total());
        check(maxPerks.stream().anyMatch(s -> s.contains("Удача")), "Golden Age perks mention Luck");
        check(maxPerks.stream().anyMatch(s -> s.contains("25%")), "Golden Age perks mention 25% workshop bonus");

        List<String> lowPerks = CityDistrictModule.formatHappinessActivePerks(low.total());
        check(lowPerks.stream().anyMatch(s -> s.contains("55%") || s.contains("приостановлен")),
                "Low happiness perks explain growth pause");

        // Food source clarity hints
        String noBarnNoFood = CityDistrictModule.formatFoodSourceHint(false, 0);
        check(noBarnNoFood.contains("/city setbarn") && noBarnNoFood.contains("Фермера"),
                "No barn + 0 food must tell player to use /city setbarn or worker chests: " + noBarnNoFood);
        String workerFoodOnly = CityDistrictModule.formatFoodSourceHint(false, 12);
        check(workerFoodOnly.contains("Фермера") && workerFoodOnly.contains("/city setbarn"),
                "Worker food only explains source + optional barn: " + workerFoodOnly);
        String barnWithFood = CityDistrictModule.formatFoodSourceHint(true, 30);
        check(barnWithFood.contains("Амбар") && barnWithFood.contains("Фермера"),
                "Barn + food explains both sources: " + barnWithFood);
        String emptyBarn = CityDistrictModule.formatFoodSourceHint(true, 0);
        check(emptyBarn.contains("пуст") && emptyBarn.contains("/city setbarn"),
                "Empty barn tells player to restock: " + emptyBarn);
    }
}
