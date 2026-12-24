package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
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
import androidsamples.java.ManageExpenses.ui.charts.SeeExpenses;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;
import androidsamples.java.ManageExpenses.ui.insights.InsightsViewModel;
import androidsamples.java.ManageExpenses.ui.motion.Entrance;

/** The days of one month. */
final class CalendarCard extends InsightsCard<Insights> {
    private static final float DISABLED_ALPHA = 0.38f;

    /** The chosen day, as its number since 1970; see {@link InsightsViewModel#getPlace}. */
    private static final String DAY = InsightsSection.CALENDAR.key + "_day";

    private CardInsightsCalendarBinding mCard;
    private RollingAmount mAmount;
    private Insights mInsights;
    /** On the screen: that of {@link #mInsights}, or one beside it that the user has moved to. */
    private Insights.CalendarMonth mMonth;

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
        mCard.days.setListener(new HeatmapView.Listener() {
            @Override
            public void onChosen(int day) {
                model().setPlace(DAY, day == 0 ? 0 : (int) mMonth.month.atDay(day).toEpochDay());
                showAmount(day, false);
                showButton(day, true);
            }

            @Override
            public void onLookedAt(int day) {
                showAmount(day == 0 ? chosenDay() : day, day != 0);
            }

            @Override
            public void onOpen(int day) {
                open(day);
            }

            @Override
            public void onSwiped(int months) {
                move(months);
            }
        });
        mAmount = new RollingAmount(mCard.total);
        Entrance.onFirstSight(mCard.days, InsightsSection.CALENDAR.key, mCard.days::darken);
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

    /** The month beside is there at once. Others follow when they are worked out. */
    private void move(int months) {
        if (mMonth == null || !mMonth.month.equals(wantedMonth())) return; // one is on its way
        YearMonth month = mMonth.month.plusMonths(months);
        model().setCalendarMonth(month.equals(YearMonth.from(mInsights.today)) ? null : month);
        Insights.CalendarMonth near = near(mMonth, months);
        if (near != null) showMonth(near);
    }

    private YearMonth wantedMonth() {
        YearMonth month = model().getCalendarMonth();
        return month == null ? YearMonth.from(mInsights.today) : month;
    }

    @Override
    public void show(@NonNull Insights insights) {
        mInsights = insights;
        // The numbers of a month that the user has left again come too late.
        if (mMonth == null || insights.calendar.month.equals(wantedMonth())) {
            showMonth(insights.calendar);
        }
    }

    private void showMonth(Insights.CalendarMonth month) {
        mMonth = month;
        Context context = context();
        int chosen = chosenDay();
        if (chosen == 0) model().setPlace(DAY, 0); // it was in another month
        enable(mCard.previous, month.hasPrevious);
        enable(mCard.next, month.hasNext);
        mCard.days.show(month, near(month, -1), near(month, 1), mInsights.today,
            Week.firstDay(Currencies.locale(context)), chosen,
            day -> context.getString(R.string.compare_group_bar, describe(day),
                Ui.formatAmount(context, month.amounts[day - 1])));
        showAmount(chosen, false);
        showButton(chosen, false);
        mCard.highest.setText(month.highest == 0
            ? context.getString(R.string.insights_nothing_spent)
            : context.getString(R.string.insights_highest_day, describe(month.highest),
                Ui.formatAmount(context, month.amounts[month.highest - 1])));
    }

    /** @return null if there is none, or if it is not worked out yet */
    @Nullable
    private Insights.CalendarMonth near(Insights.CalendarMonth month, int months) {
        YearMonth wanted = month.month.plusMonths(months);
        for (Insights.CalendarMonth near : new Insights.CalendarMonth[] {
            mInsights.calendar, mInsights.calendarBefore, mInsights.calendarAfter}) {
            if (near != null && near.month.equals(wanted)) return near;
        }
        return null;
    }

    /** @return 0 if no day of this month is chosen */
    private int chosenDay() {
        int place = model().getPlace(DAY);
        LocalDate day = LocalDate.ofEpochDay(place);
        return place != 0 && YearMonth.from(day).equals(mMonth.month) ? day.getDayOfMonth() : 0;
    }

    /** Above the calendar: a day with its amount, or the whole month if the day is 0. */
    private void showAmount(int day, boolean isFollowing) {
        String name = day == 0 ? Ui.formatMonth(mMonth.month) : describe(day);
        // Setting the same text again would make a screen reader say it again.
        if (!name.contentEquals(mCard.month.getText())) mCard.month.setText(name);
        mAmount.show(day == 0 ? mMonth.total : mMonth.amounts[day - 1], isFollowing);
    }

    private void showButton(int day, boolean isTapped) {
        if (day == 0) SeeExpenses.hide(mCard.seeExpenses);
        else SeeExpenses.show(mCard.seeExpenses, describe(day), isTapped, () -> open(day));
    }

    private void open(int day) {
        LocalDate date = mMonth.month.atDay(day);
        mScreen.open(SearchFilter.ALL.withDates(date, date));
    }

    private static void enable(ImageButton button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1 : DISABLED_ALPHA);
    }

    private String describe(int day) {
        // Midnight may not exist.
        return Ui.formatDate(context(), mMonth.month.atDay(day).atTime(12, 0));
    }
}
