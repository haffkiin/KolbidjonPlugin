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
        testFishermanBarrelAndSafetyHelpers();
        testFarmerPlantingRealModeAndStuckGuard();
        testDirectBlockAccessAndBedCard();
        testFarmerGlassGreenhouseAndSnowFixes();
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

    private static void testFishermanBarrelAndSafetyHelpers() {
        // Barrel without Shift ALWAYS binds Fisherman workstation (even for already-employed/recruited villagers!)
        assertTrue(VillagerWorkModule.shouldBarrelBindStation(false), "Plain RMB barrel binds Fisherman station");
        assertTrue(!VillagerWorkModule.shouldBarrelBindStation(true), "Shift+RMB barrel binds work chest/storage");

        // Fisherman's own Barrel can act as fallback chest if no separate chest is bound
        assertTrue(VillagerWorkModule.canStationActAsFallbackChest("FISHERMAN", Material.BARREL),
                "Fisherman BARREL acts as fallback work chest");
        assertTrue(!VillagerWorkModule.canStationActAsFallbackChest("LIBRARIAN", Material.LECTERN),
                "Librarian LECTERN is not a container");
        assertTrue(!VillagerWorkModule.canStationActAsFallbackChest("FARMER", Material.COMPOSTER),
                "Farmer COMPOSTER is not a container");

        // Expanded Fisherman interior blocks (winter & dock friendly)
        assertTrue(VillagerWorkModule.isInteriorBlock("FISHERMAN", Material.WATER), "Fisherman uses WATER");
        assertTrue(VillagerWorkModule.isInteriorBlock("FISHERMAN", Material.SOUL_CAMPFIRE), "Fisherman uses SOUL_CAMPFIRE");
        assertTrue(VillagerWorkModule.isInteriorBlock("FISHERMAN", Material.SOUL_LANTERN), "Fisherman uses SOUL_LANTERN");
        assertTrue(VillagerWorkModule.isInteriorBlock("FISHERMAN", Material.DRIED_KELP_BLOCK), "Fisherman uses DRIED_KELP_BLOCK");
        assertTrue(VillagerWorkModule.isInteriorBlock("FISHERMAN", Material.WATER_CAULDRON), "Fisherman uses WATER_CAULDRON");

        // Hazardous walk blocks must NEVER be walked directly onto
        assertTrue(VillagerWorkModule.isHazardousWalkBlock(Material.WATER), "WATER is hazardous to walk into");
        assertTrue(VillagerWorkModule.isHazardousWalkBlock(Material.CAMPFIRE), "CAMPFIRE is hazardous to walk onto");
        assertTrue(VillagerWorkModule.isHazardousWalkBlock(Material.SOUL_CAMPFIRE), "SOUL_CAMPFIRE is hazardous");
        assertTrue(VillagerWorkModule.isHazardousWalkBlock(Material.LAVA_CAULDRON), "LAVA_CAULDRON is hazardous");
        assertTrue(!VillagerWorkModule.isHazardousWalkBlock(Material.OAK_PLANKS), "OAK_PLANKS is safe floor");
        assertTrue(!VillagerWorkModule.isHazardousWalkBlock(Material.FARMLAND), "FARMLAND is safe floor");

        // Safe stand spot check
        assertTrue(VillagerWorkModule.isSafeStandSpot(Material.OAK_PLANKS, true, Material.AIR, true, Material.AIR, true),
                "Dry dock plank with 2 air blocks is safe stand spot");
        assertTrue(!VillagerWorkModule.isSafeStandSpot(Material.WATER, false, Material.AIR, true, Material.AIR, true),
                "Water floor is NOT safe stand spot");
        assertTrue(!VillagerWorkModule.isSafeStandSpot(Material.CAMPFIRE, true, Material.AIR, true, Material.AIR, true),
                "Campfire floor is NOT safe stand spot");
        assertTrue(!VillagerWorkModule.isSafeStandSpot(Material.OAK_PLANKS, true, Material.WATER, true, Material.AIR, true),
                "Flooded feet is NOT safe stand spot");

        // Vertical reach tolerance (hanging lanterns / elevated piers)
        assertTrue(VillagerWorkModule.isWithinReach(10.5, 64.0, 10.5, 11.5, 67.0, 10.5, 2.5, 3.2),
                "Hanging lantern 3 blocks above is within reach");
        assertTrue(!VillagerWorkModule.isWithinReach(10.5, 64.0, 10.5, 15.5, 64.0, 10.5, 2.5, 3.2),
                "5 blocks away horizontally is NOT within reach");

        // Daytime thunder pauses work but must NOT reset producedToday (only night resets it)
        assertTrue(VillagerWorkModule.shouldResetDailyProduction(12500L), "Night resets daily production");
        assertTrue(!VillagerWorkModule.shouldResetDailyProduction(6000L), "Daytime (even during thunder) does NOT reset daily production");

        // Expected station matching prevents accidental wrong-station binding
        assertTrue(VillagerWorkModule.matchesExpectedStation(Material.COMPOSTER, Material.COMPOSTER), "Composter matches Composter");
        assertTrue(VillagerWorkModule.matchesExpectedStation(Material.CAULDRON, Material.WATER_CAULDRON), "Cauldron matches Water Cauldron");
        assertTrue(!VillagerWorkModule.matchesExpectedStation(Material.COMPOSTER, Material.BARREL), "Composter does NOT match Barrel");
        assertTrue(VillagerWorkModule.matchesExpectedStation(null, Material.BARREL), "Null expected allows any station");
    }

    private static void testFarmerPlantingRealModeAndStuckGuard() {
        // Seed <-> Crop mapping
        assertEquals(Material.WHEAT, VillagerWorkModule.cropBlockForSeed(Material.WHEAT_SEEDS), "WHEAT_SEEDS -> WHEAT");
        assertEquals(Material.BEETROOTS, VillagerWorkModule.cropBlockForSeed(Material.BEETROOT_SEEDS), "BEETROOT_SEEDS -> BEETROOTS");
        assertEquals(Material.CARROTS, VillagerWorkModule.cropBlockForSeed(Material.CARROT), "CARROT -> CARROTS");
        assertEquals(Material.POTATOES, VillagerWorkModule.cropBlockForSeed(Material.POTATO), "POTATO -> POTATOES");
        assertEquals(null, VillagerWorkModule.cropBlockForSeed(Material.BREAD), "BREAD is not a seed");

        // Best seed selection prefers dominant farm crop, then wheat/beetroot seeds before food crops
        assertEquals(Material.CARROT,
                VillagerWorkModule.pickBestSeedFromChest(Map.of(Material.WHEAT_SEEDS, 10, Material.CARROT, 5), Material.CARROTS),
                "Prefers dominant crop seed (CARROT)");
        assertEquals(Material.WHEAT_SEEDS,
                VillagerWorkModule.pickBestSeedFromChest(Map.of(Material.CARROT, 10, Material.WHEAT_SEEDS, 4), null),
                "Without dominant crop, prefers WHEAT_SEEDS first");
        assertEquals(Material.POTATO,
                VillagerWorkModule.pickBestSeedFromChest(Map.of(Material.POTATO, 8), Material.WHEAT),
                "Falls back to available seed if dominant seed missing");
        assertEquals(null,
                VillagerWorkModule.pickBestSeedFromChest(Map.of(Material.BREAD, 16, Material.BONE_MEAL, 8), Material.WHEAT),
                "No seeds in chest -> null");

        // Real farm mode prevents fake chest exchange from eating seeds/bonemeal on real fields
        assertTrue(VillagerWorkModule.shouldUseRealFarmMode(true, false), "Custom farm bounds -> real farm mode");
        assertTrue(VillagerWorkModule.shouldUseRealFarmMode(false, true), "Crops/farmland present -> real farm mode");
        assertTrue(!VillagerWorkModule.shouldUseRealFarmMode(false, false), "No bounds and no farmland -> indoor workshop fallback");

        // Stuck-move guard: no telekinesis across walls/glass or far gaps
        assertTrue(!VillagerWorkModule.isMoveStuck(2000L, 1000L), "2s moving is not stuck");
        assertTrue(!VillagerWorkModule.isMoveStuck(10000L, 2000L), "10s still walking across 32x32 farm is NOT stuck");
        assertTrue(VillagerWorkModule.isMoveStuck(6000L, 4600L), "4.6s without moving IS stuck");
        assertTrue(VillagerWorkModule.isMoveStuck(18500L, 500L), "Over 18s total timeout IS stuck");
        assertTrue(VillagerWorkModule.canReachAcrossGapWhenStuck(1.6 * 1.6), "Adjacent 1.6 blocks is reachable");
        assertTrue(!VillagerWorkModule.canReachAcrossGapWhenStuck(3.2 * 3.2), "3.2 blocks away cannot telekinetically harvest");
        assertTrue(!VillagerWorkModule.canReachAcrossGapWhenStuck(8.0 * 8.0), "8 blocks away behind wall cannot telekinetically harvest");
    }

    private static void testDirectBlockAccessAndBedCard() {
        // Glass, glass panes, walls, fences, closed doors must block direct work access!
        assertTrue(VillagerWorkModule.isBlockingBarrier(Material.GLASS, true, false, false), "GLASS blocks reach");
        assertTrue(VillagerWorkModule.isBlockingBarrier(Material.GLASS_PANE, true, false, false), "GLASS_PANE blocks reach");
        assertTrue(VillagerWorkModule.isBlockingBarrier(Material.WHITE_STAINED_GLASS_PANE, true, false, false), "Stained glass pane blocks reach");
        assertTrue(VillagerWorkModule.isBlockingBarrier(Material.OAK_FENCE, true, false, false), "Fence blocks reach");
        assertTrue(VillagerWorkModule.isBlockingBarrier(Material.COBBLESTONE_WALL, true, false, false), "Wall blocks reach");
        assertTrue(VillagerWorkModule.isBlockingBarrier(Material.OAK_DOOR, true, false, false), "Closed door blocks reach");
        assertTrue(VillagerWorkModule.isBlockingBarrier(Material.STONE, true, false, false), "Solid stone blocks reach");

        // Passable / open blocks do NOT block reach
        assertTrue(!VillagerWorkModule.isBlockingBarrier(Material.AIR, false, true, false), "AIR does not block");
        assertTrue(!VillagerWorkModule.isBlockingBarrier(Material.WHEAT, false, true, false), "WHEAT does not block");
        assertTrue(!VillagerWorkModule.isBlockingBarrier(Material.OAK_DOOR, true, false, true), "Open door does not block");
        assertTrue(!VillagerWorkModule.isBlockingBarrier(Material.TORCH, false, true, false), "Torch does not block");
        assertTrue(!VillagerWorkModule.isBlockingBarrier(Material.WHITE_CARPET, false, true, false), "Carpet does not block");

        // Direct block interaction requires BOTH tight proximity AND unobstructed line
        assertTrue(VillagerWorkModule.canInteractWithBlock(1.4, 0.5, 1.9, 2.0, true), "Close and unobstructed -> OK");
        assertTrue(!VillagerWorkModule.canInteractWithBlock(1.4, 0.5, 1.9, 2.0, false), "Close but behind glass pane -> BLOCKED");
        assertTrue(!VillagerWorkModule.canInteractWithBlock(4.5, 0.0, 1.9, 2.0, true), "Too far away -> BLOCKED");
        assertTrue(!VillagerWorkModule.canInteractWithBlock(1.0, 3.5, 1.9, 2.0, true), "Too high vertically -> BLOCKED");

        // Work card bed line formatting
        String boundLine = VillagerWorkModule.formatBedCardLine(true, "100, 64, -20", false);
        assertTrue(boundLine.contains("есть") && boundLine.contains("100, 64, -20"), "Bound bed shows 'есть' + coords");
        String vanillaLine = VillagerWorkModule.formatBedCardLine(false, "105, 64, -18", true);
        assertTrue(vanillaLine.contains("есть") && vanillaLine.contains("авто"), "Vanilla home bed shows 'есть' + auto");
        String noBedLine = VillagerWorkModule.formatBedCardLine(false, null, false);
        assertTrue(noBedLine.contains("нет"), "No bed shows 'нет'");
    }

    private static void testFarmerGlassGreenhouseAndSnowFixes() {
        // 1. Snow layers (1..4) must be walkable and NOT block line-of-sight
        assertTrue(VillagerWorkModule.isWalkableSnowLayer(Material.SNOW, 1), "1-layer snow is walkable");
        assertTrue(VillagerWorkModule.isWalkableSnowLayer(Material.SNOW, 2), "2-layer snow is walkable");
        assertTrue(VillagerWorkModule.isWalkableSnowLayer(Material.SNOW, 4), "4-layer snow is walkable");
        assertTrue(!VillagerWorkModule.isWalkableSnowLayer(Material.SNOW, 0), "0 layers invalid");
        assertTrue(!VillagerWorkModule.isWalkableSnowLayer(Material.SNOW, 5), "5-layer deep snow not walkable");
        assertTrue(!VillagerWorkModule.isWalkableSnowLayer(Material.SNOW_BLOCK, 2), "SNOW_BLOCK is solid block, not snow layer");

        assertTrue(VillagerWorkModule.isSafeStandSpotWithSnow(
                Material.GRASS_BLOCK, true, Material.SNOW, false, 2, Material.AIR, true),
                "2-layer snow on grass (isPassable=false in Paper 26.2) must be safe stand spot");
        assertTrue(VillagerWorkModule.isSafeStandSpotWithSnow(
                Material.GRASS_BLOCK, true, Material.SNOW, false, 3, Material.AIR, true),
                "3-layer snow on grass must be safe stand spot");
        assertTrue(!VillagerWorkModule.isSafeStandSpotWithSnow(
                Material.GRASS_BLOCK, true, Material.SNOW, false, 6, Material.AIR, true),
                "6-layer snow is too tall to stand in");
        assertTrue(!VillagerWorkModule.isSafeStandSpotWithSnow(
                Material.GRASS_BLOCK, true, Material.GLASS_PANE, false, 0, Material.AIR, true),
                "GLASS_PANE is never a safe stand spot");
        assertTrue(VillagerWorkModule.isSafeStandSpotWithSnow(
                Material.FARMLAND, true, Material.WHEAT, true, 0, Material.AIR, true),
                "WHEAT on FARMLAND is safe stand spot");

        // 5-arg barrier check with snow layers
        assertTrue(!VillagerWorkModule.isBlockingBarrier(Material.SNOW, false, false, false, 2),
                "2-layer snow does NOT block line of sight");
        assertTrue(!VillagerWorkModule.isBlockingBarrier(Material.SNOW, true, false, false, 3),
                "3-layer snow does NOT block line of sight");
        assertTrue(VillagerWorkModule.isBlockingBarrier(Material.SNOW, true, false, false, 6),
                "6-layer snow blocks line of sight");
        assertTrue(VillagerWorkModule.isBlockingBarrier(Material.GLASS_PANE, true, false, false, 0),
                "GLASS_PANE blocks line of sight");

        // 2. Diagonal corner LOS: sealed glass corner blocks, single adjacent glass pane does NOT false-positive!
        assertTrue(!VillagerWorkModule.isDiagonalCornerClear(true, true),
                "Sealed corner (both orthogonal blocks are glass/walls) must BLOCK reach");
        assertTrue(VillagerWorkModule.isDiagonalCornerClear(true, false),
                "Single adjacent glass pane next to chest with open side must NOT falsely block");
        assertTrue(VillagerWorkModule.isDiagonalCornerClear(false, true),
                "Other single open corner must NOT falsely block");
        assertTrue(VillagerWorkModule.isDiagonalCornerClear(false, false),
                "Both corners open -> clear");

        // 3. Path endpoint accessibility: partial path ending outside glass must be rejected
        assertTrue(!VillagerWorkModule.isPathEndpointAccessible(true, 1.2, 0.2, false, 1.9, 2.0),
                "Path ending outside glass wall (clearLine=false) is NOT accessible");
        assertTrue(!VillagerWorkModule.isPathEndpointAccessible(true, 4.5, 0.0, true, 1.9, 2.0),
                "Path ending 4.5 blocks short is NOT accessible");
        assertTrue(!VillagerWorkModule.isPathEndpointAccessible(false, 0.5, 0.0, true, 1.9, 2.0),
                "Missing path is NOT accessible");
        assertTrue(VillagerWorkModule.isPathEndpointAccessible(true, 0.6, 0.2, true, 1.9, 2.0),
                "Path ending at crop with clear line IS accessible");

        // 4. Anti-thrash pathfinding reissue guard
        assertTrue(!VillagerWorkModule.shouldReissueMove(true, true, 1000L),
                "Do NOT reset active path to same target every 1s");
        assertTrue(VillagerWorkModule.shouldReissueMove(true, true, 3100L),
                "Allow refresh after >=3s");
        assertTrue(VillagerWorkModule.shouldReissueMove(true, false, 500L),
                "Immediately issue when target changed");
        assertTrue(VillagerWorkModule.shouldReissueMove(false, true, 500L),
                "Immediately issue when path finished/lost");

        // 5. Orthogonal approach preferred over diagonal corner + barrier cluster backoff
        assertTrue(VillagerWorkModule.approachScore(1, 0, 0, 4.0) < VillagerWorkModule.approachScore(1, 1, 0, 4.0),
                "Orthogonal stand spot preferred over diagonal corner");
        assertTrue(VillagerWorkModule.unreachableCooldownMs(true) >= 45_000L,
                "Glass/barrier-blocked target gets >=45s backoff");
        assertTrue(VillagerWorkModule.unreachableCooldownMs(false) >= 30_000L,
                "Normal unreachable target gets >=30s backoff");

        // 6. Door cross-side selection picks safe tile closest to target
        assertEquals(0, VillagerWorkModule.pickDoorCrossSideIndex(9.0, true, 25.0, true),
                "Picks side A when closer to target");
        assertEquals(1, VillagerWorkModule.pickDoorCrossSideIndex(25.0, true, 4.0, true),
                "Picks side B when closer to target");
        assertEquals(1, VillagerWorkModule.pickDoorCrossSideIndex(4.0, false, 25.0, true),
                "Skips unsafe side A and picks safe side B");
        assertEquals(-1, VillagerWorkModule.pickDoorCrossSideIndex(4.0, false, 9.0, false),
                "Returns -1 when neither side is safe");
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
