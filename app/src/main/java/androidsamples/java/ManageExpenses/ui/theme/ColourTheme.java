package androidsamples.java.ManageExpenses.ui.theme;

import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.annotation.StyleRes;

import java.util.ArrayList;
import java.util.List;

import androidsamples.java.ManageExpenses.R;

/** The colour themes to choose from, in the order of the picker. Each has a light and a dark variant. */
public enum ColourTheme {
    NAVY("navy", R.string.colour_theme_navy, R.string.colour_theme_navy_hint, 0),
    INDIGO("indigo", R.string.colour_theme_indigo, R.string.colour_theme_indigo_hint,
        R.style.ThemeOverlay_ManageExpenses_Palette_Indigo),
    /** The colours that Android 12 and newer derive from the wallpaper. */
    WALLPAPER("wallpaper", R.string.colour_theme_wallpaper, R.string.colour_theme_wallpaper_hint, 0),
    NORD("nord", R.string.colour_theme_nord, R.string.colour_theme_nord_hint,
        R.style.ThemeOverlay_ManageExpenses_Palette_Nord),
    SOLARIZED("solarized", R.string.colour_theme_solarized, R.string.colour_theme_solarized_hint,
        R.style.ThemeOverlay_ManageExpenses_Palette_Solarized),
    GRUVBOX("gruvbox", R.string.colour_theme_gruvbox, R.string.colour_theme_gruvbox_hint,
        R.style.ThemeOverlay_ManageExpenses_Palette_Gruvbox),
    CATPPUCCIN("catppuccin", R.string.colour_theme_catppuccin, R.string.colour_theme_catppuccin_hint,
        R.style.ThemeOverlay_ManageExpenses_Palette_Catppuccin),
    ROSE_PINE("rose_pine", R.string.colour_theme_rose_pine, R.string.colour_theme_rose_pine_hint,
        R.style.ThemeOverlay_ManageExpenses_Palette_RosePine),
    DRACULA("dracula", R.string.colour_theme_dracula, R.string.colour_theme_dracula_hint,
        R.style.ThemeOverlay_ManageExpenses_Palette_Dracula);

    static final ColourTheme DEFAULT = NAVY;

    /** Stored in the settings, so it must never change. */
    @NonNull public final String key;
    @StringRes public final int label;
    @StringRes final int hint;
    /** Goes on top of Theme.ManageExpenses, which is Navy itself. 0 for none. */
    @StyleRes final int overlay;

    ColourTheme(@NonNull String key, @StringRes int label, @StringRes int hint,
                @StyleRes int overlay) {
        this.key = key;
        this.label = label;
        this.hint = hint;
        this.overlay = overlay;
    }

    private boolean isAvailable(int sdk) {
        return this != WALLPAPER || sdk >= Build.VERSION_CODES.S;
    }

    /** {@link #DEFAULT} if the key is missing, unknown, or needs a newer Android version. */
    @NonNull
    public static ColourTheme of(@Nullable String key, int sdk) {
        for (ColourTheme theme : values()) {
            if (theme.key.equals(key) && theme.isAvailable(sdk)) return theme;
        }
        return DEFAULT;
    }

    @NonNull
    static List<ColourTheme> available(int sdk) {
        List<ColourTheme> themes = new ArrayList<>();
        for (ColourTheme theme : values()) if (theme.isAvailable(sdk)) themes.add(theme);
        return themes;
    }
}
