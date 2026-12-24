package androidsamples.java.ManageExpenses.ui.recurring;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.RecurringItem;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.logic.tags.TagInput;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.TagSheet;
import androidsamples.java.ManageExpenses.testing.TagsData;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The tags of a recurring expense in its editor. RecurringTagsTest has what they do afterwards. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RecurringTagsScreenTest {
    @Rule public final Screens screens = new Screens();

    private final LocalDate mToday = LocalDate.now();
    private TagsData mData;
    private UUID mTrip;
    private MainActivity mActivity;

    @Before
    public void openApp() {
        NoWork.start(ApplicationProvider.getApplicationContext());
        mData = new TagsData();
        mTrip = Screens.addGroup("Goa trip");
        mActivity = Screens.open();
    }

    @Test
    public void aNewRule_andItsFirstExpense_haveTheTags() {
        openNew();
        type(R.id.title, "Coffee");
        type(R.id.amount, "3");
        click(R.id.tags);
        TagSheet.type(root(), "Fun,Wo");
        mActivity = Screens.restart();
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        assertEquals(Collections.singletonList("Fun"), TagSheet.chosen(root()));
        assertEquals("Wo", ((TextView) view(R.id.tags_text)).getText().toString());
        assertEquals("[]", mData.all());
        save();
        assertEquals("[Fun, Wo]", mData.ofRule(rule().id));
        UUID month = Await.value(ExpenseRepository.getInstance().getGroups(),
            groups -> groups.size() == 2).stream().filter(ExpenseGroup::isMonth)
            .findFirst().get().id;
        List<Expense> added = Await.value(ExpenseRepository.getInstance().getExpenses(month));
        assertEquals(1, added.size());
        assertEquals("[Fun, Wo]", mData.of(added.get(0).id));
    }

    @Test
    public void editing_showsAndChangesThem() {
        RecurringRule rule = RecurringRule.create("Rent", 1_200_00, null, null, null, mTrip,
            RecurringRule.Unit.MONTH, 1, mToday.plusDays(3), null);
        Await.<RecurringResult>result(done -> ExpenseRepository.getInstance().addRule(
            rule, TagInput.existing(List.of(mData.add("Goa").id, mData.add("Work").id)), done));
        openRule(rule.id);
        assertEquals(Arrays.asList("Goa", "Work"), TagSheet.chosen(root()));
        assertFalse(((EditorSheet) screen()).isChanged());
        TagSheet.tap(root(), R.id.tags_chosen, "Work");
        assertTrue(((EditorSheet) screen()).isChanged());
        click(R.id.tags_add);
        TagSheet.type(root(), "a name that is longer than thirty characters");
        click(R.id.save);
        assertNotNull(((TextInputLayout) view(R.id.tags_layout)).getError());
        assertEquals("[Goa, Work]", mData.ofRule(rule.id));
        type(R.id.tags_text, "Home");
        save();
        assertEquals("[Goa, Home]", mData.ofRule(rule.id));
    }

    /** TAG-24: those that are saved, not those that are typed in the editor below. */
    @Test
    public void repeat_takesOverTheSavedTags() {
        UUID id = mData.expense(mTrip, "Rent", mToday.atTime(8, 0), "Goa");
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        Screens.waitUntil(() -> screen() instanceof ExpenseEditorFragment
            && view(R.id.save).isEnabled());
        click(R.id.tags_add);
        TagSheet.type(root(), "Fun,");
        click(R.id.repeat);
        Fragment editor = Taps.dialogOf(screen());
        View save = editor.requireView().findViewById(R.id.save);
        Screens.waitUntil(save::isEnabled);
        assertEquals(Collections.singletonList("Goa"), TagSheet.chosen(editor.requireView()));
        save.performClick();
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
        assertEquals("[Goa]", mData.ofRule(rule().id));
        assertEquals("[Goa]", mData.of(id));
        assertEquals(Arrays.asList("Fun", "Goa"), TagSheet.chosen(root()));
    }

    @Test
    public void pictures() {
        for (String look : new String[] {"light", "dark", "font", "side"}) {
            Screens.close();
            Screens.use(ColourTheme.NAVY,
                look.equals("dark") ? ThemePrefs.Mode.DARK : ThemePrefs.Mode.LIGHT);
            RuntimeEnvironment.setFontScale(look.equals("font") ? 2 : 1);
            RuntimeEnvironment.setQualifiers(
                look.equals("side") ? Screens.LANDSCAPE : Screens.PHONE);
            mActivity = Screens.open();
            openNew();
            Screens.picture(mActivity, "tag_recurring_" + look + "_none");
            click(R.id.tags);
            TagSheet.type(root(), "Goa 2026,Work,Fun");
            Screens.picture(mActivity, "tag_recurring_" + look + "_open");
        }
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View root() {
        return screen().requireView();
    }

    private View view(int id) {
        return root().findViewById(id);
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

    private void openNew() {
        openRule(null);
    }

    private void openRule(UUID id) {
        Ui.navigate(screen(), NavGraphDirections.openSettings());
        Screens.settle();
        mActivity.findViewById(R.id.recurring).performClick();
        Screens.waitUntil(() -> screen() instanceof RecurringFragment);
        Ui.navigate(screen(), RecurringFragmentDirections.editRule().setRuleId(id));
        Screens.waitUntil(() -> screen() instanceof RecurringEditorFragment
            && screen().getView() != null && view(R.id.save).isEnabled());
        Screens.settle();
    }

    private void save() {
        click(R.id.save);
        Screens.waitUntil(() -> !(screen() instanceof RecurringEditorFragment));
    }

    private RecurringRule rule() {
        List<RecurringItem> rules = Await.value(ExpenseRepository.getInstance().getRules());
        assertEquals(1, rules.size());
        return rules.get(0).rule;
    }
}
