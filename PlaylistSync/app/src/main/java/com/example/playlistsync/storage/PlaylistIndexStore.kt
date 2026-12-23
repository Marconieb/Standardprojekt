package com.example.playlistsync.storage

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import com.example.playlistsync.model.PlaylistIndex
import com.google.gson.GsonBuilder

object PlaylistIndexStore {

    private const val INDEX_FILENAME = "playlist_index.json"
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun load(context: Context, folder: DocumentFile): PlaylistIndex? {
        val text = StorageManager.readTextFile(context, folder, INDEX_FILENAME) ?: return null
        return try {
            gson.fromJson(text, PlaylistIndex::class.java)
        } catch (e: Exception) {
            null
        }
    }

    fun save(context: Context, folder: DocumentFile, index: PlaylistIndex) {
        val json = gson.toJson(index)
        StorageManager.writeTextFile(context, folder, INDEX_FILENAME, json, "application/json")
    }
}
