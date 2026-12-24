package androidsamples.java.ManageExpenses.lock;

import android.text.Editable;
import android.view.View;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Arrays;
import java.util.Objects;

import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.ui.common.EditorSheet;

/** The views of view_security_question_form.xml: a list of questions, an own one, the answer. */
public final class QuestionForm {
    private final TextInputLayout mMenuLayout;
    private final MaterialAutoCompleteTextView mMenu;
    private final TextInputLayout mOwnLayout;
    private final EditText mOwn;
    private final TextInputLayout mAnswerLayout;
    private final EditText mAnswer;
    private final String[] mQuestions;
    private final String mWriteOwn;

    QuestionForm(@NonNull View root) {
        mMenuLayout = root.findViewById(R.id.question_menu_layout);
        mMenu = root.findViewById(R.id.question_menu);
        mOwnLayout = root.findViewById(R.id.question_own_layout);
        mOwn = root.findViewById(R.id.question_own);
        mAnswerLayout = root.findViewById(R.id.question_answer_layout);
        mAnswer = root.findViewById(R.id.question_answer);
        EditorSheet.prepareForErrors(mMenuLayout);
        EditorSheet.prepareForErrors(mOwnLayout);
        EditorSheet.prepareForErrors(mAnswerLayout);

        mQuestions = root.getResources().getStringArray(R.array.security_questions);
        mWriteOwn = root.getResources().getString(R.string.security_question_write_own);
        String[] items = Arrays.copyOf(mQuestions, mQuestions.length + 1);
        items[mQuestions.length] = mWriteOwn;
        mMenu.setSimpleItems(items);
        mMenu.setOnItemClickListener((parent, view, position, id) -> {
            showOwnField();
            (isOwn() ? mOwn : mAnswer).requestFocus();
        });
        showOwnField();
    }

    /** Call when the views have got their text back after a rotation. */
    void onRestored() {
        // Set again without filtering, or the list would now offer only the chosen question.
        mMenu.setText(mMenu.getText().toString(), false);
        showOwnField();
    }

    private void showOwnField() {
        mOwnLayout.setVisibility(isOwn() ? View.VISIBLE : View.GONE);
    }

    private boolean isOwn() {
        return mWriteOwn.contentEquals(mMenu.getText());
    }

    void setQuestion(@Nullable String question) {
        if (question == null) return;
        if (Arrays.asList(mQuestions).contains(question)) {
            mMenu.setText(question, false);
        } else {
            mMenu.setText(mWriteOwn, false);
            mOwn.setText(question);
        }
        showOwnField();
    }

    /** Null, after showing an error, if there is no question. */
    @Nullable
    String readQuestion() {
        String question = mMenu.getText().toString();
        if (question.isEmpty()) {
            return showError(mMenuLayout, R.string.security_question_missing);
        }
        if (!isOwn()) return question;
        question = mOwn.getText().toString().trim();
        return question.isEmpty()
            ? showError(mOwnLayout, R.string.security_question_own_missing) : question;
    }

    /** Null, after showing an error, if the answer is too short. The caller wipes the array. */
    @Nullable
    char[] readAnswer() {
        if (!PinManager.isAcceptableAnswer(mAnswer.getText())) {
            showError(mAnswerLayout, R.string.security_answer_too_short);
            return null;
        }
        return chars(mAnswer);
    }

    @NonNull
    public static char[] chars(@NonNull EditText field) {
        Editable text = Objects.requireNonNull(field.getText());
        char[] chars = new char[text.length()];
        text.getChars(0, text.length(), chars, 0);
        return chars;
    }

    /** For {@link KeptSecrets}. */
    @NonNull
    EditText answerField() {
        return mAnswer;
    }

    void clearAnswer() {
        mAnswer.setText(null);
    }

    void setEnabled(boolean enabled) {
        mMenuLayout.setEnabled(enabled);
        mOwnLayout.setEnabled(enabled);
        mAnswerLayout.setEnabled(enabled);
    }

    private static String showError(TextInputLayout field, @StringRes int error) {
        EditorSheet.showError(field, field.getResources().getString(error));
        return null;
    }
}
