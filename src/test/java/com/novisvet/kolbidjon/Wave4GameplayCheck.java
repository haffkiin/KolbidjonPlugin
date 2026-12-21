package com.novisvet.kolbidjon;

public final class Wave4GameplayCheck {

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        // 1. Next-level progress checklist formatting
        String p1 = CityDiplomacyAndEventsModule.formatNextLevelProgress(1, 9, 3, 0, 0);
        check(p1.contains("9/10") && p1.contains("3/4") && p1.contains("0/1"),
                "level 1 progress should show Lv.2 targets, got: " + p1);
        String p5 = CityDiplomacyAndEventsModule.formatNextLevelProgress(5, 25, 14, 5, 8);
        check(p5.contains("Макс"), "level 5 should report max level, got: " + p5);

        // 2. City level perk descriptions
        check(CityDiplomacyAndEventsModule.levelPerkDescription(2).contains("знамя"), "Lv.2 banner perk");
        check(CityDiplomacyAndEventsModule.levelPerkDescription(3).contains("Герой"), "Lv.3 trader discount perk");
        check(CityDiplomacyAndEventsModule.levelPerkDescription(4).contains("Скорость"), "Lv.4 speed perk");
        check(CityDiplomacyAndEventsModule.levelPerkDescription(5).contains("Спешка"), "Lv.5 haste perk");

        // 3. Climate shelter in city Park / Residential districts
        check(ClimateArmorModule.isCityDistrictSheltered(CityDistrictModule.DISTRICT_PARK), "park shelters climate");
        check(ClimateArmorModule.isCityDistrictSheltered(CityDistrictModule.DISTRICT_RESIDENTIAL), "residential shelters climate");
        check(!ClimateArmorModule.isCityDistrictSheltered(CityDistrictModule.DISTRICT_FORT), "fort is not climate shelter");
        check(!ClimateArmorModule.isCityDistrictSheltered(null), "null district not sheltered");

        // 4. Forge Master Anvil tempering durability math (+50% repair, clamped >= 0)
        check(StructureModule.calculateTemperedDamage(200, 250) == 75, "200 - 125 = 75");
        check(StructureModule.calculateTemperedDamage(50, 250) == 0, "cannot go negative");
        check(StructureModule.calculateTemperedDamage(0, 250) == 0, "undamaged stays 0");

        // 5. No player privats by default (sultanate.territory-protection = false, NEVER under cities.*)
        check(!SultanateModule.DEFAULT_TERRITORY_PROTECTION, "Player privats must be disabled by default");
        check("sultanate.territory-protection".equals(SultanateModule.TERRITORY_PROTECTION_CONFIG_KEY),
                "Territory protection key must live under sultanate.*, not cities.*");
        check(!SultanateModule.shouldEnforceTerritoryProtection(false, true), "Outsiders must NOT be blocked when privats are off");
        check(!SultanateModule.shouldEnforceTerritoryProtection(false, false), "Members must NOT be blocked when privats are off");
        check(SultanateModule.shouldEnforceTerritoryProtection(true, true), "Explicitly enabled protection blocks outsiders");
        check(!SultanateModule.shouldEnforceTerritoryProtection(true, false), "Explicitly enabled protection allows members");
        check(!CityDiplomacyAndEventsModule.levelPerkDescription(1).toLowerCase(java.util.Locale.ROOT).contains("приват"),
                "Level 1 perk description should not advertise land privat");

        System.out.println("PASS: Wave 4 level progress, perks, city climate shelter, forge anvil tempering, no player privats");
    }
}
