package com.novisvet.kolbidjon;

import java.util.HashSet;
import java.util.Set;

public final class CityDiplomacyCheck {

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        // 1. City level progression 1..5
        check(CityDiplomacyAndEventsModule.calculateCityLevel(9, 3, 0, 0) == 1, "starter city is level 1");
        check(CityDiplomacyAndEventsModule.calculateCityLevel(10, 4, 1, 0) == 1, "missing quest keeps city at level 1");
        check(CityDiplomacyAndEventsModule.calculateCityLevel(10, 4, 1, 1) == 2, "level 2 threshold");
        check(CityDiplomacyAndEventsModule.calculateCityLevel(13, 7, 2, 2) == 3, "level 3 threshold");
        check(CityDiplomacyAndEventsModule.calculateCityLevel(18, 10, 4, 4) == 4, "level 4 threshold");
        check(CityDiplomacyAndEventsModule.calculateCityLevel(25, 14, 5, 8) == 5, "level 5 threshold");
        check(CityDiplomacyAndEventsModule.calculateCityLevel(40, 24, 6, 20) == 5, "level caps at 5");

        // 2. Level titles
        check("Посёлок".equals(CityDiplomacyAndEventsModule.levelTitle(1)), "level 1 title");
        check("Городок".equals(CityDiplomacyAndEventsModule.levelTitle(2)), "level 2 title");
        check("Город".equals(CityDiplomacyAndEventsModule.levelTitle(3)), "level 3 title");
        check("Столица".equals(CityDiplomacyAndEventsModule.levelTitle(4)), "level 4 title");
        check("Мегаполис".equals(CityDiplomacyAndEventsModule.levelTitle(5)), "level 5 title");

        // 3. Periodic income formula (happiness scaling 0.7x..1.3x + 15% ally bonus)
        int neutralMid = CityDiplomacyAndEventsModule.calculatePeriodicIncome(1, 3, 0, 50, false); // (2+3)*1.0 = 5
        int neutralLow = CityDiplomacyAndEventsModule.calculatePeriodicIncome(1, 3, 0, 0, false);  // (2+3)*0.7 = 3.5 -> 4
        int neutralHigh = CityDiplomacyAndEventsModule.calculatePeriodicIncome(1, 3, 0, 100, false); // (2+3)*1.3 = 6.5 -> 7
        check(neutralMid == 5, "level 1 neutral 50% happiness income should be 5, got " + neutralMid);
        check(neutralLow < neutralMid && neutralMid < neutralHigh, "happiness scales income monotonically");

        int l3NoAlly = CityDiplomacyAndEventsModule.calculatePeriodicIncome(3, 8, 5, 50, false); // (7+8+5)*1.0 = 20
        int l3WithAlly = CityDiplomacyAndEventsModule.calculatePeriodicIncome(3, 8, 5, 50, true); // 20*1.15 = 23
        check(l3NoAlly == 20, "level 3 base income should be 20, got " + l3NoAlly);
        check(l3WithAlly == 23, "ally +15% bonus should yield 23, got " + l3WithAlly);

        int minIncome = CityDiplomacyAndEventsModule.calculatePeriodicIncome(1, 0, 0, 0, false);
        check(minIncome >= 1, "minimum periodic income is at least 1");

        // 4. Profession rotation covers all 10 diverse survival professions and cycles cleanly
        int size = CityDiplomacyAndEventsModule.PROFESSION_ROTATION.size();
        check(size == 10, "expected 10 rotating professions, got " + size);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < size; i++) {
            seen.add(CityDiplomacyAndEventsModule.pickProfessionKeyForIndex(i));
        }
        check(seen.size() == 10, "first 10 picks must all be distinct professions");
        check(CityDiplomacyAndEventsModule.pickProfessionKeyForIndex(0)
                .equals(CityDiplomacyAndEventsModule.pickProfessionKeyForIndex(size)), "rotation wraps around");
        check("FARMER".equals(CityDiplomacyAndEventsModule.pickProfessionKeyForIndex(0)), "starts with FARMER");

        System.out.println("PASS: city levels 1..5, titles, periodic income & ally bonus, 10-profession rotation");
    }
}
