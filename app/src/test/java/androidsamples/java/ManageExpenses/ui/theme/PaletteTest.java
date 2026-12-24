package androidsamples.java.ManageExpenses.ui.theme;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.util.TypedValue;

import androidx.core.graphics.ColorUtils;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.R.attr;
import com.google.android.material.color.MaterialColors;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.ui.common.CategoryIconView;
import androidsamples.java.ManageExpenses.ui.common.CategoryLook;

/** Checks all colour themes, light and dark: complete, and readable wherever text may be. */
@RunWith(AndroidJUnit4.class)
public class PaletteTest {
    private static final int PRIMARY = androidx.appcompat.R.attr.colorPrimary;
    private static final int ERROR = androidx.appcompat.R.attr.colorError;

    /** The backgrounds for text, darkest container last. */
    private static final int[] SURFACES = {android.R.attr.colorBackground, attr.colorSurface,
        attr.colorSurfaceContainerLowest, attr.colorSurfaceContainerLow, attr.colorSurfaceContainer,
        attr.colorSurfaceContainerHigh, attr.colorSurfaceContainerHighest};

    /** Text role and the role below it. */
    private static final int[][] PAIRS = {
        {attr.colorOnPrimary, PRIMARY},
        {attr.colorOnPrimaryContainer, attr.colorPrimaryContainer},
        {attr.colorOnSecondary, attr.colorSecondary},
        {attr.colorOnSecondaryContainer, attr.colorSecondaryContainer},
        {attr.colorOnTertiary, attr.colorTertiary},
        {attr.colorOnTertiaryContainer, attr.colorTertiaryContainer},
        {attr.colorOnError, ERROR},
        {attr.colorOnErrorContainer, attr.colorErrorContainer},
        {attr.colorOnSurfaceInverse, attr.colorSurfaceInverse},
        {attr.colorPrimaryInverse, attr.colorSurfaceInverse},
        {attr.colorOnSurface, attr.colorSurfaceVariant},
        {attr.colorOnSurfaceVariant, attr.colorSurfaceVariant},
        {attr.colorOnSurface, attr.colorSurfaceDim},
        {attr.colorOnSurface, attr.colorSurfaceBright},
        {attr.colorOnSurfaceVariant, attr.colorSurfaceDim},
        {attr.colorOnSurfaceVariant, attr.colorSurfaceBright},
        {attr.colorOnPrimaryFixed, attr.colorPrimaryFixed},
        {attr.colorOnPrimaryFixed, attr.colorPrimaryFixedDim},
        {attr.colorOnPrimaryFixedVariant, attr.colorPrimaryFixed},
        {attr.colorOnPrimaryFixedVariant, attr.colorPrimaryFixedDim},
        {attr.colorOnSecondaryFixed, attr.colorSecondaryFixed},
        {attr.colorOnSecondaryFixed, attr.colorSecondaryFixedDim},
        {attr.colorOnSecondaryFixedVariant, attr.colorSecondaryFixed},
        {attr.colorOnSecondaryFixedVariant, attr.colorSecondaryFixedDim},
        {attr.colorOnTertiaryFixed, attr.colorTertiaryFixed},
        {attr.colorOnTertiaryFixed, attr.colorTertiaryFixedDim},
        {attr.colorOnTertiaryFixedVariant, attr.colorTertiaryFixed},
        {attr.colorOnTertiaryFixedVariant, attr.colorTertiaryFixedDim},
    };

    private final List<String> mProblems = new ArrayList<>();

    @Test
    public void everyPaletteSetsEveryRole() {
        List<Integer> roles = new ArrayList<>();
        for (int[] pair : PAIRS) for (int role : pair) if (!roles.contains(role)) roles.add(role);
        for (int role : SURFACES) if (!roles.contains(role)) roles.add(role);
        roles.add(attr.colorOnBackground);
        roles.add(attr.colorOutline);
        roles.add(attr.colorOutlineVariant);
        forAll((name, context) -> {
            for (int role : roles) {
                if (!isSet(context, name, role)) mProblems.add(name + " " + nameOf(context, role));
            }
        });
        assertNoProblems();
    }

    /** Material has a default for every role, so it is not enough that a role has a colour. */
    private static boolean isSet(Context context, String name, int role) {
        if (name.startsWith("navy")) {
            TypedValue value = new TypedValue();
            context.getTheme().resolveAttribute(role, value, true);
            return value.resourceId != 0
                && context.getResources().getResourceEntryName(value.resourceId).startsWith("navy_");
        }
        ColourTheme theme = ColourTheme.of(name.split(" ")[0], 35);
        TypedArray values = context.getResources().newTheme().obtainStyledAttributes(
            theme.overlay, new int[] {role});
        try {
            return values.hasValue(0);
        } finally {
            values.recycle();
        }
    }

    @Test
    public void textIsReadable() {
        forAll((name, context) -> {
            for (int[] pair : PAIRS) check(name, context, pair[0], pair[1], 4.5);
            for (int surface : SURFACES) {
                check(name, context, attr.colorOnSurface, surface, 4.5);
                check(name, context, attr.colorOnSurfaceVariant, surface, 4.5);
                // Not on the highest container; docs/ARCHITECTURE.md says so too.
                if (surface == attr.colorSurfaceContainerHighest) continue;
                check(name, context, PRIMARY, surface, 4.5);
                check(name, context, ERROR, surface, 4.5);
            }
            check(name, context, attr.colorOutline, attr.colorSurface, 3);
            check(name, context, attr.colorOutline, attr.colorSurfaceContainer, 3);
        });
        assertNoProblems();
    }

    /** For icons and bars 3:1 is enough. The icon lies on a circle in a tint of its own colour. */
    @Test
    public void categoryColoursStandOut() {
        forAll((name, context) -> {
            float circle = context.getResources().getBoolean(R.bool.light_bars)
                ? CategoryIconView.CIRCLE_LIGHT : CategoryIconView.CIRCLE_DARK;
            for (CategoryLook.Colour colour : CategoryLook.Colour.values()) {
                int icon = colour.in(context);
                for (int role : SURFACES) {
                    int surface = MaterialColors.getColor(context, role, 0);
                    int tint = ColorUtils.compositeColors(
                        ColorUtils.setAlphaComponent(icon, Math.round(255 * circle)), surface);
                    String what = name + " " + colour.key + " on " + nameOf(context, role);
                    check(what, icon, surface, 3);
                    check(what + ", in the circle", icon, tint, 3);
                }
            }
        });
        assertNoProblems();
    }

    private void check(String name, Context context, int above, int below, double contrast) {
        check(name + " " + nameOf(context, above) + " on " + nameOf(context, below),
            MaterialColors.getColor(context, above, 0), MaterialColors.getColor(context, below, 0),
            contrast);
    }

    private void check(String what, int above, int below, double contrast) {
        double actual = ColorUtils.calculateContrast(above, below);
        if (actual < contrast) mProblems.add(what + ": " + actual);
    }

    /** Wallpaper is left out: its colours come from the phone. */
    private static void forAll(BiConsumer<String, Context> check) {
        Context app = ApplicationProvider.getApplicationContext();
        for (int night : new int[] {
            Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES}) {
            Configuration configuration = new Configuration(app.getResources().getConfiguration());
            configuration.uiMode = night
                | (configuration.uiMode & ~Configuration.UI_MODE_NIGHT_MASK);
            Context context = app.createConfigurationContext(configuration);
            for (ColourTheme theme : ColourTheme.values()) {
                if (theme == ColourTheme.WALLPAPER) continue;
                String mode = night == Configuration.UI_MODE_NIGHT_YES ? " dark" : " light";
                check.accept(theme.key + mode, ThemePrefs.themed(context, theme));
            }
        }
    }

    private static String nameOf(Context context, int role) {
        return context.getResources().getResourceEntryName(role);
    }

    private void assertNoProblems() {
        assertTrue(String.join("\n", mProblems), mProblems.isEmpty());
    }
}
