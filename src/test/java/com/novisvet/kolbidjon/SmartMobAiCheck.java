package com.novisvet.kolbidjon;

import org.bukkit.entity.EntityType;

public class SmartMobAiCheck {
    public static void main(String[] args) {
        // Creepers must NEVER be eligible for elite/AI buffs
        if (SmartMobAiModule.isEligibleForElite(EntityType.CREEPER)) {
            throw new AssertionError("Creeper must not be eligible for elite buffs");
        }
        if (!SmartMobAiModule.isEligibleForElite(EntityType.ZOMBIE)) {
            throw new AssertionError("Zombie should be eligible for elite");
        }
        if (!SmartMobAiModule.isEligibleForElite(EntityType.SKELETON)) {
            throw new AssertionError("Skeleton should be eligible for elite");
        }
        if (!SmartMobAiModule.isEligibleForElite(EntityType.SPIDER)) {
            throw new AssertionError("Spider should be eligible for elite");
        }
        String name = SmartMobAiModule.eliteDisplayName(EntityType.ZOMBIE);
        if (!name.contains("Элитный")) {
            throw new AssertionError("Unexpected elite name: " + name);
        }
        System.out.println("SmartMobAiCheck OK!");
    }
}
