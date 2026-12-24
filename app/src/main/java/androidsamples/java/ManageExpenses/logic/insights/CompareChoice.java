package androidsamples.java.ManageExpenses.logic.insights;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Which groups the user compares, and in which view. Kept in the settings of the app. */
public final class CompareChoice {
    public static final String KEY_GROUPS = "compare_groups";
    public static final String KEY_RULE = "compare_rule";
    public static final String KEY_VIEW = "compare_view";

    /** In the order of the chips. The key is stored in the settings, so it must never change. */
    public enum View {
        TOTALS("totals", R.id.view_totals),
        CATEGORIES("categories", R.id.view_categories),
        TYPES("types", R.id.view_types),
        /** Only if all groups are months. */
        DAYS("days", R.id.view_days);

        @NonNull public final String key;
        public final int chip;

        View(@NonNull String key, int chip) {
            this.key = key;
            this.chip = chip;
        }

        @NonNull
        public static View of(@Nullable String key) {
            for (View view : values()) if (view.key.equals(key)) return view;
            return TOTALS;
        }
    }

    /**
     * Groups that follow the calendar, in the order of the chips. The key is stored in the settings,
     * so it must never change.
     */
    public enum Rule {
        LATEST_3("latest_3_months", R.string.compare_latest_3),
        LATEST_6("latest_6_months", R.string.compare_latest_6),
        YEAR_AGO("month_and_year_ago", R.string.compare_year_ago);

        @NonNull public final String key;
        @StringRes public final int label;

        Rule(@NonNull String key, @StringRes int label) {
            this.key = key;
            this.label = label;
        }

        @Nullable
        public static Rule of(@Nullable String key) {
            for (Rule rule : values()) if (rule.key.equals(key)) return rule;
            return null;
        }

        /**
         * @param existing all groups that are not in the trash
         * @return fewer than two if there are not enough months for it
         */
        @NonNull
        public List<UUID> choose(@NonNull Collection<ExpenseGroup> existing, @NonNull LocalDate today) {
            YearMonth month = YearMonth.from(today);
            if (this != YEAR_AGO) {
                List<ExpenseGroup> begun = new ArrayList<>(existing);
                begun.removeIf(group -> group.month != null && group.month.isAfter(month));
                return Comparison.latestMonths(begun, this == LATEST_3 ? 3 : 6);
            }
            List<UUID> chosen = new ArrayList<>();
            Set<YearMonth> found = new HashSet<>(); // old versions could have a month twice
            for (ExpenseGroup group : existing) {
                if (month.equals(group.month) || month.minusYears(1).equals(group.month)) {
                    chosen.add(group.id);
                    found.add(group.month);
                }
            }
            return found.size() == 2 ? chosen : Collections.emptyList();
        }
    }

    private CompareChoice() {}

    /** @return null if the user has picked the groups by hand */
    @Nullable
    public static Rule rule(@NonNull Context context) {
        Rule rule = Rule.of(prefs(context).getString(KEY_RULE, null));
        return rule == null && groups(context) == null ? Rule.LATEST_3 : rule;
    }

    public static void setRule(@NonNull Context context, @NonNull Rule rule) {
        prefs(context).edit().putString(KEY_RULE, rule.key).apply();
    }

    /** @return those that the user picked by hand last, or null if there were never any */
    @Nullable
    public static List<UUID> groups(@NonNull Context context) {
        return read(prefs(context).getString(KEY_GROUPS, null));
    }

    /** Remembers groups that were picked by hand. They stay the same from month to month. */
    public static void setGroups(@NonNull Context context, @NonNull Collection<UUID> ids) {
        prefs(context).edit().putString(KEY_GROUPS, write(ids)).remove(KEY_RULE).apply();
    }

    /**
     * The groups to compare now: those of the rule or of the user, or {@link
     * Comparison#defaultChoice} if fewer than two of them exist.
     *
     * @param existing all groups that are not in the trash
     */
    @NonNull
    public static List<UUID> current(@NonNull Context context, @NonNull List<ExpenseGroup> existing,
                                     @NonNull LocalDate today) {
        Rule rule = rule(context);
        return resolve(rule == null ? groups(context) : rule.choose(existing, today), existing);
    }

    @NonNull
    public static View view(@NonNull Context context) {
        return View.of(prefs(context).getString(KEY_VIEW, null));
    }

    public static void setView(@NonNull Context context, @NonNull View view) {
        prefs(context).edit().putString(KEY_VIEW, view.key).apply();
    }

    @NonNull
    public static String write(@NonNull Collection<UUID> ids) {
        StringBuilder text = new StringBuilder();
        for (UUID id : ids) text.append(text.length() == 0 ? "" : ",").append(id);
        return text.toString();
    }

    @Nullable
    public static List<UUID> read(@Nullable String text) {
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
