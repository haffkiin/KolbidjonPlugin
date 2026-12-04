package com.novisvet.kolbidjon;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import com.novisvet.kolbidjon.CaravanseraiLayout.Cell;

public final class LandmarkCheck {
    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError(why);
    }

    private static boolean accessible(Map<Cell,String> map, Cell start, Cell target) {
        var queue = new ArrayDeque<Cell>();
        var seen = new HashSet<Cell>();
        queue.add(start);
        while (!queue.isEmpty()) {
            Cell c = queue.removeFirst();
            if (!seen.add(c)) continue;
            String feet=map.get(c), head=map.get(new Cell(c.x(),c.y()+1,c.z()));
            if (feet == null || head == null || !head.equals("air")
                    || (!feet.equals("air") && !feet.endsWith("_carpet"))) continue;
            if (c.equals(target)) return true;
            queue.add(new Cell(c.x()-1,c.y(),c.z()));
            queue.add(new Cell(c.x()+1,c.y(),c.z()));
            queue.add(new Cell(c.x(),c.y(),c.z()-1));
            queue.add(new Cell(c.x(),c.y(),c.z()+1));
        }
        return false;
    }

    public static void main(String[] args) {
        var chapel=ChapelLayout.blocks();
        var chapelGate=new Cell(0,0,7);
        check(accessible(chapel,chapelGate,ChapelLayout.PRIEST),"reachable priest");
        check(accessible(chapel,chapelGate,new Cell(-1,0,-4)),"reachable chapel ledger");
        check(accessible(chapel,chapelGate,new Cell(4,0,-4)),"reachable chapel archive");
        check(chapel.get(new Cell(0,9,6)).startsWith("bell") && chapel.get(new Cell(0,10,6)).equals("deepslate_tiles"),"tower bell support");
        check(ChapelLayout.advance(0,"east")==0,"incorrect bell rejected");
        int progress = ChapelLayout.advance(0,"west");
        check(progress==1,"chapel first bell");
        check(ChapelLayout.advance(progress,"east")==0,"out-of-order note resets");
        progress = ChapelLayout.advance(progress,"tower");
        check(progress==2 && ChapelLayout.advance(progress,"east")==3,"complete church puzzle");

        var shrine=ShrineLayout.blocks();
        var shrineGate=new Cell(0,0,5);
        check(accessible(shrine,shrineGate,ShrineLayout.TEACHER),"reachable apostate");
        check(accessible(shrine,shrineGate,new Cell(-3,0,-3)),"reachable left reliquary");
        check(accessible(shrine,shrineGate,new Cell(3,0,-3)),"reachable right reliquary");
        check(shrine.get(new Cell(0,0,0)).equals("chiseled_polished_blackstone"),"existing ritual altar");

        var council=CouncilLayout.blocks();
        check(accessible(council,new Cell(0,0,5),new Cell(0,0,-2)),"reachable cartography desk");
        check(!CouncilLayout.ready(false,true,16) && !CouncilLayout.ready(true,false,16)
                && !CouncilLayout.ready(true,true,15) && CouncilLayout.ready(true,true,16),"council provisioning requirements");
        System.out.println("PASS: visitor routes, bell progression, shrine choices and council requirements");
    }
}
