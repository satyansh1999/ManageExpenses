package androidsamples.java.ManageExpenses.ui.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import androidx.appcompat.app.AppCompatDelegate;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import androidsamples.java.ManageExpenses.ui.common.CategoryLook;

/** The keys in the settings and in the database, and what they mean. */
public class AppearanceTest {
    @Test
    public void colourThemes_areFoundByTheirKey() {
        Set<String> keys = new HashSet<>();
        for (ColourTheme theme : ColourTheme.values()) {
            assertEquals(theme, ColourTheme.of(theme.key, 35));
            assertTrue(keys.add(theme.key));
        }
        assertEquals(ColourTheme.NAVY, ColourTheme.of(null, 35));
        assertEquals(ColourTheme.NAVY, ColourTheme.of("sepia", 35));
    }

    @Test
    public void wallpaper_needsAndroid12() {
        assertEquals(ColourTheme.WALLPAPER, ColourTheme.of("wallpaper", 31));
        assertEquals(ColourTheme.NAVY, ColourTheme.of("wallpaper", 30));
        assertTrue(ColourTheme.available(31).contains(ColourTheme.WALLPAPER));
        assertFalse(ColourTheme.available(30).contains(ColourTheme.WALLPAPER));
        assertEquals(ColourTheme.values().length - 1, ColourTheme.available(24).size());
    }

    @Test
    public void mode_followsThePhoneUnlessChosen() {
        assertEquals(ThemePrefs.Mode.SYSTEM, ThemePrefs.Mode.of(null));
        assertEquals(ThemePrefs.Mode.DARK, ThemePrefs.Mode.of("dark"));
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, ThemePrefs.Mode.LIGHT.nightMode(35));
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, ThemePrefs.Mode.DARK.nightMode(24));
        assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
            ThemePrefs.Mode.SYSTEM.nightMode(29));
        assertEquals(AppCompatDelegate.MODE_NIGHT_AUTO_BATTERY,
            ThemePrefs.Mode.SYSTEM.nightMode(28));
    }

    /** These keys are in the databases of users. The list may grow; nothing may disappear. */
    @Test
    public void categoryKeys_neverChange() {
        String icons = "food groceries travel home bills shopping health entertainment education "
            + "investment gift other cafe bar car fuel train bus taxi hotel beach fitness medicine "
            + "pet child phone internet power water repair furniture clothes beauty laundry book "
            + "music games computer work charity bank card savings insurance star";
        for (String key : icons.split(" ")) assertEquals(key, CategoryLook.Icon.of(key).key);
        String colours = "red orange amber green teal cyan blue indigo purple pink brown grey";
        for (String key : colours.split(" ")) assertEquals(key, CategoryLook.Colour.of(key).key);
    }

    @Test
    public void unknownCategoryKeys_haveALookToo() {
        assertEquals(CategoryLook.Icon.OTHER, CategoryLook.Icon.of("from a newer version"));
        assertEquals(CategoryLook.Icon.OTHER, CategoryLook.Icon.of(null));
        assertEquals(CategoryLook.Colour.GREY, CategoryLook.Colour.of("beige"));
        assertNotEquals(CategoryLook.Colour.GREY, CategoryLook.Colour.of("red"));
    }
}
