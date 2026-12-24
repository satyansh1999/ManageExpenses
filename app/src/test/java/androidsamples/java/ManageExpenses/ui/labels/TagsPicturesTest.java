package androidsamples.java.ManageExpenses.ui.labels;

import static org.junit.Assert.assertEquals;

import android.text.Layout;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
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

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsData;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.ScreenPicturesTest;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** As {@link ScreenPicturesTest}, for the tags in the settings, to app/build/screens/tags_*.png. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TagsPicturesTest {
    private static final String LONG = "Trip to the mountains in 2026";

    @Rule public final Screens screens = new Screens();

    private UUID mGroup;
    private MainActivity mActivity;

    @Before
    public void addTags() {
        mGroup = Screens.addGroup("October");
    }

    private UUID add(String... tags) {
        Expense expense = new Expense(UUID.randomUUID(), mGroup, "Hotel",
            LocalDateTime.of(2026, 10, 3, 9, 0), 800_000);
        Await.<Boolean>result(c -> ExpenseRepository.getInstance().addExpense(
            expense, Collections.emptyList(), RowsData.named(tags), c));
        return expense.id;
    }

    @Test
    public void light() {
        allScreens("tags_light_");
    }

    @Test
    public void dark() {
        Screens.use(ColourTheme.NAVY, ThemePrefs.Mode.DARK);
        allScreens("tags_dark_");
    }

    @Test
    public void solarized() {
        Screens.use(ColourTheme.SOLARIZED, ThemePrefs.Mode.LIGHT);
        allScreens("tags_solarized_light_");
    }

    @Test
    public void landscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        allScreens("tags_landscape_");
    }

    @Test
    public void largeFont() {
        RuntimeEnvironment.setFontScale(2);
        allScreens("tags_large_font_");
    }

    /** The room that a keyboard leaves on a small phone. */
    @Test
    public void keyboard() {
        RuntimeEnvironment.setQualifiers("w360dp-h360dp-port-xhdpi");
        RuntimeEnvironment.setFontScale(1.3f);
        allScreens("tags_keyboard_");
    }

    private void allScreens(String prefix) {
        mActivity = Screens.open();
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
        Screens.picture(mActivity, prefix + "settings");
        mActivity.findViewById(R.id.tags).performClick();
        Screens.waitUntil(() -> mActivity.findViewById(R.id.empty) != null
            && mActivity.findViewById(R.id.empty).isShown());
        Screens.picture(mActivity, prefix + "none");

        add("Goa", "Work", LONG);
        add("Goa", LONG);
        UUID deleted = add("Goa", "Gym");
        Await.<UndoToken>result(c -> ExpenseRepository.getInstance().deleteExpenses(
            Collections.singletonList(deleted), c));
        View row = Taps.rowIn(mActivity.findViewById(R.id.content), R.id.list, LONG);
        Taps.rowIn(mActivity.findViewById(R.id.content), R.id.list, "0 expenses"); // Gym
        Screens.picture(mActivity, prefix + "list");

        row.performClick();
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        Screens.picture(mActivity, prefix + "editor");
        this.<EditText>view(R.id.name).setText("Goa, Work");
        view(R.id.save).performClick();
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        Screens.picture(mActivity, prefix + "error");
        this.<EditText>view(R.id.name).setText("goa");
        view(R.id.save).performClick();
        Screens.waitUntil(() -> Taps.hasDialog(sheet()));
        Screens.picture(mActivity, prefix + "merge");
        assertTitleIsWhole();
        Taps.dialogOf(sheet()).dismiss();
        Screens.waitUntil(() -> !Taps.hasDialog(sheet()));
        view(R.id.delete).performClick();
        Screens.waitUntil(() -> Taps.hasDialog(sheet()));
        Screens.picture(mActivity, prefix + "delete");
        assertTitleIsWhole();
    }

    /** The name in it must be readable, also in a large font. */
    private void assertTitleIsWhole() {
        Layout title = Taps.dialogOf(sheet()).requireDialog()
            .<TextView>findViewById(androidx.appcompat.R.id.alertTitle).getLayout();
        assertEquals(0, title.getEllipsisCount(title.getLineCount() - 1));
    }

    private Fragment sheet() {
        return Screens.screen(mActivity);
    }

    private <T extends View> T view(int id) {
        return sheet().requireView().findViewById(id);
    }
}
