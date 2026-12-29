package com.example.engine

/** Native metadata shared by editor, validation, and readable program descriptions.
 * Target-specific execution stays in the existing interpreter. No downloaded plugins. */
object CapabilityRegistry {
  enum class Target { NONE, OBJECT, DRAWING, TABLE, VARIABLE, BEHAVIOR, CANVAS, MEDIA, HTTP, FILE, TIMER, EVENT }
  enum class ValueType { TEXT, NUMBER, BOOLEAN, COLOR, RECORD_ID, ANY }
  data class Argument(val slot: String, val label: String, val type: ValueType)
  data class Action(val id: ActionType, val target: Target, val args: List<Argument> = emptyList(), val minVersion: Int = 1, val category: String = "General")

  private fun arg(slot: String, label: String, type: ValueType = ValueType.ANY) = Argument(slot, label, type)
  private val coordinate = listOf(arg("expression", "Horizontal coordinate", ValueType.NUMBER), arg("secondaryExpr", "Vertical coordinate", ValueType.NUMBER))

  private val drawing = setOf(
    ActionType.BEGIN_PATH, ActionType.APPEND_POINT, ActionType.END_PATH, ActionType.CLEAR_DRAWING,
    ActionType.UNDO_DRAWING, ActionType.REDO_DRAWING, ActionType.CANCEL_PATH, ActionType.SAVE_DRAWING,
    ActionType.ADD_LAYER, ActionType.SELECT_LAYER, ActionType.SET_LAYER_VISIBLE, ActionType.DELETE_LAYER, ActionType.SET_BRUSH,
  )
  private val mediaActions = setOf(
    ActionType.MEDIA_LOAD, ActionType.MEDIA_PLAY, ActionType.MEDIA_PAUSE, ActionType.MEDIA_STOP,
    ActionType.MEDIA_SEEK, ActionType.MEDIA_SET_VOLUME, ActionType.MEDIA_NEXT, ActionType.MEDIA_PREV, ActionType.MEDIA_ADD_TRACK,
  )
  private val v5Actions = setOf(
    ActionType.CALL_BEHAVIOR, ActionType.SET_LOCAL_VALUE, ActionType.UPDATE_RECORD, ActionType.DELETE_RECORD, ActionType.FOR_EACH_RECORD,
  )
  private val v6Actions = mediaActions + setOf(
    ActionType.HTTP_REQUEST, ActionType.PARSE_JSON,
    ActionType.PICK_FILE, ActionType.EXPORT_FILE, ActionType.SAVE_KEY_VALUE, ActionType.LOAD_KEY_VALUE,
    ActionType.ADD_LAYER, ActionType.SELECT_LAYER, ActionType.SET_LAYER_VISIBLE, ActionType.DELETE_LAYER, ActionType.SET_BRUSH,
    ActionType.PLAY_ANIMATION, ActionType.STOP_ANIMATION, ActionType.SET_VELOCITY,
    ActionType.START_TIMER, ActionType.STOP_TIMER, ActionType.RESET_TIMER, ActionType.EMIT_EVENT,
  )

  val v6ObjectKinds = setOf(
    ObjectKind.MEDIA_PLAYER, ObjectKind.IMAGE, ObjectKind.HTTP_CLIENT, ObjectKind.FILE_STORE, ObjectKind.TIMER, ObjectKind.TOUCH_PAD,
  )
  val v6Triggers = setOf(
    EventTrigger.ON_TIMER_TICK, EventTrigger.ON_CUSTOM_EVENT, EventTrigger.ON_HTTP_RESPONSE,
    EventTrigger.ON_HTTP_ERROR, EventTrigger.ON_MEDIA_STATE, EventTrigger.ON_FILE_PICKED,
  )

  val actions: List<Action> = ActionType.entries.map { id ->
    val target = when (id) {
      in drawing -> Target.DRAWING
      in mediaActions -> Target.MEDIA
      ActionType.HTTP_REQUEST -> Target.HTTP
      ActionType.PICK_FILE, ActionType.EXPORT_FILE -> Target.FILE
      ActionType.START_TIMER, ActionType.STOP_TIMER, ActionType.RESET_TIMER -> Target.TIMER
      ActionType.EMIT_EVENT -> Target.EVENT
      ActionType.CREATE_RECORD, ActionType.UPDATE_RECORD, ActionType.DELETE_RECORD, ActionType.FOR_EACH_RECORD -> Target.TABLE
      ActionType.CALL_BEHAVIOR -> Target.BEHAVIOR
      ActionType.SET_VARIABLE, ActionType.SET_SESSION_VALUE, ActionType.SET_LOCAL_VALUE,
      ActionType.PARSE_JSON, ActionType.SAVE_KEY_VALUE, ActionType.LOAD_KEY_VALUE -> Target.VARIABLE
      ActionType.CREATE_OBJECT -> Target.CANVAS
      ActionType.SET_PROPERTY, ActionType.INCREMENT_PROPERTY, ActionType.MOVE_OBJECT, ActionType.CLEAR_INPUT,
      ActionType.SELECT_OBJECT, ActionType.OPEN_INSPECTOR, ActionType.DELETE_OBJECT,
      ActionType.PLAY_ANIMATION, ActionType.STOP_ANIMATION, ActionType.SET_VELOCITY -> Target.OBJECT
      else -> Target.NONE
    }
    val category = when (id) {
      ActionType.IF_ELSE, ActionType.REPEAT, ActionType.CALL_BEHAVIOR, ActionType.EMIT_EVENT,
      ActionType.START_TIMER, ActionType.STOP_TIMER, ActionType.RESET_TIMER -> "Logic & Events"
      ActionType.CREATE_RECORD, ActionType.UPDATE_RECORD, ActionType.DELETE_RECORD, ActionType.FOR_EACH_RECORD,
      ActionType.SET_VARIABLE, ActionType.SET_SESSION_VALUE, ActionType.SET_LOCAL_VALUE -> "Data & State"
      in mediaActions -> "Media"
      ActionType.HTTP_REQUEST, ActionType.PARSE_JSON -> "HTTP & JSON"
      ActionType.PICK_FILE, ActionType.EXPORT_FILE, ActionType.SAVE_KEY_VALUE, ActionType.LOAD_KEY_VALUE -> "Files & Storage"
      in drawing -> "Drawing"
      ActionType.MOVE_OBJECT, ActionType.PLAY_ANIMATION, ActionType.STOP_ANIMATION, ActionType.SET_VELOCITY, ActionType.PLAY_TONE -> "Games & Motion"
      else -> "Objects & UI"
    }
    val arguments = when (id) {
      ActionType.BEGIN_PATH, ActionType.APPEND_POINT, ActionType.MOVE_OBJECT -> coordinate
      ActionType.SET_VELOCITY -> listOf(arg("expression", "Velocity X", ValueType.NUMBER), arg("secondaryExpr", "Velocity Y", ValueType.NUMBER))
      ActionType.SET_PROPERTY, ActionType.SET_VARIABLE, ActionType.SET_SESSION_VALUE, ActionType.SET_LOCAL_VALUE, ActionType.SHOW_MESSAGE -> listOf(arg("expression", "Value"))
      ActionType.INCREMENT_PROPERTY -> listOf(arg("expression", "Amount", ValueType.NUMBER))
      ActionType.CALL_BEHAVIOR -> listOf(arg("expression", "Input"), arg("secondaryExpr", "Target object ID", ValueType.TEXT))
      ActionType.UPDATE_RECORD -> listOf(arg("expression", "Record ID", ValueType.RECORD_ID), arg("secondaryExpr", "New field value"))
      ActionType.DELETE_RECORD -> listOf(arg("expression", "Record ID", ValueType.RECORD_ID))
      ActionType.PLAY_TONE -> listOf(arg("expression", "Frequency (Hz)", ValueType.NUMBER), arg("secondaryExpr", "Duration (ms)", ValueType.NUMBER))
      ActionType.REPEAT -> listOf(arg("repeatCountExpr", "Count", ValueType.NUMBER))
      ActionType.IF_ELSE -> listOf(arg("expression", "Left value"), arg("secondaryExpr", "Right value"))
      ActionType.MEDIA_LOAD -> listOf(arg("expression", "Media URL or URI", ValueType.TEXT), arg("secondaryExpr", "Title (optional)", ValueType.TEXT))
      ActionType.MEDIA_ADD_TRACK -> listOf(arg("expression", "Track URL or URI", ValueType.TEXT), arg("secondaryExpr", "Title", ValueType.TEXT))
      ActionType.MEDIA_SEEK -> listOf(arg("expression", "Position (ms)", ValueType.NUMBER))
      ActionType.MEDIA_SET_VOLUME -> listOf(arg("expression", "Volume (0–1)", ValueType.NUMBER))
      ActionType.HTTP_REQUEST -> listOf(arg("expression", "URL (blank uses client URL)", ValueType.TEXT), arg("secondaryExpr", "Body (optional)", ValueType.TEXT))
      ActionType.PARSE_JSON -> listOf(arg("expression", "JSON source expression", ValueType.TEXT), arg("secondaryExpr", "JSON path (e.g. data.name)", ValueType.TEXT))
      ActionType.PICK_FILE -> listOf(arg("expression", "MIME filter (e.g. */*)", ValueType.TEXT))
      ActionType.EXPORT_FILE -> listOf(arg("expression", "Content expression", ValueType.TEXT), arg("secondaryExpr", "Filename expression", ValueType.TEXT))
      ActionType.SAVE_KEY_VALUE -> listOf(arg("expression", "Value expression", ValueType.ANY))
      ActionType.LOAD_KEY_VALUE -> listOf(arg("expression", "Target variable name", ValueType.TEXT), arg("secondaryExpr", "Default value", ValueType.TEXT))
      ActionType.ADD_LAYER -> listOf(arg("expression", "Layer name", ValueType.TEXT))
      ActionType.SELECT_LAYER, ActionType.DELETE_LAYER -> listOf(arg("expression", "Layer ID or name", ValueType.TEXT))
      ActionType.SET_LAYER_VISIBLE -> listOf(arg("expression", "Layer ID or name", ValueType.TEXT), arg("secondaryExpr", "Visible (true/false)", ValueType.BOOLEAN))
      ActionType.SET_BRUSH -> listOf(arg("expression", "Brush color", ValueType.COLOR), arg("secondaryExpr", "Stroke width (dp)", ValueType.NUMBER))
      ActionType.PLAY_ANIMATION -> listOf(arg("expression", "FPS (optional)", ValueType.NUMBER))
      ActionType.EMIT_EVENT -> listOf(arg("expression", "Event name", ValueType.TEXT), arg("secondaryExpr", "Payload value", ValueType.ANY))
      else -> emptyList()
    }
    val minVersion = when {
      id in v6Actions -> 6
      id in v5Actions -> 5
      else -> 1
    }
    Action(id, target, arguments, minVersion, category)
  }

  val events get() = EventTrigger.entries
  private val actionsById = actions.associateBy { it.id }
  fun action(id: ActionType) = actionsById.getValue(id)

  fun newExpression(expr: String) =
    Regex("(?i)\\b(and|or|not|eq|gt|lt|distance|recordfield)\\s*\\(").containsMatchIn(expr)

  fun newExpressionV6(expr: String) =
    Regex("(?i)\\b(jsonpath|ifexpr|if|concat|len|length|upper|lower|trim|clamp|floor|ceil|contains|sin|cos|formattime|kv|kvget)\\s*\\(").containsMatchIn(expr)

  fun requiresV5(steps: List<ActionStep>): Boolean = steps.any {
    newExpression(it.expression) || newExpression(it.secondaryExpr) || newExpression(it.repeatCountExpr) ||
      it.fieldMappings.values.any(::newExpression) || action(it.type).minVersion == 5 ||
      (it.type == ActionType.IF_ELSE && it.propertyKey == ConditionOp.IS_TRUE.name) ||
      requiresV5(it.nestedSteps) || requiresV5(it.elseSteps)
  }

  fun requiresV6(steps: List<ActionStep>): Boolean = steps.any {
    newExpressionV6(it.expression) || newExpressionV6(it.secondaryExpr) || newExpressionV6(it.repeatCountExpr) ||
      it.fieldMappings.values.any(::newExpressionV6) || action(it.type).minVersion >= 6 ||
      requiresV6(it.nestedSteps) || requiresV6(it.elseSteps)
  }

  data class Operand(val expression: String, val label: String, val type: ValueType)
  private fun locals(steps: List<ActionStep>): List<String> = steps.flatMap { (if (it.type == ActionType.SET_LOCAL_VALUE) listOf(it.targetId) else emptyList()) + locals(it.nestedSteps) + locals(it.elseSteps) }

  fun operands(project: WorkshopProject): List<Operand> =
    TouchCapabilities.inputs.map { Operand(it.name, it.meaning, when (it.type) { "number" -> ValueType.NUMBER; "boolean" -> ValueType.BOOLEAN; else -> ValueType.TEXT }) } +
      project.rules.flatMap { locals(it.actions) }.distinct().map { Operand(it, "Local: $it", ValueType.ANY) } +
      project.variables.map { Operand(it.name, it.name, when (it.valueType) { "Number" -> ValueType.NUMBER; "Yes / No" -> ValueType.BOOLEAN; "Text" -> ValueType.TEXT; "Color" -> ValueType.COLOR; else -> ValueType.ANY }) } +
      project.tables.flatMap { table -> table.fields.map { field -> Operand("\"" + field.name + "\"", "Field: ${table.name}.${field.name}", ValueType.TEXT) } } +
      project.objects.flatMap { obj -> obj.properties.map { (k, v) -> Operand("${obj.id}.$k", "${obj.name}.$k", when (v) { is PropertyValue.NumberVal -> ValueType.NUMBER; is PropertyValue.BoolVal -> ValueType.BOOLEAN; is PropertyValue.ColorVal -> ValueType.COLOR; else -> ValueType.TEXT }) } } +
      listOf(
        Operand("behaviorInput", "Behavior input", ValueType.ANY),
        Operand("behaviorTarget", "Behavior target ID", ValueType.TEXT),
        Operand("eventPayload", "Custom event payload", ValueType.ANY),
        Operand("httpStatus", "Last HTTP status code", ValueType.NUMBER),
        Operand("httpBody", "Last HTTP response body", ValueType.TEXT),
        Operand("fileName", "Last picked file name", ValueType.TEXT),
        Operand("fileContent", "Last picked file content", ValueType.TEXT),
        Operand("recordId", "Current record ID", ValueType.RECORD_ID),
        Operand("true", "True", ValueType.BOOLEAN),
        Operand("false", "False", ValueType.BOOLEAN),
      )

  fun validVariableValue(type: String, value: String): Boolean = when (type) {
    "Number" -> value.toDoubleOrNull()?.isFinite() == true
    "Yes / No" -> value.lowercase() in setOf("true", "false", "0", "1")
    "Color" -> value.isNotBlank()
    else -> true
  }

  fun validFieldValue(field: DataField, value: String, records: List<DataRecord>): Boolean = when (field.type) {
    FieldType.NUMBER -> value.toDoubleOrNull()?.isFinite() == true
    FieldType.BOOLEAN -> value.lowercase() in setOf("true", "false", "0", "1")
    FieldType.REFERENCE -> value.isBlank() || records.any { it.id == value && it.tableId == field.targetTableId }
    FieldType.DATE -> value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) && runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply { isLenient = false }.parse(value) }.isSuccess
    FieldType.TEXT -> true
  }

  fun diagnostic(step: ActionStep, project: WorkshopProject): String? {
    val target = action(step.type).target
    return when {
      target == Target.TABLE && project.tables.none { it.id == step.targetId } -> "Choose an existing data type."
      target == Target.BEHAVIOR && project.rules.none { it.id == step.targetId && it.trigger == EventTrigger.ON_BEHAVIOR_CALL } -> "Choose a reusable behavior."
      target == Target.VARIABLE && step.targetId.isBlank() -> "Enter a variable name."
      target == Target.DRAWING && step.targetId !in setOf(DrawingOperations.STAGE, "@behaviorTarget") && project.objects.none { it.id == step.targetId && it.kind == ObjectKind.DRAWING_SURFACE } -> "Choose a drawing surface."
      target == Target.MEDIA && project.objects.none { it.id == step.targetId && it.kind == ObjectKind.MEDIA_PLAYER } -> "Choose a media player."
      target == Target.HTTP && step.targetId.isNotBlank() && project.objects.none { it.id == step.targetId && it.kind == ObjectKind.HTTP_CLIENT } -> "Choose an HTTP Request object."
      target == Target.FILE && step.targetId.isNotBlank() && project.objects.none { it.id == step.targetId && it.kind == ObjectKind.FILE_STORE } -> "Choose a File / Storage object."
      target == Target.TIMER && project.objects.none { it.id == step.targetId && it.kind == ObjectKind.TIMER } -> "Choose a Timer object."
      target == Target.CANVAS && project.objects.none { it.id == step.targetId && it.kind == ObjectKind.AUTHORING_CANVAS } -> "Choose an editable canvas."
      target == Target.OBJECT && step.targetId !in setOf(AuthoringOperations.SELECTED, AuthoringOperations.LAST_CREATED, "@behaviorTarget") && project.objects.none { it.id == step.targetId } -> "Choose an existing object."
      step.type == ActionType.UPDATE_RECORD && project.tables.firstOrNull { it.id == step.targetId }?.fields?.none { it.name == step.propertyKey || it.id == step.propertyKey } != false -> "Choose a field."
      else -> null
    }
  }
}
