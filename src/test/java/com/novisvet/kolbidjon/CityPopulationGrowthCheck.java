package com.novisvet.kolbidjon;

import org.bukkit.Material;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * TDD checks for city-wide bed scanning, chunk-cached villager counting,
 * eligibility checks, and happiness-linked natural villager population growth.
 */
public class CityPopulationGrowthCheck {

    public static void main(String[] args) {
        testCollectBedScanChunkKeysCoversOwnedChunksWithoutDuplicates();
        testIsBedCountedForCityIncludesFarOwnedChunks();
        testComputeNaturalGrowthLimitRespectsCityCapAndConfig();
        testShouldSpawnNaturalVillagerConditions();
        testFormatGrowthStatusLine();
        testIsEligibleCityVillagerData();
        testMergeChunkCounts();
        testEffectiveGrowthCooldownAndChanceScaling();
        testComputeRemainingCooldownMinutes();
        testShouldSpawnNaturalVillagerWithHappinessAndCooldown();
        testFormatGrowthStatusLineSevenArgs();
        testIsVillagerEdibleFood();
        testFoodSatietyValueAndClamp();
        testComputeCityFoodHappinessDelta();
        testShouldFallbackToCachedFoodStock();
        testChunkSectionIndexAndBedRescanTtl();
        testFormatCityFoodInfoLine();
        System.out.println("CityPopulationGrowthCheck PASSED!");
    }

    private static void testCollectBedScanChunkKeysCoversOwnedChunksWithoutDuplicates() {
        // Serbia-like layout: center (315, 66, -269) -> chunk (19, -17), bedRadius=48 -> chunks x=16..22, z=-20..-14
        // Far southern owned chunk world:21:-13 (z=-208..-193, >48 blocks from z=-269) MUST be included!
        // Chunk in another world and malformed chunk string must be ignored.
        List<String> owned = List.of(
                "world:19:-17", // inside bedRadius (must not duplicate)
                "world:21:-13", // outside bedRadius (66 blocks south — the exact Serbia bug!)
                "world:22:-13", // outside bedRadius
                "world_nether:21:-13", // other world -> ignored
                "bad_chunk_format"
        );
        Set<Long> keys = SultanateModule.collectBedScanChunkKeys(315, -269, 48, owned, "world");

        long farSouth1 = SultanateModule.packChunkKey(21, -13);
        long farSouth2 = SultanateModule.packChunkKey(22, -13);
        long centerChunk = SultanateModule.packChunkKey(19, -17);

        assertTrue(keys.contains(centerChunk), "Center chunk must be included");
        assertTrue(keys.contains(farSouth1), "Far owned chunk 21:-13 must be included in bed scan");
        assertTrue(keys.contains(farSouth2), "Far owned chunk 22:-13 must be included in bed scan");

        // 7x7 = 49 chunks in +-48 box + 2 new far chunks = 51 unique chunks
        assertEquals(51, keys.size(), "Unique chunk count must include +-48 box plus far owned chunks without duplicates");
        assertEquals(21, SultanateModule.unpackChunkX(farSouth1), "unpackChunkX");
        assertEquals(-13, SultanateModule.unpackChunkZ(farSouth1), "unpackChunkZ");
    }

    private static void testIsBedCountedForCityIncludesFarOwnedChunks() {
        // Center (315, 66, -269), bedRadius=48, bedHeight=32, cityHeight=64
        // Bed at (346, 68, -203): 66 blocks south from center, inside owned chunk -> MUST count!
        assertTrue(
                SultanateModule.isBedCountedForCity(true, 346, 68, -203, 315, 66, -269, 48, 32, 64),
                "Bed in far owned chunk (dz=66) must be counted"
        );
        // Same bed OUTSIDE owned chunk -> must NOT count (exceeds bedRadius=48)
        assertTrue(
                !SultanateModule.isBedCountedForCity(false, 346, 68, -203, 315, 66, -269, 48, 32, 64),
                "Bed outside owned chunks and beyond bedRadius must not count"
        );
        // Bed in owned chunk on a hill (dy=45, > bedHeight=32 but <= cityHeight=64) -> MUST count!
        assertTrue(
                SultanateModule.isBedCountedForCity(true, 320, 111, -260, 315, 66, -269, 48, 32, 64),
                "Bed in owned chunk within cityHeight must count"
        );
        // Bed in owned chunk too deep (dy=-70, > cityHeight=64) -> must NOT count
        assertTrue(
                !SultanateModule.isBedCountedForCity(true, 320, -4, -260, 315, 66, -269, 48, 32, 64),
                "Bed beyond cityHeight must not count"
        );
        // Bed outside owned chunk but inside bedRadius & bedHeight -> MUST count
        assertTrue(
                SultanateModule.isBedCountedForCity(false, 330, 70, -250, 315, 66, -269, 48, 32, 64),
                "Bed near center within bedRadius and bedHeight must count"
        );
        // Bed outside owned chunk, within bedRadius, but beyond bedHeight -> must NOT count
        assertTrue(
                !SultanateModule.isBedCountedForCity(false, 330, 105, -250, 315, 66, -269, 48, 32, 64),
                "Bed outside owned chunk beyond bedHeight must not count"
        );
    }

    private static void testComputeNaturalGrowthLimitRespectsCityCapAndConfig() {
        assertEquals(18, SultanateModule.computeNaturalGrowthLimit(26, 18), "Capped by configured max 18");
        assertEquals(12, SultanateModule.computeNaturalGrowthLimit(26, 12), "Capped by new default max 12");
        assertEquals(10, SultanateModule.computeNaturalGrowthLimit(10, 18), "Capped by smaller city villager cap");
        assertEquals(0, SultanateModule.computeNaturalGrowthLimit(24, 0), "Zero config disables growth limit");
        assertEquals(0, SultanateModule.computeNaturalGrowthLimit(0, 18), "Zero city cap gives 0");
    }

    private static void testShouldSpawnNaturalVillagerConditions() {
        assertTrue(SultanateModule.shouldSpawnNaturalVillager(true, 9, 10, 18, 100, 0.10, 0.25), "Valid growth conditions spawn villager");
        assertTrue(!SultanateModule.shouldSpawnNaturalVillager(false, 9, 10, 18, 100, 0.10, 0.25), "Disabled growth never spawns");
        assertTrue(!SultanateModule.shouldSpawnNaturalVillager(true, 0, 10, 18, 100, 0.10, 0.25), "Empty city (0 villagers) does not spawn");
        assertTrue(!SultanateModule.shouldSpawnNaturalVillager(true, 9, 9, 18, 100, 0.10, 0.25), "beds == villagers does not spawn");
        assertTrue(!SultanateModule.shouldSpawnNaturalVillager(true, 18, 25, 18, 100, 0.10, 0.25), "At growth limit does not spawn");
        assertTrue(!SultanateModule.shouldSpawnNaturalVillager(true, 9, 12, 18, 39, 0.10, 0.25), "Trust below 40 does not spawn");
        assertTrue(!SultanateModule.shouldSpawnNaturalVillager(true, 9, 12, 18, 100, 0.25, 0.25), "Roll >= chance does not spawn");
        assertTrue(!SultanateModule.shouldSpawnNaturalVillager(true, 9, 12, 18, 100, 0.0, 0.0), "Zero chance does not spawn");
    }

    private static void testFormatGrowthStatusLine() {
        String active = SultanateModule.formatGrowthStatusLine(true, 9, 12, 18, 100);
        assertTrue(active.contains("идёт") && active.contains("18"), "Active status line: " + active);

        String needBeds = SultanateModule.formatGrowthStatusLine(true, 9, 7, 18, 100);
        assertTrue(needBeds.contains(">9") && needBeds.contains("кроват"), "Need beds status line: " + needBeds);

        String maxed = SultanateModule.formatGrowthStatusLine(true, 18, 20, 18, 100);
        assertTrue(maxed.contains("макс") && maxed.contains("18"), "Maxed status line: " + maxed);

        String lowTrust = SultanateModule.formatGrowthStatusLine(true, 5, 10, 18, 20);
        assertTrue(lowTrust.contains("40"), "Low trust status line: " + lowTrust);

        String disabled = SultanateModule.formatGrowthStatusLine(false, 5, 10, 18, 100);
        assertTrue(disabled.contains("выкл"), "Disabled status line: " + disabled);
    }

    private static void testIsEligibleCityVillagerData() {
        assertTrue(
                SultanateModule.isEligibleCityVillagerData(true, false, false, null, "city_a"),
                "Unassigned valid normal villager in owned chunk is eligible"
        );
        assertTrue(
                SultanateModule.isEligibleCityVillagerData(true, false, false, "city_a", "city_a"),
                "Citizen of same city is eligible"
        );
        assertTrue(
                !SultanateModule.isEligibleCityVillagerData(true, false, false, "city_b", "city_a"),
                "Citizen of another city must NOT be counted or stolen"
        );
        assertTrue(
                !SultanateModule.isEligibleCityVillagerData(true, false, true, null, "city_a"),
                "Special NPC (merchant/advisor/baby-engineer) must NOT be eligible"
        );
        assertTrue(
                !SultanateModule.isEligibleCityVillagerData(true, true, false, "city_a", "city_a"),
                "Dead villager must NOT be eligible"
        );
        assertTrue(
                !SultanateModule.isEligibleCityVillagerData(false, false, false, "city_a", "city_a"),
                "Invalid entity must NOT be eligible"
        );
        assertTrue(
                !SultanateModule.isEligibleCityVillagerData(true, false, false, null, null),
                "Null targetCityId must NOT be eligible"
        );
        assertTrue(
                !SultanateModule.isEligibleCityVillagerData(true, false, false, null, "   "),
                "Blank targetCityId must NOT be eligible"
        );
    }

    private static void testMergeChunkCounts() {
        Set<String> owned = new LinkedHashSet<>(List.of("world:0:0", "world:0:1", "world:1:0", "world:1:1"));
        Map<String, Integer> live = new HashMap<>();
        live.put("world:0:0", 3);
        live.put("world:0:1", 0); // loaded and now empty -> MUST override stale cache of 4!

        Map<String, Integer> cache = new HashMap<>();
        cache.put("world:0:0", 1); // overridden by live 3
        cache.put("world:0:1", 4); // overridden by live 0
        cache.put("world:1:0", 5); // unloaded -> use cached 5
        // world:1:1 missing from both -> 0
        cache.put("world:9:9", 99); // NOT owned -> MUST be ignored!

        assertEquals(8, SultanateModule.mergeChunkCounts(owned, live, cache),
                "Merge should sum live loaded (3 + 0) + cached unloaded (5 + 0) and ignore unowned chunks");

        // All chunks unloaded -> preserves cached totals instead of collapsing to 0!
        assertEquals(10, SultanateModule.mergeChunkCounts(owned, Map.of(), cache),
                "All unloaded chunks must still return cached total (1+4+5=10)");

        // Negative values clamped to 0
        assertEquals(0, SultanateModule.mergeChunkCounts(Set.of("world:0:0"), Map.of("world:0:0", -3), cache),
                "Negative live count clamped to 0");
        assertEquals(0, SultanateModule.mergeChunkCounts(Set.of(), live, cache),
                "Empty owned chunks gives 0");
        assertEquals(0, SultanateModule.mergeChunkCounts(null, live, cache),
                "Null owned chunks gives 0");
    }

    private static void testEffectiveGrowthCooldownAndChanceScaling() {
        // Cooldown scaling with default base 25m and new very-rare default 180m
        assertEquals(12, SultanateModule.effectiveGrowthCooldownMinutes(25, 85), "Happiness 85 -> 12m");
        assertEquals(12, SultanateModule.effectiveGrowthCooldownMinutes(25, 100), "Happiness 100 -> 12m");
        assertEquals(18, SultanateModule.effectiveGrowthCooldownMinutes(25, 70), "Happiness 70 -> 18m");
        assertEquals(18, SultanateModule.effectiveGrowthCooldownMinutes(25, 84), "Happiness 84 -> 18m");
        assertEquals(25, SultanateModule.effectiveGrowthCooldownMinutes(25, 69), "Happiness 69 -> 25m");
        assertEquals(25, SultanateModule.effectiveGrowthCooldownMinutes(25, 0), "Happiness 0 -> 25m");
        assertEquals(86, SultanateModule.effectiveGrowthCooldownMinutes(180, 85), "180m Golden Age -> 86m");
        assertEquals(130, SultanateModule.effectiveGrowthCooldownMinutes(180, 70), "180m Prosperity -> 130m");
        assertEquals(180, SultanateModule.effectiveGrowthCooldownMinutes(180, 60), "180m Normal -> 180m");
        assertEquals(5, SultanateModule.effectiveGrowthCooldownMinutes(2, 90), "Minimum boosted cooldown is 5m");
        assertEquals(1, SultanateModule.effectiveGrowthCooldownMinutes(0, 50), "Minimum base cooldown is 1m");

        // Chance scaling with 0.20 and new very-rare default 0.06
        assertApprox(0.40, SultanateModule.effectiveGrowthChance(0.20, 85), "Happiness 85 -> 0.40");
        assertApprox(0.40, SultanateModule.effectiveGrowthChance(0.20, 100), "Happiness 100 -> 0.40");
        assertApprox(0.30, SultanateModule.effectiveGrowthChance(0.20, 70), "Happiness 70 -> 0.30");
        assertApprox(0.30, SultanateModule.effectiveGrowthChance(0.20, 84), "Happiness 84 -> 0.30");
        assertApprox(0.20, SultanateModule.effectiveGrowthChance(0.20, 69), "Happiness 69 -> 0.20");
        assertApprox(0.12, SultanateModule.effectiveGrowthChance(0.06, 85), "0.06 Golden Age -> 0.12");
        assertApprox(0.09, SultanateModule.effectiveGrowthChance(0.06, 70), "0.06 Prosperity -> 0.09");
        assertApprox(0.06, SultanateModule.effectiveGrowthChance(0.06, 60), "0.06 Normal -> 0.06");
        assertApprox(1.0, SultanateModule.effectiveGrowthChance(0.80, 90), "Chance clamped at 1.0");
        assertApprox(0.0, SultanateModule.effectiveGrowthChance(-0.2, 90), "Negative chance clamped at 0.0");
    }

    private static void testComputeRemainingCooldownMinutes() {
        long min = 60_000L;
        assertEquals(0, SultanateModule.computeRemainingCooldownMinutes(100 * min, 0L, 25), "Never born -> 0m");
        assertEquals(0, SultanateModule.computeRemainingCooldownMinutes(125 * min, 100 * min, 25), "Exact expiry -> 0m");
        assertEquals(0, SultanateModule.computeRemainingCooldownMinutes(200 * min, 100 * min, 25), "Past expiry -> 0m");
        assertEquals(1, SultanateModule.computeRemainingCooldownMinutes(125 * min - 1L, 100 * min, 25), "1ms left -> ceil 1m");
        assertEquals(13, SultanateModule.computeRemainingCooldownMinutes(112 * min + 30_000L, 100 * min, 25), "12.5m left -> ceil 13m");
        assertEquals(12, SultanateModule.computeRemainingCooldownMinutes(50 * min, 100 * min, 12), "Clock skew safe -> capped at cooldown");
    }

    private static void testShouldSpawnNaturalVillagerWithHappinessAndCooldown() {
        long min = 60_000L;
        long baseNow = 1_000 * min;

        // Happy normal city (happiness=60, cooldown 25m expired, roll 0.15 < 0.20) -> spawns
        assertTrue(
                SultanateModule.shouldSpawnNaturalVillager(true, 6, 10, 12, 100, 60, 55, baseNow, baseNow - 25 * min, 25, 0.15, 0.20),
                "Normal eligible city spawns after 25m cooldown"
        );
        // Happiness gate (< 55 blocks growth)
        assertTrue(
                !SultanateModule.shouldSpawnNaturalVillager(true, 6, 10, 12, 100, 54, 55, baseNow, 0L, 25, 0.01, 0.20),
                "Happiness 54 (<55) must block natural growth"
        );
        // Cooldown gate at happiness 60 (24m < 25m)
        assertTrue(
                !SultanateModule.shouldSpawnNaturalVillager(true, 6, 10, 12, 100, 60, 55, baseNow, baseNow - 24 * min, 25, 0.01, 0.20),
                "24m elapsed at happiness 60 (<25m cooldown) must block growth"
        );
        // Prosperity (happiness=72): 18m cooldown, 0.30 chance
        assertTrue(
                !SultanateModule.shouldSpawnNaturalVillager(true, 6, 10, 12, 100, 72, 55, baseNow, baseNow - 17 * min, 25, 0.01, 0.20),
                "17m elapsed at happiness 72 (<18m cooldown) must block growth"
        );
        assertTrue(
                SultanateModule.shouldSpawnNaturalVillager(true, 6, 10, 12, 100, 72, 55, baseNow, baseNow - 18 * min, 25, 0.25, 0.20),
                "18m elapsed at happiness 72 with roll 0.25 (<0.30) must spawn"
        );
        // Golden Age (happiness=88): 12m cooldown, 0.40 chance
        assertTrue(
                !SultanateModule.shouldSpawnNaturalVillager(true, 6, 10, 12, 100, 88, 55, baseNow, baseNow - 11 * min, 25, 0.01, 0.20),
                "11m elapsed at happiness 88 (<12m cooldown) must block growth"
        );
        assertTrue(
                SultanateModule.shouldSpawnNaturalVillager(true, 6, 10, 12, 100, 88, 55, baseNow, baseNow - 12 * min, 25, 0.35, 0.20),
                "12m elapsed at happiness 88 with roll 0.35 (<0.40) must spawn"
        );
        assertTrue(
                !SultanateModule.shouldSpawnNaturalVillager(true, 6, 10, 12, 100, 60, 55, baseNow, 0L, 25, 0.35, 0.20),
                "Roll 0.35 at happiness 60 (>=0.20) must not spawn"
        );
        // Septin1 existing over-limit city (14 villagers > 12 growthLimit, 20 beds, 95% happiness): must NOT spawn more!
        assertTrue(
                !SultanateModule.shouldSpawnNaturalVillager(true, 14, 20, 12, 100, 95, 55, baseNow, 0L, 25, 0.01, 0.20),
                "Over-limit city (14/12) must not spawn additional free villagers"
        );
        // Zero villagers, insufficient beds, low trust, disabled
        assertTrue(!SultanateModule.shouldSpawnNaturalVillager(true, 0, 10, 12, 100, 95, 55, baseNow, 0L, 25, 0.01, 0.20), "0 villagers blocked");
        assertTrue(!SultanateModule.shouldSpawnNaturalVillager(true, 6, 6, 12, 100, 95, 55, baseNow, 0L, 25, 0.01, 0.20), "beds == villagers blocked");
        assertTrue(!SultanateModule.shouldSpawnNaturalVillager(true, 6, 10, 12, 39, 95, 55, baseNow, 0L, 25, 0.01, 0.20), "trust < 40 blocked");
        assertTrue(!SultanateModule.shouldSpawnNaturalVillager(false, 6, 10, 12, 100, 95, 55, baseNow, 0L, 25, 0.01, 0.20), "disabled blocked");
    }

    private static void testFormatGrowthStatusLineSevenArgs() {
        String disabled = SultanateModule.formatGrowthStatusLine(false, 6, 10, 12, 100, 80, 0);
        assertTrue(disabled.contains("выкл"), "Disabled 7-arg: " + disabled);

        String maxed = SultanateModule.formatGrowthStatusLine(true, 14, 20, 12, 100, 90, 0);
        assertTrue(maxed.contains("макс") && maxed.contains("12"), "Over-limit maxed 7-arg: " + maxed);

        String empty = SultanateModule.formatGrowthStatusLine(true, 0, 10, 12, 100, 80, 0);
        assertTrue(empty.contains("жител"), "Empty city 7-arg: " + empty);

        String lowTrust = SultanateModule.formatGrowthStatusLine(true, 5, 10, 12, 35, 80, 0);
        assertTrue(lowTrust.contains("40"), "Low trust 7-arg: " + lowTrust);

        String lowHappy = SultanateModule.formatGrowthStatusLine(true, 5, 10, 12, 100, 50, 0);
        assertTrue(lowHappy.contains("55") && lowHappy.contains("50%"), "Low happiness 7-arg: " + lowHappy);

        String needBeds = SultanateModule.formatGrowthStatusLine(true, 9, 9, 12, 100, 80, 0);
        assertTrue(needBeds.contains(">9") && needBeds.contains("кроват"), "Need beds 7-arg: " + needBeds);

        String cooldown = SultanateModule.formatGrowthStatusLine(true, 6, 10, 12, 100, 80, 14);
        assertTrue(cooldown.contains("14") && cooldown.contains("мин"), "Cooldown 7-arg: " + cooldown);

        String cooldownExactHours = SultanateModule.formatGrowthStatusLine(true, 6, 10, 12, 100, 60, 180);
        assertTrue(cooldownExactHours.contains("3ч") && !cooldownExactHours.contains("180"), "Exact hours cooldown: " + cooldownExactHours);

        String cooldownHoursMins = SultanateModule.formatGrowthStatusLine(true, 6, 10, 12, 100, 75, 135);
        assertTrue(cooldownHoursMins.contains("2ч 15м"), "Hours+mins cooldown: " + cooldownHoursMins);

        assertEquals("3ч", SultanateModule.formatCooldownDurationRu(180), "180m -> 3ч");
        assertEquals("2ч 15м", SultanateModule.formatCooldownDurationRu(135), "135m -> 2ч 15м");
        assertEquals("1ч 26м", SultanateModule.formatCooldownDurationRu(86), "86m -> 1ч 26м");
        assertEquals("45 мин.", SultanateModule.formatCooldownDurationRu(45), "45m -> 45 мин.");

        String activeNormal = SultanateModule.formatGrowthStatusLine(true, 6, 10, 12, 100, 60, 0);
        assertTrue(activeNormal.contains("идёт") && activeNormal.contains("12"), "Active normal 7-arg: " + activeNormal);

        String activeProsp = SultanateModule.formatGrowthStatusLine(true, 6, 10, 12, 100, 75, 0);
        assertTrue(activeProsp.contains("идёт") && activeProsp.contains("1.5"), "Active prosperity 7-arg: " + activeProsp);

        String activeGolden = SultanateModule.formatGrowthStatusLine(true, 6, 10, 12, 100, 90, 0);
        assertTrue(activeGolden.contains("идёт") && activeGolden.contains("2"), "Active golden age 7-arg: " + activeGolden);
    }

    private static void testIsVillagerEdibleFood() {
        for (Material good : List.of(
                Material.BREAD, Material.CARROT, Material.POTATO, Material.BAKED_POTATO,
                Material.BEETROOT, Material.APPLE, Material.MELON_SLICE, Material.SWEET_BERRIES,
                Material.COOKIE, Material.PUMPKIN_PIE, Material.COOKED_BEEF, Material.BEEF,
                Material.COOKED_PORKCHOP, Material.COOKED_CHICKEN, Material.COOKED_MUTTON,
                Material.COOKED_COD, Material.COD, Material.COOKED_SALMON, Material.SALMON,
                Material.MUSHROOM_STEW, Material.RABBIT_STEW, Material.BEETROOT_SOUP
        )) {
            assertTrue(SultanateModule.isVillagerEdibleFood(good, false), "Normal food must be edible: " + good);
            assertTrue(!SultanateModule.isVillagerEdibleFood(good, true), "Custom PDC item must NEVER be eaten: " + good);
        }
        for (Material forbidden : List.of(
                Material.GOLDEN_APPLE, Material.ENCHANTED_GOLDEN_APPLE, Material.CHORUS_FRUIT,
                Material.ROTTEN_FLESH, Material.SPIDER_EYE, Material.POISONOUS_POTATO,
                Material.PUFFERFISH, Material.SUSPICIOUS_STEW, Material.EMERALD, Material.WHEAT, Material.STONE
        )) {
            assertTrue(!SultanateModule.isVillagerEdibleFood(forbidden, false), "Forbidden/non-food must NOT be edible: " + forbidden);
        }
        assertTrue(!SultanateModule.isVillagerEdibleFood(null, false), "Null material must not be edible");
    }

    private static void testFoodSatietyValueAndClamp() {
        assertEquals(40, SultanateModule.foodSatietyValue(Material.BREAD), "Bread hearty = 40");
        assertEquals(40, SultanateModule.foodSatietyValue(Material.COOKED_BEEF), "Cooked beef hearty = 40");
        assertEquals(40, SultanateModule.foodSatietyValue(Material.BAKED_POTATO), "Baked potato hearty = 40");
        assertEquals(40, SultanateModule.foodSatietyValue(Material.PUMPKIN_PIE), "Pumpkin pie hearty = 40");
        assertEquals(40, SultanateModule.foodSatietyValue(Material.RABBIT_STEW), "Rabbit stew hearty = 40");
        assertEquals(40, SultanateModule.foodSatietyValue(Material.COOKED_SALMON), "Cooked salmon hearty = 40");

        assertEquals(25, SultanateModule.foodSatietyValue(Material.CARROT), "Carrot simple = 25");
        assertEquals(25, SultanateModule.foodSatietyValue(Material.POTATO), "Potato simple = 25");
        assertEquals(25, SultanateModule.foodSatietyValue(Material.BEETROOT), "Beetroot simple = 25");
        assertEquals(25, SultanateModule.foodSatietyValue(Material.APPLE), "Apple simple = 25");
        assertEquals(25, SultanateModule.foodSatietyValue(Material.MELON_SLICE), "Melon simple = 25");
        assertEquals(25, SultanateModule.foodSatietyValue(Material.SWEET_BERRIES), "Berries simple = 25");
        assertEquals(25, SultanateModule.foodSatietyValue(Material.COOKIE), "Cookie simple = 25");
        assertEquals(25, SultanateModule.foodSatietyValue(Material.BEEF), "Raw beef simple = 25");
        assertEquals(25, SultanateModule.foodSatietyValue(Material.COD), "Raw cod simple = 25");

        assertEquals(0, SultanateModule.foodSatietyValue(Material.ROTTEN_FLESH), "Rotten flesh = 0");
        assertEquals(0, SultanateModule.foodSatietyValue(Material.GOLDEN_APPLE), "Golden apple = 0");
        assertEquals(0, SultanateModule.foodSatietyValue(Material.STONE), "Non-food = 0");
        assertEquals(0, SultanateModule.foodSatietyValue(null), "Null = 0");

        assertEquals(0, SultanateModule.clampSatiety(-25), "Clamp negative to 0");
        assertEquals(0, SultanateModule.clampSatiety(0), "Clamp 0");
        assertEquals(85, SultanateModule.clampSatiety(85), "Clamp mid");
        assertEquals(100, SultanateModule.clampSatiety(140), "Clamp >100 to 100");
    }

    private static void testComputeCityFoodHappinessDelta() {
        assertEquals(0, SultanateModule.computeCityFoodHappinessDelta(100, 50, 0), "0 villagers -> 0");
        assertEquals(0, SultanateModule.computeCityFoodHappinessDelta(0, 0, 0), "0 villagers starving -> 0");
        assertEquals(10, SultanateModule.computeCityFoodHappinessDelta(75, 5, 5), "Satiety 75 + stocked >= villagers -> +10");
        assertEquals(10, SultanateModule.computeCityFoodHappinessDelta(95, 20, 10), "Satiety 95 + plenty stock -> +10");
        assertEquals(5, SultanateModule.computeCityFoodHappinessDelta(85, 4, 5), "Satiety 85 but stock < villagers -> +5");
        assertEquals(5, SultanateModule.computeCityFoodHappinessDelta(85, 0, 5), "Existing city default 85 without barn -> +5");
        assertEquals(5, SultanateModule.computeCityFoodHappinessDelta(60, 0, 5), "Satiety 60 -> +5");
        assertEquals(5, SultanateModule.computeCityFoodHappinessDelta(74, 100, 5), "Satiety 74 -> +5");
        assertEquals(0, SultanateModule.computeCityFoodHappinessDelta(59, 100, 5), "Satiety 59 -> 0");
        assertEquals(0, SultanateModule.computeCityFoodHappinessDelta(40, 0, 5), "Satiety 40 -> 0");
        assertEquals(-8, SultanateModule.computeCityFoodHappinessDelta(39, 0, 5), "Satiety 39 -> -8");
        assertEquals(-8, SultanateModule.computeCityFoodHappinessDelta(20, 0, 5), "Satiety 20 -> -8");
        assertEquals(-15, SultanateModule.computeCityFoodHappinessDelta(19, 0, 5), "Satiety 19 -> -15");
        assertEquals(-15, SultanateModule.computeCityFoodHappinessDelta(0, 0, 5), "Satiety 0 -> -15");
    }

    private static void testShouldFallbackToCachedFoodStock() {
        // Outer chunk loaded (0 containers, 0 loaded villagers) -> MUST use cached food stock!
        assertTrue(SultanateModule.shouldFallbackToCachedFoodStock(0, 0, true, false), "No containers & no villagers -> fallback");
        assertTrue(SultanateModule.shouldFallbackToCachedFoodStock(0, 0, false, false), "No containers, no barn, no villagers -> fallback");
        // Some citizens loaded, but city HAS a barn whose chunk is NOT loaded -> MUST use cached food stock!
        assertTrue(SultanateModule.shouldFallbackToCachedFoodStock(0, 3, true, false), "Barn unloaded & 0 containers -> fallback");
        // Barn chunk IS loaded (and empty/broken) with citizens loaded -> live count 0 is real
        assertTrue(!SultanateModule.shouldFallbackToCachedFoodStock(0, 3, true, true), "Barn chunk loaded & citizens loaded -> live 0");
        // Containers found -> live count is real
        assertTrue(!SultanateModule.shouldFallbackToCachedFoodStock(1, 0, true, true), "Loaded container found -> live count");
        assertTrue(!SultanateModule.shouldFallbackToCachedFoodStock(2, 5, false, false), "Loaded worker containers found -> live count");
    }

    private static void testChunkSectionIndexAndBedRescanTtl() {
        // Overworld minHeight = -64
        assertEquals(0, SultanateModule.computeChunkSectionIndex(-64, -64), "Overworld y=-64 -> sec 0");
        assertEquals(0, SultanateModule.computeChunkSectionIndex(-49, -64), "Overworld y=-49 -> sec 0");
        assertEquals(1, SultanateModule.computeChunkSectionIndex(-48, -64), "Overworld y=-48 -> sec 1");
        assertEquals(4, SultanateModule.computeChunkSectionIndex(0, -64), "Overworld y=0 -> sec 4");
        assertEquals(8, SultanateModule.computeChunkSectionIndex(64, -64), "Overworld y=64 -> sec 8");
        assertEquals(23, SultanateModule.computeChunkSectionIndex(319, -64), "Overworld y=319 -> sec 23");
        // Nether minHeight = 0
        assertEquals(0, SultanateModule.computeChunkSectionIndex(0, 0), "Nether y=0 -> sec 0");
        assertEquals(4, SultanateModule.computeChunkSectionIndex(64, 0), "Nether y=64 -> sec 4");

        long now = 200_000L;
        long ttl = SultanateModule.BED_CHUNK_RESCAN_TTL_MS;
        assertTrue(SultanateModule.shouldRescanBedChunk(false, now, now - 1_000L, ttl), "Missing cache triggers scan");
        assertTrue(SultanateModule.shouldRescanBedChunk(true, now, 0L, ttl), "Invalidated/boot cache triggers scan");
        assertTrue(!SultanateModule.shouldRescanBedChunk(true, now, now - (ttl - 1L), ttl), "Within TTL uses cache");
        assertTrue(SultanateModule.shouldRescanBedChunk(true, now, now - ttl, ttl), "At TTL triggers rescan");
    }

    private static void testFormatCityFoodInfoLine() {
        String withBarn = SultanateModule.formatCityFoodInfoLine(85, 42, true);
        assertTrue(withBarn.contains("Амбар + фермеры") && withBarn.contains("42"), "With barn: " + withBarn);

        String farmersOnly = SultanateModule.formatCityFoodInfoLine(75, 18, false);
        assertTrue(farmersOnly.contains("сундуков фермеров") && farmersOnly.contains("/city setbarn") && farmersOnly.contains("18"),
                "Farmers only: " + farmersOnly);

        String noFood = SultanateModule.formatCityFoodInfoLine(30, 0, false);
        assertTrue(noFood.contains("нет еды") && noFood.contains("/city setbarn") && noFood.contains("Фермера"),
                "No food: " + noFood);
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAILED: " + msg);
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("FAILED (" + msg + "): expected=" + expected + ", actual=" + actual);
        }
    }

    private static void assertApprox(double expected, double actual, String msg) {
        if (Math.abs(expected - actual) > 1e-6) {
            throw new AssertionError("FAILED (" + msg + "): expected=" + expected + ", actual=" + actual);
        }
    }
}
