package androidsamples.java.ManageExpenses.ui.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.DialogInterface;
import android.net.Uri;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** The rows of an imported file that could not be read. */
@RunWith(AndroidJUnit4.class)
public class ImportRowsScreenTest {
    private static final String HEADER =
        "Group,Date,Amount,Description,ID,Category,Type,Kind,From,To\n";
    private static final String DATE = "\"Mon, Mar 02, 2026 13:45:00\"";

    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;

    @Before
    public void openApp() {
        mActivity = Screens.open();
    }

    @Test
    public void messageLeadsThere_onceAndOverTheSettings() throws Exception {
        importRows("Food,someday,12.50,Tea,,,,,,\nFood," + DATE + ",12.50,Bus,,,,,,\n");
        Screens.waitUntil(() -> message() != null);
        assertEquals("Added 1 expense. 1 row could not be read.", message().getText().toString());
        View show = mActivity.findViewById(com.google.android.material.R.id.snackbar_action);
        assertEquals("Show", ((TextView) show).getText().toString());
        show.performClick();
        show.performClick();
        waitForRows(1);
        assertEquals("Line 2", textOf(0, R.id.line));
        assertEquals("The date is missing or cannot be read.", textOf(0, R.id.reason));
        assertEquals("Food,someday,12.50,Tea,,,,,,", textOf(0, R.id.raw_text));
        mActivity.onSupportNavigateUp();
        Screens.settle();
        assertEquals(R.id.settings_screen, destination());
        mActivity.onSupportNavigateUp();
        Screens.settle();
        assertEquals(R.id.groups, destination());
    }

    @Test
    public void messageLeadsThere_fromAnotherScreenOfTheSettings() throws Exception {
        openSettings();
        mActivity.findViewById(R.id.trash).performClick();
        Screens.settle();
        importRows("Food,someday,12.50,Tea,,,,,,\n");
        Screens.waitUntil(() -> message() != null);
        mActivity.findViewById(com.google.android.material.R.id.snackbar_action).performClick();
        waitForRows(1);
        mActivity.onSupportNavigateUp();
        Screens.settle();
        assertEquals(R.id.trash_screen, destination());
    }

    @Test
    public void settingsShowTheirNumber_andOpeningThemRemovesTheMessage() throws Exception {
        openSettings();
        View row = mActivity.findViewById(R.id.unreadable_rows);
        assertFalse(row.isShown());
        importRows("Food,someday,12.50,Tea,,,,,,\nx\n");
        Screens.waitUntil(row::isShown);
        assertEquals(mActivity.getResources().getQuantityString(R.plurals.import_rows_summary, 2, 2),
            row.<TextView>findViewById(R.id.setting_summary).getText().toString());
        Screens.waitUntil(() -> message() != null);
        row.performClick();
        row.performClick();
        waitForRows(2);
        Screens.waitUntil(() -> message() == null);
        // The list is in the database, so it is there after the app was closed.
        Screens.close();
        ExpenseRepository.setInstance(null);
        ExpenseRepository.init(ApplicationProvider.getApplicationContext());
        mActivity = Screens.open();
        openSettings();
        Screens.waitUntil(() -> mActivity.findViewById(R.id.unreadable_rows).isShown());
    }

    @Test
    public void correctingADate_addsTheExpenseWithItsCategory() throws Exception {
        UUID id = UUID.randomUUID();
        openRow("Mar 2026,someday,12.50,Tea," + id + ",Food,Want,,,\n");
        assertEquals("Tea", field(R.id.title).getText().toString());
        assertEquals("12.50", field(R.id.amount).getText().toString());
        assertEquals("Mar 2026", field(R.id.group).getText().toString());
        assertEquals("This group will be created.",
            this.<TextInputLayout>view(R.id.group_layout).getHelperText().toString());
        assertEquals("In the file: someday", text(R.id.date_hint));

        view(R.id.save).performClick();
        assertEquals("Choose a date for the expense", text(R.id.date_hint));
        field(R.id.title).setText("Green tea");
        view(R.id.date).performClick();
        view(R.id.date).performClick();
        mActivity = Screens.recreate();
        assertEquals("one calendar", 1, childDialogs());
        assertEquals("Green tea", field(R.id.title).getText().toString());
        pick(LocalDate.of(2026, 3, 9));
        mActivity = Screens.recreate();
        assertEquals(Ui.formatDate(mActivity, LocalDateTime.of(2026, 3, 9, 0, 0)), text(R.id.date));
        view(R.id.save).performClick();
        view(R.id.save).performClick();
        waitUntilEmpty();
        assertEquals(mActivity.getString(R.string.import_row_added, "Green tea", "Mar 2026"),
            message().getText().toString());

        ExpenseGroup group = groups().get(0);
        assertEquals(1, groups().size());
        List<Expense> expenses =
            Await.value(ExpenseRepository.getInstance().getExpenses(group.id));
        assertEquals(1, expenses.size());
        assertEquals(new Expense(id, group.id, "Green tea", LocalDateTime.of(2026, 3, 9, 0, 0), 1250,
            BuiltInLabels.CATEGORIES.get(0).id, BuiltInLabels.WANT), expenses.get(0));
    }

    @Test
    public void correctingAnAmount_andChoosingAGroup() throws Exception {
        UUID trip = Screens.addGroup("Goa trip");
        openRow("Food," + DATE + ",12.5o,Tea,,,,,,\n");
        TextInputLayout amount = view(R.id.amount_layout);
        assertEquals("", field(R.id.amount).getText().toString());
        assertEquals("In the file: 12.5o", amount.getHelperText().toString());
        assertEquals(View.GONE, view(R.id.date_hint).getVisibility());
        view(R.id.save).performClick();
        assertEquals("Enter an amount", amount.getError().toString());
        field(R.id.amount).setText("0");
        view(R.id.save).performClick();
        assertEquals("Enter an amount other than zero", amount.getError().toString());
        field(R.id.amount).setText("12,5");
        field(R.id.title).setText(" ");
        field(R.id.group).setText("");
        view(R.id.save).performClick();
        assertEquals("Enter a title",
            this.<TextInputLayout>view(R.id.title_layout).getError().toString());
        assertEquals("Enter or choose a group",
            this.<TextInputLayout>view(R.id.group_layout).getError().toString());
        field(R.id.title).setText("Tea");
        view(R.id.group_layout).findViewById(
            com.google.android.material.R.id.text_input_end_icon).performClick();
        AlertDialog dialog = question();
        dialog.getListView().performItemClick(dialog.getListView().getChildAt(0), 0, 0);
        Screens.settle();
        assertEquals("Goa trip", field(R.id.group).getText().toString());
        assertNull(this.<TextInputLayout>view(R.id.group_layout).getHelperText());
        view(R.id.save).performClick();
        waitUntilEmpty();
        Expense tea = Await.value(ExpenseRepository.getInstance().getExpenses(trip)).get(0);
        assertEquals(1250, tea.amountMinor);
        assertEquals("keeps the time of the file", LocalDateTime.of(2026, 3, 2, 13, 45), tea.date);
    }

    /** The sheet has no field for the note, so it must not get lost behind the user's back. */
    @Test
    public void correctingARow_keepsItsNote() throws Exception {
        openRow(HEADER.replace("\n", ",Note\n"),
            "Food,someday,12.50,Tea,,,,,,,\"with milk,\nno sugar\"\n");
        view(R.id.date).performClick();
        pick(LocalDate.of(2026, 3, 9));
        field(R.id.amount).setText("13");
        field(R.id.title).setText("Green tea");
        view(R.id.save).performClick();
        waitUntilEmpty();
        Expense tea = Await.value(
            ExpenseRepository.getInstance().getExpenses(groups().get(0).id)).get(0);
        assertEquals(1300, tea.amountMinor);
        assertEquals("with milk,\nno sugar", tea.note);
    }

    /** Old versions allowed these, and an import without errors accepts them too. */
    @Test
    public void unusualValuesOfTheFile_canStay() throws Exception {
        openRow("Food,someday,-50000000000.00,,,,,,,\n");
        view(R.id.date).performClick();
        pick(LocalDate.of(2026, 3, 9));
        view(R.id.save).performClick();
        waitUntilEmpty();
        Expense expense = Await.value(
            ExpenseRepository.getInstance().getExpenses(groups().get(0).id)).get(0);
        assertEquals(-5_000_000_000_000L, expense.amountMinor);
        assertEquals("", expense.title);
    }

    @Test
    public void aRowForAGroup_isExplained() throws Exception {
        openRow("Food,someday,0.00,_,,,,,,\n");
        assertTrue(view(R.id.group_hint).isShown());
        assertEquals("", field(R.id.title).getText().toString());
        assertEquals("", field(R.id.amount).getText().toString());
    }

    @Test
    public void dismissing_oneAndAll_asksFirst() throws Exception {
        openSettings();
        importRows("Food,someday,1.00,A,,,,,,\nFood,someday,2.00,B,,,,,,\nx\n");
        Screens.waitUntil(() -> mActivity.findViewById(R.id.unreadable_rows).isShown());
        mActivity.findViewById(R.id.unreadable_rows).performClick();
        waitForRows(3);
        inRow(1, R.id.remove).performClick();
        inRow(0, R.id.remove).performClick();
        assertEquals(1, childDialogs());
        mActivity = Screens.recreate();
        waitForRows(3);
        question().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        waitForRows(2);
        assertEquals("Line 2", textOf(0, R.id.line));
        assertEquals("Line 4", textOf(1, R.id.line));

        Toolbar toolbar = mActivity.findViewById(R.id.toolbar);
        toolbar.getMenu().performIdentifierAction(R.id.dismiss_all, 0);
        assertTrue(question().<TextView>findViewById(android.R.id.message).getText().toString()
            .startsWith("2 rows leave this list"));
        question().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        waitUntilEmpty();
        assertFalse(toolbar.getMenu().findItem(R.id.dismiss_all).isVisible());
        assertTrue(groups().isEmpty());
    }

    // Helpers

    @Test
    public void tagsOfTheRow_areShown_andGoToTheExpense() throws Exception {
        String header = HEADER.replace("\n", ",Tags\n");
        openRow(header, "Food,someday,12.50,Tea,,,,,,,\"#Work;goa, WORK\"\n");
        assertTrue(view(R.id.tags).isShown());
        String shown = mActivity.getString(R.string.tags_names, "Work, goa");
        assertEquals(shown, text(R.id.tags));
        view(R.id.date).performClick();
        pick(LocalDate.of(2026, 3, 9));
        mActivity = Screens.recreate();
        assertEquals(shown, text(R.id.tags));
        view(R.id.save).performClick();
        waitUntilEmpty();
        Tags tags = Await.value(ExpenseRepository.getInstance().getTags(), t -> !t.isEmpty());
        Expense tea = Await.value(
            ExpenseRepository.getInstance().getExpenses(groups().get(0).id)).get(0);
        List<UUID> ids = Await.result(
            c -> ExpenseRepository.getInstance().loadTagIds(tea.id, c));
        assertEquals(Arrays.asList("goa", "Work"), tags.names(ids));
    }

    @Test
    public void rowWithoutTags_showsNoLineForThem() throws Exception {
        openRow(HEADER.replace("\n", ",Tags\n"), "Food,someday,12.50,Tea,,,,,,,\" , \"\n");
        assertFalse(view(R.id.tags).isShown());
    }

    private void openSettings() {
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
    }

    private void importRows(String rows) throws Exception {
        importRows(HEADER, rows);
    }

    private void importRows(String header, String rows) throws Exception {
        File file = new File(ApplicationProvider.getApplicationContext().getCacheDir(), "in.csv");
        Files.write(file.toPath(), (header + rows).getBytes(StandardCharsets.UTF_8));
        new ViewModelProvider(mActivity).get(TransferViewModel.class).importCsv(Uri.fromFile(file));
    }

    /** Imports one row and opens it in the editor. */
    private void openRow(String row) throws Exception {
        openRow(HEADER, row);
    }

    private void openRow(String header, String row) throws Exception {
        openSettings();
        importRows(header, row);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.unreadable_rows).isShown());
        mActivity.findViewById(R.id.unreadable_rows).performClick();
        waitForRows(1);
        inRow(0, R.id.keep).performClick();
        inRow(0, R.id.keep).performClick();
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        assertEquals(R.id.import_row_editor, destination());
    }

    private void waitForRows(int count) {
        Screens.waitUntil(() -> {
            RecyclerView list = mActivity.findViewById(R.id.list);
            return destination() == R.id.import_rows && list != null
                && list.getAdapter() instanceof ImportRowAdapter
                && list.getAdapter().getItemCount() == count
                && list.findViewHolderForAdapterPosition(count - 1) != null;
        });
    }

    private void waitUntilEmpty() {
        Screens.waitUntil(() -> destination() == R.id.import_rows
            && mActivity.findViewById(R.id.empty).isShown());
    }

    private View inRow(int position, int id) {
        RecyclerView list = mActivity.findViewById(R.id.list);
        return list.findViewHolderForAdapterPosition(position).itemView.findViewById(id);
    }

    private String textOf(int position, int id) {
        return ((TextView) inRow(position, id)).getText().toString();
    }

    private int destination() {
        return Screens.navigation(mActivity).getCurrentDestination().getId();
    }

    private <T extends View> T view(int id) {
        return Screens.screen(mActivity).requireView().findViewById(id);
    }

    private EditText field(int id) {
        return view(id);
    }

    private String text(int id) {
        return this.<TextView>view(id).getText().toString();
    }

    private TextView message() {
        return mActivity.findViewById(com.google.android.material.R.id.snackbar_text);
    }

    private int childDialogs() {
        return Screens.screen(mActivity).getChildFragmentManager().getFragments().size();
    }

    private DialogFragment childDialog() {
        return (DialogFragment)
            Screens.screen(mActivity).getChildFragmentManager().getFragments().get(0);
    }

    private AlertDialog question() {
        return (AlertDialog) childDialog().requireDialog();
    }

    /** Types a day into the open calendar and confirms it. */
    private void pick(LocalDate day) {
        View calendar = childDialog().requireDialog().getWindow().getDecorView();
        calendar.findViewById(com.google.android.material.R.id.mtrl_picker_header_toggle)
            .performClick();
        Screens.settle();
        TextInputLayout field = calendar.findViewById(
            com.google.android.material.R.id.mtrl_picker_text_input_date);
        field.getEditText().setText(DateTimeFormatter.ofPattern("MM/dd/yyyy").format(day));
        Screens.settle();
        calendar.findViewById(com.google.android.material.R.id.confirm_button).performClick();
        Screens.settle();
    }

    private static List<ExpenseGroup> groups() {
        return Await.value(ExpenseRepository.getInstance().getGroups());
    }
}
