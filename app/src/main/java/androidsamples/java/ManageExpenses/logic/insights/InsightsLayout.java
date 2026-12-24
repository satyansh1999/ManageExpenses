package androidsamples.java.ManageExpenses.logic.insights;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * Which sections the tab Insights shows, in which order. Kept in the settings of the app. Immutable:
 * the methods that change something return a copy.
 */
public final class InsightsLayout {
    /** The keys of the sections that are shown, with commas. All others are hidden. */
    private static final String KEY_SECTIONS = "insights_sections";

    public static final InsightsLayout DEFAULT = new InsightsLayout(shownAtFirst());

    @NonNull private final List<InsightsSection> mShown;

    private InsightsLayout(List<InsightsSection> shown) {
        mShown = Collections.unmodifiableList(shown);
    }

    private static List<InsightsSection> shownAtFirst() {
        List<InsightsSection> shown = new ArrayList<>();
        for (InsightsSection section : InsightsSection.values()) {
            if (section.shownAtFirst) shown.add(section);
        }
        return shown;
    }

    /** In the order of the user. Can be empty. */
    @NonNull
    public List<InsightsSection> shown() {
        return mShown;
    }

    /** Always in the default order. */
    @NonNull
    public List<InsightsSection> hidden() {
        List<InsightsSection> hidden = new ArrayList<>();
        for (InsightsSection section : InsightsSection.values()) {
            if (!mShown.contains(section)) hidden.add(section);
        }
        return hidden;
    }

    /** Whether anything that is shown follows the chips at the top. */
    public boolean usesSharedTime() {
        for (InsightsSection section : mShown) if (section.sharedTime) return true;
        return false;
    }

    public boolean isDefault() {
        return equals(DEFAULT);
    }

    /** Puts a hidden section at the end. One that is shown stays where it is. */
    @NonNull
    public InsightsLayout show(@NonNull InsightsSection section) {
        if (mShown.contains(section)) return this;
        List<InsightsSection> shown = new ArrayList<>(mShown);
        shown.add(section);
        return new InsightsLayout(shown);
    }

    @NonNull
    public InsightsLayout hide(@NonNull InsightsSection section) {
        List<InsightsSection> shown = new ArrayList<>(mShown);
        return shown.remove(section) ? new InsightsLayout(shown) : this;
    }

    /**
     * @param from place in {@link #shown}
     * @param to the place that the section has afterwards
     */
    @NonNull
    public InsightsLayout move(int from, int to) {
        List<InsightsSection> shown = new ArrayList<>(mShown);
        shown.add(to, shown.remove(from));
        return new InsightsLayout(shown);
    }

    // Settings

    /**
     * Never fails. Sections that this version does not know are left out, and one that is there twice
     * counts where it is first.
     *
     * @param text from {@link #write}; empty if everything is hidden, null if nothing was chosen
     * @return {@link #DEFAULT} if there is no text, or not a single known section in it
     */
    @NonNull
    public static InsightsLayout parse(@Nullable String text) {
        if (text == null) return DEFAULT;
        List<InsightsSection> shown = new ArrayList<>();
        if (text.isEmpty()) return new InsightsLayout(shown);
        for (String key : text.split(",")) {
            InsightsSection section = InsightsSection.of(key);
            if (section != null && !shown.contains(section)) shown.add(section);
        }
        return shown.isEmpty() ? DEFAULT : new InsightsLayout(shown);
    }

    @NonNull
    public String write() {
        StringBuilder text = new StringBuilder();
        for (InsightsSection section : mShown) {
            text.append(text.length() == 0 ? "" : ",").append(section.key);
        }
        return text.toString();
    }

    @NonNull
    public static InsightsLayout load(@NonNull Context context) {
        // Not getString, which fails if the value has another type.
        Object text = prefs(context).getAll().get(KEY_SECTIONS);
        return parse(text instanceof String ? (String) text : null);
    }

    public void save(@NonNull Context context) {
        prefs(context).edit().putString(KEY_SECTIONS, write()).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof InsightsLayout && mShown.equals(((InsightsLayout) o).mShown);
    }

    @Override
    public int hashCode() {
        return mShown.hashCode();
    }
}
