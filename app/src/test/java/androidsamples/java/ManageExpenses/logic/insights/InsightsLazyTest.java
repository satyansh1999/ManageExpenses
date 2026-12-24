package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.Transformations;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Proxy;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.database.RecurringDao;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.insights.InsightsViewModel;
import androidsamples.java.ManageExpenses.ui.insights.cards.InsightsCards;

/** CUS-8: what no shown section needs is neither read nor worked out. */
@RunWith(AndroidJUnit4.class)
public class InsightsLazyTest {
    private static final Set<DayOfWeek> WEEKEND =
        EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);

    @Rule public final Screens screens = new Screens();

    private final MutableLiveData<InsightsChoice> mChoice =
        new MutableLiveData<>(new InsightsChoice());
    private final MutableLiveData<LocalDate> mToday = new MutableLiveData<>(LocalDate.now());
    private final MutableLiveData<YearMonth> mMonth = new MutableLiveData<>(null);
    private final MutableLiveData<InsightsLayout> mLayout =
        new MutableLiveData<>(InsightsLayout.DEFAULT);
    /** Every query that was asked for, by the name of its method. */
    private final List<String> mNames = new ArrayList<>();
    private final List<LiveData<?>> mQueries = new ArrayList<>();
    private final AtomicInteger mCalculations = new AtomicInteger();
    private ExpenseDatabase mDatabase;
    private InsightsData mData;

    @Before
    public void open() {
        mDatabase = ExpenseDatabase.builder(ApplicationProvider.getApplicationContext(), null)
            .allowMainThreadQueries().build();
        MutableLiveData<Rates> rates = new MutableLiveData<>(Rates.NEW_APP);
        mNames.add("rates");
        mQueries.add(rates);
        mData = new InsightsData(recorded(ExpenseDao.class, mDatabase.expenseDao()),
            recorded(RecurringDao.class, mDatabase.recurringDao()), rates, work -> {
                mCalculations.incrementAndGet();
                work.run();
            }, mChoice, mMonth, mToday, mLayout, WEEKEND);
    }

    /** The same queries, but remembers them. */
    private <T> T recorded(Class<T> type, T dao) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
            (proxy, method, args) -> {
                Object result = method.invoke(dao, args);
                if (result instanceof LiveData) {
                    mNames.add(method.getName());
                    mQueries.add((LiveData<?>) result);
                }
                return result;
            }));
    }

    /** What is read now. */
    private Set<String> read() {
        Set<String> read = new TreeSet<>();
        for (int i = 0; i < mQueries.size(); i++) {
            if (mQueries.get(i).hasActiveObservers()) read.add(mNames.get(i));
        }
        return read;
    }

    private static Set<String> names(String... names) {
        return new TreeSet<>(Arrays.asList(names));
    }

    /** As the tab does. */
    private void show(InsightsSection... sections) {
        InsightsLayout layout = InsightsLayout.parse("");
        for (InsightsSection section : sections) layout = layout.show(section);
        mLayout.setValue(layout);
        mData.hasExpenses.observeForever(any -> {});
        for (InsightsSection section : sections) {
            InsightsCards.load(section, mData).observeForever(numbers -> {});
        }
    }

    @Test
    public void onlyTheCalendar() {
        show(InsightsSection.CALENDAR);
        assertEquals(names("observeHasExpenses", "observeSpending", "observeCategories",
            "observeTypes"), read());
        assertFalse(mData.rules.hasActiveObservers());
        assertFalse(mData.rates.hasActiveObservers());
    }

    @Test
    public void nothingShown() {
        show();
        Screens.waitUntil(() -> mData.hasExpenses.getValue() != null);
        assertEquals(names("observeHasExpenses"), read());
        assertEquals("nothing is worked out", 0, mCalculations.get());
    }

    @Test
    public void whatIsAskedFor_isReadWhileItIsObserved() {
        LiveData<Integer> own = mData.compute(() -> {
            int rules = mData.rules.getValue().size();
            return () -> rules;
        }, mData.rules, mData.rates);
        LiveData<Integer> count = Transformations.switchMap(mData.time,
            time -> mData.countAboveZero(time.from(), time.before()));
        assertEquals(names(), read());
        Observer<Integer> observer = value -> {};
        own.observeForever(observer);
        count.observeForever(observer);
        Screens.waitUntil(() -> own.getValue() != null && count.getValue() != null);
        assertEquals(names("observeRules", "rates", "observeCountAboveZero"), read());
        own.removeObserver(observer);
        count.removeObserver(observer);
        assertEquals(names(), read());
    }

    @Test
    public void sharedTime_comesOnlyWhenItIsAnother() {
        List<InsightsTime> times = new ArrayList<>();
        mData.time.observeForever(times::add);
        assertEquals(1, times.size());
        mChoice.setValue(mChoice.getValue().with(choice -> choice.combined = true));
        assertEquals("the same days", 1, times.size());
        mChoice.setValue(mChoice.getValue().with(
            choice -> choice.span = InsightsChoice.Span.TWELVE_MONTHS));
        assertEquals(2, times.size());
        mToday.setValue(mToday.getValue().plusDays(1));
        assertEquals("INS-9", 3, times.size());
        assertEquals(mToday.getValue(), times.get(2).today);
    }

    @Test
    public void partsThatAreHidden_areNotWorkedOut() {
        Insights none = insights(Collections.emptyList());
        assertTrue(none.hasExpenses);
        assertNull(none.all);
        assertNull(none.categories);
        assertNull(none.chosenCategories);
        assertNull(none.types);
        assertNull(none.typePercents);
        assertNull(none.calendar);
        assertNull(none.weekdays);
        Insights types = insights(Collections.singletonList(InsightsSection.TYPES));
        assertTrue(types.has(InsightsSection.TYPES) && !types.has(InsightsSection.MONTHS));
        assertEquals("the total of the types", 500, types.all.total);
        assertEquals(1, types.types.size());
        assertNull(types.categories);
        Insights categories = insights(Collections.singletonList(InsightsSection.CATEGORIES));
        assertEquals(500, categories.chosenCategories.total);
        assertNull(categories.all);
        assertNotNull(insights(Collections.singletonList(InsightsSection.WEEKDAYS)).weekdays);
    }

    private static Insights insights(Collection<InsightsSection> wanted) {
        LocalDate today = LocalDate.of(2026, 4, 10);
        return Insights.create(new SpendingHistory(Collections.singletonList(
            new Spending(LocalDateTime.of(2026, 3, 2, 8, 0), 500, null, null, false))),
            BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES, new InsightsChoice(), null, WEEKEND,
            today, wanted);
    }

    /** Its numbers from before may belong to a layout without it. */
    @Test
    public void aSectionThatIsShownAgain_waitsForItsNumbers() {
        LiveData<Insights> calendar = mData.insights(InsightsSection.CALENDAR);
        List<Insights> emitted = new ArrayList<>();
        mLayout.setValue(InsightsLayout.parse("months"));
        mData.insights(InsightsSection.MONTHS).observeForever(numbers -> {});
        calendar.observeForever(emitted::add);
        Screens.waitUntil(() -> mData.history.getValue() != null);
        Screens.settle();
        assertTrue(emitted.isEmpty());
        mLayout.setValue(InsightsLayout.parse("months,calendar"));
        Screens.waitUntil(() -> !emitted.isEmpty());
        assertNotNull(emitted.get(0).calendar);
    }

    // The view model of the tab

    private static InsightsViewModel model() {
        return new InsightsViewModel((Application) ApplicationProvider.getApplicationContext(),
            new SavedStateHandle());
    }

    @Test
    public void model_loadsASectionOnce_andOnlyWhenItIsAskedFor() {
        InsightsViewModel model = model();
        assertFalse(model.data.history.hasActiveObservers());
        LiveData<?> numbers = model.numbers(InsightsSection.MONTHS);
        assertSame(numbers, model.numbers(InsightsSection.MONTHS));
        Observer<Object> observer = value -> {};
        numbers.observeForever(observer);
        assertTrue(model.data.history.hasActiveObservers());
        numbers.removeObserver(observer);
        assertFalse(model.data.history.hasActiveObservers());
    }

    /** SET-10: an old choice must not come back over a restored one. */
    @Test
    public void model_readsTheSettingsAgain_andSaysSoOnlyIfTheyChanged() {
        InsightsViewModel model = model();
        AtomicInteger choices = new AtomicInteger();
        AtomicInteger layouts = new AtomicInteger();
        model.choice.observeForever(choice -> choices.incrementAndGet());
        model.layout.observeForever(layout -> layouts.incrementAndGet());
        model.reload();
        assertEquals("nothing has changed", 2, choices.get() + layouts.get());

        UUID food = BuiltInLabels.CATEGORIES.get(0).id;
        new InsightsChoice().with(choice -> choice.categories = Collections.singletonList(food))
            .save(ApplicationProvider.getApplicationContext());
        InsightsLayout.parse("types,fixed").save(ApplicationProvider.getApplicationContext());
        model.reload();
        assertEquals(2, choices.get());
        assertEquals(2, layouts.get());
        assertEquals("types,fixed", model.getLayout().write());
        model.change(choice -> choice.combined = true);
        InsightsChoice stored = InsightsChoice.load(ApplicationProvider.getApplicationContext());
        assertTrue(stored.combined);
        assertEquals(Collections.singletonList(food), stored.categories);
    }
}
