# Architecture

How the code of ManageExpenses 5.0.0 is organised. The app is a single Gradle module, `app`, with one Java package, `androidsamples.java.ManageExpenses`.

## Structure

```
app/build.gradle                 Versions, dependencies, build settings
app/schemas/                     Table layout of every database version, written by Room
app/src/main/AndroidManifest.xml
app/src/main/java/...            The code
app/src/main/res/                Layouts, menus, texts, navigation graph
app/src/test/                    Tests that run on the computer
app/src/androidTest/             Tests that run on a device
docs/                            This documentation
```

The data layer:

| Class | Purpose |
|---|---|
| `ExpenseGroup`, `Expense` | One row of each table. Immutable: to change an expense, build a new one with the same id |
| `ExpenseDao` | All SQL queries |
| `ExpenseDatabase` | The Room database and its migrations |
| `LegacyMigration` | Converts the single table of version 4 to the two tables of version 5 |
| `ExpenseRepository` | The only way the screens reach the data. Also opens the files for export and import |
| `CsvBackup` | Reads and writes CSV text |
| `ImportPlan` | Decides which groups and expenses of a file are new |
| `Money` | Converts between amounts as text and hundredths |
| `LegacyDate` | Reads the dates that versions 1 to 4 wrote |
| `Converters` | Tells Room how to store dates and ids |

`CsvBackup`, `ImportPlan`, `Money` and `LegacyDate` use nothing from Android except annotations, so they are tested on the computer.

The screens:

| Class | Purpose |
|---|---|
| `ManageExpensesApp` | The `Application` class. Creates the repository |
| `MainActivity` | The only activity: a toolbar above the current screen |
| `GroupsFragment`, `GroupsViewModel`, `GroupAdapter` | First screen: the groups, and the menu with export, import and delete all |
| `ExpensesFragment`, `ExpensesViewModel`, `ExpenseAdapter` | The expenses of one group and their total |
| `GroupEditorFragment`, `GroupEditorViewModel` | Sheet that creates or renames a group |
| `ExpenseEditorFragment`, `ExpenseEditorViewModel` | Sheet that adds, edits or deletes an expense |
| `EditorSheet` | What both sheets have in common: keyboard, errors, no closing by accident |
| `ConfirmDialog` | Asks before deleting or importing |
| `Ui` | Safe navigation on double taps, date format, updating lists |

## Screen flow

```
GroupsFragment --tap on a group--> ExpensesFragment
      |                                  |
      + or pencil                        + or tap on an expense
      v                                  v
GroupEditorFragment (sheet)        ExpenseEditorFragment (sheet)
```

`res/navigation/nav_graph.xml` defines these connections. The Safe Args plugin generates the classes that pass arguments between the screens. Screens pass ids, not whole expenses.

What must survive turning the phone is kept in the view models, in `SavedStateHandle` where it must also survive Android closing the app in the background. Questions and the date picker are fragments for the same reason. When a group is deleted, its screen closes by itself, because it observes the group.

## Data flow

```
screen  <--LiveData--  ExpenseRepository  <--  ExpenseDao  <--  SQLite
screen  --change---->  ExpenseRepository  -->  ExpenseDao  -->  SQLite
                       (background thread)
```

- **Reading.** A screen observes `LiveData` from the repository. Room runs the query in the background and sends a new list whenever the table changes. A screen therefore never reloads after a change.
- **Writing.** The repository runs changes one after the other on a single background thread. Methods with a callback deliver the result on the main thread.
- **Export and import** use the same background thread, so they never overlap with another change.

An import reads the whole file, then compares it with the database and adds what is new in one transaction. An export builds the whole file in memory before it opens the target, because opening empties a file that may be the only copy.

The repository is a singleton that `ManageExpensesApp` creates at the start of the app.

## Database

Version 4 of the database, used by version 5 of the app. The file is called `diary_table`.

`expense_groups`

| Column | Type | Content |
|---|---|---|
| `id` | TEXT, primary key | UUID |
| `name` | TEXT, unique | Name of the group |
| `created_at` | TEXT | When the group was created |

`expenses`

| Column | Type | Content |
|---|---|---|
| `id` | TEXT, primary key | UUID |
| `group_id` | TEXT, index | `expense_groups.id`. Deleting a group deletes its expenses |
| `title` | TEXT | May be empty in data from older versions |
| `date` | TEXT, index | When the money was spent |
| `amount_minor` | INTEGER | Amount in hundredths: 12.50 is 1250 |

Dates are stored as `2024-01-31 13:45:00`, in local time without a zone. As text, this form sorts in date order, so SQL can do the sorting.

### Versions of the database

| Database | App | Change |
|---|---|---|
| 1 | v1 to v3 | One table, `diary_table`, with the columns `id`, `group`, `text`, `date`, `amount`. A group is a row with the text `_` and the amount 0 |
| 2 | never released | Indices on `group` and `date` |
| 3 | 4.0.0 | A time is added to dates that had none |
| 4 | 5.0.0 | Separate tables for groups and expenses, exact amounts, sortable dates |

Room runs all missing migrations in order, so an update from v2 goes through 2, 3 and 4.

## Changing the tables

1. Change the `@Entity` class.
2. Raise `version` in the `@Database` annotation of `ExpenseDatabase`.
3. Write a `Migration` from the old to the new version and add it to `MIGRATIONS`.
4. Build once. Room writes the new layout to `app/schemas/androidsamples.java.ManageExpenses.ExpenseDatabase/<version>.json`. Commit this file.
5. Compare the SQL of the migration with that file. Tables, columns and indices must match exactly, or Room refuses to open the database.
6. Extend `MigrationTest` and run it on an emulator, never on a phone with real expenses; see [BUILDING.md](BUILDING.md#commands).

Never change a migration or a schema file that has been released, and never use `fallbackToDestructiveMigration`: it deletes the user's data when a migration is missing.

## Old exports stay importable

Files exported by versions 2 to 4 may be the only copy of someone's expenses. Every later version must be able to import them.

`OldExportsTest` guards this promise. It imports two files in `app/src/test/resources/` and checks the number of expenses and their total:

- `export-v4.csv` was exported by the real version 4.
- `export-v3.csv` has the same data in the format of versions 2 and 3.

Never change these two files. If the test fails, the import code is wrong, not the file. When a new version changes the export format, add an export of the version before it as another file and test it in the same way.

`MigrationTest` checks the other half: it updates databases of all older versions with difficult rows, and checks that their old exports add nothing afterwards.

## Names that must stay

Some names look out of place. They come from the origin of the project, a sample journal app.

| Name | Why it stays |
|---|---|
| Application id `androidsamples.java.ManageExpenses` | It is how Android recognises the app. With another id, the update would be installed as a second, empty app |
| Database file `diary_table` | Installed apps have their data in a file with this name. With another name, the app would start empty |
| Java package `androidsamples.java.ManageExpenses` | It could be changed without losing data, but the change would touch every file and bring the user nothing |
