package com.novisvet.kolbidjon;

import java.util.List;
import java.util.function.Predicate;

final class RoadChronicle {
    record Stop(String key, String name, String clue, String route) {}

    static final List<Stop> STOPS = List.of(
            new Stop("caravan_archive", "Караван-сарай", "Начни с путевого журнала и знаков во дворе.", "/kolbidjon"),
            new Stop("chapel_echo", "Северная часовня", "У звонаря осталась записка о голосах колоколов.", "/church find"),
            new Stop("shrine_choice", "Руины Отступника", "Пепельная запись расскажет о цене короткой дороги.", "/shaitan shrine"));

    static int progress(Predicate<String> found) {
        return (int) STOPS.stream().map(Stop::key).filter(found).count();
    }

    static boolean claimable(Predicate<String> found, boolean claimed) {
        return !claimed && progress(found) == STOPS.size();
    }

    private RoadChronicle() {}
}
