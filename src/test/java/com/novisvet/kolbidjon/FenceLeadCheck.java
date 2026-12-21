package com.novisvet.kolbidjon;

import org.bukkit.Material;

import java.util.List;

public class FenceLeadCheck {

    public static void main(String[] args) {
        testFenceMaterialDetection();
        testCanonicalPairKey();
        testDistanceValidation();
        testSerializationRoundTrip();
        testConnectionLookupAndRemoval();
        System.out.println("FenceLeadCheck PASSED!");
    }

    private static void testFenceMaterialDetection() {
        assertTrue(FenceLeadModule.isFenceMaterial(Material.OAK_FENCE), "OAK_FENCE is fence");
        assertTrue(FenceLeadModule.isFenceMaterial(Material.SPRUCE_FENCE), "SPRUCE_FENCE is fence");
        assertTrue(FenceLeadModule.isFenceMaterial(Material.DARK_OAK_FENCE), "DARK_OAK_FENCE is fence");
        assertTrue(FenceLeadModule.isFenceMaterial(Material.NETHER_BRICK_FENCE), "NETHER_BRICK_FENCE is fence");
        assertTrue(FenceLeadModule.isFenceMaterial(Material.BAMBOO_FENCE), "BAMBOO_FENCE is fence");
        assertTrue(FenceLeadModule.isFenceMaterial(Material.CHERRY_FENCE), "CHERRY_FENCE is fence");
        assertTrue(!FenceLeadModule.isFenceMaterial(Material.OAK_FENCE_GATE), "Fence gate is NOT fence");
        assertTrue(!FenceLeadModule.isFenceMaterial(Material.COBBLESTONE_WALL), "Wall is NOT fence");
        assertTrue(!FenceLeadModule.isFenceMaterial(Material.OAK_PLANKS), "Planks are NOT fence");
        assertTrue(!FenceLeadModule.isFenceMaterial(null), "null is NOT fence");
    }

    private static void testCanonicalPairKey() {
        String ab = FenceLeadModule.canonicalPairKey("world", 10, 64, 20, 15, 64, 25);
        String ba = FenceLeadModule.canonicalPairKey("world", 15, 64, 25, 10, 64, 20);
        assertEquals(ab, ba, "A->B and B->A must produce identical canonical pair key");

        String sameXDiffY = FenceLeadModule.canonicalPairKey("world", 10, 64, 20, 10, 68, 20);
        String sameXDiffYRev = FenceLeadModule.canonicalPairKey("world", 10, 68, 20, 10, 64, 20);
        assertEquals(sameXDiffY, sameXDiffYRev, "Vertical fence pair canonicalization");

        String other = FenceLeadModule.canonicalPairKey("world", 10, 64, 20, 16, 64, 25);
        assertTrue(!ab.equals(other), "Different fence pairs must have different keys");
    }

    private static void testDistanceValidation() {
        assertTrue(!FenceLeadModule.isValidFencePair("world", 10, 64, 20, "world", 10, 64, 20, 24.0),
                "Same fence block rejected");
        assertTrue(!FenceLeadModule.isValidFencePair("world", 10, 64, 20, "world_nether", 12, 64, 20, 24.0),
                "Cross-world fence pair rejected");
        assertTrue(FenceLeadModule.isValidFencePair("world", 10, 64, 20, "world", 11, 64, 20, 24.0),
                "Adjacent fence blocks allowed");
        assertTrue(FenceLeadModule.isValidFencePair("world", 0, 64, 0, "world", 24, 64, 0, 24.0),
                "Exact max distance 24 allowed");
        assertTrue(!FenceLeadModule.isValidFencePair("world", 0, 64, 0, "world", 25, 64, 0, 24.0),
                "Distance > 24 rejected");
        assertTrue(FenceLeadModule.isValidFencePair("world", 0, 64, 0, "world", 10, 72, 10, 24.0),
                "3D diagonal inside 24 blocks allowed");
    }

    private static void testSerializationRoundTrip() {
        FenceLeadModule.FenceLink link = new FenceLeadModule.FenceLink(
                "world", 12, 65, -40, 20, 67, -32
        );
        String raw = FenceLeadModule.serializeLink(link);
        FenceLeadModule.FenceLink parsed = FenceLeadModule.parseLink(raw);
        assertTrue(parsed != null, "Valid serialized link must parse");
        assertEquals(link, parsed, "FenceLink round-trip equality");

        assertTrue(FenceLeadModule.parseLink(null) == null, "null raw -> null");
        assertTrue(FenceLeadModule.parseLink("") == null, "empty raw -> null");
        assertTrue(FenceLeadModule.parseLink("world,1,2,3") == null, "short raw -> null");
        assertTrue(FenceLeadModule.parseLink("world,a,2,3,4,5,6") == null, "bad int -> null");
    }

    private static void testConnectionLookupAndRemoval() {
        FenceLeadModule.FenceLink l1 = new FenceLeadModule.FenceLink("world", 0, 64, 0, 5, 64, 0);
        FenceLeadModule.FenceLink l2 = new FenceLeadModule.FenceLink("world", 5, 64, 0, 10, 64, 0);
        FenceLeadModule.FenceLink l3 = new FenceLeadModule.FenceLink("world", 20, 64, 20, 25, 64, 20);

        assertTrue(l1.touches("world", 0, 64, 0), "l1 touches A");
        assertTrue(l1.touches("world", 5, 64, 0), "l1 touches B");
        assertTrue(!l1.touches("world", 10, 64, 0), "l1 does not touch C");

        List<FenceLeadModule.FenceLink> matchingMid = FenceLeadModule.findLinksTouching(List.of(l1, l2, l3), "world", 5, 64, 0);
        assertEquals(2, matchingMid.size(), "Middle post in chain touches 2 links");

        List<FenceLeadModule.FenceLink> matchingEnd = FenceLeadModule.findLinksTouching(List.of(l1, l2, l3), "world", 0, 64, 0);
        assertEquals(1, matchingEnd.size(), "End post touches 1 link");

        assertEquals("world,5,64,0", FenceLeadModule.blockKey("world", 5, 64, 0), "Block key format");
        assertEquals(24.0, FenceLeadModule.clampMaxDistance(24.0), "Default max distance 24");
        assertEquals(4.0, FenceLeadModule.clampMaxDistance(1.0), "Min distance clamped to 4");
        assertEquals(48.0, FenceLeadModule.clampMaxDistance(99.0), "Max distance clamped to 48");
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
