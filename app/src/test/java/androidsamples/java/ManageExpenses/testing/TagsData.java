package androidsamples.java.ManageExpenses.testing;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.test.core.app.ApplicationProvider;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.logic.tags.Tags;

/** For tests of screens with tags: writes them straight into the database of the app. */
public final class TagsData {
    public final ExpenseDatabase database;

    /** Gives the app a repository whose database the test can reach. Call this before it opens. */
    public TagsData() {
        Context context = ApplicationProvider.getApplicationContext();
        database = ExpenseDatabase.builder(context, null).allowMainThreadQueries().build();
        ExpenseRepository.setInstance(
            new ExpenseRepository(context, database, LocalDateTime::now));
    }

    @NonNull
    public Tag add(@NonNull String name) {
        Tag tag = new Tag(UUID.randomUUID(), name);
        database.tagDao().insert(Collections.singletonList(tag));
        return tag;
    }

    /** Adds an expense with tags, which are made if there are none with these names. */
    @NonNull
    public UUID expense(@NonNull UUID group, @NonNull String title, @NonNull LocalDateTime date,
                        @NonNull String... tags) {
        Expense expense = new Expense(UUID.randomUUID(), group, title, date, 10_00);
        Await.<Boolean>result(
            done -> ExpenseRepository.getInstance().addExpense(expense, done));
        give(expense.id, tags);
        return expense.id;
    }

    public void give(@NonNull UUID expense, @NonNull String... tags) {
        List<ExpenseTag> links = new ArrayList<>();
        for (String name : tags) links.add(new ExpenseTag(expense, tag(name).id));
        database.tagDao().insertOfExpenses(links);
    }

    @NonNull
    public Tag tag(@NonNull String name) {
        Tag known = Tags.of(database.tagDao().all()).named(name);
        return known == null ? add(name) : known;
    }

    /** The names of the tags of an expense, in alphabetical order, for example "[Goa, Work]". */
    @NonNull
    public String of(@NonNull UUID expense) {
        return names(database.tagDao().of(expense));
    }

    @NonNull
    public String ofRule(@NonNull UUID rule) {
        return names(database.tagDao().ofRule(rule));
    }

    private String names(List<UUID> ids) {
        return Tags.of(database.tagDao().all()).names(ids).toString();
    }

    /** Of all tags that there are. */
    @NonNull
    public String all() {
        TreeSet<String> names = new TreeSet<>();
        for (Tag tag : database.tagDao().all()) names.add(tag.name);
        return names.toString();
    }
}
