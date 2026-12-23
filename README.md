# ManageExpenses

A small Android app for writing down expenses, written in Java. Expenses are kept in groups, such as a month or a trip, and each group has a total. Everything is stored on the phone in a Room (SQLite) database.

Current version: **5.0.0**. Android 7.0 (API 24) or newer.

> **Do you have data in an older version?** Read [docs/MIGRATING.md](docs/MIGRATING.md) before you install version 5. In short: export first, copy the file off the phone, install over the old app, and do not uninstall it.

## Features

- Groups of expenses. Opening a group shows its expenses and their total.
- Expenses with a title, an amount and a date, sorted newest or oldest first.
- Totals without rounding errors.
- Export to a CSV file and import from one, including files exported by versions 2 to 4.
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
| [docs/MIGRATING.md](docs/MIGRATING.md) | Moving from version 1, 2, 3 or 4 to version 5 without losing data |
| [docs/FEATURES.md](docs/FEATURES.md) | What the app does |
| [docs/DATA_FORMAT.md](docs/DATA_FORMAT.md) | The CSV files the app writes and reads |
| [docs/LIMITATIONS.md](docs/LIMITATIONS.md) | Known limitations |
| [docs/BUILDING.md](docs/BUILDING.md) | Requirements, building, tests, signing, common problems |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Structure, data flow, database, migrations |
| [CHANGELOG.md](CHANGELOG.md) | What changed in each version |
