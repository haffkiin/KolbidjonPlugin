package com.novisvet.kolbidjon;

public final class CocaineCheck {

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        // 1. Stack window logic
        long now = 100_000L;
        long windowMs = 45_000L;
        require(CocaineModule.nextStackCount(0, 0L, now, windowMs) == 1,
                "first dose must start stack at 1");
        require(CocaineModule.nextStackCount(1, now - 10_000L, now, windowMs) == 2,
                "dose inside window must increment stack to 2");
        require(CocaineModule.nextStackCount(2, now - 44_999L, now, windowMs) == 3,
                "dose just inside window must increment stack to 3");
        require(CocaineModule.nextStackCount(3, now - 45_001L, now, windowMs) == 1,
                "dose outside window must reset stack to 1");
        require(CocaineModule.nextStackCount(-2, now - 1_000L, now, windowMs) == 1,
                "negative previous stack must normalize to 1");

        // 2. Cooldown logic
        require(CocaineModule.remainingCooldownMs(0L, now, 2_000L) == 0L,
                "no previous use means no cooldown");
        require(CocaineModule.remainingCooldownMs(now - 500L, now, 2_000L) == 1_500L,
                "remaining cooldown must be exact");
        require(CocaineModule.remainingCooldownMs(now - 2_000L, now, 2_000L) == 0L,
                "expired cooldown must return 0");
        require(CocaineModule.remainingCooldownMs(now + 100L, now, 2_000L) == 2_000L,
                "future timestamp must clamp cooldown safely");

        // 3. Dose outcomes & effects
        CocaineModule.DoseResult boost = CocaineModule.computeDose(1, 2, 3, 22);
        require(boost.outcome() == CocaineModule.DoseOutcome.BOOST, "stack 1 must be BOOST");
        require(boost.speedAmp() == 1 && boost.speedTicks() == 400, "BOOST speed must be Speed II for 20s");
        require(boost.hasteAmp() == 1 && boost.hasteTicks() == 400, "BOOST haste must be Haste II for 20s");
        require(boost.jumpTicks() == 300, "BOOST jump must be 15s");
        require(boost.damage() == 0.0, "BOOST must not deal damage");
        require(boost.nauseaTicks() == 0 && boost.blindnessTicks() == 0, "BOOST must not cause overdose effects");
        require(boost.comedownDelaySeconds() == 22, "BOOST must schedule comedown");

        CocaineModule.DoseResult overdrive = CocaineModule.computeDose(2, 2, 3, 22);
        require(overdrive.outcome() == CocaineModule.DoseOutcome.OVERDRIVE, "stack 2 must be OVERDRIVE");
        require(overdrive.speedAmp() == 2 && overdrive.speedTicks() == 500, "OVERDRIVE speed must be Speed III for 25s");
        require(overdrive.hasteAmp() == 2 && overdrive.hasteTicks() == 500, "OVERDRIVE haste must be Haste III for 25s");
        require(overdrive.strengthTicks() == 300, "OVERDRIVE must grant Strength I for 15s");
        require(overdrive.glowingTicks() == 200, "OVERDRIVE must apply Glowing for 10s");
        require(overdrive.damage() == 1.0, "OVERDRIVE must deal 1.0 HP strain");
        require(overdrive.comedownDelaySeconds() == 27, "OVERDRIVE must extend comedown delay");

        CocaineModule.DoseResult overdose = CocaineModule.computeDose(3, 2, 3, 22);
        require(overdose.outcome() == CocaineModule.DoseOutcome.OVERDOSE, "stack 3 must be OVERDOSE");
        require(overdose.nauseaTicks() == 240, "OVERDOSE must apply Nausea for 12s");
        require(overdose.blindnessTicks() == 80, "OVERDOSE must apply Blindness for 4s");
        require(overdose.slownessTicks() == 240, "OVERDOSE must apply Slowness II for 12s");
        require(overdose.hungerTicks() == 300, "OVERDOSE must apply Hunger II for 15s");
        require(overdose.damage() == 4.0, "OVERDOSE must deal 4.0 HP damage");
        require(overdose.comedownDelaySeconds() == 0, "OVERDOSE already applies comedown immediately");

        CocaineModule.DoseResult highOverdose = CocaineModule.computeDose(7, 2, 3, 22);
        require(highOverdose.outcome() == CocaineModule.DoseOutcome.OVERDOSE, "stack 7 must stay OVERDOSE");

        // 4. Safe non-lethal health calculation
        require(CocaineModule.safeNewHealth(20.0, 4.0) == 16.0, "20 - 4 must be 16");
        require(CocaineModule.safeNewHealth(3.0, 4.0) == 1.0, "damage must not kill player below 1 HP");
        require(CocaineModule.safeNewHealth(1.0, 4.0) == 1.0, "1 HP must stay 1 HP");
        require(CocaineModule.safeNewHealth(0.5, 4.0) == 0.5, "sub-1 HP must not be healed by damage");
        require(CocaineModule.safeNewHealth(10.0, 0.0) == 10.0, "zero damage keeps health unchanged");

        // 5. Give amount validation
        require(CocaineModule.isValidGiveAmount(1), "amount 1 must be valid");
        require(CocaineModule.isValidGiveAmount(64), "amount 64 must be valid");
        require(!CocaineModule.isValidGiveAmount(0), "amount 0 must be invalid");
        require(!CocaineModule.isValidGiveAmount(-5), "negative amount must be invalid");
        require(!CocaineModule.isValidGiveAmount(65), "amount 65 must be invalid");

        System.out.println("PASS: Cocaine stack window, cooldown, dose tiers, safe health, and give bounds verified");
    }
}
