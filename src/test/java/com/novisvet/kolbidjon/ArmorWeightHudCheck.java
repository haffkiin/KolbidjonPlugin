package com.novisvet.kolbidjon;

public final class ArmorWeightHudCheck {

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        // 1. Naked player without climate warning gets empty string (no HUD clutter)
        check("".equals(ClimateArmorModule.formatArmorWeightBar(0, 0, 0, false)),
                "zero weight and no climate should return empty bar");

        // 2. Light / Medium / Heavy categories
        String light = ClimateArmorModule.formatArmorWeightBar(3, 0, 0, false);
        check(light.contains("3/16") && light.contains("Лёгкая"), "light weight label, got: " + light);

        String medium = ClimateArmorModule.formatArmorWeightBar(8, 0, 0, false);
        check(medium.contains("8/16") && medium.contains("Средняя"), "medium weight label, got: " + medium);

        String heavy = ClimateArmorModule.formatArmorWeightBar(12, 0, 0, false);
        check(heavy.contains("12/16") && heavy.contains("Тяжёлая"), "heavy weight label, got: " + heavy);

        // 3. Combined with sinking, heat, and cold without flickering
        String sinking = ClimateArmorModule.formatArmorWeightBar(8, 0, 0, true);
        check(sinking.contains("8/16") && sinking.contains("Тянет ко дну"), "sinking combined, got: " + sinking);

        String hot = ClimateArmorModule.formatArmorWeightBar(10, 65, 0, false);
        check(hot.contains("10/16") && hot.contains("65%"), "heat combined, got: " + hot);

        String coldOnly = ClimateArmorModule.formatArmorWeightBar(0, 0, 60, false);
        check(!coldOnly.contains("/16") && coldOnly.contains("60%"), "cold without armor shows cold, got: " + coldOnly);

        System.out.println("PASS: ArmorWeightHud light/medium/heavy categories and climate combination");
    }
}
