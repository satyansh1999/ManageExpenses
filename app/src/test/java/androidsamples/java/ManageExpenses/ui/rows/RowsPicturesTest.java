package androidsamples.java.ManageExpenses.ui.rows;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.testing.RowsScreen;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.TagSheet;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Saves pictures of the screen that adds several expenses in {@code app/build/screens/rows_*.png}. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RowsPicturesTest {
    /** In dp, of an ordinary keyboard, upright and on its side. */
    private static final int KEYBOARD = 270;
    private static final int LOW_KEYBOARD = 190;

    @Rule public final Screens screens = new Screens();

    private RowsScreen mScreen;
    private int mKeyboard;

    @Before
    public void prepare() {
        RowsScreen.prepareCamera();
    }

    private void open() {
        open("May 2026");
    }

    private void open(String name) {
        mScreen = RowsScreen.open(Screens.open(), Screens.addGroup(name), name);
    }

    private void keyboard(int height) {
        mKeyboard = height;
        mScreen.showKeyboard(height);
    }

    private void picture(String name) {
        // The simulated keyboard goes away as soon as Android asks for the insets again.
        mScreen.showKeyboard(mKeyboard);
        Screens.picture(mScreen.activity, "rows_" + name);
    }

    /** With a category and a type each, and the second one without a title. */
    private void typeThree() {
        mScreen.type("Lunch", "12.50");
        choose("Groceries", "Need");
        mScreen.add("", "30");
        choose("Travel", null);
        mScreen.add("Coffee and cake at the station", "4+3.20");
    }

    private void choose(String category, String type) {
        mScreen.tap(R.id.category);
        Taps.pick(mScreen.fragment(), category);
        if (type == null) return;
        mScreen.tap(R.id.type);
        Taps.pick(mScreen.fragment(), type);
    }

    private void allPictures(String look) {
        open();
        keyboard(KEYBOARD);
        picture(look + "_1_opened");
        typeThree();
        picture(look + "_2_three");
        keyboard(0);
        picture(look + "_2_three_without_keyboard");
        mScreen.tap(R.id.save);
        Taps.message(mScreen.activity);
        picture(look + "_3_refused_without_keyboard");
        keyboard(KEYBOARD);
        picture(look + "_3_refused");
        mScreen.type(R.id.title, "Bus");
        keyboard(0);
        mScreen.tap(R.id.number);
        picture(look + "_all_closed");
        mScreen.openRow(1);
        mScreen.tap(R.id.add_note);
        mScreen.type(R.id.note, "with Asha and Ravi, who pay their part tomorrow");
        mScreen.addPhotos(2);
        mScreen.inStrip(2, R.id.photo);
        picture(look + "_4_note_and_photos");
        mScreen.openRow(3);
        mScreen.addPhotos(5);
        mScreen.addReceipt();
        mScreen.inStrip(5, R.id.photo);
        picture(look + "_5_receipt");
        mScreen.openRow(1);
        mScreen.inStrip(3, R.id.photo);
        picture(look + "_5_receipt_in_row");
        mScreen.tap(R.id.change_receipt);
        picture(look + "_5_receipt_removed");
    }

    @Test
    public void light() {
        allPictures("light");
    }

    @Test
    public void dark() {
        Screens.use(ColourTheme.NAVY, ThemePrefs.Mode.DARK);
        allPictures("dark");
    }

    @Test
    public void largestFont() {
        RuntimeEnvironment.setFontScale(2);
        allPictures("font");
    }

    @Test
    public void onItsSide() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        onSide("side");
    }

    @Test
    public void onItsSideInTheLargestFont() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        RuntimeEnvironment.setFontScale(2);
        onSide("side_font");
    }

    private void onSide(String look) {
        open();
        keyboard(LOW_KEYBOARD);
        picture(look + "_1_opened");
        typeThree();
        mScreen.view(R.id.amount).requestFocus();
        picture(look + "_1_amount");
        keyboard(0);
        picture(look + "_2_three");
        mScreen.tap(R.id.save);
        keyboard(LOW_KEYBOARD);
        picture(look + "_3_refused");
    }

    @Test
    public void wideScreen() {
        RuntimeEnvironment.setQualifiers("w800dp-h1200dp-port-xhdpi");
        open();
        typeThree();
        picture("wide");
    }

    // Tags

    @Test
    public void tags() {
        for (String look : new String[] {"light", "dark", "font", "side"}) {
            Screens.close();
            Screens.use(ColourTheme.NAVY,
                look.equals("dark") ? ThemePrefs.Mode.DARK : ThemePrefs.Mode.LIGHT);
            RuntimeEnvironment.setFontScale(look.equals("font") ? 2 : 1);
            RuntimeEnvironment.setQualifiers(
                look.equals("side") ? Screens.LANDSCAPE : Screens.PHONE);
            mKeyboard = 0;
            open("Trip " + look);
            mScreen.type("Lunch", "12.50");
            choose("Groceries", "Need");
            mScreen.tap(R.id.add_note);
            mScreen.type(R.id.note, "x");
            mScreen.tap(R.id.tags);
            TagSheet.type(mScreen.fragment().requireView(), "Goa 2026,Work");
            mScreen.add("Taxi", "30");
            mScreen.tap(R.id.tags);
            TagSheet.type(mScreen.fragment().requireView(), "Goa 2026,Fu");
            picture("tags_" + look);
            keyboard(look.equals("side") ? LOW_KEYBOARD : 300);
            picture("tags_" + look + "_keyboard");
        }
    }
}
