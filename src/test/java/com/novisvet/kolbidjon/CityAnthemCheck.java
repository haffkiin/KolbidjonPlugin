package com.novisvet.kolbidjon;

import org.bukkit.Material;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CityAnthemCheck {

    public static void main(String[] args) {
        testCatalogOf12Anthems();
        testAliasResolution();
        testVanillaDiscAndButtonChecks();
        testBlockKeyRoundTrip();
        testCooldownsProgressAndFormatting();
        System.out.println("CityAnthemCheck PASSED!");
    }

    private static void testCatalogOf12Anthems() {
        List<CityAnthemModule.AnthemTrack> tracks = CityAnthemModule.allAnthems();
        assertEquals(12, tracks.size(), "Must have 12 built-in city anthems");

        String[] required = {
                "superearth", "russia", "ukraine", "arab", "jewish",
                "ussr", "imperial", "skyrim", "pirates", "marseillaise", "rome", "newyear"
        };
        Set<Integer> usedSlots = new HashSet<>();
        Set<String> usedSoundKeys = new HashSet<>();
        for (String id : required) {
            CityAnthemModule.AnthemTrack t = CityAnthemModule.byId(id);
            assertTrue(t != null, "Missing anthem id: " + id);
            assertEquals("kolbidjon:anthem." + id, t.soundKey(), "Sound key format for " + id);
            assertTrue(t.title() != null && !t.title().isBlank(), "Title blank for " + id);
            assertTrue(t.subtitle() != null && !t.subtitle().isBlank(), "Subtitle blank for " + id);
            assertTrue(t.durationSeconds() >= 30 && t.durationSeconds() <= 420,
                    "Duration out of bounds for " + id + ": " + t.durationSeconds());
            assertTrue(CityAnthemModule.isVanillaMusicDisc(t.icon()), "Icon must be a music disc for " + id);
            assertTrue(t.guiSlot() >= 9 && t.guiSlot() < 45, "GUI slot valid for " + id);
            assertTrue(usedSlots.add(t.guiSlot()), "Duplicate GUI slot for " + id);
            assertTrue(usedSoundKeys.add(t.soundKey()), "Duplicate soundKey for " + id);
        }
    }

    private static void testAliasResolution() {
        assertEquals("superearth", idOf(CityAnthemModule.resolveAnthem("superearth")), "superearth");
        assertEquals("superearth", idOf(CityAnthemModule.resolveAnthem("супер-земля")), "супер-земля");
        assertEquals("superearth", idOf(CityAnthemModule.resolveAnthem("helldivers")), "helldivers");
        assertEquals("russia", idOf(CityAnthemModule.resolveAnthem("россия")), "россия");
        assertEquals("russia", idOf(CityAnthemModule.resolveAnthem("рф")), "рф");
        assertEquals("ukraine", idOf(CityAnthemModule.resolveAnthem("украина")), "украина");
        assertEquals("arab", idOf(CityAnthemModule.resolveAnthem("восток")), "восток");
        assertEquals("arab", idOf(CityAnthemModule.resolveAnthem("арабский")), "арабский");
        assertEquals("jewish", idOf(CityAnthemModule.resolveAnthem("хава")), "хава");
        assertEquals("jewish", idOf(CityAnthemModule.resolveAnthem("еврейский")), "еврейский");
        assertEquals("ussr", idOf(CityAnthemModule.resolveAnthem("ссср")), "ссср");
        assertEquals("imperial", idOf(CityAnthemModule.resolveAnthem("имперский")), "имперский");
        assertEquals("skyrim", idOf(CityAnthemModule.resolveAnthem("скайрим")), "скайрим");
        assertEquals("pirates", idOf(CityAnthemModule.resolveAnthem("пираты")), "пираты");
        assertEquals("marseillaise", idOf(CityAnthemModule.resolveAnthem("марсельеза")), "марсельеза");
        assertEquals("rome", idOf(CityAnthemModule.resolveAnthem("рим")), "рим");
        assertEquals("newyear", idOf(CityAnthemModule.resolveAnthem("новый год")), "новый год");
        assertTrue(CityAnthemModule.resolveAnthem("несуществующий_трек") == null, "unknown -> null");
        assertTrue(CityAnthemModule.resolveAnthem("") == null, "empty -> null");
        assertTrue(CityAnthemModule.resolveAnthem(null) == null, "null -> null");
    }

    private static void testVanillaDiscAndButtonChecks() {
        assertTrue(CityAnthemModule.isVanillaMusicDisc(Material.MUSIC_DISC_13), "MUSIC_DISC_13");
        assertTrue(CityAnthemModule.isVanillaMusicDisc(Material.MUSIC_DISC_CAT), "MUSIC_DISC_CAT");
        assertTrue(CityAnthemModule.isVanillaMusicDisc(Material.MUSIC_DISC_PIGSTEP), "MUSIC_DISC_PIGSTEP");
        assertTrue(CityAnthemModule.isVanillaMusicDisc(Material.MUSIC_DISC_OTHERSIDE), "MUSIC_DISC_OTHERSIDE");
        assertTrue(CityAnthemModule.isVanillaMusicDisc(Material.MUSIC_DISC_5), "MUSIC_DISC_5");
        assertTrue(!CityAnthemModule.isVanillaMusicDisc(Material.DIAMOND), "DIAMOND not disc");
        assertTrue(!CityAnthemModule.isVanillaMusicDisc(Material.JUKEBOX), "JUKEBOX not disc");
        assertTrue(!CityAnthemModule.isVanillaMusicDisc(null), "null not disc");

        assertTrue(CityAnthemModule.isAnthemButtonMaterial(Material.STONE_BUTTON), "STONE_BUTTON");
        assertTrue(CityAnthemModule.isAnthemButtonMaterial(Material.OAK_BUTTON), "OAK_BUTTON");
        assertTrue(CityAnthemModule.isAnthemButtonMaterial(Material.POLISHED_BLACKSTONE_BUTTON), "BLACKSTONE_BUTTON");
        assertTrue(!CityAnthemModule.isAnthemButtonMaterial(Material.LEVER), "LEVER not button");
        assertTrue(!CityAnthemModule.isAnthemButtonMaterial(Material.STONE), "STONE not button");
        assertTrue(!CityAnthemModule.isAnthemButtonMaterial(null), "null not button");
    }

    private static void testBlockKeyRoundTrip() {
        String key = CityAnthemModule.encodeBlockKey("world", 120, 64, -305);
        assertEquals("world:120:64:-305", key, "encodeBlockKey");
        CityAnthemModule.BlockPos pos = CityAnthemModule.decodeBlockKey(key);
        assertTrue(pos != null, "decodeBlockKey non-null");
        assertEquals("world", pos.world(), "world");
        assertEquals(120, pos.x(), "x");
        assertEquals(64, pos.y(), "y");
        assertEquals(-305, pos.z(), "z");
        assertTrue(CityAnthemModule.decodeBlockKey("bad_key") == null, "bad key -> null");
        assertTrue(CityAnthemModule.decodeBlockKey("world:a:b:c") == null, "non-int -> null");
        assertTrue(CityAnthemModule.decodeBlockKey(null) == null, "null -> null");
    }

    private static void testCooldownsProgressAndFormatting() {
        assertEquals(1.0, CityAnthemModule.computeBossBarProgress(0, 120), "progress start");
        assertEquals(0.5, CityAnthemModule.computeBossBarProgress(60, 120), "progress half");
        assertEquals(0.0, CityAnthemModule.computeBossBarProgress(130, 120), "progress clamped 0");
        assertEquals(0.0, CityAnthemModule.computeBossBarProgress(10, 0), "zero duration safe");

        long now = 1_000_000L;
        assertTrue(CityAnthemModule.isBuffOnCooldown(now - 299_999L, now), "buff on cooldown at 299.999s");
        assertTrue(!CityAnthemModule.isBuffOnCooldown(now - 300_000L, now), "buff ready at 300s");
        assertTrue(!CityAnthemModule.isBuffOnCooldown(0L, now), "buff ready initially");

        assertTrue(CityAnthemModule.isPlayOnCooldown(now - 14_999L, now), "play on cooldown at 14.999s");
        assertTrue(!CityAnthemModule.isPlayOnCooldown(now - 15_000L, now), "play ready at 15s");

        assertEquals("2:05", CityAnthemModule.formatDuration(125), "format 125s");
        assertEquals("1:00", CityAnthemModule.formatDuration(60), "format 60s");
        assertEquals("0:05", CityAnthemModule.formatDuration(5), "format 5s");

        assertTrue(CityAnthemModule.shouldEjectJukeboxOnInteract(false, true), "normal right click ejects even with block");
        assertTrue(CityAnthemModule.shouldEjectJukeboxOnInteract(true, false), "sneak click with non-block ejects");
        assertTrue(!CityAnthemModule.shouldEjectJukeboxOnInteract(true, true), "sneak click with block places block, does not eject");
    }

    private static String idOf(CityAnthemModule.AnthemTrack t) {
        return t == null ? null : t.id();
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
