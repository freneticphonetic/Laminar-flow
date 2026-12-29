package com.example.engine

import kotlin.math.abs

data class RuntimeMessage(
  val id: String = newId("msg"),
  val text: String,
  val timestamp: Long = System.currentTimeMillis(),
)

data class TraceEntry(
  val id: String = newId("trc"),
  val summary: String,
  val timestamp: Long = System.currentTimeMillis(),
)

sealed class RuntimeEffect {
  data class HttpRequest(val spec: HttpRequestSpec) : RuntimeEffect()
  data class MediaCommand(val targetObjectId: String, val command: String, val value: String = "", val extra: String = "") : RuntimeEffect()
  data class PickFile(val targetObjectId: String, val mimeType: String) : RuntimeEffect()
  data class ExportFile(val targetObjectId: String, val fileName: String, val content: String, val mimeType: String) : RuntimeEffect()
  data class SaveKv(val key: String, val value: String) : RuntimeEffect()
}

data class RuntimeState(
  val objects: List<WorkshopObject>,
  val tables: List<DataTypeSchema>,
  val records: List<DataRecord>,
  val variables: Map<String, String>,
  val messages: List<RuntimeMessage> = emptyList(),
  val traces: List<TraceEntry> = emptyList(),
  val activeCollisions: Set<String> = emptySet(),
  val soundQueue: List<Pair<Double, Int>> = emptyList(),
  val authoring: AuthoringState = AuthoringState(),
  val drawings: Map<String, DrawingDocument> = emptyMap(),
  val savedDrawings: Map<String, String> = emptyMap(),
  val drawingRevision: Long = 0,
  val touch: Map<String, String> = emptyMap(),
  val sessionValues: Map<String, Map<String, String>> = emptyMap(),
  val sessionKey: String? = null,
  val touchSnapshots: Map<String, DrawingDocument> = emptyMap(),
  val behaviorRules: List<WorkshopRule> = emptyList(),
  val callFrame: Map<String, String> = emptyMap(),
  val variableDefinitions: List<WorkshopVariable> = emptyList(),
  val pendingEffects: List<RuntimeEffect> = emptyList(),
  val timerAccumMs: Map<String, Long> = emptyMap(),
  val animAccumMs: Map<String, Long> = emptyMap(),
  val kvStore: Map<String, String> = emptyMap(),
  val eventContext: Map<String, String> = emptyMap(),
) {
  fun toEvalContext(): ExpressionEvaluator.EvalContext =
    ExpressionEvaluator.EvalContext(
      objects = objects,
      tables = tables,
      records = records,
      variables = variables + sessionKey?.let { sessionValues[it] }.orEmpty() + eventContext + touch + callFrame,
      kvStore = kvStore,
    )

  companion object {
    fun fromProject(project: WorkshopProject, initialKv: Map<String, String> = emptyMap()): RuntimeState =
      RuntimeState(
        objects = project.objects,
        drawings = DrawingOperations.load(project),
        tables = project.tables,
        records = project.records,
        variables = project.variables.associate { it.name to (if (it.persistent) it.storedValue ?: it.initialValue else it.initialValue) },
        variableDefinitions = project.variables,
        behaviorRules = project.rules.filter { it.trigger == EventTrigger.ON_BEHAVIOR_CALL },
        kvStore = initialKv,
      )
  }
}

/**
 * Deterministic interpreter for Workshop's unified Object-Property-Event-Action-Relationship
 * model. Handles UI events, expressions, loops, database mutations, physics ticks, collisions,
 * media playback, HTTP/API calls, file storage, layered drawings, timers, animations, and custom events.
 */
object WorkshopRuntime {

  private const val MAX_REPEAT_ITERATIONS = 50
  private class Budget(var remaining: Int = 1000, var exhausted: Boolean = false)

  fun startProject(project: WorkshopProject, initialKv: Map<String, String> = emptyMap()): RuntimeState {
    val initial = RuntimeState.fromProject(project, initialKv)
    return dispatchEvent(initial, project.rules, EventTrigger.ON_SCREEN_LOAD)
  }

  fun onObjectTapped(state: RuntimeState, rules: List<WorkshopRule>, objectId: String): RuntimeState {
    return dispatchEvent(state, rules, EventTrigger.ON_TAP, sourceObjectId = objectId)
  }

  fun onCustomEvent(state: RuntimeState, rules: List<WorkshopRule>, eventName: String, payload: String = ""): RuntimeState {
    val clean = eventName.trim()
    if (clean.isEmpty()) return state
    val nextCtx = state.eventContext + ("eventPayload" to payload) + ("eventName" to clean)
    return dispatchCustomEvent(state.copy(eventContext = nextCtx), rules, clean, Budget())
  }

  fun onHttpResult(state: RuntimeState, rules: List<WorkshopRule>, targetObjectId: String, result: HttpResult, responseVar: String = ""): RuntimeState {
    val updatedObjects = state.objects.map { obj ->
      if (obj.id != targetObjectId) obj
      else obj.copy(
        properties = obj.properties +
          ("status" to PropertyValue.NumberVal(result.statusCode.toDouble())) +
          ("response" to PropertyValue.TextVal(result.body)) +
          ("error" to PropertyValue.TextVal(result.error.orEmpty())) +
          ("isLoading" to PropertyValue.BoolVal(false))
      )
    }
    val nextVars = if (responseVar.isNotBlank()) state.variables + (responseVar to result.body) else state.variables
    val nextCtx = state.eventContext +
      ("httpStatus" to result.statusCode.toString()) +
      ("httpBody" to result.body) +
      ("httpError" to result.error.orEmpty())
    val updated = appendTrace(
      state.copy(objects = updatedObjects, variables = nextVars, eventContext = nextCtx),
      if (result.isSuccess) "HTTP ${result.statusCode} response received" else "HTTP error: ${result.error ?: result.statusCode}",
    )
    val trigger = if (result.isSuccess) EventTrigger.ON_HTTP_RESPONSE else EventTrigger.ON_HTTP_ERROR
    return dispatchEvent(updated, rules, trigger, sourceObjectId = targetObjectId)
  }

  fun onFilePicked(state: RuntimeState, rules: List<WorkshopRule>, targetObjectId: String, fileName: String, fileSize: Long, content: String): RuntimeState {
    val updatedObjects = state.objects.map { obj ->
      if (obj.id != targetObjectId) obj
      else obj.copy(
        properties = obj.properties +
          ("fileName" to PropertyValue.TextVal(fileName)) +
          ("fileSize" to PropertyValue.NumberVal(fileSize.toDouble())) +
          ("content" to PropertyValue.TextVal(content))
      )
    }
    val nextCtx = state.eventContext + ("fileName" to fileName) + ("fileContent" to content)
    val updated = appendTrace(state.copy(objects = updatedObjects, eventContext = nextCtx), "File selected: $fileName")
    return dispatchEvent(updated, rules, EventTrigger.ON_FILE_PICKED, sourceObjectId = targetObjectId)
  }

  fun onMediaStateChanged(
    state: RuntimeState,
    rules: List<WorkshopRule>,
    targetObjectId: String,
    isPlaying: Boolean? = null,
    positionMs: Long? = null,
    durationMs: Long? = null,
    title: String? = null,
    artist: String? = null,
    trackIndex: Int? = null,
    triggerEvent: Boolean = true,
  ): RuntimeState {
    val updatedObjects = state.objects.map { obj ->
      if (obj.id != targetObjectId) obj
      else {
        var props = obj.properties
        if (isPlaying != null) props = props + ("isPlaying" to PropertyValue.BoolVal(isPlaying))
        if (positionMs != null) props = props + ("positionMs" to PropertyValue.NumberVal(positionMs.toDouble()))
        if (durationMs != null) props = props + ("durationMs" to PropertyValue.NumberVal(durationMs.toDouble()))
        if (title != null) props = props + ("title" to PropertyValue.TextVal(title))
        if (artist != null) props = props + ("artist" to PropertyValue.TextVal(artist))
        if (trackIndex != null) props = props + ("trackIndex" to PropertyValue.NumberVal(trackIndex.toDouble()))
        obj.copy(properties = props)
      }
    }
    val next = state.copy(objects = updatedObjects)
    return if (triggerEvent) dispatchEvent(next, rules, EventTrigger.ON_MEDIA_STATE, sourceObjectId = targetObjectId, logTrace = false) else next
  }

  fun onTouch(state: RuntimeState, rules: List<WorkshopRule>, id: String, trigger: EventTrigger, x: Float, y: Float): RuntimeState =
    onTouch(state, rules, id, trigger, TouchPayload(x, y))

  fun onTouch(state: RuntimeState, rules: List<WorkshopRule>, id: String, trigger: EventTrigger, payload: TouchPayload): RuntimeState {
    if (!trigger.isTouchEvent || !payload.x.isFinite() || !payload.y.isFinite() ||
      (id != DrawingOperations.STAGE && state.objects.none { it.id == id && it.kind == ObjectKind.DRAWING_SURFACE })
    ) return state
    var current = state
    if (trigger == EventTrigger.ON_TOUCH_START) {
      current = current.copy(
        touchSnapshots = current.touchSnapshots + (id to (current.drawings[id] ?: DrawingDocument())),
        sessionValues = current.sessionValues.filterKeys { !it.startsWith("$id:") },
      )
    }
    if (trigger == EventTrigger.ON_TOUCH_CANCEL) {
      current.touchSnapshots[id]?.let { current = current.copy(drawings = current.drawings + (id to it.end())) }
    }
    current = dispatchEvent(current.copy(touch = payload.variables(id, trigger)), rules, trigger, id, logTrace = trigger != EventTrigger.ON_TOUCH_MOVE && trigger != EventTrigger.ON_GESTURE_TRANSFORM)
    if (trigger == EventTrigger.ON_TOUCH_CANCEL || trigger == EventTrigger.ON_TOUCH_END) {
      current = current.copy(touchSnapshots = current.touchSnapshots - id)
    }
    return current.copy(touch = emptyMap(), sessionKey = null)
  }

  fun onObjectValueChanged(
    state: RuntimeState,
    rules: List<WorkshopRule>,
    objectId: String,
    newValue: PropertyValue,
  ): RuntimeState {
    val updatedObjects =
      state.objects.map { obj ->
        if (obj.id == objectId) {
          obj.copy(properties = obj.properties + ("value" to newValue))
        } else obj
      }
    val nextState = state.copy(objects = updatedObjects)
    return dispatchEvent(nextState, rules, EventTrigger.ON_VALUE_CHANGE, sourceObjectId = objectId)
  }

  fun onTouchPadChange(
    state: RuntimeState,
    rules: List<WorkshopRule>,
    objectId: String,
    dx: Double,
    dy: Double,
    direction: String,
    active: Boolean,
  ): RuntimeState {
    val updatedObjects = state.objects.map { obj ->
      if (obj.id != objectId) obj
      else obj.copy(
        properties = obj.properties +
          ("dx" to PropertyValue.NumberVal(dx)) +
          ("dy" to PropertyValue.NumberVal(dy)) +
          ("direction" to PropertyValue.TextVal(direction)) +
          ("active" to PropertyValue.BoolVal(active)) +
          ("value" to PropertyValue.TextVal(direction))
      )
    }
    return dispatchEvent(state.copy(objects = updatedObjects), rules, EventTrigger.ON_VALUE_CHANGE, sourceObjectId = objectId, logTrace = active)
  }

  fun onObjectPropertyChanged(state: RuntimeState, objectId: String, key: String, value: PropertyValue): RuntimeState {
    return state.copy(
      objects = state.objects.map { obj ->
        if (obj.id == objectId) obj.copy(properties = obj.properties + (key to value)) else obj
      }
    )
  }

  /** Shared toolbar action handler for DRAWING_SURFACE used by both Workshop and standalone APKs. */
  fun applyDrawingQuickAction(state: RuntimeState, objectId: String, command: String, value: String): RuntimeState {
    if (command == "tool") {
      return onObjectPropertyChanged(state, objectId, "brushTool", PropertyValue.TextVal(value))
    }
    val doc = state.drawings[objectId] ?: DrawingDocument()
    val updatedDoc = when (command) {
      "undo" -> doc.undo()
      "redo" -> doc.redo()
      "clear" -> doc.clearActiveLayer()
      else -> return state
    }
    if (updatedDoc == doc) return state
    return state.copy(
      drawings = state.drawings + (objectId to updatedDoc),
      savedDrawings = state.savedDrawings + (objectId to updatedDoc.encode()),
      drawingRevision = state.drawingRevision + 1,
    )
  }

  fun onObjectDraggedBy(state: RuntimeState, objectId: String, dx: Float, dy: Float): RuntimeState {
    val obj = state.objects.firstOrNull { it.id == objectId } ?: return state
    if (AuthoringOperations.isCanvasChild(state.objects, obj)) return AuthoringOperations.mutate(state, AuthoringOperations.update(state.objects, AuthoringOperations.move(obj, dx, dy)))
    return onObjectDragged(state, objectId, obj.x + dx, obj.y + dy)
  }

  fun onObjectDragged(
    state: RuntimeState,
    objectId: String,
    newX: Float,
    newY: Float,
  ): RuntimeState {
    val updatedObjects =
      state.objects.map { obj ->
        if (obj.id == objectId) {
          obj.copy(
            x = newX.coerceIn(0.01f, (1f - obj.widthFraction).coerceAtLeast(0.05f)),
            y = newY.coerceIn(0.01f, 0.88f),
          )
        } else obj
      }
    return state.copy(objects = updatedObjects)
  }

  fun stepFrame(
    state: RuntimeState,
    rules: List<WorkshopRule>,
    dtSeconds: Float,
    stageHeightDp: Float = 480f,
  ): RuntimeState {
    val dtMs = (dtSeconds * 1000f).toLong().coerceAtLeast(0L)
    val nextTimerAccum = state.timerAccumMs.toMutableMap()
    val nextAnimAccum = state.animAccumMs.toMutableMap()
    val firedTimers = mutableListOf<String>()

    // 1. Advance physics objects, timers, and sprite frame animations
    val movedObjects =
      state.objects.map { obj ->
        if (obj.parentId != null) return@map obj
        var updatedObj = obj

        // Timer ticking
        if (obj.kind == ObjectKind.TIMER && obj.properties["running"]?.asBoolean() == true) {
          val interval = (obj.properties["intervalMs"]?.asDouble(1000.0) ?: 1000.0).toLong().coerceAtLeast(50L)
          val repeat = obj.properties["repeat"]?.asBoolean() != false
          val acc = (nextTimerAccum[obj.id] ?: 0L) + dtMs
          if (acc >= interval) {
            val ticks = (obj.properties["ticks"]?.asDouble(0.0) ?: 0.0) + 1.0
            nextTimerAccum[obj.id] = if (repeat) acc % interval else 0L
            updatedObj = updatedObj.copy(
              properties = updatedObj.properties +
                ("ticks" to PropertyValue.NumberVal(ticks)) +
                ("value" to PropertyValue.NumberVal(ticks)) +
                ("running" to PropertyValue.BoolVal(repeat))
            )
            firedTimers += obj.id
          } else {
            nextTimerAccum[obj.id] = acc
          }
        }

        // Pixel sprite animation stepping
        if ((obj.kind == ObjectKind.IMAGE || obj.kind == ObjectKind.SPRITE) && obj.properties["animating"]?.asBoolean() == true) {
          val sprite = PixelSprite.decode(obj.properties["pixelArt"]?.asString().orEmpty())
          if (sprite != null && sprite.frames.size > 1) {
            val fps = (obj.properties["fps"]?.asDouble(6.0) ?: 6.0).coerceIn(0.5, 60.0)
            val frameDurationMs = (1000.0 / fps).toLong().coerceAtLeast(16L)
            val loop = obj.properties["loop"]?.asBoolean() != false
            val acc = (nextAnimAccum[obj.id] ?: 0L) + dtMs
            if (acc >= frameDurationMs) {
              nextAnimAccum[obj.id] = acc % frameDurationMs
              val curIdx = (obj.properties["frameIndex"]?.asDouble(0.0) ?: 0.0).toInt()
              val nextIdx = curIdx + 1
              if (nextIdx >= sprite.frames.size && !loop) {
                updatedObj = updatedObj.copy(
                  properties = updatedObj.properties +
                    ("frameIndex" to PropertyValue.NumberVal(sprite.frames.lastIndex.toDouble())) +
                    ("animating" to PropertyValue.BoolVal(false))
                )
              } else {
                updatedObj = updatedObj.copy(
                  properties = updatedObj.properties +
                    ("frameIndex" to PropertyValue.NumberVal((nextIdx % sprite.frames.size).toDouble()))
                )
              }
            } else {
              nextAnimAccum[obj.id] = acc
            }
          }
        }

        // Rotation animation stepping (degrees per second)
        val rotSpeed = updatedObj.properties["rotationSpeed"]?.asDouble(0.0) ?: 0.0
        if (abs(rotSpeed) > 1e-4) {
          updatedObj = updatedObj.copy(
            rotationDegrees = ((updatedObj.rotationDegrees + (rotSpeed * dtSeconds).toFloat()) % 360f)
          )
        }

        // Velocity & bounce physics
        val vx = updatedObj.properties["vx"]?.asDouble() ?: 0.0
        val vy = updatedObj.properties["vy"]?.asDouble() ?: 0.0
        if (abs(vx) < 1e-5 && abs(vy) < 1e-5) {
          updatedObj
        } else {
          var nextVx = vx
          var nextVy = vy
          var nextX = updatedObj.x + (vx * dtSeconds).toFloat()
          var nextY = updatedObj.y + (vy * dtSeconds).toFloat()
          val maxX = (1f - updatedObj.widthFraction).coerceAtLeast(0.05f)
          val heightFraction = (updatedObj.heightDp / stageHeightDp).coerceIn(0.06f, 0.4f)
          val maxY = (1f - heightFraction).coerceAtLeast(0.1f)

          if (nextX <= 0f) {
            nextX = 0f
            nextVx = abs(vx)
          } else if (nextX >= maxX) {
            nextX = maxX
            nextVx = -abs(vx)
          }
          if (nextY <= 0f) {
            nextY = 0f
            nextVy = abs(vy)
          } else if (nextY >= maxY) {
            nextY = maxY
            nextVy = -abs(vy)
          }
          updatedObj.copy(
            x = nextX,
            y = nextY,
            properties =
              updatedObj.properties +
                ("vx" to PropertyValue.NumberVal(nextVx)) +
                ("vy" to PropertyValue.NumberVal(nextVy)),
          )
        }
      }

    var current = state.copy(
      objects = movedObjects,
      soundQueue = emptyList(),
      timerAccumMs = nextTimerAccum,
      animAccumMs = nextAnimAccum,
    )

    // 2. Run ON_TIMER_TICK rules for fired timers
    for (timerId in firedTimers) {
      current = dispatchEvent(current, rules, EventTrigger.ON_TIMER_TICK, sourceObjectId = timerId, logTrace = false)
    }

    // 3. Run ON_TICK rules
    current = dispatchEvent(current, rules, EventTrigger.ON_TICK, logTrace = false)

    // 4. Detect AABB collisions and trigger ON_COLLISION on rising edge
    val collisionRules = rules.filter { it.enabled && it.trigger == EventTrigger.ON_COLLISION }
    val newActiveCollisions = mutableSetOf<String>()
    val budget = Budget()
    for (rule in collisionRules) {
      val a = current.objects.firstOrNull { it.id == rule.sourceObjectId } ?: continue
      val b = current.objects.firstOrNull { it.id == rule.secondaryObjectId } ?: continue
      if (isOverlapping(a, b, stageHeightDp)) {
        val pairKey = "${rule.id}:${a.id}:${b.id}"
        newActiveCollisions += pairKey
        if (pairKey !in current.activeCollisions) {
          val condOk =
            rule.condition == null ||
              ExpressionEvaluator.evaluateCondition(rule.condition, current.toEvalContext())
          if (condOk) {
            current =
              executeActions(
                current,
                rule.actions,
                rules = rules,
                traceHeader = "Collision: ${a.name} touched ${b.name}",
                budget = budget,
              )
          }
        }
      }
    }
    return current.copy(activeCollisions = newActiveCollisions)
  }

  private fun isOverlapping(a: WorkshopObject, b: WorkshopObject, stageHeightDp: Float): Boolean {
    val aH = (a.heightDp / stageHeightDp).coerceIn(0.05f, 0.5f)
    val bH = (b.heightDp / stageHeightDp).coerceIn(0.05f, 0.5f)
    val overlapX = a.x < b.x + b.widthFraction && a.x + a.widthFraction > b.x
    val overlapY = a.y < b.y + bH && a.y + aH > b.y
    return overlapX && overlapY
  }

  fun dispatchEvent(
    state: RuntimeState,
    rules: List<WorkshopRule>,
    trigger: EventTrigger,
    sourceObjectId: String = "",
    logTrace: Boolean = true,
  ): RuntimeState {
    if (trigger == EventTrigger.ON_BEHAVIOR_CALL || trigger == EventTrigger.ON_CUSTOM_EVENT) return state
    var current = state
    val matching =
      rules.filter { rule ->
        rule.enabled &&
          rule.trigger == trigger &&
          (trigger == EventTrigger.ON_SCREEN_LOAD ||
            trigger == EventTrigger.ON_TICK ||
            rule.sourceObjectId == sourceObjectId ||
            (trigger == EventTrigger.ON_HTTP_RESPONSE && rule.sourceObjectId.isBlank()) ||
            (trigger == EventTrigger.ON_HTTP_ERROR && rule.sourceObjectId.isBlank()) ||
            (trigger == EventTrigger.ON_FILE_PICKED && rule.sourceObjectId.isBlank()) ||
            (trigger == EventTrigger.ON_MEDIA_STATE && rule.sourceObjectId.isBlank()))
      }
    val budget = Budget()
    for (rule in matching) {
      current = current.copy(sessionKey = if (trigger.isTouchEvent) "$sourceObjectId:${rule.behaviorName.ifBlank { "_default" }}" else null)
      val condOk =
        rule.condition == null ||
          ExpressionEvaluator.evaluateCondition(rule.condition, current.toEvalContext())
      if (logTrace && trigger.isTouchEvent) current = appendTrace(current, "${trigger.name}: ${current.touch.entries.joinToString { "${it.key}=${it.value}" }}; condition=$condOk")
      if (condOk) {
        val srcName =
          current.objects.firstOrNull { it.id == rule.sourceObjectId }?.name ?: trigger.phrase
        val header = if (logTrace) "When $srcName ${trigger.phrase}" else null
        current = executeActions(current, rule.actions, rules = rules, traceHeader = header, budget = budget)
      }
    }
    return current.copy(sessionKey = null)
  }

  private fun dispatchCustomEvent(state: RuntimeState, rules: List<WorkshopRule>, eventName: String, budget: Budget): RuntimeState {
    var current = state
    val matching = rules.filter { it.enabled && it.trigger == EventTrigger.ON_CUSTOM_EVENT && it.behaviorName.equals(eventName, ignoreCase = true) }
    for (rule in matching) {
      val condOk = rule.condition == null || ExpressionEvaluator.evaluateCondition(rule.condition, current.toEvalContext())
      if (condOk) {
        current = executeActions(current, rule.actions, rules = rules, traceHeader = "Custom event \"$eventName\"", budget = budget)
      }
      if (budget.exhausted) break
    }
    return current
  }

  private fun executeActions(
    initialState: RuntimeState,
    actions: List<ActionStep>,
    rules: List<WorkshopRule> = emptyList(),
    traceHeader: String?,
    budget: Budget,
  ): RuntimeState {
    var current = initialState
    if (traceHeader != null && actions.isNotEmpty()) {
      current = appendTrace(current, traceHeader)
    }
    for (step in actions) {
      if (traceHeader != null) current = appendTrace(current, "${step.type.label}: ${step.targetId} ${step.propertyKey}")
      current = executeSingleStep(current, step, rules, budget, 0)
      if (budget.exhausted) break
    }
    return current
  }

  private fun executeSingleStep(state: RuntimeState, step: ActionStep, rules: List<WorkshopRule>, budget: Budget, depth: Int): RuntimeState {
    if (budget.remaining-- <= 0 || depth > 16) {
      if (budget.exhausted) return state
      budget.exhausted = true
      return appendTrace(state.copy(messages = (state.messages + RuntimeMessage(text = "Execution limit reached")).takeLast(4)), "Execution budget exceeded")
    }
    val ctx = state.toEvalContext()
    val resolvedTarget = AuthoringOperations.resolve(state, step.targetId)
    return when (step.type) {
      ActionType.CALL_BEHAVIOR -> {
        val rule = state.behaviorRules.firstOrNull { it.id == step.targetId && it.enabled }
          ?: return appendTrace(state, "Missing or disabled behavior ${step.targetId}")
        val target = if (step.secondaryExpr == "@behaviorTarget") state.callFrame["behaviorTarget"].orEmpty() else step.secondaryExpr
        if (target.isNotBlank() && target != DrawingOperations.STAGE && state.objects.none { it.id == target })
          return appendTrace(state, "Invalid behavior target: $target")
        val input = ExpressionEvaluator.evaluateString(step.expression, ctx)
        if (!CapabilityRegistry.validVariableValue(rule.behaviorInputType, input)) return appendTrace(state, "Invalid ${rule.behaviorInputType} behavior input")
        val frame = mapOf("behaviorInput" to input, "behaviorTarget" to target)
        var acc = state.copy(callFrame = frame)
        if (rule.condition == null || ExpressionEvaluator.evaluateCondition(rule.condition, acc.toEvalContext())) {
          acc = appendTrace(acc, "Call behavior ${rule.behaviorName.ifBlank { rule.id }}")
          for (child in rule.actions) {
            acc = executeSingleStep(acc, child, rules, budget, depth + 1)
            if (budget.exhausted) break
          }
        }
        acc.copy(callFrame = state.callFrame)
      }
      ActionType.UPDATE_RECORD, ActionType.DELETE_RECORD -> {
        val table = state.tables.firstOrNull { it.id == step.targetId } ?: return appendTrace(state, "Missing data type")
        val id = ExpressionEvaluator.evaluateString(step.expression, ctx)
        val rec = state.records.firstOrNull { it.id == id && it.tableId == table.id } ?: return appendTrace(state, "No selected record in ${table.name}")
        if (step.type == ActionType.DELETE_RECORD) appendTrace(state.copy(records = state.records.filterNot { it.id == rec.id }), "Deleted record $id")
        else {
          val field = table.fields.firstOrNull { it.name == step.propertyKey || it.id == step.propertyKey } ?: return appendTrace(state, "Unknown field ${step.propertyKey}")
          val value = ExpressionEvaluator.evaluateString(step.secondaryExpr, ctx)
          if (!CapabilityRegistry.validFieldValue(field, value, state.records)) return appendTrace(state, "Invalid ${field.type.label} value for ${field.name}")
          appendTrace(state.copy(records = state.records.map { if (it.id == id) it.copy(values = it.values + (field.name to value)) else it }), "Updated ${table.name}.${field.name}")
        }
      }
      ActionType.FOR_EACH_RECORD -> {
        if (state.tables.none { it.id == step.targetId }) return appendTrace(state, "Missing data type")
        val rows = state.records.filter { it.tableId == step.targetId }
        var acc = state
        if (rows.size > MAX_REPEAT_ITERATIONS) acc = appendTrace(acc, "For each limited to $MAX_REPEAT_ITERATIONS records")
        for (rec in rows.take(MAX_REPEAT_ITERATIONS)) {
          acc = acc.copy(callFrame = state.callFrame + ("recordId" to rec.id))
          for (child in step.nestedSteps) {
            acc = executeSingleStep(acc, child, rules, budget, depth + 1)
            if (budget.exhausted) break
          }
          if (budget.exhausted) break
        }
        acc.copy(callFrame = state.callFrame)
      }
      ActionType.CREATE_RECORD -> {
        val table = state.tables.firstOrNull { it.id == step.targetId } ?: return state
        val evaluatedValues =
          step.fieldMappings.mapValues { (_, expr) ->
            ExpressionEvaluator.evaluateString(expr, ctx)
          }
        val newRecord = DataRecord(tableId = table.id, values = evaluatedValues)
        val summary = "Created ${table.name} record"
        appendTrace(state.copy(records = listOf(newRecord) + state.records), summary)
      }
      ActionType.SET_PROPERTY -> {
        val evalStr = ExpressionEvaluator.evaluateString(step.expression, ctx)
        val updated =
          state.objects.map { obj ->
            if (obj.id != resolvedTarget) obj
            else {
              val existing = obj.properties[step.propertyKey]
              val newVal =
                when (existing) {
                  is PropertyValue.NumberVal ->
                    PropertyValue.NumberVal(evalStr.toDoubleOrNull() ?: existing.value)
                  is PropertyValue.BoolVal ->
                    PropertyValue.BoolVal(evalStr.equals("true", true) || evalStr == "1")
                  is PropertyValue.ColorVal -> PropertyValue.ColorVal(evalStr)
                  else -> PropertyValue.TextVal(evalStr)
                }
              obj.copy(properties = obj.properties + (step.propertyKey to newVal))
            }
          }
        if (state.objects.any { it.id == resolvedTarget && AuthoringOperations.isCanvasChild(state.objects, it) }) AuthoringOperations.mutate(state, updated) else state.copy(objects = updated)
      }
      ActionType.INCREMENT_PROPERTY -> {
        val delta = ExpressionEvaluator.evaluateNumber(step.expression, ctx, fallback = 1.0)
        val updated =
          state.objects.map { obj ->
            if (obj.id != resolvedTarget) obj
            else {
              val cur = obj.properties[step.propertyKey]?.asDouble() ?: 0.0
              obj.copy(
                properties =
                  obj.properties + (step.propertyKey to PropertyValue.NumberVal(cur + delta))
              )
            }
          }
        if (state.objects.any { it.id == resolvedTarget && AuthoringOperations.isCanvasChild(state.objects, it) }) AuthoringOperations.mutate(state, updated) else state.copy(objects = updated)
      }
      ActionType.SET_VARIABLE -> {
        val evalStr = ExpressionEvaluator.evaluateString(step.expression, ctx)
        val def = state.variableDefinitions.firstOrNull { it.name == step.targetId }
        if (def != null && !CapabilityRegistry.validVariableValue(def.valueType, evalStr)) appendTrace(state, "Invalid ${def.valueType} value for ${def.name}")
        else state.copy(variables = state.variables + (step.targetId to evalStr))
      }
      ActionType.SET_LOCAL_VALUE -> {
        if (state.callFrame.isEmpty() || step.targetId in setOf("behaviorInput", "behaviorTarget", "recordId") || step.targetId.isBlank()) return appendTrace(state, "Local values require a call or collection scope; reserved names are read-only")
        state.copy(callFrame = state.callFrame + (step.targetId to ExpressionEvaluator.evaluateString(step.expression, ctx)))
      }
      ActionType.SET_SESSION_VALUE -> {
        val key = state.sessionKey ?: return appendTrace(state, "Session values require a touch event")
        val value = ExpressionEvaluator.evaluateString(step.expression, ctx)
        appendTrace(state.copy(sessionValues = state.sessionValues + (key to (state.sessionValues[key].orEmpty() + (step.targetId to value)))), "Session ${step.targetId} = $value")
      }
      ActionType.SHOW_MESSAGE -> {
        val text = ExpressionEvaluator.evaluateString(step.expression, ctx)
        val msg = RuntimeMessage(text = text)
        appendTrace(
          state.copy(messages = (state.messages + msg).takeLast(4)),
          "Display \"$text\"",
        )
      }
      ActionType.MOVE_OBJECT -> {
        val dx = ExpressionEvaluator.evaluateNumber(step.expression, ctx, 0.0).toFloat()
        val dy = ExpressionEvaluator.evaluateNumber(step.secondaryExpr, ctx, 0.0).toFloat()
        val updated =
          state.objects.map { obj ->
            if (obj.id != resolvedTarget) obj
            else {
              val maxX = (1f - obj.widthFraction).coerceAtLeast(0.05f)
              obj.copy(
                x = (obj.x + dx).coerceIn(0.01f, maxX),
                y = (obj.y + dy).coerceIn(0.01f, 0.88f),
              )
            }
          }
        if (state.objects.any { it.id == resolvedTarget && AuthoringOperations.isCanvasChild(state.objects, it) }) AuthoringOperations.mutate(state, updated) else state.copy(objects = updated)
      }
      ActionType.CLEAR_INPUT -> {
        val updated =
          state.objects.map { obj ->
            if (obj.id != resolvedTarget) obj
            else obj.copy(properties = obj.properties + ("value" to PropertyValue.TextVal("")))
          }
        if (state.objects.any { it.id == resolvedTarget && AuthoringOperations.isCanvasChild(state.objects, it) }) AuthoringOperations.mutate(state, updated) else state.copy(objects = updated)
      }
      ActionType.PLAY_TONE -> {
        val freq = ExpressionEvaluator.evaluateNumber(step.expression, ctx, 587.33)
        val dur = ExpressionEvaluator.evaluateNumber(step.secondaryExpr, ctx, 120.0).toInt()
        state.copy(soundQueue = state.soundQueue + (freq to dur))
      }
      ActionType.CREATE_OBJECT -> {
        val kind = runCatching { ObjectKind.valueOf(step.propertyKey) }.getOrNull()
        val made = runCatching { AuthoringOperations.create(state.objects, requireNotNull(kind), requireNotNull(resolvedTarget), ExpressionEvaluator.evaluateString(step.expression, ctx)) }
        if (made.isFailure) appendTrace(state.copy(messages = (state.messages + RuntimeMessage(text = made.exceptionOrNull()?.message ?: "Cannot create object")).takeLast(4)), "Create object failed")
        else {
          val obj = made.getOrThrow(); val changed = AuthoringOperations.mutate(state, state.objects + obj)
          appendTrace(changed.copy(authoring = changed.authoring.copy(lastCreatedId = obj.id)), "Created ${obj.name}")
        }
      }
      ActionType.SELECT_OBJECT -> AuthoringOperations.select(state, step.targetId)
      ActionType.OPEN_INSPECTOR -> AuthoringOperations.inspect(state, step.targetId)
      ActionType.SAVE_DEFINITION -> appendTrace(state.copy(authoring = state.authoring.copy(savedChildren = AuthoringOperations.children(state.objects), saveRevision = state.authoring.saveRevision + 1)), "Saved authored objects")
      ActionType.UNDO_AUTHORING -> AuthoringOperations.undo(state)
      ActionType.DELETE_OBJECT -> {
        if (state.objects.any { it.id == resolvedTarget && AuthoringOperations.isCanvasChild(state.objects, it) })
          AuthoringOperations.mutate(state, AuthoringOperations.delete(state.objects, resolvedTarget!!)) else state
      }
      ActionType.BEGIN_PATH, ActionType.APPEND_POINT, ActionType.END_PATH, ActionType.CLEAR_DRAWING,
      ActionType.UNDO_DRAWING, ActionType.REDO_DRAWING, ActionType.CANCEL_PATH, ActionType.SAVE_DRAWING,
      ActionType.ADD_LAYER, ActionType.SELECT_LAYER, ActionType.SET_LAYER_VISIBLE, ActionType.DELETE_LAYER -> {
        val surface = state.objects.firstOrNull { it.id == resolvedTarget && it.kind == ObjectKind.DRAWING_SURFACE }
        val surfaceId = if (resolvedTarget == DrawingOperations.STAGE) DrawingOperations.STAGE else surface?.id ?: return state
        val doc = state.drawings[surfaceId] ?: DrawingDocument()
        if (step.type == ActionType.SAVE_DRAWING) {
          return state.copy(savedDrawings = state.savedDrawings + (surfaceId to doc.encode()), drawingRevision = state.drawingRevision + 1)
        }
        val x = ExpressionEvaluator.evaluateNumber(step.expression.ifBlank { "touchX" }, ctx, Double.NaN)
        val y = ExpressionEvaluator.evaluateNumber(step.secondaryExpr.ifBlank { "touchY" }, ctx, Double.NaN)
        val point = if (x.isFinite() && y.isFinite()) DrawingPoint(x.coerceIn(0.0, 1.0), y.coerceIn(0.0, 1.0)) else null
        val next = when (step.type) {
          ActionType.BEGIN_PATH -> if (point != null) doc.begin(
            point,
            step.fieldMappings["color"]?.takeIf { it.isNotBlank() }?.let { ExpressionEvaluator.evaluateString(it, ctx) } ?: surface?.properties?.get("brushColor")?.asString() ?: "violet",
            step.fieldMappings["width"]?.takeIf { it.isNotBlank() }?.let { ExpressionEvaluator.evaluateNumber(it, ctx, 4.0) } ?: surface?.properties?.get("strokeWidth")?.asDouble() ?: 4.0,
            step.fieldMappings["tool"]?.takeIf { it.isNotBlank() }?.let { ExpressionEvaluator.evaluateString(it, ctx) } ?: surface?.properties?.get("brushTool")?.asString() ?: "pen",
            step.fieldMappings["opacity"]?.takeIf { it.isNotBlank() }?.let { ExpressionEvaluator.evaluateNumber(it, ctx, 1.0) } ?: surface?.properties?.get("brushOpacity")?.asDouble() ?: 1.0,
          ) else doc
          ActionType.APPEND_POINT -> if (point != null) doc.append(point) else doc
          ActionType.END_PATH -> doc.end()
          ActionType.CLEAR_DRAWING -> DrawingDocument()
          ActionType.UNDO_DRAWING -> doc.undo()
          ActionType.REDO_DRAWING -> doc.redo()
          ActionType.CANCEL_PATH -> doc.cancel()
          ActionType.ADD_LAYER -> doc.addLayer(ExpressionEvaluator.evaluateString(step.expression, ctx))
          ActionType.SELECT_LAYER -> doc.selectLayer(ExpressionEvaluator.evaluateString(step.expression, ctx))
          ActionType.SET_LAYER_VISIBLE -> doc.setLayerVisibility(ExpressionEvaluator.evaluateString(step.expression, ctx), ExpressionEvaluator.evaluateString(step.secondaryExpr, ctx).let { it.equals("true", true) || it == "1" })
          ActionType.DELETE_LAYER -> doc.deleteLayer(ExpressionEvaluator.evaluateString(step.expression, ctx))
          else -> doc
        }
        state.copy(drawings = state.drawings + (surfaceId to next))
      }
      ActionType.SET_BRUSH -> {
        val surface = state.objects.firstOrNull { it.id == resolvedTarget && it.kind == ObjectKind.DRAWING_SURFACE } ?: return state
        var props = surface.properties
        if (step.expression.isNotBlank()) props = props + ("brushColor" to PropertyValue.TextVal(ExpressionEvaluator.evaluateString(step.expression, ctx)))
        if (step.secondaryExpr.isNotBlank()) props = props + ("strokeWidth" to PropertyValue.NumberVal(ExpressionEvaluator.evaluateNumber(step.secondaryExpr, ctx, 4.0).coerceIn(0.5, 64.0)))
        step.fieldMappings["tool"]?.takeIf { it.isNotBlank() }?.let { props = props + ("brushTool" to PropertyValue.TextVal(ExpressionEvaluator.evaluateString(it, ctx))) }
        step.fieldMappings["opacity"]?.takeIf { it.isNotBlank() }?.let { props = props + ("brushOpacity" to PropertyValue.NumberVal(ExpressionEvaluator.evaluateNumber(it, ctx, 1.0).coerceIn(0.05, 1.0))) }
        state.copy(objects = state.objects.map { if (it.id == surface.id) it.copy(properties = props) else it })
      }
      // --- Media Actions ---
      ActionType.MEDIA_LOAD -> {
        val player = state.objects.firstOrNull { it.id == resolvedTarget && it.kind == ObjectKind.MEDIA_PLAYER } ?: return state
        val url = ExpressionEvaluator.evaluateString(step.expression, ctx)
        val title = ExpressionEvaluator.evaluateString(step.secondaryExpr, ctx).ifBlank { url.substringAfterLast('/').substringBefore('?').ifBlank { "Media" } }
        val updated = state.objects.map {
          if (it.id != player.id) it
          else it.copy(properties = it.properties + ("url" to PropertyValue.TextVal(url)) + ("title" to PropertyValue.TextVal(title)) + ("positionMs" to PropertyValue.NumberVal(0.0)))
        }
        state.copy(objects = updated, pendingEffects = state.pendingEffects + RuntimeEffect.MediaCommand(player.id, "load", url, title))
      }
      ActionType.MEDIA_PLAY -> {
        val player = state.objects.firstOrNull { it.id == resolvedTarget && it.kind == ObjectKind.MEDIA_PLAYER } ?: return state
        val updated = state.objects.map { if (it.id != player.id) it else it.copy(properties = it.properties + ("isPlaying" to PropertyValue.BoolVal(true))) }
        state.copy(objects = updated, pendingEffects = state.pendingEffects + RuntimeEffect.MediaCommand(player.id, "play"))
      }
      ActionType.MEDIA_PAUSE -> {
        val player = state.objects.firstOrNull { it.id == resolvedTarget && it.kind == ObjectKind.MEDIA_PLAYER } ?: return state
        val updated = state.objects.map { if (it.id != player.id) it else it.copy(properties = it.properties + ("isPlaying" to PropertyValue.BoolVal(false))) }
        state.copy(objects = updated, pendingEffects = state.pendingEffects + RuntimeEffect.MediaCommand(player.id, "pause"))
      }
      ActionType.MEDIA_STOP -> {
        val player = state.objects.firstOrNull { it.id == resolvedTarget && it.kind == ObjectKind.MEDIA_PLAYER } ?: return state
        val updated = state.objects.map { if (it.id != player.id) it else it.copy(properties = it.properties + ("isPlaying" to PropertyValue.BoolVal(false)) + ("positionMs" to PropertyValue.NumberVal(0.0))) }
        state.copy(objects = updated, pendingEffects = state.pendingEffects + RuntimeEffect.MediaCommand(player.id, "stop"))
      }
      ActionType.MEDIA_SEEK -> {
        val player = state.objects.firstOrNull { it.id == resolvedTarget && it.kind == ObjectKind.MEDIA_PLAYER } ?: return state
        val posMs = ExpressionEvaluator.evaluateNumber(step.expression, ctx, 0.0).toLong().coerceAtLeast(0L)
        val updated = state.objects.map { if (it.id != player.id) it else it.copy(properties = it.properties + ("positionMs" to PropertyValue.NumberVal(posMs.toDouble()))) }
        state.copy(objects = updated, pendingEffects = state.pendingEffects + RuntimeEffect.MediaCommand(player.id, "seek", posMs.toString()))
      }
      ActionType.MEDIA_SET_VOLUME -> {
        val player = state.objects.firstOrNull { it.id == resolvedTarget && it.kind == ObjectKind.MEDIA_PLAYER } ?: return state
        val vol = ExpressionEvaluator.evaluateNumber(step.expression, ctx, 0.8).coerceIn(0.0, 1.0)
        val updated = state.objects.map { if (it.id != player.id) it else it.copy(properties = it.properties + ("volume" to PropertyValue.NumberVal(vol))) }
        state.copy(objects = updated, pendingEffects = state.pendingEffects + RuntimeEffect.MediaCommand(player.id, "volume", vol.toString()))
      }
      ActionType.MEDIA_NEXT, ActionType.MEDIA_PREV -> {
        val player = state.objects.firstOrNull { it.id == resolvedTarget && it.kind == ObjectKind.MEDIA_PLAYER } ?: return state
        val tracks = MediaPlaylistCodec.decode(player.properties["playlist"]?.asString().orEmpty())
        if (tracks.isEmpty()) return state
        val cur = (player.properties["trackIndex"]?.asDouble(0.0) ?: 0.0).toInt()
        val nextIdx = if (step.type == ActionType.MEDIA_NEXT) (cur + 1) % tracks.size else (cur - 1 + tracks.size) % tracks.size
        val track = tracks[nextIdx]
        val updated = state.objects.map {
          if (it.id != player.id) it
          else it.copy(
            properties = it.properties +
              ("trackIndex" to PropertyValue.NumberVal(nextIdx.toDouble())) +
              ("url" to PropertyValue.TextVal(track.uri)) +
              ("title" to PropertyValue.TextVal(track.title)) +
              ("artist" to PropertyValue.TextVal(track.artist)) +
              ("positionMs" to PropertyValue.NumberVal(0.0))
          )
        }
        val cmd = if (step.type == ActionType.MEDIA_NEXT) "next" else "prev"
        state.copy(objects = updated, pendingEffects = state.pendingEffects + RuntimeEffect.MediaCommand(player.id, cmd, track.uri, track.title))
      }
      ActionType.MEDIA_ADD_TRACK -> {
        val player = state.objects.firstOrNull { it.id == resolvedTarget && it.kind == ObjectKind.MEDIA_PLAYER } ?: return state
        val url = ExpressionEvaluator.evaluateString(step.expression, ctx)
        if (url.isBlank()) return state
        val title = ExpressionEvaluator.evaluateString(step.secondaryExpr, ctx).ifBlank { url.substringAfterLast('/').substringBefore('?').ifBlank { "Track" } }
        val artist = step.fieldMappings["artist"]?.let { ExpressionEvaluator.evaluateString(it, ctx) }.orEmpty()
        val tracks = MediaPlaylistCodec.decode(player.properties["playlist"]?.asString().orEmpty()) + MediaTrack(title = title, artist = artist, uri = url)
        val updated = state.objects.map { if (it.id != player.id) it else it.copy(properties = it.properties + ("playlist" to PropertyValue.TextVal(MediaPlaylistCodec.encode(tracks)))) }
        appendTrace(state.copy(objects = updated), "Added track \"$title\"")
      }
      // --- HTTP / API & JSON ---
      ActionType.HTTP_REQUEST -> {
        val client = state.objects.firstOrNull { it.id == resolvedTarget && it.kind == ObjectKind.HTTP_CLIENT }
        val url = ExpressionEvaluator.evaluateString(step.expression, ctx).ifBlank { client?.properties?.get("url")?.asString().orEmpty() }
        val method = step.propertyKey.ifBlank { client?.properties?.get("method")?.asString().orEmpty() }.ifBlank { "GET" }.uppercase()
        val body = ExpressionEvaluator.evaluateString(step.secondaryExpr, ctx).ifBlank { client?.properties?.get("body")?.asString().orEmpty() }
        val authTypeRaw = step.fieldMappings["authType"].orEmpty().ifBlank { client?.properties?.get("authType")?.asString().orEmpty() }
        val authType = runCatching { HttpAuthType.valueOf(authTypeRaw.uppercase()) }.getOrDefault(HttpAuthType.NONE)
        val authValue = step.fieldMappings["authValue"]?.takeIf { it.isNotBlank() }?.let { ExpressionEvaluator.evaluateString(it, ctx) } ?: client?.properties?.get("authValue")?.asString().orEmpty()
        val authHeader = step.fieldMappings["authHeaderName"]?.takeIf { it.isNotBlank() } ?: client?.properties?.get("authHeaderName")?.asString().orEmpty().ifBlank { "X-API-Key" }
        val headersRaw = step.fieldMappings["headers"]?.takeIf { it.isNotBlank() }?.let { ExpressionEvaluator.evaluateString(it, ctx) } ?: client?.properties?.get("headers")?.asString().orEmpty()
        val paramsRaw = step.fieldMappings["params"]?.takeIf { it.isNotBlank() }?.let { ExpressionEvaluator.evaluateString(it, ctx) } ?: client?.properties?.get("params")?.asString().orEmpty()
        val responseVar = step.fieldMappings["responseVar"].orEmpty()
        val spec = HttpRequestSpec(
          targetObjectId = client?.id.orEmpty(),
          method = method,
          url = url,
          authType = authType,
          authValue = authValue,
          authHeaderName = authHeader,
          headers = JsonPathHelper.parseKeyValues(headersRaw),
          params = JsonPathHelper.parseKeyValues(paramsRaw),
          body = body,
          responseVar = responseVar,
        )
        val updated = if (client != null) {
          state.objects.map { if (it.id == client.id) it.copy(properties = it.properties + ("isLoading" to PropertyValue.BoolVal(true)) + ("error" to PropertyValue.TextVal(""))) else it }
        } else state.objects
        appendTrace(state.copy(objects = updated, pendingEffects = state.pendingEffects + RuntimeEffect.HttpRequest(spec)), "HTTP $method $url")
      }
      ActionType.PARSE_JSON -> {
        val rawJson = ExpressionEvaluator.evaluateString(step.expression, ctx)
        val path = ExpressionEvaluator.evaluateString(step.secondaryExpr, ctx)
        val extracted = JsonPathHelper.query(rawJson, path)
        if (step.targetId.isBlank()) return state
        val updated = state.variables + (step.targetId to extracted)
        appendTrace(state.copy(variables = updated), "JSON $path -> ${step.targetId} = ${extracted.take(40)}")
      }
      // --- Files & Local Key-Value Storage ---
      ActionType.PICK_FILE -> {
        val store = state.objects.firstOrNull { it.id == resolvedTarget && it.kind == ObjectKind.FILE_STORE }
        val mime = ExpressionEvaluator.evaluateString(step.expression, ctx).ifBlank { store?.properties?.get("mimeType")?.asString().orEmpty() }.ifBlank { "*/*" }
        state.copy(pendingEffects = state.pendingEffects + RuntimeEffect.PickFile(store?.id.orEmpty(), mime))
      }
      ActionType.EXPORT_FILE -> {
        val store = state.objects.firstOrNull { it.id == resolvedTarget && it.kind == ObjectKind.FILE_STORE }
        val content = ExpressionEvaluator.evaluateString(step.expression, ctx).ifBlank { store?.properties?.get("content")?.asString().orEmpty() }
        val fileName = ExpressionEvaluator.evaluateString(step.secondaryExpr, ctx).ifBlank { store?.properties?.get("defaultName")?.asString().orEmpty() }.ifBlank { "export.txt" }
        val mime = step.fieldMappings["mimeType"].orEmpty().ifBlank { "text/plain" }
        state.copy(pendingEffects = state.pendingEffects + RuntimeEffect.ExportFile(store?.id.orEmpty(), fileName, content, mime))
      }
      ActionType.SAVE_KEY_VALUE -> {
        val key = step.targetId.trim()
        if (key.isEmpty()) return state
        val value = ExpressionEvaluator.evaluateString(step.expression, ctx)
        appendTrace(state.copy(kvStore = state.kvStore + (key to value), pendingEffects = state.pendingEffects + RuntimeEffect.SaveKv(key, value)), "Saved key \"$key\"")
      }
      ActionType.LOAD_KEY_VALUE -> {
        val key = step.targetId.trim()
        val varName = step.expression.trim().ifBlank { key }
        val defaultVal = ExpressionEvaluator.evaluateString(step.secondaryExpr, ctx)
        val loaded = state.kvStore[key] ?: defaultVal
        appendTrace(state.copy(variables = state.variables + (varName to loaded)), "Loaded key \"$key\" -> $varName")
      }
      // --- Sprite Animation & Velocity ---
      ActionType.PLAY_ANIMATION -> {
        val fps = step.expression.takeIf { it.isNotBlank() }?.let { ExpressionEvaluator.evaluateNumber(it, ctx, 6.0) }
        val updated = state.objects.map { obj ->
          if (obj.id != resolvedTarget) obj
          else obj.copy(properties = obj.properties + ("animating" to PropertyValue.BoolVal(true)) + (if (fps != null) mapOf("fps" to PropertyValue.NumberVal(fps.coerceIn(0.5, 60.0))) else emptyMap()))
        }
        state.copy(objects = updated)
      }
      ActionType.STOP_ANIMATION -> {
        val updated = state.objects.map { obj ->
          if (obj.id != resolvedTarget) obj else obj.copy(properties = obj.properties + ("animating" to PropertyValue.BoolVal(false)))
        }
        state.copy(objects = updated)
      }
      ActionType.SET_VELOCITY -> {
        val vx = ExpressionEvaluator.evaluateNumber(step.expression, ctx, 0.0)
        val vy = ExpressionEvaluator.evaluateNumber(step.secondaryExpr, ctx, 0.0)
        val updated = state.objects.map { obj ->
          if (obj.id != resolvedTarget) obj
          else obj.copy(properties = obj.properties + ("vx" to PropertyValue.NumberVal(vx)) + ("vy" to PropertyValue.NumberVal(vy)))
        }
        state.copy(objects = updated)
      }
      // --- Timers & Custom Events ---
      ActionType.START_TIMER -> {
        val updated = state.objects.map { obj ->
          if (obj.id == resolvedTarget && obj.kind == ObjectKind.TIMER) obj.copy(properties = obj.properties + ("running" to PropertyValue.BoolVal(true))) else obj
        }
        state.copy(objects = updated)
      }
      ActionType.STOP_TIMER -> {
        val updated = state.objects.map { obj ->
          if (obj.id == resolvedTarget && obj.kind == ObjectKind.TIMER) obj.copy(properties = obj.properties + ("running" to PropertyValue.BoolVal(false))) else obj
        }
        state.copy(objects = updated)
      }
      ActionType.RESET_TIMER -> {
        val updated = state.objects.map { obj ->
          if (obj.id == resolvedTarget && obj.kind == ObjectKind.TIMER) obj.copy(properties = obj.properties + ("ticks" to PropertyValue.NumberVal(0.0)) + ("value" to PropertyValue.NumberVal(0.0))) else obj
        }
        state.copy(objects = updated, timerAccumMs = state.timerAccumMs - resolvedTarget.orEmpty())
      }
      ActionType.EMIT_EVENT -> {
        val eventName = ExpressionEvaluator.evaluateString(step.expression, ctx).ifBlank { step.targetId }
        val payload = ExpressionEvaluator.evaluateString(step.secondaryExpr, ctx)
        val prevCtx = state.eventContext
        val dispatched = dispatchCustomEvent(
          state.copy(eventContext = prevCtx + ("eventPayload" to payload) + ("eventName" to eventName)),
          rules,
          eventName,
          budget,
        )
        dispatched.copy(eventContext = prevCtx)
      }
      ActionType.IF_ELSE -> {
        val op = runCatching { ConditionOp.valueOf(step.propertyKey) }.getOrDefault(ConditionOp.EQUALS)
        val condition = ExpressionEvaluator.evaluateCondition(RuleCondition(step.expression, op, step.secondaryExpr), ctx)
        val branch = if (condition) step.nestedSteps else step.elseSteps
        var acc = appendTrace(state, "If ${step.expression} ${op.symbol} ${step.secondaryExpr}: $condition")
        for (child in branch) { acc = executeSingleStep(acc, child, rules, budget, depth + 1); if (budget.exhausted) break }
        acc
      }
      ActionType.REPEAT -> {
        val count =
          ExpressionEvaluator.evaluateNumber(step.repeatCountExpr, ctx, 1.0)
            .toInt()
            .coerceIn(0, MAX_REPEAT_ITERATIONS)
        var acc = state
        repeat(count) {
          for (child in step.nestedSteps) {
            acc = executeSingleStep(acc, child, rules, budget, depth + 1)
            if (budget.exhausted) return acc
          }
        }
        acc
      }
    }
  }

  private fun appendTrace(state: RuntimeState, summary: String): RuntimeState {
    val updated = (listOf(TraceEntry(summary = summary)) + state.traces).take(250)
    return state.copy(traces = updated)
  }
}
