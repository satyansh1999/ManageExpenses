package io.github.satyanshs.kakei.data.model;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;

import io.github.satyanshs.kakei.data.database.Converters;

/**
 * An expense exactly as the database has it, with its photos and tags. A split remembers the one that it began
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
    /** Missing if the expense says nothing about it. */
    private static final String FLEXIBLE = "flexible";
    private static final String PHOTO_IDS = "photo_ids";
    private static final String TAG_IDS = "tag_ids";

    @NonNull public final Expense expense;
    /** In the order in which they are shown. */
    @NonNull public final List<UUID> photoIds;
    /** Sorted by id, as they have no order of their own. */
    @NonNull public final List<UUID> tagIds;

    /** Without tags. */
    public StoredExpense(@NonNull Expense expense, @NonNull List<UUID> photoIds) {
        this(expense, photoIds, Collections.emptyList());
    }

    public StoredExpense(@NonNull Expense expense, @NonNull List<UUID> photoIds,
                         @NonNull Collection<UUID> tagIds) {
        this.expense = expense;
        this.photoIds = Collections.unmodifiableList(new ArrayList<>(photoIds));
        this.tagIds = Collections.unmodifiableList(new ArrayList<>(new TreeSet<>(tagIds)));
    }

    /** For the saved state of a screen; every value of the expense is in it. */
    @NonNull
    public Bundle toBundle() {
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
        if (expense.flexible != null) bundle.putBoolean(FLEXIBLE, expense.flexible);
        bundle.putStringArrayList(PHOTO_IDS, toStrings(photoIds));
        bundle.putStringArrayList(TAG_IDS, toStrings(tagIds));
        return bundle;
    }

    private static ArrayList<String> toStrings(List<UUID> ids) {
        ArrayList<String> texts = new ArrayList<>();
        for (UUID id : ids) texts.add(id.toString());
        return texts;
    }

    private static List<UUID> toIds(List<String> texts) {
        List<UUID> ids = new ArrayList<>();
        for (String text : texts) ids.add(UUID.fromString(text));
        return ids;
    }

    /** @param bundle from {@link #toBundle}, or null */
    @Nullable
    public static StoredExpense fromBundle(@Nullable Bundle bundle) {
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
            Converters.toUuid(bundle.getString(SPLIT_ID)),
            bundle.containsKey(FLEXIBLE) ? (Boolean) bundle.getBoolean(FLEXIBLE) : null);
        List<String> tags = bundle.getStringArrayList(TAG_IDS); // null in the state of version 12
        return new StoredExpense(expense,
            toIds(Objects.requireNonNull(bundle.getStringArrayList(PHOTO_IDS))),
            tags == null ? Collections.emptyList() : toIds(tags));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof StoredExpense && expense.equals(((StoredExpense) o).expense)
            && photoIds.equals(((StoredExpense) o).photoIds)
            && tagIds.equals(((StoredExpense) o).tagIds);
    }

    @Override
    public int hashCode() {
        return Objects.hash(expense, photoIds, tagIds);
    }
}
