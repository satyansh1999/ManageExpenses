# File formats

The files that Kakei writes and reads:

- **CSV**, which every spreadsheet program can open. It has the groups and the expenses with their notes. The code is in `CsvBackup.java` (reading and writing) and `ImportPlan.java` (what an import adds).
- **The encrypted backup**, `.kakei` (`.mebackup` before version 15), which has everything, also the settings. See [below](#the-encrypted-backup).

## The CSV file since version 16

A CSV file in UTF-8 with a header row and seventeen columns. All groups come first, then all expenses, each from old to new. What is in the trash is left out.

```csv
Group,Date,Amount,Description,ID,Category,Type,Kind,From,To,Note,Currency,Rate,Rate currency,Split,Tags,Flexible
Mar 2026,"Sun, Mar 01, 2026 09:30:00",0.00,_,0b0e7a52-6c4e-4a57-9d0e-2f0f6f3c1a11,,,Month,2026-03-01,2026-03-31,,,,,,,
Mar 2026,"Mon, Mar 02, 2026 13:45:00",450.00,"Lunch, two people",7f3c5f0e-1d7b-4c0b-8a55-93b1c7d2e8f4,Food,Need,,,,With Anna,INR,,,,Work,
Mar 2026,"Tue, Mar 03, 2026 20:10:00",12.00,Hosting,1d9a7c34-52a0-4f0e-9c53-6b7f0a5f2e77,Bills,Need,,,,,USD,84.5,INR,,,
Mar 2026,"Wed, Mar 04, 2026 18:20:00",800.00,BigBasket,c2a1f6b8-0e4d-4b7a-9f16-5d3e8a7b1c90,Groceries,Need,,,,,INR,,,5b0c9d2e7a4f4c1e8d6320f1a9b7e4c3,,
Mar 2026,"Wed, Mar 04, 2026 18:20:01",400.00,Birthday present,e84b7d15-3c92-4e6f-a0d8-71f2c5b9e604,Gifts,Want,,,,,INR,,,5b0c9d2e7a4f4c1e8d6320f1a9b7e4c3,"Birthday, Family",Yes
```

| Column | Content |
|---|---|
| `Group` | Name of the group |
| `Date` | Date and time, always in English: `Mon, Jan 01, 2024 13:45:00`. Local time without a time zone |
| `Amount` | Point as decimal separator, two decimals, no thousands separator. As the user entered it, in the currency of the column `Currency` |
| `Description` | Title of the expense, or `_` for a group |
| `ID` | Identifier (UUID) of the group or expense |
| `Category`, `Type` | Of an expense: the names of its category and type. Empty if not set |
| `Kind` | Of a group: `Month` or `Custom` |
| `From`, `To` | Of a group: the first and last day of its month, or the optional dates of a custom group. Always as `2026-03-31` |
| `Note` | Of an expense: its note, which can have several lines. Empty if there is none |
| `Currency` | Of an expense: the three letters of its currency, as in ISO 4217 |
| `Rate`, `Rate currency` | Of an expense in another currency than that of the app: what one unit was worth, and in which currency. `84.5` and `INR` mean 1 USD = 84.5 INR. Else empty |
| `Split` | Of an expense that is part of a split: 32 hexadecimal digits, the same for all of its parts. Without hyphens, unlike `ID`. Else empty |
| `Tags` | Of an expense: the names of its tags in alphabetical order, with a comma and a space between them. Empty if it has none. A name contains no comma, so nothing has to be escaped |
| `Flexible` | Of an expense: `Yes` or `No` if the user has said whether it is flexible spending. Empty if the app decides |

Not in the file: the icons and colours of categories and types, whether a category is flexible, photos, the rules for recurring expenses and their tags, tags that no expense has, saved searches, and the settings of the app. The expenses that a rule has added are in it like all others.

A group is written as a row of its own with the description `_` and the amount `0.00`. Its date is the date the group was created. This keeps empty groups and the order of the groups. All versions wrote groups in this way; only versions from 6 on add `Kind`, `From` and `To`.

A value that contains a comma, a quotation mark or a line break, or that starts or ends with a space, is put in quotation marks. A quotation mark inside it is doubled.

## Files that can be imported

| Written by | Header | Date | Quotation marks | ID |
|---|---|---|---|---|
| v2, v3 | No | `Mon, Jan 01, 2024` | None, although the date contains commas | No |
| 4.0.0 | `Group,Date,Amount,Description` | `Mon, Jan 01, 2024 13:45:00` | Where needed | No |
| 5.0.0 | `Group,Date,Amount,Description,ID` | `Mon, Jan 01, 2024 13:45:00` | Where needed | Yes |
| 6.0.0 | `Group,Date,Amount,Description,ID,Category,Type,Kind,From,To` | `Mon, Jan 01, 2024 13:45:00` | Where needed | Yes |
| 7.0.0, 7.1.0 | `Group,Date,Amount,Description,ID,Category,Type,Kind,From,To,Note` | `Mon, Jan 01, 2024 13:45:00` | Where needed | Yes |
| 8.0.0 to 11.0.0 | As 7.0.0, then `Currency,Rate,Rate currency` | `Mon, Jan 01, 2024 13:45:00` | Where needed | Yes |
| 12.0.0 | As 8.0.0, then `Split` | `Mon, Jan 01, 2024 13:45:00` | Where needed | Yes |
| 13.0.0 to 15.0.0 | As 12.0.0, then `Tags` | `Mon, Jan 01, 2024 13:45:00` | Where needed | Yes |
| 16.0.0 | As 13.0.0, then `Flexible` | `Mon, Jan 01, 2024 13:45:00` | Where needed | Yes |

Files exported by older versions stay importable in later versions. `OldExportsTest` checks this; see [ARCHITECTURE.md](ARCHITECTURE.md#old-exports-stay-importable).

- The encoding is found automatically: UTF-8; Windows-1252, in which Excel on Windows saves CSV files; or UTF-16 with a byte order mark. Single damaged letters in a UTF-8 file do not change how the rest is read.
- A date without a time gets the time 00:00:00. The day of the week is not checked.
- Versions 2 and 3 wrote month names in the language of the phone. English names are always understood, other languages only if the phone is set to that language during the import.
- Commas in group names and titles are understood in files of versions 2 and 3 too, although they are not quoted.
- Amounts with more than two decimals are rounded to two.
- Empty titles and amounts of zero are imported, although the app does not accept them as input. Negative amounts are imported as they are. A blank group name becomes "Ungrouped".
- An amount without a currency is in rupees, as in all files from before version 8. This is so whatever the main currency is.
- A currency with a rate brings the rate along. Without one, the app takes its own latest rate. If it has none, the import adds nothing and says which rate is missing; enter it under "Exchange rates" and try again.
- A value in `Split` that is not 32 hexadecimal digits, with or without the hyphens of an identifier, is ignored. The expense is then imported as part of no split.
- `Tags` is split at commas and semicolons. Number signs at the start of a name and unneeded spaces are left out, and so are empty names and those that are there twice. A name of more than 30 characters is cut off there. An expense can get more than 10 tags in this way, but no more than 1,000.
- `Flexible` is empty for anything but `Yes` and `No`.
- The columns after `Description` are found by their names in the header. They may be missing, and unknown ones are ignored.
- A file that has neither one of the headers above nor any row that can be read is refused.
- A note longer than 2,000 characters is cut off there. The rest of the row is imported as usual.
- A row whose title, group, category or type has more than 100,000 characters counts as unreadable. The app could not load it again.
- A file can have up to 20 million characters, which is more than 100,000 expenses.

## What an import does

It adds to the data in the app. It does not change or delete what is there.

**Groups** are matched by identifier, then by exact name. A group that matches neither is created. In files from before version 6, a new group whose name is a month, such as "Mar 2026", becomes a month group.

**Categories and types** are matched by name; capital letters make no difference. One that is missing in the app is created.

**Tags** are matched in the same way. A missing one is created only if an expense that is added has it, spelled as it first appears in the file.

**Expenses with an ID** (files from version 5 on) are matched by that ID. If the app already has the expense, the app's version stays, even if it was edited after the export. This includes its note, its currency, its rate, its tags and whether it is part of a split. So if the app has an expense that was split only before the export, it stays undivided, and the other parts are added beside it.

**Expenses without an ID** (files from versions 2 to 4) are matched by group, date with time, amount and title. The note and the tags are not compared, and those in the app stay. Equal expenses are counted: if the file has three and the app has two, one is added.

Files from versions 2 and 3 have only the day. Their rows match an expense of the same day whatever its time, but expenses with exactly equal dates are used up first. The other way round, a row with a time does not match an expense at 00:00:00, because it may be a second, equal expense of that day.

**Expenses in the trash** that the file contains are taken out of the trash, as they were in the app, instead of being added a second time. If their group is in the trash as well, it comes back too, but only with the expenses in the file.

It follows that:

- Importing the same file twice adds nothing the second time.
- If you import the same data first without and then with times, expenses that have a time are added a second time. An update from version 3 to 4 does not cause this: it stores 00:00:00, which version 4 then exports.
- An expense that was edited or split, or whose group was renamed, since an old export without IDs is added again as a second expense. After a split, that is the undivided amount.
- An expense that was deleted in the app comes back, with or without an ID.

**Rows that cannot be read**, for example because the date or the amount is missing or wrong, are counted and kept in the app, and the rest is imported. Each can then be corrected and added, or removed. Importing the file again does not list a row a second time, nor one that has been corrected. A row with an ID leaves the list by itself when the expense with this ID is in the app again, for example out of the trash. A corrected row is added with its `Tags`, unless the app had the expense in the trash; then it keeps those it had there. It is added without its `Split`, so as an expense like any other; only if the app had the expense in the trash as a part of a split, it still is one. Correcting a row never changes an expense that is not in the trash.

**If the import fails**, for example because the file cannot be opened, nothing is imported.

## Files of version 4 with old rows at the end

When version 4 replaced a longer file, the end of the old content stayed in the file. An import reads those rows too. They can bring back expenses that had been deleted before the export, or add older copies of edited ones, and one cut-off row is usually counted as unreadable. If you replaced a file with version 4, check its end before you import it. Version 5 empties the file before it writes.

## Editing a file by hand

Use a text editor. A spreadsheet program may change the dates when it saves the file. Keep a copy of the original.

Older versions are not made for files from newer ones. Versions 8 to 11 ignore `Split` and `Tags`, and version 12 ignores `Tags`; none before 16 knows `Flexible`; they read the rest of a file from version 13. Version 7 reads a file from version 8 or later but takes every amount for the same currency. Version 6 also leaves out the notes. Version 5 reads a file from version 6, 7 or 8 without losing a row, but adds the ID and the columns after it to the titles, and turns the rows that stand for groups into expenses of 0.00. Version 4 adds the ID to the titles of a file from version 5, and skips the rows that stand for groups.

## The encrypted backup

A `.kakei` file is encrypted with a password. [SECURITY.md](SECURITY.md#5-the-backup-file) describes the encryption and has a program that decrypts a file without the app. This section describes what is inside. The code is in `BackupContent.java` (reading and writing), `RestorePlan.java` (what a restore adds), `SettingsBackup.java` (the settings) and `BackupJob.java` (the files).

### Content

A ZIP stream:

| Entry | Content |
|---|---|
| `data.json` | Everything except the pictures. Always the first entry |
| `photos/<id>.jpg` | One for each photo, stored without compression |

`data.json` is one object in UTF-8. Values that are not set are left out. Dates are `2026-03-01 09:30:00` in local time, days `2026-03-01`, months `2026-03`; amounts are whole numbers in hundredths; ids are UUIDs.

| Name | Content |
|---|---|
| `format` | 2, or 1 if everything is in rupees |
| `created` | When the backup was made |
| `currencies` | `code`, `rate`, `main`: what one unit is worth in the main currency, as text |
| `types` | `id`, `name`, `colour`, `position` |
| `categories` | `id`, `name`, `icon`, `colour`, `usualType`, `position`, `flexible` |
| `groups` | `id`, `name`, `created`, `kind`, `month`, `from`, `to`, `trashed` |
| `expenses` | `id`, `group`, `title`, `date`, `amount`, `category`, `type`, `note`, `trashed`, `currency`, `rate`, `rateCurrency`, `split`, `flexible` |
| `photos` | `id`, `expense`, `position` |
| `rules` | `id`, `title`, `amount`, `category`, `type`, `note`, `group`, `unit`, `every`, `start`, `end`, `activeFrom`, `paused`, `created`, `currency` |
| `occurrences` | `rule`, `day`, `expense`: the days for which a rule has added an expense, also if that was deleted later |
| `tags` | `id`, `name`: all tags, also unused ones. This and the next three are written since version 13 |
| `expenseTags` | `expense`, `tag`: which expense has which tag, also in the trash |
| `ruleTags` | `rule`, `tag`: the same for the recurring expenses |
| `searches` | `id`, `name`, `content`: the saved searches in their order; see [Saved searches](#saved-searches) |
| `settings` | What the user has chosen in the app; see [Settings](#settings). Written since version 11. Left out if nothing was ever chosen |

`split` is the same for all parts of a split, 32 hexadecimal digits as in the CSV file, also for a part in the trash. Written since version 12; a value that is something else is ignored.

`flexible` is `true` or `false`, written since version 16. An expense has it only if the user has chosen it. Without it, a category gets what a new app says for its name.

`format` is a number, `created` a date and `settings` an object. All others are lists. What is in the trash is included, with the time in `trashed`. The app lock, the folder and the password of the automatic backup, which years are open on the first screen, and the rows of imported files that could not be read are not in the backup.

Unknown names and entries are skipped, so a later version can add some without changing `format`. It must raise `format` only if an older app would lose something important without noticing; older apps then refuse the file. Version 8 did so for currencies, because version 7 would add up dollars and rupees; it still writes format 1 if there are only rupees. An amount without a currency is in rupees.

Versions 7 to 10 skip `settings` and restore everything else, without a message about it. The settings are therefore no reason to raise `format`. Neither is `split`: versions 7 to 11 skip it, and only the link between the parts is lost, no amount. Nor are the tags and saved searches, which versions 7 to 12 skip. They are lists of their own, so no damaged tag can make an expense unreadable.

A backup counts as damaged if an amount is larger than the app can store (9,223,372,036,854 in hundredths), if a rule starts before 1970 or after 2099, or if `activeFrom` is outside the years 0 to 9999. Texts of more than 100,000 characters are cut. A number of more than 1,024 digits makes the whole backup unreadable, wherever it is, also in a place that is skipped; this was so in earlier versions as well. The app never writes any of this. In `tags`, `expenseTags`, `ruleTags` and `searches`, a damaged entry is only left out, and the rest is restored: a tag of an unknown expense, an unknown tag, one that is there twice, or a value of another kind.

### Saved searches

`content` is a JSON object as text, the same as in the database. It has only what the search has set:

| Name | Value |
|---|---|
| `text` | The text that is searched |
| `period` | `THIS_MONTH`, `LAST_MONTH` or `THIS_YEAR`: moves on with the calendar |
| `from`, `to` | Instead of `period`: the first and the last day, each optional |
| `min`, `max`, `currency` | Lowest and highest amount in hundredths, and the currency in which they were typed |
| `categories`, `types`, `groups`, `tags` | Lists of ids. `none` stands for "Not set" and "No tag" |
| `tagMode` | `any` or `all` of the tags; only there with `tags` |
| `currencies` | A list of codes |
| `order` | `NEWEST_FIRST`, `OLDEST_FIRST` or `LARGEST_FIRST` |

An unknown name is ignored. A value that cannot be read finds nothing, as if what it names had been deleted; leaving it out would find more than was asked for.

### Settings

`settings` has only what the user has chosen. What was never touched is left out, so that a restore cannot turn a default into a choice. All names are optional.

| Name | Value |
|---|---|
| `mode` | `system`, `light` or `dark` |
| `colour_theme` | `navy`, `indigo`, `wallpaper`, `nord`, `solarized`, `gruvbox`, `catppuccin`, `rose_pine` or `dracula` |
| `home_total` | The total on the first screen, an object: `home_total` is `this_month`, `last_month`, `this_year`, `since`, `all` or `off`; with `since`, `home_total_from` is the day |
| `compare_view` | The view in Compare: `totals`, `categories`, `types` or `days` |
| `compare` | What Compare compares, an object with one of these: `compare_rule` is `latest_3_months`, `latest_6_months` or `month_and_year_ago`; or `compare_groups` has the ids of the groups, with commas |
| `insights_sections` | The sections that Insights shows, in their order, with commas: `months`, `categories`, `types`, `calendar`, `weekdays`, `estimate`, `year_ago`, `shares`, `changes`, `biggest`, `category_weekdays`, `no_spend`, `fixed`, `currencies`. An empty text means that all are hidden |
| `insights_choices` | What is chosen inside these sections, an object; see below |
| `backup_frequency` | How often the automatic backup runs: `daily`, `weekly` or `monthly` |
| `backup_keep` | How many of its files are kept, a number from 1 to 100 |

The names in `insights_choices`; days are texts such as `2026-03-31`:

| Name | Value |
|---|---|
| `insights_span` | The time of the chips at the top: `3_months`, `6_months`, `12_months`, `this_year` or `dates`; with the days `insights_from` and `insights_until` |
| `insights_categories`, `insights_combined` | Categories by month: the ids of the categories, with commas, and whether they are added up |
| `insights_shares` | Types by month: whether it shows shares instead of amounts |
| `insights_week_span`, `insights_without_recurring` | Days of the week: `4_weeks`, `3_months`, `12_months`, `this_year`, `all` or `dates`, with `insights_week_from` and `insights_week_until`; and whether recurring expenses are left out |
| `insights_grid_span`, `insights_grid_without_recurring` | The same for Categories by weekday, with `insights_grid_from` and `insights_grid_until` |
| `insights_biggest_without_recurring`, `insights_no_spend_without_recurring` | Whether Biggest expenses and No-spend days leave out recurring expenses |
| `insights_biggest_count` | How many Biggest expenses shows: `5`, `10`, `20` or `50` |

A value that is unknown or wrong loses only that setting, never any data. `insights_choices` counts as one setting, and so do `home_total` and `compare`. Days before 1900 or after 2100, and a last day before the first one, are wrong.

### What a restore does

It adds what the app does not have. It changes or deletes nothing, so restoring the same file twice adds nothing the second time.

- **Everything is matched by its id.** Groups outside the trash are also matched by exact name, categories, types and tags also by name without regard to capital letters. Expenses then go to the group, category and type that the app has, and get its tags.
- **What the app has stays as it is**, even if it was edited after the backup. A note that was removed does not come back. An expense or a recurring expense that the app has keeps its tags, also if it has none. An expense that the app has does not become part of a split. If it was split only before the backup was made, it stays undivided, and the other parts are added beside it.
- **What is in the trash in the app** but was not in the backup is taken out of it. What was in the trash in the backup goes to the trash. If its 30 days are over, or its date is in the future because a clock was wrong, it gets 30 new ones.
- **Currencies**: rates that the app has stay. Missing ones are taken from the backup. The app keeps its own currency, and what each expense is worth is worked out in it. An empty app takes over the currency of the backup. If nothing connects the two currencies, nothing is restored, and the app says to enter a rate.
- **Photos** that an expense lacks are added, up to 5. This also brings back photos that were removed from an expense since the backup. A photo whose file the app has lost gets it back, for example after Android's own restore, which leaves the photos out.
- **Recurring expenses** go on where they were. Days for which one has been added are never added again, whether the backup or the app knows of them. Afterwards the app adds what has become due since the backup.
- **Tags** that the app does not have are added only if something new uses them: an expense, a recurring expense or a saved search. An empty app gets all of them.
- **Saved searches** go to the end of the list. One with the same name and the same content as one in the app is not added; with other content it gets a number, such as "Trip (2)". The categories, types, groups and tags in them become those that the app has; what is missing stays missing.
- **Settings** that were never chosen in the app are taken over, each by itself. What was chosen in the app stays. The categories and groups in them become those that the app has; missing ones are left out, and fewer than two groups to compare are no choice. How often the automatic backup runs, and how many files it keeps, are not taken over while it is on. The colours of the wallpaper need Android 12. A restore never turns on the app lock or the automatic backup.
- **In an empty app**, such as on a new phone, the built-in categories and types also get the names and looks from the backup. If one has the name of another that the user had deleted, the deleted one, which every new app has again, takes the free name. If the user has not changed any category or type of the app yet, they also get the order of the backup, and those that are only in the app go to the end. Otherwise new ones go to the end.

**If it fails**, because of a wrong password, a damaged file or full storage, nothing is changed, neither data nor settings. The settings are taken over last, after all of the data. The file is checked completely before anything is read from it. The photos are copied to a folder of their own first, and get to their place in the same step in which the database is changed.
