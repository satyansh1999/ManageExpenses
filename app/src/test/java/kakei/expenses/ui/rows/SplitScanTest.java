package kakei.expenses.ui.rows;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.UUID;

import kakei.expenses.MainActivity;
import kakei.expenses.R;
import kakei.expenses.data.model.Expense;
import kakei.expenses.data.repository.ExpenseRepository;
import kakei.expenses.testing.Await;
import kakei.expenses.testing.RowsScreen;
import kakei.expenses.testing.ScreenScan;
import kakei.expenses.testing.Screens;
import kakei.expenses.testing.SplitScreen;
import kakei.expenses.testing.Taps;
import kakei.expenses.ui.common.Ui;
import kakei.expenses.ui.groups.GroupsFragmentDirections;
import kakei.expenses.ui.theme.ColourTheme;
import kakei.expenses.ui.theme.ThemePrefs;

/** {@link ScreenScan} for the screen that splits an expense, in each state of its band. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SplitScanTest {
    @Rule public final Screens screens = new Screens();

    private final ScreenScan mScan = new ScreenScan();
    private RowsScreen mScreen;
    private UUID mHome;

    @Before
    public void prepare() {
        mHome = Screens.addGroup("Home");
    }

    private void scan(String name) {
        Screens.settle();
        mScan.scan(mScreen.activity, name);
    }

    private void allStates(String theme) {
        mScan.setTheme(theme);
        Expense hotel = new Expense(UUID.randomUUID(), mHome, "Hotel",
            LocalDateTime.of(2026, 5, 12, 12, 0), 1_234_567_89).withCurrency("USD", "84.5", "INR");
        Await.<Boolean>result(d -> ExpenseRepository.getInstance().addExpense(
            hotel, Collections.emptyList(), d));
        MainActivity activity = Screens.open();
        Ui.navigate(Screens.screen(activity), GroupsFragmentDirections.openGroup(mHome, "Home"));
        Screens.settle();
        mScreen = SplitScreen.open(activity, mHome, hotel.id);
        scan("all assigned");
        mScreen.type(R.id.amount, "1000000");
        scan("something left");
        mScreen.tap(R.id.save);
        scan("refused");
        mScreen.tap(R.id.add_row);
        mScreen.type(R.id.amount, "900000");
        scan("too much");
        mScreen.tap(R.id.close);
        Taps.confirm(mScreen.fragment());
        mScreen.waitUntilClosed();
        mScreen = SplitScreen.openNew(activity, mHome, "Dinner", "");
        scan("asks for the total");
        SplitScreen.typeTotal(mScreen, "500");
        scan("the total can be changed");
    }

    private void lightAndDark(ColourTheme theme) {
        for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
            ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
            Screens.use(theme, mode);
            allStates(theme + " " + mode);
        }
        mScan.assertNoProblems();
    }

    @Test
    public void navy() {
        lightAndDark(ColourTheme.NAVY);
    }

    @Test
    public void indigo() {
        lightAndDark(ColourTheme.INDIGO);
    }

    @Test
    public void nord() {
        lightAndDark(ColourTheme.NORD);
    }

    @Test
    public void solarized() {
        lightAndDark(ColourTheme.SOLARIZED);
    }

    @Test
    public void gruvbox() {
        lightAndDark(ColourTheme.GRUVBOX);
    }

    @Test
    public void catppuccin() {
        lightAndDark(ColourTheme.CATPPUCCIN);
    }

    @Test
    public void rosePine() {
        lightAndDark(ColourTheme.ROSE_PINE);
    }

    @Test
    public void dracula() {
        lightAndDark(ColourTheme.DRACULA);
    }

    @Test
    public void largeFont() {
        RuntimeEnvironment.setFontScale(2);
        allStates("font 2");
        mScan.assertNoProblems();
    }

    @Test
    public void landscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        allStates("landscape");
        mScan.assertNoProblems();
    }

    @Test
    public void largeFont_landscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        RuntimeEnvironment.setFontScale(2);
        allStates("font 2 landscape");
        mScan.assertNoProblems();
    }
}
