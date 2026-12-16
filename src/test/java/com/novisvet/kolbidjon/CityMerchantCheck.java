package com.novisvet.kolbidjon;

import org.bukkit.Material;

public class CityMerchantCheck {

    public static void main(String[] args) {
        testMaterialCategoriesAndBasePrices();
        testDynamicPriceDropAndFloor();
        testCityTypeSpecialties();
        testDemandRecovery();
        testSaleAndForeignCityTax();
        testDemandLabels();
        System.out.println("CityMerchantCheck PASSED!");
    }

    private static void testMaterialCategoriesAndBasePrices() {
        assertEquals(CityMerchantModule.MarketCategory.BOOKS,
                CityMerchantModule.categoryForMaterial(Material.BOOK), "BOOK -> BOOKS");
        assertEquals(CityMerchantModule.MarketCategory.BOOKS,
                CityMerchantModule.categoryForMaterial(Material.ENCHANTED_BOOK), "ENCHANTED_BOOK -> BOOKS");
        assertEquals(CityMerchantModule.MarketCategory.FOOD,
                CityMerchantModule.categoryForMaterial(Material.BREAD), "BREAD -> FOOD");
        assertEquals(CityMerchantModule.MarketCategory.GEAR,
                CityMerchantModule.categoryForMaterial(Material.IRON_SWORD), "IRON_SWORD -> GEAR");
        assertEquals(CityMerchantModule.MarketCategory.STONE,
                CityMerchantModule.categoryForMaterial(Material.STONE_BRICKS), "STONE_BRICKS -> STONE");
        assertEquals(CityMerchantModule.MarketCategory.ARROWS,
                CityMerchantModule.categoryForMaterial(Material.ARROW), "ARROW -> ARROWS");
        assertEquals(CityMerchantModule.MarketCategory.POTIONS,
                CityMerchantModule.categoryForMaterial(Material.EXPERIENCE_BOTTLE), "XP bottle -> POTIONS");
        assertEquals(CityMerchantModule.MarketCategory.FISH,
                CityMerchantModule.categoryForMaterial(Material.SALMON), "SALMON -> FISH");
        assertEquals(CityMerchantModule.MarketCategory.TEXTILES,
                CityMerchantModule.categoryForMaterial(Material.LEATHER), "LEATHER -> TEXTILES");
        assertEquals(CityMerchantModule.MarketCategory.MAPS,
                CityMerchantModule.categoryForMaterial(Material.COMPASS), "COMPASS -> MAPS");
        assertTrue(CityMerchantModule.categoryForMaterial(Material.DIRT) == null, "DIRT is not sellable");

        assertTrue(CityMerchantModule.baseUnitPrice(Material.ENCHANTED_BOOK) > CityMerchantModule.baseUnitPrice(Material.BOOK),
                "Enchanted book worth more than plain book");
        assertTrue(CityMerchantModule.baseUnitPrice(Material.DIRT) == 0.0, "DIRT worth 0");
    }

    private static void testDynamicPriceDropAndFloor() {
        double fresh = CityMerchantModule.priceMultiplier(0, 0.0, false);
        double after16 = CityMerchantModule.priceMultiplier(16, 0.0, false);
        double after64 = CityMerchantModule.priceMultiplier(64, 0.0, false);
        double saturated = CityMerchantModule.priceMultiplier(500, 0.0, false);

        assertClose(1.0, fresh, 0.001, "Fresh normal city multiplier = 1.0");
        assertTrue(after16 < fresh, "Selling 16 drops price");
        assertTrue(after64 < after16, "Selling 64 drops price further");
        assertClose(0.25, saturated, 0.001, "Saturated floor is 0.25");

        double allyFresh = CityMerchantModule.priceMultiplier(0, 0.20, true);
        assertClose(1.30, allyFresh, 0.001, "Specialty + ally bonus = 1.30");
    }

    private static void testCityTypeSpecialties() {
        assertTrue(CityMerchantModule.specialtyBonus(CityGovernance.CityType.SULTANATE, CityMerchantModule.MarketCategory.BOOKS) > 0.15,
                "Sultanate pays bonus for books");
        assertTrue(CityMerchantModule.specialtyBonus(CityGovernance.CityType.CITADEL, CityMerchantModule.MarketCategory.GEAR) > 0.15,
                "Citadel pays bonus for gear");
        assertTrue(CityMerchantModule.specialtyBonus(CityGovernance.CityType.KINGDOM, CityMerchantModule.MarketCategory.FOOD) > 0.15,
                "Kingdom pays bonus for food");
        assertTrue(CityMerchantModule.specialtyBonus(CityGovernance.CityType.REPUBLIC, CityMerchantModule.MarketCategory.TEXTILES) > 0.15,
                "Republic pays bonus for textiles");
        assertTrue(CityMerchantModule.specialtyBonus(CityGovernance.CityType.EMPIRE, CityMerchantModule.MarketCategory.STONE) > 0.05,
                "Empire pays global bonus");
    }

    private static void testDemandRecovery() {
        assertEquals(38, CityMerchantModule.decaySoldCount(50, 1), "1 step recovers 12 sold units");
        assertEquals(0, CityMerchantModule.decaySoldCount(10, 1), "Cannot decay below 0");
        assertEquals(0, CityMerchantModule.decaySoldCount(50, 10), "Many steps fully recover to 0");
    }

    private static void testSaleAndForeignCityTax() {
        CityMerchantModule.SaleResult home = CityMerchantModule.calculateSale(20.0, 1.0, false);
        assertEquals(20, home.sellerEmeralds(), "Home sale gives full 20 emeralds");
        assertEquals(0, home.hostCityTax(), "Home sale has 0 foreign tax");

        CityMerchantModule.SaleResult foreign = CityMerchantModule.calculateSale(20.0, 1.2, true);
        assertEquals(24, foreign.sellerEmeralds(), "Foreign sale with 1.2x gives 24 emeralds");
        assertEquals(2, foreign.hostCityTax(), "Host city gets 10% tax (2 emeralds)");

        CityMerchantModule.SaleResult tiny = CityMerchantModule.calculateSale(0.6, 1.0, false);
        assertEquals(1, tiny.sellerEmeralds(), "0.6 rounds to 1 emerald");
    }

    private static void testDemandLabels() {
        assertTrue(CityMerchantModule.demandLabel(1.20).contains("Дефицит"), "High multiplier -> Дефицит");
        assertTrue(CityMerchantModule.demandLabel(1.00).contains("Норма"), "1.0 -> Норма");
        assertTrue(CityMerchantModule.demandLabel(0.65).contains("Насыщен"), "0.65 -> Насыщен");
        assertTrue(CityMerchantModule.demandLabel(0.25).contains("Переизбыток"), "0.25 -> Переизбыток");
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError("Assertion failed: " + msg);
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("Assertion failed (" + msg + "): expected=" + expected + " actual=" + actual);
        }
    }

    private static void assertClose(double expected, double actual, double eps, String msg) {
        if (Math.abs(expected - actual) > eps) {
            throw new AssertionError("Assertion failed (" + msg + "): expected=" + expected + " actual=" + actual);
        }
    }
}
