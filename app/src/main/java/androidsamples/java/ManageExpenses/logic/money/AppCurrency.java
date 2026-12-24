package androidsamples.java.ManageExpenses.logic.money;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * Remembers the code of the currency of the app where the screens can read it at once. The table
 * {@code currencies} has the last word; this is only a copy of it.
 */
public final class AppCurrency {
    private static final String KEY = "currency";

    private AppCurrency() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE);
    }

    /** For example "INR". */
    @NonNull
    public static String get(@NonNull Context context) {
        return prefs(context).getString(KEY, Rates.RUPEE);
    }

    public static void remember(@NonNull Context context, @NonNull String code) {
        if (!get(context).equals(code)) prefs(context).edit().putString(KEY, code).apply();
    }
}
