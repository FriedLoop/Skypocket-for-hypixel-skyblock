import hashlib
import json
import tempfile
import unittest
import zipfile
from pathlib import Path

from generate import generate, match_file, read_json, save

DATE = "2027-01-01T00:00:00Z"
FIXTURE = Path(__file__).resolve().parents[2] / "versions/26.2-fabric/src/test/resources/update-fixture.json"


class GenerationTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        self.release = self.make_release("0.6.1")
        self.name = self.release["assets"][1]["name"]
        data = (self.root / self.name).read_bytes()
        self.digest = "sha256:" + hashlib.sha256(data).hexdigest()
        self.sha1 = hashlib.sha1(data).hexdigest()
        self.file = dict(id=123, modId=1879567, fileName=self.name, gameVersions=["26.3", "Fabric"],
                         fileStatus=4, isAvailable=True, releaseType=1, hashes=[dict(algo=1, value=self.sha1)])

    def make_release(self, version):
        assets = []
        for mc in ("26.2", "26.3"):
            name = f"skypocket-{mc}-fabric-{version}.jar"
            mod = dict(id="skypocket", version=version, depends=dict(minecraft=mc, java=">=25", fabricloader=">=0.19.3"))
            with zipfile.ZipFile(self.root / name, "w") as jar:
                jar.writestr("fabric.mod.json", json.dumps(mod))
            assets.append(dict(name=name, state="uploaded"))
        return dict(tag_name="v" + version, draft=False, prerelease="-" in version, published_at=DATE, assets=assets)

    def manifest(self, **kwargs):
        return generate([self.release], self.root, 7, DATE, **kwargs)

    def test_shared_java_contract(self):
        self.assertEqual(json.loads(FIXTURE.read_bytes()), self.manifest(simulated=[self.file]))

    def test_duplicate_metadata_does_not_replace_prior_output(self):
        with self.assertRaisesRegex(ValueError, "Duplicate JSON field"):
            read_json(r'{"jar":{"fileId":1,"file\u0049d":2}}')
        output = self.root / "updates.json"
        original = b'{"revision":9,"revision":1}'
        output.write_bytes(original)
        with self.assertRaisesRegex(ValueError, "Duplicate JSON field"):
            save(output, self.manifest())
        self.assertEqual(original, output.read_bytes())

    def test_timestamp_range_matches_client(self):
        invalid = "1969-12-31T23:59:59Z"
        with self.assertRaises(ValueError):
            generate([], self.root, 7, invalid)
        with self.assertRaises(ValueError):
            self.manifest(manual={self.name: dict(digest=self.digest, fileId=99, verifiedAt=invalid)})
        with self.assertRaises(ValueError):
            generate([self.release | dict(published_at=invalid)], self.root, 7, DATE)
        self.release["published_at"] = "1970-01-01T00:00:00Z"
        self.assertEqual(1, len(self.manifest()["releases"]))

    def test_unconfirmed_or_ambiguous_files(self):
        for change in (dict(modId=2), dict(fileName="wrong"), dict(gameVersions=["26.2", "Fabric"]),
                       dict(gameVersions=["26.3", "Forge"]), dict(isAvailable=False), dict(fileStatus=5),
                       dict(releaseType=3), dict(id=0), dict(hashes=[]), dict(hashes=[dict(algo=1, value="other")])):
            with self.subTest(change=change):
                self.assertIsNone(match_file([self.file | change], self.name, "26.3", "stable", self.sha1))
        for other in [dict(id=124), dict(id=124, hashes=[])]:
            self.assertIsNone(match_file([self.file, self.file | other], self.name, "26.3", "stable", self.sha1))

    def test_prerelease_type(self):
        for name, code in (("alpha", 3), ("beta", 2)):
            file = self.file | dict(releaseType=code, fileStatus=10)
            self.assertEqual(123, match_file([file], self.name, "26.3", name, self.sha1))

    def test_numeric_order_and_filtering(self):
        releases = [self.make_release("0.6.1-beta.2"), self.release, self.make_release("0.6.1-beta.10"),
                    dict(draft=False, tag_name="dev"), dict(self.release, draft=True)]
        self.release["assets"].extend([dict(name="other.jar", state="uploaded"), dict(name=self.name, state="new")])
        result = generate(releases, self.root, 2, DATE)
        self.assertEqual(["0.6.1", "0.6.1-beta.10", "0.6.1-beta.2"], [r["version"] for r in result["releases"]])

    def test_manual_confirmation_bound_to_content(self):
        row = dict(digest=self.digest, verifiedAt=DATE, fileId=99)
        builds = self.manifest(manual={self.name: row})["releases"][0]["minecraft"]
        self.assertEqual("manual", builds["26.3"]["curseforge"]["source"])
        self.assertIsNone(builds["26.2"]["curseforge"])
        with self.assertRaises(ValueError):
            self.manifest(manual={self.name: row | dict(digest="changed")})

    def test_duplicate_or_inconsistent_releases(self):
        with self.assertRaises(ValueError):
            generate([self.release] * 2, self.root, 7, DATE)
        with self.assertRaises(ValueError):
            generate([self.release | dict(prerelease=True)], self.root, 7, DATE)
        self.release["assets"].append(self.release["assets"][0])
        with self.assertRaises(ValueError):
            self.manifest()

    def test_attachment_integrity(self):
        asset = self.release["assets"][1]
        asset["digest"] = "sha256:BAD"
        with self.assertRaises(ValueError):
            self.manifest()
        del asset["digest"]
        (self.root / self.name).write_bytes((self.root / self.release["assets"][0]["name"]).read_bytes())
        with self.assertRaises(ValueError):
            self.manifest()

    def test_protect_previous_output(self):
        output = self.root / "updates.json"
        manifest = self.manifest()
        save(output, manifest)
        empty = dict(manifest, revision=8, releases=[])
        for bad in [manifest, empty, dict(manifest, revision=8, extra="x" * 262144)]:
            with self.assertRaises(ValueError):
                save(output, bad)
            self.assertEqual(manifest, json.loads(output.read_bytes()))
        save(output, empty, allow_empty=True)
        self.assertEqual(empty, json.loads(output.read_bytes()))
