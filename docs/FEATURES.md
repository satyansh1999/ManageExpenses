# Features

What ManageExpenses 5.0.0 does. What it does not do is in [LIMITATIONS.md](LIMITATIONS.md).

## Groups

- Every expense belongs to a group, for example a trip, a month or a household.
- Groups can be created, renamed and deleted. Deleting a group deletes its expenses too.
- A group name is unique. Upper and lower case count as different, so "Food" and "food" are two groups.
- The groups screen lists the newest group first.

## Expenses

- An expense has a title, an amount, and a date with a time.
- Expenses can be added, edited and deleted.
- A group shows its expenses, newest first, and their total.
- Amounts have two decimals and go up to 999,999,999.99. They are stored as whole hundredths, so totals are exact.
- Dates are kept as local time without a time zone: travelling does not move an expense to another day.

## Export and import

- Export writes all groups and expenses to one CSV file, in a place you choose with the system file picker.
- Import adds the content of a CSV file to what is already in the app. Files from versions 2 to 5 are accepted.
- Importing the same file twice adds nothing the second time.
- If an import fails, nothing is changed.

The file is described in [DATA_FORMAT.md](DATA_FORMAT.md).

## Deleting everything

One action deletes all groups and expenses in the app. Exported files are not touched.

## Permissions and privacy

The app asks for no permissions and has no internet permission, so it cannot send your data anywhere itself. Android's own backup can still copy the database to your Google account; see [LIMITATIONS.md](LIMITATIONS.md#privacy).
