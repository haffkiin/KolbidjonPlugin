package com.novisvet.kolbidjon;

public final class ArmorWeightHudCheck {

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        // 1. Naked player gets empty glyph bar
        check("".equals(ClimateArmorModule.buildWeightHudGlyphs(0)),
                "zero weight should return empty glyph bar");

        // 2. Light / Medium / Heavy glyph bars start with +101px offset (\uE110) and contain 10 icons + 9 negative-space strides (\uE111)
        String light = ClimateArmorModule.buildWeightHudGlyphs(3);
        check(light.startsWith("\uE110"), "must start with right-side offset glyph");
        check(light.length() == 1 + 10 + 9, "must be 1 offset + 10 icons + 9 strides, got " + light.length());
        check(light.indexOf('\uE102') >= 0 || light.indexOf('\uE101') >= 0, "light tier uses light glyphs");
        check(light.indexOf('\uE100') >= 0, "partial weight includes empty icons");

        String med = ClimateArmorModule.buildWeightHudGlyphs(6);
        check(med.length() == 20, "medium bar length 20");
        check(med.indexOf('\uE104') >= 0 || med.indexOf('\uE103') >= 0, "medium tier uses medium glyphs");

        String heavyFull = ClimateArmorModule.buildWeightHudGlyphs(16);
        check(heavyFull.length() == 20, "max heavy bar length 20");
        check(heavyFull.indexOf('\uE106') >= 0 && heavyFull.indexOf('\uE100') < 0,
                "16/16 weight fills all 10 heavy icons with no empty icons");

        // 3. Climate text warning helper still works cleanly
        check("".equals(ClimateArmorModule.formatClimateWarning(0, 0, false)), "no warning when mild");
        check(ClimateArmorModule.formatClimateWarning(65, 0, false).contains("65%"), "heat warning");
        check(ClimateArmorModule.formatClimateWarning(0, 60, false).contains("60%"), "cold warning");
        check(ClimateArmorModule.formatClimateWarning(0, 0, true).contains("тянет ко дну"), "sinking warning");
        check(!ClimateArmorModule.shouldApplyWaterDrag(12, false), "water drag disabled when flag is false");
        check(ClimateArmorModule.shouldApplyWaterDrag(12, true), "water drag applies when flag is true and weight>=5");
        check(!ClimateArmorModule.shouldApplyWaterDrag(4, true), "light armor never sinks");

        System.out.println("PASS: ArmorWeightHud 10-icon vanilla glyph bar & climate warnings");
    }
}
