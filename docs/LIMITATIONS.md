# Limitations

Known limitations of version 5.0.0.

## Expenses

- Amounts have no currency. If a group mixes currencies, its total is meaningless.
- Amounts have two decimals. The largest amount you can enter is 999,999,999.99, with a point as decimal separator.
- Larger amounts from older versions are kept, up to about 92 billion. An amount beyond that is set to this limit when the database is converted, and the original number is added to the title. In an imported file, such a row is skipped.
- An expense from an older version with no title, or with an amount that cannot be entered, is shown and counted. To save a change to it, you have to give it a valid title and amount.
- The time of an expense cannot be seen or edited.
- An expense cannot be moved to another group.

## Privacy

- Android's backup includes the database, because the app allows it (`allowBackup` is true). If backup is switched on for the phone, a copy of your expenses is stored in your Google account.
- Exported CSV files are plain text. Anyone who can open the file can read it.
- The app has no lock, and it does not encrypt the database.

## Backup

- The app does not export by itself. Your own copies are only as recent as your last export.
- Deleting cannot be undone, except by importing a file that still has the expense.
- If the phone's storage is full, saving an expense makes the app stop, and that expense is lost. Expenses saved before are not affected.
- If an export fails while it replaces an existing file, that file can be lost. Save every export under a new name; the suggested name is always new.
- There is no synchronisation between devices. Data moves only through a CSV file or Android's own backup and transfer.
- Files without IDs, from versions 2 to 4, can add expenses twice if something was edited in the app since; see [DATA_FORMAT.md](DATA_FORMAT.md#what-an-import-does).

## Updating

- There is no way back from version 5 to version 4. Version 4 cannot read the converted database, and Android refuses to install an older version over a newer one. Going back means uninstalling the app, which deletes its data.
- Files exported by version 5 do not import cleanly into version 4; see [DATA_FORMAT.md](DATA_FORMAT.md#editing-a-file-by-hand).
- Version 1 cannot be updated. It has another application id and no export.
- Dates that versions 1 to 3 wrote in another language than English are understood only if the phone uses that language at the first start of version 5; see [MIGRATING.md](MIGRATING.md#what-can-look-different).

## Builds and devices

- The usual build is signed with the debug key of the computer it was built on. An app built on another computer cannot be installed over it; see [BUILDING.md](BUILDING.md#signing).
- The app is not in any app store and does not update itself.
- It has not been run on versions older than Android 15. For Android 7 to 14 there is only the check by Android Lint that the code uses nothing those versions lack.
- The interface is in English and always dark. Only the dates follow the language of the phone.
