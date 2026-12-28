package com.example.playlistsync.storage

import android.content.Context
import com.example.playlistsync.model.AudioFormat
import com.example.playlistsync.model.DownloadQueueItem
import com.example.playlistsync.model.DownloadState
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File

/** Reiner JSON-Codec fuer die persistente Download-Warteschlange. */
object DownloadQueueCodec {

    private val gson = GsonBuilder().disableHtmlEscaping().create()

    fun encode(items: List<DownloadQueueItem>): String {
        val array = JsonArray()
        items.forEach { item ->
            val o = JsonObject()
            o.addProperty("id", item.id)
            o.addProperty("videoId", item.videoId)
            o.addProperty("title", item.title)
            o.addProperty("artist", item.artist)
            o.addProperty("durationMs", item.durationMs)
            o.addProperty("url", item.url)
            item.channel?.let { o.addProperty("channel", it) }
            o.addProperty("format", item.format.name)
            item.targetPlaylistId?.let { o.addProperty("targetPlaylistId", it) }
            item.newPlaylistName?.let { o.addProperty("newPlaylistName", it) }
            o.addProperty("state", item.state.name)
            item.error?.let { o.addProperty("error", it) }
            o.addProperty("progress", item.progress.toDouble())
            array.add(o)
        }
        return gson.toJson(array)
    }

    fun decode(json: String): List<DownloadQueueItem> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val parsed = JsonParser.parseString(json)
            if (!parsed.isJsonArray) return emptyList()
            parsed.asJsonArray.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                val o = element.asJsonObject
                val id = o.str("id")?.trim().orEmpty()
                val videoId = o.str("videoId")?.trim().orEmpty()
                val title = o.str("title")?.trim().orEmpty()
                if (id.isEmpty() || videoId.isEmpty() || title.isEmpty()) return@mapNotNull null
                val format = AudioFormat.entries.firstOrNull { it.name == o.str("format") }
                    ?: AudioFormat.MP3
                val state = DownloadState.entries.firstOrNull { it.name == o.str("state") }
                    ?: DownloadState.QUEUED
                DownloadQueueItem(
                    id = id,
                    videoId = videoId,
                    title = title,
                    artist = o.str("artist").orEmpty(),
                    durationMs = (o.long("durationMs") ?: 0L).coerceAtLeast(0L),
                    url = o.str("url").orEmpty().ifBlank { "https://www.youtube.com/watch?v=$videoId" },
                    channel = o.str("channel")?.takeIf { it.isNotBlank() },
                    format = format,
                    targetPlaylistId = o.str("targetPlaylistId")?.takeIf { it.isNotBlank() },
                    newPlaylistName = o.str("newPlaylistName")?.takeIf { it.isNotBlank() },
                    state = if (state == DownloadState.RUNNING) DownloadState.QUEUED else state,
                    error = o.str("error")?.takeIf { it.isNotBlank() },
                    progress = (o.double("progress") ?: 0.0).toFloat().coerceIn(0f, 1f)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun JsonObject.str(key: String): String? {
        val value = get(key) ?: return null
        if (value.isJsonNull || !value.isJsonPrimitive) return null
        return runCatching { value.asString }.getOrNull()
    }

    private fun JsonObject.long(key: String): Long? {
        val value = get(key) ?: return null
        if (value.isJsonNull || !value.isJsonPrimitive) return null
        return runCatching { value.asLong }.getOrNull()
    }

    private fun JsonObject.double(key: String): Double? {
        val value = get(key) ?: return null
        if (value.isJsonNull || !value.isJsonPrimitive) return null
        return runCatching { value.asDouble }.getOrNull()
    }
}

/** Persistiert die Download-Warteschlange atomar in `filesDir/download_queue.json`. */
object DownloadQueueStore {

    private const val FILE_NAME = "download_queue.json"
    private const val TEMP_NAME = "download_queue.json.tmp"

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE_NAME)
    private fun tempFile(context: Context) = File(context.applicationContext.filesDir, TEMP_NAME)

    @Synchronized
    fun load(context: Context): List<DownloadQueueItem> {
        val f = file(context)
        if (!f.exists()) return emptyList()
        return DownloadQueueCodec.decode(runCatching { f.readText(Charsets.UTF_8) }.getOrDefault(""))
    }

    @Synchronized
    fun save(context: Context, items: List<DownloadQueueItem>) {
        val tmp = tempFile(context)
        val target = file(context)
        val json = DownloadQueueCodec.encode(items)
        runCatching {
            tmp.writeText(json, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }
}
