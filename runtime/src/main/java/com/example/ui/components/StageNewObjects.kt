package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.MediaPlaylistCodec
import com.example.engine.PixelSprite
import com.example.engine.WorkshopObject
import com.example.ui.screens.PixelSpriteCanvas
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WorkshopBorder
import com.example.ui.theme.WorkshopCard
import com.example.ui.theme.WorkshopCardElevated
import com.example.ui.theme.WorkshopCoral
import com.example.ui.theme.WorkshopMint
import com.example.ui.theme.WorkshopTextPrimary
import com.example.ui.theme.WorkshopTextSecondary

/** Callbacks wired in Live Runner for composable hardware/network/media primitives. */
data class RuntimeObjectCallbacks(
  val onMediaCommand: (objectId: String, command: String, value: String) -> Unit = { _, _, _ -> },
  val onHttpTrigger: (objectId: String) -> Unit = {},
  val onPickFile: (objectId: String) -> Unit = {},
  val onExportFile: (objectId: String) -> Unit = {},
  val onTouchPad: (objectId: String, dx: Double, dy: Double, direction: String, active: Boolean) -> Unit = { _, _, _, _, _ -> },
  val onTimerToggle: (objectId: String, running: Boolean) -> Unit = { _, _ -> },
  val onDrawingQuickAction: (objectId: String, command: String, value: String) -> Unit = { _, _, _ -> },
)

@Composable
internal fun MediaPlayerStageView(
  obj: WorkshopObject,
  accentColor: Color,
  isEditMode: Boolean,
  onSelect: () -> Unit,
  callbacks: RuntimeObjectCallbacks,
) {
  val title = obj.properties["title"]?.asString().orEmpty().ifBlank { obj.name }
  val artist = obj.properties["artist"]?.asString().orEmpty()
  val isPlaying = obj.properties["isPlaying"]?.asBoolean() ?: false
  val posMs = (obj.properties["positionMs"]?.asDouble(0.0) ?: 0.0).toLong().coerceAtLeast(0L)
  val durMs = (obj.properties["durationMs"]?.asDouble(0.0) ?: 0.0).toLong().coerceAtLeast(0L)
  val volume = (obj.properties["volume"]?.asDouble(0.8) ?: 0.8).toFloat().coerceIn(0f, 1f)
  val tracks = remember(obj.properties["playlist"]) {
    MediaPlaylistCodec.decode(obj.properties["playlist"]?.asString().orEmpty())
  }
  val trackIdx = (obj.properties["trackIndex"]?.asDouble(0.0) ?: 0.0).toInt()
  val subtitle = when {
    artist.isNotBlank() -> artist
    tracks.isNotEmpty() -> "Track ${(trackIdx % tracks.size) + 1} of ${tracks.size}"
    obj.properties["url"]?.asString().orEmpty().isNotBlank() -> obj.properties["url"]!!.asString().substringAfterLast('/')
    else -> "Add URL or local track in Properties"
  }

  Surface(
    modifier = Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() },
    color = WorkshopCard,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, WorkshopBorder),
  ) {
    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(modifier = Modifier.weight(1f)) {
          Text(title, style = MaterialTheme.typography.titleSmall, color = WorkshopTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(subtitle, style = MaterialTheme.typography.labelSmall, color = accentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
          "${MediaPlaylistCodec.formatMs(posMs)} / ${MediaPlaylistCodec.formatMs(durMs)}",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
          color = WorkshopTextSecondary,
        )
      }

      // Seek bar
      Slider(
        value = if (durMs > 0L) (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f,
        onValueChange = { frac ->
          if (!isEditMode && durMs > 0L) callbacks.onMediaCommand(obj.id, "seek", (frac * durMs).toLong().toString())
        },
        colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor),
        modifier = Modifier.fillMaxWidth().height(26.dp),
      )

      // Transport controls + volume
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = { if (isEditMode) onSelect() else callbacks.onMediaCommand(obj.id, "prev", "") }, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Outlined.SkipPrevious, "Previous track", tint = WorkshopTextPrimary)
          }
          Surface(
            shape = CircleShape,
            color = accentColor,
            modifier = Modifier.size(42.dp).clickable {
              if (isEditMode) onSelect() else callbacks.onMediaCommand(obj.id, if (isPlaying) "pause" else "play", "")
            },
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                if (isPlaying) "Pause" else "Play",
                tint = Color(0xFF100B1B),
              )
            }
          }
          IconButton(onClick = { if (isEditMode) onSelect() else callbacks.onMediaCommand(obj.id, "stop", "") }, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Outlined.Stop, "Stop", tint = WorkshopTextSecondary)
          }
          IconButton(onClick = { if (isEditMode) onSelect() else callbacks.onMediaCommand(obj.id, "next", "") }, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Outlined.SkipNext, "Next track", tint = WorkshopTextPrimary)
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.width(108.dp)) {
          Icon(Icons.Outlined.VolumeUp, "Volume", tint = WorkshopTextSecondary, modifier = Modifier.size(16.dp))
          Slider(
            value = volume,
            onValueChange = { if (!isEditMode) callbacks.onMediaCommand(obj.id, "volume", it.toString()) },
            colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor),
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
internal fun ImageStageView(
  obj: WorkshopObject,
  accentColor: Color,
  isEditMode: Boolean,
  onSelect: () -> Unit,
  onTapInRun: () -> Unit,
) {
  val source = obj.properties["source"]?.asString().orEmpty()
  val pixelRaw = obj.properties["pixelArt"]?.asString().orEmpty()
  val frameIdx = (obj.properties["frameIndex"]?.asDouble(0.0) ?: 0.0).toInt()
  val opacity = (obj.properties["opacity"]?.asDouble(1.0) ?: 1.0).toFloat().coerceIn(0.05f, 1f)
  val fit = obj.properties["fit"]?.asString().orEmpty().lowercase()
  val bitmap = remember(source) { decodeDataUriBitmap(source) }
  val sprite = remember(pixelRaw) { PixelSprite.decode(pixelRaw) }

  Surface(
    modifier = Modifier.fillMaxSize().alpha(opacity).clickable { if (isEditMode) onSelect() else onTapInRun() },
    color = if (bitmap != null || sprite != null) Color.Transparent else WorkshopCardElevated,
    shape = RoundedCornerShape(12.dp),
    border = if (isEditMode || (bitmap == null && sprite == null)) BorderStroke(1.dp, WorkshopBorder) else null,
  ) {
    when {
      sprite != null -> PixelSpriteCanvas(sprite, frameIdx, Modifier.fillMaxSize().padding(2.dp))
      bitmap != null -> Image(
        bitmap = bitmap,
        contentDescription = obj.name,
        contentScale = if (fit == "fill" || fit == "crop") ContentScale.Crop else ContentScale.Fit,
        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
      )
      else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(Icons.Outlined.Description, null, tint = accentColor)
          Text(obj.name, style = MaterialTheme.typography.labelSmall, color = WorkshopTextSecondary)
        }
      }
    }
  }
}

@Composable
internal fun HttpClientStageView(
  obj: WorkshopObject,
  accentColor: Color,
  isEditMode: Boolean,
  onSelect: () -> Unit,
  callbacks: RuntimeObjectCallbacks,
) {
  val method = obj.properties["method"]?.asString().orEmpty().ifBlank { "GET" }
  val url = obj.properties["url"]?.asString().orEmpty()
  val status = (obj.properties["status"]?.asDouble(0.0) ?: 0.0).toInt()
  val response = obj.properties["response"]?.asString().orEmpty()
  val error = obj.properties["error"]?.asString().orEmpty()
  val isLoading = obj.properties["isLoading"]?.asBoolean() ?: false

  Surface(
    modifier = Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() },
    color = WorkshopCard,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, WorkshopBorder),
  ) {
    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Surface(color = accentColor.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
            Text(method, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily), color = accentColor, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
          }
          Spacer(Modifier.width(6.dp))
          Text(url.ifBlank { obj.name }, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (status > 0) {
          Text(
            status.toString(),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = if (status in 200..299) WorkshopMint else WorkshopCoral,
          )
        }
      }
      if (isLoading) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = accentColor)
      } else {
        Text(
          text = when {
            error.isNotBlank() -> error
            response.isNotBlank() -> response.replace('\n', ' ').take(100)
            else -> "Ready — tap Send or trigger from a rule"
          },
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
          color = if (error.isNotBlank()) WorkshopCoral else WorkshopTextSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Button(
          onClick = { if (isEditMode) onSelect() else callbacks.onHttpTrigger(obj.id) },
          enabled = isEditMode || (!isLoading && url.isNotBlank()),
          colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color(0xFF100B1B)),
          modifier = Modifier.height(34.dp),
        ) {
          Icon(Icons.Outlined.CloudDownload, null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Send", style = MaterialTheme.typography.labelMedium)
        }
      }
    }
  }
}

@Composable
internal fun FileStoreStageView(
  obj: WorkshopObject,
  accentColor: Color,
  isEditMode: Boolean,
  onSelect: () -> Unit,
  callbacks: RuntimeObjectCallbacks,
) {
  val fileName = obj.properties["fileName"]?.asString().orEmpty()
  val fileSize = (obj.properties["fileSize"]?.asDouble(0.0) ?: 0.0).toLong()
  val content = obj.properties["content"]?.asString().orEmpty()

  Surface(
    modifier = Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() },
    color = WorkshopCard,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, WorkshopBorder),
  ) {
    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Outlined.FolderOpen, null, tint = accentColor, modifier = Modifier.size(18.dp))
        Text(fileName.ifBlank { obj.name }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (fileSize > 0L) Text("${(fileSize / 1024L).coerceAtLeast(1L)} KB", style = MaterialTheme.typography.labelSmall, color = WorkshopTextSecondary)
      }
      Text(
        content.ifBlank { "Use SAF to pick or export files safely." }.replace('\n', ' ').take(90),
        style = MaterialTheme.typography.labelSmall,
        color = WorkshopTextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { if (isEditMode) onSelect() else callbacks.onPickFile(obj.id) }, modifier = Modifier.weight(1f).height(34.dp)) {
          Text("Open", style = MaterialTheme.typography.labelMedium)
        }
        OutlinedButton(onClick = { if (isEditMode) onSelect() else callbacks.onExportFile(obj.id) }, modifier = Modifier.weight(1f).height(34.dp)) {
          Text("Export", style = MaterialTheme.typography.labelMedium)
        }
      }
    }
  }
}

@Composable
internal fun TimerStageView(
  obj: WorkshopObject,
  accentColor: Color,
  isEditMode: Boolean,
  onSelect: () -> Unit,
  callbacks: RuntimeObjectCallbacks,
) {
  val label = obj.properties["label"]?.asString().orEmpty().ifBlank { obj.name }
  val intervalMs = (obj.properties["intervalMs"]?.asDouble(1000.0) ?: 1000.0).toLong()
  val ticks = (obj.properties["ticks"]?.asDouble(0.0) ?: 0.0).toInt()
  val running = obj.properties["running"]?.asBoolean() ?: false

  Surface(
    modifier = Modifier.fillMaxSize().clickable {
      if (isEditMode) onSelect() else callbacks.onTimerToggle(obj.id, !running)
    },
    color = accentColor.copy(alpha = if (running) 0.2f else 0.12f),
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, accentColor.copy(alpha = if (running) 0.8f else 0.45f)),
  ) {
    Row(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
        Icon(Icons.Outlined.Timer, null, tint = accentColor, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Column {
          Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text("${intervalMs}ms · ${if (running) "Running" else "Paused"}", style = MaterialTheme.typography.labelSmall, color = WorkshopTextSecondary)
        }
      }
      Text(ticks.toString(), style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily), color = accentColor)
    }
  }
}

@Composable
internal fun TouchPadStageView(
  obj: WorkshopObject,
  accentColor: Color,
  isEditMode: Boolean,
  onSelect: () -> Unit,
  onTapInRun: () -> Unit,
  callbacks: RuntimeObjectCallbacks,
) {
  val actionLabel = obj.properties["actionLabel"]?.asString().orEmpty().ifBlank { "A" }
  Surface(
    modifier = Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() },
    color = WorkshopCard.copy(alpha = 0.85f),
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, WorkshopBorder),
  ) {
    Row(modifier = Modifier.fillMaxSize().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
      // D-Pad cross
      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Surface(
          shape = CircleShape,
          color = WorkshopCardElevated,
          modifier = Modifier.size(34.dp).clickable {
            if (isEditMode) onSelect() else callbacks.onTouchPad(obj.id, 0.0, -1.0, "up", true)
          },
        ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.KeyboardArrowUp, "Up", tint = accentColor) } }
        Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
          Surface(
            shape = CircleShape,
            color = WorkshopCardElevated,
            modifier = Modifier.size(34.dp).clickable {
              if (isEditMode) onSelect() else callbacks.onTouchPad(obj.id, -1.0, 0.0, "left", true)
            },
          ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Left", tint = accentColor) } }
          Surface(
            shape = CircleShape,
            color = WorkshopCardElevated,
            modifier = Modifier.size(34.dp).clickable {
              if (isEditMode) onSelect() else callbacks.onTouchPad(obj.id, 1.0, 0.0, "right", true)
            },
          ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Right", tint = accentColor) } }
        }
        Surface(
          shape = CircleShape,
          color = WorkshopCardElevated,
          modifier = Modifier.size(34.dp).clickable {
            if (isEditMode) onSelect() else callbacks.onTouchPad(obj.id, 0.0, 1.0, "down", true)
          },
        ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.KeyboardArrowDown, "Down", tint = accentColor) } }
      }

      // Primary action button
      Surface(
        shape = CircleShape,
        color = accentColor,
        modifier = Modifier.size(54.dp).clickable { if (isEditMode) onSelect() else onTapInRun() },
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(actionLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF100B1B))
        }
      }
    }
  }
}

internal fun decodeDataUriBitmap(source: String): androidx.compose.ui.graphics.ImageBitmap? {
  val trimmed = source.trim()
  if (trimmed.isEmpty()) return null
  return runCatching {
    val b64 = if (trimmed.contains("base64,")) trimmed.substringAfter("base64,") else trimmed
    val bytes = Base64.decode(b64, Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
  }.getOrNull()
}
