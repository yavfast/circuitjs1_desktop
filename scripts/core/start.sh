#!/bin/sh
# [SP_DSH_02_09] "Missing engine": the start script of the plain archive of the desktop shell.
# It lies in the archive's folder under the program's name, beside bin/ with the program
# itself, and works from any folder. Before the program starts it checks that the system
# has the web engine the program is linked to; a system package declares the engine as its
# dependency, an archive cannot. The texts are English, as the core's own are (SP_DSH_DEC_08);
# src-tauri/src/engine.rs holds the same floor and package names, and a test there reads
# this file.

self=$(readlink -f -- "$0" 2>/dev/null) || self=$0
here=$(CDPATH= cd -- "$(dirname -- "$self")" && pwd -P) || {
    printf '%s\n' "The folder of the program could not be entered: $self" >&2
    exit 2
}
program="$here/bin/circuitjs1-desktop"
engine_library="libwebkit2gtk-4.1.so.0"

# Whether the system lacks the engine. The loader's own answer for this program is asked
# first; when nothing can tell, the engine counts as present and the loader has the word.
# CIRCUITJS1_SKIP_ENGINE_CHECK set to anything starts the program without the check.
engine_is_missing() {
    [ -z "${CIRCUITJS1_SKIP_ENGINE_CHECK:-}" ] || return 1
    if command -v ldd >/dev/null 2>&1; then
        libraries=$(ldd "$program" 2>/dev/null) || return 1
        case $libraries in
            *"$engine_library => not found"*) return 0 ;;
        esac
        return 1
    fi
    # the system's list of libraries does not know a library the loader is shown another way
    [ -z "${LD_LIBRARY_PATH:-}" ] || return 1
    for tool in ldconfig /sbin/ldconfig /usr/sbin/ldconfig; do
        if command -v "$tool" >/dev/null 2>&1; then
            known=$("$tool" -p 2>/dev/null) || return 1
            case $known in
                *"$engine_library"*) return 1 ;;
            esac
            return 0
        fi
    done
    return 1
}

# The message on the error output, and in a window of the first message tool the desktop
# has, when the session has a display. The window is waited for: the user closes it.
tell() {
    printf '%s\n' "$2" >&2
    [ -n "${DISPLAY:-}${WAYLAND_DISPLAY:-}" ] || return 0
    if command -v zenity >/dev/null 2>&1; then
        # --no-markup: the text may hold a path, and "&" in it is no markup
        zenity --error --no-markup --title="$1" --text="$2" >/dev/null 2>&1
    elif command -v kdialog >/dev/null 2>&1; then
        kdialog --title "$1" --error "$2" >/dev/null 2>&1
    elif command -v xmessage >/dev/null 2>&1; then
        # one long line would open wider than the screen
        if command -v fold >/dev/null 2>&1; then
            printf '%s\n' "$2" | fold -s -w 70 | xmessage -center -file - >/dev/null 2>&1
        else
            xmessage -center "$2" >/dev/null 2>&1
        fi
    elif command -v notify-send >/dev/null 2>&1; then
        notify-send "$1" "$2" >/dev/null 2>&1
    fi
    return 0
}

if [ ! -x "$program" ]; then
    tell "CircuitJS1 Desktop Mod" "The program is not in its folder: $program is missing. Unpack the archive again and start the program from the unpacked folder."
    exit 2
fi

if engine_is_missing; then
    tell "CircuitJS1 Desktop Mod" "This program needs WebKitGTK 2.54 or newer to draw its page; this system has no WebKitGTK of the 4.1 series. Install the system package of the engine — webkit2gtk-4.1 (libwebkit2gtk-4.1-0 on Debian and Ubuntu, webkit2gtk4.1 on Fedora) — and start the program again. (When the engine is installed where this check does not see it, set CIRCUITJS1_SKIP_ENGINE_CHECK=1.)"
    exit 2
fi

exec "$program" "$@"
