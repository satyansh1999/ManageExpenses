package androidsamples.java.ManageExpenses.ui.rows;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.RowsScreen;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.photos.PhotoViewer;

/** The receipt that several new expenses share. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ReceiptScreenTest {
    @Rule public final Screens screens = new Screens();

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private ExpenseDatabase mDatabase;
    private UUID mTrip;
    private RowsScreen mScreen;

    @Before
    public void open() {
        NoWork.start(mContext);
        RowsScreen.prepareCamera();
        for (File file : files()) assertTrue(file.delete());
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        ExpenseRepository.setInstance(
            new ExpenseRepository(mContext, mDatabase, LocalDateTime::now));
        mTrip = Screens.addGroup("Trip");
        mScreen = RowsScreen.open(Screens.open(), mTrip, "Trip");
    }

    private static File[] files() {
        File directory = ExpenseRepository.getInstance().photos().file(UUID.randomUUID())
            .getParentFile();
        File[] files = directory.listFiles();
        return files == null ? new File[0] : files;
    }

    private void saveAndWait() {
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
    }

    private String where() {
        return mScreen.text(R.id.where);
    }

    /** Example E9. */
    @Test
    public void e9_goesToTheRowsWithRoom_andEachGetsAFileOfItsOwn() {
        mScreen.type("None", "1");
        mScreen.add("Four", "2");
        mScreen.addPhotos(4);
        mScreen.add("Five", "3");
        mScreen.addPhotos(5);
        mScreen.addReceipt();
        assertEquals("On 2 of 3 expenses. One already has 5 photos.", where());
        assertEquals(mContext.getString(R.string.receipt_no_room), mScreen.text(R.id.photo_hint));
        assertEquals("Photos: 5 of 5", mScreen.text(R.id.photo_count));
        mScreen.openRow(2);
        assertEquals("Photos: 5 of 5", mScreen.text(R.id.photo_count));
        assertFalse("no room for more", mScreen.isShown(R.id.add_photo));
        assertFalse(mScreen.isShown(R.id.photo_hint));
        mScreen.openRow(1);
        assertEquals("Photos: 1 of 5", mScreen.text(R.id.photo_count));
        assertEquals("Photo 1 of 1, " + mContext.getString(R.string.receipt_for_all),
            mScreen.inStrip(1, R.id.photo).getContentDescription());

        // Taken away from the first one only.
        mScreen.inStrip(1, R.id.change).performClick();
        Screens.settle();
        assertEquals("On 1 of 3 expenses. One already has 5 photos.", where());
        assertEquals("Photos: 0 of 5", mScreen.text(R.id.photo_count));
        assertEquals(mContext.getString(R.string.receipt_bring_back),
            mScreen.inStrip(1, R.id.change).getContentDescription());
        assertFalse(mScreen.isShown(R.id.removed_hint));
        saveAndWait();
        List<Expense> stored = RowsScreen.stored(mTrip);
        Set<UUID> all = new HashSet<>();
        int[] counts = new int[3];
        for (int i = 0; i < 3; i++) {
            List<UUID> photos = RowsScreen.photosOf(stored.get(i).id);
            counts[i] = photos.size();
            all.addAll(photos);
        }
        assertEquals("Five", 5, counts[0]);
        assertEquals("Four", 5, counts[1]);
        assertEquals("None", 0, counts[2]);
        assertEquals(10, all.size());
        waitForFiles(10);
    }

    private void waitForFiles(int count) {
        Screens.waitUntil(() -> files().length == count);
    }

    @Test
    public void onNoRow_itSaysSoInWords() {
        mScreen.type("Milk", "1");
        mScreen.addReceipt();
        mScreen.inStrip(1, R.id.change).performClick();
        Screens.settle();
        assertEquals("Not on this expense", where());
        mScreen.add("Bus", "2");
        assertEquals("On 1 of 2 expenses", where());
        mScreen.inStrip(1, R.id.change).performClick();
        Screens.settle();
        assertEquals("On none of the expenses", where());
    }

    @Test
    public void addedFirst_goesToEveryRowThatComes_andAloneIsNotSaved() {
        mScreen.addReceipt();
        assertEquals(mContext.getString(R.string.receipt_on_none_yet), where());
        assertFalse(mScreen.view(R.id.save).isEnabled());
        assertEquals(mContext.getString(R.string.receipt_replace),
            mScreen.view(R.id.add_receipt).getContentDescription());
        mScreen.type("Milk", "1");
        assertEquals(mContext.getString(R.string.receipt_on_this), where());
        mScreen.add("Bus", "2");
        assertEquals(mContext.getString(R.string.receipt_on_both), where());
        mScreen.tap(R.id.add_row);
        assertEquals("an empty row does not count",
            mContext.getString(R.string.receipt_on_both), where());
        assertEquals(View.VISIBLE,
            mScreen.closed(1).findViewById(R.id.closed_photos).getVisibility());
        saveAndWait();
        List<Expense> stored = RowsScreen.stored(mTrip);
        assertEquals(2, stored.size());
        UUID first = RowsScreen.photosOf(stored.get(0).id).get(0);
        UUID second = RowsScreen.photosOf(stored.get(1).id).get(0);
        assertNotEquals(first, second);
        waitForFiles(2);
    }

    @Test
    public void removedForAll_comesBackToThoseThatHadIt() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        mScreen.addReceipt();
        mScreen.inStrip(1, R.id.change).performClick();
        Screens.settle();
        assertEquals("On 1 of 2 expenses", where());
        mScreen.tap(R.id.change_receipt);
        assertEquals(mContext.getString(R.string.receipt_removed), where());
        assertFalse(mScreen.isShown(R.id.photos));
        assertEquals(mContext.getString(R.string.receipt_for_all),
            mScreen.view(R.id.add_receipt).getContentDescription());
        mScreen.recreate();
        assertEquals(mContext.getString(R.string.receipt_removed), where());
        mScreen.tap(R.id.change_receipt);
        assertEquals("On 1 of 2 expenses", where());
        mScreen.tap(R.id.change_receipt);
        saveAndWait();
        for (Expense expense : RowsScreen.stored(mTrip)) {
            assertTrue(RowsScreen.photosOf(expense.id).isEmpty());
        }
        waitForFiles(0);
    }

    /** RCP-6 */
    @Test
    public void another_takesItsPlace_whereItIs() {
        mScreen.type("Milk", "1");
        mScreen.add("Bus", "2");
        mScreen.addReceipt();
        mScreen.inStrip(1, R.id.change).performClick();
        Screens.settle();
        UUID before = mScreen.draft().receipt().id();
        mScreen.addReceipt();
        assertNotEquals(before, mScreen.draft().receipt().id());
        assertEquals("On 1 of 2 expenses", where());
        saveAndWait();
        List<Expense> stored = RowsScreen.stored(mTrip);
        assertEquals(0, RowsScreen.photosOf(stored.get(0).id).size());
        assertEquals(1, RowsScreen.photosOf(stored.get(1).id).size());
        waitForFiles(1);
    }

    /** RCP-8 */
    @Test
    public void onePictureThatCannotBeRead_changesNothing() throws IOException {
        mScreen.type("Milk", "1");
        mScreen.addReceipt();
        UUID before = mScreen.draft().receipt().id();
        File broken = new File(mContext.getCacheDir(), "broken.jpg");
        Files.write(broken.toPath(), "no picture".getBytes());
        mScreen.tap(R.id.add_receipt);
        Taps.choose(mScreen.fragment(), 1);
        mScreen.pick(Uri.fromFile(broken));
        mScreen.waitForPhotos();
        assertEquals(before, mScreen.draft().receipt().id());
        assertEquals(mContext.getString(R.string.receipt_on_this), where());
        assertTrue(mScreen.isShown(R.id.receipt_problem));
        assertEquals(mContext.getString(R.string.photo_unreadable),
            mScreen.text(R.id.receipt_problem));
        saveAndWait();
        assertEquals(1, RowsScreen.photosOf(RowsScreen.stored(mTrip).get(0).id).size());
    }

    /** ROW-22 */
    @Test
    public void whileItIsBeingCopied_saveWaits_andSaysWhy() {
        mScreen.type("Milk", "1");
        mScreen.tap(R.id.add_receipt);
        Taps.choose(mScreen.fragment(), 1);
        CountDownLatch busy = new CountDownLatch(1);
        ReflectionHelpers.<Executor>getField(ExpenseRepository.getInstance().photos(), "mExecutor")
            .execute(() -> {
                try {
                    busy.await();
                } catch (InterruptedException e) {
                    throw new AssertionError(e);
                }
            });
        mScreen.pick(mScreen.picture());
        assertFalse(mScreen.view(R.id.save).isEnabled());
        assertTrue(mScreen.isShown(R.id.status));
        assertEquals(mContext.getString(R.string.rows_adding_photo), mScreen.text(R.id.status));
        assertTrue(mScreen.isShown(R.id.progress));
        busy.countDown();
        mScreen.waitForPhotos();
        assertTrue(mScreen.view(R.id.save).isEnabled());
        assertFalse(mScreen.isShown(R.id.status));
    }

    /** ROW-25, RCP-9 */
    @Test
    public void ifSavingFails_allPhotosStay_andTheNextTryWorks() {
        mScreen.type("Milk", "1");
        mScreen.addPhotos(1);
        mScreen.add("Bus", "2");
        mScreen.addReceipt();
        mDatabase.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER fail BEFORE INSERT "
            + "ON expense_photos BEGIN SELECT RAISE(ABORT, 'test'); END");
        mScreen.tap(R.id.save);
        assertEquals(mContext.getString(R.string.save_failed), Taps.message(mScreen.activity));
        Screens.waitUntil(() -> mScreen.view(R.id.save).isEnabled());
        assertTrue(RowsScreen.stored(mTrip).isEmpty());
        waitForFiles(2);
        mDatabase.getOpenHelper().getWritableDatabase().execSQL("DROP TRIGGER fail");
        saveAndWait();
        List<Expense> stored = RowsScreen.stored(mTrip);
        assertEquals(1, RowsScreen.photosOf(stored.get(0).id).size());
        assertEquals(2, RowsScreen.photosOf(stored.get(1).id).size());
        waitForFiles(3);
    }

    @Test
    public void leaving_asksForAReceiptAlone_andDeletesAllFiles() {
        mScreen.addReceipt();
        mScreen.tap(R.id.close);
        AlertDialog question = (AlertDialog) Taps.dialogOf(mScreen.fragment()).requireDialog();
        assertEquals(mContext.getString(R.string.receipt_discard),
            ((TextView) question.findViewById(androidx.appcompat.R.id.alertTitle)).getText()
                .toString());
        question.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        Screens.settle();
        mScreen.type("Milk", "1");
        mScreen.addPhotos(2);
        waitForFiles(3);
        mScreen.tap(R.id.close);
        Taps.confirm(mScreen.fragment());
        assertTrue(mScreen.isClosed());
        waitForFiles(0);
    }

    @Test
    public void tapOnTheCard_showsItLarge() {
        mScreen.addReceipt();
        assertEquals(1, ((ViewGroup) mScreen.view(R.id.rows)).getChildCount());
        Taps.twice(mScreen.view(R.id.thumbnail));
        assertTrue(Taps.dialogOf(mScreen.fragment()) instanceof PhotoViewer);
        assertEquals(1, mScreen.fragment().getChildFragmentManager().getFragments().size());
    }
}
