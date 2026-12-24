package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertTrue;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.RecurringOccurrence;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.insights.cards.InsightsCards;

/** INS-10: 20,000 expenses in ten years, and all 14 sections. */
@RunWith(AndroidJUnit4.class)
public class QaSpeedTest {
    @Test
    public void twentyThousandExpenses() {
        ExpenseDatabase database = ExpenseDatabase.builder(
            ApplicationProvider.getApplicationContext(), null).allowMainThreadQueries().build();
        Random random = new Random(1);
        LocalDate today = LocalDate.of(2026, 4, 30);
        ExpenseGroup group = ExpenseGroup.custom(UUID.randomUUID(), "Home",
            LocalDateTime.of(2016, 1, 1, 0, 0), null, null);
        database.runInTransaction(() -> {
            database.expenseDao().insertGroup(group);
            database.currencyDao().save(Rates.NEW_APP.with("USD", "84.5"));
            List<Category> categories = database.expenseDao().allCategories();
            List<Expense> expenses = new ArrayList<>();
            List<RecurringOccurrence> records = new ArrayList<>();
            for (int i = 0; i < 20_000; i++) {
                Expense expense = new Expense(new UUID(random.nextLong(), random.nextLong()), group.id,
                    "Something " + i, today.minusDays(random.nextInt(3_650)).atTime(12, 0),
                    random.nextInt(500_000), categories.get(random.nextInt(categories.size())).id, null);
                expenses.add(i % 10 == 0 ? expense.withCurrency("USD", "84.5", "INR") : expense);
                if (i % 5 == 0) {
                    records.add(new RecurringOccurrence(UUID.randomUUID(), today, expense.id));
                }
            }
            database.expenseDao().insertExpenses(expenses);
            database.recurringDao().insertOccurrences(records);
        });
        InsightsLayout layout = InsightsLayout.parse("");
        for (InsightsSection section : InsightsSection.values()) layout = layout.show(section);
        for (InsightsChoice.Span span : new InsightsChoice.Span[] {InsightsChoice.Span.SIX_MONTHS,
            InsightsChoice.Span.TWELVE_MONTHS, InsightsChoice.Span.DATES}) {
            InsightsChoice choice = new InsightsChoice().with(c -> {
                c.span = span;
                c.dates = new InsightsChoice.Days(LocalDate.of(2020, 1, 1), today);
                c.weekSpan = InsightsChoice.WeekSpan.ALL;
                c.gridSpan = InsightsChoice.WeekSpan.ALL;
            });
            open(database, layout, choice, today);
        }
        database.close();
    }

    private void open(ExpenseDatabase database, InsightsLayout layout, InsightsChoice choice,
                      LocalDate today) {
        AtomicLong calculated = new AtomicLong();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        long start = System.nanoTime();
        InsightsData data = new InsightsData(database.expenseDao(), database.recurringDao(),
            new MutableLiveData<>(Rates.NEW_APP), work -> executor.execute(() -> {
                long before = System.nanoTime();
                work.run();
                calculated.addAndGet(System.nanoTime() - before);
            }), new MutableLiveData<>(choice), new MutableLiveData<>(null), new MutableLiveData<>(today),
            new MutableLiveData<>(layout), EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));
        Map<String, Long> times = new TreeMap<>();
        List<Runnable> stop = new ArrayList<>();
        for (InsightsSection section : InsightsSection.values()) {
            LiveData<?> numbers = InsightsCards.load(section, data);
            androidx.lifecycle.Observer<Object> observer =
                value -> times.putIfAbsent(section.key, (System.nanoTime() - start) / 1_000_000);
            numbers.observeForever(observer);
            stop.add(() -> numbers.removeObserver(observer));
        }
        long onMain = (System.nanoTime() - start) / 1_000_000;
        Screens.waitUntil(() -> times.size() == InsightsSection.values().length);
        long all = (System.nanoTime() - start) / 1_000_000;
        System.out.println("QA speed " + choice.span + ": all after " + all + " ms, calculated "
            + calculated.get() / 1_000_000 + " ms, main thread at the start " + onMain + " ms, " + times);
        for (Runnable each : stop) each.run();
        executor.shutdown();
        assertTrue("INS-10: " + calculated.get() / 1_000_000 + " ms", calculated.get() < 1_000_000_000L);
    }
}
