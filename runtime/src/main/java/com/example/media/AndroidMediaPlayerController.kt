package com.example.media

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import com.example.engine.MediaTrack

/**
 * Local-first Android MediaPlayer wrapper shared by Workshop Live Runner and standalone exported
 * APKs. Supports both local content URIs and remote HTTP(S) URLs and degrades safely when audio
 * hardware or codecs are unavailable.
 */
class AndroidMediaPlayerController(
  private val context: Context,
  private val onStateUpdate: (objectId: String, isPlaying: Boolean, positionMs: Long, durationMs: Long, title: String?, artist: String?, trackIndex: Int?) -> Unit,
  private val onError: (objectId: String, message: String) -> Unit,
) {
  private val players = mutableMapOf<String, MediaPlayer>()
  private val volumes = mutableMapOf<String, Float>()
  private val loadedUrls = mutableMapOf<String, String>()

  fun handleCommand(
    objectId: String,
    command: String,
    value: String,
    extra: String,
    loop: Boolean = false,
    currentVolume: Float = 0.8f,
    tracks: List<MediaTrack> = emptyList(),
    trackIndex: Int = 0,
  ) {
    volumes.putIfAbsent(objectId, currentVolume.coerceIn(0f, 1f))
    when (command) {
      "load", "next", "prev" -> {
        val url = value.trim()
        if (url.isBlank()) return
        loadInternal(objectId, url, extra.ifBlank { null }, loop, autoplay = command != "load", trackIndex = trackIndex)
      }
      "play" -> {
        val p = players[objectId]
        if (p == null) {
          val url = value.ifBlank { tracks.getOrNull(trackIndex)?.uri.orEmpty() }
          if (url.isNotBlank()) loadInternal(objectId, url, tracks.getOrNull(trackIndex)?.title, loop, autoplay = true, trackIndex = trackIndex)
          else onError(objectId, "No media URL or track loaded")
        } else {
          runCatching {
            p.isLooping = loop
            p.start()
            onStateUpdate(objectId, true, p.currentPosition.toLong(), p.duration.toLong().coerceAtLeast(0L), null, null, null)
          }.onFailure { onError(objectId, it.message ?: "Playback failed") }
        }
      }
      "pause" -> {
        players[objectId]?.let { p ->
          runCatching {
            if (p.isPlaying) p.pause()
            onStateUpdate(objectId, false, p.currentPosition.toLong(), p.duration.toLong().coerceAtLeast(0L), null, null, null)
          }
        }
      }
      "stop" -> {
        players[objectId]?.let { p ->
          runCatching {
            if (p.isPlaying) p.pause()
            p.seekTo(0)
            onStateUpdate(objectId, false, 0L, p.duration.toLong().coerceAtLeast(0L), null, null, null)
          }
        }
      }
      "seek" -> {
        val targetMs = value.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        players[objectId]?.let { p ->
          runCatching {
            p.seekTo(targetMs.toInt())
            onStateUpdate(objectId, p.isPlaying, targetMs, p.duration.toLong().coerceAtLeast(0L), null, null, null)
          }
        }
      }
      "volume" -> {
        val vol = value.toFloatOrNull()?.coerceIn(0f, 1f) ?: 0.8f
        volumes[objectId] = vol
        players[objectId]?.let { p -> runCatching { p.setVolume(vol, vol) } }
      }
    }
  }

  private fun loadInternal(objectId: String, url: String, title: String?, loop: Boolean, autoplay: Boolean, trackIndex: Int?) {
    if (loadedUrls[objectId] == url && players[objectId] != null) {
      if (autoplay) runCatching { players[objectId]?.start() }
      return
    }
    release(objectId)
    runCatching {
      val mp = MediaPlayer().apply {
        isLooping = loop
        val vol = volumes[objectId] ?: 0.8f
        setVolume(vol, vol)
        if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
          setDataSource(url)
        } else {
          setDataSource(context, Uri.parse(url))
        }
        setOnPreparedListener { ready ->
          val dur = ready.duration.toLong().coerceAtLeast(0L)
          if (autoplay) ready.start()
          onStateUpdate(objectId, autoplay, 0L, dur, title, null, trackIndex)
        }
        setOnCompletionListener { finished ->
          if (!finished.isLooping) {
            onStateUpdate(objectId, false, finished.duration.toLong().coerceAtLeast(0L), finished.duration.toLong().coerceAtLeast(0L), null, null, null)
          }
        }
        setOnErrorListener { _, what, extra ->
          Log.w("WorkshopMedia", "MediaPlayer error what=$what extra=$extra")
          onError(objectId, "Media error ($what)")
          true
        }
        prepareAsync()
      }
      players[objectId] = mp
      loadedUrls[objectId] = url
    }.onFailure { e ->
      onError(objectId, e.message ?: "Unable to load media")
    }
  }

  fun pollPositions() {
    players.forEach { (id, mp) ->
      runCatching {
        if (mp.isPlaying) {
          onStateUpdate(id, true, mp.currentPosition.toLong(), mp.duration.toLong().coerceAtLeast(0L), null, null, null)
        }
      }
    }
  }

  fun release(objectId: String) {
    players.remove(objectId)?.let { runCatching { it.release() } }
    loadedUrls.remove(objectId)
  }

  fun releaseAll() {
    players.values.forEach { runCatching { it.release() } }
    players.clear()
    loadedUrls.clear()
  }
}
