package androidsamples.java.ManageExpenses.data.backup;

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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.CurrencyRate;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.tags.Tags;

/**
 * Promise to the user: files exported by old versions can always be imported. Never change the files
 * in {@code src/test/resources}; if one of these tests fails, the import is wrong.
 *
 * <p>{@code export-v4.csv} was exported by the real v4 app. {@code export-v3.csv} holds the same data
 * in the layout of v3's export code (v2 wrote the same layout). {@code export-v5.csv} was written by
 * the export code of v5.0.0, before anything was changed for v6, and {@code export-v6.csv} by that
 * of v6.0, before anything was changed for v7. {@code export-v10.csv} was exported by the released code
 * of v10.0.0, whose layout is the same from v8 to v11. Its app had counted in dollars for a while.
 *
 * <p>{@code export-v12.csv} was exported by the code of v12.0.0 from an app with the same invented
 * data as the one of v10, and with what is new: {@code saveRows} had split a tour of 100 dollars in
 * three, of which one was moved to another group, had added a bill in three parts, of which one was
 * deleted, and two expenses that are not linked. The method that did it is no longer here.
 *
 * <p>{@code export-v13.csv} was made in the same way by the code of v13.0.0, with tags on many of the
 * expenses and one that a recurring expense had added. Its app also had what is not in such a file: a
 * tag that only an expense in the trash had, an unused one, and a saved search.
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

    @Test
    public void v10() throws Exception {
        CsvBackup.Contents contents = read("export-v10.csv");
        assertEquals(0, contents.unreadable);
        ImportPlan plan = ImportPlan.create(contents, new ImportPlan.AppData(Collections.emptyList(),
            Collections.emptyList(), BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES,
            Collections.emptyList(), Rates.NEW_APP));
        assertEquals(6, plan.newGroups.size());
        assertEquals(2, plan.newGroups.stream().filter(ExpenseGroup::isMonth).count());
        assertEquals(47, plan.newExpenses.size());
        long sum = 0;
        Map<String, Integer> counts = new TreeMap<>();
        Map<String, Long> worth = new TreeMap<>();
        for (Expense expense : plan.newExpenses) {
            sum += expense.amountMinor;
            counts.merge(expense.currency, 1, Integer::sum);
            worth.merge(expense.currency, expense.mainMinor, Long::sum);
            assertEquals("00001010-0000-4000-8000", expense.id.toString().substring(0, 23));
            assertNull(expense.splitId);
        }
        // As the released code imported it.
        assertEquals(7_187_523, sum);
        assertEquals("{EUR=13, GBP=1, INR=14, JPY=6, USD=13}", counts.toString());
        assertEquals("{EUR=108626837, GBP=105625, INR=2445643, JPY=672085, USD=200992048}",
            worth.toString());
        assertEquals(Rates.of(Arrays.asList(new CurrencyRate("INR", "1", true),
            new CurrencyRate("EUR", "91.25", false), new CurrencyRate("GBP", "105.625", false),
            new CurrencyRate("JPY", "0.5625", false), new CurrencyRate("USD", "84.5", false))),
            plan.rates);
        assertEquals(34, plan.newExpenses.stream().filter(e -> e.note != null).count());
        assertEquals("Pets, \"small\"", plan.newCategories.get(0).name);
        assertEquals("Shared", plan.newTypes.get(0).name);
        assertEquals(1, plan.newCategories.size());
        assertEquals(1, plan.newTypes.size());
        // Entered in another currency than the rate leads to.
        Expense cheese = plan.newExpenses.stream()
            .filter(e -> e.title.equals("Cheese")).findFirst().get();
        assertEquals("1.08", cheese.rate);
        assertEquals("USD", cheese.rateCurrency);
        assertEquals("8.50 * 1.08 * 84.5", 77_571, cheese.mainMinor);

        ImportPlan again = ImportPlan.create(contents.rows, plan.newGroups, plan.newExpenses);
        assertEquals(0, again.newExpenses.size());
        assertEquals(0, again.newGroups.size());
        assertEquals(47, again.alreadyPresent);
    }

    @Test
    public void v12() throws Exception {
        CsvBackup.Contents contents = read("export-v12.csv");
        assertEquals(0, contents.unreadable);
        ImportPlan plan = ImportPlan.create(contents, new ImportPlan.AppData(Collections.emptyList(),
            Collections.emptyList(), BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES,
            Collections.emptyList(), Rates.NEW_APP));
        assertEquals(6, plan.newGroups.size());
        assertEquals(54, plan.newExpenses.size());
        long sum = 0;
        Map<String, Integer> counts = new TreeMap<>();
        Map<String, Long> worth = new TreeMap<>();
        Map<UUID, List<String>> splits = new HashMap<>();
        for (Expense expense : plan.newExpenses) {
            sum += expense.amountMinor;
            counts.merge(expense.currency, 1, Integer::sum);
            worth.merge(expense.currency, expense.mainMinor, Long::sum);
            assertEquals("00001212-0000-4000-8000", expense.id.toString().substring(0, 23));
            if (expense.splitId != null) {
                splits.computeIfAbsent(expense.splitId, link -> new ArrayList<>()).add(expense.title);
            }
        }
        // As v12.0.0 imported it.
        assertEquals(7_209_773, sum);
        assertEquals("{EUR=14, GBP=1, INR=17, JPY=6, USD=16}", counts.toString());
        assertEquals("{EUR=108668023, GBP=105625, INR=2457443, JPY=672085, USD=201806599}",
            worth.toString());
        assertEquals("the latest one", "84.5", plan.rates.of("USD"));

        // Also the part in another group; not the one in the trash.
        for (List<String> titles : splits.values()) Collections.sort(titles);
        assertEquals(new HashSet<>(Arrays.asList(
            Arrays.asList("Dinner, on board", "Harbour tour", "Tips"),
            Arrays.asList("Deposit back", "Rice"))), new HashSet<>(splits.values()));
        assertEquals(2, splits.size());
        for (Expense part : plan.newExpenses) {
            if (!"USD".equals(part.currency) || part.splitId == null) continue;
            assertEquals("its own rate", "83.25", part.rate);
        }
        Expense tips = plan.newExpenses.stream()
            .filter(e -> e.title.equals("Tips")).findFirst().get();
        assertEquals("14.40 * 83.25", 119_880, tips.mainMinor);
        assertEquals("Home", plan.newGroups.stream()
            .filter(g -> g.id.equals(tips.groupId)).findFirst().get().name);

        ImportPlan again = ImportPlan.create(contents.rows, plan.newGroups, plan.newExpenses);
        assertEquals(0, again.newExpenses.size());
        assertEquals(0, again.newGroups.size());
        assertEquals(54, again.alreadyPresent);
    }

    @Test
    public void v13() throws Exception {
        CsvBackup.Contents contents = read("export-v13.csv");
        assertEquals(0, contents.unreadable);
        ImportPlan plan = ImportPlan.create(contents, new ImportPlan.AppData(Collections.emptyList(),
            Collections.emptyList(), BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES,
            Collections.emptyList(), Rates.NEW_APP));
        assertEquals(6, plan.newGroups.size());
        assertEquals(55, plan.newExpenses.size());
        long sum = 0;
        Map<String, Long> worth = new TreeMap<>();
        Map<UUID, List<String>> splits = new HashMap<>();
        for (Expense expense : plan.newExpenses) {
            sum += expense.amountMinor;
            worth.merge(expense.currency, expense.mainMinor, Long::sum);
            if (expense.splitId != null) {
                splits.computeIfAbsent(expense.splitId, link -> new ArrayList<>()).add(expense.title);
            }
        }
        // As v13.0.0 imported it. It has one expense more than the file of v12.
        assertEquals(7_269_773, sum);
        assertEquals("{EUR=108668023, GBP=105625, INR=2517443, JPY=672085, USD=201806599}",
            worth.toString());
        assertEquals(2, splits.size());

        Tags tags = Tags.of(plan.newTags());
        assertEquals("one spelling of each, and none that is only in the trash", 22, tags.all().size());
        Map<UUID, List<UUID>> tagsOf = new HashMap<>();
        for (ExpenseTag link : plan.newExpenseTags) {
            tagsOf.computeIfAbsent(link.expenseId, id -> new ArrayList<>()).add(link.tagId);
        }
        Map<String, Integer> counts = new TreeMap<>();
        for (Expense expense : plan.newExpenses) {
            List<UUID> ids = tagsOf.getOrDefault(expense.id, Collections.emptyList());
            counts.merge(String.join("|", tags.names(ids)), 1, Integer::sum);
        }
        Map<String, Integer> expected = new TreeMap<>();
        expected.put("", 20);
        expected.put("Goa 2026", 5);
        expected.put("Work", 6);
        expected.put("Caf\u00e9|Goa 2026|Work", 5);
        expected.put("Cafe|\u0928\u092e\u0938\u094d\u0924\u0947 \ud83c\udf55", 4);
        expected.put("C#|say \"hi\"", 4);
        expected.put("exactly thirty characters long|Work", 4);
        expected.put("1|10|2|3|4|5|6|7|8|9", 4);
        expected.put("Boat|Goa 2026", 1); // the parts of a split
        expected.put("Dinner|Goa 2026", 1);
        expected.put("Club|Sport", 1); // from the recurring expense
        assertEquals(expected, counts);

        ImportPlan again = ImportPlan.create(contents, new ImportPlan.AppData(plan.newGroups,
            plan.newExpenses, BuiltInLabels.CATEGORIES, BuiltInLabels.TYPES,
            Collections.emptyList(), plan.rates, plan.newTags()));
        assertEquals(0, again.newExpenses.size() + again.newGroups.size());
        assertEquals(0, again.newTags().size() + again.newExpenseTags.size());
        assertEquals(55, again.alreadyPresent);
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
