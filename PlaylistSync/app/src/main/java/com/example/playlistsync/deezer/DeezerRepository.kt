package com.example.playlistsync.deezer

import com.example.playlistsync.model.ArtistResult
import com.example.playlistsync.model.PlaylistLinkParser
import com.example.playlistsync.model.PlaylistRef
import com.example.playlistsync.model.PlaylistSource
import com.example.playlistsync.model.RecommendedTrack
import com.example.playlistsync.model.RemotePlaylistSummary
import com.example.playlistsync.model.RemoteTrack
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Liest oeffentliche Deezer-Playlists ueber die offene Deezer-API
 * (api.deezer.com, ohne Schluessel/Login). Der Audio-Download laeuft wie bei
 * Spotify ueber YouTube-Matching.
 */
object DeezerRepository : PlaylistSource {

    private const val API = "https://api.deezer.com"

    fun extractPlaylistId(input: String): String? =
        PlaylistLinkParser.parse(input.trim())?.takeIf { it.source == "deezer" }?.playlistId

    override suspend fun fetchPlaylistRef(playlistId: String): PlaylistRef = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<RemoteTrack>()
        var url: String? = "https://api.deezer.com/playlist/$playlistId"
        var name = playlistId
        var cover: String? = null
        var first = true

        while (url != null && tracks.size < 5_000) {
            val json = JsonParser.parseString(httpGet(url)).asJsonObject
            if (json.get("error") != null && !json.get("error").isJsonNull) {
                throw IllegalStateException("Deezer: Playlist nicht gefunden oder nicht oeffentlich.")
            }
            if (first) {
                name = json.stringOrNull("title") ?: playlistId
                cover = json.stringOrNull("picture_xl") ?: json.stringOrNull("picture_medium")
                first = false
            }
            val tracksObj = json.getAsJsonObject("tracks")
            tracksObj?.getAsJsonArray("data")?.forEach { element ->
                val o = element.asJsonObject
                val id = o.longOrNull("id")?.toString() ?: return@forEach
                val title = o.stringOrNull("title") ?: return@forEach
                val artist = o.getAsJsonObject("artist")?.stringOrNull("name") ?: ""
                val durationSec = o.longOrNull("duration") ?: 0L
                tracks.add(RemoteTrack(id, title, artist, durationSec * 1000))
            }
            url = tracksObj?.stringOrNull("next")
        }

        PlaylistRef(
            playlistId = playlistId,
            name = name,
            trackIds = tracks.map { it.spotifyTrackId },
            knownTracks = tracks.associateBy { it.spotifyTrackId },
            limitedToEmbed = false,
            coverUrl = cover,
            source = "deezer"
        )
    }

    /** Oeffentliche Playlist-Suche (Deezer, ohne Login). */
    suspend fun searchPlaylists(query: String, limit: Int = 8): List<RemotePlaylistSummary> =
        withContext(Dispatchers.IO) {
            val q = URLEncoder.encode(query, "UTF-8")
            val json = getJson("$API/search/playlist?q=$q&limit=${limit.coerceIn(1, 25)}")
            val data = json.getAsJsonArray("data") ?: return@withContext emptyList()
            data.mapNotNull { element ->
                val o = element.asJsonObject
                val id = o.longOrNull("id")?.toString() ?: return@mapNotNull null
                val name = o.stringOrNull("title") ?: return@mapNotNull null
                RemotePlaylistSummary(
                    id = id,
                    name = name,
                    source = "deezer",
                    coverUrl = o.stringOrNull("picture_medium") ?: o.stringOrNull("picture_small"),
                    trackCount = o.longOrNull("nb_tracks")?.toInt() ?: 0,
                    creator = o.getAsJsonObject("user")?.stringOrNull("name")
                )
            }
        }

    /** Oeffentliche Artist-Suche fuer den Filter "Bands". */
    suspend fun searchArtists(query: String, limit: Int = 10): List<ArtistResult> =
        withContext(Dispatchers.IO) {
            val q = URLEncoder.encode(query, "UTF-8")
            val json = getJson("$API/search/artist?q=$q&limit=${limit.coerceIn(1, 25)}")
            parseArtists(json)
        }

    /** Aehnliche Interpreten zu einem Namen (Deezer related). */
    suspend fun relatedArtists(artistName: String, limit: Int = 6): List<ArtistResult> =
        withContext(Dispatchers.IO) {
            val name = artistName.trim()
            if (name.isEmpty()) return@withContext emptyList()
            val artistId = findArtistId(name) ?: return@withContext emptyList()
            val json = getJson("$API/artist/$artistId/related?limit=${limit.coerceIn(1, 20)}")
            parseArtists(json)
        }

    /** Radio-/Top-Titel eines Interpreten als geschmacksnahe Metadaten. */
    suspend fun artistRadioTracks(artistName: String, limit: Int = 12): List<RecommendedTrack> =
        withContext(Dispatchers.IO) {
            val name = artistName.trim()
            if (name.isEmpty()) return@withContext emptyList()
            val artistId = findArtistId(name) ?: return@withContext emptyList()
            val radio = runCatching {
                parseTracks(getJson("$API/artist/$artistId/radio?limit=${limit.coerceIn(1, 25)}"))
            }.getOrDefault(emptyList())
            if (radio.isNotEmpty()) radio
            else parseTracks(getJson("$API/artist/$artistId/top?limit=${limit.coerceIn(1, 25)}"))
        }

    /** Globale Charts als Fallback fuer neue Nutzer ohne eigene Bibliothek. */
    suspend fun chartTracks(limit: Int = 8): List<RecommendedTrack> =
        withContext(Dispatchers.IO) {
            parseTracks(getJson("$API/chart/0/tracks?limit=${limit.coerceIn(1, 25)}"))
        }

    /** Sucht die Deezer-ID eines Interpreten, bevorzugt exakte Namensgleichheit. */
    suspend fun findArtistId(artistName: String): String? = withContext(Dispatchers.IO) {
        val name = artistName.trim()
        if (name.isEmpty()) return@withContext null
        val q = URLEncoder.encode(name, "UTF-8")
        val json = getJson("$API/search/artist?q=$q&limit=5")
        val candidates = parseArtistObjects(json)
        val target = comparable(name)
        val best = candidates.firstOrNull { comparable(it.stringOrNull("name").orEmpty()) == target }
            ?: candidates.firstOrNull()
        best?.longOrNull("id")?.toString()
    }

    private fun parseArtistObjects(json: JsonObject): List<JsonObject> {
        val data = json.getAsJsonArray("data") ?: return emptyList()
        return data.mapNotNull { runCatching { it.asJsonObject }.getOrNull() }
    }

    private fun parseArtists(json: JsonObject): List<ArtistResult> =
        parseArtistObjects(json).mapNotNull { o ->
            val id = o.longOrNull("id")?.toString() ?: return@mapNotNull null
            val name = o.stringOrNull("name") ?: return@mapNotNull null
            ArtistResult(id, name, o.stringOrNull("picture_medium") ?: o.stringOrNull("picture_small"))
        }

    private fun parseTracks(json: JsonObject): List<RecommendedTrack> {
        val data = json.getAsJsonArray("data") ?: return emptyList()
        return data.mapNotNull { element ->
            val o = runCatching { element.asJsonObject }.getOrNull() ?: return@mapNotNull null
            val title = o.stringOrNull("title") ?: return@mapNotNull null
            val artist = o.getAsJsonObject("artist")?.stringOrNull("name").orEmpty()
            val album = o.getAsJsonObject("album")
            val cover = album?.stringOrNull("cover_medium") ?: album?.stringOrNull("cover_small")
            RecommendedTrack(
                title = title,
                artist = artist,
                durationMs = (o.longOrNull("duration") ?: 0L) * 1000L,
                coverUrl = cover,
                deezerId = o.longOrNull("id")?.toString()
            )
        }
    }

    private fun comparable(text: String): String =
        text.lowercase().replace(Regex("""[^a-z0-9]"""), "")

    private fun getJson(url: String): JsonObject {
        val text = httpGet(url)
        val json = JsonParser.parseString(text).asJsonObject
        if (json.get("error") != null && !json.get("error").isJsonNull) {
            val errorObj = runCatching { json.getAsJsonObject("error") }.getOrNull()
            val message = errorObj?.stringOrNull("message") ?: "Deezer-Anfrage fehlgeschlagen."
            throw IllegalStateException("Deezer: $message")
        }
        return json
    }

    private fun httpGet(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { it.bufferedReader(Charsets.UTF_8).readText() } ?: ""
            if (code !in 200..299) throw IllegalStateException("Deezer antwortete mit HTTP $code.")
            text
        } finally {
            connection.disconnect()
        }
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        get(key)?.takeIf { !it.isJsonNull }?.let { runCatching { it.asString }.getOrNull() }

    private fun JsonObject.longOrNull(key: String): Long? =
        get(key)?.takeIf { !it.isJsonNull }?.let { runCatching { it.asLong }.getOrNull() }
}
