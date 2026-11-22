"""Tests for trigger_server.py: starts it on a free port in a thread and talks to it over HTTP."""
import json, os, threading, time, unittest, urllib.error, urllib.request

os.environ["BANDAID_SECRET"] = "s3cret"
import trigger_server


def call(base, path, body=None, secret="s3cret", idem=None):
    headers = {"Content-Type": "application/json"}
    if secret:
        headers["Authorization"] = "Bearer " + secret
    if idem:
        headers["Idempotency-Key"] = idem
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(base + path, data=data, headers=headers)
    try:
        with urllib.request.urlopen(req) as r:
            return r.status, json.loads(r.read())
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read() or b"{}")


class ServerTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.httpd = trigger_server.make_server(0)
        cls.base = "http://127.0.0.1:%d" % cls.httpd.server_address[1]
        threading.Thread(target=cls.httpd.serve_forever, daemon=True).start()

    @classmethod
    def tearDownClass(cls):
        cls.httpd.shutdown()

    def setUp(self):
        trigger_server.LAST.clear()
        trigger_server.SEEN.clear()

    def test_list(self):
        code, body = call(self.base, "/actions")
        self.assertEqual(code, 200)
        self.assertEqual(body["protocol"], "bandaid-trigger/1")
        self.assertEqual([a["id"] for a in body["actions"]], ["ping", "lights-on"])
        self.assertEqual([a["risky"] for a in body["actions"]], [False, False])

    def test_wrong_secret(self):
        self.assertEqual(call(self.base, "/actions", secret="nope")[0], 401)
        self.assertEqual(call(self.base, "/trigger", {"id": "ping"}, secret=None)[0], 401)

    def test_trigger_ping(self):
        code, body = call(self.base, "/trigger", {"id": "ping"})
        self.assertEqual((code, body["ok"], body["text"]), (200, True, "Pong"))

    def test_unknown_action(self):
        code, body = call(self.base, "/trigger", {"id": "nope"})
        self.assertEqual(code, 404)
        self.assertFalse(body["ok"])

    def test_too_soon(self):
        self.assertEqual(call(self.base, "/trigger", {"id": "ping"})[0], 200)
        self.assertEqual(call(self.base, "/trigger", {"id": "ping"})[0], 429)
        self.assertEqual(call(self.base, "/trigger", {"id": "lights-on"})[0], 200)

    def test_idempotent_replay(self):
        first = call(self.base, "/trigger", {"id": "ping"}, idem="k1")
        again = call(self.base, "/trigger", {"id": "ping"}, idem="k1")
        self.assertEqual(first, again)
        self.assertEqual(again[0], 200)

    def test_rate_limit_clears(self):
        call(self.base, "/trigger", {"id": "ping"})
        time.sleep(trigger_server.MIN_GAP + 0.1)
        self.assertEqual(call(self.base, "/trigger", {"id": "ping"})[0], 200)


if __name__ == "__main__":
    unittest.main()
