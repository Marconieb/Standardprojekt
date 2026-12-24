"""
Python-Bruecke fuer yt-dlp. Laeuft eingebettet im Android-Prozess via Chaquopy.
Wird aus Kotlin heraus aufgerufen (siehe download/YtDlpBridge.kt).

Zwei Funktionen:
- search_candidates(query, limit): reine Metadaten-Suche auf YouTube, kein Download.
- download_audio(video_url, output_dir, output_basename, progress_listener):
  laedt die beste verfuegbare Audiospur unkonvertiert herunter (Konvertierung
  nach MP3/WAV/FLAC passiert danach in Kotlin via FFmpegKit).
"""
import json

import yt_dlp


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
        # Live geprueft: die Suchseite liefert id/title/duration trotzdem mit;
        # fehlt duration bei einem Eintrag, matcht MatchScorer nur ueber den Titel.
        "extract_flat": "in_playlist",
    }
    results = []
    search_query = "ytsearch{}:{}".format(int(limit), query)
    with yt_dlp.YoutubeDL(ydl_opts) as ydl:
        info = ydl.extract_info(search_query, download=False)
        entries = info.get("entries") or []
        for entry in entries:
            if not entry:
                continue
            video_id = entry.get("id")
            if not video_id:
                continue
            results.append({
                "video_id": video_id,
                "title": entry.get("title") or "",
                # Gson parst duration_sec in Kotlin als Int – ein Float (z. B. 199.5)
                # von yt-dlp wuerde dort eine JsonSyntaxException ausloesen.
                "duration_sec": int(entry["duration"]) if entry.get("duration") is not None else None,
                "url": entry.get("webpage_url") or ("https://www.youtube.com/watch?v=" + video_id),
            })
    return json.dumps(results)


def probe_url(url):
    """Liest Titel/Interpret/Dauer/Thumbnail einer direkten Medien-URL (z. B. SoundCloud)."""
    ydl_opts = {"quiet": True, "no_warnings": True, "skip_download": True}
    with yt_dlp.YoutubeDL(ydl_opts) as ydl:
        info = ydl.extract_info(url, download=False)
    return json.dumps({
        "id": str(info.get("id") or ""),
        "title": info.get("track") or info.get("title") or "",
        "artist": info.get("artist") or info.get("uploader") or info.get("creator") or "",
        "duration": info.get("duration"),
        "thumbnail": info.get("thumbnail") or "",
    })


def download_audio(video_url, output_dir, output_basename, progress_listener=None):
    def hook(d):
        if progress_listener is None:
            return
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
    }
    with yt_dlp.YoutubeDL(ydl_opts) as ydl:
        info = ydl.extract_info(video_url, download=True)
        ext = info.get("ext")
        path = output_dir + "/" + output_basename + "." + ext
        return json.dumps({"path": path, "ext": ext})


def get_stream_url(video_url):
    """Liefert die beste direkte Audio-Stream-URL fuer den Online-Webplayer."""
    ydl_opts = {
        "format": "bestaudio[acodec=opus]/bestaudio/best",
        "noplaylist": True,
        "quiet": True,
        "no_warnings": True,
        "skip_download": True,
    }
    with yt_dlp.YoutubeDL(ydl_opts) as ydl:
        info = ydl.extract_info(video_url, download=False)
    return json.dumps({
        "url": info.get("url") or "",
        "title": info.get("title") or "",
        "artist": info.get("artist") or info.get("uploader") or "",
        "thumbnail": info.get("thumbnail") or "",
    })
