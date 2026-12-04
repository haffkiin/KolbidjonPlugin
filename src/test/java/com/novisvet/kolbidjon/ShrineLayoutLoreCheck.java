package com.novisvet.kolbidjon;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import com.novisvet.kolbidjon.CaravanseraiLayout.Cell;

public final class ShrineLayoutLoreCheck {
    private static void require(boolean valid, String why) {
        if (!valid) throw new AssertionError(why);
    }

    private static Set<Cell> reachableWithoutFire(Map<Cell, String> blocks) {
        var queue = new ArrayDeque<Cell>();
        var inspected = new HashSet<Cell>();
        var reached = new HashSet<Cell>();
        queue.add(new Cell(0, 0, 5));
        while (!queue.isEmpty()) {
            Cell cell = queue.removeFirst();
            if (!inspected.add(cell)) continue;
            int x = cell.x(), z = cell.z();
            String floor = blocks.get(new Cell(x, -1, z));
            if (!"air".equals(blocks.get(cell)) || !"air".equals(blocks.get(new Cell(x, 1, z)))
                    || floor == null || floor.contains("campfire") || floor.contains("magma")) continue;
            reached.add(cell);
            queue.add(new Cell(x + 1, 0, z));
            queue.add(new Cell(x - 1, 0, z));
            queue.add(new Cell(x, 0, z + 1));
            queue.add(new Cell(x, 0, z - 1));
        }
        return reached;
    }

    public static void main(String[] args) {
        var blocks = ShrineLayout.blocks();
        require(ShrineLayout.RADIUS == 5 && ShrineLayout.LOW == -2 && ShrineLayout.HIGH == 7
                && blocks.size() == 11 * 11 * 10, "unchanged placement bounds");
        var reached = reachableWithoutFire(blocks);
        for (int x = -1; x <= 1; x++) {
            require(reached.contains(new Cell(x, 0, 5)), "three-wide gateway remains open");
        }
        require(reached.contains(ShrineLayout.TEACHER), "teacher is reachable");
        require(reached.contains(new Cell(-2, 0, -2)), "ledger approach is reachable");
        require(reached.contains(new Cell(-3, 0, -3)) && reached.contains(new Cell(3, 0, -3)),
                "both reliquaries have a reachable fire-free approach");
        require("lectern[facing=south]".equals(blocks.get(ShrineLayout.LEDGER)), "ledger untouched");
        for (Cell reliquary : new Cell[]{ShrineLayout.SEAL, ShrineLayout.TAKE}) {
            require("barrel[facing=south,open=false]".equals(blocks.get(reliquary)), "reliquary orientation untouched");
        }
        require("chest[facing=south,type=single,waterlogged=false]".equals(blocks.get(ShrineLayout.MARKET_CHEST)),
                "existing market cache untouched");
        require("smooth_basalt".equals(blocks.get(new Cell(1, -1, 5)))
                && "smooth_basalt".equals(blocks.get(new Cell(2, -1, -4)))
                && !reached.contains(new Cell(2, 0, -5)), "road is visible but the exit is bricked up");
        require(blocks.values().stream().filter(block -> block.startsWith("soul_campfire")).count() == 1
                && blocks.get(new Cell(0, 1, 0)).startsWith("soul_campfire"), "no new fire, legacy ritual altar has not moved");
        System.out.println("PASS: incomplete road, both safe reliquary approaches and preserved shrine markers");
    }
}
