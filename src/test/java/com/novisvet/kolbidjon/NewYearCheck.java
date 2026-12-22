package com.novisvet.kolbidjon;

import org.bukkit.Material;

public final class NewYearCheck {

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        // 1. Starfall replacement
        require(NewYearModule.shouldReplaceStarfall(true, true),
                "New Year must replace starfall when both enabled and replace-starfall are true");
        require(!NewYearModule.shouldReplaceStarfall(false, true),
                "Disabled New Year must not replace starfall");
        require(!NewYearModule.shouldReplaceStarfall(true, false),
                "replace-starfall=false must leave starfall active");

        // 2. Anti-abuse tree validation: wild spruce tree (0 persistent leaves) MUST FAIL
        NewYearModule.TreeAssessment wildTree = NewYearModule.evaluateTree(
                6, 30, 0, 4, 4, 4, 10, 3, true);
        require(!wildTree.valid(), "Wild spruce tree without player-placed leaves must fail");
        require(wildTree.tier() == 0, "Invalid tree must have tier 0");
        require(!wildTree.missingReasons().isEmpty(), "Invalid tree must explain missing requirements");

        // 3. Anti-abuse: missing lanterns or topper or ornaments MUST FAIL
        NewYearModule.TreeAssessment noLanterns = NewYearModule.evaluateTree(
                5, 22, 20, 3, 1, 2, 8, 3, true);
        require(!noLanterns.valid(), "Tree with <2 lanterns must fail");

        NewYearModule.TreeAssessment noTopper = NewYearModule.evaluateTree(
                5, 22, 20, 3, 3, 1, 8, 3, false);
        require(!noTopper.valid(), "Tree without topper star must fail");

        NewYearModule.TreeAssessment monoOrnaments = NewYearModule.evaluateTree(
                5, 22, 20, 3, 3, 1, 8, 1, true);
        require(!monoOrnaments.valid(), "Tree with only 1 ornament color/type must fail");

        // 4. Valid Tier 1, Tier 2, Tier 3 trees
        NewYearModule.TreeAssessment tier1 = NewYearModule.evaluateTree(
                4, 18, 12, 2, 2, 2, 6, 2, true);
        require(tier1.valid() && tier1.tier() == 1, "Minimal valid tree must be Tier 1, got " + tier1);

        NewYearModule.TreeAssessment tier2 = NewYearModule.evaluateTree(
                6, 34, 24, 4, 4, 4, 14, 3, true);
        require(tier2.valid() && tier2.tier() == 2, "Decorated tree must be Tier 2, got " + tier2);

        NewYearModule.TreeAssessment tier3 = NewYearModule.evaluateTree(
                9, 55, 40, 6, 6, 6, 26, 5, true);
        require(tier3.valid() && tier3.tier() == 3, "Grand royal tree must be Tier 3, got " + tier3);

        // 5. Anti-abuse proximity between different players' trees
        require(NewYearModule.isTreeTooCloseToOther(100, 64, 100, 105, 64, 104, 12),
                "Trees within 12 blocks must be rejected as too close");
        require(!NewYearModule.isTreeTooCloseToOther(100, 64, 100, 120, 64, 100, 12),
                "Trees 20 blocks apart must be allowed");

        // 6. Milk & Cookie chest requirement
        require(NewYearModule.hasMilkAndCookie(true, true), "Cookie + Milk must pass");
        require(!NewYearModule.hasMilkAndCookie(true, false), "Cookie without Milk must fail");
        require(!NewYearModule.hasMilkAndCookie(false, true), "Milk without Cookie must fail");

        // 7. Morning window & pity chance
        require(NewYearModule.isMorningWindow(0), "Tick 0 is morning");
        require(NewYearModule.isMorningWindow(1200), "Tick 1200 is morning");
        require(!NewYearModule.isMorningWindow(13500), "Night tick is not morning");

        double c0 = NewYearModule.computeMorningChance(0.55, 0);
        double c2 = NewYearModule.computeMorningChance(0.55, 2);
        double c10 = NewYearModule.computeMorningChance(0.55, 10);
        require(Math.abs(c0 - 0.55) < 0.001, "Base morning chance mismatch");
        require(c2 > c0, "Dry mornings must increase pity chance");
        require(c10 <= 0.95 + 0.001, "Morning chance must cap at 0.95");

        // 8. Fair rotation weights between players
        double wNever = NewYearModule.computeRecipientWeight(10, -1, 0, false);
        double wLastWinner = NewYearModule.computeRecipientWeight(10, 9, 2, true);
        double wWaiting = NewYearModule.computeRecipientWeight(10, 4, 1, false);
        require(wNever > wWaiting, "Player who never received a gift must have highest priority");
        require(wWaiting > wLastWinner, "Player waiting longer must outweigh last winner");
        require(wLastWinner > 0.0, "Last winner must still have positive weight for solo play");

        require(!NewYearModule.isEligibleForMorningGift(10, 9, 1, true),
                "Player with unopened gift under tree must not get another");
        require(!NewYearModule.isEligibleForMorningGift(10, 10, 1, false),
                "Player who already got a gift today must not get another");
        require(NewYearModule.isEligibleForMorningGift(11, 10, 1, false),
                "Player must be eligible next morning if no unopened gift");

        // 9. Rarity roll scales with tree tier
        require(NewYearModule.rollGiftRarity(1, 0.02) == NewYearModule.GiftRarity.LEGENDARY,
                "Low roll on Tier 1 should be LEGENDARY");
        require(NewYearModule.rollGiftRarity(1, 0.15) == NewYearModule.GiftRarity.RARE,
                "0.15 roll on Tier 1 should be RARE");
        require(NewYearModule.rollGiftRarity(1, 0.50) == NewYearModule.GiftRarity.COMMON,
                "0.50 roll on Tier 1 should be COMMON");
        require(NewYearModule.rollGiftRarity(3, 0.25) == NewYearModule.GiftRarity.LEGENDARY,
                "0.25 roll on Tier 3 (30% legendary) must be LEGENDARY");
        require(NewYearModule.rollGiftRarity(3, 0.65) == NewYearModule.GiftRarity.RARE,
                "0.65 roll on Tier 3 (30% leg + 50% rare) must be RARE");

        // 10. Material classifiers
        require(NewYearModule.isLanternMaterial(Material.LANTERN), "LANTERN must count as lantern");
        require(NewYearModule.isLanternMaterial(Material.SOUL_LANTERN), "SOUL_LANTERN must count as lantern");
        require(NewYearModule.isOrnamentMaterial(Material.RED_WOOL), "RED_WOOL must count as ornament");
        require(NewYearModule.isOrnamentMaterial(Material.AMETHYST_CLUSTER), "AMETHYST_CLUSTER must count as ornament");
        require(NewYearModule.isTopperMaterial(Material.GOLD_BLOCK), "GOLD_BLOCK must count as topper");
        require(!NewYearModule.isTopperMaterial(Material.DIRT), "DIRT must not count as topper");

        // 11. Selectable TreeSize presets (SMALL, MEDIUM, LARGE, GIANT)
        require(NewYearModule.TreeSize.parse("small") == NewYearModule.TreeSize.SMALL, "parse 'small' -> SMALL");
        require(NewYearModule.TreeSize.parse("маленькая") == NewYearModule.TreeSize.SMALL, "parse 'маленькая' -> SMALL");
        require(NewYearModule.TreeSize.parse("малая") == NewYearModule.TreeSize.SMALL, "parse 'малая' -> SMALL");
        require(NewYearModule.TreeSize.parse("medium") == NewYearModule.TreeSize.MEDIUM, "parse 'medium' -> MEDIUM");
        require(NewYearModule.TreeSize.parse("средняя") == NewYearModule.TreeSize.MEDIUM, "parse 'средняя' -> MEDIUM");
        require(NewYearModule.TreeSize.parse("large") == NewYearModule.TreeSize.LARGE, "parse 'large' -> LARGE");
        require(NewYearModule.TreeSize.parse("большая") == NewYearModule.TreeSize.LARGE, "parse 'большая' -> LARGE");
        require(NewYearModule.TreeSize.parse("giant") == NewYearModule.TreeSize.GIANT, "parse 'giant' -> GIANT");
        require(NewYearModule.TreeSize.parse("гигантская") == NewYearModule.TreeSize.GIANT, "parse 'гигантская' -> GIANT");
        require(NewYearModule.TreeSize.parse("огромная") == NewYearModule.TreeSize.GIANT, "parse 'огромная' -> GIANT");
        require(NewYearModule.TreeSize.parse("unknown") == null, "unknown size must return null");

        // Cycle order
        require(NewYearModule.TreeSize.SMALL.next() == NewYearModule.TreeSize.MEDIUM, "SMALL -> MEDIUM");
        require(NewYearModule.TreeSize.MEDIUM.next() == NewYearModule.TreeSize.LARGE, "MEDIUM -> LARGE");
        require(NewYearModule.TreeSize.LARGE.next() == NewYearModule.TreeSize.GIANT, "LARGE -> GIANT");
        require(NewYearModule.TreeSize.GIANT.next() == NewYearModule.TreeSize.SMALL, "GIANT -> SMALL");

        // Scan radii strictly increase with size
        require(NewYearModule.TreeSize.SMALL.scanRadius < NewYearModule.TreeSize.MEDIUM.scanRadius, "SMALL radius < MEDIUM");
        require(NewYearModule.TreeSize.MEDIUM.scanRadius < NewYearModule.TreeSize.LARGE.scanRadius, "MEDIUM radius < LARGE");
        require(NewYearModule.TreeSize.LARGE.scanRadius < NewYearModule.TreeSize.GIANT.scanRadius, "LARGE radius < GIANT");

        // Compact indoor SMALL tree can reach Tier 1 and Tier 3
        NewYearModule.TreeAssessment smallT1 = NewYearModule.evaluateTree(
                NewYearModule.TreeSize.SMALL, 3, 12, 8, 2, 2, 1, 5, 2, true);
        require(smallT1.valid() && smallT1.tier() == 1, "Minimal SMALL tree must be Tier 1, got " + smallT1);

        NewYearModule.TreeAssessment smallT3 = NewYearModule.evaluateTree(
                NewYearModule.TreeSize.SMALL, 5, 26, 20, 4, 4, 6, 18, 5, true);
        require(smallT3.valid() && smallT3.tier() == 3, "Well-decorated SMALL tree must reach Tier 3, got " + smallT3);

        // Same SMALL tree fails MEDIUM baseline (needs 4+ trunk, 18+ leaves, etc.)
        NewYearModule.TreeAssessment smallAsMedium = NewYearModule.evaluateTree(
                NewYearModule.TreeSize.MEDIUM, 3, 12, 8, 2, 2, 1, 5, 2, true);
        require(!smallAsMedium.valid(), "SMALL minimal tree must fail MEDIUM requirements");

        // Anti-abuse still enforced on SMALL (wild tree with 0 persistent leaves fails)
        NewYearModule.TreeAssessment smallWild = NewYearModule.evaluateTree(
                NewYearModule.TreeSize.SMALL, 5, 26, 0, 4, 4, 6, 18, 5, true);
        require(!smallWild.valid(), "Wild SMALL tree with 0 persistent leaves must fail");

        // LARGE and GIANT tiers
        NewYearModule.TreeAssessment largeT1 = NewYearModule.evaluateTree(
                NewYearModule.TreeSize.LARGE, 6, 32, 20, 3, 3, 3, 10, 2, true);
        require(largeT1.valid() && largeT1.tier() == 1, "Minimal LARGE tree must be Tier 1, got " + largeT1);

        NewYearModule.TreeAssessment largeT3 = NewYearModule.evaluateTree(
                NewYearModule.TreeSize.LARGE, 12, 95, 60, 8, 6, 12, 34, 5, true);
        require(largeT3.valid() && largeT3.tier() == 3, "Grand LARGE tree must be Tier 3, got " + largeT3);

        NewYearModule.TreeAssessment giantT1 = NewYearModule.evaluateTree(
                NewYearModule.TreeSize.GIANT, 10, 60, 36, 4, 4, 6, 16, 3, true);
        require(giantT1.valid() && giantT1.tier() == 1, "Minimal GIANT tree must be Tier 1, got " + giantT1);

        NewYearModule.TreeAssessment giantT3 = NewYearModule.evaluateTree(
                NewYearModule.TreeSize.GIANT, 18, 170, 100, 12, 8, 18, 48, 5, true);
        require(giantT3.valid() && giantT3.tier() == 3, "Grand GIANT tree must be Tier 3, got " + giantT3);

        System.out.println("PASS: NewYearCheck (tree anti-abuse, 4 sizes, 3 tiers, milk+cookie, morning rotation, rarity, starfall replacement)");
    }
}
