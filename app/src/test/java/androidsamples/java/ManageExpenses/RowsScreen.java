package androidsamples.java.ManageExpenses;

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

/** For tests: what a user sees and does on the screen that adds several expenses. */
final class RowsScreen {
    private final Application mApp = ApplicationProvider.getApplicationContext();
    MainActivity activity;
    private int mPictures;

    /** Opens the group, and there taps "Add several". */
    @NonNull
    static RowsScreen open(@NonNull MainActivity activity, @NonNull UUID group,
                           @NonNull String name) {
        Ui.navigate(Screens.screen(activity), GroupsFragmentDirections.openGroup(group, name));
        Screens.settle();
        RowsScreen screen = new RowsScreen();
        screen.activity = activity;
        screen.tapAddSeveral();
        Screens.waitUntil(() -> screen.view(R.id.date).isEnabled() && screen.draft().rates() != null);
        return screen;
    }

    void tapAddSeveral() {
        assertTrue(((Toolbar) activity.findViewById(R.id.toolbar)).getMenu()
            .performIdentifierAction(R.id.add_several, 0));
        Screens.settle();
    }

    @NonNull
    ExpenseRowsFragment fragment() {
        return (ExpenseRowsFragment) Screens.screen(activity);
    }

    boolean isClosed() {
        return !(Screens.screen(activity) instanceof ExpenseRowsFragment);
    }

    void waitUntilClosed() {
        Screens.waitUntil(this::isClosed);
    }

    @NonNull
    ExpenseRowsViewModel viewModel() {
        return new ViewModelProvider(fragment()).get(ExpenseRowsViewModel.class);
    }

    @NonNull
    RowsDraft draft() {
        return viewModel().draft;
    }

    /** In the open row if there are more with this id. */
    @NonNull
    <T extends View> T view(@IdRes int id) {
        View root = fragment().requireView();
        T inRow = root.findViewById(R.id.open_row).findViewById(id);
        return inRow != null ? inRow : Objects.requireNonNull(root.findViewById(id));
    }

    boolean isShown(@IdRes int id) {
        View view = view(id);
        while (view != null) {
            if (view.getVisibility() != View.VISIBLE) return false;
            view = view.getParent() instanceof View ? (View) view.getParent() : null;
        }
        return true;
    }

    @NonNull
    String text(@IdRes int id) {
        return Screens.textOf(view(id));
    }

    void tap(@IdRes int id) {
        assertTrue(view(id).isEnabled());
        assertTrue(view(id).performClick());
        Screens.settle();
    }

    void type(@IdRes int id, @NonNull String text) {
        ((EditText) view(id)).setText(text);
        ((EditText) view(id)).setSelection(((EditText) view(id)).length());
        Screens.settle();
    }

    /** Types an expense into the open row. */
    void type(@NonNull String title, @NonNull String amount) {
        type(R.id.title, title);
        type(R.id.amount, amount);
    }

    /** The same in a new row. */
    void add(@NonNull String title, @NonNull String amount) {
        tap(R.id.add_row);
        type(title, amount);
    }

    /** Presses the key at the lower end of the keyboard. */
    void pressKey(@IdRes int field) {
        TextView view = view(field);
        view.onEditorAction(keyOf(field));
        Screens.settle();
    }

    /** What that key does. */
    int keyOf(@IdRes int field) {
        return ((TextView) view(field)).getImeOptions() & EditorInfo.IME_MASK_ACTION;
    }

    /** A closed row, counted from 1. */
    @NonNull
    View closed(int number) {
        View row = fragment().requireView().<android.view.ViewGroup>findViewById(R.id.rows)
            .getChildAt(number - 1);
        assertNotNull(row.findViewById(R.id.closed_title));
        return row;
    }

    @NonNull
    String closedText(int number, @IdRes int id) {
        TextView view = closed(number).findViewById(id);
        return view.getVisibility() == View.VISIBLE ? view.getText().toString() : "";
    }

    void openRow(int number) {
        assertTrue(closed(number).performClick());
        Screens.settle();
    }

    void recreate() {
        activity = Screens.recreate();
        Screens.settle();
    }

    void restart() {
        activity = Screens.restart();
        Screens.waitUntil(() -> isClosed() || draft().rates() != null);
    }

    /** @param height in dp, 0 to close it */
    void showKeyboard(int height) {
        showKeyboard(fragment(), height);
    }

    /** The same in another sheet. */
    static void showKeyboard(@NonNull EditorSheet screen, int height) {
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
    static void prepareCamera() {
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
    Uri picture() {
        try {
            return Uri.fromFile(PhotoTests.picture(mApp, "rows" + mPictures++ + ".jpg", 300, 450,
                ExifInterface.ORIENTATION_NORMAL));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** What the app has just opened: the camera or the picker. */
    @NonNull
    ShadowActivity.IntentForResult nextIntent() {
        Screens.settle();
        ShadowActivity.IntentForResult intent =
            shadowOf(activity).getNextStartedActivityForResult();
        assertNotNull(intent);
        return intent;
    }

    void answer(@NonNull ShadowActivity.IntentForResult opened, int result, Intent data) {
        // Also when the activity is not the one that asked, because Android has closed that one.
        shadowOf(activity).internalCallDispatchActivityResult(
            null, opened.requestCode, result, data);
        Screens.settle();
    }

    /** The camera app writes a picture to the file that it was given. */
    void takePicture(@NonNull ShadowActivity.IntentForResult camera) {
        Uri file = camera.intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT);
        try (InputStream in = Files.newInputStream(new File(picture().getPath()).toPath());
             OutputStream out = mApp.getContentResolver().openOutputStream(file)) {
            in.transferTo(out);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** Answers the open picker with pictures. */
    void pick(@NonNull Uri... pictures) {
        ShadowActivity.IntentForResult picker = nextIntent();
        Intent data = new Intent().setData(pictures[0]);
        ClipData clip = ClipData.newRawUri(null, pictures[0]);
        for (int i = 1; i < pictures.length; i++) clip.addItem(new ClipData.Item(pictures[i]));
        data.setClipData(clip);
        answer(picker, Activity.RESULT_OK, data);
    }

    void waitForPhotos() {
        Screens.waitUntil(() -> !draft().isAddingPhotos());
    }

    /** Adds as many photos to the open row, from the picker. */
    void addPhotos(int count) {
        tap(R.id.add_photo);
        Taps.choose(fragment(), 1);
        Uri[] pictures = new Uri[count];
        for (int i = 0; i < count; i++) pictures[i] = picture();
        pick(pictures);
        waitForPhotos();
    }

    /** Adds the receipt, from the picker. */
    void addReceipt() {
        tap(R.id.add_receipt);
        Taps.choose(fragment(), 1);
        pick(picture());
        waitForPhotos();
    }

    /** A part of a photo in the strip of the open row, counted from 1. */
    @NonNull
    <T extends View> T inStrip(int number, @IdRes int id) {
        RecyclerView strip = view(R.id.photos);
        Screens.waitUntil(() -> strip.findViewHolderForAdapterPosition(number - 1) != null);
        return Objects.requireNonNull(
            strip.findViewHolderForAdapterPosition(number - 1)).itemView.findViewById(id);
    }

    // What is stored

    @NonNull
    static List<Expense> stored(@NonNull UUID group) {
        return Await.value(ExpenseRepository.getInstance().getExpenses(group));
    }

    @NonNull
    static List<UUID> photosOf(@NonNull UUID expense) {
        return Await.<StoredExpense>result(
            done -> ExpenseRepository.getInstance().loadStored(expense, done)).photoIds;
    }

    static void assertStored(@NonNull UUID group, @NonNull String... titles) {
        List<Expense> expenses = stored(group);
        StringBuilder found = new StringBuilder();
        for (Expense expense : expenses) found.append(expense.title).append('\n');
        assertEquals(String.join("\n", titles), found.toString().trim());
    }
}
