#!/bin/sh
# Runs one check script on a virtual display and a session bus of its own.
cd "$(dirname "$0")" && exec env -u WAYLAND_DISPLAY GDK_BACKEND=x11 dbus-run-session -- xvfb-run -a -s '-screen 0 1400x900x24' node "$@"
