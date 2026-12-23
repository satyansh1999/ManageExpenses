package androidsamples.java.ManageExpenses;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.util.List;

/** Reads and writes the CSV files used for export and import. Has no Android dependencies. */
public final class CsvBackup {
    private CsvBackup() {}

    static void write(@NonNull Writer out, @NonNull List<ExpenseGroup> groups,
                      @NonNull List<Expense> expenses) throws IOException {
        throw new UnsupportedOperationException("not implemented yet");
    }
}
