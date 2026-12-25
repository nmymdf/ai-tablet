"""Stands in for YouTube's link between a phone and the TV: one advertisement that may be skipped after three seconds."""
import json, queue, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse
def log(*a): print(*a, flush=True)
def chunk(ev): d = json.dumps(ev, ensure_ascii=False, indent=1) + "\n"; return (str(len(d)) + "\n" + d).encode()
ad = lambda on: {"adState": "1", "currentTime": "3", "isSkipEnabled": on}
class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def out(self, b, code=200): self.send_response(code); self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)
    def do_POST(self):
        u = urlparse(self.path); q = parse_qs(u.query); f = parse_qs(self.rfile.read(int(self.headers.get("Content-Length", 0))).decode())
        if u.path.endswith("get_screen"):
            log("PAIR", f["pairing_code"]); ok = f["pairing_code"] == ["123456789012"]
            return self.out(json.dumps({"screen": {"name": "TV", "screenId": "scr", "loungeToken": "tok"}}).encode() if ok else b"{}", 200 if ok else 404)
        if u.path.endswith("token_batch"): log("TOKEN", f); return self.out(json.dumps({"screens": [{"screenId": "scr", "loungeToken": "tok"}]}).encode())
        if u.path.endswith("availability"): return self.out(json.dumps({"screens": [{"status": "online"}]}).encode())
        if "SID" not in q:
            log("CONNECT", f["name"], f["device"], f["loungeIdToken"]); return self.out(chunk([[0, ["c", "sid1", "", 8]], [1, ["S", "gs1"]]]))
        log("COMMAND", f["req0__sc"], "ofs", f["ofs"], {k: v for k, v in f.items() if k.startswith("req0_") and k != "req0__sc"}, "RID", q["RID"], "SID", q["SID"], q["gsessionid"]); self.out(b"ok")
    def do_GET(self):
        log("LISTEN", self.path[:60]); self.send_response(200); self.end_headers(); w = lambda e: (self.wfile.write(chunk(e)), self.wfile.flush())
        w([[2, ["noop"]]]); time.sleep(1); w([[3, ["onVolumeChanged", {"volume": "40", "muted": "false"}]], [4, ["nowPlaying", {"videoId": "dQw4w9WgXcQ", "currentTime": "60", "duration": "213", "state": "1"}]], [5, ["adPlaying", dict(ad("false"), isSkippable="true")]]]); time.sleep(3); log("SKIPPABLE NOW"); w([[6, ["onAdStateChange", ad("true")]]]); time.sleep(1); w([[7, ["onAdStateChange", dict(ad("false"), adState="0")]]])
        time.sleep(20); w([[8, ["loungeScreenDisconnected", {"reason": "x"}]]])
ThreadingHTTPServer(("0.0.0.0", 8770), H).serve_forever()
