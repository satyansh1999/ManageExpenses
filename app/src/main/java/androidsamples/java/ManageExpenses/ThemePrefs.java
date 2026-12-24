package androidsamples.java.ManageExpenses;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.view.ContextThemeWrapper;

import com.google.android.material.color.DynamicColors;

/** The appearance that the user chose in the settings: light or dark, and the colour theme. */
final class ThemePrefs {
    /** The file with the settings of the app. */
    static final String FILE = "settings";
    static final String KEY_MODE = "mode";
    static final String KEY_COLOUR_THEME = "colour_theme";

    /** In the order of the picker. The key is stored in the settings, so it must never change. */
    enum Mode {
        SYSTEM("system", R.string.mode_system),
        LIGHT("light", R.string.mode_light),
        DARK("dark", R.string.mode_dark);

        @NonNull final String key;
        @StringRes final int label;

        Mode(@NonNull String key, @StringRes int label) {
            this.key = key;
            this.label = label;
        }

        @NonNull
        static Mode of(@Nullable String key) {
            for (Mode mode : values()) if (mode.key.equals(key)) return mode;
            return SYSTEM;
        }

        /** For {@link AppCompatDelegate#setDefaultNightMode}. */
        int nightMode(int sdk) {
            if (this == LIGHT) return AppCompatDelegate.MODE_NIGHT_NO;
            if (this == DARK) return AppCompatDelegate.MODE_NIGHT_YES;
            // Before Android 10 the phone has no dark mode to follow, only the battery saver.
            return sdk >= Build.VERSION_CODES.Q
                ? AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                : AppCompatDelegate.MODE_NIGHT_AUTO_BATTERY;
        }
    }

    private ThemePrefs() {}

    @NonNull
    static Mode mode(@NonNull Context context) {
        return Mode.of(prefs(context).getString(KEY_MODE, null));
    }

    /** Also applies it: AppCompat creates the open activities again. */
    static void setMode(@NonNull Context context, @NonNull Mode mode) {
        prefs(context).edit().putString(KEY_MODE, mode.key).apply();
        applyMode(context);
    }

    /** Call once, when the app starts. */
    static void applyMode(@NonNull Context context) {
        AppCompatDelegate.setDefaultNightMode(mode(context).nightMode(Build.VERSION.SDK_INT));
    }

    /** Whether {@link #applyMode} would change something that has not been told to AppCompat yet. */
    static boolean isModeApplied(@NonNull Context context) {
        return AppCompatDelegate.getDefaultNightMode()
            == mode(context).nightMode(Build.VERSION.SDK_INT);
    }

    /** Whether an activity is light although "dark" was chosen, or the other way round. */
    static boolean hasOtherMode(@NonNull Activity activity) {
        Mode mode = mode(activity);
        int night = activity.getResources().getConfiguration().uiMode
            & Configuration.UI_MODE_NIGHT_MASK;
        return mode != Mode.SYSTEM
            && (mode == Mode.DARK) != (night == Configuration.UI_MODE_NIGHT_YES);
    }

    @NonNull
    static ColourTheme colourTheme(@NonNull Context context) {
        return ColourTheme.of(
            prefs(context).getString(KEY_COLOUR_THEME, null), Build.VERSION.SDK_INT);
    }

    /** Takes effect when an activity is created the next time. */
    static void setColourTheme(@NonNull Context context, @NonNull ColourTheme theme) {
        prefs(context).edit().putString(KEY_COLOUR_THEME, theme.key).apply();
    }

    /**
     * Every activity that shows the user's colours must call this at the start of {@code onCreate},
     * before {@code super.onCreate}, which may already restore dialogs.
     */
    static void applyColourTheme(@NonNull Activity activity) {
        ColourTheme theme = colourTheme(activity);
        if (theme == ColourTheme.WALLPAPER) {
            DynamicColors.applyToActivityIfAvailable(activity);
        } else if (theme.overlay != 0) {
            activity.getTheme().applyStyle(theme.overlay, true);
        }
    }

    /** A context with the colours of {@code theme}, light or dark like {@code context}. */
    @NonNull
    static Context themed(@NonNull Context context, @NonNull ColourTheme theme) {
        ContextThemeWrapper themed = new ContextThemeWrapper(context, R.style.Theme_ManageExpenses);
        if (theme == ColourTheme.WALLPAPER) return DynamicColors.wrapContextIfAvailable(themed);
        if (theme.overlay != 0) themed.getTheme().applyStyle(theme.overlay, true);
        return themed;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
