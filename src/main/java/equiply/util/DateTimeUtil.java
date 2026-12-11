package equiply.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/**
 * Small shared helpers for turning the date/time TEXT stored in
 * Reservation and BorrowingRecord into java.time objects. Parsing never
 * throws: invalid text simply returns null so callers can show a
 * validation message instead of crashing.
 */
public class DateTimeUtil {

    // Accepted time-of-day formats, tried in order, so the Reservation
    // Form accepts "9:00 AM" style input as well as 24-hour "14:30".
    private static final DateTimeFormatter[] TIME_FORMATS = {
            DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("H:mm"),
            DateTimeFormatter.ofPattern("HH:mm")
    };

    public static LocalTime parseTime(String text) {
        if (text == null) {
            return null;
        }
        String cleaned = text.trim().toUpperCase(Locale.ENGLISH);
        for (DateTimeFormatter format : TIME_FORMATS) {
            try {
                return LocalTime.parse(cleaned, format);
            } catch (DateTimeParseException ignored) {
                // try the next accepted format
            }
        }
        return null;
    }

    // The one display format for times everywhere (forms, tables, receipts, MySQL round trips): "9:00 AM".
    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    public static String formatTime(LocalTime time) {
        return time == null ? "" : time.format(DISPLAY_TIME);
    }

    // "2026-10-25 9:00 AM" - the display format for a full date and time.
    public static String formatDateTime(LocalDateTime dateTime) {
        return dateTime == null ? "" : dateTime.toLocalDate() + " " + formatTime(dateTime.toLocalTime());
    }

    // Normalizes any accepted time text ("14:30", "9:00 am") to "2:30 PM"; returns the input unchanged if invalid.
    public static String normalizeTime(String text) {
        LocalTime t = parseTime(text);
        return t == null ? text : formatTime(t);
    }

    // Combines "2026-10-25" and "9:00 AM" into one LocalDateTime (or null if either is invalid).
    public static LocalDateTime toDateTime(String dateText, String timeText) {
        if (dateText == null) {
            return null;
        }
        try {
            LocalDate date = LocalDate.parse(dateText.trim());
            LocalTime time = parseTime(timeText);
            if (time == null) {
                return null;
            }
            return LocalDateTime.of(date, time);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
