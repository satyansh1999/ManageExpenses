package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertNotNull;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;

import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Waits for the repository in Robolectric tests, where the test itself runs on the main thread and
 * has to let callbacks through.
 */
final class Await {
    private Await() {}

    /** Runs a repository method and returns what its callback receives. */
    static <T> T result(Consumer<ExpenseRepository.Callback<T>> method) {
        Outcome<T> outcome = outcome(method);
        if (outcome.error != null) throw new AssertionError(outcome.error);
        return outcome.value;
    }

    /** Runs a repository method that must fail and returns the error. */
    static Exception error(Consumer<ExpenseRepository.Callback<Object>> method) {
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
    static <T> T value(LiveData<T> data) {
        return value(data, value -> true);
    }

    /** The first value that meets a condition. */
    static <T> T value(LiveData<T> data, Predicate<T> condition) {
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
