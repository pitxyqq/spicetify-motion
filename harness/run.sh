#!/usr/bin/env bash
# Runs the patched stand-in on the connected emulator: picks themes in Spicetify's Marketplace as a
# person would, films the animated one, and checks the colors, the beat and that a plain theme stays plain.
set -uo pipefail
cd "$(dirname "$0")/build"
mkdir -p shots
app=com.spotify.music
home="$app/.SpotifyMainActivity"
log=shots/logcat.txt
# No single step may hang the run.
adb() { timeout 60 "$(type -P adb)" "$@"; }

# Software rendering can't keep up with a phone's full resolution, and then the sound stutters too.
adb shell wm size 480x1066
adb shell wm density 186
adb shell svc wifi disable
# The emulator's own slow system apps would cover the screenshots; the log still tells what froze.
adb shell settings put global hide_error_dialogs 1
sleep 60 # let the freshly booted system settle

adb install -r -g standin-patched.apk || exit 1
adb shell setprop log.tag.SpicetifyMotion DEBUG
adb logcat -c
"$(type -P adb)" logcat > "$log" &
logger=$!

failed=
fail() { echo "FAILED: $1"; failed=yes; }
shot() { adb exec-out screencap -p > "shots/$1.png"; }
count() { grep -cE "$1" "$log"; }
robot() { adb shell "am broadcast -p $app -a harness.$1 --es text '$2'" > /dev/null; }
# A slow emulator can still be opening or closing a page, so a tap is tried again.
tap() {
    local before; before=$(count "Harness *: tapped $1")
    for _ in 1 2 3 4 5 6 7 8; do
        robot tap "$1"
        sleep 3
        [ "$(count "Harness *: tapped $1")" -gt "$before" ] && return 0
    done
    fail "nothing called \"$1\" to tap"
}
starts() { count 'Harness *: page='; }
# Runs the rest of the line, which restarts the app, and waits until it's back.
restarting() {
    local before; before=$(starts)
    "$@"
    for _ in $(seq 20); do
        [ "$(starts)" -gt "$before" ] && { sleep 8; return 0; }
        sleep 2
    done
    fail "no restart after $*"
}
# The last start's colors.
colors() { grep 'Harness *: page=' "$log" | tail -1 | grep -qE "$1" || fail "wrong colors: no $1 in $(grep 'Harness *: page=' "$log" | tail -1)"; }
# Opens the Marketplace and searches it, since a list only holds the cards that fit on the screen.
market() { robot open marketplace; sleep 4; robot type "$1"; sleep 2; }

adb shell am start -n "$home"
sleep 12; shot 1-stock
colors 'page=ff121212 default=ff121212 gray=ff121212 view=ff121212 .* scrim=0.6'

market ''; shot 2-marketplace
market 'plain'
tap 'Plain Night'
restarting tap 'Restart now'
shot 3-plain
colors 'page=ff10241a default=ff10241a gray=ff10241a view=ff10241a card=ff1b3a2b accent=ff7bd88f .* scrim=0.6'
[ "$(count 'SpicetifyMotion')" -eq 0 ] || fail "a plain theme started the animations"

market 'animated'; shot 4-search
tap 'Israel'
shot 4-schemes
tap 'flag blue'
# The film holds the opening titles, the beat, its break at 22 s and the drop at 27 s.
adb shell "screenrecord --time-limit 42 --bit-rate 8000000 /sdcard/run.mp4" &
film=$!
sleep 1
restarting tap 'Restart now'
shot 5-israel
wait $film
adb pull /sdcard/run.mp4 shots/run.mp4
ffmpeg -v error -i shots/run.mp4 -vf "fps=5,scale=180:-1,tile=20x11" -frames:v 1 shots/film.png
colors 'page=01040a18 default=01040a18 gray=01040a18 view=01040a18 card=400e1d3d accent=ff3d7bff surface=400e1d3d icon=ff040a18 scrim=0.0'
[ "$(count 'SpicetifyMotion: "Israel", behind')" -eq 1 ] || fail "Israel isn't playing"
hits=$(count 'SpicetifyMotion: hit level')
drops=$(count 'SpicetifyMotion: hit level.*drop')
echo "$hits hits heard, $drops drops"
[ "$hits" -ge 20 ] || fail "too few hits"
[ "$drops" -ge 1 ] || fail "no drop"

tap 'Theme effects'
sleep 2; shot 6-effects
adb shell input swipe 240 850 240 350 1200
sleep 3; shot 7-effects-lower
tap 'Preview drop'
shot 8-drop
robot open appearance; sleep 4; shot 9-appearance
tap 'Theme effects'
restarting tap 'Behind the pages'
shot 10-front
colors 'page=ff040a18 .* card=ff0e1d3d .* icon=ff040a18 scrim=0.6'
[ "$(count 'SpicetifyMotion: "Israel", in front of')" -eq 1 ] || fail "the emblem isn't in front of the pages"
tap 'Theme effects'
restarting tap 'Behind the pages'

market 'bouncy'
tap 'Bouncy Logo'
restarting tap 'Restart now'
shot 11-logo
colors 'page=011a0b24 .* accent=ffff4fa3 .* scrim=0.0'
[ "$(count 'SpicetifyMotion: "Bouncy Logo", behind')" -eq 1 ] || fail "the logo theme isn't playing"
tap 'Theme effects'
tap 'Preview hits'
shot 12-logo-hits

playing=$(count 'SpicetifyMotion: "')
market 'plain'
tap 'Plain Night'
restarting tap 'Restart now'
shot 13-plain-again
colors 'page=ff10241a .* scrim=0.6'
[ "$(count 'SpicetifyMotion: "')" -eq "$playing" ] || fail "the animations outlived their theme"

adb get-state || fail "the emulator is gone"
kill $logger 2> /dev/null
grep -E 'Harness|SpicetifyMotion|Spicetify *:|AndroidRuntime' "$log" | grep -v 'hit level\|levels' | tail -80
if grep -A3 'FATAL EXCEPTION' "$log" | grep -q "$app"; then fail "the app crashed"; fi
if grep -q "ANR in $app" "$log"; then fail "the app stopped responding"; fi
if grep -qE ' [WE] SpicetifyMotion' "$log"; then fail "the animations logged a problem"; fi
[ -z "$failed" ]
