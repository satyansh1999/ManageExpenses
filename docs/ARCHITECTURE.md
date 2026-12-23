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
| `ExpenseRepository` | The only way the screens reach the data |
| `CsvBackup` | Reads and writes CSV files. Has no Android dependencies, so it can be tested on the computer |
| `Money` | Converts between amounts as text and hundredths |
| `Converters` | Tells Room how to store dates and ids |
| `LegacyDate` | Reads the dates that versions 1 to 4 wrote |

`MainActivity` is the only activity. The screens are fragments, and `res/navigation/nav_graph.xml` defines how they are connected. The Safe Args plugin generates the classes that pass arguments between them.

## Data flow

```
screen  <--LiveData--  ExpenseRepository  <--  ExpenseDao  <--  SQLite
screen  --change---->  ExpenseRepository  -->  ExpenseDao  -->  SQLite
                       (background thread)
```

- **Reading.** A screen observes `LiveData` from the repository. Room runs the query in the background and sends a new list whenever the table changes. A screen therefore never reloads after a change.
- **Writing.** The repository runs changes one after the other on a single background thread. Methods with a callback deliver the result on the main thread.
- **Export and import** use the same background thread, so they never overlap with another change.

The repository is a singleton that the `Application` class creates at the start of the app.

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
| `title` | TEXT | May be empty in data from versions 1 to 3 |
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
6. Extend `MigrationTest` and run it on a device or emulator.

Never change a migration or a schema file that has been released, and never use `fallbackToDestructiveMigration`: it deletes the user's data when a migration is missing.

## Names that must stay

Some names look out of place. They come from the origin of the project, a journal app.

| Name | Why it stays |
|---|---|
| Application id `androidsamples.java.ManageExpenses` | It is how Android recognises the app. With another id, the update would be installed as a second, empty app |
| Database file `diary_table` | Installed apps have their data in a file with this name. With another name, the app would start empty |
| Java package `androidsamples.java.ManageExpenses` | It could be changed without losing data, but the change would touch every file and bring the user nothing |
