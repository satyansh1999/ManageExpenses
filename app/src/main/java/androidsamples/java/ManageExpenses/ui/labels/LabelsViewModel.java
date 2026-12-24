package androidsamples.java.ManageExpenses.ui.labels;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;

public class LabelsViewModel extends ViewModel {
    /** The categories or the types, whichever the screen is for. */
    final LiveData<List<LabelRow>> labels;

    public LabelsViewModel(@NonNull SavedStateHandle state) {
        ExpenseRepository repository = ExpenseRepository.getInstance();
        labels = LabelsFragmentArgs.fromSavedStateHandle(state).getCategories()
            ? categories(repository) : types(repository);
    }

    private static LiveData<List<LabelRow>> types(ExpenseRepository repository) {
        return Transformations.map(repository.getTypes(), types -> {
            List<LabelRow> rows = new ArrayList<>();
            for (SpendType type : types) rows.add(new LabelRow(type));
            return rows;
        });
    }

    /** Also follows the types, whose names are shown with the categories. */
    private static LiveData<List<LabelRow>> categories(ExpenseRepository repository) {
        LiveData<List<Category>> categories = repository.getCategories();
        LiveData<List<SpendType>> types = repository.getTypes();
        MediatorLiveData<List<LabelRow>> result = new MediatorLiveData<>();
        Runnable update = () -> {
            if (categories.getValue() == null || types.getValue() == null) return;
            Map<UUID, String> typeNames = new HashMap<>();
            for (SpendType type : types.getValue()) typeNames.put(type.id, type.name);
            List<LabelRow> rows = new ArrayList<>();
            for (Category category : categories.getValue()) {
                rows.add(new LabelRow(category, typeNames.get(category.usualTypeId)));
            }
            result.setValue(rows);
        };
        result.addSource(categories, list -> update.run());
        result.addSource(types, list -> update.run());
        return result;
    }
}
