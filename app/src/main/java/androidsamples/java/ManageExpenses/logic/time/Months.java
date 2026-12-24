package androidsamples.java.ManageExpenses.logic.time;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.repository.RecurringExpenses;

/** The rules for month groups: their names and the dates of new expenses. Pure Java. */
public final class Months {
    /** Always English, whatever the language of the phone: the name is also what CSV files match by. */
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("MMM uuuu", Locale.US);
    private static final List<String> FULL_NAMES = Arrays.asList(
        "january", "february", "march", "april", "may", "june",
        "july", "august", "september", "october", "november", "december");
    /** "Mar 2026", "March 2026", "Mar 26", "Mar'26", "Mar-2026"; also with a typographic apostrophe. */
    private static final Pattern MONTH_FIRST =
        Pattern.compile("([A-Za-z]{3,9})[\\s'\u2019-]+([0-9]{4}|[0-9]{2})");
    /** "2026-03" */
    private static final Pattern YEAR_FIRST = Pattern.compile("([0-9]{4})-([0-9]{2})");

    private Months() {}

    /** The name of a new month group, such as "Mar 2026". */
    @NonNull
    public static String format(@NonNull YearMonth month) {
        return NAME.format(month);
    }

    /**
     * Finds out whether a group from before v6 stands for a month.
     *
     * @return the month, or null if the name is anything else, such as "May" without a year
     */
    @Nullable
    public static YearMonth recognise(@NonNull String name) {
        String text = name.trim();
        int year;
        int month;
        Matcher m = MONTH_FIRST.matcher(text);
        if (m.matches()) {
            month = monthNumber(m.group(1).toLowerCase(Locale.US));
            year = Integer.parseInt(m.group(2));
            if (year < 100) year += 2000;
        } else {
            m = YEAR_FIRST.matcher(text);
            if (!m.matches()) return null;
            year = Integer.parseInt(m.group(1));
            month = Integer.parseInt(m.group(2));
        }
        // Years beyond this are more likely to be something else, such as "May 5000".
        if (month < 1 || month > 12 || year < 1970 || year > 2099) return null;
        return YearMonth.of(year, month);
    }

    /** @return 1 to 12, or 0 for anything but a full name, its first three letters or "sept" */
    private static int monthNumber(String word) {
        for (int i = 0; i < FULL_NAMES.size(); i++) {
            String full = FULL_NAMES.get(i);
            if (word.equals(full) || word.equals(full.substring(0, 3))) return i + 1;
        }
        return word.equals("sept") ? 9 : 0;
    }

    /**
     * The month to suggest for a new group: {@code current}, or the next one that no group stands
     * for and whose name is not taken.
     *
     * @param groups all groups that are not in the trash
     */
    @NonNull
    public static YearMonth nextFree(@NonNull YearMonth current,
                                     @NonNull Collection<ExpenseGroup> groups) {
        YearMonth month = current;
        while (isTaken(month, groups)) month = month.plusMonths(1);
        return month;
    }

    private static boolean isTaken(YearMonth month, Collection<ExpenseGroup> groups) {
        String name = format(month);
        for (ExpenseGroup group : groups) {
            if (month.equals(group.month) || name.equals(group.name)) return true;
        }
        return false;
    }

    /**
     * The group that an expense of this month goes to, or null if there is none yet. Data from old
     * versions may have two: the one with the usual name, as in {@link RecurringExpenses#monthGroup}.
     *
     * @param groups all groups that are not in the trash
     */
    @Nullable
    public static ExpenseGroup groupOf(@NonNull YearMonth month, @NonNull Collection<ExpenseGroup> groups) {
        String name = format(month);
        ExpenseGroup found = null;
        for (ExpenseGroup group : groups) {
            if (month.equals(group.month) && (found == null || group.name.equals(name))) found = group;
        }
        return found;
    }

    /**
     * The month group before or after another one: the nearest that exists. Two groups for the same
     * month, as an update can leave them, follow each other as on the first screen.
     *
     * @param groups all groups that are not in the trash
     * @param step -1 for the one before, 1 for the one after
     * @return null at the end, or if the group is not a month
     */
    @Nullable
    public static ExpenseGroup neighbour(@NonNull Collection<ExpenseGroup> groups,
                                         @NonNull UUID id, int step) {
        List<ExpenseGroup> months = new ArrayList<>();
        for (ExpenseGroup group : groups) if (group.isMonth()) months.add(group);
        // The other way round than on the first screen, where equal times go by name.
        months.sort(Comparator.comparing((ExpenseGroup group) -> group.month)
            .thenComparing(group -> group.createdAt)
            .thenComparing(group -> group.name, Comparator.reverseOrder()));
        for (int i = 0; i < months.size(); i++) {
            if (!months.get(i).id.equals(id)) continue;
            int found = i + step;
            return found < 0 || found >= months.size() ? null : months.get(found);
        }
        return null;
    }

    /**
     * The date that a new or duplicated expense starts with. In a month group it is inside the
     * month: now if it is this month, else the last day of a past month or the first day of a future
     * one. In a custom group it is now.
     */
    @NonNull
    public static LocalDateTime dateForNewExpense(@NonNull ExpenseGroup group,
                                                  @NonNull LocalDateTime now) {
        LocalDateTime time = now.truncatedTo(ChronoUnit.SECONDS); // as the database stores it
        if (group.month == null) return time;
        YearMonth thisMonth = YearMonth.from(now);
        if (group.month.equals(thisMonth)) return time;
        LocalDate day = group.month.isBefore(thisMonth)
            ? group.month.atEndOfMonth() : group.month.atDay(1);
        return day.atTime(time.toLocalTime());
    }
}
