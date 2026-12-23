# Changelog

The newest version is at the top. Dates come from the git history. Versions 1 to 3 all have the version name 1.0 and version code 1 inside the app; "v1" to "v3" are the names of their branches.

## 5.0.0 (version code 5) - unreleased

Data:

- Groups are stored in a table of their own. Before, a group was a hidden expense with the title "_" and the amount 0.
- Amounts are stored as whole hundredths, so totals no longer pick up rounding errors.
- Dates are stored in a form that sorts correctly in the database.
- Group names are unique. Before, creating or renaming a group to a name that already existed silently merged the two groups.
- The first start converts the database of version 2, 3 or 4. An expense without a group moves to a group called "Ungrouped". If a date cannot be read, the expense gets the date 1 January 1970 and the original text is added to its title.

Export and import:

- The CSV file has a new column, `ID`, so that importing the same file twice adds nothing.
- An import either succeeds as a whole or changes nothing. Before, a failure halfway left part of the file imported.
- Files from versions 2 and 3 can be imported again. Version 4 skipped every row of them, because their dates contain commas that are not quoted.

Fixes:

- Expenses titled "_" were stored and exported, but never shown or added to the total. They are visible now.
- Expenses with month names in a language other than English, which versions 1 to 3 could write, were sorted wrongly in version 4. Their dates are now converted if the phone still uses that language.

Project:

- The documentation is split into a short README and separate files in `docs/`.
- Unused libraries, Eclipse project files and old build settings are removed.
- Lint errors now fail the build.

## 4.0.0 (version code 4) - 2025-11-09

- The minimum is now Android 7.0 (API 24) instead of 5.0 (API 21), and the app targets Android 15 (API 35).
- Export and import use the system file picker. The storage permissions are gone.
- The exported CSV file has a header row and quotes values that contain commas.
- A button in the expense list switches between newest first and oldest first.
- Dates are stored with a time, so that expenses of the same day are sorted by time.
- An expense needs a title of at most 200 characters and an amount above 0, at most 999,999,999.
- Database version 3, with migrations from versions 1 and 2. It adds indices on the group and the date, and a time to old dates.
- The groups screen sorts groups by date, also after an import.
- Static references to the navigation controller are removed.

## v3 - 2022-11-01

- The groups screen shows the latest group first.

## v2 - 2022-07-24

- Export to and import from `ManageExpenses/expenses.csv` in the shared storage.
- The application id changed from `androidsamples.java.DigitalDiary` to `androidsamples.java.ManageExpenses`. Android therefore treats v1 as a different app.

## v1 - 2021-11-16

First version, started on 2021-11-03.

- Add, rename and delete groups; add, edit and delete expenses.
- The total of each group.
- Expenses sorted by date.
- Confirmation before deleting.
