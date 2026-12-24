package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.backup.BackupResult;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.Converters;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpensePhoto;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.RecurringRule.Unit;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.OldDatabase;

/** Photos, notes, recurring expenses, the trash and backups together: nothing may get lost. */
@RunWith(AndroidJUnit4.class)
public class RandomUseV7Test {
    private static final String OLD_DB = "data-safety-v7";
    private static final char[] PASSWORD = "correct horse".toCharArray();
    private static final long MONTH_MS = 31L * 24 * 60 * 60 * 1000;

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final File mFile = new File(mContext.getCacheDir(), "safety.mebackup");
    private LocalDateTime mNow = LocalDateTime.of(2026, 1, 15, 12, 0);
    private ExpenseDatabase mDatabase;
    private ExpenseRepository mRepository;
    private ExpenseDao mDao;

    @After
    public void close() {
        mDatabase.close();
        mContext.deleteDatabase(OLD_DB);
    }

    private void newPhone() {
        if (mDatabase != null) mDatabase.close();
        File[] photos = new File(mContext.getFilesDir(), "photos").listFiles();
        if (photos != null) for (File photo : photos) assertTrue(photo.delete());
        mContext.getSharedPreferences("trash", Context.MODE_PRIVATE).edit().clear().commit();
        use(ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build());
    }

    private void use(ExpenseDatabase database) {
        mDatabase = database;
        mDao = database.expenseDao();
        mRepository = new ExpenseRepository(mContext, database, () -> mNow);
    }

    private BackupResult backUp(File file) {
        BackupResult r =
            Await.result(c -> mRepository.createBackup(Uri.fromFile(file), PASSWORD, c));
        if (r.error != null) throw new AssertionError(r.error);
        return r;
    }

    private BackupResult restore(File file) {
        BackupResult r =
            Await.result(c -> mRepository.restoreBackup(Uri.fromFile(file), PASSWORD, c));
        if (r.error != null) throw new AssertionError(r.error);
        return r;
    }

    private void addDue() {
        Await.<Integer>result(mRepository::addDueExpenses);
    }

    /** Everything in the database and all photos, to compare. */
    private List<Object> everything() throws IOException {
        Map<UUID, Integer> files = new TreeMap<>();
        for (ExpensePhoto photo : mDatabase.photoDao().all()) {
            File file = mRepository.photos().file(photo.id);
            files.put(photo.id, Arrays.hashCode(Files.readAllBytes(file.toPath())));
        }
        List<Expense> expenses = mDao.allExpensesAndTrash();
        expenses.sort((a, b) -> a.id.compareTo(b.id));
        List<ExpenseGroup> groups = mDao.allGroupsAndTrash();
        groups.sort((a, b) -> a.id.compareTo(b.id));
        List<RecurringRule> rules = mDatabase.recurringDao().allRules();
        rules.sort((a, b) -> a.id.compareTo(b.id));
        return Arrays.asList(mDao.allTypes(), mDao.allCategories(), groups, expenses,
            mDatabase.photoDao().all(), rules,
            new HashSet<>(mDatabase.recurringDao().allOccurrences()), files);
    }

    private void assertUnchanged(String at, List<Object> before) throws IOException {
        List<Object> now = everything();
        String[] parts = {"types", "categories", "groups", "expenses", "photos", "rules", "days",
            "files"};
        for (int i = 0; i < parts.length; i++) {
            assertEquals(at + ": " + parts[i], before.get(i), now.get(i));
        }
    }

    private List<UUID> newPhotos(Random random) throws IOException {
        List<UUID> ids = new ArrayList<>();
        for (int i = random.nextInt(4); i > 0; i--) {
            UUID id = UUID.randomUUID();
            File file = mRepository.photos().file(id);
            file.getParentFile().mkdirs();
            Files.write(file.toPath(), new byte[] {(byte) random.nextInt(), (byte) i});
            ids.add(id);
        }
        return ids;
    }

    @Test
    public void randomUse_losesNothing() throws Exception {
        // Has also passed with the seeds 0 to 29, which takes 7 minutes.
        for (int seed = 0; seed < 2; seed++) {
            mNow = LocalDateTime.of(2026, 1, 15, 12, 0);
            newPhone();
            randomUse(new Random(seed), "seed " + seed);
        }
    }

    private void randomUse(Random random, String where) throws Exception {
        Map<UUID, List<UUID>> photosOf = new HashMap<>();
        Set<UUID> plainRules = new HashSet<>(); // never changed or paused: each of their days counts
        File older = new File(mContext.getCacheDir(), "older.mebackup");
        Set<UUID> inOlder = new HashSet<>();
        UndoToken token = null;
        for (int step = 0; step < 100; step++) {
            mNow = mNow.plusHours(random.nextInt(40));
            List<Expense> before = mDao.allExpensesAndTrash();
            List<Expense> active = mDao.allExpenses();
            List<ExpenseGroup> groups = mDao.allGroups();
            List<RecurringRule> rules = mDatabase.recurringDao().allRules();
            Expense any = active.isEmpty() ? null : active.get(random.nextInt(active.size()));
            ExpenseGroup group = groups.isEmpty() ? null : groups.get(random.nextInt(groups.size()));
            RecurringRule rule = rules.isEmpty() ? null : rules.get(random.nextInt(rules.size()));
            Set<UUID> old = new HashSet<>(); // what may be deleted now
            int amount = step;
            int what = random.nextInt(18);
            String at = where + " step " + step + " (" + what + ")";
            if (what < 3 || group == null) {
                Expense e = new Expense(UUID.randomUUID(), UUID.randomUUID(), "quick", mNow, step,
                    null, null, null, random.nextBoolean() ? "note " + step : null);
                List<UUID> photos = newPhotos(random);
                Await.<ExpenseGroup>result(c -> mRepository.addExpenseToMonth(e, photos, c));
                photosOf.put(e.id, photos);
            } else if (what == 3) {
                Await.<GroupResult>result(c ->
                    mRepository.addCustomGroup("G" + random.nextInt(4), null, null, c));
            } else if (what == 4 && any != null) {
                List<UUID> photos = new ArrayList<>(photosOf.getOrDefault(any.id, new ArrayList<>()));
                if (!photos.isEmpty()) photos.remove(random.nextInt(photos.size()));
                for (UUID id : newPhotos(random)) if (photos.size() < 5) photos.add(id);
                Expense e = new Expense(any.id, group.id, "edited", any.date, step, null, null, null,
                    any.note);
                assertTrue(at, Await.<Boolean>result(c -> mRepository.updateExpense(e, photos, c)));
                photosOf.put(e.id, photos);
            } else if (what == 5 || what == 6) {
                Unit unit = Unit.values()[random.nextInt(4)];
                RecurringRule r = RecurringRule.create("rule " + step, 100 + step, null, null, "n",
                    random.nextBoolean() ? group.id : null, unit, 1 + random.nextInt(3),
                    mNow.toLocalDate().minusDays(random.nextInt(60) - 10),
                    random.nextInt(4) == 0 ? mNow.toLocalDate().plusDays(20) : null);
                Await.<RecurringResult>result(c -> mRepository.addRule(r, c));
                plainRules.add(r.id);
            } else if (what == 7 && any != null) {
                RecurringRule r =
                    Await.result(c -> mRepository.loadNewRuleFrom(any.id, c));
                Await.<RecurringResult>result(c -> mRepository.addRuleFrom(any.id, r, c));
                plainRules.add(r.id);
            } else if (what == 8 && rule != null) {
                plainRules.remove(rule.id);
                Await.<RecurringResult>result(
                    c -> mRepository.setRulePaused(rule.id, !rule.paused, c));
            } else if (what == 9 && rule != null) {
                plainRules.remove(rule.id);
                Await.<RecurringResult>result(c -> mRepository.updateRule(rule.edited("changed",
                    amount, null, null, null, null, Unit.WEEK, 1, rule.startDate, null), c));
            } else if (what == 10 && any != null) {
                token = Await.result(
                    c -> mRepository.deleteExpenses(Collections.singletonList(any.id), c));
            } else if (what == 11) {
                token = Await.result(c -> mRepository.deleteGroup(group.id, c));
            } else if (what == 12) {
                addDue();
                List<Object> all = everything();
                UndoToken t = Await.result(mRepository::deleteAll);
                assertEquals(at, 0, mDao.allExpenses().size());
                assertTrue(at, Await.<Boolean>result(c -> mRepository.undo(t, c)));
                assertUnchanged(at, all);
            } else if (what == 13 && token != null) {
                UndoToken t = token;
                Await.<Boolean>result(c -> mRepository.undo(t, c));
                token = null;
            } else if (what == 14) { // the start of the app, also after a few weeks
                mNow = mNow.plusDays(random.nextInt(25));
                LocalDateTime limit = mNow.minusDays(TrashItem.DAYS_KEPT);
                Map<UUID, LocalDateTime> groupTimes = new HashMap<>();
                for (ExpenseGroup g : mDao.allGroupsAndTrash()) groupTimes.put(g.id, g.trashedAt);
                for (Expense e : before) {
                    LocalDateTime time = groupTimes.get(e.groupId);
                    if (e.trashedAt != null && !e.trashedAt.isAfter(limit)
                        || time != null && !time.isAfter(limit)) old.add(e.id);
                }
                mRepository.purgeTrashNow();
                addDue();
                List<Object> all = everything();
                addDue();
                assertUnchanged(at, all);
                for (Expense e : active) assertEquals(at, e, mDao.findExpense(e.id));
            } else if (what == 15) {
                addDue(); // a restore does it too
                backUp(older);
                inOlder.clear();
                for (Expense e : active) inOlder.add(e.id);
                List<Object> all = everything();
                BackupResult r = restore(older);
                assertEquals(at, 0, r.expenses + r.photos + r.rules);
                assertUnchanged(at, all);
            } else if (what == 16 && !inOlder.isEmpty()) {
                restore(older);
                for (UUID id : inOlder) assertTrue(at + " not restored", mDao.findExpense(id) != null);
                for (Expense e : active) assertEquals(at, e, mDao.findExpense(e.id));
                photosOf.clear(); // photos that had been removed are back
                for (ExpensePhoto p : mDatabase.photoDao().all()) {
                    photosOf.computeIfAbsent(p.expenseId, id -> new ArrayList<>()).add(p.id);
                }
                addDue();
            } else if (what == 17 && !hasOldTrash()) {
                addDue();
                File file = new File(mContext.getCacheDir(), "move.mebackup");
                List<Object> all = everything();
                backUp(file);
                newPhone();
                addDue(); // as at the first start; notes the time of the clock
                restore(file);
                assertUnchanged(at, all);
                addDue();
                assertUnchanged(at, all);
                token = null;
            }
            mRepository.photos().cleanUpNow(System.currentTimeMillis() + MONTH_MS);
            check(at, before, old, photosOf, plainRules);
        }
    }

    /** A restore gives it 30 new days, so the data would not be the same afterwards. */
    private boolean hasOldTrash() {
        LocalDateTime limit = mNow.minusDays(TrashItem.DAYS_KEPT);
        for (Expense e : mDao.allExpensesAndTrash()) {
            if (e.trashedAt != null && !e.trashedAt.isAfter(limit)) return true;
        }
        for (ExpenseGroup g : mDao.allGroupsAndTrash()) {
            if (g.trashedAt != null && !g.trashedAt.isAfter(limit)) return true;
        }
        return false;
    }

    private void check(String at, List<Expense> before, Set<UUID> old,
                       Map<UUID, List<UUID>> photosOf, Set<UUID> plainRules) throws IOException {
        Map<UUID, Expense> now = new HashMap<>();
        for (Expense e : mDao.allExpensesAndTrash()) now.put(e.id, e);
        for (Expense e : before) {
            assertTrue(at + " lost", now.containsKey(e.id) || old.contains(e.id));
        }
        everything(); // fails if a photo has no file
        for (UUID id : now.keySet()) {
            List<UUID> photos = new ArrayList<>();
            for (ExpensePhoto p : mDatabase.photoDao().of(id)) photos.add(p.id);
            assertEquals(at, photosOf.getOrDefault(id, Collections.emptyList()), photos);
        }
        Set<String> names = new HashSet<>();
        for (ExpenseGroup g : mDao.allGroups()) assertTrue(at + " name twice", names.add(g.name));
        addDue();
        for (RecurringRule rule : mDatabase.recurringDao().allRules()) {
            if (!plainRules.contains(rule.id)) continue;
            LocalDate last = mNow.toLocalDate();
            if (rule.endDate != null && rule.endDate.isBefore(last)) last = rule.endDate;
            Set<LocalDate> expected = new HashSet<>();
            for (int i = 0; ; i++) {
                LocalDate day = rule.unit == Unit.DAY ? rule.startDate.plusDays((long) i * rule.every)
                    : rule.unit == Unit.WEEK ? rule.startDate.plusWeeks((long) i * rule.every)
                    : rule.unit == Unit.MONTH ? rule.startDate.plusMonths((long) i * rule.every)
                    : rule.startDate.plusYears((long) i * rule.every);
                if (day.isAfter(last)) break;
                expected.add(day);
            }
            List<LocalDate> days = mDatabase.recurringDao().daysOf(rule.id);
            assertEquals(at + " " + rule.title, expected, new HashSet<>(days));
            assertEquals(at, days.size(), new HashSet<>(days).size());
        }
    }

    /** The way of the owner's data: an old version, the update, a backup, and a new phone. */
    @Test
    public void oldDatabases_reachANewPhone() throws Exception {
        for (int version : new int[] {1, 2, 3, 7, 8}) {
            if (version >= 7) newPhone(); // for its photo, no files of other tests
            SQLiteDatabase old = OldDatabase.create(mContext, OLD_DB, version);
            Random random = new Random(version);
            if (version >= 7) fillVersion7(old);
            String time = version < 3 ? "" : " 00:00:00";
            long sum = 0;
            int count = 0;
            for (int i = 0; i < 600; i++) {
                LocalDate day = LocalDate.of(2021, 1, 1).plusDays(random.nextInt(1500));
                String group = i % 3 == 0 ? "Goa, \"trip\"" : Months.format(YearMonth.from(day));
                long amount = random.nextInt(1_000_000) - 1000;
                count++;
                if (version >= 7) {
                    sum += insertIntoVersion7(old, version, i, day, amount);
                    continue;
                }
                old.execSQL("INSERT INTO diary_table (id, `group`, text, date, amount)"
                    + " VALUES (?,?,?,?,?)", new Object[] {UUID.randomUUID().toString(), group,
                    "Tea, \"x\"\n" + i, day.format(DateTimeFormatter.ofPattern(
                        "EEE, MMM dd, yyyy", Locale.US)) + time, amount / 100.0});
                sum += amount;
            }
            old.close();
            if (mDatabase != null) mDatabase.close();
            use(ExpenseDatabase.builder(mContext, OLD_DB).allowMainThreadQueries().build());
            assertEquals(count, mDao.allExpenses().size());
            assertEquals(sum, (long) Await.value(mRepository.getOverallTotal()));
            List<Object> all = everything();
            File csv = new File(mContext.getCacheDir(), "safety.csv");
            assertNull(Await.<ExpenseRepository.TransferResult>result(
                c -> mRepository.exportCsv(Uri.fromFile(csv), c)).error);
            backUp(mFile);

            newPhone();
            restore(mFile);
            assertUnchanged("version " + version, all);
            assertEquals(sum, (long) Await.value(mRepository.getOverallTotal()));

            // Also if the CSV file was imported before the backup is restored, and the other way.
            newPhone();
            assertEquals(count, Await.<ExpenseRepository.TransferResult>result(
                c -> mRepository.importCsv(Uri.fromFile(csv), c)).expenses);
            assertEquals(0, restore(mFile).expenses);
            assertEquals(count, mDao.allExpenses().size());
            assertEquals(sum, (long) Await.value(mRepository.getOverallTotal()));
            assertEquals(0, Await.<ExpenseRepository.TransferResult>result(
                c -> mRepository.importCsv(Uri.fromFile(csv), c)).expenses);
            mDatabase.close();
            mDatabase = null;
            mContext.deleteDatabase(OLD_DB);
        }
        newPhone();
    }

    private static final UUID OLD_TRIP = new UUID(7, 1);

    /** What the app of v8 to v12 had, apart from the expenses. */
    private void fillVersion7(SQLiteDatabase old) throws IOException {
        for (SpendType t : BuiltInLabels.TYPES) {
            old.execSQL("INSERT INTO spend_types VALUES (?,?,?,?)",
                new Object[] {t.id.toString(), t.name, t.colour, t.position});
        }
        for (Category c : BuiltInLabels.CATEGORIES) {
            old.execSQL("INSERT INTO categories VALUES (?,?,?,?,?,?)", new Object[] {c.id.toString(),
                c.name, c.icon, c.colour, Converters.fromUuid(c.usualTypeId), c.position});
        }
        old.execSQL("INSERT INTO currencies VALUES ('INR','1',1), ('USD','86',0), ('EUR','91.25',0)");
        old.execSQL("INSERT INTO expense_groups VALUES (?,'Goa, \"trip\"','2021-01-01 08:00:00',"
            + "'CUSTOM',NULL,'2021-02-01',NULL,NULL)", new Object[] {OLD_TRIP.toString()});
        for (YearMonth m = YearMonth.of(2021, 1); m.getYear() < 2026; m = m.plusMonths(1)) {
            old.execSQL("INSERT INTO expense_groups VALUES (?,?,'2021-01-02 08:00:00','MONTH',?,"
                + "NULL,NULL,NULL)", new Object[] {oldMonth(m), Months.format(m), m.toString()});
        }
        // Paused, so that a restore does not add its days.
        old.execSQL("INSERT INTO recurring_rules VALUES (?,'Rent',5,NULL,NULL,'note',?,'MONTH',1,"
            + "'2021-01-05',NULL,'2021-01-05',1,'2021-01-01 08:00:00','USD')",
            new Object[] {new UUID(7, 2).toString(), OLD_TRIP.toString()});
        old.execSQL("INSERT INTO recurring_occurrences VALUES (?,'2021-01-05',?)",
            new Object[] {new UUID(7, 2).toString(), new UUID(8, 0).toString()});
        File photo = mRepository.photos().file(new UUID(7, 3));
        photo.getParentFile().mkdirs();
        Files.write(photo.toPath(), new byte[] {1, 2, 3});
    }

    private static String oldMonth(YearMonth month) {
        return new UUID(9, month.getYear() * 12L + month.getMonthValue()).toString();
    }

    /** @return what the expense is worth */
    private static long insertIntoVersion7(SQLiteDatabase old, int version, int i, LocalDate day,
                                           long amount) {
        String[][] money = {{"INR", null}, {"USD", "84.5"}, {"EUR", "91.25"}, {"USD", "86.123456"}};
        String currency = money[i % money.length][0];
        String rate = money[i % money.length][1];
        long worth = rate == null ? amount : Rates.convert(amount, rate);
        String id = new UUID(8, i).toString();
        old.execSQL("INSERT INTO expenses VALUES (?,?,?,?,?,?,?,NULL,?,?,?,?,?"
            + (version == 7 ? ")" : ",NULL)"), new Object[] {id,
            i % 3 == 0 ? OLD_TRIP.toString() : oldMonth(YearMonth.from(day)), "Tea, \"x\"\n" + i,
            day + " 13:45:07", amount, BuiltInLabels.CATEGORIES.get(i % 12).id.toString(),
            i % 4 == 0 ? null : BuiltInLabels.NEED.toString(), i % 5 == 0 ? "note " + i : null,
            currency, rate, rate == null ? null : "INR", worth});
        if (version == 8 && i % 10 < 3) { // three parts each
            old.execSQL("UPDATE expenses SET split_id = ? WHERE id = ?",
                new Object[] {new UUID(10, i / 10).toString(), id});
        }
        if (i == 1) {
            old.execSQL("INSERT INTO expense_photos VALUES (?,?,0)",
                new Object[] {new UUID(7, 3).toString(), id});
        }
        return worth;
    }
}
