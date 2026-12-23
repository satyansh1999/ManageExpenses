# CSV format

The file that ManageExpenses exports, and the files it can import. The code is in `CsvBackup.java` (reading and writing) and `ImportPlan.java` (what an import adds).

## The file version 5 writes

A CSV file in UTF-8 with a header row and five columns. All groups come first, then all expenses, each from old to new.

```csv
Group,Date,Amount,Description,ID
Goa trip,"Mon, Jan 01, 2024 09:30:00",0.00,_,0b0e7a52-6c4e-4a57-9d0e-2f0f6f3c1a11
Goa trip,"Mon, Jan 01, 2024 13:45:00",450.00,"Lunch, two people",7f3c5f0e-1d7b-4c0b-8a55-93b1c7d2e8f4
```

| Column | Content |
|---|---|
| `Group` | Name of the group |
| `Date` | Date and time, always in English: `Mon, Jan 01, 2024 13:45:00`. Local time without a time zone |
| `Amount` | Point as decimal separator, two decimals, no thousands separator, no currency |
| `Description` | Title of the expense, or `_` for a group |
| `ID` | Identifier (UUID) of the group or expense |

A group is written as a row of its own with the description `_` and the amount `0.00`. Its date is the date the group was created. This keeps empty groups and the order of the groups. Versions 2 to 4 wrote groups in the same way.

A value that contains a comma, a quotation mark or a line break, or that starts or ends with a space, is put in quotation marks. A quotation mark inside it is doubled.

## Files that can be imported

| Written by | Header | Date | Quotation marks | ID |
|---|---|---|---|---|
| v2, v3 | No | `Mon, Jan 01, 2024` | None, although the date contains commas | No |
| 4.0.0 | `Group,Date,Amount,Description` | `Mon, Jan 01, 2024 13:45:00` | Where needed | No |
| 5.0.0 | `Group,Date,Amount,Description,ID` | `Mon, Jan 01, 2024 13:45:00` | Where needed | Yes |

Files exported by versions 2 to 4 stay importable in later versions. `OldExportsTest` checks this; see [ARCHITECTURE.md](ARCHITECTURE.md#old-exports-stay-importable).

- A date without a time gets the time 00:00:00. The day of the week is not checked.
- Versions 2 and 3 wrote month names in the language of the phone. English names are always understood, other languages only if the phone is set to that language during the import.
- Commas in group names and titles are understood in files of versions 2 and 3 too, although they are not quoted.
- Amounts with more than two decimals are rounded to two.
- Empty titles, amounts of zero and negative amounts are imported, although the app does not accept them as input. A blank group name becomes "Ungrouped".
- A file that has neither one of the headers above nor any row that can be read is refused.
- A file can have up to 20 million characters, which is more than 100,000 expenses.

## What an import does

It adds to the data in the app. It does not change or delete what is there.

**Groups** are matched by identifier, then by exact name. A group that matches neither is created.

**Expenses with an ID** (files from version 5) are matched by that ID. If the app already has the expense, the app's version stays, even if it was edited after the export.

**Expenses without an ID** (files from versions 2 to 4) are matched by group, date with time, amount and title. Equal expenses are counted: if the file has three and the app has two, one is added.

It follows that:

- Importing the same file twice adds nothing the second time.
- An expense that was edited, or whose group was renamed, since an old export without IDs is added again as a second expense.
- An expense that was deleted in the app is added again, with or without an ID.

**Rows that cannot be read**, because the date or the amount is missing or wrong, are skipped and counted, and the rest is imported. The message after the import shows the number.

**If the import fails**, for example because the file cannot be opened, nothing is imported.

## Files of version 4 with old rows at the end

When version 4 replaced a longer file, the end of the old content stayed in the file. An import reads those rows too. They can bring back expenses that had been deleted before the export, or add older copies of edited ones, and one cut-off row is usually counted as unreadable. If you replaced a file with version 4, check its end before you import it. Version 5 empties the file before it writes.

## Editing a file by hand

Use a text editor. A spreadsheet program may change the dates when it saves the file. Keep a copy of the original.

Version 4 is not made for files from version 5: it adds the `ID` to the end of each title and skips the rows that stand for groups.
