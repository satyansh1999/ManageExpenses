# Limitations

Known limitations of version 16.0.0.

## Expenses

- Amounts have two decimals. The largest amount you can enter is 999,999,999.99. A point or a comma can separate the decimals; separators between thousands are not accepted as input.
- Larger amounts from older versions are kept, up to about 92 billion. An amount beyond that is set to this limit when the database is converted, and the original number is added to the title. In an imported file, such a row counts as one that cannot be read.
- An expense from an older version with no title, or with an amount that cannot be entered, is shown and counted. You can change everything else and leave these as they are; if you change the title or the amount, the new one has to be valid.
- The time of an expense cannot be seen or edited.
- An expense has at most 5 photos and a note of at most 2,000 characters. Photos are made smaller, so the original is worth keeping if every detail matters.
- An expense in a month group can have a date outside that month. The comparison by day counts it on the first or last day of the month.

## Several expenses and splitting

- Rows that are not saved are lost if you swipe the app away or restart the phone. The expense that is being split stays as it was.
- There are at most 30 rows, and their order cannot be changed.
- A receipt on 30 expenses is stored 30 times, and is 30 times in every encrypted backup.
- Parts cannot be joined again, except with "Undo" right after splitting. By hand: put the whole amount into one part and delete the others.
- The total, the currency and the rate of a saved expense are fixed while you split it. Change them in the expense first. Photos that it already had can only be removed there, too.
- What a part is worth in the main currency is rounded for each part. The total of a group can therefore change by a few hundredths when a foreign expense is split.
- "Undo" after splitting deletes the photos that the first part got during the split.
- An expense that was split and is then restored from a file can count twice. If you restore a backup or import a CSV file from after the split on a phone that still has the expense undivided, it stays undivided there, and the other parts are added to it. Delete them, or change the amount of the first one. The same happens if you have joined the parts by hand and then import a file that still has them.

## Currencies

- The app never goes online, so it does not know any rate. You type them, and they are only as right as what you type.
- A new rate applies to expenses that are added from then on. To change it for one that is there, open the expense.
- Every amount has two decimals, also in currencies that have none, such as the yen, or three.
- What an expense is worth is rounded to two decimals. The sum can therefore differ by a few hundredths from converting the sum.
- After an update, all amounts are in rupees. If they were in something else, their currency has to be changed one by one.
- Filters by amount compare what an expense is worth in the main currency. If you change the main currency, the limits are converted at the latest rate. Without a rate for their currency nothing is found, and the app says so.
- "Exchange rates" lists every currency; one that has been used cannot be removed from the top of the list.

## Recurring expenses

- They are added when Android lets the app work in the background, which can be hours late, or when you open the app. Force-stopping the app in the settings of the phone stops this until you open it again.
- There is no notification when one is added.
- They rely on the clock of the phone. If it is up to a year ahead, those of the days until then are added and have to be deleted by hand; they are not added again when their day really comes. If it is more than a year ahead, also because the app did not run for so long, they are added only when the app runs on a later day with a clock that still fits. A clock that stays wrong by years for longer than a day is taken for right. The first start after installing the app has nothing to compare the clock with.
- Deleting a recurring expense cannot be undone. The expenses that it has added stay.
- After "Delete all", the recurring expenses stay paused. Restoring groups from the trash does not start them again; only "Undo" does, or you in the list.
- "Repeat" does not copy photos.
- What they cost in a month is an average: a year has 365 days, 52 weeks and 12 months.
- One in another currency is added at the rate that is the latest at that time.

## Widget and adding from the home screen

- The widget always has the colours of the theme Navy, and is light or dark like the home screen, not like the app.
- A new expense cannot be split there, only in the app.
- Choosing "New expense" from the app icon while such a sheet is still open starts an empty one; what was typed is lost. The button of the widget keeps it.
- While the app lock is on, categories, types and groups of your own cannot be chosen there, and your tags are not suggested.

## Categories and types

- An expense has at most one category and one type. To divide an amount between several, [split the expense](FEATURES.md#splitting-an-expense).
- Deleting a category or a type cannot be undone. This also affects expenses in the trash.
- CSV files contain only the names. After an import on another phone, categories that you added or changed have to get their icon, colour and usual type again, and whether they are flexible.
- The names that the app starts with are English in every language, and so are the names of month groups.

## Tags

- A tag has at most 30 characters and no comma or semicolon, and an expense at most 10 tags. One from a file can have more: it keeps them all, but gets no further ones.
- Capital letters make no difference, but accents do: "Goa" and "goa" are the same tag, "Cafe" and "Café" are two.
- Merging and deleting a tag cannot be undone. This also affects expenses in the trash and recurring expenses.
- A tag stays in the list when no expense has it any more, until you delete it.
- There are no totals, charts or shares by tag, and Insights, the total of the first screen and the views of Compare other than "By day" cannot be filtered by one. The first screen, the trash and the list of recurring expenses do not show tags.
- Choosing a suggested title does not fill in the tags of the last time. It only puts them first among the suggestions.
- An expense that the app has keeps its tags in every import and restore, even if it has none. Only a restore into an empty app brings back a tag that was deleted or merged.

## Groups and comparison

- An older version could have two groups for the same month, such as "Mar 2026" and "March 2026". Both become month groups and stay separate. Moving all expenses to one of them joins them.
- A comparison has at most 12 groups, and the view by day is only for months.
- Categories and types whose amounts in a group, or in search results, are below zero in sum have no share in the bar.
- "Latest 3 months" means the latest months that have a group, without those still to come.

## Search

- The search looks at titles, notes and tags, not at the names of groups or categories; those are filters. The whole text has to be in one of them.
- There is no filter for expenses that do not have a certain tag, only for those that have none at all.
- What the total of the first screen, Insights and Compare open has fixed days, also if it is this month. Only a period that you choose with the chip moves on with the calendar.
- There can be up to 50 saved searches; a restore can bring more. Only the tab Search can save one, not a group.
- Deleting a saved search cannot be undone.
- If a tag, category, type or group that a saved search looks for is deleted, that part finds nothing. The app marks the search and never leaves the part out by itself, because that would show more than you asked for.

## Insights

- The sections that follow the chips show at most 36 months, the latest of the chosen time; Year against year at most 12.
- Saturday and Sunday are the weekend, or Friday and Saturday where that is usual. Android knows only Sunday for some countries, such as India; the app counts Saturday there as well.
- Some numbers cannot be opened, because the search has no filter for them: the days of the week, the squares of Categories by weekday, the two parts of Fixed or flexible, No-spend days, and in the Month-end estimate everything that is not spent or entered yet.
- Tapping a name in Categories by weekday shows all expenses of this category, also the recurring ones if the section leaves them out. The section says so.
- A type or a category whose amounts in a month are below zero in sum has no share, and a day below zero looks like one without expenses.
- A bar of types is as high as the sum of the month. If something came back, its parts are drawn smaller than their amounts; the numbers below the chart are exact.
- "Fixed" is only what a recurring expense of the app has added, or was made from. Rent that you typed yourself counts as flexible, also in all months before you set up a recurring expense for it.
- The Month-end estimate is a simple calculation, not a forecast: it knows nothing of what you plan and have not entered. It needs five days of the month. A recurring expense whose currency has no exchange rate is missing in it, and it says so.
- What changed needs three full months of expenses, and never shows the current month.
- Year against year needs expenses from more than a year ago. A month before your first expense says "No data".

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
- These are not in an encrypted backup: the app lock, the list of rows to fix, which years are open on the first screen, and of the automatic backup whether it is on, its folder, its password and whether it makes CSV files.
- A restore only fills in settings that were never chosen on the phone. To get all of them, import the backup before you choose any.
- CSV files have no settings, no saved searches, and no tags of recurring expenses.
- If Android closes the app while it asks for the password of a new encrypted backup, an empty file can stay behind in the place you chose.
- The trash relies on the clock of the phone. If the clock goes back by more than a day or forward by more than 30 days, also because you did not open the app for so long, everything in the trash is kept for 30 more days. A clock that is wrong by less than 30 days, or for several days, can shorten or extend the time.
- What has left the trash can come back only from a backup or an exported file. CSV files do not contain the trash.
- If the phone's storage is full, nothing can be saved. The app says so and keeps what it had.
- If an export fails while it replaces an existing file, that file can be lost. Save every export under a new name; the suggested name is always new.
- There is no synchronisation between devices. Data moves only through a file or Android's own backup and transfer.
- A row of an imported file that could not be read is kept with at most 5,000 characters.
- Files without IDs, from versions 2 to 4, can add expenses twice if something was edited in the app since. Splitting is such an edit: a file from before the split adds the undivided amount again. See [DATA_FORMAT.md](DATA_FORMAT.md#what-an-import-does).
- Files from versions 2 and 3 have no times. Importing such a file first and then one from version 4 with the same data adds expenses twice; the other way round adds nothing.
- A row of a file that was corrected by hand is no longer linked to the other parts of its split, unless the app still had the expense in the trash as a part.
- If two rows to fix have the same ID, they stand for the same expense. Once you have added one, the other leaves the list.

## Updating

- Versions before 15 are another app for Android. Kakei cannot be installed over them, and cannot see their data; it has to be moved with a file, see [MIGRATING.md](MIGRATING.md). The lock, the automatic backup and the widget have to be set up again.
- Version 15 restores a backup from version 16, but without what is flexible spending; it does not say so.
- The way back from Kakei to an earlier version is a CSV file, which has no photos, recurring expenses or settings. Earlier versions refuse its encrypted backups.
- Android refuses to install an older version over a newer one. Going back means uninstalling the app, which deletes its data.
- Version 7 refuses encrypted backups that contain currencies other than rupees, and versions before 7 cannot read any. Versions 7 to 10 restore a backup from version 13 or 14 without its settings, versions 7 to 11 without the links between the parts of a split, and versions 7 to 12 without tags and saved searches; they do not say so. Files exported by version 8 or later do not import cleanly into versions 4 and 5, and lose their currencies in 6 and 7; see [DATA_FORMAT.md](DATA_FORMAT.md#editing-a-file-by-hand).
- Version 1 has no export, so its data cannot be moved.
- Dates that versions 1 to 3 wrote in another language than English are understood only if the phone uses that language when the file is imported; see [MIGRATING.md](MIGRATING.md#what-can-look-different).

## Builds and devices

- An app can be updated only by one that is signed with the same key. Debug builds have the key of the computer they were built on; see [BUILDING.md](BUILDING.md#signing).
- The app is not in any app store and does not update itself.
- It has not been run on versions older than Android 15. For Android 7 to 14 there is only the check by Android Lint that the code uses nothing those versions lack.
- The back gesture shows where it leads only from Android 14 on. It does not when it goes from another tab to the groups, in sheets that may ask about changes, between the steps of setting up the PIN, and on the lock screen.
- If more than 200 rows of a list change at once, they change without moving.
- The interface is in English. Dates and the separators in amounts follow the language of the phone.
