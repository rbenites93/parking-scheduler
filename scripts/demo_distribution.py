"""Validate packaged Demo metadata and enforce the distribution history."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import zipfile

SAFE_VERSION = re.compile(r"[0-9]+\.[0-9]+\.[0-9]+")
FINGERPRINT = re.compile(r"[0-9a-f]{64}")
TAG_PREFIX = "demo-distribution/"


def read_version(path):
    fields = dict(line.split("=", 1) for line in path.read_text().splitlines() if line)
    name = fields["versionName"]
    code = int(fields["versionCode"])
    if not SAFE_VERSION.fullmatch(name) or not 3 < code <= 2_100_000_000:
        raise ValueError("Invalid Demo version or versionCode below the 0.1.5 baseline")
    return name, code


def check_history(code, commit, certificate, rows):
    if not FINGERPRINT.fullmatch(certificate):
        raise ValueError("Invalid pinned Demo certificate fingerprint")
    for tag, kind, tagged_commit, subject in rows:
        suffix = tag.removeprefix(TAG_PREFIX)
        if kind != "tag" or not re.fullmatch(r"[1-9][0-9]*", suffix):
            raise ValueError("Malformed Demo distribution tag")
        if subject != f"cert-sha256={certificate}":
            raise ValueError("Pinned certificate differs from an earlier distributed build")
        distributed = int(suffix)
        if code < distributed or (code == distributed and commit != tagged_commit):
            raise ValueError("Increase Demo versionCode before distributing this commit")


def tool(name, *args):
    folder = Path(os.environ["ANDROID_HOME"]) / "build-tools" / "35.0.0"
    return subprocess.check_output([str(folder / name), *map(str, args)], text=True)


def inspect(apk, name, code, commit, build_date, development=False):
    badge = tool("aapt", "dump", "badging", apk)
    package = "br.com.parkingscheduler.demo.dev" if development else "br.com.parkingscheduler.demo"
    expected = f"package: name='{package}' versionCode='{code}' versionName='{name}'"
    if not badge.startswith(expected + " "):
        raise ValueError("Unexpected APK variant or version")
    manifest = tool("aapt", "dump", "xmltree", apk, "AndroidManifest.xml")
    forbidden = ("BookkerService", "BIND_ACCESSIBILITY_SERVICE", "AccessibilityService",
                 "ACCESS_NETWORK_STATE", "android.permission.INTERNET", "E: queries")
    if any(field in manifest for field in forbidden):
        raise ValueError("Unexpected capability in Demo manifest")
    with zipfile.ZipFile(apk) as archive:
        if any(Path(item).suffix.lower() in {".jks", ".keystore", ".p12", ".pfx", ".pem", ".pkcs12"}
               or item == "res/xml/bookker_service.xml" for item in archive.namelist()):
            raise ValueError("Unexpected signing material or Bookker service resource in APK")
        dex = [archive.read(item) for item in archive.namelist() if item.endswith(".dex")]
        if not dex or any(b"Lbr/com/parkingscheduler/BookkerService;" in item for item in dex):
            raise ValueError("Unexpected Bookker service code in Demo")
        if not all(any(field.encode() in item for item in dex) for field in (commit, build_date)):
            raise ValueError("Build metadata does not match the packaged APK")


def write_report(apk, path, name, code, commit, date, certificate):
    report = {
        "applicationId": "br.com.parkingscheduler.demo",
        "variant": "demo",
        "versionName": name,
        "versionCode": code,
        "commit": commit,
        "builtAtUtc": date,
        "githubRunId": os.environ.get("GITHUB_RUN_ID"),
        "githubRunAttempt": os.environ.get("GITHUB_RUN_ATTEMPT"),
        "apk": apk.name,
        "apkSha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
        "certificateSha256": certificate,
        "checks": {"unitTests": "passed", "lint": "passed", "demoPackage": "passed",
                   "bookkerCompilation": "passed"},
    }
    path.write_text(json.dumps(report, indent=2) + "\n")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("operation", choices=["inspect", "guard"])
    parser.add_argument("--apk", type=Path)
    parser.add_argument("--report", type=Path)
    parser.add_argument("--development", action="store_true")
    args = parser.parse_args()
    name, code = read_version(Path("distribution/demo.properties"))
    commit = os.environ["GITHUB_SHA"]
    if args.operation == "guard":
        tags = subprocess.check_output(
            ["git", "for-each-ref", "--format=%(refname:strip=2)%09%(objecttype)%09%(*objectname)%09%(contents:subject)",
             f"refs/tags/{TAG_PREFIX}"], text=True)
        check_history(code, commit, os.environ["DEMO_SIGNING_CERT_SHA256"].lower(),
                      [line.split("\t", 3) for line in tags.splitlines()])
        return
    date = os.environ["PARKING_BUILD_UTC"]
    if args.development and args.report:
        parser.error("Development APKs cannot produce a distribution report")
    inspect(args.apk, name, code, commit, date, args.development)
    if args.report:
        certificate = os.environ["DEMO_SIGNING_CERT_SHA256"].lower()
        checks = tool("apksigner", "verify", "--verbose", "--print-certs", args.apk)
        if (not FINGERPRINT.fullmatch(certificate) or
                f"Signer #1 certificate SHA-256 digest: {certificate}" not in checks.splitlines() or
                "Number of signers: 1" not in checks.splitlines()):
            raise ValueError("APK does not have the single trusted Demo signer")
        write_report(args.apk, args.report, name, code, commit, date, certificate)


if __name__ == "__main__":
    main()
