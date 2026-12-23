# Limitations

Known limitations of version 6.0.0.

## Expenses

- Amounts have no currency. If a group mixes currencies, its total is meaningless.
- Amounts have two decimals. The largest amount you can enter is 999,999,999.99. A point or a comma can separate the decimals; separators between thousands are not accepted as input.
- Larger amounts from older versions are kept, up to about 92 billion. An amount beyond that is set to this limit when the database is converted, and the original number is added to the title. In an imported file, such a row counts as unreadable.
- An expense from an older version with no title, or with an amount that cannot be entered, is shown and counted. You can change everything else and leave these as they are; if you change the title or the amount, the new one has to be valid.
- The time of an expense cannot be seen or edited.
- An expense in a month group can have a date outside that month. The comparison by day counts it on the first or last day of the month.

## Categories and types

- An expense has at most one category and one type, and cannot be split between two.
- Deleting a category or a type cannot be undone. This also affects expenses in the trash.
- CSV files contain only the names. After an import on another phone, categories that you added or changed have to get their icon, colour and usual type again.
- The names that the app starts with are English in every language, and so are the names of month groups.

## Groups and comparison

- An older version could have two groups for the same month, such as "Mar 2026" and "March 2026". Both become month groups and stay separate. Moving all expenses to one of them joins them.
- A comparison has at most 12 groups, and the view by day is only for months.
- The search looks at titles, not at the names of groups or categories; those are filters.

## Privacy

- Android's backup includes the database, because the app allows it (`allowBackup` is true). If backup is switched on for the phone, a copy of your expenses is stored in your Google account.
- Exported CSV files are plain text. Anyone who can open the file can read it.
- The app has no lock, and it does not encrypt the database.

## Backup

- The app does not export by itself. Your own copies are only as recent as your last export.
- The trash relies on the clock of the phone. If the clock goes back by more than a day or forward by more than 30 days, also because you did not open the app for so long, everything in the trash is kept for 30 more days. A clock that is wrong by less than 30 days, or for several days, can shorten or extend the time.
- Recurring expenses rely on the clock too. If it is up to a year ahead, those of the days until then are added and have to be deleted by hand; they are not added again when their day really comes. If it is more than a year ahead, also because the app did not run for so long, they are added only when the app runs on a later day with a clock that still fits. A clock that stays wrong by years for longer than a day is taken for right. The first start after installing the app has nothing to compare the clock with.
- What has left the trash can come back only from an exported file. CSV files do not contain the trash.
- If the phone's storage is full, nothing can be saved. The app says so and keeps what it had.
- If an export fails while it replaces an existing file, that file can be lost. Save every export under a new name; the suggested name is always new.
- There is no synchronisation between devices. Data moves only through a CSV file or Android's own backup and transfer.
- A row of an imported file that could not be read is kept with at most 5,000 characters.
- Files without IDs, from versions 2 to 4, can add expenses twice if something was edited in the app since; see [DATA_FORMAT.md](DATA_FORMAT.md#what-an-import-does).
- Files from versions 2 and 3 have no times. Importing such a file first and then one from version 4 with the same data adds expenses twice; the other way round adds nothing.
- If two unreadable rows have the same ID, they stand for the same expense. Once you have added one, the other leaves the list.

## Updating

- There is no way back from version 6 to an older version. Older versions cannot read the converted database, and Android refuses to install an older version over a newer one. Going back means uninstalling the app, which deletes its data.
- Files exported by version 6 do not import cleanly into versions 4 and 5; see [DATA_FORMAT.md](DATA_FORMAT.md#editing-a-file-by-hand).
- Version 1 cannot be updated. It has another application id and no export.
- Dates that versions 1 to 3 wrote in another language than English are understood only if the phone uses that language when version 6 converts the database; see [MIGRATING.md](MIGRATING.md#what-can-look-different).

## Builds and devices

- The usual build is signed with the debug key of the computer it was built on. An app built on another computer cannot be installed over it; see [BUILDING.md](BUILDING.md#signing).
- The app is not in any app store and does not update itself.
- It has not been run on versions older than Android 15. For Android 7 to 14 there is only the check by Android Lint that the code uses nothing those versions lack.
- The interface is in English. Dates and the separators in amounts follow the language of the phone.
