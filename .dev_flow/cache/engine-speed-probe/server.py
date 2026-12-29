#!/usr/bin/env python3
"""Loopback static server for the engine speed probe.

Usage: server.py <site dir> <probe.js> <port> <result file>
Serves the site, /probe.html (circuitjs.html with the probe script appended),
/probe.js, and takes one POST /result which it writes to <result file> and exits.
"""
import http.server
import os
import sys
import threading

site, probe_js, port, result = sys.argv[1], sys.argv[2], int(sys.argv[3]), sys.argv[4]


class H(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *a, **k):
        super().__init__(*a, directory=site, **k)

    def log_message(self, *a):
        pass

    def _send(self, body, ctype):
        self.send_response(200)
        self.send_header('Content-Type', ctype)
        self.send_header('Content-Length', str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        p = self.path.split('?')[0]
        if p == '/probe.html':
            with open(os.path.join(site, 'circuitjs.html'), 'rb') as f:
                html = f.read()
            html = html.replace(b'</body>', b'<script src="/probe.js"></script></body>')
            return self._send(html, 'text/html; charset=utf-8')
        if p == '/probe.js':
            with open(probe_js, 'rb') as f:
                return self._send(f.read(), 'application/javascript')
        return super().do_GET()

    def do_POST(self):
        n = int(self.headers.get('Content-Length', '0'))
        with open(result, 'wb') as f:
            f.write(self.rfile.read(n))
        self._send(b'ok', 'text/plain')
        threading.Thread(target=self.server.shutdown, daemon=True).start()


http.server.ThreadingHTTPServer(('127.0.0.1', port), H).serve_forever()
