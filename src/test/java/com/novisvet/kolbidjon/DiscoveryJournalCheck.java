package com.novisvet.kolbidjon;

import java.util.Set;

public final class DiscoveryJournalCheck {
    private static void require(boolean valid, String problem) {
        if (!valid) throw new AssertionError(problem);
    }

    public static void main(String[] args) {
        var empty = DiscoveryJournal.personal(key -> false);
        require(empty.getFirst().endsWith("(0/7)") && empty.size() == 8, "empty journal displays seven slots");
        for (var secret : DiscoveryJournal.SECRETS) {
            require(empty.stream().noneMatch(row -> row.contains(secret.title())), "undiscovered titles stay hidden");
        }
        var alex = DiscoveryJournal.personal(Set.of("caravan_archive", "starfall")::contains);
        var boris = DiscoveryJournal.personal(Set.of("chapel_echo")::contains);
        require(alex.getFirst().endsWith("(2/7)") && boris.getFirst().endsWith("(1/7)"), "personal count");
        require(alex.get(5).contains("Архив трёх караванов") && !boris.get(5).contains("Архив трёх караванов"), "personal archive");
        require(boris.get(6).contains("Эхо Серафима") && !alex.get(6).contains("Эхо Серафима"), "personal echo");
        require(DiscoveryJournal.personal(key -> true).getFirst().endsWith("(7/7)"), "complete journal");
        System.out.println("PASS: private journal counts, ordering and spoiler-free entries");
    }
}
