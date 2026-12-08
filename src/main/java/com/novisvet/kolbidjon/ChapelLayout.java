package com.novisvet.kolbidjon;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.novisvet.kolbidjon.CaravanseraiLayout.Cell;

final class ChapelLayout {
    static final int WIDTH_RADIUS = 6, DEPTH_RADIUS = 7, LOW = -2, HIGH = 12;
    static final Cell LEDGER = new Cell(-2, 0, -4);
    static final Cell ARCHIVE = new Cell(4, 0, -5);
    static final Cell PRIEST = new Cell(0, 0, -4);
    static final Cell WEST_BELL = new Cell(-4, 0, 0);
    static final Cell EAST_BELL = new Cell(4, 0, 0);
    static final Cell TOWER_BELL = new Cell(0, 0, 5);
    private static final List<String> ORDER = List.of("west", "tower", "east");

    static int advance(int step, String action) {
        if (step < 0 || step > ORDER.size() || !ORDER.contains(action)) return 0;
        if (step == ORDER.size()) return step;
        if (ORDER.get(step).equals(action)) return step + 1;
        return ORDER.getFirst().equals(action) ? 1 : 0;
    }

    private static String weatheredStone(int x, int y, int z) {
        if (y == 0 && (x + z) % 3 == 0) return "mossy_stone_bricks";
        if ((x * 3 + y * 5 + z * 7) % 11 == 0) return "cracked_stone_bricks";
        if (y == 1 && (x + z) % 5 == 0) return "mossy_stone_bricks";
        return "stone_bricks";
    }

    static Map<Cell, String> blocks() {
        var b = new LinkedHashMap<Cell, String>();
        // Foundation, floor inlay, and weathered side walls with tall stained-glass lancets.
        for (int x = -6; x <= 6; x++) {
            for (int z = -7; z <= 7; z++) {
                for (int y = LOW; y <= 9; y++) {
                    set(b, x, y, z, y < 0 ? "stone_bricks" : "air");
                }
                if (Math.abs(x) <= 1 && z >= -5 && z <= 7) {
                    set(b, x, -1, z, x == 0 ? "polished_andesite" : "chiseled_stone_bricks");
                } else if (Math.abs(x) == 6 || z == -7 || z == 7) {
                    set(b, x, -1, z, (x + z) % 2 == 0 ? "mossy_stone_bricks" : "stone_bricks");
                }

                if (Math.abs(x) == 6 && Math.abs(z) <= 5) {
                    for (int y = 0; y <= 4; y++) {
                        boolean window = (z == -3 || z == 0 || z == 3) && y >= 1 && y <= 3;
                        if (window) {
                            set(b, x, y, z, x < 0 ? "light_blue_stained_glass_pane" : "yellow_stained_glass_pane");
                        } else if ((z == -5 || z == -1 || z == 2 || z == 5) && y % 2 == 0) {
                            set(b, x, y, z, "chiseled_stone_bricks");
                        } else {
                            set(b, x, y, z, weatheredStone(x, y, z));
                        }
                    }
                }
            }
        }

        // Front and rear apse end walls with stained-glass rose window and gable lancet.
        for (int x = -6; x <= 6; x++) {
            for (int y = 0; y <= 5; y++) {
                boolean frontDoor = Math.abs(x) <= 1 && y < 3;
                if (!frontDoor) {
                    boolean frontWindow = x == 0 && (y == 4 || y == 5);
                    if (frontWindow) {
                        set(b, x, y, 4, "yellow_stained_glass_pane");
                    } else if (Math.abs(x) == 2 && y <= 3) {
                        set(b, x, y, 4, "chiseled_stone_bricks");
                    } else {
                        set(b, x, y, 4, weatheredStone(x, y, 4));
                    }
                }
                int roseDist = Math.abs(x) + Math.abs(y - 3);
                if (y >= 2 && y <= 4 && roseDist <= 2) {
                    String pane = (x == 0 && y == 3) ? "yellow_stained_glass_pane"
                            : (roseDist == 1 ? "light_blue_stained_glass_pane" : "purple_stained_glass_pane");
                    set(b, x, y, -6, pane);
                } else {
                    set(b, x, y, -6, weatheredStone(x, y, -6));
                }
            }
        }
        // Arched entrance header over front door.
        set(b, -1, 3, 4, "stone_brick_stairs[facing=west,half=top]");
        set(b, 1, 3, 4, "stone_brick_stairs[facing=east,half=top]");

        // Steep pitched deepslate tile roof with stone-brick gables and ridge trim.
        for (int z = -6; z <= 4; z++) {
            for (int x = -6; x <= 6; x++) {
                int y = 9 - (Math.abs(x) + 1) / 2;
                if (x == 0) {
                    set(b, x, y, z, "deepslate_tiles");
                    set(b, x, y + 1, z, "deepslate_tile_slab[type=bottom]");
                } else {
                    set(b, x, y, z, "deepslate_tiles");
                }
                if (Math.abs(x) == 6 || z == -6 || z == 4) {
                    for (int cap = 5; cap < y; cap++) {
                        set(b, x, cap, z, weatheredStone(x, cap, z));
                    }
                }
            }
        }

        // Oak pews, nave hanging lanterns, and belfry tower pillars.
        for (int side : new int[]{-1, 1}) {
            for (int z : new int[]{-2, 0, 2}) {
                set(b, side * 2, 0, z, "oak_stairs[facing=north]");
                set(b, side * 3, 0, z, "oak_stairs[facing=north]");
            }
            for (int z : new int[]{-4, -1, 2}) {
                set(b, side * 5, 4, z, "chiseled_stone_bricks");
                set(b, side * 5, 3, z, "lantern[hanging=true]");
            }
            for (int z : new int[]{5, 7}) {
                for (int y = 0; y <= 9; y++) {
                    String col = y % 4 == 0 ? "chiseled_stone_bricks"
                            : (y == 1 ? "mossy_stone_bricks" : "stone_bricks");
                    set(b, side * 2, y, z, col);
                }
            }
        }
        // Central nave chandeliers hanging from ridge beam.
        for (int z : new int[]{-2, 1}) {
            set(b, 0, 8, z, "iron_bars");
            set(b, 0, 7, z, "lantern[hanging=true]");
        }

        // Open belfry and spire canopy over the entrance.
        for (int x = -2; x <= 2; x++) {
            for (int z = 5; z <= 7; z++) {
                set(b, x, 6, z, Math.abs(x) == 2 ? "chiseled_stone_bricks" : "stone_bricks");
                set(b, x, 10, z, "deepslate_tiles");
            }
        }
        for (int x : new int[]{-2, 2}) {
            set(b, x, 7, 6, "stone_brick_wall");
            set(b, x, 11, 5, "lantern");
            set(b, x, 11, 7, "lantern");
        }
        for (int z = 5; z <= 7; z++) {
            set(b, 0, 11, z, "deepslate_tile_slab[type=bottom]");
            set(b, -1, 11, z, "deepslate_tile_stairs[facing=east]");
            set(b, 1, 11, z, "deepslate_tile_stairs[facing=west]");
        }
        set(b, 0, 9, 6, "bell[attachment=ceiling,facing=north,powered=false]");
        set(b, 0, 12, 6, "iron_bars");

        // Red carpet runner, candlelit altar, lectern, archive, and sacred bells.
        for (int z = -3; z <= 7; z++) set(b, 0, 0, z, "red_carpet");
        set(b, -1, 0, -5, "white_candle[lit=true,candles=3,waterlogged=false]");
        set(b, 1, 0, -5, "white_candle[lit=true,candles=3,waterlogged=false]");
        set(b, 0, 0, -5, "polished_andesite");
        set(b, 0, 1, -5, "white_banner[rotation=0]");
        for (int side : new int[]{-1, 1}) {
            set(b, side * 3, 0, -5, "stone_brick_wall");
            set(b, side * 3, 1, -5, "lantern");
        }
        set(b, LEDGER.x(), LEDGER.y(), LEDGER.z(), "lectern[facing=south]");
        set(b, ARCHIVE.x(), ARCHIVE.y(), ARCHIVE.z(), "barrel[facing=south,open=false]");
        set(b, 5, 0, -5, "chiseled_bookshelf[facing=south]");
        set(b, 5, 1, -5, "chiseled_bookshelf[facing=south]");
        set(b, -5, 0, -5, "chiseled_bookshelf[facing=south]");
        set(b, -5, 1, -5, "potted_azure_bluet");
        for (Cell bell : List.of(WEST_BELL, EAST_BELL, TOWER_BELL)) {
            set(b, bell.x(), bell.y(), bell.z(), "bell[attachment=floor,facing=north,powered=false]");
        }
        set(b, -4, -1, 0, "blue_glazed_terracotta[facing=south]");
        set(b, 4, -1, 0, "orange_glazed_terracotta[facing=south]");
        set(b, 0, -1, 5, "chiseled_stone_bricks");

        // Exterior blooming flower pots, moss beds, and azalea bushes around porch & apse.
        for (int side : new int[]{-1, 1}) {
            set(b, side * 3, -1, 5, "moss_block");
            set(b, side * 3, 0, 5, "flowering_azalea");
            set(b, side * 4, -1, 5, "moss_block");
            set(b, side * 4, 0, 5, "azalea");
            set(b, side * 4, 0, 6, "mossy_stone_brick_wall");
            set(b, side * 4, 1, 6, side < 0 ? "potted_azure_bluet" : "potted_poppy");
            set(b, side * 5, -1, 6, "moss_block");
            set(b, side * 5, 0, 6, "flowering_azalea");
            set(b, side * 3, 0, 7, "mossy_stone_brick_wall");
            set(b, side * 3, 1, 7, "lantern");
            // Rear apse garden accents.
            set(b, side * 4, -1, -7, "moss_block");
            set(b, side * 4, 0, -7, "flowering_azalea");
            set(b, side * 2, 0, -7, "mossy_stone_brick_wall");
            set(b, side * 2, 1, -7, "potted_dandelion");
        }
        return b;
    }

    private static void set(Map<Cell, String> b, int x, int y, int z, String material) {
        b.put(new Cell(x, y, z), material);
    }
}
