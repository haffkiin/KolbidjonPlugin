package com.novisvet.kolbidjon;

import java.util.Locale;

final class ChapelTemptation {
    enum Stage { NEW, OFFERED, RESISTED, ACCEPTED, REDEEMED }
    enum Action { OPEN, ACCEPT, RESIST, PENANCE }

    static Stage restore(String saved) {
        if (saved == null) return Stage.NEW;
        try {
            return Stage.valueOf(saved);
        } catch (IllegalArgumentException invalid) {
            // An unknown saved state must not reopen an already resolved choice.
            return Stage.RESISTED;
        }
    }

    static Action command(String word) {
        return switch (word.toLowerCase(Locale.ROOT)) {
            case "accept", "принять" -> Action.ACCEPT;
            case "resist", "отказаться" -> Action.RESIST;
            default -> null;
        };
    }

    static Stage advance(Stage stage, Action action) {
        return switch (stage) {
            case NEW -> action == Action.OPEN ? Stage.OFFERED : stage;
            case OFFERED -> action == Action.ACCEPT ? Stage.ACCEPTED
                    : action == Action.RESIST ? Stage.RESISTED : stage;
            case ACCEPTED -> action == Action.PENANCE ? Stage.REDEEMED : stage;
            case RESISTED, REDEEMED -> stage;
        };
    }

    private ChapelTemptation() {}
}
