package com.example.playlistsync.player

import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi

/**
 * Praesentiert die komplette Warteschlange in der MediaSession-Timeline,
 * waehrend die eigentliche Wiedergabe weiterhin ueber das eine laufende
 * MediaItem des Basis-Players laeuft (Crossfade- und Queue-Logik liegen im
 * PlaybackController). Android Auto und Bluetooth sehen so die volle
 * Warteschlange und koennen darin springen.
 */
@UnstableApi
class QueueSessionPlayer(
    base: Player,
    private val items: List<MediaItem>,
    private val currentIndex: Int,
    private val currentDurationMs: () -> Long,
    private val onNext: () -> Unit,
    private val onPrevious: () -> Unit,
    private val onJump: (Int, Long) -> Unit
) : ForwardingPlayer(base) {

    private val queueTimeline: Timeline =
        if (items.isEmpty()) base.currentTimeline
        else QueueTimeline(items, currentIndex, currentDurationMs)

    private val safeIndex: Int
        get() = currentIndex.coerceIn(0, maxOf(0, items.lastIndex))

    override fun getCurrentTimeline(): Timeline = queueTimeline

    override fun getCurrentMediaItemIndex(): Int =
        if (items.isEmpty()) super.getCurrentMediaItemIndex() else safeIndex

    override fun getCurrentPeriodIndex(): Int = getCurrentMediaItemIndex()

    override fun getCurrentWindowIndex(): Int = getCurrentMediaItemIndex()

    override fun getMediaItemCount(): Int =
        if (items.isEmpty()) super.getMediaItemCount() else items.size

    override fun getMediaItemAt(index: Int): MediaItem =
        if (items.isEmpty()) super.getMediaItemAt(index) else items[index]

    override fun getCurrentMediaItem(): MediaItem? =
        if (items.isEmpty()) super.getCurrentMediaItem() else items.getOrNull(safeIndex)

    override fun getNextMediaItemIndex(): Int {
        if (items.size <= 1) return super.getNextMediaItemIndex()
        return (safeIndex + 1) % items.size
    }

    override fun getNextWindowIndex(): Int = getNextMediaItemIndex()

    override fun getPreviousMediaItemIndex(): Int {
        if (items.size <= 1) return super.getPreviousMediaItemIndex()
        return (safeIndex - 1 + items.size) % items.size
    }

    override fun getPreviousWindowIndex(): Int = getPreviousMediaItemIndex()

    override fun hasNextMediaItem(): Boolean = items.size > 1 || super.hasNextMediaItem()

    override fun hasPreviousMediaItem(): Boolean = items.size > 1 || super.hasPreviousMediaItem()

    override fun getAvailableCommands(): Player.Commands {
        val commands = super.getAvailableCommands()
        if (items.size <= 1) return commands
        return commands.buildUpon()
            .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_NEXT)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
            .add(Player.COMMAND_SEEK_TO_MEDIA_ITEM)
            .build()
    }

    override fun seekToNextMediaItem() {
        if (items.size > 1) onNext() else super.seekToNextMediaItem()
    }

    override fun seekToNext() {
        if (items.size > 1) onNext() else super.seekToNext()
    }

    override fun seekToPreviousMediaItem() {
        if (items.size > 1) onPrevious() else super.seekToPreviousMediaItem()
    }

    override fun seekToPrevious() {
        if (items.size > 1) onPrevious() else super.seekToPrevious()
    }

    override fun seekToDefaultPosition() {
        if (items.isNotEmpty()) onJump(safeIndex, 0L) else super.seekToDefaultPosition()
    }

    override fun seekToDefaultPosition(mediaItemIndex: Int) {
        if (items.isNotEmpty()) onJump(mediaItemIndex, 0L) else super.seekToDefaultPosition(mediaItemIndex)
    }

    override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
        if (items.isNotEmpty()) onJump(mediaItemIndex, positionMs) else super.seekTo(mediaItemIndex, positionMs)
    }

    private class QueueTimeline(
        private val items: List<MediaItem>,
        private val currentIndex: Int,
        private val currentDurationMs: () -> Long
    ) : Timeline() {

        private val safeIndex: Int
            get() = currentIndex.coerceIn(0, maxOf(0, items.lastIndex))

        override fun getWindowCount(): Int = items.size

        override fun getPeriodCount(): Int = items.size

        override fun getIndexOfPeriod(uid: Any): Int =
            (uid as? Int)?.takeIf { it in items.indices } ?: C.INDEX_UNSET

        override fun getUidOfPeriod(periodIndex: Int): Any =
            periodIndex.coerceIn(0, maxOf(0, items.lastIndex))

        override fun getWindow(
            windowIndex: Int,
            window: Window,
            defaultPositionProjectionUs: Long
        ): Window {
            val index = windowIndex.coerceIn(0, maxOf(0, items.lastIndex))
            val item = items.getOrElse(index) { MediaItem.EMPTY }
            val fallbackMs = item.mediaMetadata.durationMs ?: 0L
            val liveMs = if (index == safeIndex) currentDurationMs() else 0L
            val durationMs = if (index == safeIndex && liveMs > 0L) liveMs else fallbackMs
            val durationUs = if (durationMs > 0L) durationMs * 1000L else C.TIME_UNSET
            window.set(
                /* uid= */ index,
                /* mediaItem= */ item,
                /* manifest= */ null,
                /* presentationStartTimeMs= */ C.TIME_UNSET,
                /* windowStartTimeMs= */ C.TIME_UNSET,
                /* elapsedRealtimeEpochOffsetMs= */ C.TIME_UNSET,
                /* isSeekable= */ true,
                /* isDynamic= */ false,
                /* liveConfiguration= */ MediaItem.LiveConfiguration.UNSET,
                /* defaultPositionUs= */ 0L,
                /* durationUs= */ durationUs,
                /* firstPeriodIndex= */ index,
                /* lastPeriodIndex= */ index,
                /* positionInFirstPeriodUs= */ 0L
            )
            return window
        }

        override fun getPeriod(
            periodIndex: Int,
            period: Period,
            forceExplicitInPeriod: Boolean
        ): Period {
            val index = periodIndex.coerceIn(0, maxOf(0, items.lastIndex))
            val item = items.getOrElse(index) { MediaItem.EMPTY }
            val fallbackMs = item.mediaMetadata.durationMs ?: 0L
            val liveMs = if (index == safeIndex) currentDurationMs() else 0L
            val durationMs = if (index == safeIndex && liveMs > 0L) liveMs else fallbackMs
            val durationUs = if (durationMs > 0L) durationMs * 1000L else C.TIME_UNSET
            period.set(index, index, index, durationUs, 0L)
            return period
        }
    }
}
