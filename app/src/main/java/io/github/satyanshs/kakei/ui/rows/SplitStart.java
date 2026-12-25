package io.github.satyanshs.kakei.ui.rows;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import io.github.satyanshs.kakei.logic.tags.TagInput;
import io.github.satyanshs.kakei.ui.editor.CurrencyChoice;
import io.github.satyanshs.kakei.ui.editor.LabelChoice;
import io.github.satyanshs.kakei.ui.photos.EditedPhotos;

/**
 * An expense that is not saved yet, exactly as its editor has left it, unfinished texts included. A
 * split goes on with it as its first row.
 */
public final class SplitStart {
    private static final String ID = "id";
    private static final String TITLE = "title";
    private static final String AMOUNT = "amount";
    private static final String RATE = "rate";
    private static final String NOTE = "note";
    private static final String DATE = "date";
    private static final String LABELS = "labels";
    private static final String CURRENCY = "currency";
    private static final String PHOTOS = "photos";
    private static final String TAGS = "tags";
    private static final String FLEXIBLE = "flexible";

    /** What it will be saved under. No expense has it yet. */
    @NonNull final UUID id;
    @NonNull final String title;
    /** As typed: maybe a sum, maybe nothing. */
    @NonNull final String amount;
    /** The text in the field for the rate; see {@link CurrencyChoice#fill}. */
    @NonNull final String rate;
    /** Null if the field for it is not open. */
    @Nullable final String note;
    @NonNull final LocalDateTime date;
    @NonNull final Bundle labels;
    @NonNull final Bundle currency;
    /** From {@link EditedPhotos#handOver}. */
    @NonNull final Bundle photos;
    @NonNull final List<TagInput> tags;
    /** As in the expense: null if the user has not said it. */
    @Nullable final Boolean flexible;

    /** Without tags, and without a word about being flexible. */
    public SplitStart(@NonNull UUID id, @NonNull String title, @NonNull String amount, @NonNull String rate,
                      @Nullable String note, @NonNull LocalDateTime date, @NonNull LabelChoice labels,
                      @NonNull CurrencyChoice currency, @NonNull Bundle photos) {
        this(id, title, amount, rate, note, date, labels, currency, photos, Collections.emptyList(),
            null);
    }

    public SplitStart(@NonNull UUID id, @NonNull String title, @NonNull String amount, @NonNull String rate,
                      @Nullable String note, @NonNull LocalDateTime date, @NonNull LabelChoice labels,
                      @NonNull CurrencyChoice currency, @NonNull Bundle photos,
                      @NonNull List<TagInput> tags, @Nullable Boolean flexible) {
        this.id = id;
        this.title = title;
        this.amount = amount;
        this.rate = rate;
        this.note = note;
        this.date = date;
        this.labels = labels.toBundle();
        this.currency = currency.toBundle();
        this.photos = photos;
        this.tags = Collections.unmodifiableList(new ArrayList<>(tags));
        this.flexible = flexible;
    }

    /** @param saved from {@link #toBundle} */
    public SplitStart(@NonNull Bundle saved) {
        id = UUID.fromString(text(saved, ID));
        title = text(saved, TITLE);
        amount = text(saved, AMOUNT);
        rate = text(saved, RATE);
        note = saved.getString(NOTE);
        date = LocalDateTime.parse(text(saved, DATE));
        labels = Objects.requireNonNull(saved.getBundle(LABELS));
        currency = Objects.requireNonNull(saved.getBundle(CURRENCY));
        photos = Objects.requireNonNull(saved.getBundle(PHOTOS));
        tags = Collections.unmodifiableList(TagInput.fromStrings(saved.getStringArrayList(TAGS)));
        flexible = saved.containsKey(FLEXIBLE) ? saved.getBoolean(FLEXIBLE) : null;
    }

    private static String text(Bundle saved, String key) {
        return Objects.requireNonNull(saved.getString(key));
    }

    /** For the argument {@code start} of {@link ExpenseRowsFragment}. */
    @NonNull
    public Bundle toBundle() {
        Bundle bundle = new Bundle();
        bundle.putString(ID, id.toString());
        bundle.putString(TITLE, title);
        bundle.putString(AMOUNT, amount);
        bundle.putString(RATE, rate);
        bundle.putString(NOTE, note);
        bundle.putString(DATE, date.toString());
        bundle.putBundle(LABELS, labels);
        bundle.putBundle(CURRENCY, currency);
        bundle.putBundle(PHOTOS, photos);
        bundle.putStringArrayList(TAGS, TagInput.toStrings(tags));
        if (flexible != null) bundle.putBoolean(FLEXIBLE, flexible);
        return bundle;
    }
}
