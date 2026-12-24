package androidsamples.java.ManageExpenses.testing;

import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcel;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.test.core.app.ApplicationProvider;

import org.junit.rules.ExternalResource;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowChoreographer;
import org.robolectric.shadows.ShadowSystemClock;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.ui.motion.Entrance;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * For tests that open the real screens on the computer, with Robolectric. Every test starts with an
 * empty database, a phone in portrait, light mode, the normal font and Navy:
 * <pre>
 * {@literal @}RunWith(AndroidJUnit4.class)
 * {@literal @}GraphicsMode(GraphicsMode.Mode.NATIVE) // only for pictures
 * public class SomeTest {
 *     {@literal @}Rule public final Screens screens = new Screens();
 * </pre>
 * {@link #picture} saves what a screen looks like in {@code app/build/screens}.
 */
public final class Screens extends ExternalResource {
    /**
     * What a field says. A chip shows only its value; what it is, is in its description: "Group: Trip".
     * Of a date only the date.
     */
    public static String textOf(android.view.View field) {
        CharSequence description = field.getContentDescription();
        if (field instanceof com.google.android.material.button.MaterialButton && description != null) {
            return description.toString().replaceFirst("^Date: ", "");
        }
        return ((android.widget.TextView) field).getText().toString();
    }

    public static final String PHONE = "w360dp-h740dp-port-xhdpi";
    /** The same phone on its side. */
    public static final String LANDSCAPE = "w740dp-h360dp-land-xhdpi";

    /** In milliseconds. */
    private static final int FRAME = 16;
    private static final int STATUS_BAR = 24;
    private static final int NAVIGATION_BAR = 24;

    private static ActivityController<MainActivity> sOpen;

    @Override
    protected void before() {
        RuntimeEnvironment.setQualifiers(PHONE);
        RuntimeEnvironment.setFontScale(1);
        Entrance.forgetAll();
        Application app = ApplicationProvider.getApplicationContext();
        forgetActivitiesOfOtherTests();
        // Every test has its own files, but the repository of the test before may still be there.
        ExpenseRepository.setInstance(null);
        ExpenseRepository.init(app);
        AutoBackup.init(app); // uses the repository
        use(ColourTheme.NAVY, ThemePrefs.Mode.LIGHT);
    }

    /**
     * AppCompat remembers every activity that was not closed, for example by a test of the app lock,
     * and creates all of them again when the mode changes. Theirs belong to a main thread that no
     * longer exists, so that fails, now and then, depending on the garbage collector.
     */
    private static void forgetActivitiesOfOtherTests() {
        ReflectionHelpers.<Collection<?>>getStaticField(
            AppCompatDelegate.class, "sActivityDelegates").clear();
    }

    /** An activity left open would react to the changes of the next test. */
    @Override
    protected void after() {
        close();
        setFrames(false);
        setAnimations(true);
    }

    /**
     * For a test that looks at a movement while it lasts; {@link #pass} then lets the time pass. In
     * all others each frame moves the clock itself, so a movement is over when {@link #settle} is.
     */
    public static void watchFrames() {
        setFrames(true);
    }

    private static void setFrames(boolean slow) {
        ShadowChoreographer.setPaused(slow);
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(slow ? FRAME : 1));
    }

    /** As with "Remove animations" in the settings of the phone if false. */
    public static void setAnimations(boolean on) {
        ReflectionHelpers.callStaticMethod(ValueAnimator.class, "setDurationScale",
            ReflectionHelpers.ClassParameter.from(float.class, on ? 1f : 0f));
    }

    /** Lets time pass, frame by frame. */
    public static void pass(int millis) {
        for (int passed = 0; passed < millis; passed += FRAME) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME));
        }
    }

    public static void close() {
        if (sOpen != null) sOpen.close();
        sOpen = null;
    }

    /** Call before {@link #open}. */
    public static void use(@NonNull ColourTheme theme, @NonNull ThemePrefs.Mode mode) {
        ThemePrefs.setColourTheme(ApplicationProvider.getApplicationContext(), theme);
        ThemePrefs.setMode(ApplicationProvider.getApplicationContext(), mode);
        forgetColoursOfOtherThemes();
        // On a phone the app is dark from the start. AppCompat does not do that in Robolectric,
        // unless the phone is dark as well.
        RuntimeEnvironment.setQualifiers(mode == ThemePrefs.Mode.DARK ? "+night" : "+notnight");
    }

    /**
     * AndroidX remembers colours for each Resources object. On a phone every activity has its own; in
     * Robolectric all share one. So a dark screen could get the background of a button from the light
     * one before it, with a contrast of 1.16, unless the garbage collector had come in between.
     */
    private static void forgetColoursOfOtherThemes() {
        ReflectionHelpers.<Map<?, ?>>getStaticField(
            ResourcesCompat.class, "sColorStateCaches").clear();
    }

    /**
     * Opens the app, with a status bar and a navigation bar. One that is still open is closed first:
     * it would stay in memory until the last test of the process.
     */
    @NonNull
    public static MainActivity open() {
        close();
        sOpen = Robolectric.buildActivity(MainActivity.class).setup();
        showBars(sOpen.get(), 0);
        return sOpen.get();
    }

    /** The app as it is now: a change of the theme creates the activity again. */
    @NonNull
    public static MainActivity current() {
        settle();
        return sOpen.get();
    }

    /** Does what a rotation does. The view models stay. */
    @NonNull
    public static MainActivity recreate() {
        // Robolectric needs a frame for the new activity. In the middle of a movement one is due
        // already, and only a later time makes it come.
        if (ShadowChoreographer.isPaused()) {
            new Handler(Looper.getMainLooper()).post(
                () -> ShadowSystemClock.advanceBy(Duration.ofMillis(2 * FRAME)));
        }
        sOpen.recreate();
        showBars(sOpen.get(), 0);
        return sOpen.get();
    }

    /**
     * What Android does when it closes the app in the background to get memory, and the user comes
     * back later. Unlike {@link #restart()}, the repository starts again as well.
     */
    @NonNull
    public static MainActivity closeInBackgroundAndReturn() {
        settle();
        sOpen = restart(sOpen, MainActivity.class, () -> {
            Application app = ApplicationProvider.getApplicationContext();
            ExpenseRepository.setInstance(null);
            ExpenseRepository.init(app);
            AutoBackup.init(app);
        });
        return sOpen.get();
    }

    /**
     * The user leaves the app, and Android asks for its state. The process goes on until {@link
     * #restartFrom}.
     */
    @NonNull
    public static Bundle leaveAndSaveState() {
        Bundle state = new Bundle();
        sOpen.pause().stop().saveInstanceState(state);
        return state;
    }

    /** The process has ended, and the user opens the app again. */
    @NonNull
    public static MainActivity restartFrom(@NonNull Bundle state) {
        sOpen.destroy();
        sOpen = Robolectric.buildActivity(MainActivity.class).setup(throughAParcel(state));
        showBars(sOpen.get(), 0);
        return sOpen.get();
    }

    /** As through another process, so that only what can really be stored comes back. */
    private static Bundle throughAParcel(Bundle state) {
        Parcel parcel = Parcel.obtain();
        parcel.writeBundle(state);
        parcel.setDataPosition(0);
        Bundle stored = parcel.readBundle(MainActivity.class.getClassLoader());
        parcel.recycle();
        return stored;
    }

    /** What Android would write to the storage before it closes the app in the background. */
    @NonNull
    public static String savedState() {
        Bundle state = new Bundle();
        sOpen.saveInstanceState(state);
        Parcel parcel = Parcel.obtain();
        try {
            parcel.writeBundle(state);
            byte[] bytes = parcel.marshall();
            // Without the zeros, texts of either encoding can be found in it.
            return new String(bytes, StandardCharsets.ISO_8859_1).replace("\0", "");
        } finally {
            parcel.recycle();
        }
    }

    /** The user leaves the app and comes back. */
    public static void leaveAndReturn(@NonNull Runnable whileAway) {
        sOpen.pause().stop();
        whileAway.run();
        sOpen.restart().start().resume();
        settle();
    }

    /**
     * The user chooses something in the picker that the app has just opened, or nothing.
     *
     * @return what the app asked for
     */
    @NonNull
    public static Intent choose(@Nullable Uri chosen) {
        settle();
        ShadowActivity activity = shadowOf(sOpen.get());
        Intent picker = activity.getNextStartedActivityForResult().intent;
        sOpen.pause().stop().restart().start();
        activity.receiveResult(picker, chosen == null ? Activity.RESULT_CANCELED
            : Activity.RESULT_OK, chosen == null ? null : new Intent().setData(chosen));
        sOpen.resume();
        settle();
        return picker;
    }

    /**
     * What happens when Android closes the app in the background, or only its activity, and the user
     * comes back: nothing is left but the saved state, not even the view models.
     */
    @NonNull
    public static MainActivity restart() {
        sOpen = restart(sOpen, MainActivity.class, () -> {});
        return sOpen.get();
    }

    /** As above, for another activity. */
    @NonNull
    public static <T extends Activity> ActivityController<T> restart(
            @NonNull ActivityController<T> open, @NonNull Class<T> type,
            @NonNull Runnable whileAway) {
        Bundle state = new Bundle();
        open.pause().stop().saveInstanceState(state).destroy();
        whileAway.run();
        ActivityController<T> again = Robolectric.buildActivity(type).setup(throughAParcel(state));
        showBars(again.get(), 0);
        return again;
    }

    /** @param keyboard height in dp; 0 for none */
    public static void showBars(@NonNull Activity activity, int keyboard) {
        float dp = activity.getResources().getDisplayMetrics().density;
        ViewCompat.dispatchApplyWindowInsets(activity.getWindow().getDecorView(),
            new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(),
                    Insets.of(0, Math.round(STATUS_BAR * dp), 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(),
                    Insets.of(0, 0, 0, Math.round(NAVIGATION_BAR * dp)))
                .setInsets(WindowInsetsCompat.Type.ime(),
                    Insets.of(0, 0, 0, Math.round(keyboard * dp)))
                .build());
        settle();
    }

    /** Adds a group and waits until it is there. */
    @NonNull
    public static UUID addGroup(@NonNull String name) {
        GroupResult result = Await.result(callback ->
            ExpenseRepository.getInstance().addCustomGroup(name, null, null, callback));
        // Also waits until the lists know it.
        Await.value(ExpenseRepository.getInstance().getGroup(result.group.id), Objects::nonNull);
        return result.group.id;
    }

    public static void addExpense(@NonNull UUID group, @NonNull String title, @NonNull LocalDateTime date,
                                  long amountMinor) {
        ExpenseRepository.getInstance().addExpense(
            new Expense(UUID.randomUUID(), group, title, date, amountMinor), saved -> {});
    }

    /** Runs what the main thread still has to do. */
    public static void settle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    /** Waits for something that the background thread of the database brings about. */
    public static void waitUntil(@NonNull BooleanSupplier condition) {
        long end = System.nanoTime() + 10_000_000_000L;
        while (true) {
            settle();
            if (condition.getAsBoolean()) return;
            assertTrue("Waited too long", System.nanoTime() < end);
            try {
                Thread.sleep(5);
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        }
    }

    @NonNull
    public static NavController navigation(@NonNull MainActivity activity) {
        return navHost(activity).getNavController();
    }

    /** The screen in front, which may be a sheet. */
    @NonNull
    public static Fragment screen(@NonNull MainActivity activity) {
        settle();
        List<Fragment> fragments = navHost(activity).getChildFragmentManager().getFragments();
        return fragments.get(fragments.size() - 1);
    }

    private static NavHostFragment navHost(MainActivity activity) {
        return (NavHostFragment)
            activity.getSupportFragmentManager().findFragmentById(R.id.nav_host);
    }

    /** Saves the activity, and the dialogs and sheets on top of it. */
    public static void picture(@NonNull FragmentActivity activity, @NonNull String name) {
        settle();
        showBars(activity, 0); // Robolectric takes them away when it lays out the window again
        View window = activity.getWindow().getDecorView();
        Bitmap bitmap = Bitmap.createBitmap(
            window.getWidth(), window.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        window.draw(canvas);
        drawDialogs(activity.getSupportFragmentManager().getFragments(), canvas, bitmap);
        save(bitmap, name);
    }

    private static void drawDialogs(List<Fragment> fragments, Canvas canvas, Bitmap bitmap) {
        for (Fragment fragment : fragments) {
            Dialog dialog = fragment instanceof DialogFragment
                ? ((DialogFragment) fragment).getDialog() : null;
            if (dialog != null && dialog.isShowing() && dialog.getWindow() != null) {
                View window = dialog.getWindow().getDecorView();
                canvas.drawColor(Color.argb(82, 0, 0, 0));
                canvas.save();
                canvas.translate((bitmap.getWidth() - window.getWidth()) / 2f,
                    (bitmap.getHeight() - window.getHeight()) / 2f);
                window.draw(canvas);
                canvas.restore();
            }
            drawDialogs(fragment.getChildFragmentManager().getFragments(), canvas, bitmap);
        }
    }

    /** Lays out a view that is not on a screen. */
    public static void layOut(@NonNull View view, int widthDp) {
        float dp = view.getResources().getDisplayMetrics().density;
        view.measure(View.MeasureSpec.makeMeasureSpec(
            Math.round(widthDp * dp), View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
    }

    /** Saves a view that is not on a screen, laid out in the given width. */
    public static void picture(@NonNull View view, int widthDp, @NonNull String name) {
        layOut(view, widthDp);
        Bitmap bitmap = Bitmap.createBitmap(
            view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        save(bitmap, name);
    }

    private static void save(Bitmap bitmap, String name) {
        File file = new File("build/screens", name + ".png");
        file.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
}
