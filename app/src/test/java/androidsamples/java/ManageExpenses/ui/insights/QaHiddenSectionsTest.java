package androidsamples.java.ManageExpenses.ui.insights;

import static org.junit.Assert.assertEquals;

import androidx.lifecycle.MutableLiveData;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Proxy;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;

import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.database.RecurringDao;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.ui.insights.cards.InsightsCards;

/** CUS-8 for each of the 14 sections: what is read if only this one is shown. */
@RunWith(AndroidJUnit4.class)
public class QaHiddenSectionsTest {
    private final List<String> mRead = new ArrayList<>();
    private final AtomicInteger mCalculations = new AtomicInteger();
    private ExpenseDatabase mDatabase;

    @Before
    public void open() {
        mDatabase = ExpenseDatabase.builder(ApplicationProvider.getApplicationContext(), null)
            .allowMainThreadQueries().build();
    }

    @After
    public void close() {
        mDatabase.close();
    }

    /** Notes each query, not only those that are still observed. */
    private <T> T noted(Class<T> type, T dao) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
            (proxy, method, args) -> {
                Object result = method.invoke(dao, args);
                if (!(result instanceof androidx.lifecycle.LiveData)) {
                    mRead.add(method.getName());
                    return result;
                }
                androidx.lifecycle.MediatorLiveData<Object> noted = new androidx.lifecycle.MediatorLiveData<>() {
                    @Override
                    protected void onActive() {
                        super.onActive();
                        mRead.add(method.getName());
                    }
                };
                noted.addSource((androidx.lifecycle.LiveData<?>) result, noted::setValue);
                return noted;
            }));
    }

    private String readFor(InsightsSection section) {
        mRead.clear();
        mCalculations.set(0);
        MutableLiveData<Rates> rates = new MutableLiveData<>(Rates.NEW_APP) {
            @Override
            protected void onActive() {
                mRead.add("rates");
            }
        };
        InsightsData data = new InsightsData(noted(ExpenseDao.class, mDatabase.expenseDao()),
            noted(RecurringDao.class, mDatabase.recurringDao()), rates, work -> {
                mCalculations.incrementAndGet();
                work.run();
            }, new MutableLiveData<>(new InsightsChoice()), new MutableLiveData<>(null),
            new MutableLiveData<>(LocalDate.now()),
            new MutableLiveData<>(InsightsLayout.parse("").show(section)),
            EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));
        Await.value(InsightsCards.load(section, data));
        return new TreeSet<>(mRead) + " " + mCalculations.get();
    }

    /** An empty database, so Biggest expenses also asks why it has none. */
    @Test
    public void eachOfTheNine_readsOnlyWhatItNeeds() {
        Map<InsightsSection, String> expected = new EnumMap<>(InsightsSection.class);
        expected.put(InsightsSection.ESTIMATE,
            "[observeOccurrencesAfter, observeRules, observeSpending, rates]");
        expected.put(InsightsSection.YEAR_AGO, "[observeSpending]");
        expected.put(InsightsSection.SHARES, "[observeCategories, observeSpending]");
        expected.put(InsightsSection.CHANGES, "[observeCategories, observeSpending]");
        expected.put(InsightsSection.BIGGEST,
            "[observeBiggest, observeCountAboveZero, observeCurrencySums]");
        expected.put(InsightsSection.CATEGORY_WEEKDAYS, "[observeCategories, observeSpending]");
        expected.put(InsightsSection.NO_SPEND, "[observeSpending]");
        expected.put(InsightsSection.FIXED, "[observeSpending]");
        expected.put(InsightsSection.CURRENCIES, "[observeCurrencySums, rates]");
        expected.forEach((section, read) -> {
            String actual = readFor(section);
            assertEquals(section.key, read, actual.substring(0, actual.indexOf(']') + 1));
        });
    }

    /** The first five share one calculation. These two tables are small, so all five read them. */
    @Test
    public void spendingByMonth_alsoReadsCategoriesAndTypes() {
        assertEquals("[observeCategories, observeSpending, observeTypes] 2",
            readFor(InsightsSection.MONTHS));
    }
}
