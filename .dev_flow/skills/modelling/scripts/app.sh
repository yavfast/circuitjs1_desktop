#!/bin/sh
# The app (the debug program of the Tauri shell, the page of target/site inside) on a screen, a home and a session bus
# of its own, never on the developer's: app.sh start <work dir> | app.sh stop <work dir>
# start prints the url of the instance and writes it to <work dir>/url; stop ends only what start began there.
# CORE_BIN names another program. The start follows startCore of tests/shell/launch.mjs.
set -eu
cmd=${1:-}; dir=${2:-}
[ -n "$dir" ] || { sed -n 2,3p "$0"; exit 2; }
root=$(cd "$(dirname "$0")/../../../.." && pwd)
# ours <name>: the process of the pid file still is the one start began (a pid can be reused); the mark is a part
# of its command line (xvfb) or of its environment (app: the home of this folder)
ours() {
  [ -s "$dir/$1.pid" ] && [ -r "/proc/$(cat "$dir/$1.pid")/cmdline" ] || return 1
  { tr '\0' ' ' <"/proc/$(cat "$dir/$1.pid")/cmdline"; tr '\0' ' ' <"/proc/$(cat "$dir/$1.pid")/environ"; } 2>/dev/null | grep -qF -- "$(cat "$dir/$1.mark")"
}
# alive <pid>: some process of the group this pid leads still runs
alive() { kill -0 -- "-$1" 2>/dev/null; }
stop() {
  # the app is a process group: the program, its session bus and the services that bus started
  if ours app; then
    g=$(cat "$dir/app.pid")
    kill -TERM -- "-$g" 2>/dev/null || true
    i=0; while alive "$g" && [ $i -lt 10 ]; do sleep 1; i=$((i + 1)); done
    if alive "$g"; then kill -KILL -- "-$g" 2>/dev/null || true; sleep 1; fi
    if alive "$g"; then echo "still running: app group $g" >&2; return 1; fi
  fi
  rm -f "$dir/app.pid" "$dir/app.mark"
  if ours xvfb; then
    kill "$(cat "$dir/xvfb.pid")" 2>/dev/null || true
    i=0; while ours xvfb && [ $i -lt 10 ]; do sleep 1; i=$((i + 1)); done
    if ours xvfb; then echo "still running: xvfb $(cat "$dir/xvfb.pid")" >&2; return 1; fi
  fi
  rm -f "$dir/xvfb.pid" "$dir/xvfb.mark"
  rm -f "$dir/url"
}
case $cmd in
start)
  core=${CORE_BIN:-$root/src-tauri/target/debug/circuitjs1-desktop}
  [ -x "$core" ] || { echo "no program: npm run buildgwt, then npm run build:core:debug" >&2; exit 1; }
  command -v dbus-run-session >/dev/null || { echo "dbus-run-session is not installed" >&2; exit 1; }
  mkdir -p "$dir"; dir=$(cd "$dir" && pwd)
  if ours app || ours xvfb; then echo "already running in $dir: stop it first, or take another folder" >&2; exit 1; fi
  n=120; while :; do
    while [ -e "/tmp/.X$n-lock" ]; do n=$((n + 1)); done
    setsid Xvfb ":$n" -screen 0 1600x1000x24 -nolisten tcp >"$dir/xvfb.log" 2>&1 & echo $! >"$dir/xvfb.pid"; echo "Xvfb :$n " >"$dir/xvfb.mark"
    sleep 1; ours xvfb && break
    n=$((n + 1)); [ $n -lt 160 ] || { echo "no screen: $dir/xvfb.log" >&2; exit 1; }
  done
  # a home of its own: the profile, the instance records and the single-program name of the developer's copy stay
  # untouched; the session bus is its own too, or the start would be handed to the copy the developer runs
  h=$dir/home; mkdir -p "$h/.config" "$h/.cache" "$h/.local/share" "$h/.tmp" "$h/.run"; chmod 700 "$h/.run"
  env -u WAYLAND_DISPLAY -u XDG_SESSION_TYPE -u XDG_CURRENT_DESKTOP -u DBUS_SESSION_BUS_ADDRESS \
    HOME="$h" XDG_CONFIG_HOME="$h/.config" XDG_CACHE_HOME="$h/.cache" XDG_DATA_HOME="$h/.local/share" XDG_RUNTIME_DIR="$h/.run" \
    TMPDIR="$h/.tmp" DISPLAY=":$n" GDK_BACKEND=x11 \
    setsid dbus-run-session -- "$core" >"$dir/app.log" 2>&1 & pid=$!
  echo $pid >"$dir/app.pid"; echo "HOME=$h " >"$dir/app.mark"
  i=0; while [ $i -lt 40 ]; do sleep 1; i=$((i + 1))
    for f in "$h"/.circuitjs1/instances/*.json; do
      [ -f "$f" ] || continue
      if grep -o 'http://127[^"]*' "$f" | head -1 | tee "$dir/url" | grep -q .; then exit 0; fi
    done; done
  echo "the app did not start: $dir/app.log" >&2; stop; exit 1 ;;
stop) [ -d "$dir" ] || exit 0; dir=$(cd "$dir" && pwd); stop ;;
*) sed -n 2,3p "$0"; exit 2 ;;
esac
