package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import java.time.LocalDate;
import java.time.YearMonth;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.CardInsightsCalendarBinding;
import androidsamples.java.ManageExpenses.logic.insights.Insights;
import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.time.Week;
import androidsamples.java.ManageExpenses.ui.charts.HeatmapView;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;

/** The days of one month. */
final class CalendarCard extends InsightsCard<Insights> {
    private static final float DISABLED_ALPHA = 0.38f;

    private CardInsightsCalendarBinding mCard;
    private Insights mInsights;

    CalendarCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<Insights> load(@NonNull InsightsData data) {
        return data.insights(InsightsSection.CALENDAR);
    }

    @NonNull
    @Override
    public View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mCard = CardInsightsCalendarBinding.inflate(inflater, parent, false);
        mCard.previous.setOnClickListener(v -> move(-1));
        mCard.next.setOnClickListener(v -> move(1));
        mCard.days.setOnOpen(day -> {
            if (mInsights == null) return;
            LocalDate date = mInsights.calendar.month.atDay(day);
            mScreen.open(SearchFilter.ALL.withDates(date, date));
        });
        addLevels(mCard.levels);
        return mCard.getRoot();
    }

    /** What the shades of {@link HeatmapView#colourOf} are, from the least to the most. */
    static void addLevels(@NonNull LinearLayout levels) {
        Context context = levels.getContext();
        float dp = context.getResources().getDisplayMetrics().density;
        for (int level = 0; level <= Insights.LEVELS; level++) {
            View swatch = new View(context);
            swatch.setBackgroundResource(R.drawable.bg_swatch);
            swatch.setBackgroundTintList(
                ColorStateList.valueOf(HeatmapView.colourOf(levels, level)));
            LinearLayout.LayoutParams size =
                new LinearLayout.LayoutParams(Math.round(14 * dp), Math.round(14 * dp));
            size.setMarginEnd(Math.round(3 * dp));
            levels.addView(swatch, size);
        }
    }

    private void move(int months) {
        if (mInsights == null) return;
        YearMonth month = mInsights.calendar.month.plusMonths(months);
        model().setCalendarMonth(month.equals(YearMonth.from(mInsights.today)) ? null : month);
    }

    @Override
    public void show(@NonNull Insights insights) {
        mInsights = insights;
        Context context = context();
        Insights.CalendarMonth calendar = insights.calendar;
        mCard.month.setText(Ui.formatMonth(calendar.month));
        mCard.total.setText(Ui.formatAmount(context, calendar.total));
        enable(mCard.previous, calendar.hasPrevious);
        enable(mCard.next, calendar.hasNext);
        mCard.days.show(calendar, insights.today, Week.firstDay(Currencies.locale(context)),
            day -> context.getString(R.string.compare_group_bar,
                describe(calendar.month.atDay(day)),
                Ui.formatAmount(context, calendar.amounts[day - 1])));
        mCard.highest.setText(calendar.highest == 0
            ? context.getString(R.string.insights_nothing_spent)
            : context.getString(R.string.insights_highest_day,
                describe(calendar.month.atDay(calendar.highest)),
                Ui.formatAmount(context, calendar.amounts[calendar.highest - 1])));
    }

    private static void enable(ImageButton button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1 : DISABLED_ALPHA);
    }

    private String describe(LocalDate date) {
        return Ui.formatDate(context(), date.atTime(12, 0)); // midnight may not exist
    }
}
