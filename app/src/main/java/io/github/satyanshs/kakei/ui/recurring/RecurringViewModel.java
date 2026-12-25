package io.github.satyanshs.kakei.ui.recurring;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;

import io.github.satyanshs.kakei.data.model.RecurringItem;
import io.github.satyanshs.kakei.data.model.RecurringRule;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.logic.money.Rates;

public class RecurringViewModel extends ViewModel {
    private final ExpenseRepository mRepository = ExpenseRepository.getInstance();

    final LiveData<List<RecurringItem>> rules = mRepository.getRules();
    final LiveData<Rates> rates = mRepository.getRates();
    /** How many expenses going on after a pause has added; set back to null once told. */
    final MutableLiveData<Integer> added = new MutableLiveData<>();

    /** Pauses a rule or lets it go on. The second tap of a double tap asks for the same again. */
    void switchPaused(@NonNull RecurringRule rule) {
        mRepository.setRulePaused(rule.id, !rule.paused, result -> {
            if (result.added > 0) added.setValue(result.added);
        });
    }
}
