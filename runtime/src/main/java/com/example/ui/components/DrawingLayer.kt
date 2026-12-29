package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.engine.DrawingDocument
import com.example.engine.EventTrigger
import com.example.engine.GestureTracker
import com.example.engine.TouchPayload
import com.example.ui.theme.accentColorForToken
import kotlin.math.abs
import kotlin.math.min

/** Only the uncovered stage receives stage gestures. Child controls keep their own input. */
fun Modifier.drawingTouch(id: String, callback: (String, EventTrigger, TouchPayload) -> Unit) =
  pointerInput(id) {
    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = true)
      val tracker = GestureTracker(down.uptimeMillis)
      tracker.observe(down.id.value, down.position.x, down.position.y, true, down.uptimeMillis)
      val start = down.position
      var last = start
      var activeCount = 1
      var activeIds = down.id.value.toString()
      var multi = false
      var ended = false
      var delta = Offset.Zero
      var zoom = 1f
      var angle = 0f
      fun send(trigger: EventTrigger) {
        if (size.width > 0 && size.height > 0) callback(
          id, trigger, TouchPayload(
            last.x / size.width, last.y / size.height, start.x / size.width, start.y / size.height,
            tracker.peakCount, tracker.elapsedMs, tracker.maxDistancePx / density, delta.x / density, delta.y / density, zoom, angle,
            tracker.pointerIds, activeCount, activeIds,
          )
        )
      }
      send(EventTrigger.ON_TOUCH_START)
      down.consume()
      try {
        while (true) {
          val event = awaitPointerEvent()
          if (event.changes.any { it.isConsumed }) break
          for (c in event.changes) {
            tracker.observe(c.id.value, c.position.x, c.position.y, c.pressed, c.uptimeMillis)
          }
          val pressed = event.changes.filter { it.pressed }
          tracker.concurrent(pressed.size)
          activeCount = pressed.size
          activeIds = pressed.joinToString(",") { it.id.value.toString() }
          val first = event.changes.firstOrNull { it.id == down.id }
          if (first != null) { delta = first.position - last; last = first.position }
          if (tracker.peakCount > 1 && !multi) { multi = true; send(EventTrigger.ON_TOUCH_CANCEL) }
          if (multi && pressed.size >= 2) {
            delta = event.calculatePan()
            zoom = event.calculateZoom()
            angle = event.calculateRotation()
            if (delta != Offset.Zero || zoom != 1f || angle != 0f) send(EventTrigger.ON_GESTURE_TRANSFORM)
          } else if (!multi && first?.pressed == true) send(EventTrigger.ON_TOUCH_MOVE)
          event.changes.forEach { it.consume() }
          if (pressed.isEmpty()) {
            if (!multi) {
              if (tracker.isTap(viewConfiguration.touchSlop)) send(EventTrigger.ON_GESTURE_TAP)
              send(EventTrigger.ON_TOUCH_END)
            } else if (tracker.isTap(viewConfiguration.touchSlop)) {
              send(EventTrigger.ON_GESTURE_TAP)
            }
            ended = true
            break
          }
        }
      } finally { if (!ended && !multi) send(EventTrigger.ON_TOUCH_CANCEL) }
    }
  }

@Composable
fun DrawingLayer(document: DrawingDocument, modifier: Modifier = Modifier) {
  Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
    for (stroke in document.visibleStrokes()) {
      val baseInk = when (stroke.color.lowercase()) {
        "black" -> Color.Black
        "white" -> Color.White
        else -> runCatching { Color(android.graphics.Color.parseColor(stroke.color)) }.getOrElse { accentColorForToken(stroke.color) }
      }
      val isEraser = stroke.tool.equals("eraser", ignoreCase = true)
      val ink = if (isEraser) Color.Transparent else baseInk.copy(alpha = stroke.opacity.toFloat().coerceIn(0.05f, 1f))
      val blend = if (isEraser) BlendMode.Clear else BlendMode.SrcOver
      val points = stroke.points
      val width = stroke.width.toFloat().dp.toPx()
      if (points.isEmpty()) continue
      val first = Offset((points.first().x * size.width).toFloat(), (points.first().y * size.height).toFloat())
      val last = Offset((points.last().x * size.width).toFloat(), (points.last().y * size.height).toFloat())

      when (stroke.tool.lowercase()) {
        "line" -> {
          drawLine(ink, first, last, strokeWidth = width, cap = StrokeCap.Round, blendMode = blend)
        }
        "rect" -> {
          val tl = Offset(min(first.x, last.x), min(first.y, last.y))
          val sz = Size(abs(last.x - first.x), abs(last.y - first.y))
          drawRect(ink, topLeft = tl, size = sz, style = Stroke(width = width, join = StrokeJoin.Round), blendMode = blend)
        }
        "circle" -> {
          val tl = Offset(min(first.x, last.x), min(first.y, last.y))
          val sz = Size(abs(last.x - first.x), abs(last.y - first.y))
          drawOval(ink, topLeft = tl, size = sz, style = Stroke(width = width), blendMode = blend)
        }
        else -> {
          if (points.size == 1) drawCircle(ink, width / 2, first, blendMode = blend)
          else {
            val path = Path().apply {
              moveTo(first.x, first.y)
              points.drop(1).forEach { lineTo((it.x * size.width).toFloat(), (it.y * size.height).toFloat()) }
            }
            drawPath(path, ink, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = blend)
          }
        }
      }
    }
  }
}
