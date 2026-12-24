package androidsamples.java.ManageExpenses;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * An expense exactly as the database has it, with its photos. A split remembers the one that it began
 * with, to find out whether it was changed meanwhile and to be able to take the split back.
 */
public final class StoredExpense {
    private static final String ID = "id";
    private static final String GROUP_ID = "group_id";
    private static final String TITLE = "title";
    private static final String DATE = "date";
    private static final String AMOUNT = "amount";
    private static final String CATEGORY_ID = "category_id";
    private static final String TYPE_ID = "type_id";
    private static final String TRASHED_AT = "trashed_at";
    private static final String NOTE = "note";
    private static final String CURRENCY = "currency";
    private static final String RATE = "rate";
    private static final String RATE_CURRENCY = "rate_currency";
    private static final String MAIN_MINOR = "main_minor";
    private static final String SPLIT_ID = "split_id";
    private static final String PHOTO_IDS = "photo_ids";

    @NonNull public final Expense expense;
    /** In the order in which they are shown. */
    @NonNull public final List<UUID> photoIds;

    public StoredExpense(@NonNull Expense expense, @NonNull List<UUID> photoIds) {
        this.expense = expense;
        this.photoIds = Collections.unmodifiableList(new ArrayList<>(photoIds));
    }

    /** For the saved state of a screen; every value of the expense is in it. */
    @NonNull
    Bundle toBundle() {
        Bundle bundle = new Bundle();
        bundle.putString(ID, Converters.fromUuid(expense.id));
        bundle.putString(GROUP_ID, Converters.fromUuid(expense.groupId));
        bundle.putString(TITLE, expense.title);
        bundle.putString(DATE, Converters.fromDateTime(expense.date));
        bundle.putLong(AMOUNT, expense.amountMinor);
        bundle.putString(CATEGORY_ID, Converters.fromUuid(expense.categoryId));
        bundle.putString(TYPE_ID, Converters.fromUuid(expense.typeId));
        bundle.putString(TRASHED_AT, Converters.fromDateTime(expense.trashedAt));
        bundle.putString(NOTE, expense.note);
        bundle.putString(CURRENCY, expense.currency);
        bundle.putString(RATE, expense.rate);
        bundle.putString(RATE_CURRENCY, expense.rateCurrency);
        bundle.putLong(MAIN_MINOR, expense.mainMinor);
        bundle.putString(SPLIT_ID, Converters.fromUuid(expense.splitId));
        ArrayList<String> photos = new ArrayList<>();
        for (UUID id : photoIds) photos.add(id.toString());
        bundle.putStringArrayList(PHOTO_IDS, photos);
        return bundle;
    }

    /** @param bundle from {@link #toBundle}, or null */
    @Nullable
    static StoredExpense fromBundle(@Nullable Bundle bundle) {
        if (bundle == null) return null;
        Expense expense = new Expense(
            Objects.requireNonNull(Converters.toUuid(bundle.getString(ID))),
            Objects.requireNonNull(Converters.toUuid(bundle.getString(GROUP_ID))),
            Objects.requireNonNull(bundle.getString(TITLE)),
            Objects.requireNonNull(Converters.toDateTime(bundle.getString(DATE))),
            bundle.getLong(AMOUNT), Converters.toUuid(bundle.getString(CATEGORY_ID)),
            Converters.toUuid(bundle.getString(TYPE_ID)),
            Converters.toDateTime(bundle.getString(TRASHED_AT)), bundle.getString(NOTE),
            Objects.requireNonNull(bundle.getString(CURRENCY)), bundle.getString(RATE),
            bundle.getString(RATE_CURRENCY), bundle.getLong(MAIN_MINOR),
            Converters.toUuid(bundle.getString(SPLIT_ID)));
        List<UUID> photos = new ArrayList<>();
        for (String id : Objects.requireNonNull(bundle.getStringArrayList(PHOTO_IDS))) {
            photos.add(UUID.fromString(id));
        }
        return new StoredExpense(expense, photos);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof StoredExpense && expense.equals(((StoredExpense) o).expense)
            && photoIds.equals(((StoredExpense) o).photoIds);
    }

    @Override
    public int hashCode() {
        return Objects.hash(expense, photoIds);
    }
}
