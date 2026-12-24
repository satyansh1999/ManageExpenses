package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.annotation.Nullable;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsData;

/**
 * Saves, splits, edits, moves, deletes, restores and takes back at random, and compares every value
 * after every step with a simple model.
 */
@RunWith(AndroidJUnit4.class)
public class SplitRandomTest {
    private static final int STEPS = 500;
    private static final String[] CURRENCIES = {"INR", "USD", "EUR"};
    private static final String[] RATES = {"0.012", "0.9", "1", "1.1", "84.5", "86"};
    private static final UUID[] CATEGORIES = {null, RowsData.GROCERIES, RowsData.HEALTH};

    @Rule public final RowsData data = new RowsData();

    /** What an expense should be, and what is in its photos. */
    private static final class Entry {
        final Expense expense;
        final List<String> photos;

        Entry(Expense expense, List<String> photos) {
            this.expense = expense;
            this.photos = photos;
        }

        Entry with(Expense changed) {
            return new Entry(changed, photos);
        }

        boolean isLike(@Nullable Entry other) {
            return other != null && expense.equals(other.expense) && photos.equals(other.photos);
        }
    }

    private Random mRandom;
    /** All expenses, also those in the trash. */
    private Map<UUID, Entry> mModel;
    private Set<UUID> mGroupsInTrash;
    private Rates mRates;
    private int mPhotos;

    /** The last save, for undo and for saving once more. */
    private RowsRequest mRequest;
    private RowsUndo mUndo;
    /** The expense that it split, before and after; null if it did not split one. */
    private Entry mBefore;
    private Entry mAfter;
    private String mMainOfUndo;
    private Set<UUID> mLinks;
    private Map<String, Integer> mDone;

    @Test
    public void randomSteps() {
        // Has also passed with the seeds 0 to 39, which takes 8 minutes.
        run(0);
    }

    private void run(int seed) {
        mRandom = new Random(seed);
        mModel = new TreeMap<>();
        mGroupsInTrash = new HashSet<>();
        mRates = data.database.currencyDao().rates();
        mPhotos = 0;
        mRequest = null;
        mLinks = new HashSet<>();
        mDone = new TreeMap<>();
        for (int step = 0; step < STEPS; step++) {
            data.now = data.now.plusSeconds(1);
            String done = step();
            mDone.merge(done, 1, Integer::sum);
            compare("seed " + seed + ", step " + step + ": " + done);
        }
        for (String step : Arrays.asList("add", "rows", "split of a new one", "split", "split a part",
            "edit", "move", "delete", "delete group", "restore", "undo", "undo of a split",
            "undo refused", "again", "main currency", "rate", "failure", "empty trash")) {
            assertTrue("never: " + step + " in " + mDone, mDone.containsKey(step));
        }
    }

    private String step() {
        List<Entry> active = new ArrayList<>();
        for (Entry e : mModel.values()) if (isActive(e)) active.add(e);
        Entry any = active.isEmpty() ? null : active.get(mRandom.nextInt(active.size()));
        UUID group = mRandom.nextBoolean() ? data.food : data.trip;
        int what = mRandom.nextInt(100);
        if (mGroupsInTrash.contains(group) || what < 8 && !mGroupsInTrash.isEmpty()) return restore();
        if (any == null || what < 10) return add(group);
        if (what < 18) return saveRows(group, false);
        if (what < 24) return saveRows(group, true);
        if (what < 44) return split(any);
        if (what < 52) return edit(any, group);
        if (what < 57) return move(any, group);
        if (what < 63) return delete(any);
        if (what < 65) return deleteGroup(group);
        if (what < 71) return restore();
        if (what < 85) return undo(group);
        if (what < 88) return again();
        if (what < 91) return changeMainCurrency();
        if (what < 95) return changeRate();
        if (what < 99) return failure(any);
        return emptyTrash();
    }

    private boolean isActive(@Nullable Entry e) {
        return e != null && e.expense.trashedAt == null
            && !mGroupsInTrash.contains(e.expense.groupId);
    }

    private void compare(String at) {
        Map<UUID, Expense> stored = new TreeMap<>();
        for (Expense e : data.dao.allExpensesAndTrash()) stored.put(e.id, e);
        assertEquals(at, mModel.keySet(), stored.keySet());
        int photos = 0;
        for (Entry e : mModel.values()) {
            Expense is = stored.get(e.expense.id);
            assertEquals(at, describe(e.expense), describe(is));
            assertEquals(at, e.expense, is);
            assertEquals(at, e.photos, data.photosOf(e.expense.id));
            photos += e.photos.size();
        }
        assertEquals(at + ", files", photos, data.photoFiles().size());
        assertEquals(at + ", rates", mRates, data.database.currencyDao().rates());
    }

    /** As {@link Expense#toString} says nothing of the content. */
    private static String describe(Expense e) {
        return e.title + " " + e.amountMinor + " " + e.currency + " at " + e.rate + " "
            + e.rateCurrency + " = " + e.mainMinor + ", link " + e.splitId + ", trash " + e.trashedAt
            + ", group " + e.groupId + ", " + e.note + ", " + e.date + ", " + e.categoryId;
    }

    // Values

    private long amount() {
        long amount = mRandom.nextInt(150_000) - 40_000;
        return amount == 0 ? 1 : amount;
    }

    private String pick(String[] values) {
        return values[mRandom.nextInt(values.length)];
    }

    private Expense newExpense(UUID group, long amount) {
        return new Expense(UUID.randomUUID(), group, "e" + mRandom.nextInt(1000),
            RowsData.DAY.plusSeconds(mRandom.nextInt(1_000_000)), amount,
            CATEGORIES[mRandom.nextInt(3)], null, null, mRandom.nextBoolean() ? "note" : null);
    }

    private Expense inCurrency(Expense e, String currency, String rate) {
        boolean isMain = currency.equals(mRates.main);
        return e.withCurrency(currency, isMain ? null : rate, isMain ? null : mRates.main);
    }

    /** Worth what its own rate says, or the latest one. */
    private Expense worth(Expense e) {
        Long worth = mRates.convert(e.amountMinor, e.currency, e.rate, e.rateCurrency);
        assertNotNull(worth);
        return new Expense(e.id, e.groupId, e.title, e.date, e.amountMinor, e.categoryId, e.typeId,
            e.trashedAt, e.note, e.currency, e.rate, e.rateCurrency, worth, e.splitId);
    }

    private List<UUID> newPhotos(int most, List<String> contents) {
        List<UUID> ids = new ArrayList<>();
        for (int i = mRandom.nextInt(most + 1); i > 0; i--) {
            String content = "photo " + mPhotos++;
            ids.add(data.photo(content));
            contents.add(content);
        }
        return ids;
    }

    // Steps

    private String add(UUID group) {
        Expense e = inCurrency(newExpense(group, amount()), pick(CURRENCIES), pick(RATES));
        List<String> contents = new ArrayList<>();
        data.add(e, newPhotos(3, contents).toArray(new UUID[0]));
        if (e.rate != null) mRates = mRates.with(e.currency, e.rate);
        mModel.put(e.id, new Entry(worth(e), contents));
        return "add";
    }

    private String saveRows(UUID group, boolean isSplit) {
        int count = 1 + mRandom.nextInt(4);
        String currency = pick(CURRENCIES);
        String rate = pick(RATES);
        String receipt = mRandom.nextBoolean() ? "receipt " + mPhotos++ : null;
        List<RowsRequest.Row> rows = new ArrayList<>();
        List<Entry> added = new ArrayList<>();
        Rates latest = mRates;
        for (int i = 0; i < count; i++) {
            if (!isSplit) {
                currency = pick(CURRENCIES);
                rate = pick(RATES);
            }
            Expense e = inCurrency(newExpense(group, amount()), currency, rate);
            List<String> contents = new ArrayList<>();
            List<UUID> photos = newPhotos(4, contents);
            boolean getsReceipt = receipt != null && mRandom.nextInt(3) > 0;
            if (getsReceipt) contents.add(receipt);
            boolean typed = mRandom.nextBoolean();
            rows.add(new RowsRequest.Row(e, photos, getsReceipt, typed));
            if (typed && e.rate != null) latest = latest.with(e.currency, e.rate);
            added.add(new Entry(worth(e), contents));
        }
        save(new RowsRequest(group, rows, receipt == null ? null : data.photo(receipt), isSplit, null));
        mRates = latest;
        UUID link = isSplit && count > 1 ? newLink(added.get(0).expense.id) : null;
        for (Entry e : added) mModel.put(e.expense.id, e.with(e.expense.withSplit(link)));
        return isSplit ? "split of a new one" : "rows";
    }

    private void save(RowsRequest request) {
        mUndo = data.save(request);
        mRequest = request;
        mMainOfUndo = mRates.main;
        mBefore = null;
        mAfter = null;
    }

    /** The app chooses it, so the model has to look. It must not be that of another split. */
    private UUID newLink(UUID part) {
        UUID link = data.dao.findExpenseOrTrash(part).splitId;
        assertNotNull(link);
        assertTrue(mLinks.add(link));
        return link;
    }

    private RowsRequest splitRequest(Entry original, List<Entry> parts) {
        Expense e = original.expense;
        StoredExpense stored = data.stored(e.id);
        // One of its own photos, or a new one, can be the receipt.
        boolean ownReceipt = !original.photos.isEmpty() && mRandom.nextInt(3) == 0;
        String receipt = ownReceipt ? original.photos.get(0)
            : mRandom.nextBoolean() ? "receipt " + mPhotos++ : null;
        UUID receiptId = ownReceipt ? stored.photoIds.get(0)
            : receipt == null ? null : data.photo(receipt);
        String rate = e.rate != null ? e.rate
            : e.currency.equals(mRates.main) ? null : mRates.of(e.currency);
        String rateCurrency = e.rate != null ? e.rateCurrency : mRates.main;

        int count = 2 + mRandom.nextInt(3);
        long left = e.amountMinor;
        List<RowsRequest.Row> rows = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            long amount = i == count - 1 ? left : amount();
            left -= amount;
            Expense typed = newExpense(e.groupId, amount).withCurrency(e.currency, null, null);
            List<String> contents = new ArrayList<>();
            List<UUID> photos = new ArrayList<>();
            if (i == 0) {
                typed = new Expense(e.id, e.groupId, typed.title, typed.date, amount, typed.categoryId,
                    null, null, typed.note).withCurrency(e.currency, null, null);
                contents.addAll(original.photos);
                photos.addAll(stored.photoIds);
            }
            photos.addAll(newPhotos(Math.min(1, 4 - Math.min(4, photos.size())), contents));
            boolean getsReceipt = receiptId != null && mRandom.nextBoolean()
                && (photos.contains(receiptId) || photos.size() < 5);
            if (getsReceipt && !photos.contains(receiptId)) contents.add(receipt);
            rows.add(new RowsRequest.Row(typed, photos, getsReceipt, false));
            // A null note leaves the first one its note.
            Expense saved = i == 0 && typed.note == null ? typed.withNote(e.note) : typed;
            saved = amount == e.amountMinor
                ? new Expense(saved.id, saved.groupId, saved.title, saved.date, amount,
                    saved.categoryId, null, null, saved.note, e.currency, e.rate, e.rateCurrency,
                    e.mainMinor)
                : worth(saved.withCurrency(e.currency, rate, rate == null ? null : rateCurrency));
            parts.add(new Entry(saved, contents));
        }
        return new RowsRequest(e.groupId, rows, receiptId, true, stored);
    }

    private String split(Entry original) {
        List<Entry> parts = new ArrayList<>();
        RowsRequest request = splitRequest(original, parts);
        save(request);
        UUID id = original.expense.id;
        UUID link = original.expense.splitId != null ? original.expense.splitId : newLink(id);
        long sum = 0;
        for (Entry e : parts) {
            mModel.put(e.expense.id, e.with(e.expense.withSplit(link)));
            sum += e.expense.amountMinor;
        }
        assertEquals("nothing more or less is spent", original.expense.amountMinor, sum);
        mBefore = original;
        mAfter = mModel.get(id);
        return original.expense.splitId == null ? "split" : "split a part";
    }

    /** As the editor does it, which knows nothing of the link. */
    private String edit(Entry old, UUID group) {
        Expense e = newExpense(group, amount());
        e = inCurrency(new Expense(old.expense.id, group, e.title, e.date, e.amountMinor, e.categoryId,
            null, null, ""), pick(CURRENCIES), pick(RATES));
        List<UUID> ids = new ArrayList<>(data.repository.photos().idsOf(e.id));
        List<String> contents = new ArrayList<>(old.photos);
        if (!ids.isEmpty()) {
            int removed = mRandom.nextInt(ids.size());
            ids.remove(removed);
            contents.remove(removed);
        }
        Expense typed = e;
        assertTrue(Await.<Boolean>result(c -> data.repository.updateExpense(typed, ids, c)));
        if (e.rate != null) {
            mRates = mRates.with(e.currency, e.rate);
        } else if (e.currency.equals(old.expense.currency)) {
            // In the currency of the app now, but it keeps the rate it was entered with.
            e = e.withCurrency(e.currency, old.expense.rate, old.expense.rateCurrency);
        }
        mModel.put(e.id, new Entry(worth(e.withNote(null)).withSplit(old.expense.splitId), contents));
        return "edit";
    }

    private String move(Entry e, UUID group) {
        assertTrue(Await.<Boolean>result(c -> data.repository.moveExpenses(
            Collections.singletonList(e.expense.id), group, c)));
        mModel.put(e.expense.id, e.with(e.expense.restoredTo(group)));
        return "move";
    }

    private Entry inTrash(Entry e) {
        Expense x = e.expense;
        return e.with(new Expense(x.id, x.groupId, x.title, x.date, x.amountMinor, x.categoryId,
            x.typeId, data.now, x.note, x.currency, x.rate, x.rateCurrency, x.mainMinor, x.splitId));
    }

    private String delete(Entry e) {
        data.delete(e.expense.id);
        mModel.put(e.expense.id, inTrash(e));
        return "delete";
    }

    private String deleteGroup(UUID group) {
        Await.<UndoToken>result(c -> data.repository.deleteGroup(group, c));
        mGroupsInTrash.add(group);
        return "delete group";
    }

    private String restore() {
        List<TrashItem> trash = Await.value(data.repository.getTrash(), items ->
            items.stream().filter(i -> i.isGroup).count() == mGroupsInTrash.size()
                && items.stream().filter(i -> !i.isGroup).count()
                == mModel.values().stream().filter(e -> e.expense.trashedAt != null).count());
        if (trash.isEmpty()) return "nothing to restore";
        TrashItem item = trash.get(mRandom.nextInt(trash.size()));
        assertTrue(Await.<RestoreResult>result(c -> data.repository.restore(item, c)).restored);
        if (item.isGroup) {
            mGroupsInTrash.remove(item.id);
        } else {
            Entry e = mModel.get(item.id);
            mModel.put(item.id, e.with(e.expense.restoredTo(e.expense.groupId)));
            mGroupsInTrash.remove(e.expense.groupId);
        }
        return "restore";
    }

    private String undo(UUID group) {
        if (mRequest == null) return "nothing to undo";
        Entry split = mBefore == null ? null : mModel.get(mBefore.expense.id);
        if (isActive(split)) {
            // Now and then something happens to the expense just before.
            int what = mRandom.nextInt(12);
            if (what == 0) edit(split, group);
            else if (what == 1) move(split, group);
            else if (what == 2) delete(split);
        }
        boolean possible = true;
        if (mBefore != null) {
            Entry now = mModel.get(mBefore.expense.id);
            possible = isActive(now) && now.isLike(mAfter) && mMainOfUndo.equals(mRates.main);
        }
        assertEquals(possible, data.undo(mUndo));
        if (!possible) return "undo refused";
        for (UUID id : mUndo.addedIds) {
            Entry e = mModel.get(id);
            if (isActive(e)) mModel.put(id, inTrash(e));
        }
        if (mBefore == null) return "undo";
        mModel.put(mBefore.expense.id, mBefore);
        // The offer is gone. A second one would find the expense changed.
        mRequest = null;
        return "undo of a split";
    }

    /** Saving the same rows once more must change nothing, whatever has happened with them since. */
    private String again() {
        if (mRequest == null) return "nothing to save again";
        boolean isThere = false;
        for (UUID id : mUndo.addedIds) isThere |= mModel.containsKey(id);
        if (!isThere) {
            assertNull(Await.<RowsResult>result(
                c -> data.repository.findSavedRows(mRequest, c)));
            return "deleted for good";
        }
        assertEquals(mUndo.addedIds, data.save(mRequest).addedIds);
        assertTrue(Await.<RowsResult>result(
            c -> data.repository.findSavedRows(mRequest, c)).isSaved());
        return "again";
    }

    private String changeMainCurrency() {
        String currency = pick(CURRENCIES);
        String rate = pick(RATES);
        assertTrue(Await.<Boolean>result(c -> data.repository.changeCurrency(currency, rate, c)));
        if (currency.equals(mRates.main)) return "same currency";
        mRates = mRates.withMain(currency, rate);
        for (Map.Entry<UUID, Entry> e : mModel.entrySet()) {
            e.setValue(e.getValue().with(worth(e.getValue().expense)));
        }
        return "main currency";
    }

    private String changeRate() {
        String currency = pick(CURRENCIES);
        String rate = pick(RATES);
        data.saveRate(currency, rate);
        mRates = mRates.with(currency, rate);
        return "rate";
    }

    /** One of the writes of a split fails. The photos that the screen had are its own again. */
    private String failure(Entry original) {
        RowsRequest request = splitRequest(original, new ArrayList<>());
        List<RowsRequest.Row> rows = request.rows;
        data.failBefore(mRandom.nextBoolean() ? "UPDATE ON expenses"
            : "INSERT ON expenses WHEN NEW.id = '" + rows.get(rows.size() - 1).expense.id + "'");
        data.failure(request);
        data.repair();
        List<UUID> unsaved = new ArrayList<>();
        for (RowsRequest.Row row : rows) unsaved.addAll(row.photoIds);
        if (request.receiptId != null) unsaved.add(request.receiptId);
        data.repository.photos().release(unsaved);
        data.repository.photos().deleteUnused(unsaved); // as discard() does, without waiting
        return "failure";
    }

    private String emptyTrash() {
        if (!mGroupsInTrash.isEmpty()) return restore(); // the other steps need both groups
        assertTrue(Await.<Boolean>result(data.repository::emptyTrash));
        mModel.values().removeIf(e -> !isActive(e));
        return "empty trash";
    }
}
