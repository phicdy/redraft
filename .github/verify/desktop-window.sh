#!/usr/bin/env bash
# Starts the real desktop app on Xvfb, clicks through the top bar and takes screenshots.
set -uo pipefail
OUT=$1
mkdir -p "$OUT"
export XDG_DATA_HOME="$RUNNER_TEMP/xdg-window"
export SKIKO_RENDER_API=SOFTWARE
Xvfb :99 -screen 0 1280x900x24 >/dev/null 2>&1 &
export DISPLAY=:99
sleep 2
./gradlew :desktopApp:run > "$OUT/desktop-run.log" 2>&1 &

wid=""
for _ in $(seq 1 150); do
  wid=$(xdotool search --name '^Redraft$' 2>/dev/null | head -1 || true)
  [ -n "$wid" ] && break
  sleep 2
done
if [ -z "$wid" ]; then
  import -window root "$OUT/W00NoWindow.png"
  echo "window not found" > "$OUT/W-result.txt"
  exit 1
fi
sleep 8
eval "$(xdotool getwindowgeometry --shell "$wid")"
echo "window $wid at $X,$Y size ${WIDTH}x${HEIGHT}" > "$OUT/W-result.txt"
click() { xdotool mousemove "$1" "$2" click 1; sleep 3; }

import -window root "$OUT/W01Main.png"
click $((X + WIDTH - 91)) $((Y + 32))   # 履歴
import -window root "$OUT/W02History.png"
{ echo "--- files under XDG_DATA_HOME/redraft"; ls -la "$XDG_DATA_HOME/redraft" 2>&1; echo "--- ~/.config/redraft"; ls -la "$HOME/.config/redraft" 2>&1; } >> "$OUT/W-result.txt"
click $((X + 33)) $((Y + 32))           # 戻る
import -window root "$OUT/W03BackToMain.png"
click $((X + WIDTH - 33)) $((Y + 32))   # 設定
import -window root "$OUT/W04Settings.png"
pkill -f 'com.phicdy.redraft.desktop.MainKt' || true
exit 0
