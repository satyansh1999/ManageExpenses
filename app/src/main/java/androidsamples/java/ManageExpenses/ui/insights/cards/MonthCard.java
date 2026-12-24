package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.CardInsightsMonthsBinding;
import androidsamples.java.ManageExpenses.databinding.ItemInsightsPartBinding;
import androidsamples.java.ManageExpenses.logic.insights.Comparison;
import androidsamples.java.ManageExpenses.logic.insights.Insights;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.insights.InsightsTime;
import androidsamples.java.ManageExpenses.logic.insights.MonthChoice;
import androidsamples.java.ManageExpenses.ui.charts.MonthChartView;
import androidsamples.java.ManageExpenses.ui.charts.SeeExpenses;
import androidsamples.java.ManageExpenses.ui.common.CategoryLook;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.InsightsViewModel;
import androidsamples.java.ManageExpenses.ui.motion.Entrance;
import androidsamples.java.ManageExpenses.ui.motion.MovingRows;

/**
 * A chart by month with everything around it. Every number is there as text: that of all months, of
 * the selected month, or of the one below the finger. What can be selected and followed is in {@link
 * MonthChoice}.
 */
final class MonthCard {
    interface OnOpen {
        /**
         * @param month index of the month, or -1 for all
         * @param part index of the part, or -1 for all
         */
        void open(int month, int part);
    }

    private final CardInsightsMonthsBinding mCard;
    private final Context mContext;
    private final OnOpen mOnOpen;
    private final CardAmount mAmount;
    private final MovingRows<ItemInsightsPartBinding> mMovingRows;
    private List<ItemInsightsPartBinding> mRows = new ArrayList<>();
    @Nullable private InsightsTime mTime;
    @Nullable private Insights.MonthAmounts mSum;
    /** Each has a row; none if there is only the sum. */
    private List<Comparison.Part> mParts = new ArrayList<>();
    /** Null if the rows do not tell shares. */
    @Nullable private int[] mTotalPercents;
    /** Whether the expenses that it opens are always those of all parts. */
    private boolean mOpensAllParts;
    @NonNull private Runnable mKeepChosen = () -> {};

    /** @param onOpen receives the month and part whose expenses the user wants to see */
    MonthCard(@NonNull CardInsightsMonthsBinding card, @StringRes int title,
              @StringRes int description, @NonNull OnOpen onOpen) {
        mCard = card;
        mContext = card.getRoot().getContext();
        mOnOpen = onOpen;
        mAmount = new CardAmount(card.amount);
        mMovingRows = new MovingRows<>(card.rows, row -> new View[] {row.getRoot()});
        card.title.setText(title);
        card.chart.setContentDescription(mContext.getString(description));
        card.chart.setOnChosen(month -> showNumbers());
        // Their state comes from the choice, not from a view before a rotation.
        card.firstWay.setSaveEnabled(false);
        card.secondWay.setSaveEnabled(false);
    }

    /** Lets what is chosen outlive the view, and the chart grow when it is first seen. */
    void keepChosen(@NonNull InsightsViewModel model, @NonNull InsightsSection section) {
        MonthChartView chart = mCard.chart;
        chart.restore(model.getMonth(section), model.getFollowed(section));
        mKeepChosen = () -> model.keepChosen(section, chart.selectedMonth(), chart.followed());
        Entrance.onFirstSight(chart, section.key, chart::grow);
    }

    /** For parts whose expenses cannot be opened alone. */
    void openAllParts() {
        mOpensAllParts = true;
    }

    /** The two chips for how to show the numbers; {@code onSecond} receives whether it is the second. */
    void setWays(@StringRes int first, @StringRes int second,
                 @NonNull Consumer<Boolean> onSecond) {
        mCard.options.setVisibility(View.VISIBLE);
        mCard.firstWay.setText(first);
        mCard.secondWay.setText(second);
        mCard.firstWay.setOnClickListener(v -> choose(false, onSecond));
        mCard.secondWay.setOnClickListener(v -> choose(true, onSecond));
    }

    private void choose(boolean second, Consumer<Boolean> onSecond) {
        showWays(true, second); // a tap on the one that is chosen would turn it off
        onSecond.accept(second);
    }

    void showWays(boolean shown, boolean second) {
        mCard.firstWay.setVisibility(shown ? View.VISIBLE : View.GONE);
        mCard.secondWay.setVisibility(shown ? View.VISIBLE : View.GONE);
        mCard.firstWay.setChecked(!second);
        mCard.secondWay.setChecked(second);
    }

    /**
     * Whether there is a chart. Call it before the numbers are shown.
     *
     * @param text what to say in place of it, or 0 if there is one
     */
    void showNothing(@StringRes int text) {
        mCard.nothing.setVisibility(text == 0 ? View.GONE : View.VISIBLE);
        mCard.numbers.setVisibility(text == 0 ? View.VISIBLE : View.GONE);
        if (text != 0) mCard.nothing.setText(text);
    }

    /**
     * One bar per month.
     *
     * @param averagedMonths how many months the average of {@code sum} is made of
     * @param colour what the bars are about, or null if it is more than one thing
     */
    void showBars(@NonNull InsightsTime time, @NonNull Insights.MonthAmounts sum,
                  int averagedMonths, @Nullable Comparison.Part colour,
                  @NonNull List<Comparison.Part> rows) {
        prepare(time, sum, rows, null);
        int bars = colour == null
            ? MaterialColors.getColor(mCard.getRoot(), androidx.appcompat.R.attr.colorPrimary)
            : colourOf(colour);
        int[] colours = new int[rows.size()];
        Arrays.fill(colours, bars);
        mCard.chart.showBars(time.months, time.currentMonth(), sum.amounts, bars,
            chartParts(rows, colours), sum.average);
        for (ItemInsightsPartBinding row : mRows) {
            if (colour == null) showSwatch(row, null);
            else showSwatch(row, bars);
        }
        finish(sum.average, averagedMonths);
    }

    void showLines(@NonNull InsightsTime time, @NonNull Insights.MonthAmounts sum,
                   @NonNull List<Comparison.Part> parts) {
        prepare(time, sum, parts, null);
        mCard.chart.show(MonthChartView.Kind.LINES, time.months, time.currentMonth(),
            chartParts(parts, new int[parts.size()]));
        for (int i = 0; i < mRows.size(); i++) {
            showSwatch(mRows.get(i), null);
            mRows.get(i).key.setIndex(i);
            mRows.get(i).key.setVisibility(View.VISIBLE);
        }
        finish(null, 0);
    }

    /**
     * The parts in their own colours.
     *
     * @param shares whether every month has the same height
     */
    void showStacks(@NonNull InsightsTime time, @NonNull Insights.MonthAmounts sum,
                    @NonNull List<Comparison.Part> parts, @NonNull int[] totalPercents,
                    boolean shares) {
        int[] colours = new int[parts.size()];
        for (int i = 0; i < colours.length; i++) colours[i] = colourOf(parts.get(i));
        showStacks(time, sum, parts, colours, totalPercents, shares);
    }

    /** @param colours one per part */
    void showStacks(@NonNull InsightsTime time, @NonNull Insights.MonthAmounts sum,
                    @NonNull List<Comparison.Part> parts, @NonNull int[] colours,
                    @NonNull int[] totalPercents, boolean shares) {
        prepare(time, sum, parts, totalPercents);
        boolean belowZero = false;
        for (int i = 0; i < colours.length; i++) {
            showSwatch(mRows.get(i), colours[i]);
            for (long amount : parts.get(i).amounts) belowZero |= amount < 0;
        }
        mCard.chart.show(shares ? MonthChartView.Kind.SHARES : MonthChartView.Kind.STACKS,
            time.months, time.currentMonth(), chartParts(parts, colours));
        showNote(belowZero ? R.string.compare_below_zero : 0);
        finish(null, 0);
    }

    /** @param text 0 for none */
    void showNote(@StringRes int text) {
        mCard.note.setVisibility(text == 0 ? View.GONE : View.VISIBLE);
        if (text != 0) mCard.note.setText(text);
    }

    boolean showsMonths() {
        return mCard.numbers.getVisibility() == View.VISIBLE;
    }

    /** That moving the finger across the chart reads a month. */
    void showHint(boolean shown) {
        mCard.hint.setVisibility(shown ? View.VISIBLE : View.GONE);
    }

    private static List<MonthChartView.Part> chartParts(List<Comparison.Part> parts, int[] colours) {
        List<MonthChartView.Part> all = new ArrayList<>();
        for (int i = 0; i < colours.length; i++) {
            all.add(new MonthChartView.Part(keyOf(parts.get(i)), parts.get(i).amounts, colours[i]));
        }
        return all;
    }

    /** Stays the same when the time or the way to show it changes. */
    private static String keyOf(Comparison.Part part) {
        return part.id != null ? part.id.toString() : part.name == null ? "" : part.name;
    }

    /** @param colour null for none */
    private static void showSwatch(ItemInsightsPartBinding row, @Nullable Integer colour) {
        row.key.setVisibility(View.GONE);
        row.swatch.setVisibility(colour == null ? View.GONE : View.VISIBLE);
        if (colour != null) row.swatch.setBackgroundTintList(ColorStateList.valueOf(colour));
    }

    private void prepare(InsightsTime time, Insights.MonthAmounts sum, List<Comparison.Part> rows,
                         @Nullable int[] totalPercents) {
        mTime = time;
        mSum = sum;
        mParts = rows;
        mTotalPercents = totalPercents;
        List<String> keys = new ArrayList<>();
        for (Comparison.Part part : rows) keys.add(keyOf(part));
        mRows = mMovingRows.show(keys, joins -> ItemInsightsPartBinding.inflate(
            LayoutInflater.from(mContext), mCard.rows, true));
        for (int i = 0; i < rows.size(); i++) {
            setCanBeFollowed(mRows.get(i).getRoot(), rows.size() > 1, keys.get(i));
        }
    }

    private void setCanBeFollowed(View row, boolean canBeFollowed, String key) {
        row.setOnClickListener(canBeFollowed ? v -> mCard.chart.follow(key) : null);
        row.setClickable(canBeFollowed);
        row.setFocusable(true); // also without a click, so that TalkBack reads the row as one
        if (!canBeFollowed) row.setBackground(null);
        else if (row.getBackground() == null) row.setBackgroundResource(R.drawable.bg_part_row);
    }

    /** When the chart has its months, of which one can be chosen. */
    private void finish(@Nullable Long average, int averagedMonths) {
        mCard.average.setVisibility(average == null ? View.GONE : View.VISIBLE);
        if (average != null) {
            mCard.average.setText(mContext.getResources().getQuantityString(
                R.plurals.insights_average, averagedMonths, averagedMonths,
                Ui.formatAmount(mContext, average)));
        }
        showNumbers();
    }

    /** Those of the month that the chart is about now, or of all. TalkBack reads them there. */
    private void showNumbers() {
        if (mTime == null || mSum == null) return;
        MonthChartView chart = mCard.chart;
        mKeepChosen.run();
        int month = chart.mPlace - 1; // -1 for all
        int followed = chart.indexOfFollowed();
        // The texts of a month can be shorter. The chart must not move below the finger.
        mCard.header.setMinimumHeight(month < 0 && followed < 0 ? 0 : mCard.header.getHeight());
        long shown = followed < 0 ? amountOf(mSum.total, mSum.amounts, month)
            : amountOf(mParts.get(followed).total, mParts.get(followed).amounts, month);
        String time = describe(month, followed);
        mCard.time.setText(time);
        mAmount.show(shown, chart.isBeingRead());

        List<String> spoken = new ArrayList<>();
        spoken.add(mContext.getString(
            R.string.compare_group_bar, time, Ui.formatAmount(mContext, shown)));
        for (int i = 0; i < mRows.size(); i++) {
            Comparison.Part part = mParts.get(i);
            long own = amountOf(part.total, part.amounts, month);
            String name = nameOf(part);
            if (mTotalPercents != null && own >= 0) {
                name = mContext.getString(R.string.compare_share, name,
                    month < 0 ? mTotalPercents[i] : part.percents[month]);
            }
            String text = Ui.formatAmount(mContext, own);
            mRows.get(i).name.setText(name);
            mRows.get(i).amount.setText(text);
            spoken.add(mContext.getString(R.string.compare_group_bar, name, text));
            View row = mRows.get(i).getRoot();
            row.setSelected(i == followed);
            if (mRows.size() == 1) { // it can have been one of several before
                ViewCompat.removeAccessibilityAction(
                    row, AccessibilityActionCompat.ACTION_CLICK.getId());
                continue;
            }
            ViewCompat.replaceAccessibilityAction(row, AccessibilityActionCompat.ACTION_CLICK,
                mContext.getString(i == followed ? R.string.insights_follow_no_more
                    : R.string.insights_follow), null);
        }
        ViewCompat.setStateDescription(chart,
            TextUtils.join(mContext.getString(R.string.list_separator), spoken));

        showButton(chart.selected() - 1, followed);
    }

    /**
     * For what is selected and followed; what a finger reads changes nothing. It does not scroll into
     * view after a tap: the chart would move away below a second one.
     */
    private void showButton(int month, int followed) {
        // A single part cannot be followed, but the card is about it alone.
        if (month < 0 && followed < 0 && mParts.size() != 1) {
            SeeExpenses.hide(mCard.seeExpenses);
            return;
        }
        boolean opensMore = mOpensAllParts && followed >= 0;
        String of = describe(month, opensMore ? -1 : followed);
        mCard.seeExpenses.setText(
            opensMore ? R.string.insights_see_all_expenses : R.string.see_expenses);
        SeeExpenses.show(mCard.seeExpenses, of, false, () -> mOnOpen.open(month, followed));
        if (opensMore) { // says what it shows
            mCard.seeExpenses.setContentDescription(mContext.getString(
                R.string.compare_group_bar, mCard.seeExpenses.getText(), of));
        }
    }

    private static long amountOf(long total, long[] amounts, int month) {
        return month < 0 ? total : amounts[month];
    }

    /**
     * What an amount is of.
     *
     * @param month -1 for all
     * @param part -1 for all
     */
    private String describe(int month, int part) {
        String time;
        if (month < 0) {
            time = InsightsCard.describeTotal(mContext, mTime);
        } else if (mTime.isWhole(month)) {
            time = Ui.formatMonth(mTime.months.get(month));
            if (month == mTime.currentMonth()) {
                time = mContext.getString(R.string.insights_so_far, time);
            }
        } else {
            time = Ui.formatDateRange(mContext, mTime.firstDay(month), mTime.lastDay(month));
        }
        return part < 0 ? time : mContext.getString(
            R.string.insights_part_in_time, nameOf(mParts.get(part)), time);
    }

    private String nameOf(Comparison.Part part) {
        return part.name == null ? mContext.getString(R.string.not_set) : part.name;
    }

    @ColorInt
    private int colourOf(Comparison.Part part) {
        return part.colour == null
            ? MaterialColors.getColor(mCard.getRoot(), attr.colorOnSurfaceVariant)
            : CategoryLook.Colour.of(part.colour).in(mContext);
    }
}
