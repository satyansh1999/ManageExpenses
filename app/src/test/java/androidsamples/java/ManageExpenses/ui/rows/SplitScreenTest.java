package androidsamples.java.ManageExpenses.ui.rows;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.exifinterface.media.ExifInterface;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.tags.TagInput;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.PhotoTests;
import androidsamples.java.ManageExpenses.testing.RowsScreen;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.SplitScreen;
import androidsamples.java.ManageExpenses.testing.TagSheet;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.JustSaved;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.editor.PartsSheet;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.photos.PhotoChoiceSheet;

/** Splitting an expense on its screen, saved and new ones. The numbers are those of the examples. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SplitScreenTest {
    private static final LocalDateTime DATE = LocalDateTime.of(2026, 2, 14, 12, 30);
    private static final UUID GROCERIES = BuiltInLabels.CATEGORIES.get(1).id;
    private static final UUID HEALTH = BuiltInLabels.CATEGORIES.get(6).id;

    @Rule public final Screens screens = new Screens();

    private ExpenseRepository mRepository;
    private UUID mHome;
    private MainActivity mActivity;
    private RowsScreen mScreen;

    @Before
    public void open() {
        RowsScreen.prepareCamera();
        mRepository = ExpenseRepository.getInstance();
        mHome = Screens.addGroup("Home");
        mActivity = Screens.open();
        Ui.navigate(Screens.screen(mActivity), GroupsFragmentDirections.openGroup(mHome, "Home"));
        Screens.settle();
    }

    // A saved expense

    /** E4. */
    @Test
    public void split_ofASavedExpense_andUndo() throws Exception {
        List<UUID> photos = addPhotos(2);
        UUID id = add(new Expense(UUID.randomUUID(), mHome, "BigBasket", DATE, 1_200_00, GROCERIES,
            BuiltInLabels.NEED).withNote("Dec"), photos);
        StoredExpense before = stored(id);
        split(id);
        assertEquals(string(R.string.split_heading), mScreen.text(R.id.heading));
        assertEquals("BigBasket", mScreen.text(R.id.title));
        assertEquals("1200.00", mScreen.text(R.id.amount));
        assertAmountIsSelected();
        assertEquals("Dec", mScreen.text(R.id.note));
        assertLeft("All assigned");
        assertEquals("₹1,200.00", mScreen.text(R.id.bill_total));
        assertFalse(mScreen.isShown(R.id.remove));

        mScreen.type(R.id.amount, "800");
        assertLeft("₹400.00 left");
        mScreen.tap(R.id.add_row);
        assertEquals("BigBasket", mScreen.text(R.id.title));
        assertEquals("400.00", mScreen.text(R.id.amount));
        assertAmountIsSelected();
        assertEquals(DATE.plusSeconds(1), mScreen.draft().open().date());
        assertTrue(mScreen.isShown(R.id.remove));
        assertLeft("All assigned");
        mScreen.tap(R.id.category);
        Taps.pick(mScreen.fragment(), "Health");
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();

        List<Expense> parts = RowsScreen.stored(mHome);
        assertEquals(2, parts.size());
        StoredExpense first = stored(id);
        assertEquals(800_00, first.expense.amountMinor);
        assertEquals("Dec", first.expense.note);
        assertEquals(GROCERIES, first.expense.categoryId);
        assertEquals(DATE, first.expense.date);
        assertEquals(photos, first.photoIds);
        Expense second = parts.get(0);
        assertNotEquals(id, second.id);
        assertEquals("BigBasket", second.title);
        assertEquals(400_00, second.amountMinor);
        assertEquals(HEALTH, second.categoryId);
        assertNull(second.note);
        assertEquals(0, stored(second.id).photoIds.size());
        assertNotNull(second.splitId);
        assertEquals(second.splitId, first.expense.splitId);

        assertEquals(string(R.string.split_saved, 2), Taps.message(mActivity));
        Taps.messageButton(mActivity).performClick();
        Screens.waitUntil(() -> RowsScreen.stored(mHome).size() == 1);
        assertEquals(before, stored(id));
        for (UUID photo : photos) assertTrue(hasFile(photo));
    }

    /** E6. */
    @Test
    public void theLastHundredth_isRefused_untilItIsTaken() {
        UUID id = split("Dinner", 100_00);
        mScreen.type(R.id.amount, "100/3");
        addPart("100/3");
        addPart("100/3");
        assertLeft("₹0.01 left");
        mScreen.tap(R.id.save);
        assertEquals(string(R.string.split_refused_left, "₹0.01"), Taps.message(mActivity));
        assertEquals("nothing is saved", 100_00, stored(id).expense.amountMinor);
        mScreen.tap(R.id.left_part);
        assertEquals("33.34", mScreen.text(R.id.amount));
        assertLeft("All assigned");
        assertFalse(mScreen.isShown(R.id.take_rest));
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        assertEquals(Arrays.asList(33_34L, 33_33L, 33_33L), amounts());
    }

    /** E7. */
    @Test
    public void tooMuch_isRefused_andANewPartStartsEmpty() {
        UUID id = split("Dinner", 500_00);
        mScreen.type(R.id.amount, "300");
        addPart("250");
        assertLeft("₹50.00 too much");
        mScreen.tap(R.id.save);
        assertEquals(string(R.string.split_refused_too_much, "₹50.00"), Taps.message(mActivity));
        assertFalse(mScreen.isClosed());
        assertEquals(500_00, stored(id).expense.amountMinor);
        mScreen.tap(R.id.add_row);
        assertEquals("", mScreen.text(R.id.amount));
        assertEquals("only the title of the first part: it is empty", 2, mScreen.draft().count());
        assertEquals("Save 2 parts", mScreen.text(R.id.save));
    }

    /** E8. */
    @Test
    public void aRefund() {
        split("Return", -500_00);
        assertEquals("-₹500.00", mScreen.text(R.id.bill_total).replace('−', '-'));
        mScreen.type(R.id.amount, "-300");
        addPart("-150");
        assertLeft("₹50.00 left");
        mScreen.tap(R.id.add_row);
        assertEquals("-50.00", mScreen.text(R.id.amount));
        mScreen.type(R.id.amount, "-100");
        assertLeft("₹50.00 too much");
        mScreen.tap(R.id.left_part);
        assertEquals("-50.00", mScreen.text(R.id.amount));
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        assertEquals(Arrays.asList(-50_00L, -150_00L, -300_00L), amounts());
    }

    /** E8, the other half. */
    @Test
    public void aDiscount_isAPartBelowZero() {
        split("Shoes", 900_00);
        mScreen.type(R.id.amount, "1000");
        addPart("-100");
        assertLeft("All assigned");
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        assertEquals(Arrays.asList(-100_00L, 1_000_00L), amounts());
    }

    /** E10. */
    @Test
    public void aPart_canBeSplitAgain() {
        UUID id = split("BigBasket", 1_200_00);
        mScreen.type(R.id.amount, "800");
        mScreen.tap(R.id.add_row);
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        UUID link = stored(id).expense.splitId;
        split(id);
        assertEquals("₹800.00", mScreen.text(R.id.bill_total));
        mScreen.type(R.id.amount, "500");
        mScreen.tap(R.id.add_row);
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        assertEquals(500_00, stored(id).expense.amountMinor);
        List<Expense> parts = RowsScreen.stored(mHome);
        assertEquals(3, parts.size());
        long sum = 0;
        for (Expense part : parts) {
            assertEquals(link, part.splitId);
            sum += part.amountMinor;
        }
        assertEquals(1_200_00, sum);
    }

    /** From the editor on top of the list of all parts, which stays open and has to tell of it. */
    @Test
    public void aPart_splitOnTopOfTheParts_isUndoneThere() {
        UUID id = split("BigBasket", 1_200_00);
        mScreen.type(R.id.amount, "800");
        mScreen.tap(R.id.add_row);
        mScreen.type(R.id.title, "Shampoo");
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        Taps.message(mActivity);
        StoredExpense before = stored(id);
        Ui.navigate(Screens.screen(mActivity),
            NavGraphDirections.editExpense(mHome).setExpenseId(id));
        Fragment editor = Screens.screen(mActivity);
        Screens.settle();
        PartsSheet.show(editor, before.expense.splitId, id);
        View parts = Taps.dialogOf(editor).requireView();
        Taps.rowIn(parts, R.id.parts, "Shampoo").performClick();
        Screens.waitUntil(() -> Screens.screen(mActivity) != editor);
        mScreen = SplitScreen.fromEditor(mActivity);
        assertEquals("₹400.00", mScreen.text(R.id.bill_total));
        mScreen.type(R.id.amount, "300");
        mScreen.tap(R.id.add_row);
        mScreen.type(R.id.title, "Soap");
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();

        assertSame("back where the user was", editor, Screens.screen(mActivity));
        View window = parts.getRootView();
        String saved = string(R.string.split_saved, 2);
        Screens.waitUntil(() -> Taps.find(window, saved) != null);
        assertNull(Taps.find(mActivity.getWindow().getDecorView(), saved));
        assertNull(Taps.find(editor.requireView().getRootView(), saved));
        Taps.rowIn(parts, R.id.parts, "Soap");
        window.findViewById(com.google.android.material.R.id.snackbar_action).performClick();
        Screens.waitUntil(() -> Taps.find(window, string(R.string.split_undone)) != null);
        Screens.waitUntil(() -> Taps.find(parts, "Soap") == null);
        assertEquals(2, RowsScreen.stored(mHome).size());
        assertEquals(before, stored(id));
    }

    @Test
    public void onePart_isNoSplit() {
        UUID id = split("Dinner", 500_00);
        mScreen.type(R.id.title, "Supper");
        mScreen.tap(R.id.save);
        assertEquals(string(R.string.split_refused_one_part), Taps.message(mActivity));
        assertEquals("Dinner", stored(id).expense.title);
        assertEquals("Supper", mScreen.text(R.id.title));
    }

    @Test
    public void theFirstWrongPart_opens_beforeAnythingIsSaidAboutTheRest() {
        UUID id = split("Dinner", 500_00);
        mScreen.type(R.id.amount, "300");
        addPart("100");
        mScreen.type(R.id.title, "");
        mScreen.openRow(1);
        mScreen.tap(R.id.save);
        assertEquals("1 part needs attention. Nothing was saved.", Taps.message(mActivity));
        assertEquals("Part 2", mScreen.text(R.id.number));
        assertEquals(string(R.string.title_missing), String.valueOf(
            mScreen.<TextInputLayout>view(R.id.title_layout).getError()));
        assertNull(stored(id).expense.splitId);
    }

    /** From old versions of the app. */
    @Test
    public void anExpenseWithoutATitle_mayStaySo_butItsPartsNeedOne() {
        UUID id = split("", 500_00);
        mScreen.type(R.id.amount, "300");
        mScreen.tap(R.id.add_row);
        mScreen.tap(R.id.save);
        assertEquals("Part 2", mScreen.text(R.id.number));
        mScreen.type(R.id.title, "Drinks");
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        assertEquals("", stored(id).expense.title);
        assertEquals(2, RowsScreen.stored(mHome).size());
    }

    @Test
    public void inAForeignCurrency_allPartsHaveItsOwnRate() {
        Expense hotel = new Expense(UUID.randomUUID(), mHome, "Hotel", DATE, 10_00)
            .withCurrency("USD", "84.5", "INR");
        add(hotel, Collections.emptyList());
        saveRate("86");
        split(hotel.id);
        assertEquals("$10.00", mScreen.text(R.id.bill_total));
        assertEquals("1 USD in INR: 84.5", mScreen.text(R.id.bill_rate));
        assertFalse(mScreen.isShown(R.id.rate_layout));
        mScreen.type(R.id.amount, "6");
        assertLeft("$4.00 left");
        mScreen.tap(R.id.add_row);
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        for (Expense part : RowsScreen.stored(mHome)) {
            assertEquals("USD", part.currency);
            assertEquals("84.5", part.rate);
            assertEquals(part.amountMinor == 6_00 ? 507_00 : 338_00, part.mainMinor);
        }
        assertEquals("86", Await.value(mRepository.getRates()).of("USD"));
    }

    @Test
    public void aSuggestion_bringsNoAmount() {
        add(new Expense(UUID.randomUUID(), mHome, "Medicine", DATE, 77_00, HEALTH, null),
            Collections.emptyList());
        split("Dinner", 500_00);
        mScreen.type(R.id.amount, "300");
        mScreen.tap(R.id.add_row);
        mScreen.view(R.id.title).requestFocus();
        assertTrue("typing replaces it", ((EditText) mScreen.view(R.id.title)).isFocused());
        mScreen.type(R.id.title, "Med");
        Screens.waitUntil(() -> mScreen.isShown(R.id.suggestions_card));
        mScreen.<ViewGroup>view(R.id.suggestions).getChildAt(0).performClick();
        Screens.settle();
        assertEquals("Medicine", mScreen.text(R.id.title));
        assertEquals("200.00", mScreen.text(R.id.amount));
        assertEquals(HEALTH, mScreen.draft().open().labels.category());
    }

    @Test
    public void theRefusal_goesOnceItIsNoLongerTrue() {
        split("Dinner", 500_00);
        mScreen.type(R.id.amount, "300");
        mScreen.tap(R.id.save);
        String refused = mActivity.getString(R.string.split_refused_left, "₹200.00");
        View window = mScreen.fragment().requireView().getRootView();
        Screens.waitUntil(() -> Taps.find(window, refused) != null);
        mScreen.type(R.id.title, "Supper");
        assertNotNull("still true", Taps.find(window, refused));
        mScreen.tap(R.id.add_row);
        assertLeft("All assigned");
        Screens.waitUntil(() -> Taps.find(window, refused) == null);
    }

    // The keyboard and the title

    /** The bars make way, and the field keeps the focus, without which the keyboard would close. */
    @Test
    public void onItsSide_theAmountIsThere_aboveTheKeyboard() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        mActivity = Screens.recreate();
        Screens.settle();
        split("Dinner", 500_00);
        assertTrue(mScreen.view(R.id.amount).hasFocus());
        // What the keyboard leaves. Robolectric does not keep one open.
        View screen = mScreen.fragment().requireView();
        screen.getLayoutParams().height = 292;
        screen.requestLayout();
        Screens.settle();
        assertTrue(mScreen.view(R.id.amount).hasFocus());
        assertFalse(mScreen.isShown(R.id.bill_total));
        assertEquals("All assigned", mScreen.text(R.id.left_short));
        View amount = mScreen.view(R.id.amount_layout);
        Rect seen = new Rect();
        assertTrue(amount.getGlobalVisibleRect(seen));
        assertEquals(amount.getHeight(), seen.height());
        Screens.picture(mActivity, "split_in_low");
    }

    /** Beside what is left there is room only for the icon. */
    @Test
    public void onASmallPhone_addPartIsAnIconWhileTheBarsAreAway() {
        RuntimeEnvironment.setQualifiers("w320dp-h533dp-port-xhdpi");
        mActivity = Screens.recreate();
        Screens.settle();
        split("Dinner", 500_00);
        MaterialButton add = mScreen.view(R.id.add_row);
        assertEquals("Add part", add.getText().toString());
        int width = add.getWidth();
        int iconSize = add.getIconSize();
        mScreen.showKeyboard(230);
        mScreen.type(R.id.amount, "100");
        mScreen.showKeyboard(230);
        assertEquals("₹400.00 left", mScreen.text(R.id.left_short));
        assertEquals(1, ((TextView) mScreen.view(R.id.left_short)).getLineCount());
        assertEquals("", add.getText().toString());
        assertEquals("Add part", add.getContentDescription());
        float dp = mActivity.getResources().getDisplayMetrics().density;
        assertTrue(add.getWidth() >= 48 * dp && add.getHeight() >= 48 * dp);
        mScreen.showKeyboard(0);
        assertFalse(mScreen.isShown(R.id.left_short));
        assertEquals("Add part", add.getText().toString());
        assertNull(add.getContentDescription());
        assertEquals(iconSize, add.getIconSize());
        assertEquals(width, add.getWidth());
    }

    @Test
    public void onItsSideInTheLargestFont_theBarsAreBackWithoutTheKeyboard() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        RuntimeEnvironment.setFontScale(2);
        mActivity = Screens.recreate();
        Screens.settle();
        split("Dinner", 500_00);
        mScreen.showKeyboard(190);
        mScreen.type(R.id.amount, "100");
        mScreen.showKeyboard(190); // Robolectric has taken it away with the first layout
        assertFalse(mScreen.isShown(R.id.bill_total));
        View amount = mScreen.view(R.id.amount_layout);
        Rect seen = new Rect();
        assertTrue(amount.getGlobalVisibleRect(seen));
        assertEquals("the field is cut", amount.getHeight(), seen.height());
        mScreen.showKeyboard(0);
        assertTrue(mScreen.view(R.id.amount).hasFocus());
        for (int id : new int[] {R.id.close, R.id.bill_total, R.id.left, R.id.take_rest}) {
            assertTrue(mScreen.isShown(id));
        }
        assertFalse(mScreen.isShown(R.id.left_short));
    }

    @Test
    public void theKey_goesOnAsLongAsSomethingIsLeft() {
        split("Dinner", 500_00);
        assertEquals(EditorInfo.IME_ACTION_DONE, mScreen.keyOf(R.id.title));
        mScreen.type(R.id.amount, "300");
        assertEquals(EditorInfo.IME_ACTION_NEXT, mScreen.keyOf(R.id.title));
        mScreen.pressKey(R.id.title);
        assertEquals("Part 2", mScreen.text(R.id.number));
        assertEquals("200.00", mScreen.text(R.id.amount));
        assertAmountIsSelected();
        assertEquals(EditorInfo.IME_ACTION_DONE, mScreen.keyOf(R.id.title));
    }

    @Test
    public void theTitleOfANewPart_isSelected_untilItIsAnother() {
        split("Dinner", 500_00);
        mScreen.type(R.id.amount, "300");
        mScreen.tap(R.id.add_row);
        EditText title = mScreen.view(R.id.title);
        title.requestFocus();
        assertEquals(0, title.getSelectionStart());
        assertEquals("Dinner".length(), title.getSelectionEnd());
        title.setText("Drinks");
        mScreen.view(R.id.amount).requestFocus();
        title.setSelection(3);
        title.requestFocus();
        assertEquals(title.getSelectionStart(), title.getSelectionEnd());
    }

    // Leaving

    @Test
    public void leaving_asksOnlyIfSomethingHasChanged() {
        UUID id = split("Dinner", 500_00);
        mScreen.tap(R.id.close);
        assertTrue(mScreen.isClosed());
        split(id);
        mScreen.type(R.id.amount, "300");
        mScreen.type(R.id.amount, "500");
        mScreen.type(R.id.note, "");
        mScreen.type(R.id.amount, "300");
        mScreen.tap(R.id.close);
        assertEquals(string(R.string.split_discard), question(androidx.appcompat.R.id.alertTitle));
        assertEquals(string(R.string.split_discard_message), question(android.R.id.message));
        dialog().getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        Screens.settle();
        mScreen.recreate();
        assertEquals("300", mScreen.text(R.id.amount));
        mScreen.tap(R.id.close);
        Taps.confirm(mScreen.fragment());
        assertTrue(mScreen.isClosed());
        assertEquals(500_00, stored(id).expense.amountMinor);
        assertEquals(1, RowsScreen.stored(mHome).size());
    }

    @Test
    public void everythingIsBack_afterARotation_andAfterTheEndOfTheProcess() throws Exception {
        List<UUID> photos = addPhotos(1);
        UUID id = add(new Expense(UUID.randomUUID(), mHome, "BigBasket", DATE, 1_200_00), photos);
        split(id);
        mScreen.type(R.id.amount, "700+100");
        mScreen.addPhotos(3);
        mScreen.tap(R.id.add_row);
        mScreen.type(R.id.amount, "350");
        List<UUID> all = mScreen.draft().rows().get(0).photos.idsToSave();
        assertEquals(4, all.size());
        for (boolean ended : new boolean[] {false, true}) {
            if (ended) mActivity = mScreen.activity = Screens.closeInBackgroundAndReturn();
            else mScreen.recreate();
            Screens.waitUntil(() -> mScreen.draft().rates() != null);
            Screens.settle();
            assertEquals("Part 2", mScreen.text(R.id.number));
            assertEquals("350", mScreen.text(R.id.amount));
            assertLeft("₹50.00 left");
            assertEquals("700+100", mScreen.draft().rows().get(0).amount);
            assertEquals(all, mScreen.draft().rows().get(0).photos.idsToSave());
        }
        mActivity = mScreen.activity;
        mScreen.tap(R.id.left_part);
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        assertEquals(all, stored(id).photoIds);
        waitForStore();
        for (UUID photo : all) assertTrue(hasFile(photo));
    }

    @Test
    public void discarding_deletesOnlyThePhotosAddedHere() throws Exception {
        List<UUID> photos = addPhotos(1);
        UUID id = add(new Expense(UUID.randomUUID(), mHome, "BigBasket", DATE, 1_200_00), photos);
        split(id);
        mScreen.addPhotos(3);
        List<UUID> all = mScreen.draft().rows().get(0).photos.idsToSave();
        mScreen.recreate();
        mScreen.tap(R.id.close);
        Taps.confirm(mScreen.fragment());
        assertTrue(mScreen.isClosed());
        waitForStore();
        assertEquals(photos, stored(id).photoIds);
        for (UUID photo : all) assertEquals(photos.contains(photo), hasFile(photo));
    }

    @Test
    public void photosOfTheExpense_cannotBeRemovedHere_butNewOnesCan() throws Exception {
        List<UUID> photos = addPhotos(1);
        split(add(new Expense(UUID.randomUUID(), mHome, "BigBasket", DATE, 1_200_00), photos));
        mScreen.addPhotos(1);
        assertEquals(string(R.string.split_old_photos), mScreen.text(R.id.photo_hint));
        assertEquals(View.GONE, mScreen.inStrip(1, R.id.change).getVisibility());
        assertEquals(View.VISIBLE, mScreen.inStrip(2, R.id.change).getVisibility());
        // The next part has neither photos nor the hint.
        mScreen.type(R.id.amount, "800");
        mScreen.tap(R.id.add_row);
        assertFalse(mScreen.isShown(R.id.photos));
        assertFalse(mScreen.isShown(R.id.photo_hint));
    }

    // The expense has changed meanwhile

    @Test
    public void changedMeanwhile_itSaysSo_andKeepsTheParts() {
        UUID id = split("Dinner", 500_00);
        mScreen.type(R.id.amount, "300");
        mScreen.tap(R.id.add_row);
        Expense changed = stored(id).expense.withNote("changed");
        assertTrue(Await.<Boolean>result(d -> mRepository.updateExpense(changed, d)));
        mScreen.tap(R.id.save);
        assertRefusedBecauseChanged();
        mScreen.recreate();
        assertRefusedBecauseChanged();
        assertEquals("200.00", mScreen.text(R.id.amount));
        assertEquals(500_00, stored(id).expense.amountMinor);
        assertEquals("changed", stored(id).expense.note);
        assertEquals(1, RowsScreen.stored(mHome).size());
    }

    @Test
    public void deletedMeanwhile_itSaysTheSame() {
        UUID id = split("Dinner", 500_00);
        mScreen.type(R.id.amount, "300");
        mScreen.tap(R.id.add_row);
        Await.<UndoToken>result(d -> mRepository.deleteExpenses(Collections.singletonList(id), d));
        mScreen.tap(R.id.save);
        assertRefusedBecauseChanged();
        assertEquals(0, RowsScreen.stored(mHome).size());
    }

    /** Then no other group can be chosen, as for new expenses. */
    @Test
    public void groupDeletedMeanwhile_itSaysTheSame() {
        split("Dinner", 500_00);
        mScreen.type(R.id.amount, "300");
        mScreen.tap(R.id.add_row);
        Await.<UndoToken>result(d -> mRepository.deleteGroup(mHome, d));
        Screens.waitUntil(() -> mScreen.isShown(R.id.group_gone));
        assertRefusedBecauseChanged();
    }

    private void assertRefusedBecauseChanged() {
        Screens.waitUntil(() -> mScreen.isShown(R.id.group_gone));
        assertEquals(string(R.string.split_original_changed), mScreen.text(R.id.group_error));
        assertFalse(mScreen.isShown(R.id.choose_group));
        assertFalse(mScreen.view(R.id.save).isEnabled());
        assertFalse(mScreen.isClosed());
    }

    // A new expense

    @Test
    public void aNewExpense_isSplit() {
        splitNew("Dinner", "1000+200");
        assertEquals("₹1,200.00", mScreen.text(R.id.bill_total));
        assertEquals("1200.00", mScreen.text(R.id.amount));
        assertAmountIsSelected();
        assertFalse(Taps.hasDialog(mScreen.fragment()));
        mScreen.type(R.id.amount, "800");
        mScreen.tap(R.id.add_row);
        mScreen.type(R.id.title, "Drinks");
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        List<Expense> parts = RowsScreen.stored(mHome);
        assertEquals(2, parts.size());
        assertNotNull(parts.get(0).splitId);
        assertEquals(parts.get(0).splitId, parts.get(1).splitId);
        assertEquals(string(R.string.split_saved, 2), Taps.message(mActivity));
        Taps.messageButton(mActivity).performClick();
        Screens.waitUntil(() -> RowsScreen.stored(mHome).isEmpty());
    }

    @Test
    public void aNewExpense_inOnePiece_isAnOrdinaryOne() {
        splitNew("Dinner", "1200");
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        Expense only = RowsScreen.stored(mHome).get(0);
        assertEquals(1_200_00, only.amountMinor);
        assertNull(only.splitId);
    }

    @Test
    public void withoutAnAmount_theTotalIsAskedForFirst() {
        splitNew("Dinner", "");
        assertTrue(Taps.dialogOf(mScreen.fragment()) instanceof BillSheet);
        SplitScreen.typeTotal(mScreen, "500");
        assertEquals("₹500.00", mScreen.text(R.id.bill_total));
        assertEquals("500.00", mScreen.text(R.id.amount));
        assertAmountIsSelected();
        // Once there is more, a new total leaves the parts alone.
        mScreen.type(R.id.amount, "300");
        mScreen.tap(R.id.add_row);
        mScreen.tap(R.id.total_part);
        SplitScreen.typeTotal(mScreen, "600");
        assertLeft("₹100.00 left");
        assertEquals("200.00", mScreen.text(R.id.amount));
    }

    @Test
    public void withoutATotal_saveAsksForItAgain() {
        splitNew("Dinner", "");
        Taps.dialogOf(mScreen.fragment()).dismiss();
        Screens.settle();
        assertNull("nothing to say", SplitScreen.left(mScreen));
        mScreen.type(R.id.amount, "300");
        mScreen.recreate();
        assertFalse("only once by itself", Taps.hasDialog(mScreen.fragment()));
        mScreen.tap(R.id.save);
        assertTrue(Taps.dialogOf(mScreen.fragment()) instanceof BillSheet);
        SplitScreen.typeTotal(mScreen, "300");
        assertEquals("300", mScreen.text(R.id.amount));
        mScreen.tap(R.id.save);
        mActivity = mScreen.activity;
        mScreen.waitUntilClosed();
        assertEquals(Collections.singletonList(300_00L), amounts());
    }

    /** It has never been saved, so even an unchanged one would be lost. */
    @Test
    public void leavingWithANewExpense_asks_unlessItIsEmpty() {
        splitNew("Dinner", "1200");
        mScreen.tap(R.id.close);
        assertTrue(question(androidx.appcompat.R.id.alertTitle).startsWith("Discard 1 expense"));
        Taps.confirm(mScreen.fragment());
        assertTrue(mScreen.isClosed());
        splitNew("", "");
        Taps.dialogOf(mScreen.fragment()).dismiss();
        Screens.settle();
        mScreen.tap(R.id.close);
        assertTrue(mScreen.isClosed());
    }

    @Test
    public void aNewExpenseInDollars_hasOneRateForAllParts() {
        saveRate("84.5");
        splitNew("Dinner", "10");
        mScreen.tap(R.id.total_part);
        View sheet = Taps.dialogOf(mScreen.fragment()).requireView();
        ((TextInputLayout) sheet.findViewById(R.id.amount_layout)).findViewById(
            com.google.android.material.R.id.text_input_start_icon).performClick();
        Taps.pick(Taps.dialogOf(mScreen.fragment()), "US Dollar");
        ((TextView) sheet.findViewById(R.id.rate)).setText("85");
        sheet.findViewById(R.id.save).performClick();
        Screens.settle();
        assertEquals("$10.00", mScreen.text(R.id.bill_total));
        mScreen.type(R.id.amount, "6");
        mScreen.tap(R.id.add_row);
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        for (Expense part : RowsScreen.stored(mHome)) {
            assertEquals("USD", part.currency);
            assertEquals("85", part.rate);
        }
        assertEquals("as in the editor", "85", Await.value(mRepository.getRates()).of("USD"));
    }

    // The receipt

    @Test
    public void aPhotoOfTheExpense_canBeTheReceiptOfTheOtherParts() throws Exception {
        List<UUID> photos = addPhotos(2);
        UUID id = add(new Expense(UUID.randomUUID(), mHome, "BigBasket", DATE, 1_200_00), photos);
        split(id);
        mScreen.type(R.id.amount, "800");
        mScreen.tap(R.id.add_row);
        mScreen.tap(R.id.add_receipt);
        Taps.choose(mScreen.fragment(), 2);
        DialogFragment choice = Taps.dialogOf(mScreen.fragment());
        assertTrue(choice instanceof PhotoChoiceSheet);
        RecyclerView strip = choice.requireView().findViewById(R.id.choices);
        Screens.waitUntil(() -> strip.findViewHolderForAdapterPosition(1) != null);
        strip.findViewHolderForAdapterPosition(1).itemView.findViewById(R.id.photo).performClick();
        Screens.settle();
        assertEquals(photos.get(1), mScreen.draft().receipt().id());
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        assertEquals("no second one", photos, stored(id).photoIds);
        UUID second = RowsScreen.stored(mHome).get(0).id;
        assertNotEquals(id, second);
        assertEquals(1, stored(second).photoIds.size());
        waitForStore();
        assertTrue(hasFile(stored(second).photoIds.get(0)));
        for (UUID photo : photos) assertTrue(hasFile(photo));
    }

    /** The first part of a new expense can go. Its photo stays with the others that have it. */
    @Test
    public void theReceipt_survivesThePartThatItCameFrom() throws Exception {
        splitNew("Dinner", "500");
        mScreen.addPhotos(1);
        UUID photo = mScreen.draft().rows().get(0).photos.idsToSave().get(0);
        mScreen.tap(R.id.add_receipt);
        Taps.choose(mScreen.fragment(), 2);
        assertEquals(photo, mScreen.draft().receipt().id());
        mScreen.type(R.id.amount, "200");
        addPart("300");
        mScreen.openRow(1);
        mScreen.tap(R.id.remove);
        mActivity = mScreen.activity = Screens.closeInBackgroundAndReturn();
        Screens.waitUntil(() -> mScreen.draft().rates() != null);
        waitForStore();
        assertTrue(hasFile(photo));
        mScreen.tap(R.id.add_row);
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        List<Expense> parts = RowsScreen.stored(mHome);
        assertEquals(2, parts.size());
        for (Expense part : parts) assertEquals(1, stored(part.id).photoIds.size());
        waitForStore();
        assertFalse("each has a copy", hasFile(photo));
    }

    // For the screen reader

    @Test
    public void closedParts_canTakeTheRest_andTheFirstOneCannotBeRemoved() {
        split("Dinner", 500_00);
        mScreen.type(R.id.amount, "300");
        addPart("100");
        View first = mScreen.closed(1);
        assertTrue(first.getContentDescription().toString().startsWith("Part 1 of 2, Dinner"));
        List<String> actions = actionsOf(first);
        assertTrue(actions.contains(string(R.string.split_take_rest)));
        assertFalse(actions.contains(string(R.string.rows_remove)));
        performAction(first, string(R.string.split_take_rest));
        assertEquals("₹400.00", mScreen.closedText(1, R.id.closed_amount));
        assertLeft("All assigned");
        assertFalse(actionsOf(first).contains(string(R.string.split_take_rest)));
        mScreen.openRow(1);
        assertTrue(actionsOf(mScreen.closed(2)).contains(string(R.string.rows_remove)));
    }

    private static List<String> actionsOf(View view) {
        List<String> names = new ArrayList<>();
        for (AccessibilityAction action
            : view.createAccessibilityNodeInfo().getActionList()) {
            if (action.getLabel() != null) names.add(action.getLabel().toString());
        }
        return names;
    }

    private static void performAction(View view, String name) {
        for (AccessibilityAction action
            : view.createAccessibilityNodeInfo().getActionList()) {
            if (name.contentEquals(String.valueOf(action.getLabel()))) {
                assertTrue(view.performAccessibilityAction(action.getId(), null));
                Screens.settle();
                return;
            }
        }
        throw new AssertionError("No action " + name);
    }

    // Helpers

    private void split(UUID id) {
        mScreen = SplitScreen.open(mActivity, mHome, id);
    }

    private UUID split(String title, long amount) {
        UUID id = add(new Expense(UUID.randomUUID(), mHome, title, DATE, amount),
            Collections.emptyList());
        split(id);
        return id;
    }

    private void splitNew(String title, String amount) {
        mScreen = SplitScreen.openNew(mActivity, mHome, title, amount);
    }

    private void addPart(String amount) {
        mScreen.tap(R.id.add_row);
        mScreen.type(R.id.amount, amount);
    }

    /** The list below shows where new expenses went, but a saved one is where it was. */
    @Test
    public void onlyThePartsOfANewExpense_areNewToTheListBelow() {
        List<Set<UUID>> told = new ArrayList<>();
        JustSaved.of(Screens.screen(mActivity)).ids().observeForever(told::add);
        split("Dinner", 500_00);
        mScreen.type(R.id.amount, "300");
        mScreen.tap(R.id.add_row);
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        assertTrue(told.stream().allMatch(Set::isEmpty));

        for (Expense part : RowsScreen.stored(mHome)) {
            Await.<UndoToken>result(d ->
                mRepository.deleteExpenses(Collections.singletonList(part.id), d));
        }
        mScreen = SplitScreen.openNew(mActivity, mHome, "Dinner", "500");
        mScreen.type(R.id.amount, "300");
        mScreen.tap(R.id.add_row);
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        List<Expense> parts = RowsScreen.stored(mHome);
        assertEquals(2, parts.size());
        assertTrue(told.contains(Set.of(parts.get(0).id, parts.get(1).id)));
    }

    // Tags

    /** TAG-23, with the tags that were just typed, and Undo. */
    @Test
    public void split_ofASavedExpense_withTags() {
        UUID id = add(new Expense(UUID.randomUUID(), mHome, "BigBasket", DATE, 1_200_00),
            Collections.emptyList());
        assertTrue(Await.<Boolean>result(d -> mRepository.updateExpense(stored(id).expense,
            Collections.emptyList(), List.of(TagInput.named("Goa"), TagInput.named("Work")), d)));
        split(id);
        View rows = mScreen.fragment().requireView();
        assertEquals(Arrays.asList("Goa", "Work"), TagSheet.chosen(rows));
        mScreen.type(R.id.amount, "800");
        TagSheet.tap(rows, R.id.tags_chosen, "Work");
        mScreen.tap(R.id.tags_add);
        TagSheet.type(rows, "Fun");
        mScreen.tap(R.id.add_row);
        assertEquals("as the first one now", Arrays.asList("Fun", "Goa"), TagSheet.chosen(rows));
        TagSheet.tap(rows, R.id.tags_chosen, "Goa");
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        assertEquals("[Fun, Goa]", tagsOf(id));
        assertEquals("[Fun]", tagsOf(RowsScreen.stored(mHome).get(0).id));
        Taps.messageButton(mActivity).performClick();
        Screens.waitUntil(() -> RowsScreen.stored(mHome).size() == 1);
        assertEquals("[Goa, Work]", tagsOf(id));
    }

    @Test
    public void split_ofANewExpense_takesTheTagsAlong_alsoUnfinishedOnes() {
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.editExpense(mHome));
        Screens.waitUntil(() -> Screens.screen(mActivity) instanceof ExpenseEditorFragment);
        View editor = Screens.screen(mActivity).requireView();
        ((TextView) editor.findViewById(R.id.title)).setText("BigBasket");
        ((TextView) editor.findViewById(R.id.amount)).setText("10");
        Screens.waitUntil(() -> editor.findViewById(R.id.tags).isEnabled());
        editor.findViewById(R.id.tags).performClick();
        TagSheet.type(editor, "Goa,Wo");
        mScreen = SplitScreen.fromEditor(mActivity);
        View rows = mScreen.fragment().requireView();
        assertEquals(Arrays.asList("Goa", "Wo"), TagSheet.chosen(rows));
        mScreen.type(R.id.amount, "4");
        mScreen.tap(R.id.add_row);
        mScreen.tap(R.id.save);
        mScreen.waitUntilClosed();
        List<Expense> parts = RowsScreen.stored(mHome);
        assertEquals(2, parts.size());
        for (Expense part : parts) assertEquals("[Goa, Wo]", tagsOf(part.id));
    }

    private String tagsOf(UUID id) {
        return Await.value(mRepository.getTags())
            .names(Await.<List<UUID>>result(d -> mRepository.loadTagIds(id, d))).toString();
    }

    private void assertLeft(String text) {
        SplitScreen.assertLeft(mScreen, text);
    }

    private void assertAmountIsSelected() {
        EditText amount = mScreen.view(R.id.amount);
        assertTrue(amount.isFocused());
        assertEquals(0, amount.getSelectionStart());
        assertEquals(amount.length(), amount.getSelectionEnd());
        assertTrue(amount.length() > 0);
    }

    private AlertDialog dialog() {
        return (AlertDialog) Taps.dialogOf(mScreen.fragment()).requireDialog();
    }

    private String question(int id) {
        return ((TextView) dialog().findViewById(id)).getText().toString();
    }

    private String string(int id, Object... args) {
        return mActivity.getString(id, args);
    }

    private UUID add(Expense expense, List<UUID> photos) {
        assertTrue(Await.<Boolean>result(d -> mRepository.addExpense(expense, photos, d)));
        return expense.id;
    }

    @Nullable
    private StoredExpense stored(UUID id) {
        return Await.result(d -> mRepository.loadStored(id, d));
    }

    /** Newest first. */
    private List<Long> amounts() {
        List<Long> amounts = new ArrayList<>();
        for (Expense expense : RowsScreen.stored(mHome)) amounts.add(expense.amountMinor);
        return amounts;
    }

    private void saveRate(String rate) {
        Await.<Boolean>result(d -> mRepository.saveRate("USD", rate, d));
    }

    private List<UUID> addPhotos(int count) throws Exception {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Uri picture = Uri.fromFile(PhotoTests.picture(
                ApplicationProvider.getApplicationContext(), "split" + i + ".jpg", 300, 450,
                ExifInterface.ORIENTATION_NORMAL));
            ids.add(Await.<UUID>result(
                d -> mRepository.photos().add(picture, UUID.randomUUID(), d)));
        }
        return ids;
    }

    private void waitForStore() {
        Screens.settle();
        // Whatever the photo store still had to do is done once this has its turn.
        Await.<Bitmap>result(d -> mRepository.photos().load(UUID.randomUUID(), 1, d));
        Screens.settle();
    }

    private boolean hasFile(UUID photo) {
        return mRepository.photos().file(photo).exists();
    }
}
