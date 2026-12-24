package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.XmlResourceParser;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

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
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowToast;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.TitleSuggestion;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.data.repository.LabelResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.logic.tags.TagInput;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.QuickAddFragment;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Adding an expense over the launcher, with the app lock off and on. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class QuickAddTest {
    @Rule public final Screens screens = new Screens();

    private final YearMonth mMonth = YearMonth.now();
    private final LocalDate mToday = LocalDate.now();
    private ExpenseRepository mRepository;
    private ActivityController<QuickAddActivity> mActivity;

    @Before
    public void setUp() {
        LockTests.startProcess(new FakeSecurityClock());
        mRepository = ExpenseRepository.getInstance();
    }

    @After
    public void close() {
        if (mActivity != null) mActivity.close();
    }

    // Without the lock

    @Test
    public void savesOnce_intoTheGroupOfThisMonth_whichIsAdded() {
        open();
        type(R.id.title, " Tea ");
        view(R.id.amount).requestFocus();
        assertEquals(View.VISIBLE, view(R.id.keys).getVisibility());
        ((EditText) view(R.id.amount)).append("10");
        view(R.id.key_plus).performClick();
        ((EditText) view(R.id.amount)).append("5");
        view(R.id.category).performClick();
        Taps.pick(sheet(), "Food");
        Screens.settle();
        assertEquals("Type: Need", text(R.id.type));
        assertEquals("Group: " + Months.format(mMonth), text(R.id.group));
        Taps.twice(view(R.id.save));
        waitForTheEnd();
        assertEquals("Expense added to " + Months.format(mMonth), ShadowToast.getTextOfLatestToast());
        assertEquals(1, groups().size());
        assertEquals(mMonth, groups().get(0).month);
        Expense expense = only(groups().get(0).id);
        assertEquals("Tea", expense.title);
        assertEquals(1_500, expense.amountMinor);
        assertEquals(BuiltInLabels.CATEGORIES.get(0).id, expense.categoryId);
        assertEquals(mToday, expense.date.toLocalDate());
    }

    @Test
    public void rotationAndProcessDeath_keepEverything() {
        UUID trip = Screens.addGroup("Goa trip");
        open();
        type(R.id.title, "Tea");
        type(R.id.amount, "1+2");
        view(R.id.category).performClick();
        Taps.pick(sheet(), "Travel");
        chooseGroup("Goa trip");
        Taps.pickDate(sheet(), view(R.id.date), mToday.minusDays(40));
        String date = text(R.id.date);
        mActivity.recreate();
        assertFalse(mActivity.get().isFinishing());
        assertKept(date);

        // Android ends the process while another app is in front.
        ActivityController<QuickAddActivity> before = mActivity;
        mActivity = Screens.restart(before, QuickAddActivity.class,
            () -> assertFalse(before.get().isFinishing()));
        assertKept(date);
        Taps.twice(view(R.id.save));
        waitForTheEnd();
        assertEquals(mToday.minusDays(40), only(trip).date.toLocalDate());
    }

    private void assertKept(String date) {
        assertEquals("Tea", text(R.id.title));
        assertEquals("1+2", text(R.id.amount));
        assertEquals(date, text(R.id.date));
        Screens.waitUntil(() -> text(R.id.category).equals("Category: Travel")
            && text(R.id.group).equals("Group: Goa trip"));
    }

    @Test
    public void theGroupFollowsTheDate_andTheDateTheGroup() {
        YearMonth old = mMonth.minusMonths(2);
        Await.<GroupResult>result(done -> mRepository.addMonthGroup(old, done));
        open();
        chooseGroup(Months.format(old));
        assertEquals(format(old.atEndOfMonth()), text(R.id.date));
        // Back to the month of the date, which is today's again.
        view(R.id.group).performClick();
        Taps.pick(sheet(),
            mActivity.get().getString(R.string.group_of_date, Months.format(old)));
        Screens.waitUntil(() -> text(R.id.group).equals("Group: " + Months.format(mMonth)));
        assertEquals(format(mToday), text(R.id.date));
        // A date chosen by hand stays.
        LocalDate day = mMonth.minusMonths(1).atDay(3);
        Taps.pickDate(sheet(), view(R.id.date), day);
        assertEquals("Group: " + Months.format(mMonth.minusMonths(1)), text(R.id.group));
        chooseGroup(Months.format(old));
        assertEquals(format(day), text(R.id.date));
    }

    @Test
    public void theCurrentTrip_isOffered() {
        UUID trip = addTrip("Goa trip");
        open();
        Screens.waitUntil(() -> view(R.id.trip).isShown());
        assertEquals("Group: " + Months.format(mMonth), text(R.id.group));
        assertEquals("Goa trip", ((TextView) view(R.id.trip)).getText().toString());
        type(R.id.title, "Boat");
        type(R.id.amount, "2");
        view(R.id.trip).performClick();
        // At once, while the group is still being read. If it is there already, this saves.
        view(R.id.save).performClick();
        Screens.waitUntil(() -> mActivity.get().isFinishing()
            || text(R.id.group).equals("Group: Goa trip"));
        if (!mActivity.get().isFinishing()) {
            assertFalse(view(R.id.trip).isShown());
            view(R.id.save).performClick();
        }
        waitForTheEnd();
        assertEquals("Boat", only(trip).title);
        assertEquals(1, groups().size());
    }

    private UUID addTrip(String name) {
        return Await.<GroupResult>result(done -> mRepository.addCustomGroup(
            name, mToday.minusDays(2), mToday.plusDays(2), done)).group.id;
    }

    @Test
    public void earlierTitles_areSuggested() {
        addExpense("Lunch at the beach", 12_500);
        open();
        type(R.id.title, "Lun");
        ViewGroup suggestions = (ViewGroup) view(R.id.suggestions);
        Screens.waitUntil(() -> suggestions.getChildCount() == 1);
        suggestions.getChildAt(0).performClick();
        assertEquals("Lunch at the beach", text(R.id.title));
        assertEquals("125.00", text(R.id.amount));
    }

    @Test
    public void whatIsMissing_isSaid() {
        open();
        view(R.id.save).performClick();
        Screens.settle();
        assertEquals("Enter a title", error(R.id.title_layout));
        assertEquals("Enter an amount", error(R.id.amount_layout));
        assertTrue(groups().isEmpty());
        assertTrue(view(R.id.save).isEnabled());
    }

    @Test
    public void aGroupDeletedInTheMeantime_givesWayToTheMonth() {
        UUID trip = Screens.addGroup("Goa trip");
        open();
        type(R.id.title, "Tea");
        type(R.id.amount, "2");
        chooseGroup("Goa trip");
        Await.<UndoToken>result(done -> mRepository.deleteGroup(trip, done));
        Screens.waitUntil(() -> view(R.id.error).getVisibility() == View.VISIBLE);
        assertEquals("Group: " + Months.format(mMonth), text(R.id.group));
        view(R.id.save).performClick();
        waitForTheEnd();
        assertEquals("Tea", only(groups().get(0).id).title);
    }

    @Test
    public void cancelAndBack_endTheActivity_aRotationDoesNot() {
        open();
        mActivity.recreate();
        assertFalse(mActivity.get().isFinishing());
        view(R.id.cancel).performClick();
        waitForTheEnd();
        open();
        sheetDialog().requireDialog().onBackPressed();
        waitForTheEnd();
        assertTrue(groups().isEmpty());
    }

    @Test
    public void tappedAgain_keepsWhatIsTyped() {
        open();
        type(R.id.title, "Tea");
        mActivity.newIntent(new Intent());
        assertEquals("Tea", text(R.id.title));
        assertEquals(1, fragments().size());
        type(R.id.title, "");
        mActivity.newIntent(new Intent());
        assertEquals(format(mToday), text(R.id.date));
    }

    // With the lock

    @Test
    public void withTheLock_nothingOfTheAppIsShown() {
        Category own = new Category(UUID.randomUUID(), "Secret hobby", "star", "red", null, 50);
        addExpense("Lunch at the beach", 12_500);
        Await.<LabelResult>result(done -> mRepository.addCategory(
            own.name, own.icon, own.colour, null, done));
        addTrip("Goa trip"); // the user is on it
        LockTests.turnOn();
        open();
        assertFalse(LockTests.isCovered(mActivity.get()));
        assertTrue(LockTests.isSecure(mActivity.get().getWindow()));
        assertTrue(LockTests.isSecure(sheetDialog().requireDialog().getWindow()));

        view(R.id.title).requestFocus();
        type(R.id.title, "Lun");
        // The repository answers in order, so a suggestion would be there by now.
        Await.<List<TitleSuggestion>>result(done -> mRepository.suggestTitles("Lun", 5, done));
        assertEquals(0, ((ViewGroup) view(R.id.suggestions)).getChildCount());
        assertEquals(View.GONE, view(R.id.suggestions_card).getVisibility());
        assertEquals(View.GONE, view(R.id.group).getVisibility());
        assertEquals(View.GONE, view(R.id.trip).getVisibility());
        assertEquals(mActivity.get().getString(R.string.group_of_date_hint, Months.format(mMonth)),
            text(R.id.group_hint));

        view(R.id.category).performClick();
        RecyclerView choices = Taps.dialogOf(sheet()).requireView().findViewById(R.id.choices);
        // "Not set" and the built-in ones.
        Screens.waitUntil(() -> choices.getAdapter().getItemCount() > 1);
        assertEquals(BuiltInLabels.CATEGORIES.size() + 1, choices.getAdapter().getItemCount());
        assertNull(Taps.find(choices, "Secret hobby"));
        Taps.pick(sheet(), "Food");

        type(R.id.amount, "3");
        Taps.twice(view(R.id.save));
        waitForTheEnd();
        assertEquals("Expense added", ShadowToast.getTextOfLatestToast());
        assertNull(shadowOf(mActivity.get()).getNextStartedActivity());
        assertTrue(AppLock.isLocked());
    }

    /** TAG-25: with the lock off and on. */
    @Test
    public void nothingIsSaidAboutTags() {
        Await.<Boolean>result(done -> mRepository.addExpense(new Expense(UUID.randomUUID(),
                Screens.addGroup("Goa trip"), "Taxi", mToday.atTime(8, 0), 100),
            new ArrayList<>(), List.of(TagInput.named("Secret hobby")), done));
        open();
        type(R.id.title, "Taxi");
        view(R.id.amount).requestFocus();
        assertNoTags(sheet().requireView());
        mActivity.close();
        LockTests.turnOn();
        open();
        type(R.id.title, "Taxi");
        assertNoTags(sheet().requireView());
    }

    /** Also not in views that are gone. */
    private void assertNoTags(View view) {
        for (Object text : new Object[] {view.getContentDescription(), view.getTooltipText(),
            view instanceof TextView ? ((TextView) view).getText() : null,
            view instanceof TextView ? ((TextView) view).getHint() : null,
            view instanceof TextInputLayout ? ((TextInputLayout) view).getHint() : null,
            view instanceof TextInputLayout ? ((TextInputLayout) view).getHelperText() : null,
            view.getId() == View.NO_ID ? null : view.getResources().getResourceName(view.getId())}) {
            if (text == null) continue;
            String said = text.toString().substring(text.toString().indexOf('/') + 1);
            assertFalse(said, said.toLowerCase(java.util.Locale.ROOT).matches(
                "(.*[^a-z])?tags?([^a-z].*)?|.*secret hobby.*"));
        }
        if (!(view instanceof ViewGroup)) return;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            assertNoTags(((ViewGroup) view).getChildAt(i));
        }
    }

    @Test
    public void withTheLock_labelsWithOtherNames_areLeftOut() {
        Category food = BuiltInLabels.CATEGORIES.get(0);
        Await.<LabelResult>result(done -> mRepository.updateCategory(new Category(food.id,
            "Diet for my illness", food.icon, food.colour, food.usualTypeId, 0), done));
        List<Category> stored = Await.value(mRepository.getCategories());
        assertEquals(BuiltInLabels.CATEGORIES.size() - 1, BuiltInLabels.unchanged(stored).size());
        for (Category c : BuiltInLabels.unchanged(stored)) assertNotEquals(food.id, c.id);
    }

    @Test
    public void turningTheLockOn_closesAnOpenSheet() {
        open();
        type(R.id.title, "Tea");
        LockTests.turnOn();
        assertTrue(mActivity.get().isFinishing());
    }

    @Test
    public void whatWasOpenBeforeTheLock_doesNotComeBack() {
        Screens.addGroup("Goa trip");
        open();
        type(R.id.title, "Old secret");
        chooseGroup("Goa trip");
        mActivity = Screens.restart(mActivity, QuickAddActivity.class, LockTests::turnOn);
        assertEquals("", text(R.id.title));
        assertEquals(1, fragments().size());
        assertEquals(View.GONE, view(R.id.group).getVisibility());
        type(R.id.title, "Tea");
        mActivity.recreate();
        assertEquals("Tea", text(R.id.title));
    }

    @Test
    public void theAppBehindIt_staysLocked() {
        LockTests.turnOn();
        open();
        ActivityController<MainActivity> app = Robolectric.buildActivity(MainActivity.class).setup();
        assertTrue(LockTests.isCovered(app.get()));
        app.close();
    }

    // Manifest

    @Test
    public void itRunsInATaskOfItsOwn_andOnlyThisAppCanOpenIt() throws Exception {
        ActivityInfo info = ApplicationProvider.getApplicationContext().getPackageManager()
            .getActivityInfo(new ComponentName(ApplicationProvider.getApplicationContext(),
                QuickAddActivity.class), PackageManager.GET_META_DATA);
        assertFalse(info.exported);
        assertNull(info.taskAffinity);
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, info.launchMode);
        assertTrue((info.flags & ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS) != 0);
    }

    @Test
    public void theShortcut_opensIt() throws Exception {
        String android = "http://schemas.android.com/apk/res/android";
        XmlResourceParser xml = ApplicationProvider.getApplicationContext().getResources()
            .getXml(R.xml.shortcuts);
        String target = null;
        while (xml.next() != XmlResourceParser.END_DOCUMENT) {
            if (xml.getEventType() == XmlResourceParser.START_TAG && xml.getName().equals("intent")) {
                target = xml.getAttributeValue(android, "targetPackage") + " "
                    + xml.getAttributeValue(android, "targetClass");
            }
        }
        assertEquals(ApplicationProvider.getApplicationContext().getPackageName() + " "
            + QuickAddActivity.class.getName(), target);
    }

    // Pictures

    @Test
    public void pictures() {
        for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
            ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
            Screens.use(ColourTheme.NAVY, mode);
            picture("quick_add_" + mode.key);
        }
        Screens.use(ColourTheme.NAVY, ThemePrefs.Mode.LIGHT);
        RuntimeEnvironment.setFontScale(2);
        picture("quick_add_font2");
        RuntimeEnvironment.setFontScale(1);
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        picture("quick_add_land");
        RuntimeEnvironment.setQualifiers(Screens.PHONE);
        LockTests.turnOn();
        picture("quick_add_locked");
    }

    private void picture(String name) {
        open();
        view(R.id.amount).requestFocus();
        type(R.id.amount, "12+3");
        Screens.picture(mActivity.get(), name);
        mActivity.close();
        mActivity = null;
    }

    // Helpers

    private void open() {
        mActivity = Robolectric.buildActivity(QuickAddActivity.class).setup();
        Screens.showBars(mActivity.get(), 0);
    }

    private List<Fragment> fragments() {
        Screens.settle();
        return mActivity.get().getSupportFragmentManager().getFragments();
    }

    private QuickAddFragment sheetDialog() {
        return (QuickAddFragment) fragments().get(0);
    }

    private Fragment sheet() {
        return sheetDialog();
    }

    private View view(int id) {
        return sheet().requireView().findViewById(id);
    }

    private String text(int id) {
        return Screens.textOf(view(id));
    }

    private void type(int field, String text) {
        ((EditText) view(field)).setText(text);
        Screens.settle();
    }

    private String error(int layout) {
        CharSequence text = ((TextInputLayout) view(layout)).getError();
        return text == null ? null : text.toString();
    }

    private void chooseGroup(String name) {
        view(R.id.group).performClick();
        Taps.pick(sheet(), name);
        Screens.waitUntil(() -> text(R.id.group).equals("Group: " + name));
    }

    private void waitForTheEnd() {
        Screens.waitUntil(() -> mActivity.get().isFinishing());
    }

    private String format(LocalDate date) {
        return Ui.formatDate(mActivity.get(), date.atStartOfDay());
    }

    private void addExpense(String title, long amount) {
        Await.<ExpenseGroup>result(done -> mRepository.addExpenseToMonth(new Expense(
            UUID.randomUUID(), UUID.randomUUID(), title, mToday.atTime(9, 0), amount),
            new ArrayList<>(), done));
    }

    private List<ExpenseGroup> groups() {
        return Await.value(mRepository.getGroups());
    }

    private Expense only(UUID group) {
        List<Expense> expenses = Await.value(mRepository.getExpenses(group));
        assertEquals(1, expenses.size());
        return expenses.get(0);
    }
}
