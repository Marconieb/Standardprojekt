---
name: PlaylistSync Spotify Embed Reader
description: Use when changing Spotify playlist reading, track pagination, >100-track support, or diagnosing Spotify errors in PlaylistSync.
---

# PlaylistSync Spotify Embed Reader

No Spotify Web API, no Client ID/Secret, no Premium, no user login. Implementation lives in `PlaylistSync/app/src/main/java/com/example/playlistsync/spotify/SpotifyRepository.kt`.

## Algorithm (live-verified Dec 2026)
1. `GET https://open.spotify.com/embed/playlist/{id}` → regex `<script id="__NEXT_DATA__" type="application/json">([\s\S]*?)</script>` → Gson parse:
   - `props.pageProps.state.data.entity`: `name`, `trackList` (first ≤100 entries with `uri`, `title`, `subtitle`, `duration`, `entityType`), relative sizes.
   - `props.pageProps.state.settings.session.accessToken`: anonymous bearer token (with expiry).
2. `GET https://spclient.wg.spotify.com/playlist/v2/playlist/{id}` with `Authorization: Bearer <token>`, `Accept: application/json` → `length` + `contents.items[].uri` for **all** tracks (tested with 1001 and 1039 tracks). Fallback to the embed's 100 tracks if this fails.
3. Metadata for track IDs beyond the first 100 is resolved **lazily** via `GET https://open.spotify.com/embed/track/{id}` → `props.pageProps.state.data.entity` (`title`, `artists[].name`, `duration`), called by `PlaylistSyncManager` only for tracks not already in `playlist_index.json`.

Do NOT use `open.spotify.com/get_access_token` or `api-partner.spotify.com` with TOTP secrets - Spotify blocks those with policy errors.

Test changes with `python tools/test_playlist.py <playlist_id>`; it mirrors this algorithm against live endpoints.
