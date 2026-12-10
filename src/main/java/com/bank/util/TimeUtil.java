package com.bank.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * The database stores every time in UTC. These helpers convert between UTC and the user's own time zone.
 */
public final class TimeUtil {

    private static final DateTimeFormatter DISPLAY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private TimeUtil() {
    }

    /** Current time in UTC, cut to milliseconds to match the DATETIME(3) columns. */
    public static LocalDateTime nowUtc() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
    }

    /** The moment the given local calendar day starts, as a UTC time. */
    public static LocalDateTime startOfDayUtc(LocalDate localDay) {
        return localDay.atStartOfDay(ZoneId.systemDefault())
                .withZoneSameInstant(ZoneOffset.UTC)
                .toLocalDateTime();
    }

    public static LocalDateTime startOfTodayUtc() {
        return startOfDayUtc(LocalDate.now());
    }

    /** Shows a stored UTC time in the user's own time zone. */
    public static String formatLocal(LocalDateTime utc) {
        return toLocal(utc).format(DISPLAY_FORMAT);
    }

    /** A stored UTC time as the user's local time. */
    public static LocalDateTime toLocal(LocalDateTime utc) {
        return utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }
}
