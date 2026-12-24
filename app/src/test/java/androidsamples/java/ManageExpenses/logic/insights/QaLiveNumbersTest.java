package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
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
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Executors;

import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.testing.QaSlowNumbers;
import androidsamples.java.ManageExpenses.testing.QaWorld;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.insights.cards.InsightsCards;

/**
 * The numbers of sections that stay open while days pass and expenses, rules and choices change,
 * with a thread for the calculation as in the app.
 */
@RunWith(AndroidJUnit4.class)
public class QaLiveNumbersTest {
    @Test
    public void sectionsStayRight_whateverChanges() {
        for (long seed = 5_001; seed <= 5_012; seed++) {
            QaWorld world = new QaWorld(seed);
            world.fill();
            if (world.slow.first() != null) follow(world, new Random(seed));
            world.database.close();
        }
    }

    private void follow(QaWorld world, Random random) {
        QaSlowNumbers slow = world.slow;
        MutableLiveData<InsightsChoice> choice = new MutableLiveData<>(world.choose());
        MutableLiveData<LocalDate> today = new MutableLiveData<>(slow.today);
        MutableLiveData<Rates> rates = new MutableLiveData<>(world.rates);
        InsightsData data = new InsightsData(world.database.expenseDao(), world.database.recurringDao(),
            rates, Executors.newSingleThreadExecutor(), choice, new MutableLiveData<>(null), today,
            new MutableLiveData<>(InsightsLayout.DEFAULT),
            EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));
        Object[] shown = new Object[QaWorld.SECTIONS.length];
        List<Runnable> stop = new ArrayList<>();
        for (int i = 0; i < shown.length; i++) {
            int index = i;
            @SuppressWarnings("unchecked") LiveData<Object> section =
                (LiveData<Object>) InsightsCards.load(QaWorld.SECTIONS[i], data);
            androidx.lifecycle.Observer<Object> observer = value -> shown[index] = value;
            section.observeForever(observer);
            stop.add(() -> section.removeObserver(observer));
        }
        ExpenseDao dao = world.database.expenseDao();
        LocalDateTime now = LocalDateTime.of(2026, 1, 1, 0, 0);
        assertShown(world, shown, "at first");
        for (int step = 0; step < 25; step++) {
            String what;
            switch (step % 6) {
                case 0:
                    what = "another day";
                    slow.today = random.nextInt(3) == 0 ? YearMonth.from(slow.today).atEndOfMonth()
                        : slow.today.plusDays(1 + random.nextInt(9));
                    // A time such as "6 months" goes on with the day.
                    today.setValue(slow.today);
                    choice.setValue(world.choose());
                    break;
                case 1: {
                    what = "deleted or brought back";
                    QaSlowNumbers.Row row = world.any(slow.rows);
                    if (slow.rows.stream().filter(each -> !each.inTrash).count() < 2) continue;
                    List<UUID> id = Collections.singletonList(row.id);
                    // Those in the group that is in the trash stay there.
                    boolean activeGroup = dao.allGroups().stream()
                        .anyMatch(g -> g.id.equals(dao.findExpenseOrTrash(row.id).groupId));
                    if (!activeGroup) continue;
                    if (row.inTrash) dao.restoreExpenses(id);
                    else dao.trashExpenses(id, now);
                    row.inTrash = !row.inTrash;
                    break;
                }
                case 2:
                    what = "another choice";
                    choice.setValue(world.choose());
                    break;
                case 3: {
                    what = "a rule is paused or goes on";
                    if (slow.rules.isEmpty()) continue;
                    int i = random.nextInt(slow.rules.size());
                    RecurringRule rule = slow.rules.get(i);
                    rule = rule.with(rule.activeFrom, !rule.paused, rule.createdAt);
                    slow.rules.set(i, rule);
                    world.database.recurringDao().updateRule(rule);
                    break;
                }
                case 4:
                    what = "another rate";
                    slow.rates.put("USD", "" + (1 + random.nextInt(9_999)) / 100.0);
                    rates.setValue(rates.getValue().with("USD", slow.rates.get("USD")));
                    break;
                default: {
                    what = "another amount and day";
                    QaSlowNumbers.Row row = world.any(slow.rows);
                    Expense e = dao.findExpenseOrTrash(row.id);
                    row.amount = row.worth = random.nextInt(9_000_00);
                    row.currency = "INR";
                    row.day = slow.today.minusDays(random.nextInt(60));
                    row.date = row.day.atTime(8, 0);
                    dao.updateExpense(new Expense(e.id, e.groupId, e.title, row.date, row.amount,
                        e.categoryId, null, e.trashedAt, null));
                }
            }
            assertShown(world, shown, "step " + step + ", " + what);
        }
        for (Runnable each : stop) each.run();
    }

    private static void assertShown(QaWorld world, Object[] shown, String when) {
        List<String> expected = new ArrayList<>();
        for (InsightsSection section : QaWorld.SECTIONS) expected.add(QaWorld.slow(section, world.slow));
        List<String> texts = new ArrayList<>();
        try {
            Screens.waitUntil(() -> {
                if (Arrays.asList(shown).contains(null)) return false;
                texts.clear();
                for (int i = 0; i < shown.length; i++) {
                    texts.add(QaWorld.fast(QaWorld.SECTIONS[i], shown[i]));
                }
                return texts.equals(expected);
            });
        } catch (AssertionError e) {
            assertEquals(when, String.join("\n#\n", expected), String.join("\n#\n", texts));
        }
        assertTrue(when, texts.equals(expected));
    }
}
