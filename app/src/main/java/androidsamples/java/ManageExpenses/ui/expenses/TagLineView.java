package androidsamples.java.ManageExpenses.ui.expenses;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

import com.google.android.material.color.MaterialColors;

import java.util.Collections;
import java.util.List;

import androidsamples.java.ManageExpenses.R;

/**
 * Shows the {@link TagLine} for the width that it gets. In a large font it may take two lines. A screen
 * reader reads all names.
 */
public class TagLineView extends AppCompatTextView {
    private static final float LARGE_FONT = 1.3f;

    private List<String> mNames = Collections.emptyList();
    @Nullable private String mReason;
    /** The width that the text is for, or -1 if it has to be worked out again. */
    private int mWidth = -1;

    public TagLineView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setMaxLines(getResources().getConfiguration().fontScale >= LARGE_FONT ? 2 : 1);
    }

    /** @param reason as in {@link TagLine#of} */
    void show(@NonNull List<String> names, @Nullable String reason) {
        mNames = names;
        mReason = reason;
        mWidth = -1;
        setContentDescription(getContext().getString(R.string.tags_names,
            String.join(getContext().getString(R.string.list_separator), names)));
        requestLayout();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight();
        if (width > 0 && width != mWidth && !mNames.isEmpty()) {
            mWidth = width;
            setText(mark(TagLine.of(mNames, mReason,
                count -> getContext().getString(R.string.tags_more, count),
                line -> fits(mark(line), width))));
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    private boolean fits(CharSequence text, int width) {
        if (getMaxLines() == 1) return Layout.getDesiredWidth(text, getPaint()) <= width;
        return StaticLayout.Builder.obtain(text, 0, text.length(), getPaint(), width)
            .setBreakStrategy(getBreakStrategy()).setHyphenationFrequency(getHyphenationFrequency())
            .build().getLineCount() <= getMaxLines();
    }

    private CharSequence mark(TagLine line) {
        if (line.length == 0) return line.text;
        SpannableString marked = new SpannableString(line.text);
        int end = line.start + line.length;
        marked.setSpan(new StyleSpan(Typeface.BOLD), line.start, end,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        marked.setSpan(new ForegroundColorSpan(MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorOnSurface)),
            line.start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return marked;
    }
}
