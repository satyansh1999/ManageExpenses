package androidsamples.java.ManageExpenses.ui.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Menu;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.card.MaterialCardView;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.SettingsBackup;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The screen Customise: dragging, moving without dragging, hiding, showing and reset. */
@RunWith(AndroidJUnit4.class)
public class CustomiseInsightsTest {
    private static final InsightsSection MONTHS = InsightsSection.MONTHS;
    private static final InsightsSection CALENDAR = InsightsSection.CALENDAR;
    private static final InsightsSection WEEKDAYS = InsightsSection.WEEKDAYS;
    private static final InsightsSection BIGGEST = InsightsSection.BIGGEST;
    private static final String STANDARD = "months,categories,types,calendar,weekdays";

    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;

    @Before
    public void addExpense() {
        Screens.addExpense(Screens.addGroup("Home"), "Tea", LocalDate.now().atTime(0, 0), 500);
    }

    // What is there

    @Test
    public void atFirst_nineAreHidden_inTheDefaultOrder_withTheirDescriptions() {
        open(null);
        assertEquals(Arrays.asList(string(R.string.customise_hint), "Shown · 5",
            "Spending by month, 1 of 5", "Categories by month, 2 of 5", "Types by month, 3 of 5",
            "Calendar, 4 of 5", "Days of the week, 5 of 5", "Hidden · 9",
            "Month-end estimate. What this month will probably cost",
            "Year against year. Each month beside the same one a year before",
            "Category shares. How much of the money each category took",
            "What changed. Categories that went up or down most",
            "Biggest expenses. The ten largest",
            "Categories by weekday. What you spend on which day of the week",
            "No-spend days. How many, and the longest run",
            "Fixed or flexible. Recurring expenses against everything else",
            "Currencies. How much was spent in each currency"), rows());
        assertEquals("nothing is stored by looking", null, stored());
        View hidden = row(BIGGEST);
        assertEquals("The ten largest",
            ((TextView) hidden.findViewById(R.id.description)).getText().toString());
        assertTrue(ViewCompat.isAccessibilityHeading(rowAt(SectionAdapter.HEADING_SHOWN)));
    }

    @Test
    public void screen_belongsToTheTab_andBackShowsTheNewOrder() {
        open("months,calendar");
        assertEquals("Customise", toolbar().getTitle().toString());
        assertNotNull("an arrow", toolbar().getNavigationIcon());
        assertTrue(mActivity.findViewById(R.id.tabs).isShown());
        openLine(CALENDAR).findViewById(R.id.move_up).performClick();
        row(BIGGEST).performClick();
        back();
        assertTrue(top(CALENDAR) < top(MONTHS));
        assertTrue("a shown one comes last", top(MONTHS) < top(BIGGEST));
    }

    @Test
    public void everythingHidden_orNothing_isSaid() {
        open("calendar");
        row(CALENDAR).findViewById(R.id.hide).performClick();
        Screens.settle();
        assertEquals("", stored());
        assertEquals(Arrays.asList(string(R.string.customise_hint), "Shown · 0",
            string(R.string.customise_none_shown), "Hidden · 14"), rows().subList(0, 4));
        Screens.close();
        StringBuilder all = new StringBuilder();
        for (InsightsSection section : InsightsSection.values()) all.append(section.key).append(',');
        open(all.toString());
        List<String> rows = rows();
        assertEquals(Arrays.asList("Currencies, 14 of 14", "Hidden · 0",
            string(R.string.customise_none_hidden)), rows.subList(rows.size() - 3, rows.size()));
    }

    // Hiding and showing

    @Test
    public void hiding_andShowing_storeAtOnce_andAShownOneComesLast() {
        open(null);
        row(MONTHS).findViewById(R.id.hide).performClick();
        Screens.settle();
        assertEquals("categories,types,calendar,weekdays", stored());
        assertEquals("first in the default order", "Spending by month. "
            + string(R.string.insights_months_about), description(row(MONTHS)));
        row(MONTHS).performClick();
        Screens.settle();
        assertEquals("categories,types,calendar,weekdays,months", stored());
        row(BIGGEST).performClick();
        Screens.settle();
        assertEquals("categories,types,calendar,weekdays,months,biggest", stored());
        assertEquals("Biggest expenses, 6 of 6", description(row(BIGGEST)));
        assertEquals("Categories by month, 1 of 6", description(row(InsightsSection.CATEGORIES)));
    }

    @Test
    public void severalHiddenOnes_canBeAddedWithoutTheListMoving() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        open(null);
        list().scrollToPosition(adapter().positionOf(InsightsSection.CHANGES));
        settleAnimations();
        int top = row(BIGGEST).getTop();
        row(InsightsSection.SHARES).performClick();
        settleAnimations();
        int after = row(BIGGEST).getTop();
        assertTrue("no further than the row that has gone", Math.abs(after - top)
            <= row(BIGGEST).getHeight() + 20);
        assertTrue(list().computeVerticalScrollOffset() > 0);
    }

    @Test
    public void doubleTapOnMinus_hidesOnlyOne() {
        open(null);
        Taps.twice(row(CALENDAR).findViewById(R.id.hide));
        assertEquals("months,categories,types,weekdays", stored());
        Taps.twice(row(BIGGEST));
        assertEquals("months,categories,types,weekdays,biggest", stored());
    }

    // A backup that is restored while the screen is open

    private static void restore(String layout) {
        assertTrue(SettingsBackup.prepare(Collections.singletonMap("insights_sections", layout),
            Collections.emptyMap(), Collections.emptyMap(), 34).takeOver(app()));
        Screens.settle();
    }

    private List<String> shownRows() {
        return rows().subList(1, 5);
    }

    @Test
    public void restoredLayout_isShown_andTheNextChangeStartsFromIt() {
        open(null);
        openLine(MONTHS);
        assertFalse(reset().isEnabled());
        restore("biggest,calendar");
        assertEquals(Arrays.asList("Shown · 2", "Biggest expenses, 1 of 2", "Calendar, 2 of 2",
            "Hidden · 12"), shownRows());
        assertTrue(reset().isEnabled());
        openLine(CALENDAR).findViewById(R.id.move_up).performClick();
        Screens.settle();
        assertEquals("calendar,biggest", stored());
        back();
        assertTrue(top(CALENDAR) < top(BIGGEST));
        assertEquals(null, mActivity.findViewById(R.id.months));
    }

    /** What is dragged is the old layout, so the restored one wins, whether or not the row moved. */
    @Test
    public void restoredLayout_duringADrag_isShownAtItsEnd() {
        for (int places : new int[] {0, 1}) {
            app().getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE).edit()
                .remove("insights_sections").commit();
            open(null);
            dragDown(MONTHS, places);
            restore("biggest,calendar");
            touch(MotionEvent.ACTION_UP);
            settleAnimations();
            assertEquals("biggest,calendar", stored());
            assertEquals(Arrays.asList("Shown · 2", "Biggest expenses, 1 of 2", "Calendar, 2 of 2",
                "Hidden · 12"), shownRows());
            Screens.close();
        }
    }

    // Moving without dragging

    @Test
    public void tap_opensTheButtons_ofOneRowAtATime() {
        open(null);
        assertFalse(isOpen(CALENDAR));
        openLine(CALENDAR);
        assertTrue(isOpen(CALENDAR));
        openLine(WEEKDAYS);
        assertFalse(isOpen(CALENDAR));
        assertTrue(isOpen(WEEKDAYS));
        openLine(WEEKDAYS);
        assertFalse(isOpen(WEEKDAYS));
        assertEquals("nothing has moved", null, stored());
    }

    @Test
    public void severalSteps_areSeveralTapsOnTheSameButton() {
        open(null);
        View row = openLine(CALENDAR);
        View up = row.findViewById(R.id.move_up);
        for (String order : new String[] {"months,categories,calendar,types,weekdays",
            "months,calendar,categories,types,weekdays", "calendar,months,categories,types,weekdays",
            "calendar,months,categories,types,weekdays"}) {
            up.performClick();
            settleAnimations();
            assertEquals(order, stored());
            assertTrue("the same view", row == row(CALENDAR));
            assertTrue(isOpen(CALENDAR));
        }
        assertFalse(up.isEnabled());
        assertTrue("disabled, not gone", up.isShown());
        assertTrue(row.findViewById(R.id.move_down).isEnabled());
        row.findViewById(R.id.move_down).performClick();
        settleAnimations();
        assertEquals("months,calendar,categories,types,weekdays", stored());
        assertTrue(up.isEnabled());
    }

    @Test
    public void onlySection_hasBothButtonsDisabled() {
        open("calendar");
        View row = openLine(CALENDAR);
        assertFalse(row.findViewById(R.id.move_up).isEnabled());
        assertFalse(row.findViewById(R.id.move_down).isEnabled());
    }

    @Test
    public void movedRow_staysInSight_onALowScreen() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        RuntimeEnvironment.setFontScale(2);
        StringBuilder all = new StringBuilder();
        for (InsightsSection section : InsightsSection.values()) all.append(section.key).append(',');
        open(all.toString());
        openLine(MONTHS);
        for (int button : new int[] {R.id.move_down, R.id.move_up}) {
            for (int i = 1; i < InsightsSection.values().length; i++) {
                row(MONTHS).findViewById(button).performClick();
                settleAnimations();
                View row = row(MONTHS);
                assertTrue(i + ": " + row.getTop(), row.getTop() >= 0);
                assertTrue(i + ": " + row.getBottom() + " of " + list().getHeight(),
                    row.getBottom() <= list().getHeight());
            }
            assertEquals(button == R.id.move_down ? 13 : 0,
                InsightsLayout.load(app()).shown().indexOf(MONTHS));
        }
    }

    // Dragging

    @Test
    public void drag_byTheHandle_countsWhenTheFingerGoesUp() {
        open(null);
        dragDown(MONTHS, 2);
        assertEquals("not before", null, stored());
        assertTrue("looks selected", ((MaterialCardView) row(MONTHS)).isChecked());
        touch(MotionEvent.ACTION_UP);
        assertEquals("at once", "categories,types,months,calendar,weekdays", stored());
        settleAnimations();
        assertFalse(((MaterialCardView) row(MONTHS)).isChecked());
        assertEquals("Spending by month, 3 of 5", description(row(MONTHS)));
        assertEquals("Categories by month, 1 of 5", description(row(InsightsSection.CATEGORIES)));
        assertEquals(0, row(MONTHS).getTranslationY(), 0);
        assertFalse("a drag is not a tap", isOpen(MONTHS));
    }

    @Test
    public void cancelledDrag_bringsTheOldOrderBack() {
        open(null);
        List<String> before = rows();
        dragDown(MONTHS, 2);
        assertFalse(before.equals(rows()));
        touch(MotionEvent.ACTION_CANCEL);
        settleAnimations();
        assertEquals(null, stored());
        assertEquals(before, rows());
        assertFalse(((MaterialCardView) row(MONTHS)).isChecked());
        // The next one counts again.
        dragDown(MONTHS, 1);
        touch(MotionEvent.ACTION_UP);
        assertEquals("categories,months,types,calendar,weekdays", stored());
    }

    @Test
    public void rotation_inTheMiddleOfADrag_bringsTheOldOrderBack() {
        open(null);
        List<String> before = rows();
        dragDown(MONTHS, 2);
        mActivity = Screens.recreate();
        assertEquals(null, stored());
        assertEquals(before, rows());
    }

    @Test
    public void back_inTheMiddleOfADrag_changesNothing() {
        open(null);
        dragDown(MONTHS, 2);
        back();
        assertEquals(null, stored());
        assertTrue(top(MONTHS) < top(InsightsSection.CATEGORIES));
    }

    @Test
    public void drag_afterALongPress_andALongPressAloneIsNoTap() {
        open(null);
        View row = row(MONTHS);
        mY = row.getTop() + row.getHeight() / 2f;
        mX = list().getWidth() / 2f;
        touch(MotionEvent.ACTION_DOWN);
        assertEquals("nothing yet", -1, shadowOf(row).lastHapticFeedbackPerformed());
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertTrue(((MaterialCardView) row).isChecked());
        assertTrue("picked up", shadowOf(row).lastHapticFeedbackPerformed() != -1);
        touch(MotionEvent.ACTION_UP);
        settleAnimations();
        assertFalse(isOpen(MONTHS));
        assertFalse(((MaterialCardView) row(MONTHS)).isChecked());
        assertEquals(null, stored());

        touch(MotionEvent.ACTION_DOWN);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        moveBy(row.getHeight() * 1.2f);
        touch(MotionEvent.ACTION_UP);
        assertEquals("categories,months,types,calendar,weekdays", stored());
    }

    @Test
    public void tapOnTheHandle_isATapOnTheRow() {
        open(null);
        startDrag(CALENDAR);
        touch(MotionEvent.ACTION_UP);
        settleAnimations();
        assertTrue(isOpen(CALENDAR));
        assertEquals(null, stored());
    }

    @Test
    public void drag_cannotLeaveTheShownSections_howeverFast() {
        open(null);
        startDrag(CALENDAR);
        moveBy(1);
        // In one jump to far below, then to far above.
        moveBy(list().getHeight() - mY - 10);
        moveBy(1);
        assertEquals("Hidden · 9", rows().get(7));
        touch(MotionEvent.ACTION_UP);
        assertEquals("months,categories,types,weekdays,calendar", stored());
        settleAnimations();
        startDrag(CALENDAR);
        moveBy(1);
        moveBy(10 - mY);
        moveBy(1);
        touch(MotionEvent.ACTION_UP);
        assertEquals("calendar,months,categories,types,weekdays", stored());
    }

    @Test
    public void drag_heldAtTheEdge_scrollsUntilTheLastShownOneIsInSight() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        open("months,categories,types,calendar,weekdays,estimate,shares,changes,biggest,fixed");
        startDrag(MONTHS);
        moveBy(1);
        moveBy(list().getHeight() - mY - 5);
        settleAnimations();
        assertTrue("still held", ((MaterialCardView) row(MONTHS)).isChecked());
        assertEquals("not beyond it", 9, adapter().getLayout().shown().indexOf(MONTHS));
        assertTrue(row(MONTHS).getBottom() <= list().getHeight());
        assertTrue(row(MONTHS).getBottom() > list().getHeight() / 2);
        touch(MotionEvent.ACTION_UP);
        assertTrue(stored(), stored().endsWith(",fixed,months"));
    }

    @Test
    public void hiddenSections_cannotBeDragged() {
        open(null);
        View row = row(InsightsSection.ESTIMATE);
        mX = row.getWidth() / 2f;
        mY = row.getTop() + row.getHeight() / 2f;
        touch(MotionEvent.ACTION_DOWN);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertFalse(((MaterialCardView) row).isChecked());
        touch(MotionEvent.ACTION_CANCEL);
        assertEquals(null, stored());
    }

    @Test
    public void duringADrag_nothingElseChanges() {
        open(null);
        View hide = row(CALENDAR).findViewById(R.id.hide);
        View show = row(BIGGEST);
        dragDown(MONTHS, 1);
        hide.performClick();
        show.performClick();
        assertEquals(null, stored());
        touch(MotionEvent.ACTION_UP);
        assertEquals("categories,months,types,calendar,weekdays", stored());
    }

    // Screen reader and keyboard

    @Test
    public void talkBack_readsThePlace_andMovesWithActions() {
        turnOnTalkBack();
        open(null);
        View row = row(CALENDAR);
        AccessibilityNodeInfo info = row.createAccessibilityNodeInfo();
        assertEquals("Calendar, 4 of 5", info.getContentDescription().toString());
        assertEquals("android.widget.Button", info.getClassName().toString());
        assertFalse("not “not checked”", info.isCheckable());
        assertEquals(Arrays.asList("Move up", "Move down", "Hide"), actions(row));
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO,
            row.findViewById(R.id.handle).getImportantForAccessibility());
        assertEquals("Hide Calendar", description(row.findViewById(R.id.hide)));

        focus(row);
        heard();
        AtomicBoolean left = new AtomicBoolean();
        row.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view) {}

            @Override
            public void onViewDetachedFromWindow(View view) {
                left.set(true);
            }
        });
        row.performAccessibilityAction(R.id.move_up, null);
        settleAnimations();
        assertEquals("months,categories,calendar,types,weekdays", stored());
        assertEquals("once", Arrays.asList("Calendar, now 3 of 5"), heard());
        assertTrue("the focus stays, because the view does", row == row(CALENDAR) && !left.get());
        assertEquals("and nothing else gets it", null, mFocused);
        assertEquals("Calendar, 3 of 5", description(row(CALENDAR)));
        assertFalse("no buttons are opened by it", isOpen(CALENDAR));

        assertEquals(Arrays.asList("Move down", "Hide"), actions(row(MONTHS)));
        assertEquals(Arrays.asList("Move up", "Hide"), actions(row(WEEKDAYS)));
        assertFalse(row(MONTHS).performAccessibilityAction(R.id.move_up, null));
        assertEquals("months,categories,calendar,types,weekdays", stored());
    }

    @Test
    public void talkBack_afterHiding_goesToTheNextRow_orToTheHeading() {
        turnOnTalkBack();
        open(null);
        focus(row(CALENDAR));
        heard();
        row(CALENDAR).performAccessibilityAction(R.id.hide, null);
        settleAnimations();
        assertEquals(Arrays.asList("Calendar is hidden"), heard());
        assertEquals("Days of the week, 4 of 4", mFocused);
        row(WEEKDAYS).findViewById(R.id.hide).performClick();
        settleAnimations();
        assertEquals(Arrays.asList("Days of the week is hidden"), heard());
        assertEquals("Hidden · 11", mFocused);
    }

    @Test
    public void talkBack_afterShowing_goesToTheNextHiddenRow_orToTheHeading() {
        turnOnTalkBack();
        open(null);
        View row = row(BIGGEST);
        assertTrue(actions(row).contains("show"));
        focus(row);
        heard();
        row.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null);
        settleAnimations();
        assertEquals(Arrays.asList("Biggest expenses is shown, 6 of 6"), heard());
        assertEquals(description(row(InsightsSection.CATEGORY_WEEKDAYS)), mFocused);
        assertNotNull(mFocused);
        list().scrollToPosition(list().getAdapter().getItemCount() - 1);
        settleAnimations();
        row(InsightsSection.CURRENCIES).performClick();
        settleAnimations();
        assertEquals(Arrays.asList("Currencies is shown, 7 of 7"), heard());
        assertEquals("Shown · 7", mFocused);
    }

    @Test
    public void withoutTalkBack_theListStaysWhereItIs() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        open(null);
        list().scrollToPosition(list().getAdapter().getItemCount() - 1);
        settleAnimations();
        row(InsightsSection.CURRENCIES).performClick();
        settleAnimations();
        assertTrue(list().computeVerticalScrollOffset() > list().getHeight());
    }

    @Test
    public void keyboard_atTheFirstPlace_theRowGetsTheFocus() {
        open(null);
        View row = openLine(InsightsSection.CATEGORIES);
        View up = row.findViewById(R.id.move_up);
        assertTrue(up.requestFocus());
        up.performClick();
        settleAnimations();
        assertFalse(up.isEnabled());
        assertTrue("not the other button, which would undo it", row.isFocused());
        row.findViewById(R.id.move_down).requestFocus();
        row.findViewById(R.id.move_down).performClick();
        settleAnimations();
        assertTrue(row.findViewById(R.id.move_down).isFocused());
        assertEquals(STANDARD, stored());
    }

    @Test
    public void keyboard_canReachEverything() {
        open(null);
        View row = openLine(CALENDAR);
        for (View view : new View[] {row, row.findViewById(R.id.hide),
            row.findViewById(R.id.move_up), row.findViewById(R.id.move_down), row(BIGGEST)}) {
            assertTrue(view.isFocusable() && view.isClickable());
        }
    }

    // Reset

    @Test
    public void reset_asksFirst_andKeepsWhatWasChosenInside() {
        new InsightsChoice().with(choice -> choice.withoutRecurring = true).save(app());
        open("biggest,calendar");
        assertTrue(reset().isEnabled());
        openLine(CALENDAR);
        toolbar().getMenu().performIdentifierAction(R.id.reset, 0);
        assertTrue(Taps.hasDialog(Screens.screen(mActivity)));
        assertEquals("not before the answer", "biggest,calendar", stored());
        mActivity = Screens.recreate();
        Taps.confirm(Screens.screen(mActivity));
        assertEquals(STANDARD, stored());
        assertEquals("Spending by month, 1 of 5", rows().get(2));
        assertFalse(isOpen(CALENDAR));
        assertFalse("nothing left to reset", reset().isEnabled());
        assertTrue(InsightsChoice.load(app()).withoutRecurring);
    }

    @Test
    public void reset_isOffWhileTheStandardIsShown() {
        open(null);
        assertFalse(reset().isEnabled());
        openLine(CALENDAR).findViewById(R.id.move_up).performClick();
        Screens.settle();
        assertTrue(reset().isEnabled());
        row(CALENDAR).findViewById(R.id.move_down).performClick();
        Screens.settle();
        assertFalse(reset().isEnabled());
    }

    // What survives

    @Test
    public void orderAndOpenRow_surviveARotation_andTheEndOfTheProcess() {
        open(null);
        openLine(CALENDAR).findViewById(R.id.move_up).performClick();
        row(BIGGEST).performClick();
        Screens.settle();
        List<String> before = rows();
        mActivity = Screens.recreate();
        assertEquals(before, rows());
        assertTrue(isOpen(CALENDAR));
        mActivity = Screens.restart();
        assertEquals(before, rows());
        assertTrue(isOpen(CALENDAR));
        assertEquals("months,categories,calendar,types,weekdays,biggest", stored());
        back();
        assertTrue(top(CALENDAR) < top(InsightsSection.TYPES));
        Screens.close();
        openTab();
        assertTrue("after leaving the app", top(CALENDAR) < top(InsightsSection.TYPES));
    }

    // Helpers

    private static Context app() {
        return ApplicationProvider.getApplicationContext();
    }

    private String string(int id) {
        return app().getString(id);
    }

    /** @return null if the user has changed nothing */
    private static String stored() {
        return app().getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE)
            .getString("insights_sections", null);
    }

    /** @param layout as it is stored; null for the standard one */
    private void open(String layout) {
        if (layout != null) InsightsLayout.parse(layout).save(app());
        openTab();
        toolbar().getMenu().performIdentifierAction(R.id.customise, 0);
        Screens.settle();
        assertTrue(Screens.screen(mActivity) instanceof CustomiseInsightsFragment);
    }

    private void openTab() {
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        waitForCharts();
    }

    private void waitForCharts() {
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts) != null
            && mActivity.findViewById(R.id.charts).isShown());
    }

    private void back() {
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        waitForCharts();
    }

    /** Of a card in the tab. */
    private int top(InsightsSection section) {
        return mActivity.findViewById(section.viewId).getTop();
    }

    private Toolbar toolbar() {
        return mActivity.findViewById(R.id.toolbar);
    }

    private android.view.MenuItem reset() {
        Menu menu = toolbar().getMenu();
        Screens.settle();
        return menu.findItem(R.id.reset);
    }

    private RecyclerView list() {
        return (RecyclerView) Screens.screen(mActivity).requireView();
    }

    private SectionAdapter adapter() {
        return (SectionAdapter) list().getAdapter();
    }

    /** What all rows say, also those that are not on the screen. */
    private List<String> rows() {
        Screens.settle();
        List<String> rows = new ArrayList<>();
        SectionAdapter adapter = adapter();
        for (int i = 0; i < adapter.getItemCount(); i++) {
            SectionAdapter.Holder holder =
                adapter.createViewHolder(list(), adapter.getItemViewType(i));
            adapter.bindViewHolder(holder, i);
            rows.add(description(holder.itemView));
        }
        return rows;
    }

    private static String description(View view) {
        return view.getContentDescription() != null ? view.getContentDescription().toString()
            : ((TextView) view).getText().toString();
    }

    private View rowAt(int position) {
        Screens.settle();
        if (list().findViewHolderForAdapterPosition(position) == null) {
            list().scrollToPosition(position);
            Screens.settle();
        }
        return list().findViewHolderForAdapterPosition(position).itemView;
    }

    private View row(InsightsSection section) {
        return rowAt(adapter().positionOf(section));
    }

    /** Taps the row. */
    private View openLine(InsightsSection section) {
        row(section).performClick();
        settleAnimations();
        return row(section);
    }

    private boolean isOpen(InsightsSection section) {
        return row(section).findViewById(R.id.move_up).isShown();
    }

    private static void settleAnimations() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
    }

    // One finger on the list

    private float mX;
    private float mY;
    private long mDown;

    private void touch(int action) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
        long now = SystemClock.uptimeMillis();
        if (action == MotionEvent.ACTION_DOWN) mDown = now;
        MotionEvent event = MotionEvent.obtain(mDown, now, action, mX, mY, 0);
        list().dispatchTouchEvent(event);
        event.recycle();
        Screens.settle();
    }

    private void startDrag(InsightsSection section) {
        View row = row(section);
        View handle = row.findViewById(R.id.handle);
        mX = row.getLeft() + handle.getWidth() / 2f;
        mY = row.getTop() + handle.getHeight() / 2f;
        touch(MotionEvent.ACTION_DOWN);
    }

    private void moveBy(float y) {
        mY += y;
        touch(MotionEvent.ACTION_MOVE);
    }

    /** Drags it over so many others, and keeps the finger there. */
    private void dragDown(InsightsSection section, int places) {
        startDrag(section);
        View row = row(section);
        for (int i = 0; i < places * 10; i++) moveBy(row.getHeight() / 8f);
    }

    // TalkBack

    private AccessibilityManager accessibility() {
        return app().getSystemService(AccessibilityManager.class);
    }

    private void turnOnTalkBack() {
        shadowOf(accessibility()).setEnabled(true);
        shadowOf(accessibility()).setTouchExplorationEnabled(true);
    }

    private static void focus(View view) {
        assertTrue(view.performAccessibilityAction(
            AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null));
    }

    private int mHeard;
    /**
     * What TalkBack was sent to since the last call of {@link #heard}, or null. The views themselves
     * do not keep this focus, because in Robolectric the window does not count as visible.
     */
    private String mFocused;

    /** What was announced since the last call. */
    private List<String> heard() {
        List<AccessibilityEvent> events = shadowOf(accessibility()).getSentAccessibilityEvents();
        List<String> heard = new ArrayList<>();
        mFocused = null;
        for (AccessibilityEvent event : events.subList(mHeard, events.size())) {
            if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED) {
                mFocused = event.getContentDescription() != null
                    ? event.getContentDescription().toString() : event.getText().get(0).toString();
            }
            if (event.getEventType() == AccessibilityEvent.TYPE_ANNOUNCEMENT) {
                heard.add(String.valueOf(event.getText().get(0)));
            }
        }
        mHeard = events.size();
        return heard;
    }

    /** Those that have a name. */
    private static List<String> actions(View view) {
        List<String> labels = new ArrayList<>();
        for (AccessibilityNodeInfo.AccessibilityAction action
            : view.createAccessibilityNodeInfo().getActionList()) {
            if (action.getLabel() != null) labels.add(action.getLabel().toString());
        }
        return labels;
    }
}
