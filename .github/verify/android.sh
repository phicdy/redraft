#!/usr/bin/env bash
# Runs inside the emulator: installs the debug APK and checks history navigation, rotation and back.
set -uo pipefail
OUT=$1
mkdir -p "$OUT"
LOG="$OUT/A-result.txt"
: > "$LOG"
PKG=com.phicdy.redraft

shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/$1.xml" >/dev/null 2>&1; }
has() { python3 .github/verify/find_text.py "$OUT/$1.xml" "$2" >/dev/null; }
tap() {
  dump "$1"
  local xy
  if xy=$(python3 .github/verify/find_text.py "$OUT/$1.xml" "$2"); then
    adb shell input tap $xy
    sleep 3
    echo "tapped $2 at $xy" >> "$LOG"
  else
    echo "FAIL: '$2' not found on $1" >> "$LOG"
  fi
}
check() { if has "$1" "$2"; then echo "OK: '$2' on $1" >> "$LOG"; else echo "FAIL: '$2' missing on $1" >> "$LOG"; fi; }
check_absent() { if has "$1" "$2"; then echo "FAIL: '$2' still on $1" >> "$LOG"; else echo "OK: '$2' not on $1" >> "$LOG"; fi; }

adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk >> "$LOG" 2>&1
adb shell am start -W -n "$PKG/.MainActivity" >> "$LOG" 2>&1
sleep 6
shot A01Main

tap A01Main "履歴"
shot A02History
dump A02History
check A02History "入力文や結果を検索"
{ echo "--- app databases"; adb shell run-as "$PKG" ls -la databases 2>&1; echo "--- app files"; adb shell run-as "$PKG" ls -laR files 2>&1; } >> "$LOG"

adb shell settings put system user_rotation 1
sleep 4
shot A03HistoryLandscape
dump A03HistoryLandscape
check A03HistoryLandscape "入力文や結果を検索"
adb shell settings put system user_rotation 0
sleep 4

adb shell input keyevent 4
sleep 3
shot A04AfterSystemBack
dump A04AfterSystemBack
check A04AfterSystemBack "履歴"
check_absent A04AfterSystemBack "入力文や結果を検索"

tap A04AfterSystemBack "設定"
shot A05Settings
adb shell input keyevent 4
sleep 3
shot A06AfterSettingsBack
dump A06AfterSettingsBack
check A06AfterSettingsBack "履歴"

adb logcat -d -b crash > "$OUT/A-crash.txt" 2>&1 || true
exit 0
