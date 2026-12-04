package com.novisvet.kolbidjon;

import static com.novisvet.kolbidjon.ChapelTemptation.Action.*;
import static com.novisvet.kolbidjon.ChapelTemptation.Stage.*;

public final class ChapelTemptationCheck {
    private static void require(boolean valid, String problem) {
        if (!valid) throw new AssertionError(problem);
    }

    public static void main(String[] args) {
        require(ChapelTemptation.advance(NEW, ACCEPT) == NEW, "cannot choose without opening the scene");
        require(ChapelTemptation.advance(NEW, OPEN) == OFFERED, "first visit opens the offer");
        require(ChapelTemptation.advance(OFFERED, OPEN) == OFFERED, "rereading does not resolve it");
        require(ChapelTemptation.advance(OFFERED, ACCEPT) == ACCEPTED, "accept");
        require(ChapelTemptation.advance(OFFERED, RESIST) == RESISTED, "resist");
        require(ChapelTemptation.advance(ACCEPTED, RESIST) == ACCEPTED, "accepted choice cannot be replaced");
        require(ChapelTemptation.advance(ACCEPTED, PENANCE) == REDEEMED, "penance completes the story");
        for (var action : ChapelTemptation.Action.values()) {
            require(ChapelTemptation.advance(RESISTED, action) == RESISTED, "resisted is final");
            require(ChapelTemptation.advance(REDEEMED, action) == REDEEMED, "redeemed is final");
        }
        for (var stage : ChapelTemptation.Stage.values())
            require(ChapelTemptation.restore(stage.name()) == stage, "state survives persistence");
        require(ChapelTemptation.restore(null) == NEW && ChapelTemptation.restore("corrupt") == RESISTED, "absent vs invalid data");
        require(ChapelTemptation.command("ПРИНЯТЬ") == ACCEPT && ChapelTemptation.command("отказаться") == RESIST, "Russian choices");
        System.out.println("PASS: chapel choice, one-time outcomes, and penance");
    }
}
