# Moving to version 13

How to move from an older version to 13.0.0 without losing data. There are two ways:

1. **Install over the old app.** Version 13 converts the database when you open it, from every version since 2. This keeps every expense, and it is the way to try first.
2. **Export, uninstall, install, import.** Only if Android refuses the first way.

Export in both cases. The exported file is your safety copy, and the conversion cannot be undone: version 13 changes the database, so **version 12 or an older one cannot be installed over it afterwards**.

## Step 1: export from the old version

**Version 7, 8, 9, 10, 11 or 12**

In the settings (the gear), under "Backup", choose "Encrypted backup". It contains everything, also photos and recurring expenses. If you also want a file that you can read, choose "Export to CSV" as well.

**Version 6**

In the settings (the gear), under "Data", choose "Export to CSV" and save under a new name.

**Version 5**

On the groups screen, open the menu, choose "Export to CSV" and save under a new name.

**Version 4**

1. On the groups screen, open the menu and choose "Export Data".
2. Save under a new name. Do not replace an existing file: version 4 does not shorten the file it replaces, so old rows can stay at its end.

**Version 2 or 3**

1. On the groups screen, open the menu and choose "Export Data". The app needs the storage permission for this. On Android 11 and newer, Android calls it access to all files.
2. If the app had to ask for the permission, choose "Export Data" again afterwards.
3. The file is `ManageExpenses/expenses.csv` in the shared storage of the phone. Every export overwrites it.

**Version 1** has no export; see [below](#version-1).

## Step 2: copy the file off the phone

Copy the file to a computer or another safe place, open it there, and check that your groups and latest expenses are in it. If you open it in a spreadsheet program, do not save it from there, because that can change the dates.

With a cable and `adb`, the file of version 2 or 3 is copied like this:

```sh
adb pull /sdcard/ManageExpenses/expenses.csv
```

Also write down the totals of a few groups, to compare them later.

## Step 3: install version 13 over the old app

Do not uninstall the old app. Connect the phone and run this in the project folder:

```sh
./gradlew installDebug
```

If you have an APK file instead, use `adb install -r` and the path of the file.

- **It is installed.** Open the app and compare your groups and totals. You are done; no import is needed. Keep the CSV file.
- **It fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.** The old app was signed with another key, usually because it was built on another computer. The old app and its data are still there. If you can, build version 13 on that computer. Otherwise go to step 4.

If Android Studio offers to uninstall the old app, answer no until you have finished steps 1 and 2: uninstalling deletes the data.

## Step 4: only if Android refuses the update

Uninstalling deletes the data in the app. From then on the CSV file is all you have, so test it first.

1. Install version 13 on an emulator or another phone, import the file there, and compare the groups and totals. The message after the import says how many expenses were added and how many rows could not be read.
2. If rows could not be read, the message leads to a list that shows each of them and the reason. See whether you can fix them there; you will do the same on your phone in step 5.
3. Uninstall the old app from your phone.
4. Install version 13 with `./gradlew installDebug`.
5. Copy the file to the phone. In the app, open the settings (the gear), choose "Import" and pick the file. Fix the rows that could not be read.
6. Compare the groups and totals, then make an encrypted backup. It contains everything, and an identifier for each expense, which files from versions 2 to 4 lack.

## What can look different

After an update from version 12, everything is as before. There are no tags and no saved searches until you make some; words such as "#goa" in a title stay what they are. The editor of an expense has "Tags", and the tab Search has "Save search" as soon as you search. If you had chosen "This month" as a filter and the app still had it open during the update, it keeps the days that it had; choose it again, and it moves on with the calendar.

After an update from version 11, there is more that is new, but nothing else differs. A group has one more button at the top, "Add several", and the editor of an expense has "Split". No expense is part of a split until you split one.

After an update from version 10, there is one more difference still: the tab Insights has nine more sections, which stay hidden until you choose them: tap "9 more sections" at its end, or the icon with the sliders at its top.

After an update from version 9, more of the screens differ, but not the data:

- "+" on the first screen adds an expense. A new group is behind the folder with the plus, at the top.
- The tabs are in the order Groups, Insights, Compare, Search.
- "Edit" and "Delete" of a group are behind ⋮.
- The settings are in another order and some have clearer names: "Currency of the app" is "Main currency", "Unreadable rows" is "Rows to fix".

After an update from version 8, there is also the tab Insights.

After an update from version 7, all of this and:

- All amounts are in rupees and have the sign ₹. No amount and no total changes. If your amounts were in another currency all along, note that choosing it as the main currency converts the totals; the amounts themselves stay in rupees.
- Years before the latest one are closed. Tap a year to open it.
- The total of this month is at the top of the first screen. Tap it to change or hide it.

After an update from version 6, the same is true. The app lock, the automatic backup and recurring expenses are off or empty until you set them up. "Export to CSV" and "Import" have moved to the section "Backup" of the settings.

After an update from version 5 or older:

- Groups named like a month, such as "Mar 2026", "March 2026", "Mar'26" or "2026-03", are month groups. They keep their name and are sorted by month. All others are custom groups, also a month without a year, such as "May". You can change the kind of a group by editing it.
- All expenses have the category and the type "Not set". You can select many at once to set them; see [FEATURES.md](FEATURES.md#several-expenses-at-once).
- The app is light or dark like the phone. For the look of version 5, choose the mode "Dark" in the settings.

After an update from version 2, 3 or 4:

- A total can be higher than before. Version 4 did not show expenses titled "_" and did not count them in the total; later versions do both.
- A group can appear that version 4 did not show. Version 4 hid groups that had expenses but no group row of their own, for example after an import.
- Expenses without a group are in a group called "Ungrouped".
- An expense can be dated 1 January 1970, with its original date in the title. This happens if version 13 cannot read the date, for example because versions 1 to 3 wrote the month in a language that the phone no longer uses. Before opening version 13 for the first time, set the phone to the language it had then. For an import the same applies, but there such rows go to the list of rows to fix.
- An amount with more than two decimals is rounded to two.

## Importing after updating

If you updated in step 3, importing the file from step 1 adds nothing, because everything is already there. This holds only until you change something. An expense that you deleted comes back. Files from versions 2 to 4 have no identifiers, so with them an expense that you edited or split, or whose group you renamed, is added a second time. See [DATA_FORMAT.md](DATA_FORMAT.md#what-an-import-does).

## Moving to another phone

1. On the old phone, open the settings of the app, choose "Encrypted backup" and copy the file to the new phone. If the old phone has a version before 11, update it first, because older versions do not put the settings into the file.
2. On the new phone, install the app. Before you choose any settings there, choose "Import", pick the file and enter the password. Your settings, such as the colours and the sections of Insights, come along; a setting that you have already chosen on the new phone stays as it is there.
3. Compare the groups and totals. Then turn on the app lock and the automatic backup again if you use them. A backup never turns them on.

Keep the old phone as it is until you have compared them.

## Version 1

Version 1 has another application id, so Android treats it as a different app. Version 13 is installed next to it and cannot see its data. Because version 1 has no export either, its expenses have to be typed in again.

## Going back

There is no way back to an older version with your data; see [LIMITATIONS.md](LIMITATIONS.md#updating).
