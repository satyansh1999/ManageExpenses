package androidsamples.java.ManageExpenses.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.exifinterface.media.ExifInterface;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.work.testing.WorkManagerTestInitHelper;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.PhotoTests;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.photos.PhotoZoom;
import androidsamples.java.ManageExpenses.ui.photos.ZoomView;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The note and the photos in the editor of an expense, and the photos on the whole screen. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NotePhotoEditorTest {
    @Rule public final Screens screens = new Screens();

    private static final LocalDateTime DATE = LocalDateTime.of(2026, 2, 14, 12, 30, 15);

    private final Application mApp = ApplicationProvider.getApplicationContext();
    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mTrip;
    private int mPictures;

    @Before
    public void openApp() {
        // It remembers the directories of the test before.
        ReflectionHelpers.<Map<?, ?>>getStaticField(FileProvider.class, "sCache").clear();
        // A new rule starts the background work.
        WorkManagerTestInitHelper.initializeTestWorkManager(
            ApplicationProvider.getApplicationContext());
        addCameraApp();
        mRepository = ExpenseRepository.getInstance();
        mTrip = Screens.addGroup("Goa trip");
        mActivity = Screens.open();
    }

    // Note

    @Test
    public void note_isOneTapAway_savedAndChanged() {
        openNew();
        assertGone(R.id.note_layout);
        assertGone(R.id.photo_count);
        type(R.id.title, "Dinner");
        type(R.id.amount, "5");
        Taps.twice(view(R.id.add_note));
        assertVisible(R.id.note_layout);
        assertGone(R.id.add_note);
        assertTrue(view(R.id.note).hasFocus());
        type(R.id.note, "with Asha\nand Ravi");
        mActivity = Screens.recreate();
        mActivity = Screens.restart();
        assertEquals("with Asha\nand Ravi", text(R.id.note));
        assertVisible(R.id.note_layout);
        save();
        assertClosed();
        assertEquals("with Asha\nand Ravi", only().note);

        openExisting(only().id);
        assertEquals("with Asha\nand Ravi", text(R.id.note));
        type(R.id.note, "  ");
        save();
        assertClosed();
        assertNull(only().note);
        openExisting(only().id);
        assertGone(R.id.note_layout);
    }

    @Test
    public void note_hasALimit_andACounterNearIt() {
        openNew();
        view(R.id.add_note).performClick();
        TextInputLayout layout = (TextInputLayout) view(R.id.note_layout);
        type(R.id.note, "x".repeat(1_799));
        assertFalse(layout.isCounterEnabled());
        type(R.id.note, "x".repeat(1_800));
        assertTrue(layout.isCounterEnabled());
        assertNull(layout.getHelperText());
        type(R.id.note, "x".repeat(3_000));
        assertEquals(2_000, text(R.id.note).length());
        assertEquals("A note can have up to 2,000 characters", layout.getHelperText().toString());
        type(R.id.note, "x".repeat(1_999) + "🍵");
        assertEquals("no half emoji", "x".repeat(1_999), text(R.id.note));
        assertTrue(layout.getHelperText() != null);
        type(R.id.note, "short");
        assertFalse(layout.isCounterEnabled());
        assertNull(layout.getHelperText());
    }

    // Adding photos

    @Test
    public void addButton_offersCameraAndPicker_onceForADoubleTap() {
        openNew();
        Taps.twice(view(R.id.add_photo));
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        assertEquals("Take a photo", Taps.options(screen()).getAdapter().getItem(0));
        assertEquals("Choose photos", Taps.options(screen()).getAdapter().getItem(1));
        mActivity = Screens.recreate();
        Taps.choose(screen(), 1);
        Intent picker = nextIntent().intent;
        assertEquals(MediaStore.ACTION_PICK_IMAGES, picker.getAction());
        assertEquals("image/*", picker.getType());
        assertEquals(5, picker.getIntExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 0));
    }

    @Test
    public void withoutACameraApp_thePickerOpensAtOnce() {
        removeCameraApp();
        openNew();
        Taps.twice(view(R.id.add_photo));
        assertFalse(Taps.hasDialog(screen()));
        assertEquals(MediaStore.ACTION_PICK_IMAGES, nextIntent().intent.getAction());
        assertNull("the second tap", shadowOf(mActivity).getNextStartedActivityForResult());
    }

    @Test
    public void picked_shown_andSavedWithTheExpense() throws Exception {
        openNew();
        type(R.id.title, "Dinner");
        type(R.id.amount, "5");
        pick(picture(), picture());
        waitForPhotos(2);
        assertEquals("Photos: 2 of 5", text(R.id.photo_count));
        assertEquals("Photo 1 of 2", description(0, R.id.photo));
        assertEquals("Remove photo 2", description(1, R.id.change));
        assertEquals("nothing saved yet", 0, expenses().size());
        mActivity = Screens.recreate();
        waitForPhotos(2);
        Taps.twice(view(R.id.save));
        assertClosed();
        assertEquals(2, photosOf(only().id).size());
        assertEquals(2, files().size());

        openExisting(only().id);
        waitForPhotos(2);
        view(R.id.add_photo).performClick();
        Taps.choose(screen(), 1);
        ShadowActivity.IntentForResult picker = nextIntent();
        assertEquals("no more than fit",
            3, picker.intent.getIntExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 0));
        answer(picker, Activity.RESULT_CANCELED, null);
        waitForPhotos(2);
    }

    @Test
    public void takenPhoto_leavesNoFileBehind() throws Exception {
        openNew();
        type(R.id.title, "Dinner");
        type(R.id.amount, "5");
        ShadowActivity.IntentForResult camera = openCamera();
        int flags = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        assertEquals(flags, camera.intent.getFlags() & flags);
        takePicture(camera);
        answer(camera, Activity.RESULT_OK, null);
        waitForPhotos(1);
        assertEquals(0, cameraFiles().length);
        save();
        assertClosed();
        assertEquals(1, photosOf(only().id).size());

        openNew();
        camera = openCamera();
        takePicture(camera); // and then Back
        answer(camera, Activity.RESULT_CANCELED, null);
        assertGone(R.id.photos);
        assertEquals(0, cameraFiles().length);
    }

    /** Android often closes the app while the camera is open, because that needs much memory. */
    @Test
    public void whenAndroidClosesTheAppBehindTheCamera_nothingIsLost() throws Exception {
        openNew();
        type(R.id.title, "Dinner");
        type(R.id.amount, "5");
        view(R.id.add_note).performClick();
        type(R.id.note, "with Asha");
        pick(picture());
        waitForPhotos(1);
        ShadowActivity.IntentForResult camera = openCamera();
        takePicture(camera);
        mActivity = Screens.restart();
        answer(camera, Activity.RESULT_OK, null);
        waitForPhotos(2);
        assertEquals("Dinner", text(R.id.title));
        assertEquals("with Asha", text(R.id.note));
        save();
        assertClosed();
        assertEquals("with Asha", only().note);
        assertEquals(2, photosOf(only().id).size());
        for (UUID id : photosOf(only().id)) assertTrue(mRepository.photos().file(id).exists());
    }

    @Test
    public void whenAndroidClosesTheAppBehindThePicker_theResultArrives() throws Exception {
        openNew();
        view(R.id.add_photo).performClick();
        Taps.choose(screen(), 1);
        ShadowActivity.IntentForResult picker = nextIntent();
        mActivity = Screens.restart();
        answer(picker, Activity.RESULT_OK, new Intent().setData(picture()));
        waitForPhotos(1);
    }

    @Test
    public void whenAndroidClosesTheAppWhileAPhotoIsAdded_itIsAddedAfterwards() throws Exception {
        CountDownLatch slow = new CountDownLatch(1);
        openNew();
        pick(slowPicture(slow));
        assertTrue(photoAt(0, R.id.progress).isShown());
        mActivity = Screens.restart();
        assertEquals("Photo 1 of 1, being added", description(0, R.id.photo));
        slow.countDown();
        waitForPhotos(1);
        assertEquals(1, files().size());
    }

    @Test
    public void whileAPhotoIsAdded_savingWaits_andAddingCanBeStopped() throws Exception {
        CountDownLatch slow = new CountDownLatch(1);
        openNew();
        type(R.id.title, "Dinner");
        type(R.id.amount, "5");
        pick(slowPicture(slow));
        assertEquals("Photos: 1 of 5, adding…", text(R.id.photo_count));
        assertFalse(view(R.id.save).isEnabled());
        assertFalse(photoAt(0, R.id.photo).isClickable());
        Screens.picture(mActivity, "photo_adding");
        assertEquals("Do not add photo 1", description(0, R.id.change));
        Taps.twice(photoAt(0, R.id.change));
        assertGone(R.id.photos);
        assertTrue(view(R.id.save).isEnabled());
        slow.countDown();
        waitForStore();
        assertEquals(0, files().size());
        assertGone(R.id.photo_problem);
        save();
        assertClosed();
        assertEquals(0, photosOf(only().id).size());
    }

    // Failures

    @Test
    public void unreadablePictures_areExplained_andTheOthersAdded() throws Exception {
        File text = new File(mApp.getCacheDir(), "text.txt");
        Files.write(text.toPath(), "no picture".getBytes());
        openNew();
        pick(Uri.fromFile(text), picture());
        waitForPhotos(1);
        assertVisible(R.id.photo_problem);
        assertEquals("This picture cannot be read.", text(R.id.photo_problem));
        mActivity = Screens.recreate();
        assertEquals("This picture cannot be read.", text(R.id.photo_problem));
        Screens.picture(mActivity, "photo_problem");
        Uri gone = Uri.fromFile(new File(mApp.getCacheDir(), "gone.jpg"));
        pick(Uri.fromFile(text), gone);
        waitForPhotos(1);
        assertEquals("2 photos were not added. Last reason: The photo could not be added.",
            text(R.id.photo_problem));
        pick(picture());
        waitForPhotos(2);
        assertGone(R.id.photo_problem);
    }

    /** Before Android 11, the user can choose more than was asked for. */
    @Test
    public void moreThanFit_areLeftOut_andThatIsSaid() throws Exception {
        openNew();
        pick(picture(), picture(), picture(), picture());
        waitForPhotos(4);
        pick(picture(), picture(), picture());
        waitForPhotos(5);
        assertEquals("An expense can have up to 5 photos. 2 were not added.",
            text(R.id.photo_problem));
        assertGone(R.id.add_photo);
        assertVisible(R.id.add_note);
        photoAt(0, R.id.change).performClick();
        Screens.settle();
        assertVisible(R.id.add_photo);
        pick(picture());
        waitForPhotos(5);
        bringBack(0);
        assertEquals("An expense can have up to 5 photos. Remove another one first.",
            text(R.id.photo_problem));
        assertEquals("Photo 1 of 6, removed", description(0, R.id.photo));
    }

    @Test
    public void withoutAnAppForIt_thatIsSaid() {
        openNew();
        view(R.id.add_photo).performClick();
        Screens.settle();
        shadowOf(mApp).checkActivities(true);
        removeCameraApp(); // uninstalled in this moment
        Taps.choose(screen(), 0);
        assertEquals("There is no app on this phone that can do this.", text(R.id.photo_problem));
        shadowOf(mApp).checkActivities(false);
        view(R.id.add_photo).performClick();
        assertEquals("works again",
            MediaStore.ACTION_PICK_IMAGES, nextIntent().intent.getAction());
    }

    // Removing

    @Test
    public void removed_canBeBroughtBack_andIsDeletedOnlyBySaving() throws Exception {
        UUID id = addWithPhotos(3);
        List<UUID> before = photosOf(id);
        openExisting(id);
        waitForPhotos(3);
        Taps.twice(photoAt(0, R.id.change)); // the second tap must not bring it back
        assertEquals("Photo 1 of 3, removed", description(0, R.id.photo));
        photoAt(1, R.id.change).performClick();
        Screens.settle();
        assertEquals("Photos: 1 of 5", text(R.id.photo_count));
        assertVisible(R.id.removed_hint);
        mActivity = Screens.restart();
        waitForPhotos(1);
        bringBack(1);
        assertEquals("Photo 2 of 3", description(1, R.id.photo));
        assertEquals("nothing deleted yet", 3, files().size());
        cancel();
        waitForStore();
        assertEquals(before, photosOf(id));
        assertEquals(3, files().size());

        openExisting(id);
        waitForPhotos(3);
        photoAt(0, R.id.change).performClick();
        Screens.settle();
        save();
        assertClosed();
        assertEquals(before.subList(1, 3), photosOf(id));
        Screens.waitUntil(() -> files().size() == 2);
    }

    @Test
    public void cancel_deletesTheNewPhotosOnly() throws Exception {
        UUID id = addWithPhotos(1);
        openExisting(id);
        waitForPhotos(1);
        pick(picture(), picture());
        waitForPhotos(3);
        assertEquals(3, files().size());
        cancel();
        Screens.waitUntil(() -> files().size() == 1);
        assertEquals(1, photosOf(id).size());

        openExisting(id); // the same with Back
        waitForPhotos(1);
        pick(picture());
        waitForPhotos(2);
        ((DialogFragment) screen()).requireDialog().onBackPressed();
        Taps.confirm(screen()); // that the new photo may go
        assertClosed();
        Screens.waitUntil(() -> files().size() == 1);
    }

    @Test
    public void newPhotosThatWereRemoved_areDeletedAfterSaving() throws Exception {
        openNew();
        type(R.id.title, "Dinner");
        type(R.id.amount, "5");
        pick(picture(), picture());
        waitForPhotos(2);
        photoAt(0, R.id.change).performClick();
        Screens.settle();
        save();
        assertClosed();
        Screens.waitUntil(() -> files().size() == 1);
        assertEquals(1, photosOf(only().id).size());
        assertTrue(mRepository.photos().file(photosOf(only().id).get(0)).exists());
    }

    /** Leaving before the database has answered must not delete what it is just saving. */
    @Test
    public void leavingWhileSaving_keepsThePhotos() throws Exception {
        for (int i = 0; i < 10; i++) {
            UUID trip = mTrip;
            openNew();
            type(R.id.title, "Dinner");
            type(R.id.amount, "5");
            pick(picture());
            waitForPhotos(1);
            View save = view(R.id.save);
            View cancel = view(R.id.cancel);
            save.performClick();
            cancel.performClick(); // before the main thread gets the answer
            assertClosed();
            int count = i + 1;
            Await.value(mRepository.getExpenses(trip), list -> list.size() == count);
            waitForStore();
            for (Expense expense : expenses()) {
                assertEquals(1, photosOf(expense.id).size());
                assertTrue(mRepository.photos().file(photosOf(expense.id).get(0)).exists());
            }
        }
    }

    // Duplicate

    @Test
    public void duplicate_hasTheNote_butNotThePhotos_andSaysSo() throws Exception {
        UUID id = addWithPhotos(2);
        openExisting(id);
        waitForPhotos(2);
        pick(picture());
        waitForPhotos(3);
        Taps.twice(view(R.id.duplicate));
        waitForPhotos(1); // the new one was never part of the original
        assertTrue(text(R.id.copy_hint)
            .endsWith(mActivity.getString(R.string.copy_without_photos)));
        assertEquals("from the beach", text(R.id.note));
        Screens.picture(mActivity, "duplicate_with_photos");
        mActivity = Screens.restart();
        assertTrue(text(R.id.copy_hint)
            .endsWith(mActivity.getString(R.string.copy_without_photos)));
        save();
        assertClosed();
        assertEquals(2, photosOf(id).size());
        Expense copy = expenses().get(0);
        assertNotEquals(id, copy.id);
        assertEquals("from the beach", copy.note);
        assertEquals(1, photosOf(copy.id).size());

        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setCopyOf(id));
        Screens.waitUntil(() -> view(R.id.save).isEnabled()
            && text(R.id.copy_hint)
            .endsWith(mActivity.getString(R.string.copy_without_photos)));
        assertGone(R.id.photos);
    }

    @Test
    public void duplicateOfAnExpenseWithoutPhotos_saysNothingAboutThem() {
        UUID id = UUID.randomUUID();
        add(new Expense(id, mTrip, "Taxi", DATE, 100), Collections.emptyList());
        openExisting(id);
        view(R.id.duplicate).performClick();
        Screens.settle();
        assertFalse(text(R.id.copy_hint).contains("photos"));
    }

    // App lock

    @Test
    public void withTheLock_theCameraDoesNotAskForThePin_andNothingIsInScreenshots()
        throws Exception {
        FakeSecurityClock clock = new FakeSecurityClock();
        Screens.close();
        LockTests.startProcess(clock);
        LockTests.turnOn();
        AppLock.unlock();
        mActivity = Screens.open();
        openNew();
        ShadowActivity.IntentForResult camera = openCamera();
        takePicture(camera);
        Screens.leaveAndReturn(() -> clock.advance(60_000));
        assertFalse(AppLock.isLocked());
        answer(camera, Activity.RESULT_OK, null);
        waitForPhotos(1);
        view(R.id.add_photo).performClick();
        Taps.choose(screen(), 1);
        Screens.leaveAndReturn(() -> clock.advance(60_000));
        assertFalse(AppLock.isLocked());

        photoAt(0, R.id.photo).performClick();
        DialogFragment viewer = Taps.dialogOf(screen());
        assertTrue(LockTests.isSecure(viewer.requireDialog().getWindow()));
        Screens.leaveAndReturn(() -> clock.advance(60_000)); // without a reason
        assertTrue(AppLock.isLocked());
        LockTests.assertCovered(viewer.requireDialog());
        AppLock.unlock();
        LockTests.assertUncovered(viewer.requireDialog());

        // Android closed the app meanwhile. The photo opens again behind the lock screen.
        clock.advance(60_000);
        AppLock.lockNow();
        mActivity = Screens.restart();
        assertTrue(AppLock.isLocked());
        viewer = Taps.dialogOf(screen());
        LockTests.assertCovered(viewer.requireDialog());
        AppLock.unlock();
        LockTests.assertUncovered(viewer.requireDialog());
    }

    // The whole screen

    @Test
    public void viewer_turnsPagesAndZooms_withButtons() throws Exception {
        openExisting(addWithPhotos(3));
        waitForPhotos(3);
        Taps.twice(photoAt(1, R.id.photo));
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        waitForLargePhoto();
        assertEquals("2 of 3", viewerText(R.id.position));
        assertEquals("Photo 2 of 3", inViewer(R.id.position).getContentDescription());
        assertEquals("Photo 2 of 3", largePhoto().getContentDescription());
        assertFalse(inViewer(R.id.zoom_out).isEnabled());

        for (int i = 0; i < 3; i++) inViewer(R.id.zoom_in).performClick();
        assertEquals(PhotoZoom.STEP * PhotoZoom.STEP * PhotoZoom.STEP,
            largePhoto().zoom().zoom(), 0.01f);
        assertTrue(largePhoto().performAccessibilityAction(
            android.R.id.accessibilityActionScrollLeft, null));
        assertTrue(largePhoto().zoom().canShowMoreAcross(1));
        Screens.picture(mActivity, "photo_zoomed");
        for (int i = 0; i < 3; i++) inViewer(R.id.zoom_out).performClick();
        assertFalse(largePhoto().zoom().isZoomed());
        assertFalse(largePhoto().performAccessibilityAction(
            android.R.id.accessibilityActionScrollLeft, null));

        Taps.twice(inViewer(R.id.next));
        Screens.waitUntil(() -> viewerText(R.id.position).equals("3 of 3"));
        assertFalse(inViewer(R.id.next).isEnabled());
        mActivity = Screens.restart();
        assertEquals("3 of 3", viewerText(R.id.position));
        inViewer(R.id.close).performClick();
        assertFalse(Taps.hasDialog(screen()));
        assertTrue(screen() instanceof ExpenseEditorFragment);
    }

    @Test
    public void viewer_saysWhenAFileIsGone() throws Exception {
        UUID id = addWithPhotos(1);
        assertTrue(mRepository.photos().file(photosOf(id).get(0)).delete());
        openExisting(id);
        Screens.waitUntil(() -> photoAt(0, R.id.photo) != null
            && description(0, R.id.photo).equals("Photo 1 of 1, cannot be shown"));
        photoAt(0, R.id.photo).performClick();
        Screens.waitUntil(() -> inViewer(R.id.missing) != null && inViewer(R.id.missing).isShown());
        assertFalse(inViewer(R.id.zoom_in).isEnabled());
        assertEquals(View.GONE, inViewer(R.id.next).getVisibility());
        Screens.picture(mActivity, "photo_missing");
    }

    // Rows

    @Test
    public void rows_sayWhatThereIs() throws Exception {
        UUID both = addWithPhotos(2);
        add(new Expense(UUID.randomUUID(), mTrip, "Taxi", DATE, 100).withNote("to the airport"),
            Collections.emptyList());
        add(new Expense(UUID.randomUUID(), mTrip, "Tea", DATE, 100), Collections.emptyList());
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
        View list = screen().requireView();
        assertEquals("Has a note and 2 photos",
            Taps.rowIn(list, R.id.list, "Lunch").findViewById(R.id.note_or_photos)
                .getContentDescription());
        assertEquals("Has a note",
            Taps.rowIn(list, R.id.list, "Taxi").findViewById(R.id.note_or_photos)
                .getContentDescription());
        assertEquals(View.GONE,
            Taps.rowIn(list, R.id.list, "Tea").findViewById(R.id.note_or_photos).getVisibility());

        openExisting(both);
        type(R.id.note, "");
        save();
        assertClosed();
        Screens.waitUntil(() -> "Has 2 photos".contentEquals(
            Taps.rowIn(screen().requireView(), R.id.list, "Lunch")
                .findViewById(R.id.note_or_photos).getContentDescription()));
    }

    @Test
    public void repeating_takesTheNoteOver_butNotThePhotos() throws Exception {
        UUID id = addWithPhotos(2);
        openExisting(id);
        waitForPhotos(2);
        type(R.id.note, "not saved yet");
        view(R.id.repeat).performClick();
        Fragment repeat = Taps.dialogOf(screen());
        View save = repeat.requireView().findViewById(R.id.save);
        Screens.waitUntil(save::isEnabled);
        TextView note = repeat.requireView().findViewById(R.id.note);
        assertEquals("from the beach", note.getText().toString());
        save.performClick();
        Taps.confirm(repeat); // to add those of the months since then
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));

        // The editor below is as it was.
        assertEquals("not saved yet", text(R.id.note));
        waitForPhotos(2);
        assertEquals(2, photosOf(id).size());
        Screens.waitUntil(() -> items().size() > 1);
        for (ExpenseItem item : items()) {
            assertTrue(item.isRecurring);
            assertEquals("from the beach", item.expense.note);
            assertEquals(item.expense.id.equals(id) ? 2 : 0, item.photoCount);
        }
        save();
        assertClosed();
    }

    @Test
    public void rows_haveBothIcons_sideBySide() throws Exception {
        repeatOnce(addWithPhotos(1));
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
        Screens.settle();
        View row = Taps.rowIn(screen().requireView(), R.id.list, "Lunch");
        View recurring = row.findViewById(R.id.recurring_icon);
        View photo = row.findViewById(R.id.note_or_photos);
        assertTrue(recurring.isShown());
        assertTrue(photo.isShown());
        assertEquals("Recurring", recurring.getContentDescription());
        assertEquals("Has a note and 1 photo", photo.getContentDescription());
        assertTrue(recurring.getRight() <= photo.getLeft());
    }

    /** Makes a rule from the expense that adds no other. */
    private void repeatOnce(UUID id) {
        LocalDate day = DATE.toLocalDate();
        RecurringRule rule = RecurringRule.create("Lunch", 1_250, null, null, null, mTrip,
            RecurringRule.Unit.MONTH, 1, day, day);
        assertTrue(Await.<RecurringResult>result(
            done -> mRepository.addRuleFrom(id, rule, done)).isSaved());
    }

    private List<ExpenseItem> items() {
        return Await.value(mRepository.getExpenseItems(mTrip));
    }

    // Pictures to look at

    @Test
    public void pictures() throws Exception {
        UUID id = addWithPhotos(3);
        repeatOnce(id); // so that its row has both icons
        add(new Expense(UUID.randomUUID(), mTrip, "Taxi", DATE.minusDays(1), 34_050)
            .withNote("to the airport"), Collections.emptyList());
        add(new Expense(UUID.randomUUID(), mTrip, "Tea", DATE.minusDays(2), 1_050),
            Collections.emptyList());
        String[] names = {"light", "dark", "large_font", "large_font_landscape", "landscape"};
        for (String name : names) {
            Screens.close();
            RuntimeEnvironment.setQualifiers(
                name.contains("landscape") ? Screens.LANDSCAPE : Screens.PHONE);
            RuntimeEnvironment.setFontScale(name.startsWith("large_font") ? 2 : 1);
            Screens.use(ColourTheme.NAVY,
                name.equals("dark") ? ThemePrefs.Mode.DARK : ThemePrefs.Mode.LIGHT);
            mActivity = Screens.open();
            Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mTrip, "Goa trip"));
            Screens.waitUntil(() -> {
                RecyclerView list = screen().requireView().findViewById(R.id.list);
                return list != null && list.getChildCount() > 1;
            });
            Screens.picture(mActivity, "photos_rows_" + name);
            openNew();
            scrollToEnd();
            Screens.picture(mActivity, "photos_new_" + name);
            cancel();
            openExisting(id);
            waitForPhotos(3);
            waitForThumbnails();
            photoAt(0, R.id.change).performClick();
            Screens.settle();
            Screens.picture(mActivity, "photos_editor_top_" + name);
            scrollToEnd();
            Screens.picture(mActivity, "photos_editor_" + name);
            view(R.id.add_photo).performClick();
            Screens.picture(mActivity, "photos_add_" + name);
            Taps.dialogOf(screen()).dismiss();
            Screens.settle();
            photoAt(1, R.id.photo).performClick();
            waitForLargePhoto();
            Screens.picture(mActivity, "photos_viewer_" + name);
        }
    }

    private void scrollToEnd() {
        View fields = view(R.id.fields);
        fields.scrollTo(0, 100_000);
        Screens.settle();
    }

    // Helpers: pictures and other apps

    private Uri picture() throws IOException {
        return Uri.fromFile(PhotoTests.picture(mApp, "picture" + mPictures++ + ".jpg", 600, 900,
            ExifInterface.ORIENTATION_NORMAL));
    }

    /** One that arrives only after the latch, as from a slow cloud. */
    private Uri slowPicture(CountDownLatch latch) throws IOException {
        File file = new File(picture().getPath());
        Uri uri = Uri.parse("content://slow/picture");
        shadowOf(mApp.getContentResolver()).registerInputStreamSupplier(uri, () -> {
            try {
                InputStream in = Files.newInputStream(file.toPath());
                latch.await();
                return in;
            } catch (IOException | InterruptedException e) {
                throw new AssertionError(e);
            }
        });
        return uri;
    }

    private ComponentName camera() {
        return new ComponentName("camera", "camera.Activity");
    }

    private void addCameraApp() {
        shadowOf(mApp.getPackageManager()).addActivityIfNotPresent(camera());
        IntentFilter filter = new IntentFilter(MediaStore.ACTION_IMAGE_CAPTURE);
        filter.addCategory(Intent.CATEGORY_DEFAULT);
        shadowOf(mApp.getPackageManager()).addIntentFilterForActivity(camera(), filter);
    }

    private void removeCameraApp() {
        shadowOf(mApp.getPackageManager()).removeActivity(camera());
    }

    private ShadowActivity.IntentForResult nextIntent() {
        Screens.settle();
        ShadowActivity.IntentForResult next = shadowOf(mActivity).getNextStartedActivityForResult();
        assertTrue("nothing opened", next != null);
        return next;
    }

    /** Also when the activity is not the one that asked, because Android has closed that one. */
    private void answer(ShadowActivity.IntentForResult request, int result, @Nullable Intent data) {
        shadowOf(mActivity).internalCallDispatchActivityResult(
            null, request.requestCode, result, data);
        Screens.settle();
    }

    private void pick(Uri... pictures) {
        view(R.id.add_photo).performClick();
        Taps.choose(screen(), 1);
        Intent data = new Intent();
        ClipData clip = ClipData.newRawUri(null, pictures[0]);
        for (int i = 1; i < pictures.length; i++) clip.addItem(new ClipData.Item(pictures[i]));
        data.setClipData(clip);
        answer(nextIntent(), Activity.RESULT_OK, data);
    }

    private ShadowActivity.IntentForResult openCamera() {
        view(R.id.add_photo).performClick();
        Taps.choose(screen(), 0);
        ShadowActivity.IntentForResult camera = nextIntent();
        assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, camera.intent.getAction());
        return camera;
    }

    private void takePicture(ShadowActivity.IntentForResult camera) throws IOException {
        Uri target = camera.intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT);
        try (OutputStream out = mApp.getContentResolver().openOutputStream(target)) {
            Files.copy(new File(picture().getPath()).toPath(), out);
        }
        assertEquals(1, cameraFiles().length);
    }

    private String[] cameraFiles() {
        String[] files = new File(mApp.getCacheDir(), "camera").list();
        return files == null ? new String[0] : files;
    }

    private List<String> files() {
        String[] files = new File(mApp.getFilesDir(), "photos").list();
        return files == null ? new ArrayList<>() : List.of(files);
    }

    /** Until the thread of the photos has done everything so far. */
    private void waitForStore() {
        Await.<android.graphics.Bitmap>result(
            done -> mRepository.photos().load(UUID.randomUUID(), 1, done));
        Screens.settle();
    }

    // Helpers: expenses

    private void add(Expense expense, List<UUID> photos) {
        assertTrue(Await.<Boolean>result(done -> mRepository.addExpense(expense, photos, done)));
    }

    private UUID addWithPhotos(int count) throws IOException {
        List<UUID> photos = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Uri picture = picture();
            photos.add(Await.<UUID>result(done -> mRepository.photos().add(picture, done)));
        }
        Expense expense = new Expense(UUID.randomUUID(), mTrip, "Lunch", DATE, 1_250)
            .withNote("from the beach");
        add(expense, photos);
        return expense.id;
    }

    private List<UUID> photosOf(UUID expense) {
        return Await.result(done -> mRepository.loadPhotoIds(expense, done));
    }

    private List<Expense> expenses() {
        return Await.value(mRepository.getExpenses(mTrip));
    }

    private Expense only() {
        List<Expense> expenses = expenses();
        assertEquals(1, expenses.size());
        return expenses.get(0);
    }

    // Helpers: the editor

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private void openNew() {
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip));
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
    }

    private void openExisting(UUID id) {
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
    }

    private void save() {
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        view(R.id.save).performClick();
        Screens.settle();
    }

    private void cancel() {
        view(R.id.cancel).performClick();
        assertClosed();
    }

    private void assertClosed() {
        Screens.waitUntil(() -> !(screen() instanceof ExpenseEditorFragment));
    }

    private View view(int id) {
        return screen().requireView().findViewById(id);
    }

    private String text(int id) {
        return ((TextView) view(id)).getText().toString();
    }

    private void type(int field, String text) {
        ((EditText) view(field)).setText(text);
        Screens.settle();
    }

    private void assertVisible(int id) {
        assertEquals(View.VISIBLE, view(id).getVisibility());
    }

    private void assertGone(int id) {
        assertEquals(View.GONE, view(id).getVisibility());
    }

    /** Until so many photos are there and none is being added. */
    private void waitForPhotos(int count) {
        Screens.waitUntil(() -> view(R.id.photos).getVisibility() == View.VISIBLE
            && text(R.id.photo_count).equals("Photos: " + count + " of 5"));
    }

    private void waitForThumbnails() {
        Screens.waitUntil(() -> {
            ViewGroup photos = (ViewGroup) view(R.id.photos);
            for (int i = 0; i < photos.getChildCount(); i++) {
                android.widget.ImageView photo = photos.getChildAt(i).findViewById(R.id.photo);
                if (photo.getDrawable() == null) return false;
            }
            return photos.getChildCount() > 0;
        });
    }

    @Nullable
    private View photoAt(int position, int id) {
        RecyclerView photos = (RecyclerView) view(R.id.photos);
        photos.scrollToPosition(position);
        RecyclerView.ViewHolder[] holder = new RecyclerView.ViewHolder[1];
        Screens.waitUntil(() -> {
            photos.measure(View.MeasureSpec.makeMeasureSpec(
                    photos.getWidth(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            photos.layout(photos.getLeft(), photos.getTop(), photos.getRight(),
                photos.getTop() + photos.getMeasuredHeight());
            holder[0] = photos.findViewHolderForAdapterPosition(position);
            return holder[0] != null;
        });
        return holder[0].itemView.findViewById(id);
    }

    private String description(int position, int id) {
        return photoAt(position, id).getContentDescription().toString();
    }

    private void bringBack(int position) {
        assertEquals("Bring back photo " + (position + 1), description(position, R.id.change));
        photoAt(position, R.id.change).performClick();
        Screens.settle();
    }

    // Helpers: the whole screen

    private View inViewer(int id) {
        return Taps.dialogOf(screen()).requireView().findViewById(id);
    }

    private String viewerText(int id) {
        return ((TextView) inViewer(id)).getText().toString();
    }

    private ZoomView largePhoto() {
        ViewGroup pager = (ViewGroup) inViewer(R.id.photos);
        RecyclerView pages = (RecyclerView) pager.getChildAt(0);
        int current = ((androidx.viewpager2.widget.ViewPager2) pager).getCurrentItem();
        RecyclerView.ViewHolder page = pages.findViewHolderForAdapterPosition(current);
        return page == null ? null : page.itemView.findViewById(R.id.photo);
    }

    private void waitForLargePhoto() {
        Screens.waitUntil(() -> largePhoto() != null && largePhoto().hasPhoto());
    }
}
