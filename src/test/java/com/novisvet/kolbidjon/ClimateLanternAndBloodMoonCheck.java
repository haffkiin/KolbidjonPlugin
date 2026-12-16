package com.novisvet.kolbidjon;

public final class ClimateLanternAndBloodMoonCheck {

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        // 1. Thermometer glyph selection
        check(ClimateArmorModule.selectTempGlyph(0, 0, 0.8, 70, 145) == '\uE120', "temperate biome -> comfort glyph");
        check(ClimateArmorModule.selectTempGlyph(30, 0, 1.8, 70, 145) == '\uE121', "warm/desert -> warm sun glyph");
        check(ClimateArmorModule.selectTempGlyph(65, 0, 2.0, 70, 145) == '\uE122', "overheat -> hot sun glyph");
        check(ClimateArmorModule.selectTempGlyph(0, 20, 0.05, 70, 145) == '\uE123', "cold biome -> cool snowflake glyph");
        check(ClimateArmorModule.selectTempGlyph(0, 60, 0.05, 160, 145) == '\uE124', "freezing -> frost glyph");

        // 2. Combined HUD glyph bar (thermometer centered + 10 anvils over hunger)
        String tempOnly = ClimateArmorModule.buildCombinedHudGlyphs(0, '\uE123');
        check("\uE123".equals(tempOnly), "naked player gets centered thermometer only, got: " + tempOnly);

        String both = ClimateArmorModule.buildCombinedHudGlyphs(8, '\uE121');
        check(both.startsWith("\uE113\uE121\uE112"), "combined bar starts with offset + temp + gap");
        check(both.length() == 3 + 10 + 9, "combined bar length should be 22, got: " + both.length());

        // 3. Warm Lantern detection (main hand or offhand) & block-place prevention
        check(ClimateArmorModule.isHoldingWarmLantern("warm_lantern", null), "main hand warm_lantern");
        check(ClimateArmorModule.isHoldingWarmLantern(null, "warm_lantern"), "offhand warm_lantern");
        check(!ClimateArmorModule.isHoldingWarmLantern("quran", "tasbih"), "other items are not warm_lantern");
        check(ClimateArmorModule.shouldBlockLanternPlace("warm_lantern"), "warm_lantern cannot be placed on right-click");
        check(!ClimateArmorModule.shouldBlockLanternPlace(null), "normal lantern can be placed");
        check(!ClimateArmorModule.shouldBlockLanternPlace("quran"), "other items not blocked by lantern guard");

        // 4. Blood Moon scheduling & elite chance scaling
        check(BloodMoonModule.isNightTime(13500L), "13500 is night");
        check(!BloodMoonModule.isNightTime(6000L), "6000 is daytime");
        check(!BloodMoonModule.shouldTriggerBloodMoon(4, 0, 6, 9, 0.35, 0.01), "too early before min interval");
        check(BloodMoonModule.shouldTriggerBloodMoon(7, 0, 6, 9, 0.35, 0.10), "triggers on lucky roll after min interval");
        check(!BloodMoonModule.shouldTriggerBloodMoon(7, 0, 6, 9, 0.35, 0.80), "skips on high roll before max interval");
        check(BloodMoonModule.shouldTriggerBloodMoon(10, 0, 6, 9, 0.35, 0.99), "guaranteed once max interval reached");
        check(BloodMoonModule.eliteChanceDuringBloodMoon(0.05) >= 0.25, "blood moon boosts elite chance to >=25%");

        System.out.println("PASS: HUD thermometer, Warm Lantern, and Blood Moon logic verified");
    }
}
