package androidsamples.java.ManageExpenses.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsScreen;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.TagSheet;
import androidsamples.java.ManageExpenses.testing.TagsData;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The tags of an expense in its editor, until they are in the database. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TagEditorTest {
    private static final LocalDateTime DATE = LocalDateTime.of(2026, 2, 14, 12, 30, 15);
    private static final String TOO_LONG = "a name that is longer than thirty characters";

    @Rule public final Screens screens = new Screens();

    private TagsData mData;
    private UUID mTrip;
    private MainActivity mActivity;

    @Before
    public void openApp() {
        mData = new TagsData();
        mTrip = Screens.addGroup("Goa trip");
        mActivity = Screens.open();
    }

    /** TAG-7 to 9, 11, 12: nothing is lost with the process, and Save takes what is unfinished. */
    @Test
    public void newExpense_keepsUnfinishedText_throughTheEndOfTheProcess() {
        mData.add("Goa");
        openNew();
        assertTrue(view(R.id.tags).isShown());
        assertFalse(view(R.id.tags_layout).isShown());
        type(R.id.title, "Taxi");
        type(R.id.amount, "5");
        openField();
        TagSheet.type(root(), "goa,Fun, Road  tr");
        assertEquals(Arrays.asList("Fun", "Goa"), TagSheet.chosen(root()));
        assertEquals("[Goa]", mData.all());

        mActivity = Screens.recreate();
        assertUnfinished();
        mActivity = Screens.restart();
        waitUntilReady();
        assertUnfinished();
        save();
        assertEquals("[Fun, Goa, Road tr]", mData.of(only().id));
        assertEquals("[Fun, Goa, Road tr]", mData.all());
    }

    private void assertUnfinished() {
        Screens.waitUntil(() -> TagSheet.chosen(root()).equals(Arrays.asList("Fun", "Goa")));
        assertTrue(view(R.id.tags_layout).isShown());
        assertEquals(" Road  tr", text(R.id.tags_text));
    }

    @Test
    public void existingExpense_showsItsTags_andSavesOnlyWhatChanged() {
        UUID id = mData.expense(mTrip, "Taxi", DATE, "Work", "Goa");
        openExisting(id);
        assertEquals(Arrays.asList("Goa", "Work"), TagSheet.chosen(root()));
        assertFalse(view(R.id.tags).isShown());
        assertFalse(isChanged());
        TagSheet.tap(root(), R.id.tags_chosen, "Work");
        assertTrue(isChanged());
        openField();
        TagSheet.type(root(), "Fun");
        save();
        assertEquals("[Fun, Goa]", mData.of(id));
        assertEquals("[Fun, Goa, Work]", mData.all());
        openExisting(id);
        type(R.id.title, "Taxi home");
        save();
        assertEquals("[Fun, Goa]", mData.of(id));
        assertEquals(DATE, only().date);
    }

    /** TAG-11, 12. */
    @Test
    public void leaving_asks_alsoWithNothingButUnfinishedText_andStoresNoTag() {
        UUID id = mData.expense(mTrip, "Taxi", DATE);
        openExisting(id);
        openField();
        assertFalse(isChanged());
        TagSheet.type(root(), "Fu");
        ((ExpenseEditorFragment) screen()).onBack();
        Screens.settle();
        assertTrue(Taps.hasDialog(screen()));
        Taps.confirm(screen());
        Screens.waitUntil(() -> !(screen() instanceof ExpenseEditorFragment));
        assertEquals("[]", mData.all());
    }

    /** TAG-4, 9: an error, and nothing is saved. */
    @Test
    public void aNameThatIsTooLong_isNotSaved() {
        openNew();
        type(R.id.title, "Taxi");
        type(R.id.amount, "5");
        openField();
        TagSheet.type(root(), TOO_LONG);
        click(R.id.save);
        assertTrue(screen() instanceof ExpenseEditorFragment);
        assertNotNull(this.<TextInputLayout>view(R.id.tags_layout).getError());
        assertTrue(expenses().isEmpty());
        assertEquals(TOO_LONG, text(R.id.tags_text));
        type(R.id.tags_text, "short");
        assertNull(this.<TextInputLayout>view(R.id.tags_layout).getError());
        save();
        assertEquals("[short]", mData.of(only().id));
    }

    /** TAG-20. */
    @Test
    public void duplicate_hasTheTags_alsoThoseThatAreNotSavedYet() {
        UUID id = mData.expense(mTrip, "Taxi", DATE, "Goa");
        openExisting(id);
        openField();
        TagSheet.type(root(), "Fun, Wo");
        click(R.id.duplicate);
        assertEquals(Arrays.asList("Fun", "Goa"), TagSheet.chosen(root()));
        save();
        assertEquals("[Goa]", mData.of(id));
        assertEquals("[Fun, Goa, Wo]", mData.of(otherThan(id)));

        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setCopyOf(id));
        waitUntilReady();
        assertEquals(Collections.singletonList("Goa"), TagSheet.chosen(root()));
        save();
        assertEquals(3, expenses().size());
        int withGoaOnly = 0;
        for (Expense expense : expenses()) if (mData.of(expense.id).equals("[Goa]")) withGoaOnly++;
        assertEquals(2, withGoaOnly);
    }

    /** From the button of the start, which saves in another way. */
    @Test
    public void withoutAGroup_theTagsAreSaved() {
        Ui.navigate(screen(), NavGraphDirections.editExpense(null));
        waitUntilReady();
        type(R.id.title, "Tea");
        type(R.id.amount, "1");
        openField();
        TagSheet.type(root(), "Fun");
        save();
        List<Expense> all = Await.value(ExpenseRepository.getInstance().getExpenses(
            Await.value(ExpenseRepository.getInstance().getGroups(), groups -> groups.size() == 2)
                .stream().filter(ExpenseGroup::isMonth).findFirst().get().id));
        assertEquals("[Fun]", mData.of(all.get(0).id));
    }

    /** TAG-17: they come first among the suggestions, but none is filled in. */
    @Test
    public void aTitleSuggestion_fillsInNoTags() {
        mData.expense(mTrip, "Taxi", LocalDateTime.now().minusDays(5), "Old trip");
        mData.expense(mTrip, "Tea", LocalDateTime.now().minusDays(1), "Fun");
        openNew();
        view(R.id.title).requestFocus();
        type(R.id.title, "Tax");
        ViewGroup titles = view(R.id.suggestions);
        Screens.waitUntil(() -> titles.getChildCount() == 1);
        titles.getChildAt(0).performClick();
        Screens.settle();
        assertEquals("Taxi", text(R.id.title));
        assertTrue(TagSheet.chosen(root()).isEmpty());
        openField();
        Screens.waitUntil(() ->
            TagSheet.suggested(root()).equals(Arrays.asList("Old trip", "Fun")));
    }

    /** TAG-13. */
    @Test
    public void aTagDeletedMeanwhile_isLeftOut() {
        UUID id = mData.expense(mTrip, "Taxi", DATE, "Goa", "Work");
        openExisting(id);
        Await.<Boolean>result(done -> ExpenseRepository.getInstance()
            .deleteTag(mData.tag("Goa").id, done));
        Screens.waitUntil(() ->
            TagSheet.chosen(root()).equals(Collections.singletonList("Work")));
        type(R.id.title, "Taxi home");
        save();
        assertEquals("[Work]", mData.of(id));
        assertEquals("[Work]", mData.all());
    }

    // Pictures

    @Test
    public void pictures() {
        String[] ten = {"Reimbursed by the insurance", "Holiday with grandparents",
            "Birthday of a good friend", "Office party in December", "Paid back by Priya",
            "Goa 2026", "Work", "Repairs of the old car", "For the new flat", "Presents for others"};
        UUID none = mData.expense(mTrip, "Taxi", DATE);
        UUID many = mData.expense(mTrip, "Taxi to the airport", LocalDateTime.now(), ten);
        for (String look : new String[] {"light", "dark", "font", "side", "side_font"}) {
            Screens.close();
            Screens.use(ColourTheme.NAVY,
                look.equals("dark") ? ThemePrefs.Mode.DARK : ThemePrefs.Mode.LIGHT);
            RuntimeEnvironment.setFontScale(look.endsWith("font") ? 2 : 1);
            RuntimeEnvironment.setQualifiers(
                look.startsWith("side") ? Screens.LANDSCAPE : Screens.PHONE);
            mActivity = Screens.open();
            openExisting(none);
            picture(look + "_none");
            openField();
            Screens.waitUntil(() -> !TagSheet.suggested(root()).isEmpty());
            keyboard(look.startsWith("side") ? 190 : 300);
            picture(look + "_open");
            keyboard(0);
            click(R.id.cancel);
            openExisting(many);
            picture(look + "_ten");
            click(R.id.cancel);
        }
    }

    private void keyboard(int height) {
        ExpenseEditorFragment editor = (ExpenseEditorFragment) screen();
        RowsScreen.showKeyboard(editor, height);
    }

    private void picture(String name) {
        Screens.picture(mActivity, "tag_editor_" + name);
    }

    // What the user sees and does

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View root() {
        return screen().requireView();
    }

    private <T extends View> T view(int id) {
        return root().findViewById(id);
    }

    private String text(int id) {
        return ((TextView) view(id)).getText().toString();
    }

    private void type(int id, String text) {
        ((TextView) view(id)).setText(text);
        Screens.settle();
    }

    private void click(int id) {
        assertTrue(view(id).isEnabled());
        view(id).performClick();
        Screens.settle();
    }

    private void openField() {
        click(view(R.id.tags).isShown() ? R.id.tags : R.id.tags_add);
        assertTrue(view(R.id.tags_text).hasFocus());
    }

    private boolean isChanged() {
        return ((ExpenseEditorFragment) screen()).isChanged();
    }

    private void openNew() {
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip));
        waitUntilReady();
    }

    private void openExisting(UUID id) {
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        waitUntilReady();
    }

    private void waitUntilReady() {
        Screens.waitUntil(() -> screen() instanceof ExpenseEditorFragment
            && screen().getView() != null && view(R.id.save).isEnabled());
        Screens.settle();
    }

    private void save() {
        click(R.id.save);
        Screens.waitUntil(() -> !(screen() instanceof ExpenseEditorFragment));
    }

    private List<Expense> expenses() {
        return Await.value(ExpenseRepository.getInstance().getExpenses(mTrip));
    }

    private Expense only() {
        assertEquals(1, expenses().size());
        return expenses().get(0);
    }

    private UUID otherThan(UUID id) {
        assertEquals(2, expenses().size());
        for (Expense expense : expenses()) if (!expense.id.equals(id)) return expense.id;
        throw new AssertionError();
    }
}
