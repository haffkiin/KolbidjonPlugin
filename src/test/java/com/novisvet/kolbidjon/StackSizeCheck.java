package com.novisvet.kolbidjon;

/**
 * TDD-тесты для StackSizeModule:
 * 1) Валидация и ограничение размера стака (1..99, по умолчанию 67).
 * 2) Правила применения max_stack_size (обычные 64-предметы, мёд, защита 1-стак и 16-стак предметов, защита кастомных 1-стак артефактов).
 * 3) Безопасный откат к 64 при отключении модуля (без потери предметов в стаке >64).
 * 4) Парсинг аргумента команды /kolbidjon stacksize <число>.
 */
public final class StackSizeCheck {
    public static void main(String[] args) {
        // 1. Константы и границы
        if (StackSizeModule.DEFAULT_MAX_STACK_SIZE != 67) {
            throw new AssertionError("Expected default stack size 67, got " + StackSizeModule.DEFAULT_MAX_STACK_SIZE);
        }
        if (StackSizeModule.clampStackSize(67) != 67) {
            throw new AssertionError("Expected clamp(67) == 67");
        }
        if (StackSizeModule.clampStackSize(0) != 1) {
            throw new AssertionError("Expected clamp(0) == 1");
        }
        if (StackSizeModule.clampStackSize(-5) != 1) {
            throw new AssertionError("Expected clamp(-5) == 1");
        }
        if (StackSizeModule.clampStackSize(128) != 99) {
            throw new AssertionError("Expected clamp(128) == 99");
        }

        // 2. Применение к обычным 64-стак предметам
        if (!StackSizeModule.shouldApplyStackSize(64, 64, false, 67, true, true)) {
            throw new AssertionError("Expected standard 64-stack item to upgrade to 67");
        }
        if (!StackSizeModule.shouldApplyStackSize(64, null, false, 67, true, true)) {
            throw new AssertionError("Expected 64-stack item with null component to upgrade to 67");
        }
        // Уже 67 — не трогаем (O(1) no-op)
        if (StackSizeModule.shouldApplyStackSize(64, 67, false, 67, true, true)) {
            throw new AssertionError("Expected already-67 item to be skipped");
        }
        // Повторное изменение с 67 на 70 должно сработать
        if (!StackSizeModule.shouldApplyStackSize(64, 67, false, 70, true, true)) {
            throw new AssertionError("Expected 67-stack item to update when target changes to 70");
        }

        // 3. Защита нестакаемых (1) и 16-стак предметов
        if (StackSizeModule.shouldApplyStackSize(1, 1, false, 67, true, true)) {
            throw new AssertionError("Tools/armor/shulkers (max=1) must NEVER be stacked to 67");
        }
        if (StackSizeModule.shouldApplyStackSize(1, 1, false, 67, false, true)) {
            throw new AssertionError("Tools/armor (max=1) must NEVER be stacked even with onlyDefault64=false");
        }
        if (StackSizeModule.shouldApplyStackSize(16, 16, false, 67, true, true)) {
            throw new AssertionError("16-stack items (pearls/snowballs/eggs) must stay 16 when onlyDefault64=true");
        }
        if (!StackSizeModule.shouldApplyStackSize(16, 16, false, 67, false, true)) {
            throw new AssertionError("16-stack items should upgrade when onlyDefault64=false");
        }

        // 4. Бутылочка мёда (QoL-исключение: базовая 16, но стакается как полный стак 67)
        if (!StackSizeModule.shouldApplyStackSize(16, 16, true, 67, true, true)) {
            throw new AssertionError("Honey bottle should upgrade to 67");
        }
        if (!StackSizeModule.shouldApplyStackSize(16, 64, true, 67, true, true)) {
            throw new AssertionError("Previously 64-stacked honey bottle should upgrade to 67");
        }
        if (StackSizeModule.shouldApplyStackSize(16, 67, true, 67, true, true)) {
            throw new AssertionError("Already-67 honey bottle should be skipped");
        }

        // 5. Защита кастомных предметов (напр. артефакт на базе PAPER с явным max_stack_size=1)
        if (StackSizeModule.shouldApplyStackSize(64, 1, false, 67, true, true)) {
            throw new AssertionError("Custom item with explicit max_stack_size=1 must be preserved");
        }
        if (StackSizeModule.shouldApplyStackSize(64, 16, false, 67, true, true)) {
            throw new AssertionError("Custom item with explicit max_stack_size=16 must be preserved");
        }

        // 6. Выключенный модуль или целевой размер 64
        if (StackSizeModule.shouldApplyStackSize(64, 64, false, 67, true, false)) {
            throw new AssertionError("Disabled module must not apply stack size");
        }
        if (StackSizeModule.shouldApplyStackSize(64, 64, false, 64, true, true)) {
            throw new AssertionError("Target size 64 must not override vanilla default");
        }

        // 7. Безопасный откат к 64
        if (!StackSizeModule.shouldResetStackSize(64, 67, 64, false, 67)) {
            throw new AssertionError("Disabled module should reset 67-component when amount <= 64");
        }
        if (StackSizeModule.shouldResetStackSize(64, 67, 67, false, 67)) {
            throw new AssertionError("Must NOT reset 67-component while stack still holds 67 items");
        }
        if (StackSizeModule.shouldResetStackSize(64, 1, 1, false, 67)) {
            throw new AssertionError("Must NOT reset custom max_stack_size=1 item");
        }
        if (!StackSizeModule.shouldResetStackSize(64, 67, 32, true, 64)) {
            throw new AssertionError("Target 64 should reset previously 67-component when amount <= 64");
        }
        if (StackSizeModule.shouldResetStackSize(64, 67, 32, true, 67)) {
            throw new AssertionError("Active 67 mode must NOT reset 67-component");
        }

        // 8. Парсинг аргумента команды
        if (!Integer.valueOf(67).equals(StackSizeModule.parseTargetSizeArg("67"))) {
            throw new AssertionError("Expected parseTargetSizeArg('67') == 67");
        }
        if (!Integer.valueOf(99).equals(StackSizeModule.parseTargetSizeArg("99"))) {
            throw new AssertionError("Expected parseTargetSizeArg('99') == 99");
        }
        if (StackSizeModule.parseTargetSizeArg("0") != null) {
            throw new AssertionError("0 must be rejected");
        }
        if (StackSizeModule.parseTargetSizeArg("100") != null) {
            throw new AssertionError("100 must be rejected (vanilla max is 99)");
        }
        if (StackSizeModule.parseTargetSizeArg("abc") != null) {
            throw new AssertionError("Non-number must be rejected");
        }

        // 9. Управление maxStackSize у контейнеров (печки, сундуки, воронки, двойные сундуки)
        if (StackSizeModule.computeEffectiveInventoryMaxStack(64, 67, true, false) != 67) {
            throw new AssertionError("Standard 64-limit container must expand to 67 when enabled");
        }
        if (StackSizeModule.computeEffectiveInventoryMaxStack(67, 67, true, false) != 67) {
            throw new AssertionError("Already 67-limit container must stay 67");
        }
        if (StackSizeModule.computeEffectiveInventoryMaxStack(67, 70, true, false) != 70) {
            throw new AssertionError("Container limit must follow increased target size 70");
        }
        if (StackSizeModule.computeEffectiveInventoryMaxStack(1, 67, true, false) != 1) {
            throw new AssertionError("Special 1-stack containers must NOT be expanded to 67");
        }
        if (StackSizeModule.computeEffectiveInventoryMaxStack(67, 67, false, false) != 64) {
            throw new AssertionError("Disabled module must reset container limit back to 64 when no >64 stacks exist");
        }
        if (StackSizeModule.computeEffectiveInventoryMaxStack(67, 67, false, true) != 67) {
            throw new AssertionError("Disabled module must keep container limit while >64 stacks still exist inside");
        }
        if (StackSizeModule.computeEffectiveInventoryMaxStack(67, 64, true, false) != 64) {
            throw new AssertionError("Target 64 must reset container limit back to 64 when safe");
        }

        // 10. Определение печек и необходимости обновления рецептов переплавки/камнереза
        if (!StackSizeModule.isFurnaceTypeName("FURNACE")
                || !StackSizeModule.isFurnaceTypeName("BLAST_FURNACE")
                || !StackSizeModule.isFurnaceTypeName("SMOKER")) {
            throw new AssertionError("All 3 furnace types must be recognized");
        }
        if (StackSizeModule.isFurnaceTypeName("CHEST") || StackSizeModule.isFurnaceTypeName(null)) {
            throw new AssertionError("Chest and null must NOT be recognized as furnace");
        }
        // Рецепт железного слитка (64 -> 67) обязан обновляться, иначе AbstractFurnaceBlockEntity.canBurn зависает
        if (!StackSizeModule.shouldSyncRecipeResult(64, 64, false, 67, true, true)) {
            throw new AssertionError("Vanilla 64-stack furnace recipe result must be synced to 67");
        }
        if (StackSizeModule.shouldSyncRecipeResult(64, 67, false, 67, true, true)) {
            throw new AssertionError("Already-67 recipe result must not be re-registered unnecessarily");
        }
        if (!StackSizeModule.shouldSyncRecipeResult(64, 67, false, 67, true, false)) {
            throw new AssertionError("Previously-67 recipe result must be reset back to 64 when module disabled");
        }
        if (StackSizeModule.shouldSyncRecipeResult(1, 1, false, 67, true, true)) {
            throw new AssertionError("1-stack recipe result (tools/armor) must never be synced");
        }

        // 11. Исключение ключей испытаний (TRIAL_KEY, OMINOUS_TRIAL_KEY):
        // VaultBlockEntity проверяет ItemStack.isSameItemSameComponents(stack, config.keyItem()),
        // поэтому патч max_stack_size=67 ломает открытие Vault в Дворцах испытаний!
        if (!StackSizeModule.isExcludedMaterialName("TRIAL_KEY")
                || !StackSizeModule.isExcludedMaterialName("OMINOUS_TRIAL_KEY")) {
            throw new AssertionError("TRIAL_KEY and OMINOUS_TRIAL_KEY must be excluded from stack resize");
        }
        if (StackSizeModule.isExcludedMaterialName("DIAMOND")
                || StackSizeModule.isExcludedMaterialName("HONEY_BOTTLE")
                || StackSizeModule.isExcludedMaterialName(null)) {
            throw new AssertionError("Regular materials and null must NOT be excluded");
        }
        if (StackSizeModule.shouldApplyStackSize(64, 64, false, true, 67, true, true)) {
            throw new AssertionError("Excluded material (Trial Key) must NEVER receive max_stack_size=67");
        }
        if (StackSizeModule.shouldApplyStackSize(64, null, false, true, 67, true, true)) {
            throw new AssertionError("Excluded material with null component must NEVER receive max_stack_size=67");
        }
        // Автоматический ремонт уже «испорченных» ключей с max_stack_size=67 даже при ВКЛЮЧЁННОМ модуле
        if (!StackSizeModule.shouldResetStackSize(64, 67, 1, true, true, 67)) {
            throw new AssertionError("Already-modified Trial Key (max=67, amount=1) must auto-reset to vanilla 64 even when module is enabled");
        }
        if (!StackSizeModule.shouldResetStackSize(64, 67, 64, true, true, 67)) {
            throw new AssertionError("Already-modified Trial Key (max=67, amount=64) must auto-reset to vanilla 64");
        }
        if (StackSizeModule.shouldResetStackSize(64, 67, 65, true, true, 67)) {
            throw new AssertionError("Must NOT reset Trial Key while stack holds >64 items (prevent item loss)");
        }
        if (StackSizeModule.shouldResetStackSize(64, 64, 1, true, true, 67)) {
            throw new AssertionError("Vanilla Trial Key (max=64) does not need reset");
        }
        if (StackSizeModule.shouldResetStackSize(64, null, 1, true, true, 67)) {
            throw new AssertionError("Vanilla Trial Key (null component) does not need reset");
        }

        System.out.println("StackSizeCheck PASS");
    }
}
