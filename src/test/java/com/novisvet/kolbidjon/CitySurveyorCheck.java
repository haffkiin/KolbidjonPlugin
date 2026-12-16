package com.novisvet.kolbidjon;

/**
 * Pure unit tests for CitySurveyorModule (TDD: test-first).
 */
public class CitySurveyorCheck {

    public static void main(String[] args) {
        testChunkClassification();
        testRgbSelection();
        testMapGridMapping();
        testGuiGridSlotMapping();
        testActionBarFormatting();
        testPanClamping();
        System.out.println("CitySurveyorCheck: ALL PASSED");
    }

    private static void testChunkClassification() {
        assertEquals(CitySurveyorModule.ChunkRelation.OWN,
                CitySurveyorModule.classifyChunk("erevan", "erevan", false, false),
                "own city chunk");
        assertEquals(CitySurveyorModule.ChunkRelation.ALLY,
                CitySurveyorModule.classifyChunk("erevan", "baghdad", true, false),
                "ally city chunk");
        assertEquals(CitySurveyorModule.ChunkRelation.FOREIGN,
                CitySurveyorModule.classifyChunk("erevan", "baghdad", false, false),
                "foreign city chunk");
        assertEquals(CitySurveyorModule.ChunkRelation.BUYABLE,
                CitySurveyorModule.classifyChunk("erevan", null, false, true),
                "adjacent free chunk is buyable");
        assertEquals(CitySurveyorModule.ChunkRelation.WILDERNESS,
                CitySurveyorModule.classifyChunk("erevan", null, false, false),
                "non-adjacent free chunk is wilderness");
        assertEquals(CitySurveyorModule.ChunkRelation.WILDERNESS,
                CitySurveyorModule.classifyChunk(null, null, false, true),
                "player without city cannot buy chunk");
    }

    private static void testRgbSelection() {
        int[] buyable = CitySurveyorModule.rgbForChunk(CitySurveyorModule.ChunkRelation.BUYABLE, "§6", CityDistrictModule.DISTRICT_NONE);
        assertTrue(buyable[1] > 200 && buyable[0] < 100, "buyable chunk should be bright green");

        int[] foreign = CitySurveyorModule.rgbForChunk(CitySurveyorModule.ChunkRelation.FOREIGN, "§6", CityDistrictModule.DISTRICT_NONE);
        assertTrue(foreign[0] > 200 && foreign[1] < 100, "foreign chunk should be red");

        int[] ally = CitySurveyorModule.rgbForChunk(CitySurveyorModule.ChunkRelation.ALLY, "§6", CityDistrictModule.DISTRICT_NONE);
        assertTrue(ally[0] > 150 && ally[2] > 200, "ally chunk should be purple/magenta");

        int[] fort = CitySurveyorModule.rgbForChunk(CitySurveyorModule.ChunkRelation.OWN, "§6", CityDistrictModule.DISTRICT_FORT);
        assertTrue(fort[2] > 200 && fort[0] < 120, "fort district should be blue");

        int[] plainOwn = CitySurveyorModule.rgbForChunk(CitySurveyorModule.ChunkRelation.OWN, "§b", CityDistrictModule.DISTRICT_NONE);
        assertEquals(85, plainOwn[0], "plain own chunk uses city color R");
        assertEquals(255, plainOwn[1], "plain own chunk uses city color G");
        assertEquals(255, plainOwn[2], "plain own chunk uses city color B");
    }

    private static void testMapGridMapping() {
        // 15x15 chunks, 8px per chunk, 4px border => 4 + 15*8 + 4 = 128
        assertEquals(15, CitySurveyorModule.MAP_GRID_CHUNKS, "map grid size");
        assertEquals(8, CitySurveyorModule.MAP_CELL_PX, "map cell pixels");
        assertEquals(4, CitySurveyorModule.MAP_BORDER_PX, "map border pixels");
        assertEquals(128, CitySurveyorModule.MAP_BORDER_PX * 2 + CitySurveyorModule.MAP_GRID_CHUNKS * CitySurveyorModule.MAP_CELL_PX, "exact 128px canvas");

        // Center chunk (dx=0, dz=0) should start at pixel 4 + 7*8 = 60
        assertEquals(60, CitySurveyorModule.chunkOffsetToPixel(0), "center chunk pixel start");
        assertEquals(4, CitySurveyorModule.chunkOffsetToPixel(-7), "top-left chunk pixel start");
        assertEquals(116, CitySurveyorModule.chunkOffsetToPixel(7), "bottom-right chunk pixel start");
    }

    private static void testGuiGridSlotMapping() {
        // 9x5 grid (slots 0..44), center slot is row=2, col=4 => slot 22
        assertEquals(22, CitySurveyorModule.guiSlotForOffset(0, 0), "center GUI slot");
        assertEquals(0, CitySurveyorModule.guiSlotForOffset(-4, -2), "top-left GUI slot");
        assertEquals(44, CitySurveyorModule.guiSlotForOffset(4, 2), "bottom-right GUI slot");
        assertEquals(-1, CitySurveyorModule.guiSlotForOffset(5, 0), "out of bounds X");
        assertEquals(-1, CitySurveyorModule.guiSlotForOffset(0, 3), "out of bounds Z");

        int[] back = CitySurveyorModule.guiOffsetForSlot(22);
        assertEquals(0, back[0], "slot 22 dx");
        assertEquals(0, back[1], "slot 22 dz");

        int[] tl = CitySurveyorModule.guiOffsetForSlot(0);
        assertEquals(-4, tl[0], "slot 0 dx");
        assertEquals(-2, tl[1], "slot 0 dz");
    }

    private static void testActionBarFormatting() {
        String ownBar = CitySurveyorModule.formatSurveyorActionBar(
                12, -4, CitySurveyorModule.ChunkRelation.OWN, "Ереван", "§6", CityDistrictModule.DISTRICT_MARKET, 24);
        assertTrue(ownBar.contains("[12, -4]"), "contains coords");
        assertTrue(ownBar.contains("Ереван"), "contains city name");
        assertTrue(ownBar.contains("Базар"), "contains district name");

        String buyBar = CitySurveyorModule.formatSurveyorActionBar(
                13, -4, CitySurveyorModule.ChunkRelation.BUYABLE, null, null, CityDistrictModule.DISTRICT_NONE, 32);
        assertTrue(buyBar.contains("32"), "buyable bar shows price");
        assertTrue(buyBar.contains("Купить"), "buyable bar hints buy action");

        String wildBar = CitySurveyorModule.formatSurveyorActionBar(
                50, 50, CitySurveyorModule.ChunkRelation.WILDERNESS, null, null, CityDistrictModule.DISTRICT_NONE, 0);
        assertTrue(wildBar.contains("Дикие земли"), "wilderness label");
    }

    private static void testPanClamping() {
        assertEquals(20, CitySurveyorModule.clampPan(50, 20), "clamps positive pan");
        assertEquals(-20, CitySurveyorModule.clampPan(-50, 20), "clamps negative pan");
        assertEquals(6, CitySurveyorModule.clampPan(6, 20), "keeps in-range pan");
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(msg + ": expected=" + expected + ", actual=" + actual);
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError("Assertion failed: " + msg);
        }
    }
}
