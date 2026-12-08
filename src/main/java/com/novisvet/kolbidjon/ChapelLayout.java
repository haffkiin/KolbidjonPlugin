package com.novisvet.kolbidjon;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.novisvet.kolbidjon.CaravanseraiLayout.Cell;

final class ChapelLayout {
    static final int WIDTH_RADIUS = 6, DEPTH_RADIUS = 8, LOW = -2, HIGH = 15;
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

    private static String calciteWall(int x, int y, int z) {
        if (y == 0) return (x + z) % 3 == 0 ? "chiseled_stone_bricks" : "stone_bricks";
        if (y == 5) return "smooth_quartz";
        if ((x * 3 + y * 5 + z * 7) % 9 == 0) return "polished_diorite";
        return "calcite";
    }

    static Map<Cell, String> blocks() {
        var b = new LinkedHashMap<Cell, String>();
        // Foundation, checkered calcite/diorite cathedral floor, and luminous calcite side walls.
        for (int x = -WIDTH_RADIUS; x <= WIDTH_RADIUS; x++) {
            for (int z = -DEPTH_RADIUS; z <= DEPTH_RADIUS; z++) {
                for (int y = LOW; y <= HIGH; y++) {
                    set(b, x, y, z, y < 0 ? "stone_bricks" : "air");
                }
                if (Math.abs(x) <= 1 && z >= -6 && z <= 8) {
                    set(b, x, -1, z, x == 0 ? "polished_diorite" : "chiseled_stone_bricks");
                } else if (Math.abs(x) <= 5 && z >= -6 && z <= 4) {
                    set(b, x, -1, z, (x + z) % 2 == 0 ? "polished_diorite" : "calcite");
                } else if (Math.abs(x) == 6 || z == -8 || z == 8) {
                    set(b, x, -1, z, (x + z) % 2 == 0 ? "stone_bricks" : "polished_diorite");
                }

                // Side walls (x = +-6, z = -7..4) with properly connected stained-glass lancets & quartz pilasters.
                if (Math.abs(x) == 6 && z >= -7 && z <= 4) {
                    for (int y = 0; y <= 5; y++) {
                        boolean window = (z == -5 || z == -2 || z == 1) && y >= 1 && y <= 4;
                        boolean pilaster = (z == -7 || z == -4 || z == -1 || z == 2 || z == 4);
                        if (window) {
                            String pane = (y == 4) ? "white_stained_glass_pane[north=true,south=true]"
                                    : (x < 0 ? "light_blue_stained_glass_pane[north=true,south=true]"
                                            : "yellow_stained_glass_pane[north=true,south=true]");
                            set(b, x, y, z, pane);
                        } else if (pilaster && y >= 1 && y <= 4) {
                            set(b, x, y, z, "quartz_pillar");
                        } else {
                            set(b, x, y, z, calciteWall(x, y, z));
                        }
                    }
                }
            }
        }

        // Solid triangular front (z = 4) and rear (z = -7) calcite gables up to the flush pitched roof.
        for (int x = -6; x <= 6; x++) {
            int roofY = 12 - Math.abs(x);
            for (int y = 0; y < roofY; y++) {
                // Front wall at z = 4 (leave doorway x = -1..1, y = 0..2 open).
                boolean frontDoor = Math.abs(x) <= 1 && y < 3;
                if (!frontDoor) {
                    if (x == 0 && (y == 4 || y == 5)) {
                        set(b, x, y, 4, (y == 5 ? "white_stained_glass_pane" : "yellow_stained_glass_pane")
                                + "[east=true,west=true]");
                    } else if (Math.abs(x) == 2 && y >= 1 && y <= 4) {
                        set(b, x, y, 4, "quartz_pillar");
                    } else if (y <= 5) {
                        set(b, x, y, 4, calciteWall(x, y, 4));
                    } else {
                        set(b, x, y, 4, "calcite");
                    }
                }
                // Rear apse wall at z = -7 with connected stained-glass rose window centered at (0, 4, -7).
                int roseDist = Math.abs(x) + Math.abs(y - 4);
                if (y >= 2 && y <= 6 && roseDist <= 2) {
                    String color = (x == 0 && y == 4) ? "yellow_stained_glass_pane"
                            : (roseDist == 1 ? "light_blue_stained_glass_pane" : "white_stained_glass_pane");
                    set(b, x, y, -7, color + "[east=true,west=true]");
                } else if (Math.abs(x) == 3 && y >= 1 && y <= 4) {
                    set(b, x, y, -7, "quartz_pillar");
                } else if (y <= 5) {
                    set(b, x, y, -7, calciteWall(x, y, -7));
                } else {
                    set(b, x, y, -7, "calcite");
                }
            }
        }
        // Arched entrance header at z = 4.
        set(b, -1, 3, 4, "smooth_quartz_stairs[facing=west,half=top]");
        set(b, 1, 3, 4, "smooth_quartz_stairs[facing=east,half=top]");

        // Flush pitched deepslate-tile roof sitting directly on y = 5 walls with 1-block overhang at z = -8 and z = 5.
        for (int z = -8; z <= 5; z++) {
            for (int x = -6; x <= 6; x++) {
                int y = 12 - Math.abs(x);
                // Keep bell tower bay (x = -2..2, z = 5) cleanly integrated with the tower walls.
                if (z == 5 && Math.abs(x) <= 2) continue;
                if (x == 0) {
                    set(b, x, y - 1, z, "deepslate_tiles");
                    set(b, x, y, z, "deepslate_tile_slab[type=bottom]");
                } else {
                    String facing = x < 0 ? "east" : "west";
                    set(b, x, y, z, "deepslate_tile_stairs[facing=" + facing + "]");
                    // Solid backing beneath interior roof slopes prevents any diagonal light leaks.
                    if (z >= -7 && z <= 4 && Math.abs(x) <= 5) {
                        set(b, x, y - 1, z, "deepslate_tiles");
                    }
                }
            }
        }

        // Oak pews facing NORTH toward the altar (backrest on south = facing=south), wall lantern brackets, and tower pillars.
        for (int side : new int[]{-1, 1}) {
            for (int z : new int[]{-2, 0, 2}) {
                set(b, side * 2, 0, z, "oak_stairs[facing=south]");
                set(b, side * 3, 0, z, "oak_stairs[facing=south]");
            }
            for (int z : new int[]{-5, -2, 1}) {
                String attach = side < 0 ? "west=true" : "east=true";
                set(b, side * 5, 4, z, "oak_fence[" + attach + "]");
                set(b, side * 5, 3, z, "lantern[hanging=true]");
            }
            // Bell tower corner pillars at z = 5 and z = 7.
            for (int z : new int[]{5, 7}) {
                for (int y = 0; y <= 10; y++) {
                    String col = (y == 0 || y == 6 || y == 10) ? "chiseled_stone_bricks"
                            : (y % 2 == 1 ? "quartz_pillar" : "calcite");
                    set(b, side * 2, y, z, col);
                }
            }
            // Arched entrance portico columns at z = 8.
            set(b, side * 2, 0, 8, "chiseled_stone_bricks");
            set(b, side * 2, 1, 8, "quartz_pillar");
            set(b, side * 2, 2, 8, "quartz_pillar");
            set(b, side * 2, 3, 8, "calcite");
            set(b, side * 2, 4, 8, "smooth_quartz");
            set(b, side * 2, 5, 8, "lantern");
            set(b, side, 3, 8, "smooth_quartz_stairs[facing=" + (side < 0 ? "west" : "east") + ",half=top]");
        }
        for (int x = -1; x <= 1; x++) {
            set(b, x, 4, 8, x == 0 ? "gold_block" : "calcite");
            set(b, x, 5, 8, "deepslate_tile_slab[type=bottom]");
        }

        // Hanging nave chandeliers suspended cleanly from the vaulted ridge (y = 11).
        for (int z : new int[]{-3, 0, 3}) {
            set(b, 0, 10, z, "iron_bars");
            set(b, 0, 9, z, "iron_bars");
            set(b, 0, 8, z, "iron_bars");
            set(b, 0, 7, z, "lantern[hanging=true]");
        }

        // Open belfry (z = 5..7) with real hanging bell (0,9,6) supported by deepslate_tiles (0,10,6) & connected spire.
        for (int x = -2; x <= 2; x++) {
            for (int z = 5; z <= 7; z++) {
                set(b, x, 6, z, Math.abs(x) == 2 ? "chiseled_stone_bricks" : "smooth_quartz");
                set(b, x, 10, z, "deepslate_tiles");
            }
        }
        for (int x : new int[]{-2, 2}) {
            set(b, x, 7, 6, "stone_brick_wall");
            set(b, x, 11, 5, "lantern");
            set(b, x, 11, 7, "lantern");
        }
        for (int z = 5; z <= 7; z++) {
            set(b, -1, 11, z, "deepslate_tile_stairs[facing=east]");
            set(b, 0, 11, z, "deepslate_tiles");
            set(b, 1, 11, z, "deepslate_tile_stairs[facing=west]");
        }
        set(b, 0, 9, 6, "bell[attachment=ceiling,facing=north,powered=false]");
        set(b, 0, 12, 6, "gold_block");
        set(b, 0, 13, 6, "deepslate_tile_wall");
        set(b, 0, 14, 6, "gold_block");
        set(b, 0, 15, 6, "lightning_rod[facing=up]");

        // Uninterrupted crimson & gold carpet runner from entrance portico to the elevated altar.
        for (int z = -3; z <= 8; z++) set(b, 0, 0, z, "red_carpet");
        set(b, -1, 0, -3, "yellow_carpet");
        set(b, 1, 0, -3, "yellow_carpet");

        // Elevated calcite-and-gold apse altar at z = -6..-5.
        for (int x = -1; x <= 1; x++) {
            set(b, x, 0, -6, x == 0 ? "gold_block" : "calcite");
        }
        set(b, -1, 1, -6, "white_candle[lit=true,candles=3,waterlogged=false]");
        set(b, 1, 1, -6, "white_candle[lit=true,candles=3,waterlogged=false]");
        set(b, 0, 1, -6, "smooth_quartz_slab[type=bottom]");
        set(b, 0, 2, -6, "white_banner[rotation=0]");

        set(b, -1, 0, -5, "white_candle[lit=true,candles=2,waterlogged=false]");
        set(b, 1, 0, -5, "white_candle[lit=true,candles=2,waterlogged=false]");
        set(b, 0, 0, -5, "gold_block");
        set(b, 0, 1, -5, "white_banner[rotation=0]");
        for (int side : new int[]{-1, 1}) {
            set(b, side * 3, 0, -5, "quartz_pillar");
            set(b, side * 3, 1, -5, "lantern");
            set(b, side * 5, 0, -6, "chiseled_bookshelf[facing=south]");
            set(b, side * 5, 1, -6, "chiseled_bookshelf[facing=south]");
        }
        set(b, LEDGER.x(), LEDGER.y(), LEDGER.z(), "lectern[facing=south]");
        set(b, ARCHIVE.x(), ARCHIVE.y(), ARCHIVE.z(), "barrel[facing=south,open=false]");
        set(b, 5, 0, -5, "chiseled_bookshelf[facing=south]");
        set(b, 5, 1, -5, "chiseled_bookshelf[facing=south]");
        set(b, -5, 0, -5, "chiseled_bookshelf[facing=south]");
        set(b, -5, 1, -5, "potted_azure_bluet");

        // Floor inlay medallions marking the historical bell acoustic spots (without cluttering the floor with bells).
        set(b, -4, -1, 0, "blue_glazed_terracotta[facing=south]");
        set(b, 4, -1, 0, "orange_glazed_terracotta[facing=south]");
        set(b, 0, -1, 5, "chiseled_stone_bricks");

        // Exterior blooming courtyard planters along front porch and behind the apse.
        for (int side : new int[]{-1, 1}) {
            set(b, side * 3, -1, 5, "moss_block");
            set(b, side * 3, 0, 5, "flowering_azalea");
            set(b, side * 4, -1, 5, "moss_block");
            set(b, side * 4, 0, 5, "azalea");
            set(b, side * 5, -1, 5, "calcite");
            set(b, side * 5, 0, 5, "potted_lily_of_the_valley");

            set(b, side * 4, 0, 6, "stone_brick_wall");
            set(b, side * 4, 1, 6, side < 0 ? "potted_azure_bluet" : "potted_poppy");
            set(b, side * 5, -1, 6, "moss_block");
            set(b, side * 5, 0, 6, "flowering_azalea");

            set(b, side * 3, 0, 7, "stone_brick_wall");
            set(b, side * 3, 1, 7, "lantern");
            set(b, side * 4, -1, 7, "moss_block");
            set(b, side * 4, 0, 7, "flowering_azalea");

            // Rear apse garden planters at z = -8.
            set(b, side * 4, -1, -8, "moss_block");
            set(b, side * 4, 0, -8, "flowering_azalea");
            set(b, side * 2, 0, -8, "stone_brick_wall");
            set(b, side * 2, 1, -8, "potted_dandelion");
        }
        return b;
    }

    private static void set(Map<Cell, String> b, int x, int y, int z, String material) {
        b.put(new Cell(x, y, z), material);
    }
}
