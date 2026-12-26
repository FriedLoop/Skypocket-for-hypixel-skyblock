import http.client
import json
import threading
import unittest
from datetime import datetime, timezone

import preview


class PreviewTest(unittest.TestCase):
    def test_invalid_metadata_scenarios_are_distinct_from_broken_json(self):
        now = datetime.now(timezone.utc)
        duplicate = preview.manifest(13, 42, now)
        self.assertEqual(2, duplicate.count(b'"fileId": 999, "fileId": '))
        self.assertEqual(42, json.loads(duplicate)["revision"])
        extreme = json.loads(preview.manifest(14, 43, now))
        self.assertEqual("-1000000000-01-01T00:00:00Z", extreme["releases"][0]["publishedAt"])

    def test_installed_and_available(self):
        releases = json.loads(preview.manifest(12, 1, datetime.now(timezone.utc)))["releases"]
        self.assertEqual(["v0.6.1", "v0.6.0"], [r["githubTag"] for r in releases])
        for mc in ("26.2", "26.3"):
            ids = {r["minecraft"][mc]["curseforge"]["fileId"] for r in releases}
            self.assertEqual(2, len(ids))

    def test_available_and_waiting(self):
        releases = json.loads(preview.manifest(11, 1, datetime.now(timezone.utc)))["releases"]
        self.assertEqual(["0.6.1", "0.6.2"], [r["version"] for r in releases])
        for mc in ("26.2", "26.3"):
            self.assertIsNotNone(releases[0]["minecraft"][mc]["curseforge"])
            self.assertIsNone(releases[1]["minecraft"][mc]["curseforge"])

    def test_local_scenarios(self):
        with preview.ThreadingHTTPServer(("127.0.0.1", 0), preview.Handler) as server:
            threading.Thread(target=server.serve_forever, daemon=True).start()
            try:
                def get(tag=None, *, headers_only=False):
                    conn = http.client.HTTPConnection(*server.server_address, timeout=5)
                    try:
                        conn.request("GET", "/updates.json", headers={"If-None-Match": tag} if tag else {})
                        with conn.getresponse() as response:
                            return response.status, response.headers, None if headers_only else response.read()
                    finally:
                        conn.close()

                for mode in range(1, 8):
                    preview.select(server, mode)
                    status, headers, body = get()
                    self.assertEqual(status, 200)
                    if mode == 7:
                        with self.assertRaises(ValueError):
                            json.loads(body)
                        continue
                    self.assertEqual(get(headers["ETag"])[0], 304)
                    releases = json.loads(body)["releases"]
                    self.assertEqual(len(releases), 3 if mode == 5 else 1)
                    for release in releases:
                        self.assertEqual(set(release["minecraft"]), {"26.2", "26.3"})
                        for build in release["minecraft"].values():
                            self.assertEqual(build["curseforge"] is None, mode in (3, 4))
                            self.assertEqual(build["java"], 99 if mode == 6 else 25)
                for mode, length in [(9, "0"), (15, None)]:
                    preview.select(server, mode)
                    status, headers, body = get('"previous"')
                    self.assertEqual(status, 429)
                    self.assertEqual(headers["Retry-After"], "20")
                    self.assertEqual(headers.get("Content-Length"), length)
                    self.assertEqual(body, b"")
                preview.select(server, 16)
                status, headers, _ = get(headers_only=True)
                self.assertEqual(status, 429)
                self.assertEqual(headers["Retry-After"], "20")
                self.assertEqual(headers["Content-Length"], "4")
            finally:
                server.shutdown()

    def test_waiting_and_fallback_are_on_opposite_sides_of_deadline(self):
        now = datetime.now(timezone.utc)
        for mode in (3, 4):
            release = json.loads(preview.manifest(mode, 1, now))["releases"][0]
            published = datetime.fromisoformat(release["publishedAt"].replace("Z", "+00:00"))
            self.assertEqual((now - published).total_seconds() >= 43200, mode == 4)
