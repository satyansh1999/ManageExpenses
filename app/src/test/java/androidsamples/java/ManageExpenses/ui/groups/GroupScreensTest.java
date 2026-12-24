package androidsamples.java.ManageExpenses.ui.groups;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.view.View;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.data.repository.LabelChange;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** The groups with their totals, and creating, changing and deleting them. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GroupScreensTest {
    @Rule public final Screens screens = new Screens();

    private static final YearMonth NOW = YearMonth.now();

    private ExpenseRepository mRepository;
    private MainActivity mActivity;

    @Before
    public void getRepository() {
        mRepository = ExpenseRepository.getInstance();
    }

    // The list

    @Test
    public void monthsComeByYear_customGroupsLast_withTotals() {
        UUID mar = month("2026-03");
        month("2026-02");
        month("2025-12");
        UUID trip = custom("Goa trip", LocalDate.of(2026, 2, 10), LocalDate.of(2026, 2, 14));
        custom("Flat", LocalDate.of(2026, 1, 1), null);
        Screens.addExpense(mar, "Lunch", LocalDateTime.of(2026, 3, 1, 12, 0), 1_250);
        Screens.addExpense(mar, "Dinner", LocalDateTime.of(2026, 3, 2, 12, 0), 1_000);
        Screens.addExpense(trip, "Hotel", LocalDateTime.of(2026, 2, 11, 12, 0), 500_000);
        mActivity = Screens.open();
        waitForRows(7);
        assertEquals("2026|₹22.50", describe(0));
        assertEquals("Mar 2026|2 expenses|₹22.50", describe(1));
        assertEquals("Feb 2026|0 expenses|₹0.00", describe(2));
        assertEquals("2025 · 1 group|₹0.00", describe(3));
        assertEquals("Custom|₹5,000.00", describe(4));
        assertEquals("Flat|From Jan 1, 2026|0 expenses|₹0.00", describe(5));
        assertEquals("Goa trip|Feb 10 – 14, 2026|1 expense|₹5,000.00",
            describe(6).replace('\u2009', ' ').replace('\u202F', ' '));
        Screens.picture(mActivity, "groups_by_year");
    }

    @Test
    public void twoGroupsForOneMonth_areShown_andEachCanBeSaved() {
        UUID first = month("2026-03");
        // As the update of an old database leaves it.
        ExpenseDatabase database = ExpenseDatabase.builder(
            ApplicationProvider.<Application>getApplicationContext(), ExpenseDatabase.FILE_NAME)
            .allowMainThreadQueries().build();
        UUID second = UUID.randomUUID();
        database.expenseDao().insertGroup(ExpenseGroup.month(second, "March 2026",
            LocalDateTime.of(2026, 3, 5, 10, 0), YearMonth.of(2026, 3)));
        database.close();
        ExpenseRepository.setInstance(null);
        ExpenseRepository.init(ApplicationProvider.<Context>getApplicationContext());
        getRepository();
        mActivity = Screens.open();
        waitForRows(3);
        openEditor(second);
        assertTrue(monthButton("Mar").isChecked());
        assertTrue(monthButton("Mar").isEnabled());
        save();
        assertClosed();
        assertEquals("March 2026", group(second).name);
        assertEquals("Mar 2026", group(first).name);
    }

    // New groups

    @Test
    public void newGroup_isThisMonth_andTheNextOneTheNextFree() {
        mActivity = Screens.open();
        openNewGroup();
        assertEquals(R.id.kind_month, kind());
        assertEquals(View.VISIBLE, view(R.id.month_part).getVisibility());
        assertEquals(View.GONE, view(R.id.custom_part).getVisibility());
        Taps.twice(view(R.id.save));
        assertClosed();
        assertEquals(1, groups().size());
        assertEquals(NOW, groups().get(0).month);
        assertEquals(Months.format(NOW), groups().get(0).name);

        openNewGroup();
        save();
        assertClosed();
        assertEquals(2, Await.value(mRepository.getGroups(), g -> g.size() == 2).size());
        assertNotNull(find(NOW.plusMonths(1)));
    }

    @Test
    public void anotherMonth_ofAnotherYear_survivesRotation() {
        month(NOW.minusYears(1).withMonth(5).toString());
        mActivity = Screens.open();
        openNewGroup();
        view(R.id.previous_year).performClick();
        assertFalse(monthButton("May").isEnabled());
        monthButton("Mar").performClick();
        monthButton("Mar").performClick();
        assertTrue(monthButton("Mar").isChecked());
        mActivity = Screens.recreate();
        assertEquals(String.valueOf(NOW.getYear() - 1), text(R.id.year));
        assertTrue(monthButton("Mar").isChecked());
        assertFalse(monthButton("May").isEnabled());
        Screens.picture(mActivity, "new_month_group");
        save();
        assertClosed();
        assertNotNull(find(NOW.minusYears(1).withMonth(3)));
    }

    @Test
    public void customGroup_needsAUniqueName() {
        custom("Trip", null, null);
        mActivity = Screens.open();
        openNewGroup();
        view(R.id.kind_custom).performClick();
        save();
        Screens.waitUntil(() -> nameError() != null);
        assertEquals("Enter a name", nameError());
        type(" Trip ");
        assertNull(nameError());
        save();
        Screens.waitUntil(() -> nameError() != null);
        assertEquals("There is already a group with this name", nameError());
        Screens.picture(mActivity, "new_custom_group_error");
        mActivity = Screens.recreate();
        assertEquals(R.id.kind_custom, kind());
        assertEquals(" Trip ", text(R.id.name));
        type("Food");
        save();
        assertClosed();
        assertEquals(ExpenseGroup.Kind.CUSTOM, find("Food").kind);
    }

    @Test
    public void dates_canBeSetAndRemoved_endNotBeforeStart() {
        UUID trip = custom("Trip", LocalDate.of(2026, 2, 10), LocalDate.of(2026, 2, 14));
        mActivity = Screens.open();
        openEditor(trip);
        assertEquals("Start: Tue, Feb 10, 2026", text(R.id.start));
        Taps.twice(view(R.id.end));
        // Selects the first day of the month that the calendar opens with.
        pickDay("1");
        assertEquals("End: Sun, Feb 1, 2026", text(R.id.end));
        assertEquals("The end date is before the start date", text(R.id.dates_error));
        assertEquals(View.VISIBLE, view(R.id.dates_error).getVisibility());
        save();
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        assertEquals(LocalDate.of(2026, 2, 14), group(trip).endDate);
        Screens.picture(mActivity, "custom_group_dates");
        view(R.id.clear_start).performClick();
        assertEquals(View.GONE, view(R.id.dates_error).getVisibility());
        assertEquals("Start date (optional)", text(R.id.start));
        mActivity = Screens.recreate();
        assertEquals("End: Sun, Feb 1, 2026", text(R.id.end));
        save();
        assertClosed();
        assertNull(group(trip).startDate);
        assertEquals(LocalDate.of(2026, 2, 1), group(trip).endDate);
    }

    // Changing groups

    @Test
    public void aMonth_becomesACustomGroup_andBack_andKeepsItsExpenses() {
        UUID id = month("2026-03");
        Screens.addExpense(id, "Lunch", LocalDateTime.of(2026, 3, 1, 12, 0), 1_250);
        mActivity = Screens.open();
        openEditor(id);
        assertEquals(View.GONE, view(R.id.kind_hint).getVisibility());
        view(R.id.kind_custom).performClick();
        assertEquals("Mar 2026", text(R.id.name));
        assertEquals(View.VISIBLE, view(R.id.kind_hint).getVisibility());
        type("Moving house");
        Screens.picture(mActivity, "month_to_custom");
        save();
        assertClosed();
        assertEquals("Moving house", group(id).name);
        assertEquals(ExpenseGroup.Kind.CUSTOM, group(id).kind);

        openEditor(id);
        assertEquals(R.id.kind_custom, kind());
        view(R.id.kind_month).performClick();
        assertTrue("the next free month", monthButton(Months.format(NOW).substring(0, 3)).isChecked());
        view(R.id.previous_year).performClick();
        monthButton("Jan").performClick();
        save();
        assertClosed();
        assertEquals(YearMonth.of(NOW.getYear() - 1, 1), group(id).month);
        assertEquals("Jan " + (NOW.getYear() - 1), group(id).name);
        assertEquals(1, Await.value(mRepository.getExpenses(id)).size());
    }

    /** It used to turn into a custom group. */
    @Test
    public void savingAMonthGroupUnchanged_keepsItAMonth() {
        UUID id = month("2026-03");
        ExpenseGroup before = group(id);
        mActivity = Screens.open();
        openEditor(id);
        save();
        assertClosed();
        assertEquals(before, group(id));
    }

    @Test
    public void editingFromInsideTheGroup_changesTheTitle() {
        UUID id = custom("Trip", null, null);
        mActivity = Screens.open();
        openGroup(id, "Trip");
        Taps.inGroupMenu(mActivity, R.id.edit_group);
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        type("Goa trip");
        save();
        assertClosed();
        Screens.waitUntil(() -> "Goa trip".contentEquals(toolbar().getTitle()));
        mActivity = Screens.recreate();
        Screens.waitUntil(() -> "Goa trip".contentEquals(toolbar().getTitle()));
    }

    @Test
    public void deletingAGroup_leavesIt_andUndoBringsItBack() {
        UUID id = custom("Trip", null, null);
        Screens.addExpense(id, "Lunch", LocalDateTime.of(2026, 3, 1, 12, 0), 1_250);
        mActivity = Screens.open();
        openGroup(id, "Trip");
        Taps.rowIn(mActivity.getWindow().getDecorView(), R.id.list, "Lunch");
        Taps.inGroupMenu(mActivity, R.id.delete_group);
        Screens.picture(mActivity, "delete_group");
        Taps.confirm(screen());
        assertEquals("Group “Trip” deleted", Taps.message(mActivity));
        assertTrue(screen() instanceof GroupsFragment);
        Taps.twice(Taps.messageButton(mActivity));
        Await.value(mRepository.getGroups(), groups -> groups.size() == 1);
        assertEquals(1, Await.value(mRepository.getExpenses(id)).size());
    }

    // The expenses of a group

    @Test
    public void withoutCategory_selectsExactlyThose() {
        UUID id = custom("Trip", null, null);
        LocalDateTime date = LocalDateTime.of(2026, 3, 1, 12, 0);
        Screens.addExpense(id, "Lunch", date, 1_250);
        Screens.addExpense(id, "Taxi", date, 1_250);
        UUID food = BuiltInLabels.CATEGORIES.get(0).id;
        mRepository.addExpense(new Expense(UUID.randomUUID(), id, "Dinner", date, 900, food,
            BuiltInLabels.NEED), saved -> {});
        mActivity = Screens.open();
        openGroup(id, "Trip");
        View list = mActivity.getWindow().getDecorView();
        View dinner = Taps.rowIn(list, R.id.list, "Dinner");
        assertEquals(Ui.formatDayAndMonth(mActivity, date).replace(' ', '\u00A0')
                + " · Food · ●\u00A0Need",
            ((TextView) dinner.findViewById(R.id.date)).getText().toString());
        assertEquals("Sun, Mar 1, 2026, Food, Need",
            dinner.findViewById(R.id.date).getContentDescription());
        Button button = new Button();
        assertEquals("2 without a category", button.text());
        button.view.performClick();
        Screens.picture(mActivity, "without_category");
        assertFalse(isChecked("Dinner"));
        assertTrue(isChecked("Lunch"));
        assertTrue(isChecked("Taxi"));
        mRepository.setLabels(List.of(expense(id, "Lunch"), expense(id, "Taxi")),
            LabelChange.NONE.category(food), count -> {});
        Screens.waitUntil(() -> button.view.getVisibility() == View.GONE);
    }

    private final class Button {
        final TextView view = mActivity.findViewById(R.id.without_category);

        String text() {
            return view.getText().toString();
        }
    }

    // Large font and landscape

    @Test
    public void largeFont_andLandscape() {
        UUID trip = custom("Goa trip", LocalDate.of(2026, 2, 10), LocalDate.of(2026, 2, 14));
        month(NOW.toString());
        for (String size : new String[] {Screens.PHONE, Screens.LANDSCAPE}) {
            RuntimeEnvironment.setQualifiers(size);
            RuntimeEnvironment.setFontScale(2);
            mActivity = Screens.open();
            String name = size.equals(Screens.PHONE) ? "large_font_" : "large_font_landscape_";
            waitForRows(4);
            openNewGroup();
            Screens.picture(mActivity, name + "month_group");
            Screens.navigation(mActivity).popBackStack();
            openEditor(trip);
            Screens.picture(mActivity, name + "custom_group");
            TextView start = Screens.screen(mActivity).requireView().findViewById(R.id.start);
            assertEquals("the date is cut off", 0,
                start.getLayout().getEllipsisCount(start.getLineCount() - 1));
            Screens.close();
        }
    }

    // Helpers

    private UUID month(String month) {
        return Await.<GroupResult>result(
            done -> mRepository.addMonthGroup(YearMonth.parse(month), done)).group.id;
    }

    private UUID custom(String name, LocalDate start, LocalDate end) {
        return Await.<GroupResult>result(
            done -> mRepository.addCustomGroup(name, start, end, done)).group.id;
    }

    private List<ExpenseGroup> groups() {
        return Await.value(mRepository.getGroups());
    }

    private ExpenseGroup group(UUID id) {
        for (ExpenseGroup group : groups()) if (group.id.equals(id)) return group;
        throw new AssertionError();
    }

    private ExpenseGroup find(YearMonth month) {
        for (ExpenseGroup group : groups()) if (month.equals(group.month)) return group;
        return null;
    }

    private ExpenseGroup find(String name) {
        for (ExpenseGroup group : groups()) if (group.name.equals(name)) return group;
        throw new AssertionError(name);
    }

    private UUID expense(UUID group, String title) {
        for (Expense e : Await.value(mRepository.getExpenses(group))) {
            if (e.title.equals(title)) return e.id;
        }
        throw new AssertionError(title);
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private androidx.appcompat.widget.Toolbar toolbar() {
        return mActivity.findViewById(R.id.toolbar);
    }

    private void openGroup(UUID id, String name) {
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(id, name));
        Screens.settle();
    }

    private void openNewGroup() {
        Taps.twice(mActivity.findViewById(R.id.new_group));
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
    }

    private void openEditor(UUID id) {
        Screens.settle();
        String name = group(id).name;
        Taps.rowIn(mActivity.getWindow().getDecorView(), R.id.list, name)
            .performLongClick();
        Taps.dialogOf(screen()).requireView().findViewById(R.id.edit_group).performClick();
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
    }

    private void save() {
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        view(R.id.save).performClick();
        Screens.settle();
    }

    private void assertClosed() {
        Screens.waitUntil(() -> !(screen() instanceof GroupEditorFragment));
    }

    private View view(int id) {
        return screen().requireView().findViewById(id);
    }

    private String text(int id) {
        return ((TextView) view(id)).getText().toString();
    }

    private String text(int parent, int id) {
        return ((TextView) mActivity.findViewById(parent).findViewById(id)).getText().toString();
    }

    private int kind() {
        return ((com.google.android.material.button.MaterialButtonToggleGroup)
            view(R.id.kind)).getCheckedButtonId();
    }

    private void type(String name) {
        ((TextView) view(R.id.name)).setText(name);
    }

    private String nameError() {
        Screens.settle();
        CharSequence error = ((TextInputLayout) view(R.id.name_layout)).getError();
        return error == null ? null : error.toString();
    }

    private MaterialButton monthButton(String name) {
        return (MaterialButton) Taps.find(view(R.id.month), name);
    }

    private void pickDay(String day) {
        MaterialDatePicker<?> picker = (MaterialDatePicker<?>) Taps.dialogOf(screen());
        View root = picker.requireDialog().getWindow().getDecorView();
        TextView cell = Taps.find(root, day);
        ((android.widget.GridView) cell.getParent()).performItemClick(cell,
            ((android.widget.GridView) cell.getParent()).getPositionForView(cell), 0);
        root.findViewById(com.google.android.material.R.id.confirm_button).performClick();
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
    }

    private boolean isChecked(String title) {
        return ((com.google.android.material.card.MaterialCardView) Taps.rowIn(
            mActivity.getWindow().getDecorView(), R.id.list, title)).isChecked();
    }

    private void waitForRows(int count) {
        RecyclerView list = mActivity.findViewById(R.id.list);
        Screens.waitUntil(() -> list.getAdapter().getItemCount() == count
            && list.getChildCount() == Math.min(count, list.getChildCount())
            && list.getChildCount() > 0);
    }

    /** The visible texts of a row of the groups. */
    private String describe(int position) {
        RecyclerView list = mActivity.findViewById(R.id.list);
        list.scrollToPosition(position);
        Screens.settle();
        StringBuilder texts = new StringBuilder();
        collect(list.findViewHolderForAdapterPosition(position).itemView, texts);
        return texts.substring(1);
    }

    private static void collect(View view, StringBuilder texts) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView) texts.append('|').append(((TextView) view).getText());
        if (!(view instanceof android.view.ViewGroup)) return;
        for (int i = 0; i < ((android.view.ViewGroup) view).getChildCount(); i++) {
            collect(((android.view.ViewGroup) view).getChildAt(i), texts);
        }
    }
}
