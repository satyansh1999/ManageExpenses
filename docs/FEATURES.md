# Features

What ManageExpenses 6.0.0 does. What it does not do is in [LIMITATIONS.md](LIMITATIONS.md).

## Finding your way

- Three tabs: **Groups**, **Compare** and **Search**. Each remembers where you were. On a wide screen they are at the side, and they hide while the keyboard is open.
- The gear at the top opens the settings.
- What you have typed stays when you turn the phone, or when Android closes the app in the background.

## Groups

Every expense belongs to a group. There are two kinds:

- A **month**, such as "Mar 2026". You choose the month and the year; the app suggests the current month, or the next one that has no group yet.
- A **custom** group, such as a trip or a household, with a name and, if you like, a first and a last day.

The first screen shows the total of all groups, then every group with its own total. Months are sorted by year, the newest first; custom groups have a section of their own.

Editing a group can change its name, its dates or its kind. Its expenses stay as they are. A group name is unique; the app says so if a name is taken. Upper and lower case count as different, so "Food" and "food" are two groups.

## Expenses

- Opening a group shows its total and its expenses. The sort button switches between newest first and oldest first.
- "+" adds an expense. Tapping an expense opens it for editing.
- An expense needs a title of at most 200 characters and an amount above zero, up to 999,999,999.99. Amounts are stored as whole hundredths, so totals have no rounding errors.
- A new expense gets the current date and time. In the group of another month it gets the last day of a past month or the first day of a future one. A calendar changes the date; the time stays and decides the order within a day.
- Dates are kept as local time without a time zone: travelling does not move an expense to another day.

**Suggestions.** While you type a title, the app offers earlier titles that contain it, the latest first, each with its last amount. Choosing one fills in the title, the category and the type, and the amount if it is still empty.

**Sums.** The amount field works as a calculator: type `120+35` or `(80+40)/3`. A row above the keyboard has the keys for `+`, `-`, `×`, `÷` and brackets. The result is shown while you type and is saved rounded to two decimals.

**Duplicate and move.** Duplicating opens a copy, dated like a new expense, to check before you save it. Moving puts the expense into another group.

## Categories and types

An expense can have a **category**, which says what the money was spent on, and a **type**, which says how necessary it was. Both can be "Not set".

- The app starts with the categories Food, Groceries, Travel, Rent, Bills, Shopping, Health, Entertainment, Education, Investment, Gifts and Other, and the types Need, Want and Savings/Investment.
- A category can have a usual type. Choosing the category fills it in, unless you have already chosen a type yourself.
- In the settings, under "Organise", you can add, rename, recolour and delete both, and choose the icon and the usual type of a category. There are 45 icons and 12 colours. Two categories cannot have the same name, and here "Food" and "food" are the same.
- Before a category or type is deleted, the app says how many expenses use it, and how many of them are in the trash. These become "Not set".

## Several expenses at once

Press an expense for a moment to select it, in a group or in search results, then tap others or choose "Select all". For all selected expenses you can:

- set the category, the type or both,
- move them to another group,
- delete them.

A group that has expenses without a category says how many there are. Tapping that selects exactly these.

## Compare

Compares 2 to 12 groups of either kind. It starts with the latest three months and remembers your choice.

- **Totals**: one bar for each group.
- **Categories**: each category in all groups, side by side. Tapping a bar shows its expenses in the search.
- **Types**: how much of each group was a need, a want or savings, with percentages.
- **By day**, if all groups are months: how the spending grew from day to day.

All amounts can also be read as text, and a screen reader gets a description of the charts.

## Search

Finds expenses in all groups by their title. Capital letters and accents make no difference. Filters narrow the result:

- first and last date,
- lowest and highest amount,
- groups, categories and types, also those that are "Not set".

Filters work together. Each active filter is shown above the results and can be removed there. The number and the total of the results are at the top. Tapping a result opens it for editing.

## Undo and trash

- After deleting an expense, several or a group, a message offers "Undo" for 8 seconds. It brings back exactly what was there.
- What you delete goes to the trash, in the settings under "Data". It no longer counts in any list, total or comparison, and it is not searched or exported.
- The trash shows the day until which each entry is kept: 30 days after it was deleted. After that day the app removes it for good at one of its next starts. If you have not opened the app for more than 30 days, or the clock of the phone was wrong, the 30 days start again.
- You can restore entries one by one. If the group of an expense is in the trash too, it comes back as well, together with the expenses it had when it was deleted. If its name has been taken in the meantime, it gets a number, such as "Trip (2)". The app tells you in both cases.
- You can also delete one entry for good or empty the trash. The app asks first.
- "Delete all" in the settings moves all groups and expenses to the trash, after asking. Categories, types and exported files are not touched.

## Export and import

Both are in the settings, under "Data".

- "Export to CSV" writes all groups and expenses, with their categories and types, to one file, in a place you choose with the system file picker. The suggested name contains the date and time.
- "Import from CSV" adds the content of a file to what is already in the app. Files exported by versions 2 to 6 are accepted, other files are refused.
- Afterwards a message says how many expenses were added, how many were already in the app, and how many rows could not be read. If anything went wrong, the message stays until you close it.
- Importing the same file twice adds nothing the second time.
- If an import fails, nothing is changed.

**Unreadable rows.** If rows of a file could not be read, the message leads to a list of them, with the line number, the text of the row and the reason. You can correct the date, the amount, the title and the group and add the expense, or dismiss the row. The list stays until you have dealt with every row; as long as there are any, the settings show how many.

The file format and the rules of an import are in [DATA_FORMAT.md](DATA_FORMAT.md).

## Appearance

- "Mode" chooses light or dark, or follows the phone.
- "Colour theme" offers Navy (the default), Indigo, Nord, Solarized, Gruvbox, Catppuccin, Rosé Pine and Dracula, and on Android 12 and newer the colours of your wallpaper. Each has a light and a dark variant.
- The app icon follows the colours of the phone if themed icons are turned on (Android 13 and newer).

## Permissions and privacy

The app asks for no permissions and has no internet permission, so it cannot send your data anywhere itself. Android's own backup can still copy the database to your Google account; see [LIMITATIONS.md](LIMITATIONS.md#privacy).
