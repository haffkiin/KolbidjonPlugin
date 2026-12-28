package com.novisvet.kolbidjon;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;

public final class CityMigrationCheck {

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("FAIL: " + message);
        }
    }

    public static void main(String[] args) {
        // 1. Passport prefix & number formatting
        check("SRB".equals(CityMigrationModule.buildCityPassportPrefix("Сербия", "city_0b902973")),
                "Сербия prefix should be SRB, got " + CityMigrationModule.buildCityPassportPrefix("Сербия", "city_0b902973"));
        check("SVR".equals(CityMigrationModule.buildCityPassportPrefix("Северный-Сосык", "city_dcf4852e")),
                "Северный-Сосык prefix should be SVR, got " + CityMigrationModule.buildCityPassportPrefix("Северный-Сосык", "city_dcf4852e"));
        check("FDR".equals(CityMigrationModule.buildCityPassportPrefix("Федерация Супер-Земля", "city_e0ef6039")),
                "Федерация prefix should be FDR, got " + CityMigrationModule.buildCityPassportPrefix("Федерация Супер-Земля", "city_e0ef6039"));
        check("AST".equals(CityMigrationModule.buildCityPassportPrefix("Астана", "city_1")),
                "Астана prefix should be AST, got " + CityMigrationModule.buildCityPassportPrefix("Астана", "city_1"));
        check("UFA".equals(CityMigrationModule.buildCityPassportPrefix("Уфа", "city_2")),
                "Уфа prefix should be UFA, got " + CityMigrationModule.buildCityPassportPrefix("Уфа", "city_2"));
        check("NRM".equals(CityMigrationModule.buildCityPassportPrefix("§6§lNew Rome", "city_3"))
                        || "NEW".equals(CityMigrationModule.buildCityPassportPrefix("§6§lNew Rome", "city_3")),
                "Color codes stripped cleanly");
        check("CTY".equals(CityMigrationModule.buildCityPassportPrefix("   ", "")),
                "Blank name and id should fall back to CTY");

        check("SRB-0042".equals(CityMigrationModule.formatPassportNumber("Сербия", "city_0b902973", 42)),
                "Passport format SRB-0042");
        check("SRB-0001".equals(CityMigrationModule.formatPassportNumber("Сербия", "city_0b902973", 0)),
                "Sequence <= 0 clamped to 0001");
        check("SRB-12345".equals(CityMigrationModule.formatPassportNumber("Сербия", "city_0b902973", 12345)),
                "Large sequence formats without truncation");

        // 2. Eligibility guard (never touch special NPCs, Silicon Valley workers, Janissaries)
        check(CityMigrationModule.isMigrationEligibleData(true, false, false, false, false),
                "Normal living city villager is eligible");
        check(!CityMigrationModule.isMigrationEligibleData(false, false, false, false, false),
                "Invalid entity is ineligible");
        check(!CityMigrationModule.isMigrationEligibleData(true, true, false, false, false),
                "Dead entity is ineligible");
        check(!CityMigrationModule.isMigrationEligibleData(true, false, true, false, false),
                "Special NPC is ineligible");
        check(!CityMigrationModule.isMigrationEligibleData(true, false, false, true, false),
                "Silicon Valley baby engineer is ineligible");
        check(!CityMigrationModule.isMigrationEligibleData(true, false, false, false, true),
                "Janissary guard is ineligible");

        // 3. Loyalty cycle deltas & clamping
        CityMigrationModule.LoyaltyCycleResult goodNeutral =
                CityMigrationModule.calculateCycleLoyalty(75, true, true, 60, 0);
        check(goodNeutral.delta() == 5 && goodNeutral.newLoyalty() == 80,
                "Good conditions + neutral happiness => +5 (80), got " + goodNeutral);

        CityMigrationModule.LoyaltyCycleResult goodHigh =
                CityMigrationModule.calculateCycleLoyalty(75, true, true, 75, 0);
        check(goodHigh.delta() == 11 && goodHigh.happinessDelta() == 6 && goodHigh.goodConditionsDelta() == 5
                        && goodHigh.newLoyalty() == 86,
                "Good conditions + 75% happiness => +11 (86), got " + goodHigh);

        CityMigrationModule.LoyaltyCycleResult goodGolden =
                CityMigrationModule.calculateCycleLoyalty(95, true, true, 88, 0);
        check(goodGolden.delta() == 15 && goodGolden.happinessDelta() == 10 && goodGolden.newLoyalty() == 100,
                "Golden age >=85% => +15 clamped to 100, got " + goodGolden);

        CityMigrationModule.LoyaltyCycleResult noWorkOnly =
                CityMigrationModule.calculateCycleLoyalty(60, false, true, 60, 0);
        check(noWorkOnly.workDelta() == -4 && noWorkOnly.goodConditionsDelta() == 0 && noWorkOnly.newLoyalty() == 56,
                "No work only => -4, got " + noWorkOnly);

        CityMigrationModule.LoyaltyCycleResult noBedOnly =
                CityMigrationModule.calculateCycleLoyalty(60, true, false, 60, 0);
        check(noBedOnly.bedDelta() == -5 && noBedOnly.goodConditionsDelta() == 0 && noBedOnly.newLoyalty() == 55,
                "No bed only => -5, got " + noBedOnly);

        CityMigrationModule.LoyaltyCycleResult miserable =
                CityMigrationModule.calculateCycleLoyalty(10, false, false, 40, 0);
        check(miserable.workDelta() == -4 && miserable.bedDelta() == -5 && miserable.happinessDelta() == -6
                        && miserable.delta() == -15 && miserable.newLoyalty() == 0,
                "No work + no bed + <45% happiness => -15 clamped to 0, got " + miserable);

        CityMigrationModule.LoyaltyCycleResult midLowHappy =
                CityMigrationModule.calculateCycleLoyalty(50, true, true, 50, 0);
        check(midLowHappy.happinessDelta() == -3 && midLowHappy.goodConditionsDelta() == 5
                        && midLowHappy.delta() == 2 && midLowHappy.newLoyalty() == 52,
                "Happiness 45..54 => -3, good conditions +5 => +2, got " + midLowHappy);

        CityMigrationModule.LoyaltyCycleResult oneStrikeAbuse =
                CityMigrationModule.calculateCycleLoyalty(57, true, true, 60, 1);
        check(oneStrikeAbuse.goodConditionsDelta() == 0 && oneStrikeAbuse.abusePenaltyDelta() == 0
                        && oneStrikeAbuse.newLoyalty() == 57,
                "1 recent abuse strike blocks good conditions bonus, got " + oneStrikeAbuse);

        CityMigrationModule.LoyaltyCycleResult repeatedAbuse =
                CityMigrationModule.calculateCycleLoyalty(40, true, true, 60, 2);
        check(repeatedAbuse.goodConditionsDelta() == 0 && repeatedAbuse.abusePenaltyDelta() == -3
                        && repeatedAbuse.newLoyalty() == 37,
                "2+ recent abuse strikes add -3 cycle penalty, got " + repeatedAbuse);

        CityMigrationModule.LoyaltyCycleResult starving =
                CityMigrationModule.calculateCycleLoyalty(60, true, true, 60, 0, 25);
        check(starving.hungerDelta() == -6 && starving.goodConditionsDelta() == 0
                        && starving.delta() == -6 && starving.newLoyalty() == 54,
                "Starving (satiety < 30) gives -6 and blocks good conditions bonus, got " + starving);

        CityMigrationModule.LoyaltyCycleResult fedWell =
                CityMigrationModule.calculateCycleLoyalty(60, true, true, 60, 0, 30);
        check(fedWell.hungerDelta() == 0 && fedWell.goodConditionsDelta() == 5
                        && fedWell.newLoyalty() == 65,
                "Satiety 30 is not starving and keeps good conditions +5, got " + fedWell);

        // 4. Abuse hit & Gift appeasing
        check(CityMigrationModule.applyAbuseDamage(75) == 57, "Abuse hit deducts 18 (75 -> 57)");
        check(CityMigrationModule.applyAbuseDamage(10) == 0, "Abuse hit clamps at 0");
        check(CityMigrationModule.applyGiftBonus(50) == 62, "Gift adds +12 (50 -> 62)");
        check(CityMigrationModule.applyGiftBonus(95) == 100, "Gift clamps at 100");
        check(CityMigrationModule.isGiftMaterial(Material.BREAD), "BREAD is gift");
        check(CityMigrationModule.isGiftMaterial(Material.GOLDEN_CARROT), "GOLDEN_CARROT is gift");
        check(CityMigrationModule.isGiftMaterial(Material.COOKED_BEEF), "COOKED_BEEF is gift");
        check(CityMigrationModule.isGiftMaterial(Material.EMERALD), "EMERALD is gift");
        check(!CityMigrationModule.isGiftMaterial(Material.PAPER), "PAPER is NOT gift (it is passport tool)");
        check(!CityMigrationModule.isGiftMaterial(Material.DIRT), "DIRT is NOT gift");
        check(CityMigrationModule.isGiftMaterial(Material.BREAD, false), "Plain BREAD is gift");
        check(!CityMigrationModule.isGiftMaterial(Material.BREAD, true), "Custom Kolbidjon BREAD must NOT be consumed as gift");
        check(!CityMigrationModule.isGiftMaterial(Material.EMERALD, true), "Custom EMERALD must NOT be consumed as gift");
        check(CityMigrationModule.isPassportPaper(Material.PAPER, false), "Plain PAPER is valid passport paper");
        check(!CityMigrationModule.isPassportPaper(Material.PAPER, true), "Custom PAPER/scroll must NOT be consumed as passport paper");

        // 5. Primary defection reason selection
        check(CityMigrationModule.selectPrimaryDefectionReason(1, false, false, 30, 5, 5)
                        == CityMigrationModule.MigrationReason.ABUSE,
                "Abuse always takes top priority");
        check(CityMigrationModule.selectPrimaryDefectionReason(0, false, false, 40, 4, 1)
                        == CityMigrationModule.MigrationReason.NO_WORK,
                "Longer unemployment beats shorter homelessness");
        check(CityMigrationModule.selectPrimaryDefectionReason(0, false, false, 40, 2, 2)
                        == CityMigrationModule.MigrationReason.NO_BED,
                "Equal ticks prefers NO_BED");
        check(CityMigrationModule.selectPrimaryDefectionReason(0, true, false, 70, 0, 1)
                        == CityMigrationModule.MigrationReason.NO_BED,
                "Missing bed only => NO_BED");
        check(CityMigrationModule.selectPrimaryDefectionReason(0, false, true, 70, 1, 0)
                        == CityMigrationModule.MigrationReason.NO_WORK,
                "Missing work only => NO_WORK");
        check(CityMigrationModule.selectPrimaryDefectionReason(0, true, true, 42, 0, 0)
                        == CityMigrationModule.MigrationReason.LOW_HAPPINESS,
                "Low happiness with work+bed => LOW_HAPPINESS");
        check(CityMigrationModule.selectPrimaryDefectionReason(0, true, true, 65, 0, 0)
                        == CityMigrationModule.MigrationReason.NONE,
                "Healthy villager has NONE reason");
        check(CityMigrationModule.selectPrimaryDefectionReason(0, false, false, 40, 5, 5, 20)
                        == CityMigrationModule.MigrationReason.HUNGER,
                "Starving (<30) takes priority over no-work/no-bed/low-happiness");
        check(CityMigrationModule.selectPrimaryDefectionReason(1, true, true, 70, 0, 0, 15)
                        == CityMigrationModule.MigrationReason.ABUSE,
                "Abuse still takes priority over hunger");

        // 6. Defection guardrails (enabled, adult, min villagers, city cooldown, villager cooldown, threshold, reason)
        long now = 10_000_000L;
        long oldTime = now - 90 * 60_000L;
        long recentCity = now - 10 * 60_000L;
        long recentVillager = now - 30 * 60_000L;

        check(CityMigrationModule.canVillagerDefect(true, true, 5, 2, now, oldTime, 25, oldTime, 60,
                25, 25, CityMigrationModule.MigrationReason.NO_WORK),
                "All conditions met at exact threshold 25 -> can defect");
        check(!CityMigrationModule.canVillagerDefect(false, true, 5, 2, now, oldTime, 25, oldTime, 60,
                10, 25, CityMigrationModule.MigrationReason.ABUSE),
                "Migration disabled -> cannot defect");
        check(!CityMigrationModule.canVillagerDefect(true, false, 5, 2, now, oldTime, 25, oldTime, 60,
                10, 25, CityMigrationModule.MigrationReason.ABUSE),
                "Baby villager -> cannot defect alone");
        check(!CityMigrationModule.canVillagerDefect(true, true, 2, 2, now, oldTime, 25, oldTime, 60,
                10, 25, CityMigrationModule.MigrationReason.ABUSE),
                "City at min-city-villagers (2 <= 2) -> protected from losing villagers");
        check(!CityMigrationModule.canVillagerDefect(true, true, 5, 2, now, recentCity, 25, oldTime, 60,
                10, 25, CityMigrationModule.MigrationReason.ABUSE),
                "City emigration cooldown active -> blocked");
        check(!CityMigrationModule.canVillagerDefect(true, true, 5, 2, now, oldTime, 25, recentVillager, 60,
                10, 25, CityMigrationModule.MigrationReason.ABUSE),
                "Individual villager cooldown active -> blocked");
        check(!CityMigrationModule.canVillagerDefect(true, true, 5, 2, now, oldTime, 25, oldTime, 60,
                26, 25, CityMigrationModule.MigrationReason.NO_WORK),
                "Loyalty above threshold (26 > 25) -> blocked");
        check(!CityMigrationModule.canVillagerDefect(true, true, 5, 2, now, oldTime, 25, oldTime, 60,
                15, 25, CityMigrationModule.MigrationReason.NONE),
                "No real reason -> blocked");

        // 7. Destination city scoring & selection
        List<CityMigrationModule.CityCandidate> candidates = List.of(
                new CityMigrationModule.CityCandidate("src", 50, 6, 12, 8, false),
                new CityMigrationModule.CityCandidate("raided", 95, 4, 14, 10, true),
                new CityMigrationModule.CityCandidate("full_no_beds", 90, 12, 12, 10, false),
                new CityMigrationModule.CityCandidate("similar_happy", 58, 4, 12, 8, false),
                new CityMigrationModule.CityCandidate("illegal_ok", 75, 12, 12, 16, false),
                new CityMigrationModule.CityCandidate("good_city", 72, 5, 14, 10, false)
        );
        CityMigrationModule.CityCandidate picked = CityMigrationModule.selectBestDestinationCity(
                "src", 50, CityMigrationModule.MigrationReason.NO_WORK, candidates);
        check(picked != null && "good_city".equals(picked.cityId()),
                "Should prefer legal capacity city over raided/full/over-cap, got " + picked);

        // When fleeing ABUSE, destination with happiness >= 55 qualifies even if source happiness is 60!
        List<CityMigrationModule.CityCandidate> abuseCandidates = List.of(
                new CityMigrationModule.CityCandidate("src", 60, 6, 12, 8, false),
                new CityMigrationModule.CityCandidate("safe_haven", 56, 3, 12, 6, false)
        );
        CityMigrationModule.CityCandidate abusePicked = CityMigrationModule.selectBestDestinationCity(
                "src", 60, CityMigrationModule.MigrationReason.ABUSE, abuseCandidates);
        check(abusePicked != null && "safe_haven".equals(abusePicked.cityId()),
                "Abuse escape accepts dest with happiness >= 55, got " + abusePicked);

        // Same scenario for NO_WORK fails because 56 < 60 + 10
        CityMigrationModule.CityCandidate noWorkPicked = CityMigrationModule.selectBestDestinationCity(
                "src", 60, CityMigrationModule.MigrationReason.NO_WORK, abuseCandidates);
        check(noWorkPicked == null, "Non-abuse requires +10 happiness over source");

        // Over-cap city with spare beds is accepted as fallback -> arrives as ILLEGAL
        List<CityMigrationModule.CityCandidate> illegalOnly = List.of(
                new CityMigrationModule.CityCandidate("src", 40, 6, 12, 4, false),
                new CityMigrationModule.CityCandidate("crowded_rich", 80, 12, 12, 16, false)
        );
        CityMigrationModule.CityCandidate illegalPicked = CityMigrationModule.selectBestDestinationCity(
                "src", 40, CityMigrationModule.MigrationReason.LOW_HAPPINESS, illegalOnly);
        check(illegalPicked != null && "crowded_rich".equals(illegalPicked.cityId()),
                "Over-cap city with spare beds is eligible");
        check(CityMigrationModule.determineArrivalStatus(illegalPicked.villagers(), illegalPicked.villagerCap())
                        == CityMigrationModule.PassportStatus.ILLEGAL,
                "Over-cap destination assigns ILLEGAL status");
        check(CityMigrationModule.determineArrivalStatus(5, 12) == CityMigrationModule.PassportStatus.MIGRANT,
                "Under-cap destination assigns MIGRANT status");

        // 7b. Well-fed city scoring bonus & HUNGER destination filtering
        List<CityMigrationModule.CityCandidate> foodCandidates = List.of(
                new CityMigrationModule.CityCandidate("src", 55, 6, 12, 8, false, 20, 0),
                new CityMigrationModule.CityCandidate("starving_dest", 70, 4, 12, 8, false, 25, 0),
                new CityMigrationModule.CityCandidate("well_fed_dest", 55, 4, 12, 8, false, 85, 20)
        );
        CityMigrationModule.CityCandidate hungerPicked = CityMigrationModule.selectBestDestinationCity(
                "src", 55, CityMigrationModule.MigrationReason.HUNGER, foodCandidates);
        check(hungerPicked != null && "well_fed_dest".equals(hungerPicked.cityId()),
                "Starving villager skips starving city and picks well-fed city, got " + hungerPicked);

        List<CityMigrationModule.CityCandidate> equalHappyFood = List.of(
                new CityMigrationModule.CityCandidate("src", 40, 6, 12, 8, false, 70, 10),
                new CityMigrationModule.CityCandidate("a_low_food", 75, 4, 12, 8, false, 50, 0),
                new CityMigrationModule.CityCandidate("b_rich_food", 75, 4, 12, 8, false, 90, 30)
        );
        CityMigrationModule.CityCandidate bestFed = CityMigrationModule.selectBestDestinationCity(
                "src", 40, CityMigrationModule.MigrationReason.NO_WORK, equalHappyFood);
        check(bestFed != null && "b_rich_food".equals(bestFed.cityId()),
                "Destination scoring gives bonus to well-fed city, got " + bestFed);

        // 8. Naturalization transition
        CityMigrationModule.NaturalizationResult natMigrant = CityMigrationModule.applyNaturalization(
                CityMigrationModule.PassportStatus.MIGRANT, "city_b", "city_b", 55, "SRB-0009");
        check(natMigrant.changed()
                        && natMigrant.status() == CityMigrationModule.PassportStatus.CITIZEN
                        && natMigrant.loyalty() == 70
                        && "SRB-0009".equals(natMigrant.passportNo())
                        && "city_b".equals(natMigrant.citizenship()),
                "Migrant naturalizes to CITIZEN with loyalty 70 and fresh passport");

        CityMigrationModule.NaturalizationResult natHappyIllegal = CityMigrationModule.applyNaturalization(
                CityMigrationModule.PassportStatus.ILLEGAL, "city_b", "city_b", 84, "SRB-0010");
        check(natHappyIllegal.changed()
                        && natHappyIllegal.status() == CityMigrationModule.PassportStatus.CITIZEN
                        && natHappyIllegal.loyalty() == 84,
                "Happy illegal keeps higher loyalty (84) on naturalization");

        CityMigrationModule.NaturalizationResult natAlready = CityMigrationModule.applyNaturalization(
                CityMigrationModule.PassportStatus.CITIZEN, "city_b", "city_b", 80, "SRB-0011");
        check(!natAlready.changed(), "Already CITIZEN of same city does not re-naturalize");

        // 9. Pending migrant serialization round-trip (unloaded destination chunks)
        CityMigrationModule.PendingMigrant pm = new CityMigrationModule.PendingMigrant(
                "Юсуф", "farmer", 3, 45, "city_a", "city_a",
                CityMigrationModule.MigrationReason.ABUSE, "SRB-0007",
                CityMigrationModule.PassportStatus.MIGRANT, 1700000000000L
        );
        String encoded = pm.serialize();
        CityMigrationModule.PendingMigrant decoded = CityMigrationModule.PendingMigrant.deserialize(encoded);
        check(decoded != null
                        && "Юсуф".equals(decoded.name())
                        && "farmer".equals(decoded.professionKey())
                        && decoded.villagerLevel() == 3
                        && decoded.villagerXp() == 45
                        && "city_a".equals(decoded.originCity())
                        && decoded.reason() == CityMigrationModule.MigrationReason.ABUSE
                        && "SRB-0007".equals(decoded.passportNo())
                        && decoded.arrivalStatus() == CityMigrationModule.PassportStatus.MIGRANT,
                "PendingMigrant round-trip failed: " + decoded);
        check(CityMigrationModule.PendingMigrant.deserialize("broken|data") == null,
                "Malformed PendingMigrant returns null safely");

        // 10. Log capping (max 10 entries)
        List<String> log = new ArrayList<>();
        for (int i = 1; i <= 15; i++) {
            log = CityMigrationModule.appendCappedLog(log, "entry-" + i, 10);
        }
        check(log.size() == 10 && "entry-6".equals(log.get(0)) && "entry-15".equals(log.get(9)),
                "Capped log keeps latest 10 entries");

        // 11. UI formatting: loyalty bar & Russian reason labels
        String highBar = CityMigrationModule.formatLoyaltyBar(85);
        String midBar = CityMigrationModule.formatLoyaltyBar(50);
        String lowBar = CityMigrationModule.formatLoyaltyBar(20);
        check(highBar.contains("§a") && highBar.contains("████████"), "High loyalty bar green: " + highBar);
        check(midBar.contains("§e") && midBar.contains("█████"), "Mid loyalty bar yellow: " + midBar);
        check(lowBar.contains("§c") && lowBar.contains("██"), "Low loyalty bar red: " + lowBar);

        check("избиения".equals(CityMigrationModule.MigrationReason.ABUSE.russianShort()), "ABUSE label");
        check("голод / нет еды".equals(CityMigrationModule.MigrationReason.HUNGER.russianShort()), "HUNGER label");
        check("нет работы".equals(CityMigrationModule.MigrationReason.NO_WORK.russianShort()), "NO_WORK label");
        check("нет кровати".equals(CityMigrationModule.MigrationReason.NO_BED.russianShort()), "NO_BED label");
        check("низкое счастье города".equals(CityMigrationModule.MigrationReason.LOW_HAPPINESS.russianShort()), "LOW_HAPPINESS label");
        check("Гражданин".equals(CityMigrationModule.PassportStatus.CITIZEN.russianLabel()), "CITIZEN label");
        check("Мигрант".equals(CityMigrationModule.PassportStatus.MIGRANT.russianLabel()), "MIGRANT label");
        check("Нелегал".equals(CityMigrationModule.PassportStatus.ILLEGAL.russianLabel()), "ILLEGAL label");

        System.out.println("PASS: CityMigrationCheck — passports, loyalty math, abuse/gifts, guardrails, destination scoring, naturalization, pending migrants, formatting");
    }
}
