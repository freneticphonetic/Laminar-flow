package com.example.engine

import org.json.JSONArray
import org.json.JSONObject

/**
 * Compact pixel sprite representation supporting multiple animation frames so users
 * can paint, edit, duplicate, and animate sprites directly inside Workshop.
 * Colors are stored as hex strings (`#RRGGBB` or `#AARRGGBB`) or empty string for transparent.
 */
data class PixelSprite(
  val width: Int = 8,
  val height: Int = 8,
  val frames: List<List<String>> = listOf(List(64) { "" }),
) {
  fun frameAt(index: Int): List<String> {
    if (frames.isEmpty()) return List(width * height) { "" }
    val safe = ((index % frames.size) + frames.size) % frames.size
    return frames[safe]
  }

  fun withPixel(frameIndex: Int, x: Int, y: Int, color: String): PixelSprite {
    if (x !in 0 until width || y !in 0 until height || frames.isEmpty()) return this
    val fi = frameIndex.coerceIn(0, frames.lastIndex)
    val idx = y * width + x
    val nextFrames = frames.mapIndexed { i, frame ->
      if (i != fi) frame
      else frame.toMutableList().apply {
        while (size < width * height) add("")
        this[idx] = color
      }
    }
    return copy(frames = nextFrames)
  }

  fun addFrame(duplicateFrom: Int? = null): PixelSprite {
    if (frames.size >= 16) return this
    val newFrame = if (duplicateFrom != null && duplicateFrom in frames.indices) frames[duplicateFrom].toList() else List(width * height) { "" }
    return copy(frames = frames + listOf(newFrame))
  }

  fun removeFrame(index: Int): PixelSprite {
    if (frames.size <= 1 || index !in frames.indices) return this
    return copy(frames = frames.filterIndexed { i, _ -> i != index })
  }

  fun clearFrame(index: Int): PixelSprite {
    if (index !in frames.indices) return this
    return copy(frames = frames.mapIndexed { i, f -> if (i == index) List(width * height) { "" } else f })
  }

  fun encode(): String =
    JSONObject()
      .put("w", width)
      .put("h", height)
      .put(
        "frames",
        JSONArray().apply {
          frames.forEach { frame ->
            put(JSONArray().apply { frame.forEach { put(it) } })
          }
        },
      )
      .toString()

  companion object {
    const val DEFAULT_SIZE = 8

    fun decode(raw: String): PixelSprite? {
      val trimmed = raw.trim()
      if (trimmed.isEmpty() || !trimmed.startsWith("{")) return null
      return runCatching {
        val o = JSONObject(trimmed)
        val w = o.optInt("w", DEFAULT_SIZE).coerceIn(2, 24)
        val h = o.optInt("h", DEFAULT_SIZE).coerceIn(2, 24)
        val arr = o.optJSONArray("frames") ?: return null
        val total = w * h
        val frames = List(arr.length().coerceIn(1, 16)) { fi ->
          val fArr = arr.optJSONArray(fi) ?: JSONArray()
          List(total) { pi -> fArr.optString(pi, "") }
        }
        PixelSprite(w, h, frames)
      }.getOrNull()
    }

    fun sampleStar(color: String = "#FBBF24"): PixelSprite {
      val pattern = listOf(
        "...##...",
        "...##...",
        ".######.",
        "..####..",
        ".##..##.",
        "#......#",
        "........",
        "........",
      )
      val pixels = pattern.flatMap { row -> row.map { if (it == '#') color else "" } }
      return PixelSprite(8, 8, listOf(pixels))
    }
  }
}
