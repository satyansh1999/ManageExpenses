# App lock and encrypted backups

How the optional app lock and the encrypted backup file (`.kakei`) work, and what they cannot do.
The classes of the lock are in the folder `lock` and those of the backup in `data/backup`, below
`app/src/main/java/io/github/satyanshs/kakei/`.

## 1. What is protected, and from whom

The app has no internet permission, no account and no analytics. The aim is to keep expenses private
from **people who get hold of the unlocked phone or of a backup file**.

| Threat | Protection | Limit |
|---|---|---|
| Someone opens the app on the unlocked phone | App lock, if turned on. It locks again when the app is left. | Off by default. See the two minutes in section 4. |
| Someone guesses the PIN | 5 to 12 digits from 1 to 6, the simplest PINs refused, waits after wrong tries (section 3) | About 24 tries a day remain possible. 5 digits are 7,776 combinations. |
| Someone looks at the recent apps, or takes a screenshot or recording | With the lock on, all windows of the app are marked `FLAG_SECURE`, and on Android 13 and newer no picture is kept for the recent apps | Menus and drop-down lists are small windows that Android does not mark. Screens of other apps, such as the file picker, are not covered. |
| A backup file gets into the wrong hands | AES-256-GCM with a key from a password (section 5) | Only as strong as the password |
| A backup file was changed or damaged | Every byte is authenticated, and nothing is used before the whole file was checked | An intact older backup is still a valid backup |

**Not protected:**

- **The database is not encrypted by the app.** Neither are photos nor the preferences. The PIN only
  controls what the app shows; no key is made from it. Someone with root access, or with forensic
  tools and an unlocked phone, can read the data without the PIN. The phone's own screen lock and
  storage encryption protect against that, not this app.
- **The black lock screen is no protection of its own.** It hides that there is something to unlock,
  but anyone who has read this page or used TalkBack knows where the zones are. Only the PIN and
  the waits protect.
- **The PIN hash does not resist someone who can read it.** With so few combinations, all PINs can
  be tried within minutes on a computer. The waits work only inside the app.
- **The security answer is usually easier to find out than a PIN**, and it replaces the PIN. That is
  why its waits are much longer. A made-up answer is better than a true one.
- **CSV exports are plain text**, whether the lock is on or not. So are automatic backups, if the user
  has chosen CSV for them.
- **The password of the automatic backup is stored on the phone**, because backups are made without the
  user (section 6). Someone with root access can have it decrypted as well.
- **Android's own backup contains the database** (`data_extraction_rules.xml`,
  `backup_descriptor.xml`), if the user has turned it on in the settings of the phone. The lock is not
  part of it, so the app is **unlocked after moving to a new phone**, and the lock has to be turned on
  again. Photos are only in a direct transfer to a new phone (Android 12 and newer), not in the backup
  in the cloud, and the settings of the automatic backup are in neither.
- Malware with root or accessibility rights can watch the screen and the input.

If the PIN and the answer are both forgotten, nobody can open the app. The only way out is to delete
its data in the settings of the phone and to import an export or backup made earlier.

## 2. What is stored

The lock is on exactly when a PIN is stored; there is no separate switch. Turning it off needs the
PIN and removes all of these from the private preferences file `security_prefs` (`PinManager`):

| Key | Content |
|---|---|
| `pin.record` | Hash of the PIN |
| `answer.question` | The question, in plain text because it has to be shown |
| `answer.record` | Hash of the answer, without spaces, punctuation and capital letters |
| `pin.fails`, `pin.lastFail`, `pin.bootRef` | Wrong PINs in a row, time of the last one, start of the phone |
| `answer.fails`, `answer.lastFail`, `answer.bootRef` | The same for the answer |

A hash is `v1:pbkdf2-sha1:<iterations>:<salt>:<hash>`: PBKDF2 with HMAC-SHA1, 100,000 iterations, a
random salt of 16 bytes, 20 bytes of output, both in hex. SHA-1 because Android has PBKDF2 with
SHA-256 only since version 8; for this use, SHA-1 is not weak. Records with fewer iterations are
renewed after a correct PIN.

A record that cannot be read still counts as "on" and matches nothing. The user then sets a new PIN
with the security question.

PINs and answers are kept as `char[]` and overwritten after use as far as possible. Views and the
Java runtime may still hold copies. They are never in saved state, so if Android closes the app
during setup, it starts again from the beginning.

The same holds for the passwords of backups. When the phone is turned, a typed password is handed to
the new screen in memory (`KeptSecrets`) and overwritten there. The fields are closed to autofill and
ask the keyboard not to learn from them.

## 3. Waits after wrong tries

| Wrong PINs in a row | 1 to 4 | 5 | 6 | 7 | 8 | 9 | 10 and more |
|---|---|---|---|---|---|---|---|
| Wait | none | 30 s | 1 min | 5 min | 15 min | 30 min | 60 min |

| Wrong answers in a row | 1 to 3 | 4 | 5 | 6 | 7 and more |
|---|---|---|---|---|---|
| Wait | none | 15 min | 1 h | 4 h | 24 h |

- A try is stored as wrong **before** it is checked, so closing the app in between gains nothing.
  If it cannot be stored, it is not checked.
- Time is measured from the start of the phone, not by the clock that the user can set. After a
  restart or a change of the clock by more than 2 minutes the wait begins again. It can become
  longer, never shorter.
- Changing the PIN, changing the question and turning the lock off count wrong PINs in the same way.
- A correct answer allows setting a new PIN for 5 minutes, once, and only while the sheet is open.
- The count is reset by deleting the app's data, which also deletes the expenses, or with root.

## 4. How locking works

`AppLock` is what the rest of the app uses. `AppLockGuard` is registered for all activities, so an
activity cannot forget to be protected, whether it was opened from the launcher, a widget, a shortcut
or a notification:

1. When an activity starts while the app is locked, its content becomes invisible before the first
   frame is drawn, and `LockScreenActivity` opens over it. Dialogs that Android opens again after
   closing the app are covered too. This needs them to be `DialogFragment`s.
2. A new process always starts locked. Nothing about being unlocked is stored.
3. The app locks when none of its activities has been visible for 0.7 seconds, or 10 seconds while a
   screen is rebuilt after turning the phone. **Lock now**, the padlock at the top, locks at once.
4. What was typed on the lock screen, and a check that is still running, are dropped when the user
   leaves it.
5. Messages at the bottom of the screen may contain amounts and names. `Ui` holds them back until the
   app is unlocked (`AppLock.whenUnlocked`).

**Pickers and the camera.** Choosing a file, folder or photo and taking a picture happen in other
apps. `AppLock.openExternal(...)`, or `expectExternalScreen()` just before opening one, keeps the app
unlocked meanwhile. Files and folders are opened with `ExternalPicker`, which does this. It holds for
the next leaving only, must be used within 10 seconds, and ends after **2 minutes** away.
In those 2 minutes, someone who takes the phone can go back to the app without the PIN, also if the
user pressed Home in the picker. If Android closes the app meanwhile, it is locked.

**Exceptions.** Only an activity marked with `ShowsWhileLocked` may show while the app is locked. The
only one is `QuickAddActivity`, which adds an expense from the widget or the shortcut without the PIN.
It runs in a task of its own. Being in it does not unlock the app and does not keep it unlocked.
While the lock is on, it shows nothing that the user has entered before (`QuickAddActivity.hidesData`):

- There are no title suggestions and no choice of a group, and the message after saving does not name
  the group.
- Of the categories and types it offers only the built-in ones that still have their first name, so
  one that is missing tells that it was renamed or deleted. They are in the order of the user.
- Tags can be typed, but none is suggested, and the field does not say whether there is one of that
  name already (`TagField`). When the expense is saved, it gets the existing tag of that name.
- Photos and a note can be added. Only those of the sheet itself can be seen.
- Turning the lock on closes a sheet that is open, and one that Android had saved before does not come
  back.

Anyone with the unlocked phone can therefore add expenses, but not read, change or delete any. What
someone has typed or added in the sheet and not saved stays there until it is closed.

The camera or the photo picker that the sheet opens gives no one time to use the app without the PIN:
`AppLock.openExternal` allows that only if a screen of the app itself is visible.

**The widget** (`AddWidget`) is drawn by the launcher, outside the app. It is only a "+" and shows
nothing of the user.

**The lock screen** (`PinPadView`): 1 and 2 are the top corners, 3 and 4 the left and right edge, 5
and 6 the bottom corners. The strip down the middle checks the PIN; holding it for 2 seconds asks the
security question. Android shows its start screen before the black screen when the app is opened. With
TalkBack, the zones are read out as "1" to "6" and "Check PIN", and are used like buttons. This tells
bystanders that there is a PIN, and may speak the digits; headphones help. A keyboard works as well.

## 5. The backup file

A `.kakei` file is a stream of any length, encrypted in chunks (`BackupCrypto`). What is in the
stream is described in [DATA_FORMAT.md](DATA_FORMAT.md#the-encrypted-backup).

### Header, 59 bytes

Numbers are big-endian.

| Offset | Bytes | Content |
|---|---|---|
| 0 | 8 | `KAKEIBAK` in ASCII |
| 8 | 1 | Version: 1 |
| 9 | 1 | Flags: 0 |
| 10 | 1 | Key derivation: 1 = PBKDF2 with HMAC-SHA1 |
| 11 | 1 | Encryption: 1 = AES-256-GCM in chunks |
| 12 | 4 | Iterations: 600,000 (at most 20,000,000) |
| 16 | 4 | Chunk size: 65,536 (at most 1,048,576) |
| 20 | 16 | Salt, random |
| 36 | 7 | Nonce prefix, random |
| 43 | 16 | Check value, to tell a wrong password from a damaged file |

### Keys

```
master = PBKDF2-HMAC-SHA1(password, salt, iterations, 20 bytes)
key    = HMAC-SHA256(master, "Kakei backup v1 enc"   || 0x01)
check  = HMAC-SHA256(master, "Kakei backup v1 check" || 0x01), first 16 bytes
```

The password is normalised to Unicode NFC and encoded as UTF-8. The salt is new for every file, and so
is the key.

Files from before version 15 (`.mebackup`) begin with `MEBACKUP` instead, and their two labels have the
name that the app had then in place of "Kakei"; its bytes are in `EarlierName`. All else is the same. The
app reads both kinds (`BackupCrypto.Kind`) and writes only the new one.

600,000 iterations are fewer than the 1,300,000 that OWASP recommends for SHA-1. That is a compromise
with old phones. The number is stored in each file, so it can be raised without a new version. A long
password matters far more.

### Chunks

The content is cut into chunks of the chunk size; the last one may be shorter, and is empty if there
is no content. Each is stored as ciphertext followed by its 16-byte tag, directly after one another.

- Nonce, 12 bytes: nonce prefix (7), number of the chunk from 0 (4), 1 for the last chunk or else 0 (1)
- Additional authenticated data: the whole header

| Attack or damage | Why it is detected |
|---|---|
| Any changed byte in a chunk | The tag of the chunk |
| Any changed byte in the header | Refused, or another key, or the tag of every chunk |
| Chunks swapped, repeated or left out | The number in the nonce |
| File cut off, even exactly between chunks | No chunk has the mark of the last one |
| Something added at the end | The chunk marked as the last one is no longer at the end |
| Chunks of another backup with the same password | Another salt, so another key |
| Writing was interrupted | Only `finish()` writes the last chunk |

### Using it

Writing:

```java
try (BackupCrypto.Writer out = BackupCrypto.encrypt(file, password)) {
    ... // write; a ZipOutputStream around it needs its own finish() first
    out.finish();
}
BackupCrypto.open(() -> reopen(file), password).close(); // checks what was really written
```

Reading:

```java
try (BackupCrypto.Verified backup = BackupCrypto.open(source, password);
     InputStream content = backup.content()) {
    ... // import in one database transaction
}
```

- `open` reads and checks the **whole** file and gives out nothing of it. The content is available
  only from the `Verified` that it returns, so nothing unchecked can be used by mistake.
- `content()` reads the file a second time, because it may be too large for the memory. Everything is
  authenticated again. If the file was changed in the meantime, reading throws. The import must
  therefore be one transaction. `BackupJob` copies the photos to a folder of their own first, and
  moves them inside the transaction, when everything has been read.
- Both need memory for about two chunks, whatever the length.
- `BackupException.reason` says what to tell the user: not a backup, wrong password, damaged, or made
  by a newer version. Any other `IOException` means that the file could not be read. A change to the
  salt, iterations or check value in the header looks like a wrong password.
- Deriving the key is slow on purpose, so not on the main thread; and not on the thread of the lock
  (`SecureTaskViewModel`), where a long backup would keep the user from unlocking.
- The content is authentic, but it still has to be checked like any import: whoever knows the password
  can put anything into a backup, such as paths with `..` in a ZIP. `BackupContent` only takes entries
  with the names it expects, and never uses a name from the file as a path.
- The size of the file shows about how much is in it.

### What is never in it

A backup has the settings of the app, but not

- the PIN, the security question and its answer, or whether the app lock is on,
- the password, the folder and the list of files of the automatic backup, or whether it is on or
  encrypted.

A restore therefore never turns on the lock or the automatic backup, and cannot make a phone write files
without encryption or delete any. `SettingsBackup` writes only what it names, and checks every value of a
backup before it takes it over. What it leaves out on purpose is in `SettingsBackup.LEFT_OUT`.
`StoredSettingsTest` reads the source code and fails if the app stores a new value that is in neither.

### Reading a backup without the app

Python 3 with the package `cryptography`. Usage: `python3 decrypt.py FILE PASSWORD OUTPUT`

```python
import hashlib, hmac, struct, sys, unicodedata
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

data, password = open(sys.argv[1], "rb").read(), sys.argv[2]
assert data[:12] == b"KAKEIBAK\x01\x00\x01\x01", "not a backup of version 1"
header = data[:59]
iterations, chunk = struct.unpack(">II", header[12:20])
salt, prefix, check = header[20:36], header[36:43], header[43:59]

master = hashlib.pbkdf2_hmac("sha1", unicodedata.normalize("NFC", password).encode(),
                             salt, iterations, 20)
def derive(use):
    return hmac.new(master, b"Kakei backup v1 " + use + b"\x01", hashlib.sha256).digest()
if not hmac.compare_digest(derive(b"check")[:16], check):
    sys.exit("wrong password")
aes = AESGCM(derive(b"enc"))
with open(sys.argv[3], "wb") as out:
    position, number = 59, 0
    while True:
        end = position + chunk + 16
        last = end >= len(data)
        nonce = prefix + struct.pack(">IB", number, last)
        out.write(aes.decrypt(nonce, data[position:end], header))
        if last:
            break
        position, number = end, number + 1
```

For a `.mebackup` file, change the two texts as described under [Keys](#keys).

If it stops with `InvalidTag`, the file is damaged; then delete the incomplete output.

### Changing the format

Never change what version 1 means: users keep old files. For a new version, raise the version byte,
use new labels for the keys, and keep reading version 1. The test `golden_opensForEver` holds one
file of version 1 of each kind that must always open.

## 6. Automatic backup, photos and permissions

**The password** is encrypted with AES-256-GCM. The key is made in the Android Keystore and cannot be
read from there, not even by the app (`PasswordBox.Keystore`). It does not ask for the screen lock of
the phone, because backups are also made while the phone is locked. The encrypted password is in the
private preferences file `auto_backup`. If the key is lost, the automatic backup stops with a message and
asks for the password again. It never writes a file without encryption instead. Turning it off, or
changing to CSV, deletes the password and the key.

**The folder** is chosen by the user in the file picker of Android, which gives the app access to that
folder only. If another app copies the folder to a cloud, the backups go there too; the app cannot tell.

**Photos** are in the private storage of the app, without encryption, like the database. Place, time and
all other details that a camera stores are removed. The camera app gets access to a single empty file
(`FileProvider`), which is deleted when the photo has been added. The gallery sees none of this, but the
original of a picture that was chosen from there stays in it.

**Permissions.** The app asks for none and has no access to the internet. The library WorkManager adds
four that need no consent: `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `FOREGROUND_SERVICE` and
`ACCESS_NETWORK_STATE`. The last one tells only whether there is a connection. The app does not use it.

## 7. Tests

- Without a phone: `LockStateTest` (when it locks), `PinManagerTest` (waits, restarts, clock changes,
  failed writes), `AppLockTest` (guard, closed app, dialogs, quick-add, pickers), `LockScreensTest`
  (setup, lock screen, forgotten PIN, changes), `QuickAddTest` (what the sheet shows while the lock is
  on, and that it tells nothing about tags that exist), `SettingsLockTest` (settings and menu; also searches the
  code for pickers that would lock the app and for dialogs that are not fragments), `BackupScreensTest`
  (passwords, also that none is in saved state), `AutoBackupScreenTest` (problems are told, also after
  unlocking), `BackupCryptoTest` (every attack listed above),
  `CredentialHasherTest`, `PinRulesTest`, `PinBufferTest`, `BackupTest` (damaged and hostile files),
  `AutoBackupTest` (lost password, other files in the folder), `PhotoStoreTest` (nothing but pixels),
  `SettingsBackupTest`, `StoredSettingsTest` and `QaSettingsRestoreTest` (no secret in a backup, and
  nothing that a backup has for settings harms the phone), `InsightsAcrossTest` (while the app is locked,
  no section of Insights is visible).
- On a phone: `SecurityCryptoDeviceTest` runs the encryption with Android's own implementation.

Only on a phone can be seen what the recent apps and screenshots show, whether anything flashes before
the lock screen, how the zones work with TalkBack, and whether the Android Keystore keeps the password of
the automatic backup.
