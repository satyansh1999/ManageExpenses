package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Which groups the user compares, and in which view. Kept in the settings of the app. */
final class CompareChoice {
    private static final String KEY_GROUPS = "compare_groups";
    private static final String KEY_VIEW = "compare_view";

    /** In the order of the chips. The key is stored in the settings, so it must never change. */
    enum View {
        TOTALS("totals", R.id.view_totals),
        CATEGORIES("categories", R.id.view_categories),
        TYPES("types", R.id.view_types),
        /** Only if all groups are months. */
        DAYS("days", R.id.view_days);

        @NonNull final String key;
        final int chip;

        View(@NonNull String key, int chip) {
            this.key = key;
            this.chip = chip;
        }

        @NonNull
        static View of(@Nullable String key) {
            for (View view : values()) if (view.key.equals(key)) return view;
            return TOTALS;
        }
    }

    private CompareChoice() {}

    /** @return null if the user has not chosen any groups yet */
    @Nullable
    static List<UUID> groups(@NonNull Context context) {
        return read(prefs(context).getString(KEY_GROUPS, null));
    }

    static void setGroups(@NonNull Context context, @NonNull Collection<UUID> ids) {
        prefs(context).edit().putString(KEY_GROUPS, write(ids)).apply();
    }

    @NonNull
    static View view(@NonNull Context context) {
        return View.of(prefs(context).getString(KEY_VIEW, null));
    }

    static void setView(@NonNull Context context, @NonNull View view) {
        prefs(context).edit().putString(KEY_VIEW, view.key).apply();
    }

    @NonNull
    static String write(@NonNull Collection<UUID> ids) {
        StringBuilder text = new StringBuilder();
        for (UUID id : ids) text.append(text.length() == 0 ? "" : ",").append(id);
        return text.toString();
    }

    @Nullable
    static List<UUID> read(@Nullable String text) {
        if (text == null) return null;
        List<UUID> ids = new ArrayList<>();
        for (String id : text.split(",")) {
            try {
                ids.add(UUID.fromString(id));
            } catch (IllegalArgumentException e) {
                // Damaged; the others may be fine.
            }
        }
        return ids;
    }

    /**
     * The groups to compare now. Those of the user that still exist, or if fewer than two are left
     * or the user has not chosen, {@link Comparison#defaultChoice}.
     *
     * <p>The stored choice stays as it is when a group is deleted: the group belongs to it again if
     * it is brought back.
     *
     * @param chosen see {@link #groups}
     * @param existing all groups that are not in the trash
     * @return fewer than two only if there are not more groups
     */
    @NonNull
    static List<UUID> resolve(@Nullable List<UUID> chosen, @NonNull List<ExpenseGroup> existing) {
        Set<UUID> ids = new HashSet<>();
        for (ExpenseGroup group : existing) ids.add(group.id);
        List<UUID> left = new ArrayList<>();
        if (chosen != null) {
            for (UUID id : chosen) {
                if (left.size() < Comparison.MAX_GROUPS && ids.remove(id)) left.add(id);
            }
        }
        return left.size() >= Comparison.MIN_GROUPS ? left : Comparison.defaultChoice(existing);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE);
    }
}
