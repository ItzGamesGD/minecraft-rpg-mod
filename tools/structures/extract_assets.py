"""Extract the block textures and block states mcbuild's renderer needs from a Minecraft client jar.

Minecraft's textures and block states belong to Mojang and are not committed to this repository.
Run this once before rendering blueprints; the files land in the (gitignored) folders mcbuild reads:

    vendor/mcbuild/src/mcbuild/assets/textures/block/*.png
    vendor/mcbuild/src/mcbuild/assets/blockstates/*.json

Where the client jar comes from, first match wins:

  1. --jar PATH, or the MC_CLIENT_JAR environment variable
  2. the jar Fabric Loom already downloaded for this project's Minecraft version
     ($GRADLE_USER_HOME or ~/.gradle, under caches/fabric-loom/<version>/)
  3. the official Minecraft launcher's copy (.minecraft/versions/<version>/<version>.jar)
  4. --download: fetch it from Mojang's version manifest and check its SHA-1 (used by CI)

Usage:
    python tools/structures/extract_assets.py              # local: Loom cache or launcher jar
    python tools/structures/extract_assets.py --download   # CI: download if nothing local
    python tools/structures/extract_assets.py --jar ~/Downloads/26.3.jar
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import shutil
import sys
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSET_DIR = ROOT / "vendor" / "mcbuild" / "src" / "mcbuild" / "assets"
TEXTURE_OUT = ASSET_DIR / "textures" / "block"
BLOCKSTATE_OUT = ASSET_DIR / "blockstates"
MARKER = ASSET_DIR / ".extracted-from.json"
DOWNLOAD_CACHE = ROOT / "out" / "minecraft-client"

MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"

# (prefix inside the jar, output folder, file suffix). Only files directly inside each folder.
SOURCES = (
    ("assets/minecraft/textures/block/", TEXTURE_OUT, ".png"),
    ("assets/minecraft/blockstates/", BLOCKSTATE_OUT, ".json"),
)
SAFE_NAME = re.compile(r"^[a-z0-9_.\-]+$")


def project_minecraft_version() -> str:
    props = ROOT / "gradle.properties"
    for line in props.read_text(encoding="utf-8").splitlines():
        key, sep, value = line.partition("=")
        if sep and key.strip() == "minecraft_version":
            return value.strip()
    raise SystemExit(f"minecraft_version not found in {props}")


def loom_jar(version: str) -> Path | None:
    gradle_home = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
    loom_cache = gradle_home / "caches" / "fabric-loom"
    direct = loom_cache / version / "minecraft-client.jar"
    if direct.is_file():
        return direct
    if loom_cache.is_dir():
        for path in sorted(loom_cache.glob("**/minecraft-client.jar")):
            if version in path.parent.parts[len(loom_cache.parts):]:
                return path
    return None


def launcher_jar(version: str) -> Path | None:
    roots = []
    if appdata := os.environ.get("APPDATA"):
        roots.append(Path(appdata) / ".minecraft")
    roots.append(Path.home() / "Library" / "Application Support" / "minecraft")
    roots.append(Path.home() / ".minecraft")
    for root in roots:
        path = root / "versions" / version / f"{version}.jar"
        if path.is_file():
            return path
    return None


def _fetch_json(url: str) -> dict:
    with urllib.request.urlopen(url, timeout=60) as resp:
        return json.load(resp)


def _sha1(path: Path) -> str:
    digest = hashlib.sha1()
    with path.open("rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def download_jar(version: str) -> Path:
    manifest = _fetch_json(MANIFEST_URL)
    entry = next((v for v in manifest["versions"] if v["id"] == version), None)
    if entry is None:
        raise SystemExit(f"Minecraft {version} is not in Mojang's version manifest")
    client = _fetch_json(entry["url"])["downloads"]["client"]
    url, sha1 = client["url"], client["sha1"]
    if not url.startswith("https://piston-data.mojang.com/"):
        raise SystemExit(f"unexpected client jar host: {url}")

    DOWNLOAD_CACHE.mkdir(parents=True, exist_ok=True)
    target = DOWNLOAD_CACHE / f"{version}.jar"
    if target.is_file() and _sha1(target) == sha1:
        print(f"Using cached download {target.relative_to(ROOT)}")
        return target
    print(f"Downloading Minecraft {version} client jar from Mojang")
    partial = target.with_suffix(".part")
    with urllib.request.urlopen(url, timeout=300) as resp, partial.open("wb") as out:
        shutil.copyfileobj(resp, out)
    if _sha1(partial) != sha1:
        partial.unlink()
        raise SystemExit("downloaded client jar failed its SHA-1 check")
    partial.replace(target)
    return target


def find_jar(args: argparse.Namespace, version: str) -> Path:
    explicit = args.jar or os.environ.get("MC_CLIENT_JAR")
    if explicit:
        path = Path(explicit).expanduser()
        if not path.is_file():
            raise SystemExit(f"client jar not found: {path}")
        return path
    for finder in (loom_jar, launcher_jar):
        if (path := finder(version)) is not None:
            return path
    if args.download:
        return download_jar(version)
    raise SystemExit(
        f"No Minecraft {version} client jar found. Run a Gradle build once (Loom downloads it), "
        f"start {version} once in the Minecraft launcher, pass --jar PATH, or use --download."
    )


def extract(jar: Path) -> dict[str, int]:
    counts: dict[str, int] = {}
    with zipfile.ZipFile(jar) as zf:
        names = zf.namelist()
        for prefix, out_dir, suffix in SOURCES:
            if out_dir.exists():
                shutil.rmtree(out_dir)
            out_dir.mkdir(parents=True)
            count = 0
            for name in names:
                if not name.startswith(prefix):
                    continue
                rest = name[len(prefix):]
                if "/" in rest or not rest.endswith(suffix) or not SAFE_NAME.match(rest):
                    continue
                (out_dir / rest).write_bytes(zf.read(name))
                count += 1
            if count == 0:
                raise SystemExit(f"{jar} has no files under {prefix}; is it a client jar?")
            counts[prefix] = count
    return counts


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--jar", help="path to a Minecraft client jar")
    parser.add_argument("--version", help="Minecraft version (default: minecraft_version in gradle.properties)")
    parser.add_argument("--download", action="store_true", help="download the jar from Mojang if none is found")
    parser.add_argument("--force", action="store_true", help="extract again even if the same jar was used last time")
    args = parser.parse_args()

    version = args.version or project_minecraft_version()
    jar = find_jar(args, version)
    sha1 = _sha1(jar)

    if not args.force and MARKER.is_file():
        try:
            previous = json.loads(MARKER.read_text(encoding="utf-8"))
        except ValueError:
            previous = {}
        if previous.get("sha1") == sha1 and TEXTURE_OUT.is_dir() and BLOCKSTATE_OUT.is_dir():
            print(f"Assets already extracted from this jar ({version}); use --force to redo.")
            return 0

    counts = extract(jar)
    MARKER.write_text(json.dumps({"version": version, "sha1": sha1, "counts": counts}, indent=2) + "\n", encoding="utf-8")
    print(f"Extracted from {jar} (Minecraft {version}):")
    for prefix, count in counts.items():
        print(f"  {count:5d} files from {prefix}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
