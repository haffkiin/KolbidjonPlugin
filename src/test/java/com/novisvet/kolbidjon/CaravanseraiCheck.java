package com.novisvet.kolbidjon;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import com.novisvet.kolbidjon.CaravanseraiLayout.Cell;

public final class CaravanseraiCheck {
    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static boolean canStand(Map<Cell,String> b, Cell c) {
        String feet = b.get(c), head = b.get(new Cell(c.x(), c.y()+1, c.z()));
        return feet != null && head != null
                && (feet.equals("air") || feet.endsWith("_carpet") || feet.startsWith("ladder["))
                && (head.equals("air") || head.startsWith("ladder["));
    }

    private static boolean reaches(Map<Cell,String> b, Cell start, Cell goal) {
        var queue = new ArrayDeque<Cell>();
        var seen = new HashSet<Cell>();
        queue.add(start);
        while (!queue.isEmpty()) {
            Cell c = queue.removeFirst();
            if (!seen.add(c) || !canStand(b, c)) continue;
            if (c.equals(goal)) return true;
            queue.add(new Cell(c.x()+1,c.y(),c.z()));
            queue.add(new Cell(c.x()-1,c.y(),c.z()));
            queue.add(new Cell(c.x(),c.y(),c.z()+1));
            queue.add(new Cell(c.x(),c.y(),c.z()-1));
            if (c.x()==5 && c.z()==3 && c.y()<=0 && c.y()>=-4) {
                if (c.y()>-4) queue.add(new Cell(5,c.y()-1,3));
                if (c.y()<0) queue.add(new Cell(5,c.y()+1,3));
            }
        }
        return false;
    }

    public static void main(String[] args) {
        var b = CaravanseraiLayout.blocks();
        require(b.size() < 2500, "generation budget");
        require(b.keySet().stream().allMatch(c -> Math.abs(c.x())<=7 && Math.abs(c.z())<=7
                && c.y()>=-5 && c.y()<=6), "one-chunk footprint");
        require("air".equals(b.get(new Cell(0, 3, 0))), "open courtyard");
        require(b.get(CaravanseraiLayout.LEDGER).startsWith("lectern["), "ledger marker");
        for (Cell c : new Cell[]{CaravanseraiLayout.WELL, CaravanseraiLayout.SPICE,
                CaravanseraiLayout.LAMP, CaravanseraiLayout.ARCHIVE}) {
            require("barrel".equals(b.get(c)), "marker " + c);
        }
        Cell gate = new Cell(0,0,7);
        require(reaches(b, gate, CaravanseraiLayout.MERCHANT), "walk from gate to merchant");
        require(reaches(b, gate, new Cell(5,0,3)), "reach entry to cellar");
        require(reaches(b, gate, new Cell(5,-4,-3)), "descend and reach archive");
        require(reaches(b, new Cell(5,-4,-3), gate), "leave archive without breaking blocks");
        for (int y=-4;y<=-1;y++) {
            require(b.get(new Cell(5,y,3)).equals("ladder[facing=west]")
                    && b.get(new Cell(6,y,3)).equals("sandstone"), "ladder has backing");
        }
        require(CaravanseraiTrail.progress("other|3","this|")==0, "no cross-site progress");
        require(CaravanseraiTrail.progress("this|oops","this|")==0, "bad saved value");
        require(CaravanseraiTrail.advance(0,"lamp")==0, "skip rejected");
        require(CaravanseraiTrail.advance(0,"well")==1, "first");
        require(CaravanseraiTrail.advance(1,"spice")==2, "second");
        require(CaravanseraiTrail.advance(2,"well")==1, "wrong marker starts over");
        require(CaravanseraiTrail.advance(2,"lamp")==3, "completion");
        require(CaravanseraiTrail.advance(3,"well")==3, "completed trail stays complete");
        System.out.println("PASS: footprint, entrance, merchant, cellar round trip, markers and clue order");
    }
}

