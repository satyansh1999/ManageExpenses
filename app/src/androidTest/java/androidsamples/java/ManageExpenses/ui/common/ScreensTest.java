package androidsamples.java.ManageExpenses.ui.common;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.longClick;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withParent;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.espresso.matcher.ViewMatchers.Visibility;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.hamcrest.Matcher;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;

/**
 * Drives the real app, with its real database, through bugs that v4 had. WARNING: deletes all data
 * of the installed app. {@code recreate()} does to the screens what a rotation does.
 */
@RunWith(AndroidJUnit4.class)
public class ScreensTest {
    private static final LocalDateTime DATE = LocalDateTime.of(2020, 3, 10, 13, 45, 20);

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private ActivityScenario<MainActivity> mScenario;
    private UUID mTrip;

    @Before
    public void startWithOneGroup() {
        mRepository.deleteAll(undo -> {});
        await(mRepository.getGroups(), List::isEmpty);
        mRepository.addCustomGroup("Trip", null, null, added -> {});
        mTrip = await(mRepository.getGroups(), groups -> groups.size() == 1).get(0).id;
        mScenario = ActivityScenario.launch(MainActivity.class);
    }

    @After
    public void close() {
        mScenario.close();
        mRepository.deleteAll(undo -> {});
    }

    // Double taps

    @Test
    public void doubleTapOnGroup_opensItOnce() {
        waitFor(withText("Trip"));
        onView(rowWith("Trip")).perform(tap(2));
        waitFor(withId(R.id.sort));
        onView(withContentDescription("Navigate up")).perform(tap(1));
        waitFor(withId(R.id.group_total)); // only the home screen has it
    }

    @Test
    public void doubleTapOnAddAndDate_opensOneOfEach() {
        openTrip();
        onView(withId(R.id.add)).perform(tap(2));
        waitFor(withId(R.id.title_layout));
        onView(withId(R.id.date)).perform(tap(2));
        waitFor(withId(PICKER_CANCEL));
        onView(withId(PICKER_CANCEL)).perform(tap(1));
        waitUntilDatePickerClosed();
        onView(withId(R.id.cancel)).perform(tap(1));
        waitUntilGone(withId(R.id.title_layout));
        onView(withId(R.id.sort)).check(matches(isDisplayed()));
    }

    @Test
    public void doubleTapOnExpense_opensItOnce() {
        addExpense("Lunch", 1250);
        openTrip();
        waitFor(withText("Lunch"));
        onView(rowWith("Lunch")).perform(tap(2));
        waitFor(withText(R.string.edit_expense));
        onView(withId(R.id.cancel)).perform(tap(1));
        waitUntilGone(withText(R.string.edit_expense));
        onView(withId(R.id.sort)).check(matches(isDisplayed()));
    }

    @Test
    public void doubleTapOnSave_addsOneExpenseAndStaysInTheGroup() {
        openTrip();
        openNewExpense();
        onView(withId(R.id.title)).perform(replaceText("Taxi"));
        onView(withId(R.id.amount)).perform(replaceText("12.5"));
        onView(withId(R.id.save)).perform(tap(2));
        waitUntilGone(withId(R.id.title_layout));
        waitFor(withText("Taxi"));
        // Later than the list shows the first one, a second one would be there too.
        SystemClock.sleep(500);
        List<Expense> expenses = await(mRepository.getExpenses(mTrip), list -> !list.isEmpty());
        assertEquals(1, expenses.size());
        assertEquals(1250, expenses.get(0).amountMinor);
        onView(withId(R.id.total)).check(matches(withText("₹12.50")));
    }

    // Rotation

    @Test
    public void rotation_keepsWhatWasTypedInANewExpense() {
        openTrip();
        openNewExpense();
        onView(withId(R.id.title)).perform(replaceText("Taxi"));
        onView(withId(R.id.amount)).perform(replaceText("12.5"));
        mScenario.recreate();
        waitFor(withId(R.id.title));
        onView(withId(R.id.title)).check(matches(withText("Taxi")));
        onView(withId(R.id.amount)).check(matches(withText("12.5")));
    }

    @Test
    public void rotation_keepsChangesToAnExistingExpense() {
        addExpense("Lunch", 1250);
        openTrip();
        openExpense("Lunch");
        onView(withId(R.id.title)).perform(replaceText("Dinner"));
        onView(withId(R.id.amount)).perform(replaceText("99"));
        mScenario.recreate();
        waitFor(withId(R.id.title));
        SystemClock.sleep(500); // v4 loaded the expense again and overwrote the fields
        onView(withId(R.id.title)).check(matches(withText("Dinner")));
        onView(withId(R.id.amount)).check(matches(withText("99")));
    }

    @Test
    public void rotation_keepsTheSortOrder() {
        addExpense("Lunch", 1250);
        openTrip();
        onView(withId(R.id.sort)).perform(tap(1));
        waitFor(withText(R.string.oldest_first));
        onView(withText(R.string.oldest_first)).perform(click());
        waitUntilGone(withText(R.string.oldest_first));
        mScenario.recreate();
        waitFor(withId(R.id.sort));
        onView(withId(R.id.sort)).perform(tap(1));
        waitFor(allOf(withText(R.string.oldest_first),
            androidx.test.espresso.matcher.ViewMatchers.isChecked()));
    }

    // Dates

    @Test
    public void pickingADate_startsAtTheExpensesDate_survivesRotation_keepsTheTime() {
        addExpense("Lunch", 1250);
        openTrip();
        openExpense("Lunch");
        onView(withId(R.id.date)).perform(tap(1));
        waitFor(withId(PICKER_OK));
        mScenario.recreate();
        waitFor(withId(PICKER_OK));
        // Only right if the picker shows March 2020.
        onView(allOf(withText("15"), isDisplayed())).perform(click());
        onView(withId(PICKER_OK)).perform(tap(1));
        waitUntilDatePickerClosed();
        onView(withId(R.id.save)).perform(tap(1));
        await(mRepository.getExpenses(mTrip),
            list -> list.get(0).date.equals(LocalDateTime.of(2020, 3, 15, 13, 45, 20)));
    }

    @Test
    public void editingTheTitle_keepsDateAndLargeAmount() {
        addExpense("House", 1_234_567_890);
        openTrip();
        waitFor(withText("House"));
        onView(withId(R.id.total)).check(matches(withText("₹12,345,678.90")));
        openExpense("House");
        onView(withId(R.id.amount)).check(matches(withText("12345678.90")));
        onView(withId(R.id.title)).perform(replaceText("Flat"));
        onView(withId(R.id.save)).perform(tap(1));
        Expense saved = await(mRepository.getExpenses(mTrip),
            list -> list.get(0).title.equals("Flat")).get(0);
        assertEquals(DATE, saved.date);
        assertEquals(1_234_567_890, saved.amountMinor);
    }

    // Validation and old data

    @Test
    public void groupNames_mustBeUniqueAndNotEmpty() {
        waitFor(withText("Trip"));
        onView(withId(R.id.new_group)).perform(tap(1));
        // The empty first screen has a hidden button with the same text.
        waitFor(allOf(withId(R.id.heading), withText(R.string.new_group)));
        waitFor(allOf(withId(R.id.save), isEnabled()));
        onView(withId(R.id.kind_custom)).perform(tap(1)); // it starts with a month
        waitFor(withId(R.id.name));
        onView(withId(R.id.save)).perform(tap(1));
        waitFor(withText(R.string.name_missing));
        onView(withId(R.id.name)).perform(replaceText(" Trip "));
        onView(withId(R.id.save)).perform(tap(1));
        waitFor(withText(R.string.group_name_taken));
        waitFor(allOf(withId(R.id.save), isEnabled()));
        onView(withId(R.id.name)).perform(replaceText("Food"));
        onView(withId(R.id.save)).perform(tap(1));
        waitUntilGone(allOf(withId(R.id.heading), withText(R.string.new_group)));

        waitFor(rowWith("Food"));
        onView(rowWith("Food")).perform(longClick());
        waitFor(withText(R.string.group_menu_edit));
        onView(withText(R.string.group_menu_edit)).perform(click());
        waitFor(withText(R.string.edit_group));
        waitFor(allOf(withId(R.id.save), isEnabled()));
        onView(withId(R.id.name)).perform(replaceText("Trip"));
        onView(withId(R.id.save)).perform(tap(1));
        waitFor(withText(R.string.group_name_taken));
        assertEquals(2, await(mRepository.getGroups(), groups -> true).size());
    }

    @Test
    public void newExpense_needsTitleAndAmount_andCannotBeDeleted() {
        openTrip();
        openNewExpense();
        onView(withId(R.id.delete)).check(matches(not(isDisplayed())));
        onView(withId(R.id.amount)).perform(replaceText("0"));
        onView(withId(R.id.save)).perform(tap(1));
        waitFor(withText(R.string.title_missing));
        waitFor(withText(R.string.amount_zero));
        assertTrue(await(mRepository.getExpenses(mTrip), list -> true).isEmpty());
    }

    @Test
    public void oldExpenseWithoutTitleAndWithNegativeAmount_canBeOpened() {
        addExpense("", -500);
        openTrip();
        openExpense("(no title)");
        onView(withId(R.id.title)).check(matches(withText("")));
        onView(withId(R.id.amount)).check(matches(withText("-5.00")));
    }

    @Test
    public void deletingTheOpenGroup_leavesItsScreen() {
        openTrip();
        openNewExpense();
        mRepository.deleteGroup(mTrip, undo -> {});
        waitFor(withText(R.string.home_empty));
    }

    // Insights

    /** The charts draw on the phone's own canvas, with its fonts. */
    @Test
    public void insights_drawAllCharts_andTheButtonOpensTheMonths() {
        LocalDateTime today = LocalDateTime.now();
        mRepository.addExpense(new Expense(UUID.randomUUID(), mTrip, "Lunch", today, 1250),
            saved -> {});
        waitFor(withText("Trip"));
        onView(withId(R.id.nav_insights)).perform(click());
        waitFor(withId(R.id.months));
        for (int card : new int[] {R.id.categories, R.id.types, R.id.calendar, R.id.weekdays}) {
            onView(withId(card)).perform(androidx.test.espresso.action.ViewActions.scrollTo());
        }
        onView(allOf(withId(R.id.chart), androidx.test.espresso.matcher.ViewMatchers
            .isDescendantOfA(withId(R.id.months))))
            .perform(androidx.test.espresso.action.ViewActions.scrollTo(), tap(1));
        onView(allOf(withId(R.id.see_expenses), androidx.test.espresso.matcher.ViewMatchers
            .isDescendantOfA(withId(R.id.months))))
            .perform(androidx.test.espresso.action.ViewActions.scrollTo(), tap(1));
        waitFor(withText("Lunch"));
    }

    // Helpers

    private static final int PICKER_OK = com.google.android.material.R.id.confirm_button;
    private static final int PICKER_CANCEL = com.google.android.material.R.id.cancel_button;

    private void addExpense(String title, long amountMinor) {
        mRepository.addExpense(new Expense(UUID.randomUUID(), mTrip, title, DATE, amountMinor), saved -> {});
    }

    private void openTrip() {
        waitFor(withText("Trip"));
        tapRow("Trip");
        waitFor(withId(R.id.sort));
    }

    private void openNewExpense() {
        onView(withId(R.id.add)).perform(tap(1));
        waitFor(withId(R.id.title_layout));
    }

    private void openExpense(String title) {
        waitFor(withText(title));
        tapRow(title);
        waitFor(withText(R.string.edit_expense));
        waitFor(allOf(withId(R.id.save), isEnabled()));
    }

    /**
     * Taps a row once it is there exactly once: while a list fades from the old to the new version
     * of a row, for example because its total arrived, both are in the list.
     */
    private static void tapRow(String text) {
        retry(() -> onView(rowWith(text)).perform(tap(1)));
    }

    /** The list row, which has the click listener, around a text. */
    private static Matcher<View> rowWith(String text) {
        return allOf(hasDescendant(withText(text)),
            withParent(withId(R.id.list)));
    }

    /** Clicks without leaving the main thread, so that nothing can happen between two taps. */
    private static ViewAction tap(int times) {
        return new ViewAction() {
            @Override
            public Matcher<View> getConstraints() {
                return allOf(isEnabled(), withEffectiveVisibility(Visibility.VISIBLE));
            }

            @Override
            public String getDescription() {
                return "tap " + times + " times";
            }

            @Override
            public void perform(UiController uiController, View view) {
                for (int i = 0; i < times; i++) view.performClick();
                uiController.loopMainThreadUntilIdle();
            }
        };
    }

    /** Espresso does not know about the database thread, so wait for what it brings about. */
    private static void waitFor(Matcher<View> view) {
        retry(() -> onView(view).check(matches(isDisplayed())));
    }

    private static void waitUntilGone(Matcher<View> view) {
        retry(() -> onView(view).check(doesNotExist()));
    }

    /**
     * The editor has the focus again only when no picker is left on top of it. Espresso cannot wait
     * for this itself: with three windows it may settle on the activity, which never gets the focus.
     */
    private void waitUntilDatePickerClosed() {
        retry(() -> mScenario.onActivity(activity -> {
            Fragment navHost = activity.getSupportFragmentManager().findFragmentById(R.id.nav_host);
            for (Fragment screen : navHost.getChildFragmentManager().getFragments()) {
                if (screen instanceof ExpenseEditorFragment && ((ExpenseEditorFragment) screen)
                    .requireDialog().getWindow().getDecorView().hasWindowFocus()) return;
            }
            throw new AssertionError("The editor does not have the focus");
        }));
    }

    private static void retry(Runnable check) {
        // Generous: on a busy emulator a single database write has taken more than 5 seconds.
        long end = SystemClock.uptimeMillis() + 20_000;
        while (true) {
            try {
                check.run();
                return;
            } catch (RuntimeException | AssertionError e) {
                if (SystemClock.uptimeMillis() > end) throw e;
                SystemClock.sleep(50);
            }
        }
    }

    /** Waits until the data satisfies a condition, and returns it. */
    @NonNull
    private static <T> T await(LiveData<T> data, Predicate<T> condition) {
        AtomicReference<T> latest = new AtomicReference<>();
        Observer<T> observer = latest::set;
        onMainThread(() -> data.observeForever(observer));
        try {
            retry(() -> {
                T value = latest.get();
                if (value == null || !condition.test(value)) throw new AssertionError("No such data");
            });
            return latest.get();
        } finally {
            onMainThread(() -> data.removeObserver(observer));
        }
    }

    private static void onMainThread(Runnable action) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(action);
    }
}
