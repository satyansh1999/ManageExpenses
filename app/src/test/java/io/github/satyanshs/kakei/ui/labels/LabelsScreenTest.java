package io.github.satyanshs.kakei.ui.labels;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.satyanshs.kakei.MainActivity;
import io.github.satyanshs.kakei.NavGraphDirections;
import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.database.BuiltInLabels;
import io.github.satyanshs.kakei.data.database.ExpenseDatabase;
import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.data.repository.LabelResult;
import io.github.satyanshs.kakei.data.repository.UndoToken;
import io.github.satyanshs.kakei.testing.Await;
import io.github.satyanshs.kakei.testing.Screens;
import io.github.satyanshs.kakei.testing.Taps;
import io.github.satyanshs.kakei.ui.common.Ui;

/** The screens for categories and types. */
@RunWith(AndroidJUnit4.class)
public class LabelsScreenTest {
    @Rule public final Screens screens = new Screens();

    private MainActivity mActivity;

    @Before
    public void openSettings() {
        mActivity = Screens.open();
        Ui.navigate(Screens.screen(mActivity), NavGraphDirections.openSettings());
        Screens.settle();
    }

    @Test
    public void addingACategory_onceDespiteADoubleTap() {
        open(R.id.categories, 12);
        mActivity.findViewById(R.id.add).performClick();
        mActivity.findViewById(R.id.add).performClick();
        assertEquals("New category", text(R.id.heading));
        assertEquals(View.GONE, view(R.id.delete).getVisibility());
        name().setText("  Pets ");
        choose(R.id.icons, "Paw");
        choose(R.id.colours, "Pink");
        assertEquals("Icon: Paw", text(R.id.icon_label));
        assertEquals("Colour: Pink", text(R.id.colour_label));
        assertTrue(this.<MaterialSwitch>view(R.id.flexible).isChecked());
        view(R.id.flexible).performClick();
        chooseUsualType(2);
        assertEquals("Usual type: Want", text(R.id.usual_type));
        view(R.id.save).performClick();
        view(R.id.save).performClick();
        waitForRows(13);
        Category pets = categories().get(12);
        assertEquals(new Category(
            pets.id, "Pets", "pet", "pink", BuiltInLabels.WANT, 12, false), pets);
        assertEquals("the sheet has closed", R.id.labels, destination());
    }

    @Test
    public void editingACategory_survivesRotation() {
        open(R.id.categories, 12);
        rowAt(3).performClick();
        waitUntilReady();
        assertEquals("Edit category", text(R.id.heading));
        assertEquals("Rent", name().getText().toString());
        assertEquals("Colour: Brown", text(R.id.colour_label));
        name().setText("Home");
        choose(R.id.icons, "Bank");
        choose(R.id.colours, "Red");
        assertFalse("as it is stored", this.<MaterialSwitch>view(R.id.flexible).isChecked());
        chooseUsualType(0);
        view(R.id.usual_type).performClick();
        view(R.id.usual_type).performClick();
        mActivity = Screens.recreate();
        waitUntilReady();
        assertEquals("one question", 1, childDialogs());
        ((DialogFragment) sheet().getChildFragmentManager().getFragments().get(0)).dismiss();
        assertEquals("Home", name().getText().toString());
        assertEquals("Icon: Bank", text(R.id.icon_label));
        assertEquals("Colour: Red", text(R.id.colour_label));
        assertEquals("Usual type: Not set", text(R.id.usual_type));
        view(R.id.save).performClick();
        Screens.waitUntil(() -> destination() == R.id.labels);
        Category old = BuiltInLabels.CATEGORIES.get(3);
        assertEquals(new Category(old.id, "Home", "bank", "red", null, 3, false), categories().get(3));
        // The list follows the database a moment later.
        Screens.waitUntil(() -> "Usual type: Not set".contentEquals(
            rowAt(3).<TextView>findViewById(R.id.detail).getText()));
    }

    @Test
    public void dragging_changesTheOrder_andACancelledOneDoesNot() {
        open(R.id.categories, 12);
        drag(2, -2, MotionEvent.ACTION_UP);
        Screens.waitUntil(() -> "Travel".equals(categories().get(0).name));
        assertEquals("Food", categories().get(1).name);
        assertEquals("Travel", nameAt(0));
        drag(0, 1, MotionEvent.ACTION_CANCEL);
        assertEquals("Travel", nameAt(0));
        assertEquals("Travel", categories().get(0).name);
        // Without a finger, and faster than the database.
        assertFalse(rowAt(0).performAccessibilityAction(R.id.move_up, null));
        rowAt(0).performAccessibilityAction(R.id.move_down, null);
        Screens.settle();
        rowAt(1).performAccessibilityAction(R.id.move_down, null);
        Screens.waitUntil(() -> "Travel".equals(categories().get(2).name));
        Screens.settle();
        assertEquals("Travel", nameAt(2));
        rowAt(2).performClick();
        waitUntilReady();
        assertEquals("Travel", name().getText().toString());
    }

    @Test
    public void types_canBeMovedToo() {
        open(R.id.types, 3);
        rowAt(1).performAccessibilityAction(R.id.move_up, null);
        Screens.waitUntil(() -> "Want".equals(types().get(0).name));
    }

    private String nameAt(int position) {
        return rowAt(position).<TextView>findViewById(R.id.name).getText().toString();
    }

    /** Drags a row by its handle over so many others. */
    private void drag(int position, int places, int end) {
        RecyclerView list = mActivity.findViewById(R.id.list);
        // As on a phone: only when it is drawn, the list forgets the row that was dropped before.
        list.draw(new Canvas(Bitmap.createBitmap(9, 9, Bitmap.Config.ARGB_8888)));
        View row = rowAt(position);
        float x = row.getLeft() + row.findViewById(R.id.handle).getWidth() / 2f;
        float y = row.getTop() + row.getHeight() / 2f;
        float step = Integer.signum(places) * row.getHeight() / 8f;
        long down = SystemClock.uptimeMillis();
        touch(list, down, MotionEvent.ACTION_DOWN, x, y);
        for (int i = 0; i < Math.abs(places) * 10; i++) {
            touch(list, down, MotionEvent.ACTION_MOVE, x, y += step);
        }
        touch(list, down, end, x, y);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        Screens.settle();
    }

    private static void touch(View list, long down, int action, float x, float y) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
        MotionEvent event = MotionEvent.obtain(
            down, SystemClock.uptimeMillis(), action, x, y, 0);
        list.dispatchTouchEvent(event);
        event.recycle();
        Screens.settle();
    }

    @Test
    public void namesAreChecked_andTheSheetStaysOpen() {
        open(R.id.categories, 12);
        rowAt(0).performClick();
        waitUntilReady();
        saveWithError("  ", "Enter a name");
        saveWithError("gROCERIES", "There is already a category with this name");
        saveWithError(new String(new char[51]).replace('\0', 'x'), "Use at most 50 characters");
        name().setText("FOOD"); // only other capitals of its own name
        assertNull(nameLayout().getError());
        view(R.id.save).performClick();
        Screens.waitUntil(() -> destination() == R.id.labels);
        assertEquals("FOOD", categories().get(0).name);
    }

    private void saveWithError(String name, String error) {
        name().setText(name);
        view(R.id.save).performClick();
        Screens.waitUntil(() -> nameLayout().getError() != null);
        assertEquals(error, nameLayout().getError().toString());
        assertTrue(view(R.id.save).isEnabled());
    }

    @Test
    public void aLongImportedName_doesNotPreventOtherChanges() {
        String name = new String(new char[80]).replace('\0', 'x');
        Await.<LabelResult>result(callback ->
            ExpenseRepository.getInstance().addType(name, "blue", callback));
        open(R.id.types, 4);
        rowAt(3).performClick();
        waitUntilReady();
        choose(R.id.colours, "Green");
        view(R.id.save).performClick();
        Screens.waitUntil(() -> destination() == R.id.labels);
        assertEquals("green", types().get(3).colour);
        assertEquals(name, types().get(3).name);
    }

    @Test
    public void deletingACategory_asksAndSaysHowManyExpensesItAffects() {
        UUID food = BuiltInLabels.CATEGORIES.get(0).id;
        UUID group = Screens.addGroup("Goa trip");
        for (int i = 0; i < 3; i++) {
            Expense expense = new Expense(UUID.randomUUID(), group, "Lunch",
                LocalDateTime.of(2026, 3, 1, 10, i), 100, food, null);
            Await.<Boolean>result(callback ->
                ExpenseRepository.getInstance().addExpense(expense, callback));
        }
        open(R.id.categories, 12);
        rowAt(0).performClick();
        waitUntilReady();
        view(R.id.delete).performClick();
        view(R.id.delete).performClick();
        Screens.waitUntil(() -> childDialogs() == 1);
        AlertDialog question = question();
        assertEquals("3 expenses use it and will be “Not set”. This cannot be undone.",
            question.<TextView>findViewById(android.R.id.message).getText().toString());
        question.getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        Screens.settle();
        assertEquals(12, categories().size());

        view(R.id.delete).performClick();
        Screens.waitUntil(() -> childDialogs() == 1);
        mActivity = Screens.recreate();
        question().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        waitForRows(11);
        assertEquals(R.id.labels, destination());
        for (Expense expense : Await.value(
            ExpenseRepository.getInstance().getExpenses(group), list -> list.size() == 3)) {
            assertNull(expense.categoryId);
        }
    }

    @Test
    public void deletingALabel_countsTheTrashToo() {
        ExpenseRepository repository = ExpenseRepository.getInstance();
        UUID group = Screens.addGroup("Goa trip");
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Expense expense = new Expense(UUID.randomUUID(), group, "Lunch",
                LocalDateTime.of(2026, 3, 1, 10, i), 100, null, BuiltInLabels.NEED);
            ids.add(expense.id);
            Await.<Boolean>result(callback -> repository.addExpense(expense, callback));
        }
        Await.<UndoToken>result(c -> repository.deleteExpenses(ids.subList(0, 3), c));
        open(R.id.types, 3);
        rowAt(0).performClick();
        waitUntilReady();
        view(R.id.delete).performClick();
        Screens.waitUntil(() -> childDialogs() == 1);
        String rest = " 6 categories will no longer have a usual type. This cannot be undone.";
        assertEquals("1 expense, and 3 in the trash, use it and will be “Not set”." + rest,
            question().<TextView>findViewById(android.R.id.message).getText().toString());
        question().getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        Screens.settle();

        Await.<UndoToken>result(c -> repository.deleteGroup(group, c));
        view(R.id.delete).performClick();
        Screens.waitUntil(() -> childDialogs() == 1);
        assertEquals("4 expenses in the trash use it and will be “Not set”." + rest,
            question().<TextView>findViewById(android.R.id.message).getText().toString());
    }

    @Test
    public void types_canBeAddedAndDeleted() {
        open(R.id.types, 3);
        mActivity.findViewById(R.id.add).performClick();
        assertEquals("New type", text(R.id.heading));
        assertFalse(view(R.id.icons).isShown() || view(R.id.usual_type).isShown());
        name().setText("Luxury");
        choose(R.id.colours, "Purple");
        view(R.id.save).performClick();
        waitForRows(4);
        assertEquals("purple", types().get(3).colour);

        rowAt(0).performClick();
        waitUntilReady();
        saveWithError("LUXURY", "There is already a type with this name");
        view(R.id.delete).performClick();
        Screens.waitUntil(() -> childDialogs() == 1);
        assertEquals("No expense uses it. 6 categories will no longer have a usual type. "
                + "This cannot be undone.",
            question().<TextView>findViewById(android.R.id.message).getText().toString());
        question().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        waitForRows(3);
        assertEquals("Want", types().get(0).name);
        assertNull(categories().get(0).usualTypeId);
    }

    @Test
    public void deletedWhileTheSheetIsOpen_closesIt() {
        open(R.id.types, 3);
        rowAt(1).performClick();
        waitUntilReady();
        ExpenseRepository.getInstance().deleteType(BuiltInLabels.WANT, count -> {});
        Screens.waitUntil(() -> destination() == R.id.labels);
    }

    @Test
    public void aFailedChange_leavesTheSheetOpenAndUsable() {
        Screens.close();
        Context context = ApplicationProvider.getApplicationContext();
        ExpenseDatabase database = ExpenseDatabase.builder(context, null)
            .allowMainThreadQueries().build();
        ExpenseRepository.setInstance(
            new ExpenseRepository(context, database, LocalDateTime::now));
        openSettings();
        open(R.id.types, 3);
        for (String change : new String[] {"UPDATE", "DELETE"}) {
            database.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER fail_" + change
                + " BEFORE " + change + " ON spend_types BEGIN SELECT RAISE(ABORT, 'test'); END");
        }
        rowAt(0).performClick();
        waitUntilReady();
        name().setText("Must");
        View save = view(R.id.save); // looking for it later would let the change finish
        save.performClick();
        assertFalse(save.isEnabled());
        waitUntilReady();
        view(R.id.delete).performClick();
        Screens.waitUntil(() -> childDialogs() == 1);
        Ui.dismissMessage(mActivity);
        Screens.waitUntil(() -> message() == null);
        question().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Screens.waitUntil(() -> message() != null);
        assertTrue(view(R.id.delete).isEnabled());
        assertEquals("Must", name().getText().toString());
        assertEquals(BuiltInLabels.TYPES, types());
    }

    @Test
    public void emptyList_saysWhatToDo() {
        for (SpendType type : BuiltInLabels.TYPES) {
            Await.<Integer>result(callback ->
                ExpenseRepository.getInstance().deleteType(type.id, callback));
        }
        mActivity.findViewById(R.id.types).performClick();
        Screens.settle();
        Screens.waitUntil(() -> mActivity.findViewById(R.id.empty).isShown());
        assertEquals("New type",
            mActivity.findViewById(R.id.add).getContentDescription().toString());
    }

    @Test
    public void picturesAreRadioButtonsWithNames() {
        open(R.id.types, 3);
        rowAt(0).performClick();
        waitUntilReady();
        View blue = choice(R.id.colours, "Blue");
        AccessibilityNodeInfo info = blue.createAccessibilityNodeInfo();
        assertEquals("android.widget.RadioButton", info.getClassName().toString());
        assertTrue(info.isCheckable() && info.isChecked() && info.isClickable());
        assertFalse(choice(R.id.colours, "Red").createAccessibilityNodeInfo().isChecked());
        float dp = blue.getResources().getDisplayMetrics().density;
        assertTrue(blue.getWidth() >= 48 * dp && blue.getHeight() >= 48 * dp);
    }

    // Helpers

    private void open(int settingsRow, int count) {
        mActivity.findViewById(settingsRow).performClick();
        mActivity.findViewById(settingsRow).performClick();
        waitForRows(count);
    }

    private void waitForRows(int count) {
        Screens.waitUntil(() -> {
            RecyclerView list = mActivity.findViewById(R.id.list);
            return list != null && list.getAdapter().getItemCount() == count
                && list.findViewHolderForAdapterPosition(0) != null
                && destination() == R.id.labels;
        });
    }

    private View rowAt(int position) {
        RecyclerView list = mActivity.findViewById(R.id.list);
        return list.findViewHolderForAdapterPosition(position).itemView;
    }

    private int destination() {
        return Screens.navigation(mActivity).getCurrentDestination().getId();
    }

    private DialogFragment sheet() {
        return (DialogFragment) Screens.screen(mActivity);
    }

    private <T extends View> T view(int id) {
        return sheet().requireView().findViewById(id);
    }

    private String text(int id) {
        return this.<TextView>view(id).getText().toString();
    }

    private EditText name() {
        return view(R.id.name);
    }

    private TextInputLayout nameLayout() {
        return view(R.id.name_layout);
    }

    /** What exists already is first loaded from the database. */
    private void waitUntilReady() {
        Screens.waitUntil(() -> view(R.id.save).isEnabled());
    }

    private View choice(int grid, String name) {
        ViewGroup choices = view(grid);
        for (int i = 0; i < choices.getChildCount(); i++) {
            if (name.equals(choices.getChildAt(i).getContentDescription().toString())) {
                return choices.getChildAt(i);
            }
        }
        throw new AssertionError("No " + name);
    }

    private void choose(int grid, String name) {
        choice(grid, name).performClick();
        assertTrue(choice(grid, name).isSelected());
    }

    private void chooseUsualType(int index) {
        Taps.choose(Screens.screen(mActivity), view(R.id.usual_type), index);
    }

    private TextView message() {
        return Taps.snackbar(mActivity);
    }

    private int childDialogs() {
        return sheet().getChildFragmentManager().getFragments().size();
    }

    private AlertDialog question() {
        Screens.settle();
        return (AlertDialog) ((DialogFragment)
            sheet().getChildFragmentManager().getFragments().get(0)).requireDialog();
    }

    private static List<Category> categories() {
        return Await.value(ExpenseRepository.getInstance().getCategories());
    }

    private static List<SpendType> types() {
        return Await.value(ExpenseRepository.getInstance().getTypes());
    }
}
