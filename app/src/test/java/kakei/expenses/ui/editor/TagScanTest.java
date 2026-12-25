package kakei.expenses.ui.editor;

import android.view.View;
import android.widget.TextView;

import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import kakei.expenses.MainActivity;
import kakei.expenses.NavGraphDirections;
import kakei.expenses.R;
import kakei.expenses.data.repository.ExpenseRepository;
import kakei.expenses.data.repository.SavedSearchResult;
import kakei.expenses.logic.search.SearchFilter;
import kakei.expenses.logic.search.SortOrder;
import kakei.expenses.testing.Await;
import kakei.expenses.testing.ScreenScan;
import kakei.expenses.testing.Screens;
import kakei.expenses.testing.TagSheet;
import kakei.expenses.testing.TagsData;
import kakei.expenses.testing.Taps;
import kakei.expenses.ui.common.Ui;
import kakei.expenses.ui.expenses.ExpenseSelection;
import kakei.expenses.ui.expenses.TagsSheet;
import kakei.expenses.ui.groups.GroupsFragmentDirections;
import kakei.expenses.ui.search.SavedSearchesScreenTest;
import kakei.expenses.ui.theme.ColourTheme;
import kakei.expenses.ui.theme.ThemePrefs;

/**
 * Measures the screens for tags and saved searches with {@link ScreenScan}, in all themes. {@link
 * TagFilterScreenTest} and {@link SavedSearchesScreenTest} scan more states of theirs, in fewer themes.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TagScanTest {
    private static final LocalDateTime DAY = LocalDate.of(2026, 3, 5).atTime(12, 0);

    @Rule public final Screens screens = new Screens();

    private final ScreenScan mScan = new ScreenScan();
    private TagsData mData;
    private UUID mTrip;
    private UUID mTaxi;
    private MainActivity mActivity;

    @Before
    public void addExpenses() {
        mData = new TagsData();
        mTrip = Screens.addGroup("Goa trip");
        mTaxi = mData.expense(mTrip, "Taxi", DAY, "Goa", "Work");
        mData.expense(mTrip, "Hotel", DAY.minusDays(1), "Goa", "Holiday");
        mData.expense(mTrip, "Tea", DAY.minusDays(2));
        mData.add("Fun");
        save("Trip", SearchFilter.ALL.withTags(List.of(mData.tag("Goa").id), false));
        save("Gone", SearchFilter.ALL.withTags(List.of(UUID.randomUUID()), false)); // has a sign
    }

    private static void save(String name, SearchFilter filter) {
        Await.<SavedSearchResult>result(done -> ExpenseRepository.getInstance()
            .addSavedSearch(name, filter, SortOrder.NEWEST_FIRST, false, done));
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

    private void lightAndDark(ColourTheme theme) {
        for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
            ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
            Screens.use(theme, mode);
            mScan.setTheme(theme + " " + mode);
            settings();
            entering();
            searching();
            Screens.close();
        }
        mScan.assertNoProblems();
    }

    /** The filter and the saved searches are scanned like this in their own tests. */
    @Test
    public void largeFont_andLandscape() {
        for (String size : new String[] {Screens.PHONE, Screens.LANDSCAPE}) {
            RuntimeEnvironment.setQualifiers(size);
            RuntimeEnvironment.setFontScale(2);
            mScan.setTheme("font 2 " + size);
            settings();
            entering();
            Screens.close();
        }
        mScan.assertNoProblems();
    }

    /** The list of tags, the editor of one, and its questions. */
    private void settings() {
        mActivity = Screens.open();
        Ui.navigate(screen(), NavGraphDirections.openSettings());
        Screens.settle();
        mActivity.findViewById(R.id.tags).performClick();
        View row = row("Work");
        scan("tags");
        row.performClick();
        waitUntilReady();
        scan("tag editor");
        type(R.id.name, "Goa, Work");
        view(R.id.save).performClick();
        waitUntilReady();
        scan("tag editor, error");
        type(R.id.name, "goa");
        view(R.id.save).performClick();
        Screens.waitUntil(() -> Taps.hasDialog(screen()));
        scan("merge question");
        closeDialog();
        view(R.id.delete).performClick();
        Screens.waitUntil(() -> Taps.hasDialog(screen()));
        scan("delete question of a tag");
        Screens.close();
    }

    /** The tags in the list of a group, in the editor of an expense and of selected expenses. */
    private void entering() {
        mActivity = Screens.open();
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
        row("Taxi");
        scan("tags in a list");
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(mTaxi));
        waitUntilReady();
        Screens.waitUntil(() -> view(R.id.tags_add).isShown());
        scan("tags of an expense");
        view(R.id.tags_add).performClick();
        Screens.waitUntil(() -> !TagSheet.suggested(screen().requireView()).isEmpty());
        scan("field for tags");
        TagSheet.type(screen().requireView(), "a tag that is longer than thirty characters");
        scan("field for tags, error");
        Screens.navigation(mActivity).popBackStack();
        Screens.settle();

        row("Taxi").performLongClick();
        row("Hotel").performClick();
        Screens.settle();
        TagsSheet.show(screen(), "selection_tags");
        View sheet = Taps.dialogOf(screen()).requireView();
        Screens.waitUntil(() -> sheet.findViewById(R.id.tags_layout).isEnabled()
            && Taps.find(sheet, "Work") != null);
        TagSheet.type(sheet, "Trip,");
        ((View) Taps.find(sheet, "Goa").getParent().getParent()).performClick();
        sheet.jumpDrawablesToCurrentState(); // the boxes after their animation
        scan("tags of several expenses");
        closeDialog();
        new ViewModelProvider(screen()).get(ExpenseSelection.State.class).set(Set.of());
        Screens.settle();
    }

    private void searching() {
        Ui.openTab(screen(), R.id.nav_search, null);
        Screens.waitUntil(() -> isShown(R.id.filter_tag));
        Taps.rowIn(Taps.openSavedSearches(mActivity), R.id.searches, "Gone");
        scan("sheet of saved searches");
        closeDialog();
        type(R.id.text, "goa");
        Screens.waitUntil(() -> isShown(R.id.save_search));
        row("Taxi");
        scan("expenses found by a tag");
        view(R.id.save_search).performClick();
        scan("sheet for a saved search");
        closeDialog();
        Taps.filter(mActivity, R.id.filter_tag);
        Taps.pick(screen(), "Goa");
        Taps.pick(screen(), "Work");
        scan("filter by tag");
        closeDialog();
        Taps.editSavedSearches(mActivity);
        row("Gone");
        scan("list of saved searches");
        Taps.inMenu(row("Gone").findViewById(R.id.more), "Rename");
        scan("new name for a saved search");
        closeDialog();
        Taps.inMenu(row("Gone").findViewById(R.id.more), "Delete");
        scan("delete question of a saved search");
        closeDialog();
    }

    // Helpers

    private void scan(String name) {
        mScan.scan(mActivity, name);
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View view(int id) {
        return screen().requireView().findViewById(id);
    }

    private boolean isShown(int id) {
        return screen().getView() != null && view(id) != null && view(id).isShown();
    }

    private void type(int id, String text) {
        ((TextView) view(id)).setText(text);
        Screens.settle();
    }

    private void closeDialog() {
        Taps.dialogOf(screen()).dismiss();
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
    }

    private void waitUntilReady() {
        Screens.waitUntil(() -> screen() instanceof DialogFragment && screen().getView() != null
            && view(R.id.save).isEnabled());
        Screens.settle();
    }

    /** Scrolls to it: with a large font on a low screen few rows are there at a time. */
    private View row(String text) {
        View[] found = new View[1];
        int[] position = new int[1];
        Screens.waitUntil(() -> {
            RecyclerView rows = screen().getView() == null ? null
                : screen().requireView().findViewById(R.id.list);
            if (rows == null || rows.getAdapter() == null) return false;
            for (int i = 0; i < rows.getChildCount(); i++) {
                if (Taps.find(rows.getChildAt(i), text) != null) found[0] = rows.getChildAt(i);
            }
            int count = rows.getAdapter().getItemCount();
            if (found[0] == null && count > 0) rows.scrollToPosition(position[0]++ % count);
            return found[0] != null;
        });
        return found[0];
    }
}
