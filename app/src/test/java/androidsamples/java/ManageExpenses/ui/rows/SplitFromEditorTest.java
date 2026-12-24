package androidsamples.java.ManageExpenses.ui.rows;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.exifinterface.media.ExifInterface;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.NavGraphDirections;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.data.repository.RowsResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.PhotoTests;
import androidsamples.java.ManageExpenses.testing.RowsData;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.CurrencyChoice;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorViewModel;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseFields;
import androidsamples.java.ManageExpenses.ui.editor.LabelChoice;
import androidsamples.java.ManageExpenses.ui.expenses.ExpensesFragment;
import androidsamples.java.ManageExpenses.ui.photos.EditedPhotos;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The ways from the editor to a split, those that are refused, and the line of a part. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SplitFromEditorTest {
    @Rule public final Screens screens = new Screens();

    private static final LocalDateTime DATE = LocalDateTime.of(2026, 2, 14, 12, 30, 15);

    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mTrip;

    @Before
    public void openApp() {
        NoWork.start(ApplicationProvider.getApplicationContext());
        mRepository = ExpenseRepository.getInstance();
        mTrip = Screens.addGroup("Goa trip");
        mActivity = Screens.open();
    }

    // A saved expense

    @Test
    public void aSavedExpense_isSplitAtOnce_andBackLeadsToTheList() {
        UUID id = add("BigBasket", 1_200_00);
        openGroup();
        Fragment list = screen();
        openExisting(id);
        assertVisible(R.id.split);
        Screens.picture(mActivity, "split_chip");
        Taps.twice(view(R.id.split));
        assertSplitOf(id);
        mActivity = Screens.recreate();
        assertSplitOf(id);
        leave();
        assertEquals(list.getClass(), screen().getClass());
        assertEquals("nothing changed", 1_200_00, stored(id).expense.amountMinor);
    }

    @Test
    public void anAmountOfZero_cannotBeSplit() {
        UUID id = add("Free", 0);
        openExisting(id);
        assertGone(R.id.split);
        openExistingInstead(add("Refund", -5_00));
        assertVisible(R.id.split);
    }

    @Test
    public void withChanges_itAsks_andCancelKeepsThem() {
        UUID id = add("BigBasket", 1_200_00);
        openExisting(id);
        type(R.id.amount, "1300");
        view(R.id.split).performClick();
        assertEquals(string(R.string.split_save_first),
            questionText(androidx.appcompat.R.id.alertTitle));
        Screens.picture(mActivity, "split_save_first");
        mActivity = Screens.recreate();
        question().getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        Screens.settle();
        assertTrue(screen() instanceof ExpenseEditorFragment);
        assertEquals("1300", text(R.id.amount));
        assertEquals(1_200_00, stored(id).expense.amountMinor);
    }

    @Test
    public void withChanges_theyAreSavedBeforeTheSplitOpens() throws Exception {
        UUID id = add("BigBasket", 1_200_00);
        UUID other = Screens.addGroup("Home");
        openExisting(id);
        type(R.id.title, "Basket");
        type(R.id.amount, "1000+300");
        view(R.id.add_note).performClick();
        type(R.id.note, "Dec");
        addPhotos(2);
        view(R.id.group).performClick();
        Taps.pick(screen(), "Home");
        view(R.id.split).performClick();
        mActivity = Screens.recreate();
        Taps.confirm(screen());
        ExpenseRowsFragmentArgs args = waitForSplit();
        assertEquals(id, args.getSplit());
        assertEquals("where it is now", other, args.getGroupId());
        StoredExpense saved = stored(id);
        assertEquals("Basket", saved.expense.title);
        assertEquals(1_300_00, saved.expense.amountMinor);
        assertEquals("Dec", saved.expense.note);
        assertEquals(other, saved.expense.groupId);
        assertEquals(2, saved.photoIds.size());
        for (UUID photo : saved.photoIds) assertTrue(hasFile(photo));
    }

    @Test
    public void withErrors_nothingIsSaved_andNothingOpens() {
        UUID id = add("BigBasket", 1_200_00);
        openExisting(id);
        type(R.id.title, "Basket");
        type(R.id.amount, "12+");
        view(R.id.split).performClick();
        Taps.confirm(screen());
        assertTrue(screen() instanceof ExpenseEditorFragment);
        assertEquals(string(R.string.amount_unfinished),
            String.valueOf(((TextInputLayout) view(R.id.amount_layout)).getError()));
        assertEquals("BigBasket", stored(id).expense.title);
        type(R.id.amount, "12");
        view(R.id.split).performClick();
        Taps.confirm(screen());
        waitForSplit();
        assertEquals(12_00, stored(id).expense.amountMinor);
    }

    /** From old versions. It may stay without a title. */
    @Test
    public void anExpenseWithoutATitle_canBeSplit() {
        UUID id = add("", 5_00);
        openExisting(id);
        view(R.id.split).performClick();
        assertSplitOf(id);
    }

    @Test
    public void deletedMeanwhile_theEditorSaysSo() {
        UUID id = add("BigBasket", 1_200_00);
        openExisting(id);
        type(R.id.amount, "13");
        delete(id);
        view(R.id.split).performClick();
        Taps.confirm(screen());
        Screens.waitUntil(() -> !(screen() instanceof EditorSheet));
        assertEquals(string(R.string.expense_gone), Taps.message(mActivity));
    }

    // A new expense

    @Test
    public void aNewExpense_goesAlong_withAllThatIsTyped() throws Exception {
        saveRate("USD", "84.5");
        openNew(mTrip);
        type(R.id.title, " Dinner ");
        type(R.id.amount, "10+");
        pick(R.id.category, "Food");
        chooseCurrency("USD");
        type(R.id.rate, "85");
        view(R.id.add_note).performClick();
        type(R.id.note, "with Asha");
        Taps.pickDate(screen(), view(R.id.date), DATE.toLocalDate());
        List<UUID> photos = addPhotos(3);
        mActivity = Screens.recreate();
        view(R.id.split).performClick();
        ExpenseRowsFragmentArgs args = waitForSplit();
        assertEquals(mTrip, args.getGroupId());
        assertNull(args.getSplit());
        SplitStart start = new SplitStart(args.getStart());
        assertEquals(" Dinner ", start.title);
        assertEquals("not even finished", "10+", start.amount);
        assertEquals("85", start.rate);
        assertEquals("with Asha", start.note);
        assertEquals(DATE.toLocalDate(), start.date.toLocalDate());
        assertEquals(BuiltInLabels.CATEGORIES.get(0).id, new LabelChoice(start.labels).category());
        CurrencyChoice currency = new CurrencyChoice(start.currency);
        assertEquals("USD", currency.chosen());
        assertTrue(currency.isRateByHand(start.rate));
        assertEquals(photos, photosIn(start));
        assertEquals("nothing is saved yet", 0, expenses(mTrip).size());
        // The editor has gone, and must not have taken them along.
        waitForStore();
        for (UUID photo : photos) assertTrue(hasFile(photo));
        mActivity = Screens.closeInBackgroundAndReturn();
        assertEquals(photos, photosIn(new SplitStart(waitForSplit().getStart())));
        for (UUID photo : photos) assertTrue(hasFile(photo));
    }

    @Test
    public void anEmptyNewExpense_canBeSplitToo() {
        openNew(mTrip);
        assertVisible(R.id.split);
        view(R.id.split).performClick();
        SplitStart start = new SplitStart(waitForSplit().getStart());
        assertEquals("", start.title);
        assertEquals("", start.amount);
        assertNull("no note", start.note);
        leave();
        assertFalse(screen() instanceof EditorSheet);
    }

    @Test
    public void aDuplicate_isANewExpense() {
        UUID id = add("Taxi", 12_50);
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setCopyOf(id));
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        view(R.id.split).performClick();
        ExpenseRowsFragmentArgs args = waitForSplit();
        assertNull(args.getSplit());
        SplitStart start = new SplitStart(args.getStart());
        assertEquals("Taxi", start.title);
        assertEquals("12.50", start.amount);
        assertFalse(id.equals(start.id));
    }

    @Test
    public void fromTheFirstScreen_onlyIfTheGroupExists() {
        openNew(null);
        assertGone(R.id.split); // the first expense of the month
        pick(R.id.group, "Goa trip");
        Screens.waitUntil(() -> view(R.id.split).isShown());
        pick(R.id.group, string(R.string.group_of_date, Months.format(YearMonth.now())));
        assertGone(R.id.split);
        // The month is added while the editor is open.
        UUID month = Await.<GroupResult>result(
            d -> mRepository.addMonthGroup(YearMonth.now(), d)).group.id;
        Screens.waitUntil(() -> view(R.id.split).isShown());
        type(R.id.title, "Dinner");
        view(R.id.split).performClick();
        assertEquals(month, waitForSplit().getGroupId());
    }

    @Test
    public void fromTheFirstScreen_theDateDecides() {
        YearMonth old = YearMonth.now().minusMonths(3);
        UUID month = Await.<GroupResult>result(d -> mRepository.addMonthGroup(old, d)).group.id;
        openNew(null);
        assertGone(R.id.split);
        Taps.pickDate(screen(), view(R.id.date), old.atDay(5));
        assertVisible(R.id.split);
        view(R.id.split).performClick();
        assertEquals(month, waitForSplit().getGroupId());
    }

    /** Nothing typed may go with it, and the photos still belong to the editor. */
    @Test
    public void ifTheChosenGroupIsDeletedJustThen_theEditorStays() throws Exception {
        openNew(null);
        pick(R.id.group, "Goa trip");
        Screens.waitUntil(() -> view(R.id.split).isShown());
        type(R.id.title, "Dinner");
        List<UUID> photos = addPhotos(1);
        ExpenseEditorViewModel model = model();
        model.saving.setValue(true); // while the database is asked
        Await.<UndoToken>result(d -> mRepository.deleteGroup(mTrip, d));
        Screens.waitUntil(() -> model.group.getValue() == null);
        model.outcome.setValue(ExpenseEditorViewModel.Outcome.SPLIT);
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
        assertTrue(screen() instanceof ExpenseEditorFragment);
        assertEquals("Dinner", text(R.id.title));
        assertVisible(R.id.group_error);
        assertGone(R.id.split);
        mActivity = Screens.recreate();
        assertTrue(screen() instanceof ExpenseEditorFragment);
        ((DialogFragment) screen()).dismiss();
        Screens.settle();
        waitForStore();
        assertFalse("deleted with the editor", hasFile(photos.get(0)));
    }

    /** Android closed the app after the expense was saved, but before the editor knew. */
    @Test
    public void aNewExpenseThatIsSavedAlready_becomesThatExpense() {
        openNew(mTrip);
        type(R.id.title, "Dinner");
        type(R.id.amount, "12");
        SavedStateHandle state = ReflectionHelpers.getField(model(), "mState");
        UUID id = UUID.fromString(state.get("new_id"));
        assertTrue(Await.<Boolean>result(d -> mRepository.addExpense(
            new Expense(id, mTrip, "Dinner", DATE, 12_00), d)));
        mActivity = Screens.restart();
        type(R.id.amount, "13");
        view(R.id.split).performClick();
        Screens.waitUntil(() -> text(R.id.heading).equals(string(R.string.edit_expense)));
        Screens.waitUntil(() -> view(R.id.split).isEnabled());
        view(R.id.split).performClick();
        Taps.confirm(screen());
        assertEquals(id, waitForSplit().getSplit());
        assertEquals(13_00, stored(id).expense.amountMinor);
        assertEquals(1, expenses(mTrip).size());
    }

    // The line of a part

    @Test
    public void aPart_saysHowManyThereAre_andWhatTheyComeTo() {
        UUID id = add("BigBasket", 1_200_00);
        UUID second = split(id, 800_00, 400_00).get(0);
        openExisting(id);
        Screens.waitUntil(() -> view(R.id.parts).isShown());
        assertEquals(summary(2, "₹1,200.00"), text(R.id.parts));
        Screens.picture(mActivity, "part_in_editor");
        mActivity = Screens.restart();
        Screens.waitUntil(() -> view(R.id.parts).isShown());
        // Splitting again adds to the same parts.
        split(id, 500_00, 300_00);
        Screens.waitUntil(() -> text(R.id.parts).equals(summary(3, "₹1,200.00")));
        delete(second);
        Screens.waitUntil(() -> text(R.id.parts).equals(summary(2, "₹800.00")));
        delete(expenses(mTrip).stream().map(e -> e.id).filter(e -> !e.equals(id)).findFirst().get());
        Screens.waitUntil(() -> !view(R.id.parts).isShown());
    }

    @Test
    public void theLineOfAPart_opensTheParts_butNotOnTopOfThem() {
        UUID id = add("BigBasket", 1_200_00);
        split(id, 800_00, 400_00);
        openExisting(id);
        Screens.waitUntil(() -> view(R.id.parts).isShown());
        Fragment below = screen();
        assertTrue(view(R.id.parts).isClickable());
        Taps.twice(view(R.id.parts));
        assertEquals(1, below.getChildFragmentManager().getFragments().size());

        Taps.rowIn(Taps.dialogOf(below).getView(), R.id.parts, "Medicine").performClick();
        Screens.waitUntil(() -> screen() != below && view(R.id.parts).isShown());
        assertLineIsOnlyText();
        mActivity = Screens.recreate();
        Screens.waitUntil(() -> view(R.id.parts).isShown());
        assertLineIsOnlyText();
        mActivity = Screens.closeInBackgroundAndReturn();
        Screens.waitUntil(() -> view(R.id.parts).isShown());
        assertLineIsOnlyText();

        // The one below was created again under the other, and still opens the list.
        Fragment above = screen();
        ((DialogFragment) above).dismiss();
        Screens.waitUntil(() -> screen() != above);
        Taps.dialogOf(screen()).dismiss();
        Screens.settle();
        assertFalse(Taps.hasDialog(screen()));
        view(R.id.parts).performClick();
        assertTrue(Taps.hasDialog(screen()));
    }

    private void assertLineIsOnlyText() {
        TextView line = (TextView) view(R.id.parts);
        assertEquals(summary(2, "₹1,200.00"), line.getText().toString());
        assertFalse(line.isClickable());
        assertFalse(line.isFocusable());
        assertNull("no arrow", line.getCompoundDrawablesRelative()[2]);
    }

    @Test
    public void partsInSeveralCurrencies_areAddedInThatOfTheApp() {
        saveRate("USD", "84.5");
        UUID id = add("Hotel", 100_00);
        UUID second = split(id, 60_00, 40_00).get(0);
        Expense part = stored(second).expense;
        assertTrue(Await.<Boolean>result(
            d -> mRepository.updateExpense(part.withCurrency("USD", null, null), d)));
        openExisting(id);
        Screens.waitUntil(() -> text(R.id.parts).equals(summary(2, "₹3,440.00")));
        Expense first = stored(id).expense;
        assertTrue(Await.<Boolean>result(
            d -> mRepository.updateExpense(first.withCurrency("USD", null, null), d)));
        Screens.waitUntil(() -> text(R.id.parts).equals(summary(2, "$100.00")));
    }

    @Test
    public void aDuplicateOfAPart_isNoPart() {
        UUID id = add("BigBasket", 1_200_00);
        split(id, 800_00, 400_00);
        openExisting(id);
        Screens.waitUntil(() -> view(R.id.parts).isShown());
        view(R.id.duplicate).performClick();
        Screens.settle();
        assertGone(R.id.parts);
        mActivity = Screens.restart();
        assertGone(R.id.parts);
    }

    @Test
    public void deletingAPart_saysThatTheOthersStay() {
        UUID id = add("BigBasket", 1_200_00);
        openExisting(id);
        view(R.id.delete).performClick();
        assertFalse(questionText(android.R.id.message).contains(string(R.string.part_others_stay)));
        question().getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        UUID second = split(id, 800_00, 400_00).get(0);
        openExistingInstead(id);
        Screens.waitUntil(() -> view(R.id.parts).isShown());
        view(R.id.delete).performClick();
        assertTrue(questionText(android.R.id.message).endsWith(string(R.string.part_others_stay)));
        Screens.picture(mActivity, "part_delete");
        Taps.confirm(screen());
        Screens.waitUntil(() -> !(screen() instanceof EditorSheet));
        assertEquals(second, expenses(mTrip).get(0).id);
        Taps.messageButton(mActivity).performClick();
        Await.value(mRepository.getExpenses(mTrip), list -> list.size() == 2);
        assertNotNull(stored(id).expense.splitId);
    }

    // Tight layouts

    @Test
    public void largeFont_andLandscape() {
        UUID id = add("BigBasket", 1_200_00);
        split(id, 800_00, 400_00);
        for (String size : new String[] {Screens.PHONE, Screens.LANDSCAPE}) {
            for (float font : new float[] {1, 2}) {
                Screens.close();
                RuntimeEnvironment.setQualifiers(size);
                RuntimeEnvironment.setFontScale(font);
                if (font == 2) Screens.use(ColourTheme.NAVY, ThemePrefs.Mode.DARK);
                mActivity = Screens.open();
                openExisting(id);
                Screens.waitUntil(() -> view(R.id.parts).isShown());
                Screens.picture(mActivity, "part_in_editor" + (font == 2 ? "_large_dark" : "")
                    + (size.equals(Screens.LANDSCAPE) ? "_landscape" : ""));
                float dp = mActivity.getResources().getDisplayMetrics().density;
                assertTrue(view(R.id.parts).getHeight() >= 48 * dp);
                assertTrue(view(R.id.split).getHeight() >= 48 * dp);
                TextView split = (TextView) view(R.id.split);
                assertEquals("cut off", 0, split.getLayout().getEllipsisCount(0));
            }
        }
    }

    // Helpers

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private ExpenseEditorViewModel model() {
        return new ViewModelProvider(screen()).get(ExpenseEditorViewModel.class);
    }

    private String string(int id, Object... args) {
        return mActivity.getString(id, args);
    }

    private String summary(int parts, String sum) {
        return string(R.string.part_summary, parts, sum);
    }

    private UUID add(String title, long amount) {
        UUID id = UUID.randomUUID();
        assertTrue(Await.<Boolean>result(
            d -> mRepository.addExpense(new Expense(id, mTrip, title, DATE, amount), d)));
        return id;
    }

    /** @return the ids of the new parts */
    private List<UUID> split(UUID id, long first, long second) {
        StoredExpense original = stored(id);
        RowsResult result = Await.result(d -> mRepository.saveRows(RowsData.splitOf(original, null,
            RowsData.row(RowsData.firstPart(original, first)),
            RowsData.row(RowsData.part(original, "Medicine", second))), d));
        assertTrue(result.isSaved());
        return Objects.requireNonNull(result.undo).addedIds;
    }

    private StoredExpense stored(UUID id) {
        return Await.result(d -> mRepository.loadStored(id, d));
    }

    private List<Expense> expenses(UUID group) {
        return Await.value(mRepository.getExpenses(group));
    }

    private void delete(UUID id) {
        Await.<UndoToken>result(d -> mRepository.deleteExpenses(Collections.singletonList(id), d));
    }

    private void saveRate(String currency, String rate) {
        assertTrue(Await.<Boolean>result(d -> mRepository.saveRate(currency, rate, d)));
    }

    private void openGroup() {
        View root = screen().requireView();
        Taps.rowIn(root, R.id.list, "Goa trip").performClick();
        Screens.waitUntil(() -> screen() instanceof ExpensesFragment);
    }

    private void openNew(UUID group) {
        Ui.navigate(screen(), NavGraphDirections.editExpense(group));
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
    }

    private void openExisting(UUID id) {
        Ui.navigate(screen(), NavGraphDirections.editExpense(mTrip).setExpenseId(id));
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
    }

    private void openExistingInstead(UUID id) {
        ((DialogFragment) screen()).dismiss();
        Screens.waitUntil(() -> !(screen() instanceof EditorSheet));
        openExisting(id);
    }

    private ExpenseRowsFragmentArgs waitForSplit() {
        Screens.waitUntil(() -> screen() instanceof ExpenseRowsFragment);
        return ExpenseRowsFragmentArgs.fromBundle(screen().requireArguments());
    }

    private void assertSplitOf(UUID id) {
        ExpenseRowsFragmentArgs args = waitForSplit();
        assertEquals(id, args.getSplit());
        assertEquals(mTrip, args.getGroupId());
        assertNull(args.getStart());
    }

    private void leave() {
        ((DialogFragment) screen()).dismiss();
        Screens.waitUntil(() -> !(screen() instanceof ExpenseRowsFragment));
    }

    private AlertDialog question() {
        return (AlertDialog) Taps.dialogOf(screen()).requireDialog();
    }

    private String questionText(int id) {
        return ((TextView) Objects.requireNonNull(question().findViewById(id))).getText().toString();
    }

    private void pick(int field, String name) {
        view(field).performClick();
        Taps.pick(screen(), name);
    }

    private void chooseCurrency(String code) {
        model().currency().choose(code);
        ExpenseFields fields = ReflectionHelpers.getField(screen(), "mFields");
        fields.currency.show();
        Screens.waitUntil(() -> view(R.id.rate_layout).isShown());
    }

    private List<UUID> addPhotos(int count) throws Exception {
        Application app = ApplicationProvider.getApplicationContext();
        List<Uri> pictures = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            pictures.add(Uri.fromFile(PhotoTests.picture(
                app, "picture" + i + ".jpg", 60, 90, ExifInterface.ORIENTATION_NORMAL)));
        }
        EditedPhotos photos = model().photos();
        photos.add(pictures);
        Screens.waitUntil(() -> !photos.isAdding() && view(R.id.save).isEnabled());
        assertEquals(count, photos.idsToSave().size());
        return photos.idsToSave();
    }

    private static List<UUID> photosIn(SplitStart start) {
        Bundle saved = start.photos;
        List<UUID> ids = new ArrayList<>();
        Arrays.stream(saved.getStringArray("ids")).forEach(id -> ids.add(UUID.fromString(id)));
        return ids;
    }

    private boolean hasFile(UUID photo) {
        return ExpenseRepository.getInstance().photos().file(photo).exists();
    }

    /** Whatever the photo store still had to do is done once this has its turn. */
    private void waitForStore() {
        Await.<Bitmap>result(
            d -> ExpenseRepository.getInstance().photos().load(UUID.randomUUID(), 1, d));
        Screens.settle();
    }

    private View view(int id) {
        return screen().requireView().findViewById(id);
    }

    private String text(int id) {
        return Screens.textOf(view(id));
    }

    private void type(int field, String text) {
        ((TextView) view(field)).setText(text);
        Screens.settle();
    }

    private void assertVisible(int id) {
        Screens.settle();
        assertEquals(View.VISIBLE, view(id).getVisibility());
    }

    private void assertGone(int id) {
        Screens.settle();
        assertEquals(View.GONE, view(id).getVisibility());
    }
}
