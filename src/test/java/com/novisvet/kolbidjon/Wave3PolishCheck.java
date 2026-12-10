package com.novisvet.kolbidjon;

import java.util.Arrays;

public final class Wave3PolishCheck {

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        // 1. City chat/tab tag formatting
        check("§b[♛Ереван] §f".equals(SultanateModule.formatCityChatTag("§b", "Ереван", true)),
                "ruler tag should include crown");
        check("§6[Каир] §f".equals(SultanateModule.formatCityChatTag("§6", "Каир", false)),
                "member tag without crown");
        check("".equals(SultanateModule.formatCityChatTag("§6", "", false)),
                "empty city name yields empty tag");
        check("".equals(SultanateModule.formatCityChatTag("§6", null, true)),
                "null city name yields empty tag");
        String longTag = SultanateModule.formatCityChatTag("§a", "ОченьДлинноеНазваниеГорода", false);
        check(longTag.startsWith("§a[") && longTag.endsWith("] §f") && longTag.length() <= 20,
                "long city tag truncated cleanly, got: " + longTag);

        // 2. Raid victory reward scaling
        int r1 = SultanateModule.calculateRaidReward(1, 4);
        int r3 = SultanateModule.calculateRaidReward(3, 4);
        int r5 = SultanateModule.calculateRaidReward(5, 4);
        check(r1 == 12, "level 1 raid reward = 12, got " + r1);
        check(r3 == 20, "level 3 raid reward = 20, got " + r3);
        check(r5 == 28, "level 5 raid reward = 28, got " + r5);
        check(r1 < r3 && r3 < r5, "raid reward scales with city level");

        // 3. Border particle RGB mapping for all city color codes
        check(Arrays.equals(new int[]{255, 170, 0}, CityDistrictModule.rgbForColorCode("§6")), "gold RGB");
        check(Arrays.equals(new int[]{85, 255, 255}, CityDistrictModule.rgbForColorCode("§b")), "aqua RGB");
        check(Arrays.equals(new int[]{85, 255, 85}, CityDistrictModule.rgbForColorCode("§a")), "green RGB");
        check(Arrays.equals(new int[]{170, 0, 170}, CityDistrictModule.rgbForColorCode("§5")), "purple RGB");
        check(Arrays.equals(new int[]{255, 170, 0}, CityDistrictModule.rgbForColorCode(null)), "null defaults to gold");

        // 4. Outer perimeter edge check for chunk borders
        check(CityDistrictModule.isOuterEdge(false), "edge bordering non-owned chunk is outer");
        check(!CityDistrictModule.isOuterEdge(true), "edge bordering owned chunk is inner");

        System.out.println("PASS: Wave 3 city tags, raid reward scaling, border RGB palette, perimeter edge logic");
    }
}
