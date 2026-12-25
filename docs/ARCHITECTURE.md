# Architecture

How the code of Kakei 16.0.0 is organised. The app is a single Gradle module, `app`. Its code is below the Java package `io.github.satyanshs.kakei`.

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

The code is sorted into folders, first by layer and then by feature. Each folder is a Java package below `io.github.satyanshs.kakei`:

| Folder | What is in it |
|---|---|
| Top folder | What Android starts by its name; see [Names that must stay](#names-that-must-stay) |
| `data/model` | One row of each table, and what the queries return |
| `data/database` | The Room database, its queries and its migrations |
| `data/repository` | The repository, what it uses to change data, and what a change returns |
| `data/backup` | CSV files, encrypted backups and the automatic backup |
| `logic/money` | Amounts, currencies and sums |
| `logic/time` | Months, days and periods |
| `logic/text` | Comparing and shortening texts |
| `logic/tags` | The rules for tags |
| `logic/search` | What a search or filter looks for, and the order of its results |
| `logic/insights` | The numbers of the tabs Insights and Compare, and what is chosen there |
| `lock` | The app lock: its rules and its screens |
| `ui/common` | What several screens use |
| `ui/theme` | Light or dark mode and the colour themes |
| `ui/motion` | How things move, and vibration; see [Movement](#movement) |
| `ui/groups` | The first screen, and the editor of a group |
| `ui/expenses` | The list of expenses, and what can be done with selected ones |
| `ui/editor` | The editor of an expense, its fields, and quick adding |
| `ui/photos` | Choosing and showing photos |
| `ui/rows` | Several expenses at once, and splitting one |
| `ui/search` | The tab Search, saved searches and the filter chips |
| `ui/compare` | The tab Compare |
| `ui/charts` | The views that draw charts |
| `ui/insights` | The tab Insights, and the screen Customise |
| `ui/insights/cards` | One class for each section of Insights |
| `ui/labels` | The lists and editors of categories, types and tags |
| `ui/recurring` | Recurring expenses |
| `ui/settings` | The settings |
| `ui/backup` | Export, import, backups, and rows that could not be read |
| `ui/trash` | The trash |

Where a new class belongs:

- Something that is stored, or that stores it, is in `data`. A calculation or rule that needs no screen is in `logic`. What the user sees is in `ui`, in the folder of its feature.
- `ui` uses `logic` and `data`, not the other way round. The exceptions are a few classes that remember a setting, or put it into a backup: settings are in the file of `ThemePrefs`.
- If a second feature needs something of `ui`, it moves to `ui/common`.
- Make a class or method `public` only if another folder needs it.
- A test is in the same folder as what it tests. What several tests share is in `testing`.

A class in the tables below is in the folder of its heading, unless another one stands behind it.

### Top folder

| Class | Purpose |
|---|---|
| `Upkeep` | What has to be done each day, when the app is opened and in the background |
| `KakeiApp` | The `Application` class. Creates the repository, applies light or dark mode, and starts the app lock and the background work |
| `MainActivity` | Toolbar, current screen and tabs. Handles system bars and keyboard. All screens are in it, except those of the app lock and quick adding |
| `QuickAddActivity`, `QuickAddFragment` (`ui/editor`), `QuickAddViewModel` (`ui/editor`) | Adds an expense over the launcher; see [Quick adding and the widget](#quick-adding-and-the-widget) |
| `AddWidget` | The widget |

### `data/model`

| Class | Purpose |
|---|---|
| `ExpenseGroup`, `Expense`, `Category`, `SpendType`, `Tag`, `SavedSearch`, `ImportRow` | One row of each table. Immutable: to change an expense, build a new one with the same id |
| `GroupSummary`, `ExpenseItem`, `TrashItem` | A group with its total, an expense with the names and looks of its labels, an entry of the trash |
| `PeriodTotal` | The total of the first screen, and how much of a month is in other groups |
| `CurrencyRate`, `CurrencyDao` (`data/database`) | A row of the table `currencies`, and its queries |
| `RecurringRule`, `RecurringOccurrence`, `RecurringDao` (`data/database`) | A recurring expense, and the days for which it has been added |
| `RecurringItem`, `RecurringResult` (`data/repository`) | A rule with the names of its labels and group; what a change of a rule returns |

### `data/database`

| Class | Purpose |
|---|---|
| `ExpenseDao` | The SQL queries, except those of the DAOs below |
| `ExpenseDatabase` | The Room database and its migrations |
| `LegacyMigration` | From database 3 to 4: converts the single table to two |
| `CategoriesMigration` | From database 4 to 5: adds categories, types, months, the trash and unreadable rows |
| `NotesMigration` | From database 5 to 6: adds notes, photos and recurring expenses |
| `CurrencyMigration` | From database 6 to 7: adds currencies |
| `SplitMigration` | From database 7 to 8: adds the link between the parts of a split |
| `TagsMigration` | From database 8 to 9: adds tags and saved searches |
| `FlexibleMigration` | From database 9 to 10: adds whether spending is flexible |
| `BuiltInLabels` | The categories and types that a new database starts with, with fixed ids |
| `LegacyDate` | Reads the dates that versions 1 to 4 wrote |
| `Converters` | Tells Room how to store dates and ids |

### `data/repository`

| Class | Purpose |
|---|---|
| `ExpenseRepository` | The only way the screens reach the data. Also opens the files for export and import |
| `GroupResult`, `LabelResult`, `RestoreResult`, `UndoToken` | What a change returns |
| `RowsSaver` | Saves several expenses in one step, splits one, and takes both back. For the repository, inside its transactions |
| `RowsRequest`, `RowsResult`, `RowsUndo`, `StoredExpense` (`data/model`) | What is to be saved, what came of it, what Undo needs for it, and an expense exactly as the database has it |
| `LabelChange` | Which of category and type to set, for one or many expenses |
| `TagStore` | Writes the tags of expenses and rules, changes those of several with Undo, renames, merges, counts and deletes. For the repository, inside its transactions |
| `MergedTags` | Remembers in the preferences file `merged_tags` (only ids) which tag was merged into which, so that the filter of an open screen follows. The repository applies it to every filter that it stores |
| `TagChange`, `TagsChanged`, `TagResult`, `TagUses` (`data/model`) | What to change on several expenses, what came of it, the result of a new name, and what uses a tag |
| `Ordered` | The new order of saved searches, categories and types |
| `SearchStore`, `SavedSearchDao` (`data/database`), `SavedSearchResult` | Saves, replaces, renames, orders and deletes saved searches |
| `ComputedLiveData` | Computes a value in the background again whenever a table changes |
| `PhotoStore`, `PhotoDao` (`data/database`), `ExpensePhoto` (`data/model`) | The files of photos, and which expense they belong to |
| `RecurringExpenses` | Adds what is due, exactly once, and changes rules |

### `data/backup`

| Class | Purpose |
|---|---|
| `SplitLink`, `PartCount` (`data/model`) | How files name a split; how many of its parts are outside the trash |
| `CsvBackup` | Reads and writes CSV text |
| `ImportPlan` | Decides which groups and expenses of a file are new |
| `FileTags` | Finds the tags that a CSV file names, and makes the missing ones |
| `BackupCrypto` | The encryption of backups; see [SECURITY.md](SECURITY.md#5-the-backup-file) |
| `BackupContent`, `RestorePlan` | What is inside an encrypted backup, and what restoring one adds |
| `SettingsBackup` | The settings in it: which are written, whether one from a backup can be used here, and taking them over |
| `BackupJob`, `BackupTarget`, `UriFile`, `BackupResult`, `BackupException` | Writes, checks and restores a backup file, and what comes of it |
| `AutoBackup`, `BackupFolder`, `PasswordBox` | The automatic backup, its folder and its stored password |

### `logic/money`

| Class | Purpose |
|---|---|
| `SplitBill` | What is left to assign of a bill |
| `ExpenseCheck` | What is wrong with a title, an amount or a rate that was typed |
| `Calculator` | Works out what is typed into the amount field |
| `RecurringCost` | What the running recurring expenses cost in an average month |
| `Money` | Converts between amounts as text and hundredths |
| `Rates` | The currency of the app and the rate of every other one. All conversions are here |
| `AppCurrency` | A copy of the main currency in the preferences, for screens that need it at once |
| `Currencies` | Names, signs and the list of all currencies, from Android |

### `logic/time`

| Class | Purpose |
|---|---|
| `Months` | Names of months, the next free month, the date of a new expense |
| `Today` | The date of today, which moves on by itself while a list is open |
| `TripOffer` | The custom group whose days include the date of a new expense |
| `Week` | The first day of the week and the weekend in the country of the phone |
| `RecurringDates` | Works out the days of a rule |

### `logic/text`

| Class | Purpose |
|---|---|
| `Texts` | Compares names and titles: capital letters, accents, unique names |
| `NoteExcerpt` | The part of a note that a search has found |

### `logic/tags`

| Class | Purpose |
|---|---|
| `Tags`, `TagDao` (`data/database`), `ExpenseTag` (`data/model`), `RuleTag` (`data/model`), `TagItem` (`data/model`) | All tags of the app, their queries, which expense or recurring expense has which, and a tag with the number of its expenses; see [Tags and saved searches](#tags-and-saved-searches) |
| `TagNames` | The rules for the names of tags: how one is cleaned, which are the same, where one ends |
| `TagInput`, `TagSuggestions` | A tag that an editor has chosen, by id or as a new name; which ones to offer |

### `logic/search`

| Class | Purpose |
|---|---|
| `SearchFilter`, `SearchFacts`, `SearchResult`, `TitleSuggestion` (`data/model`) | Search, and titles suggested while typing. The filter keeps what the user has chosen, `SearchFacts` what that depends on: the date, the rates and the tags |
| `SearchContent` | What a saved search looks for, as JSON for the database and backups |
| `SortOrder` | The order of the expenses in a group or in search results, and choosing it |

### `logic/insights`

| Class | Purpose |
|---|---|
| `Comparison` | Totals, shares and running totals of 2 to 12 groups |
| `GroupShares` | The shares of the categories and types in one group, or in search results |
| `InsightsData` | Everything that a section of the tab Insights can ask for. Nothing is read or worked out until a shown section observes it |
| `SpendingHistory`, `Spending`, `InsightsTime` | What the sections work with: the date, amount, category and type of all expenses, and the time that the chips at the top choose |
| `Insights` | The numbers of the five sections that are shown at first. They share one calculation, which works out only the parts that are shown, but always reads the categories and types |
| `MonthEstimate`, `YearAgo`, `FixedSpending` | Those of Month-end estimate, Year against year, and Fixed or flexible |
| `FlexibleRule` | Decides whether an expense is flexible spending, and says why. The only place that knows the order of the rules |
| `CategoryShares`, `CategoryChanges`, `CurrencyTotals`, `CurrencySum` (`data/model`) | Those of Category shares, What changed, and Currencies. Biggest expenses is a query |
| `CategoryWeekdays`, `NoSpendDays` | Those of Categories by weekday, and No-spend days |
| `CompareChoice` | Remembers the compared groups, or a `Rule` such as the latest 3 months that is worked out anew each time, and the view across starts of the app. Keeps groups that are in the trash, so that they return with Undo |
| `InsightsSection`, `InsightsLayout` | The list of all 14 sections, and which of them are shown in which order. See [A new section in Insights](#a-new-section-in-insights) |
| `InsightsChoice` | What the sections show: times, categories, and how. Remembered across starts of the app |

### `lock`

| Class | Purpose |
|---|---|
| `AppLock`, `AppLockGuard`, `LockState`, `SecureWindows`, `ShowsWhileLocked` | The app lock: all that the rest of the app needs to know of it, covering every screen, when it locks, no screenshots, and the mark for what may show without the PIN; see [SECURITY.md](SECURITY.md#4-how-locking-works) |
| `LockScreenActivity`, `PinPadView`, `PinBuffer` | The black lock screen, its zones, and the digits typed so far |
| `PinSetupActivity`, `PinSheet`, `SecurityQuestionSheet` | Turning the lock on, asking for the PIN in the settings, and the security question |
| `PinEntryViews`, `QuestionForm`, `SecureBottomSheet`, `SecureTaskViewModel`, `SecurityText` | What these have in common: views, sheets, checking in the background, texts |
| `PinManager`, `PinRules`, `LockoutPolicy`, `CredentialHasher` | Checks and stores the PIN and the answer, says which PINs are allowed and how long to wait after wrong tries |
| `SecurityStore`, `SecurityClock`, `SecurityEnv` | Storage and time for the lock, which tests replace |

### `ui/common`

| Class | Purpose |
|---|---|
| `HideOnScrollBehavior` | Moves the + button away while a list is scrolled down, but not with a screen reader |
| `ShrinkOnScroll` | Makes a floating button with a text as small as its icon meanwhile |
| `ExternalPicker` | Opens a file or folder picker without locking the app, once per double tap |
| `CategoryLook` | The icons and colours for categories and types, with the keys that the database stores |
| `PickerSheet`, `DatePicker` | Choosing categories, types, tags, groups, currencies or a date |
| `Undo` | Offers Undo after something was moved to the trash, added in several rows or split, or after the tags of several expenses were changed. Belongs to the activity, so the message outlives the screen and a rotation. It comes in the sheet that is still open after the change, if there is one, and moves on when that closes |
| `EditorSheet`, `SheetGrowth` | What the sheets with text fields have in common: keyboard, focus, errors, no closing by accident. One that says `fillsScreen` covers the whole screen. One with an `opener` grows out of that button and back into it. The sheet itself closes at once; what shrinks is a picture on the screen below, inside the part that the app lock covers |
| `JustSaved`, `AddTick`, `Sparks` | An editor tells which new expenses it has saved, once they are in the database, and the screen that is there lights them up. "+" is a tick meanwhile. `Sparks` are for the first expense ever |
| `RowListAdapter` | For lists that can be long: compares the old and the new rows in the background, and moves nothing if more than 200 change. A new list of expenses or groups extends it |
| `RollingAmount`, `OneLineAmount` | A total whose digits roll when it changes, but not when it is shown for the first time or is about something else; a large amount that gets smaller to stay on one line |
| `ConfirmDialog`, `ChoiceDialog` | Asks before deleting or importing, with the whole title however long it is; lets the user choose one of a few options |
| `MessageBar` | What messages do beyond a plain snackbar: closing them, and moving the + button up meanwhile |
| `Ui` | Safe navigation on double taps, also in place of a sheet (`navigateInstead`), opening a tab, messages, date format, updating lists. `showDone` is a message with a tick, only for something rare, such as a finished backup |

### `ui/theme`

| Class | Purpose |
|---|---|
| `ThemePrefs`, `ColourTheme`, `ColourThemeSheet`, `ThemeSwatchView` | Light or dark mode and the colour theme |

### `ui/motion`

| Class | Purpose |
|---|---|
| `Motion` | How long things take and how they speed up and slow down; whether animations are on (`isOn`), and whether anyone would see one (`canBeSeen`) |
| `Tween` | Numbers that a view draws and that move from old to new. A second change goes on from where they are |
| `RollingTextView` | A text whose digits roll. Its text is the final one from the start |
| `Entrance` | What happens only once after the start of the app, such as a chart that grows |
| `RowAnimator`, `MovingRows` | Rows that move to their new places, in a `RecyclerView` and in a short list without one |
| `CardToScreen` | A card that grows into its screen and back, while the texts of both fade one after the other. It begins when the new screen has been made, so that no part of it is skipped. The transition of Material cannot be driven by the back gesture |
| `Haptics` | Every vibration, by its meaning |

### `ui/groups`

| Class | Purpose |
|---|---|
| `GroupsFragment`, `GroupsViewModel`, `GroupAdapter` | First screen: a total, and the groups with theirs, the months below a header for each year |
| `OpenSections` | Which years are open on the first screen |
| `HomeTotal`, `HomeTotalChooser`, `Period` (`logic/time`) | Which total the first screen shows, and choosing it. `Period` is shared with the filters |
| `GroupMenuSheet` | What a long press on a group offers, or ⋮ inside it |
| `GroupEditorFragment`, `GroupEditorViewModel`, `MonthPickerView` | Sheet that adds, edits or deletes a group. It can turn a month group into a custom one and back |

### `ui/expenses`

| Class | Purpose |
|---|---|
| `SharesBar`, `SharesSheet` | Where the money went, in a group and in search results: the bar above the list, and "By category" and "By type" behind it. A tap there filters the list. A screen that has the bar is a `SharesSheet.Source` |
| `ExpensesFragment`, `ExpensesViewModel`, `ExpenseAdapter` | The expenses of one group and their total. The search shows its results with the same adapter, and `ExpenseAdapter.showContent` fills a row outside of a list, as in Biggest expenses |
| `RowSwipe`, `NewRows` | Deleting a row by swiping it to the left, with its key and its action for a screen reader; scrolling to new rows and lighting them up |
| `TagLine`, `TagLineView` | The tags in a row of a list: as many whole names as fit, and the one that a search has found first |
| `TagsSheet` | Adds and removes tags of the selected expenses |
| `ExpenseSelection` | Selecting several expenses of a list, and what can be done with them: category and type, tags, move, duplicate, delete |

### `ui/editor`

| Class | Purpose |
|---|---|
| `ExpenseEditorFragment`, `ExpenseEditorViewModel` | Sheet that adds, edits, duplicates, moves or deletes an expense. Without the argument `groupId`, a new expense goes to the group of the month of its date |
| `PartsLine`, `PartsSheet` | The line in the editor of a part, and all parts of a split with their sum. `PartsSheet` itself ignores the second tap of a double tap, because `Ui.navigate` cannot tell the editor below it from the one above |
| `ExpenseFields`, `TitleSuggestions` | What every editor of an expense has: title with suggestions, amount with sums, category and type, and the checks before saving |
| `UsualCategories`, `CategoryRow` | The categories that are used most, and their row in the editors. Quick add has none while the app lock is on |
| `TagField`, `EditedTags` | The field for tags with its chips and suggestions, in the editors, for several expenses and in `TagsSheet`; and what is chosen and typed there, in saved state |
| `CurrencyFields`, `CurrencyChoice`, `SymbolDrawable` | The currency in the amount field and the field for its rate; what is chosen there, in saved state; the sign with its arrow |
| `NotePhotoFields`, `PhotoStrip` (`ui/photos`), `NoteLimit` | The note and the photos in that sheet, and the limit for the length of a note |
| `LabelFields`, `LabelChoice`, `LabelsSheet` (`ui/expenses`) | The fields for category and type, the rule that a category brings its usual type, and the sheet that sets both for several expenses |
| `FlexibleField` | The switch "Flexible spending" and its line in the editor and in quick add, with the layout `view_flexible.xml` |

### `ui/photos`

| Class | Purpose |
|---|---|
| `EditedPhotos`, `PhotoSources` | Which photos the edited expense will have, and how they come from the camera or the photo picker; see [Photos](#photos) |
| `PhotoViewer`, `ZoomView`, `PhotoZoom` | The photos on the full screen. `PhotoZoom` has the calculations, in plain Java |

### `ui/rows`

| Class | Purpose |
|---|---|
| `ExpenseRowsFragment`, `ExpenseRowsViewModel` | The screen that adds several expenses, or splits one, over the whole screen. It has one set of fields, which shows the row that is open. The view model loads what is split and saves |
| `RowsDraft` | All that is typed there, and the rules for new, removed and empty rows. Knows no views; the view model keeps it in saved state |
| `RowsColumn`, `RowsScrollView` | The closed rows around the open one, which never leaves its place, so that the keyboard stays; the list around them, which keeps a height for the same reason |
| `SharedReceipt`, `ReceiptCard`, `PhotoChoiceSheet` (`ui/photos`) | The one receipt of all rows, the card that shows it, and choosing one of the photos of the expense for it |
| `BillDraft`, `SplitBand`, `BillSheet` | The total, currency and rate of what is split; the band at the top with what is left; the sheet that asks for the total of a new expense |
| `SplitStart` | A new expense as its editor has left it, for the split that goes on with it |

### `ui/search`

| Class | Purpose |
|---|---|
| `SearchFragment`, `SearchViewModel` | The tab Search. Its argument `filter` is what the search starts with. Knows which saved search is open, and works out whether it is changed. The screen sets its title itself, because that is the name of the open one; its destination has no label |
| `SavedSearchesSheet`, `SavedSearchText` | The saved searches in a sheet, to open one; one of them in words |
| `SavedSearchesFragment`, `SavedSearchAdapter` | The list of all saved searches, ordered like the sections in Customise |
| `SaveSearchSheet` | Asks for the name of a saved search |
| `FoundExpensesFragment` | The search without its text field, for the expenses behind a bar, a day or a total. It is the destination `found_expenses` in the graphs of Groups, Insights and Compare, so Back returns to where it was opened |
| `FilterBar` | The chips that filter a list, in the tab Search and in a group. The screen owns the `SearchFilter`; the bar shows it and hands back the changed one |
| `FilterTexts` | The words on these chips, also used to describe saved searches |
| `AmountRangeSheet`, `DateRangePicker` (`ui/common`) | Lowest and highest amount; first and last day |

### `ui/compare`

| Class | Purpose |
|---|---|
| `CompareFragment`, `CompareViewModel`, `CompareAdapter` | The tab Compare. A tap on a bar chooses it, and `SeeExpenses` opens its expenses in `FoundExpensesFragment`, inside the tab |

### `ui/charts`

| Class | Purpose |
|---|---|
| `ChartView`, `DayChartView`, `MonthChartView` | Charts with amounts at the side. `MonthChartView` draws bars, pairs of bars, lines or stacks. `ChartView` has the axis and the ways to choose a place: finger, keys, TalkBack. It works out the numbers of a shape first (`ChartShape` in `logic/insights`) and then draws the way to it. A new chart of this kind extends it |
| `SeeExpenses` | The button below a chart that opens what is chosen there |
| `HeatmapView` | A month as a calendar, with a button for TalkBack on each day |
| `WeekdayGridView` | A grid of categories and days of the week, in the shades of `HeatmapView`. TalkBack and the keyboard find each cell |
| `BarView`, `LineKeyView`, `LineLook`, `ChartMath` (`logic/insights`) | The other parts of charts. `ChartMath` has the calculations, in plain Java. Lines differ in colour, dashes and number, because twelve colours cannot all be told apart |

### `ui/insights`

| Class | Purpose |
|---|---|
| `InsightsFragment`, `InsightsViewModel` | The frame of the tab Insights: the chips for the time, and the cards of the shown sections. What a card opens is a `FoundExpensesFragment` inside the tab |
| `ChipSlide` | Lets the colour of the chosen time slide from chip to chip |
| `CustomiseInsightsFragment`, `SectionAdapter`, `SectionDrag` (`ui/common`), `RowButton` (`ui/common`) | The screen Customise, which stores the `InsightsLayout`: its list, dragging a row, here and in the lists of saved searches, categories and types, and a card that a screen reader calls a button |

### `ui/insights/cards`

| Class | Purpose |
|---|---|
| `MonthCard` | What the sections with a chart by month share. `MonthChoice` in `logic/insights` has the rules for what is chosen and followed |
| `InsightsCard`, `InsightsCards` | One section on the screen, and which class shows which section |
| `MonthsCard`, `CategoryMonthsCard`, `TypeMonthsCard`, `FixedCard` | The sections with a chart by month and its numbers as text. They share `MonthCard` and the layout `card_insights_months.xml` |
| `CalendarCard`, `WeekdaysCard`, `EstimateCard`, `YearAgoCard`, `SharesCard`, `ChangesCard`, `BiggestCard`, `CategoryWeekdaysCard`, `NoSpendCard`, `CurrenciesCard` | The other sections |
| `InsightsLine`, `CardAmount`, `WeekTimeChooser` | What several of them have: a line with a name, an amount and a bar; the large amount that follows a finger; the chip with the time of a section by weekday |

### `ui/labels`

| Class | Purpose |
|---|---|
| `LabelsFragment`, `LabelsViewModel`, `LabelAdapter`, `LabelRow` | The list of categories, or of types, and their order |
| `LabelEditorFragment`, `LabelEditorViewModel`, `ChoiceGrid` (`ui/common`) | Sheet that adds, edits or deletes a category or type, with the icons and colours to choose from |
| `TagsFragment`, `TagAdapter` | The list of tags in the settings, with the layouts of the labels |
| `TagEditorFragment`, `TagEditorViewModel` | Sheet that renames, merges or deletes a tag |

### `ui/recurring`

| Class | Purpose |
|---|---|
| `RecurringFragment`, `RecurringViewModel`, `RecurringAdapter`, `RecurringText` | The list of recurring expenses, where one can be paused, and how they are put in words |
| `RecurringEditorFragment`, `RecurringEditorViewModel` | Sheet that adds, edits or deletes a recurring expense. `repeat` opens it over the editor of an expense |

### `ui/settings`

| Class | Purpose |
|---|---|
| `SettingsFragment`, `SettingsViewModel` | The settings, with export, import (`FileImport`) and delete all |
| `LuckyRain` | The surprise behind the version |
| `RateSheet` | Asks for a rate in the settings, also when the currency of the app changes |

### `ui/backup`

| Class | Purpose |
|---|---|
| `FileImport` | Choosing a file and importing it, from the settings and from the empty first screen |
| `ImportRowsFragment`, `ImportRowsViewModel`, `ImportRowAdapter` | The rows of imported files that could not be read |
| `ImportRowEditorFragment`, `ImportRowEditorViewModel` | Sheet that corrects such a row and adds its expense |
| `TransferViewModel`, `TransferMessages` | A running export, import, backup or restore, and the message with its result. They belong to the activity, so the user may leave the settings meanwhile |
| `BackupPasswordSheet`, `KeptSecrets` (`lock`) | Asks for the password of a backup. `KeptSecrets` carries what was typed over a rotation, but not into saved state |
| `AutoBackupFragment`, `AutoBackupViewModel`, `AutoBackupMessages` | The automatic backup: its screen, and the message when the app is opened while backups fail |

### `ui/trash`

| Class | Purpose |
|---|---|
| `TrashFragment`, `TrashViewModel`, `TrashAdapter` | The trash |

### Without Android

`CsvBackup`, `ImportPlan`, `RestorePlan`, `RecurringDates`, `Months`, `Calculator`, `Rates`, `SearchFilter`, `SearchFacts`, `Tags`, `TagNames`, `TagSuggestions`, `FileTags`, `NoteExcerpt`, `SplitBill`, `SplitLink`, `ExpenseCheck`, `Comparison`, `Insights`, `InsightsTime`, `SpendingHistory`, the classes with the numbers of the other sections, and `LegacyDate` use nothing from Android except annotations and ids of texts. Keep it that way: their tests need no Android and take milliseconds.

The shared views are listed under [Design](#design).

## Screen flow

```
Tab Groups                               Tab Insights        Tab Compare        Tab Search
GroupsFragment --tap--> ExpensesFragment InsightsFragment    CompareFragment    SearchFragment
      |                   | bar --> SharesSheet  \-- tap on a bar or day --/
      |                   | arrows --> ExpensesFragment of another month        bar --> SharesSheet
      |                   | Add several --> ExpenseRowsFragment (sheet over the whole screen)
      | total --> FoundExpensesFragment            FoundExpensesFragment
      | folder, or long press or the group's menu --> GroupMenuSheet --Edit-->
      v
GroupEditorFragment (sheet)

InsightsFragment --Customise--> CustomiseInsightsFragment
SearchFragment   --bookmarks--> SavedSearchesSheet --Edit--> SavedSearchesFragment --a tap opens it--> SearchFragment
InsightsFragment --one of Biggest expenses--> ExpenseEditorFragment (sheet)

From every tab:  ExpenseEditorFragment (sheet)    SettingsFragment (gear in the toolbar)

SettingsFragment --> LabelsFragment (categories or types) --> LabelEditorFragment (sheet)
                 --> TagsFragment --> TagEditorFragment (sheet)
                 --> PinSetupActivity, SecurityQuestionSheet (app lock)
                 --> BackupPasswordSheet (encrypted backup, restore)
                 --> AutoBackupFragment --> BackupPasswordSheet
                 --> RecurringFragment --> RecurringEditorFragment (sheet)
                 --> TrashFragment
                 --> ImportRowsFragment --> ImportRowEditorFragment (sheet)

ExpenseEditorFragment --Repeat--> RecurringEditorFragment (sheet over the sheet)
ExpenseEditorFragment --Split---> ExpenseRowsFragment (in its place)
ExpenseEditorFragment --Parts---> PartsSheet --> ExpenseEditorFragment (over the first one)
Widget, shortcut ---------------> QuickAddActivity (task of its own)
```

Every tab has its own navigation graph in `res/navigation/`: `nav_groups.xml`, `nav_insights.xml`, `nav_compare.xml` and `nav_search.xml`. The menu items of the tabs have the ids of these graphs; that is how each tab gets its own back stack. Back from another tab does the same as a tap on Groups, so it leads to the group that was open there. `nav_settings.xml` holds the settings and the screens opened from there, on which the tabs are hidden. `nav_graph.xml` joins the five and has the actions that work everywhere:

```java
Ui.navigate(this, NavGraphDirections.editExpense(groupId).setExpenseId(expenseId)); // without id: a new one
Ui.navigate(this, NavGraphDirections.editExpense(null)); // a new one, in the group of its month
Ui.navigate(this, NavGraphDirections.editExpense(groupId).setCopyOf(expenseId)); // a duplicate
Ui.navigate(this, NavGraphDirections.openRows(groupId)); // several new ones
Ui.navigateInstead(this, NavGraphDirections.openRows(groupId).setSplit(expenseId)); // splits a saved one
Ui.navigate(this, NavGraphDirections.openSettings());
Ui.openTab(this, R.id.nav_search, args); // another tab, starting afresh with arguments
```

The Safe Args plugin generates the classes that pass arguments between the screens. Screens pass ids, not whole expenses. Always navigate through `Ui`: it ignores the second tap of a double tap.

What must survive turning the phone is kept in the view models, in `SavedStateHandle` where it must also survive Android closing the app in the background. Questions and the date picker are fragments for the same reason. When a group is deleted, its screen closes by itself, because it observes the group.

## Design

The look is Material 3: calm surfaces, one accent, much space, and amounts that line up at the end of the row. New screens are built from the parts below.

**Colours.** Layouts and code use roles, such as `?attr/colorSurface`, never fixed colours. `Theme.Kakei` with `navy_*` colours is the theme Navy; the others are overlays in `themes_palettes.xml` that replace the roles. A change to a palette must be made in `values` and `values-night`. `PaletteTest` checks that all roles are set and that text on them has a contrast of 4.5:1.

| Use | Role |
|---|---|
| Screen, toolbar | `colorSurface` |
| Rows, cards, tabs | `colorSurfaceContainer` |
| Text; quieter text and icons | `colorOnSurface`; `colorOnSurfaceVariant` |
| Section titles, links, the main button | `colorPrimary` |
| Whatever deletes | `colorError` |
| Chosen chip | `colorPrimary` with text in `colorOnPrimary` |
| Selected row | `colorSurfaceContainerHighest` with a frame in `colorPrimary`. Do not put text in `colorPrimary` or `colorError` on it |

The colours of categories (`CategoryLook.Colour.in(context)`) are for icons, dots and bars. They stand out on every surface but are too weak for text, and they must never be the only thing that tells two items apart.

**Measures.** 16dp from the edge of the screen to cards, 24dp to text without a card and inside sheets, 16dp inside cards. Touch targets are at least 48dp. Rows and buttons grow with the text: use `minHeight`, never a fixed height.

**Parts.**

| Part | What it is for |
|---|---|
| `TotalHeaderView` | The total at the top of a screen: `setLabel`, `setAmount`, `setDetail`, `setOnChange` if a tap on the label changes what it is about, and `setOnOpen` if a tap on the rest leads somewhere. Put it in an `AppBarLayout`, as in `view_group_header.xml`, so that it scrolls away |
| `Widget.Kakei.RowCard` with `RowContent`, `RowTitle`, `RowDetail`, `RowAmount` | A row of a list; see `item_expense.xml`. For a selection, call `setChecked` on the card and `setRowSelected` on its `CategoryIconView` |
| `AmountRow` | Holds the texts and the amount of a row. Moves the amount below the texts when it needs too much room |
| `item_section_header.xml` | Title of a section in a list, with an optional subtotal and an arrow if it can be closed |
| `SectionHeader`, `Widget.Kakei.SectionCard` | Title and card of a section on a fixed screen |
| `CategoryIconView` | The round icon of a category, 40dp in rows: `show(icon, colour)` or `showNotSet()` |
| `EmptyStateView` | In place of an empty list: `app:icon`, `app:title`, `app:hint`, or `show(...)`; `addButton` for what can be done about it |
| `Widget.Kakei.Chip.Choice` | Chips to choose from, as in Compare |
| `Widget.Kakei.Chip.Filter` in `view_filter_bar.xml` | Chips that open choices, and show and remove what is chosen |
| `Widget.Kakei.Button`, `.Button.Tonal`, `.Button.Tonal.Icon` | Filled and tonal buttons. They give way under the finger (`press_button`), as row cards do (`press_card`) |
| `Widget.Kakei.Button.Picker` | A field that opens a picker instead of the keyboard |
| `Widget.Kakei.Button.Chip` in a `ChipGroup` | The same as small as a chip, for values that usually need no change; see `view_expense_chips.xml`. It shows only the value, so its description must also say what it is |
| `EditorSheet` with `SheetHeading` and `editor_buttons.xml` | A sheet with text fields. `guardsChanges`, `content` and `rememberContent` make Back ask before it discards changes. Other sheets extend `BottomSheetDialogFragment`; the theme does the rest |
| `PickerSheet.categories(key)`, `.types(key)`, `.tags(key)`, `.groups(key)`, `.currencies(key)` with `PickerSheet.onPicked` | A sheet to pick one or several from. More than 10 groups or tags have a search field and headings; `withShortcut` adds a chip above the list |
| `ExpenseSelection` | Makes the rows of an `ExpenseAdapter` selectable: `attach` in `onViewCreated` |
| `TagField` with `view_tags.xml` | The field for tags. Its suggestions are chips in the sheet, never a drop-down list, which would not be hidden from screenshots |
| `Undo.of(fragment).offer(token)` | The message with Undo after a deletion |
| `ConfirmDialog.ask`, `.askToDelete`; `ChoiceDialog.ask`, `.askWhatToDo` | Questions. `askToDelete` has a red button, `askWhatToDo` a list of actions of which none is selected |
| `Ui.showMessage`, `Ui.showLastingMessage`, `Ui.showFailure` | A message at the bottom, with a button if wanted. It stays when the screen changes, and waits while the app is locked. A lasting one also survives a rotation, because its reason is forgotten only when the message goes. A failure is shown inside the open sheet, which would cover it otherwise |
| `TextAppearance.Kakei.Amount`, `.Amount.Small`, `.Amount.Large` | All amounts. The digits have equal width |
| `SettingRow` | A row of the settings, also with a switch (`app:hasSwitch`). `setProblem` shows what is wrong in place of the summary. The summary of a disabled one stays readable, to say why |
| `ExternalPicker.open` | Every picker of files or folders. The camera and the photo picker need `AppLock.openExternal`; `SettingsLockTest` looks for launches without either |

For selected rows, `startSupportActionMode` gives a bar that covers the toolbar in the right colours.

**System bars and keyboard.** `MainActivity` keeps the content clear of them and hides the tabs while a keyboard is open. Screens do nothing about insets. A list below a + button needs 88dp of padding at the bottom.

**A new section in the settings** is a `SectionHeader` and a `SectionCard` with `SettingRow`s in `fragment_settings.xml`, and one `setUp...` method in `SettingsFragment`. Its screens go into `nav_settings.xml`.

### Movement

A movement shows what has changed, and never makes anyone wait for it.

- The state is right at once: texts, descriptions, what is enabled and what a tap does. Only the drawing takes its time. Every movement can be interrupted, and a quick second tap must work.
- `Motion.GLIDE` is for charts and what leaves, `FOLLOW` for digits and what a back gesture drives, `SPRING` for rows, buttons and sheets. Amounts and charts never go too far and back.
- Nothing moves that has not changed, on coming back to a screen or after a rotation.
- With animations turned off, everything is the same and there at once. Ask `Motion.isOn` or use the classes in `ui/motion`, which do.
- Whatever a swipe does also has a key and an action for a screen reader.
- Several things move the same row. A swipe owns `translationX`, which `RowAnimator` therefore leaves alone. The press effect of cards, chips and buttons owns `scaleX` and `scaleY`; do not animate them anywhere else, except for a row that is only just coming in.
- Movements between screens are in `res/animator`, never in `res/anim`, because the back gesture can only drive animators. `MainActivity.onPause` ends a gesture that is still going on: the navigation would fail to save its state.
- Empty screens and lists come gently once after the start of the app; `EmptyStateView` and `Ui.showList` do that by themselves.

### A new section in Insights

1. An entry in `InsightsSection`: its key, which is stored and must never change, a view id from `ids_insights.xml`, two texts, whether it follows the chips at the top, and `shownAtFirst`. Users who have customised the tab find a new section among the hidden ones.
2. A class for its numbers in plain Java, with a method `of(...)`.
3. A card class that extends `InsightsCard`, with `static LiveData<T> load(InsightsData)`. `load` must emit something in every case, also when there is nothing to show, because the tab appears when all of its sections have their numbers. It asks `InsightsData` for what it needs; then a hidden section is neither read nor worked out.
4. Its two lines in `InsightsCards`.
5. A section that does not follow the chips must name its time. A new choice inside a section goes into `InsightsChoice`, and so into the backup; describe it in [DATA_FORMAT.md](DATA_FORMAT.md#settings).

`ScreenScanTest`, `HeadingsTest`, `InsightsAcrossTest` and `CustomiseInsightsTest` go through all sections, so they find a new one by themselves; `InsightsSpeedTest` has to be told of its numbers.

**Icons** are from Material Icons by Google (Apache License 2.0): outlined for the interface, rounded for categories. To add one for categories, add `ic_cat_<key>.xml`, a text and a line in `CategoryLook`. Existing keys never change.

**Looking at the result.** The rule `Screens` opens the app for a test on the computer, and `Screens.picture` saves what it looks like in `app/build/screens`, in any theme, sideways or with the largest font. Use it while you work on a screen. What must hold for every look belongs in a test that measures it, such as `ScreenScanTest`; a test that only draws finds nothing by itself.

## Data flow

```
screen  <--LiveData--  ExpenseRepository  <--  ExpenseDao  <--  SQLite
screen  --change---->  ExpenseRepository  -->  ExpenseDao  -->  SQLite
                       (background thread)
```

- **Reading.** A screen observes `LiveData` from the repository. Room runs the query in the background and sends a new list whenever the table changes. A screen therefore never reloads after a change.
- **Writing.** The repository runs changes one after the other on a single background thread. Methods with a callback deliver the result on the main thread. An editor stays open until the callback has come.
- **Failing.** A change that fails, for example because the storage is full, is rolled back completely. The callback gets `onError`, and `MainActivity` shows the message, in the open sheet if there is one, so a screen only has to make its buttons work again.
- **Export and import** use the same background thread, so they never overlap with another change.
- **Encrypted and automatic backups** have a thread of their own, because they can take minutes. Editing goes on meanwhile. A backup contains the database as it was at one moment. Only the last step of a restore, one transaction, makes other changes wait.
- **Photos** are read and converted on a third thread.

An import reads the whole file, then compares it with the database and adds what is new in one transaction. An export builds the whole file in memory before it opens the target, because opening empties a file that may be the only copy.

The repository is a singleton that `KakeiApp` creates at the start of the app.

`Money.display`, or `Ui.formatAmount` in a screen, formats amounts to read, with the sign of the currency and the separators of the language. `Money.format` is for CSV files and the amount field.

## Currencies

The app never adds up amounts of different currencies. Every expense has `amount_minor` in its own currency, as the user entered it, and `main_minor`, which is what it is worth in the currency of the app. **Every sum, comparison and filter by amount uses `main_minor`**; only the row and the editor of an expense show `amount_minor`.

- `Rates` holds the main currency and what one unit of every other one is worth in it. It is built from the table `currencies`, in which exactly one row is the main one. Every currency that an expense or a rule uses has a row there.
- Rates are decimal text such as "84.5" and are multiplied as `BigDecimal`, so nothing depends on how a `double` rounds. Each expense is rounded once, half up.
- `rate` and `rate_currency` of an expense say what the user entered: one unit was worth so much, in the currency that the app had then. They never change afterwards. `Expense.settled` decides which rate an expense gets when it is saved, and `ExpenseRepository.settle` remembers a new one as the latest.
- Several expenses that are saved together do not go through `settle`, or a rate typed in one row could change the next. Each keeps its own, and the last typed one becomes the latest. The parts of an expense that was saved before get its rate and leave the latest one alone.
- Changing the currency of the app calculates `main_minor` of every expense anew, also in the trash, in one transaction. It starts from `rate` again and not from the last result, so changing there and back gives the same totals.
- If there is no way from one currency to another, `Rates.MissingException` stops the change and nothing is saved.
- The lists read the main currency from `AppCurrency`. The table has the last word: the copy is set in the same step and checked at each start.

The app has no internet permission, so rates always come from the user, from an imported file or from a backup.

## Tags and saved searches

An `Expense` knows nothing of its tags. They are in tables of their own, so no copy of an expense can lose them, and saving one leaves them alone unless the caller hands over a list of `TagInput`. `TagStore` is the only class that writes them.

- `TagNames` alone knows the rules for names; the field, the settings, CSV files and backups all use it. The database does not check that names are unique, because SQLite only knows the letters a to z.
- A list of expenses gets the ids of the tags with a sub-select in its query, not with a join, which would return an expense once for each tag and double the totals. The names come from `Tags`, so renaming one needs no new list.
- A tag that has been deleted by the time an expense is saved is left out. A new name that exists by then becomes that tag.
- Undo of a split and of a change to several expenses restores the tags by their ids, except for deleted ones.

A saved search is content, not a setting: it is in the database and follows the rules of a restore for data. `SearchContent` writes it as JSON, because a later version must be able to read and extend it. **Whatever it cannot read finds nothing.** A part of a filter is never left out by itself, as the list and its total would then show more than was asked for.

A `SearchFilter` with "This month" keeps the name of the `Period` and no days, and an amount keeps its currency. `SearchFacts` turns both into days and amounts of the main currency when the list is worked out. `Today` makes the list do that again after midnight. The names in `Period` and `SortOrder` are stored, so they never change. `SearchFilter` itself is only in the saved state of screens, also in that of older versions: `readResolve` fills in what they did not have.

## Trash and undo

Deleting sets `trashed_at`. After 30 days, a start of the app removes the row for good.

- An expense is in the trash if it has a `trashed_at` **or its group has one**. Deleting a group marks only the group. A query for what the user sees must check both.
- Restoring a group therefore brings back the expenses it had, but not those that were deleted one by one before.
- Restoring an expense whose group is in the trash brings the group back too, and with it the expenses it had when it was deleted. Expenses that had been deleted one by one before stay in the trash.
- A restored group whose name has been taken in the meantime gets a new name with a number.
- The clock of a phone can be wrong. `checkClock` in `ExpenseRepository` remembers its time in the preferences file `trash`. An item goes only if it was already due at an earlier start, at least a day before. If the clock went back, or forward by more than 30 days, everything in the trash is dated anew. A run of the background work counts as a start. The first check on a day uses up that day, so `purgeTrash` has to come before anything else that checks the clock.
- `UndoToken` holds the ids of one deletion. Undo restores exactly these.
- `RowsUndo` is for what `RowsSaver` has added. Undo moves the new expenses to the trash. The expense that was split is written back as it was before, but only if the database still has it as the split has left it and the main currency is the same. Otherwise nothing changes, and the message says why.
- Exports leave the trash out. Imports take it into account; see [DATA_FORMAT.md](DATA_FORMAT.md#what-an-import-does).

Photos stay as long as their expense is in the trash. Their files are deleted after the transaction that deletes the expense for good.

## Photos

`PhotoStore` keeps every photo as `files/photos/<id>.jpg` in the private storage of the app. It writes each picture anew: at most 2,048 pixels on the longer side, turned the right way up, and with nothing but the pixels, so without the place and time that cameras add.

A photo is copied before its expense is saved. Until then no row in the database refers to the file, just as for a file that a crash has left behind. The clean-up at the start of the app therefore deletes a file only if all of this is true:

- no row refers to it,
- the running app has not added it, and no restored screen has called `keep` for it,
- it is at least 7 days old.

In the editor, `EditedPhotos` holds the list of photos. Adding stores a file at once, removing only marks the photo, and nothing else happens until Save hands the ids to the repository. The new files are deleted when the user closes the sheet without saving. That is decided in `onDestroy` of the fragment and not in `onCleared` of the view model: Android also clears view models when it closes the activity behind the camera to get memory, and then the editor comes back and needs its files. A copy that was interrupted by this starts again with the same id, so it cannot leave a second file.

`PhotoSources` opens the camera and the photo picker, always through `AppLock.openExternal`. Neither needs a permission: the camera app writes into one file that it is given access to, and the picker gives access to the chosen pictures only. `<queries>` in the manifest is there to find out whether there is a camera app.

A receipt for several expenses has one file while they are typed. When they are saved, `PhotoStore.copyExactly` first makes a copy for each, with an id worked out from those of the expense and the receipt, so a second try makes no second file. Then one transaction saves all rows. If a copy or the transaction fails, all copies are deleted. Afterwards the file of the receipt goes, unless it is a photo of one of the expenses. `EditedPhotos.handOver` and `takeOver` move photos from an editor to the split, or from one row to another, without a copy.

Whoever changes both files and rows takes `PhotoStore.filesLock` first and starts the transaction inside it, never the other way round. Otherwise two threads could wait for each other.

## Recurring expenses

A `RecurringRule` says what to add and when. Its days are counted from the first one, so a rule that starts on January 31 comes on February 28 and then on March 31.

`recurring_occurrences` has one row for each day that was added. It alone decides whether a day is done, and checking it and adding the expense are one transaction. That is why each expense is added exactly once: also when the app and the background work run at the same time, when the clock is set back, when the user deletes one of the expenses, and after a restore. The id of such an expense is worked out from the rule and the day, so even a CSV import that knows nothing of rules cannot double it.

- **Changing** a rule first adds what was due with the old values, then moves `active_from` to today. Earlier expenses stay as they are.
- **Pausing** works in the same way: the days of the pause are not made up.
- **Deleting** a rule leaves its expenses and its rows in `recurring_occurrences`, so they keep their icon.
- **A wrong clock** could add thousands of expenses. If the clock is more than 366 days ahead of the last time that `checkClock` could confirm, days after that time are not added yet. They are added once the app has run on a later day and the clock still fits, so nothing is missing after a long time without the app. A new rule is not held back, because its screen says how many expenses it adds.
- **Repeating** an existing expense makes a rule whose first occurrence is that expense. The rule takes over the note but not the photos. Repeating it again opens the rule that exists.
- **"Delete all"** pauses all rules in the same transaction, because they would soon fill the app again. `UndoToken` holds exactly the rules it has paused, and Undo lets those go on as if nothing had happened, including days that have passed since.
- An expense goes to its fixed group or, if there is none or it was deleted, to the month group of its date, which is created if missing.

## Quick adding and the widget

The widget and the launcher shortcut (`res/xml/shortcuts.xml`) open `QuickAddActivity`. It shows one sheet and opens no other screen. It has a task of its own, so "back" leads to the launcher and never into the app. The expense goes to the month group of its date, which is created if missing, or to a group that the user chooses. The sheet is made of the same parts as the one in the app (`ExpenseFields`, `TagField`, `NotePhotoFields`) and has all that it has for a new expense, except the split, which needs a screen of the app.

Quick adding never asks for the PIN. While the app lock is on, it must therefore show nothing that is stored: no suggestions, no groups, and of the categories and types only the built-in ones that still have their first names. Tags can be typed, but the field neither suggests any nor tells whether a name is one. Views that other screens use too, such as `PickerSheet`, `LabelFields` and `TagField`, ask `QuickAddActivity.hidesData`. Turning the lock on closes an open sheet, and a sheet saved before that is not restored.

`AddWidget` is only a button for this. It shows no data, so nothing has to update it. The launcher draws it, so its layout has only simple views, and its colours are those of Navy, light or dark like the launcher. The circle is part of the picture (`ic_widget_add`), so it stays one in a cell that is not square.

## Backups

[DATA_FORMAT.md](DATA_FORMAT.md#the-encrypted-backup) describes the file and the rules of a restore. `BackupJob` reads the file again after writing it, and deletes it if anything is wrong. Photos pass through piece by piece, so their number does not matter for the memory.

`AutoBackup` writes to a folder that the user has chosen with the file picker of Android. It remembers which files it has created. It deletes only those, only while they still have the same name and size, and only after a newer one is complete. It never lists the folder.

The app asks for a password last, after the file or folder has been chosen. It then goes straight to the thread that needs it, which works on a copy and overwrites it, so nothing has to keep a password while a picker is open.

`Upkeep` empties the trash, adds recurring expenses and then runs the automatic backup if one is due. This happens when a screen opens for the first time on a day and, for users who have a recurring expense or the automatic backup, every 6 hours with WorkManager. Android may delay this work, which is why opening the app does the same. Both ways use the same threads and check for themselves what is due, so they may overlap.

**Settings.** `SettingsBackup.collect` writes what the user has chosen. A restore takes settings over last, when the transaction with the data is through, so nothing in them can harm it. This takes two steps, each on the thread that also makes the changes of the user: how often the automatic backup runs and how many files it keeps on the backup thread, all others on the main thread. `SettingsBackup.restored()` then tells the open screens, and `MainActivity.showNewLook()` applies another theme. **Whoever stores a new setting** decides whether it belongs into the backup; `StoredSettingsTest` fails until that is done.

## Database

Version 10 of the database, used since version 16 of the app. The file is called `diary_table`.

`expense_groups`

| Column | Type | Content |
|---|---|---|
| `id` | TEXT, primary key | UUID |
| `name` | TEXT | Name of the group. The repository keeps the names outside the trash unique; an index cannot, because a group in the trash may have the same name |
| `created_at` | TEXT | When the group was created |
| `kind` | TEXT | `MONTH` or `CUSTOM` |
| `month` | TEXT or null | Of a month group, as `2026-03` |
| `start_date`, `end_date` | TEXT or null | Optional dates of a custom group, as `2026-03-31` |
| `trashed_at` | TEXT or null | When the group was deleted |

`expenses`

| Column | Type | Content |
|---|---|---|
| `id` | TEXT, primary key | UUID |
| `group_id` | TEXT, index | `expense_groups.id`. Deleting a group deletes its expenses |
| `title` | TEXT | May be empty in data from older versions |
| `date` | TEXT, index | When the money was spent |
| `amount_minor` | INTEGER | Amount in hundredths, in the currency of the expense: 12.50 is 1250 |
| `category_id` | TEXT or null, index | `categories.id`; null is "Not set". Deleting a category sets it to null |
| `type_id` | TEXT or null, index | `spend_types.id`, in the same way |
| `trashed_at` | TEXT or null | When the expense itself was deleted |
| `note` | TEXT or null | Up to 2,000 characters. Never empty |
| `currency` | TEXT | Code of the currency, such as `INR` |
| `rate`, `rate_currency` | TEXT or null | What one unit was worth, and in which currency. Null for an expense in the currency of the app |
| `main_minor` | INTEGER | What the amount is worth in the currency of the app, in hundredths |
| `split_id` | TEXT or null, index | UUID, the same for all parts of a split; null for all other expenses. There is no table of splits: the parts are what have the same one, also in the trash. If only one is left outside it, the app shows no split |
| `flexible` | INTEGER or null | What the user has said about this expense: 1 flexible, 0 not. Null if `FlexibleRule` decides. What it decides is never stored, because the category can change |

`categories`

| Column | Type | Content |
|---|---|---|
| `id` | TEXT, primary key | UUID |
| `name` | TEXT | Name |
| `icon`, `colour` | TEXT | Keys of `CategoryLook` |
| `usual_type_id` | TEXT or null, index | The type that choosing the category fills in |
| `position` | INTEGER | Order in lists |
| `flexible` | INTEGER | 1 if spending on it is flexible, else 0 |

`spend_types` has `id`, `name`, `colour` and `position`, with the same meaning.

`currencies` has `code` (the primary key), `rate`, which is what one unit is worth in the main currency, and `is_main`, which is 1 in exactly one row.

`import_rows` holds the rows of imported files that could not be read, until the user corrects or removes them: the line number, the text, the reason and whatever could be told apart. A corrected row stays, with the id of its expense in `fixed_expense_id`, so that importing the file again does not bring it up once more. `tags` has the text of that column, for the expense that is made from the row.

`tags` has `id`, a UUID and the primary key, and `name`.

`expense_tags` has `expense_id` and `tag_id`, together the primary key, with an index on `tag_id`. A row goes when its expense or its tag is deleted for good. `rule_tags` is the same with `rule_id`, for recurring expenses.

`saved_searches`

| Column | Type | Content |
|---|---|---|
| `id` | TEXT, primary key | UUID |
| `name` | TEXT | Name |
| `position` | INTEGER | Order in the list |
| `content` | TEXT | What it searches for, as JSON; see [DATA_FORMAT.md](DATA_FORMAT.md#saved-searches) |

`expense_photos`

| Column | Type | Content |
|---|---|---|
| `id` | TEXT, primary key | UUID, also the name of the file |
| `expense_id` | TEXT, index | `expenses.id`. Deleting an expense deletes its rows; `ExpenseRepository` deletes the files |
| `position` | INTEGER | Order within the expense |

`recurring_rules`

| Column | Type | Content |
|---|---|---|
| `id` | TEXT, primary key | UUID |
| `title`, `amount_minor`, `currency`, `category_id`, `type_id`, `note` | as in `expenses` | What each expense gets |
| `group_id` | TEXT or null, index | A fixed group; null is the month group of each date. Deleting the group sets it to null |
| `unit`, `every` | TEXT, INTEGER | `DAY`, `WEEK`, `MONTH` or `YEAR`, and 2 for every second one |
| `start_date`, `end_date` | TEXT, TEXT or null | The first day, and the last possible one |
| `active_from` | TEXT | Nothing is added for earlier days |
| `paused` | INTEGER | 1 if paused |
| `created_at` | TEXT | When the rule was made |

`recurring_occurrences` has `rule_id` and `day`, together the primary key, and `expense_id` with an index. It refers to the other tables without foreign keys, because its rows must outlive both the rule and the expense.

Dates are stored as `2024-01-31 13:45:00`, in local time without a zone. As text, this form sorts in date order, so SQL can do the sorting.

### Versions of the database

| Database | App | Change |
|---|---|---|
| 1 | v1 to v3 | One table, `diary_table`, with the columns `id`, `group`, `text`, `date`, `amount`. A group is a row with the text `_` and the amount 0 |
| 2 | never released | Indices on `group` and `date` |
| 3 | 4.0.0 | A time is added to dates that had none |
| 4 | 5.0.0 | Separate tables for groups and expenses, exact amounts, sortable dates |
| 5 | 6.0.0 | Categories, types, month groups, trash, unreadable rows. Groups named like a month, such as "Mar 2026", become month groups and keep their name |
| 6 | 7.0.0, 7.1.0 | Notes, photos, recurring expenses |
| 7 | 8.0.0 to 11.0.0 | Currencies. All amounts that are there are in rupees |
| 8 | 12.0.0 | The column `split_id` of `expenses`, with an index. Every expense that is there is part of no split |
| 9 | 13.0.0 | The tables `tags`, `expense_tags`, `rule_tags` and `saved_searches`, and the column `tags` of `import_rows`. All are empty |
| 10 | 16.0.0 | The column `flexible` of `expenses`, which is null everywhere, and that of `categories`, which is 0 for those named Rent, Bills or Health |

Room runs all missing migrations in order, so an update from v2 goes through 2, 3, 4, 5, 6, 7, 8, 9 and 10.

Two groups of an older version can be the same month, for example "Mar 2026" and "March 2026". Both stay. Only new month groups must be the only one of their month.

Since version 16 the app has another application id, so it never meets a database older than version 10. The migrations and their tests stay as the pattern for the next one.

## Changing the tables

1. Change the `@Entity` class.
2. Raise `version` in the `@Database` annotation of `ExpenseDatabase`.
3. Write a `Migration` from the old to the new version and add it to `MIGRATIONS`.
4. Build once. Room writes the new layout to `app/schemas/io.github.satyanshs.kakei.data.database.ExpenseDatabase/<version>.json`. Commit this file.
5. Compare the SQL of the migration with that file. Tables, columns and indices must match exactly, or Room refuses to open the database.
6. Extend `MigrationTest`. It runs on the computer, with the SQLite of Android, and builds the old databases from the files in `app/schemas`. When Room opens the result, it also checks step 5.

Never change a migration or a schema file that has been released, and never use `fallbackToDestructiveMigration`: it deletes the user's data when a migration is missing.

## Old exports stay importable

Files exported by versions 2 to 4 may be the only copy of someone's expenses. Every later version must be able to import them.

`OldExportsTest` guards this promise. It imports eight files in `app/src/test/resources/` and checks the number of expenses and their total:

- `export-v4.csv` was exported by the real version 4.
- `export-v3.csv` has the same data in the format of versions 2 and 3.
- `export-v5.csv` was written by the export code of version 5.0.0, before version 6 changed it.
- `export-v6.csv` was written by the export code of version 6.0.0, before version 7 changed it.
- `export-v7.csv` was written by the export code of version 7.1.0, before version 8 changed it.
- `export-v10.csv` was written by version 10.0.0, whose format is that of versions 8 to 11.
- `export-v12.csv` was written by version 12.0.0 and has parts of splits.
- `export-v13.csv` was written by version 13.0.0 and has tags.

Never change these files. If the test fails, the import code is wrong, not the file. When a new version changes the export format, add an export of the version before it as another file and test it in the same way.

`MigrationTest` checks the other half: it updates databases of all older versions with difficult rows, and checks that their old exports add nothing afterwards.

`OldBackupsTest` does the same for encrypted backups. `backup-v7.mebackup` was written by the code of version 7.1.0, `backup-v10.mebackup` by that of 10.0.0, `backup-v11.mebackup` by that of 11.0.0, with settings, `backup-v12.mebackup` by that of 12.0.0, with parts of a split and a shared receipt, and `backup-v13.mebackup` by that of 13.0.0, with tags and saved searches. Never change these files either. All are from before version 15, so they also check that backups under the earlier name of the app open.

## Tests

A test belongs here if it protects data, a calculation, the app lock or what a screen does, or if it repeats an error that was once found. Tests that only draw, that measure time on the computer, or that repeat another one do not.

| Test | What it checks |
|---|---|
| `MonthsTest`, `CalculatorTest`, `SearchTest`, `ComparisonTest`, `InsightsTest`, `MoneyTest`, `LegacyDateTest`, `RecurringDatesTest`, `RecurringCostTest`, `RatesTest`, `GroupSharesTest`, `TripOfferTest` | The logic without Android |
| `CsvBackupTest`, `ImportPlanTest`, `OldExportsTest` | Reading, writing and importing files |
| `MigrationTest`, `ExpenseRepositoryTest`, `RepositoryV6Test` | The real database, with Robolectric |
| `CurrencyTest` | Expenses in several currencies: totals, another currency of the app and back, backups and files |
| `NotesTest`, `PhotoStoreTest`, `RecurringTest` | Notes, real pictures, and that recurring expenses are added exactly once |
| `BackupTest`, `AutoBackupTest`, `UpkeepTest` | Backups that are damaged, fail half way or meet other data; the automatic backup with a folder that can disappear; the background work |
| `SettingsBackupTest`, `StoredSettingsTest`, `OldBackupsTest` | The settings in a backup, that none was forgotten, and backups of older versions |
| `SettingsRestoreScreenTest`, `QaSettingsRestoreTest`, `QaSettingsScreenTest` | Restoring settings: at once on every screen, whatever the backup has for them, and what can happen meanwhile |
| `DataSafetyTest`, `EditorSafetyTest` | That nothing is lost or changed: random use of the app, failures in the middle, wrong clocks, odd files, 10,000 expenses |
| `DataSafetyV7Test` | The same for notes, photos, recurring expenses, encrypted backups and the background work |
| `RandomUseV7Test` | Random use of everything together, and old databases that are moved to a new phone |
| `DataOnScreenTest` | Amounts in several languages, the looks of the built-in categories, the message after a failed change |
| `ChartMathTest`, `CompareChoiceTest` | The calculations of the charts, and which groups are compared |
| `ChartShapeTest`, `MonthChoiceTest` | The numbers between two shapes of a chart, and the rules for what is chosen in it |
| `MotionTest`, `MovingRowsTest`, `RowMotionTest`, `RowListAdapterTest` | The parts that move, with animations on and off, and interrupted |
| `ScreenMovementTest`, `EntrancesTest` | The ways between screens, also with Back or a rotation in the middle; what comes in once |
| `NewExpenseTest`, `SavedInSheetTest`, `SheetGrowthTest`, `SwipeTest` | A new expense from the sheet to its row, and deleting by swipe, key and screen reader |
| `ChartsInMotionTest`, `BarViewTest`, `CalendarTouchTest` | Charts that move, what a tap and a finger do in them, and swiping the calendar |
| `TagNamesTest`, `TagSuggestionsTest`, `SearchContentTest` | The names of tags, which ones are offered, and the stored form of saved searches, also a damaged one |
| `TagStoreTest`, `TagsKeptTest`, `TagsOfSeveralTest`, `TagMergeTest`, `RecurringTagsTest`, `TagsInListsTest` | Tags in the real database: saving them, that whatever changes an expense keeps them, changing several with Undo, renaming, merging and deleting, recurring expenses, and lists with their totals |
| `CsvTagsTest`, `BackupTagsTest` | Tags and saved searches in files, also damaged ones. `FilesWithTags` is their app |
| `TagFieldTest`, `TagEditorTest`, `RecurringTagsScreenTest`, `TagsScreenTest` | The field for tags, the editors with it and the list in the settings, with Robolectric. `TagSheet` and `TagsData` help them |
| `TagLineTest`, `TagRowsTest`, `TagsSheetTest` | The line with tags in a list, and changing the tags of selected expenses |
| `TagScanTest` | The measurements of `ScreenScanTest` for tags and saved searches |
| `FilterPeriodTest`, `FilterAmountTest`, `FilterBarTest`, `TodayTest` | Filters over midnight and in another main currency, what their chips say, and the date that moves on |
| `TagFilterTest`, `TagFilterScreenTest` | The filter by tag and the search in tags, without and with the screen |
| `SearchStoreTest`, `SavedSearchesScreenTest` | Saved searches in the database and on the screen |
| `NoteExcerptTest`, `PhotoZoomTest` | What a search shows of a note, and where a zoomed photo is |
| `GroupScreensTest`, `ExpenseEditorTest`, `SelectionTest`, `LabelChoiceTest` | Groups, the two editors and changing several expenses, with Robolectric |
| `HomeScreenTest`, `CurrencyScreensTest` | The first screen with its total, years and menu; entering currencies, their settings, and the filters of a group, with Robolectric |
| `SaveRowsTest`, `SplitSaveTest`, `ReceiptCopyTest`, `UndoRowsTest`, `SplitRandomTest` | Several expenses in one step, a split, the copies of a receipt and taking all of it back, in the real database; and random use compared with a simple model. `RowsData` is their app |
| `QaSplitAmountsTest`, `QaSplitLifeTest` | Splits once more: random amounts against a second calculation, and what happens to the parts afterwards |
| `PartsTest`, `SplitLinkTest`, `LinkKeptTest` | Finding the parts of a split, how files name it, and that nothing that saves a part loses its link |
| `SplitBillTest`, `ExpenseCheckTest`, `CurrencyChoiceTest`, `RowsDraftTest` | What is left of a bill, what is wrong with a row, and the rules for rows, without a screen |
| `RowsScreenTest`, `RowsStateTest`, `ReceiptScreenTest`, `RowsDestinationTest` | The screen that adds several expenses, what it keeps, and the receipt, with Robolectric. `RowsScreen` types and taps there |
| `SplitScreenTest`, `SplitBandTest`, `SplitFromEditorTest`, `PartsScreenTest`, `UndoRowsMessageTest` | Splitting on the screen, the ways to it from the editor, the parts in lists and in their sheet, and the message with Undo, with Robolectric. `SplitScreen` opens it |
| `SwitchedFieldsTest`, `EditedPhotosTest`, `FullSheetTest` | What these screens need from the editors: one set of fields for several expenses (`RowsSheet`), photos that change hands, and a sheet over the whole screen |
| `RowsScanTest`, `SplitScanTest` | The measurements of `ScreenScanTest` for these screens |
| `NotePhotoEditorTest`, `ZoomViewTest` | Note and photos in the editor, the camera and the picker with their failures, and the viewer, with Robolectric |
| `AddFromHomeTest`, `DiscardChangesTest`, `HideOnScrollTest` | "+" on the first screen, the question before changes are discarded, and "+" making way, with Robolectric |
| `GroupViewTest` | The screen of a group: shares, month arrows, order and menu, with Robolectric |
| `CompareScreenTest`, `SearchScreenTest` | The tabs Compare and Search, with Robolectric |
| `FoundExpensesTest`, `GroupPickerTest` | The expenses behind a chart and the way back; choosing groups, with Robolectric |
| `InsightsScreenTest` | The tab Insights and the five sections that are shown at first, with Robolectric |
| `InsightsLayoutTest`, `InsightsChoiceTest`, `InsightsTimeTest` | Which sections are shown, what is chosen in them, and the time they share |
| `InsightsQueriesTest`, `InsightsLazyTest`, `InsightsCardsTest` | What the sections read, that hidden ones read nothing, and how the tab is put together, with Robolectric |
| `MonthEstimateTest`, `YearAgoTest`, `FixedSpendingTest`, `CategorySharesTest`, `CategoryChangesTest`, `CurrencyTotalsTest`, `CategoryWeekdaysTest`, `NoSpendDaysTest` | The numbers of the other nine sections, without Android |
| `MonthSectionsScreenTest`, `ListSectionsScreenTest`, `DaySectionsScreenTest` | These sections on the screen, with Robolectric. `MonthSections` has examples |
| `InsightsAcrossTest`, `InsightsSpeedTest` | What holds for all 14 sections: their time, what a tap opens, the way back, the app lock; and that 20,000 expenses take less than a second |
| `QaRandomNumbersTest`, `QaLiveNumbersTest` | The nine later sections once more: random expenses against `QaSlowNumbers`, a second and simple calculation; and numbers that change while the tab is open |
| `QaInsightsNumbersTest` | The tab with random expenses |
| `QaInsightsTabTest`, `QaInsightsTextsTest`, `QaInsightsLooksTest` | The tab as a whole: all sections together and what each keeps, whether every sentence is true where it appears, and how it looks |
| `CustomiseInsightsTest` | The screen Customise, with Robolectric |
| `NavigationTest`, `PaletteTest`, `AppearanceTest`, `ComponentsTest` | The frame of the app, the themes and the parts that screens share, with Robolectric |
| `LabelsScreenTest`, `TrashScreenTest`, `ImportRowsScreenTest` | The screens opened from the settings, with Robolectric |
| `MessagesAndTabsTest` | Titles, tabs, messages and double taps, across several screens |
| `MessageBarTest` | Where a message is, closing it, and the + button above it, with Robolectric |
| `ProcessDeathTest`, `ScreenScanTest`, `SecondScreenScanTest` | All screens after Android has closed the app in the background; touch targets, descriptions, contrast and cut off text of all screens in all themes |
| `DocumentsTest` | Claims of the documents: of `LIMITATIONS.md`, and the version of the database |
| `BackupScreensTest`, `AutoBackupScreenTest`, `SettingsLockTest` | Backup, restore, the automatic backup and the app lock as the user sees them, with Robolectric. The tests of the lock itself are in [SECURITY.md](SECURITY.md#7-tests) |
| `SettingsScreenTest`, `HeadingsTest` | The order of the settings and why some are off; headings for screen readers, with Robolectric |
| `RecurringScreenTest` | The list and the editor of recurring expenses, "Repeat" and "Delete all", with Robolectric |
| `QuickAddTest`, `AddWidgetTest` | Quick adding, with the lock off and on, and the widget, with Robolectric |
| `ScreensTest` in `androidTest` | The screens on a device |

`Await` waits for callbacks and `LiveData` in tests, and `Await.startOfApp` for what the app does at its start, before a test sets its own time; `Screens` opens the app, and `Taps` finds and taps what is on the screen. `Screens.recreate` stands for a rotation. `Screens.restart` stands for Android closing the app in the background: only the saved state survives. By default, animations are over when `Screens.settle` returns. `Screens.watchFrames` and `Screens.pass` stop in the middle of one, and `Screens.setAnimations(false)` stands for a phone without them. `Finger` drags.

## Names that must stay

Some names look out of place. They come from the origin of the project, a sample journal app.

| Name | Why it stays |
|---|---|
| Application id `io.github.satyanshs.householdbook` | It is how Android recognises the app. With another id, the update would be installed as a second, empty app. It is not the Java package, because Google Play Protect blocked test builds with the id `io.github.satyanshs.kakei`. Until version 15 it was another one |
| Database file `diary_table` | Installed apps have their data in a file with this name. With another name, the app would start empty |
| `MainActivity`, `QuickAddActivity`, `AddWidget` and `Upkeep` in the top folder | Android remembers their full names for the icon and the widget on the first screen of the phone, for shortcuts and for the background work. After a move, an update would remove the icon or the widget, or stop the work. `StableNamesTest` checks them |
| Java package `io.github.satyanshs.kakei` | It could be changed without losing data, but the change would touch every file and bring the user nothing. The four names above must stay in any case |
| `EarlierName` | The name that the app had before version 15, as bytes. The keys of older backups and the ids of recurring expenses are made of it, so without it old files cannot be read and an import would add recurring expenses twice |
