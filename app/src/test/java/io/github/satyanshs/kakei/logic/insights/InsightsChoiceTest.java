package io.github.satyanshs.kakei.logic.insights;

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

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import io.github.satyanshs.kakei.data.database.BuiltInLabels;
import io.github.satyanshs.kakei.logic.search.SearchFilter;
import io.github.satyanshs.kakei.ui.theme.ThemePrefs;

/** How the choices inside the sections of the tab Insights are stored. */
@RunWith(AndroidJUnit4.class)
public class InsightsChoiceTest {
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;

    private static Context app() {
        return ApplicationProvider.getApplicationContext();
    }

    private static SharedPreferences settings() {
        return app().getSharedPreferences(ThemePrefs.FILE, Context.MODE_PRIVATE);
    }

    private static InsightsChoice.Days days(String from, String until) {
        return new InsightsChoice.Days(LocalDate.parse(from), LocalDate.parse(until));
    }

    /** Different from the first choice in everything. */
    private static InsightsChoice everything() {
        return new InsightsChoice().with(choice -> {
            choice.span = InsightsChoice.Span.DATES;
            choice.dates = days("2024-11-01", "2025-02-28");
            choice.categories = Arrays.asList(FOOD, SearchFilter.NOT_SET);
            choice.combined = true;
            choice.shares = true;
            choice.weekSpan = InsightsChoice.WeekSpan.DATES;
            choice.weekDates = days("2025-01-01", "2025-01-31");
            choice.withoutRecurring = true;
            choice.gridSpan = InsightsChoice.WeekSpan.DATES;
            choice.gridDates = days("2025-03-01", "2025-03-31");
            choice.biggestWithoutRecurring = false;
            choice.biggestCount = 20;
            choice.gridWithoutRecurring = false;
            choice.noSpendWithoutRecurring = false;
        });
    }

    /** The keys are in the settings of version 9 and later, and in backups. */
    private static Map<String, Object> stored() {
        Map<String, Object> values = new HashMap<>();
        values.put("insights_span", "dates");
        values.put("insights_from", "2024-11-01");
        values.put("insights_until", "2025-02-28");
        values.put("insights_categories", FOOD + "," + SearchFilter.NOT_SET);
        values.put("insights_combined", true);
        values.put("insights_shares", true);
        values.put("insights_week_span", "dates");
        values.put("insights_week_from", "2025-01-01");
        values.put("insights_week_until", "2025-01-31");
        values.put("insights_without_recurring", true);
        values.put("insights_grid_span", "dates");
        values.put("insights_grid_from", "2025-03-01");
        values.put("insights_grid_until", "2025-03-31");
        values.put("insights_biggest_without_recurring", false);
        values.put("insights_biggest_count", "20");
        values.put("insights_grid_without_recurring", false);
        values.put("insights_no_spend_without_recurring", false);
        return values;
    }

    @Test
    public void keysAndValues_neverChange() {
        assertEquals(stored(), everything().values());
        assertEquals(everything(), InsightsChoice.of(stored()));
        assertEquals(everything().hashCode(), InsightsChoice.of(stored()).hashCode());
    }

    @Test
    public void saveAndLoad() {
        settings().edit().clear().commit();
        assertEquals(new InsightsChoice(), InsightsChoice.load(app()));
        everything().save(app());
        assertEquals(stored(), settings().getAll());
        assertEquals(everything(), InsightsChoice.load(app()));
    }

    @Test
    public void copy_hasEverything() {
        assertEquals(everything(), everything().with(choice -> {}));
        for (String key : stored().keySet()) {
            Map<String, Object> other = stored();
            other.remove(key);
            InsightsChoice changed = InsightsChoice.of(other);
            assertNotEquals(key, everything(), changed);
            assertEquals(key, changed, changed.with(choice -> {}));
        }
    }

    @Test
    public void atFirst_recurringExpensesAreLeftOutOfTheNewSections() {
        InsightsChoice choice = InsightsChoice.of(Collections.emptyMap());
        assertEquals(new InsightsChoice(), choice);
        assertFalse(choice.withoutRecurring);
        assertTrue(choice.biggestWithoutRecurring);
        assertTrue(choice.gridWithoutRecurring);
        assertTrue(choice.noSpendWithoutRecurring);
        assertEquals(InsightsChoice.WeekSpan.THREE_MONTHS, choice.gridSpan);
        assertNull(choice.gridDates);
    }

    @Test
    public void choicesOfVersion10_stay() {
        Map<String, Object> old = stored();
        old.keySet().removeIf(key -> key.startsWith("insights_grid")
            || key.startsWith("insights_biggest") || key.startsWith("insights_no_spend"));
        assertEquals(10, old.size());
        InsightsChoice choice = InsightsChoice.of(old);
        assertTrue("the rest is as at first", choice.biggestWithoutRecurring);
        Map<String, Object> now = choice.values();
        for (Map.Entry<String, Object> value : old.entrySet()) {
            assertEquals(value.getKey(), value.getValue(), now.get(value.getKey()));
        }
    }

    @Test
    public void valuesOfAnotherType_areAsAtFirst() {
        Map<String, Object> wrong = new HashMap<>();
        for (String key : stored().keySet()) wrong.put(key, 7);
        wrong.put("mode", "dark");
        assertEquals(new InsightsChoice(), InsightsChoice.of(wrong));
        wrong.replaceAll((key, value) -> null);
        assertEquals(new InsightsChoice(), InsightsChoice.of(wrong));
        settings().edit().putInt("insights_span", 1).putString("insights_combined", "true").commit();
        assertEquals(new InsightsChoice(), InsightsChoice.load(app()));
    }

    @Test
    public void datesThatCannotBe_areLeftOut_andSoIsTheirTime() {
        Map<String, Object> values = stored();
        values.put("insights_until", "2024-10-31");
        values.put("insights_week_from", "2025-02-30");
        values.remove("insights_grid_until");
        values.put("insights_biggest_count", "11");
        InsightsChoice choice = InsightsChoice.of(values);
        assertEquals("not one of those to choose from", 10, choice.biggestCount);
        assertNull(choice.dates);
        assertEquals(InsightsChoice.Span.SIX_MONTHS, choice.span);
        assertNull(choice.weekDates);
        assertEquals(InsightsChoice.WeekSpan.THREE_MONTHS, choice.weekSpan);
        assertNull(choice.gridDates);
        assertEquals(InsightsChoice.WeekSpan.THREE_MONTHS, choice.gridSpan);
    }
}
