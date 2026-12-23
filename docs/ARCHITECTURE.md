# Architecture

How the code of ManageExpenses 5.0.0 is organised. The app is a single Gradle module, `app`, with one Java package, `androidsamples.java.ManageExpenses`.

## Structure

```
app/build.gradle                 Versions, dependencies, build settings
app/schemas/                     Table layout of every database version, written by Room
app/src/main/AndroidManifest.xml
app/src/main/java/...            The code
app/src/main/res/                Layouts, menus, texts, navigation graph
app/src/test/                    Tests that run on the computer, some with Robolectric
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
| `ManageExpensesApp` | The `Application` class. Creates the repository and applies light or dark mode |
| `MainActivity` | The only activity: toolbar, current screen and tabs. Handles system bars and keyboard |
| `GroupsFragment`, `GroupsViewModel`, `GroupAdapter` | First screen: the groups |
| `CompareFragment`, `SearchFragment` | The first screens of the other two tabs |
| `SettingsFragment`, `SettingsViewModel` | The settings, with export, import and delete all |
| `TransferViewModel`, `TransferMessages` | A running export or import, and the message with its result. They belong to the activity, so the user may leave the settings meanwhile |
| `ThemePrefs`, `ColourTheme`, `ColourThemeSheet`, `ThemeSwatchView` | Light or dark mode and the colour theme |
| `CategoryLook` | The icons and colours for categories and types, with the keys that the database stores |
| `ExpensesFragment`, `ExpensesViewModel`, `ExpenseAdapter` | The expenses of one group and their total |
| `GroupEditorFragment`, `GroupEditorViewModel` | Sheet that creates or renames a group |
| `ExpenseEditorFragment`, `ExpenseEditorViewModel` | Sheet that adds, edits or deletes an expense |
| `EditorSheet` | What both sheets have in common: keyboard, errors, no closing by accident |
| `ConfirmDialog`, `ChoiceDialog` | Asks before deleting or importing; lets the user choose one of a few options |
| `Ui` | Safe navigation on double taps, opening a tab, messages, date format, updating lists |

The shared views are listed under [Design](#design).

## Screen flow

```
Tab Groups                               Tab Compare        Tab Search
GroupsFragment --tap--> ExpensesFragment CompareFragment    SearchFragment
      | + or pencil
      v
GroupEditorFragment (sheet)

From every tab:  ExpenseEditorFragment (sheet)    SettingsFragment (gear in the toolbar)
```

Every tab has its own navigation graph in `res/navigation/`: `nav_groups.xml`, `nav_compare.xml` and `nav_search.xml`. The menu items of the tabs have the ids of these graphs; that is how each tab gets its own back stack. `nav_settings.xml` holds the settings and the screens opened from there, on which the tabs are hidden. `nav_graph.xml` joins the four and has the two actions that work everywhere:

```java
Ui.navigate(this, NavGraphDirections.editExpense(groupId).setExpenseId(expenseId)); // without id: a new one
Ui.navigate(this, NavGraphDirections.openSettings());
Ui.openTab(this, R.id.nav_search, args); // another tab, starting afresh with arguments
```

The Safe Args plugin generates the classes that pass arguments between the screens. Screens pass ids, not whole expenses. Always navigate through `Ui`: it ignores the second tap of a double tap.

What must survive turning the phone is kept in the view models, in `SavedStateHandle` where it must also survive Android closing the app in the background. Questions and the date picker are fragments for the same reason. When a group is deleted, its screen closes by itself, because it observes the group.

## Design

The look is Material 3: calm surfaces, one accent, much space, and amounts that line up at the end of the row. New screens are built from the parts below.

**Colours.** Layouts and code use roles, such as `?attr/colorSurface`, never fixed colours. `Theme.ManageExpenses` with `navy_*` colours is the theme Navy; the others are overlays in `themes_palettes.xml` that replace the roles. A change to a palette must be made in `values` and `values-night`. `PaletteTest` checks that all roles are set and that text on them has a contrast of 4.5:1.

| Use | Role |
|---|---|
| Screen, toolbar | `colorSurface` |
| Rows, cards, tabs | `colorSurfaceContainer` |
| Text; quieter text and icons | `colorOnSurface`; `colorOnSurfaceVariant` |
| Section titles, links, the main button | `colorPrimary` |
| Whatever deletes | `colorError` |
| Selected row | `colorSurfaceContainerHighest` with a frame in `colorPrimary`. Do not put text in `colorPrimary` or `colorError` on it |

The colours of categories (`CategoryLook.Colour.in(context)`) are for icons, dots and bars. They stand out on every surface but are too weak for text, and they must never be the only thing that tells two items apart.

**Measures.** 16dp from the edge of the screen to cards, 24dp to text without a card and inside sheets, 16dp inside cards. Touch targets are at least 48dp. Rows and buttons grow with the text: use `minHeight`, never a fixed height.

**Parts.**

| Part | What it is for |
|---|---|
| `TotalHeaderView` | The total at the top of a screen: `setLabel`, `setAmount`, `setDetail`. Put it in an `AppBarLayout`, as in `fragment_expenses.xml`, so that it scrolls away |
| `Widget.ManageExpenses.RowCard` with `RowContent`, `RowTitle`, `RowDetail`, `RowAmount` | A row of a list; see `item_expense.xml`. For a selection, call `setChecked` on the card and `setRowSelected` on its `CategoryIconView` |
| `AmountRow` | Holds the texts and the amount of a row. Moves the amount below the texts when it needs too much room |
| `item_section_header.xml` | Title of a section in a list, with an optional subtotal |
| `SectionHeader`, `Widget.ManageExpenses.SectionCard` | Title and card of a section on a fixed screen |
| `CategoryIconView` | The round icon of a category, 40dp in rows: `show(icon, colour)` or `showNotSet()` |
| `EmptyStateView` | In place of an empty list: `app:icon`, `app:title`, `app:hint`, or `show(...)` |
| `Widget.ManageExpenses.Chip.Choice`, `.Chip.Filter` | Chips to choose from; chips that show an active filter and remove it |
| `Widget.ManageExpenses.Button.Picker` | A field that opens a picker instead of the keyboard |
| `EditorSheet` with `SheetHeading` and `editor_buttons.xml` | A sheet with text fields. Other sheets extend `BottomSheetDialogFragment`; the theme does the rest |
| `ConfirmDialog.ask`, `.askToDelete`; `ChoiceDialog.ask` | Questions. `askToDelete` has a red button |
| `Ui.showMessage`, `Ui.showLastingMessage` | A message at the bottom, with a button if wanted. It stays when the screen changes |
| `TextAppearance.ManageExpenses.Amount`, `.Amount.Small`, `.Amount.Large` | All amounts. The digits have equal width |
| `SettingRow` | A row of the settings, also with a switch (`app:hasSwitch`) |

For selected rows, `startSupportActionMode` gives a bar that covers the toolbar in the right colours.

**System bars and keyboard.** `MainActivity` keeps the content clear of them and hides the tabs while a keyboard is open. Screens do nothing about insets. A list below a + button needs 88dp of padding at the bottom.

**A new section in the settings** is a `SectionHeader` and a `SectionCard` with `SettingRow`s in `fragment_settings.xml`, and one `setUp...` method in `SettingsFragment`. Its screens go into `nav_settings.xml`.

**Icons** are from Material Icons by Google (Apache License 2.0): outlined for the interface, rounded for categories. To add one for categories, add `ic_cat_<key>.xml`, a text and a line in `CategoryLook`. Existing keys never change.

**Looking at the result.** `ScreenPicturesTest` and `ComponentPicturesTest` draw the screens on the computer, in several themes, sideways and with the largest font, to `app/build/screens`. New screens belong there too. The rule `Screens` opens the app for a test.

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
