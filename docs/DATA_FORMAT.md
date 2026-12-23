# CSV format

The file that ManageExpenses exports, and the files it can import. The code is in `CsvBackup.java`.

## The file version 5 writes

A CSV file with a header row and five columns:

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
| `ID` | Identifier (UUID). The app uses it to recognise what it already has |

A group is written as a row of its own with the description `_` and the amount `0.00`. Its date is the date the group was created. This keeps empty groups and the order of the groups. Versions 2 to 4 wrote groups in the same way.

A value that contains a comma, a quotation mark or a line break is put in quotation marks, and a quotation mark inside it is doubled.

## What can be imported

| Written by | Header | Date | Quotation marks | ID |
|---|---|---|---|---|
| v2, v3 | No | `Mon, Jan 01, 2024` | None, although the date contains commas | No |
| 4.0.0 | `Group,Date,Amount,Description` | `Mon, Jan 01, 2024 13:45:00` | Where needed | No |
| 5.0.0 | `Group,Date,Amount,Description,ID` | `Mon, Jan 01, 2024 13:45:00` | Where needed | Yes |

- A date without a time gets the time 00:00:00.
- The day of the week is not checked.
- v2 and v3 wrote month names in the language of the phone. English names are always understood, other languages only if the phone is set to that language during the import.
- Because v2 and v3 did not quote anything, a group name with a comma in such a file cannot be told apart from the date.

## What an import does

- It adds to the data in the app. It does not delete or change what is there.
- Groups are matched by name. A group that does not exist yet is created.
- Expenses that are already in the app are left alone, so importing the same file twice adds nothing.
- It is all or nothing: if the import fails, nothing is changed.

## Editing a file by hand

A spreadsheet program may change the dates when it saves the file. Set the `Date` column to text when you open the file, and keep a copy of the original.

Version 4 is not made for files from version 5: it adds the `ID` to the end of each description and skips the rows that stand for groups.
