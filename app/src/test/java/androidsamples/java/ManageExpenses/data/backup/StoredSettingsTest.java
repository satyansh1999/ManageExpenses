package androidsamples.java.ManageExpenses.data.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import androidsamples.java.ManageExpenses.data.repository.MergedTags;
import androidsamples.java.ManageExpenses.lock.PinManager;
import androidsamples.java.ManageExpenses.testing.SourceCode;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * Reads the source code, so that nobody who adds a setting can forget to decide whether it belongs
 * into a backup. If this fails: collect it in {@link SettingsBackup} and add it to {@link #store},
 * or name it in {@link SettingsBackup#LEFT_OUT}; and describe it in docs/DATA_FORMAT.md.
 */
@RunWith(AndroidJUnit4.class)
public class StoredSettingsTest {
    private static final Pattern CONSTANT =
        Pattern.compile("static final String \\w+\\s*=\\s*\"([^\"]*)\"");
    /** A key that is no constant could not be found here. */
    private static final Pattern KEY_WITHOUT_CONSTANT = Pattern.compile(
        "\\.(put(String|StringSet|Int|Long|Float|Boolean)|getSharedPreferences)\\(\\s*\""
            // With a default value, unlike those of a JSONObject.
            + "|\\.get(String|StringSet|Int|Long|Float|Boolean)\\(\\s*\"[^\"]*\"\\s*,");

    private final Context mContext = ApplicationProvider.getApplicationContext();

    private SharedPreferences settings() {
        return mContext.getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE);
    }

    /** A phone on which everything has been set that a backup has. */
    private void store() {
        settings().edit().putString("mode", "dark").putString("colour_theme", "nord")
            .putString("compare_view", "days").putString("home_total", "since")
            .putString("home_total_from", "2026-01-01").putString("compare_rule", "latest_3_months")
            .putString("insights_sections", "months")
            .putString("insights_span", "dates").putString("insights_from", "2026-01-01")
            .putString("insights_until", "2026-01-31").putString("insights_week_from", "2026-01-01")
            .putString("insights_week_until", "2026-01-31")
            .putString("insights_grid_from", "2026-01-01")
            .putString("insights_grid_until", "2026-01-31").commit();
        mContext.getSharedPreferences(AutoBackup.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("frequency", "daily").putInt("keep", 7).commit();
    }

    /** The keys that get into a backup. */
    private Set<String> collected() {
        store();
        Set<String> keys = new TreeSet<>();
        addKeys(SettingsBackup.collect(mContext), keys);
        settings().edit().remove("compare_rule").putString("compare_groups", "").commit();
        addKeys(SettingsBackup.collect(mContext), keys);
        return keys;
    }

    private static void addKeys(Map<?, ?> settings, Set<String> keys) {
        settings.forEach((name, value) -> {
            if (value instanceof Map) addKeys((Map<?, ?>) value, keys);
            // The only ones with another name in the file than on the phone.
            else keys.add(((String) name).replaceFirst("^backup_", ""));
        });
    }

    private static boolean isLeftOut(String key, Set<String> leftOut) {
        // "pin" stands for "pin.record" and "pin.fails".
        return leftOut.contains(key) || leftOut.contains(key.replaceFirst("\\..*", ""));
    }

    @Test
    public void everyStoredKey_isInTheBackup_orLeftOutOnPurpose() throws IOException {
        Set<String> in = collected();
        Set<String> leftOut = new HashSet<>();
        for (List<String> keys : SettingsBackup.LEFT_OUT.values()) leftOut.addAll(keys);
        for (String key : in) assertFalse(key + " is both", isLeftOut(key, leftOut));

        Set<String> found = new TreeSet<>();
        Set<String> classes = new TreeSet<>();
        for (File file : SourceCode.files()) {
            String code = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)
                .replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//.*", "");
            boolean stores = code.contains("SharedPreferences") || code.contains("SecurityStore");
            if (!stores || file.getName().equals("SettingsBackup.java")) continue;
            classes.add(file.getName().replace(".java", ""));
            assertFalse(file.getName() + " has a key that is no constant",
                KEY_WITHOUT_CONSTANT.matcher(code).find());
            Matcher constants = CONSTANT.matcher(code);
            while (constants.find()) {
                String value = constants.group(1);
                if (SettingsBackup.LEFT_OUT.containsKey(value)) continue; // the name of a file
                found.add(value);
                assertTrue(file.getName() + " stores \"" + value + "\", which is neither in the "
                    + "backup nor left out on purpose",
                    in.contains(value) || isLeftOut(value, leftOut));
            }
        }
        assertTrue("finds the classes: " + classes, classes.containsAll(List.of("AppCurrency",
            "AutoBackup", "CompareChoice", "ExpenseRepository", "HomeTotal", "InsightsChoice",
            "InsightsLayout", "MergedTags", "OpenSections", "PinManager", "ThemePrefs")));
        assertTrue("finds the keys: " + found, found.containsAll(in));
    }

    /** There is no sixth file with settings. */
    @Test
    public void theFilesAreKnown() {
        assertEquals(Set.of(ThemePrefs.FILE, AutoBackup.PREFS_NAME, PinManager.PREFS_NAME, "trash",
                MergedTags.PREFS),
            SettingsBackup.LEFT_OUT.keySet());
    }
}
