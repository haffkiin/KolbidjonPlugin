package com.novisvet.kolbidjon;

import java.util.LinkedHashMap;
import java.util.Map;

/** An original single-chunk caravanserai. Coordinates are relative to the courtyard. */
final class CaravanseraiLayout {
    static final int RADIUS = 7;
    static final int LOW = -5;
    static final int HIGH = 6;
    static final Cell MERCHANT = new Cell(0, 0, -4);
    static final Cell LEDGER = new Cell(-3, 0, -5);
    static final Cell WELL = new Cell(0, 0, 3);
    static final Cell SPICE = new Cell(-5, 0, -4);
    static final Cell LAMP = new Cell(5, 0, -4);
    static final Cell ARCHIVE = new Cell(4, -4, -3);

    record Cell(int x, int y, int z) {}

    static Map<Cell, String> blocks() {
        var b = new LinkedHashMap<Cell, String>();
        for (int x = -7; x <= 7; x++) {
            for (int z = -7; z <= 7; z++) {
                set(b, x, -2, z, "sandstone");
                set(b, x, -1, z, (x + z) % 4 == 0 ? "cut_sandstone" : "smooth_sandstone");
                for (int y = 0; y <= HIGH; y++) set(b, x, y, z, "air");
                if (Math.abs(x) == 7 || Math.abs(z) == 7) {
                    if (z == 7 && Math.abs(x) <= 1) continue;
                    for (int y = 0; y < 3; y++) set(b, x, y, z, y == 1 ? "cut_sandstone" : "sandstone");
                    if ((x + z) % 2 == 0) set(b, x, 3, z, "smooth_sandstone_slab[type=bottom]");
                }
            }
        }
        // Tall recessed entrance, terracotta band and lanterns.
        for (int x : new int[]{-2, 2}) {
            for (int y = 0; y <= 4; y++) set(b, x, y, 7, y == 3 ? "orange_terracotta" : "chiseled_sandstone");
            set(b, x, 5, 7, "smooth_sandstone_slab[type=bottom]");
            set(b, x, 2, 6, "lantern[hanging=true]");
            set(b, x, 3, 6, "cut_sandstone");
        }
        for (int x = -1; x <= 1; x++) set(b, x, 4, 7, "cut_sandstone");
        set(b, 0, 5, 7, "orange_terracotta");

        // Two shaded arcades looking into an open courtyard.
        for (int side : new int[]{-1, 1}) {
            for (int z : new int[]{-5, -1, 3, 6}) {
                for (int y = 0; y <= 2; y++) set(b, side * 4, y, z, "cut_sandstone");
                set(b, side * 5, 2, z, "lantern[hanging=true]");
            }
            for (int z = -5; z <= 6; z++) {
                for (int x = 4; x <= 6; x++) {
                    set(b, side * x, 3, z, z % 2 == 0 ? "green_wool" : "yellow_wool");
                }
            }
        }

        // Colour and useful details without cluttering the main route to the merchant.
        for (int x : new int[]{-6, -5, 5, 6}) {
            set(b, x, 0, -4, "barrel");
            set(b, x, 0, 1, "smooth_sandstone_slab[type=top]");
        }
        set(b, -6, 0, -2, "flower_pot");
        set(b, -5, 0, -2, "potted_dead_bush");
        set(b, -6, 0, 4, "hay_block");
        set(b, 6, 0, 5, "chiseled_bookshelf[facing=west]");
        set(b, 6, 0, 2, "chiseled_bookshelf[facing=west]");
        for (int x : new int[]{-1, 1}) for (int z : new int[]{0, 2}) set(b, x, 0, z, "cut_sandstone");
        set(b, 0, 0, 1, "cauldron");
        set(b, 3, 0, -5, "crafting_table");
        set(b, LEDGER.x(), LEDGER.y(), LEDGER.z(), "lectern[facing=south]");
        set(b, WELL.x(), WELL.y(), WELL.z(), "barrel");
        set(b, -5, 1, -4, "flower_pot");
        set(b, 5, 1, -4, "lantern");
        set(b, -4, 0, -4, "orange_carpet");
        set(b, 4, 0, -4, "yellow_carpet");
        set(b, 0, 0, 4, "blue_carpet");
        for (int x = -2; x <= 2; x++) {
            set(b, x, 3, -5, x % 2 == 0 ? "green_wool" : "yellow_wool");
            if (Math.abs(x) == 2) for (int y = 0; y <= 2; y++) set(b, x, y, -5, "stripped_dark_oak_log");
        }
        set(b, MERCHANT.x(), MERCHANT.y(), MERCHANT.z(), "red_carpet");

        // Cellar and ladder concealed behind the east arcade.
        for (int x = 3; x <= 6; x++) {
            for (int z = -4; z <= 3; z++) {
                set(b, x, -5, z, "cut_sandstone");
                for (int y = -4; y <= -2; y++) {
                    set(b, x, y, z, x == 3 || x == 6 || z == -4 ? "sandstone" : "air");
                }
            }
        }
        for (int y = -4; y <= -1; y++) {
            set(b, 6, y, 3, "sandstone");
            set(b, 5, y, 3, "ladder[facing=west]");
        }
        set(b, 4, -3, -1, "lantern[hanging=true]");
        set(b, 4, -2, -1, "cut_sandstone");
        set(b, ARCHIVE.x(), ARCHIVE.y(), ARCHIVE.z(), "barrel");
        return b;
    }

    private static void set(Map<Cell, String> b, int x, int y, int z, String block) {
        b.put(new Cell(x, y, z), block);
    }
}

