package androidsamples.java.ManageExpenses.testing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.DialogFragment;
import androidx.test.core.app.ApplicationProvider;

import java.util.function.BooleanSupplier;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.lock.CredentialHasher;
import androidsamples.java.ManageExpenses.lock.LockScreenActivity;
import androidsamples.java.ManageExpenses.lock.PinManager;
import androidsamples.java.ManageExpenses.lock.PinPadView;
import androidsamples.java.ManageExpenses.lock.ShowsWhileLocked;

/** What the tests of the app lock share: activities to protect, and the steps of a user. */
public final class LockTests {
    public static final String PIN = "52463";
    public static final String ANSWER = "mr fluffy";

    private LockTests() {}

    /** Any screen of the app. It knows nothing of the lock. */
    public static class PlainActivity extends AppCompatActivity {
        @Override
        protected void onCreate(@Nullable Bundle savedInstanceState) {
            setTheme(R.style.Theme_ManageExpenses);
            super.onCreate(savedInstanceState);
            TextView text = new TextView(this);
            text.setText("Rent 1200");
            setContentView(text);
        }
    }

    public static class QuickAddActivity extends PlainActivity implements ShowsWhileLocked {}

    public static class AmountDialog extends DialogFragment {
        @Override
        public View onCreateView(@NonNull android.view.LayoutInflater inflater,
                                 @Nullable android.view.ViewGroup container,
                                 @Nullable Bundle savedInstanceState) {
            return new TextView(requireContext());
        }
    }

    public static Application app() {
        return ApplicationProvider.getApplicationContext();
    }

    /** Starts the process: everything the lock had in memory is gone, only its storage stays. */
    public static void startProcess(FakeSecurityClock clock) {
        AppLock.init(app(), clock, new CredentialHasher(1));
        for (Class<?> activity : new Class<?>[] {PlainActivity.class, QuickAddActivity.class}) {
            shadowOf(app().getPackageManager())
                .addActivityIfNotPresent(new ComponentName(app(), activity));
        }
    }

    public static void turnOn() {
        AppLock.pins().turnOn(PIN.toCharArray(), "Pet?", ANSWER.toCharArray());
        idle();
    }

    public static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    /** Waits for the thread of the lock. */
    public static void await(BooleanSupplier condition) {
        long end = System.nanoTime() + 10_000_000_000L;
        while (!condition.getAsBoolean()) {
            assertTrue("took too long", System.nanoTime() < end);
            idle();
            Thread.yield();
        }
        idle();
    }

    public static boolean isSecure(Window window) {
        return (window.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0;
    }

    public static boolean isCovered(Activity activity) {
        return activity.findViewById(android.R.id.content).getVisibility() != View.VISIBLE;
    }

    private static final int UNREACHABLE = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;

    /**
     * Nothing of the dialog can be seen or read, and neither a tap nor a key reaches it. It is still
     * open, though: the navigation forgets a dialog whose window is invisible.
     */
    public static void assertCovered(Dialog dialog) {
        assertTrue("closed", dialog.isShowing());
        Window window = dialog.getWindow();
        assertTrue("in screenshots", isSecure(window));
        assertEquals("can be reached", UNREACHABLE, window.getAttributes().flags & UNREACHABLE);
        ViewGroup decor = (ViewGroup) window.getDecorView();
        assertEquals(null, decor.getContentDescription());
        int covered = 0;
        for (int i = 0; i < decor.getChildCount(); i++) {
            View child = decor.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) {
                covered++;
                continue;
            }
            // Only the plain colours behind the bars of the phone.
            assertEquals(View.class, child.getClass());
            assertEquals(null, child.getContentDescription());
        }
        assertTrue("without content", covered > 0);
        assertFalse(window.findViewById(android.R.id.content).isShown());
    }

    /** The dialog is there as if it had never been covered. */
    public static void assertUncovered(Dialog dialog) {
        assertTrue("closed", dialog.isShowing());
        Window window = dialog.getWindow();
        assertEquals("cannot be reached", 0, window.getAttributes().flags & UNREACHABLE);
        assertTrue("covered", window.findViewById(android.R.id.content).isShown());
    }

    /** Whether the activity has just started the lock screen. */
    public static boolean opensLockScreen(Activity activity) {
        Intent intent = shadowOf(activity).getNextStartedActivity();
        return intent != null
            && LockScreenActivity.class.getName().equals(intent.getComponent().getClassName());
    }

    public static void type(PinPadView pad, String digits) {
        for (char digit : digits.toCharArray()) {
            press(pad, KeyEvent.KEYCODE_0 + (digit - '0'));
        }
    }

    public static void enter(PinPadView pad, String digits) {
        type(pad, digits);
        press(pad, KeyEvent.KEYCODE_ENTER);
    }

    private static void press(PinPadView pad, int key) {
        assertTrue(pad.onKeyDown(key, new KeyEvent(KeyEvent.ACTION_DOWN, key)));
    }

    public static int storedValues() {
        return app().getSharedPreferences(PinManager.PREFS_NAME, Context.MODE_PRIVATE)
            .getAll().size();
    }
}
