package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.DialogFragment;
import androidx.test.core.app.ApplicationProvider;

import java.util.function.BooleanSupplier;

/** What the tests of the app lock share: activities to protect, and the steps of a user. */
final class LockTests {
    static final String PIN = "52463";
    static final String ANSWER = "mr fluffy";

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

    static Application app() {
        return ApplicationProvider.getApplicationContext();
    }

    /** Starts the process: everything the lock had in memory is gone, only its storage stays. */
    static void startProcess(FakeSecurityClock clock) {
        AppLock.init(app(), clock, new CredentialHasher(1));
        for (Class<?> activity : new Class<?>[] {PlainActivity.class, QuickAddActivity.class}) {
            shadowOf(app().getPackageManager())
                .addActivityIfNotPresent(new ComponentName(app(), activity));
        }
    }

    static void turnOn() {
        AppLock.pins().turnOn(PIN.toCharArray(), "Pet?", ANSWER.toCharArray());
        idle();
    }

    static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    /** Waits for the thread of the lock. */
    static void await(BooleanSupplier condition) {
        long end = System.nanoTime() + 10_000_000_000L;
        while (!condition.getAsBoolean()) {
            assertTrue("took too long", System.nanoTime() < end);
            idle();
            Thread.yield();
        }
        idle();
    }

    static boolean isSecure(Window window) {
        return (window.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0;
    }

    static boolean isCovered(Activity activity) {
        return activity.findViewById(android.R.id.content).getVisibility() != View.VISIBLE;
    }

    /** Whether the activity has just started the lock screen. */
    static boolean opensLockScreen(Activity activity) {
        Intent intent = shadowOf(activity).getNextStartedActivity();
        return intent != null
            && LockScreenActivity.class.getName().equals(intent.getComponent().getClassName());
    }

    static void type(PinPadView pad, String digits) {
        for (char digit : digits.toCharArray()) {
            press(pad, KeyEvent.KEYCODE_0 + (digit - '0'));
        }
    }

    static void enter(PinPadView pad, String digits) {
        type(pad, digits);
        press(pad, KeyEvent.KEYCODE_ENTER);
    }

    private static void press(PinPadView pad, int key) {
        assertTrue(pad.onKeyDown(key, new KeyEvent(KeyEvent.ACTION_DOWN, key)));
    }

    static int storedValues() {
        return app().getSharedPreferences(PinManager.PREFS_NAME, Context.MODE_PRIVATE)
            .getAll().size();
    }
}
