# Limitations

Known limitations of version 5.0.0.

## Money

- Amounts have no currency. If a group mixes currencies, its total is meaningless.
- Amounts have two decimals. Currencies with three decimals are rounded.
- The largest amount is 999,999,999.99.

## Privacy

- Android's backup includes the database, because the app allows it (`allowBackup` is true). If backup is switched on for the phone, a copy of your expenses is stored in your Google account.
- Exported CSV files are plain text. Anyone who can open the file can read it.
- The app has no lock, and the database is not encrypted by the app.

## Backup

- The app does not export by itself. Your own copies are only as recent as your last export.
- There is no synchronisation between devices. Data moves only through a CSV file or Android's own backup and transfer.

## Updating

- There is no way back from version 5 to version 4. Version 4 cannot read the converted database, and Android refuses to install an older version over a newer one. Going back means uninstalling the app, which deletes its data.
- Files exported by version 5 do not import cleanly into version 4; see [DATA_FORMAT.md](DATA_FORMAT.md#editing-a-file-by-hand).
- Version 1 cannot be updated. It has another application id and no export.
- Dates that versions 1 to 3 wrote in another language are converted only if the phone still uses that language at the first start of version 5. Otherwise the expense gets the date 1 January 1970, and the original text is kept in its title.

## Builds

- The usual build is signed with the debug key of the computer it was built on. An app built on another computer cannot be installed over it; see [BUILDING.md](BUILDING.md#signing).
- The app is not in any app store and does not update itself.
- The interface is in English only.
