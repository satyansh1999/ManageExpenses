package androidsamples.java.ManageExpenses.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Category;

/** When a category brings its usual type along. */
@RunWith(AndroidJUnit4.class) // for Bundle
public class LabelChoiceTest {
    private static final Category FOOD = category("Food"); // Need
    private static final Category TRAVEL = category("Travel"); // Want
    private static final Category OTHER = category("Other"); // no usual type

    private static Category category(String name) {
        for (Category c : BuiltInLabels.CATEGORIES) if (c.name.equals(name)) return c;
        throw new AssertionError(name);
    }

    @Test
    public void aCategoryBringsItsUsualType_andTheNextOneReplacesIt() {
        LabelChoice choice = LabelChoice.forOne(null, null);
        choice.chooseCategory(FOOD, null);
        assertEquals(FOOD.id, choice.category());
        assertEquals(BuiltInLabels.NEED, choice.type());
        choice.chooseCategory(TRAVEL, FOOD);
        assertEquals(BuiltInLabels.WANT, choice.type());
        choice.chooseCategory(OTHER, TRAVEL);
        assertNull(choice.type());
    }

    @Test
    public void aTypeChosenByHandStays_alsoNotSet() {
        LabelChoice choice = LabelChoice.forOne(null, null);
        choice.chooseType(BuiltInLabels.WANT);
        choice.chooseCategory(FOOD, null);
        assertEquals(BuiltInLabels.WANT, choice.type());
        choice.chooseType(null);
        choice.chooseCategory(TRAVEL, FOOD);
        assertNull(choice.type());
    }

    @Test
    public void anEarlierTypeStays_unlessItCameFromTheCategory() {
        LabelChoice byHand = LabelChoice.forOne(FOOD.id, BuiltInLabels.WANT);
        byHand.chooseCategory(OTHER, FOOD);
        assertEquals(BuiltInLabels.WANT, byHand.type());
        LabelChoice usual = LabelChoice.forOne(FOOD.id, BuiltInLabels.NEED);
        usual.chooseCategory(TRAVEL, FOOD);
        assertEquals(BuiltInLabels.WANT, usual.type());
        LabelChoice withoutCategory = LabelChoice.forOne(null, BuiltInLabels.NEED);
        withoutCategory.chooseCategory(TRAVEL, null);
        assertEquals(BuiltInLabels.NEED, withoutCategory.type());
    }

    @Test
    public void aSuggestion_leavesWhatWasChosenByHand_andReplacesTheOneBefore() {
        LabelChoice choice = LabelChoice.forOne(null, null);
        choice.fill(FOOD.id, BuiltInLabels.NEED);
        choice.fill(OTHER.id, BuiltInLabels.WANT);
        assertEquals(OTHER.id, choice.category());
        assertEquals(BuiltInLabels.WANT, choice.type());
        choice.chooseCategory(TRAVEL, OTHER);
        choice = new LabelChoice(choice.toBundle()); // turning the phone changes nothing
        choice.fill(FOOD.id, BuiltInLabels.NEED);
        assertEquals(TRAVEL.id, choice.category());
        assertEquals(BuiltInLabels.WANT, choice.type());

        LabelChoice type = LabelChoice.forOne(null, null);
        type.chooseType(BuiltInLabels.WANT);
        type.fill(FOOD.id, BuiltInLabels.NEED);
        assertEquals(FOOD.id, type.category());
        assertEquals(BuiltInLabels.WANT, type.type());
    }

    @Test
    public void severalExpenses_startUnchanged() {
        LabelChoice choice = LabelChoice.forSeveral(false);
        assertTrue(choice.toChange().isNone());
        choice.chooseCategory(FOOD, null);
        assertTrue(choice.toChange().changesType);
        assertEquals(BuiltInLabels.NEED, choice.toChange().typeId);
        choice.leaveCategory(FOOD);
        assertTrue(choice.toChange().isNone());
        choice.chooseCategory(OTHER, null);
        assertFalse(choice.toChange().changesType);
    }

    @Test
    public void severalExpenses_ofWhichOneHasAType_keepTheirTypes() {
        LabelChoice choice = LabelChoice.forSeveral(true);
        choice.chooseCategory(FOOD, null);
        assertTrue(choice.toChange().changesCategory);
        assertFalse(choice.toChange().changesType);
        choice.chooseType(null);
        assertTrue(choice.toChange().changesType);
        assertNull(choice.toChange().typeId);
        choice.leaveType();
        assertFalse(choice.toChange().changesType);
    }

    @Test
    public void survivesSaving() {
        LabelChoice choice = LabelChoice.forSeveral(false);
        choice.chooseType(BuiltInLabels.WANT);
        LabelChoice restored = new LabelChoice(choice.toBundle());
        restored.chooseCategory(FOOD, null);
        assertEquals(FOOD.id, restored.toChange().categoryId);
        assertEquals(BuiltInLabels.WANT, restored.toChange().typeId);
    }
}
