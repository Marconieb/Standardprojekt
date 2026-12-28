"""
Python-Bruecke fuer yt-dlp. Laeuft eingebettet im Android-Prozess via Chaquopy.
Wird aus Kotlin heraus aufgerufen (siehe download/YtDlpBridge.kt).

Funktionen:
- search_candidates(query, limit): reine Metadaten-Suche nach einzelnen Songs
  auf YouTube, kein Download und keine Playlist-/Radio-Funktion.
- download_audio(video_url, output_dir, output_basename, progress_listener):
  laedt die beste verfuegbare Audiospur unkonvertiert herunter (Konvertierung
  nach MP3/WAV/FLAC passiert danach in Kotlin via FFmpegKit).
"""
import json

import yt_dlp


def _flat_entry(entry):
    """Wandelt einen yt-dlp-extract_flat-Eintrag in eine stabile JSON-Struktur um."""
    if not entry:
        return None
    video_id = entry.get("id")
    if not video_id:
        return None
    duration = entry.get("duration")
    return {
        "video_id": video_id,
        "title": entry.get("title") or "",
        # Gson parst duration_sec in Kotlin als Int - ein Float (z. B. 199.5)
        # wuerde dort eine JsonSyntaxException ausloesen.
        "duration_sec": int(duration) if duration is not None else None,
        "url": entry.get("webpage_url") or ("https://www.youtube.com/watch?v=" + video_id),
        "channel": entry.get("channel") or entry.get("uploader") or entry.get("creator") or "",
    }


def search_candidates(query, limit=5):
    ydl_opts = {
        # Opus zuerst: das ist YouTubes bestes Audioformat (~160 kbps) -
        # weniger Transcoding-Verlust als AAC 128k. Rest als Fallback.
        "format": "bestaudio[acodec=opus]/bestaudio/best",
        "noplaylist": True,
        "quiet": True,
        "no_warnings": True,
        "skip_download": True,
        # "in_playlist": nur die Suchseite auswerten statt jedes der N Videos
        # voll zu extrahieren (5x schneller, gerade auf langsamen Geraeten).
        "extract_flat": "in_playlist",
    }
    results = []
    search_query = "ytsearch{}:{}".format(int(limit), query)
    with yt_dlp.YoutubeDL(ydl_opts) as ydl:
        info = ydl.extract_info(search_query, download=False)
        entries = info.get("entries") or []
        for entry in entries:
            item = _flat_entry(entry)
            if item:
                results.append(item)
    return json.dumps(results)


class DownloadCancelled(Exception):
    """Wird aus dem Fortschritts-Hook geworfen, um yt-dlp abzubrechen."""


def download_audio(video_url, output_dir, output_basename, progress_listener=None):
    def hook(d):
        if progress_listener is None:
            return
        try:
            cancelled = progress_listener.isCancelled()
        except Exception:
            cancelled = False
        if cancelled:
            raise DownloadCancelled("download cancelled")
        try:
            status = d.get("status") or ""
            downloaded = d.get("downloaded_bytes") or 0
            total = d.get("total_bytes") or d.get("total_bytes_estimate") or 0
            progress_listener.onProgress(status, int(downloaded), int(total))
        except Exception:
            # Ein Fehler im Fortschritts-Callback darf den Download nicht abbrechen.
            pass

    ydl_opts = {
        "format": "bestaudio[acodec=opus]/bestaudio/best",
        "outtmpl": output_dir + "/" + output_basename + ".%(ext)s",
        "noplaylist": True,
        "quiet": True,
        "no_warnings": True,
        "progress_hooks": [hook],
        # DASH/HLS-Fragmente parallel laden - deutlich schneller bei langsamem Netz.
        "concurrent_fragment_downloads": 8,
        "retries": 3,
        "fragment_retries": 3,
        "socket_timeout": 20,
    }
    with yt_dlp.YoutubeDL(ydl_opts) as ydl:
        info = ydl.extract_info(video_url, download=True)
        ext = info.get("ext")
        path = output_dir + "/" + output_basename + "." + ext
        return json.dumps({"path": path, "ext": ext})
