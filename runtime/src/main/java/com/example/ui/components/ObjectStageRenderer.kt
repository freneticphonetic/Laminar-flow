package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import com.example.engine.DrawingDocument
import com.example.engine.DrawingOperations
import com.example.engine.EventTrigger
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.engine.DataRecord
import com.example.engine.DataTypeSchema
import com.example.engine.ExpressionEvaluator
import com.example.engine.ObjectKind
import com.example.engine.PropertyValue
import com.example.engine.WorkshopObject
import com.example.ui.theme.WorkshopBorder
import com.example.ui.theme.WorkshopCard
import com.example.ui.theme.WorkshopCardElevated
import com.example.ui.theme.WorkshopTextPrimary
import com.example.ui.theme.WorkshopTextSecondary
import com.example.ui.theme.accentColorForToken
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Unified object stage renderer used in BOTH 01 Assemble (design mode) and Live Runner (play mode).
 * Ensures immediate WYSIWYG correspondence between editing and running.
 */
@Composable
fun WorkshopStageObjectItem(
  obj: WorkshopObject,
  stageWidthPx: Float,
  stageHeightPx: Float,
  evalContext: ExpressionEvaluator.EvalContext,
  tables: List<DataTypeSchema>,
  records: List<DataRecord>,
  isEditMode: Boolean,
  isSelected: Boolean,
  onSelect: () -> Unit,
  onDragDelta: (Float, Float) -> Unit,
  onTapInRun: () -> Unit,
  onValueChangeInRun: (PropertyValue) -> Unit,
  allObjects: List<WorkshopObject> = emptyList(),
  selectedChildId: String? = null,
  onChildSelect: (String) -> Unit = {},
  onChildDrag: (String,Float,Float) -> Unit = { _,_,_ -> },
  onInspectCurrent: () -> Unit = {},
  onChildTap: (String) -> Unit = {},
  onChildValue: (String, PropertyValue) -> Unit = { _,_ -> },
  drawings: Map<String, DrawingDocument> = emptyMap(),
  onTouch: (String, EventTrigger, com.example.engine.TouchPayload) -> Unit = { _,_,_ -> },
  onContext: ((String) -> Unit)? = null,
  onTransform: ((WorkshopObject) -> Unit)? = null,
  callbacks: RuntimeObjectCallbacks = RuntimeObjectCallbacks(),
) {
  val density = LocalDensity.current
  var dragX by remember(obj.id) { mutableFloatStateOf(0f) }
  var dragY by remember(obj.id) { mutableFloatStateOf(0f) }
  val latestDrag by rememberUpdatedState(onDragDelta)
  val latestTouch by rememberUpdatedState(onTouch)
  val latestContext by rememberUpdatedState(onContext)
  val xPx = (obj.x * stageWidthPx + dragX).roundToInt()
  val yPx = (obj.y * stageHeightPx + dragY).roundToInt()
  val widthDp = with(density) { (obj.widthFraction * stageWidthPx).toDp() }
  val heightDp = if(obj.fillHeight) with(density){(stageHeightPx*(1f-obj.y).coerceAtLeast(0f)).toDp()} else obj.heightDp.dp
  var previewPan by remember(obj.id) { mutableStateOf(Offset.Zero) }
  var previewZoom by remember(obj.id) { mutableFloatStateOf(1f) }
  var previewRotation by remember(obj.id) { mutableFloatStateOf(0f) }
  val latestTransform by rememberUpdatedState(onTransform)
  val latestObject by rememberUpdatedState(obj)

  val accentToken = obj.properties["color"]?.asString() ?: "violet"
  val accentColor = accentColorForToken(accentToken)
  val isDraggableInRun =
    !isEditMode && (obj.properties["draggable"]?.asBoolean() == true || obj.kind == ObjectKind.SPRITE)

  val borderMod =
    if (isEditMode && isSelected) {
      Modifier.border(2.dp, Color.White, RoundedCornerShape(14.dp))
    } else Modifier

  val dragMod =
    if (isEditMode && isSelected && onTransform!=null) {
      Modifier.pointerInput(obj.id,stageWidthPx,stageHeightPx) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed=false)
          val base=latestObject
          var pan=Offset.Zero; var zoom=1f; var rotation=0f
          var changed=false
          try { while(true) {
            val event=awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            if(event.changes.any{it.isConsumed}) break
            pan+=event.calculatePan()
            zoom*=event.calculateZoom()
            rotation+=event.calculateRotation()
            if(pan.getDistance()>viewConfiguration.touchSlop || kotlin.math.abs(zoom-1f)*size.width>viewConfiguration.touchSlop || kotlin.math.abs(rotation)>3f) changed=true
            if(changed) {
              previewPan=pan; previewZoom=zoom.coerceIn(.05f,20f); previewRotation=rotation
              event.changes.forEach{it.consume()}
            }
            if(event.changes.none{it.pressed}) {
              if(changed && stageWidthPx>0f && stageHeightPx>0f) {
                val newWidth=(base.widthFraction*zoom).coerceIn(.01f,1f)
                val newHeight=(base.heightDp*zoom).coerceIn(1f,4000f)
                latestTransform?.invoke(base.copy(
                  x=(base.x+pan.x/stageWidthPx+(base.widthFraction-newWidth)/2).coerceIn(0f,1f-newWidth),
                  y=(base.y+pan.y/stageHeightPx).coerceIn(0f,1f),
                  widthFraction=newWidth,heightDp=newHeight,
                  fillHeight=base.fillHeight && kotlin.math.abs(zoom-1f)<.01f,
                  rotationDegrees=(base.rotationDegrees+rotation)%360f))
              }
              break
            }
          } } finally { previewPan=Offset.Zero; previewZoom=1f; previewRotation=0f }
        }
      }
    } else if (isEditMode || isDraggableInRun) {
      Modifier.pointerInput(obj.id, stageWidthPx, stageHeightPx, isEditMode) {
        detectDragGestures(
          onDragEnd = {
            if (isEditMode && stageWidthPx > 0f && stageHeightPx > 0f)
              latestDrag(dragX / stageWidthPx, dragY / stageHeightPx)
            dragX = 0f; dragY = 0f
          },
          onDragCancel = { dragX = 0f; dragY = 0f },
        ) { change, dragAmount ->
          change.consume()
          if (stageWidthPx > 0f && stageHeightPx > 0f) {
            if (isEditMode) { dragX += dragAmount.x; dragY += dragAmount.y }
            else latestDrag(dragAmount.x / stageWidthPx, dragAmount.y / stageHeightPx)
          }
        }
      }
    } else Modifier

  Box(
    modifier =
      Modifier.offset { IntOffset(xPx, yPx) }
        .width(widthDp)
        .height(heightDp)
        .then(dragMod)
        .graphicsLayer { rotationZ=obj.rotationDegrees+previewRotation; scaleX=previewZoom; scaleY=previewZoom; translationX=previewPan.x; translationY=previewPan.y }
        .then(borderMod)
        .then(if (isEditMode && onContext!=null) Modifier.pointerInput(obj.id) {
          awaitEachGesture {
            val down=awaitFirstDown(requireUnconsumed=false,pass=androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val cancelled=withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
              while(true) {
                val c=awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.firstOrNull{it.id==down.id}
                if(c==null || !c.pressed || (c.position-down.position).getDistance()>viewConfiguration.touchSlop) break
              }
              true
            }
            if(cancelled==null) latestContext?.invoke(obj.id)
          }
        } else Modifier)
        .testTag("stage_obj_${obj.id}")
  ) {
    when (obj.kind) {
      ObjectKind.BUTTON -> {
        val label = obj.properties["text"]?.asString() ?: obj.name
        Button(
          onClick = { if (isEditMode) onSelect() else onTapInRun() },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = accentColor,
              contentColor = Color(0xFF100B1B),
            ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          Text(label, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }

      ObjectKind.TEXT_INPUT, ObjectKind.MULTILINE_INPUT -> {
        val label = obj.properties["label"]?.asString() ?: obj.name
        val placeholder = obj.properties["placeholder"]?.asString() ?: ""
        val currentVal = obj.properties["value"]?.asString() ?: ""
        if (isEditMode) {
          Surface(
            modifier = Modifier.fillMaxSize().clickable { onSelect() },
            color = WorkshopCardElevated,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, WorkshopBorder),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.Center,
            ) {
              Text(label, style = MaterialTheme.typography.labelSmall, color = accentColor)
              Text(
                text = currentVal.ifEmpty { placeholder.ifEmpty { "Text input" } },
                style = MaterialTheme.typography.bodyMedium,
                color = if (currentVal.isEmpty()) WorkshopTextSecondary else WorkshopTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        } else {
          OutlinedTextField(
            value = currentVal,
            onValueChange = { onValueChangeInRun(PropertyValue.TextVal(it)) },
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            singleLine = obj.kind == ObjectKind.TEXT_INPUT,
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accentColor,
                unfocusedBorderColor = WorkshopBorder,
                focusedContainerColor = WorkshopCardElevated,
                unfocusedContainerColor = WorkshopCardElevated,
              ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxSize(),
          )
        }
      }

      ObjectKind.LABEL -> {
        val rawFormula = obj.properties["formula"]?.asString().orEmpty()
        val display =
          if (!isEditMode && rawFormula.isNotBlank()) {
            ExpressionEvaluator.evaluateString(rawFormula, evalContext)
          } else {
            obj.properties["text"]?.asString() ?: obj.name
          }
        Surface(
          modifier =
            Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() else onTapInRun() },
          color = WorkshopCardElevated.copy(alpha = 0.7f),
          shape = RoundedCornerShape(10.dp),
        ) {
          Box(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            Text(display, style = MaterialTheme.typography.bodyLarge, color = WorkshopTextPrimary)
          }
        }
      }

      ObjectKind.TOGGLE, ObjectKind.CHECKBOX -> {
        val label = obj.properties["label"]?.asString() ?: obj.name
        val checked = obj.properties["value"]?.asBoolean() ?: false
        Surface(
          modifier = Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() },
          color = WorkshopCardElevated,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, WorkshopBorder),
        ) {
          Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (obj.kind == ObjectKind.CHECKBOX) {
              Checkbox(checked = checked, onCheckedChange = {
                if (isEditMode) onSelect() else onValueChangeInRun(PropertyValue.BoolVal(it))
              })
            } else Switch(checked = checked, onCheckedChange = {
              if (isEditMode) onSelect() else onValueChangeInRun(PropertyValue.BoolVal(it))
            })

          }
        }
      }

      ObjectKind.SLIDER -> {
        val label = obj.properties["label"]?.asString() ?: obj.name
        val minVal = (obj.properties["min"]?.asDouble(0.0) ?: 0.0).toFloat()
        val maxVal = (obj.properties["max"]?.asDouble(100.0) ?: 100.0).toFloat().coerceAtLeast(minVal + 1f)
        val curVal = (obj.properties["value"]?.asDouble(minVal.toDouble()) ?: minVal.toDouble()).toFloat().coerceIn(minVal, maxVal)
        Surface(
          modifier = Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() },
          color = WorkshopCardElevated,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, WorkshopBorder),
        ) {
          Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(label, style = MaterialTheme.typography.labelSmall, color = WorkshopTextSecondary)
              Text(
                curVal.roundToInt().toString(),
                style = MaterialTheme.typography.labelMedium,
                color = accentColor,
              )
            }
            Slider(
              value = curVal,
              onValueChange = {
                if (isEditMode) onSelect() else onValueChangeInRun(PropertyValue.NumberVal(it.roundToInt().toDouble()))
              },
              valueRange = minVal..maxVal,
              colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor),
            )
          }
        }
      }

      ObjectKind.FORMULA_BLOCK -> {
        val label = obj.properties["label"]?.asString() ?: obj.name
        val formula = obj.properties["formula"]?.asString() ?: "=0"
        val computed =
          if (isEditMode) formula else ExpressionEvaluator.evaluateString(formula, evalContext)
        Surface(
          modifier =
            Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() else onTapInRun() },
          color = accentColor.copy(alpha = 0.14f),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
        ) {
          Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
          ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = accentColor)
            Text(
              text = computed,
              style = MaterialTheme.typography.titleMedium,
              color = WorkshopTextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      ObjectKind.SCOREBOARD -> {
        val label = obj.properties["label"]?.asString() ?: "Score"
        val rawFormula = obj.properties["formula"]?.asString().orEmpty()
        val valueStr = if (!isEditMode && rawFormula.isNotBlank()) {
          ExpressionEvaluator.evaluateString(rawFormula, evalContext)
        } else {
          obj.properties["value"]?.asString() ?: "0"
        }
        Surface(
          modifier =
            Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() else onTapInRun() },
          color = accentColor.copy(alpha = 0.16f),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
        ) {
          Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = accentColor)
            Text(valueStr, style = MaterialTheme.typography.titleLarge, color = WorkshopTextPrimary)
          }
        }
      }

      ObjectKind.RECORD_LIST -> {
        val title = obj.properties["title"]?.asString() ?: obj.name
        val jsonSourceExpr = obj.properties["jsonSource"]?.asString().orEmpty()
        val jsonItems = remember(isEditMode, jsonSourceExpr, evalContext) {
          if (isEditMode || jsonSourceExpr.isBlank()) emptyList()
          else {
            val raw = ExpressionEvaluator.evaluateString(jsonSourceExpr, evalContext).trim()
            runCatching {
              val arr = org.json.JSONArray(raw)
              List(minOf(arr.length(), 200)) { idx ->
                val elem = arr.opt(idx)
                when (elem) {
                  is org.json.JSONObject -> elem.keys().asSequence().joinToString(" · ") { k -> "$k: ${elem.opt(k)}" }
                  null -> ""
                  else -> elem.toString()
                }
              }
            }.getOrDefault(emptyList())
          }
        }
        val usingJson = !isEditMode && jsonSourceExpr.isNotBlank()
        val tableId = obj.properties["tableId"]?.asString().orEmpty()
        val matchingTable = tables.firstOrNull { it.id == tableId } ?: tables.firstOrNull()
        val rows =
          if (matchingTable != null) records.filter { it.tableId == matchingTable.id }
          else records
        val itemCount = if (usingJson) jsonItems.size else rows.size
        Surface(
          modifier = Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() },
          color = WorkshopCard,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, WorkshopBorder),
        ) {
          Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(title, style = MaterialTheme.typography.labelLarge, color = accentColor)
              Text(
                "$itemCount rows",
                style = MaterialTheme.typography.labelSmall,
                color = WorkshopTextSecondary,
              )
            }
            Spacer(Modifier.height(6.dp))
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
              if (usingJson) {
                if (jsonItems.isEmpty()) {
                  Text(
                    "No JSON items yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = WorkshopTextSecondary,
                  )
                } else {
                  jsonItems.forEachIndexed { idx, line ->
                    Surface(
                      color = WorkshopCardElevated,
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).clickable {
                        onValueChangeInRun(PropertyValue.TextVal(line))
                      },
                      border = if (obj.properties["value"]?.asString() == line) BorderStroke(1.dp, accentColor) else null,
                    ) {
                      Text(
                        text = line.ifBlank { "Item ${idx + 1}" },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
              } else if (rows.isEmpty()) {
                Text(
                  "No records yet",
                  style = MaterialTheme.typography.bodySmall,
                  color = WorkshopTextSecondary,
                )
              } else {
                rows.take(200).forEach { rec ->
                  val line = rec.values.entries.joinToString(" · ") { "${it.key}: ${it.value}" }
                  Surface(
                    color = WorkshopCardElevated,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).clickable { if(isEditMode) onSelect() else onValueChangeInRun(PropertyValue.TextVal(rec.id)) },
                    border = if(obj.properties["value"]?.asString()==rec.id) BorderStroke(1.dp, accentColor) else null,
                  ) {
                    Text(
                      text = line,
                      style = MaterialTheme.typography.bodySmall,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }
      }

      ObjectKind.SPRITE,
      ObjectKind.OBSTACLE -> {
        val shape = obj.properties["shape"]?.asString() ?: "orb"
        val pixelRaw = obj.properties["pixelArt"]?.asString().orEmpty()
        val frameIdx = (obj.properties["frameIndex"]?.asDouble(0.0) ?: 0.0).toInt()
        val spriteArt = remember(pixelRaw) { com.example.engine.PixelSprite.decode(pixelRaw) }
        val bitmap = remember(obj.properties["source"]) { decodeDataUriBitmap(obj.properties["source"]?.asString().orEmpty()) }
        Box(
          modifier =
            Modifier.fillMaxSize()
              .clip(RoundedCornerShape(12.dp))
              .clickable { if (isEditMode) onSelect() else onTapInRun() },
          contentAlignment = Alignment.Center,
        ) {
          when {
            spriteArt != null -> com.example.ui.screens.PixelSpriteCanvas(spriteArt, frameIdx, Modifier.fillMaxSize())
            bitmap != null -> androidx.compose.foundation.Image(bitmap = bitmap, contentDescription = obj.name, modifier = Modifier.fillMaxSize())
            else -> Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val minDim = minOf(w, h)
            when (shape.lowercase()) {
              "star" -> {
                val path = Path()
                val cx = w / 2f
                val cy = h / 2f
                val outer = minDim * 0.44f
                val inner = outer * 0.45f
                for (i in 0 until 10) {
                  val r = if (i % 2 == 0) outer else inner
                  val angle = -PI / 2.0 + i * PI / 5.0
                  val px = cx + (r * cos(angle)).toFloat()
                  val py = cy + (r * sin(angle)).toFloat()
                  if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPath(path, color = accentColor)
              }
              "block" -> {
                drawRoundRect(
                  color = accentColor.copy(alpha = 0.25f),
                  size = size,
                  cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f, 12f),
                )
                drawRoundRect(
                  color = accentColor,
                  topLeft = Offset(4f, 4f),
                  size = androidx.compose.ui.geometry.Size(w - 8f, h - 8f),
                  cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f, 10f),
                )
              }
              "gem" -> {
                val path =
                  Path().apply {
                    moveTo(w / 2f, 4f)
                    lineTo(w - 4f, h / 2f)
                    lineTo(w / 2f, h - 4f)
                    lineTo(4f, h / 2f)
                    close()
                  }
                drawPath(path, color = accentColor)
              }
              else -> {
                drawCircle(
                  color = accentColor.copy(alpha = 0.22f),
                  radius = minDim * 0.48f,
                )
                drawCircle(
                  color = accentColor,
                  radius = minDim * 0.36f,
                )
                }
              }
            }
          }
          if (isEditMode) {
            Text(
              text = obj.name,
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF0B0A10),
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )
          }
        }
      }

      ObjectKind.CHOICE -> {
        var expanded by remember(obj.id) { mutableStateOf(false) }
        val choices = obj.properties["choices"]?.asString().orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }
        Surface(modifier = Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() else expanded = true },
          color = WorkshopCardElevated, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, WorkshopBorder)) {
          Box(Modifier.padding(12.dp)) {
            Column { Text(obj.properties["label"]?.asString() ?: obj.name, style = MaterialTheme.typography.labelSmall, color = accentColor)
              Text((obj.properties["value"]?.asString() ?: "Choose") + "  ▾", maxLines = 1) }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
              choices.forEach { choice -> DropdownMenuItem(text = { Text(choice) }, onClick = {
                expanded = false; onValueChangeInRun(PropertyValue.TextVal(choice))
              }) }
            }
          }
        }
      }
      ObjectKind.PROGRESS -> {
        val max = (obj.properties["max"]?.asDouble() ?: 100.0).coerceAtLeast(1.0)
        val rawFormula = obj.properties["formula"]?.asString().orEmpty()
        val rawVal = if (!isEditMode && rawFormula.isNotBlank()) {
          ExpressionEvaluator.evaluateNumber(rawFormula, evalContext, obj.properties["value"]?.asDouble() ?: 0.0)
        } else {
          obj.properties["value"]?.asDouble() ?: 0.0
        }
        val value = rawVal.coerceIn(0.0, max)
        Column(Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() else onTapInRun() }.padding(6.dp)) {
          Text("${obj.properties["label"]?.asString() ?: obj.name}  ${(value / max * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
          LinearProgressIndicator(progress = { (value / max).toFloat() }, modifier = Modifier.fillMaxWidth().padding(top = 7.dp), color = accentColor)
        }
      }
      ObjectKind.DRAWING_SURFACE -> {
        val document = drawings[obj.id] ?: remember(obj.properties[DrawingOperations.STORED]) { DrawingDocument.decode(obj.properties[DrawingOperations.STORED]?.asString() ?: "[]") }
        val showToolbar = !isEditMode && (obj.properties["showToolbar"]?.asBoolean() ?: false)
        val activeTool = obj.properties["brushTool"]?.asString().orEmpty().ifBlank { "pen" }
        val touchModifier = if (isEditMode) Modifier.clickable { onSelect() } else Modifier.drawingTouch(obj.id) { id, trigger, payload -> latestTouch(id, trigger, payload) }
        Surface(Modifier.fillMaxSize(), color = if (accentToken == "white") Color.White else accentColor, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, WorkshopBorder)) {
          Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().then(touchModifier)) {
              DrawingLayer(document, Modifier.fillMaxSize())
              if (isEditMode && document.visibleStrokes().isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Drawing surface", color = Color.DarkGray, style = MaterialTheme.typography.labelMedium)
              }
            }
            if (showToolbar) {
              Row(
                modifier = Modifier.fillMaxWidth().background(WorkshopCard).padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                listOf("pen", "eraser", "line", "rect", "circle").forEach { tool ->
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (activeTool == tool) accentColor.copy(alpha = 0.25f) else WorkshopCardElevated,
                    modifier = Modifier.clickable { callbacks.onDrawingQuickAction(obj.id, "tool", tool) },
                  ) {
                    Text(tool, style = MaterialTheme.typography.labelSmall, color = WorkshopTextPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
                  }
                }
                Spacer(Modifier.weight(1f))
                Text("↶", color = WorkshopTextPrimary, modifier = Modifier.clickable { callbacks.onDrawingQuickAction(obj.id, "undo", "") }.padding(horizontal = 6.dp, vertical = 4.dp))
                Text("↷", color = WorkshopTextPrimary, modifier = Modifier.clickable { callbacks.onDrawingQuickAction(obj.id, "redo", "") }.padding(horizontal = 6.dp, vertical = 4.dp))
                Text("✕", color = WorkshopTextSecondary, modifier = Modifier.clickable { callbacks.onDrawingQuickAction(obj.id, "clear", "") }.padding(horizontal = 6.dp, vertical = 4.dp))
              }
            }
          }
        }
      }
      ObjectKind.AUTHORING_CANVAS -> {
        Surface(Modifier.fillMaxSize(),color=WorkshopCard.copy(alpha=0.6f),
          shape=RoundedCornerShape(12.dp),border=BorderStroke(1.dp,accentColor)) {
          Column(Modifier.fillMaxSize().padding(5.dp)) {
            Text(obj.properties["label"]?.asString() ?: obj.name,style=MaterialTheme.typography.labelSmall,color=accentColor,
              modifier=Modifier.fillMaxWidth().clickable { if(isEditMode)onSelect() else onTapInRun() }.padding(4.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp))
              .background(WorkshopCardElevated.copy(alpha=0.4f)).clickable { if(isEditMode)onSelect() }) {
              val childWidth=with(density){maxWidth.toPx()}
              val childHeight=with(density){maxHeight.toPx()}
              val children=allObjects.filter{it.parentId==obj.id}
              if(children.isEmpty()) Text("Editable canvas",Modifier.align(Alignment.Center),color=WorkshopTextSecondary,style=MaterialTheme.typography.bodySmall)
              val childEdit=isEditMode || (obj.properties["editable"]?.asBoolean() != false)
              children.forEach { child ->
                androidx.compose.runtime.key(child.id) {
                  WorkshopStageObjectItem(child,childWidth,childHeight,evalContext,tables,records,childEdit,selectedChildId==child.id,
                    onSelect={onChildSelect(child.id)},onDragDelta={dx,dy->onChildSelect(child.id);onChildDrag(child.id,dx,dy)},
                    onTapInRun={onChildTap(child.id)},onValueChangeInRun={onChildValue(child.id,it)},drawings=drawings,onTouch=onTouch,onContext=onContext,onTransform=onTransform,callbacks=callbacks)
                }
              }
            }
          }
        }
      }
      ObjectKind.OBJECT_INSPECTOR -> {
        val selected=allObjects.firstOrNull{it.id==selectedChildId && it.parentId!=null}
        Surface(Modifier.fillMaxSize(),color=WorkshopCardElevated,shape=RoundedCornerShape(12.dp),border=BorderStroke(1.dp,WorkshopBorder)){
          Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)){
              Text(obj.properties["label"]?.asString() ?: obj.name,style=MaterialTheme.typography.labelSmall,color=accentColor)
              Text(if(isEditMode)"Select an object at runtime" else selected?.name ?: "No object selected",maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            Button(onClick={if(isEditMode)onSelect() else onInspectCurrent()},enabled=isEditMode||selected!=null){Text("Properties")}
          }
        }
      }
      ObjectKind.PANEL -> Surface(
        modifier = Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() else onTapInRun() },
        color = accentColor.copy(alpha = 0.14f), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f))
      ) { Text(obj.properties["text"]?.asString().orEmpty(), modifier = Modifier.padding(12.dp)) }
      ObjectKind.DIVIDER -> Box(Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() }, contentAlignment = Alignment.Center) {
        HorizontalDivider(color = accentColor, thickness = 2.dp)
      }
      ObjectKind.HEADING -> {
        val rawFormula = obj.properties["formula"]?.asString().orEmpty()
        val text = if (!isEditMode && rawFormula.isNotBlank()) {
          ExpressionEvaluator.evaluateString(rawFormula, evalContext)
        } else {
          obj.properties["text"]?.asString() ?: obj.name
        }
        Box(
          modifier = Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() else onTapInRun() },
          contentAlignment = Alignment.CenterStart,
        ) {
          Text(
            text = text,
            style = MaterialTheme.typography.headlineMedium,
            color = accentColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      ObjectKind.PARAGRAPH -> {
        val rawFormula = obj.properties["formula"]?.asString().orEmpty()
        val text = if (!isEditMode && rawFormula.isNotBlank()) {
          ExpressionEvaluator.evaluateString(rawFormula, evalContext)
        } else {
          obj.properties["text"]?.asString() ?: obj.name
        }
        Surface(
          modifier = Modifier.fillMaxSize().clickable { if (isEditMode) onSelect() else onTapInRun() },
          color = WorkshopCard.copy(alpha = 0.65f),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, WorkshopBorder.copy(alpha = 0.5f)),
        ) {
          Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = WorkshopTextPrimary,
            modifier = Modifier.padding(10.dp),
          )
        }
      }
      ObjectKind.MEDIA_PLAYER -> MediaPlayerStageView(obj, accentColor, isEditMode, onSelect, callbacks)
      ObjectKind.IMAGE -> ImageStageView(obj, accentColor, isEditMode, onSelect, onTapInRun)
      ObjectKind.HTTP_CLIENT -> HttpClientStageView(obj, accentColor, isEditMode, onSelect, callbacks)
      ObjectKind.FILE_STORE -> FileStoreStageView(obj, accentColor, isEditMode, onSelect, callbacks)
      ObjectKind.TIMER -> TimerStageView(obj, accentColor, isEditMode, onSelect, callbacks)
      ObjectKind.TOUCH_PAD -> TouchPadStageView(obj, accentColor, isEditMode, onSelect, onTapInRun, callbacks)
    }
  }
}
