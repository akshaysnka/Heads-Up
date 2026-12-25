"""Fake UB Learns and Top Hat for testing the debug build. No real data.

Run: python3 server.py, then: adb reverse tcp:8787 tcp:8787
Change what it serves: curl -s localhost:8787/_set -d '{"fail": {"/d2l/api": 500}}'
"""
import json, threading, time
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

lock = threading.Lock()
log = []


def iso(ms):
    return datetime.fromtimestamp(ms / 1000, timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.000Z")


def ics(ms):
    return datetime.fromtimestamp(ms / 1000, timezone.utc).strftime("%Y%m%dT%H%M%SZ")


def fresh():
    return {
        "signed_in": True, "fail": {}, "delay": 0,
        "courses": {"101": "CSE 250LR A: Data Structures (12345 Spring 27) - Combined", "102": "STA 301LEC: Probability (Spring 27)"},
        "folders": {}, "quizzes": {}, "news": {}, "calendar": [], "tophat": {"900": {"name": "0 STA 301 HW", "folders": {}, "answered": []}},
        "forums": {}, "subs": {}, "sub403": False, "raw": {},
    }


state = fresh()


class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *a):
        pass

    def send(self, body, code=200, kind="application/json", head=()):
        data = body.encode() if isinstance(body, str) else json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Type", kind)
        self.send_header("Content-Length", str(len(data)))
        for k, v in head:
            self.send_header(k, v)
        self.end_headers()
        self.wfile.write(data)

    def do_POST(self):
        global state
        body = self.rfile.read(int(self.headers.get("Content-Length", 0))).decode()
        path = urlparse(self.path).path
        if path == "/_set":
            with lock:
                state.update(json.loads(body or "{}"))
            return self.send({"ok": True})
        if path == "/_reset":
            with lock:
                state = fresh()
                log.clear()
            return self.send({"ok": True})
        if path == "/login":
            to = parse_qs(body).get("to", ["/d2l/home"])[0]
            return self.send("", 302, head=[("Location", to), ("Set-Cookie", "session=web; Path=/")])
        self.send({}, 404)

    def do_GET(self):
        u = urlparse(self.path)
        p, q = u.path, parse_qs(u.query)
        if p == "/_log":
            return self.send(list(log))
        with lock:
            s = json.loads(json.dumps(state))
            log.append({"path": self.path, "cookie": self.headers.get("Cookie"), "agent": self.headers.get("User-Agent")})
        time.sleep(s["delay"])
        for prefix, code in s["fail"].items():
            if p.startswith(prefix):
                return self.send("problem", code, "text/plain")
        for prefix, text in s["raw"].items():
            if p.startswith(prefix):
                return self.send(text)
        has = "session=" in (self.headers.get("Cookie") or "") and s["signed_in"]
        login = lambda to: self.send(f"<html><meta name=viewport content='width=device-width'><h1>Test sign in</h1><form method=post action=/login>"
                                     f"<input type=hidden name=to value='{to}'><input name=user placeholder=UBITName><button id=go>Sign in</button></form>", kind="text/html")
        if p in ("/d2l/home", "/e"):
            return self.send("<h1>Home</h1>", kind="text/html") if has else login(p)
        if p.startswith("/d2l/le/calendar/"):
            return self.send("<h1>Calendar</h1><button onclick=\"document.getElementById('x').innerHTML='<input value=http://localhost:8787/feed.ics?token=t>'\">Subscribe</button><div id=x></div>", kind="text/html")
        if p == "/feed.ics":
            out = ["BEGIN:VCALENDAR", "VERSION:2.0"]
            for e in s["calendar"]:
                out += ["BEGIN:VEVENT", f"UID:{e['id']}", f"SUMMARY:{e['title']}", f"LOCATION:{e.get('course', '').replace(',', chr(92) + ',')}", f"DTSTART:{ics(e['at'])}", "END:VEVENT"]
            return self.send("\r\n".join(out + ["END:VCALENDAR", ""]), kind="text/calendar")
        if p == "/d2l/api/versions/":
            return self.send([{"ProductCode": "lp", "LatestVersion": "1.65"}, {"ProductCode": "le", "LatestVersion": "1.101"}])
        if not has:
            return self.send("", 302, head=[("Location", "/d2l/login")])
        if p.endswith("/users/whoami"):
            return self.send({"Identifier": "1"})
        if p.endswith("/myenrollments/"):
            return self.send({"PagingInfo": {"Bookmark": None, "HasMoreItems": False}, "Items": [
                {"OrgUnit": {"Id": int(i), "Name": n}, "Access": {"IsActive": True, "CanAccess": True, "EndDate": None}} for i, n in s["courses"].items()]})
        parts = p.strip("/").split("/")
        if p.startswith("/d2l/api/le/") and len(parts) > 5:
            course, tool = parts[4], parts[5]
            if p.endswith("/mysubmissions/"):
                if s["sub403"]:
                    return self.send({}, 403)
                done = parts[7] in s["subs"]
                return self.send([{"Status": 1 if done else 0, "Submissions": [{"Id": 1}] if done else [], "CompletionDate": None}])
            if tool == "dropbox":
                return self.send([{"Id": f["id"], "Name": f["name"], "IsHidden": False, "DueDate": iso(f["due"]) if f.get("due") else None, "Availability": None} for f in s["folders"].get(course, [])])
            if tool == "quizzes":
                return self.send({"Next": None, "Objects": [{"QuizId": f["id"], "Name": f["name"], "IsActive": True, "DueDate": iso(f["due"]) if f.get("due") else None, "EndDate": None} for f in s["quizzes"].get(course, [])]})
            if tool == "news":
                return self.send([{"Id": f["id"], "Title": f["title"], "Body": {"Text": f.get("body", "")}, "StartDate": iso(f["at"]), "IsHidden": False, "IsPublished": True,
                                   "LastModifiedDate": iso(f["edited"]) if f.get("edited") else None} for f in s["news"].get(course, [])])
            if tool == "discussions":
                forums = s["forums"].get(course, {})
                if p.endswith("/forums/"):
                    return self.send([{"ForumId": int(i), "Name": "Forum", "IsHidden": False} for i in forums])
                return self.send([{"TopicId": t["id"], "ForumId": int(parts[7]), "Name": t["name"], "IsHidden": False, "DueDate": iso(t["due"]) if t.get("due") else None} for t in forums.get(parts[7], [])])
        if p == "/enrollments/":
            return self.send([{"course_id": int(i), "course_name": c["name"], "public_code": "000000", "is_archived": False, "is_disabled": False} for i, c in s["tophat"].items()])
        if p == "/api/v1/tree_data/":
            c = s["tophat"].get(q["course_id"][0], {"folders": {}})
            tree = {"id": "", "item_type": "folder", "children": [{"id": k, "item_type": "module_item_folder", "title": f["title"], "children": [
                {"id": str(x), "item_type": "module_item", "module_id": "question", "title": "Q"} for x in f["questions"]]} for k, f in c["folders"].items()]}
            return self.send({"objects": [{"data": json.dumps(tree)}]})
        if p.startswith("/api/v2/answered_items/"):
            return self.send({"question": s["tophat"][parts[3]]["answered"]})
        self.send({}, 404)


if __name__ == "__main__":
    ThreadingHTTPServer(("127.0.0.1", 8787), H).serve_forever()
