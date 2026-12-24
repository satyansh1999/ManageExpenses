package androidsamples.java.ManageExpenses.data.database;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.TypeConverter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

/** Tells Room how to store the types that SQLite does not have. */
public class Converters {
    /** Text in this format sorts in date order, which lets SQL do the sorting. */
    static final DateTimeFormatter STORED_DATE =
        DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", Locale.US);

    @Nullable
    @TypeConverter
    public static UUID toUuid(@Nullable String text) {
        return text == null ? null : UUID.fromString(text);
    }

    @Nullable
    @TypeConverter
    public static String fromUuid(@Nullable UUID id) {
        return id == null ? null : id.toString();
    }

    @Nullable
    @TypeConverter
    public static LocalDateTime toDateTime(@Nullable String text) {
        return text == null ? null : LocalDateTime.parse(text, STORED_DATE);
    }

    @Nullable
    @TypeConverter
    public static String fromDateTime(@Nullable LocalDateTime date) {
        return date == null ? null : STORED_DATE.format(date);
    }

    /** As "2026-03-01". */
    @Nullable
    @TypeConverter
    public static LocalDate toDay(@Nullable String text) {
        return text == null ? null : LocalDate.parse(text);
    }

    @Nullable
    @TypeConverter
    public static String fromDay(@Nullable LocalDate day) {
        return day == null ? null : day.toString();
    }

    /** As "2026-03". */
    @Nullable
    @TypeConverter
    public static YearMonth toMonth(@Nullable String text) {
        return text == null ? null : YearMonth.parse(text);
    }

    @Nullable
    @TypeConverter
    public static String fromMonth(@Nullable YearMonth month) {
        return month == null ? null : month.toString();
    }
}
