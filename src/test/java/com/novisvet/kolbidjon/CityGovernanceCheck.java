package com.novisvet.kolbidjon;

import java.util.HashSet;
import java.util.Set;

public final class CityGovernanceCheck {

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        // 1. All 6 city types are complete and distinct
        CityGovernance.CityType[] types = CityGovernance.CityType.values();
        check(types.length == 6, "expected 6 city types, got " + types.length);
        Set<String> ids = new HashSet<>();
        for (CityGovernance.CityType t : types) {
            check(ids.add(t.getId()), "duplicate type id: " + t.getId());
            check(t.getDisplayName() != null && !t.getDisplayName().isBlank(), "blank displayName for " + t);
            check(t.getRulerTitle() != null && !t.getRulerTitle().isBlank(), "blank rulerTitle for " + t);
            check(t.getGuardLabel() != null && !t.getGuardLabel().isBlank(), "blank guardLabel for " + t);
            check(t.getLevelTitles().size() == 5, "expected 5 level titles for " + t);
            check(t.getCitizenNames().size() >= 12, "expected >=12 cultural names for " + t);
            check(t.getGreetings().size() >= 3, "expected >=3 greetings for " + t);
            check(t.getIcon() != null, "null icon for " + t);
        }

        // 2. Alias parsing (EN + RU)
        check(CityGovernance.parseType("sultanate") == CityGovernance.CityType.SULTANATE, "sultanate EN");
        check(CityGovernance.parseType("султанат") == CityGovernance.CityType.SULTANATE, "sultanate RU");
        check(CityGovernance.parseType("kingdom") == CityGovernance.CityType.KINGDOM, "kingdom EN");
        check(CityGovernance.parseType("княжество") == CityGovernance.CityType.KINGDOM, "kingdom RU");
        check(CityGovernance.parseType("republic") == CityGovernance.CityType.REPUBLIC, "republic EN");
        check(CityGovernance.parseType("республика") == CityGovernance.CityType.REPUBLIC, "republic RU");
        check(CityGovernance.parseType("free_city") == CityGovernance.CityType.FREE_CITY, "free_city EN");
        check(CityGovernance.parseType("вольный город") == CityGovernance.CityType.FREE_CITY, "free_city RU");
        check(CityGovernance.parseType("citadel") == CityGovernance.CityType.CITADEL, "citadel EN");
        check(CityGovernance.parseType("цитадель") == CityGovernance.CityType.CITADEL, "citadel RU");
        check(CityGovernance.parseType("empire") == CityGovernance.CityType.EMPIRE, "empire EN");
        check(CityGovernance.parseType("империя") == CityGovernance.CityType.EMPIRE, "empire RU");
        check(CityGovernance.parseType("unknown_gov") == null, "unknown returns null");
        check(CityGovernance.fromStored(null) == CityGovernance.CityType.SULTANATE, "legacy null falls back to SULTANATE");

        // 3. Color parsing and text sanitization
        check("§b".equals(CityGovernance.parseColor("aqua").code()), "aqua color");
        check("§a".equals(CityGovernance.parseColor("зелёный").code()), "green RU color");
        check(CityGovernance.parseColor("rainbow") == null, "invalid color returns null");
        check("Княжество".equals(CityGovernance.sanitizeCustomText("§4§lКняжество\n", 24)), "strips color codes and newlines");
        check(CityGovernance.sanitizeCustomText("1234567890", 5).length() == 5, "truncates to maxLen");

        // 4. Balanced bonuses per city type
        check(CityGovernance.applyIncomeBonus(CityGovernance.CityType.SULTANATE, 20) == 23, "Sultanate +15% income");
        check(CityGovernance.applyIncomeBonus(CityGovernance.CityType.KINGDOM, 20) == 20, "Kingdom normal income");

        check(CityGovernance.applyDistrictDiscount(CityGovernance.CityType.SULTANATE, CityDistrictModule.DISTRICT_MARKET, 12) == 9, "Sultanate -25% market");
        check(CityGovernance.applyDistrictDiscount(CityGovernance.CityType.KINGDOM, CityDistrictModule.DISTRICT_FARM, 12) == 9, "Kingdom -25% farm");
        check(CityGovernance.applyDistrictDiscount(CityGovernance.CityType.CITADEL, CityDistrictModule.DISTRICT_FORT, 12) == 9, "Citadel -25% fort");
        check(CityGovernance.applyDistrictDiscount(CityGovernance.CityType.REPUBLIC, CityDistrictModule.DISTRICT_FORT, 12) == 12, "Republic normal fort");

        check(CityGovernance.applyQuestRewardBonus(CityGovernance.CityType.KINGDOM, 16) == 20, "Kingdom +25% quest reward");
        check(CityGovernance.applyRecruitDiscount(CityGovernance.CityType.FREE_CITY, 15) == 12, "Free City -20% recruit");
        check(CityGovernance.hasFreeVisits(CityGovernance.CityType.FREE_CITY), "Free City free visits");
        check(!CityGovernance.hasFreeVisits(CityGovernance.CityType.EMPIRE), "Empire normal visits");

        check(CityGovernance.getBonusHappiness(CityGovernance.CityType.REPUBLIC) == 10, "Republic +10% happiness");
        check(CityGovernance.getBonusVillagerCap(CityGovernance.CityType.REPUBLIC) == 2, "Republic +2 villager cap");
        check(CityGovernance.getBonusGuardCap(CityGovernance.CityType.CITADEL) == 1, "Citadel +1 guard cap");
        check(CityGovernance.getGuardDamage(CityGovernance.CityType.CITADEL) == 6.0, "Citadel 6.0 guard dmg");
        check(CityGovernance.applyChunkDiscount(CityGovernance.CityType.EMPIRE, 40) == 34, "Empire -15% chunk price");
        check(CityGovernance.getBonusMaxVassals(CityGovernance.CityType.EMPIRE) == 1, "Empire +1 vassal cap");

        System.out.println("PASS: CityGovernance 6 presets, aliases, colors, sanitization, and all type bonuses");
    }
}
