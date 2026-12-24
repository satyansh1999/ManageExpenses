package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Bundle;
import android.os.Parcel;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.testing.Await;

/** Finding the parts of a split, and when one has the icon. */
@RunWith(AndroidJUnit4.class)
public class PartsTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 3, 1, 8, 0);
    private static final UUID SPLIT = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private ExpenseDatabase mDatabase;
    private ExpenseDao mDao;
    private ExpenseRepository mRepository;
    private ExpenseGroup mFood;
    private ExpenseGroup mTrip;
    private Expense mMilk;
    private Expense mSoap;
    private Expense mHotel;
    private Expense mBus;

    @Before
    public void open() {
        Await.startOfApp(mContext);
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        mDao = mDatabase.expenseDao();
        mRepository =
            new ExpenseRepository(mContext, mDatabase, () -> LocalDateTime.of(2026, 3, 15, 12, 0));
        mFood = group("Food");
        mTrip = group("Trip");
        mMilk = expense(mFood, "Milk", 1, SPLIT);
        mSoap = expense(mFood, "Soap", 2, SPLIT);
        mHotel = expense(mTrip, "Hotel", 3, SPLIT);
        mBus = expense(mFood, "Bus", 4, null);
        expense(mFood, "Alone", 5, OTHER);
    }

    @After
    public void close() {
        mDatabase.close();
    }

    private ExpenseGroup group(String name) {
        return Await.<GroupResult>result(c -> mRepository.addCustomGroup(name, null, null, c)).group;
    }

    private Expense expense(ExpenseGroup group, String title, int day, UUID split) {
        Expense e = new Expense(UUID.randomUUID(), group.id, title, DAY.plusDays(day), 100 * day)
            .withSplit(split);
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(e, c)));
        return e;
    }

    /** The titles of the expenses that have the icon, in all lists that there are. */
    private void assertIcons(String... titles) {
        List<ExpenseItem> items = Await.value(mDao.observeAllItems());
        assertEquals(new HashSet<>(Arrays.asList(titles)), items.stream().filter(i -> i.isSplit)
            .map(i -> i.expense.title).collect(Collectors.toSet()));
        Map<UUID, Boolean> icons = new HashMap<>();
        for (ExpenseItem item : items) icons.put(item.expense.id, item.isSplit);
        List<ExpenseItem> others = new ArrayList<>(Await.value(mRepository.getExpenseItems(mFood.id)));
        others.addAll(Await.value(mRepository.getExpenseItems(mTrip.id)));
        others.addAll(Await.value(mDao.observeBiggest(DAY, DAY.plusYears(1), false)));
        for (ExpenseItem item : others) assertEquals(icons.get(item.expense.id), item.isSplit);
        for (ExpenseItem item : parts()) assertEquals(icons.get(item.expense.id), item.isSplit);
    }

    private List<ExpenseItem> parts() {
        return Await.value(mRepository.getParts(SPLIT));
    }

    private void assertParts(Expense... newestFirst) {
        assertEquals(Arrays.asList(newestFirst),
            parts().stream().map(i -> i.expense).collect(Collectors.toList()));
        Map<UUID, Integer> counts =
            Await.result(c -> mRepository.countParts(Arrays.asList(SPLIT, OTHER, SPLIT), c));
        Map<UUID, Integer> expected = new HashMap<>();
        if (newestFirst.length > 0) expected.put(SPLIT, newestFirst.length);
        expected.put(OTHER, 1);
        assertEquals(expected, counts);
    }

    private UndoToken delete(Expense... expenses) {
        return Await.result(c -> mRepository.deleteExpenses(
            Arrays.stream(expenses).map(e -> e.id).collect(Collectors.toList()), c));
    }

    @Test
    public void icon_whileAnotherPartIsOutsideTheTrash() {
        assertIcons("Milk", "Soap", "Hotel");
        assertParts(mHotel, mSoap, mMilk);
        assertEquals("Trip", parts().get(0).groupName);
        UndoToken milk = delete(mMilk);
        assertIcons("Soap", "Hotel");
        assertParts(mHotel, mSoap);
        UndoToken soap = delete(mSoap);
        assertIcons();
        assertParts(mHotel);
        assertTrue(Await.<Boolean>result(c -> mRepository.undo(milk, c)));
        assertIcons("Milk", "Hotel");
        assertTrue(Await.<Boolean>result(c -> mRepository.undo(soap, c)));
        assertIcons("Milk", "Soap", "Hotel");
        // For good.
        delete(mMilk, mHotel);
        assertTrue(Await.<Boolean>result(mRepository::emptyTrash));
        assertIcons();
        assertParts(mSoap);
        delete(mSoap);
        assertParts();
    }

    /** A part in a deleted group is in the trash too, whatever it says itself. */
    @Test
    public void icon_whenAGroupIsDeletedAndRestored() {
        delete(mSoap);
        assertIcons("Milk", "Hotel");
        UndoToken trip = Await.result(c -> mRepository.deleteGroup(mTrip.id, c));
        assertNull(mDao.findExpenseOrTrash(mHotel.id).trashedAt);
        assertIcons();
        assertParts(mMilk);
        assertTrue(Await.<Boolean>result(c -> mRepository.undo(trip, c)));
        assertIcons("Milk", "Hotel");
        assertParts(mHotel, mMilk);
        assertTrue(Await.<Boolean>result(
            c -> mRepository.moveExpenses(Collections.singletonList(mHotel.id), mFood.id, c)));
        assertIcons("Milk", "Hotel");
    }

    /** More links than SQLite takes in one statement on old versions of Android. */
    @Test
    public void countParts_ofMany() {
        List<Expense> expenses = new ArrayList<>();
        List<UUID> splits = new ArrayList<>();
        for (int i = 0; i < 1200; i++) {
            UUID split = new UUID(5, i);
            splits.add(split);
            for (int k = 0; k <= i % 3; k++) {
                expenses.add(new Expense(UUID.randomUUID(), mFood.id, "x", DAY, 1).withSplit(split));
            }
        }
        mDao.insertExpenses(expenses);
        Map<UUID, Integer> counts = Await.result(c -> mRepository.countParts(splits, c));
        assertEquals(1200, counts.size());
        for (int i = 0; i < 1200; i++) assertEquals(1 + i % 3, (int) counts.get(splits.get(i)));
        assertTrue(Await.<Map<UUID, Integer>>result(
            c -> mRepository.countParts(Collections.emptyList(), c)).isEmpty());
    }

    @Test
    public void existing_alsoInTheTrash() {
        delete(mMilk);
        Await.<UndoToken>result(c -> mRepository.deleteGroup(mTrip.id, c));
        List<UUID> asked =
            Arrays.asList(mMilk.id, UUID.randomUUID(), mHotel.id, mBus.id, UUID.randomUUID());
        assertEquals(new HashSet<>(Arrays.asList(mMilk.id, mHotel.id, mBus.id)),
            new HashSet<>(mDao.existing(asked)));
        assertTrue(mDao.existing(Collections.emptyList()).isEmpty());
    }

    // An expense with its photos

    @Test
    public void loadStored() throws Exception {
        assertNull(Await.<StoredExpense>result(
            c -> mRepository.loadStored(UUID.randomUUID(), c)));
        assertEquals(new StoredExpense(mBus, Collections.emptyList()),
            Await.<StoredExpense>result(c -> mRepository.loadStored(mBus.id, c)));
        List<UUID> photos = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            UUID id = UUID.randomUUID();
            File file = mRepository.photos().file(id);
            file.getParentFile().mkdirs();
            Files.write(file.toPath(), new byte[] {1});
            photos.add(id);
        }
        assertTrue(Await.<Boolean>result(c -> mRepository.updateExpense(mMilk, photos, c)));
        assertEquals(new StoredExpense(mMilk, photos),
            Await.<StoredExpense>result(c -> mRepository.loadStored(mMilk.id, c)));
        delete(mMilk);
        assertNull(Await.<StoredExpense>result(c -> mRepository.loadStored(mMilk.id, c)));
    }

    @Test
    public void storedExpense_survivesTheEndOfTheProcess() {
        List<UUID> photos = Arrays.asList(UUID.randomUUID(), UUID.randomUUID());
        Expense full = new Expense(UUID.randomUUID(), UUID.randomUUID(), "a \"b\"\n\uD83C\uDF55", DAY,
            -Money.MAX_STORED_MINOR, UUID.randomUUID(), UUID.randomUUID(), DAY.plusSeconds(7), "n\n",
            "USD", "84.123456789", "INR", 77, UUID.randomUUID());
        Expense bare = new Expense(UUID.randomUUID(), UUID.randomUUID(), "", DAY, 0);
        for (StoredExpense stored : Arrays.asList(new StoredExpense(full, photos),
            new StoredExpense(bare, Collections.emptyList()))) {
            Parcel parcel = Parcel.obtain();
            parcel.writeBundle(stored.toBundle());
            parcel.setDataPosition(0);
            Bundle bundle = parcel.readBundle(getClass().getClassLoader());
            parcel.recycle();
            assertEquals(stored, StoredExpense.fromBundle(bundle));
        }
        assertNull(StoredExpense.fromBundle(null));
        // The order of the photos counts, and so does the link.
        StoredExpense stored = new StoredExpense(full, photos);
        assertTrue(!stored.equals(new StoredExpense(full, Arrays.asList(photos.get(1), photos.get(0)))));
        assertTrue(!stored.equals(new StoredExpense(full.withSplit(null), photos)));
    }
}
