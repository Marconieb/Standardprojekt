package com.example.playlistsync.spotify

import com.example.playlistsync.model.RemotePlaylist
import com.example.playlistsync.model.RemoteTrack
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Liest öffentliche Spotify-Playlists ohne Client-ID/Secret, ohne Nutzer-Login
 * und ohne Premium – und ohne das 100-Tracks-Limit der reinen Embed-Seite:
 *
 * 1. GET /embed/playlist/{id} -> __NEXT_DATA__ mit Playlistname, den ersten
 *    bis zu 100 Tracks und einem anonymen Access-Token.
 * 2. GET spclient.wg.spotify.com/playlist/v2/playlist/{id} mit diesem Token
 *    -> vollständige Liste aller Track-URIs (beliebige Länge).
 * 3. Metadaten für Tracks jenseits der ersten 100 werden lazy über
 *    GET /embed/track/{id} nachgeladen (siehe fetchTrack).
 *
 * Hinweis: Dies nutzt öffentlich ausgelieferte Spotify-Webdaten, nicht die
 * offizielle Web API. Die HTML-/JSON-Struktur kann sich ändern; dann müssen
 * die Pfade hier angepasst werden (die App zeigt eine verständliche Meldung).
 */
object SpotifyRepository {

    private const val EMBED_PLAYLIST_URL = "https://open.spotify.com/embed/playlist/"
    private const val EMBED_TRACK_URL = "https://open.spotify.com/embed/track/"
    private const val SPCLIENT_URL = "https://spclient.wg.spotify.com/playlist/v2/playlist/"

    private val nextDataRegex = Regex(
        """<script id="__NEXT_DATA__"[^>]*>([\s\S]*?)</script>"""
    )

    // Erkennt u. a.
    //   https://open.spotify.com/playlist/<id>?si=...
    //   https://open.spotify.com/intl-de/playlist/<id>
    //   https://open.spotify.com/embed/playlist/<id>
    //   spotify:playlist:<id>
    // Spotify-IDs sind exakt 22 Base62-Zeichen; das Lookahead verhindert, dass
    // bei aneinandergeklebten Links (z. B. "…H4nhttps://…") eine falsche ID
    // extrahiert wird.
    private val playlistUrlRegex = Regex(
        """(?:open\.spotify\.com/(?:intl-[A-Za-z]{2}(?:-[A-Za-z]{2})?/)?(?:embed/)?playlist/|spotify:playlist:)([A-Za-z0-9]{22})(?![A-Za-z0-9])"""
    )
    private val bareIdRegex = Regex("^[A-Za-z0-9]{22}$")

    data class PlaylistRef(
        val playlistId: String,
        val name: String,
        /** Alle Track-IDs in Playlist-Reihenfolge (auch bei >100 Tracks). */
        val trackIds: List<String>,
        /** Metadaten der ersten bis zu 100 Tracks aus dem Embed (Cache). */
        val knownTracks: Map<String, RemoteTrack>,
        /** true, wenn die vollständige Liste nicht erreichbar war und nur die Embed-Tracks vorliegen. */
        val limitedToEmbed: Boolean,
        /** Cover der Playlist (Spotify-CDN), null wenn nicht vorhanden. */
        val coverUrl: String? = null
    )

    fun extractPlaylistId(input: String): String? {
        val trimmed = input.trim()
        playlistUrlRegex.find(trimmed)?.let { return it.groupValues[1] }
        if (trimmed.matches(bareIdRegex)) return trimmed
        return null
    }

    suspend fun fetchPlaylistRef(playlistId: String): PlaylistRef = withContext(Dispatchers.IO) {
        val next = fetchNextData(EMBED_PLAYLIST_URL + playlistId, isPlaylist = true)
        val entity = entityOf(next)
        val name = entity.get("name")?.takeIf { !it.isJsonNull }?.asString ?: playlistId
        val knownTracks = parseTrackList(entity.getAsJsonArray("trackList"))
        val token = anonymousToken(next)
        val coverUrl = entity.getAsJsonObject("coverArt")
            ?.getAsJsonArray("sources")
            ?.firstOrNull()
            ?.asJsonObject
            ?.stringOrNull("url")

        var trackIds = knownTracks.map { it.spotifyTrackId }
        var limited = true
        if (!token.isNullOrBlank()) {
            try {
                val (code, body) = httpGet(
                    SPCLIENT_URL + playlistId,
                    mapOf("Authorization" to "Bearer $token", "Accept" to "application/json")
                )
                if (code == 200) {
                    val spc = JsonParser.parseString(body).asJsonObject
                    val fullIds = extractTrackIds(spc.getAsJsonObject("contents")?.getAsJsonArray("items"))
                    if (fullIds.isNotEmpty()) {
                        trackIds = fullIds
                        limited = false
                    }
                }
            } catch (e: Exception) {
                // Fallback: die ersten bis zu 100 Tracks aus dem Embed reichen aus.
            }
        }
        PlaylistRef(playlistId, name, trackIds, knownTracks.associateBy { it.spotifyTrackId }, limited, coverUrl)
    }

    /** Lädt Titel, Interpreten und Dauer eines einzelnen Tracks (lazy für Tracks > 100). */
    suspend fun fetchTrack(trackId: String): RemoteTrack? = withContext(Dispatchers.IO) {
        try {
            val next = fetchNextData(EMBED_TRACK_URL + trackId, isPlaylist = false)
            val entity = entityOf(next)
            val title = entity.stringOrNull("title")
                ?: entity.stringOrNull("name")
                ?: return@withContext null
            val artist = artistNames(entity)
            val durationMs = entity.longOrNull("duration") ?: return@withContext null
            RemoteTrack(trackId, title, artist, durationMs)
        } catch (e: Exception) {
            null
        }
    }

    /** Kompatibilitäts-Helfer: vollständige Playlist mit allen Metadaten (bei kleinen Playlists praktisch). */
    suspend fun fetchPlaylist(playlistId: String): RemotePlaylist = withContext(Dispatchers.IO) {
        val ref = fetchPlaylistRef(playlistId)
        val tracks = ref.trackIds.mapNotNull { id -> ref.knownTracks[id] ?: fetchTrack(id) }
        RemotePlaylist(ref.playlistId, ref.name, tracks)
    }

    /** Echtes Album-Cover eines Tracks über Spotifys oEmbed-Endpunkt (thumbnail_url). */
    suspend fun fetchTrackCover(trackId: String): String? = withContext(Dispatchers.IO) {
        try {
            val encoded = java.net.URLEncoder.encode("https://open.spotify.com/track/$trackId", "UTF-8")
            val (code, body) = httpGet("https://open.spotify.com/oembed?url=$encoded")
            if (code != 200) return@withContext null
            JsonParser.parseString(body).asJsonObject.get("thumbnail_url")
                ?.takeIf { !it.isJsonNull }?.asString
        } catch (e: Exception) {
            null
        }
    }

    /** Lädt eine HTTPS-Ressource (z. B. ein Cover-Bild) in eine lokale Datei. */
    suspend fun downloadToFile(url: String, target: File) = withContext(Dispatchers.IO) {
        require(url.startsWith("https://")) { "Nur HTTPS erlaubt: $url" }
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
        }
        try {
            if (connection.responseCode !in 200..299) return@withContext
            target.parentFile?.mkdirs()
            connection.inputStream.use { input -> target.outputStream().use { input.copyTo(it) } }
        } finally {
            connection.disconnect()
        }
    }

    private fun httpGet(url: String, headers: Map<String, String> = emptyMap()): Pair<Int, String> {
        // Spotify-Gateway liefert sporadisch 502/503/504 - bis zu 3 Versuche mit Pause.
        var last: Pair<Int, String>? = null
        for (attempt in 1..3) {
            val result = httpGetOnce(url, headers)
            if (result.first !in 500..599) return result
            last = result
            if (attempt < 3) Thread.sleep(2_000L * attempt)
        }
        return last!!
    }

    private fun httpGetOnce(url: String, headers: Map<String, String>): Pair<Int, String> {
        // Kein Klartext-HTTP: alle Ziele sind feste HTTPS-Endpunkte.
        require(url.startsWith("https://")) { "Nur HTTPS erlaubt: $url" }
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            )
            setRequestProperty("Accept-Language", "de,en;q=0.9")
            headers.forEach { (key, value) -> setRequestProperty(key, value) }
        }
        return try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { it.bufferedReader(Charsets.UTF_8).readText() } ?: ""
            code to text
        } catch (e: IOException) {
            throw IOException("Spotify nicht erreichbar: ${e.message}", e)
        } finally {
            connection.disconnect()
        }
    }

    private fun fetchNextData(url: String, isPlaylist: Boolean): JsonObject {
        val (code, html) = httpGet(url)
        when (code) {
            404, 410 -> throw IllegalStateException(
                if (isPlaylist) "Playlist nicht gefunden oder nicht öffentlich."
                else "Track nicht verfügbar."
            )
            !in 200..299 -> throw IllegalStateException("Spotify antwortete mit HTTP $code.")
        }
        val json = nextDataRegex.find(html)?.groupValues?.get(1)
            ?: throw IllegalStateException(
                "Playlist-Daten konnten nicht gelesen werden (Spotify-Seitenformat geaendert?). " +
                    "HTML-Anfang: " + html.take(300).replace(Regex("\\s+"), " ")
            )
        return JsonParser.parseString(json).asJsonObject
    }

    private fun entityOf(next: JsonObject): JsonObject {
        val pageProps = next.getAsJsonObject("props")?.getAsJsonObject("pageProps")
        val state = pageProps?.getAsJsonObject("state")
        return state?.getAsJsonObject("data")
            ?.getAsJsonObject("entity")
            ?: throw IllegalStateException(
                "Playlist-Daten fehlen in der Antwort. pageProps-Keys: " +
                    (pageProps?.keySet()?.joinToString(",") ?: "null") +
                    " | state-Keys: " + (state?.keySet()?.joinToString(",") ?: "null")
            )
    }

    private fun anonymousToken(next: JsonObject): String? =
        next.getAsJsonObject("props")
            ?.getAsJsonObject("pageProps")
            ?.getAsJsonObject("state")
            ?.getAsJsonObject("settings")
            ?.getAsJsonObject("session")
            ?.get("accessToken")
            ?.takeIf { !it.isJsonNull }
            ?.asString

    private fun parseTrackList(array: JsonArray?): List<RemoteTrack> {
        if (array == null) return emptyList()
        val result = mutableListOf<RemoteTrack>()
        for (entry in array) {
            val obj = entry.asJsonObject
            if (obj.get("entityType")?.asString != "track") continue
            val uri = obj.stringOrNull("uri") ?: continue
            if (!uri.startsWith("spotify:track:")) continue
            val id = uri.substringAfterLast(":")
            if (!bareIdRegex.matches(id)) continue
            val title = obj.stringOrNull("title") ?: obj.stringOrNull("name") ?: continue
            val artist = artistNames(obj)
            val durationMs = obj.longOrNull("duration") ?: continue
            result.add(RemoteTrack(id, title, artist, durationMs))
        }
        return result
    }

    private fun artistNames(entity: JsonObject): String {
        val artists = entity.getAsJsonArray("artists")
        if (artists != null && artists.size() > 0) {
            return artists.mapNotNull { it.asJsonObject.stringOrNull("name") }
                .joinToString(", ")
        }
        // Im Playlist-Embed stehen die Interpreten in "subtitle" (mit NBSP getrennt).
        return entity.stringOrNull("subtitle")?.replace('\u00A0', ' ') ?: ""
    }

    // JSON null (z. B. duration bei Podcast-Episoden) darf die Playlist nicht abbrechen.
    private fun JsonObject.stringOrNull(key: String): String? =
        get(key)?.takeIf { !it.isJsonNull }?.let { runCatching { it.asString }.getOrNull() }

    private fun JsonObject.longOrNull(key: String): Long? =
        get(key)?.takeIf { !it.isJsonNull }?.let { runCatching { it.asLong }.getOrNull() }

    private fun extractTrackIds(items: JsonArray?): List<String> {
        if (items == null) return emptyList()
        val result = mutableListOf<String>()
        val seen = HashSet<String>()
        for (entry in items) {
            val uri = entry.asJsonObject.stringOrNull("uri") ?: continue
            if (!uri.startsWith("spotify:track:")) continue
            val id = uri.substringAfterLast(":")
            if (bareIdRegex.matches(id) && seen.add(id)) result.add(id)
        }
        return result
    }
}
