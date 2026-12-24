package androidsamples.java.ManageExpenses;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.LayoutInflater;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.widget.NestedScrollView;

import androidsamples.java.ManageExpenses.databinding.ViewEmptyStateBinding;

/**
 * Shown in place of an empty list: an icon, what is missing, and what to do about it. Scrolls if
 * the window is too low for it.
 */
public class EmptyStateView extends NestedScrollView {
    private final ViewEmptyStateBinding mBinding;

    public EmptyStateView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setFillViewport(true); // centres the content
        mBinding = ViewEmptyStateBinding.inflate(LayoutInflater.from(context), this, true);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.EmptyStateView);
        mBinding.emptyIcon.setImageResource(a.getResourceId(R.styleable.EmptyStateView_icon, 0));
        mBinding.emptyTitle.setText(a.getText(R.styleable.EmptyStateView_title));
        mBinding.emptyHint.setText(a.getText(R.styleable.EmptyStateView_hint));
        a.recycle();
    }

    /** For a list that can be empty for more than one reason. */
    void show(@DrawableRes int icon, @StringRes int title, @StringRes int hint) {
        mBinding.emptyIcon.setImageResource(icon);
        mBinding.emptyTitle.setText(title);
        mBinding.emptyHint.setText(hint);
    }
}
