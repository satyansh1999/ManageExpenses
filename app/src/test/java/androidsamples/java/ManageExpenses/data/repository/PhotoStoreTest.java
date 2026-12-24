package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;

import androidx.exifinterface.media.ExifInterface;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.PhotoTests;

/** Adding, showing and deleting photos, with real pictures. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PhotoStoreTest {
    private static final long LATER = PhotoStore.ORPHAN_AGE_MS + 60_000;

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private LocalDateTime mNow = LocalDateTime.of(2026, 3, 15, 12, 0);
    private ExpenseDatabase mDatabase;
    private ExpenseRepository mRepository;
    private PhotoStore mPhotos;
    private ExpenseGroup mGroup;

    @Before
    public void open() {
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        startProcess();
        mGroup = new ExpenseGroup(UUID.randomUUID(), "Food", mNow);
        mDatabase.expenseDao().insertGroup(mGroup);
    }

    /** Everything the app had in memory is gone. */
    private void startProcess() {
        mRepository = new ExpenseRepository(mContext, mDatabase, () -> mNow);
        mPhotos = mRepository.photos();
    }

    @After
    public void close() {
        mDatabase.close();
    }

    private UUID add(int width, int height, int orientation) throws Exception {
        File picture = PhotoTests.picture(mContext, "source.jpg", width, height, orientation);
        return Await.result(c -> mPhotos.add(Uri.fromFile(picture), c));
    }

    private UUID add() throws Exception {
        return add(40, 20, ExifInterface.ORIENTATION_NORMAL);
    }

    private Bitmap load(UUID id) {
        return Await.result(c -> mPhotos.load(id, PhotoStore.MAX_SIZE, c));
    }

    private Expense save(UUID... photos) {
        Expense expense = new Expense(UUID.randomUUID(), mGroup.id, "Tea", mNow, 1);
        assertTrue(Await.<Boolean>result(
            c -> mRepository.addExpense(expense, Arrays.asList(photos), c)));
        return expense;
    }

    private boolean update(Expense expense, UUID... photos) {
        return Await.<Boolean>result(
            c -> mRepository.updateExpense(expense, Arrays.asList(photos), c));
    }

    private List<UUID> photosOf(Expense expense) {
        return Await.result(c -> mRepository.loadPhotoIds(expense.id, c));
    }

    private boolean exists(UUID id) {
        return mPhotos.file(id).exists();
    }

    /** Waits for the thread of the photos. */
    private void settle() {
        Await.<Bitmap>result(c -> mPhotos.load(UUID.randomUUID(), 1, c));
    }

    // Pictures

    @Test
    public void largePictures_areMadeSmaller() throws Exception {
        Bitmap photo = load(add(5000, 2500, ExifInterface.ORIENTATION_NORMAL));
        assertEquals(2048, photo.getWidth());
        assertEquals(1024, photo.getHeight());
        assertEquals("RGBY", PhotoTests.quarters(photo));
        photo = load(add(1500, 2049, ExifInterface.ORIENTATION_NORMAL));
        assertEquals(2048, photo.getHeight());
        assertEquals(1499, photo.getWidth());
    }

    @Test
    public void smallPictures_keepTheirSize() throws Exception {
        Bitmap photo = load(add(40, 20, ExifInterface.ORIENTATION_NORMAL));
        assertEquals(40, photo.getWidth());
        assertEquals(20, photo.getHeight());
        photo = load(add(2048, 1, ExifInterface.ORIENTATION_NORMAL));
        assertEquals(2048, photo.getWidth());
        assertEquals(1, photo.getHeight());
    }

    @Test
    public void everyOrientation_isApplied() throws Exception {
        String[] expected = {"RGBY", "GRYB", "YBGR", "BYRG", "RBGY", "BRYG", "YGBR", "GYRB"};
        for (int orientation = 1; orientation <= 8; orientation++) {
            Bitmap photo = load(add(80, 40, orientation));
            assertEquals("orientation " + orientation, expected[orientation - 1],
                PhotoTests.quarters(photo));
            assertEquals(orientation <= 4 ? 80 : 40, photo.getWidth());
            assertEquals(orientation <= 4 ? 40 : 80, photo.getHeight());
        }
    }

    @Test
    public void onlyThePixelsAreKept() throws Exception {
        UUID id = add(80, 40, ExifInterface.ORIENTATION_ROTATE_90);
        assertTrue("the source has it",
            contains(new File(mContext.getCacheDir(), "source.jpg"), "SecretPhone"));
        assertFalse(contains(mPhotos.file(id), "SecretPhone"));
        assertFalse(contains(mPhotos.file(id), "Exif"));
        ExifInterface exif = new ExifInterface(mPhotos.file(id));
        assertNull(exif.getLatLong());
        assertNull(exif.getAttribute(ExifInterface.TAG_DATETIME));
        assertEquals(0, exif.getRotationDegrees());
        assertEquals("nothing left behind", 0,
            new File(mContext.getCacheDir(), "new_photos").list().length);
    }

    private static boolean contains(File file, String text) throws Exception {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.ISO_8859_1)
            .contains(text);
    }

    @Test
    public void transparentPictures_getAWhiteBackground() throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888);
        File file = new File(mContext.getCacheDir(), "transparent.png");
        try (OutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        UUID id = Await.result(c -> mPhotos.add(Uri.fromFile(file), c));
        assertEquals(Color.WHITE, load(id).getPixel(5, 5));
    }

    @Test
    public void thumbnails() throws Exception {
        UUID id = add(1000, 500, ExifInterface.ORIENTATION_NORMAL);
        Bitmap thumbnail = Await.result(c -> mPhotos.load(id, 96, c));
        assertEquals(96, thumbnail.getWidth());
        assertEquals(48, thumbnail.getHeight());
        assertNull(load(UUID.randomUUID()));
        Files.write(mPhotos.file(id).toPath(), new byte[] {1, 2, 3});
        assertNull("damaged", load(id));
    }

    @Test
    public void otherFiles_areRefused() throws Exception {
        File text = new File(mContext.getCacheDir(), "text.jpg");
        Files.write(text.toPath(), "not a picture".getBytes(StandardCharsets.UTF_8));
        Exception error = Await.error(c -> mPhotos.add(Uri.fromFile(text), (ExpenseRepository.Callback) c));
        assertEquals(R.string.photo_unreadable, PhotoStore.describeFailure(error));
        error = Await.error(c -> mPhotos.add(
            Uri.fromFile(new File("/nowhere/x.jpg")), (ExpenseRepository.Callback) c));
        assertEquals(R.string.photo_failed, PhotoStore.describeFailure(error));
        String[] files = new File(mContext.getFilesDir(), "photos").list();
        assertTrue(files == null || files.length == 0);
    }

    @Test
    public void cameraFile_isDeletedAfterwards() throws Exception {
        Uri uri = mPhotos.newCameraFile();
        assertEquals("content", uri.getScheme());
        File picture = PhotoTests.picture(mContext, "camera.jpg", 60, 40,
            ExifInterface.ORIENTATION_NORMAL);
        try (OutputStream out = mContext.getContentResolver().openOutputStream(uri)) {
            Files.copy(picture.toPath(), out);
        }
        File camera = new File(mContext.getCacheDir(), "camera");
        assertEquals(1, camera.list().length);
        UUID id = Await.result(c -> mPhotos.add(uri, c));
        assertEquals("RGBY", PhotoTests.quarters(load(id)));
        assertEquals(0, camera.list().length);
    }

    // With expenses

    @Test
    public void addChangeAndRemove() throws Exception {
        UUID a = add();
        UUID b = add();
        UUID c = add();
        Expense tea = save(b, a);
        assertEquals(Arrays.asList(b, a), photosOf(tea));
        assertEquals(2, Await.value(mRepository.getExpenseItems(mGroup.id)).get(0).photoCount);

        // A screen that knows nothing of photos leaves them alone.
        assertTrue(Await.<Boolean>result(
            callback -> mRepository.updateExpense(tea.withNote("x"), callback)));
        assertEquals(Arrays.asList(b, a), photosOf(tea));

        assertTrue(update(tea, a, c));
        assertEquals(Arrays.asList(a, c), photosOf(tea));
        assertFalse("removed", exists(b));
        assertTrue(exists(a) && exists(c));
        assertTrue(update(tea));
        assertFalse(exists(a) || exists(c));
    }

    @Test
    public void atMostFive() throws Exception {
        UUID[] ids = new UUID[6];
        for (int i = 0; i < ids.length; i++) ids[i] = add();
        Expense tea = new Expense(UUID.randomUUID(), mGroup.id, "Tea", mNow, 1);
        Await.error(c -> mRepository.addExpense(tea, Arrays.asList(ids), (ExpenseRepository.Callback) c));
        assertNull("nothing was saved", mDatabase.expenseDao().findExpense(tea.id));
        assertTrue(exists(ids[0]));
        assertEquals(5, photosOf(save(Arrays.copyOf(ids, 5))).size());
    }

    @Test
    public void doubleTap_andDeletedGroup() throws Exception {
        UUID a = add();
        Expense tea = save(a);
        assertTrue(Await.<Boolean>result(
            c -> mRepository.addExpense(tea, Collections.singletonList(a), c)));
        assertEquals(Collections.singletonList(a), photosOf(tea));

        UUID b = add();
        Expense lost = new Expense(UUID.randomUUID(), UUID.randomUUID(), "Tea", mNow, 1);
        assertFalse(Await.<Boolean>result(
            c -> mRepository.addExpense(lost, Collections.singletonList(b), c)));
        mPhotos.cleanUpNow(System.currentTimeMillis() + LATER);
        assertTrue("the user can choose another group", exists(b));
    }

    @Test
    public void trash_keepsPhotosUntilItIsEmptied() throws Exception {
        UUID a = add();
        UUID b = add();
        UUID c = add();
        Expense tea = save(a);
        Expense bus = save(b);
        save(c);
        Await.<UndoToken>result(
            callback -> mRepository.deleteExpenses(Arrays.asList(tea.id, bus.id), callback));
        assertTrue(exists(a) && exists(b));
        TrashItem item = Await.value(mRepository.getTrash()).get(0);
        Await.<Boolean>result(callback -> mRepository.deleteForGood(item, callback));
        assertTrue("one of the two", exists(a) != exists(b));
        Await.<Boolean>result(mRepository::emptyTrash);
        assertFalse(exists(a) || exists(b));
        assertTrue(exists(c));

        // With its group, after 30 days.
        Await.<UndoToken>result(callback -> mRepository.deleteGroup(mGroup.id, callback));
        mNow = mNow.plusDays(29);
        mRepository.purgeTrash();
        photosOf(tea);
        assertTrue(exists(c));
        for (int i = 0; i < 2; i++) { // the first start after the 30 days, and one that confirms it
            assertTrue(exists(c));
            mNow = mNow.plusDays(2);
            mRepository.purgeTrash();
            photosOf(tea);
        }
        assertFalse(exists(c));
    }

    @Test
    public void discard_neverDeletesASavedPhoto() throws Exception {
        UUID saved = add();
        UUID unsaved = add();
        save(saved);
        mPhotos.discard(Arrays.asList(saved, unsaved));
        settle();
        assertTrue(exists(saved));
        assertFalse(exists(unsaved));
    }

    // Clean-up

    @Test
    public void cleanUp_deletesOnlyWhatNobodyNeeds() throws Exception {
        UUID saved = add();
        UUID orphan = add();
        save(saved);
        long now = System.currentTimeMillis();
        mPhotos.cleanUpNow(now + LATER);
        assertTrue("this process has added it", exists(orphan));

        startProcess();
        mPhotos.cleanUpNow(now + PhotoStore.ORPHAN_AGE_MS / 2);
        assertTrue("a screen may still be restored", exists(orphan));
        mPhotos.cleanUpNow(now - LATER);
        assertTrue("the clock was set back", exists(orphan));

        mPhotos.keep(Collections.singletonList(orphan));
        mPhotos.cleanUpNow(now + LATER);
        assertTrue("a restored screen has it", exists(orphan));

        startProcess();
        mPhotos.cleanUpNow(now + LATER);
        assertFalse(exists(orphan));
        assertTrue(exists(saved));
    }

    /** Saving and cleaning up at the same time, over and over. */
    @Test
    public void cleanUp_whileSaving() throws Exception {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 40; i++) ids.add(add());
        for (UUID id : ids) mPhotos.file(id).setLastModified(1);
        AtomicBoolean saved = new AtomicBoolean();
        Thread cleaner = new Thread(() -> {
            while (!saved.get()) mPhotos.cleanUpNow(System.currentTimeMillis());
        });
        cleaner.start();
        for (UUID id : ids) save(id);
        saved.set(true); // the database may swallow an interrupt
        cleaner.join();
        for (UUID id : ids) assertTrue(exists(id));
    }
}
