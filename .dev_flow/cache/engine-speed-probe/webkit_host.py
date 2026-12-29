#!/usr/bin/env python3
"""Minimal WebKitGTK host: the engine Tauri 2 uses on Linux (webkit2gtk-4.1).

Usage: webkit_host.py <url> <seconds> [policy]
policy: default | always | never  (hardware acceleration policy)
"""
import sys

import gi

gi.require_version('Gtk', '3.0')
gi.require_version('WebKit2', '4.1')
from gi.repository import GLib, Gtk, WebKit2  # noqa: E402

url, seconds = sys.argv[1], int(sys.argv[2])
policy = sys.argv[3] if len(sys.argv) > 3 else 'default'

win = Gtk.Window(title='engine probe (WebKitGTK)')
win.set_default_size(1200, 800)
view = WebKit2.WebView()
s = view.get_settings()
if policy == 'always':
    s.set_hardware_acceleration_policy(WebKit2.HardwareAccelerationPolicy.ALWAYS)
elif policy == 'never':
    s.set_hardware_acceleration_policy(WebKit2.HardwareAccelerationPolicy.NEVER)
s.set_enable_write_console_messages_to_stdout(True)
print('webkit', WebKit2.get_major_version(), WebKit2.get_minor_version(), WebKit2.get_micro_version(),
      'accel policy', s.get_hardware_acceleration_policy(), flush=True)
win.add(view)
win.connect('destroy', Gtk.main_quit)
win.show_all()
view.load_uri(url)
GLib.timeout_add_seconds(seconds, Gtk.main_quit)
Gtk.main()
