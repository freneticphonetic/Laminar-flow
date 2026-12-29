package com.example.engine

import org.json.JSONArray
import org.json.JSONObject

data class MediaTrack(
  val id: String = newId("trk"),
  val title: String,
  val artist: String = "",
  val uri: String,
  val durationMs: Long = 0L,
) {
  val isRemote: Boolean
    get() = uri.startsWith("http://", ignoreCase = true) || uri.startsWith("https://", ignoreCase = true)
}

/** Encodes/decodes playlists stored in a MEDIA_PLAYER object's `playlist` text property. */
object MediaPlaylistCodec {
  fun encode(tracks: List<MediaTrack>): String =
    JSONArray().apply {
      tracks.forEach { t ->
        put(
          JSONObject()
            .put("id", t.id)
            .put("title", t.title)
            .put("artist", t.artist)
            .put("uri", t.uri)
            .put("durationMs", t.durationMs)
        )
      }
    }.toString()

  fun decode(raw: String): List<MediaTrack> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return emptyList()
    if (!trimmed.startsWith("[")) {
      // Convenience fallback: allow single URL or newline-separated URLs
      return trimmed.lines().map { it.trim() }.filter { it.isNotEmpty() }.mapIndexed { idx, line ->
        val name = line.substringAfterLast('/').substringBefore('?').ifBlank { "Track ${idx + 1}" }
        MediaTrack(id = "trk_$idx", title = name, uri = line)
      }
    }
    return runCatching {
      val arr = JSONArray(trimmed)
      List(arr.length()) { i ->
        val o = arr.getJSONObject(i)
        MediaTrack(
          id = o.optString("id", "trk_$i"),
          title = o.optString("title", "Track ${i + 1}"),
          artist = o.optString("artist", ""),
          uri = o.optString("uri", ""),
          durationMs = o.optLong("durationMs", 0L),
        )
      }
    }.getOrDefault(emptyList())
  }

  fun formatMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
  }
}
