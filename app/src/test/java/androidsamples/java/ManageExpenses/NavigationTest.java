package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.DialogInterface;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavDestination;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.navigation.NavigationBarView;
import com.google.android.material.navigationrail.NavigationRailView;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.UUID;

import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The frame of the app: tabs, toolbar, settings, system bars and keyboard. */
@RunWith(AndroidJUnit4.class)
public class NavigationTest {
    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void openApp() {
        mTrip = Screens.addGroup("Goa trip");
        mActivity = Screens.open();
    }

    @Test
    public void tabs_keepTheirScreens() {
        openTrip();
        tapTab(R.id.nav_compare);
        assertAt(R.id.compare);
        assertEquals("Compare", title());
        tapTab(R.id.nav_insights);
        assertAt(R.id.insights);
        assertEquals("Insights", title());
        tapTab(R.id.nav_search);
        assertAt(R.id.search);
        tapTab(R.id.nav_groups);
        assertAt(R.id.expenses);
        assertEquals("Goa trip", title());
    }

    @Test
    public void tabs_haveTheirOrder_alsoAtTheSide() {
        assertOrder();
        Screens.close();
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        mActivity = Screens.open();
        assertOrder();
    }

    private void assertOrder() {
        int[] order = {R.id.nav_groups, R.id.nav_insights, R.id.nav_compare, R.id.nav_search};
        assertEquals(order.length, tabs().getMenu().size());
        for (int i = 0; i < order.length; i++) {
            assertEquals(order[i], tabs().getMenu().getItem(i).getItemId());
        }
    }

    @Test
    public void tappingTheOpenTab_leadsToItsFirstScreen() {
        openTrip();
        tapTab(R.id.nav_groups);
        assertAt(R.id.groups);
        tapTab(R.id.nav_groups);
        assertAt(R.id.groups);
    }

    @Test
    public void back_leadsFromAnyTabToTheGroups() {
        tapTab(R.id.nav_compare);
        tapTab(R.id.nav_search);
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.settle();
        assertAt(R.id.groups);
        assertEquals(R.id.nav_groups, tabs().getSelectedItemId());
        tapTab(R.id.nav_insights);
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.settle();
        assertAt(R.id.groups);
    }

    @Test
    public void rotation_keepsAllTabs() {
        openTrip();
        tapTab(R.id.nav_compare);
        mActivity = Screens.recreate();
        assertAt(R.id.compare);
        assertEquals(R.id.nav_compare, tabs().getSelectedItemId());
        tapTab(R.id.nav_groups);
        assertAt(R.id.expenses);
    }

    @Test
    public void openTab_withArguments_startsItAfresh() {
        tapTab(R.id.nav_search);
        tapTab(R.id.nav_compare);
        Bundle args = new Bundle();
        args.putString("category", "Food");
        Ui.openTab(Screens.screen(mActivity), R.id.nav_search, args);
        assertAt(R.id.search);
        assertEquals("Food", Screens.screen(mActivity).requireArguments().getString("category"));
        assertEquals(R.id.nav_search, tabs().getSelectedItemId());
        tapTab(R.id.nav_compare);
        assertAt(R.id.compare);
        tapTab(R.id.nav_search);
        assertEquals("Food", Screens.screen(mActivity).requireArguments().getString("category"));
    }

    @Test
    public void openTab_withoutArguments_keepsIt() {
        openTrip();
        tapTab(R.id.nav_compare);
        Ui.openTab(Screens.screen(mActivity), R.id.nav_groups, null);
        assertAt(R.id.expenses);
    }

    @Test
    public void settings_openFromEveryTab_andHideTheTabs() {
        for (int tab : new int[] {R.id.nav_groups, R.id.nav_compare,
            R.id.nav_insights, R.id.nav_search}) {
            tapTab(tab);
            int screen = current().getId();
            openSettings();
            assertAt(R.id.settings_screen);
            assertEquals(View.GONE, tabs().getVisibility());
            mActivity.onSupportNavigateUp();
            Screens.settle();
            assertAt(screen);
            assertEquals(View.VISIBLE, tabs().getVisibility());
        }
    }

    @Test
    public void settings_areOnlyOnTheFirstScreens() {
        assertTrue(toolbar().getMenu().findItem(R.id.settings).isVisible());
        openTrip();
        assertFalse(toolbar().getMenu().findItem(R.id.settings).isVisible());
    }

    @Test
    public void settingsTappedTwice_openOnce() {
        toolbar().getMenu().performIdentifierAction(R.id.settings, 0);
        toolbar().getMenu().performIdentifierAction(R.id.settings, 0);
        Screens.settle();
        mActivity.onSupportNavigateUp();
        Screens.settle();
        assertAt(R.id.groups);
    }

    @Test
    public void expenseEditor_opensFromEveryTab_once() {
        tapTab(R.id.nav_search);
        Fragment search = Screens.screen(mActivity);
        Ui.navigate(search, NavGraphDirections.editExpense(mTrip));
        Ui.navigate(search, NavGraphDirections.editExpense(mTrip));
        Ui.navigate(search, NavGraphDirections.openSettings());
        Screens.settle();
        assertAt(R.id.expense_editor);
        Screens.navigation(mActivity).popBackStack();
        assertAt(R.id.search);
    }

    @Test
    public void rotationWithTheEditorOpen_keepsTitleAndTabs() {
        openTrip();
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.editExpense(mTrip));
        mActivity = Screens.recreate();
        assertAt(R.id.expense_editor);
        assertEquals("Goa trip", title());
        assertEquals(View.VISIBLE, tabs().getVisibility());
        assertEquals(R.id.nav_groups, tabs().getSelectedItemId());
    }

    @Test
    public void keyboard_hidesTheBar_andPushesTheScreenUp() {
        float dp = mActivity.getResources().getDisplayMetrics().density;
        View root = (View) toolbar().getParent();
        assertEquals(0, root.getPaddingBottom());
        assertTrue(tabs().getPaddingBottom() > 0);
        Screens.showBars(mActivity, 300);
        assertEquals(View.GONE, tabs().getVisibility());
        assertEquals(Math.round(300 * dp), root.getPaddingBottom());
        Screens.showBars(mActivity, 0);
        assertEquals(View.VISIBLE, tabs().getVisibility());
        assertEquals(0, root.getPaddingBottom());
    }

    @Test
    public void wideWindow_hasTheTabsAtTheSide() {
        assertTrue(tabs() instanceof BottomNavigationView);
        tapTab(R.id.nav_compare);
        Screens.close();
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        mActivity = Screens.open();
        assertTrue(tabs() instanceof NavigationRailView);
        tapTab(R.id.nav_search);
        assertAt(R.id.search);
    }

    @Test
    public void message_staysWhenTheScreenChanges() {
        Ui.showMessage(mActivity, "Deleted");
        Screens.settle();
        tapTab(R.id.nav_compare);
        TextView text = mActivity.findViewById(com.google.android.material.R.id.snackbar_text);
        assertEquals("Deleted", text.getText().toString());
    }

    @Test
    public void colourTheme_appliesAtOnce() {
        openSettings();
        mActivity.findViewById(R.id.colour_theme).performClick();
        mActivity.findViewById(R.id.colour_theme).performClick();
        assertEquals(1, childDialogs());
        View sheet = childDialog().requireView();
        TextView nord = (TextView) findText(sheet, "Nord");
        ((View) nord.getParent().getParent()).performClick();
        mActivity = Screens.current();
        assertAt(R.id.settings_screen);
        assertEquals(0xFFECEFF4, MaterialColors.getColor(
            mActivity, com.google.android.material.R.attr.colorSurface, 0));
        assertEquals(0, childDialogs());
    }

    @Test
    public void mode_isStoredAndShown() {
        openSettings();
        mActivity.findViewById(R.id.mode).performClick();
        AlertDialog dialog = (AlertDialog) childDialog().requireDialog();
        dialog.getListView().performItemClick(
            dialog.getListView().getChildAt(2), 2, 2);
        mActivity = Screens.current();
        assertAt(R.id.settings_screen);
        assertFalse(mActivity.getResources().getBoolean(R.bool.light_bars));
        assertEquals(ThemePrefs.Mode.DARK, ThemePrefs.mode(mActivity));
    }

    @Test
    public void deleteAll_asksFirst() {
        openSettings();
        View row = mActivity.findViewById(R.id.delete_all);
        Screens.waitUntil(row::isEnabled);
        row.performClick();
        AlertDialog dialog = (AlertDialog) childDialog().requireDialog();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Screens.waitUntil(() -> !row.isEnabled());
        assertFalse(mActivity.findViewById(R.id.export_csv).isEnabled());
        assertTrue(mActivity.findViewById(R.id.import_csv).isEnabled());
    }

    // Helpers

    private void openTrip() {
        Taps.rowIn(mActivity.getWindow().getDecorView(), R.id.list, "Goa trip").performClick();
        assertAt(R.id.expenses);
    }

    private void openSettings() {
        toolbar().getMenu().performIdentifierAction(R.id.settings, 0);
        Screens.settle();
    }

    private void tapTab(int tab) {
        tabs().findViewById(tab).performClick();
        Screens.settle();
    }

    private void assertAt(int screen) {
        Screens.settle();
        assertEquals(mActivity.getResources().getResourceEntryName(screen),
            mActivity.getResources().getResourceEntryName(current().getId()));
    }

    private NavDestination current() {
        return Screens.navigation(mActivity).getCurrentDestination();
    }

    private NavigationBarView tabs() {
        return mActivity.findViewById(R.id.tabs);
    }

    private Toolbar toolbar() {
        return mActivity.findViewById(R.id.toolbar);
    }

    private String title() {
        return toolbar().getTitle().toString();
    }

    private int childDialogs() {
        return Screens.screen(mActivity).getChildFragmentManager().getFragments().size();
    }

    private DialogFragment childDialog() {
        Screens.settle();
        return (DialogFragment) Screens.screen(mActivity)
            .getChildFragmentManager().getFragments().get(0);
    }

    private static View findText(View root, String text) {
        ArrayList<View> found = new ArrayList<>();
        root.findViewsWithText(found, text, View.FIND_VIEWS_WITH_TEXT);
        return found.get(0);
    }
}
