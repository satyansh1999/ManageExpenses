package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;
import androidx.room.TypeConverter;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

/** Tells Room how to store the types that SQLite does not have. */
public class Converters {
    /** Text in this format sorts in date order, which lets SQL do the sorting. */
    static final DateTimeFormatter STORED_DATE =
        DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", Locale.US);

    @TypeConverter
    public static UUID toUuid(@NonNull String text) {
        return UUID.fromString(text);
    }

    @TypeConverter
    public static String fromUuid(@NonNull UUID id) {
        return id.toString();
    }

    @TypeConverter
    public static LocalDateTime toDate(@NonNull String text) {
        return LocalDateTime.parse(text, STORED_DATE);
    }

    @TypeConverter
    public static String fromDate(@NonNull LocalDateTime date) {
        return STORED_DATE.format(date);
    }
}
