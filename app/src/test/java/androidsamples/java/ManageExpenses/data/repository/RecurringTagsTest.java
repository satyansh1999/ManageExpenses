package androidsamples.java.ManageExpenses.data.repository;

import static androidsamples.java.ManageExpenses.testing.RowsData.expense;
import static androidsamples.java.ManageExpenses.testing.RowsData.named;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringOccurrence;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.logic.tags.TagInput;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsData;

/** Tags of recurring expenses (TAG-24): each expense gets those that the rule has at that moment. */
@RunWith(AndroidJUnit4.class)
public class RecurringTagsTest {
    @Rule public final RowsData data = new RowsData();

    /** Today is March 15, 2026. */
    private RecurringRule monthly(String start) {
        return RecurringRule.create("Rent", 1_000, null, null, null, data.food,
            RecurringRule.Unit.MONTH, 1, LocalDate.parse(start), null);
    }

    private RecurringResult add(RecurringRule rule, List<TagInput> tags) {
        return Await.result(c -> data.repository.addRule(rule, tags, c));
    }

    private RecurringResult update(RecurringRule rule, List<TagInput> tags) {
        return Await.result(c -> data.repository.updateRule(rule, tags, c));
    }

    private int dueOn(String day) {
        data.now = LocalDate.parse(day).atTime(9, 0);
        return Await.<Integer>result(data.repository::addDueExpenses);
    }

    /** The tags of all expenses, oldest first, such as "2026-01-10 [Goa, Work]". */
    private List<String> expenses() {
        List<Expense> all = new ArrayList<>(data.dao.allExpenses());
        all.sort((a, b) -> a.date.compareTo(b.date));
        List<String> texts = new ArrayList<>();
        for (Expense e : all) texts.add(e.date.toLocalDate() + " " + data.tagsOf(e.id));
        return texts;
    }

    private List<String> tagsOfRule(RecurringRule rule) {
        List<UUID> ids = Await.result(c -> data.repository.loadTagIdsOfRule(rule.id, c));
        return data.tags().names(ids);
    }

    @Test
    public void everyExpenseGetsThem_atOnceAndLater() {
        RecurringRule rule = monthly("2026-02-10");
        assertEquals(2, add(rule, named("Home", "home", "Flat")).added);
        assertEquals("[Flat, Home]", tagsOfRule(rule).toString());
        assertEquals(1, dueOn("2026-04-10"));
        assertEquals("[2026-02-10 [Flat, Home], 2026-03-10 [Flat, Home], 2026-04-10 [Flat, Home]]",
            expenses().toString());
        assertEquals("[Flat, Home]", data.allTags().toString());
    }

    /** What is due was the old rule's. */
    @Test
    public void change_isForExpensesStillToCome() {
        RecurringRule rule = monthly("2026-03-10");
        add(rule, named("Old"));
        data.now = LocalDate.parse("2026-04-20").atTime(9, 0);
        assertEquals(1, update(rule, named("New")).added);
        assertEquals(1, dueOn("2026-05-20"));
        assertEquals("[2026-03-10 [Old], 2026-04-10 [Old], 2026-05-10 [New]]",
            expenses().toString());
        assertEquals("[New]", tagsOfRule(rule).toString());
        update(rule, named());
        dueOn("2026-06-20");
        assertEquals("2026-06-10 []", expenses().get(3));
    }

    @Test
    public void methodsWithoutTags_leaveThem() {
        RecurringRule rule = monthly("2026-03-10");
        add(rule, named("Home"));
        Await.<RecurringResult>result(c -> data.repository.updateRule(rule, c));
        Await.<RecurringResult>result(c -> data.repository.addRule(rule, c));
        Await.<RecurringResult>result(c -> data.repository.setRulePaused(rule.id, true, c));
        Await.<RecurringResult>result(c -> data.repository.setRulePaused(rule.id, false, c));
        UndoToken token = Await.result(data.repository::deleteAll);
        Await.<Boolean>result(c -> data.repository.undo(token, c));
        assertEquals("[Home]", tagsOfRule(rule).toString());
        assertEquals(1, dueOn("2026-04-10"));
        assertEquals("2026-04-10 [Home]", expenses().get(1));
    }

    /** After a double tap, or after Android closed the app. */
    @Test
    public void addingTwice_changesIt() {
        RecurringRule rule = monthly("2026-03-10");
        add(rule, named("Home"));
        assertEquals(0, add(rule, named("Flat")).added);
        assertEquals("[Flat]", tagsOfRule(rule).toString());
        assertEquals("[2026-03-10 [Home]]", expenses().toString());
    }

    /** "Repeat": the rule has the saved tags of the expense, which keeps its own. */
    @Test
    public void ruleFromAnExpense() {
        Expense e = data.addTagged(expense(data.food, "Gym", 1), "Sport").expense; // March 1
        RecurringRule monthly = Await.result(c -> data.repository.loadNewRuleFrom(e.id, c));
        List<UUID> ids = Await.result(c -> data.repository.loadTagIds(e.id, c));
        List<TagInput> tags = new ArrayList<>(TagInput.existing(ids));
        tags.addAll(named("Weekly"));
        RecurringRule weekly = monthly.edited("Gym", 1, null, null, null, data.food,
            RecurringRule.Unit.WEEK, 1, monthly.startDate, null);
        assertEquals(2, Await.<RecurringResult>result(
            c -> data.repository.addRuleFrom(e.id, weekly, tags, c)).added);
        assertEquals("[2026-03-01 [Sport], 2026-03-08 [Sport, Weekly], 2026-03-15 [Sport, Weekly]]",
            expenses().toString());
    }

    /** An expense that is there already, for example from a file, keeps what it has. */
    @Test
    public void expenseThatIsThereAlready_keepsItsTags() {
        RecurringRule rule = monthly("2026-03-10");
        UUID id = RecurringOccurrence.of(rule.id, rule.startDate).expenseId;
        data.addTagged(new Expense(id, data.food, "Rent", rule.startDate.atStartOfDay(), 5), "Own");
        assertEquals(0, add(rule, named("Home")).added);
        assertEquals("[2026-03-10 [Own]]", expenses().toString());
    }

    @Test
    public void ruleThatIsNotSaved_addsNoTag_andADeletedOneLeavesThem() {
        RecurringRule wrong = RecurringRule.create(" ", 1, null, null, null, data.food,
            RecurringRule.Unit.MONTH, 1, LocalDate.of(2026, 3, 10), null);
        assertEquals(RecurringResult.Status.TITLE_MISSING, add(wrong, named("Home")).status);
        RecurringRule rule = monthly("2026-03-10");
        assertEquals(RecurringResult.Status.GONE, update(rule, named("Home")).status);
        assertTrue(data.allTags().isEmpty());

        add(rule, named("Home"));
        Await.<Boolean>result(c -> data.repository.deleteRule(rule.id, c));
        assertTrue(data.database.tagDao().allOfRules().isEmpty());
        assertEquals("[2026-03-10 [Home]]", expenses().toString());
        assertEquals(Collections.singletonList("Home"), data.allTags());
    }

    @Test
    public void aWriteThatFails_changesNothing() {
        RecurringRule rule = monthly("2026-03-10");
        add(rule, named("Home"));
        data.now = LocalDate.parse("2026-04-20").atTime(9, 0);
        Map<String, List<String>> before = data.everything();
        for (String write : new String[] {"INSERT ON rule_tags", "INSERT ON expense_tags"}) {
            data.failBefore(write);
            Await.error(c -> data.repository.updateRule(rule, named("New"), RowsData.as(c)));
            assertEquals(write, before, data.everything());
            data.repair();
        }
    }
}
