package androidsamples.java.ManageExpenses.ui.common;

import android.view.View;

import androidx.fragment.app.DialogFragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDateTime;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * Draws every screen in several themes and sizes, to app/build/screens. Fails only if a screen
 * cannot be shown at all; whether it looks right must be judged by looking at the pictures.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenPicturesTest {
    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void addExpenses() {
        Screens.addGroup("Jan 2026");
        Screens.addGroup("A group with a very long name that does not fit on one line of the list");
        Screens.addGroup("Feb 2026");
        mTrip = Screens.addGroup("Goa trip");
        LocalDateTime day = LocalDateTime.of(2026, 2, 14, 12, 30);
        Screens.addExpense(mTrip, "Lunch at the beach", day, 125_000);
        Screens.addExpense(mTrip, "Taxi", day.minusDays(1), 34_050);
        Screens.addExpense(mTrip, "Hotel with breakfast, two nights, sea view and late checkout",
            day.minusDays(1), 1_249_999);
        Screens.addExpense(mTrip, "Flat", day.minusDays(2), 99_999_999_999L);
        Screens.addExpense(mTrip, "", day.minusDays(3), -500);
    }

    @Test
    public void navy() {
        for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
            ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
            Screens.use(ColourTheme.NAVY, mode);
            allScreens("navy_" + mode.key + "_");
            Screens.close();
        }
    }

    @Test
    public void gruvboxLight() {
        Screens.use(ColourTheme.GRUVBOX, ThemePrefs.Mode.LIGHT);
        allScreens("gruvbox_light_");
    }

    @Test
    public void draculaDark() {
        Screens.use(ColourTheme.DRACULA, ThemePrefs.Mode.DARK);
        allScreens("dracula_dark_");
    }

    @Test
    public void landscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        allScreens("landscape_");
    }

    @Test
    public void largeFont() {
        RuntimeEnvironment.setFontScale(2);
        allScreens("large_font_");
    }

    @Test
    public void largeFontInLandscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        RuntimeEnvironment.setFontScale(2);
        allScreens("large_font_landscape_");
    }

    @Test
    public void emptyScreensAndMessage() {
        ExpenseRepository.getInstance().deleteAll(undo -> {});
        open();
        Screens.waitUntil(() -> mActivity.findViewById(R.id.empty).isShown());
        Screens.picture(mActivity, "empty_groups");
        Ui.showMessage(mActivity, "3 expenses deleted.", android.R.string.cancel, () -> {});
        Screens.picture(mActivity, "message");
    }

    private void open() {
        mActivity = Screens.open();
    }

    private void allScreens(String prefix) {
        open();
        waitForRows(5); // with the header
        Screens.picture(mActivity, prefix + "groups");
        mActivity.findViewById(R.id.new_group).performClick();
        Screens.picture(mActivity, prefix + "new_group");
        close();

        Ui.navigate(Screens.screen(mActivity),
            GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
        waitForRows(5);
        Screens.picture(mActivity, prefix + "expenses");
        mActivity.findViewById(R.id.add).performClick();
        Screens.picture(mActivity, prefix + "new_expense");
        close();

        Ui.openTab(Screens.screen(mActivity), R.id.nav_compare, null);
        Screens.picture(mActivity, prefix + "compare");
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
        Screens.waitUntil(() -> mActivity.findViewById(R.id.delete_all).isEnabled());
        Screens.picture(mActivity, prefix + "settings");
        mActivity.findViewById(R.id.mode).performClick();
        Screens.picture(mActivity, prefix + "mode");
        closeChild();
        mActivity.findViewById(R.id.colour_theme).performClick();
        Screens.picture(mActivity, prefix + "colour_theme");
        closeChild();
        mActivity.findViewById(R.id.delete_all).performClick();
        Screens.picture(mActivity, prefix + "delete_all");
    }

    private void waitForRows(int count) {
        Screens.waitUntil(() -> {
            View list = Screens.screen(mActivity).requireView().findViewById(R.id.list);
            return list != null && ((RecyclerView) list).getChildCount() > 0
                && ((RecyclerView) list).getAdapter().getItemCount() == count;
        });
    }

    private void close() {
        Screens.navigation(mActivity).popBackStack();
        Screens.settle();
    }

    private void closeChild() {
        ((DialogFragment) Screens.screen(mActivity)
            .getChildFragmentManager().getFragments().get(0)).dismiss();
        Screens.settle();
    }
}
