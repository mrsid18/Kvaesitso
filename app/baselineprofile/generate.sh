#!/bin/sh
# Records the baseline and startup profiles on one emulator and saves them in :app:app.
# Usage: app/baselineprofile/generate.sh emulator-5554
set -eu
case "${1:-}" in
    emulator-*) ;;
    *) echo "Name an emulator, such as emulator-5554. This replaces the app's release build on it." >&2; exit 1 ;;
esac
cd "$(dirname "$0")/../.."
adb="${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb -s $1"
test=de.mm20.launcher2.baselineprofile
out=/sdcard/Android/media/$test
dest=app/app/src/main/baselineProfiles

./gradlew :app:app:assembleDefaultNonMinifiedRelease :app:baselineprofile:assembleDefaultNonMinifiedRelease --console=plain -q
$adb install -r app/app/build/outputs/apk/default/nonMinifiedRelease/*.apk
$adb install -r app/baselineprofile/build/outputs/apk/default/nonMinifiedRelease/*.apk
$adb shell "rm -rf $out"
log=$($adb shell am instrument -w \
    -e androidx.benchmark.enabledRules BaselineProfile \
    -e targetAppId de.mm20.launcher2.release \
    "$test/androidx.test.runner.AndroidJUnitRunner")
echo "$log"
echo "$log" | grep -q '^OK (' || exit 1

mkdir -p "$dest"
$adb pull "$out/BaselineProfileGenerator_startup-startup-prof.txt" "$dest/startup-prof.txt"
$adb pull "$out/BaselineProfileGenerator_screens-baseline-prof.txt" "$dest/baseline-prof.txt"
# What runs at startup has to be in the baseline profile too
LC_ALL=C sort -u -o "$dest/baseline-prof.txt" "$dest/baseline-prof.txt" "$dest/startup-prof.txt"
wc -l "$dest"/*.txt
