package androidsamples.java.ManageExpenses.ui.labels;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.DialogInterface;
import android.text.Layout;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.PluralsRes;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsData;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** The tags in the settings (TAG-32 to 38), with example E. */
@RunWith(AndroidJUnit4.class)
public class TagsScreenTest {
    @Rule public final Screens screens = new Screens();

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private ExpenseDatabase mDatabase;
    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mGroup;
    private UUID mFlight;
    private UUID mSouvenir;

    @Before
    public void openSettings() {
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        mRepository = new ExpenseRepository(mContext, mDatabase, LocalDateTime::now);
        ExpenseRepository.setInstance(mRepository);
        mGroup = Screens.addGroup("October");
        mActivity = Screens.open();
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
    }

    @After
    public void closeDatabase() {
        Screens.close();
        mDatabase.close();
    }

    private void addExamples() {
        mFlight = add("Flight", 500_000, "Goa", "Work");
        add("Hotel", 800_000, "Goa");
        add("Taxi", 40_000, "Work");
        add("Lunch", 25_000);
        add("Dinner", 90_000, "Goa");
        mSouvenir = add("Souvenir", 70_000, "Goa");
        delete(mSouvenir);
    }

    private UUID add(String title, long amount, String... tags) {
        Expense expense = new Expense(UUID.randomUUID(), mGroup, title,
            LocalDateTime.of(2026, 10, 3, 9, 0), amount);
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(
            expense, Collections.emptyList(), RowsData.named(tags), c)));
        return expense.id;
    }

    private void delete(UUID... expenses) {
        Await.<UndoToken>result(c -> mRepository.deleteExpenses(Arrays.asList(expenses), c));
    }

    private void addRule(String... tags) {
        RecurringRule rule = RecurringRule.create("Rent", 1, null, null, null, mGroup,
            RecurringRule.Unit.MONTH, 1, LocalDate.now().plusYears(1), null);
        Await.<RecurringResult>result(c ->
            mRepository.addRule(rule, RowsData.named(tags), c));
    }

    private UUID addSearch(String name, String... tags) {
        List<UUID> ids = new ArrayList<>();
        for (String tag : tags) ids.add(tags().named(tag).id);
        SavedSearch search = new SavedSearch(UUID.randomUUID(), name, 0, SearchContent.write(
            SearchFilter.ALL.withTags(ids, true), SortOrder.LARGEST_FIRST));
        mDatabase.savedSearchDao().insert(Collections.singletonList(search));
        return search.id;
    }

    // The list

    /** TAG-32 and 33 */
    @Test
    public void list_isAlphabetical_withTheExpensesOutsideTheTrash() {
        addExamples();
        delete(add("Gift", 100, "Éclair"));
        open("Éclair, 0 expenses", "Goa, 3 expenses", "Work, 2 expenses");
        assertEquals(string(R.string.tags),
            mActivity.<Toolbar>findViewById(R.id.toolbar).getTitle().toString());
        assertFalse(mActivity.findViewById(R.id.add).isShown());
        assertFalse(mActivity.findViewById(R.id.empty).isShown());
        add("Bus", 100, "work");
        waitForList("Éclair, 0 expenses", "Goa, 3 expenses", "Work, 3 expenses");
    }

    @Test
    public void withoutTags_saysWhereTheyAreTyped() {
        Taps.twice(mActivity.findViewById(R.id.tags));
        Screens.waitUntil(() -> mActivity.findViewById(R.id.empty) != null
            && mActivity.findViewById(R.id.empty).isShown());
        View empty = mActivity.findViewById(R.id.empty);
        assertNotNull(Taps.find(empty, string(R.string.tags_none)));
        assertNotNull(Taps.find(empty, string(R.string.tags_none_hint)));
        assertFalse(mActivity.findViewById(R.id.add).isShown());
    }

    // Renaming

    /** TAG-34 */
    @Test
    public void rename_isInTheListAndOnTheExpenses() {
        addExamples();
        open("Goa, 3 expenses", "Work, 2 expenses");
        edit("Goa");
        assertEquals(string(R.string.tags_edit), text(R.id.heading));
        assertEquals(string(R.string.tags_delete),
            view(R.id.delete).getContentDescription().toString());
        for (int part : new int[] {R.id.preview_icon, R.id.preview_dot, R.id.usual_type,
            R.id.colour_label, R.id.colours, R.id.icon_label, R.id.icons}) {
            assertFalse(view(part).isShown());
        }
        name().setText(" #ZOO  2026 ");
        view(R.id.save).performClick();
        view(R.id.save).performClick();
        waitForList("Work, 2 expenses", "ZOO 2026, 3 expenses");
        edit("ZOO 2026");
        name().setText("Zoo 2026"); // only other capitals
        view(R.id.save).performClick();
        waitForList("Work, 2 expenses", "Zoo 2026, 3 expenses");
        assertEquals(Arrays.asList("Work", "Zoo 2026"), tagsOf(mFlight));
        assertEquals(Collections.singletonList("Zoo 2026"), tagsOf(mSouvenir));
    }

    @Test
    public void namesAreChecked_andTheSheetStaysOpen() {
        addExamples();
        open("Goa, 3 expenses", "Work, 2 expenses");
        edit("Goa");
        saveWithError(" # ", string(R.string.name_missing));
        saveWithError("1234567890123456789012345678901", plural(R.plurals.title_too_long, 30));
        saveWithError("Goa, Work", string(R.string.tags_not_allowed));
        saveWithError("Goa;", string(R.string.tags_not_allowed));
        name().setText("Goa");
        assertNull(this.<TextInputLayout>view(R.id.name_layout).getError());
        view(R.id.save).performClick();
        waitForList("Goa, 3 expenses", "Work, 2 expenses");
    }

    private void saveWithError(String typed, String error) {
        name().setText(typed);
        view(R.id.save).performClick();
        TextInputLayout layout = view(R.id.name_layout);
        Screens.waitUntil(() -> layout.getError() != null);
        assertEquals(error, layout.getError().toString());
        assertTrue(view(R.id.save).isEnabled() && view(R.id.delete).isEnabled());
    }

    // Merging

    /** Example E, TAG-35 and 36 */
    @Test
    public void merge_asksFirst_andCancelKeepsWhatWasTyped() {
        addExamples();
        UUID search = addSearch("Both", "Goa", "Work");
        UUID work = tags().named("Work").id;
        open("Goa, 3 expenses", "Work, 2 expenses");
        edit("Goa");
        name().setText("work");
        view(R.id.save).performClick();
        waitForQuestion();
        assertEquals("Merge “Goa” into “Work”?", questionTitle());
        assertEquals("3 expenses, and 1 in the trash, have “Goa”. They get “Work” instead, and "
            + "“Goa” is gone. This cannot be undone.", questionText());
        assertEquals(string(R.string.tags_merge),
            question().getButton(DialogInterface.BUTTON_POSITIVE).getText().toString());
        question().getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        Screens.waitUntil(() -> !Taps.hasDialog(sheet()));
        assertEquals("work", name().getText().toString());
        assertEquals(2, tags().all().size());

        view(R.id.save).performClick();
        waitForQuestion();
        question().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        waitForList("Work, 4 expenses");
        assertEquals("“Goa” is now part of “Work”", Taps.message(mActivity));
        assertEquals(Collections.singletonList("Work"), tagsOf(mFlight));
        assertEquals(Collections.singletonList("Work"), tagsOf(mSouvenir));
        assertEquals(Collections.singleton(work), SearchContent.read(
            mDatabase.savedSearchDao().find(search).content).filter.tagIds());
    }

    /** The question is still there, and so is what it is about. */
    @Test
    public void merge_afterTheProcessEndedDuringTheQuestion() {
        addExamples();
        open("Goa, 3 expenses", "Work, 2 expenses");
        edit("Goa");
        name().setText("WORK");
        view(R.id.save).performClick();
        waitForQuestion();
        mActivity = Screens.recreate();
        assertEquals("Merge “Goa” into “Work”?", questionTitle());
        mActivity = Screens.restart();
        waitForQuestion();
        assertEquals("Merge “Goa” into “Work”?", questionTitle());
        assertEquals("WORK", name().getText().toString());
        question().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        waitForList("Work, 4 expenses");
        assertEquals("“Goa” is now part of “Work”", Taps.message(mActivity));
    }

    @Test
    public void merge_saysWhatHasTheTag() {
        add("Bus", 100, "Work", "One", "Bin");
        delete(add("Taxi", 100, "Bin"));
        delete(add("Tram", 100, "Old"));
        addRule("Unused");
        open("Bin, 1 expense", "Old, 0 expenses", "One, 1 expense", "Unused, 0 expenses",
            "Work, 1 expense");
        assertEquals("1 expense, and 1 in the trash, have “Bin”. They get “Work” instead, and "
            + "“Bin” is gone. This cannot be undone.", mergeQuestion("Bin"));
        assertEquals("1 expense in the trash has “Old”. It gets “Work” instead, and “Old” is gone. "
            + "This cannot be undone.", mergeQuestion("Old"));
        assertEquals("1 expense has “One”. It gets “Work” instead, and “One” is gone. "
            + "This cannot be undone.", mergeQuestion("One"));
        assertEquals("No expense has “Unused”. It will be gone. This cannot be undone.",
            mergeQuestion("Unused"));
    }

    private String mergeQuestion(String tag) {
        edit(tag);
        name().setText("Work");
        view(R.id.save).performClick();
        waitForQuestion();
        return closeWithText();
    }

    /** The name is free now, so the next tap on Save renames. */
    @Test
    public void merge_intoATagThatWasDeletedMeanwhile_changesNothing() {
        addExamples();
        open("Goa, 3 expenses", "Work, 2 expenses");
        edit("Goa");
        name().setText("Work");
        view(R.id.save).performClick();
        waitForQuestion();
        Await.<Boolean>result(c -> mRepository.deleteTag(tags().named("Work").id, c));
        question().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Screens.waitUntil(() -> !Taps.hasDialog(sheet()) && view(R.id.save).isEnabled());
        assertEquals("Work", name().getText().toString());
        view(R.id.save).performClick();
        waitForList("Work, 3 expenses");
    }

    // Deleting

    /** Example E, TAG-37 and 38 */
    @Test
    public void delete_asksAndSaysWhatUsesTheTag() {
        addExamples();
        addRule("Goa");
        addSearch("One", "Goa");
        addSearch("Two", "Goa", "Work");
        open("Goa, 3 expenses", "Work, 2 expenses");
        edit("Goa");
        Taps.twice(view(R.id.delete));
        waitForQuestion();
        assertEquals("Delete “Goa”?", questionTitle());
        assertEquals("3 expenses, and 1 in the trash, have this tag and will lose it. 1 recurring "
            + "expense uses it. 2 saved searches use it. No expense is deleted. This cannot be "
            + "undone.", questionText());
        question().getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        Screens.waitUntil(() -> !Taps.hasDialog(sheet()));
        assertEquals(2, tags().all().size());

        view(R.id.delete).performClick();
        waitForQuestion();
        mActivity = Screens.restart();
        waitForQuestion();
        question().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        waitForList("Work, 2 expenses");
        assertEquals(Collections.singletonList("Work"), tagsOf(mFlight));
        assertEquals(Collections.emptyList(), tagsOf(mSouvenir));
    }

    @Test
    public void delete_leavesOutWhatIsZero() {
        add("Bus", 100, "One");
        delete(add("Tram", 100, "Old"));
        addRule("Rule");
        open("Old, 0 expenses", "One, 1 expense", "Rule, 0 expenses");
        String end = " This cannot be undone.";
        assertEquals("1 expense has this tag and will lose it. No expense is deleted." + end,
            deleteQuestion("One"));
        assertEquals("1 expense in the trash has this tag and will lose it. No expense is deleted."
            + end, deleteQuestion("Old"));
        assertEquals("No expense has this tag. 1 recurring expense uses it." + end,
            deleteQuestion("Rule"));
        UUID rule = Await.value(mRepository.getRules()).get(0).rule.id;
        Await.<Boolean>result(c -> mRepository.deleteRule(rule, c));
        assertEquals("No expense has this tag." + end, deleteQuestion("Rule"));
    }

    /** The name is what matters in the question. It was cut off after two lines. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // measures text as a phone does
    public void aLongName_isWholeInTheQuestion_alsoInTheLargestFont() {
        String name = "Trip to the mountains in 2026";
        add("Hotel", 800_000, name);
        Screens.close();
        RuntimeEnvironment.setFontScale(2);
        mActivity = Screens.open();
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
        open(name + ", 1 expense");
        edit(name);
        view(R.id.delete).performClick();
        waitForQuestion();
        Screens.picture(mActivity, "tags_long_name"); // the title gets its lines before it is drawn
        Layout title = question()
            .<TextView>findViewById(androidx.appcompat.R.id.alertTitle).getLayout();
        assertEquals(0, title.getEllipsisCount(title.getLineCount() - 1));
    }

    private String deleteQuestion(String tag) {
        edit(tag);
        view(R.id.delete).performClick();
        waitForQuestion();
        return closeWithText();
    }

    // Closing

    @Test
    public void back_asksOnlyIfTheNameWasChanged() {
        addExamples();
        open("Goa, 3 expenses", "Work, 2 expenses");
        edit("Goa");
        name().setText("Goa 2026");
        ((EditorSheet) sheet()).onBack();
        waitForQuestion();
        assertEquals(string(R.string.discard_changes), questionTitle());
        question().getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        Screens.waitUntil(() -> !Taps.hasDialog(sheet()));
        name().setText("Goa");
        ((EditorSheet) sheet()).onBack();
        waitForList("Goa, 3 expenses", "Work, 2 expenses");
    }

    @Test
    public void deletedWhileTheSheetIsOpen_closesIt() {
        addExamples();
        open("Goa, 3 expenses", "Work, 2 expenses");
        edit("Goa");
        Await.<Boolean>result(c -> mRepository.deleteTag(tags().named("Goa").id, c));
        waitForList("Work, 2 expenses");
    }

    @Test
    public void aFailedChange_leavesTheSheetUsable() {
        addExamples();
        open("Goa, 3 expenses", "Work, 2 expenses");
        for (String change : new String[] {"UPDATE", "DELETE"}) {
            mDatabase.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER fail_" + change
                + " BEFORE " + change + " ON tags BEGIN SELECT RAISE(ABORT, 'test'); END");
        }
        edit("Goa");
        name().setText("Zoo");
        View save = view(R.id.save); // looking for it later would let the change finish
        save.performClick();
        assertFalse(save.isEnabled());
        Screens.waitUntil(save::isEnabled);
        name().setText("Work");
        save.performClick();
        waitForQuestion();
        question().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Screens.waitUntil(() -> !Taps.hasDialog(sheet()) && save.isEnabled());
        assertEquals("Work", name().getText().toString());
        assertEquals(Arrays.asList("Goa", "Work"), tagsOf(mFlight));
    }

    // Helpers

    private void open(String... rows) {
        Taps.twice(mActivity.findViewById(R.id.tags));
        waitForList(rows);
    }

    /** Each row as "name, detail", with no sheet above them. */
    private void waitForList(String... rows) {
        Screens.waitUntil(() -> {
            if (Screens.navigation(mActivity).getCurrentDestination().getId() != R.id.tags_screen) {
                return false;
            }
            RecyclerView list = mActivity.findViewById(R.id.list);
            if (list == null) return false;
            List<String> shown = new ArrayList<>();
            for (int i = 0; i < list.getChildCount(); i++) {
                View row = list.getChildAt(i);
                assertFalse(row.findViewById(R.id.icon).isShown()
                    || row.findViewById(R.id.dot).isShown());
                shown.add(row.<TextView>findViewById(R.id.name).getText() + ", "
                    + row.<TextView>findViewById(R.id.detail).getText());
            }
            return shown.equals(Arrays.asList(rows));
        });
    }

    private void edit(String tag) {
        Taps.rowIn(mActivity.findViewById(R.id.content), R.id.list, tag).performClick();
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        assertEquals(tag, name().getText().toString());
    }

    private void waitForQuestion() {
        Screens.waitUntil(() -> Taps.hasDialog(sheet()));
    }

    private AlertDialog question() {
        return (AlertDialog) Taps.dialogOf(sheet()).requireDialog();
    }

    private String questionText() {
        return question().<TextView>findViewById(android.R.id.message).getText().toString();
    }

    private String questionTitle() {
        return question().<TextView>findViewById(androidx.appcompat.R.id.alertTitle)
            .getText().toString();
    }

    /** What the question says; then closes it and the sheet. */
    private String closeWithText() {
        String text = questionText();
        question().getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        Screens.waitUntil(() -> !Taps.hasDialog(sheet()));
        view(R.id.cancel).performClick();
        Screens.waitUntil(() -> Screens.navigation(mActivity).getCurrentDestination().getId()
            == R.id.tags_screen);
        return text;
    }

    private Fragment sheet() {
        return Screens.screen(mActivity);
    }

    private <T extends View> T view(int id) {
        return sheet().requireView().findViewById(id);
    }

    private String text(int id) {
        return this.<TextView>view(id).getText().toString();
    }

    private EditText name() {
        return view(R.id.name);
    }

    private Tags tags() {
        return Tags.of(mDatabase.tagDao().all());
    }

    private List<String> tagsOf(UUID expense) {
        return tags().names(mDatabase.tagDao().of(expense));
    }

    private String string(@StringRes int id) {
        return mContext.getString(id);
    }

    private String plural(@PluralsRes int id, int count) {
        return mContext.getResources().getQuantityString(id, count, count);
    }
}
