package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.Transformations;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;

import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.RecurringDao;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.CurrencySum;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.RecurringOccurrence;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.repository.ComputedLiveData;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.money.Rates;

/**
 * Everything that a section of the tab Insights can ask for; {@link
 * ExpenseRepository#insightsData} makes it.
 *
 * <p>Nothing is read or worked out until somebody observes it. So a section only has to ask here,
 * and what no shown section needs costs nothing.
 */
public final class InsightsData {
    private final ExpenseDao mExpenses;
    private final Executor mExecutor;

    // What the user has chosen, and the day

    @NonNull public final LiveData<InsightsChoice> choice;
    @NonNull public final LiveData<LocalDate> today;
    /** The time that several sections share. Emits only if it is another one. */
    @NonNull public final LiveData<InsightsTime> time;

    // From the database, without the trash

    /** Whether there are any expenses at all. */
    @NonNull public final LiveData<Boolean> hasExpenses;
    @NonNull public final LiveData<SpendingHistory> history;
    @NonNull public final LiveData<List<Category>> categories;
    @NonNull final LiveData<List<SpendType>> types;
    @NonNull public final LiveData<Rates> rates;
    /** All recurring expenses, also those that are paused. */
    @NonNull public final LiveData<List<RecurringRule>> rules;
    /** The days after today for which a recurring expense has a record, so it adds nothing then. */
    @NonNull public final LiveData<List<RecurringOccurrence>> occurrencesAfterToday;

    private final LiveData<Insights> mInsights;

    /** @see ExpenseRepository#insightsData */
    public InsightsData(@NonNull ExpenseDao expenses, @NonNull RecurringDao recurring,
                        @NonNull LiveData<Rates> rates, @NonNull Executor executor,
                        @NonNull LiveData<InsightsChoice> choice,
                        @NonNull LiveData<YearMonth> calendarMonth, @NonNull LiveData<LocalDate> today,
                        @NonNull LiveData<InsightsLayout> layout, @NonNull Set<DayOfWeek> weekend) {
        mExpenses = expenses;
        mExecutor = executor;
        this.choice = choice;
        this.today = today;
        this.rates = rates;
        time = timeOf(choice, today);
        hasExpenses = expenses.observeHasExpenses();
        LiveData<List<Spending>> spending = expenses.observeSpending();
        history = compute(() -> {
            List<Spending> all = spending.getValue();
            return all == null ? null : () -> new SpendingHistory(all);
        }, spending);
        categories = expenses.observeCategories();
        types = expenses.observeTypes();
        rules = recurring.observeRules();
        occurrencesAfterToday =
            Transformations.switchMap(today, recurring::observeOccurrencesAfter);
        mInsights = compute(() -> {
            InsightsChoice chosen = choice.getValue();
            LocalDate day = today.getValue();
            InsightsLayout shown = layout.getValue();
            SpendingHistory h = history.getValue();
            List<Category> c = categories.getValue();
            List<SpendType> t = types.getValue();
            YearMonth month = calendarMonth.getValue();
            return chosen == null || day == null || shown == null || h == null || c == null
                || t == null ? null
                : () -> Insights.create(h, c, t, chosen, month, weekend, day, shown.shown());
        }, choice, calendarMonth, today, layout, history, categories, types);
    }

    private static LiveData<InsightsTime> timeOf(LiveData<InsightsChoice> choice,
                                                 LiveData<LocalDate> today) {
        MediatorLiveData<InsightsTime> time = new MediatorLiveData<>();
        Runnable update = () -> {
            if (choice.getValue() == null || today.getValue() == null) return;
            InsightsTime now = InsightsTime.of(choice.getValue(), today.getValue());
            if (!now.equals(time.getValue())) time.setValue(now);
        };
        time.addSource(choice, changed -> update.run());
        time.addSource(today, changed -> update.run());
        return time;
    }

    /**
     * The numbers of the first five sections. They are worked out together, but only the parts that
     * are shown.
     *
     * @param section one of the five; emits only numbers that have its part
     */
    @NonNull
    public LiveData<Insights> insights(@NonNull InsightsSection section) {
        MediatorLiveData<Insights> own = new MediatorLiveData<>();
        own.addSource(mInsights, insights -> {
            if (insights.has(section)) own.setValue(insights);
        });
        return own;
    }

    // Queries with a time. Use them in Transformations.switchMap.

    /**
     * The expenses that are worth most, largest first, at most ten. Only those above zero.
     *
     * @param from the first moment; see {@link InsightsTime#from()}
     * @param before the moment after the last one; see {@link InsightsTime#before()}
     */
    @NonNull
    public LiveData<List<ExpenseItem>> biggest(@NonNull LocalDateTime from, @NonNull LocalDateTime before,
                                               boolean withoutRecurring) {
        return mExpenses.observeBiggest(from, before, withoutRecurring);
    }

    /** How many expenses are above zero, also recurring ones. */
    @NonNull
    public LiveData<Integer> countAboveZero(@NonNull LocalDateTime from, @NonNull LocalDateTime before) {
        return mExpenses.observeCountAboveZero(from, before);
    }

    /** One for each currency in which there are expenses: the largest worth first, then by code. */
    @NonNull
    public LiveData<List<CurrencySum>> currencySums(@NonNull LocalDateTime from,
                                                    @NonNull LocalDateTime before) {
        return mExpenses.observeCurrencySums(from, before);
    }

    /**
     * Works out numbers on a background thread, again whenever one of the sources changes.
     *
     * @param preparation gets the values of the sources on the main thread
     * @param sources all that the preparation reads. Emits nothing until all of them have a value
     */
    @NonNull
    public <T> LiveData<T> compute(@NonNull ComputedLiveData.Preparation<T> preparation,
                                   @NonNull LiveData<?>... sources) {
        return new ComputedLiveData<>(mExecutor, preparation, sources);
    }
}
