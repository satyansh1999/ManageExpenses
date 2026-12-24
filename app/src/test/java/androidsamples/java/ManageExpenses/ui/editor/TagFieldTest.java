package androidsamples.java.ManageExpenses.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.logic.tags.TagInput;
import androidsamples.java.ManageExpenses.logic.tags.TagNames;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.TagSheet;
import androidsamples.java.ManageExpenses.testing.TagsData;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The field for tags by itself: typing, pasting, suggestions, limits. See {@link TagSheet}. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TagFieldTest {
    private static final String LONG = "A name that is much too long for a tag";

    @Rule public final Screens screens = new Screens();

    private TagsData mData;
    private UUID mGroup;
    private TagSheet mSheet;

    @Before
    public void prepare() {
        mData = new TagsData();
        mGroup = Screens.addGroup("Trip");
    }

    @After
    public void forget() {
        TagSheet.sForSeveral = false;
        TagSheet.sTags = new EditedTags();
        mData.database.close();
    }

    private void open(String... tags) {
        EditedTags edited = new EditedTags();
        for (String tag : tags) edited.add(TagInput.existing(mData.tag(tag).id), Tags.NONE);
        mSheet = TagSheet.open(Screens.open(), edited);
        Screens.waitUntil(() -> chosen().size() == tags.length);
    }

    /** Opens the sheet and in it the field. */
    private void openField(String... tags) {
        open(tags);
        view(tags.length == 0 ? R.id.tags : R.id.tags_add).performClick();
        Screens.settle();
    }

    private View root() {
        return mSheet.requireView();
    }

    private <T extends View> T view(int id) {
        return root().findViewById(id);
    }

    private boolean isShown(int id) {
        return view(id).isShown();
    }

    private List<String> chosen() {
        return TagSheet.chosen(root());
    }

    private String text() {
        return this.<EditText>view(R.id.tags_text).getText().toString();
    }

    private String help() {
        return String.valueOf(this.<TextInputLayout>view(R.id.tags_layout).getHelperText());
    }

    /** Null also if there is one that cannot be seen. */
    private String error() {
        CharSequence error = this.<TextInputLayout>view(R.id.tags_layout).getError();
        View line = view(com.google.android.material.R.id.textinput_error);
        return error == null || line == null || !line.isShown() ? null : error.toString();
    }

    private String string(@StringRes int id, Object... with) {
        return mSheet.getString(id, with);
    }

    private String tooLong() {
        return mSheet.getResources().getQuantityString(
            R.plurals.title_too_long, TagNames.MAX_LENGTH, TagNames.MAX_LENGTH);
    }

    private void waitForSuggestions(String... names) {
        Screens.waitUntil(() -> TagSheet.suggested(root()).equals(Arrays.asList(names)));
    }

    // What is there

    @Test
    public void withoutTags_thereIsOnlyTheChip_whichOpensTheField() {
        open();
        assertTrue(isShown(R.id.tags));
        for (int id : new int[] {R.id.tags_chosen, R.id.tags_layout, R.id.tags_scroll}) {
            assertFalse(isShown(id));
        }
        view(R.id.tags).performClick();
        Screens.settle();
        assertFalse(isShown(R.id.tags));
        assertTrue(isShown(R.id.tags_layout));
        assertTrue(view(R.id.tags_text).hasFocus());
        assertEquals(string(R.string.tags_field_help), help());
        // Once open it stays, also when another field has the cursor.
        mSheet.title().requestFocus();
        assertTrue(isShown(R.id.tags_layout));
    }

    @Test
    public void withTags_theyAreThere_andAddOpensTheField() {
        open("Work", "goa");
        assertEquals(Arrays.asList("goa", "Work"), chosen());
        assertFalse(isShown(R.id.tags));
        assertTrue(isShown(R.id.tags_add));
        assertFalse(isShown(R.id.tags_layout));
        TagSheet.tap(root(), R.id.tags_chosen, "goa");
        TagSheet.tap(root(), R.id.tags_chosen, "Work");
        assertTrue("as at the start", isShown(R.id.tags));
        assertFalse(isShown(R.id.tags_chosen));
    }

    // Ending a tag (TAG-8)

    @Test
    public void commaSemicolonAndEnter_endATag() {
        openField();
        TagSheet.type(root(), "Goa,#Work;  Fun");
        assertEquals(Arrays.asList("Goa", "Work"), chosen());
        TagSheet.pressEnter(root());
        assertEquals(Arrays.asList("Fun", "Goa", "Work"), chosen());
        assertEquals("", text());
        assertTrue(view(R.id.tags_text).hasFocus());
        TagSheet.pressEnter(root());
        assertTrue("the field stays", isShown(R.id.tags_layout));
        assertEquals("nothing is stored yet", "[]", mData.all());
    }

    /** Its Enter goes down and up, and each is reported. */
    @Test
    public void enterOnARealKeyboard_keepsTheFocus() {
        openField();
        EditText field = view(R.id.tags_text);
        TagSheet.type(root(), "Goa");
        field.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
        field.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        Screens.settle();
        assertEquals(Collections.singletonList("Goa"), chosen());
        assertTrue(field.hasFocus());
    }

    @Test
    public void pasting_makesAllTags() {
        openField();
        this.<EditText>view(R.id.tags_text).getText().append("Goa, Work; Fun\nBoat");
        assertEquals(Arrays.asList("Boat", "Fun", "Goa", "Work"), chosen());
        assertEquals("", text());
    }

    @Test
    public void commaInTheMiddle_leavesTheRest() {
        openField();
        TagSheet.type(root(), "GoaWork");
        EditText field = view(R.id.tags_text);
        field.getText().insert(3, ",");
        assertEquals(Collections.singletonList("Goa"), chosen());
        assertEquals("Work", text());
        assertEquals(0, field.getSelectionStart());
    }

    @Test
    public void theHelp_saysWhatEnterWillDo() {
        mData.add("Café");
        openField("Goa");
        TagSheet.type(root(), "cafe");
        assertEquals(string(R.string.tags_field_new, "cafe"), help());
        waitForSuggestions("Café");
        this.<EditText>view(R.id.tags_text).setText("CAFÉ");
        assertEquals(string(R.string.tags_field_existing, "Café"), help());
        this.<EditText>view(R.id.tags_text).setText("# GOA");
        assertEquals(string(R.string.tags_field_already), help());
        TagSheet.pressEnter(root());
        assertEquals("", text());
        assertEquals(Collections.singletonList("Goa"), chosen());
    }

    /** TAG-10 and TAG-3. */
    @Test
    public void typedText_isTakenAsItIs_andAnExistingTagKeepsItsSpelling() {
        mData.add("Café");
        openField();
        TagSheet.type(root(), "cafe,CAFÉ,");
        assertEquals(Arrays.asList("cafe", "Café"), chosen());
        List<TagInput> inputs = TagSheet.sTags.inputs();
        assertEquals("cafe", inputs.get(0).newName);
        assertEquals(mData.tag("Café").id, inputs.get(1).id);
    }

    // Limits (TAG-4, TAG-5, TAG-9)

    @Test
    public void tooLong_isSaidWhileTyping_andNothingIsCut() {
        openField();
        TagSheet.type(root(), LONG);
        assertEquals(tooLong(), error());
        TagSheet.type(root(), ",");
        assertEquals(LONG, text());
        assertEquals(tooLong(), error());
        assertFalse(mSheet.field.finish());
        assertEquals(LONG, text());
        assertTrue(chosen().isEmpty());
        this.<EditText>view(R.id.tags_text).setText("Short");
        assertNull(error());
        assertTrue(mSheet.field.finish());
        assertEquals(Collections.singletonList("Short"), chosen());
    }

    @Test
    public void theEleventh_staysInTheField() {
        openField();
        this.<EditText>view(R.id.tags_text).getText().append("1,2,3,4,5,6,7,8,9,10,11,");
        assertEquals(10, chosen().size());
        assertEquals("11", text());
        assertEquals(string(R.string.tags_too_many, 10), error());
        assertFalse(mSheet.field.finish());
        assertEquals(string(R.string.tags_too_many, 10), error());
        TagSheet.tap(root(), R.id.tags_chosen, "1");
        assertNull(error());
        assertTrue(mSheet.field.finish());
        assertTrue(chosen().contains("11"));
    }

    /** From a file. They stay, and one more is possible only below ten. */
    @Test
    public void moreThanTen_stay() {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 12; i++) ids.add(mData.add("t" + i).id);
        EditedTags tags = new EditedTags();
        tags.start(ids);
        mSheet = TagSheet.open(Screens.open(), tags);
        Screens.waitUntil(() -> chosen().size() == 12);
        assertTrue(mSheet.field.finish());
        assertEquals(12, tags.inputs().size());
        tags.open();
        mSheet.field.show();
        TagSheet.type(root(), "x,");
        assertEquals(12, chosen().size());
        assertEquals("x", text());
    }

    // Suggestions

    @Test
    public void suggestions_followTheTitleAndTheText_andOneTapAddsOne() {
        LocalDateTime day = LocalDateTime.now().minusDays(5);
        mData.expense(mGroup, "Taxi", day.minusDays(9), "Goa", "Work");
        mData.expense(mGroup, "Tea", day, "Office");
        mData.add("Gone by");
        open();
        mSheet.title().setText("taxi");
        view(R.id.tags).performClick();
        waitForSuggestions("Goa", "Work", "Office");
        TagSheet.type(root(), "o");
        waitForSuggestions("Office", "Goa", "Work", "Gone by");
        TagSheet.tap(root(), R.id.tags_suggestions, "Goa");
        assertEquals(Collections.singletonList("Goa"), chosen());
        assertEquals("", text());
        assertTrue(view(R.id.tags_text).hasFocus());
        waitForSuggestions("Work", "Office");
        // Only while the field is in use.
        mSheet.title().requestFocus();
        assertFalse(isShown(R.id.tags_scroll));
    }

    @Test
    public void aSlip_canBeTakenBackWithOneTap_alsoOfANewTag() {
        openField();
        TagSheet.type(root(), "Goa,");
        TagSheet.tap(root(), R.id.tags_chosen, "Goa");
        assertTrue(chosen().isEmpty());
        waitForSuggestions("Goa");
        TagSheet.tap(root(), R.id.tags_suggestions, "Goa");
        assertEquals(Collections.singletonList("Goa"), chosen());
    }

    // Its state

    @Test
    public void unfinishedText_isAChange_andSurvives() {
        openField("Goa");
        assertFalse("opening is none", mSheet.isChanged());
        TagSheet.type(root(), "Wor");
        assertTrue(mSheet.isChanged());
        assertTrue(mSheet.changes > 0);
        EditedTags restored = new EditedTags(TagSheet.sTags.toBundle());
        assertEquals("Wor", restored.text());
        assertTrue(restored.isOpen());
        assertEquals(TagSheet.sTags.content(), restored.content());

        MainActivity activity = Screens.recreate();
        mSheet = (TagSheet) Screens.screen(activity);
        Screens.waitUntil(() -> chosen().equals(Collections.singletonList("Goa")));
        assertEquals("Wor", text());
        assertTrue(view(R.id.tags_text).hasFocus());
        assertTrue(mSheet.isChanged());
    }

    @Test
    public void stateOfAnOlderVersion_isNone() {
        assertTrue(new EditedTags(null).isEmpty());
        assertTrue(new EditedTags(new Bundle()).isEmpty());
    }

    /** TAG-13: it is gone, and does not count. */
    @Test
    public void aTagDeletedMeanwhile_disappears() {
        open("Goa", "Work");
        mData.database.tagDao().delete(mData.tag("Goa").id);
        Screens.waitUntil(() -> chosen().equals(Collections.singletonList("Work")));
    }

    @Test
    public void anotherExpense_hasItsOwn() {
        openField("Goa");
        TagSheet.type(root(), "Wor");
        EditedTags other = new EditedTags();
        EditedTags first = TagSheet.sTags;
        mSheet.field.show(other);
        assertTrue(chosen().isEmpty());
        assertTrue(isShown(R.id.tags));
        assertEquals("", text());
        mSheet.field.show(first);
        assertEquals("Wor", text());
        assertEquals(Collections.singletonList("Goa"), chosen());
        assertTrue(other.isEmpty());
    }

    // For the screen reader

    @Test
    public void everythingSaysWhatItDoes() {
        mData.expense(mGroup, "Tea", LocalDateTime.now().minusDays(1), "Work");
        openField("Goa");
        View chip = this.<ViewGroup>view(R.id.tags_chosen).getChildAt(0);
        AccessibilityNodeInfo info = chip.createAccessibilityNodeInfo();
        assertEquals(string(R.string.tags_chip, "Goa"), info.getContentDescription().toString());
        assertFalse(info.isSelected());
        CharSequence label = null;
        for (AccessibilityNodeInfo.AccessibilityAction action : info.getActionList()) {
            if (action.getId() == AccessibilityNodeInfo.ACTION_CLICK) label = action.getLabel();
        }
        assertEquals(string(R.string.tags_chip_remove), String.valueOf(label));
        assertEquals(string(R.string.tags_field), view(R.id.tags_add).getContentDescription());
        waitForSuggestions("Work");
        assertEquals(string(R.string.tags_suggestion, "Work"),
            this.<ViewGroup>view(R.id.tags_suggestions).getChildAt(0)
                .getContentDescription());
        TextView help = view(com.google.android.material.R.id.textinput_helper_text);
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, help.getAccessibilityLiveRegion());
    }

    // Pictures

    @Test
    public void pictures() {
        String[] looks = {"light", "dark", "font", "side", "side_font"};
        for (String look : looks) {
            Screens.use(ColourTheme.NAVY, look.equals("dark")
                ? ThemePrefs.Mode.DARK : ThemePrefs.Mode.LIGHT);
            RuntimeEnvironment.setFontScale(look.endsWith("font") ? 2 : 1);
            RuntimeEnvironment.setQualifiers(
                look.startsWith("side") ? Screens.LANDSCAPE : Screens.PHONE);
            if (look.equals("light")) {
                for (String tag : new String[] {"Goa 2026", "Work", "Office party", "Paid back"}) {
                    mData.expense(mGroup, "x", LocalDateTime.now().minusDays(1), tag);
                }
            }
            openField("Goa 2026", "Reimbursed by the insurance");
            waitForSuggestions("Office party", "Paid back", "Work");
            picture(look + "_open");
            TagSheet.type(root(), LONG);
            picture(look + "_error");
            Screens.close();
        }
    }

    private void picture(String name) {
        Screens.picture((MainActivity) mSheet.requireActivity(), "tag_field_" + name);
    }
}
