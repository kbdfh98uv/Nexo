"""Nexo: local-only browser UI and limited HTTPS relay."""
import argparse
import http.server
import re
import secrets
import sys
import urllib.request
import urllib.error
import webbrowser
import threading
from pathlib import Path

GEMINI = re.compile(r"/api/gemini/([A-Za-z0-9._-]{1,100}:(?:streamGenerateContent\?alt=sse|generateContent))")
CF = re.compile(r"/api/cf/([a-fA-F0-9]{32}/ai/run/@cf/black-forest-labs/(?:flux-2-klein-9b|flux-2-klein-4b|flux-2-dev|flux-1-schnell))")

def target(path):
    m = GEMINI.fullmatch(path)
    if m:
        return "https://generativelanguage.googleapis.com/v1beta/models/" + m[1]
    m = CF.fullmatch(path)
    if m:
        return "https://api.cloudflare.com/client/v4/accounts/" + m[1]
    return None

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None

OPENER = urllib.request.build_opener(NoRedirect())

class Handler(http.server.BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def trusted(self):
        host = "127.0.0.1:" + str(self.server.server_port)
        return self.headers.get("Host") == host and self.headers.get("Origin") in (None, "http://" + host)

    def do_GET(self):
        if not self.trusted() or self.path != "/":
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(self.server.html)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("X-Frame-Options", "DENY")
        self.end_headers()
        self.wfile.write(self.server.html)

    def do_POST(self):
        if not self.trusted() or not secrets.compare_digest(
            self.headers.get("X-Nexo-Session", ""), self.server.token
        ):
            self.send_error(403)
            return
        url = target(self.path)
        if not url:
            self.send_error(404)
            return
        try:
            size = int(self.headers.get("Content-Length", "-1"))
        except ValueError:
            size = -1
        if not 0 < size <= 24 * 1024 * 1024:
            self.send_error(413)
            return
        self.connection.settimeout(30)
        try:
            body = self.rfile.read(size)
            if len(body) != size:
                self.send_error(400)
                return
        except OSError:
            return
        headers = {"Content-Type": self.headers.get("Content-Type", "application/json")}
        auth = "x-goog-api-key" if self.path.startswith("/api/gemini/") else "Authorization"
        headers[auth] = self.headers.get(auth, "")
        req = urllib.request.Request(url, data=body, headers=headers, method="POST")
        try:
            response = OPENER.open(req, timeout=180)
        except urllib.error.HTTPError as exc:
            code = exc.code
            exc.close()
            self.send_error(code if 400 <= code <= 599 else 502)
            return
        except (OSError, ValueError):
            self.send_error(502)
            return
        with response:
            self.send_response(200)
            self.send_header("Content-Type", response.headers.get("Content-Type", "application/octet-stream"))
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.end_headers()
            count = 0
            try:
                while True:
                    data = response.read1(8192)
                    if not data:
                        break
                    count += len(data)
                    if count > 32 * 1024 * 1024:
                        break
                    self.wfile.write(data)
                    self.wfile.flush()
            except OSError:
                pass

def main():
    parser = argparse.ArgumentParser(description="NexoAI desktop")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--no-browser", action="store_true")
    args = parser.parse_args()
    root = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent))
    html = (root / "web" / "index.html").read_bytes()
    try:
        server = http.server.ThreadingHTTPServer(("127.0.0.1", args.port), Handler)
    except OSError as exc:
        parser.exit(1, "No se pudo abrir el puerto local: " + str(exc) + "\n")
    server.html = html
    server.token = secrets.token_urlsafe(32)
    url = f"http://127.0.0.1:{server.server_port}/#nexo={server.token}"
    print("NexoAI - pulsa Ctrl+C para salir.")
    print(url, flush=True)
    if not args.no_browser:
        threading.Thread(target=webbrowser.open, args=(url,), daemon=True).start()
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()

if __name__ == "__main__":
    main()
