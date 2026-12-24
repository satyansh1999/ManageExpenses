package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.content.Context;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.CardInsightsWeekdaysBinding;
import androidsamples.java.ManageExpenses.databinding.ItemCompareBarBinding;
import androidsamples.java.ManageExpenses.logic.insights.ChartMath;
import androidsamples.java.ManageExpenses.logic.insights.Insights;
import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.logic.time.Week;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;
import androidsamples.java.ManageExpenses.ui.motion.Entrance;

/** What is spent on average on each day of the week. */
final class WeekdaysCard extends InsightsCard<Insights> {
    private static final int DAYS_OF_WEEK = 7;

    private CardInsightsWeekdaysBinding mCard;
    private WeekTimeChooser mTime;
    private final List<ItemCompareBarBinding> mRows = new ArrayList<>();

    WeekdaysCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<Insights> load(@NonNull InsightsData data) {
        return data.insights(InsightsSection.WEEKDAYS);
    }

    @NonNull
    @Override
    public View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mCard = CardInsightsWeekdaysBinding.inflate(inflater, parent, false);
        mTime = new WeekTimeChooser(mScreen, "insights_week", mCard.duration,
            choice -> choice.weekSpan, choice -> choice.weekDates, (choice, span, dates) -> {
                choice.weekSpan = span;
                choice.weekDates = dates;
            });
        mCard.withoutRecurring.setSaveEnabled(false);
        mCard.withoutRecurring.setOnClickListener(v -> {
            boolean without = mCard.withoutRecurring.isChecked();
            model().change(choice -> choice.withoutRecurring = without);
        });
        for (int i = 0; i < DAYS_OF_WEEK; i++) {
            ItemCompareBarBinding row = ItemCompareBarBinding.inflate(inflater, mCard.averages, false);
            row.getRoot().setBackground(null); // a tap does nothing: no filter has weekdays
            row.getRoot().setFocusable(true); // so that TalkBack reads the row as one
            mCard.averages.addView(row.getRoot());
            mRows.add(row);
            Entrance.onFirstSight(row.bar, InsightsSection.WEEKDAYS.key + "_" + i, row.bar::grow);
        }
        return mCard.getRoot();
    }

    @Override
    public void show(@NonNull Insights insights) {
        mTime.show(insights.choice);
        mCard.withoutRecurring.setChecked(insights.choice.withoutRecurring);
        Insights.Weekdays weekdays = insights.weekdays;
        int visibility = weekdays == null ? View.GONE : View.VISIBLE;
        mCard.range.setVisibility(visibility);
        mCard.averages.setVisibility(visibility);
        if (weekdays == null) {
            mCard.summary.setText(insights.hasWeek
                ? R.string.insights_choose_longer : R.string.insights_weekdays_short);
            return;
        }
        Context context = context();
        mCard.range.setText(context.getString(R.string.insights_weekdays_range,
            Ui.formatShortDate(context, weekdays.from), Ui.formatShortDate(context, weekdays.until)));
        mCard.summary.setText(context.getString(R.string.insights_weekdays_summary,
            Ui.formatAmount(context, weekdays.weekday), Ui.formatAmount(context, weekdays.weekend)));
        ChartMath.Range range = ChartMath.Range.of(Collections.singleton(weekdays.averages));
        Locale locale = Currencies.locale(context);
        Set<DayOfWeek> weekend = Week.weekend(locale);
        int main = MaterialColors.getColor(mCard.getRoot(), androidx.appcompat.R.attr.colorPrimary);
        int other = MaterialColors.getColor(mCard.getRoot(), attr.colorTertiary);
        for (int i = 0; i < DAYS_OF_WEEK; i++) {
            DayOfWeek day = Week.firstDay(locale).plus(i);
            long average = weekdays.averages[day.ordinal()];
            boolean isWeekend = weekend.contains(day);
            ItemCompareBarBinding row = mRows.get(i);
            row.name.setText(day.getDisplayName(TextStyle.FULL_STANDALONE, locale));
            row.name.setTypeface(isWeekend ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            row.amount.setText(Ui.formatAmount(context, average));
            row.bar.showAmount(average, range, isWeekend ? other : main);
        }
    }
}
