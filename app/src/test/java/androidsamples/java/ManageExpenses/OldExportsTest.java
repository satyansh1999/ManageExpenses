package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/**
 * Promise to the user: files exported by old versions can always be imported. Never change the files
 * in {@code src/test/resources}; if one of these tests fails, the import is wrong.
 *
 * <p>{@code export-v4.csv} was exported by the real v4 app. {@code export-v3.csv} holds the same data
 * in the layout of v3's export code (v2 wrote the same layout).
 */
public class OldExportsTest {
    @Test
    public void v4() throws IOException {
        // One row has the date "someday"; it is the only one that may be left out.
        // The rest of the 39 expenses: 12,347,529.72 less its 5.00.
        check("export-v4.csv", 38, 12_347_524_72L);
    }

    @Test
    public void v3() throws IOException {
        // As above, and without the expense that has no group name (3.00).
        check("export-v3.csv", 37, 12_347_521_72L);
    }

    private static void check(String file, int expenses, long total) throws IOException {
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

    private static CsvBackup.Contents read(String file) throws IOException {
        try (Reader in = new InputStreamReader(
            OldExportsTest.class.getResourceAsStream("/" + file), StandardCharsets.UTF_8)) {
            return CsvBackup.read(in);
        }
    }
}
