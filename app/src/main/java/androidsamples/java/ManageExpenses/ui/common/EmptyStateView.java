package androidsamples.java.ManageExpenses.ui.common;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.databinding.ViewEmptyStateBinding;
import androidsamples.java.ManageExpenses.ui.motion.Entrance;
import androidsamples.java.ManageExpenses.ui.motion.Motion;

/**
 * Shown in place of an empty list: an icon, what is missing, and what to do about it, also with
 * buttons if there are other ways. Scrolls if the window is too low for it. The first time after
 * the start of the app it comes gently.
 */
public class EmptyStateView extends NestedScrollView {
    /** Below this height of the window, in dp, the buttons matter more than the icon above them. */
    private static final int LOW_WINDOW = 480;

    /** How far the texts come up, in dp, and how small the icon is at first. */
    private static final int RISE = 12;
    private static final float SMALL = 0.8f;

    private final ViewEmptyStateBinding mBinding;
    /** The title that {@link #enterOnce} was last asked for. */
    private String mEnters;

    public EmptyStateView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setFillViewport(true); // centres the content
        mBinding = ViewEmptyStateBinding.inflate(LayoutInflater.from(context), this, true);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.EmptyStateView);
        mBinding.emptyIcon.setImageResource(a.getResourceId(R.styleable.EmptyStateView_icon, 0));
        mBinding.emptyTitle.setText(a.getText(R.styleable.EmptyStateView_title));
        mBinding.emptyHint.setText(a.getText(R.styleable.EmptyStateView_hint));
        enterOnce();
        a.recycle();
    }

    /** For a list that can be empty for more than one reason. */
    public void show(@DrawableRes int icon, @StringRes int title, @StringRes int hint) {
        show(icon, title, getContext().getString(hint));
    }

    /** As above, for a hint that names something. */
    public void show(@DrawableRes int icon, @StringRes int title, @NonNull String hint) {
        mBinding.emptyIcon.setImageResource(icon);
        mBinding.emptyTitle.setText(title);
        mBinding.emptyHint.setText(hint);
        enterOnce();
    }

    /** Once for each title, because that says which screen it is. */
    private void enterOnce() {
        String title = mBinding.emptyTitle.getText().toString();
        if (title.isEmpty() || title.equals(mEnters)) return;
        mEnters = title;
        Entrance.onFirstSight(this, "empty " + title, () -> {
            mBinding.emptyIcon.setScaleX(SMALL);
            mBinding.emptyIcon.setScaleY(SMALL);
            mBinding.emptyIcon.setAlpha(0f);
            mBinding.emptyIcon.animate().scaleX(1).scaleY(1).alpha(1)
                .setDuration(Motion.SCREEN).setInterpolator(Motion.SPRING);
            rise(mBinding.emptyTitle);
            rise(mBinding.emptyHint);
            rise(mBinding.emptyButtons);
        });
    }

    private void rise(View view) {
        view.setAlpha(0);
        view.setTranslationY(RISE * getResources().getDisplayMetrics().density);
        view.animate().alpha(1).translationY(0)
            .setDuration(Motion.SCREEN).setInterpolator(Motion.GLIDE);
    }

    /** Adds a text button below the hint, and below those added before. */
    @NonNull
    public Button addButton(@StringRes int text, @NonNull Runnable action) {
        Button button = new MaterialButton(
            getContext(), null, androidx.appcompat.R.attr.borderlessButtonStyle);
        button.setText(text);
        button.setOnClickListener(v -> action.run());
        mBinding.emptyButtons.addView(button);
        mBinding.emptyButtons.setVisibility(View.VISIBLE);
        if (getResources().getConfiguration().screenHeightDp < LOW_WINDOW) {
            mBinding.emptyIcon.setVisibility(View.GONE);
        }
        return button;
    }
}
