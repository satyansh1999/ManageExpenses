package androidsamples.java.ManageExpenses.ui.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.View;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.testing.ScreenScan;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.groups.HomeTotal;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The chip "Tag" and its list, in the search, in a group and behind a total. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TagFilterScreenTest {
    @Rule public final Screens screens = new Screens();

    private ExpenseDatabase mDatabase;
    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mGroup;
    private final Tag mGoa = new Tag(UUID.randomUUID(), "Goa");
    private final Tag mWork = new Tag(UUID.randomUUID(), "Work");

    @Before
    public void addExpenses() {
        Context context = ApplicationProvider.getApplicationContext();
        mDatabase = ExpenseDatabase.builder(context, null).allowMainThreadQueries().build();
        mRepository = new ExpenseRepository(
            context, mDatabase, () -> LocalDateTime.of(2026, 12, 24, 12, 0));
        ExpenseRepository.setInstance(mRepository);
        mGroup = Screens.addGroup("Home");
    }

    private void addTagged() {
        mDatabase.tagDao().insert(List.of(mGoa, mWork));
        add("Flight", 5000, 3, mGoa, mWork);
        add("Hotel", 8000, 4, mGoa);
        add("Taxi", 400, 5, mWork);
        add("Lunch", 250, 10);
    }

    private void add(String title, long amount, int day, Tag... tags) {
        Expense expense = new Expense(UUID.randomUUID(), mGroup, title,
            LocalDate.of(2026, 12, day).atTime(9, 0), amount * 100);
        mDatabase.expenseDao().insertExpenses(List.of(expense));
        List<ExpenseTag> links = new ArrayList<>();
        for (Tag tag : tags) links.add(new ExpenseTag(expense.id, tag.id));
        mDatabase.tagDao().insertOfExpenses(links);
    }

    /** With so many tags that the list can be searched. */
    private void addTags(int count) {
        List<Tag> tags = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            tags.add(new Tag(UUID.randomUUID(), i == 1 ? "Café with a name of 30 letters" : "Tag " + i));
        }
        mDatabase.tagDao().insert(tags);
    }

    // Where the chip is

    @Test
    public void withoutTags_thereIsNoChip() {
        add("Lunch", 250, 10);
        openSearch(SearchFilter.ALL);
        waitForTitles("Lunch");
        assertFalse(chip().isShown());
        assertEquals("Title, note or tag", String.valueOf(this.<TextView>view(R.id.text).getHint()));
        mDatabase.tagDao().insert(List.of(mGoa));
        Screens.waitUntil(() -> chip().isShown());
        assertEquals("Tag", chip().getText().toString());
        mDatabase.tagDao().delete(mGoa.id);
        Screens.waitUntil(() -> !chip().isShown());
        openSearch(SearchFilter.ALL.withTags(List.of(mGoa.id), false));
        Screens.waitUntil(() -> chip().isShown());
        assertEquals("Deleted tag", chip().getText().toString());
        Screens.waitUntil(() -> Taps.find(root(), "Nothing found") != null);
    }

    @Test
    public void inAGroup_theTotalFollows() {
        addTagged();
        mActivity = Screens.open();
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mGroup, "Home"));
        waitForTitles("Lunch", "Taxi", "Hotel", "Flight");
        choose("Goa", "Work");
        waitForTitles("Taxi", "Hotel", "Flight");
        Screens.waitUntil(() -> Taps.find(root(), "₹13,400.00") != null);
        assertNotNull(Taps.find(root(), "3 of 4 expenses"));
        assertEquals("Any of 2 tags", chip().getText().toString());
        mActivity = Screens.restart();
        waitForTitles("Taxi", "Hotel", "Flight");
        chip().performCloseIconClick();
        waitForTitles("Lunch", "Taxi", "Hotel", "Flight");
    }

    @Test
    public void behindATotal_too() {
        addTagged();
        mActivity = Screens.open();
        Ui.navigate(screen(), GroupsFragmentDirections.openFound(
            HomeTotal.of(HomeTotal.Kind.THIS_MONTH).filter(LocalDate.of(2026, 12, 24))));
        waitForTitles("Lunch", "Taxi", "Hotel", "Flight");
        choose("No tag");
        waitForTitles("Lunch");
        assertEquals("Tag: No tag", chip().getContentDescription().toString());
    }

    // The list

    @Test
    public void anyOrAll() {
        addTagged();
        openSearch(SearchFilter.ALL);
        openList();
        assertEquals(List.of("No tag", "Goa", "Work"), shown());
        assertEquals("Tags", this.<TextView>inSheet(R.id.heading).getText().toString());
        assertFalse(inSheet(R.id.search_layout).isShown());
        Taps.pick(screen(), "Goa");
        assertFalse("with one there is no such choice", inSheet(R.id.any_or_all).isShown());
        Taps.pick(screen(), "Work");
        assertTrue(inSheet(R.id.any_or_all).isShown());
        assertTrue(isAny());
        inSheet(R.id.all).performClick();
        mActivity = Screens.recreate();
        Taps.rowIn(sheet(), R.id.choices, "Goa");
        assertFalse(isAny());
        done();
        assertEquals(SearchFilter.ALL.withTags(List.of(mGoa.id, mWork.id), true), filter());
        waitForTitles("Flight");
        assertEquals("Tag: All of 2 tags", chip().getContentDescription().toString());

        // "No tag" and "all" exclude each other.
        openList();
        assertFalse(isAny());
        Taps.pick(screen(), "No tag");
        assertTrue(isAny());
        Taps.pick(screen(), "Goa");
        done();
        waitForTitles("Lunch", "Taxi", "Flight");
        assertEquals("Any of 2 tags", chip().getText().toString());
        openList();
        Taps.pick(screen(), "Goa");
        inSheet(R.id.all).performClick();
        assertFalse(isChecked("No tag"));
        assertTrue(isChecked("Goa") && isChecked("Work"));
        // The mode goes with the choice.
        inSheet(R.id.clear).performClick();
        assertFalse(inSheet(R.id.any_or_all).isShown());
        Taps.pick(screen(), "Goa");
        Taps.pick(screen(), "Work");
        assertTrue(isAny());
        done();
        waitForTitles("Taxi", "Hotel", "Flight");
    }

    @Test
    public void clearAll_andWhereTheMoneyWent() {
        addTagged();
        openSearch(SearchFilter.ALL.withText("t").withTags(List.of(mGoa.id), false)
            .withCurrencies(List.of("INR")));
        waitForTitles("Hotel", "Flight");
        assertEquals("Goa", chip().getText().toString());
        view(R.id.filter_clear).performClick();
        assertEquals(SearchFilter.ALL.withText("t"), filter());
    }

    @Test
    public void aRename_andADeletedTag() {
        addTagged();
        openSearch(SearchFilter.ALL.withTags(List.of(mGoa.id, mWork.id), false));
        waitForTitles("Taxi", "Hotel", "Flight");
        mDatabase.tagDao().delete(mWork.id);
        waitForTitles("Hotel", "Flight");
        assertEquals("the filter stays", "Any of 2 tags", chip().getText().toString());
        openList();
        assertEquals(List.of("No tag", "Goa"), shown());
        done(); // which takes the deleted one out
        Screens.waitUntil(() -> chip().getText().toString().equals("Goa"));
        mDatabase.tagDao().update(new Tag(mGoa.id, "Goa 2026"));
        Screens.waitUntil(() -> chip().getText().toString().equals("Goa 2026"));
        waitForTitles("Hotel", "Flight");
    }

    @Test
    public void manyTags_canBeSearched() {
        addTagged();
        addTags(8);
        openSearch(SearchFilter.ALL);
        openList();
        assertFalse("ten", inSheet(R.id.search_layout).isShown());
        Taps.dialogOf(screen()).dismiss();
        Screens.settle();
        mDatabase.tagDao().insert(List.of(new Tag(UUID.randomUUID(), "Eleventh")));
        openList();
        Screens.waitUntil(() -> inSheet(R.id.search_layout).isShown());
        assertEquals("Search tags",
            String.valueOf(this.<TextInputLayout>inSheet(R.id.search_layout).getHint()));
        Taps.pick(screen(), "Goa");
        this.<TextView>inSheet(R.id.search).setText("CAFE");
        Screens.settle();
        assertEquals(List.of("Café with a name of 30 letters"), shown());
        Taps.pick(screen(), "Café with a name of 30 letters");
        this.<TextView>inSheet(R.id.search).setText("zzz");
        Screens.settle();
        assertNotNull(Taps.find(sheet(), "No tag with this name"));
        done(); // what cannot be seen stays chosen
        assertEquals(2, filter().tagIds().size());
        assertTrue(filter().tagIds().contains(mGoa.id));
    }

    // Pictures

    @Test
    public void light() {
        pictures("light");
    }

    @Test
    public void dark() {
        Screens.use(ColourTheme.DRACULA, ThemePrefs.Mode.DARK);
        pictures("dark");
    }

    @Test
    public void largeFont() {
        RuntimeEnvironment.setFontScale(2);
        pictures("large_font");
    }

    @Test
    public void landscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        pictures("landscape");
    }

    @Test
    public void largeFont_inLandscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        RuntimeEnvironment.setFontScale(2);
        pictures("landscape_large_font");
    }

    private void pictures(String name) {
        ScreenScan scan = new ScreenScan();
        scan.setTheme(name.contains("large") ? "font 2" : name);
        addTagged();
        openSearch(SearchFilter.ALL.withTags(List.of(mGoa.id, mWork.id), true));
        waitForTitles("Flight");
        picture(scan, name + "_results");
        openList();
        picture(scan, name + "_few");
        Taps.dialogOf(screen()).dismiss();
        addTags(38);
        openList();
        Screens.waitUntil(() -> inSheet(R.id.search_layout).isShown());
        picture(scan, name + "_many");
        scan.assertNoProblems();
    }

    private void picture(ScreenScan scan, String name) {
        Screens.picture(mActivity, "tag_filter_" + name);
        scan.scan(mActivity, "tag filter " + name);
    }

    // Helpers

    private void openSearch(SearchFilter filter) {
        if (mActivity == null) mActivity = Screens.open();
        Ui.openTab(screen(), R.id.nav_groups, null);
        Screens.settle();
        Ui.openTab(screen(), R.id.nav_search,
            new SearchFragmentArgs.Builder().setFilter(filter).build().toBundle());
        Screens.waitUntil(() -> view(R.id.filter_group).isShown());
    }

    private void openList() {
        Taps.filter(mActivity, R.id.filter_tag);
        Taps.rowIn(sheet(), R.id.choices, "No tag");
    }

    private void choose(String... names) {
        openList();
        for (String name : names) Taps.pick(screen(), name);
        done();
    }

    private void done() {
        inSheet(R.id.done).performClick();
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
    }

    private boolean isAny() {
        assertTrue(this.<Chip>inSheet(R.id.any).isChecked() != this.<Chip>inSheet(R.id.all).isChecked());
        return this.<Chip>inSheet(R.id.any).isChecked();
    }

    private boolean isChecked(String name) {
        return Taps.rowIn(sheet(), R.id.choices, name).<CheckBox>findViewById(R.id.check).isChecked();
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View root() {
        return screen().requireView();
    }

    private View sheet() {
        return Taps.dialogOf(screen()).requireView();
    }

    private <T extends View> T inSheet(int id) {
        return sheet().findViewById(id);
    }

    private <T extends View> T view(int id) {
        Screens.settle();
        return root().findViewById(id);
    }

    private Chip chip() {
        return view(R.id.filter_tag);
    }

    private SearchFilter filter() {
        Screens.settle();
        return new ViewModelProvider(screen()).get(SearchViewModel.class).getFilter();
    }

    private List<String> shown() {
        return texts(sheet().findViewById(R.id.choices), R.id.name);
    }

    private static List<String> texts(RecyclerView list, int id) {
        Screens.settle();
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < list.getChildCount(); i++) {
            TextView text = list.getChildAt(i).findViewById(id);
            if (text != null) texts.add(text.getText().toString());
        }
        return texts;
    }

    private void waitForTitles(String... titles) {
        Screens.waitUntil(() -> root().findViewById(R.id.list) != null
            && texts(root().findViewById(R.id.list), R.id.title).equals(List.of(titles)));
    }
}
