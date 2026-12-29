#!/bin/sh
# usage: kwin.sh <name> <script body>  — runs a KWin script once
f="$(dirname "$0")/kw_$1.js"; printf '%s\n' "$2" > "$f"
qdbus6 org.kde.KWin /Scripting org.kde.kwin.Scripting.unloadScript "p1_$1" >/dev/null 2>&1
id=$(qdbus6 org.kde.KWin /Scripting org.kde.kwin.Scripting.loadScript "$f" "p1_$1") || exit 1
qdbus6 org.kde.KWin "/Scripting/Script$id" org.kde.kwin.Script.run || exit 1
sleep 0.5
qdbus6 org.kde.KWin /Scripting org.kde.kwin.Scripting.unloadScript "p1_$1" >/dev/null
