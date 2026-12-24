package androidsamples.java.ManageExpenses.data.repository;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.CurrencyDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.database.RecurringDao;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.RecurringOccurrence;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.tags.TagInput;
import androidsamples.java.ManageExpenses.logic.text.Texts;
import androidsamples.java.ManageExpenses.logic.time.Months;

/**
 * Adds the expenses of {@link RecurringRule}s, each exactly once, and changes the rules. For
 * {@link ExpenseRepository}: every method must run in a transaction.
 *
 * <p>Whether a day has been added is decided by {@link RecurringOccurrence} alone, not by a date up
 * to which everything is done. So nothing is added twice after the clock was set back, and nothing
 * comes back after the user has deleted it. The transaction makes the check and the adding one step,
 * also when the app and the background work do it at the same time.
 */
public final class RecurringExpenses {
    private final ExpenseDao mDao;
    private final RecurringDao mRules;
    private final CurrencyDao mCurrencies;
    private final TagStore mTags;

    RecurringExpenses(@NonNull ExpenseDatabase database, @NonNull TagStore tags) {
        mDao = database.expenseDao();
        mRules = database.recurringDao();
        mCurrencies = database.currencyDao();
        mTags = tags;
    }

    /**
     * @param lastDay today, or an earlier day if the clock may be wrong
     * @return the number of expenses added
     */
    int addDue(@NonNull LocalDate lastDay, @NonNull LocalDateTime now) {
        int added = 0;
        for (RecurringRule rule : mRules.allRules()) added += addDue(rule, lastDay, now);
        return added;
    }

    private int addDue(RecurringRule rule, LocalDate lastDay, LocalDateTime now) {
        if (rule.paused) return 0;
        List<LocalDate> due = rule.datesUntil(lastDay);
        if (due.isEmpty()) return 0;
        Rates rates = mCurrencies.rates();
        // Cannot happen, but one rule must not keep the others from being added.
        if (rates.of(rule.currency) == null) return 0;
        Set<LocalDate> done = new HashSet<>(mRules.daysOf(rule.id));
        ExpenseGroup fixedGroup = rule.groupId == null ? null : mDao.findGroup(rule.groupId);
        Map<YearMonth, UUID> monthGroups = new HashMap<>();
        List<RecurringOccurrence> occurrences = new ArrayList<>();
        List<Expense> expenses = new ArrayList<>();
        for (LocalDate day : due) {
            if (done.contains(day)) continue;
            RecurringOccurrence occurrence = RecurringOccurrence.of(rule.id, day);
            occurrences.add(occurrence);
            // Can be there without a record, for example from a CSV file.
            if (mDao.findExpenseOrTrash(occurrence.expenseId) != null) continue;
            UUID groupId;
            if (fixedGroup != null) {
                groupId = fixedGroup.id;
            } else {
                YearMonth month = YearMonth.from(day);
                groupId = monthGroups.get(month);
                if (groupId == null) monthGroups.put(month, groupId = monthGroup(month, now).id);
            }
            expenses.add(settled(new Expense(occurrence.expenseId, groupId, rule.title,
                day.atStartOfDay(), rule.amountMinor, rule.categoryId, rule.typeId, null, rule.note)
                .withCurrency(rule.currency, null, null), rates));
        }
        mRules.insertOccurrences(occurrences);
        mDao.insertExpenses(expenses);
        mTags.copyFromRule(rule.id, expenses);
        return expenses.size();
    }

    private static Expense settled(Expense expense, Rates rates) {
        try {
            return expense.settled(rates, null);
        } catch (Rates.MissingException e) {
            throw new IllegalStateException(e); // checked before
        }
    }

    /** The group of a month, which is created if there is none outside the trash. */
    @NonNull
    ExpenseGroup monthGroup(@NonNull YearMonth month, @NonNull LocalDateTime now) {
        String name = Months.format(month);
        ExpenseGroup found = null;
        Set<String> names = new HashSet<>();
        for (ExpenseGroup group : mDao.allGroups()) {
            names.add(group.name);
            // Data from old versions may have two groups for a month: prefer the usual name.
            if (month.equals(group.month) && (found == null || group.name.equals(name))) found = group;
        }
        if (found != null) return found;
        // The name can be taken by a custom group.
        ExpenseGroup group =
            ExpenseGroup.month(UUID.randomUUID(), Texts.uniqueName(name, names), now, month);
        mDao.insertGroup(group);
        return group;
    }

    /**
     * Adds a rule. If it is there already, it is changed: after a double tap, or if Android closed the
     * app before the editor knew that it had been saved.
     *
     * @param tags all that it has afterwards; null for none, or for those that it has already
     * @param madeFrom an existing expense that is the first one of the rule, or null
     */
    @NonNull
    RecurringResult add(@NonNull RecurringRule rule, @Nullable List<TagInput> tags,
                        @Nullable UUID madeFrom, @NonNull LocalDate lastDay, @NonNull LocalDateTime now) {
        if (mRules.findRule(rule.id) != null) return update(rule, tags, lastDay, now);
        RecurringResult.Status status = check(rule, null);
        if (status != RecurringResult.Status.SAVED) return new RecurringResult(status, 0);
        RecurringRule saved = clean(rule).with(rule.startDate, false, now);
        mRules.insertRule(saved);
        if (tags != null) mTags.setOfRule(rule.id, tags, true);
        Expense first = madeFrom == null ? null : mDao.findExpense(madeFrom);
        if (first != null && first.date.toLocalDate().equals(rule.startDate)) {
            List<RecurringOccurrence> done = new ArrayList<>();
            done.add(new RecurringOccurrence(rule.id, rule.startDate, first.id));
            mRules.insertOccurrences(done);
        }
        return new RecurringResult(RecurringResult.Status.SAVED, addDue(saved, now.toLocalDate(), now));
    }

    /**
     * Changes a rule. What was due until now is added first, as the rule was before.
     *
     * @param tags all that it has afterwards; null for those that it has
     */
    @NonNull
    RecurringResult update(@NonNull RecurringRule rule, @Nullable List<TagInput> tags,
                           @NonNull LocalDate lastDay, @NonNull LocalDateTime now) {
        RecurringRule old = mRules.findRule(rule.id);
        if (old == null) return new RecurringResult(RecurringResult.Status.GONE, 0);
        RecurringResult.Status status = check(rule, old);
        if (status != RecurringResult.Status.SAVED) return new RecurringResult(status, 0);
        int added = addDue(old, lastDay, now);
        RecurringRule saved = clean(rule).with(activeFrom(old, lastDay), old.paused, old.createdAt);
        mRules.updateRule(saved);
        if (tags != null) mTags.setOfRule(rule.id, tags, false);
        return new RecurringResult(RecurringResult.Status.SAVED, added + addDue(saved, lastDay, now));
    }

    /** Pauses a rule or lets it go on. Days that pass meanwhile are never added. */
    @NonNull
    RecurringResult setPaused(@NonNull UUID id, boolean paused, @NonNull LocalDate lastDay,
                              @NonNull LocalDateTime now) {
        RecurringRule old = mRules.findRule(id);
        if (old == null) return new RecurringResult(RecurringResult.Status.GONE, 0);
        if (old.paused == paused) return new RecurringResult(RecurringResult.Status.SAVED, 0);
        int added = addDue(old, lastDay, now);
        RecurringRule saved =
            old.with(paused ? old.activeFrom : activeFrom(old, now.toLocalDate()), paused,
                old.createdAt);
        mRules.updateRule(saved);
        return new RecurringResult(RecurringResult.Status.SAVED, added + addDue(saved, lastDay, now));
    }

    /**
     * Pauses all rules. What was due until now is added first, as for a single rule.
     *
     * @return the ids of the paused rules, without those that were paused already or have ended
     */
    @NonNull
    List<UUID> pauseAll(@NonNull LocalDate lastDay, @NonNull LocalDateTime now) {
        List<UUID> paused = new ArrayList<>();
        for (RecurringRule rule : mRules.allRules()) {
            addDue(rule, lastDay, now);
            if (!rule.isRunning(lastDay)) continue;
            mRules.updateRule(rule.with(rule.activeFrom, true, rule.createdAt));
            paused.add(rule.id);
        }
        return paused;
    }

    /**
     * Takes back {@link #pauseAll}: the rules go on as if they had never been paused. Leaves out those
     * that have been deleted since.
     */
    void undoPause(@NonNull List<UUID> ids, @NonNull LocalDate lastDay,
                   @NonNull LocalDateTime now) {
        for (UUID id : ids) {
            RecurringRule rule = mRules.findRule(id);
            if (rule == null || !rule.paused) continue;
            RecurringRule active = rule.with(rule.activeFrom, false, rule.createdAt);
            mRules.updateRule(active);
            addDue(active, lastDay, now);
        }
    }

    /**
     * The given day, or a later one for which something has been added already. The latter also helps
     * if the clock is wrong at the moment: without it, a clock that is years behind would later make the
     * changed rule add all these years.
     */
    private LocalDate activeFrom(RecurringRule rule, LocalDate day) {
        LocalDate last = mRules.lastDayOf(rule.id);
        return last != null && last.isAfter(day) ? last : day;
    }

    private RecurringResult.Status check(RecurringRule rule, @Nullable RecurringRule old) {
        if (rule.title.trim().isEmpty()) return RecurringResult.Status.TITLE_MISSING;
        if (rule.every < 1 || rule.every > RecurringRule.MAX_EVERY) {
            return RecurringResult.Status.EVERY_OUT_OF_RANGE;
        }
        if (rule.startDate.isBefore(RecurringRule.MIN_START)
            || rule.startDate.isAfter(RecurringRule.MAX_START)) {
            return RecurringResult.Status.START_OUT_OF_RANGE;
        }
        if (rule.endDate != null && rule.endDate.isBefore(rule.startDate)) {
            return RecurringResult.Status.END_BEFORE_START;
        }
        boolean keepsGroup = old != null && rule.groupId != null && rule.groupId.equals(old.groupId);
        if (rule.groupId != null && !keepsGroup && mDao.findGroup(rule.groupId) == null) {
            return RecurringResult.Status.GONE;
        }
        return RecurringResult.Status.SAVED;
    }

    /** Trims the texts, and drops a category or type that was deleted while the editor was open. */
    private RecurringRule clean(RecurringRule rule) {
        UUID category = null;
        for (Category c : mDao.allCategories()) if (c.id.equals(rule.categoryId)) category = c.id;
        UUID type = null;
        for (SpendType t : mDao.allTypes()) if (t.id.equals(rule.typeId)) type = t.id;
        String note = rule.note == null || rule.note.trim().isEmpty() ? null : rule.note;
        return rule.edited(rule.title.trim(), rule.amountMinor, category, type, note, rule.groupId,
            rule.unit, rule.every, rule.startDate, rule.endDate);
    }
}
