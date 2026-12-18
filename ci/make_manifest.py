"""Writes update.json for an APK: make_manifest.py APK URL VERSION_CODE VERSION_NAME OUT"""
import hashlib, json, sys
from pathlib import Path

apk, url, code, name, out = sys.argv[1:]
data = Path(apk).read_bytes()
notes = json.loads((Path(__file__).parent.parent / "release-notes.json").read_text(encoding="utf-8"))
Path(out).write_text(json.dumps({
    "versionCode": int(code), "versionName": name, "url": url, "sizeBytes": len(data),
    "sha256": hashlib.sha256(data).hexdigest(), "notes": notes,
}, ensure_ascii=False, indent=2), encoding="utf-8")
