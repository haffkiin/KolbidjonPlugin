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
        for (int x=-5;x<=5;x++) for (int z=-5;z<=5;z++) {
            for (int y=LOW;y<=HIGH;y++) set(b,x,y,z,y<0
                    ? (x==0 && y==-1 ? "red_nether_bricks" : "polished_blackstone_bricks") : "air");
            if (Math.abs(x)==5 || z==-5) {
                for (int y=0;y<3;y++) set(b,x,y,z,y==1 ? "cracked_polished_blackstone_bricks" : "blackstone");
                if ((x+z)%2==0) set(b,x,3,z,"blackstone_wall");
            }
        }
        // Exposed foundations and a broken rose-window, not an intact roof.
        for (int x=-3;x<=3;x++) for (int y=3;y<=6;y++) {
            if (Math.abs(x)<=1 && y>=4 && y<=5) set(b,x,y,-5,"purple_stained_glass");
            else if (x+y!=5 && (y<6 || Math.abs(x)<2)) set(b,x,y,-5,"cracked_polished_blackstone_bricks");
        }
        // Portal arch and roofless side alcoves.
        for (int side : new int[]{-1,1}) {
            for (int y=0;y<=3;y++) set(b,side*2,y,5,"polished_blackstone_bricks");
            for (int y=0;y<=2;y++) set(b,side*4,y,-3,"blackstone");
            set(b,side*4,3,-3,"soul_lantern");
            set(b,side*3,0,-1,"red_candle[candles=2,lit=true,waterlogged=false]");
            set(b,side*4,0,2,"crying_obsidian");
        }
        for (int x=-1;x<=1;x++) set(b,x,4,5,"chiseled_polished_blackstone");
        set(b,0,0,0,"chiseled_polished_blackstone");
        set(b,0,1,0,"soul_campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]");
        set(b,LEDGER.x(),LEDGER.y(),LEDGER.z(),"lectern[facing=south]");
        set(b,SEAL.x(),SEAL.y(),SEAL.z(),"barrel[facing=south,open=false]");
        set(b,TAKE.x(),TAKE.y(),TAKE.z(),"barrel[facing=south,open=false]");
        set(b,MARKET_CHEST.x(),MARKET_CHEST.y(),MARKET_CHEST.z(),"chest[facing=south,type=single,waterlogged=false]");
        set(b,-3,-1,-4,"chiseled_polished_blackstone");
        set(b,3,-1,-4,"crying_obsidian");
        // Short-cut masonry: the survey line leaves the gate, bends around the
        // old ritual stone, then stops at a bricked-up northern exit.
        for (int z=5;z>=-4;z--) {
            if (z==4 || z==1 || z==-1) continue; // Missing stones separate the fragments.
            set(b,1,-1,z,z==2 || z==-3 ? "cracked_polished_blackstone_bricks" : "smooth_basalt");
        }
        set(b,2,-1,-4,"smooth_basalt");
        set(b,2,-1,-5,"cracked_polished_blackstone_bricks");
        set(b,2,0,-5,"chiseled_polished_blackstone");
        set(b,2,1,-5,"cracked_polished_blackstone_bricks");
        // Survey posts stand outside the three-wide entry, not on it.
        for (int side : new int[]{-1,1}) {
            set(b,side*3,0,5,"blackstone_wall");
            set(b,side*3,-1,5,"smooth_basalt");
        }
        return b;
    }

    private static void set(Map<Cell,String> b,int x,int y,int z,String material) {
        b.put(new Cell(x,y,z),material);
    }
}
