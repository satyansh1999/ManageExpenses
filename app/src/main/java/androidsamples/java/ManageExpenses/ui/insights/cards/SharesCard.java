package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.content.Context;
import android.graphics.Rect;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.lifecycle.LiveData;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.databinding.CardInsightsSharesBinding;
import androidsamples.java.ManageExpenses.logic.insights.CategoryShares;
import androidsamples.java.ManageExpenses.logic.insights.ChartMath;
import androidsamples.java.ManageExpenses.logic.insights.Comparison;
import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.insights.InsightsTime;
import androidsamples.java.ManageExpenses.logic.insights.SpendingHistory;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.ui.common.CategoryLook;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;

/** How much of the money each category took. */
final class SharesCard extends InsightsCard<CategoryShares> {
    /** Lines of a long list, before the button that shows all. */
    private static final int FEW = 8;
    /** Remembers whether all are shown. */
    private static final String SHOWS_ALL = "shares_all";

    private CardInsightsSharesBinding mCard;
    private InsightsLine.Lines mLines;
    private RollingAmount mTotal;
    @Nullable private CategoryShares mShares;

    SharesCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<CategoryShares> load(@NonNull InsightsData data) {
        return data.compute(() -> {
            SpendingHistory history = data.history.getValue();
            List<Category> categories = data.categories.getValue();
            InsightsTime time = data.time.getValue();
            return history == null || categories == null || time == null ? null
                : () -> CategoryShares.of(history, categories, time);
        }, data.history, data.categories, data.time);
    }

    @NonNull
    @Override
    public View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mCard = CardInsightsSharesBinding.inflate(inflater, parent, false);
        mLines = new InsightsLine.Lines(mCard.lines, InsightsSection.SHARES.key);
        mTotal = new RollingAmount(mCard.amount);
        mCard.total.setOnClickListener(v -> {
            if (mShares != null) mScreen.open(mShares.time.during(-1, SearchFilter.ALL));
        });
        ViewCompat.replaceAccessibilityAction(mCard.total, AccessibilityActionCompat.ACTION_CLICK,
            context().getString(R.string.show_expenses), null);
        mCard.more.setOnClickListener(v -> showAll(model().getPlace(SHOWS_ALL) == 0));
        return mCard.getRoot();
    }

    @Override
    public void show(@NonNull CategoryShares shares) {
        mShares = shares;
        Context context = context();
        boolean isEmpty = shares.categories.isEmpty();
        mCard.total.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        mCard.nothing.setVisibility(shares.largest == 0 ? View.VISIBLE : View.GONE);
        mCard.nothing.setText(
            isEmpty ? R.string.insights_no_expenses : R.string.insights_nothing_to_divide);
        // The sentence above says it already if there are no shares at all.
        mCard.note.setVisibility(
            shares.hasBelowZero && shares.largest > 0 ? View.VISIBLE : View.GONE);
        mCard.time.setText(describeTotal(context, shares.time));
        mTotal.show(shares.total, false);
        showLines(shares);
    }

    private void showAll(boolean all) {
        if (mShares == null) return;
        model().setPlace(SHOWS_ALL, all ? 1 : 0);
        showLines(mShares);
        if (all) return;
        // The button moves up with the end of the list. It must not leave the screen, or the user
        // would suddenly be in another section. Its new place is known after the next layout.
        View more = mCard.more;
        more.post(() -> more.requestRectangleOnScreen(
            new Rect(0, 0, more.getWidth(), more.getHeight()), true));
    }

    private void showLines(CategoryShares shares) {
        Context context = context();
        int count = shares.categories.size();
        boolean isLong = count > FEW + 1; // a button in place of a single line would save nothing
        boolean showsAll = model().getPlace(SHOWS_ALL) != 0;
        mCard.more.setVisibility(isLong ? View.VISIBLE : View.GONE);
        mCard.more.setText(showsAll ? context.getString(R.string.insights_show_fewer)
            : context.getString(R.string.insights_show_all, count));
        List<Comparison.Part> categories =
            shares.categories.subList(0, isLong && !showsAll ? FEW : count);
        List<UUID> keys = new ArrayList<>();
        for (Comparison.Part category : categories) keys.add(category.filterId());
        List<InsightsLine> lines = mLines.show(keys);
        ChartMath.Range range = new ChartMath.Range(0, shares.largest);
        for (int i = 0; i < lines.size(); i++) {
            Comparison.Part category = categories.get(i);
            InsightsLine line = lines.get(i);
            String name = nameOf(context, category);
            boolean hasShare = category.total > 0;
            line.showTexts(hasShare ? context.getString(
                    R.string.compare_share, name, category.percents[0]) : name,
                Ui.formatAmount(context, category.total), null);
            line.showIcon(category);
            if (hasShare) line.showBar(category.total, range, colourOf(category));
            else line.hideBar();
            line.setOnOpen(() -> mScreen.open(shares.time.during(-1, SearchFilter.ALL
                .withCategories(Collections.singleton(category.filterId())))));
        }
    }

    /** @param category also "Not set" */
    @NonNull
    static String nameOf(@NonNull Context context, @NonNull Comparison.Part category) {
        return category.name == null ? context.getString(R.string.not_set) : category.name;
    }

    @ColorInt
    private int colourOf(Comparison.Part category) {
        return category.id == null
            ? MaterialColors.getColor(mCard.getRoot(), attr.colorOnSurfaceVariant)
            : CategoryLook.Colour.of(category.colour).in(context());
    }
}
