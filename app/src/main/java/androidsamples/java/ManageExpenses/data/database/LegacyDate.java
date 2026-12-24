package androidsamples.java.ManageExpenses.data.database;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the dates that v1 to v4 wrote to the database and to CSV files: "Mon, Jan 01, 2024", which
 * v4 extended with a time, "Mon, Jan 01, 2024 13:45:00".
 */
public final class LegacyDate {
    private static final List<String> MONTHS = Arrays.asList(
        "january", "february", "march", "april", "may", "june",
        "july", "august", "september", "october", "november", "december");

    // The day of the week is ignored. The month may be longer than three letters: v1 to v3 used the
    // phone's language, and some English variants write "Sept".
    private static final Pattern ENGLISH = Pattern.compile(
        "\\S+\\s+([A-Za-z]{3,9})\\.?\\s+(\\d{1,2}),\\s*(\\d{4})"
            + "(?:\\s+(\\d{1,2}):(\\d{2}):(\\d{2}))?");

    private LegacyDate() {}

    /** @return the date, at midnight if the text has no time, or null if it cannot be read */
    @Nullable
    public static LocalDateTime parse(@NonNull String text) {
        String trimmed = text.trim();
        Matcher m = ENGLISH.matcher(trimmed);
        if (m.matches()) {
            int month = englishMonth(m.group(1));
            if (month > 0) {
                boolean hasTime = m.group(4) != null;
                try {
                    return LocalDateTime.of(
                        Integer.parseInt(m.group(3)), month, Integer.parseInt(m.group(2)),
                        hasTime ? Integer.parseInt(m.group(4)) : 0,
                        hasTime ? Integer.parseInt(m.group(5)) : 0,
                        hasTime ? Integer.parseInt(m.group(6)) : 0);
                } catch (DateTimeException e) {
                    return null;
                }
            }
        }
        // v1 to v3 wrote month names in the phone's language.
        LocalDateTime local = parseInPhoneLanguage(trimmed, "EEE, MMM dd, yyyy HH:mm:ss");
        return local != null ? local : parseInPhoneLanguage(trimmed, "EEE, MMM dd, yyyy");
    }

    /**
     * Compares the whole word, not just three letters: Finnish "marrask" is November, not March.
     *
     * @return 1 to 12, or 0 if the word is not the start of an English month name
     */
    private static int englishMonth(String word) {
        String lower = word.toLowerCase(Locale.US);
        for (int i = 0; i < MONTHS.size(); i++) {
            if (MONTHS.get(i).startsWith(lower)) return i + 1;
        }
        return 0;
    }

    @Nullable
    private static LocalDateTime parseInPhoneLanguage(String text, String pattern) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.getDefault());
        format.setLenient(false);
        // Not the phone's zone, where midnight may not exist on the day that summer time starts.
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        ParsePosition end = new ParsePosition(0);
        Date date = format.parse(text, end);
        if (date == null || end.getIndex() != text.length()) return null;
        return LocalDateTime.ofInstant(date.toInstant(), ZoneOffset.UTC);
    }
}
