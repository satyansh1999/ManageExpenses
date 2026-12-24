package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;

import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collections;
import java.util.UUID;

/**
 * Opens the screens for groups, expenses, comparison, search and settings, and measures them with
 * {@link ScreenScan}. Those of the lock, the backup, recurring expenses, notes and photos are in
 * {@link SecondScreenScanTest}.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenScanTest {
    @Rule public final Screens screens = new Screens();

    private final ScreenScan mScan = new ScreenScan();
    private MainActivity mActivity;

    @Before
    public void fillApp() {
        ExpenseRepository repository = ExpenseRepository.getInstance();
        for (int month = 1; month <= 3; month++) {
            YearMonth ym = YearMonth.of(2025, month);
            UUID group = Await.<GroupResult>result(d -> repository.addMonthGroup(ym, d)).group.id;
            for (int i = 0; i < 6; i++) {
                Category category = i == 5 ? null : BuiltInLabels.CATEGORIES.get(i * 2);
                Expense expense = new Expense(UUID.randomUUID(), group, "Expense " + i,
                    LocalDate.of(2025, month, i + 1).atTime(12, 0), 1_000L * (i + month),
                    category == null ? null : category.id,
                    i == 4 ? null : BuiltInLabels.TYPES.get(i % 3).id);
                Await.<Boolean>result(d -> repository.addExpense(expense, d));
            }
        }
        UUID old = Screens.addGroup("Old");
        Await.<UndoToken>result(d -> repository.deleteGroup(old, d));
    }

    @Test
    public void navy() throws Exception {
        lightAndDark(ColourTheme.NAVY);
    }

    @Test
    public void indigo() throws Exception {
        lightAndDark(ColourTheme.INDIGO);
    }

    @Test
    public void nord() throws Exception {
        lightAndDark(ColourTheme.NORD);
    }

    @Test
    public void solarized() throws Exception {
        lightAndDark(ColourTheme.SOLARIZED);
    }

    @Test
    public void gruvbox() throws Exception {
        lightAndDark(ColourTheme.GRUVBOX);
    }

    @Test
    public void catppuccin() throws Exception {
        lightAndDark(ColourTheme.CATPPUCCIN);
    }

    @Test
    public void rosePine() throws Exception {
        lightAndDark(ColourTheme.ROSE_PINE);
    }

    @Test
    public void dracula() throws Exception {
        lightAndDark(ColourTheme.DRACULA);
    }

    /** Wallpaper is left out: its colours are the phone's. */
    private void lightAndDark(ColourTheme theme) throws Exception {
        for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
            ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
            Screens.use(theme, mode);
            mScan.setTheme(theme + " " + mode);
            allScreens();
        }
        mScan.assertNoProblems();
    }

    @Test
    public void overflowButton_isWideEnough() {
        mActivity = Screens.open();
        row("Mar 2025").performClick();
        waitForRow("Expense 1");
        row("Expense 1").performLongClick();
        Screens.settle();
        View button = overflowIn(mActivity.findViewById(androidx.appcompat.R.id.action_mode_bar));
        float dp = button.getResources().getDisplayMetrics().density;
        assertEquals(48, button.getWidth() / dp, 0.5);
    }

    private static View overflowIn(View view) {
        if (view.getClass().getSimpleName().equals("OverflowMenuButton")) return view;
        if (!(view instanceof ViewGroup)) return null;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            View found = overflowIn(((ViewGroup) view).getChildAt(i));
            if (found != null) return found;
        }
        return null;
    }

    @Test
    public void largeFont_andLandscape() throws Exception {
        for (String size : new String[] {Screens.PHONE, Screens.LANDSCAPE}) {
            RuntimeEnvironment.setQualifiers(size);
            RuntimeEnvironment.setFontScale(2);
            mScan.setTheme("font 2 " + size);
            allScreens();
        }
        mScan.assertNoProblems();
    }

    /** All kinds of charts, scrolled to each card. */
    private void insights() throws Exception {
        new InsightsChoice().with(choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = new InsightsChoice.Days(
                LocalDate.of(2024, 12, 1), LocalDate.of(2025, 3, 31));
            choice.categories = java.util.Arrays.asList(BuiltInLabels.CATEGORIES.get(0).id,
                BuiltInLabels.CATEGORIES.get(2).id, SearchFilter.NOT_SET);
            choice.weekSpan = InsightsChoice.WeekSpan.ALL;
        }).save(mActivity);
        Ui.openTab(screen(), R.id.nav_insights, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts) != null
            && mActivity.findViewById(R.id.charts).isShown());
        androidx.core.widget.NestedScrollView content = mActivity.findViewById(R.id.charts);
        scan("insights, months");
        for (int card : new int[] {R.id.categories, R.id.types, R.id.calendar, R.id.weekdays}) {
            content.scrollTo(0, mActivity.findViewById(card).getTop());
            Screens.settle();
            scan("insights, " + mActivity.getResources().getResourceEntryName(card));
        }
        content.scrollTo(0, mActivity.findViewById(R.id.types).getTop());
        mActivity.findViewById(R.id.types).findViewById(R.id.second_way).performClick();
        mActivity.findViewById(R.id.categories).findViewById(R.id.second_way).performClick();
        Screens.waitUntil(() -> InsightsChoice.load(mActivity).combined);
        scan("insights, shares");
        content.scrollTo(0, mActivity.findViewById(R.id.categories).getTop());
        scan("insights, combined");
    }

    private void allScreens() throws Exception {
        mActivity = Screens.open();
        waitForRow("Jan 2025");
        scan("groups");
        mActivity.findViewById(R.id.new_group).performClick();
        waitUntilReady();
        scan("month group");
        view(R.id.kind_custom).performClick();
        view(R.id.save).performClick();
        waitUntilReady();
        scan("custom group");
        back();

        row("Mar 2025").performClick();
        waitForRow("Expense 1");
        scan("expenses");
        mActivity.findViewById(R.id.add).performClick();
        waitUntilReady();
        view(R.id.save).performClick();
        scan("expense, errors");
        view(R.id.amount).requestFocus();
        ((TextView) view(R.id.amount)).setText("1+2");
        scan("expense, sum");
        view(R.id.category).performClick();
        Taps.rowIn(Taps.dialogOf(screen()).requireView(), R.id.choices, "Food");
        scan("category picker");
        back();
        row("Expense 1").performClick();
        waitUntilReady();
        scan("existing expense");
        view(R.id.delete).performClick();
        scan("delete question");
        back();
        row("Expense 1").performLongClick();
        scan("selection");
        new ViewModelProvider(screen()).get(ExpenseSelection.State.class)
            .set(Collections.emptySet());
        Ui.showMessage(mActivity, "Deleted", 10_000, R.string.undo, () -> {}, null);
        scan("message");
        Ui.dismissMessage(mActivity);
        Screens.settle();

        for (CompareChoice.View kind : CompareChoice.View.values()) {
            CompareChoice.setView(mActivity, kind);
        }
        Ui.openTab(screen(), R.id.nav_compare, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.view_types).isShown());
        for (CompareChoice.View kind : CompareChoice.View.values()) {
            mActivity.findViewById(kind.chip).performClick();
            Screens.settle();
            scan("compare " + kind);
        }

        insights();

        Ui.openTab(screen(), R.id.nav_search, null);
        Screens.settle();
        scan("search, empty");
        ((TextView) mActivity.findViewById(R.id.text)).setText("e");
        new ViewModelProvider(screen()).get(SearchViewModel.class).setFilter(
            SearchFilter.ALL.withText("e").withAmounts(1L, 5_000L));
        waitForRow("Expense 1");
        scan("search, results");
        mActivity.findViewById(R.id.filter_amount).performClick();
        scan("filter by amount");
        ((DialogFragment) Taps.dialogOf(screen())).dismiss();
        Screens.settle();

        Ui.navigate(screen(), NavGraphDirections.openSettings());
        Screens.settle();
        File file = new File(ApplicationProvider.getApplicationContext().getCacheDir(), "in.csv");
        Files.write(file.toPath(), "Group,Date,Amount,Description\nFood,someday,1,Tea\n"
            .getBytes(StandardCharsets.UTF_8));
        new ViewModelProvider(mActivity).get(TransferViewModel.class).importCsv(Uri.fromFile(file));
        Screens.waitUntil(() -> mActivity.findViewById(R.id.unreadable_rows).isShown());
        Taps.message(mActivity);
        Ui.dismissMessage(mActivity);
        Screens.settle();
        scan("settings");
        mActivity.findViewById(R.id.colour_theme).performClick();
        scan("colour themes");
        ((DialogFragment) Taps.dialogOf(screen())).dismiss();
        Screens.settle();
        mActivity.findViewById(R.id.mode).performClick();
        scan("mode");
        ((DialogFragment) Taps.dialogOf(screen())).dismiss();
        Screens.settle();
        mActivity.findViewById(R.id.unreadable_rows).performClick();
        waitForRow("Line 2");
        scan("unreadable rows");
        row("Line 2").findViewById(R.id.keep).performClick();
        waitUntilReady();
        view(R.id.save).performClick();
        scan("import row");
        back();
        back();
        mActivity.findViewById(R.id.trash).performClick();
        waitForRow("Old");
        scan("trash");
        back();
        mActivity.findViewById(R.id.categories).performClick();
        waitForRow("Food");
        scan("categories");
        row("Food").performClick();
        waitUntilReady();
        scan("category editor");
        back();
        Screens.close();
    }

    // Helpers

    private void scan(String name) {
        mScan.scan(mActivity, name);
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View list() {
        return screen().requireView();
    }

    private View view(int id) {
        return screen().requireView().findViewById(id);
    }

    private void waitForRow(String text) {
        row(text);
    }

    /** Scrolls to it: with a large font on a low screen few rows are there at a time. */
    private View row(String text) {
        View[] found = new View[1];
        int[] position = new int[1];
        Screens.waitUntil(() -> {
            RecyclerView rows = list().findViewById(R.id.list);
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

    private void waitUntilReady() {
        Screens.waitUntil(() -> screen() instanceof DialogFragment && view(R.id.save).isEnabled());
    }

    private void back() {
        Screens.navigation(mActivity).popBackStack();
        Screens.settle();
    }
}
