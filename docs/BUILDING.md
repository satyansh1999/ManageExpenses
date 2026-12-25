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
| `./gradlew testDebugUnitTest` | Tests that run on the computer, including those of the database and the screens. Report: `app/build/reports/tests/testDebugUnitTest/index.html`. Pictures that some tests save: `app/build/screens` |
| `./gradlew testDebugUnitTest -PtestForks=6` | The same, with 6 test classes at a time instead of one. Each takes a processor core and memory of its own. If tests say "Waited too long", use fewer |
| `./gradlew testDebugUnitTest --tests '*.MoneyTest'` | Only one test class. `--tests` can be there several times |
| `./gradlew connectedDebugAndroidTest` | Tests that run on the connected device. Report: `app/build/reports/androidTests/connected/debug/index.html` |
| `./gradlew lintDebug` | Android's code checks. Report: `app/build/reports/lint-results-debug.html`. Errors fail the build, warnings do not |
| `./gradlew assembleRelease` | `app/build/outputs/apk/release/app-release-unsigned.apk` |
| `./gradlew clean` | Deletes the build output |

> **Warning: never run `connectedDebugAndroidTest` on a phone with real expenses.** The tests delete all groups and expenses in the installed app, and Gradle uninstalls the app when they finish. Disconnect the phone and use an emulator.

The first run of `testDebugUnitTest` needs the internet: Robolectric downloads the Android version that the tests run on.

If several devices are connected, the tests run on all of them. `adb devices` lists them.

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

## Data in an earlier version

Since version 15, Kakei is installed next to an earlier version of the app instead of over it. [MIGRATING.md](MIGRATING.md) has the steps to move the data. From version 15 on, install a newer version over the older one, without uninstalling it.

## Common problems

| Message | Reason and solution |
|---|---|
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | The installed app is signed with another key, usually because it was built on another computer. Its data is still there. Do not uninstall it before you have exported; see [MIGRATING.md](MIGRATING.md#step-3-install-version-13-over-the-old-app) |
| `INSTALL_FAILED_VERSION_DOWNGRADE` | A newer version is installed |
| `INSTALL_FAILED_OLDER_SDK` | The device has a version older than Android 7.0 |
| `Dependency requires at least JVM runtime version 17` | `JAVA_HOME` points to an older JDK |
| `SDK location not found` | Neither `local.properties` nor `ANDROID_HOME` gives the location of the Android SDK |
| `Room cannot verify the data integrity` when the app starts | An `@Entity` class was changed without raising the database version; see [ARCHITECTURE.md](ARCHITECTURE.md#changing-the-tables) |
