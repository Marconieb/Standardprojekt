"""Live-Test des Spotify-Embed-/spclient-Readers (ohne API, ohne Premium).

Usage: python tools/test_playlist.py [playlist_id ...]
"""
from __future__ import annotations

import concurrent.futures
import json
import re
import sys
import urllib.error
import urllib.request

sys.stdout.reconfigure(encoding="utf-8", errors="replace")
NEXT_RE = re.compile(r'<script id="__NEXT_DATA__" type="application/json">([\s\S]*?)</script>')
ID_RE = re.compile(r"^[A-Za-z0-9]{10,30}$")
UA = {"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0 Safari/537.36"}


def get_json(url: str, headers: dict | None = None) -> dict:
    req = urllib.request.Request(url, headers={**UA, **(headers or {})})
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.loads(r.read().decode("utf-8", "replace"))


def next_data(url: str) -> dict:
    req = urllib.request.Request(url, headers=UA)
    html = urllib.request.urlopen(req, timeout=30).read().decode("utf-8", "replace")
    m = NEXT_RE.search(html)
    if not m:
        raise RuntimeError("__NEXT_DATA__ fehlt")
    return json.loads(m.group(1))


def parse_entity_tracks(entity: dict) -> list[dict]:
    out = []
    for entry in entity.get("trackList", []):
        if entry.get("entityType") != "track":
            continue
        uri = entry.get("uri") or ""
        if not uri.startswith("spotify:track:"):
            continue
        tid = uri.rsplit(":", 1)[-1]
        if not ID_RE.match(tid):
            continue
        out.append({
            "id": tid,
            "title": entry.get("title") or "",
            "artist": (entry.get("subtitle") or "").replace("\u00A0", " "),
            "duration_ms": entry.get("duration") or 0,
        })
    return out


def test_one(pid: str) -> str:
    d = next_data(f"https://open.spotify.com/embed/playlist/{pid}")
    pp = d["props"]["pageProps"]
    entity = pp["state"]["data"]["entity"]
    sess = pp["state"]["settings"]["session"]
    tok = sess.get("accessToken") or ""
    embed_tracks = parse_entity_tracks(entity)
    name = entity.get("name") or "?"
    lines = [f"=== {pid} | {name} | embed={len(embed_tracks)} tracks | token={'OK' if tok else 'FEHLT'}"]

    if not tok:
        lines.append("  WARN: kein anonymer Token -> kein Full-Listing")
        return "\n".join(lines)
    try:
        spc = get_json(
            f"https://spclient.wg.spotify.com/playlist/v2/playlist/{pid}",
            {"Authorization": f"Bearer {tok}", "Accept": "application/json"},
        )
        uris = [i.get("uri", "") for i in spc.get("contents", {}).get("items", [])]
        ids = [u.rsplit(":", 1)[-1] for u in uris if u.startswith("spotify:track:") and ID_RE.match(u.rsplit(":", 1)[-1])]
        lines.append(f"  spclient: length={spc.get('length')} items={len(uris)} track_ids={len(ids)}")
        extra = [i for i in ids if i not in {t["id"] for t in embed_tracks}]
        if extra:
            tid = extra[0]
            td = next_data(f"https://open.spotify.com/embed/track/{tid}")["props"]["pageProps"]["state"]["data"]["entity"]
            artists = ", ".join(a.get("name", "") for a in td.get("artists", []))
            lines.append(f"  lazy track[{len(embed_tracks)}]={tid}: {td.get('title')} | {artists} | {td.get('duration')} ms")
    except urllib.error.HTTPError as e:
        lines.append(f"  WARN spclient HTTP {e.code} -> Fallback auf erste {len(embed_tracks)} Tracks")
    return "\n".join(lines)


def main() -> None:
    ids = sys.argv[1:] or ["3cEYpjA9oz9GiPac4AsH4n", "37i9dQZF1DX5Ejj0EkURtP", "4sjoS3mDfRfR6gwdJ1HWqK"]
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as ex:
        for out in ex.map(test_one, ids):
            print(out)


if __name__ == "__main__":
    main()
