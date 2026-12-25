package io.github.satyanshs.kakei.ui.compare;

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
import androidx.annotation.StringRes;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.databinding.ItemCompareBarBinding;
import io.github.satyanshs.kakei.databinding.ItemCompareCardBinding;
import io.github.satyanshs.kakei.databinding.ItemCompareDaysBinding;
import io.github.satyanshs.kakei.databinding.ItemCompareLineBinding;
import io.github.satyanshs.kakei.databinding.ItemCompareShareBinding;
import io.github.satyanshs.kakei.logic.insights.ChartMath;
import io.github.satyanshs.kakei.logic.insights.CompareChoice;
import io.github.satyanshs.kakei.logic.insights.Comparison;
import io.github.satyanshs.kakei.ui.charts.SeeExpenses;
import io.github.satyanshs.kakei.ui.common.CategoryLook;
import io.github.satyanshs.kakei.ui.common.Ui;
import io.github.satyanshs.kakei.ui.motion.MovingRows;

/** The cards of one view of a comparison. Every amount is there as text, not only as a bar. */
public class CompareAdapter extends RecyclerView.Adapter<CompareAdapter.Holder> {
    interface Listener {
        /**
         * The user wants to see expenses.
         *
         * @param category as {@link Comparison.Part#filterId}, or null for all
         * @param groups the group whose bar is chosen, or all that are compared
         */
        void onOpen(@Nullable UUID category, @NonNull List<UUID> groups);

        /** @return the group whose bar is chosen in the card of a category; null for none */
        @Nullable
        UUID getChosenGroup(@Nullable UUID category);

        /** @param group null if none is chosen any more */
        void onGroupChosen(@Nullable UUID category, @Nullable UUID group);

        /** @param day 0 for the whole month */
        void onDayChosen(int day);
    }

    // Kinds of cards, by the rows they have.
    private static final int BARS = 0;
    private static final int SHARES = 1;
    private static final int DAYS = 2;

    /** Something in the same card has changed. The card keeps its views, so that its bars move. */
    private static final Object CHANGED = new Object();
    /** Only the chosen bar, which the card shows already. The cards below may have to move. */
    private static final Object CHOSEN = new Object();

    private final Listener mListener;
    /** The filters of the view by day. They belong to the screen, and move into the card. */
    private final View mFilters;
    @Nullable private Comparison mComparison;
    /** What each card is about: a category, a group, or its kind if there is only one. */
    private List<Object> mCards = Collections.emptyList();
    private CompareChoice.View mView = CompareChoice.View.TOTALS;
    private boolean mHasExpenses;
    /** Whether there are any without the filters. */
    private boolean mCanFilter;
    /** What to say if there are none. */
    @StringRes private int mNothing = R.string.compare_no_expenses;
    private int mDay;
    /** The same for all bars of a view, so that they can be compared. */
    private ChartMath.Range mRange = new ChartMath.Range(0, 0);

    CompareAdapter(@NonNull Listener listener, @NonNull View filters) {
        mListener = listener;
        mFilters = filters;
        // Keeps the scroll position after a rotation: the numbers arrive after the first layout.
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    /** @param day of the view by day; 0 for the whole month */
    @SuppressLint("NotifyDataSetChanged") // for another view, which has nothing to do with the last
    void show(@NonNull Comparison comparison, @NonNull CompareChoice.View view, int day) {
        boolean isSameView = mComparison != null && mView == view;
        mComparison = comparison;
        mView = view;
        mDay = day;
        mHasExpenses = false;
        for (int count : comparison.counts) mHasExpenses |= count > 0;
        mCanFilter = mHasExpenses;
        mNothing = mHasExpenses ? R.string.compare_days_no_match : R.string.compare_no_expenses;
        if (view == CompareChoice.View.DAYS) mHasExpenses = comparison.hasExpensesByDay;
        List<long[]> amounts = new ArrayList<>();
        if (view == CompareChoice.View.CATEGORIES) {
            for (Comparison.Part part : comparison.categories) amounts.add(part.amounts);
        } else {
            amounts.add(comparison.totals);
        }
        mRange = ChartMath.Range.of(amounts);
        List<Object> before = mCards;
        mCards = cards(comparison);
        if (isSameView) DiffUtil.calculateDiff(new Changes(before, mCards)).dispatchUpdatesTo(this);
        else notifyDataSetChanged();
    }

    private List<Object> cards(Comparison comparison) {
        List<Object> cards = new ArrayList<>();
        if (mView == CompareChoice.View.DAYS) {
            cards.add(DAYS); // also without expenses, as it has the filters
        } else if (!mHasExpenses) {
            cards.add(false);
        } else if (mView == CompareChoice.View.CATEGORIES) {
            for (Comparison.Part part : comparison.categories) cards.add(part.filterId());
        } else if (mView == CompareChoice.View.TYPES) {
            for (ExpenseGroup group : comparison.groups) cards.add(group.id);
        } else {
            cards.add(true);
        }
        return cards;
    }

    /** Every card can have changed, because one expense can change the scale of all bars. */
    private static final class Changes extends DiffUtil.Callback {
        private final List<Object> mBefore;
        private final List<Object> mAfter;

        Changes(List<Object> before, List<Object> after) {
            mBefore = before;
            mAfter = after;
        }

        @Override
        public int getOldListSize() {
            return mBefore.size();
        }

        @Override
        public int getNewListSize() {
            return mAfter.size();
        }

        @Override
        public boolean areItemsTheSame(int before, int after) {
            return mBefore.get(before).equals(mAfter.get(after));
        }

        @Override
        public boolean areContentsTheSame(int before, int after) {
            return false;
        }

        @NonNull
        @Override
        public Object getChangePayload(int before, int after) {
            return CHANGED;
        }
    }

    @Override
    public int getItemCount() {
        return mCards.size();
    }

    @Override
    public int getItemViewType(int position) {
        if (mView == CompareChoice.View.DAYS) return DAYS;
        return mHasExpenses && mView == CompareChoice.View.TYPES ? SHARES : BARS;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType != DAYS) {
            ItemCompareCardBinding card = ItemCompareCardBinding.inflate(inflater, parent, false);
            return viewType == BARS ? new BarsHolder(card) : new SharesHolder(card);
        }
        ItemCompareDaysBinding card = ItemCompareDaysBinding.inflate(inflater, parent, false);
        card.chart.setOnChosen(day -> showDay(card));
        card.reset.setOnClickListener(v -> card.chart.choose(0));
        return new DaysHolder(card);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position,
                                 @NonNull List<Object> payloads) {
        boolean isShown = !payloads.isEmpty();
        for (Object payload : payloads) isShown &= payload == CHOSEN;
        if (!isShown) holder.show(position);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.show(position);
    }

    /** Lets the bars of the cards on the screen grow from zero. */
    void grow(@NonNull RecyclerView list) {
        for (int i = 0; i < list.getChildCount(); i++) {
            ((Holder) list.getChildViewHolder(list.getChildAt(i))).grow();
        }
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

    /** A card with its rows, each of which stays with its group or type. */
    abstract static class Holder extends RecyclerView.ViewHolder {
        Holder(@NonNull View card) {
            super(card);
        }

        abstract void show(int position);

        void grow() {}
    }

    // Bars

    /** All totals, or one category: a bar for each group. */
    private final class BarsHolder extends Holder {
        private final ItemCompareCardBinding mCard;
        private final MovingRows<ItemCompareBarBinding> mRows;
        private List<ExpenseGroup> mGroups = Collections.emptyList();
        private List<ItemCompareBarBinding> mBars = Collections.emptyList();
        /** Null for all. */
        @Nullable private UUID mCategory;

        BarsHolder(ItemCompareCardBinding card) {
            super(card.getRoot());
            mCard = card;
            mRows = new MovingRows<>(card.rows, row -> new View[] {row.getRoot()});
            card.bar.setVisibility(View.GONE);
            ViewCompat.setAccessibilityHeading(card.heading, true);
        }

        @Override
        void show(int position) {
            Comparison comparison = mComparison;
            if (comparison == null) return;
            boolean isCategory = mHasExpenses && mView == CompareChoice.View.CATEGORIES;
            mCard.heading.setVisibility(isCategory ? View.VISIBLE : View.GONE);
            mCard.note.setVisibility(mHasExpenses ? View.GONE : View.VISIBLE);
            mCard.note.setText(mNothing);
            mGroups = mHasExpenses ? comparison.groups : Collections.emptyList();
            mBars = mRows.show(idsOf(mGroups), joins -> {
                ItemCompareBarBinding row = ItemCompareBarBinding.inflate(
                    LayoutInflater.from(mCard.rows.getContext()), mCard.rows, true);
                if (joins) row.bar.grow();
                return row;
            });
            if (isCategory) showCategory(comparison, comparison.categories.get(position));
            else showTotals(comparison);
            showChosen(false);
        }

        private void showTotals(Comparison comparison) {
            Context context = mCard.getRoot().getContext();
            mCategory = null;
            int colour = MaterialColors.getColor(
                mCard.getRoot(), androidx.appcompat.R.attr.colorPrimary);
            for (int i = 0; i < mBars.size(); i++) {
                String amount = Ui.formatAmount(context, comparison.totals[i]);
                showBar(i, comparison.totals[i], colour, context.getString(
                    R.string.compare_group_bar, mGroups.get(i).name, amount),
                    comparison.counts[i] > 0);
            }
        }

        private void showCategory(Comparison comparison, Comparison.Part category) {
            Context context = mCard.getRoot().getContext();
            mCategory = category.filterId();
            String name = nameOf(context, category);
            String total = Ui.formatAmount(context, category.total);
            mCard.title.setText(name);
            mCard.amount.setText(total);
            mCard.heading.setContentDescription(
                context.getString(R.string.compare_category_all, name, total));
            if (category.id == null) {
                mCard.icon.showNotSet();
            } else {
                mCard.icon.show(CategoryLook.Icon.of(category.icon),
                    CategoryLook.Colour.of(category.colour));
            }
            ViewCompat.setScreenReaderFocusable(mCard.heading, true);
            mCard.heading.setOnClickListener(v ->
                mListener.onOpen(category.filterId(), idsOf(comparison.groups)));
            ViewCompat.replaceAccessibilityAction(mCard.heading,
                AccessibilityActionCompat.ACTION_CLICK,
                context.getString(R.string.show_expenses), null);
            for (int i = 0; i < mBars.size(); i++) {
                long amount = category.amounts[i];
                showBar(i, amount, colourOf(mCard.getRoot(), category),
                    context.getString(R.string.compare_category_bar, name, mGroups.get(i).name,
                        Ui.formatAmount(context, amount)),
                    amount != 0); // zero nearly always means that there is nothing to show
            }
        }

        private void showBar(int index, long amount, @ColorInt int colour, String description,
                             boolean hasExpenses) {
            ItemCompareBarBinding row = mBars.get(index);
            UUID group = mGroups.get(index).id;
            row.name.setText(mGroups.get(index).name);
            row.amount.setText(Ui.formatAmount(row.getRoot().getContext(), amount));
            row.bar.showAmount(amount, mRange, colour);
            View view = row.getRoot();
            view.setContentDescription(description);
            view.setOnClickListener(hasExpenses ? v -> choose(group) : null);
            view.setClickable(hasExpenses);
            view.setFocusable(hasExpenses);
            ViewCompat.setScreenReaderFocusable(view, true);
        }

        /** A second tap on the same bar takes the choice back. */
        private void choose(UUID group) {
            mListener.onGroupChosen(mCategory,
                group.equals(mListener.getChosenGroup(mCategory)) ? null : group);
            showChosen(true);
            int position = getBindingAdapterPosition();
            if (position != RecyclerView.NO_POSITION) notifyItemChanged(position, CHOSEN);
        }

        /**
         * The other bars step back, and a button opens the expenses of the chosen one.
         *
         * @param isTapped whether the user has just chosen it, and so wants to see the button
         */
        private void showChosen(boolean isTapped) {
            Context context = mCard.getRoot().getContext();
            UUID wanted = mListener.getChosenGroup(mCategory);
            ExpenseGroup chosen = null;
            for (int i = 0; i < mBars.size(); i++) {
                // One that has no expenses any more cannot be chosen.
                if (mGroups.get(i).id.equals(wanted) && mBars.get(i).getRoot().isClickable()) {
                    chosen = mGroups.get(i);
                }
            }
            for (int i = 0; i < mBars.size(); i++) {
                View row = mBars.get(i).getRoot();
                boolean isChosen = mGroups.get(i) == chosen;
                row.setSelected(isChosen);
                mBars.get(i).bar.setFaded(chosen != null && !isChosen);
                if (row.isClickable()) {
                    ViewCompat.replaceAccessibilityAction(row, AccessibilityActionCompat.ACTION_CLICK,
                        context.getString(isChosen ? R.string.chart_unselect
                            : R.string.chart_select), null);
                } else {
                    ViewCompat.removeAccessibilityAction(
                        row, AccessibilityActionCompat.ACTION_CLICK.getId());
                }
            }
            if (chosen == null) {
                SeeExpenses.hide(mCard.seeExpenses);
                return;
            }
            UUID category = mCategory;
            List<UUID> group = Collections.singletonList(chosen.id);
            SeeExpenses.show(mCard.seeExpenses, category == null ? chosen.name
                    : mCard.title.getText() + context.getString(R.string.list_separator) + chosen.name,
                isTapped, () -> mListener.onOpen(category, group));
        }

        @Override
        void grow() {
            for (ItemCompareBarBinding row : mBars) row.bar.grow();
        }
    }

    // Types

    /** The types of one group. */
    private final class SharesHolder extends Holder {
        private final ItemCompareCardBinding mCard;
        private final MovingRows<ItemCompareShareBinding> mRows;

        SharesHolder(ItemCompareCardBinding card) {
            super(card.getRoot());
            mCard = card;
            mRows = new MovingRows<>(card.rows, row -> new View[] {row.getRoot()});
            // Read aloud as one thing: "Jan 2026, 1,250.00, Need 52%, 650.00" and so on.
            ViewCompat.setScreenReaderFocusable(card.getRoot(), true);
            ViewCompat.setAccessibilityHeading(card.getRoot(), true);
            card.heading.setBackground(null); // a tap does nothing
            card.icon.setVisibility(View.GONE);
            card.note.setText(R.string.compare_below_zero);
        }

        @Override
        void show(int position) {
            Comparison comparison = mComparison;
            if (comparison == null) return;
            Context context = mCard.getRoot().getContext();
            mCard.title.setText(comparison.groups.get(position).name);
            mCard.amount.setText(Ui.formatAmount(context, comparison.totals[position]));
            List<Comparison.Part> types = comparison.types;
            List<UUID> keys = new ArrayList<>();
            for (Comparison.Part type : types) keys.add(type.filterId());
            List<ItemCompareShareBinding> rows = mRows.show(keys, joins ->
                ItemCompareShareBinding.inflate(LayoutInflater.from(context), mCard.rows, true));
            long[] amounts = new long[types.size()];
            int[] colours = new int[types.size()];
            boolean belowZero = false;
            for (int i = 0; i < types.size(); i++) {
                Comparison.Part type = types.get(i);
                amounts[i] = type.amounts[position];
                colours[i] = colourOf(mCard.getRoot(), type);
                belowZero |= amounts[i] < 0;
                ItemCompareShareBinding row = rows.get(i);
                row.swatch.setBackgroundTintList(ColorStateList.valueOf(colours[i]));
                String name = nameOf(context, type);
                row.name.setText(amounts[i] < 0 ? name : context.getString(
                    R.string.compare_share, name, type.percents[position]));
                row.amount.setText(Ui.formatAmount(context, amounts[i]));
            }
            mCard.bar.showPieces(amounts, colours, keys);
            mCard.note.setVisibility(belowZero ? View.VISIBLE : View.GONE);
        }

        @Override
        void grow() {
            mCard.bar.grow();
        }
    }

    // By day

    /** Another day is chosen, or read by a finger that moves across. */
    private void showDay(ItemCompareDaysBinding card) {
        if (mComparison == null) return;
        mDay = card.chart.selected();
        mListener.onDayChosen(mDay);
        showAmountsOfDay(card, mComparison);
    }

    /** The legend has the amounts, and TalkBack reads them when the user moves to another day. */
    private void showAmountsOfDay(ItemCompareDaysBinding card, Comparison comparison) {
        Context context = card.getRoot().getContext();
        int shown = card.chart.mPlace;
        String title = shown == 0 ? context.getString(R.string.compare_days_whole)
            : context.getString(R.string.compare_days_until, shown);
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
            int day = shown == 0 ? line.length : Math.min(shown, line.length);
            String amount = Ui.formatAmount(context, day == 0 ? 0 : line[day - 1]);
            row.amount.setText(amount);
            boolean unfinished = group.month != null && line.length < group.month.lengthOfMonth()
                && (shown == 0 || shown > line.length);
            row.detail.setVisibility(unfinished ? View.VISIBLE : View.GONE);
            row.detail.setText(line.length == 0 ? context.getString(R.string.compare_days_none)
                : context.getString(R.string.compare_days_so_far, line.length));
            spoken.add(context.getString(R.string.compare_group_bar, group.name, amount));
        }
        ViewCompat.setStateDescription(card.chart,
            TextUtils.join(context.getString(R.string.list_separator), spoken));
    }

    /** The chart by day. */
    private final class DaysHolder extends Holder {
        private final ItemCompareDaysBinding mCard;
        private final MovingRows<ItemCompareLineBinding> mRows;

        DaysHolder(ItemCompareDaysBinding card) {
            super(card.getRoot());
            mCard = card;
            mRows = new MovingRows<>(card.rows, row -> new View[] {row.getRoot()});
        }

        @Override
        void show(int position) {
            Comparison comparison = mComparison;
            if (comparison == null) return;
            showFilters();
            mCard.note.setVisibility(mHasExpenses ? View.GONE : View.VISIBLE);
            mCard.note.setText(mNothing);
            mCard.numbers.setVisibility(mHasExpenses ? View.VISIBLE : View.GONE);
            if (!mHasExpenses) return;
            int days = 0;
            for (ExpenseGroup group : comparison.groups) {
                if (group.month != null) days = Math.max(days, group.month.lengthOfMonth());
            }
            mDay = Math.min(mDay, days);
            mCard.chart.setLines(comparison.cumulative, days, idsOf(comparison.groups));
            mCard.chart.setPlace(mDay);
            List<ItemCompareLineBinding> rows = mRows.show(idsOf(comparison.groups), joins ->
                ItemCompareLineBinding.inflate(
                    LayoutInflater.from(mCard.rows.getContext()), mCard.rows, true));
            for (int i = 0; i < rows.size(); i++) {
                rows.get(i).key.setIndex(i);
                rows.get(i).name.setText(comparison.groups.get(i).name);
                ViewCompat.setScreenReaderFocusable(rows.get(i).getRoot(), true);
            }
            showAmountsOfDay(mCard, comparison);
        }

        private void showFilters() {
            mCard.filterLine.setVisibility(mCanFilter ? View.VISIBLE : View.GONE);
            ViewGroup parent = (ViewGroup) mFilters.getParent();
            if (parent == mCard.filters) return;
            if (parent != null) parent.removeView(mFilters);
            mCard.filters.addView(mFilters);
        }

        @Override
        void grow() {
            mCard.chart.grow();
        }
    }

    private static List<UUID> idsOf(List<ExpenseGroup> groups) {
        List<UUID> ids = new ArrayList<>();
        for (ExpenseGroup group : groups) ids.add(group.id);
        return ids;
    }
}
