"""Local ClickGUI test fixture. No remote hosts, game files or API credentials."""
import argparse
import json
import threading
import time
from datetime import datetime, timedelta, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

SCENARIOS = ("Current", "Available", "Waiting", "GitHub fallback", "Channels",
             "Incompatible", "Invalid JSON", "Timeout", "Rate limit", "Slow success", "Available + waiting",
             "Installed + available", "Duplicate file ID field", "Extreme publication date",
             "Rate limit without length", "Rate limit with slow body")


def manifest(mode, revision, now):
    def stamp(value):
        return value.strftime("%Y-%m-%dT%H:%M:%SZ")

    def release(version, channel="stable", offset=0):
        cf = None if mode in (3, 4) else dict(fileId=100 + offset, source="api", verifiedAt=stamp(now))
        builds = {}
        for i, mc in enumerate(("26.2", "26.3")):
            file = dict(cf, fileId=cf["fileId"] + i) if cf else None
            builds[mc] = dict(loader="0.19.3" if not i else "0.20.0", java=99 if mode == 6 else 25, curseforge=file)
        published = now - timedelta(hours=13 if mode == 4 else 1)
        return dict(version=version, channel=channel, githubTag="v" + version,
                    publishedAt=stamp(published), minecraft=builds)

    releases = [release("0.6.0" if mode == 1 else "0.6.1")]
    if mode == 12:
        releases.append(release("0.6.0", "stable", 30))
    if mode == 11:
        pending = release("0.6.2")
        for build in pending["minecraft"].values():
            build["curseforge"] = None
        releases.append(pending)
    if mode == 5:
        releases.extend([release("0.6.2-beta.1", "beta", 10), release("0.7.0-alpha.1", "alpha", 20)])
    if mode == 14:
        releases[0]["publishedAt"] = "-1000000000-01-01T00:00:00Z"
    data = json.dumps(dict(schemaVersion=1, revision=revision, generatedAt=stamp(now), releases=releases))
    if mode == 13:
        data = data.replace('"fileId": ', '"fileId": 999, "fileId": ')
    return data.encode()


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path != "/updates.json":
            self.send_error(404)
            return
        mode, revision, data = self.server.scenario
        if mode in (9, 15, 16):
            self.send_response(429)
            self.send_header("Retry-After", "20")
            if mode == 9:
                self.send_header("Content-Length", "0")
            elif mode == 16:
                self.send_header("Content-Length", "4")
            # Mode 15 deliberately reproduces the original close-delimited HTTP/1.0 response.
            self.end_headers()
            if mode == 16:
                time.sleep(4)
                try:
                    self.wfile.write(b"slow")
                except ConnectionError:
                    pass  # The client should already have used the headers and disconnected.
            return
        if mode in (8, 10):
            time.sleep(4 if mode == 8 else 1.5)
        tag = f'"{revision}"'
        if self.headers.get("If-None-Match") == tag:
            self.send_response(304)
            self.end_headers()
            return
        try:
            self.send_response(200)
            self.send_header("ETag", tag)
            self.send_header("Content-Type", "application/json")
            self.end_headers()
            self.wfile.write(b"{broken" if mode == 7 else data)
        except ConnectionError:
            pass  # Timeout test deliberately disconnects.


def select(server, mode):
    revision = time.time_ns()
    server.scenario = mode, revision, manifest(mode, revision, datetime.now(timezone.utc))
    print(f"Active: {mode} {SCENARIOS[mode - 1]}", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=18795)
    args = parser.parse_args()
    with ThreadingHTTPServer(("127.0.0.1", args.port), Handler) as server:
        print(f"JVM: -Dskypocket.updateTestPort={args.port}")
        print(" | ".join(f"{i} {label}" for i, label in enumerate(SCENARIOS, 1)))
        select(server, 2)
        threading.Thread(target=server.serve_forever, daemon=True).start()
        try:
            while True:
                line = input(f"Scenario (1-{len(SCENARIOS)}, q to quit): ").strip()
                if line == "q":
                    break
                if line.isdecimal() and 1 <= int(line) <= len(SCENARIOS):
                    select(server, int(line))
        except (EOFError, KeyboardInterrupt):
            pass
        finally:
            server.shutdown()
