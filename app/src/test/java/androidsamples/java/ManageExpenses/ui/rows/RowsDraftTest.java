package androidsamples.java.ManageExpenses.ui.rows;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.net.Uri;
import android.os.Bundle;
import android.os.Parcel;

import androidx.exifinterface.media.ExifInterface;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.data.repository.RowsRequest;
import androidsamples.java.ManageExpenses.data.repository.RowsResult;
import androidsamples.java.ManageExpenses.logic.money.ExpenseCheck;
import androidsamples.java.ManageExpenses.logic.tags.TagInput;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.PhotoTests;
import androidsamples.java.ManageExpenses.testing.RowsData;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.ui.editor.CurrencyChoice;
import androidsamples.java.ManageExpenses.ui.editor.LabelChoice;
import androidsamples.java.ManageExpenses.ui.photos.EditedPhotos;

/** The rules for several rows, without a screen; saved with the real repository. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // for photos
public class RowsDraftTest {
    @Rule public final RowsData data = new RowsData();

    private static final LocalDateTime START = LocalDateTime.of(2026, 3, 31, 10, 0);
    private RowsDraft mDraft;
    private int mPictures;

    @Before
    public void start() {
        mDraft = new RowsDraft(data.repository.photos(), null);
        mDraft.setRates(data.database.currencyDao().rates());
        mDraft.start(START);
    }

    private RowsDraft.Row row(int index) {
        return mDraft.rows().get(index);
    }

    private RowsDraft.Row fill(String title, String amount) {
        RowsDraft.Row row = mDraft.open();
        assertNotNull(row);
        row.title = title;
        row.amount = amount;
        return row;
    }

    /** What the field for the rate does when a currency is chosen. */
    private void choose(RowsDraft.Row row, String currency) {
        row.currency.choose(currency);
        String text = row.currency.fill(mDraft.rates(), row.rate);
        if (text != null) row.rate = text;
    }

    /** What it does when a row is opened. */
    private void show(RowsDraft.Row row) {
        choose(row, row.currency.currency(mDraft.rates()));
    }

    private List<Expense> save() {
        RowsRequest request = mDraft.toRequest(data.food);
        assertTrue(Await.<RowsResult>result(c -> data.repository.saveRows(request, c)).isSaved());
        List<Expense> saved = new ArrayList<>();
        for (RowsRequest.Row row : request.rows) saved.add(data.dao.findExpense(row.expense.id));
        return saved;
    }

    // New rows

    @Test
    public void startsWithOneOpenRow() {
        assertEquals(1, mDraft.rows().size());
        assertSame(row(0), mDraft.open());
        assertTrue(row(0).isEmpty());
        assertEquals(START, row(0).date());
        assertEquals(0, mDraft.count());
        assertFalse(mDraft.hasContent());
    }

    @Test
    public void beforeTheGroupIsKnown_nothingCanBeAdded() {
        RowsDraft draft = new RowsDraft(data.repository.photos(), null);
        assertFalse(draft.canAdd());
        draft.start(START);
        assertTrue(draft.canAdd());
        draft.start(START.plusDays(1));
        assertEquals("only once", START, draft.rows().get(0).date());
    }

    @Test
    public void newRow_copiesDateCurrencyAndRate_andNothingElse() {
        RowsDraft.Row first = fill("Hotel", "10");
        choose(first, "USD");
        first.rate = "85";
        first.note = "two nights";
        first.labels.fill(RowsData.GROCERIES, null);
        first.setDay(LocalDate.of(2026, 4, 2));
        mDraft.add();
        RowsDraft.Row second = row(1);
        assertSame(second, mDraft.open());
        assertEquals(LocalDateTime.of(2026, 4, 2, 10, 0, 1), second.date());
        assertEquals("USD", second.currency.chosen());
        assertEquals("85", second.rate);
        assertEquals("", second.title + second.amount + second.note);
        assertNull(second.labels.category());
        assertTrue(second.isEmpty());

        first.setDay(LocalDate.of(2026, 1, 1));
        first.rate = "90";
        assertEquals("85", second.rate);
        assertEquals(LocalDate.of(2026, 4, 2), second.date().toLocalDate());
    }

    @Test
    public void rateOfACurrencyChosenEarlier_isNotCopied() {
        RowsDraft.Row first = fill("Hotel", "10");
        choose(first, "USD");
        first.rate = "85";
        first.currency.choose("INR");
        mDraft.add();
        assertEquals("", row(1).rate);
        choose(row(1), "USD");
        assertEquals("84.5", row(1).rate);
    }

    @Test
    public void lastSecondOfTheDay_isNotLeft() {
        RowsDraft draft = new RowsDraft(data.repository.photos(), null);
        draft.start(LocalDateTime.of(2026, 3, 31, 23, 59, 58));
        for (int i = 0; i < 3; i++) {
            draft.open().title = "x";
            draft.add();
        }
        assertEquals(LocalDateTime.of(2026, 3, 31, 23, 59, 59), draft.rows().get(1).date());
        assertEquals(LocalDateTime.of(2026, 3, 31, 23, 59, 59), draft.rows().get(3).date());
    }

    @Test
    public void ifTheLastRowIsEmpty_itOpensInsteadOfAnother() {
        fill("Milk", "5");
        mDraft.add();
        mDraft.open(row(0));
        mDraft.add();
        assertEquals(2, mDraft.rows().size());
        assertSame(row(1), mDraft.open());
    }

    @Test
    public void thirtyRowsAreTheMost() {
        for (int i = 1; i < 30; i++) {
            fill("Row " + i, "1");
            assertTrue(mDraft.canAdd());
            mDraft.add();
        }
        fill("Row 30", "1");
        assertTrue(mDraft.isFull());
        assertFalse(mDraft.canAdd());
        mDraft.add();
        assertEquals(30, mDraft.rows().size());

        assertTrue(mDraft.remove(row(4), START));
        mDraft.add();
        assertEquals(30, mDraft.rows().size());
        assertNull("there is no place for it any more", mDraft.bringBack());
    }

    // Empty, incomplete, right

    @Test
    public void whatMakesARowNotEmpty() throws Exception {
        RowsDraft.Row row = row(0);
        row.title = row.amount = row.note = "  ";
        choose(row, "USD");
        row.setDay(LocalDate.of(2026, 1, 1));
        assertTrue(row.isEmpty());
        row.note = "x";
        assertFalse(row.isEmpty());
        row.note = "";
        row.labels.chooseType(BuiltInLabels.TYPES.get(0).id);
        assertFalse(row.isEmpty());
        row.labels.chooseType(null);
        assertTrue(row.isEmpty());
        add(row, 1);
        assertFalse(row.isEmpty());
        assertEquals(1, mDraft.count());
        row.photos.remove(row.photos.idsToSave().get(0));
        assertTrue("a removed photo is no content", row.isEmpty());
    }

    @Test
    public void incompleteRows_areMarkedUntilTheyAreRight() {
        fill("Milk", "45.50+12");
        mDraft.add();
        fill("", "30");
        mDraft.add();
        RowsDraft.Row third = fill("Hotel", "10");
        choose(third, "EUR"); // which has no rate
        mDraft.add();
        assertEquals(Arrays.asList(row(1), third), mDraft.markIncomplete());
        assertFalse(row(0).isMarked());
        assertFalse("empty", row(3).isMarked());
        assertEquals(ExpenseCheck.Title.MISSING, mDraft.check(row(1)).title);
        assertEquals(ExpenseCheck.Rate.MISSING, mDraft.check(third).rate);

        mDraft.open(row(1));
        row(1).title = "Bus";
        assertTrue("still being typed", row(1).isMarked());
        mDraft.open(null);
        assertFalse(row(1).isMarked());
        third.rate = "91";
        assertTrue(mDraft.markIncomplete().isEmpty());
        assertFalse(third.isMarked());
        assertEquals(3, mDraft.count());
    }

    @Test
    public void datesOutsideTheGroup() {
        RowsDraft.Row row = row(0);
        ExpenseGroup march = ExpenseGroup.month(
            UUID.randomUUID(), "Mar 2026", START, YearMonth.of(2026, 3));
        ExpenseGroup april = ExpenseGroup.month(
            UUID.randomUUID(), "Apr 2026", START, YearMonth.of(2026, 4));
        assertFalse(RowsDraft.isOutside(row, march));
        assertTrue(RowsDraft.isOutside(row, april));
        LocalDate day = START.toLocalDate();
        assertFalse(RowsDraft.isOutside(row, trip(null, null)));
        assertFalse(RowsDraft.isOutside(row, trip(day, day)));
        assertTrue(RowsDraft.isOutside(row, trip(day.plusDays(1), null)));
        assertTrue(RowsDraft.isOutside(row, trip(null, day.minusDays(1))));
    }

    private static ExpenseGroup trip(LocalDate from, LocalDate until) {
        return ExpenseGroup.custom(UUID.randomUUID(), "Goa", START, from, until);
    }

    // Removing

    @Test
    public void removedRow_comesBackAtItsPlace_onlyTheLastOne() {
        for (String title : new String[] {"A", "B", "C"}) {
            fill(title, "1");
            mDraft.add();
        }
        RowsDraft.Row b = row(1);
        assertTrue(mDraft.remove(row(0), START));
        assertTrue(mDraft.remove(b, START));
        assertSame("no other row opens or closes", row(1), mDraft.open());
        assertSame(b, mDraft.bringBack());
        assertSame(b, row(0));
        assertEquals("C", row(1).title);
        assertNull(mDraft.bringBack());

        assertFalse("an empty row needs no undo", mDraft.remove(row(2), START));
        assertNull(mDraft.open());
        assertNull(mDraft.bringBack());
        assertEquals(2, mDraft.rows().size());
    }

    @Test
    public void removingTheOnlyRow_leavesAnEmptyOne_whichGoesWhenTheRowComesBack() {
        RowsDraft.Row only = fill("Milk", "5");
        LocalDateTime later = START.plusMinutes(5);
        assertTrue(mDraft.remove(only, later));
        assertEquals(1, mDraft.rows().size());
        assertNotSame(only, row(0));
        assertEquals(later, row(0).date());
        assertSame(row(0), mDraft.open());
        mDraft.bringBack();
        assertEquals(Collections.singletonList(only), mDraft.rows());
        assertNull(mDraft.open());

        mDraft.remove(only, later);
        fill("Bread", "3");
        mDraft.bringBack();
        assertEquals("typed meanwhile, so it stays", 2, mDraft.rows().size());
        assertSame(only, row(0));
    }

    @Test
    public void photosOfARemovedRow_goWhenItCannotComeBack() throws Exception {
        add(row(0), 2);
        mDraft.remove(row(0), START);
        assertEquals(2, data.photoFiles().size());
        RowsDraft.Row back = mDraft.bringBack();
        assertEquals(2, back.photos.idsToSave().size());
        mDraft.remove(back, START);
        mDraft.forgetRemoved();
        Screens.waitUntil(() -> data.photoFiles().isEmpty());
    }

    // Saving

    @Test
    public void e1_plainRows() {
        fill("Milk", "45.50+12").labels.fill(RowsData.GROCERIES, null);
        mDraft.add();
        fill("Bus", "30");
        mDraft.add();
        fill("Refund shoes", "-500").setDay(LocalDate.of(2026, 4, 2));
        mDraft.add();
        assertEquals(3, mDraft.count());
        assertEquals(LocalDate.of(2026, 4, 2), row(3).date().toLocalDate());
        List<Expense> saved = save();
        assertEquals(3, saved.size());
        assertExpense("Milk", 57_50, "2026-03-31T10:00:00", saved.get(0));
        assertEquals(RowsData.GROCERIES, saved.get(0).categoryId);
        assertNull(saved.get(0).note);
        assertExpense("Bus", 30_00, "2026-03-31T10:00:01", saved.get(1));
        assertExpense("Refund shoes", -500_00, "2026-04-02T10:00:02", saved.get(2));
        for (Expense expense : saved) assertEquals(data.food, expense.groupId);
    }

    private static void assertExpense(String title, long amount, String date, Expense expense) {
        assertEquals(title, expense.title);
        assertEquals(amount, expense.amountMinor);
        assertEquals(amount, expense.mainMinor);
        assertEquals(LocalDateTime.parse(date), expense.date);
    }

    @Test
    public void e3_eachRowHasTheRateThatItShows_andTheLastTypedOneIsTheLatest() {
        RowsDraft.Row first = fill("Hotel", "10");
        choose(first, "USD");
        first.rate = "85";
        mDraft.add();
        show(row(1));
        fill("Dinner", "10").rate = "84.5";
        List<Expense> saved = save();
        assertEquals(850_00, saved.get(0).mainMinor);
        assertEquals(845_00, saved.get(1).mainMinor);
        assertEquals("84.5", data.latestRate("USD"));
    }

    @Test
    public void e3_variant_aRateThatNobodyTyped_doesNotBecomeTheLatest() {
        RowsDraft.Row first = fill("Hotel", "10");
        choose(first, "USD");
        mDraft.add();
        show(row(1));
        fill("Dinner", "10");
        first.rate = "85";
        assertEquals("84.5", row(1).rate);
        List<Expense> saved = save();
        assertEquals(850_00, saved.get(0).mainMinor);
        assertEquals(845_00, saved.get(1).mainMinor);
        assertEquals("85", data.latestRate("USD"));
    }

    @Test
    public void copyOfATypedRate_countsAsTyped() {
        RowsDraft.Row first = fill("Hotel", "10");
        choose(first, "USD");
        first.rate = "85";
        mDraft.add();
        show(row(1));
        fill("Dinner", "10");
        first.rate = "86";
        save();
        assertEquals("85", data.latestRate("USD"));
    }

    @Test
    public void rateThatNobodyTyped_isExact_andNotAsShown() {
        data.saveRate("USD", "84.123456789");
        mDraft.setRates(data.database.currencyDao().rates());
        choose(fill("Car", "100000"), "USD");
        assertEquals("84.1235", row(0).rate);
        assertEquals(8_412_345_68L, save().get(0).mainMinor);
    }

    // The receipt

    @Test
    public void e9_receipt_goesToTheRowsWithRoom() throws Exception {
        fill("A", "1");
        mDraft.add();
        add(fill("B", "1"), 4);
        mDraft.add();
        add(fill("C", "1"), 5);
        assertFalse(mDraft.hasReceipt(row(0)));
        addReceipt();
        assertEquals(Arrays.asList(true, true, false), receipts());
        assertEquals(0, row(1).photos.room());
        assertTrue(mDraft.hasNoRoomForReceipt(row(2)));
        assertFalse(mDraft.showsReceipt(row(2)));
        assertEquals(2, mDraft.countWithReceipt());
        assertEquals(1, mDraft.countWithoutRoom());

        mDraft.setReceipt(row(0), false);
        assertTrue("it can be put back", mDraft.showsReceipt(row(0)));
        assertEquals(10, data.photoFiles().size()); // 9 and the receipt
        List<Expense> saved = save();
        assertEquals(0, data.repository.photos().idsOf(saved.get(0).id).size());
        assertEquals(5, data.repository.photos().idsOf(saved.get(1).id).size());
        assertEquals(5, data.repository.photos().idsOf(saved.get(2).id).size());
        mDraft.discardPhotos();
        Screens.waitUntil(() -> data.photoFiles().size() == 10);
    }

    @Test
    public void receipt_goesToLaterRows_andDoesNotMakeThemFull() throws Exception {
        addReceipt();
        assertTrue(mDraft.hasReceipt(row(0)));
        assertTrue("a receipt alone is nothing to save", row(0).isEmpty());
        assertEquals(0, mDraft.count());
        assertTrue("but it can be lost", mDraft.hasContent());
        fill("A", "1");
        mDraft.setReceipt(row(0), false);
        mDraft.add();
        assertTrue(mDraft.hasReceipt(row(1)));
        assertEquals(4, row(1).photos.room());
        assertEquals(5, row(0).photos.room());
    }

    @Test
    public void ifRoomAppearsLater_theUserAttachesItByHand() throws Exception {
        add(fill("A", "1"), 5);
        addReceipt();
        assertTrue(mDraft.hasNoRoomForReceipt(row(0)));
        row(0).photos.remove(row(0).photos.idsToSave().get(0));
        assertFalse(mDraft.hasReceipt(row(0)));
        assertTrue(mDraft.showsReceipt(row(0)));
        mDraft.setReceipt(row(0), true);
        assertTrue(mDraft.hasReceipt(row(0)));
        assertEquals(0, row(0).photos.room());
    }

    @Test
    public void removedReceipt_comesBackToTheRowsThatHadIt() throws Exception {
        fill("A", "1");
        mDraft.add();
        fill("B", "1");
        addReceipt();
        mDraft.setReceipt(row(0), false);
        mDraft.removeReceipt();
        assertEquals(Arrays.asList(false, false), receipts());
        assertFalse(mDraft.showsReceipt(row(1)));
        assertEquals(5, row(1).photos.room());
        assertNull(mDraft.toRequest(data.food).receiptId);
        mDraft.bringBackReceipt();
        assertEquals(Arrays.asList(false, true), receipts());

        mDraft.removeReceipt();
        add(row(1), 5);
        mDraft.bringBackReceipt();
        assertFalse("its place is taken", mDraft.hasReceipt(row(1)));
    }

    @Test
    public void anotherReceipt_replacesItWhereItIs_andOneThatFailsChangesNothing() throws Exception {
        fill("A", "1");
        mDraft.add();
        fill("B", "1");
        addReceipt();
        mDraft.setReceipt(row(0), false);
        UUID first = mDraft.receipt().id();

        mDraft.receipt().photos().add(List.of(Uri.parse("file:///gone.jpg")));
        assertTrue(mDraft.isAddingPhotos());
        assertEquals("until the copy is there", first, mDraft.receipt().id());
        Screens.waitUntil(() -> !mDraft.isAddingPhotos());
        assertEquals(first, mDraft.receipt().id());
        assertNotNull(mDraft.receipt().photos().problem().getValue());
        assertEquals(Arrays.asList(false, true), receipts());

        addReceipt();
        assertFalse(first.equals(mDraft.receipt().id()));
        assertEquals(Arrays.asList(false, true), receipts());

        mDraft.removeReceipt();
        addReceipt();
        assertEquals("a new one, for all", Arrays.asList(true, true), receipts());
    }

    @Test
    public void photoOfARow_asTheReceipt_staysThere() throws Exception {
        add(fill("A", "1"), 5);
        mDraft.add();
        fill("B", "1");
        UUID photo = row(0).photos.idsToSave().get(1);
        mDraft.receipt().use(photo);
        assertEquals(Arrays.asList(true, true), receipts());
        assertFalse("shown once", mDraft.showsReceipt(row(0)));
        assertFalse(mDraft.hasNoRoomForReceipt(row(0)));
        mDraft.removeReceipt();
        assertTrue(row(0).photos.idsToSave().contains(photo));
        mDraft.bringBackReceipt();
        row(0).photos.remove(photo);
        assertEquals("it stays with the others", Arrays.asList(false, true), receipts());
        List<Expense> saved = save();
        assertEquals(4, data.repository.photos().idsOf(saved.get(0).id).size());
        assertEquals(1, data.repository.photos().idsOf(saved.get(1).id).size());
    }

    private List<Boolean> receipts() {
        List<Boolean> receipts = new ArrayList<>();
        for (RowsDraft.Row row : mDraft.rows()) receipts.add(mDraft.hasReceipt(row));
        return receipts;
    }

    // Saved state

    @Test
    public void everythingComesBack() throws Exception {
        RowsDraft.Row first = fill("Hotel", "10+");
        choose(first, "USD");
        first.rate = "85.";
        first.note = "two nights";
        first.noteOpen = true;
        first.labels.fill(RowsData.HEALTH, null);
        add(first, 2);
        UUID removed = first.photos.idsToSave().get(0);
        first.photos.remove(removed);
        mDraft.add();
        fill("", "5");
        addReceipt();
        mDraft.setReceipt(first, false);
        mDraft.markIncomplete();
        List<RowsDraft.Row> before = mDraft.rows();

        restore();
        assertEquals(2, mDraft.rows().size());
        assertSame(row(1), mDraft.open());
        RowsDraft.Row back = row(0);
        assertEquals(before.get(0).id, back.id);
        assertEquals("Hotel 10+ 85. two nights",
            back.title + " " + back.amount + " " + back.rate + " " + back.note);
        assertTrue(back.noteOpen && back.isMarked() && row(1).isMarked());
        assertEquals("USD", back.currency.chosen());
        assertTrue(back.currency.isRateByHand("85."));
        assertEquals(RowsData.HEALTH, back.labels.category());
        assertEquals(START, back.date());
        assertEquals(1, back.photos.count());
        back.photos.bringBack(removed);
        assertEquals(2, back.photos.count());
        assertEquals(Arrays.asList(false, true), receipts());
        assertEquals(4, row(1).photos.room());

        mDraft.open(null);
        mDraft.removeReceipt();
        restore();
        assertNull(mDraft.open());
        assertTrue(mDraft.receipt().isRemoved());
        mDraft.bringBackReceipt();
        assertEquals(Arrays.asList(false, true), receipts());
    }

    @Test
    public void rowThatHadJustBeenRemoved_leavesNoPhotosBehind() throws Exception {
        add(row(0), 2);
        mDraft.remove(row(0), START);
        restore();
        assertNull(mDraft.bringBack());
        assertEquals(1, mDraft.rows().size());
        Screens.waitUntil(() -> data.photoFiles().isEmpty());
    }

    private void restore() {
        Parcel parcel = Parcel.obtain();
        parcel.writeBundle(mDraft.toBundle());
        parcel.setDataPosition(0);
        Bundle saved = parcel.readBundle(getClass().getClassLoader());
        parcel.recycle();
        mDraft = new RowsDraft(data.repository.photos(), saved);
        mDraft.setRates(data.database.currencyDao().rates());
    }

    // Tags

    /** TAG-22: a new row has none, one with nothing but tags is incomplete, and all come back. */
    @Test
    public void tagsOfPlainRows() {
        row(0).setTags(RowsData.named("Goa"));
        assertFalse(row(0).isEmpty());
        assertTrue(mDraft.hasContent());
        assertEquals(1, mDraft.markIncomplete().size());
        fill("Hotel", "10");
        mDraft.add();
        assertTrue(row(1).tags().isEmpty());
        assertTrue(row(1).isEmpty());
        restore();
        assertEquals(RowsData.named("Goa"), row(0).tags());
        fill("Taxi", "5").setTags(RowsData.named("goa", "Work"));
        List<Expense> saved = save();
        assertEquals(List.of("Goa"), data.tagsOf(saved.get(0).id));
        assertEquals(Arrays.asList("Goa", "Work"), data.tagsOf(saved.get(1).id));
        row(0).setTags(List.of());
        row(0).title = row(0).amount = "";
        assertTrue(row(0).isEmpty());
    }

    /** TAG-23: a new part starts with those of the first one at that moment. */
    @Test
    public void tagsOfASplit() {
        StoredExpense original =
            data.addTagged(RowsData.expense(data.food, "Bill", 1_000), "Goa", "Work");
        mDraft = new RowsDraft(data.repository.photos(), null, true);
        mDraft.setRates(data.database.currencyDao().rates());
        mDraft.startSplit(original);
        assertEquals(TagInput.existing(original.tagIds), row(0).tags());
        assertFalse("nothing is changed", mDraft.hasContent());
        row(0).setTags(RowsData.named("New"));
        assertTrue(mDraft.hasContent());
        List<TagInput> turned = new ArrayList<>(TagInput.existing(original.tagIds));
        Collections.reverse(turned);
        row(0).setTags(turned);
        assertFalse("their order means nothing", mDraft.hasContent());

        row(0).amount = "6";
        mDraft.add();
        RowsDraft.Row second = row(1);
        assertEquals(turned, second.tags());
        second.amount = "";
        assertTrue("untouched", second.isEmpty());
        row(0).setTags(RowsData.named("Later"));
        assertEquals(turned, second.tags());
        Bundle saved = mDraft.toBundle();
        mDraft = new RowsDraft(data.repository.photos(), saved, true);
        assertTrue(row(1).isEmpty());
        row(1).setTags(List.of());
        assertFalse("touched", row(1).isEmpty());
    }

    /** An expense that is not saved yet brings those that were just typed. */
    @Test
    public void tagsOfASplitFromTheEditor() {
        SplitStart start = new SplitStart(UUID.randomUUID(), "Bill", "10", "", null, START,
            LabelChoice.forOne(null, null), new CurrencyChoice(null),
            new EditedPhotos(data.repository.photos()).toBundle(), RowsData.named("Goa"));
        mDraft = new RowsDraft(data.repository.photos(), null, true);
        mDraft.startSplit(new SplitStart(start.toBundle()));
        mDraft.add();
        assertEquals(RowsData.named("Goa"), row(0).tags());
        assertEquals(RowsData.named("Goa"), row(1).tags());
        Bundle old = start.toBundle();
        old.remove("tags");
        assertTrue(new SplitStart(old).tags.isEmpty());
    }

    // Pictures

    private void add(RowsDraft.Row row, int count) throws Exception {
        List<Uri> pictures = new ArrayList<>();
        for (int i = 0; i < count; i++) pictures.add(picture());
        row.photos.add(pictures);
        Screens.waitUntil(() -> !row.photos.isAdding());
    }

    private void addReceipt() throws Exception {
        mDraft.receipt().photos().add(List.of(picture()));
        Screens.waitUntil(() -> !mDraft.receipt().isAdding());
    }

    private Uri picture() throws Exception {
        return Uri.fromFile(PhotoTests.picture(
            data.context, "p" + mPictures++ + ".jpg", 40, 30, ExifInterface.ORIENTATION_NORMAL));
    }
}
