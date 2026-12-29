import gi
gi.require_version('Gtk', '3.0')
from gi.repository import Gtk
w = Gtk.Window(title='p1-cover'); w.set_default_size(1200, 800)
w.add(Gtk.Label(label='Phase 1 measurement: this window covers the prototype for about a minute.'))
w.connect('destroy', Gtk.main_quit); w.show_all(); Gtk.main()
