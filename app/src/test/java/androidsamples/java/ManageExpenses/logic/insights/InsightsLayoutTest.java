package androidsamples.java.ManageExpenses.logic.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Which sections the tab Insights shows, and how that is stored. */
@RunWith(AndroidJUnit4.class)
public class InsightsLayoutTest {
    private static final List<InsightsSection> FIRST_FIVE = Arrays.asList(InsightsSection.MONTHS,
        InsightsSection.CATEGORIES, InsightsSection.TYPES, InsightsSection.CALENDAR,
        InsightsSection.WEEKDAYS);

    private static SharedPreferences settings() {
        return ApplicationProvider.getApplicationContext()
            .getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE);
    }

    private static InsightsLayout load() {
        return InsightsLayout.load(ApplicationProvider.getApplicationContext());
    }

    /** They are in the settings and in backups. */
    @Test
    public void keysAndTheirOrder_neverChange() {
        List<String> keys = new ArrayList<>();
        Set<Integer> views = new HashSet<>();
        for (InsightsSection section : InsightsSection.values()) {
            keys.add(section.key);
            views.add(section.viewId);
            assertEquals(section, InsightsSection.of(section.key));
        }
        assertEquals(Arrays.asList("months", "categories", "types", "calendar", "weekdays",
            "estimate", "year_ago", "shares", "changes", "biggest", "category_weekdays", "no_spend",
            "fixed", "currencies"), keys);
        assertEquals("each has a view id of its own", keys.size(), views.size());
        assertNull(InsightsSection.of("MONTHS"));
        assertNull(InsightsSection.of(null));
    }

    @Test
    public void atFirst_theFiveOfVersion9AreShown() {
        InsightsLayout layout = load();
        assertEquals(FIRST_FIVE, layout.shown());
        assertEquals(9, layout.hidden().size());
        assertEquals(InsightsSection.ESTIMATE, layout.hidden().get(0));
        assertTrue(layout.isDefault());
        assertEquals("months,categories,types,calendar,weekdays", layout.write());
    }

    @Test
    public void showAndHide() {
        InsightsLayout layout = InsightsLayout.DEFAULT.show(InsightsSection.BIGGEST)
            .hide(InsightsSection.MONTHS);
        assertEquals("categories,types,calendar,weekdays,biggest", layout.write());
        assertEquals("in the default order", InsightsSection.MONTHS, layout.hidden().get(0));
        assertFalse(layout.isDefault());
        layout = layout.show(InsightsSection.MONTHS);
        assertEquals("comes last, wherever it was before",
            "categories,types,calendar,weekdays,biggest,months", layout.write());
        assertEquals("a second tap changes nothing", layout, layout.show(InsightsSection.TYPES));
        assertEquals(layout, layout.hide(InsightsSection.FIXED));
        assertEquals("the original stays", FIRST_FIVE, InsightsLayout.DEFAULT.shown());
    }

    @Test
    public void move_upDownAndToBothEnds() {
        InsightsLayout layout = InsightsLayout.parse("months,types,calendar");
        assertEquals("types,months,calendar", layout.move(0, 1).write());
        assertEquals("types,calendar,months", layout.move(0, 2).write());
        assertEquals("calendar,months,types", layout.move(2, 0).write());
        assertEquals(layout, layout.move(1, 1));
        assertEquals(layout, layout.move(0, 2).move(2, 0));
        assertEquals("the original stays", "months,types,calendar", layout.write());
    }

    @Test
    public void sharedTime_isUsedByAnyThatFollowsTheChips() {
        assertTrue(InsightsLayout.DEFAULT.usesSharedTime());
        InsightsLayout own = InsightsLayout.parse(
            "calendar,weekdays,estimate,changes,category_weekdays");
        assertFalse(own.usesSharedTime());
        for (InsightsSection section : own.hidden()) {
            assertTrue(section.key, own.show(section).usesSharedTime());
        }
        assertFalse(InsightsLayout.parse("").usesSharedTime());
    }

    // CUS-9

    @Test
    public void unknownDoubledAndMissingKeys() {
        InsightsLayout layout = InsightsLayout.parse("types,forecast,calendar,types,,fixed");
        assertEquals("types,calendar,fixed", layout.write());
        assertTrue("missing means hidden", layout.hidden().contains(InsightsSection.MONTHS));
        assertEquals(InsightsSection.values().length, layout.shown().size() + layout.hidden().size());
    }

    @Test
    public void whatCannotBeRead_isTheDefault() {
        for (String text : new String[] {null, "?", ",", "forecast,MONTHS", "[\"months\"]"}) {
            assertEquals(text, InsightsLayout.DEFAULT, InsightsLayout.parse(text));
        }
        settings().edit().putInt("insights_sections", 3).commit();
        assertEquals(InsightsLayout.DEFAULT, load());
        settings().edit().putStringSet("insights_sections", Collections.singleton("types")).commit();
        assertEquals(InsightsLayout.DEFAULT, load());
    }

    @Test
    public void allHidden_isRemembered() {
        InsightsLayout layout = InsightsLayout.DEFAULT;
        for (InsightsSection section : FIRST_FIVE) layout = layout.hide(section);
        layout.save(ApplicationProvider.getApplicationContext());
        assertEquals("", settings().getString("insights_sections", null));
        assertTrue(load().shown().isEmpty());
        assertEquals(Arrays.asList(InsightsSection.values()), load().hidden());
        assertNotEquals(InsightsLayout.DEFAULT, load());
    }

    @Test
    public void order_isRemembered() {
        InsightsLayout layout = InsightsLayout.parse("fixed,months,calendar");
        layout.save(ApplicationProvider.getApplicationContext());
        assertEquals("fixed,months,calendar", settings().getString("insights_sections", null));
        assertEquals(layout, load());
        assertEquals(layout.hashCode(), load().hashCode());
        InsightsLayout.DEFAULT.save(ApplicationProvider.getApplicationContext());
        assertTrue("a choice as well", settings().contains("insights_sections"));
        assertTrue(load().isDefault());
    }
}
