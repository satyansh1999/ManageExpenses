package io.github.satyanshs.kakei.ui.recurring;

import android.content.Context;
import android.content.res.Resources;

import androidx.annotation.NonNull;
import androidx.annotation.PluralsRes;

import java.time.LocalDate;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.model.RecurringRule;
import io.github.satyanshs.kakei.ui.common.Ui;

/** Says in words how a {@link RecurringRule} repeats. */
final class RecurringText {
    private RecurringText() {}

    /** For example "Every 2 weeks". */
    @NonNull
    static String interval(@NonNull Resources resources, @NonNull RecurringRule rule) {
        return resources.getQuantityString(everyText(rule.unit), rule.every, rule.every);
    }

    @PluralsRes
    private static int everyText(RecurringRule.Unit unit) {
        switch (unit) {
            case DAY: return R.plurals.every_days;
            case WEEK: return R.plurals.every_weeks;
            case MONTH: return R.plurals.every_months;
            default: return R.plurals.every_years;
        }
    }

    /** For example "months", to go with a number. */
    @NonNull
    static String unit(@NonNull Resources resources, @NonNull RecurringRule.Unit unit, int every) {
        int text;
        switch (unit) {
            case DAY: text = R.plurals.unit_day; break;
            case WEEK: text = R.plurals.unit_week; break;
            case MONTH: text = R.plurals.unit_month; break;
            default: text = R.plurals.unit_year; break;
        }
        return resources.getQuantityString(text, every);
    }

    /** The next date, or why there is none. */
    @NonNull
    static String state(@NonNull Context context, @NonNull RecurringRule rule,
                        @NonNull LocalDate today) {
        LocalDate next = rule.nextDate(today);
        if (next == null) return context.getString(R.string.rule_ended);
        if (rule.paused) return context.getString(R.string.rule_paused);
        return context.getString(R.string.next_date, Ui.formatDate(context, next.atStartOfDay()));
    }
}
