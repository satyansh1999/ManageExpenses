package androidsamples.java.ManageExpenses.ui.groups;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.exifinterface.media.ExifInterface;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.appbar.MaterialToolbar;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowActivity;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FakeFolder;
import androidsamples.java.ManageExpenses.testing.PhotoTests;
import androidsamples.java.ManageExpenses.testing.ScreenScan;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.editor.NotePhotoEditorTest;
import androidsamples.java.ManageExpenses.ui.search.SearchFragment;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The Groups tab as the place to add an expense from, which goes to the group of its month. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AddFromHomeTest {
    @Rule public final Screens screens = new Screens();

    private final YearMonth mMonth = YearMonth.now();
    private final LocalDate mToday = LocalDate.now();
    private MainActivity mActivity;

    // The month of the date

    @Test
    public void theFirstExpense_bringsItsMonth_andTheMessageSaysSo() {
        openHome();
        add();
        assertEquals(string(R.string.new_expense), text(R.id.heading));
        assertGroup(Months.format(mMonth));
        type(R.id.title, " Tea ");
        type(R.id.amount, "10+5");
        choose(R.id.category, "Food");
        view(R.id.add_note).performClick();
        type(R.id.note, "at the station");
        Taps.twice(view(R.id.save));
        assertClosed();
        assertEquals(string(R.string.quick_added_to, Months.format(mMonth)),
            Taps.message(mActivity));
        assertEquals(1, groups().size());
        assertEquals(mMonth, groups().get(0).month);
        Expense tea = only(groups().get(0).id);
        assertEquals("Tea", tea.title);
        assertEquals(15_00, tea.amountMinor);
        assertEquals("at the station", tea.note);
        assertEquals(BuiltInLabels.CATEGORIES.get(0).id, tea.categoryId);
        assertEquals(mToday, tea.date.toLocalDate());
        // The same group again for the next one.
        add();
        type(R.id.title, "Cake");
        type(R.id.amount, "3");
        save();
        assertEquals(1, groups().size());
        assertEquals(2, expenses(groups().get(0).id).size());
    }

    @Test
    public void theGroupFollowsTheDate_untilOneIsChosen() {
        UUID trip = Screens.addGroup("Goa trip");
        LocalDate day = mMonth.minusMonths(2).atDay(3);
        openHome();
        add();
        type(R.id.title, "Hotel");
        type(R.id.amount, "7");
        pickDate(day);
        assertGroup(Months.format(YearMonth.from(day)));
        choose(R.id.group, "Goa trip");
        waitForGroup("Goa trip");
        assertDate(day);
        pickDate(day.plusMonths(1));
        assertGroup("Goa trip");
        // Back to the month of the date, which is the one chosen by hand.
        choose(R.id.group, string(R.string.group_of_date,
            Months.format(YearMonth.from(day.plusMonths(1)))));
        waitForGroup(Months.format(YearMonth.from(day.plusMonths(1))));
        assertDate(day.plusMonths(1));
        choose(R.id.group, "Goa trip");
        waitForGroup("Goa trip");
        save();
        assertEquals(string(R.string.quick_added_to, "Goa trip"), Taps.message(mActivity));
        assertEquals(day.plusMonths(1), only(trip).date.toLocalDate());
        assertEquals("no month was added", 1, groups().size());
    }

    @Test
    public void aDateInAnotherMonth_addsThatMonth() {
        LocalDate day = mMonth.minusMonths(5).atDay(28);
        openHome();
        add();
        type(R.id.title, "Hotel");
        type(R.id.amount, "7");
        pickDate(day);
        save();
        assertEquals(1, groups().size());
        assertEquals(YearMonth.from(day), groups().get(0).month);
        assertEquals(day, only(groups().get(0).id).date.toLocalDate());
    }

    /** Choosing an old month moves the date there, as in the group itself; leaving it moves it back. */
    @Test
    public void aChosenMonth_movesTheDate_andGivesItBack() {
        YearMonth old = mMonth.minusMonths(2);
        Await.<GroupResult>result(d -> ExpenseRepository.getInstance().addMonthGroup(old, d));
        openHome();
        add();
        choose(R.id.group, Months.format(old));
        waitForGroup(Months.format(old));
        assertDate(old.atEndOfMonth());
        choose(R.id.group, string(R.string.group_of_date, Months.format(old)));
        waitForGroup(Months.format(mMonth));
        assertDate(mToday);
    }

    @Test
    public void whatIsMissing_isSaid_andNoGroupIsAdded() {
        openHome();
        add();
        view(R.id.save).performClick();
        Screens.settle();
        assertTrue(screen() instanceof ExpenseEditorFragment);
        view(R.id.cancel).performClick();
        assertClosed();
        assertTrue(groups().isEmpty());
        assertNull(Taps.snackbar(mActivity));
    }

    @Test
    public void twoTaps_openOneSheet() {
        openHome();
        Taps.twice(mActivity.findViewById(R.id.add));
        waitUntilReady();
        view(R.id.cancel).performClick();
        assertClosed();
    }

    /** What is typed must not be lost with the group. */
    @Test
    public void aGroupDeletedMeanwhile_givesWayToTheMonth() {
        UUID trip = Screens.addGroup("Goa trip");
        openHome();
        add();
        type(R.id.title, "Hotel");
        type(R.id.amount, "7");
        choose(R.id.group, "Goa trip");
        waitForGroup("Goa trip");
        Await.<UndoToken>result(d -> ExpenseRepository.getInstance().deleteGroup(trip, d));
        Screens.waitUntil(() -> view(R.id.group_error).isShown());
        assertEquals(string(R.string.quick_add_group_gone), text(R.id.group_error));
        assertGroup(Months.format(mMonth));
        assertEquals("Hotel", text(R.id.title));
        save();
        assertEquals("Hotel", only(groups().get(0).id).title);
        assertEquals(mMonth, groups().get(0).month);
    }

    // Rotation and process death

    @Test
    public void everythingSurvives_alsoWithAPhoto() throws Exception {
        LocalDate day = mMonth.minusMonths(1).atDay(5);
        openHome();
        add();
        type(R.id.title, "Hotel");
        type(R.id.amount, "7+1");
        choose(R.id.category, "Travel");
        view(R.id.add_note).performClick();
        type(R.id.note, "sea view");
        addPhoto();
        pickDate(day);
        mActivity = Screens.recreate();
        waitUntilReady();
        mActivity = Screens.closeInBackgroundAndReturn();
        waitUntilReady();
        assertEquals("Hotel", text(R.id.title));
        assertEquals("7+1", text(R.id.amount));
        assertEquals("sea view", text(R.id.note));
        assertDate(day);
        assertGroup(Months.format(YearMonth.from(day)));
        save();
        assertEquals(1, groups().size());
        assertEquals(YearMonth.from(day), groups().get(0).month);
        Expense hotel = only(groups().get(0).id);
        assertEquals(8_00, hotel.amountMinor);
        assertEquals(1, Await.<List<UUID>>result(d ->
            ExpenseRepository.getInstance().loadPhotoIds(hotel.id, d)).size());
    }

    @Test
    public void aChosenGroup_survivesProcessDeath() {
        UUID trip = Screens.addGroup("Goa trip");
        openHome();
        add();
        type(R.id.title, "Hotel");
        type(R.id.amount, "7");
        choose(R.id.group, "Goa trip");
        waitForGroup("Goa trip");
        mActivity = Screens.closeInBackgroundAndReturn();
        waitForGroup("Goa trip");
        waitUntilReady();
        save();
        assertEquals("Hotel", only(trip).title);
        assertEquals(1, groups().size());
    }

    // The trip

    @Test
    public void theCurrentTrip_isOffered_butNotChosen() {
        addTrip("Year abroad", mToday.minusDays(100), mToday.plusDays(100));
        UUID goa = addTrip("Goa trip", mToday.minusDays(2), mToday.plusDays(2));
        openHome();
        add();
        waitForTrip("Goa trip");
        assertEquals(string(R.string.use_trip, "Goa trip"),
            view(R.id.trip).getContentDescription().toString());
        assertGroup(Months.format(mMonth));
        type(R.id.title, "Boat");
        type(R.id.amount, "7");
        view(R.id.trip).performClick();
        waitForGroup("Goa trip");
        assertFalse("it is chosen", view(R.id.trip).isShown());
        save();
        assertEquals(mToday, only(goa).date.toLocalDate());
        assertEquals("no month was added", 2, groups().size());
    }

    @Test
    public void theOffer_followsTheDate_whichStays() {
        LocalDate start = mMonth.minusMonths(3).atDay(10);
        UUID goa = addTrip("Goa trip", start, start.plusDays(4));
        openHome();
        add();
        assertFalse(view(R.id.trip).isShown());
        pickDate(start.plusDays(4));
        waitForTrip("Goa trip");
        pickDate(start.plusDays(5));
        assertFalse(view(R.id.trip).isShown());
        pickDate(start);
        type(R.id.title, "Boat");
        type(R.id.amount, "7");
        view(R.id.trip).performClick();
        waitForGroup("Goa trip");
        assertDate(start);
        mActivity = Screens.restart();
        waitForGroup("Goa trip");
        assertFalse(view(R.id.trip).isShown());
        waitUntilReady();
        save();
        assertEquals(start, only(goa).date.toLocalDate());
    }

    @Test
    public void insideAGroup_orForAnOldExpense_noTripIsOffered() {
        UUID goa = addTrip("Goa trip", mToday.minusDays(2), mToday.plusDays(2));
        UUID house = Screens.addGroup("House");
        Screens.addExpense(house, "Paint", mToday.atTime(9, 0), 5_00);
        openHome();
        Ui.navigate(screen(), NavGraphDirections.editExpense(house));
        waitUntilReady();
        assertFalse(view(R.id.trip).isShown());
        view(R.id.cancel).performClick();
        assertClosed();
        Ui.navigate(screen(), NavGraphDirections.editExpense(house)
            .setExpenseId(expenses(house).get(0).id));
        waitUntilReady();
        assertFalse(view(R.id.trip).isShown());
        assertTrue(expenses(goa).isEmpty());
    }

    // The toolbar and the empty screen

    @Test
    public void newGroup_isInTheToolbar() {
        openHome();
        MaterialToolbar toolbar = mActivity.findViewById(R.id.toolbar);
        assertEquals(string(R.string.tab_groups), String.valueOf(toolbar.getTitle()));
        MenuItem item = toolbar.getMenu().findItem(R.id.new_group);
        assertEquals(string(R.string.new_group), String.valueOf(item.getTitle()));
        assertEquals("before the others", item, toolbar.getMenu().getItem(0));
        View button = mActivity.findViewById(R.id.new_group);
        assertEquals(string(R.string.new_group), button.getContentDescription().toString());
        float dp = button.getResources().getDisplayMetrics().density;
        assertTrue(button.getWidth() >= 48 * dp && button.getHeight() >= 48 * dp);
        Taps.twice(button);
        assertTrue(screen() instanceof GroupEditorFragment);
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        view(R.id.cancel).performClick();
        Screens.waitUntil(() -> screen() instanceof GroupsFragment);
        // Only on this tab.
        Ui.openTab(screen(), R.id.nav_search, null);
        assertTrue(screen() instanceof SearchFragment);
        assertNull(toolbar.getMenu().findItem(R.id.new_group));
    }

    @Test
    public void theEmptyScreen_saysWhatToDo_andDisappears() {
        openHome();
        View empty = mActivity.findViewById(R.id.empty);
        Screens.waitUntil(empty::isShown);
        assertTrue(Taps.find(empty, string(R.string.home_empty)) != null);
        assertTrue(Taps.find(empty, string(R.string.home_empty_hint)) != null);
        Taps.find(empty, string(R.string.new_group)).performClick();
        assertTrue(screen() instanceof GroupEditorFragment);
        Screens.navigation(mActivity).popBackStack();
        Screens.addGroup("Goa trip");
        Screens.waitUntil(() -> !mActivity.findViewById(R.id.empty).isShown());
    }

    @Test
    public void aBackup_canBeImportedFromTheEmptyScreen() throws Exception {
        FakeFolder folder = FakeFolder.create();
        Files.write(new File(folder.directory, "old.csv").toPath(),
            "Group,Date,Amount,Description\nFood,\"Mon, Mar 02, 2026 13:45:00\",12.50,Tea\n"
                .getBytes(StandardCharsets.UTF_8));
        openHome();
        View empty = mActivity.findViewById(R.id.empty);
        Screens.waitUntil(empty::isShown);
        Taps.twice(Taps.find(empty, string(R.string.home_import)));
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        Taps.confirm(screen());
        Intent picker = Screens.choose(
            DocumentsContract.buildDocumentUriUsingTree(FakeFolder.uri(), "old.csv"));
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, picker.getAction());
        assertTrue(picker.hasCategory(Intent.CATEGORY_OPENABLE));
        assertEquals(mActivity.getResources().getQuantityString(R.plurals.imported, 1, 1),
            Taps.message(mActivity));
        Screens.waitUntil(() -> !mActivity.findViewById(R.id.empty).isShown());
        assertEquals("Tea", only(groups().get(0).id).title);
    }

    @Test
    public void anEncryptedBackup_asksForItsPasswordHere_once() throws Exception {
        FakeFolder folder = FakeFolder.create();
        Screens.addExpense(Screens.addGroup("Goa trip"), "Taxi", LocalDateTime.of(2026, 3, 1, 9, 0),
            100);
        openHome();
        Ui.navigate(screen(), NavGraphDirections.openSettings());
        Screens.settle();
        mActivity.findViewById(R.id.encrypted_backup).performClick();
        folder.put("a.mebackup", "");
        Uri file = DocumentsContract.buildDocumentUriUsingTree(FakeFolder.uri(), "a.mebackup");
        Screens.choose(file);
        sheetField(R.id.password).setText("correct horse");
        sheetField(R.id.repeat).setText("correct horse");
        Taps.dialogOf(screen()).requireView().findViewById(R.id.save).performClick();
        Taps.message(mActivity);
        Screens.navigation(mActivity).popBackStack();
        Ui.dismissMessage(mActivity);
        Await.<UndoToken>result(c -> ExpenseRepository.getInstance().deleteAll(c));
        Await.<Boolean>result(c -> ExpenseRepository.getInstance().emptyTrash(c));
        View empty = mActivity.findViewById(R.id.empty);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.empty).isShown());
        Screens.waitUntil(() -> Taps.snackbar(mActivity) == null);
        Taps.find(empty, string(R.string.home_import)).performClick();
        Taps.confirm(screen());
        Screens.choose(file);
        Screens.waitUntil(() -> Taps.hasDialog(screen()));
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        sheetField(R.id.password).setText("correct horse");
        Taps.dialogOf(screen()).requireView().findViewById(R.id.save).performClick();
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
        Screens.waitUntil(() -> groups().size() == 1);
        assertEquals("Taxi", only(groups().get(0).id).title);
    }

    // Pictures

    @Test
    public void pictures() {
        ScreenScan scan = new ScreenScan();
        String[] names = {"light", "dark", "large_font", "large_font_landscape", "landscape"};
        for (String name : names) {
            Screens.close();
            look(name);
            openHome();
            Screens.waitUntil(() -> mActivity.findViewById(R.id.empty).isShown());
            Screens.picture(mActivity, "home_empty_" + name);
            scan.setTheme(name);
            scan.scan(mActivity, "empty home");
        }
        addTrip("Goa trip", mToday.minusDays(2), mToday.plusDays(2));
        for (int i = 0; i < 12; i++) {
            YearMonth month = mMonth.minusMonths(i);
            Await.<ExpenseGroup>result(d -> ExpenseRepository.getInstance().addExpenseToMonth(
                new Expense(UUID.randomUUID(), UUID.randomUUID(), "Rent", month.atDay(1).atTime(9, 0),
                    1_250_000), Collections.emptyList(), d));
        }
        for (String name : names) {
            Screens.close();
            look(name);
            openHome();
            Screens.waitUntil(() ->
                ((RecyclerView) mActivity.findViewById(R.id.list)).getChildCount() > 1);
            Screens.picture(mActivity, "home_" + name);
            scan.setTheme(name);
            scan.scan(mActivity, "home");
            add();
            waitForTrip("Goa trip");
            type(R.id.title, "Boat");
            Screens.picture(mActivity, "home_add_" + name);
            scan.scan(mActivity, "new expense");
            view(R.id.fields).scrollTo(0, 100_000);
            Screens.picture(mActivity, "home_add_end_" + name);
            back();
            Screens.picture(mActivity, "discard_" + name);
            scan.scan(mActivity, "discard changes");
        }
        scan.assertNoProblems();
    }

    private void look(String name) {
        RuntimeEnvironment.setQualifiers(
            name.contains("landscape") ? Screens.LANDSCAPE : Screens.PHONE);
        RuntimeEnvironment.setFontScale(name.startsWith("large_font") ? 2 : 1);
        Screens.use(ColourTheme.NAVY,
            name.equals("dark") ? ThemePrefs.Mode.DARK : ThemePrefs.Mode.LIGHT);
    }

    // Helpers

    private void openHome() {
        mActivity = Screens.open();
    }

    private void add() {
        mActivity.findViewById(R.id.add).performClick();
        waitUntilReady();
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View view(int id) {
        return screen().requireView().findViewById(id);
    }

    private EditText sheetField(int id) {
        return Taps.dialogOf(screen()).requireView().findViewById(id);
    }

    private String text(int id) {
        return Screens.textOf(view(id));
    }

    private String string(int id, Object... values) {
        return mActivity.getString(id, values);
    }

    private void type(int field, String text) {
        ((TextView) view(field)).setText(text);
        Screens.settle();
    }

    private void waitUntilReady() {
        Screens.waitUntil(() -> screen() instanceof ExpenseEditorFragment
            && view(R.id.save).isEnabled());
    }

    private void choose(int field, String name) {
        Screens.settle();
        view(field).performClick();
        Taps.pick(screen(), name);
    }

    private void pickDate(LocalDate date) {
        Taps.pickDate(screen(), view(R.id.date), date);
    }

    private void assertDate(LocalDate date) {
        assertEquals(Ui.formatDate(mActivity, date.atStartOfDay()), text(R.id.date));
    }

    private void assertGroup(String name) {
        assertEquals(string(R.string.group_field, name), text(R.id.group));
    }

    private void waitForGroup(String name) {
        Screens.waitUntil(() -> text(R.id.group).equals(string(R.string.group_field, name))
            && view(R.id.save).isEnabled());
    }

    private void waitForTrip(String name) {
        Screens.waitUntil(() -> view(R.id.trip).isShown()
            && ((TextView) view(R.id.trip)).getText().toString().equals(name));
    }

    private void save() {
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        view(R.id.save).performClick();
        assertClosed();
    }

    private void assertClosed() {
        Screens.waitUntil(() -> screen() instanceof GroupsFragment);
    }

    private void back() {
        ((androidx.activity.ComponentDialog) ((ExpenseEditorFragment) screen()).requireDialog())
            .getOnBackPressedDispatcher().onBackPressed();
        assertTrue(((AlertDialog) Taps.dialogOf(screen()).requireDialog()).isShowing());
    }

    /** Through the picker for pictures, as in {@link NotePhotoEditorTest}. */
    private void addPhoto() throws Exception {
        Uri picture = Uri.fromFile(PhotoTests.picture(ApplicationProvider.getApplicationContext(),
            "picture.jpg", 600, 900, ExifInterface.ORIENTATION_NORMAL));
        view(R.id.add_photo).performClick(); // no question, because there is no camera
        Screens.settle();
        ShadowActivity.IntentForResult picker =
            shadowOf(mActivity).getNextStartedActivityForResult();
        shadowOf(mActivity).internalCallDispatchActivityResult(
            null, picker.requestCode, Activity.RESULT_OK, new Intent().setData(picture));
        Screens.waitUntil(() -> ((ViewGroup) view(R.id.photos)).getChildCount() > 0
            && view(R.id.save).isEnabled());
    }

    private UUID addTrip(String name, LocalDate start, LocalDate end) {
        GroupResult added = Await.result(d ->
            ExpenseRepository.getInstance().addCustomGroup(name, start, end, d));
        Await.value(ExpenseRepository.getInstance().getGroup(added.group.id), g -> g != null);
        return added.group.id;
    }

    private List<ExpenseGroup> groups() {
        return Await.value(ExpenseRepository.getInstance().getGroups());
    }

    private List<Expense> expenses(UUID group) {
        return Await.value(ExpenseRepository.getInstance().getExpenses(group));
    }

    private Expense only(UUID group) {
        assertEquals(1, expenses(group).size());
        return expenses(group).get(0);
    }
}
