package com.novisvet.kolbidjon;

import org.bukkit.Material;

public class StructureWinterAndCleanCheck {

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAILED: " + msg);
    }

    public static void main(String[] args) {
        // 1. Winter biomes allowed for Caravanserai & Oasis (for WinterWorldPlugin compatibility)
        for (String b : new String[]{"snowy_plains", "snowy_taiga", "grove", "snowy_slopes"}) {
            assertTrue(StructureModule.isCaravanseraiBiome(b), "Caravanserai should allow " + b);
            assertTrue(StructureModule.isOasisBiome(b), "Oasis should allow " + b);
        }
        assertTrue(!StructureModule.isCaravanseraiBiome("ocean"), "Caravanserai must NOT allow ocean");
        assertTrue(!StructureModule.isOasisBiome("deep_ocean"), "Oasis must NOT allow deep_ocean");

        // 2. Signature blocks for ghost-structure cleanup
        assertTrue(StructureModule.isSignatureBlock("tents", Material.SANDSTONE), "Caravanserai signature: sandstone");
        assertTrue(StructureModule.isSignatureBlock("tents", Material.SMOOTH_SANDSTONE), "Caravanserai signature: smooth_sandstone");
        assertTrue(!StructureModule.isSignatureBlock("tents", Material.WATER), "Water is not Caravanserai");

        assertTrue(StructureModule.isSignatureBlock("shrines", Material.POLISHED_BLACKSTONE_BRICKS), "Shrine signature: blackstone bricks");
        assertTrue(StructureModule.isSignatureBlock("shrines", Material.CRYING_OBSIDIAN), "Shrine signature: crying obsidian");
        assertTrue(!StructureModule.isSignatureBlock("shrines", Material.WATER), "Water is not Shrine");

        assertTrue(StructureModule.isSignatureBlock("chapels", Material.CALCITE), "Chapel signature: calcite");
        assertTrue(StructureModule.isSignatureBlock("observatories", Material.AMETHYST_BLOCK), "Observatory signature: amethyst");
        assertTrue(StructureModule.isSignatureBlock("forges", Material.ANVIL), "Forge signature: anvil");
        assertTrue(StructureModule.isSignatureBlock("oases", Material.MOSS_BLOCK), "Oasis signature: moss_block");

        System.out.println("StructureWinterAndCleanCheck: OK");
    }
}
