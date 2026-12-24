package androidsamples.java.ManageExpenses.ui.rows;

import android.net.Uri;

import androidx.exifinterface.media.ExifInterface;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.PhotoTests;
import androidsamples.java.ManageExpenses.testing.RowsScreen;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.SplitScreen;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Saves pictures of the screen that splits an expense in {@code app/build/screens/split_in_*.png}. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SplitPicturesTest {
    /** In dp, of an ordinary keyboard, upright and on its side. */
    private static final int KEYBOARD = 270;
    private static final int LOW_KEYBOARD = 190;

    private static final LocalDateTime DATE = LocalDateTime.of(2026, 5, 12, 12, 0);

    @Rule public final Screens screens = new Screens();

    private ExpenseRepository mRepository;
    private RowsScreen mScreen;
    private UUID mGroup;
    private int mKeyboard;

    @Before
    public void prepare() {
        RowsScreen.prepareCamera();
        mRepository = ExpenseRepository.getInstance();
    }

    /** Opens the split of a bill that has two photos. */
    private void open() throws Exception {
        mGroup = Screens.addGroup("May 2026");
        List<UUID> photos = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            Uri picture = Uri.fromFile(PhotoTests.picture(ApplicationProvider.getApplicationContext(),
                "bill" + i + ".jpg", 300, 450, ExifInterface.ORIENTATION_NORMAL));
            photos.add(Await.<UUID>result(
                d -> mRepository.photos().add(picture, UUID.randomUUID(), d)));
        }
        open(new Expense(UUID.randomUUID(), mGroup, "BigBasket", DATE, 1_200_00),
            photos);
    }

    private void open(Expense expense, List<UUID> photos) {
        Await.<Boolean>result(d -> mRepository.addExpense(expense, photos, d));
        MainActivity activity = Screens.open();
        Ui.navigate(Screens.screen(activity),
            GroupsFragmentDirections.openGroup(mGroup, "May 2026"));
        Screens.settle();
        mScreen = SplitScreen.open(activity, mGroup, expense.id);
    }

    private void picture(String name) {
        // The simulated keyboard goes away as soon as Android asks for the insets again.
        mScreen.showKeyboard(mKeyboard);
        Screens.picture(mScreen.activity, "split_in_" + name);
    }

    private void allPictures(String look, int keyboard) throws Exception {
        open();
        picture(look + "_1_opened_without_keyboard");
        mKeyboard = keyboard;
        picture(look + "_1_opened");
        mScreen.type(R.id.amount, "800");
        picture(look + "_2_left");
        mScreen.tap(R.id.save);
        picture(look + "_3_refused");
        mScreen.tap(R.id.add_row);
        mScreen.type(R.id.title, "Shampoo");
        picture(look + "_4_all_assigned");
        mScreen.type(R.id.amount, "450");
        picture(look + "_5_too_much");
        mKeyboard = 0;
        picture(look + "_5_too_much_without_keyboard");
        mScreen.tap(R.id.add_receipt);
        Taps.choose(mScreen.fragment(), 2);
        picture(look + "_6_photos_of_the_expense");
    }

    @Test
    public void light() throws Exception {
        allPictures("light", KEYBOARD);
    }

    @Test
    public void dark() throws Exception {
        Screens.use(ColourTheme.NAVY, ThemePrefs.Mode.DARK);
        allPictures("dark", KEYBOARD);
    }

    @Test
    public void largestFont() throws Exception {
        RuntimeEnvironment.setFontScale(2);
        allPictures("font", KEYBOARD);
    }

    @Test
    public void onItsSide() throws Exception {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        allPictures("side", LOW_KEYBOARD);
    }

    @Test
    public void onItsSideInTheLargestFont() throws Exception {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        RuntimeEnvironment.setFontScale(2);
        allPictures("side_font", LOW_KEYBOARD);
    }

    /** The smallest phones have hardly a line beside the keyboard, too. */
    @Test
    public void smallPhone() throws Exception {
        RuntimeEnvironment.setQualifiers("w320dp-h533dp-port-xhdpi");
        allPictures("small", 230);
    }

    /** The longest band: a large total in a foreign currency with its rate. */
    @Test
    public void foreignInTheLargestFont() {
        RuntimeEnvironment.setFontScale(2);
        mGroup = Screens.addGroup("May 2026");
        open(new Expense(UUID.randomUUID(), mGroup, "Hotel", DATE, 1_234_567_89)
            .withCurrency("USD", "84.5", "INR"), Collections.emptyList());
        mScreen.type(R.id.amount, "1000000");
        picture("font_foreign_without_keyboard");
        mKeyboard = KEYBOARD;
        picture("font_foreign");
    }
}
