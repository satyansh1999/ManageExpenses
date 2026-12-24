package androidsamples.java.ManageExpenses.ui.common;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.datepicker.MaterialDatePicker;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.function.Consumer;

/**
 * Opens the calendar to pick a day. Create it in {@code onViewCreated}: the calendar itself survives
 * a rotation, but it forgets who waits for the day.
 * <pre>
 * DatePicker from = new DatePicker(this, "from", date -&gt; ...);
 * mBinding.from.setOnClickListener(v -&gt; from.show(dateSoFar));
 * </pre>
 */
public final class DatePicker {
    private final Fragment mScreen;
    private final String mTag;
    private final Consumer<LocalDate> mOnPicked;

    /** @param tag different for every date on the screen */
    public DatePicker(@NonNull Fragment screen, @NonNull String tag,
                      @NonNull Consumer<LocalDate> onPicked) {
        mScreen = screen;
        mTag = tag;
        mOnPicked = onPicked;
        MaterialDatePicker<Long> open = find();
        if (open != null) listenTo(open);
    }

    /** @param selected the day to start with; null for today */
    public void show(@Nullable LocalDate selected) {
        if (find() != null) return; // double tap
        LocalDate start = selected != null ? selected : LocalDate.now();
        // The picker counts in UTC, whatever the time zone of the phone.
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
            .setSelection(start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            .build();
        listenTo(picker);
        picker.showNow(mScreen.getChildFragmentManager(), mTag);
    }

    @Nullable
    @SuppressWarnings("unchecked") // only show() uses this tag
    private MaterialDatePicker<Long> find() {
        return (MaterialDatePicker<Long>)
            mScreen.getChildFragmentManager().findFragmentByTag(mTag);
    }

    private void listenTo(MaterialDatePicker<Long> picker) {
        picker.addOnPositiveButtonClickListener(millis -> mOnPicked.accept(
            Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()));
    }
}
