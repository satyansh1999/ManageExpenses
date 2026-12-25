package io.github.satyanshs.kakei.ui.insights.cards;

import android.content.Context;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import io.github.satyanshs.kakei.NavGraphDirections;
import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.model.CurrencySum;
import io.github.satyanshs.kakei.data.model.ExpenseItem;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.databinding.CardInsightsBiggestBinding;
import io.github.satyanshs.kakei.databinding.ItemExpenseBinding;
import io.github.satyanshs.kakei.logic.insights.InsightsChoice;
import io.github.satyanshs.kakei.logic.insights.InsightsData;
import io.github.satyanshs.kakei.logic.insights.InsightsTime;
import io.github.satyanshs.kakei.logic.tags.Tags;
import io.github.satyanshs.kakei.ui.common.ChoiceDialog;
import io.github.satyanshs.kakei.ui.common.Ui;
import io.github.satyanshs.kakei.ui.expenses.ExpenseAdapter;
import io.github.satyanshs.kakei.ui.insights.InsightsFragment;
import io.github.satyanshs.kakei.ui.motion.MovingRows;

/** The largest single expenses. */
public final class BiggestCard extends InsightsCard<BiggestCard.Biggest> {
    private static final String CHOOSE_COUNT = "insights_biggest_count";

    /** The expenses, or why there are none. */
    public static final class Biggest {
        @NonNull final InsightsTime time;
        final boolean withoutRecurring;
        /** How many there can be. */
        final int count;
        /** The largest first. */
        @NonNull public final List<ExpenseItem> expenses;
        /** What to say if there are none; else 0. */
        @StringRes public final int nothing;

        private Biggest(InsightsTime time, InsightsChoice choice, List<ExpenseItem> expenses,
                        @StringRes int nothing) {
            this.time = time;
            this.withoutRecurring = choice.biggestWithoutRecurring;
            this.count = choice.biggestCount;
            this.expenses = expenses;
            this.nothing = nothing;
        }
    }

    /** The content of a row as in every list of expenses, but without the card around it. */
    private static final class Row {
        final ItemExpenseBinding binding;
        final View content;

        Row(ItemExpenseBinding binding, View content) {
            this.binding = binding;
            this.content = content;
        }
    }

    private CardInsightsBiggestBinding mCard;
    private MovingRows<Row> mRows;
    private Tags mTags = Tags.NONE;
    /** Null until it is loaded. */
    @Nullable private Biggest mBiggest;

    BiggestCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<Biggest> load(@NonNull InsightsData data) {
        // Reads nothing again when another section changes.
        LiveData<InsightsChoice> own = Transformations.distinctUntilChanged(
            Transformations.map(data.choice, choice -> new InsightsChoice().with(copy -> {
                copy.biggestWithoutRecurring = choice.biggestWithoutRecurring;
                copy.biggestCount = choice.biggestCount;
            })));
        return Transformations.switchMap(own, choice ->
            Transformations.switchMap(data.time, time -> load(data, time, choice)));
    }

    private static LiveData<Biggest> load(InsightsData data, InsightsTime time,
                                          InsightsChoice choice) {
        return Transformations.switchMap(data.biggest(time.from(), time.before(),
                choice.biggestWithoutRecurring, choice.biggestCount),
            expenses -> expenses.isEmpty() ? loadReason(data, time, choice)
                : new MutableLiveData<>(new Biggest(time, choice, expenses, 0)));
    }

    /** Read only if there are no expenses to show. */
    private static LiveData<Biggest> loadReason(InsightsData data, InsightsTime time,
                                                InsightsChoice choice) {
        LiveData<Integer> aboveZero = data.countAboveZero(time.from(), time.before());
        LiveData<List<CurrencySum>> sums = data.currencySums(time.from(), time.before());
        return data.compute(() -> {
            Integer count = aboveZero.getValue();
            List<CurrencySum> all = sums.getValue();
            if (count == null || all == null) return null;
            int reason = all.isEmpty() ? R.string.insights_no_expenses
                : choice.biggestWithoutRecurring && count > 0 ? R.string.insights_only_recurring
                : R.string.insights_none_above_zero;
            return () -> new Biggest(time, choice, Collections.emptyList(), reason);
        }, aboveZero, sums);
    }

    @NonNull
    @Override
    public View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mCard = CardInsightsBiggestBinding.inflate(inflater, parent, false);
        mRows = new MovingRows<>(mCard.expenses, row -> new View[] {row.content});
        // Its state comes from the choice, and other sections have a switch with the same id.
        mCard.withoutRecurring.setSaveEnabled(false);
        mCard.withoutRecurring.setOnClickListener(v -> {
            boolean without = mCard.withoutRecurring.isChecked();
            model().change(choice -> choice.biggestWithoutRecurring = without);
        });
        ChoiceDialog.onChosen(mScreen, CHOOSE_COUNT, index -> model().change(
            choice -> choice.biggestCount = InsightsChoice.BIGGEST_COUNTS.get(index)));
        mCard.biggestCount.setOnClickListener(v -> chooseCount());
        mCard.biggestCount.setOnCloseIconClickListener(v -> chooseCount());
        ExpenseRepository.getInstance().getTags().observe(mScreen.getViewLifecycleOwner(), tags -> {
            mTags = tags;
            if (mBiggest != null) show(mBiggest);
        });
        return mCard.getRoot();
    }

    private void chooseCount() {
        List<Integer> counts = InsightsChoice.BIGGEST_COUNTS;
        String[] labels = new String[counts.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = describe(counts.get(i));
        ChoiceDialog.ask(mScreen, CHOOSE_COUNT, mScreen.getString(R.string.insights_biggest_count),
            labels, counts.indexOf(model().getChoice().biggestCount));
    }

    private String describe(int count) {
        return mScreen.getString(R.string.insights_biggest_top, count);
    }

    @Override
    public void show(@NonNull Biggest biggest) {
        mBiggest = biggest;
        Context context = context();
        mCard.range.setText(Ui.formatDateRange(
            context, biggest.time.days.from, biggest.time.days.until));
        showChip(mCard.biggestCount, context.getString(R.string.insights_biggest_count),
            describe(biggest.count));
        mCard.withoutRecurring.setChecked(biggest.withoutRecurring);
        mCard.nothing.setVisibility(biggest.nothing == 0 ? View.GONE : View.VISIBLE);
        if (biggest.nothing != 0) mCard.nothing.setText(biggest.nothing);

        List<UUID> keys = new ArrayList<>();
        for (ExpenseItem item : biggest.expenses) keys.add(item.expense.id);
        List<Row> rows = mRows.show(keys, joins -> addRow());
        for (int i = 0; i < rows.size(); i++) {
            ExpenseItem item = biggest.expenses.get(i);
            ExpenseAdapter.showContent(
                rows.get(i).binding, item, ExpenseAdapter.Lines.WITH_FULL_DATE, "", mTags);
            rows.get(i).content.setOnClickListener(v -> Ui.navigate(mScreen,
                NavGraphDirections.editExpense(item.expense.groupId).setExpenseId(item.expense.id)));
        }
    }

    private Row addRow() {
        Context context = context();
        ItemExpenseBinding row = ItemExpenseBinding.inflate(
            LayoutInflater.from(context), mCard.expenses, false);
        View content = row.getRoot().getChildAt(0);
        row.getRoot().removeView(content);
        TypedValue background = new TypedValue();
        context.getTheme().resolveAttribute(
            androidx.appcompat.R.attr.selectableItemBackground, background, true);
        content.setBackgroundResource(background.resourceId);
        content.setFocusable(true);
        ViewCompat.replaceAccessibilityAction(content, AccessibilityActionCompat.ACTION_CLICK,
            context.getString(R.string.edit_expense), null);
        mCard.expenses.addView(content);
        return new Row(row, content);
    }
}
