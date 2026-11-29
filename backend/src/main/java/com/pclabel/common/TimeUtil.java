package com.pclabel.common;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

public final class TimeUtil {
    public static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private TimeUtil() {
    }

    public static String now() {
        return LocalDateTime.now(ZoneOffset.UTC).format(FMT);
    }

    public static String afterMinutes(long minutes) {
        return LocalDateTime.now(ZoneOffset.UTC).plusMinutes(minutes).format(FMT);
    }

    public static String format(LocalDateTime time) {
        return time.format(FMT);
    }
}
