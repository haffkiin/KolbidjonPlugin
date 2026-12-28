package com.novisvet.kolbidjon;

public final class CityDistrictCheck {

    private static void check(boolean good, String message) {
        if (!good) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        // 1. YAML chunk key normalization
        check("world_12_-3".equals(CityDistrictModule.normalizeChunkKeyForYaml("world:12:-3")),
                "colon chunk key should normalize to underscores");
        check("world_nether_0_5".equals(CityDistrictModule.normalizeChunkKeyForYaml("world.nether:0:5")),
                "dots and colons should normalize cleanly");
        check("".equals(CityDistrictModule.normalizeChunkKeyForYaml(null)),
                "null chunk key should normalize to empty string");

        // 2. District alias parsing (English + Russian) & Russian display names
        check(CityDistrictModule.DISTRICT_RESIDENTIAL.equals(CityDistrictModule.parseDistrictAlias("residential")), "residential EN");
        check(CityDistrictModule.DISTRICT_RESIDENTIAL.equals(CityDistrictModule.parseDistrictAlias("жилой")), "residential RU");
        check(CityDistrictModule.DISTRICT_FARM.equals(CityDistrictModule.parseDistrictAlias("ферма")), "farm RU");
        check(CityDistrictModule.DISTRICT_MARKET.equals(CityDistrictModule.parseDistrictAlias("рынок")), "market RU");
        check(CityDistrictModule.DISTRICT_WORKSHOP.equals(CityDistrictModule.parseDistrictAlias("мастерская")), "workshop RU");
        check(CityDistrictModule.DISTRICT_FORT.equals(CityDistrictModule.parseDistrictAlias("крепость")), "fort RU");
        check(CityDistrictModule.DISTRICT_PARK.equals(CityDistrictModule.parseDistrictAlias("парк")), "park RU");
        check(CityDistrictModule.DISTRICT_NONE.equals(CityDistrictModule.parseDistrictAlias("сброс")), "clear RU");
        check(CityDistrictModule.parseDistrictAlias("unknown_type") == null, "unknown alias returns null");

        check("Жилой квартал".equals(CityDistrictModule.districtDisplayName("residential")), "residential display name");
        check("Ферма".equals(CityDistrictModule.districtDisplayName("farm")), "farm display name");
        check("Базар".equals(CityDistrictModule.districtDisplayName("market")), "market display name");
        check("Мастерская".equals(CityDistrictModule.districtDisplayName("workshop")), "workshop display name");
        check("Крепость".equals(CityDistrictModule.districtDisplayName("fort")), "fort display name");
        check("Парк".equals(CityDistrictModule.districtDisplayName("park")), "park display name");
        check("Обычный чанк".equals(CityDistrictModule.districtDisplayName("none")), "none display name");

        // 3. Bonus villager cap (+2 per residential chunk)
        check(CityDistrictModule.calculateBonusVillagerCap(0) == 0, "0 residential -> 0 bonus cap");
        check(CityDistrictModule.calculateBonusVillagerCap(3) == 6, "3 residential -> +6 bonus cap");
        check(CityDistrictModule.calculateBonusVillagerCap(-2) == 0, "negative residential clamped to 0");

        // 4. District income bonus (market +3, farm +2, residential +1)
        check(CityDistrictModule.calculateDistrictIncomeBonus(0, 0, 0) == 0, "no districts -> 0 income");
        check(CityDistrictModule.calculateDistrictIncomeBonus(2, 3, 4) == 16, "2*3 + 3*2 + 4*1 = 16");
        check(CityDistrictModule.calculateDistrictIncomeBonus(-1, 1, -3) == 2, "negatives clamped to 0");

        // 5. Guard cap (1 + fortChunks, max 6)
        check(CityDistrictModule.calculateGuardCap(0) == 1, "0 forts -> 1 guard");
        check(CityDistrictModule.calculateGuardCap(2) == 3, "2 forts -> 3 guards");
        check(CityDistrictModule.calculateGuardCap(10) == 6, "guard cap maxed at 6");

        // 6. City happiness math (0..100)
        int baseHappiness = CityDistrictModule.calculateHappiness(0, 0, 0, 10, 0);
        check(baseHappiness == 45, "empty city starts at 45% happiness, got " + baseHappiness);

        int midHappiness = CityDistrictModule.calculateHappiness(3, 1, 5, 10, 24);
        // 45 + 15 + 5 + 5 + 4 = 74
        check(midHappiness == 74, "developing city happiness should be 74, got " + midHappiness);

        int highHappiness = CityDistrictModule.calculateHappiness(4, 1, 8, 10, 36);
        // 45 + 20 + 5 + 8 + 6 = 84
        check(highHappiness == 84 && highHappiness >= 75, "thriving city unlocks >=75% speed bonus, got " + highHappiness);

        int maxHappiness = CityDistrictModule.calculateHappiness(6, 5, 25, 20, 500);
        check(maxHappiness == 100, "happiness clamped at 100, got " + maxHappiness);

        int clampedLow = CityDistrictModule.calculateHappiness(-3, -2, -5, 0, -100);
        check(clampedLow == 45, "negative inputs safely clamped to base 45, got " + clampedLow);

        // 6b. New transparent HappinessBreakdown contract
        CityDistrictModule.HappinessBreakdown bd = CityDistrictModule.calculateHappinessBreakdown(3, 1, 6, 8, 30, true, 0);
        check(bd.total() == 85 && bd.housing() == 15 && bd.civic() == 5,
                "HappinessBreakdown should compute 40+15+15+5+5+5=85, got " + bd.total());
        check("§6Золотой век".equals(CityDistrictModule.happinessTierLabel(bd.total())), "85% -> Golden Age tier");

        // 7. Monster spawn protection in/near cities and bright light
        check(CityDistrictModule.shouldBlockMonsterSpawn(true, 0), "block monster inside/near city even in dark");
        check(CityDistrictModule.shouldBlockMonsterSpawn(false, 8), "block monster in bright block light (>=8)");
        check(CityDistrictModule.shouldBlockMonsterSpawn(false, 14), "block monster next to torches");
        check(!CityDistrictModule.shouldBlockMonsterSpawn(false, 0), "allow monster in dark wilderness");
        check(!CityDistrictModule.shouldBlockMonsterSpawn(false, 7), "allow monster in dim wilderness (<8)");

        System.out.printf("PASS: districts YAML normalization, aliases, villager cap, income bonus, guard cap, happiness (%d -> %d -> %d)%n",
                baseHappiness, midHappiness, maxHappiness);
    }
}
