package androidsamples.java.ManageExpenses.ui.recurring;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;
import androidsamples.java.ManageExpenses.ui.editor.CurrencyChoice;
import androidsamples.java.ManageExpenses.ui.editor.EditedTags;
import androidsamples.java.ManageExpenses.ui.editor.LabelChoice;

/**
 * The recurring expense being added or changed. The text fields keep what is typed; everything else
 * that must survive rotation and process death is in the {@link SavedStateHandle}.
 */
public class RecurringEditorViewModel extends ViewModel {
    /** Id of the rule in the database; missing for a new one. */
    private static final String STORED_ID = "stored_id";
    /** Fixed from the start, so that saving twice adds one rule. */
    private static final String NEW_ID = "new_id";
    private static final String READY = "ready";
    private static final String UNIT = "unit";
    private static final String START = "start";
    private static final String END = "end";
    /** Null for the group of the month of each expense. */
    private static final String GROUP = "group";
    private static final String LABELS = "labels";
    private static final String CURRENCY = "currency";
    private static final String TAGS = "tags";
    /** Missing also in the state of version 12, which had no tags. */
    private static final String TAGS_LOADED = "tags_loaded";
    /** The date of the expense that the rule is made from. */
    private static final String FIRST_EXPENSE = "first_expense";

    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();
    private final SavedStateHandle mState;
    @Nullable private final UUID mExpenseId;
    private final LabelChoice mLabels;
    private final CurrencyChoice mCurrency;
    private final EditedTags mTags;
    private final MutableLiveData<RecurringRule> mLoaded = new MutableLiveData<>();

    /** Whether the tags of the rule, or of the expense that it is made from, are known. */
    final LiveData<Boolean> tagsLoaded;
    /** The chosen group. Null for the month groups, and if it is in the trash. */
    final LiveData<ExpenseGroup> group;
    /** True while a change is being made, and once it has been: ignore further taps. */
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    // Set back to null once the editor has reacted.
    /** How many expenses saving would add at once, if the user should be asked first. */
    final MutableLiveData<Integer> pastToConfirm = new MutableLiveData<>();
    final MutableLiveData<RecurringResult> saved = new MutableLiveData<>();
    /** What was passed to the repository last. */
    @Nullable RecurringRule savedRule;
    final MutableLiveData<Boolean> deleted = new MutableLiveData<>();

    public RecurringEditorViewModel(@NonNull SavedStateHandle state) {
        mState = state;
        RecurringEditorFragmentArgs args = RecurringEditorFragmentArgs.fromSavedStateHandle(state);
        mExpenseId = args.getExpenseId();
        if (!state.contains(NEW_ID)) { // else after process death
            state.set(NEW_ID, UUID.randomUUID().toString());
            state.set(GROUP, null);
            if (args.getRuleId() != null) state.set(STORED_ID, args.getRuleId().toString());
        }
        Bundle labels = state.get(LABELS);
        mLabels = labels == null ? LabelChoice.forOne(null, null) : new LabelChoice(labels);
        state.setSavedStateProvider(LABELS, () -> mLabels.toBundle());
        mCurrency = new CurrencyChoice(state.get(CURRENCY));
        state.setSavedStateProvider(CURRENCY, () -> mCurrency.toBundle());
        group = Transformations.switchMap(state.<String>getLiveData(GROUP), id ->
            id == null ? new MutableLiveData<>(null) : mRepository.getGroup(UUID.fromString(id)));
        mTags = new EditedTags(state.get(TAGS));
        state.setSavedStateProvider(TAGS, () -> mTags.toBundle());
        tagsLoaded = state.getLiveData(TAGS_LOADED, false);
        if (isReady()) {
            if (!hasTags()) loadTags();
            return;
        }
        if (args.getRuleId() != null) {
            loadTags();
            mRepository.loadRule(args.getRuleId(), mLoaded::setValue);
        } else if (mExpenseId != null) {
            loadFromExpense(mExpenseId);
        } else {
            state.set(UNIT, RecurringRule.Unit.MONTH.name());
            state.set(START, LocalDate.now().toString());
            state.set(READY, true);
            loadTags();
        }
    }

    /** An expense that repeats already leads to its rule: a second one would add everything twice. */
    private void loadFromExpense(UUID expenseId) {
        mRepository.loadRuleOf(expenseId, rule -> {
            if (rule != null) {
                mState.set(STORED_ID, rule.id.toString());
                loadTags();
                // Only then, so that the tags are there first.
                mRepository.loadRule(rule.id, mLoaded::setValue);
                return;
            }
            loadTags();
            mRepository.loadNewRuleFrom(expenseId, made -> {
                if (made != null) mState.set(FIRST_EXPENSE, made.startDate.toString());
                mLoaded.setValue(made);
            });
        });
    }

    /** Those of the rule. A new one starts with the saved tags of its expense. */
    private void loadTags() {
        ExpenseRepository.Callback<List<UUID>> loaded = ids -> {
            mTags.start(ids);
            mState.set(TAGS_LOADED, true);
        };
        if (!isNew()) mRepository.loadTagIdsOfRule(UUID.fromString(mState.get(STORED_ID)), loaded);
        else if (mExpenseId != null) mRepository.loadTagIds(mExpenseId, loaded);
        else mState.set(TAGS_LOADED, true);
    }

    private boolean hasTags() {
        return Boolean.TRUE.equals(mState.get(TAGS_LOADED));
    }

    /** Whether tags may be added or removed. */
    boolean canChangeTags() {
        return isReady() && hasTags();
    }

    @NonNull
    EditedTags tags() {
        return mTags;
    }

    boolean isNew() {
        return !mState.contains(STORED_ID);
    }

    /** Whether the editor was opened from an expense, with "Repeat". */
    boolean isFromExpense() {
        return mExpenseId != null;
    }

    /** False until what exists already has been put in the fields. */
    boolean isReady() {
        return mState.contains(READY);
    }

    /** The rule to put in the fields, or null if it or the expense no longer exists. */
    @NonNull
    LiveData<RecurringRule> getLoaded() {
        return mLoaded;
    }

    /** From now on the fields belong to the user and must not be filled again. */
    void onFieldsFilled(@NonNull RecurringRule rule) {
        mLabels.set(rule.categoryId, rule.typeId);
        mCurrency.choose(rule.currency);
        mState.set(UNIT, rule.unit.name());
        mState.set(START, rule.startDate.toString());
        setEnd(rule.endDate);
        setGroup(rule.groupId);
        mState.set(READY, true);
    }

    @NonNull
    LabelChoice labels() {
        return mLabels;
    }

    @NonNull
    CurrencyChoice currency() {
        return mCurrency;
    }

    @NonNull
    RecurringRule.Unit getUnit() {
        String name = mState.get(UNIT);
        return name == null ? RecurringRule.Unit.MONTH : RecurringRule.Unit.valueOf(name);
    }

    void setUnit(@NonNull RecurringRule.Unit unit) {
        mState.set(UNIT, unit.name());
    }

    /** Null until the editor is ready. */
    @Nullable
    LocalDate getStart() {
        return date(START);
    }

    void setStart(@NonNull LocalDate date) {
        mState.set(START, date.toString());
    }

    @Nullable
    LocalDate getEnd() {
        return date(END);
    }

    void setEnd(@Nullable LocalDate date) {
        mState.set(END, date == null ? null : date.toString());
    }

    @Nullable
    private LocalDate date(String key) {
        String text = mState.get(key);
        return text == null ? null : LocalDate.parse(text);
    }

    @Nullable
    UUID getGroupId() {
        String id = mState.get(GROUP);
        return id == null ? null : UUID.fromString(id);
    }

    void setGroup(@Nullable UUID id) {
        mState.set(GROUP, id == null ? null : id.toString());
    }

    /** What the user has chosen; for {@link EditorSheet#content}. */
    @NonNull
    String choices() {
        return getUnit() + " " + getStart() + " " + getEnd() + " " + getGroupId() + " "
            + mTags.content();
    }

    boolean canSave() {
        return isReady() && !Boolean.TRUE.equals(busy.getValue()) && (hasTags() || !isNew());
    }

    /** @param pastConfirmed whether the user has agreed to adding several expenses at once */
    void save(@NonNull String title, long amountMinor, int every, @NonNull String note,
              boolean pastConfirmed) {
        LocalDate start = getStart();
        if (!canSave() || start == null) return;
        UUID id = UUID.fromString(mState.get(isNew() ? NEW_ID : STORED_ID));
        // The repository keeps or sets the rest: whether it is paused, and from when it counts.
        RecurringRule rule = new RecurringRule(id, title, amountMinor, mLabels.category(),
            mLabels.type(), note, getGroupId(), getUnit(), every, start, getEnd(), start, false,
            start.atStartOfDay(), mCurrency.settledCurrency());
        if (isNew() && !pastConfirmed) {
            int count = countPast(rule);
            if (count > 1) {
                pastToConfirm.setValue(count);
                return;
            }
        }
        busy.setValue(true);
        savedRule = rule;
        if (mCurrency.settledRate() != null) { // before the rule, which needs it
            mRepository.saveRate(rule.currency, mCurrency.settledRate(), done -> {});
        }
        ExpenseRepository.Callback<RecurringResult> callback = new ExpenseRepository.Callback<>() {
            @Override
            public void onResult(RecurringResult result) {
                if (!result.isSaved()) busy.setValue(false);
                saved.setValue(result);
            }

            @Override
            public void onError(@NonNull Exception error) {
                busy.setValue(false);
            }
        };
        if (!hasTags()) mRepository.updateRule(rule, callback); // keeps them, whatever they are
        else if (!isNew()) mRepository.updateRule(rule, mTags.inputs(), callback);
        else if (mExpenseId != null) {
            mRepository.addRuleFrom(mExpenseId, rule, mTags.inputs(), callback);
        } else {
            mRepository.addRule(rule, mTags.inputs(), callback);
        }
    }

    private int countPast(RecurringRule rule) {
        // The repository reports these; and counting a century of days would be a waste.
        if (rule.startDate.isBefore(RecurringRule.MIN_START)) return 0;
        int count = rule.countDue(LocalDate.now());
        // The first one is there already.
        return count > 0 && rule.startDate.equals(date(FIRST_EXPENSE)) ? count - 1 : count;
    }

    void delete() {
        if (isNew() || !canSave()) return;
        busy.setValue(true);
        mRepository.deleteRule(UUID.fromString(mState.get(STORED_ID)),
            new ExpenseRepository.Callback<>() {
                @Override
                public void onResult(Boolean found) {
                    deleted.setValue(true);
                }

                @Override
                public void onError(@NonNull Exception error) {
                    busy.setValue(false);
                }
            });
    }
}
