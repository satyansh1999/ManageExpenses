package androidsamples.java.ManageExpenses.ui.rows;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.RowsScreen;
import androidsamples.java.ManageExpenses.testing.ScreenScan;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Measures the screen that adds several expenses with {@link ScreenScan}, in all its states. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RowsScanTest {
    private static final String LONG_TITLE = "Lunch at the market with everybody";

    @Rule public final Screens screens = new Screens();

    private final ScreenScan mScan = new ScreenScan();
    private UUID mTrip;
    private RowsScreen mScreen;

    @Before
    public void prepare() {
        RowsScreen.prepareCamera();
        mTrip = Screens.addGroup("May 2026");
    }

    private void scan(String name) {
        Screens.settle();
        mScan.scan(mScreen.activity, name);
    }

    private void allStates(String theme) {
        mScan.setTheme(theme);
        mScan.ignoreCutOff(LONG_TITLE); // ends with "…", as in the list of a group
        mScreen = RowsScreen.open(Screens.open(), mTrip, "May 2026");
        scan("empty");
        mScreen.type(LONG_TITLE, "12.50+3");
        mScreen.tap(R.id.category);
        Taps.pick(mScreen.fragment(), "Groceries");
        mScreen.add("", "30");
        mScreen.add("Coffee", "4");
        mScreen.tap(R.id.save);
        scan("refused");
        mScreen.tap(R.id.number);
        scan("all closed, one not complete");
        mScreen.openRow(2);
        mScreen.type(R.id.title, "Bus");
        mScreen.tap(R.id.add_note);
        mScreen.type(R.id.note, "to the airport");
        mScreen.addPhotos(5);
        mScreen.addReceipt();
        mScreen.inStrip(5, R.id.photo);
        scan("note, photos and no room for the receipt");
        mScreen.openRow(1);
        mScreen.inStrip(1, R.id.photo);
        scan("receipt");
        mScreen.tap(R.id.change_receipt);
        scan("receipt removed");
        mScreen.tap(R.id.number);
        while (!mScreen.draft().isFull()) {
            mScreen.viewModel().add();
            Objects.requireNonNull(mScreen.draft().open()).title = "Tea";
        }
        mScreen.recreate();
        scan("full");
        ExpenseRepository.getInstance().deleteGroup(mTrip, token -> {});
        Screens.waitUntil(() -> mScreen.isShown(R.id.group_gone));
        scan("group gone");
        mTrip = Screens.addGroup("May 2026");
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
