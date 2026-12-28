package com.novisvet.kolbidjon;

import java.util.List;
import java.util.Set;

/**
 * TDD checks for city-wide bed scanning and natural villager population growth.
 */
public class CityPopulationGrowthCheck {

    public static void main(String[] args) {
        testCollectBedScanChunkKeysCoversOwnedChunksWithoutDuplicates();
        testIsBedCountedForCityIncludesFarOwnedChunks();
        testComputeNaturalGrowthLimitRespectsCityCapAndConfig();
        testShouldSpawnNaturalVillagerConditions();
        testFormatGrowthStatusLine();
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

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAILED: " + msg);
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("FAILED (" + msg + "): expected=" + expected + ", actual=" + actual);
        }
    }
}
