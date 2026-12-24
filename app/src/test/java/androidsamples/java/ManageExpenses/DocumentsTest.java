package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;

/** Behaviour that docs/LIMITATIONS.md describes. */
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
}
