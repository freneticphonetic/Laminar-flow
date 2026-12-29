package com.example.engine

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Pure Kotlin JSON path query helper supporting dot notation, array indices,
 * `.length`, and `$` root prefix (e.g. `user.name`, `items[0].title`, `items.length`).
 */
object JsonPathHelper {

  fun query(rawJson: String, path: String): String {
    val trimmedJson = rawJson.trim()
    if (trimmedJson.isEmpty()) return ""
    val cleanPath = path.trim().removePrefix("$").removePrefix(".")
    if (cleanPath.isEmpty()) return trimmedJson

    return runCatching {
      var current: Any? = JSONTokener(trimmedJson).nextValue()
      val segments = parseSegments(cleanPath)
      for (seg in segments) {
        if (current == null || current === JSONObject.NULL) return ""
        current = when (seg) {
          is Segment.Key -> {
            when (current) {
              is JSONObject -> {
                if (current.has(seg.name)) current.get(seg.name)
                else {
                  val ciKey = current.keys().asSequence().firstOrNull { it.equals(seg.name, ignoreCase = true) }
                  if (ciKey != null) current.get(ciKey) else null
                }
              }
              is JSONArray -> {
                if (seg.name.equals("length", ignoreCase = true) || seg.name.equals("size", ignoreCase = true)) {
                  current.length()
                } else {
                  seg.name.toIntOrNull()?.let { idx -> if (idx in 0 until current.length()) current.get(idx) else null }
                }
              }
              else -> null
            }
          }
          is Segment.Index -> {
            if (current is JSONArray && seg.index in 0 until current.length()) current.get(seg.index)
            else null
          }
        }
      }
      when (current) {
        null, JSONObject.NULL -> ""
        is Double -> java.math.BigDecimal.valueOf(current).stripTrailingZeros().toPlainString()
        else -> current.toString()
      }
    }.getOrDefault("")
  }

  /** Returns the number of elements in a JSON array, keys in a JSON object, or 0 otherwise. */
  fun count(rawJson: String): Int {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return 0
    return runCatching {
      when (val v = JSONTokener(trimmed).nextValue()) {
        is JSONArray -> v.length()
        is JSONObject -> v.length()
        else -> 0
      }
    }.getOrDefault(0)
  }

  /** Extracts top-level keys or array item preview paths for visual data-binding pickers. */
  fun discoverPaths(rawJson: String, maxDepth: Int = 3, maxPaths: Int = 40): List<String> {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return emptyList()
    val out = mutableListOf<String>()
    fun walk(node: Any?, prefix: String, depth: Int) {
      if (out.size >= maxPaths || depth > maxDepth || node == null || node === JSONObject.NULL) return
      when (node) {
        is JSONObject -> {
          val keys = node.keys()
          while (keys.hasNext() && out.size < maxPaths) {
            val k = keys.next()
            val p = if (prefix.isEmpty()) k else "$prefix.$k"
            val v = node.opt(k)
            if (v is JSONObject || v is JSONArray) {
              out += p
              walk(v, p, depth + 1)
            } else {
              out += p
            }
          }
        }
        is JSONArray -> {
          if (prefix.isNotEmpty()) out += "$prefix.length"
          if (node.length() > 0 && out.size < maxPaths) {
            val p = "$prefix[0]"
            val first = node.opt(0)
            if (first is JSONObject || first is JSONArray) {
              walk(first, p, depth + 1)
            } else {
              out += p
            }
          }
        }
      }
    }
    runCatching { walk(JSONTokener(trimmed).nextValue(), "", 0) }
    return out.distinct().take(maxPaths)
  }

  /** Parses key-value pairs from either JSON object text (`{"a":"b"}`) or `k=v; k2=v2` / newline format. */
  fun parseKeyValues(raw: String): Map<String, String> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return emptyMap()
    if (trimmed.startsWith("{")) {
      return runCatching {
        val obj = JSONObject(trimmed)
        obj.keys().asSequence().associateWith { obj.opt(it)?.toString().orEmpty() }
      }.getOrDefault(emptyMap())
    }
    val out = linkedMapOf<String, String>()
    trimmed.split(Regex("[\n;]")).forEach { entry ->
      val idx = entry.indexOfAny(charArrayOf(':', '='))
      if (idx > 0) {
        val k = entry.substring(0, idx).trim()
        val v = entry.substring(idx + 1).trim()
        if (k.isNotEmpty()) out[k] = v
      }
    }
    return out
  }

  private sealed class Segment {
    data class Key(val name: String) : Segment()
    data class Index(val index: Int) : Segment()
  }

  private fun parseSegments(path: String): List<Segment> {
    val out = mutableListOf<Segment>()
    var i = 0
    val buf = StringBuilder()
    fun flushKey() {
      val s = buf.toString().trim()
      buf.clear()
      if (s.isNotEmpty()) out += Segment.Key(s)
    }
    while (i < path.length) {
      when (val c = path[i]) {
        '.' -> {
          flushKey()
          i++
        }
        '[' -> {
          flushKey()
          val end = path.indexOf(']', i + 1)
          if (end < 0) break
          val idxStr = path.substring(i + 1, end).trim().trim('"', '\'')
          val idx = idxStr.toIntOrNull()
          if (idx != null) out += Segment.Index(idx) else if (idxStr.isNotEmpty()) out += Segment.Key(idxStr)
          i = end + 1
        }
        else -> {
          buf.append(c)
          i++
        }
      }
    }
    flushKey()
    return out
  }
}
