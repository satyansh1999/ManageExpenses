package androidsamples.java.ManageExpenses.ui.groups;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.List;

import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * Which sections of the first screen are open. Unless the user has opened or closed one, the latest
 * year and the custom groups are open, and earlier years are closed. So a year closes by itself when
 * the next one begins.
 */
public final class OpenSections {
    private static final String KEY = "open_";
    private static final String CUSTOM = "custom";

    /** Emits after each change; the value has no meaning. */
    private static final MutableLiveData<Boolean> sChanged = new MutableLiveData<>(true);

    private OpenSections() {}

    @NonNull
    static LiveData<Boolean> changes() {
        return sChanged;
    }

    /**
     * @param year null for the custom groups
     * @param latest the latest year that has a group, or null if none has
     */
    static boolean isOpen(@NonNull Context context, @Nullable Integer year,
                          @Nullable Integer latest) {
        return prefs(context).getBoolean(key(year), year == null || year.equals(latest));
    }

    static void setOpen(@NonNull Context context, @Nullable Integer year, boolean open) {
        prefs(context).edit().putBoolean(key(year), open).apply();
        sChanged.setValue(true);
    }

    /** Opens the section of a group that was just saved, so that the user finds it. */
    static void reveal(@NonNull Context context, @NonNull ExpenseGroup saved,
                       @NonNull List<ExpenseGroup> all) {
        Integer year = yearOf(saved);
        Integer latest = year;
        for (ExpenseGroup group : all) {
            Integer other = yearOf(group);
            if (other != null && (latest == null || other > latest)) latest = other;
        }
        if (!isOpen(context, year, latest)) setOpen(context, year, true);
    }

    @Nullable
    public static Integer yearOf(@NonNull ExpenseGroup group) {
        return group.month == null ? null : group.month.getYear();
    }

    private static String key(@Nullable Integer year) {
        return KEY + (year == null ? CUSTOM : year);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE);
    }
}
