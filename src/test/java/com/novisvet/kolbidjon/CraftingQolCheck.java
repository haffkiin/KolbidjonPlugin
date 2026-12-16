package com.novisvet.kolbidjon;

import java.util.List;

/**
 * TDD-тесты для CraftingQolModule:
 * 1) Расчёт выходов рецептов из брёвен (сундуки x4, палки x16).
 * 2) Таблица видов дерева для камнереза (Woodcutter).
 * 3) Максимальный стак бутылочки мёда (64).
 */
public final class CraftingQolCheck {
    public static void main(String[] args) {
        // 1. Базовые количества для крафта из брёвен
        if (CraftingQolModule.CHESTS_FROM_LOGS_AMOUNT != 4) {
            throw new AssertionError("Expected 4 chests from 8 logs, got " + CraftingQolModule.CHESTS_FROM_LOGS_AMOUNT);
        }
        if (CraftingQolModule.STICKS_FROM_LOGS_AMOUNT != 16) {
            throw new AssertionError("Expected 16 sticks from 2 logs, got " + CraftingQolModule.STICKS_FROM_LOGS_AMOUNT);
        }
        if (CraftingQolModule.HONEY_BOTTLE_MAX_STACK != 64) {
            throw new AssertionError("Expected honey bottle max stack 64, got " + CraftingQolModule.HONEY_BOTTLE_MAX_STACK);
        }

        // 2. Виды дерева для камнереза
        List<String> families = CraftingQolModule.WOOD_FAMILIES;
        for (String expected : List.of("OAK", "SPRUCE", "BIRCH", "JUNGLE", "ACACIA", "DARK_OAK", "MANGROVE", "CHERRY", "PALE_OAK", "CRIMSON", "WARPED", "BAMBOO")) {
            if (!families.contains(expected)) {
                throw new AssertionError("Missing wood family: " + expected);
            }
        }

        // 3. Проверка имён материалов для обычного дерева, незер-дерева и бамбука
        List<String> oakLogs = CraftingQolModule.logMaterialNames("OAK");
        if (!oakLogs.contains("OAK_LOG") || !oakLogs.contains("STRIPPED_OAK_LOG") || !oakLogs.contains("OAK_WOOD")) {
            throw new AssertionError("Unexpected OAK log names: " + oakLogs);
        }
        List<String> crimsonLogs = CraftingQolModule.logMaterialNames("CRIMSON");
        if (!crimsonLogs.contains("CRIMSON_STEM") || !crimsonLogs.contains("STRIPPED_CRIMSON_STEM")) {
            throw new AssertionError("Unexpected CRIMSON log names: " + crimsonLogs);
        }
        List<String> bambooLogs = CraftingQolModule.logMaterialNames("BAMBOO");
        if (!bambooLogs.contains("BAMBOO_BLOCK") || !bambooLogs.contains("STRIPPED_BAMBOO_BLOCK")) {
            throw new AssertionError("Unexpected BAMBOO log names: " + bambooLogs);
        }

        // 4. Выходы камнереза из доски и бревна
        if (CraftingQolModule.woodcutterAmountFromPlank("SLAB") != 2) {
            throw new AssertionError("Expected 2 slabs from 1 plank");
        }
        if (CraftingQolModule.woodcutterAmountFromPlank("STAIRS") != 1) {
            throw new AssertionError("Expected 1 stairs from 1 plank");
        }
        if (CraftingQolModule.woodcutterAmountFromLog("PLANKS") != 4) {
            throw new AssertionError("Expected 4 planks from 1 log");
        }
        if (CraftingQolModule.woodcutterAmountFromLog("SLAB") != 8) {
            throw new AssertionError("Expected 8 slabs from 1 log");
        }

        System.out.println("CraftingQolCheck PASS");
    }
}
