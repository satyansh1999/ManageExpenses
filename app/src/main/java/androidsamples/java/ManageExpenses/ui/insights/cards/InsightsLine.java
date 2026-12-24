package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.content.Context;
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;

import java.util.List;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.ItemInsightsLineBinding;
import androidsamples.java.ManageExpenses.logic.insights.ChartMath;
import androidsamples.java.ManageExpenses.logic.insights.Comparison;
import androidsamples.java.ManageExpenses.ui.charts.BarView;
import androidsamples.java.ManageExpenses.ui.common.CategoryLook;
import androidsamples.java.ManageExpenses.ui.motion.Entrance;
import androidsamples.java.ManageExpenses.ui.motion.MovingRows;

/**
 * A line of a section of the tab Insights: a name and its amount, with a detail, a bar, and an icon
 * or a swatch in front if it is given them. It keeps each until it is given another.
 *
 * <p>TalkBack reads the line as one: name, amount, detail. A line that opens something says so;
 * nothing else tells the two kinds apart, as in the other charts.
 */
final class InsightsLine {
    /** The lines of a list, each for one thing such as a category, which keeps its line. */
    static final class Lines {
        private final ViewGroup mParent;
        private final String mKey;
        private final MovingRows<InsightsLine> mRows;
        private int mMade;

        /**
         * @param parent has only these lines
         * @param key names the list for {@link Entrance}
         */
        Lines(@NonNull ViewGroup parent, @NonNull String key) {
            mParent = parent;
            mKey = key;
            mRows = new MovingRows<>(parent, line -> new View[] {line.view()});
        }

        /**
         * @param keys what the lines are for, each only once
         * @return one line for each, to be filled
         */
        @NonNull
        List<InsightsLine> show(@NonNull List<?> keys) {
            return mRows.show(keys, joins -> {
                InsightsLine line = new InsightsLine(mParent);
                BarView bar = line.mLine.bar;
                if (joins) bar.grow();
                // Each for itself: of a long list only a part comes into view at a time.
                else Entrance.onFirstSight(bar, mKey + "_" + mMade++, bar::grow);
                return line;
            });
        }
    }

    private final ItemInsightsLineBinding mLine;
    private boolean mOpens;

    /** Adds a line at the end of {@code parent}. */
    InsightsLine(@NonNull ViewGroup parent) {
        mLine = ItemInsightsLineBinding.inflate(
            LayoutInflater.from(parent.getContext()), parent, false);
        mLine.getRoot().setFocusable(true);
        parent.addView(mLine.getRoot());
    }

    /**
     * Adds lines at the end or removes the last ones until there are {@code count}. The others stay,
     * and with them the focus.
     *
     * @param parent has only these lines
     */
    static void setCount(@NonNull ViewGroup parent, @NonNull List<InsightsLine> lines, int count) {
        while (lines.size() < count) lines.add(new InsightsLine(parent));
        while (lines.size() > count) {
            parent.removeView(lines.remove(lines.size() - 1).mLine.getRoot());
        }
    }

    @NonNull
    View view() {
        return mLine.getRoot();
    }

    /** @param detail below the name, or null for none */
    void showTexts(@NonNull CharSequence name, @NonNull CharSequence amount,
                   @Nullable CharSequence detail) {
        mLine.name.setText(name);
        mLine.amount.setText(amount);
        mLine.detail.setText(detail);
        mLine.detail.setVisibility(detail == null ? View.GONE : View.VISIBLE);
    }

    /** What TalkBack reads instead of the texts, or null for the texts. */
    void setSpoken(@Nullable CharSequence text) {
        mLine.getRoot().setContentDescription(text);
    }

    /** @param category also "Not set" */
    void showIcon(@NonNull Comparison.Part category) {
        if (category.id == null) mLine.icon.showNotSet();
        else {
            mLine.icon.show(CategoryLook.Icon.of(category.icon),
                CategoryLook.Colour.of(category.colour));
        }
        mLine.icon.setVisibility(View.VISIBLE);
        mLine.swatch.setVisibility(View.GONE);
    }

    void showSwatch(@ColorInt int colour) {
        mLine.swatch.setBackgroundTintList(ColorStateList.valueOf(colour));
        mLine.swatch.setVisibility(View.VISIBLE);
        mLine.icon.setVisibility(View.GONE);
    }

    /** @param range the same for all bars that are compared */
    void showBar(long amount, @NonNull ChartMath.Range range, @ColorInt int colour) {
        mLine.bar.showAmount(amount, range, colour);
        mLine.bar.setVisibility(View.VISIBLE);
    }

    void hideBar() {
        mLine.bar.setVisibility(View.GONE);
    }

    /** @param open shows the expenses of the line; null if a tap does nothing */
    void setOnOpen(@Nullable Runnable open) {
        View line = mLine.getRoot();
        line.setOnClickListener(open == null ? null : v -> open.run());
        line.setClickable(open != null);
        if (mOpens == (open != null)) return; // a new background would cut off the answer to a tap
        mOpens = open != null;
        if (mOpens) {
            Context context = line.getContext();
            TypedValue background = new TypedValue();
            context.getTheme().resolveAttribute(
                androidx.appcompat.R.attr.selectableItemBackground, background, true);
            line.setBackgroundResource(background.resourceId);
            ViewCompat.replaceAccessibilityAction(line, AccessibilityActionCompat.ACTION_CLICK,
                context.getString(R.string.show_expenses), null);
        } else {
            line.setBackground(null);
            ViewCompat.removeAccessibilityAction(line, AccessibilityActionCompat.ACTION_CLICK.getId());
        }
    }
}
