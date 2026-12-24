package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.backup.BackupResult;
import androidsamples.java.ManageExpenses.data.backup.SplitLink;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.CurrencyRate;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.testing.Await;

/**
 * Whatever saves a part of a split keeps its link. The editors build an {@link Expense} from their
 * fields, without it, so one forgotten place would take it away with every edit.
 */
@RunWith(AndroidJUnit4.class)
public class LinkKeptTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 3, 1, 8, 0);
    private static final UUID SPLIT = UUID.randomUUID();
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;
    private static final char[] PASSWORD = "correct horse".toCharArray();

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final File mFile = new File(mContext.getCacheDir(), "link-kept");
    private ExpenseDatabase mDatabase;
    private ExpenseDao mDao;
    private ExpenseRepository mRepository;
    private ExpenseGroup mFood;
    private ExpenseGroup mTrip;
    /** Two parts of a split, and an expense that is none. */
    private Expense mMilk;
    private Expense mSoap;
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
        mMilk = new Expense(UUID.randomUUID(), mFood.id, "Milk", DAY, 500, FOOD, BuiltInLabels.NEED,
            null, "fresh", "USD", "84.5", "INR", 42_250, SPLIT);
        mSoap = new Expense(UUID.randomUUID(), mFood.id, "Soap", DAY, 700).withSplit(SPLIT);
        mBus = new Expense(UUID.randomUUID(), mFood.id, "Bus", DAY, 900);
        mDao.insertExpenses(Arrays.asList(mMilk, mSoap, mBus));
        mDatabase.currencyDao().insert(
            Collections.singletonList(new CurrencyRate("USD", "86", false)));
    }

    @After
    public void close() {
        mDatabase.close();
        mFile.delete();
    }

    private ExpenseGroup group(String name) {
        return Await.<GroupResult>result(c -> mRepository.addCustomGroup(name, null, null, c)).group;
    }

    private Expense stored(Expense expense) {
        return mDao.findExpenseOrTrash(expense.id);
    }

    /** After every way of saving: the parts are still parts, and nothing else has become one. */
    private void assertLinksKept() {
        assertEquals(SPLIT, stored(mMilk).splitId);
        assertEquals(SPLIT, stored(mSoap).splitId);
        assertNull(stored(mBus).splitId);
    }

    /** As an editor builds it. */
    private static Expense typed(Expense old, UUID groupId, String title, long amount) {
        return new Expense(old.id, groupId, title, old.date.plusDays(1), amount, null, null, null, "")
            .withCurrency(old.currency, null, null);
    }

    // The copies

    @Test
    public void everyCopy_keepsTheLink_exceptDuplicate() throws Exception {
        Rates rates = Rates.of(Arrays.asList(new CurrencyRate("INR", "1", true),
            new CurrencyRate("USD", "86", false), new CurrencyRate("EUR", "91", false)));
        Expense withoutRate = mMilk.withCurrency("USD", null, null);
        List<Expense> copies = Arrays.asList(
            mMilk.withLabels(null, null),
            mMilk.withCurrency("EUR", "91", "INR"),
            withoutRate,
            mMilk.withNote(null),
            mMilk.withNote("other"),
            mMilk.restoredTo(mTrip.id),
            mMilk.revalued(rates),
            // Every way through settled()
            withoutRate.settled(rates, mMilk),
            typed(mMilk, mFood.id, "x", 1).withSplit(SPLIT).settled(rates, mMilk),
            withoutRate.settled(rates, null),
            mSoap.settled(rates, null));
        for (int i = 0; i < copies.size(); i++) assertEquals("copy " + i, SPLIT, copies.get(i).splitId);
        assertNull("a duplicate", mMilk.copy(UUID.randomUUID(), DAY).splitId);
        assertNull(mMilk.withSplit(null).splitId);
        assertEquals("nothing else changes", mMilk, mMilk.withSplit(null).withSplit(SPLIT));
        assertTrue(!mMilk.equals(mMilk.withSplit(null)));
        assertTrue(!mMilk.equals(mMilk.withSplit(UUID.randomUUID())));

        // Who adds a method that copies an expense has to look at the link, and at this test.
        Set<String> names = new TreeSet<>();
        for (Method method : Expense.class.getDeclaredMethods()) {
            if (method.getReturnType() == Expense.class && !Modifier.isStatic(method.getModifiers())) {
                names.add(method.getName());
            }
        }
        assertEquals(new TreeSet<>(Arrays.asList("copy", "withLabels", "withCurrency", "worth",
            "settled", "revalued", "withNote", "restoredTo", "withSplit")), names);
    }

    @Test
    public void duplicate_hasNoLink() {
        Expense copy = Await.result(c -> mRepository.loadDuplicate(mMilk.id, c));
        assertNull(copy.splitId);
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(copy, c)));
        assertNull(stored(copy).splitId);
        assertLinksKept();
    }

    /** "Repeat" from a part: the expense stays a part, and those that are added are none. */
    @Test
    public void recurringExpenseFromAPart_addsOrdinaryExpenses() {
        RecurringRule rule = Await.result(c -> mRepository.loadNewRuleFrom(mSoap.id, c));
        RecurringRule weekly = rule.edited(rule.title, rule.amountMinor, null, null, null, mFood.id,
            RecurringRule.Unit.WEEK, 1, rule.startDate, null);
        int added = Await.<RecurringResult>result(
            c -> mRepository.addRuleFrom(mSoap.id, weekly, c)).added;
        assertTrue(added > 0);
        assertLinksKept();
        assertEquals(2, mDao.allExpenses().stream().filter(e -> e.splitId != null).count());
    }

    // Saving

    @Test
    public void edit() {
        Expense edited = typed(mMilk, mFood.id, "Oat milk", 600);
        assertNull(edited.splitId);
        assertTrue(Await.<Boolean>result(c -> mRepository.updateExpense(edited, c)));
        assertEquals("Oat milk", stored(mMilk).title);
        assertEquals(50_700, stored(mMilk).mainMinor);
        // Neither can an editor give it another link, or give one to an expense that has none.
        assertTrue(Await.<Boolean>result(
            c -> mRepository.updateExpense(mSoap.withSplit(UUID.randomUUID()), c)));
        assertTrue(Await.<Boolean>result(c -> mRepository.updateExpense(mBus.withSplit(SPLIT), c)));
        assertLinksKept();
    }

    @Test
    public void editWithPhotos_andIntoAnotherGroup() throws Exception {
        UUID photo = UUID.randomUUID();
        File file = mRepository.photos().file(photo);
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), new byte[] {1});
        List<UUID> photos = Collections.singletonList(photo);
        for (Expense e : Arrays.asList(mMilk, mSoap, mBus)) {
            boolean first = e == mMilk;
            assertTrue(Await.<Boolean>result(c -> mRepository.updateExpense(
                typed(e, mTrip.id, "x", 1), first ? photos : Collections.emptyList(), c)));
            assertEquals(mTrip.id, stored(e).groupId);
        }
        assertEquals(1, mDatabase.photoDao().of(mMilk.id).size());
        assertLinksKept();
    }

    /** A new part that was saved, before Android closed the app and the user saved it once more. */
    @Test
    public void savingANewExpenseTwice() {
        for (Expense e : Arrays.asList(mMilk, mSoap, mBus)) {
            assertTrue(Await.<Boolean>result(
                c -> mRepository.addExpense(typed(e, mFood.id, "again", 5), c)));
            assertEquals("again", stored(e).title);
            assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(
                typed(e, mTrip.id, "again 2", 5), Collections.emptyList(), c)));
            assertEquals("again 2", stored(e).title);
        }
        assertLinksKept();
        for (Expense e : Arrays.asList(mMilk, mSoap, mBus)) {
            Await.<ExpenseGroup>result(c -> mRepository.addExpenseToMonth(
                typed(e, mFood.id, "quick", 5), Collections.emptyList(), c));
            assertEquals("quick", stored(e).title);
        }
        assertLinksKept();
        // Also if it is in the trash by now.
        Await.<UndoToken>result(
            c -> mRepository.deleteExpenses(Arrays.asList(mMilk.id, mBus.id), c));
        for (Expense e : Arrays.asList(mMilk, mBus)) {
            assertTrue(Await.<Boolean>result(
                c -> mRepository.addExpense(typed(e, mFood.id, "back", 5), c)));
            assertEquals("back", mDao.findExpense(e.id).title);
        }
        assertLinksKept();
    }

    @Test
    public void newExpense_getsTheLinkItHas() {
        Expense part = new Expense(UUID.randomUUID(), mFood.id, "Bread", DAY, 5).withSplit(SPLIT);
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(part, c)));
        assertEquals(part, stored(part));
    }

    @Test
    public void labelsOfSeveral_andMoving() {
        List<UUID> all = Arrays.asList(mMilk.id, mSoap.id, mBus.id);
        Await.<Integer>result(c -> mRepository.setLabels(all,
            LabelChange.NONE.category(null).type(BuiltInLabels.WANT), c));
        assertEquals(BuiltInLabels.WANT, stored(mMilk).typeId);
        assertLinksKept();
        assertTrue(Await.<Boolean>result(c -> mRepository.moveExpenses(
            Arrays.asList(mMilk.id, mBus.id), mTrip.id, c)));
        assertEquals(mTrip.id, stored(mMilk).groupId);
        assertLinksKept();
        assertTrue(Await.<Boolean>result(c -> mRepository.moveExpenses(all, mTrip.id, c)));
        assertLinksKept();
    }

    @Test
    public void trash_undo_andRestore() {
        List<Expense> before = Arrays.asList(stored(mMilk), stored(mSoap), stored(mBus));
        UndoToken token = Await.result(
            c -> mRepository.deleteExpenses(Arrays.asList(mMilk.id, mBus.id), c));
        assertNotNull(stored(mMilk).trashedAt);
        assertLinksKept();
        assertTrue(Await.<Boolean>result(c -> mRepository.undo(token, c)));
        assertEquals(before, Arrays.asList(stored(mMilk), stored(mSoap), stored(mBus)));

        Await.<UndoToken>result(
            c -> mRepository.deleteExpenses(Collections.singletonList(mMilk.id), c));
        TrashItem item = Await.value(mRepository.getTrash()).get(0);
        assertTrue(Await.<RestoreResult>result(c -> mRepository.restore(item, c)).restored);
        assertEquals(before, Arrays.asList(stored(mMilk), stored(mSoap), stored(mBus)));
        // Deleting one for good leaves the others as they are.
        Await.<UndoToken>result(
            c -> mRepository.deleteExpenses(Collections.singletonList(mMilk.id), c));
        assertTrue(Await.<Boolean>result(mRepository::emptyTrash));
        assertNull(stored(mMilk));
        assertEquals(mSoap, stored(mSoap));
    }

    @Test
    public void trashAndRestoreOfTheGroup_andOfOneExpenseWithIt() {
        Await.<UndoToken>result(c -> mRepository.deleteGroup(mFood.id, c));
        assertLinksKept();
        TrashItem group = Await.value(mRepository.getTrash()).get(0);
        assertTrue(Await.<RestoreResult>result(c -> mRepository.restore(group, c)).restored);
        assertEquals(mMilk, mDao.findExpense(mMilk.id));
        assertLinksKept();

        Await.<UndoToken>result(
            c -> mRepository.deleteExpenses(Collections.singletonList(mMilk.id), c));
        Await.<UndoToken>result(c -> mRepository.deleteGroup(mFood.id, c));
        TrashItem milk = Await.value(mRepository.getTrash()).stream()
            .filter(i -> !i.isGroup).findFirst().get();
        assertNotNull(
            Await.<RestoreResult>result(c -> mRepository.restore(milk, c)).groupBroughtBack);
        assertEquals(mMilk, mDao.findExpense(mMilk.id));
        assertLinksKept();
        UndoToken all = Await.result(mRepository::deleteAll);
        assertTrue(Await.<Boolean>result(c -> mRepository.undo(all, c)));
        assertLinksKept();
    }

    @Test
    public void deletedCategoryAndType() {
        assertEquals(1, (int) Await.<Integer>result(c -> mRepository.deleteCategory(FOOD, c)));
        assertEquals(1,
            (int) Await.<Integer>result(c -> mRepository.deleteType(BuiltInLabels.NEED, c)));
        assertEquals(mMilk.withLabels(null, null), stored(mMilk));
        assertLinksKept();
    }

    @Test
    public void mainCurrencyChanged_andBack() {
        Await.<UndoToken>result(
            c -> mRepository.deleteExpenses(Collections.singletonList(mSoap.id), c));
        assertTrue(Await.<Boolean>result(c -> mRepository.changeCurrency("USD", "85", c)));
        assertEquals(500, stored(mMilk).mainMinor);
        assertLinksKept();
        assertTrue(Await.<Boolean>result(c -> mRepository.changeCurrency("INR", null, c)));
        assertEquals(mMilk, stored(mMilk));
        assertLinksKept();
        assertTrue(Await.<Boolean>result(c -> mRepository.saveRate("USD", "99", c)));
        assertEquals(mMilk, stored(mMilk));
    }

    // Files

    private ExpenseRepository.TransferResult importText(String text) throws Exception {
        Files.write(mFile.toPath(), text.getBytes(StandardCharsets.UTF_8));
        ExpenseRepository.TransferResult r =
            Await.result(c -> mRepository.importCsv(Uri.fromFile(mFile), c));
        if (r.error != null) throw new AssertionError(r.error);
        return r;
    }

    private String export() throws Exception {
        assertNull(Await.<ExpenseRepository.TransferResult>result(
            c -> mRepository.exportCsv(Uri.fromFile(mFile), c)).error);
        return new String(Files.readAllBytes(mFile.toPath()), StandardCharsets.UTF_8);
    }

    @Test
    public void importedRowOverAnExpenseFromTheTrash() throws Exception {
        String other = SplitLink.write(UUID.randomUUID());
        String text = "Group,Date,Amount,Description,ID,Split\n"
            + "Food,someday,5.00,Milk," + mMilk.id + "," + other + "\n"
            + "Food,someday,9.00,Bus," + mBus.id + "," + other + "\n"
            + "Food,someday,1.00,New," + UUID.randomUUID() + "," + other + "\n";
        Await.<UndoToken>result(
            c -> mRepository.deleteExpenses(Arrays.asList(mMilk.id, mBus.id), c));
        assertEquals(3, importText(text).unreadable);
        for (ImportRow row : Await.value(mRepository.getImportRows())) {
            assertTrue(Await.<Boolean>result(c -> mRepository.addImportRow(
                row, "Food", row.title + " fixed", LocalDate.of(2026, 3, 2).atStartOfDay(), 1234, c)));
        }
        assertEquals("Milk fixed", mDao.findExpense(mMilk.id).title);
        assertEquals("Bus fixed", mDao.findExpense(mBus.id).title);
        assertLinksKept();
        // A corrected row is added without its link.
        Expense added = mDao.allExpenses().stream()
            .filter(e -> e.title.equals("New fixed")).findFirst().get();
        assertNull(added.splitId);
    }

    /** What the app has stays as it is, whatever the file says; new expenses get their link. */
    @Test
    public void csvImport() throws Exception {
        String own = export();
        String other = own.replace(SplitLink.write(SPLIT), SplitLink.write(UUID.randomUUID()));
        String none = own.replace(SplitLink.write(SPLIT), "");
        for (String file : new String[] {own, other, none}) {
            assertEquals(0, importText(file).expenses);
            assertLinksKept();
            // From the trash, too.
            Await.<UndoToken>result(c -> mRepository.deleteExpenses(
                Arrays.asList(mMilk.id, mBus.id), c));
            assertEquals(2, importText(file).expenses);
            assertNotNull(mDao.findExpense(mMilk.id));
            assertLinksKept();
        }
        Await.<UndoToken>result(mRepository::deleteAll);
        assertTrue(Await.<Boolean>result(mRepository::emptyTrash));
        assertEquals(3, importText(own).expenses);
        assertLinksKept();
    }

    /** An encrypted backup takes an expense out of the trash and leaves its link. */
    @Test
    public void restoreOfABackup_overTheTrash() {
        assertNull(Await.<BackupResult>result(
            c -> mRepository.createBackup(Uri.fromFile(mFile), PASSWORD, c)).error);
        Await.<UndoToken>result(
            c -> mRepository.deleteExpenses(Arrays.asList(mMilk.id, mBus.id), c));
        BackupResult restored = Await.result(
            c -> mRepository.restoreBackup(Uri.fromFile(mFile), PASSWORD, c));
        assertNull(restored.error);
        assertEquals(2, restored.expenses);
        assertEquals(mMilk, mDao.findExpense(mMilk.id));
        assertLinksKept();
    }
}
