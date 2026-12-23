# Moving to version 5

How to move from an older version to 5.0.0 without losing data. There are two ways:

1. **Install over the old app.** Version 5 converts the database when you open it. This keeps every expense, and it is the way to try first.
2. **Export, uninstall, install, import.** Only if Android refuses the first way.

Export in both cases. The CSV file is your safety copy, and the conversion cannot be undone.

## Step 1: export from the old version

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

## Step 3: install version 5 over the old app

Do not uninstall the old app. Connect the phone and run this in the project folder:

```sh
./gradlew installDebug
```

If you have an APK file instead, use `adb install -r` and the path of the file.

- **It is installed.** Open the app and compare your groups and totals. You are done; no import is needed. Keep the CSV file.
- **It fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.** The old app was signed with another key, usually because it was built on another computer. The old app and its data are still there. If you can, build version 5 on that computer. Otherwise go to step 4.

If Android Studio offers to uninstall the old app, answer no until you have finished steps 1 and 2: uninstalling deletes the data.

## Step 4: only if Android refuses the update

Uninstalling deletes the data in the app. From then on the CSV file is all you have, so test it first.

1. Install version 5 on an emulator or another phone, import the file there, and compare the groups and totals. The message after the import says how many expenses were added and how many rows could not be read.
2. If rows could not be read, look for them in the file: usually the date is not readable. Correct the date in a text editor, in a copy of the file, and test again with an empty app. The date must look like `Mon, Jan 01, 2024`; leave quotation marks and everything else as they are.
3. Uninstall the old app from your phone.
4. Install version 5 with `./gradlew installDebug`.
5. Copy the file to the phone. In the app, open the menu, choose "Import from CSV" and pick the file.
6. Compare the groups and totals, then export once from version 5. Its files hold an identifier for each expense, which makes later imports more exact.

## What can look different

- A total can be higher than before. Version 4 did not show expenses titled "_" and did not count them in the total; version 5 does both.
- A group can appear that version 4 did not show. Version 4 hid groups that had expenses but no group row of their own, for example after an import.
- Expenses without a group are in a group called "Ungrouped".
- An expense can be dated 1 January 1970, with its original date in the title. This happens if version 5 cannot read the date, for example because versions 1 to 3 wrote the month in a language that the phone no longer uses. Before opening version 5 for the first time, set the phone to the language it had then. For an import the same applies, but there such rows are left out and counted.
- An amount with more than two decimals is rounded to two.

## Importing after updating

If you updated in step 3, importing the file from step 1 adds nothing, because everything is already there. This holds only until you change something: old files have no identifiers, so an expense that you edited or deleted, or whose group you renamed, is added again. See [DATA_FORMAT.md](DATA_FORMAT.md#what-an-import-does).

## Version 1

Version 1 has another application id, so Android treats it as a different app. Version 5 is installed next to it and cannot see its data. Because version 1 has no export either, its expenses have to be typed in again.

## Going back

There is no way back to version 4 with your data; see [LIMITATIONS.md](LIMITATIONS.md#updating).
