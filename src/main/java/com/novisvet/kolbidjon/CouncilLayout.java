package com.novisvet.kolbidjon;

import java.util.LinkedHashMap;
import java.util.Map;
import com.novisvet.kolbidjon.CaravanseraiLayout.Cell;

final class CouncilLayout {
    static final int RX = 4, RZ = 5, LOW = -2, HIGH = 6;
    static final int FOOD = 16;

    static boolean ready(boolean hall, boolean treasury, int food) {
        return hall && treasury && food >= FOOD;
    }

    static Map<Cell, String> blocks() {
        var b = new LinkedHashMap<Cell, String>();
        for (int x=-RX;x<=RX;x++) for (int z=-RZ;z<=RZ;z++) {
            for (int y=LOW;y<=HIGH;y++) {
                String mat = y < 0 ? (y == -1 ? "spruce_planks" : "cobblestone") : "air";
                if (y >= 0 && y <= 3 && (Math.abs(x)==RX || Math.abs(z)==RZ)
                        && !(z==RZ && Math.abs(x)<=1 && y<3)) {
                    mat = y==1 && Math.abs(x)==RX && z%2==0 ? "cyan_stained_glass" : "cut_sandstone";
                    if (Math.abs(x)==RX && Math.abs(z)==RZ) mat="stripped_dark_oak_log";
                }
                if (y==6-(Math.abs(x)+1)/2 && !(z==RZ && Math.abs(x)<=1 && y<3)) mat="oxidized_copper";
                put(b,x,y,z,mat);
            }
        }
        for (int x=-2;x<=2;x++) {
            put(b,x,0,-3,x==0 ? "cartography_table" : "spruce_planks");
            put(b,x,0,-4,"bookshelf");
        }
        for (int x : new int[]{-3,3}) {
            put(b,x,0,1,"spruce_stairs[facing=north]");
            put(b,x,0,2,"spruce_stairs[facing=north]");
            put(b,x,0,-2,"barrel");
            put(b,x,2,-2,"lantern[hanging=true]");
            put(b,x,3,-2,"stripped_dark_oak_log");
        }
        for (int z=-2;z<=5;z++) put(b,0,0,z,"cyan_carpet");
        // Tarik's wayfinding marks are architectural, not another interactable puzzle.
        // The three-colour lintel echoes water, shelter and supplies on his map.
        put(b,-1,3,RZ,"cyan_glazed_terracotta[facing=south]");
        put(b,0,3,RZ,"chiseled_sandstone");
        put(b,1,3,RZ,"yellow_glazed_terracotta[facing=south]");
        for (int x : new int[]{-2,2}) {
            put(b,x,1,RZ,"chiseled_sandstone");
            put(b,x,2,RZ,"chiseled_sandstone");
        }
        // A wall-mounted survey motif above the shelves leaves the desk and archives accessible.
        put(b,-2,2,-RZ,"blue_stained_glass");
        put(b,0,2,-RZ,"white_stained_glass");
        put(b,2,2,-RZ,"yellow_stained_glass");
        put(b,0,3,-RZ,"chiseled_sandstone");
        return b;
    }

    private static void put(Map<Cell,String> b,int x,int y,int z,String material) {
        b.put(new Cell(x,y,z),material);
    }
}
