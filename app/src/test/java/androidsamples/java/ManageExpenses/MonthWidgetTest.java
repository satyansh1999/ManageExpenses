package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlarmManager;
import android.app.Application;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Collections;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;

/** The widget: what it shows, when it is updated, and what a tap opens. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MonthWidgetTest {
    @Rule public final Screens screens = new Screens();

    private static final YearMonth MARCH = YearMonth.of(2026, 3);

    private final Application mContext = ApplicationProvider.getApplicationContext();
    private LocalDateTime mNow = LocalDateTime.of(2026, 3, 31, 22, 0);
    private ExpenseRepository mRepository;
    private int mId;

    @Before
    public void addWidget() {
        MonthWidget.sClock = () -> mNow;
        LockTests.startProcess(new FakeSecurityClock());
        mRepository = ExpenseRepository.getInstance();
        MonthWidget.init(mContext);
        mId = shadowOf(AppWidgetManager.getInstance(mContext))
            .createWidget(MonthWidget.class, R.layout.month_widget);
        Bundle size = new Bundle();
        size.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250);
        size.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 400);
        size.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 50);
        size.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 90);
        AppWidgetManager.getInstance(mContext).updateAppWidgetOptions(mId, size);
        new MonthWidget().onAppWidgetOptionsChanged(
            mContext, AppWidgetManager.getInstance(mContext), mId, size);
    }

    @After
    public void resetClock() {
        MonthWidget.sClock = LocalDateTime::now;
    }

    // What it shows

    @Test
    public void everyChangeOfTheData_isShown() {
        waitFor("Mar 2026", "₹0.00");
        Expense tea = addExpense("2026-03-05", 125_050);
        waitFor("Mar 2026", "₹1,250.50");
        addExpense("2026-02-05", 700); // another month
        Expense lunch = addExpense("2026-03-06", 100_000);
        waitFor("Mar 2026", "₹2,250.50");
        UndoToken undo = Await.result(done ->
            mRepository.deleteExpenses(Collections.singletonList(lunch.id), done));
        waitFor("Mar 2026", "₹1,250.50");
        Await.<Boolean>result(done -> mRepository.undo(undo, done));
        waitFor("Mar 2026", "₹2,250.50");
        assertEquals("Mar 2026, spent: ₹2,250.50",
            widget().findViewById(R.id.widget_texts).getContentDescription());
        Await.<UndoToken>result(done -> mRepository.deleteGroup(groupOf(tea), done));
        waitFor("Mar 2026", "₹0.00");
    }

    @Test
    public void aNewDay_mayBringANewMonth() {
        addExpense("2026-03-05", 500);
        addExpense("2026-04-05", 900);
        waitFor("Mar 2026", "₹5.00");
        AlarmManager alarms = mContext.getSystemService(AlarmManager.class);
        long midnight = LocalDateTime.of(2026, 4, 1, 0, 0)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        assertEquals(1, shadowOf(alarms).getScheduledAlarms().size());
        assertEquals(midnight, shadowOf(alarms).peekNextScheduledAlarm().getTriggerAtMs());
        mNow = LocalDateTime.of(2026, 4, 1, 0, 1);
        Intent alarm = shadowOf(shadowOf(alarms).peekNextScheduledAlarm().operation)
            .getSavedIntent();
        assertEquals(MonthWidget.class.getName(), alarm.getComponent().getClassName());
        new MonthWidget().onReceive(mContext, alarm);
        waitFor("Apr 2026", "₹9.00");
    }

    @Test
    public void theSystemsNews_updateIt() {
        addExpense("2026-03-05", 500);
        addExpense("2026-04-05", 900);
        waitFor("Mar 2026", "₹5.00");
        for (String action : new String[] {Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_LOCALE_CHANGED}) {
            assertFalse(action, mContext.getPackageManager().queryBroadcastReceivers(
                new Intent(action).setPackage(mContext.getPackageName()), 0).isEmpty());
            mNow = LocalDateTime.of(2026, 4, 2, 9, 0);
            new MonthWidget().onReceive(mContext, new Intent(action));
            waitFor("Apr 2026", "₹9.00");
            mNow = LocalDateTime.of(2026, 3, 2, 9, 0);
            new MonthWidget().onReceive(mContext, new Intent(action));
            waitFor("Mar 2026", "₹5.00");
        }
    }

    @Test
    public void theAmount_followsTheLanguage() {
        addExpense("2026-03-05", 123_456_750);
        waitFor("Mar 2026", "₹1,234,567.50");
        RuntimeEnvironment.setQualifiers("+de");
        new MonthWidget().onReceive(mContext, new Intent(Intent.ACTION_LOCALE_CHANGED));
        waitFor("Mar 2026", "1.234.567,50\u00A0₹");
    }

    // The lock

    @Test
    public void withTheLock_noAmountIsLeft_andNoneComesBack() {
        addExpense("2026-03-05", 125_050);
        waitFor("Mar 2026", "₹1,250.50");
        LockTests.turnOn();
        assertHidden();
        addExpense("2026-03-06", 100);
        new MonthWidget().onReceive(mContext, new Intent(Intent.ACTION_TIME_CHANGED));
        Await.<Long>result(done -> mRepository.loadMonthTotal(MARCH, done));
        assertHidden();
        AppLock.unlock(); // the app is open: the widget is still for everyone to see
        assertHidden();
        AppLock.pins().turnOff(LockTests.PIN.toCharArray());
        waitFor("Mar 2026", "₹1,251.50");
    }

    @Test
    public void aTotalThatWasBeingLoaded_isNotShownOnceTheLockIsOn() {
        addExpense("2026-03-05", 125_050);
        waitFor("Mar 2026", "₹1,250.50");
        new MonthWidget().onReceive(mContext, new Intent(Intent.ACTION_TIME_CHANGED));
        LockTests.turnOn();
        Await.<Long>result(done -> mRepository.loadMonthTotal(MARCH, done));
        assertHidden();
    }

    @Test
    public void ifTheProcessEndedRightAfterTurningOn_theNextOneHidesTheAmount() {
        addExpense("2026-03-05", 125_050);
        waitFor("Mar 2026", "₹1,250.50");
        LockTests.turnOn();
        LockTests.startProcess(new FakeSecurityClock());
        MonthWidget.init(mContext);
        assertHidden();
    }

    private void assertHidden() {
        Screens.settle();
        assertEquals("Amount hidden", text(R.id.widget_amount));
        assertEquals("Mar 2026, Amount hidden",
            widget().findViewById(R.id.widget_texts).getContentDescription());
        assertNull(Taps.find(widget(), "₹1,250.50"));
    }

    // Taps

    @Test
    public void aTap_opensTheApp_andTheButtonOnlyQuickAdd() {
        waitFor("Mar 2026", "₹0.00");
        widget().findViewById(android.R.id.background).performClick();
        Intent app = shadowOf(mContext).getNextStartedActivity();
        assertEquals(MainActivity.class.getName(), app.getComponent().getClassName());
        assertEquals(Intent.ACTION_MAIN, app.getAction());
        assertTrue(app.hasCategory(Intent.CATEGORY_LAUNCHER));
        View add = widget().findViewById(R.id.widget_add);
        assertEquals("New expense", add.getContentDescription());
        add.performClick();
        Intent quickAdd = shadowOf(mContext).getNextStartedActivity();
        assertEquals(QuickAddActivity.class.getName(), quickAdd.getComponent().getClassName());
    }

    // Sizes

    @Test
    public void theWholeAmount_orAShortOne_fitsInEverySize() {
        for (float font : new float[] {1, 2}) {
            RuntimeEnvironment.setFontScale(font);
            for (int width : new int[] {110, 146, 180, 250, 360}) {
                for (int height : new int[] {40, 56, 90, 200}) {
                    for (long total : new long[] {0, 125_050, Money.MAX_MINOR, -12_345_678}) {
                        assertFits(width, height, total);
                    }
                    assertFits(width, height, null);
                }
            }
        }
    }

    private void assertFits(int width, int height, Long total) {
        View view = draw(width, height, total);
        String size = width + "x" + height + " " + total;
        TextView amount = view.findViewById(R.id.widget_amount);
        assertEquals(size, 1, amount.getLineCount());
        assertEquals(size, 0, amount.getLayout().getEllipsisCount(0));
        assertTrue(size, amount.getBottom() <= ((View) amount.getParent()).getHeight());
        assertTrue(size, amount.getTop() >= 0);
        float dp = view.getResources().getDisplayMetrics().density;
        assertTrue(size, amount.getTextSize() >= 11.9f * dp);
        View add = view.findViewById(R.id.widget_add);
        assertTrue(size, add.getWidth() >= 48 * dp);
        assertEquals(size, view.getHeight(), add.getHeight());
    }

    private View draw(int width, int height, Long total) {
        Context context = mContext;
        FrameLayout launcher = new FrameLayout(context);
        View view = MonthWidget.views(context, MARCH, total, width, height).apply(context, launcher);
        float dp = context.getResources().getDisplayMetrics().density;
        view.measure(View.MeasureSpec.makeMeasureSpec(Math.round(width * dp),
                View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(Math.round(height * dp), View.MeasureSpec.EXACTLY));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
        return view;
    }

    @Test
    public void pictures() {
        for (String night : new String[] {"notnight", "night"}) {
            RuntimeEnvironment.setQualifiers("+" + night);
            LinearLayout all = new LinearLayout(mContext);
            all.setOrientation(LinearLayout.VERTICAL);
            all.setBackgroundColor(Color.GRAY);
            float dp = mContext.getResources().getDisplayMetrics().density;
            int[][] sizes = {{110, 40}, {180, 40}, {250, 60}, {320, 110}, {180, 60}};
            for (int i = 0; i < sizes.length; i++) {
                Long total = i == 4 ? null : Long.valueOf(123_456_750);
                View view = MonthWidget.views(mContext, MARCH, total, sizes[i][0], sizes[i][1])
                    .apply(mContext, all);
                LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(
                        Math.round(sizes[i][0] * dp), Math.round(sizes[i][1] * dp));
                params.setMargins(20, 20, 20, 20);
                all.addView(view, params);
            }
            Screens.picture(all, 340, "widget_" + night);
        }
    }

    // Helpers

    private View widget() {
        return shadowOf(AppWidgetManager.getInstance(mContext)).getViewFor(mId);
    }

    private String text(int id) {
        return ((TextView) widget().findViewById(id)).getText().toString();
    }

    private void waitFor(String month, String amount) {
        try {
            Screens.waitUntil(() -> text(R.id.widget_month).equals(month)
                && text(R.id.widget_amount).equals(amount));
        } catch (AssertionError e) {
            throw new AssertionError(text(R.id.widget_month) + " " + text(R.id.widget_amount)
                + " instead of " + month + " " + amount, e);
        }
    }

    private Expense addExpense(String day, long amount) {
        Expense expense = new Expense(UUID.randomUUID(), UUID.randomUUID(), "Tea",
            LocalDateTime.parse(day + "T10:00"), amount);
        Await.<ExpenseGroup>result(done ->
            mRepository.addExpenseToMonth(expense, Collections.emptyList(), done));
        return expense;
    }

    private UUID groupOf(Expense expense) {
        return Await.<Expense>result(done -> mRepository.loadExpense(expense.id, done)).groupId;
    }
}
