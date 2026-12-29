package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.engine.DrawingDocument
import com.example.engine.DrawingOperations
import com.example.engine.HttpAuthType
import com.example.engine.JsonPathHelper
import com.example.engine.MediaPlaylistCodec
import com.example.engine.MediaTrack
import com.example.engine.ObjectKind
import com.example.engine.PropertyValue
import com.example.engine.WorkshopObject
import com.example.engine.WorkshopProject
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WorkshopBorder
import com.example.ui.theme.WorkshopCardElevated
import com.example.ui.theme.WorkshopCoral
import com.example.ui.theme.WorkshopCyan
import com.example.ui.theme.WorkshopMint
import com.example.ui.theme.WorkshopSurface
import com.example.ui.theme.WorkshopTextSecondary
import com.example.ui.theme.WorkshopViolet
import com.example.ui.theme.accentColorForToken
import java.io.ByteArrayOutputStream

@Composable
fun ObjectPropertyInspectorDialog(
  obj: WorkshopObject,
  project: WorkshopProject,
  onDismiss: () -> Unit,
  onSave: (WorkshopObject) -> Unit,
) {
  val context = LocalContext.current
  var name by remember(obj.id) { mutableStateOf(obj.name) }
  var widthFrac by remember(obj.id) { mutableStateOf(obj.widthFraction) }
  var heightDp by remember(obj.id) { mutableStateOf(obj.heightDp) }
  var fillHeight by remember(obj.id) { mutableStateOf(obj.fillHeight) }
  var exactWidth by remember(obj.id) { mutableStateOf((obj.widthFraction * 100f).toString()) }
  var exactHeight by remember(obj.id) { mutableStateOf(obj.heightDp.toString()) }
  var rotation by remember(obj.id) { mutableStateOf(obj.rotationDegrees.toString()) }
  var xFraction by remember(obj.id) { mutableStateOf(obj.x) }
  var yFraction by remember(obj.id) { mutableStateOf(obj.y) }
  var props by remember(obj.id) { mutableStateOf(obj.properties) }
  var customKey by remember { mutableStateOf("") }
  var customVal by remember { mutableStateOf("") }
  var showSpriteEditor by remember { mutableStateOf(false) }

  // Zero-permission Photo Picker for importing sprite/image graphics locally as Data URI
  val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) {
      runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
          val raw = BitmapFactory.decodeStream(stream) ?: return@use
          val maxDim = 256
          val scale = minOf(maxDim.toFloat() / raw.width.coerceAtLeast(1), maxDim.toFloat() / raw.height.coerceAtLeast(1), 1f)
          val scaled = Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt().coerceAtLeast(1), (raw.height * scale).toInt().coerceAtLeast(1), true)
          val out = ByteArrayOutputStream()
          scaled.compress(Bitmap.CompressFormat.PNG, 90, out)
          val b64 = "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
          props = props + ("source" to PropertyValue.TextVal(b64)) + ("pixelArt" to PropertyValue.TextVal(""))
        }
      }
    }
  }

  // SAF Audio picker for adding local media files to playlist
  val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) {
      runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
      val title = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Local Track" } ?: "Local Track"
      val existing = MediaPlaylistCodec.decode(props["playlist"]?.asString().orEmpty())
      val updated = existing + MediaTrack(title = title, artist = "Local file", uri = uri.toString())
      props = props +
        ("playlist" to PropertyValue.TextVal(MediaPlaylistCodec.encode(updated))) +
        ("url" to PropertyValue.TextVal(if (props["url"]?.asString().isNullOrBlank()) uri.toString() else props["url"]!!.asString())) +
        ("title" to PropertyValue.TextVal(if (props["title"]?.asString().isNullOrBlank()) title else props["title"]!!.asString()))
    }
  }

  val colorTokens = listOf("violet", "cyan", "mint", "amber", "coral", "slate")
  val shapes = listOf("orb", "star", "gem", "block")
  val managedKeys = buildSet {
    addAll(listOf(
      DrawingOperations.STORED, "color", "shape", "tableId",
      "pixelArt", "source", "playlist", "authType", "method",
      "brushTool", "brushOpacity", "strokeWidth", "mimeType",
    ))
    if (obj.kind == ObjectKind.SPRITE || obj.kind == ObjectKind.OBSTACLE || obj.kind == ObjectKind.IMAGE) {
      addAll(listOf("animating", "fps", "loop", "rotationSpeed"))
    }
    if (obj.kind == ObjectKind.SCOREBOARD || obj.kind == ObjectKind.PROGRESS || obj.kind == ObjectKind.HEADING || obj.kind == ObjectKind.PARAGRAPH) {
      add("formula")
    }
    if (obj.kind == ObjectKind.RECORD_LIST) {
      add("jsonSource")
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = WorkshopSurface,
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Inspect: ${obj.kind.displayName}")
        IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Close") }
      }
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Object Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("inspector_name_input"),
        )

        // Color swatches
        Text("Accent Color", style = MaterialTheme.typography.labelSmall, color = WorkshopTextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          val curColor = props["color"]?.asString() ?: "violet"
          colorTokens.forEach { tok ->
            val c = accentColorForToken(tok)
            Box(
              modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(c)
                .clickable { props = props + ("color" to PropertyValue.ColorVal(tok)) }
                .padding(4.dp),
              contentAlignment = Alignment.Center,
            ) {
              if (curColor == tok) {
                Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(Color(0xFF0B0A10)))
              }
            }
          }
        }

        // --- Sprite & Image graphic authoring ---
        if (obj.kind == ObjectKind.SPRITE || obj.kind == ObjectKind.OBSTACLE || obj.kind == ObjectKind.IMAGE) {
          HorizontalDivider(color = WorkshopBorder)
          Text("Graphics & Animation", style = MaterialTheme.typography.labelSmall, color = WorkshopViolet)
          if (obj.kind == ObjectKind.SPRITE || obj.kind == ObjectKind.OBSTACLE) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              val curShape = props["shape"]?.asString() ?: "orb"
              shapes.forEach { sh ->
                FilterChip(
                  selected = curShape == sh,
                  onClick = { props = props + ("shape" to PropertyValue.TextVal(sh)) },
                  label = { Text(sh) },
                )
              }
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showSpriteEditor = true }, modifier = Modifier.weight(1f).testTag("open_sprite_editor_button")) {
              Text("Edit Sprite")
            }
            OutlinedButton(
              onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
              modifier = Modifier.weight(1f),
            ) {
              Text("Import Image")
            }
          }
          if (!props["source"]?.asString().isNullOrBlank() || !props["pixelArt"]?.asString().isNullOrBlank()) {
            TextButton(onClick = {
              props = props + ("source" to PropertyValue.TextVal("")) + ("pixelArt" to PropertyValue.TextVal(""))
            }) { Text("Clear custom graphic", color = WorkshopCoral) }
          }
          val animating = props["animating"]?.asBoolean() ?: false
          val fps = (props["fps"]?.asDouble(6.0) ?: 6.0).toFloat().coerceIn(1f, 30f)
          val loopAnim = props["loop"]?.asBoolean() ?: true
          var rotSpeedText by remember(obj.id) { mutableStateOf(props["rotationSpeed"]?.asString().orEmpty()) }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Animate sprite frames", style = MaterialTheme.typography.bodyMedium)
            Switch(
              checked = animating,
              onCheckedChange = { props = props + ("animating" to PropertyValue.BoolVal(it)) },
              modifier = Modifier.testTag("inspector_animating_switch"),
            )
          }
          Text("Animation speed (${fps.toInt()} FPS)", style = MaterialTheme.typography.labelSmall)
          Slider(
            value = fps,
            onValueChange = { props = props + ("fps" to PropertyValue.NumberVal(it.toInt().toDouble())) },
            valueRange = 1f..30f,
            modifier = Modifier.testTag("inspector_fps_slider"),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Loop animation", style = MaterialTheme.typography.bodyMedium)
            Switch(
              checked = loopAnim,
              onCheckedChange = { props = props + ("loop" to PropertyValue.BoolVal(it)) },
              modifier = Modifier.testTag("inspector_loop_switch"),
            )
          }
          OutlinedTextField(
            value = rotSpeedText,
            onValueChange = { txt ->
              rotSpeedText = txt
              val parsed = txt.toDoubleOrNull()
              if (parsed != null && parsed.isFinite()) {
                props = props + ("rotationSpeed" to PropertyValue.NumberVal(parsed))
              } else if (txt.isBlank()) {
                props = props + ("rotationSpeed" to PropertyValue.NumberVal(0.0))
              }
            },
            label = { Text("Spin speed (degrees / sec)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("inspector_rotation_speed_input"),
          )
        }

        // --- Media Player playlist & transport config ---
        if (obj.kind == ObjectKind.MEDIA_PLAYER) {
          HorizontalDivider(color = WorkshopBorder)
          Text("Playlist & Media Sources", style = MaterialTheme.typography.labelSmall, color = WorkshopViolet)
          val tracks = remember(props["playlist"]) { MediaPlaylistCodec.decode(props["playlist"]?.asString().orEmpty()) }
          var newTrackUrl by remember { mutableStateOf("") }
          var newTrackTitle by remember { mutableStateOf("") }
          tracks.forEachIndexed { idx, t ->
            Surface(color = WorkshopCardElevated, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
              Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                  Text("${idx + 1}. ${t.title}", style = MaterialTheme.typography.labelMedium)
                  Text(if (t.isRemote) "Remote URL" else "Local file", style = MaterialTheme.typography.labelSmall, color = WorkshopTextSecondary)
                }
                IconButton(onClick = {
                  val rem = tracks.filterIndexed { i, _ -> i != idx }
                  props = props + ("playlist" to PropertyValue.TextVal(MediaPlaylistCodec.encode(rem)))
                }, modifier = Modifier.size(32.dp)) {
                  Icon(Icons.Outlined.DeleteOutline, "Remove track", tint = WorkshopCoral, modifier = Modifier.size(16.dp))
                }
              }
            }
          }
          OutlinedTextField(newTrackTitle, { newTrackTitle = it }, label = { Text("Track title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(newTrackUrl, { newTrackUrl = it }, label = { Text("Remote audio URL (https://...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = newTrackUrl.isNotBlank(), onClick = {
              val next = tracks + MediaTrack(title = newTrackTitle.ifBlank { newTrackUrl.substringAfterLast('/') }, uri = newTrackUrl.trim())
              props = props + ("playlist" to PropertyValue.TextVal(MediaPlaylistCodec.encode(next))) + ("url" to PropertyValue.TextVal(if (props["url"]?.asString().isNullOrBlank()) newTrackUrl.trim() else props["url"]!!.asString()))
              newTrackUrl = ""; newTrackTitle = ""
            }, modifier = Modifier.weight(1f)) { Text("Add URL") }
            OutlinedButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }, modifier = Modifier.weight(1f)) { Text("Pick File") }
          }
        }

        // --- HTTP Request config ---
        if (obj.kind == ObjectKind.HTTP_CLIENT) {
          HorizontalDivider(color = WorkshopBorder)
          Text("HTTP Method & Authentication", style = MaterialTheme.typography.labelSmall, color = WorkshopCyan)
          val method = props["method"]?.asString().orEmpty().ifBlank { "GET" }
          Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("GET", "POST", "PUT", "PATCH", "DELETE").forEach { m ->
              FilterChip(selected = method == m, onClick = { props = props + ("method" to PropertyValue.TextVal(m)) }, label = { Text(m) })
            }
          }
          val authRaw = props["authType"]?.asString().orEmpty().ifBlank { "NONE" }
          Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HttpAuthType.entries.forEach { at ->
              FilterChip(selected = authRaw == at.name, onClick = { props = props + ("authType" to PropertyValue.TextVal(at.name)) }, label = { Text(at.label) })
            }
          }
          val lastResp = props["response"]?.asString().orEmpty()
          if (lastResp.isNotBlank()) {
            val clipboard = LocalClipboardManager.current
            var copiedPath by remember(lastResp) { mutableStateOf<String?>(null) }
            val paths = remember(lastResp) { JsonPathHelper.discoverPaths(lastResp) }
            if (paths.isNotEmpty()) {
              Text(
                text = if (copiedPath != null) "Copied: $copiedPath" else "Discovered JSON paths (tap to copy):",
                style = MaterialTheme.typography.labelSmall,
                color = WorkshopMint,
              )
              Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                paths.take(12).forEach { p ->
                  Surface(
                    color = WorkshopCardElevated,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (copiedPath == p) WorkshopMint else WorkshopBorder),
                    onClick = {
                      clipboard.setText(AnnotatedString(p))
                      copiedPath = p
                    },
                  ) {
                    Text(
                      p,
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                  }
                }
              }
            }
          }
        }

        // --- File Store MIME presets ---
        if (obj.kind == ObjectKind.FILE_STORE) {
          HorizontalDivider(color = WorkshopBorder)
          Text("Accepted File Types", style = MaterialTheme.typography.labelSmall, color = WorkshopTextSecondary)
          val mime = props["mimeType"]?.asString().orEmpty().ifBlank { "*/*" }
          Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("*/*" to "Any", "text/plain" to "Text", "application/json" to "JSON", "image/*" to "Images", "audio/*" to "Audio").forEach { (m, label) ->
              FilterChip(selected = mime == m, onClick = { props = props + ("mimeType" to PropertyValue.TextVal(m)) }, label = { Text(label) })
            }
          }
        }

        // --- Drawing Surface brush & layer controls ---
        if (obj.kind == ObjectKind.DRAWING_SURFACE) {
          HorizontalDivider(color = WorkshopBorder)
          Text("Brush Tool & Style", style = MaterialTheme.typography.labelSmall, color = WorkshopViolet)
          val curTool = props["brushTool"]?.asString().orEmpty().ifBlank { "pen" }
          Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("pen", "eraser", "line", "rect", "circle").forEach { tool ->
              FilterChip(selected = curTool == tool, onClick = { props = props + ("brushTool" to PropertyValue.TextVal(tool)) }, label = { Text(tool) })
            }
          }
          val strokeW = (props["strokeWidth"]?.asDouble(4.0) ?: 4.0).toFloat()
          Text("Stroke width (${strokeW.toInt()} dp)", style = MaterialTheme.typography.labelSmall)
          Slider(strokeW.coerceIn(1f, 32f), { props = props + ("strokeWidth" to PropertyValue.NumberVal(it.toDouble())) }, valueRange = 1f..32f)
          val brushOp = (props["brushOpacity"]?.asDouble(1.0) ?: 1.0).toFloat()
          Text("Brush opacity (${(brushOp * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
          Slider(brushOp.coerceIn(0.1f, 1f), { props = props + ("brushOpacity" to PropertyValue.NumberVal(it.toDouble())) }, valueRange = 0.1f..1f)

          // Layer Manager
          val storedDrawingRaw = props[DrawingOperations.STORED]?.asString() ?: "[]"
          var layerDoc by remember(obj.id, storedDrawingRaw) {
            mutableStateOf(DrawingDocument.decode(storedDrawingRaw))
          }
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Layers (${layerDoc.effectiveLayers().size})", style = MaterialTheme.typography.labelSmall, color = WorkshopCyan)
            TextButton(onClick = {
              layerDoc = layerDoc.addLayer("Layer ${layerDoc.effectiveLayers().size + 1}")
              props = props + (DrawingOperations.STORED to PropertyValue.TextVal(layerDoc.encode()))
            }) {
              Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Layer")
            }
          }
          layerDoc.effectiveLayers().forEach { layer ->
            val active = layer.id == layerDoc.currentLayerId()
            Surface(
              color = if (active) WorkshopViolet.copy(alpha = 0.18f) else WorkshopCardElevated,
              shape = RoundedCornerShape(8.dp),
              border = BorderStroke(1.dp, if (active) WorkshopViolet else WorkshopBorder),
              modifier = Modifier.fillMaxWidth().clickable {
                layerDoc = layerDoc.selectLayer(layer.id)
                props = props + (DrawingOperations.STORED to PropertyValue.TextVal(layerDoc.encode()))
              },
            ) {
              Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${layer.name} (${layer.strokes.size})", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                  layerDoc = layerDoc.setLayerVisibility(layer.id, !layer.visible)
                  props = props + (DrawingOperations.STORED to PropertyValue.TextVal(layerDoc.encode()))
                }, modifier = Modifier.size(32.dp)) {
                  Icon(if (layer.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, "Toggle layer", modifier = Modifier.size(16.dp))
                }
                if (layerDoc.effectiveLayers().size > 1) {
                  IconButton(onClick = {
                    layerDoc = layerDoc.deleteLayer(layer.id)
                    props = props + (DrawingOperations.STORED to PropertyValue.TextVal(layerDoc.encode()))
                  }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Outlined.DeleteOutline, "Delete layer", tint = WorkshopCoral, modifier = Modifier.size(16.dp))
                  }
                }
              }
            }
          }
          val activeLayer = layerDoc.effectiveLayers().firstOrNull { it.id == layerDoc.currentLayerId() }
          if (activeLayer != null) {
            val layerOp = activeLayer.opacity.toFloat().coerceIn(0.05f, 1f)
            Text("Active layer opacity (${(layerOp * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
            Slider(
              value = layerOp,
              onValueChange = { next ->
                layerDoc = layerDoc.setLayerOpacity(activeLayer.id, next.toDouble())
                props = props + (DrawingOperations.STORED to PropertyValue.TextVal(layerDoc.encode()))
              },
              valueRange = 0.05f..1f,
              modifier = Modifier.testTag("inspector_layer_opacity_slider"),
            )
          }
        }

        // --- Formula data binding for display widgets ---
        if (obj.kind == ObjectKind.SCOREBOARD || obj.kind == ObjectKind.PROGRESS || obj.kind == ObjectKind.HEADING || obj.kind == ObjectKind.PARAGRAPH) {
          HorizontalDivider(color = WorkshopBorder)
          Text("Data Binding (optional)", style = MaterialTheme.typography.labelSmall, color = WorkshopCyan)
          OutlinedTextField(
            value = props["formula"]?.asString().orEmpty(),
            onValueChange = { props = props + ("formula" to PropertyValue.TextVal(it)) },
            label = { Text("Formula expression (e.g. score * 2)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("inspector_formula_input"),
          )
        }

        // Table & JSON array binding for Record List
        if (obj.kind == ObjectKind.RECORD_LIST) {
          if (project.tables.isNotEmpty()) {
            Text("Bound Data Type", style = MaterialTheme.typography.labelSmall, color = WorkshopTextSecondary)
            val curTable = props["tableId"]?.asString() ?: ""
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              project.tables.forEach { tbl ->
                FilterChip(
                  selected = curTable == tbl.id,
                  onClick = {
                    props = props +
                      ("tableId" to PropertyValue.TextVal(tbl.id)) +
                      ("title" to PropertyValue.TextVal(tbl.name))
                  },
                  label = { Text(tbl.name) },
                )
              }
            }
          }
          OutlinedTextField(
            value = props["jsonSource"]?.asString().orEmpty(),
            onValueChange = { props = props + ("jsonSource" to PropertyValue.TextVal(it)) },
            label = { Text("JSON array source (optional, e.g. httpBody)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("inspector_json_source_input"),
          )
        }

        // Editable remaining property fields
        props.entries
          .filter { it.key !in managedKeys }
          .forEach { (k, v) ->
            when (v) {
              is PropertyValue.BoolVal -> {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(k, style = MaterialTheme.typography.bodyMedium)
                  Switch(
                    checked = v.value,
                    onCheckedChange = { props = props + (k to PropertyValue.BoolVal(it)) },
                  )
                }
              }
              is PropertyValue.NumberVal -> {
                OutlinedTextField(
                  value = v.asString(),
                  onValueChange = { txt ->
                    val parsed = txt.toDoubleOrNull()
                    if (parsed != null) props = props + (k to PropertyValue.NumberVal(parsed))
                    else if (txt.isEmpty() || txt == "-") {
                      props = props + (k to PropertyValue.NumberVal(0.0))
                    }
                  },
                  label = { Text("$k (number)") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
              else -> {
                OutlinedTextField(
                  value = v.asString(),
                  onValueChange = { props = props + (k to PropertyValue.TextVal(it)) },
                  label = { Text(k) },
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
          }

        Text("Horizontal position (${(xFraction * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
        Slider(value = xFraction.coerceIn(0f, 1f), onValueChange = { xFraction = it }, valueRange = 0f..1f)
        Text("Vertical position (${(yFraction * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
        Slider(value = yFraction.coerceIn(0f, 1f), onValueChange = { yFraction = it }, valueRange = 0f..1f)
        Text("Width (${(widthFrac * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
        OutlinedTextField(exactWidth, { exactWidth = it; it.toFloatOrNull()?.takeIf { n -> n.isFinite() }?.let { n -> widthFrac = (n / 100f).coerceIn(.01f, 1f) } }, label = { Text("Width (%)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        TextButton(onClick = { widthFrac = 1f; exactWidth = "100"; xFraction = 0f }) { Text("Full width") }
        OutlinedTextField(exactHeight, { exactHeight = it; it.toFloatOrNull()?.takeIf { n -> n.isFinite() }?.let { n -> heightDp = n.coerceIn(1f, 4000f) } }, label = { Text("Height (dp, 1–4000)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !fillHeight)
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("Fill available height", modifier = Modifier.weight(1f))
          Switch(checked = fillHeight, onCheckedChange = { fillHeight = it })
        }
        OutlinedTextField(rotation, { rotation = it }, label = { Text("Rotation (degrees)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        HorizontalDivider(color = WorkshopBorder)
        Text("Add Custom Property", style = MaterialTheme.typography.labelSmall, color = WorkshopViolet)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = customKey,
            onValueChange = { customKey = it },
            label = { Text("Key") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = customVal,
            onValueChange = { customVal = it },
            label = { Text("Value") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          TextButton(
            onClick = {
              val ck = customKey.trim()
              if (ck.isNotEmpty()) {
                val num = customVal.toDoubleOrNull()
                props = props + (ck to if (num != null) PropertyValue.NumberVal(num) else PropertyValue.TextVal(customVal))
                customKey = ""; customVal = ""
              }
            }
          ) { Text("Add") }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            obj.copy(
              name = name.trim().ifEmpty { obj.name },
              x = xFraction,
              y = yFraction,
              widthFraction = widthFrac,
              heightDp = heightDp,
              rotationDegrees = rotation.toFloatOrNull()?.takeIf { it.isFinite() }?.rem(360f) ?: obj.rotationDegrees,
              fillHeight = fillHeight,
              properties = props,
            )
          )
        },
        modifier = Modifier.testTag("save_inspector_button"),
      ) {
        Text("Apply")
      }
    },
  )

  if (showSpriteEditor) {
    SpriteEditorDialog(
      initialEncoded = props["pixelArt"]?.asString().orEmpty(),
      onDismiss = { showSpriteEditor = false },
      onSave = { encoded ->
        props = props + ("pixelArt" to PropertyValue.TextVal(encoded)) + ("source" to PropertyValue.TextVal(""))
        showSpriteEditor = false
      },
    )
  }
}
