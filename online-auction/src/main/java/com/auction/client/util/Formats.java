package com.auction.client.util;

import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Định dạng tiền và thời gian. */
public final class Formats {
    private static final Locale VIETNAM = Locale.forLanguageTag("vi-VN");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss dd/MM/yyyy");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

    private Formats() {
    }

    public static String money(long amount) {
        return NumberFormat.getIntegerInstance(VIETNAM).format(amount) + " ₫";
    }

    public static String dateTime(LocalDateTime time) {
        return TIME.format(time);
    }

    public static String clock(LocalDateTime time) {
        return CLOCK.format(time);
    }

    // Ví dụ: 3725 giây -> 01:02:05
    public static String countdown(long totalSeconds) {
        long seconds = Math.max(0, totalSeconds);
        return String.format("%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60);
    }
}
