# Features

What ManageExpenses 5.0.0 does. What it does not do is in [LIMITATIONS.md](LIMITATIONS.md).

## Groups

- Every expense belongs to a group, for example a month, a trip or a household.
- The first screen lists the groups, the newest first.
- "+" creates a group. The pencil next to a group renames it.
- A group name is unique; the app says so if a name is taken. Upper and lower case count as different, so "Food" and "food" are two groups.
- Deleting a group deletes its expenses too. The app asks first and says how many there are.

## Expenses

- Opening a group shows its expenses and their total.
- The sort button switches between newest first and oldest first.
- "+" adds an expense. Tapping an expense opens it for editing or deleting; the app asks before deleting.
- An expense needs a title of at most 200 characters and an amount above zero, up to 999,999,999.99.
- A new expense gets the current date and time. A calendar changes the date; the time stays and decides the order within a day.
- Amounts are stored as whole hundredths, so totals have no rounding errors.
- Dates are kept as local time without a time zone: travelling does not move an expense to another day.
- Turning the phone keeps what you have typed. A tap next to the editor does not close it.

## Export and import

Both are in the settings, under "Data".

- "Export to CSV" writes all groups and expenses to one file, in a place you choose with the system file picker. The suggested name contains the date and time.
- "Import from CSV" adds the content of a file to what is already in the app. Files exported by versions 2 to 5 are accepted, other files are refused.
- Afterwards a message says how many expenses were added, how many were already in the app, and how many rows could not be read. If anything went wrong, the message stays until you close it.
- Importing the same file twice adds nothing the second time.
- If an import fails, nothing is changed.

The details are in [DATA_FORMAT.md](DATA_FORMAT.md).

## Deleting everything

"Delete all" in the settings deletes all groups and expenses in the app, after asking. Exported files are not touched.

## Appearance

- Three tabs: Groups, Compare and Search. Each remembers where you were. On a wide screen they are at the side.
- The gear at the top opens the settings.
- "Mode" chooses light or dark, or follows the phone.
- "Colour theme" offers Navy (the default), Indigo, Nord, Solarized, Gruvbox, Catppuccin, Rosé Pine and Dracula, and on Android 12 and newer the colours of your wallpaper. Each has a light and a dark variant.
- The app icon follows the colours of the phone if themed icons are turned on (Android 13 and newer).

## Permissions and privacy

The app asks for no permissions and has no internet permission, so it cannot send your data anywhere itself. Android's own backup can still copy the database to your Google account; see [LIMITATIONS.md](LIMITATIONS.md#privacy).
