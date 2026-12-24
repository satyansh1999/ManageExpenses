package androidsamples.java.ManageExpenses.data.backup;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.JsonReader;
import android.util.JsonToken;
import android.util.JsonWriter;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.annotation.WorkerThread;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import androidsamples.java.ManageExpenses.data.repository.MergedTags;
import androidsamples.java.ManageExpenses.logic.insights.CompareChoice;
import androidsamples.java.ManageExpenses.logic.insights.Comparison;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.ui.groups.HomeTotal;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * The settings in an encrypted backup. docs/DATA_FORMAT.md describes them; the names never change.
 *
 * <p>A restore treats them as it treats everything else: what was chosen on this phone stays, and
 * what was not comes from the backup, each setting by itself. An object of this class has those of a
 * backup that can be used here.
 *
 * <p>Settings are never worth more than the data. So nothing in here lets a backup or a restore
 * fail, and one that is damaged loses only itself. Only what {@link #collect} names gets into the
 * file; {@link #LEFT_OUT} has the rest.
 */
public final class SettingsBackup {
    /** In {@link BackupContent#DATA_FILE}. */
    static final String NAME = "settings";

    // The names in the file. Those of single settings are also their keys on the phone.
    private static final String MODE = ThemePrefs.KEY_MODE;
    private static final String COLOUR_THEME = ThemePrefs.KEY_COLOUR_THEME;
    private static final String COMPARE_VIEW = CompareChoice.KEY_VIEW;
    private static final String INSIGHTS_SECTIONS = "insights_sections";
    private static final String INSIGHTS_CHOICES = "insights_choices";
    private static final String HOME_TOTAL = "home_total";
    private static final String COMPARE = "compare";
    private static final String BACKUP_FREQUENCY = "backup_frequency";
    private static final String BACKUP_KEEP = "backup_keep";

    // The keys of InsightsChoice that need more than a look at their type.
    /** Is always there once the user has changed any of the choices. */
    private static final String INSIGHTS_SPAN = "insights_span";
    private static final String INSIGHTS_CATEGORIES = "insights_categories";
    /** First and last days. */
    private static final String[][] INSIGHTS_DATES = {{"insights_from", "insights_until"},
        {"insights_week_from", "insights_week_until"}, {"insights_grid_from", "insights_grid_until"}};

    /**
     * What the app stores outside the database and does not put into a backup, by file. A key can be
     * the beginning of several. {@code StoredSettingsTest} fails if a new one is neither here nor in
     * the backup.
     */
    @VisibleForTesting
    public static final Map<String, List<String>> LEFT_OUT = leftOut();

    private static Map<String, List<String>> leftOut() {
        Map<String, List<String>> out = new HashMap<>();
        // The currency is in the table of currencies, which is in the backup. Which years are open
        // is not a choice, and restored groups must be found where the app puts them.
        out.put(ThemePrefs.FILE, Arrays.asList("currency", "open_", "custom"));
        // Whether it is on, and what works only on this phone: the folder, its permission, the
        // password. A backup must never lead a phone to write plain text, or to delete files.
        out.put(AutoBackup.PREFS_NAME, Arrays.asList("enabled", "folder", "folder_name", "encrypted",
            "password", "last_success", "problem", "problem_at", "files"));
        // The app lock. A backup does not even say whether it was on.
        out.put("security_prefs", Arrays.asList("pin", "answer"));
        // Guards against a wrong clock of this phone.
        out.put("trash", Arrays.asList("clock", "confirmed_clock"));
        // For the open screens of this phone. Its keys are the ids of tags that no longer exist.
        out.put(MergedTags.PREFS, Collections.emptyList());
        return Collections.unmodifiableMap(out);
    }

    // Writing

    /**
     * What the user has chosen on this phone. What was never touched is left out, so that a restore
     * cannot turn a default into a choice; so is what is damaged.
     */
    @NonNull
    static Map<String, Object> collect(@NonNull Context context) {
        Map<String, Object> settings = new LinkedHashMap<>();
        try {
            // One consistent copy. Its values can have any type, unlike those of getString.
            Map<String, ?> stored =
                context.getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE).getAll();
            for (String key : new String[] {MODE, COLOUR_THEME, COMPARE_VIEW}) {
                put(settings, key, text(stored.get(key)));
            }
            HomeTotal total = HomeTotal.parse(
                text(stored.get(HomeTotal.KEY)), text(stored.get(HomeTotal.KEY_FROM)));
            if (total != null) put(settings, HOME_TOTAL, total.values());
            put(settings, INSIGHTS_SECTIONS, sections(text(stored.get(INSIGHTS_SECTIONS))));
            if (stored.containsKey(INSIGHTS_SPAN)) {
                put(settings, INSIGHTS_CHOICES, InsightsChoice.of(stored).values());
            }
            put(settings, COMPARE, compared(stored));

            Map<String, ?> backup =
                context.getSharedPreferences(AutoBackup.PREFS_NAME, Context.MODE_PRIVATE).getAll();
            put(settings, BACKUP_FREQUENCY, text(backup.get(AutoBackup.FREQUENCY)));
            Object keep = backup.get(AutoBackup.KEEP);
            put(settings, BACKUP_KEEP, keep instanceof Integer ? keep : null);
        } catch (RuntimeException e) {
            // Then the backup has only the settings before it, and all of the data.
        }
        return settings;
    }

    /** A rule counts more than groups, which the app then only remembers. */
    @Nullable
    private static Map<String, Object> compared(Map<String, ?> stored) {
        CompareChoice.Rule rule = CompareChoice.Rule.of(text(stored.get(CompareChoice.KEY_RULE)));
        String groups = text(stored.get(CompareChoice.KEY_GROUPS));
        return rule != null ? Collections.singletonMap(CompareChoice.KEY_RULE, rule.key)
            : groups != null ? Collections.singletonMap(CompareChoice.KEY_GROUPS, groups) : null;
    }

    /**
     * As it would be stored, without sections that this version does not know. Null if there is
     * nothing else in it: the standard layout is no choice until the user makes it one.
     */
    @Nullable
    private static String sections(@Nullable String text) {
        if (text == null) return null;
        boolean anyKnown = text.isEmpty(); // all are hidden
        for (String key : text.split(",")) anyKnown |= InsightsSection.of(key) != null;
        return anyKnown ? InsightsLayout.parse(text).write() : null;
    }

    private static void put(Map<String, Object> settings, String name, @Nullable Object value) {
        if (value != null) settings.put(name, value);
    }

    @Nullable
    private static String text(@Nullable Object value) {
        return value instanceof String ? (String) value : null;
    }

    /** @param settings from {@link #collect} */
    static void write(@NonNull JsonWriter json, @NonNull Map<String, ?> settings)
        throws IOException {
        json.beginObject();
        for (Map.Entry<String, ?> setting : settings.entrySet()) {
            json.name(setting.getKey());
            Object value = setting.getValue();
            if (value instanceof Map) {
                @SuppressWarnings("unchecked") Map<String, ?> parts = (Map<String, ?>) value;
                write(json, parts);
            } else if (value instanceof Boolean) {
                json.value((Boolean) value);
            } else if (value instanceof Number) {
                json.value((Number) value);
            } else {
                json.value(value.toString());
            }
        }
        json.endObject();
    }

    // Reading

    /** Stands for a value that no setting has, such as a list. */
    private static final Object OTHER = new Object();
    /** Settings are the first, those with several values the second. */
    private static final int MAX_DEPTH = 2;

    /**
     * Reads whatever is there to its end, and checks nothing: an exception in the middle of the file
     * would make the whole backup "damaged". {@link #prepare} does that later.
     *
     * @return texts, whole numbers as Long, Booleans, and maps of them; empty if it is no object
     */
    @NonNull
    static Map<String, Object> read(@NonNull JsonReader json) throws IOException {
        Object value = readValue(json, 1);
        Map<String, Object> settings = map(value);
        return settings == null ? Collections.emptyMap() : settings;
    }

    private static Object readValue(JsonReader json, int depth) throws IOException {
        JsonToken token = json.peek();
        if (token == JsonToken.BOOLEAN) return json.nextBoolean();
        if (token == JsonToken.STRING) {
            String text = json.nextString();
            return text.length() <= CsvBackup.MAX_TEXT ? text : OTHER;
        }
        if (token == JsonToken.NUMBER) {
            try {
                return Long.valueOf(json.nextString());
            } catch (NumberFormatException e) {
                return OTHER; // it has been read all the same
            }
        }
        if (token != JsonToken.BEGIN_OBJECT || depth > MAX_DEPTH) {
            json.skipValue();
            return OTHER;
        }
        Map<String, Object> values = new HashMap<>();
        json.beginObject();
        while (json.hasNext()) values.put(json.nextName(), readValue(json, depth + 1));
        json.endObject();
        return values;
    }

    @SuppressWarnings("unchecked")
    @Nullable
    private static Map<String, Object> map(@Nullable Object value) {
        return value instanceof Map ? (Map<String, Object>) value : null;
    }

    // Checking

    /** A choice of the user as it is stored on the phone, which can take several keys. */
    private static final class Choice {
        /** If the phone has one of them, the user has already chosen. */
        final List<String> ownKeys;
        final Map<String, Object> values;

        Choice(Map<String, Object> values, String... ownKeys) {
            this.ownKeys = Arrays.asList(ownKeys);
            this.values = values;
        }

        Choice(String key, String value) {
            this(Collections.singletonMap(key, value), key);
        }
    }

    private final List<Choice> mChoices = new ArrayList<>();
    @Nullable private AutoBackup.Frequency mFrequency;
    @Nullable private Integer mKeep;

    private SettingsBackup() {}

    /**
     * Checks the settings of a backup, each by itself, and leads them to what the restore has joined
     * the categories and groups with.
     *
     * @param settings from {@link #read}
     * @param categoryIds from those in the backup to those in the app
     * @param groupIds the same for groups
     * @param sdk of this phone, which may not have every colour theme
     */
    @NonNull
    public static SettingsBackup prepare(@NonNull Map<String, Object> settings,
                                         @NonNull Map<UUID, UUID> categoryIds,
                                         @NonNull Map<UUID, UUID> groupIds, int sdk) {
        SettingsBackup backup = new SettingsBackup();
        backup.add(() -> {
            String mode = text(settings.get(MODE));
            return ThemePrefs.Mode.of(mode).key.equals(mode) ? new Choice(MODE, mode) : null;
        });
        backup.add(() -> {
            String theme = text(settings.get(COLOUR_THEME));
            return ColourTheme.of(theme, sdk).key.equals(theme)
                ? new Choice(COLOUR_THEME, theme) : null;
        });
        backup.add(() -> {
            String view = text(settings.get(COMPARE_VIEW));
            return CompareChoice.View.of(view).key.equals(view)
                ? new Choice(COMPARE_VIEW, view) : null;
        });
        backup.add(() -> homeTotal(map(settings.get(HOME_TOTAL))));
        backup.add(() -> {
            String sections = sections(text(settings.get(INSIGHTS_SECTIONS)));
            return sections == null ? null : new Choice(INSIGHTS_SECTIONS, sections);
        });
        backup.add(() -> insights(map(settings.get(INSIGHTS_CHOICES)), categoryIds));
        backup.add(() -> compare(map(settings.get(COMPARE)), groupIds));

        for (AutoBackup.Frequency frequency : AutoBackup.Frequency.values()) {
            if (frequency.key.equals(settings.get(BACKUP_FREQUENCY))) backup.mFrequency = frequency;
        }
        Object keep = settings.get(BACKUP_KEEP);
        if (keep instanceof Long && (Long) keep >= 1 && (Long) keep <= AutoBackup.MAX_KEEP) {
            backup.mKeep = ((Long) keep).intValue();
        }
        return backup;
    }

    /** @param check returns null, or throws a RuntimeException, if the setting cannot be used */
    private void add(Supplier<Choice> check) {
        try {
            Choice choice = check.get();
            if (choice != null) mChoices.add(choice);
        } catch (RuntimeException e) {
            // Only this one is lost.
        }
    }

    @Nullable
    private static Choice homeTotal(@Nullable Map<String, Object> values) {
        if (values == null) return null;
        HomeTotal total = HomeTotal.parse(
            text(values.get(HomeTotal.KEY)), text(values.get(HomeTotal.KEY_FROM)));
        if (total == null) return null;
        LocalDate since = total.sinceDate();
        return since == null || isPossible(since)
            ? new Choice(total.values(), HomeTotal.KEY) : null;
    }

    /** Not only what is wrong is lost, because {@link InsightsChoice} would replace it silently. */
    @Nullable
    private static Choice insights(@Nullable Map<String, Object> values,
                                   Map<UUID, UUID> categoryIds) {
        if (values == null) return null;
        boolean anyKnown = false;
        for (Map.Entry<String, Object> atFirst : new InsightsChoice().values().entrySet()) {
            Object value = values.get(atFirst.getKey());
            if (value == null) continue; // written by a version that did not have it
            if (value.getClass() != atFirst.getValue().getClass()) return null;
            anyKnown = true;
        }
        if (!anyKnown) return null;
        for (String[] days : INSIGHTS_DATES) {
            if (!values.containsKey(days[0]) && !values.containsKey(days[1])) continue;
            // Throws if one of them is missing, or is no day.
            LocalDate from = LocalDate.parse((String) values.get(days[0]));
            LocalDate until = LocalDate.parse((String) values.get(days[1]));
            if (!isPossible(from) || !isPossible(until) || until.isBefore(from)) return null;
        }
        List<UUID> chosen = CompareChoice.read(text(values.get(INSIGHTS_CATEGORIES)));
        InsightsChoice choice = InsightsChoice.of(values);
        if (chosen != null) choice.categories = new ArrayList<>(translate(chosen, categoryIds));
        return new Choice(choice.values(), INSIGHTS_SPAN);
    }

    @Nullable
    private static Choice compare(@Nullable Map<String, Object> values, Map<UUID, UUID> groupIds) {
        if (values == null) return null;
        Map<String, Object> compared = new HashMap<>();
        if (values.containsKey(CompareChoice.KEY_RULE)) {
            CompareChoice.Rule rule =
                CompareChoice.Rule.of(text(values.get(CompareChoice.KEY_RULE)));
            if (rule == null) return null;
            compared.put(CompareChoice.KEY_RULE, rule.key);
        } else {
            List<UUID> chosen = CompareChoice.read(text(values.get(CompareChoice.KEY_GROUPS)));
            if (chosen == null) return null;
            Set<UUID> groups = translate(chosen, groupIds);
            if (groups.size() < Comparison.MIN_GROUPS) return null;
            compared.put(CompareChoice.KEY_GROUPS, CompareChoice.write(groups));
        }
        return new Choice(compared, CompareChoice.KEY_RULE, CompareChoice.KEY_GROUPS);
    }

    /** In the same order. Leaves out what leads nowhere, and what two were joined to counts once. */
    private static Set<UUID> translate(List<UUID> ids, Map<UUID, UUID> toApp) {
        Set<UUID> translated = new LinkedHashSet<>();
        for (UUID id : ids) {
            // "Not set" is a choice, too, but in no list of ids.
            UUID inApp = id.equals(SearchFilter.NOT_SET) ? id : toApp.get(id);
            if (inApp != null) translated.add(inApp);
        }
        return translated;
    }

    /** Whether the app could show it: no calendar in it goes further. */
    private static boolean isPossible(LocalDate day) {
        return day.getYear() >= 1900 && day.getYear() <= 2100;
    }

    // Taking over, only after the data has been restored

    /** Counts the restores that have changed a setting. */
    private static final MutableLiveData<Integer> sRestored = new MutableLiveData<>(0);

    /** Emits after settings were taken over, for screens that show some. The value has no meaning. */
    @NonNull
    public static LiveData<Integer> restored() {
        return sRestored;
    }

    /**
     * The first step: how often and how many files. On the backup thread, as all changes of them, so
     * that a choice made meanwhile is not overwritten. Never fails.
     *
     * @return whether at least one was taken over
     */
    @WorkerThread
    public boolean takeOverAutoBackup() {
        try {
            return AutoBackup.getInstance().takeOver(mFrequency, mKeep);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The second step: all others. On the main thread, for the same reason. Never fails. */
    @MainThread
    public boolean takeOver(@NonNull Context context) {
        try {
            SharedPreferences prefs =
                context.getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE);
            SharedPreferences.Editor editor = prefs.edit();
            boolean changed = false;
            for (Choice choice : mChoices) {
                if (choice.ownKeys.stream().anyMatch(prefs::contains)) continue;
                choice.values.forEach((key, value) -> {
                    if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
                    else editor.putString(key, (String) value);
                });
                changed = true;
            }
            if (!changed) return false;
            editor.apply();
            sRestored.setValue(sRestored.getValue() + 1);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
