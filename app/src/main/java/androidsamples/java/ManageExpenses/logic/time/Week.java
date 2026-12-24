package androidsamples.java.ManageExpenses.logic.time;

import android.icu.util.Calendar;

import androidx.annotation.NonNull;

import java.time.DayOfWeek;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** What a week looks like where the user lives. */
public final class Week {
    private Week() {}

    @NonNull
    public static DayOfWeek firstDay(@NonNull Locale locale) {
        return dayOf(Calendar.getInstance(locale).getFirstDayOfWeek());
    }

    /**
     * Friday and Saturday in some countries, and Saturday and Sunday in all others. Also in those,
     * such as India, for which Android knows only Sunday: many people there are free on both.
     */
    @NonNull
    public static Set<DayOfWeek> weekend(@NonNull Locale locale) {
        Calendar.WeekData week = Calendar.getInstance(locale).getWeekData();
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        DayOfWeek last = dayOf(week.weekendCease);
        for (DayOfWeek day = dayOf(week.weekendOnset); days.add(day) && day != last; ) {
            day = day.plus(1);
        }
        if (days.contains(DayOfWeek.SUNDAY)) days.add(DayOfWeek.SATURDAY);
        return days;
    }

    /** Android counts from Sunday, which is 1. */
    private static DayOfWeek dayOf(int calendarDay) {
        return DayOfWeek.SUNDAY.plus(calendarDay - 1);
    }
}
