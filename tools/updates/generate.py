"""Build updates.json from local release exports and matching JARs. No network."""
import argparse
import hashlib
import io
import json
import re
import tempfile
import zipfile
from datetime import datetime, timezone
from pathlib import Path

NUM = r"(?:0|[1-9][0-9]{0,8})"
CORE = rf"{NUM}\.{NUM}\.{NUM}"
TAG = re.compile(rf"v?({CORE}(?:-(alpha|beta)\.({NUM}))?)")
MC = r"[0-9]+\.[0-9]+(?:\.[0-9]+)?"
TYPES = {"stable": 1, "beta": 2, "alpha": 3}


def read_json(data):
    def unique_object(pairs):
        result = {}
        for key, value in pairs:
            if key in result:
                raise ValueError(f"Duplicate JSON field: {key}")
            result[key] = value
        return result

    return json.loads(data, object_pairs_hook=unique_object)


def utc(value):
    if not re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(?:\.[0-9]{1,6})?Z", value):
        raise ValueError("Expected UTC timestamp")
    parsed = datetime.fromisoformat(value[:-1] + "+00:00")
    if parsed.year < 1970:
        raise ValueError("Timestamp before Unix epoch")
    return parsed


def inspect_jar(path, version, mc, digest):
    data = path.read_bytes()
    actual = "sha256:" + hashlib.sha256(data).hexdigest()
    if digest and actual != digest:
        raise ValueError(f"Digest mismatch: {path}")
    with zipfile.ZipFile(io.BytesIO(data)) as jar:
        if jar.namelist().count("fabric.mod.json") != 1 or jar.getinfo("fabric.mod.json").file_size > 262144:
            raise ValueError(f"Invalid Fabric metadata: {path}")
        mod = read_json(jar.read("fabric.mod.json"))
    deps = mod["depends"]
    if (mod["id"] != "skypocket" or mod["version"] != version or deps["minecraft"] != mc
            or not re.fullmatch(rf">={CORE}", deps["fabricloader"])
            or not re.fullmatch(r">=[1-9][0-9]{0,8}", deps["java"])):
        raise ValueError(f"Unexpected metadata: {path}")
    return {"loader": deps["fabricloader"][2:], "java": int(deps["java"][2:])}, actual, hashlib.sha1(data).hexdigest()


def match_file(files, name, mc, channel, sha1):
    """Exercise proposed matching rules with synthetic fixtures only."""
    matches = []
    for f in files:
        if (f.get("modId") != 1879567 or f.get("fileName") != name
                or not {mc, "Fabric"}.issubset(f.get("gameVersions", []))
                or f.get("isAvailable") is not True or f.get("fileStatus") not in (4, 10)
                or type(f.get("releaseType")) is not int or f["releaseType"] != TYPES[channel]
                or type(f.get("id")) is not int or not 0 < f["id"] < 2**63):
            continue
        hashes = [h["value"].lower() for h in f.get("hashes", []) if h["algo"] == 1]
        if hashes != [sha1]:
            return None
        matches.append(f["id"])
    return matches[0] if len(matches) == 1 else None


def generate(releases, jars, revision, generated_at, manual=None, *, simulated=None):
    if manual is not None and not isinstance(manual, dict):
        raise ValueError("Expected manual confirmations keyed by asset name")
    if not isinstance(releases, list) or type(revision) is not int or not 0 < revision < 2**63:
        raise ValueError("Expected releases array and positive revision")
    now = utc(generated_at)
    entries = {}
    file_ids = set()
    for release in releases:
        match = TAG.fullmatch(release["tag_name"])
        if release["draft"] is not False or not match:
            continue
        version, stage, number = match.groups()
        channel = stage or "stable"
        if release["prerelease"] is not bool(stage) or utc(release["published_at"]) > now:
            raise ValueError(f"Inconsistent release: {version}")
        builds = {}
        for asset in release["assets"]:
            name = asset["name"]
            found = re.fullmatch(rf"skypocket-({MC})-fabric-{re.escape(version)}\.jar", name)
            if not found or asset["state"] != "uploaded":
                continue
            mc = found[1]
            if mc in builds:
                raise ValueError(f"Duplicate attachment: {name}")
            build, digest, sha1 = inspect_jar(jars / name, version, mc, asset.get("digest"))
            cf = None
            if simulated is not None:
                file_id = match_file(simulated, name, mc, channel, sha1)
                if file_id:
                    cf = dict(fileId=file_id, verifiedAt=generated_at, source="api")
            elif manual and name in manual:
                row = manual[name]
                if (row["digest"] != digest or utc(row["verifiedAt"]) > now
                        or type(row["fileId"]) is not int or not 0 < row["fileId"] < 2**63):
                    raise ValueError(f"Invalid manual confirmation: {name}")
                cf = dict(fileId=row["fileId"], verifiedAt=row["verifiedAt"], source="manual")
            if cf:
                if cf["fileId"] in file_ids:
                    raise ValueError("Reused file ID")
                file_ids.add(cf["fileId"])
            builds[mc] = dict(build, curseforge=cf)
        if builds:
            key = (*map(int, version.split("-")[0].split(".")), -TYPES[channel], int(number or 0))
            if key in entries:
                raise ValueError(f"Duplicate release: {version}")
            entries[key] = dict(version=version, channel=channel, githubTag=release["tag_name"],
                                publishedAt=release["published_at"], minecraft=builds)
    return dict(schemaVersion=1, revision=revision, generatedAt=generated_at,
                releases=[entries[k] for k in sorted(entries, reverse=True)])


def save(output, manifest, allow_empty=False):
    data = (json.dumps(manifest, indent=2, sort_keys=True) + "\n").encode()
    if len(data) > 262144 or (not manifest["releases"] and not allow_empty):
        raise ValueError("Oversize or unexpectedly empty manifest")
    if output.exists() and read_json(output.read_bytes())["revision"] >= manifest["revision"]:
        raise ValueError("Increase revision")
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=output.parent, delete=False) as tmp:
        path = Path(tmp.name)
    try:
        path.write_bytes(data)
        path.replace(output)
    finally:
        path.unlink(missing_ok=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for arg in ("releases", "jars", "output", "manual"):
        parser.add_argument("--" + arg, type=Path, required=arg != "manual")
    parser.add_argument("--revision", type=int, required=True)
    parser.add_argument("--allow-empty", action="store_true")
    args = parser.parse_args()
    timestamp = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    result = generate(read_json(args.releases.read_bytes()), args.jars, args.revision, timestamp,
                      read_json(args.manual.read_bytes()) if args.manual else None)
    save(args.output, result, args.allow_empty)
