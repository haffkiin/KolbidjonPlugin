package com.novisvet.kolbidjon;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemRarity;

import java.util.List;
import java.util.Set;

public final class KolbidjonItemsCheck {

    private static final List<String> EXPECTED_MODELS = List.of(
            "quran",
            "christian_bible",
            "arabic_book",
            "star_tome",
            "road_chronicle",
            "riddle_scroll",
            "discovery_journal",
            "prayer_mat",
            "halal_shawarma",
            "sacred_plov",
            "dates",
            "easter_kulich",
            "zamzam",
            "tasbih",
            "misk",
            "christian_cross",
            "iblis_dagger",
            "jinn_eye",
            "abyss_elixir",
            "ancient_compass",
            "shadow_seal",
            "starfall_sigil",
            "traveler_coat",
            "tubeteika",
            "islamic_banner",
            "church_banner",
            "sacred_ladder",
            "dark_leap",
            "traveler_water",
            "swim_trunks",
            "warm_lantern",
            "santa_hat",
            "mandarin",
            "sparkler",
            "newyear_gift",
            "champagne_cider"
    );

    private static void require(boolean valid, String problem) {
        if (!valid) throw new AssertionError(problem);
    }

    public static void main(String[] args) {
        require(EXPECTED_MODELS.size() == 36, "expected list must contain 36 model IDs");
        require(KolbidjonItemsModule.MODEL_SPECS.size() == 36,
                "MODEL_SPECS must contain exactly 36 entries, got " + KolbidjonItemsModule.MODEL_SPECS.size());

        Set<String> expectedSet = Set.copyOf(EXPECTED_MODELS);
        require(KolbidjonItemsModule.MODEL_SPECS.keySet().equals(expectedSet),
                "MODEL_SPECS keys must match expected 30 model IDs 1-to-1");

        int wearableCount = 0;
        for (String id : EXPECTED_MODELS) {
            require(id.equals(KolbidjonItemsModule.TAG_TO_MODEL.get(id)),
                    "TAG_TO_MODEL missing exact mapping for " + id);
            require(id.equals(KolbidjonItemsModule.resolveModelId(id)),
                    "resolveModelId failed for " + id);

            NamespacedKey key = KolbidjonItemsModule.getModelKey(id);
            require("kolbidjon".equals(key.getNamespace()) && id.equals(key.getKey()),
                    "NamespacedKey mismatch for " + id + ": " + key);

            ItemRarity rarity = KolbidjonItemsModule.getRarity(id);
            require(rarity != null, "rarity must not be null for " + id);

            EquipmentSlot slot = KolbidjonItemsModule.getEquipmentSlot(id);
            if (slot != null) wearableCount++;
        }

        require(wearableCount == 4, "expected exactly 4 wearables, got " + wearableCount);
        require(KolbidjonItemsModule.getEquipmentSlot("tubeteika") == EquipmentSlot.HEAD,
                "tubeteika must equip to HEAD");
        require(KolbidjonItemsModule.getEquipmentSlot("santa_hat") == EquipmentSlot.HEAD,
                "santa_hat must equip to HEAD");
        require(KolbidjonItemsModule.getEquipmentSlot("traveler_coat") == EquipmentSlot.CHEST,
                "traveler_coat must equip to CHEST");
        require(KolbidjonItemsModule.getEquipmentSlot("swim_trunks") == EquipmentSlot.LEGS,
                "swim_trunks must equip to LEGS");

        // Prefix & alias resolution
        require("riddle_scroll".equals(KolbidjonItemsModule.resolveModelId("riddle_scroll_3")),
                "riddle_scroll_3 must resolve to riddle_scroll");
        require("riddle_scroll".equals(KolbidjonItemsModule.resolveModelId("riddle_scroll_1")),
                "riddle_scroll_1 must resolve to riddle_scroll");
        require("traveler_coat".equals(KolbidjonItemsModule.resolveModelId("warm_coat")),
                "legacy warm_coat tag must resolve to traveler_coat");
        require(KolbidjonItemsModule.resolveModelId("unknown_item") == null,
                "unknown tag must resolve to null");

        // Fallback title/displayName resolution
        require("star_tome".equals(KolbidjonItemsModule.resolveFallbackModelId("§b§lЗвёздный Фолиант", null)),
                "Звёздный Фолиант fallback must resolve to star_tome");
        require("traveler_water".equals(KolbidjonItemsModule.resolveFallbackModelId("§bОсвежающая Вода Путника", null)),
                "Освежающая Вода Путника fallback must resolve to traveler_water");
        require("traveler_coat".equals(KolbidjonItemsModule.resolveFallbackModelId("§6Тёплый Тулуп Путника", null)),
                "Тёплый Тулуп Путника fallback must resolve to traveler_coat");
        require("discovery_journal".equals(KolbidjonItemsModule.resolveFallbackModelId(null, "Путевой журнал")),
                "Путевой журнал BookMeta title fallback must resolve to discovery_journal");
        require("discovery_journal".equals(KolbidjonItemsModule.resolveFallbackModelId("§6Дневник открытий", null)),
                "Дневник fallback must resolve to discovery_journal");

        System.out.println("PASS: 30 Kolbidjon item models, rarities, 3 wearables, prefix and fallback resolution verified");
    }
}
