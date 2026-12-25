# Moving to Kakei

How to move from an earlier version of the app to version 16 without losing data.

Kakei 16 is **a separate app for Android**, also for those who have Kakei 15, because it has a new application id. It is installed next to the earlier one, starts empty and cannot see its data. The earlier app stays as it is, with everything in it, until you uninstall it. So you can move, compare, and take your time.

If you already have version 16 or later, there is nothing to do: install a newer version over it.

## Step 1: make a file in the earlier app

**Version 7 or later**

In the settings (the gear), under "Backup", choose "Encrypted backup". It contains everything, also photos and recurring expenses, and since version 11 your settings. If you also want a file that you can read, choose "Export to CSV" as well.

If you have version 7 to 10, you can install version 14.1 over it first and then make the backup. This brings your settings along too.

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
3. The file is `expenses.csv` in the shared storage of the phone, in the folder with the name of the earlier app. Every export overwrites it.

**Version 1** has no export; its expenses have to be typed in again.

Copy the file to a computer or another safe place as well. If you open a CSV file in a spreadsheet program, do not save it from there, because that can change the dates.

## Step 2: import it in Kakei

1. Install Kakei. The earlier app stays.
2. Open it. Before you choose any settings or add anything, open the settings (the gear), choose "Import" and pick the file. For an encrypted backup, enter its password. In an app that is still empty, your settings and the order and looks of your categories come along.
3. The message after the import says how much was added. If rows of a CSV file could not be read, it leads to a list where you can fix them.
4. Compare the groups and totals with the earlier app.

Importing the same file again adds nothing twice. Files from versions 2 to 4 have no identifiers, so with them an expense that you have edited in Kakei meanwhile is added a second time. See [DATA_FORMAT.md](DATA_FORMAT.md#what-an-import-does).

## Step 3: set up the rest

A backup never turns these on, so do it again if you use them:

- the app lock with its PIN and security question,
- the automatic backup with its folder and password. Turn off the one of the earlier app,
- the widget on the home screen. It is now a "+".

From now on, add expenses only in Kakei.

## Step 4: uninstall the earlier app

Only when everything is in Kakei: uninstalling deletes the data in the earlier app. Make an encrypted backup in Kakei first, and keep the file from step 1 as well.

## What can look different

From version 13 or 14, everything is as before, apart from what the [changelog](../CHANGELOG.md) says. From older versions, the changelog lists what came with each. After an import from version 5 or older:

- Groups named like a month, such as "Mar 2026", "March 2026", "Mar'26" or "2026-03", are month groups and are sorted by month. All others are custom groups. You can change the kind of a group by editing it.
- All expenses have the category and the type "Not set". You can select many at once to set them; see [FEATURES.md](FEATURES.md#several-expenses-at-once).
- All amounts are in rupees. If they were in another currency all along, note that choosing it as the main currency converts the totals; the amounts themselves stay in rupees.

After an import from version 2, 3 or 4:

- A total can be higher than before. Version 4 did not show expenses titled "_" and did not count them in the total; later versions do both.
- A group can appear that version 4 did not show, because it had expenses but no group row of its own.
- A row whose date cannot be read goes to the list of rows to fix, for example because versions 1 to 3 wrote the month in a language that the phone no longer uses.
- An amount with more than two decimals is rounded to two.

## Moving to another phone

1. On the old phone, open the settings of the app, choose "Encrypted backup" and copy the file to the new phone.
2. On the new phone, install Kakei and import the file as in step 2 above. A setting that you have already chosen on the new phone stays as it is there.
3. Compare the groups and totals. Then turn on the app lock and the automatic backup again if you use them.

Keep the old phone as it is until you have compared them.

## Going back

As long as you have not uninstalled the earlier app, it is still there with the data of the day you moved. See also [LIMITATIONS.md](LIMITATIONS.md#updating).
