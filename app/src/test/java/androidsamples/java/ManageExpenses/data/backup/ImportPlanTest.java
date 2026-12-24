package androidsamples.java.ManageExpenses.data.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.LegacyMigration;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.logic.money.Rates;

public class ImportPlanTest {
    private static final List<Category> NO_CATEGORIES = Collections.emptyList();
    private static final List<SpendType> NO_TYPES = Collections.emptyList();
    private static final LocalDateTime DAY = LocalDateTime.of(2024, 1, 1, 0, 0);
    private static final String V4 = "Group,Date,Amount,Description\n";
    private static final String V5 = "Group,Date,Amount,Description,ID\n";
    private static final String DATE = "\"Mon, Jan 01, 2024\"";

    private final List<ExpenseGroup> mGroups = new ArrayList<>();
    private final List<Expense> mExpenses = new ArrayList<>();

    /** Imports into the lists above, checking the constraints of the database. */
    private ImportPlan importText(String text) throws Exception {
        ImportPlan plan = ImportPlan.create(
            CsvBackup.read(new StringReader(text)).rows, mGroups, mExpenses);
        for (ExpenseGroup group : plan.newGroups) {
            for (ExpenseGroup other : mGroups) {
                assertNotEquals(other.id, group.id);
                assertNotEquals(other.name, group.name);
            }
            mGroups.add(group);
        }
        for (Expense expense : plan.newExpenses) {
            assertEquals(1, mGroups.stream().filter(g -> g.id.equals(expense.groupId)).count());
            assertEquals(0, mExpenses.stream().filter(e -> e.id.equals(expense.id)).count());
            mExpenses.add(expense);
        }
        return plan;
    }

    private void assertImport(String text, int added, int alreadyPresent) throws Exception {
        ImportPlan plan = importText(text);
        assertEquals("added", added, plan.newExpenses.size());
        assertEquals("already present", alreadyPresent, plan.alreadyPresent);
    }

    private String export() throws Exception {
        StringWriter out = new StringWriter();
        CsvBackup.write(out, mGroups, mExpenses, NO_CATEGORIES, NO_TYPES, Rates.NEW_APP);
        return out.toString();
    }

    private ExpenseGroup addGroup(String name) {
        ExpenseGroup group = new ExpenseGroup(UUID.randomUUID(), name, DAY);
        mGroups.add(group);
        return group;
    }

    private Expense addExpense(ExpenseGroup group, String title, long amount) {
        Expense expense = new Expense(UUID.randomUUID(), group.id, title, DAY, amount);
        mExpenses.add(expense);
        return expense;
    }

    @Test
    public void equalExpensesWithoutIdsAreCounted() throws Exception {
        String twice = V4 + "Food," + DATE + ",5.00,Tea\nFood," + DATE + ",5.00,Tea\n";
        assertImport(twice, 2, 0);
        assertImport(twice, 0, 2);
        assertImport(twice + "Food," + DATE + ",5.00,Tea\n", 1, 2);
    }

    @Test
    public void anyDifferenceMakesAnotherExpense() throws Exception {
        assertImport(V4 + "Food," + DATE + ",5.00,Tea\n", 1, 0);
        assertImport(V4 + "Food," + DATE + ",5.00,tea\n"
            + "Food," + DATE + ",5.01,Tea\n"
            + "Food,\"Mon, Jan 01, 2024 00:00:01\",5.00,Tea\n"
            + "food," + DATE + ",5.00,Tea\n", 4, 0);
    }

    @Test
    public void sameFileFromV3AndV4() throws Exception {
        assertImport("Food,Mon, Jan 01, 2024,0.0,_\nFood,Mon, Jan 01, 2024,12.345,Lunch\n", 1, 0);
        assertImport(V4 + "Food,\"Mon, Jan 01, 2024 00:00:00\",0.00,_\n"
            + "Food,\"Mon, Jan 01, 2024 00:00:00\",12.35,Lunch\n", 0, 1);
        assertEquals(1, mGroups.size());
    }

    /** v2 and v3 wrote only the day. */
    @Test
    public void rowsWithoutATimeStandForAnExpenseOfThatDay() throws Exception {
        String at = "Food,\"Mon, Jan 01, 2024 ";
        String v3 = "Food,Mon, Jan 01, 2024,5.0,Tea\n";
        assertImport(V4 + at + "13:45:10\",5.00,Tea\n" + at + "00:00:00\",5.00,Tea\n", 2, 0);
        assertImport(v3 + v3, 0, 2);
        assertImport(v3 + v3 + v3, 1, 2);
        assertImport("Food,Tue, Jan 02, 2024,5.0,Tea\nFood,Mon, Jan 01, 2024,5.0,tea\n"
            + "Food,Mon, Jan 01, 2024,5.1,Tea\nTrip,Mon, Jan 01, 2024,5.0,Tea\n", 4, 0);
    }

    /** The row with the time gets its own expense, although the one without comes first. */
    @Test
    public void equalTimesAreMatchedFirst() throws Exception {
        String exact = "Food,\"Mon, Jan 01, 2024 13:45:10\",5.00,Tea\n";
        assertImport(V4 + exact, 1, 0);
        assertImport(V4 + "Food," + DATE + ",5.00,Tea\n" + exact, 1, 1);
        assertEquals(DAY, mExpenses.get(1).date);
    }

    @Test
    public void ownExportAddsNothing() throws Exception {
        ExpenseGroup food = addGroup("Food");
        addGroup("Empty");
        addExpense(food, "Tea", 500);
        addExpense(food, "Tea", 500);
        addExpense(food, "_", 0);
        assertImport(export(), 0, 3);
        assertEquals(2, mGroups.size());
    }

    @Test
    public void editedExpenseKeepsTheVersionInTheApp() throws Exception {
        ExpenseGroup food = addGroup("Food");
        Expense old = addExpense(food, "Tea", 500);
        String file = export();
        Expense edited = new Expense(old.id, addGroup("Drinks").id, "Coffee", DAY, 700);
        mExpenses.set(0, edited);
        assertImport(file, 0, 1);
        assertEquals(Collections.singletonList(edited), mExpenses);
    }

    @Test
    public void renamedGroupIsFoundByItsId() throws Exception {
        ExpenseGroup food = addGroup("Food");
        addExpense(food, "Tea", 500);
        String file = export();
        mExpenses.clear();
        mGroups.set(0, new ExpenseGroup(food.id, "Meals", DAY));
        addGroup("Food"); // Another group has taken the old name.
        assertImport(file, 1, 0);
        assertEquals(2, mGroups.size());
        assertEquals(food.id, mExpenses.get(0).groupId);
    }

    @Test
    public void groupWithAnotherIdIsFoundByItsName() throws Exception {
        addExpense(addGroup("Food"), "Tea", 500);
        String file = export();
        mGroups.clear();
        mExpenses.clear();
        ExpenseGroup food = addGroup("Food");
        assertImport(file, 1, 0);
        assertEquals(Collections.singletonList(food), mGroups);
        assertEquals(food.id, mExpenses.get(0).groupId);
    }

    /** The row without an id was typed into an export, and equals one that is in the app. */
    @Test
    public void rowsWithAndWithoutIdDoNotTakeEachOthersPlace() throws Exception {
        Expense tea = addExpense(addGroup("Food"), "Tea", 500);
        String row = "Food," + DATE + ",5.00,Tea,";
        for (String file : new String[] {V5 + row + tea.id + "\n" + row + "\n",
            V5 + row + "\n" + row + tea.id + "\n"}) {
            mExpenses.clear();
            mExpenses.add(tea);
            assertImport(file, 1, 1);
            assertImport(file, 0, 2);
        }
    }

    @Test
    public void repeatedIdsInOneFile() throws Exception {
        UUID id = UUID.randomUUID();
        String row = "Food," + DATE + ",5.00,Tea," + id + "\n";
        assertImport(V5 + row + row, 1, 1);
        UUID group = UUID.randomUUID();
        assertImport(V5 + "A," + DATE + ",0.00,_," + group + "\nB," + DATE + ",0.00,_," + group + "\n",
            0, 0);
        assertEquals(3, mGroups.size());
    }

    @Test
    public void creationDateOfNewGroups() throws Exception {
        importText(V4 + "A,\"Tue, Jan 02, 2024\",0.00,_\n"
            + "A,\"Thu, Jan 04, 2024\",0.00,_\n"
            + "A,\"Wed, Jan 03, 2024\",0.00,_\n"
            + "A,\"Fri, Jan 05, 2024\",1.00,x\n"
            + "B,\"Tue, Jan 02, 2024\",1.00,x\n"
            + "B,\"Wed, Jan 03, 2024\",1.00,x\n"
            + "C,\"Wed, Jan 03, 2024\",0.00,_\n");
        assertEquals(Arrays.asList("A", "B", "C"),
            Arrays.asList(mGroups.get(0).name, mGroups.get(1).name, mGroups.get(2).name));
        assertEquals(DAY.plusDays(3), mGroups.get(0).createdAt);
        assertEquals(DAY.plusDays(2), mGroups.get(1).createdAt);
        assertEquals(DAY.plusDays(2), mGroups.get(2).createdAt);
    }

    @Test
    public void ungroupedExpensesMeetThoseOfTheMigration() throws Exception {
        addExpense(addGroup(LegacyMigration.UNNAMED_GROUP), "Tea", 500);
        assertImport(V4 + "," + DATE + ",5.00,Tea\n", 0, 1);
        assertEquals(1, mGroups.size());
    }
}
