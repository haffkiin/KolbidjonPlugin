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

    static Map<Cell, String> blocks() {
        var b = new LinkedHashMap<Cell, String>();
        for (int x = -6; x <= 6; x++) for (int z = -7; z <= 7; z++) {
            for (int y = -2; y <= 9; y++) set(b, x, y, z, y < 0 ? "stone_bricks" : "air");
            if (Math.abs(x) <= 1) set(b, x, -1, z, "polished_andesite");
            if (Math.abs(x) == 6 && Math.abs(z) <= 5) {
                for (int y = 0; y <= 4; y++) {
                    boolean window = (z == -3 || z == 0 || z == 3) && y >= 1 && y <= 3;
                    set(b, x, y, z, window ? (x < 0 ? "blue_stained_glass" : "orange_stained_glass") : "stone_bricks");
                }
            }
        }

        // End walls and high stained-glass rose.
        for (int x = -6; x <= 6; x++) for (int y = 0; y <= 5; y++) {
            boolean front = !(Math.abs(x) <= 1 && y < 3);
            if (front) set(b, x, y, 4, "stone_bricks");
            set(b, x, y, -6, y >= 2 && y <= 4 && Math.abs(x) + Math.abs(y-3) <= 2
                    ? "purple_stained_glass" : "stone_bricks");
        }
        // Ribbed slate roof descending toward each aisle; a taught, open interior below.
        for (int z=-6; z<=4; z++) {
            for (int x=-6; x<=6; x++) {
                int y = 9 - (Math.abs(x)+1)/2;
                set(b, x, y, z, "deepslate_tiles");
                if (Math.abs(x) == 6 || z == -6 || z == 4) {
                    for (int cap=5; cap<y; cap++) set(b, x, cap, z, "stone_bricks");
                }
            }
        }
        for (int side : new int[]{-1,1}) {
            for (int z : new int[]{-3,-1,1,3}) {
                set(b, side*2, 0, z, "spruce_stairs[facing=north]");
                set(b, side*3, 0, z, "spruce_stairs[facing=north]");
            }
            for (int z : new int[]{-4,-1,2}) {
                set(b, side*5, 4, z, "stone_bricks");
                set(b, side*5, 3, z, "lantern[hanging=true]");
            }
            for (int z : new int[]{5,7}) {
                for (int y=0;y<=9;y++) set(b, side*2, y, z, y % 4 == 0 ? "chiseled_stone_bricks" : "stone_bricks");
            }
        }
        // Open belfry and canopy over players entering the nave.
        for (int x=-2;x<=2;x++) for (int z=5;z<=7;z++) {
            set(b,x,6,z,"stone_bricks");
            set(b,x,10,z,"deepslate_tiles");
        }
        for (int z=5;z<=7;z++) set(b,0,11,z,"deepslate_tile_slab[type=bottom]");
        set(b,0,9,6,"bell[attachment=ceiling,facing=north,powered=false]");
        set(b,0,12,6,"iron_bars");

        for (int z=-3;z<=7;z++) set(b,0,0,z,"red_carpet");
        set(b,-1,0,-5,"white_candle[lit=true,candles=2,waterlogged=false]");
        set(b,1,0,-5,"white_candle[lit=true,candles=2,waterlogged=false]");
        set(b,0,0,-5,"polished_andesite");
        set(b,0,1,-5,"white_banner[rotation=0]");
        set(b,LEDGER.x(),LEDGER.y(),LEDGER.z(),"lectern[facing=south]");
        set(b,ARCHIVE.x(),ARCHIVE.y(),ARCHIVE.z(),"barrel[facing=south,open=false]");
        set(b,5,0,-5,"chiseled_bookshelf[facing=south]");
        set(b,5,1,-5,"chiseled_bookshelf[facing=south]");
        for (Cell bell : List.of(WEST_BELL,EAST_BELL,TOWER_BELL))
            set(b,bell.x(),bell.y(),bell.z(),"bell[attachment=floor,facing=north,powered=false]");
        set(b,-4,-1,0,"blue_glazed_terracotta[facing=south]");
        set(b,4,-1,0,"orange_glazed_terracotta[facing=south]");
        set(b,0,-1,5,"chiseled_stone_bricks");
        return b;
    }

    private static void set(Map<Cell,String> b,int x,int y,int z,String material) {
        b.put(new Cell(x,y,z),material);
    }
}
