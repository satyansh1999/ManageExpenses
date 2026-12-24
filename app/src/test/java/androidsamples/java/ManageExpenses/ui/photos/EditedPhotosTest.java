package androidsamples.java.ManageExpenses.ui.photos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;

import androidx.exifinterface.media.ExifInterface;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.PhotoStore;
import androidsamples.java.ManageExpenses.testing.PhotoTests;
import androidsamples.java.ManageExpenses.testing.Screens;

/** Photos of an expense that is not saved yet, where several screens or expenses are concerned. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class EditedPhotosTest {
    @Rule public final Screens screens = new Screens();

    private final Application mApp = ApplicationProvider.getApplicationContext();
    private PhotoStore mStore;
    private int mPictures;

    @Before
    public void setUp() {
        mStore = ExpenseRepository.getInstance().photos();
    }

    @Test
    public void aReservedPlace_isNotFree() throws Exception {
        EditedPhotos photos = started();
        assertEquals(5, photos.room());
        photos.setReserved(1);
        assertEquals(4, photos.room());
        photos.add(pictures(5));
        waitUntilAdded(photos);
        assertEquals("one is left out", 4, photos.count());
        assertEquals(0, photos.room());
        assertEquals(mApp.getResources().getQuantityString(R.plurals.photos_too_many, 1, 1, 5),
            photos.problem().getValue().describe(mApp));

        UUID first = photos.idsToSave().get(0);
        photos.remove(first);
        photos.add(pictures(1));
        waitUntilAdded(photos);
        photos.bringBack(first);
        assertEquals("no room", 4, photos.count());

        EditedPhotos restored = new EditedPhotos(mStore, photos.toBundle());
        assertEquals(0, restored.room());
        restored.setReserved(0);
        assertEquals(1, restored.room());
        restored.bringBack(first);
        assertEquals(5, restored.count());
    }

    @Test
    public void handedOver_theNewPhotosBelongToTheOtherScreen() throws Exception {
        UUID saved = UUID.randomUUID();
        EditedPhotos editor = new EditedPhotos(mStore);
        editor.start(List.of(saved));
        editor.add(pictures(3));
        waitUntilAdded(editor);
        UUID removed = editor.idsToSave().get(1);
        editor.remove(removed);

        EditedPhotos split = new EditedPhotos(mStore, editor.handOver());
        editor.discardNew(); // the editor closes
        waitForStore();
        assertEquals(3, files().size());
        assertEquals(editor.idsToSave(), split.idsToSave());
        split.bringBack(removed);
        assertEquals(4, split.count());
        assertTrue(split.isLoaded());

        split.discardNew(); // and the split, without saving
        waitForStore();
        assertEquals(0, files().size());
    }

    /** The copy that has begun is finished, and not made twice. */
    @Test
    public void handedOverWhileAPhotoIsCopied_itArrivesInTheOtherScreen() throws Exception {
        EditedPhotos editor = started();
        editor.add(pictures(2));
        assertTrue(editor.isAdding());
        EditedPhotos split = new EditedPhotos(mStore, editor.handOver());
        editor.discardNew();
        waitUntilAdded(split);
        waitForStore();
        assertEquals(2, split.idsToSave().size());
        assertEquals(2, files().size());
        for (UUID id : split.idsToSave()) assertTrue(mStore.file(id).exists());
    }

    @Test
    public void notHandedOver_theNewPhotosGo() throws Exception {
        EditedPhotos editor = started();
        editor.add(pictures(1));
        waitUntilAdded(editor);
        editor.toBundle(); // as Android does whenever the app is left
        editor.discardNew();
        waitForStore();
        assertEquals(0, files().size());
    }

    @Test
    public void forgottenThumbnails_areLoadedAgain_alsoIfTheyWereOnTheirWay() throws Exception {
        EditedPhotos photos = started();
        photos.add(pictures(1));
        waitUntilAdded(photos);
        UUID id = photos.idsToSave().get(0);
        photos.loadThumbnail(id, 100, () -> {
            throw new AssertionError("nobody waits for it");
        });
        photos.forgetThumbnails();
        waitForStore();
        assertFalse(photos.hasThumbnail(id));

        boolean[] loaded = {false};
        photos.loadThumbnail(id, 100, () -> loaded[0] = true);
        Screens.waitUntil(() -> loaded[0]);
        assertTrue(photos.hasThumbnail(id));
        photos.forgetThumbnails();
        assertFalse(photos.hasThumbnail(id));
        assertEquals("the photo itself stays", 1, photos.count());
    }

    private EditedPhotos started() {
        EditedPhotos photos = new EditedPhotos(mStore);
        photos.start(Collections.emptyList());
        return photos;
    }

    private List<Uri> pictures(int count) throws IOException {
        List<Uri> pictures = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            pictures.add(Uri.fromFile(PhotoTests.picture(mApp, "new" + mPictures++ + ".jpg", 60, 90,
                ExifInterface.ORIENTATION_NORMAL)));
        }
        return pictures;
    }

    private static void waitUntilAdded(EditedPhotos photos) {
        Screens.waitUntil(() -> !photos.isAdding());
    }

    /** Everything that was asked of it before is done, as it has only one thread. */
    private void waitForStore() {
        boolean[] done = {false};
        mStore.load(UUID.randomUUID(), 1, nothing -> done[0] = true);
        Screens.waitUntil(() -> done[0]);
    }

    private static List<File> files() {
        Context context = ApplicationProvider.getApplicationContext();
        File[] files = new File(context.getFilesDir(), "photos").listFiles();
        return files == null ? List.of() : List.of(files);
    }
}
