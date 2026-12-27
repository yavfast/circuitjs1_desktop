#!/bin/sh
# The app of target/site on a screen of its own, never on the developer's: app.sh start <work dir> | app.sh stop <work dir>
# start prints the url of the instance and writes it to <work dir>/url; stop ends only what start began there.
set -eu
cmd=${1:-}; dir=${2:-}
[ -n "$dir" ] || { sed -n 2,3p "$0"; exit 2; }
root=$(cd "$(dirname "$0")/../../../.." && pwd)
# ours <name>: the process of the pid file still is the one start began (a pid can be reused)
ours() {
  [ -s "$dir/$1.pid" ] && [ -r "/proc/$(cat "$dir/$1.pid")/cmdline" ] || return 1
  { tr '\0' ' ' <"/proc/$(cat "$dir/$1.pid")/cmdline"; } 2>/dev/null | grep -qF -- "$(cat "$dir/$1.mark")"
}
stop() {
  for p in nw xvfb; do
    if ours $p; then
      kill "$(cat "$dir/$p.pid")" 2>/dev/null || true
      i=0; while ours $p && [ $i -lt 10 ]; do sleep 1; i=$((i + 1)); done
      if ours $p; then echo "still running: $p $(cat "$dir/$p.pid")" >&2; return 1; fi
    fi
    rm -f "$dir/$p.pid" "$dir/$p.mark"
  done
  rm -f "$dir/url"
}
# below <pid> <ancestor>: the process is the ancestor or a descendant of it
below() { q=$1; while [ "${q:-1}" -gt 1 ]; do [ "$q" = "$2" ] && return 0; q=$(ps -o ppid= -p "$q" 2>/dev/null | tr -d ' '); done; return 1; }
case $cmd in
start)
  [ -f "$root/target/site/circuitjs.html" ] || { echo "no build: npm run buildgwt" >&2; exit 1; }
  mkdir -p "$dir"; dir=$(cd "$dir" && pwd)
  if ours nw || ours xvfb; then echo "already running in $dir: stop it first, or take another folder" >&2; exit 1; fi
  nw=$(ls -d "$root"/node_modules/nw/nwjs-sdk-*/nw | tail -1)
  n=120; while :; do
    while [ -e "/tmp/.X$n-lock" ]; do n=$((n + 1)); done
    setsid Xvfb ":$n" -screen 0 1600x1000x24 -nolisten tcp >"$dir/xvfb.log" 2>&1 & echo $! >"$dir/xvfb.pid"; echo "Xvfb :$n " >"$dir/xvfb.mark"
    sleep 1; ours xvfb && break
    n=$((n + 1)); [ $n -lt 160 ] || { echo "no screen: $dir/xvfb.log" >&2; exit 1; }
  done
  env -u WAYLAND_DISPLAY -u XDG_SESSION_TYPE DISPLAY=":$n" setsid "$nw" --ozone-platform=x11 --user-data-dir="$dir/profile" "$root/target/site" >"$dir/nw.log" 2>&1 & pid=$!
  echo $pid >"$dir/nw.pid"; echo "--user-data-dir=$dir/profile" >"$dir/nw.mark"
  i=0; while [ $i -lt 40 ]; do sleep 1; i=$((i + 1))
    for f in "$HOME"/.circuitjs1/instances/*.json; do
      [ -f "$f" ] || continue; p=${f##*/}
      if below "${p%%-*}" $pid; then grep -o 'http://127[^"]*' "$f" | head -1 | tee "$dir/url"; exit 0; fi
    done; done
  echo "the app did not start: $dir/nw.log" >&2; stop; exit 1 ;;
stop) [ -d "$dir" ] || exit 0; dir=$(cd "$dir" && pwd); stop ;;
*) sed -n 2,3p "$0"; exit 2 ;;
esac
