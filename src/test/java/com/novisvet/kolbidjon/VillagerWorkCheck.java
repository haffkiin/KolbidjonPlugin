package com.novisvet.kolbidjon;

import org.bukkit.Material;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public class VillagerWorkCheck {

    public static void main(String[] args) {
        testAll13ProfessionsHaveProfiles();
        testWorkstationAndChestDetection();
        testInteriorAndWorkshopTiers();
        testRawMaterialMatching();
        testWorkstationSingleOwnerClaim();
        testWorkingHours();
        testLocationSerialization();
        testFarmBoundsAndHoe();
        testCropHarvestAndBonemeal();
        testWorkRadiusPresets();
        System.out.println("VillagerWorkCheck PASSED!");
    }

    private static void testAll13ProfessionsHaveProfiles() {
        List<String> expected = List.of(
                "LIBRARIAN", "FARMER", "ARMORER", "WEAPONSMITH", "TOOLSMITH",
                "MASON", "FLETCHER", "BUTCHER", "FISHERMAN", "SHEPHERD",
                "LEATHERWORKER", "CLERIC", "CARTOGRAPHER"
        );
        for (String prof : expected) {
            VillagerWorkModule.WorkProfile profile = VillagerWorkModule.profileFor(prof);
            assertTrue(profile != null, "Missing profile for " + prof);
            assertTrue(profile.workstation() != null, "Missing workstation for " + prof);
            assertTrue(!profile.rawOptions().isEmpty(), "Missing raw options for " + prof);
            assertTrue(!profile.interiorBlocks().isEmpty(), "Missing interior blocks for " + prof);
            assertTrue(profile.russianName() != null && !profile.russianName().isBlank(), "Missing Russian name for " + prof);

            String reverse = VillagerWorkModule.professionKeyFromWorkstation(profile.workstation());
            assertEquals(prof, reverse, "Reverse workstation lookup failed for " + prof);
        }
        assertTrue(VillagerWorkModule.profileFor("NONE") == null, "NONE should not have work profile");
        assertTrue(VillagerWorkModule.profileFor("NITWIT") == null, "NITWIT should not have work profile");
    }

    private static void testWorkstationAndChestDetection() {
        assertTrue(VillagerWorkModule.isWorkstationMaterial(Material.LECTERN), "LECTERN is workstation");
        assertTrue(VillagerWorkModule.isWorkstationMaterial(Material.BLAST_FURNACE), "BLAST_FURNACE is workstation");
        assertTrue(VillagerWorkModule.isWorkstationMaterial(Material.BARREL), "BARREL is workstation (Fisherman)");
        assertTrue(!VillagerWorkModule.isWorkstationMaterial(Material.DIRT), "DIRT is not workstation");

        assertTrue(VillagerWorkModule.isWorkChestMaterial(Material.CHEST), "CHEST is work chest");
        assertTrue(VillagerWorkModule.isWorkChestMaterial(Material.TRAPPED_CHEST), "TRAPPED_CHEST is work chest");
        assertTrue(VillagerWorkModule.isWorkChestMaterial(Material.BARREL), "BARREL is work chest");
        assertTrue(!VillagerWorkModule.isWorkChestMaterial(Material.LECTERN), "LECTERN is not work chest");
    }

    private static void testInteriorAndWorkshopTiers() {
        assertTrue(VillagerWorkModule.isInteriorBlock("LIBRARIAN", Material.BOOKSHELF), "Librarian uses bookshelf");
        assertTrue(VillagerWorkModule.isInteriorBlock("LIBRARIAN", Material.CHISELED_BOOKSHELF), "Librarian uses chiseled bookshelf");
        assertTrue(VillagerWorkModule.isInteriorBlock("FARMER", Material.FARMLAND), "Farmer uses farmland");
        assertTrue(VillagerWorkModule.isInteriorBlock("ARMORER", Material.ANVIL), "Armorer uses anvil");

        assertEquals(1, VillagerWorkModule.workshopTier(0, true), "0 interior -> tier 1");
        assertEquals(1, VillagerWorkModule.workshopTier(12, false), "No roof -> tier 1");
        assertEquals(2, VillagerWorkModule.workshopTier(5, true), "5 interior + roof -> tier 2");
        assertEquals(3, VillagerWorkModule.workshopTier(10, true), "10 interior + roof -> tier 3");

        assertTrue(VillagerWorkModule.cycleSecondsForTier(3) < VillagerWorkModule.cycleSecondsForTier(2), "Tier 3 faster than Tier 2");
        assertTrue(VillagerWorkModule.cycleSecondsForTier(2) < VillagerWorkModule.cycleSecondsForTier(1), "Tier 2 faster than Tier 1");
        assertTrue(VillagerWorkModule.librarianEnchantChance(3) > VillagerWorkModule.librarianEnchantChance(1), "Tier 3 higher enchant chance");
    }

    private static void testRawMaterialMatching() {
        // Librarian accepts 2 sugar cane or 3 paper
        VillagerWorkModule.RawOption libHit = VillagerWorkModule.findMatchingRaw("LIBRARIAN",
                Map.of(Material.SUGAR_CANE, 2));
        assertTrue(libHit != null && libHit.material() == Material.SUGAR_CANE && libHit.amount() == 2,
                "Librarian should match 2 sugar cane");

        VillagerWorkModule.RawOption libMiss = VillagerWorkModule.findMatchingRaw("LIBRARIAN",
                Map.of(Material.SUGAR_CANE, 1, Material.PAPER, 2));
        assertTrue(libMiss == null, "Not enough raw materials should return null");

        // Leatherworker accepts rotten flesh!
        VillagerWorkModule.RawOption leatherHit = VillagerWorkModule.findMatchingRaw("LEATHERWORKER",
                Map.of(Material.ROTTEN_FLESH, 4));
        assertTrue(leatherHit != null && leatherHit.material() == Material.ROTTEN_FLESH,
                "Leatherworker should accept rotten flesh");
    }

    private static void testWorkstationSingleOwnerClaim() {
        UUID v1 = UUID.randomUUID();
        UUID v2 = UUID.randomUUID();
        String locKey = "world,10,64,-20";
        Map<String, UUID> claims = Map.of(locKey, v1);

        assertTrue(!VillagerWorkModule.isWorkstationClaimedByOther(locKey, v1, claims), "Owner can keep own station");
        assertTrue(VillagerWorkModule.isWorkstationClaimedByOther(locKey, v2, claims), "Second librarian cannot steal station");
        assertTrue(!VillagerWorkModule.isWorkstationClaimedByOther("world,12,64,-20", v2, claims), "Free station is available");
    }

    private static void testWorkingHours() {
        assertTrue(VillagerWorkModule.isWorkingTime(500L, false), "Morning is working time");
        assertTrue(VillagerWorkModule.isWorkingTime(6000L, false), "Noon is working time");
        assertTrue(VillagerWorkModule.isWorkingTime(11900L, false), "Late afternoon is still working time");
        assertTrue(!VillagerWorkModule.isWorkingTime(13000L, false), "Night is not working time");
        assertTrue(!VillagerWorkModule.isWorkingTime(6000L, true), "Thunderstorm pauses work");
    }

    private static void testLocationSerialization() {
        String s = VillagerWorkModule.serializeBlockLoc("world", 12, 70, -45);
        assertEquals("world,12,70,-45", s, "Serialized loc format");
        String[] parts = VillagerWorkModule.parseBlockLoc(s);
        assertTrue(parts != null && parts.length == 4, "Parsed loc has 4 parts");
        assertEquals("world", parts[0], "World part");
        assertEquals("-45", parts[3], "Z part");
        assertTrue(VillagerWorkModule.parseBlockLoc("bad") == null, "Invalid loc returns null");
    }

    private static void testFarmBoundsAndHoe() {
        assertTrue(VillagerWorkModule.isHoeMaterial(Material.WOODEN_HOE), "Wooden hoe recognized");
        assertTrue(VillagerWorkModule.isHoeMaterial(Material.IRON_HOE), "Iron hoe recognized");
        assertTrue(VillagerWorkModule.isHoeMaterial(Material.NETHERITE_HOE), "Netherite hoe recognized");
        assertTrue(!VillagerWorkModule.isHoeMaterial(Material.IRON_SHOVEL), "Shovel is not hoe");

        VillagerWorkModule.FarmBounds b = VillagerWorkModule.createFarmBounds("world", 20, 64, -10, 10, 65, -20);
        assertTrue(b != null, "Valid 11x11 farm bounds");
        assertEquals(10, b.minX(), "minX normalized");
        assertEquals(20, b.maxX(), "maxX normalized");
        assertEquals(-20, b.minZ(), "minZ normalized");
        assertEquals(-10, b.maxZ(), "maxZ normalized");
        assertEquals(63, b.minY(), "minY padded -1");
        assertEquals(67, b.maxY(), "maxY padded +2");
        assertTrue(b.contains(15, 64, -15), "Inside bounds");
        assertTrue(!b.contains(21, 64, -15), "Outside X");

        String ser = VillagerWorkModule.serializeFarmBounds(b);
        VillagerWorkModule.FarmBounds parsed = VillagerWorkModule.parseFarmBounds(ser);
        assertTrue(parsed != null && parsed.equals(b), "FarmBounds round-trip");
        assertTrue(VillagerWorkModule.parseFarmBounds("bad") == null, "Invalid bounds -> null");

        // Too large (> 32 blocks span) should be rejected
        assertTrue(VillagerWorkModule.createFarmBounds("world", 0, 64, 0, 40, 64, 10) == null, "Span > 32 rejected");
    }

    private static void testCropHarvestAndBonemeal() {
        assertTrue(VillagerWorkModule.isHarvestableCrop(Material.WHEAT), "WHEAT harvestable");
        assertTrue(VillagerWorkModule.isHarvestableCrop(Material.CARROTS), "CARROTS harvestable");
        assertTrue(VillagerWorkModule.isHarvestableCrop(Material.POTATOES), "POTATOES harvestable");
        assertTrue(VillagerWorkModule.isHarvestableCrop(Material.BEETROOTS), "BEETROOTS harvestable");
        assertTrue(!VillagerWorkModule.isHarvestableCrop(Material.GRASS_BLOCK), "GRASS_BLOCK not harvestable");

        assertEquals(3, VillagerWorkModule.bonemealNextAge(0, 7, 3), "0 + 3 -> 3");
        assertEquals(7, VillagerWorkModule.bonemealNextAge(5, 7, 3), "clamped to maxAge 7");
        assertEquals(3, VillagerWorkModule.bonemealNextAge(2, 3, 2), "beetroot clamped to 3");

        assertTrue(VillagerWorkModule.harvestPrimaryAmount(Material.WHEAT, 3) >= VillagerWorkModule.harvestPrimaryAmount(Material.WHEAT, 1),
                "Tier 3 wheat yield >= Tier 1");
        assertTrue(VillagerWorkModule.harvestPrimaryAmount(Material.CARROTS, 1) >= 2, "Carrots drop at least 2");
    }

    private static void testWorkRadiusPresets() {
        assertEquals(8, VillagerWorkModule.DEFAULT_WORK_RADIUS, "default work radius is 8");
        assertEquals(3, VillagerWorkModule.clampWorkRadius(1), "min clamped to 3");
        assertEquals(24, VillagerWorkModule.clampWorkRadius(50), "max clamped to 24");
        assertEquals(12, VillagerWorkModule.clampWorkRadius(12), "valid radius unchanged");

        assertEquals(12, VillagerWorkModule.nextWorkRadiusPreset(8), "8 -> 12");
        assertEquals(16, VillagerWorkModule.nextWorkRadiusPreset(12), "12 -> 16");
        assertEquals(20, VillagerWorkModule.nextWorkRadiusPreset(16), "16 -> 20");
        assertEquals(24, VillagerWorkModule.nextWorkRadiusPreset(20), "20 -> 24");
        assertEquals(4, VillagerWorkModule.nextWorkRadiusPreset(24), "24 wraps to 4");
        assertEquals(6, VillagerWorkModule.nextWorkRadiusPreset(4), "4 -> 6");
        assertEquals(8, VillagerWorkModule.nextWorkRadiusPreset(6), "6 -> 8");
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
