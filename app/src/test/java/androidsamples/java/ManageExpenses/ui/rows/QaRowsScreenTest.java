package androidsamples.java.ManageExpenses.ui.rows;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowActivity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.PhotoTests;
import androidsamples.java.ManageExpenses.testing.RowsScreen;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.SplitScreen;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;

/** Several expenses at once and the split, used in ways that are easy to forget. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class QaRowsScreenTest {
    @Rule public final Screens screens = new Screens();

    private UUID mHome;
    private RowsScreen mScreen;

    @Before
    public void addGroup() {
        RowsScreen.prepareCamera();
        mHome = Screens.addGroup("Home");
    }

    private void openRows() {
        mScreen = RowsScreen.open(Screens.open(), mHome, "Home");
    }

    private void openSplit(@NonNull String title, int photos) throws Exception {
        List<UUID> ids = new ArrayList<>();
        ExpenseRepository repository = ExpenseRepository.getInstance();
        for (int i = 0; i < photos; i++) {
            Uri picture = Uri.fromFile(PhotoTests.picture(
                ApplicationProvider.getApplicationContext(), "bill" + i + ".jpg", 300, 450, 1));
            ids.add(Await.<UUID>result(
                done -> repository.photos().add(picture, UUID.randomUUID(), done)));
        }
        Expense bill = new Expense(UUID.randomUUID(), mHome, title,
            LocalDateTime.of(2026, 5, 4, 12, 0), 500_00, BuiltInLabels.CATEGORIES.get(1).id, null);
        Await.<Boolean>result(done -> repository.addExpense(bill, ids, done));
        MainActivity activity = Screens.open();
        Ui.navigate(Screens.screen(activity), GroupsFragmentDirections.openGroup(mHome, "Home"));
        Screens.settle();
        mScreen = SplitScreen.open(activity, mHome, bill.id);
    }

    private void assertAllSelected() {
        EditText amount = mScreen.view(R.id.amount);
        assertEquals("500.00", amount.getText().toString());
        assertEquals("start", 0, amount.getSelectionStart());
        assertEquals("end", 6, amount.getSelectionEnd());
    }

    // --- Rotation and the end of the process

    @Test
    public void startAmount_isStillSelectedAfterRotation() throws Exception {
        openSplit("Dinner", 0);
        assertAllSelected();
        mScreen.recreate();
        assertAllSelected();
    }

    @Test
    public void discardQuestion_staysAfterRotationAndRestart() {
        openRows();
        mScreen.type("Milk", "1");
        mScreen.tap(R.id.close);
        mScreen.recreate();
        assertTrue(Taps.hasDialog(mScreen.fragment()));
        mScreen.restart();
        Taps.confirm(mScreen.fragment());
        assertTrue(mScreen.isClosed());
    }

    @Test
    public void billSheet_keepsWhatWasTypedAfterRestart() {
        MainActivity activity = Screens.open();
        Ui.navigate(Screens.screen(activity), GroupsFragmentDirections.openGroup(mHome, "Home"));
        Screens.settle();
        mScreen = SplitScreen.openNew(activity, mHome, "Dinner", "");
        amountInSheet().setText("77");
        mScreen.restart();
        Screens.settle();
        assertEquals("77", amountInSheet().getText().toString());
        SplitScreen.typeTotal(mScreen, "80");
        assertEquals("₹80.00", mScreen.text(R.id.bill_total));
    }

    private TextView amountInSheet() {
        return Taps.dialogOf(mScreen.fragment()).requireView().findViewById(R.id.amount);
    }

    // --- Rows

    @Test
    public void undo_putsTheRowBackWhereItWas_afterAnEmptyOneWentToo() {
        openRows();
        mScreen.type("A", "1");
        mScreen.add("B", "");
        mScreen.add("C", "3");
        mScreen.add("D", "4");
        mScreen.openRow(2);
        mScreen.type(R.id.title, "");
        mScreen.openRow(3);
        mScreen.tap(R.id.remove);
        // Empty, so without a message; that of C stays.
        mScreen.openRow(2);
        mScreen.tap(R.id.remove);
        Taps.messageButton(mScreen.activity).performClick();
        Screens.settle();
        StringBuilder order = new StringBuilder();
        for (RowsDraft.Row row : mScreen.draft().rows()) order.append(row.title);
        assertEquals("ACD", order.toString());
    }

    @Test
    public void messageAboutIncompleteRows_goesWhenTheyAreCorrected() {
        openRows();
        mScreen.type("", "1");
        mScreen.tap(R.id.save);
        assertTrue(Taps.message(mScreen.activity).contains("Nothing was saved"));
        mScreen.type(R.id.title, "Bus");
        mScreen.tap(R.id.add_row);
        assertNull(Taps.snackbar(mScreen.activity));
    }

    @Test
    public void picture_forARemovedRow_comesBackWithIt() {
        openRows();
        mScreen.type("A", "1");
        mScreen.add("B", "2");
        mScreen.tap(R.id.add_photo);
        Taps.choose(mScreen.fragment(), 1);
        ShadowActivity.IntentForResult picker = mScreen.nextIntent();
        mScreen.tap(R.id.remove);
        mScreen.answer(picker, Activity.RESULT_OK, new Intent().setData(mScreen.picture()));
        mScreen.waitForPhotos();
        Taps.messageButton(mScreen.activity).performClick();
        Screens.settle();
        Screens.waitUntil(() -> !mScreen.draft().isAddingPhotos());
        assertEquals(0, mScreen.draft().rows().get(0).photos.idsToSave().size());
        assertEquals(1, mScreen.draft().rows().get(1).photos.idsToSave().size());
    }

    @Test
    public void doubleTaps_doEverythingOnce() {
        openRows();
        mScreen.type("Milk", "1");
        Taps.twice(mScreen.view(R.id.add_row));
        assertEquals(2, mScreen.draft().rows().size());
        mScreen.type("Bus", "2");
        Taps.twice(mScreen.view(R.id.save));
        mScreen.waitUntilClosed();
        RowsScreen.assertStored(mHome, "Bus", "Milk");
    }

    @Test
    public void doubleTapOnClose_asksOnce() {
        openRows();
        mScreen.type("Milk", "1");
        Taps.twice(mScreen.view(R.id.close));
        assertEquals(1, mScreen.fragment().getChildFragmentManager().getFragments().size());
    }

    @Test
    public void receipt_ofTheOnlyRowThatDoesNotHaveIt_isDescribedInPlainWords() {
        openRows();
        mScreen.type("Milk", "1");
        mScreen.addReceipt();
        mScreen.inStrip(1, R.id.change).performClick();
        Screens.settle();
        assertFalse(mScreen.text(R.id.where), mScreen.text(R.id.where).contains("0 of 1 expenses"));
    }

    // --- Split

    @Test
    public void save_countsARowWhoseSuggestionIsTheStartTitle() throws Exception {
        openSplit("BigBasket", 0);
        mScreen.tap(R.id.add_row);
        mScreen.view(R.id.title).requestFocus();
        mScreen.type(R.id.title, "Big");
        ViewGroup suggestions = mScreen.view(R.id.suggestions);
        Screens.waitUntil(() -> suggestions.getChildCount() > 0);
        suggestions.getChildAt(0).performClick();
        Screens.settle();
        assertEquals(2, mScreen.draft().count());
        assertEquals("Save 2", ((TextView) mScreen.view(R.id.save)).getText().toString());
    }

    @Test
    public void photosOfTheExpense_areInSightOnItsSide() throws Exception {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        openSplit("BigBasket", 3);
        mScreen.tap(R.id.add_receipt);
        Taps.choose(mScreen.fragment(), 2);
        BottomSheetDialog sheet =
            (BottomSheetDialog) Taps.dialogOf(mScreen.fragment()).requireDialog();
        assertTrue(sheet.findViewById(R.id.choices).getGlobalVisibleRect(new Rect()));
    }

    /** On the smallest phones the line beside "Save" has little room while the keyboard is open. */
    @Test
    public void whatIsLeft_isNotBrokenWithinTheAmountOnASmallPhone() throws Exception {
        RuntimeEnvironment.setQualifiers("w320dp-h533dp-port-xhdpi");
        openSplit("BigBasket", 0);
        mScreen.showKeyboard(230);
        mScreen.type(R.id.amount, "100");
        mScreen.showKeyboard(230);
        TextView left = mScreen.view(R.id.left_short);
        if (!left.isShown()) return;
        String text = left.getText().toString();
        for (int i = 1; i < left.getLineCount(); i++) {
            int start = left.getLayout().getLineStart(i);
            assertTrue("\"" + text + "\" is broken at " + start,
                Character.isWhitespace(text.charAt(start - 1)));
        }
    }
}
