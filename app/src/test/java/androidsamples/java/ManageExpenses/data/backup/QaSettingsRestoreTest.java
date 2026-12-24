package androidsamples.java.ManageExpenses.data.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.JsonWriter;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.shadows.ShadowLog;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.lock.PinManager;
import androidsamples.java.ManageExpenses.logic.insights.CompareChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.ui.groups.HomeTotal;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Whatever a backup has for settings: the expenses must be the same as without them. */
@RunWith(AndroidJUnit4.class)
public class QaSettingsRestoreTest {
    private static final char[] PASSWORD = "invented password".toCharArray();
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 3, 15, 12, 0);
    private static final String ID = "00000000-0000-4000-8000-00000000000";
    private static final String DATA = "\"groups\":[{\"id\":\"" + ID + "1\",\"name\":\"Food\","
        + "\"created\":\"2026-03-01 08:00:00\",\"kind\":\"CUSTOM\"},{\"id\":\"" + ID + "2\","
        + "\"name\":\"Trip\",\"created\":\"2026-03-01 08:00:00\",\"kind\":\"CUSTOM\"}],"
        + "\"categories\":[{\"id\":\"" + ID + "3\",\"name\":\"Kites\",\"icon\":\"home\","
        + "\"colour\":\"red\",\"position\":40}],"
        + "\"expenses\":[{\"id\":\"" + ID + "4\",\"group\":\"" + ID + "1\",\"title\":\"Tea\","
        + "\"date\":\"2026-03-01 08:00:00\",\"amount\":500,\"category\":\"" + ID + "3\"},"
        + "{\"id\":\"" + ID + "5\",\"group\":\"" + ID + "2\",\"title\":\"Boat\","
        + "\"date\":\"2026-03-02 08:00:00\",\"amount\":-70000}]";

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final File mFile = new File(mContext.getCacheDir(), "qa.mebackup");
    private ExpenseDatabase mDatabase;
    private ExpenseRepository mRepository;

    @Before
    public void open() {
        Await.startOfApp(mContext);
        newPhone();
    }

    @After
    public void close() {
        mDatabase.close();
    }

    /** No data, and nothing was ever set. */
    private void newPhone() {
        if (mDatabase != null) mDatabase.close();
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        mRepository = new ExpenseRepository(mContext, mDatabase, () -> NOW);
        for (String file : SettingsBackup.LEFT_OUT.keySet()) prefs(file).edit().clear().commit();
    }

    private SharedPreferences prefs(String file) {
        return mContext.getSharedPreferences(file, Context.MODE_PRIVATE);
    }

    private List<Object> data() {
        ExpenseDao dao = mDatabase.expenseDao();
        return Arrays.asList(dao.allTypes(), dao.allCategories(), dao.allGroupsAndTrash(),
            dao.allExpensesAndTrash(), mDatabase.photoDao().all(),
            mDatabase.recurringDao().allRules(), mDatabase.recurringDao().allOccurrences(),
            mDatabase.currencyDao().rates());
    }

    /** All files, without the copy of the currency, which belongs to the data. */
    private Map<String, Object> settings() {
        Map<String, Object> all = new TreeMap<>();
        for (String file : SettingsBackup.LEFT_OUT.keySet()) {
            if (file.equals("trash")) continue;
            prefs(file).getAll().forEach((key, value) -> all.put(file + "/" + key, value));
        }
        all.remove("settings/currency");
        return all;
    }

    /** Encrypted, but with a key that is quick to derive. */
    private void write(String json) throws IOException {
        try (OutputStream out = Files.newOutputStream(mFile.toPath());
             BackupCrypto.Writer encrypted = BackupCrypto.encrypt(
                 out, PASSWORD, 1_000, 64 * 1024, new byte[16], new byte[7])) {
            ZipOutputStream zip = new ZipOutputStream(encrypted);
            zip.putNextEntry(new ZipEntry(BackupContent.DATA_FILE));
            zip.write(json.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.finish();
            encrypted.finish();
        }
    }

    private void writeSettings(String json) throws IOException {
        write("{\"format\":1,\"settings\":" + json + "," + DATA + "}");
    }

    private BackupResult restore() {
        return Await.result(c -> mRepository.restoreBackup(Uri.fromFile(mFile), PASSWORD, c));
    }

    private BackupResult restored() {
        BackupResult result = restore();
        if (result.error != null) throw new AssertionError(result.error);
        return result;
    }

    private List<Object> dataWithoutSettings() throws IOException {
        newPhone();
        write("{\"format\":1," + DATA + "}");
        assertFalse(restored().settingsTakenOver);
        assertTrue(settings().isEmpty());
        return data();
    }

    // Hostile files

    private static final String[] NAMES = {"mode", "colour_theme", "compare_view", "home_total",
        "insights_sections", "insights_choices", "compare", "backup_frequency", "backup_keep",
        "home_total_from", "compare_rule", "compare_groups", "insights_span", "insights_from",
        "insights_until", "insights_categories", "insights_combined", "insights_shares",
        "insights_week_span", "insights_week_from", "insights_week_until", "insights_grid_span",
        "insights_grid_from", "insights_grid_until", "insights_without_recurring", "settings",
        "enabled", "encrypted", "folder", "password", "files", "keep", "frequency", "currency",
        "open_2026", "pin.record", "answer.record", "clock", "new"};
    private static final String[] VALUES = {"null", "true", "false", "0", "1", "100", "101", "-1",
        "2.5", "1e400", "9223372036854775808", "\"\"", "\",\"", "\"dark\"", "\"nord\"", "\"types\"",
        "\"wallpaper\"", "\"since\"", "\"all\"", "\"dates\"", "\"2026-01-31\"", "\"2026-02-30\"",
        "\"+999999999-12-31\"", "\"-0001-01-01\"", "\"months,types,months,x\"", "\"weekly\"",
        "\"latest_3_months\"", "\"" + ID + "1," + ID + "2\"", "\"" + ID + "3\"", "\"\\u0000\\ud83d\"",
        "\"1-1-1-1-1\"", "[]", "{}", "[[{\"a\":null}]]"};

    /** Parts of {@link #ALL}, and others that are right. */
    private static final String[] GOOD = {"\"mode\":\"light\"", "\"colour_theme\":\"dracula\"",
        "\"compare_view\":\"days\"", "\"home_total\":{\"home_total\":\"all\",\"new\":[1]}",
        "\"insights_sections\":\"\"", "\"insights_sections\":\"fixed,x,months\"",
        "\"insights_choices\":{\"insights_span\":\"dates\",\"insights_categories\":\"" + ID + "3,"
            + ID + "9\"}", "\"compare\":{\"compare_groups\":\"" + ID + "2," + ID + "1\"}",
        "\"compare\":{\"compare_rule\":\"month_and_year_ago\",\"compare_groups\":5}",
        "\"backup_frequency\":\"daily\"", "\"backup_keep\":100"};

    private static String randomObject(Random random, int depth) {
        StringBuilder json = new StringBuilder("{");
        int count = random.nextInt(9);
        for (int i = 0; i < count; i++) {
            if (depth == 1 && random.nextInt(4) == 0) {
                json.append(i == 0 ? "" : ",").append(GOOD[random.nextInt(GOOD.length)]);
                continue;
            }
            json.append(i == 0 ? "\"" : ",\"").append(NAMES[random.nextInt(NAMES.length)])
                .append("\":").append(depth < 4 && random.nextInt(3) == 0
                    ? randomObject(random, depth + 1) : VALUES[random.nextInt(VALUES.length)]);
        }
        return json.append('}').toString();
    }

    /** What the app reads at its start and on its screens. Throws if a value has a wrong type. */
    private void readEverything() {
        assertNotNull(ThemePrefs.mode(mContext));
        assertNotNull(ThemePrefs.colourTheme(mContext));
        assertNotNull(HomeTotal.get(mContext).filter(LocalDate.of(2026, 3, 15)));
        assertNotNull(InsightsLayout.load(mContext));
        assertNotNull(InsightsChoice.load(mContext).days(LocalDate.of(2026, 3, 15)));
        assertNotNull(CompareChoice.view(mContext));
        CompareChoice.rule(mContext);
        CompareChoice.groups(mContext);
        AutoBackup.State state = Await.value(new AutoBackup(
            mContext, mRepository, new PasswordBox.Keystore(), () -> NOW).getState());
        assertFalse(state.enabled);
        assertTrue(state.encrypted);
        assertNull(state.folder);
        assertTrue(state.keep >= 1 && state.keep <= AutoBackup.MAX_KEEP);
    }

    @Test
    public void anySettings_leaveTheDataAsWithoutThem_andTwiceChangesNothing() throws IOException {
        List<Object> expected = dataWithoutSettings();
        Random random = new Random(11);
        int taken = 0;
        for (int i = 0; i < 300; i++) {
            String json = randomObject(random, 1);
            newPhone();
            writeSettings(json);
            BackupResult result = restored();
            assertEquals(json, 2, result.expenses);
            assertEquals(json, expected, data());
            Map<String, Object> settings = settings();
            assertEquals(json, result.settingsTakenOver, !settings.isEmpty());
            for (String key : settings.keySet()) {
                assertTrue(json + " stores " + key, key.startsWith("settings/")
                    ? !key.startsWith("settings/open_")
                    : key.equals("auto_backup/keep") || key.equals("auto_backup/frequency"));
            }
            readEverything();
            if (result.settingsTakenOver) taken++;

            BackupResult again = restored();
            assertFalse(json, again.settingsTakenOver);
            assertEquals(json, 0, again.expenses);
            assertEquals(json, expected, data());
            assertEquals(json, settings, settings());
        }
        assertTrue("some were good: " + taken, taken > 100);
    }

    private void assertHarmless(String what, String settings) throws IOException {
        List<Object> expected = dataWithoutSettings();
        newPhone();
        writeSettings(settings);
        BackupResult result = restore();
        assertNull(what + ": " + result.error, result.error);
        assertEquals(what, expected, data());
        assertEquals(what, Map.of("settings/mode", "dark"), settings());
    }

    @Test
    public void hugeSettings_areHarmless() throws IOException {
        assertHarmless("deep lists", "{\"mode\":\"dark\",\"x\":" + "[".repeat(200_000)
            + "]".repeat(200_000) + "}");
        assertHarmless("deep objects", "{\"mode\":\"dark\",\"compare\":" + "{\"a\":".repeat(100_000)
            + "1" + "}".repeat(100_000) + "}");
        assertHarmless("long text", "{\"mode\":\"dark\",\"insights_sections\":\""
            + "types,".repeat(500_000) + "\"}");
        assertHarmless("long name", "{\"mode\":\"dark\",\"" + "x".repeat(3_000_000) + "\":1}");
        StringBuilder many = new StringBuilder("{\"mode\":\"dark\"");
        for (int i = 0; i < 100_000; i++) many.append(",\"n").append(i).append("\":{\"a\":1}");
        assertHarmless("many", many.append('}').toString());
    }

    private static String keepWithDigits(int digits) {
        return "{\"mode\":\"dark\",\"backup_keep\":" + "9".repeat(digits) + "}";
    }

    @Test
    public void numberWithManyDigits_isHarmless() throws IOException {
        for (int digits : new int[] {20, 1_000}) {
            assertHarmless(digits + " digits", keepWithDigits(digits));
        }
    }

    /**
     * Accepted: Android's JsonReader cannot read a number of more than 1,024 digits, not even to skip
     * it, so the whole backup counts as damaged. In 10.0 any name that it did not know had the same
     * problem. The app never writes such a number, and nobody can change an encrypted file without its
     * password. What counts is that the restore fails as a whole, and leaves the phone as it was.
     */
    @Test
    public void numberWithTooManyDigits_changesNothingOnThePhone() throws IOException {
        for (int digits : new int[] {1_100, 5_000}) {
            newPhone();
            write("{\"format\":1," + DATA + "}");
            restored();
            ThemePrefs.setColourTheme(mContext, ColourTheme.NORD);
            List<Object> data = data();
            Map<String, Object> settings = settings();
            // With an expense that the phone does not have.
            write(("{\"format\":1,\"settings\":" + keepWithDigits(digits) + "," + DATA + "}")
                .replace(ID + "5", ID + "6"));
            BackupResult result = restore();
            assertEquals(R.string.restore_damaged,
                BackupResult.describeRestoreFailure(result.error));
            assertFalse(result.settingsTakenOver);
            assertEquals(data, data());
            assertEquals(settings, settings());
        }
    }

    // As 10.0 and older read it: for them "settings" is a name that they do not know

    @Test
    public void versionsThatDoNotKnowSettings_getAllTheData() throws IOException {
        List<Object> expected = dataWithoutSettings();
        newPhone();
        ThemePrefs.setColourTheme(mContext, ColourTheme.DRACULA);
        InsightsChoice choice = new InsightsChoice();
        choice.shares = true;
        choice.save(mContext);
        restored();
        assertNull(Await.<BackupResult>result(
            c -> mRepository.createBackup(Uri.fromFile(mFile), PASSWORD, c)).error);
        String json = decrypted();
        assertTrue(json, json.startsWith("{\"format\":1,"));
        assertTrue(json, json.contains(",\"settings\":{"));
        newPhone();
        write(json.replace(",\"settings\":{", ",\"unknown to 10.0\":{"));
        assertFalse(restored().settingsTakenOver);
        assertEquals(expected, data());
        assertTrue(settings().isEmpty());
    }

    private String decrypted() throws IOException {
        try (BackupCrypto.Verified backup =
                 BackupCrypto.open(() -> Files.newInputStream(mFile.toPath()), PASSWORD);
             ZipInputStream zip = new ZipInputStream(backup.content())) {
            zip.getNextEntry();
            return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    // Interrupted

    /** The app is closed after the data was saved and before the settings were. */
    @Test
    public void closedBeforeTheSettings_theNextImportBringsThem() throws Exception {
        List<Object> expected = dataWithoutSettings();
        newPhone();
        writeSettings("{\"mode\":\"dark\",\"backup_keep\":7,\"insights_choices\":"
            + "{\"insights_span\":\"this_year\",\"insights_categories\":\"" + ID + "3\"},"
            + "\"compare\":{\"compare_groups\":\"" + ID + "2," + ID + "1\"}}");
        BackupResult lost = mRepository.backupJob().restore(
            new UriFile(mContext, Uri.fromFile(mFile)), PASSWORD, NOW);
        assertEquals(2, lost.expenses);
        assertTrue(settings().isEmpty());
        // Or in between the two steps.
        assertTrue(lost.settings.takeOverAutoBackup());
        assertEquals(Map.of("auto_backup/keep", 7), settings());

        BackupResult again = restored();
        assertEquals(2, again.alreadyPresent);
        assertTrue(again.settingsTakenOver);
        assertEquals(expected, data());
        assertEquals(ThemePrefs.Mode.DARK, ThemePrefs.mode(mContext));
        assertEquals(Collections.singletonList(UUID.fromString(ID + "3")),
            InsightsChoice.load(mContext).categories);
        assertEquals(Arrays.asList(UUID.fromString(ID + "2"), UUID.fromString(ID + "1")),
            CompareChoice.groups(mContext));
    }

    @Test
    public void fullStorage_changesNothing_andLaterEverythingComes() throws IOException {
        List<Object> expected = dataWithoutSettings();
        newPhone();
        List<Object> before = data();
        StringBuilder more = new StringBuilder();
        for (int i = 100; i < 900; i++) {
            more.append(",{\"id\":\"00000000-0000-4000-8000-000000000").append(i)
                .append("\",\"group\":\"").append(ID).append("1\",\"title\":\"")
                .append("x".repeat(500)).append("\",\"date\":\"2026-03-01 08:00:00\",\"amount\":1}");
        }
        write("{\"format\":1,\"settings\":{\"mode\":\"dark\",\"backup_keep\":7},"
            + DATA.substring(0, DATA.length() - 1) + more + "]}");
        pragma("PRAGMA max_page_count = 60");
        BackupResult full = restore();
        assertNotNull(full.error);
        assertTrue(full.error.toString(), ExpenseRepository.isStorageFull(full.error));
        assertFalse(full.settingsTakenOver);
        assertEquals(before, data());
        assertTrue(settings().isEmpty());

        pragma("PRAGMA max_page_count = 100000");
        BackupResult result = restored();
        assertEquals(802, result.expenses);
        assertTrue(result.settingsTakenOver);
        assertEquals(expected.get(1), data().get(1));
        assertEquals(Map.of("settings/mode", "dark", "auto_backup/keep", 7), settings());
    }

    private void pragma(String sql) {
        mDatabase.getOpenHelper().getWritableDatabase().query(sql).moveToFirst();
    }

    @Test
    public void fileThatEndsAnywhere_changesNothing() throws IOException {
        writeSettings("{\"mode\":\"dark\",\"backup_keep\":7}");
        byte[] good = Files.readAllBytes(mFile.toPath());
        List<Object> before = data();
        for (int length = 0; length < good.length; length += 23) {
            Files.write(mFile.toPath(), Arrays.copyOf(good, length));
            assertNotNull(restore().error);
            assertEquals(before, data());
            assertTrue(settings().isEmpty());
        }
        for (int i = 60; i < good.length; i += 37) {
            byte[] changed = good.clone();
            changed[i] ^= 1;
            Files.write(mFile.toPath(), changed);
            assertNotNull(restore().error);
            assertEquals(before, data());
            assertTrue(settings().isEmpty());
        }
    }

    // What the phone has

    private static final String ALL = "{\"mode\":\"dark\",\"colour_theme\":\"nord\","
        + "\"compare_view\":\"types\",\"home_total\":{\"home_total\":\"since\","
        + "\"home_total_from\":\"2026-02-01\"},\"insights_sections\":\"types,months\","
        + "\"insights_choices\":{\"insights_span\":\"dates\",\"insights_from\":\"2025-01-01\","
        + "\"insights_until\":\"2025-06-30\",\"insights_shares\":true},"
        + "\"compare\":{\"compare_rule\":\"latest_6_months\"},"
        + "\"backup_frequency\":\"monthly\",\"backup_keep\":9}";

    /** Every key that a restore can bring, set to every type. Nothing of it is touched. */
    @Test
    public void damagedSettingsOnThePhone_stopNeitherBackupNorRestore() throws IOException {
        List<Object> expected = dataWithoutSettings();
        String[] keys = {"mode", "colour_theme", "compare_view", "home_total", "insights_sections",
            "insights_span", "compare_rule", "compare_groups"};
        for (String key : keys) {
            for (Object value : new Object[] {"nonsense", "", 5, 5L, 1.5f, true,
                Collections.singleton("x")}) {
                newPhone();
                put(ThemePrefs.FILE, key, value);
                writeSettings(ALL);
                String what = key + " = " + value;
                assertTrue(what, restored().settingsTakenOver);
                assertEquals(what, expected, data());
                assertEquals(what, value, prefs(ThemePrefs.FILE).getAll().get(key));
                assertEquals(what, 9, prefs(AutoBackup.PREFS_NAME).getInt("keep", 0));
                assertFalse(what, restored().settingsTakenOver);
                // What a backup of this phone then has can be read.
                StringWriter own = new StringWriter();
                SettingsBackup.write(new JsonWriter(own), SettingsBackup.collect(mContext));
                writeSettings(own.toString());
                newPhone();
                assertEquals(what, 2, restored().expenses);
                assertEquals(what, expected, data());
                readEverything();
            }
        }
    }

    private void put(String file, String key, Object value) {
        SharedPreferences.Editor editor = prefs(file).edit();
        if (value instanceof String) editor.putString(key, (String) value);
        else if (value instanceof Integer) editor.putInt(key, (Integer) value);
        else if (value instanceof Long) editor.putLong(key, (Long) value);
        else if (value instanceof Float) editor.putFloat(key, (Float) value);
        else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
        else editor.putStringSet(key, Collections.singleton("x"));
        editor.commit();
    }

    @Test
    public void eachSettingOnThePhone_staysAlone_andAllOthersCome() throws IOException {
        newPhone();
        writeSettings(ALL);
        restored();
        Map<String, Object> all = settings();
        Map<String, String> mine = new TreeMap<>(Map.of("mode", "light", "colour_theme", "gruvbox",
            "compare_view", "categories", "home_total", "off", "insights_sections", "",
            "insights_span", "6_months", "compare_groups", ID + "1," + ID + "2"));
        for (Map.Entry<String, String> one : mine.entrySet()) {
            newPhone();
            put(ThemePrefs.FILE, one.getKey(), one.getValue());
            assertTrue(restored().settingsTakenOver);
            Map<String, Object> expected = new TreeMap<>(all);
            // Those that belong together stay away together.
            String together = one.getKey().equals("insights_span") ? "settings/insights_(?!sections).*"
                : one.getKey().equals("home_total") ? "settings/home_total.*"
                : one.getKey().equals("compare_groups") ? "settings/compare_(?!view).*"
                : "settings/" + one.getKey();
            expected.keySet().removeIf(key -> key.matches(together));
            expected.put("settings/" + one.getKey(), one.getValue());
            assertEquals(one.getKey(), expected, settings());
        }
    }

    // Secrets

    /** With the real lock, a real folder and a real password. */
    @Test
    public void secrets_areInNoFile_andInNoLog() throws IOException {
        restoredSomeData();
        LockTests.startProcess(new FakeSecurityClock());
        LockTests.turnOn();
        assertTrue(AppLock.isEnabled());
        prefs(AutoBackup.PREFS_NAME).edit().putBoolean("enabled", true)
            .putString("folder", "content://invented/tree/hidden").putString("folder_name", "Hidden")
            .putString("password", "sealed-box").putString("files", "[{\"id\":\"hidden-file\"}]")
            .putBoolean("encrypted", true).putString("frequency", "daily").putInt("keep", 5).commit();
        ShadowLog.clear();
        assertNull(Await.<BackupResult>result(
            c -> mRepository.createBackup(Uri.fromFile(mFile), PASSWORD, c)).error);
        List<String> texts = new ArrayList<>(Arrays.asList(decrypted(),
            new String(csv(), StandardCharsets.UTF_8)));
        BackupResult wrong = Await.result(c -> mRepository.restoreBackup(
            Uri.fromFile(mFile), "another secret".toCharArray(), c));
        texts.add(String.valueOf(wrong.error));
        write("{\"format\":1,\"settings\":{\"mode\":\"dark\",\"folder\":\"content://invented\"},");
        texts.add(String.valueOf(restore().error));
        for (ShadowLog.LogItem item : ShadowLog.getLogs()) {
            if (!item.tag.startsWith("androidx")) texts.add(item.tag + item.msg + item.throwable);
        }
        List<String> secrets = new ArrayList<>(Arrays.asList(LockTests.PIN, LockTests.ANSWER, "Pet?",
            "invented/tree", "content:", "Hidden", "sealed-box", "hidden-file", "pin.", "answer",
            "another secret", new String(PASSWORD), "\"enabled\"", "\"encrypted\"", "\"lock"));
        prefs(PinManager.PREFS_NAME).getAll().values().forEach(value -> {
            if (value instanceof String) secrets.add((String) value);
        });
        assertTrue("the lock has stored something", secrets.size() > 15);
        for (String text : texts) {
            for (String secret : secrets) assertFalse(secret + " in " + text, text.contains(secret));
        }
    }

    private void restoredSomeData() throws IOException {
        write("{\"format\":1," + DATA + "}");
        restored();
    }

    private byte[] csv() throws IOException {
        try {
            return mRepository.csv();
        } catch (Exception e) {
            throw new IOException(e);
        }
    }
}
