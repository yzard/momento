#!/usr/bin/env python3
import http.server, sys
from pathlib import Path

class SPA(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *args, directory=None, **kwargs):
        super().__init__(*args, directory=directory, **kwargs)
    def do_GET(self):
        path_only = self.path.split('?', 1)[0]
        path = Path(self.directory) / path_only.lstrip('/')
        self.path = path_only
        if path_only != '/' and not path.is_file() and not path.is_dir():
            self.path = '/index.html'
        return super().do_GET()
    def log_message(self, fmt, *args):
        sys.stderr.write("%s - %s\n" % (self.address_string(), fmt % args))

if __name__ == '__main__':
    directory, port = sys.argv[1], int(sys.argv[2])
    http.server.ThreadingHTTPServer(('127.0.0.1', port), lambda *a, **k: SPA(*a, directory=directory, **k)).serve_forever()
