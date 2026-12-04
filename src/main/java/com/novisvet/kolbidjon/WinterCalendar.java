package com.novisvet.kolbidjon;

import java.time.Instant;
import java.time.MonthDay;
import java.time.ZoneId;
import java.time.ZonedDateTime;

record WinterCalendar(ZoneId zone, MonthDay from, MonthDay peak, MonthDay through) {
    WinterCalendar {
        if (!within(from, through, peak)) throw new IllegalArgumentException("Peak must be within the winter season");
    }

    static WinterCalendar parse(String zone, String start, String peak, String end) {
        return new WinterCalendar(ZoneId.of(zone), day(start), day(peak), day(end));
    }

    private static MonthDay day(String text) {
        return MonthDay.parse("--" + text);
    }

    static boolean within(MonthDay from, MonthDay through, MonthDay date) {
        if (from.compareTo(through) <= 0) return date.compareTo(from) >= 0 && date.compareTo(through) <= 0;
        return date.compareTo(from) >= 0 || date.compareTo(through) <= 0;
    }

    boolean snowing(Instant now) {
        ZonedDateTime local = now.atZone(zone);
        MonthDay date = MonthDay.from(local);
        if (!within(from, through, date)) return false;
        int hourSeed = local.getDayOfYear() * 31 + local.getHour() * 17;
        int minute = local.getMinute();
        if (within(peak, through, date)) {
            int start = 2 + Math.floorMod(hourSeed, 11);
            int halfHourMinute = minute % 30;
            return halfHourMinute >= start && halfHourMinute < start + 10;
        }
        int start = 5 + Math.floorMod(hourSeed, 45);
        return minute >= start && minute < start + 3;
    }
}
