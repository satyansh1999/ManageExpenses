package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the dates that v1 to v4 wrote to the database and to CSV files: "Mon, Jan 01, 2024", which
 * v4 extended with a time, "Mon, Jan 01, 2024 13:45:00".
 */
public final class LegacyDate {
    private static final List<String> MONTHS = Arrays.asList(
        "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec");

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
            int month = MONTHS.indexOf(m.group(1).substring(0, 3).toLowerCase(Locale.US)) + 1;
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

    @Nullable
    private static LocalDateTime parseInPhoneLanguage(String text, String pattern) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.getDefault());
        format.setLenient(false);
        ParsePosition end = new ParsePosition(0);
        Date date = format.parse(text, end);
        if (date == null || end.getIndex() != text.length()) return null;
        return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
    }
}
