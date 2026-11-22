#!/usr/bin/env python3
"""Example GB Band-Aid trigger server (protocol `bandaid-trigger/1`). Python 3, standard library only.

  BANDAID_SECRET=change-me PORT=8080 python3 trigger_server.py

In the phone app, add a server with URL http://<this machine's LAN address>:8080 and the same secret.
"""
import hmac, json, os, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PROTOCOL = "bandaid-trigger/1"
MIN_GAP = 2.0  # seconds: the same action twice inside this gap gets 429
ACTIONS = [
    {"id": "ping", "label": "Ping", "risky": False},
    {"id": "lights-on", "label": "Lights on", "risky": False},
]
LAST = {}  # action id -> time of its last run
SEEN = {}  # Idempotency-Key -> (status, reply) already given; LAST and SEEN grow without bound (example only)


def run(action_id):
    """Do the work and return the text to show on the band."""
    if action_id == "ping":
        return "Pong"
    print("Lights on", flush=True)  # replace with a real call (a smart plug, a script, ...)
    return "Lights are on"


class Handler(BaseHTTPRequestHandler):
    def reply(self, code, body):
        data = json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def allowed(self):
        given = self.headers.get("Authorization", "").encode()
        if hmac.compare_digest(given, ("Bearer " + os.environ["BANDAID_SECRET"]).encode()):
            return True
        self.reply(401, {"ok": False, "text": "Wrong secret"})
        return False

    def do_GET(self):
        if self.path.rstrip("/") == "/actions" and self.allowed():
            self.reply(200, {"protocol": PROTOCOL, "name": "Example server", "actions": ACTIONS})
        elif self.path.rstrip("/") != "/actions":
            self.reply(404, {"ok": False, "text": "Not found"})

    def do_POST(self):
        if self.path.rstrip("/") != "/trigger":
            return self.reply(404, {"ok": False, "text": "Not found"})
        if not self.allowed():
            return
        try:
            asked = json.loads(self.rfile.read(int(self.headers.get("Content-Length", 0))))["id"]
        except (ValueError, KeyError, TypeError):
            return self.reply(400, {"ok": False, "text": "Bad request"})
        key = self.headers.get("Idempotency-Key")
        if key in SEEN:
            return self.reply(*SEEN[key])
        if asked not in [a["id"] for a in ACTIONS]:
            return self.reply(404, {"ok": False, "title": "Gone", "text": "No such action"})
        now = time.monotonic()
        if now - LAST.get(asked, -MIN_GAP) < MIN_GAP:
            return self.reply(429, {"ok": False, "title": "Too soon", "text": "Wait a moment"})
        LAST[asked] = now
        answer = (200, {"ok": True, "title": asked, "text": run(asked)})
        if key:
            SEEN[key] = answer
        self.reply(*answer)


def make_server(port):
    return ThreadingHTTPServer(("0.0.0.0", port), Handler)


if __name__ == "__main__":
    if not os.environ.get("BANDAID_SECRET"):
        raise SystemExit("Set BANDAID_SECRET first.")
    make_server(int(os.environ.get("PORT", "8080"))).serve_forever()
