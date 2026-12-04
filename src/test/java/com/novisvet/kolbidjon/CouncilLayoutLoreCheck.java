package com.novisvet.kolbidjon;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import com.novisvet.kolbidjon.CaravanseraiLayout.Cell;

public final class CouncilLayoutLoreCheck {
    private static void require(boolean valid, String why) {
        if (!valid) throw new AssertionError(why);
    }

    private static boolean reachesDesk(Map<Cell, String> blocks) {
        var queue = new ArrayDeque<Cell>();
        var seen = new HashSet<Cell>();
        queue.add(new Cell(0, 0, CouncilLayout.RZ));
        while (!queue.isEmpty()) {
            Cell cell = queue.removeFirst();
            if (!seen.add(cell)) continue;
            int x = cell.x(), z = cell.z();
            String feet = blocks.get(cell);
            if (feet == null || !(feet.equals("air") || feet.endsWith("_carpet"))
                    || !"air".equals(blocks.get(new Cell(x, 1, z)))) continue;
            if (x == 0 && z == -2) return true;
            queue.add(new Cell(x + 1, 0, z));
            queue.add(new Cell(x - 1, 0, z));
            queue.add(new Cell(x, 0, z + 1));
            queue.add(new Cell(x, 0, z - 1));
        }
        return false;
    }

    public static void main(String[] args) {
        var blocks = CouncilLayout.blocks();
        require(CouncilLayout.RX == 4 && CouncilLayout.RZ == 5 && CouncilLayout.LOW == -2
                && CouncilLayout.HIGH == 6, "preserve placement bounds");
        require(blocks.size() == 9 * 11 * 9, "complete placement volume");
        for (int x = -1; x <= 1; x++) {
            for (int y = 1; y <= 2; y++) {
                require("air".equals(blocks.get(new Cell(x, y, 5))), "arch preserves three-wide entry");
            }
        }
        require("chiseled_sandstone".equals(blocks.get(new Cell(0, 3, 5))), "entrance landmark");
        require("cartography_table".equals(blocks.get(new Cell(0, 0, -3))), "cartography desk stayed put");
        require(reachesDesk(blocks), "entry and desk connected");
        require("blue_stained_glass".equals(blocks.get(new Cell(-2, 2, -5)))
                && "white_stained_glass".equals(blocks.get(new Cell(0, 2, -5)))
                && "yellow_stained_glass".equals(blocks.get(new Cell(2, 2, -5))), "legible survey motif");
        require(CouncilLayout.ready(true, true, 16) && !CouncilLayout.ready(true, true, 15),
                "cosmetic changes do not alter the provisions gate");
        System.out.println("PASS: Tariq's survey marks, intact entrance, path and council rules");
    }
}
