package androidsamples.java.ManageExpenses.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import androidsamples.java.ManageExpenses.logic.money.Rates;

/** The currency and the rate of several expenses that are typed one after the other. */
@RunWith(RobolectricTestRunner.class)
public class CurrencyChoiceTest {
    private static final Rates RATES = Rates.NEW_APP.with("USD", "84.5");

    /** Example E3 of v12.0. */
    @Test
    public void nextRow_copiesARateTypedByHand_asTypedByHand() {
        CurrencyChoice first = dollars();
        assertEquals("84.5", first.fill(RATES, ""));
        CurrencyChoice second = first.copyForNextRow("85");
        assertNull("the copied text stays", second.fill(RATES, "85"));
        assertTrue(second.isRateByHand("85"));
        assertTrue("also if it is the latest one by now", second.isRateByHand("84.5"));
        assertEquals("85", first.rateForRow(RATES, "85"));
        assertEquals("84.5", second.rateForRow(RATES, "84.5"));

        CurrencyChoice restored = new CurrencyChoice(second.toBundle());
        assertNull(restored.fill(RATES, "84.5"));
        assertTrue(restored.isRateByHand("84.5"));
        assertTrue("and the one after it", second.copyForNextRow("84.5").isRateByHand("84.5"));
    }

    /** The variant of E3. */
    @Test
    public void nextRow_startedBeforeARateWasTyped_keepsTheOneItShows() {
        CurrencyChoice first = dollars();
        first.fill(RATES, "");
        CurrencyChoice second = first.copyForNextRow("84.5");
        assertNull(second.fill(RATES, "84.5"));
        assertFalse(second.isRateByHand("84.5"));
        assertTrue(first.isRateByHand("85"));
        // The first one has been saved, and its rate is the latest one.
        assertEquals("84.5", second.rateForRow(RATES.with("USD", "85"), "84.5"));
    }

    @Test
    public void changesOfARow_doNotReachTheOneItWasCopiedTo() {
        CurrencyChoice first = dollars();
        first.fill(RATES, "");
        CurrencyChoice second = first.copyForNextRow("84.5");
        first.choose("EUR");
        assertEquals("USD", second.currency(RATES));
        second.choose("INR");
        assertEquals("EUR", first.currency(RATES));
    }

    @Test
    public void nextRow_afterTheMainCurrency_startsWithTheLatestRate() {
        CurrencyChoice first = dollars();
        first.fill(RATES, "");
        first.choose("INR"); // the field with 85 goes out of sight
        assertFalse(first.isRateByHand("85"));
        CurrencyChoice second = first.copyForNextRow("85");
        assertEquals("INR", second.currency(RATES));
        assertNull(second.rateForRow(RATES, "85"));
        second.choose("USD");
        assertEquals("84.5", second.fill(RATES, "85"));
        assertFalse(second.isRateByHand("84.5"));

        assertEquals("INR", new CurrencyChoice(null).copyForNextRow("").currency(RATES));
    }

    @Test
    public void rateThatNobodyTyped_isUsedExactly() {
        Rates rates = Rates.NEW_APP.with("USD", "84.5").withMain("USD", "84.5");
        CurrencyChoice choice = new CurrencyChoice(null);
        choice.choose("INR");
        String shown = choice.fill(rates, "");
        assertEquals("0.0118343", shown);
        assertEquals(rates.of("INR"), choice.rateForRow(rates, shown));
        assertEquals("the same text, typed in the row before", shown,
            choice.copyForNextRow("1").rateForRow(rates, shown));
    }

    @Test
    public void rateWithAComma_isUnderstood() {
        CurrencyChoice choice = dollars();
        choice.fill(RATES, "");
        assertEquals("85.5", choice.rateForRow(RATES, "85,5"));
    }

    private static CurrencyChoice dollars() {
        CurrencyChoice choice = new CurrencyChoice(null);
        choice.choose("USD");
        return choice;
    }
}
