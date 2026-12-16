package com.novisvet.kolbidjon;

import org.bukkit.Material;

public class VillagerBedAndLeadCheck {

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAILED: " + msg);
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("FAILED: " + msg + " | expected=" + expected + ", actual=" + actual);
        }
    }

    public static void main(String[] args) {
        // 1. Bed item recognition (all colors, no RegistryAccess needed)
        assertTrue(SultanateModule.isBedMaterial(Material.RED_BED), "RED_BED is bed");
        assertTrue(SultanateModule.isBedMaterial(Material.WHITE_BED), "WHITE_BED is bed");
        assertTrue(SultanateModule.isBedMaterial(Material.BLUE_BED), "BLUE_BED is bed");
        assertTrue(!SultanateModule.isBedMaterial(Material.LEAD), "LEAD is not bed");
        assertTrue(!SultanateModule.isBedMaterial(null), "null is not bed");

        // 2. Bed coordinate serialization/parsing
        String serialized = SultanateModule.serializeBedLocation("world", 120, 65, -45);
        assertEquals("world:120:65:-45", serialized, "serialize bed location");
        String[] parsed = SultanateModule.parseBedLocation(serialized);
        assertTrue(parsed != null && parsed.length == 4, "parse valid bed location");
        assertEquals("world", parsed[0], "world name");
        assertEquals("120", parsed[1], "x");
        assertEquals("65", parsed[2], "y");
        assertEquals("-45", parsed[3], "z");
        assertEquals(null, SultanateModule.parseBedLocation("bad"), "invalid bed string -> null");

        // 3. Curfew/city-leash must pause while villager is on a player's lead
        assertTrue(!SultanateModule.shouldReturnVillagerHome(true, false, 15, 0.0, true), "Leashed villager must NOT be teleported/curfewed");
        assertTrue(!SultanateModule.shouldReturnVillagerHome(false, true, 15, 0.0, true), "Leashed villager outside city must NOT be yanked back");
        assertTrue(SultanateModule.shouldReturnVillagerHome(true, false, 15, 0.0, false), "Unleashed villager at night returns home");

        // 4. City Advisor (Tariq) can also be leashed/bed-bound, while world quest NPCs stay protected
        assertTrue(SultanateModule.canLeadOrBindVillager(false, false), "Regular villager allowed");
        assertTrue(SultanateModule.canLeadOrBindVillager(true, true), "City Advisor Tariq allowed");
        assertTrue(!SultanateModule.canLeadOrBindVillager(true, false), "World quest NPC (Kolbidjon/Apostate/Priest) protected");

        // 5. Night curfew includes regular citizens AND City Advisor Tariq (so Tariq goes indoors at night!)
        assertTrue(SultanateModule.shouldParticipateInNightCurfew(true, false, false, false), "Regular citizen goes indoors at night");
        assertTrue(!SultanateModule.shouldParticipateInNightCurfew(true, true, false, false), "Janissary guard stays on patrol");
        assertTrue(SultanateModule.shouldParticipateInNightCurfew(false, false, true, true), "City Advisor Tariq goes indoors at night");
        assertTrue(!SultanateModule.shouldParticipateInNightCurfew(false, false, true, false), "World quest NPC does not participate in city curfew");

        System.out.println("VillagerBedAndLeadCheck: OK");
    }
}
