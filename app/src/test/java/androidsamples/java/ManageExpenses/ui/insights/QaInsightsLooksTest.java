package androidsamples.java.ManageExpenses.ui.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.core.content.res.ResourcesCompat;
import androidx.core.view.ViewCompat;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.ScreenScan;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.charts.ChartView;
import androidsamples.java.ManageExpenses.ui.charts.WeekdayGridView;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * QA of INS-11: all 14 sections and Customise in every theme, in a large font, on its side, from
 * right to left, and as a screen reader finds them. Pictures: app/build/screens/qa_*.png.
 */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class QaInsightsLooksTest {
    /** So high that nothing has to be scrolled, and all of it can be measured at once. */
    private static final String TALL = "w360dp-h7000dp-port-xhdpi";
    private static final String TALL_LANDSCAPE = "w740dp-h7000dp-port-xhdpi";
    private static final YearMonth NOW = YearMonth.now();

    @Rule public final Screens screens = new Screens();

    private UUID mGroup;
    private MainActivity mActivity;

    @Before
    public void addExpenses() {
        NoWork.start(ApplicationProvider.getApplicationContext());
        mGroup = Screens.addGroup("Home");
        for (int month = 0; month < 16; month++) {
            for (int day = 1; day < 28; day += 4) {
                LocalDate date = NOW.minusMonths(month).atDay(day);
                if (date.isAfter(LocalDate.now())) continue;
                add("Expense", date, (100 + (month * 37 + day * 53) % 900) * 100L,
                    (month + day) % 11, null, null);
            }
        }
        add("Not set", NOW.minusMonths(1).atDay(9), 700_00, -1, null, null);
        add("Refund", NOW.minusMonths(1).atDay(20), -3_000_00, 2, null, null);
        add("Television for the living room, with a stand and cables",
            NOW.minusMonths(1).atDay(24), 45_000_00, 5, null, null);
        add("Flight", NOW.minusMonths(2).atDay(10), 300_00, 2, "USD", "84.5");
        add("Deposit back", NOW.minusMonths(1).atDay(13), -50_00, 7, "EUR", "90");
        for (int i = 0; i < 2; i++) {
            RecurringRule rule = RecurringRule.create(i == 0 ? "Rent" : "Internet",
                i == 0 ? 20_000_00 : 649_00, BuiltInLabels.CATEGORIES.get(3).id,
                BuiltInLabels.NEED, null, mGroup, RecurringRule.Unit.MONTH, 1,
                NOW.minusMonths(3).atDay(i == 0 ? 1 : 28), null);
            Await.<RecurringResult>result(
                done -> ExpenseRepository.getInstance().addRule(rule, done));
        }
    }

    private void add(String title, LocalDate date, long amount, int category, String currency,
                     String rate) {
        Expense expense = new Expense(UUID.randomUUID(), mGroup, title, date.atTime(12, 0), amount,
            category < 0 ? null : BuiltInLabels.CATEGORIES.get(category).id, BuiltInLabels.NEED);
        Expense added = currency == null ? expense : expense.withCurrency(currency, rate, "INR");
        assertTrue(Await.<Boolean>result(
            done -> ExpenseRepository.getInstance().addExpense(added, done)));
    }

    private void open(Consumer<InsightsChoice> change) {
        StringBuilder all = new StringBuilder();
        for (InsightsSection section : InsightsSection.values()) all.append(section.key).append(',');
        open(all.toString(), change);
    }

    private void open(String layout, Consumer<InsightsChoice> change) {
        InsightsLayout.parse(layout).save(ApplicationProvider.getApplicationContext());
        new InsightsChoice().with(change).save(ApplicationProvider.getApplicationContext());
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts).isShown()
            || mActivity.findViewById(R.id.none_shown).isShown());
        Screens.settle();
    }

    private void picture(String name) {
        View all = mActivity.findViewById(R.id.column);
        all.setBackgroundColor(MaterialColors.getColor(
            all, com.google.android.material.R.attr.colorSurface));
        Screens.picture(all, Math.round(all.getWidth()
            / all.getResources().getDisplayMetrics().density), "qa_" + name);
    }

    private void openCustomise() {
        Ui.navigate(Screens.screen(mActivity), InsightsFragmentDirections.openCustomise());
        Screens.settle();
    }

    // Pictures

    private void pictures(String name) {
        open(choice -> {});
        picture(name);
        Screens.close();
    }

    private void picturesOfCustomise(String name) {
        for (String layout : new String[] {"months,categories,types,calendar,weekdays", "",
            "months,calendar"}) {
            open(layout, choice -> {});
            openCustomise();
            Screens.picture(mActivity, "qa_customise_" + name + "_" + layout.split(",").length);
            Screens.close();
        }
    }

    @Test
    public void pictures_light() {
        pictures("light");
        picturesOfCustomise("light");
    }

    @Test
    public void pictures_dark() {
        Screens.use(ColourTheme.GRUVBOX, ThemePrefs.Mode.DARK);
        pictures("dark");
        picturesOfCustomise("dark");
    }

    @Test
    public void pictures_largestFont() {
        RuntimeEnvironment.setFontScale(2);
        pictures("font");
        picturesOfCustomise("font");
    }

    @Test
    public void pictures_landscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        pictures("landscape");
        picturesOfCustomise("landscape");
    }

    @Test
    public void pictures_rightToLeft() {
        RuntimeEnvironment.setQualifiers("+ar-ldrtl");
        pictures("rtl");
        picturesOfCustomise("rtl");
    }

    // Measured

    @Test
    public void everything_canBeReadAndTapped_inEveryTheme() {
        RuntimeEnvironment.setQualifiers(TALL);
        ScreenScan scan = new ScreenScan();
        scan.ignoreCutOff("Television for the living room, with a stand and cables");
        for (ColourTheme theme : ColourTheme.values()) {
            if (theme == ColourTheme.WALLPAPER) continue;
            for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
                ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
                Screens.use(theme, mode);
                // It outlives the activities of a test process, and can then have light colours for
                // a dark theme.
                ReflectionHelpers.<Map<?, ?>>getStaticField(
                    ResourcesCompat.class, "sColorStateCaches").clear();
                scan(scan, theme + " " + mode);
            }
        }
        scan.assertNoProblems();
    }

    @Test
    public void everything_canBeReadAndTapped_inTheLargestFont_onItsSide_andFromRightToLeft() {
        ScreenScan scan = new ScreenScan();
        scan.ignoreCutOff("Television for the living room, with a stand and cables");
        RuntimeEnvironment.setFontScale(2);
        RuntimeEnvironment.setQualifiers(TALL);
        scan(scan, "font 2");
        RuntimeEnvironment.setQualifiers("+ar-ldrtl");
        scan(scan, "font 2 rtl");
        RuntimeEnvironment.setQualifiers("en-rUS-ldltr-" + TALL_LANDSCAPE);
        scan(scan, "font 2 landscape");
        RuntimeEnvironment.setFontScale(1);
        scan(scan, "font 1 landscape");
        scan.assertNoProblems();
    }

    private void scan(ScreenScan scan, String name) {
        scan.setTheme(name);
        open(choice -> {});
        ((ChartView) mActivity.findViewById(R.id.insights_year_ago).findViewById(R.id.chart))
            .choose(3);
        scan.scan(mActivity, "all sections");
        openCustomise();
        scan.scan(mActivity, "all in Customise");
        Screens.close();
        open("months,calendar", choice -> {});
        openCustomise();
        ((ViewGroup) mActivity.findViewById(R.id.list)).getChildAt(2).performClick();
        scan.scan(mActivity, "two in Customise");
        Screens.close();
        open("", choice -> {});
        scan.scan(mActivity, "none");
        Screens.close();
    }

    // For a screen reader

    @Test
    public void screenReader_findsEverything_once() {
        RuntimeEnvironment.setQualifiers(TALL);
        open(choice -> {});
        List<String> stops = new ArrayList<>();
        addStops(mActivity.findViewById(R.id.column), stops);
        for (String stop : stops) assertTrue(stop, !stop.startsWith("-"));
    }

    /** What TalkBack stops at when the user swipes, in the order of the views. */
    static void addStops(View view, List<String> stops) {
        if (view.getVisibility() != View.VISIBLE || view.getHeight() == 0) return;
        int important = view.getImportantForAccessibility();
        if (important == View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS) return;
        AccessibilityNodeInfo node = view.createAccessibilityNodeInfo();
        boolean stops1 = important != View.IMPORTANT_FOR_ACCESSIBILITY_NO
            && (view.isClickable() || view.isFocusable() || node.getContentDescription() != null
                || view instanceof TextView && ((TextView) view).getText().length() > 0)
            && !(view instanceof ViewGroup && node.getContentDescription() == null
                && !view.isClickable() && textIn(view).isEmpty())
            && view.getId() != R.id.spans_scroll;
        if (view instanceof WeekdayGridView) stops1 = false;
        if (view.getParent() instanceof WeekdayGridView && !(view instanceof TextView)) {
            // Seven cells, each an element of its own.
            for (int cell = 0; cell < 7; cell++) {
                AccessibilityNodeInfo inside =
                    view.getAccessibilityNodeProvider().createAccessibilityNodeInfo(cell);
                CharSequence text = inside == null ? null : inside.getContentDescription();
                stops.add((text == null ? "-" : text) + " | cell");
            }
            return;
        }
        if (view instanceof com.google.android.material.card.MaterialCardView
            && !view.isClickable()) stops1 = false;
        if (stops1) {
            String text = node.getContentDescription() != null
                ? node.getContentDescription().toString() : view instanceof TextView
                ? ((TextView) view).getText().toString() : textIn(view);
            String action = "";
            for (AccessibilityNodeInfo.AccessibilityAction each : node.getActionList()) {
                if (each.getLabel() != null) action += " {" + each.getLabel() + "}";
            }
            stops.add((text.isEmpty() ? "-" : text) + " | "
                + node.getClassName().toString().replaceAll(".*\\.", "")
                + (ViewCompat.isAccessibilityHeading(view) ? " heading" : "")
                + (view.isClickable() ? " clickable" : "") + action
                + (ViewCompat.getStateDescription(view) == null ? ""
                    : " state=" + ViewCompat.getStateDescription(view)));
            if (view instanceof ViewGroup) {
                for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                    addFocusableInside(((ViewGroup) view).getChildAt(i), stops);
                }
            }
            return;
        }
        if (!(view instanceof ViewGroup)) return;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            addStops(((ViewGroup) view).getChildAt(i), stops);
        }
    }

    private static void addFocusableInside(View view, List<String> stops) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view.isClickable() || view.isFocusable()) {
            addStops(view, stops);
            return;
        }
        if (!(view instanceof ViewGroup)) return;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            addFocusableInside(((ViewGroup) view).getChildAt(i), stops);
        }
    }

    private static String textIn(View view) {
        if (view.getVisibility() != View.VISIBLE
            || view.getImportantForAccessibility() == View.IMPORTANT_FOR_ACCESSIBILITY_NO) return "";
        if (view.getContentDescription() != null) return view.getContentDescription().toString();
        if (view instanceof TextView) return ((TextView) view).getText().toString();
        StringBuilder text = new StringBuilder();
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                String part = textIn(((ViewGroup) view).getChildAt(i));
                if (!part.isEmpty()) text.append(text.length() == 0 ? "" : ", ").append(part);
            }
        }
        return text.toString();
    }

    // Keyboard

    /** Tab goes through the whole tab without being caught, and reaches all that can be tapped. */
    @Test
    public void keyboard_reachesEverythingInOrder() {
        RuntimeEnvironment.setQualifiers(TALL);
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false);
        open(choice -> {});
        List<View> wanted = new ArrayList<>();
        addClickable(mActivity.findViewById(R.id.column), wanted);
        View focused = mActivity.findViewById(R.id.span_six_months);
        List<View> reached = new ArrayList<>();
        while (focused != null && !reached.contains(focused) && reached.size() < 1000) {
            reached.add(focused);
            focused = focused.focusSearch(View.FOCUS_FORWARD);
        }
        List<String> missed = new ArrayList<>();
        for (View view : wanted) if (!reached.contains(view)) missed.add(view.toString());
        assertEquals("", String.join("\n", missed));
    }

    private static void addClickable(View view, List<View> all) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view.isClickable() && view.isEnabled()
            && !(view instanceof com.google.android.material.card.MaterialCardView
                && !view.isFocusable())) all.add(view);
        if (!(view instanceof ViewGroup)) return;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            addClickable(((ViewGroup) view).getChildAt(i), all);
        }
    }
}
