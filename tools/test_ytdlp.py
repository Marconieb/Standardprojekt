"""Live-Test der App-Python-Bridge ohne Android SDK.

Importiert die echte PlaylistSync/app/src/main/python/ytdlp_bridge.py,
fuehrt YouTube-Suchen aus und wendet die MatchScorer-Logik
(Levenshtein-Aehnlichkeit, +-5s Dauer-Toleranz, Mindestscore 0.5 - 1:1 aus
MatchScorer.kt nachgebaut) auf echte Spotify-Track-Metadaten an.

Usage:
  python tools/test_ytdlp.py                  # 3 Tracks der Standard-Playlist, nur Suche+Matching
  python tools/test_ytdlp.py <playlist_id> <count> [download]
  python tools/test_ytdlp.py 37i9dQZF1DX5Ejj0EkURtP 5 download
"""
from __future__ import annotations

import json
import os
import re
import sys
import tempfile
import urllib.request

sys.stdout.reconfigure(encoding="utf-8", errors="replace")

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "PlaylistSync", "app", "src", "main", "python"))

import ytdlp_bridge  # noqa: E402  (echter App-Code)

DEFAULT_PLAYLIST = "37i9dQZF1DX5Ejj0EkURtP"  # All Out 2010s
UA = {"User-Agent": "Mozilla/5.0"}

# --- 1:1-Nachbau von MatchScorer.kt -------------------------------------------------
DURATION_TOLERANCE_SEC = 5
MIN_ACCEPTABLE_SCORE = 0.5


def normalize(text: str) -> str:
    text = text.lower()
    text = re.sub(r"\(.*?\)|\[.*?\]", " ", text)
    text = re.sub(r"[^a-z0-9äöüß ]", " ", text)
    return re.sub(r"\s+", " ", text).strip()


def levenshtein(a: str, b: str) -> int:
    dp = [[0] * (len(b) + 1) for _ in range(len(a) + 1)]
    for i in range(len(a) + 1):
        dp[i][0] = i
    for j in range(len(b) + 1):
        dp[0][j] = j
    for i in range(1, len(a) + 1):
        for j in range(1, len(b) + 1):
            cost = 0 if a[i - 1] == b[j - 1] else 1
            dp[i][j] = min(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
    return dp[len(a)][len(b)]


def similarity(a: str, b: str) -> float:
    if not a and not b:
        return 1.0
    max_len = max(len(a), len(b))
    if max_len == 0:
        return 1.0
    return 1.0 - levenshtein(a, b) / max_len


def score(candidate: dict, title: str, artist: str, duration_ms: int) -> float:
    candidate_text = normalize(candidate["title"])
    title_score = max(
        similarity(normalize(f"{artist} {title}"), candidate_text),
        similarity(normalize(f"{artist} {title.split(' - ')[0]}"), candidate_text) if " - " in title else 0.0,
    )
    dur = candidate.get("duration_sec")
    if dur is not None and abs(dur - duration_ms / 1000.0) > DURATION_TOLERANCE_SEC:
        return title_score * 0.2
    return title_score


def pick_best(candidates: list[dict], title: str, artist: str, duration_ms: int) -> tuple[dict | None, float]:
    best, best_score = None, -1.0
    for c in candidates:
        s = score(c, title, artist, duration_ms)
        if s > best_score:
            best, best_score = c, s
    return (best if best_score >= MIN_ACCEPTABLE_SCORE else None), best_score


# --- Echte Spotify-Metadaten --------------------------------------------------------
def spotify_tracks(playlist_id: str, limit: int) -> list[tuple[str, str, int]]:
    req = urllib.request.Request(f"https://open.spotify.com/embed/playlist/{playlist_id}", headers=UA)
    html = urllib.request.urlopen(req, timeout=30).read().decode("utf-8", "replace")
    data = json.loads(re.search(r'<script id="__NEXT_DATA__"[^>]*>([\s\S]*?)</script>', html).group(1))
    entity = data["props"]["pageProps"]["state"]["data"]["entity"]
    tracks = []
    for entry in entity.get("trackList") or []:
        if entry.get("entityType") != "track":
            continue
        title = entry.get("title")
        artist = (entry.get("subtitle") or "").replace("\u00a0", " ")
        duration = entry.get("duration")
        if title and duration:
            tracks.append((title, artist, int(duration)))
    return tracks[:limit]


def main() -> int:
    playlist_id = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_PLAYLIST
    count = int(sys.argv[2]) if len(sys.argv) > 2 else 3
    do_download = len(sys.argv) > 3 and sys.argv[3] == "download"

    tracks = spotify_tracks(playlist_id, count)
    print(f"Playlist {playlist_id}: teste {len(tracks)} Tracks\n")
    failures = 0
    for n, (title, artist, duration_ms) in enumerate(tracks, 1):
        print(f"[{n}] Ziel: {artist} - {title} ({duration_ms} ms)")
        candidates = json.loads(ytdlp_bridge.search_candidates(f"{artist} {title} audio", 5))
        # duration_sec muss int oder None sein (Gson parst nach Kotlin Int?).
        for c in candidates:
            assert c["duration_sec"] is None or isinstance(c["duration_sec"], int), c["duration_sec"]
        best, best_score = pick_best(candidates, title, artist, duration_ms)
        if best is None:
            failures += 1
            print(f"    KEIN Treffer >= 0.5 (bester Score {best_score:.3f})")
            for c in candidates[:3]:
                print(f"      Kandidat: score={score(c, title, artist, duration_ms):.3f} {c['title'][:70]}")
            continue
        print(f"    -> score={best_score:.3f} dur={best['duration_sec']}s {best['title'][:70]}")
        if do_download:
            out_dir = tempfile.mkdtemp(prefix="ytdlp_test_")
            progress: list[tuple[str, int, int]] = []

            class Listener:
                def onProgress(self, status, downloaded, total):  # noqa: N802 (Java-Signatur)
                    progress.append((status, downloaded, total))

            result = json.loads(ytdlp_bridge.download_audio(best["url"], out_dir, "raw_test", Listener()))
            size = os.path.getsize(result["path"])
            print(f"    Download: {size / 1024:.0f} KiB ({result['ext']}), {len(progress)} Progress-Callbacks")
            assert size > 100_000, size
            for f in os.listdir(out_dir):
                os.remove(os.path.join(out_dir, f))
            os.rmdir(out_dir)

    print(f"\nErgebnis: {len(tracks) - failures}/{len(tracks)} automatisch zugeordnet")
    return 0 if failures == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
