#!/usr/bin/env bash
# End-to-end test on a running Android emulator: drives the battery and checks what the app shows.
# Takes about four minutes, because the app really waits a minute before each reminder.
#
#   ./build.sh build && test/emulator.sh emulator-5554
#
# It clears the app's settings and fakes the battery, so it refuses to run on a real phone.
set -u
cd "$(dirname "$0")/.."

SERIAL=${1:-}
case "$SERIAL" in emulator-*) ;; *) echo "usage: test/emulator.sh emulator-NNNN" >&2; exit 2 ;; esac
P=io.github.aryan_techie.pbbattery
SHOTS=${SHOTS:-}                        # set to a folder to keep a screenshot of every popup
failed=0

on() { adb -s "$SERIAL" "$@" < /dev/null; }
sh_() { on shell "$@" | tr -d '\r'; }
ok() { echo "ok    $1"; }
bad() { echo "FAIL  $1"; failed=1; }
check() { local name=$1; shift; if "$@"; then ok "$name"; else bad "$name"; fi; }
no() { ! "$@"; }

popup() { sh_ dumpsys window windows | grep -q 'PB Battery popup'; }
said() { on logcat -d -s PBBattery:I | grep -q "$1"; }
count() { on logcat -d -s PBBattery:I | grep -c "$1"; }
wait_for() {
  local end=$((SECONDS + $1)); shift
  until "$@"; do
    on get-state > /dev/null 2>&1 || { echo "FAIL  $SERIAL is gone"; exit 1; }
    [ $SECONDS -lt $end ] || return 1
    sleep .5
  done
}
notified() { sh_ dumpsys notification --noredact | grep -q "^ *NotificationRecord(.*pkg=$P .*id=2 "; }
shot() { [ -z "$SHOTS" ] || { mkdir -p "$SHOTS"; sleep .8; on exec-out screencap -p > "$SHOTS/$1.png"; }; }
level() { sh_ cmd battery set level "$1" > /dev/null; }
cable() { if [ "$1" = in ]; then sh_ cmd battery set ac 1; else sh_ cmd battery unplug; fi > /dev/null; }
# Finds the middle of the popup, and 1% of the short side of the screen.
place() {
  local f w h
  f=$(sh_ dumpsys window windows | grep -A 40 'Window{.*PB Battery popup' | grep -oE '(^|[^a-zA-Z])m?[fF]rame=\[[0-9,-]+\]\[[0-9,-]+\]' | head -1 | grep -oE '[0-9]+' | tr '\n' ' ')
  set -- $f
  [ $# = 4 ] || { bad "find the popup on the screen"; X=0 Y=0 U=1; return; }
  X=$((($1 + $3) / 2)) Y=$((($2 + $4) / 2))
  w=$(sh_ wm size | tail -1 | grep -oE '[0-9]+x[0-9]+'); h=${w#*x} w=${w%x*}
  U=$(((w < h ? w : h) / 100))
}

echo "Android $(sh_ getprop ro.build.version.release) (API $(sh_ getprop ro.build.version.sdk)) on $SERIAL"
on install -r build/pb-battery.apk > /dev/null || exit 1
sh_ pm clear $P > /dev/null
sh_ appops set $P SYSTEM_ALERT_WINDOW allow
sh_ pm grant $P android.permission.POST_NOTIFICATIONS > /dev/null 2>&1   # not a permission before Android 13
sh_ input keyevent KEYCODE_WAKEUP
sh_ wm dismiss-keyguard
cable out; level 50
on logcat -c
sh_ am start -W -n $P/.Main > /dev/null
check "starts listening" wait_for 5 said 'listening, limits 20% and 80%'
sh_ input keyevent KEYCODE_HOME

level 20
sleep 10
check "low: quiet at first" no popup
check "low: popup after the grace period" wait_for 65 popup
check "low: asks to connect" wait_for 5 said 'CONNECT at 20%'
shot low
sleep 1
place
sh_ input swipe $X $Y $((X + U * 8)) $Y 300
sleep 1
check "short drag springs back" popup
sh_ input swipe $X $Y $((X + U * 40)) $Y 300
check "drag dismisses" wait_for 2 no popup

cable in
check "cable in after a reminder: popup" wait_for 5 popup
check "cable in: says charging" wait_for 5 said 'CHARGING at 20%'
shot charging
check "closes by itself" wait_for 10 no popup

level 80
check "high: popup" wait_for 75 popup
check "high: asks to disconnect" wait_for 5 said 'DISCONNECT at 80%'
shot high
sleep 1
place
sh_ input tap $X $Y
check "tap closes" wait_for 2 no popup
cable out
check "cable out after a reminder: says stopped" wait_for 5 said 'STOPPED at 80%'
shot stopped

sh_ appops set $P SYSTEM_ALERT_WINDOW deny
level 20
check "no popup permission: notification instead" wait_for 75 notified
check "no popup permission: no popup" no popup
sh_ appops set $P SYSTEM_ALERT_WINDOW allow

before=$(count 'listening')
sh_ am crash $P
restarted() { [ "$(count 'listening')" -gt "$before" ]; }
check "comes back after a crash" wait_for 40 restarted
asked=$(count 'CONNECT at 20%')
sleep 65
check "same reminder is not repeated after that" [ "$(count 'CONNECT at 20%')" = "$asked" ]
cable in
check "cable in clears the notification" wait_for 5 no notified

sh_ cmd battery reset > /dev/null
[ $failed = 0 ] && echo "all passed" || echo "some checks failed"
exit $failed
