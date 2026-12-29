package com.example.engine

import org.json.JSONArray
import org.json.JSONObject

/** Surface-local coordinates (0..1), bounded immutable drawing state with layers & brush tools. */
data class DrawingPoint(val x: Double, val y: Double)

data class DrawingStroke(
  val color: String,
  val width: Double,
  val points: List<DrawingPoint>,
  val tool: String = "pen",
  val opacity: Double = 1.0,
)

data class DrawingLayerData(
  val id: String = "layer_1",
  val name: String = "Layer 1",
  val visible: Boolean = true,
  val opacity: Double = 1.0,
  val strokes: List<DrawingStroke> = emptyList(),
)

data class DrawingDocument(
  val strokes: List<DrawingStroke> = emptyList(),
  val active: Boolean = false,
  val redoStrokes: List<DrawingStroke> = emptyList(),
  val layers: List<DrawingLayerData> = emptyList(),
  val activeLayerId: String = "layer_1",
) {
  /** Resolved layer list (wraps legacy flat strokes into "Layer 1" when layers is empty). */
  fun effectiveLayers(): List<DrawingLayerData> =
    if (layers.isNotEmpty()) layers
    else listOf(DrawingLayerData(id = "layer_1", name = "Layer 1", visible = true, opacity = 1.0, strokes = strokes))

  /** Resolved active layer ID guaranteed to exist in effectiveLayers(). */
  fun currentLayerId(): String {
    val all = effectiveLayers()
    return all.firstOrNull { it.id == activeLayerId }?.id ?: all.first().id
  }

  /** Flattened visible strokes across all layers in bottom-to-top render order. */
  fun visibleStrokes(): List<DrawingStroke> =
    effectiveLayers().filter { it.visible }.flatMap { layer ->
      layer.strokes.map { s ->
        val effOpacity = (s.opacity * layer.opacity).coerceIn(0.05, 1.0)
        if (effOpacity == s.opacity) s else s.copy(opacity = effOpacity)
      }
    }

  private fun totalStrokeCount(): Int = effectiveLayers().sumOf { it.strokes.size }
  private fun totalPointCount(): Int = effectiveLayers().sumOf { l -> l.strokes.sumOf { it.points.size } }

  private fun syncWithLayers(newLayers: List<DrawingLayerData>, targetLayerId: String = currentLayerId(), activeFlag: Boolean = active, redo: List<DrawingStroke> = redoStrokes): DrawingDocument {
    val safeLayerId = newLayers.firstOrNull { it.id == targetLayerId }?.id ?: newLayers.firstOrNull()?.id ?: "layer_1"
    val allStrokes = newLayers.flatMap { it.strokes }
    val isLegacySingle = newLayers.size == 1 && newLayers.first().id == "layer_1" && newLayers.first().name == "Layer 1" && newLayers.first().visible && newLayers.first().opacity == 1.0 && allStrokes.all { it.tool == "pen" && it.opacity == 1.0 }
    return DrawingDocument(
      strokes = allStrokes,
      active = activeFlag,
      redoStrokes = redo,
      layers = if (isLegacySingle) emptyList() else newLayers,
      activeLayerId = safeLayerId,
    )
  }

  fun begin(point: DrawingPoint, color: String, width: Double, tool: String = "pen", opacity: Double = 1.0): DrawingDocument {
    if (totalStrokeCount() >= 256 || totalPointCount() >= 16384) return copy(active = false)
    val safeTool = tool.lowercase().takeIf { it in VALID_TOOLS } ?: "pen"
    val safeOpacity = opacity.takeIf { it.isFinite() }?.coerceIn(0.05, 1.0) ?: 1.0
    val safeWidth = width.takeIf { it.isFinite() }?.coerceIn(0.5, 64.0) ?: 4.0
    val newStroke = DrawingStroke(color.take(32), safeWidth, listOf(point), safeTool, safeOpacity)
    val curId = currentLayerId()
    val updatedLayers = effectiveLayers().map { layer ->
      if (layer.id == curId) layer.copy(strokes = layer.strokes + newStroke) else layer
    }
    return syncWithLayers(updatedLayers, curId, activeFlag = true, redo = emptyList())
  }

  fun append(point: DrawingPoint): DrawingDocument {
    if (!active || totalPointCount() >= 16384) return this
    val curId = currentLayerId()
    var changed = false
    val updatedLayers = effectiveLayers().map { layer ->
      if (layer.id != curId || layer.strokes.isEmpty()) layer
      else {
        val last = layer.strokes.last()
        val nextPoints = if (last.tool in SHAPE_TOOLS) {
          // Shape tools keep start point and latest corner/endpoint
          listOf(last.points.first(), point)
        } else {
          if (last.points.lastOrNull() == point) return this
          last.points + point
        }
        changed = true
        layer.copy(strokes = layer.strokes.dropLast(1) + last.copy(points = nextPoints))
      }
    }
    return if (changed) syncWithLayers(updatedLayers, curId, activeFlag = true) else this
  }

  fun end() = copy(active = false)

  fun cancel(): DrawingDocument {
    if (!active) return this
    val curId = currentLayerId()
    val updatedLayers = effectiveLayers().map { layer ->
      if (layer.id == curId && layer.strokes.isNotEmpty()) layer.copy(strokes = layer.strokes.dropLast(1)) else layer
    }
    return syncWithLayers(updatedLayers, curId, activeFlag = false)
  }

  fun undo(): DrawingDocument {
    val curId = currentLayerId()
    val targetLayer = effectiveLayers().firstOrNull { it.id == curId }
    if (targetLayer != null && targetLayer.strokes.isNotEmpty()) {
      val undone = targetLayer.strokes.last()
      val updatedLayers = effectiveLayers().map { layer ->
        if (layer.id == curId) layer.copy(strokes = layer.strokes.dropLast(1)) else layer
      }
      return syncWithLayers(updatedLayers, curId, activeFlag = false, redo = redoStrokes + undone)
    }
    // Fall back to global last stroke if active layer is empty
    if (strokes.isEmpty()) return this
    val fallbackLayer = effectiveLayers().lastOrNull { it.strokes.isNotEmpty() } ?: return this
    val undone = fallbackLayer.strokes.last()
    val updatedLayers = effectiveLayers().map { layer ->
      if (layer.id == fallbackLayer.id) layer.copy(strokes = layer.strokes.dropLast(1)) else layer
    }
    return syncWithLayers(updatedLayers, fallbackLayer.id, activeFlag = false, redo = redoStrokes + undone)
  }

  fun redo(): DrawingDocument {
    if (redoStrokes.isEmpty()) return this
    val restored = redoStrokes.last()
    val curId = currentLayerId()
    val updatedLayers = effectiveLayers().map { layer ->
      if (layer.id == curId) layer.copy(strokes = layer.strokes + restored) else layer
    }
    return syncWithLayers(updatedLayers, curId, activeFlag = false, redo = redoStrokes.dropLast(1))
  }

  fun addLayer(name: String): DrawingDocument {
    val all = effectiveLayers()
    if (all.size >= MAX_LAYERS) return this
    val id = "layer_${all.size + 1}_${System.nanoTime().toString(16).takeLast(4)}"
    val layer = DrawingLayerData(id = id, name = name.trim().ifBlank { "Layer ${all.size + 1}" })
    return syncWithLayers(all + layer, id, activeFlag = false)
  }

  fun selectLayer(layerIdOrName: String): DrawingDocument {
    val all = effectiveLayers()
    val found = all.firstOrNull { it.id == layerIdOrName || it.name.equals(layerIdOrName, ignoreCase = true) }
      ?: return this
    return syncWithLayers(all, found.id, activeFlag = false)
  }

  fun setLayerVisibility(layerIdOrName: String, visible: Boolean): DrawingDocument {
    val all = effectiveLayers()
    val updated = all.map { if (it.id == layerIdOrName || it.name.equals(layerIdOrName, ignoreCase = true)) it.copy(visible = visible) else it }
    return syncWithLayers(updated, currentLayerId(), activeFlag = false)
  }

  fun setLayerOpacity(layerIdOrName: String, opacity: Double): DrawingDocument {
    val safe = opacity.takeIf { it.isFinite() }?.coerceIn(0.05, 1.0) ?: 1.0
    val all = effectiveLayers()
    val updated = all.map { if (it.id == layerIdOrName || it.name.equals(layerIdOrName, ignoreCase = true)) it.copy(opacity = safe) else it }
    return syncWithLayers(updated, currentLayerId(), activeFlag = false)
  }

  fun deleteLayer(layerIdOrName: String): DrawingDocument {
    val all = effectiveLayers()
    if (all.size <= 1) return DrawingDocument()
    val remaining = all.filterNot { it.id == layerIdOrName || it.name.equals(layerIdOrName, ignoreCase = true) }
    if (remaining.isEmpty()) return DrawingDocument()
    val nextActive = if (remaining.any { it.id == activeLayerId }) activeLayerId else remaining.last().id
    return syncWithLayers(remaining, nextActive, activeFlag = false, redo = emptyList())
  }

  fun clearActiveLayer(): DrawingDocument {
    val curId = currentLayerId()
    val all = effectiveLayers()
    val updated = all.map { if (it.id == curId) it.copy(strokes = emptyList()) else it }
    return syncWithLayers(updated, curId, activeFlag = false, redo = emptyList())
  }

  fun encode(): String {
    val isLegacy = layers.isEmpty() && strokes.all { it.tool == "pen" && it.opacity == 1.0 }
    if (isLegacy) {
      return JSONArray().apply {
        strokes.forEach { s -> put(encodeStroke(s, legacy = true)) }
      }.toString()
    }
    return JSONObject().apply {
      put("v", 2)
      put("activeLayerId", currentLayerId())
      put("layers", JSONArray().apply {
        effectiveLayers().forEach { layer ->
          put(JSONObject().apply {
            put("id", layer.id)
            put("name", layer.name)
            put("visible", layer.visible)
            put("opacity", layer.opacity)
            put("strokes", JSONArray().apply { layer.strokes.forEach { s -> put(encodeStroke(s, legacy = false)) } })
          })
        }
      })
    }.toString()
  }

  companion object {
    const val MAX_LAYERS = 12
    val VALID_TOOLS = setOf("pen", "eraser", "line", "rect", "circle")
    val SHAPE_TOOLS = setOf("line", "rect", "circle")

    private fun encodeStroke(s: DrawingStroke, legacy: Boolean): JSONArray =
      JSONArray().apply {
        put(s.color)
        put(s.width)
        put(JSONArray().apply { s.points.forEach { p -> put(JSONArray().put(p.x).put(p.y)) } })
        if (!legacy) {
          put(s.tool)
          put(s.opacity)
        }
      }

    private fun decodeStroke(s: JSONArray): Pair<DrawingStroke, Int> {
      val points = s.getJSONArray(2)
      val tool = if (s.length() > 3) s.optString(3, "pen").ifBlank { "pen" } else "pen"
      val opacity = if (s.length() > 4) s.optDouble(4, 1.0).coerceIn(0.05, 1.0) else 1.0
      return DrawingStroke(
        color = s.getString(0).take(32),
        width = s.getDouble(1).coerceIn(0.5, 64.0),
        points = List(points.length()) { j ->
          points.getJSONArray(j).let { DrawingPoint(it.getDouble(0).coerceIn(0.0, 1.0), it.getDouble(1).coerceIn(0.0, 1.0)) }
        },
        tool = tool,
        opacity = opacity,
      ) to points.length()
    }

    fun decode(raw: String): DrawingDocument = runCatching {
      require(raw.length <= 1_500_000)
      val trimmed = raw.trim()
      if (trimmed.startsWith("{")) {
        val obj = JSONObject(trimmed)
        val layerArr = obj.getJSONArray("layers")
        require(layerArr.length() in 1..MAX_LAYERS)
        var strokeCount = 0
        var pointCount = 0
        val parsedLayers = List(layerArr.length()) { i ->
          val lo = layerArr.getJSONObject(i)
          val sArr = lo.optJSONArray("strokes") ?: JSONArray()
          strokeCount += sArr.length(); require(strokeCount <= 256)
          val sList = List(sArr.length()) { j ->
            val (st, pc) = decodeStroke(sArr.getJSONArray(j))
            pointCount += pc; require(pointCount <= 16384)
            st
          }
          DrawingLayerData(
            id = lo.optString("id", "layer_${i + 1}"),
            name = lo.optString("name", "Layer ${i + 1}"),
            visible = lo.optBoolean("visible", true),
            opacity = lo.optDouble("opacity", 1.0).coerceIn(0.05, 1.0),
            strokes = sList,
          )
        }
        val activeId = obj.optString("activeLayerId", parsedLayers.first().id)
        val flat = parsedLayers.flatMap { it.strokes }
        DrawingDocument(strokes = flat, active = false, redoStrokes = emptyList(), layers = parsedLayers, activeLayerId = activeId)
      } else {
        val a = JSONArray(trimmed); require(a.length() <= 256)
        var count = 0
        DrawingDocument(List(a.length()) { i ->
          val (st, pc) = decodeStroke(a.getJSONArray(i))
          count += pc; require(count <= 16384)
          st
        })
      }
    }.getOrDefault(DrawingDocument())
  }
}

object DrawingOperations {
  const val STAGE = "@stage"
  const val STORED = "savedDrawing"
  fun load(project: WorkshopProject): Map<String, DrawingDocument> =
    project.objects.filter { it.kind == ObjectKind.DRAWING_SURFACE }.associate { it.id to DrawingDocument.decode(it.properties[STORED]?.asString() ?: "[]") } + (STAGE to DrawingDocument.decode(project.stageDrawing.ifBlank { "[]" }))
  fun merge(project: WorkshopProject, saved: Map<String, String>): WorkshopProject =
    project.copy(stageDrawing = saved[STAGE] ?: project.stageDrawing, objects = project.objects.map { o ->
      if (o.kind == ObjectKind.DRAWING_SURFACE && o.id in saved) o.copy(properties = o.properties + (STORED to PropertyValue.TextVal(saved.getValue(o.id)))) else o
    })
}
