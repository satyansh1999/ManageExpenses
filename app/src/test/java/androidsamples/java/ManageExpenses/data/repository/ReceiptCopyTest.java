package androidsamples.java.ManageExpenses.data.repository;

import static androidsamples.java.ManageExpenses.testing.RowsData.expense;
import static androidsamples.java.ManageExpenses.testing.RowsData.firstPart;
import static androidsamples.java.ManageExpenses.testing.RowsData.part;
import static androidsamples.java.ManageExpenses.testing.RowsData.row;
import static androidsamples.java.ManageExpenses.testing.RowsData.splitOf;
import static androidsamples.java.ManageExpenses.testing.RowsData.withReceipt;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsData;

/** One receipt for several expenses: each gets a file of its own, or nothing is saved. */
@RunWith(AndroidJUnit4.class)
public class ReceiptCopyTest {
    @Rule public final RowsData data = new RowsData();

    private File file(UUID photo) {
        return data.repository.photos().file(photo);
    }

    private UUID[] fourPhotos() {
        return new UUID[] {data.photo("1"), data.photo("2"), data.photo("3"), data.photo("4")};
    }

    /** Example E9 of the specification. */
    @Test
    public void everyRowThatTakesIt_getsItsOwnFile() {
        UUID receipt = data.photo("receipt");
        Expense a = expense(data.food, "a", 1);
        Expense b = expense(data.food, "b", 2);
        Expense c = expense(data.food, "c", 3);
        UUID[] five = Arrays.copyOf(fourPhotos(), 5);
        five[4] = data.photo("5");
        data.save(data.plain(receipt, row(a), withReceipt(b, fourPhotos()), row(c, five)));
        assertTrue(data.photosOf(a.id).isEmpty());
        assertEquals(Arrays.asList("1", "2", "3", "4", "receipt"), data.photosOf(b.id));
        assertEquals(Arrays.asList("1", "2", "3", "4", "5"), data.photosOf(c.id));
        assertEquals("the receipt itself is not needed any more", 10, data.photoFiles().size());
        assertTrue(!file(receipt).exists());

        // Deleting it from one expense leaves all others.
        List<UUID> photos = data.stored(b.id).photoIds;
        assertTrue(Await.<Boolean>result(
            done -> data.repository.updateExpense(b, photos.subList(0, 4), done)));
        assertEquals(9, data.photoFiles().size());
        assertEquals(Arrays.asList("1", "2", "3", "4", "5"), data.photosOf(c.id));
    }

    @Test
    public void copiesAreExact_andIndependent() throws IOException {
        byte[] picture = new byte[300_001];
        new Random(1).nextBytes(picture);
        UUID receipt = data.photo("");
        Files.write(file(receipt).toPath(), picture);
        Expense a = expense(data.food, "a", 1);
        Expense b = expense(data.food, "b", 2);
        data.save(data.plain(receipt, withReceipt(a), withReceipt(b)));
        UUID ofA = data.stored(a.id).photoIds.get(0);
        UUID ofB = data.stored(b.id).photoIds.get(0);
        assertNotEquals(ofA, ofB);
        assertArrayEquals(picture, Files.readAllBytes(file(ofA).toPath()));

        // Deleted for good with its expense, and the other one stays.
        data.delete(a.id);
        assertTrue(file(ofA).exists());
        assertTrue(Await.<Boolean>result(data.repository::emptyTrash));
        assertTrue(!file(ofA).exists());
        assertArrayEquals(picture, Files.readAllBytes(file(ofB).toPath()));
    }

    /** RCP-1: in a split it can be a photo that the expense already has. That one gets no second. */
    @Test
    public void photoOfTheOriginal_asReceipt() {
        StoredExpense original = data.add(expense(data.food, "a", 100), data.photo("one"),
            data.photo("two"));
        UUID receipt = original.photoIds.get(0);
        Expense b = part(original, "b", 40);
        RowsUndo undo = data.save(splitOf(original, receipt,
            withReceipt(firstPart(original, 60), original.photoIds.toArray(new UUID[0])),
            withReceipt(b, data.photo("own"))));
        assertEquals(original.photoIds, data.stored(original.expense.id).photoIds);
        assertEquals(Arrays.asList("own", "one"), data.photosOf(b.id));
        assertEquals(4, data.photoFiles().size());
        assertTrue(data.undo(undo));
        assertTrue(Await.<Boolean>result(data.repository::emptyTrash));
        assertEquals(original, data.stored(original.expense.id));
        assertEquals(Arrays.asList("one", "two"), data.photosOf(original.expense.id));
        assertEquals(2, data.photoFiles().size());
    }

    /** With five photos, one of which is the receipt: there is nothing to add, so it is not too many. */
    @Test
    public void newPhotoOfTheFirstRow_asReceipt() {
        UUID receipt = data.photo("receipt");
        Expense a = expense(data.food, "a", 1);
        Expense b = expense(data.food, "b", 2);
        UUID[] photos = Arrays.copyOf(fourPhotos(), 5);
        photos[4] = receipt;
        data.save(new RowsRequest(data.food, Arrays.asList(withReceipt(a, photos), withReceipt(b)),
            receipt, true, null));
        assertEquals(Arrays.asList(photos), data.stored(a.id).photoIds);
        assertEquals(Collections.singletonList("receipt"), data.photosOf(b.id));
        assertEquals(6, data.photoFiles().size());
    }

    @Test
    public void receiptThatNoRowTakes_isDiscarded() {
        UUID receipt = data.photo("receipt");
        data.save(data.plain(receipt, row(expense(data.food, "a", 1))));
        assertTrue(data.photoFiles().isEmpty());
    }

    // Failures

    /** RCP-9: never without the receipt, and never with some of the copies. */
    @Test
    public void missingFile_savesNothing() {
        UUID receipt = data.photo("receipt");
        assertTrue(file(receipt).delete());
        RowsRequest request = data.plain(receipt, row(expense(data.food, "a", 1), data.photo("a")),
            withReceipt(expense(data.food, "b", 2)));
        Map<String, List<String>> before = data.everything();
        assertTrue(data.failure(request) instanceof FileNotFoundException);
        assertEquals(before, data.everything());
    }

    @Test
    public void copyThatFails_leavesNoOther() throws IOException {
        UUID receipt = data.photo("receipt");
        RowsRequest request = data.plain(receipt, withReceipt(expense(data.food, "a", 1)),
            withReceipt(expense(data.food, "b", 2)), withReceipt(expense(data.food, "c", 3)));
        // Something is where the last copy has to go.
        File obstacle = file(RowsSaver.copiesFor(request).get(2));
        assertTrue(obstacle.mkdir());
        assertTrue(new File(obstacle, "x").createNewFile());
        data.failure(request);
        assertTrue(data.dao.allExpenses().isEmpty());
        assertEquals(new HashSet<>(Arrays.asList(file(receipt), obstacle)),
            new HashSet<>(data.photoFiles()));

        assertTrue(new File(obstacle, "x").delete() && obstacle.delete());
        data.save(request);
        assertEquals(3, data.photoFiles().size());
    }

    /** The process ended after the copies were made, and before the rows were saved. */
    @Test
    public void copiesOfAnInterruptedSave_areUsedAgain() throws IOException {
        UUID receipt = data.photo("receipt");
        RowsRequest request = data.plain(receipt, withReceipt(expense(data.food, "a", 1)),
            withReceipt(expense(data.food, "b", 2)));
        List<UUID> copies = RowsSaver.copiesFor(request);
        for (UUID copy : copies) data.repository.photos().copyExactly(receipt, copy);
        data.save(request);
        assertEquals(2, data.photoFiles().size());
        Set<UUID> saved = new HashSet<>();
        for (RowsRequest.Row row : request.rows) saved.addAll(data.stored(row.expense.id).photoIds);
        assertEquals(new HashSet<>(copies), saved);
    }

    /** The process ended after the rows were saved, and before the receipt was deleted. */
    @Test
    public void receiptThatIsLeftOver_isDeletedWhenTheScreenAsks() {
        UUID receipt = data.photo("receipt");
        RowsRequest request = data.plain(receipt, withReceipt(expense(data.food, "a", 1)));
        data.save(request);
        try {
            Files.write(file(receipt).toPath(), "receipt".getBytes());
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        data.repository.photos().keep(Collections.singletonList(receipt));
        assertTrue(Await.<RowsResult>result(
            c -> data.repository.findSavedRows(request, c)).isSaved());
        assertTrue(!file(receipt).exists());
        assertEquals(1, data.photoFiles().size());
    }

    /** What was not saved is still protected, however old it is; what was saved no longer needs it. */
    @Test
    public void cleanUp_leavesThePhotosOfARefusedSave() {
        UUID receipt = data.photo("receipt");
        UUID own = data.photo("own");
        RowsRequest request = data.plain(receipt, withReceipt(expense(data.food, "a", 1), own));
        UndoToken token = Await.result(c -> data.repository.deleteGroup(data.food, c));
        assertEquals(RowsResult.Status.GROUP_GONE, data.answer(request).status);
        data.repository.photos().cleanUpNow(
            System.currentTimeMillis() + 2 * PhotoStore.ORPHAN_AGE_MS);
        assertTrue(file(receipt).exists() && file(own).exists());
        Await.<Boolean>result(c -> data.repository.undo(token, c));
        data.save(request);
        data.repository.photos().cleanUpNow(
            System.currentTimeMillis() + 2 * PhotoStore.ORPHAN_AGE_MS);
        assertEquals(Arrays.asList("own", "receipt"), data.photosOf(request.rows.get(0).expense.id));
    }
}
