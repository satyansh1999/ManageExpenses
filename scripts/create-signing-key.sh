#!/bin/bash
# Creates the key that release builds of Kakei are signed with. Run it once, in a terminal: it asks
# for a new password. See docs/BUILDING.md, "Signing".
#
# Everything stays in one folder outside the repository, ~/Kakei-signing or $KAKEI_SIGNING_DIR:
#   kakei.jks      the key
#   password.txt   its password, for the build; only you can read it
set -euo pipefail
umask 077 # what is created here is for this user alone

folder="${KAKEI_SIGNING_DIR:-$HOME/Kakei-signing}"
key="$folder/kakei.jks"
password_file="$folder/password.txt"

if [ -e "$key" ] || [ -e "$password_file" ]; then
  echo "There is a key in $folder already. Nothing was changed."
  echo "Do not replace it: installed copies of the app can only be updated with that key."
  exit 1
fi

keytool="${JAVA_HOME:+$JAVA_HOME/bin/}keytool"
command -v "$keytool" > /dev/null || { echo "keytool not found. Set JAVA_HOME to a JDK."; exit 1; }

echo "Choose a password for the signing key of Kakei: at least 8 letters, digits or simple signs."
echo "What you type is not shown."
read -r -s -p "Password: " password; echo
read -r -s -p "Again:    " again; echo
[ "$password" = "$again" ] || { echo "The two are not the same. Nothing was created."; exit 1; }
[ "${#password}" -ge 8 ] || { echo "That is too short. Nothing was created."; exit 1; }
# Other characters are read differently from one computer to another.
if LC_ALL=C grep -q '[^!-~]' <<< "$password"; then
  echo "Please use no spaces, accents or emoji. Nothing was created."
  exit 1
fi

mkdir -p "$folder"
# Through the environment, because other programs can see the arguments of a command. Valid for about
# 100 years, as Android needs the same key for every update.
KAKEI_PASSWORD="$password" "$keytool" -genkeypair -keystore "$key" -storetype PKCS12 -alias kakei \
  -keyalg RSA -keysize 4096 -sigalg SHA256withRSA -validity 36500 \
  -dname "CN=Satyansh Singh, O=Kakei" -storepass:env KAKEI_PASSWORD
printf '%s\n' "$password" > "$password_file"

echo
echo "Done. The key is in $folder"
echo "Now back it up: copy kakei.jks to a safe place that is not this computer, and put the password"
echo "in your password manager. Without both, the installed app can never be updated again."
