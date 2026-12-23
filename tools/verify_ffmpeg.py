"""Prüft FFmpegKit-AAR: Codecs, API-Klassen, Page-Alignment, minSdk.

Usage: python tools/verify_ffmpeg.py [coordinate]
Default: dev.ffmpegkit-maintained:ffmpeg-kit-audio:8.1.9
"""
from __future__ import annotations

import io
import os
import re
import struct
import sys
import urllib.request
import zipfile

sys.stdout.reconfigure(encoding="utf-8", errors="replace")
coord = sys.argv[1] if len(sys.argv) > 1 else "dev.ffmpegkit-maintained:ffmpeg-kit-audio:8.1.9"
group, artifact, version = coord.split(":")
url = f"https://repo1.maven.org/maven2/{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}.aar"
cache = os.path.join(os.environ.get("TEMP", "/tmp"), "opencode", "check_deps_cache", os.path.basename(url))
os.makedirs(os.path.dirname(cache), exist_ok=True)
if os.path.exists(cache):
    data = open(cache, "rb").read()
else:
    data = urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "opencode"}), timeout=120).read()
    open(cache, "wb").write(data)

z = zipfile.ZipFile(io.BytesIO(data))
print("AAR:", coord, len(data) // 1024, "KB")
print(z.read("META-INF/com/android/build/gradle/aar-metadata.properties").decode().strip())
print("minSdk:", re.search(r'minSdkVersion="(\d+)"', z.read("AndroidManifest.xml").decode()).group(1))

cj = zipfile.ZipFile(io.BytesIO(z.read("classes.jar")))
for cls in ["com/arthenica/ffmpegkit/FFmpegKit.class", "com/arthenica/ffmpegkit/ReturnCode.class"]:
    print("API", cls, "OK" if cls in cj.namelist() else "FEHLT")

av = z.read("jni/arm64-v8a/libavcodec.so")
for tok in [b"libmp3lame", b"libshine", b"flac", b"pcm_s16le", b"libvorbis", b"libopus", b"aac", b"libfdk_aac"]:
    print(f"codec {tok.decode():12s}", av.count(tok))
fk = z.read("jni/arm64-v8a/libffmpegkit.so")
m = re.search(rb"--enable-libmp3lame[^\x00]{0,300}", fk)
print("configure:", m.group(0)[:160].decode("latin1") if m else "nicht gefunden")

def alignments(blob: bytes) -> list[str]:
    if blob[:4] != b"\x7fELF":
        return []
    phoff = struct.unpack_from("<Q", blob, 0x20)[0]
    phsize = struct.unpack_from("<H", blob, 0x36)[0]
    phnum = struct.unpack_from("<H", blob, 0x38)[0]
    out = []
    for i in range(phnum):
        off = phoff + i * phsize
        if struct.unpack_from("<I", blob, off)[0] == 1:  # PT_LOAD
            out.append(hex(struct.unpack_from("<Q", blob, off + 0x30)[0]))
    return out

print("ELF PT_LOAD align:", alignments(av))
