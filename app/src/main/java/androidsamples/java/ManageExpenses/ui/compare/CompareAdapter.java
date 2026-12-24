package androidsamples.java.ManageExpenses.ui.compare;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.databinding.ItemCompareBarBinding;
import androidsamples.java.ManageExpenses.databinding.ItemCompareCardBinding;
import androidsamples.java.ManageExpenses.databinding.ItemCompareDaysBinding;
import androidsamples.java.ManageExpenses.databinding.ItemCompareLineBinding;
import androidsamples.java.ManageExpenses.databinding.ItemCompareShareBinding;
import androidsamples.java.ManageExpenses.logic.insights.ChartMath;
import androidsamples.java.ManageExpenses.logic.insights.CompareChoice;
import androidsamples.java.ManageExpenses.logic.insights.Comparison;
import androidsamples.java.ManageExpenses.ui.common.CategoryLook;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** The cards of one view of a comparison. Every amount is there as text, not only as a bar. */
public class CompareAdapter extends RecyclerView.Adapter<CompareAdapter.Holder> {
    interface Listener {
        /**
         * The user tapped a bar.
         *
         * @param category as {@link Comparison.Part#filterId}, or null for all
         * @param groups the group of the bar, or all that are compared
         */
        void onBarTapped(@Nullable UUID category, @NonNull List<UUID> groups);

        /** @param day 0 for the whole month */
        void onDayChosen(int day);
    }

    // Kinds of cards, by the rows they have.
    private static final int BARS = 0;
    private static final int SHARES = 1;
    private static final int DAYS = 2;

    private final Listener mListener;
    @Nullable private Comparison mComparison;
    private CompareChoice.View mView = CompareChoice.View.TOTALS;
    private boolean mHasExpenses;
    private int mDay;
    /** The same for all bars of a view, so that they can be compared. */
    private ChartMath.Range mRange = new ChartMath.Range(0, 0);

    CompareAdapter(@NonNull Listener listener) {
        mListener = listener;
        // Keeps the scroll position after a rotation: the numbers arrive after the first layout.
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    /** @param day of the view by day; 0 for the whole month */
    @SuppressLint("NotifyDataSetChanged") // a change of one expense changes the scale of all bars
    void show(@NonNull Comparison comparison, @NonNull CompareChoice.View view, int day) {
        mComparison = comparison;
        mView = view;
        mDay = day;
        mHasExpenses = false;
        for (int count : comparison.counts) mHasExpenses |= count > 0;
        List<long[]> amounts = new ArrayList<>();
        if (view == CompareChoice.View.CATEGORIES) {
            for (Comparison.Part part : comparison.categories) amounts.add(part.amounts);
        } else {
            amounts.add(comparison.totals);
        }
        mRange = ChartMath.Range.of(amounts);
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        if (mComparison == null) return 0;
        if (!mHasExpenses) return 1;
        switch (mView) {
            case CATEGORIES: return mComparison.categories.size();
            case TYPES: return mComparison.groups.size();
            default: return 1;
        }
    }

    @Override
    public int getItemViewType(int position) {
        if (!mHasExpenses) return BARS;
        return mView == CompareChoice.View.TYPES ? SHARES
            : mView == CompareChoice.View.DAYS ? DAYS : BARS;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType != DAYS) {
            return new Holder(ItemCompareCardBinding.inflate(inflater, parent, false));
        }
        ItemCompareDaysBinding card = ItemCompareDaysBinding.inflate(inflater, parent, false);
        card.chart.setOnChosen(day -> chooseDay(card, day));
        card.reset.setOnClickListener(v -> chooseDay(card, 0));
        return new Holder(card);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Comparison comparison = mComparison;
        if (comparison == null) return;
        if (holder.binding instanceof ItemCompareDaysBinding) {
            showDays(holder, (ItemCompareDaysBinding) holder.binding, comparison);
            return;
        }
        ItemCompareCardBinding card = (ItemCompareCardBinding) holder.binding;
        card.heading.setVisibility(View.GONE);
        card.bar.setVisibility(View.GONE);
        card.note.setVisibility(View.GONE);
        ViewCompat.setScreenReaderFocusable(card.getRoot(), false);
        ViewCompat.setAccessibilityHeading(card.getRoot(), false);
        ViewCompat.setAccessibilityHeading(card.heading, true);
        if (!mHasExpenses) {
            holder.rows(card.rows, 0, inflater -> card);
            card.note.setText(R.string.compare_no_expenses);
            card.note.setVisibility(View.VISIBLE);
        } else if (mView == CompareChoice.View.CATEGORIES) {
            showCategory(holder, card, comparison, comparison.categories.get(position));
        } else if (mView == CompareChoice.View.TYPES) {
            showTypes(holder, card, comparison, position);
        } else {
            showTotals(holder, card, comparison);
        }
    }

    private void showTotals(Holder holder, ItemCompareCardBinding card, Comparison comparison) {
        Context context = card.getRoot().getContext();
        int colour = MaterialColors.getColor(
            card.getRoot(), androidx.appcompat.R.attr.colorPrimary);
        List<ItemCompareBarBinding> rows = barRows(holder, card, comparison);
        for (int i = 0; i < rows.size(); i++) {
            ExpenseGroup group = comparison.groups.get(i);
            String amount = Ui.formatAmount(context, comparison.totals[i]);
            showBar(rows.get(i), group, comparison.totals[i], colour,
                context.getString(R.string.compare_group_bar, group.name, amount));
            makeTappable(rows.get(i).getRoot(), comparison.counts[i] > 0, null,
                Collections.singletonList(group.id));
        }
    }

    private void showCategory(Holder holder, ItemCompareCardBinding card, Comparison comparison,
                              Comparison.Part category) {
        Context context = card.getRoot().getContext();
        String name = nameOf(context, category);
        String total = Ui.formatAmount(context, category.total);
        showHeading(card, name, total);
        card.heading.setContentDescription(
            context.getString(R.string.compare_category_all, name, total));
        card.icon.setVisibility(View.VISIBLE);
        if (category.id == null) {
            card.icon.showNotSet();
        } else {
            card.icon.show(CategoryLook.Icon.of(category.icon),
                CategoryLook.Colour.of(category.colour));
        }
        List<UUID> all = new ArrayList<>();
        for (ExpenseGroup group : comparison.groups) all.add(group.id);
        makeTappable(card.heading, true, category.filterId(), all);

        List<ItemCompareBarBinding> rows = barRows(holder, card, comparison);
        for (int i = 0; i < rows.size(); i++) {
            ExpenseGroup group = comparison.groups.get(i);
            long amount = category.amounts[i];
            showBar(rows.get(i), group, amount, colourOf(card.getRoot(), category),
                context.getString(R.string.compare_category_bar, name, group.name,
                    Ui.formatAmount(context, amount)));
            // Zero nearly always means that there is nothing to show.
            makeTappable(rows.get(i).getRoot(), amount != 0, category.filterId(),
                Collections.singletonList(group.id));
        }
    }

    private static List<ItemCompareBarBinding> barRows(Holder holder, ItemCompareCardBinding card,
                                                       Comparison comparison) {
        return holder.rows(card.rows, comparison.groups.size(), inflater ->
            ItemCompareBarBinding.inflate(inflater, card.rows, true));
    }

    private void showBar(ItemCompareBarBinding row, ExpenseGroup group, long amount,
                         @ColorInt int colour, String description) {
        row.name.setText(group.name);
        row.amount.setText(Ui.formatAmount(row.getRoot().getContext(), amount));
        row.bar.showAmount(amount, mRange, colour);
        row.getRoot().setContentDescription(description);
    }

    private void makeTappable(View view, boolean tappable, @Nullable UUID category,
                              List<UUID> groups) {
        view.setOnClickListener(
            tappable ? v -> mListener.onBarTapped(category, groups) : null);
        view.setClickable(tappable);
        view.setFocusable(tappable);
        ViewCompat.setScreenReaderFocusable(view, true);
        if (tappable) {
            ViewCompat.replaceAccessibilityAction(view, AccessibilityActionCompat.ACTION_CLICK,
                view.getContext().getString(R.string.show_expenses), null);
        } else {
            ViewCompat.removeAccessibilityAction(
                view, AccessibilityActionCompat.ACTION_CLICK.getId());
        }
    }

    private void showTypes(Holder holder, ItemCompareCardBinding card, Comparison comparison,
                           int index) {
        Context context = card.getRoot().getContext();
        // Read aloud as one thing: "Jan 2026, 1,250.00, Need 52%, 650.00" and so on.
        ViewCompat.setScreenReaderFocusable(card.getRoot(), true);
        ViewCompat.setAccessibilityHeading(card.getRoot(), true);
        ViewCompat.setAccessibilityHeading(card.heading, false);
        showHeading(card, comparison.groups.get(index).name,
            Ui.formatAmount(context, comparison.totals[index]));
        card.heading.setContentDescription(null);
        card.icon.setVisibility(View.GONE);
        card.heading.setOnClickListener(null);
        card.heading.setClickable(false);
        card.heading.setFocusable(false);
        ViewCompat.setScreenReaderFocusable(card.heading, false);
        ViewCompat.removeAccessibilityAction(
            card.heading, AccessibilityActionCompat.ACTION_CLICK.getId());

        List<Comparison.Part> types = comparison.types;
        List<ItemCompareShareBinding> rows = holder.rows(card.rows, types.size(), inflater ->
            ItemCompareShareBinding.inflate(inflater, card.rows, true));
        long[] amounts = new long[types.size()];
        int[] colours = new int[types.size()];
        boolean belowZero = false;
        for (int i = 0; i < types.size(); i++) {
            Comparison.Part type = types.get(i);
            amounts[i] = type.amounts[index];
            colours[i] = colourOf(card.getRoot(), type);
            belowZero |= amounts[i] < 0;
            ItemCompareShareBinding row = rows.get(i);
            row.swatch.setBackgroundTintList(ColorStateList.valueOf(colours[i]));
            String name = nameOf(context, type);
            row.name.setText(amounts[i] < 0 ? name
                : context.getString(R.string.compare_share, name, type.percents[index]));
            row.amount.setText(Ui.formatAmount(context, amounts[i]));
        }
        card.bar.showPieces(amounts, colours);
        card.bar.setVisibility(View.VISIBLE);
        card.note.setText(R.string.compare_below_zero);
        card.note.setVisibility(belowZero ? View.VISIBLE : View.GONE);
    }

    private static void showHeading(ItemCompareCardBinding card, String title, String amount) {
        card.heading.setVisibility(View.VISIBLE);
        card.title.setText(title);
        card.amount.setText(amount);
    }

    /** As a text for the user, also for "Not set". */
    public static String nameOf(Context context, Comparison.Part part) {
        return part.name == null ? context.getString(R.string.not_set) : part.name;
    }

    /** Of its bar. */
    @ColorInt
    public static int colourOf(View view, Comparison.Part part) {
        return part.colour == null ? MaterialColors.getColor(view, attr.colorOnSurfaceVariant)
            : CategoryLook.Colour.of(part.colour).in(view.getContext());
    }

    // By day

    private void chooseDay(ItemCompareDaysBinding card, int day) {
        if (mComparison == null) return;
        mDay = day;
        mListener.onDayChosen(day);
        card.chart.setPlace(day);
        showAmountsOfDay(card, mComparison);
    }

    private void showDays(Holder holder, ItemCompareDaysBinding card, Comparison comparison) {
        int days = 0;
        for (ExpenseGroup group : comparison.groups) {
            if (group.month != null) days = Math.max(days, group.month.lengthOfMonth());
        }
        mDay = Math.min(mDay, days);
        card.chart.setLines(comparison.cumulative, days, comparison.groups.stream()
            .map(group -> group.id.toString()).collect(Collectors.toList()));
        card.chart.setPlace(mDay);
        List<ItemCompareLineBinding> rows =
            holder.rows(card.rows, comparison.groups.size(), inflater ->
                ItemCompareLineBinding.inflate(inflater, card.rows, true));
        for (int i = 0; i < rows.size(); i++) {
            ItemCompareLineBinding row = rows.get(i);
            row.key.setIndex(i);
            row.name.setText(comparison.groups.get(i).name);
            ViewCompat.setScreenReaderFocusable(row.getRoot(), true);
        }
        showAmountsOfDay(card, comparison);
    }

    /** The legend has the amounts, and TalkBack reads them when the user moves to another day. */
    private void showAmountsOfDay(ItemCompareDaysBinding card, Comparison comparison) {
        Context context = card.getRoot().getContext();
        String title = mDay == 0 ? context.getString(R.string.compare_days_whole)
            : context.getString(R.string.compare_days_until, mDay);
        card.title.setText(title);
        // Invisible, so that nothing moves below the finger.
        card.reset.setVisibility(mDay == 0 ? View.INVISIBLE : View.VISIBLE);
        List<String> spoken = new ArrayList<>();
        spoken.add(title);
        for (int i = 0; i < comparison.groups.size(); i++) {
            ExpenseGroup group = comparison.groups.get(i);
            long[] line = comparison.cumulative.get(i);
            ItemCompareLineBinding row = ItemCompareLineBinding.bind(card.rows.getChildAt(i));
            // Beyond its end a line has its last amount: more has not been spent so far.
            int day = mDay == 0 ? line.length : Math.min(mDay, line.length);
            String amount = Ui.formatAmount(context, day == 0 ? 0 : line[day - 1]);
            row.amount.setText(amount);
            boolean unfinished = group.month != null && line.length < group.month.lengthOfMonth()
                && (mDay == 0 || mDay > line.length);
            row.detail.setVisibility(unfinished ? View.VISIBLE : View.GONE);
            row.detail.setText(line.length == 0 ? context.getString(R.string.compare_days_none)
                : context.getString(R.string.compare_days_so_far, line.length));
            spoken.add(context.getString(R.string.compare_group_bar, group.name, amount));
        }
        ViewCompat.setStateDescription(card.chart,
            TextUtils.join(context.getString(R.string.list_separator), spoken));
    }

    public static class Holder extends RecyclerView.ViewHolder {
        final ViewBinding binding;
        private final List<ViewBinding> mRows = new ArrayList<>();

        Holder(@NonNull ViewBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        /** The rows of the card, as many as wanted. Those from the last use are kept. */
        @SuppressWarnings("unchecked") // the type of the view decides which rows a card has
        <T extends ViewBinding> List<T> rows(@NonNull ViewGroup parent, int count,
                                             @NonNull Function<LayoutInflater, T> create) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            while (mRows.size() < count) mRows.add(create.apply(inflater));
            while (mRows.size() > count) {
                parent.removeView(mRows.remove(mRows.size() - 1).getRoot());
            }
            return (List<T>) mRows;
        }
    }
}
