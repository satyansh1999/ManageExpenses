package androidsamples.java.ManageExpenses.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.settings.RateSheet;

/** Entering amounts in other currencies, and the filters on the screen of a group. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CurrencyScreensTest {
    @Rule public final Screens screens = new Screens();

    private static final LocalDateTime DATE = LocalDateTime.of(2026, 2, 14, 12, 0);

    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void openApp() {
        mRepository = ExpenseRepository.getInstance();
        mTrip = Screens.addGroup("Goa trip");
        mActivity = Screens.open();
    }

    // The editor

    @Test
    public void aRateIsTypedOnce_andSuggestedTheNextTime() {
        openNew();
        assertEquals(View.GONE, view(R.id.rate_layout).getVisibility());
        type(R.id.title, "Hotel");
        type(R.id.amount, "12");
        chooseCurrency("US Dollar");
        assertEquals("1 USD in INR", String.valueOf(rateLayout().getHint()));
        view(R.id.save).performClick();
        assertEquals("Enter the rate", String.valueOf(rateLayout().getError()));
        type(R.id.rate, "0");
        view(R.id.save).performClick();
        assertEquals("Not a rate", String.valueOf(rateLayout().getError()));
        type(R.id.rate, "84,5");
        assertEquals("= ₹1,014.00", String.valueOf(rateLayout().getHelperText()));
        Screens.picture(mActivity, "currency_editor");
        mActivity = Screens.recreate();
        assertEquals("84,5", Screens.textOf(view(R.id.rate)));
        save();
        Expense hotel = only("Hotel");
        assertEquals(12_00, hotel.amountMinor);
        assertEquals("USD", hotel.currency);
        assertEquals("84.5", hotel.rate);
        assertEquals(1_014_00, hotel.mainMinor);

        openNew();
        type(R.id.title, "Taxi");
        type(R.id.amount, "2");
        chooseCurrency("US Dollar");
        assertEquals("84.5", Screens.textOf(view(R.id.rate)));
        chooseCurrency("Indian Rupee");
        assertEquals(View.GONE, view(R.id.rate_layout).getVisibility());
        save();
        assertEquals(2_00, only("Taxi").mainMinor);
    }

    @Test
    public void anExpense_isShownInItsCurrency_withItsWorthBelow() {
        add("Hotel", 12_00, "USD", "84.5");
        add("Tea", 6_00, "INR", null);
        openGroup();
        View row = row("Hotel");
        assertEquals("$12.00\n₹1,014.00", Screens.textOf(row.findViewById(R.id.amount)));
        assertEquals("₹6.00", Screens.textOf(row("Tea").findViewById(R.id.amount)));
        waitFor("₹1,020.00");
        waitFor("2 expenses, 1 converted");
        Screens.picture(mActivity, "currency_group");
        Screens.close();
        RuntimeEnvironment.setFontScale(2);
        mActivity = Screens.open();
        openGroup();
        row("Hotel");
        Screens.picture(mActivity, "large_font_currency_group");
    }

    @Test
    public void editing_keepsTheRate_unlessItIsChanged() {
        Expense hotel = add("Hotel", 12_00, "USD", "80");
        Await.<Boolean>result(done -> mRepository.saveRate("USD", "90", done));
        openExisting(hotel.id);
        assertEquals("80", Screens.textOf(view(R.id.rate)));
        type(R.id.amount, "10");
        save();
        assertEquals(800_00, only("Hotel").mainMinor);
        openExisting(hotel.id);
        type(R.id.rate, "85");
        save();
        assertEquals(850_00, only("Hotel").mainMinor);
        assertEquals("85", Await.value(mRepository.getRates()).of("USD"));
    }

    @Test
    public void theListOfCurrencies_canBeSearched() {
        openNew();
        openCurrencies();
        View sheet = Taps.dialogOf(screen()).requireView();
        ((TextView) sheet.findViewById(R.id.search)).setText("usd");
        Taps.rowIn(sheet, R.id.choices, "US Dollar");
        Screens.waitUntil(() -> ((ViewGroup) sheet.findViewById(R.id.choices)).getChildCount() == 1);
        ((TextView) sheet.findViewById(R.id.search)).setText("zzzz");
        Screens.waitUntil(() -> Taps.find(sheet, "No currency with this name.") != null);
        Screens.picture(mActivity, "currency_not_found");
        ((TextView) sheet.findViewById(R.id.search)).setText("");
        Taps.rowIn(sheet, R.id.choices, "Indian Rupee"); // that of the app comes first
        Screens.picture(mActivity, "currency_picker");
    }

    // The settings

    @Test
    public void theCurrencyOfTheApp_isAskedForARate_andChangesAllTotals() {
        add("Tea", 160_00, "INR", null);
        openSettings();
        View row = mActivity.findViewById(R.id.currency);
        waitFor("Indian Rupee (INR)");
        row.performClick();
        pickCurrency("US Dollar");
        Screens.waitUntil(() -> Taps.hasDialog(screen())
            && Taps.dialogOf(screen()) instanceof RateSheet);
        Screens.picture(mActivity, "currency_change");
        saveSheet();
        assertTrue("without a rate", Taps.hasDialog(screen()));
        ((TextView) sheet(R.id.rate)).setText("80");
        saveSheet();
        Screens.waitUntil(() -> Taps.find(row, "US Dollar (USD)") != null);
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
        openGroup();
        waitFor("$2.00");
        assertEquals("₹160.00\n$2.00", Screens.textOf(row("Tea").findViewById(R.id.amount)));
    }

    @Test
    public void anEmptyApp_changesItsCurrencyAtOnce() {
        openSettings();
        View row = mActivity.findViewById(R.id.currency);
        waitFor("Indian Rupee (INR)");
        row.performClick();
        pickCurrency("Euro");
        Screens.waitUntil(() -> Taps.find(row, "Euro (EUR)") != null);
        assertTrue(!Taps.hasDialog(screen()));
        openNew();
        assertEquals("Currency: Euro", String.valueOf(((TextInputLayout)
            view(R.id.amount_layout)).getStartIconContentDescription()));
    }

    @Test
    public void rates_canBeChanged_forWhatComesNext() {
        Expense hotel = add("Hotel", 10_00, "USD", "80");
        openSettings();
        Screens.waitUntil(() -> Await.value(mRepository.getRates()).of("USD") != null);
        mActivity.findViewById(R.id.rates).performClick();
        View list = Taps.dialogOf(screen()).requireView();
        Taps.rowIn(list, R.id.choices, "1 USD = 80 INR");
        Screens.picture(mActivity, "currency_rates");
        Taps.pick(screen(), "US Dollar");
        assertEquals("80", ((TextView) sheet(R.id.rate)).getText().toString());
        ((TextView) sheet(R.id.rate)).setText("90");
        saveSheet();
        Await.value(mRepository.getRates(), rates -> "90".equals(rates.of("USD")));
        assertEquals(hotel, only("Hotel"));
    }

    // The filters in a group

    @Test
    public void filters_changeTheListTheCountAndTheTotal() {
        add("Tea", 10_00, "INR", null);
        add("Hotel", 1_00, "USD", "80");
        UUID food = BuiltInLabels.CATEGORIES.get(0).id;
        assertTrue(Await.<Boolean>result(done -> mRepository.addExpense(new Expense(
            UUID.randomUUID(), mTrip, "Lunch", DATE, 5_00, food, BuiltInLabels.NEED), done)));
        openGroup();
        waitFor("₹95.00");
        waitFor("2 without a category");
        assertEquals(List.of("Date", "Category", "Type", "Amount", "Currency"), chips());
        Screens.picture(mActivity, "group_filters");
        chip("Category").performClick();
        Taps.pick(screen(), "Food");
        done();
        waitFor("₹5.00");
        waitFor("1 of 3 expenses");
        assertEquals(View.GONE, mActivity.findViewById(R.id.without_category).getVisibility());
        Screens.picture(mActivity, "group_filtered");
        mActivity = Screens.recreate();
        waitFor("1 of 3 expenses");
        chip("Food").performCloseIconClick();
        waitFor("₹95.00");

        chip("Currency").performClick();
        Taps.pick(screen(), "US Dollar");
        done();
        waitFor("₹80.00");
        assertEquals(List.of("Date", "Category", "Type", "Amount", "USD"), chips());
        chip("Amount").performClick();
        ((TextView) sheet(R.id.max)).setText("50");
        saveSheet();
        waitFor("Nothing found");
        waitFor("0 of 3 expenses");
        chip("Clear all").performClick();
        waitFor("₹95.00");
        assertNull("only one group here", Taps.find(root(), "Group"));
    }

    @Test
    public void withoutExpenses_thereIsNothingToFilter() {
        openGroup();
        waitFor("No expenses in this group yet");
        assertEquals(View.GONE, root().findViewById(R.id.filters).getVisibility());
    }

    // Helpers

    private Expense add(String title, long amount, String currency, String rate) {
        Expense expense = new Expense(UUID.randomUUID(), mTrip, title, DATE, amount)
            .withCurrency(currency, rate, rate == null ? null : "INR");
        assertTrue(Await.<Boolean>result(done -> mRepository.addExpense(expense, done)));
        return only(title);
    }

    private Expense only(String title) {
        Expense found = null;
        for (Expense expense : Await.value(mRepository.getExpenses(mTrip))) {
            if (!expense.title.equals(title)) continue;
            assertNull(found);
            found = expense;
        }
        return found;
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View root() {
        return screen().requireView();
    }

    private View view(int id) {
        return root().findViewById(id);
    }

    private TextInputLayout rateLayout() {
        Screens.settle();
        return (TextInputLayout) view(R.id.rate_layout);
    }

    private View sheet(int id) {
        return Taps.dialogOf(screen()).requireView().findViewById(id);
    }

    private void saveSheet() {
        sheet(R.id.save).performClick();
        Screens.settle();
    }

    private void done() {
        sheet(R.id.done).performClick();
        Screens.settle();
    }

    private void type(int field, String text) {
        ((TextView) view(field)).setText(text);
        Screens.settle();
    }

    private void chooseCurrency(String name) {
        openCurrencies();
        pickCurrency(name);
    }

    /** The list is long, so it needs the search. */
    private void pickCurrency(String name) {
        ((TextView) sheet(R.id.search)).setText(name);
        Taps.pick(screen(), name);
    }

    /** The sign does nothing until the app has read the rates. */
    private void openCurrencies() {
        Screens.waitUntil(() -> {
            view(R.id.amount_layout)
                .findViewById(com.google.android.material.R.id.text_input_start_icon).performClick();
            return Taps.hasDialog(screen());
        });
    }

    private void openNew() {
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip));
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
    }

    private void openExisting(UUID id) {
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
    }

    private void save() {
        view(R.id.save).performClick();
        Screens.waitUntil(() -> !(screen() instanceof ExpenseEditorFragment));
    }

    private void openGroup() {
        Ui.openTab(screen(), R.id.nav_groups, null);
        Screens.settle();
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
        Screens.settle();
    }

    private void openSettings() {
        Ui.openTab(screen(), R.id.nav_settings, null);
        Screens.settle();
    }

    private View row(String title) {
        return Taps.rowIn(root(), R.id.list, title);
    }

    private void waitFor(String text) {
        try {
            Screens.waitUntil(() -> Taps.find(root(), text) != null);
        } catch (AssertionError e) {
            List<String> shown = new ArrayList<>();
            collect(root(), shown);
            throw new AssertionError(text + " is not among " + shown, e);
        }
    }

    private static void collect(View view, List<String> texts) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView) texts.add(((TextView) view).getText().toString());
        if (!(view instanceof ViewGroup)) return;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            collect(((ViewGroup) view).getChildAt(i), texts);
        }
    }

    private List<String> chips() {
        Screens.settle();
        List<String> texts = new ArrayList<>();
        ViewGroup chips = (ViewGroup) ((ViewGroup) root().findViewById(R.id.filters)).getChildAt(0);
        for (int i = 0; i < chips.getChildCount(); i++) {
            if (chips.getChildAt(i).getVisibility() == View.VISIBLE) {
                texts.add(((Chip) chips.getChildAt(i)).getText().toString());
            }
        }
        return texts;
    }

    private Chip chip(String text) {
        Screens.settle();
        return (Chip) Taps.find(root().findViewById(R.id.filters), text);
    }
}
