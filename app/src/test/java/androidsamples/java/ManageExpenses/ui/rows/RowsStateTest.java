package androidsamples.java.ManageExpenses.ui.rows;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Parcel;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.IdRes;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowActivity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.RowsScreen;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.TagSheet;
import androidsamples.java.ManageExpenses.testing.Taps;

/** Nothing typed or photographed is lost by a rotation, or when Android closes the app for a while. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // for photos
public class RowsStateTest {
    @Rule public final Screens screens = new Screens();

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private ExpenseDatabase mDatabase;
    private UUID mTrip;
    private RowsScreen mScreen;

    @Before
    public void open() {
        NoWork.start(mContext);
        RowsScreen.prepareCamera();
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        ExpenseRepository.setInstance(
            new ExpenseRepository(mContext, mDatabase, LocalDateTime::now));
        mTrip = Screens.addGroup("Trip");
        mScreen = RowsScreen.open(Screens.open(), mTrip, "Trip");
    }

    private RowsDraft.Row row(int number) {
        return mScreen.draft().rows().get(number - 1);
    }

    /** Three rows: an ordinary one, the open one with everything, one that is not complete. */
    private void typeThree() {
        mScreen.type("Milk", "45.50+12");
        mScreen.tap(R.id.category);
        Taps.pick(mScreen.fragment(), "Groceries");
        mScreen.add("Bus", "30");
        mScreen.tap(R.id.type);
        Taps.pick(mScreen.fragment(), "Need");
        mScreen.tap(R.id.add_note);
        mScreen.type(R.id.note, "to the airport\nand back");
        Taps.pickDate(mScreen.fragment(), mScreen.view(R.id.date), LocalDate.now().minusDays(2));
        mScreen.addPhotos(2);
        mScreen.add("", "7");
        mScreen.addReceipt();
        mScreen.openRow(2);
        mScreen.view(R.id.note).requestFocus();
        ((EditText) mScreen.view(R.id.note)).setSelection(3);
    }

    private void assertThree() {
        mScreen.waitForPhotos();
        assertEquals(3, mScreen.draft().rows().size());
        assertEquals("Bus", mScreen.text(R.id.title));
        assertEquals("30", mScreen.text(R.id.amount));
        assertEquals("to the airport\nand back", mScreen.text(R.id.note));
        assertTrue(mScreen.view(R.id.note).hasFocus());
        assertEquals("Type: Need", mScreen.text(R.id.type));
        assertEquals(LocalDate.now().minusDays(2),
            Objects.requireNonNull(row(2).date()).toLocalDate());
        assertEquals(2, row(2).photos.idsToSave().size());
        assertEquals("Photos: 3 of 5", mScreen.text(R.id.photo_count));
        assertEquals("Milk", mScreen.closedText(1, R.id.closed_title));
        assertEquals("45.50+12", row(1).amount);
        assertEquals("Title missing", mScreen.closedText(3, R.id.missing));
        assertTrue(mScreen.isShown(R.id.receipt));
        assertEquals("On all 3 expenses", mScreen.text(R.id.where));
        assertEquals("Save 3", mScreen.<TextView>view(R.id.save).getText().toString());
        assertTrue(mScreen.view(R.id.save).isEnabled());
    }

    @Test
    public void rotation_keepsEverything() {
        typeThree();
        mScreen.recreate();
        assertThree();
        mScreen.tap(R.id.close);
        assertTrue("still asks", Taps.hasDialog(mScreen.fragment()));
    }

    @Test
    public void endOfTheProcess_keepsEverything_andItCanBeSaved() {
        typeThree();
        mScreen.restart();
        assertThree();
        mScreen.restart();
        assertThree();
        mScreen.openRow(3);
        mScreen.type(R.id.title, "Tea");
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        List<Expense> stored = RowsScreen.stored(mTrip);
        assertEquals(3, stored.size());
        for (Expense expense : stored) {
            assertEquals(expense.title.equals("Bus") ? 3 : 1,
                RowsScreen.photosOf(expense.id).size());
        }
    }

    @Test
    public void rowsThatAreAllClosed_stayClosed() {
        mScreen.type("Milk", "1");
        mScreen.tap(R.id.number);
        mScreen.recreate();
        assertFalse(mScreen.isShown(R.id.open_row));
        mScreen.restart();
        assertFalse(mScreen.isShown(R.id.open_row));
        assertEquals("Milk", mScreen.closedText(1, R.id.closed_title));
    }

    @Test
    public void errorsAndTheMessage_areThereAfterARotation() {
        mScreen.type("Milk", "1");
        mScreen.add("", "30");
        mScreen.tap(R.id.save);
        String message = Taps.message(mScreen.activity);
        mScreen.recreate();
        assertEquals(message, Taps.message(mScreen.activity));
        assertEquals(mContext.getString(R.string.title_missing), Objects.requireNonNull(
            mScreen.<TextInputLayout>view(R.id.title_layout).getError()).toString());
        assertTrue(mScreen.view(R.id.title).hasFocus());
    }

    @Test
    public void removedRow_comesBackAfterARotation() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        mScreen.openRow(1);
        mScreen.tap(R.id.remove);
        mScreen.recreate();
        Taps.messageButton(mScreen.activity).performClick();
        Screens.settle();
        assertEquals("Milk", mScreen.closedText(1, R.id.closed_title));
    }

    /** Android often ends an app while the camera is open. */
    @Test
    public void cameraOpen_andTheProcessEnds_thePictureGoesToItsRow() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        mScreen.openRow(1);
        mScreen.tap(R.id.add_photo);
        Taps.choose(mScreen.fragment(), 0);
        ShadowActivity.IntentForResult camera = mScreen.nextIntent();
        mScreen.takePicture(camera);
        mScreen.restart();
        mScreen.answer(camera, Activity.RESULT_OK, null);
        mScreen.waitForPhotos();
        assertEquals(1, row(1).photos.idsToSave().size());
        assertEquals(0, row(2).photos.idsToSave().size());
        assertFalse(mScreen.draft().receipt().isActive());
        assertEquals("Milk", mScreen.text(R.id.title));
        assertEquals("Photos: 1 of 5", mScreen.text(R.id.photo_count));
    }

    /** With a second window the user can open another row before the picture arrives. */
    @Test
    public void pictureArrivesWhileAnotherRowIsOpen_andGoesToItsOwn() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        mScreen.tap(R.id.add_photo);
        Taps.choose(mScreen.fragment(), 1);
        ShadowActivity.IntentForResult picker = mScreen.nextIntent();
        mScreen.openRow(1);
        mScreen.answer(picker, Activity.RESULT_OK, new Intent().setData(mScreen.picture()));
        mScreen.waitForPhotos();
        assertEquals(0, row(1).photos.idsToSave().size());
        assertEquals(1, row(2).photos.idsToSave().size());
        assertEquals(View.VISIBLE,
            mScreen.closed(2).findViewById(R.id.closed_photos).getVisibility());
    }

    @Test
    public void cameraOpenForTheReceipt_andTheProcessEnds() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        mScreen.tap(R.id.add_receipt);
        Taps.choose(mScreen.fragment(), 0);
        ShadowActivity.IntentForResult camera = mScreen.nextIntent();
        mScreen.takePicture(camera);
        mScreen.restart();
        mScreen.answer(camera, Activity.RESULT_OK, null);
        mScreen.waitForPhotos();
        assertTrue(mScreen.draft().receipt().isActive());
        assertEquals("On both expenses", mScreen.text(R.id.where));
        assertEquals(0, row(2).photos.idsToSave().size());
    }

    /** Android closes an app whose state is larger than about 1 MB. */
    @Test
    public void thirtyFullRows_areSmallEnough() {
        String note = "Ünï".repeat(700).substring(0, 2_000);
        for (int i = 1; i <= RowsDraft.MAX_ROWS; i++) {
            mScreen.type("T".repeat(196) + String.format(Locale.ROOT, "%04d", i), "1");
            mScreen.tap(R.id.add_note);
            mScreen.type(R.id.note, note);
            mScreen.addPhotos(5);
            if (i < RowsDraft.MAX_ROWS) mScreen.tap(R.id.add_row);
        }
        Bundle state = Screens.leaveAndSaveState();
        Parcel parcel = Parcel.obtain();
        parcel.writeBundle(state);
        int bytes = parcel.dataSize();
        parcel.recycle();
        assertTrue(bytes + " bytes", bytes < 500_000);
        mScreen.activity = Screens.restartFrom(state);
        Screens.waitUntil(() -> mScreen.draft().rates() != null);
        mScreen.waitForPhotos();
        assertEquals(note, mScreen.text(R.id.note));
        assertEquals(RowsDraft.MAX_ROWS, mScreen.draft().rows().size());
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        List<Expense> stored = RowsScreen.stored(mTrip);
        assertEquals(RowsDraft.MAX_ROWS, stored.size());
        assertEquals(note, stored.get(29).note);
        assertEquals(5, RowsScreen.photosOf(stored.get(29).id).size());
    }

    /** Saved, but the process ended before the screen heard of it: nothing is added twice. */
    @Test
    public void savedJustBeforeTheProcessEnds_isNotAddedTwice() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        mScreen.addReceipt();
        mScreen.view(R.id.save).performClick(); // the answer needs the main thread
        Bundle state = Screens.leaveAndSaveState();
        Screens.waitUntil(() -> RowsScreen.stored(mTrip).size() == 2);
        mScreen.activity = Screens.restartFrom(state);
        mScreen.waitUntilClosed();
        assertEquals("2 expenses added", Taps.message(mScreen.activity));
        assertEquals(2, RowsScreen.stored(mTrip).size());
        for (Expense expense : RowsScreen.stored(mTrip)) {
            UUID photo = RowsScreen.photosOf(expense.id).get(0);
            assertTrue(ExpenseRepository.getInstance().photos().file(photo).exists());
        }
        Taps.messageButton(mScreen.activity).performClick();
        Screens.waitUntil(() -> RowsScreen.stored(mTrip).isEmpty());
    }

    /** The tap on Save was the last thing that the process did: nothing is saved, and nothing lost. */
    @Test
    public void endedBeforeAnythingWasSaved_theScreenGoesOn() {
        mScreen.type("Milk", "1");
        mScreen.addReceipt();
        mDatabase.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER fail BEFORE INSERT "
            + "ON expenses BEGIN SELECT RAISE(ABORT, 'test'); END");
        mScreen.view(R.id.save).performClick();
        Bundle state = Screens.leaveAndSaveState();
        Screens.waitUntil(() -> !mScreen.viewModel().isSaving());
        mDatabase.getOpenHelper().getWritableDatabase().execSQL("DROP TRIGGER fail");
        mScreen.activity = Screens.restartFrom(state);
        Screens.waitUntil(() -> mScreen.view(R.id.save).isEnabled());
        assertEquals("Milk", mScreen.text(R.id.title));
        assertTrue(RowsScreen.stored(mTrip).isEmpty());
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        assertEquals(1, RowsScreen.photosOf(RowsScreen.stored(mTrip).get(0).id).size());
    }

    /** Also far down in the list, where not all of a row has room above the keyboard. */
    @Test
    public void theFieldWithTheCursor_staysAboveTheKeyboard() {
        RuntimeEnvironment.setFontScale(2);
        mScreen.recreate();
        mScreen.showKeyboard(270);
        mScreen.type("Lunch", "1");
        for (int i = 0; i < 5; i++) {
            mScreen.add(i == 2 ? "" : "Bus", "2");
            mScreen.showKeyboard(270);
            assertWholeFieldIsVisible(R.id.title_layout);
            mScreen.view(R.id.amount).requestFocus();
            Screens.settle();
            assertWholeFieldIsVisible(R.id.amount_layout);
        }
        mScreen.showKeyboard(0);
        mScreen.tap(R.id.save);
        mScreen.showKeyboard(270);
        assertWholeFieldIsVisible(R.id.title_layout); // with its error
    }

    private void assertWholeFieldIsVisible(@IdRes int id) {
        View field = mScreen.view(id);
        assertTrue(field.hasFocus());
        Rect visible = new Rect();
        assertTrue(field.getGlobalVisibleRect(visible));
        assertEquals(field.getHeight(), visible.height());
    }

    @Test
    public void anotherAppInBetween_changesNothing() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        mScreen.view(R.id.amount).requestFocus();
        Screens.leaveAndReturn(() -> {});
        assertEquals("Bus", mScreen.text(R.id.title));
        assertTrue(mScreen.view(R.id.amount).hasFocus());
        assertEquals("Milk", mScreen.closedText(1, R.id.closed_title));
    }

    /** The group goes in the same moment as the user taps Save. */
    @Test
    public void ifTheGroupIsGoneWhileSaving_nothingIsLost() {
        UUID food = Screens.addGroup("Food");
        mScreen.type("Milk", "1");
        mScreen.addPhotos(1);
        mScreen.add("Bus", "2");
        mScreen.addReceipt();
        ExpenseRepository.getInstance().deleteGroup(mTrip, token -> {});
        mScreen.fragment().requireView().findViewById(R.id.save).performClick();
        Screens.waitUntil(() -> !mScreen.viewModel().isSaving() && mScreen.isShown(R.id.group_gone));
        assertEquals("Bus", mScreen.text(R.id.title));
        assertEquals(2, mScreen.draft().rows().size());
        assertTrue(mScreen.draft().receipt().isActive());
        mScreen.tap(R.id.choose_group);
        Taps.pick(mScreen.fragment(), "Food");
        Screens.waitUntil(() -> mScreen.view(R.id.save).isEnabled());
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        RowsScreen.assertStored(food, "Bus", "Milk");
        assertEquals(1, RowsScreen.photosOf(RowsScreen.stored(food).get(0).id).size());
        assertEquals(2, RowsScreen.photosOf(RowsScreen.stored(food).get(1).id).size());
    }

    // Tags

    /** TAG-9, 12, 22: each row has its own, and text that is not a tag yet is not lost either. */
    @Test
    public void tags_andUnfinishedText_surviveInEveryRow() {
        mScreen.type("Milk", "1");
        mScreen.tap(R.id.tags);
        View rows = mScreen.fragment().requireView();
        TagSheet.type(rows, "Goa,Wo");
        mScreen.add("Bus", "2");
        assertTrue(TagSheet.chosen(rows).isEmpty());
        assertEquals("", mScreen.text(R.id.tags_text));
        assertTrue(mScreen.isShown(R.id.tags));
        assertEquals(View.VISIBLE, mScreen.closed(1).findViewById(R.id.closed_tags).getVisibility());
        String spoken = mScreen.closed(1).getContentDescription().toString();
        assertTrue(spoken, spoken.contains(
            mScreen.activity.getString(R.string.tags_names, "Goa, Wo")));
        mScreen.tap(R.id.tags);
        TagSheet.type(rows, "Fun,go");

        mScreen.recreate();
        assertUnfinishedTags();
        mScreen.restart();
        assertUnfinishedTags();
        assertEquals("[]", names(mDatabase.tagDao().all()));
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        List<Expense> stored = RowsScreen.stored(mTrip);
        assertEquals("Bus", stored.get(0).title);
        assertEquals("[Fun, go]", tagsOf(stored.get(0)));
        assertEquals("[Goa, Wo]", tagsOf(stored.get(1)));
    }

    private void assertUnfinishedTags() {
        Screens.waitUntil(() -> TagSheet.chosen(mScreen.fragment().requireView())
            .equals(List.of("Fun")));
        assertEquals("go", mScreen.text(R.id.tags_text));
        assertTrue(mScreen.isShown(R.id.tags_text));
        mScreen.openRow(1);
        assertEquals(List.of("Goa", "Wo"), TagSheet.chosen(mScreen.fragment().requireView()));
        mScreen.openRow(2);
        // It became a tag when its row was closed.
        assertEquals(List.of("Fun", "go"), TagSheet.chosen(mScreen.fragment().requireView()));
        TagSheet.tap(mScreen.fragment().requireView(), R.id.tags_chosen, "go");
        TagSheet.type(mScreen.fragment().requireView(), "go");
    }

    /** TAG-22: not empty, so it is not left out silently. */
    @Test
    public void aRowWithNothingButTags_isIncomplete() {
        mScreen.type("Milk", "1");
        mScreen.add("", "");
        assertEquals("Save", mScreen.<TextView>view(R.id.save).getText().toString().substring(0, 4));
        mScreen.tap(R.id.tags);
        TagSheet.type(mScreen.fragment().requireView(), "G");
        assertEquals("Save 2", mScreen.<TextView>view(R.id.save).getText().toString());
        mScreen.tap(R.id.save);
        assertFalse(mScreen.isClosed());
        assertEquals(0, RowsScreen.stored(mTrip).size());
    }

    @Test
    public void aTagThatIsTooLong_opensItsRow() {
        mScreen.type("Milk", "1");
        mScreen.tap(R.id.tags);
        String name = "a name that is longer than thirty characters";
        TagSheet.type(mScreen.fragment().requireView(), name);
        mScreen.add("Bus", "2");
        assertEquals(mScreen.activity.getString(R.string.rows_tag_too_long),
            mScreen.closedText(1, R.id.missing));
        mScreen.tap(R.id.save);
        assertFalse(mScreen.isClosed());
        assertEquals("Milk", mScreen.text(R.id.title));
        assertEquals(name, mScreen.text(R.id.tags_text));
        assertTrue(mScreen.view(R.id.tags_text).hasFocus());
        assertTrue(((TextInputLayout) mScreen.view(R.id.tags_layout)).getError() != null);
        assertEquals(0, RowsScreen.stored(mTrip).size());
        mScreen.type(R.id.tags_text, "short");
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        assertEquals("[short]", tagsOf(RowsScreen.stored(mTrip).get(1)));
    }

    private String tagsOf(Expense expense) {
        return Tags.of(mDatabase.tagDao().all()).names(mDatabase.tagDao().of(expense.id)).toString();
    }

    private static String names(List<Tag> tags) {
        return Tags.of(tags).all().toString();
    }

    // The app lock

    /** ROW-34 */
    @Test
    public void withTheLock_nothingIsVisible_andAfterThePinAllIsThere() {
        FakeSecurityClock clock = new FakeSecurityClock();
        LockTests.startProcess(clock);
        LockTests.turnOn();
        AppLock.unlock();
        mScreen.recreate(); // the lock begins with this activity
        Window window = Objects.requireNonNull(mScreen.fragment().requireDialog().getWindow());
        assertTrue("not in the recent apps", LockTests.isSecure(window));
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");

        // The picker does not lock the app.
        mScreen.tap(R.id.add_photo);
        Taps.choose(mScreen.fragment(), 1);
        ShadowActivity.IntentForResult picker = mScreen.nextIntent();
        Screens.leaveAndReturn(() -> clock.advance(60_000));
        assertFalse(AppLock.isLocked());
        mScreen.answer(picker, Activity.RESULT_OK, new Intent().setData(mScreen.picture()));
        mScreen.waitForPhotos();
        assertEquals("Photos: 1 of 5", mScreen.text(R.id.photo_count));

        // Leaving does, also while the rows are being saved.
        mScreen.fragment().requireView().findViewById(R.id.save).performClick();
        Screens.leaveAndReturn(() -> clock.advance(60_000));
        assertTrue(AppLock.isLocked());
        Screens.waitUntil(() -> RowsScreen.stored(mTrip).size() == 2);
        Screens.settle();
        assertNull(mScreen.activity.findViewById(com.google.android.material.R.id.snackbar_text));
        AppLock.unlock();
        mScreen.waitUntilClosed();
        assertEquals("2 expenses added", Taps.message(mScreen.activity));
    }

    @Test
    public void whileLocked_theRowsAreCovered() {
        FakeSecurityClock clock = new FakeSecurityClock();
        LockTests.startProcess(clock);
        LockTests.turnOn();
        AppLock.unlock();
        mScreen.recreate();
        mScreen.type("Milk", "1");
        Screens.leaveAndReturn(() -> clock.advance(60_000));
        assertTrue(AppLock.isLocked());
        Dialog rows = mScreen.fragment().requireDialog();
        LockTests.assertCovered(rows);
        AppLock.unlock();
        Screens.settle();
        LockTests.assertUncovered(rows);
        assertEquals("Milk", mScreen.text(R.id.title));
        assertEquals("1", mScreen.text(R.id.amount));
    }
}
