package com.novisvet.kolbidjon;

import java.util.LinkedHashMap;
import java.util.Map;
import com.novisvet.kolbidjon.CaravanseraiLayout.Cell;

final class ShrineLayout {
    static final int RADIUS = 5, LOW = -2, HIGH = 7;
    static final Cell TEACHER = new Cell(0, 0, 2);
    static final Cell LEDGER = new Cell(-3, 0, -2);
    static final Cell SEAL = new Cell(-3, 0, -4);
    static final Cell TAKE = new Cell(3, 0, -4);
    static final Cell MARKET_CHEST = new Cell(0, 0, -3);

    static Map<Cell, String> blocks() {
        var b = new LinkedHashMap<Cell, String>();
        // Base volume: polished blackstone foundation, red nether brick central axis, perimeter walls.
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                for (int y = LOW; y <= HIGH; y++) {
                    String base = y < 0
                            ? (x == 0 && y == -1 ? "red_nether_bricks" : "polished_blackstone_bricks")
                            : "air";
                    set(b, x, y, z, base);
                }
                if (Math.abs(x) == 5 || z == -5) {
                    set(b, x, 0, z, (x + z) % 3 == 0 ? "chiseled_polished_blackstone" : "blackstone");
                    set(b, x, 1, z, "cracked_polished_blackstone_bricks");
                    set(b, x, 2, z, "polished_blackstone_bricks");
                    if ((x + z) % 2 == 0) set(b, x, 3, z, "blackstone_wall");
                }
            }
        }

        // Rear sanctuary wall with broken purple stained-glass rose window.
        for (int x = -3; x <= 3; x++) {
            for (int y = 3; y <= 6; y++) {
                if (Math.abs(x) <= 1 && y >= 4 && y <= 5) {
                    set(b, x, y, -5, "purple_stained_glass");
                } else if (x + y != 5 && (y < 6 || Math.abs(x) < 2)) {
                    set(b, x, y, -5, "cracked_polished_blackstone_bricks");
                }
            }
        }

        // Layered curved pagoda-style roof overhangs over the northern sanctuary (y = 4..7).
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= -2; z++) {
                if (z == -5 || Math.abs(x) == 5 || z == -2) {
                    boolean corner = Math.abs(x) == 5 && (z == -5 || z == -2);
                    set(b, x, 4, z, corner ? "polished_blackstone_brick_slab[type=top]"
                            : (z == -2 ? "polished_blackstone_brick_stairs[facing=north]" : "polished_blackstone_bricks"));
                    if (corner) set(b, x, 5, z, "polished_blackstone_brick_slab[type=bottom]");
                }
            }
        }
        // Second curved pagoda tier and crown finial over the sanctuary.
        for (int x = -3; x <= 3; x++) {
            for (int z = -5; z <= -3; z++) {
                if (Math.abs(x) == 3 && (z == -5 || z == -3)) {
                    set(b, x, 6, z, "polished_blackstone_brick_slab[type=top]");
                    set(b, x, 7, z, "red_nether_brick_slab[type=bottom]");
                } else if (z == -3) {
                    set(b, x, 6, z, "polished_blackstone_brick_stairs[facing=north]");
                } else if (Math.abs(x) <= 2 && z == -4) {
                    set(b, x, 6, z, "polished_blackstone_bricks");
                }
            }
        }
        for (int x = -1; x <= 1; x++) set(b, x, 7, -4, "red_nether_brick_slab[type=bottom]");
        set(b, 0, 7, -4, "chiseled_polished_blackstone");

        // Side pagoda wing eaves along east & west walls (z = -1..3).
        for (int side : new int[]{-1, 1}) {
            for (int z = -1; z <= 3; z++) {
                set(b, side * 5, 4, z, "polished_blackstone_bricks");
                set(b, side * 4, 4, z, z == 3 ? "polished_blackstone_brick_slab[type=top]"
                        : "polished_blackstone_brick_stairs[facing=" + (side < 0 ? "west" : "east") + "]");
            }
            set(b, side * 5, 5, 3, "red_nether_brick_slab[type=bottom]");
            set(b, side * 4, 3, -1, "soul_lantern[hanging=true]");
            set(b, side * 4, 3, 2, "lantern[hanging=true]");
            set(b, side * 2, 5, -3, "soul_lantern[hanging=true]");
        }

        // Carved chiseled stone sanctuary pillars, torii-style pagoda entrance arch, and hanging lanterns.
        for (int side : new int[]{-1, 1}) {
            for (int y = 0; y <= 3; y++) {
                set(b, side * 2, y, 5, y % 2 == 0 ? "chiseled_polished_blackstone" : "polished_blackstone_bricks");
            }
            for (int y = 0; y <= 3; y++) {
                set(b, side * 4, y, -3, y == 0 || y == 3 ? "chiseled_polished_blackstone" : "blackstone");
            }
            for (int y = 0; y <= 3; y++) {
                set(b, side * 4, y, 1, y == 0 || y == 3 ? "chiseled_polished_blackstone" : "polished_blackstone_bricks");
            }
            set(b, side * 3, 0, -1, "red_candle[candles=2,lit=true,waterlogged=false]");
            set(b, side * 4, 0, 2, "crying_obsidian");
        }
        for (int x = -2; x <= 2; x++) set(b, x, 4, 5, "chiseled_polished_blackstone");
        for (int x = -1; x <= 1; x++) set(b, x, 5, 5, "red_nether_brick_slab[type=bottom]");
        set(b, -3, 4, 5, "polished_blackstone_brick_slab[type=top]");
        set(b, 3, 4, 5, "polished_blackstone_brick_slab[type=top]");
        set(b, -3, 5, 5, "polished_blackstone_brick_slab[type=bottom]");
        set(b, 3, 5, 5, "polished_blackstone_brick_slab[type=bottom]");
        set(b, -3, 3, 5, "soul_lantern[hanging=true]");
        set(b, 3, 3, 5, "soul_lantern[hanging=true]");

        // Tranquil zen garden alcoves: glowing water basins with lily pads, moss, and azalea/cherry boughs.
        for (int side : new int[]{-1, 1}) {
            set(b, side * 4, -2, 3, "sea_lantern");
            set(b, side * 4, -1, 3, "water");
            set(b, side * 4, 0, 3, "lily_pad");
            set(b, side * 4, -1, 4, "moss_block");
            set(b, side * 3, -1, 3, "moss_block");
            set(b, side * 3, -1, 4, "moss_block");
            set(b, side * 4, 0, 4, side < 0 ? "flowering_azalea" : "azalea");
            set(b, side * 5, 2, 3, "cherry_leaves[persistent=true]");
            set(b, side * 5, 3, 3, "flowering_azalea_leaves[persistent=true]");
            set(b, side * 5, 2, 4, "flowering_azalea_leaves[persistent=true]");
            set(b, side * 5, 3, 4, "cherry_leaves[persistent=true]");
            set(b, side * 4, 3, 4, "cherry_leaves[persistent=true]");
        }

        // Central ritual altar: chiseled blackstone pedestal with smoky soul campfire beneath stone incense slab.
        set(b, 0, 0, 0, "chiseled_polished_blackstone");
        set(b, 0, 1, 0, "soul_campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]");
        set(b, 0, 2, 0, "polished_blackstone_slab[type=top]");
        set(b, 0, 3, 0, "soul_lantern");

        // Preserved interactive markers and reliquaries.
        set(b, LEDGER.x(), LEDGER.y(), LEDGER.z(), "lectern[facing=south]");
        set(b, SEAL.x(), SEAL.y(), SEAL.z(), "barrel[facing=south,open=false]");
        set(b, TAKE.x(), TAKE.y(), TAKE.z(), "barrel[facing=south,open=false]");
        set(b, MARKET_CHEST.x(), MARKET_CHEST.y(), MARKET_CHEST.z(), "chest[facing=south,type=single,waterlogged=false]");
        set(b, -3, -1, -4, "chiseled_polished_blackstone");
        set(b, 3, -1, -4, "crying_obsidian");

        // Short-cut masonry: the survey line leaves the gate, bends around the
        // old ritual stone, then stops at a bricked-up northern exit.
        for (int z = 5; z >= -4; z--) {
            if (z == 4 || z == 1 || z == -1) continue; // Missing stones separate the fragments.
            set(b, 1, -1, z, z == 2 || z == -3 ? "cracked_polished_blackstone_bricks" : "smooth_basalt");
        }
        set(b, 2, -1, -4, "smooth_basalt");
        set(b, 2, -1, -5, "cracked_polished_blackstone_bricks");
        set(b, 2, 0, -5, "chiseled_polished_blackstone");
        set(b, 2, 1, -5, "cracked_polished_blackstone_bricks");

        // Survey posts stand outside the three-wide entry, not on it.
        for (int side : new int[]{-1, 1}) {
            set(b, side * 3, 0, 5, "blackstone_wall");
            set(b, side * 3, -1, 5, "smooth_basalt");
        }
        return b;
    }

    private static void set(Map<Cell, String> b, int x, int y, int z, String material) {
        b.put(new Cell(x, y, z), material);
    }
}
