package androidsamples.java.ManageExpenses.testing;

import static org.junit.Assert.assertNotNull;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;

import java.util.function.Consumer;
import java.util.function.Predicate;

import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;

/**
 * Waits for the repository in Robolectric tests, where the test itself runs on the main thread and
 * has to let callbacks through.
 */
public final class Await {
    private Await() {}

    /**
     * Lets the start of the app finish and forgets the time that it has noted. Tests with their own
     * time need this if they look at the trash: the app notes the real time in the background, and a
     * clock that jumps by months gives everything in the trash a new date.
     */
    public static void startOfApp(Context context) {
        Await.<Boolean>result(ExpenseRepository.getInstance()::emptyTrash);
        context.getSharedPreferences("trash", Context.MODE_PRIVATE).edit().clear().commit();
    }

    /** Runs a repository method and returns what its callback receives. */
    public static <T> T result(Consumer<ExpenseRepository.Callback<T>> method) {
        Outcome<T> outcome = outcome(method);
        if (outcome.error != null) throw new AssertionError(outcome.error);
        return outcome.value;
    }

    /** Runs a repository method that must fail and returns the error. */
    public static Exception error(Consumer<ExpenseRepository.Callback<Object>> method) {
        Outcome<Object> outcome = outcome(method);
        assertNotNull("no error", outcome.error);
        return outcome.error;
    }

    private static final class Outcome<T> implements ExpenseRepository.Callback<T> {
        boolean done;
        T value;
        Exception error;

        @Override
        public void onResult(T result) {
            value = result;
            done = true;
        }

        @Override
        public void onError(@NonNull Exception e) {
            error = e;
            done = true;
        }
    }

    private static <T> Outcome<T> outcome(Consumer<ExpenseRepository.Callback<T>> method) {
        Outcome<T> outcome = new Outcome<>();
        method.accept(outcome);
        Screens.waitUntil(() -> outcome.done);
        return outcome;
    }

    /** The first value that a LiveData emits. */
    public static <T> T value(LiveData<T> data) {
        return value(data, value -> true);
    }

    /** The first value that meets a condition. */
    public static <T> T value(LiveData<T> data, Predicate<T> condition) {
        Outcome<T> outcome = new Outcome<>();
        Observer<T> observer = value -> {
            if (!outcome.done && condition.test(value)) outcome.onResult(value);
        };
        data.observeForever(observer);
        try {
            Screens.waitUntil(() -> outcome.done);
        } finally {
            data.removeObserver(observer);
        }
        return outcome.value;
    }
}
