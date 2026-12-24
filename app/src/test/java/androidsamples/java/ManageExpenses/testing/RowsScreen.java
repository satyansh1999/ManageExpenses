package androidsamples.java.ManageExpenses.testing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.provider.MediaStore;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.exifinterface.media.ExifInterface;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;

import org.robolectric.shadows.ShadowActivity;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.rows.ExpenseRowsFragment;
import androidsamples.java.ManageExpenses.ui.rows.ExpenseRowsViewModel;
import androidsamples.java.ManageExpenses.ui.rows.RowsDraft;

/** For tests: what a user sees and does on the screen that adds several expenses. */
public final class RowsScreen {
    private final Application mApp = ApplicationProvider.getApplicationContext();
    public MainActivity activity;
    private int mPictures;

    /** Opens the group, and there taps "Add several". */
    @NonNull
    public static RowsScreen open(@NonNull MainActivity activity, @NonNull UUID group,
                                  @NonNull String name) {
        Ui.navigate(Screens.screen(activity), GroupsFragmentDirections.openGroup(group, name));
        Screens.settle();
        RowsScreen screen = new RowsScreen();
        screen.activity = activity;
        screen.tapAddSeveral();
        Screens.waitUntil(() -> screen.view(R.id.date).isEnabled() && screen.draft().rates() != null);
        return screen;
    }

    public void tapAddSeveral() {
        assertTrue(((Toolbar) activity.findViewById(R.id.toolbar)).getMenu()
            .performIdentifierAction(R.id.add_several, 0));
        Screens.settle();
    }

    @NonNull
    public ExpenseRowsFragment fragment() {
        return (ExpenseRowsFragment) Screens.screen(activity);
    }

    public boolean isClosed() {
        return !(Screens.screen(activity) instanceof ExpenseRowsFragment);
    }

    public void waitUntilClosed() {
        Screens.waitUntil(this::isClosed);
    }

    @NonNull
    public ExpenseRowsViewModel viewModel() {
        return new ViewModelProvider(fragment()).get(ExpenseRowsViewModel.class);
    }

    @NonNull
    public RowsDraft draft() {
        return viewModel().draft;
    }

    /** In the open row if there are more with this id. */
    @NonNull
    public <T extends View> T view(@IdRes int id) {
        View root = fragment().requireView();
        T inRow = root.findViewById(R.id.open_row).findViewById(id);
        return inRow != null ? inRow : Objects.requireNonNull(root.findViewById(id));
    }

    public boolean isShown(@IdRes int id) {
        View view = view(id);
        while (view != null) {
            if (view.getVisibility() != View.VISIBLE) return false;
            view = view.getParent() instanceof View ? (View) view.getParent() : null;
        }
        return true;
    }

    @NonNull
    public String text(@IdRes int id) {
        return Screens.textOf(view(id));
    }

    public void tap(@IdRes int id) {
        assertTrue(view(id).isEnabled());
        assertTrue(view(id).performClick());
        Screens.settle();
    }

    public void type(@IdRes int id, @NonNull String text) {
        ((EditText) view(id)).setText(text);
        ((EditText) view(id)).setSelection(((EditText) view(id)).length());
        Screens.settle();
    }

    /** Types an expense into the open row. */
    public void type(@NonNull String title, @NonNull String amount) {
        type(R.id.title, title);
        type(R.id.amount, amount);
    }

    /** The same in a new row. */
    public void add(@NonNull String title, @NonNull String amount) {
        tap(R.id.add_row);
        type(title, amount);
    }

    /** Presses the key at the lower end of the keyboard. */
    public void pressKey(@IdRes int field) {
        TextView view = view(field);
        view.onEditorAction(keyOf(field));
        Screens.settle();
    }

    /** What that key does. */
    public int keyOf(@IdRes int field) {
        return ((TextView) view(field)).getImeOptions() & EditorInfo.IME_MASK_ACTION;
    }

    /** A closed row, counted from 1. */
    @NonNull
    public View closed(int number) {
        View row = fragment().requireView().<android.view.ViewGroup>findViewById(R.id.rows)
            .getChildAt(number - 1);
        assertNotNull(row.findViewById(R.id.closed_title));
        return row;
    }

    @NonNull
    public String closedText(int number, @IdRes int id) {
        TextView view = closed(number).findViewById(id);
        return view.getVisibility() == View.VISIBLE ? view.getText().toString() : "";
    }

    public void openRow(int number) {
        assertTrue(closed(number).performClick());
        Screens.settle();
    }

    public void recreate() {
        activity = Screens.recreate();
        Screens.settle();
    }

    public void restart() {
        activity = Screens.restart();
        Screens.waitUntil(() -> isClosed() || draft().rates() != null);
    }

    /** @param height in dp, 0 to close it */
    public void showKeyboard(int height) {
        showKeyboard(fragment(), height);
    }

    /** The same in another sheet. */
    public static void showKeyboard(@NonNull EditorSheet screen, int height) {
        float dp = screen.getResources().getDisplayMetrics().density;
        // As in RowsSheet.
        WindowInsetsCompat bars = new WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(),
                Insets.of(0, Math.round(24 * dp), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(),
                Insets.of(0, 0, 0, Math.round((height == 0 ? 24 : height) * dp)))
            .setInsets(WindowInsetsCompat.Type.ime(),
                Insets.of(0, 0, 0, Math.round(height * dp))).build();
        View window = Objects.requireNonNull(screen.requireDialog().getWindow()).getDecorView();
        ViewCompat.dispatchApplyWindowInsets(window, bars);
        // What a view gets that asks for them later.
        ReflectionHelpers.setField(
            window.getRootView().getParent(), "mLastWindowInsets", bars.toWindowInsets());
        Object callback = ReflectionHelpers.getField(screen.requireDialog(), "edgeToEdgeCallback");
        ReflectionHelpers.setField(callback, "insetsCompat", bars);
        screen.requireDialog().findViewById(com.google.android.material.R.id.design_bottom_sheet)
            .requestLayout();
        Screens.settle();
        Screens.settle();
    }

    // Photos

    /** Call this before the app opens. */
    public static void prepareCamera() {
        // It remembers the directories of the test before.
        ReflectionHelpers.<Map<?, ?>>getStaticField(FileProvider.class, "sCache").clear();
        Application app = ApplicationProvider.getApplicationContext();
        ComponentName camera = new ComponentName("camera", "camera.Main");
        shadowOf(app.getPackageManager()).addActivityIfNotPresent(camera);
        IntentFilter filter = new IntentFilter(MediaStore.ACTION_IMAGE_CAPTURE);
        filter.addCategory(Intent.CATEGORY_DEFAULT);
        shadowOf(app.getPackageManager()).addIntentFilterForActivity(camera, filter);
    }

    @NonNull
    public Uri picture() {
        try {
            return Uri.fromFile(PhotoTests.picture(mApp, "rows" + mPictures++ + ".jpg", 300, 450,
                ExifInterface.ORIENTATION_NORMAL));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** What the app has just opened: the camera or the picker. */
    @NonNull
    public ShadowActivity.IntentForResult nextIntent() {
        Screens.settle();
        ShadowActivity.IntentForResult intent =
            shadowOf(activity).getNextStartedActivityForResult();
        assertNotNull(intent);
        return intent;
    }

    public void answer(@NonNull ShadowActivity.IntentForResult opened, int result, Intent data) {
        // Also when the activity is not the one that asked, because Android has closed that one.
        shadowOf(activity).internalCallDispatchActivityResult(
            null, opened.requestCode, result, data);
        Screens.settle();
    }

    /** The camera app writes a picture to the file that it was given. */
    public void takePicture(@NonNull ShadowActivity.IntentForResult camera) {
        Uri file = camera.intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT);
        try (InputStream in = Files.newInputStream(new File(picture().getPath()).toPath());
             OutputStream out = mApp.getContentResolver().openOutputStream(file)) {
            in.transferTo(out);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** Answers the open picker with pictures. */
    public void pick(@NonNull Uri... pictures) {
        ShadowActivity.IntentForResult picker = nextIntent();
        Intent data = new Intent().setData(pictures[0]);
        ClipData clip = ClipData.newRawUri(null, pictures[0]);
        for (int i = 1; i < pictures.length; i++) clip.addItem(new ClipData.Item(pictures[i]));
        data.setClipData(clip);
        answer(picker, Activity.RESULT_OK, data);
    }

    public void waitForPhotos() {
        Screens.waitUntil(() -> !draft().isAddingPhotos());
    }

    /** Adds as many photos to the open row, from the picker. */
    public void addPhotos(int count) {
        tap(R.id.add_photo);
        Taps.choose(fragment(), 1);
        Uri[] pictures = new Uri[count];
        for (int i = 0; i < count; i++) pictures[i] = picture();
        pick(pictures);
        waitForPhotos();
    }

    /** Adds the receipt, from the picker. */
    public void addReceipt() {
        tap(R.id.add_receipt);
        Taps.choose(fragment(), 1);
        pick(picture());
        waitForPhotos();
    }

    /** A part of a photo in the strip of the open row, counted from 1. */
    @NonNull
    public <T extends View> T inStrip(int number, @IdRes int id) {
        RecyclerView strip = view(R.id.photos);
        Screens.waitUntil(() -> strip.findViewHolderForAdapterPosition(number - 1) != null);
        return Objects.requireNonNull(
            strip.findViewHolderForAdapterPosition(number - 1)).itemView.findViewById(id);
    }

    // What is stored

    @NonNull
    public static List<Expense> stored(@NonNull UUID group) {
        return Await.value(ExpenseRepository.getInstance().getExpenses(group));
    }

    @NonNull
    public static List<UUID> photosOf(@NonNull UUID expense) {
        return Await.<StoredExpense>result(
            done -> ExpenseRepository.getInstance().loadStored(expense, done)).photoIds;
    }

    public static void assertStored(@NonNull UUID group, @NonNull String... titles) {
        List<Expense> expenses = stored(group);
        StringBuilder found = new StringBuilder();
        for (Expense expense : expenses) found.append(expense.title).append('\n');
        assertEquals(String.join("\n", titles), found.toString().trim());
    }
}
