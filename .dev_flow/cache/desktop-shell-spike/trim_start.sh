#!/bin/sh
# Start test of a locale-trimmed copy of the packaged NW.js application (hardlink copy, removed afterwards).
# usage: trim_start.sh <dir that holds the package dir> <package dir name> <work dir> <variant: kept|enonly|noextras|nolocales>
set -u
BASE=$1; NAME=$2; WORK=$3; VAR=$4
COPY="$BASE/_trim_probe_$VAR"
rm -rf "$COPY"; cp -al "$BASE/$NAME" "$COPY" || exit 2
case $VAR in
  kept)   KEEP='^(en-US|en-GB|cs|da|de|es|es-419|fr|it|ja|nb|pl|pt-BR|pt-PT|ru|uk|zh-CN|zh-TW)(_FEMININE|_MASCULINE|_NEUTER)?\.pak$' ;;
  enonly) KEEP='^en-US\.pak$' ;;
  nolocales) KEEP='^$' ;;
  noextras) KEEP='^(en-US|uk)(_FEMININE|_MASCULINE|_NEUTER)?\.pak$' ;;
  *) echo "unknown variant: $VAR" >&2; rm -rf "$COPY"; exit 2 ;;
esac
ls "$COPY/locales" | grep -Ev "$KEEP" | while read -r f; do rm -f "$COPY/locales/$f"; done
[ "$VAR" = noextras ] && rm -f "$COPY/nw_200_percent.pak" && rm -rf "$COPY/swiftshader"
echo "variant=$VAR files_in_locales=$(ls "$COPY/locales" | wc -l) size_kb=$(du -sk "$COPY" | cut -f1)"
UDD="$WORK/udd_$VAR"; rm -rf "$UDD"; mkdir -p "$UDD"
cat > "$WORK/inner_$VAR.sh" <<EOF
cd "$COPY"
env -u WAYLAND_DISPLAY XDG_SESSION_TYPE=x11 ./CircuitSimulator --ozone-platform=x11 --user-data-dir="$UDD" > "$WORK/nw_$VAR.log" 2>&1 &
PID=\$!
sleep 25
if kill -0 \$PID 2>/dev/null; then echo "alive_after_25s=yes"; else echo "alive_after_25s=no"; fi
echo "windows:"; xdotool search --onlyvisible --name . 2>/dev/null | while read -r w; do xdotool getwindowname \$w; done | sort | uniq -c | head -5
import -window root "$WORK/shot_$VAR.png" 2>/dev/null && echo "shot=$WORK/shot_$VAR.png"
kill \$PID 2>/dev/null; sleep 2; kill -9 \$PID 2>/dev/null
EOF
timeout 60 xvfb-run -a -s "-screen 0 1280x800x24" sh "$WORK/inner_$VAR.sh"
echo "log_lines=$(wc -l < "$WORK/nw_$VAR.log")"; grep -i -m5 "locale\|\.pak\|fatal\|error" "$WORK/nw_$VAR.log" | cut -c1-220
rm -rf "$COPY" "$UDD"
