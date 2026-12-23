# CSV format

The file that ManageExpenses exports, and the files it can import. The code is in `CsvBackup.java` (reading and writing) and `ImportPlan.java` (what an import adds).

## The file version 6 writes

A CSV file in UTF-8 with a header row and ten columns. All groups come first, then all expenses, each from old to new. What is in the trash is left out.

```csv
Group,Date,Amount,Description,ID,Category,Type,Kind,From,To
Mar 2026,"Sun, Mar 01, 2026 09:30:00",0.00,_,0b0e7a52-6c4e-4a57-9d0e-2f0f6f3c1a11,,,Month,2026-03-01,2026-03-31
Mar 2026,"Mon, Mar 02, 2026 13:45:00",450.00,"Lunch, two people",7f3c5f0e-1d7b-4c0b-8a55-93b1c7d2e8f4,Food,Need,,,
```

| Column | Content |
|---|---|
| `Group` | Name of the group |
| `Date` | Date and time, always in English: `Mon, Jan 01, 2024 13:45:00`. Local time without a time zone |
| `Amount` | Point as decimal separator, two decimals, no thousands separator, no currency |
| `Description` | Title of the expense, or `_` for a group |
| `ID` | Identifier (UUID) of the group or expense |
| `Category`, `Type` | Of an expense: the names of its category and type. Empty if not set |
| `Kind` | Of a group: `Month` or `Custom` |
| `From`, `To` | Of a group: the first and last day of its month, or the optional dates of a custom group. Always as `2026-03-31` |

The icons and colours of categories and types are not in the file.

A group is written as a row of its own with the description `_` and the amount `0.00`. Its date is the date the group was created. This keeps empty groups and the order of the groups. All versions wrote groups in this way; only version 6 adds `Kind`, `From` and `To`.

A value that contains a comma, a quotation mark or a line break, or that starts or ends with a space, is put in quotation marks. A quotation mark inside it is doubled.

## Files that can be imported

| Written by | Header | Date | Quotation marks | ID |
|---|---|---|---|---|
| v2, v3 | No | `Mon, Jan 01, 2024` | None, although the date contains commas | No |
| 4.0.0 | `Group,Date,Amount,Description` | `Mon, Jan 01, 2024 13:45:00` | Where needed | No |
| 5.0.0 | `Group,Date,Amount,Description,ID` | `Mon, Jan 01, 2024 13:45:00` | Where needed | Yes |
| 6.0.0 | `Group,Date,Amount,Description,ID,Category,Type,Kind,From,To` | `Mon, Jan 01, 2024 13:45:00` | Where needed | Yes |

Files exported by older versions stay importable in later versions. `OldExportsTest` checks this; see [ARCHITECTURE.md](ARCHITECTURE.md#old-exports-stay-importable).

- The encoding is found automatically: UTF-8; Windows-1252, in which Excel on Windows saves CSV files; or UTF-16 with a byte order mark. Single damaged letters in a UTF-8 file do not change how the rest is read.
- A date without a time gets the time 00:00:00. The day of the week is not checked.
- Versions 2 and 3 wrote month names in the language of the phone. English names are always understood, other languages only if the phone is set to that language during the import.
- Commas in group names and titles are understood in files of versions 2 and 3 too, although they are not quoted.
- Amounts with more than two decimals are rounded to two.
- Empty titles, amounts of zero and negative amounts are imported, although the app does not accept them as input. A blank group name becomes "Ungrouped".
- The columns after `Description` are found by their names in the header. They may be missing, and unknown ones are ignored.
- A file that has neither one of the headers above nor any row that can be read is refused.
- A row whose title, group, category or type has more than 100,000 characters counts as unreadable. The app could not load it again.
- A file can have up to 20 million characters, which is more than 100,000 expenses.

## What an import does

It adds to the data in the app. It does not change or delete what is there.

**Groups** are matched by identifier, then by exact name. A group that matches neither is created. In files from before version 6, a new group whose name is a month, such as "Mar 2026", becomes a month group.

**Categories and types** are matched by name; capital letters make no difference. One that is missing in the app is created.

**Expenses with an ID** (files from version 5 on) are matched by that ID. If the app already has the expense, the app's version stays, even if it was edited after the export.

**Expenses without an ID** (files from versions 2 to 4) are matched by group, date with time, amount and title. Equal expenses are counted: if the file has three and the app has two, one is added.

Files from versions 2 and 3 have only the day. Their rows match an expense of the same day whatever its time, but expenses with exactly equal dates are used up first. The other way round, a row with a time does not match an expense at 00:00:00, because it may be a second, equal expense of that day.

**Expenses in the trash** that the file contains are taken out of the trash, as they were in the app, instead of being added a second time. If their group is in the trash as well, it comes back too, but only with the expenses in the file.

It follows that:

- Importing the same file twice adds nothing the second time.
- If you import the same data first without and then with times, expenses that have a time are added a second time. An update from version 3 to 4 does not cause this: it stores 00:00:00, which version 4 then exports.
- An expense that was edited, or whose group was renamed, since an old export without IDs is added again as a second expense.
- An expense that was deleted in the app comes back, with or without an ID.

**Rows that cannot be read**, for example because the date or the amount is missing or wrong, are counted and kept in the app, and the rest is imported. Each can then be corrected and added, or removed. Importing the file again does not list a row a second time, nor one that has been corrected. A row with an ID leaves the list by itself when the expense with this ID is in the app again, for example out of the trash. Correcting a row never changes an expense that is not in the trash.

**If the import fails**, for example because the file cannot be opened, nothing is imported.

## Files of version 4 with old rows at the end

When version 4 replaced a longer file, the end of the old content stayed in the file. An import reads those rows too. They can bring back expenses that had been deleted before the export, or add older copies of edited ones, and one cut-off row is usually counted as unreadable. If you replaced a file with version 4, check its end before you import it. Version 5 empties the file before it writes.

## Editing a file by hand

Use a text editor. A spreadsheet program may change the dates when it saves the file. Keep a copy of the original.

Older versions are not made for files from newer ones. Version 5 reads a file from version 6 without losing a row, but adds the ID and the columns after it to the titles, and turns the rows that stand for groups into expenses of 0.00. Version 4 adds the ID to the titles of a file from version 5, and skips the rows that stand for groups.
