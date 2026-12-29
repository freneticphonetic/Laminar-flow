package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.engine.PixelSprite
import com.example.ui.theme.WorkshopBorder
import com.example.ui.theme.WorkshopCardElevated
import com.example.ui.theme.WorkshopCoral
import com.example.ui.theme.WorkshopSurface
import com.example.ui.theme.WorkshopTextSecondary
import com.example.ui.theme.WorkshopViolet

private val spritePalette = listOf(
  "#C084FC", "#67E8F9", "#4ADE80", "#FBBF24", "#FB7185",
  "#F6F4FA", "#94A3B8", "#181320", "#38BDF8", "#F97316",
)

@Composable
fun SpriteEditorDialog(
  initialEncoded: String,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var sprite by remember {
    mutableStateOf(PixelSprite.decode(initialEncoded) ?: PixelSprite.sampleStar())
  }
  var frameIdx by remember { mutableIntStateOf(0) }
  var selectedColor by remember { mutableStateOf("#C084FC") }
  var eraser by remember { mutableStateOf(false) }

  val safeFrameIdx = frameIdx.coerceIn(0, sprite.frames.lastIndex)
  val currentPixels = sprite.frameAt(safeFrameIdx)

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = WorkshopSurface,
    title = { Text("Sprite & Frame Editor") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          "Tap pixels to paint (${sprite.width}×${sprite.height}). Add frames to animate.",
          style = MaterialTheme.typography.bodySmall,
          color = WorkshopTextSecondary,
        )

        // Interactive pixel grid
        Surface(
          color = Color(0xFF120E19),
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, WorkshopBorder),
          modifier = Modifier.fillMaxWidth().aspectRatio(1f),
        ) {
          Column(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            for (y in 0 until sprite.height) {
              Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                for (x in 0 until sprite.width) {
                  val hex = currentPixels.getOrNull(y * sprite.width + x).orEmpty()
                  val cellColor = if (hex.isBlank()) {
                    if ((x + y) % 2 == 0) Color(0xFF211B2D) else Color(0xFF1B1626)
                  } else {
                    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(WorkshopViolet)
                  }
                  Box(
                    modifier = Modifier
                      .weight(1f)
                      .fillMaxSize()
                      .padding(1.dp)
                      .background(cellColor, RoundedCornerShape(2.dp))
                      .clickable {
                        sprite = sprite.withPixel(safeFrameIdx, x, y, if (eraser) "" else selectedColor)
                      }
                      .testTag("pixel_${x}_${y}"),
                  )
                }
              }
            }
          }
        }

        // Color swatches + eraser
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilterChip(
            selected = eraser,
            onClick = { eraser = !eraser },
            label = { Text("Eraser") },
          )
          spritePalette.forEach { hex ->
            val c = Color(android.graphics.Color.parseColor(hex))
            Box(
              modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(c)
                .border(
                  width = if (!eraser && selectedColor == hex) 2.5.dp else 1.dp,
                  color = if (!eraser && selectedColor == hex) Color.White else WorkshopBorder,
                  shape = CircleShape,
                )
                .clickable { selectedColor = hex; eraser = false },
            )
          }
        }

        // Animation frame strip
        Text("Frames (${sprite.frames.size})", style = MaterialTheme.typography.labelSmall, color = WorkshopTextSecondary)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          sprite.frames.forEachIndexed { idx, _ ->
            FilterChip(
              selected = safeFrameIdx == idx,
              onClick = { frameIdx = idx },
              label = { Text("F${idx + 1}") },
            )
          }
          OutlinedButton(onClick = {
            sprite = sprite.addFrame(duplicateFrom = safeFrameIdx)
            frameIdx = sprite.frames.lastIndex
          }) {
            Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Dup")
          }
          if (sprite.frames.size > 1) {
            IconButton(onClick = {
              sprite = sprite.removeFrame(safeFrameIdx)
              frameIdx = frameIdx.coerceAtMost(sprite.frames.lastIndex)
            }) {
              Icon(Icons.Outlined.DeleteOutline, "Remove frame", tint = WorkshopCoral)
            }
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TextButton(onClick = { sprite = sprite.clearFrame(safeFrameIdx) }) { Text("Clear frame") }
          TextButton(onClick = { sprite = PixelSprite.sampleStar(selectedColor); frameIdx = 0 }) { Text("Preset star") }
        }
      }
    },
    confirmButton = {
      Button(onClick = { onSave(sprite.encode()) }, modifier = Modifier.testTag("save_sprite_button")) {
        Text("Save Sprite")
      }
    },
    dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun PixelSpriteCanvas(sprite: PixelSprite, frameIndex: Int, modifier: Modifier = Modifier) {
  val pixels = sprite.frameAt(frameIndex)
  Canvas(modifier = modifier) {
    val cellW = size.width / sprite.width.toFloat()
    val cellH = size.height / sprite.height.toFloat()
    for (y in 0 until sprite.height) {
      for (x in 0 until sprite.width) {
        val hex = pixels.getOrNull(y * sprite.width + x).orEmpty()
        if (hex.isNotBlank()) {
          val color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrNull() ?: continue
          drawRect(
            color = color,
            topLeft = Offset(x * cellW, y * cellH),
            size = Size(cellW + 0.5f, cellH + 0.5f),
          )
        }
      }
    }
  }
}
