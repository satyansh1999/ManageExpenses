# Building, testing and installing

Run all commands in the project folder. On Windows, use `gradlew.bat` instead of `./gradlew`.

## Requirements

| Tool | Version |
|---|---|
| JDK | 17 or 21 |
| Android SDK | Platform 35 |
| Gradle | 8.11.1, downloaded by the wrapper (`./gradlew`) |
| Android Gradle Plugin | 8.7.3, downloaded by Gradle |
| Phone or emulator | Android 7.0 (API 24) or newer |

Gradle uses the JDK that `JAVA_HOME` points to. Check it with `./gradlew --version`.

The build finds the Android SDK through `local.properties` (a line `sdk.dir=/path/to/sdk`) or the environment variable `ANDROID_HOME`. Android Studio writes `local.properties` when it opens the project. That file is not committed.

## Commands

| Command | Result |
|---|---|
| `./gradlew assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew installDebug` | Builds the debug app and installs it on the connected device |
| `./gradlew testDebugUnitTest` | Tests that run on the computer. Report: `app/build/reports/tests/testDebugUnitTest/index.html` |
| `./gradlew connectedDebugAndroidTest` | Tests that run on the connected device. Report: `app/build/reports/androidTests/connected/debug/index.html` |
| `./gradlew lintDebug` | Android's code checks. Report: `app/build/reports/lint-results-debug.html`. Errors fail the build, warnings do not |
| `./gradlew assembleRelease` | `app/build/outputs/apk/release/app-release-unsigned.apk` |
| `./gradlew clean` | Deletes the build output |

`connectedDebugAndroidTest` removes the app from the device when it finishes, together with its data. Use an emulator, not the phone you keep your expenses on.

## Signing

Android installs an update only if it is signed with the same key as the installed app.

- **Debug builds** are signed automatically with the debug key of the computer, `~/.android/debug.keystore`. Android Studio or Gradle creates it once, and it differs from computer to computer.
- **Release builds** have no signing configuration in this project. The APK is unsigned and cannot be installed until you sign it.

To sign a release build, use `apksigner` from the build tools of the Android SDK. Replace `35.0.0` with a version you have installed. With the debug key, whose password is always `android`:

```sh
"$ANDROID_HOME"/build-tools/35.0.0/apksigner sign \
  --ks ~/.android/debug.keystore --ks-pass pass:android \
  --out app/build/outputs/apk/release/app-release.apk \
  app/build/outputs/apk/release/app-release-unsigned.apk
adb install -r app/build/outputs/apk/release/app-release.apk
```

Release builds are not shrunk or obfuscated (`minifyEnabled false`). Never commit a keystore or its password; `.gitignore` excludes `*.jks` and `*.keystore`.

Back up `~/.android/debug.keystore` if you use debug builds for your real data. Without it you cannot update the installed app, only uninstall it, which deletes the data.

## Installing over an older version

| Installed version | What happens |
|---|---|
| v2, v3, 4.0.0 | The app is updated. The database is converted when the app first opens it, and all expenses are kept |
| v1 | v1 has another application id, so 5.0.0 is installed next to it and does not see its data. v1 has no export |

Before updating:

1. In the old app, export your data. Copy the CSV file off the phone.
2. Install with `./gradlew installDebug`, or with `adb install -r` and the path of the APK. Do not uninstall the old app first: that deletes the data.
3. Open the app and check your groups and totals.

The conversion cannot be undone; see [LIMITATIONS.md](LIMITATIONS.md#updating).

## Common problems

| Message | Reason and solution |
|---|---|
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | The installed app is signed with another key, usually because it was built on another computer. Build on that computer, or copy its `debug.keystore`. Otherwise export the data, uninstall the app, install the new version and import the file |
| `INSTALL_FAILED_VERSION_DOWNGRADE` | A newer version is installed |
| `INSTALL_FAILED_OLDER_SDK` | The device has a version older than Android 7.0 |
| `Dependency requires at least JVM runtime version 17` | `JAVA_HOME` points to an older JDK |
| `SDK location not found` | Neither `local.properties` nor `ANDROID_HOME` gives the location of the Android SDK |
| `Room cannot verify the data integrity` when the app starts | An `@Entity` class was changed without raising the database version; see [ARCHITECTURE.md](ARCHITECTURE.md#changing-the-tables) |
