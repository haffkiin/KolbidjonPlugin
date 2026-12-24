package com.novisvet.kolbidjon;

import org.bukkit.Material;

public class CityRaidAndDoorsCheck {

    public static void main(String[] args) {
        testVillagerDoorHelpers();
        testRaidCooldownAndScaling();
        testRaidCompassAndSpawnSafety();
        testRaidSabotageAndLootWhitelists();
        testRaidEvacuationAndGuardAggro();
        testRaidGlowHelpers();
        System.out.println("CityRaidAndDoorsCheck PASSED!");
    }

    private static void testVillagerDoorHelpers() {
        assertTrue(SultanateModule.isVillagerOperableDoor(Material.OAK_DOOR), "OAK_DOOR operable");
        assertTrue(SultanateModule.isVillagerOperableDoor(Material.SPRUCE_DOOR), "SPRUCE_DOOR operable");
        assertTrue(SultanateModule.isVillagerOperableDoor(Material.DARK_OAK_DOOR), "DARK_OAK_DOOR operable");
        assertTrue(SultanateModule.isVillagerOperableDoor(Material.CRIMSON_DOOR), "CRIMSON_DOOR operable");
        assertTrue(!SultanateModule.isVillagerOperableDoor(Material.IRON_DOOR), "IRON_DOOR not operable by villagers");
        assertTrue(!SultanateModule.isVillagerOperableDoor(Material.OAK_TRAPDOOR), "TRAPDOOR not a door");
        assertTrue(!SultanateModule.isVillagerOperableDoor(Material.CHEST), "CHEST not a door");

        // Close door only when open, elapsed >= 1200ms, and nobody standing in doorway
        assertTrue(SultanateModule.shouldCloseVillagerDoor(true, 1500L, false, false),
                "Open door with nobody near after 1.5s should close");
        assertTrue(!SultanateModule.shouldCloseVillagerDoor(false, 5000L, false, false),
                "Already closed door should not trigger");
        assertTrue(!SultanateModule.shouldCloseVillagerDoor(true, 500L, false, false),
                "Too soon (<1200ms) should not close yet");
        assertTrue(!SultanateModule.shouldCloseVillagerDoor(true, 3000L, true, false),
                "Villager still near doorway should not close");
        assertTrue(!SultanateModule.shouldCloseVillagerDoor(true, 3000L, false, true),
                "Player near doorway should not slam door in their face");
    }

    private static void testRaidCooldownAndScaling() {
        long now = 10_000_000L;
        assertTrue(SultanateModule.isRaidCooldownReady(now, 0L, 90), "First raid ever is ready");
        assertTrue(!SultanateModule.isRaidCooldownReady(now, now - 30L * 60_000L, 90), "30m < 90m cooldown not ready");
        assertTrue(SultanateModule.isRaidCooldownReady(now, now - 95L * 60_000L, 90), "95m >= 90m cooldown is ready");

        SultanateModule.RaidPlan p1 = SultanateModule.buildRaidPlan(1, 5);
        SultanateModule.RaidPlan p2 = SultanateModule.buildRaidPlan(2, 7);
        SultanateModule.RaidPlan p3 = SultanateModule.buildRaidPlan(3, 10);
        SultanateModule.RaidPlan p5 = SultanateModule.buildRaidPlan(5, 16);

        assertTrue(p1.totalRaiders() >= 6, "Level 1 raid stronger than old 4 raiders");
        assertTrue(p2.waves() >= 2 && p2.totalRaiders() > p1.totalRaiders(), "Level 2 has 2+ waves and more raiders");
        assertTrue(p3.totalRaiders() > p2.totalRaiders(), "Level 3 stronger than Level 2");
        assertTrue(p5.totalRaiders() >= 12 && p5.waves() >= 2, "Level 5 capital raid is serious");
        assertTrue(p1.waveSize(1) > 0, "Wave 1 has positive size");
        int sumP2 = 0;
        for (int w = 1; w <= p2.waves(); w++) sumP2 += p2.waveSize(w);
        assertEquals(p2.totalRaiders(), sumP2, "Sum of wave sizes equals totalRaiders");

        assertTrue(SultanateModule.calculateRaidReward(3, 10) > SultanateModule.calculateRaidReward(1, 6),
                "Harder raid yields higher reward");
    }

    private static void testRaidCompassAndSpawnSafety() {
        assertEquals("с Севера", SultanateModule.compassDirectionRu(0, -30), "Negative Z is North");
        assertEquals("с Юга", SultanateModule.compassDirectionRu(0, 30), "Positive Z is South");
        assertEquals("с Востока", SultanateModule.compassDirectionRu(30, 0), "Positive X is East");
        assertEquals("с Запада", SultanateModule.compassDirectionRu(-30, 0), "Negative X is West");
        assertEquals("с Северо-Востока", SultanateModule.compassDirectionRu(25, -25), "NE direction");

        // Spawn spot safety: solid natural ground, no leaves, no water/lava, no glass/fences
        assertTrue(SultanateModule.isValidRaidSpawnSpot(Material.GRASS_BLOCK, true, true, true, false),
                "Grass block with open air is valid raid spawn");
        assertTrue(SultanateModule.isValidRaidSpawnSpot(Material.SNOW_BLOCK, true, true, true, false),
                "Snow block is valid raid spawn");
        assertTrue(!SultanateModule.isValidRaidSpawnSpot(Material.OAK_LEAVES, true, true, true, false),
                "Leaves are NOT valid raid spawn");
        assertTrue(!SultanateModule.isValidRaidSpawnSpot(Material.WATER, false, true, true, true),
                "Water is NOT valid raid spawn");
        assertTrue(!SultanateModule.isValidRaidSpawnSpot(Material.GLASS, true, true, true, false),
                "Glass roof is NOT valid raid spawn");
        assertTrue(!SultanateModule.isValidRaidSpawnSpot(Material.OAK_FENCE, true, true, true, false),
                "Fence is NOT valid raid spawn");
        assertTrue(!SultanateModule.isValidRaidSpawnSpot(Material.STONE, true, false, true, false),
                "Blocked feet is NOT valid raid spawn");
    }

    private static void testRaidSabotageAndLootWhitelists() {
        // Sabotage whitelist: ONLY wooden doors and glass/glass panes
        assertTrue(SultanateModule.isSabotageableBlock(Material.OAK_DOOR), "Wooden door can be broken by raiders");
        assertTrue(SultanateModule.isSabotageableBlock(Material.SPRUCE_DOOR), "Spruce door can be broken");
        assertTrue(SultanateModule.isSabotageableBlock(Material.GLASS), "Glass can be shattered");
        assertTrue(SultanateModule.isSabotageableBlock(Material.GLASS_PANE), "Glass pane can be shattered");
        assertTrue(SultanateModule.isSabotageableBlock(Material.BLUE_STAINED_GLASS_PANE), "Stained glass pane can be shattered");

        // Strictly forbidden sabotage targets
        assertTrue(!SultanateModule.isSabotageableBlock(Material.CHEST), "CHEST must NEVER be broken");
        assertTrue(!SultanateModule.isSabotageableBlock(Material.TRAPPED_CHEST), "TRAPPED_CHEST must NEVER be broken");
        assertTrue(!SultanateModule.isSabotageableBlock(Material.BARREL), "BARREL must NEVER be broken");
        assertTrue(!SultanateModule.isSabotageableBlock(Material.RED_BED), "BED must NEVER be broken");
        assertTrue(!SultanateModule.isSabotageableBlock(Material.IRON_DOOR), "IRON_DOOR must NEVER be broken");
        assertTrue(!SultanateModule.isSabotageableBlock(Material.OAK_PLANKS), "Wall planks must NEVER be broken");
        assertTrue(!SultanateModule.isSabotageableBlock(Material.COMPOSTER), "Workstation must NEVER be broken");

        // Light looting whitelist: only simple common provisions/materials, NO valuables or custom items
        assertTrue(SultanateModule.isLootableRaidItem(Material.BREAD, false), "Plain bread can be looted");
        assertTrue(SultanateModule.isLootableRaidItem(Material.WHEAT, false), "Plain wheat can be looted");
        assertTrue(SultanateModule.isLootableRaidItem(Material.COAL, false), "Plain coal can be looted");
        assertTrue(SultanateModule.isLootableRaidItem(Material.CARROT, false), "Plain carrot can be looted");

        assertTrue(!SultanateModule.isLootableRaidItem(Material.BREAD, true), "Custom-meta item must NEVER be looted");
        assertTrue(!SultanateModule.isLootableRaidItem(Material.DIAMOND, false), "DIAMOND must NEVER be looted");
        assertTrue(!SultanateModule.isLootableRaidItem(Material.NETHERITE_INGOT, false), "NETHERITE must NEVER be looted");
        assertTrue(!SultanateModule.isLootableRaidItem(Material.EMERALD, false), "EMERALD must NEVER be looted");
        assertTrue(!SultanateModule.isLootableRaidItem(Material.ENCHANTED_BOOK, false), "ENCHANTED_BOOK must NEVER be looted");
        assertTrue(!SultanateModule.isLootableRaidItem(Material.DIAMOND_SWORD, false), "Gear must NEVER be looted");
    }

    private static void testRaidEvacuationAndGuardAggro() {
        // Civilians & Advisor evacuate during active raid; guards & leashed villagers do not
        assertTrue(SultanateModule.shouldEvacuateForRaid(true, false, false, false, false, true),
                "Citizen evacuates during active raid");
        assertTrue(SultanateModule.shouldEvacuateForRaid(false, false, true, true, false, true),
                "Advisor Tariq evacuates during active raid");
        assertTrue(!SultanateModule.shouldEvacuateForRaid(true, true, false, false, false, true),
                "Guard (Janissary) fights instead of hiding");
        assertTrue(!SultanateModule.shouldEvacuateForRaid(true, false, false, false, true, true),
                "Leashed villager is not forced into shelter");
        assertTrue(!SultanateModule.shouldEvacuateForRaid(true, false, false, false, false, false),
                "No raid -> no evacuation");

        // Guard aggro radius dramatically expands during raid
        assertTrue(SultanateModule.guardAggroRadius(true) >= 100.0, "Guard responds across whole city during raid");
        assertTrue(SultanateModule.guardAggroRadius(false) >= 24.0, "Guard patrols with generous peacetime radius");
        assertTrue(SultanateModule.guardAggroRadius(true) > SultanateModule.guardAggroRadius(false),
                "Raid aggro radius > peacetime aggro radius");
    }

    private static void testRaidGlowHelpers() {
        assertTrue(SultanateModule.BELL_GLOW_DURATION_TICKS >= 20 * 10, "Bell glow lasts at least 10 seconds");
        assertTrue(SultanateModule.BELL_GLOW_RADIUS >= 100.0, "Bell glow covers whole city");
        assertTrue(SultanateModule.shouldAutoGlowRaiders(1, 5_000L), "Last 1 raider auto-glows immediately");
        assertTrue(SultanateModule.shouldAutoGlowRaiders(2, 5_000L), "Last 2 raiders auto-glow");
        assertTrue(!SultanateModule.shouldAutoGlowRaiders(5, 10_000L), "Fresh full wave does not auto-glow yet");
        assertTrue(SultanateModule.shouldAutoGlowRaiders(5, 95_000L), "Wave dragging past 90s auto-glows all remaining");
        assertTrue(!SultanateModule.shouldAutoGlowRaiders(0, 120_000L), "Zero alive -> no glow");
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
