package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collections;

/**
 * Promise to the user: files exported by old versions can always be imported. Never change the files
 * in {@code src/test/resources}; if one of these tests fails, the import is wrong.
 *
 * <p>{@code export-v4.csv} was exported by the real v4 app. {@code export-v3.csv} holds the same data
 * in the layout of v3's export code (v2 wrote the same layout). {@code export-v5.csv} was written by
 * the export code of v5.0.0, before anything was changed for v6, and {@code export-v6.csv} by that
 * of v6.0, before anything was changed for v7.
 */
public class OldExportsTest {
    @Test
    public void v4() throws Exception {
        // One row has the date "someday"; it is the only one that may be left out.
        // The rest of the 39 expenses: 12,347,529.72 less its 5.00.
        check("export-v4.csv", 38, 12_347_524_72L);
    }

    @Test
    public void v3() throws Exception {
        // As above, and without the expense that has no group name (3.00).
        check("export-v3.csv", 37, 12_347_521_72L);
    }

    @Test
    public void v5() throws Exception {
        CsvBackup.Contents contents = read("export-v5.csv");
        assertEquals(0, contents.unreadable);
        ImportPlan plan = ImportPlan.create(
            contents.rows, Collections.emptyList(), Collections.emptyList());
        assertEquals(9, plan.newGroups.size());
        assertEquals(30, plan.newExpenses.size());
        long sum = 0;
        for (Expense expense : plan.newExpenses) {
            sum += expense.amountMinor;
            assertEquals("00005555-0000-4000-8000", expense.id.toString().substring(0, 23));
            assertNull(expense.categoryId);
            assertNull(expense.typeId);
        }
        assertEquals(9_223_381_932_783L, sum);
        // The groups named like months become months and keep their names.
        String[] months = {"Jan 2026", "February 2026", "Mar 26", "apr'26", "MAY-2026", "2026-06"};
        for (int i = 0; i < months.length; i++) {
            String name = months[i];
            YearMonth month = YearMonth.of(2026, i + 1);
            assertTrue(name, plan.newGroups.stream()
                .anyMatch(g -> g.name.equals(name) && g.isMonth() && month.equals(g.month)));
        }
        assertEquals(6, plan.newGroups.stream().filter(ExpenseGroup::isMonth).count());

        ImportPlan again = ImportPlan.create(contents.rows, plan.newGroups, plan.newExpenses);
        assertEquals(0, again.newExpenses.size());
        assertEquals(0, again.newGroups.size());
        assertEquals(30, again.alreadyPresent);
    }

    @Test
    public void v6() throws Exception {
        CsvBackup.Contents contents = read("export-v6.csv");
        assertEquals(0, contents.unreadable);
        ImportPlan.AppData empty = new ImportPlan.AppData(Collections.emptyList(),
            Collections.emptyList(), BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES,
            Collections.emptyList(), Rates.NEW_APP);
        ImportPlan plan = ImportPlan.create(contents, empty);
        assertEquals(36, plan.newExpenses.size());
        long sum = 0;
        int withCategory = 0;
        int withType = 0;
        for (Expense expense : plan.newExpenses) {
            sum += expense.amountMinor;
            if (expense.categoryId != null) withCategory++;
            if (expense.typeId != null) withType++;
            assertEquals("00006666-0000-4000-8000", expense.id.toString().substring(0, 23));
        }
        assertEquals(27_670_120_073_908L, sum);
        assertEquals(28, withCategory);
        assertEquals(27, withType);
        assertEquals(3, plan.newExpenses.stream().filter(e -> e.title.equals("_")).count());
        assertEquals(3, plan.newExpenses.stream().filter(e -> e.title.equals("two\nlines")).count());

        assertEquals(7, plan.newGroups.size());
        assertEquals(3, plan.newGroups.stream().filter(ExpenseGroup::isMonth).count());
        ExpenseGroup trip = plan.newGroups.get(3);
        assertEquals("Goa trip, \"2026\"", trip.name);
        assertEquals(LocalDate.of(2026, 3, 5), trip.startDate);
        assertEquals(LocalDate.of(2026, 3, 12), trip.endDate);
        // The user had made this one custom, although its name is a month.
        assertEquals("Apr 2026", plan.newGroups.get(4).name);
        assertFalse(plan.newGroups.get(4).isMonth());
        assertEquals("Pets, \"small\"", plan.newCategories.get(0).name);
        assertEquals("Shared", plan.newTypes.get(0).name);
        assertEquals(1, plan.newCategories.size());
        assertEquals(1, plan.newTypes.size());

        ImportPlan again = ImportPlan.create(contents.rows, plan.newGroups, plan.newExpenses);
        assertEquals(0, again.newExpenses.size());
        assertEquals(0, again.newGroups.size());
        assertEquals(36, again.alreadyPresent);
    }

    @Test
    public void v7() throws Exception {
        CsvBackup.Contents contents = read("export-v7.csv");
        assertEquals(0, contents.unreadable);
        ImportPlan plan = ImportPlan.create(contents, new ImportPlan.AppData(Collections.emptyList(),
            Collections.emptyList(), BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES,
            Collections.emptyList(), Rates.NEW_APP));
        assertEquals(7, plan.newGroups.size());
        assertEquals(36, plan.newExpenses.size());
        long sum = 0;
        for (Expense expense : plan.newExpenses) {
            sum += expense.amountMinor;
            assertEquals("00007777-0000-4000-8000", expense.id.toString().substring(0, 23));
            assertEquals("INR", expense.currency);
            assertEquals(expense.amountMinor, expense.mainMinor);
        }
        assertEquals(27_670_119_889_408L, sum);
        assertEquals(29, plan.newExpenses.stream().filter(e -> e.note != null).count());
        assertEquals(7, plan.newExpenses.stream()
            .filter(e -> "two\nlines, \"quoted\"".equals(e.note)).count());
        assertEquals("negative ones, new in 7.1", 8,
            plan.newExpenses.stream().filter(e -> e.amountMinor < 0).count());

        ImportPlan again = ImportPlan.create(contents.rows, plan.newGroups, plan.newExpenses);
        assertEquals(0, again.newExpenses.size());
        assertEquals(36, again.alreadyPresent);
    }

    private static void check(String file, int expenses, long total) throws Exception {
        CsvBackup.Contents contents = read(file);
        assertEquals(1, contents.unreadable);

        ImportPlan plan = ImportPlan.create(
            contents.rows, Collections.emptyList(), Collections.emptyList());
        assertEquals(expenses, plan.newExpenses.size());
        long sum = 0;
        for (Expense expense : plan.newExpenses) sum += expense.amountMinor;
        assertEquals(total, sum);
        // v4 imported this group's expense but never showed it, because the group has no row.
        assertTrue(plan.newGroups.stream().anyMatch(g -> g.name.equals("Orphans")));

        ImportPlan again = ImportPlan.create(contents.rows, plan.newGroups, plan.newExpenses);
        assertEquals(0, again.newExpenses.size());
        assertEquals(0, again.newGroups.size());
        assertEquals(expenses, again.alreadyPresent);
    }

    private static CsvBackup.Contents read(String file) throws Exception {
        try (Reader in = new InputStreamReader(
            OldExportsTest.class.getResourceAsStream("/" + file), StandardCharsets.UTF_8)) {
            return CsvBackup.read(in);
        }
    }
}
