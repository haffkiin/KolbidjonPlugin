package com.novisvet.kolbidjon;

import java.time.Instant;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.ZoneId;

public final class WinterCalendarCheck {
    private static void check(boolean yes, String message) {
        if (!yes) throw new AssertionError(message);
    }

    private static int snowMinutes(WinterCalendar calendar, LocalDate date) {
        int count = 0;
        Instant midnight = date.atStartOfDay(calendar.zone()).toInstant();
        for (int i = 0; i < 1440; i++) if (calendar.snowing(midnight.plusSeconds(i * 60L))) count++;
        return count;
    }

    public static void main(String[] args) {
        var c = WinterCalendar.parse("Europe/Moscow", "12-01", "12-27", "01-08");
        check(c.zone().equals(ZoneId.of("Europe/Moscow")),"uses Moscow time");
        check(snowMinutes(c, LocalDate.of(2026, 11, 30)) == 0,"not before December");
        check(snowMinutes(c, LocalDate.of(2026, 12, 4)) == 72,"snow already in early December");
        check(snowMinutes(c, LocalDate.of(2026, 12, 26)) == 72,"light schedule through Dec 26");
        check(snowMinutes(c, LocalDate.of(2026, 12, 27)) == 480,"strong schedule starts Dec 27");
        check(snowMinutes(c, LocalDate.of(2026, 12, 31)) == 480,"New Year's Eve");
        check(snowMinutes(c, LocalDate.of(2027, 1, 1)) == 480,"new year rolls over");
        check(snowMinutes(c, LocalDate.of(2027, 1, 8)) == 480,"last day included");
        check(snowMinutes(c, LocalDate.of(2027, 1, 9)) == 0,"off after last day");
        check(snowMinutes(c, LocalDate.of(2027, 12, 4)) == 72,"recurs next year");
        check(c.snowing(Instant.parse("2026-12-03T21:43:00Z")),"already Dec 4 in Moscow");
        check(WinterCalendar.within(MonthDay.of(1,1), MonthDay.of(1,1), MonthDay.of(1,1)),"same-day window");
        try {
            WinterCalendar.parse("Europe/Moscow", "12-01", "11-27", "01-08");
            throw new AssertionError("reject peak outside the season");
        } catch (IllegalArgumentException expected) { }
        System.out.println("PASS: early December snowfall, peak, Moscow time, annual rollover and invalid settings");
    }
}
