# ManageExpenses

A small Android app for writing down expenses, written in Java. Expenses are kept in groups, such as a month or a trip, and can have a category and a type. The app adds them up, compares groups and finds single expenses again. Everything is stored on the phone in a Room (SQLite) database.

Current version: **13.0.0**. Android 7.0 (API 24) or newer.

> **Do you have data in an older version?** Read [docs/MIGRATING.md](docs/MIGRATING.md) before you install version 13. In short: export first, copy the file off the phone, install over the old app, and do not uninstall it.

## Features

- Adding an expense with two taps; it goes to the group of its month by itself.
- Several expenses in one go, on one screen, also with one receipt for all of them.
- Splitting an expense, such as a supermarket bill, into parts with their own categories. The app shows what is left to assign.
- A group for each month, and custom groups for anything else, each with an exact total.
- Categories and types (need, want, savings) that you can change, also for many expenses at once.
- Tags, your own words for expenses, such as a trip, also for many expenses at once.
- Expenses in any currency, with totals in one of your choice.
- A total on the first screen for the month, the year or since a date.
- In each group and in search results, where the money went: the share of each category and type.
- Comparison of up to 12 groups: totals, categories, types and spending by day.
- Insights into all spending over time, in the order you like: by month, category and type, a calendar, the days of the week, and nine more to choose from, such as an estimate for this month, a comparison with last year and your biggest expenses.
- Search in all groups, and the same filters in each group: date, category, type, tag, amount and currency. A search can be saved under a name.
- Title suggestions, and sums in the amount field.
- Recurring expenses, such as rent, that the app adds by itself. Any expense can be made one.
- A note and up to 5 photos, for example of the receipt, for each expense.
- A widget with the total of the month, and adding an expense straight from the home screen, also while the app is locked.
- Undo, and a trash that keeps what you delete for 30 days.
- An encrypted backup of everything, your settings included, by hand or automatically in a folder of your choice.
- Export to a CSV file and import from one, including files exported by versions 2 to 12. Rows that cannot be read can be fixed in the app.
- An optional app lock with a PIN.
- Light and dark mode and several colour themes.
- No account and no internet permission.

The full list is in [docs/FEATURES.md](docs/FEATURES.md).

## Quick start

You need JDK 17 and Android SDK platform 35. With a phone or emulator connected, run this in the project folder:

```sh
./gradlew installDebug
adb shell am start -n androidsamples.java.ManageExpenses/.MainActivity
```

Everything else about building is in [docs/BUILDING.md](docs/BUILDING.md). Do not run the device tests on a phone with real expenses: they delete all data of the app.

## Documentation

| Document | What it covers |
|---|---|
| [docs/MIGRATING.md](docs/MIGRATING.md) | Moving from an older version to version 13 without losing data |
| [docs/FEATURES.md](docs/FEATURES.md) | What the app does |
| [docs/DATA_FORMAT.md](docs/DATA_FORMAT.md) | The CSV files and encrypted backups that the app writes and reads |
| [docs/SECURITY.md](docs/SECURITY.md) | How the app lock and the encryption of backups work, and what they do not protect |
| [docs/LIMITATIONS.md](docs/LIMITATIONS.md) | Known limitations |
| [docs/BUILDING.md](docs/BUILDING.md) | Requirements, building, tests, signing, common problems |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Structure, data flow, database, migrations |
| [CHANGELOG.md](CHANGELOG.md) | What changed in each version |
