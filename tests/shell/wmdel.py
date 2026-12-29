# Sends WM_DELETE_WINDOW to an X window: what a window manager's close button does.
import ctypes, sys
c = ctypes
x = c.CDLL('libX11.so.6')
x.XOpenDisplay.restype = c.c_void_p; x.XOpenDisplay.argtypes = [c.c_char_p]
x.XInternAtom.restype = c.c_ulong; x.XInternAtom.argtypes = [c.c_void_p, c.c_char_p, c.c_int]
class Ev(c.Structure):
    _fields_ = [('type', c.c_int), ('serial', c.c_ulong), ('send_event', c.c_int), ('display', c.c_void_p),
                ('window', c.c_ulong), ('message_type', c.c_ulong), ('format', c.c_int), ('data', c.c_long * 5),
                ('pad', c.c_long * 24)]
x.XSendEvent.argtypes = [c.c_void_p, c.c_ulong, c.c_int, c.c_long, c.c_void_p]
x.XFlush.argtypes = [c.c_void_p]
d = x.XOpenDisplay(None)
w = int(sys.argv[1])
e = Ev(); e.type = 33; e.window = w; e.message_type = x.XInternAtom(d, b'WM_PROTOCOLS', 0); e.format = 32
e.data[0] = x.XInternAtom(d, b'WM_DELETE_WINDOW', 0); e.data[1] = 0
x.XSendEvent(d, w, 0, 0, c.byref(e)); x.XFlush(d)
