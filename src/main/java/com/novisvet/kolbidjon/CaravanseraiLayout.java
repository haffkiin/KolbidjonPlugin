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
        // Foundation, mosaic courtyard floor, perimeter walls, and crenellated parapets.
        for (int x = -7; x <= 7; x++) {
            for (int z = -7; z <= 7; z++) {
                set(b, x, -2, z, "sandstone");
                String floor = "smooth_sandstone";
                if (Math.abs(x) <= 1 && z >= -4 && z <= 7) {
                    floor = (x == 0 && (z % 2 == 0)) ? "chiseled_sandstone" : "cut_sandstone";
                } else if ((Math.abs(x) + Math.abs(z - 1)) == 3) {
                    floor = "orange_terracotta";
                } else if ((x + z) % 4 == 0) {
                    floor = "cut_sandstone";
                }
                set(b, x, -1, z, floor);
                for (int y = 0; y <= HIGH; y++) set(b, x, y, z, "air");

                boolean onWall = Math.abs(x) == 7 || Math.abs(z) == 7;
                if (onWall) {
                    if (z == 7 && Math.abs(x) <= 1) continue;
                    set(b, x, 0, z, (x + z) % 3 == 0 ? "chiseled_sandstone" : "sandstone");
                    set(b, x, 1, z, "cut_sandstone");
                    set(b, x, 2, z, "smooth_sandstone");
                    set(b, x, 3, z, (x + z) % 2 == 0 ? "orange_terracotta" : "cut_sandstone");
                    // Rooftop crenellations and parapets.
                    if ((x + z) % 2 == 0) {
                        set(b, x, 4, z, "smooth_sandstone_slab[type=bottom]");
                    } else if (Math.abs(x) == 7 && Math.abs(z) <= 5 || Math.abs(z) == 7 && Math.abs(x) <= 5) {
                        set(b, x, 4, z, "sandstone_wall");
                    }
                }
            }
        }

        // Corner watch-turrets with warm front lanterns and blue rear watch-lanterns.
        for (int cx : new int[]{-7, 7}) {
            for (int cz : new int[]{-7, 7}) {
                set(b, cx, 0, cz, "chiseled_sandstone");
                set(b, cx, 1, cz, "cut_sandstone");
                set(b, cx, 2, cz, "chiseled_sandstone");
                set(b, cx, 3, cz, "orange_terracotta");
                set(b, cx, 4, cz, "chiseled_sandstone");
                set(b, cx, 5, cz, "sandstone_wall");
                set(b, cx, 6, cz, cz > 0 ? "lantern" : "soul_lantern");
            }
        }

        // Tall ornate arched southern gateway with terracotta frieze and hanging lanterns.
        for (int x : new int[]{-2, 2}) {
            for (int y = 0; y <= 5; y++) {
                String mat = (y == 3 || y == 5) ? "orange_terracotta"
                        : (y % 2 == 0 ? "chiseled_sandstone" : "cut_sandstone");
                set(b, x, y, 7, mat);
            }
            set(b, x, 6, 7, "lantern");
            set(b, x, 3, 6, "cut_sandstone");
            set(b, x, 2, 6, "lantern[hanging=true]");
        }
        set(b, -1, 3, 7, "smooth_sandstone_stairs[facing=west,half=top]");
        set(b, 1, 3, 7, "smooth_sandstone_stairs[facing=east,half=top]");
        set(b, -1, 4, 7, "cut_sandstone");
        set(b, 0, 4, 7, "chiseled_sandstone");
        set(b, 1, 4, 7, "cut_sandstone");
        set(b, -1, 5, 7, "smooth_sandstone_slab[type=bottom]");
        set(b, 0, 5, 7, "orange_terracotta");
        set(b, 1, 5, 7, "smooth_sandstone_slab[type=bottom]");
        set(b, 0, 6, 7, "lantern");

        // Central glowing courtyard fountain/well (water enclosed by cut sandstone rim).
        set(b, 0, -1, 1, "sea_lantern");
        set(b, 0, 0, 1, "water");
        for (int x : new int[]{-1, 1}) {
            set(b, x, 0, 1, "cut_sandstone");
            for (int z : new int[]{0, 2}) {
                set(b, x, 0, z, "chiseled_sandstone");
                set(b, x, 1, z, "sandstone_wall");
            }
        }
        set(b, 0, 0, 0, "cut_sandstone");
        set(b, 0, 0, 2, "cut_sandstone");
        set(b, -1, 2, 0, "lantern");
        set(b, 1, 2, 2, "lantern");

        // Two shaded market arcades with colorful wool awnings and hanging lanterns.
        for (int side : new int[]{-1, 1}) {
            for (int z : new int[]{-5, -1, 3, 6}) {
                set(b, side * 4, 0, z, "chiseled_sandstone");
                set(b, side * 4, 1, z, "cut_sandstone");
                set(b, side * 4, 2, z, "chiseled_sandstone");
                set(b, side * 5, 2, z, "lantern[hanging=true]");
            }
            for (int z = -5; z <= 6; z++) {
                String stripe = side < 0
                        ? (z % 2 == 0 ? "red_wool" : "yellow_wool")
                        : (z % 2 == 0 ? "cyan_wool" : "yellow_wool");
                for (int x = 4; x <= 6; x++) {
                    set(b, side * x, 3, z, stripe);
                }
            }
        }

        // Merchant pavilion canopy at north end with vibrant red/yellow/cyan wool stripes.
        for (int x = -2; x <= 2; x++) {
            String wool = x == 0 ? "red_wool" : (Math.abs(x) == 1 ? "yellow_wool" : "cyan_wool");
            set(b, x, 3, -5, wool);
            set(b, x, 3, -6, wool);
            if (Math.abs(x) <= 1) set(b, x, 4, -6, "red_wool");
            if (Math.abs(x) == 2) {
                for (int y = 0; y <= 2; y++) set(b, x, y, -5, "stripped_dark_oak_log");
            }
        }
        set(b, -1, 2, -5, "lantern[hanging=true]");
        set(b, 1, 2, -5, "lantern[hanging=true]");
        set(b, 0, 0, -6, "chiseled_bookshelf[facing=south]");
        set(b, -1, 0, -6, "barrel");
        set(b, 1, 0, -6, "barrel");
        set(b, -1, 1, -6, "potted_dead_bush");
        set(b, 1, 1, -6, "lantern");

        // West market stalls, spice crates, cozy campfire rest corner, and hay bales.
        for (int x : new int[]{-6, -5, 5, 6}) {
            set(b, x, 0, -4, "barrel");
        }
        set(b, -6, 0, -2, "smooth_sandstone_slab[type=top]");
        set(b, -5, 0, -2, "potted_dead_bush");
        set(b, -6, 1, -2, "flower_pot");
        // Cozy campfire rest corner on west side.
        set(b, -6, -1, 1, "bricks");
        set(b, -6, 0, 1, "campfire[lit=true,signal_fire=false,waterlogged=false]");
        set(b, -5, 0, 0, "oak_stairs[facing=south]");
        set(b, -5, 0, 2, "oak_stairs[facing=north]");
        // Stacked hay bales & hitching post in southwest corner.
        set(b, -6, 0, 4, "hay_block");
        set(b, -6, 1, 4, "hay_block");
        set(b, -6, 0, 5, "hay_block");
        set(b, -5, 0, 5, "hay_block");
        set(b, -6, 0, 6, "barrel");
        set(b, -4, 0, 5, "oak_fence");
        set(b, -4, 1, 5, "lantern");

        // East market counter & carpeted prayer/rest alcove (keeps (4,0,2), (5,0,2), (5,0,3) open for cellar).
        set(b, 6, 0, 1, "smooth_sandstone_slab[type=top]");
        set(b, 6, 0, 2, "chiseled_bookshelf[facing=west]");
        set(b, 6, 1, 2, "soul_lantern");
        set(b, 6, 0, 5, "chiseled_bookshelf[facing=west]");
        set(b, 6, 1, 5, "potted_azalea_bush");
        set(b, 5, 0, 5, "cyan_carpet");
        set(b, 5, 0, 6, "blue_carpet");
        set(b, 6, 0, 6, "yellow_carpet");
        set(b, 5, 0, 4, "yellow_carpet");
        set(b, 6, 0, 4, "blue_carpet");

        // Preserved interactive markers, merchant carpets, and crafting bench.
        set(b, 3, 0, -5, "crafting_table");
        set(b, LEDGER.x(), LEDGER.y(), LEDGER.z(), "lectern[facing=south]");
        set(b, WELL.x(), WELL.y(), WELL.z(), "barrel");
        set(b, -5, 1, -4, "flower_pot");
        set(b, 5, 1, -4, "lantern");
        set(b, -4, 0, -4, "orange_carpet");
        set(b, 4, 0, -4, "yellow_carpet");
        set(b, 0, 0, 4, "blue_carpet");
        set(b, -1, 0, -4, "orange_carpet");
        set(b, 1, 0, -4, "yellow_carpet");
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
