package com.novisvet.kolbidjon;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

final class DiscoveryJournal {
    record Secret(String id, String title) {}

    static final List<Secret> SECRETS = List.of(
            new Secret("monolith", "Монолит Ветров"),
            new Secret("well_miracle", "Чудо Живой Воды"),
            new Secret("abyss_pact", "Тайный Договор Бездны"),
            new Secret("starfall", "Звёздный Знак"),
            new Secret("caravan_archive", "Архив трёх караванов"),
            new Secret("chapel_echo", "Эхо Серафима"),
            new Secret("shrine_choice", "Цена пепла"));

    static List<String> personal(Predicate<String> hasClaimed) {
        List<String> rows = new ArrayList<>();
        int count = 0;
        for (int i = 0; i < SECRETS.size(); i++) {
            Secret secret = SECRETS.get(i);
            if (hasClaimed.test(secret.id())) {
                rows.add("§a✔ " + secret.title());
                count++;
            } else {
                rows.add("§7? Тайна #" + (i + 1) + " — ещё не открыта тобой");
            }
        }
        rows.addFirst("§b§lТвой журнал тайн §f(" + count + "/" + SECRETS.size() + ")");
        return List.copyOf(rows);
    }

    private DiscoveryJournal() {}
}
