package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.net.Uri;
import android.provider.DocumentsContract;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.ActionBarContextView;
import androidx.exifinterface.media.ExifInterface;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;
import com.google.android.material.navigation.NavigationBarView;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringItem;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.data.repository.SavedSearchResult;
import androidsamples.java.ManageExpenses.data.repository.TagChange;
import androidsamples.java.ManageExpenses.data.repository.TagsChanged;
import androidsamples.java.ManageExpenses.logic.insights.CompareChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FakeFolder;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.PhotoTests;
import androidsamples.java.ManageExpenses.testing.RowsData;
import androidsamples.java.ManageExpenses.testing.RowsScreen;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.SplitScreen;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.backup.AutoBackupFragment;
import androidsamples.java.ManageExpenses.ui.backup.TransferViewModel;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.compare.CompareFragment;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.expenses.ExpensesFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragment;
import androidsamples.java.ManageExpenses.ui.insights.CustomiseInsightsFragment;
import androidsamples.java.ManageExpenses.ui.photos.PhotoSources;
import androidsamples.java.ManageExpenses.ui.recurring.RecurringFragment;
import androidsamples.java.ManageExpenses.ui.rows.ExpenseRowsFragment;
import androidsamples.java.ManageExpenses.ui.search.SearchViewModel;

/** Android closes the app in the background: what was typed or chosen must still be there. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ProcessDeathTest {
    @Rule public final Screens screens = new Screens();

    private static final LocalDateTime DATE = LocalDateTime.of(2026, 2, 14, 12, 30, 15);
    private static final Category FOOD = BuiltInLabels.CATEGORIES.get(0);

    private MainActivity mActivity;
    private UUID mTrip;
    private UUID mMay;

    @Before
    public void openApp() {
        NoWork.start(ApplicationProvider.getApplicationContext()); // a new rule schedules some
        mTrip = Screens.addGroup("Goa trip");
        mMay = month(YearMonth.of(2025, 5));
        month(YearMonth.of(2025, 6));
        month(YearMonth.of(2025, 7));
        mActivity = Screens.open();
    }

    @Test
    public void newExpense() {
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip));
        waitUntilReady();
        set(R.id.title, "Dinner");
        set(R.id.amount, "100+20");
        choose(R.id.category, "Food");
        choose(R.id.type, "Want");
        choose(R.id.group, "May 2025");
        Screens.waitUntil(() -> text(R.id.group).equals("Group: May 2025"));
        String date = text(R.id.date);
        restart();
        waitUntilReady();
        assertEquals("New expense", text(R.id.heading));
        assertEquals("Dinner", text(R.id.title));
        assertEquals("100+20", text(R.id.amount));
        Screens.waitUntil(() -> text(R.id.category).equals("Category: Food"));
        assertEquals("Type: Want", text(R.id.type));
        Screens.waitUntil(() -> text(R.id.group).equals("Group: May 2025"));
        assertEquals(date, text(R.id.date));
        choose(R.id.category, "Groceries"); // its usual type is Need
        assertEquals("the type was chosen by hand", "Type: Want", text(R.id.type));
        click(R.id.save);
        Screens.waitUntil(() -> !(screen() instanceof ExpenseEditorFragment));
        Expense saved = expenses(mMay).get(0);
        assertEquals(12_000, saved.amountMinor);
        assertEquals(1, expenses(mMay).size());
    }

    @Test
    public void changedExpense_isNotFilledAgain() {
        UUID id = add(mTrip, "Lunch", FOOD.id, BuiltInLabels.WANT);
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        waitUntilReady();
        set(R.id.title, "Dinner");
        set(R.id.amount, "3");
        choose(R.id.category, "Not set");
        restart();
        waitUntilReady();
        assertEquals("Dinner", text(R.id.title));
        assertEquals("3", text(R.id.amount));
        assertEquals("Category: Not set", text(R.id.category));
        assertEquals("Type: Want", text(R.id.type));
        click(R.id.save);
        Screens.waitUntil(() -> !(screen() instanceof ExpenseEditorFragment));
        assertEquals("Dinner", expenses(mTrip).get(0).title);
        assertEquals(DATE, expenses(mTrip).get(0).date);
    }

    @Test
    public void copy_staysACopy() {
        UUID id = add(mTrip, "Lunch", FOOD.id, BuiltInLabels.WANT);
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        waitUntilReady();
        click(R.id.duplicate);
        set(R.id.amount, "7");
        restart();
        waitUntilReady();
        assertEquals("Duplicate expense", text(R.id.heading));
        assertEquals("7", text(R.id.amount));
        Screens.waitUntil(() -> text(R.id.category).equals("Category: Food"));
        assertEquals("Type: Want", text(R.id.type));
        click(R.id.save);
        Screens.waitUntil(() -> !(screen() instanceof ExpenseEditorFragment));
        assertEquals(2, expenses(mTrip).size());
    }

    @Test
    public void openQuestion_stillDeletes() {
        UUID id = add(mTrip, "Lunch", null, null);
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        waitUntilReady();
        set(R.id.title, "Dinner"); // else there would be no question
        click(R.id.delete);
        assertTrue(Taps.hasDialog(screen()));
        restart();
        waitUntilReady();
        Taps.confirm(screen());
        assertEquals("1 expense deleted", Taps.message(mActivity));
        Screens.waitUntil(() -> expenses(mTrip).isEmpty());
    }

    @Test
    public void openQuestionOfASelection_stillDeletes() {
        add(mTrip, "Lunch", null, null);
        add(mTrip, "Taxi", null, null);
        openTrip();
        row("Lunch").performLongClick();
        action(R.id.selection_delete);
        assertTrue(Taps.hasDialog(screen()));
        restart();
        row("Lunch");
        Taps.confirm(screen());
        Screens.waitUntil(() -> expenses(mTrip).size() == 1);
        assertEquals("Taxi", expenses(mTrip).get(0).title);
    }

    @Test
    public void openQuestionOfAGroup_stillDeletes() {
        openTrip();
        Taps.inGroupMenu(mActivity, R.id.delete_group);
        Screens.waitUntil(() -> Taps.hasDialog(screen()));
        restart();
        Taps.confirm(screen());
        assertEquals("Group “Goa trip” deleted", Taps.message(mActivity));
        assertTrue(screen() instanceof GroupsFragment);
    }

    @Test
    public void openLists_stillChoose() {
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip));
        waitUntilReady();
        click(R.id.category);
        restart();
        waitUntilReady();
        Taps.pick(screen(), "Travel");
        assertEquals("Category: Travel", text(R.id.category));
        click(R.id.group);
        restart();
        waitUntilReady();
        Taps.pick(screen(), "May 2025");
        Screens.waitUntil(() -> text(R.id.group).equals("Group: May 2025"));
        click(R.id.date);
        String before = text(R.id.date);
        restart();
        waitUntilReady();
        assertEquals(before, text(R.id.date));
        Taps.dialogOf(screen()).requireDialog()
            .findViewById(com.google.android.material.R.id.confirm_button).performClick();
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
    }

    @Test
    public void newMonthGroup() {
        mActivity.findViewById(R.id.new_group).performClick();
        waitUntilReady();
        click(R.id.previous_year);
        Taps.find(view(R.id.month), "Mar").performClick();
        click(R.id.previous_year); // only looks at it
        String year = text(R.id.year);
        restart();
        waitUntilReady();
        assertEquals(year, text(R.id.year));
        click(R.id.next_year);
        assertTrue(((com.google.android.material.button.MaterialButton)
            Taps.find(view(R.id.month), "Mar")).isChecked());
        click(R.id.kind_custom);
        set(R.id.name, "Trip");
        restart();
        waitUntilReady();
        assertEquals("Trip", text(R.id.name));
        assertTrue(view(R.id.custom_part).isShown());
        click(R.id.kind_month);
        assertTrue(((com.google.android.material.button.MaterialButton)
            Taps.find(view(R.id.month), "Mar")).isChecked());
    }

    @Test
    public void changedGroup_isNotFilledAgain() {
        openTrip();
        Taps.inGroupMenu(mActivity, R.id.edit_group);
        waitUntilReady();
        set(R.id.name, "Goa again");
        restart();
        waitUntilReady();
        assertEquals("Goa again", text(R.id.name));
        assertEquals("Edit group", text(R.id.heading));
        click(R.id.save);
        Screens.waitUntil(() -> "Goa again".contentEquals(toolbar().getTitle()));
    }

    @Test
    public void category() {
        openSettings();
        mActivity.findViewById(R.id.categories).performClick();
        row("Rent").performClick();
        waitUntilReady();
        set(R.id.name, "Home");
        picture(R.id.icons, "Bank");
        picture(R.id.colours, "Red");
        click(R.id.usual_type);
        AlertDialog types = (AlertDialog) Taps.dialogOf(screen()).requireDialog();
        types.getListView().performItemClick(types.getListView().getChildAt(2), 2, 2);
        Screens.settle();
        assertEquals("Usual type: Want", text(R.id.usual_type));
        restart();
        waitUntilReady();
        assertEquals("Home", text(R.id.name));
        assertEquals("Icon: Bank", text(R.id.icon_label));
        assertEquals("Colour: Red", text(R.id.colour_label));
        Screens.waitUntil(() -> text(R.id.usual_type).equals("Usual type: Want"));
        assertEquals("Edit category", text(R.id.heading));
    }

    @Test
    public void importRow() throws Exception {
        openSettings();
        File file = new File(ApplicationProvider.getApplicationContext().getCacheDir(), "in.csv");
        Files.write(file.toPath(), ("Group,Date,Amount,Description,ID,Category,Type,Kind,From,To\n"
            + "Food,someday,12.50,Tea,,,,,,\n").getBytes(StandardCharsets.UTF_8));
        new ViewModelProvider(mActivity).get(TransferViewModel.class).importCsv(Uri.fromFile(file));
        Screens.waitUntil(() -> mActivity.findViewById(R.id.unreadable_rows).isShown());
        mActivity.findViewById(R.id.unreadable_rows).performClick();
        row("Line 2").findViewById(R.id.keep).performClick();
        waitUntilReady();
        set(R.id.title, "Green tea");
        set(R.id.amount, "13");
        set(R.id.group, "Goa trip");
        click(R.id.date);
        Taps.dialogOf(screen()).requireDialog()
            .findViewById(com.google.android.material.R.id.confirm_button).performClick();
        Screens.settle();
        String date = text(R.id.date);
        restart();
        waitUntilReady();
        assertEquals("Green tea", text(R.id.title));
        assertEquals("13", text(R.id.amount));
        assertEquals("Goa trip", text(R.id.group));
        assertEquals(date, text(R.id.date));
        click(R.id.save);
        Screens.waitUntil(() -> expenses(mTrip).size() == 1);
    }

    @Test
    public void search_itsFilterAndSelection() {
        add(mTrip, "Lunch", FOOD.id, null);
        add(mTrip, "Lunch box", FOOD.id, null);
        Ui.openTab(screen(), R.id.nav_search, null);
        Screens.settle();
        ((TextView) mActivity.findViewById(R.id.text)).setText("lunch");
        Taps.filter(mActivity, R.id.filter_category);
        Taps.pick(screen(), "Food");
        restart();
        View picker = Taps.dialogOf(screen()).requireView();
        Taps.rowIn(picker, R.id.choices, "Food");
        picker.findViewById(R.id.done).performClick();
        Screens.settle();
        Taps.filter(mActivity, R.id.filter_amount);
        View sheet = Taps.dialogOf(screen()).requireView();
        sheet.<TextView>findViewById(R.id.min).setText("1");
        sheet.<TextView>findViewById(R.id.max).setText("abc");
        restart();
        View again = Taps.dialogOf(screen()).requireView();
        assertEquals("1", again.<TextView>findViewById(R.id.min).getText().toString());
        assertEquals("abc", again.<TextView>findViewById(R.id.max).getText().toString());
        again.<TextView>findViewById(R.id.max).setText("");
        again.findViewById(R.id.save).performClick();
        Screens.settle();
        row("Lunch").performLongClick();
        assertEquals("1", bar());
        restart();
        row("Lunch");
        assertEquals("1", bar());
        assertEquals("lunch",
            ((TextView) mActivity.findViewById(R.id.text)).getText().toString());
        assertEquals(SearchFilter.ALL.withText("lunch").withAmounts(100L, null)
            .withCategories(List.of(FOOD.id)),
            new ViewModelProvider(screen()).get(SearchViewModel.class).getFilter());
    }

    @Test
    public void openFilterByTag_stillFilters() {
        tag(add(mTrip, "Lunch", null, null), "Goa", "Work");
        tag(add(mTrip, "Taxi", null, null), "Goa");
        openSearch("");
        Taps.filter(mActivity, R.id.filter_tag);
        Taps.pick(screen(), "Goa");
        Taps.pick(screen(), "Work");
        Taps.dialogOf(screen()).requireView().findViewById(R.id.all).performClick();
        restart();
        View picker = Taps.dialogOf(screen()).requireView();
        Taps.rowIn(picker, R.id.choices, "Goa");
        assertTrue(picker.<Chip>findViewById(R.id.all).isChecked());
        picker.findViewById(R.id.done).performClick();
        Screens.settle();
        SearchFilter filter =
            new ViewModelProvider(screen()).get(SearchViewModel.class).getFilter();
        assertEquals(2, filter.tagIds().size());
        assertTrue(filter.needsAllTags());
        row("Lunch");
    }

    @Test
    public void nameOfASavedSearch() {
        add(mTrip, "Lunch", null, null);
        openSearch("lunch");
        Screens.waitUntil(() -> view(R.id.save_search).isShown());
        click(R.id.save_search);
        Taps.dialogOf(screen()).requireView().<TextView>findViewById(R.id.name).setText("Food out");
        restart();
        View sheet = Taps.dialogOf(screen()).requireView();
        assertEquals("Food out", sheet.<TextView>findViewById(R.id.name).getText().toString());
        assertTrue(savedSearches().isEmpty());
        sheet.findViewById(R.id.save).performClick();
        Screens.waitUntil(() -> savedSearches().size() == 1);
        assertEquals("Food out", savedSearches().get(0).name);
        assertEquals("lunch", SearchContent.read(savedSearches().get(0).content).filter.text());
    }

    @Test
    public void openQuestionOfASavedSearch_stillDeletes() {
        for (String name : new String[] {"First", "Second"}) {
            Await.<SavedSearchResult>result(done -> ExpenseRepository.getInstance().addSavedSearch(
                name, SearchFilter.ALL.withText(name), SortOrder.NEWEST_FIRST, false, done));
        }
        openSearch("lunch");
        Screens.waitUntil(() -> view(R.id.open_saved).isShown());
        click(R.id.open_saved);
        row("Second").findViewById(R.id.more).performClick();
        Screens.settle();
        row("Second").findViewById(R.id.delete).performClick();
        assertTrue(Taps.hasDialog(screen()));
        restart();
        assertEquals(2, savedSearches().size());
        Taps.confirm(screen());
        Screens.waitUntil(() -> savedSearches().size() == 1);
        assertEquals("First", savedSearches().get(0).name);
    }

    @Test
    public void sheetOfASelection() {
        add(mTrip, "Lunch", null, null);
        openTrip();
        row("Lunch").performLongClick();
        action(R.id.selection_labels);
        Fragment sheet = Taps.dialogOf(screen());
        sheet.requireView().findViewById(R.id.category).performClick();
        Taps.pick(sheet, "Travel");
        restart();
        row("Lunch");
        View root = Taps.dialogOf(screen()).requireView();
        Screens.waitUntil(() -> Taps.find(root, "Category: Travel") != null);
        root.findViewById(R.id.save).performClick();
        assertEquals("1 expense changed", Taps.message(mActivity));
        assertEquals(BuiltInLabels.CATEGORIES.get(2).id, expenses(mTrip).get(0).categoryId);
    }

    @Test
    public void everyTab_keepsItsScreen() {
        openTrip();
        tapTab(R.id.nav_search);
        ((TextView) mActivity.findViewById(R.id.text)).setText("lunch");
        tapTab(R.id.nav_compare);
        restart();
        assertTrue(screen() instanceof CompareFragment);
        tapTab(R.id.nav_search);
        assertEquals("lunch",
            ((TextView) mActivity.findViewById(R.id.text)).getText().toString());
        tapTab(R.id.nav_groups);
        assertTrue(screen() instanceof ExpensesFragment);
        Screens.waitUntil(() -> "Goa trip".contentEquals(toolbar().getTitle()));
    }

    @Test
    public void oldestFirst_isKept() {
        openTrip();
        toolbar().getMenu().performIdentifierAction(R.id.sort, 0);
        restart(); // with the question open
        Taps.choose(screen(), SortOrder.OLDEST_FIRST.ordinal());
        restart();
        toolbar().getMenu().performIdentifierAction(R.id.sort, 0);
        assertEquals(SortOrder.OLDEST_FIRST.ordinal(),
            Taps.options(screen()).getCheckedItemPosition());
    }

    @Test
    public void dayOfTheComparison() {
        add(mMay, "Lunch", null, null);
        CompareChoice.setView(mActivity, CompareChoice.View.DAYS);
        Ui.openTab(screen(), R.id.nav_compare, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.chart) != null);
        mActivity.findViewById(R.id.chart).performAccessibilityAction(
            android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null);
        Screens.settle();
        String title = ((TextView) mActivity.findViewById(R.id.title)).getText().toString();
        assertTrue(title, title.startsWith("Spent up to"));
        restart();
        Screens.waitUntil(() -> mActivity.findViewById(R.id.title) != null);
        assertEquals(title, ((TextView) mActivity.findViewById(R.id.title)).getText().toString());
    }

    /** All sections: their order, what is chosen in them, and the place of the user. */
    @Test
    public void insights() {
        add(mMay, "Lunch", FOOD.id, BuiltInLabels.WANT);
        InsightsLayout reversed = InsightsLayout.parse("");
        InsightsSection[] sections = InsightsSection.values();
        for (int i = sections.length - 1; i >= 0; i--) reversed = reversed.show(sections[i]);
        reversed.save(mActivity);
        Ui.openTab(screen(), R.id.nav_insights, null);
        waitForCharts();
        mActivity.findViewById(R.id.span_twelve_months).performClick();
        card(InsightsSection.TYPES).findViewById(R.id.second_way).performClick();
        card(InsightsSection.BIGGEST).findViewById(R.id.without_recurring).performClick();
        View chart = card(InsightsSection.MONTHS).findViewById(R.id.chart);
        chart.performAccessibilityAction(
            android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null);
        Screens.settle();
        String month = Screens.textOf(card(InsightsSection.MONTHS).findViewById(R.id.time));
        assertFalse(month, month.startsWith("Total"));
        mActivity.findViewById(R.id.charts).scrollTo(
            0, card(InsightsSection.TYPES).getTop() + 30);
        Screens.settle();
        restart();
        waitForCharts();
        assertEquals(card(InsightsSection.TYPES).getTop() + 30,
            mActivity.findViewById(R.id.charts).getScrollY());
        for (int i = 1; i < sections.length; i++) {
            assertTrue(sections[i].key, card(sections[i]).getTop() < card(sections[i - 1]).getTop());
        }
        assertTrue(mActivity.<Chip>findViewById(R.id.span_twelve_months).isChecked());
        assertTrue(card(InsightsSection.TYPES).<Chip>findViewById(R.id.second_way).isChecked());
        assertFalse(card(InsightsSection.BIGGEST)
            .<CompoundButton>findViewById(R.id.without_recurring).isChecked());
        assertTrue("each has its own", card(InsightsSection.NO_SPEND)
            .<CompoundButton>findViewById(R.id.without_recurring).isChecked());
        assertEquals(month,
            Screens.textOf(card(InsightsSection.MONTHS).findViewById(R.id.time)));
    }

    @Test
    public void openQuestionInCustomise_stillResets() {
        add(mMay, "Lunch", FOOD.id, BuiltInLabels.WANT);
        InsightsLayout.parse("biggest,months").save(mActivity);
        Ui.openTab(screen(), R.id.nav_insights, null);
        waitForCharts();
        toolbar().getMenu().performIdentifierAction(R.id.customise, 0);
        Screens.settle();
        toolbar().getMenu().performIdentifierAction(R.id.reset, 0);
        Screens.settle();
        assertTrue(Taps.hasDialog(screen()));
        restart();
        assertTrue(screen() instanceof CustomiseInsightsFragment);
        assertEquals("nothing yet", InsightsLayout.parse("biggest,months"),
            InsightsLayout.load(mActivity));
        Taps.confirm(screen());
        Screens.settle();
        assertEquals(InsightsLayout.DEFAULT, InsightsLayout.load(mActivity));
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        waitForCharts();
        assertTrue(card(InsightsSection.WEEKDAYS).isShown());
    }

    @Test
    public void openQuestionBeforeSplitting_stillSaves() {
        UUID id = add(mTrip, "Lunch", FOOD.id, null);
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        waitUntilReady();
        set(R.id.title, "Dinner");
        click(R.id.split);
        assertTrue(Taps.hasDialog(screen()));
        restart();
        waitUntilReady();
        assertEquals("nothing yet", "Lunch", expenses(mTrip).get(0).title);
        Taps.confirm(screen());
        Screens.waitUntil(() -> screen() instanceof ExpenseRowsFragment);
        assertEquals("Dinner", expenses(mTrip).get(0).title);
        assertEquals("Dinner", rows().text(R.id.title));
    }

    @Test
    public void openListAndQuestion_ofSeveralExpenses() {
        RowsScreen rows = RowsScreen.open(mActivity, mTrip, "Goa trip");
        rows.type("Bus", "40");
        rows.add("Ferry", "60");
        rows.tap(R.id.category);
        restart();
        rows = rows();
        Taps.pick(screen(), "Travel");
        assertEquals("Category: Travel", rows.text(R.id.category));
        assertEquals("Ferry", rows.text(R.id.title));
        rows.tap(R.id.close);
        assertTrue(Taps.hasDialog(screen()));
        restart();
        assertEquals("Ferry", rows().text(R.id.title));
        Taps.confirm(screen());
        Screens.waitUntil(() -> screen() instanceof ExpensesFragment);
        assertTrue(expenses(mTrip).isEmpty());
    }

    @Test
    public void totalOfANewSplit() {
        SplitScreen.openNew(mActivity, mTrip, "Dinner", "");
        upper().requireView().<TextView>findViewById(R.id.amount).setText("250+50");
        restart();
        RowsScreen split = rows();
        View sheet = upper().requireView();
        assertEquals("250+50", sheet.<TextView>findViewById(R.id.amount).getText().toString());
        sheet.findViewById(R.id.save).performClick();
        Screens.settle();
        assertFalse(Taps.hasDialog(screen()));
        assertEquals("\u20b9300.00", split.text(R.id.bill_total));
    }

    @Test
    public void openChoiceOfAPhoto_stillMakesItTheReceipt() throws Exception {
        List<UUID> photos = new ArrayList<>();
        for (String name : new String[] {"front.jpg", "back.jpg"}) {
            File picture = PhotoTests.picture(ApplicationProvider.getApplicationContext(), name, 300,
                450, ExifInterface.ORIENTATION_NORMAL);
            photos.add(Await.result(done ->
                ExpenseRepository.getInstance().photos().add(Uri.fromFile(picture), done)));
        }
        Expense lunch = new Expense(UUID.randomUUID(), mTrip, "Lunch", DATE, 1_250);
        Await.<Boolean>result(done ->
            ExpenseRepository.getInstance().addExpense(lunch, photos, done));
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(lunch.id));
        RowsScreen split = SplitScreen.fromEditor(mActivity);
        split.tap(R.id.add_receipt);
        restart(); // with the question where it comes from
        Taps.choose(rows().fragment(), PhotoSources.hasCamera(mActivity) ? 2 : 1);
        restart();
        RecyclerView choices = upper().requireView().findViewById(R.id.choices);
        Screens.waitUntil(() -> choices.findViewHolderForAdapterPosition(1) != null);
        choices.findViewHolderForAdapterPosition(1).itemView.findViewById(R.id.photo).performClick();
        Screens.settle();
        assertEquals(photos.get(1), rows().draft().receipt().id());
    }

    /** The screen for several expenses, which must be in front. */
    private RowsScreen rows() {
        RowsScreen rows = new RowsScreen();
        rows.activity = mActivity;
        Screens.waitUntil(() -> !rows.isClosed() && rows.draft().rates() != null
            && rows.view(R.id.date).isEnabled());
        return rows;
    }

    private void waitForCharts() {
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts) != null
            && mActivity.findViewById(R.id.charts).isShown());
        Screens.settle();
    }

    private View card(InsightsSection section) {
        return mActivity.findViewById(section.viewId);
    }

    @Test
    public void newRecurringExpense() {
        openSettings();
        mActivity.findViewById(R.id.recurring).performClick();
        Screens.waitUntil(() -> screen() instanceof RecurringFragment);
        mActivity.findViewById(R.id.add).performClick();
        waitUntilReady();
        LocalDate first = LocalDate.now().plusDays(3);
        set(R.id.title, "Rent");
        set(R.id.amount, "500+20");
        set(R.id.every, "2");
        Taps.choose(screen(), view(R.id.unit), RecurringRule.Unit.WEEK.ordinal());
        Taps.pickDate(screen(), view(R.id.start), first);
        Taps.pickDate(screen(), view(R.id.end), first.plusDays(90));
        choose(R.id.category, "Rent");
        choose(R.id.group, "Goa trip");
        set(R.id.note, "flat");
        restart();
        waitUntilReady();
        assertEquals("New recurring expense", text(R.id.heading));
        assertEquals("500+20", text(R.id.amount));
        assertEquals("weeks", text(R.id.unit));
        Screens.waitUntil(() -> text(R.id.group).equals("Group: Goa trip"));
        Screens.waitUntil(() -> text(R.id.category).equals("Category: Rent"));
        click(R.id.save);
        Screens.waitUntil(() -> screen() instanceof RecurringFragment);
        RecurringRule rule = onlyRule();
        assertEquals("Rent", rule.title);
        assertEquals(52_000, rule.amountMinor);
        assertEquals(2, rule.every);
        assertEquals(RecurringRule.Unit.WEEK, rule.unit);
        assertEquals(first, rule.startDate);
        assertEquals(first.plusDays(90), rule.endDate);
        assertEquals(mTrip, rule.groupId);
        assertEquals("flat", rule.note);
    }

    /** Two editors, one over the other: neither is filled again. */
    @Test
    public void repeatedExpense_overItsEditor() {
        UUID id = add(mTrip, "Lunch", FOOD.id, BuiltInLabels.WANT);
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        waitUntilReady();
        set(R.id.title, "Lunch at work");
        click(R.id.repeat);
        Screens.waitUntil(() -> upper().requireView().findViewById(R.id.save).isEnabled());
        upper().requireView().<TextView>findViewById(R.id.title).setText("Canteen");
        Taps.pickDate(upper(), upper().requireView().findViewById(R.id.start),
            LocalDate.now().plusDays(5));
        restart();
        waitUntilReady();
        Screens.waitUntil(() -> upper().requireView().findViewById(R.id.save).isEnabled());
        assertEquals("Lunch at work", text(R.id.title));
        assertEquals("Canteen", upper().requireView()
            .<TextView>findViewById(R.id.title).getText().toString());
        upper().requireView().findViewById(R.id.save).performClick();
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
        assertEquals("Canteen", onlyRule().title);
        assertEquals(LocalDate.now().plusDays(5), onlyRule().startDate);
        assertEquals("Lunch at work", text(R.id.title));
    }

    /** Only the password must be typed again: it is never stored. */
    @Test
    public void passwordOfABackup() throws Exception {
        FakeFolder folder = FakeFolder.create();
        openSettings();
        mActivity.findViewById(R.id.encrypted_backup).performClick();
        folder.put("a.mebackup", "");
        Screens.choose(DocumentsContract.buildDocumentUriUsingTree(FakeFolder.uri(), "a.mebackup"));
        upper().requireView().<TextView>findViewById(R.id.password).setText("correct horse");
        restart();
        View sheet = upper().requireView();
        assertEquals("", sheet.<TextView>findViewById(R.id.password).getText().toString());
        sheet.<TextView>findViewById(R.id.password).setText("correct horse");
        sheet.<TextView>findViewById(R.id.repeat).setText("correct horse");
        sheet.findViewById(R.id.save).performClick();
        assertTrue(Taps.message(mActivity).startsWith("Backup saved"));
        assertTrue(new File(folder.directory, "a.mebackup").length() > 0);
    }

    @Test
    public void passwordOfTheAutomaticBackup() throws Exception {
        FakeFolder.create();
        openSettings();
        mActivity.findViewById(R.id.auto_backup).performClick();
        Screens.settle();
        mActivity.findViewById(R.id.enabled).performClick();
        Screens.choose(FakeFolder.uri());
        assertTrue(Taps.hasDialog(screen()));
        restart();
        assertTrue(screen() instanceof AutoBackupFragment);
        assertEquals("Turn on",
            upper().requireView().<TextView>findViewById(R.id.save).getText().toString());
        upper().requireView().findViewById(R.id.cancel).performClick();
        Screens.settle();
        assertFalse(Taps.hasDialog(screen()));
        assertFalse(AutoBackup.getInstance().getState().getValue().enabled);
    }

    // Helpers

    private DialogFragment upper() {
        return Taps.dialogOf(screen());
    }

    private static RecurringRule onlyRule() {
        List<RecurringItem> rules = Await.value(ExpenseRepository.getInstance().getRules());
        assertEquals(1, rules.size());
        return rules.get(0).rule;
    }

    private void restart() {
        mActivity = Screens.closeInBackgroundAndReturn();
    }

    private static UUID month(YearMonth month) {
        return Await.<GroupResult>result(done ->
            ExpenseRepository.getInstance().addMonthGroup(month, done)).group.id;
    }

    private static UUID add(UUID group, String title, UUID category, UUID type) {
        UUID id = UUID.randomUUID();
        Await.<Boolean>result(done -> ExpenseRepository.getInstance().addExpense(
            new Expense(id, group, title, DATE, 1_250, category, type), done));
        return id;
    }

    private static void tag(UUID expense, String... tags) {
        Await.<TagsChanged>result(done -> ExpenseRepository.getInstance().changeTags(
            List.of(expense), new TagChange(RowsData.named(tags), List.of()), done));
    }

    private static List<SavedSearch> savedSearches() {
        return Await.value(ExpenseRepository.getInstance().getSavedSearches());
    }

    private void openSearch(String text) {
        Ui.openTab(screen(), R.id.nav_search, null);
        Screens.settle();
        ((TextView) mActivity.findViewById(R.id.text)).setText(text);
        Screens.settle();
    }

    private static List<Expense> expenses(UUID group) {
        return Await.value(ExpenseRepository.getInstance().getExpenses(group));
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private androidx.appcompat.widget.Toolbar toolbar() {
        return mActivity.findViewById(R.id.toolbar);
    }

    private void openTrip() {
        row("Goa trip").performClick();
        Screens.settle();
        assertTrue(screen() instanceof ExpensesFragment);
    }

    private void openSettings() {
        Ui.navigate(screen(), NavGraphDirections.openSettings());
        Screens.settle();
    }

    private View row(String text) {
        Screens.waitUntil(() -> mActivity.findViewById(R.id.list) != null);
        return Taps.rowIn(screen().requireView(), R.id.list, text);
    }

    private void tapTab(int tab) {
        ((NavigationBarView) mActivity.findViewById(R.id.tabs)).findViewById(tab).performClick();
        Screens.settle();
    }

    private void waitUntilReady() {
        Screens.waitUntil(() -> screen() instanceof DialogFragment && view(R.id.save).isEnabled());
    }

    private View view(int id) {
        return screen().requireView().findViewById(id);
    }

    private String text(int id) {
        return Screens.textOf(view(id));
    }

    private void set(int id, String text) {
        ((TextView) view(id)).setText(text);
        Screens.settle();
    }

    private void click(int id) {
        view(id).performClick();
        Screens.settle();
    }

    private void choose(int field, String name) {
        click(field);
        Taps.pick(screen(), name);
        assertFalse(Taps.hasDialog(screen()));
    }

    private void picture(int grid, String name) {
        ViewGroup choices = (ViewGroup) view(grid);
        for (int i = 0; i < choices.getChildCount(); i++) {
            if (name.contentEquals(choices.getChildAt(i).getContentDescription())) {
                choices.getChildAt(i).performClick();
                return;
            }
        }
        throw new AssertionError(name);
    }

    private String bar() {
        Screens.settle();
        ActionBarContextView bar = mActivity.findViewById(androidx.appcompat.R.id.action_mode_bar);
        return bar == null || bar.getVisibility() != View.VISIBLE || bar.getTitle() == null
            ? null : bar.getTitle().toString();
    }

    private void action(int id) {
        ActionBarContextView bar = mActivity.findViewById(androidx.appcompat.R.id.action_mode_bar);
        for (int i = 0; i < bar.getChildCount(); i++) {
            if (!(bar.getChildAt(i) instanceof androidx.appcompat.widget.ActionMenuView)) continue;
            ((androidx.appcompat.view.menu.MenuItemImpl) ((androidx.appcompat.widget.ActionMenuView)
                bar.getChildAt(i)).getMenu().findItem(id)).invoke();
        }
        Screens.settle();
    }
}
