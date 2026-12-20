#!/usr/bin/env python3
"""Genera version.json a partir de CHANGELOG.md y copia el APK firmado a apk/RadioCarpio.apk.

Uso (desde la raíz del repo, tras compilar con assembleRelease):
    python3 tools/publicar.py
Después: git add version.json apk/RadioCarpio.apk CHANGELOG.md && git commit && git push
"""
import json, re, shutil, subprocess, sys
from pathlib import Path

root = Path(__file__).resolve().parent.parent

def code_for(name: str) -> int:
    """Número interno de la versión (Android solo actualiza si es mayor).
    Desde la 1.01 las versiones llevan dos cifras tras el punto (1.01, 1.02… 1.21):
    1.NN → 100000 + NN*100, siempre por encima de las antiguas (1.1 = 10100)."""
    major, _, rest = name.partition(".")
    minor = rest.split(".")[0] if rest else "0"
    if len(minor) == 2:
        return int(major) * 100000 + int(minor) * 100
    parts = [int(p) for p in name.split(".")] + [0, 0, 0]
    return parts[0] * 10000 + parts[1] * 100 + parts[2]

history, current = [], None
for line in (root / "CHANGELOG.md").read_text(encoding="utf-8").splitlines():
    m = re.match(r"^## v?(\S+)", line)
    if m:
        current = {"code": code_for(m.group(1)), "name": m.group(1), "notes": []}
        history.append(current)
    elif current and line.strip().startswith(("- ", "* ")):
        current["notes"].append(line.strip()[2:].strip())

latest = history[0]
apk = root / "app/build/outputs/apk/release/app-release.apk"
if not apk.exists():
    sys.exit("No existe el APK: compila antes con ./gradlew assembleRelease")
badging = subprocess.run(
    [str(next(Path("/opt/android-sdk/build-tools").glob("*/aapt2"))), "dump", "badging", str(apk)],
    capture_output=True, text=True).stdout
built = re.search(r"versionName='([^']+)'", badging).group(1)
if built != latest["name"]:
    sys.exit(f"El APK es la {built} pero el CHANGELOG empieza por la {latest['name']}")

(root / "apk").mkdir(exist_ok=True)
shutil.copy(apk, root / "apk/RadioCarpio.apk")
(root / "version.json").write_text(json.dumps({
    "versionCode": latest["code"],
    "versionName": latest["name"],
    "apk": "apk/RadioCarpio.apk",
    "history": history,
}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(f"Publicada la {latest['name']} (código {latest['code']})")
