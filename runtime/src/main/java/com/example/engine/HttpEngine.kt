package com.example.engine

import android.util.Base64
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

enum class HttpAuthType(val label: String) {
  NONE("None"),
  BEARER("Bearer Token"),
  API_KEY("API Key Header"),
  BASIC("Basic Auth"),
}

data class HttpRequestSpec(
  val targetObjectId: String = "",
  val method: String = "GET",
  val url: String,
  val authType: HttpAuthType = HttpAuthType.NONE,
  val authValue: String = "",
  val authHeaderName: String = "X-API-Key",
  val headers: Map<String, String> = emptyMap(),
  val params: Map<String, String> = emptyMap(),
  val body: String = "",
  val responseVar: String = "",
  val timeoutMs: Int = 12_000,
) {
  fun resolvedUrl(): String {
    val base = url.trim()
    if (params.isEmpty()) return base
    val query = params.entries.joinToString("&") { (k, v) ->
      "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
    }
    val sep = if (base.contains("?")) "&" else "?"
    return "$base$sep$query"
  }

  fun resolvedHeaders(): Map<String, String> {
    val out = linkedMapOf<String, String>()
    out.putAll(headers)
    when (authType) {
      HttpAuthType.BEARER -> if (authValue.isNotBlank()) out["Authorization"] = "Bearer ${authValue.trim()}"
      HttpAuthType.API_KEY -> if (authValue.isNotBlank()) out[authHeaderName.ifBlank { "X-API-Key" }] = authValue.trim()
      HttpAuthType.BASIC -> if (authValue.isNotBlank()) {
        val encoded = Base64.encodeToString(authValue.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        out["Authorization"] = "Basic $encoded"
      }
      HttpAuthType.NONE -> {}
    }
    if (body.isNotBlank() && out.keys.none { it.equals("Content-Type", ignoreCase = true) }) {
      val trimmed = body.trim()
      out["Content-Type"] = if (trimmed.startsWith("{") || trimmed.startsWith("[")) "application/json" else "text/plain; charset=utf-8"
    }
    return out
  }
}

data class HttpResult(
  val statusCode: Int,
  val body: String,
  val headers: Map<String, String> = emptyMap(),
  val error: String? = null,
) {
  val isSuccess: Boolean get() = error == null && statusCode in 200..299
}

interface HttpTransport {
  fun execute(spec: HttpRequestSpec): HttpResult
}

/** Zero-dependency HttpURLConnection transport for user-initiated HTTP/API calls. */
object DefaultHttpTransport : HttpTransport {
  private const val MAX_RESPONSE_BYTES = 512_000

  override fun execute(spec: HttpRequestSpec): HttpResult {
    val urlStr = spec.resolvedUrl()
    if (!urlStr.startsWith("https://", true) && !urlStr.startsWith("http://", true)) {
      return HttpResult(0, "", error = "URL must start with https:// or http://")
    }
    var conn: HttpURLConnection? = null
    return try {
      conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
        requestMethod = spec.method.uppercase().ifBlank { "GET" }
        connectTimeout = spec.timeoutMs.coerceIn(1000, 30_000)
        readTimeout = spec.timeoutMs.coerceIn(1000, 30_000)
        instanceFollowRedirects = true
        spec.resolvedHeaders().forEach { (k, v) -> setRequestProperty(k, v) }
      }
      val methodUpper = spec.method.uppercase()
      if (spec.body.isNotBlank() && methodUpper in setOf("POST", "PUT", "PATCH", "DELETE")) {
        conn.doOutput = true
        conn.outputStream.use { it.write(spec.body.toByteArray(Charsets.UTF_8)) }
      }
      val code = conn.responseCode
      val stream = if (code in 200..399) conn.inputStream else conn.errorStream
      val text = stream?.let { s ->
        BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { reader ->
          val sb = StringBuilder()
          val buf = CharArray(4096)
          var total = 0
          while (true) {
            val n = reader.read(buf)
            if (n <= 0) break
            val take = minOf(n, MAX_RESPONSE_BYTES - total)
            sb.append(buf, 0, take)
            total += take
            if (total >= MAX_RESPONSE_BYTES) break
          }
          sb.toString()
        }
      }.orEmpty()
      val respHeaders = conn.headerFields.orEmpty()
        .filterKeys { it != null }
        .mapKeys { it.key!! }
        .mapValues { it.value.joinToString(", ") }
      HttpResult(statusCode = code, body = text, headers = respHeaders)
    } catch (e: Exception) {
      HttpResult(statusCode = 0, body = "", error = e.message ?: e.javaClass.simpleName)
    } finally {
      conn?.disconnect()
    }
  }
}
