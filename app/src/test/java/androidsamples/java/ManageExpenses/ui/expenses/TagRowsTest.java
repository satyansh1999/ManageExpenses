package androidsamples.java.ManageExpenses.ui.expenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Typeface;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.TextView;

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
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.TagResult;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.TagsData;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The tags in the rows of a group and of Search. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TagRowsTest {
    @Rule public final Screens screens = new Screens();

    private TagsData mData;
    private UUID mTrip;
    private MainActivity mActivity;

    @Before
    public void addExpenses() {
        mData = new TagsData();
        mTrip = Screens.addGroup("Goa trip");
        LocalDateTime day = LocalDateTime.of(2026, 2, 14, 12, 30);
        mData.expense(mTrip, "Lunch", day);
        mData.expense(mTrip, "Taxi", day.minusDays(1), "Work", "Goa 2026");
        mData.expense(mTrip, "Hotel", day.minusDays(2), "Goa 2026", "Office party in December",
            "Reimbursed by the insurance", "Work");
        mData.expense(mTrip, "Gift", day.minusDays(3), "Birthday of a very good friend");
    }

    private void openGroup() {
        mActivity = Screens.open();
        Ui.navigate(Screens.screen(mActivity),
            GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
        Screens.waitUntil(() -> mActivity.findViewById(R.id.list) != null
            && Screens.screen(mActivity) instanceof ExpensesFragment);
        Screens.waitUntil(() -> tagsOf("Taxi").isShown());
    }

    private void openSearch(String text) {
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_search, null);
        Screens.settle();
        ((TextView) mActivity.findViewById(R.id.text)).setText(text);
        Screens.settle();
    }

    private View row(String title) {
        Screens.settle();
        return Taps.rowIn(mActivity.getWindow().getDecorView(), R.id.list, title);
    }

    private TextView tagsOf(String title) {
        return row(title).findViewById(R.id.tags);
    }

    /** TAG-18 */
    @Test
    public void rows_showTheTags_andRowsWithoutTagsAreAsBefore() {
        openGroup();
        assertEquals("Goa 2026, Work", tagsOf("Taxi").getText().toString());
        assertEquals(mActivity.getString(R.string.tags_names, "Goa 2026, Work"),
            tagsOf("Taxi").getContentDescription().toString());
        assertEquals(View.GONE, row("Lunch").findViewById(R.id.tags_line).getVisibility());
        String many = tagsOf("Hotel").getText().toString();
        assertTrue(many, many.startsWith("Goa 2026") && many.matches(".* \\+[1-3]"));
        assertEquals(1, tagsOf("Hotel").getLineCount());
        assertEquals("all of them", mActivity.getString(R.string.tags_names,
                "Goa 2026, Office party in December, Reimbursed by the insurance, Work"),
            tagsOf("Hotel").getContentDescription().toString());
    }

    @Test
    public void aNewName_isShownAtOnce() {
        openGroup();
        Await.<TagResult>result(done -> ExpenseRepository.getInstance()
            .renameTag(mData.tag("Work").id, "Office", done));
        Screens.waitUntil(
            () -> tagsOf("Taxi").getText().toString().equals("Goa 2026, Office"));
        Await.<Boolean>result(done -> ExpenseRepository.getInstance()
            .deleteTag(mData.tag("Goa 2026").id, done));
        Screens.waitUntil(() -> tagsOf("Taxi").getText().toString().equals("Office"));
    }

    /** FIL-2, as far as the row goes: the search itself does not know tags on this branch. */
    @Test
    public void inSearch_theFoundTagIsFirst_andMarked() {
        ExpenseItem item = Await.value(ExpenseRepository.getInstance().getExpenseItems(mTrip))
            .stream().filter(i -> i.expense.title.equals("Taxi")).findFirst().get();
        openGroup();
        androidsamples.java.ManageExpenses.databinding.ItemExpenseBinding row =
            androidsamples.java.ManageExpenses.databinding.ItemExpenseBinding.inflate(
                mActivity.getLayoutInflater());
        ExpenseAdapter.showContent(row, item, ExpenseAdapter.Lines.WITH_GROUP, "#wor",
            Tags.of(mData.database.tagDao().all()));
        Screens.picture(row.getRoot(), 360, "tag_rows_found");
        Spanned text = (Spanned) row.tags.getText();
        assertEquals("Work, Goa 2026", text.toString());
        StyleSpan[] bold = text.getSpans(0, text.length(), StyleSpan.class);
        assertEquals(1, bold.length);
        assertEquals(Typeface.BOLD, bold[0].getStyle());
        assertEquals(0, text.getSpanStart(bold[0]));
        assertEquals(3, text.getSpanEnd(bold[0]));
    }

    @Test
    public void pictures() {
        for (String look : new String[] {"light", "dark", "font", "side"}) {
            Screens.close();
            RuntimeEnvironment.setFontScale(look.equals("font") ? 2 : 1);
            RuntimeEnvironment.setQualifiers(
                look.equals("side") ? Screens.LANDSCAPE : Screens.PHONE);
            Screens.use(ColourTheme.NAVY,
                look.equals("dark") ? ThemePrefs.Mode.DARK : ThemePrefs.Mode.LIGHT);
            openGroup();
            row("Taxi").performLongClick();
            Screens.settle();
            Screens.picture(mActivity, "tag_rows_" + look + "_group");
            Screens.close();
            openSearch("");
            Screens.picture(mActivity, "tag_rows_" + look + "_search");
        }
    }
}
