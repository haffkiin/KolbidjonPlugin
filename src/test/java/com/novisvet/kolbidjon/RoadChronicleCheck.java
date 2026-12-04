package com.novisvet.kolbidjon;

import java.util.Set;

public final class RoadChronicleCheck {
    private static void check(boolean valid, String why) { if (!valid) throw new AssertionError(why); }

    public static void main(String[] args) {
        var two = Set.of("caravan_archive", "shrine_choice", "starfall");
        var all = Set.of("caravan_archive", "chapel_echo", "shrine_choice");
        check(RoadChronicle.progress(two::contains) == 2, "unrelated discoveries do not count");
        check(!RoadChronicle.claimable(two::contains, false), "cannot claim before all three stops");
        check(RoadChronicle.claimable(all::contains, false), "three stops unlock cosmetic reward");
        check(!RoadChronicle.claimable(all::contains, true), "reward is once per player");
        check(RoadChronicle.STOPS.stream().map(RoadChronicle.Stop::key).distinct().count() == 3, "unique stop keys");
        System.out.println("PASS: optional road quest, three existing discoveries, one cosmetic reward");
    }
}
