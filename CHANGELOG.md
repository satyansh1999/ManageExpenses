# Changelog

The newest version is at the top. Dates come from the git history. Versions 1 to 3 all have the version name 1.0 and version code 1 inside the app; "v1" to "v3" are the names of their branches.

## 16.0.0 (version code 19) - 2026-12-25

Backups and CSV files from earlier versions can still be imported.

- **Changed: a new application id**, `io.github.satyanshs.householdbook`. For Android it is a separate app again: it is installed next to version 15 and starts empty. If you have data in version 15, make an encrypted backup there and import it here; see [MIGRATING.md](docs/MIGRATING.md).
- **Fixed:** Google Play Protect blocked Kakei as a fake app. The reason was the name of the Java package, which is now `kakei.expenses`; see [BUILDING.md](docs/BUILDING.md).

Insights:

- **Changed: what is flexible spending.** Until now only recurring expenses counted as fixed. Now the first of these that applies decides:
  1. what you have said about the expense itself, with the new switch "Flexible spending" in its editor,
  2. a recurring expense is not flexible,
  3. a "Want" is flexible,
  4. the category says it, with a switch in its editor under "Categories" in the settings. Rent, Bills and Health start as not flexible, all others as flexible.

  The switch of an expense shows what the app has decided, and the line below it says why. This also applies to the expenses that you already have, so "Fixed or flexible" shows other numbers than before.
- **New:** "3 months" among the times at the top.
- **New:** "Biggest expenses" shows the top 5, 10, 20 or 50.

Compare:

- **New:** "By day" has filters for category, type and tag, in the card of the chart. The other views still compare everything.

Tags:

- **Changed:** a tag disappears by itself when no expense and no recurring expense has it any more. "Undo", and restoring an expense from the trash, bring it back.

Search:

- **Changed:** ⋮ in the list of saved searches opens a small menu with "Rename" and "Delete". The buttons for moving one are gone, because you can drag it; a screen reader still has them as actions.
- **Fixed:** the empty space around "Latest expenses" below the filters.
- **Fixed:** the ✕ on a filter that is set could hardly be seen.

Files:

- The CSV files have a new last column, `Flexible`. Version 15 ignores it, and skips the same in an encrypted backup.
- The database is now version 10.

## 15.0.0 (version code 18) - 2026-12-25

The app is now called **Kakei** (家計), Japanese for the money of a household.

- **Changed: Kakei is a separate app for Android.** It has a new application id, `io.github.satyanshs.kakeiexpensetracker`, so it is installed next to an earlier version and starts empty. The earlier app and its data stay as they are. An encrypted backup from there brings everything along; see [MIGRATING.md](docs/MIGRATING.md).
- **Changed:** encrypted backups end in `.kakei` and name the app inside. Backups (`.mebackup`) and CSV files from earlier versions can still be imported. Earlier versions cannot open the new backups. The database and the CSV files have not changed.
- **New:** a new icon, a house whose inside is a chart.
- **New:** categories and types can be put in your own order: drag a row by its handle in the settings, under "Categories" or "Types". All lists to choose from follow it, also quick add. A new one still goes to the end. A backup brings the order along to a new phone.
- **Changed:** the widget is a round button with a "+" that adds an expense. It no longer shows the total of the month, takes only one cell of the home screen, and is the same with and without the app lock.
- **New:** the sheet that the widget and "New expense" on the app icon open has tags, a note and photos, like the one in the app. With the app lock on, tags have to be typed, because suggestions would show which ones there are.
- **Changed:** release builds are signed with a key of the developer instead of the debug key; see [BUILDING.md](docs/BUILDING.md#signing). An app with the debug key cannot be updated to it: make a backup, uninstall it and import the backup.
- **New:** who made the app, and a kind word, at the end of the settings. There is also a surprise to find.

## 14.1.0 (version code 17) - 2026-12-25

Improvements to 14.0.0. The database, the backups and the CSV files have not changed.

Saved searches:

- **Changed:** "Save search" is a floating button at the bottom right, there as soon as you search. While you scroll down, it shrinks to its icon.
- **Changed:** the bookmarks at the top of the tab Search open a sheet with all saved searches, also during a search. A tap opens one, and "Edit" leads to the list that orders, renames and deletes them. They are no longer above the latest expenses, and the line below the filters is gone, so that more expenses fit on the screen.
- The name of the saved search that is open is the title of the screen. If you have changed something, the button is there again and says "Save…".

Movement:

- Totals roll more slowly, one digit after another, so that you can see them roll. While a finger moves across a chart, they still follow it at once.
- A group opens and closes more smoothly: the card starts and ends gently, while the texts and the list around it fade.

Charts:

- **Changed:** a tap on a day of the calendar opens its expenses at once, as before 14.0.0. To read the days, hold for a moment and move your finger.

## 14.0.0 (version code 16) - 2026-12-25

This version is about how the app feels. What it stores is the same as in 13.1.0: the database, the backups and the CSV files have not changed.

Adding an expense:

- The amount comes first, large, with the number keys open at once. "Next" goes to the title. Choosing a suggested title never replaces an amount, a category or a type that you have entered before.
- The categories that you use most are in a row below, so that most expenses need no second sheet. "All…" shows the others. Quick add over the app lock does not have them, because they would tell what you spend money on.
- The sheet grows out of the "+" button and goes back into it. The new expense then lands in its place in the list and is lit for a moment, the total rolls to its new amount, and "+" is a tick for a second.

Deleting an expense:

- Swipe it to the left, in a group, in the search or behind a chart. With a keyboard, press Delete; a screen reader has an action for it.
- The app no longer asks before it deletes a single expense, also in the editor. "Undo" brings it back for 8 seconds, and the trash for 30 days. If you delete several quickly one after the other, "Undo" is for all of them. It still asks if you have changed something in the editor that Undo could not bring back, and before it deletes several expenses or a group.

Charts, in Insights and Compare:

- **Changed:** a tap on a bar, a day or a month chooses it. "See expenses", which appears below the chart, opens what is chosen. A second tap on it takes the choice back. Before, a tap opened the expenses at once.
- Move a finger across a chart to read it: the large amount follows. When you let go, it goes back to the total or to what is chosen.
- A tap on a name below a chart by month follows that category or type alone.
- The chosen month stays when you change the time or switch between amounts and shares.
- Swipe the calendar to the side for the month before or after. The arrows are still there.

Movement:

- Totals roll, bars and lines move to their new amounts, and rows move to their new places, so that you can see what has changed.
- The card of a group opens into its screen and closes back into it. All other screens share one short movement.
- From Android 14 on, the back gesture shows where it leads before you let go.
- Buttons and cards give way under the finger. The phone vibrates briefly when an expense is saved, when a swipe is far enough to delete, and for each step in a chart, if touch vibration is turned on in the phone.
- If animations are turned off in the phone, nothing moves and everything is there at once.

Looks:

- Totals are stronger, chosen chips stand out more, and rows have a little more space between them.
- If Insights or Compare have nothing to show, a button leads to the groups.

Fixed:

- Turning the phone in the middle of a back gesture could close the app.

Project:

- What moves is in a folder of its own, `ui/motion`. [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#movement) has the rules.
- The tests of the screens no longer run out of memory. Those that open the app several times had left all but the last one open.

## 13.1.0 (version code 15) - 2026-12-24

The app does the same as 13.0.0, and the database is the same.

Project:

- The code is sorted into folders by layer (`data`, `logic`, `lock`, `ui`) and feature, and the tests into the same ones. Before, all 309 classes were in one folder. [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#structure) says what is where.
- The classes that Android remembers by name stay where they were, so the icon, the widget, the shortcut and the background work survive the update. A new test checks this.
- The tests are fewer: 172 classes instead of 190. Those that only drew pictures, that measured time on the computer or that repeated others are gone. What protects data, calculations, the app lock and the screens is still there, and the tests run as much of the code as before, 97.8 % of its lines.
- Each test process now runs 5 classes instead of 8, because the tests of the screens sometimes ran out of memory.

## 13.0.0 (version code 14) - 2026-12-24

How to update without losing data is described in [docs/MIGRATING.md](docs/MIGRATING.md), and everything the app does in [docs/FEATURES.md](docs/FEATURES.md).

This version changes the database, so an older version cannot be installed over it. Make an encrypted backup before you update.

New:

- Tags: your own words for expenses, such as "Goa 2026" or "Work". "Tags" in the editor of an expense opens a field for them; a comma or Enter ends a tag. The app suggests those you have used, first the ones of the last expense with the same title. An expense can have up to 10.
- Parts of a split, each of several new expenses, and recurring expenses can have tags as well. A recurring expense hands its tags on to the expenses it adds.
- Lists show the tags of an expense in a line of their own.
- "Tags", behind ⋮ while expenses are selected, adds and removes tags for all of them, with "Undo".
- A new chip filters by tag: any or all of the chosen ones, or expenses without a tag. The search also finds tags by their names.
- "Tags" in the settings lists all of them with the number of their expenses. There you can rename and delete them, or merge two by giving one the name of the other.
- Saved searches: "Save search" in the tab Search keeps the text, the filters and the order under a name. The first four are on the start of the tab. You can change, order, rename and delete them.

Changed:

- "This month", "Last month" and "This year" in a filter now move on with the calendar, also while a list is open. Before, "This month" chosen in December still showed December in January. The tab Search says "This month" only for these, and the dates for days that you have picked yourself.
- An amount filter keeps the currency in which you typed it. If you change the main currency, the limits are converted, and are the same again when you change back.
- Questions show a long name in their title completely, also with a very large font.

Project:

- The database has version 9: new tables for tags and saved searches, and a column for the tags of rows to fix. What was there stays as it is, and no tags are made from it.
- CSV files have one more column at the end, `Tags`. Versions 8 to 12 import such a file and ignore it.
- Backups have the tags and the saved searches. Versions 7 to 12 can still restore them, version 7 only if all amounts are in rupees; they leave both out.

## 12.0.0 (version code 13) - 2026-12-24

How to update without losing data is described in [docs/MIGRATING.md](docs/MIGRATING.md), and everything the app does in [docs/FEATURES.md](docs/FEATURES.md).

This version changes the database, so an older version cannot be installed over it. Make an encrypted backup before you update.

New:

- "Add several", at the top of a group, adds up to 30 expenses on one screen. Each has its own title, amount, currency, date, category, type, note and photos. "Next" on the keyboard goes on to the next expense. All of them are saved together or none, and "Undo" moves all of them to the trash.
- One receipt for all of them: take or choose a photo once, and every expense gets a copy.
- "Split", in the editor of an expense, divides it into parts with their own title, category, type, date, note and photos. The top of the screen shows the total and what is left to assign, and "Take the rest" gives it to the open part. The split can be saved only when everything is assigned, to the hundredth. "Undo" makes one expense of it again.
- A new expense can be split before it is saved, and a part can be split again. A photo of the expense can become the receipt of all parts.
- Parts of a split have a small icon in lists. When you open one, a line says how many parts there are and what they come to; a tap on it shows all of them, whatever group they are in.

Changed:

- Before a part of a split is deleted, the question says that the other parts stay.

Project:

- The database has version 8: expenses have a column that says which split they are part of. Nothing else in it changes.
- CSV files have one more column at the end, `Split`. Versions 8 to 11 import such a file and ignore it.
- Backups say which expenses are parts of a split. Versions 7 to 11 can still restore them, version 7 only if all amounts are in rupees; the parts are then ordinary expenses.

## 11.0.0 (version code 12) - 2026-12-24

How to update without losing data is described in [docs/MIGRATING.md](docs/MIGRATING.md), and everything the app does in [docs/FEATURES.md](docs/FEATURES.md).

New:

- The tab Insights can be customised. The icon at the top opens a list of its sections: hide those you do not need, show others, and drag them into your order, or move them up and down in steps. Until you change something, the tab is as before.
- Nine new sections for Insights, hidden at first:
  - Month-end estimate: what this month will probably cost, from what is spent, what is still due and your usual pace.
  - Year against year: each month beside the same one a year before.
  - Category shares: how the chosen time is divided among all categories.
  - What changed: which categories went up or down most in the last full month.
  - Biggest expenses: the ten largest. A tap opens the expense.
  - Categories by weekday: on which days each category costs how much.
  - No-spend days: how many days had no expense, and the longest run of them.
  - Fixed or flexible: how much of each month recurring expenses take.
  - Currencies: what was spent in each currency, and what that is worth.
- An encrypted backup now has the settings, too: colours, the total on the first screen, and what is chosen in Compare and Insights. A restore takes over those that you have not set on the phone, and says "Settings were taken over too." The app lock and the automatic backup are never turned on by a restore.

Changed:

- The note about the dates of expenses is at the end of the tab Insights.
- In Insights, the choice of the time is only there if a section that is shown follows it.

Fixed:

- Days of the week says "Choose a longer time." when the chosen dates are too few, and no longer blames the first expense.
- In Insights, the total of a time that does not have whole months says its dates, such as "Dec 10 – 20, 2026". Before, it said "Total of 1 month".
- In Types by month, the share after a long name is no longer cut off with a very large font.

Project:

- The database and the export files are the same as in 10.0.0.
- Backups have an additional part for the settings. Versions 7 to 10 can still restore them; they skip the settings.
- `-PtestForks` runs several test classes at the same time; see [docs/BUILDING.md](docs/BUILDING.md).

## 10.0.0 (version code 11) - 2026-12-24

How to update without losing data is described in [docs/MIGRATING.md](docs/MIGRATING.md), and everything the app does in [docs/FEATURES.md](docs/FEATURES.md).

This version comes from a review of the whole app: fewer taps for what is done every day, no lost places, and the same words everywhere.

New:

- "+" on the first screen adds an expense. It goes to the group of its month, which is created if needed. A new group is behind the folder with the plus, at the top.
- During a trip, or any custom group with a first and a last day, a new expense offers that group.
- A group shows where its money went: a bar of its categories, and a list by category and by type. A tap on a line filters the group.
- Search results show the same, for what is found: the bar follows the text and the filters, and a tap on a line filters the results. So do the expenses behind a chart or a total.
- Arrows in a month lead to the month before and after.
- Expenses can be sorted by the largest amount, in a group and in search results.
- The search starts with the 20 latest expenses.
- Compare can follow the calendar: the latest 3 or 6 months, or this month and a year ago.
- The list of recurring expenses says what they cost together in an average month.
- Long lists of groups have a search field and headings.
- The first screen, as long as it is empty, offers to import a backup.

Changed:

- Back from the expenses of a chart returns to the chart, at the same place. Before, it led to the groups, and the search of the user was lost.
- The tabs are in the order Groups, Insights, Compare, Search.
- Tapping the total on the first screen shows its expenses; its label changes the period. The line below says how much of a month is in other groups.
- Rows in a group are shorter, so that more of them fit. On a wide screen, the total takes less room.
- "Edit" and "Delete" of a group are in a menu behind ⋮, together with "Compare with others".
- Going back from a sheet with changes asks before they are discarded.
- Tapping the amount of an existing expense selects it, so that typing replaces it.
- "+" makes way while a list is scrolled down.
- Messages, such as the one after a deletion, are at the bottom and "+" moves up for them, instead of the message floating above "+". Those with a button such as "Undo" also have a cross to close them, and all can be swiped away to both sides.
- The settings are in the order of their use. "Lock now" is only at the top of the tabs, not there as well.
- Many texts are shorter and clearer. A file is imported, and only the trash restores. "Currency of the app" is "Main currency", and "Unreadable rows" are "Rows to fix".
- Better with a screen reader and with large fonts: headings, chips that grow with the text, and filters that say what they have found.

Project:

- The database, the export files and the backups are the same as in 9.0.0.

## 9.0.0 (version code 10) - 2026-12-24

How to update without losing data is described in [docs/MIGRATING.md](docs/MIGRATING.md), and everything the app does in [docs/FEATURES.md](docs/FEATURES.md).

New:

- A fourth tab, Insights, with five charts of all spending over time. An expense counts in the month of its own date, whatever group it is in.
- Spending by month, with the average of the full months as a dashed line. For 6 months, 12 months, this year, or dates of your choice.
- Categories by month: one as bars, or up to five as lines or added up.
- Types by month, such as need and want, as amounts or as shares of each month.
- A calendar in which the days are darker the more was spent.
- The average of each day of the week, for a time of your choice, with or without recurring expenses.
- A tap on a month, a part of it or a day opens its expenses in the search.

Changed:

- Back leads to the groups from Insights too, as from the other tabs.

Project:

- The database, the export files and the backups are the same as in 8.0.0.

## 8.0.0 (version code 9) - 2026-12-24

How to update without losing data is described in [docs/MIGRATING.md](docs/MIGRATING.md), and everything the app does in [docs/FEATURES.md](docs/FEATURES.md).

New:

- Every expense can have its own currency. The sign in the amount field opens the list; rupees are the default. You type what the currency is worth once, and the app suggests it the next time. Each expense keeps its own rate, and lists show what it is worth below its amount.
- A currency of the app, in the settings under "Money". All totals and comparisons are shown in it. It can be changed at any time; the amounts stay as they were entered.
- A total on the first screen for this month, last month, this year, since a date or of all time. Tap it to change it, or hide it.
- The years on the first screen, and the custom groups, can be opened and closed. The latest year is open at first, and the app remembers what you choose.
- Pressing a group for a moment opens a menu to edit, compare or delete it. The pencil on each group is gone.
- The filters are a row of chips below the search field, each with its own choices, in place of the filter sheet. Every group has the same chips.

Changed:

- Amounts are shown with the sign of their currency.
- Exported CSV files have three new columns: `Currency`, `Rate` and `Rate currency`.
- The filter by date offers this month, last month and this year. "Until a date" alone is replaced by "Between two dates…".

Project:

- Database version 7, with a migration from version 6. All existing amounts are in rupees.
- An encrypted backup that contains other currencies has format 2, which version 7 refuses to restore. With rupees only it can still be restored there.

## 7.1.0 (version code 8) - 2026-12-24

New:

- Expenses can have a negative amount, for example for a refund. It lowers the totals. Type a minus in front of the amount, or use the one in the row of keys above the keyboard. Only zero is still refused.

Changed:

- The sheet for an expense is about half as high: title and amount share a row, category, type, date and group are small chips, and note and photo are two icons beside the buttons. With the keyboard open, everything stays in view. The sheet that opens from the home screen looks the same, and recurring expenses have the same row and chips.
- The first screen no longer shows the total of all groups. The totals of each year, of the custom groups and of each group stay.

Project:

- The database and the export files are the same as in 7.0.0.

## 7.0.0 (version code 7) - 2026-12-24

How to update without losing data is described in [docs/MIGRATING.md](docs/MIGRATING.md), and everything the app does in [docs/FEATURES.md](docs/FEATURES.md).

New:

- An optional app lock with a PIN, on a black screen that does not show what it is. A security question helps if the PIN is forgotten. While the lock is on, the app cannot be seen in the recent apps or in screenshots.
- An encrypted backup: one file with a password that contains everything, also photos, recurring expenses and the trash. Restoring it adds what is missing and changes nothing else.
- An automatic backup, daily, weekly or monthly, in a folder of your choice. The app keeps the newest ones and says so if a backup fails.
- Recurring expenses, every so many days, weeks, months or years. The app adds each one when its day has come. "Repeat" in an expense makes a recurring one from it.
- A widget with the total of the current month and a button to add an expense, and "New expense" when you hold the app icon. With the app lock on, the widget hides the amount. Adding then still needs no PIN, but offers only the categories and types that the app starts with, and no suggestions or groups.
- Notes, and up to 5 photos for each expense. The search finds notes as well.

Changed:

- Import takes encrypted backups as well as CSV files. Backup, export and import are in the new section "Backup" of the settings.
- Exported CSV files have a new column, `Note`.
- "Delete all" also pauses the recurring expenses. "Undo" lets them go on.
- The app uses the library WorkManager for the automatic backup and recurring expenses. It adds permissions that Android grants without asking. The app still has no access to the internet.

Project:

- Database version 6, with a migration from version 5.
- [docs/SECURITY.md](docs/SECURITY.md) describes the app lock and the encryption.

## 6.0.0 (version code 6) - 2026-12-24

How to update without losing data is described in [docs/MIGRATING.md](docs/MIGRATING.md), and everything the app does in [docs/FEATURES.md](docs/FEATURES.md).

New:

- Month groups and custom groups. A month is chosen from a picker, and a custom group can have a first and a last day. Existing groups named like a month, such as "Mar 2026" or "2026-03", become month groups and keep their name.
- The groups screen has a total of all groups and sorts the months by year.
- Categories with an icon and a colour, and the types Need, Want and Savings/Investment. Both can be changed in the settings. Existing expenses start as "Not set".
- Several expenses can be selected to set their category and type, to move them or to delete them.
- The tab Compare shows 2 to 12 groups side by side: totals, categories, types and spending by day.
- The tab Search finds expenses by title and filters them by date, amount, group, category and type.
- Earlier titles are suggested while typing, with their amount, category and type.
- The amount field works out sums such as `120+35`.
- An expense can be duplicated or moved to another group.
- After deleting something, "Undo" brings it back. Deleted groups and expenses stay in the trash for 30 days.
- Rows of an imported file that could not be read are listed in the app, where they can be corrected and added.

Changed:

- New design with tabs for groups, comparison and search. Export, import and "Delete all" have moved from the menu to the settings.
- Light and dark mode and a choice of colour themes. The colours of version 5 are now the theme "Navy". The app follows the mode of the phone; version 5 was always dark.
- "Delete all" moves everything to the trash instead of deleting it at once.
- Exported files have five new columns: `Category`, `Type`, `Kind`, `From` and `To`.
- Importing a file that contains an expense from the trash takes it out of the trash.
- Importing a file from version 2 or 3, which has no times, no longer adds expenses again that the app has with a time on the same day.
- Files in Windows-1252, as Excel saves them, and in UTF-16 are imported with the right letters.

Project:

- Database version 5, with a migration from version 4.
- The tests for the database and the screens run on the computer, with Robolectric. They also draw the screens to pictures.

## 5.0.0 (version code 5) - 2026-12-24

How to update without losing data is described in [docs/MIGRATING.md](docs/MIGRATING.md).

Data:

- Groups are stored in a table of their own. Before, a group was a hidden expense with the title "_" and the amount 0.
- Amounts are stored as whole hundredths, so totals no longer pick up rounding errors.
- Dates are stored in a form that sorts correctly in the database.
- The first start converts the database of version 2, 3 or 4 and keeps every expense. An expense without a group moves to a group called "Ungrouped". If a date cannot be read, the expense gets the date 1 January 1970 and the original text is added to its title.

Export and import:

- Files from versions 2 and 3 can be imported again. Version 4 skipped every row of them, because their dates contain commas that are not quoted.
- Importing the same file twice adds nothing. For this, exported files have a new column, `ID`. Files without it are compared by content.
- A failed import changes nothing. Before, the rows up to the failure stayed in the app.
- The message after an import says how many expenses were added, were already there, or could not be read.
- Expenses with an empty title, zero or a negative amount are imported. Version 4 skipped them.
- Backslashes in imported titles are kept. Version 4 dropped them.
- Exporting over a longer file no longer leaves old rows at its end.
- Export and import run in the background instead of blocking the screen, and continue if the phone is turned.
- A file that is not an export of this app is refused.

Screens:

- Creating and renaming a group and adding and editing an expense happen in a sheet over the list. Errors are shown at the field.
- The date is chosen in a calendar that opens at the date of the expense. Before, it always opened at today, and picking a date also changed the time.
- The app has one dark colour scheme and keeps its content clear of the system bars and the camera cutout.
- Dates are shown in the format of the phone's language.
- Empty lists say how to add something.

Fixes:

- Tapping twice quickly could crash the app or save an expense twice.
- Turning the phone lost changes to an expense, the sort order and open questions, and broke the date picker.
- Creating a group with an existing name, or renaming one to it, silently merged the two groups. Now the app refuses the name.
- When editing an expense, amounts of ten million and more were shown as `1.2E7`.
- Expenses titled "_" were stored and exported, but never shown or added to the total. Groups without a group row were not shown either. Both are visible now.
- Expenses with month names in another language than English, which versions 1 to 3 could write, were sorted wrongly in version 4. Their dates are now converted if the phone still uses that language.
- The app no longer writes group names and imported rows to the system log.

Project:

- Tests for the CSV format, the database conversion and the screens. Two export files, one from version 4 and one in the format of version 3, make sure that old files stay importable.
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

- Export to and import from `expenses.csv` in a folder of the shared storage.
- The application id changed. Android therefore treats v1 as a different app.

## v1 - 2021-11-16

First version, started on 2021-11-03.

- Add, rename and delete groups; add, edit and delete expenses.
- The total of each group.
- Expenses sorted by date.
- Confirmation before deleting.
