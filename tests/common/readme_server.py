"""Read-only, loopback-only demo API for capturing the real WebGUI."""

import argparse
import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit

RESOURCES = Path(__file__).parent / "resources" / "readme"
FIXTURE = json.loads((RESOURCES / "api.json").read_text())


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def reply(self, status, body, content_type):
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def dispatch(self, body):
        path = urlsplit(self.path).path
        if path in FIXTURE["images"]:
            return self.reply(200, (RESOURCES / FIXTURE["images"][path]).read_bytes(), "image/jpeg")
        if path == "/api/v1/media/access-ticket":
            response = {"url": f'/api/v1/media/{int(body["mediaId"])}/{body["resource"]}',
                        "expiresAt": "2099-01-01T00:00:00Z"}
        elif path == "/api/v1/media/get-batch":
            response = {"items": [item for item in FIXTURE["responses"][path]["items"]
                                  if item["id"] in body["ids"]]}
        elif path in FIXTURE["responses"]:
            response = FIXTURE["responses"][path]
        else:
            print(f"Unknown demo route: {path}", flush=True)
            return self.reply(404, b'{"detail":"Unknown demo route"}', "application/json")
        self.reply(200, json.dumps(response).encode(), "application/json")

    def do_GET(self):
        self.dispatch({})

    def do_POST(self):
        body = self.rfile.read(int(self.headers.get("Content-Length", "0")))
        self.dispatch(json.loads(body or b"{}"))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, required=True)
    args = parser.parse_args()
    with ThreadingHTTPServer(("127.0.0.1", args.port), Handler) as server:
        print(f"Demo API: http://127.0.0.1:{args.port}", flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
