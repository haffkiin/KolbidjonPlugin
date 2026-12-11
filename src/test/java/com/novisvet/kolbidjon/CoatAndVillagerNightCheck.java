package com.novisvet.kolbidjon;

public final class CoatAndVillagerNightCheck {

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        // 1. Warm Coat / Warm Lantern / Campfire makes HUD thermometer show Comfort (\uE120) even in freezing biome
        check(ClimateArmorModule.selectTempGlyph(0, 0, -0.5, 160, 145, true) == '\uE120',
                "warmed player in freezing biome must see green comfort thermometer");
        check(ClimateArmorModule.selectTempGlyph(0, 0, -0.5, 160, 145, false) == '\uE123',
                "unwarmed player in freezing biome sees cool snowflake");
        check(ClimateArmorModule.isWarmCoatTag("traveler_coat"), "traveler_coat is warm coat");
        check(ClimateArmorModule.isWarmCoatTag("warm_coat"), "warm_coat is warm coat");
        check(!ClimateArmorModule.isWarmCoatTag("swim_trunks"), "swim_trunks is not warm coat");

        // 2. Villager night curfew & city boundary leash
        check(SultanateModule.isVillagerNightCurfew(13000L, false), "13000 is night curfew");
        check(SultanateModule.isVillagerNightCurfew(6000L, true), "storm triggers shelter curfew");
        check(!SultanateModule.isVillagerNightCurfew(6000L, false), "clear day has no curfew");

        check(SultanateModule.shouldReturnVillagerHome(true, false, 15, 5.0),
                "night + outdoors (skyLight 15) must return inside");
        check(!SultanateModule.shouldReturnVillagerHome(true, false, 4, 2.0),
                "night + indoors under roof (skyLight 4) stays home");
        check(!SultanateModule.shouldReturnVillagerHome(false, false, 15, 5.0),
                "daytime inside city can walk freely");
        check(SultanateModule.shouldReturnVillagerHome(false, true, 15, 45.0),
                "wandered outside city chunks must return to city");

        System.out.println("PASS: Warm Coat HUD/warmth fix and Villager night shelter & city leash");
    }
}
