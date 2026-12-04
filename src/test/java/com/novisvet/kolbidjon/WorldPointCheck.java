package com.novisvet.kolbidjon;

public final class WorldPointCheck {
    private static void require(boolean valid, String problem) {
        if (!valid) throw new AssertionError(problem);
    }

    public static void main(String[] args) {
        var saved = WorldPoint.parse("not-loaded,8,65,-8");
        require(saved != null && saved.world().equals("not-loaded"), "valid without a loaded world");
        require(saved.serialize().equals("not-loaded,8,65,-8"), "legacy integer format unchanged");
        require(saved.distanceSquared(8, 65, -5) == 9, "distance for nearby checks");
        var fractional = WorldPoint.parse("world,with-comma,-1.25,65.5,8.75");
        require(fractional != null && fractional.isBlock(-2, 65, 8), "negative block coordinates round down");
        require(fractional.equals(WorldPoint.parse(fractional.serialize())), "world name and precision survive a round trip");
        for (String bad : new String[] {"", "world,1,2", ",1,2,3", "world,1,,3", "world,NaN,2,3", "world,1,2,Infinity"}) {
            require(WorldPoint.parse(bad) == null, "reject malformed entry: " + bad);
        }
        System.out.println("PASS: dormant worlds, legacy positions, distances and invalid coordinates");
    }
}
