package androidsamples.java.ManageExpenses.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.net.Uri;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.appcompat.view.menu.MenuItemImpl;
import androidx.appcompat.widget.ActionBarContextView;
import androidx.appcompat.widget.ActionMenuView;
import androidx.appcompat.widget.Toolbar;
import androidx.core.widget.NestedScrollView;
import androidx.exifinterface.media.ExifInterface;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.data.repository.RowsRequest;
import androidsamples.java.ManageExpenses.data.repository.RowsResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.insights.CompareChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.PhotoTests;
import androidsamples.java.ManageExpenses.testing.RowsScreen;
import androidsamples.java.ManageExpenses.testing.ScreenScan;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.SplitScreen;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.backup.TransferViewModel;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.editor.TagScanTest;
import androidsamples.java.ManageExpenses.ui.expenses.ExpenseSelection;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.photos.PhotoSources;
import androidsamples.java.ManageExpenses.ui.rows.RowsScanTest;
import androidsamples.java.ManageExpenses.ui.rows.SplitScanTest;
import androidsamples.java.ManageExpenses.ui.search.SearchViewModel;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * Opens the screens for groups, expenses, comparison, search and settings, and measures them with
 * {@link ScreenScan}. Those of the lock, the backup, recurring expenses, notes and photos are in
 * {@link SecondScreenScanTest}; the screen for several expenses is in {@link RowsScanTest} and, for
 * the parts of one, in {@link SplitScanTest}. Here are the lists that open above it, and the parts
 * in the list and the editor. Tags and saved searches are in {@link TagScanTest}.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenScanTest {
    @Rule public final Screens screens = new Screens();

    private final ScreenScan mScan = new ScreenScan();
    private MainActivity mActivity;
    private UUID mParty;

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
        addForAllSections(repository);
        addSplit(repository);
        UUID old = Screens.addGroup("Old");
        Await.<UndoToken>result(d -> repository.deleteGroup(old, d));
    }

    /** A bill of 54 dollars in two parts, of which the first one has two photos. */
    private void addSplit(ExpenseRepository repository) {
        mParty = Screens.addGroup("Party");
        LocalDateTime day = LocalDate.of(2025, 2, 21).atTime(12, 0);
        Expense cake = new Expense(UUID.randomUUID(), mParty, "Cake", day, 5_400,
            BuiltInLabels.CATEGORIES.get(0).id, BuiltInLabels.TYPES.get(0).id)
            .withCurrency("USD", "84.5", "INR");
        List<UUID> photos = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            Uri picture;
            try {
                picture = Uri.fromFile(PhotoTests.picture(ApplicationProvider.getApplicationContext(),
                    "cake" + i + ".jpg", 300, 450, ExifInterface.ORIENTATION_NORMAL));
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            photos.add(Await.result(d -> repository.photos().add(picture, d)));
        }
        Await.<Boolean>result(d -> repository.addExpense(cake, photos, d));
        StoredExpense original = Await.result(d -> repository.loadStored(cake.id, d));
        Expense first = new Expense(cake.id, mParty, "Cake", day, 3_000, cake.categoryId, cake.typeId)
            .withCurrency("USD", null, null);
        Expense second = new Expense(UUID.randomUUID(), mParty, "Candles", day.minusHours(1), 2_400)
            .withCurrency("USD", null, null);
        RowsResult result = Await.result(d -> repository.saveRows(new RowsRequest(mParty,
            Arrays.asList(new RowsRequest.Row(first, photos, false, false),
                new RowsRequest.Row(second, Collections.emptyList(), false, false)),
            null, true, original), d));
        assertEquals(RowsResult.Status.SAVED, result.status);
    }

    /** So that every section of Insights has numbers, also those about the last months. */
    private static void addForAllSections(ExpenseRepository repository) {
        NoWork.start(ApplicationProvider.getApplicationContext()); // a new rule schedules some
        UUID home = Screens.addGroup("Home");
        LocalDate thisMonth = LocalDate.now().withDayOfMonth(1);
        LocalDate[] days = {LocalDate.of(2023, 12, 5), LocalDate.of(2024, 1, 5), // a year before
            LocalDate.of(2024, 3, 5), thisMonth.minusMonths(3), thisMonth.minusMonths(2),
            thisMonth.minusMonths(1), thisMonth};
        for (int i = 0; i < days.length; i++) {
            Expense expense = new Expense(UUID.randomUUID(), home, "Shopping", days[i].atTime(12, 0),
                20_000L + 3_000 * i, BuiltInLabels.CATEGORIES.get(i % 3).id, null);
            Await.<Boolean>result(d -> repository.addExpense(expense, d));
        }
        for (String currency : new String[] {"USD", "EUR"}) { // the second is below zero
            Expense foreign = new Expense(UUID.randomUUID(), home, "Shopping",
                LocalDate.of(2025, 2, 20).atTime(12, 0), currency.equals("USD") ? 4_000 : -100)
                .withCurrency(currency, "84.5", "INR");
            Await.<Boolean>result(d -> repository.addExpense(foreign, d));
        }
        RecurringRule rent = RecurringRule.create("Rent", 90_000, BuiltInLabels.CATEGORIES.get(3).id,
            null, null, home, RecurringRule.Unit.MONTH, 1, LocalDate.of(2025, 1, 28), null);
        Await.<RecurringResult>result(d -> repository.addRule(rent, d));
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

    /** All sections with numbers in them, from the top to the end of each. */
    private void insights() {
        InsightsLayout all = InsightsLayout.DEFAULT;
        for (InsightsSection section : InsightsSection.values()) all = all.show(section);
        all.save(mActivity);
        new InsightsChoice().with(choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = new InsightsChoice.Days(
                LocalDate.of(2024, 12, 1), LocalDate.of(2025, 3, 31));
            choice.categories = Arrays.asList(BuiltInLabels.CATEGORIES.get(0).id,
                BuiltInLabels.CATEGORIES.get(2).id, SearchFilter.NOT_SET);
            choice.weekSpan = InsightsChoice.WeekSpan.ALL;
            choice.gridSpan = InsightsChoice.WeekSpan.ALL;
        }).save(mActivity);
        Ui.openTab(screen(), R.id.nav_insights, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts) != null
            && mActivity.findViewById(R.id.charts).isShown());
        scan("insights");
        for (InsightsSection section : InsightsSection.values()) {
            if (section == InsightsSection.CATEGORY_WEEKDAYS) tapSquare();
            if (section == InsightsSection.CALENDAR) chooseDay();
            scanSection(section, "insights, " + section.key);
        }
        card(InsightsSection.TYPES).findViewById(R.id.second_way).performClick();
        card(InsightsSection.CATEGORIES).findViewById(R.id.second_way).performClick();
        Screens.waitUntil(() -> InsightsChoice.load(mActivity).combined);
        scanSection(InsightsSection.TYPES, "insights, shares");
        scanSection(InsightsSection.CATEGORIES, "insights, combined");
        customise();
    }

    /** In steps of half a screen, so that every text is once on it as a whole. */
    private void scanSection(InsightsSection section, String name) {
        NestedScrollView content = mActivity.findViewById(R.id.charts);
        View card = card(section);
        assertTrue(name, card.isShown());
        for (int y = 0; y < card.getHeight(); y += content.getHeight() / 2) {
            content.scrollTo(0, card.getTop() + y);
            Screens.settle();
            scan(name);
        }
    }

    private View card(InsightsSection section) {
        return mActivity.findViewById(section.viewId);
    }

    /** One of Categories by weekday, which then says its amount. */
    private void tapSquare() {
        View card = card(InsightsSection.CATEGORY_WEEKDAYS);
        View squares = card.<ViewGroup>findViewById(R.id.cells).getChildAt(1);
        for (int action : new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(0, 0, action, squares.getWidth() / 2f,
                squares.getHeight() / 2f, 0);
            squares.dispatchTouchEvent(event);
            event.recycle();
        }
        Screens.settle();
        assertTrue(card.findViewById(R.id.amount).isShown());
    }

    /** The first of the month, which then has a button for its expenses. */
    private void chooseDay() {
        View card = card(InsightsSection.CALENDAR);
        card.findViewById(R.id.days).getAccessibilityNodeProvider()
            .performAction(1, AccessibilityNodeInfo.ACTION_CLICK, null);
        Screens.settle();
        assertTrue(card.findViewById(R.id.see_expenses).isShown());
    }

    private void customise() {
        InsightsLayout.parse("months,biggest,no_spend").save(mActivity); // the others are hidden
        Toolbar toolbar = mActivity.findViewById(R.id.toolbar);
        toolbar.getMenu().performIdentifierAction(R.id.customise, 0);
        Screens.settle();
        scan("customise");
        RecyclerView rows = (RecyclerView) screen().requireView();
        row(rows, 2).performClick(); // it gets buttons for moving it
        Screens.settle();
        assertTrue(row(rows, 2).findViewById(R.id.move_up).isShown());
        scan("customise, open row");
        for (int i = 0; i < rows.getAdapter().getItemCount(); i++) {
            row(rows, i);
            scan("customise, row " + i);
        }
        toolbar.getMenu().performIdentifierAction(R.id.reset, 0);
        scan("customise, reset");
        ((DialogFragment) Taps.dialogOf(screen())).dismiss();
        back();
    }

    private static View row(RecyclerView rows, int position) {
        rows.scrollToPosition(position);
        Screens.settle();
        return rows.findViewHolderForAdapterPosition(position).itemView;
    }

    /** The parts in the list, the editor and their sheet, and what opens above the split screen. */
    private void parts() {
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mParty, "Party"));
        assertTrue(row("Cake").findViewById(R.id.split_icon).isShown());
        scan("parts in the list");
        row("Cake").performLongClick();
        Screens.settle();
        ActionBarContextView bar = mActivity.findViewById(androidx.appcompat.R.id.action_mode_bar);
        choose(bar, R.id.selection_delete);
        scan("delete question of a selection with a part");
        ((DialogFragment) Taps.dialogOf(screen())).dismiss();
        new ViewModelProvider(screen()).get(ExpenseSelection.State.class)
            .set(Collections.emptySet());
        Screens.settle();
        row("Cake").performClick();
        waitUntilReady();
        Screens.waitUntil(() -> view(R.id.parts).isShown());
        scan("part in the editor");
        view(R.id.parts).performClick();
        Screens.settle();
        Taps.rowIn(Taps.dialogOf(screen()).requireView(), R.id.parts, "Candles");
        scan("parts sheet");
        Taps.dialogOf(screen()).dismiss();
        Screens.settle();
        view(R.id.delete).performClick();
        scan("delete question of a part");
        Taps.dialogOf(screen()).dismiss();
        Screens.settle();
        ((TextView) view(R.id.title)).setText("Big cake");
        view(R.id.split).performClick();
        scan("question before splitting");
        Taps.dialogOf(screen()).dismiss();
        Screens.settle();
        ((TextView) view(R.id.title)).setText("Cake");
        RowsScreen split = SplitScreen.fromEditor(mActivity);
        split.tap(R.id.add_receipt);
        scan("where the receipt comes from");
        Taps.choose(split.fragment(), PhotoSources.hasCamera(mActivity) ? 2 : 1);
        DialogFragment choice = Taps.dialogOf(split.fragment());
        RecyclerView photos = choice.requireView().findViewById(R.id.choices);
        Screens.waitUntil(() -> photos.findViewHolderForAdapterPosition(1) != null);
        scan("choice of a photo");
        choice.dismiss();
        Screens.settle();
        split.tap(R.id.close);
        split.waitUntilClosed();

        split = SplitScreen.openNew(mActivity, mParty, "Drinks", "");
        View bill = Taps.dialogOf(split.fragment()).requireView();
        TextInputLayout amount = bill.findViewById(R.id.amount_layout);
        Screens.waitUntil(() -> amount.getStartIconDrawable() != null); // once the rates are known
        amount.findViewById(com.google.android.material.R.id.text_input_start_icon).performClick();
        Taps.pick(Taps.dialogOf(split.fragment()), "US Dollar");
        ((TextView) bill.findViewById(R.id.rate)).setText("no");
        bill.findViewById(R.id.save).performClick();
        scan("total in dollars, errors");
        back();
        back();
    }

    private static void choose(ActionBarContextView bar, int action) {
        for (int i = 0; i < bar.getChildCount(); i++) {
            if (!(bar.getChildAt(i) instanceof ActionMenuView)) continue;
            ((MenuItemImpl) ((ActionMenuView) bar.getChildAt(i)).getMenu().findItem(action)).invoke();
        }
        Screens.settle();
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
        parts();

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
            if (kind == CompareChoice.View.TOTALS) {
                RecyclerView cards = Screens.screen(mActivity).requireView().findViewById(R.id.list);
                View card = cards.getChildAt(0);
                card.<ViewGroup>findViewById(R.id.rows).getChildAt(0).performClick();
                Screens.settle();
                assertTrue(card.findViewById(R.id.see_expenses).isShown());
                scan("compare, a chosen group");
            }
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

    /**
     * An editor can be used a moment before the name of its group has been read. Nobody can tap that
     * fast, but the scan could see the button without a text.
     */
    private void waitUntilReady() {
        Screens.waitUntil(() -> screen() instanceof DialogFragment && view(R.id.save).isEnabled()
            && (!(screen() instanceof ExpenseEditorFragment)
                || view(R.id.group).getContentDescription() != null));
    }

    private void back() {
        Screens.navigation(mActivity).popBackStack();
        Screens.settle();
    }
}
