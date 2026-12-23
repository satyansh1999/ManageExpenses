# Limitations

Known limitations of version 7.0.0.

## Expenses

- Amounts have no currency. If a group mixes currencies, its total is meaningless.
- Amounts have two decimals. The largest amount you can enter is 999,999,999.99, with a point as decimal separator.
- Larger amounts from older versions are kept, up to about 92 billion. An amount beyond that is set to this limit when the database is converted, and the original number is added to the title. In an imported file, such a row counts as unreadable.
- An expense from an older version with no title, or with an amount that cannot be entered, is shown and counted. To save a change to it, you have to give it a valid title and amount.
- The time of an expense cannot be seen or edited.
- An expense has at most 5 photos and a note of at most 2,000 characters. Photos are made smaller, so the original is worth keeping if every detail matters.
- An expense in a month group can have a date outside that month. The comparison by day counts it on the first or last day of the month.

## Recurring expenses

- They are added when Android lets the app work in the background, which can be hours late, or when you open the app. Force-stopping the app in the settings of the phone stops this until you open it again.
- There is no notification when one is added.
- Deleting a recurring expense cannot be undone. The expenses that it has added stay.
- After "Delete all", the recurring expenses stay paused. Restoring groups from the trash does not start them again; only "Undo" does, or you in the list.
- "Repeat" does not copy photos.

## Widget and adding from the home screen

- The widget always has the colours of the theme Navy, and is light or dark like the home screen, not like the app.
- It changes to the new month up to 15 minutes after midnight, or later if the phone is asleep.
- The sheet for a new expense has no note and no photos.
- Choosing "New expense" from the app icon while such a sheet is still open starts an empty one; what was typed is lost. The button of the widget keeps it.
- While the app lock is on, categories, types and groups of your own cannot be chosen there.

## Categories and types

- An expense has at most one category and one type, and cannot be split between two.
- Deleting a category or a type cannot be undone. This also affects expenses in the trash, which the question before does not count.
- CSV files contain only the names. After an import on another phone, categories that you added or changed have to get their icon, colour and usual type again.
- The names that the app starts with are English in every language, and so are the names of month groups.

## Groups and comparison

- An older version could have two groups for the same month, such as "Mar 2026" and "March 2026". Both become month groups and stay separate. Moving all expenses to one of them joins them.
- A comparison has at most 12 groups, and the view by day is only for months.
- The search looks at titles and notes, not at the names of groups or categories; those are filters.

## Privacy

- Android's backup includes the database, because the app allows it (`allowBackup` is true). If backup is switched on for the phone, a copy of your expenses is stored in your Google account. Photos are not in it.
- Exported CSV files are plain text. Anyone who can open the file can read it.
- The app lock hides what is in the app, but does not encrypt it. The database and the photos are protected only by the screen lock and the encryption of the phone; see [SECURITY.md](SECURITY.md#1-what-is-protected-and-from-whom).
- If you forget both the PIN and the answer, the only way back in is to delete the data of the app and import a backup.
- The app lock is not in any backup. On a new phone it has to be turned on again.

## Backup

- The automatic backup is off until you turn it on. Its folder is usually on the same phone, so a lost phone takes the backups with it. Copy one to another place now and then.
- Nobody can open an encrypted backup without its password.
- The automatic backup deletes only files that it remembers making. After you reinstall the app or choose another folder, the older files stay where they are until you delete them.
- The settings of the app, the app lock and the list of unreadable rows are not in a backup.
- If Android closes the app while it asks for the password of a new encrypted backup, an empty file can stay behind in the place you chose.
- What has left the trash can come back only from a backup or an exported file. CSV files do not contain the trash.
- If the phone's storage is full, nothing can be saved. The app says so and keeps what it had.
- If an export fails while it replaces an existing file, that file can be lost. Save every export under a new name; the suggested name is always new.
- There is no synchronisation between devices. Data moves only through a file or Android's own backup and transfer.
- A row of an imported file that could not be read is kept with at most 5,000 characters.
- Files without IDs, from versions 2 to 4, can add expenses twice if something was edited in the app since; see [DATA_FORMAT.md](DATA_FORMAT.md#what-an-import-does).

## Updating

- There is no way back from version 7 to an older version. Older versions cannot read the converted database, and Android refuses to install an older version over a newer one. Going back means uninstalling the app, which deletes its data.
- Older versions cannot read encrypted backups, and files exported by version 7 do not import cleanly into versions 4 and 5; see [DATA_FORMAT.md](DATA_FORMAT.md#editing-a-file-by-hand).
- Version 1 cannot be updated. It has another application id and no export.
- Dates that versions 1 to 3 wrote in another language than English are understood only if the phone uses that language when version 7 converts the database; see [MIGRATING.md](MIGRATING.md#what-can-look-different).

## Builds and devices

- The usual build is signed with the debug key of the computer it was built on. An app built on another computer cannot be installed over it; see [BUILDING.md](BUILDING.md#signing).
- The app is not in any app store and does not update itself.
- It has not been run on versions older than Android 15. For Android 7 to 14 there is only the check by Android Lint that the code uses nothing those versions lack.
- The interface is in English. Only the dates follow the language of the phone.
