package androidsamples.java.ManageExpenses.data.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.JsonReader;
import android.util.JsonWriter;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import androidsamples.java.ManageExpenses.lock.PinManager;
import androidsamples.java.ManageExpenses.logic.insights.CompareChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.ui.groups.HomeTotal;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Each setting in a backup: what is written, what is refused, and what the phone already has. */
@RunWith(AndroidJUnit4.class)
public class SettingsBackupTest {
    private static final int ANDROID_11 = 30;
    private static final int ANDROID_14 = 34;
    private static final UUID A = new UUID(1, 1);
    private static final UUID B = new UUID(1, 2);
    private static final UUID C = new UUID(1, 3);
    private static final UUID A_HERE = new UUID(2, 1);
    private static final UUID B_HERE = new UUID(2, 2);
    /** C is not in the backup, for example because it was deleted. */
    private static final Map<UUID, UUID> IDS = Map.of(A, A_HERE, B, B_HERE);

    private final Context mContext = ApplicationProvider.getApplicationContext();

    private SharedPreferences settings() {
        return mContext.getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE);
    }

    private SharedPreferences autoBackup() {
        return mContext.getSharedPreferences(AutoBackup.PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** All settings, by key. The automatic backup has different ones. */
    private Map<String, Object> stored() {
        Map<String, Object> all = new TreeMap<>(settings().getAll());
        all.putAll(autoBackup().getAll());
        return all;
    }

    private void newPhone() {
        settings().edit().clear().commit();
        autoBackup().edit().clear().commit();
    }

    /** What a backup of this phone has. */
    private String collect() throws IOException {
        StringWriter json = new StringWriter();
        SettingsBackup.write(new JsonWriter(json), SettingsBackup.collect(mContext));
        return json.toString();
    }

    private static Map<String, Object> read(String json) throws IOException {
        JsonReader reader = new JsonReader(new StringReader("[" + json + ",7]"));
        reader.beginArray();
        Map<String, Object> settings = SettingsBackup.read(reader);
        assertEquals("everything was read", 7, reader.nextInt());
        reader.endArray();
        return settings;
    }

    /** As a restore does it, on a phone with this version of Android. */
    private boolean restore(String json, int sdk) throws IOException {
        SettingsBackup backup = SettingsBackup.prepare(read(json), IDS, IDS, sdk);
        boolean autoBackup = backup.takeOverAutoBackup();
        return backup.takeOver(mContext) || autoBackup;
    }

    private boolean restore(String json) throws IOException {
        return restore(json, ANDROID_14);
    }

    // Writing

    @Test
    public void whatWasNeverSet_isNotWritten() throws IOException {
        newPhone();
        assertTrue(SettingsBackup.collect(mContext).isEmpty());
        CompareChoice.setView(mContext, CompareChoice.View.TOTALS); // the default, but chosen
        assertEquals("{\"compare_view\":\"totals\"}", collect());
    }

    /**
     * Without telling AppCompat, which would create activities again that tests of other classes have
     * left open, on a main thread that no longer exists.
     */
    private void storeMode(ThemePrefs.Mode mode) {
        mContext.getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE).edit()
            .putString(ThemePrefs.KEY_MODE, mode.key).commit();
    }

    @Test
    public void allSettings_haveTheirNamesInTheFile_andComeBack() throws IOException {
        newPhone();
        storeMode(ThemePrefs.Mode.DARK);
        ThemePrefs.setColourTheme(mContext, ColourTheme.DRACULA);
        CompareChoice.setView(mContext, CompareChoice.View.TYPES);
        HomeTotal.since(LocalDate.of(2026, 2, 1)).save(mContext);
        InsightsLayout.parse("types,estimate,months").save(mContext);
        InsightsChoice choice = new InsightsChoice();
        choice.span = InsightsChoice.Span.DATES;
        choice.dates = new InsightsChoice.Days(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 6, 30));
        choice.shares = true;
        choice.gridWithoutRecurring = false;
        choice.save(mContext);
        CompareChoice.setRule(mContext, CompareChoice.Rule.YEAR_AGO);
        autoBackup().edit().putString("frequency", "monthly").putInt("keep", 10).commit();
        Map<String, Object> before = stored();
        String json = collect();
        assertEquals("{\"mode\":\"dark\",\"colour_theme\":\"dracula\",\"compare_view\":\"types\","
            + "\"home_total\":{\"home_total\":\"since\",\"home_total_from\":\"2026-02-01\"},"
            + "\"insights_sections\":\"types,estimate,months\","
            + "\"insights_choices\":{\"insights_span\":\"dates\",\"insights_from\":\"2025-01-01\","
            + "\"insights_until\":\"2025-06-30\",\"insights_categories\":\"\","
            + "\"insights_combined\":false,\"insights_shares\":true,"
            + "\"insights_week_span\":\"3_months\",\"insights_without_recurring\":false,"
            + "\"insights_biggest_without_recurring\":true,\"insights_grid_span\":\"3_months\","
            + "\"insights_grid_without_recurring\":false,"
            + "\"insights_no_spend_without_recurring\":true},"
            + "\"compare\":{\"compare_rule\":\"month_and_year_ago\"},"
            + "\"backup_frequency\":\"monthly\",\"backup_keep\":10}", json);
        newPhone();
        assertTrue(restore(json));
        assertEquals(before, stored());
        assertFalse("again: nothing is left to do", restore(json));
        assertEquals(before, stored());
    }

    /** The app remembers the groups that were picked before a rule, but only the rule counts. */
    @Test
    public void compared_isEitherARuleOrGroups() throws IOException {
        newPhone();
        CompareChoice.setGroups(mContext, List.of(A, B));
        assertEquals("{\"compare\":{\"compare_groups\":\"" + A + "," + B + "\"}}", collect());
        CompareChoice.setRule(mContext, CompareChoice.Rule.LATEST_6);
        assertEquals("{\"compare\":{\"compare_rule\":\"latest_6_months\"}}", collect());
    }

    @Test
    public void damagedSettings_doNotStopABackup() throws IOException {
        newPhone();
        settings().edit().putInt("mode", 5).putString("colour_theme", "nord")
            .putBoolean("home_total", true).putString("home_total_from", "someday")
            .putLong("compare_rule", 1).putFloat("compare_groups", 1).putInt("compare_view", 1)
            .putBoolean("insights_sections", true).commit();
        autoBackup().edit().putInt("frequency", 1).putString("keep", "many").commit();
        assertEquals("{\"colour_theme\":\"nord\"}", collect());
        settings().edit().putInt("insights_span", 1).putString("insights_combined", "yes").commit();
        assertEquals(new InsightsChoice().values(),
            SettingsBackup.collect(mContext).get("insights_choices"));
    }

    // What the phone has

    @Test
    public void whatWasChosenOnThePhone_stays_eachByItself() throws IOException {
        newPhone();
        String backup = "{\"mode\":\"dark\",\"colour_theme\":\"dracula\",\"compare_view\":\"types\","
            + "\"home_total\":{\"home_total\":\"all\"},\"insights_sections\":\"calendar\","
            + "\"compare\":{\"compare_groups\":\"" + A + "," + B + "\"},"
            + "\"backup_frequency\":\"monthly\",\"backup_keep\":10}";
        ThemePrefs.setColourTheme(mContext, ColourTheme.NORD);
        HomeTotal.of(HomeTotal.Kind.THIS_MONTH).save(mContext); // the default, but chosen
        InsightsLayout.DEFAULT.save(mContext); // "Reset"
        CompareChoice.setRule(mContext, CompareChoice.Rule.LATEST_3);
        autoBackup().edit().putInt("keep", 3).commit();
        assertTrue(restore(backup));
        assertEquals(new TreeMap<>(Map.of("mode", "dark", "colour_theme", "nord",
            "compare_view", "types", "home_total", "this_month", "compare_rule", "latest_3_months",
            "insights_sections", InsightsLayout.DEFAULT.write(),
            "frequency", "monthly", "keep", 3)), stored());
        assertFalse(restore(backup));
    }

    @Test
    public void groupsOnThePhone_keepARuleOut() throws IOException {
        newPhone();
        CompareChoice.setGroups(mContext, List.of(A_HERE, B_HERE));
        assertFalse(restore("{\"compare\":{\"compare_rule\":\"latest_6_months\"}}"));
        assertEquals(1, stored().size());
    }

    /** The app stores them all as soon as one changes, so they come and stay together. */
    @Test
    public void choicesOfInsights_areOne() throws IOException {
        newPhone();
        InsightsChoice mine = new InsightsChoice();
        mine.shares = true;
        mine.save(mContext);
        assertFalse(restore("{\"insights_choices\":{\"insights_span\":\"this_year\","
            + "\"insights_from\":\"2025-01-01\",\"insights_until\":\"2025-02-01\"}}"));
        assertEquals(mine.values(), stored());
    }

    // Ids

    @Test
    public void groups_leadToThoseOfThisPhone() throws IOException {
        newPhone();
        assertTrue(restore("{\"compare\":{\"compare_groups\":\"" + B + "," + C + ",x," + A + "\"}}"));
        assertEquals(Arrays.asList(B_HERE, A_HERE), CompareChoice.groups(mContext));
    }

    @Test
    public void fewerThanTwoGroups_areNoChoice() throws IOException {
        newPhone();
        assertFalse(restore("{\"compare\":{\"compare_groups\":\"" + A + "," + C + "\"}}"));
        assertFalse(restore("{\"compare\":{\"compare_groups\":\"" + A + "," + A + "\"}}"));
        // Two groups of the old phone that the restore has joined with the same one.
        SettingsBackup joined = SettingsBackup.prepare(
            read("{\"compare\":{\"compare_groups\":\"" + A + "," + B + "\"}}"),
            Collections.emptyMap(), Map.of(A, A_HERE, B, A_HERE), ANDROID_14);
        assertFalse(joined.takeOver(mContext));
        assertTrue(stored().isEmpty());
    }

    @Test
    public void categories_leadToThoseOfThisPhone_andNotSetStays() throws IOException {
        String choices = "{\"insights_choices\":{\"insights_span\":\"this_year\","
            + "\"insights_categories\":\"%s\"}}";
        newPhone();
        assertTrue(restore(choices.replace("%s",
            B + "," + C + "," + SearchFilter.NOT_SET + ",x," + A + "," + B)));
        assertEquals(Arrays.asList(B_HERE, SearchFilter.NOT_SET, A_HERE),
            InsightsChoice.load(mContext).categories);
        assertEquals(InsightsChoice.Span.THIS_YEAR, InsightsChoice.load(mContext).span);

        newPhone();
        assertTrue(restore(choices.replace("%s", C.toString())));
        assertTrue("the largest one is shown", InsightsChoice.load(mContext).categories.isEmpty());
    }

    // Values that cannot be used

    private void assertIgnored(String name, String value) throws IOException {
        for (String json : new String[] {
            "{\"" + name + "\":" + value + ",\"colour_theme\":\"nord\"}",
            "{\"colour_theme\":\"nord\",\"" + name + "\":" + value + "}"}) {
            newPhone();
            assertTrue(json, restore(json));
            assertEquals(json, Map.of("colour_theme", "nord"), stored());
        }
    }

    @Test
    public void invalidValues_loseOnlyThemselves() throws IOException {
        for (String name : new String[] {"mode", "compare_view", "backup_frequency", "mood"}) {
            for (String value : new String[] {"\"sepia\"", "\"\"", "\"DARK\""}) {
                assertIgnored(name, value);
            }
        }
        for (String keep : new String[] {"0", "101", "-5", "5.5", "\"5\"", "1e2", "99999999999",
            "123456789012345678901234567890", "1e999999999", "true"}) {
            assertIgnored("backup_keep", keep);
        }
        for (String total : new String[] {"\"all\"", "{}", "{\"home_total\":\"never\"}",
            "{\"home_total\":\"since\"}", "{\"home_total_from\":\"2026-01-01\"}",
            "{\"home_total\":\"since\",\"home_total_from\":\"someday\"}",
            "{\"home_total\":\"since\",\"home_total_from\":\"2026-02-30\"}",
            "{\"home_total\":\"since\",\"home_total_from\":20260101}",
            "{\"home_total\":\"since\",\"home_total_from\":\"1899-12-31\"}",
            "{\"home_total\":\"since\",\"home_total_from\":\"2101-01-01\"}",
            "{\"home_total\":\"since\",\"home_total_from\":\"+999999999-12-31\"}"}) {
            assertIgnored("home_total", total);
        }
        for (String compare : new String[] {"\"latest_3_months\"", "{}",
            "{\"compare_rule\":\"latest_9_months\"}", "{\"compare_rule\":1}",
            "{\"compare_groups\":\"\"}", "{\"compare_groups\":\"a,b\"}",
            "{\"compare_groups\":[\"" + A + "\",\"" + B + "\"]}"}) {
            assertIgnored("compare", compare);
        }
        newPhone();
        assertTrue(restore("{\"colour_theme\":\"sepia\",\"mode\":\"dark\"}"));
        assertEquals(Map.of("mode", "dark"), stored());
    }

    @Test
    public void invalidChoicesOfInsights_areIgnoredAsAWhole() throws IOException {
        for (String part : new String[] {"\"insights_shares\":\"true\"", "\"insights_shares\":1",
            "\"insights_shares\":null", "\"insights_span\":6", "\"insights_span\":[\"dates\"]",
            "\"insights_categories\":[\"" + A + "\"]", "\"insights_grid_span\":false",
            "\"insights_no_spend_without_recurring\":{}",
            "\"insights_from\":\"2025-01-01\"", "\"insights_until\":\"2025-01-01\"",
            "\"insights_from\":\"2025-02-01\",\"insights_until\":\"2025-01-31\"",
            "\"insights_week_from\":\"2025-02-30\",\"insights_week_until\":\"2025-03-31\"",
            "\"insights_week_from\":20250101,\"insights_week_until\":\"2025-03-31\"",
            "\"insights_grid_from\":\"1899-12-31\",\"insights_grid_until\":\"2025-03-31\"",
            "\"insights_grid_from\":\"2025-01-01\",\"insights_grid_until\":\"2101-01-01\""}) {
            assertIgnored("insights_choices", "{\"insights_combined\":true," + part + "}");
        }
        for (String choices : new String[] {"{}", "{\"mode\":\"dark\"}", "\"6_months\"",
            "{\"insights_new\":true}"}) {
            assertIgnored("insights_choices", choices);
        }
    }

    /** Only the time itself is as at first. The rest is still what the user has chosen. */
    @Test
    public void unknownTimeOfInsights_isTheDefault() throws IOException {
        newPhone();
        assertTrue(restore("{\"insights_choices\":{\"insights_span\":\"9_weeks\","
            + "\"insights_week_span\":\"ever\",\"insights_shares\":true,\"insights_new\":[1]}}"));
        InsightsChoice expected = new InsightsChoice();
        expected.shares = true;
        assertEquals(expected.values(), stored());
    }

    @Test
    public void sections_thatAreUnknown_areDropped() throws IOException {
        newPhone();
        assertTrue(restore("{\"insights_sections\":\"piggy_bank,types,,months,types\"}"));
        assertEquals(Map.of("insights_sections", "types,months"), stored());
        newPhone();
        assertTrue("all are hidden", restore("{\"insights_sections\":\"\"}"));
        assertEquals(Map.of("insights_sections", ""), stored());
        // The standard layout would then be a choice that nobody has made.
        for (String sections : new String[] {"\"piggy_bank\"", "\",\"", "\" \"", "[\"types\"]", "5"}) {
            assertIgnored("insights_sections", sections);
        }
    }

    @Test
    public void limitsOfTheValues_areAllowed() throws IOException {
        for (int keep : new int[] {1, 100}) {
            newPhone();
            assertTrue(restore("{\"backup_keep\":" + keep + "}"));
            assertEquals(Map.of("keep", keep), stored());
        }
        for (String day : new String[] {"1900-01-01", "2100-12-31"}) {
            newPhone();
            assertTrue(restore(
                "{\"home_total\":{\"home_total\":\"since\",\"home_total_from\":\"" + day + "\"}}"));
            assertEquals(day, String.valueOf(HomeTotal.get(mContext).sinceDate()));
        }
    }

    /** Then the phone stays with Navy, and the user has not chosen anything. */
    @Test
    public void wallpaperTheme_needsAndroid12() throws IOException {
        newPhone();
        assertFalse(restore("{\"colour_theme\":\"wallpaper\"}", ANDROID_11));
        assertTrue(stored().isEmpty());
        assertTrue(restore("{\"colour_theme\":\"wallpaper\"}", ANDROID_14));
        assertEquals(Map.of("colour_theme", "wallpaper"), stored());
    }

    /** Whoever knows the password can put them into the file. */
    @Test
    public void whatIsLeftOut_isNotReadEither() throws IOException {
        StringBuilder json = new StringBuilder("{\"colour_theme\":\"nord\"");
        for (Map.Entry<String, List<String>> file : SettingsBackup.LEFT_OUT.entrySet()) {
            for (String key : file.getValue()) json.append(",\"").append(key).append("\":\"true\"");
            json.append(",\"").append(file.getKey())
                .append("\":{\"pin.record\":\"x\",\"enabled\":true}");
        }
        json.append(",\"frequency\":\"daily\",\"keep\":1,\"pin.record\":\"v1\",\"open_2026\":true}");
        newPhone();
        assertTrue(restore(json.toString()));
        assertEquals(Map.of("colour_theme", "nord"), stored());
        assertTrue(mContext.getSharedPreferences(PinManager.PREFS_NAME, Context.MODE_PRIVATE)
            .getAll().isEmpty());
    }

    /** An exception while reading would make the whole backup "damaged". */
    @Test
    public void everyKindOfValue_inEveryPlace() throws IOException {
        String[] values = {"null", "true", "5", "-0.5e3", "\"x\"", "[]", "[1,{\"a\":[]}]", "{}",
            "{\"a\":{\"b\":{\"c\":{\"d\":[1]}}}}", "{\"\":null}", "[".repeat(500) + "]".repeat(500),
            "\"" + "x".repeat(CsvBackup.MAX_TEXT + 1) + "\""};
        String[] places = {"%s", "{\"mode\":%s}", "{\"colour_theme\":%s}", "{\"compare_view\":%s}",
            "{\"home_total\":%s}", "{\"home_total\":{\"home_total\":%s}}",
            "{\"home_total\":{\"home_total\":\"since\",\"home_total_from\":%s}}", "{\"compare\":%s}",
            "{\"compare\":{\"compare_rule\":%s}}", "{\"compare\":{\"compare_groups\":%s}}",
            "{\"backup_frequency\":%s}", "{\"insights_sections\":%s}", "{\"insights_choices\":%s}",
            "{\"insights_choices\":{\"insights_from\":%s,\"insights_span\":\"this_year\"}}",
            "{\"new\":%s}"};
        newPhone();
        for (String place : places) {
            for (String value : values) {
                assertFalse(place, restore(place.replace("%s", value)));
                assertTrue(place, stored().isEmpty());
            }
        }
    }

    @Test
    public void nameThatIsThereTwice_countsOnce() throws IOException {
        newPhone();
        assertTrue(restore("{\"mode\":\"dark\",\"mode\":\"light\"}"));
        assertEquals(Map.of("mode", "light"), stored());
    }
}
