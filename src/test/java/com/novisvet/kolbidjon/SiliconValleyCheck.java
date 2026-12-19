package com.novisvet.kolbidjon;

import org.bukkit.Material;

public final class SiliconValleyCheck {

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        // 1. Roles and metadata
        require(SiliconValleyModule.WorkerRole.values().length == 4,
                "Must have 4 baby villager worker roles");
        require(SiliconValleyModule.WorkerRole.fromKey("sysadmin") == SiliconValleyModule.WorkerRole.SYSADMIN,
                "fromKey must resolve sysadmin");
        require(SiliconValleyModule.WorkerRole.fromKey("cryo") == SiliconValleyModule.WorkerRole.CRYO_TECH,
                "fromKey must resolve cryo alias");
        require(SiliconValleyModule.WorkerRole.fromKey("miner") == SiliconValleyModule.WorkerRole.CRYPTO_MINER,
                "fromKey must resolve miner alias");
        require(SiliconValleyModule.WorkerRole.fromKey("meme") == SiliconValleyModule.WorkerRole.MEME_DEV,
                "fromKey must resolve meme alias");
        require(SiliconValleyModule.WorkerRole.fromKey("unknown") == null,
                "Unknown role key must return null");

        // 2. All requested memes must exist and be detectable
        require(SiliconValleyModule.MemeId.values().length == 5,
                "Must include 5 memes: 67, golda, koch, panther, kolbidjon");
        require(SiliconValleyModule.matchChatMeme("67 six seveeen!") == SiliconValleyModule.MemeId.SIX_SEVEN,
                "Must detect '67 six seveeen'");
        require(SiliconValleyModule.matchChatMeme("сикс севен бро") == SiliconValleyModule.MemeId.SIX_SEVEN,
                "Must detect Russian 'сикс севен'");
        require(SiliconValleyModule.matchChatMeme("где моя голда?") == SiliconValleyModule.MemeId.GOLDA,
                "Must detect 'голда'");
        require(SiliconValleyModule.matchChatMeme("Коч братан, погнали") == SiliconValleyModule.MemeId.KOCH_BRATAN,
                "Must detect 'коч братан'");
        require(SiliconValleyModule.matchChatMeme("тихая пантера в серверной") == SiliconValleyModule.MemeId.PANTHER,
                "Must detect 'пантера'");
        require(SiliconValleyModule.matchChatMeme("спроси у Колбиджона") == SiliconValleyModule.MemeId.KOLBIDJON,
                "Must detect 'Колбиджон'");
        require(SiliconValleyModule.matchChatMeme("обычное сообщение о пшенице") == null,
                "Normal message must not trigger meme detector");
        require(SiliconValleyModule.matchChatMeme("у меня 670 булыжника") == null,
                "670 must not falsely match standalone meme '67'");
        for (SiliconValleyModule.MemeId meme : SiliconValleyModule.MemeId.values()) {
            String phrase = SiliconValleyModule.pickMemePhrase(meme, 0);
            String phrase2 = SiliconValleyModule.pickMemePhrase(meme, 1);
            require(phrase != null && !phrase.isBlank(), "Meme phrase must not be blank for " + meme);
            require(phrase2 != null && !phrase2.isBlank(), "Second meme phrase must not be blank for " + meme);
        }

        // 3. Temperature, cooling, overheat, 67 sweet spot, Panther mode
        double hotTemp = SiliconValleyModule.computeTemperature(2, 10, 0, 0, 0.0);
        double cooledTemp = SiliconValleyModule.computeTemperature(2, 10, 8, 2, 0.0);
        require(hotTemp > 85.0 && SiliconValleyModule.isOverheated(hotTemp),
                "Uncooled tier 2 DC with 10 racks must overheat, got " + hotTemp);
        require(cooledTemp < hotTemp && !SiliconValleyModule.isOverheated(cooledTemp),
                "Ice cooling and cryo baby villagers must cool DC down, got " + cooledTemp);
        double minClamped = SiliconValleyModule.computeTemperature(1, 0, 50, 10, 0.0);
        double maxClamped = SiliconValleyModule.computeTemperature(3, 50, 0, 0, 40.0);
        require(minClamped >= 22.0 && maxClamped <= 120.0,
                "Temperature must stay clamped within [22, 120], got " + minClamped + " / " + maxClamped);

        require(SiliconValleyModule.isSixSevenSweetSpot(67.0), "67C must trigger SIX SEVEEEN sweet spot");
        require(SiliconValleyModule.isSixSevenSweetSpot(66.2), "66.2C must be in 67 sweet spot");
        require(!SiliconValleyModule.isSixSevenSweetSpot(75.0), "75C must not be in 67 sweet spot");

        require(SiliconValleyModule.isPantherMode(48.0, 4), "Cold DC with >=3 cooling must activate Panther mode");
        require(!SiliconValleyModule.isPantherMode(48.0, 1), "Panther mode requires cooling blocks >= 3");
        require(!SiliconValleyModule.isPantherMode(62.0, 5), "Panther mode requires temp <= 55C");

        // 4. Hashrate & Golda production
        double baseHr = SiliconValleyModule.computeHashrate(1, 4, 0, 0, 72.0, 1.0, 0, false);
        double boostedHr = SiliconValleyModule.computeHashrate(1, 4, 3, 1, 67.0, 1.25, 2, true);
        double overheatedHr = SiliconValleyModule.computeHashrate(1, 4, 0, 0, 92.0, 1.0, 0, false);
        double throttledHr = SiliconValleyModule.computeHashrate(1, 4, 0, 0, 105.0, 1.0, 0, false);
        require(baseHr > 0.0, "Base hashrate must be positive");
        require(boostedHr > baseHr * 2.0, "Workers + 67C + Kolbidjon chips + hype must strongly boost hashrate");
        require(overheatedHr < baseHr, "Overheat (>=85C) must reduce hashrate");
        require(throttledHr < overheatedHr, "Severe throttle (>=100C) must reduce hashrate even further");

        double normalGolda = SiliconValleyModule.computeGoldaPerInterval(baseHr, 0, 72.0, 60.0);
        double minerGolda = SiliconValleyModule.computeGoldaPerInterval(baseHr, 2, 72.0, 60.0);
        double sixSevenGolda = SiliconValleyModule.computeGoldaPerInterval(baseHr, 0, 67.0, 60.0);
        require(minerGolda > normalGolda, "Crypto miner baby villagers must increase Golda output");
        require(sixSevenGolda > normalGolda, "67C sweet spot must boost Golda output");
        require(SiliconValleyModule.computeGoldaPerInterval(0.0, 2, 67.0, 60.0) == 0.0,
                "Zero hashrate must yield zero Golda");

        // 5. Economy, upgrades, caps, worker levels
        require(SiliconValleyModule.computeEmeraldValue(0.0, 10) == 0, "0 Golda -> 0 emeralds");
        require(SiliconValleyModule.computeEmeraldValue(67.0, 10) == 6, "67 Golda at 10:1 -> 6 emeralds");
        require(SiliconValleyModule.computeEmeraldValue(50.0, 10) == 5, "50 Golda at 10:1 -> 5 emeralds");

        require(SiliconValleyModule.tierUpgradeCostGolda(1) == 67, "Tier 1->2 must cost 67 Golda");
        require(SiliconValleyModule.tierUpgradeCostGolda(2) > SiliconValleyModule.tierUpgradeCostGolda(1),
                "Tier 2->3 must cost more Golda than 1->2");
        require(SiliconValleyModule.maxWorkersForTier(1) == 3, "Tier 1 max baby workers = 3");
        require(SiliconValleyModule.maxWorkersForTier(2) == 6, "Tier 2 max baby workers = 6");
        require(SiliconValleyModule.maxWorkersForTier(3) == 10, "Tier 3 max baby workers = 10");

        require(SiliconValleyModule.workerHireCostEmeralds(0) == 8, "First hired baby worker costs 8 emeralds");
        require(SiliconValleyModule.workerHireCostEmeralds(3) > SiliconValleyModule.workerHireCostEmeralds(0),
                "Worker hire cost scales upward");

        require(SiliconValleyModule.workerLevelFromXp(0) == 1, "0 XP -> Lv 1");
        require(SiliconValleyModule.workerLevelFromXp(20) == 2, "20 XP -> Lv 2");
        require(SiliconValleyModule.workerLevelFromXp(55) == 3, "55 XP -> Lv 3");
        require(SiliconValleyModule.workerLevelFromXp(110) == 4, "110 XP -> Lv 4");
        require(SiliconValleyModule.workerLevelFromXp(250) == 5, "250 XP -> Lv 5 (capped)");
        require(SiliconValleyModule.workerLevelBonus(5) > SiliconValleyModule.workerLevelBonus(1),
                "Higher worker level must grant higher bonus");

        // 6. Campus naming & proximity validation
        require(SiliconValleyModule.validateCampusName("Кремний-1") != null, "Valid Russian campus name accepted");
        require(SiliconValleyModule.validateCampusName("SixSevenLab") != null, "Valid Latin campus name accepted");
        require(SiliconValleyModule.validateCampusName("a") == null, "1-char campus name must be rejected");
        require(SiliconValleyModule.validateCampusName("   ") == null, "Blank campus name must be rejected");
        String stripped = SiliconValleyModule.validateCampusName("§6§lMega§kDC");
        require(stripped != null && !stripped.contains("§"), "Color/obfuscation codes must be stripped from name");

        require(SiliconValleyModule.isTooCloseToOtherDc(100, 64, 100, 110, 64, 108, 18),
                "DCs within 18 blocks must be rejected as too close");
        require(!SiliconValleyModule.isTooCloseToOtherDc(100, 64, 100, 130, 64, 100, 18),
                "DCs 30 blocks apart must be allowed");

        // 7. Block/item classifiers
        require(SiliconValleyModule.isCoolingBlock(Material.PACKED_ICE), "PACKED_ICE counts as cooling");
        require(SiliconValleyModule.isCoolingBlock(Material.BLUE_ICE), "BLUE_ICE counts as cooling");
        require(!SiliconValleyModule.isCoolingBlock(Material.COBBLESTONE), "COBBLESTONE is not cooling");

        require(SiliconValleyModule.isRackBlock(Material.OBSERVER), "OBSERVER counts as rack");
        require(SiliconValleyModule.isRackBlock(Material.IRON_BLOCK), "IRON_BLOCK counts as rack");
        require(SiliconValleyModule.isRackBlock(Material.REDSTONE_LAMP), "REDSTONE_LAMP counts as rack");
        require(!SiliconValleyModule.isRackBlock(Material.DIRT), "DIRT is not a rack");

        require(SiliconValleyModule.isFeedItem(Material.COOKIE), "COOKIE feeds baby workers");
        require(SiliconValleyModule.isFeedItem(Material.GOLDEN_CARROT), "GOLDEN_CARROT feeds baby workers");
        require(!SiliconValleyModule.isFeedItem(Material.ROTTEN_FLESH), "ROTTEN_FLESH does not feed baby workers");

        // 8. Worker display name includes role and level
        String label = SiliconValleyModule.workerDisplayName("Пашка", SiliconValleyModule.WorkerRole.CRYPTO_MINER, 3);
        require(label.contains("Пашка") && label.contains("Майнер Голды") && label.contains("3"),
                "Display name must include worker name, role and level: " + label);

        System.out.println("PASS: SiliconValleyCheck (roles, 5 memes, 67C sweet spot, Panther mode, overheat/cooling, hashrate, Golda, worker XP, validation)");
    }
}
