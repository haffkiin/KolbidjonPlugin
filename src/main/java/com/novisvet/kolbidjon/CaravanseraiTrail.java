package com.novisvet.kolbidjon;

import java.util.List;

final class CaravanseraiTrail {
    private static final List<String> ORDER = List.of("well", "spice", "lamp");

    static boolean known(String action) {
        return ORDER.contains(action);
    }

    static int progress(String stored, String sitePrefix) {
        if (!stored.startsWith(sitePrefix)) return 0;
        return switch (stored.substring(sitePrefix.length())) {
            case "1" -> 1;
            case "2" -> 2;
            case "3" -> 3;
            default -> 0;
        };
    }

    static int advance(int step, String action) {
        if (step >= ORDER.size()) return ORDER.size();
        if (step < 0 || !known(action)) return 0;
        if (ORDER.get(step).equals(action)) return step + 1;
        return ORDER.getFirst().equals(action) ? 1 : 0;
    }
}

