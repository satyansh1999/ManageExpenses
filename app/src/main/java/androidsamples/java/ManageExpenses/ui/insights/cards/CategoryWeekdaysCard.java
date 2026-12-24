package androidsamples.java.ManageExpenses.ui.insights.cards;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.lifecycle.LiveData;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.databinding.CardInsightsCategoryWeekdaysBinding;
import androidsamples.java.ManageExpenses.logic.insights.CategoryWeekdays;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.insights.SpendingHistory;
import androidsamples.java.ManageExpenses.logic.money.Currencies;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.time.Week;
import androidsamples.java.ManageExpenses.ui.charts.WeekdayGridView;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.insights.InsightsFragment;
import androidsamples.java.ManageExpenses.ui.insights.InsightsViewModel;
import androidsamples.java.ManageExpenses.ui.motion.Entrance;

/** What is spent on average in each category on each day of the week. */
final class CategoryWeekdaysCard extends InsightsCard<CategoryWeekdays> {
    /** The chosen cell; see {@link InsightsViewModel#getPlace}. */
    private static final String CELL = InsightsSection.CATEGORY_WEEKDAYS.key;

    private CardInsightsCategoryWeekdaysBinding mCard;
    private WeekTimeChooser mTime;
    private RollingAmount mAmount;
    @Nullable private CategoryWeekdays mNumbers;
    /** Of the rows. */
    private final List<String> mNames = new ArrayList<>();

    CategoryWeekdaysCard(@NonNull InsightsFragment screen) {
        super(screen);
    }

    @NonNull
    static LiveData<CategoryWeekdays> load(@NonNull InsightsData data) {
        return data.compute(() -> {
            SpendingHistory history = data.history.getValue();
            List<Category> categories = data.categories.getValue();
            InsightsChoice choice = data.choice.getValue();
            LocalDate today = data.today.getValue();
            return history == null || categories == null || choice == null || today == null ? null
                : () -> CategoryWeekdays.of(history, categories, choice, today);
        }, data.history, data.categories, data.choice, data.today);
    }

    @NonNull
    @Override
    public View inflate(@NonNull LayoutInflater inflater, @NonNull ViewGroup parent) {
        mCard = CardInsightsCategoryWeekdaysBinding.inflate(inflater, parent, false);
        mTime = new WeekTimeChooser(mScreen, "insights_grid", mCard.duration,
            choice -> choice.gridSpan, choice -> choice.gridDates, (choice, span, dates) -> {
                choice.gridSpan = span;
                choice.gridDates = dates;
            });
        mCard.withoutRecurring.setSaveEnabled(false);
        mCard.withoutRecurring.setOnClickListener(v -> {
            boolean without = mCard.withoutRecurring.isChecked();
            model().change(choice -> choice.gridWithoutRecurring = without);
        });
        mCard.cells.setOnChosen(cell -> {
            model().setPlace(CELL, cell);
            // It stays as high as it was, so that the cells do not move away from the finger.
            mCard.chosen.setMinimumHeight(mCard.chosen.getHeight());
            showCell(cell);
        });
        mCard.cells.setOnOpen(this::open);
        mAmount = new RollingAmount(mCard.amount);
        Entrance.onFirstSight(
            mCard.cells, InsightsSection.CATEGORY_WEEKDAYS.key, mCard.cells::darken);
        CalendarCard.addLevels(mCard.levels);
        return mCard.getRoot();
    }

    @Override
    public void show(@NonNull CategoryWeekdays numbers) {
        // At first the cell can be one that was chosen before a rotation.
        if (mNumbers != null && !mNumbers.rows.equals(numbers.rows)) model().setPlace(CELL, 0);
        mNumbers = numbers;
        Context context = context();
        mTime.show(numbers.choice);
        mCard.withoutRecurring.setChecked(numbers.choice.gridWithoutRecurring);
        boolean isShort = numbers.state == CategoryWeekdays.State.HISTORY_TOO_SHORT
            || numbers.state == CategoryWeekdays.State.TIME_TOO_SHORT;
        mCard.range.setVisibility(isShort ? View.GONE : View.VISIBLE);
        mCard.range.setText(context.getString(R.string.insights_weekdays_range,
            Ui.formatShortDate(context, numbers.days.from),
            Ui.formatShortDate(context, numbers.days.until)));
        boolean hasRows = numbers.state == CategoryWeekdays.State.ROWS;
        mCard.grid.setVisibility(hasRows ? View.VISIBLE : View.GONE);
        mCard.nothing.setVisibility(hasRows ? View.GONE : View.VISIBLE);
        if (!hasRows) {
            mCard.nothing.setText(reason(numbers.state));
            return;
        }
        mCard.listHasRecurring.setVisibility(
            numbers.leavesOutRecurring ? View.VISIBLE : View.GONE);
        mNames.clear();
        for (CategoryWeekdays.Row row : numbers.rows) mNames.add(name(context, row));
        int cell = model().getPlace(CELL);
        if (cell > 0 && WeekdayGridView.rowOf(cell) >= numbers.rows.size()) cell = 0;
        mCard.cells.show(numbers.rows, mNames, Week.firstDay(Currencies.locale(context)), cell,
            this::describe);
        showCell(cell);
    }

    @StringRes
    private static int reason(CategoryWeekdays.State state) {
        switch (state) {
            case HISTORY_TOO_SHORT: return R.string.insights_weekdays_short;
            case TIME_TOO_SHORT: return R.string.insights_choose_longer;
            case ONLY_RECURRING: return R.string.insights_only_recurring;
            case NO_EXPENSE_ABOVE_ZERO: return R.string.insights_none_above_zero;
            case NO_CATEGORY_ABOVE_ZERO: return R.string.insights_grid_none_above_zero;
            default: return R.string.insights_no_expenses;
        }
    }

    private static String name(Context context, CategoryWeekdays.Row row) {
        if (row.isAllOthers()) {
            return context.getString(R.string.insights_grid_others, row.categories.size());
        }
        return row.name == null ? context.getString(R.string.not_set) : row.name;
    }

    /** @param cell of {@link WeekdayGridView}; 0 for none */
    private void showCell(int cell) {
        mCard.amount.setVisibility(cell == 0 ? View.GONE : View.VISIBLE);
        if (cell == 0) {
            mCard.cell.setText(R.string.insights_grid_hint);
            mCard.chosen.setContentDescription(context().getString(R.string.insights_grid_hint));
            mAmount.clear();
        } else {
            mCard.cell.setText(nameOf(cell));
            mAmount.show(amountOf(cell), true);
            mCard.chosen.setContentDescription(describe(cell));
        }
    }

    private String nameOf(int cell) {
        Locale locale = Currencies.locale(context());
        return context().getString(R.string.insights_grid_cell,
            mNames.get(WeekdayGridView.rowOf(cell)),
            WeekdayGridView.dayOf(cell).getDisplayName(TextStyle.FULL_STANDALONE, locale));
    }

    private long amountOf(int cell) {
        return mNumbers == null ? 0
            : mNumbers.rows.get(WeekdayGridView.rowOf(cell)).average(WeekdayGridView.dayOf(cell));
    }

    private String describe(int cell) {
        return context().getString(R.string.compare_group_bar, nameOf(cell),
            Ui.formatAmount(context(), amountOf(cell)));
    }

    private void open(int row) {
        if (mNumbers == null || row >= mNumbers.rows.size()) return;
        mScreen.open(SearchFilter.ALL.withCategories(mNumbers.rows.get(row).categories)
            .withDates(mNumbers.days.from, mNumbers.days.until));
    }
}
