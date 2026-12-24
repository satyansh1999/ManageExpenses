package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.lifecycle.LiveData;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.CardInsightsYearAgoBinding;
import androidsamples.java.ManageExpenses.logic.insights.ChartMath;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice.Days;
import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.insights.InsightsTime;
import androidsamples.java.ManageExpenses.logic.insights.SpendingHistory;
import androidsamples.java.ManageExpenses.logic.insights.YearAgo;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.ui.common.ChoiceDialog;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;

/** Each month beside the same month a year before. */
final class YearAgoCard extends InsightsCard<YearAgo> {
    /** The question which of the two to open. */
    private static final String OPEN = "insights_year_ago_open";
    /** The month that the question is about, so that the answer still fits after a rotation. */
    private static final String ASKED = "year_ago_asked";
    private static final int ALL = -1;

    private CardInsightsYearAgoBinding mCard;
    private final List<InsightsLine> mLines = new ArrayList<>();
    private YearAgo mYearAgo;
    /** Chosen before the view was made anew; 0 for none. */
    private int mPlaceBefore;

    YearAgoCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<YearAgo> load(@NonNull InsightsData data) {
        return data.compute(() -> {
            SpendingHistory history = data.history.getValue();
            InsightsTime time = data.time.getValue();
            return history == null || time == null ? null : () -> YearAgo.of(history, time);
        }, data.history, data.time);
    }

    @NonNull
    @Override
    public View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mCard = CardInsightsYearAgoBinding.inflate(inflater, parent, false);
        InsightsLine.setCount(mCard.lines, mLines, 2);
        mLines.get(0).showSwatch(ownColour());
        mLines.get(1).showSwatch(beforeColour());
        mPlaceBefore = model().getPlace(InsightsSection.YEAR_AGO.key);
        mCard.chart.setOnChosen(place -> {
            model().setPlace(InsightsSection.YEAR_AGO.key, place);
            showNumbers();
        });
        mCard.chart.setOnOpen((month, part) -> askWhatToOpen(month));
        ViewCompat.replaceAccessibilityAction(mCard.chart, AccessibilityActionCompat.ACTION_CLICK,
            context().getString(R.string.show_expenses), null);
        ChoiceDialog.onChosen(mScreen, OPEN, this::openAnswer);
        return mCard.getRoot();
    }

    private int ownColour() {
        return MaterialColors.getColor(mCard.getRoot(), androidx.appcompat.R.attr.colorPrimary);
    }

    private int beforeColour() {
        return MaterialColors.getColor(mCard.getRoot(), attr.colorOutline);
    }

    @Override
    public void show(@NonNull YearAgo yearAgo) {
        mYearAgo = yearAgo;
        boolean compares = yearAgo.hasExpenses && yearAgo.hasComparison();
        mCard.nothing.setVisibility(compares ? View.GONE : View.VISIBLE);
        mCard.numbers.setVisibility(compares ? View.VISIBLE : View.GONE);
        mCard.shortened.setVisibility(compares && yearAgo.isShortened ? View.VISIBLE : View.GONE);
        if (!compares) {
            mCard.nothing.setText(!yearAgo.hasExpenses ? R.string.insights_no_expenses
                : yearAgo.isInFuture ? R.string.insights_year_ago_future
                : yearAgo.hasYear ? R.string.insights_year_ago_none_before
                : R.string.insights_year_ago_none);
            return;
        }
        Context context = context();
        mCard.shortened.setText(context.getString(
            R.string.insights_year_ago_shortened, YearAgo.MAX_MONTHS));
        mCard.chart.showPairs(yearAgo.months, yearAgo.currentMonth, yearAgo.firstCompared,
            yearAgo.before, yearAgo.own, beforeColour(), ownColour());
        if (mPlaceBefore > 0) mCard.chart.setPlace(mPlaceBefore);
        mPlaceBefore = 0;

        Days unfinished = yearAgo.unfinished();
        mCard.unfinished.setVisibility(unfinished == null ? View.GONE : View.VISIBLE);
        if (unfinished != null) {
            mCard.unfinished.setText(context.getString(R.string.insights_year_ago_unfinished,
                DateTimeFormatter.ofPattern("LLLL", Locale.getDefault()).format(unfinished.until),
                Ui.formatDayAndMonth(context, unfinished.until.atTime(12, 0))));
        }
        mCard.noData.setVisibility(yearAgo.firstCompared == 0 ? View.GONE : View.VISIBLE);
        if (yearAgo.firstCompared > 0) {
            mCard.noData.setText(context.getString(R.string.insights_year_ago_no_data_for,
                Ui.formatMonthRange(context, yearAgo.months.get(0),
                    yearAgo.months.get(yearAgo.firstCompared - 1))));
        }
        showNumbers();
    }

    /** Those of the month that is chosen in the chart, or of all that have a comparison. */
    private void showNumbers() {
        if (mYearAgo == null || !mYearAgo.hasComparison()) return;
        int month = mCard.chart.mPlace - 1;
        // The texts of a month can be shorter. The chart must not move below the finger.
        mCard.texts.setMinimumHeight(month < 0 ? 0 : mCard.texts.getHeight());
        boolean compared = month < 0 || mYearAgo.isCompared(month);
        Context context = context();
        String ownName = nameOf(mYearAgo.ownDays(month));
        String own = Ui.formatAmount(context, ownAmount(month));
        String beforeName = nameOf(mYearAgo.beforeDays(month));
        String before = compared ? Ui.formatAmount(context, beforeAmount(month))
            : context.getString(R.string.insights_year_ago_no_data);
        mLines.get(0).showTexts(ownName, own, null);
        mLines.get(0).setOnOpen(() -> open(month, false));
        mLines.get(1).showTexts(beforeName, before, null);
        mLines.get(1).setOnOpen(compared ? () -> open(month, true) : null);

        List<String> spoken = new ArrayList<>();
        spoken.add(context.getString(R.string.compare_group_bar, ownName, own));
        spoken.add(context.getString(R.string.compare_group_bar, beforeName, before));
        mCard.difference.setVisibility(compared ? View.VISIBLE : View.GONE);
        if (compared) {
            String difference = difference(beforeAmount(month), ownAmount(month));
            mCard.difference.setText(difference);
            spoken.add(difference);
        }
        ViewCompat.setStateDescription(mCard.chart,
            TextUtils.join(context.getString(R.string.list_separator), spoken));
    }

    private long ownAmount(int month) {
        return month < 0 ? mYearAgo.ownTotal : mYearAgo.own[month];
    }

    private long beforeAmount(int month) {
        return month < 0 ? mYearAgo.beforeTotal : mYearAgo.before[month];
    }

    /** A whole month by its name, anything else with its first and last day. */
    private String nameOf(Days days) {
        YearMonth month = YearMonth.from(days.from);
        return days.equals(new Days(month.atDay(1), month.atEndOfMonth()))
            ? Ui.formatMonth(month) : Ui.formatDateRange(context(), days.from, days.until);
    }

    private String difference(long before, long own) {
        Context context = context();
        if (own == before) return context.getString(R.string.insights_year_ago_same);
        boolean more = own > before;
        String amount = Ui.formatAmount(context, Math.abs(own - before));
        Long percent = ChartMath.change(before, own);
        if (percent == null) {
            return context.getString(
                more ? R.string.insights_year_ago_more : R.string.insights_year_ago_less, amount);
        }
        return context.getString(more ? R.string.insights_year_ago_more_percent
            : R.string.insights_year_ago_less_percent, amount, Math.abs(percent));
    }

    // Opening the expenses

    /**
     * The two bars of a month are too narrow to hit one of them, so a tap asks which one is meant.
     *
     * @param month index of the month, or -1 for all
     */
    private void askWhatToOpen(int month) {
        if (mYearAgo == null || !mYearAgo.hasComparison()) return;
        if (month >= 0 && !mYearAgo.isCompared(month)) {
            open(month, false);
            return;
        }
        model().setPlace(ASKED, month < 0 ? 0 : numberOf(mYearAgo.months.get(month)));
        Context context = context();
        ChoiceDialog.askWhatToDo(mScreen, OPEN, context.getString(R.string.insights_year_ago_open),
            new String[] {
                context.getString(R.string.compare_group_bar, nameOf(mYearAgo.ownDays(month)),
                    Ui.formatAmount(context, ownAmount(month))),
                context.getString(R.string.compare_group_bar, nameOf(mYearAgo.beforeDays(month)),
                    Ui.formatAmount(context, beforeAmount(month)))});
    }

    /** @param answer 0 for the month itself, 1 for the year before */
    private void openAnswer(int answer) {
        if (mYearAgo == null || !mYearAgo.hasComparison()) return;
        int asked = model().getPlace(ASKED);
        int month = ALL;
        for (int i = 0; i < mYearAgo.months.size(); i++) {
            if (numberOf(mYearAgo.months.get(i)) == asked) month = i;
        }
        if (asked != 0 && month == ALL) return; // the numbers have changed in the meantime
        open(month, answer == 1);
    }

    /** One for each month, never 0. */
    private static int numberOf(YearMonth month) {
        return month.getYear() * 12 + month.getMonthValue();
    }

    private void open(int month, boolean yearBefore) {
        Days days = yearBefore ? mYearAgo.beforeDays(month) : mYearAgo.ownDays(month);
        mScreen.open(SearchFilter.ALL.withDates(days.from, days.until));
    }

    @Override
    public boolean showsMonths() {
        return mCard.numbers.getVisibility() == View.VISIBLE;
    }

    @Override
    public void showHint(boolean shown) {
        mCard.hint.setVisibility(shown ? View.VISIBLE : View.GONE);
    }
}
