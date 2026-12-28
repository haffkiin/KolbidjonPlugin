package com.novisvet.kolbidjon;

import java.util.ArrayList;
import java.util.List;

public final class CityGuardCheck {

    private static void check(boolean good, String message) {
        if (!good) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        // 1. GuardMode parsing (EN + RU) and labels
        check(CityGuardModule.parseMode("free") == CityGuardModule.GuardMode.FREE, "free EN");
        check(CityGuardModule.parseMode("свободно") == CityGuardModule.GuardMode.FREE, "free RU");
        check(CityGuardModule.parseMode("вольно") == CityGuardModule.GuardMode.FREE, "free RU alt");
        check(CityGuardModule.parseMode("post") == CityGuardModule.GuardMode.POST, "post EN");
        check(CityGuardModule.parseMode("пост") == CityGuardModule.GuardMode.POST, "post RU");
        check(CityGuardModule.parseMode("patrol") == CityGuardModule.GuardMode.PATROL, "patrol EN");
        check(CityGuardModule.parseMode("патруль") == CityGuardModule.GuardMode.PATROL, "patrol RU");
        check(CityGuardModule.parseMode("invalid_mode") == null, "unknown mode -> null");
        check(CityGuardModule.parseMode(null) == null, "null mode -> null");

        check("Свободный".equals(CityGuardModule.GuardMode.FREE.getRussianLabel()), "FREE label");
        check("На посту".equals(CityGuardModule.GuardMode.POST.getRussianLabel()), "POST label");
        check("Патруль границ".equals(CityGuardModule.GuardMode.PATROL.getRussianLabel()), "PATROL label");

        // 2. Iron stock math (0..64, ingots & 9x iron blocks)
        check(CityGuardModule.MAX_IRON_STOCK == 64, "max iron stock is 64");
        check(CityGuardModule.IRON_PER_BLOCK == 9, "iron block equals 9 ingots");
        check(CityGuardModule.calculateIronToAdd(0, 64, 10) == 10, "add 10 to empty");
        check(CityGuardModule.calculateIronToAdd(60, 64, 10) == 4, "clamp addition at 64");
        check(CityGuardModule.calculateIronToAdd(64, 64, 5) == 0, "full stock accepts 0");
        check(CityGuardModule.calculateIronToAdd(10, 64, -3) == 0, "negative offer rejected");
        check(CityGuardModule.calculateIronToAdd(-5, 64, 5) == 5, "negative current clamped to 0");

        check(CityGuardModule.calculateBlocksToAdd(0, 64, 2) == 2, "2 blocks fit in 64");
        check(CityGuardModule.calculateBlocksToAdd(55, 64, 2) == 1, "only 1 block (9) fits in 9 space");
        check(CityGuardModule.calculateBlocksToAdd(56, 64, 1) == 0, "0 blocks fit in 8 space");
        check(CityGuardModule.calculateBlocksToAdd(0, 64, 10) == 7, "max 7 blocks (63) fit in 64");

        // 3. Auto-repair trigger & healing math
        long now = 100_000L;
        check(CityGuardModule.shouldAutoRepair(74.0, 100.0, 1, now, 0L), "auto-repair triggers below 75%");
        check(!CityGuardModule.shouldAutoRepair(75.0, 100.0, 1, now, 0L), "no auto-repair at exactly 75%");
        check(!CityGuardModule.shouldAutoRepair(100.0, 100.0, 10, now, 0L), "no auto-repair at full HP");
        check(!CityGuardModule.shouldAutoRepair(0.0, 100.0, 10, now, 0L), "no auto-repair when dead");
        check(!CityGuardModule.shouldAutoRepair(40.0, 100.0, 0, now, 0L), "no auto-repair without iron");
        check(!CityGuardModule.shouldAutoRepair(40.0, 100.0, 5, now, now - 2_000L), "respects 4s cooldown");
        check(CityGuardModule.shouldAutoRepair(40.0, 100.0, 5, now, now - 4_000L), "triggers after 4s cooldown");

        check(Math.abs(CityGuardModule.computeHealedHp(50.0, 100.0, 25.0) - 75.0) < 0.001, "50 + 25 = 75");
        check(Math.abs(CityGuardModule.computeHealedHp(90.0, 100.0, 25.0) - 100.0) < 0.001, "clamped to maxHp");
        check(Math.abs(CityGuardModule.computeHealedHp(10.0, 100.0, -5.0) - 10.0) < 0.001, "negative heal ignored");

        // 4. Post coordinate chunk distance validation (<= 3 chunks from city)
        List<int[]> singleChunkCity = List.of(new int[]{10, -5});
        check(CityGuardModule.isWithinChunkDistance(10, -5, singleChunkCity, 3), "inside city chunk allowed");
        check(CityGuardModule.isWithinChunkDistance(13, -2, singleChunkCity, 3), "3 chunks Chebyshev allowed");
        check(!CityGuardModule.isWithinChunkDistance(14, -5, singleChunkCity, 3), "4 chunks X rejected");
        check(!CityGuardModule.isWithinChunkDistance(10, -9, singleChunkCity, 3), "4 chunks Z rejected");
        check(!CityGuardModule.isWithinChunkDistance(10, -5, List.of(), 3), "empty city rejected");

        // 5. Border patrol route generation
        check(CityGuardModule.buildBorderPatrolRoute(List.of()).isEmpty(), "empty city -> empty route");

        List<int[]> route1x1 = CityGuardModule.buildBorderPatrolRoute(singleChunkCity);
        check(route1x1.size() == 4, "1x1 city has 4 outer border waypoints, got " + route1x1.size());
        // Verify all waypoints of 1x1 chunk (10, -5) lie inside block range [160..175, -80..-65]
        for (int[] wp : route1x1) {
            check(wp[0] >= 160 && wp[0] <= 175 && wp[1] >= -80 && wp[1] <= -65,
                    "1x1 waypoint should be inset inside chunk: " + wp[0] + "," + wp[1]);
        }

        List<int[]> city2x2 = List.of(
                new int[]{0, 0}, new int[]{1, 0},
                new int[]{0, 1}, new int[]{1, 1}
        );
        List<int[]> route2x2 = CityGuardModule.buildBorderPatrolRoute(city2x2);
        check(route2x2.size() == 8, "2x2 city has 8 outer border waypoints, got " + route2x2.size());
        // Verify consecutive waypoints form a smooth loop (distance <= 24 blocks)
        for (int i = 0; i < route2x2.size(); i++) {
            int[] a = route2x2.get(i);
            int[] b = route2x2.get((i + 1) % route2x2.size());
            double dist = Math.hypot(a[0] - b[0], a[1] - b[1]);
            check(dist > 1.0 && dist <= 24.0, "2x2 consecutive patrol step should be smooth, got " + dist);
        }

        // L-shaped city: (0,0), (1,0), (0,1) -> 8 outer edges
        List<int[]> cityL = List.of(new int[]{0, 0}, new int[]{1, 0}, new int[]{0, 1});
        List<int[]> routeL = CityGuardModule.buildBorderPatrolRoute(cityL);
        check(routeL.size() == 8, "L-shaped 3-chunk city has 8 outer edges, got " + routeL.size());

        // Huge 10x10 city -> 40 outer edges, downsampled to <= 32
        List<int[]> hugeCity = new ArrayList<>();
        for (int x = 0; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                hugeCity.add(new int[]{x, z});
            }
        }
        List<int[]> routeHuge = CityGuardModule.buildBorderPatrolRoute(hugeCity);
        check(routeHuge.size() >= 16 && routeHuge.size() <= 32,
                "huge city patrol route downsampled cleanly (16..32), got " + routeHuge.size());

        // 6. Combat & Raid behavior rules
        check(Math.abs(CityGuardModule.effectiveAggroRadius(CityGuardModule.GuardMode.POST, false) - 14.0) < 0.01,
                "POST peacetime aggro = 14");
        check(Math.abs(CityGuardModule.effectiveAggroRadius(CityGuardModule.GuardMode.POST, true) - 24.0) < 0.01,
                "POST raid aggro expands to 24");
        check(Math.abs(CityGuardModule.effectiveAggroRadius(CityGuardModule.GuardMode.PATROL, false) - 14.0) < 0.01,
                "PATROL peacetime aggro = 14");
        check(Math.abs(CityGuardModule.effectiveAggroRadius(CityGuardModule.GuardMode.PATROL, true) - 120.0) < 0.01,
                "PATROL raid aggro = 120");
        check(Math.abs(CityGuardModule.effectiveAggroRadius(CityGuardModule.GuardMode.FREE, true) - 120.0) < 0.01,
                "FREE raid aggro = 120");

        check(!CityGuardModule.shouldInterceptCityRaid(CityGuardModule.GuardMode.POST, true),
                "POST guards hold their post during raid");
        check(CityGuardModule.shouldInterceptCityRaid(CityGuardModule.GuardMode.PATROL, true),
                "PATROL guards intercept city raid");
        check(CityGuardModule.shouldInterceptCityRaid(CityGuardModule.GuardMode.FREE, true),
                "FREE guards intercept city raid");
        check(!CityGuardModule.shouldInterceptCityRaid(CityGuardModule.GuardMode.PATROL, false),
                "no raid interception during peacetime");

        // 7. Post serialization & parsing
        String serialized = CityGuardModule.serializePost("world", 125, 64, -310);
        check("world,125,64,-310".equals(serialized), "serializePost format");
        CityGuardModule.PostCoord parsed = CityGuardModule.parsePost(serialized);
        check(parsed != null && "world".equals(parsed.world())
                && parsed.x() == 125 && parsed.y() == 64 && parsed.z() == -310, "parsePost roundtrip");
        check(CityGuardModule.parsePost("bad_string") == null, "bad post string -> null");
        check(CityGuardModule.parsePost(null) == null, "null post string -> null");

        System.out.printf("PASS: city guards (modes, iron stock/blocks, auto-repair, post distance, patrol routes 1x1=%d 2x2=%d L=%d huge=%d, raid rules)%n",
                route1x1.size(), route2x2.size(), routeL.size(), routeHuge.size());
    }
}
