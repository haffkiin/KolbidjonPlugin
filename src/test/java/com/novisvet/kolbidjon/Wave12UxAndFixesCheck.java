package com.novisvet.kolbidjon;

import java.util.UUID;

public final class Wave12UxAndFixesCheck {

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        // 1. ActionBarManager priority & TTL suppression
        UUID p = UUID.randomUUID();
        long t0 = 10_000L;
        check(ActionBarManager.shouldAllow(p, ActionBarManager.PRIORITY_CLIMATE, t0, 1500L),
                "initial climate bar allowed");
        check(ActionBarManager.shouldAllow(p, ActionBarManager.PRIORITY_EVENT, t0 + 500L, 3000L),
                "higher-priority event overrides climate");
        check(!ActionBarManager.shouldAllow(p, ActionBarManager.PRIORITY_CLIMATE, t0 + 1500L, 1500L),
                "climate suppressed while event TTL active");
        check(ActionBarManager.shouldAllow(p, ActionBarManager.PRIORITY_EVENT, t0 + 1600L, 3000L),
                "same-priority event can replace active event");
        check(ActionBarManager.shouldAllow(p, ActionBarManager.PRIORITY_CLIMATE, t0 + 5000L, 1500L),
                "climate allowed again after event TTL expires");
        ActionBarManager.clear(p);

        // 2. Russian trading profession labels
        check("Фермер".equals(SultanateModule.russianProfessionName("FARMER")), "FARMER RU");
        check("Библиотекарь".equals(SultanateModule.russianProfessionName("LIBRARIAN")), "LIBRARIAN RU");
        check("Бронник".equals(SultanateModule.russianProfessionName("ARMORER")), "ARMORER RU");
        check("Картограф".equals(SultanateModule.russianProfessionName("CARTOGRAPHER")), "CARTOGRAPHER RU");
        check("Житель".equals(SultanateModule.russianProfessionName("NONE")), "NONE RU");
        check("Житель".equals(SultanateModule.russianProfessionName(null)), "null RU");

        // 3. Chat orders must NOT trigger on casual chat words without explicit villager/group address
        check(!SultanateModule.hasExplicitGroupAddress("построй себе дом"), "casual 'построй' is not group address");
        check(!SultanateModule.hasExplicitGroupAddress("я пошёл домой"), "casual 'домой' is not group address");
        check(SultanateModule.hasExplicitGroupAddress("стража, за мной"), "'стража' is explicit group address");
        check(SultanateModule.hasExplicitGroupAddress("рабочие, почини стену"), "'рабочие' is explicit group address");

        // 4. Economy starvation logic: no barn configured => no starvation penalty
        check(!SultanateModule.shouldApplyStarvationPenalty(false, false),
                "city without barn chest must not starve");
        check(SultanateModule.shouldApplyStarvationPenalty(true, false),
                "city with empty barn chest applies starvation");
        check(!SultanateModule.shouldApplyStarvationPenalty(true, true),
                "city with fed barn does not starve");

        // 5. Climate indoors cap: sheltered cold stops below damage threshold
        check(ClimateArmorModule.capColdForShelter(80, true) <= 40,
                "sheltered cold capped at <=40 so player does not freeze inside a house");
        check(ClimateArmorModule.capColdForShelter(80, false) == 80,
                "unsheltered cold is not capped");
        check(ClimateArmorModule.isWarmFoodTag("sacred_plov"), "sacred_plov warms player");
        check(ClimateArmorModule.isWarmFoodTag("halal_shawarma"), "halal_shawarma warms player");
        check(ClimateArmorModule.isWarmFoodTag("easter_kulich"), "easter_kulich warms player");
        check(!ClimateArmorModule.isWarmFoodTag("zamzam"), "zamzam is not hot food");

        System.out.println("PASS: Wave 1-2 ActionBar priorities, RU professions, chat-order guard, starvation fix, climate shelter cap");
    }
}
