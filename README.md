# ManageExpenses

A small Android app for writing down expenses, written in Java. Expenses are kept in groups, such as a trip or a household, and every group shows its total. Everything is stored on the phone in a Room (SQLite) database.

Current version: **5.0.0**. Android 7.0 (API 24) or newer.

## Features

- Groups of expenses, newest group first, each with its total.
- Expenses with a title, an amount and a date.
- Totals that are exact to the hundredth.
- Export to a CSV file and import from one, including files from versions 2 to 4.
- No account and no internet permission.

The full list is in [docs/FEATURES.md](docs/FEATURES.md).

## Quick start

You need JDK 17 and Android SDK platform 35. With a phone or emulator connected, run this in the project folder:

```sh
./gradlew installDebug
adb shell am start -n androidsamples.java.ManageExpenses/.MainActivity
```

This installs over version 2, 3 or 4 and keeps the data, provided that the older version was built on the same computer. Export your data first; [docs/BUILDING.md](docs/BUILDING.md#installing-over-an-older-version) explains why.

## Documentation

| Document | What it covers |
|---|---|
| [docs/FEATURES.md](docs/FEATURES.md) | What the app does |
| [docs/BUILDING.md](docs/BUILDING.md) | Requirements, building, tests, signing, updating, common problems |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Structure, data flow, database, migrations |
| [docs/DATA_FORMAT.md](docs/DATA_FORMAT.md) | The CSV files the app writes and reads |
| [docs/LIMITATIONS.md](docs/LIMITATIONS.md) | Known limitations |
| [CHANGELOG.md](CHANGELOG.md) | What changed in each version |
