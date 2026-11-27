#!/usr/bin/env python3
"""
NEXDROP Unified Dev Server & API Reverse Proxy
Serves static frontend files and proxies /api/ requests to the local Spring Boot backend on 127.0.0.1:8080.
Enables local network and Cloudflare tunnel sharing without cross-origin or port forwarding issues.
"""

import http.server
import http.client
import socketserver
import os
import sys

PORT = 5555
BACKEND_HOST = "127.0.0.1"
BACKEND_PORT = 8080
DIRECTORY = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))

class ThreadedHTTPServer(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True
    allow_reuse_address = True

class DevProxyHandler(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=DIRECTORY, **kwargs)

    def end_headers(self):
        self.send_header("Referrer-Policy", "no-referrer")
        super().end_headers()

    def _rewrite_path(self):
        clean_path = self.path.split("?")[0]
        query = ("?" + self.path.split("?", 1)[1]) if "?" in self.path else ""

        path_map = {
            "/": "/nexdrop/index.html",
            "/login": "/nexdrop/login.html",
            "/register": "/nexdrop/signup.html",
            "/signup": "/nexdrop/signup.html",
            "/activate-account": "/nexdrop/activate-account.html",
            "/resident/login": "/nexdrop/login.html",
            "/reception/login": "/nexdrop/reception/login.html",
            "/runner/login": "/nexdrop/delivery/login.html",
            "/delivery/login": "/nexdrop/delivery/login.html",
            "/admin/login": "/nexdrop/admin/login.html",
            "/resident/dashboard": "/nexdrop/resident/dashboard.html",
            "/reception/dashboard": "/nexdrop/reception/dashboard.html",
            "/runner/dashboard": "/nexdrop/delivery/dashboard.html",
            "/delivery/dashboard": "/nexdrop/delivery/dashboard.html",
            "/admin/dashboard": "/nexdrop/admin/dashboard.html",
            "/admin/staff": "/nexdrop/admin/staff-management.html",
            "/admin/staff-management": "/nexdrop/admin/staff-management.html",
            "/admin/support": "/nexdrop/admin/support.html",
            "/register-society": "/nexdrop/register-society.html",
            "/platform": "/nexdrop/platform/dashboard.html",
            "/platform/login": "/nexdrop/platform/login.html",
            "/platform/dashboard": "/nexdrop/platform/dashboard.html",
            "/platform/society-requests": "/nexdrop/platform/society-requests.html",
            "/platform/societies": "/nexdrop/platform/societies.html",
            "/platform/support": "/nexdrop/platform/support.html",
            "/platform/audit-logs": "/nexdrop/platform/audit-logs.html",
        }
        if clean_path in path_map:
            self.path = path_map[clean_path] + query
            return

        # Fallback resolution: check if file or .html exists in nexdrop/
        target = os.path.join(DIRECTORY, clean_path.lstrip("/"))
        if not os.path.exists(target):
            nd_rel = clean_path.lstrip("/")
            nd_target = os.path.join(DIRECTORY, "nexdrop", nd_rel)
            if os.path.exists(nd_target) and not os.path.isdir(nd_target):
                self.path = "/nexdrop/" + nd_rel + query
                return
            if os.path.exists(nd_target + ".html"):
                self.path = "/nexdrop/" + nd_rel + ".html" + query
                return

            if clean_path.startswith("/runner/"):
                runner_rel = "delivery/" + clean_path[len("/runner/"):]
                runner_target = os.path.join(DIRECTORY, "nexdrop", runner_rel)
                if os.path.exists(runner_target) and not os.path.isdir(runner_target):
                    self.path = "/nexdrop/" + runner_rel + query
                    return
                if os.path.exists(runner_target + ".html"):
                    self.path = "/nexdrop/" + runner_rel + ".html" + query
                    return

    def do_HEAD(self):
        if self.path.startswith("/api/"):
            self.proxy_request("HEAD")
            return
        self._rewrite_path()
        super().do_HEAD()

    def do_GET(self):
        if self.path.startswith("/api/"):
            self.proxy_request("GET")
            return
        self._rewrite_path()
        super().do_GET()

    def do_POST(self):
        if self.path.startswith("/api/"):
            self.proxy_request("POST")
        else:
            super().do_POST()

    def do_PUT(self):
        if self.path.startswith("/api/"):
            self.proxy_request("PUT")
        else:
            super().do_PUT()

    def do_DELETE(self):
        if self.path.startswith("/api/"):
            self.proxy_request("DELETE")
        else:
            self.send_error(405, "Method Not Allowed")

    def do_PATCH(self):
        if self.path.startswith("/api/"):
            self.proxy_request("PATCH")
        else:
            self.send_error(405, "Method Not Allowed")

    def do_OPTIONS(self):
        if self.path.startswith("/api/"):
            self.send_response(200)
            origin = self.headers.get("Origin", "*")
            self.send_header("Access-Control-Allow-Origin", origin)
            self.send_header("Access-Control-Allow-Credentials", "true")
            self.send_header("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, PATCH, OPTIONS")
            req_headers = self.headers.get("Access-Control-Request-Headers", "*")
            self.send_header("Access-Control-Allow-Headers", req_headers)
            self.send_header("Access-Control-Max-Age", "3600")
            self.send_header("Content-Length", "0")
            self.end_headers()
        else:
            super().do_OPTIONS()

    def proxy_request(self, method):
        target_path = self.path
        origin = self.headers.get("Origin", "")
        headers = {}
        for k, v in self.headers.items():
            if k.lower() not in ("host", "origin", "referer"):
                headers[k] = v
        # Ensure Origin forwarded to backend is a local trusted origin
        headers["Origin"] = "http://localhost:5500"
        
        content_length = int(self.headers.get("Content-Length", 0))
        body = self.rfile.read(content_length) if content_length > 0 else None

        conn = http.client.HTTPConnection(BACKEND_HOST, BACKEND_PORT, timeout=None if "stream" in target_path else 15)
        try:
            conn.request(method, target_path, body=body, headers=headers)
            resp = conn.getresponse()
            
            content_type = resp.getheader("Content-Type", "")
            is_sse = "text/event-stream" in content_type

            self.send_response(resp.status)
            for k, v in resp.getheaders():
                if k.lower() not in ("transfer-encoding", "content-encoding", "content-length", "access-control-allow-origin", "access-control-allow-credentials"):
                    self.send_header(k, v)
            if origin:
                self.send_header("Access-Control-Allow-Origin", origin)
                self.send_header("Access-Control-Allow-Credentials", "true")

            if is_sse:
                self.send_header("Cache-Control", "no-cache")
                self.send_header("Connection", "keep-alive")
                self.end_headers()
                while True:
                    line = resp.readline()
                    if not line:
                        break
                    self.wfile.write(line)
                    self.wfile.flush()
            else:
                resp_data = resp.read()
                self.send_header("Content-Length", str(len(resp_data)))
                self.end_headers()
                self.wfile.write(resp_data)
        except Exception as e:
            if not self.wfile.closed:
                try:
                    self.send_error(502, f"Bad Gateway connecting to backend: {e}")
                except Exception:
                    pass
        finally:
            conn.close()

if __name__ == "__main__":
    server = ThreadedHTTPServer(("", PORT), DevProxyHandler)
    print(f"NexDrop threaded unified dev server running at http://0.0.0.0:{PORT}")
    print(f"Static directory: {DIRECTORY}")
    print(f"API proxy target: http://{BACKEND_HOST}:{BACKEND_PORT}/api/")
    sys.stdout.flush()
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
