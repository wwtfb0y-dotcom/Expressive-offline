"""Fail closed on an unexpected binary manifest or signer. Requires Build Tools on PATH."""
import re
import subprocess
import sys
from pathlib import Path


def run(*args):
    return subprocess.check_output(args, text=True)


def check_manifest(badging, permissions, tree):
    app_id = "com.expressive.offline.keyboard"
    if not re.search(r"^package: name='" + re.escape(app_id) + "'", badging, re.M):
        raise ValueError("Unexpected applicationId")
    if "application-label:'Expressive Offline'" not in badging or "application-debuggable" in badging:
        raise ValueError("Unexpected label or debuggable build")
    names = re.findall(r"^uses-permission[^:]*: name='([^']+)'", permissions, re.M)
    count = len(re.findall(r"^\s*E: uses-permission", tree, re.M))
    expected = {"android.permission.VIBRATE", app_id + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}
    if count != len(names) or set(names) != expected or count != len(expected):
        raise ValueError(f"Unexpected APK permissions: {names}, XML count {count}")
    for flag in ("allowBackup", "usesCleartextTraffic"):
        if not re.search(r"android:" + flag + r"\([^)]*\)=\(type 0x12\)0x0\b", tree):
            raise ValueError(f"Unsafe manifest flag: {flag}")
    print(app_id, sorted(names))


def verify(apk, expected):
    check_manifest(run("aapt", "dump", "badging", apk), run("aapt", "dump", "permissions", apk),
                   run("aapt", "dump", "xmltree", apk, "AndroidManifest.xml"))
    subprocess.run(["zipalign", "-c", "-P", "16", "4", apk], check=True)
    report = run("apksigner", "verify", "--verbose", "--print-certs", apk)
    digests = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]{64})$", report, re.M)
    if len(digests) != 1 or not re.search(r"Verified using v[23] scheme .*: true", report):
        raise ValueError("Expected a single signer and APK v2/v3 signature")
    if digests[0].lower() != expected.replace(":", "").lower():
        raise ValueError("Signer certificate mismatch")
    print("Signer SHA-256", digests[0])


if __name__ == "__main__":
    verify(Path(sys.argv[1]), sys.argv[2])
