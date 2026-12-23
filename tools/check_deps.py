"""Schnellprüfung aller Gradle-Koordinaten in PlaylistSync (parallel, mit Cache).

Usage: python tools/check_deps.py
"""
from __future__ import annotations

import concurrent.futures
import hashlib
import os
import re
import sys
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
import zipfile
import io

sys.stdout.reconfigure(encoding="utf-8", errors="replace")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PROJ = os.path.join(ROOT, "PlaylistSync")
CACHE = os.path.join(os.environ.get("TEMP", "/tmp"), "opencode", "check_deps_cache")
os.makedirs(CACHE, exist_ok=True)
UA = {"User-Agent": "opencode-check-deps/1.0"}

GOOGLE = "https://dl.google.com/dl/android/maven2/"
CENTRAL = "https://repo1.maven.org/maven2/"


def get(url: str) -> bytes:
    key = os.path.join(CACHE, hashlib.sha256(url.encode()).hexdigest())
    if os.path.exists(key):
        return open(key, "rb").read()
    try:
        data = urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=30).read()
    except urllib.error.HTTPError as e:
        return b"HTTP_ERROR:" + str(e.code).encode()
    with open(key, "wb") as f:
        f.write(data)
    return data


def base(group: str) -> str:
    return GOOGLE if group.startswith(("com.android", "androidx")) else CENTRAL


def path_of(group: str, artifact: str, version: str, ext: str) -> str:
    return base(group) + group.replace(".", "/") + f"/{artifact}/{version}/{artifact}-{version}.{ext}"


def check_dep(coord: str) -> str:
    group, artifact, version = coord
    pom = get(path_of(group, artifact, version, "pom"))
    if pom.startswith(b"HTTP_ERROR:"):
        return f"FAIL {coord}: {pom.decode()}"
    aar = get(path_of(group, artifact, version, "aar"))
    if aar.startswith(b"HTTP_ERROR:"):
        if aar == b"HTTP_ERROR:404":
            return f"OK   {coord}"  # z. B. BOM oder Pure-Java-Artefakt ohne AAR
        return f"WARN {coord}: AAR {aar.decode()}"
    try:
        z = zipfile.ZipFile(io.BytesIO(aar))
        md = z.read("META-INF/com/android/build/gradle/aar-metadata.properties").decode()
        d = dict(line.split("=", 1) for line in md.splitlines() if "=" in line)
        return f"OK   {coord} | minCompileSdk={d.get('minCompileSdk')} minAGP={d.get('minAndroidGradlePluginVersion')}"
    except KeyError:
        return f"OK   {coord} | (keine aar-metadata)"


def check_plugin(pid: str, version: str) -> str:
    if pid == "com.android.application":
        url = GOOGLE + f"com/android/tools/build/gradle/{version}/gradle-{version}.pom"
    else:
        marker = f"{pid.replace('.', '/')}/{pid}.gradle.plugin/{version}/{pid}.gradle.plugin-{version}.pom"
        url = CENTRAL + marker
        if get(url).startswith(b"HTTP_ERROR:"):
            group, artifact = pid.rsplit(".", 1)
            url = CENTRAL + f"{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}.pom"
    data = get(url)
    if data.startswith(b"HTTP_ERROR:"):
        return f"FAIL plugin {pid}:{version} -> {data.decode()}"
    return f"OK   plugin {pid}:{version}"


def main() -> None:
    root_src = open(os.path.join(PROJ, "build.gradle.kts"), encoding="utf-8").read()
    app_src = open(os.path.join(PROJ, "app", "build.gradle.kts"), encoding="utf-8").read()

    plugins = re.findall(r'id\("([^"]+)"\)\s+version\s+"([^"]+)"', root_src)
    deps = re.findall(
        r'^\s*(?:implementation|debugImplementation)\("([^":\n]+):([^:\n]+):([^"\n]+)"\)',
        app_src, re.M,
    )
    platforms = re.findall(
        r'^\s*implementation\(platform\("([^":\n]+):([^:\n]+):([^"\n]+)"\)\)',
        app_src, re.M,
    )

    tasks = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=12) as ex:
        for pid, v in plugins:
            tasks.append(ex.submit(check_plugin, pid, v))
        for c in deps + platforms:
            tasks.append(ex.submit(check_dep, c))
        for t in tasks:
            print(t.result())


if __name__ == "__main__":
    main()
