package androidsamples.java.ManageExpenses;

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

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import androidsamples.java.ManageExpenses.databinding.CardInsightsMonthsBinding;
import androidsamples.java.ManageExpenses.databinding.ItemInsightsPartBinding;

/**
 * A chart by month with everything around it. Every number is there as text: that of all months, or
 * those of the month below the finger.
 */
final class MonthCard {
    private final CardInsightsMonthsBinding mCard;
    private final Context mContext;
    private final List<ItemInsightsPartBinding> mRows = new ArrayList<>();
    @Nullable private Insights mInsights;
    @Nullable private Insights.MonthAmounts mSum;
    /** Each has a row; none if there is only the sum. */
    private List<Comparison.Part> mParts = new ArrayList<>();
    /** Null if the rows do not tell shares. */
    @Nullable private int[] mTotalPercents;
    /** Chosen before the view was made anew; 0 for none. */
    private int mPlaceBefore;

    /** @param onOpen receives the months and parts whose expenses the user wants to see */
    MonthCard(@NonNull CardInsightsMonthsBinding card, @StringRes int title,
              @StringRes int description, @NonNull MonthChartView.OnOpen onOpen) {
        mCard = card;
        mContext = card.getRoot().getContext();
        card.title.setText(title);
        card.chart.setContentDescription(mContext.getString(description));
        card.chart.setOnChosen(month -> showNumbers());
        card.chart.setOnOpen(onOpen);
        ViewCompat.replaceAccessibilityAction(card.chart, AccessibilityActionCompat.ACTION_CLICK,
            mContext.getString(R.string.show_expenses), null);
        // Their state comes from the choice, not from a view before a rotation.
        card.firstWay.setSaveEnabled(false);
        card.secondWay.setSaveEnabled(false);
    }

    /**
     * Lets the chosen month outlive the view, which goes when its expenses are opened.
     *
     * @param before the place in the chart that was chosen then, or 0 for none
     */
    void keepPlace(int before, @NonNull IntConsumer onChosen) {
        mPlaceBefore = before;
        mCard.chart.setOnChosen(place -> {
            onChosen.accept(place);
            showNumbers();
        });
    }

    /** As above, with the {@link InsightsViewModel} to remember the month of a section. */
    void keepPlace(@NonNull InsightsViewModel model, @NonNull InsightsSection section) {
        keepPlace(model.getPlace(section.key), place -> model.setPlace(section.key, place));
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
     * One bar per month.
     *
     * @param colour what the bars are about, or null if it is more than one thing
     */
    void showBars(@NonNull Insights insights, @NonNull Insights.MonthAmounts sum,
                  @Nullable Comparison.Part colour, @NonNull List<Comparison.Part> rows) {
        prepare(insights, sum, rows, null);
        int bars = colour == null
            ? MaterialColors.getColor(mCard.getRoot(), androidx.appcompat.R.attr.colorPrimary)
            : colourOf(colour);
        mCard.chart.show(MonthChartView.Kind.BARS, insights.months, insights.currentMonth(),
            Collections.singletonList(sum.amounts), new int[] {bars}, sum.average);
        for (ItemInsightsPartBinding row : mRows) {
            if (colour == null) showSwatch(row, null);
            else showSwatch(row, bars);
        }
        finish(sum.average);
    }

    void showLines(@NonNull Insights insights, @NonNull Insights.MonthAmounts sum,
                   @NonNull List<Comparison.Part> parts) {
        prepare(insights, sum, parts, null);
        mCard.chart.show(MonthChartView.Kind.LINES, insights.months, insights.currentMonth(),
            amountsOf(parts), new int[0], null);
        for (int i = 0; i < mRows.size(); i++) {
            showSwatch(mRows.get(i), null);
            mRows.get(i).key.setIndex(i);
            mRows.get(i).key.setVisibility(View.VISIBLE);
        }
        finish(null);
    }

    /** @param shares whether every month has the same height */
    void showStacks(@NonNull Insights insights, @NonNull Insights.MonthAmounts sum,
                    @NonNull List<Comparison.Part> parts, @NonNull int[] totalPercents,
                    boolean shares) {
        prepare(insights, sum, parts, totalPercents);
        int[] colours = new int[parts.size()];
        boolean belowZero = false;
        for (int i = 0; i < colours.length; i++) {
            colours[i] = colourOf(parts.get(i));
            showSwatch(mRows.get(i), colours[i]);
            for (long amount : parts.get(i).amounts) belowZero |= amount < 0;
        }
        mCard.chart.show(shares ? MonthChartView.Kind.SHARES : MonthChartView.Kind.STACKS,
            insights.months, insights.currentMonth(), amountsOf(parts), colours, null);
        showNote(belowZero ? R.string.compare_below_zero : 0);
        finish(null);
    }

    /** @param text 0 for none */
    void showNote(@StringRes int text) {
        mCard.note.setVisibility(text == 0 ? View.GONE : View.VISIBLE);
        if (text != 0) mCard.note.setText(text);
    }

    /** That moving the finger across the chart reads a month. */
    void showHint(boolean shown) {
        mCard.hint.setVisibility(shown ? View.VISIBLE : View.GONE);
    }

    private static List<long[]> amountsOf(List<Comparison.Part> parts) {
        List<long[]> amounts = new ArrayList<>();
        for (Comparison.Part part : parts) amounts.add(part.amounts);
        return amounts;
    }

    /** @param colour null for none */
    private static void showSwatch(ItemInsightsPartBinding row, @Nullable Integer colour) {
        row.key.setVisibility(View.GONE);
        row.swatch.setVisibility(colour == null ? View.GONE : View.VISIBLE);
        if (colour != null) row.swatch.setBackgroundTintList(ColorStateList.valueOf(colour));
    }

    private void prepare(Insights insights, Insights.MonthAmounts sum, List<Comparison.Part> rows,
                         @Nullable int[] totalPercents) {
        mInsights = insights;
        mSum = sum;
        mParts = rows;
        mTotalPercents = totalPercents;
        mCard.nothing.setVisibility(insights.hasExpensesInMonths ? View.GONE : View.VISIBLE);
        mCard.numbers.setVisibility(insights.hasExpensesInMonths ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = LayoutInflater.from(mContext);
        while (mRows.size() < rows.size()) {
            ItemInsightsPartBinding row = ItemInsightsPartBinding.inflate(inflater, mCard.rows, false);
            int index = mRows.size();
            row.getRoot().setOnClickListener(v -> mCard.chart.open(index));
            ViewCompat.replaceAccessibilityAction(row.getRoot(),
                AccessibilityActionCompat.ACTION_CLICK,
                mContext.getString(R.string.show_expenses), null);
            mCard.rows.addView(row.getRoot());
            mRows.add(row);
        }
        while (mRows.size() > rows.size()) {
            mCard.rows.removeView(mRows.remove(mRows.size() - 1).getRoot());
        }
    }

    /** When the chart has its months, of which one can be chosen. */
    private void finish(@Nullable Long average) {
        if (mPlaceBefore > 0) mCard.chart.setPlace(mPlaceBefore);
        mPlaceBefore = 0;
        mCard.average.setVisibility(average == null ? View.GONE : View.VISIBLE);
        if (average != null && mInsights != null) {
            mCard.average.setText(mContext.getResources().getQuantityString(
                R.plurals.insights_average, mInsights.averagedMonths, mInsights.averagedMonths,
                Ui.formatAmount(mContext, average)));
        }
        showNumbers();
    }

    /** Those of the month that is chosen in the chart, or of all. TalkBack reads them there. */
    private void showNumbers() {
        if (mInsights == null || mSum == null) return;
        int month = mCard.chart.mPlace - 1; // -1 for all
        String time;
        if (month < 0) {
            int count = mInsights.months.size();
            time = mContext.getResources().getQuantityString(R.plurals.insights_total, count, count);
        } else {
            YearMonth shown = mInsights.months.get(month);
            time = Ui.formatMonth(shown);
            if (month == mInsights.currentMonth()) {
                time = mContext.getString(R.string.insights_so_far, time);
            }
        }
        String amount = Ui.formatAmount(mContext, month < 0 ? mSum.total : mSum.amounts[month]);
        mCard.time.setText(time);
        mCard.amount.setText(amount);
        List<String> spoken = new ArrayList<>();
        spoken.add(mContext.getString(R.string.compare_group_bar, time, amount));
        for (int i = 0; i < mRows.size(); i++) {
            Comparison.Part part = mParts.get(i);
            long own = month < 0 ? part.total : part.amounts[month];
            String name = nameOf(part);
            if (mTotalPercents != null && own >= 0) {
                name = mContext.getString(R.string.compare_share, name,
                    month < 0 ? mTotalPercents[i] : part.percents[month]);
            }
            String text = Ui.formatAmount(mContext, own);
            mRows.get(i).name.setText(name);
            mRows.get(i).amount.setText(text);
            spoken.add(mContext.getString(R.string.compare_group_bar, name, text));
        }
        ViewCompat.setStateDescription(mCard.chart,
            TextUtils.join(mContext.getString(R.string.list_separator), spoken));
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
