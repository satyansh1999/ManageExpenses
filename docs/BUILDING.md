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
| `./gradlew assembleRelease` | `app/build/outputs/apk/release/app-release.apk`, or `app-release-unsigned.apk` without a key; see [Signing](#signing) |
| `./gradlew clean` | Deletes the build output |

> **Warning: never run `connectedDebugAndroidTest` on a phone with real expenses.** The tests delete all groups and expenses in the installed app, and Gradle uninstalls the app when they finish. Disconnect the phone and use an emulator.

The first run of `testDebugUnitTest` needs the internet: Robolectric downloads the Android version that the tests run on.

If several devices are connected, the tests run on all of them. `adb devices` lists them.

## Signing

Android installs an update only if it is signed with the same key as the installed app.

- **Debug builds** are signed automatically with the debug key of the computer, `~/.android/debug.keystore`. Android Studio or Gradle creates it once, and it differs from computer to computer.
- **Release builds** are signed with a key of your own, if there is one. Without it, the APK is unsigned and cannot be installed.

Create the key once, in a terminal. The script asks for a new password:

```sh
scripts/create-signing-key.sh
```

It makes the folder `~/Kakei-signing` with the key `kakei.jks` and its password in `password.txt`, which only your user can read. `app/build.gradle` finds both there; the environment variable `KAKEI_SIGNING_DIR` names another folder. From then on, this makes an APK that is ready to install:

```sh
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

> **Back up the key and the password**, in a place that is not this computer. If either is lost, the installed app can never be updated again, only uninstalled, which deletes its data.

The certificate has the name of the developer, and everyone who has the APK can read it there.

**An app that was signed with another key** has to be uninstalled first, for example one with the debug key. Make an [encrypted backup](MIGRATING.md) in it, uninstall it, install the new one and import the backup.

**Play Protect** recommends a scan of an app that does not come from the Play Store and that it has not seen before. "Scan app" sends the APK to Google. Afterwards Google gives the same answer for this exact file on every phone; a new build is unknown again. So a build that is only "not seen before" says nothing yet.

Do not move the code back to a Java package like `io.github.<name>.kakei`. In December 2026 the scan called three of three test builds with it a "fake" app that "tries to take over your device", and four of four builds of the same or older code with other packages safe, whatever their application id. Google gives no reason. Installing with `adb` skips this check, so open the APK on the device to see it.

Release builds are not shrunk or obfuscated (`minifyEnabled false`). Never commit a keystore or its password; `.gitignore` excludes `*.jks` and `*.keystore`, and the script keeps both outside the repository.

Back up `~/.android/debug.keystore` if you use debug builds for your real data. Without it you cannot update the installed app, only uninstall it, which deletes the data.

## Data in an earlier version

Kakei 16 has another application id than any earlier version, so it is installed next to them instead of over them. [MIGRATING.md](MIGRATING.md) has the steps to move the data. From version 16 on, install a newer version over the older one, without uninstalling it.

## Common problems

| Message | Reason and solution |
|---|---|
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | The installed app is signed with another key, such as the debug key or that of another computer. Its data is still there. Do not uninstall it before you have made a backup; see [Signing](#signing) |
| `INSTALL_FAILED_VERSION_DOWNGRADE` | A newer version is installed |
| `INSTALL_FAILED_OLDER_SDK` | The device has a version older than Android 7.0 |
| `Dependency requires at least JVM runtime version 17` | `JAVA_HOME` points to an older JDK |
| `SDK location not found` | Neither `local.properties` nor `ANDROID_HOME` gives the location of the Android SDK |
| `Room cannot verify the data integrity` when the app starts | An `@Entity` class was changed without raising the database version; see [ARCHITECTURE.md](ARCHITECTURE.md#changing-the-tables) |
