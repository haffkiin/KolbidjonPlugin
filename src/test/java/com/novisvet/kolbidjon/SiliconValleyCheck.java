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

        // 3. Weighted ice cooling scores
        require(SiliconValleyModule.coolingPowerOf(Material.ICE) == 1.0, "ICE = 1.0");
        require(SiliconValleyModule.coolingPowerOf(Material.PACKED_ICE) > SiliconValleyModule.coolingPowerOf(Material.ICE),
                "PACKED_ICE must cool better than ICE");
        require(SiliconValleyModule.coolingPowerOf(Material.BLUE_ICE) > SiliconValleyModule.coolingPowerOf(Material.PACKED_ICE),
                "BLUE_ICE must cool better than PACKED_ICE");
        require(SiliconValleyModule.coolingPowerOf(Material.COBBLESTONE) == 0.0, "COBBLESTONE = 0");

        // 4. Balanced temperature on REAL built structures (rackBlocks / 3.0 = effective racks)
        // Tier 1 built: 12 rackBlocks (=4 racks), 8 PACKED_ICE (=10.0 coolPower)
        double t1Temp = SiliconValleyModule.computeTemperature(1, 12, 10.0, 0, 0.0);
        require(t1Temp >= 58.0 && t1Temp <= 72.0 && !SiliconValleyModule.isOverheated(t1Temp),
                "Starter Tier 1 DC must start balanced (~66C) and NOT overheat, got " + t1Temp);

        // Tier 2 built: 16 rackBlocks (=5.33 racks), 12 BLUE_ICE (=21.0 coolPower)
        double t2NoCryo = SiliconValleyModule.computeTemperature(2, 16, 21.0, 0, 0.0);
        double t2WithCryo = SiliconValleyModule.computeTemperature(2, 16, 21.0, 1, 0.0);
        require(!SiliconValleyModule.isOverheated(t2NoCryo),
                "Tier 2 DC with built blue ice must NOT immediately overheat, got " + t2NoCryo);
        require(t2WithCryo < t2NoCryo, "Adding cryo worker must cool Tier 2 DC, got " + t2WithCryo);

        // Tier 3 built: 25 rackBlocks (=8.33 racks), 12 BLUE_ICE (=21.0 coolPower) — HOT without expansion!
        double t3Bare = SiliconValleyModule.computeTemperature(3, 25, 21.0, 0, 0.0);
        double t3Engineered = SiliconValleyModule.computeTemperature(3, 25, 35.0, 5, 0.0);
        require(SiliconValleyModule.isOverheated(t3Bare),
                "Tier 3 DC without extra cooling/cryo workers must overheat, got " + t3Bare);
        require(!SiliconValleyModule.isOverheated(t3Engineered),
                "Tier 3 DC WITH extra blue ice + 5 cryo workers must run cool, got " + t3Engineered);

        double minClamped = SiliconValleyModule.computeTemperature(1, 0, 200.0, 10, 0.0);
        double maxClamped = SiliconValleyModule.computeTemperature(3, 150, 0.0, 0, 40.0);
        require(minClamped >= 22.0 && maxClamped <= 120.0,
                "Temperature must stay clamped within [22, 120], got " + minClamped + " / " + maxClamped);

        require(SiliconValleyModule.isSixSevenSweetSpot(67.0), "67C must trigger SIX SEVEEEN sweet spot");
        require(SiliconValleyModule.isSixSevenSweetSpot(66.2), "66.2C must be in 67 sweet spot");
        require(!SiliconValleyModule.isSixSevenSweetSpot(75.0), "75C must not be in 67 sweet spot");

        require(SiliconValleyModule.isPantherMode(48.0, 4), "Cold DC with >=3 cooling must activate Panther mode");
        require(!SiliconValleyModule.isPantherMode(48.0, 1), "Panther mode requires cooling blocks >= 3");
        require(!SiliconValleyModule.isPantherMode(62.0, 5), "Panther mode requires temp <= 55C");

        // 5. Fuel system (no pure free money from air)
        require(SiliconValleyModule.fuelSecondsFor(Material.REDSTONE, null) == 120, "REDSTONE = 120s fuel");
        require(SiliconValleyModule.fuelSecondsFor(Material.COAL, null) == 180, "COAL = 180s fuel");
        require(SiliconValleyModule.fuelSecondsFor(Material.COAL_BLOCK, null) == 1500, "COAL_BLOCK = 1500s fuel");
        require(SiliconValleyModule.fuelSecondsFor(Material.REDSTONE_BLOCK, null) == 1080, "REDSTONE_BLOCK = 1080s fuel");
        require(SiliconValleyModule.fuelSecondsFor(Material.COPPER_INGOT, null) == 240, "COPPER_INGOT = 240s fuel");
        require(SiliconValleyModule.fuelSecondsFor(Material.QUARTZ, "silicon_chip") == 720, "silicon_chip = 720s fuel");
        require(SiliconValleyModule.fuelSecondsFor(Material.DIRT, null) == 0, "DIRT = 0s fuel");

        double poweredHr = SiliconValleyModule.computeHashrate(1, 12, 1, 1, 67.0, 1.0, 0, false, true);
        double unpoweredHr = SiliconValleyModule.computeHashrate(1, 12, 1, 1, 67.0, 1.0, 0, false, false);
        require(unpoweredHr < poweredHr * 0.20,
                "Unpowered DC must throttle severely (0.15x sleep mode): " + unpoweredHr + " vs " + poweredHr);

        // 6. Hashrate & balanced Golda production
        double baseHr = SiliconValleyModule.computeHashrate(1, 12, 0, 0, 72.0, 1.0, 0, false, true);
        double boostedHr = SiliconValleyModule.computeHashrate(1, 12, 3, 1, 67.0, 1.25, 2, true, true);
        double overheatedHr = SiliconValleyModule.computeHashrate(1, 12, 0, 0, 92.0, 1.0, 0, false, true);
        double throttledHr = SiliconValleyModule.computeHashrate(1, 12, 0, 0, 105.0, 1.0, 0, false, true);
        require(baseHr > 0.0, "Base hashrate must be positive");
        require(boostedHr > baseHr * 2.0, "Workers + 67C + Kolbidjon chips + hype must strongly boost hashrate");
        require(overheatedHr < baseHr, "Overheat (>=85C) must reduce hashrate");
        require(throttledHr < overheatedHr, "Severe throttle (>=100C) must reduce hashrate even further");

        double normalGolda = SiliconValleyModule.computeGoldaPerInterval(baseHr, 0, 72.0, 60.0);
        double minerGolda = SiliconValleyModule.computeGoldaPerInterval(baseHr, 2, 72.0, 60.0);
        double sixSevenGolda = SiliconValleyModule.computeGoldaPerInterval(baseHr, 0, 67.0, 60.0);
        require(minerGolda > normalGolda, "Crypto miner baby villagers must increase Golda output");
        require(sixSevenGolda > normalGolda, "67C sweet spot must boost Golda output");
        require(normalGolda > 0.5 && normalGolda < 2.0,
                "Balanced starter Golda/min should stay modest (0.5..2.0), got " + normalGolda);
        require(SiliconValleyModule.computeGoldaPerInterval(0.0, 2, 67.0, 60.0) == 0.0,
                "Zero hashrate must yield zero Golda");

        // 7. Balanced economy: 20:1 exchange, daily emerald cap, upgrades, worker caps & levels
        require(SiliconValleyModule.computeEmeraldValue(0.0, 20) == 0, "0 Golda -> 0 emeralds");
        require(SiliconValleyModule.computeEmeraldValue(67.0, 20) == 3, "67 Golda at 20:1 -> 3 emeralds");
        require(SiliconValleyModule.computeEmeraldValue(100.0, 20) == 5, "100 Golda at 20:1 -> 5 emeralds");

        require(SiliconValleyModule.allowedEmeraldExchange(5, 10, 16) == 5, "Within daily cap");
        require(SiliconValleyModule.allowedEmeraldExchange(10, 12, 16) == 4, "Clamped to remaining daily cap");
        require(SiliconValleyModule.allowedEmeraldExchange(5, 16, 16) == 0, "Zero when daily cap reached");

        require(SiliconValleyModule.tierUpgradeCostGolda(1) == 67, "Tier 1->2 must cost 67 Golda");
        require(SiliconValleyModule.tierUpgradeCostGolda(2) > SiliconValleyModule.tierUpgradeCostGolda(1),
                "Tier 2->3 must cost more Golda than 1->2");
        require(SiliconValleyModule.tierUpgradeCostEmeralds(1) == 20, "Tier 1->2 must cost 20 emeralds");
        require(SiliconValleyModule.tierUpgradeCostEmeralds(2) == 40, "Tier 2->3 must cost 40 emeralds");
        require(SiliconValleyModule.maxWorkersForTier(1) == 3, "Tier 1 max baby workers = 3");
        require(SiliconValleyModule.maxWorkersForTier(2) == 6, "Tier 2 max baby workers = 6");
        require(SiliconValleyModule.maxWorkersForTier(3) == 10, "Tier 3 max baby workers = 10");

        require(SiliconValleyModule.workerHireCostEmeralds(0) == 10, "First hired baby worker costs 10 emeralds");
        require(SiliconValleyModule.workerHireCostEmeralds(3) > SiliconValleyModule.workerHireCostEmeralds(0),
                "Worker hire cost scales upward");

        require(SiliconValleyModule.workerLevelFromXp(0) == 1, "0 XP -> Lv 1");
        require(SiliconValleyModule.workerLevelFromXp(20) == 2, "20 XP -> Lv 2");
        require(SiliconValleyModule.workerLevelFromXp(55) == 3, "55 XP -> Lv 3");
        require(SiliconValleyModule.workerLevelFromXp(110) == 4, "110 XP -> Lv 4");
        require(SiliconValleyModule.workerLevelFromXp(250) == 5, "250 XP -> Lv 5 (capped)");
        require(SiliconValleyModule.workerLevelBonus(5) > SiliconValleyModule.workerLevelBonus(1),
                "Higher worker level must grant higher bonus");

        // 8. Paid-first-DC policy & non-free-dupe protection check & naming/proximity
        require(!SiliconValleyModule.DEFAULT_FIRST_DC_FREE, "First DC must be paid by default");
        require(SiliconValleyModule.canClaimFreeDc(false, true), "Explicit config first-dc-free=true allows 1st free DC");
        require(!SiliconValleyModule.canClaimFreeDc(true, true), "Rebuilding after dismantle MUST NOT be free");
        require(!SiliconValleyModule.canClaimFreeDc(false, false), "Config first-dc-free=false makes 1st DC paid");

        require(SiliconValleyModule.validateCampusName("Кремний-1") != null, "Valid Russian campus name accepted");
        require(SiliconValleyModule.validateCampusName("a") == null, "1-char campus name must be rejected");
        String stripped = SiliconValleyModule.validateCampusName("§6§lMega§kDC");
        require(stripped != null && !stripped.contains("§"), "Color/obfuscation codes must be stripped");

        require(SiliconValleyModule.isTooCloseToOtherDc(100, 64, 100, 110, 64, 108, 18),
                "DCs within 18 blocks must be rejected as too close");
        require(!SiliconValleyModule.isTooCloseToOtherDc(100, 64, 100, 130, 64, 100, 18),
                "DCs 30 blocks apart must be allowed");

        // 9. Block/item classifiers & protection checks
        require(SiliconValleyModule.isProtectedBuildObstacle(Material.CHEST), "CHEST blocks DC build");
        require(SiliconValleyModule.isProtectedBuildObstacle(Material.BARREL), "BARREL blocks DC build");
        require(SiliconValleyModule.isProtectedBuildObstacle(Material.SHULKER_BOX), "SHULKER_BOX blocks DC build");
        require(!SiliconValleyModule.isProtectedBuildObstacle(Material.GRASS_BLOCK), "GRASS_BLOCK allowed");

        require(SiliconValleyModule.isCoolingBlock(Material.PACKED_ICE), "PACKED_ICE counts as cooling");
        require(SiliconValleyModule.isCoolingBlock(Material.BLUE_ICE), "BLUE_ICE counts as cooling");
        require(SiliconValleyModule.isRackBlock(Material.OBSERVER), "OBSERVER counts as rack");
        require(SiliconValleyModule.isFeedItem(Material.COOKIE), "COOKIE feeds baby workers");

        String label = SiliconValleyModule.workerDisplayName("Пашка", SiliconValleyModule.WorkerRole.CRYPTO_MINER, 3);
        require(label.contains("Пашка") && label.contains("Майнер Голды") && label.contains("3"),
                "Display name must include worker name, role and level: " + label);

        System.out.println("PASS: SiliconValleyCheck (balanced temp Tier 1-3, weighted ice, fuel, daily cap, anti-dupe, grief guard, memes)");
    }
}
