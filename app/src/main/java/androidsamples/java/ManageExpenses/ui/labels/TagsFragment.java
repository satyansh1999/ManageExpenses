package androidsamples.java.ManageExpenses.ui.labels;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import java.util.List;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.TagItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.databinding.FragmentLabelsBinding;
import androidsamples.java.ManageExpenses.ui.common.Ui;

/** The list of the tags, opened from the settings. Tags are made only by typing them in an expense. */
public class TagsFragment extends Fragment {
    private FragmentLabelsBinding mBinding;

    /** Keeps the list while the screen is rotated. */
    public static class Model extends ViewModel {
        final LiveData<List<TagItem>> tags = ExpenseRepository.getInstance().getTagItems();
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        mBinding = FragmentLabelsBinding.inflate(inflater, container, false);
        return mBinding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        TagAdapter adapter = new TagAdapter(tag -> Ui.navigate(this,
            TagsFragmentDirections.editTag(tag.id)));
        mBinding.list.setAdapter(adapter);
        mBinding.add.setVisibility(View.GONE);
        // The layout leaves room for the button; here the end is as in the trash.
        mBinding.list.setPadding(0, mBinding.list.getPaddingTop(), 0,
            Math.round(24 * getResources().getDisplayMetrics().density));
        mBinding.empty.show(R.drawable.ic_tag, R.string.tags_none, R.string.tags_none_hint);
        new ViewModelProvider(this).get(Model.class).tags.observe(getViewLifecycleOwner(), tags -> {
            mBinding.empty.setVisibility(tags.isEmpty() ? View.VISIBLE : View.GONE);
            Ui.showList(mBinding.list, adapter, tags);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mBinding = null;
    }
}
