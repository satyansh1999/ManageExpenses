package io.github.satyanshs.kakei.testing;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.test.core.app.ApplicationProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

import io.github.satyanshs.kakei.data.database.ExpenseDatabase;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseTag;
import io.github.satyanshs.kakei.data.model.RecurringRule;
import io.github.satyanshs.kakei.data.model.RuleTag;
import io.github.satyanshs.kakei.data.model.Tag;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.logic.tags.Tags;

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

    /** Adds a tag that no expense has, only a recurring expense; without that it would not be shown. */
    @NonNull
    public Tag add(@NonNull String name) {
        Tag tag = new Tag(UUID.randomUUID(), name);
        addInUse(database, Collections.singletonList(tag));
        return tag;
    }

    /** Adds tags with a recurring expense that has them, and that adds nothing in the next year. */
    public static void addInUse(@NonNull ExpenseDatabase database, @NonNull List<Tag> tags) {
        RecurringRule rule = RecurringRule.create("Has tags", 1, null, null, null, null,
            RecurringRule.Unit.MONTH, 1, LocalDate.now().plusYears(1), null);
        database.recurringDao().insertRule(rule);
        database.tagDao().insert(tags);
        List<RuleTag> links = new ArrayList<>();
        for (Tag tag : tags) links.add(new RuleTag(rule.id, tag.id));
        database.tagDao().insertOfRules(links);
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
        if (known != null) return known;
        Tag tag = new Tag(UUID.randomUUID(), name);
        database.tagDao().insert(Collections.singletonList(tag));
        return tag;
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
