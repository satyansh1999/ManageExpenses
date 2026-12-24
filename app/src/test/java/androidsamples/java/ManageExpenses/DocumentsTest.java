package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;

import java.io.File;
import java.util.Objects;

import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.logic.money.Calculator;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** What docs/LIMITATIONS.md and docs/ARCHITECTURE.md say. */
@RunWith(AndroidJUnit4.class)
public class DocumentsTest {
    @Test
    public void amountsFollowTheLanguage_notOnlyDates() {
        RuntimeEnvironment.setQualifiers("de-rDE");
        assertEquals("1.250,00\u00A0₹",
            Ui.formatAmount(ApplicationProvider.getApplicationContext(), 125_000));
    }

    @Test
    public void aCommaIsADecimalSeparatorToo() {
        assertEquals(1_250, Calculator.evaluate("12,5").amountMinor);
    }

    /** New in version 13 of the app. ARCHITECTURE.md says which version of the app has which. */
    @Test
    public void theDatabaseIsVersion9() {
        ExpenseDatabase database = ExpenseDatabase.builder(
            ApplicationProvider.getApplicationContext(), null).allowMainThreadQueries().build();
        assertEquals(9, database.getOpenHelper().getReadableDatabase().getVersion());
        database.close();
        int latest = 0;
        for (String schema : Objects.requireNonNull(
            new File("schemas", ExpenseDatabase.class.getName()).list())) {
            latest = Math.max(latest, Integer.parseInt(schema.replace(".json", "")));
        }
        assertEquals(9, latest);
    }
}
