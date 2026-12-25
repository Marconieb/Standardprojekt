package com.example.playlistsync.deezer

import com.example.playlistsync.model.PlaylistLinkParser
import com.example.playlistsync.model.PlaylistRef
import com.example.playlistsync.model.PlaylistSource
import com.example.playlistsync.model.RemoteTrack
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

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
        var url: String? = "$API/playlist/$playlistId"
        var name = playlistId
        var cover: String? = null
        var first = true

        while (url != null && tracks.size < 5_000) {
            val json = getJson(url)
            if (first) {
                name = json.stringOrNull("title") ?: playlistId
                cover = json.stringOrNull("picture_xl") ?: json.stringOrNull("picture_medium")
                first = false
            }
            val tracksObj = json.getAsJsonObject("tracks")
            tracksObj?.getAsJsonArray("data")?.forEach { element ->
                val o = runCatching { element.asJsonObject }.getOrNull() ?: return@forEach
                val id = o.longOrNull("id")?.toString() ?: return@forEach
                val title = o.stringOrNull("title") ?: return@forEach
                val artist = o.getAsJsonObject("artist")?.stringOrNull("name").orEmpty()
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
        require(url.startsWith("https://")) { "Nur HTTPS erlaubt: $url" }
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
