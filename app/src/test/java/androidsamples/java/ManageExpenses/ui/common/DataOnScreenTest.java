package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.content.Context;
import android.database.Cursor;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;

/** Amounts for the user, and what the data layer and the screens must agree on. */
@RunWith(AndroidJUnit4.class)
public class DataOnScreenTest {
    @Rule public final Screens screens = new Screens();

    @Test
    public void usesTheSeparatorsOfTheLanguage() {
        Locale india = new Locale("en", "IN");
        assertEquals("₹1,00,00,14,085.48", Money.display(100_001_408_548L, india, "INR"));
        assertEquals("₹1,000,014,085.48", Money.display(100_001_408_548L, Locale.US, "INR"));
        assertEquals("1.000.014.085,48\u00A0₹",
            Money.display(100_001_408_548L, Locale.GERMANY, "INR"));
        assertEquals("₹0.00", Money.display(0, india, "INR"));
        assertEquals("₹0.05", Money.display(5, india, "INR"));
        assertEquals("-₹1,234.50", Money.display(-123_450, india, "INR"));
        assertEquals("₹999.00", Money.display(99_900, india, "INR"));
        assertEquals("$92,233,720,368,547,758.07", Money.display(Long.MAX_VALUE, Locale.US, "USD"));
        assertEquals("no small change", "¥1,200", Money.display(120_000, Locale.US, "JPY"));
        assertEquals("but nothing is hidden", "¥12.50", Money.display(1_250, Locale.US, "JPY"));
        assertEquals("two decimals, as everywhere", "KWD\u00A01.50",
            Money.display(150, Locale.US, "KWD"));
    }

    /** A key that {@link CategoryLook} does not know would silently get the look of "Other". */
    @Test
    public void builtInLabelsUseExistingIconsAndColours() {
        for (Category category : BuiltInLabels.CATEGORIES) {
            assertEquals(category.icon, CategoryLook.Icon.of(category.icon).key);
            assertEquals(category.colour, CategoryLook.Colour.of(category.colour).key);
        }
        for (SpendType type : BuiltInLabels.TYPES) {
            assertEquals(type.colour, CategoryLook.Colour.of(type.colour).key);
        }
    }

    @Test
    public void aFailedChange_isShownUntilItIsClosed() {
        Context context = ApplicationProvider.getApplicationContext();
        ExpenseDatabase database = ExpenseDatabase.builder(context, null)
            .allowMainThreadQueries().build();
        ExpenseRepository.setInstance(
            new ExpenseRepository(context, database, LocalDateTime::now));
        UUID trip = Screens.addGroup("Goa trip");
        MainActivity activity = Screens.open();
        fillStorage(database);
        String title = new String(new char[100_000]).replace('\0', 'x');
        Screens.addExpense(trip, title, LocalDateTime.of(2026, 3, 1, 10, 0), 100);

        Screens.waitUntil(() -> message(activity) != null);
        assertEquals(activity.getString(R.string.save_failed_storage_full),
            message(activity).getText().toString());

        MainActivity rotated = Screens.recreate();
        Taps.messageButton(rotated).performClick();
        Screens.waitUntil(() -> message(rotated) == null);
        assertNull(ExpenseRepository.getInstance().getFailure().getValue());
        assertNull(message(Screens.recreate()));
    }

    private static TextView message(MainActivity activity) {
        return activity.findViewById(com.google.android.material.R.id.snackbar_text);
    }

    /** The database may not grow any more, as when the storage of the phone is full. */
    private static void fillStorage(ExpenseDatabase database) {
        long pages;
        try (Cursor c = database.query("PRAGMA page_count", null)) {
            c.moveToFirst();
            pages = c.getLong(0);
        }
        try (Cursor c = database.query("PRAGMA max_page_count = " + pages, null)) {
            c.moveToFirst();
        }
    }
}
